P=co.jose.chpboton; A=$1; mkdir -p g$A; cd g$A
adb install -r -g ../app.apk; adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell settings put secure enabled_accessibility_services $P/co.jose.mibarra.BarraService; adb shell settings put secure accessibility_enabled 1; sleep 6
ver(){ adb exec-out screencap -p > $1.png; }
t(){ adb shell input tap $1 $2; }
est(){ echo "== $1"; adb shell dumpsys media_projection | head -12; adb shell dumpsys activity services $P | grep -iE "GrabarService|isForeground|types=" | head -6; adb shell ls -la /sdcard/Movies/MiBarra/*/ 2>&1; }
adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 5; ver 1_panel
t 328 418; sleep 1; ver 2_permiso; sleep 2; ver 2b
if [ $A -ge 34 ]; then sh ../acepta.sh; fi
sleep 3; ver 3_grabando; for i in 1 2 3; do adb shell input swipe 540 1700 540 900 300; sleep 1; done; est grabando; t 540 418; sleep 3; ver 4_parado; est parado1
t 328 418; sleep 2; ver 5_otra; adb shell dumpsys activity top | grep -i "ACTIVITY.*Projection"; for i in 1 2 3; do adb shell input swipe 540 1700 540 900 300; sleep 1; done; t 540 418; sleep 3; est parado2
t 752 418; sleep 3; ver 6_sonido; for i in 1 2 3; do adb shell input swipe 540 1700 540 900 300; sleep 1; done; est sonido; t 540 418; sleep 3; est parado3
t 270 297; sleep 1; ver 7_menu; t 804 297; sleep 3; ver 8_cerrado; est cerrado
adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 3; t 328 418; sleep 3; if [ $A -ge 34 ]; then sh ../acepta.sh; fi; sleep 4; adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 3; ver 9_bloqueo; est bloqueo
adb pull /sdcard/Movies/MiBarra videos; find videos -name '*.mp4' | while read f; do echo "$f"; ffprobe -v error -show_entries stream=codec_type,width,height,nb_frames:format=duration,size -of csv "$f"; done
adb logcat -d | grep -E "AndroidRuntime|FATAL|co.jose.mibarra|MediaProjection|GrabarS" | tail -60
