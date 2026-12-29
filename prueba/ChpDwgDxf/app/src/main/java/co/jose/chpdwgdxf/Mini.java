package co.jose.chpdwgdxf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import co.jose.chpdxf.Completo;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.DibujoCapas;
import co.jose.chpdxf.Montaje;

/** v1.1 · La imagen de cada plano: la que AutoCAD guardó dentro del DWG o, si ya está convertido, el dibujo limpio. */
final class Mini {
    private static final int W = 320, H = 240;
    private static final byte[] SENA = {0x1F, 0x25, 0x6D, 0x07, (byte) 0xD4, 0x36, 0x28, 0x28, (byte) 0x9D, 0x57, (byte) 0xCA, 0x3F, (byte) 0x9D, 0x44, 0x10, 0x2B};
    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(24 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private static final java.util.Set<String> sin = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private static final Handler ui = new Handler(Looper.getMainLooper());
    // lo último que se pidió se hace primero: es lo que él está mirando
    private static final ThreadPoolExecutor ex = new ThreadPoolExecutor(2, 2, 8, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() { @Override public boolean offer(Runnable r) { return offerFirst(r); } }, r -> { Thread t = new Thread(r, "mini"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    static { ex.allowCoreThreadTimeOut(true); }
    private Mini() { }

    interface Fin { void listo(boolean hay); }

    static void poner(Context c, ImageView v, File dwg, long peso, long fecha, File dxf, boolean convertido, Fin fin) {
        String k = dwg.getPath() + "|" + peso + "|" + fecha + "|" + (convertido ? dxf.lastModified() : 0); v.setTag(k); Bitmap b = mem.get(k); if (b != null) { v.setImageBitmap(b); fin.listo(true); return; }
        v.setImageDrawable(null); if (sin.contains(k)) { fin.listo(false); return; } Context a = c.getApplicationContext();
        ex.execute(() -> {
            if (!k.equals(v.getTag())) return; Bitmap x = null; File g = new File(a.getCacheDir(), "mini/" + Integer.toHexString(k.hashCode()) + "_" + k.length() + ".png");
            try { if (g.exists()) x = BitmapFactory.decodeFile(g.getPath()); if (x == null) { if (convertido) x = deDxf(dxf); if (x == null) x = deDwg(dwg); if (x != null) { g.getParentFile().mkdirs(); try (FileOutputStream o = new FileOutputStream(g)) { x.compress(Bitmap.CompressFormat.PNG, 100, o); } } } } catch (Throwable ignored) { }
            Bitmap y = x; if (y != null) mem.put(k, y); else sin.add(k); ui.post(() -> { if (!k.equals(v.getTag())) return; if (y != null) v.setImageBitmap(y); fin.listo(y != null); });
        });
    }

    private static Bitmap deDxf(File f) {
        if (f.length() > 12 << 20) return null;
        try { Completo t = Motor.completo(f, "x"); Montaje m = t.marcado ? null : t.piezas(); if (m == null || !t.propio && !Completo.esMatriz(m)) { double[] c = t.caja(false); double e = Math.min((W - 16) / Math.max(1e-6, c[2] - c[0]), (H - 16) / Math.max(1e-6, c[3] - c[1])); Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565); Canvas k = new Canvas(b); k.drawColor(Color.WHITE); DibujoCapas d = new DibujoCapas(t); d.fino = 1; d.pintar(k, false, e, W / 2.0 - (c[0] + c[2]) / 2 * e, H / 2.0 + (c[1] + c[3]) / 2 * e, W, H); return b; }
            if (m.piezas.isEmpty()) return null; double[] c = m.caja(); double w = Math.max(0.1, c[2] - c[0]), h = Math.max(0.1, c[3] - c[1]), e = Math.min((W - 24) / w, (H - 24) / h);
            Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565); Canvas k = new Canvas(b); k.drawColor(Color.WHITE); Dibujo d = new Dibujo(); boolean solo = m.solo(); d.borde = solo ? 3 : 1.3f; d.fino = solo ? 2.4f : 1; d.raya = solo ? 1.2f : 0.5f; d.minimo = 26; d.pintar(k, m, e, W / 2.0 - (c[0] + c[2]) / 2 * e, H / 2.0 + (c[1] + c[3]) / 2 * e); return b; }
        catch (Throwable t) { return null; }
    }

    // ---------------- la imagen que viene dentro del DWG ----------------

    static Bitmap deDwg(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] h = new byte[17]; r.readFully(h); if (h[0] != 'A' || h[1] != 'C') return null; long p = le(h, 13); if (p < 17 || p + 21 > r.length()) return null;
            r.seek(p); byte[] s = new byte[21]; r.readFully(s); for (int i = 0; i < 16; i++) if (s[i] != SENA[i]) return null; int n = s[20] & 0xFF; if (n == 0 || n > 8) return null; byte[] q = new byte[9 * n]; r.readFully(q);
            for (int i = 0; i < n; i++) { int t = q[9 * i]; long a = le(q, 9 * i + 1), l = le(q, 9 * i + 5); if ((t != 2 && t != 6) || l < 60 || l > 8 << 20 || a + l > r.length()) continue; byte[] b = new byte[(int) l]; r.seek(a); r.readFully(b); int[][] m = t == 6 ? png(b) : dib(b); if (m != null) return limpia(m[0], m[1][0], m[1][1]); }
            return null;
        }
    }
    private static long le(byte[] b, int i) { return (b[i] & 0xFFL) | (b[i + 1] & 0xFFL) << 8 | (b[i + 2] & 0xFFL) << 16 | (b[i + 3] & 0xFFL) << 24; }
    private static int[][] png(byte[] b) { Bitmap x = BitmapFactory.decodeByteArray(b, 0, b.length); if (x == null) return null; int w = x.getWidth(), h = x.getHeight(); int[] p = new int[w * h]; x.getPixels(p, 0, w, 0, 0, w, h); for (int i = 0; i < p.length; i++) if (p[i] >>> 24 < 40) p[i] = 0xFFFFFFFF; return new int[][]{p, {w, h}}; }
    /** Un mapa de bits de Windows sin su cabecera de archivo. */
    static int[][] dib(byte[] b) {
        int hs = (int) le(b, 0), w = (int) le(b, 4), h = (int) le(b, 8), bp = (b[14] & 0xFF) | (b[15] & 0xFF) << 8, comp = (int) le(b, 16); boolean abajo = h > 0; h = Math.abs(h); if (hs < 40 || comp != 0 || w < 4 || h < 4 || w > 4000 || h > 4000 || (bp != 1 && bp != 4 && bp != 8 && bp != 24 && bp != 32)) return null;
        int nc = (int) le(b, 32); if (bp <= 8 && (nc <= 0 || nc > 1 << bp)) nc = 1 << bp; if (bp > 8) nc = 0; int d = hs + 4 * nc, st = (w * bp + 31) / 32 * 4; if (d + (long) st * h > b.length + 4L) return null; int[] p = new int[w * h];
        for (int y = 0; y < h; y++) { int f = d + (abajo ? h - 1 - y : y) * st; for (int x = 0; x < w; x++) { int o; if (bp >= 24) { o = f + x * bp / 8; if (o + 2 >= b.length) continue; p[y * w + x] = 0xFF000000 | (b[o + 2] & 0xFF) << 16 | (b[o + 1] & 0xFF) << 8 | (b[o] & 0xFF); continue; } o = f + x * bp / 8; if (o >= b.length) continue; int v = (b[o] & 0xFF) >> (8 - bp - (x * bp) % 8) & ((1 << bp) - 1); if (v >= nc) v = 0; int c = hs + 4 * v; p[y * w + x] = 0xFF000000 | (b[c + 2] & 0xFF) << 16 | (b[c + 1] & 0xFF) << 8 | (b[c] & 0xFF); } }
        return new int[][]{p, {w, h}};
    }
    /** El fondo queda blanco, las líneas negras, y se recorta lo vacío. */
    private static Bitmap limpia(int[] p, int w, int h) {
        java.util.HashMap<Integer, Integer> n = new java.util.HashMap<>(); int fo = p[0], mx = 0; for (int i = 0; i < p.length; i++) { int c = n.merge(p[i], 1, Integer::sum); if (c > mx) { mx = c; fo = p[i]; } }
        int x0 = w, y0 = h, x1 = -1, y1 = -1; for (int i = 0; i < p.length; i++) { int c = p[i], d = Math.abs((c >> 16 & 255) - (fo >> 16 & 255)) + Math.abs((c >> 8 & 255) - (fo >> 8 & 255)) + Math.abs((c & 255) - (fo & 255)); int g = 255 - Math.min(255, d * 2); p[i] = 0xFF000000 | g << 16 | g << 8 | g; if (g < 160) { int x = i % w, y = i / w; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); } }
        if (x1 < 0) return null; x0 = Math.max(0, x0 - 3); y0 = Math.max(0, y0 - 3); x1 = Math.min(w - 1, x1 + 3); y1 = Math.min(h - 1, y1 + 3); int a = x1 - x0 + 1, b = y1 - y0 + 1; int[] q = new int[a * b]; for (int y = 0; y < b; y++) System.arraycopy(p, (y + y0) * w + x0, q, y * a, a); return Bitmap.createBitmap(q, a, b, Bitmap.Config.RGB_565);
    }
}
