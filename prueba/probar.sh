S=salida; mkdir -p $S; F(){ sleep ${2:-2}; adb exec-out screencap -p > $S/$1.png; }
P=co.jose.chpcormus; adb root; sleep 3; adb wait-for-device
adb install -r -g app.apk; adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow; adb shell settings put system screen_off_timeout 1800000; adb shell dumpsys deviceidle whitelist +$P
adb push "prueba/Cancion de prueba.mp3" /sdcard/Music/; adb shell content call --uri content://media/ --method scan_volume --arg external_primary >/dev/null; adb logcat -c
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
espera(){ for i in $(seq 1 $2); do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "$1" && { echo "salio: $1 ($i)"; return; }; sleep 3; done; echo "NO SALIO: $1"; }
mem(){ adb shell 'grep -E "VmHWM|VmRSS" /proc/$(pidof co.jose.chpcormus)/status'; adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|TOTAL RSS|TOTAL:" | head -2; }
adb shell am start -n $P/.MainActivity; F 01_principal 4
adb shell am start -n $P/.MainActivity --es ruta "'/sdcard/Music/Cancion de prueba.mp3'"; F 03_partes_vacia 4
toca "Un pedazo"; F 04_pedir 2; toca "Empezar"; sleep 14; F 05_sacando 1; mem; sleep 10; mem
espera "Listo el pedazo" 60; mem; F 06_listo 1; toca "Oírlo"; F 07_sonando 4
toca "Solo" 1; F 08_solo 1; adb shell dumpsys audio | grep -m2 "$P"; toca "Solo" 1; toca "🔊" 0; F 08b_callada 1
toca "Stop"; toca "Guardar"; F 09_guardar 2; toca "La mezcla como" || toca "mezcla"; sleep 1; F 09b 1; toca "GUARDAR"; F 09c 1; espera "Guardado en" 30; F 10_guardado 1; toca "Entendido"
toca "Sacar todo"; F 11_sacar_todo 2; adb shell input keyevent 4; toca "Más"; F 14_mas 2; adb shell input keyevent 4
adb pull /sdcard/Music/ChpCorMus $S/musica; adb pull "/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/pedazo" $S/pedazo
adb shell cat /data/data/$P/shared_prefs/chp.xml; adb shell "ls /data/data/$P/files; cat /sdcard/Download/MiBarra/ChpCorMus/que_paso.txt"
# v1.6 ya la conocía: solo se sacan los instrumentos (modo de antes primero)
toca "Más"; toca "de antes)"; sleep 2; toca "Usarlo"; F 20_antes 5
for i in $(seq 1 60); do adb shell "test -f '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/alex.json'" && break; sleep 4; done; sleep 6; adb shell md5sum "'/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/pista.m4a'" "'/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/voz.m4a'"
toca "Sacar todo"; sleep 2; toca "Sacar todo"
for i in $(seq 1 60); do adb shell "test -f '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/partes.json'" && break; sleep 4; done; F 21_completa 5
adb shell "md5sum '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/pista.m4a' '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/voz.m4a'; ls -la '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba'; grep -o '.seis.:{[^}]*}' '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/alex.json'"
adb logcat -d | grep -E "FATAL|Fatal signal|ANR in|lowmemorykiller.*chpcormus" -A14 | head -120 > $S/fallas.txt; echo FALLAS; cat $S/fallas.txt
