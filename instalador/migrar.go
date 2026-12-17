package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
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
	dir := filepath.Dir(path)
	if err := os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	raw, err := json.Marshal(m)
	if err != nil {
		return err
	}
	f, err := os.CreateTemp(dir, "migracion-*")
	if err != nil {
		return err
	}
	defer os.Remove(f.Name())
	if _, err = f.Write(raw); err == nil {
		err = f.Sync()
	}
	if closeErr := f.Close(); err == nil {
		err = closeErr
	}
	if err != nil {
		return err
	}
	if first {
		// Publicar la copia completa sin reemplazar otra migración en curso.
		err = os.Link(f.Name(), path)
	} else {
		err = os.Rename(f.Name(), path)
	}
	if err != nil {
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
	s.require(containsPkg(all, legacyApp) && !strings.Contains(all, "package:com.cvte."), "no se detectó el Inicio anterior de Home o Go en un Stick compatible")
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
	dump := s.cmd("dumpsys package " + pkg + " | grep ACCESS_COARSE_LOCATION")
	s.require(strings.Contains(dump, coarse) && !strings.Contains(dump, "TIMEOUT"), "no se pudo leer el permiso del nombre de red")
	return strings.Contains(dump, coarse+": granted=true")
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

// Sustituir las referencias en su sitio permite respetar tanto el orden como
// los servicios de terceros que se hayan añadido desde la migración.
func (s *run) migrationLinks(m kitMigration, undo bool) {
	if m.Dream != "" {
		from, to := m.Dream, kitDream
		if undo {
			from, to = to, from
		}
		actual := s.get(dreamSetting)
		if !undo {
			s.require(actual == from, "cambió el salvapantallas durante la migración")
		}
		if actual == from {
			s.set(dreamSetting, to)
		}
	}
	if m.Key == "" && m.Focus == "" {
		return
	}
	current := s.get(services)
	s.require(!strings.ContainsAny(current, "\x00\n\r"), "no se pudo verificar la lista de accesibilidad")
	list := assistList(current)
	var expected []string
	for _, pair := range [][2]string{{m.Key, homeKey}, {m.Focus, pairing}} {
		from, to := pair[0], pair[1]
		if from == "" {
			continue
		}
		if undo {
			from, to = to, from
		}
		found := false
		for i, v := range list {
			if v == from {
				list[i] = to
				found = true
			}
		}
		if !undo {
			s.require(found, "cambiaron los atajos del mando durante la migración")
		}
		if found {
			expected = append(expected, to)
		}
	}
	if len(expected) == 0 {
		return
	}
	s.require(s.get(accessibility) == "1" && s.get(services) == current, "cambió la accesibilidad del Stick")
	s.set(services, strings.Join(list, ":"))
	pkg := app
	if undo {
		pkg = legacyApp
	}
	for n := 0; n < 6 && s.err == nil; n++ {
		s.pause(time.Second)
		bind := s.cmd("dumpsys activity services " + pkg + " | grep binding=AppBindRecord | head -30")
		ok := true
		for _, svc := range expected {
			short := strings.Replace(svc, legacyApp+"/"+legacyApp+".", legacyApp+"/.", 1)
			if !strings.Contains(bind, short+":") && !strings.Contains(bind, svc+":") {
				ok = false
			}
		}
		if ok {
			return
		}
	}
	s.require(false, "no se verificó la activación de los servicios del mando")
}

func (s *run) checkLegacyHome() {
	actual, top := lastLine(s.cmd(resolve)), s.cmd(focus)
	s.require(legacyRole(actual, "MainActivity"), "el Inicio anterior de Home o Go debe ser el predeterminado")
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
	fmt.Println("Copia de migración guardada en", path)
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
	if err = back.undoMigration(id, originalPath); err != nil {
		return fmt.Errorf("%w. Reconecta este mismo Stick y elige volver al Inicio anterior. %v", s.err, err)
	}
	return fmt.Errorf("%w. Se recuperó el Inicio anterior", s.err)
}

func (s *run) undoMigration(id, originalPath string) error {
	if err := standaloneMigration(originalPath); err != nil {
		return err
	}
	path := migrationPath(originalPath)
	m, err := readKitMigration(path, id)
	if err != nil {
		return fmt.Errorf("no se pudo leer la copia de migración. %w", err)
	}
	if m.Phase == "revertida" {
		return errors.New("se ha vuelto al Inicio anterior")
	}
	s.require(s.identify() == id, "la copia de migración pertenece a otro Stick")
	s.idle()
	s.require(s.listed(legacyApp, "-e"), "habilita el Inicio anterior antes de volver")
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
