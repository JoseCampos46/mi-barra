package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * v1.3 · El plano de taller: pasa con sus cotas, textos, achurados, marco y rótulo, pero sin basura
 * (solo los layers prendidos y solo lo que de verdad está en el dibujo). Los perfiles cerrados quedan como piezas del montaje.
 */
public final class Taller {
    public static final int COTA = 0, ACHURADO = 1, BLOQUE = 2;

    public static final class Capa { public String nombre = "0", lt; public int color = 7; }

    public static final class Texto {
        public double x, y, alto = 2.5, giro, ancho = 1; public int al, va; public String t = "", capa = "0";   // al: 0 izquierda 1 centro 2 derecha · va: 0 base 1 mitad 2 arriba
        Texto mover(double[] m) {
            Texto n = new Texto(); n.x = M.x(m, x, y); n.y = M.y(m, x, y); double c = Math.cos(giro), s = Math.sin(giro), ux = m[0] * c + m[2] * s, uy = m[1] * c + m[3] * s, k = Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2]));
            n.alto = alto * k; n.ancho = k > 0 ? ancho * Math.hypot(ux, uy) / k : ancho; n.giro = Math.atan2(uy, ux); n.al = al; n.va = va; n.t = t; n.capa = capa; if (m[0] * m[3] - m[1] * m[2] < 0 && Math.cos(n.giro) < -1e-6) { n.giro += Math.PI; n.al = 2 - al; } return n;
        }
        /** Las cuatro esquinas, más o menos. */
        void meter(double[] c) { double w = alto * ancho * 0.85 * Math.max(1, t.length()), x0 = al == 0 ? 0 : al == 1 ? -w / 2 : -w, y0 = va == 0 ? 0 : va == 1 ? -alto / 2 : -alto, co = Math.cos(giro), s = Math.sin(giro); for (int i = 0; i < 4; i++) { double u = x0 + (i % 2) * w, v = y0 + (i / 2) * alto; Anillo.meter(c, x + u * co - v * s, y + u * s + v * co); } }
    }

    /** Una mancha llena: {x1,y1,x2,y2,…} en orden. */
    public static final class Lleno { public double[] p; public String capa = "0"; Lleno(double... p) { this.p = p; } Lleno mover(double[] m) { double[] q = new double[p.length]; for (int i = 0; i < q.length; i += 2) { q[i] = M.x(m, p[i], p[i + 1]); q[i + 1] = M.y(m, p[i], p[i + 1]); } Lleno l = new Lleno(q); l.capa = capa; return l; } }

    /** Cosas que van juntas: una cota, un achurado o un bloque del plano. */
    public static final class Grupo {
        public String nombre = ""; public int clase = BLOQUE;
        public final List<Curva> rayas = new ArrayList<>(); public final List<Texto> textos = new ArrayList<>(); public final List<Lleno> llenos = new ArrayList<>();
        private double[] caja;
        public boolean vacio() { return rayas.isEmpty() && textos.isEmpty() && llenos.isEmpty(); }
        public double[] caja() { if (caja == null) { caja = new double[]{1e30, 1e30, -1e30, -1e30}; meter(caja, rayas, textos, llenos); } return caja; }
        public Grupo movido(double[] m) { Grupo g = new Grupo(); g.nombre = nombre; g.clase = clase; for (Curva c : rayas) g.rayas.addAll(c.mover(m)); for (Texto t : textos) g.textos.add(t.mover(m)); for (Lleno l : llenos) g.llenos.add(l.mover(m)); return g; }
        void sumar(Grupo o, double[] m) { Grupo g = o.movido(m); rayas.addAll(g.rayas); textos.addAll(g.textos); llenos.addAll(g.llenos); }
    }
    public static final class Puesto { public Grupo g; public double[] m; public String capa = "0"; public Puesto(Grupo g, double[] m) { this.g = g; this.m = m; } }

    static void meter(double[] c, List<Curva> r, List<Texto> t, List<Lleno> l) {
        for (Curva k : r) { double[] p = k.puntos(0.3); for (int i = 0; i < p.length; i += 2) Anillo.meter(c, p[i], p[i + 1]); } for (Texto k : t) k.meter(c); for (Lleno k : l) for (int i = 0; i < k.p.length; i += 2) Anillo.meter(c, k.p[i], k.p[i + 1]);
    }

    public final Map<String, Capa> capas = new LinkedHashMap<>();
    public final Map<String, double[]> tipos = new LinkedHashMap<>(); public double escalaTipos = 1; public int unidades;
    public final List<Curva> lineas = new ArrayList<>(); public final List<Texto> textos = new ArrayList<>(); public final List<Lleno> llenos = new ArrayList<>(); public final List<Puesto> puestos = new ArrayList<>();
    public int layersQuitados, bloquesQuitados, repetidas;

    public double[] caja() { double[] c = {1e30, 1e30, -1e30, -1e30}; meter(c, lineas, textos, llenos); for (Puesto p : puestos) { double[] b = p.g.caja(); if (b[0] > b[2]) continue; for (int i = 0; i < 4; i++) { double x = b[i % 2 * 2], y = b[1 + i / 2 * 2]; Anillo.meter(c, M.x(p.m, x, y), M.y(p.m, x, y)); } } return c; }
    public boolean vacio() { return lineas.isEmpty() && textos.isEmpty() && llenos.isEmpty() && puestos.isEmpty(); }

    // ---------------- armarlo desde el DXF ----------------

    private Plano p; private Lector l; private Montaje m; private boolean propio; private final Map<String, Grupo> hechos = new HashMap<>(); private final Map<String, Integer> nose = new LinkedHashMap<>(); private final Map<String, String[]> notas = new HashMap<>();
    private final Set<String> usados = new HashSet<>();

    static void armar(Plano p, Lector l, Montaje m, boolean propio) {
        Taller t = new Taller(); t.p = p; t.l = l; t.m = m; t.propio = propio; m.taller = t; t.escalaTipos = p.escalaTipos; t.unidades = p.unidades; t.tipos.putAll(p.tipos);
        for (String n : p.notas) if (n.startsWith("CHPGRUPO|")) { String[] q = n.split("\\|", -1); if (q.length >= 4) t.notas.put(q[1], q); }
        for (Plano.Ent e : p.ents) t.poner(e, M.nada(), null, 0);
        for (Plano.Ent e : p.atributos) if ((e.band & 1) == 0 && t.ve(e, null)) t.texto(e, M.nada(), null, t.textos);
        if (!propio) { t.repetidas(); t.cerrados(); t.contarBasura(); }
        for (Curva c : t.lineas) t.usar(c); for (Texto x : t.textos) t.usar(x.capa); for (Lleno x : t.llenos) t.usar(x.capa); for (Puesto q : t.puestos) { t.usar(q.capa); for (Curva c : q.g.rayas) t.usar(c); for (Texto x : q.g.textos) t.usar(x.capa); for (Lleno x : q.g.llenos) t.usar(x.capa); } for (Bloque b : t.deMontaje()) { t.usar(b.capa == null ? Bloque.CAPAS[b.tipo] : b.capa); for (Curva c : b.marcas) t.usar(c); for (Anillo a : b.anillos) for (Curva c : a.tramos) t.usar(c); }
        t.tipos.keySet().retainAll(t.usados);
        if (!t.nose.isEmpty()) { StringBuilder s = new StringBuilder("No pudo pasar: "); int i = 0; for (Map.Entry<String, Integer> e : t.nose.entrySet()) s.append(i++ > 0 ? ", " : "").append(e.getValue()).append(' ').append(e.getKey()); m.avisos.add(s.toString()); }
        if (!propio && p.enPapel > 3) m.avisos.add("Trae además una hoja de presentación (layout) con " + p.enPapel + " cosas: pasó lo del modelo");
        t.p = null; t.l = null;
    }
    private Set<Bloque> deMontaje() { Set<Bloque> s = new java.util.LinkedHashSet<>(); for (Pieza q : m.piezas) s.add(q.b); return s; }

    private void usar(Curva c) { usar(c.capa); String t = c.lt != null ? c.lt : capas.get(c.capa).lt; if (t != null) usados.add(t.toUpperCase(Locale.ROOT)); }
    private void usar(String n) { if (capas.containsKey(n)) return; Capa c = new Capa(); c.nombre = n; Plano.Capa o = p.capa(n); if (o != null) { c.color = o.color == 0 || o.color > 255 ? 7 : o.color; c.lt = continua(o.lt) ? null : o.lt; } capas.put(n, c); }
    static boolean continua(String t) { return t == null || t.isEmpty() || t.equalsIgnoreCase("CONTINUOUS") || t.equalsIgnoreCase("BYLAYER") || t.equalsIgnoreCase("BYBLOCK"); }
    /** Cómo va punteada una línea: rayas y huecos en unidades del plano, o null. */
    public double[] punteo(Curva c) { Capa k = capas.get(c.capa); String t = c.lt != null ? c.lt : k == null ? null : k.lt; double[] q = t == null ? null : tipos.get(t.toUpperCase(Locale.ROOT)); if (q == null || q.length < 2) return null; double[] r = new double[q.length % 2 == 0 ? q.length : q.length + 1]; for (int i = 0; i < q.length; i++) r[i] = Math.max(Math.abs(q[i]), 0.02) * escalaTipos; if (q.length % 2 != 0) r[q.length] = 0.02 * escalaTipos; return r; }

    /** La capa 0 dentro de un bloque es la capa donde está puesto el bloque. */
    private static String capa(String c, String dentroDe) { return dentroDe != null && c.equals("0") ? dentroDe : c; }
    private boolean ve(Plano.Ent e, String dentroDe) { return !e.invisible && p.seVe(capa(e.capa, dentroDe)); }

    private static final Set<String> NADA = new HashSet<>(java.util.Arrays.asList("POINT", "WIPEOUT", "VIEWPORT", "ATTDEF", "ATTRIB", "SEQEND", "VERTEX", "OLE2FRAME", "OLEFRAME", "IMAGE", "LIGHT", "SUN", "TOLERANCE", "RAY", "XLINE", "ACAD_PROXY_ENTITY", "SHAPE"));

    private void poner(Plano.Ent e, double[] mat, String en, int hondo) {
        if (hondo > 8 || (!e.tipo.equals("INSERT") && !ve(e, en))) return; String cp = capa(e.capa, en);
        switch (e.tipo) {
            case "INSERT": insertar(e, mat, en, hondo); return;
            case "HATCH": { Grupo g = achurado(e); if (g != null) { for (Curva c : g.rayas) c.capa = cp; for (Lleno c : g.llenos) c.capa = cp; puesto(g, mat, cp); } return; }
            case "DIMENSION": case "LARGE_RADIAL_DIMENSION": case "ARC_DIMENSION": { Grupo g = cota(e, cp); if (g != null && !g.vacio()) puesto(g, mat, cp); return; }
            case "LEADER": { Grupo g = flecha(e, cp); if (g != null) puesto(g, mat, cp); return; }
            case "TEXT": case "MTEXT": texto(e, mat, en, textos); return;
            case "SOLID": case "TRACE": case "3DFACE": { Lleno q = solido(e); q.capa = cp; if (e.tipo.equals("3DFACE")) { for (int i = 0; i < q.p.length; i += 2) { int j = (i + 2) % q.p.length; Curva c = Curva.recta(q.p[i], q.p[i + 1], q.p[j], q.p[j + 1]); c.capa = cp; if (c.largo() > 1e-6) lineas.addAll(c.mover(mat)); } } else llenos.add(q.mover(mat)); return; }
            default: break;
        }
        List<Curva> r = rayas(e, cp); if (!r.isEmpty()) { for (Curva c : r) lineas.addAll(c.mover(mat)); return; }
        if (!e.nom.isEmpty() && e.nom.startsWith("*") && p.bloques.containsKey(e.nom)) { Grupo g = grupo(p.bloques.get(e.nom), cp, 0); if (g != null) { double[] t = M.por(mat, new double[]{1, 0, 0, 1, e.x, e.y}); puesto(g, t, cp); } return; }
        if (!NADA.contains(e.tipo) && !esGeo(e.tipo)) nose.merge(e.tipo.equals("REGION") ? "regiones" : e.tipo.equals("3DSOLID") || e.tipo.equals("BODY") || e.tipo.equals("SURFACE") ? "sólidos 3D" : e.tipo.equals("MULTILEADER") || e.tipo.equals("MLEADER") ? "flechas con texto (multileader)" : e.tipo.equals("MLINE") ? "multilíneas" : e.tipo.toLowerCase(Locale.ROOT), 1, Integer::sum);
    }
    private static boolean esGeo(String t) { return t.equals("LINE") || t.equals("CIRCLE") || t.equals("ARC") || t.endsWith("POLYLINE") || t.equals("ELLIPSE") || t.equals("SPLINE"); }

    private List<Curva> rayas(Plano.Ent e, String cp) {
        List<Curva> r;
        if (e.tipo.equals("CIRCLE")) { r = new ArrayList<>(); if (e.r > 0) { Curva c = Curva.arco((e.ext < 0 ? -1 : 1) * e.x, e.y, e.r, 0, 2 * Math.PI); c.lt = e.lt; r.add(c); } } else r = Plano.tramos(e);
        for (Curva c : r) { c.capa = cp; if (continua(c.lt)) c.lt = c.lt != null && c.lt.equalsIgnoreCase("CONTINUOUS") && p.capa(cp) != null && !continua(p.capa(cp).lt) ? "CONTINUOUS" : null; }
        return r;
    }
    private void puesto(Grupo g, double[] mat, String cp) { if (g.vacio()) return; Puesto q = new Puesto(g, mat); q.capa = cp; puestos.add(q); }

    private static Lleno solido(Plano.Ent e) {
        boolean tres = e.x3 == e.x4 && e.y3 == e.y4; double s = e.ext < 0 ? -1 : 1; if (e.tipo.equals("3DFACE")) return tres ? new Lleno(e.x, e.y, e.x2, e.y2, e.x3, e.y3) : new Lleno(e.x, e.y, e.x2, e.y2, e.x3, e.y3, e.x4, e.y4);
        return tres ? new Lleno(s * e.x, e.y, s * e.x2, e.y2, s * e.x3, e.y3) : new Lleno(s * e.x, e.y, s * e.x2, e.y2, s * e.x4, e.y4, s * e.x3, e.y3);
    }

    // ---------------- textos ----------------

    private void texto(Plano.Ent e, double[] mat, String en, List<Texto> o) {
        String s = Plano.limpio(e.txt); if (s.isEmpty()) return; String cp = capa(e.capa, en); double alto = e.r > 0 ? e.r : 2.5;
        if (!e.tipo.equals("MTEXT")) {
            Texto t = new Texto(); boolean al = e.con11 && (e.h72 != 0 || (e.tipo.equals("TEXT") ? e.h73 : e.h74) != 0) && e.h72 != 3 && e.h72 != 5 && (e.x2 != 0 || e.y2 != 0); double k = e.ext < 0 ? -1 : 1; t.x = k * (al ? e.x2 : e.x); t.y = al ? e.y2 : e.y; t.alto = alto; t.ancho = e.sx > 0.05 && e.sx < 20 ? e.sx : 1; t.giro = Math.toRadians(e.a1); t.t = s.replace('\n', ' '); t.capa = cp;
            if (al) { t.al = e.h72 == 1 || e.h72 == 4 ? 1 : e.h72 == 2 ? 2 : 0; int v = e.tipo.equals("TEXT") ? e.h73 : e.h74; t.va = e.h72 == 4 ? 1 : v == 2 ? 1 : v == 3 ? 2 : 0; } o.add(t.mover(mat)); return;
        }
        double g = e.con11 && (e.x2 != 0 || e.y2 != 0) ? Math.atan2(e.y2, e.x2) : Math.toRadians(e.a1), w = e.pesos.isEmpty() ? 0 : e.pesos.get(0); int at = Math.max(1, Math.min(9, e.fil)), al = (at - 1) % 3, v = (at - 1) / 3; List<String> r = new ArrayList<>();
        for (String q : s.split("\n", -1)) { q = q.trim(); int cabe = w > 0 ? Math.max(1, (int) (w * 1.12 / (alto * 0.8))) : 0; while (cabe > 0 && q.length() > cabe && q.indexOf(' ') > 0) { int i = q.lastIndexOf(' ', cabe); if (i <= 0) i = q.indexOf(' '); r.add(q.substring(0, i).trim()); q = q.substring(i + 1).trim(); } r.add(q); }
        while (!r.isEmpty() && r.get(r.size() - 1).isEmpty()) r.remove(r.size() - 1); double paso = alto * 1.667, todo = alto + (r.size() - 1) * paso, y0 = v == 0 ? 0 : v == 1 ? todo / 2 : todo;   // y0 = arriba del primer renglón
        for (int i = 0; i < r.size(); i++) { if (r.get(i).isEmpty()) continue; Texto t = new Texto(); double d = y0 - alto - i * paso; t.x = e.x - Math.sin(g) * d; t.y = e.y + Math.cos(g) * d; t.alto = alto; t.giro = g; t.al = al; t.t = r.get(i); t.capa = cp; o.add(t.mover(mat)); }
    }

    // ---------------- bloques del plano ----------------

    /** Un bloque con todo lo que trae por dentro, en sus propias medidas. */
    private Grupo grupo(Plano.Blo b, String en, int hondo) {
        if (hondo > 8) return null; String k = b.nom + "|" + en; if (hechos.containsKey(k)) return hechos.get(k); hechos.put(k, null);
        Taller t = new Taller(); t.p = p; t.l = l; t.m = null; t.propio = propio; t.hechos.putAll(hechos); for (Plano.Ent e : b.e) if (e.tipo.equals("ATTDEF") ? false : true) t.dentro(e, en, hondo);
        Grupo g = new Grupo(); g.nombre = b.nom; g.rayas.addAll(t.lineas); g.textos.addAll(t.textos); g.llenos.addAll(t.llenos); for (Puesto q : t.puestos) g.sumar(q.g, q.m); for (Map.Entry<String, Integer> e : t.nose.entrySet()) nose.merge(e.getKey(), e.getValue(), Integer::sum); hechos.put(k, g); return g;
    }
    private void dentro(Plano.Ent e, String en, int hondo) {
        if (!e.tipo.equals("INSERT")) { poner(e, M.nada(), en, hondo); return; }
        String cp = capa(e.capa, en); if (e.invisible || p.congelada(cp)) return; Plano.Blo b = p.bloques.get(e.nom); if (b == null) return; Grupo g = grupo(b, cp, hondo + 1); if (g == null) return;
        for (int f = 0; f < Math.min(e.fil, 100); f++) for (int c = 0; c < Math.min(e.col, 100); c++) puestos.add(new Puesto(g, p.matriz(e, c, f)));
    }

    private void insertar(Plano.Ent e, double[] mat, String en, int hondo) {
        String cp = capa(e.capa, en); if (e.invisible || p.congelada(cp)) return; Plano.Blo b = p.bloques.get(e.nom); if (b == null) return;
        if (propio) {
            String[] n = notas.get(e.nom); double[] q = M.por(mat, p.matriz(e, 0, 0)); if (n != null) { Grupo g = grupo(b, cp, 0); if (g != null) { g.clase = (int) Plano.num(n[2]); g.nombre = n[3]; puesto(g, q, cp); } return; }
            Bloque o = l.bloque(b); if (o != null) m.piezas.add(new Pieza(o, q)); return;
        }
        boolean grupo = false; for (Plano.Ent x : b.e) if (x.tipo.equals("INSERT") && p.bloques.containsKey(x.nom)) grupo = true;
        boolean suelto = grupo && !l.rotulo(b) && conPerfil(b, 0);
        for (int f = 0; f < Math.min(e.fil, 100); f++) for (int c = 0; c < Math.min(e.col, 100); c++) {
            double[] q = M.por(mat, p.matriz(e, c, f));
            if (suelto) { for (Plano.Ent x : b.e) poner(x, q, cp, hondo + 1); continue; }
            Bloque o = grupo ? null : perfil(b, cp); if (o != null) { m.piezas.add(new Pieza(o, q)); Grupo t = letras(b, cp); if (t != null) puesto(t, q, cp); continue; }
            Grupo g = grupo(b, cp, 0); if (g != null) puesto(g, q, cp);
        }
    }

    private boolean conPerfil(Plano.Blo b, int hondo) { if (hondo > 6) return false; for (Plano.Ent x : b.e) if (x.tipo.equals("INSERT")) { Plano.Blo c = p.bloques.get(x.nom); if (c != null && (perfil(c, "0") != null || conPerfil(c, hondo + 1))) return true; } return false; }

    private final Map<String, Bloque> perfiles = new HashMap<>();
    /** El bloque del plano, si de verdad es un perfil cerrado; con todo lo demás que trae como rayas finas. */
    private Bloque perfil(Plano.Blo b, String en) {
        if (perfiles.containsKey(b.nom)) return perfiles.get(b.nom); perfiles.put(b.nom, null); if (l.rotulo(b)) return null;
        for (Plano.Ent e : b.e) if (e.tipo.equals("INSERT") || e.tipo.endsWith("DIMENSION")) return null;
        Taller t = new Taller(); t.p = p; t.l = l; for (Plano.Ent e : b.e) if (!e.tipo.equals("ATTDEF")) t.dentro(e, en, 0); if (t.lineas.isEmpty()) return null;
        Bloque o = new Bloque(); List<Anillo> cer = new ArrayList<>(); List<Curva> otras = new ArrayList<>(); for (Anillo a : Lector.anillos(t.lineas)) if (a.cerrado && a.area() > 0.05) cer.add(a); else otras.addAll(a.tramos);
        if (cer.isEmpty()) { otras.clear(); for (Anillo a : Anillo.unir(t.lineas, 0.5)) if (a.cerrado && a.area() > 0.05) cer.add(a); else otras.addAll(a.tramos); } if (cer.isEmpty()) return null;
        cer.sort((x, y) -> Double.compare(y.area(), x.area())); Anillo f = cer.get(0); for (Anillo a : cer) { double[] q = a.puntos(); if (a == f || (f.adentro(q[0], q[1]) && f.adentro(q[2], q[3]))) o.anillos.add(a); else otras.addAll(a.tramos); }
        o.nombre = b.nom.startsWith("*") ? "Pieza " + b.nom.substring(1) : b.nom.replaceAll("^A\\$C", "Pieza "); o.tipo = Lector.porNombre(o.nombre); if (o.tipo != Bloque.PERFIL || !esPerfil(o.anillos, true)) return null;
        o.capa = f.tramos.get(0).capa; o.marcas.addAll(otras); for (Puesto q : t.puestos) o.marcas.addAll(q.g.movido(q.m).rayas); perfiles.put(b.nom, o); return o;
    }
    /** Los textos y manchas del bloque que no caben en la pieza. */
    private Grupo letras(Plano.Blo b, String en) { Grupo g = grupo(b, en, 0); if (g == null || (g.textos.isEmpty() && g.llenos.isEmpty())) return null; Grupo o = new Grupo(); o.nombre = b.nom + " letras"; o.textos.addAll(g.textos); o.llenos.addAll(g.llenos); return o; }

    /** ¿Tiene cara de perfil? Ni rectángulo ni círculo macizo, de tamaño razonable; tubo sí. */
    static boolean esPerfil(List<Anillo> an, boolean bloque) {
        Anillo f = an.get(0); double[] c = Anillo.caja(java.util.Collections.singletonList(f)); double w = c[2] - c[0], h = c[3] - c[1], g = Math.max(w, h); if (g < 6 || g > 450) return false; double hueco = 0; for (int i = 1; i < an.size(); i++) hueco += an.get(i).area();
        double neta = Math.max(0, f.area() - hueco), lleno = neta / Math.max(1e-9, w * h); boolean rect = f.rectangulo() != null, redondo = Lector.redondo(f);
        if (rect || redondo) return an.size() == 2 && hueco > f.area() * 0.35 && centrado(f, an.get(1)) && (redondo ? Lector.redondo(an.get(1)) : true);
        int n = f.tramos.size(); return n >= 6 && lleno < 0.65;
    }
    private static boolean centrado(Anillo a, Anillo b) { double[] p = Anillo.caja(java.util.Collections.singletonList(a)), q = Anillo.caja(java.util.Collections.singletonList(b)); double t = Math.max(p[2] - p[0], p[3] - p[1]) * 0.03; return Math.abs(p[0] + p[2] - q[0] - q[2]) < t && Math.abs(p[1] + p[3] - q[1] - q[3]) < t; }

    // ---------------- lo que viene suelto y cierra como perfil ----------------

    private void cerrados() {
        List<Curva> v = new ArrayList<>(); for (Curva c : lineas) if (punteo0(c) == null) v.add(c); if (v.size() > 60000) return;
        List<Anillo> cer = new ArrayList<>(); for (Anillo a : Lector.anillos(v)) if (a.cerrado && a.area() > 0.5) cer.add(a); cer.sort((x, y) -> Double.compare(y.area(), x.area())); if (cer.size() > 3000) cer = cer.subList(0, 3000);
        List<double[]> ca = new ArrayList<>(); for (Anillo a : cer) ca.add(Anillo.caja(java.util.Collections.singletonList(a))); int[] papa = new int[cer.size()], hondo = new int[cer.size()];
        for (int i = 0; i < cer.size(); i++) { papa[i] = -1; double[] q = cer.get(i).puntos(), k = ca.get(i); for (int j = 0; j < i; j++) { double[] z = ca.get(j); if (k[0] < z[0] - 0.01 || k[1] < z[1] - 0.01 || k[2] > z[2] + 0.01 || k[3] > z[3] + 0.01) continue; if (cer.get(j).adentro(q[0], q[1]) && cer.get(j).adentro(q[2], q[3])) { hondo[i]++; papa[i] = j; } } }
        // el marco y los recuadros no cuentan: la hondura se mira desde el primero que tenga cara de perfil
        Set<Curva> fuera = new HashSet<>(); List<Bloque> ya = new ArrayList<>(); int num = 0; boolean[] usado = new boolean[cer.size()];
        for (int i = 0; i < cer.size(); i++) {
            if (usado[i]) continue; List<Anillo> g = new ArrayList<>(); g.add(cer.get(i)); List<Integer> gi = new ArrayList<>(); gi.add(i); for (int j = i + 1; j < cer.size(); j++) if (papa[j] == i && !usado[j]) { g.add(cer.get(j)); gi.add(j); }
            if (!esPerfil(g, false)) continue; for (int j : gi) usado[j] = true;
            double[] c = ca.get(i); Bloque b = new Bloque(); b.nombre = "Pieza " + (++num); b.tipo = Bloque.PERFIL; b.capa = g.get(0).tramos.get(0).capa; double[] mv = {1, 0, 0, 1, -c[0], -c[1]};
            for (Anillo z : g) { Anillo w = new Anillo(); w.cerrado = true; w.capa = z.capa; for (Curva k : z.tramos) w.tramos.addAll(k.mover(mv)); b.anillos.add(w); }
            for (Bloque z : ya) if (Lector.igual(z, b)) { b = z; num--; break; } if (!ya.contains(b)) ya.add(b); m.piezas.add(new Pieza(b, new double[]{1, 0, 0, 1, c[0], c[1]})); for (Anillo z : g) for (Curva k : z.tramos) fuera.add(k);
        }
        if (fuera.isEmpty()) return; Set<Long> k = new HashSet<>(); for (Curva c : fuera) k.add(huella(c)); lineas.removeIf(c -> k.contains(huella(c)));
    }
    private double[] punteo0(Curva c) { String t = c.lt != null ? c.lt : p.capa(c.capa) == null ? null : p.capa(c.capa).lt; return continua(t) ? null : p.tipos.get(t.toUpperCase(Locale.ROOT)); }

    /** Sin importar para dónde va: dos líneas iguales tienen la misma huella. */
    private static long huella(Curva c) { long a = Math.round(c.x1 * 500) * 73856093L ^ Math.round(c.y1 * 500) * 19349663L, b = Math.round(c.x2 * 500) * 73856093L ^ Math.round(c.y2 * 500) * 19349663L; long h = (a + b) * 31 + (a ^ b); if (c.arco()) { double t = c.a0 + c.giro / 2; h = h * 31 + Math.round((c.cx + c.r * Math.cos(t)) * 200) * 83492791L + Math.round((c.cy + c.r * Math.sin(t)) * 200) * 15485863L + Math.round(c.r * 200); if (c.vuelta()) h = Math.round(c.cx * 500) * 73856093L ^ Math.round(c.cy * 500) * 19349663L ^ Math.round(c.r * 500) * 7919L; } return h; }

    /** Las líneas repetidas, una encima de otra, quedan en una. */
    private void repetidas() { Set<Long> ya = new HashSet<>(); List<Curva> o = new ArrayList<>(); for (Curva c : lineas) if (ya.add(huella(c))) o.add(c); else repetidas++; if (repetidas > 0) { lineas.clear(); lineas.addAll(o); } }

    private void contarBasura() { Set<String> u = new HashSet<>(); for (Plano.Ent e : p.ents) marcar(e, u, 0); int b = 0; for (String n : p.bloques.keySet()) if (!n.startsWith("*") && !u.contains(n)) b++; bloquesQuitados = b; int v = 0; Set<String> con = new HashSet<>(); for (Plano.Ent e : p.ents) con.add(e.capa.toUpperCase(Locale.ROOT)); for (Map.Entry<String, Plano.Capa> e : p.capas.entrySet()) if (e.getValue().apagada || e.getValue().congelada) v++; layersQuitados = v; }
    private void marcar(Plano.Ent e, Set<String> u, int h) { if (h > 8 || e.nom.isEmpty() || (!e.tipo.equals("INSERT") && !e.tipo.endsWith("DIMENSION")) || !u.add(e.nom)) return; Plano.Blo b = p.bloques.get(e.nom); if (b != null) for (Plano.Ent x : b.e) marcar(x, u, h + 1); }

    // ---------------- cotas y flechas ----------------

    private Grupo cota(Plano.Ent e, String cp) {
        Plano.Blo b = p.bloques.get(e.nom); Grupo g = b == null ? null : grupo(b, cp, 0); if (g != null && !g.vacio()) { g.clase = COTA; g.nombre = "Cota"; return g; }
        // el dibujo de la cota no vino: se rehace con sus puntos
        int t = e.band & 15; g = new Grupo(); g.clase = COTA; g.nombre = "Cota"; if (t > 1) { nose.merge("cotas de ángulo o radio sin dibujo", 1, Integer::sum); return null; }
        double ax = e.x4, ay = e.y4, bx = e.dcol, by = e.dfil, a = t == 0 ? Math.toRadians(e.a1) : Math.atan2(by - ay, bx - ax), ux = Math.cos(a), uy = Math.sin(a), d1 = (e.x - ax) * -uy + (e.y - ay) * ux, d2 = (e.x - bx) * -uy + (e.y - by) * ux, h = p.flechas.getOrDefault(e.estilo.toUpperCase(Locale.ROOT), 2.5);
        double px = ax - uy * d1, py = ay + ux * d1, qx = bx - uy * d2, qy = by + ux * d2, L = Math.hypot(qx - px, qy - py); if (L < 1e-6) return null;
        g.rayas.add(Curva.recta(ax, ay, px, py)); g.rayas.add(Curva.recta(bx, by, qx, qy)); g.rayas.add(Curva.recta(px, py, qx, qy)); g.llenos.add(punta(px, py, qx, qy, h)); g.llenos.add(punta(qx, qy, px, py, h));
        Texto x = new Texto(); String s = Plano.limpio(e.txt), n = Montaje.num(L); x.t = s.isEmpty() ? n : s.replace("<>", n).replace('\n', ' '); x.alto = h; x.al = 1; x.va = 1; double z = Math.atan2(qy - py, qx - px); if (Math.cos(z) < -1e-6 || (Math.abs(Math.cos(z)) < 1e-6 && Math.sin(z) < 0)) z += Math.PI; x.giro = z; x.x = e.con11 ? e.x2 : (px + qx) / 2; x.y = e.con11 ? e.y2 : (py + qy) / 2; g.textos.add(x);
        for (Curva c : g.rayas) c.capa = cp; for (Lleno c : g.llenos) c.capa = cp; x.capa = cp; return g;
    }
    private static Lleno punta(double x, double y, double hx, double hy, double h) { double n = Math.hypot(hx - x, hy - y), ux = (hx - x) / n, uy = (hy - y) / n; return new Lleno(x, y, x + ux * h - uy * h / 6, y + uy * h + ux * h / 6, x + ux * h + uy * h / 6, y + uy * h - ux * h / 6); }

    private Grupo flecha(Plano.Ent e, String cp) {
        int n = e.nv / 3; if (n < 2) return null; Grupo g = new Grupo(); g.clase = COTA; g.nombre = "Flecha"; double h = p.flechas.getOrDefault(e.estilo.toUpperCase(Locale.ROOT), 2.5), L = Math.hypot(e.v[3] - e.v[0], e.v[4] - e.v[1]);
        for (int i = 1; i < n; i++) if (Math.hypot(e.v[3 * i] - e.v[3 * i - 3], e.v[3 * i + 1] - e.v[3 * i - 2]) > 1e-6) { Curva c = Curva.recta(e.v[3 * i - 3], e.v[3 * i - 2], e.v[3 * i], e.v[3 * i + 1]); c.capa = cp; g.rayas.add(c); }
        if (e.fil != 0 && L > h * 1.5) { Lleno q = punta(e.v[0], e.v[1], e.v[3], e.v[4], h); q.capa = cp; g.llenos.add(q); } return g.vacio() ? null : g;
    }

    // ---------------- achurados ----------------

    private double tope;
    /** El achurado del plano, hecho rayas dentro de su contorno (o lleno, si era sólido). */
    private Grupo achurado(Plano.Ent e) {
        if (tope == 0) { int q = 0; for (Plano.Ent x : p.ents) if (x.tipo.equals("HATCH")) q++; tope = Math.max(250, Math.min(1200, 7000 / Math.max(1, q))); }
        List<double[]> c = e.crudo; Bloque b = new Bloque(); boolean solido = false; List<double[]> def = new ArrayList<>(); List<List<Double>> tr = new ArrayList<>(); List<Curva> l = new ArrayList<>(); double sx = e.ext < 0 ? -1 : 1;
        int i = 0, n = c.size(); while (i < n && c.get(i)[0] != 70) i++; if (i < n) solido = c.get(i)[1] == 1; while (i < n && c.get(i)[0] != 91) i++; int caminos = i < n ? (int) c.get(i++)[1] : 0;
        for (int k = 0; k < caminos && i < n; k++) {
            while (i < n && c.get(i)[0] != 92) i++; if (i >= n) break; int tipo = (int) c.get(i++)[1]; l.clear();
            if ((tipo & 2) != 0) { boolean panza = false, cierra = true; int nv = 0; while (i < n && c.get(i)[0] != 93) { if (c.get(i)[0] == 72) panza = c.get(i)[1] == 1; if (c.get(i)[0] == 73) cierra = c.get(i)[1] == 1; i++; } if (i < n) nv = (int) c.get(i++)[1]; List<double[]> v = new ArrayList<>();
                while (i < n && v.size() <= nv) { int q = (int) c.get(i)[0]; if (q == 10) { if (v.size() == nv) break; v.add(new double[]{c.get(i)[1], 0, 0}); } else if (q == 20) v.get(v.size() - 1)[1] = c.get(i)[1]; else if (q == 42) v.get(v.size() - 1)[2] = c.get(i)[1]; else break; i++; }
                for (int j = 0; j < v.size(); j++) { double[] a = v.get(j), z = v.get((j + 1) % v.size()); if (Math.hypot(a[0] - z[0], a[1] - z[1]) > 1e-9) l.add(Curva.panza(a[0], a[1], z[0], z[1], a[2])); }
            } else { while (i < n && c.get(i)[0] != 93) i++; int ne = i < n ? (int) c.get(i++)[1] : 0;
                for (int j = 0; j < ne && i < n; j++) { while (i < n && c.get(i)[0] != 72) i++; if (i >= n) break; int et = (int) c.get(i++)[1]; double[] v = new double[80]; int fin = i; Map<Integer, Double> q = new HashMap<>(); List<double[]> ct = new ArrayList<>(); while (fin < n) { int cd = (int) c.get(fin)[0]; if (cd == 72 || cd == 97 || cd == 92 || cd == 75) break; if (cd == 10) ct.add(new double[]{c.get(fin)[1], 0}); if (cd == 20 && !ct.isEmpty()) ct.get(ct.size() - 1)[1] = c.get(fin)[1]; q.putIfAbsent(cd, c.get(fin)[1]); fin++; } i = fin;
                    double x = q.getOrDefault(10, 0.0), y = q.getOrDefault(20, 0.0), x2 = q.getOrDefault(11, 0.0), y2 = q.getOrDefault(21, 0.0), r = q.getOrDefault(40, 0.0), a0 = q.getOrDefault(50, 0.0), a1 = q.getOrDefault(51, 0.0); boolean dir = q.getOrDefault(73, 1.0) == 1;
                    if (et == 1) l.add(Curva.recta(x, y, x2, y2)); else if (et == 2) { double g = a1 - a0; while (g <= 1e-9) g += 360; if (g > 360) g = 360; l.add(dir ? Curva.arco(x, y, r, Math.toRadians(a0), Math.toRadians(g)) : Curva.arco(x, y, r, -Math.toRadians(a0), -Math.toRadians(g))); }
                    else if (et == 3) { double g = a1 - a0; while (g <= 1e-9) g += 360; double px = 0, py = 0; int m = 48; for (int z = 0; z <= m; z++) { double t = Math.toRadians(a0 + g * z / m) * (dir ? 1 : -1), X = x + x2 * Math.cos(t) - y2 * r * Math.sin(t), Y = y + y2 * Math.cos(t) + x2 * r * Math.sin(t); if (z > 0) l.add(Curva.recta(px, py, X, Y)); px = X; py = Y; } }
                    else if (et == 4) for (int z = 1; z < ct.size(); z++) l.add(Curva.recta(ct.get(z - 1)[0], ct.get(z - 1)[1], ct.get(z)[0], ct.get(z)[1])); }
            }
            double tol = 0.02; List<Anillo> an = Anillo.unir(new ArrayList<>(l), tol); boolean bien = false; for (Anillo a : an) if (a.cerrado) { b.anillos.add(a); bien = true; } if (!bien) for (Anillo a : Anillo.unir(new ArrayList<>(l), 0.5)) if (a.cerrado) b.anillos.add(a);
        }
        while (i < n && c.get(i)[0] != 75) i++; while (i < n && c.get(i)[0] != 78 && c.get(i)[0] != 53) i++; if (i < n && c.get(i)[0] == 78) i++;
        while (i < n) { int q = (int) c.get(i)[0]; double v = c.get(i)[1]; if (q == 53) { def.add(new double[]{Math.toRadians(v), 0, 0, 0, 0}); tr.add(new ArrayList<>()); } else if (def.isEmpty()) break; else { double[] d = def.get(def.size() - 1); if (q == 43) d[1] = v; else if (q == 44) d[2] = v; else if (q == 45) d[3] = v; else if (q == 46) d[4] = v; else if (q == 49) tr.get(tr.size() - 1).add(v); else if (q != 79) break; } i++; }
        if (b.anillos.isEmpty()) return null; Grupo g = new Grupo(); g.clase = ACHURADO; g.nombre = "Achurado"; double[] vu = {sx, 0, 0, 1, 0, 0};
        if (solido || def.isEmpty()) { for (double[] t : Escritor.trapecios(b)) { Lleno q = new Lleno(t[0], t[1], t[2], t[1], t[5], t[4], t[3], t[4]); g.llenos.add(sx < 0 ? q.mover(vu) : q); } return g; }
        double esc = Math.max(b.caja()[2] - b.caja()[0], b.caja()[3] - b.caja()[1]);
        for (int k = 0; k < def.size() && g.rayas.size() < 6000; k++) { double[] d = def.get(k); double co = Math.cos(d[0]), s = Math.sin(d[0]), dv = -d[3] * s + d[4] * co, du = d[3] * co + d[4] * s; if (Math.abs(dv) < 1e-6) continue; if (esc / Math.abs(dv) > 1500) continue; double u0 = d[1] * co + d[2] * s, v0 = -d[1] * s + d[2] * co, lo = 1e30, hi = -1e30; for (Anillo a : b.anillos) { double[] q = a.puntos(); for (int j = 0; j < q.length; j += 2) { double w = -q[j] * s + q[j + 1] * co; lo = Math.min(lo, w); hi = Math.max(hi, w); } }
            double z0 = Math.min((lo - v0) / dv, (hi - v0) / dv), z1 = Math.max((lo - v0) / dv, (hi - v0) / dv); List<Double> r = tr.get(k); double ciclo = 0; for (double q : r) ciclo += Math.abs(q);
            long salto = 1; if (ciclo > 1e-6) { double cuantas = b.neta() / Math.abs(dv) / ciclo * r.size() * 0.5; salto = Math.max(1, (long) Math.ceil(cuantas * def.size() / tope)); }   // el concreto y otros punteados: que se vea, sin pesar
            for (long z = (long) Math.ceil(z0); z <= z1 && g.rayas.size() < 6000; z++) { if (z % salto != 0) continue; double v = v0 + z * dv + 1e-7, ub = u0 + z * du; double[] u = Achurado.cortes(b, co, s, v);
                for (int j = 0; j + 1 < u.length; j += 2) { if (u[j + 1] - u[j] < 1e-4) continue; if (ciclo < 1e-6) { raya(g, u[j], u[j + 1], v, co, s); continue; } double w = ub + Math.floor((u[j] - ub) / ciclo) * ciclo; while (w < u[j + 1] && g.rayas.size() < 6000) { for (double q : r) { double f = Math.abs(q); if (q >= 0) { double A = Math.max(w, u[j]), B = Math.min(w + Math.max(f, ciclo * 0.004), u[j + 1]); if (B > A) raya(g, A, B, v, co, s); } w += f; } } } } }
        if (sx < 0) { Grupo h = g.movido(vu); h.clase = ACHURADO; return h; } return g;
    }
    private static void raya(Grupo g, double a, double b, double v, double c, double s) { g.rayas.add(Curva.recta(a * c - v * s, a * s + v * c, b * c - v * s, b * s + v * c)); }
}
