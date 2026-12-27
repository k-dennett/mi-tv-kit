package main

import (
	"bytes"
	"crypto/sha256"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"regexp"
	"slices"
	"strconv"
	"strings"
	"time"

	"mitvkit/internal/version"
)

// La instalación normal sigue usando -R. Solo el asistente de actualización
// pide esta capacidad y nunca intenta desinstalar si Android rechaza la firma.
type kitUpdater interface {
	Update(string) error
}

const kitCodeQuery = "dumpsys package " + app + " | grep -E '^[[:space:]]*versionCode='"

func (s *run) kitVersion() int {
	line := s.cmd(kitCodeQuery)
	if !strings.ContainsAny(line, "\n\r") {
		if field, ok := strings.CutPrefix(line, "versionCode="); ok {
			value, _, _ := strings.Cut(field, " ")
			if code, err := strconv.Atoi(value); err == nil && code > 0 && strconv.Itoa(code) == value {
				return code
			}
		}
	}
	s.require(false, "Android no confirmó la versión instalada de Mi TV Kit")
	return 0
}

// En PI.2055 el APK se instala como un único base.apk. Antes de reactivar
// una versión ya instalada, comprobar que corresponde a este mismo ZIP.
func (s *run) verifyKitAPK() {
	location := s.cmd("pm path --user 0 " + app)
	pattern := "^package:(/data/app/" + regexp.QuoteMeta(app) + "-[a-zA-Z0-9_=-]+/base\\.apk)$"
	match := regexp.MustCompile(pattern).FindStringSubmatch(location)
	if len(match) != 2 {
		s.require(false, "Android no identificó un APK único de Mi TV Kit")
		return
	}
	sum := s.cmd("sha256sum " + quote(match[1]))
	s.require(strings.HasPrefix(sum, fmt.Sprintf("%x ", sha256.Sum256(apk))),
		"el APK instalado no coincide con el del asistente. Usa el ZIP de la instalación o una versión superior firmada con la misma clave")
}

type kitAccess struct {
	keys, pairing, wifi bool
}

func (s *run) kitAccess() kitAccess {
	a := kitAccess{wifi: s.migrationLocation(app)}
	if s.get(accessibility) == "1" {
		list := assistList(s.get(services))
		a.keys = slices.Contains(list, homeKey)
		a.pairing = slices.Contains(list, pairing)
	}
	return a
}

type kitPlan struct {
	access               kitAccess
	code                 int
	enabled              string
	reactivate, migrated bool
	newCopy              updatePoint
}

// restore archiva la copia al completar la vuelta a Android TV. Una copia
// pendiente nunca se reutiliza como prueba de que esa vuelta ya terminó.
func checkKitBackup(path, id string, restored bool) error {
	const missing = "la copia de este Stick no se pudo validar. Se conserva sin cambios. Comprueba la copia en el computador de la instalación"
	if !restored {
		b, err := readBackup(path, id)
		if err != nil || !b.Installed || !b.Complete || !b.hasHome() {
			return errors.New(missing)
		}
		return nil
	}
	dir := filepath.Dir(path)
	items, err := os.ReadDir(dir)
	if err == nil {
		prefix := filepath.Base(path) + "."
		for i := len(items) - 1; i >= 0; i-- {
			item := items[i]
			stamp, ok := strings.CutPrefix(item.Name(), prefix)
			if !ok || !item.Type().IsRegular() || !strings.HasSuffix(stamp, ".restaurada") {
				continue
			}
			if _, err := time.Parse("20060102-150405", strings.TrimSuffix(stamp, ".restaurada")); err != nil {
				continue
			}
			b, err := readBackup(filepath.Join(dir, item.Name()), id)
			if err != nil || !b.hasHome() {
				return errors.New(missing)
			}
			// Un intento fallido de reactivación también queda archivado.
			if b.Installed && b.Complete {
				return nil
			}
		}
	}
	return errors.New("falta la copia de la restauración de Android TV. Usa el computador donde recuperaste el Inicio original")
}

func (s *run) kitPlan(id, path string) (kitPlan, error) {
	var p kitPlan
	s.require(s.identify() == id, "cambió el Stick")
	s.idle()
	all := s.cmd("pm list packages -u --user 0")
	enabled, disabled := s.cmd(basicList), s.cmd(disabledList)
	p.enabled = enabled
	s.require(containsPkg(all, original) && containsPkg(enabled, "com.android.tv.settings") &&
		!strings.Contains(all, "package:com.cvte."), "no se confirmó el sistema de Xiaomi")
	s.require(containsPkg(all, app) && containsPkg(enabled, app) != containsPkg(disabled, app),
		"Mi TV Kit debe estar instalado. Para empezar desde Android TV elige Instalar")
	p.reactivate = containsPkg(disabled, app)
	p.migrated = containsPkg(all, legacyApp)
	if p.reactivate {
		s.require(!p.migrated, "para volver desde CleanYourTV usa la opción de migración")
		s.require(containsPkg(enabled, original), "el Inicio de Android TV debe estar habilitado")
		s.checkHome(stock)
	} else {
		s.checkHome(home)
	}
	s.require(s.cmd("command -v sha256sum") != "", "el Stick no puede verificar la actualización")
	p.code = s.kitVersion()
	s.require(p.code <= version.Code, "el Stick ya tiene una versión más reciente. Descarga un ZIP actualizado")
	if s.err != nil {
		return p, s.err
	}
	// Una copia ausente permite crear una nueva. Una copia ajena, incompleta
	// o pendiente de recuperación debe seguir bloqueando la actualización.
	target, other := path, migrationPath(path)
	if p.migrated {
		target, other = other, target
		if !containsPkg(enabled, legacyApp) || containsPkg(disabled, legacyApp) {
			return p, errors.New("debe estar habilitado el Inicio anterior para poder volver a él")
		}
	}
	if err := noOtherRecovery(other); err != nil {
		return p, err
	}
	info, err := os.Lstat(target)
	switch {
	case p.reactivate:
		if !os.IsNotExist(err) {
			return p, errors.New("hay una copia pendiente de Android TV. Revisa la opción Recuperar")
		}
		if err = checkKitBackup(path, id, true); err != nil {
			return p, err
		}
	case os.IsNotExist(err):
		stockEnabled := containsPkg(enabled, original)
		if !p.migrated && stockEnabled == containsPkg(disabled, original) {
			return p, errors.New("no se confirmó el estado del Inicio de Android TV para crear la copia")
		}
		p.access = s.kitAccess()
		clock := s.get(dreamSetting)
		s.require(clock != "" && !strings.ContainsAny(clock, "\r\n"), "no se pudo comprobar el salvapantallas")
		p.newCopy = updatePoint{VersionCode: p.code, StockEnabled: stockEnabled, Keys: p.access.keys,
			Pairing: p.access.pairing, Location: p.access.wifi, KitClock: clock == kitDream}
	case err != nil || !info.Mode().IsRegular():
		return p, errors.New("no se puede comprobar la copia local. Revisa la carpeta MiTVKit")
	case p.migrated:
		if err = validKitMigration(target, id); err != nil {
			return p, fmt.Errorf("revisa la copia de migración. %w", err)
		}
	default:
		if err = checkKitBackup(path, id, false); err != nil {
			return p, err
		}
	}
	if p.code == version.Code {
		s.verifyKitAPK()
	} else if !p.reactivate && p.newCopy.VersionCode == 0 {
		p.access = s.kitAccess()
	}
	return p, s.err
}

func noOtherRecovery(other string) error {
	if _, err := os.Lstat(other); !os.IsNotExist(err) {
		return errors.New("hay otra copia de recuperación o no se pudo comprobar su estado. Revisa el Inicio anterior")
	}
	return nil
}

// Crear una ruta de regreso al Inicio, sin atribuir a Mi TV Kit cambios
// anteriores. Releer desde disco antes de permitir la sustitución del APK.
func (p kitPlan) saveUpdatePoint(path, id string) error {
	target, other := path, migrationPath(path)
	if p.migrated {
		target, other = other, target
		m := kitMigration{ID: id, Phase: "activa", ThemeReady: true, Update: &p.newCopy}
		if err := writeMigration(target, m, true); err != nil {
			return err
		}
		if saved, err := readKitMigration(target, id); err != nil || !reflect.DeepEqual(saved, m) {
			return errors.New("no se pudo verificar la nueva copia de migración")
		}
	} else {
		b := &backup{ID: id, Installed: true, Complete: true, Update: &p.newCopy,
			Packages: map[string]string{}, Before: map[string]string{}, Applied: map[string]string{}}
		if err := writeBackup(target, b, true); err != nil {
			return err
		}
		if saved, err := readBackup(target, id); err != nil || !reflect.DeepEqual(saved, b) {
			return errors.New("no se pudo verificar la nueva copia de actualización")
		}
	}
	if err := noOtherRecovery(other); err != nil {
		return err
	}
	fmt.Println("Nueva copia de actualización verificada en", target)
	return nil
}

// El gestor de paquetes de Android valida la firma y prohíbe instalar una
// versión inferior. Conservar el tema y la copia original sin reescribirlos.
func (s *run) upgradeKit() error {
	d, ok := s.tv.(kitUpdater)
	if !ok || !bytes.HasPrefix(apk, []byte("PK")) {
		return errors.New("faltan las herramientas o el APK para actualizar")
	}
	dir, err := os.MkdirTemp("", "mi-tv-kit-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	file := filepath.Join(dir, "launcher.apk")
	if err = os.WriteFile(file, apk, 0600); err != nil {
		return err
	}
	if err = d.Update(file); err != nil {
		return fmt.Errorf("%w. Conserva la app y la copia. Si cambió la firma, usa un ZIP firmado con la misma clave que la app instalada", err)
	}
	s.pause(4 * time.Second)
	s.require(s.kitVersion() == version.Code, "no se confirmó la nueva versión de Mi TV Kit")
	s.verifyKitAPK()
	return s.err
}

func (c console) updateKit(s *run, id, path, ip string) error {
	plan, err := s.kitPlan(id, path)
	if err != nil {
		return err
	}
	previewKit(s.tv, true)
	same := plan.code == version.Code && !plan.reactivate
	needsCopy := plan.newCopy.VersionCode != 0
	if same && !needsCopy {
		return c.checkCurrentKit(s, id, path, plan)
	}
	word := "ACTUALIZAR"
	if needsCopy {
		fmt.Println("Falta la copia anterior. Se guardará y verificará el estado actual del Inicio en este computador antes de continuar.")
		fmt.Println(recoveryScope(plan.migrated))
		fmt.Println("Tus datos y preferencias siguen en el Stick. La copia no incluye datos privados de las aplicaciones.")
		if same {
			word = "GUARDAR"
			fmt.Println("Ya tienes esta versión. Solo se creará la copia, sin reinstalar.")
		}
	}
	fmt.Println("Se conservan el tema, las preferencias y los datos. No se repetirá la limpieza.")
	if plan.code < version.Code {
		fmt.Println("El ZIP incluye una revisión más reciente. Android comprobará la firma antes de instalarla.")
	}
	var o options
	if plan.reactivate {
		word = "REACTIVAR"
		fmt.Println("Mi TV Kit volverá a ser tu Inicio. Se guardará una copia nueva y se aplicarán las animaciones a 0,5×, el salvapantallas a 5 min y el reposo a 15 min.")
		fmt.Println("Se conservará la preferencia de clima. Si está activo, ipwho.is recibe la IP pública y Open-Meteo las coordenadas aproximadas.")
		o.Keys = c.yes("¿Activar los atajos del mando? Accesibilidad permite filtrar teclas.")
		o.Pairing = c.yes("¿Enfocar Aceptar al vincular? Accesibilidad puede leer ventanas de Ajustes. Tú confirmas.")
		o.Wifi = c.yes("¿Mostrar el nombre del Wi-Fi con permiso de ubicación aproximada?")
	}
	if c.read("Escribe "+word+" para continuar en "+ip+" o pulsa Intro para salir") != word {
		return nil
	}
	current, err := s.kitPlan(id, path)
	if err != nil {
		return err
	}
	// La lista es una referencia informativa, no una razón para rechazar una actualización
	// si otra aplicación cambió mientras el usuario leía el resumen.
	plan.enabled = current.enabled
	if current != plan {
		return errors.New("cambió la instalación. Comprueba el Stick y vuelve a intentarlo")
	}
	if needsCopy {
		if err := plan.saveUpdatePoint(path, id); err != nil {
			return fmt.Errorf("no se completó la copia de recuperación. El Stick sigue sin cambios. %w", err)
		}
		if same {
			return c.checkCurrentKit(s, id, path, plan)
		}
	}
	fmt.Println("[2/4] Identidad, copia y estado del Stick verificados")
	if plan.reactivate {
		if err := s.checkReactivationConsent(o); err != nil {
			return err
		}
	}
	if plan.code < version.Code {
		fmt.Println("[3/4] Instalando y comprobando Mi TV Kit", version.Name)
		if err := s.upgradeKit(); err != nil {
			return err
		}
	}
	if plan.reactivate {
		if plan.code == version.Code {
			fmt.Println("[3/4] Reactivando Inicio y los ajustes elegidos")
		}
		if err := s.reactivateKit(id, path, o); err != nil {
			return err
		}
		showReport(s.tv, id, path, plan.enabled, false)
		c.offerKeyboard(s, id)
		return nil
	}
	// Mi TV Kit ya era el Inicio y upgradeKit verificó el nuevo APK.
	// No lanzar otra tarea de prueba en paralelo con el Inicio de Android.
	if lastLine(s.cmd(resolve)) != home {
		s.cmd(setHome + home)
	}
	s.cmd("input keyevent 3")
	s.pause(2 * time.Second)
	s.checkHome(home)
	if s.err != nil {
		return fmt.Errorf("no se pudo verificar el Inicio actualizado. Conserva la copia y usa la opción de volver al Inicio anterior si lo necesitas. %w", s.err)
	}
	s.require(s.kitAccess() == plan.access, "Mi TV Kit se actualizó pero cambiaron los permisos. Revisa Accesibilidad y Ubicación en Ajustes antes de continuar")
	if s.err != nil {
		return s.err
	}
	showReport(s.tv, id, path, plan.enabled, plan.migrated)
	fmt.Println("Mi TV Kit", version.Name, "actualizado. Comprueba la casita y los atajos que tenías activos.")
	c.offerKeyboard(s, id)
	return c.finishPrime(s, id, path, plan)
}

func (c console) checkCurrentKit(s *run, id, path string, plan kitPlan) error {
	fmt.Println("[2/4] Copia local verificada")
	fmt.Println("[3/4] Misma versión y firma. Se conserva la instalación.")
	showReport(s.tv, id, path, plan.enabled, plan.migrated)
	fmt.Println("Ya tienes Mi TV Kit", version.Name, "en este Stick.")
	if plan.newCopy.VersionCode != 0 {
		return nil
	}
	c.offerKeyboard(s, id)
	return c.finishPrime(s, id, path, plan)
}

func (s *run) checkReactivationConsent(o options) error {
	if !o.Wifi {
		s.require(!s.migrationLocation(app), "Mi TV Kit conserva el permiso de ubicación. Revísalo en Ajustes antes de reactivar sin mostrar el nombre del Wi-Fi")
	}
	current := s.get(services)
	s.require(assistWithoutOurApps(current) == strings.Join(assistList(current), ":"),
		"revisa los servicios de Mi TV Kit que ya están activos en Accesibilidad")
	return s.err
}

// Reactivar no repite la limpieza. Android TV Home queda disponible para
// volver atrás y la copia describe los ajustes actuales, no los de otra fecha.
func (s *run) reactivateKit(id, path string, o options) error {
	s.require(s.identify() == id, "cambió el Stick")
	s.idle()
	s.checkHome(stock)
	enabled := s.cmd(basicList)
	s.require(containsPkg(enabled, original) && s.listed(app, "-d"),
		"cambió el estado de los inicios. Comprueba el Stick antes de continuar")
	if err := s.checkReactivationConsent(o); err != nil {
		return err
	}
	b := s.state(id, o, enabled)
	if s.err != nil {
		return s.err
	}
	b.Installed = true
	lock, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
	if err != nil {
		return err
	}
	if err = lock.Close(); err == nil {
		err = save(path, b)
	}
	if err != nil {
		os.Remove(path)
		return err
	}
	fmt.Println("Nueva copia local guardada en", path)
	s.enable(app, "0")
	if o.Wifi && !s.migrationLocation(app) && s.err == nil {
		b.Location = true
		s.record(path, b)
		s.cmd("pm grant --user 0 " + app + " " + coarse)
		s.require(s.migrationLocation(app), "no se autorizó mostrar el nombre de red")
	}
	s.launch(home)
	s.assignKitHome(b, path)
	s.configure(o, b, path)
	s.checkHome(home)
	if s.err == nil {
		b.Complete = true
		s.record(path, b)
	}
	if s.err != nil {
		recovery := run{tv: s.tv, wait: s.wait}
		if recovery.identify() != id || recovery.err != nil {
			return fmt.Errorf("%w. Vuelve a conectar el mismo Stick y elige Recuperar", s.err)
		}
		if err := recovery.restore(b, path, false); err != nil {
			return fmt.Errorf("%w. Recuperación pendiente en Recuperar (%v)", s.err, err)
		}
		return fmt.Errorf("%w. Se recuperó Android TV", s.err)
	}
	fmt.Println("Mi TV Kit reactivado. Comprueba la casita y los atajos que hayas elegido.")
	return nil
}
