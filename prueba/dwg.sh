. prueba/comun.sh; A=co.jose.chpdwgdxf; adb shell wm size 720x1640; adb shell wm density 320; sleep 2
adb install -r dwg.apk; adb push lib/Librería /sdcard/Download/ >/dev/null; adb shell appops set $A MANAGE_EXTERNAL_STORAGE allow; adb shell pm grant $A android.permission.POST_NOTIFICATIONS
adb logcat -c; adb shell am start -W -n $A/.MainActivity | grep Total | tee -a fotos/pasos.txt; foto d01 5
toque Puertas; foto d02 3; toque "☰  Detalles"; foto d03 2; toque "Peso*"; foto d04 1; toque "▦  Imágenes"; adb shell input swipe 350 1300 350 300 200; foto d05 2
toque "☰  Detalles"; toque "Nombre*"; toque "▦  Imágenes"; foto d05b 1; toque "Muestra 2000"; foto d06 12; adb shell input keyevent 4; foto d07 2
largo "Muestra 2004"; toque "PX-34*"; foto d08 1; toque "Convertir*"; foto d09 1; toque "CONVERT*"; toque "SOLO LOS*"; foto d10 9; toque Inicio; foto d11 2
toque Puertas; foto d11b 3; toque Atrás; toque Atrás; foto d12 1; toque Buscar; adb shell input text "ventan"; foto d13 2; toque "Quitar la búsqueda"; toque Buscar; adb shell input text "px%s341"; foto d14 2; adb shell input keyevent 4; adb shell input keyevent 4; sleep 1
adb push lib/nuevo.dwg "/sdcard/Download/Librería/Vitrinas/PX-999.dwg" >/dev/null; toque Actualizar; foto d15 2
toque Menú; foto d16 1; toque "☑  Marcar*"; foto d17 2; adb shell input keyevent 4; sleep 1; toque Menú; toque "*Convertidos"; foto d18 1
adb shell am force-stop $A; adb shell am start -W -n $A/.MainActivity | grep Total | tee -a fotos/pasos.txt; foto d19 1
adb logcat -d | grep -E "FATAL|ANR in" | tail -100 > fotos/logd.txt; adb logcat -d | grep -A25 "FATAL EXC" | head -60 >> fotos/logd.txt
true
