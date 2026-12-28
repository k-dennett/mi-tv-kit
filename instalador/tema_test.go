package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"strings"
	"testing"
)

func TestTemaValidaPerfil(t *testing.T) {
	data, err := lago.ReadFile("assets/lago/config.json")
	if err != nil {
		t.Fatal(err)
	}
	for _, weather := range []bool{false, true} {
		out, err := theme(data, weather)
		var v map[string]any
		if err != nil || json.Unmarshal(out, &v) != nil || v["weather_by_ip"] != weather {
			t.Fatal("no se respetó la preferencia del clima", err)
		}
		// Android 9 puede cerrar Inicio al interpretar un color vacío.
		color, _ := v["background_color"].(string)
		if strings.TrimSpace(color) == "" {
			t.Fatal("el tema Lago necesita un color de fondo")
		}
	}
	for _, pair := range [][2]string{{"com.disney.disneyplus", "com.disney..disneyplus"}, {"com.disney.disneyplus", "com.netflix.ninja"}, {"284:library", "284:otro"}, {"noche.jpg", "../noche.jpg"}, {"show_network_pill", "launch_actions"}} {
		if _, err := theme(bytes.Replace(data, []byte(pair[0]), []byte(pair[1]), 1), false); err == nil {
			t.Errorf("se aceptó un tema no válido con %s", pair[1])
		}
	}
}
func TestEleccionDePerfil(t *testing.T) {
	for _, mode := range []string{"1", "2", "3", ""} {
		o, err := (console{bufio.NewScanner(strings.NewReader("TV del salón\n" + mode + "\n"))}).preferences()
		if (err != nil) != (mode == "") || o.Clean != (mode == "3") || o.Weather != (mode == "3") {
			t.Fatalf("opciones inesperadas para %s", mode)
		}
	}
}

func TestFocoDeVinculacionPersonalizado(t *testing.T) {
	for input, enabled := range map[string]bool{"\n": true, "Sí\n": true, "n\n": false, "otro\n": false, "": false} {
		c := console{bufio.NewScanner(strings.NewReader("\n2\n\n" + input))}
		got, err := c.preferences()
		if err != nil || got != (options{Pairing: enabled}) {
			t.Fatalf("respuesta %q, preferencias inesperadas %+v, error %v", input, got, err)
		}
	}
}

func TestBoxSoloLectura(t *testing.T) {
	data := map[string]string{}
	for _, q := range checks {
		if q.ID != resolve && !strings.HasPrefix(q.ID, "getprop ") {
			t.Fatal("se encontró una orden no permitida")
		}
		data[q.ID] = "TV Box"
	}
	if err := diagnose(perfilRun(t, data).tv); err != nil {
		t.Fatal(err)
	}
	data[resolve] = "com.google.android.tungsten.setupwraith/.RecoveryActivity"
	if diagnose(perfilRun(t, data).tv) != errRecovery {
		t.Fatal("no detectó la pantalla de recuperación")
	}
}
