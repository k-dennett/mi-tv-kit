# Compilar Mi TV Kit

Si ya tienes el ZIP que corresponde a tu equipo, extrae su contenido y abre el instalador. Esta guía sirve para preparar tu propia copia desde el código fuente.

## Mac de desarrollo de Mi TV Kit

En el Mac ya preparado, abre la raíz del repositorio en Codex o en Terminal. Ejecuta solo la tarea que necesites. Cada compilación trabaja con una copia temporal de las fuentes actuales, incluidos cambios locales sin commit. Los comandos dejan los Stick y GitHub intactos.

| Tarea | Comando | Resultado |
| --- | --- | --- |
| Comprobar el entorno | `./scripts/kit-mac doctor` | Muestra las versiones de las herramientas y si está disponible el asistente de firma. |
| Comprobar cambios | `./scripts/kit-mac probar` | Prueba el seguimiento, el análisis de rendimiento, Android y Go. También ejecuta `go vet`. |
| Crear instaladores de prueba | `./scripts/kit-mac piloto` | Ejecuta las pruebas y genera cuatro ZIP con la firma de desarrollo del APK. |
| Preparar una actualización | `./scripts/kit-mac distribucion` | Tras las pruebas, compila y firma el APK de distribución y verifica los cuatro ZIP. |

Los resultados quedan en `dist/<versión>/piloto/` o `dist/<versión>/distribucion/`. Cada carpeta contiene los ZIP, `SHA256SUMS.txt` y los recursos Android en `android/`. Usa la distribución para actualizar los Stick. La firma corresponde al APK de Android. Los ejecutables de escritorio carecen de firma de editor.

El comando conserva los resultados idénticos y separa los pilotos distintos. Si ya existe una distribución diferente para la misma versión, se detiene y conserva la original. Para una versión nueva actualiza `versionName` y aumenta `versionCode` en `launcher/app/build.gradle`. Ajusta también `Name` y `Code` en `internal/version/version.go`.

### Configuración local del Mac

- El comando busca el JDK 17, el SDK 34 con Build-Tools 34.0.0, las herramientas de plataforma y las cachés en `~/Library/Application Support/MiTVKit/Desarrollo/`. Usa el wrapper de Gradle 8.9 con la distribución y las dependencias ya preparadas, Go instalado en el Mac y Python 3. Los cambios del entorno se limitan al proceso.
- Solo la tarea `distribucion` invoca la herramienta local `Desarrollo/bin/firma-mi-tv-kit` con la acción `firmar`. Su fuente se conserva en `Desarrollo/src/`. Usa la identidad existente y el Llavero de macOS. El empaquetador comprueba el certificado público esperado por el proyecto.
- La clave, su respaldo y las copias de recuperación de los Stick permanecen fuera de Git, en la carpeta de soporte de Mi TV Kit. Conserva también un respaldo protegido en otro medio. Cambiar la clave impediría actualizar los equipos actuales con esa firma.
- Un clon de GitHub contiene las fuentes y las instrucciones. Para preparar otro equipo sigue la guía general que viene a continuación. Para firmar actualizaciones compatibles necesitarás la identidad original.

## Preparar el equipo

1. Instala Go 1.22 o posterior y un JDK 17. Define `JAVA_HOME` con la carpeta del JDK.
2. En el gestor del SDK de Android, instala Android SDK Platform 34 y Android SDK Build-Tools 34.0.0. Define `ANDROID_HOME` con la carpeta del SDK.
3. Abre una terminal en la raíz del proyecto, donde está `go.mod`. Para la primera compilación necesitas conexión a Internet para descargar Gradle y las dependencias de Android.

## Abrir el asistente

```sh
go run ./preparar
```

El comando prepara el launcher con el wrapper de Gradle del proyecto. Comprueba la firma de desarrollo y la identidad de la aplicación, guarda el APK en `instalador/assets/launcher.apk` y abre el asistente. También compila la utilidad de teclado con el JDK y el SDK locales. Tanto los ZIP piloto como los de distribución la incluyen automáticamente. Puedes empezar por la simulación sin conectar el Stick.

Si ya existe un APK con una firma distinta, se conserva. En ese caso usa otra copia del proyecto para el piloto. Mantén las claves y las copias privadas fuera de Git.

| Para qué | Comando |
| --- | --- |
| Preparar el APK sin abrir el asistente | `go run ./preparar -solo-compilar` |
| Crear los cuatro ZIP de prueba en `dist` | `go run ./preparar -zip` |
| Elegir otra carpeta para los ZIP | `go run ./preparar -zip -out dist/pilotos` |
| Volver a abrir el asistente con el APK ya preparado | `go run ./instalador` |
| Ejecutar las pruebas tras preparar el APK | `go test ./...` |

Los ZIP piloto incluyen el launcher y el tema para macOS con Apple Silicon, macOS con Intel, Windows x64 y Linux x64. Están destinados a pruebas locales. Los ejecutables de escritorio carecen de firma de editor.

### Trabajar sin conexión

Si ya tienes Gradle 8.9 y descargaste todas las dependencias, sustituye la ruta del ejemplo por el ejecutable de tu instalación.

```sh
go run ./preparar -gradle "/ruta/gradle-8.9/bin/gradle" -offline -solo-compilar
```

En Windows usa la ruta completa a `bin\gradle.bat` entre comillas. La opción `-offline` se aplica a la compilación. Si luego quieres conectar el Stick sin Internet, instala también ADB en el equipo antes de abrir el asistente.

### Si falla Gradle

Comprueba las versiones con `go version` y `java -version`. Para ver el diagnóstico local, entra en la carpeta `launcher` y ejecuta `./gradlew -PlocalPilot=true :app:assembleRelease` en macOS o Linux. En PowerShell ejecuta `.\gradlew.bat -PlocalPilot=true :app:assembleRelease`. Revisa los mensajes antes de compartirlos porque pueden incluir rutas de tu equipo.

## Preparar una distribución propia

Trabaja en un clon separado, sin un APK piloto en `instalador/assets`. Necesitas tu clave de distribución de Android y su certificado público. Conserva la clave y su copia de seguridad en un lugar seguro fuera del proyecto. Para futuras actualizaciones usa la misma clave y aumenta `versionCode` en `launcher/app/build.gradle`.

1. Desde `launcher`, ejecuta `./gradlew -PlocalPilot=false :app:assembleRelease`. En Windows usa `.\gradlew.bat`. El resultado sin firmar queda en `app/build/outputs/apk/release/app-release-unsigned.apk`.
2. Vuelve a la raíz del proyecto. Agrega las herramientas de Build-Tools 34.0.0 al PATH y usa tu proceso de firma de Android. El ejemplo supone que ya tienes una clave propia. Sustituye la ruta y el alias. Introduce las contraseñas solo cuando la herramienta las solicite.

```sh
apksigner sign --ks "/ruta/privada/distribucion.jks" --ks-key-alias mi-alias --out instalador/assets/launcher.apk launcher/app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --print-certs instalador/assets/launcher.apk
```

3. Para Mi TV Kit, ejecuta `go run ./release -pilot=false -out dist/distribucion`. El empaquetador verifica la identidad de la app, la versión y el [certificado de distribución](../release/certificado.sha256). Conserva la clave cifrada y una copia de recuperación en otro medio, con la contraseña guardada por separado. Android exige la misma firma para actualizar una app ya instalada. [Guía de firma de Android](https://developer.android.com/studio/publish/app-signing).

Para una distribución independiente firmada con otra clave, sustituye `SHA256_DEL_CERTIFICADO` por el valor de tu certificado de confianza. Los dispositivos que usen esa distribución necesitarán futuras actualizaciones firmadas con tu misma clave.

```sh
go run ./release -pilot=false -cert SHA256_DEL_CERTIFICADO -out dist/distribucion
```

El empaquetador verifica el APK para Android 9 y genera los ZIP y `SHA256SUMS.txt` localmente. La firma y las pruebas de los ejecutables de escritorio quedan a cargo de quien distribuya el proyecto. Ningún comando de esta guía publica archivos en GitHub.
