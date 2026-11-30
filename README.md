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

## Pruebas

GitHub Actions ejecuta `:core:domain:test` y `testDebugUnitTest`. Con un emulador o dispositivo
Android conectado, `connectedDebugAndroidTest` ejecuta las pruebas de Compose, Room y Keystore.
