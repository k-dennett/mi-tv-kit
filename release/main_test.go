package main

import (
	"archive/zip"
	"bytes"
	"io"
	"os"
	"strings"
	"testing"

	"mitvkit/internal/version"
)

func TestArchive(t *testing.T) {
	assets := map[string][]byte{"clave_privada": []byte("fuera")}
	for _, name := range notices {
		assets[name] = []byte("Archivo " + name)
	}
	seen := map[string]bool{}
	for _, platform := range targets {
		for _, local := range []bool{true, false} {
			name := platform.filename(local)
			if seen[name] || strings.Contains(name, "local-") != local {
				t.Fatal(name)
			}
			seen[name] = true
			var buf bytes.Buffer
			if err := archive(&buf, platform, local, strings.NewReader("programa"), assets); err != nil {
				t.Fatal(err)
			}
			files, err := zip.NewReader(bytes.NewReader(buf.Bytes()), int64(buf.Len()))
			if err != nil {
				t.Fatal(err)
			}
			want := []string{platform.executable, "LEEME.txt", "LICENSE", "launcher/FONT-LICENSE-OFL.txt", "launcher/ICONS-LICENSE-FLUENT-EMOJI.txt"}
			if len(files.File) != len(want) {
				t.Fatal("número de archivos en ZIP", len(files.File))
			}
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
					for _, required := range []string{"MiTV-AESP0", "PI.2055 release-keys", "limpieza reversible", "RESTAURAR", "REVERTIR", "CleanYourTV", "Depuración USB", "ACTUALIZAR", "Reconectar audio", "OPTIMIZAR", "GUARDAR", "Actualizar aplicaciones", "Revisar", "MiTVKit"} {
						if !strings.Contains(string(raw), required) {
							t.Fatalf("%s: falta %q en la guía", name, required)
						}
					}
					if !strings.HasPrefix(string(raw), "Mi TV Kit "+version.Name+"\n") ||
						strings.Contains(string(raw), "COMPILACIÓN LOCAL") != local || !strings.Contains(string(raw), platform.executable) ||
						!strings.Contains(string(raw), "INSTALAR") || strings.Contains(string(raw), "BORRAR") ||
						(!local && strings.Contains(string(raw), "firma de desarrollo")) {
						t.Fatal(name, "guía incorrecta")
					}
				default:
					if !bytes.Equal(raw, assets[f.Name]) {
						t.Fatal("archivo incorrecto", f.Name)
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

func TestDescargasDeLaGuia(t *testing.T) {
	raw, err := os.ReadFile("../README.md")
	if err != nil {
		t.Fatal(err)
	}
	base := "https://github.com/k-dennett/mi-tv-kit/releases/latest/download/"
	if !strings.Contains(string(raw), "**Código "+version.Name+"**") {
		t.Errorf("la guía debe identificar la versión de las fuentes %s", version.Name)
	}
	names := []string{"SHA256SUMS.txt"}
	for _, platform := range targets {
		names = append(names, platform.filename(false))
	}
	for _, name := range names {
		if !strings.Contains(string(raw), "("+base+name+")") {
			t.Errorf("falta el enlace de descarga de %s para %s", name, version.Name)
		}
	}
}
