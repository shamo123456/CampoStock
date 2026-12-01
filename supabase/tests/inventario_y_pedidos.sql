-- Ejecutar después de la migración con el rol postgres. Los cambios se revierten al final.
begin;

do $$
declare
    seller_a uuid := gen_random_uuid();
    seller_b uuid := gen_random_uuid();
    supervisor uuid := gen_random_uuid();
    admin uuid := gen_random_uuid();
begin
    insert into auth.users (id, email, raw_app_meta_data)
    select id, 'test-' || id::text || '@example.com',
           jsonb_build_object('campostock_role', role_name)
    from (values
        (seller_a, 'seller'),
        (seller_b, 'seller'),
        (supervisor, 'supervisor'),
        (admin, 'admin')
    ) as fixture(id, role_name);

    perform set_config('campostock_test.seller_a', seller_a::text, true);
    perform set_config('campostock_test.seller_b', seller_b::text, true);
    perform set_config('campostock_test.supervisor', supervisor::text, true);
    perform set_config('campostock_test.admin', admin::text, true);
    perform set_config('campostock_test.order_a', 'PED-' || gen_random_uuid()::text, true);
    perform set_config('campostock_test.order_b', 'PED-' || gen_random_uuid()::text, true);
    perform set_config('campostock_test.short_order', 'PED-' || gen_random_uuid()::text, true);
    perform set_config('campostock_test.invalid_order', 'PED-' || gen_random_uuid()::text, true);

    update public.products set stock = 84 where sku = 'BEB-001' and price_in_cents = 1850;
    if not found then
        raise exception 'Falta el producto de demostración BEB-001 o su precio cambió';
    end if;
    update public.products set stock = 7 where sku = 'ABA-042' and price_in_cents = 8950;
    if not found then
        raise exception 'Falta el producto de demostración ABA-042 o su precio cambió';
    end if;
end;
$$;

set local role authenticated;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.seller_a'),
    'role', 'authenticated',
    'email', 'test-' || current_setting('campostock_test.seller_a') || '@example.com',
    'app_metadata', jsonb_build_object('campostock_role', 'seller')
)::text, true);

do $$
declare
    order_a text := current_setting('campostock_test.order_a');
    short_order text := current_setting('campostock_test.short_order');
    invalid_order text := current_setting('campostock_test.invalid_order');
    order_date timestamptz := now() - interval '1 hour';
    receipt jsonb;
begin
    if not exists (select 1 from public.customers where id = 'CLI-001') then
        raise exception 'El vendedor no puede consultar los clientes de demostración';
    end if;

    receipt := public.submit_order(order_a, 'CLI-001', order_date,
        '[{"sku":"BEB-001","quantity":2,"unit_price_in_cents":1},{"sku":"ABA-042","quantity":7}]');
    if (receipt ->> 'status') is distinct from 'PENDING_APPROVAL'
       or (receipt ->> 'seller_id') is distinct from current_setting('campostock_test.seller_a')
       or ((receipt ->> 'total_in_cents')::bigint) is distinct from 66350 then
        raise exception 'La creación debe guardar el propietario, el estado y el total del servidor';
    end if;
    if (select created_at from public.orders where id = order_a) is distinct from order_date
       or (select count(*) from public.order_lines where order_id = order_a) <> 2
       or (select unit_price_in_cents from public.order_lines
           where order_id = order_a and sku = 'ABA-042') is distinct from 8950 then
        raise exception 'El servidor debe conservar la fecha y guardar las líneas con sus precios';
    end if;

    perform public.submit_order(short_order, 'CLI-001', order_date,
        '[{"sku":"BEB-001","quantity":4},{"sku":"ABA-042","quantity":1}]');
    if (select stock from public.products where sku = 'BEB-001') is distinct from 84
       or (select stock from public.products where sku = 'ABA-042') is distinct from 7 then
        raise exception 'Guardar pedidos pendientes no debe descontar el stock';
    end if;

    begin
        perform public.submit_order(order_a, 'CLI-001', order_date,
            '[{"sku":"BEB-001","quantity":3}]');
        raise exception 'Se aceptó reutilizar un ID con otras cantidades';
    exception when sqlstate 'PT409' then
        if sqlerrm <> 'order_conflict' then raise; end if;
    end;

    begin
        perform public.submit_order(invalid_order, 'CLI-001', order_date,
            '[{"sku":"ABA-042","quantity":0}]');
        raise exception 'Se aceptó una cantidad de cero';
    exception when sqlstate '22023' then
        null;
    end;

    begin
        perform public.submit_order(invalid_order, 'CLI-001', order_date,
            '[{"sku":"BEB-001","quantity":1},{"sku":"BEB-001","quantity":1}]');
        raise exception 'Se aceptaron líneas repetidas para un SKU';
    exception when sqlstate '22023' then
        null;
    end;

    begin
        perform public.submit_order(invalid_order, 'CLI-001', order_date,
            '[{"sku":"ABA-042","quantity":8}]');
        raise exception 'Se aceptó un pedido con stock insuficiente';
    exception when sqlstate 'PT409' then
        if sqlerrm <> 'insufficient_stock' then raise; end if;
    end;
    if exists (select 1 from public.orders where id = invalid_order) then
        raise exception 'Una solicitud fallida dejó un pedido guardado';
    end if;

    begin
        perform public.decide_order(order_a, 'APPROVED');
        raise exception 'Un vendedor pudo aprobar un pedido';
    exception when insufficient_privilege then
        null;
    end;
    begin
        update public.orders set status = 'APPROVED' where id = order_a;
        raise exception 'Un vendedor pudo modificar un pedido fuera de la RPC';
    exception when insufficient_privilege then
        null;
    end;
end;
$$;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.seller_b'),
    'role', 'authenticated',
    'email', 'test-' || current_setting('campostock_test.seller_b') || '@example.com',
    'app_metadata', jsonb_build_object('campostock_role', 'seller')
)::text, true);

do $$
declare
    order_a text := current_setting('campostock_test.order_a');
    order_b text := current_setting('campostock_test.order_b');
    order_date timestamptz := now() - interval '1 hour';
begin
    if exists (select 1 from public.orders where id = order_a)
       or exists (select 1 from public.order_lines where order_id = order_a) then
        raise exception 'Un vendedor pudo consultar el pedido o las líneas de otro vendedor';
    end if;

    begin
        perform public.submit_order(order_a, 'CLI-001', order_date,
            '[{"sku":"BEB-001","quantity":2},{"sku":"ABA-042","quantity":7}]');
        raise exception 'Un vendedor pudo reutilizar el ID del pedido de otro vendedor';
    exception when sqlstate 'PT409' then
        if sqlerrm <> 'order_conflict' then raise; end if;
    end;

    perform public.submit_order(order_b, 'CLI-001', order_date,
        '[{"sku":"BEB-001","quantity":1}]');
end;
$$;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.supervisor'),
    'role', 'authenticated',
    'app_metadata', jsonb_build_object('campostock_role', 'supervisor')
)::text, true);

do $$
declare
    order_a text := current_setting('campostock_test.order_a');
    order_b text := current_setting('campostock_test.order_b');
    short_order text := current_setting('campostock_test.short_order');
    receipt jsonb;
begin
    if (select count(*) from public.orders where id in (order_a, order_b, short_order)) <> 3
       or (select count(*) from public.order_lines where order_id in (order_a, order_b)) <> 3 then
        raise exception 'El supervisor no puede consultar pedidos y líneas de ambos vendedores';
    end if;

    receipt := public.decide_order(order_a, 'APPROVED');
    if (receipt ->> 'status') is distinct from 'APPROVED' then
        raise exception 'La aprobación no devolvió el estado esperado';
    end if;
    perform public.decide_order(order_a, 'APPROVED');
    if (select stock from public.products where sku = 'BEB-001') is distinct from 82
       or (select stock from public.products where sku = 'ABA-042') is distinct from 0 then
        raise exception 'Aprobar debe descontar todas las líneas una sola vez';
    end if;

    begin
        perform public.decide_order(order_a, 'REJECTED');
        raise exception 'Se permitió rechazar un pedido aprobado';
    exception when sqlstate 'PT409' then
        if sqlerrm <> 'order_already_decided' then raise; end if;
    end;

    begin
        perform public.decide_order(short_order, 'APPROVED');
        raise exception 'Se aprobó un pedido con una línea sin stock';
    exception when sqlstate 'PT409' then
        if sqlerrm <> 'insufficient_stock' then raise; end if;
    end;
    if (select status from public.orders where id = short_order) is distinct from 'PENDING_APPROVAL'
       or (select stock from public.products where sku = 'BEB-001') is distinct from 82
       or (select stock from public.products where sku = 'ABA-042') is distinct from 0 then
        raise exception 'Una aprobación fallida modificó el estado o el stock de alguna línea';
    end if;

    receipt := public.decide_order(order_b, 'REJECTED');
    perform public.decide_order(order_b, 'REJECTED');
    if (receipt ->> 'status') is distinct from 'REJECTED'
       or (select stock from public.products where sku = 'BEB-001') is distinct from 82 then
        raise exception 'Rechazar debe cambiar el estado sin descontar el stock';
    end if;

    begin
        perform public.decide_order(current_setting('campostock_test.invalid_order'), 'APPROVED');
        raise exception 'Se aceptó aprobar un pedido inexistente';
    exception when sqlstate 'PT404' then
        null;
    end;

    begin
        perform public.adjust_stock('BEB-001', 1);
        raise exception 'Un supervisor pudo ajustar el inventario directamente';
    exception when insufficient_privilege then
        null;
    end;
end;
$$;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.seller_a'),
    'role', 'authenticated',
    'app_metadata', jsonb_build_object('campostock_role', 'seller')
)::text, true);

do $$
declare
    order_a text := current_setting('campostock_test.order_a');
    receipt jsonb;
begin
    receipt := public.submit_order(order_a, 'CLI-001', now() - interval '1 hour',
        '[{"sku":"ABA-042","quantity":7},{"sku":"BEB-001","quantity":2}]');
    if (receipt ->> 'id') is distinct from order_a
       or (receipt ->> 'status') is distinct from 'APPROVED'
       or (select count(*) from public.order_lines where order_id = order_a) <> 2
       or (select stock from public.products where sku = 'ABA-042') is distinct from 0 then
        raise exception 'El reintento debe devolver el pedido existente aunque haya menos stock';
    end if;
end;
$$;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.admin'),
    'role', 'authenticated',
    'app_metadata', jsonb_build_object('campostock_role', 'admin')
)::text, true);

do $$
declare
    receipt jsonb;
begin
    if (select count(*) from public.orders where id in (
        current_setting('campostock_test.order_a'), current_setting('campostock_test.order_b')
    )) <> 2 then
        raise exception 'El administrador no puede consultar pedidos de ambos vendedores';
    end if;

    receipt := public.adjust_stock('ABA-042', 3);
    if ((receipt ->> 'stock')::int) is distinct from 3 then
        raise exception 'El ajuste del administrador no devolvió el stock actualizado';
    end if;
    perform public.adjust_stock('ABA-042', -8);
    if (select stock from public.products where sku = 'ABA-042') is distinct from 0 then
        raise exception 'El ajuste no debe dejar existencias negativas';
    end if;

    begin
        perform public.decide_order(current_setting('campostock_test.short_order'), 'REJECTED');
        raise exception 'Un administrador pudo decidir un pedido';
    exception when insufficient_privilege then
        null;
    end;

    begin
        update public.products set stock = 42 where sku = 'BEB-001';
        raise exception 'Un administrador pudo modificar el inventario fuera de la RPC';
    exception when insufficient_privilege then
        null;
    end;
end;
$$;

select set_config('request.jwt.claims', jsonb_build_object(
    'sub', current_setting('campostock_test.seller_a'),
    'role', 'authenticated',
    'user_metadata', jsonb_build_object('campostock_role', 'seller')
)::text, true);

do $$
begin
    if exists (select 1 from public.products) or exists (select 1 from public.orders) then
        raise exception 'La API aceptó un rol escrito en user_metadata';
    end if;
    begin
        perform public.submit_order(current_setting('campostock_test.invalid_order'), 'CLI-001',
            now(), '[{"sku":"BEB-001","quantity":1}]');
        raise exception 'Se aceptó un pedido con un rol escrito en user_metadata';
    exception when insufficient_privilege then
        null;
    end;
end;
$$;

reset role;
set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);

do $$
begin
    begin
        perform 1 from public.products;
        raise exception 'Un usuario sin sesión pudo consultar el inventario';
    exception when insufficient_privilege then
        null;
    end;
    if has_function_privilege(current_user, 'public.adjust_stock(text,integer)', 'EXECUTE')
       or has_function_privilege(current_user, 'public.decide_order(text,text)', 'EXECUTE')
       or has_function_privilege(
            current_user,
            'public.submit_order(text,text,timestamptz,jsonb)',
            'EXECUTE'
        ) then
        raise exception 'El rol anon puede ejecutar funciones de escritura';
    end if;
end;
$$;

reset role;
rollback;
