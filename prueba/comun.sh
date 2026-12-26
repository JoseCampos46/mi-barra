mkdir -p fotos
tap() { adb shell input tap $1 $2; sleep ${3:-1}; }
foto() { sleep ${2:-2}; adb exec-out screencap -p > fotos/$1.png; }
ver() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > u.xml; }
toque() { ver; python3 prueba/busca.py "$1" "${2:-0}" > xy; echo "TOQUE $1 -> $(cat xy)" | tee -a fotos/pasos.txt; if [ -s xy ]; then M=0; adb shell input ${3:-tap} $(cat xy) $4; else M=$((M+1)); [ $M -gt 4 ] && { foto zz_paro 0; adb logcat -d | grep -A25 "FATAL EXC" | head -60 > fotos/logp.txt; exit 0; }; fi; sleep ${ESP:-0.7}; }
largo() { ver; python3 prueba/busca.py "$1" 0 > xy; echo "LARGO $1 -> $(cat xy)" | tee -a fotos/pasos.txt; [ -s xy ] && adb shell input swipe $(cat xy) $(cat xy) 900; sleep 0.8; }
