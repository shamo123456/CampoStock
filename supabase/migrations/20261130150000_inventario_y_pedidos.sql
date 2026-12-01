begin;

create table public.products (
    sku text primary key,
    name text not null,
    description text not null,
    category text not null,
    unit text not null,
    price_in_cents bigint not null check (price_in_cents >= 0),
    stock integer not null check (stock >= 0),
    warehouse text not null,
    emoji text not null,
    updated_at timestamptz not null default now()
);

create table public.customers (
    id text primary key,
    name text not null,
    tax_id text not null,
    address text not null,
    district text not null,
    phone text not null
);

create table public.orders (
    id text primary key
        check (id ~ '^PED-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'),
    seller_id uuid not null references auth.users (id),
    seller_name text not null,
    customer_id text not null references public.customers (id),
    status text not null default 'PENDING_APPROVAL'
        check (status in ('PENDING_APPROVAL', 'APPROVED', 'REJECTED')),
    total_in_cents bigint not null check (total_in_cents >= 0),
    created_at timestamptz not null,
    received_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    decided_at timestamptz,
    decided_by uuid references auth.users (id),
    check (
        (status = 'PENDING_APPROVAL' and decided_at is null and decided_by is null)
        or (status <> 'PENDING_APPROVAL' and decided_at is not null and decided_by is not null)
    )
);

create index orders_seller_created_at_idx on public.orders (seller_id, created_at desc);
create index orders_created_at_idx on public.orders (created_at desc);

create table public.order_lines (
    order_id text not null references public.orders (id) on delete cascade,
    sku text not null references public.products (sku),
    product_name text not null,
    quantity integer not null check (quantity > 0),
    unit_price_in_cents bigint not null check (unit_price_in_cents >= 0),
    primary key (order_id, sku)
);

alter table public.products enable row level security;
alter table public.customers enable row level security;
alter table public.orders enable row level security;
alter table public.order_lines enable row level security;

revoke all on table public.products, public.customers, public.orders, public.order_lines
    from public, anon, authenticated;
grant select on table public.products, public.customers, public.orders, public.order_lines
    to authenticated;

create policy campostock_read_products on public.products
    for select to authenticated
    using (
        (select auth.uid()) is not null
        and (select auth.jwt() -> 'app_metadata' ->> 'campostock_role') in ('seller', 'supervisor', 'admin')
    );

create policy campostock_read_customers on public.customers
    for select to authenticated
    using (
        (select auth.uid()) is not null
        and (select auth.jwt() -> 'app_metadata' ->> 'campostock_role') in ('seller', 'supervisor', 'admin')
    );

create policy campostock_read_orders on public.orders
    for select to authenticated
    using (
        (select auth.uid()) is not null
        and case (select auth.jwt() -> 'app_metadata' ->> 'campostock_role')
            when 'seller' then seller_id = (select auth.uid())
            when 'supervisor' then true
            when 'admin' then true
            else false
        end
    );

create policy campostock_read_order_lines on public.order_lines
    for select to authenticated
    using (
        exists (select 1 from public.orders as o where o.id = order_lines.order_id)
    );

insert into public.products (sku, name, description, category, unit, price_in_cents, stock, warehouse, emoji)
values
    ('BEB-001', 'Agua mineral 625 ml', 'Agua sin gas, botella personal',
        'Bebidas', 'Pack x 12', 1850, 84, 'Almacén Lima Centro', '💧'),
    ('BEB-014', 'Jugo de naranja 1 L', 'Jugo de naranja en caja',
        'Bebidas', 'Caja x 6', 3200, 16, 'Almacén Lima Centro', '🍊'),
    ('ABA-021', 'Arroz extra 5 kg', 'Arroz extra seleccionado',
        'Abarrotes', 'Bolsa', 2490, 42, 'Almacén Lima Norte', '🌾'),
    ('LIM-008', 'Detergente limón 900 g', 'Detergente en polvo',
        'Limpieza', 'Unidad', 1240, 28, 'Almacén Lima Centro', '🧼'),
    ('BEB-032', 'Gaseosa cola 3 L', 'Bebida gasificada familiar',
        'Bebidas', 'Pack x 4', 3650, 55, 'Almacén Lima Norte', '🥤'),
    ('ABA-042', 'Aceite vegetal 1 L', 'Aceite vegetal premium',
        'Abarrotes', 'Caja x 12', 8950, 7, 'Almacén Lima Centro', '🫒');

insert into public.customers (id, name, tax_id, address, district, phone)
values
    ('CLI-001', 'Bodega San Martín', '20123456789', 'Jr. Unión 430', 'Cercado de Lima', '987654321'),
    ('CLI-002', 'Minimarket El Sol', '20456789012', 'Av. Brasil 1220', 'Pueblo Libre', '987123456'),
    ('CLI-003', 'Comercial Rivera', '20678901234', 'Av. Próceres 480', 'San Juan de Lurigancho', '986123456');

create function public.submit_order(
    p_order_id text,
    p_customer_id text,
    p_created_at timestamptz,
    p_lines jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_seller_id uuid := auth.uid();
    v_seller_name text;
    v_order public.orders;
    v_normalized_lines jsonb;
    v_saved_lines jsonb;
    v_short_sku text;
    v_available integer;
begin
    if v_seller_id is null
        or (auth.jwt() -> 'app_metadata' ->> 'campostock_role') is distinct from 'seller'
    then
        raise insufficient_privilege using message = 'seller_role_required';
    end if;

    if p_order_id is null
        or p_order_id !~ '^PED-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
        or p_customer_id is null or p_customer_id = '' or p_customer_id <> btrim(p_customer_id)
        or p_created_at is null or not isfinite(p_created_at)
        or jsonb_typeof(p_lines) is distinct from 'array'
    then
        raise invalid_parameter_value using message = 'invalid_order';
    end if;

    if jsonb_array_length(p_lines) = 0 or exists (
        select 1
        from jsonb_array_elements(p_lines) as item(value)
        where jsonb_typeof(item.value) is distinct from 'object'
            or jsonb_typeof(item.value -> 'sku') is distinct from 'string'
            or item.value ->> 'sku' = ''
            or item.value ->> 'sku' <> btrim(item.value ->> 'sku')
            or jsonb_typeof(item.value -> 'quantity') is distinct from 'number'
            or (item.value ->> 'quantity') !~ '^[1-9][0-9]{0,9}$'
    ) then
        raise invalid_parameter_value using message = 'invalid_order_lines';
    end if;

    if exists (
        select 1
        from jsonb_to_recordset(p_lines) as item(sku text, quantity numeric)
        group by item.sku
        having count(*) > 1 or max(item.quantity) > 2147483647
    ) then
        raise invalid_parameter_value using message = 'invalid_order_lines';
    end if;

    select jsonb_agg(jsonb_build_object('sku', item.sku, 'quantity', item.quantity) order by item.sku)
    into v_normalized_lines
    from jsonb_to_recordset(p_lines) as item(sku text, quantity integer);

    -- Serializa los reintentos de un mismo ID antes de comprobar el inventario.
    perform pg_advisory_xact_lock(hashtextextended(p_order_id, 0));

    select o.* into v_order from public.orders as o where o.id = p_order_id;
    if found then
        if v_order.seller_id <> v_seller_id
            or v_order.customer_id <> p_customer_id
            or v_order.created_at <> p_created_at
        then
            raise sqlstate 'PT409' using message = 'order_conflict';
        end if;

        select jsonb_agg(jsonb_build_object('sku', line.sku, 'quantity', line.quantity) order by line.sku)
        into v_saved_lines
        from public.order_lines as line
        where line.order_id = p_order_id;

        if v_saved_lines is distinct from v_normalized_lines then
            raise sqlstate 'PT409' using message = 'order_conflict';
        end if;
        return to_jsonb(v_order);
    end if;

    if not exists (select 1 from public.customers as c where c.id = p_customer_id) then
        raise invalid_parameter_value using message = 'unknown_customer';
    end if;

    perform p.sku
    from public.products as p
    join jsonb_to_recordset(v_normalized_lines) as item(sku text, quantity integer) on item.sku = p.sku
    order by p.sku
    for share of p;

    select item.sku, coalesce(p.stock, 0)
    into v_short_sku, v_available
    from jsonb_to_recordset(v_normalized_lines) as item(sku text, quantity integer)
    left join public.products as p on p.sku = item.sku
    where coalesce(p.stock, 0) < item.quantity
    order by item.sku
    limit 1;

    if found then
        raise sqlstate 'PT409' using
            message = 'insufficient_stock',
            detail = jsonb_build_object('sku', v_short_sku, 'available', v_available)::text;
    end if;

    v_seller_name := coalesce(nullif(split_part(auth.jwt() ->> 'email', '@', 1), ''), 'Vendedor');

    insert into public.orders (id, seller_id, seller_name, customer_id, total_in_cents, created_at)
    select p_order_id, v_seller_id, v_seller_name, p_customer_id,
        sum(p.price_in_cents::numeric * item.quantity)::bigint, p_created_at
    from jsonb_to_recordset(v_normalized_lines) as item(sku text, quantity integer)
    join public.products as p on p.sku = item.sku
    returning * into v_order;

    insert into public.order_lines (order_id, sku, product_name, quantity, unit_price_in_cents)
    select p_order_id, p.sku, p.name, item.quantity, p.price_in_cents
    from jsonb_to_recordset(v_normalized_lines) as item(sku text, quantity integer)
    join public.products as p on p.sku = item.sku;

    return to_jsonb(v_order);
end;
$$;

create function public.decide_order(p_order_id text, p_decision text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_supervisor_id uuid := auth.uid();
    v_order public.orders;
    v_short_sku text;
    v_available integer;
    v_decided_at timestamptz;
begin
    if v_supervisor_id is null
        or (auth.jwt() -> 'app_metadata' ->> 'campostock_role') is distinct from 'supervisor'
    then
        raise insufficient_privilege using message = 'supervisor_role_required';
    end if;

    if p_order_id is null or p_decision is null or p_decision not in ('APPROVED', 'REJECTED') then
        raise invalid_parameter_value using message = 'invalid_decision';
    end if;

    select o.* into v_order from public.orders as o where o.id = p_order_id for update;
    if not found then
        raise sqlstate 'PT404' using message = 'order_not_found';
    end if;

    if v_order.status = p_decision then
        return to_jsonb(v_order);
    end if;
    if v_order.status <> 'PENDING_APPROVAL' then
        raise sqlstate 'PT409' using message = 'order_already_decided';
    end if;

    if p_decision = 'APPROVED' then
        perform p.sku
        from public.products as p
        join public.order_lines as line on line.sku = p.sku
        where line.order_id = p_order_id
        order by p.sku
        for update of p;

        select line.sku, p.stock into v_short_sku, v_available
        from public.order_lines as line
        join public.products as p on p.sku = line.sku
        where line.order_id = p_order_id and p.stock < line.quantity
        order by line.sku
        limit 1;

        if found then
            raise sqlstate 'PT409' using
                message = 'insufficient_stock',
                detail = jsonb_build_object('sku', v_short_sku, 'available', v_available)::text;
        end if;

        update public.products as p
        set stock = p.stock - line.quantity, updated_at = clock_timestamp()
        from public.order_lines as line
        where line.order_id = p_order_id and line.sku = p.sku;
    end if;

    v_decided_at := clock_timestamp();
    update public.orders as o
    set status = p_decision,
        decided_at = v_decided_at,
        decided_by = v_supervisor_id,
        updated_at = v_decided_at
    where o.id = p_order_id
    returning o.* into v_order;

    return to_jsonb(v_order);
end;
$$;

create function public.adjust_stock(p_sku text, p_difference integer)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_product public.products;
begin
    if auth.uid() is null
        or (auth.jwt() -> 'app_metadata' ->> 'campostock_role') is distinct from 'admin'
    then
        raise insufficient_privilege using message = 'admin_role_required';
    end if;

    if p_sku is null or p_sku = '' or p_difference is null then
        raise invalid_parameter_value using message = 'invalid_stock_adjustment';
    end if;

    update public.products as p
    set stock = greatest(0, p.stock::bigint + p_difference)::integer, updated_at = clock_timestamp()
    where p.sku = p_sku
    returning p.* into v_product;

    if not found then
        raise sqlstate 'PT404' using message = 'product_not_found';
    end if;

    return to_jsonb(v_product);
end;
$$;

revoke execute on function public.submit_order(text, text, timestamptz, jsonb)
    from public, anon, authenticated, service_role;
revoke execute on function public.decide_order(text, text) from public, anon, authenticated, service_role;
revoke execute on function public.adjust_stock(text, integer) from public, anon, authenticated, service_role;

grant execute on function public.submit_order(text, text, timestamptz, jsonb) to authenticated;
grant execute on function public.decide_order(text, text) to authenticated;
grant execute on function public.adjust_stock(text, integer) to authenticated;

commit;
