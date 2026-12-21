package main

import (
	"bytes"
	"encoding/base64"
	"encoding/csv"
	"fmt"
	"image"
	"image/png"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
)

func testSamples() string {
	var s strings.Builder
	for i := 1; i <= 13; i++ {
		fmt.Fprintf(&s, "MUESTRA\n%d.00 0\ncpu %d 0 0 %d %d 0 0 0 %d 0\n", i*5, i*10, i*75, i*15, i*5)
		s.WriteString("MemFree: 100 kB\nMemAvailable: 220 kB\nSwapTotal: 300 kB\nSwapFree: 280 kB\n/dev/block 9000 1000 8000 11% /data\n")
	}
	return s.String()
}

func TestMeasureCSV(t *testing.T) {
	raw := testSamples()
	out, err := measureCSV(strings.ReplaceAll(raw, "\n", "\r\n"), "antes")
	if err != nil {
		t.Fatal(err)
	}
	rows, err := csv.NewReader(bytes.NewReader(out)).ReadAll()
	if err != nil || len(rows) != 14 || rows[1][3] != "" ||
		rows[0][8] != "desde_arranque_s" || rows[1][8] != "5.00" || strings.Join(rows[13], ",") != "antes,12,60.00,10.000000,100,220,20,8000,65.00" {
		t.Fatal(err, rows)
	}
	for _, bad := range []string{"", raw[1:], strings.Replace(raw, "MemAvailable", "MemFree", 1),
		strings.Replace(raw, "SwapFree: 280", "SwapFree: 301", 1), strings.Replace(raw, "cpu 20", "cpu 9", 1),
		strings.Replace(raw, "10.00", "NaN", 1), strings.Replace(raw, "65.00", "61.00", 1)} {
		if _, err := measureCSV(bad, "despues"); err == nil {
			t.Fatal("se aceptó una tanda inválida")
		}
	}
}

type screenTestTV struct {
	screen, front string
	reads         int
	leave         bool
}

func (*screenTestTV) Install(string) error      { panic("instalación inesperada") }
func (*screenTestTV) Push(string, string) error { panic("envío inesperado") }
func (tv *screenTestTV) Shell(cmd string) (string, error) {
	switch {
	case cmd == resolve:
		return tv.front, nil
	case cmd == focus:
		return "mResumedActivity " + tv.front + " t1", nil
	case strings.HasPrefix(cmd, "dumpsys media_session"):
		return "Media Session Service", nil
	case strings.HasPrefix(cmd, "dumpsys audio"):
		return "", nil
	case strings.HasPrefix(cmd, "dumpsys power"):
		return "mWakefulness=Awake", nil
	case cmd == readSamples:
		if tv.leave {
			tv.front = "otro"
		}
		return testSamples(), nil
	case cmd == readScreen:
		tv.reads++
		return tv.screen, nil
	}
	return "", fmt.Errorf("orden no prevista %q", cmd)
}

func TestMeasurePrivate(t *testing.T) {
	var data bytes.Buffer
	if err := png.Encode(&data, image.NewRGBA(image.Rect(0, 0, 32, 18))); err != nil {
		t.Fatal(err)
	}
	encoded := base64.StdEncoding.EncodeToString(data.Bytes())
	for _, bad := range []string{"!!", "QUJD", encoded[:len(encoded)-8]} {
		if _, err := measurePNG(bad); err == nil {
			t.Fatal("se aceptó una imagen inválida")
		}
	}
	dir := filepath.Join(t.TempDir(), "privado")
	tv := &screenTestTV{front: stock, screen: encoded[:12] + "\r\n" + encoded[12:]}
	if measure(tv, dir, "../antes") == nil {
		t.Fatal("fase no permitida")
	}
	if err := measure(tv, dir, "antes"); err != nil {
		t.Fatal(err)
	}
	b, err := os.ReadFile(filepath.Join(dir, "antes.png"))
	if err != nil || !bytes.Equal(b, data.Bytes()) {
		t.Fatal("la captura cambió")
	}
	for _, name := range []string{"", "antes.png", "antes.csv"} {
		fi, err := os.Stat(filepath.Join(dir, name))
		if err != nil || runtime.GOOS != "windows" && fi.Mode().Perm()&0077 != 0 {
			t.Fatal(name, err)
		}
	}
	if measure(tv, dir, "antes") == nil {
		t.Fatal("se reemplazó una medición")
	}
	tv.front, tv.leave = home, true
	if measure(tv, dir, "despues") == nil || tv.reads != 1 {
		t.Fatal("se capturó otra aplicación")
	}
	files, err := os.ReadDir(dir)
	if err != nil || len(files) != 2 {
		t.Fatal("se dejó una captura parcial")
	}
	tv.front, tv.leave = home, false
	if err := measure(tv, dir, "despues"); err != nil {
		t.Fatal(err)
	}
}
