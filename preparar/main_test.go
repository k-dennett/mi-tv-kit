package main

import (
	"bytes"
	"errors"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

func TestLocalIdentity(t *testing.T) {
	id := strings.Repeat("ab", 32)
	cert := "Signer #1 certificate DN: C=US, O=Android, CN=Android Debug\r\nSigner #1 certificate SHA-256 digest: " + id + "\r\n"
	info := "package: name='app.mitvkit.home' versionCode='1' versionName='1.0.0'\r\n"
	if got, err := localCert(cert, info); err != nil || id != got {
		t.Fatal(got, err)
	}
	for _, bad := range [][2]string{
		{strings.Replace(cert, "CN=Android Debug", "CN=Android Debug test", 1), info},
		{cert + "Signer #2 certificate DN: CN=Android Debug\n", info},
		{strings.Replace(cert, id, "bad", 1), info},
		{cert, info + "application-debuggable\n"},
		{cert, "package: name='app.mitvkit.home2' versionCode='1' versionName='1.0.0'\n"},
		{"", info},
	} {
		if _, err := localCert(bad[0], bad[1]); err == nil {
			t.Fatal("se aceptó un APK inesperado")
		}
	}
}

func TestStage(t *testing.T) {
	dir := t.TempDir()
	source, dest := filepath.Join(dir, "source.apk"), filepath.Join(dir, "dest.apk")
	save := func(path, value string) {
		t.Helper()
		if err := os.WriteFile(path, []byte(value), 0600); err != nil {
			t.Fatal(err)
		}
	}
	check := func(want string) {
		t.Helper()
		data, err := os.ReadFile(dest)
		if err != nil || !bytes.Equal(data, []byte(want)) {
			t.Fatal("destino modificado", err)
		}
	}
	verify := func(path string) (string, error) {
		b, err := os.ReadFile(path)
		if err != nil {
			return "", err
		}
		if string(b) == "publica" {
			return "", errors.New("firma pública")
		}
		if string(b) == "otra firma local" {
			return "otro certificado", nil
		}
		return "mismo certificado", nil
	}
	save(source, "primera")
	if err := stage(source, dest, verify); err != nil {
		t.Fatal(err)
	}
	check("primera")
	save(source, "segunda")
	if err := stage(source, dest, verify); err != nil {
		t.Fatal(err)
	}
	check("segunda")
	for _, original := range []string{"publica", "otra firma local"} {
		save(dest, original)
		if stage(source, dest, verify) == nil {
			t.Fatal("reemplazó una versión protegida")
		}
		check(original)
	}
	save(dest, "segunda")
	save(source, "publica")
	if stage(source, dest, verify) == nil {
		t.Fatal("origen no verificado")
	}
	check("segunda")
	if matches, _ := filepath.Glob(filepath.Join(dir, ".local-*")); len(matches) > 0 {
		t.Fatal("sobraron temporales")
	}
}

func TestGradleCommand(t *testing.T) {
	tools := tools{java: filepath.Join(t.TempDir(), "java")}
	cmd, err := tools.buildCommand(options{})
	if err != nil || cmd.Dir != "launcher" || !slices.Contains(cmd.Args, "org.gradle.wrapper.GradleWrapperMain") ||
		!slices.Contains(cmd.Args, "-PlocalSigning=true") || !slices.Contains(cmd.Args, ":app:assembleRelease") {
		t.Fatal(cmd, err)
	}
	if _, err := tools.buildCommand(options{offline: true}); err == nil {
		t.Fatal("wrapper en modo sin conexión")
	}
	local := filepath.Join(t.TempDir(), "gradle de prueba & local.exe")
	if err := os.WriteFile(local, []byte("prueba"), 0700); err != nil {
		t.Fatal(err)
	}
	cmd, err = tools.buildCommand(options{gradle: local, offline: true})
	if err != nil || cmd.Path != local || !slices.Contains(cmd.Args, "--offline") {
		t.Fatal(cmd, err)
	}
	if run(options{buildOnly: true, zip: true, out: "dist"}) == nil {
		t.Fatal("opciones incompatibles")
	}
}
