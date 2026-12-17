package version

import (
	"fmt"
	"os"
	"strings"
	"testing"
)

func TestBuildAgreement(t *testing.T) {
	gradle, err := os.ReadFile("../../launcher/app/build.gradle")
	if err != nil {
		t.Fatal(err)
	}
	for _, want := range []string{fmt.Sprintf("versionCode %d", Code), "versionName '" + Name + "'", "applicationId 'app.mitvkit.home'"} {
		if !strings.Contains(string(gradle), " "+want+"\n") {
			t.Fatal("revisar versión de Gradle", want)
		}
	}
	good := fmt.Sprintf("package: name='app.mitvkit.home' versionCode='%d' versionName='%s' compileSdkVersion='34'\r\n", Code, Name)
	if !MatchAPK(good) {
		t.Fatal("APK válido rechazado")
	}
	for _, bad := range []string{"", good + "application-debuggable", strings.Replace(good, Name, "otra", 1), strings.Replace(good, "versionCode='", "versionCode='1", 1), strings.Replace(good, "app.mitvkit.home", "com.gathin.tvhome", 1)} {
		if MatchAPK(bad) {
			t.Fatal("APK ajeno o de otra versión aceptado")
		}
	}
}
