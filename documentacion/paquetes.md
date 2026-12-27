# Qué cambia en el Stick

En la **opción 2**, el asistente muestra los paquetes activos que va a desactivar antes de pedirte que escribas `INSTALAR`. Si te falta una función que quieres conservar, pulsa Intro para salir y vuelve a elegir **Personalizar**. El perfil **Solo Inicio** es la opción más sencilla para empezar.

Los tres perfiles instalan Mi TV Kit y su fondo de lago. Configuran el salvapantallas a los 5 minutos, el reposo a los 15 minutos y las animaciones a 0,5×. Puedes conservar el nombre del Stick. El asistente guarda una copia de los ajustes en tu computador y comprueba que el nuevo Inicio abre antes de desactivar el de Android TV.

| Cuándo se desactiva | Función | Paquete de Android |
| --- | --- | --- |
| Todos los perfiles | Inicio original de Android TV | `com.google.android.tvlauncher` |
| Limpieza adicional | Analítica de Xiaomi | `com.miui.tv.analytics` |
| Limpieza adicional | Comentarios a Google | `com.google.android.feedback` |
| Limpieza adicional | Informes de errores de Android TV | `com.google.android.tv.bugreportsender` |
| Limpieza adicional | Alphonso | `tv.alphonso.alphonso_eula` |
| Limpieza adicional | Google Play Películas | `com.google.android.videos` |
| Limpieza adicional | Google Play Juegos | `com.google.android.play.games` |
| Limpieza adicional | PatchWall | `com.mitv.tvhome.atv` |
| Limpieza adicional | Canales de Xiaomi | `com.mitv.tvhome.michannel` |
| Limpieza adicional | Contenido web de Xiaomi | `com.xm.webcontent` |
| Limpieza adicional | Recomendaciones de Android TV | `com.google.android.tvrecommendations` |
| Limpieza adicional | Salvapantallas de Google | `com.google.android.backdrop` |
| Limpieza adicional | Instalación automática de apps asociadas | `android.autoinstalls.config.xiaomi.mibox3` |
| Limpieza adicional | Segunda configuración de instalación automática | `android.autoinstalls.config.xioami.mibox3` |
| Limpieza adicional | Descargas de PatchWall | `com.mitv.download.service` |
| Limpieza adicional | Salvapantallas de Xiaomi | `com.mitv.dream` |
| Limpieza adicional | Salvapantallas básicos de Android | `com.android.dreams.basic` |
| Limpieza adicional | Cola de impresión | `com.android.printspooler` |
| Elección individual o perfil completo | Mi Cast de Xiaomi | `com.mitv.milinkservice` |
| Elección individual o perfil completo | Lector de pantalla TalkBack | `com.google.android.marvin.talkback` |
| Elección individual o perfil completo | Actualizador de Xiaomi | `com.xiaomi.mitv.updateservice` |

## Cómo elegir

- **Personalizar** permite activar los atajos del mando sin aceptar la limpieza. Si eliges la limpieza adicional, los 17 paquetes del grupo se seleccionan juntos. Después puedes decidir por separado sobre los últimos tres.
- **Completo** incluye todas las funciones opcionales y puede desactivar los 21 paquetes. Si utilizas el lector de pantalla, conserva TalkBack. El asistente se detiene si detecta que está en uso y se intenta desactivar.
- **Mi Cast** y **Google Cast** son servicios distintos. Google Cast, Google Play Store, la búsqueda por voz y el mando del móvil quedan fuera de la lista.
- Si desactivas el **actualizador de Xiaomi**, se suspenden las comprobaciones de firmware. La opción **4** permite reactivarlo sin cambiar de Inicio. Google Play gestiona las actualizaciones de aplicaciones por separado.

> [!WARNING]
> **Pulsa Intro para conservar los datos.** Si has elegido la limpieza, escribir `BORRAR` antes de confirmar la instalación autoriza eliminar datos y caché de los paquetes seleccionados que se acaban de desactivar. Esto incluye la distribución de Inicio de Android TV. El borrado es irreversible.

Con la copia original, la [opción 3 de recuperación](../README.md#recuperación) reactiva el Inicio original y restaura los ajustes registrados. La copia guarda el estado de los paquetes y los ajustes que modifica el asistente. Los datos de las aplicaciones quedan fuera de esa copia. Si la opción **6** creó una copia nueva por falta de la original, **3** permite volver al Inicio de Android TV y conserva el estado de los demás paquetes. La opción **4** requiere la copia original.

[Volver a la instalación](../README.md#instalación)
