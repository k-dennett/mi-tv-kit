# Compilar Mi TV Kit

Para instalar desde un ZIP, sigue la [guía de instalación](../README.md#instalación). Esta página explica cómo preparar el asistente desde el código fuente. Compilar y empaquetar son operaciones locales. No requieren conectar un Stick ni publicar archivos.

## Preparar el entorno

1. Instala Go 1.22 o posterior y un JDK 17. Define `JAVA_HOME` con la carpeta del JDK.
2. Instala Android SDK Platform 34 y Android SDK Build-Tools 34.0.0. Define `ANDROID_HOME` con la carpeta del SDK.
3. Abre una terminal en la raíz del repositorio, donde está `go.mod`. En la primera compilación, el proyecto necesita descargar Gradle 8.9 y las dependencias de Android.

## Crear una copia local

```sh
go run ./preparar
```

El comando compila el Inicio con una firma local de Android, verifica el APK, prepara la utilidad de teclado y abre el asistente. Elige **1** para simular sin conexión. Si ya hay un APK firmado con otra clave en `instalador/assets`, se conserva. Trabaja en una copia separada del proyecto en ese caso.

| Tarea | Comando desde la raíz |
| --- | --- |
| Compilar sin abrir el asistente | `go run ./preparar -solo-compilar` |
| Generar los cuatro ZIP con firma local | `go run ./preparar -zip -out dist/local` |
| Abrir el asistente con los recursos preparados | `go run ./instalador` |
| Comprobar el código de Go tras preparar el APK y el teclado | `go test -count=1 ./...` y `go vet ./...` |

Los archivos `mi-tv-kit-local-*.zip` utilizan la identidad de desarrollo de tu equipo. Android exige la misma firma para actualizar una aplicación instalada. Guarda por separado los resultados locales y los de distribución.

### Compilar sin conexión

Con Gradle 8.9 y las dependencias en la caché, sustituye la ruta del ejemplo por la de tu instalación.

```sh
go run ./preparar -gradle "/ruta/gradle-8.9/bin/gradle" -offline -solo-compilar
```

En Windows usa la ruta completa a `bin\gradle.bat`. Si falla la compilación, comprueba `go version` y `java -version`. Para ver el diagnóstico, entra en `launcher` y ejecuta `./gradlew -PlocalSigning=true :app:assembleRelease`. En PowerShell usa `.\gradlew.bat`.

## Generar una distribución firmada

Usa un clon separado y una clave de Android propia. Conserva la clave y su respaldo protegido fuera del repositorio. Para cada versión, sincroniza `versionName` y `versionCode` de `launcher/app/build.gradle` con `Name` y `Code` de `internal/version/version.go`. Aumenta el código con cada nueva distribución y revisa los enlaces de descarga del README.

1. Desde `launcher`, ejecuta `./gradlew -PlocalSigning=false :app:assembleRelease`. En Windows usa `.\gradlew.bat`. El APK sin firmar queda en `app/build/outputs/apk/release/app-release-unsigned.apk`.
2. Vuelve a la raíz y añade Build-Tools 34.0.0 al PATH. Sustituye la ruta y el alias del ejemplo por los tuyos. Introduce las contraseñas cuando las solicite la herramienta de firma.

```sh
apksigner sign --ks "/ruta/privada/distribucion.jks" --ks-key-alias mi-alias --out instalador/assets/launcher.apk launcher/app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --print-certs instalador/assets/launcher.apk
```

3. Si utilizas la identidad de distribución de Mi TV Kit, ejecuta `go run ./release -local=false -out dist/distribucion`. El empaquetador comprueba el [certificado del proyecto](../release/certificado.sha256), la firma para Android 9, el identificador `app.mitvkit.home` y la versión.
4. Si preparas una distribución independiente con tu propia firma, usa el siguiente comando en el paso 3. Sustituye `SHA256_DEL_CERTIFICADO` por el valor de tu certificado de confianza.

```sh
go run ./release -local=false -cert SHA256_DEL_CERTIFICADO -out dist/distribucion
```

El resultado incluye cuatro ZIP para macOS con Apple Silicon, macOS con Intel, Windows x64 y Linux x64, junto a `SHA256SUMS.txt`. La firma corresponde al APK de Android. Los ejecutables de escritorio carecen de firma de editor.

## Comprobar una versión publicada

Adjunta los cuatro ZIP y `SHA256SUMS.txt` al borrador antes de publicar la versión estable. Al publicarla, [Verificar instaladores publicados](https://github.com/k-dennett/mi-tv-kit/actions/workflows/verificar-distribucion.yml) descarga los ZIP de Linux y Windows, comprueba sus sumas y ejecuta la opción **1** en cada sistema sin conectar un Stick. Revisa que ambas simulaciones terminen correctamente.

Para repetir la prueba sin publicar nada, abre el mismo flujo, elige **Run workflow** en `main` e indica la etiqueta publicada, por ejemplo `v1.2.0`.

## Atajos para el Mac del proyecto

El script `scripts/kit-mac` utiliza el JDK, el SDK y las cachés preparados en `~/Library/Application Support/MiTVKit/Desarrollo/`. Ejecuta las tareas en una copia temporal de las fuentes actuales, incluidos los cambios locales. Para otro equipo sigue las instrucciones generales de esta página.

| Comando | Resultado |
| --- | --- |
| `./scripts/kit-mac doctor` | Comprueba las herramientas y la disponibilidad del asistente de firma. |
| `./scripts/kit-mac probar` | Ejecuta las comprobaciones de Python, Android y Go, incluido `go vet`. |
| `./scripts/kit-mac local` | Comprueba y genera cuatro ZIP locales en `dist/<versión>/local/`. |
| `./scripts/kit-mac distribucion` | Comprueba, firma con la identidad original y verifica los ZIP en `dist/<versión>/distribucion/`. |

Solo `distribucion` usa el asistente de firma del Mac y el Llavero. Si ya existe una distribución diferente con la misma versión, el script se detiene y conserva la anterior. En cada carpeta de resultados, `android/` contiene el APK y la utilidad de teclado. Mantén estos archivos, las claves y las copias de recuperación fuera de Git.

[Volver a Mi TV Kit](../README.md)
