# Mi TV Kit

Un Inicio ligero para el **Xiaomi Mi TV Stick de primera generación**. Elige las funciones, revisa qué se va a desactivar y deja que el asistente prepare el Stick desde tu computador.

[Ver las mediciones](documentacion/ejemplo/README.md) · [Compilar desde el código](documentacion/compilar.md) · [Historial](documentacion/cambios.md) · [Seguimiento de CleanYourTV](documentacion/actualizaciones.md)

**Mi TV Kit 0.3.3 en desarrollo** · En Go, los paneles mostraron su primer fotograma un poco antes. El consumo de memoria varió según la pantalla. Consulta la [comparación con la 0.3.2](documentacion/rendimiento/README.md).

**Actualizar desde una distribución 0.2.x o 0.3.x** · Extrae el ZIP de distribución en el computador que utilizaste para instalar o migrar. Elige **6 · Actualizar o reactivar Mi TV Kit** y confirma con `ACTUALIZAR`. Conserva la copia de recuperación. El [piloto 0.1.0](https://github.com/k-dennett/mi-tv-kit/releases/tag/v0.1.0-pilot.1) usaba otra firma.

| Android TV original en Home | Mi TV Kit 0.3.0 en Go |
| --- | --- |
| ![Inicio original del Mi TV Stick](documentacion/ejemplo/antes.png) | ![Mi TV Kit 0.3.0 en TV Stick Go, con seis favoritas y el clima de mañana](documentacion/inicio-030.png) |

### Qué opción elegir

| Equipo | Funciones disponibles |
| --- | --- |
| Xiaomi MiTV-AESP0, Android TV 9, compilación PI.2055 release-keys, usuario único y launcher original | Instalación, limpieza opcional, medición y recuperación |
| Otros Stick, TV Box o Android TV con ADB autorizado en el puerto 5555 | Diagnóstico de solo lectura con la opción 5 |
| Mismo modelo y compilación con Mi TV Kit instalado o inhabilitado tras recuperar Android TV | **6** para actualizar o reactivar con la copia del computador original |
| Mismo modelo y compilación con el Inicio personalizado de Home o Go basado en CleanYourTV | **7** para migrar y **8** para deshacer la migración |
| MiTV-AESP0 con Android TV 9, PI.2055 y teclado físico conectado | **9** para elegir la distribución inicial y habilitar **Ctrl + Espacio**, incluso sin instalar Mi TV Kit |

**Estado de las pruebas.** Con un MiTV-AESP0 real y un Mac con Apple Silicon se comprobaron la [migración y la vuelta atrás](documentacion/cambios.md#prueba-de-migración-en-home) y las actualizaciones [en Home](documentacion/cambios.md#actualización-en-home) y [en Go hasta 0.3.3](documentacion/cambios.md#prueba-de-fluidez-y-memoria-en-go). La instalación desde fábrica y la recuperación de Android TV se probaron en un simulador de ADB y siguen pendientes en hardware. Las [mediciones de Home](documentacion/ejemplo/README.md) corresponden a la personalización anterior que dio origen al proyecto.

## Cómo instalar desde Android TV de fábrica

1. Descarga el ZIP para tu equipo y extrae su contenido. En macOS elige Apple Silicon o Intel según **Acerca de este Mac**. En Windows elige x64. En Linux x64 usa `./mi-tv-kit` en una terminal.
2. Abre **Mi TV Kit** y prueba **1 · Simular sin conexión**. Los instaladores de escritorio carecen de firma de editor. La firma de Android corresponde al launcher. Si el sistema bloquea un ejecutable, revisa su origen o [compílalo tú mismo](documentacion/compilar.md). Mantén las protecciones del sistema activas.
3. Conecta ambos equipos a una red privada de confianza. En el Stick abre **Ajustes → Preferencias del dispositivo → Información**. Pulsa siete veces **Compilación**, activa **Depuración USB** en Opciones para desarrolladores y consulta la IP en **Información → Estado**. Deja el Stick en Inicio sin reproducción.
4. Selecciona **2 · Instalar** y escribe la IP. Si falta ADB, podrás leer y aceptar la licencia para descargar las herramientas oficiales de Google. Autoriza en la TV únicamente la conexión de tu equipo.
5. Elige un nombre o conserva el actual. Selecciona un perfil y revisa la lista. Solo se aplican cambios al escribir `INSTALAR`. La copia de los ajustes se guarda en el computador. Mantén el Stick encendido y evita usar el mando durante el proceso.
6. Comprueba la casita y los atajos antes de terminar. Si pediste la ficha de Android TV Remote Service, selecciona **Actualizar** en Google Play cuando esté disponible. Acepta apagar la depuración al finalizar. Si cancelas, apágala manualmente.

### Qué incluye cada perfil

- **Solo Inicio** instala el paisaje de cuatro fases, el reloj con segundos, el salvapantallas móvil a los cinco minutos, el reposo a los quince minutos y las animaciones a 0,5×. El Inicio original se inhabilita tras comprobar el nuevo. Los atajos físicos requieren accesibilidad y se eligen en los otros perfiles.
- **Personalizado** permite elegir clima, nombre de la red, accesibilidad, enfoque al vincular, optimización de Prime Video y limpieza. Es la opción recomendada si usas Mi Cast, TalkBack o quieres conservar las actualizaciones del fabricante.
- **Completo** reproduce la configuración de Home y Go. Incluye los permisos anteriores y puede inhabilitar hasta [21 paquetes](documentacion/ejemplo/README.md#paquetes-y-limpieza), entre ellos PatchWall, TalkBack, Mi Cast y el actualizador de Xiaomi. El asistente se detiene si detecta TalkBack en uso. Google Cast, Google Play, el mando y las aplicaciones de streaming se conservan.

**Borrado opcional.** Pulsa Intro para conservar datos. Solo si eliges limpieza adicional y escribes `BORRAR` se vacían datos y caché de los paquetes seleccionados que se acaban de inhabilitar. Se pierde la distribución original de Inicio. Reactivar los paquetes no recupera esos datos. Si inhabilitas el actualizador de Xiaomi, deja de comprobar firmware hasta que lo reactives.

## Usar el mando

Con los atajos activos, toca **Aplicaciones** para abrir la biblioteca sobre la app actual. Mantén la tecla un segundo para abrir el Centro de control. **Atrás** cierra el panel. Algunas apps pueden pausar la reproducción al perder el foco.

Si migraste desde Home o Go, el acceso «Inicio» del launcher anterior queda oculto tanto en la pantalla principal como en la biblioteca. La opción 8 del asistente permite recuperarlo.

| Biblioteca | Centro de control |
| --- | --- |
| ![Biblioteca de aplicaciones](documentacion/ejemplo/biblioteca.png) | ![Controles de red, Bluetooth, memoria, ajustes y temporizador](documentacion/ejemplo/centro.png) |

El Centro de control permite ver la RAM, abrir Almacenamiento y programar el reposo. Liberar memoria es una acción manual. En **Bluetooth** verás primero los accesorios conectados y debajo los vinculados sin conexión. La batería aparece si el accesorio informa el porcentaje.

### Personalizar Inicio

**Mantén OK sobre el engranaje de Inicio** y elige **Personalizar Inicio**. También puedes mantener OK sobre **Ajustes** en el Centro de control. Usa las flechas, pulsa OK para cambiar una opción y vuelve con Atrás.

| Función | Cómo usarla |
| --- | --- |
| Ordenar las apps | Mantén OK sobre una app. Elige **Mover**, **Fijar en favoritas** o **Quitar de Inicio** según la posición. Quitar el acceso conserva la app en la biblioteca. |
| Reconocer el Stick al transmitir | Activa **Nombre del Stick**. Verás su nombre debajo de los accesos de la derecha. Puedes ocultar el nombre de la red por separado. |
| Ver el tiempo | Con el clima activo, pulsa OK sobre la temperatura para ver cinco días con máximas, mínimas y probabilidad de precipitación. En **Opciones del clima** puedes corregir la ciudad o desactivar el clima. |
| Atenuar Mi TV Kit | En **Modo nocturno**, elige **Auto** (19:00 a 07:00), **Activado** o **Desactivado**. Cambia **Atenuación de la interfaz** entre 0 %, 26 %, 45 % y 60 %. El 0 % desactiva el modo. Elegir otro nivel desde 0 % lo activa. |
| Recuperar el brillo original del reloj | En **Personalizar Inicio**, pon **Salvapantallas tenue** en **No**. El reloj, la fecha y el clima se mueven juntos cada minuto sobre fondo negro. |
| Cambiar los avisos | Ajusta por separado Wi-Fi, accesorios, desconexiones y batería baja (20 % o menos). Con los atajos activos también aparecen sobre otras apps. Si desactivas los atajos, verás los avisos solo en Inicio. |

En el Centro de control, pulsa **OK** en **Modo nocturno** para cambiar de modo. Mantén **OK** para elegir la intensidad. El Modo nocturno ajusta el brillo de Inicio, la biblioteca, el Centro de control, el pronóstico, los menús y los avisos propios de Mi TV Kit. Al abrir un panel sobre otra app solo cambia la intensidad del panel. El vídeo, los ajustes de Android y el salvapantallas conservan su brillo. Si quieres atenuar el reloj, usa **Salvapantallas tenue**.

El orden inicial de las favoritas es **YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music**. Solo aparecen las apps instaladas. Con seis columnas, la séptima app visible abre [una segunda fila con el mismo fondo sombreado](documentacion/filas-030.png). Si tienes más de doce, las demás quedan en la biblioteca. Puedes desactivar la segunda fila y conservar solo las favoritas.

| Pronóstico de cinco días | Personalizar Inicio |
| --- | --- |
| ![Pronóstico con temperaturas en grados Celsius y probabilidad de precipitación](documentacion/pronostico-030.png) | ![Opciones de las filas, la cabecera y los avisos](documentacion/personalizar-030.png) |

## Teclado físico

**Ctrl + Espacio** cambia la distribución del teclado físico. La TV muestra el nombre de la selección y Android recuerda la última que uses, incluso al reiniciar con la depuración apagada. En el Stick con PI.2055 que probamos falta el [menú de teclado físico de Android](https://developer.android.com/reference/android/provider/Settings#ACTION_HARD_KEYBOARD_SETTINGS), así que la configuración inicial se hace desde el computador.

1. Conecta el teclado al Stick. Si está dormido, pulsa **Mayús** y espera unos segundos.
2. Al terminar de instalar, actualizar o migrar, pulsa **s** cuando el asistente ofrezca revisar el teclado. Para hacerlo por separado, activa la depuración USB en una red privada de confianza, deja el Stick en Inicio sin reproducción y elige **9 · Configurar un teclado físico**. Indica la IP y selecciona el teclado si hay varios.
3. **Elige cuál quedará activa al terminar** y confirma con **s**. Cualquiera de estas opciones habilita las tres distribuciones. Intro conserva la configuración actual.

| Distribución | Cómo escribir @ |
| --- | --- |
| 1 · Español (Latinoamérica) | AltGr + Q |
| 2 · Español (España) | AltGr + 2 |
| 3 · Inglés (EE. UU., internacional) | Mayús + 2 |

4. Apaga la depuración y prueba **Ctrl + Espacio** en el teclado. **Ctrl + Mayús + Espacio** recorre las distribuciones en sentido inverso.

Puedes repetir la opción **9** para cambiar la distribución activa. Para usar solo una, elige **9 → 5**. Para volver a la predeterminada de Android, elige **9 → 4**. Si falta alguna de las tres, el asistente ofrece elegir una sola entre las disponibles. Respeta las demás combinaciones personalizadas.

Android puede compartir el ajuste entre teclados del mismo modelo. Si conectas otro modelo, configúralo por separado. La herramienta temporal se retira al terminar y no registra pulsaciones.

## Cambiar de versión sin repetir la limpieza

Conserva el ZIP utilizado y las copias del asistente en el mismo computador. Activa la depuración solo durante la operación. Deja el dispositivo en Inicio sin reproducción y apágala al terminar.

- **6 · Actualizar o reactivar Mi TV Kit**. Si ya usas Mi TV Kit, abre el instalador nuevo. Confirma con `ACTUALIZAR` para conservar el tema, los ajustes y los datos. Si antes recuperaste Android TV con la opción 3, elige de nuevo los permisos y confirma con `REACTIVAR`. En ambos casos necesitas la copia del equipo donde instalaste el launcher.
- **7 · Migrar Home o Go**. Para pasar del Inicio personalizado anterior a Mi TV Kit, elige si deseas clima por IP y escribe `MIGRAR`. Se conserva el Inicio anterior con todos sus datos. Mi TV Kit usa el lago de cuatro fases y la fila de seis apps. Toma los atajos, el enfoque de vinculación, el reloj y el permiso del nombre de red que ya estaban en uso. Si elegiste una ciudad a mano, vuelve a seleccionarla. Las preferencias privadas del Inicio anterior se quedan en esa app.
- **8 · Deshacer la migración**. Si antes usaste la opción 7 y quieres volver al Inicio de Home o Go, escribe `REVERTIR`. La casita, los atajos y el salvapantallas volverán al Inicio personalizado anterior. Mi TV Kit seguirá instalado con sus preferencias. También puedes usar la opción 8 si se cortó la conexión al migrar. Para activar de nuevo Mi TV Kit, abre el mismo ZIP y elige 7. La opción 3 está reservada para quienes instalaron desde Android TV de fábrica mediante la opción 2.

**Si instalaste el piloto 0.1.0** con firma de desarrollo, Android rechazará reemplazarlo con la firma de distribución. El asistente conserva la app. Evita desinstalarla si deseas conservar sus datos. El Inicio personalizado anterior de Home y Go tiene otra identidad y admite la migración con la opción 7.

## Volver al Inicio original después de instalar desde fábrica

En el mismo computador, vuelve a activar la depuración y elige **3 · Recuperar**. El asistente reconoce el Stick aunque cambie la IP. Reactiva y comprueba Android TV Home antes de inhabilitar Mi TV Kit. La opción **4** recupera solo el actualizador de Xiaomi si el asistente lo desactivó. Conserva la copia local para poder reactivar Mi TV Kit con la opción 6. Contiene ajustes y estados, sin contraseñas ni datos de las apps.

Si se interrumpe la conexión, vuelve a la misma red y usa la opción 3. Si ves la pantalla de recuperación de Google, **mantén el Stick encendido y evita reiniciarlo** hasta recuperar el Inicio original.

## Datos y privacidad

- La conexión ADB de Android 9 usa la red local sin cifrado. Evita redes compartidas. La instalación no requiere acceso root.
- El clima opcional utiliza ipwho.is para estimar la ciudad mediante la IP pública y envía coordenadas aproximadas a Open-Meteo. La búsqueda manual envía el texto introducido a Open-Meteo. Puedes desactivarlo en **Opciones del clima**.
- El permiso de ubicación aproximada permite mostrar el nombre del Wi-Fi. Bluetooth permite consultar los accesorios vinculados y su conexión. El nombre del accesorio puede aparecer unos segundos en pantalla. Para ocultarlo desactiva los avisos de Bluetooth y batería baja. El servicio de atajos filtra teclas y el enfoque de vinculación puede consultar ventanas de Ajustes. La confirmación de emparejamiento siempre la haces tú.
- Si activas la comparación, el asistente guarda PNG y CSV privados de un minuto por fase. Pueden verse cuentas, ciudad, red y recomendaciones personales. Revísalos antes de compartirlos. El asistente no los publica.
- El diagnóstico de TV Box consulta fabricante, modelo, versión, compilación e Inicio. La compatibilidad para instalar requiere comprobar cada modelo y firmware.

## Origen y mantenimiento

Para continuar el desarrollo, consulta la [guía del proyecto para Codex](AGENTS.md) y la [guía de compilación y firma](documentacion/compilar.md).

Proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv) de Gathin. Consulta los [cambios adaptados](documentacion/cambios.md), la [licencia MIT](LICENSE) y las licencias de [Outfit](launcher/FONT-LICENSE-OFL.txt) y [Fluent Emoji](launcher/ICONS-LICENSE-FLUENT-EMOJI.txt). Marcas y servicios pertenecen a sus respectivos titulares. Mi TV Kit es un proyecto comunitario sin afiliación con Xiaomi o Google.
