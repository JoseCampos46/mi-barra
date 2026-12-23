#!/bin/bash
S=salida; mkdir -p $S; F(){ sleep ${2:-2}; adb exec-out screencap -p > $S/$1.png; }
adb root; sleep 3; adb wait-for-device
for a in inicio boton radio notas alex falso; do adb install -r -g $a.apk > $S/inst_$a.txt 2>&1; tail -1 $S/inst_$a.txt; done
for p in co.jose.chpinicio co.jose.chpboton co.jose.chpalex co.jose.chpnotas co.jose.chpradio; do adb shell appops set $p SYSTEM_ALERT_WINDOW allow; adb shell appops set $p GET_USAGE_STATS allow; adb shell appops set $p WRITE_SETTINGS allow; adb shell appops set $p MANAGE_EXTERNAL_STORAGE allow; done
adb shell settings put system screen_off_timeout 1800000
adb shell cmd role add-role-holder android.app.role.HOME co.jose.chpinicio; adb shell cmd package set-home-activity co.jose.chpinicio/co.jose.mibarra.InicioActivity
# contactos, música y lugares
con(){ adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:s:x --bind account_name:s:x; adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$1 --bind mimetype:s:vnd.android.cursor.item/name --bind "data1:s:$2"; adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$1 --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:$3; }
con 1 "'Maria Doly'" 3001112233; con 2 "'Jose Campos'" 3004445566
adb shell content query --uri content://com.android.contacts/data/phones --projection display_name:data1
for i in 1 2 3; do ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((300*i)):duration=30" -b:a 192k c$i.mp3; done
adb shell "mkdir -p '/sdcard/Music/Dario Gomez' '/sdcard/Music/Musica Rock' /sdcard/Download/MiBarra/GPS"
for i in 1 2 3; do adb push c$i.mp3 "/sdcard/Music/Dario Gomez/Cancion $i.mp3"; adb push c$i.mp3 "/sdcard/Music/Musica Rock/Roca $i.mp3"; done
printf 'MIS LUGARES\n\n1. Casa Doly\n   Calle 1\n   https://maps.google.com/?q=3.450000,-76.530000\n\n' > ml.txt; adb push ml.txt "/sdcard/Download/MiBarra/GPS/Mis lugares.txt"
adb logcat -c
adb shell input keyevent 3; F 01_inicio_dormido 6
adb shell settings put secure enabled_accessibility_services co.jose.chpboton/co.jose.mibarra.BarraService:co.jose.chpalex/co.jose.chpalex.AccesoService; adb shell settings put secure accessibility_enabled 1; sleep 4
adb shell am start -n co.jose.chpalex/.DespertarActivity; sleep 3
adb shell input keyevent 3; F 02_inicio_despierto 5
toca(){ python3 - "$1" "${2:-1}" <<'P'
import subprocess,re,sys,time
subprocess.run('adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1',shell=True)
s=open('u.xml',encoding='utf8').read()
m=[x for x in re.findall(r'text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s) if x[0].strip()==sys.argv[1] or (sys.argv[1].startswith('~') and sys.argv[1][1:] in x[0])]
if not m: print('NO ESTA:',sys.argv[1]); sys.exit()
_,a,b,c,d=m[0]; x,y=(int(a)+int(c))//2,(int(b)+int(d))//2
if sys.argv[2]=='2': subprocess.run(f'adb shell "input tap {x} {y}; input tap {x} {y}"',shell=True)
else: subprocess.run(f'adb shell input tap {x} {y}',shell=True)
print('toque',sys.argv[1],x,y)
P
}
toca "Ahora no"; sleep 2; toca "Ahora no"; sleep 1; toca "~Buscar"; sleep 2; F 03_buscar 3; adb shell input text alex; F 03b_buscar_alex 3; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
toca Chp; F 04_chp 3; toca "~sin escribir"; adb shell input text gps; F 04b_chp_gps 3; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
toca "⚡"; F 05_panel 3; toca Linterna; F 06_linterna 3; adb shell input keyevent 4; sleep 1; adb shell input keyevent 3; sleep 2
adb shell am broadcast -a co.jose.mibarra.BARRA >/dev/null
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | cut -dx -f1)
Y=$(adb shell dumpsys window windows | grep -A30 "co.jose.chpboton" | grep -m1 -oE "frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]" | tail -1); echo "pestaña $Y"; adb shell dumpsys window windows | grep -E "Window #|frame=" | head -40 > $S/ventanas.txt
YY=$(echo $Y | grep -oE "[0-9]+" | sed -n 2p); adb shell input swipe 4 $((YY+60)) 400 $((YY+60)) 250; F 07_menu_boton 3
adb shell input keyevent 4; adb shell input keyevent 3; sleep 2
toca ChpAjustes 1; F 08_un_toque 1; 
adb shell input keyevent 3; sleep 1; toca "~ChpApagar" 2; F 09_apagar 3; adb shell input keyevent 4; adb shell input keyevent 3
orden(){ echo "== $1"; adb shell am start-foreground-service -n co.jose.chpalex/.AlexService --es orden "'$1'" >/dev/null; sleep ${2:-9}; }
orden "póngale un mensaje a Dolly de que no hay la medicina" 14; F 10_mensaje 1
orden "Alex mándele un mensaje a José Campos que debe ir temprano a la casa" 14; F 11_mensaje2 1
orden "Alex póngame música de Darío Gómez" 9; F 12_musica 1; adb shell dumpsys media.audio_flinger | grep -iE "active|standby" | head -5; adb shell dumpsys audio | grep -i chpalex | head -5
orden "Alex siguiente" 6; adb shell dumpsys notification --noredact | grep -A2 "android.title" | grep -iE "Cancion|Alex" | head; orden "Alex pare la música" 5
orden "Alex póngame música rock" 8; orden "Alex pare la música" 4
orden "Alex hágame la lista arroz dos libras, panela, huevos una docena" 9; F 13_lista 1
orden "Alex el arroz a 3200" 7; orden "Alex cuánto llevo" 6; F 14_total 1
orden "Alex la panela a tres mil quinientos" 7; orden "Alex agregue café a la lista" 7; orden "Alex quite los huevos" 7; F 14b_cambios 1; orden "Alex mándele la lista a Doly" 14; F 15_lista_enviada 1
orden "Alex anote que la ventana mide 1 metro con 20" 7
orden "Alex tome nota" 7; orden "el lunes hay que comprar 12 tubos de 3 pulgadas" 6; orden "listo" 9; F 16_nota 1
orden "Alex lléveme a la casa de Doly" 8; F 17_gps 1; adb shell dumpsys activity activities | grep -iE "google.navigation|dat=" | head -5
adb shell run-as co.jose.chpnotas ls files 2>/dev/null; adb shell "ls -la /data/data/co.jose.chpnotas/files/notas /data/data/co.jose.chpnotas/files/listas; cat /data/data/co.jose.chpnotas/files/notas/*; cat /data/data/co.jose.chpnotas/files/listas/*" | tee $S/notas.txt
adb shell am start -n co.jose.chpnotas/co.jose.mibarra.ComprasAlias; F 18_chpcompras 4
adb shell am start -n co.jose.chpradio/co.jose.mibarra.RadioRelojAlias; F 19_radioreloj 5; adb shell input keyevent 4
adb shell input keyevent 3; F 20_final 4
adb logcat -d -s FALSO:I > $S/enviados.txt; adb logcat -d | grep -E "FATAL|AndroidRuntime|ANR in" -A12 | head -150 > $S/fallas.txt
cat $S/enviados.txt; echo FALLAS; cat $S/fallas.txt
