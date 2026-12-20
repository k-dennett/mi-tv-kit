# Rendimiento en TV Stick Go

[Ver la comparación de la 0.3.4 con la 0.3.3](go-034.md) · [Repetir la prueba en Go](go-034.md#cómo-repetir-la-prueba)

## Comparación de la 0.3.3 con la 0.3.2

**La biblioteca abrió un poco antes y la navegación mantuvo su fluidez.** Con los paneles abiertos el proceso ocupó menos memoria. En reposo y con el salvapantallas ocupó más. La prueba no permite afirmar que la 0.3.3 ahorre RAM en general.

Medimos el mismo MiTV-AESP0 con Android TV 9, PI.2055 y 1 GB de RAM el 20 de diciembre de 2026. Tras medir la 0.3.2, actualizamos a la 0.3.3 con la opción 6. Verificamos que se conservaron la copia de recuperación, el tema, las cuatro imágenes, la lista de aplicaciones, los servicios de accesibilidad y el salvapantallas. Ambas series se hicieron sin reproducción, con el lago de día y en el mismo orden.

## Apertura y navegación

| Primer fotograma de cada panel | Mediana 0.3.2 | Mediana 0.3.3 | Intervalo 0.3.2 | Intervalo 0.3.3 |
| --- | ---: | ---: | ---: | ---: |
| Biblioteca | 329 ms | 315 ms | 312–382 ms | 289–345 ms |
| Centro de control | 750 ms | 741,5 ms | 730–781 ms | 724–755 ms |

La biblioteca se mide desde que se suelta el botón. El Centro se mide desde que se pulsa e incluye los 500 ms de espera de la pulsación larga. Son estimaciones con un [mando virtual de Android](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-9.0.0_r1/cmds/hid/README.md). La primera imagen puede aparecer antes de que estén listos todos los iconos y valores.

Se midieron diez aperturas por panel. La diferencia de 8,5 ms en el Centro es menor que la resolución de 10 ms de la marca de inicio. Los intervalos se solapan en ambos paneles. Las dos pulsaciones funcionaron y **Atrás** devolvió el foco a Inicio en los 20 intentos de la 0.3.3.

| Prueba | Con retraso / total en 0.3.2 | Con retraso / total en 0.3.3 | P95 en 0.3.2 | P95 en 0.3.3 |
| --- | ---: | ---: | ---: | ---: |
| Inicio en reposo | 0 / 69 | 1 / 69 | 12 ms | 12 ms |
| 20 movimientos horizontales | 0 / 119 | 0 / 120 | 7 ms | 7 ms |
| 10 aperturas y cierres de cada panel | 126 / 211 | 118 / 236 | 77 ms | 69 ms |
| 20 movimientos rápidos | 0 / 104 | 0 / 103 | 8 ms | 7 ms |
| Inicio cubierto por Google Play | Sin fotogramas | Sin fotogramas | — | — |
| Salvapantallas durante cinco minutos | 178 / 597 | 302 / 631 | 46 ms | 20 ms |

Un P95 de 69 ms significa que el 95 % de los fotogramas tardó 69 ms o menos. En los paneles, Android marcó un 59,72 % con retraso en la 0.3.2 y un 50,00 % en la 0.3.3. El contador específico de plazos incumplidos subió de 37 a 47 y el de lentitud del hilo de interfaz pasó de 28 a 39. Son indicadores distintos y pueden coincidir en un mismo fotograma. Conviene seguir revisando las transiciones de los paneles.

**El salvapantallas merece otra prueba.** En cinco minutos subió la proporción de fotogramas con retraso del 29,82 % al 47,86 %. A la vez, el P95 bajó de 46 a 20 ms y los plazos incumplidos de 31 a 12. El reloj tuvo más fotogramas marcados y menos demoras largas. La serie mide lo que registra Android, sin evaluar el brillo ni la imagen de la pantalla física.

Con Google Play abierto, Inicio no dibujó fotogramas. En el único regreso con la casita, el primer fotograma de Inicio apareció unos 253 ms después de la última pulsación registrada en la 0.3.2 y unos 235 ms después en la 0.3.3. Un solo regreso por versión sirve para comprobar que funciona y es insuficiente para comparar tiempos de forma fiable.

## Memoria y CPU

Memoria proporcional del proceso de Mi TV Kit (PSS), en MiB. Incluye su parte de las páginas compartidas. Los valores son medias salvo donde se indica una lectura puntual.

| Escenario | 0.3.2 | 0.3.3 | Diferencia |
| --- | ---: | ---: | ---: |
| Inicio antes de abrir paneles, 13 muestras | 17,02 | 23,77 | +6,75 |
| Tras abrir y cerrar una vez ambos paneles | 40,69 | 27,05 | −13,63 |
| Biblioteca abierta, 10 muestras | 49,04 | 35,77 | −13,27 |
| Centro de control abierto, 10 muestras | 41,48 | 27,47 | −14,01 |
| 12 s después de la serie | 41,92 | 28,38 | −13,54 |
| 60 s después de la serie | 41,23 | 27,88 | −13,35 |
| Google Play en primer plano, 7 muestras | 25,05 | 25,39 | +0,34 |
| Salvapantallas, 11 muestras | 21,98 | 26,31 | +4,33 |

Las diferencias se calculan antes de redondear. La máxima PSS observada en la biblioteca pasó de 49,67 a 36,16 MiB y en el Centro de 41,92 a 27,82 MiB.

**Cómo interpretar la memoria de los paneles.** Desde la apertura previa hasta un minuto después de los diez ciclos, la PSS subió 0,54 MiB en la 0.3.2 y 0,83 MiB en la 0.3.3. Cada versión volvió a una actividad y al número inicial de vistas. Una lectura adicional unos 20 s después del cierre atribuyó 16,50 y 2,53 MiB, respectivamente, a páginas de archivos APK. Esa diferencia explica casi toda la variación observada en ese momento. Una serie por versión no basta para determinar un ahorro sostenido ni una fuga.

La 0.3.3 acababa de arrancar tras la actualización. La 0.3.2 llevaba más tiempo en ejecución. Android tenía en promedio 222,92 MiB disponibles en el primer reposo y 271,85 MiB en el segundo. Se mantuvo la prueba sin forzar cierres ni vaciar cachés.

| CPU del proceso | 0.3.2 | 0.3.3 |
| --- | ---: | ---: |
| Inicio en reposo | 1,00 % | 0,99 % |
| Google Play en primer plano | 0,76 % | 0,75 % |
| Salvapantallas | 0,51 % | 0,51 % |

## Cómo repetir la medición

1. Confirma en ADB el nombre **TV Stick Go**, modelo, compilación, versión instalada y ausencia de reproducción. Usa siempre el destino específico de Go. Mantén las mismas apps, preferencias y fase del lago. No fuerces el cierre del proceso ni borres datos.
2. Vuelve a Inicio, espera cinco segundos y toma 13 muestras con cinco segundos de pausa. Después recorre cinco posiciones a la derecha y cinco a la izquierda dos veces con las teclas de dirección.
3. Con el mando virtual, abre y cierra una vez cada panel. Registra la memoria previa. Alterna diez veces un toque de 90 ms en **Aplicaciones** y una pulsación de 850 ms. Tras soltar, espera 1,5 s en la biblioteca o 1 s en el Centro. Registra la ventana y la memoria. Pulsa **Atrás** y verifica el regreso a Inicio en cada ocasión. Mide de nuevo a los 12 y 60 s del último cierre.
4. Repite los 20 movimientos con pulsaciones de 55 ms y pausas de 100 ms. Abre Google Play sin seleccionar contenido, espera cinco segundos y toma siete muestras con cinco segundos de pausa. Vuelve a Inicio con la casita.
5. Activa el salvapantallas configurado desde Android, espera cuatro segundos y toma 11 muestras con 30 segundos de pausa. Sal con **Atrás**, comprueba Inicio y desconecta la sesión de Go.

Los contadores de `dumpsys gfxinfo app.mitvkit.home` se reinician antes de cada serie. Para cada apertura se toma el primer `FrameCompleted` de `framestats` de la ventana correspondiente, se pasa a milisegundos y se suma la diferencia entre `Realtime` y `Uptime`. Se resta la marca de `/proc/uptime` inmediatamente anterior al evento del botón. Esa marca tiene una resolución de 10 ms.

Se guardaron 64 muestras por versión en [Go 0.3.2](go-032.csv) y [Go 0.3.3](go-033.csv), además de los [contadores de fotogramas de ambas series](fotogramas.csv). La PSS de `dumpsys meminfo` está en KiB. Los tiempos y contadores de CPU de cada serie parten de su primera muestra. Divide el incremento de tiempo de usuario y sistema del proceso entre el incremento total de todos los núcleos y multiplica por 100. La propia medición añade carga.
