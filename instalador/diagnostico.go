package main

import (
	"fmt"
	"regexp"
	"strings"
)

// Conjunto cerrado de consultas de solo lectura. No se leen IP, cuentas, serie ni redes.
var checks = []entry{
	{"getprop ro.product.manufacturer", "Fabricante"},
	{"getprop ro.product.model", "Modelo"},
	{"getprop ro.build.version.release", "Android"},
	{"getprop ro.build.version.sdk", "SDK"},
	{"getprop ro.build.display.id", "Compilación"},
	{resolve, "Inicio predeterminado"},
}
var printable = regexp.MustCompile("[^[:alnum:] ._/()+:-]")

func diagnose(tv device) error {
	var values []string
	for _, c := range checks {
		v, err := tv.Shell(c.ID)
		if err != nil {
			return fmt.Errorf("no se pudo leer %s. %w", c.Label, err)
		}
		v = lastLine(strings.TrimSpace(v))
		if recoveryScreen(v) {
			return errRecovery
		}
		values = append(values, v)
		fmt.Println(c.Label, "·", printable.ReplaceAllString(v[:min(140, len(v))], "?"))
	}
	fmt.Println("La consulta terminó sin cambiar la configuración. Apaga la depuración si no la vas a usar.")
	if values[1] == "MiTV-AESP0" && values[3] == "28" && values[4] == "PI.2055 release-keys" {
		fmt.Println("El modelo y la compilación coinciden con el perfil compatible. El instalador verificará el estado del equipo por separado.")
	} else {
		fmt.Println("Este modelo solo admite diagnóstico. Para instalar se necesita un perfil específico para el modelo y la compilación.")
	}
	return nil
}
