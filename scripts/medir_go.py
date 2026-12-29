#!/usr/bin/env python3
"""Analizar el rendimiento de Mi TV Kit a partir de una medición."""
import argparse
import csv
from pathlib import Path
import re
from statistics import mean, median
import subprocess
import sys
from typing import NamedTuple

SCENARIOS = ("inicio", "navegacion", "paneles", "navegacion_rapida", "segundo_plano",
             "regreso", "salvapantallas")
SAMPLES = {"IDLE": "inicio", "BEFORE": "previo", "LIB": "biblioteca", "CTRL": "centro",
           "CLOSED": "cierre", "REST12": "reposo", "REST60": "reposo", "BG": "segundo_plano",
           "CLOCK": "salvapantallas"}
# La versión pasa al intérprete del Stick. Admitir solo tres grupos de cifras.
VERSION = re.compile(r"[0-9]{1,6}(?:\.[0-9]{1,6}){2}")
EQUIPMENT = ("go", "home", "pruebas")


def version_number(value):
    if not VERSION.fullmatch(value):
        raise argparse.ArgumentTypeError("Indica la versión con el formato X.Y.Z")
    return value


class Plan(NamedTuple):
    mode: str
    idle: int
    rounds: int
    pairs: int
    background: int
    fades: int
    rest60: bool

    @property
    def expected(self):
        return ([("IDLE", i) for i in range(self.idle)] + [("BEFORE", 0)]
                + [(p, i) for i in range(1, self.pairs + 1) for p in ("LIB", "CTRL", "CLOSED")]
                + [("REST12", 0)] + ([("REST60", 0)] if self.rest60 else [])
                + [("BG", i) for i in range(self.background)]
                + [("CLOCK", i) for i in range(2 * self.fades + 1)])


FULL = Plan("completa", 13, 2, 10, 7, 5, True)
QUICK = Plan("rapida", 4, 1, 3, 3, 2, False)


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


def resident_memory(total, private, swap):
    # Android 9 incluye SwapPss en getTotalPss(). El APK ya está en el total.
    resident = total - swap
    if min(private, swap, resident - private) < 0:
        raise ValueError("Total, intercambio y memoria privada incompatibles")
    return resident, resident - private


def samples(raw, plan=FULL):
    tags = "|".join(SAMPLES)
    marker = re.compile(rf"^({tags})(?: (\d+))?$", re.M)
    marks = list(marker.finditer(raw))
    if [(m[1], int(m[2] or 0)) for m in marks] != plan.expected:
        raise ValueError(f"La serie de {len(plan.expected)} lecturas está incompleta o desordenada")
    origins = {}
    previous_ticks = {}
    last_time = 0
    for i, m in enumerate(marks):
        block = raw[m.end():marks[i + 1].start() if i + 1 < len(marks) else len(raw)]
        # Hay otras lecturas de diagnóstico al finalizar ciertas etapas. No
        # completar una muestra truncada con datos de la siguiente ventana.
        block = re.split(r"^(?:NAV_START|CYCLES_OK|FAST|RETURN|SF)$", block, maxsplit=1, flags=re.M)[0]
        name, index = m[1], int(m[2] or 0)
        # En los paneles hay dos marcas de tiempo. La que precede a 'cpu'
        # corresponde a la muestra. La primera pertenece a la pulsación.
        clock = re.search(r"^(\d+\.\d+) +\d+\.\d+\n(cpu +[0-9 ]+)$", block, re.M)
        if not clock or float(clock[1]) <= last_time:
            raise ValueError("Tiempo desde el arranque ausente o discontinuo")
        now = last_time = float(clock[1])
        pss, dirty, clean = numbers(r"^ *TOTAL +(\d+) +(\d+) +(\d+)", block)
        java, = numbers(r"Java Heap: +(\d+)", block)
        native, = numbers(r"Native Heap: +(\d+)", block)
        apk, apk_dirty, apk_clean = numbers(r"\.apk mmap +(\d+) +(\d+) +(\d+)", block)
        swap, = numbers(r"TOTAL SWAP PSS: +(\d+)", block)
        resident, shared = resident_memory(pss, dirty + clean, swap)
        available, = numbers(r"MemAvailable: +(\d+)", block)
        capacity, = numbers(r"^SwapTotal: +(\d+)", block)
        free, = numbers(r"^SwapFree: +(\d+)", block)
        if free > capacity:
            raise ValueError("Intercambio del sistema incoherente")
        views, roots = numbers(r"^ +Views: +(\d+) +ViewRootImpl: +(\d+)", block)
        activities, = numbers(r"Activities: +(\d+)", block)
        t = app_ticks = cpu_ticks = first = ""
        # Un mismo intervalo desde BEFORE hasta el último CLOSED incluye ambas
        # aperturas, la lectura de estados, los cierres y el regreso a Inicio.
        phase = "panels" if name in ("BEFORE", "LIB", "CTRL", "CLOSED") else name
        if phase in ("IDLE", "BG", "CLOCK", "panels"):
            ticks = clock[2].split()[1:9]
            if len(ticks) != 8:
                raise ValueError("Faltan contadores de CPU")
            cpu = sum(map(int, ticks))
            app = sum(numbers(r"^(\d+) +(\d+)$", block))
            last_app, last_cpu = previous_ticks.get(phase, (app, cpu))
            if app < last_app or cpu < last_cpu:
                raise ValueError("Los contadores de CPU retrocedieron durante la serie")
            previous_ticks[phase] = app, cpu
            t0, a0, c0 = origins.setdefault(phase, (now, app, cpu))
            t, app_ticks, cpu_ticks = f"{now-t0:.2f}", app - a0, cpu - c0
        if name in ("LIB", "CTRL"):
            first = first_frame(block)
        elif name.startswith("REST"):
            t = int(name[4:])
            index = 1 if t == 12 else 2
        yield dict(escenario=SAMPLES[name], muestra=index, segundos=t, pss_kib=pss,
                   pss_residente_kib=resident, privada_kib=dirty + clean, compartida_proporcional_kib=shared,
                   java_kib=java, nativa_kib=native, apk_pss_kib=apk, apk_privada_kib=apk_dirty + apk_clean,
                   intercambio_kib=swap, disponible_kib=available, cpu_proceso_ticks=app_ticks,
                   cpu_total_ticks=cpu_ticks, primer_fotograma_ms=first, vistas=views,
                   raices_de_ventana=roots, actividades=activities, desde_arranque_s=clock[1],
                   intercambio_sistema_kib=capacity - free)


def frame_counts(raw):
    blocks = raw.split("Total frames rendered: ")[1:]
    if (len(blocks) != len(SCENARIOS) or raw.count("\nCYCLES_OK\n") != 1
            or raw.count("\nRETURN\n") != 1):
        raise ValueError("Faltan contadores de fotogramas o no terminaron los paneles")
    for name, block in zip(SCENARIOS, blocks):
        total = int(block.split()[0])
        jank, = numbers(r"Janky frames: (\d+)", block)
        if jank > total:
            raise ValueError(f"Contadores de fotogramas incoherentes en {name}")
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


def moves(raw, plan=FULL):
    """La segunda columna de SurfaceFlinger es la presentación real, en ns."""
    batches = re.findall(r"^SF\n(.*?)^END_SF$", raw, re.S | re.M)
    if len(batches) != 2 * plan.fades + 1:
        raise ValueError("Cantidad incorrecta de lecturas del salvapantallas")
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
    if len(presented) != plan.fades or len(drawn) != plan.fades:
        raise ValueError(f"Se esperaban {plan.fades} fundidos. Presentados {len(presented)}, dibujados {len(drawn)}")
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


def analyse(raw, version, plan=FULL, device=None, boot=None):
    if re.findall(r"^VERSION (.*)$", raw, re.M) != [version] or raw.rstrip().splitlines()[-1] != "FIN":
        raise ValueError("Versión distinta o medición interrumpida")
    headers = re.findall(r"^RUN (.*)$", raw, re.M)
    if headers:
        if len(headers) != 1:
            raise ValueError("Hay más de una pasada")
        equipment, mode, start = headers[0].split()
        if equipment not in EQUIPMENT or (device and equipment != device) or mode != plan.mode:
            raise ValueError("El equipo o el tipo de prueba no coincide")
        if not re.fullmatch(r"\d+\.\d+", start) or (boot is not None and abs(float(start) - boot) > 30):
            raise ValueError("Tiempo desde el arranque fuera del margen de 30 s")
    elif device or plan != FULL or boot is not None or not version.startswith("0."):
        raise ValueError("Falta el registro de inicio de la prueba")
    else:
        # Las salidas antiguas solo existían para Go en pasadas completas.
        equipment, start = "go", ""
    memory = list(samples(raw, plan))
    if start and float(memory[0]["desde_arranque_s"]) < float(start):
        raise ValueError("El Stick se reinició durante la prueba")
    data = {"memoria": memory, "fotogramas": list(frame_counts(raw)),
            "movimientos": list(moves(raw, plan))}
    for rows in data.values():
        for row in rows:
            row.update(equipo=equipment, modo=plan.mode, arranque_inicio_s=start)
    return data


def save(data, out, version, n):
    out.mkdir(parents=True, exist_ok=True)
    for group, rows in data.items():
        with (out / f"{group}.csv").open("x", encoding="utf-8", newline="") as f:
            writer = csv.DictWriter(f, ["version", "pasada", *rows[0]], lineterminator="\n")
            writer.writeheader()
            for row in rows:
                writer.writerow(dict(version=version, pasada=n, **row))


def device_script(version, device, plan, boot):
    # Solo se envían constantes conocidas y valores numéricos. El destino va en adb -s.
    if (not VERSION.fullmatch(version) or device not in EQUIPMENT or plan not in (FULL, QUICK)
            or (boot is not None and (type(boot) is not int or boot < 0))):
        raise ValueError("Configuración de medición no válida")
    settings = dict(expected=version, equipment=device, mode=plan.mode,
                    boot=boot if boot is not None else "", idle_last=plan.idle - 1,
                    rounds=plan.rounds, pairs=plan.pairs, bg_last=plan.background - 1,
                    clock_last=2 * plan.fades, rest60=int(plan.rest60))
    header = "".join(f"{key}={value}\n" for key, value in settings.items())
    return header + Path(__file__).with_name("medir-go.sh").read_text(encoding="utf-8")


def summary(data):
    memory, movements = data["memoria"], data["movimientos"]

    def values(scene, key):
        return [r[key] for r in memory if r["escenario"] == scene]

    def mib(key):
        return f'{mean(values("inicio", key)) / 1024:.2f} MiB'

    library, center = (median(values(scene, "primer_fotograma_ms")) for scene in ("biblioteca", "centro"))
    gaps = sum(m["intervalos_mayores_25_ms"] for m in movements)
    total = sum(m["presentados"] - 1 for m in movements)
    start = memory[0]["arranque_inicio_s"]
    lines = [f"Inicio de la prueba · {float(start):.0f} s desde el arranque"] if start else []
    lines.extend([
        f'Inicio en reposo · {mib("pss_residente_kib")} residentes y {mib("intercambio_kib")} en intercambio',
        f'Sistema en reposo · {mib("disponible_kib")} disponibles y {mib("intercambio_sistema_kib")} en intercambio',
        f"Primer fotograma, mediana · Biblioteca {library:g} ms · Centro {center:g} ms con pulsación larga",
        f"Reloj · {gaps} de {total} intervalos superaron los 25 ms ({100 * gaps / total:.2f} %)",
    ])
    cpu = []
    for scene, label in (("inicio", "Inicio"), ("cierre", "paneles"), ("salvapantallas", "reloj")):
        ticks = values(scene, "cpu_total_ticks")[-1]
        if ticks:
            used = values(scene, "cpu_proceso_ticks")[-1]
            cpu.append(f"{label} {100 * used / ticks:.2f} %")
    if cpu:
        lines.append("CPU de Mi TV Kit sobre el total de núcleos · " + " · ".join(cpu))
    return "\n".join(lines).replace(".", ",")


def interrupted(code, raw):
    # Usar solo marcas conocidas. La salida de Android puede incluir datos privados.
    stages = {"IDLE": "Inicio", "NAV_START": "navegación", "BEFORE": "paneles",
              "REST12": "reposo", "FAST": "navegación rápida", "BG": "Google Play",
              "RETURN": "regreso a Inicio", "CLOCK": "reloj", "END_CLOCK": "salida del reloj"}
    stage = "comprobación inicial"
    for line in raw.splitlines():
        stage = stages.get(line.partition(" ")[0], stage)
    reasons = {11: "Comprueba nombre, modelo, compilación y usuario.",
               12: "Android no permitió verificar el audio.",
               13: "Se detectó reproducción.", 14: "Se detectó audio multimedia.",
               20: "La versión instalada es distinta.", 21: "Comprueba los atajos de Aplicaciones.",
               24: "No se pudo confirmar el margen de 30 s desde el arranque solicitado.",
               25: "El proceso de Inicio se interrumpió.",
               41: "Comprueba el salvapantallas de Mi TV Kit."}
    detail = reasons.get(code, "Comprueba el Stick, la conexión y la pantalla activa.")
    start = re.search(r"^RUN (?:" + "|".join(EQUIPMENT) + r") (?:completa|rapida) (\d+)\.\d+$", raw, re.M)
    if code == 24 and start:
        detail += f" Han pasado {start[1]} s desde el arranque."
    status = f" ({code})" if code else ""
    return f"Prueba interrumpida en {stage}{status}. {detail}"


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    source = parser.add_mutually_exclusive_group(required=True)
    # Los destinos con nombre reservado se mantienen fuera de la ayuda pública.
    for name in EQUIPMENT:
        source.add_argument("--" + name, help=argparse.SUPPRESS)
    source.add_argument("--lectura", type=Path, help="Analizar una salida local de medir-go.sh")
    parser.add_argument("--version", required=True, type=version_number, metavar="X.Y.Z")
    parser.add_argument("--salida", required=True, type=Path, help="Directorio nuevo para los CSV")
    parser.add_argument("--pasada", type=int, default=1, help="Número de pasada, desde 1")
    parser.add_argument("--rapida", action="store_true", help="Comprobación orientativa de 3 a 5 minutos")
    parser.add_argument("--arranque", type=int, metavar="SEGUNDOS",
                        help="Exigir este tiempo desde el arranque al iniciar, con margen de 30 s")
    args = parser.parse_args()
    plan = QUICK if args.rapida else FULL
    if args.salida.exists():
        parser.error("La carpeta de salida ya existe")
    if args.pasada < 1 or (args.arranque is not None and args.arranque < 0):
        parser.error("Revisa el número de pasada y el tiempo desde el arranque")
    device = None
    try:
        if args.lectura:
            raw = args.lectura.read_text(encoding="utf-8")
        else:
            device = next(name for name in EQUIPMENT if getattr(args, name) is not None)
            target = getattr(args, device)
            if not target.strip() or target.startswith("-") or any(c.isspace() for c in target):
                parser.error("Indica un único destino ADB explícito")
            script = device_script(args.version, device, plan, args.arranque)
            duration = "rápida de unos 3 a 5 minutos" if args.rapida else "completa de unos 10 minutos"
            print(f"Prueba {duration}. Deja el mando sin usar.", flush=True)
            run = subprocess.run(["adb", "-s", target, "shell", script], capture_output=True, text=True)
            raw = run.stdout
            if run.returncode or not raw.rstrip().endswith("\nFIN"):
                sys.exit(interrupted(run.returncode, raw))
        data = analyse(raw, args.version, plan, device, args.arranque)
        save(data, args.salida, args.version, args.pasada)
    except (OSError, ValueError, IndexError) as error:
        sys.exit(f"No se pudo guardar una serie válida. {error}")
    print(summary(data))
    if args.rapida:
        print("Resultado orientativo. Para comparar versiones usa tres pasadas completas por versión.")
    print(f"Medición completada en {args.salida}")


if __name__ == "__main__":
    main()
