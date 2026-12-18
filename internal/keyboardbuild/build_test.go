package keyboardbuild

import (
	"archive/zip"
	"bytes"
	"os"
	"path/filepath"
	"testing"
)

func TestUtilityJar(t *testing.T) {
	for _, c := range []struct {
		name, data string
		valid      bool
	}{
		{"classes.dex", "dex\n039\x00LTecladoKit;", true},
		{"classes.dex", "dex\n039\x00LOtraClase;", false},
		{"classes.dex", "LTecladoKit;", false},
		{"TecladoKit.class", "dex\n039\x00LTecladoKit;", false},
	} {
		var buf bytes.Buffer
		w := zip.NewWriter(&buf)
		f, err := w.Create(c.name)
		if err != nil {
			t.Fatal(err)
		}
		if _, err = f.Write([]byte(c.data)); err != nil {
			t.Fatal(err)
		}
		if err = w.Close(); err != nil {
			t.Fatal(err)
		}
		if validJar(buf.Bytes()) != c.valid || validJar(buf.Bytes()[:8]) {
			t.Fatal("comprobación incorrecta del JAR", c.name)
		}
	}
}

func TestMissingSDKPreservesPrevious(t *testing.T) {
	root := t.TempDir()
	t.Setenv("ANDROID_HOME", root)
	dst := filepath.Join(root, "teclado.jar")
	if err := os.WriteFile(dst, []byte("anterior"), 0600); err != nil {
		t.Fatal(err)
	}
	if _, err := compile("TecladoKit.java", dst); err == nil {
		t.Fatal("se esperaba un error si falta el SDK")
	}
	if data, err := os.ReadFile(dst); err != nil || string(data) != "anterior" {
		t.Fatal("se modificó la utilidad anterior", err)
	}
}
