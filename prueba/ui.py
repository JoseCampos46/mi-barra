import subprocess, re, time, os, sys, html
os.makedirs('fotos', exist_ok=True)
def sh(c, t=120): return subprocess.run(c, shell=True, capture_output=True, text=True, timeout=t).stdout
def adb(c, t=120): return sh('adb ' + c, t)
n = [0]
def foto(q):
    n[0] += 1; sh('adb exec-out screencap -p > "fotos/%02d_%s.png"' % (n[0], q))
def nodos():
    for _ in range(4):
        adb('shell uiautomator dump /sdcard/u.xml'); x = adb('shell cat /sdcard/u.xml')
        if '<node' in x: break
        time.sleep(1)
    o = []
    for m in re.finditer(r'<node [^>]*>', x):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(0))); b = list(map(int, re.findall(r'\d+', a.get('bounds', '[0,0][0,0]'))))
        o.append((html.unescape(a.get('text', '')), html.unescape(a.get('content-desc', '')), b))
    return o
def hallar(q, exacto=False):
    for t, d, b in nodos():
        for s in (t, d):
            if s and (s == q if exacto else q.lower() in s.lower()): return b
    return None
def toque(q, exacto=False, espera=15, largo=False, obligatorio=True):
    f = time.time() + espera
    while time.time() < f:
        b = hallar(q, exacto)
        if b:
            x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
            adb('shell input swipe %d %d %d %d 900' % (x, y, x, y) if largo else 'shell input tap %d %d' % (x, y)); time.sleep(1.2); return True
        time.sleep(1)
    print('NO HALLÉ', q, [t for t, d, b in nodos() if t][:40])
    if obligatorio: fallas.append('no hallé ' + q); foto('FALTA')
    return False
def tap(x, y): adb('shell input tap %d %d' % (x, y)); time.sleep(1)
fallas = []
def final(paquete):
    log = adb('logcat -d -b crash'); open('fotos/caidas.txt', 'w').write(log); open('fotos/log.txt', 'w').write(adb('logcat -d -t 3000'))
    if 'FATAL' in log: fallas.append('SE CAYÓ'); print(log[:4000])
    print('FALLAS:', fallas); open('fotos/fallas.txt', 'w').write('\n'.join(fallas))
