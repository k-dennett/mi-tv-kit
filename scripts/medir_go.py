#!/usr/bin/env python3
"""Medir en Go o analizar una pasada local sin guardar datos de la red."""
import argparse
import csv
from pathlib import Path
import re
from statistics import median
import subprocess
import sys

SCENARIOS = ("inicio", "navegacion", "paneles", "navegacion_rapida", "segundo_plano",
             "regreso", "salvapantallas")
SAMPLES = {"IDLE": "inicio", "BEFORE": "previo", "LIB": "biblioteca", "CTRL": "centro",
           "CLOSED": "cierre", "REST12": "reposo", "REST60": "reposo", "BG": "segundo_plano",
           "CLOCK": "salvapantallas"}
EXPECTED = ([("IDLE", i) for i in range(13)] + [("BEFORE", 0)]
            + [(p, i) for i in range(1, 11) for p in ("LIB", "CTRL", "CLOSED")]
            + [("REST12", 0), ("REST60", 0)] + [("BG", i) for i in range(7)]
            + [("CLOCK", i) for i in range(11)])


def numbers(pattern, block):
    found = re.search(pattern, block, re.M)
    if not found:
        raise ValueError(f"Falta una lectura de {pattern}")
    return tuple(map(int, found.groups()))


def first_frame(block, home=False):
    """FrameCompleted de Android 9 está en ns desde el arranque sin suspensión."""
    frame, = numbers(r"^(?:\d+,){13}(\d+),", block)
    if home:
        pressed, = numbers(r"mLastUserActivityTime=(\d+)", block)
        delay = frame / 1e6 - pressed
    else:
        uptime, elapsed = numbers(r"^Uptime: (\d+) Realtime: (\d+)", block)
        delay = frame / 1e6 + elapsed - uptime - float(block.split()[0]) * 1000
    if delay < 0:
        raise ValueError("El primer fotograma es anterior a la pulsación")
    return round(delay)


def samples(raw):
    tags = "|".join(SAMPLES)
    marker = re.compile(rf"^({tags})(?: (\d+))?$", re.M)
    marks = list(marker.finditer(raw))
    if [(m[1], int(m[2] or 0)) for m in marks] != EXPECTED:
        raise ValueError("La serie de 64 lecturas está incompleta o desordenada")
    origins = {}
    for i, m in enumerate(marks):
        block = raw[m.end():marks[i + 1].start() if i + 1 < len(marks) else len(raw)]
        name, index = m[1], int(m[2] or 0)
        # La fila TOTAL de Android 9 separa PSS, Private Dirty y Private Clean.
        pss, dirty, clean = numbers(r"^ *TOTAL +(\d+) +(\d+) +(\d+)", block)
        java, = numbers(r"Java Heap: +(\d+)", block)
        native, = numbers(r"Native Heap: +(\d+)", block)
        apk, apk_dirty, apk_clean = numbers(r"\.apk mmap +(\d+) +(\d+) +(\d+)", block)
        swap, = numbers(r"TOTAL SWAP PSS: +(\d+)", block)
        available, = numbers(r"MemAvailable: +(\d+)", block)
        views, roots = numbers(r"^ +Views: +(\d+) +ViewRootImpl: +(\d+)", block)
        activities, = numbers(r"Activities: +(\d+)", block)
        t = app_ticks = cpu_ticks = first = ""
        if name in ("IDLE", "BG", "CLOCK"):
            lines = block.strip().splitlines()
            cpu = sum(map(int, lines[1].split()[1:9]))
            app = sum(map(int, lines[5].split()))
            now = float(lines[0].split()[0])
            t0, a0, c0 = origins.setdefault(name, (now, app, cpu))
            t, app_ticks, cpu_ticks = f"{now-t0:.2f}", app - a0, cpu - c0
            if app_ticks < 0 or cpu_ticks < 0:
                raise ValueError("El proceso cambió durante la serie")
        elif name in ("LIB", "CTRL"):
            first = first_frame(block)
        elif name.startswith("REST"):
            t = int(name[4:])
            index = 1 if t == 12 else 2
        yield dict(escenario=SAMPLES[name], muestra=index, segundos=t, pss_kib=pss,
                   privada_kib=dirty + clean, compartida_proporcional_kib=pss - dirty - clean,
                   java_kib=java, nativa_kib=native, apk_pss_kib=apk, apk_privada_kib=apk_dirty + apk_clean,
                   intercambio_kib=swap, disponible_kib=available, cpu_proceso_ticks=app_ticks,
                   cpu_total_ticks=cpu_ticks, primer_fotograma_ms=first, vistas=views,
                   raices_de_ventana=roots, actividades=activities)


def frame_counts(raw):
    blocks = raw.split("Total frames rendered: ")[1:]
    if len(blocks) != len(SCENARIOS) or "CYCLES_OK" not in raw:
        raise ValueError("Faltan contadores de fotogramas o no terminaron los paneles")
    for name, block in zip(SCENARIOS, blocks):
        total = int(block.split()[0])
        jank, = numbers(r"Janky frames: (\d+)", block)
        slow, = numbers(r"Number Slow UI thread: (\d+)", block)
        missed, = numbers(r"Number Frame deadline missed: (\d+)", block)
        times = {f"p{p}_ms": numbers(rf"^{p}th percentile: (\d+)ms", block)[0] if total else ""
                 for p in (50, 90, 95, 99)}
        delay = first_frame(raw.split("\nRETURN\n")[1], True) if name == "regreso" else ""
        yield dict(escenario=name, fotogramas=total, con_retraso=jank, **times, hilo_interfaz_lento=slow,
                   plazos_incumplidos=missed, regreso_ms=delay)


def bursts(times):
    # Usar el instante solicitado, no el de presentación. Una pausa de salida
    # de 50 ms puede corresponder a dos imágenes solicitadas con 17 ms de margen.
    stamps = sorted(times)
    groups = []
    start = 0
    for end in range(1, len(stamps) + 1):
        if end < len(stamps) and stamps[end] - stamps[end - 1] <= 115_000_000:
            continue
        if end - start >= 10:
            part = stamps[start:end]
            # Un tic de un segundo muy próximo al fundido puede entrar en el
            # grupo. Excluirlo solo si sigue la cadencia anterior o posterior
            # y está separado de la animación por más de un refresco.
            if (start and abs(part[0] - stamps[start - 1] - 1_000_000_000) <= 25_000_000
                    and part[1] - part[0] > 25_000_000):
                part.pop(0)
            if (end < len(stamps) and abs(stamps[end] - part[-1] - 1_000_000_000) <= 25_000_000
                    and part[-1] - part[-2] > 25_000_000):
                part.pop()
            groups.append(part)
        start = end
    return groups


def moves(raw):
    """La segunda columna de SurfaceFlinger es la presentación real, en ns."""
    batches = re.findall(r"^SF\n(.*?)^END_SF$", raw, re.S | re.M)
    if len(batches) != 11:
        raise ValueError("Se esperaban once lecturas del salvapantallas")
    seen, times, periods = set(), {}, []
    for i, batch in enumerate(batches):
        period, *rows = batch.strip().splitlines()
        if not 16_000_000 <= int(period) <= 17_000_000:
            raise ValueError("La frecuencia de pantalla no es de 60 Hz")
        periods.append(int(period))
        for row in rows:
            desired, present, _ = map(int, row.split())
            if desired <= 0 or not 0 < present < 10**18 or present in seen:
                continue
            seen.add(present)
            if i:  # La primera lectura incluye el fundido de entrada.
                times[desired] = present
    presented = bursts(times)
    refresh_ms = median(periods) / 1e6
    # gfxinfo se reinicia después de la entrada. Su tiempo de finalización
    # incluye esperas y es distinto del intervalo entre presentaciones.
    frames = {int(t): int(end) for t, end in re.findall(r"^FRAME (\d+) (\d+)$", raw, re.M)
              if int(end) > int(t) > 0}
    drawn = bursts(frames)
    if len(presented) != 5 or len(drawn) != 5:
        raise ValueError(f"Se esperaban 5 fundidos. Presentados {len(presented)}, dibujados {len(drawn)}")
    for i, (group, render) in enumerate(zip(presented, drawn), 1):
        gaps = [(times[b] - times[a]) / 1e6 for a, b in zip(group, group[1:])]
        if min(gaps) <= 0:
            raise ValueError("Presentaciones fuera de orden")
        # A 60 Hz, 50 ms son tres refrescos. Solo dos de ellos son adicionales.
        extra = sum(max(0, round(gap / refresh_ms) - 1) for gap in gaps)
        duration = median((frames[t] - t) / 1e6 for t in render)
        yield dict(movimiento=i, presentados=len(group), primer_intervalo_ms=round(gaps[0], 2),
                   maximo_ms=round(max(gaps), 2), intervalos_mayores_25_ms=sum(d > 25 for d in gaps),
                   refrescos_adicionales=extra,
                   dibujados=len(render), mediana_hasta_finalizar_ms=round(duration, 2))


def analyse(raw, version):
    if f"VERSION {version}\n" not in raw or not raw.rstrip().endswith("FIN"):
        raise ValueError("Versión distinta o medición interrumpida")
    return {"memoria": list(samples(raw)), "fotogramas": list(frame_counts(raw)),
            "movimientos": list(moves(raw))}


def save(data, out, version, n):
    out.mkdir(parents=True, exist_ok=True)
    for group, rows in data.items():
        with (out / f"{group}.csv").open("x", encoding="utf-8", newline="") as f:
            writer = csv.DictWriter(f, ["version", "pasada", *rows[0]], lineterminator="\n")
            writer.writeheader()
            for row in rows:
                writer.writerow(dict(version=version, pasada=n, **row))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--go", help="Destino ADB ya conectado de TV Stick Go")
    source.add_argument("--lectura", type=Path, help="Analizar una salida local de medir-go.sh")
    parser.add_argument("--version", required=True, choices=("0.3.3", "0.3.4"))
    parser.add_argument("--salida", required=True, type=Path, help="Directorio nuevo para los CSV")
    parser.add_argument("--pasada", type=int, default=1)
    args = parser.parse_args()
    if args.salida.exists():
        parser.error("La carpeta de salida ya existe")
    if args.lectura:
        raw = args.lectura.read_text()
    else:
        script = Path(__file__).with_name("medir-go.sh").read_text()
        run = subprocess.run(["adb", "-s", args.go, "shell", f"expected={args.version}\n{script}"],
                             capture_output=True, text=True)
        if run.returncode:
            sys.exit(f"Prueba interrumpida ({run.returncode}). Comprueba Go y la pantalla activa.")
        raw = run.stdout
    try:
        save(analyse(raw, args.version), args.salida, args.version, args.pasada)
    except (OSError, ValueError, IndexError) as error:
        sys.exit(f"No se pudo guardar una serie válida. {error}")
    print(f"Medición completada en {args.salida}")


if __name__ == "__main__":
    main()
