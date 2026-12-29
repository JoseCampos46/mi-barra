package co.jose.miinventor;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;

import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.DibujoCapas;
import co.jose.chpdxf.Montaje;

/** v10.2 · La hoja de un DXF en cualquier papel: propone la mejor escala normal, y las plumas dicen color y grosor. */
class HojaDxf {
    static final double MARGEN = 10, ROTULO = 18, COTA = 13;
    final Montaje m; final double[] c; final String titulo, parte;
    boolean medidas = true;   // v10.1: ancho y alto en la hoja
    boolean perfilSolido = true, accesorioSolido, conFondo;
    double ancho, alto, escala;

    final Plan2 plan;   // v10: las líneas, cotas y textos del Plano (o null)

    final Ajuste j; boolean cabe = true, propuesta; double real;   // real = la escala de verdad (papel / realidad)

    HojaDxf(Montaje m, Plan2 plan, double[] caja, String titulo, String parte, Ajuste j, boolean medidas) {
        this.m = m; this.plan = plan; c = caja; this.titulo = titulo; this.parte = parte; this.j = j; this.medidas = medidas; if (plan != null) for (Plan2.Amarre z : plan.amarres) if (z.cota()) this.medidas = false;
        if (j.s > 0) { real = j.s; int o = j.pos == 1 ? 1 : j.pos == 2 ? 0 : cabe(real, 0) || !cabe(real, 1) ? 0 : 1; poner(o); cabe = cabe(real, o); }
        else { propuesta = true; for (double s : Ajuste.ESC) for (int o = 0; o < 2; o++) if (real == 0 && !Ajuste.rara(s) && (j.pos == 0 || j.pos == 1 + (1 - o)) && cabe(s, o)) { real = s; poner(o); }
            if (real == 0) { int o = j.pos == 1 ? 1 : j.pos == 2 ? 0 : justa(0) >= justa(1) ? 0 : 1; poner(o); real = justa(o); } }
        escala = real * j.unidad;
    }
    private void poner(int o) { ancho = o == 0 ? j.h : j.w; alto = o == 0 ? j.w : j.h; }   // o: 0 acostada, 1 parada
    private double borde() { return j.marco ? 2 * MARGEN + 6 : 12; }
    private double pie() { return (j.marco ? ROTULO : 0) + (medidas ? COTA : 0); }
    private double justa(int o) { return Math.min(((o == 0 ? j.h : j.w) - borde()) / Math.max(1e-6, (c[2] - c[0]) * j.unidad), ((o == 0 ? j.w : j.h) - borde() - pie()) / Math.max(1e-6, (c[3] - c[1]) * j.unidad)); }
    private boolean cabe(double s, int o) { return s <= justa(o) * 1.0000001; }
    /** ¿Cabe a esa escala en este papel, como quedó puesto? */
    boolean cabria(double s) { return j.pos == 0 ? cabe(s, 0) || cabe(s, 1) : cabe(s, j.pos == 1 ? 1 : 0); }

    String textoEscala() { for (double s : Ajuste.ESC) if (Math.abs(s - real) < 1e-9 * s) return Ajuste.escala(s); return propuesta ? "ajustada a la hoja" : Ajuste.escala(real); }

    /** u = unidades del lienzo por milímetro de papel. */
    void pintar(Canvas k, float u) {
        k.drawColor(Color.WHITE); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth((float) (j.plumas.modo == Plumas.NEGRO ? j.plumas.pluma(Plumas.MAGENTA) : 0.35) * u);
        double MG = j.marco ? MARGEN : 6; float M = (float) MG * u, W = (float) ancho * u, H = (float) alto * u; if (j.marco) k.drawRect(M, M, W - M, H - M, p);
        double w = (c[2] - c[0]) * escala, h = (c[3] - c[1]) * escala, x0 = (ancho - w) / 2, libre = alto - 2 * MG - pie(), y1 = MG + (libre + h) / 2 + (j.marco ? 1 : 0);   // y1 = piso del dibujo
        k.save(); k.clipRect(M, M, W - M, (float) (alto - MG - (j.marco ? ROTULO : 0)) * u); dibujo(k, p, u, x0 - c[0] * escala, y1 + c[1] * escala); k.restore(); p.setColor(Color.BLACK);
        if (medidas) {   // si él ya puso sus cotas, la hoja no agrega la total
        // medidas totales
        p.setStrokeWidth(0.18f * u); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(4.2f * u); p.setTextAlign(Paint.Align.CENTER);
        float a = (float) x0 * u, b = (float) (x0 + w) * u, y = (float) (y1 + 7) * u, t = 1.6f * u; k.drawLine(a, y, b, y, p); k.drawLine(a, y - t, a, y + t, p); k.drawLine(b, y - t, b, y + t, p); numero(k, p, Montaje.num(c[2] - c[0]), (a + b) / 2, y, u);
        if (ancho - 2 * MARGEN - w > 30) {
            float x = (float) (x0 + w + 6) * u, i = (float) (y1 - h) * u, j = (float) y1 * u; k.drawLine(x, i, x, j, p); k.drawLine(x - t, i, x + t, i, p); k.drawLine(x - t, j, x + t, j, p);
            k.save(); k.rotate(-90, x, (i + j) / 2); numero(k, p, Montaje.num(c[3] - c[1]), x, (i + j) / 2, u); k.restore();
        }
        }
        if (!j.marco) return;
        // rótulo
        float rx = W - M - 118 * u, ry = H - M - (float) ROTULO * u, mx = rx + 72 * u, my = ry + 9 * u; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(0.35f * u); k.drawLine(rx, ry, W - M, ry, p); k.drawLine(rx, ry, rx, H - M, p); k.drawLine(mx, ry, mx, H - M, p); k.drawLine(rx, my, W - M, my, p);
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.LEFT); letra(k, p, titulo.toUpperCase(Locale.ROOT), rx, my, 72, u); letra(k, p, parte.toUpperCase(Locale.ROOT), rx, H - M, 72, u); letra(k, p, "ESCALA " + textoEscala().toUpperCase(Locale.ROOT), mx, my, 46, u); letra(k, p, j.papel.toUpperCase(Locale.ROOT) + " · MEDIDAS EN " + (j.unidad == 10 ? "CM" : j.unidad == 1000 ? "METROS" : j.unidad == 25.4 ? "PULGADAS" : "MM"), mx, H - M, 46, u);
    }

    /** px, py: dónde cae el 0,0 en milímetros de papel (la Y sube). */
    void dibujo(Canvas k, Paint p, float u, double px, double py) {
        Plumas g = j.plumas; Dibujo d = new Dibujo(); d.papel = true; d.borde = (float) g.grosor(Plumas.VERDE) * u; d.fino = (float) Math.min(0.18, g.grosor(Plumas.VERDE)) * u; d.raya = 0.13f * u; d.perfilSolido = perfilSolido; d.accesorios = accesorioSolido ? 2 : 1; d.conFondo = conFondo; if (g.modo == Plumas.COLORES) { d.colores = true; d.tinta = Color.BLACK; }
        d.pintar(k, solo(), escala * u, px * u, py * u); if (plan != null) plano(k, p, u, px, py);
    }
    private DibujoCapas capas;
    private void plano(Canvas k, Paint p, float u, double px, double py) {
        if (capas == null) capas = new DibujoCapas(plan.trazos()); capas.papel = true; capas.plumas = j.plumas; capas.u = u; capas.fino = 0.18f * u; capas.pintar(k, false, escala * u, px * u, py * u, (float) ancho * u, (float) alto * u);
        p.setColor(j.plumas.color(Plumas.AZUL)); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setPathEffect(null);
        p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(3.4f * u); p.setTextAlign(Paint.Align.CENTER);
        for (Plan2.Amarre a : plan.amarres) {
            if (!a.cota() || !plan.viva(a)) continue; Plan2.Cota q = plan.cota(a); if (q == null) continue; p.setStrokeWidth((float) j.plumas.grosor(Plumas.AZUL) * u);
            for (double[] r : q.rayas) raya(k, p, u, px, py, r[0], r[1], r[2], r[3]); if (q.arco != null) arco(k, p, u, px, py, q.arco[0], q.arco[1], q.arco[2], q.arco[3], q.arco[4]);
            float x = (float) (px + q.tx * escala) * u, y = (float) (py - q.ty * escala) * u; k.save(); k.rotate((float) -Math.toDegrees(q.giro), x, y); numero(k, p, a.valor(), x, y, u); k.restore();
        }
    }
    private void raya(Canvas k, Paint p, float u, double px, double py, double a, double b, double c, double d) { k.drawLine((float) (px + a * escala) * u, (float) (py - b * escala) * u, (float) (px + c * escala) * u, (float) (py - d * escala) * u, p); }
    private void arco(Canvas k, Paint p, float u, double px, double py, double cx, double cy, double r, double a0, double g) { float x = (float) (px + cx * escala) * u, y = (float) (py - cy * escala) * u, q = (float) (r * escala) * u; k.drawArc(x - q, y - q, x + q, y + q, (float) -Math.toDegrees(a0), (float) -Math.toDegrees(g), false, p); }

    /** La hoja en chiquito, para la vista previa. */
    Bitmap vistazo() { float u = (float) Math.min(110 / 25.4, 1400 / Math.max(ancho, alto)); Bitmap b = Bitmap.createBitmap(Math.round((float) ancho * u), Math.round((float) alto * u), Bitmap.Config.ARGB_8888); pintar(new Canvas(b), u); return b; }

    /** Solo las piezas que caen en la vista escogida. */
    private Montaje solo() {
        Montaje s = new Montaje(); s.nombre = m.nombre; s.bloques.addAll(m.bloques); s.fondo.addAll(m.fondo);
        for (co.jose.chpdxf.Pieza p : m.piezas) { double[] q = p.caja(); if (q[2] >= c[0] - 0.01 && q[0] <= c[2] + 0.01 && q[3] >= c[1] - 0.01 && q[1] <= c[3] + 0.01) s.piezas.add(p); }
        return s;
    }

    private static void numero(Canvas k, Paint p, String t, float x, float y, float u) {
        float a = p.measureText(t) / 2 + 1.5f * u; p.setStyle(Paint.Style.FILL); int col = p.getColor(); p.setColor(Color.WHITE); k.drawRect(x - a, y - 2.6f * u, x + a, y + 2.6f * u, p); p.setColor(col); k.drawText(t, x, y + 1.5f * u, p); p.setStyle(Paint.Style.STROKE);
    }
    private static void letra(Canvas k, Paint p, String t, float x, float y, float w, float u) { float z = 4 * u; p.setTextSize(z); while (z > 2 * u && p.measureText(t) > (w - 4) * u) p.setTextSize(z -= 0.2f * u); k.drawText(t, x + 2 * u, y - 3 * u, p); }

    void pdf(OutputStream o) throws IOException {
        PdfDocument d = new PdfDocument(); float u = 72 / 25.4f; PdfDocument.Page p = d.startPage(new PdfDocument.PageInfo.Builder(Math.round((float) ancho * u), Math.round((float) alto * u), 1).create()); pintar(p.getCanvas(), u); d.finishPage(p); try { d.writeTo(o); } finally { d.close(); }
    }
    void png(OutputStream o) {
        float u = (float) Math.min(200 / 25.4, Math.sqrt(22e6 / (ancho * alto))); Bitmap b = Bitmap.createBitmap(Math.round((float) ancho * u), Math.round((float) alto * u), Bitmap.Config.ARGB_8888); pintar(new Canvas(b), u); b.setHasAlpha(false); b.compress(Bitmap.CompressFormat.PNG, 100, o); b.recycle();
    }
}
