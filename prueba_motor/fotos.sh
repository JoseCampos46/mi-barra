set -x
S=/sdcard/Download/MiBarra/ChpDwgDxf
adb install -r a.apk; adb install -r b.apk
adb shell appops set --uid co.jose.chpdwgdxf MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p $S /sdcard/Download/Perfiles_demo
adb push prueba_motor/Montaje_demo.dxf $S/; adb push prueba_motor/DEMO-01.dxf $S/
for f in example_2000 example_2018 sample_2000; do adb push dwg/$f.dwg /sdcard/Download/Perfiles_demo/; done
mkdir -p fotos; foto() { sleep ${2:-3}; adb exec-out screencap -p > fotos/$1.png; }
toque() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb exec-out cat /sdcard/u.xml > u.xml; python3 - "$1" <<'P' > xy
import re,sys
s=open('u.xml',encoding='utf8').read()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s):
    if sys.argv[1] in m[1]: print((int(m[2])+int(m[4]))//2,(int(m[3])+int(m[5]))//2);break
P
echo "toque $1 -> $(cat xy)"; adb shell input tap $(cat xy); }
adb logcat -c
adb shell am start -n co.jose.chpdwgdxf/.MainActivity; foto a1 8
toque "Todas"; foto a2 2
toque "Convertir "; foto a3 15
adb shell input keyevent 4; sleep 1
toque "Convertidos"; foto a4 2
toque "Montaje_demo"; foto a5 4
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*'); echo $W
adb shell input tap 330 1000; foto a6 1
sleep 6; foto a7 0
toque "Todo"; foto a8 1
adb shell input tap 540 1100; foto a9 1
toque "ChpWork"; foto b1 6
toque "Todo"; sleep 1; adb shell input tap 560 1240; sleep 1; toque "Color"; foto b2 2
toque "Azul"; foto b3 2
toque "Enviar"; foto b4 2
adb shell input swipe 500 1500 500 500; sleep 1
toque "PDF"; adb shell input swipe 500 1500 500 500; sleep 1; foto b5 1
adb shell uiautomator dump /sdcard/u.xml; adb exec-out cat /sdcard/u.xml > u.xml; python3 - <<'P' > xy
import re
s=open('u.xml',encoding='utf8').read(); l=[m for m in re.finditer(r'text="Enviar"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s)]
m=l[-1]; print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2)
P
adb shell input tap $(cat xy); foto b6 6
adb shell input keyevent 4; sleep 2
adb shell am start -a android.intent.action.VIEW -n co.jose.miinventor/.VisorDxf -d file://$S/DEMO-01.dxf
adb shell appops set --uid co.jose.miinventor MANAGE_EXTERNAL_STORAGE allow; foto c0 4
adb shell input keyevent 4; adb shell input keyevent 4
adb shell am start -n co.jose.chpdwgdxf/.MainActivity; sleep 3; adb shell input keyevent 4; adb shell input keyevent 4; adb shell am start -n co.jose.chpdwgdxf/.MainActivity; sleep 2
toque "Convertidos"; sleep 1; toque "DEMO-01"; foto c1 3
toque "ChpWork"; foto c2 5
toque "Extruir"; foto c3 6
toque "DONE"; sleep 2; adb shell input tap 540 1320; foto c4 4
toque "Extruir"; foto c5 5
adb pull /sdcard/Download/MiBarra salida_cel; find salida_cel -type f | head -80
adb logcat -d | grep -E "FATAL|AndroidRuntime|co.jose" | grep -v "ActivityTaskManager\|ActivityManager: Start" | tail -80 > fotos/log.txt; tail -40 fotos/log.txt
cp salida_cel/ChpWork/Planos/* fotos/ 2>/dev/null
true
