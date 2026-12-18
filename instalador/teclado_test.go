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
			"current": "auto", "choices": []string{"es", "lat", "us"}, "verified": true, "shared": false,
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
			if len(parts) != 3 || parts[0] != "set" || d.sets > 0 {
				d.t.Fatalf("orden de cambio inesperada %q", args)
			}
			d.sets++
			for _, dev := range d.devices {
				if dev["token"] != parts[1] {
					continue
				}
				if !slices.Contains(dev["choices"].([]string), parts[2]) || dev["shared"] == true || dev["current"] == "custom" {
					d.t.Fatal("se intentó modificar una distribución protegida o no disponible")
				}
				if d.fault == "rechazo" {
					return `{"error":"unavailable"}`, nil
				}
				if d.fault == "sin cambio" {
					return `{"changed":false}`, nil
				}
				dev["current"], dev["token"], dev["verified"] = parts[2], strings.Repeat("c", 64), d.fault != "mapa"
				dev["choices"] = slices.DeleteFunc([]string{"es", "lat", "us", "auto"}, func(v string) bool { return v == parts[2] })
				if d.fault == "otro" {
					dev["model"] = strings.Repeat("d", 64)
				}
				if d.fault == "ausente" {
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
	for _, input := range []string{"", "\n", "0\n", "1\n", "1\nn\n", "1\n\n"} {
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
	for i, code := range []string{"lat", "es", "us", "auto"} {
		t.Run(code, func(t *testing.T) {
			d := keyboardStick(t, 2)
			if code == "auto" {
				d.devices[1]["current"] = "es"
				d.devices[1]["choices"] = []string{"lat", "us", "auto"}
			}
			if err := d.choose(fmt.Sprintf("2\n%d\ns\n", i+1)); err != nil {
				t.Fatal(err)
			}
			if d.sets != 1 || !d.reloaded || d.devices[0]["current"] != "auto" || d.devices[1]["current"] != code {
				t.Fatal("no se verificó el cambio exclusivamente en el segundo teclado")
			}
		})
	}
}

func TestKeyboardProtected(t *testing.T) {
	empty := keyboardStick(t, 0)
	if err := empty.choose("1\ns\n"); err != nil || empty.sets != 0 || !empty.checked {
		t.Fatal("sin teclado se debe salir sin cambios", err)
	}
	for _, reason := range []string{"compartido", "personalizado", "no disponible"} {
		d := keyboardStick(t, 1)
		dev := d.devices[0]
		dev["choices"] = []string{}
		switch reason {
		case "compartido":
			dev["shared"] = true
		case "personalizado":
			dev["current"], dev["verified"] = "custom", false
		case "no disponible":
			dev["choices"] = []string{"es", "us"}
		}
		_ = d.choose("1\ns\n")
		if d.sets != 0 {
			t.Fatal("cambio no autorizado", reason)
		}
	}
}

func TestKeyboardFailure(t *testing.T) {
	for _, fault := range []string{"transferencia", "integridad", "permisos", "lista", "rechazo", "sin cambio", "mapa", "otro", "ausente", "retirada"} {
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
			case "mapa", "otro", "ausente":
				if d.sets != 1 || !d.reloaded {
					t.Fatal("no se verificó la distribución aplicada")
				}
			}
		})
	}
}
