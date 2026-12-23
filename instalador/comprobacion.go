package main

import (
	"fmt"
	"regexp"
	"slices"
	"strings"
	"unicode"

	"mitvkit/internal/version"
)

const kitNameQuery = "dumpsys package " + app + " | grep -E '^[[:space:]]*versionName='"

var versionLine = regexp.MustCompile(`^versionName=([0-9][0-9A-Za-z.+_-]{0,39})$`)

func targetName(raw string) string {
	clean := strings.TrimSpace(strings.Map(func(r rune) rune {
		if !unicode.IsPrint(r) {
			return -1
		}
		return r
	}, raw))
	if clean == "" || clean == "null" {
		return "Mi TV Stick"
	}
	label := []rune(clean)
	return string(label[:min(len(label), 48)])
}

func installedVersion(tv device) string {
	raw, err := tv.Shell(kitNameQuery)
	if err == nil {
		if match := versionLine.FindStringSubmatch(strings.TrimSpace(raw)); match != nil {
			return match[1]
		}
	}
	return ""
}

// Dos compilaciones firmadas pueden compartir el nombre público.
func previewVersion(from string) string {
	if from == version.Name {
		return version.Name
	}
	return from + " → " + version.Name
}

// Solo en el perfil compatible y después de identificarlo. El nombre se muestra localmente.
func previewKit(tv device, installed bool) {
	raw, err := tv.Shell("settings get global device_name")
	if err != nil {
		raw = ""
	}
	from := "sin instalar"
	if installed {
		from = installedVersion(tv)
		if from == "" {
			from = "versión sin confirmar"
		}
	}
	fmt.Printf("\n[1/4] %s · Mi TV Kit %s\n", targetName(raw), previewVersion(from))
}

var protectedApps = []entry{
	{"com.google.android.apps.mediashell", "Google Cast"},
	{"com.google.android.katniss", "Búsqueda por voz"},
	{remote, "Mando del móvil"},
	{"com.android.vending", "Google Play"},
	{"com.android.tv.settings", "Ajustes de Android TV"},
}

// Solo consultas después del cambio. Un fallo de lectura no inicia otra instalación
// ni dispara una restauración sobre un equipo que ya completó el proceso.
func finalReport(tv device, id, path, before string, migrated bool) []string {
	var lines []string
	ok := func(label, value string) { lines = append(lines, "  ✓ "+label+" · "+value) }
	check := func(label, value string) { lines = append(lines, "  Revisar "+label+" · "+value) }
	s := run{tv: tv}
	if s.identify() != id || s.err != nil {
		return []string{"  No se pudo confirmar el Stick para la revisión final. Comprueba el equipo y la conexión."}
	}
	s.checkHome(home)
	if s.err != nil {
		check("Inicio", "no se pudo confirmar la pantalla activa")
	} else if installedVersion(tv) != version.Name {
		check("versión", "Inicio activo, versión sin confirmar")
	} else {
		ok("Inicio", "Mi TV Kit "+version.Name+" en primer plano y predeterminado")
	}
	if s.err == nil {
		dream, enabled := s.get(dreamSetting), s.get("secure screensaver_enabled")
		switch {
		case s.err != nil:
			check("salvapantallas", "lectura incompleta")
		case enabled != "1":
			lines = append(lines, "  Salvapantallas · desactivado en Android TV")
		case dream != kitDream:
			lines = append(lines, "  Salvapantallas · configurado otro reloj de Android TV")
		default:
			ok("Salvapantallas", "reloj de Mi TV Kit habilitado")
		}
	}
	if s.err == nil {
		active, list := s.get(accessibility), assistList(s.get(services))
		switch {
		case s.err != nil:
			check("atajos", "lectura incompleta")
		case active != "1" || !slices.Contains(list, homeKey):
			lines = append(lines, "  Atajos de Aplicaciones · desactivados")
		default:
			bindings := s.cmd("dumpsys activity services " + app + " | grep binding=AppBindRecord | head -30")
			if s.err == nil && strings.Contains(bindings, " "+homeKey+":") {
				ok("Atajos de Aplicaciones", "servicio conectado")
			} else {
				check("atajos", "servicio sin confirmar en Accesibilidad")
			}
		}
	}
	after := s.cmd(basicList)
	if s.err != nil || !containsPkg(after, app) {
		check("comprobaciones del Stick", "lectura incompleta, conserva la copia de recuperación")
	} else {
		for _, p := range protectedApps {
			switch {
			case containsPkg(after, p.ID):
				ok(p.Label, "app habilitada")
			case containsPkg(before, p.ID):
				check(p.Label, "la app estaba habilitada antes del cambio")
			default:
				lines = append(lines, "  "+p.Label+" · no se detectó habilitada antes ni después")
			}
		}
	}
	var err error
	route := "opción 3 para volver a Android TV"
	if migrated {
		err = validKitMigration(migrationPath(path), id)
		route = "opción 8 para volver al Inicio anterior"
	} else {
		err = checkKitBackup(path, id, false)
	}
	if err != nil {
		check("copia de recuperación", "no se pudo validar la copia local de este Stick")
	} else {
		ok("Copia de recuperación", route+" desde este computador")
	}
	return lines
}

func showReport(tv device, id, path, before string, migrated bool) {
	fmt.Println("\n[4/4] Comprobación final")
	for _, line := range finalReport(tv, id, path, before, migrated) {
		fmt.Println(line)
	}
	fmt.Println("Prueba en la TV el mando, la búsqueda por voz y la transmisión desde el móvil.")
}
