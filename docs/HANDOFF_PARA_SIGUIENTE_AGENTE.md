# Continuidad del proyecto CampoStock

Este documento conserva el contexto para continuar el desarrollo después de que se reinicie
la máquina. Antes de editar, revisa `git status`, la rama actual y los commits remotos.

## Objetivo del proyecto

Aplicación Android individual para el curso de aplicaciones móviles: gestión de inventario y
pedidos B2B en campo. Nombre **CampoStock**, interfaz en español, moneda **soles peruanos
(S/)**, sin pagos y con datos de demostración. Debe demostrar Clean Architecture, Compose,
API y seguridad, pruebas automatizadas y GitHub Actions.

El usuario pidió que se le consulte **antes de hacer preguntas o decisiones de producto**.
Las opciones ya definidas deben mantenerse: tres roles (vendedor, supervisor y administrador),
catálogo, clientes, stock, pedidos, historial y operación offline cuando sea posible. Es un
prototipo de curso, no un sistema municipal o comercial real.

## Repositorio y Git

- Repositorio privado: `https://github.com/shamo123456/CampoStock`
- Rama de trabajo actual: `develop`
- `main` y `develop` existen en GitHub. El trabajo funcional se hace en `feature/*` y se
  integra a `develop` mediante Pull Request; `release/*` se usa para preparar versiones.
- Último commit remoto al crear esta guía: `1743a1b` (`ci: add Android quality and release workflow`).
- Commit anterior de la app: `4d09592` (`feat: add offline inventory and order workflows`).
- Los cambios deben terminar con commit y `git push`; el disco de la máquina puede reiniciarse.
- No se ha hecho todavía un Pull Request de feature; los commits iniciales se subieron
  directamente a `develop`.

## Estado implementado

- Proyecto renombrado a `com.campostock.app`, con interfaz Jetpack Compose.
- Módulos Gradle actuales: `:app`, `:core:domain` y `:core:data`.
- `:core:domain` contiene modelos Kotlin, contratos de repositorios y casos de uso.
- `:core:data` implementa almacenamiento local con Room, modelos de base de datos, DAO,
  mappers y repositorios. Room introduce algunos datos iniciales de catálogo y pedidos.
- En `:app` hay pantallas demostrativas de inicio, catálogo/búsqueda, pedidos, perfil y carrito.
  Se puede seleccionar cliente y guardar un pedido local. El pedido queda marcado como
  pendiente de sincronización.
- El rol de demostración se cambia desde Perfil. El supervisor puede aprobar/rechazar pedidos
  pendientes; el administrador puede ajustar el stock.
- El selector de rol es temporal en memoria; **no representa autenticación ni control de acceso**.
- El stock y pedidos se guardan en Room. No existe aún una API ni sincronización real.
- La pantalla indica estado offline/datos locales; WorkManager no está implementado todavía.
- Release tiene R8/minificación activados. El manifest bloquea tráfico HTTP claro y backups.
- Dependencias y versiones están centralizadas en `gradle/libs.versions.toml`.

## CI y firma Android

- Workflow: `.github/workflows/android_ci.yml`.
- Se ejecuta en push y Pull Request hacia `develop` y `main` y manualmente.
- Tareas: `ktlintCheck`, `testDebugUnitTest`, `bundleRelease`; sube el AAB como artifact.
- KtLint y `.editorconfig` ya están integrados. `./gradlew.bat ktlintFormat` y
  `./gradlew.bat ktlintCheck` terminaron correctamente en esta máquina.
- **No se ejecutaron** pruebas unitarias ni compilación del AAB en la máquina antes de guardar
  este contexto. Confirma el resultado de Actions en GitHub; no asumir que el build completo
  está verde hasta verlo.
- El workflow produce AAB firmado solo cuando existen los cuatro secretos de repositorio:
  `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
  `ANDROID_KEY_PASSWORD`. Si faltan, intenta producir y publicar un AAB unsigned con aviso.
- El usuario indicó que aún **no ha realizado** la configuración de firma de
  `docs/GITHUB_CI_SETUP.md`; por tanto, no asumir que los secretos existen.
- Nunca agregar keystore, contraseñas, token, `local.properties` o claves administrativas a Git.

## Próximos pasos sugeridos

1. Consultar Actions del commit `1743a1b`. Corregir cualquier error de compilación o pruebas
   que revele el pipeline antes de ampliar funcionalidades.
2. Crear rama `feature/...` desde `develop` para la próxima tarea; hacer push y abrir PR a
   `develop`. Mantener el historial auditable.
3. Completar capas y módulos de feature (por ejemplo auth, catalog, orders, profile/admin),
   además de elegir e implementar inyección de dependencias (Hilt o Koin). Hoy el ViewModel
   y su factory manual están en `:app`.
4. Completar el flujo de pedido y reglas de negocio (validación de stock, datos de clientes,
   transiciones de estado y errores/vacíos/loading).
5. Implementar sincronización offline real con WorkManager y un backend. No hay backend
   creado aún; Supabase fue propuesto pero todavía no se configuró. Verificar la compatibilidad
   del flujo JWT/refresh requerido por el curso antes de comprometerse con el backend.
6. Añadir almacenamiento seguro de sesión, manejo de red y controles OWASP sin incluir claves
   en el cliente o en el repositorio.
7. Añadir pruebas de casos de uso/repositorios, ViewModels y Compose UI, además de cobertura.
8. Después de crear y respaldar una keystore, cargar los cuatro secretos descritos arriba,
   volver a ejecutar CI y comprobar que el artifact dice `signed`.
9. Preparar `release/*`, PR a `main`, documento técnico y evidencias para la sustentación.

## Herramientas

Android Studio, Android SDK 36 y Gradle wrapper incluido en el repo. Gradle wrapper es
8.13; el Android Gradle Plugin es 8.11.2 y el proyecto está configurado con Java target 11.
GitHub Actions configura JDK 17 para compilar Android Gradle Plugin.
