import subprocess as s, time, re, os
os.makedirs('fotos',exist_ok=True); P='co.jose.chpvoz'; L=open('fotos/registro.txt','w')
def a(*x,**k): r=s.run(['adb',*x],capture_output=True,**k); return r.stdout
def d(t): print(t); L.write(t+'\n'); L.flush()
def foto(n): open(f'fotos/{n}.png','wb').write(a('exec-out','screencap','-p'))
def nodos():
    for _ in range(4):
        a('shell','uiautomator','dump','/sdcard/u.xml'); x=a('exec-out','cat','/sdcard/u.xml').decode('utf8','ignore')
        if '<node' in x: return x
        time.sleep(1)
    return ''
def toca(t):
    for m in re.finditer(r'<node[^>]*>',nodos()):
        n=m.group(0)
        if t in n:
            b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1)))); a('shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2)); time.sleep(1.5); return True
    d('NO VI '+t); return False
time.sleep(20); d(a('install','-r','-g','ChpVoz/app/build/outputs/apk/debug/app-debug.apk').decode())
a('push','ultimo.m4a','/data/local/tmp/ultimo.m4a'); a('shell','chmod','644','/data/local/tmp/ultimo.m4a')
a('shell','am','start','-n',P+'/.MainActivity'); time.sleep(4); foto('v1')
a('shell','run-as',P,'cp','/data/local/tmp/ultimo.m4a','files/ultimo.m4a'); d(a('shell','run-as',P,'ls','-l','files').decode())
toca('Grabar'); time.sleep(3); foto('v2_texto'); a('shell','input','tap','537','2050'); time.sleep(3); foto('v3_otro'); a('shell','input','tap','198','2050'); time.sleep(3); toca('Mis tomas'); foto('v4_tomas'); toca('Entendido')
a('shell','am','start','-n',P+'/.MainActivity','--ez','cuna','true'); time.sleep(3); foto('v5_cuna')
toca('Usar el audio creado'); time.sleep(5); foto('v6_hecha'); time.sleep(6); toca('Eco al final'); time.sleep(12); foto('v7_eco'); toca('Guardar'); time.sleep(3); foto('v8_guardada')
d(a('shell','ls','-lR','/sdcard/Download/MiBarra').decode()); f=a('shell','find','/sdcard/Download/MiBarra','-name','*.m4a').decode().strip().split('\n')[0]
if f: open('fotos/cuna.m4a','wb').write(a('exec-out',"cat '"+f+"'"))
d(a('shell','logcat','-d','-b','crash').decode()[-3000:])
