package main

import (
	"bufio"
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"fmt"
	"maps"
	"os"
	"regexp"
	"slices"
	"strings"
	"testing"
)

// Solo simula los mensajes entre el asistente y TecladoKit. Nunca ejecuta
// instrucciones del Stick ni registra pulsaciones del teclado.
type keyboardSim struct {
	*stickSim
	devices           []map[string]any
	jar, local        string
	checked, reloaded bool
	sets, lists       int
}

func keyboardStick(t *testing.T, n int) *keyboardSim {
	d := &keyboardSim{stickSim: newStick(t), devices: make([]map[string]any, n)}
	d.id = (&run{tv: d}).identify()
	for i := range d.devices {
		d.devices[i] = map[string]any{
			"name": "Teclado", "model": fmt.Sprintf("%064x", i+1), "token": fmt.Sprintf("%064x", i+10),
			"current": "auto", "enabled": []string{}, "choices": []string{"es", "lat", "us", "intl"},
			"verified": true, "shared": false,
		}
	}
	return d
}

func (d *keyboardSim) Install(string) error {
	d.t.Fatal("la configuración del teclado no debe instalar aplicaciones")
	return nil
}

func (d *keyboardSim) Push(local, remote string) error {
	if d.jar != "" || !regexp.MustCompile(`^/data/local/tmp/mitvkit-teclado-[a-zA-Z0-9_-]+\.jar$`).MatchString(remote) {
		d.t.Fatal("ruta temporal inesperada", remote)
	}
	data, err := os.ReadFile(local)
	if err != nil || !bytes.HasPrefix(data, []byte("PK")) || !bytes.Equal(data, keyboardJar) {
		d.t.Fatal("falta la utilidad de teclado", err)
	}
	d.jar, d.local, d.files[remote] = remote, local, data
	if d.fault == "transferencia" {
		return errors.New("transferencia incompleta")
	}
	return nil
}

func (d *keyboardSim) Shell(cmd string) (string, error) {
	if d.jar != "" {
		switch cmd {
		case "chmod 400 " + d.jar + " && sha256sum " + d.jar:
			d.checked = d.fault != "integridad"
			if !d.checked {
				return strings.Repeat("0", 64) + "  " + d.jar, nil
			}
			return fmt.Sprintf("%x  %s", sha256.Sum256(d.files[d.jar]), d.jar), nil
		case "rm -f " + d.jar:
			delete(d.files, d.jar)
			if d.fault == "retirada" {
				return "", errors.New("confirmación de retirada perdida")
			}
			return "", nil
		}
		if args, ok := strings.CutPrefix(cmd, "CLASSPATH="+d.jar+" app_process /system/bin TecladoKit "); ok {
			if !d.checked || d.files[d.jar] == nil {
				d.t.Fatal("ejecución sin comprobar el archivo temporal")
			}
			if args == "list" {
				d.lists++
				if d.fault == "dormido" && d.lists == 1 {
					return `{"devices":[]}`, nil
				}
				if d.fault == "permisos" {
					return `{"error":"unavailable"}`, nil
				}
				if d.fault == "lista" {
					return `{"devices":[`, nil
				}
				if d.sets > 0 {
					d.reloaded = true
				}
				raw, err := json.Marshal(map[string]any{"devices": d.devices})
				return string(raw), err
			}
			parts := strings.Fields(args)
			if len(parts) != 3 || (parts[0] != "set" && parts[0] != "trio") || d.sets > 0 {
				d.t.Fatalf("orden de cambio inesperada %q", args)
			}
			d.sets++
			for _, dev := range d.devices {
				if dev["token"] != parts[1] {
					continue
				}
				available := dev["choices"].([]string)
				if len(available) == 0 || dev["shared"] == true || dev["current"] == "custom" {
					d.t.Fatal("se intentó modificar una distribución protegida o no disponible")
				}
				enabled := []string{parts[2]}
				if parts[0] == "trio" {
					// Android puede devolver las distribuciones en otro orden que el menú.
					enabled = []string{"intl", "es", "lat"}
					if !slices.Contains(enabled, parts[2]) {
						d.t.Fatal("la selección inicial debe pertenecer a las tres distribuciones")
					}
				} else if parts[2] == "auto" {
					enabled = []string{}
				}
				for _, layout := range enabled {
					if !slices.Contains(available, layout) {
						d.t.Fatal("se intentó activar una distribución que Android no ofrece", layout)
					}
				}
				switch d.fault {
				case "rechazo":
					return `{"error":"unavailable"}`, nil
				case "sin cambio":
					return `{"changed":false}`, nil
				case "restored", "restore_failed":
					return fmt.Sprintf(`{"error":%q}`, d.fault), nil
				}
				dev["current"], dev["token"], dev["verified"] = parts[2], strings.Repeat("c", 64), d.fault != "mapa"
				dev["enabled"] = enabled
				switch d.fault {
				case "parcial":
					dev["enabled"] = []string{"es", "lat"}
				case "inglés estándar":
					dev["enabled"] = []string{"us", "es", "lat"}
				case "duplicado":
					dev["enabled"] = []string{"lat", "es", "lat"}
				case "adicional":
					dev["enabled"] = []string{"intl", "es", "lat", "us"}
				case "otra activa":
					dev["current"] = "es"
				case "otro":
					dev["model"] = strings.Repeat("d", 64)
				case "ausente":
					d.devices = d.devices[:0]
				}
				return `{"changed":true}`, nil
			}
			d.t.Fatal("el cambio no corresponde al teclado seleccionado")
		}
	}
	return d.stickSim.Shell(cmd)
}

func (d *keyboardSim) choose(input string) error {
	d.t.Helper()
	settings, modes := maps.Clone(d.settings), maps.Clone(d.mode)
	c := console{bufio.NewScanner(strings.NewReader(input))}
	err := c.keyboard(&run{tv: d}, d.id)
	if !maps.Equal(settings, d.settings) || !maps.Equal(modes, d.mode) || len(d.erased) > 0 || d.location || d.front != stock || d.owner != stock {
		d.t.Fatal("la opción de teclado modificó otros ajustes o aplicaciones")
	}
	if len(d.files) > 0 {
		d.t.Fatal("quedó una utilidad temporal en el Stick")
	}
	if d.local != "" {
		if _, e := os.Stat(d.local); !os.IsNotExist(e) {
			d.t.Fatal("quedó una utilidad temporal en el equipo")
		}
	}
	return err
}

func TestKeyboardConsent(t *testing.T) {
	for _, input := range []string{"", "\n", "0\n", "1\n", "1\nn\n", "1\n\n", "5\n\n", "5\n2\nn\n"} {
		d := keyboardStick(t, 1)
		if err := d.choose(input); err != nil || d.sets != 0 || d.devices[0]["current"] != "auto" {
			t.Fatalf("se debía conservar el mapa al cancelar %q, %v", input, err)
		}
	}
}

func TestKeyboardOffer(t *testing.T) {
	for _, tc := range []struct {
		name  string
		count int
		input string
		check bool
		sets  int
	}{
		{"sin teclado y omitir", 0, "\n", false, 0},
		{"sin teclado y consultar", 0, "s\nn\n", true, 0},
		{"cancelar", 1, "\n1\ns\n", false, 0},
		{"omitir con n", 1, "n\n", false, 0},
		{"solo consultar", 1, "s\n\n", true, 0},
		{"confirmar", 1, "sí\n1\ns\n", true, 1},
	} {
		t.Run(tc.name, func(t *testing.T) {
			d := keyboardStick(t, tc.count)
			c := console{bufio.NewScanner(strings.NewReader(tc.input))}
			c.offerKeyboard(&run{tv: d}, d.id)
			if (d.jar != "") != tc.check || d.checked != tc.check || d.sets != tc.sets || len(d.files) > 0 {
				t.Fatal("la oferta opcional no respetó las dos confirmaciones")
			}
		})
	}
}

func TestKeyboardWakeAndRetry(t *testing.T) {
	for _, tc := range []struct {
		name, input, want string
		lists             int
	}{
		{"omitir", "\n", "auto", 1},
		{"consultar", "s\n\n", "auto", 2},
		{"no confirmar", "s\n1\nn\n", "auto", 2},
		{"aplicar Latinoamérica", "s\n1\ns\n", "lat", 3},
		{"aplicar España", "s\n2\ns\n", "es", 3},
		{"aplicar EE. UU. internacional", "s\n3\ns\n", "intl", 3},
	} {
		t.Run(tc.name, func(t *testing.T) {
			d := keyboardStick(t, 1)
			d.fault = "dormido"
			if err := d.choose(tc.input); err != nil || d.lists != tc.lists || d.devices[0]["current"] != tc.want {
				t.Fatalf("distribución %v tras %d lecturas, error %v", d.devices[0]["current"], d.lists, err)
			}
		})
	}
}

func TestKeyboardIdentity(t *testing.T) {
	for _, fail := range []string{"Stick", "modelo", "token"} {
		t.Run(fail, func(t *testing.T) {
			d := keyboardStick(t, 1)
			switch fail {
			case "Stick":
				d.id = strings.Repeat("f", 64)
			case "modelo":
				d.devices[0]["model"] = ""
			case "token":
				d.devices[0]["token"] = "token con espacios"
			}
			if err := d.choose("1\ns\n"); err == nil || d.sets != 0 || fail == "Stick" && d.jar != "" {
				t.Fatal("no se confirmó la identidad del Stick o del teclado")
			}
		})
	}
}

func TestKeyboardSelection(t *testing.T) {
	for i, code := range []string{"lat", "es", "intl", "auto"} {
		t.Run(code, func(t *testing.T) {
			d := keyboardStick(t, 2)
			want := []string{"intl", "es", "lat"}
			if code == "auto" {
				d.devices[1]["current"] = "es"
				d.devices[1]["enabled"] = []string{"es"}
				want = []string{}
			}
			if err := d.choose(fmt.Sprintf("2\n%d\ns\n", i+1)); err != nil {
				t.Fatal(err)
			}
			if d.sets != 1 || !d.reloaded || d.devices[0]["current"] != "auto" || d.devices[1]["current"] != code ||
				!slices.Equal(d.devices[1]["enabled"].([]string), want) {
				t.Fatal("no se verificó el cambio exclusivamente en el segundo teclado")
			}
		})
	}
}

func TestKeyboardExistingLayout(t *testing.T) {
	trio := []string{"intl", "es", "lat"}
	for _, tc := range []struct {
		name, current string
		initial       []string
		input, want   string
		enabled       []string
		sets          int
	}{
		{"añadir dos y conservar España", "es", []string{"es"}, "2\ns\n", "es", trio, 1},
		{"reemplazar inglés estándar", "us", []string{"us"}, "3\ns\n", "intl", trio, 1},
		{"conservar al pulsar Intro", "es", trio, "\n", "es", trio, 0},
		{"ya configurado", "es", trio, "2\ns\n", "es", trio, 0},
		{"cambiar solo la activa", "es", trio, "1\ns\n", "lat", trio, 1},
		{"rechazar cambio de activa", "es", trio, "3\nn\n", "es", trio, 0},
		{"cancelar restauración", "es", trio, "4\n\n", "es", trio, 0},
		{"predeterminada de Android", "es", trio, "4\ns\n", "auto", []string{}, 1},
		{"solo Latinoamérica", "es", trio, "5\n1\ns\n", "lat", []string{"lat"}, 1},
		{"solo España", "es", trio, "5\n2\ns\n", "es", []string{"es"}, 1},
		{"solo internacional", "es", trio, "5\n3\ns\n", "intl", []string{"intl"}, 1},
		{"solo inglés estándar", "es", trio, "5\n4\ns\n", "us", []string{"us"}, 1},
	} {
		t.Run(tc.name, func(t *testing.T) {
			d := keyboardStick(t, 1)
			dev := d.devices[0]
			dev["current"], dev["enabled"] = tc.current, tc.initial
			if err := d.choose(tc.input); err != nil {
				t.Fatal(err)
			}
			if d.sets != tc.sets || dev["current"] != tc.want || !slices.Equal(dev["enabled"].([]string), tc.enabled) {
				t.Fatalf("cambios %d, activa %v, habilitadas %v", d.sets, dev["current"], dev["enabled"])
			}
		})
	}
}

func TestKeyboardProtected(t *testing.T) {
	empty := keyboardStick(t, 0)
	if err := empty.choose("1\ns\n"); err != nil || empty.sets != 0 || !empty.checked {
		t.Fatal("sin teclado se debe salir sin cambios", err)
	}
	for _, reason := range []string{"compartido", "personalizado", "otros idiomas", "otro trío", "no disponible", "sin internacional", "sin lista"} {
		d := keyboardStick(t, 1)
		dev := d.devices[0]
		dev["choices"] = []string{}
		switch reason {
		case "compartido":
			dev["shared"] = true
		case "personalizado":
			dev["current"], dev["enabled"], dev["verified"] = "custom", []string{"custom"}, false
		case "otros idiomas":
			dev["current"], dev["enabled"] = "es", []string{"es", "lat"}
		case "otro trío":
			dev["current"], dev["enabled"] = "es", []string{"es", "us", "lat"}
		case "no disponible":
			dev["choices"] = []string{"es", "us"}
		case "sin internacional":
			dev["choices"] = []string{"es", "lat", "us"}
		case "sin lista":
			delete(dev, "enabled")
			dev["choices"] = []string{"es", "lat", "us", "intl"}
		}
		_ = d.choose("1\ns\n")
		if d.sets != 0 {
			t.Fatal("cambio no autorizado", reason)
		}
	}
}

func TestKeyboardFailure(t *testing.T) {
	for _, fault := range []string{"transferencia", "integridad", "permisos", "lista", "rechazo", "sin cambio", "restored", "restore_failed", "mapa",
		"parcial", "inglés estándar", "duplicado", "adicional", "otra activa", "otro", "ausente", "retirada"} {
		t.Run(fault, func(t *testing.T) {
			d := keyboardStick(t, 1)
			d.fault = fault
			if err := d.choose("1\ns\n"); err == nil {
				t.Fatal("se dio por bueno un cambio no verificado")
			}
			switch fault {
			case "transferencia", "integridad", "permisos", "lista":
				if d.sets != 0 {
					t.Fatal("se intentó cambiar un teclado sin una consulta válida")
				}
			case "rechazo", "sin cambio", "restored", "restore_failed":
				if d.sets != 1 {
					t.Fatal("el asistente debía informar del error sin repetir el cambio")
				}
			case "mapa", "parcial", "inglés estándar", "duplicado", "adicional", "otra activa", "otro", "ausente":
				if d.sets != 1 || !d.reloaded {
					t.Fatal("no se verificó la distribución aplicada")
				}
			}
		})
	}
}
