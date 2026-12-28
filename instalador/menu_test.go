package main

import (
	"bufio"
	"bytes"
	"maps"
	"os"
	"strings"
	"testing"
)

func TestMenuCambioDeInicio(t *testing.T) {
	d := migrationStick(t)
	old := maps.Clone(d.settings)
	change := func(input string, undo bool) {
		t.Helper()
		d.previewName = !undo
		c := console{bufio.NewScanner(strings.NewReader(input))}
		if err := c.changeHome(&run{tv: d}, d.id, d.path, "simulador", undo); err != nil {
			t.Fatal(err)
		}
		if d.previewName || d.settings["global device_name"] != old["global device_name"] {
			t.Fatal("la vista previa debe consultar una vez el nombre sin modificarlo")
		}
	}
	for _, cancel := range []string{"", "s\n", "s\nINSTALAR\n", "\nREVERTIR\n"} {
		change(cancel, false)
		if d.owner != legacyHome || d.front != legacyHome || !maps.Equal(d.settings, old) {
			t.Fatal("cancelar alteró el Inicio anterior")
		}
		if _, err := os.Stat(migrationPath(d.path)); !os.IsNotExist(err) || d.installs != 0 {
			t.Fatal("cancelar no debe iniciar la migración")
		}
	}
	change("\nMIGRAR\n", false)
	cfg := d.files[remoteDir+"config.json"]
	if d.owner != home || d.installs != 1 || !bytes.Contains(cfg, []byte("\"weather_by_ip\":false")) {
		t.Fatal("la selección por defecto debe conservar el clima apagado")
	}
	change("MIGRAR\n", true)
	if d.owner != home {
		t.Fatal("se revirtió sin confirmación")
	}
	change("REVERTIR\n", true)
	d.checkOld(old)
	change("n\nMIGRAR\n", false)
	d.checkOld(old)
	change("s\nMIGRAR\n", false)
	if d.owner != home || d.installs != 1 || !bytes.Equal(cfg, d.files[remoteDir+"config.json"]) {
		t.Fatal("reutilizar preferencias no debe reescribir el tema ni activar el clima")
	}
}

type migrationConfirmation func([]byte) (int, error)

func (read migrationConfirmation) Read(dst []byte) (int, error) {
	return read(dst)
}

func TestMenuReversionDetieneCopiaCambiada(t *testing.T) {
	for _, change := range []string{"atajos", "datos de actualización", "copia ausente"} {
		t.Run(change, func(t *testing.T) {
			d := migrationStick(t)
			if err := d.migrate(false, false); err != nil {
				t.Fatal(err)
			}
			path := migrationPath(d.path)
			if change == "datos de actualización" {
				recreated := kitMigration{ID: d.id, Phase: "activa", ThemeReady: true, Update: &updatePoint{VersionCode: 25}}
				if err := writeMigration(path, recreated, false); err != nil {
					t.Fatal(err)
				}
			}
			afterPreview, err := readKitMigration(path, d.id)
			if err != nil {
				t.Fatal(err)
			}
			settings, modes := maps.Clone(d.settings), maps.Clone(d.mode)
			location := d.location
			c := console{bufio.NewScanner(migrationConfirmation(func(dst []byte) (int, error) {
				// El primer intento de leer la confirmación ocurre después de mostrar el resumen.
				var err error
				switch change {
				case "atajos":
					afterPreview.Key = ""
					err = writeMigration(path, afterPreview, false)
				case "datos de actualización":
					afterPreview.Update.VersionCode++
					err = writeMigration(path, afterPreview, false)
				case "copia ausente":
					err = os.Remove(path)
				}
				if err != nil {
					t.Fatal(err)
				}
				return copy(dst, "REVERTIR\n"), nil
			}))}
			err = c.changeHome(&run{tv: d}, d.id, d.path, "simulador", true)
			if err == nil || !strings.Contains(err.Error(), "la copia de migración cambió") {
				t.Fatal("faltó detener la reversión y avisar del cambio", err)
			}
			if d.owner != home || d.front != home || d.location != location ||
				!maps.Equal(settings, d.settings) || !maps.Equal(modes, d.mode) {
				t.Fatal("la opción 8 modificó el Stick después del cambio de copia")
			}
			m, err := readKitMigration(path, d.id)
			if change == "copia ausente" {
				if !os.IsNotExist(err) {
					t.Fatal("la opción 8 volvió a crear la copia", err)
				}
			} else if err != nil || m.Phase != "activa" {
				t.Fatal("la opción 8 modificó la copia de reemplazo", err)
			}
		})
	}
}

func TestMenuReversionRespetaLaAplicacionAbierta(t *testing.T) {
	d := migrationStick(t)
	if err := d.migrate(false, false); err != nil {
		t.Fatal(err)
	}
	d.front = "org.example/.Settings"
	before := maps.Clone(d.settings)
	path := migrationPath(d.path)
	copyBefore, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	c := console{bufio.NewScanner(strings.NewReader("REVERTIR\n"))}
	err = c.changeHome(&run{tv: d}, d.id, d.path, "simulador", true)
	if err == nil || !strings.Contains(err.Error(), "pulsa la casita") ||
		d.front != "org.example/.Settings" || d.owner != home || !maps.Equal(before, d.settings) {
		t.Fatal("la opción 8 debía conservar la aplicación abierta", err)
	}
	copyAfter, err := os.ReadFile(path)
	if err != nil || !bytes.Equal(copyBefore, copyAfter) {
		t.Fatal("se modificó la copia antes de comprobar el Inicio", err)
	}
}
