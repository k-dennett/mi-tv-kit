package main

import (
	"fmt"
	"os"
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
func (s *run) restore(b *backup, path string, onlyUpdates bool) error {
	if onlyUpdates {
		if mode := b.Packages[updater]; mode != "" && b.Touched[updater] {
			s.enable(updater, mode)
		} else {
			return fmt.Errorf("el instalador no desactivó el actualizador")
		}
		if s.err == nil {
			fmt.Println("Actualizador del sistema Xiaomi habilitado.")
		}
		return s.err
	}
	if b.Packages[original] == "" {
		return fmt.Errorf("falta el Inicio original en la copia")
	}
	s.enable(original, b.Packages[original])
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
	if b.CompiledPrime && s.primeReady("speed") {
		s.require(s.cmd("cmd package compile -m speed-profile -f "+prime) == "Success", "falló la restauración de Prime Video")
	}
	if b.Installed && s.listed(app, "-e") {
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
	fmt.Println("Inicio de Android TV recuperado. La app alternativa queda instalada e inhabilitada. El borrado de datos y las actualizaciones de Play no se revierten.")
	return nil
}
