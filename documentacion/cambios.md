# Cambios de Mi TV Kit

## 1.2.3

**Revisión 32** · [Lanzamiento y descargas](https://github.com/k-dennett/mi-tv-kit/releases/tag/v1.2.3)

Si actualizas desde la 1.2.0, también recibes los cambios de la [1.2.1](#121) y la [1.2.2](#122).

- **Avisos en el salvapantallas.** Los avisos de Bluetooth, Wi-Fi y batería que elijas en **Personalizar Inicio → Avisos** aparecen durante tres segundos sin cerrar el reloj. Se muestran arriba o abajo según el espacio disponible y respetan el ajuste de brillo del salvapantallas. El Stick sigue en silencio cuando está en suspensión.
- **Arranque sin hora.** El salvapantallas distingue entre falta de conexión, espera de sincronización y hora manual. Una flecha te devuelve a la pantalla anterior. Cuando Android tiene una hora válida, vuelven el reloj y la fecha.

Usa la opción **6** para actualizar conservando tus preferencias. Para volver al Inicio anterior, consulta la [guía de recuperación](../README.md#recuperación).

### Pruebas de la revisión 32

- **Teclado y reloj.** En el MiTV-AESP0 con Android TV 9 y PI.2055, Android generaba los avisos de conexión y desconexión del teclado con la 1.2.2, pero quedaban ocultos tras el salvapantallas. Al actualizar a la 1.2.3 con la opción **6**, ambos avisos se vieron en el televisor y el reloj siguió en pantalla. Al apagar el teclado, Bluetooth puede tardar unos segundos en confirmar que se perdió el enlace.
- **Navegación.** Tras salir del salvapantallas, se probaron los dos gestos de Aplicaciones con un mando virtual desde Información de Android. En ambos casos Atrás volvió a la pantalla de origen.
- **Pruebas locales.** Pasaron 460 pruebas de Android, 28 de Python y las pruebas de Go. Se verificaron la firma y los cuatro ZIP. Los mensajes de espera se comprobaron con estados simulados de hora y conexión. Se mantuvieron la red y el reloj del equipo.

## 1.2.2

**Revisión 31** · Versión de prueba incluida en la [1.2.3](#123).

- **Biblioteca y Centro de control.** Los paneles de Inicio se abren y cierran con un fundido breve. La biblioteca muestra el marco de selección desde el primer dibujo y reutiliza las primeras miniaturas al volver a abrirla. Una flecha o un toque rápido en OK durante la carga ya no actúa sobre las tarjetas de detrás. Atrás sigue disponible para cancelar.
- **Avisos de audio.** Si falla la conexión de los FreeClip 2, el aviso sugiere abrir el estuche o revisar si otro equipo los está usando. Los mensajes distinguen un accesorio apagado o en uso, el servicio Bluetooth no disponible y un fallo al cambiar la salida.
- **Nombre Bluetooth.** En el MiTV-AESP0 con PI.2055, si Bluetooth recupera el nombre de fábrica «MiTVStick», el Inicio predeterminado con el perfil Lago vuelve a aplicar el nombre de Android TV. Se respetan los demás nombres y las vinculaciones. No se activa Bluetooth si estaba apagado.

Usa la opción **6** para actualizar conservando tus preferencias. Para volver al Inicio anterior, consulta la [guía de recuperación](../README.md#recuperación).

### Pruebas de la revisión 31

- **Nombre del Stick.** En el MiTV-AESP0 con Android TV 9 y PI.2055, el primer reinicio con la revisión 30 volvió a dejar Bluetooth con el nombre de fábrica. Al actualizar a la 31, Inicio recuperó el nombre de Android TV sin pasar por Ajustes. Tras el segundo reinicio, Android TV, Bluetooth y Google Cast mostraron el mismo nombre. El mando, el teclado y los auriculares conservaron sus vinculaciones.
- **FreeClip 2.** Con los auriculares en el estuche cerrado, un intento manual mostró un único aviso con la sugerencia de abrir el estuche o comprobar si otro equipo los estaba usando. El mando siguió conectado.
- **Simulaciones en el Stick.** Se comprobaron los 1.440 minutos del día con y sin hora válida, los modos manuales, 100 secuencias Bluetooth, la protección de los nombres personalizados, el límite de memoria de las miniaturas y las teclas de navegación durante la carga.
- **Pruebas locales.** Pasaron 456 pruebas de Android, 28 de Python y las pruebas de Go, también con detección de condiciones de carrera. Se verificaron la firma del APK y los cuatro ZIP. Se probó la simulación del asistente en un Mac con Apple Silicon y con el ejecutable Intel bajo Rosetta.

## 1.2.1

**Revisión 29** · Versión de prueba incluida en la [1.2.3](#123).

- **Encendido sin hora.** El lago automático muestra la imagen de día y el modo nocturno en Auto queda sin atenuación hasta que Android ajuste la hora. Se respetan las opciones manuales. Con la hora válida, el fondo y el modo nocturno funcionan incluso sin Internet.
- **Reloj y clima.** Si falta la hora, Inicio y el salvapantallas muestran «Esperando la hora…» y el temporizador de reposo indica los minutos restantes. Al sincronizarse el reloj, Inicio recupera el horario y retoma la consulta del clima si está activado.
- **Avisos Bluetooth.** Se descartan los intentos fallidos de conectar el audio y los avisos pendientes al entrar en reposo. Se conservan las conexiones del mando y las desconexiones confirmadas.
- **Fondo y memoria.** Inicio recupera las imágenes si Android tarda en montar el almacenamiento y tolera un color de fondo vacío. Se descartan las lecturas de RAM superiores al total instalado. [Revisión de CleanYourTV](actualizaciones.md#revisión-para-mi-tv-kit-121).

Para actualizar desde una instalación activa, elige **6** y confirma con `ACTUALIZAR`. Se conservan el tema, las aplicaciones y las preferencias. Para volver al Inicio anterior, sigue la [guía de recuperación](../README.md#recuperación).

### Pruebas de la revisión 29

- **Actualización y reinicio.** En un MiTV-AESP0 con Android TV 9 y PI.2055 se actualizó de 1.2.0 a 1.2.1 con la opción **6**. Se conservaron las 90 aplicaciones y su estado, los 19 ajustes y los 7 permisos revisados, los archivos del tema Lago y la copia de recuperación. Tras reiniciar, Inicio conservó las nueve tarjetas en el mismo orden. La primera lectura ya tenía hora válida. El clima estaba desactivado.
- **Nombre del Stick.** Android TV y Google Cast conservaron el nombre. Bluetooth recuperó el nombre de fábrica tras el reinicio. Volver a elegir el nombre actual en los ajustes de Android TV lo sincronizó con Bluetooth. La [revisión 31](#pruebas-de-la-revisión-31) corrige la pérdida de ese nombre al reiniciar.
- **Audio y mando.** Con los FreeClip 2 en su estuche cerrado, un intento manual de reconexión mostró un único aviso de que el audio no se pudo conectar. El mando siguió conectado y los auriculares conservaron la vinculación. Quedaron activos los avisos de conexión, desconexión y batería baja.
- **Inicio y reproducción.** Con un mando virtual se completaron diez ciclos de biblioteca y Centro de control. Desde Ajustes, un toque y una pulsación larga abrieron los paneles correspondientes y Atrás devolvió a la misma pantalla. Se recorrieron las cinco pestañas de personalización y se comprobó el movimiento del reloj. Google Cast reprodujo un vídeo local sin audio y al terminar volvió a Inicio.
- **Modo nocturno.** Se recorrieron los tres modos y se recuperó Auto al 45 %. Las capturas digitales confirmaron la atenuación de los menús. El brillo físico del televisor queda fuera de esta medición.
- **Simulaciones en el Stick.** Con la hora y los eventos Bluetooth simulados se reprodujeron en la 1.2.0 el fondo de noche, la atenuación y el falso aviso de desconexión. En la 1.2.1 se comprobaron los 1.440 minutos del día con y sin hora válida, las cuatro fases del lago, los modos manuales y 100 secuencias de conexión y desconexión. Se mantuvieron intactos la red y el reloj del sistema.
- **Pruebas locales.** Pasaron 447 pruebas de Android, 28 de Python y las pruebas de Go, también con detección de condiciones de carrera. Se verificaron la firma del APK y la integridad de los cuatro ZIP. Se ejecutó la simulación del asistente en macOS con Apple Silicon y con el ejecutable Intel bajo Rosetta.

## 1.2.0

**Revisión 28** · [Lanzamiento y descargas](https://github.com/k-dennett/mi-tv-kit/releases/tag/v1.2.0)

- **Limpieza reversible.** Se retiró la opción `BORRAR`. El asistente inhabilita los paquetes seleccionados y conserva sus datos y caché. Se mantienen las copias de recuperación de versiones anteriores.
- **3 · Recuperar Android TV.** Si se perdió la respuesta de ADB al instalar, el asistente verifica el APK antes de inhabilitar Mi TV Kit. Si el APK difiere, conserva la copia para revisar el caso.
- **8 · Volver a CleanYourTV.** El asistente comprueba que el Stick esté en Inicio antes de revertir una migración activa. En una migración interrumpida, sigue disponible la recuperación.
- **Vinculación Bluetooth.** Al personalizar o reactivar, Intro activa el foco de **Sincronizar**. Puedes escribir **n** para omitirlo. Tú confirmas cada vinculación con **OK**.

### Pruebas de la revisión 28

- En el **TV Stick Mi** se actualizó desde la 1.1.5 con **6** y se completó **7 → 8** con CleanYourTV 3.8. La opción **8** se detuvo tanto con Ajustes en primer plano como al apartar la copia después del resumen. Tras reponer la copia y volver a Inicio, CleanYourTV recuperó su reloj, sus ajustes y su permiso de ubicación. El asistente retiró el permiso temporal de Mi TV Kit.
- En el mismo Stick restablecido se completó **2 → 3 → 6**. La opción **2** inhabilitó 18 paquetes con el perfil Personalizar y conservó las aplicaciones instaladas. Se verificó que escribir la palabra retirada en la confirmación cancela la instalación. La opción **3** recuperó el Inicio de Android TV y sus ajustes y archivó la copia. La opción **6** reactivó Mi TV Kit con su tema, sus datos y una copia nueva. También se comprobó el diagnóstico **5** como consulta sin cambios.
- La opción **2** precompiló Prime Video 5.2.38 y la **3** devolvió esa misma versión a su modo de compilación anterior. Google Cast, la búsqueda por voz y el mando del móvil quedaron habilitados.
- Con el mando físico del **TV Stick Mi** se comprobó la salida del reposo, la casita, un toque en **Aplicaciones** para abrir la biblioteca, una pulsación larga para abrir el Centro de control y el retorno con **Atrás** desde ambos paneles. También funcionó una búsqueda con el micrófono.
- **Google Cast** reprodujo un video local enviado desde el Mac sin añadir una cuenta al Stick. Se cerró la transmisión y se comprobaron Inicio y la copia de recuperación.
- Se comprobó la salida de audio por Bluetooth durante la reproducción. Si **Sincronizar** necesita una flecha antes de pulsar **OK**, revisa el [foco de vinculación Bluetooth](../README.md#audio-y-batería-bluetooth).
- La opción **9** configuró y verificó las tres distribuciones del teclado físico y conservó la copia de recuperación. Se comprobó la escritura y el cambio entre ellas con **Ctrl + Espacio**.
- El servicio del mando móvil se mantuvo habilitado. La navegación desde un teléfono quedó fuera de la prueba física de esta revisión.

[Resultados de la validación](validacion-12.md) · [Revisión de los 138 commits nuevos de CleanYourTV](actualizaciones.md#revisión-para-mi-tv-kit-120)

## 1.1.5

**Revisión 27** · [Lanzamiento y descargas](https://github.com/k-dennett/mi-tv-kit/releases/tag/v1.1.5)

- **7 · Migrar desde CleanYourTV 3.8.** El asistente reconoce el permiso de ubicación precisa. Si ya está concedido, Mi TV Kit recibe solo ubicación aproximada para mostrar el nombre del Wi-Fi. Al volver con **8**, CleanYourTV conserva su permiso y Mi TV Kit pierde el que recibió durante la migración.

### Pruebas de la 1.1.5

- **Actualización con la opción 6 en el TV Stick Go.** Se pasó de **1.1.4 a 1.1.5, revisión 27**, con el instalador oficial. La copia de recuperación siguió siendo idéntica. Se conservaron el tema Lago, el orden de las favoritas, la pantalla de Personalizar Inicio, los 16 ajustes y los 7 permisos comprobados. Android mantuvo el directorio de datos y la fecha original de instalación de Mi TV Kit. En las 90 aplicaciones del Stick se comprobó que siguieran instaladas y con el mismo estado de habilitación.
- **Migración con la opción 7 en el TV Stick Mi.** Tras actualizar Mi TV Kit con **6** y volver a CleanYourTV 3.8, se inició un ciclo nuevo con el ZIP firmado de la revisión 27. La opción **7** creó la copia de migración, activó Mi TV Kit como Inicio y le concedió ubicación aproximada. CleanYourTV conservó su permiso de ubicación precisa.
- **Vuelta con la opción 8 en el mismo Stick.** Se apartó temporalmente la copia después del resumen. El asistente se detuvo sin cambiar el Inicio, los ajustes ni los permisos. Con la copia repuesta, **8** devolvió CleanYourTV como Inicio con su reloj y el permiso preciso. Se conservaron las aplicaciones instaladas y los ajustes comprobados. El asistente retiró el permiso temporal de Mi TV Kit y conservó sus datos.
- **Regresión de la opción 7.** La prueba automática cubre CleanYourTV 3.8 con el permiso concedido y con el permiso solo declarado.

## 1.1.4

**Revisión 26** · [Lanzamiento y descargas](https://github.com/k-dennett/mi-tv-kit/releases/tag/v1.1.4)

- **8 · Volver a CleanYourTV.** El asistente se detiene si la copia de migración cambia o deja de estar disponible después del resumen. Puedes revisar la copia y volver a elegir **8**.

### Pruebas de la 1.1.4

- **TV Stick Go.** Se actualizó de 1.1.3 a 1.1.4 con la opción **6**. Luego se recuperó el Inicio de Android TV con **3** y se reactivó Mi TV Kit con **6**. Se conservaron el tema Lago, las aplicaciones instaladas y los ajustes comprobados.
- **Mando físico y voz.** Después de reactivar Mi TV Kit, la casita abrió Inicio. Un toque en **Aplicaciones** abrió la Biblioteca, una pulsación larga abrió el Centro de control y **Atrás** regresó a la pantalla anterior. También funcionó la búsqueda por voz.
- **Simulación de la opción 8.** Se comprobó que la recuperación se detiene antes de modificar el Stick si la copia cambia o desaparece después del resumen.
- **Opción 8 en el TV Stick Mi.** Se migró desde CleanYourTV 3.8 con un ajuste local de la opción **7**. La opción **8** oficial se detuvo al retirar temporalmente la copia después del resumen. Con la copia repuesta, devolvió CleanYourTV como Inicio y conservó su reloj, las aplicaciones, los ajustes comprobados y su permiso de ubicación. El asistente retiró el permiso que había concedido a Mi TV Kit.

## 1.1.3

**Revisión 25** · [Lanzamiento y descargas](https://github.com/k-dennett/mi-tv-kit/releases/tag/v1.1.3)

### En el televisor

- Si el Stick arranca sin la hora correcta, el lago conserva la última imagen disponible hasta que Android sincronice el reloj. Se mantienen las cuatro fases.
- Inicio adapta las imágenes grandes de las aplicaciones al tamaño de sus tarjetas, incluido el aumento al enfocarlas. Se conserva el orden de las favoritas.
- **Centro de control → Actualizar aplicaciones** abre Google Play. En **Personalizar Inicio → Ayuda** puedes consultar cómo revisar los atajos, actualizar Mi TV Kit con la opción **6** y recuperar el Inicio anterior con **3** u **8**.

### En el computador

- **6 · Actualizar sin la copia original.** Si Mi TV Kit está activo, confirma con `ACTUALIZAR`. El asistente crea y verifica una copia local antes de actualizar y conserva las preferencias y los datos del Stick. Con la misma versión, `GUARDAR` permite crear la copia sin reinstalar. Si ya existe una copia, se respeta. Una copia dañada o ajena detiene el proceso.
- La nueva copia permite volver al Inicio de Android TV con **3** o a CleanYourTV con **8**. No reconstruye los ajustes ni los paquetes de antes de instalar Mi TV Kit. Consulta los [límites de recuperación](../README.md#recuperación).
- El asistente reconoce Prime Video 5.2.38 de fábrica. Si instalaste desde Android TV y Mi TV Kit está activo, la opción **6** permite precompilar versiones compatibles al comprobar o actualizar. Escribe `OPTIMIZAR` para aceptar o pulsa Intro para omitirlo. Ocupa más espacio y la diferencia al abrirlo puede ser pequeña. Al recuperar Android TV con **3** se intenta restablecer el modo anterior si Prime Video conserva la misma versión.
- Cuando aparece **Revisar**, el resumen indica dónde comprobar el ajuste y cómo repetir la revisión. Las guías de los cuatro ZIP incluyen soluciones rápidas.
- Antes de aplicar **3** o **4**, el asistente muestra el nombre del Stick y comprueba que la copia siga siendo la misma, que no haya reproducción y que estés en Inicio. Desde la pantalla de recuperación de Google, **3** permite rescatar el Inicio de fábrica.
- El [README](../README.md) distingue la versión del código de la última descarga publicada. Las capturas se actualizaron con nombres de ejemplo.

### Qué se ha comprobado

En el **TV Stick Go**, un Mi TV Stick de primera generación con Android TV 9, se actualizó de **1.1.2 a 1.1.3 (revisión 25)** con la opción **6**. El asistente de macOS creó y verificó la copia antes de instalar porque faltaba la original. Se conservaron las favoritas y su orden, la pantalla de Personalizar Inicio, los 16 ajustes de Android consultados, los 7 permisos comprobados y las 90 aplicaciones instaladas. Android conservó el directorio de datos de Mi TV Kit. Los datos privados de cada aplicación quedaron fuera de la comprobación directa.

Con la 1.1.3 se simuló la vuelta a Android TV y CleanYourTV con la copia nueva.

En un Stick físico se comprobó la optimización de Prime Video con la opción **6** y por separado que Android admite volver al modo anterior. La diferencia de apertura fue pequeña. La recuperación conjunta con **3** se ha probado en simulación. Quedan pendientes las mediciones de memoria de la 1.1.3 y la prueba del borrado opcional.

Consulta la [revisión de los 244 commits de CleanYourTV](actualizaciones.md#revisión-para-mi-tv-kit-113) para ver qué cambios se adaptaron y cuáles se dejaron fuera.

## 1.1.2

- En Android TV 9, el reloj de Mi TV Kit aparece directamente al entrar al salvapantallas y conserva el fundido al cambiar de posición cada minuto.

## 1.1.1

- Corrige **6 · Reactivar** en los Xiaomi Mi TV Stick que siguen abriendo el Inicio de Android TV después de elegir Mi TV Kit. El asistente verifica que Mi TV Kit se abre antes de inhabilitar el Inicio original cuando hace falta y deja disponible la recuperación con la opción **3**.
- Se comprobó en un Stick físico el ciclo **3 → 6** con el asistente corregido y el APK oficial 1.1.0. La casita abrió Android TV tras recuperarlo y volvió a Mi TV Kit tras reactivarlo. El borrado opcional sigue pendiente de prueba en hardware.

## 1.1.0

- **Reconectar audio** permite elegir un accesorio vinculado en el Centro de control. Si el audio está en otro accesorio, Mi TV Kit pide confirmación antes de cambiar la salida. El cambio se comprobó del Bose SoundLink Micro a los HUAWEI FreeClip 2 con ambos conectados.
- El panel Bluetooth muestra los porcentajes a medida que termina cada consulta. Si hay varios accesorios conectados, solo añade texto de batería a los que informan un nivel. Se comprobó la lectura de los FreeClip 2. El Bose SoundLink Micro sigue sin entregar un nivel verificable.
- Los avisos de audífonos y parlantes siguen el estado de la conexión de audio. Una consulta de batería ya no se anuncia como desconexión del audio.
- Con la compilación de prueba se verificó la instalación desde el Inicio de fábrica en un Stick físico con el perfil Personalizar. Tras volver a vincular ambos accesorios, cancelar mantuvo el sonido en el Bose y confirmar lo pasó a los FreeClip 2 con el parlante encendido.

## 1.0.1

- Corrige la instalación desde el Inicio original del Xiaomi Mi TV Stick. El asistente guarda el estado de las aplicaciones activas y verifica el cambio de Inicio antes de continuar con la limpieza.
- Oculta Android TV Remote Service en la Biblioteca del perfil Lago al instalar o actualizar. El mando del móvil sigue habilitado.
- Se comprobó en un Stick físico la instalación desde fábrica con el asistente corregido en macOS, el perfil Completo y la conservación de datos. Quedan pendientes la recuperación en el mismo ciclo y el borrado opcional.

## 1.0.0

**Primera versión pública** · [Descargas](../README.md#descargas) · [Instalación](../README.md#instalación) · [Recuperación](../README.md#recuperación)

Mi TV Kit reúne una pantalla de Inicio para el Xiaomi Mi TV Stick de primera generación y un asistente en español para macOS, Windows y Linux.

### En el televisor

- **Inicio con el lago en cuatro fases.** Elige de cuatro a siete columnas, hasta dos filas adicionales y la transparencia de la barra. La vista previa indica cuántas aplicaciones caben.
- **Biblioteca y Centro de control.** Con los atajos activos, toca Aplicaciones para abrir la biblioteca o mantén pulsado el botón para abrir el Centro. Edita varios accesos seguidos, consulta accesorios y programa el reposo. Pulsa Atrás para volver a la tarjeta del Inicio o a la aplicación que estabas usando.
- **Clima y reloj.** Consulta los próximos cinco días, corrige la ciudad manualmente y ajusta el brillo del salvapantallas por separado. El modo nocturno atenúa los menús de Mi TV Kit sin modificar el vídeo.
- **Personalización y ayuda.** Ajusta los avisos de Wi-Fi y Bluetooth, consulta los gestos del mando y vuelve a la última sección visitada. El menú del engranaje muestra las tarjetas de módulos cuando hay alguna compatible. En Pantalla puedes elegir el Inicio predeterminado si Android ofrece un selector.

### En el computador

- Simula el plan sin conexión, comprueba la compatibilidad y elige entre Solo Inicio, Personalizar y Completo. Revisa [los paquetes de cada perfil](paquetes.md) antes de confirmar.
- Conserva la copia local para recuperar Android TV o deshacer una migración compatible de CleanYourTV. El asistente indica la opción de regreso en el resumen final.
- Configura un teclado físico en español de Latinoamérica, español de España o inglés de EE. UU. internacional y cambia con **Ctrl + Espacio**.

La instalación requiere **MiTV-AESP0**, **Android TV 9**, **PI.2055 release-keys** y un único usuario principal. Los demás modelos admiten diagnóstico de solo lectura por ADB. El ciclo completo desde el Inicio de fábrica hasta la recuperación sigue pendiente de validación en un Stick físico. El borrado opcional de datos es irreversible.

### Origen y atribuciones

Mi TV Kit es un proyecto independiente basado en [CleanYourTV](https://github.com/Gathin23/cleanyourtv), de Gathin. Conserva el historial de Git, las autorías y las fusiones [hasta la revisión de origen](https://github.com/Gathin23/cleanyourtv/commit/2dddc26058c59f5b308a4064d20b17be1346b105).

Entre las aportaciones de CleanYourTV que orientan el proyecto están la [detección de la recuperación de Google](https://github.com/Gathin23/cleanyourtv/pull/4993), la [comprobación de usuarios](https://github.com/Gathin23/cleanyourtv/pull/4885), la validación de [aplicaciones](https://github.com/Gathin23/cleanyourtv/pull/5019), [opciones](https://github.com/Gathin23/cleanyourtv/pull/5023) y [temas](https://github.com/Gathin23/cleanyourtv/pull/5024), las opciones de [reposo](https://github.com/Gathin23/cleanyourtv/pull/4994) y [reinicio](https://github.com/Gathin23/cleanyourtv/pull/4984) y el [diagnóstico de Cast](https://github.com/Gathin23/cleanyourtv/pull/5042).

[Licencia MIT](../LICENSE) · [Tipografía Outfit](../launcher/FONT-LICENSE-OFL.txt) · [Iconos Fluent Emoji](../launcher/ICONS-LICENSE-FLUENT-EMOJI.txt) · [Seguimiento de CleanYourTV](actualizaciones.md)
