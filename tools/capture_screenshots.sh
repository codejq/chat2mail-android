#!/usr/bin/env bash
# Store screenshots + demo video. Uses the DEBUG build, which also accepts notifications
# posted by "adb shell cmd notification post" (the emulator has no WhatsApp).
set -x
OUT=screenshots; mkdir -p "$OUT"
PKG=com.quantumbilling.chat2mail
UI="python3 tools/ui.py"
adb install -r "$(find out -name 'app-debug.apk' | head -1)"
adb shell settings put system screen_off_timeout 1800000
for pkg in $(adb shell ime list -s | tr -d '\r' | cut -d/ -f1); do adb shell pm disable-user --user 0 "$pkg"; done
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; }
type_() { adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; }
home() { adb shell am start -f 0x10008000 -n "$PKG/.MainActivity"; sleep 3; }
msg() { adb shell "cmd notification post -S messaging --conversation '$1' --message '$2' chat$RANDOM x"; sleep 4; }

adb shell screenrecord --bit-rate 4000000 --time-limit 178 /sdcard/demo.mp4 &
sleep 2
home; shot 01_home 3

home; $UI tap-exact "Email account"; sleep 2; shot 02_account 2
$UI tap-text "Other"; sleep 1
$UI tap-id user; type_ "office@example.com"
$UI tap-id pass; type_ "app-password"
$UI tap-id to; type_ "office@example.com"
$UI tap-id fromName; type_ "Office Phone"
$UI tap-id numbered
$UI tap-id host; type_ "10.0.2.2"
$UI tap-id port; for i in 1 2 3 4 5; do adb shell input keyevent KEYCODE_DEL; done; type_ "2525"
adb shell input swipe 540 1700 540 700 300; sleep 1
$UI tap-text "None"; sleep 1
$UI tap-text "Send test email"; shot 03_test_ok 8
$UI tap-text "OK"; sleep 2

home; $UI tap-exact "Forwarding rules"; sleep 2
add_rule() {  # name sender group text email chat-chip link
  $UI tap-text "Add rule"; sleep 2
  $UI tap-id name; type_ "$1"
  [ -n "$6" ] && $UI tap-exact "$6"
  [ -n "$2" ] && { $UI tap-id sender; type_ "$2"; }
  [ -n "$3" ] && { $UI tap-id grp; type_ "$3"; }
  [ -n "$4" ] && { $UI tap-id text; type_ "$4"; }
  [ -n "$7" ] && $UI tap-id link
  $UI tap-id email; type_ "$5"
  $UI tap-text "Save"; sleep 2
}
add_rule "Orders" "" "Sales" "order,invoice" "orders@example.com" "Groups" ""
add_rule "Boss" "Mr Khalid" "" "" "me@example.com" "Personal chats" ""
add_rule "Links" "" "" "" "links@example.com" "" "1"
shot 04_rules 2
$UI tap-text "Add rule"; sleep 2; shot 05_rule_editor 2
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1

# Turn on: prominent disclosure, then notification access (granted by adb here).
home; $UI tap-cls Switch; shot 06_disclosure 3
adb shell cmd notification allow_listener $PKG/$PKG.ChatListener
$UI tap-text "Agree"; sleep 3
home; shot 07_on 3

msg "Sales team" "Ahmed:New order #1042 for 3 boxes, invoice attached"
msg "Mr Khalid" "Mr Khalid:Please call me after the meeting"
msg "Family" "Sara:See this https://example.com/trip"
msg "Friends" "Omar:Lunch tomorrow?"
sleep 20
home; $UI tap-exact "Activity"; shot 08_activity 3
home; shot 09_home_counts 3

sleep 3
adb shell pkill -INT screenrecord; sleep 4
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4"
cp smtp.log "$OUT/smtp.log" || true
ls -la "$OUT"
