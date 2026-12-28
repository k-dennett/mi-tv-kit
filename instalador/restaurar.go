package main

import (
	"fmt"
	"os"
	"reflect"
	"slices"
	"strings"
	"time"
)

func (s *run) enable(p, mode string) {
	if s.listed(p, "-e") {
		return
	}
	s.require(s.listed(p, "-d"), "no se encontró "+p)
	if mode == "0" {
		s.cmd("pm default-state --user 0 " + p)
	} else {
		s.cmd("pm enable --user 0 " + p)
	}
	if !s.listed(p, "-e") {
		s.cmd("pm enable --user 0 " + p)
	}
	s.require(s.listed(p, "-e"), "no se pudo recuperar "+p)
}

// Opciones 3 y 4. La reversión automática de una instalación interrumpida
// conserva su propia ruta porque puede no quedar un Inicio predeterminado.
func (s *run) restoreConfirmed(b *backup, path string, onlyUpdates bool) error {
	if s.identify() != b.ID || s.err != nil {
		return fmt.Errorf("no se pudo confirmar el mismo Stick. Revisa el equipo y la conexión")
	}
	current, err := readBackup(path, b.ID)
	if err != nil || !reflect.DeepEqual(b, current) {
		return fmt.Errorf("la copia cambió. Conserva la carpeta de recuperación y vuelve a comprobar el Stick")
	}
	s.idle()
	if s.err != nil {
		return s.err
	}
	// Desde la recuperación de Google solo se permite rescatar el Inicio original.
	top, err := s.tv.Shell(focus)
	if err != nil {
		return err
	}
	fields := strings.Fields(top)
	const google = "com.google.android.tungsten.setupwraith"
	rescue := slices.Contains(fields, google+"/.RecoveryActivity") ||
		slices.Contains(fields, google+"/"+google+".RecoveryActivity")
	if rescue && onlyUpdates {
		return errRecovery
	}
	if !rescue && !slices.Contains(fields, home) && !slices.Contains(fields, stock) {
		return fmt.Errorf("pulsa la casita, deja el Stick en Inicio y repite la opción. No se aplicaron cambios")
	}
	return s.restore(current, path, onlyUpdates)
}

func (s *run) restore(b *backup, path string, onlyUpdates bool) error {
	if onlyUpdates {
		if mode := b.Packages[updater]; mode != "" && b.Touched[updater] {
			s.enable(updater, mode)
		} else {
			return fmt.Errorf("la copia no registra que el asistente desactivara el actualizador. No se aplicaron cambios")
		}
		if s.err == nil {
			fmt.Println("Actualizador del sistema Xiaomi habilitado.")
		}
		return s.err
	}
	if !b.hasHome() {
		return fmt.Errorf("falta el Inicio original en la copia")
	}
	// Si no se conoce el modo histórico, habilitar únicamente el Inicio.
	// enable deja intacto el paquete si ya estaba habilitado.
	mode := b.Packages[original]
	if b.Update != nil {
		mode = "1"
	}
	s.enable(original, mode)
	s.launch(stock)
	s.cmd(setHome + stock)
	s.cmd("input keyevent 3")
	s.pause(2 * time.Second)
	s.checkHome(stock)
	if s.err != nil {
		return fmt.Errorf("no se pudo verificar el Inicio original. Se conservan los dos launchers. %w", s.err)
	}
	for _, p := range packages[1:] {
		if mode := b.Packages[p.ID]; mode != "" && b.Touched[p.ID] {
			s.enable(p.ID, mode)
		}
	}
	for _, item := range (options{Name: "original"}).settings() {
		key := item.ID
		if previous, ok := b.Before[key]; ok && s.get(key) == b.Applied[key] {
			s.set(key, previous)
		}
	}
	if b.Update != nil {
		// Evitar referencias a una app que vamos a inhabilitar. No tocar
		// servicios ajenos ni conceder o retirar permisos de origen desconocido.
		current := s.get(services)
		remaining := assistWithoutOurApps(current)
		if remaining != strings.Join(assistList(current), ":") {
			s.set(services, remaining)
		}
		if s.get(dreamSetting) == kitDream {
			s.set(dreamSetting, "null")
		}
	}
	if b.ChangedAccess {
		current := s.get(services)
		remaining := assistWithoutOurApps(current)
		if remaining == "" && len(assistList(b.OriginalServices)) == 0 {
			remaining = b.OriginalServices
		}
		if remaining != current && current != "null" {
			s.set(services, remaining)
		}
		if len(assistList(remaining)) == 0 && len(assistList(b.OriginalServices)) == 0 && s.get(accessibility) == "1" {
			s.set(accessibility, b.OriginalAccessibility)
		}
	}
	if b.CompiledPrime {
		s.restorePrime(b)
	}
	if s.listed(app, "-e") {
		if !b.Installed {
			// Android pudo instalar el APK antes de que ADB devolviera
			// el resultado. En ese caso solo se desactiva el APK del ZIP.
			s.verifyKitAPK()
			if s.err != nil {
				return fmt.Errorf("se abrió el Inicio de fábrica, pero queda pendiente comprobar Mi TV Kit. Conserva la copia. %w", s.err)
			}
		}
		if b.Location && strings.Contains(s.cmd("dumpsys package "+app+" | grep ACCESS_COARSE_LOCATION"), coarse+": granted=true") {
			s.cmd("pm revoke --user 0 " + app + " " + coarse)
		}
		s.checkHome(stock)
		s.cmd("pm disable-user --user 0 " + app)
		s.require(s.listed(app, "-d"), "no se confirmó la desactivación del nuevo Inicio")
	}
	s.checkHome(stock)
	if s.err != nil {
		return s.err
	}
	if err := os.Rename(path, path+time.Now().Format(".20060102-150405.000000000.restaurada")); err != nil {
		return err
	}
	fmt.Println("Inicio de Android TV recuperado. La copia de recuperación quedó archivada.")
	return nil
}
