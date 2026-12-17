package main

import (
	"archive/zip"
	"bytes"
	"io"
	"strings"
	"testing"
)

func TestArchive(t *testing.T) {
	licenses := map[string][]byte{"clave_privada": []byte("fuera")}
	for _, name := range notices {
		licenses[name] = []byte("Aviso " + name)
	}
	seen := map[string]bool{}
	for _, platform := range targets {
		for _, pilot := range []bool{true, false} {
			name := platform.filename(pilot)
			if seen[name] || strings.Contains(name, "piloto") != pilot {
				t.Fatal(name)
			}
			seen[name] = true
			var buf bytes.Buffer
			if err := archive(&buf, platform, pilot, strings.NewReader("programa"), licenses); err != nil {
				t.Fatal(err)
			}
			files, err := zip.NewReader(bytes.NewReader(buf.Bytes()), int64(buf.Len()))
			if err != nil {
				t.Fatal(err)
			}
			if len(files.File) != 5 {
				t.Fatal("número de archivos en ZIP", len(files.File))
			}
			want := []string{platform.executable, "LEEME.txt", "LICENSE", "launcher/FONT-LICENSE-OFL.txt", "launcher/ICONS-LICENSE-FLUENT-EMOJI.txt"}
			for i, f := range files.File {
				if f.Name != want[i] || !f.Mode().IsRegular() || f.Comment != "" {
					t.Fatal(f.Name, f.Mode())
				}
				if i == 0 && f.Mode().Perm() != 0755 || i > 0 && f.Mode().Perm() != 0644 {
					t.Fatal(f.Name, f.Mode())
				}
				src, err := f.Open()
				if err != nil {
					t.Fatal(err)
				}
				raw, err := io.ReadAll(src)
				src.Close()
				if err != nil {
					t.Fatal(err)
				}
				switch i {
				case 0:
					if string(raw) != "programa" {
						t.Fatal("ejecutable alterado")
					}
				case 1:
					if strings.Contains(string(raw), "PILOTO LOCAL") != pilot || !strings.Contains(string(raw), platform.executable) {
						t.Fatal(name, "guía incorrecta")
					}
				default:
					if !bytes.Equal(raw, licenses[f.Name]) {
						t.Fatal("aviso incorrecto", f.Name)
					}
				}
			}
		}
	}
	if len(seen) != 8 {
		t.Fatal("faltan plataformas")
	}
}

func TestRequireNotices(t *testing.T) {
	if err := archive(io.Discard, targets[0], true, strings.NewReader("programa"), nil); err == nil {
		t.Fatal("se debe rechazar el ZIP sin avisos")
	}
}

func TestCheckSigner(t *testing.T) {
	cert := strings.Repeat("ab", 32)
	info := "Signer #1 certificate SHA-256 digest: " + cert + "\r\n"
	if err := checkSigner("Signer #1 certificate DN: CN=Distribución\r\n"+info, cert); err != nil {
		t.Fatal(err)
	}
	for _, bad := range []string{
		"",
		"Signer #1 certificate SHA-256 digest: " + strings.Repeat("12", 32),
		"Signer #1 certificate DN: CN=Android Debug, O=Android, C=US\n" + info,
		info + "Signer #2 certificate DN: CN=Firma 2",
	} {
		if checkSigner(bad, cert) == nil {
			t.Fatal("se aceptó una firma no válida")
		}
	}
}
