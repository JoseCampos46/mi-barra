import sys; sys.path.insert(0, 'prueba')
from ui import *
P = 'co.jose.chpdwgdxf'
print(sh('adb install -r prueba/ChpDwgDxf/app/build/outputs/apk/release/app-release.apk'))
adb('shell mkdir -p "/sdcard/Download/Planos William/Perfiles/Tubos" "/sdcard/Download/Planos William/Planos 1"')
for a in ['Polygon', 'Donut', 'PolyLine2D', 'Polyline']: adb('push muestras/%s.dwg "/sdcard/Download/Planos William/Perfiles/Tubos/"' % a)
for a in ['Leader', 'HatchG', 'Text', 'example_2000', 'TS1', 'Line', 'Polygon']: adb('push muestras/%s.dwg "/sdcard/Download/Planos William/Planos 1/"' % a)
adb('shell appops set %s MANAGE_EXTERNAL_STORAGE allow' % P); adb('shell am start -n %s/.MainActivity' % P); time.sleep(6); foto('inicio')
toque('Planos 1'); foto('carpeta'); toque('Lista'); toque('example_2000'); time.sleep(2); foto('modo_uno'); toque('Convertir', espera=5); time.sleep(3); foto('leer_o_no')
if hallar('Convertir sin leer'): toque('Convertir sin leer')
time.sleep(6); foto('plano_abierto'); toque('Zoom', True); foto('zoom'); toque('Cambiar', True, obligatorio=False); foto('cambiar'); toque('Perfil', True, obligatorio=False); foto('perfil_escogido'); toque('Convertir', obligatorio=False)
if hallar('Convertir sin leer'): toque('Convertir sin leer')
time.sleep(5); foto('como_perfil'); toque('Sí, como', espera=2, obligatorio=False); time.sleep(3)
adb('shell input keyevent 4'); time.sleep(1); foto('atras'); adb('shell input keyevent 4'); time.sleep(1); foto('atras2')
toque('Carpeta', True); foto('raiz'); toque('Convertir'); time.sleep(1); foto('pregunta'); toque('Todos', True, espera=3, obligatorio=False); time.sleep(1); foto('modo_varios'); toque('Convertir '); time.sleep(2); foto('leer'); toque('Leerla y convertir', espera=5, obligatorio=False); time.sleep(3); foto('tanda')
f = time.time() + 120
while time.time() < f and not hallar('Terminó'): time.sleep(2)
foto('resultado'); adb('shell input swipe 500 1500 500 500 300'); time.sleep(1); foto('resultado2')
toque('Menú'); foto('menu'); toque('Librería de perfiles'); foto('libreria'); toque('Cerrar', obligatorio=False)
toque('Inicio', True, obligatorio=False); toque('Planos 1', obligatorio=False); toque('Polygon', espera=6, obligatorio=False); time.sleep(4); foto('poligono'); toque('Nombres', espera=4, obligatorio=False); foto('nombres')
b = nodos(); y = [x for x in b if '×' in x[0] or 'librer' in x[0].lower()]
if y: tap((y[0][2][0] + y[0][2][2]) // 2, (y[0][2][1] + y[0][2][3]) // 2); foto('nombre'); adb('shell input text X-99'); foto('escrito'); toque('Guardar', espera=4, obligatorio=False); time.sleep(2); foto('guardado')
print(adb('shell find /sdcard/Download/MiBarra -type f')); final(P)
