import subprocess as sp,time,json,re,urllib.request,websocket
PK='co.jose.chpwindows'; R='/storage/emulated/0'
def a(*x,t=120):
    try: r=sp.run(['adb',*x],capture_output=True,text=True,timeout=t); return (r.stdout+r.stderr).strip()
    except Exception as e: return 'ERR '+str(e)
def sh(c): return a('shell',c)
def foto(n): open(n+'.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
N=[0,0]
def ok(n,c,x=''): N[0 if c else 1]+=1; print('PASA ' if c else 'FALLA',n,x if not c else '')
class W:
    def __init__(s):
        for _ in range(30):
            try:
                pid=sh('pidof '+PK).split()[0]; a('forward','tcp:9333','localabstract:webview_devtools_remote_'+pid)
                l=json.load(urllib.request.urlopen('http://127.0.0.1:9333/json',timeout=5)); u=[x for x in l if 'escritorio' in x['url']][0]['webSocketDebuggerUrl']
                s.w=websocket.create_connection(u,suppress_origin=True,timeout=90); s.n=0; return
            except Exception as e: err=e; time.sleep(1)
        raise err
    def j(s,c):
        s.n+=1; s.w.send(json.dumps({'id':s.n,'method':'Runtime.evaluate','params':{'expression':c,'awaitPromise':True,'returnByValue':True}}))
        while True:
            m=json.loads(s.w.recv())
            if m.get('id')==s.n:
                r=m['result']
                return 'EXC '+str(r['exceptionDetails'].get('exception',{}).get('description'))[:300] if 'exceptionDetails' in r else r['result'].get('value')
def abre(): sh('am start -W -n %s/.MainActivity'%PK); time.sleep(4); return W()
def toca(pat,n=12):
    for _ in range(n):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        for m in re.finditer(r'<node [^>]*>',x):
            t=m.group(0); q=re.search(r' text="([^"]*)"',t); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',t)
            if q and b and re.fullmatch(pat,q.group(1),re.I):
                l=list(map(int,b.groups())); sh('input tap %d %d'%((l[0]+l[2])//2,(l[1]+l[3])//2)); return q.group(1)
        time.sleep(1)
    return None
print('android',sh('getprop ro.build.version.sdk')); sh('settings put secure immersive_mode_confirmations confirmed')
print(a('install','vieja.apk')); w=abre()
w.j('''localStorage.setItem('chphoja.libro',JSON.stringify({name:'Gastos',cur:0,sheets:[{name:'Hoja1',cw:{},cells:{'0,0':{v:'Tubo'},'0,1':{v:'12.5'},'1,1':{v:'=B1*2'}}}]}))''')
# el escrito se deja desde la copia de adentro, como lo haría él
w.j("abrirVentana(INTERNAS.find(x=>x.id==='chptexto'))"); time.sleep(4)
print('copia',w.j("(()=>{const f=ventanas[0].fr.contentWindow;f.document.getElementById('content')&&(f.document.getElementById('content').innerHTML='<p>Señor Jaime, pago 5</p>');f.eval('saveNow()');return localStorage.getItem('chptexto.doc')})()"))
time.sleep(1); sh('input keyevent KEYCODE_HOME'); time.sleep(2)
print('encima',a('install','-r','nueva.apk')); w=abre()
for _ in range(40):
    if w.j("typeof guardado==='function'&&guardado('rescatado',false)") is True: break
    time.sleep(1)
time.sleep(2)
l=sh('ls '+R+'/Download/MiBarra/ChpWindows/Rescatado'); ok('rescate al actualizar encima',all(x in l for x in ['Todo_para_Claude.json','Gastos.xlsx','.docx']),l); foto('1_rescate')
w.j('cerrarCaja()'); ok('íconos',w.j("document.querySelectorAll('#lienzo .icono').length")>=14); foto('2_escritorio')
ok('sin permiso avisa',w.j("(async()=>{await abrirExplorador('');return document.querySelector('.vacio').textContent.includes('permiso')})()")); foto('3_permiso')
sh('appops set --uid %s MANAGE_EXTERNAL_STORAGE allow'%PK); time.sleep(2)
w=abre(); w.j('cerrarCaja()')
ok('permiso',w.j('Chp.permisoArchivos()')); print(w.j("pedir('discos').then(r=>JSON.stringify(r))"))
P=R+'/Download/Prueba'
sh(f'mkdir -p "{P}/uno/dos" "{P}/tres"; echo hola > "{P}/uno/a.txt"; echo ñ > "{P}/uno/dos/b ñ.txt"; dd if=/dev/urandom of="{P}/grande.bin" bs=1M count=60')
def ped(op,**d): return w.j("pedir(%s,%s).then(r=>JSON.stringify(r),e=>'ERROR '+e.message)"%(json.dumps(op),json.dumps(d)))
def hay(p): return 'No such' not in sh(f'ls -d "{p}"')
def md(p): return sh(f'md5sum "{p}"').split()[0]
ok('listar',len(json.loads(ped('listar',p=P))['l'])==3)
r=json.loads(ped('copiar',l=[P+'/uno',P+'/grande.bin'],d=P+'/tres')); ok('copiar igual',md(P+'/grande.bin')==md(P+'/tres/grande.bin') and hay(P+'/tres/uno/dos/b ñ.txt'),r)
r=json.loads(ped('copiar',l=[P+'/grande.bin'],d=P+'/tres')); ok('no monta encima',r['l'][0]['a'].endswith('grande (2).bin') and hay(P+'/tres/grande.bin'),r)
r=ped('mover',l=[P+'/uno'],d=P+'/tres'); ok('mover',hay(P+'/tres/uno (2)/a.txt') and not hay(P+'/uno'),r)
ok('devolver',json.loads(ped('devolver',l=json.loads(r)['l']))['n']==1 and hay(P+'/uno/dos/b ñ.txt'))
ok('carpeta dentro de ella',ped('copiar',l=[P+'/uno'],d=P+'/uno/dos').startswith('ERROR'))
ok('renombrar',hay(json.loads(ped('renombrar',p=P+'/uno',n='UNO'))['p']) ); ok('renombrar ocupado',ped('renombrar',p=P+'/UNO',n='tres').startswith('ERROR'))
ok('nombre malo',ped('nueva',p=P,n='a/b').startswith('ERROR'))
for q in [R,R+'/Android',R+'/Download',R+'/DCIM',R+'/Download/MiBarra']: ok('protege '+q,ped('eliminar',l=[q]).startswith('ERROR') and hay(q) or not hay(q))
r=ped('eliminar',l=[P+'/UNO',P+'/grande.bin']); ids=json.loads(r)['ids']; ok('a la papelera',not hay(P+'/UNO') and len(json.loads(ped('papelera'))['l'])==2,r)
w.j('abrirPapelera()'); time.sleep(2); foto('4_papelera')
sh(f'mkdir "{P}/UNO"'); ok('restaurar sin tapar',json.loads(ped('restaurar',ids=ids))['n']==2 and hay(P+'/UNO (2)/dos/b ñ.txt') and hay(P+'/grande.bin'))
ids=json.loads(ped('eliminar',l=[P+'/grande.bin']))['ids']; ok('vaciar una',json.loads(ped('vaciar',ids=ids))['n']==1 and len(json.loads(ped('papelera'))['l'])==0)
ok('buscar sin tilde',len(json.loads(ped('buscar',p=P,q='B Ñ'))['l'])>=2); ok('propiedades',json.loads(ped('propiedades',l=[P]))['archivos']>=5,ped('propiedades',l=[P]))
sh(f'cp /data/local/tmp/x.png "{P}/"'); a('push','2_escritorio.png',P+'/foto.png'); ok('miniatura',len(json.loads(ped('mini',p=P+'/foto.png'))['i'])>500)
w.j('ventanas.slice().forEach(cerrarVentana)'); w.j(f"abrirExplorador('{P}')"); time.sleep(3); foto('5_explorador')
print(a('install','texto.apk')); sh('input keyevent KEYCODE_WAKEUP')
e=w.j(f"Chp.abrirArchivo('{P}/tres/uno/a.txt','com.chepe.chptexto',false)"); time.sleep(5); f=sh('dumpsys activity activities | grep -E "ResumedActivity" | head -2'); ok('abre el txt en ChpTexto','chptexto' in f,e+f); foto('6_texto')
d=sh('ls '+R+'/Download/MiBarra/ChpWindows/Rescatado/*.docx').split('\n')[0]; w=abre(); w.j(f"Chp.abrirArchivo('{d}','com.chepe.chptexto',false)"); time.sleep(5); foto('7_rescatado_en_ChpTexto')
sh('appops set --uid %s REQUEST_INSTALL_PACKAGES allow'%PK); time.sleep(2); w=abre(); w.j('abrirActualizar()'); time.sleep(12)
print('lista',w.j("ACT.l.length+' '+ACT.sin+' '+JSON.stringify(ACT.l.filter(a=>a.cel||a.n==='ChpObra').map(a=>[a.n,a.cel,a.git,a.nueva]))")); foto('8_actualizar')
ok('lista de apps',w.j('ACT.l.length')==72); w.j("hacerActu(ACT.l.filter(a=>a.n==='ChpObra'||a.n==='ChpMente'))")
for k in range(2):
    t=toca('Install|Instalar|Update|Actualizar|Continue',25); print('confirmó',t); 
    if k==0: foto('9_confirma')
    time.sleep(6)
time.sleep(4); print(w.j('JSON.stringify(ACT.est)')); ok('instaló ChpObra','com.chepe.chpobra' in sh('pm list packages')); ok('instaló ChpMente','chpmente' in sh('pm list packages')); foto('10_listo')
sh('settings put system accelerometer_rotation 1'); a('emu','sensor','set','acceleration','9.8:0:0'); time.sleep(5); ok('giró',w.j('innerWidth>innerHeight')); w.j('cascada()'); time.sleep(1); foto('11_acostado'); ok('acostado sin desborde',w.j('document.documentElement.scrollWidth<=innerWidth'))
a('emu','sensor','set','acceleration','0:9.8:0'); time.sleep(4); ok('volvió a parado con las ventanas adentro',w.j('innerWidth<innerHeight&&ventanas.every(v=>v.w.offsetLeft+v.w.offsetWidth<=innerWidth+4)'))
w.j('H.minimizar()'); time.sleep(2); ok('minimiza sin cerrar',sh('pidof '+PK)!='')
print(a('install','apps44.apk')); sh('am start -W -n co.jose.chepeinstalador/.MainActivity'); time.sleep(8); toca('.*Buscar app.*'); sh('input text obra'); time.sleep(2); sh('uiautomator dump /sdcard/u.xml'); ok('ChpApps v44 muestra ChpObra','ChpObra' in sh('cat /sdcard/u.xml')); foto('12_chpapps')
print('CRASH[',sh('logcat -d -b crash')[-1500:],']'); print('TOTAL pasa',N[0],'falla',N[1])
