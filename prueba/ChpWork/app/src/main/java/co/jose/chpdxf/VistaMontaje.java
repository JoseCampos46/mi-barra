package co.jose.chpdxf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** El plano en la pantalla: dos dedos acercan, un dedo mueve, un toque dice el nombre y las medidas (y se quitan solos). */
public class VistaMontaje extends View {
    public interface Oyente { void toco(Pieza p); }   // null = se quitó

    public final Dibujo dib = new Dibujo();
    public Montaje m;
    public Oyente oyente;
    public int segundos = 5;
    private double esc = 1, ox, oy;
    private boolean encuadrado;
    private int vista = 0;
    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector g;
    private final ScaleGestureDetector z;
    private final Runnable quitar = () -> elegir(null);

    public VistaMontaje(Context c) {
        super(c); d = getResources().getDisplayMetrics().density; setBackgroundColor(Color.WHITE);
        dib.minimo = 13 * d;
        z = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector e) { acercar(e.getScaleFactor(), e.getFocusX(), e.getFocusY()); return true; }
        });
        g = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { ox -= dx; oy -= dy; invalidate(); return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (m == null) return true;
                Pieza q = m.en((e.getX() - ox) / esc, (oy - e.getY()) / esc, 12 * d / esc); if (q != null && q == dib.elegida) q = null; elegir(q); return true;
            }
        });
    }

    /** El color de atrás. */
    public void fondo(int c) { dib.fondo = c; setBackgroundColor(c); invalidate(); }

    public void poner(Montaje n) { m = n; dib.elegida = null; vista = 0; encuadrado = false; invalidate(); }

    public Pieza elegida() { return dib.elegida; }

    public void elegir(Pieza q) {
        removeCallbacks(quitar); dib.elegida = q;
        if (q != null && q.b.cotas.isEmpty()) postDelayed(quitar, segundos * 1000L);   // con cotas del plano se quedan hasta que vuelva a tocar
        if (oyente != null) oyente.toco(q);
        invalidate();
    }

    /** Mientras hay un cuadro abierto sobre la pieza, no se quita. */
    public void sostener(boolean si) { removeCallbacks(quitar); if (!si && dib.elegida != null && dib.elegida.b.cotas.isEmpty()) postDelayed(quitar, segundos * 1000L); }

    @Override protected void onDetachedFromWindow() { removeCallbacks(quitar); super.onDetachedFromWindow(); }

    public void acercar(double f, float x, float y) {
        double e = Math.max(0.02, Math.min(400, esc * f)); f = e / esc; ox = x - (x - ox) * f; oy = y - (y - oy) * f; esc = e; invalidate();
    }

    public void zoom() { acercar(1.6, getWidth() / 2f, getHeight() / 2f); }

    /** Todo; y si el plano trae varias vistas, cada toque muestra la siguiente. Devuelve qué se está viendo. */
    public String todo(boolean seguir) {
        if (m == null || getWidth() == 0) return "";
        java.util.List<double[]> l = m.vistas(); if (seguir && l.size() > 1) vista = (vista + 1) % (l.size() + 1);
        double[] k = vista == 0 ? m.caja() : l.get(vista - 1); if (m.solo() && !m.piezas.get(0).b.cotas.isEmpty()) { k = k.clone(); for (Trazo t : m.piezas.get(0).b.cotas) t.mover(m.piezas.get(0).m).caja(k); }
        cuadrar(k); return l.size() < 2 ? "" : vista == 0 ? "Todo el plano" : "Vista " + vista + " de " + l.size();
    }

    private void cuadrar(double[] c) {
        double w = Math.max(1, c[2] - c[0]), h = Math.max(1, c[3] - c[1]), a = getWidth() - 48 * d, b = getHeight() - 48 * d; if (m.solo() && m.piezas.get(0).b.cotas.isEmpty()) { a -= 90 * d; b -= 90 * d; }
        esc = Math.min(a / w, b / h); ox = getWidth() / 2.0 - (c[0] + c[2]) / 2 * esc; oy = getHeight() / 2.0 + (c[1] + c[3]) / 2 * esc; invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int a, int b) { encuadrado = false; }

    @Override public boolean onTouchEvent(MotionEvent e) { z.onTouchEvent(e); if (!z.isInProgress()) g.onTouchEvent(e); return true; }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c); if (m == null) return;
        if (!encuadrado) { encuadrado = true; todo(false); }
        // de lejos las líneas se adelgazan, para que no tapen el gris del perfil
        dib.borde = (float) Math.max(0.7 * d, Math.min(1.9 * d, 0.45 * esc)); dib.fino = (float) Math.max(0.5 * d, Math.min(d, 0.25 * esc)); dib.raya = (float) Math.max(0.35 * d, Math.min(0.6 * d, 0.12 * esc));
        dib.pintar(c, m, esc, ox, oy);
        if (dib.elegida != null) { if (dib.elegida.b.cotas.isEmpty()) cotas(c, dib.elegida.caja()); else DibujoCapas.cotas(c, dib.elegida.b.cotas, dib.elegida.m, esc, ox, oy, d, Completo.oscuro(dib.fondo)); }
    }

    private static final int AZUL = 0xFF1257D6;
    /** Ancho abajo y alto a la derecha, por fuera de la pieza (o al otro lado si no caben). */
    private void cotas(Canvas c, double[] k) {
        float x0 = (float) (k[0] * esc + ox), x1 = (float) (k[2] * esc + ox), y0 = (float) (oy - k[3] * esc), y1 = (float) (oy - k[1] * esc), s = 14 * d, w = getWidth(), h = getHeight();
        p.setColor(Completo.oscuro(dib.fondo) ? 0xFF6FB1FF : AZUL); p.setStrokeWidth(1.4f * d); p.setStyle(Paint.Style.STROKE);
        float yy = y1 + s + 30 * d < h ? y1 + s : y0 - s - 30 * d > 0 ? y0 - s : h - 34 * d, xx = x1 + s + 58 * d < w ? x1 + s : x0 - s - 58 * d > 0 ? x0 - s : w - 62 * d;
        c.drawLine(x0, yy, x1, yy, p); c.drawLine(x0, yy - 5 * d, x0, yy + 5 * d, p); c.drawLine(x1, yy - 5 * d, x1, yy + 5 * d, p);
        c.drawLine(xx, y0, xx, y1, p); c.drawLine(xx - 5 * d, y0, xx + 5 * d, y0, p); c.drawLine(xx - 5 * d, y1, xx + 5 * d, y1, p);
        letrero(c, Montaje.num(k[2] - k[0]), Math.max(34 * d, Math.min(w - 34 * d, (x0 + x1) / 2)), yy < y0 ? yy - 17 * d : yy + 17 * d);
        letrero(c, Montaje.num(k[3] - k[1]), xx < x0 ? xx - 34 * d : xx + 32 * d, Math.max(16 * d, Math.min(h - 16 * d, (y0 + y1) / 2)));
    }

    private void letrero(Canvas c, String t, float x, float y) {
        p.setTextSize(16 * d); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextAlign(Paint.Align.CENTER); float a = p.measureText(t) / 2 + 6 * d; RectF r = new RectF(x - a, y - 12 * d, x + a, y + 12 * d);
        p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); c.drawRoundRect(r, 5 * d, 5 * d, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(AZUL); p.setStrokeWidth(d); c.drawRoundRect(r, 5 * d, 5 * d, p);
        p.setStyle(Paint.Style.FILL); c.drawText(t, x, y + 6 * d, p);
    }
}
