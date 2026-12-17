# Seguimiento de CleanYourTV

Cada lunes a las 13:23 UTC, [Revisar CleanYourTV](../.github/workflows/upstream.yml) compara la rama principal de [CleanYourTV](https://github.com/Gathin23/cleanyourtv) con la última revisión analizada por Mi TV Kit. El resultado es un aviso para quien mantiene el proyecto. Actualizar el código y publicar un instalador siguen siendo decisiones manuales. Los Stick no reciben cambios por esta vía.

## Activarlo en GitHub

1. Sube el proyecto a tu propio repositorio de GitHub y comprueba que el flujo esté en la rama predeterminada.
2. Habilita **Issues** y **Actions** en los ajustes del repositorio. La política de la organización debe permitir a este flujo leer el contenido y escribir en Issues. Usa el permiso temporal de GitHub Actions y no necesita un token personal.
3. En **Actions → Revisar CleanYourTV → Run workflow**, elige la rama predeterminada y ejecuta la revisión. Consulta el resumen de la ejecución. También puedes esperar a la revisión semanal.
4. En un repositorio personal, el primer aviso menciona al propietario. Las revisiones nuevas añaden un comentario con otra mención en el mismo issue. El canal de entrega depende de tus preferencias de GitHub. También puedes seguir los issues del repositorio en **Watch → Custom → Issues**.

Si la revisión ya está al día, el flujo termina sin crear ni modificar nada. Cuando hay novedades, abre **Revisar novedades de CleanYourTV** en este repositorio. El mismo issue se actualiza al cambiar la comparación. Si lo cierras, permanecerá cerrado mientras la comparación siga igual y se reabrirá con novedades. Guarda tus notas en comentarios y conserva los marcadores del cuerpo del aviso.

## Revisar una actualización

1. Abre el enlace del aviso. Revisa la cantidad de commits y las áreas afectadas, especialmente el launcher, el mando y las herramientas de instalación. El contador de Xiaomi busca referencias en las rutas. Algunos cambios generales también pueden afectar al Stick.
2. Decide qué cambios incorporar. Si GitHub avisa de un historial divergente, de una comparación incompleta o de una revisión inaccesible, revisa el historial antes de avanzar. La [API de comparación](https://docs.github.com/en/rest/commits/commits#compare-two-commits) incluye hasta 300 archivos. Al llegar a ese límite, el aviso señala que las cifras pueden ser parciales.
3. Prueba los cambios elegidos en una rama aparte. Comprueba Inicio, ambos gestos del mando, la conexión de accesorios y la restauración en el modelo compatible antes de publicar.
4. Al terminar la revisión, copia el identificador de 40 caracteres de **Revisión en main** del aviso. Sustituye el valor de `REVIEWED` en [upstream.py](../.github/scripts/upstream.py) por ese identificador. Guarda el cambio en la rama predeterminada y cierra el issue. Usa la revisión que acabas de analizar aunque ya haya otra más reciente.
5. Vuelve a ejecutar el flujo. Si han aparecido cambios posteriores, volverás a verlos en el mismo issue.

El flujo consulta la API de GitHub y solo escribe en los avisos de este proyecto. No ejecuta código de CleanYourTV ni copia mensajes de commits al issue. Si la revisión falla, consulta la ejecución en Actions. Una falla de red o de permisos no significa que el proyecto esté al día.

## Probar sin publicar

Desde la raíz del proyecto ejecuta la siguiente orden con Python 3. Las pruebas usan respuestas simuladas, funcionan sin conexión y no crean issues.

```sh
python3 -I -B -m unittest discover -s .github/scripts -p test_upstream.py
```
