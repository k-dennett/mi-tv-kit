// Package bridge dirige las órdenes del instalador a un único transporte ADB.
package bridge

import (
	"context"
	"errors"
	"fmt"
	"net"
	"net/netip"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"time"
)

// Device solo se utiliza durante una instalación secuencial. Si el transporte
// cambia, la sesión queda invalidada y el instalador debe identificar el Stick otra vez.
type Device struct {
	binary string
	host   string
	id     string
}

func Host(ip string) (string, error) {
	addr, err := netip.ParseAddr(ip)
	if err != nil || !addr.Is4() || !addr.IsPrivate() {
		return "", errors.New("escribe la dirección IPv4 privada del Stick sin añadir el puerto")
	}
	return net.JoinHostPort(addr.String(), "5555"), nil
}

// run nunca pasa por el intérprete de comandos del equipo. El diagnóstico de
// adb puede incluir datos privados que no deben acabar en el informe.
func (d *Device) run(ctx context.Context, args ...string) (string, error) {
	cmd := exec.CommandContext(ctx, d.binary, args...)
	cmd.WaitDelay = 2 * time.Second
	cmd.Env = []string{}
	for _, entry := range os.Environ() {
		key, _, _ := strings.Cut(entry, "=")
		switch strings.ToUpper(key) {
		case "ADB_SERVER_SOCKET", "ANDROID_ADB_SERVER_ADDRESS", "ANDROID_ADB_SERVER_PORT", "ANDROID_SERIAL", "ADB_TRACE":
			continue
		}
		cmd.Env = append(cmd.Env, entry)
	}
	raw, err := cmd.Output()
	if ctx.Err() != nil {
		return "", errors.New("ADB tardó demasiado en responder. Comprueba la conexión y el estado del Stick")
	}
	if err != nil {
		var exit *exec.ExitError
		if !errors.As(err, &exit) {
			return "", errors.New("no se pudo ejecutar ADB. Revisa la instalación de Android Platform Tools")
		}
		err = fmt.Errorf("ADB devolvió el código %d", exit.ExitCode())
	}
	return strings.Trim(strings.ReplaceAll(string(raw), "\r", ""), "\n"), err
}

// transport devuelve una cadena vacía mientras falta autorización. La salida
// de devices puede incluir varios teléfonos o televisores en la misma red.
func transport(list, host string) (string, error) {
	found := false
	id := ""
	for _, line := range strings.Split(list, "\n") {
		fields := strings.Fields(line)
		if len(fields) == 0 || fields[0] != host {
			continue
		}
		if found || len(fields) < 2 {
			return "", errors.New("la identificación del Stick en ADB es ambigua")
		}
		found = true
		if fields[1] != "device" {
			continue
		}
		for _, field := range fields[2:] {
			value, ok := strings.CutPrefix(field, "transport_id:")
			if !ok {
				continue
			}
			n, err := strconv.ParseUint(value, 10, 64)
			if id != "" || err != nil || n == 0 || strconv.FormatUint(n, 10) != value {
				return "", errors.New("ADB informó de un transporte no válido")
			}
			id = value
		}
		if id == "" {
			return "", errors.New("ADB no identificó el transporte. Actualiza Android Platform Tools")
		}
	}
	return id, nil
}

func (d *Device) current(ctx context.Context) (string, error) {
	list, err := d.run(ctx, "devices", "-l")
	if err != nil {
		return "", err
	}
	return transport(list, d.host)
}

func Connect(binary, ip string) (*Device, error) {
	host, err := Host(ip)
	if err != nil {
		return nil, err
	}
	d := &Device{binary: binary, host: host}
	ctx, cancel := context.WithTimeout(context.Background(), 65*time.Second)
	defer cancel()
	fmt.Println("Acepta la solicitud de depuración en la TV si corresponde a este equipo. Esperando autorización…")
	// Durante la primera autorización, connect puede fallar incluso si ya
	// apareció la solicitud en la TV. Solo devices -l confirma el acceso.
	out, connectErr := d.run(ctx, "connect", host)
	for ctx.Err() == nil {
		id, err := d.current(ctx)
		if err != nil {
			return nil, err
		}
		if id != "" {
			d.id = id
			return d, nil
		}
		if strings.Contains(out, "failed to connect") || strings.Contains(out, "cannot connect") {
			return nil, errors.New("no se pudo conectar. Revisa la dirección, la red y la depuración USB del Stick")
		}
		select {
		case <-ctx.Done():
		case <-time.After(time.Second):
		}
	}
	if connectErr != nil {
		return nil, fmt.Errorf("no se pudo conectar al Stick. %w", connectErr)
	}
	return nil, errors.New("el Stick no autorizó la conexión a tiempo. Revisa el aviso en la TV y vuelve a intentarlo")
}

func (d *Device) target(args ...string) (string, error) {
	if d.id == "" {
		return "", errors.New("la sesión ADB está cerrada")
	}
	check, done := context.WithTimeout(context.Background(), 10*time.Second)
	id, err := d.current(check)
	done()
	if err != nil || id != d.id {
		d.id = ""
		return "", errors.New("se perdió la conexión o cambió el transporte ADB. Vuelve a identificar el Stick")
	}
	// Si la conexión cambia tras la comprobación, -t evita que la orden
	// termine en otro dispositivo que haya recibido la misma dirección.
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Minute)
	defer cancel()
	return d.run(ctx, append([]string{"-t", d.id}, args...)...)
}

func (d *Device) Shell(cmd string) (string, error) {
	return d.target("shell", cmd)
}

func (d *Device) Install(apk string) error {
	path, err := filepath.Abs(apk)
	if err != nil {
		return err
	}
	// En Android 9, -R impide sustituir una instalación preexistente.
	out, err := d.target("install", "-R", path)
	if err != nil {
		return fmt.Errorf("el Stick rechazó la instalación nueva del APK. %w", err)
	}
	lines := strings.Split(strings.TrimSpace(out), "\n")
	if strings.TrimSpace(lines[len(lines)-1]) != "Success" {
		return errors.New("Android no confirmó la instalación del APK")
	}
	return nil
}

// Update reserva el reemplazo para versiones más recientes. Android comprueba
// la firma y conserva los datos de la app. Nunca se fuerza un descenso de versión.
func (d *Device) Update(apk string) error {
	path, err := filepath.Abs(apk)
	if err != nil {
		return err
	}
	out, err := d.target("install", "-r", path)
	if err != nil {
		return fmt.Errorf("Android no confirmó la actualización. %w", err)
	}
	lines := strings.Split(strings.TrimSpace(out), "\n")
	if strings.TrimSpace(lines[len(lines)-1]) != "Success" {
		return errors.New("Android no confirmó la actualización")
	}
	return nil
}

func (d *Device) Push(local, remote string) error {
	if !strings.HasPrefix(remote, "/") || strings.ContainsAny(remote, "\r\n\x00") {
		return errors.New("la ruta de destino en el Stick no es válida")
	}
	path, err := filepath.Abs(local)
	if err != nil {
		return err
	}
	_, err = d.target("push", path, remote)
	return err
}

// Close termina solo el transporte de este Stick en el servidor ADB local.
func (d *Device) Close() {
	if d.id == "" {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
	defer cancel()
	if id, err := d.current(ctx); err == nil && id == d.id {
		_, _ = d.run(ctx, "disconnect", d.host)
	}
	d.id = ""
}

// CheckClosed exige un rechazo TCP explícito. Un timeout también podría
// indicar que la TV está apagada o perdió la conexión Wi-Fi.
func (d *Device) CheckClosed() error {
	return checkClosed(d.host, net.DialTimeout)
}

func checkClosed(host string, dial func(string, string, time.Duration) (net.Conn, error)) error {
	conn, err := dial("tcp4", host, 5*time.Second)
	if err == nil {
		_ = conn.Close()
		return errors.New("el puerto 5555 sigue abierto. Apaga la depuración USB en el Stick")
	}
	refused := syscall.ECONNREFUSED
	if runtime.GOOS == "windows" {
		refused = syscall.Errno(10061) // WSAECONNREFUSED
	}
	if errors.Is(err, refused) {
		return nil
	}
	return errors.New("no se pudo confirmar el cierre del puerto 5555. Comprueba que el Stick sigue encendido y en la misma red")
}
