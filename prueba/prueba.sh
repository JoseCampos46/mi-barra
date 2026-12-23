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
tocar "Pausar apps"; sleep 3; tocar "WhatsApp 1"; sleep 1; tocar "WhatsApp 2"; sleep 1; foto 05_gemelo; tocar "Pausar 1 app"; sleep 11; foto 06_gemelo_fin; echo "== PAUSA WHATSAPP 2"; quieta
adb shell am start -n $W; sleep 5; foto 07_la_abrio; quieta
adb shell am start -n co.prueba.otra/co.prueba.Uno; sleep 2
adb shell am start -n co.jose.chpboton/co.jose.mibarra.FrenoAlias; sleep 4
tocar "Cerrar todo"; sleep 6; foto 08_cerrar; tocar "Cerrar 1 app"; sleep 10; foto 09_cerrado; adb shell dumpsys package co.prueba.otra | grep "User 0:"
tocar "Nunca se cierran"; sleep 3; foto 10_nunca; adb shell input keyevent 4; sleep 2; tocar "Antes del bloqueo"; sleep 4; foto 11_antes
adb shell cmd package set-home-activity co.jose.chpinicio/co.jose.mibarra.InicioActivity; adb shell input keyevent 3; sleep 10; foto 12_home
adb shell input swipe 540 1500 540 600 200; sleep 3; foto 13_buscar
tocar "Buscar…"; sleep 2; adb shell input text whatsapp; sleep 3; foto 14_whatsapp; adb shell input keyevent 66; sleep 3; foto 15_enter
adb shell am force-stop --user 0 com.whatsapp; adb shell am force-stop --user $U com.whatsapp; adb logcat -c
tocar "WhatsApp 2"; sleep 5; foto 16_abrio2; adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"
echo "== PERFIL APAGADO (el celular no contesta por el gemelo)"
adb shell input keyevent 3; sleep 2; adb shell am stop-user -f $U; adb shell pm remove-user $U; sleep 5; adb shell am force-stop co.jose.chpinicio; adb shell input keyevent 3; sleep 8
adb shell input swipe 540 1500 540 600 200; sleep 3; tocar "Buscar…"; sleep 2; adb shell input text whatsapp; sleep 3; foto 17_recordado
tocar "WhatsApp 2"; sleep 3; foto 18_no_original; adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"
adb shell am start -n co.jose.chpinicio/co.jose.mibarra.InicioActivity; sleep 2; adb shell input swipe 540 1500 540 600 200; sleep 3; tocar "Buscar…"; sleep 2; adb shell input text apagar; sleep 3; foto 19_apagar
tocar "ChpApagar"; sleep 4; echo "== PANTALLA"; adb shell dumpsys power | grep -E "mWakefulness="
adb logcat -d | grep -E "AndroidRuntime|FATAL" | head -40
exit 0
