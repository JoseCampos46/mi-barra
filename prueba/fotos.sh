set -x
mkdir -p fotos; A=co.jose.chpdiscoteca
adb shell wm size 720x1640; adb shell wm density 320; sleep 2
tap() { adb shell input tap $1 $2; sleep ${3:-1}; }
foto() { sleep ${2:-2}; adb exec-out screencap -p > fotos/$1.png; }
ver() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > u.xml; }
toque() { ver; python3 - "$1" "${2:-0}" <<'P' > xy
import re,sys
s=open('u.xml',encoding='utf8').read(); l=[]
for m in re.finditer(r'<node [^>]*?>',s):
    m=m[0]; t=re.search(r' text="([^"]*)"',m)[1]; d=re.search(r'content-desc="([^"]*)"',m)[1]; b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',m)[1])))
    if sys.argv[1]==t or sys.argv[1]==d or (sys.argv[1].endswith('*') and (t.startswith(sys.argv[1][:-1]))): l.append(((b[0]+b[2])//2,(b[1]+b[3])//2))
i=int(sys.argv[2])
if l: print(*l[i])
P
echo "TOQUE $1 -> $(cat xy)" | tee -a fotos/pasos.txt; [ -s xy ] && adb shell input tap $(cat xy); }
gh release download chpdiscoteca-v1.0 -R JoseCampos46/mi-barra -p '*.apk' -O v10.apk
adb install -r v10.apk; adb push m/Musica /sdcard/Music/ >/dev/null; adb push "m/Salsa vieja" /sdcard/Music/ >/dev/null; adb push m/base.mp3 /data/local/tmp/ >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 6
adb shell pm grant $A android.permission.READ_MEDIA_AUDIO; adb shell pm grant $A android.permission.POST_NOTIFICATIONS
adb logcat -c; adb shell am start -n $A/.MainActivity; sleep 5; toque Musica; toque "Salsa vieja"; toque "Organizar*"; sleep 5
toque Cantante; sleep 1; toque "Cantor Nuevo"; sleep 1; toque "1. Prueba cinco"; sleep 2; toque Favorita; foto 01 1; toque Parar; sleep 1
adb install -r a.apk; adb shell am start -n $A/.MainActivity; foto 02 5
toque "Mis listas"; sleep 1; toque "Mis favoritas"; foto 03 2; toque Atrás; toque Atrás; sleep 1
adb shell 'cp /data/local/tmp/base.mp3 "/sdcard/Music/Musica/77--NUEVECITA.----LOS TUPAMAROS.mp3"'; adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 5
toque Actualizar; foto 04 2; toque Buscar; sleep 1; toque Hablar; foto 05 3
toque Menú; sleep 1; adb shell input swipe 350 1200 350 500; sleep 1; toque "Mezcla suave*"; sleep 1; toque "4 segundos"; sleep 1
toque Cantante; sleep 1; toque "Darío Gómez"; sleep 1; foto 06 1; toque Play 0; sleep 12; tap 200 1250 2; foto 07 1
tap 220 1344 2; foto 08 1; adb shell input keyevent 4; sleep 47; foto 09 0; foto 10 1; sleep 6; tap 220 1344 2; foto 11 1; adb shell input keyevent 4; sleep 1
tap 78 1453 6; tap 100 700; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
toque Menú; sleep 1; adb shell input swipe 350 1300 350 300; sleep 1; toque "Tamaño de la letra"; sleep 1; toque "150 %"; foto 12 3; toque Cantante; foto 13 2; tap 200 1250 2; foto 14 1; adb shell input keyevent 4
toque Menú; sleep 1; adb shell input swipe 350 1300 350 300; sleep 1; toque "Tamaño de la letra"; sleep 1; toque "100 %"; sleep 2
toque Menú; sleep 1; adb shell input swipe 350 1300 350 300; sleep 1; toque "Botones en la pantalla*"; foto 15 3; toque "ADD TO HOME SCREEN"; sleep 2; adb shell input keyevent 3; foto 16 3; toque Siguiente; foto 17 4; toque Parar; sleep 2
adb shell am start -n $A/.MainActivity; sleep 2; toque Cerrar; sleep 2; adb shell am kill $A; adb shell pidof $A; foto 18 1; toque Play; foto 19 6; toque Siguiente; foto 20 4
adb shell cmd statusbar expand-notifications; foto 21 2; adb shell cmd statusbar collapse
adb logcat -d | grep -E "FATAL|AndroidRuntime|ANR in|$A" | grep -v "ActivityManager: Start proc\|artd\|dex2oat\|AudioMediaPlayer\|Toast" | tail -150 > fotos/log.txt; grep -A25 FATAL fotos/log.txt | head -60
true
