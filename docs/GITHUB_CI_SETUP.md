# GitHub Actions y firma del AAB

El workflow `.github/workflows/android_ci.yml` corre en `push` y Pull Requests hacia
`develop` y `main`. Ejecuta ktlint, las pruebas unitarias y `bundleRelease`, y conserva
el AAB como artefacto descargable por 14 días. Si se configura la clave de firma como
secretos, el bundle queda firmado; sin esos secretos el workflow informa que el AAB es
unsigned para que el resto del CI pueda seguir funcionando mientras se prepara la firma.

## Crear una clave de firma fuera del repositorio

Desde Android Studio Terminal, situado fuera de la carpeta del proyecto, ejecuta:

```powershell
keytool -genkeypair -v -keystore C:\Users\Usuario\campostock-upload.jks -alias campostock-upload -keyalg RSA -keysize 2048 -validity 10000
```

Guarda las contraseñas en un gestor seguro. Conserva una copia de respaldo de la clave en
un lugar privado: perderla impediría firmar futuras versiones con la misma clave. Nunca
copies el archivo `.jks` al proyecto ni lo subas a GitHub.

## Añadir secretos al repositorio

1. En GitHub, abre `shamo123456/CampoStock` → **Settings** → **Secrets and variables** → **Actions**.
2. Crea estos repository secrets:

| Nombre | Valor |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Contenido Base64 del archivo `.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Contraseña del keystore |
| `ANDROID_KEY_ALIAS` | `campostock-upload` (o el alias que elegiste) |
| `ANDROID_KEY_PASSWORD` | Contraseña de la clave |

Para copiar el contenido Base64 sin mostrarlo en pantalla, ejecuta en PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\Users\Usuario\campostock-upload.jks")) | Set-Clipboard
```

Pega el portapapeles como valor del secret `ANDROID_KEYSTORE_BASE64`. No compartas las
contraseñas ni el archivo `.jks` en chats, commits o tickets.

## Consultar el CI

Después de subir cambios a `develop` o `main`, abre la pestaña **Actions** del repositorio
y revisa la ejecución `Android CI`. El AAB se descarga desde el resumen de una ejecución
exitosa, en **Artifacts**. Sin secretos de firma el artifact es unsigned y no sirve para
distribución; después de agregarlos, vuelve a ejecutar el workflow para obtener el AAB
firmado.
