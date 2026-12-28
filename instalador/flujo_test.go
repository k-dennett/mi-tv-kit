package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"fmt"
	"maps"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"

	"mitvkit/internal/version"
)

const recoveryExample = "com.google.android.tungsten.setupwraith/.RecoveryActivity"

// Simula los cambios visibles en Android. Nunca ejecuta las órdenes recibidas.
type stickSim struct {
	t                       *testing.T
	path, id, fault         string
	owner, front, primeMode string
	primeVersion            string
	mode, settings          map[string]string
	files                   map[string][]byte
	disabled                []string
	location, offline       bool
}

func newStick(t *testing.T) *stickSim {
	d := &stickSim{
		t: t, path: filepath.Join(t.TempDir(), "original.json"),
		owner: stock, front: stock, primeMode: "speed-profile", primeVersion: "606024150",
		files: map[string][]byte{},
		settings: map[string]string{
			"global device_name":             "TV d'été",
			"global animator_duration_scale": "1.0",
			"secure screensaver_enabled":     "0",
			"system screen_off_timeout":      "600000",
			services:                         "org.example/.Reader", accessibility: "1",
		},
		mode: map[string]string{
			"com.android.tv.settings": "0", "com.android.vending": "1",
			remote: "1", prime: "0", "org.example.disabled": "3",
		},
	}
	for i, p := range packages {
		d.mode[p.ID] = fmt.Sprint(i % 2) // valores de origen y habilitaciones explícitas
	}
	return d
}

func (d *stickSim) Install(local string) error {
	b, err := readBackup(d.path, d.id)
	if err != nil || b.Installed || b.Packages[original] == "" {
		d.t.Fatal("se intentó instalar antes de guardar el estado inicial")
	}
	data, err := os.ReadFile(local)
	if err != nil || !bytes.Equal(data, apk) || d.mode[app] != "" {
		d.t.Fatal("APK inesperado o intento de reemplazo")
	}
	d.mode[app] = "0"
	return nil
}

func (d *stickSim) Push(local, remote string) error {
	if d.mode[app] != "0" || !strings.HasPrefix(remote, remoteDir) {
		d.t.Fatal("envío fuera del directorio de la app instalada")
	}
	if d.fault == "transferencia" && len(d.files) == 1 {
		return errors.New("transferencia incompleta")
	}
	data, err := os.ReadFile(local)
	if err != nil {
		return err
	}
	d.files[remote] = data
	return nil
}

func (d *stickSim) list(cmd string) string {
	parts := strings.Fields(cmd)
	var lines []string
	for p, mode := range d.mode {
		if len(parts) == 7 && !strings.Contains(p, parts[6]) {
			continue
		}
		if parts[3] == "-u" || (parts[3] == "-d") == (mode == "3") {
			lines = append(lines, "package:"+p)
		}
	}
	slices.Sort(lines)
	return strings.Join(lines, "\n")
}

func (d *stickSim) Shell(cmd string) (string, error) {
	if d.offline {
		return "", errors.New("sin conexión")
	}
	switch cmd {
	case kitNameQuery:
		if d.mode[app] == "" {
			return "", nil
		}
		return "versionName=" + version.Name, nil
	case "getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.build.display.id; getprop ro.serialno":
		return "MiTV-AESP0\n28\nPI.2055 release-keys\nSIMULACION", nil
	case "am get-current-user":
		return "0", nil
	case "pm list users && echo users-ok":
		return "Users:\n UserInfo{0:Owner:13} running\nusers-ok", nil
	case "getprop sys.boot_completed":
		return "1", nil
	case "dumpsys input | grep -E '^    (IsExternal|KeyboardType):'":
		return "    IsExternal: false\n    KeyboardType: 2\n    IsExternal: true\n    KeyboardType: 1", nil
	case "dumpsys media_session | grep -Ei 'media sessions? service|sessions stack|sessions:|state=PlaybackState|timeout|denial'":
		if d.fault == "reproducción" {
			return "Media Session Service\nstate=PlaybackState {state=3}", nil
		}
		return "Media Session Service", nil
	case "dumpsys audio | grep 'state:started' | grep 'USAGE_MEDIA' | head -1", wakeLocks:
		return "", nil
	case "dumpsys power | grep mWakefulness= | head -1":
		return "mWakefulness=Awake", nil
	case "command -v sha256sum":
		return "/system/bin/sha256sum", nil
	case "mkdir -p " + remoteDir + "wallpapers":
		return "", nil
	case resolve:
		return d.owner, nil
	case focus:
		return "mResumedActivity: ActivityRecord{abc u0 " + d.front + " t2}", nil
	case start + stock, start + home:
		c := strings.TrimPrefix(cmd, start)
		p, _, _ := strings.Cut(c, "/")
		if d.mode[p] == "" || d.mode[p] == "3" {
			return "Error: actividad inhabilitada", nil
		}
		if c == home && d.fault == "launcher" || c == stock && d.fault == "original" {
			return "Error: actividad no disponible", nil
		}
		if c != home || d.fault != "foco" {
			d.front = c
		}
		return "Status: ok", nil
	case setHome + stock, setHome + home:
		if cmd == setHome+home && d.fault == "prioridad de fábrica" && d.mode[original] != "3" {
			return "Success", nil
		}
		d.owner = strings.TrimPrefix(cmd, setHome)
		return "Success", nil
	case homeCandidates:
		return stock + "\n" + home, nil
	case "input keyevent 3":
		d.front = d.owner
		return "", nil
	case "pm grant --user 0 " + app + " " + coarse, "pm revoke --user 0 " + app + " " + coarse:
		d.location = strings.HasPrefix(cmd, "pm grant ")
		return "", nil
	case "dumpsys package " + app + " | grep ACCESS_COARSE_LOCATION":
		return fmt.Sprint(coarse, ": granted=", d.location), nil
	case "dumpsys activity services " + app + " | grep binding=AppBindRecord | head -30":
		var bindings []string
		if d.settings[accessibility] == "1" {
			for _, svc := range strings.Split(d.settings[services], ":") {
				bindings = append(bindings, "binding=AppBindRecord{a "+svc+":system}")
			}
		}
		return strings.Join(bindings, "\n"), nil
	case primeQuery:
		return "versionCode=" + d.primeVersion + " minSdk=21\narm: [status=" + d.primeMode + "]", nil
	case "cmd package compile -m speed -f " + prime, "cmd package compile -m speed-profile -f " + prime, "cmd package compile -m quicken -f " + prime:
		if d.fault == "prime sin cambios" {
			return "Success", nil
		}
		d.primeMode = strings.Fields(cmd)[4]
		return "Success", nil
	case "cmd package compile -m speed -f " + app:
		return "Success", nil
	}
	switch {
	case strings.HasPrefix(cmd, "settings get "):
		v, ok := d.settings[strings.TrimPrefix(cmd, "settings get ")]
		if !ok {
			return "null", nil
		}
		return v, nil
	case strings.HasPrefix(cmd, "settings delete "):
		delete(d.settings, strings.TrimPrefix(cmd, "settings delete "))
		return "", nil
	case strings.HasPrefix(cmd, "settings put "):
		parts := strings.SplitN(cmd, " ", 5)
		val := parts[4]
		if !strings.HasPrefix(val, "'") || !strings.HasSuffix(val, "'") {
			d.t.Fatal("valor sin delimitar")
		}
		d.settings[parts[2]+" "+parts[3]] = strings.ReplaceAll(val[1:len(val)-1], "'\"'\"'", "'")
		return "", nil
	case strings.HasPrefix(cmd, "sha256sum "):
		path := strings.TrimPrefix(cmd, "sha256sum ")
		return fmt.Sprintf("%x  %s", sha256.Sum256(d.files[path]), path), nil
	case strings.HasPrefix(cmd, "pm list packages "):
		return d.list(cmd), nil
	case strings.HasPrefix(cmd, "dumpsys package ") && len(strings.Fields(cmd)) == 3:
		pkg := strings.Fields(cmd)[2]
		return "  User 0:\nPackages:\n  Package [" + pkg + "]:\n    User 0: installed=true enabled=" + d.mode[pkg] +
			"\n\nHidden system packages:\n  Package [" + pkg + "]:\n    User 0: installed=true enabled=3", nil
	case strings.HasPrefix(cmd, "pm disable-user --user 0 "):
		p := strings.TrimPrefix(cmd, "pm disable-user --user 0 ")
		want := home
		if p == app {
			want = stock
		}
		owner := want
		if p == original && d.fault == "prioridad de fábrica" {
			owner = stock
		}
		if d.front != want || d.owner != owner || d.mode[p] == "" || d.mode[p] == "3" {
			d.t.Fatalf("inhabilitación prematura o inesperada de %s", p)
		}
		d.mode[p] = "3"
		d.disabled = append(d.disabled, p)
		if d.fault == "recuperación" && p == original {
			d.front, d.owner = recoveryExample, recoveryExample
		}
		// Android ya hizo el cambio cuando se pierde la confirmación.
		if d.fault == "corte" && len(d.disabled) == 3 {
			d.offline = true
			return "", errors.New("desconexión simulada")
		}
		return "Package " + p + " new state: disabled-user", nil
	case strings.HasPrefix(cmd, "pm default-state --user 0 "), strings.HasPrefix(cmd, "pm enable --user 0 "):
		p := strings.Fields(cmd)[4]
		if d.mode[p] != "3" {
			d.t.Fatal("activación inesperada de " + p)
		}
		d.mode[p] = "0"
		if strings.HasPrefix(cmd, "pm enable ") {
			d.mode[p] = "1"
		}
		return "", nil
	case strings.HasPrefix(cmd, "pm clear "), strings.HasPrefix(cmd, "pm uninstall "):
		d.t.Fatalf("la limpieza debe conservar la aplicación y sus datos: %q", cmd)
		return "", nil
	}
	d.t.Fatalf("orden no reconocida por el simulador %q", cmd)
	return "", nil
}

func fullProfile() options {
	return options{Name: "TV del salón", Clean: true, MiCast: true, Talk: true, Xiaomi: true,
		Keys: true, Pairing: true, Wifi: true, Weather: true, Prime: true}
}

func (d *stickSim) install(o options) error {
	s := &run{tv: d}
	d.id = s.identify()
	enabled := s.preflight()
	if s.err != nil {
		return s.err
	}
	return s.install(d.id, d.path, o, enabled)
}

func (d *stickSim) saved() *backup {
	d.t.Helper()
	b, err := readBackup(d.path, d.id)
	if err != nil {
		d.t.Fatal(err)
	}
	return b
}

func (d *stickSim) checkRestored(wantMode, wantSettings map[string]string) {
	d.t.Helper()
	wantMode = maps.Clone(wantMode)
	wantMode[app] = "3"
	if d.owner != stock || d.front != stock || d.location || d.primeMode != "speed-profile" ||
		!maps.Equal(d.mode, wantMode) || !maps.Equal(d.settings, wantSettings) {
		d.t.Fatalf("restauración incompleta, Inicio %s, paquetes %v, ajustes %v", d.owner, d.mode, d.settings)
	}
	if _, err := os.Stat(d.path); !os.IsNotExist(err) {
		d.t.Fatal("la copia quedó pendiente de restaurar")
	}
}

func TestFlujoCompleto(t *testing.T) {
	d := newStick(t)
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	o := fullProfile()
	if err := d.install(o); err != nil {
		t.Fatal(err)
	}
	b := d.saved()
	if !b.Complete || !b.Installed || !b.ChangedAccess || !b.CompiledPrime || !b.Location ||
		len(b.Touched) != 21 || len(d.disabled) != 21 || len(b.Cleared) != 0 {
		t.Fatal("registro de limpieza incompleto")
	}
	for _, p := range packages {
		if !b.Touched[p.ID] || d.mode[p.ID] != "3" || b.Packages[p.ID] != modes[p.ID] {
			t.Errorf("estado incorrecto de %s", p.ID)
		}
	}
	if d.owner != home || d.front != home || d.primeMode != "speed" || !d.location ||
		d.settings[services] != settings[services]+":"+homeKey+":"+pairing {
		t.Fatal("configuración incompleta de Inicio, permisos o accesibilidad")
	}
	for _, f := range o.settings() {
		if d.settings[f.ID] != f.Label {
			t.Errorf("no se aplicó %s", f.ID)
		}
	}
	var cfg struct {
		Weather         bool     `json:"weather_by_ip"`
		Dock            []string `json:"dock_apps"`
		LibraryExcluded []string `json:"library_excluded_apps"`
	}
	if err := json.Unmarshal(d.files[remoteDir+"config.json"], &cfg); err != nil || !cfg.Weather || len(cfg.Dock) != 6 {
		t.Fatalf("configuración de clima o apps incorrecta %v", err)
	}
	if !slices.Contains(cfg.LibraryExcluded, remote) || d.mode[remote] != modes[remote] {
		t.Fatal("el mando del móvil debe quedar habilitado y oculto en la biblioteca")
	}
	for _, file := range []string{"amanecer", "dia", "atardecer", "noche"} {
		name := "wallpapers/" + file + ".jpg"
		want, err := lago.ReadFile("assets/lago/" + name)
		if err != nil || !bytes.Equal(d.files[remoteDir+name], want) {
			t.Errorf("falta el fondo %s", file)
		}
	}
	if err := (&run{tv: d}).restore(b, d.path, true); err != nil {
		t.Fatal(err)
	}
	if d.mode[updater] != modes[updater] || d.mode[original] != "3" || d.owner != home {
		t.Fatal("la restauración parcial modificó Inicio")
	}
	// Los cambios del usuario posteriores a la instalación se conservan.
	d.settings["global device_name"] = "Otro nombre"
	settings["global device_name"] = "Otro nombre"
	if err := (&run{tv: d}).restore(d.saved(), d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestFlujoConPrioridadDelInicioDeFabrica(t *testing.T) {
	d := newStick(t)
	d.fault = "prioridad de fábrica"
	o := fullProfile()
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(o); err != nil {
		t.Fatal(err)
	}
	b := d.saved()
	if !b.Complete || d.owner != home || d.front != home ||
		len(d.disabled) != len(packages) || d.disabled[0] != original {
		t.Fatal("no se completó el cambio de Inicio con la prioridad de fábrica")
	}
	if err := (&run{tv: d}).restore(b, d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestRecuperarCopiaAnteriorConBorrado(t *testing.T) {
	d := newStick(t)
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(fullProfile()); err != nil {
		t.Fatal(err)
	}
	b := d.saved()
	b.Cleared = []string{original}
	if err := save(d.path, b); err != nil {
		t.Fatal(err)
	}
	if err := (&run{tv: d}).restoreConfirmed(b, d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestFlujoFalloAntesDelCambio(t *testing.T) {
	for _, fault := range []string{"transferencia", "launcher", "foco"} {
		t.Run(fault, func(t *testing.T) {
			d := newStick(t)
			d.fault = fault
			modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
			if err := d.install(fullProfile()); err == nil {
				t.Fatal("se ignoró el fallo")
			}
			if !slices.Equal(d.disabled, []string{app}) {
				t.Fatal("se cambió un paquete del sistema")
			}
			d.checkRestored(modes, settings)
		})
	}
}

type installedWithoutConfirmation struct {
	*stickSim
	sameAPK bool
}

func (d installedWithoutConfirmation) Install(path string) error {
	if err := d.stickSim.Install(path); err != nil {
		return err
	}
	return errors.New("se perdió la confirmación de la instalación")
}

func (d installedWithoutConfirmation) Shell(cmd string) (string, error) {
	const installedPath = "/data/app/" + app + "-abc123==/base.apk"
	switch cmd {
	case "pm path --user 0 " + app:
		return "package:" + installedPath, nil
	case "sha256sum '" + installedPath + "'":
		if !d.sameAPK {
			return "0000  " + installedPath, nil
		}
		return fmt.Sprintf("%x  %s", sha256.Sum256(apk), installedPath), nil
	default:
		return d.stickSim.Shell(cmd)
	}
}

func TestRecuperarInstalacionSinConfirmacion(t *testing.T) {
	for _, sameAPK := range []bool{true, false} {
		t.Run(fmt.Sprintf("APK del ZIP=%t", sameAPK), func(t *testing.T) {
			d := newStick(t)
			s := run{tv: installedWithoutConfirmation{d, sameAPK}}
			d.id = s.identify()
			beforeModes, beforeSettings := maps.Clone(d.mode), maps.Clone(d.settings)
			if err := s.install(d.id, d.path, options{}, s.preflight()); err == nil {
				t.Fatal("se ignoró la respuesta perdida")
			}
			if len(d.files) != 0 {
				t.Fatal("se escribieron archivos antes de validar el APK")
			}
			if sameAPK {
				d.checkRestored(beforeModes, beforeSettings)
				return
			}
			beforeModes[app] = "0"
			if !maps.Equal(d.mode, beforeModes) || !maps.Equal(d.settings, beforeSettings) || d.front != stock {
				t.Fatal("la recuperación alteró un APK sin verificar o los ajustes")
			}
			d.saved()
		})
	}
}

func TestFlujoCorteYRecuperacion(t *testing.T) {
	d := newStick(t)
	d.fault = "corte"
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(fullProfile()); err == nil || !d.offline {
		t.Fatal("no detectó el corte de conexión")
	}
	b := d.saved()
	if b.Complete || len(b.Touched) != 3 || !b.Touched[d.disabled[2]] {
		t.Fatal("faltó conservar los cambios pendientes al perder conexión")
	}
	// Un paquete aún no procesado fue desactivado por otro medio.
	d.mode[updater] = "3"
	modes[updater] = "3"
	d.offline = false
	recovery := &run{tv: d}
	if recovery.identify() != b.ID || recovery.err != nil {
		t.Fatal("falló la identificación tras reconectar")
	}
	if err := recovery.restore(b, d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestFlujoProteccionAntesDeInstalar(t *testing.T) {
	for _, scenario := range []string{"recuperación", "lector activo", "CleanYourTV instalado", "Mi TV Kit instalado"} {
		t.Run(scenario, func(t *testing.T) {
			d := newStick(t)
			switch scenario {
			case "recuperación":
				d.front = recoveryExample
			case "lector activo":
				d.settings[services] = talk + "/.TalkBackService"
			case "CleanYourTV instalado":
				d.mode["com.gathin.tvhome"] = "1"
			case "Mi TV Kit instalado":
				d.mode[app] = "3"
			}
			modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
			err := d.install(fullProfile())
			if err == nil || scenario == "recuperación" && !errors.Is(err, errRecovery) {
				t.Fatalf("falló la detección previa de %s, error %v", scenario, err)
			}
			if !maps.Equal(modes, d.mode) || !maps.Equal(settings, d.settings) || len(d.files) > 0 || len(d.disabled) > 0 {
				t.Fatal("se alteró el estado del dispositivo")
			}
		})
	}
}

func TestFlujoRecoveryActivity(t *testing.T) {
	d := newStick(t)
	d.fault = "recuperación"
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(fullProfile()); err == nil || !strings.Contains(err.Error(), "recuperación") {
		t.Fatalf("faltó comunicar el desvío a la pantalla de recuperación, error %v", err)
	}
	if !slices.Equal(d.disabled, []string{original, app}) {
		t.Fatal("se continuó limpiando tras la pantalla de recuperación")
	}
	d.checkRestored(modes, settings)
}

func TestFlujoConservarAlternativaHastaConfirmarOriginal(t *testing.T) {
	d := newStick(t)
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	if err := d.install(options{}); err != nil {
		t.Fatal(err)
	}
	d.fault = "original"
	if err := (&run{tv: d}).restore(d.saved(), d.path, false); err == nil || d.mode[app] == "3" || d.mode[original] == "3" {
		t.Fatal("faltó conservar ambos inicios tras el fallo de restauración")
	}
	d.fault = ""
	if err := (&run{tv: d}).restore(d.saved(), d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestFlujoPaquetesPrevios(t *testing.T) {
	d := newStick(t)
	d.mode[cast] = "3"
	delete(d.mode, talk)
	delete(d.settings, services)
	d.settings[accessibility] = "0"
	modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
	o := fullProfile()
	o.Wifi, o.Weather = false, false
	if err := d.install(o); err != nil {
		t.Fatal(err)
	}
	b := d.saved()
	if len(b.Touched) != 19 || b.Touched[cast] || b.Touched[talk] || d.location ||
		!bytes.Contains(d.files[remoteDir+"config.json"], []byte("\"weather_by_ip\":false")) {
		t.Fatal("no se respetaron los permisos, las exclusiones o los paquetes previos")
	}
	if err := (&run{tv: d}).restore(b, d.path, false); err != nil {
		t.Fatal(err)
	}
	d.checkRestored(modes, settings)
}

func TestRecuperacionConfirmada(t *testing.T) {
	for _, partial := range []bool{false, true} {
		for _, scenario := range []string{"Inicio", "app abierta", "reproducción", "recuperación", "otra actividad", "copia cambiada"} {
			t.Run(fmt.Sprintf("%s/soloActualizador=%t", scenario, partial), func(t *testing.T) {
				d := installedKit(t)
				b := d.saved()
				switch scenario {
				case "app abierta":
					d.front = "org.example/.Player"
				case "otra actividad":
					d.front = recoveryExample + "Fake"
				case "reproducción":
					d.fault = scenario
				case "recuperación":
					d.front = recoveryExample
				case "copia cambiada":
					b.Complete = false
				}
				modes, settings := maps.Clone(d.mode), maps.Clone(d.settings)
				before := d.front
				err := (&run{tv: d}).restoreConfirmed(b, d.path, partial)
				if scenario != "Inicio" && (partial || scenario != "recuperación") {
					if err == nil || !maps.Equal(d.mode, modes) || !maps.Equal(d.settings, settings) || d.front != before {
						t.Fatal("la opción debía detenerse sin cambios", err)
					}
					d.saved()
					return
				}
				if err != nil || d.mode[updater] == "3" || partial && d.front != home || !partial && d.front != stock {
					t.Fatal("recuperación incorrecta", err)
				}
			})
		}
	}
}
