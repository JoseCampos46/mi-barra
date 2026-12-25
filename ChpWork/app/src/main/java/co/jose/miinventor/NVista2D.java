package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * v8.8 · Hoja del boceto (corazón nuevo).
 * Un dedo: correr la hoja · dos dedos: zoom. Cuando se pide un punto o un objeto, el dedo
 * mueve un cursor que va un poco ARRIBA del dedo (para ver lo que se toca) con imanes.
 */
final class NVista2D extends View {

    interface Oyente {
        void punto(double x, double y);
        void entidad(NBoceto.Ent e);
        void cota(Cota c);
        void etiqueta(int i);
    }

    /** v9.7 · COPY / MOVE como AutoCAD: el cuadrito se queda un ratico sobre el objeto, lo agarra y lo arrastra. */
    interface Agarre { void agarro(NBoceto.Ent e, double bx, double by); void solto(double x, double y, boolean movio); }

    interface Previa { void dibujar(Canvas c, NVista2D v, double mx, double my, boolean hayCursor); }

    static final class Cota {
        final RectF zona = new RectF();
        String clave;           // L, W, H, D, PX, PY
        NBoceto.Ent e;
        double valor;
        double borde;           // para PX / PY: la coordenada del borde de la cara
        NBoceto.Dim dim;        // v9.0: cota de AutoCAD (clave "DIM")
    }

    NBoceto b = new NBoceto();
    Oyente oyente;
    Agarre agarre;
    boolean agarrar;                 // v9.7: el comando deja agarrar con el cuadrito
    NBoceto.Ent agarrada;
    private double agX, agY;
    // v9.7 · OTRACK (rastreo): puntos agarrados al pasar cerca; muestran líneas punteadas horizontal / vertical
    boolean otrack = true;
    final ArrayList<double[]> rastreo = new ArrayList<>();
    private double[] guiaH, guiaV;   // punto que da la guía horizontal / vertical en este momento
    private final Runnable intentarAgarre = this::agarrarAhora;
    private void agarrarAhora() {
        if (!agarrar || !esperaEnt || !cur || agarrada != null || Double.isNaN(cx)) return;
        NBoceto.Ent en = b.tocar(cx, cy, 22 * dp / s);
        if (en == null) return;
        agarrada = en; agX = cx; agY = cy;
        esperaEnt = false; esperaPunto = true;
        base = new double[]{cx, cy};
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (agarre != null) agarre.agarro(en, cx, cy);
        invalidate();
    }
    Previa previa;
    boolean esperaPunto, esperaEnt;
    boolean snapEnd = true, snapMid = true, snapCen = true, snapQua = true, snapOri = true, orto = false;
    double[] base;                       // punto anterior (para ORTHO)
    NBoceto.Ent sel;
    final ArrayList<double[]> etiquetas = new ArrayList<>();
    final ArrayList<double[]> sueltas = new ArrayList<>();
    double ultX, ultY;
    // v9.1 · cajetín: el cuadrito para escribir la medida sale encima de lo que se tocó (como Inventor)
    String cajTitulo;              // null = no hay cajetín
    double cajX, cajY;
    java.util.function.Supplier<String> cajTexto;                    // v9.0: dónde fue el último toque (REGION, UNION…)
    double tolMundo() { return 22 * dp / s; }
    boolean fondoBlanco;
    boolean verCotas = true;
    double[][] resaltar;                 // v9.0: figura cerrada escogida (REGION / UNION / SUBTRACT)

    final float dp;
    double s = 1, tx, ty;
    private boolean listo;

    // cursor
    boolean cur;
    double cx = Double.NaN, cy = Double.NaN;
    NBoceto.Iman iman;
    private float fx, fy;

    final ArrayList<Cota> cotas = new ArrayList<>();

    private final Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG), pt = new Paint(Paint.ANTI_ALIAS_FLAG), pf = new Paint(Paint.ANTI_ALIAS_FLAG);

    static final int SUAVE = 0xFF8C9BB4, NARANJA = 0xFFFF9800, VERDE = 0xFF3CFF78, AZUL_PREVIA = 0xFF78C8FF;

    NVista2D(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        pl.setStyle(Paint.Style.STROKE);
        pl.setStrokeCap(Paint.Cap.ROUND);
        pt.setTextSize(13 * dp);
        pf.setStyle(Paint.Style.FILL);
    }

    // ---------------- coordenadas ----------------

    float sx(double x) { return (float) (tx + x * s); }
    float sy(double y) { return (float) (ty - y * s); }
    double mx(float x) { return (x - tx) / s; }
    double my(float y) { return (ty - y) / s; }

    int colTrazo() { return fondoBlanco ? 0xFF111111 : 0xFFE6ECF5; }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!listo && w > 0) { listo = true; zoomExtension(); }
    }

    void zoomExtension() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        double[] bb = {0, 0, 0, 0};
        boolean algo = false;
        ArrayList<double[]> pts = new ArrayList<>();
        for (NBoceto.Ent e : b.ents) {
            if (e.tipo == NBoceto.LIN) { pts.add(new double[]{e.x1, e.y1}); pts.add(new double[]{e.x2, e.y2}); }
            else if (e.tipo == NBoceto.REC) { for (double[] q : e.esquinas()) pts.add(q); }
            else { pts.add(new double[]{e.cx - e.d / 2, e.cy - e.d / 2}); pts.add(new double[]{e.cx + e.d / 2, e.cy + e.d / 2}); }
        }
        if (b.contorno != null) for (double[] q : b.contorno) pts.add(q);
        if (!pts.isEmpty()) {
            bb = NBoceto.caja(pts.toArray(new double[0][]));
            algo = true;
        }
        if (!algo) { bb = new double[]{0, 0, 300, 300}; }
        double bw = Math.max(bb[2] - bb[0], 10), bh = Math.max(bb[3] - bb[1], 10);
        s = Math.min(w * 0.72 / bw, h * 0.72 / bh);
        double mxc = (bb[0] + bb[2]) / 2, myc = (bb[1] + bb[3]) / 2;
        tx = w / 2.0 - mxc * s;
        ty = h / 2.0 + myc * s;
        invalidate();
    }

    // ---------------- toques ----------------

    private float x0, y0, lx, ly, d0, mx0, my0;
    private double s0, tx0, ty0;
    private boolean movio, dos;
    private int tagAbajo = -1;

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int pc = e.getPointerCount();
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = lx = x; y0 = ly = y; movio = false; dos = false;
                tagAbajo = tagEn(x, y);
                if (tagAbajo < 0 && (esperaPunto || esperaEnt)) { cur = true; cursor(x, y); }
                invalidate();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (pc >= 2) {
                    dos = true; cur = false; removeCallbacks(intentarAgarre);
                    d0 = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                    mx0 = (e.getX(0) + e.getX(1)) / 2; my0 = (e.getY(0) + e.getY(1)) / 2;
                    s0 = s; tx0 = tx; ty0 = ty;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dos && pc >= 2) {
                    float d = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                    float mmx = (e.getX(0) + e.getX(1)) / 2, mmy = (e.getY(0) + e.getY(1)) / 2;
                    double f = d0 > 10 ? d / d0 : 1;
                    double ns = Math.max(0.002, Math.min(400, s0 * f));
                    double qx = (mx0 - tx0) / s0, qy = (ty0 - my0) / s0;
                    s = ns; tx = mmx - qx * s; ty = mmy + qy * s;
                    invalidate();
                } else if (!dos) {
                    if (Math.hypot(x - x0, y - y0) > 8 * dp) movio = true;
                    if (cur) cursor(x, y);
                    else if (movio && tagAbajo < 0) { tx += x - lx; ty += y - ly; invalidate(); }
                }
                lx = x; ly = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (dos) { dos = false; invalidate(); return true; }
                if (tagAbajo >= 0 && tagEn(x, y) == tagAbajo) { int t = tagAbajo; tagAbajo = -1; if (oyente != null) oyente.etiqueta(t); return true; }
                removeCallbacks(intentarAgarre);
                if (cur && agarrada != null) {
                    cur = false;
                    boolean mv = Math.hypot(cx - agX, cy - agY) > 1e-6;
                    agarrada = null;
                    invalidate();
                    if (agarre != null) agarre.solto(cx, cy, mv);
                    return true;
                }
                if (cur) {
                    cur = false;
                    invalidate();
                    if (esperaPunto) { if (oyente != null) oyente.punto(cx, cy); }
                    else if (esperaEnt) {
                        ultX = cx; ultY = cy;   // v9.7: TRIM / EXTEND necesitan saber dónde se tocó
                        NBoceto.Ent en = b.tocar(cx, cy, 22 * dp / s);
                        if (en != null && oyente != null) oyente.entidad(en);
                    }
                    return true;
                }
                if (!movio) toque(x, y);
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(intentarAgarre);
                cur = false; dos = false; agarrada = null; invalidate();
                return true;
        }
        return true;
    }

    private int tagEn(float x, float y) {
        for (int i = 0; i < etiquetas.size(); i++) {
            double[] t = etiquetas.get(i);
            if (Math.hypot(x - (sx(t[0]) + 16 * dp), y - (sy(t[1]) - 16 * dp)) < 20 * dp) return i;
        }
        return -1;
    }

    private void toque(float x, float y) {
        ultX = mx(x); ultY = my(y);
        for (Cota c : cotas) {
            RectF r = new RectF(c.zona);
            r.inset(-10 * dp, -10 * dp);
            if (r.contains(x, y)) { if (oyente != null) oyente.cota(c); return; }
        }
        NBoceto.Ent en = b.tocar(mx(x), my(y), 22 * dp / s);
        if (oyente != null) oyente.entidad(en);
    }

    private void cursor(float x, float y) {
        fx = x; fy = y;
        float px = x, py = y - 70 * dp;
        double m1 = mx(px), m2 = my(py);
        iman = null;
        double best = 24 * dp;
        for (NBoceto.Iman i : b.imanes()) {
            if (!activo(i.tipo)) continue;
            double d = Math.hypot(sx(i.x) - px, sy(i.y) - py);
            if (d < best) { best = d; iman = i; }
        }
        guiaH = null; guiaV = null;
        if (iman != null) {
            cx = iman.x; cy = iman.y;
            // v9.7: OTRACK · el punto por donde pasa queda "agarrado" (crucecita) para alinearse con él
            if (otrack && esperaPunto) {
                boolean ya = false;
                for (double[] q : rastreo) if (Math.abs(q[0] - cx) < 1e-9 && Math.abs(q[1] - cy) < 1e-9) ya = true;
                if (!ya) { rastreo.add(new double[]{cx, cy}); if (rastreo.size() > 4) rastreo.remove(0); }
            }
        }
        else if (orto && base != null) {
            if (Math.abs(m1 - base[0]) >= Math.abs(m2 - base[1])) { cx = m1; cy = base[1]; } else { cx = base[0]; cy = m2; }
        } else { cx = m1; cy = m2; }
        if (iman == null && otrack && esperaPunto) {
            double tol = 10 * dp / s, bh = tol, bv = tol;
            ArrayList<double[]> cand = new ArrayList<>(rastreo);
            if (base != null) cand.add(base);
            for (double[] q : cand) {
                if (Math.abs(m2 - q[1]) < bh && !(orto && base != null && cx == base[0])) { bh = Math.abs(m2 - q[1]); guiaH = q; }
                if (Math.abs(m1 - q[0]) < bv && !(orto && base != null && cy == base[1])) { bv = Math.abs(m1 - q[0]); guiaV = q; }
            }
            if (guiaH != null) cy = guiaH[1];
            if (guiaV != null) cx = guiaV[0];
        }
        if (agarrar && esperaEnt && agarrada == null) { removeCallbacks(intentarAgarre); postDelayed(intentarAgarre, 350); }
        invalidate();
    }

    boolean activo(String t) {
        switch (t) {
            case "END": return snapEnd;
            case "MID": return snapMid;
            case "CEN": return snapCen;
            case "QUA": return snapQua;
            case "ORI": return snapOri;   // v8.9: el 0,0 también se agarra con el dedo (titila cuando se pide un punto)
            default: return false;
        }
    }

    // ---------------- dibujo ----------------

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(fondoBlanco ? 0xFFFFFFFF : 0xFF0E121A);
        rejilla(c, w, h);

        if (b.contorno != null) {   // la cara de la pieza, tenue
            Path p = poli(b.contorno);
            for (double[][] hq : b.huecosCara) p.addPath(poli(hq));
            p.setFillType(Path.FillType.EVEN_ODD);
            pf.setColor(fondoBlanco ? 0xFFD8E2F0 : 0xFF3C4B64);
            c.drawPath(p, pf);
            pl.setColor(fondoBlanco ? 0xFF7A8AA0 : 0xFF96A5BE);
            pl.setStrokeWidth(1.5f * dp);
            pl.setPathEffect(null);
            c.drawPath(p, pl);
        }

        cotas.clear();
        for (NBoceto.Ent e : b.ents) {
            int col = e == sel ? NARANJA : colTrazo();
            pl.setColor(col);
            pl.setStrokeWidth((e == sel ? 3 : 2) * dp);
            pl.setPathEffect(null);
            if (e.tipo == NBoceto.LIN) c.drawLine(sx(e.x1), sy(e.y1), sx(e.x2), sy(e.y2), pl);
            else if (e.tipo == NBoceto.REC) c.drawPath(poli(e.esquinas()), pl);
            else if (e.tipo == NBoceto.ARC) arco(c, e);
            else c.drawCircle(sx(e.cx), sy(e.cy), (float) (e.d / 2 * s), pl);
            if (verCotas) cotasDe(c, e);
        }

        if (verCotas) for (NBoceto.Dim d : b.dims) dimDe(c, d);

        // v9.1 · candado en el 0,0 cuando alguna figura está amarrada ahí
        if (b.contorno == null) {
            boolean hay = false;
            for (NBoceto.Ent e : b.ents) {
                if (e.tipo == NBoceto.LIN && (NBoceto.enOrigen(e.x1, e.y1) || NBoceto.enOrigen(e.x2, e.y2))) hay = true;
                else if (e.tipo == NBoceto.REC) for (double[] q : e.esquinas()) if (NBoceto.enOrigen(q[0], q[1])) hay = true;
                else if (e.tipo == NBoceto.CIR && NBoceto.enOrigen(e.cx, e.cy)) hay = true;
            }
            // v9.7: sin candado a la vista (lo amarrado no se mueve solo)
        }

        if (resaltar != null) {
            Path rp = poli(resaltar);
            pf.setStyle(Paint.Style.FILL);
            pf.setColor(0x553CFF78);
            c.drawPath(rp, pf);
            pl.setColor(VERDE); pl.setStrokeWidth(2.5f * dp); pl.setPathEffect(null);
            c.drawPath(rp, pl);
        }

        // v9.0 · el doctor: las puntas sueltas titilan en rojo
        if (!sueltas.isEmpty()) {
            boolean on = (System.currentTimeMillis() / 450) % 2 == 0;
            pl.setColor(on ? 0xFFFF3B3B : 0x66FF3B3B);
            pl.setStrokeWidth((on ? 3 : 2) * dp);
            pl.setPathEffect(null);
            for (double[] q : sueltas) c.drawCircle(sx(q[0]), sy(q[1]), (on ? 11 : 8) * dp, pl);
            postInvalidateDelayed(450);
        }

        if (cajTitulo != null) {
            String v = cajTexto == null ? "" : cajTexto.get();
            boolean on = (System.currentTimeMillis() / 500) % 2 == 0;
            pt.setTextAlign(Paint.Align.LEFT);
            pt.setFakeBoldText(false);
            pt.setTextSize(11 * dp);
            float w1 = pt.measureText(cajTitulo);
            pt.setTextSize(17 * dp);
            float w2 = pt.measureText(v + "|");
            float cw = Math.max(w1, w2) + 18 * dp, ch = 46 * dp;
            float x = sx(cajX) - cw / 2, y = sy(cajY) - ch - 14 * dp;
            x = Math.max(4 * dp, Math.min(getWidth() - cw - 4 * dp, x));
            if (y < 4 * dp) y = sy(cajY) + 14 * dp;
            pf.setStyle(Paint.Style.FILL);
            pf.setColor(0xF0FFFFFF);
            c.drawRoundRect(x, y, x + cw, y + ch, 8 * dp, 8 * dp, pf);
            pl.setPathEffect(null);
            pl.setColor(NARANJA);
            pl.setStrokeWidth(2 * dp);
            c.drawRoundRect(x, y, x + cw, y + ch, 8 * dp, 8 * dp, pl);
            pt.setColor(0xFF555555);
            pt.setTextSize(11 * dp);
            c.drawText(cajTitulo, x + 9 * dp, y + 15 * dp, pt);
            pt.setColor(0xFF000000);
            pt.setTextSize(17 * dp);
            c.drawText(v + (on ? "|" : " "), x + 9 * dp, y + 37 * dp, pt);
            postInvalidateDelayed(250);
        }

        if (previa != null) previa.dibujar(c, this, cx, cy, cur || !Double.isNaN(cx));

        // v9.7 · OTRACK: crucecitas en los puntos agarrados y línea punteada mientras está alineado
        if (otrack && esperaPunto && !rastreo.isEmpty()) {
            pl.setPathEffect(null); pl.setStrokeWidth(1.5f * dp); pl.setColor(VERDE);
            float k = 5 * dp;
            for (double[] q : rastreo) { float qx = sx(q[0]), qy = sy(q[1]); c.drawLine(qx - k, qy, qx + k, qy, pl); c.drawLine(qx, qy - k, qx, qy + k, pl); }
        }
        if (cur && (guiaH != null || guiaV != null)) {
            pl.setColor(VERDE); pl.setStrokeWidth(1.2f * dp);
            pl.setPathEffect(new DashPathEffect(new float[]{6 * dp, 5 * dp}, 0));
            if (guiaH != null) c.drawLine(0, sy(cy), w, sy(cy), pl);
            if (guiaV != null) c.drawLine(sx(cx), 0, sx(cx), h, pl);
            pl.setPathEffect(null);
        }

        if (cur) {
            float px = (float) sx(cx), py = (float) sy(cy);
            pl.setColor(colTrazo());
            pl.setStrokeWidth(1.2f * dp);
            float k = 9 * dp;
            if (esperaEnt) c.drawRect(px - k, py - k, px + k, py + k, pl);
            else { c.drawLine(px - 2.2f * k, py, px + 2.2f * k, py, pl); c.drawLine(px, py - 2.2f * k, px, py + 2.2f * k, pl); }
            if (iman != null) marca(c, iman.tipo, px, py, true);
            // dedo (guía)
            pf.setColor(0x33FFFFFF);
            c.drawCircle(fx, fy, 16 * dp, pf);
        }

        for (int i = 0; i < etiquetas.size(); i++) {
            double[] t = etiquetas.get(i);
            float px = sx(t[0]), py = sy(t[1]);
            marca(c, t.length > 2 ? tipoDe((int) t[2]) : "END", px, py, false);
            pf.setColor(0xFFFFDC00);
            c.drawCircle(px + 16 * dp, py - 16 * dp, 13 * dp, pf);
            pt.setColor(0xFF141414);
            pt.setFakeBoldText(true);
            pt.setTextAlign(Paint.Align.CENTER);
            pt.setTextSize(14 * dp);
            c.drawText(String.valueOf(i + 1), px + 16 * dp, py - 11 * dp, pt);
        }

        // v8.9: el 0,0 titila (naranja) cuando se está pidiendo un punto, para escogerlo; no sale en el plano impreso
        if (esperaPunto && snapOri) {
            boolean on = (System.currentTimeMillis() / 450) % 2 == 0;
            float ox = sx(0), oy = sy(0);
            if (ox > -30 && oy > -30 && ox < w + 30 && oy < h + 30) {
                pl.setPathEffect(null);
                pl.setStrokeWidth((on ? 3 : 2) * dp);
                pl.setColor(on ? NARANJA : 0x88FF9800);
                c.drawCircle(ox, oy, (on ? 11 : 8) * dp, pl);
                c.drawLine(ox - 15 * dp, oy, ox + 15 * dp, oy, pl);
                c.drawLine(ox, oy - 15 * dp, ox, oy + 15 * dp, pl);
                pt.setTextSize(12 * dp); pt.setFakeBoldText(true); pt.setTextAlign(Paint.Align.LEFT);
                pt.setColor(on ? NARANJA : 0x88FF9800);
                c.drawText("0,0", ox + 14 * dp, oy + 18 * dp, pt);
            }
            postInvalidateDelayed(450);
        }

        // ícono de ejes (UCS)
        float ux = 18 * dp, uy = h - 18 * dp, L = 30 * dp;
        pl.setStrokeWidth(2 * dp);
        pl.setColor(0xFFDC3C3C); c.drawLine(ux, uy, ux + L, uy, pl);
        pl.setColor(0xFF3CC85A); c.drawLine(ux, uy, ux, uy - L, pl);
        pt.setTextSize(10 * dp); pt.setFakeBoldText(false);
        pt.setTextAlign(Paint.Align.LEFT);
        pt.setColor(0xFFDC3C3C); c.drawText("X", ux + L + 3 * dp, uy + 4 * dp, pt);
        pt.setColor(0xFF3CC85A); c.drawText("Y", ux - 3 * dp, uy - L - 4 * dp, pt);
    }

    static String tipoDe(int i) { return i == 1 ? "MID" : i == 2 ? "CEN" : i == 3 ? "QUA" : i == 4 ? "ORI" : "END"; }
    static int codigo(String t) { return "MID".equals(t) ? 1 : "CEN".equals(t) ? 2 : "QUA".equals(t) ? 3 : "ORI".equals(t) ? 4 : 0; }

    private void rejilla(Canvas c, int w, int h) {
        double paso = 1;
        double[] pasos = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000};
        for (double p : pasos) { paso = p; if (p * s >= 36 * dp) break; }
        pl.setColor(fondoBlanco ? 0xFFEDEFF3 : 0xFF1A2232);
        pl.setStrokeWidth(1);
        pl.setPathEffect(null);
        double x0m = Math.floor(mx(0) / paso) * paso, x1m = mx(w);
        for (double x = x0m; x <= x1m; x += paso) c.drawLine(sx(x), 0, sx(x), h, pl);
        double y0m = Math.floor(my(h) / paso) * paso, y1m = my(0);
        for (double y = y0m; y <= y1m; y += paso) c.drawLine(0, sy(y), w, sy(y), pl);
    }

    Path poli(double[][] q) {
        Path p = new Path();
        for (int i = 0; i < q.length; i++) {
            if (i == 0) p.moveTo(sx(q[i][0]), sy(q[i][1])); else p.lineTo(sx(q[i][0]), sy(q[i][1]));
        }
        p.close();
        return p;
    }

    /** Marcas de imán al estilo AutoCAD: □ Endpoint, △ Midpoint, ○ Center, ◇ Quadrant. */
    void marca(Canvas c, String tipo, float x, float y, boolean letrero) {
        pl.setColor(VERDE);
        pl.setStrokeWidth(2 * dp);
        pl.setPathEffect(null);
        float k = 8 * dp;
        String nom;
        switch (tipo) {
            case "MID": { Path p = new Path(); p.moveTo(x, y - k); p.lineTo(x + k, y + k * 0.7f); p.lineTo(x - k, y + k * 0.7f); p.close(); c.drawPath(p, pl); nom = "Midpoint"; break; }
            case "CEN": c.drawCircle(x, y, k, pl); nom = "Center"; break;
            case "QUA": { Path p = new Path(); p.moveTo(x, y - k); p.lineTo(x + k, y); p.lineTo(x, y + k); p.lineTo(x - k, y); p.close(); c.drawPath(p, pl); nom = "Quadrant"; break; }
            case "ORI": c.drawCircle(x, y, k * 0.6f, pl); c.drawLine(x - k, y, x + k, y, pl); c.drawLine(x, y - k, x, y + k, pl); nom = "0,0"; break;
            default: c.drawRect(x - k, y - k, x + k, y + k, pl); nom = "Endpoint"; break;
        }
        if (!letrero) return;
        pt.setTextSize(11 * dp);
        pt.setFakeBoldText(true);
        pt.setTextAlign(Paint.Align.LEFT);
        float tw = pt.measureText(nom) + 10 * dp;
        pf.setColor(0xFFFAFAD2);
        c.drawRoundRect(x + 12 * dp, y + 10 * dp, x + 12 * dp + tw, y + 28 * dp, 3 * dp, 3 * dp, pf);
        pt.setColor(0xFF141414);
        c.drawText(nom, x + 17 * dp, y + 23 * dp, pt);
    }

    // ---------------- cotas suaves ----------------

    private void cotasDe(Canvas c, NBoceto.Ent e) {
        int col = fondoBlanco ? 0xFF5A6478 : SUAVE;
        int colA = fondoBlanco ? 0xFF000000 : 0xFFFFFFFF;     // v9.1: medida amarrada 🔒 (fuerte)
        if (e.tipo == NBoceto.LIN) {
            double mxm = (e.x1 + e.x2) / 2, mym = (e.y1 + e.y2) / 2;
            double dx = e.x2 - e.x1, dy = e.y2 - e.y1, L = Math.hypot(dx, dy);
            if (L < 1e-9) return;
            float px = sx(mxm) + (float) (-dy / L) * 12 * dp, py = sy(mym) - (float) (dx / L) * 12 * dp;
            texto(c, (e.rH ? "═ " : e.rV ? "‖ " : "") + NBoceto.n(L), px, py, e.lkL ? colA : col, "L", e, L, 0);
            // v9.7: al lado del largo va el ángulo (como AutoCAD: 0° derecha, 90° arriba, desde la punta donde empezó)
            double A = angulo(e);
            pt.setTextSize(13 * dp);
            float wl = pt.measureText((e.rH ? "═ " : e.rV ? "‖ " : "") + NBoceto.n(L));
            String ta = "∠" + NBoceto.n(A) + "°";
            float wa = pt.measureText(ta);
            float ax = px + wl / 2 + 6 * dp + wa / 2, ay = py;
            // si la línea es vertical, el ángulo va debajo del largo
            if (Math.abs(dx) < Math.abs(dy)) { ax = px; ay = py + 16 * dp; }
            texto(c, ta, ax, ay, col, "A", e, A, 0);
        } else if (e.tipo == NBoceto.REC) {
            double[][] q = e.esquinas();
            double[] ce = e.centro();
            // ancho: lado 0-1 · alto: lado 3-0
            ladoCota(c, q[0], q[1], ce, NBoceto.n(Math.abs(e.w)), e.lkW ? colA : col, "W", e, Math.abs(e.w));
            ladoCota(c, q[3], q[0], ce, NBoceto.n(Math.abs(e.h)), e.lkH ? colA : col, "H", e, Math.abs(e.h));
        } else {
            float px = sx(e.cx + e.d / 2 * 0.72) + 8 * dp, py = sy(e.cy + e.d / 2 * 0.72) - 6 * dp;
            if (e.tipo == NBoceto.ARC) {
                double[] m = e.pArco(e.ga + e.barrido() / 2);
                double ux = m[0] - e.cx, uy = m[1] - e.cy, L = Math.max(1e-9, Math.hypot(ux, uy));
                texto(c, "R" + NBoceto.n(e.d / 2), sx(m[0]) + (float) (ux / L * 14 * dp), sy(m[1]) - (float) (uy / L * 14 * dp),
                        e.lkD ? colA : col, "R", e, e.d / 2, 0);
                return;
            }
            texto(c, "Ø" + NBoceto.n(e.d), px, py, e.lkD ? colA : col, "D", e, e.d, 0);
        }
        if (b.contorno != null && e.tipo != NBoceto.LIN) posicion(c, e, col);
    }

    /** v9.7 · Ángulo de la línea como AutoCAD: desde la punta 1 (donde empezó) hacia la 2; 0° derecha, 90° arriba. */
    static double angulo(NBoceto.Ent e) {
        double a = Math.toDegrees(Math.atan2(e.y2 - e.y1, e.x2 - e.x1));
        if (a < 0) a += 360;
        if (a > 359.9995) a = 0;
        return Math.round(a * 100) / 100.0;
    }

    private void ladoCota(Canvas c, double[] a, double[] bq, double[] ce, String t, int col, String clave, NBoceto.Ent e, double v) {
        double mxm = (a[0] + bq[0]) / 2, mym = (a[1] + bq[1]) / 2;
        double ox = mxm - ce[0], oyy = mym - ce[1], L = Math.hypot(ox, oyy);
        if (L < 1e-9) { ox = 0; oyy = -1; L = 1; }
        float px = sx(mxm) + (float) (ox / L) * 14 * dp, py = sy(mym) - (float) (oyy / L) * 14 * dp;
        texto(c, t, px, py, col, clave, e, v, 0);
    }

    /** En la cara: distancia del centro de la figura al borde más cercano (horizontal y vertical). */
    private void posicion(Canvas c, NBoceto.Ent e, int col) {
        double[] bb = NBoceto.caja(b.contorno);
        double[] ce = e.centro();
        boolean izq = ce[0] - bb[0] <= bb[2] - ce[0];
        boolean abajo = ce[1] - bb[1] <= bb[3] - ce[1];
        double bx = e.amX ? e.bx : izq ? bb[0] : bb[2], by = e.amY ? e.by : abajo ? bb[1] : bb[3];
        // v9.0 · amarrada: la cota se ve fuerte (blanca) y no se mueve sola
        int colA = fondoBlanco ? 0xFF000000 : 0xFFFFFFFF;
        pl.setColor(col);
        pl.setStrokeWidth(1);
        pl.setPathEffect(new DashPathEffect(new float[]{5 * dp, 4 * dp}, 0));
        c.drawLine(sx(bx), sy(ce[1]), sx(ce[0]), sy(ce[1]), pl);
        c.drawLine(sx(ce[0]), sy(by), sx(ce[0]), sy(ce[1]), pl);
        pl.setPathEffect(null);
        double vx = Math.abs(ce[0] - bx), vy = Math.abs(ce[1] - by);
        texto(c, NBoceto.n(vx), (sx(bx) + sx(ce[0])) / 2, sy(ce[1]) - 7 * dp, e.amX ? colA : col, "PX", e, vx, bx);
        texto(c, NBoceto.n(vy), sx(ce[0]) + 6 * dp, (sy(by) + sy(ce[1])) / 2, e.amY ? colA : col, "PY", e, vy, by);
    }

    private void texto(Canvas c, String t, float x, float y, int col, String clave, NBoceto.Ent e, double v, double borde) {
        pt.setTextSize(13 * dp);
        pt.setFakeBoldText(false);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setColor(col);
        c.drawText(t, x, y + 4 * dp, pt);
        Cota k = new Cota();
        float tw = pt.measureText(t);
        k.zona.set(x - tw / 2, y - 9 * dp, x + tw / 2, y + 7 * dp);
        k.clave = clave; k.e = e; k.valor = v; k.borde = borde;
        cotas.add(k);
    }

    /** v9.0 · Cotas de AutoCAD: mientras se dibuja solo se ve el número (suave), al lado de lo que mide. */
    private void dimDe(Canvas c, NBoceto.Dim d) {
        int col = fondoBlanco ? 0xFF3E5A80 : 0xFFA9C4E8;
        double v = NBoceto.valor(d);
        float x, y;
        String t;
        switch (d.tipo) {
            case NBoceto.D_HOR: case NBoceto.D_VER: case NBoceto.D_ALI: {
                double[] a = NBoceto.punto(d.a, d.ka), q = NBoceto.punto(d.b, d.kb);
                float ax = sx(a[0]), ay = sy(a[1]), bx = sx(q[0]), by = sy(q[1]);
                x = (ax + bx) / 2; y = (ay + by) / 2;
                if (d.tipo == NBoceto.D_HOR) y = Math.min(ay, by) - 18 * dp;
                else if (d.tipo == NBoceto.D_VER) x = Math.max(ax, bx) + 22 * dp;
                else { double L = Math.hypot(bx - ax, by - ay); if (L > 1) { x += (float) (-(by - ay) / L * 16 * dp); y += (float) ((bx - ax) / L * 16 * dp); } }
                t = NBoceto.n(v);
                break;
            }
            case NBoceto.D_ANG: {
                double[] vv = NBoceto.vertice(d.a, d.b);
                if (vv == null) return;
                double[] u = NBoceto.dirDesde(d.a, vv), w = NBoceto.dirDesde(d.b, vv);
                double lu = Math.hypot(u[0], u[1]), lw = Math.hypot(w[0], w[1]);
                if (lu < 1e-9 || lw < 1e-9) return;
                double bxm = u[0] / lu + w[0] / lw, bym = u[1] / lu + w[1] / lw, lb = Math.hypot(bxm, bym);
                if (lb < 1e-9) { bxm = -u[1] / lu; bym = u[0] / lu; lb = 1; }
                x = sx(vv[0]) + (float) (bxm / lb * 34 * dp);
                y = sy(vv[1]) - (float) (bym / lb * 34 * dp);
                t = NBoceto.n(v) + "°";
                break;
            }
            case NBoceto.D_RAD: case NBoceto.D_DIA: {
                x = sx(d.a.cx - d.a.d / 2 * 0.72) - 10 * dp; y = sy(d.a.cy - d.a.d / 2 * 0.72) + 14 * dp;
                t = (d.tipo == NBoceto.D_RAD ? "R" : "Ø") + NBoceto.n(v);
                break;
            }
            default: {
                double[] a = NBoceto.punto(d.a, d.ka);
                x = sx(a[0]) + (d.tipo == NBoceto.D_ORX ? 0 : 26 * dp);
                y = sy(a[1]) + (d.tipo == NBoceto.D_ORX ? 24 * dp : 0);
                t = (d.tipo == NBoceto.D_ORX ? "X " : "Y ") + NBoceto.n(v);
            }
        }
        pt.setTextSize(13 * dp);
        pt.setFakeBoldText(false);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setColor(col);
        c.drawText(t, x, y + 4 * dp, pt);
        Cota k = new Cota();
        float tw = pt.measureText(t);
        k.zona.set(x - tw / 2, y - 9 * dp, x + tw / 2, y + 7 * dp);
        k.clave = "DIM"; k.dim = d; k.e = d.a; k.valor = v;
        cotas.add(k);
    }

    // ---------------- ayudas para la vista previa ----------------

    void previaLinea(Canvas c, double x1, double y1, double x2, double y2) {
        pl.setColor(AZUL_PREVIA);
        pl.setStrokeWidth(2 * dp);
        pl.setPathEffect(new DashPathEffect(new float[]{8 * dp, 6 * dp}, 0));
        c.drawLine(sx(x1), sy(y1), sx(x2), sy(y2), pl);
        pl.setPathEffect(null);
    }

    void previaCirculo(Canvas c, double x, double y, double d) {
        pl.setColor(AZUL_PREVIA);
        pl.setStrokeWidth(2 * dp);
        pl.setPathEffect(new DashPathEffect(new float[]{8 * dp, 6 * dp}, 0));
        c.drawCircle(sx(x), sy(y), (float) (d / 2 * s), pl);
        pl.setPathEffect(null);
    }

    void previaTexto(Canvas c, String t, double x, double y) {
        pt.setTextSize(13 * dp);
        pt.setFakeBoldText(true);
        pt.setTextAlign(Paint.Align.LEFT);
        pt.setColor(AZUL_PREVIA);
        c.drawText(t, sx(x) + 8 * dp, sy(y) - 8 * dp, pt);
    }

    void previaEnt(Canvas c, NBoceto.Ent e) {
        pl.setColor(AZUL_PREVIA);
        pl.setStrokeWidth(2 * dp);
        pl.setPathEffect(new DashPathEffect(new float[]{8 * dp, 6 * dp}, 0));
        if (e.tipo == NBoceto.LIN) c.drawLine(sx(e.x1), sy(e.y1), sx(e.x2), sy(e.y2), pl);
        else if (e.tipo == NBoceto.REC) c.drawPath(poli(e.esquinas()), pl);
        else if (e.tipo == NBoceto.ARC) arco(c, e);
        else c.drawCircle(sx(e.cx), sy(e.cy), (float) (e.d / 2 * s), pl);
        pl.setPathEffect(null);
    }

    /** v9.2 · El arco (en pantalla la Y va al revés: por eso el ángulo va negativo). */
    void arco(Canvas c, NBoceto.Ent e) {
        float r = (float) (e.d / 2 * s);
        android.graphics.RectF o = new android.graphics.RectF(sx(e.cx) - r, sy(e.cy) - r, sx(e.cx) + r, sy(e.cy) + r);
        c.drawArc(o, (float) -e.ga, (float) -e.barrido(), false, pl);
    }

    /** Imanes de un tipo que se ven en pantalla, del más cerca al centro al más lejos. */
    List<double[]> imanesTipo(String tipo) {
        ArrayList<double[]> r = new ArrayList<>();
        int w = getWidth(), h = getHeight();
        for (NBoceto.Iman i : b.imanes()) {
            if (!i.tipo.equals(tipo)) continue;
            float px = sx(i.x), py = sy(i.y);
            if (px < -20 || py < -20 || px > w + 20 || py > h + 20) continue;
            boolean rep = false;
            for (double[] q : r) if (Math.hypot(q[0] - i.x, q[1] - i.y) < 1e-6) { rep = true; break; }
            if (!rep) r.add(new double[]{i.x, i.y, codigo(tipo)});
        }
        final double cxm = mx(w / 2f), cym = my(h / 2f);
        r.sort((u, v) -> Double.compare(Math.hypot(u[0] - cxm, u[1] - cym), Math.hypot(v[0] - cxm, v[1] - cym)));
        while (r.size() > 9) r.remove(r.size() - 1);
        return r;
    }
}
