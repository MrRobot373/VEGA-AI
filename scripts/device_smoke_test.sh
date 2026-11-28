#!/usr/bin/env bash
# On-device smoke test for the VEGA debug APK (emulator or real head unit over adb).
# Drives the assistant through the debug-only intent hook (no microphone needed), reads each reply from the debug-only
# "VegaAssistant" logcat line, captures screenshots and fails on any crash in logcat.
# Usage: scripts/device_smoke_test.sh app/build/outputs/apk/debug/app-debug.apk out_dir [wait_seconds]
set -u
APK=$1; OUT=$2; WAIT=${3:-12}
ADB=${ADB:-adb}
PKG=com.vega.ivi
mkdir -p "$OUT"
pass=0; fail=0
log() { echo "$*" | tee -a "$OUT/report.txt"; }

if [ -z "${SKIP_INSTALL:-}" ]; then $ADB install -r -g "$APK" >/dev/null || { log "INSTALL FAILED"; exit 1; }; fi
$ADB shell appops set $PKG POST_NOTIFICATION allow >/dev/null 2>&1
$ADB logcat -c
$ADB shell am start -W -n $PKG/.MainActivity >/dev/null
sleep $((WAIT * 3))
shot() { $ADB exec-out screencap -p > "$OUT/$1.png"; }
shot 00-launch

# command | regex expected somewhere on screen afterwards
run() {
  local n=$1 cmd=$2 expect=$3
  $ADB logcat -c
  $ADB shell am start -n $PKG/.MainActivity --es vega_text "\"$cmd\"" >/dev/null 2>&1
  local txt="" i=0
  while [ $i -lt "$WAIT" ] && [ -z "$txt" ]; do sleep 1; i=$((i+1)); txt=$($ADB logcat -d -s VegaAssistant:I | grep "reply "); done
  sleep 2; txt=$($ADB logcat -d -s VegaAssistant:I | grep "reply " | sed 's/.*reply //')
  $ADB logcat -d >> "$OUT/logcat.txt"
  log "      -> ${txt:-(no reply)} [${i}s]"
  shot "$n"
  if echo "$txt" | sed "s/.*text=//" | grep -qiE "$expect"; then pass=$((pass+1)); log "PASS  $cmd"; else fail=$((fail+1)); log "FAIL  $cmd  (expected /$expect/)"; echo "$txt" | tail -8 | sed 's/^/        /' | tee -a "$OUT/report.txt"; fi
}

run 01 "hello" "Good (morning|afternoon|evening)"
run 02 "open the driver door" "driver door"
run 03 "dikki kholo" "डिक्की"
run 04 "AC 22 degree pe set karo" "22"
run 05 "ambient light blue karo" "नीली|blue"
run 06 "adjust my seat" "adjust the driver seat"
run 07 "aage karo" "आगे|forward"
run 08 "message Yash that I am on my way" "Shall I send it"
run 09 "no" "cancelled"
run 10 "call Yash" "Calling Yash"
run 11 "what is the notification, read it" "messages|notification"
run 12 "play Hanuman Chalisa on YouTube" "YouTube"
run 13 "play music locally on Mohammed Rafi" "Mohammed Rafi|library"
run 14 "open the maps from my location to railway station" "railway station|navigation"
run 15 "close all windows and turn on the AC" "AC on|Closing all windows"
run 16 "तापमान बाईस डिग्री कर दो" "22"
run 17 "turn on privacy mode" "Privacy mode on"

for r in vehicle/controls vehicle/climate vehicle/seats music settings energy; do
  $ADB logcat -d >> "$OUT/logcat.txt"; $ADB logcat -c
  $ADB shell am start -n $PKG/.MainActivity --es vega_route "$r" >/dev/null 2>&1; sleep "$WAIT"; shot "route-${r//\//-}"
done

$ADB logcat -d >> "$OUT/logcat.txt"
crashes=$(grep -cE "FATAL EXCEPTION|ANR in $PKG|Process: $PKG|crash wasn.t handled" "$OUT/logcat.txt")
recovered=$(grep -c "VegaScene.*renderer.*gone" "$OUT/logcat.txt")
alive=$($ADB shell pidof $PKG)
log "----"
log "assistant checks: $pass passed, $fail failed"
log "crashes/ANRs in logcat: $crashes; WebView renderer deaths recovered: $recovered; process alive: ${alive:-no}"
grep -E "chromium.*(Uncaught|ERR)|VegaBridge|modelError" "$OUT/logcat.txt" | tail -10 >> "$OUT/report.txt"
[ "$fail" -eq 0 ] && [ "$crashes" -eq 0 ] && [ -n "$alive" ]
