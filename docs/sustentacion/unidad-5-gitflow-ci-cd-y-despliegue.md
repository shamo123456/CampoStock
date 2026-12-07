# Unidad 5. GitFlow, CI/CD y despliegue

**Objetivo de la exposición.** Explicar cómo se organiza el trabajo en ramas, cómo se verifica un cambio automáticamente y qué pasos convierten el código en una versión Android distribuible.

## 1. Control de versiones y revisión

**Para la diapositiva**

- Commit, rama y repositorio remoto.
- `commit` → `push` → pull request → integración.
- Trazabilidad del cambio y revisión entre pares.

**Guion oral**

Git conserva un historial de estados del proyecto. Un *commit* registra un estado, lo relaciona con su historial y permite identificarlo por su hash. Una rama es una referencia móvil al último commit de una línea de trabajo. Cuando hago un commit, actualizo mi rama local. Con `push`, envío al remoto los commits y actualizo la referencia de la rama remota.

Un *pull request* propone integrar una rama de origen en una rama de destino. Permite ver el cambio completo, comentar decisiones de diseño y consultar el resultado de las verificaciones automáticas antes de integrarlo. Si la protección de la rama exige revisión o checks aprobados, esas condiciones se convierten en requisitos para el merge. Así puedo rastrear qué se cambió, por qué se aprobó y qué pruebas se ejecutaron. [GitHub Docs sobre pull requests](https://docs.github.com/en/pull-requests/reference/pull-requests)

## 2. GitFlow y preparación de versiones

**Para la diapositiva**

| Rama | Papel en el modelo |
|---|---|
| `main` | Historial de versiones liberadas. |
| `develop` | Integración del trabajo para la próxima versión. |
| `feature/*` | Desarrollo de una funcionalidad a partir de `develop`. |
| `release/*` | Estabilización de una versión a partir de `develop`. |
| `hotfix/*` | Corrección urgente a partir de la versión publicada. |

**Guion oral**

GitFlow establece de dónde nace cada tipo de rama y adónde regresan sus cambios. Una funcionalidad nace en `develop` y vuelve a esa rama. Cuando el equipo decide preparar una versión, crea una rama `release/*` para corregir errores de estabilización, ajustar la versión y terminar la documentación. Mientras esa versión se estabiliza, `develop` puede recibir trabajo para la siguiente.

Al cerrar una release, el equipo integra la versión en `main`, etiqueta el commit publicado y devuelve a `develop` las correcciones de estabilización. La etiqueta identifica el commit exacto de una versión, por ejemplo `v1.0.0`, mientras que `main` sigue avanzando. Si aparece un defecto urgente en la versión publicada, un `hotfix/*` nace en `main`. La corrección vuelve a `main` para publicarse y se reincorpora al desarrollo para llegar a las versiones futuras. El modelo es útil cuando se necesitan periodos de estabilización separados. A cambio, las ramas largas aumentan la posibilidad de divergencias y el esfuerzo de integración. [Modelo original de Vincent Driessen](https://nvie.com/posts/a-successful-git-branching-model/)

## 3. Integración, entrega y despliegue continuos

**Para la diapositiva**

| Práctica | Qué automatiza o garantiza |
|---|---|
| Integración continua | Integración frecuente y verificación automática. |
| Entrega continua | Una versión validada y preparada para publicar bajo demanda. |
| Despliegue continuo | La publicación automática a producción tras superar las verificaciones. |

**Guion oral**

La integración continua, o CI, es la práctica de integrar cambios pequeños y frecuentes en una rama compartida y verificarlos mediante un build y pruebas automáticas. Si un cambio rompe el build, el equipo recibe una señal temprana y puede acotar qué modificación causó la regresión. Verificar una rama ayuda a detectar errores. La integración se completa al incorporar el cambio a la rama compartida. [Martin Fowler sobre integración continua](https://martinfowler.com/articles/continuousIntegration.html)

La entrega continua procura que exista una versión validada y lista para salir cuando el equipo lo decida. Por ejemplo, un equipo puede generar un AAB firmado y esperar la aprobación para subirlo al canal de pruebas. En despliegue continuo, esa publicación se ejecuta automáticamente cuando el cambio supera todo el proceso. La distinción está en cómo se decide y ejecuta la publicación. [Martin Fowler sobre entrega continua](https://www.martinfowler.com/bliki/ContinuousDelivery.html)

## 4. GitHub Actions y verificación automática

**Para la diapositiva**

- Evento → workflow YAML → job → runner → steps.
- Estilo → pruebas → compilación de release → artefactos.
- Checks, registros y trazabilidad por commit.

**Guion oral**

Un *workflow* es un proceso definido en YAML que se activa por eventos como un `push` o un pull request. Se organiza en *jobs*. Cada job se ejecuta en un *runner*, que es la máquina que aporta el entorno de trabajo. Dentro del job, los *steps* ejecutan comandos o acciones reutilizables, como descargar el repositorio o preparar Java. Los filtros del evento determinan qué cambios disparan la ejecución. En un filtro `branches` de `pull_request`, la rama evaluada es la de destino. [Sintaxis de workflows de GitHub Actions](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax)

El orden de las comprobaciones permite detectar problemas temprano. El análisis de estilo comprueba convenciones del código, las pruebas ejercitan comportamientos y el build verifica que la versión se puede empaquetar. Cada etapa aporta una evidencia distinta. Los registros permiten investigar fallos y un *artefacto* conserva archivos producidos por la ejecución, como un informe de cobertura o el paquete Android. El equipo puede vincular el artefacto al commit que lo produjo. La caché cumple otra función. Permite reutilizar archivos como dependencias descargadas para acelerar ejecuciones futuras. [Artefactos de workflows en GitHub Actions](https://docs.github.com/en/actions/concepts/workflows-and-actions/workflow-artifacts)

## 5. Build de release, firma y distribución Android

**Para la diapositiva**

- APK instalable y AAB como formato de publicación.
- Firma, clave privada y keystore.
- Play App Signing y canal de pruebas internas.

**Guion oral**

Un APK es un paquete Android instalable. Un Android App Bundle, o AAB, agrupa el código y los recursos compilados para su publicación. Google Play usa el AAB para generar APK adaptados a las configuraciones de los dispositivos. Por eso una demostración en un emulador puede usar un APK y la entrega para Google Play puede requerir el AAB de release. [Android Developers sobre Android App Bundle](https://developer.android.com/guide/app-bundle)

La firma vincula criptográficamente un paquete a una clave y permite comprobar la integridad del contenido firmado. El *keystore* guarda la clave privada y el alias identifica la entrada que se va a usar. Con Play App Signing, la clave de subida acredita la entrega del AAB a Play y la clave de firma de la app se usa para firmar los APK que recibe el usuario. Un canal de pruebas internas permite distribuir la versión a un grupo autorizado antes de una publicación más amplia. [Android Developers sobre firma de apps](https://developer.android.com/studio/publish/app-signing)

Al automatizar la firma, el proceso recibe el keystore y sus contraseñas desde un almacén de secretos. Base64 convierte el archivo binario en texto mediante una codificación reversible. La protección proviene de restringir el acceso al secreto y a la clave privada. [Uso de secretos en GitHub Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)

## 6. Aplicación en CampoStock

**Para la diapositiva**

- GitFlow en el historial. PR #3 integra `feature/supabase-pedidos` en `develop`.
- `Android CI` verifica estilo, pruebas y cobertura, y genera el AAB.
- La firma depende de cuatro secretos. La publicación en una tienda requiere un paso aparte.

**Guion oral**

CampoStock ofrece un ejemplo de integración en el PR #3, registrado en el commit de merge `fd2bc8a`. La sincronización de pedidos se trabajó en `feature/supabase-pedidos` y se integró en `develop`. En la exposición puedo abrir el PR para relacionar el cambio, la rama base y los commits. Una rama `release/*` y su PR hacia `main` se muestran como evidencia cuando existe una versión preparada de esa forma.

El workflow `Android CI` se activa con pushes a `develop` o `main`, pull requests hacia esas ramas y ejecución manual. El job prepara JDK 17, ejecuta `ktlintCheck`, `testDebugUnitTest` y `jacocoCoverageReport`, y genera el AAB con `bundleRelease`. Publica los informes como `CampoStock-JaCoCo-<SHA>` y el bundle como `CampoStock-signed-<SHA>` o `CampoStock-unsigned-<SHA>`, con retención de 14 días. El nombre permite relacionar cada descarga con la revisión que se compiló. [Workflow de CampoStock](../../.github/workflows/android_ci.yml)

Para firmar, el workflow usa `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` y `ANDROID_KEY_PASSWORD`. Si están disponibles, reconstruye el keystore temporalmente y Gradle usa la configuración de firma de release. Si faltan, genera el artefacto sin firma y lo indica. El workflow termina al subir artefactos a GitHub. La publicación en un canal de distribución se realiza aparte. El modo conectado de CampoStock también requiere pasar la URL y la clave publicable de Supabase al compilar. [Configuración de Gradle](../../app/build.gradle.kts) [Guía de firma de CampoStock](../GITHUB_CI_SETUP.md)

**Evidencia para la defensa.** Mostrar un PR con su rama base y sus commits, la ejecución de Actions que corresponda a la revisión presentada y el artefacto firmado cuando esté disponible. Si la versión aún espera validación o firma, indicar ese estado al presentar los resultados.

## Preguntas para estudiar

1. **¿Qué diferencia hay entre hacer commit, hacer push y abrir un PR?** El commit registra un cambio local. El push publica los commits en una rama remota. El PR propone integrar esa rama en otra y permite revisarla.
2. **¿Por qué las correcciones de una rama `release/*` deben volver a `develop`?** Para que la próxima versión también incluya los arreglos realizados durante la estabilización.
3. **¿Un pipeline que genera un AAB firmado hace despliegue continuo?** Para hablar de despliegue continuo, el proceso debe publicar automáticamente la versión validada. Generar el AAB deja disponible un artefacto para un paso posterior de distribución.
4. **¿Qué evidencia aporta un check de compilación frente a un check de pruebas?** El build muestra que el código se compila y puede empaquetarse en ese entorno. Las pruebas aportan evidencia sobre los comportamientos que ejercitan.
5. **¿Para qué sirven la clave de subida y la clave de firma de la app en Play?** La clave de subida acredita el AAB que se envía. La clave de firma de la app protege los APK distribuidos y permite a Android mantener la identidad de la aplicación al actualizarla.
