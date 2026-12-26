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
    /** Los tonos suaves de ChpWork, en los colores de AutoCAD. */
    private static final int[] ACI = {254, 91, 151, 51, 31, 11, 191, 33}; private int tono;

    private Escritor g(int k, String v) { s.append(k).append('\n').append(v).append('\n'); return this; }
    private boolean corto; private int dec = 6;
    private Escritor n(int k, double v) { if (corto) { String c = String.format(Locale.US, "%." + dec + "f", v); int z = c.length(); while (c.charAt(z - 1) == '0') z--; if (c.charAt(z - 1) == '.') z++; c = c.substring(0, z); return g(k, c.equals("-0.0") ? "0.0" : c); } String t = String.format(Locale.US, "%.6f", v); return g(k, t.equals("-0.000000") ? "0.000000" : t); }

    private void cabeza(double[] c) {
        g(0, "SECTION").g(2, "HEADER").g(9, "$ACADVER").g(1, "AC1009").g(9, "$INSUNITS").g(70, "4").g(9, "$MEASUREMENT").g(70, "1");
        g(9, "$EXTMIN").n(10, c[0]).n(20, c[1]).g(9, "$EXTMAX").n(10, c[2]).n(20, c[3]).g(0, "ENDSEC");
    }
    private void capas(Set<String> l) {
        g(0, "SECTION").g(2, "TABLES").g(0, "TABLE").g(2, "LTYPE").g(70, "1").g(0, "LTYPE").g(2, "CONTINUOUS").g(70, "0").g(3, "Solid line").g(72, "65").g(73, "0").n(40, 0).g(0, "ENDTAB");
        g(0, "TABLE").g(2, "LAYER").g(70, String.valueOf(l.size() + 1));
        g(0, "LAYER").g(2, "0").g(70, "0").g(62, "7").g(6, "CONTINUOUS");
        for (String c : l) g(0, "LAYER").g(2, c).g(70, c.equals("FONDO") ? "1" : "0").g(62, c.equals("GRIS") ? String.valueOf(ACI[tono]) : c.equals("FONDO") ? "8" : "7").g(6, "CONTINUOUS");
        g(0, "ENDTAB").g(0, "ENDSEC");
    }
    private void curva(Curva c, String capa, double dx, double dy) {
        if (!c.arco()) { g(0, "LINE").g(8, capa).n(10, c.x1 + dx).n(20, c.y1 + dy).n(11, c.x2 + dx).n(21, c.y2 + dy); return; }
        double a = Math.toDegrees(c.giro > 0 ? c.a0 : c.a0 + c.giro), b = Math.toDegrees(c.giro > 0 ? c.a0 + c.giro : c.a0);
        g(0, "ARC").g(8, capa).n(10, c.cx + dx).n(20, c.cy + dy).n(40, c.r).n(50, ((a % 360) + 360) % 360).n(51, ((b % 360) + 360) % 360);
    }

    /** Un solo perfil: únicamente su contorno, sin relleno ni rayitas, listo para extruir. */
    public static String pieza(Bloque b) { return pieza(b, -1); }

    /** v1.3 · color ≥ 0: el perfil va en sólido, con ese tono (el contorno sigue limpio para extruir). */
    public static String pieza(Bloque b, int color) {
        Escritor e = new Escritor(); e.tono = Math.max(0, Math.min(ACI.length - 1, color)); double[] c = b.caja(); List<Double> xs = new ArrayList<>(), ys = new ArrayList<>();
        for (Anillo a : b.anillos) for (Curva k : a.tramos) { xs.add(k.x1); xs.add(k.x2); ys.add(k.y1); ys.add(k.y2); }
        double dx = lejos(xs, c[0]), dy = lejos(ys, c[1]);
        e.g(999, "ChpDwgDxf").g(999, "CHPPIEZA|" + b.ref().replace('|', '/') + "|" + b.funcion.replace('|', '/') + "|" + b.tipo + (color >= 0 ? "|" + color : "")); e.cabeza(new double[]{0, 0, c[2] - c[0], c[3] - c[1]});
        Set<String> l = new HashSet<>(); boolean solido = color >= 0 && b.tipo == Bloque.PERFIL && b.cerrado(); if (solido) l.add("GRIS"); l.add(Bloque.CAPAS[b.tipo]); e.capas(l); e.g(0, "SECTION").g(2, "ENTITIES");
        if (solido) for (double[] t : trapecios(b)) e.g(0, "SOLID").g(8, "GRIS").n(10, t[0] + dx).n(20, t[1] + dy).n(11, t[2] + dx).n(21, t[1] + dy).n(12, t[3] + dx).n(22, t[4] + dy).n(13, t[5] + dx).n(23, t[4] + dy);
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
    public static String montaje(Montaje m) { return m.taller != null ? taller(m) : montaje(m, null); }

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
        for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL && p.color > 0) { e.tono = Math.min(p.color, ACI.length - 1); break; }
        e.g(999, "ChpDwgDxf"); if (e.tono > 0 && ex == null) e.g(999, "CHPCOLOR|" + e.tono); if (ex != null) { for (String n : ex.notas) e.g(999, n); capas.addAll(ex.capas); }
        for (Bloque b : m.bloques) {
            String q = limpio(b.nombre), x = q; for (int i = 2; !ya.add(x); i++) x = q + "_" + i; nom.put(b, x); capas.add(Bloque.CAPAS[b.tipo]);
            if (!b.marcas.isEmpty()) capas.add("ROSCAS"); if (b.cuerpo >= 0) capas.add("TORNILLOS_CUERPO"); capas.add(b.tipo == Bloque.PERFIL ? "GRIS" : "RAYITAS");
            e.g(999, "CHPDXF|" + x + "|" + b.nombre.replace('|', '/') + "|" + b.funcion.replace('|', '/') + "|" + b.tipo + "|" + (b.revisar ? 1 : 0) + "|" + f(b.largo) + "|" + f(b.grueso) + "|" + f(b.cabX) + "|" + f(b.cabY) + "|" + f(b.dirX) + "|" + f(b.dirY)); if (!b.duda.isEmpty()) e.g(999, "CHPDUDA|" + x + "|" + b.duda);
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

    // ---------------- v1.3: el plano de taller ----------------

    /** Con sus layers (solo los que se usan), sus tipos de línea, sus cotas y textos; los perfiles, cada uno un bloque con nombre. */
    static String taller(Montaje m) {
        Taller t = m.taller; Escritor e = new Escritor(); e.corto = true; Map<String, String> cap = new HashMap<>(), tip = new HashMap<>(); Set<String> yc = new HashSet<>(), yt = new HashSet<>(), yb = new HashSet<>();
        cap.put("0", "0"); yc.add("0"); java.util.function.Function<String, String> lay = n -> cap.computeIfAbsent(n, k -> { String q = limpio(k), x = q; for (int i = 2; !yc.add(x); i++) x = q + "_" + i; return x; }); for (String n : t.capas.keySet()) lay.apply(n);
        for (String n : t.tipos.keySet()) { String q = limpio(n), x = q; for (int i = 2; !yt.add(x); i++) x = q + "_" + i; tip.put(n, x); }
        e.g(999, "ChpDwgDxf").g(999, "CHPTALLER|1"); Map<Bloque, String> nom = new HashMap<>(); Map<Taller.Grupo, String> ng = new java.util.LinkedHashMap<>();
        for (Bloque b : m.bloques) { String q = limpio(b.nombre), x = q; for (int i = 2; !yb.add(x); i++) x = q + "_" + i; nom.put(b, x); e.g(999, "CHPDXF|" + x + "|" + b.nombre.replace('|', '/') + "|" + b.funcion.replace('|', '/') + "|" + b.tipo + "|0|0|0|0|0|0|0"); if (!b.duda.isEmpty()) e.g(999, "CHPDUDA|" + x + "|" + b.duda); }
        for (Taller.Puesto p : t.puestos) if (!ng.containsKey(p.g)) { String q = limpio(p.g.clase == Taller.COTA ? "COTA_1" : p.g.clase == Taller.ACHURADO ? "ACHURADO_1" : p.g.nombre), x = q; for (int i = 2; !yb.add(x); i++) x = q.replaceAll("_1$", "") + "_" + i; ng.put(p.g, x); e.g(999, "CHPGRUPO|" + x + "|" + p.g.clase + "|" + p.g.nombre.replace('|', '/')); }
        double[] c = m.caja(); e.g(0, "SECTION").g(2, "HEADER").g(9, "$ACADVER").g(1, "AC1009").g(9, "$DWGCODEPAGE").g(3, "ANSI_1252"); if (t.unidades > 0) e.g(9, "$INSUNITS").g(70, String.valueOf(t.unidades)); e.g(9, "$LTSCALE").n(40, t.escalaTipos).g(9, "$EXTMIN").n(10, c[0]).n(20, c[1]).g(9, "$EXTMAX").n(10, c[2]).n(20, c[3]).g(0, "ENDSEC");
        e.g(0, "SECTION").g(2, "TABLES").g(0, "TABLE").g(2, "LTYPE").g(70, String.valueOf(tip.size() + 1)).g(0, "LTYPE").g(2, "CONTINUOUS").g(70, "0").g(3, "Solid line").g(72, "65").g(73, "0").n(40, 0);
        for (Map.Entry<String, String> k : tip.entrySet()) { double[] q = t.tipos.get(k.getKey()); double s = 0; for (double v : q) s += Math.abs(v); e.g(0, "LTYPE").g(2, k.getValue()).g(70, "0").g(3, k.getValue()).g(72, "65").g(73, String.valueOf(q.length)).n(40, s); for (double v : q) e.n(49, v); }
        e.g(0, "ENDTAB").g(0, "TABLE").g(2, "LAYER").g(70, String.valueOf(cap.size() + 1)); Taller.Capa cero = t.capas.get("0");
        for (Map.Entry<String, String> k : cap.entrySet()) { Taller.Capa q = k.getKey().equals("0") ? cero : t.capas.get(k.getKey()); String l = q == null || q.lt == null ? null : tip.get(q.lt.toUpperCase(Locale.ROOT)); e.g(0, "LAYER").g(2, k.getValue()).g(70, "0").g(62, String.valueOf(q == null ? 7 : q.color)).g(6, l == null ? "CONTINUOUS" : l); }
        if (!yc.contains("ROSCAS")) e.g(0, "LAYER").g(2, "ROSCAS").g(70, "0").g(62, "7").g(6, "CONTINUOUS");
        e.g(0, "ENDTAB").g(0, "ENDSEC").g(0, "SECTION").g(2, "BLOCKS");
        for (Bloque b : m.bloques) { String n = nom.get(b); e.g(0, "BLOCK").g(8, "0").g(2, n).g(70, "0").n(10, 0).n(20, 0).g(3, n); for (Anillo a : b.anillos) for (Curva k : a.tramos) e.curva(k, lay.apply(b.capa == null ? k.capa : b.capa), 0, 0); for (Curva k : b.marcas) e.curva(k, "ROSCAS", 0, 0); e.g(0, "ENDBLK").g(8, "0"); }
        for (Map.Entry<Taller.Grupo, String> k : ng.entrySet()) { Taller.Grupo g = k.getKey(); e.g(0, "BLOCK").g(8, "0").g(2, k.getValue()).g(70, "0").n(10, 0).n(20, 0).g(3, k.getValue()); e.dec = g.clase == Taller.ACHURADO ? 3 : 6; e.cosas(g.rayas, g.textos, g.llenos, lay, tip); e.dec = 6; e.g(0, "ENDBLK").g(8, "0"); }
        e.g(0, "ENDSEC").g(0, "SECTION").g(2, "ENTITIES"); e.cosas(t.lineas, t.textos, t.llenos, lay, tip);
        for (Taller.Puesto p : t.puestos) e.insert(ng.get(p.g), lay.apply(p.capa), p.m);
        for (Pieza p : m.piezas) e.insert(nom.get(p.b), lay.apply(p.b.capa == null ? "0" : p.b.capa), p.m);
        return e.g(0, "ENDSEC").g(0, "EOF").s.toString();
    }
    private void insert(String n, String capa, double[] m) { double sx = Math.hypot(m[0], m[1]), det = m[0] * m[3] - m[1] * m[2], sy = sx == 0 ? 1 : det / sx; g(0, "INSERT").g(8, capa).g(2, n).n(10, m[4]).n(20, m[5]); if (Math.abs(sx - 1) > 1e-9 || Math.abs(sy - 1) > 1e-9) n(41, sx).n(42, sy); double a = Math.toDegrees(Math.atan2(m[1], m[0])); if (Math.abs(a) > 1e-9) n(50, a); }
    private void cosas(List<Curva> l, List<Taller.Texto> tx, List<Taller.Lleno> ll, java.util.function.Function<String, String> lay, Map<String, String> tip) {
        for (int i = 0; i < l.size(); ) {
            Curva c = l.get(i); int j = i + 1; if (c.poli != 0 && !c.vuelta()) while (j < l.size() && l.get(j).poli == c.poli && l.get(j).capa.equals(c.capa) && Math.hypot(l.get(j).x1 - l.get(j - 1).x2, l.get(j).y1 - l.get(j - 1).y2) < 1e-4) j++;
            String capa = lay.apply(c.capa), lt = c.lt == null ? null : c.lt.equalsIgnoreCase("CONTINUOUS") ? "CONTINUOUS" : tip.get(c.lt.toUpperCase(Locale.ROOT));
            if (j - i < 2) { if (c.vuelta()) g(0, "CIRCLE").g(8, capa).n(10, c.cx).n(20, c.cy).n(40, c.r); else curva(c, capa, 0, 0); if (lt != null) g(6, lt); i = j; continue; }
            Curva z = l.get(j - 1); boolean cierra = Math.hypot(z.x2 - c.x1, z.y2 - c.y1) < 1e-4; g(0, "POLYLINE").g(8, capa); if (lt != null) g(6, lt); g(66, "1").n(10, 0).n(20, 0).g(70, cierra ? "1" : "0");
            for (int k = i; k < j; k++) { Curva q = l.get(k); g(0, "VERTEX").g(8, capa).n(10, q.x1).n(20, q.y1); if (q.arco()) n(42, Math.tan(q.giro / 4)); } if (!cierra) g(0, "VERTEX").g(8, capa).n(10, z.x2).n(20, z.y2); g(0, "SEQEND").g(8, capa); i = j;
        }
        for (Taller.Lleno q : ll) { double[] p = q.p; int n = p.length / 2; for (int i = 1; i + 1 < n; i += 2) { int d = Math.min(i + 2, n - 1); g(0, "SOLID").g(8, lay.apply(q.capa)).n(10, p[0]).n(20, p[1]).n(11, p[2 * i]).n(21, p[2 * i + 1]).n(12, p[2 * d]).n(22, p[2 * d + 1]).n(13, p[2 * i + 2]).n(23, p[2 * i + 3]); } }
        for (Taller.Texto t : tx) { g(0, "TEXT").g(8, lay.apply(t.capa)).n(10, t.x).n(20, t.y).n(40, t.alto).g(1, codigo(t.t)); if (Math.abs(t.giro) > 1e-9) n(50, Math.toDegrees(t.giro)); if (Math.abs(t.ancho - 1) > 1e-3) n(41, t.ancho); if (t.al != 0 || t.va != 0) { g(72, String.valueOf(t.al)).n(11, t.x).n(21, t.y).g(73, String.valueOf(t.va + (t.va > 0 ? 1 : 0))); } }
    }
    /** Tildes, eñes y signos escritos como los entiende cualquier AutoCAD. */
    static String codigo(String t) { StringBuilder b = new StringBuilder(); for (char c : t.toCharArray()) if (c == 'Ø' || c == '⌀') b.append("%%c"); else if (c == '°') b.append("%%d"); else if (c == '±') b.append("%%p"); else if (c < 127) b.append(c); else b.append(String.format("\\U+%04X", (int) c)); return b.toString(); }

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
