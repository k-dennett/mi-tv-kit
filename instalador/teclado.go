package main

import (
	"crypto/rand"
	"crypto/sha256"
	_ "embed"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"regexp"
	"slices"
	"strconv"
	"strings"
	"time"
	"unicode"
)

//go:embed assets/teclado.jar
var keyboardJar []byte

type keyboardInfo struct {
	Name, Model, Token, Current string
	Choices, Enabled            []string
	Shared, Verified            bool
}

var ctrlSpaceLayouts = []string{"lat", "es", "intl"}

var layoutNames = map[string]string{
	"lat":    "Español (Latinoamérica) · ñ y AltGr + Q para @",
	"es":     "Español (España) · ñ y AltGr + 2 para @",
	"intl":   "Inglés (EE. UU., internacional) · Mayús + 2 para @",
	"us":     "Inglés (EE. UU., estándar) · Mayús + 2 para @",
	"auto":   "Predeterminada de Android",
	"custom": "Personalizada",
}

var keyboardID = regexp.MustCompile("^[a-f0-9]{64}$")

func keyboardName(name string) string {
	// Un nombre Bluetooth puede incluir secuencias de control de la terminal.
	safe := []rune(strings.Map(func(r rune) rune {
		if unicode.IsPrint(r) {
			return r
		}
		return -1
	}, name))
	if len(safe) > 60 {
		safe = safe[:60]
	}
	if text := strings.TrimSpace(string(safe)); text != "" {
		return text
	}
	return "Teclado físico"
}

func readKeyboards(tv device, command string) ([]keyboardInfo, error) {
	raw, err := tv.Shell(command + " list")
	if err != nil {
		return nil, err
	}
	var reply struct {
		Devices []keyboardInfo
		Error   string
	}
	bad := errors.New("Android no pudo consultar las distribuciones del teclado. Revisa la conexión y vuelve a intentarlo con la opción 9")
	if len(raw) > 65536 || json.Unmarshal([]byte(raw), &reply) != nil || reply.Error != "" || reply.Devices == nil {
		return nil, bad
	}
	for _, d := range reply.Devices {
		if !keyboardID.MatchString(d.Model) || !keyboardID.MatchString(d.Token) || layoutNames[d.Current] == "" || d.Enabled == nil {
			return nil, bad
		}
	}
	return reply.Devices, nil
}

// Un teclado Bluetooth en reposo puede no aparecer hasta que se pulse una tecla.
func (c console) offerKeyboard(s *run, id string) {
	fmt.Println("\nTeclado físico · Configura tres distribuciones para alternar con Ctrl + Espacio.")
	fmt.Println("Conecta el teclado o pulsa Mayús para despertarlo. Intro conserva la configuración. También puedes usar la opción 9 más adelante.")
	if !c.yes("¿Revisar ahora la distribución con una herramienta temporal? No se leen pulsaciones.") {
		return
	}
	// Un fallo en este paso opcional no afecta a la operación ya completada.
	if err := c.keyboard(&run{tv: s.tv, wait: s.wait}, id); err != nil {
		fmt.Println("Mi TV Kit ya está en Inicio. Revisa el teclado con la opción 9.", err)
	}
}

func (s *run) keyboardReady(id string) error {
	if s.identify() != id || s.err != nil {
		return errors.New("no se confirmó el mismo Stick para configurar el teclado")
	}
	s.idle()
	return s.err
}

// Android devuelve la lista ordenada por identificador, no por número de menú.
func hasTrio(layouts []string) bool {
	for _, code := range ctrlSpaceLayouts {
		if !slices.Contains(layouts, code) {
			return false
		}
	}
	return true
}

func (d keyboardInfo) trioEnabled() bool {
	return len(d.Enabled) == len(ctrlSpaceLayouts) && hasTrio(d.Enabled)
}

func (d keyboardInfo) editable() bool {
	if len(d.Choices) == 0 || d.Current == "custom" {
		return false
	}
	if d.Current == "auto" {
		return len(d.Enabled) == 0
	}
	return slices.Contains(d.Enabled, d.Current) && (len(d.Enabled) == 1 || d.trioEnabled())
}

type keyboardPlan struct {
	active string
	trio   bool
}

func (p keyboardPlan) matches(d keyboardInfo) bool {
	if d.Current != p.active || d.Shared || !d.Verified {
		return false
	}
	if p.trio {
		return d.trioEnabled()
	}
	if p.active == "auto" {
		return len(d.Enabled) == 0
	}
	return len(d.Enabled) == 1 && d.Enabled[0] == p.active
}

func showKeyboardLayouts(codes []string) {
	for i, code := range codes {
		fmt.Printf("%d   %s\n", i+1, layoutNames[code])
	}
}

func (c console) keyboardMenu(d keyboardInfo) (keyboardPlan, bool) {
	full := hasTrio(d.Choices)
	if full {
		if d.trioEnabled() {
			fmt.Println("\nLas tres distribuciones ya están habilitadas. Elige cuál dejar activa.")
		} else {
			fmt.Println("\nElige la distribución inicial. Las opciones 1, 2 y 3 habilitan las tres.")
			if d.Current == "us" {
				fmt.Println("El inglés de EE. UU. estándar se sustituirá por el internacional.")
			}
		}
		fmt.Println("Ctrl + Espacio cambia de distribución. Android recuerda la última que uses.")
		showKeyboardLayouts(ctrlSpaceLayouts)
	} else {
		fmt.Println("Android no ofrece las tres distribuciones necesarias para Ctrl + Espacio en este teclado.")
	}
	if d.Current != "auto" {
		fmt.Println("4   Volver a la distribución predeterminada de Android")
	}
	fmt.Println("5   Usar una sola distribución")
	fmt.Println("0   Conservar la configuración actual")
	var plan keyboardPlan
	n, err := strconv.Atoi(c.read("Elige una opción. Intro conserva la configuración"))
	switch {
	case err != nil:
		return plan, false
	case n >= 1 && n <= len(ctrlSpaceLayouts) && full:
		plan = keyboardPlan{active: ctrlSpaceLayouts[n-1], trio: true}
	case n == 4 && d.Current != "auto":
		plan.active = "auto"
	case n == 5:
		codes := []string{"lat", "es", "intl", "us"}
		for i, code := range codes {
			if slices.Contains(d.Choices, code) {
				fmt.Printf("%d   %s\n", i+1, layoutNames[code])
			}
		}
		i, err := strconv.Atoi(c.read("Elige la única distribución que quedará activa. Intro cancela"))
		if err != nil || i < 1 || i > len(codes) || !slices.Contains(d.Choices, codes[i-1]) {
			return plan, false
		}
		plan.active = codes[i-1]
	default:
		return plan, false
	}
	if plan.matches(d) {
		fmt.Println("El teclado ya tiene la configuración elegida.")
		return plan, false
	}
	fmt.Println("Android guarda el cambio para este modelo de teclado.")
	name := keyboardName(d.Name)
	if plan.trio {
		fmt.Println("Distribución inicial ·", layoutNames[plan.active])
		return plan, c.yes("¿Guardar las tres distribuciones con esta selección inicial en " + name + "?")
	}
	return plan, c.yes("¿Dejar solo " + layoutNames[plan.active] + " en " + name + "?")
}

func (c console) keyboard(s *run, id string) (err error) {
	if err := s.keyboardReady(id); err != nil {
		return err
	}
	tmp, err := os.CreateTemp("", "mi-tv-kit-teclado-*.jar")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	_, err = tmp.Write(keyboardJar)
	if e := tmp.Close(); err == nil {
		err = e
	}
	if err != nil {
		return err
	}
	var nonce [16]byte
	if _, err = rand.Read(nonce[:]); err != nil {
		return err
	}
	remote := fmt.Sprintf("/data/local/tmp/mitvkit-teclado-%x.jar", nonce)
	defer func() {
		if _, e := s.tv.Shell("rm -f " + remote); e != nil {
			err = errors.Join(err, errors.New("se perdió la confirmación de retirada de la herramienta temporal del teclado"))
		}
	}()
	if err = s.tv.Push(tmp.Name(), remote); err != nil {
		return err
	}
	sum, e := s.tv.Shell("chmod 400 " + remote + " && sha256sum " + remote)
	if e != nil || !strings.HasPrefix(sum, fmt.Sprintf("%x ", sha256.Sum256(keyboardJar))) {
		return errors.New("no se pudo verificar la herramienta de teclado en el Stick")
	}
	cmd := "CLASSPATH=" + remote + " app_process /system/bin TecladoKit"
	devices, err := readKeyboards(s.tv, cmd)
	if err != nil {
		return err
	}
	for len(devices) == 0 {
		fmt.Println("No hay teclados físicos activos. Conecta el teclado o pulsa Mayús y espera unos segundos.")
		if !c.yes("¿Volver a buscar el teclado?") {
			return nil
		}
		if err := s.keyboardReady(id); err != nil {
			return err
		}
		devices, err = readKeyboards(s.tv, cmd)
		if err != nil {
			return err
		}
	}
	for i, d := range devices {
		fmt.Printf("%d   %s · %s\n", i+1, keyboardName(d.Name), layoutNames[d.Current])
	}
	index := 1
	if len(devices) > 1 {
		index, err = strconv.Atoi(c.read("Elige un teclado por número. Intro para salir"))
		if err != nil || index < 1 || index > len(devices) {
			return nil
		}
	}
	keyboard := devices[index-1]
	if keyboard.Shared {
		return errors.New("hay teclados que comparten distribución. Desconecta los demás del mismo modelo y vuelve a intentarlo")
	}
	if !keyboard.editable() {
		fmt.Println("Se conserva la configuración. El perfil es personalizado o Android no ofrece alternativas compatibles.")
		return nil
	}
	plan, ok := c.keyboardMenu(keyboard)
	if !ok {
		return nil
	}
	if err := s.keyboardReady(id); err != nil {
		return err
	}
	// El nombre que proporciona Bluetooth nunca forma parte de un comando.
	// La utilidad vuelve a identificar el teclado y verifica el estado anterior.
	action := "set"
	if plan.trio {
		action = "trio"
	}
	raw, e := s.tv.Shell(cmd + " " + action + " " + keyboard.Token + " " + plan.active)
	var result struct {
		Changed bool
		Error   string
	}
	if e != nil || json.Unmarshal([]byte(raw), &result) != nil || !result.Changed || result.Error != "" {
		switch result.Error {
		case "restored":
			return errors.New("Android no pudo completar el cambio. Se recuperó la configuración anterior del teclado")
		case "restore_failed":
			return errors.New("el cambio quedó incompleto y no se pudo confirmar la recuperación. Revisa el teclado con la opción 9")
		}
		return errors.New("Android no confirmó el cambio. Comprueba el teclado conectado y vuelve a consultar la opción 9")
	}
	for attempt := 0; attempt < 3; attempt++ {
		s.pause(time.Second)
		after, e := readKeyboards(s.tv, cmd)
		if e != nil {
			return e
		}
		for _, d := range after {
			if d.Model == keyboard.Model && plan.matches(d) {
				fmt.Println("Distribución verificada ·", layoutNames[plan.active])
				if plan.trio {
					fmt.Println("Las tres distribuciones están habilitadas. Pulsa Ctrl + Espacio para cambiar. Android recuerda la última que usaste.")
				}
				return nil
			}
		}
	}
	return errors.New("Android aceptó la solicitud pero no se pudo verificar el teclado activo. Despiértalo y revisa la opción 9")
}
