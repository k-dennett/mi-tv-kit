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

func (t target) filename(local bool) string {
	if local {
		return "mi-tv-kit-local-" + t.label + ".zip"
	}
	return "mi-tv-kit-" + t.label + ".zip"
}

func (t target) instructions(local bool) string {
	text := "Mi TV Kit " + version.Name + "\n"
	if local {
		text += "\nCOMPILACIÓN LOCAL · El APK usa una firma de desarrollo de Android.\n"
	} else {
		text += "El APK de Android lleva la firma de distribución.\n"
	}
	open := "Abre «" + t.executable + "» con un doble clic."
	if t.os == "linux" {
		open = "Abre una terminal en la carpeta extraída y ejecuta ./mi-tv-kit"
	}
	return text + `
Antes de instalar
· Xiaomi Mi TV Stick de primera generación, modelo MiTV-AESP0, Android TV 9,
  compilación PI.2055 release-keys y un solo usuario. Para otros modelos
  usa la opción 5, que solo consulta información.
· En versiones anteriores se comprobó la instalación de fábrica con los perfiles
  Personalizar y Completo, conservando los datos. También se probaron la
  recuperación con 3 y la reactivación con 6.
· Los ejecutables de escritorio carecen de firma de editor. Verifica el origen
  del ZIP y mantén activas las protecciones de tu equipo.

Si ya usas Mi TV Kit
· Si conservas la copia original, usa el computador y la cuenta que la guardan.
· Prepara la conexión como indica el paso 3 y elige 6. Confirma con ACTUALIZAR.
  Se conservan tus preferencias y datos. Apaga la depuración USB al terminar.
· Si Mi TV Kit es tu Inicio y falta la copia, el asistente guardará y verificará
  una nueva antes de actualizar. Si ya tienes la misma versión, escribe GUARDAR
  para crear solo la copia. Pulsa Intro para cancelar. Las apps y sus datos
  privados se quedan en el Stick.
· Si instalaste con 2 y Mi TV Kit está activo, la opción 6 puede ofrecer
  precompilar Prime Video. Ocupa más espacio y la mejora puede ser pequeña.
  Escribe OPTIMIZAR para aceptar o pulsa Intro para omitirlo. Al recuperar
  Android TV con 3 se intenta volver al modo anterior si la versión de
  Prime Video sigue siendo la misma.

Instalación desde Android TV
1. Extrae el ZIP. ` + open + `
2. Elige 1 para simular sin conexión. Vuelve a abrir el asistente para instalar.
3. Conecta los dos equipos a la misma red privada de confianza. La conexión
   ADB de Android 9 no está cifrada. En el Stick abre Ajustes → Preferencias
   del dispositivo → Información y pulsa siete veces Compilación. Activa
   Depuración USB en Opciones para desarrolladores. Consulta la IP en
   Información → Estado. Deja el Stick en Inicio, sin reproducir contenido.
4. Elige 2 e indica la IP. Si falta ADB, el asistente puede descargarlo de
   Google con tu autorización. Acepta en la TV solo la solicitud de tu equipo.
5. Elige Solo Inicio para empezar o Personalizar para activar los atajos
   sin limpieza. El perfil completo puede desactivar hasta 21 paquetes,
   incluidos TalkBack, Mi Cast y el actualizador de Xiaomi.
   Al personalizar o reactivar, Intro activa el foco de vinculación Bluetooth.
   Puede leer ventanas de Ajustes para enfocar Sincronizar. Tú confirmas
   con OK. Escribe n para omitirlo o desactívalo en Accesibilidad.
6. Revisa el nombre del Stick y los cambios. La limpieza reversible conserva
   los datos y la caché. Escribe INSTALAR para aplicar el plan. Conserva la
   copia de recuperación en el mismo computador. Deja el Stick encendido
   y espera al resumen.
7. Comprueba la casita, los atajos, Google Cast, la voz y el mando del móvil.
   Apaga la depuración USB al terminar, también si cancelas la operación.

Con el mando
· Mantén OK en el engranaje y elige Personalizar Inicio. En Diseño, prueba
  de 4 a 7 columnas y hasta dos filas adicionales. OK guarda cada cambio.
· En Ayuda, usa ↓ para consultar los gestos, la actualización y la recuperación.
  Actualizar aplicaciones abre Google Play. Para Mi TV Kit usa 6 en el computador.
· Con los atajos activos, toca Aplicaciones para abrir la biblioteca.
  Mantén Aplicaciones un segundo para abrir el Centro de control.
  Atrás cierra el panel y te devuelve a la pantalla anterior.
· En Centro de control → Bluetooth → Reconectar audio, elige un accesorio
  vinculado. Si ya suena otro, confirma con Cambiar audio o pulsa Cancelar
  para mantener la salida actual. Los porcentajes de batería aparecen a
  medida que se reciben lecturas fiables.
· En la biblioteca, mantén OK sobre una app y elige Editar Inicio.
  Pulsa OK en cada acceso que quieras añadir o quitar. La app se conserva.
· En Pantalla, ajusta el Modo nocturno y Salvapantallas tenue por separado.
  La atenuación de Mi TV Kit deja intacto el brillo del vídeo.
· Con el clima activo, pulsa OK en la temperatura para ver cinco días.
  Mantén OK sobre el clima para elegir la ciudad o desactivarlo.
· Para el teclado físico, elige 9 en el computador. Elige la distribución
  inicial y usa Ctrl + Espacio para cambiar entre las disponibles.
  Para escribir @, usa AltGr + Q en Español (Latinoamérica), AltGr + 2
  en Español (España) o Mayús + 2 en Inglés (EE. UU., internacional).
  Si el teclado está en reposo, pulsa Mayús y repite la búsqueda.

Soluciones rápidas
· Si el asistente no encuentra el Stick, revisa la IP, la red y la autorización
  en la TV. Comprueba la conexión con 5.
· Si aparece Revisar, comprueba el elemento indicado y repite la comprobación
  con 6 desde Inicio. Para los atajos, revisa Ajustes → Accesibilidad.
· Si la copia no se puede validar, consérvala y revisa la cuenta y el equipo
  donde se guardó. Evita reinstalar o borrar datos.

Recuperación desde el computador que guarda la copia
· Conserva la carpeta de tu Stick dentro de MiTVKit. El asistente muestra
  la ruta al guardar la copia.
· Si la opción 6 creó una copia al faltar la original, 3 vuelve a Android TV
  o 8 a CleanYourTV, según indique el resumen. Revisa los atajos y el reloj.
  No se reconstruyen ajustes, permisos ni paquetes anteriores. La opción 4
  necesita la copia original. Reactivar tras usar 3 requiere su registro.

Con la copia original
· Si instalaste con 2, vuelve a activar la depuración y elige 3. Confirma
  con RESTAURAR para recuperar Android TV y los ajustes guardados. La copia
  no recupera los datos borrados. Con 4 puedes reactivar solo el actualizador
  de Xiaomi. Para volver a Mi TV Kit tras usar 3, elige 6 y confirma con
  REACTIVAR.
· Si usas un Inicio compatible de CleanYourTV, la opción 7 permite migrar
  conservando ese Inicio y sus datos. Para volver a él, usa 8 y REVERTIR.
· Si se corta la conexión, vuelve a conectar el mismo Stick y usa 3 u 8
  según el caso. Si aparece la recuperación de Google, mantén el Stick
  encendido y evita reiniciarlo. Si instalaste con 2, usa 3 para recuperarlo.

Guía y preguntas frecuentes · https://github.com/k-dennett/mi-tv-kit#readme
Basado en CleanYourTV de Gathin · https://github.com/Gathin23/cleanyourtv
Los avisos de licencias se incluyen en LICENSE y en la carpeta launcher.
`
}

// Solo se copian estos archivos. Nunca se recorre el directorio de trabajo.
var notices = []string{"LICENSE", "launcher/FONT-LICENSE-OFL.txt", "launcher/ICONS-LICENSE-FLUENT-EMOJI.txt"}

func archive(w io.Writer, t target, local bool, binary io.Reader, assets map[string][]byte) error {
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
	if err := add("LEEME.txt", 0644, strings.NewReader(t.instructions(local))); err != nil {
		return err
	}
	for _, name := range notices {
		if len(assets[name]) == 0 {
			return fmt.Errorf("falta el archivo %s", name)
		}
		if err := add(name, 0644, bytes.NewReader(assets[name])); err != nil {
			return err
		}
	}
	return z.Close()
}

func build(t target, dir string, local bool, assets map[string][]byte, launcher, keyboard []byte) (string, error) {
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
	name := t.filename(local)
	dst, err := os.Create(filepath.Join(dir, name))
	if err != nil {
		return "", err
	}
	hash := sha256.New()
	if err := archive(io.MultiWriter(dst, hash), t, local, bytes.NewReader(src), assets); err != nil {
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
			return fmt.Errorf("la distribución requiere una firma de Android propia")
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

func verifyAPK(local bool, cert string) error {
	if st, err := os.Stat(apk); err != nil || !st.Mode().IsRegular() || st.Size() == 0 {
		return fmt.Errorf("prepara el APK en %s antes de empaquetar", apk)
	}
	if local {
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

func run(out string, local bool, cert string) error {
	if err := verifyAPK(local, cert); err != nil {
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
	assets := make(map[string][]byte)
	for _, name := range notices {
		text, err := os.ReadFile(name)
		if err != nil {
			return err
		}
		assets[name] = text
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
		fmt.Println("Preparando", t.filename(local))
		line, err := build(t, dir, local, assets, launcher, keyboard)
		if err != nil {
			return err
		}
		sums.WriteString(line)
		files = append(files, t.filename(local))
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
	local := flag.Bool("local", true, "generar paquetes locales con un nombre distinto al de distribución")
	cert := flag.String("cert", strings.TrimSpace(distributionCert), "certificado público alternativo para una distribución propia con -local=false")
	flag.Parse()
	if flag.NArg() > 0 || strings.TrimSpace(*out) == "" {
		flag.Usage()
		os.Exit(2)
	}
	if err := run(*out, *local, *cert); err != nil {
		log.SetFlags(0)
		log.Fatal(err)
	}
}
