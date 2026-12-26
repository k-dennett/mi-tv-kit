package main

import (
	"bufio"
	"bytes"
	"crypto/sha256"
	"errors"
	"fmt"
	"maps"
	"os"
	"reflect"
	"strings"
	"testing"

	"mitvkit/internal/version"
)

const simulatedBase = "/data/app/" + app + "-abc123==/base.apk"

type updateSim struct {
	*stickSim
	code, updates, previews, assignments, homes int
}

func installedKit(t *testing.T) *updateSim {
	t.Helper()
	d := newStick(t)
	if err := d.install(fullProfile()); err != nil {
		t.Fatal(err)
	}
	return &updateSim{stickSim: d, code: version.Code - 1}
}

func (d *updateSim) Shell(cmd string) (string, error) {
	switch cmd {
	case start + home:
		d.previews++
	case setHome + home:
		d.assignments++
	case "input keyevent 3":
		d.homes++
	case kitNameQuery:
		if d.code == version.Code || d.fault == "mismo nombre" {
			return "  versionName=" + version.Name, nil
		}
		return "  versionName=1.0", nil
	case kitCodeQuery:
		if d.fault == "versiones" {
			return "versionCode=1\nversionCode=2", nil
		}
		return fmt.Sprintf("    versionCode=%d minSdk=26 targetSdk=34", d.code), nil
	case "pm path --user 0 " + app:
		if d.fault == "ruta" {
			return "package:/data/app/'$(test)'/base.apk", nil
		}
		return "package:" + simulatedBase, nil
	case "sha256sum " + quote(simulatedBase):
		if d.fault == "distinto" {
			return "abc " + simulatedBase, nil
		}
		return fmt.Sprintf("%x  %s", sha256.Sum256(apk), simulatedBase), nil
	}
	if d.fault == "otro modelo" && strings.HasPrefix(cmd, "getprop ro.product.model") {
		return "Otro\n28\nPI.2055 release-keys\nSIMULACION", nil
	}
	return d.stickSim.Shell(cmd)
}

func (d *updateSim) Install(string) error {
	d.t.Fatal("una actualización nunca debe intentar la instalación inicial")
	return nil
}

func (d *updateSim) Push(string, string) error {
	d.t.Fatal("una actualización no debe sobrescribir las preferencias")
	return nil
}

func (d *updateSim) Update(file string) error {
	d.t.Helper()
	data, err := os.ReadFile(file)
	if err != nil || !bytes.Equal(data, apk) || d.code >= version.Code || d.mode[app] == "" {
		d.t.Fatal("intento de actualización incorrecto")
	}
	d.updates++
	if d.fault == "firma" {
		return errors.New("INSTALL_FAILED_UPDATE_INCOMPATIBLE")
	}
	d.code = version.Code
	switch d.fault {
	case "permiso":
		d.location = false
	case "atajos":
		d.settings[services] = assistWithoutOurApps(d.settings[services])
	}
	if d.mode[app] != "3" && d.fault != "conserva casita" {
		// Android puede perder la asociación de la casita al sustituir el APK.
		d.owner, d.front = "", ""
	}
	return nil
}

func (d *updateSim) update(answer string) error {
	c := console{bufio.NewScanner(strings.NewReader(answer))}
	return c.updateKit(&run{tv: d}, d.id, d.path, "simulado")
}

func (d *updateSim) restoreOriginal() {
	d.t.Helper()
	if err := (&run{tv: d}).restore(d.saved(), d.path, false); err != nil {
		d.t.Fatal(err)
	}
}

func TestDesdeFabricaConAtajosSinLimpieza(t *testing.T) {
	// Instalación con atajos y sin permisos adicionales.
	c := console{bufio.NewScanner(strings.NewReader("TV del salón\n2\ns\n\n\n\n\n\n"))}
	o, err := c.preferences()
	if err != nil || o != (options{Name: "TV del salón", Keys: true}) {
		t.Fatal("perfil personalizado incorrecto", o, err)
	}
	d := &updateSim{stickSim: newStick(t), code: version.Code}
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(o); err != nil {
		t.Fatal(err)
	}
	if d.settings["global device_name"] != o.Name || len(d.disabled) != 1 || d.disabled[0] != original {
		t.Fatal("se esperaba solo el cambio de Inicio y el nombre elegido")
	}
	for cycle := 0; cycle < 2; cycle++ {
		if cycle == 1 {
			if err := d.update("s\nn\nn\nREACTIVAR\n"); err != nil {
				t.Fatal(err)
			}
		}
		b := d.saved()
		if !b.Complete || !b.Installed || d.front != home || d.owner != home || installedVersion(d) != version.Name ||
			d.settings[services] != settings[services]+":"+homeKey || d.settings[dreamSetting] != component+"ClockDream" ||
			d.location || len(d.erased) != 0 || d.updates != 0 || d.settings["secure screensaver_enabled"] != "1" {
			t.Fatal("falló la comprobación de Inicio, permisos, versión o datos", cycle)
		}
		d.restoreOriginal()
		d.checkRestored(modes, settings)
	}
}

func TestActualizarSoloAbreLaCasita(t *testing.T) {
	for _, tc := range []struct {
		fault  string
		assign int
	}{{"", 1}, {"conserva casita", 0}} {
		d := installedKit(t)
		d.fault = tc.fault
		if err := d.update("ACTUALIZAR\n"); err != nil {
			t.Fatal(err)
		}
		if d.previews != 0 || d.assignments != tc.assign || d.homes != 1 || d.front != home || d.owner != home {
			t.Fatal("la actualización debe volver una vez al Inicio sin crear otra tarea")
		}
	}
}

func TestUpdateKitOfertaTeclado(t *testing.T) {
	for _, tc := range []struct {
		name, input                   string
		latest, restore, cancel, fail bool
	}{
		{name: "ya al día", latest: true},
		{name: "actualizar", input: "ACTUALIZAR\n"},
		{name: "reactivar", input: "n\nn\nn\nREACTIVAR\n", latest: true, restore: true},
		{name: "cancelar actualización", input: "\n", cancel: true},
		{name: "cancelar reactivación", input: "n\nn\nn\n\n", restore: true, cancel: true},
		{name: "firma rechazada", input: "ACTUALIZAR\n", fail: true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			d := installedKit(t)
			if tc.latest {
				d.code = version.Code
			}
			if tc.restore {
				d.restoreOriginal()
			}
			if tc.fail {
				d.fault = "firma"
			}
			// Solo un resultado correcto debe consumir la respuesta a la oferta.
			c := console{bufio.NewScanner(strings.NewReader(tc.input + "n\nfin\n"))}
			err := c.updateKit(&run{tv: d}, d.id, d.path, "simulado")
			want := "fin"
			if tc.cancel || tc.fail {
				want = "n"
			}
			if (err != nil) != tc.fail || !c.input.Scan() || c.input.Text() != want {
				t.Fatal("la oferta del teclado no corresponde al resultado de la actualización", err)
			}
		})
	}
}

func TestUpdateKitConservaPreferencias(t *testing.T) {
	d := installedKit(t)
	d.settings["global device_name"] = "Nombre nuevo"
	b := d.saved()
	settings, modes := maps.Clone(d.settings), maps.Clone(d.mode)
	disabled, erased := len(d.disabled), len(d.erased)
	if err := d.update("\n"); err != nil || d.updates != 0 {
		t.Fatal("se ignoró la cancelación", err)
	}
	for i := 0; i < 2; i++ {
		if err := d.update("ACTUALIZAR"); err != nil {
			t.Fatal(err)
		}
		if d.code != version.Code || d.updates != 1 || !reflect.DeepEqual(d.saved(), b) ||
			!maps.Equal(d.settings, settings) || !maps.Equal(d.mode, modes) || d.owner != home || d.front != home ||
			!d.location || d.primeMode != "speed" || len(d.disabled) != disabled || len(d.erased) != erased {
			t.Fatal("cambió la copia, el perfil, las apps o la casita al actualizar")
		}
	}
	d.restoreOriginal()
	if d.front != stock || d.location || d.settings["global device_name"] != "Nombre nuevo" {
		t.Fatal("se perdió la recuperación tras actualizar")
	}
}

func TestActualizarRevisionConElMismoNombre(t *testing.T) {
	d := installedKit(t)
	d.fault = "mismo nombre"
	before := d.saved()
	if installedVersion(d) != version.Name || d.code >= version.Code {
		t.Fatal("la prueba requiere una revisión anterior con el mismo nombre")
	}
	if err := d.update("\n"); err != nil || d.updates != 0 {
		t.Fatal("se ignoró la cancelación", err)
	}
	if err := d.update("ACTUALIZAR\n"); err != nil {
		t.Fatal(err)
	}
	if err := d.update("\n"); err != nil || d.code != version.Code || d.updates != 1 ||
		!reflect.DeepEqual(d.saved(), before) || d.front != home || d.owner != home {
		t.Fatal("se esperaba una sola actualización con la copia y el Inicio intactos", err)
	}
}

func TestUpdateKitReactivar(t *testing.T) {
	for _, old := range []bool{false, true} {
		t.Run(fmt.Sprint("actualizar=", old), func(t *testing.T) {
			d := installedKit(t)
			if !old {
				d.code = version.Code
			}
			d.restoreOriginal()
			d.settings["system screen_off_timeout"] = "720000"
			modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
			disabled, erased := len(d.disabled), len(d.erased)
			if err := d.update("s\ns\ns\nREACTIVAR"); err != nil {
				t.Fatal(err)
			}
			b := d.saved()
			if !b.Installed || !b.Complete || b.Packages[original] == "" || len(b.Packages) != 1 ||
				d.owner != home || d.front != home || d.code != version.Code || old != (d.updates == 1) ||
				d.mode[original] == "3" || !d.location || d.settings[services] != settings[services]+":"+homeKey+":"+pairing ||
				len(d.disabled) != disabled || len(d.erased) != erased || d.primeMode != "speed-profile" {
				t.Fatal("reactivación incompleta o se repitió la limpieza")
			}
			for i := 0; i < 2; i++ {
				d.code = version.Code - 1
				if err := d.update("ACTUALIZAR"); err != nil || !reflect.DeepEqual(b, d.saved()) {
					t.Fatal("no se pudo volver a actualizar con la nueva copia", err)
				}
			}
			d.restoreOriginal()
			d.checkRestored(modes, settings)
		})
	}
}

func TestUpdateKitReactivacionSinUbicacion(t *testing.T) {
	d := installedKit(t)
	d.restoreOriginal()
	d.location = true
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	err := d.update("\n\n\nREACTIVAR")
	if err == nil || !strings.Contains(err.Error(), "ubicación") || d.updates != 0 ||
		d.owner != stock || !d.location || !maps.Equal(modes, d.mode) || !maps.Equal(settings, d.settings) {
		t.Fatal("no se respetó la decisión de no mostrar el nombre de red", err)
	}
}

func TestUpdateKitReactivarConPrioridadDelInicioDeFabrica(t *testing.T) {
	d := installedKit(t)
	d.code = version.Code
	d.restoreOriginal()
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	disabled, erased := len(d.disabled), len(d.erased)
	d.fault = "prioridad de fábrica"
	if err := d.update("s\n\n\nREACTIVAR"); err != nil {
		t.Fatal(err)
	}
	b := d.saved()
	if !b.Complete || !b.Touched[original] || d.owner != home || d.front != home ||
		d.mode[original] != "3" || len(d.disabled) != disabled+1 || d.disabled[disabled] != original ||
		len(d.erased) != erased || d.updates != 0 {
		t.Fatal("reactivación incompleta o cambios ajenos al Inicio")
	}
	d.restoreOriginal()
	d.checkRestored(modes, settings)
}

func TestUpdateKitFalloReactivacion(t *testing.T) {
	d := installedKit(t)
	d.restoreOriginal()
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	d.fault = "firma"
	if err := d.update("s\ns\ns\nREACTIVAR"); err == nil || !strings.Contains(err.Error(), "firma") {
		t.Fatal("permitió otra firma", err)
	}
	d.checkRestored(modes, settings)
	d.fault = "launcher"
	if err := d.update("s\ns\ns\nREACTIVAR"); err == nil {
		t.Fatal("ignoró el fallo de Inicio")
	}
	d.checkRestored(modes, settings)
	d.fault = ""
	if err := d.update("\n\n\nREACTIVAR"); err != nil || d.owner != home || d.location || d.settings[services] != settings[services] {
		t.Fatal("no se pudo reintentar sin permisos opcionales", err)
	}
}

func TestUpdateKitProtecciones(t *testing.T) {
	for _, fault := range []string{"versiones", "descenso", "distinto", "ruta", "otro modelo", "firma", "falta copia", "otro Stick", "copia parcial", "otra app", "recuperación"} {
		t.Run(fault, func(t *testing.T) {
			d := installedKit(t)
			d.fault = fault
			switch fault {
			case "descenso":
				d.code = version.Code + 1
			case "distinto", "ruta":
				d.code = version.Code
			case "falta copia":
				if err := os.Remove(d.path); err != nil {
					t.Fatal(err)
				}
			case "otro Stick", "copia parcial":
				b := d.saved()
				if fault == "otro Stick" {
					b.ID = strings.Repeat("a", 64)
				} else {
					b.Complete = false
				}
				if err := save(d.path, b); err != nil {
					t.Fatal(err)
				}
			case "otra app":
				d.front = "otra/.MainActivity"
			case "recuperación":
				d.front = recoveryExample
			}
			modes, settings, code := maps.Clone(d.mode), maps.Clone(d.settings), d.code
			if err := d.update("ACTUALIZAR"); err == nil || fault == "falta copia" && !strings.Contains(err.Error(), "copia") {
				t.Fatal("no detectó el bloqueo", err)
			}
			if (d.updates != 0 && fault != "firma") || d.code != code || !maps.Equal(d.mode, modes) || !maps.Equal(d.settings, settings) {
				t.Fatal("se modificó una instalación protegida")
			}
		})
	}
}

func TestUpdateKitMigrado(t *testing.T) {
	for _, phase := range []string{"activa", "pendiente", "revertida"} {
		t.Run(phase, func(t *testing.T) {
			d := installedKit(t)
			if err := os.Remove(d.path); err != nil {
				t.Fatal(err)
			}
			d.mode[legacyApp] = "1"
			m := kitMigration{ID: d.id, Phase: phase, ThemeReady: true}
			path := migrationPath(d.path)
			if err := writeMigration(path, m, true); err != nil {
				t.Fatal(err)
			}
			err := d.update("ACTUALIZAR")
			if (err == nil) != (phase == "activa") || (d.updates == 1) != (phase == "activa") {
				t.Fatal("se confundió el estado de la migración", err)
			}
			if after, err := readKitMigration(path, d.id); err != nil || m != after || d.mode[legacyApp] != "1" {
				t.Fatal("se perdió la ruta de vuelta al Inicio anterior", err)
			}
		})
	}
}

func TestUpdateKitRestauraciones(t *testing.T) {
	d := installedKit(t)
	b := d.saved()
	d.restoreOriginal()
	pending := d.path + ".20990101-120000.123456789.restaurada"
	b.Complete = false
	if err := save(pending, b); err != nil {
		t.Fatal(err)
	}
	if err := checkKitBackup(d.path, d.id, true); err != nil {
		t.Fatal("se perdió la copia anterior tras una reactivación interrumpida", err)
	}
	b.ID = strings.Repeat("b", 64)
	b.Complete = true
	if err := save(pending, b); err != nil {
		t.Fatal(err)
	}
	if err := d.update("s\ns\ns\nREACTIVAR"); err == nil || d.updates != 0 || d.mode[app] != "3" || d.owner != stock {
		t.Fatal("se usó una copia de otro equipo", err)
	}
}

func TestUpdateKitVerificaPermisos(t *testing.T) {
	for _, fault := range []string{"atajos", "permiso"} {
		t.Run(fault, func(t *testing.T) {
			d := installedKit(t)
			b := d.saved()
			d.fault = fault
			err := d.update("ACTUALIZAR")
			if err == nil || !strings.Contains(err.Error(), "permisos") || !reflect.DeepEqual(d.saved(), b) {
				t.Fatal("no se informó del cambio de permisos o se perdió la copia", err)
			}
		})
	}
}
