set -x
mkdir -p fotos
foto(){ adb exec-out screencap -p > fotos/$1.png; }
tocar(){ # texto [n]
 adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
 python3 - "$1" "${2:-0}" > c.txt <<'P'
import sys,re,html
s=html.unescape(open('u.xml',encoding='utf-8').read()); q=sys.argv[1]; n=int(sys.argv[2])
l=[m for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s) if q in m.group(1) or q==m.group(2)]
if len(l)>n: m=l[n]; print((int(m[3])+int(m[5]))//2,(int(m[4])+int(m[6]))//2)
P
 echo "TOCAR $1 -> $(cat c.txt)"; sleep 4
 [ -s c.txt ] && adb shell input tap $(cat c.txt)
}
quieta(){ adb shell dumpsys package com.whatsapp | grep -E "User (0|1[0-9]):" ; }
adb root; sleep 3; adb shell setprop persist.sys.locale es-CO; adb shell stop; adb shell start; sleep 45; adb wait-for-device
adb shell input keyevent 82; adb shell svc power stayon true
adb install -r -g boton.apk; adb install -r inicio.apk; adb install -r falsa.apk; adb install -r otra.apk
U=$(adb shell pm create-user --profileOf 0 --managed Gemelo | grep -o '[0-9]*$'); adb shell am start-user $U; sleep 8
adb shell pm install-existing --user $U com.whatsapp
adb shell appops set co.jose.chpboton GET_USAGE_STATS allow; adb shell appops set co.jose.chpboton SYSTEM_ALERT_WINDOW allow; adb shell appops set co.jose.chpinicio GET_USAGE_STATS allow
adb shell settings put secure enabled_accessibility_services co.jose.chpboton/co.jose.mibarra.BarraService; adb shell settings put secure accessibility_enabled 1; sleep 4
W=com.whatsapp/co.prueba.Uno
adb shell am start -n $W; sleep 2; adb shell am start --user $U -n $W; sleep 2; adb shell am start -n co.prueba.otra/co.prueba.Uno; sleep 2; quieta
adb logcat -c
adb shell am start -n co.jose.chpboton/co.jose.mibarra.FrenoAlias; sleep 6; foto 01_inicio
tocar "Pausar apps"; sleep 3; foto 02_pausar
tocar "Pausar 1 app"; sleep 2; foto 03_trabajando; sleep 9; foto 04_resultado; echo "== PAUSA WHATSAPP 1"; quieta
tocar "Reanudar"; sleep 4; foto 05a_reanudado; echo "== REANUDAR"; quieta
adb shell am start -n co.jose.chpboton/co.jose.mibarra.FrenoAlias; sleep 4
tocar "Pausar apps"; sleep 3; tocar "WhatsApp 1"; sleep 1; tocar "WhatsApp 2"; sleep 1; foto 05_gemelo; tocar "Pausar 1 app"; sleep 12; foto 06_gemelo_fin; echo "== PAUSA WHATSAPP 2"; quieta
adb shell am start --user $U -n $W; sleep 5; foto 07_abrio_gemelo; tocar "Frenarla"; sleep 11; echo "== FRENARLA OTRA VEZ"; quieta
adb shell am start -n co.prueba.otra/co.prueba.Uno; sleep 2
adb shell am start -n co.jose.chpboton/co.jose.mibarra.FrenoAlias; sleep 4
tocar "Cerrar todo"; sleep 7; foto 08_cerrar; tocar "✋ Cerrar"; sleep 25; foto 09_cerrado; echo "== CERRAR"; adb shell dumpsys package co.prueba.otra | grep "User 0:" | head -1
tocar "Nunca se cierran"; sleep 3; foto 10_nunca; adb shell input keyevent 4; sleep 2; foto 11_inicio
adb shell cmd package set-home-activity co.jose.chpinicio/co.jose.mibarra.InicioActivity; for x in READ_PHONE_STATE READ_PHONE_NUMBERS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION RECORD_AUDIO; do adb shell pm grant co.jose.chpinicio android.permission.$x; done
adb shell input keyevent 3; sleep 10; tocar "Ahora no"; sleep 2; foto 12_home
adb shell input swipe 540 1500 540 600 200; sleep 3; tocar "Buscar…"; sleep 2; adb shell input text whatsapp; sleep 3; foto 14_whatsapp; adb shell input keyevent 66; sleep 3; foto 15_enter; echo "== ENTER NO ABRE"; adb shell dumpsys activity activities | grep -E "topResumedActivity"
for v in 2 1; do tocar "WhatsApp $v"; sleep 5; foto 16_abrio$v; echo "== ABRIO WHATSAPP $v"; adb shell dumpsys activity activities | grep -E "topResumedActivity"
adb shell input keyevent 3; sleep 3; adb shell input swipe 540 1500 540 600 200; sleep 3; tocar "Buscar…"; sleep 2; adb shell input text whatsapp; sleep 3; done
adb shell input text "%sdos"; sleep 2; foto 17_dos
adb shell am start -n co.jose.chpboton/co.jose.mibarra.FrenoAlias; sleep 2; adb shell input keyevent 3; sleep 2; adb shell am start -n co.jose.chpboton/co.jose.mibarra.BotonAlias; sleep 3; foto 18_boton
adb shell input swipe 5 200 600 200 250; sleep 3; foto 19_menu
adb logcat -d | grep -E "FATAL|Process: co.jose" | head
exit 0
