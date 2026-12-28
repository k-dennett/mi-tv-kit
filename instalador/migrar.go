package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"regexp"
	"slices"
	"strings"
	"time"
)

const (
	legacyApp    = "com.gathin.tvhome"
	legacyHome   = legacyApp + "/.MainActivity"
	dreamSetting = "secure screensaver_components"
	kitDream     = component + "ClockDream"
)

// Solo se guardan referencias a los componentes propios del Inicio anterior.
// Las apps, redes, ciudad, nombre y servicios ajenos no se copian al equipo.
type kitMigration struct {
	ID, Phase         string
	Key, Focus, Dream string
	Grant, ThemeReady bool
	Update            *updatePoint `json:",omitempty"`
}

func migrationPath(originalPath string) string {
	return filepath.Join(filepath.Dir(originalPath), "migracion.json")
}

func legacyRole(v, class string) bool {
	return v == legacyApp+"/."+class || v == legacyApp+"/"+legacyApp+"."+class
}

func readKitMigration(path, id string) (kitMigration, error) {
	var m kitMigration
	raw, err := os.ReadFile(path)
	if err != nil {
		return m, err
	}
	// Formato cerrado escrito por writeMigration. Rechaza campos ausentes,
	// repetidos o añadidos, y componentes que no sean del launcher anterior.
	err = json.Unmarshal(raw, &m)
	canonical, _ := json.Marshal(m)
	if err != nil || !bytes.Equal(raw, canonical) || m.ID != id || !regexp.MustCompile("^[0-9a-f]{64}$").MatchString(id) ||
		(m.Key != "" && !legacyRole(m.Key, "HomeKeyService")) ||
		(m.Focus != "" && !legacyRole(m.Focus, "GoPairingFocus")) ||
		(m.Dream != "" && !legacyRole(m.Dream, "ClockDream")) ||
		(m.Phase != "pendiente" && m.Phase != "activa" && m.Phase != "revertida") ||
		(m.Update != nil && (m.Update.VersionCode <= 0 || !m.ThemeReady || m.Grant || m.Key != "" || m.Focus != "" || m.Dream != "")) ||
		(m.Phase == "activa" && !m.ThemeReady) {
		return kitMigration{}, errors.New("la copia de migración es inválida o pertenece a otro Stick")
	}
	return m, nil
}

func validKitMigration(path, id string) error {
	m, err := readKitMigration(path, id)
	if err != nil {
		return err
	}
	if m.Phase != "activa" {
		return errors.New("la migración de este Stick no está activa")
	}
	return nil
}

func writeMigration(path string, m kitMigration, first bool) error {
	raw, err := json.Marshal(m)
	if err != nil {
		return err
	}
	if err = writeRecovery(path, raw, first); err != nil {
		return err
	}
	_, err = readKitMigration(path, m.ID)
	return err
}

// Antes de preguntar por el clima, distinguir una instalación nueva de una
// reactivación que conserva las preferencias privadas de Mi TV Kit.
func (s *run) reuseMigration(id, originalPath string) (bool, error) {
	p, err := s.planMigration(id, originalPath)
	// Un envío fallido puede haber instalado el APK sin terminar de escribir
	// el tema. En ese caso el asistente debe preguntar por el clima de nuevo.
	return p.reuse && p.themeReady, err
}

type migrationPlan struct {
	first, reuse, themeReady bool
}

func standaloneMigration(originalPath string) error {
	if _, err := os.Lstat(originalPath); !os.IsNotExist(err) {
		return errors.New("hay una copia pendiente de Android TV. Revisa la opción de recuperación antes de migrar")
	}
	return nil
}

func (s *run) planMigration(id, originalPath string) (migrationPlan, error) {
	var p migrationPlan
	if err := standaloneMigration(originalPath); err != nil {
		return p, err
	}
	m, err := readKitMigration(migrationPath(originalPath), id)
	p.first = os.IsNotExist(err)
	if err != nil && !p.first {
		return p, err
	}
	if err == nil && m.Phase != "revertida" {
		return p, errors.New("ya existe una migración. Para deshacerla elige volver al Inicio anterior")
	}
	all := s.cmd("pm list packages -u --user 0")
	s.require(containsPkg(all, legacyApp) && !strings.Contains(all, "package:com.cvte."), "no se detectó el Inicio de CleanYourTV en un Stick compatible")
	if s.err != nil {
		return p, s.err
	}
	if !containsPkg(all, app) {
		return p, nil
	}
	if err != nil {
		return p, errors.New("ya hay una instalación de Mi TV Kit sin registro de migración. Se conserva sin cambios")
	}
	s.require(s.listed(app, "-e"), "Mi TV Kit está inhabilitado. Actívalo en Ajustes antes de volver a migrar")
	if s.err == nil {
		s.verifyKitAPK()
	}
	p.reuse = s.err == nil
	p.themeReady = p.reuse && m.ThemeReady
	return p, s.err
}

func (s *run) migrationLocation(pkg string) bool {
	const fine = "android.permission.ACCESS_FINE_LOCATION"
	filter := "grep ACCESS_COARSE_LOCATION"
	if pkg == legacyApp {
		// CleanYourTV 3.8 declara ubicación precisa para el nombre del Wi-Fi.
		// Mi TV Kit sigue usando solo el permiso aproximado.
		filter = "grep -E 'ACCESS_(COARSE|FINE)_LOCATION'"
	}
	dump := s.cmd("dumpsys package " + pkg + " | " + filter)
	legacyFine := pkg == legacyApp && strings.Contains(dump, fine)
	s.require((strings.Contains(dump, coarse) || legacyFine) && !strings.Contains(dump, "TIMEOUT"), "no se pudo leer el permiso del nombre de red")
	return strings.Contains(dump, coarse+": granted=true") || (legacyFine && strings.Contains(dump, fine+": granted=true"))
}

func (s *run) migrationSnapshot(id string) kitMigration {
	m := kitMigration{ID: id, Phase: "pendiente"}
	for _, svc := range assistList(s.get(services)) {
		switch {
		case legacyRole(svc, "HomeKeyService"):
			s.require(m.Key == "", "atajo duplicado en accesibilidad")
			m.Key = svc
		case legacyRole(svc, "GoPairingFocus"):
			s.require(m.Focus == "", "servicio de vinculación duplicado")
			m.Focus = svc
		case strings.HasPrefix(svc, app+"/") || strings.HasPrefix(svc, legacyApp+"/"):
			s.require(false, "hay servicios de Inicio incompatibles en Accesibilidad")
		}
	}
	if m.Key != "" || m.Focus != "" {
		s.require(s.get(accessibility) == "1", "los atajos anteriores figuran guardados con accesibilidad apagada")
	}
	if v := s.get(dreamSetting); legacyRole(v, "ClockDream") {
		m.Dream = v
	}
	return m
}

// Volver a los atajos que se guardaron incluso si Android eliminó un enlace.
// Conservar el orden de los componentes que siguen presentes. Ignorar los de
// Mi TV Kit que se activaron más tarde, también si no tenían equivalente.
func priorServices(m kitMigration, current []string) (list, expected []string, others bool) {
	seen := map[string]bool{}
	add := func(svc string) {
		if svc != "" && !seen[svc] {
			seen[svc] = true
			list = append(list, svc)
			expected = append(expected, svc)
		}
	}
	for _, svc := range current {
		switch {
		case svc == homeKey || (m.Key != "" && legacyRole(svc, "HomeKeyService")):
			add(m.Key)
		case svc == pairing || (m.Focus != "" && legacyRole(svc, "GoPairingFocus")):
			add(m.Focus)
		case strings.HasPrefix(svc, app+"/"):
			continue
		default:
			list = append(list, svc)
			others = true
		}
	}
	add(m.Key)
	add(m.Focus)
	return list, expected, others
}

func (s *run) migrationClock(m kitMigration, undo bool) {
	if m.Update != nil {
		// Mi TV Kit queda instalado. Conservar el reloj actual sin inventar el anterior.
		return
	}
	if m.Dream == "" && !undo {
		return
	}
	current := s.get(dreamSetting)
	if !undo {
		s.require(current == m.Dream, "cambió el salvapantallas durante la migración")
		s.set(dreamSetting, kitDream)
		return
	}
	if m.Dream == "" {
		s.require(current != kitDream, "selecciona otro salvapantallas en Ajustes y repite la opción 8. La copia anterior no incluía el reloj")
		return
	}
	// Respetar un salvapantallas diferente elegido después de la migración.
	if current == kitDream || current == "null" || current == "" {
		s.set(dreamSetting, m.Dream)
	}
}

func (s *run) migrationLinks(m kitMigration, undo bool) {
	s.migrationClock(m, undo)
	if s.err != nil || (!undo && m.Key == "" && m.Focus == "") {
		return
	}
	current := s.get(services)
	s.require(!strings.ContainsAny(current, "\x00\n\r"), "no se pudo verificar la lista de accesibilidad")
	list := assistList(current)
	var expected []string
	var others bool
	pkg := app
	if undo {
		pkg = legacyApp
		list, expected, others = priorServices(m, list)
	} else {
		for _, pair := range [][2]string{{m.Key, homeKey}, {m.Focus, pairing}} {
			if pair[0] == "" {
				continue
			}
			found := false
			for i, v := range list {
				if v == pair[0] {
					list[i] = pair[1]
					found = true
				}
			}
			s.require(found, "cambiaron los atajos del mando durante la migración")
			expected = append(expected, pair[1])
		}
	}
	target := strings.Join(list, ":")
	changed := target != current && !(target == "" && current == "null")
	active := s.get(accessibility)
	if active != "1" && (changed || len(expected) > 0) {
		s.require(undo, "cambió la accesibilidad del Stick")
		s.require(!others, "hay servicios de terceros guardados con accesibilidad desactivada. Revisa Accesibilidad en Ajustes y repite la opción 8")
		s.require(active == "0" || active == "null", "no se pudo confirmar el estado de accesibilidad")
	}
	s.require(s.get(services) == current && s.get(accessibility) == active, "cambió la accesibilidad del Stick")
	if changed {
		s.set(services, target)
	}
	if active != "1" && len(expected) > 0 {
		// La lista ahora debe contener exclusivamente los atajos recuperados.
		s.require(s.get(services) == target, "cambió la lista de servicios antes de activar los atajos")
		s.set(accessibility, "1")
	}
	if s.err != nil {
		return
	}
	s.checkMigrationBindings(pkg, expected, undo)
}

func (s *run) checkMigrationBindings(pkg string, expected []string, undo bool) {
	bindings := func(p string) string {
		return s.cmd("dumpsys activity services " + p + " | grep binding=AppBindRecord | head -30")
	}
	for n := 0; n < 6 && s.err == nil; n++ {
		s.pause(time.Second)
		actual := assistList(s.get(services))
		ok := true
		if len(expected) > 0 {
			ok = s.get(accessibility) == "1"
			bind := bindings(pkg)
			for _, svc := range expected {
				short := strings.Replace(svc, legacyApp+"/"+legacyApp+".", legacyApp+"/.", 1)
				full := strings.Replace(svc, legacyApp+"/.", legacyApp+"/"+legacyApp+".", 1)
				linked := strings.Contains(bind, " "+short+":") || strings.Contains(bind, " "+full+":")
				if !linked || (!slices.Contains(actual, short) && !slices.Contains(actual, full)) {
					ok = false
				}
			}
		}
		if undo {
			stale := bindings(app)
			for _, svc := range []string{homeKey, pairing, component + "InputKeyService"} {
				if strings.Contains(stale, " "+svc+":") {
					ok = false
				}
			}
			for _, v := range actual {
				if strings.HasPrefix(v, app+"/") {
					ok = false
				}
			}
		}
		if ok {
			return
		}
	}
	s.require(false, "no se verificaron los servicios del mando. Revisa Accesibilidad y repite la opción 8")
}

func (s *run) checkLegacyHome() {
	actual, top := lastLine(s.cmd(resolve)), s.cmd(focus)
	s.require(legacyRole(actual, "MainActivity"), "el Inicio de CleanYourTV debe ser el predeterminado")
	s.require(legacyFocused(top), "el Inicio anterior debe estar en primer plano")
}

func legacyFocused(top string) bool {
	for _, item := range strings.Fields(top) {
		if legacyRole(item, "MainActivity") {
			return true
		}
	}
	return false
}

func (s *run) switchMigrationHome(target string) {
	if target == legacyHome {
		answer := s.cmd(start + target)
		s.require(strings.Contains(answer, "Status: ok") && !strings.Contains(answer, "Error:"), "no se pudo abrir el Inicio anterior")
		s.pause(2 * time.Second)
		s.require(legacyFocused(s.cmd(focus)), "no se confirmó el primer plano del Inicio anterior")
	} else {
		s.launch(target)
	}
	s.cmd(setHome + target)
	s.cmd("input keyevent 3")
	s.pause(2 * time.Second)
	if target == legacyHome {
		s.checkLegacyHome()
	} else {
		s.checkHome(target)
	}
}

// migrate nunca llama a clean ni modifica el paquete o los datos anteriores.
func (s *run) migrate(id, originalPath string, weather, reuse bool) error {
	path := migrationPath(originalPath)
	s.require(s.identify() == id, "cambió el Stick antes de migrar")
	s.idle()
	s.checkLegacyHome()
	s.require(s.listed(legacyApp, "-e"), "el Inicio anterior debe estar habilitado")
	s.require(s.cmd("command -v sha256sum") != "", "el Stick no puede verificar la instalación")
	if s.err != nil {
		return s.err
	}
	plan, err := s.planMigration(id, originalPath)
	if err != nil {
		return err
	}
	// El consentimiento para conservar preferencias existentes no autoriza
	// activar el clima por IP en un perfil nuevo, ni a la inversa.
	if reuse != plan.themeReady {
		return errors.New("cambió el estado de Mi TV Kit. Vuelve a elegir las preferencias de clima")
	}
	if plan.themeReady && !weather {
		return errors.New("para reutilizar Mi TV Kit confirma que se mantengan sus preferencias, incluido el clima si ya estaba activo")
	}
	m := s.migrationSnapshot(id)
	m.ThemeReady = plan.themeReady
	wifi := s.migrationLocation(legacyApp)
	if s.err != nil {
		return s.err
	}
	dir, err := os.MkdirTemp("", "mitvkit-migracion-*")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	local := filepath.Join(dir, "launcher.apk")
	if !plan.reuse {
		if !bytes.HasPrefix(apk, []byte("PK")) {
			return errors.New("falta el APK de Mi TV Kit")
		}
		if err = os.WriteFile(local, apk, 0600); err != nil {
			return err
		}
	}
	if err = writeMigration(path, m, plan.first); err != nil {
		return err
	}
	fmt.Println("[2/4] Copia de migración guardada en", path)
	fmt.Println("[3/4] Preparando Mi TV Kit y sus atajos…")
	if !plan.reuse {
		s.err = s.tv.Install(local)
		s.pause(4 * time.Second)
		s.require(s.listed(app, "-e"), "no se confirmó la instalación de Mi TV Kit")
		if s.err == nil {
			s.verifyKitAPK()
		}
	}
	if !m.ThemeReady && s.err == nil {
		s.installTheme(dir, weather)
		if s.err == nil {
			m.ThemeReady = true
			s.err = writeMigration(path, m, false)
		}
	}
	if s.err == nil {
		hasWifi := s.migrationLocation(app)
		if !wifi && hasWifi {
			s.require(false, "Mi TV Kit ya tiene permiso de ubicación y el Inicio anterior no. Revísalo en Ajustes")
		}
		if wifi && !hasWifi && s.err == nil {
			m.Grant = true
			s.err = writeMigration(path, m, false)
			s.cmd("pm grant --user 0 " + app + " " + coarse)
			s.require(s.migrationLocation(app), "no se confirmó el permiso del nombre de red")
		}
	}
	s.require(s.cmd("cmd package compile -m speed -f "+app) == "Success", "no se confirmó la optimización de Inicio")
	s.switchMigrationHome(home)
	s.migrationLinks(m, false)
	s.checkHome(home)
	if s.err == nil {
		m.Phase = "activa"
		s.err = writeMigration(path, m, false)
	}
	if s.err == nil {
		return nil
	}
	// Instalar un segundo HOME puede borrar la preferencia anterior incluso
	// antes de que am start haya llegado a ejecutar la nueva actividad.
	back := run{tv: s.tv, wait: s.wait}
	if err = back.undoMigration(id, originalPath, nil); err != nil {
		return fmt.Errorf("%w. Reconecta este mismo Stick y elige volver al Inicio anterior. %v", s.err, err)
	}
	return fmt.Errorf("%w. Se recuperó el Inicio anterior", s.err)
}

// La opción 8 confirma la copia mostrada en el resumen. La reversión
// automática de una migración interrumpida no tiene ese paso.
func (s *run) undoMigration(id, originalPath string, confirmed *kitMigration) error {
	if err := standaloneMigration(originalPath); err != nil {
		return err
	}
	s.require(s.identify() == id, "la copia de migración pertenece a otro Stick")
	s.idle()
	s.require(s.listed(legacyApp, "-e"), "habilita el Inicio anterior antes de volver")
	if confirmed != nil && confirmed.Phase == "activa" {
		top := s.cmd(focus)
		s.require(legacyFocused(top) || slices.Contains(strings.Fields(top), home),
			"pulsa la casita, deja el Stick en Inicio y repite la opción 8")
	}
	if s.err != nil {
		return s.err
	}
	path := migrationPath(originalPath)
	m, err := readKitMigration(path, id)
	if confirmed != nil && (err != nil || !reflect.DeepEqual(*confirmed, m)) {
		return errors.New("la copia de migración cambió o no se pudo verificar. Revisa la copia y vuelve a elegir la opción 8")
	}
	if err != nil {
		return fmt.Errorf("no se pudo leer la copia de migración. %w", err)
	}
	if m.Phase == "revertida" {
		return errors.New("se ha vuelto al Inicio anterior")
	}
	if m.Phase == "activa" {
		m.Phase = "pendiente"
		s.err = writeMigration(path, m, false)
	}
	s.switchMigrationHome(legacyHome)
	s.migrationLinks(m, true)
	if m.Grant && s.listed(app, "-e") && s.migrationLocation(app) {
		s.cmd("pm revoke --user 0 " + app + " " + coarse)
		s.require(!s.migrationLocation(app), "no se confirmó la retirada del permiso del nombre de red")
	}
	s.checkLegacyHome()
	if s.err != nil {
		return s.err
	}
	m.Phase = "revertida"
	return writeMigration(path, m, false)
}
