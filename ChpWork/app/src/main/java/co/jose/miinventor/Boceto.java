package co.jose.miinventor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * El boceto 2D paramétrico (en mm): puntos, líneas, círculos, arcos y textos, amarrados con restricciones y cotas.
 * Cuando cambia una medida, el solucionador mueve los puntos lo menos posible para que todo se cumpla.
 */
public final class Boceto {

    // ---------------- Las piezas del dibujo ----------------

    public static final int LINEA = 0, CIRCULO = 1, ARCO = 2, TEXTO = 3;

    public static class Punto {
        public int id;
        public double x, y;
        public boolean fijo;
        Punto(int id, double x, double y) { this.id = id; this.x = x; this.y = y; }
    }

    public static class Ent {
        public int id, tipo;
        public int a = -1, b = -1, c = -1;   // línea: a-b · círculo: centro a · arco: centro a, inicio b, fin c · texto: punto a
        public double r;                     // radio (círculo y arco) o altura de la letra (texto)
        public String texto = "";
        public boolean punteada;             // versión 4.4: línea de doblez del desarrollo
    }

    // ---------------- Restricciones y cotas ----------------

    /** Versión 3: MEDIO = punto en la mitad de una línea · SOBRE = punto sobre una línea o círculo
     *  · COINC = dos puntos en el mismo sitio · TANG = línea tangente a un círculo o arco. */
    public static final int HORIZ = 0, VERT = 1, PERP = 2, PARAL = 3, IGUAL = 4, FIJO = 5, MEDIO = 6, SOBRE = 7, COINC = 8, TANG = 9,
            C_LARGO = 10, C_HORIZ = 11, C_VERT = 12, C_DIST = 13, C_RADIO = 14, C_DIAM = 15, C_ANG = 16, C_PL = 17;

    public static final String[] NOMBRES = new String[18];
    static {
        NOMBRES[HORIZ] = "Horizontal"; NOMBRES[VERT] = "Vertical"; NOMBRES[PERP] = "Perpendicular (90°)";
        NOMBRES[PARAL] = "Paralela"; NOMBRES[IGUAL] = "Igual medida"; NOMBRES[FIJO] = "Punto fijo";
        NOMBRES[MEDIO] = "Punto en la mitad"; NOMBRES[SOBRE] = "Punto sobre la línea"; NOMBRES[COINC] = "Puntos unidos"; NOMBRES[TANG] = "Tangente";
        NOMBRES[C_LARGO] = "Cota de largo"; NOMBRES[C_HORIZ] = "Cota horizontal"; NOMBRES[C_VERT] = "Cota vertical";
        NOMBRES[C_DIST] = "Cota alineada"; NOMBRES[C_RADIO] = "Cota de radio"; NOMBRES[C_DIAM] = "Cota de diámetro";
        NOMBRES[C_ANG] = "Cota de ángulo"; NOMBRES[C_PL] = "Cota de punto a línea";
    }

    public static class Restr {
        public int tipo;
        public int e1 = -1, e2 = -1, p1 = -1, p2 = -1;
        public String formula = "";    // solo las cotas: el valor o la fórmula de la tablita
        public double off = Double.NaN; // dónde se dibuja la cota (mm, hacia un lado)
        public String error;            // si la fórmula tiene error
        public boolean candado;         // v7: cota con candado (no se cambia ni se borra hasta quitarlo)
        public boolean esCota() { return tipo >= 10; }
    }

    public final Map<Integer, Punto> puntos = new LinkedHashMap<>();
    public final List<Ent> ents = new ArrayList<>();
    public final List<Restr> restr = new ArrayList<>();

    // ---------------- v7.8: arreglos y simetrías paramétricas (como Inventor) ----------------

    public static final int PAT_LINEAL = 0, PAT_CIRCULAR = 1, PAT_ESPEJO = 2;

    /** Las copias quedan amarradas al original: si cambia el original o la distancia, cambian todas. */
    public static class Patron {
        public int id, tipo;
        public List<Integer> orig = new ArrayList<>();          // lo que se repite
        public List<Integer> copias = new ArrayList<>();        // lo que salió
        public List<int[]> pares = new ArrayList<>();           // {punto original, punto copia, k1, k2}
        public List<int[]> radios = new ArrayList<>();          // {círculo original, círculo copia}
        public String dist = "100", dist2 = "";                 // lineal: distancias (mm) · circular: paso en grados
        public double ang, ang2 = 90;                           // lineal: dirección 1 y 2 (grados)
        public int n = 2, n2 = 1;                               // cuántas (contando la original)
        public int centro = -1, linea = -1;                     // circular: punto centro · espejo: línea
        public boolean simetria;                                // amarre SYMMETRIC entre dos que ya existían
        public String texto() {
            switch (tipo) {
                case PAT_LINEAL: return "▦ Arreglo · " + n + " × " + dist + " mm" + (n2 > 1 ? " · " + n2 + " × " + dist2 + " mm" : "");
                case PAT_CIRCULAR: return "◎ Arreglo circular · " + n + " cada " + dist + "°";
                default: return simetria ? "⇋ Simetría (amarre)" : "⇋ Espejo con línea";
            }
        }
    }

    public final List<Patron> patrones = new ArrayList<>();
    private static final Restr PAT_R = new Restr();
    private int sigId = 1;

    public int nuevoId() { return sigId++; }

    public Punto punto(double x, double y) {
        Punto p = new Punto(nuevoId(), x, y);
        puntos.put(p.id, p);
        return p;
    }

    public Ent ent(int tipo) {
        Ent e = new Ent();
        e.id = nuevoId();
        e.tipo = tipo;
        ents.add(e);
        return e;
    }

    public Ent entPorId(int id) {
        for (Ent e : ents) if (e.id == id) return e;
        return null;
    }

    public Ent linea(Punto a, Punto b) {
        Ent e = ent(LINEA);
        e.a = a.id; e.b = b.id;
        return e;
    }

    public Restr restriccion(int tipo, int e1, int e2, int p1, int p2, String formula) {
        Restr r = new Restr();
        r.tipo = tipo; r.e1 = e1; r.e2 = e2; r.p1 = p1; r.p2 = p2;
        r.formula = formula == null ? "" : formula;
        restr.add(r);
        return r;
    }

    public boolean vacio() { return ents.isEmpty(); }

    /** Borra una entidad, sus restricciones y los puntos que queden sueltos. */
    public void borrar(Ent e) {
        ents.remove(e);
        restr.removeIf(r -> r.e1 == e.id || r.e2 == e.id);
        limpiarPuntos();
    }

    /** Versión 3: dos puntos se vuelven uno (todo lo que usaba «sale» pasa a usar «queda»). */
    public void unirPuntos(int queda, int sale) {
        if (queda == sale || !puntos.containsKey(queda) || !puntos.containsKey(sale)) return;
        for (Ent e : ents) { if (e.a == sale) e.a = queda; if (e.b == sale) e.b = queda; if (e.c == sale) e.c = queda; }
        for (Restr r : restr) { if (r.p1 == sale) r.p1 = queda; if (r.p2 == sale) r.p2 = queda; }
        restr.removeIf(r -> (r.tipo == COINC || r.tipo == C_DIST || r.tipo == C_HORIZ || r.tipo == C_VERT) && r.p1 == r.p2);
        // una línea que quedó de un punto al mismo punto se borra
        List<Ent> malas = new ArrayList<>();
        for (Ent e : ents) if (e.tipo == LINEA && e.a == e.b) malas.add(e);
        for (Ent e : malas) borrar(e);
        puntos.remove(sale);
        limpiarPuntos();
    }

    public void limpiarPuntos() {
        java.util.Set<Integer> usados = new java.util.HashSet<>();
        for (Ent e : ents) { usados.add(e.a); usados.add(e.b); usados.add(e.c); }
        for (Patron pt : patrones) if (pt.centro >= 0) usados.add(pt.centro);   // v7.8: el centro del arreglo se queda
        puntos.keySet().removeIf(k -> !usados.contains(k));
        restr.removeIf(r -> (r.p1 >= 0 && !puntos.containsKey(r.p1)) || (r.p2 >= 0 && !puntos.containsKey(r.p2)));
        for (Patron pt : patrones) {   // v7.8: lo que se borró sale del arreglo
            pt.pares.removeIf(q -> !puntos.containsKey(q[0]) || !puntos.containsKey(q[1]));
            pt.radios.removeIf(q -> entPorId(q[0]) == null || entPorId(q[1]) == null);
            pt.copias.removeIf(id -> entPorId(id) == null);
            pt.orig.removeIf(id -> entPorId(id) == null);
        }
        patrones.removeIf(pt -> pt.pares.isEmpty() && pt.radios.isEmpty() || pt.tipo == PAT_ESPEJO && entPorId(pt.linea) == null
                || pt.tipo == PAT_CIRCULAR && !puntos.containsKey(pt.centro));
    }

    // ---------------- Medidas que se ven ----------------

    public double largo(Ent e) {
        Punto a = puntos.get(e.a), b = puntos.get(e.b);
        return Math.hypot(b.x - a.x, b.y - a.y);
    }

    /** v6.3: el pie de la perpendicular desde el punto p1 hasta la línea e1: {x, y, distancia}. */
    public double[] pie(Restr r) {
        Ent l = entPorId(r.e1);
        Punto p = puntos.get(r.p1);
        if (l == null || l.tipo != LINEA || p == null) return null;
        Punto a = puntos.get(l.a), b = puntos.get(l.b);
        if (a == null || b == null) return null;
        double vx = b.x - a.x, vy = b.y - a.y, ll = vx * vx + vy * vy;
        if (ll < 1e-12) return null;
        double t = ((p.x - a.x) * vx + (p.y - a.y) * vy) / ll;
        double fx = a.x + t * vx, fy = a.y + t * vy;
        return new double[]{fx, fy, Math.hypot(p.x - fx, p.y - fy)};
    }

    /** Valor actual de una cota (lo que mide hoy el dibujo). */
    public double medir(Restr r) {
        switch (r.tipo) {
            case C_LARGO: { Ent e = entPorId(r.e1); return e == null ? 0 : largo(e); }
            case C_HORIZ: { Punto a = puntos.get(r.p1), b = puntos.get(r.p2); return Math.abs(b.x - a.x); }
            case C_VERT: { Punto a = puntos.get(r.p1), b = puntos.get(r.p2); return Math.abs(b.y - a.y); }
            case C_DIST: { Punto a = puntos.get(r.p1), b = puntos.get(r.p2); return Math.hypot(b.x - a.x, b.y - a.y); }
            case C_RADIO: { Ent e = entPorId(r.e1); return e == null ? 0 : e.r; }
            case C_DIAM: { Ent e = entPorId(r.e1); return e == null ? 0 : 2 * e.r; }
            case C_ANG: { Ent a = entPorId(r.e1), b = entPorId(r.e2); return a == null || b == null ? 0 : Math.abs(Math.toDegrees(angulo(a, b, null))); }
            case C_PL: { double[] f = pie(r); return f == null ? 0 : f[2]; }
        }
        return 0;
    }

    /** Ángulo con signo entre dos líneas (radianes), leyendo los puntos de X si viene. */
    private double angulo(Ent a, Ent b, double[] X) {
        double[] u = vec(a, X), v = vec(b, X);
        return Math.atan2(u[0] * v[1] - u[1] * v[0], u[0] * v[0] + u[1] * v[1]);
    }

    // ---------------- El solucionador ----------------

    private Map<Integer, Integer> idx;   // punto → posición de su x en X (-1 si está fijo)
    private Map<Integer, Integer> idxR;  // círculo/arco → posición de su radio en X
    private int arrastrado = -1;

    private double px(int id, double[] X) { Integer k = idx.get(id); if (k != null && k >= 0) return X[k]; Punto p = puntos.get(id); return p == null ? 0 : p.x; }
    private double py(int id, double[] X) { Integer k = idx.get(id); if (k != null && k >= 0) return X[k + 1]; Punto p = puntos.get(id); return p == null ? 0 : p.y; }
    private double rr(Ent e, double[] X) { Integer k = idxR.get(e.id); return k == null ? e.r : X[k]; }

    private double[] vec(Ent e, double[] X) {
        if (X == null) { Punto a = puntos.get(e.a), b = puntos.get(e.b); return new double[]{b.x - a.x, b.y - a.y}; }
        return new double[]{px(e.b, X) - px(e.a, X), py(e.b, X) - py(e.a, X)};
    }

    private interface Res { double f(double[] X); }

    private static class Ecu {
        Res f;
        int[] vars;
        Restr de;
        int[] pts, ents;   // versión 3: de qué puntos y círculos depende (para resolver solo lo que hace falta)
    }

    private void varsPunto(List<Integer> l, int id) { Integer k = idx.get(id); if (k != null && k >= 0) { l.add(k); l.add(k + 1); } }

    private int[] lista(List<Integer> l) { int[] r = new int[l.size()]; for (int i = 0; i < r.length; i++) r[i] = l.get(i); return r; }

    private Ecu ecu(Restr de, Res f, int[] pts, int[] ents) {
        Ecu q = new Ecu();
        q.f = f;
        q.de = de;
        q.pts = pts;
        q.ents = ents;
        return q;
    }

    private void ponerVars(Ecu q) {
        List<Integer> l = new ArrayList<>();
        for (int p : q.pts) varsPunto(l, p);
        for (int e : q.ents) { Integer k = idxR.get(e); if (k != null) l.add(k); }
        q.vars = lista(l);
    }

    /** Arma las ecuaciones. Las cotas toman su valor de la tablita de medidas. */
    private List<Ecu> ecuaciones(Medidas m) {
        List<Ecu> eq = new ArrayList<>();
        for (Ent e : ents) {
            if (e.tipo != ARCO) continue;
            final Ent a = e;
            eq.add(ecu(null, X -> Math.hypot(px(a.b, X) - px(a.a, X), py(a.b, X) - py(a.a, X)) - rr(a, X), new int[]{a.a, a.b}, new int[]{a.id}));
            eq.add(ecu(null, X -> Math.hypot(px(a.c, X) - px(a.a, X), py(a.c, X) - py(a.a, X)) - rr(a, X), new int[]{a.a, a.c}, new int[]{a.id}));
        }
        for (Restr r : restr) {
            r.error = null;
            double val = 0;
            if (r.esCota()) {
                try {
                    Double num = Formula.numero(r.formula);
                    val = m != null ? m.evaluar(r.formula) : num != null ? num : Double.NaN;
                } catch (Exception ex) {
                    r.error = ex.getMessage() == null ? "error" : ex.getMessage();
                    continue;
                }
                if (Double.isNaN(val)) { r.error = "error"; continue; }
                if (val < 0 && r.tipo != C_ANG) { r.error = "medida negativa"; continue; }
            }
            final double v = val;
            final Restr rf = r;
            Ent e1 = entPorId(r.e1), e2 = entPorId(r.e2);
            switch (r.tipo) {
                case HORIZ:
                    if (e1 == null) break;
                    { final Ent a = e1; eq.add(ecu(r, X -> py(a.b, X) - py(a.a, X), new int[]{a.a, a.b}, new int[0])); }
                    break;
                case VERT:
                    if (e1 == null) break;
                    { final Ent a = e1; eq.add(ecu(r, X -> px(a.b, X) - px(a.a, X), new int[]{a.a, a.b}, new int[0])); }
                    break;
                case PERP: case PARAL:
                    if (e1 == null || e2 == null) break;
                    {
                        final Ent a = e1, b = e2;
                        final boolean perp = r.tipo == PERP;
                        eq.add(ecu(r, X -> {
                            double[] u = vec(a, X), w = vec(b, X);
                            double lu = Math.hypot(u[0], u[1]), lw = Math.hypot(w[0], w[1]);
                            if (lu < 1e-9 || lw < 1e-9) return 0;
                            double k = perp ? (u[0] * w[0] + u[1] * w[1]) : (u[0] * w[1] - u[1] * w[0]);
                            return k / (lu * lw) * (lu + lw) / 2;
                        }, new int[]{a.a, a.b, b.a, b.b}, new int[0]));
                    }
                    break;
                case IGUAL:
                    if (e1 == null || e2 == null) break;
                    {
                        final Ent a = e1, b = e2;
                        if (a.tipo == LINEA && b.tipo == LINEA)
                            eq.add(ecu(r, X -> { double[] u = vec(a, X), w = vec(b, X); return Math.hypot(u[0], u[1]) - Math.hypot(w[0], w[1]); },
                                    new int[]{a.a, a.b, b.a, b.b}, new int[0]));
                        else if (a.tipo != LINEA && b.tipo != LINEA && a.tipo != TEXTO && b.tipo != TEXTO)
                            eq.add(ecu(r, X -> rr(a, X) - rr(b, X), new int[0], new int[]{a.id, b.id}));
                    }
                    break;
                case MEDIO:
                    if (e1 == null || e1.tipo != LINEA || !puntos.containsKey(r.p1)) break;
                    {
                        final Ent a = e1; final int p = r.p1;
                        eq.add(ecu(r, X -> px(p, X) - (px(a.a, X) + px(a.b, X)) / 2, new int[]{p, a.a, a.b}, new int[0]));
                        eq.add(ecu(r, X -> py(p, X) - (py(a.a, X) + py(a.b, X)) / 2, new int[]{p, a.a, a.b}, new int[0]));
                    }
                    break;
                case SOBRE:
                    if (e1 == null || !puntos.containsKey(r.p1)) break;
                    {
                        final Ent a = e1; final int p = r.p1;
                        if (a.tipo == LINEA)
                            eq.add(ecu(r, X -> {
                                double vx = px(a.b, X) - px(a.a, X), vy = py(a.b, X) - py(a.a, X), l = Math.hypot(vx, vy);
                                if (l < 1e-9) return 0;
                                return (vx * (py(p, X) - py(a.a, X)) - vy * (px(p, X) - px(a.a, X))) / l;
                            }, new int[]{p, a.a, a.b}, new int[0]));
                        else if (a.tipo == CIRCULO || a.tipo == ARCO)
                            eq.add(ecu(r, X -> Math.hypot(px(p, X) - px(a.a, X), py(p, X) - py(a.a, X)) - rr(a, X), new int[]{p, a.a}, new int[]{a.id}));
                    }
                    break;
                case COINC: {
                    final int p = r.p1, q = r.p2;
                    if (!puntos.containsKey(p) || !puntos.containsKey(q)) break;
                    eq.add(ecu(r, X -> px(p, X) - px(q, X), new int[]{p, q}, new int[0]));
                    eq.add(ecu(r, X -> py(p, X) - py(q, X), new int[]{p, q}, new int[0]));
                    break;
                }
                case TANG:
                    if (e1 == null || e2 == null) break;
                    {
                        final Ent l = e1.tipo == LINEA ? e1 : e2, ci = e1.tipo == LINEA ? e2 : e1;
                        if (l.tipo != LINEA || (ci.tipo != CIRCULO && ci.tipo != ARCO)) break;
                        eq.add(ecu(r, X -> {
                            double vx = px(l.b, X) - px(l.a, X), vy = py(l.b, X) - py(l.a, X), ln = Math.hypot(vx, vy);
                            if (ln < 1e-9) return 0;
                            double d = Math.abs(vx * (py(ci.a, X) - py(l.a, X)) - vy * (px(ci.a, X) - px(l.a, X))) / ln;
                            return d - rr(ci, X);
                        }, new int[]{l.a, l.b, ci.a}, new int[]{ci.id}));
                    }
                    break;
                case C_LARGO:
                    if (e1 == null) break;
                    { final Ent a = e1; eq.add(ecu(r, X -> { double[] u = vec(a, X); return Math.hypot(u[0], u[1]) - v; }, new int[]{a.a, a.b}, new int[0])); }
                    break;
                case C_HORIZ: case C_VERT: {
                    final int p1 = r.p1, p2 = r.p2;
                    final boolean hz = r.tipo == C_HORIZ;
                    Punto a = puntos.get(p1), b = puntos.get(p2);
                    if (a == null || b == null) break;
                    double actual = hz ? b.x - a.x : b.y - a.y;
                    final double s = actual < 0 ? -1 : 1;   // se respeta para qué lado está
                    eq.add(ecu(r, X -> s * (hz ? px(p2, X) - px(p1, X) : py(p2, X) - py(p1, X)) - v, new int[]{p1, p2}, new int[0]));
                    break;
                }
                case C_DIST: {
                    final int p1 = r.p1, p2 = r.p2;
                    if (!puntos.containsKey(p1) || !puntos.containsKey(p2)) break;
                    eq.add(ecu(r, X -> Math.hypot(px(p2, X) - px(p1, X), py(p2, X) - py(p1, X)) - v, new int[]{p1, p2}, new int[0]));
                    break;
                }
                case C_PL: {   // v6.3: distancia de un punto a una línea (también entre dos paralelas)
                    if (e1 == null || e1.tipo != LINEA || !puntos.containsKey(r.p1)) break;
                    final Ent l = e1; final int p = r.p1;
                    Punto a0 = puntos.get(l.a), b0 = puntos.get(l.b), q0 = puntos.get(p);
                    double lado = (b0.x - a0.x) * (q0.y - a0.y) - (b0.y - a0.y) * (q0.x - a0.x);
                    final double sg = lado < 0 ? -1 : 1;   // se respeta de qué lado está el punto
                    eq.add(ecu(r, X -> {
                        double vx = px(l.b, X) - px(l.a, X), vy = py(l.b, X) - py(l.a, X), ln = Math.hypot(vx, vy);
                        if (ln < 1e-9) return 0;
                        return sg * (vx * (py(p, X) - py(l.a, X)) - vy * (px(p, X) - px(l.a, X))) / ln - v;
                    }, new int[]{l.a, l.b, p}, new int[0]));
                    break;
                }
                case C_RADIO: case C_DIAM:
                    if (e1 == null) break;
                    { final Ent a = e1; final double rad = r.tipo == C_DIAM ? v / 2 : v; eq.add(ecu(r, X -> rr(a, X) - rad, new int[0], new int[]{a.id})); }
                    break;
                case C_ANG:
                    if (e1 == null || e2 == null) break;
                    {
                        final Ent a = e1, b = e2;
                        double act = angulo(a, b, null);
                        final double objetivo = Math.toRadians(v) * (act < 0 ? -1 : 1);
                        eq.add(ecu(r, X -> {
                            double d = angulo(a, b, X) - objetivo;
                            while (d > Math.PI) d -= 2 * Math.PI;
                            while (d < -Math.PI) d += 2 * Math.PI;
                            double[] u = vec(a, X), w = vec(b, X);
                            return d * (Math.hypot(u[0], u[1]) + Math.hypot(w[0], w[1])) / 2;
                        }, new int[]{a.a, a.b, b.a, b.b}, new int[0]));
                    }
                    break;
            }
        }
        // v7.8: arreglos y simetrías
        for (Patron pt : patrones) {
            final double d1 = valorDe(m, pt.dist), d2 = pt.dist2.trim().isEmpty() ? 0 : valorDe(m, pt.dist2);
            if (Double.isNaN(d1) || Double.isNaN(d2)) continue;
            for (int[] q : pt.pares) {
                final int po = q[0], pc = q[1], k1 = q[2], k2 = q[3];
                if (!puntos.containsKey(po) || !puntos.containsKey(pc)) continue;
                if (pt.tipo == PAT_LINEAL) {
                    final double dx = k1 * d1 * Math.cos(Math.toRadians(pt.ang)) + k2 * d2 * Math.cos(Math.toRadians(pt.ang2));
                    final double dy = k1 * d1 * Math.sin(Math.toRadians(pt.ang)) + k2 * d2 * Math.sin(Math.toRadians(pt.ang2));
                    eq.add(ecu(PAT_R, X -> px(pc, X) - px(po, X) - dx, new int[]{po, pc}, new int[0]));
                    eq.add(ecu(PAT_R, X -> py(pc, X) - py(po, X) - dy, new int[]{po, pc}, new int[0]));
                } else if (pt.tipo == PAT_CIRCULAR) {
                    final int c = pt.centro;
                    if (!puntos.containsKey(c)) continue;
                    final double t = Math.toRadians(k1 * d1), co = Math.cos(t), si = Math.sin(t);
                    eq.add(ecu(PAT_R, X -> px(pc, X) - (px(c, X) + (px(po, X) - px(c, X)) * co - (py(po, X) - py(c, X)) * si), new int[]{po, pc, c}, new int[0]));
                    eq.add(ecu(PAT_R, X -> py(pc, X) - (py(c, X) + (px(po, X) - px(c, X)) * si + (py(po, X) - py(c, X)) * co), new int[]{po, pc, c}, new int[0]));
                } else {
                    final Ent l = entPorId(pt.linea);
                    if (l == null || l.tipo != LINEA) continue;
                    eq.add(ecu(PAT_R, X -> {   // la mitad queda sobre la línea
                        double vx = px(l.b, X) - px(l.a, X), vy = py(l.b, X) - py(l.a, X), ln = Math.hypot(vx, vy);
                        if (ln < 1e-9) return 0;
                        double mx = (px(po, X) + px(pc, X)) / 2, my = (py(po, X) + py(pc, X)) / 2;
                        return (vx * (my - py(l.a, X)) - vy * (mx - px(l.a, X))) / ln;
                    }, new int[]{po, pc, l.a, l.b}, new int[0]));
                    eq.add(ecu(PAT_R, X -> {   // y de frente (perpendicular a la línea)
                        double vx = px(l.b, X) - px(l.a, X), vy = py(l.b, X) - py(l.a, X), ln = Math.hypot(vx, vy);
                        if (ln < 1e-9) return 0;
                        return (vx * (px(pc, X) - px(po, X)) + vy * (py(pc, X) - py(po, X))) / ln;
                    }, new int[]{po, pc, l.a, l.b}, new int[0]));
                }
            }
            for (int[] q : pt.radios) {
                final Ent a = entPorId(q[0]), b = entPorId(q[1]);
                if (a == null || b == null || a.tipo == LINEA || b.tipo == LINEA || a.tipo == TEXTO || b.tipo == TEXTO) continue;
                eq.add(ecu(PAT_R, X -> rr(b, X) - rr(a, X), new int[0], new int[]{a.id, b.id}));
            }
        }
        return eq;
    }

    private static double valorDe(Medidas m, String f) {
        try {
            Double num = Formula.numero(f);
            return m != null ? m.evaluar(f) : num != null ? num : Double.NaN;
        } catch (Exception ex) { return Double.NaN; }
    }

    /** v7.8: el arreglo que tiene esta entidad (como original o como copia), o null. */
    public Patron patronDe(int ent) {
        for (Patron pt : patrones) if (pt.orig.contains(ent) || pt.copias.contains(ent)) return pt;
        return null;
    }

    /** Qué tan lejos quedó de cumplirse todo (mm). */
    public double ultimoError;

    /**
     * Mueve los puntos para que se cumplan todas las restricciones.
     * fijoTemporal: un punto que el dedo está arrastrando (se queda donde está el dedo).
     * Devuelve true si todo cuadró.
     */
    public boolean resolver(Medidas m, int fijoTemporal) {
        arrastrado = fijoTemporal;
        idx = new HashMap<>();
        idxR = new HashMap<>();
        java.util.Set<Integer> fijos = new java.util.HashSet<>();
        for (Restr r : restr) if (r.tipo == FIJO && r.p1 >= 0) fijos.add(r.p1);
        List<Ecu> todas = ecuaciones(m);
        // Versión 3: solo se resuelven los grupos que tienen algún amarre o el punto que arrastra el dedo.
        // Así un plano grande (o traído de DXF) sin amarres no pone lento el celular.
        Map<Integer, Integer> padre = new HashMap<>();
        for (Ecu q : todas) {
            int raiz = -1;
            for (int[] arr : new int[][]{q.pts, q.ents}) for (int id : arr) {
                int r = buscarRaiz(padre, id);
                if (raiz < 0) raiz = r; else if (r != raiz) padre.put(r, raiz);
            }
        }
        java.util.Set<Integer> vivos = new java.util.HashSet<>();
        for (Ecu q : todas) {
            boolean vivo = q.de != null;
            if (!vivo && arrastrado >= 0) for (int id : q.pts) if (id == arrastrado) vivo = true;
            if (vivo && q.pts.length + q.ents.length > 0) vivos.add(buscarRaiz(padre, q.pts.length > 0 ? q.pts[0] : q.ents[0]));
        }
        List<Ecu> eq = new ArrayList<>();
        java.util.Set<Integer> usados = new java.util.LinkedHashSet<>();
        for (Ecu q : todas) {
            if (q.pts.length + q.ents.length == 0) continue;
            if (!vivos.contains(buscarRaiz(padre, q.pts.length > 0 ? q.pts[0] : q.ents[0]))) continue;
            eq.add(q);
            for (int id : q.pts) usados.add(id);
            for (int id : q.ents) usados.add(id);
        }
        int n = 0;
        for (Punto p : puntos.values()) {
            if (!usados.contains(p.id)) continue;
            if (p.fijo || fijos.contains(p.id) || p.id == arrastrado) { idx.put(p.id, -1); continue; }
            idx.put(p.id, n);
            n += 2;
        }
        for (Ent e : ents) if ((e.tipo == CIRCULO || e.tipo == ARCO) && usados.contains(e.id)) { idxR.put(e.id, n); n++; }
        for (Ecu q : eq) ponerVars(q);
        double[] X = new double[n];
        for (Punto p : puntos.values()) { Integer k = idx.get(p.id); if (k != null && k >= 0) { X[k] = p.x; X[k + 1] = p.y; } }
        for (Ent e : ents) { Integer k = idxR.get(e.id); if (k != null) X[k] = e.r; }
        if (eq.isEmpty() || n == 0) {
            double peor = 0;
            for (Ecu q : eq) peor = Math.max(peor, Math.abs(q.f.f(X)));
            ultimoError = peor;
            arrastrado = -1;
            return peor < 0.05;
        }

        double lambda = 1e-3;
        double err = error(eq, X);
        for (int it = 0; it < 80 && err > 1e-8; it++) {
            int M = eq.size();
            double[] res = new double[M];
            for (int i = 0; i < M; i++) res[i] = eq.get(i).f.f(X);
            // J^T J y J^T r, con derivadas numéricas solo de las variables de cada ecuación
            double[][] A = new double[n][n];
            double[] g = new double[n];
            for (int i = 0; i < M; i++) {
                Ecu q = eq.get(i);
                int[] vs = q.vars;
                double[] d = new double[vs.length];
                for (int k = 0; k < vs.length; k++) {
                    double old = X[vs[k]];
                    double h = 1e-6 * Math.max(1, Math.abs(old));
                    X[vs[k]] = old + h;
                    double f1 = q.f.f(X);
                    X[vs[k]] = old - h;
                    double f0 = q.f.f(X);
                    X[vs[k]] = old;
                    d[k] = (f1 - f0) / (2 * h);
                }
                for (int a = 0; a < vs.length; a++) {
                    g[vs[a]] += d[a] * res[i];
                    for (int b = 0; b < vs.length; b++) A[vs[a]][vs[b]] += d[a] * d[b];
                }
            }
            boolean mejoro = false;
            for (int tries = 0; tries < 8; tries++) {
                double[][] B = new double[n][];
                for (int i = 0; i < n; i++) B[i] = A[i].clone();
                for (int i = 0; i < n; i++) B[i][i] += lambda * (A[i][i] + 1e-6) + 1e-9;
                double[] paso = resolverLineal(B, g);
                if (paso == null) { lambda *= 10; continue; }
                double[] Y = X.clone();
                for (int i = 0; i < n; i++) Y[i] -= paso[i];
                double e2 = error(eq, Y);
                if (e2 < err) { X = Y; err = e2; lambda = Math.max(1e-9, lambda / 4); mejoro = true; break; }
                lambda *= 6;
            }
            if (!mejoro) break;
        }
        // devolver los resultados
        for (Punto p : puntos.values()) { Integer k = idx.get(p.id); if (k != null && k >= 0) { p.x = X[k]; p.y = X[k + 1]; } }
        for (Ent e : ents) { Integer k = idxR.get(e.id); if (k != null) e.r = Math.abs(X[k]); }
        double peor = 0;
        for (Ecu q : eq) peor = Math.max(peor, Math.abs(q.f.f(X)));
        ultimoError = peor;
        arrastrado = -1;
        return peor < 0.05;
    }

    private static int buscarRaiz(Map<Integer, Integer> padre, int id) {
        int r = id;
        Integer p;
        while ((p = padre.get(r)) != null && p != r) r = p;
        padre.putIfAbsent(id, id);
        if (r != id) padre.put(id, r);
        return r;
    }

    private static double error(List<Ecu> eq, double[] X) {
        double s = 0;
        for (Ecu q : eq) { double v = q.f.f(X); s += v * v; }
        return s;
    }

    /** Gauss con pivote. */
    private static double[] resolverLineal(double[][] A, double[] b) {
        int n = b.length;
        double[] x = b.clone();
        for (int c = 0; c < n; c++) {
            int p = c;
            for (int r = c + 1; r < n; r++) if (Math.abs(A[r][c]) > Math.abs(A[p][c])) p = r;
            if (Math.abs(A[p][c]) < 1e-14) return null;
            double[] t = A[c]; A[c] = A[p]; A[p] = t;
            double tb = x[c]; x[c] = x[p]; x[p] = tb;
            for (int r = c + 1; r < n; r++) {
                double f = A[r][c] / A[c][c];
                if (f == 0) continue;
                for (int k = c; k < n; k++) A[r][k] -= f * A[c][k];
                x[r] -= f * x[c];
            }
        }
        for (int c = n - 1; c >= 0; c--) {
            double s = x[c];
            for (int k = c + 1; k < n; k++) s -= A[c][k] * x[k];
            x[c] = s / A[c][c];
        }
        return x;
    }

    // ---------------- Copia (para deshacer) y archivo liviano ----------------

    private static double r1(double v) { return Math.round(v * 10) / 10.0; }

    public JSONObject json() throws Exception {
        JSONObject o = new JSONObject();
        JSONArray p = new JSONArray();
        for (Punto q : puntos.values()) {
            JSONArray x = new JSONArray().put(q.id).put(r1(q.x)).put(r1(q.y));
            if (q.fijo) x.put(1);
            p.put(x);
        }
        o.put("p", p);
        JSONArray e = new JSONArray();
        for (Ent q : ents) {
            JSONArray x = new JSONArray().put(q.id).put(q.tipo).put(q.a).put(q.b).put(q.c).put(r1(q.r));
            if (q.tipo == TEXTO || q.punteada) x.put(q.texto);
            if (q.punteada) x.put(1);
            e.put(x);
        }
        o.put("e", e);
        JSONArray r = new JSONArray();
        for (Restr q : restr) {
            JSONArray x = new JSONArray().put(q.tipo).put(q.e1).put(q.e2).put(q.p1).put(q.p2);
            if (q.esCota()) { x.put(q.formula); x.put(Double.isNaN(q.off) ? 0 : r1(q.off)); if (q.candado) x.put(1); }
            r.put(x);
        }
        o.put("r", r);
        if (!patrones.isEmpty()) {   // v7.8
            JSONArray pa = new JSONArray();
            for (Patron pt : patrones) {
                JSONObject x = new JSONObject();
                x.put("id", pt.id); x.put("t", pt.tipo); x.put("d", pt.dist); x.put("d2", pt.dist2);
                x.put("a", pt.ang); x.put("a2", pt.ang2); x.put("n", pt.n); x.put("n2", pt.n2);
                x.put("c", pt.centro); x.put("l", pt.linea); if (pt.simetria) x.put("s", 1);
                JSONArray or = new JSONArray(); for (int k : pt.orig) or.put(k); x.put("o", or);
                JSONArray cp = new JSONArray(); for (int k : pt.copias) cp.put(k); x.put("cp", cp);
                JSONArray pr = new JSONArray(); for (int[] q : pt.pares) pr.put(new JSONArray().put(q[0]).put(q[1]).put(q[2]).put(q[3])); x.put("pr", pr);
                JSONArray ra = new JSONArray(); for (int[] q : pt.radios) ra.put(new JSONArray().put(q[0]).put(q[1])); x.put("ra", ra);
                pa.put(x);
            }
            o.put("pt", pa);
        }
        o.put("n", sigId);
        return o;
    }

    public static Boceto deJson(JSONObject o) {
        Boceto b = new Boceto();
        if (o == null) return b;
        JSONArray p = o.optJSONArray("p");
        if (p != null) for (int i = 0; i < p.length(); i++) {
            JSONArray x = p.optJSONArray(i);
            Punto q = new Punto(x.optInt(0), x.optDouble(1), x.optDouble(2));
            q.fijo = x.optInt(3, 0) == 1;
            b.puntos.put(q.id, q);
        }
        JSONArray e = o.optJSONArray("e");
        if (e != null) for (int i = 0; i < e.length(); i++) {
            JSONArray x = e.optJSONArray(i);
            Ent q = new Ent();
            q.id = x.optInt(0); q.tipo = x.optInt(1); q.a = x.optInt(2); q.b = x.optInt(3); q.c = x.optInt(4);
            q.r = x.optDouble(5, 0); q.texto = x.optString(6, "");
            q.punteada = x.optInt(7, 0) == 1;
            b.ents.add(q);
        }
        JSONArray r = o.optJSONArray("r");
        if (r != null) for (int i = 0; i < r.length(); i++) {
            JSONArray x = r.optJSONArray(i);
            Restr q = new Restr();
            q.tipo = x.optInt(0); q.e1 = x.optInt(1); q.e2 = x.optInt(2); q.p1 = x.optInt(3); q.p2 = x.optInt(4);
            q.formula = x.optString(5, "");
            q.off = x.optDouble(6, 0);
            if (q.off == 0) q.off = Double.NaN;
            q.candado = x.optInt(7, 0) == 1;
            b.restr.add(q);
        }
        JSONArray pa = o.optJSONArray("pt");   // v7.8
        if (pa != null) for (int i = 0; i < pa.length(); i++) {
            JSONObject x = pa.optJSONObject(i);
            if (x == null) continue;
            Patron pt = new Patron();
            pt.id = x.optInt("id"); pt.tipo = x.optInt("t"); pt.dist = x.optString("d", "100"); pt.dist2 = x.optString("d2", "");
            pt.ang = x.optDouble("a", 0); pt.ang2 = x.optDouble("a2", 90); pt.n = x.optInt("n", 2); pt.n2 = x.optInt("n2", 1);
            pt.centro = x.optInt("c", -1); pt.linea = x.optInt("l", -1); pt.simetria = x.optInt("s", 0) == 1;
            JSONArray q;
            if ((q = x.optJSONArray("o")) != null) for (int k = 0; k < q.length(); k++) pt.orig.add(q.optInt(k));
            if ((q = x.optJSONArray("cp")) != null) for (int k = 0; k < q.length(); k++) pt.copias.add(q.optInt(k));
            if ((q = x.optJSONArray("pr")) != null) for (int k = 0; k < q.length(); k++) { JSONArray w = q.optJSONArray(k); if (w != null) pt.pares.add(new int[]{w.optInt(0), w.optInt(1), w.optInt(2), w.optInt(3)}); }
            if ((q = x.optJSONArray("ra")) != null) for (int k = 0; k < q.length(); k++) { JSONArray w = q.optJSONArray(k); if (w != null) pt.radios.add(new int[]{w.optInt(0), w.optInt(1)}); }
            b.patrones.add(pt);
        }
        int maxId = 0;
        for (Integer k : b.puntos.keySet()) maxId = Math.max(maxId, k);
        for (Ent q : b.ents) maxId = Math.max(maxId, q.id);
        b.sigId = Math.max(o.optInt("n", 1), maxId + 1);
        return b;
    }

    public Boceto copia() {
        try { return deJson(json()); } catch (Exception e) { return new Boceto(); }
    }

    /** Las esquinas de todo el dibujo (mm): {minX, minY, maxX, maxY}. */
    public double[] caja() {
        double[] c = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Punto p : puntos.values()) { c[0] = Math.min(c[0], p.x); c[1] = Math.min(c[1], p.y); c[2] = Math.max(c[2], p.x); c[3] = Math.max(c[3], p.y); }
        for (Ent e : ents) if (e.tipo == CIRCULO || e.tipo == ARCO) {
            Punto q = puntos.get(e.a);
            if (q == null) continue;
            c[0] = Math.min(c[0], q.x - e.r); c[1] = Math.min(c[1], q.y - e.r); c[2] = Math.max(c[2], q.x + e.r); c[3] = Math.max(c[3], q.y + e.r);
        }
        if (c[0] > c[2]) return new double[]{0, 0, 3000, 2000};
        return c;
    }

    // ---------------- Versión 4.3: qué está completo (negro) y qué falta (azul) ----------------

    /** Cuántos movimientos le quedan libres al boceto (0 = completo). Se llena con puntosLibres. */
    public int gradosLibres = -1;

    /**
     * Los puntos y círculos que todavía se pueden mover sin romper ninguna medida ni amarre.
     * Null si el boceto es muy grande para revisarlo.
     */
    public java.util.Set<Integer> puntosLibres(Medidas m) {
        java.util.Set<Integer> libres = new java.util.HashSet<>();
        idx = new HashMap<>();
        idxR = new HashMap<>();
        arrastrado = -1;
        java.util.Set<Integer> fijos = new java.util.HashSet<>();
        for (Restr r : restr) if (r.tipo == FIJO && r.p1 >= 0) fijos.add(r.p1);
        int n = 0;
        List<Integer> deVar = new ArrayList<>();   // variable → id (punto o círculo)
        for (Punto p : puntos.values()) {
            if (p.fijo || fijos.contains(p.id)) { idx.put(p.id, -1); continue; }
            idx.put(p.id, n); deVar.add(p.id); deVar.add(p.id); n += 2;
        }
        for (Ent e : ents) if (e.tipo == CIRCULO || e.tipo == ARCO) { idxR.put(e.id, n); deVar.add(e.id); n++; }
        // los textos no cuentan
        for (Ent e : ents) if (e.tipo == TEXTO && idx.containsKey(e.a) && idx.get(e.a) >= 0) {
            int k = idx.get(e.a);
            deVar.set(k, -1); deVar.set(k + 1, -1);
        }
        if (n == 0) { gradosLibres = 0; return libres; }
        if (n > 360) { gradosLibres = -1; return null; }
        List<Ecu> eq = ecuaciones(m);
        for (Ecu q : eq) ponerVars(q);
        double[] X = new double[n];
        for (Punto p : puntos.values()) { Integer k = idx.get(p.id); if (k != null && k >= 0) { X[k] = p.x; X[k + 1] = p.y; } }
        for (Ent e : ents) { Integer k = idxR.get(e.id); if (k != null) X[k] = e.r; }
        int mm = eq.size();
        double[][] J = new double[mm][n];
        for (int i = 0; i < mm; i++) {
            Ecu q = eq.get(i);
            for (int k : q.vars) {
                double h = 1e-5 * Math.max(1, Math.abs(X[k])), v = X[k];
                X[k] = v + h; double f1 = q.f.f(X);
                X[k] = v - h; double f0 = q.f.f(X);
                X[k] = v;
                J[i][k] = (f1 - f0) / (2 * h);
            }
        }
        // escalonar (Gauss) para saber qué variables quedan sueltas
        int fila = 0;
        int[] pivote = new int[n];
        java.util.Arrays.fill(pivote, -1);
        for (int col = 0; col < n && fila < mm; col++) {
            int mejor = fila;
            for (int i = fila + 1; i < mm; i++) if (Math.abs(J[i][col]) > Math.abs(J[mejor][col])) mejor = i;
            if (Math.abs(J[mejor][col]) < 1e-7) continue;
            double[] t = J[fila]; J[fila] = J[mejor]; J[mejor] = t;
            double pv = J[fila][col];
            for (int k = col; k < n; k++) J[fila][k] /= pv;
            for (int i = 0; i < mm; i++) {
                if (i == fila || J[i][col] == 0) continue;
                double f = J[i][col];
                for (int k = col; k < n; k++) J[i][k] -= f * J[fila][k];
            }
            pivote[col] = fila;
            fila++;
        }
        int dof = 0;
        boolean[] suelta = new boolean[n];
        for (int col = 0; col < n; col++) {
            if (pivote[col] >= 0) continue;
            if (deVar.get(col) < 0) continue;   // texto
            dof++;
            suelta[col] = true;
            for (int c2 = 0; c2 < n; c2++) if (pivote[c2] >= 0 && Math.abs(J[pivote[c2]][col]) > 1e-6) suelta[c2] = true;
        }
        gradosLibres = dof;
        for (int k = 0; k < n; k++) if (suelta[k] && deVar.get(k) >= 0) libres.add(deVar.get(k));
        return libres;
    }
}
