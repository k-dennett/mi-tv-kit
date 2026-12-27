package main

import (
	"reflect"
	"testing"

	"mitvkit/internal/version"
)

func TestPrimeVersionActiva(t *testing.T) {
	for _, tc := range []struct{ raw, want string }{
		{"versionCode=505002038 minSdk=21 targetSdk=28\n  arm: [status=quicken] [reason=prebuilt]", "505002038"},
		{"versionCode=606024150 minSdk=21\nversionCode=505002038 minSdk=21\narm: [status=speed-profile]", "606024150"},
		{"versionCode=900000000 minSdk=21\nversionCode=505002038 minSdk=21\narm: [status=quicken]", ""},
		{"versionCode=505002038 minSdk=21\narm: [status=speed-profile]", ""},
		{"versionCode=606024150 minSdk=21\narm: [status=quicken]", ""},
		{"versionCode=505002038 minSdk=21\narm: [status=quicken]\narm: [status=speed]", ""},
		{"versionCode=505002038 minSdk=21\narm: [status=speed]", ""},
		{"versionCode=\nversionCode=505002038 minSdk=21\narm: [status=quicken]", ""},
		{"", ""},
	} {
		s := perfilRun(t, map[string]string{primeQuery: tc.raw})
		if got := s.primeCandidate(); got != tc.want || s.err != nil {
			t.Fatalf("candidato %q para %q, error %v", got, tc.raw, s.err)
		}
	}
}

func TestPrimePreinstalado(t *testing.T) {
	for _, tc := range []struct {
		name            string
		install, update bool
	}{
		{"instalar", true, false}, {"comprobar", false, false}, {"actualizar", false, true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			d := &updateSim{stickSim: newStick(t), code: version.Code}
			d.primeVersion, d.primeMode = "505002038", "quicken"
			if err := d.install(options{Prime: tc.install}); err != nil {
				t.Fatal(err)
			}
			if !tc.install {
				before := d.saved()
				if err := d.update("n\n\n"); err != nil || !reflect.DeepEqual(before, d.saved()) || d.primeMode != "quicken" {
					t.Fatal("se cambió Prime Video al omitir la oferta", err)
				}
				answer := "n\nOPTIMIZAR\n"
				if tc.update {
					d.code--
					answer = "ACTUALIZAR\n" + answer
				}
				if err := d.update(answer); err != nil {
					t.Fatal(err)
				}
			}
			b := d.saved()
			if !b.CompiledPrime || b.PrimeVersion != "505002038" || d.primeMode != "speed" || len(d.erased) != 0 {
				t.Fatal("no se registró la optimización de la versión de fábrica")
			}
			d.restoreOriginal()
			if d.primeMode != "quicken" || d.front != stock {
				t.Fatal("no se recuperó el modo original")
			}
		})
	}
}

func TestPrimeReintentarTrasFallo(t *testing.T) {
	d := &updateSim{stickSim: newStick(t), code: version.Code}
	d.primeVersion, d.primeMode = "505002038", "quicken"
	if err := d.install(options{}); err != nil {
		t.Fatal(err)
	}
	d.fault = "prime sin cambios"
	if err := d.update("n\nOPTIMIZAR"); err == nil || d.primeMode != "quicken" || d.owner != home {
		t.Fatal("faltó verificar que Android aplicó la optimización", err)
	}
	d.fault = ""
	if err := d.update("n\nOPTIMIZAR"); err != nil || d.primeMode != "speed" {
		t.Fatal("no se pudo reintentar la compilación", err)
	}
	d.primeVersion = "606024150"
	d.restoreOriginal()
	if d.primeMode != "speed" {
		t.Fatal("se aplicó el modo de fábrica tras cambiar de versión")
	}
}

func TestPrimeCopiaAnterior(t *testing.T) {
	for _, version := range []string{"606024150", "505002038"} {
		d := installedKit(t)
		b := d.saved()
		b.PrimeVersion = "" // La 1.1.2 guardaba únicamente CompiledPrime.
		d.primeVersion = version
		if err := (&run{tv: d}).restore(b, d.path, false); err != nil {
			t.Fatal(err)
		}
		if version == "606024150" && d.primeMode != "speed-profile" || version != "606024150" && d.primeMode != "speed" {
			t.Fatal("la recuperación debe respetar la versión de la copia")
		}
	}
}

func TestPrimeNoSeOfreceSiNoCorresponde(t *testing.T) {
	for _, scenario := range []string{"migración", "inhabilitada", "desconocida", "ya optimizada"} {
		t.Run(scenario, func(t *testing.T) {
			d := newStick(t)
			if err := d.install(options{}); err != nil {
				t.Fatal(err)
			}
			switch scenario {
			case "inhabilitada":
				d.mode[prime] = "3"
			case "desconocida":
				d.primeVersion = "900000000"
			case "ya optimizada":
				d.primeMode = "speed"
			}
			before, mode := d.saved(), d.primeMode
			plan := kitPlan{migrated: scenario == "migración", enabled: d.list(basicList)}
			// Sin lector de consola, una pregunta inesperada haría fallar la prueba.
			if err := (console{}).offerPrime(&run{tv: d}, d.id, d.path, plan); err != nil || !reflect.DeepEqual(before, d.saved()) || d.primeMode != mode {
				t.Fatal("se modificó Prime Video o la copia", err)
			}
		})
	}
}
