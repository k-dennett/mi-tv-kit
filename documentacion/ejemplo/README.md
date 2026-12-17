# TV Stick Home · Antes y después

**Xiaomi Mi TV Stick de primera generación** · MiTV-AESP0 · Android TV 9 · PI.2055

Comparamos el Inicio original de Android TV con una versión personalizada de [CleanYourTV](https://github.com/Gathin23/cleanyourtv) en el mismo Stick. Las imágenes son capturas del Stick a 1920 × 1080. Se conservó la ciudad del clima y se activó la visualización del nombre del Wi-Fi después de las capturas.

[Descargar la comparativa interactiva](comparativa.html) · [Mediciones y paquetes](mediciones.csv) · [Lecturas de cada tanda](muestras.csv)

Para usar el deslizador, descarga el HTML y ábrelo en un navegador. Funciona sin conexión.

| Antes · Android TV | Después · TV Stick Home |
| --- | --- |
| ![Pantalla original de Android TV](antes.png) | ![Pantalla de TV Stick Home](despues.png) |
| ![Aplicaciones en Android TV](apps-antes.png) | ![Biblioteca nueva](biblioteca.png) |

## Configuración comprobada

- Una fila con YouTube, Disney+, HBO Max, Netflix, Prime Video y YouTube Music. El paisaje cambia con la hora entre amanecer, día, atardecer y noche.
- El botón Aplicaciones abre la biblioteca con un toque y el Centro de control al mantenerlo pulsado. Se probaron ambos gestos con el mando físico.
- Animaciones a 0,5×, reloj móvil con clima a los 5 minutos y suspensión a los 15 minutos de inactividad total.
- Android TV Remote Service pasó de 4.1 a 7.1 desde Google Play. Se optimizó la versión instalada de Prime Video sin actualizar la app.
- Se desactivaron los 21 paquetes de la lista y se ejecutó un único borrado de sus datos y caché tras verificar su estado. Las apps permanecen instaladas.

El clima automático utiliza la IP pública para estimar la ciudad con ipwho.is y consulta Open-Meteo con coordenadas aproximadas. La ubicación aproximada de Android permite mostrar el nombre de la red. Los permisos de Bluetooth y los servicios de accesibilidad permiten consultar accesorios, usar atajos y enfocar la confirmación de vinculación. El usuario confirma la vinculación.

Las pruebas corresponden a este modelo y compilación. Esta lista no debe aplicarse de forma automática en otros televisores.

## Consumo en reposo

| Indicador | Antes | Después | Cambio |
| --- | ---: | ---: | ---: |
| RAM disponible | 258,24 MiB | 266,93 MiB | +8,69 MiB |
| Memoria del Inicio activo (PSS) | 43,48 MiB | 30,07 MiB | -13,41 MiB |
| Memoria de todo el grupo revisado (PSS) | 139,24 MiB | 30,07 MiB | -109,16 MiB |
| Intercambio usado (swap) | 127,23 MiB | 195,59 MiB | +68,36 MiB |
| CPU activa del sistema | 8,90 % | 7,97 % | -0,93 pp |
| Almacenamiento libre al final de la prueba | 2 996,10 MiB | 3 033,22 MiB | +37,12 MiB |
| Duración de la medición | 61,40 s | 61,34 s | -0,06 s |
| Tiempo desde el encendido al comenzar | 16,00 min | 30,08 min | +14,08 min |

El Inicio y el conjunto de apps revisadas ocuparon menos memoria. La RAM disponible aumentó en menor medida. Android puede reutilizar memoria en otras apps y cachés. El intercambio usado subió durante la sesión.

2 tandas por fase. La tabla muestra la media de las tandas. En cada tanda se hicieron 13 lecturas separadas por unos 5 segundos. Se comprobó al inicio y al final que el dispositivo estaba despierto, con Inicio visible y sin reproducción activa.

- **RAM disponible** es la memoria que Android estima utilizable, incluida la que puede recuperar. Se promedian las 13 lecturas de RAM y de intercambio usado.
- **PSS** reparte la memoria compartida entre los procesos que la usan. Se tomó una lectura por proceso al terminar cada tanda. El grupo reúne los 21 paquetes de la tabla y el nuevo Inicio. Ya incluye la memoria del Inicio activo. No sumes ambas filas.
- **CPU activa** es la media de los 12 intervalos para todos los núcleos. Se excluyen la inactividad y la espera de entrada y salida. El cambio se expresa en puntos porcentuales (pp).
- **Cambio** se calcula como después menos antes, antes de redondear. Un MiB equivale a 1.024 KiB.

Las cuatro pruebas se realizaron en una misma sesión de encendido. La limpieza, la instalación, la optimización y la actualización del mando forman parte del cambio total. La caché, las tareas en segundo plano y el tiempo desde el encendido pueden afectar las diferencias. No se midieron los tiempos de apertura de apps ni el consumo eléctrico.

### Comprobación tras reiniciar

El Stick arrancó en el nuevo Inicio con los 21 paquetes todavía inhabilitados y los dos servicios de accesibilidad activos. Estas lecturas se tomaron durante los primeros minutos del nuevo arranque. Se presentan por separado porque el sistema aún podía estar cargando servicios. Quedan fuera de los promedios anteriores.

| Desde el encendido | CPU | RAM disponible | Intercambio | PSS de Inicio | Espacio libre | Duración |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1,17 min | 11,44 % | 268,09 MiB | 139,67 MiB | 15,15 MiB | 3 170,87 MiB | 61,30 s |
| 2,52 min | 8,91 % | 283,64 MiB | 138,60 MiB | 15,25 MiB | 3 170,84 MiB | 61,31 s |

## Paquetes y limpieza

De los 21 paquetes revisados, **21 estaban inhabilitados** en la última comprobación. Android confirmó el **borrado de datos y caché en 21**.

Este segundo registro muestra el espacio libre justo antes y después de la limpieza. El sistema también puede escribir o liberar archivos durante ese intervalo.

| Indicador | Antes de limpiar | Después de limpiar | Cambio |
| --- | ---: | ---: | ---: |
| Espacio libre durante la limpieza | 2 984,30 MiB | 3 044,41 MiB | +60,12 MiB |

Las columnas de memoria muestran el PSS observado en MiB. Un guion indica que no se detectó un proceso de ese paquete en ninguna lectura de la fase. Si un proceso solo apareció en una tanda, aporta cero a la otra para la media. El estado corresponde a la última lectura de cada fase. El borrado se informa por separado.

| Función | Paquete | Inhabilitado antes → después | Datos y caché borrados | PSS antes | PSS después |
| --- | --- | --- | --- | ---: | ---: |
| Analítica de Xiaomi | `com.miui.tv.analytics` | No → Sí | Sí | 14,08 | — |
| Envío de comentarios a Google | `com.google.android.feedback` | No → Sí | Sí | — | — |
| Informes de errores de Android TV | `com.google.android.tv.bugreportsender` | No → Sí | Sí | — | — |
| Alphonso · reconocimiento de contenido | `tv.alphonso.alphonso_eula` | No → Sí | Sí | — | — |
| Google Play Películas | `com.google.android.videos` | No → Sí | Sí | — | — |
| Google Play Juegos | `com.google.android.play.games` | No → Sí | Sí | — | — |
| Mi Cast de Xiaomi | `com.mitv.milinkservice` | No → Sí | Sí | 4,91 | — |
| PatchWall | `com.mitv.tvhome.atv` | No → Sí | Sí | 23,61 | — |
| Canales de Xiaomi | `com.mitv.tvhome.michannel` | No → Sí | Sí | — | — |
| Contenido web de Xiaomi | `com.xm.webcontent` | No → Sí | Sí | — | — |
| Recomendaciones de Android TV | `com.google.android.tvrecommendations` | No → Sí | Sí | 7,40 | — |
| Salvapantallas de Google | `com.google.android.backdrop` | No → Sí | Sí | — | — |
| Instalación automática de apps asociadas | `android.autoinstalls.config.xiaomi.mibox3` | No → Sí | Sí | — | — |
| Segunda configuración de instalación automática | `android.autoinstalls.config.xioami.mibox3` | No → Sí | Sí | — | — |
| Descargas de PatchWall | `com.mitv.download.service` | No → Sí | Sí | 7,66 | — |
| Salvapantallas de Xiaomi | `com.mitv.dream` | No → Sí | Sí | — | — |
| Salvapantallas básicos de Android | `com.android.dreams.basic` | No → Sí | Sí | — | — |
| Cola de impresión | `com.android.printspooler` | No → Sí | Sí | — | — |
| Inicio original de Android TV | `com.google.android.tvlauncher` | No → Sí | Sí | 43,48 | — |
| Accesibilidad de Android · TalkBack | `com.google.android.marvin.talkback` | No → Sí | Sí | — | — |
| Actualizaciones del sistema Xiaomi | `com.xiaomi.mitv.updateservice` | No → Sí | Sí | 38,09 | — |

### Qué implica el cambio

Reactivar un paquete permite volver a utilizarlo. Los datos locales borrados, como las preferencias y la distribución de la pantalla original, no se recuperan al reactivarlo. Antes de quitar el Inicio nuevo hay que reactivar el anterior y comprobar que abre correctamente.

- El Stick puede dejar de recibir actualizaciones de firmware de Xiaomi hasta reactivar el actualizador. Google Play gestiona las actualizaciones de apps por separado.
- TalkBack queda inhabilitado. Si alguien necesita el lector de pantalla, debe conservarlo activo.
- Mi Cast deja de estar disponible. Google Cast es un componente independiente.

## Servicios observados en Android

Android puede tener varios servicios registrados para un paquete o ninguno. Aquí se incluyen solo los componentes del grupo revisado que Android enumeró al terminar las mediciones. Cada cifra indica en cuántas tandas apareció el servicio. Un registro no indica por sí solo actividad de CPU ni consumo individual de memoria.

| Componente | Antes | Después |
| --- | ---: | ---: |
| `com.gathin.tvhome/.GoPairingFocus` | 0/2 | 2/2 |
| `com.gathin.tvhome/.HomeKeyService` | 0/2 | 2/2 |
| `com.google.android.play.games/com.google.android.gms.games.pano.recommendation.GamesRecommendationsService` | 2/2 | 0/2 |
| `com.google.android.tvrecommendations/.NotificationsService` | 2/2 | 0/2 |
| `com.mitv.download.service/.DownloadService` | 2/2 | 0/2 |
| `com.mitv.milinkservice/com.mitv.milink.discovery.UDTDiscoverService` | 2/2 | 0/2 |
| `com.mitv.milinkservice/com.mitv.milink.remotecontroller.service.MiLinkService` | 2/2 | 0/2 |
| `com.miui.tv.analytics/.internal.WakeupService` | 2/2 | 0/2 |
| `com.miui.tv.analytics/.internal.collection.DataCollectorService` | 2/2 | 0/2 |
| `com.xiaomi.mitv.updateservice/.upgrade.KeepForegroundService` | 2/2 | 0/2 |

## Otras pantallas de TV Stick Home

La tarjeta de memoria muestra la lectura puntual con el panel abierto. Las mediciones se hicieron con el panel cerrado y solo Inicio en pantalla.

![Centro de control](centro.png)

![Salvapantallas](reloj.png)

[Descargar las mediciones y el detalle de paquetes y servicios](mediciones.csv)
