#!/system/bin/sh
# Ejecutar desde medir_go.py. Solo un destino explícito con Inicio visible.
set -o pipefail
case "$equipment" in
  go) name="TV Stick Go" ;;
  home) name="TV Stick Home" ;;
  pruebas) name="TV Stick Pruebas" ;;
  *) exit 11 ;;
esac
[ "$(settings get global device_name)" = "$name" ] &&
  [ "$(getprop ro.product.model)" = MiTV-AESP0 ] &&
  [ "$(getprop ro.build.display.id)" = "PI.2055 release-keys" ] &&
  [ "$(getprop ro.build.version.sdk)" = 28 ] &&
  [ "$(am get-current-user)" = 0 ] || exit 11
indices() {
  idx=$1
  while [ "$idx" -le "$2" ]; do echo "$idx"; idx=$((idx + 1)); done
}
safe_media() {
  media=$(dumpsys media_session | grep -Ei 'media sessions? service|sessions stack|sessions:|state=PlaybackState|timeout|denial') || exit 12
  echo "$media" | grep -Eiq "media sessions? service|sessions stack|sessions:" || exit 12
  if echo "$media" | grep -Eiq "timeout|denial|state=PlaybackState.*state=(3|4|5|6|8|9|10|11)([^0-9]|$)"; then exit 13; fi
  # El awk de Android TV 9 puede fallar al procesar la salida de dumpsys audio.
  audio=$(dumpsys audio) || exit 12
  case "$audio" in
    *"Permission Denial"*|*"DUMP TIMEOUT"*) exit 12 ;;
    *[![:space:]]*) ;;
    *) exit 12 ;;
  esac
  printf '%s\n' "$audio" | grep -E 'state:started.*USAGE_MEDIA|USAGE_MEDIA.*state:started' >/dev/null
  case "$?" in 0) exit 14 ;; 1) ;; *) exit 12 ;; esac
  unset audio
}
safe() {
  safe_media
  dumpsys power | grep 'mWakefulness=Awake' >/dev/null || exit 15
}
app=app.mitvkit.home
where() { dumpsys window windows | grep mCurrentFocus | sed -n '1p'; }
at_home() { where | grep 'app.mitvkit.home/com.gathin.tvhome.MainActivity' >/dev/null || exit 16; }
stats() {
  [ "$(pidof $app)" = "$pid" ] || exit 25
  cat /proc/uptime
  head -1 /proc/stat
  grep -E '^(MemAvailable|SwapTotal|SwapFree):' /proc/meminfo
  cut -d" " -f14,15 "/proc/$pid/stat" || exit 25
  dumpsys meminfo $app | grep -E '^ *TOTAL +[0-9]|TOTAL:|Views:|AppContexts:|Java Heap:|Native Heap:|System:|[.]apk mmap'
}
frames() { dumpsys gfxinfo $app | grep -Ei 'frames rendered:|janky frames:|percentile:|Frame deadline missed:|Slow UI thread|Slow bitmap|bytes,.*MB'; }
safe

at_home
[ "$(settings get secure screensaver_enabled)" = 1 ] &&
  [ "$(settings get secure screensaver_components)" = "$app/com.gathin.tvhome.ClockDream" ] || exit 41
[ "$(settings get secure accessibility_enabled)" = 1 ] || exit 21
case ":$(settings get secure enabled_accessibility_services):" in
  *":$app/com.gathin.tvhome.HomeKeyService:"*) ;;
  *) exit 21 ;;
esac
version=$(dumpsys package $app | sed -n 's/^ *versionName=//p')
[ "$version" = "$expected" ] || exit 20
pid=$(pidof $app) || exit 25
case "$pid" in ''|*[!0-9]*) exit 25 ;; esac
start=$(cut -d' ' -f1 /proc/uptime) || exit 24
echo "VERSION $version"
echo "RUN $equipment $mode $start"
if [ -n "$boot" ]; then
  # El awk de Android TV 9 falla al negar directamente la expresión de salida.
  awk -v t="$start" -v b="$boot" 'BEGIN {if (t+0 < b-30 || t+0 > b+30) exit 1}' || exit 24
fi
input keyevent 3 || exit 18
sleep 5
at_home
dumpsys gfxinfo $app reset >/dev/null
for i in $(indices 0 "$idle_last"); do
  echo "IDLE $i"; stats
  if [ "$i" != "$idle_last" ]; then sleep 5; fi
done
frames
safe
at_home
dumpsys gfxinfo $app reset >/dev/null
echo NAV_START; cat /proc/uptime
for n in $(indices 1 "$rounds"); do
  at_home
  for k in 22 22 22 22 22 21 21 21 21 21; do input keyevent "$k" || exit 18; done
done
sleep 1; at_home; frames; stats
echo NAV_END

# El mando virtual solo vive mientras hid lee la tubería. No se instala nada.
exec 3>&1
begin_remote() {
  if [ "$1" = arrows ]; then
    echo '{"id":1,"command":"register","name":"Mi TV Kit Prueba","vid":10007,"pid":12985,"descriptor":[5,12,9,1,161,1,21,0,37,1,5,7,9,79,9,80,117,1,149,2,129,2,117,6,149,1,129,3,192]}'
  else
    echo '{"id":1,"command":"register","name":"Mi TV Kit Prueba","vid":10007,"pid":12985,"descriptor":[5,12,9,1,161,1,21,0,37,1,10,162,1,10,36,2,117,1,149,2,129,2,117,6,149,1,129,3,192]}'
  fi
  sleep 2
  dumpsys input | grep "Mi TV Kit Prueba" >/dev/null || exit 28
}
down() { echo '{"id":1,"command":"report","report":[1]}'; }
backpress() { echo '{"id":1,"command":"report","report":[2]}'; }
up() { echo '{"id":1,"command":"report","report":[0]}'; }
clockms() { dumpsys power | grep 'mLastUserActivityTime=' | sed -n '1p'; }

# Los paneles integrados comparten la actividad de Inicio. Verificar también
# el propietario antes de medir una ventana cuyo título no incluye el paquete.
panel_target() {
  current=$(where) || exit 23
  case "$1:$current" in
    LIB:*' PopupWindow:'*) target='PopupWindow:'; host='(MainActivity|LibraryPanelActivity)' ;;
    CTRL:*' app.mitvkit.home/com.gathin.tvhome.QuickSettingsActivity}') target='QuickSettingsActivity'; return 0 ;;
    CTRL:*' Centro de control}') target='Centro de control'; host='MainActivity' ;;
    *) exit 23 ;;
  esac
  dumpsys activity activities | grep mResumedActivity | grep -E "app[.]mitvkit[.]home/com[.]gathin[.]tvhome[.]$host( |})" >/dev/null || exit 22
}

at_home
{
  begin_remote
  sleep 1
  for n in $(indices 0 "$pairs"); do
    safe; at_home
    if [ "$n" = 1 ]; then
      echo BEFORE >&3; stats >&3
      dumpsys gfxinfo $app reset >/dev/null
    fi
    for p in LIB CTRL; do
      if [ "$n" != 0 ]; then echo "$p $n" >&3; fi
      at_home
      if [ "$p" = "LIB" ]; then
          down; sleep 0.09; cat /proc/uptime >&3; up
          sleep 1.5
      else
          cat /proc/uptime >&3; down; sleep 0.85; up
          sleep 1.0
      fi
      panel_target "$p"
      if [ "$n" != 0 ]; then
        dumpsys gfxinfo $app framestats | awk -v target="$target" '/^Uptime:/ {print $0} /visibility=/ {keep = index($0,target)>0} keep && /^[0-9]+,/ {print $0; keep=0}' >&3
        stats >&3
      fi
      backpress; sleep 0.08; up; sleep 0.62
      at_home
    done
    if [ "$n" != 0 ]; then echo "CLOSED $n" >&3; stats >&3; fi
  done
  frames >&3
  echo "CYCLES_OK" >&3
} | hid - || exit 29
sleep 12; at_home; safe; echo "REST12"; stats
if [ "$rest60" = 1 ]; then
  sleep 48; at_home; safe; echo "REST60"; stats
fi

at_home
{
  begin_remote arrows; at_home
  dumpsys gfxinfo $app reset >/dev/null
  echo "FAST" >&3; cat /proc/uptime >&3
  for n in $(indices 1 "$rounds"); do
    for k in 1 2 3 4 5; do down; sleep 0.055; up; sleep 0.10; done
    for k in 1 2 3 4 5; do backpress; sleep 0.055; up; sleep 0.10; done
  done
  sleep 0.45; at_home; cat /proc/uptime >&3; frames >&3
} | hid - || exit 30
sleep 1
at_home; safe
am start -W -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -p com.android.vending | grep -E '^(Status:|TotalTime:|Activity:|Error:)'
sleep 5
where | grep 'com.android.vending/' >/dev/null || exit 31
safe
dumpsys gfxinfo $app reset >/dev/null
for n in $(indices 0 "$bg_last"); do
 echo "BG $n"; stats
 if [ "$n" != "$bg_last" ]; then sleep 5; fi
done
frames
safe; where | grep 'com.android.vending/' >/dev/null || exit 32
echo RETURN
input keyevent 3 || exit 18
sleep 1.5; at_home; clockms
dumpsys gfxinfo $app framestats | awk '/^Uptime:/ {print $0} /visibility=/ {keep = index($0,"MainActivity")>0} keep && /^[0-9]+,/ {print $0; keep=0}'
frames; stats

safe; at_home
[ "$(settings get secure screensaver_components)" = "app.mitvkit.home/com.gathin.tvhome.ClockDream" ] || exit 41
am start -a android.intent.action.MAIN -n com.android.systemui/.Somnambulator
sleep 4
dreaming() { dumpsys dreams | grep 'mCurrentDreamName=' | grep 'app.mitvkit.home/com.gathin.tvhome.ClockDream' >/dev/null || exit 42; }
dreaming
surface=$(dumpsys SurfaceFlinger --list | grep -E '^[^ ]*:dream#[0-9]+$' | tail -1)
[ -n "$surface" ] || exit 43
dumpsys gfxinfo $app reset >/dev/null
for n in $(indices 0 "$clock_last"); do
  dreaming
  echo "CLOCK $n"; stats
  echo SF
  dumpsys SurfaceFlinger --latency "$surface" | grep -E '^[0-9]'
  echo END_SF
  # Solo la ventana del reloj. El historial circular tiene 120 fotogramas.
  dumpsys gfxinfo $app framestats | awk -F, '/visibility=/ {clock = index(tolower($0),"dream")>0}
      clock && /^[0-9]+,/ {print "FRAME",$2,$14}'
  if [ "$n" != "$clock_last" ]; then sleep 30; fi
done
dreaming; frames
echo "END_CLOCK"
safe_media
dreaming
input keyevent 4 || exit 18
sleep 2
at_home
stats
echo FIN
