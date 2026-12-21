#!/usr/bin/env bash
# Headless Android emulator for routine checks, so agents don't need the shared phone.
#   scripts/emu.sh start   boot (creating the AVD on first use); prints the serial when ready
#   scripts/emu.sh stop    stop the emulator this script started (by its pid, never by name)
#   scripts/emu.sh status
# The AVD copies the S23 FE screen (1080x2340, 450 dpi), so layouts match in dp.
set -euo pipefail

SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
AVD=ticket
IMAGE="system-images;android-36.1;google_apis;x86_64"
SERIAL=emulator-5580
STATE=${XDG_STATE_HOME:-$HOME/.local/state}/ticket-emu
PIDFILE=$STATE/pid

booted() { [ "$("$SDK/platform-tools/adb" -s $SERIAL shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; }
running() { [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null; }

create_avd() {
  [ -d "$HOME/.android/avd/$AVD.avd" ] && return
  local java=${JAVA_HOME:-$(ls -d "$HOME"/.gradle/jdks/*21* 2>/dev/null | head -1)}
  [ -d "$SDK/system-images/android-36.1/google_apis/x86_64" ] || JAVA_HOME=$java "$SDK/cmdline-tools/latest/bin/sdkmanager" --install emulator "$IMAGE"
  echo no | JAVA_HOME=$java "$SDK/cmdline-tools/latest/bin/avdmanager" create avd -n $AVD -k "$IMAGE" -d pixel_7
  sed -i -e 's/^hw.lcd.density=.*/hw.lcd.density=450/' -e 's/^hw.lcd.height=.*/hw.lcd.height=2340/' \
         -e 's/^hw.lcd.width=.*/hw.lcd.width=1080/' -e 's/^hw.ramSize=.*/hw.ramSize=2560/' \
         "$HOME/.android/avd/$AVD.avd/config.ini"
}

case ${1:-status} in
  start)
    if running && booted; then echo $SERIAL; exit 0; fi
    create_avd
    mkdir -p "$STATE"
    # setsid: the emulator must outlive the shell that starts it.
    # swangle_indirect: software GPU that boots headless; swiftshader_indirect segfaults on this
    # image. -partition-size: the default 6 GB userdata needs more free disk than we have.
    setsid "$SDK/emulator/emulator" -avd $AVD -port 5580 -no-window -no-audio -no-boot-anim -no-snapshot-save \
      -gpu swangle_indirect -partition-size 2048 > "$STATE/emulator.log" 2>&1 < /dev/null &
    echo $! > "$PIDFILE"
    for _ in $(seq 100); do
      booted && { echo $SERIAL; exit 0; }
      running || { echo "emulator exited; see $STATE/emulator.log" >&2; exit 1; }
      sleep 3
    done
    echo "not booted after 300 s; see $STATE/emulator.log" >&2; exit 1 ;;
  stop)
    running && kill "$(cat "$PIDFILE")" && echo stopped
    rm -f "$PIDFILE" ;;
  status)
    if running && booted; then echo "running $SERIAL (pid $(cat "$PIDFILE"))"; else echo stopped; fi ;;
  *) echo "usage: $0 start|stop|status" >&2; exit 2 ;;
esac
