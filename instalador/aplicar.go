package main

import (
	"crypto/sha256"
	_ "embed"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"strings"
	"time"
)

//go:embed assets/launcher.apk
var apk []byte

const remoteDir = "/sdcard/Android/data/" + app + "/files/"

// Abrir explícitamente un Inicio para comprobarlo crea una tarea normal en Android 9.
// Descartarla al salir deja solo la tarea de Inicio que abre la casita.
const start = "am start -W --activity-no-history -a android.intent.action.MAIN -c android.intent.category.HOME -n "
const setHome = "cmd package set-home-activity --user 0 "
const homeCandidates = "cmd package query-activities --brief --components --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME"
const basicList = "pm list packages -e --user 0"
const disabledList = "pm list packages -d --user 0"
const wakeLocks = "dumpsys power | grep 'WAKE_LOCK' | grep -E 'mitv.updateservice|UpgradeService' | head -1"

func (s *run) preflight() string {
	s.idle()
	s.checkHome(stock)
	enabled := s.cmd(basicList)
	s.require(containsPkg(enabled, original) && containsPkg(enabled, "com.android.tv.settings"), "no se confirmó el sistema de Inicio de Xiaomi")
	all := s.cmd("pm list packages -u --user 0")
	s.require(containsPkg(all, original), "no se confirmó la lista de aplicaciones")
	s.require(!containsPkg(all, app), "Mi TV Kit ya está instalado. Usa la opción 6 para actualizar o reactivar sin borrar preferencias")
	s.require(!containsPkg(all, "com.gathin.tvhome"), "ya hay una instalación de CleanYourTV. Consulta la opción 7 para comprobar si puedes migrar")
	s.require(s.cmd("command -v sha256sum") != "", "el Stick no puede verificar el tema")
	s.require(!strings.Contains(all, "package:com.cvte."), "placa incompatible")
	return enabled
}
func (s *run) state(id string, o options, enabled string) *backup {
	b := &backup{ID: id, Before: map[string]string{}, Applied: map[string]string{}, Packages: map[string]string{}}
	b.Touched = map[string]bool{}
	b.OriginalServices = s.get(services)
	b.OriginalAccessibility = s.get(accessibility)
	if len(assistList(b.OriginalServices)) > 0 && b.OriginalAccessibility != "1" && (o.Keys || o.Pairing) {
		s.require(false, "revisa los servicios de accesibilidad guardados antes de activar los atajos")
	}
	for _, f := range o.settings() {
		v := s.get(f.ID)
		s.require(!strings.ContainsAny(v, "\x00\n\r"), "ajuste original no válido")
		if v != f.Label {
			b.Before[f.ID] = v
			b.Applied[f.ID] = f.Label
		}
	}
	for _, p := range packages {
		if !o.selected(p.ID) || !containsPkg(enabled, p.ID) {
			continue
		}
		if p.ID == talk && strings.Contains(b.OriginalServices, talk+"/") {
			s.require(false, "TalkBack está en uso. Conserva el lector de pantalla")
			break
		}
		if p.ID == updater {
			s.require(s.cmd(wakeLocks) == "", "el actualizador de Xiaomi está ocupado")
		}
		mode := savedPackageMode(s.cmd("dumpsys package " + p.ID))
		if mode == "" {
			s.require(false, "no se pudo guardar el estado de "+p.ID)
			break
		}
		b.Packages[p.ID] = mode
	}
	return b
}

var packageEnabled = regexp.MustCompile(`(?:^|[ \t])enabled=([01])(?:[ \t]|$)`)

func savedPackageMode(out string) string {
	// Android muestra también la copia de fábrica de algunas apps actualizadas.
	// Solo la sección Packages describe la copia activa.
	_, active, ok := strings.Cut("\n"+out, "\nPackages:\n")
	if !ok {
		return ""
	}
	var mode string
	for _, line := range strings.Split(active, "\n") {
		if line != "" && line[0] != ' ' && line[0] != '\t' {
			break
		}
		state, ok := strings.CutPrefix(strings.TrimSpace(line), "User 0:")
		if !ok || !slices.Contains(strings.Fields(state), "installed=true") {
			continue
		}
		match := packageEnabled.FindStringSubmatch(state)
		if mode != "" || len(match) == 0 {
			return ""
		}
		mode = match[1]
	}
	return mode
}

func (s *run) themeFile(dir, file string, data []byte) {
	if s.err != nil {
		return
	}
	local := filepath.Join(dir, filepath.Base(file))
	if s.err = os.WriteFile(local, data, 0600); s.err != nil {
		return
	}
	remote := remoteDir + file
	if s.err = s.tv.Push(local, remote); s.err != nil {
		return
	}
	s.require(strings.HasPrefix(s.cmd("sha256sum "+remote), fmt.Sprintf("%x ", sha256.Sum256(data))), "no se pudo verificar "+file)
}
func (s *run) installTheme(dir string, weather bool) {
	if s.err != nil {
		return
	}
	s.cmd("mkdir -p " + remoteDir + "wallpapers")
	for _, file := range []string{"amanecer", "dia", "atardecer", "noche"} {
		name := "wallpapers/" + file + ".jpg"
		data, err := lago.ReadFile("assets/lago/" + name)
		if err != nil {
			s.err = err
			return
		}
		s.themeFile(dir, name, data)
	}
	data, err := lago.ReadFile("assets/lago/config.json")
	if err != nil {
		s.err = err
		return
	}
	data, err = theme(data, weather)
	if err != nil {
		s.err = err
		return
	}
	s.themeFile(dir, "config.json", data)
}

func (s *run) installApp(o options, dir string, b *backup, path string) {
	if s.err != nil {
		return
	}
	local := filepath.Join(dir, "launcher.apk")
	if s.err = os.WriteFile(local, apk, 0600); s.err != nil {
		return
	}
	if s.err = s.tv.Install(local); s.err != nil {
		return
	}
	b.Installed = true
	if s.err = save(path, b); s.err != nil {
		return
	}
	s.pause(4 * time.Second)
	s.require(s.listed(app, "-e"), "no se confirmó la instalación del launcher")
	s.installTheme(dir, o.Weather)
	if o.Wifi {
		b.Location = true
		s.record(path, b)
		s.cmd("pm grant --user 0 " + app + " " + coarse)
		s.require(strings.Contains(s.cmd("dumpsys package "+app+" | grep ACCESS_COARSE_LOCATION"), coarse+": granted=true"), "sin autorización para mostrar el nombre de red")
	}
	s.launch(home)
	s.require(s.cmd("cmd package compile -m speed -f "+app) == "Success", "Android no confirmó la optimización de Inicio")
	s.assignKitHome(b, path)
}

func (s *run) assignKitHome(b *backup, path string) {
	preferred := s.cmd(setHome + home)
	if preferred == "Success" && lastLine(s.cmd(resolve)) == stock {
		// En este Stick Android puede seguir priorizando el Inicio de fábrica.
		// Verifica que Mi TV Kit abre y puede recibir Inicio antes de desactivar el original.
		s.idle()
		s.launch(home)
		s.require(hasLine(s.cmd(homeCandidates), home), "Android no ofrece Mi TV Kit como Inicio")
		s.require(b.Packages[original] != "", "falta el Inicio original en la copia")
		s.disableSelected(packages[0], b, path)
		s.cmd(setHome + home)
	}
	s.cmd("input keyevent 3")
	s.pause(2 * time.Second)
	s.checkHome(home)
}
func (s *run) launch(c string) {
	answer := s.cmd(start + c)
	s.require(strings.Contains(answer, "Status: ok") && !strings.Contains(answer, "Error:"), "Android no pudo iniciar "+c)
	s.pause(2 * time.Second)
	s.require(strings.Contains(s.cmd(focus), c+" "), "no se confirmó el primer plano de "+c)
}
func (s *run) record(path string, b *backup) {
	if s.err == nil {
		s.err = save(path, b)
	}
}
func (s *run) configure(o options, b *backup, path string) {
	for _, f := range o.settings() {
		if _, ok := b.Applied[f.ID]; ok {
			s.set(f.ID, f.Label)
		}
	}
	if !o.Keys && !o.Pairing {
		return
	}
	s.require(s.get(services) == b.OriginalServices && s.get(accessibility) == b.OriginalAccessibility, "cambió la configuración de accesibilidad")
	list := assistList(b.OriginalServices)
	if o.Keys {
		list = append(list, homeKey)
	}
	if o.Pairing {
		list = append(list, pairing)
	}
	b.ChangedAccess = true
	s.record(path, b)
	s.set(services, strings.Join(list, ":"))
	s.set(accessibility, "1")
	for n := 0; n < 6 && s.err == nil; n++ {
		s.pause(time.Second)
		bind := s.cmd("dumpsys activity services " + app + " | grep binding=AppBindRecord | head -30")
		if (!o.Keys || strings.Contains(bind, homeKey+":")) && (!o.Pairing || strings.Contains(bind, pairing+":")) {
			return
		}
	}
	s.require(false, "no arrancaron los servicios elegidos para el mando")
}
func (s *run) primeReady(mode string) bool {
	info := s.cmd("dumpsys package " + prime + " | grep -E 'versionCode=|status=' | head -12")
	return strings.Contains(info, "versionCode=606024150 ") && strings.Contains(info, "status="+mode+"]")
}

func (s *run) disableSelected(p entry, b *backup, path string) {
	s.require(s.listed(p.ID, "-e"), "cambió el estado de "+p.Label)
	if s.err != nil {
		return
	}
	fmt.Println("  ·", p.Label)
	b.Touched[p.ID] = true
	s.record(path, b)
	s.cmd("pm disable-user --user 0 " + p.ID)
	s.require(s.listed(p.ID, "-d") && !s.listed(p.ID, "-e"), "no se pudo inhabilitar "+p.Label)
}

func (s *run) clean(o options, b *backup, path string) {
	s.idle()
	for _, p := range packages {
		if _, ok := b.Packages[p.ID]; !ok || b.Touched[p.ID] || s.err != nil {
			continue
		}
		s.checkHome(home)
		if p.ID == talk {
			s.require(!strings.Contains(s.get(services), talk+"/"), "TalkBack está en uso")
		}
		if p.ID == updater {
			s.require(s.cmd(wakeLocks) == "", "el actualizador se está ejecutando")
		}
		s.disableSelected(p, b, path)
	}
	s.checkHome(home)
	if o.Prime && s.listed(prime, "-e") && s.primeReady("speed-profile") {
		b.CompiledPrime = true
		s.record(path, b)
		s.require(s.cmd("cmd package compile -m speed -f "+prime) == "Success", "no se pudo optimizar Prime Video")
		s.require(s.primeReady("speed"), "no se confirmó la versión optimizada de Prime Video")
	}
	if !o.Erase || !o.Clean {
		return
	}
	s.idle()
	for _, p := range packages {
		if _, ok := b.Packages[p.ID]; !ok || s.err != nil {
			continue
		}
		s.checkHome(home)
		s.require(s.listed(p.ID, "-d"), "se detuvo el borrado porque cambió "+p.Label)
		s.require(s.cmd("pm clear --user 0 "+p.ID) == "Success", "Android no confirmó la limpieza de "+p.Label)
		if s.err != nil {
			return
		}
		b.Cleared = append(b.Cleared, p.ID)
		s.record(path, b)
		if !s.listed(p.ID, "-d") {
			s.cmd("pm disable-user --user 0 " + p.ID)
		}
		s.require(s.listed(p.ID, "-d"), "Android reactivó "+p.Label)
	}
}
func (s *run) install(id, path string, o options, enabled string) error {
	if s.err != nil {
		return s.err
	}
	if _, err := os.Stat(path); !os.IsNotExist(err) {
		return errors.New("ya existe una copia de seguridad. Usa la opción 3 para recuperar Android TV")
	}
	if !strings.HasPrefix(string(apk[:min(len(apk), 4)]), "PK") {
		return errors.New("falta el APK")
	}
	raw, err := lago.ReadFile("assets/lago/config.json")
	if err != nil {
		return err
	}
	if _, err := theme(raw, o.Weather); err != nil {
		return err
	}
	b := s.state(id, o, enabled)
	if s.err != nil {
		return s.err
	}
	if b.Packages[original] == "" {
		return errors.New("no se encontró el Inicio esperado")
	}
	dir, err := os.MkdirTemp("", "mistick-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	if err = os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		return err
	}
	lock, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
	if err != nil {
		return err
	}
	if err = lock.Close(); err != nil {
		return err
	}
	if err = save(path, b); err != nil {
		os.Remove(path)
		return err
	}
	fmt.Println("[2/4] Copia local guardada en", path)
	fmt.Println("[3/4] Instalando Inicio y el lago…")
	s.installApp(o, dir, b, path)
	s.configure(o, b, path)
	if s.err == nil {
		fmt.Println("Verificando Inicio y aplicando la selección…")
	}
	s.clean(o, b, path)
	s.cmd("input keyevent 3")
	s.pause(2 * time.Second)
	s.checkHome(home)
	disabled := s.cmd(disabledList)
	for p := range b.Packages {
		s.require(containsPkg(disabled, p), "sigue activo "+p)
	}
	if s.err == nil {
		b.Complete = true
		s.record(path, b)
	}
	if s.err != nil {
		fmt.Println("Se detuvo la instalación. Intentando recuperar el Inicio original…")
		restore := run{tv: s.tv, wait: s.wait}
		if restore.identify() != id || restore.err != nil {
			return fmt.Errorf("%w. Vuelve a conectar este mismo Stick y elige la opción 3 para recuperar Android TV", s.err)
		}
		if !b.Installed && !restore.listed(app, "-e") && restore.err == nil {
			_ = os.Remove(path)
			return s.err
		}
		if err = restore.restore(b, path, false); err != nil {
			return fmt.Errorf("%w. Recuperación pendiente con la opción 3 (%v)", s.err, err)
		}
		if errors.Is(s.err, errRecovery) {
			return errors.New("se detectó la pantalla de recuperación y se recuperó el Inicio original. Comprueba la TV antes de reiniciar")
		}
		return fmt.Errorf("%w. Se recuperó el Inicio original. Los datos eliminados no se pueden recuperar", s.err)
	}
	fmt.Printf("Inicio verificado. %d paquetes inhabilitados y %d limpiezas de datos.\n", len(b.Packages), len(b.Cleared))
	return nil
}
