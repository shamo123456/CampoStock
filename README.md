# CampoStock

Aplicación Android de demostración para gestión de inventario y pedidos B2B en campo.

## Alcance

- Roles de demostración: vendedor, supervisor y administrador.
- Catálogo, clientes, inventario por almacén, carrito, pedidos y aprobación.
- Datos locales disponibles sin conexión y cola de pedidos para sincronizar.
- Interfaz en español y precios de ejemplo en soles peruanos (S/).
- Sin integración de pagos.

## Tecnologías

CampoStock usa Kotlin, Jetpack Compose, Navigation Compose, ViewModel/StateFlow, Room, Retrofit, OkHttp,
Supabase Auth opcional, DataStore cifrado y GitHub Actions.

La estructura separa `:core:domain` (modelos, repositorios y casos de uso) de `:core:data`
(Room y repositorios locales). `:app` coordina la navegación con rutas tipadas.
`:feature:catalog` contiene el catálogo y `:core:ui` comparte el tema y formato monetario.
`:core:network` implementa Supabase Auth y `:core:security` guarda la sesión cifrada con una
clave de Android Keystore. El catálogo y los pedidos se guardan localmente. Al guardar un
pedido se comprueba el stock. Al aprobarlo se vuelve a comprobar y se descuenta en la misma
transacción que actualiza el estado. La sincronización de pedidos con Supabase está pendiente.

## Desarrollo local

Abrir la carpeta raíz en Android Studio y sincronizar Gradle. El proyecto requiere Android SDK
36 y JDK compatible con Android Gradle Plugin 8.11.2.

## Acceso con Supabase

Sin configuración, la app abre la demostración local con selector de rol. Para probar el
inicio de sesión, crea un proyecto de demostración de Supabase y cuentas de correo confirmadas
en **Authentication → Users**. Asigna a cada cuenta `app_metadata.campostock_role` con un
valor `seller`, `supervisor` o `admin`. Puedes hacerlo desde SQL Editor con la cuenta
propietaria del proyecto, utilizando los correos que creaste.

```sql
update auth.users
set raw_app_meta_data = coalesce(raw_app_meta_data, '{}'::jsonb)
    || jsonb_build_object('campostock_role', 'seller')
where email = 'vendedor@example.com';
```

Define estas variables en el entorno con el que inicias Gradle. Usa la URL HTTPS del proyecto
y la clave **publishable** de Supabase.

```powershell
$env:CAMPOSTOCK_SUPABASE_URL = 'https://<proyecto>.supabase.co'
$env:CAMPOSTOCK_SUPABASE_PUBLISHABLE_KEY = 'sb_publishable_...'
```

El acceso conectado utiliza el rol asignado en Supabase y mantiene una base Room independiente
para cada cuenta. Puedes configurar `CAMPOSTOCK_SUPABASE_CERTIFICATE_PINS` con huellas
SPKI `sha256/...` separadas por comas para el host configurado. Deja las contraseñas y
las claves administrativas fuera del repositorio.

## Base de datos de inventario y pedidos

Con las tres cuentas listas, abre **SQL Editor → New query** en el proyecto de demostración.
Copia el contenido completo de la [migración de inventario y pedidos](supabase/migrations/20261130150000_inventario_y_pedidos.sql)
y ejecútalo una vez. La migración crea las tablas, los permisos por rol y los datos de ejemplo.
La aplicación de la migración en el panel se realiza con la cuenta propietaria del proyecto.

Verifica el resultado en una consulta nueva.

```sql
select
    (select count(*) from public.products) as productos,
    (select count(*) from public.customers) as clientes,
    (select count(*) from public.orders) as pedidos;
```

En un proyecto recién preparado, el resultado es **6 productos, 3 clientes y 0 pedidos**.
El vendedor consulta sus propios pedidos y el supervisor y administrador consultan el
historial. Las escrituras se realizan mediante funciones de la API. Solo el supervisor decide
pedidos y solo el administrador ajusta stock. Reintentar un envío con el mismo ID y contenido
reutiliza el pedido registrado. Repetir una aprobación no vuelve a descontar inventario.

La [prueba SQL](supabase/tests/inventario_y_pedidos.sql) usa datos de prueba dentro de una
transacción que se revierte. La app conectará estas operaciones y la cola offline en la
siguiente etapa.

## Pruebas

GitHub Actions ejecuta `:core:domain:test` y `testDebugUnitTest`. Con un emulador o dispositivo
Android conectado, `connectedDebugAndroidTest` ejecuta las pruebas de Compose, Room y Keystore.
