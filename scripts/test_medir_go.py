import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

import medir_go as bench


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
            bench.analyse("VERSION 0.3.3\nFIN\n", "0.3.4")

    def test_private_and_shared_memory_and_per_scenario_cpu(self):
        chunks = []
        for name, i in bench.EXPECTED:
            first = ("1.00 2.00\nUptime: 100 Realtime: 1000\n" + "0," * 13 + "350000000,0,\n"
                     if name in ("LIB", "CTRL") else "")
            chunks.append(f"{name} {i}\n{first}{10+i}.00 200.00\ncpu  {5+i} 1 2 3 4 5 6 7 8 9\n"
                          f"MemAvailable: 1000 kB\nSwapTotal: 2\nSwapFree: 1\n{2+i} 5\n"
                          "   .apk mmap 10 1 2 0\n Java Heap: 12\n Native Heap: 15\n"
                          "  TOTAL   100 35 15 2\n TOTAL:   100   TOTAL SWAP PSS: 2\n"
                          " Views:  8    ViewRootImpl: 1\n AppContexts:  3    Activities: 1\n")
        result = list(bench.samples("".join(chunks)))
        self.assertEqual(len(result), 64)
        self.assertEqual(result[0]["privada_kib"], 50)
        self.assertEqual(result[0]["compartida_proporcional_kib"], 50)
        self.assertEqual(result[0]["intercambio_kib"], 2)
        self.assertEqual(result[0]["apk_pss_kib"], 10)
        self.assertEqual(result[0]["apk_privada_kib"], 3)
        self.assertEqual(result[0]["java_kib"], 12)
        self.assertEqual(result[0]["nativa_kib"], 15)
        self.assertEqual(result[0]["raices_de_ventana"], 1)
        self.assertEqual(result[14]["primer_fotograma_ms"], 250)
        self.assertEqual(result[-1]["cpu_proceso_ticks"], 10)
        self.assertEqual(result[-1]["cpu_total_ticks"], 10)
        self.assertEqual(result[-1]["segundos"], "10.00")

    def test_a_nearby_tick_is_not_the_first_or_last_animation_frame(self):
        fade = [1_080_000_000 + i * 16_666_667 for i in range(60)]
        tick = fade[-1] + 60_000_000
        stamps = [0, 1_000_000_000, *fade, tick, tick + 1_000_000_000]
        self.assertEqual(bench.bursts(stamps), [fade])
        # No second-long cadence before the gap. Preserve a real slow start.
        self.assertEqual(bench.bursts(stamps[1:]), [[1_000_000_000, *fade]])

    def test_presentations_ignore_startup_duplicates_and_unfinished_buffers(self):
        # Each dump overlaps with the previous one. Five bursts follow the initial one.
        data, previous = [], ""
        for n in range(11):
            start = (10 + 30 * n) * 10**9
            times = [start, start + 50_000_000] if n % 2 == 0 else [start]
            if len(times) == 2:
                times.extend(times[1] + 16_666_667 * i for i in range(1, 11))
            rows = "".join(f"{start - 60_000_000 + j * 16_666_667} {t} {t-1}\n"
                           for j, t in enumerate(times))
            data.append("SF\n16666667\n" + previous + rows + "3 9223372036854775807 2\nEND_SF\n")
            if n:
                data.extend(f"FRAME {t} {t + 20_000_000}\n" for t in times)
            previous = rows
        results = list(bench.moves("".join(data)))
        self.assertEqual(len(results), 5)
        for burst in results:
            self.assertEqual(burst["primer_intervalo_ms"], 50)
            self.assertEqual(burst["presentados"], 12)
            self.assertEqual(burst["mediana_hasta_finalizar_ms"], 20)
            self.assertEqual(burst["intervalos_mayores_25_ms"], 1)
            self.assertEqual(burst["refrescos_adicionales"], 2)
        with self.assertRaises(ValueError):
            list(bench.moves("".join(data).rsplit("SF\n16666667", 1)[0]))

    def test_save_does_not_overwrite_an_earlier_run(self):
        with TemporaryDirectory() as directory:
            data = {"movimientos": [{"movimiento": 1}]}
            bench.save(data, Path(directory), "0.3.3", 1)
            with self.assertRaises(FileExistsError):
                bench.save(data, Path(directory), "0.3.4", 1)


if __name__ == "__main__":
    unittest.main()
