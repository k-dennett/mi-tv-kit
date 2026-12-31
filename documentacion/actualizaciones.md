# Seguimiento de CleanYourTV

[Revisar CleanYourTV](../.github/workflows/upstream.yml) está programado para los lunes a las 13:23 UTC. Se ejecuta en GitHub aunque el Mac esté apagado. Usa el entorno estándar de GitHub Actions del repositorio público, sin servicios de IA ni claves de pago. El seguimiento no instala nada en los Stick ni incorpora cambios al proyecto.

El aviso destaca posibles mejoras de [CleanYourTV](https://github.com/Gathin23/cleanyourtv) para el MiTV-AESP0 con Android TV 9 y 1 GB de RAM. Incluye un enlace a los cambios y pruebas sugeridas para cada área. El filtro busca señales en los nombres de archivos y en las líneas modificadas de Inicio, memoria, reloj, mando, Bluetooth, red, Cast, instalación y recuperación. También incluye el perfil del MiTV-AESP0. Una actualización exclusiva de traducciones, documentación, temas o perfiles de otros equipos no genera avisos.

La selección puede pasar por alto mejoras o incluir cambios que luego descartes. Conviene revisar el código antes de decidir qué adaptar.

## Renovación automática

En el repositorio público de Mi TV Kit, cada ejecución semanal o manual en la rama predeterminada solicita a GitHub que mantenga activo el seguimiento. **Renovar la programación** aparece en el resumen de Actions junto a la revisión. Son tareas independientes. Si falla una, la otra puede completarse.

GitHub [confirma que el flujo está activo](https://docs.github.com/en/rest/actions/workflows#enable-a-workflow), aunque no garantiza que la solicitud reinicie el plazo de [60 días sin actividad](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule). Si la programación ya está detenida, abre **Actions → Revisar CleanYourTV → Enable workflow** y pulsa **Run workflow** para comprobarla. Para pausarla, usa **Disable workflow**.

## Revisión para Mi TV Kit 1.2.1

Para la revisión 29 se analizaron [121 commits desde eb7624ec hasta bd19f087](https://github.com/Gathin23/cleanyourtv/compare/eb7624ec0eaea2a2d255b114655594d25deb7d63...bd19f087e7cad689bceea9c2f1d95c7c92c11d82). Son 67 cambios ordinarios y 54 fusiones en 161 archivos. Se adaptaron dos correcciones.

- **Fondo al arrancar.** Si Android tarda en dar acceso a las imágenes, Inicio recupera el lago cuando estén disponibles y conserva el foco. La adaptación del [aporte de Bardesss](https://github.com/Gathin23/cleanyourtv/commit/a8b9e07ad7accb4e2ba18a93e499a4087325443e) escucha el aviso de Android mientras Inicio está visible y evita consultas cada dos segundos. La elección de la fase de día cuando falta la hora es propia de Mi TV Kit.
- **Memoria RAM.** Si Android indica que hay más memoria disponible que la instalada, el Centro de control evita mostrar esa cifra. Se adaptó la [corrección de MASHHOOD ALI](https://github.com/Gathin23/cleanyourtv/commit/58d96806273ef0c217b69465b85da8ad1eca8506) para cubrir tanto el panel como las estadísticas opcionales.

También se completó la [corrección del color de fondo de lvhaojie456](https://github.com/Gathin23/cleanyourtv/commit/7148cd9360fa36b9011b9e2ebff7532991414925), revisada en la 1.2.0. Si alguien deja el color en blanco al editar el tema, Inicio usa el color predeterminado y puede abrirse.

Las mejoras de nombres de entradas HDMI se dirigen a televisores Sony y Philips. El [ejemplo de Xiaomi](https://github.com/Gathin23/cleanyourtv/commit/2031fb60) corresponde al TV A Pro 2026 con Google TV 14. Se mantienen el perfil del MiTV-AESP0 y las protecciones del Wi-Fi y Google Cast. Quedan fuera los complementos de reproducción y prueba de sonido, los saludos en otros idiomas y las herramientas de instalación externas. Este intervalo no incluye correcciones para los avisos Bluetooth del Stick.

## Revisión para Mi TV Kit 1.2.0

Se revisaron [138 commits posteriores a b329a1d7](https://github.com/Gathin23/cleanyourtv/compare/b329a1d756f80663e97d2de29ab593e5b81fff66...eb7624ec0eaea2a2d255b114655594d25deb7d63), hasta **eb7624ec**. Son 76 cambios ordinarios y 62 fusiones en 151 archivos. Con los 244 anteriores suman 382 commits revisados desde la base común. Mi TV Kit incorpora cambios seleccionados y mantiene su propio Inicio, instalador y recuperación.

- **Fondo del lago.** A partir de la [corrección de lvhaojie456](https://github.com/Gathin23/cleanyourtv/commit/7148cd9360fa36b9011b9e2ebff7532991414925), la prueba del tema comprueba que el color de fondo tenga contenido tanto con el clima automático activo como desactivado. En la revisión 28 los cuatro instaladores incluyen el color previsto. La protección cubre el tema distribuido. Un archivo editado a mano con el color en blanco todavía puede impedir que Inicio se abra.
- **Inicio y recuperación.** La [corrección del diagnóstico](https://github.com/Gathin23/cleanyourtv/commit/1d89aa00) evita dar por recuperado un Inicio inhabilitado. La opción **6** ya distingue la reactivación de la actualización y comprueba qué Inicio se abre. La [redirección para Hisense](https://github.com/Gathin23/cleanyourtv/commit/dc1476e4) corresponde a otro sistema.
- **Compatibilidad.** Los ejemplos nuevos de Xiaomi corresponden a otros modelos. El perfil de instalación sigue limitado al MiTV-AESP0 con Android TV 9 y PI.2055. Se conservan el lago, el mando y el asistente propio. Quedan fuera los temas adicionales, el complemento de tráfico aéreo y los scripts de instalación de CleanYourTV.

## Revisión para Mi TV Kit 1.1.3

Se revisó el [intervalo entre 2dddc260 y b329a1d7](https://github.com/Gathin23/cleanyourtv/compare/2dddc26058c59f5b308a4064d20b17be1346b105...b329a1d756f80663e97d2de29ab593e5b81fff66) con el historial local completo. Son **244 commits** (143 ordinarios y 101 fusiones) y **390 archivos** con cambios. La comparación web solo enumera los primeros 300. La revisión incluye los temas de los commits y el análisis del código y las pruebas que afectan a Mi TV Kit.

### Cambios incorporados

| Aporte de CleanYourTV | Adaptación para el Stick |
| --- | --- |
| [Imágenes de aplicaciones grandes](https://github.com/Gathin23/cleanyourtv/commit/4c3ae27c77e7eb87719d57356fde82ecd97b194f) de Lance Kristian Apigo | Se limita el tamaño de las imágenes de las tarjetas del perfil Lago respetando el aumento del foco. Se reutilizan las tarjetas actuales. Se omite la recolección de memoria forzada en segundo plano. |
| [Rotación del fondo al arrancar](https://github.com/Gathin23/cleanyourtv/commit/619b24d1fa1eae3e897db39f71a6401c889a4b51) de Aryan Tiwari | Mientras el reloj no sea válido, se busca la última imagen en las cuatro fases. Al sincronizar la hora, se elige la fase local. |
| [Saludo en español](https://github.com/Gathin23/cleanyourtv/commit/5b4d52ce1533a7443601dc7a4e6bbacf687f413f) de Sergio Espada Rubio | Se completa la traducción de «Buenos días» para media mañana. El saludo sigue oculto en el perfil Lago. |

### Qué se conserva y por qué

- **Mando y voz.** El [cambio de redirección de Inicio](https://github.com/Gathin23/cleanyourtv/pull/5129) corrige una actividad de Google TV. El perfil compatible usa el Inicio de Android TV 9. Se conservan los gestos de Aplicaciones y la búsqueda por voz.
- **Fondos.** La [orientación de fotos de teléfonos](https://github.com/Gathin23/cleanyourtv/commit/0b0a5661949819e92b995ae29345c664ff33f30c) sería útil si se admitiera importar fotos personales. Los cuatro fondos distribuidos ya están orientados. Se dejan fuera los efectos estacionales y los temas alternativos.
- **Complementos.** Las filas de recomendaciones, los relojes adicionales y el monitor de procesos añadirían pantallas o permisos fuera del alcance de esta versión. Se conserva el reloj móvil y la consulta de memoria al abrir el panel.
- **Instalación y compatibilidad.** Los scripts externos manejan direcciones, plataformas y perfiles distintos. El asistente de Mi TV Kit valida una IPv4 privada, conserva su recuperación y mantiene otros equipos en diagnóstico de solo lectura. Los ejemplos de otros modelos Xiaomi no validan nuevas compilaciones del MiTV-AESP0.

Para comprobar la versión en un Stick de pruebas, revisa las cuatro fases y el regreso a Inicio, el foco de las tarjetas, ambos gestos de Aplicaciones y la búsqueda por voz. Compara memoria y tiempos de arranque en condiciones equivalentes antes de atribuir mejoras. Valida por separado la recuperación desde fábrica y la reversión de una migración.

## Activarlo en GitHub

1. Sube el proyecto a tu propio repositorio de GitHub y comprueba que el flujo esté en la rama predeterminada.
2. Habilita **Issues** y **Actions** en los ajustes del repositorio. La revisión necesita leer el contenido y escribir en Issues. La renovación usa un permiso temporal de escritura en Actions en una tarea separada y solo se ejecuta en `k-dennett/mi-tv-kit` mientras sea público. Ninguna de las dos tareas requiere un token personal.
3. En **Actions → Revisar CleanYourTV → Run workflow**, elige la rama predeterminada y ejecuta la revisión. Consulta el resumen de la ejecución. También puedes esperar a la revisión semanal.
4. En un repositorio personal, GitHub menciona al propietario cuando hay candidatos. Para recibir avisos en el teléfono, activa las menciones directas en GitHub Mobile. También puedes elegir el correo en las [preferencias de notificaciones](https://github.com/settings/notifications).

GitHub crea un único aviso llamado **Revisar novedades de CleanYourTV**. Tras el primer aviso, solo vuelve a mencionar al propietario si hay candidatos posteriores. Si cierras el aviso, se reabrirá cuando haya nuevos candidatos. Deja tus notas en comentarios y conserva los marcadores del cuerpo.

## Revisar una actualización

1. Revisa las áreas destacadas y las pruebas sugeridas. Si ya había un aviso, el enlace a lo nuevo y los recuentos se refieren al intervalo desde el aviso anterior.
2. Usa la comparación completa para decidir qué incorporar desde la última revisión manual. La [API de GitHub](https://docs.github.com/en/rest/commits/commits#compare-two-commits) muestra hasta 300 archivos por comparación. El seguimiento divide las comparaciones grandes en tramos. Si no puede completarlas o el historial ha cambiado de forma incompatible, la ejecución falla en Actions y conserva el aviso anterior.
3. Prueba los cambios elegidos en una rama aparte. Comprueba Inicio, ambos gestos del mando, la conexión de accesorios y la restauración en el modelo compatible antes de publicar.
4. Al terminar la revisión, copia el identificador de 40 caracteres de **Revisión en main** del aviso. Sustituye el valor de `REVIEWED` en [upstream.py](../.github/scripts/upstream.py) por ese identificador. Guarda el cambio en la rama predeterminada y cierra el issue. Usa la revisión que acabas de analizar aunque ya haya otra más reciente.
5. Vuelve a ejecutar el flujo. Si aparecen otros candidatos, volverás a verlos en el mismo issue.

La revisión consulta la API de GitHub y solo escribe en los avisos de este proyecto. No ejecuta código de CleanYourTV ni copia mensajes de commits al issue. Si la revisión falla, consulta la ejecución en Actions. Una falla de red o de permisos no significa que el proyecto esté al día.

## Probar sin publicar

Desde la raíz del proyecto ejecuta la siguiente orden con Python 3. Las pruebas usan respuestas simuladas, funcionan sin conexión y no crean issues.

```sh
python3 -I -B -m unittest discover -s .github/scripts -p test_upstream.py
```
