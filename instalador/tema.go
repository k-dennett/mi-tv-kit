package main

import (
	"encoding/json"
	"fmt"
	"regexp"
	"strings"
)

// The bundled theme is a fixed profile, not a source of shell arguments.
func theme(data []byte, weather bool) ([]byte, error) {
	var cfg map[string]any
	var profile struct {
		Dock   []string            `json:"dock_apps"`
		Hidden []string            `json:"hidden_apps"`
		Keys   []string            `json:"app_keys"`
		Moods  map[string][]string `json:"wallpaper_moods"`
	}
	if err := json.Unmarshal(data, &profile); err != nil {
		return nil, err
	}
	if len(profile.Dock) != 6 || len(profile.Keys) != 1 || profile.Keys[0] != "284:library" {
		return nil, fmt.Errorf("tema incompatible con los accesos de este perfil")
	}
	valid := regexp.MustCompile("^[A-Za-z][a-zA-Z0-9_]*(?:[.][A-Za-z][a-zA-Z0-9_]*)+$")
	seen := map[string]bool{}
	for _, p := range append(profile.Dock, profile.Hidden...) {
		if !valid.MatchString(p) || seen[p] {
			return nil, fmt.Errorf("paquete inválido o duplicado en el tema")
		}
		seen[p] = true
	}
	moods := map[string]string{"morning": "amanecer.jpg", "daylight": "dia.jpg", "evening": "atardecer.jpg", "night": "noche.jpg"}
	if len(profile.Moods) != len(moods) {
		return nil, fmt.Errorf("el paisaje necesita cuatro fases")
	}
	for m, name := range moods {
		a := profile.Moods[m]
		if len(a) != 1 || a[0] != name {
			return nil, fmt.Errorf("falta la imagen de la fase %s", m)
		}
	}
	if err := json.Unmarshal(data, &cfg); err != nil {
		return nil, err
	}
	for _, k := range []string{"launch_actions", "locale", "race_calendar", "settings_key_keycodes", "input_key_keycodes"} {
		if _, ok := cfg[k]; ok {
			return nil, fmt.Errorf("opción no admitida en el perfil de Xiaomi · %s", strings.ReplaceAll(k, "_", " "))
		}
	}
	cfg["weather_by_ip"] = weather
	return json.Marshal(cfg)
}
