package main

import (
	"bytes"
	"encoding/base64"
	"encoding/csv"
	"errors"
	"fmt"
	"image/png"
	"math"
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

// Una consulta ADB por tanda. Los tiempos proceden del Stick y la captura se
// toma después para que la codificación de la imagen no altere la CPU medida.
const readSamples = `i=0
while [ "$i" -le 12 ]; do
  echo MUESTRA
  cat /proc/uptime
  head -1 /proc/stat
  grep -E '^(MemFree|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo
  df -k /data 2>/dev/null | tail -1
  i=$((i+1))
  if [ "$i" -le 12 ]; then sleep 5; fi
done`

const readScreen = "screencap -p | base64"

var errSample = errors.New("el Stick devolvió una medición incompleta o inconsistente")

func measureCSV(raw, phase string) ([]byte, error) {
	chunks := strings.Split(strings.ReplaceAll(raw, "\r", ""), "MUESTRA\n")
	if len(chunks) != 14 || chunks[0] != "" {
		return nil, errSample
	}
	var result bytes.Buffer
	w := csv.NewWriter(&result)
	w.Write([]string{"fase", "muestra", "segundos", "cpu_activa_pct_intervalo_previo", "ram_libre_KiB", "ram_disponible_KiB", "intercambio_usado_KiB", "almacenamiento_libre_KiB", "desde_arranque_s"})
	var startTime, lastTime float64
	var last [8]uint64
	for i, chunk := range chunks[1:] {
		lines := strings.Split(strings.TrimSpace(chunk), "\n")
		if len(lines) < 6 || len(lines) > 7 {
			return nil, errSample
		}
		uptime, cpu := strings.Fields(lines[0]), strings.Fields(lines[1])
		if len(uptime) != 2 || len(cpu) < 9 || cpu[0] != "cpu" {
			return nil, errSample
		}
		now, err := strconv.ParseFloat(uptime[0], 64)
		if err != nil || math.IsNaN(now) || math.IsInf(now, 0) || now <= lastTime {
			return nil, errSample
		}
		if i == 0 {
			startTime = now
		}
		lastTime = now
		var total, idle uint64
		for k, prev := range last {
			v, err := strconv.ParseUint(cpu[k+1], 10, 60)
			if err != nil || v < prev {
				return nil, errSample
			}
			total += v - prev
			if k == 3 || k == 4 {
				idle += v - prev
			} // idle e iowait, sin duplicar guest.
			last[k] = v
		}
		busy := ""
		if i > 0 {
			if total == 0 {
				return nil, errSample
			}
			busy = fmt.Sprintf("%.6f", 100*float64(total-idle)/float64(total))
		}
		mem := map[string]uint64{}
		for _, line := range lines[2:6] {
			fields := strings.Fields(line)
			if len(fields) != 3 || fields[2] != "kB" {
				return nil, errSample
			}
			v, err := strconv.ParseUint(fields[1], 10, 64)
			if err != nil {
				return nil, errSample
			}
			mem[fields[0]] = v
		}
		free, a := mem["MemFree:"]
		available, b := mem["MemAvailable:"]
		swap, c := mem["SwapTotal:"]
		unused, d := mem["SwapFree:"]
		if !a || !b || !c || !d || unused > swap {
			return nil, errSample
		}
		disk := ""
		if len(lines) == 7 {
			cols := strings.Fields(lines[6])
			if len(cols) >= 5 {
				if v, err := strconv.ParseUint(cols[3], 10, 64); err == nil {
					disk = strconv.FormatUint(v, 10)
				}
			}
		}
		w.Write([]string{phase, strconv.Itoa(i), fmt.Sprintf("%.2f", now-startTime), busy,
			strconv.FormatUint(free, 10), strconv.FormatUint(available, 10), strconv.FormatUint(swap-unused, 10), disk, fmt.Sprintf("%.2f", now)})
	}
	if lastTime-startTime < 59 || lastTime-startTime > 120 {
		return nil, errSample
	}
	w.Flush()
	return result.Bytes(), w.Error()
}

func measurePNG(encoded string) ([]byte, error) {
	invalid := errors.New("no se recibió una captura PNG válida del Stick")
	if len(encoded) > 48<<20 {
		return nil, invalid
	}
	data, err := base64.StdEncoding.DecodeString(strings.TrimSpace(encoded))
	if err != nil {
		return nil, invalid
	}
	cfg, err := png.DecodeConfig(bytes.NewReader(data))
	if err != nil || cfg.Width > 4096 || cfg.Height > 2160 {
		return nil, invalid
	}
	if _, err = png.Decode(bytes.NewReader(data)); err != nil {
		return nil, invalid
	}
	return data, nil
}

// El asistente solo llama a measure tras obtener permiso para guardar lo visible.
func measure(tv device, folder, phase string) error {
	want := stock
	if phase == "despues" {
		want = home
	} else if phase != "antes" {
		return errors.New("fase de medición inválida")
	}
	if err := os.MkdirAll(folder, 0700); err != nil {
		return err
	}
	base := filepath.Join(folder, phase)
	for _, ext := range []string{".png", ".csv"} {
		if _, err := os.Lstat(base + ext); !os.IsNotExist(err) {
			return errors.New("se conservan los resultados anteriores. Usa otra carpeta para esta medición")
		}
	}
	s := &run{tv: tv}
	s.idle()
	s.checkHome(want)
	raw := s.cmd(readSamples)
	s.idle()
	s.checkHome(want)
	if s.err != nil {
		return s.err
	}
	rows, err := measureCSV(raw, phase)
	if err != nil {
		return err
	}
	screen := s.cmd(readScreen)
	s.checkHome(want)
	if s.err != nil {
		return s.err
	}
	picture, err := measurePNG(screen)
	if err != nil {
		return err
	}
	write := func(path string, data []byte) error {
		f, err := os.OpenFile(path, os.O_CREATE|os.O_WRONLY|os.O_EXCL, 0600)
		if err != nil {
			return err
		}
		_, err = f.Write(data)
		if e := f.Close(); err == nil {
			err = e
		}
		if err != nil {
			os.Remove(path)
		}
		return err
	}
	if err = write(base+".csv", rows); err != nil {
		return err
	}
	if err = write(base+".png", picture); err != nil {
		os.Remove(base + ".csv")
	}
	return err
}
