import subprocess,time,re,sys
P="co.jose.chpvoz"
def sh(c,**k): return subprocess.run(["adb","shell",c],capture_output=True,text=True,**k).stdout
def foto(n): open(f"fotos/{n}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout); print("FOTO",n,flush=True)
def ver():
    for _ in range(5):
        sh("uiautomator dump /sdcard/v.xml"); x=sh("cat /sdcard/v.xml")
        if "<node" in x: return x
        time.sleep(1)
    return ""
def tocar(t,exacto=False):
    for _ in range(4):
        for m in re.finditer(r'<node [^>]*>',ver()):
            n=m.group(0); a=re.search(r' text="([^"]*)"',n).group(1).replace("&#10;"," "); d=re.search(r'content-desc="([^"]*)"',n).group(1)
            if (a==t or d==t) if exacto else (t.lower() in a.lower() or t==d):
                b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1)))); sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); print("TOQUE",t,flush=True); time.sleep(2); return True
        time.sleep(1)
    print("NO ENCONTRE",t,flush=True); return False
def estado(): return [a for a in re.findall(r' text="([^"]+)"',ver())]
subprocess.run("mkdir -p fotos",shell=True)
sh("wm size 720x1640; wm density 280; settings put system screen_off_timeout 1800000"); subprocess.run(["adb","logcat","-c"])
print(subprocess.run(["adb","install","-r","-g",sys.argv[1]],capture_output=True,text=True).stdout)
sh(f"am start -n {P}/.MainActivity"); time.sleep(6); foto("1_inicio")
tocar("Grabar"); time.sleep(4); foto("2_grabando"); tocar("Cancelar")
tocar("Buscar audio"); foto("3_buscar"); sh("input keyevent 4"); time.sleep(1); sh("input keyevent 4"); time.sleep(1); sh(f"am start -n {P}/.MainActivity"); time.sleep(2)
subprocess.run(["adb","push",sys.argv[2],"/data/local/tmp/m.wav"]); sh("chmod 644 /data/local/tmp/m.wav"); sh(f"run-as {P} cp /data/local/tmp/m.wav files/mi_voz.wav")
tocar("Descargar"); foto("4_bajando")
if any("datos del celular" in e for e in estado()): tocar("DESCARGAR",True) or tocar("Descargar",True)
for i in range(90):
    time.sleep(5); e=estado()
    if not any("motor" in a.lower() for a in e): break
    if not any("Mi voz" in a for a in e): print("SE SALIO",e); print(sh(f"run-as {P} cat files/que_paso.txt")); sys.exit(1)
print("DESPUES DE BAJAR",estado())
sh(f"""am start -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'Buenos días, don Carlos. Ya le tengo lista la cotización de la reja. Vale 350.000 pesos.'" """); time.sleep(2); foto("5_texto")
tocar("Crear audio"); time.sleep(8); foto("6_creando")
for i in range(70):
    time.sleep(5); e=estado()
    if any("Se demoró" in a or "⚠" in a for a in e): break
print("FIN",e); foto("7_listo")
tocar("Play"); foto("8_sonando"); time.sleep(12)
tocar("Guardar"); time.sleep(2); foto("9_guardado"); tocar("WhatsApp"); time.sleep(3); foto("10_enviar"); sh("input keyevent 4"); time.sleep(1)
tocar("Crear audio"); time.sleep(6); tocar("Parar"); time.sleep(8); print("PARADO",estado()); 
tocar("Menú"); foto("11_menu"); tocar("Ayuda"); foto("12_ayuda"); sh("input keyevent 4")
print("ARCHIVOS",sh(f"run-as {P} ls -la files; ls -la /sdcard/Download/MiBarra/ChpVoz")); print("REGISTRO",sh(f"run-as {P} cat files/que_paso.txt"))
print("PROCESO",sh(f"pidof {P}")); print("CAIDAS",subprocess.run("adb logcat -d -b crash | tail -40",shell=True,capture_output=True,text=True).stdout)
