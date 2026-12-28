package main

import (
	"crypto/sha256"
	"embed"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"
)

//go:embed assets/lago
var lago embed.FS

const (
	app           = "app.mitvkit.home"
	component     = app + "/com.gathin.tvhome."
	home          = component + "MainActivity"
	original      = "com.google.android.tvlauncher"
	stock         = original + "/.MainActivity"
	talk          = "com.google.android.marvin.talkback"
	updater       = "com.xiaomi.mitv.updateservice"
	prime         = "com.amazon.amazonvideo.livingroom"
	cast          = "com.mitv.milinkservice"
	remote        = "com.google.android.tv.remote.service"
	homeKey       = component + "HomeKeyService"
	pairing       = component + "GoPairingFocus"
	services      = "secure enabled_accessibility_services"
	accessibility = "secure accessibility_enabled"
	coarse        = "android.permission.ACCESS_COARSE_LOCATION"
	resolve       = "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
	focus         = "dumpsys activity activities | grep mResumedActivity | head -1"
)

type entry struct{ ID, Label string }

var packages = []entry{
	{original, "Inicio de Android TV"},
	{"com.miui.tv.analytics", "Analítica de Xiaomi"},
	{"com.google.android.feedback", "Comentarios a Google"},
	{"com.google.android.tv.bugreportsender", "Informes de errores de Android TV"},
	{"tv.alphonso.alphonso_eula", "Alphonso"},
	{"com.google.android.videos", "Google Play Películas"},
	{"com.google.android.play.games", "Google Play Juegos"},
	{cast, "Mi Cast de Xiaomi"},
	{"com.mitv.tvhome.atv", "PatchWall"},
	{"com.mitv.tvhome.michannel", "Canales de Xiaomi"},
	{"com.xm.webcontent", "Contenido web de Xiaomi"},
	{"com.google.android.tvrecommendations", "Recomendaciones"},
	{"com.google.android.backdrop", "Salvapantallas de Google"},
	{"android.autoinstalls.config.xiaomi.mibox3", "Instalación automática de apps asociadas"},
	{"android.autoinstalls.config.xioami.mibox3", "Segunda configuración de instalación automática"},
	{"com.mitv.download.service", "Descargas de PatchWall"},
	{"com.mitv.dream", "Salvapantallas de Xiaomi"},
	{"com.android.dreams.basic", "Salvapantallas básicos de Android"},
	{"com.android.printspooler", "Cola de impresión"},
	{talk, "TalkBack"},
	{updater, "Actualizador del sistema de Xiaomi"},
}
var preset = []entry{
	{"global window_animation_scale", "0.5"}, {"global transition_animation_scale", "0.5"},
	{"global animator_duration_scale", "0.5"}, {"secure screensaver_components", component + "ClockDream"},
	{"secure screensaver_enabled", "1"}, {"system screen_off_timeout", "300000"}, {"secure sleep_timeout", "900000"},
}

type options struct {
	Name                                string
	Clean, MiCast, Talk, Xiaomi         bool
	Keys, Pairing, Wifi, Weather, Prime bool
}

func (o options) selected(p string) bool {
	switch p {
	case original:
		return true
	case cast:
		return o.Clean && o.MiCast
	case updater:
		return o.Clean && o.Xiaomi
	case talk:
		return o.Clean && o.Talk
	default:
		for _, item := range packages {
			if p == item.ID {
				return o.Clean
			}
		}
		return false
	}
}
func (o options) settings() []entry {
	fields := append([]entry{}, preset...)
	if o.Name != "" {
		fields = append(fields, entry{"global device_name", o.Name})
	}
	return fields
}

type device interface {
	Shell(string) (string, error)
	Push(string, string) error
	Install(string) error
}
type run struct {
	tv   device
	err  error
	wait func(time.Duration)
}

func (s *run) cmd(cmd string) string {
	if s.err != nil {
		return ""
	}
	var out string
	out, s.err = s.tv.Shell(cmd)
	if (cmd == resolve || cmd == focus || strings.HasPrefix(cmd, start)) && recoveryScreen(out) {
		s.err = errRecovery
	}
	return strings.TrimSpace(strings.ReplaceAll(out, "\r", ""))
}

// CleanYourTV #4993. Never reboot or clear packages on the Google recovery screen.
var errRecovery = errors.New("Android muestra la pantalla de recuperación de Google. No reinicies ni desconectes el Stick. Recupera el Inicio original antes de continuar")

func recoveryScreen(out string) bool {
	return strings.Contains(out, "com.google.android.tungsten.setupwraith") && strings.Contains(out, "RecoveryActivity")
}
func (s *run) require(ok bool, why string) {
	if !ok && s.err == nil {
		s.err = errors.New(why)
	}
}
func (s *run) pause(t time.Duration) {
	if s.err == nil && s.wait != nil {
		s.wait(t)
	}
}
func quote(v string) string { return "'" + strings.ReplaceAll(v, "'", "'\"'\"'") + "'" }
func hasLine(lines, value string) bool {
	for _, line := range strings.Split(lines, "\n") {
		if strings.TrimSpace(line) == value {
			return true
		}
	}
	return false
}
func containsPkg(list, id string) bool { return hasLine(list, "package:"+id) }
func (s *run) listed(p, flag string) bool {
	return containsPkg(s.cmd("pm list packages "+flag+" --user 0 "+p), p)
}
func lastLine(v string) string { a := strings.Split(v, "\n"); return a[len(a)-1] }
func (s *run) checkHome(c string) {
	actual, top := lastLine(s.cmd(resolve)), s.cmd(focus)
	s.require(actual == c, "Android no confirmó la pantalla de Inicio esperada")
	s.require(strings.Contains(top, c+" "), "el Inicio esperado no está en primer plano")
}
func (s *run) idle() {
	media := s.cmd("dumpsys media_session | grep -Ei 'media sessions? service|sessions stack|sessions:|state=PlaybackState|timeout|denial'")
	s.require(regexp.MustCompile("(?i)media sessions? service|sessions stack|sessions:").MatchString(media) &&
		!regexp.MustCompile("(?i)timeout|denial|state=PlaybackState.*?state=(3|4|5|6|8|9|10|11)\\b").MatchString(media), "detén la reproducción y vuelve a Inicio")
	s.require(s.cmd("dumpsys audio | grep 'state:started' | grep 'USAGE_MEDIA' | head -1") == "", "hay reproducción en curso")
	s.require(strings.Contains(s.cmd("dumpsys power | grep mWakefulness= | head -1"), "mWakefulness=Awake"), "despierta el Stick y déjalo en Inicio")
}
func (s *run) identify() string {
	info := strings.Split(s.cmd("getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.build.display.id; getprop ro.serialno"), "\n")
	if len(info) != 4 || info[0] != "MiTV-AESP0" || info[1] != "28" || info[2] != "PI.2055 release-keys" ||
		!regexp.MustCompile("^[a-zA-Z0-9._-]{4,90}$").MatchString(info[3]) || strings.EqualFold(info[3], "unknown") || strings.EqualFold(info[3], "null") || strings.Trim(info[3], "0") == "" {
		s.require(false, "equipo sin verificar. Solo se admite MiTV-AESP0 con Android 9 y PI.2055 release-keys")
		return ""
	}
	s.require(s.cmd("am get-current-user") == "0", "se requiere el usuario principal")
	// Like CleanYourTV #4885, require both a successful query and an unambiguous result.
	users := s.cmd("pm list users && echo users-ok")
	s.require(lastLine(users) == "users-ok" && strings.Count(users, "UserInfo{") == 1 && strings.Contains(users, "UserInfo{0:"), "se requiere un único usuario principal y una lista de usuarios completa")
	s.require(s.cmd("getprop sys.boot_completed") == "1", "espera a que termine de arrancar el Stick")
	return fmt.Sprintf("%x", sha256.Sum256([]byte(strings.Join(info, "|"))))
}
func (s *run) get(key string) string { return s.cmd("settings get " + key) }
func (s *run) set(key, v string) {
	if v == "null" {
		s.cmd("settings delete " + key)
	} else {
		s.cmd("settings put " + key + " " + quote(v))
	}
	s.require(s.get(key) == v, "Android no confirmó el ajuste "+key)
}
func assistList(v string) []string {
	if v == "" || v == "null" {
		return nil
	}
	return strings.Split(v, ":")
}
func assistWithoutOurApps(v string) string {
	var out []string
	for _, item := range assistList(v) {
		if item != homeKey && item != pairing {
			out = append(out, item)
		}
	}
	return strings.Join(out, ":")
}

// Estado observado al actualizar sin historial. No implica que el asistente
// haya desactivado paquetes o concedido permisos en la instalación original.
type updatePoint struct {
	VersionCode                                     int
	StockEnabled, Keys, Pairing, Location, KitClock bool
}

type backup struct {
	Update                                  *updatePoint `json:",omitempty"`
	ID                                      string
	Before, Applied                         map[string]string
	Packages                                map[string]string
	Touched                                 map[string]bool
	OriginalServices, OriginalAccessibility string
	ChangedAccess, Location, CompiledPrime  bool
	PrimeVersion                            string `json:",omitempty"`
	Installed, Complete                     bool
	Cleared                                 []string `json:",omitempty"` // Copias anteriores a la 1.2.0.
}

func backupPath(id string) (string, error) {
	if !regexp.MustCompile("^[0-9a-f]{64}$").MatchString(id) {
		return "", errors.New("identidad inválida")
	}
	base, err := os.UserConfigDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(base, "MiTVKit", id, "original.json"), nil
}
func save(path string, b *backup) error {
	return writeBackup(path, b, false)
}

func writeBackup(path string, b *backup, first bool) error {
	data, err := json.MarshalIndent(b, "", "  ")
	if err != nil {
		return err
	}
	return writeRecovery(path, data, first)
}

// El archivo nuevo solo se publica completo y nunca sustituye una copia
// que haya aparecido mientras se esperaba la confirmación.
func writeRecovery(path string, data []byte, first bool) error {
	dir := filepath.Dir(path)
	if err := os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	f, err := os.CreateTemp(dir, "copia-*")
	if err != nil {
		return err
	}
	defer os.Remove(f.Name())
	if _, err = f.Write(data); err == nil {
		err = f.Sync()
	}
	if closeErr := f.Close(); err == nil {
		err = closeErr
	}
	if err != nil {
		return err
	}
	if first {
		return os.Link(f.Name(), path)
	}
	return os.Rename(f.Name(), path)
}

func (b *backup) hasHome() bool {
	return b.Packages[original] != "" || b.Update != nil
}

func readBackup(path, id string) (*backup, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, fmt.Errorf("no se encontró la copia de este equipo en %s", path)
	}
	var b backup
	if json.Unmarshal(data, &b) != nil || b.ID != id || b.Packages == nil || b.Before == nil || b.Applied == nil {
		return nil, errors.New("la copia no corresponde a este Stick o está incompleta")
	}
	if b.Update != nil && (b.Update.VersionCode <= 0 || !b.Installed || !b.Complete ||
		len(b.Before)+len(b.Applied)+len(b.Packages)+len(b.Touched)+len(b.Cleared) != 0 ||
		b.ChangedAccess || b.Location || b.OriginalServices != "" || b.OriginalAccessibility != "" ||
		(b.CompiledPrime && b.PrimeVersion == "")) {
		return nil, errors.New("la copia de actualización contiene cambios que no se pueden atribuir a este asistente")
	}
	if b.PrimeVersion != "" && (!b.CompiledPrime || primeOriginalMode(b.PrimeVersion) == "") {
		return nil, errors.New("versión de Prime Video inválida en la copia")
	}
	switch b.OriginalAccessibility {
	case "", "null", "0", "1":
	default:
		return nil, errors.New("estado de accesibilidad inválido")
	}
	for p := range b.Touched {
		if _, ok := b.Packages[p]; !ok {
			return nil, errors.New("paquete ajeno a la copia")
		}
	}
	for p, v := range b.Packages {
		if !(options{Clean: true, Talk: true, MiCast: true, Xiaomi: true}).selected(p) || (v != "0" && v != "1") {
			return nil, errors.New("datos de paquetes inválidos")
		}
	}
	allowed := map[string]bool{"global device_name": true}
	for _, p := range preset {
		allowed[p.ID] = true
	}
	for _, m := range []map[string]string{b.Before, b.Applied} {
		for key, v := range m {
			if !allowed[key] || strings.ContainsAny(v, "\x00\n\r") {
				return nil, errors.New("ajustes inválidos")
			}
		}
	}
	return &b, nil
}
