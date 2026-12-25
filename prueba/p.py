import subprocess as sp, json, time, urllib.request, websocket, os, traceback
def sh(*a): return sp.run(['adb','shell',*a],capture_output=True,text=True).stdout.strip()
def adb(*a): return sp.run(['adb',*a],capture_output=True,text=True)
P='co.jose.chpchequeo'; W=None; N=0; bien=mal=0
def ok(n,c,x=''):
    global bien,mal
    if c: bien+=1
    else: mal+=1
    print('OK   ' if c else 'FALLA',n,str(x)[:300])
def abrir():
    global W
    sh('am','start','-W','-n',P+'/.MainActivity'); time.sleep(4)
    adb('forward','tcp:9222','localabstract:webview_devtools_remote_'+sh('pidof',P))
    for _ in range(20):
        try: u=json.load(urllib.request.urlopen('http://localhost:9222/json'))[0]['webSocketDebuggerUrl']; break
        except Exception: time.sleep(1)
    W=websocket.create_connection(u,suppress_origin=True,timeout=400)
def js(e):
    global N; N+=1
    W.send(json.dumps({'id':N,'method':'Runtime.evaluate','params':{'expression':e,'awaitPromise':True,'returnByValue':True}}))
    while True:
        r=json.loads(W.recv())
        if r.get('id')==N: return r['result']['result'].get('value',r['result'])
def pedir(q,d={}): return json.loads(js('pedir(%s,%s).then(r=>JSON.stringify({ok:r}),e=>JSON.stringify({mal:String(e)}))'%(json.dumps(q),json.dumps(d))))
def foto(n): open(n+'.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
try:
    print(adb('install','a.apk').stdout, adb('install','sz.apk').stdout)
    sh('appops','set','--uid',P,'MANAGE_EXTERNAL_STORAGE','allow'); sh('appops','set',P,'GET_USAGE_STATS','allow'); sh('settings','put','global','verifier_verify_adb_installs','0')
    S='/sdcard/'
    sh('mkdir -p /sdcard/DCIM /sdcard/Movies "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent" /sdcard/Android/media/com.whatsapp/WhatsApp/Databases /sdcard/Download/MiBarra/x')
    sh('screencap -p /sdcard/DCIM/foto.png; sleep 2')
    sh('cp /sdcard/DCIM/foto.png "/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/otra.png"; cp /sdcard/DCIM/foto.png /sdcard/Download/MiBarra/x/foto.png')
    sh('sleep 1; dd if=/dev/urandom of=/sdcard/Movies/a.mp4 bs=1m count=60; sleep 2; cp /sdcard/Movies/a.mp4 /sdcard/Download/b.mp4; cp /sdcard/Movies/a.mp4 /sdcard/Download/c.mp4; printf X | dd of=/sdcard/Download/c.mp4 bs=1 seek=30000000 conv=notrunc')
    sh('cp /sdcard/Movies/a.mp4 /sdcard/Android/media/com.whatsapp/WhatsApp/Databases/msgstore.db.crypt14')
    abrir(); foto('0')
    print('permisos',js('A.permisos()'))
    js('chequear().then(()=>1)'); foto('1')
    R=json.loads(js('JSON.stringify(R)')); p=R['partes']; print('PARTES',json.dumps(p,ensure_ascii=False))
    ok('partes',p['nucleos']>0 and p['ram']>0); a=R['archivos']
    print('GRUPOS',json.dumps(a['grupos'],ensure_ascii=False))
    ok('copias=2 (sin contar MiBarra)',a['copias']==2,a['copias']); t=json.dumps(a['grupos'])
    ok('casi igual no es copia','c.mp4' not in t); ok('chats no se miran','msgstore' not in json.dumps(a))
    ok('queda la antigua',all(g['queda']['ruta'].endswith(('DCIM/foto.png','Movies/a.mp4')) for g in a['grupos']))
    ap=R['apps']; from collections import Counter; print(Counter(x['color'] for x in ap['lista'])); print('verdes',[x['paquete'] for x in ap['lista'] if x['color']=='verde']); print('rojas',[x['paquete'] for x in ap['lista'] if x['color']=='rojo'][:60])
    ok('pesos de apps',sum(1 for x in ap['lista'] if x.get('peso'))>5)
    s=R['proteger']; print('PROTEGER',json.dumps(s,ensure_ascii=False)[:1800]); ok('lista de virus contesta y conoce la prueba',s['listaContesta'])
    js('ver("limpiar")'); time.sleep(3); foto('2')
    antes=sh('sha256sum /sdcard/Download/b.mp4')
    r=pedir('botar',{'rutas':js('[...sel]'),'copias':True}); ok('a la papelera',r.get('ok',{}).get('bien')==2,r)
    ok('ya no está',sh('ls /sdcard/Download/b.mp4')==''); ok('original sigue',sh('ls /sdcard/Movies/a.mp4')!='')
    r=pedir('botar',{'rutas':['/storage/emulated/0/Movies/a.mp4','/data/x'],'copias':True}); ok('original no se deja botar como copia',r['ok']['bien']==0,r)
    js('ver("deshacer")'); time.sleep(3); foto('3')
    ids=[x['id'] for x in pedir('cambios')['ok']['lista']]; r=pedir('devolver',{'ids':ids}); ok('devolver archivos',r['ok']['bien']==2,r); ok('mismo contenido',sh('sha256sum /sdcard/Download/b.mp4')==antes)
    r=pedir('disco',{'mb':256}); ok('prueba de disco',r.get('ok',{}).get('malos')==0 and r['ok']['mb']==256,r); ok('limpia la prueba',sh('run-as '+P+' ls files/prueba')=='')
    r=pedir('congelar',{'paquete':'com.android.egg'}); ok('sin shizuku no congela','Shizuku' in r.get('mal',''),r)
    # Shizuku
    sh('monkey','-p','moe.shizuku.privileged.api','1'); time.sleep(5)
    lib=os.path.dirname(sh('pm','path','moe.shizuku.privileged.api').splitlines()[0].replace('package:',''))
    print('SHIZUKU',sh(lib+'/lib/x86_64/libshizuku.so')[-400:]); time.sleep(4)
    sh('pm','grant',P,'moe.shizuku.manager.permission.API_V23'); sh('am','force-stop',P); abrir(); time.sleep(2); print(js('A.permisos()'))
    js("A.ir('shizuku','')"); time.sleep(4); foto('sz')
    import re
    x=sh('uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml'); m=re.search(r'text="(Allow all the time|Allow)[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); print('boton',m and m.groups())
    if m: sh('input','tap',str((int(m[2])+int(m[4]))//2),str((int(m[3])+int(m[5]))//2)); time.sleep(3)
    for i in range(9): sh('cmd notification post -t Oferta%d tag%d hola'%(i,i)); time.sleep(1)
    print('avisos',pedir('proteger')['ok']['avisos'])
    ok('shizuku listo',json.loads(js('A.permisos()'))['shizuku']==3)
    en=lambda x:[l for l in sh('dumpsys','package',x).splitlines() if 'User 0:' in l]
    for x in ('com.android.systemui','com.android.phone','com.android.settings',P): 
        r=pedir('congelar',{'paquete':x}); ok('bloqueada '+x,'vital' in r.get('mal',''),r)
    am=[x['paquete'] for x in ap['lista'] if x['color']=='amarillo'][:1]; r=pedir('congelar',{'paquete':am[0]}); ok('desconocida no se toca','Claude' in r.get('mal',''),r)
    r=pedir('claude',{'texto':'VERDE '+am[0]+'\nVERDE com.android.systemui'}); ok('respuesta de Claude: solo la amarilla',r['ok']['n']==1,r)
    E='com.android.egg' if any(x['paquete']=='com.android.egg' for x in ap['lista']) else [x['paquete'] for x in ap['lista'] if x['color']=='verde'][0]; print('uso',E,en(E))
    r=pedir('congelar',{'paquete':E}); ok('congelar',E in sh('pm','list','packages','-d'),r)
    k=[x for x in pedir('cambios')['ok']['lista'] if x['tipo']=='congelar'][0]; r=pedir('quitar',{'id':k['id']}); ok('antes de 7 días no quita','7 días' in r.get('mal',''),r)
    r=pedir('filtro'); ok('filtro',sh('settings get global private_dns_specifier')=='dns.adguard-dns.com',r)
    c=json.loads(sh('cat /sdcard/Download/MiBarra/ChpChequeo/cambios.json')); c['n']+=100
    for x in c['lista']: x['cuando']-=8*86400000
    open('c.json','w').write(json.dumps(c)); sh('am','force-stop',P); adb('push','c.json','/sdcard/Download/MiBarra/ChpChequeo/cambios.json'); abrir()
    r=pedir('quitar',{'id':k['id']}); ok('quitar',('package:'+E) not in sh('pm','list','packages','--user','0').splitlines(),r)
    js('chequear().then(()=>1)'); js('ver("deshacer")'); time.sleep(3); foto('4')
    ids=[x['id'] for x in pedir('cambios')['ok']['lista']]; r=pedir('devolver',{'ids':ids}); ok('devolver todo',r.get('ok',{}).get('mal')==[],r)
    ok('app volvió',('package:'+E) in sh('pm','list','packages','-e','--user','0').splitlines(),en(E)); ok('dns como antes',sh('settings get global private_dns_mode')!='hostname',sh('settings get global private_dns_mode'))
    js('ver("proteger")'); time.sleep(2); foto('5')
    js('informe().then(()=>1)'); time.sleep(1); foto('6'); n=sh('ls /sdcard/Download/MiBarra/ChpChequeo/Informes'); ok('informe',n.endswith('.txt'),n); print(sh('head -60 /sdcard/Download/MiBarra/ChpChequeo/Informes/*.txt'))
    r=pedir('botar',{'rutas':js('[...sel]'),'copias':True}); 
    # la papelera vieja se vacía
    r=pedir('vaciar',{'todo':False}); ok('no vacía lo nuevo',r['ok']['bien']==0,r); r=pedir('vaciar',{'todo':True}); ok('vaciar todo',sh('ls /sdcard/Download/MiBarra/ChpChequeo/.Papelera')=='',r)
except Exception: traceback.print_exc(); mal+=1; foto('error')
print('CRASH',sh('logcat -d -b crash')[-1500:]); print('RESULTADO bien',bien,'mal',mal)
