# Mi TV Kit · Guía para Codex

## Al empezar

- Trabaja desde la raíz que contiene `go.mod`. Revisa `git status -sb` y los últimos commits. Conserva el trabajo local del usuario. Lee [README.md](README.md) y el [historial](documentacion/cambios.md) para ubicar la versión y las decisiones recientes.
- Habla y documenta en español claro. Prioriza el resultado, cómo probarlo y cómo volver atrás. Omite detalles internos en textos para usuarios salvo que ayuden a resolver un problema o decidir.
- Usa [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/) en cada commit propio. Antes de confirmar, revisa que el título tenga la forma `tipo(ámbito): descripción`. Omite el ámbito si el cambio es general. Escribe un resumen breve en español, con el verbo en infinitivo y sin punto final. Deja las versiones y los detalles para el cuerpo. Por ejemplo, `feat(inicio): añadir el modo nocturno` o `fix(teclado): conservar la distribución al reiniciar`.
- Este es un proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv). `origin` es `k-dennett/mi-tv-kit`. Conserva el historial y las atribuciones. Mantén `upstream` para consulta. El [seguimiento semanal](documentacion/actualizaciones.md) se gestiona en privado. Revisa la utilidad y compatibilidad de los cambios antes de integrarlos.
- En cada clon nuevo, configura `k-dennett/mi-tv-kit` como repositorio predeterminado de GitHub CLI mediante `gh repo set-default k-dennett/mi-tv-kit`. Comprueba el resultado con `gh repo set-default --view`. Conserva CleanYourTV como `upstream` de solo consulta, con el envío de cambios deshabilitado. Antes de publicar una versión, verifica el repositorio de destino.
- Trabajar en el código es independiente de instalar en un dispositivo, publicar una versión o hacer público el repositorio. Sigue el alcance que haya autorizado el propietario.

## Producto y criterios

Mi TV Kit combina un Inicio ligero para Android TV y un asistente de escritorio. Prioriza el Xiaomi Mi TV Stick de primera generación, MiTV-AESP0 con Android TV 9, PI.2055 release-keys y 1 GB de RAM. Mantén el diagnóstico de solo lectura en otros Stick y TV Box hasta validar un perfil específico.

- Mantén la interfaz minimalista, legible desde el sofá y navegable con el mando. Conserva el lago con cuatro fases, el orden inicial de favoritas (YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music), las filas automáticas (de 0 a 2 adicionales, una por defecto) y las preferencias del usuario.
- Un toque en **Aplicaciones** abre la biblioteca sobre la app actual. Una pulsación larga abre el Centro de control. **Atrás** regresa al origen. Conserva el foco y la respuesta visual al pulsar.
- El **Modo nocturno** atenúa solo la interfaz propia. El reloj móvil del salvapantallas tiene su propio ajuste. Al comparar el brillo, distingue la captura digital de lo observado en la pantalla física.
- Evita trabajo periódico y servicios residentes innecesarios. Al cerrar un panel, libera sus consultas y escuchas. Para afirmar una mejora de rendimiento, compara mediciones en las mismas condiciones.
- Preserva Google Cast, la búsqueda por voz, el mando del móvil, el Wi-Fi y los accesorios. El teclado físico se prepara con la opción 9. Android recuerda la distribución elegida con Ctrl + Espacio por modelo.
- El clima usa la IP para estimar la ciudad y permite corregirla manualmente. Evita guardar o compartir datos de la red.
- Protege las cuentas, las apps, las preferencias y la recuperación. El Inicio personalizado anterior queda oculto en equipos migrados y permite volver atrás. La limpieza inhabilita los paquetes seleccionados y conserva sus datos y caché.

## Código y pruebas

| Área | Ruta |
| --- | --- |
| Inicio, paneles y reloj | `launcher/app/src/main/java/com/gathin/tvhome/` y `launcher/app/src/main/res/` |
| Asistente, ADB, perfiles y recuperación | `instalador/` y `instalador/assets/lago/` |
| Teclado físico | `teclado/` e `internal/keyboardbuild/` |
| Versión, compilación y empaquetado | `internal/version/`, `preparar/` y `release/` |
| Pruebas de integración | `.github/workflows/` |

En el Mac del proyecto usa `./scripts/kit-mac doctor` para comprobar el entorno y `./scripts/kit-mac probar` para ejecutar las pruebas sin conectar equipos. Usa `./scripts/kit-mac local` para generar los instaladores de desarrollo en `dist/`. Para generar los instaladores oficiales se necesitan `./scripts/kit-mac distribucion` y la firma original. Consulta [la guía de compilación](documentacion/compilar.md) para los requisitos, la ubicación de los artefactos y los comandos de otros entornos.

- Antes de generar una versión nueva, sincroniza nombre y código de versión entre `launcher/app/build.gradle` e `internal/version/version.go`. Conserva el identificador `app.mitvkit.home` y la firma de distribución. Actualiza el historial y las instrucciones afectadas.
- No añadas a Git claves, contraseñas, copias de los Stick, binarios de distribución, archivos de configuración local ni capturas con datos personales. Revisa los cambios preparados y ejecuta `git diff --cached --check`.
- Distingue pruebas automáticas, simulaciones de ADB y validaciones en hardware. Cuando se solicite sincronizar, comprueba el commit remoto y el resultado de GitHub Actions. Los ZIP de distribución se guardan localmente.

## Equipos y distribución

- Trabaja sin conectar equipos salvo autorización explícita para un destino concreto. Antes de usar ADB comprueba su nombre, modelo, compilación y estado. Exige Inicio en primer plano y ausencia de reproducción. Mantén separados los cambios de cada dispositivo y nunca restablezcas un equipo de uso diario.
- Protege las copias de recuperación. La instalación desde el Inicio de fábrica usa las opciones 2 y 3 para instalar y recuperar. La migración desde CleanYourTV usa las opciones 7 y 8. Conserva la opción 6 para comprobar, reactivar y actualizar con la misma firma.
- Mantén los registros de equipos, las capturas sin revisar y las mediciones históricas en el archivo local privado, fuera de Git y de los ZIP. Distingue el consumo residente del intercambio y compara tiempos equivalentes desde el arranque. No atribuyas resultados a otra versión.
- La primera versión pública es la 1.0.0. Mantén al día el alcance de compatibilidad y las limitaciones de recuperación. La validación del ciclo completo en hardware necesita un equipo dedicado y autorización específica.
- Antes de preparar un lanzamiento revisa los enlaces de descarga, la firma del APK, los cuatro ZIP y sus sumas. Publicar un lanzamiento y cambiar la visibilidad del repositorio requieren autorización independiente.
