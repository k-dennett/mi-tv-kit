# Mi TV Kit · Guía para Codex

## Al empezar

- Trabaja desde la raíz que contiene `go.mod`. Revisa `git status -sb` y los últimos commits. Conserva el trabajo local del usuario. Lee [README.md](README.md) y el [historial](documentacion/cambios.md) para ubicar la versión y las decisiones recientes.
- Habla y documenta en español claro. Prioriza el resultado, cómo probarlo y cómo volver atrás. Omite detalles internos en textos para usuarios salvo que ayuden a resolver un problema o decidir.
- Usa [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/) en cada commit propio. Antes de confirmar, revisa que el título tenga la forma `tipo(ámbito): descripción`. Omite el ámbito si el cambio es general. Escribe un resumen breve en español, con el verbo en infinitivo y sin punto final. Deja las versiones y los detalles para el cuerpo. Por ejemplo, `feat(inicio): añadir el modo nocturno` o `fix(teclado): conservar la distribución al reiniciar`.
- Este es un proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv). `origin` es `k-dennett/mi-tv-kit`, privado. Conserva el historial y las atribuciones. Mantén `upstream` para consulta. [El seguimiento semanal](documentacion/actualizaciones.md) avisa de cambios. Revisa su utilidad y compatibilidad antes de integrarlos.
- Trabajar en el código es independiente de instalar en un dispositivo, publicar una versión o hacer público el repositorio. Sigue el alcance que haya autorizado el propietario.

## Producto y criterios

Mi TV Kit combina un Inicio ligero para Android TV y un asistente de escritorio. Prioriza el Xiaomi Mi TV Stick de primera generación, MiTV-AESP0 con Android TV 9, PI.2055 release-keys y 1 GB de RAM. Mantén el diagnóstico de solo lectura en otros Stick y TV Box hasta validar un perfil específico.

- Mantén la interfaz minimalista, legible desde el sofá y navegable con el mando. Conserva el lago con cuatro fases, el orden inicial de favoritas (YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music), la segunda fila automática y las preferencias del usuario.
- Un toque en **Aplicaciones** abre la biblioteca sobre la app actual. Una pulsación larga abre el Centro de control. **Atrás** regresa al origen. Conserva el foco y la respuesta visual al pulsar.
- El **Modo nocturno** atenúa solo la interfaz propia. El reloj móvil del salvapantallas tiene su propio ajuste. Al comparar el brillo, distingue la captura digital de lo observado en la pantalla física.
- Evita trabajo periódico y servicios residentes innecesarios. Al cerrar un panel, libera sus consultas y escuchas. Para afirmar una mejora de rendimiento, compara mediciones en las mismas condiciones.
- Preserva Google Cast, la búsqueda por voz, el mando del móvil, el Wi-Fi y los accesorios. El clima por IP admite corrección manual. El teclado físico se prepara con la opción 9. Android recuerda la distribución elegida con Ctrl + Espacio por modelo.
- El clima usa la IP para estimar la ciudad y permite corregirla manualmente. Evita guardar o compartir datos de la red.
- Protege las cuentas, las apps, las preferencias y la recuperación. El Inicio personalizado anterior queda oculto en equipos migrados y permite volver atrás. La limpieza con borrado es opcional y requiere confirmación explícita.

## Código y pruebas

| Área | Ruta |
| --- | --- |
| Inicio, paneles y reloj | `launcher/app/src/main/java/com/gathin/tvhome/` y `launcher/app/src/main/res/` |
| Asistente, ADB, perfiles y recuperación | `instalador/` y `instalador/assets/lago/` |
| Teclado físico | `teclado/` e `internal/keyboardbuild/` |
| Versión, compilación y empaquetado | `internal/version/`, `preparar/` y `release/` |
| Pruebas de integración y seguimiento | `.github/workflows/` y `.github/scripts/` |

En el Mac del proyecto usa `./scripts/kit-mac doctor` para comprobar el entorno y `./scripts/kit-mac probar` para ejecutar las pruebas sin conectar equipos. Usa `./scripts/kit-mac piloto` para generar los instaladores de desarrollo en `dist/`. Para actualizar los Stick se necesita `./scripts/kit-mac distribucion` y la firma original. Consulta [la guía de compilación](documentacion/compilar.md) para los requisitos, la ubicación de los artefactos y los comandos de otros entornos.

- Antes de generar una versión nueva, sincroniza nombre y código de versión entre `launcher/app/build.gradle` e `internal/version/version.go`. Conserva el identificador `app.mitvkit.home` y la firma de distribución. Actualiza el historial y las instrucciones afectadas.
- No añadas a Git claves, contraseñas, copias de los Stick, binarios de distribución, archivos de configuración local ni capturas con datos personales. Revisa los cambios preparados y ejecuta `git diff --cached --check`.
- Distingue pruebas automáticas, simulaciones de ADB y validaciones en hardware. Cuando se solicite sincronizar, comprueba el commit remoto y el resultado de GitHub Actions. Los ZIP de distribución se guardan localmente.

## Equipos y pendientes

Referencia tras la actualización de Go a la versión 0.3.4. Confirma el estado real antes de intervenir, ya que las versiones y las direcciones de red pueden cambiar.

- **TV Stick Go**, de viaje, es el primer equipo para pruebas autorizadas. Se actualizó de 0.3.3 a 0.3.4 con la opción 6. Se conservaron la copia de recuperación, las aplicaciones, el tema y las cuatro fases del lago. Consulta la [comparación en Go](documentacion/rendimiento/go-034.md) antes de repetir las mediciones. La herramienta requiere Go conectado explícitamente, en Inicio y sin reproducción. En 0.3.2 se comprobaron también la superposición de paneles y el regreso a Google Play.
- **TV Stick Home**, de cocina, quedó registrado en 0.2.0-rc3. Mantén los cambios de Go separados hasta que el propietario pida aplicarlos a Home.
- Al usar ADB comprueba el nombre, el modelo y el equipo de destino. Evita interrumpir la reproducción. Para actualizar usa la opción 6 con su copia de recuperación. Las opciones 7 y 8 corresponden a la migración del Inicio personalizado y su reversión.
- Quedan pendientes la instalación desde Android TV de fábrica y la restauración completa en hardware. Se han simulado. No restablezcas un equipo de uso diario para realizar estas pruebas.
- El diagnóstico del negro grisáceo en el OLED Arzopa de 13,3 pulgadas quedó aplazado por el propietario. Hubo capturas negras y reinicios con mejora temporal. La causa sigue abierta. Retómalo cuando lo pida.
