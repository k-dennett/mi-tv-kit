// Package version identifies the Android build shipped with the installer.
package version

import (
	"fmt"
	"strings"
)

const (
	Code int    = 2
	Name string = "0.2.0-rc1"
)

// MatchAPK accepts aapt dump badging from the optimized build for this release.
func MatchAPK(badging string) bool {
	prefix := fmt.Sprintf("package: name='app.mitvkit.home' versionCode='%d' versionName='%s'", Code, Name)
	line, _, _ := strings.Cut(badging, "\n")
	line = strings.TrimSpace(line)
	return (line == prefix || strings.HasPrefix(line, prefix+" ")) && !strings.Contains(badging, "application-debuggable")
}
