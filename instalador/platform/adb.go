// Package platform localiza ADB sin ejecutar programas ni modificar el SDK.
package platform

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"time"
)

const (
	version = "37.0.3"
	terms   = "https://developer.android.com/studio/terms"
	guide   = "https://developer.android.com/tools/releases/platform-tools"
)

type binaryFile struct {
	name string
	size int64
	hash string
}

type release struct {
	host  string
	size  int64
	hash  string
	files []binaryFile // El primer archivo siempre es el ejecutable.
}

// Canal estable de repository2-3.xml. Los tamaños y las sumas de los ZIP se
// cotejaron con el catálogo de Google antes de fijar estos SHA-256.
var stable = map[string]release{
	"darwin": {"darwin", 16597626, "df21339b9371fef9b19264404338dc686f59a88a1dce634b963da344909001d6", []binaryFile{
		{"adb", 19722944, "a1c4253c2f7336dd3e600689aef1c451ca0c74a614ea8495a79058fcd7299de3"},
	}},
	"linux": {"linux", 9571024, "214548146cadb2ca3508143d8a1d4be4c59de5bb837253e3ede89ed74cf450d1", []binaryFile{
		{"adb", 11114880, "7c8042370cb04ad0f6ead179174d8cc52f119ffbcafdefe6db9a4db49b731f95"},
	}},
	"windows": {"win", 8188601, "89d108360a3bf2924d3bea837239edaccc22fd6ff5befd3787c4348a9fe4f09d", []binaryFile{
		{"adb.exe", 8659608, "bae5ce98846b19caa74a34900850caa8b21d01976932b2ad83baeb5de5651aee"},
		{"AdbWinApi.dll", 108184, "ed20abfb8b423029a2278d3947c1a1235774afd1b0e0e08405591e6f1d237a49"},
		{"AdbWinUsbApi.dll", 73368, "ac658211ac7991ce581f4f2efff86358abdca8eb1bc0f38d7686cbf4215f7c1f"},
	}},
}

func localADB() string {
	name := "adb"
	if runtime.GOOS == "windows" {
		name = "adb.exe"
	}
	if p, err := exec.LookPath(name); err == nil && filepath.IsAbs(p) {
		return p
	}
	roots := []string{os.Getenv("ANDROID_HOME"), os.Getenv("ANDROID_SDK_ROOT")}
	if home, err := os.UserHomeDir(); err == nil {
		switch runtime.GOOS {
		case "darwin":
			roots = append(roots, filepath.Join(home, "Library", "Android", "sdk"))
		case "linux":
			roots = append(roots, filepath.Join(home, "Android", "Sdk"))
		case "windows":
			roots = append(roots, filepath.Join(os.Getenv("LOCALAPPDATA"), "Android", "Sdk"))
		}
	}
	for _, root := range roots {
		if filepath.IsAbs(root) {
			if p, err := exec.LookPath(filepath.Join(root, "platform-tools", name)); err == nil {
				return p
			}
		}
	}
	return ""
}

func supported(system, arch string) bool {
	switch system {
	case "darwin":
		return arch == "amd64" || arch == "arm64"
	case "linux":
		return arch == "amd64"
	case "windows":
		return arch == "386" || arch == "amd64" || arch == "arm64"
	}
	return false
}

// ADB prefiere una instalación local. Sin ella, la primera descarga exige
// una respuesta afirmativa al texto completo de la solicitud de autorización.
func ADB(approve func(string) bool) (string, error) {
	if p := localADB(); p != "" {
		return p, nil
	}
	if !supported(runtime.GOOS, runtime.GOARCH) {
		return "", fmt.Errorf("instala una versión de ADB para %s/%s en tu PATH y vuelve a intentarlo. Más información en %s", runtime.GOOS, runtime.GOARCH, guide)
	}
	dir, err := os.UserCacheDir()
	if err != nil || !filepath.IsAbs(dir) {
		return "", fmt.Errorf("no se encontró una caché local. Puedes instalar ADB en tu PATH desde %s", guide)
	}
	client := &http.Client{
		Timeout: 2 * time.Minute,
		CheckRedirect: func(req *http.Request, via []*http.Request) error {
			host := req.URL.Hostname()
			if len(via) > 5 || req.URL.Scheme != "https" || (host != "dl.google.com" && !strings.HasSuffix(host, ".gvt1.com")) {
				return fmt.Errorf("redirección inesperada al descargar Platform-Tools")
			}
			return nil
		},
	}
	return provision(filepath.Join(dir, "mi-tv-kit"), stable[runtime.GOOS], approve, client)
}

func provision(root string, r release, approve func(string) bool, client *http.Client) (string, error) {
	dir := filepath.Join(root, "platform-tools-"+version+"-"+r.host)
	path := filepath.Join(dir, r.files[0].name)
	if _, err := os.Lstat(dir); err == nil {
		if !valid(dir, r) {
			return "", fmt.Errorf("la copia de ADB en %s no pasó la verificación. Mueve esa carpeta fuera de la caché y vuelve a intentarlo", dir)
		}
		return path, nil
	} else if !os.IsNotExist(err) {
		return "", err
	}
	question := fmt.Sprintf("Falta ADB. La descarga de Android SDK Platform-Tools %s desde dl.google.com ocupa %.1f MB. Se guardará ADB en la caché de tu usuario.\nLee la licencia de Google en %s\n¿Aceptas esa licencia y autorizas la descarga?", version, float64(r.size)/1e6, terms)
	if approve == nil || !approve(question) {
		return "", fmt.Errorf("descarga cancelada. Puedes instalar ADB desde %s y añadirlo al PATH", guide)
	}
	url := "https://dl.google.com/android/repository/platform-tools_r" + version + "-" + r.host + ".zip"
	resp, err := client.Get(url)
	if err != nil {
		return "", fmt.Errorf("no se pudo descargar Platform-Tools de Google. Revisa tu conexión o instala ADB desde %s. %w", guide, err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK || (resp.ContentLength >= 0 && resp.ContentLength != r.size) {
		return "", fmt.Errorf("Google no entregó el archivo esperado (HTTP %d). Puedes instalar ADB desde %s", resp.StatusCode, guide)
	}
	data, err := io.ReadAll(io.LimitReader(resp.Body, r.size+1))
	if err != nil || int64(len(data)) != r.size || fmt.Sprintf("%x", sha256.Sum256(data)) != r.hash {
		return "", fmt.Errorf("la descarga de Platform-Tools no pasó la verificación de integridad")
	}
	if err := extract(data, root, dir, r); err != nil {
		return "", err
	}
	return path, nil
}

func extract(data []byte, root, dir string, r release) error {
	z, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
	if err != nil {
		return err
	}
	if err := os.MkdirAll(root, 0700); err != nil {
		return err
	}
	tmp, err := os.MkdirTemp(root, ".descarga-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(tmp)
	// Nunca usar un nombre del ZIP como ruta de escritura.
	for _, f := range r.files {
		file, err := z.Open("platform-tools/" + f.name)
		if err != nil {
			return fmt.Errorf("falta %s en Platform-Tools", f.name)
		}
		content, err := io.ReadAll(io.LimitReader(file, f.size+1))
		file.Close()
		if err != nil || int64(len(content)) != f.size {
			return fmt.Errorf("no se pudo leer %s de Platform-Tools", f.name)
		}
		if err := os.WriteFile(filepath.Join(tmp, f.name), content, 0700); err != nil {
			return err
		}
	}
	if !valid(tmp, r) {
		return fmt.Errorf("los archivos de ADB no pasaron la verificación de integridad")
	}
	if err := os.Rename(tmp, dir); err != nil && !valid(dir, r) {
		return err
	}
	return nil
}

func valid(dir string, r release) bool {
	info, err := os.Lstat(dir)
	if err != nil || !info.IsDir() {
		return false
	}
	entries, err := os.ReadDir(dir)
	if err != nil || len(entries) != len(r.files) {
		return false
	}
	for _, f := range r.files {
		path := filepath.Join(dir, f.name)
		info, err := os.Lstat(path)
		if err != nil || !info.Mode().IsRegular() || info.Size() != f.size {
			return false
		}
		if runtime.GOOS != "windows" && info.Mode()&0100 == 0 {
			return false
		}
		file, err := os.Open(path)
		if err != nil {
			return false
		}
		hash := sha256.New()
		n, err := io.Copy(hash, io.LimitReader(file, f.size+1))
		file.Close()
		if err != nil || n != f.size || fmt.Sprintf("%x", hash.Sum(nil)) != f.hash {
			return false
		}
	}
	return true
}
