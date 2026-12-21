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
