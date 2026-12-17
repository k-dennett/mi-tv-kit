# Cambios integrados en el piloto 0.1.0

La base del launcher procede de [CleanYourTV en 30b33f18](https://github.com/Gathin23/cleanyourtv/tree/30b33f18004ff56db85a6c015cdfa75e6cf711fd). Se revisaron [93 commits hasta 2dddc260](https://github.com/Gathin23/cleanyourtv/compare/30b33f18004ff56db85a6c015cdfa75e6cf711fd...2dddc26058c59f5b308a4064d20b17be1346b105), incluidas 42 fusiones. El perfil de MiTV-AESP0 permaneció igual. Mi TV Kit conserva su historial propio y adapta las mejoras pertinentes.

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
