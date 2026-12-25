set -x
mkdir -p fotos; A=co.jose.chpdiscoteca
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
adb shell 'mkdir -p /sdcard/Music/Muchas; i=0; while [ $i -lt 2500 ]; do cp /data/local/tmp/base.mp3 "/sdcard/Music/Muchas/$i-Cancion de relleno $i - Cantor $((i%180)).mp3"; i=$((i+1)); done'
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
toque Buscar; sleep 2; ver; python3 - <<'P' > xy
import re
m=re.search(r'class="android.widget.EditText"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',open('u.xml',encoding='utf8').read()); print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2)
P
adb shell input tap $(cat xy); sleep 1; adb shell input text dario; foto 08 1; adb shell input text "%sgomes"; foto 09 1
adb shell input keyevent 4; sleep 1; toque "Darío Gómez"; foto 10 2; toque Play 0; foto 11 6
toque "Letra"; ver; toque "Prueba uno" 0; sleep 2; foto 12 1
adb shell input tap 300 1950; foto 13 2
toque "Velocidad"; sleep 1; toque "125*"; foto 14 2; toque "3 estrellas"; toque Pedazo; sleep 4; toque Termina; foto 15 2; toque Soltar
toque Letra; foto 16 8; adb shell input keyevent 4; sleep 1
toque Ecualizar; foto 17 3; toque NO; toque "Medir todo"; sleep 1; toque Empezar; foto 18 25; toque Parar; sleep 2; toque Cerrar 0; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
toque Parecidas; foto 19 3
adb shell input swipe 800 900 200 900 200; foto 20 3
toque Bajar; sleep 1; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; toque Ritmo 0; foto 21 2
toque "Oír"; foto 22 9; toque "1"; foto 23 3; toque "1.*"; foto 24 6; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
toque Cantante; sleep 2; foto 25 1; toque Juntar; foto 26 2; toque "Juntar en*"; foto 27 5
toque "Vicente Fernández"; sleep 1; toque "Más opciones" 0; foto 28 1; toque "Poner de timbre"; foto 29 2; toque "Dejarlo de timbre"; foto 30 9; toque Listo
toque Fijar; foto 31 2; toque Atrás; foto 32 2
toque Menú; foto 33 2; adb shell input keyevent 4; toque Ritmo 0; sleep 1; toque Actualizar; foto 34 7
adb shell input keyevent 4; adb shell input keyevent 4; adb shell input keyevent 4; foto 35 1
adb shell am force-stop $A; sleep 1; adb shell am start -W -n $A/.MainActivity | tee -a fotos/pasos.txt; foto 36 0; foto 37 1
adb shell settings get system ringtone | tee -a fotos/pasos.txt; adb shell find /sdcard/Download/MiBarra /sdcard/Ringtones -type f | tee -a fotos/pasos.txt
toque Play; sleep 3; adb shell am startservice -n $A/.MusicaService -a co.jose.chpdiscoteca.SIGUE; foto 38 4
adb logcat -d | grep -E "FATAL|AndroidRuntime|ANR in|$A" | grep -v "ActivityManager: Start proc\|artd\|dex2oat" | tail -120 > fotos/log.txt; grep -A25 FATAL fotos/log.txt | head -60
true
