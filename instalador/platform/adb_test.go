package platform

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
)

type transport func(*http.Request) (*http.Response, error)

func (t transport) RoundTrip(req *http.Request) (*http.Response, error) { return t(req) }

func fixture(t *testing.T) (release, []byte) {
	t.Helper()
	var buf bytes.Buffer
	z := zip.NewWriter(&buf)
	r := release{host: "win"}
	for _, s := range []string{"adb.exe", "AdbWinApi.dll", "AdbWinUsbApi.dll", "fastboot.exe"} {
		part, err := z.Create("platform-tools/" + s)
		if err != nil {
			t.Fatal(err)
		}
		if _, err := io.WriteString(part, s); err != nil {
			t.Fatal(err)
		}
		if s != "fastboot.exe" {
			r.files = append(r.files, binaryFile{s, int64(len(s)), fmt.Sprintf("%x", sha256.Sum256([]byte(s)))})
		}
	}
	if err := z.Close(); err != nil {
		t.Fatal(err)
	}
	r.size = int64(buf.Len())
	r.hash = fmt.Sprintf("%x", sha256.Sum256(buf.Bytes()))
	return r, buf.Bytes()
}

func fakeClient(t *testing.T, data []byte) *http.Client {
	t.Helper()
	return &http.Client{Transport: transport(func(req *http.Request) (*http.Response, error) {
		if req.URL.String() != "https://dl.google.com/android/repository/platform-tools_r"+version+"-win.zip" {
			t.Fatal(req.URL)
		}
		return &http.Response{StatusCode: 200, Body: io.NopCloser(bytes.NewReader(data)), ContentLength: -1}, nil
	})}
}

func TestNoApprovalNoNetwork(t *testing.T) {
	r, _ := fixture(t)
	root := t.TempDir()
	deny := func(msg string) bool {
		if !strings.Contains(msg, terms) || !strings.Contains(msg, "dl.google.com") {
			t.Fatal(msg)
		}
		return false
	}
	for _, f := range []func(string) bool{nil, deny} {
		if p, err := provision(root, r, f, nil); p != "" || err == nil {
			t.Fatal("se esperaba cancelación")
		}
	}
	if entries, err := os.ReadDir(root); err != nil || len(entries) > 0 {
		t.Fatal(entries, err)
	}
}

func TestArchiveAndCache(t *testing.T) {
	r, data := fixture(t)
	root := t.TempDir()
	p, err := provision(root, r, func(string) bool { return true }, fakeClient(t, data))
	if err != nil {
		t.Fatal(err)
	}
	dir := filepath.Dir(p)
	files, err := os.ReadDir(dir)
	if err != nil || len(files) != 3 || filepath.Base(p) != "adb.exe" {
		t.Fatal(p, files, err)
	}
	if hit, err := provision(root, r, nil, nil); err != nil || hit != p {
		t.Fatal(hit, err)
	}
	dll := filepath.Join(dir, "AdbWinApi.dll")
	if err := os.WriteFile(dll, bytes.Repeat([]byte{'x'}, len("AdbWinApi.dll")), 0700); err != nil {
		t.Fatal(err)
	}
	if hit, err := provision(root, r, nil, nil); err == nil || hit != "" {
		t.Fatal("aceptó una DLL alterada")
	}
}

func TestInvalidArchive(t *testing.T) {
	for _, kind := range []string{"truncated", "oversize", "hash", "dll", "missing"} {
		t.Run(kind, func(t *testing.T) {
			r, data := fixture(t)
			switch kind {
			case "truncated":
				data = data[:len(data)-1]
			case "oversize":
				data = append(data, 0)
			case "hash":
				data[len(data)-1] ^= 1
			case "dll":
				r.files[1].hash = "incorrecto"
			case "missing":
				r.files[1].name = "falta.dll"
			}
			root := t.TempDir()
			if p, err := provision(root, r, func(string) bool { return true }, fakeClient(t, data)); p != "" || err == nil {
				t.Fatal("se esperaba rechazo")
			}
			if entries, err := os.ReadDir(root); err != nil || len(entries) > 0 {
				t.Fatal(entries, err)
			}
		})
	}
}

func TestLocalADBBeforeDownload(t *testing.T) {
	name := "adb"
	if runtime.GOOS == "windows" {
		name = "adb.exe"
	}
	root := t.TempDir()
	dir := filepath.Join(root, "platform-tools")
	if err := os.Mkdir(dir, 0700); err != nil {
		t.Fatal(err)
	}
	p := filepath.Join(dir, name)
	if err := os.WriteFile(p, []byte("prueba de búsqueda"), 0700); err != nil {
		t.Fatal(err)
	}
	t.Setenv("ANDROID_HOME", root)
	t.Setenv("ANDROID_SDK_ROOT", "")
	t.Setenv("PATH", t.TempDir())
	if got, err := ADB(nil); err != nil || got != p {
		t.Fatal(got, err)
	}
	t.Setenv("ANDROID_HOME", "")
	t.Setenv("PATH", dir)
	if got, err := ADB(nil); err != nil || got != p {
		t.Fatal(got, err)
	}
}

// Prueba adicional para quien ya tenga los ZIP originales en su equipo.
// Nunca descarga archivos ni ejecuta sus contenidos.
func TestLocalOfficialArchives(t *testing.T) {
	base := os.Getenv("PLATFORM_TOOLS_TEST_ZIPS")
	if base == "" {
		t.Skip("faltan ZIP locales")
	}
	for system, r := range stable {
		t.Run(system, func(t *testing.T) {
			b, err := os.ReadFile(filepath.Join(base, "platform-tools_r"+version+"-"+r.host+".zip"))
			if err != nil {
				t.Fatal(err)
			}
			if int64(len(b)) != r.size || fmt.Sprintf("%x", sha256.Sum256(b)) != r.hash {
				t.Fatal("ZIP no verificado")
			}
			root := t.TempDir()
			if err := extract(b, root, filepath.Join(root, "prueba"), r); err != nil {
				t.Fatal(err)
			}
		})
	}
}
