
import subprocess as sp,time
def a(*x):
    r=sp.run(['adb',*x],capture_output=True,text=True); return (r.stdout+r.stderr).strip()
print(a('install','a.apk')); a('shell','appops set --uid co.jose.chpchequeo MANAGE_EXTERNAL_STORAGE allow; appops set co.jose.chpchequeo GET_USAGE_STATS allow')
a('shell','am start -W -n co.jose.chpchequeo/.MainActivity'); time.sleep(5); a('shell','input tap 540 295'); time.sleep(25)
open('final.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
print('version',a('shell','dumpsys package co.jose.chpchequeo | grep versionName')); print('CRASH[',a('shell','logcat -d -b crash'),']')
