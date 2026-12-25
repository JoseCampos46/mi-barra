import subprocess,time,re,sys
P="co.jose.chpdiscoteca"; R="resultado/"
def sh(*a,t=60):
    try: return subprocess.run(["adb",*a],capture_output=True,timeout=t).stdout.decode("utf8","ignore")
    except Exception as e: return "ERR "+str(e)
log=open(R+"prueba.txt","w")
def di(*a): print(*a); print(*a,file=log,flush=True)
n=[0]
def foto(x): n[0]+=1; open(R+"%02d_%s.png"%(n[0],x),"wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def arbol():
    for _ in range(8):
        sh("shell","rm","-f","/sdcard/u.xml"); sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("shell","cat","/sdcard/u.xml")
        if "<node" in x: return x
        time.sleep(0.7)
    di("SIN PANTALLA"); return ""
def tocar(t,k=0,exacto=True,largo=False):
    x=arbol(); r=[]
    for m in re.finditer(r'<node [^>]*?>',x):
        s=m.group(0); a=re.search(r' text="([^"]*)"',s).group(1); d=re.search(r'content-desc="([^"]*)"',s).group(1)
        if (t.lower() in (a.lower(),d.lower())) if exacto else (t in a or t in d):
            b=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s).groups())); r.append(((b[0]+b[2])//2,(b[1]+b[3])//2))
    if len(r)<=k: di("NO ESTA:",t); return False
    X,Y=map(str,r[k])
    if largo: sh("shell","input","swipe",X,Y,X,Y,"900")
    else: sh("shell","input","tap",X,Y)
    time.sleep(1.8); return True
def hay(t): b=t in arbol(); di(("bien  " if b else "MAL   ")+"se ve: "+t); return b
def estado(): 
    x=sh("shell","dumpsys","media_session"); i=x.find("ChpDiscoteca "+P) ; i=max(i,x.find(P)); m=re.search(r"state=PlaybackState \{state=([A-Z_]*\(?\d+\)?)[^}]*?position=(\d+)",x[i:]); d=re.search(r"description=(.*)",x[i:])
    return (m.groups() if m else None, d.group(1) if d else None)
def back(): sh("shell","input","keyevent","4"); time.sleep(1)
sh("logcat","-c")
di(sh("install","-r","ChpDiscoteca/app/build/outputs/apk/release/app-release.apk",t=180))
sh("shell","mkdir","-p","/sdcard/Music"); 
import os
for c in os.listdir("musica"): di(sh("push","musica/"+c,"/sdcard/Music/",t=120)[-90:])
sh("shell","content","call","--method","scan_volume","--uri","content://media","--arg","external_primary",t=120); time.sleep(4)
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(5); foto("bienvenida")
tocar("Buscar mi música"); time.sleep(1); foto("permiso")
for _ in range(2):
    if not tocar("Allow"): break
time.sleep(4); foto("carpetas")
for c in ("Salsa vieja","Baladas","Rock","Varios"): tocar(c)
foto("carpetas_marcadas"); tocar("Organizar 4 carpetas"); time.sleep(4); foto("inicio")
for t in ("Tropical","Baladas","Rock","Música vieja","Salsa"): hay(t)
tocar("Tropical"); time.sleep(6); foto("sonando"); e1=estado(); di("estado",e1); time.sleep(3); e2=estado(); di("estado 3s después",e2)
tocar("Siguiente"); time.sleep(3); di("siguiente",estado())
tocar("Ecualizar"); time.sleep(6); foto("ecualizador"); tocar("Rock"); foto("ecualizador_rock"); 
x=sh("shell","dumpsys","media.audio_flinger"); di("efectos activos:",sorted(set(re.findall(r"- (?:name|Name): (.*)|(Dynamics Processing|DynamicsProcessing)",x)))[:6]); open(R+"flinger.txt","w").write(x)
tocar("Cerrar"); hay("Mejorar")
tocar("Parlante"); time.sleep(1); foto("parlante"); tocar("Cerrar")
x=arbol(); m=re.search(r'text="(Cancion [A-Z][a-z]+)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x[x.rfind("Mejorar")-9000:])
z=[m for m in re.finditer(r'text="Cancion [A-Z][a-z]+"[^>]*?bounds="\[(\d+),(\d+)\]',arbol()) if int(m.group(2))>1850]
sh("shell","input","tap",str(int(z[-1].group(1))+30),str(int(z[-1].group(2))+20)) if z else di("NO ESTA el mini"); time.sleep(3); foto("grande"); sh("shell","am","start","-n",P+"/.MainActivity"); tocar("Repetir"); foto("grande_repetir"); hay("Toda la lista"); tocar("Bajar"); tocar("Siguiente"); tocar("Siguiente"); di("da la vuelta",estado()); time.sleep(40); di("sigue sola",estado())
tocar("Época"); foto("epocas"); hay("Años 80"); tocar("Cantante"); foto("cantantes"); hay("Grupo Niche"); hay("Camilo Sesto")
tocar("Mis listas"); foto("listas"); tocar("+ Hacer una lista nueva"); sh("shell","input","text","Moto"); time.sleep(1); tocar("Guardar"); time.sleep(2); foto("escoger"); tocar("Cancion Cuatro",exacto=False); tocar("Guardar 1 canción"); hay("Moto")
tocar("Buscar"); tocar("Salsa vieja, rock de los 80, un cantante…"); sh("shell","input","text","salsa%sde%slos%s80"); time.sleep(3); foto("buscar"); hay("Grupo Niche"); back()
tocar("Ritmo"); tocar("Menú"); foto("menu"); tocar("Repetidas"); time.sleep(1); foto("repetidas"); hay("2 canciones")
tocar("Menú"); tocar("Modo carro"); foto("modo_carro"); tocar("Cerrar")
tocar("Más opciones"); foto("opciones"); tocar("Corregir ritmo o cantante"); time.sleep(1); foto("corregir"); back()
tocar("Parar"); time.sleep(2); di("parada",estado()); tocar("Play"); time.sleep(3); di("play",estado())
sh("shell","input","keyevent","26"); time.sleep(6); di("pantalla apagada",estado()); sh("shell","input","keyevent","26"); time.sleep(1); foto("bloqueo"); sh("shell","wm","dismiss-keyguard"); time.sleep(1)
sh("shell","input","keyevent","127"); time.sleep(1); di("boton de pausa del timon",estado()); sh("shell","input","keyevent","126"); time.sleep(2); di("boton play del timon",estado())
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(2); foto("cortina"); sh("shell","cmd","statusbar","collapse")
sh("shell","am","start","-a",P+".PONER","--es","que","'rock de los 80'",P); time.sleep(4); di("pedido de Alex",estado()); foto("alex")
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(1)
tocar("Ritmo"); tocar("Tropical"); tocar("Menú"); tocar("Mezcla suave entre canciones"); tocar("4 segundos"); a=estado()[1]
for k in range(60):
    x=sh("shell","dumpsys","audio"); 
    n1=len(re.findall(r"u/pid:\d+/\d+ state:started attr:AudioAttributes: usage=USAGE_MEDIA",x))
    if n1>1: di("DOS canciones sonando a la vez en el segundo",k); break
    time.sleep(0.5)
time.sleep(5); b=estado()[1]; di("mezcla suave:",a,"->",b)
x=sh("shell","dumpsys","media.audio_flinger")
tocar("Menú"); tocar("Dormir: apagar sola"); foto("dormir"); back()
sh("shell","am","start","-n",P+"/.CarroPrueba"); time.sleep(7); di("en el carro:",estado()); di("\n".join(l[l.find("CARROPRUEBA"):] for l in sh("logcat","-d","-s","CARROPRUEBA").splitlines()))
sh("shell","am","start","-n",P+"/.MainActivity"); tocar("Cerrar"); time.sleep(3); di("cerrada; servicio:",P+"/.MusicaService" in sh("shell","dumpsys","activity","services",P))
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(5); foto("abierta_otra_vez")
sh("shell","am","start","-n",P+"/.MainActivity"); tocar("Menú"); tocar("Tamaño de la letra"); tocar("130 %"); time.sleep(2); foto("letra130")
tocar("Parlante"); tocar("Buscar parlantes cerca"); tocar("Allow",0) or tocar("While using the app"); time.sleep(3); foto("parlante_busca")
di("lista m3u:",sh("shell","find /sdcard/Download /sdcard/Android/data/"+P+" -type f; cat /sdcard/Download/MiBarra/ChpDiscoteca/Listas/*"))
x=sh("logcat","-d"); open(R+"logcat.txt","w").write("\n".join(l for l in x.splitlines() if "chpdisco" in l.lower() or "AndroidRuntime" in l or "MediaPlayer" in l or "DynamicsP" in l)[-200000:])
di("REVENTÓ" if "FATAL EXCEPTION" in x and P in x else "sin reventones")
