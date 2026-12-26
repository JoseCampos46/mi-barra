import subprocess as sp,re,time,os,xml.etree.ElementTree as ET
os.makedirs('pantallas',exist_ok=True); log=open('prueba.txt','w'); malos=0
def ad(*a,b=False): r=sp.run(['adb',*a],capture_output=True,timeout=90); return r.stdout if b else r.stdout.decode(errors='replace')
def sh(c): return ad('shell',c)
def di(*a): print(*a); print(*a,file=log,flush=True)
def ver():
    for _ in range(5):
        sh('uiautomator dump /sdcard/.v.xml'); t=ad('exec-out','cat','/sdcard/.v.xml')
        try: return list(ET.fromstring(t[t.index('<?xml'):]).iter('node'))
        except Exception: time.sleep(1)
    return []
def textos(): return [n.get('text') for n in ver() if n.get('text')]
def cen(n): x=list(map(int,re.findall(r'\d+',n.get('bounds')))); return (x[0]+x[2])//2,(x[1]+x[3])//2
def toca(s,largo=False,ult=False):
    c=[n for n in ver() if s in (n.get('text'),n.get('content-desc'))] or [n for n in ver() if s in (n.get('text') or '')]
    if not c: di('  NO ESTÁ PARA TOCAR:',s); return False
    x,y=cen(c[-1 if ult else 0]); sh(f'input swipe {x} {y} {x} {y} 900' if largo else f'input tap {x} {y}'); time.sleep(1.6); return True
def foto(n): open(f'pantallas/{n}.png','wb').write(ad('exec-out','screencap','-p',b=True))
def espera(n,*q,no=(),seg=25):
    global malos
    for _ in range(seg):
        t=textos(); j='\n'.join(t)
        if all(x in j for x in q) and not any(x in j for x in no): foto(n); di('BIEN',n); return True
        time.sleep(1)
    foto(n); malos+=1; di('MAL ',n,'esperaba',q,'sin',no,'| hay:',t); return False
P='co.jose.chpdwgdxf'; S='/sdcard/'
for d in ['Download/Perfiles/Puertas','Download/Musica','casa 250726','DCIM/Camera','materiales','Movies','Documents','Android/media/com.whatsapp/Docs','Android/data/x']: sh(f'mkdir -p "{S}{d}"')
i=0
for f,ds in [('a.dwg',['Download/Perfiles/ALH-173.dwg','Download/Perfiles/ALH-9.dwg','Download/Perfiles/Puertas/Marco 20.dwg','casa 250726/casa.dwg','Android/media/com.whatsapp/Docs/De WhatsApp.dwg']),('f1.jpg',['DCIM/Camera/Foto casa.jpg','casa 250726/fachada.jpg']),('f2.jpg',['DCIM/Camera/Foto finca.jpg']),('v.mp4',['Movies/Video casa.mp4','DCIM/Camera/VID_1.mp4']),('m.m4a',['Download/Musica/Disco uno.m4a','Download/Musica/Disco dos.m4a']),('t.txt',['Documents/Carta.txt'])]:
    for x in ds: ad('push',f,S+x)
sh(f'appops set {P} MANAGE_EXTERNAL_STORAGE allow'); sh(f'pm grant {P} android.permission.RECORD_AUDIO'); sh(f'am start -n {P}/.MainActivity')
espera('01_entrada','Buscar','Convertir',seg=60)
toca('Buscar')
espera('02_lugares','Todo el celular','Descargas','Recientes','Imágenes','Audio','Videos','Documentos','Nube','Convertidos','Dibujos',no=('contando…',))
di('teclado abierto:', 'mInputShown=true' in sh('dumpsys input_method'))
toca('Todo el celular'); espera('03_todas_las_carpetas','casa 250726','DCIM','materiales','Movies','Android','1 DWG','Download (Descargas)')
toca('casa 250726'); espera('04_carpeta_mixta','casa.dwg','fachada.jpg','Imágenes','Lista')
toca('☰  Lista'); espera('05_en_lista','Nombre','Peso','Fecha','casa.dwg')
toca('▦  Imágenes'); sh('input keyevent 4'); espera('06_atras_del_celular','materiales'); sh('input keyevent 4'); espera('07_atras_a_lugares','Recientes')
toca('Imágenes'); espera('08_imagenes','Todas las imágenes','Foto casa.jpg','Foto finca.jpg',no=('Disco uno.m4a',))
toca('Foto casa.jpg'); time.sleep(3); foto('09_abre_foto_afuera'); di('abrió con:',re.findall(r'mResumedActivity.*',sh('dumpsys activity activities'))[:1]); sh('input keyevent 4'); time.sleep(2); espera('10_vuelve_a_imagenes','Todas las imágenes')
toca('Atrás'); toca('Videos'); espera('11_videos','Todos los videos','Video casa.mp4','0:0')
toca('Atrás'); toca('Audio'); espera('12_musica_solo_lista','Toda la música','Disco uno.m4a','1:05',no=('▦  Imágenes',))
toca('Atrás'); toca('Dibujos'); espera('13_dibujos','Todos los dibujos','ALH-173.dwg','De WhatsApp.dwg')
toca('Atrás'); toca('Nombre de carpeta o archivo'); sh('input text casa'); espera('14_busca_casa','CARPETAS (1)','casa 250726','ARCHIVOS','casa.dwg','Foto casa.jpg','Abrir')
toca('casa 250726'); espera('15_entra_desde_resultado','fachada.jpg'); toca('Atrás'); espera('16_vuelve_a_resultados','CARPETAS (1)')
toca('Borrar lo escrito'); espera('17_borra','Recientes')
toca('Convertidos'); espera('18_convertidos_vacio','Todavía no hay planos convertidos')
toca('Buscar'); toca('Descargas'); toca('Perfiles'); espera('19_perfiles','ALH-9.dwg','ALH-173.dwg','Puertas')
toca('ALH-9.dwg',largo=True); espera('20_marcado','Convertir 1','☑ ALH-9.dwg'); toca('ALH-9.dwg') ; toca('☑ ALH-9.dwg') if '☑ ALH-9.dwg' in textos() else None
toca('Convertir'); espera('21_pregunta','estos 3 planos'); 
c=[n for n in ver() if n.get('text','').upper()=='CONVERTIR' and 'Button' in n.get('class','')]
if c: x,y=cen(c[-1]); sh(f'input tap {x} {y}')
time.sleep(3)
if 'permitir' in ' '.join(textos()).lower() or 'allow' in ' '.join(textos()).lower(): foto('21b')
espera('22_termino','Terminó',seg=120)
toca('Convertidos'); espera('23_convertidos','Convertidos','Perfiles','ChpWork')
toca('Perfiles'); espera('24_dxf','ALH-173.dxf','ALH-9.dxf','Puertas')
toca('ALH-173.dxf'); espera('25_abre_dxf','Zoom','ChpWork'); sh('input keyevent 4'); espera('26_vuelve_a_la_carpeta','ALH-9.dxf')
toca('Buscar'); ad('push','f2.jpg',S+'materiales/Nueva.jpg'); toca('Actualizar'); time.sleep(4); toca('Nombre de carpeta o archivo'); sh('input text nueva'); espera('27_actualizar','Nueva.jpg')
sh('input keyevent 4'); toca('Borrar lo escrito'); toca('Nube'); time.sleep(3); foto('28_nube'); di('nube:',re.findall(r'mResumedActivity.*',sh('dumpsys activity activities'))[:1]); sh('input keyevent 4'); time.sleep(1); sh('input keyevent 4')
sh(f'am start -n {P}/.MainActivity'); toca('Carpeta'); espera('29_carpeta','DWG'); toca('Menú'); espera('30_menu','Convertidos','Ayuda')
di('caídas:',len(re.findall(r'FATAL EXCEPTION',ad('logcat','-d')))); di('MALOS:',malos)
open('logcat.txt','w').write('\n'.join(l for l in ad('logcat','-d').split('\n') if re.search('AndroidRuntime|chpdwgdxf',l))[-60000:])
