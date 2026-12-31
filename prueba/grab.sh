P=co.jose.chpboton; A=$1; mkdir -p g$A; cd g$A
adb install -r -g ../app.apk; adb shell appops set $P SYSTEM_ALERT_WINDOW allow
ver(){ adb exec-out screencap -p > $1.png; }
t(){ adb shell input tap $1 $2; }
mueve(){ for i in 1 2 3; do adb shell input swipe 540 1900 540 1100 300; sleep 1; done; }
est(){ echo "== $1"; adb shell dumpsys media_projection | sed -n 2,5p; adb shell ls -la /sdcard/Movies/MiBarra/*/ 2>&1; }
boton(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -E "$1" | grep -oE 'bounds="[^"]*"' | tail -1 | grep -oE '[0-9]+' | tr '\n' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
echo "#### A: sin accesibilidad, con el aviso de Android"
adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 5; ver a1; t $(boton '1 Sin sonido'); t 327 1157; sleep 4; ver a2; adb shell cat /sdcard/u.xml | wc -c
B=$(boton 'text="(Start|Start now|Start recording|Next|Share screen)"'); echo "aceptar $B"; t $B; sleep 4; ver a3; est a_grabando; mueve
adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 4; ver a4; t 540 1157; sleep 4; ver a5; est a_parado_con_boton2; adb shell input keyevent 4; sleep 2
adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 4; t 752 1157; sleep 3; B=$(boton 'text="(Start|Start now)"'); t $B; sleep 5; adb shell cmd statusbar expand-notifications; sleep 2; ver a6; t 300 500; t 300 960; sleep 3; adb shell cmd statusbar collapse; est a_parado_barra
echo "#### B: con ChpBoton prendido y el permiso puesto desde el computador"
adb shell am force-stop $P; adb shell appops set $P PROJECT_MEDIA allow; adb shell appops set $P ACCESS_RESTRICTED_SETTINGS allow
for i in 1 2 3 4; do adb shell settings put secure enabled_accessibility_services $P/co.jose.mibarra.BarraService; adb shell settings put secure accessibility_enabled 1; sleep 6; adb shell dumpsys activity services $P | grep -q "BarraService" && break; done; echo "intentos $i"; adb shell settings get secure enabled_accessibility_services
adb shell input keyevent 3; sleep 2; adb shell am start -n $P/co.jose.mibarra.GrabarAlias; sleep 5; ver 1
t 328 418; sleep 5; ver 2; est b1_grabando; mueve; t 540 418; sleep 3; est b1_parado
t 328 418; sleep 4; ver 3; mueve; t 540 418; sleep 3; est b2_parado
t 752 418; sleep 4; ver 4; mueve; t 540 418; sleep 3; est b3_parado
t 328 418; sleep 4; mueve; adb shell input keyevent 223; sleep 4; est bloqueo; adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 3; ver 5
t 804 297; sleep 3; ver 6; est cerrado
adb pull /sdcard/Movies/MiBarra videos; find videos -name '*.mp4' | sort | while read f; do echo "$f"; ffprobe -v error -show_entries stream=codec_type,width,height,nb_frames:format=duration,size -of csv "$f"; done
adb logcat -d | grep -E "FATAL|AndroidRuntime: (	|java|Process|Caused)|SecurityException|IllegalState" | head -40
