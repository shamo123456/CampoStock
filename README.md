# CampoStock

Aplicación Android de demostración para gestión de inventario y pedidos B2B en campo.

## Alcance

- Roles de demostración: vendedor, supervisor y administrador.
- Catálogo, clientes, inventario por almacén, carrito, pedidos y aprobación.
- Datos locales disponibles sin conexión y cola de pedidos para sincronizar.
- Interfaz en español y precios de ejemplo en soles peruanos (S/).
- Sin integración de pagos.

## Tecnologías previstas

Kotlin, Jetpack Compose, Navigation Compose, ViewModel/StateFlow, Hilt, Room, WorkManager,
Retrofit/OkHttp, Supabase Auth y Postgres, JUnit/MockK y GitHub Actions.

El esqueleto actual ya usa Jetpack Compose y datos de demostración. La persistencia local,
los flujos por rol, la integración remota y la automatización se incorporarán por etapas.
Las credenciales y claves privadas no deben guardarse en el repositorio.

## Desarrollo local

Abrir la carpeta raíz en Android Studio y sincronizar Gradle. El proyecto requiere Android SDK
36 y JDK compatible con Android Gradle Plugin 8.11.2.
