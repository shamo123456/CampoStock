# Unidad 1. Arquitectura avanzada y modularización

Guion de estudio y sustentación con CampoStock como caso práctico. Las ideas para cada diapositiva aparecen antes del guion oral. El ejemplo del pedido reúne los conceptos al final.

## 1. Clean Architecture y la regla de dependencias

**Para la diapositiva**

- Presentación, dominio y datos tienen responsabilidades distintas.
- Los detalles externos dependen de los contratos internos.
- El sentido de una llamada y el de una dependencia de código pueden diferir.

**Guion oral**

Pensemos en una regla como «descontar unidades cuando se aprueba un pedido». La regla pertenece al negocio y el significado de aprobar un pedido se conserva aunque cambiemos de pantalla o de motor de base de datos. Clean Architecture organiza el software para proteger esas decisiones. El dominio representa las políticas y los casos de uso. La presentación traduce entradas del usuario en acciones y resultados en información visible. Los adaptadores de datos traducen y ejecutan operaciones sobre bases de datos o servicios.

La regla de dependencias se lee en el código fuente. Una política de dominio conoce sus modelos y los contratos que necesita. Un adaptador externo puede importar esos contratos e implementarlos. Durante la ejecución, el caso de uso puede invocar una operación que termina en una base de datos. Esa llamada llega al adaptador mediante la interfaz. Si dibujamos el recorrido de la ejecución y después el de los imports, las flechas pueden apuntar en sentidos distintos.

Esta separación permite probar una política con una implementación en memoria. También acota qué piezas deben revisarse cuando cambia un formato de transporte o cuando cambia una regla del negocio. La cantidad de paquetes y módulos se decide según las fronteras que el proyecto necesita. [Robert C. Martin, The Clean Architecture](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html)

## 2. Modularización por funcionalidad y módulos compartidos

**Para la diapositiva**

- Un módulo Gradle declara su propio límite de compilación y dependencias.
- `feature` agrupa capacidades como acceso, catálogo y pedidos.
- `core` comparte contratos, infraestructura y componentes visuales.
- `app` ensambla la aplicación y coordina la navegación principal.

**Guion oral**

La organización por funcionalidad agrupa las piezas que cambian juntas para atender una capacidad del usuario. Cuando cambia el formulario de entrada, el punto de partida es la funcionalidad de acceso. Cuando cambia la consulta del catálogo, el punto de partida es catálogo. Dentro de cada capacidad siguen existiendo responsabilidades de presentación, negocio y datos. Un proyecto puede colocar las tres dentro de los límites de cada funcionalidad o compartir capas entre varias cuando comparten modelos y operaciones.

Gradle permite que una decisión de diseño se vuelva comprobable. Un paquete nos ayuda a localizar código. Un subproyecto Gradle tiene su propio archivo de construcción y necesita declarar qué otros módulos puede usar. El archivo `settings.gradle.kts` incluye los subproyectos del conjunto y cada `build.gradle.kts` declara las dependencias que le corresponden. Así se puede revisar si la presentación se mantiene del lado de los contratos y en qué punto se vuelven a reunir los adaptadores.

Los módulos comunes tienen un propósito concreto. `core:network` reúne comunicación con servicios y adaptación del protocolo. `core:security` reúne mecanismos de seguridad reutilizables, como el almacenamiento protegido de una sesión. `core:ui` concentra el tema y convenciones visuales. El módulo de aplicación conoce las funcionalidades que integra y decide cómo se conectan en el producto. Los límites son útiles cuando reducen dependencias entre funcionalidades y permiten trabajar o probar una parte de forma aislada. [Android Developers, patrones de modularización](https://developer.android.com/topic/modularization/patterns)

## 3. SOLID aplicado al diseño de capas

**Para la diapositiva**

- S · Responsabilidad única.
- O · Abierto a extensión, cerrado a modificación.
- L · Sustitución de Liskov.
- I · Segregación de interfaces.
- D · Inversión de dependencias.

**Guion oral**

La **responsabilidad única** pide reunir lo que cambia por el mismo motivo. La presentación de un pedido puede cambiar por una decisión de experiencia de usuario. La validación de sus líneas puede cambiar por una regla de ventas. Una consulta SQL puede cambiar por la estructura del almacenamiento. Al darles responsabilidades distintas, cada cambio tiene un lugar claro y una forma de probarlo.

El principio **abierto/cerrado** pregunta qué variaciones ya conocemos y podemos permitir mediante extensión. Si un caso de uso depende de un contrato de pedidos, podemos incorporar otro adaptador para un contexto que lo necesita y mantener el algoritmo del caso de uso. La estabilidad del contrato importa tanto como tener una interfaz. Si cambia la propia política comercial, corresponde revisar el módulo que la expresa.

La **sustitución de Liskov** exige preservar el comportamiento que el cliente puede esperar del contrato. Dos repositorios con la misma firma pueden comportarse de formas distintas. Si el contrato exige que una operación con datos inválidos devuelva un resultado de rechazo, cualquier sustituto debe respetar ese resultado y las condiciones de escritura esperadas. Una prueba que usa un repositorio falso funciona como evidencia del comportamiento que esa prueba modela.

La **segregación de interfaces** pide que cada consumidor tenga acceso a las operaciones que necesita. Una pantalla que consulta productos y un formulario que inicia sesión tienen necesidades distintas. Separar los contratos de inventario y autenticación ofrece límites entendibles y hace más sencillo construir dobles de prueba.

La **inversión de dependencias** permite que la política use una abstracción propia del límite del dominio y que los detalles técnicos se adapten a ella. Imaginemos un caso de uso que recibe `OrdersRepository` por constructor. Un repositorio de Room implementa el contrato y un punto de composición le entrega esa implementación al caso de uso o al componente que lo construye. El contrato establece el límite de código y la inyección establece cómo se conectan los objetos en ejecución. [Robert C. Martin, Solid Relevance](https://blog.cleancoder.com/uncle-bob/2020/10/18/Solid-Relevance.html)

## 4. Dominio puro, repositorios y casos de uso

**Para la diapositiva**

- Los modelos expresan conceptos del negocio.
- Los repositorios declaran operaciones a través de contratos.
- Cada caso de uso representa una intención concreta.
- Kotlin/JVM permite probar reglas fuera de Android.

**Guion oral**

En el dominio definimos el vocabulario con el que razona la aplicación. Un `Order` tiene líneas y estado, y un `Product` tiene stock. Un resultado como `InsufficientStock` puede incluir el código del producto y las unidades disponibles. La presentación recibe ese dato y decide en qué idioma y con qué componente mostrará el mensaje. Así, el resultado sigue siendo útil para cualquier interfaz.

Un repositorio es la entrada a un conjunto de datos u operaciones del negocio. Su contrato expresa lo que necesita el consumidor, como observar pedidos o guardar un pedido pendiente. El caso de uso expresa una intención y ordena los pasos que corresponden a esa operación. Un caso de uso de envío valida el rol y las líneas antes de delegar la escritura. Uno de consulta puede coordinar la lectura o normalizar sus criterios. La capa de dominio de la guía de Android es una forma de encapsular lógica reutilizable o suficientemente compleja para separarla del estado de pantalla. [Android Developers, capa de dominio](https://developer.android.com/topic/architecture/domain-layer)

En el enfoque de esta unidad, «puro» significa independiente de la plataforma Android y de los adaptadores concretos. Una biblioteca Kotlin/JVM puede emplear corrutinas para describir lecturas observables y operaciones suspendidas. Un caso de uso que recibe el contrato por constructor se puede llamar en una prueba con datos controlados. Por ejemplo, podemos comprobar que un rol ajeno al envío recibe `Forbidden` y que el repositorio permanece sin operaciones de escritura.

## 5. Datos, DTO, Room y mapeadores

**Para la diapositiva**

- DTO para la información transportada por la API.
- Entidades Room para tablas y DAO para consultas y escrituras.
- Mapeadores para convertir entre datos técnicos y modelos del negocio.
- Transacción para cambios que deben confirmarse en conjunto.

**Guion oral**

Una misma operación usa representaciones diferentes según la frontera que cruza. Un DTO de red sigue el contrato del servicio y puede enviar identificadores, cantidades y marcas de tiempo. Una entidad Room sigue la forma de la tabla, con claves y columnas que permiten consultas y actualizaciones. El modelo de dominio expresa el significado de un pedido, sus estados y sus líneas. Cada representación puede evolucionar según el motivo por el que existe. [Robert C. Martin, datos que cruzan fronteras](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html)

Room se apoya en SQLite. La entidad describe qué se guarda, el DAO declara las operaciones de acceso y la clase de base de datos proporciona el DAO. Cuando el repositorio observa una consulta de Room, puede transformar cada emisión antes de exponerla al resto de la aplicación. Un mapeador de entrada puede reunir los registros de pedido y líneas en un `Order` y convertir un texto almacenado en un `OrderStatus`. En la otra dirección puede extraer del objeto sus filas correspondientes. [Android Developers, persistencia local con Room](https://developer.android.com/training/data-storage/room)

La disponibilidad de inventario ilustra por qué el adaptador también protege la consistencia. Si una operación modifica el estado del pedido y descuenta unidades, interesa que ambas escrituras formen una sola transacción. La validación previa mejora la respuesta al usuario. La validación dentro de la operación de escritura tiene acceso a los datos vigentes y protege el cambio conjunto.

## 6. Inyección de dependencias y navegación principal

**Para la diapositiva**

- Los constructores declaran lo que necesitan.
- El módulo `app` compone implementaciones y ViewModels.
- Koin registra definiciones y resuelve instancias con parámetros.
- El grafo raíz coordina pantallas y rutas.

**Guion oral**

Inyectar una dependencia significa entregar a un objeto aquello que usa. Si un ViewModel recibe un repositorio por constructor, su clase indica con claridad qué necesita y puede instanciarse en una prueba con un sustituto. En un proyecto pequeño podemos construir el grafo a mano. Un contenedor permite centralizar esas decisiones y trabajar con el ciclo de vida que requiere cada objeto. Hilt ofrece integración con Android sobre Dagger. Koin ofrece definiciones de módulos y formas de resolver las dependencias desde Android y Compose. [Android Developers, inyección de dependencias](https://developer.android.com/training/dependency-injection), [Android Developers, Hilt](https://developer.android.com/training/dependency-injection/hilt-android), [Koin, ViewModel y parámetros](https://insert-koin.io/docs/reference/koin-core/viewmodel/)

Conviene localizar el ensamblaje donde conocemos todas las partes. La clase `Application` puede iniciar el contenedor, y las definiciones registran cómo crear adaptadores y ViewModels. El alcance define cuánto tiempo se conserva una instancia. Cuando termina una sesión, liberar sus instancias permite cerrar el ciclo de vida del estado y de los recursos que utiliza. [Koin, inicio en Android](https://insert-koin.io/docs/reference/koin-android/start/)

La navegación raíz es otra responsabilidad del ensamblaje. Un grafo define destinos y cómo se transita entre ellos. La pantalla de una funcionalidad puede recibir una acción como `onSubmit` o `onNavigate`. La parte que aloja la pantalla decide qué hacer con esa acción y qué ruta mostrar. Esta división facilita usar una pantalla en una prueba o en otro contenedor. [Android Developers, módulos de aplicación](https://developer.android.com/topic/modularization/patterns#app_modules)

## 7. Presentación con UDF, estado y efectos

**Para la diapositiva**

- UDF · La UI recibe estado y emite acciones que procesa el ViewModel.
- `UiState` agrupa valores relacionados y `StateFlow` expone el valor actual.
- Un aviso de confirmación es un efecto de presentación.
- `Channel` entrega cada elemento a un receptor y `SharedFlow` difunde emisiones.

**Guion oral**

Compose describe la interfaz a partir de valores. Consideremos el botón para guardar un pedido. La pantalla recibe si hay una operación en curso y usa ese dato para habilitar o deshabilitar el botón. Cuando el usuario pulsa, la pantalla llama al callback correspondiente. El ViewModel procesa la solicitud, ejecuta la operación y actualiza el estado. Compose observa ese estado y puede recomponer la parte que lo lee. El flujo unidireccional, o UDF, hace explícitos los pasos del ciclo. [Android Developers, arquitectura de UI en Compose](https://developer.android.com/develop/ui/compose/architecture)

`UiState` es el nombre habitual para el conjunto de datos necesarios para dibujar una pantalla o una parte de ella. Podemos agrupar en una misma clase datos estrechamente relacionados, como si se está guardando y qué pedidos se están decidiendo. Los estados que cambian por motivos independientes pueden exponerse por separado. En el ViewModel, una forma de preservar la propiedad del estado es guardar un `MutableStateFlow` privado y exponer su vista de solo lectura. Un `StateFlow` requiere valor inicial y una nueva suscripción recibe el valor actual. Si llegan varias actualizaciones más rápido de lo que el observador puede leerlas, este retoma con la más reciente. [Kotlin, StateFlow](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/-state-flow/)

En Android, `collectAsStateWithLifecycle()` convierte el flujo en estado para Compose y ajusta la recolección al ciclo de vida. Los datos que necesitan sobrevivir el cierre del proceso requieren una fuente persistente. Por ejemplo, tras volver a abrir la aplicación, la lista de pedidos guardados puede reconstruirse desde Room. [Android Developers, estado y Compose](https://developer.android.com/develop/ui/compose/state)

Pulsar Guardar es una acción de entrada. El pedido que queda en la lista es un dato persistido que puede observarse tantas veces como sea necesario. Un aviso breve de confirmación es un efecto de presentación. Esta distinción ayuda a elegir el mecanismo de entrega y evita tratar como historial de eventos un flujo cuyo propósito es representar el estado actual.

Un `Channel` conecta emisores y receptores entre corrutinas. Se le puede dar capacidad de búfer para retener temporalmente elementos pendientes. Al exponerlo mediante `receiveAsFlow()`, cada elemento se asigna a un solo recolector. Un `SharedFlow` difunde emisiones a sus suscriptores y permite configurar cuántas emisiones recientes recibe un suscriptor nuevo con `replay`. Ambos son mecanismos de memoria. El tratamiento de cancelaciones y la duración de los emisores y recolectores importan al diseñar efectos. [Kotlin, Channel](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.channels/-channel/), [Kotlin, receiveAsFlow](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/receive-as-flow.html), [Kotlin, SharedFlow](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/-shared-flow/)

Si la consecuencia debe reconstruirse de manera fiable cuando la UI vuelve a estar disponible, se modela mediante estado y se persiste según corresponda. Si es un efecto secundario breve y existe un único componente que lo presenta, un canal puede servir para comunicarlo. El mensaje de confirmación puede desaparecer de la pantalla y el pedido sigue figurando en la lista. [Android Developers, eventos de UI](https://developer.android.com/topic/architecture/ui-layer/events)

## 8. Aplicación verificada en CampoStock

**Para la diapositiva**

- Funcionalidades de acceso, catálogo y pedidos, con dominio y datos compartidos.
- `app` inicia Koin y compone el grafo raíz.
- Registrar valida disponibilidad. Aprobar vuelve a validarla y descuenta stock.
- Room conserva el pedido. La UI observa los cambios y muestra avisos puntuales.

**Estructura para proyectar**

```text
:app                     Koin, navegación raíz, Inicio y Perfil
:feature:auth            Acceso y AuthViewModel
:feature:catalog         Catálogo y tarjetas de producto
:feature:orders          Carrito, Pedidos y OrdersViewModel
:core:domain             Modelos, contratos y casos de uso
:core:data               Room, repositorios locales y mapeadores
:core:network            API de Supabase, DTO y mapeo remoto
:core:security           Almacenamiento cifrado de la sesión
:core:ui                 Tema y formato de precios
```

```mermaid
flowchart LR
    Cart["Carrito"] -->|"Guardar"| VM["OrdersViewModel"]
    VM --> UseCase["SubmitOrderUseCase"]
    UseCase --> Repo["RoomOrdersRepository"]
    Repo -->|"Valida y guarda pendiente"| DB[("Room")]
    DB -->|"Pedidos observables"| VM
    VM -->|"Estado y efecto de confirmación"| App["Navegación y pantallas"]
```

Las flechas del diagrama describen el recorrido en ejecución. `SubmitOrderUseCase` importa el contrato `OrdersRepository`, que implementa `RoomOrdersRepository`. [Configuración de módulos](../../settings.gradle.kts), [Contrato de pedidos](../../core/domain/src/main/kotlin/com/campostock/domain/repository/OrdersRepository.kt), [Repositorio Room](../../core/data/src/main/java/com/campostock/data/repository/RoomRepositories.kt)

**Guion oral**

En CampoStock las funcionalidades de acceso, catálogo y pedidos tienen módulos propios. El dominio Kotlin/JVM y el acceso a datos locales se comparten. `CampoStockApplication` inicia Koin y `CampoStockModule` registra cómo crear cada ViewModel con los repositorios y parámetros del modo activo. `MainActivity` muestra el acceso o la aplicación según la sesión en modo conectado y declara las rutas de Inicio, Catálogo, Pedidos, Carrito y Perfil. Perfil se mantiene en `app`. El acceso conectado utiliza cuentas de demostración preparadas previamente en Supabase. [Inicio de Koin](../../app/src/main/java/com/campostock/app/CampoStockApplication.kt), [Composición de objetos](../../app/src/main/java/com/campostock/app/CampoStockModule.kt), [Rutas y sesión](../../app/src/main/java/com/campostock/app/MainActivity.kt)

Sigamos un pedido de cuatro unidades de un producto con diez en stock. `CartScreen` comunica el clic al ViewModel, que marca la operación como en curso y ejecuta `SubmitOrderUseCase`. El caso de uso exige el rol Vendedor y verifica que las líneas sean válidas. El repositorio de Room comprueba la cantidad disponible y guarda el pedido pendiente junto con sus líneas. En modo conectado también inserta un registro en la cola local de envíos. Tras guardar, las diez unidades siguen disponibles. El ViewModel limpia el carrito y emite `OrderEvent.Saved` mediante un `Channel`. La raíz de Compose puede abrir Pedidos desde el carrito y mostrar el aviso. La lista se actualiza desde el flujo observable del repositorio. [Carrito](../../feature/orders/src/main/java/com/campostock/feature/orders/CartScreen.kt), [Estado y eventos de pedidos](../../feature/orders/src/main/java/com/campostock/feature/orders/OrdersViewModel.kt), [Caso de uso de envío](../../core/domain/src/main/kotlin/com/campostock/domain/usecase/SubmitOrderUseCase.kt), [Mapeadores Room](../../core/data/src/main/java/com/campostock/data/local/RecordMappings.kt)

Cuando el Supervisor aprueba, se vuelve a consultar el stock. En modo local, `DecideOrderUseCase` delega al repositorio Room y este confirma juntos el descuento y el cambio de estado. En modo conectado, `ConnectedWorkspace` llama al servicio y la función `decide_order` comprueba el rol, el estado pendiente y la disponibilidad en Supabase. Si quedan diez unidades, la aprobación deja seis. Si otro pedido consumió siete antes, quedan tres y la aprobación devuelve un resultado de stock insuficiente. En presentación, `OrdersViewModel` publica varios `StateFlow`, entre ellos el carrito y `OrderActionsUiState`. `MainActivity` los observa para actualizar las pantallas. [Caso de uso de decisión](../../core/domain/src/main/kotlin/com/campostock/domain/usecase/DecideOrderUseCase.kt), [Coordinación en modo conectado](../../app/src/main/java/com/campostock/app/sync/ConnectedWorkspace.kt), [Adaptador remoto](../../core/network/src/main/kotlin/com/campostock/network/SupabaseWorkspace.kt), [Reglas de pedidos en Supabase](../../supabase/migrations/20261130150000_inventario_y_pedidos.sql)

## Preguntas para estudiar

1. **¿Cómo puede el dominio llamar a un repositorio sin conocer Room?** El caso de uso conoce el contrato `OrdersRepository`. El adaptador Room lo implementa y el ensamblaje le entrega al consumidor la implementación adecuada. La llamada llega a Room en ejecución y la dependencia en el código apunta al contrato del dominio.

2. **¿Cuál es la diferencia entre capa y módulo?** Una capa define un tipo de responsabilidad. Un módulo Gradle define una unidad de compilación y declara sus dependencias. Una capa como presentación puede abarcar varios módulos de funcionalidad. En CampoStock el dominio se concentra en un módulo que varias funcionalidades utilizan.

3. **¿Qué principio SOLID ilustra recibir un repositorio por constructor?** Si el caso de uso depende de un contrato de dominio implementado por el adaptador técnico, ilustra inversión de dependencias. El constructor hace explícita la inyección y permite entregar un repositorio falso en una prueba. El sustituto tiene que conservar el comportamiento del contrato en los escenarios que se prueban.

4. **¿Por qué usar StateFlow para los pedidos y un Channel para la confirmación?** Los pedidos representan datos observables y el estado actual debe estar disponible cuando se vuelve a abrir la pantalla. La confirmación es un aviso puntual dirigido al recolector que controla los efectos de pantalla. Room conserva el pedido, incluso al terminar el proceso.

5. **¿Dónde se valida y cuándo se descuenta el stock de un pedido?** El registro comprueba disponibilidad y guarda el pedido pendiente con el stock intacto. Al aprobar, la operación vuelve a verificar el stock vigente y confirma juntos la deducción y el nuevo estado. Un rechazo conserva el stock.
