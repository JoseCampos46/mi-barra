set -x
mkdir -p fotos; A=co.jose.chpdiscoteca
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
adb install -r a.apk; adb push m/Musica /sdcard/Music/ >/dev/null; adb push "m/Salsa vieja" /sdcard/Music/ >/dev/null; adb push m/base.mp3 /data/local/tmp/ >/dev/null
adb shell 'mkdir -p /sdcard/Music/Muchas; i=0; while [ $i -lt 600 ]; do cp /data/local/tmp/base.mp3 "/sdcard/Music/Muchas/$i-Cancion de relleno $i - Cantor de relleno $((i%60)).mp3"; i=$((i+1)); done'
adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 25
adb shell content query --uri content://media/external/audio/media --projection _id | wc -l | tee -a fotos/pasos.txt
adb shell pm grant $A android.permission.READ_MEDIA_AUDIO; adb shell pm grant $A android.permission.POST_NOTIFICATIONS; adb shell appops set $A WRITE_SETTINGS allow
adb logcat -c
adb shell am start -n $A/.MainActivity; foto 01 6
toque Musica; toque "Salsa vieja"; toque Muchas; foto 02 1
toque "Organizar*"; foto 03 12
for t in Cantante "Mis listas" Época; do toque "$t"; foto "04_$t" 3; done
toque Cantante; sleep 1; toque D; foto 05 2; toque "Dar?o G?mez"; toque "Darío Gómez"; foto 06 2
toque "Atrás"; sleep 1; toque "Atrás"; foto 07 2
toque Cantante; sleep 1; toque D; sleep 1; toque "Darío Gómez"; sleep 1; toque Play 0; sleep 8
tap 300 1905 2; foto 10 1; tap 339 1383; tap 328 2023; foto 11 1; toque "125*"; sleep 1; tap 752 2023 5; tap 752 2023 1; foto 12 6; tap 752 2023
tap 117 2023 8; foto 13 1; adb shell input keyevent 4; sleep 1
tap 328 1873 2; foto 14 1; toque "Medir todo"; sleep 1; toque EMPEZAR; toque ALLOW; foto 15 20; toque PARAR; sleep 2; toque CERRAR; sleep 1; adb shell input keyevent 4; sleep 1
tap 539 2023 2; foto 16 1; adb shell input swipe 800 900 200 900 200; foto 17 3
tap 962 2023; foto 18 1; adb shell input keyevent 4; sleep 1; tap 850 130; foto 19 1; adb shell input keyevent 4; sleep 1; tap 87 130; adb shell input keyevent 4; sleep 1
toque "Mis listas"; sleep 1; adb shell input swipe 500 1500 500 700; foto 20 1
toque Cantante; sleep 2; foto 21 1; toque Juntar; foto 22 2; toque "Juntar en*"; foto 23 4
toque V; sleep 1; toque "Vicente Fernández"; sleep 1; toque Fijar; foto 24 2; toque Atrás; sleep 1; foto 25 1
toque "▲ Vicente Fernández"; sleep 1; toque "Más opciones" 0; foto 26 1; toque "Poner de timbre"; foto 27 2; toque "Dejarlo de timbre"; foto 28 9; toque LISTO; sleep 1; toque "Más opciones" 0; toque "Corregir ritmo o cantante"; sleep 1; toque Bolero; toque GUARDAR; foto 29 2; toque "2.*"; sleep 1
toque Menú; foto 30 1; toque "Agregar un cantante"; sleep 1; adb shell input text "cantor%sde%srelleno%s5"; toque "ESCOGER RITMO"; foto 31 1; toque Merengue; foto 32 5
toque Ritmo 0; sleep 1; foto 33 1; toque Oír; foto 34 8; toque Saltar; sleep 4; toque 1; foto 35 2; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
adb shell 'cp /data/local/tmp/base.mp3 "/sdcard/Music/Musica/77--NUEVECITA.----LOS TUPAMAROS.mp3"'; adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 4
toque Ritmo 0; sleep 1; toque Actualizar; foto 36 5
adb shell settings get system ringtone | tee -a fotos/pasos.txt; adb shell find /sdcard/Download/MiBarra /sdcard/Ringtones -type f | tee -a fotos/pasos.txt
toque Buscar; sleep 1; toque Atrás; sleep 1; toque Atrás; foto 37 1
adb shell appwidget grantbind --package com.android.launcher3 --user 0; toque Menú; sleep 1; adb shell input swipe 500 1700 500 700; sleep 1; toque "Botones en la pantalla*"; foto 38 3; toque "Add to home screen"; toque "Add to Home screen"; toque "Add automatically"; sleep 2; adb shell input keyevent 3; foto 39 3; adb shell am force-stop co.jose.chpdiscoteca; sleep 1; adb shell input keyevent 3; sleep 1; toque Play; foto 40 6
adb shell cmd statusbar expand-notifications; foto 41 2; adb shell cmd statusbar collapse
adb logcat -d | grep -E "FATAL|AndroidRuntime|ANR in|$A" | grep -v "ActivityManager: Start proc\|artd\|dex2oat\|AudioMediaPlayer\|Toast" | tail -150 > fotos/log.txt; grep -A25 FATAL fotos/log.txt | head -60
true
