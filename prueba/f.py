exec(open('prueba/p.py').read().split("print('android'")[0])
for f in ['w11.apk','w12.apk','c43.apk','c44.apk']: print(f,a('install','-r',f).split('\n')[-1])
print(sh('dumpsys package co.jose.chpwindows | grep versionName'),sh('dumpsys package co.jose.chepeinstalador | grep versionName'))
sh('am start -W -n %s/.MainActivity'%PK); time.sleep(15); foto('f1'); print('vivo',sh('pidof '+PK),'CRASH[',sh('logcat -d -b crash')[-800:],']')
