mkdir -p salida
P=co.jose.chepevideo
adb install -r -g proyecto/app/build/outputs/apk/debug/app-debug.apk || adb install -r -g --abi arm64-v8a proyecto/app/build/outputs/apk/debug/app-debug.apk
adb install -r proyecto/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb root; sleep 4
D=/sdcard/Android/data/$P/files; U=$(adb shell dumpsys package $P | grep -m1 -o 'userId=[0-9]*' | cut -d= -f2)
adb shell am start -n $P/.MainActivity; sleep 6; adb shell am force-stop $P
adb shell mkdir -p $D
for f in base.mp4 capa.mp4 mudo.mp4 musica.m4a; do adb push $f $D/; done
M=/data/media/0/Android/data/$P/files; adb shell "chown $U $M/*; ls -la $M"
adb shell settings put global hide_error_dialogs 1; adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS; sleep 20
adb logcat -c
adb shell setenforce 0
timeout 1200 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tee salida/resultado.txt
adb logcat -d > salida/log.txt
adb shell screencap -p /sdcard/final.png; adb pull /sdcard/final.png salida/
adb shell ls -la $D
adb pull $D salida/fotos
adb pull /sdcard/Download/MiBarra/ChpVideo salida/videos
exit 0
