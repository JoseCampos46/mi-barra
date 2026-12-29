package co.jose.chpdxf;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;

/** Pinta un plano completo, igual en la pantalla y en el papel (en el papel, las líneas y las letras van en negro). */
public final class DibujoCapas {
    /** Un montoncito de líneas iguales, para no pintarlas una por una. */
    private static final class Lote { int capa, capa2, color; double grosor; double[] guiones; boolean lleno; final Path p = new Path(); final double[] c = {1e30, 1e30, -1e30, -1e30}; int n; boolean de(Trazo t) { return capa == t.capa && capa2 == t.capa2 && color == t.color && grosor == t.grosor && guiones == t.guiones; } }
    /** Cómo sale en el papel: de qué color y con qué grosor (mm) va cada color del dibujo. */
    public interface Plumas { int color(int c); double grosor(int c); }
    private static final class Monton { final List<Lote> llenos = new ArrayList<>(), lineas = new ArrayList<>(); final List<Trazo> letras = new ArrayList<>(); double x, y; }

    public final Completo c; public boolean papel, conOcultas; public int fondo = Color.WHITE; public Plumas plumas; public float fino = 2, u = 1;   // u = unidades del lienzo por milímetro de papel
    private final Monton modelo, hoja; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path q = new Path(); private final Matrix m = new Matrix(); private final float[] v = new float[9];

    public DibujoCapas(Completo c) { this.c = c; modelo = armar(c.modelo, c.caja(false)); hoja = c.hoja.isEmpty() ? null : armar(c.hoja, c.caja(true)); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND); p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); }
    public boolean hayHoja() { return hoja != null; }

    private static Monton armar(List<Trazo> l, double[] k) {
        Monton z = new Monton(); z.x = (k[0] + k[2]) / 2; z.y = (k[1] + k[3]) / 2;
        for (Trazo t : l) {
            if (t.txt != null) { z.letras.add(t); continue; } if (t.p == null || t.p.length < 4) continue; List<Lote> d = t.lleno ? z.llenos : z.lineas; Lote o = null; for (int i = d.size() - 1; i >= Math.max(0, d.size() - 12); i--) if (d.get(i).n < 500 && d.get(i).de(t)) { o = d.get(i); break; }
            if (o == null || t.cortes != null) { o = new Lote(); o.capa = t.capa; o.capa2 = t.capa2; o.color = t.color; o.grosor = t.grosor; o.guiones = t.guiones; o.lleno = t.lleno; if (t.cortes != null) { o.p.setFillType(Path.FillType.EVEN_ODD); o.n = 1000; } d.add(o); }
            int s = 0; for (int i = 0; i + 1 < t.p.length; i += 2) { boolean ini = i == 0; if (t.cortes != null && s < t.cortes.length && t.cortes[s] == i) { if (i > 0) o.p.close(); ini = true; s++; } float x = (float) (t.p[i] - z.x), y = (float) (t.p[i + 1] - z.y); if (ini) o.p.moveTo(x, y); else o.p.lineTo(x, y); Anillo.meter(o.c, t.p[i], t.p[i + 1]); } if (t.cerrado) o.p.close(); o.n++;
        }
        return z;
    }

    private boolean ve(int a, int b) { Completo.Capa x = c.capas.get(a); return x.ve && (b < 0 || c.capas.get(b).ve) && !(papel && (!x.imprime || x.nombre.equalsIgnoreCase("DEFPOINTS"))); }

    /** esc = unidades del lienzo por unidad del dibujo; (ox, oy) = dónde cae el 0,0. La Y sube. */
    public void pintar(Canvas k, boolean enHoja, double esc, double ox, double oy, float w, float h) {
        if (!enHoja || hoja == null) { monton(k, modelo, esc, ox, oy, 0, 0, w, h); return; }
        for (Completo.Ventana z : c.ventanas) { float x0 = (float) ((z.x - z.w / 2) * esc + ox), x1 = (float) ((z.x + z.w / 2) * esc + ox), y0 = (float) (oy - (z.y + z.h / 2) * esc), y1 = (float) (oy - (z.y - z.h / 2) * esc); if (x1 < 0 || y1 < 0 || x0 > w || y0 > h) continue; double e = esc * z.h / z.vh; k.save(); k.clipRect(x0, y0, x1, y1); if (z.giro != 0) k.rotate((float) -z.giro, (x0 + x1) / 2, (y0 + y1) / 2); double X = (x0 + x1) / 2.0 - z.cx * e, Y = (y0 + y1) / 2.0 + z.cy * e; if (z.giro != 0) monton(k, modelo, e, X, Y, -1e6f, -1e6f, 1e6f, 1e6f); else monton(k, modelo, e, X, Y, Math.max(0, x0), Math.max(0, y0), Math.min(w, x1), Math.min(h, y1)); k.restore(); }
        monton(k, hoja, esc, ox, oy, 0, 0, w, h);
    }

    private void monton(Canvas k, Monton z, double esc, double ox, double oy, float a, float b, float w, float h) {
        v[0] = (float) esc; v[1] = 0; v[2] = (float) (z.x * esc + ox); v[3] = 0; v[4] = (float) -esc; v[5] = (float) (oy - z.y * esc); v[6] = v[7] = 0; v[8] = 1; m.setValues(v);
        p.setStyle(Paint.Style.FILL); for (Lote o : z.llenos) if (toca(o, esc, ox, oy, a, b, w, h)) { { boolean gr = o.p.getFillType() == Path.FillType.EVEN_ODD; int col = tinta(o.color); p.setColor(gr ? papel && col == Color.BLACK ? 0xFFDCDCDC : claro(col, papel ? Color.WHITE : fondo) : col); } o.p.transform(m, q); q.setFillType(o.p.getFillType()); k.drawPath(q, p); }
        p.setStyle(Paint.Style.STROKE);
        for (Lote o : z.lineas) if (toca(o, esc, ox, oy, a, b, w, h)) {
            p.setColor(tinta(o.color)); float g = o.grosor > 0 ? (float) (o.grosor * esc) : papel && plumas != null ? (float) plumas.grosor(o.color) * u : papel && o.grosor < 0 ? (float) Math.min(0.5, -o.grosor / 100) * u : o.grosor <= -30 ? fino * 1.7f : fino; p.setStrokeWidth(Math.max(g, papel ? (plumas == null ? 0.09f : 0.05f) * u : fino)); p.setPathEffect(guiones(o.guiones, esc)); o.p.transform(m, q); k.drawPath(q, p); }
        p.setPathEffect(null); p.setStyle(Paint.Style.FILL);
        for (Trazo t : z.letras) { if (!ve(t.capa, t.capa2)) continue; float s = (float) (t.alto * esc), x = (float) (t.x * esc + ox), y = (float) (oy - t.y * esc), l = (float) (t.ancho() * esc) + 2 * s; if (s < (papel ? 0.3f * u : 3) || x + l < a || y + l < b || x - l > w || y - l > h) continue; p.setColor(tinta(t.color)); letra(k, p, t, x, y, s); }
    }

    /** s = alto de la mayúscula en unidades del lienzo. */
    public static void letra(Canvas k, Paint p, Trazo t, float x, float y, float s) { p.setTextSize(s / 0.72f); p.setTextAlign(t.ax == 0 ? Paint.Align.LEFT : t.ax == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT); k.save(); k.translate(x, y); k.rotate((float) -Math.toDegrees(t.giro)); if (t.estira != 1) k.scale((float) t.estira, 1); k.drawText(t.txt, 0, t.ay == 3 ? s : t.ay == 2 ? s / 2 : 0, p); k.restore(); }

    /** Las cotas que trae el perfil, en azul. Si el número queda muy chiquito, se agranda para leerlo. d = densidad de la pantalla. */
    public static void cotas(Canvas c, List<Trazo> l, double[] m, double esc, double ox, double oy, float d) { cotas(c, l, m, esc, ox, oy, d, false); }
    public static void cotas(Canvas c, List<Trazo> l, double[] m, double esc, double ox, double oy, float d, boolean oscuro) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Path r = new Path(); p.setColor(oscuro ? 0xFF6FB1FF : 0xFF1257D6); p.setTypeface(Typeface.DEFAULT_BOLD); p.setStrokeWidth(1.2f * d);
        for (Trazo o : l) { Trazo t = o.mover(m);
            if (t.txt != null) { p.setStyle(Paint.Style.FILL); letra(c, p, t, (float) (t.x * esc + ox), (float) (oy - t.y * esc), (float) Math.max(9 * d, t.alto * esc)); continue; }
            r.rewind(); for (int i = 0; i + 1 < t.p.length; i += 2) { float x = (float) (t.p[i] * esc + ox), y = (float) (oy - t.p[i + 1] * esc); if (i == 0) r.moveTo(x, y); else r.lineTo(x, y); } if (t.cerrado) r.close(); p.setStyle(t.lleno ? Paint.Style.FILL : Paint.Style.STROKE); c.drawPath(r, p); }
    }

    private int tinta(int c) { return papel ? plumas == null ? Color.BLACK : plumas.color(c) : Completo.tono(c, Completo.oscuro(fondo)); }
    private static int claro(int c, int f) { return 0xFF000000 | ((c >> 16 & 255) + (f >> 16 & 255) * 2) / 3 << 16 | ((c >> 8 & 255) + (f >> 8 & 255) * 2) / 3 << 8 | ((c & 255) + (f & 255) * 2) / 3; }
    private boolean toca(Lote o, double esc, double ox, double oy, float a, float b, float w, float h) { return ve(o.capa, o.capa2) && o.c[2] * esc + ox >= a - 4 && o.c[0] * esc + ox <= w + 4 && oy - o.c[1] * esc >= b - 4 && oy - o.c[3] * esc <= h + 4; }
    private DashPathEffect guiones(double[] g, double esc) { if (g == null) return null; int n = g.length / 2 * 2; float s = 0; float[] f = new float[n]; for (int i = 0; i < n; i++) { f[i] = (float) Math.max(papel ? 0.2 * u : 1, Math.abs(g[i]) * esc); s += f[i]; } return n < 2 || s < (papel ? 1.2f * u : 7) ? null : new DashPathEffect(f, 0); }
}
