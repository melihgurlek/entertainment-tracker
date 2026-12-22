# Helpers for the verify agent. Source in every Bash call: env does not persist between calls.
P=com.melihgurlek.ticket.verify
export PATH="$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools"
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5580}
EVF="${TMPDIR:-/tmp}/ticket-verify/CURRENT"; [ -f "$EVF" ] && EV=$(cat "$EVF")
new_ev(){ EV="${TMPDIR:-/tmp}/ticket-verify/$(date +%Y%m%d-%H%M%S)"; mkdir -p "$EV"; echo "$EV" > "$EVF"; echo "$EV"; }
ui(){ adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml; }
# Everything on screen, one per line: texts and spoken labels.
texts(){ ui | python3 -I -c 'import sys,re,html
seen=[]
for m in re.findall(r" (?:text|content-desc)=\"([^\"]+)\"",sys.stdin.read()):
    m=html.unescape(m).replace("\n"," / ")
    if m not in seen: seen.append(m)
print("\n".join(seen))'; }
shot(){ adb exec-out screencap -p > "$EV/$1.png"; echo "$EV/$1.png"; }
# at NAME: centre of the node whose text or label is NAME, or else starts with NAME.
at(){ ui > "$EV/ui.xml"; python3 -I - "$1" "$EV/ui.xml" <<'PY'
import sys,re,html
N=[html.unescape(n) for n in re.findall(r'<node [^>]*>',open(sys.argv[2]).read())]
q=re.escape(sys.argv[1])
for pat in (q+'"',q):
    for n in N:
        if re.search(r' (?:text|content-desc)="'+pat,n):
            b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n)[1])));print((b[0]+b[2])//2,(b[1]+b[3])//2);sys.exit()
PY
}
tap(){ local xy; xy=$(at "$1"); if [ -n "$xy" ]; then adb shell "input tap $xy"; echo "tapped $1"; else echo "NOT FOUND: $1"; return 1; fi; }
# find_title WORDS: open Search and type (ASCII only; spaces are fine).
find_title(){ tap Search; sleep 1; adb shell "input tap 540 300; input keyevent KEYCODE_MOVE_END"; adb shell "input keyevent $(printf 'KEYCODE_DEL %.0s' $(seq 40))"; adb shell "input text '${1// /%s}'"; sleep 3; }
app_log(){ adb logcat -d | grep -E -A15 "FATAL EXCEPTION|ANR in" || echo "no crashes"; }
