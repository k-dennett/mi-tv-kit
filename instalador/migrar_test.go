package main

import (
	"bytes"
	"crypto/sha256"
	"errors"
	"fmt"
	"maps"
	"os"
	"strings"
	"testing"
)

type migrationSim struct {
	*stickSim
	oldGrant    bool
	oldFineOnly bool
	installs    int
	previewName bool
}

func migrationStick(t *testing.T) *migrationSim {
	d := &migrationSim{stickSim: newStick(t), oldGrant: true}
	for _, p := range packages {
		d.mode[p.ID] = "3"
	}
	d.mode[legacyApp] = "0"
	d.owner, d.front = legacyHome, legacyHome
	d.settings[dreamSetting] = legacyApp + "/.ClockDream"
	d.settings[services] = legacyApp + "/.HomeKeyService:org.example/.Reader:" + legacyApp + "/" + legacyApp + ".GoPairingFocus"
	d.id = (&run{tv: d}).identify()
	return d
}

func (d *migrationSim) Install(local string) error {
	m, err := readKitMigration(migrationPath(d.path), d.id)
	if err != nil || m.Phase != "pendiente" {
		d.t.Fatal("faltó la copia de migración antes de instalar")
	}
	data, err := os.ReadFile(local)
	if err != nil || !bytes.Equal(data, apk) || d.mode[app] != "" {
		d.t.Fatal("APK incorrecto o intento de reemplazo")
	}
	d.installs++
	d.mode[app] = "0"
	// La elección de HOME puede desaparecer aunque el host nunca reciba Success.
	d.owner = "android/.ResolverActivity"
	if d.fault == "install" {
		return errors.New("confirmación perdida")
	}
	return nil
}

func (d *migrationSim) Shell(cmd string) (string, error) {
	const apkPath = "/data/app/" + app + "-abc123==/base.apk"
	if d.offline {
		return "", errors.New("sin conexión")
	}
	switch cmd {
	case "settings get global device_name":
		if d.previewName {
			d.previewName = false
			return d.stickSim.Shell(cmd)
		}
	case focus, resolve:
		status, err := d.stickSim.Shell(cmd)
		if d.fault == "nombre completo" {
			status = strings.ReplaceAll(status, legacyHome, legacyApp+"/"+legacyApp+".MainActivity")
		}
		return status, err
	case "dumpsys package " + legacyApp + " | grep ACCESS_COARSE_LOCATION",
		"dumpsys package " + legacyApp + " | grep -E 'ACCESS_(COARSE|FINE)_LOCATION'":
		if d.oldFineOnly {
			if strings.HasSuffix(cmd, "grep ACCESS_COARSE_LOCATION") {
				return "", errors.New("ADB devolvió el código 1")
			}
			const fine = "android.permission.ACCESS_FINE_LOCATION"
			if d.oldGrant {
				return fine + "\n" + fine + ": granted=true", nil
			}
			return fine, nil
		}
		return fmt.Sprint(coarse, ": granted=", d.oldGrant), nil
	case "pm path --user 0 " + app:
		return "package:" + apkPath, nil
	case "sha256sum '" + apkPath + "'":
		if d.fault == "firma" {
			return "0000  " + apkPath, nil
		}
		return fmt.Sprintf("%x  %s", sha256.Sum256(apk), apkPath), nil
	case start + legacyHome:
		d.front = legacyHome
		return "Status: ok", nil
	case setHome + legacyHome:
		d.owner = legacyHome
		return "Success", nil
	case "dumpsys activity services " + legacyApp + " | grep binding=AppBindRecord | head -30":
		if d.fault == "sin enlace anterior" {
			return "", nil
		}
		return d.stickSim.Shell("dumpsys activity services " + app + " | grep binding=AppBindRecord | head -30")
	case "dumpsys activity services " + app + " | grep binding=AppBindRecord | head -30":
		if d.fault == "enlace sobrante" {
			return "binding=AppBindRecord{b " + pairing + ":system}", nil
		}
		if d.fault == "atajos" {
			return "", nil
		}
		if d.fault == "corte" {
			d.offline = true
			d.fault = ""
			return "", errors.New("corte")
		}
	}
	for _, prefix := range []string{"pm disable", "pm enable", "pm clear", "pm uninstall", "settings delete", "settings get global device_name"} {
		if strings.HasPrefix(cmd, prefix) {
			d.t.Fatal("acción ajena a la migración", cmd)
		}
	}
	return d.stickSim.Shell(cmd)
}

func (d *migrationSim) migrate(weather, reuse bool) error {
	return (&run{tv: d}).migrate(d.id, d.path, weather, reuse)
}
func (d *migrationSim) undo() error {
	return (&run{tv: d}).undoMigration(d.id, d.path, nil)
}
func (d *migrationSim) checkOld(want map[string]string) {
	d.t.Helper()
	if d.owner != legacyHome || d.front != legacyHome || d.location || !maps.Equal(d.settings, want) || d.mode[legacyApp] != "0" {
		d.t.Fatalf("no se restableció el Inicio anterior. %s %v", d.owner, d.settings)
	}
	if m, err := readKitMigration(migrationPath(d.path), d.id); err != nil || m.Phase != "revertida" {
		d.t.Fatal("no se registró la vuelta al Inicio anterior", err)
	}
}

func TestMigrarIdaVuelta(t *testing.T) {
	d := migrationStick(t)
	old := maps.Clone(d.settings)
	previousModes := maps.Clone(d.mode)
	previousModes[app] = "0"
	d.fault = "nombre completo"
	if err := d.migrate(true, true); err == nil || d.installs != 0 {
		t.Fatal("usó una autorización para conservar preferencias al instalar desde cero")
	}
	if err := d.migrate(false, false); err != nil {
		t.Fatal(err)
	}
	if d.owner != home || d.front != home || !maps.Equal(d.mode, previousModes) || !d.location || !d.oldGrant ||
		d.settings[services] != homeKey+":org.example/.Reader:"+pairing || d.settings[dreamSetting] != kitDream ||
		!bytes.Contains(d.files[remoteDir+"config.json"], []byte("\"weather_by_ip\":false")) || len(d.files) != 5 {
		t.Fatal("el nuevo Inicio no conservó las funciones seleccionadas")
	}
	path := migrationPath(d.path)
	if err := validKitMigration(path, d.id); err != nil {
		t.Fatal(err)
	}
	data, err := os.ReadFile(path)
	if err != nil || bytes.Contains(data, []byte("org.example")) || bytes.Contains(data, []byte("SIMULACION")) ||
		bytes.Contains(data, []byte(old["global device_name"])) {
		t.Fatal("datos privados en la copia")
	}
	d.settings[services] += ":org.other/.HomeKeyService"
	old[services] += ":org.other/.HomeKeyService"
	if err := d.undo(); err != nil {
		t.Fatal(err)
	}
	d.checkOld(old)
	if validKitMigration(path, d.id) == nil {
		t.Fatal("se aceptó como activa una migración revertida")
	}
	if reuse, err := (&run{tv: d}).reuseMigration(d.id, d.path); err != nil || !reuse {
		t.Fatal("no detectó preferencias previas", err)
	}
	if err := d.migrate(false, true); err == nil {
		t.Fatal("reutilizó preferencias sin confirmación")
	}
	d.fault = "firma"
	if err := d.migrate(true, true); err == nil {
		t.Fatal("reutilizó una instalación desconocida")
	}
	d.fault = "nombre completo"
	d.files[remoteDir+"config.json"] = []byte("preferencia personalizada")
	if err := d.migrate(true, true); err != nil {
		t.Fatal(err)
	}
	if d.installs != 1 || string(d.files[remoteDir+"config.json"]) != "preferencia personalizada" {
		t.Fatal("se reemplazó el tema al reactivar")
	}
	if err := d.undo(); err != nil {
		t.Fatal(err)
	}
	d.checkOld(old)
	if _, err := os.Stat(d.path); !os.IsNotExist(err) {
		t.Fatal("creó una copia ajena a la migración")
	}
}

func TestMigrarCopiaAndroidTV(t *testing.T) {
	d := migrationStick(t)
	want := []byte("copia pendiente de Android TV")
	if err := os.WriteFile(d.path, want, 0600); err != nil {
		t.Fatal(err)
	}
	if err := d.migrate(true, false); err == nil || d.installs != 0 {
		t.Fatal("migró con una recuperación de Android TV pendiente")
	}
	if got, err := os.ReadFile(d.path); err != nil || !bytes.Equal(got, want) {
		t.Fatal("modificó la copia de Android TV")
	}
}

func TestMigrarSinPermisosAdicionales(t *testing.T) {
	d := migrationStick(t)
	d.oldGrant = false
	d.settings[services] = "org.example/.Reader"
	d.settings[dreamSetting] = "org.example/.Dream"
	want := maps.Clone(d.settings)
	if err := d.migrate(true, false); err != nil {
		t.Fatal(err)
	}
	if d.location || !maps.Equal(want, d.settings) {
		t.Fatal("añadió permisos, atajos o cambió ajustes")
	}
	if err := d.undo(); err != nil {
		t.Fatal(err)
	}
	d.checkOld(want)
}

func TestMigrarDesdeCleanYourTV38(t *testing.T) {
	for _, tc := range []struct {
		name    string
		granted bool
	}{{"permiso concedido", true}, {"permiso solo declarado", false}} {
		t.Run(tc.name, func(t *testing.T) {
			d := migrationStick(t)
			d.oldFineOnly, d.oldGrant = true, tc.granted
			d.settings[services] = legacyApp + "/.HomeKeyService"
			before := maps.Clone(d.settings)
			if err := d.migrate(false, false); err != nil {
				t.Fatal(err)
			}
			m, err := readKitMigration(migrationPath(d.path), d.id)
			if err != nil || m.Grant != tc.granted || d.location != tc.granted || d.oldGrant != tc.granted ||
				d.front != home || d.settings[dreamSetting] != kitDream {
				t.Fatal("no se conservó el estado de ubicación o Inicio durante la migración", err)
			}
			if err := d.undo(); err != nil {
				t.Fatal(err)
			}
			d.checkOld(before)
			if d.oldGrant != tc.granted {
				t.Fatal("la recuperación cambió el permiso de CleanYourTV")
			}
		})
	}
}

func TestMigrarRecuperarErrores(t *testing.T) {
	for _, fault := range []string{"install", "transferencia", "launcher", "foco", "atajos", "corte"} {
		t.Run(fault, func(t *testing.T) {
			d := migrationStick(t)
			want := maps.Clone(d.settings)
			d.fault = fault
			if err := d.migrate(true, false); err == nil {
				t.Fatal("se ignoró un error de migración")
			}
			if fault == "corte" {
				if !d.offline {
					t.Fatal("faltó interrumpir el enlace")
				}
				d.offline = false
				if err := d.undo(); err != nil {
					t.Fatal(err)
				}
			}
			d.checkOld(want)
			if fault == "transferencia" {
				d.fault = ""
				if reuse, err := (&run{tv: d}).reuseMigration(d.id, d.path); err != nil || reuse {
					t.Fatal("tras una transferencia incompleta se debe volver a preguntar por el clima")
				}
				if err := d.migrate(false, false); err != nil || len(d.files) != 5 || d.installs != 1 ||
					!bytes.Contains(d.files[remoteDir+"config.json"], []byte("\"weather_by_ip\":false")) {
					t.Fatal("no completó la transferencia pendiente", err)
				}
			}
		})
	}
}

func TestMigrarRestaurarEnlacesPerdidos(t *testing.T) {
	for _, missing := range []string{"servicios", "accesibilidad", "un enlace", "duplicados", "reloj ajeno"} {
		t.Run(missing, func(t *testing.T) {
			d := migrationStick(t)
			const oldKey = legacyApp + "/.HomeKeyService"
			const oldFocus = legacyApp + "/" + legacyApp + ".GoPairingFocus"
			d.settings[services] = oldKey + ":" + oldFocus
			want := maps.Clone(d.settings)
			if err := d.migrate(false, false); err != nil {
				t.Fatal(err)
			}
			delete(d.settings, dreamSetting)
			switch missing {
			case "servicios":
				delete(d.settings, services)
			case "accesibilidad":
				d.settings[services] = ""
				d.settings[accessibility] = "0"
			case "un enlace":
				d.settings[services] = "org.example/.Reader:" + homeKey + ":" + component + "InputKeyService"
				want[services] = "org.example/.Reader:" + want[services]
			case "duplicados":
				d.settings[services] += ":" + oldKey + ":" + legacyApp + "/.GoPairingFocus"
			case "reloj ajeno":
				d.settings[dreamSetting] = "org.other/.Clock"
				want[dreamSetting] = d.settings[dreamSetting]
			}
			if err := d.undo(); err != nil {
				t.Fatal(err)
			}
			d.checkOld(want)
		})
	}
}

func TestMigrarQuitarServiciosNuevos(t *testing.T) {
	d := migrationStick(t)
	d.settings[services] = "org.example/.Reader"
	d.settings[dreamSetting] = "org.example/.Clock"
	want := maps.Clone(d.settings)
	if err := d.migrate(false, false); err != nil {
		t.Fatal(err)
	}
	d.settings[services] = pairing + ":" + d.settings[services] + ":" + homeKey
	d.settings[dreamSetting] = kitDream
	if err := d.undo(); err == nil {
		t.Fatal("dio por recuperado un reloj sin referencia anterior")
	}
	d.settings[dreamSetting] = want[dreamSetting]
	if err := d.undo(); err != nil {
		t.Fatal(err)
	}
	d.checkOld(want)
}

func TestMigrarNoActivarTerceros(t *testing.T) {
	d := migrationStick(t)
	want := maps.Clone(d.settings)
	if err := d.migrate(false, false); err != nil {
		t.Fatal(err)
	}
	d.settings[accessibility] = "0"
	before := d.settings[services]
	if err := d.undo(); err == nil || !strings.Contains(err.Error(), "terceros") {
		t.Fatal("faltó avisar de los servicios ajenos guardados", err)
	}
	if d.settings[accessibility] != "0" || d.settings[services] != before {
		t.Fatal("se modificó la accesibilidad apagada con servicios ajenos guardados")
	}
	if m, err := readKitMigration(migrationPath(d.path), d.id); err != nil || m.Phase == "revertida" {
		t.Fatal("se dio por finalizada una recuperación pendiente")
	}
	d.settings[accessibility] = "1"
	if err := d.undo(); err != nil {
		t.Fatal(err)
	}
	d.checkOld(want)
}

func TestMigrarVerificarEnlacesAlVolver(t *testing.T) {
	for _, fault := range []string{"sin enlace anterior", "enlace sobrante"} {
		t.Run(fault, func(t *testing.T) {
			d := migrationStick(t)
			want := maps.Clone(d.settings)
			if err := d.migrate(false, false); err != nil {
				t.Fatal(err)
			}
			d.fault = fault
			if err := d.undo(); err == nil {
				t.Fatal("aceptó enlaces incorrectos al restaurar")
			}
			if m, err := readKitMigration(migrationPath(d.path), d.id); err != nil || m.Phase == "revertida" {
				t.Fatal("faltó conservar la recuperación pendiente")
			}
			d.fault = ""
			if err := d.undo(); err != nil {
				t.Fatal(err)
			}
			d.checkOld(want)
		})
	}
}

func TestMigrarValidaciones(t *testing.T) {
	d := migrationStick(t)
	d.owner = stock
	if err := d.migrate(false, false); err == nil || d.installs != 0 {
		t.Fatal("migró otro launcher")
	}
	d.owner = legacyHome
	d.mode[app] = "0"
	if err := d.migrate(true, false); err == nil {
		t.Fatal("adoptó una instalación sin copia previa")
	}
	delete(d.mode, app)
	if err := d.migrate(false, false); err != nil {
		t.Fatal(err)
	}
	path := migrationPath(d.path)
	if err := validKitMigration(path, strings.Repeat("a", 64)); err == nil {
		t.Fatal("aceptó una copia de otro Stick")
	}
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	data = bytes.Replace(data, []byte(".HomeKeyService"), []byte(".UnknownService"), 1)
	if err := os.WriteFile(path, data, 0600); err != nil {
		t.Fatal(err)
	}
	if err := d.undo(); err == nil || d.owner != home {
		t.Fatal("aceptó componentes ajenos a la migración")
	}
}
