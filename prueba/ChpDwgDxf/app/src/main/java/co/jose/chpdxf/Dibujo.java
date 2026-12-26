package co.jose.chpdxf;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.WeakHashMap;

/** Pinta el montaje igual en la pantalla y en el papel. */
public final class Dibujo {
    public static final String[] NOMBRES = {"Gris", "Verde", "Azul", "Amarillo", "Naranja", "Rosado", "Lila", "Café"};
    public static final int[] TONOS = {0xFFDCDCDC, 0xFFCFE8CF, 0xFFCFE0F5, 0xFFFAF0B4, 0xFFF8E0B8, 0xFFF6D3D8, 0xFFE2D5EF, 0xFFE6D8C8};

    /** Color sólido propio de cada material (opción 2). */
    public static int tonoDe(int tipo) {
        switch (tipo) { case Bloque.MADERA: return 7; case Bloque.VIDRIO: return 3; case Bloque.EMPAQUE: return 6; case Bloque.CHAZO: return 4; case Bloque.TORNILLO: case Bloque.REMACHE: return 2; case Bloque.TUERCA: return 1; default: return 0; }
    }

    // grosores en la unidad del lienzo
    public float borde = 3, fino = 1.6f, raya = 1.1f;
    public float minimo = 0;            // más chiquita que esto en pantalla, la pieza va sin rayitas
    public boolean papel;               // en papel: todo sólido sale gris claro
    public boolean perfilSolido = true;
    public int accesorios = 0;          // 0 = como lo dejó cada pieza, 1 = todos achurados, 2 = todos sólidos
    public boolean conFondo;
    public Pieza elegida;
    public boolean sinApagar;           // en el Plano, escoger una pieza no apaga las otras

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WeakHashMap<Bloque, Object[]> hecho = new WeakHashMap<>();
    private final Matrix mt = new Matrix();
    private final float[] v = new float[9];
    private final Path t = new Path();

    public Dibujo() { p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND); }

    /** Olvida lo dibujado de un bloque que cambió. */
    public void olvidar(Bloque b) { hecho.remove(b); }

    private Object[] formas(Bloque b) {
        Object[] o = hecho.get(b); if (o != null) return o;
        Path c = new Path(), r = new Path(), m = new Path(); c.setFillType(Path.FillType.EVEN_ODD);
        for (Anillo a : b.anillos) linea(c, a.puntos(), a.cerrado);
        for (double[] q : b.achurado()) { if (q.length == 4 && q[0] == q[2] && q[1] == q[3]) { r.moveTo((float) q[0], (float) q[1]); r.lineTo((float) q[0] + 0.02f, (float) q[1]); } else linea(r, q, false); }
        for (Curva k : b.marcas) linea(m, k.puntos(0.12), false);
        hecho.put(b, o = new Object[]{c, r, m}); return o;
    }

    private static void linea(Path p, double[] q, boolean cierra) {
        for (int i = 0; i + 1 < q.length; i += 2) if (i == 0) p.moveTo((float) q[0], (float) q[1]); else p.lineTo((float) q[i], (float) q[i + 1]);
        if (cierra) p.close();
    }

    /** esc = unidades del lienzo por milímetro; (ox, oy) = dónde cae el 0,0 del plano. La Y sube. */
    public void pintar(Canvas c, Montaje m, double esc, double ox, double oy) {
        if (conFondo && !m.fondo.isEmpty()) {
            p.setStyle(Paint.Style.STROKE); p.setColor(papel ? Color.BLACK : 0xFF9E9E9E); p.setStrokeWidth(raya); t.rewind();
            for (Curva k : m.fondo) { double[] q = k.puntos(0.2); for (int i = 0; i + 1 < q.length; i += 2) { float x = (float) (q[i] * esc + ox), y = (float) (oy - q[i + 1] * esc); if (i == 0) t.moveTo(x, y); else t.lineTo(x, y); } }
            c.drawPath(t, p);
        }
        enTaller = m.taller != null; if (enTaller) taller(c, m.taller, esc, ox, oy);
        for (Pieza z : m.piezas) if (z != elegida) pieza(c, z, esc, ox, oy, elegida != null && !sinApagar && !enTaller);
        if (elegida != null) pieza(c, elegida, esc, ox, oy, false);
    }

    private void pieza(Canvas c, Pieza z, double esc, double ox, double oy, boolean apagada) {
        double[] m = z.m; double[] k = z.b.caja(); double f = Math.hypot(m[0], m[1]) * esc;
        // fuera de la pantalla no se pinta
        double cx = M.x(m, (k[0] + k[2]) / 2, (k[1] + k[3]) / 2) * esc + ox, cy = oy - M.y(m, (k[0] + k[2]) / 2, (k[1] + k[3]) / 2) * esc, rad = Math.hypot(k[2] - k[0], k[3] - k[1]) / 2 * f + 8;
        if (!papel && (cx + rad < 0 || cy + rad < 0 || cx - rad > c.getWidth() || cy - rad > c.getHeight())) return;
        v[0] = (float) (m[0] * esc); v[1] = (float) (m[2] * esc); v[2] = (float) (m[4] * esc + ox); v[3] = (float) (-m[1] * esc); v[4] = (float) (-m[3] * esc); v[5] = (float) (oy - m[5] * esc); v[6] = 0; v[7] = 0; v[8] = 1;
        mt.setValues(v); Object[] o = formas(z.b);
        boolean perfil = z.b.tipo == Bloque.PERFIL, solido = perfil ? (enTaller ? z.color > 0 || z.solido : perfilSolido) : accesorios == 2 || (accesorios == 0 && z.solido);
        int tono = papel ? 0xFFDCDCDC : TONOS[perfil ? z.color : z.color > 0 ? z.color : tonoDe(z.b.tipo)], negro = apagada ? 0xFFB9B9B9 : Color.BLACK;
        if (papel && !perfil && z.b.tipo == Bloque.TORNILLO) solido = false;
        t.rewind(); ((Path) o[0]).transform(mt, t); t.setFillType(Path.FillType.EVEN_ODD);
        p.setStyle(Paint.Style.FILL); p.setColor(apagada ? (solido ? 0xFFF4F4F4 : 0xFFFFFFFF) : enTaller && z == elegida ? 0xFFFFE082 : solido ? tono : Color.WHITE); if (!enTaller || solido || z == elegida) c.drawPath(t, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(negro); p.setStrokeWidth(perfil ? borde : fino); c.drawPath(t, p);
        double chico = Math.min(k[2] - k[0], k[3] - k[1]) * f;
        if (papel || chico > minimo) {
            p.setStrokeWidth(raya);
            if (!solido) { t.rewind(); ((Path) o[1]).transform(mt, t); p.setStrokeWidth(z.b.tipo == Bloque.CHAZO ? raya * 1.6f : raya); c.drawPath(t, p); p.setStrokeWidth(raya); }
            t.rewind(); ((Path) o[2]).transform(mt, t); c.drawPath(t, p);
        }
    }

    // ---------------- v1.3: el plano de taller ----------------

    private boolean enTaller; private Taller deQuien; private double bx, by; private final Path tl = new Path(), tf = new Path(), tm = new Path(); private final java.util.List<Object[]> tp = new java.util.ArrayList<>(); private final java.util.List<Taller.Texto> tt = new java.util.ArrayList<>();

    private void prepara(Taller k) {
        if (deQuien == k) return; deQuien = k; double[] c = k.caja(); bx = c[0] > c[2] ? 0 : c[0]; by = c[0] > c[2] ? 0 : c[1]; tl.rewind(); tf.rewind(); tm.rewind(); tp.clear(); tt.clear(); java.util.Map<String, Path> pu = new java.util.HashMap<>();
        for (Curva q : k.lineas) raya(k, q, tl, pu); for (Taller.Lleno q : k.llenos) mancha(q); tt.addAll(k.textos);
        for (Taller.Puesto q : k.puestos) { Taller.Grupo g = q.g.movido(q.m); for (Curva r : g.rayas) raya(k, r, g.clase == Taller.BLOQUE ? tl : tf, pu); for (Taller.Lleno r : g.llenos) mancha(r); tt.addAll(g.textos); }
    }
    private void raya(Taller k, Curva q, Path a, java.util.Map<String, Path> pu) { double[] g = k.punteo(q); if (g != null) { StringBuilder s = new StringBuilder(); for (double w : g) s.append(w).append(','); Path z = pu.get(s.toString()); if (z == null) { pu.put(s.toString(), z = new Path()); tp.add(new Object[]{g, z}); } a = z; } double[] p = q.puntos(0.12); for (int i = 0; i + 1 < p.length; i += 2) { float x = (float) (p[i] - bx), y = (float) (p[i + 1] - by); if (i == 0) a.moveTo(x, y); else a.lineTo(x, y); } }
    private void mancha(Taller.Lleno q) { for (int i = 0; i + 1 < q.p.length; i += 2) { float x = (float) (q.p[i] - bx), y = (float) (q.p[i + 1] - by); if (i == 0) tm.moveTo(x, y); else tm.lineTo(x, y); } tm.close(); }

    private void taller(Canvas c, Taller k, double esc, double ox, double oy) {
        prepara(k); v[0] = (float) esc; v[1] = 0; v[2] = (float) (bx * esc + ox); v[3] = 0; v[4] = (float) -esc; v[5] = (float) (oy - by * esc); v[6] = 0; v[7] = 0; v[8] = 1; Matrix mm = new Matrix(); mm.setValues(v); p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(raya); t.rewind(); tf.transform(mm, t); c.drawPath(t, p); p.setStrokeWidth(fino); t.rewind(); tl.transform(mm, t); c.drawPath(t, p);
        for (Object[] o : tp) { double[] g = (double[]) o[0]; double s = 0; for (double w : g) s += w; if (s * esc > 3) { float[] f = new float[g.length]; for (int i = 0; i < f.length; i++) f[i] = (float) Math.max(0.6, g[i] * esc); p.setPathEffect(new android.graphics.DashPathEffect(f, 0)); } t.rewind(); ((Path) o[1]).transform(mm, t); c.drawPath(t, p); p.setPathEffect(null); }
        p.setStyle(Paint.Style.FILL); t.rewind(); tm.transform(mm, t); t.setFillType(Path.FillType.WINDING); c.drawPath(t, p); p.setTypeface(android.graphics.Typeface.SANS_SERIF);
        for (Taller.Texto q : tt) { float h = (float) (q.alto * esc), x = (float) (q.x * esc + ox), y = (float) (oy - q.y * esc); if (h < (papel ? 0.8 : 3)) continue; float w = h * q.t.length(); if (!papel && (x + w < 0 || y + w < 0 || x - w > c.getWidth() || y - w > c.getHeight())) continue;
            c.save(); c.translate(x, y); c.rotate((float) -Math.toDegrees(q.giro)); p.setTextSize(h * 1.38f); p.setTextScaleX((float) q.ancho); p.setTextAlign(q.al == 0 ? Paint.Align.LEFT : q.al == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT); c.drawText(q.t, 0, q.va == 0 ? 0 : q.va == 1 ? h / 2 : h, p); c.restore(); }
        p.setTextScaleX(1);
    }
}
