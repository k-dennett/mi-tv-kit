// Package keyboardbuild compila la utilidad de teclado desde el SDK local.
package keyboardbuild

import (
	"archive/zip"
	"bytes"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
)

// Build prepara el recurso que Go incorporará al instalador. El APK del
// launcher se firma por separado y no cambia al compilar esta utilidad.
func Build() ([]byte, error) {
	return compile("teclado/TecladoKit.java", "instalador/assets/teclado.jar")
}

func invoke(tool string, args ...string) error {
	if root := os.Getenv("JAVA_HOME"); root != "" {
		tool = filepath.Join(root, "bin", tool)
	}
	path, err := exec.LookPath(tool)
	if err != nil || !filepath.IsAbs(path) {
		return errors.New("configura JAVA_HOME con la ruta de un JDK 17")
	}
	cmd := exec.Command(path, args...)
	cmd.Stdout, cmd.Stderr = os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		return fmt.Errorf("falló la compilación de la utilidad de teclado con %s (%w)", filepath.Base(path), err)
	}
	return nil
}

func compile(source, dst string) ([]byte, error) {
	sdk := os.Getenv("ANDROID_HOME")
	if sdk == "" {
		sdk = os.Getenv("ANDROID_SDK_ROOT")
	}
	if !filepath.IsAbs(sdk) {
		return nil, errors.New("configura ANDROID_HOME con la ruta absoluta del SDK de Android")
	}
	android := filepath.Join(sdk, "platforms", "android-34", "android.jar")
	d8 := filepath.Join(sdk, "build-tools", "34.0.0", "lib", "d8.jar")
	for _, path := range []string{android, d8} {
		if st, err := os.Stat(path); err != nil || !st.Mode().IsRegular() {
			return nil, errors.New("instala Android SDK Platform 34 y Build-Tools 34.0.0 para compilar la utilidad de teclado")
		}
	}
	dir, err := os.MkdirTemp(filepath.Dir(dst), ".teclado-")
	if err != nil {
		return nil, err
	}
	defer os.RemoveAll(dir)
	if err := invoke("javac", "--release", "8", "-encoding", "UTF-8", "-proc:none", "-g:none", "-classpath", android, "-d", dir, source); err != nil {
		return nil, err
	}
	// Ejecutar D8 directamente con Java también admite rutas con espacios
	// en Windows, sin pasar los argumentos por cmd.exe.
	jar := filepath.Join(dir, "teclado.jar")
	args := []string{"-classpath", d8, "com.android.tools.r8.D8", "--min-api", "28", "--lib", android, "--output", jar}
	files, err := os.ReadDir(dir)
	if err != nil {
		return nil, err
	}
	for _, file := range files {
		if strings.HasSuffix(file.Name(), ".class") {
			args = append(args, filepath.Join(dir, file.Name()))
		}
	}
	if err := invoke("java", args...); err != nil {
		return nil, err
	}
	raw, err := os.ReadFile(jar)
	if err != nil {
		return nil, err
	}
	if !validJar(raw) {
		return nil, errors.New("D8 no produjo la utilidad de teclado esperada")
	}
	if err := os.Rename(jar, dst); err != nil {
		return nil, err
	}
	return raw, nil
}

func validJar(raw []byte) bool {
	z, err := zip.NewReader(bytes.NewReader(raw), int64(len(raw)))
	if err != nil || len(z.File) != 1 || z.File[0].Name != "classes.dex" {
		return false
	}
	r, err := z.File[0].Open()
	if err != nil {
		return false
	}
	defer r.Close()
	dex, err := io.ReadAll(r)
	return err == nil && bytes.HasPrefix(dex, []byte("dex\n")) && bytes.Contains(dex, []byte("LTecladoKit;"))
}
