# Reconectar CampoStock a GitHub después de reiniciar la máquina

Los commits subidos y la configuración de GitHub Actions viven en GitHub y no se pierden
cuando la máquina local se congela. La carpeta clonada, las credenciales guardadas en
Android Studio/Git Credential Manager y la configuración local sí podrían desaparecer.

## Si se reinició o se perdió la carpeta del proyecto

1. Abre GitHub e inicia sesión con tu cuenta. Confirma que puedes ver el repo privado
   `shamo123456/CampoStock`.
2. Abre Android Studio y en la pantalla de bienvenida elige **Get from VCS** (o **Clone
   Repository**, según la versión).
3. Si Android Studio ofrece iniciar sesión en GitHub, pulsa **Log in via GitHub** y completa
   la autorización en el navegador. Como alternativa, pega la URL HTTPS del repo:
   `https://github.com/shamo123456/CampoStock.git`.
4. Elige una carpeta local para clonarlo, espera la sincronización de Gradle y configura el
   Android SDK si Android Studio lo solicita. `local.properties` se genera localmente y no se
   sube al repo.
5. Abre Android Studio Terminal en la raíz del repo y ejecuta:

   ```powershell
   git fetch origin
   git switch develop
   git pull --ff-only origin develop
   git status --short --branch
   ```

6. Si esta máquina no conoce la identidad de Git para commits, configúrala una vez en esa
   máquina (usa tu nombre y correo asociado a GitHub):

   ```powershell
   git config --global user.name "Tu nombre"
   git config --global user.email "tu-correo-de-GitHub"
   ```

7. Si el primer `push` pide autenticación, vuelve a iniciar sesión desde el navegador o usa
   Git Credential Manager. GitHub no acepta la contraseña de la cuenta como contraseña de Git;
   no pegues tokens en este documento ni en el código.

## Si la carpeta del proyecto todavía existe

No vuelvas a clonar encima. Abre esa carpeta desde Android Studio y revisa el remoto:

```powershell
git remote -v
git fetch origin
git switch develop
git pull --ff-only origin develop
```

El remoto esperado es `https://github.com/shamo123456/CampoStock.git`. Si no aparece:

```powershell
git remote add origin https://github.com/shamo123456/CampoStock.git
git fetch origin
```

## Empezar una tarea con GitFlow

Desde `develop` actualizado, crea una rama por función:

```powershell
git switch develop
git pull --ff-only origin develop
git switch -c feature/nombre-de-la-funcion
```

Al terminar:

```powershell
git add .
git commit -m "feat: describe el cambio"
git push -u origin feature/nombre-de-la-funcion
```

En GitHub abre Pull Request con base `develop` y compare la rama `feature/...`. Revisa el
diff y los checks de Actions antes de integrarlo. Para trabajo individual puedes hacer
auto-revisión del PR; si el docente exige aprobación de otra persona, debe tener acceso al repo.

## Qué persiste y qué hay que repetir

| Elemento | ¿Se pierde al reiniciar la máquina congelada? | Acción |
| --- | --- | --- |
| Commits y ramas que ya se subieron | No, están en GitHub | Clonar o hacer `fetch`/`pull` |
| Workflows y documentación ya subidos | No | No hay que recrearlos |
| Inicio de sesión de Android Studio/Git Credential Manager | Puede perderse | Autorizar de nuevo esa máquina |
| Carpeta local y cambios sin `commit`/`push` | Sí, pueden perderse | Subir cambios antes de cerrar/congelar |
| Git `user.name` y `user.email` global local | Puede perderse | Configurarlo otra vez si Git lo solicita |
| Secretos de Actions creados en Settings de GitHub | No, quedan en GitHub | Configurarlos una sola vez, salvo rotación/borrado |
| Keystore `.jks` guardada solo en el disco congelado | Puede perderse | Guardar una copia segura fuera de esa máquina |
| APK/AAB solo en `app/build` local | Puede perderse | Descargar artifact de Actions o volver a compilar |

## Nota sobre la keystore

La configuración de CI ya está en el repo, pero el usuario aún no ha creado la keystore ni
los secretos. Sigue `docs/GITHUB_CI_SETUP.md` cuando puedas guardar una copia de respaldo de
la `.jks` en un lugar privado y persistente. Después crea los cuatro secretos una sola vez en
GitHub Settings → Secrets and variables → Actions y ejecuta otra vez `Android CI`.

Los secretos guardados en GitHub sobreviven al reinicio de la PC; una `.jks` guardada solo en
el disco temporal local no. Nunca subas la keystore, contraseñas o tokens al repositorio.
