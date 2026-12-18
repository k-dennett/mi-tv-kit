# Mi TV Kit

Un Inicio ligero para el **Xiaomi Mi TV Stick de primera generación**. Elige las funciones, revisa qué se va a desactivar y deja que el asistente prepare el Stick desde tu computador.

[Ver las mediciones](documentacion/ejemplo/README.md) · [Compilar desde el código](documentacion/compilar.md) · [Historial](documentacion/cambios.md) · [Seguimiento de CleanYourTV](documentacion/actualizaciones.md)

**Versión en pruebas · 0.2.0-rc3**. Si ya tienes rc1 o rc2 de distribución, extrae el ZIP nuevo en el computador que utilizaste para instalar o migrar. Elige **6 · Actualizar o reactivar Mi TV Kit** y confirma con `ACTUALIZAR`. Conserva la copia de recuperación. El [piloto 0.1.0](https://github.com/k-dennett/mi-tv-kit/releases/tag/v0.1.0-pilot.1) usaba otra firma.

| Android TV original | Mi TV Kit |
| --- | --- |
| ![Inicio original del Mi TV Stick](documentacion/ejemplo/antes.png) | ![Piloto de Mi TV Kit ejecutándose en TV Stick Home](documentacion/piloto.png) |

### Qué opción elegir

| Equipo | Funciones disponibles |
| --- | --- |
| Xiaomi MiTV-AESP0, Android TV 9, compilación PI.2055 release-keys, usuario único y launcher original | Instalación, limpieza opcional, medición y recuperación |
| Otros Stick, TV Box o Android TV con ADB autorizado en el puerto 5555 | Diagnóstico de solo lectura con la opción 5 |
| Mismo modelo y compilación con Mi TV Kit instalado o inhabilitado tras recuperar Android TV | **6** para actualizar o reactivar con la copia del computador original |
| Mismo modelo y compilación con el Inicio personalizado de Home o Go basado en CleanYourTV | **7** para migrar y **8** para deshacer la migración |
| MiTV-AESP0 con Android TV 9, PI.2055 y teclado físico conectado | **9** para elegir la distribución, incluso sin instalar Mi TV Kit |

**Estado de las pruebas.** Con un MiTV-AESP0 real y un Mac con Apple Silicon se comprobaron la [migración y la vuelta atrás](documentacion/cambios.md#prueba-de-migración-en-home) y la [actualización de rc1 a rc2](documentacion/cambios.md#actualización-en-home). La instalación desde fábrica y la recuperación de Android TV se probaron en un simulador de ADB y siguen pendientes en hardware. Las [mediciones de Home](documentacion/ejemplo/README.md) corresponden a la personalización anterior que dio origen al proyecto.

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

Si migraste desde Home o Go, la biblioteca oculta el acceso «Inicio» del launcher anterior. Sigue instalado para que puedas recuperarlo con la opción 8 del asistente.

| Biblioteca | Centro de control |
| --- | --- |
| ![Biblioteca de aplicaciones](documentacion/ejemplo/biblioteca.png) | ![Controles de red, Bluetooth, memoria, ajustes y temporizador](documentacion/ejemplo/centro.png) |

El orden de favoritos es YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music. El asistente utiliza las apps ya instaladas. El Centro de control permite consultar accesorios y la batería que informan, ver la RAM, acceder al almacenamiento y configurar el temporizador. Liberar memoria es una acción manual.

## Teclado físico

Si al pulsar **Ñ** aparece **;**, revisa la distribución del teclado físico. Puede ser distinta del idioma de Android y de Gboard. [Android contempla un menú para cambiarla](https://developer.android.com/reference/android/provider/Settings#ACTION_HARD_KEYBOARD_SETTINGS), pero ese menú no está disponible en el Mi TV Stick con PI.2055 que probamos.

Al terminar de instalar, actualizar o migrar, el asistente **en el computador** pregunta si quieres revisar el teclado. Pulsa **s** para elegir la distribución o **Intro** para conservarla. Si el teclado está dormido, pulsa **Mayús**, espera unos segundos y elige **Volver a buscar el teclado**.

Si conectas un teclado más adelante, usa la **opción 9**. El menú de distribución no aparece al emparejarlo en la TV.

1. Conecta el teclado al Stick y despiértalo. Activa la depuración USB en una red privada de confianza y deja el Stick en Inicio sin reproducción.
2. Abre Mi TV Kit en el computador, elige **9 · Configurar un teclado físico** e indica la IP del Stick. Si hay varios teclados, selecciona el que corresponda.
3. Comprueba la distribución actual. Si quieres cambiarla, elige según los símbolos impresos en las teclas y confirma. Para **Español (España)** elige **1** cuando aparezca. Solo se muestran las alternativas disponibles en Android.

| Distribución | Cómo escribir @ |
| --- | --- |
| Español (España) | AltGr + 2 |
| Español (Latinoamérica) | AltGr + Q |
| Inglés (Estados Unidos) | Mayús + 2 |

4. Comprueba la ñ, las tildes y la arroba en un campo de búsqueda. Apaga la depuración al terminar.

Para volver al mapa genérico, usa **9 → Predeterminada de Android**. Para regresar a otra distribución, vuelve a elegirla. El ajuste se guarda en Android y puede compartirse entre teclados del mismo modelo. Se conserva al cambiar de launcher. El asistente respeta perfiles personalizados o con varios idiomas activos. La herramienta es temporal y no registra pulsaciones.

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
- El clima opcional utiliza ipwho.is para estimar la ciudad mediante la IP pública y envía coordenadas aproximadas a Open-Meteo. La búsqueda manual envía el texto introducido a Open-Meteo. Desactívalo desde el reloj si lo prefieres.
- El permiso de ubicación aproximada permite mostrar el nombre del Wi-Fi. Bluetooth permite consultar los accesorios conectados. El servicio de atajos filtra teclas y el enfoque de vinculación puede consultar ventanas de Ajustes. La confirmación de emparejamiento siempre la haces tú.
- Si activas la comparación, el asistente guarda PNG y CSV privados de un minuto por fase. Pueden verse cuentas, ciudad, red y recomendaciones personales. Revísalos antes de compartirlos. El asistente no los publica.
- El diagnóstico de TV Box consulta fabricante, modelo, versión, compilación e Inicio. La compatibilidad para instalar requiere comprobar cada modelo y firmware.

## Origen y mantenimiento

Proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv) de Gathin. Consulta los [cambios adaptados](documentacion/cambios.md), la [licencia MIT](LICENSE) y las licencias de [Outfit](launcher/FONT-LICENSE-OFL.txt) y [Fluent Emoji](launcher/ICONS-LICENSE-FLUENT-EMOJI.txt). Marcas y servicios pertenecen a sus respectivos titulares. Mi TV Kit es un proyecto comunitario sin afiliación con Xiaomi o Google.
