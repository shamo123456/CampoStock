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

La estructura separa `:core:domain` (modelos, repositorios y casos de uso) de `:core:data`
(Room y repositorios locales); `:app` contiene actualmente la navegación y presentación.
El catálogo y los pedidos de demostración se guardan localmente. Los pedidos nuevos quedan
marcados para sincronización. La conexión remota, los módulos de presentación por feature,
las pruebas y la automatización CI se incorporarán por etapas. Las credenciales y claves
privadas no deben guardarse en el repositorio.

## Desarrollo local

Abrir la carpeta raíz en Android Studio y sincronizar Gradle. El proyecto requiere Android SDK
36 y JDK compatible con Android Gradle Plugin 8.11.2.
