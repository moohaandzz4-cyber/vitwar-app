#!/usr/bin/env bash
PKG=com.vitwar.app
shot() { adb exec-out screencap -p > "$1.png" 2>/dev/null || true; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }

tap_text() { # $1 substring, $2 tag
  dump
  read -r X Y <<< "$(python3 - "$1" <<'PY'
import re,sys
sub=sys.argv[1]
try: x=open('/tmp/ui.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    if sub in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:])
        print((x1+x2)//2,(y1+y2)//2); break
PY
)"
  if [ -z "$X" ]; then echo "NOT FOUND: $1"; shot "fail-$2"; return 1; fi
  echo "tap '$1' at $X,$Y"
  adb shell input tap "$X" "$Y"
  sleep 2
}

type_into() { # $1 label substring, $2 value, $3 tag
  tap_text "$1" "$3" || return 1
  adb shell input text "$2"
  sleep 1
}

adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity
sleep 14
shot step1-home

tap_text "لوتس" 2 && shot step2-item
tap_text "أضف للسلة" 3 && shot step3-added
tap_text "كمّل الطلب" 4 && shot step4-checkout
type_into "الاسم" "Instinct" 5
type_into "الموبايل" "01000000000" 6
type_into "العنوان" "Cairo" 7
adb shell input keyevent 111
sleep 1
shot step5-filled
adb shell input swipe 160 500 160 250
sleep 1
tap_text "أكّد الطلب" 8 && shot step6-submitted
sleep 6
shot step7-tracking
echo "=== DONE ==="
