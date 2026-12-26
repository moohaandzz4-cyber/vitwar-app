#!/usr/bin/env bash
# Order harness: taps fields by coordinates, asserts each field's text, and fails
# unless the app reaches a tracking screen with a real order number.
set -u
PKG=com.vitwar.app
FAILED=0
shot() { adb exec-out screencap -p > "$1.png" 2>/dev/null || true; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
die() { echo "FAIL: $*"; shot "fail-$1"; FAILED=1; }

nodes() { # print JSON list of nodes
  dump
  python3 - <<'PY'
import re, json
try: x = open('/tmp/ui.xml', encoding='utf-8').read()
except Exception: print('[]'); raise SystemExit
out = []
for m in re.finditer(r'<node[^>]*>', x):
    t = m.group(0)
    def g(k):
        mm = re.search(k + r'="([^"]*)"', t)
        return mm.group(1) if mm else ''
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    out.append({'text': g('text'), 'cls': g('class'), 'focused': g('focused') == 'true',
                'cx': (x1 + x2) // 2, 'cy': (y1 + y2) // 2})
print(json.dumps(out, ensure_ascii=False))
PY
}

tap_xy() { echo "tap $1,$2"; adb shell input tap "$1" "$2"; sleep 2; }

tap_text() { # $1 substring
  local xy
  xy=$(nodes | python3 -c "
import json,sys
sub=sys.argv[1]
for n in json.load(sys.stdin):
    if sub in n['text']: print(n['cx'], n['cy']); break
" "$1")
  [ -z "$xy" ] && return 1
  tap_xy $xy
}

fill_field() { # $1 index of EditText, $2 value, $3 tag
  local xy
  xy=$(nodes | python3 -c "
import json,sys
i=int(sys.argv[1]); e=[n for n in json.load(sys.stdin) if 'EditText' in n['cls']]
print(e[i]['cx'], e[i]['cy']) if len(e)>i else print('')" "$1")
  if [ -z "$xy" ]; then die "field$1"; return 1; fi
  tap_xy $xy
  # confirm the tap actually focused an empty field before typing into it
  local ok
  ok=$(nodes | python3 -c "
import json,sys
e=[n for n in json.load(sys.stdin) if 'EditText' in n['cls']]
f=[n for n in e if n['focused']]
print('yes' if f and not f[0]['text'] else 'no:'+(f[0]['text'] if f else 'none')")
  if [ "${ok%%:*}" != "yes" ]; then die "$3-focus"; return 1; fi
  adb shell input text "$2"; sleep 1
  local got
  got=$(nodes | python3 -c "
import json,sys
e=[n for n in json.load(sys.stdin) if 'EditText' in n['cls']]
print('|'.join(n['text'] for n in e))")
  if ! printf '%s' "$got" | tr '|' '\n' | grep -qx -- "$2"; then
    die "$3-value"; echo "fields were: $got"; return 1
  fi
  echo "field $3 = $2"
}

adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity
sleep 16
shot step1-home

tap_text "لوتس آند نوتيلا" || tap_text "لوتس" || die item
shot step2-item

adb shell input swipe 160 520 160 220; sleep 1
adb shell input swipe 160 520 160 300; sleep 1
tap_text "أضف للسلة" || die add
shot step3-added
sleep 1

tap_text "السلة" || die cart
shot step4-cart
tap_text "كمّل الطلب" || die checkout
shot step5-checkout

fill_field 0 "Instinct" name
fill_field 1 "01000000000" phone
fill_field 2 "Cairo" address
adb shell input keyevent 111; sleep 1
adb shell input swipe 160 520 160 260; sleep 1
shot step6-filled

tap_text "أكّد الطلب" || die submit
sleep 10
shot step7-submitted

# the run may only go green if the app landed on tracking with a real order number
nodes > /tmp/after.json
ORDER=$(python3 - <<'PY'
import json, re
ns = json.load(open('/tmp/after.json'))
txt = ' '.join(n['text'] for n in ns)
m = re.search(r'#\s*(\d{4,})', txt) or re.search(r'\b(10\d{2,})\b', txt)
print(m.group(1) if m else '')
PY
)
if [ -z "$ORDER" ]; then
  die "no-order-number"; echo "screen text: $(python3 -c "
import json;print(' / '.join(n['text'] for n in json.load(open('/tmp/after.json')) if n['text'])[:400])")"
else
  echo "ORDER PLACED: $ORDER"
fi
shot step8-tracking
echo "=== DONE (failed=$FAILED) ==="
exit $FAILED
