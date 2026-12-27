package main

import (
	"errors"
	"fmt"
	"regexp"
	"strings"
)

const primeQuery = "dumpsys package " + prime + " | grep -E 'versionCode=|status='"
const primePlay = "606024150"

func primeOriginalMode(version string) string {
	switch version {
	case primePlay:
		return "speed-profile"
	case "505002038":
		return "quicken"
	}
	return ""
}

var primeStatus = regexp.MustCompile(`^arm: \[status=([a-z-]+)\](?:\s|$)`)

func (s *run) primeState() (version, mode string) {
	// Android muestra primero la versión activa y puede incluir la de fábrica
	// en Hidden system packages. Exigir un único estado de compilación.
	for _, line := range strings.Split(s.cmd(primeQuery), "\n") {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "versionCode=") && version == "" {
			version = strings.TrimPrefix(strings.Fields(line)[0], "versionCode=")
			if version == "" {
				return "", ""
			}
		}
		if strings.Contains(line, "status=") {
			m := primeStatus.FindStringSubmatch(line)
			if m == nil || mode != "" {
				return "", ""
			}
			mode = m[1]
		}
	}
	return version, mode
}

func (s *run) primeCandidate() string {
	version, mode := s.primeState()
	if mode != "" && mode == primeOriginalMode(version) {
		return version
	}
	return ""
}

func (s *run) compilePrime(version, mode string) {
	s.require(s.cmd("cmd package compile -m "+mode+" -f "+prime) == "Success", "falló la compilación de Prime Video")
	current, actual := s.primeState()
	s.require(current == version && actual == mode, "Android no confirmó el modo de compilación de Prime Video")
}

func (s *run) optimizePrime(b *backup, path, version string) {
	b.CompiledPrime = true
	b.PrimeVersion = version
	s.record(path, b)
	s.compilePrime(version, "speed")
}

func (s *run) restorePrime(b *backup) {
	version := b.PrimeVersion
	if version == "" {
		// Las copias hasta la 1.1.2 solo podían haber optimizado esta versión.
		version = primePlay
	}
	current, mode := s.primeState()
	if current == version && mode == "speed" {
		s.compilePrime(version, primeOriginalMode(version))
	} else if s.err == nil && current != version {
		fmt.Println("Prime Video cambió de versión o no se pudo identificar. Se conserva su configuración actual.")
	}
}

// El paso opcional se ejecuta cuando el Inicio ya se comprobó o actualizó.
func (c console) finishPrime(s *run, id, path string, plan kitPlan) error {
	if err := c.offerPrime(s, id, path, plan); err != nil {
		return fmt.Errorf("Mi TV Kit sigue instalado. Falló el paso opcional de Prime Video. Conserva la copia y vuelve a usar la opción 6. %w", err)
	}
	return nil
}

// Permite aplicar la mejora después de instalar, sin repetir la limpieza.
func (c console) offerPrime(s *run, id, path string, plan kitPlan) error {
	if plan.migrated || !containsPkg(plan.enabled, prime) {
		return nil
	}
	version := s.primeCandidate()
	if version == "" {
		return s.err
	}
	// Si se interrumpió la compilación después de guardar la copia, solo
	// reintentar con la misma versión y su modo de partida confirmado.
	b, err := readBackup(path, id)
	if err != nil {
		return err
	}
	if b.CompiledPrime && b.PrimeVersion != version {
		return nil
	}
	fmt.Println("\nPrecompilar Prime Video ocupa más espacio y la mejora al abrirlo puede ser pequeña.")
	fmt.Println("Al volver a Android TV con la opción 3 se intentará recuperar el modo anterior si Prime Video conserva la misma versión.")
	if c.read("Escribe OPTIMIZAR para precompilar Prime Video o pulsa Intro para omitir") != "OPTIMIZAR" {
		return nil
	}
	s.require(s.identify() == id, "cambió el Stick")
	s.idle()
	s.checkHome(home)
	if s.err != nil {
		return s.err
	}
	b, err = readBackup(path, id)
	if err != nil || !b.Complete || !b.Installed || !b.hasHome() ||
		(b.CompiledPrime && b.PrimeVersion != version) {
		return errors.New("revisa la copia de recuperación antes de optimizar Prime Video")
	}
	s.require(s.listed(prime, "-e") && s.primeCandidate() == version, "cambió Prime Video, vuelve a comprobarlo")
	if s.err != nil {
		return s.err
	}
	s.optimizePrime(b, path, version)
	if s.err == nil {
		fmt.Println("Prime Video precompilado. Android confirmó el cambio.")
	}
	return s.err
}
