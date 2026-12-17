package bridge

import (
	"context"
	"encoding/json"
	"net"
	"os"
	"path/filepath"
	"reflect"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"testing"
	"time"
)

const ip = "192.168.3.14"
const host = ip + ":5555"
const listing = "List of devices attached\r\n192.168.3.145:5555 device transport_id:5\r\n" +
	host + " device product:stick model:MiTV-AESP0 transport_id:72\r\n"

// El propio ejecutable de pruebas hace de adb. Solo evalúa una lista de
// argumentos esperados y respuestas prefijadas, sin red ni shell.
func TestMain(m *testing.M) {
	if os.Getenv("BRIDGE_MOCK") == "1" {
		var want []string
		if json.Unmarshal([]byte(os.Getenv("BRIDGE_WANT")), &want) != nil {
			os.Exit(2)
		}
		if os.Getenv("ANDROID_SERIAL") != "" || os.Getenv("ADB_SERVER_SOCKET") != "" {
			os.Exit(3)
		}
		args := os.Args[1:]
		switch {
		case reflect.DeepEqual(args, []string{"connect", host}):
			os.Stdout.WriteString("connected to " + host + "\r\n")
		case reflect.DeepEqual(args, []string{"devices", "-l"}):
			os.Stdout.WriteString(os.Getenv("BRIDGE_LIST"))
		case reflect.DeepEqual(args, want):
			os.Stdout.WriteString(os.Getenv("BRIDGE_ANSWER"))
			if os.Getenv("BRIDGE_FAIL") != "" {
				os.Exit(1)
			}
		default:
			os.Exit(4)
		}
		os.Exit(0)
	}
	os.Exit(m.Run())
}

func mock(t *testing.T, answer string, args ...string) {
	t.Helper()
	want, err := json.Marshal(args)
	if err != nil {
		t.Fatal(err)
	}
	t.Setenv("BRIDGE_WANT", string(want))
	t.Setenv("BRIDGE_LIST", listing)
	t.Setenv("BRIDGE_ANSWER", answer)
	t.Setenv("BRIDGE_FAIL", "")
	t.Setenv("BRIDGE_MOCK", "1")
	t.Setenv("ANDROID_SERIAL", "otro")
	t.Setenv("ADB_SERVER_SOCKET", "otro")
}

func TestHost(t *testing.T) {
	for _, v := range []string{ip, "10.0.0.1", "172.16.0.1", "172.31.255.254"} {
		if got, err := Host(v); err != nil || got != v+":5555" {
			t.Errorf("Host(%q) = %q, %v", v, got, err)
		}
	}
	for _, v := range []string{"", host, "192.168.1.1 ", "172.32.1.2", "172.15.1.2", "169.254.2.1",
		"127.0.0.1", "8.8.8.8", "localhost", "192.168.3.014", "::ffff:10.0.0.1", "fc00::1", "10.0.0.1\n"} {
		if _, err := Host(v); err == nil {
			t.Errorf("aceptó una dirección no válida %q", v)
		}
	}
}

func TestTransport(t *testing.T) {
	for i, tc := range []struct {
		list string
		want string
		fail bool
	}{
		{listing, "72", false},
		{host + " unauthorized transport_id:17", "", false},
		{host + " offline transport_id:17", "", false},
		{ip + ":5556 device transport_id:17", "", false},
		{host + " device", "", true},
		{host + " device transport_id:bad", "", true},
		{host + " device transport_id:0", "", true},
		{host + " device transport_id:7 transport_id:8", "", true},
		{listing + host + " device transport_id:73", "", true},
	} {
		got, err := transport(tc.list, host)
		if got != tc.want || (err != nil) != tc.fail {
			t.Errorf("caso %d: %q, %v", i, got, err)
		}
	}
}

func TestCommands(t *testing.T) {
	command := "printf '%s' 'dos palabras'; echo $PATH"
	mock(t, "uno\r\ndos\r\n", "-t", "72", "shell", command)
	binary, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	d, err := Connect(binary, ip)
	if err != nil {
		t.Fatal(err)
	}
	if got, err := d.Shell(command); err != nil || got != "uno\ndos" {
		t.Fatalf("Shell = %q, %v", got, err)
	}
	path := filepath.Join(t.TempDir(), "nombre con espacios.apk")
	mock(t, "Performing Streamed Install\r\nSuccess\r\n", "-t", "72", "install", "-R", path)
	if err := d.Install(path); err != nil {
		t.Fatal(err)
	}
	t.Setenv("BRIDGE_ANSWER", "Failure [Not Success]")
	if err := d.Install(path); err == nil {
		t.Fatal("aceptó una instalación fallida")
	}
	t.Setenv("BRIDGE_ANSWER", "Success")
	t.Setenv("BRIDGE_FAIL", "1")
	if err := d.Install(path); err == nil {
		t.Fatal("ignoró el código de error de adb")
	}
	mock(t, "", "-t", "72", "push", path, "/data/local/tmp/test.apk")
	if err := d.Push(path, "/data/local/tmp/test.apk"); err != nil {
		t.Fatal(err)
	}
	mock(t, "", "disconnect", host)
	d.Close()
	if _, err := d.Shell("orden"); err == nil {
		t.Fatal("aceptó una sesión cerrada")
	}
}

func TestTransportChanges(t *testing.T) {
	mock(t, "Success", "-t", "72", "shell", "orden")
	binary, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	d, err := Connect(binary, ip)
	if err != nil {
		t.Fatal(err)
	}
	t.Setenv("BRIDGE_LIST", strings.Replace(listing, "id:72", "id:73", 1))
	if _, err := d.Shell("orden"); err == nil {
		t.Fatal("operó tras un cambio de transporte")
	}
	t.Setenv("BRIDGE_LIST", listing)
	if _, err := d.Shell("orden"); err == nil {
		t.Fatal("reutilizó una sesión invalidada")
	}
}

func TestCheckClosed(t *testing.T) {
	refused := syscall.ECONNREFUSED
	if runtime.GOOS == "windows" {
		refused = syscall.Errno(10061)
	}
	for i, e := range []error{&net.OpError{Op: "dial", Err: refused}, context.DeadlineExceeded, syscall.EHOSTUNREACH, nil} {
		t.Run(strconv.Itoa(i), func(t *testing.T) {
			err := checkClosed(host, func(network, address string, timeout time.Duration) (net.Conn, error) {
				if network != "tcp4" || address != host || timeout <= 0 {
					t.Fatal("destino incorrecto")
				}
				if e != nil {
					return nil, e
				}
				a, b := net.Pipe()
				b.Close()
				return a, nil
			})
			if (err == nil) != (i == 0) {
				t.Errorf("cierre mal clasificado: %v", err)
			}
		})
	}
}
