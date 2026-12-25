package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Escribe DXF (AutoCAD R12, el que abre cualquier programa). Medidas en milímetros, contornos negros. */
public final class Escritor {
    private final StringBuilder s = new StringBuilder(1 << 16);
    private Escritor() { }

    private Escritor g(int k, String v) { s.append(k).append('\n').append(v).append('\n'); return this; }
    private Escritor n(int k, double v) { String t = String.format(Locale.US, "%.6f", v); return g(k, t.equals("-0.000000") ? "0.000000" : t); }

    private void cabeza(double[] c) {
        g(0, "SECTION").g(2, "HEADER").g(9, "$ACADVER").g(1, "AC1009").g(9, "$INSUNITS").g(70, "4").g(9, "$MEASUREMENT").g(70, "1");
        g(9, "$EXTMIN").n(10, c[0]).n(20, c[1]).g(9, "$EXTMAX").n(10, c[2]).n(20, c[3]).g(0, "ENDSEC");
    }
    private void capas(Set<String> l) {
        g(0, "SECTION").g(2, "TABLES").g(0, "TABLE").g(2, "LTYPE").g(70, "1").g(0, "LTYPE").g(2, "CONTINUOUS").g(70, "0").g(3, "Solid line").g(72, "65").g(73, "0").n(40, 0).g(0, "ENDTAB");
        g(0, "TABLE").g(2, "LAYER").g(70, String.valueOf(l.size() + 1));
        g(0, "LAYER").g(2, "0").g(70, "0").g(62, "7").g(6, "CONTINUOUS");
        for (String c : l) g(0, "LAYER").g(2, c).g(70, c.equals("FONDO") ? "1" : "0").g(62, c.equals("GRIS") ? "254" : c.equals("FONDO") ? "8" : "7").g(6, "CONTINUOUS");
        g(0, "ENDTAB").g(0, "ENDSEC");
    }
    private void curva(Curva c, String capa, double dx, double dy) {
        if (!c.arco()) { g(0, "LINE").g(8, capa).n(10, c.x1 + dx).n(20, c.y1 + dy).n(11, c.x2 + dx).n(21, c.y2 + dy); return; }
        double a = Math.toDegrees(c.giro > 0 ? c.a0 : c.a0 + c.giro), b = Math.toDegrees(c.giro > 0 ? c.a0 + c.giro : c.a0);
        g(0, "ARC").g(8, capa).n(10, c.cx + dx).n(20, c.cy + dy).n(40, c.r).n(50, ((a % 360) + 360) % 360).n(51, ((b % 360) + 360) % 360);
    }

    /** Un solo perfil: únicamente su contorno, sin relleno ni rayitas, listo para extruir. */
    public static String pieza(Bloque b) {
        Escritor e = new Escritor(); double[] c = b.caja(); List<Double> xs = new ArrayList<>(), ys = new ArrayList<>();
        for (Anillo a : b.anillos) for (Curva k : a.tramos) { xs.add(k.x1); xs.add(k.x2); ys.add(k.y1); ys.add(k.y2); }
        double dx = lejos(xs, c[0]), dy = lejos(ys, c[1]);
        e.g(999, "ChpDwgDxf").g(999, "CHPPIEZA|" + b.ref().replace('|', '/') + "|" + b.funcion.replace('|', '/') + "|" + b.tipo); e.cabeza(new double[]{0, 0, c[2] - c[0], c[3] - c[1]});
        Set<String> l = new HashSet<>(); l.add(Bloque.CAPAS[b.tipo]); e.capas(l); e.g(0, "SECTION").g(2, "ENTITIES");
        for (Anillo a : b.anillos) for (Curva k : a.tramos) e.curva(k, Bloque.CAPAS[b.tipo], dx, dy);
        return e.g(0, "ENDSEC").g(0, "EOF").s.toString();
    }

    /** Corrimiento (máximo una centésima) para que ninguna punta caiga en la raya del redondeo de ChpWork. */
    private static double lejos(List<Double> v, double min) {
        double mejor = -1, r = -min;
        for (int i = 0; i < 20; i++) { double d = -min + i * 0.0005, m = 1; for (double q : v) { double t = (q + d) * 100; m = Math.min(m, Math.abs(t - Math.floor(t) - 0.5)); } m = Math.round(m * 1000) / 1000.0; if (m > mejor) { mejor = m; r = d; } }
        return r;
    }

    /** El montaje completo: cada pieza es un bloque con su nombre, puesta en su lugar. El fondo va en una capa congelada (no se ve). */
    public static String montaje(Montaje m) { return montaje(m, null); }

    /** Lo que el Plano le agrega al montaje: comentarios, bloques de cotas, líneas propias y sus capas. */
    public static final class Extra {
        public final List<String> notas = new ArrayList<>(), capas = new ArrayList<>(); final Escritor bloques = new Escritor(), cosas = new Escritor(); private Escritor en = cosas;
        public void curva(Curva c, String capa) { en.curva(c, capa, 0, 0); }
        public void texto(String t, double x, double y, double alto, double grados, String capa, boolean centro) {
            en.g(0, "TEXT").g(8, capa).n(10, x).n(20, y).n(40, alto).g(1, Lector.sinTildes(t).replace("Ø", "%%c").replace("°", "%%d")).n(50, grados); if (centro) en.g(72, "1").n(11, x).n(21, y).g(73, "2");
        }
        public void bloque(String n) { bloques.g(0, "BLOCK").g(8, "0").g(2, n).g(70, "0").n(10, 0).n(20, 0).g(3, n); en = bloques; }
        public void finBloque(String n, String capa) { bloques.g(0, "ENDBLK").g(8, "0"); en = cosas; cosas.g(0, "INSERT").g(8, capa).g(2, n).n(10, 0).n(20, 0); }
    }

    public static String montaje(Montaje m, Extra ex) {
        Escritor e = new Escritor(); Map<Bloque, String> nom = new HashMap<>(); Set<String> ya = new HashSet<>(), capas = new java.util.LinkedHashSet<>();
        e.g(999, "ChpDwgDxf"); if (ex != null) { for (String n : ex.notas) e.g(999, n); capas.addAll(ex.capas); }
        for (Bloque b : m.bloques) {
            String q = limpio(b.nombre), x = q; for (int i = 2; !ya.add(x); i++) x = q + "_" + i; nom.put(b, x); capas.add(Bloque.CAPAS[b.tipo]);
            if (!b.marcas.isEmpty()) capas.add("ROSCAS"); if (b.cuerpo >= 0) capas.add("TORNILLOS_CUERPO"); capas.add(b.tipo == Bloque.PERFIL ? "GRIS" : "RAYITAS");
            e.g(999, "CHPDXF|" + x + "|" + b.nombre.replace('|', '/') + "|" + b.funcion.replace('|', '/') + "|" + b.tipo + "|" + (b.revisar ? 1 : 0) + "|" + f(b.largo) + "|" + f(b.grueso) + "|" + f(b.cabX) + "|" + f(b.cabY) + "|" + f(b.dirX) + "|" + f(b.dirY));
        }
        if (!m.fondo.isEmpty()) capas.add("FONDO");
        e.cabeza(m.caja()); e.capas(capas); e.g(0, "SECTION").g(2, "BLOCKS");
        for (Bloque b : m.bloques) {
            String c = Bloque.CAPAS[b.tipo]; e.g(0, "BLOCK").g(8, "0").g(2, nom.get(b)).g(70, "0").n(10, 0).n(20, 0).g(3, nom.get(b));
            if (b.tipo == Bloque.PERFIL && b.cerrado()) for (double[] t : trapecios(b)) e.g(0, "SOLID").g(8, "GRIS").n(10, t[0]).n(20, t[1]).n(11, t[2]).n(21, t[1]).n(12, t[3]).n(22, t[4]).n(13, t[5]).n(23, t[4]);
            for (double[] r : b.achurado()) { if (r.length == 4 && r[0] == r[2] && r[1] == r[3]) { e.g(0, "POINT").g(8, "RAYITAS").n(10, r[0]).n(20, r[1]); continue; } for (int i = 0; i + 3 < r.length; i += 2) e.g(0, "LINE").g(8, "RAYITAS").n(10, r[i]).n(20, r[i + 1]).n(11, r[i + 2]).n(21, r[i + 3]); }
            for (int i = 0; i < b.anillos.size(); i++) for (Curva k : b.anillos.get(i).tramos) e.curva(k, i == b.cuerpo ? "TORNILLOS_CUERPO" : c, 0, 0);
            for (Curva k : b.marcas) e.curva(k, "ROSCAS", 0, 0);
            e.g(0, "ENDBLK").g(8, "0");
        }
        if (ex != null) e.s.append(ex.bloques.s);
        e.g(0, "ENDSEC").g(0, "SECTION").g(2, "ENTITIES");
        if (ex != null) e.s.append(ex.cosas.s);
        for (Curva k : m.fondo) e.curva(k, "FONDO", 0, 0);
        for (Pieza p : m.piezas) {
            double sx = Math.hypot(p.m[0], p.m[1]), det = p.m[0] * p.m[3] - p.m[1] * p.m[2], sy = det / sx;   // el espejo va en la Y
            e.g(0, "INSERT").g(8, Bloque.CAPAS[p.b.tipo]).g(2, nom.get(p.b)).n(10, p.m[4]).n(20, p.m[5]).n(41, sx).n(42, sy).n(50, Math.toDegrees(Math.atan2(p.m[1], p.m[0])));
        }
        return e.g(0, "ENDSEC").g(0, "EOF").s.toString();
    }

    private static String f(double v) { return String.format(Locale.US, "%.5f", v); }
    static String limpio(String n) { String q = Lector.sinTildes(n).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]+", "_").replaceAll("_+$", ""); if (q.isEmpty()) q = "PIEZA"; return q.length() > 28 ? q.substring(0, 28) : q; }

    /** El relleno gris partido en trapecios {xi, y0, xd, xi', y1, xd'}: así se ve también en AutoCAD. */
    static List<double[]> trapecios(Bloque b) {
        List<double[]> l = new ArrayList<>(), o = new ArrayList<>(); java.util.TreeSet<Double> ys = new java.util.TreeSet<>();
        for (Anillo a : b.anillos) { List<double[]> v = new ArrayList<>(); for (Curva c : a.tramos) { double[] p = c.puntos(0.4); for (int i = 0; i + 3 < p.length; i += 2) v.add(new double[]{r(p[i]), r(p[i + 1]), r(p[i + 2]), r(p[i + 3])}); }
            for (double[] q : v) { ys.add(q[1]); ys.add(q[3]); if (q[1] != q[3]) l.add(q[1] < q[3] ? q : new double[]{q[2], q[3], q[0], q[1]}); } }
        Map<Long, double[]> abiertos = new HashMap<>(); Double y0 = null;
        for (Double y : ys) {
            if (y0 != null) {
                double ym = (y0 + y) / 2; List<double[]> cr = new ArrayList<>();
                for (int i = 0; i < l.size(); i++) { double[] q = l.get(i); if (q[1] < ym && q[3] > ym) cr.add(new double[]{en(q, ym), i}); }
                cr.sort((a, c) -> Double.compare(a[0], c[0])); Map<Long, double[]> sig = new HashMap<>();
                for (int i = 0; i + 1 < cr.size(); i += 2) { int a = (int) cr.get(i)[1], c = (int) cr.get(i + 1)[1]; long k = a * 100000L + c; double[] t = abiertos.remove(k);
                    if (t == null) { t = new double[]{en(l.get(a), y0), y0, en(l.get(c), y0), 0, 0, 0}; o.add(t); }
                    t[3] = en(l.get(a), y); t[4] = y; t[5] = en(l.get(c), y); sig.put(k, t); }
                abiertos = sig;
            }
            y0 = y;
        }
        return o;
    }
    private static double r(double v) { return Math.round(v * 1000) / 1000.0; }
    private static double en(double[] q, double y) { return q[0] + (q[2] - q[0]) * (y - q[1]) / (q[3] - q[1]); }
}
