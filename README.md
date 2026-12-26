# Mi TV Kit

**Tus aplicaciones favoritas al encender el Xiaomi Mi TV Stick.** Organiza los accesos con el mando, consulta el clima y abre el Centro de control sobre la app que estés usando. El asistente para macOS, Windows y Linux te guía durante la instalación y guarda lo necesario para volver a Android TV.

**1.1.2** · [Descargar](#descargas) · [Instalar](#instalación) · [Personalizar](#personalizar-inicio) · [Recuperar Android TV](#recuperación) · [Preguntas frecuentes](#preguntas-frecuentes)

| Inicio de Android TV | Ejemplo de Inicio con Mi TV Kit |
| :---: | :---: |
| ![Inicio de Android TV con canales y recomendaciones](documentacion/imagenes/android-tv.png) | ![Seis aplicaciones favoritas sobre el lago, con reloj, temperatura y accesos a Wi-Fi, biblioteca y ajustes](documentacion/imagenes/inicio.png) |

## Qué cambia

| En el día a día | Con Mi TV Kit |
| --- | --- |
| Al encender | Una fila de favoritas y hasta dos filas adicionales que aparecen al llenarse la anterior. Sin canales de recomendaciones en Inicio. |
| Al cambiar de aplicación | Un toque en **Aplicaciones** abre la biblioteca. **Atrás** te devuelve a la pantalla de origen. |
| Al buscar un ajuste | Mantén **Aplicaciones** un segundo para consultar Wi-Fi, accesorios, memoria y almacenamiento o programar el reposo. |
| Por la noche | Puedes atenuar los menús sin cambiar el brillo del vídeo. El reloj del salvapantallas tiene su propio ajuste. |

Los atajos físicos de **Aplicaciones** son opcionales. El fondo del lago cambia con la hora local.

<table>
  <thead>
    <tr>
      <th width="25%" align="center">Ama&shy;ne&shy;cer</th>
      <th width="25%" align="center">Día</th>
      <th width="25%" align="center">Atar&shy;de&shy;cer</th>
      <th width="25%" align="center">No&shy;che</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><img src="instalador/assets/lago/wallpapers/amanecer.jpg" width="200" alt="Lago al amanecer"></td>
      <td align="center"><img src="instalador/assets/lago/wallpapers/dia.jpg" width="200" alt="Lago de día"></td>
      <td align="center"><img src="instalador/assets/lago/wallpapers/atardecer.jpg" width="200" alt="Lago al atardecer"></td>
      <td align="center"><img src="instalador/assets/lago/wallpapers/noche.jpg" width="200" alt="Lago de noche"></td>
    </tr>
  </tbody>
</table>

### Mi TV Kit en acción

<table>
  <tbody>
    <tr>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/centro.webp" width="460" alt="Centro de control con accesos a Wi-Fi, Bluetooth, memoria, almacenamiento y reposo"><br>
        <strong>Centro de control.</strong> Mantén pulsado <strong>Aplicaciones</strong> con los atajos activos para consultar la red y los accesorios, abrir Ajustes o programar el reposo.
      </td>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/biblioteca.webp" width="460" alt="Biblioteca con las aplicaciones instaladas y marcas verdes en las que aparecen en Inicio"><br>
        <strong>Biblioteca.</strong> Pulsa <strong>Aplicaciones</strong> con los atajos activos para abrir tus apps y ver cuáles están en Inicio.
      </td>
    </tr>
    <tr>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/clima.webp" width="460" alt="Pronóstico de cinco días con temperaturas y probabilidad de lluvia"><br>
        <strong>Clima.</strong> Pulsa <strong>OK</strong> sobre la temperatura para ver el pronóstico de los próximos cinco días.
      </td>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/avisos.webp" width="460" alt="Ajustes de avisos de conexión, desconexión y batería baja"><br>
        <strong>Ajustes de avisos.</strong> En <strong>Personalizar Inicio</strong> puedes elegir qué avisos de red y accesorios quieres ver.
      </td>
    </tr>
    <tr>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/wifi-desconectado.webp" width="460" alt="Aviso Wi-Fi desconectado en la parte inferior de Inicio"><br>
        <strong>Aviso de Wi-Fi.</strong> Un mensaje breve indica que el Stick se conectó a la red o perdió la conexión.
      </td>
      <td width="50%" valign="top">
        <img src="documentacion/imagenes/bluetooth-conectado.webp" width="460" alt="Aviso de teclado Bluetooth conectado en la parte inferior de Inicio"><br>
        <strong>Aviso de Bluetooth.</strong> Confirma cuándo se conecta o se desconecta un accesorio, como el teclado de la captura.
      </td>
    </tr>
  </tbody>
</table>

## Compatibilidad

La instalación requiere un **Xiaomi Mi TV Stick de primera generación**, modelo **MiTV-AESP0**, con **Android TV 9**, compilación **`PI.2055 release-keys`** y un único usuario principal. Consulta **Ajustes → Preferencias del dispositivo → Información** o usa la opción **5** del asistente.

| Situación | Qué elegir |
| --- | --- |
| Quieres conocer los cambios antes de conectar el Stick | **1 · Simular sin conexión** |
| Tienes el modelo compatible y usas el Inicio original | **2 · Instalar desde el Inicio de fábrica** |
| Ya usas Mi TV Kit y quieres actualizarlo | **6 · Comprobar, reactivar o actualizar** desde el mismo computador |
| Tienes otro Stick, una TV Box u otra compilación | **5 · Diagnóstico de solo lectura** si admite ADB por red en el puerto 5555 |
| Usas un Inicio compatible de CleanYourTV en el modelo indicado | **7 · Migrar**, con la posibilidad de volver mediante la **8** |
| Solo quieres configurar un teclado físico en el modelo compatible | **9 · Configurar un teclado físico**, incluso sin instalar Mi TV Kit |

> [!IMPORTANT]
> En un Mac se comprobó la instalación desde el Inicio de fábrica con los perfiles Personalizar y Completo, conservando los datos. También se verificó el ciclo de recuperación con la opción **3** y reactivación con la **6**. Queda pendiente la prueba del borrado opcional. Conserva la copia del asistente en el mismo computador.

## Descargas

Elige el ZIP **para tu computador**. Incluye el asistente, la aplicación de Android y la guía `LEEME.txt`. En macOS, consulta **menú Apple → Acerca de este Mac** para saber qué procesador tienes.

| Computador | Descargar Mi TV Kit 1.1.2 | Abrir tras extraer |
| --- | --- | --- |
| macOS · Apple Silicon | [ZIP para Apple Silicon](https://github.com/k-dennett/mi-tv-kit/releases/download/v1.1.2/mi-tv-kit-macos-arm64.zip) | `Mi TV Kit.command` |
| macOS · Intel | [ZIP para Intel](https://github.com/k-dennett/mi-tv-kit/releases/download/v1.1.2/mi-tv-kit-macos-intel.zip) | `Mi TV Kit.command` |
| Windows · x64 | [ZIP para Windows](https://github.com/k-dennett/mi-tv-kit/releases/download/v1.1.2/mi-tv-kit-windows-x64.zip) | `Mi TV Kit.exe` |
| Linux · x64 | [ZIP para Linux](https://github.com/k-dennett/mi-tv-kit/releases/download/v1.1.2/mi-tv-kit-linux-x64.zip) | `./mi-tv-kit` en una terminal |

El APK de Android está firmado. Los ejecutables de escritorio carecen de firma de editor. Si tu sistema bloquea el asistente, mantén las protecciones activas y revisa el origen de la descarga. También puedes [compilar desde el código](documentacion/compilar.md).

<details>
<summary>Cómo comprobar la descarga</summary>

Descarga [SHA256SUMS.txt](https://github.com/k-dennett/mi-tv-kit/releases/download/v1.1.2/SHA256SUMS.txt). Antes de extraer el ZIP, abre una terminal en su carpeta. Ejecuta el comando de tu sistema y compara los 64 caracteres del resultado con la línea del mismo archivo. Si difieren, descarta esa descarga.

| Sistema | Comando |
| --- | --- |
| macOS · Apple Silicon | `shasum -a 256 mi-tv-kit-macos-arm64.zip` |
| macOS · Intel | `shasum -a 256 mi-tv-kit-macos-intel.zip` |
| Windows · PowerShell | `Get-FileHash .\mi-tv-kit-windows-x64.zip -Algorithm SHA256` |
| Linux | `sha256sum mi-tv-kit-linux-x64.zip` |

</details>

## Instalación

**Si ya usas Mi TV Kit**, abre el asistente del nuevo ZIP en el computador y la cuenta de la instalación original. Prepara la conexión como indica el paso 2, elige **6** y confirma con `ACTUALIZAR` cuando se te indique. Se conservan tus preferencias y datos. Apaga la depuración USB al terminar.

![Menú numerado del asistente de Mi TV Kit en Terminal](documentacion/imagenes/asistente.png)

Este es el menú del asistente de Mi TV Kit en el computador. Escribe el número de la opción y pulsa Intro. Con **1** puedes simular la instalación sin conectar el Stick. Con **9** puedes configurar un teclado físico.

1. **Extrae el ZIP y abre el asistente.** Elige **1** para ver una simulación del perfil completo sin conectar el Stick. Vuelve a abrirlo cuando quieras instalar.
2. **Prepara la conexión.** Conecta ambos equipos a la misma red privada de confianza. En el Stick, entra en **Ajustes → Preferencias del dispositivo → Información** y pulsa siete veces **Compilación**. En **Opciones para desarrolladores**, activa **Depuración USB**. Consulta la IP en **Información → Estado**. Deja el Stick en Inicio sin reproducir contenido.
3. **Elige 2 e introduce la IP.** Si falta ADB, el asistente te ofrecerá descargar las herramientas de Google tras aceptar su licencia. Autoriza en la TV únicamente la solicitud de tu computador.
4. **Comprueba el nombre del Stick y elige un perfil.** Para usar los atajos del mando y conservar los demás servicios, elige **Personalizar**, acepta los atajos y omite la limpieza.

   | Perfil | Qué incluye |
   | --- | --- |
   | **1 · Solo Inicio** | Lago, favoritas, reloj, salvapantallas a los 5 minutos, reposo a los 15 y animaciones a 0,5×. |
   | **2 · Personalizar** | Añade a tu elección atajos, ayuda para vincular accesorios, nombre del Wi-Fi, clima, optimización de Prime Video y limpieza. |
   | **3 · Completo** | Activa las funciones opcionales y puede desactivar [hasta 21 paquetes](documentacion/paquetes.md), incluidos TalkBack, Mi Cast y el actualizador de Xiaomi. |

5. **Revisa la lista antes de confirmar.** Si aparece la pregunta de borrado, pulsa **Intro** para conservar los datos. Escribe `INSTALAR` para aplicar el plan. El asistente guarda una copia local y comprueba que Mi TV Kit abre antes de desactivar el Inicio original. Mantén el Stick encendido y espera al resumen.
6. **Comprueba el resultado.** Pulsa la casita. Si activaste los atajos, prueba un toque y una pulsación larga en **Aplicaciones**. Comprueba también la voz, Google Cast y el mando del móvil. Si aparece **Revisar**, conserva la copia y consulta [cómo repetir la comprobación](#recuperación).
7. **Apaga la depuración USB.** Puedes hacerlo desde el asistente al terminar. Si cancelaste la operación, apágala en los ajustes de la TV.

> [!WARNING]
> **El borrado es opcional e irreversible.** Solo si eliges limpieza, escribes `BORRAR` y confirmas la instalación se eliminan datos y caché de los paquetes seleccionados que se acaban de desactivar. Esto incluye la distribución del Inicio original. La recuperación no reconstruye los datos borrados.

## Personalizar Inicio

Mantén **OK** sobre el engranaje de Inicio y elige **Personalizar Inicio**. También puedes mantener **OK** en **Ajustes del dispositivo** del Centro de control. Usa **← →** para recorrer las cinco secciones y **↓** u **OK** para entrar. **Atrás** regresa al origen. Al volver se abre la última sección que visitaste.

| Diseño y capacidad | Salvapantallas |
| :---: | :---: |
| ![Vista previa con seis accesos y capacidad para dieciocho](documentacion/imagenes/diseno.png) | ![Reloj móvil con fecha y clima sobre fondo negro](documentacion/imagenes/reloj.png) |

- **Diseño.** Elige de 4 a 7 columnas y de 0 a 2 filas debajo de favoritas. La vista previa cambia al mover el foco. **OK** guarda la selección. Con seis columnas caben 6, 12 o 18 accesos. El diseño inicial usa una fila adicional y un 85 % de opacidad.
- **Cabecera.** Ajusta el formato de hora, los segundos, el clima de mañana y los nombres del Stick y del Wi-Fi. Con el clima activo, pulsa **OK** en la temperatura para ver cinco días de pronóstico.
- **Pantalla.** En **Modo nocturno**, elige Auto (de 19:00 a 07:00), Activado o Desactivado. La atenuación puede ser del 26 %, 45 % o 60 %. El 0 % apaga el modo. **Salvapantallas tenue** controla por separado el reloj que cambia de posición cada minuto.
- **Avisos.** Elige si quieres ver conexiones, desconexiones y alertas de batería al 20 % o menos cuando el accesorio informa el nivel.
- **Ayuda.** Consulta la versión instalada y los gestos del mando.

### Organizar las aplicaciones

El orden inicial es **YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music**. Solo aparecen las apps instaladas.

1. Abre la biblioteca desde la barra superior o con **Aplicaciones** si activaste los atajos. La marca verde identifica los accesos visibles en Inicio.
2. Mantén **OK** en una app y elige **Editar Inicio**. Recorre las apps con las flechas y pulsa **OK** para añadir o quitar cada acceso. Los cambios se guardan al momento.
3. Pulsa **Atrás** para salir. Si tienes al menos dos accesos en Inicio, mantén **OK** sobre uno y elige **Mover**. Usa las flechas para colocarlo y pulsa **Atrás** dos veces para terminar.

Quitar un acceso conserva la aplicación en la biblioteca. Si solo tienes favoritas y están llenas, libera un lugar o amplía las filas. Si ya usas filas adicionales y se llenan, tendrás que confirmar antes de desplazar otro acceso.

### Audio y batería Bluetooth

Abre **Centro de control → Bluetooth → Reconectar audio** y elige unos audífonos o un parlante ya vinculado. Si el sonido sale por otro accesorio, **Cancelar** mantiene la salida actual y **Cambiar audio** lo pasa al que elegiste. Puedes dejar ambos encendidos y vinculados.

Al abrir Bluetooth verás primero los nombres. Espera unos segundos para que aparezcan los porcentajes disponibles. En las pruebas, los HUAWEI FreeClip 2 informaron su batería. El Bose SoundLink Micro aparece solo con su nombre cuando hay varios accesorios conectados porque el Stick no obtiene un nivel fiable.

### Teclado físico

Conecta el teclado y pulsa **Mayús** para despertarlo. En el computador, elige **9**, selecciona el teclado y confirma la distribución inicial. Si están disponibles las tres, **Ctrl + Espacio** cambia entre ellas. Android recuerda la última por modelo.

| Para escribir @ | Español de Latinoamérica | Español de España | Inglés de EE. UU. internacional |
| --- | --- | --- | --- |
| Combinación | AltGr + Q | AltGr + 2 | Mayús + 2 |

Con **9 → 5** puedes dejar una sola distribución y con **9 → 4** volver a la predeterminada de Android. Apaga la depuración al terminar.

## Recuperación

Usa **el mismo computador y la misma cuenta de usuario**. Activa temporalmente la depuración, deja el Stick en Inicio sin reproducción e indica su IP actual. La copia local del asistente permite reconocer el dispositivo aunque su IP haya cambiado.

| Quiero… | Opción y resultado |
| --- | --- |
| Volver a Android TV después de instalar con **2** | **3** y `RESTAURAR`. El asistente reactiva y comprueba el Inicio original antes de inhabilitar Mi TV Kit. Recupera los ajustes y paquetes registrados. |
| Recuperar solo el actualizador de Xiaomi | **4** y `RESTAURAR`. Mantienes Mi TV Kit como Inicio. |
| Comprobar la instalación o reactivarla tras usar **3** | **6**. Con la misma versión activa verás el resumen. Para reactivar, revisa los permisos y confirma con `REACTIVAR`. |
| Volver a CleanYourTV después de migrar con **7** | **8** y `REVERTIR`. Vuelven su Inicio, sus atajos y su salvapantallas. Mi TV Kit conserva sus preferencias. |

Si pierdes la conexión, vuelve a la misma red y usa **3** para una instalación o **8** para una migración. Si Android muestra la pantalla de recuperación de Google, **mantén el Stick encendido y evita reiniciarlo** hasta recuperar el Inicio original.

## Preguntas frecuentes

**¿Necesito restablecer el Stick de fábrica o tener acceso root?**

Puedes instalar desde el Inicio original sin restablecer el equipo y sin acceso root. El asistente comprueba el modelo, la compilación y el usuario antes de modificar el Stick.

**¿Se conservan mis cuentas, mis apps y Google Cast?**

Sí. La instalación conserva las cuentas y las apps de streaming. Google Cast, la búsqueda por voz y el mando del móvil quedan fuera de la limpieza. Mi Cast es un servicio distinto de Xiaomi. Para mantenerlo, elige Solo Inicio o Personalizar. Si usas TalkBack, consérvalo activo.

**¿Qué hago si ya uso CleanYourTV?**

En el modelo compatible, deja su Inicio activo, elige **7**, revisa los permisos y confirma con `MIGRAR`. El asistente conserva el Inicio anterior con sus datos y omite la limpieza. Si elegiste una ciudad manualmente, vuelve a seleccionarla en Mi TV Kit.

**¿Por qué no se abre la biblioteca sobre el vídeo?**

En los ajustes de accesibilidad de Android TV, comprueba que **Atajos de Aplicaciones** esté activo. También puedes abrir la biblioteca desde la barra superior de Inicio. Algunas apps ponen el vídeo en pausa cuando otro panel recibe el foco.

**¿Qué son las tarjetas de módulos?**

Algunas apps pueden ofrecer una tarjeta con título y descripción en lugar de su icono habitual. Tú decides si la muestras. Mantén **OK** sobre el engranaje de Inicio y elige **Tarjetas de módulos** para cambiar de opinión. La opción solo aparece si hay tarjetas compatibles, incluso si las has ocultado todas.

**¿Cómo corrijo la ciudad o desactivo el clima?**

Mantén **OK** sobre el clima en Inicio. Pulsa **Elegir ciudad para esta red** para corregir la ubicación o **Desactivar clima** para apagarlo. Puedes volver a la ubicación automática con **Detectar por IP**.

**¿Qué hago si el asistente no encuentra el Stick?**

Comprueba que ambos equipos estén en la misma red privada, que la IP siga vigente y que hayas aceptado la solicitud de depuración en la TV. Vuelve a abrir el asistente y usa la opción **5** antes de intentar instalar.

**¿Dónde está mi copia de recuperación?**

El asistente muestra la ruta al guardarla. Busca la carpeta `MiTVKit` en `~/Library/Application Support` en macOS, `%APPDATA%` en Windows o `~/.config` en Linux si usas la ubicación predeterminada. Conserva la carpeta de tu Stick, incluso después de recuperar Android TV.

**¿Puedo comparar el consumo en mi Stick?**

La opción **2** permite guardar una captura y un minuto de lecturas antes y después de instalar. Compara los resultados en reposo y con tiempos similares desde el encendido. La memoria disponible también depende de las aplicaciones abiertas y del trabajo de Android en segundo plano.

## Datos y permisos

- **Red local.** La conexión ADB de Android 9 no está cifrada. Usa una red privada y apaga la depuración cuando termines.
- **Clima opcional.** ipwho.is recibe la IP pública para estimar la ciudad. Open-Meteo recibe coordenadas aproximadas y, si buscas una ciudad, el texto de búsqueda.
- **Mando y accesorios.** Los atajos filtran teclas. La ayuda de vinculación puede consultar ventanas de Ajustes y tú confirmas cada vinculación. Bluetooth permite consultar accesorios. Mostrar el nombre del Wi-Fi requiere ubicación aproximada.
- **Archivos locales.** La copia de recuperación guarda ajustes y estados de paquetes. Las capturas opcionales pueden mostrar cuentas, ciudad y red. Revísalas antes de compartirlas.

## Créditos y licencia

Proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv) de Gathin. Se conservan las autorías y la [licencia MIT](LICENSE). Mi TV Kit utiliza [Outfit](launcher/FONT-LICENSE-OFL.txt) y [Fluent Emoji](launcher/ICONS-LICENSE-FLUENT-EMOJI.txt). Las marcas pertenecen a sus titulares. El proyecto no está afiliado a Xiaomi ni a Google.

[Notas de la versión](documentacion/cambios.md) · [Compilación y firma](documentacion/compilar.md) · [Seguimiento de CleanYourTV](documentacion/actualizaciones.md)
