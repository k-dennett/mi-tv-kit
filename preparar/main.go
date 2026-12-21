// go run ./preparar compila el APK de desarrollo desde el clon y abre el asistente local.
package main

import (
	"bytes"
	"encoding/hex"
	"errors"
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"

	"mitvkit/internal/keyboardbuild"
	"mitvkit/internal/version"
)

const (
	built = "launcher/app/build/outputs/apk/release/app-release.apk"
	asset = "instalador/assets/launcher.apk"
)

type options struct {
	gradle, out             string
	offline, buildOnly, zip bool
}

type tools struct {
	java, sdk, signer, aapt string
}

func findTools() (tools, error) {
	var t tools
	suffix := ""
	if runtime.GOOS == "windows" {
		suffix = ".exe"
	}
	java := "java" + suffix
	if root := os.Getenv("JAVA_HOME"); root != "" {
		java = filepath.Join(root, "bin", java)
	}
	var err error
	if t.java, err = exec.LookPath(java); err != nil || !filepath.IsAbs(t.java) {
		return t, errors.New("configura JAVA_HOME para que apunte a un JDK 17")
	}
	t.sdk = os.Getenv("ANDROID_HOME")
	if t.sdk == "" {
		t.sdk = os.Getenv("ANDROID_SDK_ROOT")
	}
	if !filepath.IsAbs(t.sdk) {
		return t, errors.New("configura ANDROID_HOME con la ruta absoluta de tu Android SDK")
	}
	dir := filepath.Join(t.sdk, "build-tools", "34.0.0")
	t.signer = filepath.Join(dir, "lib", "apksigner.jar")
	t.aapt = filepath.Join(dir, "aapt"+suffix)
	for _, file := range []string{t.signer, t.aapt, filepath.Join(t.sdk, "platforms", "android-34", "android.jar")} {
		if st, e := os.Stat(file); e != nil || !st.Mode().IsRegular() {
			return t, errors.New("revisa ANDROID_HOME e instala Android SDK Platform 34 y Build-Tools 34.0.0")
		}
	}
	return t, nil
}

func (t tools) buildCommand(o options) (*exec.Cmd, error) {
	// Ejecutar las clases de Java directamente evita construir órdenes para cmd.exe
	// y no depende de los permisos Unix de gradlew tras extraer un ZIP.
	program := t.java
	args := []string{"-classpath", "gradle/wrapper/gradle-wrapper.jar", "org.gradle.wrapper.GradleWrapperMain"}
	if o.gradle != "" {
		p, err := filepath.Abs(o.gradle)
		if err != nil {
			return nil, errors.New("ruta de Gradle inválida")
		}
		if st, e := os.Stat(p); e != nil || !st.Mode().IsRegular() {
			return nil, errors.New("revisa el ejecutable indicado con -gradle")
		}
		if runtime.GOOS == "windows" && !strings.EqualFold(filepath.Ext(p), ".exe") {
			if !strings.EqualFold(filepath.Base(p), "gradle.bat") {
				return nil, errors.New("en Windows indica el archivo bin/gradle.bat de Gradle 8.9")
			}
			lib := filepath.Join(filepath.Dir(p), "..", "lib", "gradle-launcher-8.9.jar")
			args = []string{"-classpath", lib, "org.gradle.launcher.GradleMain"}
		} else {
			program, args = p, nil
		}
	} else if o.offline {
		return nil, errors.New("para evitar descargas del wrapper, indica también -gradle con tu copia local de Gradle 8.9")
	}
	if o.offline {
		args = append(args, "--offline")
	}
	args = append(args, "--quiet", "--no-daemon", "--console=plain", "-PlocalSigning=true", ":app:assembleRelease")
	cmd := exec.Command(program, args...)
	cmd.Dir = "launcher"
	cmd.Env = append(os.Environ(), "ANDROID_HOME="+t.sdk, "ANDROID_SDK_ROOT="+t.sdk)
	return cmd, nil
}

func localCert(signature, badging string) (string, error) {
	lines := strings.Split(strings.ReplaceAll(badging, "\r", ""), "\n")
	if !strings.HasPrefix(lines[0], "package: name='app.mitvkit.home' ") || strings.Contains(badging, "application-debuggable") {
		return "", errors.New("se esperaba el APK optimizado de Mi TV Kit")
	}
	debug := false
	fingerprint := ""
	for _, s := range strings.Split(signature, "\n") {
		line := strings.TrimSpace(strings.ToLower(s))
		if strings.HasPrefix(line, "signer #2 ") {
			return "", errors.New("el APK tiene varios firmantes")
		}
		if dn, ok := strings.CutPrefix(line, "signer #1 certificate dn:"); ok {
			for _, field := range strings.Split(dn, ",") {
				if strings.TrimSpace(field) == "cn=android debug" {
					debug = true
				}
			}
		}
		if v, ok := strings.CutPrefix(line, "signer #1 certificate sha-256 digest:"); ok {
			fingerprint = strings.TrimSpace(v)
		}
	}
	if b, err := hex.DecodeString(fingerprint); !debug || err != nil || len(b) != 32 {
		return "", errors.New("no se reconoció la firma de desarrollo de Android")
	}
	return fingerprint, nil
}

func (t tools) verify(path string) (string, error) {
	sign, err := exec.Command(t.java, "-jar", t.signer, "verify", "--min-sdk-version", "28", "--max-sdk-version", "28", "--print-certs", path).Output()
	if err != nil {
		return "", errors.New("apksigner no pudo validar el APK para Android 9")
	}
	info, err := exec.Command(t.aapt, "dump", "badging", path).Output()
	if err != nil {
		return "", errors.New("aapt no pudo leer la identidad del APK")
	}
	// El APK local que ya existe puede pertenecer a la versión anterior.
	if filepath.Clean(path) != filepath.Clean(asset) && !version.MatchAPK(string(info)) {
		return "", errors.New("la versión del launcher no coincide con el asistente")
	}
	return localCert(string(sign), string(info))
}

// Solo sustituir un APK local anterior con la misma firma. Copiar primero a un
// archivo temporal permite verificar exactamente lo que va a usar go:embed.
func stage(source, dest string, verify func(string) (string, error)) error {
	protected := errors.New("se conservó el APK existente. Prepara el APK de desarrollo en una copia separada del proyecto")
	old, err := os.Lstat(dest)
	if err != nil && !os.IsNotExist(err) || old != nil && !old.Mode().IsRegular() {
		return protected
	}
	data, err := os.ReadFile(source)
	if err != nil || len(data) == 0 {
		return errors.New("Gradle no produjo el APK esperado")
	}
	f, err := os.CreateTemp(filepath.Dir(dest), ".local-*.apk")
	if err != nil {
		return errors.New("revisa los permisos de instalador/assets")
	}
	tmp := f.Name()
	defer os.Remove(tmp)
	_, err = f.Write(data)
	if e := f.Close(); err == nil {
		err = e
	}
	if err != nil {
		return errors.New("no se pudo guardar el APK temporal")
	}
	id, err := verify(tmp)
	if err != nil {
		return err
	}
	if old == nil {
		// Un destino exclusivo también funciona en exFAT, sin enlaces físicos.
		dst, e := os.OpenFile(dest, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
		if e != nil {
			return errors.New("no se pudo crear el APK. Comprueba el destino y los permisos")
		}
		_, err = dst.Write(data)
		if e = dst.Close(); err == nil {
			err = e
		}
		if err != nil {
			os.Remove(dest)
			return errors.New("no se pudo completar la copia del APK")
		}
		return nil
	}
	current, err := os.ReadFile(dest)
	if err != nil {
		return protected
	}
	if bytes.Equal(current, data) {
		return nil
	}
	previous, err := verify(dest)
	if err != nil || id != previous {
		return protected
	}
	if now, e := os.Lstat(dest); e != nil || !os.SameFile(old, now) || !old.ModTime().Equal(now.ModTime()) {
		return protected
	}
	if err = os.Rename(tmp, dest); err != nil {
		return errors.New("no se pudo reemplazar el APK local")
	}
	return nil
}

func run(o options) error {
	if o.buildOnly && o.zip {
		return errors.New("elige solo una opción entre -solo-compilar y -zip")
	}
	if strings.TrimSpace(o.out) == "" {
		return errors.New("indica una carpeta de salida con -out")
	}
	t, err := findTools()
	if err != nil {
		return err
	}
	cmd, err := t.buildCommand(o)
	if err != nil {
		return err
	}
	fmt.Println("Compilando Mi TV Kit con firma local…")
	if err = cmd.Run(); err != nil {
		if o.offline {
			return errors.New("falló Gradle sin conexión. Comprueba la caché, el JDK 17 y el SDK 34")
		}
		return errors.New("falló Gradle. Revisa el JDK 17, el SDK 34 y la conexión. Consulta documentacion/compilar.md para ver el diagnóstico local")
	}
	// Al generar los ZIP, release compila la utilidad antes de empaquetar.
	if !o.zip {
		if _, err := keyboardbuild.Build(); err != nil {
			return err
		}
	}
	if err = stage(built, asset, t.verify); err != nil {
		return err
	}
	fmt.Println("APK de desarrollo verificado en", asset)
	if o.buildOnly {
		return nil
	}
	args := []string{"run", "-trimpath", "-buildvcs=false"}
	if o.zip {
		args = append(args, "./release", "-local=true", "-out", o.out)
	} else {
		args = append(args, "./instalador")
	}
	next := exec.Command("go", args...)
	next.Stdin, next.Stdout, next.Stderr = os.Stdin, os.Stdout, os.Stderr
	next.Env = append(os.Environ(), "GOTOOLCHAIN=local", "GOWORK=off", "GOPROXY=off")
	if err = next.Run(); err != nil {
		return errors.New("se interrumpió la ejecución. Revisa el aviso anterior")
	}
	return nil
}

func main() {
	var o options
	flag.StringVar(&o.gradle, "gradle", "", "ruta al ejecutable local de Gradle 8.9")
	flag.StringVar(&o.out, "out", "dist", "carpeta para los ZIP locales")
	flag.BoolVar(&o.offline, "offline", false, "compilar con la caché local y -gradle")
	flag.BoolVar(&o.buildOnly, "solo-compilar", false, "verificar el APK sin abrir el asistente")
	flag.BoolVar(&o.zip, "zip", false, "generar los ZIP locales en lugar de iniciar el asistente")
	flag.Parse()
	if flag.NArg() > 0 {
		flag.Usage()
		os.Exit(2)
	}
	if err := run(o); err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}
