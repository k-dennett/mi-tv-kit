# Cambios de Mi TV Kit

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
