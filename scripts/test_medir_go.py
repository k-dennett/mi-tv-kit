from contextlib import redirect_stdout, redirect_stderr
import csv
import io
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import medir_go as bench


def memory_blocks(plan):
    for when, (name, i) in enumerate(plan.expected, 10):
        first = ("1.00 2.00\nUptime: 100 Realtime: 1000\n" + "0," * 13 + "350000000,0,\n"
                 if name in ("LIB", "CTRL") else "")
        yield (f"{name} {i}\n{first}{when}.00 200.00\ncpu  {5+i} 1 2 3 4 5 6 7 8 9\n"
               f"MemAvailable: 1000 kB\nSwapTotal: 42 kB\nSwapFree: 10 kB\n{2+i} 5\n"
               "   .apk mmap 10 1 2 0\n Java Heap: 12\n Native Heap: 15\n"
               "  TOTAL   100 35 15 2\n TOTAL:   100   TOTAL SWAP PSS: 2\n"
               " Views:  8    ViewRootImpl: 1\n AppContexts:  3    Activities: 1\n")


def clock_blocks(plan):
    # Each dump overlaps with the previous one. Exclude the initial burst.
    previous = ""
    for n in range(2 * plan.fades + 1):
        start = (10 + 30 * n) * 10**9
        times = [start, start + 50_000_000] if n % 2 == 0 else [start]
        if len(times) == 2:
            times.extend(times[1] + 16_666_667 * i for i in range(1, 11))
        rows = "".join(f"{start - 60_000_000 + j * 16_666_667} {t} {t-1}\n"
                       for j, t in enumerate(times))
        yield "SF\n16666667\n" + previous + rows + "3 9223372036854775807 2\nEND_SF\n"
        if n:
            yield from (f"FRAME {t} {t + 20_000_000}\n" for t in times)
        previous = rows


def recording(plan):
    counters = ("Total frames rendered: 1\nJanky frames: 0\nNumber Slow UI thread: 0\n"
                "Number Frame deadline missed: 0\n50th percentile: 9ms\n90th percentile: 9ms\n"
                "95th percentile: 9ms\n99th percentile: 9ms\n")
    background = counters.split("50th percentile:")[0].replace("rendered: 1", "rendered: 0")
    return (f"VERSION 1.0.0\nRUN pruebas {plan.mode} 5.00\n"
            + "".join(memory_blocks(plan)) + "CYCLES_OK\n" + counters * 4 + background
            + "RETURN\nmLastUserActivityTime=5100\n" + "0," * 13 + "5315000000,0,0,\n"
            + counters * 2 + "".join(clock_blocks(plan)) + "FIN\n")


class MetricsTest(unittest.TestCase):
    def test_first_frame_uses_the_correct_timebase(self):
        block = ("6.00 70.00\nUptime: 5200 Realtime: 6200\n"
                 + "0," * 13 + "5315000000,0,0,\n")
        self.assertEqual(bench.first_frame(block), 315)
        self.assertEqual(bench.first_frame("mLastUserActivityTime=5100\n" + block, True), 215)
        with self.assertRaises(ValueError):
            bench.first_frame(block.replace("6.00 ", "7.00 "))

    def test_missing_sections_do_not_turn_into_zeroes(self):
        with self.assertRaises(ValueError):
            list(bench.samples("IDLE 0\n"))
        with self.assertRaises(ValueError):
            list(bench.frame_counts("Total frames rendered: 1\n"))
        with self.assertRaises(ValueError):
            bench.analyse("VERSION 1.0.0\nFIN\n", "1.0.1")

    def test_private_and_shared_memory_and_per_scenario_cpu(self):
        result = list(bench.samples("".join(memory_blocks(bench.FULL))))
        self.assertEqual(len(result), 64)
        self.assertEqual(result[0]["pss_kib"], 100)
        self.assertEqual(result[0]["pss_residente_kib"], 98)
        self.assertEqual(result[0]["privada_kib"], 50)
        self.assertEqual(result[0]["compartida_proporcional_kib"], 48)
        self.assertEqual(result[0]["intercambio_kib"], 2)
        self.assertEqual(result[0]["intercambio_sistema_kib"], 32)
        self.assertEqual(result[14]["desde_arranque_s"], "24.00")
        self.assertEqual(result[0]["apk_pss_kib"], 10)
        self.assertEqual(result[0]["apk_privada_kib"], 3)
        self.assertEqual(result[0]["java_kib"], 12)
        self.assertEqual(result[0]["nativa_kib"], 15)
        self.assertEqual(result[0]["raices_de_ventana"], 1)
        self.assertEqual(result[14]["primer_fotograma_ms"], 250)
        self.assertEqual(result[-1]["cpu_proceso_ticks"], 10)
        self.assertEqual(result[-1]["cpu_total_ticks"], 10)
        self.assertEqual(result[-1]["segundos"], "10.00")

    def test_panel_cpu_counts_complete_cycles_separately_from_idle_and_clock(self):
        for plan in (bench.QUICK, bench.FULL):
            rows = list(bench.samples("".join(memory_blocks(plan)), plan))
            before = next(r for r in rows if r["escenario"] == "previo")
            last = [r for r in rows if r["escenario"] == "cierre"][-1]
            self.assertEqual(before["cpu_proceso_ticks"], 0)
            self.assertEqual(last["cpu_proceso_ticks"], plan.pairs)
            self.assertEqual(last["cpu_total_ticks"], plan.pairs)
            self.assertEqual(last["segundos"], f"{3 * plan.pairs:.2f}")
            for row in rows:
                if row["escenario"] in ("biblioteca", "centro"):
                    self.assertEqual(row["primer_fotograma_ms"], 250)
                if row["escenario"] in ("segundo_plano", "salvapantallas") and row["muestra"] == 0:
                    self.assertEqual(row["cpu_proceso_ticks"], 0)

    def test_panel_cpu_rejects_counters_that_drop_even_if_above_the_origin(self):
        blocks = list(memory_blocks(bench.QUICK))
        for old, new in (("5 5\n", "3 5\n"), ("cpu  8 ", "cpu  6 ")):
            raw = "".join(b.replace(old, new) if b.startswith("CLOSED 3\n") else b for b in blocks)
            with self.assertRaises(ValueError):
                list(bench.samples(raw, bench.QUICK))

    def test_missing_interchange_is_not_zero_and_no_negative_resident_or_shared(self):
        self.assertEqual(bench.resident_memory(50, 50, 0), (50, 0))
        raw = "".join(memory_blocks(bench.QUICK))
        for bad in ("TOTAL SWAP PSS: 102", "TOTAL SWAP PSS: 51", "TOTAL SWAP: 2", ""):
            with self.assertRaises(ValueError):
                list(bench.samples(raw.replace("TOTAL SWAP PSS: 2", bad, 1), bench.QUICK))
        for before, after in (("SwapFree: 10", "SwapFree: 43"), ("11.00 200.00", "1.00 200.00")):
            with self.assertRaises(ValueError):
                list(bench.samples(raw.replace(before, after, 1), bench.QUICK))

    def test_saved_totals_separate_resident_and_swap(self):
        with TemporaryDirectory() as directory:
            for plan in (bench.FULL, bench.QUICK):
                dest = Path(directory) / plan.mode
                raw = recording(plan)
                data = bench.analyse(raw, "1.0.0", plan, "pruebas")
                bench.save(data, dest, "1.0.0", 1)
                with (dest / "memoria.csv").open(encoding="utf-8") as source:
                    rows = list(csv.DictReader(source))
                self.assertEqual(len(rows), len(plan.expected))
                for row in rows:
                    total, swap, private, resident, shared = (int(row[k]) for k in
                        ("pss_kib", "intercambio_kib", "privada_kib", "pss_residente_kib", "compartida_proporcional_kib"))
                    self.assertEqual(total, resident + swap)
                    self.assertEqual(resident, shared + private)
                    self.assertEqual(bench.resident_memory(total, private, swap), (resident, shared))

    def test_only_numeric_versions_can_reach_the_device_script(self):
        for value in ("", "1", "1.0", "1.0.0 extra", "1.0.0\n", "1.0.0; echo", "１２.0.0"):
            with self.assertRaises(ValueError):
                bench.device_script(value, "go", bench.FULL, None)

    def test_a_nearby_tick_is_not_the_first_or_last_animation_frame(self):
        fade = [1_080_000_000 + i * 16_666_667 for i in range(60)]
        tick = fade[-1] + 60_000_000
        stamps = [0, 1_000_000_000, *fade, tick, tick + 1_000_000_000]
        self.assertEqual(bench.bursts(stamps), [fade])
        # No second-long cadence before the gap. Preserve a real slow start.
        self.assertEqual(bench.bursts(stamps[1:]), [[1_000_000_000, *fade]])

    def test_presentations_ignore_startup_duplicates_and_unfinished_buffers(self):
        data = "".join(clock_blocks(bench.FULL))
        results = list(bench.moves(data))
        self.assertEqual(len(results), 5)
        for burst in results:
            self.assertEqual(burst["primer_intervalo_ms"], 50)
            self.assertEqual(burst["presentados"], 12)
            self.assertEqual(burst["mediana_hasta_finalizar_ms"], 20)
            self.assertEqual(burst["intervalos_mayores_25_ms"], 1)
            self.assertEqual(burst["refrescos_adicionales"], 2)
        with self.assertRaises(ValueError):
            list(bench.moves(data.rsplit("SF\n16666667", 1)[0]))

    def test_save_does_not_overwrite_an_earlier_run(self):
        with TemporaryDirectory() as directory:
            data = {"movimientos": [{"movimiento": 1}]}
            bench.save(data, Path(directory), "1.0.0", 1)
            with self.assertRaises(FileExistsError):
                bench.save(data, Path(directory), "1.0.1", 1)


class ProtocolTest(unittest.TestCase):
    def test_full_and_quick_measure_the_same_scenarios_with_different_counts(self):
        for plan, size, fades, panels, rests in ((bench.FULL, 64, 5, 10, [12, 60]), (bench.QUICK, 23, 2, 3, [12])):
            data = bench.analyse(recording(plan), "1.0.0", plan, "pruebas", 35)
            self.assertEqual([len(rows) for rows in data.values()], [size, 7, fades])
            for rows in data.values():
                self.assertTrue(all((r["modo"], r["equipo"], r["arranque_inicio_s"]) ==
                                    (plan.mode, "pruebas", "5.00") for r in rows))
            memory = data["memoria"]
            for scene in ("biblioteca", "centro", "cierre"):
                self.assertEqual(sum(r["escenario"] == scene for r in memory), panels)
            self.assertEqual([r["segundos"] for r in memory if r["escenario"] == "reposo"], rests)
            self.assertEqual(data["fotogramas"][5]["regreso_ms"], 215)
            output = bench.summary(data)
            self.assertIn(f"{fades} de {fades * 11} intervalos", output)
            self.assertIn("5 s desde el arranque", output)
            self.assertIn("0,10 MiB residentes", output)
            self.assertIn("0,98 MiB disponibles", output)
            self.assertIn("con pulsación larga", output)
            self.assertIn("paneles 100,00 %", output)

    def test_cpu_summary_skips_unmeasured_intervals_instead_of_claiming_zero_usage(self):
        data = bench.analyse(recording(bench.QUICK), "1.0.0", bench.QUICK, "pruebas")
        for row in data["memoria"]:
            if row["escenario"] == "cierre":
                row["cpu_total_ticks"] = 0
        output = bench.summary(data)
        self.assertNotIn("paneles ", output)
        self.assertIn("reloj 100,00 %", output)

    def test_zero_frames_behind_play_and_inconsistent_counters(self):
        raw = recording(bench.QUICK)
        self.assertEqual(list(bench.frame_counts(raw))[4]["p95_ms"], "")
        with self.assertRaises(ValueError):
            list(bench.frame_counts(raw.replace("Janky frames: 0", "Janky frames: 2", 1)))

    def test_never_mix_equipment_boot_windows_or_incomplete_runs(self):
        quick = recording(bench.QUICK)
        home = quick.replace("pruebas", "home")
        self.assertEqual(bench.analyse(home, "1.0.0", bench.QUICK, "home")["memoria"][0]["equipo"], "home")
        for raw in (quick.replace("pruebas", "go"), home, quick.replace("rapida", "completa"),
                    quick.replace("FIN", "corte"), quick.replace("CLOCK 4", "CLOCK 3"),
                    quick.replace("RUN pruebas rapida 5.00\n", ""), quick + quick):
            with self.assertRaises(ValueError):
                bench.analyse(raw, "1.0.0", bench.QUICK, "pruebas")
        with self.assertRaises(ValueError):
            bench.analyse(quick, "1.0.0", bench.QUICK, "pruebas", 36)
        with self.assertRaises(ValueError):
            bench.analyse(quick, "1.0.0")
        unmarked = recording(bench.FULL).replace("RUN pruebas completa 5.00\n", "")
        with self.assertRaises(ValueError):
            bench.analyse(unmarked, "1.0.0")
        old = unmarked.replace("1.0.0", "0.0.0")
        self.assertEqual(bench.analyse(old, "0.0.0")["memoria"][0]["arranque_inicio_s"], "")

    @patch("medir_go.subprocess.run")
    def test_local_analysis_never_calls_adb_and_explicit_target_is_not_saved(self, run):
        with TemporaryDirectory() as directory, redirect_stdout(io.StringIO()):
            path = Path(directory)
            raw = path / "entrada"
            raw.write_text(recording(bench.QUICK), encoding="utf-8")
            run.return_value = subprocess.CompletedProcess([], 0, stdout=recording(bench.QUICK))
            for option, target in (("--lectura", str(raw)), ("--pruebas", "destino-ficticio")):
                dest = path / option
                with patch("sys.argv", ["medir_go.py", option, target, "--rapida", "--version", "1.0.0",
                                        "--salida", str(dest)]):
                    bench.main()
                self.assertEqual(len(list(dest.glob("*.csv"))), 3)
                for saved in dest.glob("*.csv"):
                    self.assertNotIn(target, saved.read_text(encoding="utf-8"))
                if option == "--lectura":
                    run.assert_not_called()
                else:
                    run.assert_called_once()
                    self.assertEqual(run.call_args.args[0][:4], ["adb", "-s", target, "shell"])
                    self.assertNotIn(target, run.call_args.args[0][4])

    @patch("medir_go.subprocess.run")
    def test_interrupted_run_reports_stage_without_saving_raw_data(self, run):
        with TemporaryDirectory() as directory, redirect_stdout(io.StringIO()):
            dest = Path(directory) / "prueba"
            args = ["medir_go.py", "--pruebas", "destino", "--version", "1.0.0", "--salida", str(dest)]
            for status, lines, message in ((24, "RUN pruebas completa 720.50\n", "720 s"),
                                           (1, "CLOCK 2\n", "reloj"), (0, "BG 0\n", "Google Play")):
                run.return_value = subprocess.CompletedProcess([], status, stdout=lines + "dato privado\n")
                with patch("sys.argv", args), self.assertRaises(SystemExit) as err:
                    bench.main()
                self.assertIn(message, str(err.exception))
                self.assertNotIn("dato privado", str(err.exception))
                self.assertFalse(dest.exists())

    @patch("medir_go.subprocess.run")
    def test_refuse_empty_target_or_existing_folder_before_connecting(self, run):
        with TemporaryDirectory() as directory, redirect_stderr(io.StringIO()):
            for target, out in (("", "new"), ("target", ".")):
                with patch("sys.argv", ["medir_go.py", "--pruebas", target, "--version", "1.0.0",
                                        "--salida", str(Path(directory) / out)]), self.assertRaises(SystemExit):
                    bench.main()
        run.assert_not_called()

    @unittest.skipUnless(shutil.which("bash"), "requiere bash")
    def test_panel_measurement_checks_focus_and_owner_before_back(self):
        script = bench.device_script("1.0.0", "go", bench.FULL, 210)
        start = script.index("panel_target()")
        check = script[start:script.index("\n}", start) + 2]
        prelude = """
        where() { echo "mCurrentFocus=Window{a u0 $focus}"; }
        dumpsys() { echo "mResumedActivity: ActivityRecord{b u0 $owner t1}"; }
        focus=$2; owner=$3
        """
        kit = "app.mitvkit.home/com.gathin.tvhome."
        home = kit + "MainActivity"
        center = "Centro de control"
        for action, focus, owner, expected in (
                ("LIB", "PopupWindow:1", home, "PopupWindow:"),
                ("LIB", "PopupWindow:2", kit + "LibraryPanelActivity", "PopupWindow:"),
                ("CTRL", center, home, center),
                ("CTRL", kit + "QuickSettingsActivity", kit + "QuickSettingsActivity", "QuickSettingsActivity"),
                ("CTRL", center, home + "Other", 22),
                ("CTRL", center, "otro/MainActivity", 22),
                ("LIB", "PopupWindow:3", "otro/MainActivity", 22),
                ("CTRL", "otro/QuickSettingsActivity", home, 23),
                ("CTRL", kit + "QuickSettingsActivityExtra", home, 23),
                ("CTRL", "Otro " + center + " adicional", home, 23),
                ("LIB", center, home, 23),
                ("CTRL", "PopupWindow:1", home, 23)):
            with self.subTest(action=action, focus=focus, owner=owner):
                command = prelude + check + '\n panel_target "$1"\n echo "$target"'
                result = subprocess.run(["bash", "-c", command, "test", action, focus, owner],
                                        capture_output=True, text=True, timeout=5)
                if isinstance(expected, int):
                    self.assertEqual(result.returncode, expected)
                else:
                    self.assertEqual(result.returncode, 0, result.stderr)
                    self.assertEqual(result.stdout.strip(), expected)

    @unittest.skipUnless(shutil.which("bash"), "requiere bash")
    def test_device_guards_before_first_key_with_simulated_android(self):
        # Local functions stand in for Android. Never run ADB or send a key.
        prelude = r"""
        settings() {
          case "$3" in
            device_name) echo "TV Stick Pruebas" ;;
            screensaver_components) echo app.mitvkit.home/com.gathin.tvhome.ClockDream ;;
            enabled_accessibility_services) echo app.mitvkit.home/com.gathin.tvhome.HomeKeyService ;;
            *) echo 1 ;;
          esac
        }
        getprop() {
          case "$1" in
            ro.product.model) echo MiTV-AESP0 ;;
            ro.build.display.id) echo 'PI.2055 release-keys' ;;
            ro.build.version.sdk) echo 28 ;;
          esac
        }
        am() { echo 0; }
        pidof() { echo 123; }
        cut() { echo 600.00; }
        dumpsys() {
          case "$1" in
            media_session) echo 'Media Session Service' ;;
            audio) echo 'Audio service' ;;
            power) echo 'mWakefulness=Awake' ;;
            window) echo 'mCurrentFocus app.mitvkit.home/com.gathin.tvhome.MainActivity' ;;
            package) echo 'versionName=1.0.0' ;;
          esac
        }
        input() { exit 99; }
        """
        for name, code in (("Home", 99), ("Pruebas", 11), ("Go", 11)):
            script = bench.device_script("1.0.0", "home", bench.QUICK, 600)
            result = subprocess.run(["bash", "-c", prelude.replace("Pruebas", name) + script],
                                    capture_output=True, text=True, timeout=5)
            self.assertEqual(result.returncode, code, (name, result.stderr))
        for before, after, code in (("Pruebas", "Home", 11), ("Pruebas", "Go", 11), ("28", "29", 11),
                                    ("Audio service", "Permission Denial", 12),
                                    ("Audio service", "DUMP TIMEOUT", 12), ("Audio service", "", 12),
                                    ("Audio service", "   ", 12),
                                    ("Audio service", "USAGE_MEDIA state:paused\nUSAGE_ALARM state:started", 99),
                                    ("Audio service", "USAGE_MEDIA state:started", 14),
                                    ("Audio service", "USAGE_MEDIA state:paused", 99),
                                    ("Media Session Service", "Sessions: state=PlaybackState {state=3, position=0}", 13),
                                    ("Audio service", "state:started USAGE_MEDIA", 14),
                                    ("MainActivity", "Otra", 16), ("HomeKeyService", "Otro", 21),
                                    ("1.0.0", "1.0.1", 20), ("600.00", "569.99", 24),
                                    ("600.00", "570.00", 99), ("600.00", "600.00", 99),
                                    ("600.00", "630.00", 99), ("600.00", "630.01", 24)):
            script = bench.device_script("1.0.0", "pruebas", bench.QUICK, 600)
            result = subprocess.run(["bash", "-c", prelude.replace(before, after) + script],
                                    capture_output=True, text=True, timeout=5)
            self.assertEqual(result.returncode, code, (before, result.stderr))


if __name__ == "__main__":
    unittest.main()
