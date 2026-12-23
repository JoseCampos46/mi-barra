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
adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.whatsapp; sleep 8; foto 01_info
adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml | sed 's/<node/\n<node/g' | grep -v 'text="" .*content-desc="" .*clickable="false"' | cut -c1-420 | sed 's/^/NODO /'
tocar "orzar"; sleep 3; foto 02_dialogo; adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml | sed 's/<node/\n<node/g' | grep -v 'text="" .*content-desc="" .*clickable="false"' | cut -c1-420 | sed 's/^/NODO2 /'
exit 0
