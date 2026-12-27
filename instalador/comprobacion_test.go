package main

import (
	"maps"
	"os"
	"strings"
	"testing"

	"mitvkit/internal/version"
)

func TestVistaPreviaDelStick(t *testing.T) {
	if targetName("  TV de viaje · Ñ\n") != "TV de viaje · Ñ" || targetName("null") != "Mi TV Stick" {
		t.Fatal("nombre incorrecto")
	}
	if strings.ContainsAny(targetName("\x1b[2J\nTV\r\x00\u202e"), "\x1b\n\r\x00\u202e") ||
		len([]rune(targetName(strings.Repeat("á", 90)))) != 48 {
		t.Fatal("nombre sin filtrar")
	}
	d := installedKit(t)
	if installedVersion(d) != "1.0" {
		t.Fatal("falta la versión anterior")
	}
	if previewVersion(version.Name) != version.Name || previewVersion("1.0") != "1.0 → "+version.Name {
		t.Fatal("la vista previa debe mostrar una sola vez la versión de destino")
	}
	if versionLine.MatchString("versionName=1.0\nversionName=1.0.0") {
		t.Fatal("versión ambigua")
	}
}

func TestInformeComparaSinEscribir(t *testing.T) {
	d := installedKit(t)
	d.code = version.Code
	d.mode["com.google.android.apps.mediashell"] = "1"
	before := d.list(basicList)
	d.mode[remote] = "3"
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	report := strings.Join(finalReport(d, d.id, d.path, before, false), "\n")
	for _, want := range []string{"Mi TV Kit " + version.Name, "Salvapantallas · reloj", "servicio conectado", "Revisar Mando del móvil", "Google Cast · app habilitada", "Búsqueda por voz · no se detectó", "opción 3", "opción 6", "Ajustes → Aplicaciones"} {
		if !strings.Contains(report, want) {
			t.Fatalf("falta %q en %s", want, report)
		}
	}
	if !maps.Equal(d.mode, modes) || !maps.Equal(d.settings, settings) || d.updates != 0 || d.homes != 0 || d.assignments != 0 {
		t.Fatal("el diagnóstico alteró el Stick")
	}
	d.settings[services] = "org.example/.Reader"
	d.settings["secure screensaver_enabled"] = "0"
	if err := os.Remove(d.path); err != nil {
		t.Fatal(err)
	}
	report = strings.Join(finalReport(d, d.id, d.path, before, false), "\n")
	for _, want := range []string{"desactivados", "desactivado en Android TV", "Revisar copia", "carpeta MiTVKit"} {
		if !strings.Contains(report, want) {
			t.Fatalf("falta %q en %s", want, report)
		}
	}
}

func TestInformeSoloAdmiteCopiaDeMigracionActiva(t *testing.T) {
	d := installedKit(t)
	d.code = version.Code
	path := migrationPath(d.path)
	for i, phase := range []string{"pendiente", "activa", "revertida"} {
		if err := writeMigration(path, kitMigration{ID: d.id, Phase: phase, ThemeReady: true}, i == 0); err != nil {
			t.Fatal(err)
		}
		report := strings.Join(finalReport(d, d.id, d.path, d.list(basicList), true), "\n")
		if strings.Contains(report, "opción 3") || strings.Contains(report, "opción 8") != (phase == "activa") {
			t.Fatal("ruta de recuperación incorrecta", report)
		}
	}
	report := strings.Join(finalReport(d, "otro", d.path, "", true), "\n")
	if strings.Contains(report, "✓") || !strings.Contains(report, "No se pudo confirmar") {
		t.Fatal("se validó otro equipo")
	}
}
