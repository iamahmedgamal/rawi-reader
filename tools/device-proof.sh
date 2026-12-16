#!/usr/bin/env bash
# Drives the installed app on a running emulator and leaves screenshots + logcat behind.
# Every step that matters fails loudly: a missing node, a missing screenshot or a crash in
# logcat turns into a non-zero exit, so a silent pass is not possible.
set -uo pipefail
PKG=${PKG:-com.rawi.reader}
OUT=${1:-proof-out}
mkdir -p "$OUT"

fail() { echo "FAIL: $*" >&2; exit 1; }

shot() {
  adb exec-out screencap -p > "$OUT/$1.png" || fail "screencap $1"
  [ -s "$OUT/$1.png" ] || fail "empty screenshot $1"
  echo "shot $1 ($(stat -c %s "$OUT/$1.png") bytes)"
}

# tap_where <text-substring> — centre of the first node whose text or content-desc contains it
tap_where() {
  local want="$1"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/ui-last.xml" >/dev/null 2>&1 || fail "uiautomator dump"
  local xy
  xy=$(python3 - "$want" "$OUT/ui-last.xml" <<'PY'
import re, sys
want, path = sys.argv[1], sys.argv[2]
xml = open(path, encoding='utf-8').read()
for tag in re.findall(r'<node[^>]*>', xml):
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    label = (t.group(1) if t else '') + '|' + (d.group(1) if d else '')
    if want not in label:
        continue
    b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = map(int, b.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
PY
)
  [ -n "$xy" ] || { echo "--- ui tree kept at $OUT/ui-last.xml ---" >&2; fail "no node matching '$want'"; }
  echo "tap '$want' at $xy"
  adb shell input tap $xy
  sleep 1.5
}

echo "== install"
adb install -r -g "$APK" || fail "install $APK"

echo "== open the app"
adb shell am start -W -n "$PKG/.MainActivity" >/dev/null || fail "launch"
sleep 6
shot 01-library-dark

echo "== import a text, which lands in the reader"
tap_where "لصق نص"
tap_where "الصق النص هنا"
adb shell input text "The%sarchive%swas%scold%sand%sthe%slamp%sabove%sit%shummed.%sHe%swrote%sone%sline%sthen%sstopped,%slistened,%sand%swrote%sanother.%sOutside,%sthe%sstreet%swas%salready%sawake."
adb shell input keyevent 111   # close the keyboard
sleep 1
shot 02-paste-dialog
tap_where "استيراد"
sleep 6
shot 03-reader

echo "== press play"
tap_where "تشغيل"
sleep 12
shot 04-reading

echo "== settings, then the cream theme"
adb shell input keyevent 4   # back to the library
sleep 2
tap_where "الإعدادات"
sleep 3
shot 05-settings-dark
tap_where "المظهر الداكن"
sleep 3
shot 06-settings-cream

echo "== an Arabic book, fetched from a link (adb cannot type Arabic, the app can fetch it)"
adb shell input keyevent 4   # back to the library
sleep 2
tap_where "لصق رابط"
tap_where "https://"
adb shell input text "https://ar.wikipedia.org/wiki/%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9"
adb shell input keyevent 111
sleep 1
tap_where "استيراد"
echo "waiting for the article to download and parse"
sleep 30
shot 07-arabic-reader-cream
tap_where "تشغيل"
sleep 12
shot 08-arabic-reading-cream

echo "== logcat"
adb logcat -d -v brief > "$OUT/logcat.txt" 2>/dev/null || fail "logcat"
grep -E 'FATAL EXCEPTION|AndroidRuntime: (FATAL|Process)' "$OUT/logcat.txt" > "$OUT/crash.txt" || true
if [ -s "$OUT/crash.txt" ]; then
  cat "$OUT/crash.txt" >&2
  fail "the app crashed"
fi
echo "no crash in logcat ($(wc -l < "$OUT/logcat.txt") lines)"
