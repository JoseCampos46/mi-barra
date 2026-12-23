toca(){ python3 - "$1" "${2:-0}" <<'Q'
import subprocess,re,sys
subprocess.run('adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1',shell=True)
s=open('u.xml',encoding='utf8').read()
m=[x for x in re.findall(r'text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s) if sys.argv[1].lower() in x[0].replace('&#10;',' ').lower()]
m=[x for x in m if x[0].lower().endswith(sys.argv[1].lower())] or m
if not m: print('NO ESTA:',sys.argv[1]); sys.exit(1)
_,a,b,c,d=m[int(sys.argv[2])]; subprocess.run(f'adb shell input tap {(int(a)+int(c))//2} {(int(b)+int(d))//2}',shell=True); print('toque',sys.argv[1])
Q
}
S=salida; mkdir -p $S; F(){ sleep ${2:-2}; adb exec-out screencap -p > $S/$1.png; }
P=co.jose.chpcormus; adb root; sleep 3; adb wait-for-device
adb install -r -g app.apk; adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow; adb shell settings put system screen_off_timeout 1800000; adb shell dumpsys deviceidle whitelist +$P
adb shell settings put global hide_error_dialogs 1; toca Wait || true; sleep 20
adb push "prueba/Cancion de prueba.mp3" /sdcard/Music/; adb shell content call --uri content://media/ --method scan_volume --arg external_primary >/dev/null; adb logcat -c
espera(){ for i in $(seq 1 $2); do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "$1" && { echo "salio: $1 ($i)"; return; }; sleep 3; done; echo "NO SALIO: $1"; }
mem(){ adb shell 'grep -E "VmHWM|VmRSS" /proc/$(pidof co.jose.chpcormus)/status'; adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|TOTAL RSS|TOTAL:" | head -2; }
adb shell am start -n $P/.MainActivity; F 01_principal 4
adb shell am start -n $P/.MainActivity --es ruta "'/sdcard/Music/Cancion de prueba.mp3'"; F 03_partes_vacia 4
# v1.6 ya la conocía: solo se sacan los instrumentos (modo de antes primero)
toca "Más"; F 14_mas 2; toca "de antes)"; sleep 2; toca "Usarlo"; F 20_antes 5; sleep 20; mem
for i in $(seq 1 60); do adb shell "test -f '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/alex.json'" && break; sleep 4; done; sleep 6; adb shell md5sum "'/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/pista.m4a'" "'/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/voz.m4a'"
sleep 15; adb shell am start -n $P/.SeisActivity --es ruta "'/sdcard/Music/Cancion de prueba.mp3'" || true; adb shell am start -n $P/.MainActivity --es ruta "'/sdcard/Music/Cancion de prueba.mp3'"; sleep 4; toca "Sacar todo"; F 21a 2; toca "SACAR TODO" 1; F 21b 20; mem; adb shell dumpsys activity services $P | grep -c ServicioAlex
for i in $(seq 1 60); do adb shell "test -f '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/partes.json'" && break; sleep 4; done; F 21_completa 5
adb shell "md5sum '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/pista.m4a' '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/voz.m4a'; ls -la '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba'; grep -o '.seis.:{[^}]*}' '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/alex.json'"
adb shell "cat /sdcard/Download/MiBarra/ChpCorMus/que_paso.txt; ls /data/data/$P/files"
adb logcat -d | grep -E "FATAL|Fatal signal|ANR in|lowmemorykiller.*chpcormus" -A14 | head -120 > $S/fallas.txt; echo FALLAS; cat $S/fallas.txt
