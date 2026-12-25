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
sh("install","-r","falsa/app/build/outputs/apk/debug/app-debug.apk")
time.sleep(25); sh("shell","settings","put","global","hide_error_dialogs","1")
if "responding" in arbol(): tocar("Close app")
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(4); abrir("cotizacion.pdf"); tocar("Hojas"); time.sleep(6)
sh("shell","input","tap","280","700"); time.sleep(1); dedo(850,260,200,260); foto("cinta"); sh("shell","input","tap","816","287"); time.sleep(3); foto("girada"); sh("shell","input","tap","957","287"); time.sleep(1); foto("duplicada")
dedo(200,260,900,260); tocar("✓ Listo") or tocar("Listo",exacto=False); time.sleep(5); foto("vuelve"); hay("de 4")
tocar("Buscar"); escribe("camion"); time.sleep(4); hay("de 12"); foto("buscar"); tocar("Quitar"); tocar("Guardar"); tocar("Guardar"); time.sleep(5); foto("guardado")
murio(); os.makedirs("resultado/archivos",exist_ok=True); sh("pull","/sdcard/Download/ChpPdf","resultado/archivos/"); G.kill()
