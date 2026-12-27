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
func stickLabel(tv device) string {
	raw, err := tv.Shell("settings get global device_name")
	if err != nil {
		raw = ""
	}
	return targetName(raw)
}

func previewKit(tv device, installed bool) {
	from := "sin instalar"
	if installed {
		from = installedVersion(tv)
		if from == "" {
			from = "versión sin confirmar"
		}
	}
	fmt.Printf("\n[1/4] %s · Mi TV Kit %s\n", stickLabel(tv), previewVersion(from))
}

var protectedApps = []entry{
	{"com.google.android.apps.mediashell", "Google Cast"},
	{"com.google.android.katniss", "Búsqueda por voz"},
	{remote, "Mando del móvil"},
	{"com.android.vending", "Google Play"},
	{"com.android.tv.settings", "Ajustes de Android TV"},
}

func recoveryScope(migrated bool) string {
	if migrated {
		return "La opción 8 permite volver a CleanYourTV. Sin la copia original no se recuperan los atajos ni el reloj anteriores."
	}
	return "La opción 3 permite volver a Android TV. Sin la copia original no se recuperan los ajustes ni los paquetes desactivados antes de esta actualización."
}

// Solo consultas después del cambio. Un fallo de lectura no inicia otra instalación
// ni dispara una restauración sobre un equipo que ya completó el proceso.
func finalReport(tv device, id, path, before string, migrated bool) []string {
	var lines []string
	ok := func(label, value string) { lines = append(lines, "  ✓ "+label+" · "+value) }
	review := false
	check := func(label, value string) {
		review = true
		lines = append(lines, "  Revisar "+label+" · "+value)
	}
	s := run{tv: tv}
	if s.identify() != id || s.err != nil {
		return []string{"  No se pudo confirmar el Stick para la revisión final. Comprueba el equipo y la conexión con la opción 5. Conserva la copia."}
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
				check("atajos", "en Ajustes → Accesibilidad, comprueba Atajos de Aplicaciones")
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
				check(p.Label, "estaba habilitada antes del cambio. Comprueba su estado en Ajustes → Aplicaciones")
			default:
				lines = append(lines, "  "+p.Label+" · no se detectó habilitada antes ni después")
			}
		}
	}
	var valid, limited bool
	route := "opción 3 para volver a Android TV"
	if migrated {
		m, err := readKitMigration(migrationPath(path), id)
		valid, limited = err == nil && m.Phase == "activa", m.Update != nil
		route = "opción 8 para volver al Inicio anterior"
	} else {
		b, err := readBackup(path, id)
		valid = err == nil && b.Complete && b.Installed && b.hasHome()
		limited = valid && b.Update != nil
	}
	if !valid {
		check("copia de recuperación", "conserva la carpeta MiTVKit y revisa la copia en este computador")
	} else if limited {
		ok("Copia de actualización en este computador", recoveryScope(migrated))
	} else {
		ok("Copia de recuperación", route+" desde este computador")
	}
	if review {
		lines = append(lines, "Conserva la copia. Deja el Stick en Inicio sin reproducir contenido y repite la comprobación con la opción 6.")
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
