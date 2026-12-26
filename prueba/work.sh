. prueba/comun.sh; A=co.jose.miinventor; ESP=0.5; adb shell wm size 720x1640; adb shell wm density 320; sleep 2
adb install -r work.apk; adb shell mkdir -p /sdcard/Download/MiBarra/ChpDwgDxf; adb push prueba/dxf/. /sdcard/Download/MiBarra/ChpDwgDxf/ >/dev/null
mm() { ver; python3 prueba/mm.py "$@" > xy; echo "MM $* -> $(cat xy)" >> fotos/pasos.txt; adb shell input tap $(cat xy); sleep 0.7; }
ar() { ver; python3 prueba/mm.py $1 $2 > xy; python3 prueba/mm.py $3 $4 > xz; adb shell input swipe $(cat xy) $(cat xz) 700; sleep 0.8; }
esc() { adb shell input text "$1"; sleep 0.4; }
tec() { for k in "$@"; do ver; python3 prueba/busca.py "$k" 0 > xy; [ -s xy ] && adb shell input tap $(cat xy) || echo "TECLA $k -> " >> fotos/pasos.txt; done; sleep 0.5; }
adb logcat -c; adb shell am start -W -n $A/.PlanoActivity | grep Total | tee -a fotos/pasos.txt; foto w01 3
# INSERT por nombre
toque "⌨"; tec ABC; esc "insert%spx-101"; foto w02 1; toque ENTER; foto w03 1; toque "BUSCARLA"; foto w04 3; toque "USE THIS FOLDER"; toque "ALLOW"; foto w05 3
mm 0 0; foto w06 1; toque FINALIZAR
toque Modificar; toque ROTATE; mm 35 6; foto x01 1; tec 9 0 ENTER; foto x02 1; toque FINALIZAR
toque Cotas; toque Dibujar; toque LINE; mm 0 -10; mm 40 12; toque "⌨"; tec 5 0 "&lt;" 2 7 0 ENTER; foto x03 1; toque FINALIZAR; toque Todo
toque Modificar; toque COPY; ar 35 95 35 150; foto x04 1; toque FINALIZAR; toque Modificar
adb shell input swipe 600 1380 100 1380 200; sleep 1; toque ERASE; mm 40 -20; foto x05 1; toque "1   *"; foto x06 1; toque FINALIZAR; toque Deshacer; foto x07 1
toque Cotas; toque Ángulo; mm 20 1; mm 40 -20; foto x08 1; tec 6 0 ENTER; foto x09 1; toque FINALIZAR; toque Menú; toque "*Aprender (videos)"; foto x10 1
adb logcat -d | grep -A25 "FATAL EXC\|ANR in" | head -80 > fotos/logw.txt
true
