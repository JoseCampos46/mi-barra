package co.jose.chpcormus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.List;

/** La onda grande: se estira con dos dedos o con la lupa, los limitadores se mueven
 *  con el dedo (agarradera de arriba = inicio, de abajo = fin). Una sola franja,
 *  con los minutos por dentro, como AudioLab. */
public class VistaEditor extends View {
    public interface Oyente { void cambio(); }
    public Oyente oyente, oyenteAguja;
    public Sonido s;
    short[] picos; static final int PP = 256;
    public double ini = 0, spp = 1000;     // primera muestra visible y muestras por punto de pantalla
    public int selA = 0, selB = 0, cabeza = 0;
    public double bpm = 0, fase0 = 0; public boolean iman = true;
    public double[] silabas = new double[0];
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG), linea = new Paint();
    final RectF rr = new RectF(); final Path camino = new Path();
    final ScaleGestureDetector pellizco;
    int arrastre = 0; float x0, y0; double ini0; boolean movio; boolean escalando;
    static final int NADA = 0, INICIO = 1, FIN = 2, MOVER = 3, MAPA = 4, AGUJA = 5;

    public VistaEditor(Context c) {
        super(c);
        linea.setStrokeWidth(1f);
        pellizco = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector d) { escalando = true; return true; }
            @Override public boolean onScale(ScaleGestureDetector d) {
                double f = d.getScaleFactor(); if (f <= 0) return true;
                double muestra = ini + d.getFocusX() * spp;
                spp = limitarSpp(spp / f);
                ini = muestra - d.getFocusX() * spp; limitarIni(); invalidate(); avisar(); return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) { escalando = false; }
        });
    }

    float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public void poner(Sonido so) { s = so; recalcular(); verTodo(); }
    public void recalcular() { if (s != null) picos = s.picos(PP); selA = Math.max(0, Math.min(selA, s.n)); selB = Math.max(selA, Math.min(selB, s.n)); cabeza = Math.min(cabeza, s.n); invalidate(); }

    double limitarSpp(double v) { int w = Math.max(1, getWidth()); double max = s == null ? 1000 : Math.max(1, s.n / (double) w); return Math.max(0.05, Math.min(max, v)); }
    void limitarIni() { if (s == null) return; double max = Math.max(0, s.n - getWidth() * spp); ini = Math.max(0, Math.min(max, ini)); }
    public void verTodo() { if (s == null || getWidth() == 0) { post(this::verTodo); return; } spp = limitarSpp(s.n / (double) getWidth()); ini = 0; invalidate(); avisar(); }
    public void acercar() { zoom(0.5); }
    public void alejar() { zoom(2); }
    void zoom(double f) {
        if (s == null) return;
        int centro = cabeza >= ini && cabeza <= ini + getWidth() * spp ? cabeza : (int) (ini + getWidth() * spp / 2);
        double xc = (centro - ini) / spp;
        spp = limitarSpp(spp * f); ini = centro - xc * spp; limitarIni(); invalidate(); avisar();
    }
    public double segundosVisibles() { return getWidth() * spp / Sonido.SR; }
    public void asegurarVisible(int pos) {
        if (pos < ini || pos > ini + getWidth() * spp) { ini = pos - getWidth() * spp * 0.3; limitarIni(); }
        invalidate();
    }
    void avisar() { if (oyente != null) oyente.cambio(); }

    float xDe(double muestra) { return (float) ((muestra - ini) / spp); }
    double muestraDe(float x) { return ini + x * spp; }

    /** Con el imán: cae en el golpe o en la sílaba más cercana (si está cerca en la pantalla). */
    public int iman(int m) {
        if (!iman) return m;
        double t = m / (double) Sonido.SR, mejor = t, md = dp(22) * spp / Sonido.SR;
        if (bpm > 0) { double g = 60 / bpm; double k = Math.round((t - fase0) / g); double tb = fase0 + k * g; if (Math.abs(tb - t) < md) { md = Math.abs(tb - t); mejor = tb; } }
        for (double sl : silabas) if (Math.abs(sl - t) < md) { md = Math.abs(sl - t); mejor = sl; }
        return (int) Math.round(mejor * Sonido.SR);
    }

    // ================================================================ dibujo
    @Override protected void onDraw(Canvas c) {
        int W = getWidth(), H = getHeight();
        c.drawColor(0xFF0B0E14);
        if (s == null || s.n == 0) return;
        // una sola franja: los minutos van por dentro de la onda, arriba
        float reglaH = dp(20) * Ui.escala, arriba = 0, alto = H;
        // ---- regla
        double vis = W * spp / Sonido.SR;
        double[] pasos = {0.001, 0.002, 0.005, 0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1, 2, 5, 10, 15, 30, 60, 120};
        double paso = 120; for (double q : pasos) if (q / vis * W >= dp(70) * Ui.escala) { paso = q; break; }
        t.setColor(0xFFE24B4A); t.setTextSize(dp(12) * Ui.escala); t.setTextAlign(Paint.Align.CENTER);
        double t0 = ini / Sonido.SR, k0 = Math.ceil(t0 / paso);
        linea.setColor(0x33378ADD);
        for (double tt = k0 * paso; tt < t0 + vis; tt += paso) {
            float x = xDe(tt * Sonido.SR);
            c.drawText(etiqueta(tt, paso), x, reglaH * 0.8f, t);
            c.drawLine(x, arriba, x, H, linea);
        }
        // ---- golpes (cuando está cerca)
        if (bpm > 0 && vis < 30) {
            double g = 60 / bpm; linea.setColor(0x22FFFFFF);
            for (double kb = Math.ceil((t0 - fase0) / g); fase0 + kb * g < t0 + vis; kb++) { float x = xDe((fase0 + kb * g) * Sonido.SR); c.drawLine(x, arriba, x, H, linea); }
        }
        // ---- selección de fondo
        float xa = xDe(selA), xb = xDe(selB);
        p.setColor(0x2200BFA5); c.drawRect(Math.max(0, xa), arriba, Math.min(W, xb), H, p);
        // ---- la onda
        float mid = arriba + alto / 2f, esc = alto / 2f / 32768f * 0.95f;
        linea.setColor(0x66378ADD); c.drawLine(0, mid, W, mid, linea);
        if (spp >= 1.5) {
            for (int x = 0; x < W; x++) {
                double a = ini + x * spp, b = a + spp;
                int mn = 0, mx = 0;
                if (spp >= PP) {
                    int ia = (int) (a / PP), ib = Math.min(picos.length / 2, (int) Math.ceil(b / PP));
                    for (int i = ia; i < ib; i++) { if (picos[2 * i] < mn) mn = picos[2 * i]; if (picos[2 * i + 1] > mx) mx = picos[2 * i + 1]; }
                } else {
                    int ia = (int) a, ib = Math.min(s.n, (int) Math.ceil(b));
                    for (int i = ia; i < ib; i++) { int v = (s.L[i] + s.R[i]) >> 1; if (v < mn) mn = v; if (v > mx) mx = v; }
                }
                double cm = a + spp / 2; boolean dentro = cm >= selA && cm < selB;
                linea.setColor(dentro ? 0xFF00BFA5 : 0xFF6B7280);
                c.drawLine(x, mid - mx * esc, x, mid - mn * esc + 1, linea);
            }
        } else {
            // muy de cerca: la forma exacta del sonido
            camino.reset(); boolean primero = true;
            int ia = (int) Math.floor(ini), ib = Math.min(s.n - 1, (int) Math.ceil(ini + W * spp) + 1);
            for (int i = ia; i <= ib; i++) {
                float x = xDe(i), y = mid - ((s.L[i] + s.R[i]) >> 1) * esc;
                if (primero) { camino.moveTo(x, y); primero = false; } else camino.lineTo(x, y);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2)); p.setColor(0xFF00BFA5); c.drawPath(camino, p);
            if (spp < 0.25) { p.setStyle(Paint.Style.FILL); for (int i = ia; i <= ib; i++) c.drawCircle(xDe(i), mid - ((s.L[i] + s.R[i]) >> 1) * esc, dp(3), p); }
            p.setStyle(Paint.Style.FILL);
        }
        // ---- sílabas cantadas (de cerca)
        if (vis < 15) {
            p.setColor(0xFF7F77DD);
            for (double sl : silabas) { float x = xDe(sl * Sonido.SR); if (x < -5 || x > W + 5) continue; camino.reset(); camino.moveTo(x - dp(5), arriba); camino.lineTo(x + dp(5), arriba); camino.lineTo(x, arriba + dp(8)); camino.close(); c.drawPath(camino, p); }
        }
        // ---- limitadores con agarraderas
        p.setColor(0xFFE24B4A);
        c.drawRect(xa - dp(1), arriba, xa + dp(1), H, p); c.drawRect(xb - dp(1), arriba, xb + dp(1), H, p);
        agarradera(c, xa, reglaH + dp(4), true);
        agarradera(c, xb, H - dp(74), false);
        // ---- donde va sonando
        p.setColor(Color.WHITE); float xc = xDe(cabeza); c.drawRect(xc - dp(1), arriba, xc + dp(1), H, p);
        c.drawCircle(xc, H - dp(14), dp(10), p);   // circulito para arrastrar la aguja
        // ---- cuánto se está viendo
        t.setTextAlign(Paint.Align.RIGHT); t.setColor(0xFFE07B2E); t.setTextSize(dp(11) * Ui.escala);
        c.drawText("viendo " + (vis >= 60 ? Ui.tiempo(vis) : String.format(java.util.Locale.US, "%.2f s", vis)), W - dp(6), reglaH + dp(16), t);
    }

    void agarradera(Canvas c, float x, float y, boolean derecha) {
        float w = dp(58), h = dp(28);
        float l = derecha ? x : x - w;
        p.setColor(0xDD5F6B7A); rr.set(l, y, l + w, y + h); c.drawRoundRect(rr, dp(7), dp(7), p);
        t.setColor(Color.WHITE); t.setTextAlign(Paint.Align.CENTER); t.setTextSize(dp(14));
        c.drawText(derecha ? "||| ▸" : "◂ |||", l + w / 2, y + h * 0.7f, t);
    }

    static String etiqueta(double tt, double paso) {
        int m = (int) (tt / 60); double sg = tt - m * 60;
        if (paso >= 1) return m + ":" + String.format(java.util.Locale.US, "%02d", (int) Math.round(sg));
        if (paso >= 0.1) return m + ":" + String.format(java.util.Locale.US, "%04.1f", sg);
        if (paso >= 0.01) return m + ":" + String.format(java.util.Locale.US, "%05.2f", sg);
        return m + ":" + String.format(java.util.Locale.US, "%06.3f", sg);
    }

    // ================================================================ dedos
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (s == null) return true;
        pellizco.onTouchEvent(e);
        if (e.getPointerCount() > 1 || escalando) { arrastre = NADA; return true; }
        float x = e.getX(), y = e.getY();
        float arriba = dp(24) * Ui.escala;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = x; y0 = y; ini0 = ini; movio = false;
                float xa = xDe(selA), xb = xDe(selB), xcab = xDe(cabeza);
                if (y > getHeight() - dp(34) && Math.abs(x - xcab) < dp(22)) arrastre = AGUJA;
                else if (y < arriba + dp(40) && x >= xa - dp(10) && x <= xa + dp(68)) arrastre = INICIO;
                else if (y > getHeight() - dp(84) && y < getHeight() - dp(36) && x >= xb - dp(68) && x <= xb + dp(10)) arrastre = FIN;
                else if (Math.abs(x - xa) < dp(16)) arrastre = INICIO;
                else if (Math.abs(x - xb) < dp(16)) arrastre = FIN;
                else if (Math.abs(x - xcab) < dp(14)) arrastre = AGUJA;
                else arrastre = MOVER;
                if (arrastre == MAPA) { ini = (double) x / getWidth() * s.n - getWidth() * spp / 2; limitarIni(); invalidate(); avisar(); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - x0) > dp(6) || Math.abs(y - y0) > dp(6)) movio = true;
                if (arrastre == MAPA) { ini = (double) x / getWidth() * s.n - getWidth() * spp / 2; limitarIni(); }
                else if (arrastre == INICIO) { selA = Math.max(0, Math.min(selB, iman((int) muestraDe(x)))); }
                else if (arrastre == FIN) { selB = Math.min(s.n, Math.max(selA, iman((int) muestraDe(x)))); }
                else if (arrastre == MOVER && movio) { ini = ini0 - (x - x0) * spp; limitarIni(); }
                else if (arrastre == AGUJA) { cabeza = Math.max(0, Math.min(s.n, iman((int) muestraDe(x)))); if (oyenteAguja != null) oyenteAguja.cambio(); }
                // si arrastra un limitador o la aguja al borde, la onda corre sola
                if ((arrastre == INICIO || arrastre == FIN || arrastre == AGUJA) && (x < dp(20) || x > getWidth() - dp(20))) { ini += (x < dp(20) ? -1 : 1) * dp(8) * spp; limitarIni(); }
                invalidate(); avisar(); return true;
            case MotionEvent.ACTION_UP:
                if (arrastre == MOVER && !movio) { cabeza = Math.max(0, Math.min(s.n, (int) muestraDe(x))); invalidate(); avisar(); }
                arrastre = NADA; return true;
        }
        return true;
    }
}
