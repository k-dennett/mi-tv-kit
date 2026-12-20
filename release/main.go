// Desde la raíz del proyecto: go run ./release -out dist
// Los ZIP se crean localmente. Este programa no sube archivos ni firma binarios.
package main

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	_ "embed"
	"encoding/hex"
	"flag"
	"fmt"
	"io"
	"log"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"time"

	"mitvkit/internal/keyboardbuild"
	"mitvkit/internal/version"
)

const apk = "instalador/assets/launcher.apk"

//go:embed certificado.sha256
var distributionCert string

type target struct {
	os, arch, label, executable string
}

var targets = []target{
	{"darwin", "arm64", "macos-arm64", "Mi TV Kit.command"},
	{"darwin", "amd64", "macos-intel", "Mi TV Kit.command"},
	{"windows", "amd64", "windows-x64", "Mi TV Kit.exe"},
	{"linux", "amd64", "linux-x64", "mi-tv-kit"},
}

func (t target) filename(pilot bool) string {
	if pilot {
		return "mi-tv-kit-piloto-" + t.label + ".zip"
	}
	return "mi-tv-kit-" + t.label + ".zip"
}

func (t target) instructions(pilot bool) string {
	text := "Mi TV Kit " + version.Name + "\n"
	if pilot {
		text += "\nPILOTO LOCAL · Solo para pruebas. Utiliza una firma de desarrollo para Android.\n"
	}
	if t.os == "darwin" || t.os == "windows" {
		text += "\nEl instalador de escritorio carece de firma de editor. Si el sistema lo bloquea,\n" +
			"verifica su origen antes de continuar. Mantén activas las protecciones del equipo.\n"
	}
	open := "Abre «" + t.executable + "» con un doble clic."
	if t.os == "linux" {
		open = "Abre una terminal en la carpeta extraída y ejecuta ./mi-tv-kit"
	}
	return text + `
Compatible con Xiaomi Mi TV Stick MiTV-AESP0, Android TV 9, compilación PI.2055.

1. Extrae el ZIP. ` + open + `
2. Empieza con la simulación sin conexión para revisar el plan.
3. Para instalar, conecta el equipo y el Stick a la misma red de confianza.
   Activa las opciones para desarrolladores y la depuración USB en el Stick.
   Deja la TV en Inicio, sin reproducir contenido.
4. Elige una opción de la lista de abajo e indica la IP. Si falta ADB, el asistente puede
   descargarlo de Google con tu autorización. Acepta en la TV únicamente
   la solicitud de depuración de tu equipo.
5. Revisa las opciones antes de confirmar. Conserva la copia de restauración.
   El borrado de datos de apps es irreversible, incluso si restauras Inicio.
6. Comprueba que la depuración USB quede desactivada al terminar.

Elige la opción adecuada y conserva las copias en el mismo computador.
· Desde Android TV de fábrica, instala con 2. Vuelve a Android TV con 3.
· Para actualizar Mi TV Kit o reactivarlo tras usar 3, elige 6.
  Android exige la misma firma. El piloto usaba una firma de desarrollo.
· Si usas el Inicio personalizado de Home o Go, migra con 7. Para volver
  al Inicio personalizado usa 8. Se conservan sus datos y las demás apps.
  Si habías elegido la ciudad manualmente, vuelve a elegirla en Mi TV Kit.
· Tras instalar, actualizar o migrar, el asistente te ofrece configurar el
  teclado físico. También puedes elegir 9 en cualquier momento. Si está
  en reposo, pulsa Mayús, espera unos segundos y vuelve a buscarlo.
  Elige la distribución inicial y confirma. Las tres quedan habilitadas.
  1   Español (Latinoamérica) · AltGr + Q para @
  2   Español (España) · AltGr + 2 para @
  3   Inglés (EE. UU., internacional) · Mayús + 2 para @
  Ctrl + Espacio cambia de distribución. Android recuerda la última
  que uses, incluso con la depuración apagada. Intro conserva tus ajustes.
  Para dejar una sola distribución usa 9 y después 5.

Con el mando
· Mantén OK sobre el engranaje y elige Personalizar Inicio para ajustar
  la segunda fila, los datos visibles y los avisos de conexión.
· En Personalizar Inicio puedes cambiar la atenuación de Mi TV Kit y el
  brillo del reloj del salvapantallas por separado.
· En el Centro de control, pulsa OK en Modo nocturno para elegir Auto,
  Activado o Desactivado. Mantén OK para elegir 0 %, 26 %, 45 % o 60 %.
  El 0 % desactiva el Modo nocturno. Este ajuste solo cambia el brillo
  de Mi TV Kit. Para volver al reloj original, desactiva
  Salvapantallas tenue en Personalizar Inicio.
· Con el clima activo, pulsa OK sobre la temperatura para ver cinco días.
· Mantén OK sobre una app para cambiar su lugar o quitar el acceso.
· Con los atajos activos, toca Aplicaciones para abrir la biblioteca.
  Mantén Aplicaciones un segundo para abrir el Centro de control.

Basado en CleanYourTV de Gathin · https://github.com/Gathin23/cleanyourtv
Los avisos de licencias se incluyen en LICENSE y en la carpeta launcher.
`
}

// Solo se copian estos archivos. Nunca se recorre el directorio de trabajo.
var notices = []string{"LICENSE", "launcher/FONT-LICENSE-OFL.txt", "launcher/ICONS-LICENSE-FLUENT-EMOJI.txt"}

func archive(w io.Writer, t target, pilot bool, binary io.Reader, licenses map[string][]byte) error {
	z := zip.NewWriter(w)
	add := func(name string, mode os.FileMode, data io.Reader) error {
		h := zip.FileHeader{Name: name, Method: zip.Deflate, Modified: time.Date(2000, 1, 1, 0, 0, 0, 0, time.UTC)}
		h.SetMode(mode)
		dest, err := z.CreateHeader(&h)
		if err != nil {
			return err
		}
		_, err = io.Copy(dest, data)
		return err
	}
	if err := add(t.executable, 0755, binary); err != nil {
		return err
	}
	if err := add("LEEME.txt", 0644, strings.NewReader(t.instructions(pilot))); err != nil {
		return err
	}
	for _, name := range notices {
		if len(licenses[name]) == 0 {
			return fmt.Errorf("falta el aviso %s", name)
		}
		if err := add(name, 0644, bytes.NewReader(licenses[name])); err != nil {
			return err
		}
	}
	return z.Close()
}

func build(t target, dir string, pilot bool, licenses map[string][]byte, launcher, keyboard []byte) (string, error) {
	bin := filepath.Join(dir, t.executable)
	cmd := exec.Command("go", "build", "-trimpath", "-buildvcs=false", "-ldflags", "-s -w", "-o", bin, "./instalador")
	cmd.Env = append(os.Environ(), "GOOS="+t.os, "GOARCH="+t.arch, "CGO_ENABLED=0", "GOFLAGS=", "GOWORK=off", "GOPROXY=off")
	cmd.Stdout, cmd.Stderr = os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return "", err
	}
	src, err := os.ReadFile(bin)
	if err != nil {
		return "", err
	}
	if !bytes.Contains(src, launcher) {
		return "", fmt.Errorf("el ejecutable %s no incluye el APK esperado", t.label)
	}
	if !bytes.Contains(src, keyboard) {
		return "", fmt.Errorf("el ejecutable %s no incluye la utilidad de teclado esperada", t.label)
	}
	name := t.filename(pilot)
	dst, err := os.Create(filepath.Join(dir, name))
	if err != nil {
		return "", err
	}
	hash := sha256.New()
	if err := archive(io.MultiWriter(dst, hash), t, pilot, bytes.NewReader(src), licenses); err != nil {
		dst.Close()
		return "", err
	}
	if err := dst.Close(); err != nil {
		return "", err
	}
	return fmt.Sprintf("%x  %s\n", hash.Sum(nil), name), nil
}

func androidTool(tool string) string {
	if path, err := exec.LookPath(tool); err == nil {
		return path
	}
	if runtime.GOOS == "windows" {
		if tool == "apksigner" {
			tool += ".bat"
		} else {
			tool += ".exe"
		}
	}
	for _, env := range []string{"ANDROID_HOME", "ANDROID_SDK_ROOT"} {
		if root := os.Getenv(env); filepath.IsAbs(root) {
			p := filepath.Join(root, "build-tools", "34.0.0", tool)
			if _, err := os.Stat(p); err == nil {
				return p
			}
		}
	}
	return tool
}

func checkSigner(output, expected string) error {
	match := false
	for _, line := range strings.Split(output, "\n") {
		line = strings.ToLower(strings.TrimSpace(line))
		if strings.HasPrefix(line, "signer #1 certificate dn:") && strings.Contains(line, "android debug") {
			return fmt.Errorf("la firma de desarrollo solo sirve para el piloto")
		}
		if strings.HasPrefix(line, "signer #2 certificate") {
			return fmt.Errorf("se esperaba un único firmante del APK")
		}
		if line == "signer #1 certificate sha-256 digest: "+expected {
			match = true
		}
	}
	if !match {
		return fmt.Errorf("el certificado del APK difiere del certificado de distribución")
	}
	return nil
}

func verifyAPK(pilot bool, cert string) error {
	if st, err := os.Stat(apk); err != nil || !st.Mode().IsRegular() || st.Size() == 0 {
		return fmt.Errorf("prepara el APK en %s antes de empaquetar", apk)
	}
	if pilot {
		return nil
	}
	cert = strings.ToLower(strings.ReplaceAll(strings.TrimSpace(cert), ":", ""))
	if digest, err := hex.DecodeString(cert); err != nil || len(digest) != sha256.Size {
		return fmt.Errorf("se requiere -cert con el SHA-256 del certificado de distribución de Android")
	}
	sign, err := exec.Command(androidTool("apksigner"), "verify", "--min-sdk-version", "28", "--max-sdk-version", "28", "--print-certs", apk).Output()
	if err != nil {
		return fmt.Errorf("no se pudo validar la firma del APK para Android 9 (%w)", err)
	}
	if err := checkSigner(string(sign), cert); err != nil {
		return err
	}
	info, err := exec.Command(androidTool("aapt"), "dump", "badging", apk).Output()
	if err != nil {
		return fmt.Errorf("no se pudo comprobar el identificador del APK (%w)", err)
	}
	if !version.MatchAPK(string(info)) {
		return fmt.Errorf("se requiere el APK de distribución de Mi TV Kit %s", version.Name)
	}
	return nil
}

func run(out string, pilot bool, cert string) error {
	if err := verifyAPK(pilot, cert); err != nil {
		return err
	}
	launcher, err := os.ReadFile(apk)
	if err != nil {
		return err
	}
	keyboard, err := keyboardbuild.Build()
	if err != nil {
		return err
	}
	licenses := make(map[string][]byte)
	for _, name := range notices {
		text, err := os.ReadFile(name)
		if err != nil {
			return err
		}
		licenses[name] = text
	}
	if err := os.MkdirAll(out, 0755); err != nil {
		return err
	}
	dir, err := os.MkdirTemp(out, ".build-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	var sums strings.Builder
	var files []string
	for _, t := range targets {
		fmt.Println("Preparando", t.filename(pilot))
		line, err := build(t, dir, pilot, licenses, launcher, keyboard)
		if err != nil {
			return err
		}
		sums.WriteString(line)
		files = append(files, t.filename(pilot))
	}
	if err := os.WriteFile(filepath.Join(dir, "SHA256SUMS.txt"), []byte(sums.String()), 0644); err != nil {
		return err
	}
	for _, file := range append(files, "SHA256SUMS.txt") {
		if err := os.Rename(filepath.Join(dir, file), filepath.Join(out, file)); err != nil {
			return err
		}
	}
	fmt.Println("Listo en", out)
	return nil
}

func main() {
	out := flag.String("out", "dist", "carpeta de destino de los cuatro ZIP")
	pilot := flag.Bool("pilot", true, "generar un piloto local para pruebas")
	cert := flag.String("cert", strings.TrimSpace(distributionCert), "certificado público alternativo para una distribución propia con -pilot=false")
	flag.Parse()
	if flag.NArg() > 0 || strings.TrimSpace(*out) == "" {
		flag.Usage()
		os.Exit(2)
	}
	if err := run(*out, *pilot, *cert); err != nil {
		log.SetFlags(0)
		log.Fatal(err)
	}
}
