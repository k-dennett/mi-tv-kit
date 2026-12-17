package bridge

import (
	"os"
	"path/filepath"
	"testing"
)

func TestUpdate(t *testing.T) {
	binary, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	path := filepath.Join(t.TempDir(), "Mi TV Kit.apk")
	mock(t, "Performing Streamed Install\r\nSuccess\r\n", "-t", "72", "install", "-r", path)
	d, err := Connect(binary, ip)
	if err != nil {
		t.Fatal(err)
	}
	if err = d.Update(path); err != nil {
		t.Fatal(err)
	}
	t.Setenv("BRIDGE_ANSWER", "Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]")
	if d.Update(path) == nil {
		t.Fatal("aceptó una actualización incompatible")
	}
	t.Setenv("BRIDGE_ANSWER", "Success")
	t.Setenv("BRIDGE_FAIL", "1")
	if d.Update(path) == nil {
		t.Fatal("ignoró el error de ADB")
	}
}
