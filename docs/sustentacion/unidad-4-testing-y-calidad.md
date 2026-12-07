# Unidad 4. Testing y calidad

## 1. Qué demuestra cada tipo de prueba

**Para la diapositiva**

- Unitaria JVM · regla comprobada con dependencias controladas.
- Integración · colaboración entre componentes reales.
- UI instrumentada · interacción observable en Android.

**Guion oral**

Empiezo preguntando qué comportamiento quiero demostrar. Para comprobar un límite de cantidad, puedo llamar al caso de uso con datos fijos y verificar el resultado en la JVM. Si la pregunta es si una operación guarda y recupera un pedido, conviene ejecutar el repositorio con la base de datos real de prueba. Si quiero comprobar qué mensaje ve una persona después de pulsar un botón, necesito montar la pantalla e interactuar con ella en Android. Las pruebas pequeñas suelen ser rápidas y precisas para localizar fallos. Las de integración y UI cubren más piezas a la vez y suelen requerir más preparación. [Estrategia de pruebas para Android](https://developer.android.com/training/testing/fundamentals/strategies)

## 2. JUnit y dobles de prueba

**Para la diapositiva**

- JUnit ejecuta los casos y evalúa las aserciones.
- Mockito y MockK configuran respuestas y verifican llamadas.
- Un fake implementa la interfaz con lógica de prueba.

**Guion oral**

Con JUnit defino un método `@Test` y organizo el caso en tres pasos. Primero preparo entradas y dependencias. Luego ejecuto la operación. Al final uso una aserción para comparar el resultado real con el esperado. Si el contrato prevé una excepción, `assertThrows` me permite acotar la llamada y revisar el tipo de error. Si la aplicación representa un error con un resultado tipado, comparo ese valor como cualquier otra salida. [JUnit 4 y `@Test`](https://junit.org/junit4/javadoc/latest/org/junit/Test.html)

Si la operación depende de un repositorio, puedo configurar su respuesta con `when` y `thenReturn` en Mockito o con `every` en MockK. MockK ofrece `coEvery` y `coVerify` para funciones suspendidas. Un fake en memoria sirve cuando la prueba necesita conservar cambios o emitir actualizaciones. Verifico una interacción cuando forma parte del contrato, como comprobar que el repositorio recibió una sola solicitud. Las verificaciones de llamadas internas pueden volver frágil una prueba que debería tolerar una reorganización del código. [API de Mockito](https://github.com/mockito/mockito/blob/main/mockito-core/src/main/java/org/mockito/Mockito.java), [MockK](https://mockk.io/)

## 3. Casos de uso y mappers

**Para la diapositiva**

- Caso feliz · entrada válida, resultado y efecto esperado.
- Caso de error · regla incumplida o dependencia fallida.
- Mapper · campos, tipos, unidades y conversión inválida.

**Guion oral**

En un caso de uso elijo un escenario feliz y errores que representen decisiones distintas. Si una solicitud válida se guarda, reviso qué resultado devuelve y qué datos se entregan al repositorio. Si la cantidad excede el stock, verifico qué error recibe la persona y que el pedido siga en el estado esperado. También pruebo los límites de la regla, como pedir exactamente la cantidad disponible. Cuando la dependencia lanza un error, verifico si el contrato lo propaga o lo traduce a un resultado de dominio.

Un mapper transforma una representación de datos en otra. Puedo probarlo con un registro de entrada y un objeto de salida explícito. En un pedido conviene revisar que los céntimos sigan siendo céntimos, que se conserven los campos del cliente y que cada línea quede vinculada al pedido correcto. Si el conversor recibe un estado desconocido, verifico la reacción que definió el contrato. Una prueba de ida y vuelta ayuda si la conversión es reversible. Afirmar cada campo importante por separado puede detectar errores que dos conversiones inversas ocultan entre sí.

## 4. ViewModels, coroutines y StateFlow

**Para la diapositiva**

- `runTest` y `StandardTestDispatcher` controlan el tiempo virtual.
- `runCurrent()` ejecuta trabajo programado para el instante actual.
- `value` para un estado puntual. Recolección o Turbine para transiciones.

**Guion oral**

Cuando un ViewModel ejecuta trabajo en `viewModelScope`, parte de la lógica quedará en cola. En una prueba JVM sustituyo `Dispatchers.Main` por un `StandardTestDispatcher`, dejo que las coroutines de prueba compartan el mismo programador y restauro `Main` al terminar. `runCurrent()` ejecuta lo que toca en el instante virtual actual. `advanceTimeBy` permite avanzar un intervalo, y `advanceUntilIdle` procesa el trabajo pendiente que queda en el programador. Si quiero observar primero el estado de carga, avanzo en pasos y controlo cuándo termina la dependencia. Dormir el hilo introduce tiempo real y hace que el resultado dependa de la velocidad de la máquina. [Pruebas de coroutines en Android](https://developer.android.com/kotlin/coroutines/test)

`StateFlow` conserva un valor actual. Leo `.value` si quiero comprobar el estado en un punto concreto. Si importa lo que recibe un observador, inicio la recolección antes de disparar la acción y aserto las emisiones. Turbine permite esperarlas con `awaitItem()`. `StateFlow` combina valores iguales y un observador lento puede saltarse actualizaciones rápidas, así que separo los cambios relevantes con una suspensión controlada. Si el flujo se activa al suscribirse mediante `stateIn` con `SharingStarted.WhileSubscribed`, mantengo un recolector activo incluso cuando las aserciones consultan `.value`. Los flujos que viven durante toda la prueba necesitan una recolección que se cancele al cerrar el caso. [Pruebas de Flow](https://developer.android.com/kotlin/flow/test), [API de `StateFlow`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/-state-flow/), [Turbine](https://github.com/cashapp/turbine)

## 5. Pruebas de UI con Compose

**Para la diapositiva**

- `ComposeTestRule` monta la pantalla.
- Semántica · localizar, actuar y comprobar.
- La consigna pide al menos tres pruebas de UI.

**Guion oral**

Una prueba de Compose prepara una pantalla con un estado conocido, encuentra nodos por su semántica y simula acciones. Puedo identificar un campo con `onNodeWithTag`, escribir con `performTextInput` y comprobar con `assertIsDisplayed` que el mensaje esperado se ve. Un texto visible sirve para verificar lo que lee la persona. Una etiqueta estable ayuda a localizar un control cuando su texto depende de los datos o del idioma. La regla sincroniza las acciones y aserciones con Compose. Si una tarea externa sigue trabajando, puedo controlar esa dependencia con un fake o sincronizar explícitamente la condición esperada. Para cumplir el mínimo conviene identificar tres comportamientos observables y ejecutar sus casos en un emulador o dispositivo. [API de pruebas de Compose](https://developer.android.com/develop/ui/compose/testing/apis), [Sincronización en Compose](https://developer.android.com/develop/ui/compose/testing/synchronization)

## 6. Cómo leer la cobertura de JaCoCo

**Para la diapositiva**

- Líneas e instrucciones ejecutadas.
- Ramas ejecutadas de las decisiones.
- Porcentaje = cubiertas ÷ total del contador × 100.

**Guion oral**

JaCoCo registra qué partes del bytecode se ejecutan. Luego cruza esos datos con las clases compiladas para generar el informe. Una línea se cuenta como ejecutada cuando se alcanza al menos una instrucción asociada. Si ejecuté 9 de 12 líneas medibles obtengo 75 %. Si una decisión tiene dos ramas y solo recorrí una, esa decisión queda al 50 % aunque la línea del `if` aparezca cubierta. El contador de ramas comprende las salidas de decisiones compiladas como `if` y `switch`. Los caminos de excepción quedan fuera de ese contador y se comprueban con casos explícitos. [Contadores de JaCoCo](https://www.jacoco.org/jacoco/trunk/doc/counters.html)

Para interpretar el porcentaje digo qué módulos y clases entran en el denominador y con qué pruebas se generó. La referencia de la consigna es aproximadamente 60–70 % en dominio y presentación. Para detectar un hueco, abro el detalle de la clase y elijo una rama por su relevancia, como el rechazo de una operación con un rol incorrecto. La cobertura indica ejecución. La calidad de la aserción determina si ese recorrido detectaría un resultado incorrecto.

## 7. CPU y memoria con Android Profiler

**Para la diapositiva**

- Repetir la misma navegación y registrar un intervalo comparable.
- CPU · actividad, hilos y duración del trabajo.
- Memoria · tendencia, asignaciones y objetos retenidos.

**Guion oral**

Una prueba responde si ocurrió el comportamiento esperado. El profiling mide qué recursos utiliza la app mientras la operamos. Para la captura preparo una sesión en Android Studio, anoto dispositivo y variante, y recorro la misma secuencia varias veces con un mismo conjunto de datos. En CPU registro una traza del sistema y ubico los intervalos de navegación para examinar el hilo principal, los tiempos de renderizado y la actividad de los demás hilos. Las llamadas de métodos pueden investigarse con muestreo o con una grabación instrumentada. El muestreo reduce la sobrecarga durante la captura, y la instrumentación ofrece llamadas más detalladas con un costo adicional. [Traza del sistema](https://developer.android.com/studio/profile/cpu-profiler), [Grabación de métodos Java y Kotlin](https://developer.android.com/studio/profile/record-java-kotlin-methods)

En memoria comparo el nivel antes del recorrido y tras varias repeticiones. Para localizar objetos creados durante la navegación registro asignaciones Java/Kotlin. Si sospecho que quedan objetos vivos después de cerrar la pantalla, examino un volcado del heap y reviso qué referencias los retienen. Un pico puede corresponder a imágenes, caché o trabajo temporal. Una subida persistente tras recorridos comparables amerita investigar. Para la sustentación guardo una captura de CPU y otra de memoria con la secuencia medida, el número de repeticiones y una observación que se pueda comprobar en cada gráfica. [Grabación de asignaciones](https://developer.android.com/studio/profile/record-java-kotlin-allocations), [Volcado del heap](https://developer.android.com/studio/profile/capture-heap-dump)

## 8. Aplicación comprobable a CampoStock

**Para la diapositiva**

- 24 pruebas JVM ejecutadas localmente en los módulos del informe.
- Líneas cubiertas · dominio 70,0 % y presentación 83,5 %.
- Cuatro casos Compose escritos. Ejecución con Android y capturas Profiler por verificar.

**Guion oral**

La ejecución local que alimentó el informe incluyó 10 pruebas de dominio, 7 de autenticación y 7 de pedidos. Los casos de uso comprueban, entre otras cosas, la normalización de consultas, la propagación de fallos del repositorio y las restricciones por rol. Las pruebas de ViewModels usan `StandardTestDispatcher`, controlan la ejecución con `runCurrent()` y comprueban estados de `StateFlow` mediante `.value`. La suite de pedidos también recoge eventos puntuales con `first()`. Las dependencias de estas pruebas son dobles escritos a mano. La aplicación de MockK o Mockito queda por demostrar. Un ejemplo disponible para ampliar las pruebas de mappers es `OrderRecord.toDomain()`, que reconstruye el pedido y convierte el estado con `OrderStatus.valueOf`. [Pruebas de lectura](../../core/domain/src/test/kotlin/com/campostock/domain/usecase/ReadUseCasesTest.kt), [pruebas de escritura](../../core/domain/src/test/kotlin/com/campostock/domain/usecase/WriteOrderUseCasesTest.kt), [pruebas de autenticación](../../feature/auth/src/test/kotlin/com/campostock/feature/auth/AuthViewModelTest.kt), [pruebas de pedidos](../../feature/orders/src/test/kotlin/com/campostock/feature/orders/OrdersViewModelTest.kt), [mappers de Room](../../core/data/src/main/java/com/campostock/data/local/RecordMappings.kt)

El XML de dominio marca 56 de 80 líneas y 16 de 20 ramas cubiertas. El de presentación marca 222 de 266 líneas y 74 de 97 ramas. Presentación mide los ViewModels de autenticación y pedidos con sus estados. Las pantallas Compose quedan fuera de ese porcentaje. Los HTML y XML locales están en `build/reports/jacoco-local/domain` y `build/reports/jacoco-local/presentation`. Gradle también tiene la tarea `jacocoCoverageReport` y el workflow está configurado para publicar sus informes. La ejecución integrada de ese workflow queda por verificar con su registro y artefacto. [Configuración JaCoCo](../../build.gradle.kts), [Android CI](../../.github/workflows/android_ci.yml), [instrucciones de ejecución](../../README.md#pruebas)

Hay tres casos Compose en el inicio de sesión, que cubren validación, credenciales incorrectas e inicio correcto, y un caso de filtrado por SKU en catálogo. Para acreditar su ejecución hace falta el resultado de `connectedDebugAndroidTest` en un emulador o dispositivo. Las capturas de Profiler requieren otra sesión. Una secuencia repetible para CampoStock es abrir catálogo, buscar un SKU, agregar un producto al carrito, abrir el carrito y volver al catálogo con el mismo estado inicial en cada vuelta. [Pruebas de inicio de sesión](../../app/src/androidTest/java/com/campostock/app/SignInScreenTest.kt), [prueba de catálogo](../../app/src/androidTest/java/com/campostock/app/CatalogScreenTest.kt)

## Preguntas para estudiar

1. **¿Cuándo usarías un fake y cuándo un mock?** Usaría un fake si necesito conservar datos o emitir cambios en memoria. Usaría un mock para controlar una respuesta puntual y verificar interacciones que formen parte del contrato.
2. **¿Cómo comprobarías que el ViewModel muestra carga antes del resultado?** Compartiría el programador de prueba, mantendría suspendida la respuesta con `CompletableDeferred`, ejecutaría el trabajo actual y comprobaría el estado de carga. Después completaría la respuesta y comprobaría el estado final al avanzar el programador.
3. **¿Por qué las coberturas de líneas y ramas pueden ser distintas?** Basta alcanzar una instrucción de una línea para contarla como ejecutada. Cada salida de una decisión suma en el contador de ramas. Una línea cubierta puede contener una condición con una salida pendiente.
4. **¿Qué evidencia presentarías para los tres casos de UI?** Mostraría los métodos de prueba con sus acciones y aserciones, y el informe de ejecución instrumentada con el resultado de cada caso y el dispositivo utilizado.
5. **¿Un pico de memoria al navegar demuestra una fuga?** Un pico describe un aumento durante ese intervalo. Para evaluar una fuga repetiría el recorrido, compararía la memoria en reposo y examinaría qué objetos siguen retenidos tras abandonar la pantalla.
