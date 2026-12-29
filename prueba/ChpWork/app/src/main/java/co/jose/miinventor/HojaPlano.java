package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * v8.6 · El plano del montaje en hoja carta, como el plano de Inventor:
 * vista superior, frontal, lateral e isométrica que se acomodan con el dedo, detalles ampliados
 * (se toca un sitio de una vista y sale aparte a doble escala), medidas generales, las cotas del montaje
 * en su vista y el cajetín. Todo en negro nítido; las piezas con su color suave.
 */
public class HojaPlano extends View {

    static final float ANCHO = 612, ALTO = 792;      // hoja carta en puntos (1/72 de pulgada)
    static final float RES = 3f;                      // pixeles de imagen por punto de hoja
    static final float MM_PT = 0.352778f;             // un punto = 0.3528 mm
    static final int[] ESCALAS = {1, 2, 5, 10, 20, 25, 50, 75, 100, 125, 150, 200, 250, 500, 1000};

    public static class Vista {
        int tipo;            // 0 superior · 1 frontal · 2 lateral · 3 isométrica · 4 detalle
        String nombre;
        float x, y, w, h;    // en la hoja (puntos)
        Vista3D.Foto foto;
        int escala;          // 1:N (0 = sin escala, la isométrica)
        boolean visible = true;
        int padre = -1;      // detalle: de qué vista sale
        String letra = "";
        float[] circulo;     // detalle: {x, y, radio} en la vista padre (en puntos de la vista)
    }

    final List<Vista> vistas = new ArrayList<>();
    String trabajo = "", autor = "Chepe Gallego", version = "";
    int escalaGeneral;
    float[] caja;                      // la caja de todo el montaje {x0,y0,z0,x1,y1,z1}
    List<Object[]> cotas;              // las cotas del montaje {A, B, texto, vista, lazo, pieza}
    int escogida = -1;
    boolean poniendoDetalle;
    public interface AlDetalle { void en(int vista, float sx, float sy); }
    AlDetalle alDetalle;

    private float k = 1, ox, oy;       // de la hoja a la pantalla
    private float dx0, dy0, vx0, vy0;
    private boolean arrastrando;

    public HojaPlano(Context c) { super(c); setBackgroundColor(0xFF37474F); }

    private void medir() {
        float m = 8 * getResources().getDisplayMetrics().density;
        k = Math.min((getWidth() - 2 * m) / ANCHO, (getHeight() - 2 * m) / ALTO);
        ox = (getWidth() - ANCHO * k) / 2;
        oy = (getHeight() - ALTO * k) / 2;
    }

    @Override
    protected void onDraw(Canvas c) {
        medir();
        c.save();
        c.translate(ox, oy);
        c.scale(k, k);
        dibujar(c, true);
        c.restore();
    }

    /** La hoja completa (en puntos). pantalla = true: marca lo escogido. */
    void dibujar(Canvas c, boolean pantalla) {
        Paint blanco = new Paint();
        blanco.setColor(Color.WHITE);
        c.drawRect(0, 0, ANCHO, ALTO, blanco);
        Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
        linea.setColor(Color.BLACK);
        linea.setStyle(Paint.Style.STROKE);
        linea.setStrokeWidth(1.2f);
        c.drawRect(14, 14, ANCHO - 14, ALTO - 14, linea);
        Paint img = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setColor(Color.BLACK);
        for (int i = 0; i < vistas.size(); i++) {
            Vista v = vistas.get(i);
            if (!v.visible || v.foto == null) continue;
            c.drawBitmap(v.foto.bmp, null, new RectF(v.x, v.y, v.x + v.w, v.y + v.h), img);
            if (v.tipo <= 2) medidasGenerales(c, v);
            if (v.tipo <= 2) cotasDeVista(c, v);
            // el círculo de los detalles que salen de esta vista
            for (Vista d : vistas) if (d.tipo == 4 && d.visible && d.padre == i && d.circulo != null) {
                Paint pc = new Paint(Paint.ANTI_ALIAS_FLAG);
                pc.setStyle(Paint.Style.STROKE);
                pc.setStrokeWidth(1f);
                pc.setColor(Color.BLACK);
                pc.setPathEffect(new android.graphics.DashPathEffect(new float[]{4, 3}, 0));
                c.drawCircle(v.x + d.circulo[0], v.y + d.circulo[1], d.circulo[2], pc);
                txt.setTextSize(11);
                txt.setFakeBoldText(true);
                c.drawText(d.letra, v.x + d.circulo[0] + d.circulo[2] * 0.72f, v.y + d.circulo[1] - d.circulo[2] * 0.72f, txt);
            }
            // el nombre de la vista y su escala, debajo
            txt.setTextSize(9.5f);
            txt.setFakeBoldText(true);
            String t = v.nombre + (v.escala > 0 ? "   ESC 1:" + v.escala : "");
            c.drawText(t, v.x + (v.w - txt.measureText(t)) / 2, v.y + v.h + 11, txt);
            if (pantalla && i == escogida) {
                Paint ps = new Paint();
                ps.setStyle(Paint.Style.STROKE);
                ps.setStrokeWidth(1.5f);
                ps.setColor(0xFFFF9800);
                c.drawRect(v.x - 2, v.y - 2, v.x + v.w + 2, v.y + v.h + 2, ps);
            }
        }
        cajetin(c);
    }

    /** Las medidas generales del montaje en cada vista recta (ancho, fondo y alto), por fuera del dibujo. */
    private void medidasGenerales(Canvas c, Vista v) {
        if (caja == null) return;
        Vista3D.Foto f = v.foto;
        float x0 = caja[0], y0 = caja[1], z0 = caja[2], x1 = caja[3], y1 = caja[4], z1 = caja[5];
        float[] h0, h1, v0, v1;
        float largoH, largoV;
        if (v.tipo == 0) { h0 = f.p(x0, y0, z1); h1 = f.p(x1, y0, z1); v0 = f.p(x1, y0, z1); v1 = f.p(x1, y1, z1); largoH = x1 - x0; largoV = y1 - y0; }
        else if (v.tipo == 1) { h0 = f.p(x0, y0, z0); h1 = f.p(x1, y0, z0); v0 = f.p(x1, y0, z0); v1 = f.p(x1, y0, z1); largoH = x1 - x0; largoV = z1 - z0; }
        else { h0 = f.p(x1, y0, z0); h1 = f.p(x1, y1, z0); v0 = f.p(x1, y1, z0); v1 = f.p(x1, y1, z1); largoH = y1 - y0; largoV = z1 - z0; }
        float s = 1f / RES;
        float ax = v.x + Math.min(h0[0], h1[0]) * s, bx = v.x + Math.max(h0[0], h1[0]) * s;
        float yb = v.y + Math.max(h0[1], h1[1]) * s + 14;
        cota(c, ax, yb, bx, yb, Pieza.n(largoH), true);
        float ay = v.y + Math.min(v0[1], v1[1]) * s, by = v.y + Math.max(v0[1], v1[1]) * s;
        float xr = v.x + Math.max(v0[0], v1[0]) * s + 14;
        cota(c, xr, ay, xr, by, Pieza.n(largoV), false);
    }

    /** Las cotas que usted puso en el montaje, cada una en su vista. */
    private void cotasDeVista(Canvas c, Vista v) {
        if (cotas == null) return;
        String tag = v.tipo == 0 ? "Top" : v.tipo == 1 ? "Front" : "Right";
        float s = 1f / RES;
        for (Object[] z : cotas) {
            String vz = (String) z[3];
            if (!(tag.equals(vz) || (v.tipo == 2 && "Left".equals(vz)) || (v.tipo == 1 && "Back".equals(vz)))) continue;
            float[] a3 = (float[]) z[0], b3 = (float[]) z[1];
            float[] a = v.foto.p(a3[0], a3[1], a3[2]), b = v.foto.p(b3[0], b3[1], b3[2]);
            cota(c, v.x + a[0] * s, v.y + a[1] * s, v.x + b[0] * s, v.y + b[1] * s, (String) z[2], Math.abs(a[1] - b[1]) < Math.abs(a[0] - b[0]));
        }
    }

    private static void cota(Canvas c, float ax, float ay, float bx, float by, String t, boolean horizontal) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStrokeWidth(0.7f);
        c.drawLine(ax, ay, bx, by, p);
        float dx = bx - ax, dy = by - ay, l = (float) Math.hypot(dx, dy);
        if (l < 0.5f) return;
        float ux = dx / l, uy = dy / l;
        // flechitas
        for (int s = 0; s < 2; s++) {
            float px = s == 0 ? ax : bx, py = s == 0 ? ay : by, d = s == 0 ? 1 : -1;
            c.drawLine(px, py, px + (ux * 5 - uy * 2) * d, py + (uy * 5 + ux * 2) * d, p);
            c.drawLine(px, py, px + (ux * 5 + uy * 2) * d, py + (uy * 5 - ux * 2) * d, p);
            c.drawLine(px - uy * 4, py + ux * 4, px + uy * 4, py - ux * 4, p);
        }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.BLACK);
        tp.setTextSize(8.5f);
        tp.setFakeBoldText(true);
        float tw = tp.measureText(t), mx = (ax + bx) / 2, my = (ay + by) / 2;
        c.save();
        if (!horizontal) { c.rotate(-90, mx, my); }
        Paint fondo = new Paint();
        fondo.setColor(Color.WHITE);
        c.drawRect(mx - tw / 2 - 1.5f, my - 9, mx + tw / 2 + 1.5f, my - 1, fondo);
        c.drawText(t, mx - tw / 2, my - 2, tp);
        c.restore();
    }

    private void cajetin(Canvas c) {
        float x0 = 14, y0 = ALTO - 14 - 50, x1 = ANCHO - 14, y1 = ALTO - 14;
        Paint l = new Paint(Paint.ANTI_ALIAS_FLAG);
        l.setColor(Color.BLACK);
        l.setStyle(Paint.Style.STROKE);
        l.setStrokeWidth(1f);
        c.drawRect(x0, y0, x1, y1, l);
        float[] cortes = {x0 + 150, x0 + 330, x0 + 430};
        for (float x : cortes) c.drawLine(x, y0, x, y1, l);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.BLACK);
        t.setTextSize(7);
        String[] tit = {"PROGRAMA", "TRABAJO", "ESCALA", "FECHA · DIBUJÓ"};
        float[] xs = {x0, cortes[0], cortes[1], cortes[2]};
        for (int i = 0; i < 4; i++) c.drawText(tit[i], xs[i] + 4, y0 + 10, t);
        t.setTextSize(13);
        t.setFakeBoldText(true);
        c.drawText("ChpWork", xs[0] + 4, y0 + 30, t);
        t.setTextSize(8);
        t.setFakeBoldText(false);
        c.drawText(version, xs[0] + 4, y0 + 43, t);
        t.setTextSize(12);
        t.setFakeBoldText(true);
        String nt = trabajo.length() > 26 ? trabajo.substring(0, 26) : trabajo;
        c.drawText(nt, xs[1] + 4, y0 + 31, t);
        c.drawText(escalaGeneral > 0 ? "1:" + escalaGeneral : "—", xs[2] + 4, y0 + 31, t);
        t.setTextSize(9);
        t.setFakeBoldText(false);
        c.drawText("Medidas en mm", xs[2] + 4, y0 + 44, t);
        c.drawText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date()), xs[3] + 4, y0 + 26, t);
        c.drawText(autor, xs[3] + 4, y0 + 40, t);
    }

    // ---------------- el dedo ----------------

    private int vistaEn(float hx, float hy) {
        for (int i = vistas.size() - 1; i >= 0; i--) {
            Vista v = vistas.get(i);
            if (v.visible && hx >= v.x && hx <= v.x + v.w && hy >= v.y && hy <= v.y + v.h) return i;
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float hx = (e.getX() - ox) / k, hy = (e.getY() - oy) / k;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                escogida = vistaEn(hx, hy);
                arrastrando = false;
                dx0 = hx; dy0 = hy;
                if (escogida >= 0) { vx0 = vistas.get(escogida).x; vy0 = vistas.get(escogida).y; }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (escogida < 0 || poniendoDetalle) return true;
                if (Math.hypot(hx - dx0, hy - dy0) > 4) arrastrando = true;
                if (arrastrando) {
                    Vista v = vistas.get(escogida);
                    v.x = Math.max(14, Math.min(ANCHO - 14 - v.w, vx0 + hx - dx0));
                    v.y = Math.max(14, Math.min(ALTO - 64 - v.h, vy0 + hy - dy0));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (poniendoDetalle && escogida >= 0 && !arrastrando && alDetalle != null) {
                    Vista v = vistas.get(escogida);
                    if (v.tipo == 4) return true;
                    poniendoDetalle = false;
                    alDetalle.en(escogida, (hx - v.x) * RES, (hy - v.y) * RES);
                }
                return true;
        }
        return true;
    }

    /** La escala normal más pequeña (1:N) con que cabe: N ≥ lo que pide. */
    static int escalaNormal(float n) {
        for (int e : ESCALAS) if (e >= n - 0.001f) return e;
        return (int) Math.ceil(n);
    }

    /** Un sitio libre en la hoja para un detalle de w×h (si no hay, abajo a la izquierda). */
    float[] sitioLibre(float w, float h) {
        for (float y = 20; y + h < ALTO - 70; y += 12)
            for (float x = 20; x + w < ANCHO - 20; x += 12) {
                RectF r = new RectF(x, y, x + w, y + h + 14);
                boolean choca = false;
                for (Vista v : vistas) if (v.visible && RectF.intersects(r, new RectF(v.x - 4, v.y - 4, v.x + v.w + 4, v.y + v.h + 30))) { choca = true; break; }
                if (!choca) return new float[]{x, y};
            }
        return new float[]{20, ALTO - 70 - h - 14};
    }
}
