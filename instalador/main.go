package main

import (
	"bufio"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"

	"mitvkit/instalador/bridge"
	"mitvkit/instalador/platform"
	"mitvkit/internal/version"
)

type console struct{ input *bufio.Scanner }

func (c console) read(label string) string {
	fmt.Print(label, "  ›  ")
	if !c.input.Scan() {
		return ""
	}
	return strings.TrimSpace(c.input.Text())
}
func (c console) yes(label string) bool {
	v := strings.ToLower(c.read(label + " [s/N]"))
	return v == "s" || v == "sí" || v == "si"
}
func display(o options, enabled string) {
	fmt.Println("\n  Lago en cuatro fases · reloj con segundos · salvapantallas 5 min · reposo 15 min")
	fmt.Println("  YouTube · Disney+ · HBO Max · Netflix · Prime Video · YouTube Music")
	fmt.Println("  Solo se muestran las apps instaladas. Se ajustan las animaciones a 0,5×.")
	if o.Name != "" {
		fmt.Println("  Nombre del Stick ·", o.Name)
	}
	fmt.Println("\nFunciones elegidas")
	if o.Keys {
		fmt.Println("  · Atajos del mando mediante accesibilidad. Se filtran pulsaciones.")
	}
	if o.Pairing {
		fmt.Println("  · Enfoque para la vinculación. El servicio puede leer ventanas de Ajustes. Tú confirmas.")
	}
	if o.Wifi {
		fmt.Println("  · Nombre del Wi-Fi con permiso de ubicación aproximada.")
	}
	if o.Weather {
		fmt.Println("  · Clima. ipwho.is recibe la IP pública y Open-Meteo las coordenadas aproximadas.")
	}
	if o.Prime {
		fmt.Println("  · Precompilar Prime Video si es compatible. Ocupa más espacio y la mejora puede ser pequeña.")
	}
	if o.Xiaomi {
		fmt.Println("  · Se suspenden las actualizaciones de firmware de Xiaomi hasta reactivarlas.")
	}
	if o.Talk {
		fmt.Println("  · Se inhabilita el lector de pantalla TalkBack.")
	}
	if o.MiCast {
		fmt.Println("  · Se inhabilita Mi Cast. Google Cast se conserva.")
	}
	fmt.Println("\nPaquetes que se desactivarán si están habilitados")
	n := 0
	for _, p := range packages {
		if o.selected(p.ID) && (enabled == "" || containsPkg(enabled, p.ID)) {
			fmt.Printf("  · %s  (%s)\n", p.Label, p.ID)
			n++
		}
	}
	fmt.Printf("Total previsto · %d paquetes. Las cuentas y los datos de streaming se conservan.\n", n)
	if o.Erase {
		fmt.Println("Se borrarán datos y caché de estos paquetes, incluida la disposición del Inicio original. Es irreversible.")
	}
}
func fullOptions(name string) options {
	return options{Name: name, Keys: true, Pairing: true, Wifi: true, Weather: true, Prime: true, Clean: true, MiCast: true, Talk: true, Xiaomi: true}
}
func (c console) preferences() (options, error) {
	var o options
	o.Name = c.read("Nombre del Stick, por ejemplo TV del salón. Intro conserva el actual")
	if o.Name != "" && !regexp.MustCompile("^[A-Za-z0-9ÁÉÍÓÚÜÑáéíóúüñ ._-]{1,40}$").MatchString(o.Name) {
		return o, errors.New("usa un nombre sencillo de hasta 40 caracteres")
	}
	fmt.Println("\n1   Solo Inicio con lago, reloj y salvapantallas")
	fmt.Println("2   Personalizar funciones, permisos y limpieza")
	fmt.Println("3   Perfil completo. Activa accesibilidad, clima por IP y nombre de red. Puede desactivar hasta 21 paquetes, entre ellos TalkBack, Mi Cast y el actualizador Xiaomi.")
	switch c.read("Elige un perfil. Podrás revisarlo antes de instalar") {
	case "1":
		return o, nil
	case "3":
		return fullOptions(o.Name), nil
	case "2":
	default:
		return o, errors.New("instalación cancelada antes de hacer cambios")
	}
	fmt.Println("\nLas opciones siguientes son independientes. Pulsa Intro para omitir cada cambio opcional.")
	o.Keys = c.yes("¿Activar los atajos del mando por accesibilidad? Permite filtrar teclas para abrir Biblioteca y Centro de control.")
	o.Pairing = c.yes("¿Enfocar Aceptar al vincular? Usa un servicio de accesibilidad que puede leer ventanas de Ajustes. Tú confirmas.")
	o.Wifi = c.yes("¿Mostrar el nombre del Wi-Fi? Requiere ubicación aproximada de Android.")
	o.Weather = c.yes("¿Clima por IP? ipwho.is verá tu IP pública y Open-Meteo recibirá coordenadas aproximadas.")
	o.Prime = c.yes("¿Precompilar Prime Video si es compatible? Ocupa más espacio y la mejora puede ser pequeña.")
	o.Clean = c.yes("¿Desactivar apps adicionales como PatchWall, recomendaciones y Play Juegos? Verás la lista antes de aplicar.")
	if o.Clean {
		o.MiCast = c.yes("¿Desactivar Mi Cast de Xiaomi? Google Cast se mantiene.")
		o.Talk = c.yes("¿Desactivar TalkBack? Conserva este lector de pantalla si alguien lo necesita.")
		o.Xiaomi = c.yes("¿Desactivar el actualizador de Xiaomi? Dejarás de recibir avisos de firmware hasta reactivarlo.")
	}
	return o, nil
}
func (c console) run() error {
	fmt.Println("\nMi TV Kit", version.Name, "  /   Xiaomi MiTV-AESP0 · Android TV 9 · PI.2055")
	fmt.Println(`1   Simular sin conexión
2   Instalar desde el Inicio de fábrica
3   Recuperar Android TV y los ajustes originales
4   Reactivar solo el actualizador Xiaomi
5   Diagnóstico de Stick o TV Box por ADB (solo lectura)
6   Comprobar, reactivar o actualizar Mi TV Kit
7   Migrar desde un Inicio compatible de CleanYourTV
8   Deshacer la migración y volver al Inicio de CleanYourTV
9   Configurar un teclado físico · Tres distribuciones con Ctrl + Espacio
0   Salir`)
	choice := c.read("Elige una opción")
	switch choice {
	case "1":
		fmt.Println("\nSimulación del perfil completo. No se conecta a la red y no aplica cambios.")
		display(fullOptions(""), "")
		fmt.Println("Al instalar o migrar puedes configurar el teclado. La opción 9 también funciona por separado.")
		fmt.Println("Elige la distribución inicial. Las tres quedan disponibles con Ctrl + Espacio.")
		showKeyboardLayouts(ctrlSpaceLayouts)
		fmt.Println("Puedes elegir el clima por IP, el nombre del Wi-Fi, los atajos y el enfoque de vinculación. El borrado de datos tiene una confirmación independiente.")
		return nil
	case "2", "3", "4", "5", "6", "7", "8", "9":
	case "", "0":
		return nil
	default:
		return errors.New("opción no reconocida")
	}
	fmt.Println("\nUsa una red de confianza. Activa la depuración USB, deja el Stick en Inicio y detén la reproducción.")
	if choice == "9" {
		fmt.Println("Conecta el teclado o pulsa Mayús para despertarlo. La herramienta temporal consulta las distribuciones y se retira al terminar. No se leen pulsaciones.")
	}
	fmt.Println("No desconectes el Stick. La conexión ADB de Android 9 no está cifrada. Apaga la depuración al terminar.")
	ip := c.read("IP del Stick en Ajustes → Información → Estado")
	if _, err := bridge.Host(ip); err != nil {
		return err
	}
	binary, err := platform.ADB(c.yes)
	if err != nil {
		return err
	}
	d, err := bridge.Connect(binary, ip)
	if err != nil {
		return err
	}
	defer d.Close()
	if choice == "5" {
		return diagnose(d)
	}
	s := run{tv: d, wait: time.Sleep}
	id := s.identify()
	if s.err != nil {
		return s.err
	}
	path, err := backupPath(id)
	if err != nil {
		return err
	}
	fmt.Println("Modelo y compilación compatibles en", ip)
	if choice == "9" {
		if err = c.keyboard(&s, id); err != nil {
			return err
		}
	} else if choice == "6" {
		if err = c.updateKit(&s, id, path, ip); err != nil {
			return err
		}
	} else if choice == "7" || choice == "8" {
		if err = c.changeHome(&s, id, path, ip, choice == "8"); err != nil {
			return err
		}
	} else if choice == "2" {
		enabled := s.preflight()
		if s.err != nil {
			return s.err
		}
		if _, e := os.Stat(path); !os.IsNotExist(e) {
			return errors.New("hay una copia pendiente. Revisa la opción 3 para recuperar Android TV")
		}
		previewKit(d, false)
		fmt.Println("Se instalará un Inicio con Bluetooth para consultar accesorios conectados y su batería, sin iniciar emparejamientos.")
		o, e := c.preferences()
		if e != nil {
			return e
		}
		capture := c.yes("¿Guardar antes y después una captura y 1 min de mediciones privadas en tu equipo? Pueden verse red, ciudad y cuentas.")
		store := containsPkg(enabled, remote) && containsPkg(enabled, "com.android.vending") && c.yes("¿Abrir al final la ficha de Android TV Remote Service para que puedas actualizarlo en Google Play?")
		display(o, enabled)
		if o.Clean {
			fmt.Println("\nOpcional e irreversible. Borrar quita preferencias y distribución del Inicio original, incluso si lo restauras.")
			o.Erase = c.read("Escribe BORRAR para eliminar datos y caché de los paquetes de la lista. Intro los conserva") == "BORRAR"
		}
		if o.Erase {
			fmt.Println("Borrado de datos y caché ACTIVADO.")
		} else {
			fmt.Println("Se conservarán datos y caché.")
		}
		if c.read("Escribe INSTALAR para aplicar en "+ip+" o pulsa Intro para salir") != "INSTALAR" {
			return nil
		}
		actual := s.preflight()
		if s.err != nil {
			return s.err
		}
		if actual != enabled {
			return errors.New("cambió el estado de las apps o de Inicio. Revisa el dispositivo")
		}
		folder := filepath.Join(filepath.Dir(path), "comparativa-"+time.Now().Format("20060102-150405"))
		if capture {
			fmt.Println("Midiendo el Inicio original. Espera un minuto sin tocar el mando.")
			if err = measure(d, folder, "antes"); err != nil {
				return fmt.Errorf("medición inicial fallida. No se instaló nada. %w", err)
			}
		}
		if s.identify() != id || s.err != nil {
			return errors.New("no se pudo verificar de nuevo el dispositivo")
		}
		if err = s.install(id, path, o, enabled); err != nil {
			return err
		}
		if capture {
			fmt.Println("Midiendo el nuevo Inicio. Espera un minuto sin tocar el mando.")
			if err = measure(d, folder, "despues"); err != nil {
				fmt.Println("Instalación completada. Faltan mediciones posteriores.", err)
			}
			fmt.Println("Carpeta privada de la comparación", folder)
		}
		showReport(d, id, path, enabled, false)
		c.offerKeyboard(&s, id)
		if store {
			_, err = d.Shell("am start -W -a android.intent.action.VIEW -d 'market://details?id=" + remote + "' -p com.android.vending")
			if err != nil {
				fmt.Println("Abre Android TV Remote Service en Google Play manualmente.")
			} else {
				fmt.Println("En Google Play elige Actualizar solo si está disponible.")
			}
		}
		fmt.Println("Comprueba con el mando la casita y, si activaste atajos, un toque y una pulsación larga en Aplicaciones.")
	} else {
		b, e := readBackup(path, id)
		if e != nil {
			return e
		}
		fmt.Println("Equipo que vas a recuperar ·", stickLabel(d))
		if choice == "3" && b.Update != nil {
			fmt.Println(recoveryScope(false))
			fmt.Println("Mi TV Kit quedará inhabilitado con sus datos. Revisa el salvapantallas después de volver.")
		} else if choice == "4" && b.Update != nil {
			return errors.New("la copia de actualización no indica quién desactivó el actualizador de Xiaomi. Se conserva su estado")
		} else if choice == "3" {
			fmt.Println("Se recuperan los paquetes y ajustes registrados. Los datos borrados no vuelven y Mi TV Kit queda inhabilitado.")
		} else {
			fmt.Println("Solo se reactivará el actualizador de Xiaomi si lo desactivó el asistente. Se conserva el Inicio actual.")
		}
		if c.read("Escribe RESTAURAR para continuar en "+ip+" o pulsa Intro para salir") != "RESTAURAR" {
			return nil
		}
		if err = s.restoreConfirmed(b, path, choice == "4"); err != nil {
			return err
		}
	}
	if c.yes("¿Apagar ahora las opciones de desarrollador y la depuración USB?") {
		if _, err = d.Shell("settings put global development_settings_enabled 0"); err != nil {
			fmt.Println("No se confirmó el cambio de opciones para desarrolladores.")
		}
		_, _ = d.Shell("settings put global adb_enabled 0")
		time.Sleep(5 * time.Second)
		if err = d.CheckClosed(); err != nil {
			return err
		}
		fmt.Println("Cierre de ADB confirmado.")
	} else {
		fmt.Println("Recuerda apagar la depuración USB en Ajustes.")
	}
	return nil
}
func (c console) changeHome(s *run, id, path, ip string, undo bool) error {
	if undo {
		m, err := readKitMigration(migrationPath(path), id)
		if err != nil {
			return fmt.Errorf("revisa la copia de migración en este computador. %w", err)
		}
		if m.Update != nil {
			fmt.Println(recoveryScope(true))
			fmt.Println("Se quitarán los atajos de Mi TV Kit. Se conserva el salvapantallas actual.")
		} else {
			fmt.Println("Se recuperará el Inicio personalizado anterior con sus atajos y salvapantallas.")
		}
		fmt.Println("Mi TV Kit quedará instalado. Las demás apps se conservan.")
		if c.read("Escribe REVERTIR para volver al Inicio anterior en "+ip) != "REVERTIR" {
			return nil
		}
		if err := s.undoMigration(id, path, &m); err != nil {
			return err
		}
		fmt.Println("Inicio anterior recuperado. Comprueba la casita y Aplicaciones con el mando.")
		return nil
	}
	reuse, err := s.reuseMigration(id, path)
	if err != nil {
		return err
	}
	enabled := s.cmd(basicList)
	if s.err != nil {
		return s.err
	}
	previewKit(s.tv, containsPkg(enabled, app))
	fmt.Println("Se conservará el Inicio anterior con sus datos. Para volver a él usa la opción 8 desde este computador. No se repetirá la limpieza.")
	fmt.Println("Mi TV Kit usará el lago y el orden predeterminado de las apps. La ciudad manual y otros ajustes privados del Inicio anterior no se copian.")
	fmt.Println("Se respetarán las funciones activas del Inicio anterior. El nombre del Wi-Fi usa ubicación aproximada. Los atajos filtran teclas y el enfoque de vinculación puede leer ventanas de Ajustes. Tú confirmas cada vinculación.")
	fmt.Println("El clima automático comparte la IP pública con ipwho.is y las coordenadas aproximadas con Open-Meteo.")
	var weather bool
	if reuse {
		if !c.yes("¿Reutilizar las preferencias de Mi TV Kit, incluido el clima si ya estaba activo?") {
			return nil
		}
		weather = true
	} else {
		weather = c.yes("¿Activar el clima por IP?")
	}
	if c.read("Escribe MIGRAR para cambiar el Inicio en "+ip) != "MIGRAR" {
		return nil
	}
	if err = s.migrate(id, path, weather, reuse); err != nil {
		return err
	}
	showReport(s.tv, id, path, enabled, true)
	fmt.Println("Mi TV Kit está en Inicio. Comprueba la casita, Aplicaciones y una pulsación larga de Aplicaciones si utilizas los atajos.")
	c.offerKeyboard(s, id)
	return nil
}

func main() {
	c := console{bufio.NewScanner(os.Stdin)}
	err := c.run()
	if err != nil {
		fmt.Println("\nNo se completó el proceso.", err, "\nSi activaste la depuración, apágala en Ajustes.")
	}
	c.read("Pulsa Intro para cerrar")
	if err != nil {
		os.Exit(1)
	}
}
