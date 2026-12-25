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
adb install -r a.apk; adb push m/Musica /sdcard/Music/ >/dev/null; adb shell 'rm /sdcard/Music/Musica/Dario*'
adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 6
adb shell pm grant $A android.permission.READ_MEDIA_AUDIO; adb shell pm grant $A android.permission.POST_NOTIFICATIONS
adb logcat -c; adb shell am start -n $A/.MainActivity; sleep 5; toque Musica; toque "Organizar*"; foto 01 5
toque Menú; sleep 1; adb shell input swipe 350 1200 350 500; sleep 1; toque "Mezcla suave*"; sleep 1; toque "4 segundos"; sleep 1
toque Cantante; sleep 1; toque "Vicente Fernández"; sleep 1; toque Play 0; sleep 60; foto 02 0; foto 03 1; foto 04 1; sleep 5; tap 220 1344 2; foto 05 1; toque DURO; toque Duro; foto 06 2; adb shell input keyevent 4; sleep 1
toque Menú; sleep 1; adb shell input swipe 350 1300 350 300; sleep 1; toque "Botones en la pantalla*"; foto 07 3; toque "ADD TO HOME SCREEN"; sleep 2; adb shell input keyevent 3; foto 08 3
adb logcat -d | grep -E "FATAL|AndroidRuntime|ANR in|$A" | grep -v "ActivityManager: Start proc\|artd\|dex2oat\|AudioMediaPlayer\|Toast" | tail -150 > fotos/log.txt; grep -A25 FATAL fotos/log.txt | head -60
true
