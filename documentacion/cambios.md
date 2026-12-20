# Historial de Mi TV Kit

La rama principal conserva los 8.136 commits de [CleanYourTV hasta 2dddc260](https://github.com/Gathin23/cleanyourtv/commit/2dddc26058c59f5b308a4064d20b17be1346b105), incluidas sus fusiones y autorías. Los cambios del piloto se agruparon después en seis commits. [El resultado](https://github.com/k-dennett/mi-tv-kit/tree/ee97fcf1c02c95dd5ab0cbf96ad186ac349b1725) conserva los mismos archivos que [la etiqueta original del piloto](https://github.com/k-dennett/mi-tv-kit/tree/v0.1.0-pilot.1). La versión actual mantiene el launcher y las herramientas propias. Las demás herramientas originales se pueden consultar en el historial.

## 0.3.4 · Reloj y memoria

- El reloj sigue mostrando los segundos y cambia de posición cada minuto. El fundido actúa directamente sobre los textos y los iconos del reloj. Se conservan el fondo negro y la opción **Salvapantallas tenue**.
- La hora y la fecha se corrigen si se quedan atrasadas. El reloj evita cambiar el texto y el icono del clima cuando la lectura sigue siendo la misma.
- Al cerrar la biblioteca o el Centro de control se liberan las consultas pendientes y sus referencias a la pantalla. Al reemplazar una pantalla de Inicio también se sueltan sus imágenes y tareas pendientes.
- Se conservan menos datos de la configuración y del catálogo. Si Android necesita memoria, se pueden descartar datos que la aplicación sabe volver a cargar sin vaciar las filas visibles.
- El lago, sus cuatro fases, las favoritas y los ajustes del usuario se mantienen.

### Cómo comprobar la 0.3.4

Abre la biblioteca con un toque en **Aplicaciones** y el Centro de control con una pulsación larga. Pulsa **Atrás** antes y después de que aparezcan los datos. Comprueba que recuperas el foco en Inicio. Deja que arranque el salvapantallas, observa dos cambios de posición y vuelve con **Atrás**. La [prueba en Go](rendimiento/go-034.md) separa el consumo en reposo de los tiempos de apertura y del movimiento del reloj.

### Resultado de la 0.3.4 en Go

Actualizamos Go con la opción 6. Se completaron las 60 aperturas y cierres cronometrados de la 0.3.4. En tres pasadas por versión, el consumo medio en reposo pasó de 21,70 a 26,47 MiB y con el reloj de 21,50 a 28,26 MiB. La primera pausa del fundido se acortó, pero aumentaron los intervalos largos durante la animación. Las versiones llevaban tiempos distintos en ejecución.

## 0.3.3 · Fluidez y memoria

- Inicio, la biblioteca y el reloj reutilizan la configuración mientras el tema y las preferencias sigan iguales. Se mantienen el lago y sus cuatro fases.
- La biblioteca reutiliza la lista de aplicaciones hasta que cambia y limita los iconos que conserva al desplazarte. Al salir cancela las cargas pendientes.
- Al mover el foco, Inicio evita calcular colores y títulos ocultos. Se mantienen el resalte y la respuesta al pulsar.
- El Centro de control permite navegar mientras consulta Wi-Fi, RAM, almacenamiento y accesorios. Al cerrarlo se cancelan las consultas pendientes.
- Los segundos, el nombre del Stick, el nombre de la red y el clima de mañana se actualizan sin reiniciar Inicio. La segunda fila sigue ajustando la distribución.
- Inicio deja de escuchar cambios de red y entradas mientras está cubierto por otra aplicación. Al cerrar la búsqueda de ciudad se cancela la consulta.

### Cómo comprobarlo

Prueba las dos pulsaciones de **Aplicaciones** desde Inicio y desde otra app. Cierra con **Atrás** durante la carga y comprueba el regreso y el foco. Cambia los cuatro ajustes de cabecera desde **Personalizar Inicio**, comprueba que se conservan y vuelve a dejarlos como estaban. Abre una búsqueda de ciudad y sal antes de que termine. La ficha debe permanecer cerrada.

### Prueba de fluidez y memoria en Go

Actualizamos Go desde la 0.3.2 con la opción 6. Se conservaron la copia de recuperación, el lago con sus cuatro fases, las aplicaciones, los servicios de accesibilidad y el salvapantallas. Las dos pulsaciones de **Aplicaciones** abrieron sus paneles y **Atrás** devolvió el foco a Inicio en los 20 intentos. También comprobamos el regreso desde Google Play con la casita.

La mediana hasta el primer fotograma de la biblioteca pasó de 329 a 315 ms. La del Centro de control pasó de 750 a unos 742 ms, incluida la pulsación larga. Bajó la memoria observada con los paneles abiertos y subió en Inicio en reposo. La [comparación en el mismo Stick](rendimiento/README.md) detalla las condiciones y los límites de estas cifras.

## 0.3.2 · Modo nocturno

- El antiguo Modo cine pasa a llamarse **Modo nocturno**. Se conservan el horario, el modo y la intensidad que tenías al actualizar.
- La atenuación llega a la biblioteca, al Centro de control, a las fichas de red, accesorios, RAM y temporizador, al pronóstico, a los menús y a los avisos propios. Al abrir los atajos sobre otra aplicación, el cambio de intensidad se limita al panel.
- Mantén **Aplicaciones** un segundo. En **Modo nocturno**, pulsa **OK** para cambiar entre Auto, Activado y Desactivado. Mantén **OK** para cambiar la intensidad. El 0 % lo apaga. En Auto se activa a las 19:00 y termina a las 07:00, hora local.
- **Salvapantallas tenue** sigue siendo independiente. Mi TV Kit deja intactos el brillo del dispositivo y la configuración HDMI.

### Prueba del Modo nocturno en Go

Actualizamos Go desde la 0.3.1 sin borrar datos. Se conservaron la copia de recuperación, el tema, los servicios de accesibilidad y el salvapantallas. Con la intensidad al 45 %, el blanco de Inicio, la biblioteca, el pronóstico y el menú de personalización llegó a 140 sobre 255 en las capturas. El reloj mantuvo el brillo original con **Salvapantallas tenue** desactivado y el fondo permaneció negro en la captura de Android.

## 0.3.1 · Modo cine, salvapantallas e icono

- En **Personalizar Inicio** puedes cambiar el modo y la intensidad del sombreado. El valor inicial es 45 %. Selecciona 0 % para desactivarlo, 26 % para el efecto suave o 60 % para oscurecer más. El modo automático sigue el horario local de 19:00 a 07:00.
- El salvapantallas retira el sombreado de Inicio. **Salvapantallas tenue** atenúa solo la hora, la fecha y el tiempo. Desactívalo para ver las letras con su brillo original. El grupo cambia de posición cada minuto.
- Mi TV Kit se identifica con el icono **tvkit** en blanco y celeste sobre fondo oscuro.

### Reloj y modo cine en Go

Actualizamos un MiTV-AESP0 con Android TV 9 desde 0.3.0 con la opción 6 del instalador. Comparamos el salvapantallas con Modo cine en Auto y Desactivado. En las capturas de Android el fondo se mantuvo en negro puro en ambos casos. La captura permite comprobar lo que dibuja Android. La apariencia final también depende de la conexión y la pantalla.

## 0.3.0 · Inicio, clima y avisos

- **Personalizar Inicio** permite elegir la segunda fila automática, el nombre del dispositivo y de la red, el clima de mañana, los segundos del reloj y los avisos. Mantén OK sobre el engranaje para abrir el menú.
- Las dos filas comparten el sombreado. Con el diseño predeterminado hay hasta doce accesos visibles. El resto permanece en la biblioteca. El Inicio anterior queda oculto también en la pantalla principal.
- Pulsa OK en el clima para ver los cinco días siguientes. El pronóstico se obtiene junto al tiempo actual y se reutiliza mientras esté vigente.
- Los avisos breves de Wi-Fi y accesorios indican conexión y desconexión. En los avisos de accesorios se omite la palabra «Bluetooth», incluso si forma parte del nombre. La lista conserva los nombres originales y separa los vinculados sin conexión. La advertencia de batería baja depende de que se pueda leer el nivel.
- Al actualizar, el asistente usa la casita para evitar que queden dos pantallas de Inicio en memoria. La instalación y la migración siguen comprobando que el nuevo Inicio abre antes de elegirlo como predeterminado.

### Prueba en Go

En un MiTV-AESP0 con Android TV 9 y PI.2055, usamos la opción 6 desde un Mac con Apple Silicon para pasar de 0.2.0-rc3 a 0.3.0. Después instalamos la revisión final sobre esa misma versión, sin borrar datos. Comprobamos el tema, la copia de recuperación, los servicios de accesibilidad, el salvapantallas y la lista de paquetes inhabilitados. Home continuó en rc3.

Probamos el pronóstico, la personalización, la navegación entre filas y la vuelta de siete a seis aplicaciones al retirar la [app de prueba de la segunda fila](filas-030.png). Con el mando comprobamos los dos avisos de Wi-Fi. Al apagar y encender el teclado comprobamos los dos avisos del accesorio y repetimos la prueba con el texto definitivo.

| Versión en Go | Memoria del proceso de Mi TV Kit en reposo |
| --- | --- |
| 0.2.0-rc3 | 16,8 a 18,6 MiB |
| 0.3.0 | 17,7 a 19,1 MiB |

Son cuatro lecturas de memoria proporcional (PSS) por versión, con Inicio visible, seis apps y sin reproducción. Son valores orientativos de este Stick. En la revisión final Android mostró una sola pantalla de Inicio. Falta probar la instalación desde fábrica en un equipo real.

## 0.2.0-rc3 · Teclado y biblioteca

- Al instalar, migrar o actualizar, el asistente ofrece elegir la [distribución del teclado físico](../README.md#teclado-físico). Si el teclado estaba en reposo, puedes despertarlo y repetir la búsqueda sin salir del asistente. La opción 9 sigue disponible por separado.
- La revisión del instalador con **Ctrl + Espacio** habilita Español (Latinoamérica), Español (España) e Inglés (EE. UU., internacional). Elige una de las tres como inicial. Android recuerda la última selección. Para conservar el ajuste actual pulsa Intro.
- La opción 9 reconoce los teclados que ya tienen esas tres distribuciones. También permite volver a una sola o a la predeterminada de Android sin reinstalar el launcher.
- La biblioteca oculta por defecto el acceso «Inicio» del launcher anterior. Si migraste con la opción 7, puedes recuperarlo como antes con la opción 8.

En TV Stick Go (MiTV-AESP0, Android TV 9), configuramos el teclado en Español (España) con la opción 9 y actualizamos de rc2 a rc3 con la opción 6 desde un Mac con Apple Silicon. Tras la actualización, Android seguía indicando Español (España). El tema y la copia de recuperación se conservaron.

Antes de integrar las tres distribuciones en el instalador, probamos el atajo en Go con una herramienta temporal. Tras reiniciar con la depuración apagada, Ctrl + Espacio recorrió las tres distribuciones y volvió a Español (España). En Home comprobamos también el ciclo completo con las tres distribuciones configuradas desde el instalador.

## 0.2.0-rc2 · Actualización en el mismo dispositivo

Esta versión conserva las funciones y el tema de rc1. Cambia el número de versión para comprobar la actualización de una instalación existente con la misma firma de distribución.

### Actualización en Home

El 18 de diciembre de 2026 usamos la opción 6 del ZIP para Mac con Apple Silicon en un MiTV-AESP0 con Android TV 9, compilación PI.2055. Home ya tenía rc1 tras la migración desde el Inicio personalizado. Antes de actualizar, cambiamos Modo cine de **Auto** a **Activado** para distinguir un ajuste guardado de un valor inicial.

| Comprobación | Resultado observado |
| --- | --- |
| Instalación | Android registró rc2 y una nueva fecha de actualización. Se mantuvieron la fecha de instalación original y el espacio de datos de la app. |
| Reinicio | Mi TV Kit volvió a Inicio automáticamente. Modo cine seguía en **Activado** y el reloj y el clima aparecieron en pantalla. |
| Mando físico | Un toque en Aplicaciones abrió la biblioteca. Atrás la cerró y una pulsación larga abrió el Centro de control. |
| Personalización | El tema, los cuatro fondos y el orden de las seis apps coincidieron con rc1. Los archivos conservaron sus fechas de modificación. |
| Permisos y recuperación | Los dos servicios del mando estaban vinculados, el permiso para mostrar el Wi-Fi seguía concedido y la copia de migración permaneció intacta. Los 21 paquetes inhabilitados seguían siendo los mismos. |
| Segunda consulta | El instalador de rc2 reconoció la versión ya instalada. El de rc1 detectó una versión más reciente y bloqueó el reemplazo. |

Al terminar, devolvimos Modo cine a **Auto** y verificamos que Home seguía usando Mi TV Kit como Inicio. Queda por probar la instalación desde Android TV de fábrica y la recuperación del Inicio original en un Stick sin personalizar.

## 0.2.0-rc1 · Instalación y migración

- El instalador ofrece la [distribución del teclado físico](../README.md#teclado-físico) al terminar una instalación o migración. La opción 9 también funciona por separado. En Home se comprobó el mapa español de España con un teclado Bluetooth ANSI y se verificó que el selector distingue el teclado del mando.

- Firma de distribución de Android para usar la misma identidad en las próximas actualizaciones.
- Actualización y reactivación con la opción 6. Migración y regreso al Inicio personalizado con las opciones 7 y 8. [Guía de uso](../README.md#cambiar-de-versión-sin-repetir-la-limpieza).
- [Pruebas automáticas en GitHub](../.github/workflows/ci.yml) para Android, el instalador y los avisos de CleanYourTV. Generan y verifican cuatro ZIP de prueba sin publicarlos y sin usar la clave de distribución.

### Prueba de migración en Home

El 18 de diciembre de 2026 usamos el [instalador de la revisión 80f692d1](https://github.com/k-dennett/mi-tv-kit/commit/80f692d16149acdd67c0faf28e30c61304de5f1b) para Mac con Apple Silicon. Home era un Xiaomi Mi TV Stick MiTV-AESP0 con Android TV 9, compilación PI.2055 y el Inicio personalizado anterior. Ya tenía 21 paquetes inhabilitados.

| Prueba | Resultado |
| --- | --- |
| Migración con la opción 7 | Mi TV Kit quedó como Inicio. Se conservaron las seis apps en orden, las cuatro fases del lago y los 21 paquetes inhabilitados. |
| Mando sobre Google Play | Un toque en Aplicaciones abrió la biblioteca. Atrás volvió a Google Play. Una pulsación larga abrió el Centro de control. Se comprobó la lista de accesorios. |
| Reloj y clima | En el salvapantallas del sistema se comprobó que el reloj, la temperatura y el estado del cielo cambiaron de posición en 65 segundos. |
| Reinicio | El Stick arrancó directamente en Mi TV Kit. Se verificaron de nuevo los atajos, el clima y el panel de Wi-Fi. |
| Opciones 6 y 9 | El instalador reconoció la misma versión sin reinstalar. Con el teclado Bluetooth despierto identificó Español (España) y conservó la distribución. |
| Vuelta al Inicio anterior con la opción 8 | Se recuperaron el Inicio personalizado, sus servicios del mando y el salvapantallas. El tema, los permisos y la lista de apps inhabilitadas coincidieron con la referencia inicial. |
| Segunda migración con la opción 7 | Al elegir reutilizar las preferencias, el Stick volvió a Mi TV Kit. Las fechas de instalación y actualización del launcher se mantuvieron. Se conservaron el tema y la configuración de clima por IP. Los permisos y servicios activos coincidieron con los de la primera migración. |

Los otros tres ZIP se verificaron durante el empaquetado. La prueba física se hizo con el de Mac con Apple Silicon.

## Mejoras seleccionadas para el piloto 0.1.0

El primer launcher partió de [CleanYourTV en 30b33f18](https://github.com/Gathin23/cleanyourtv/tree/30b33f18004ff56db85a6c015cdfa75e6cf711fd). Se revisaron [93 commits hasta 2dddc260](https://github.com/Gathin23/cleanyourtv/compare/30b33f18004ff56db85a6c015cdfa75e6cf711fd...2dddc26058c59f5b308a4064d20b17be1346b105), incluidas 42 fusiones. El perfil de MiTV-AESP0 permaneció igual.

| Cambio en CleanYourTV | Aplicación en Mi TV Kit |
| --- | --- |
| [#4993 · Recuperación de Google](https://github.com/Gathin23/cleanyourtv/pull/4993) | Detecta la actividad de recuperación al consultar Inicio y primer plano. Detiene la limpieza, advierte contra el reinicio e intenta recuperar el Inicio original si ya había iniciado cambios. |
| [#4885 · Detección de usuarios](https://github.com/Gathin23/cleanyourtv/pull/4885) | La instalación requiere que Android confirme que la consulta terminó y que existe un único usuario principal. También comprueba los paquetes presentes y el launcher. |
| [#5019](https://github.com/Gathin23/cleanyourtv/pull/5019), [#5023](https://github.com/Gathin23/cleanyourtv/pull/5023) y [#5024](https://github.com/Gathin23/cleanyourtv/pull/5024) · Validación del tema | El perfil incluido comprueba los nombres de las apps, los duplicados, la tecla de biblioteca y las cuatro imágenes. Rechaza opciones ajenas al perfil. |
| [#4994 · Reposo de Redmi MFTP0](https://github.com/Gathin23/cleanyourtv/pull/4994) | Se conserva la opción de compilación para evaluar ese modelo por separado. El piloto de MiTV-AESP0 usa el proceso normal. |
| [#4984 · Menú de reinicio](https://github.com/Gathin23/cleanyourtv/pull/4984) | Se añadió una ruta opcional a Información en Ajustes para equipos incompatibles con el menú de encendido. Está desactivada para el Stick. |
| [#5042 · Diagnóstico de Cast](https://github.com/Gathin23/cleanyourtv/pull/5042) | Si Cast deja de aparecer tras una actualización, revisa la versión de Servicios de Google Play y si se utiliza una beta. La limpieza conserva Google Cast y los componentes de configuración de la red. |

## Comprobaciones

La compilación piloto usa una identidad propia. Al probarla temporalmente en TV Stick Home, Android necesitó volver a seleccionar el Inicio anterior al instalar el segundo launcher. La prueba confirmó el arranque, el clima, la fila de seis apps, la apertura de la biblioteca y el Centro de control con el mando físico, y la vuelta con Atrás. Al terminar se retiró el piloto y se comprobaron el launcher previo, los atajos, los 21 paquetes y el cierre de la depuración.

Los ensayos de instalación nueva y borrado de datos utilizan un dispositivo simulado. Cubren errores de transferencia y de arranque, pérdida de foco, desconexión a mitad de la limpieza, restauración, paquetes previamente inhabilitados y protección de servicios de accesibilidad. El paso pendiente antes de una versión estable es una instalación y recuperación completas en un Stick sin personalizar.

El seguimiento semanal de GitHub revisa las novedades posteriores a la base analizada. [Cómo revisar y confirmar los cambios](actualizaciones.md).
