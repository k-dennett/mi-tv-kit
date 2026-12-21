package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"regexp"
	"runtime"
	"slices"
	"strings"
	"testing"
)

// Este doble solo entiende las consultas declaradas en cada prueba.
type perfilShell func(string) (string, error)

func (f perfilShell) Shell(cmd string) (string, error) { return f(cmd) }
func (perfilShell) Push(string, string) error          { panic("envío inesperado") }
func (perfilShell) Install(string) error               { panic("instalación inesperada") }

func perfilRun(t *testing.T, answers map[string]string) *run {
	t.Helper()
	return &run{tv: perfilShell(func(cmd string) (string, error) {
		v, ok := answers[cmd]
		if !ok {
			t.Fatalf("orden inesperada %q", cmd)
		}
		return v + "\r\n", nil
	})}
}

func TestPerfilEquipo(t *testing.T) {
	const props = "getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.build.display.id; getprop ro.serialno"
	const valid = "MiTV-AESP0\r\n28\r\nPI.2055 release-keys\r\nTEST-0001"
	probe := func(info, user, users, boot string) (string, error) {
		if users == "1" {
			users = "Users:\n UserInfo{0:Owner:13} running\nusers-ok"
		}
		if users == "2" {
			users = "Users:\n UserInfo{0:Owner:13} running\n UserInfo{10:Extra:23}\nusers-ok"
		}
		s := perfilRun(t, map[string]string{
			props: info, "am get-current-user": user,
			"pm list users && echo users-ok": users, "getprop sys.boot_completed": boot,
		})
		id := s.identify()
		return id, s.err
	}
	id, err := probe(valid, "0", "1", "1")
	if err != nil || !regexp.MustCompile("^[0-9a-f]{64}$").MatchString(id) {
		t.Fatalf("rechazó el modelo compatible: %v", err)
	}
	other, err := probe(strings.Replace(valid, "0001", "0002", 1), "0", "1", "1")
	if err != nil || other == id {
		t.Fatal("no distinguió dos Stick de la misma versión")
	}
	for _, change := range [][2]string{
		{"AESP0", "AETP0"}, {"28", "29"}, {"PI.2055", "PI.2054"}, {"release-keys", "test-keys"},
		{"TEST-0001", ""}, {"TEST-0001", "000000"}, {"TEST-0001", "unknown"}, {"TEST-0001", "NULL"},
		{"TEST-0001", "abc/def"}, {"TEST-0001", "otra\nlínea"},
	} {
		if _, err := probe(strings.Replace(valid, change[0], change[1], 1), "0", "1", "1"); err == nil {
			t.Errorf("aceptó la sustitución %q por %q", change[0], change[1])
		}
	}
	for _, tc := range [][3]string{{"1", "1", "1"}, {"0", "2", "1"}, {"0", "1", "0"}, {"0", "UserInfo{0:Owner:13}", "1"}, {"0", "users-ok", "1"}} {
		if _, err := probe(valid, tc[0], tc[1], tc[2]); err == nil {
			t.Errorf("aceptó usuario, recuento y arranque %v", tc)
		}
	}
}

func TestPerfilReposo(t *testing.T) {
	const sessions = "MEDIA SESSION SERVICE\nSessions Stack - have 1 sessions:\nstate=PlaybackState {state="
	probe := func(media, audio, power string) error {
		s := perfilRun(t, map[string]string{
			"dumpsys media_session | grep -Ei 'media sessions? service|sessions stack|sessions:|state=PlaybackState|timeout|denial'": media,
			"dumpsys audio | grep 'state:started' | grep 'USAGE_MEDIA' | head -1":                                                    audio,
			"dumpsys power | grep mWakefulness= | head -1":                                                                           "mWakefulness=" + power,
		})
		s.idle()
		return s.err
	}
	for _, state := range []int{0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 11} {
		err := probe(fmt.Sprintf("%s%d, position=0}", sessions, state), "", "Awake")
		if (state <= 2) != (err == nil) {
			t.Errorf("estado de reproducción %d, error %v", state, err)
		}
	}
	const idle = "Media sessions service"
	for _, tc := range [][3]string{
		{"", "", "Awake"}, {idle + "\nDUMP TIMEOUT", "", "Awake"}, {idle + "\nPermission Denial", "", "Awake"},
		{idle, "state:started USAGE_MEDIA", "Awake"}, {idle, "", "Dreaming"}, {idle, "", "Asleep"},
	} {
		if err := probe(tc[0], tc[1], tc[2]); err == nil {
			t.Errorf("aceptó estado ocupado o incierto %v", tc)
		}
	}
}

func TestPerfilPrimeraFallaDetieneOrdenes(t *testing.T) {
	failure := errors.New("ADB desconectado")
	n := 0
	s := run{tv: perfilShell(func(string) (string, error) { n++; return "", failure })}
	s.idle()
	s.set("global device_name", "Prueba")
	if n != 1 || !errors.Is(s.err, failure) {
		t.Errorf("órdenes %d, error %v", n, s.err)
	}
}

func TestPerfilInicio(t *testing.T) {
	for _, tc := range []struct {
		resolved, focused string
		valid             bool
	}{
		{home, home, true},
		{stock, home, false},
		{home, stock, false},
		{home, home + "Extra", false},
		{"android/.ResolverActivity", home, false},
	} {
		s := perfilRun(t, map[string]string{
			resolve: "priority=0\n" + tc.resolved,
			focus:   "mResumedActivity: ActivityRecord{abc u0 " + tc.focused + " t1}",
		})
		s.checkHome(home)
		if tc.valid != (s.err == nil) {
			t.Errorf("resolución %q, primer plano %q, error %v", tc.resolved, tc.focused, s.err)
		}
	}
	if containsPkg("package:"+original+".extra", original) {
		t.Fatal("confundió dos paquetes con prefijo común")
	}
}

func TestPerfilPreservaOtrosServicios(t *testing.T) {
	const a, b = "org.example/.Reader", "org.example/.Reader2"
	withOurs := strings.Join([]string{a, homeKey, pairing, b}, ":")
	if assistWithoutOurApps(withOurs) != a+":"+b || assistWithoutOurApps("null") != "" {
		t.Fatal("el filtrado de atajos alteró servicios ajenos")
	}
}

func TestPerfilSeleccion(t *testing.T) {
	for _, tc := range []struct {
		opts  options
		count int
	}{
		{options{}, 1},
		{options{Erase: true, Talk: true, MiCast: true, Xiaomi: true}, 1},
		{options{Clean: true}, 18},
		{options{Clean: true, Talk: true}, 19},
		{options{Clean: true, Xiaomi: true}, 19},
		{options{Clean: true, MiCast: true}, 19},
		{options{Clean: true, MiCast: true, Talk: true, Xiaomi: true}, 21},
	} {
		o := tc.opts
		n := 0
		for _, p := range packages {
			if o.selected(p.ID) {
				n++
			}
		}
		if n != tc.count || !o.selected(original) || o.selected(updater) != (o.Clean && o.Xiaomi) ||
			o.selected(cast) != (o.Clean && o.MiCast) || o.selected(talk) != (o.Clean && o.Talk) {
			t.Errorf("selección incorrecta para %+v, total %d", o, n)
		}
		for _, other := range []string{app, remote, prime, "com.google.android.apps.mediashell", "android", ""} {
			if o.selected(other) {
				t.Errorf("aceptó %q fuera de la lista", other)
			}
		}
	}
}

func TestPerfilCoincideConLaGuia(t *testing.T) {
	guia, err := os.ReadFile(filepath.Join("..", "documentacion", "paquetes.md"))
	if err != nil {
		t.Fatal(err)
	}
	// Revisar también qué paquetes se desactivan juntos en el perfil personalizado.
	grupos := map[string]options{
		"Todos los perfiles":                    {},
		"Limpieza adicional":                    {Clean: true},
		"Elección individual o perfil completo": fullOptions(""),
	}
	vistos := map[string]bool{}
	for _, line := range strings.Split(string(guia), "\n") {
		cols := strings.Split(line, "|")
		if len(cols) != 5 {
			continue
		}
		grupo := strings.TrimSpace(cols[1])
		perfil, ok := grupos[grupo]
		if !ok {
			continue
		}
		id := strings.Trim(strings.TrimSpace(cols[3]), "`")
		if vistos[id] || !perfil.selected(id) ||
			(options{}).selected(id) != (grupo == "Todos los perfiles") ||
			(options{Clean: true}).selected(id) != (grupo != "Elección individual o perfil completo") {
			t.Errorf("revisa el grupo o el paquete de la guía: %s", line)
		}
		vistos[id] = true
	}
	if len(vistos) != 21 || len(packages) != 21 || packages[0].ID != original {
		t.Fatal("la guía y el perfil deben incluir 21 paquetes, con el Inicio original en primer lugar del perfil")
	}
}

func TestPerfilComillas(t *testing.T) {
	const name = "TV d'été \"azul\" & $HOME"
	const literal = "'TV d'\"'\"'été \"azul\" & $HOME'"
	const key = "global device_name"
	s := perfilRun(t, map[string]string{"settings put " + key + " " + literal: "", "settings get " + key: name})
	s.set(key, name)
	if s.err != nil {
		t.Fatal(s.err)
	}
	if quote("") != "''" {
		t.Fatal("perdió el argumento vacío")
	}
	if !slices.Contains((options{Name: name}).settings(), entry{key, name}) || len((options{}).settings()) != len(preset) {
		t.Fatal("el nombre personalizado modificó el perfil base")
	}
}

func TestPerfilCopia(t *testing.T) {
	dir := t.TempDir()
	for _, env := range []string{"HOME", "XDG_CONFIG_HOME", "AppData"} {
		t.Setenv(env, dir)
	}
	id := strings.Repeat("a1", 32)
	for _, invalid := range []string{"", id[1:], strings.Repeat("x", 64), "../" + id[3:]} {
		if _, err := backupPath(invalid); err == nil {
			t.Errorf("ruta para identidad inválida %q", invalid)
		}
	}
	path, err := backupPath(id)
	if err != nil {
		t.Fatal(err)
	}
	rel, err := filepath.Rel(dir, path)
	if err != nil || !filepath.IsLocal(rel) {
		t.Fatal("la copia quedó fuera del directorio temporal")
	}
	mustReject := func(who string) {
		t.Helper()
		if _, err := readBackup(path, who); err == nil {
			t.Fatal("se aceptó una copia inválida")
		}
	}
	mustReject(id)
	b := &backup{ID: id, Before: map[string]string{"global device_name": "TV d'été \"azul\""},
		Applied: map[string]string{"global device_name": "Prueba"}, Packages: map[string]string{original: "0", cast: "1"},
		OriginalServices: "org.example/.Reader", OriginalAccessibility: "1", ChangedAccess: true, Installed: true}
	for _, complete := range []bool{false, true} {
		b.Complete = complete
		if err := save(path, b); err != nil {
			t.Fatal(err)
		}
		got, err := readBackup(path, id)
		if err != nil || !reflect.DeepEqual(got, b) {
			t.Fatalf("falló recuperación de la copia: %v", err)
		}
	}
	if info, err := os.Stat(path); err != nil || (runtime.GOOS != "windows" && info.Mode().Perm()&0077 != 0) {
		t.Fatal("copia sin protección local")
	}
	mustReject(strings.Repeat("b2", 32))
	for _, mutate := range []func(*backup){
		func(v *backup) { v.Before = nil }, func(v *backup) { v.Applied = nil }, func(v *backup) { v.Packages = nil },
		func(v *backup) { v.Before["global 'ajuste'"] = "1" }, func(v *backup) { v.Applied["global adb_enabled"] = "1" },
		func(v *backup) { v.Before["global device_name"] = "x\ny" }, func(v *backup) { v.Applied["global device_name"] = "x\x00y" },
		func(v *backup) { v.Packages["com.android.systemui"] = "1" }, func(v *backup) { v.Packages[original] = "2" },
	} {
		data, err := json.Marshal(b)
		if err != nil {
			t.Fatal(err)
		}
		var bad backup
		if err := json.Unmarshal(data, &bad); err != nil {
			t.Fatal(err)
		}
		mutate(&bad)
		data, err = json.Marshal(bad)
		if err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, data, 0600); err != nil {
			t.Fatal(err)
		}
		mustReject(id)
	}
	if err := os.WriteFile(path, []byte("{"), 0600); err != nil {
		t.Fatal(err)
	}
	mustReject(id)
}
