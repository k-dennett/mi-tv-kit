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
	Choices                     []string
	Shared, Verified            bool
}

var layoutNames = map[string]string{
	"es":     "Español (España) · ñ y AltGr + 2 para @",
	"lat":    "Español (Latinoamérica) · ñ y AltGr + Q para @",
	"us":     "Inglés (Estados Unidos) · Mayús + 2 para @",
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
		if !keyboardID.MatchString(d.Model) || !keyboardID.MatchString(d.Token) || layoutNames[d.Current] == "" {
			return nil, bad
		}
	}
	return reply.Devices, nil
}

// Un teclado Bluetooth en reposo puede no aparecer hasta que se pulse una tecla.
func (c console) offerKeyboard(s *run, id string) {
	fmt.Println("\nTeclado físico · Español (España), Español (Latinoamérica) o Inglés (Estados Unidos)")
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
	if len(keyboard.Choices) == 0 || keyboard.Current == "custom" {
		fmt.Println("Se conserva la configuración. Android no ofrece alternativas compatibles o ya hay varios idiomas configurados.")
		return nil
	}
	fmt.Println("La distribución física puede ser distinta del idioma de Android y de Gboard.")
	fmt.Println("0   Conservar la actual")
	codes := []string{"es", "lat", "us", "auto"}
	for i, code := range codes {
		if slices.Contains(keyboard.Choices, code) && code != keyboard.Current {
			fmt.Printf("%d   %s\n", i+1, layoutNames[code])
		}
	}
	choice, e := strconv.Atoi(c.read("Elige la distribución de las teclas. Intro conserva la actual"))
	if e != nil || choice < 1 || choice > len(codes) {
		return nil
	}
	code := codes[choice-1]
	if code == keyboard.Current || !slices.Contains(keyboard.Choices, code) {
		return nil
	}
	fmt.Println("Este ajuste se guarda en Android para ese modelo de teclado. Puedes cambiarlo de nuevo con la opción 9.")
	if !c.yes("¿Aplicar " + layoutNames[code] + " a " + keyboardName(keyboard.Name) + "?") {
		return nil
	}
	if err := s.keyboardReady(id); err != nil {
		return err
	}
	// El nombre que proporciona Bluetooth nunca forma parte de un comando.
	// La utilidad vuelve a identificar el teclado y verifica el estado anterior.
	raw, e := s.tv.Shell(cmd + " set " + keyboard.Token + " " + code)
	var result struct{ Changed bool }
	if e != nil || json.Unmarshal([]byte(raw), &result) != nil || !result.Changed {
		return errors.New("Android no confirmó el cambio. Comprueba el teclado conectado y vuelve a consultar la opción 9")
	}
	for attempt := 0; attempt < 3; attempt++ {
		s.pause(time.Second)
		after, e := readKeyboards(s.tv, cmd)
		if e != nil {
			return e
		}
		for _, d := range after {
			if d.Model == keyboard.Model && !d.Shared && d.Current == code && d.Verified {
				fmt.Println("Distribución verificada ·", layoutNames[code])
				return nil
			}
		}
	}
	return errors.New("Android aceptó la solicitud pero no se pudo verificar el teclado activo. Despiértalo y revisa la opción 9")
}
