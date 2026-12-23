S=salida; mkdir -p $S; F(){ sleep ${2:-2}; adb exec-out screencap -p > $S/$1.png; }
P=co.jose.chpcormus; adb root; sleep 3; adb wait-for-device
adb install -r -g app.apk; adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow; adb shell settings put system screen_off_timeout 1800000; adb shell dumpsys deviceidle whitelist +$P
adb push "prueba/Cancion de prueba.mp3" /sdcard/Music/; adb shell content call --uri content://media/ --method scan_volume --arg external_primary >/dev/null; adb logcat -c
toca(){ python3 - "$1" "${2:-0}" <<'Q'
import subprocess,re,sys
subprocess.run('adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1',shell=True)
s=open('u.xml',encoding='utf8').read()
m=[x for x in re.findall(r'text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s) if sys.argv[1] in x[0].replace('&#10;',' ')]
if not m: print('NO ESTA:',sys.argv[1]); sys.exit(1)
_,a,b,c,d=m[int(sys.argv[2])]; subprocess.run(f'adb shell input tap {(int(a)+int(c))//2} {(int(b)+int(d))//2}',shell=True); print('toque',sys.argv[1])
Q
}
espera(){ for i in $(seq 1 $2); do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "$1" && { echo "salio: $1 ($i)"; return; }; sleep 3; done; echo "NO SALIO: $1"; }
mem(){ adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|TOTAL RSS|TOTAL:" | head -2; }
adb shell am start -n $P/.MainActivity; F 01_principal 4
adb shell am start -n $P/.MainActivity --es ruta "'/sdcard/Music/Cancion de prueba.mp3'"; F 03_partes_vacia 4
toca "Un pedazo"; F 04_pedir 2; toca "Empezar"; sleep 14; F 05_sacando 1; mem; sleep 10; mem
espera "Listo el pedazo" 60; F 06_listo 1; toca "Oírlo"; F 07_sonando 4
toca "Solo" 1; F 08_solo 1; adb shell dumpsys audio | grep -m2 "$P.*state:started"
toca "Stop"; sleep 1; toca "Solo" 1; toca "🔊" 0; toca "Guardar"; F 09_guardar 2; toca "La mezcla como"; sleep 1; toca "GUARDAR" || toca "Guardar"; espera "Guardado en" 30; F 10_guardado 1; toca "Entendido" || toca "ENTENDIDO"
toca "Sacar todo"; F 11_sacar_todo 2; toca "Sacar todo" 2 || toca "SACAR TODO"; F 12_alex 8
# se corta a la mitad, como cuando el Xiaomi cierra la app
sleep 12; adb shell "ls -la /data/data/$P/files/seis_*"; adb shell am force-stop $P; sleep 2; adb shell am start -n $P/.MainActivity; F 13_volvio 3; toca "Más" || true; F 14_mas 2; adb shell input keyevent 4
toca "Partes"; sleep 2; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | grep -o "En la fila[^\"]*\|🧠[^\"]*" | head
adb shell am start-foreground-service -n $P/.ServicioAlex; F 15_retomo 6; adb shell "ls -la /data/data/$P/files/seis_*"
for i in $(seq 1 60); do adb shell "test -f '/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba/partes.json'" && break; sleep 4; done; F 16_completa 5
toca "Play"; F 17_completa_suena 4; toca "Stop"
adb shell "ls -laR /sdcard/Download/MiBarra/ChpCorMus /sdcard/Music; ls -la /data/data/$P/files"
adb shell cat /data/data/$P/shared_prefs/chp.xml; adb shell "cat /sdcard/Download/MiBarra/ChpCorMus/que_paso.txt"
adb pull "/sdcard/Download/MiBarra/ChpCorMus/Cancion de prueba" $S/partes; adb pull /sdcard/Music/ChpCorMus $S/musica
adb shell am start -n $P/.MainActivity; F 18_principal 3; toca "Editar"; F 19_editor 5
adb logcat -d | grep -E "FATAL|Fatal signal|ANR in|lowmemorykiller.*chpcormus" -A14 | head -120 > $S/fallas.txt; echo FALLAS; cat $S/fallas.txt
