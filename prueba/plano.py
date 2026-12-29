import sys; sys.path.insert(0, 'prueba')
from ui import *
import ui
D = 'co.jose.chpdwgdxf'; W = 'co.jose.miinventor'
print(sh('adb install -r prueba/ChpDwgDxf/app/build/outputs/apk/release/app-release.apk')); print(sh('adb install -r prueba/ChpWork/app/build/outputs/apk/release/app-release.apk'))
adb('push prueba/casa.dxf /sdcard/Download/casa.dxf'); adb('push muestras/Leader.dwg /sdcard/Download/'); adb('push muestras/example_2000.dwg /sdcard/Download/')
adb('shell appops set %s MANAGE_EXTERNAL_STORAGE allow' % D); adb('shell pm grant %s android.permission.RECORD_AUDIO' % W)
time.sleep(3); adb('shell am start -n %s/.MainActivity' % D); time.sleep(6); foto('inicio'); print([x[0] for x in nodos() if x[0]])
dens = int(re.findall(r'\d+', adb('shell wm density'))[-1]) / 160
CAJA = eval(open('prueba/caja.txt').read())
def pt(x, y):
    b = hallar('Hoja del plano', True); w, h = b[2] - b[0], b[3] - b[1]; c = CAJA; e = min((w - 56 * dens) / (c[2] - c[0]), (h - 56 * dens) / (c[3] - c[1]))
    return b[0] + w / 2 + (x - (c[0] + c[2]) / 2) * e, b[1] + h / 2 - (y - (c[1] + c[3]) / 2) * e
def dedo(x, y): p = pt(x, y); tap(int(p[0]), int(p[1]))
def arrastre(a, b, c, d, ms=700): p = pt(a, b); q = pt(c, d); adb('shell input swipe %d %d %d %d %d' % (p[0], p[1], q[0], q[1], ms)); time.sleep(1.2)
def tecla(n):
    for ch in n: toque(ch, True, espera=4)
def dice():
    r = [t for t, d, b in nodos() if t and 100 < b[1] < 420]; print('   dice:', r[:4]); return ' '.join(r)
def boton(q):
    # la fila de botones se corre con el dedo
    for i in range(6):
        b = hallar(q, True)
        if b: tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2); return True
        f = hallar('ORTHO', True); y = f[1] - int(40 * dens); adb('shell input swipe 900 %d 300 %d 250' % (y, y)); time.sleep(.6)
    fallas.append('no hallé el botón ' + q); foto('SIN_' + q); return False
def tab(q): toque(q, True)
import traceback
def parte(n, f):
    try: f()
    except Exception: fallas.append("PARTE " + n); traceback.print_exc(); foto("ROTA_" + n)
# --- convertidor
def p1():
    adb('shell am start -a android.intent.action.VIEW -t application/dxf -d file:///sdcard/Download/casa.dxf -n %s/.MainActivity' % D); time.sleep(6); foto('dxf_negro')
    toque('Menú'); foto('dxf_menu'); toque('Color del fondo'); foto('dxf_fondos'); toque('Azul oscuro'); foto('dxf_azul'); toque('Menú'); toque('Color del fondo'); toque('Negro', True)
    toque('Menú'); toque('Abrir este plano en ChpWork'); time.sleep(6); foto('plano_abierto')
    if not hallar('Hoja del plano', True): fallas.append('NO LLEGÓ AL PLANO')
    dice()
# --- tocar una pieza
def p2():
    dedo(4500, 1400); foto('pieza'); dice(); toque('Cerrar el cuadro'); dedo(1500, 4400); foto('cota'); toque('Cerrar el cuadro', obligatorio=False)
# --- ventana + mover
def p3():
    tab('Modificar'); boton('Ventana'); arrastre(3300, 300, 5700, 1700); foto('ventana'); dice(); boton('MOVE'); arrastre(4500, 1000, 4500, 2000); foto('movida'); toque('Deshacer', True); foto('deshecho')
    boton('Ventana'); arrastre(5700, 1700, 5000, 300, 700); foto('ventana_cruza'); toque('✕', True, obligatorio=False) if False else None
    boton('ERASE'); foto('borrar_pregunta'); toque('No borrar nada')
# --- fillet
def p4():
    boton('FILLET'); tecla('300') if hallar('3', True) else None; foto('fillet_radio'); toque('ENTER', True, obligatorio=False); dedo(4000, 600); dedo(3600, 1000); foto('fillet'); dice(); toque('FINALIZAR', True)
# --- achurado
def p5():
    tab('Dibujar'); boton('HATCH'); toque('Rayas'); foto('hatch_paso'); tecla('150'); toque('ENTER', True, obligatorio=False); dedo(4500, 900); foto('achurado'); dice(); toque('FINALIZAR', True)
# --- medir
def p6():
    tab('Cotas'); boton('AREA'); dedo(1500, 1000); foto('area'); dice(); boton('DIST'); dedo(150, 150); dedo(3000, 150); foto('dist'); dice(); toque('FINALIZAR', True)
    boton('Acotar'); dedo(3000, 1200); toque('Solo el largo', True); time.sleep(1); toque('ENTER', True); foto('acotar'); toque('FINALIZAR', True)
# --- capas
def p7():
    tab('Capas'); boton('LAYER'); foto('capas'); toque('Apagar COTAS'); toque('Prender GUIAS'); foto('capas2'); toque('Listo', True); foto('sin_cotas'); boton('LAYER'); toque('Todas', True); toque('Listo', True)
# --- línea seguida, repetir, flecha
def p8():
    tab('Dibujar'); boton('PLINE'); dedo(500, 500); dedo(1500, 500); dedo(1500, 1200); toque('FINALIZAR', True); foto('pline'); boton('LEADER'); dedo(3300, 3300); dedo(4500, 3500); time.sleep(1); adb('shell input text PUERTA'); toque('Poner'); foto('flecha'); toque('FINALIZAR', True)
    tab('Modificar'); boton('ARRAY'); dedo(1000, 500); toque('En filas'); tecla('2'); toque('ENTER', True, obligatorio=False); tecla('2'); toque('ENTER', True, obligatorio=False); tecla('700'); toque('ENTER', True, obligatorio=False); tecla('800'); toque('ENTER', True, obligatorio=False); time.sleep(1); foto('array'); dice()
    boton('EXPLODE'); dedo(700, 3200); foto('explode'); dice(); toque('FINALIZAR', True)
# --- imprimir
def p9():
    toque('Menú'); foto('menu'); toque('Imprimir o enviar'); time.sleep(3); foto('imprimir'); toque('Carta ·'); foto('papeles'); toque('Medio pliego', True); time.sleep(1); foto('medio_pliego'); toque('la propone la app ', obligatorio=False) if False else None
    b = [x for x in nodos() if x[0].startswith('📏')]
    if b: tap((b[0][2][0] + b[0][2][2]) // 2, (b[0][2][1] + b[0][2][3]) // 2); foto('escalas'); adb('shell input swipe 500 1800 500 700 400'); time.sleep(1); toque('1:50', True); time.sleep(1); foto('escala_50')
    adb('shell input swipe 500 1700 500 500 400'); time.sleep(1); foto('maneras'); toque('Hoja de plumas'); foto('plumas'); toque('Pluma Magenta'); foto('grosores'); toque('1,00 mm', obligatorio=False); time.sleep(1); foto('plumas2'); toque('Listo', True); toque('A colores'); time.sleep(1); foto('colores'); adb('shell input swipe 500 700 500 1700 400'); foto('colores_hoja')
    toque('PDF', True); time.sleep(6); foto('enviar_pdf'); adb('shell input keyevent 4'); time.sleep(1)
    toque('Menú'); toque('Imprimir o enviar'); time.sleep(2); toque('Imagen', True); time.sleep(5); foto('enviar_imagen'); adb('shell input keyevent 4'); time.sleep(1)
# --- guardar, tal cual, fondo
def p10():
    toque('Menú'); toque('Color del fondo'); toque('Blanco', True); foto('fondo_blanco'); toque('Menú'); adb('shell input swipe 500 1600 500 900 300'); toque('Ver el plano tal cual'); time.sleep(2); foto('tal_cual'); adb('shell input keyevent 4'); time.sleep(1)
    toque('Menú'); toque('💾  Guardar', True); time.sleep(3); foto('guardado'); toque('Menú'); toque('Abrir plano'); foto('abrir_lista'); toque('casa', obligatorio=False); time.sleep(3); foto('reabierto')
    adb('shell am force-stop %s' % W); adb('shell am start -n %s/.PlanoActivity' % W); time.sleep(4); foto('recuperado')
    adb('pull /sdcard/Download/MiBarra/ChpWork fotos/salida'); print(adb('shell find /sdcard/Download/MiBarra -type f'))
# --- perfil al boceto 3D
def p11():
    adb('push prueba/perfil.dxf /sdcard/Download/perfil.dxf'); adb('shell am start -a android.intent.action.VIEW -t application/dxf -d file:///sdcard/Download/perfil.dxf -n %s/.MainActivity' % D); time.sleep(5); foto('perfil_dxf'); toque('ChpWork', True); time.sleep(5); foto('perfil_chpwork'); toque('Extruir', True); time.sleep(3); foto('boceto'); tecla('5') ; toque('ENTER', True, obligatorio=False); time.sleep(3); foto('pieza3d')
# --- un DWG de verdad
def p12():
    adb('shell am start -a android.intent.action.VIEW -t application/octet-stream -d file:///sdcard/Download/example_2000.dwg -n %s/.MainActivity' % D); time.sleep(6); foto('dwg_como'); toque('Plano', obligatorio=False); time.sleep(8); foto('dwg_plano'); toque('ChpWork', True, obligatorio=False); time.sleep(6); foto('dwg_chpwork')

for i, f in enumerate([p1, p2, p3, p4, p5, p6, p7, p8, p9, p10, p11, p12]): parte(str(i + 1), f)
final(D)
