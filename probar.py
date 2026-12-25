import subprocess,time,re,sys
P="com.chepe.chppdf"; R="resultado/"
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
import os
def back(): sh("shell","input","keyevent","4"); time.sleep(1)
def dedo(*p,ms=500): sh("shell","input","swipe",*map(str,p),str(ms)); time.sleep(1)
def abrir(f): sh("shell","am","start","-a","android.intent.action.VIEW","-d","content://prueba.pdfs/"+f,"-t","application/pdf","-n",P+"/.MainActivity"); time.sleep(4)
def escribe(t): sh("shell","input","text",t.replace(" ","%s")); time.sleep(1)
def murio(): 
    x=sh("logcat","-d","-b","crash"); 
    if "FATAL" in x: di("REVENTÓ:",x[-3000:]); sh("logcat","-b","crash","-c")
G=subprocess.Popen(["python3","gemini_falso.py"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,stdin=subprocess.DEVNULL)
sh("root"); time.sleep(4); sh("wait-for-device"); sh("logcat","-c")
for tv,nv in (("chppdf-v1.0","ChpPdf-v1.0.apk"),("chpescan-v82","ChpEscan_v82.apk")):
    subprocess.run(["curl","-sfLo",nv,"https://github.com/JoseCampos46/mi-barra/releases/download/%s/%s"%(tv,nv)]); di("la vieja",nv,sh("install",nv,t=180))
for a in ("chppdf/app/build/outputs/apk/release/app-release.apk","barra/app/build/outputs/apk/release/app-release.apk"): di(a,sh("install","-r",a,t=180))
try:
    sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(4); foto("inicio"); hay("Abrir PDF"); hay("v2.0")
    di("sin acapela"); 
    sh("install","-r","falsa/app/build/outputs/apk/debug/app-debug.apk")
    abrir("cotizacion.pdf"); foto("abierto"); hay("Hoja 1 de 3"); hay("cotizacion")
    for _ in range(8): tocar("Acercar")
    time.sleep(1); foto("lupa300"); hay("300 %")
    dedo(500,1500,500,600); time.sleep(1.5); foto("lupa_movida"); tocar("300 %"); time.sleep(1)
    dedo(500,1600,500,300,ms=200); time.sleep(2); foto("bajando")
    sh("shell","input","tap","500","900"); sh("shell","input","tap","500","900"); time.sleep(2); foto("doble_toque")
    tocar("Buscar"); escribe("camion"); time.sleep(3); foto("buscar"); hay("de 9"); tocar("Siguiente"); foto("buscar2"); tocar("Quitar")
    abrir("cotizacion.pdf")
    tocar("Resaltar"); dedo(190,575,700,575); foto("resaltar"); tocar("Dibujar"); dedo(200,1300,800,1400); dedo(800,1400,300,1500); foto("dibujar"); tocar("Listo")
    tocar("Texto"); escribe("Aprobado por Jose"); foto("texto_cuadro"); tocar("Poner"); time.sleep(1); foto("texto"); dedo(540,1000,700,1550); foto("texto_movido"); tocar("Listo")
    tocar("Firmar"); foto("firmar"); tocar("Hacer mi firma con el dedo",exacto=False); dedo(250,1050,500,1250); dedo(500,1250,800,1000); foto("firma_cuadro"); tocar("Guardar firma"); time.sleep(1); foto("firma")
    tocar("Listo"); tocar("Copiar"); dedo(180,630,600,630); time.sleep(1); foto("copiar"); tocar("Cambiar"); foto("cambiar"); tocar("Poner"); time.sleep(1); foto("cambiado"); tocar("Listo")
    tocar("Guardar"); time.sleep(1); foto("guardar"); tocar("Guardar",k=0) ; time.sleep(6); foto("guardado"); murio()
    di(sh("shell","find /sdcard/Download /sdcard/Pictures -type f -exec ls -la {} ;"))
    tocar("Leer"); time.sleep(6); foto("leyendo"); time.sleep(8); foto("leyendo2"); hay("Pausa")
    sh("shell","input","keyevent","26"); time.sleep(12); sh("shell","input","keyevent","26"); time.sleep(1); sh("shell","wm","dismiss-keyguard"); time.sleep(1); foto("leyendo_despues")
    tocar("Pausa"); time.sleep(1); hay("Seguir"); tocar("Seguir"); tocar("Voz"); foto("voz"); back(); tocar("Parar"); time.sleep(1)
    di("LEYO:\n"+"\n".join(l[l.find("VOZFALSA"):] for l in sh("logcat","-d","-s","VOZFALSA").splitlines()))
    tocar("Hojas"); time.sleep(6); foto("hojas"); 
    sh("shell","input","tap","280","700"); time.sleep(1); foto("hojas_escogida"); dedo(1000,260,150,260); foto("cinta"); tocar("Girar"); time.sleep(3); foto("hojas_girada"); tocar("✓ Listo") or tocar("Listo",exacto=False); time.sleep(5); foto("hojas_vuelve"); hay("Hoja 1 de 3")
    tocar("Menú"); foto("menu"); tocar("Modo noche",exacto=False); time.sleep(1); foto("noche"); tocar("Menú"); tocar("Quitar modo noche",exacto=False)
    tocar("Imprimir"); time.sleep(6); foto("imprimir"); back(); time.sleep(1)
    tocar("WhatsApp"); foto("whatsapp"); tocar("Mandar esta hoja como foto",exacto=False); time.sleep(4); foto("whatsapp_no_esta"); murio()
    abrir("escaneado.pdf"); foto("escaneado"); tocar("Buscar"); escribe("cemento"); time.sleep(8); foto("escaneado_buscar"); hay("1 de 1"); tocar("Quitar"); tocar("Copiar"); tocar("Toda la hoja"); time.sleep(3); foto("escaneado_copiar"); murio()
    abrir("clave.pdf"); foto("clave"); escribe("1234"); tocar("Abrir"); time.sleep(5); foto("clave_abierta"); hay("Hoja 1 de 1")
    abrir("formulario.pdf"); tocar("Menú"); tocar("Llenar formulario",exacto=False); time.sleep(3); foto("formulario"); tocar("Acepta las condiciones"); tocar("",0) if False else None; sh("shell","input","keyevent","61"); escribe("Jose Campos"); foto("formulario_lleno"); tocar("Llenar"); time.sleep(6); foto("formulario_listo"); murio()
    abrir("girado.pdf"); tocar("Buscar"); escribe("tornillo"); time.sleep(3); foto("girado"); hay("1 de 1"); tocar("Quitar"); tocar("Firmar"); tocar("Poner mi firma",exacto=False); time.sleep(1); tocar("Listo"); tocar("Guardar"); tocar("Guardar"); time.sleep(4)
    tocar("Menú"); tocar("Ir al inicio",exacto=False); time.sleep(1); foto("recientes")
except Exception as e: di("SE CAYÓ LA PRUEBA",e)
murio()
os.makedirs("resultado/archivos",exist_ok=True); sh("pull","/sdcard/Download/ChpPdf","resultado/archivos/")
S="co.jose.chpescan"
try:
    for p in ("CAMERA","POST_NOTIFICATIONS"): sh("shell","pm","grant",S,"android.permission."+p)
    sh("shell","am","start","-n",S+"/co.jose.mibarra.EscanAlias"); time.sleep(6); foto("scan_camara"); hay("Traer una foto"); hay("ChpScanPaper")
    sh("push","dibujo.jpg","/data/data/"+S+"/cache/escaner/pag_1.jpg"); u=sh("shell","stat","-c","%u","/data/data/"+S).strip(); sh("shell","chown -R "+u+":"+u+" /data/data/"+S+"/cache; restorecon -R /data/data/"+S+"/cache")
    A=("shell","am","start","-n",S+"/co.jose.mibarra.LimpioActivity","--es","foto","/data/data/"+S+"/cache/escaner/pag_1.jpg")
    sh(*A,"--ei","modo","0"); time.sleep(6); foto("limpio_dibujo"); hay("líneas")
    tocar("Letras"); foto("limpio_sin_llave"); hay("Falta la llave"); tocar("Ahora no")
    sh("shell","echo AIzaFALSA_0123456789_0123456789_01234567 > /data/data/"+S+"/files/gemini_llave.txt; chown "+u+":"+u+" /data/data/"+S+"/files/gemini_llave.txt; restorecon -R /data/data/"+S+"/files")
    tocar("Letras"); time.sleep(4); foto("limpio_letras"); tocar("Para Claude"); time.sleep(2); foto("limpio_claude"); tocar("Entendido"); tocar("DXF"); time.sleep(1); tocar("Texto",exacto=False); time.sleep(4); foto("limpio_texto"); hay("Bisagras"); tocar("Dibujo",exacto=False); tocar("PDF carta"); time.sleep(5); foto("limpio_pdf"); murio()
    # ChpPdf pide escanear
    sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(2); tocar("Menú"); tocar("Escanear papel",exacto=False); time.sleep(6); foto("pdf_pide_escaner"); tocar("●"); time.sleep(8); foto("recorte"); tocar("✔ Listo"); time.sleep(6); foto("paginas"); tocar("Pasar a ChpPdf",exacto=False); time.sleep(5); foto("escaneo_en_pdf"); hay("Hoja 1 de 1")
except Exception as e: di("SE CAYÓ LA PRUEBA",e)
murio(); sh("pull","/sdcard/Download/MiBarra","resultado/archivos/")
x=sh("logcat","-d"); open(R+"logcat.txt","w").write("\n".join(l for l in x.splitlines() if "ChpPdf" in l or "AndroidRuntime" in l or "chpescan" in l or "chppdf" in l)[-300000:])
di("REVENTÓ" if "FATAL EXCEPTION" in x else "sin reventones")
G.kill()
