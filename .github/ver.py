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
T='¡Atención, Cali!\n¿Por qué la vendo?\n¡Está como nueva!\nUn mes de uso, y tiene garantía.\nSolo recibo dinero en efectivo.'
def punto(clase,n,txt):   # toca una palabra dentro del texto, por su renglón
    pass
time.sleep(20); d(a('install','-r','-g','ChpVoz/app/build/outputs/apk/debug/app-debug.apk').decode())
a('shell','am','start','-n',P+'/.MainActivity'); time.sleep(4); foto('v01_vacia'); a('shell','am','force-stop',P)
X=T.replace('\n','&#10;')
open('chp.xml','w').write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"texto\">{X}</string><string name=\"textoSeco\">{X}</string><boolean name=\"secoApp\" value=\"false\" /><float name=\"dur\" value=\"11\" /><string name=\"nombre\">Voz Atencion Cali prueba</string></map>")
for f,q in (('seco.wav','files/seco.wav'),('ultimo.m4a','files/ultimo.m4a'),('chp.xml','shared_prefs/chp.xml')):
    a('push',f,'/data/local/tmp/'+f); a('shell','chmod','644','/data/local/tmp/'+f); a('shell','run-as',P,'mkdir','-p','shared_prefs'); a('shell','run-as',P,'cp','/data/local/tmp/'+f,q)
a('push','Musica_prueba.mp3','/sdcard/Music/Musica_prueba.mp3'); a('shell','am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d','file:///sdcard/Music/Musica_prueba.mp3')
a('shell','am','start','-n',P+'/.MainActivity'); time.sleep(4); foto('v02_principal'); d(a('shell','run-as',P,'ls','-l','files').decode())
toca('Poner eco'); time.sleep(3); foto('v03_eco')
def caja(t):
    for m in re.finditer(r'<node[^>]*>',nodos()):
        if t in m.group(0): return list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',m.group(0)).group(1))))
b=caja('¡Atención'); d('letras '+str(b)); alto=(b[3]-b[1])/5
def pal(ren,fr): a('shell','input','tap',str(int(b[0]+fr*(b[2]-b[0]))),str(int(b[1]+alto*(ren+.4)))); time.sleep(1.2)
pal(0,.29); foto('v04_cali'); toca('Play'); time.sleep(5); foto('v05_sonando'); time.sleep(14)
pal(2,.38); toca('Eco susurrado'); pal(4,.68); toca('Golpe'); toca('Oír palabra'); foto('v06_tres'); toca('Después'); time.sleep(2); toca('Listo'); time.sleep(8); foto('v07_vuelve')
d(a('shell','run-as',P,'cat','shared_prefs/chp.xml').decode()); toca('Play'); time.sleep(2); foto('v08_play'); toca('Stop')
toca('Mi voz en mis apps'); time.sleep(2); foto('v09_apps'); toca('Video'); time.sleep(3); foto('v10_guardado'); toca('Cerrar'); 
toca('Voz y música'); 
for m in re.finditer(r'<node[^>]*>',nodos()):
    n=m.group(0)
    if '\n' in n and 'DJ' in n or '&#10;DJ' in n:
        q=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1)))); a('shell','input','tap',str((q[0]+q[2])//2),str((q[1]+q[3])//2)); time.sleep(3); break
foto('v11_musica'); toca('Musica_prueba'); time.sleep(12); foto('v12_unida')
a('shell','am','force-stop',P); a('shell','am','start','-n',P+'/.MainActivity'); time.sleep(4); toca('Leer y grabar'); time.sleep(3); foto('v13_leyendo'); time.sleep(3); toca('Listo'); time.sleep(5); foto('v14_silencio'); toca('Entendido'); toca('La app lo lee'); foto('v15_app_lee')
a('shell','am','start','-n',P+'/.MainActivity','--ez','cuna','true'); time.sleep(3); foto('v16_cuna')
d(a('shell','ls','-lR','/sdcard/Download/MiBarra').decode())
for f in a('shell','find','/sdcard/Download/MiBarra','-name','*.m4a').decode().strip().split('\n'):
    if f: open('fotos/'+re.sub(r'\W+','_',f.split('/')[-1][:-4])+'.m4a','wb').write(a('exec-out',"cat '"+f+"'"))
d(a('shell','run-as',P,'cat','files/que_paso.txt').decode()); d(a('shell','logcat','-d','-b','crash').decode()[-4000:])
