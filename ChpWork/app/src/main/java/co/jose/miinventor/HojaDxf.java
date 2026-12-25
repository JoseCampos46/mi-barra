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
import co.jose.chpdxf.Montaje;

/** v9.9 · La hoja carta de un DXF: escoge sola la mejor escala. Líneas negras, sólidos en gris claro. */
final class HojaDxf {
    private static final double[] ESC = {10, 5, 2, 1, 1 / 2.0, 1 / 5.0, 1 / 10.0, 1 / 20.0, 1 / 25.0, 1 / 50.0, 1 / 100.0, 1 / 200.0};
    private static final double MARGEN = 10, ROTULO = 18, COTA = 13;
    final Montaje m; final double[] c; final String titulo, parte;
    boolean perfilSolido = true, accesorioSolido, conFondo;
    double ancho, alto, escala;

    final Plan2 plan;   // v10: las líneas, cotas y textos del Plano (o null)

    HojaDxf(Montaje m, Plan2 plan, double[] caja, String titulo, String parte) {
        this.m = m; this.plan = plan; c = caja; this.titulo = titulo; this.parte = parte;
        double w = Math.max(0.1, c[2] - c[0]), h = Math.max(0.1, c[3] - c[1]);
        for (double s : ESC) for (int o = 0; o < 2; o++) {   // primero acostada
            if (escala > 0) break; double W = o == 0 ? 279.4 : 215.9, H = o == 0 ? 215.9 : 279.4;
            if (w * s <= W - 2 * MARGEN - 6 && h * s <= H - 2 * MARGEN - ROTULO - COTA - 6) { escala = s; ancho = W; alto = H; }
        }
        if (escala == 0) { ancho = 279.4; alto = 215.9; escala = Math.min((ancho - 26) / w, (alto - 57) / h); }
    }

    String textoEscala() { for (double s : ESC) if (s == escala) return s >= 1 ? (int) s + ":1" : "1:" + Math.round(1 / s); return "ajustada a la hoja"; }

    /** u = unidades del lienzo por milímetro de papel. */
    void pintar(Canvas k, float u) {
        k.drawColor(Color.WHITE); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(0.35f * u);
        float M = (float) MARGEN * u, W = (float) ancho * u, H = (float) alto * u; k.drawRect(M, M, W - M, H - M, p);
        double w = (c[2] - c[0]) * escala, h = (c[3] - c[1]) * escala, x0 = (ancho - w) / 2, libre = alto - 2 * MARGEN - ROTULO - COTA, y1 = MARGEN + (libre + h) / 2 + 1;   // y1 = piso del dibujo
        Dibujo d = new Dibujo(); d.papel = true; d.borde = 0.35f * u; d.fino = 0.18f * u; d.raya = 0.13f * u; d.perfilSolido = perfilSolido; d.accesorios = accesorioSolido ? 2 : 1; d.conFondo = conFondo;
        k.save(); k.clipRect(M, M, W - M, (float) (alto - MARGEN - ROTULO) * u); Montaje s = solo(); d.pintar(k, s, escala * u, (x0 - c[0] * escala) * u, (y1 + c[1] * escala) * u); if (plan != null) plano(k, p, u, x0 - c[0] * escala, y1 + c[1] * escala); k.restore();
        boolean acotado = false; if (plan != null) for (Plan2.Amarre z : plan.amarres) if (z.cota()) acotado = true;
        if (!acotado) {   // si él ya puso sus cotas, la hoja no agrega la total
        // medidas totales
        p.setStrokeWidth(0.18f * u); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(4.2f * u); p.setTextAlign(Paint.Align.CENTER);
        float a = (float) x0 * u, b = (float) (x0 + w) * u, y = (float) (y1 + 7) * u, t = 1.6f * u; k.drawLine(a, y, b, y, p); k.drawLine(a, y - t, a, y + t, p); k.drawLine(b, y - t, b, y + t, p); numero(k, p, Montaje.num(c[2] - c[0]), (a + b) / 2, y, u);
        if (ancho - 2 * MARGEN - w > 30) {
            float x = (float) (x0 + w + 6) * u, i = (float) (y1 - h) * u, j = (float) y1 * u; k.drawLine(x, i, x, j, p); k.drawLine(x - t, i, x + t, i, p); k.drawLine(x - t, j, x + t, j, p);
            k.save(); k.rotate(-90, x, (i + j) / 2); numero(k, p, Montaje.num(c[3] - c[1]), x, (i + j) / 2, u); k.restore();
        }
        }
        // rótulo
        float rx = W - M - 118 * u, ry = H - M - (float) ROTULO * u, mx = rx + 72 * u, my = ry + 9 * u; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(0.35f * u); k.drawLine(rx, ry, W - M, ry, p); k.drawLine(rx, ry, rx, H - M, p); k.drawLine(mx, ry, mx, H - M, p); k.drawLine(rx, my, W - M, my, p);
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.LEFT); letra(k, p, titulo.toUpperCase(Locale.ROOT), rx, my, 72, u); letra(k, p, parte.toUpperCase(Locale.ROOT), rx, H - M, 72, u); letra(k, p, "ESCALA " + textoEscala().toUpperCase(Locale.ROOT), mx, my, 46, u); letra(k, p, "CARTA · MEDIDAS EN MM", mx, H - M, 46, u);
    }

    /** Lo propio del Plano. px, py: dónde cae el 0,0 en milímetros de papel (la Y sube). */
    private void plano(Canvas k, Paint p, float u, double px, double py) {
        p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        for (Plan2.Ent e : plan.ents.values()) {
            if (e.oculta || (e.tipo == Plan2.BLO && !e.rect())) continue; p.setStrokeWidth(0.35f * u); if (e.rect()) { for (int s = 0; s < 4; s++) { double[] l = plan.linea(new Plan2.Ref(e.id, s)); raya(k, p, u, px, py, l[0], l[1], l[2], l[3]); } continue; }
            if (e.tipo == Plan2.LIN) raya(k, p, u, px, py, e.v[0], e.v[1], e.v[2], e.v[3]);
            else if (e.tipo == Plan2.CIR) k.drawCircle((float) (px + e.v[0] * escala) * u, (float) (py - e.v[1] * escala) * u, (float) (e.v[2] * escala) * u, p);
            else if (e.tipo == Plan2.ARC) arco(k, p, u, px, py, e.v[0], e.v[1], e.v[2], e.v[3], e.v[4] - e.v[3]);
            else { p.setStyle(Paint.Style.FILL); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextAlign(Paint.Align.LEFT); p.setTextSize((float) Math.max(2.2, e.alto * escala * 1.35) * u); k.drawText(e.txt, (float) (px + e.v[0] * escala) * u, (float) (py - e.v[1] * escala) * u, p); p.setStyle(Paint.Style.STROKE); }
        }
        p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(3.4f * u); p.setTextAlign(Paint.Align.CENTER);
        for (Plan2.Amarre a : plan.amarres) {
            if (!a.cota() || !plan.viva(a)) continue; Plan2.Cota q = plan.cota(a); if (q == null) continue; p.setStrokeWidth(0.18f * u);
            for (double[] r : q.rayas) raya(k, p, u, px, py, r[0], r[1], r[2], r[3]); if (q.arco != null) arco(k, p, u, px, py, q.arco[0], q.arco[1], q.arco[2], q.arco[3], q.arco[4]);
            float x = (float) (px + q.tx * escala) * u, y = (float) (py - q.ty * escala) * u; k.save(); k.rotate((float) -Math.toDegrees(q.giro), x, y); numero(k, p, a.valor(), x, y, u); k.restore();
        }
    }
    private void raya(Canvas k, Paint p, float u, double px, double py, double a, double b, double c, double d) { k.drawLine((float) (px + a * escala) * u, (float) (py - b * escala) * u, (float) (px + c * escala) * u, (float) (py - d * escala) * u, p); }
    private void arco(Canvas k, Paint p, float u, double px, double py, double cx, double cy, double r, double a0, double g) { float x = (float) (px + cx * escala) * u, y = (float) (py - cy * escala) * u, q = (float) (r * escala) * u; k.drawArc(x - q, y - q, x + q, y + q, (float) -Math.toDegrees(a0), (float) -Math.toDegrees(g), false, p); }

    /** La hoja en chiquito, para la vista previa. */
    Bitmap vistazo() { float u = 100 / 25.4f; Bitmap b = Bitmap.createBitmap(Math.round((float) ancho * u), Math.round((float) alto * u), Bitmap.Config.ARGB_8888); pintar(new Canvas(b), u); return b; }

    /** Solo las piezas que caen en la vista escogida. */
    private Montaje solo() {
        Montaje s = new Montaje(); s.nombre = m.nombre; s.bloques.addAll(m.bloques); s.fondo.addAll(m.fondo);
        for (co.jose.chpdxf.Pieza p : m.piezas) { double[] q = p.caja(); if (q[2] >= c[0] - 0.01 && q[0] <= c[2] + 0.01 && q[3] >= c[1] - 0.01 && q[1] <= c[3] + 0.01) s.piezas.add(p); }
        return s;
    }

    private static void numero(Canvas k, Paint p, String t, float x, float y, float u) {
        float a = p.measureText(t) / 2 + 1.5f * u; p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); k.drawRect(x - a, y - 2.6f * u, x + a, y + 2.6f * u, p); p.setColor(Color.BLACK); k.drawText(t, x, y + 1.5f * u, p); p.setStyle(Paint.Style.STROKE);
    }
    private static void letra(Canvas k, Paint p, String t, float x, float y, float w, float u) { float z = 4 * u; p.setTextSize(z); while (z > 2 * u && p.measureText(t) > (w - 4) * u) p.setTextSize(z -= 0.2f * u); k.drawText(t, x + 2 * u, y - 3 * u, p); }

    void pdf(OutputStream o) throws IOException {
        PdfDocument d = new PdfDocument(); float u = 72 / 25.4f; PdfDocument.Page p = d.startPage(new PdfDocument.PageInfo.Builder(Math.round((float) ancho * u), Math.round((float) alto * u), 1).create()); pintar(p.getCanvas(), u); d.finishPage(p); try { d.writeTo(o); } finally { d.close(); }
    }
    void png(OutputStream o) {
        float u = 200 / 25.4f; Bitmap b = Bitmap.createBitmap(Math.round((float) ancho * u), Math.round((float) alto * u), Bitmap.Config.ARGB_8888); pintar(new Canvas(b), u); b.setHasAlpha(false); b.compress(Bitmap.CompressFormat.PNG, 100, o); b.recycle();
    }
}
