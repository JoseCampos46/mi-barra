. prueba/comun.sh; A=co.jose.miinventor; ESP=0.5; adb shell wm size 720x1640; adb shell wm density 320; sleep 2
adb install -r work.apk; adb shell mkdir -p /sdcard/Download/MiBarra/ChpDwgDxf; adb push prueba/dxf/. /sdcard/Download/MiBarra/ChpDwgDxf/ >/dev/null
mm() { ver; python3 prueba/mm.py "$@" > xy; echo "MM $* -> $(cat xy)" >> fotos/pasos.txt; adb shell input tap $(cat xy); sleep 0.7; }
ar() { ver; python3 prueba/mm.py $1 $2 > xy; python3 prueba/mm.py $3 $4 > xz; adb shell input swipe $(cat xy) $(cat xz) 700; sleep 0.8; }
esc() { adb shell input text "$1"; sleep 0.4; }
tec() { for k in "$@"; do ver; python3 prueba/busca.py "$k" 0 > xy; [ -s xy ] && adb shell input tap $(cat xy) || echo "TECLA $k -> " >> fotos/pasos.txt; done; sleep 0.5; }
adb logcat -c; adb shell am start -W -n $A/.PlanoActivity | grep Total | tee -a fotos/pasos.txt; foto w01 3
# INSERT por nombre
toque "⌨"; tec ABC; esc "insert%spx-101"; foto w02 1; toque ENTER; foto w03 1; toque "BUSCARLA"; foto w04 3; toque "USE THIS FOLDER"; toque "ALLOW"; foto w05 3
mm 0 0; foto w06 1; toque FINALIZAR; foto w07 1
# Vidrio sencillo de 6 y Separar 0,2
toque Vidrio; foto w08 1; toque "6"; toque Listo; mm 120 0; toque FINALIZAR; foto w09 1
toque Amarres; toque Separar; mm 117 60; mm 70 100; foto w10 1; tec ENTER; foto w11 1; toque FINALIZAR
# cuadro de operaciones: 6 por 5
mm 73 130; foto w12 1; toque Espesor; foto w13 1; tec 5 ENTER; foto w14 1
toque "Vidrio"; toque Laminado; toque "4+4"; foto w15 1; toque Cambiar; foto w16 1; toque "Quitar Separada*"; foto w17 1; toque "2   *"; toque "Cerrar el cuadro"
# rectángulos, línea y Centrar
toque Dibujar; toque RECTANG; mm -110 -100; tec 3 0 ENTER 6 0 ENTER; mm 10 -100; tec 5 0 ENTER 8 0 ENTER; foto w18 1; toque LINE; mm -40 -110; mm -37 -10; toque FINALIZAR; toque Amarres; toque Centrar; mm -38.5 -60; mm -95 -100; mm 35 -100; foto w19 1; toque FINALIZAR
# círculo amarrado y acotar
toque Dibujar; toque CIRCLE; mm -95 -70; tec 1 2 . 7 ENTER; toque FINALIZAR; foto w20 1; toque Cotas; toque Acotar; mm -80 -50; mm 10 -50; foto w21 1; tec 1 0 0 ENTER; foto w22 1; toque FINALIZAR
toque Operac.; foto w23 1; toque "Círculo 1"; foto w24 1; toque "Centro en X"; foto w24b 1; tec 2 0 ENTER; foto w25 1; toque "Cerrar el cuadro"
# Modificar un perfil
mm 35 6; foto w26 1; toque Modificar; toque "CREAR"; toque Cotas; toque Acotar; mm 70 60; foto w28 1; toque "Solo el largo"; tec 1 5 0 ENTER; foto w29 1; toque "Guardar perfil"; toque "Guardar perfil"; foto w31 2; toque "1   *"; foto w32 1
toque Deshacer; foto w32b 1; toque Rehacer
toque FINALIZAR; foto w33 1; toque GUARDAR; foto w34 1
toque Dibujar; toque INSERT; foto w35 2; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1; toque Menú; toque "*Enviar o imprimir (carta)"; sleep 2; adb shell input swipe 350 1300 350 300 300; foto w37 1; adb shell input keyevent 4; sleep 1
toque Modificar; toque ERASE; mm -110 -60; foto w38 1; toque "1   *"; foto w38b 1; toque FINALIZAR; toque Deshacer
toque Menú; toque "*Plano nuevo"; foto w39 1; toque "2   *"; toque Menú; toque "*Abrir plano"; foto w39b 1; toque "*Plano 2*"; foto w39c 2
toque Modificar; toque MOVE; ar 35 6 -40 40; foto w42 1; toque ROTATE; mm -30 46; tec 9 0 ENTER; foto w43 1; toque FINALIZAR
adb shell am force-stop $A; adb shell am start -W -n $A/.PlanoActivity | grep Total | tee -a fotos/pasos.txt; foto w50 2
adb shell am start -n $A/.NucleoActivity; foto w51 3
adb logcat -d | grep -A25 "FATAL EXC\|ANR in" | head -80 > fotos/logw.txt
true
