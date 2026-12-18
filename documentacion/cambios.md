# Historial de Mi TV Kit

La rama principal conserva los 8.136 commits de [CleanYourTV hasta 2dddc260](https://github.com/Gathin23/cleanyourtv/commit/2dddc26058c59f5b308a4064d20b17be1346b105), incluidas sus fusiones y autorías. Los cambios del piloto se agruparon después en seis commits. [El resultado](https://github.com/k-dennett/mi-tv-kit/tree/27f9013f5) conserva los mismos archivos que [la etiqueta original del piloto](https://github.com/k-dennett/mi-tv-kit/tree/v0.1.0-pilot.1). La versión actual mantiene el launcher y las herramientas propias. Las demás herramientas originales se pueden consultar en el historial.

## 0.2.0-rc1 · Preparación de las pruebas

- El instalador ofrece la [distribución del teclado físico](../README.md#teclado-físico) al terminar una instalación o migración. La opción 9 también funciona por separado. En Home se comprobó el mapa español de España con un teclado Bluetooth ANSI y se verificó que el selector distingue el teclado del mando.

- Firma de distribución de Android para usar la misma identidad en las próximas actualizaciones.
- Actualización y reactivación con la opción 6. Migración y regreso al Inicio personalizado con las opciones 7 y 8. [Guía de uso](../README.md#cambiar-de-versión-sin-repetir-la-limpieza).
- [Pruebas automáticas en GitHub](../.github/workflows/ci.yml) para Android, el instalador y los avisos de CleanYourTV. Generan y verifican cuatro ZIP de prueba sin publicarlos y sin usar la clave de distribución.
- Los ensayos de migración y actualización utilizan un simulador. Falta comprobar en Home el cambio de Inicio, los atajos del mando, el reinicio y la vuelta al Inicio anterior. Probar una instalación desde fábrica requiere otro estado del dispositivo.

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
