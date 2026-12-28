# Cierre de Mi TV Kit 1.2.0

La 1.2.0 se centra en la estabilidad del **Xiaomi Mi TV Stick MiTV-AESP0, Android TV 9 y PI.2055 release-keys**. Se conservan el tema Lago, las cuatro fases, el mando y sus gestos, las preferencias y las vías de recuperación. Los equipos distintos siguen teniendo diagnóstico de solo lectura.

## Punto de partida

La base es la **1.1.5, revisión 27**. En el TV Stick Go se actualizó con **6** y se conservaron la copia, el tema, las favoritas y los datos comprobados. En el TV Stick Mi se completó **7 → 8** desde CleanYourTV 3.8, incluida la detención al faltar la copia. Las pruebas de la casita, los gestos del mando y la voz corresponden a la **1.1.4**. [Historial de versiones](cambios.md)

Se verificaron los cuatro ZIP publicados de la 1.1.5. La simulación funciona en macOS con Apple Silicon, macOS Intel bajo Rosetta, Windows y Linux. La simulación verifica que abre el asistente y muestra el plan de instalación. La conexión a un Stick se comprueba por separado. [Pruebas de distribución](https://github.com/k-dennett/mi-tv-kit/actions/runs/52127046281)

## Ajustes de cierre

- Mantener la limpieza reversible. El asistente conserva los datos y la caché de los paquetes inhabilitados y sigue leyendo las copias de versiones anteriores.
- Recuperar Android TV si se pierde la respuesta de ADB después de instalar. Mi TV Kit se inhabilita al confirmar que coincide con el APK del ZIP. Si el APK difiere, se conserva la copia para revisar el caso.
- En una migración activa, la opción **8** vuelve a comprobar que el Stick esté en Inicio antes de cambiarlo. Se mantiene el camino de recuperación para una migración interrumpida. Las pruebas también verifican que un servicio de otra aplicación con el mismo nombre permanezca registrado.
- Conservar la fuente Outfit actual. Se cotejaron sus 360 caracteres con el original. Si se modifica la fuente, conviene verificar también sus contornos y anchos con el comprobador de CleanYourTV.

## Pruebas físicas en el TV Stick Mi · Revisión 28

- **Instalación y recuperación.** Se completó **2 → 3 → 6** desde Android TV. La limpieza inhabilitó 18 paquetes y conservó sus datos. Al recuperar Android TV se restablecieron los ajustes comprobados y el modo anterior de Prime Video 5.2.38. Al reactivar Mi TV Kit se conservaron su tema y sus datos y se creó una copia nueva.
- **Actualización y migración.** Se actualizó desde la 1.1.5 con **6** y se completó **7 → 8** con CleanYourTV 3.8. La opción **8** se detuvo con Ajustes en primer plano y al faltar la copia después del resumen. Tras reponerla y volver a Inicio, se recuperaron el reloj, los ajustes y el permiso de ubicación del Inicio anterior.
- **Mando físico, reposo y voz.** El Stick salió del reposo con el mando. Funcionaron la casita, los dos gestos de **Aplicaciones** desde otra app y **Atrás** para volver al origen. Una búsqueda con el micrófono funcionó.
- **Google Cast.** El receptor reprodujo un video local enviado desde el Mac sin añadir una cuenta al Stick. Al cerrar la transmisión se comprobó que Inicio y la copia de recuperación seguían disponibles.
- **Bluetooth.** Se escuchó el audio en el accesorio y Android confirmó que era la salida activa durante la reproducción. Al vincular hubo que mover el foco con las flechas antes de pulsar **OK**. El servicio opcional **Foco de vinculación Bluetooth** estaba desactivado. Tras activarlo se comprobó que funcionaba junto con el servicio de atajos. Quedó sin repetir la vinculación con el foco activo.
- **Teclado.** La opción **9** habilitó y verificó Español (Latinoamérica), Español (España) e Inglés (EE. UU., internacional). Se probaron la escritura y la alternancia con **Ctrl + Espacio**. Al volver a abrir **9** seguían disponibles las tres distribuciones. Se conservó la copia de recuperación.
- **Mando del móvil.** El servicio seguía habilitado. Se aceptó el funcionamiento observado en versiones anteriores para el lanzamiento. Queda sin verificar la navegación desde el móvil en esta revisión.

## Pruebas automáticas y distribución

Pasaron las 432 pruebas de Android, las 28 de Python, las pruebas de Go y el análisis estático. Las pruebas con ADB simulado cubrieron la pérdida de la respuesta de instalación y la lectura de copias antiguas.

Se comprobaron las sumas de los cuatro ZIP, la firma de distribución de Android y la coincidencia del APK con el instalado en el Stick. La opción **1** se ejecutó en macOS con Apple Silicon y con el instalador Intel bajo Rosetta. [Verificaciones de Windows y Linux](https://github.com/k-dennett/mi-tv-kit/actions/workflows/verificar-distribucion.yml)
