package com.chepe.chppdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** La hoja de lectura: todas las hojas una debajo de otra, lupa con dos dedos y letra nítida al acercar. */
public class Visor extends View {
    static final int VER = 0, RESALTAR = 1, DIBUJAR = 2, COPIAR = 3, BORRAR = 4;
    static final float MAXIMO = 8f;

    interface Avisos {
        void seMovio();                       // cambió la hoja o el porcentaje
        void cambio();                        // se puso, movió o quitó algo
        void escogio(int hoja, int a, int b, boolean termino);
        void pideTexto(int hoja, Runnable listo);
        void tocoMarca(Marca m);
        void toque();
    }

    Avisos avisos;
    int modo = VER, colorResalte = 0xFFFFEB3B, colorTrazo = 0xFF1A237E;
    float grueso = 2.2f;
    boolean noche;
    final ArrayList<Marca> marcas = new ArrayList<>();
    final Map<Integer, TextoHoja> textos = new HashMap<>();
    Marca marcada;                            // firma o texto que se está moviendo
    int selHoja = -1, selA, selB;             // texto escogido para copiar
    int leeHoja = -1, leeA, leeB;             // frase que se está leyendo
    final List<int[]> hallados = new ArrayList<>(); // {hoja, desde, hasta}
    int hallado = -1;

    private PdfRenderer pdf;
    private float[] anchos = new float[0], altos = new float[0], tope = new float[0];
    private float largo;                      // alto de todas las hojas con lupa 1
    private float z = 1, ox, oy;
    private final float d = getResources().getDisplayMetrics().density;
    private final float hueco = 8 * d;
    private final OverScroller rueda;
    private final GestureDetector gestos;
    private final ScaleGestureDetector lupa;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Object llave = new Object();
    private int turno;                        // sube al abrir otro PDF: lo viejo se bota
    private final LinkedHashMap<Integer, Bitmap> fotos = new LinkedHashMap<>(8, 0.75f, true);
    private final HashSet<Integer> pedidas = new HashSet<>();
    private Bitmap nitida; private RectF nitidaEn; private float nitidaZ; private int pideNitida;
    private final Paint pFoto = new Paint(Paint.FILTER_BITMAP_FLAG), pp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Marca trazo; private int arrastra; private float ux, uy; private boolean dosDedos, movio; private int inicioSel = -1;

    public Visor(Context c) {
        super(c);
        rueda = new OverScroller(c);
        setContentDescription("Hoja del PDF");
        lupa = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector g) {
                acercar(z * g.getScaleFactor(), g.getFocusX(), g.getFocusY());
                return true;
            }
        });
        lupa.setQuickScaleEnabled(false);
        gestos = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { rueda.forceFinished(true); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                ox += dx; oy += dy; acomodar(); return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                rueda.fling((int) ox, (int) oy, (int) -vx, (int) -vy, 0, (int) maxX(), 0, (int) maxY());
                postInvalidateOnAnimation(); return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (modo != VER) return false;
                animarLupa(z < 1.5f ? 2.5f : 1f, e.getX(), e.getY()); return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (modo == VER && selHoja >= 0) { soltarSeleccion(); if (avisos != null) avisos.escogio(-1, 0, 0, true); }
                if (avisos != null) avisos.toque();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (modo != VER || marcada != null) return;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                final float[] p = aHoja(e.getX(), e.getY());
                if (p == null) return;
                conTexto((int) p[0], () -> {
                    TextoHoja t = textos.get((int) p[0]);
                    int i = t == null ? -1 : t.cerca(p[1], p[2]);
                    if (i < 0) return;
                    int[] w = t.palabra(i);
                    selHoja = (int) p[0]; selA = w[0]; selB = w[1]; inicioSel = w[0];
                    invalidate();
                    if (avisos != null) avisos.escogio(selHoja, selA, selB, true);
                });
            }
        });
    }

    // ---------- abrir y cerrar ----------
    void abrir(File f) throws Exception {
        PdfRenderer nuevo = new PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
        synchronized (llave) {
            if (pdf != null) try { pdf.close(); } catch (Exception ignored) {}
            pdf = nuevo; turno++;
            int n = pdf.getPageCount();
            anchos = new float[n]; altos = new float[n]; tope = new float[n];
            for (int i = 0; i < n; i++) {
                PdfRenderer.Page p = pdf.openPage(i);
                anchos[i] = Math.max(1, p.getWidth()); altos[i] = Math.max(1, p.getHeight());
                p.close();
            }
        }
        fotos.clear(); pedidas.clear(); nitida = null; textos.clear(); hallados.clear(); hallado = -1;
        selHoja = leeHoja = -1; marcada = null; z = 1; ox = oy = 0;
        medir(); invalidate(); movido();
    }

    /** Cambia solo la imagen de las hojas (mismo PDF con las casillas pegadas), sin mover nada. */
    void cambiarImagen(File f) {
        try {
            PdfRenderer n = new PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
            synchronized (llave) { if (pdf != null) try { pdf.close(); } catch (Exception ignored) {} pdf = n; turno++; }
            fotos.clear(); pedidas.clear(); nitida = null; invalidate(); movido();
        } catch (Exception e) { android.util.Log.w("ChpPdf", "imagen", e); }
    }

    void cerrar() {
        turno++;
        hilo.execute(() -> { synchronized (llave) { if (pdf != null) try { pdf.close(); } catch (Exception ignored) {} pdf = null; } });
        fotos.clear(); nitida = null; tope = new float[0]; anchos = altos = tope; invalidate();
    }
    void morir() { cerrar(); hilo.shutdown(); }

    int hojas() { return tope.length; }
    float ancho(int i) { return anchos[i]; }
    float alto(int i) { return altos[i]; }

    private float base(int i) { return getWidth() / anchos[i]; }

    private void medir() {
        float y = 0;
        for (int i = 0; i < tope.length; i++) { tope[i] = y; y += altos[i] * base(i) + hueco; }
        largo = Math.max(1, y - hueco);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w == 0) return;
        int hoja = 0; float parte = 0;
        if (ow > 0 && tope.length > 0) { hoja = hojaEn(oy); parte = (oy / z - tope[hoja]) / Math.max(1, altos[hoja] * ow / anchos[hoja]); }
        medir();
        if (w != ow) { fotos.clear(); pedidas.clear(); }
        nitida = null;
        if (ow > 0 && w != ow && tope.length > 0) { ox = ox * w / ow; oy = (tope[hoja] + parte * altos[hoja] * base(hoja)) * z; }
        acomodar();
    }

    private float maxX() { return Math.max(0, getWidth() * z - getWidth()); }
    private float maxY() { return Math.max(0, largo * z - getHeight()); }
    private float corrX() { return getWidth() * z < getWidth() ? (getWidth() - getWidth() * z) / 2 : 0; }
    private float corrY() { return largo * z < getHeight() ? (getHeight() - largo * z) / 2 : 0; }

    private void acomodar() {
        ox = Math.max(0, Math.min(maxX(), ox)); oy = Math.max(0, Math.min(maxY(), oy));
        invalidate(); movido();
    }
    private void movido() {
        if (avisos != null) avisos.seMovio();
        final int t = ++pideNitida;
        ui.postDelayed(() -> { if (t == pideNitida && rueda.isFinished()) pedirNitida(); }, 130);
    }

    float lupa() { return z; }
    void acercar(float nz, float fx, float fy) {
        nz = Math.max(1f, Math.min(MAXIMO, nz));
        float cx = (ox + fx - corrX()) / z, cy = (oy + fy - corrY()) / z;
        z = nz;
        ox = cx * z - fx + corrX(); oy = cy * z - fy + corrY();
        acomodar();
    }
    void animarLupa(final float hasta, final float fx, final float fy) {
        final float de = z; final long t0 = System.currentTimeMillis();
        post(new Runnable() { public void run() {
            float t = Math.min(1, (System.currentTimeMillis() - t0) / 200f); t = t * (2 - t);
            acercar(de + (hasta - de) * t, fx, fy);
            if (t < 1) postOnAnimation(this);
        }});
    }

    @Override public void computeScroll() {
        if (rueda.computeScrollOffset()) { ox = rueda.getCurrX(); oy = rueda.getCurrY(); acomodar(); postInvalidateOnAnimation(); }
    }

    int hojaEn(float y) {
        int r = 0;
        for (int i = 0; i < tope.length; i++) if (tope[i] * z <= y + 1) r = i; else break;
        return r;
    }
    int hojaActual() { return tope.length == 0 ? 0 : oy >= maxY() - 1 && maxY() > 0 ? tope.length - 1 : hojaEn(oy + getHeight() * 0.4f - corrY()); }

    void irA(int hoja) { if (hoja < 0 || hoja >= tope.length) return; rueda.forceFinished(true); oy = tope[hoja] * z; acomodar(); }

    /** Lleva a la vista un cuadro de una hoja (la palabra encontrada, la frase que se lee). */
    void mostrar(int hoja, RectF c, boolean siempre) {
        if (hoja >= tope.length) return;
        RectF s = aPantalla(hoja, c);
        if (!siempre && s.top > getHeight() * 0.08f && s.bottom < getHeight() * 0.85f && (s.left >= -2 && s.right <= getWidth() + 2 || s.width() > getWidth())) return;
        int nx = (int) ox, ny = (int) (oy + s.top - getHeight() * 0.25f);
        if (s.left < 0 || s.right > getWidth()) nx = (int) (ox + s.left - 20 * d);
        nx = (int) Math.max(0, Math.min(maxX(), nx)); ny = (int) Math.max(0, Math.min(maxY(), ny));
        rueda.forceFinished(true);
        rueda.startScroll((int) ox, (int) oy, nx - (int) ox, ny - (int) oy, 280);
        postInvalidateOnAnimation();
    }

    private Matrix matriz(int i) {
        float e = base(i) * z; Matrix m = new Matrix();
        m.setScale(e, e); m.postTranslate(corrX() - ox, corrY() + tope[i] * z - oy);
        return m;
    }
    RectF aPantalla(int i, RectF r) { RectF s = new RectF(r); matriz(i).mapRect(s); return s; }
    /** {hoja, x, y} en puntos, o null si se tocó fuera. */
    float[] aHoja(float px, float py) {
        if (tope.length == 0) return null;
        int i = hojaEn(py + oy - corrY());
        return conHoja(i, px, py);
    }
    private float[] conHoja(int i, float px, float py) {
        float e = base(i) * z;
        return new float[]{i, Math.max(0, Math.min(anchos[i], (px - corrX() + ox) / e)), Math.max(0, Math.min(altos[i], (py - corrY() - tope[i] * z + oy) / e))};
    }

    // ---------- dibujar ----------
    @Override protected void onDraw(Canvas c) {
        c.drawColor(noche ? 0xFF121212 : 0xFF9E9E9E);
        pFoto.setColorFilter(noche ? NOCHE : null);
        RectF pant = new RectF(0, 0, getWidth(), getHeight());
        for (int i = 0; i < tope.length; i++) {
            RectF r = aPantalla(i, new RectF(0, 0, anchos[i], altos[i]));
            if (r.bottom < 0) continue;
            if (r.top > getHeight()) break;
            pp.setStyle(Paint.Style.FILL); pp.setColor(noche ? Color.BLACK : Color.WHITE); c.drawRect(r, pp);
            Bitmap b = fotos.get(i);
            if (b != null) c.drawBitmap(b, null, r, pFoto); else pedir(i);
        }
        if (nitida != null && nitidaEn != null && nitidaZ == z) {
            RectF n = new RectF(nitidaEn); n.offset(corrX() - ox, corrY() - oy);
            if (RectF.intersects(n, pant)) c.drawBitmap(nitida, null, n, pFoto);
        }
        int act = hojaActual();
        if (act + 1 < tope.length) pedir(act + 1);
        if (act > 0) pedir(act - 1);
        for (int i = 0; i < tope.length; i++) {
            RectF r = aPantalla(i, new RectF(0, 0, anchos[i], altos[i]));
            if (r.bottom < 0) continue;
            if (r.top > getHeight()) break;
            c.save(); c.clipRect(r); c.concat(matriz(i));
            for (Marca m : marcas) if (m.hoja == i) m.dibujar(c, noche);
            if (trazo != null && trazo.hoja == i) trazo.dibujar(c, noche);
            TextoHoja t = textos.get(i);
            if (t != null) {
                for (int k = 0; k < hallados.size(); k++) { int[] h = hallados.get(k); if (h[0] == i) cuadros(c, t.cuadros(h[1], h[2]), k == hallado ? 0x88FF6D00 : 0x66FFD600); }
                if (leeHoja == i) cuadros(c, t.cuadros(leeA, leeB), 0x554CAF50);
                if (selHoja == i) cuadros(c, t.cuadros(selA, selB), 0x552196F3);
            }
            c.restore();
        }
        if (marcada != null && marcada.hoja < tope.length) {
            RectF r = aPantalla(marcada.hoja, marcada.caja());
            pp.setStyle(Paint.Style.STROKE); pp.setStrokeWidth(2 * d); pp.setColor(0xFF1565C0); c.drawRect(r, pp);
            float q = aparte(r); manija(c, r.right + q, r.top - q, 0xFFC62828, true); manija(c, r.right + q, r.bottom + q, 0xFF1565C0, false);
        }
    }
    private static final ColorMatrixColorFilter NOCHE = new ColorMatrixColorFilter(new ColorMatrix(new float[]{-0.93f, 0, 0, 0, 250, 0, -0.93f, 0, 0, 250, 0, 0, -0.93f, 0, 250, 0, 0, 0, 1, 0}));
    private void cuadros(Canvas c, List<RectF> l, int color) { pp.setStyle(Paint.Style.FILL); pp.setColor(color); for (RectF r : l) c.drawRect(r, pp); }
    /** En lo pequeño las dos bolitas se separan para no tocar una por otra. */
    private float aparte(RectF r) { return Math.max(4 * d, (46 * d - r.height()) / 2); }
    private void manija(Canvas c, float x, float y, int color, boolean equis) {
        pp.setStyle(Paint.Style.FILL); pp.setColor(color); c.drawCircle(x, y, 15 * d, pp);
        pp.setColor(Color.WHITE); pp.setStyle(Paint.Style.STROKE); pp.setStrokeWidth(2.4f * d); float k = 5 * d;
        c.drawLine(x - k, y - k, x + k, y + k, pp);
        if (equis) c.drawLine(x + k, y - k, x - k, y + k, pp);
        else { c.drawLine(x + k, y + k, x + k, y, pp); c.drawLine(x + k, y + k, x, y + k, pp); c.drawLine(x - k, y - k, x - k, y, pp); c.drawLine(x - k, y - k, x, y - k, pp); }
    }

    private void pedir(final int i) {
        if (fotos.containsKey(i) || pedidas.contains(i) || getWidth() == 0) return;
        pedidas.add(i);
        final int t = turno, w = Math.min(getWidth(), 1440);
        hilo.execute(() -> {
            Bitmap b = null;
            try { if (t == turno) b = pintar(i, w); } catch (Throwable e) { android.util.Log.w("ChpPdf", "hoja " + i, e); }
            final Bitmap f = b;
            ui.post(() -> {
                if (t != turno) return;
                pedidas.remove(i);
                if (f == null) return;
                fotos.put(i, f);
                int act = hojaActual();
                while (fotos.size() > 5) {
                    int lejos = -1; for (int k : fotos.keySet()) if (lejos < 0 || Math.abs(k - act) > Math.abs(lejos - act)) lejos = k;
                    fotos.remove(lejos);
                }
                invalidate();
            });
        });
    }

    /** Una hoja completa a ese ancho en pixeles. */
    Bitmap pintar(int i, int w) {
        synchronized (llave) {
            if (pdf == null) return null;
            PdfRenderer.Page p = pdf.openPage(i);
            try {
                int h = Math.max(1, Math.round((float) w * p.getHeight() / p.getWidth()));
                if (h > w * 5) h = w * 5;
                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.WHITE);
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return b;
            } finally { p.close(); }
        }
    }

    /** Al parar de mover, vuelve a pintar SOLO lo que se ve, al tamaño real de la lupa: por eso la letra queda nítida. */
    private void pedirNitida() {
        if (z < 1.05f && getWidth() <= 1440 || getWidth() == 0 || tope.length == 0) { nitida = null; return; }
        final int t = turno, w = getWidth(), h = getHeight(); final float zz = z, x = ox, y = oy, cx = corrX(), cy = corrY();
        final int marca = pideNitida;
        final List<int[]> ver = new ArrayList<>(); final List<Matrix> ms = new ArrayList<>(); final List<RectF> rs = new ArrayList<>();
        for (int i = 0; i < tope.length; i++) {
            RectF r = aPantalla(i, new RectF(0, 0, anchos[i], altos[i]));
            if (r.bottom > 0 && r.top < h) { ver.add(new int[]{i}); ms.add(matriz(i)); rs.add(r); }
        }
        hilo.execute(() -> {
            if (t != turno || marca != pideNitida) return;
            try {
                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                for (int k = 0; k < ver.size(); k++) {
                    Rect clip = new Rect(); rs.get(k).roundOut(clip);
                    if (!clip.intersect(0, 0, w, h)) continue;
                    Canvas cv = new Canvas(b); Paint bl = new Paint(); bl.setColor(Color.WHITE); cv.drawRect(clip, bl);
                    synchronized (llave) {
                        if (pdf == null || t != turno) return;
                        PdfRenderer.Page p = pdf.openPage(ver.get(k)[0]);
                        try { p.render(b, clip, ms.get(k), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); } finally { p.close(); }
                    }
                }
                ui.post(() -> { if (t == turno && zz == z) { nitida = b; nitidaZ = zz; nitidaEn = new RectF(x - cx, y - cy, x - cx + w, y - cy + h); invalidate(); } });
            } catch (Throwable e) { android.util.Log.w("ChpPdf", "nitida", e); }
        });
    }

    // ---------- dedos ----------
    private void conTexto(int hoja, Runnable r) {
        if (textos.containsKey(hoja)) r.run(); else if (avisos != null) avisos.pideTexto(hoja, r);
    }
    void soltarSeleccion() { selHoja = -1; invalidate(); }

    void poner(Marca m) { marcas.add(m); invalidate(); if (avisos != null) avisos.cambio(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (tope.length == 0) return false;
        lupa.onTouchEvent(e);
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) { dosDedos = false; movio = false; arrastra = 0; ux = e.getX(); uy = e.getY(); }
        if (a == MotionEvent.ACTION_POINTER_DOWN) { dosDedos = true; trazo = null; arrastra = 0; }
        if (dosDedos) { gestos.onTouchEvent(e); return true; }

        if (marcada != null) {
            RectF r = aPantalla(marcada.hoja, marcada.caja());
            if (a == MotionEvent.ACTION_DOWN) {
                float lim = 24 * d, q = aparte(r);
                if (Math.hypot(ux - r.right - q, uy - r.top + q) < lim) { marcas.remove(marcada); marcada = null; invalidate(); if (avisos != null) avisos.cambio(); arrastra = 9; return true; }
                if (Math.hypot(ux - r.right - q, uy - r.bottom - q) < lim) arrastra = 2;
                else { RectF g = new RectF(r); g.inset(-12 * d, -12 * d); arrastra = g.contains(ux, uy) ? 1 : 0; }
            }
            if (arrastra == 9) return true;
            if (arrastra > 0) {
                if (a == MotionEvent.ACTION_MOVE) {
                    float k = base(marcada.hoja) * z, dx = (e.getX() - ux) / k, dy = (e.getY() - uy) / k;
                    if (!movio && Math.hypot(e.getX() - ux, e.getY() - uy) < 6 * d) return true;
                    movio = true; ux = e.getX(); uy = e.getY();
                    if (arrastra == 1) mover(dx, dy); else agrandar(dx);
                    invalidate();
                } else if (a == MotionEvent.ACTION_UP) {
                    if (!movio && arrastra == 1 && avisos != null) avisos.tocoMarca(marcada);
                    else if (movio && avisos != null) avisos.cambio();
                    arrastra = 0;
                }
                return true;
            }
            if (a == MotionEvent.ACTION_UP && Math.hypot(e.getX() - ux, e.getY() - uy) < 8 * d && e.getEventTime() - e.getDownTime() < 400) { marcada = null; invalidate(); if (avisos != null) avisos.toque(); return true; }
            gestos.onTouchEvent(e);
            return true;
        }

        if (modo == VER) {
            if (a == MotionEvent.ACTION_UP && Math.hypot(e.getX() - ux, e.getY() - uy) < 8 * d && e.getEventTime() - e.getDownTime() < 350) {
                Marca m = marcaEn(e.getX(), e.getY(), true);
                if (m != null) { marcada = m; invalidate(); if (avisos != null) avisos.toque(); e.setAction(MotionEvent.ACTION_CANCEL); }
            }
            gestos.onTouchEvent(e);
            return true;
        }
        // con una herramienta en la mano: un dedo trabaja, dos dedos mueven y acercan
        if (a == MotionEvent.ACTION_DOWN) {
            float[] p = aHoja(e.getX(), e.getY());
            if (p == null) return true;
            final int h = (int) p[0];
            if (modo == DIBUJAR) { trazo = new Marca(Marca.TRAZO, h); trazo.color = colorTrazo; trazo.grueso = grueso; trazo.puntos.add(p[1]); trazo.puntos.add(p[2]); }
            else if (modo == RESALTAR || modo == COPIAR) {
                selHoja = -1; inicioSel = -1;
                final float fx = p[1], fy = p[2];
                conTexto(h, () -> {
                    TextoHoja t = textos.get(h); int i = t == null ? -1 : t.cerca(fx, fy);
                    if (i >= 0) { inicioSel = i; selHoja = h; selA = i; selB = i + 1; }
                    else if (modo == RESALTAR) { trazo = new Marca(Marca.RESALTE, h); trazo.color = colorResalte; trazo.cuadros.add(new RectF(fx, fy - 7, fx, fy + 7)); }
                    else if (avisos != null) avisos.escogio(h, 0, 0, true);
                    invalidate();
                });
            }
            invalidate();
        } else if (a == MotionEvent.ACTION_MOVE) {
            if (trazo != null) {
                for (int k = 0; k < e.getHistorySize(); k++) punto(e.getHistoricalX(k), e.getHistoricalY(k));
                punto(e.getX(), e.getY());
            } else if (selHoja >= 0 && inicioSel >= 0) {
                float[] p = conHoja(selHoja, e.getX(), e.getY());
                int i = textos.get(selHoja).cerca(p[1], p[2]);
                if (i >= 0) { selA = Math.min(i, inicioSel); selB = Math.max(i, inicioSel) + 1; }
            } else if (modo == BORRAR) borrarEn(e.getX(), e.getY());
            invalidate();
        } else if (a == MotionEvent.ACTION_UP) {
            if (modo == BORRAR) borrarEn(e.getX(), e.getY());
            else if (trazo != null) {
                Marca m = trazo; trazo = null;
                if (m.tipo != Marca.RESALTE || m.caja().width() > 3) poner(m);
            } else if (selHoja >= 0) {
                TextoHoja t = textos.get(selHoja);
                int[] x = t.palabra(selA), y = t.palabra(selB - 1); selA = x[0]; selB = y[1];
                if (modo == RESALTAR) {
                    Marca m = new Marca(Marca.RESALTE, selHoja); m.color = colorResalte; m.cuadros.addAll(t.cuadros(selA, selB));
                    selHoja = -1; if (!m.cuadros.isEmpty()) poner(m);
                } else if (avisos != null) avisos.escogio(selHoja, selA, selB, true);
            }
            invalidate();
        } else if (a == MotionEvent.ACTION_CANCEL) { trazo = null; invalidate(); }
        return true;
    }
    private void punto(float px, float py) {
        float[] p = conHoja(trazo.hoja, px, py);
        if (trazo.tipo == Marca.TRAZO) { trazo.puntos.add(p[1]); trazo.puntos.add(p[2]); }
        else { RectF r = trazo.cuadros.get(0); r.left = Math.min(r.left, p[1]); r.right = Math.max(r.right, p[1]); }
    }
    private Marca marcaEn(float px, float py, boolean soloMovibles) {
        float[] p = aHoja(px, py); if (p == null) return null;
        float lim = 10 * d / (base((int) p[0]) * z);
        for (int i = marcas.size() - 1; i >= 0; i--) {
            Marca m = marcas.get(i);
            if (m.hoja == (int) p[0] && (!soloMovibles || m.tipo >= Marca.TEXTO) && m.toca(p[1], p[2], lim)) return m;
        }
        return null;
    }
    private void borrarEn(float x, float y) { Marca m = marcaEn(x, y, false); if (m != null) { marcas.remove(m); if (avisos != null) avisos.cambio(); } }

    private void mover(float dx, float dy) {
        Marca m = marcada; m.x += dx; m.y += dy;
        // se puede pasar a la hoja de arriba o de abajo
        float cy = m.y + m.h / 2;
        if (cy < 0 && m.hoja > 0) { m.hoja--; m.y += altos[m.hoja]; }
        else if (cy > altos[m.hoja] && m.hoja + 1 < tope.length) { m.y -= altos[m.hoja]; m.hoja++; }
    }
    private void agrandar(float dx) {
        Marca m = marcada; float w = Math.max(14, m.w + dx), k = w / m.w;
        if (m.tipo == Marca.TEXTO) { m.letra = Math.max(4, Math.min(120, m.letra * k)); m.medirTexto(); } else { m.w = w; m.h *= k; }
    }
    /** El centro de lo que se ve, para poner ahí la firma o el texto nuevo. */
    float[] centro() { float[] p = aHoja(getWidth() / 2f, getHeight() / 2f); return p; }

    float posicion() { return tope.length == 0 ? 0 : oy / (largo * z); }
    void ponerPosicion(final float q) { post(() -> { oy = q * largo * z; acomodar(); }); }
}
