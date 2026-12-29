package co.jose.miinventor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * v8.8 · El boceto del corazón nuevo de ChpWork: líneas, rectángulos y círculos en milímetros.
 * Si el boceto va sobre una cara, «contorno» es el borde de esa cara (tenue, con imanes) y
 * «huecosCara» son los huecos que ya tiene (tenues).
 * v9.0: cotas de AutoCAD amarradas a las figuras (lineal, alineada, ángulo, radio, diámetro, coordenada).
 */
final class NBoceto {

    static final int LIN = 0, REC = 1, CIR = 2, ARC = 3;

    static final class Ent {
        int tipo;
        double x1, y1, x2, y2;          // línea
        double x, y, w, h, ang;         // rectángulo: esquina, ancho, alto (con signo), giro en grados
        double cx, cy, d;               // círculo
        // v9.0 · amarre al borde de la cara (paramétrico): queda fijo hasta que se cambie su cota
        boolean amX, amY; double bx, by;
        // v9.1 · medida propia amarrada (el número de la figura ya es su cota): largo, ancho, alto, diámetro
        boolean lkL, lkW, lkH, lkD;
        // v9.2 · arco: centro (cx, cy), diámetro d, de ga a gb grados (contra las manecillas).
        // Si es redondeo (FILLET): fil = true y (fx, fy) es la esquina de donde salió, para poder cambiar el radio.
        double ga, gb, fx, fy;
        boolean fil;
        boolean rH, rV;    // v9.6: restricción horizontal / vertical (líneas)

        Ent copia() {
            Ent e = new Ent();
            e.tipo = tipo; e.x1 = x1; e.y1 = y1; e.x2 = x2; e.y2 = y2;
            e.x = x; e.y = y; e.w = w; e.h = h; e.ang = ang; e.cx = cx; e.cy = cy; e.d = d;
            e.amX = amX; e.amY = amY; e.bx = bx; e.by = by;
            e.lkL = lkL; e.lkW = lkW; e.lkH = lkH; e.lkD = lkD;
            e.ga = ga; e.gb = gb; e.fx = fx; e.fy = fy; e.fil = fil; e.rH = rH; e.rV = rV;
            return e;
        }

        static Ent linea(double a, double b, double c, double dd) { Ent e = new Ent(); e.tipo = LIN; e.x1 = a; e.y1 = b; e.x2 = c; e.y2 = dd; return e; }
        static Ent rect(double x, double y, double w, double h) { Ent e = new Ent(); e.tipo = REC; e.x = x; e.y = y; e.w = w; e.h = h; return e; }
        static Ent circ(double cx, double cy, double d) { Ent e = new Ent(); e.tipo = CIR; e.cx = cx; e.cy = cy; e.d = d; return e; }
        static Ent arco(double cx, double cy, double r, double ga, double gb) { Ent e = new Ent(); e.tipo = ARC; e.cx = cx; e.cy = cy; e.d = 2 * r; e.ga = ga; e.gb = gb; return e; }

        /** v9.2 · Barrido del arco en grados (0 a 360, contra las manecillas). */
        double barrido() { double b = gb - ga; while (b <= 0) b += 360; while (b > 360) b -= 360; return b; }
        double[] pArco(double g) { double r = Math.toRadians(g); return new double[]{cx + d / 2 * Math.cos(r), cy + d / 2 * Math.sin(r)}; }

        /** v9.2 · El trazo como puntos seguidos: línea = 2 puntos; arco = varios. */
        double[][] traza() {
            if (tipo == LIN) return new double[][]{{x1, y1}, {x2, y2}};
            if (tipo == ARC) {
                double b = barrido();
                int n = Math.max(4, (int) Math.ceil(b / 7.5));
                double[][] q = new double[n + 1][];
                for (int i = 0; i <= n; i++) q[i] = pArco(ga + b * i / n);
                return q;
            }
            return new double[0][];
        }

        /** Las 4 esquinas del rectángulo (en orden). */
        double[][] esquinas() {
            double r = Math.toRadians(ang), c = Math.cos(r), s = Math.sin(r);
            return new double[][]{
                    {x, y},
                    {x + w * c, y + w * s},
                    {x + w * c - h * s, y + w * s + h * c},
                    {x - h * s, y + h * c}};
        }

        double[] centro() {
            if (tipo == CIR || tipo == ARC) return new double[]{cx, cy};
            if (tipo == LIN) return new double[]{(x1 + x2) / 2, (y1 + y2) / 2};
            double[][] q = esquinas();
            return new double[]{(q[0][0] + q[2][0]) / 2, (q[0][1] + q[2][1]) / 2};
        }

        void mover(double dx, double dy) {
            x1 += dx; y1 += dy; x2 += dx; y2 += dy; x += dx; y += dy; cx += dx; cy += dy; fx += dx; fy += dy;
        }

        void girar(double px, double py, double grados) {
            double r = Math.toRadians(grados);
            if (tipo == LIN) {
                double[] a = rot(x1, y1, px, py, r), b = rot(x2, y2, px, py, r);
                x1 = a[0]; y1 = a[1]; x2 = b[0]; y2 = b[1];
            } else if (tipo == REC) {
                double[] a = rot(x, y, px, py, r);
                x = a[0]; y = a[1]; ang += grados;
            } else {
                double[] a = rot(cx, cy, px, py, r);
                cx = a[0]; cy = a[1];
                if (tipo == ARC) { ga += grados; gb += grados; double[] f = rot(fx, fy, px, py, r); fx = f[0]; fy = f[1]; }
            }
        }

        double largo() { return Math.hypot(x2 - x1, y2 - y1); }

        /** Distancia del punto al trazo de la entidad. */
        double dist(double px, double py) {
            if (tipo == LIN) return distSeg(px, py, x1, y1, x2, y2);
            if (tipo == CIR) return Math.abs(Math.hypot(px - cx, py - cy) - d / 2);
            if (tipo == ARC) {
                double g = Math.toDegrees(Math.atan2(py - cy, px - cx)), b = g - ga;
                while (b < 0) b += 360; while (b >= 360) b -= 360;
                if (b <= barrido()) return Math.abs(Math.hypot(px - cx, py - cy) - d / 2);
                double[] p1 = pArco(ga), p2 = pArco(gb);
                return Math.min(Math.hypot(px - p1[0], py - p1[1]), Math.hypot(px - p2[0], py - p2[1]));
            }
            double[][] q = esquinas();
            double m = Double.MAX_VALUE;
            for (int i = 0; i < 4; i++) m = Math.min(m, distSeg(px, py, q[i][0], q[i][1], q[(i + 1) % 4][0], q[(i + 1) % 4][1]));
            return m;
        }

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("t", tipo);
            if (tipo == LIN) { o.put("x1", x1); o.put("y1", y1); o.put("x2", x2); o.put("y2", y2); }
            else if (tipo == REC) { o.put("x", x); o.put("y", y); o.put("w", w); o.put("h", h); o.put("a", ang); }
            else { o.put("cx", cx); o.put("cy", cy); o.put("d", d); }
            if (rH) o.put("rH", true);
            if (rV) o.put("rV", true);
            if (tipo == ARC) { o.put("ga", ga); o.put("gb", gb); if (fil) { o.put("fil", true); o.put("fx", fx); o.put("fy", fy); } }
            if (amX) { o.put("ax", true); o.put("bx", bx); }
            if (amY) { o.put("ay", true); o.put("by", by); }
            int lk = (lkL ? 1 : 0) | (lkW ? 2 : 0) | (lkH ? 4 : 0) | (lkD ? 8 : 0);
            if (lk != 0) o.put("lk", lk);
            return o;
        }

        static Ent deJson(JSONObject o) {
            Ent e = new Ent();
            e.tipo = o.optInt("t");
            e.x1 = o.optDouble("x1"); e.y1 = o.optDouble("y1"); e.x2 = o.optDouble("x2"); e.y2 = o.optDouble("y2");
            e.x = o.optDouble("x"); e.y = o.optDouble("y"); e.w = o.optDouble("w"); e.h = o.optDouble("h"); e.ang = o.optDouble("a", 0);
            e.cx = o.optDouble("cx"); e.cy = o.optDouble("cy"); e.d = o.optDouble("d");
            if (Double.isNaN(e.ang)) e.ang = 0;
            e.amX = o.optBoolean("ax"); e.bx = o.optDouble("bx", 0);
            e.amY = o.optBoolean("ay"); e.by = o.optDouble("by", 0);
            e.ga = o.optDouble("ga", 0); e.gb = o.optDouble("gb", 90);
            e.fil = o.optBoolean("fil"); e.fx = o.optDouble("fx", 0); e.fy = o.optDouble("fy", 0);
            e.rH = o.optBoolean("rH"); e.rV = o.optBoolean("rV");
            int lk = o.optInt("lk", 0);
            e.lkL = (lk & 1) != 0; e.lkW = (lk & 2) != 0; e.lkH = (lk & 4) != 0; e.lkD = (lk & 8) != 0;
            return e;
        }
    }

    /** Un punto imán: tipo END, MID, CEN, QUA u ORI (0,0). */
    static final class Iman {
        final String tipo; final double x, y;
        Iman(String t, double x, double y) { tipo = t; this.x = x; this.y = y; }
    }

    // ---------------- v9.0 · cotas de AutoCAD ----------------

    static final int D_HOR = 0, D_VER = 1, D_ALI = 2, D_ANG = 3, D_RAD = 4, D_DIA = 5, D_ORX = 6, D_ORY = 7;

    /** Una cota amarrada a puntos de las figuras: «a» y «b» con su punto k (null = el 0,0). */
    static final class Dim {
        int tipo; Ent a, b; int ka, kb;
        Dim(int t, Ent a, int ka, Ent b, int kb) { tipo = t; this.a = a; this.ka = ka; this.b = b; this.kb = kb; }
    }

    /** Un punto de una figura: línea 0/1 puntas, 2 mitad · rectángulo 0..3 esquinas, 4 centro · círculo 0 centro. */
    static final class Ref {
        final Ent e; final int k;
        Ref(Ent e, int k) { this.e = e; this.k = k; }
    }

    static double[] punto(Ent e, int k) {
        if (e == null) return new double[]{0, 0};
        if (e.tipo == LIN) return k == 0 ? new double[]{e.x1, e.y1} : k == 1 ? new double[]{e.x2, e.y2} : new double[]{(e.x1 + e.x2) / 2, (e.y1 + e.y2) / 2};
        if (e.tipo == REC) return k >= 0 && k < 4 ? e.esquinas()[k] : e.centro();
        if (e.tipo == ARC) return k == 0 ? e.pArco(e.ga) : k == 1 ? e.pArco(e.gb) : k == 2 ? e.pArco(e.ga + e.barrido() / 2) : new double[]{e.cx, e.cy};
        return new double[]{e.cx, e.cy};
    }

    /** ¿Qué punto de qué figura está aquí? (también el 0,0) */
    Ref refEn(double x, double y, double tol) {
        Ref mejor = null;
        double m = tol;
        // v9.1: primero las figuras; el 0,0 solo si no hay ningún punto de figura ahí
        for (Ent e : ents) {
            int n = e.tipo == LIN ? 3 : e.tipo == REC ? 5 : e.tipo == ARC ? 4 : 1;
            for (int k = 0; k < n; k++) {
                double[] q = punto(e, k);
                double d = Math.hypot(q[0] - x, q[1] - y);
                if (d < m) { m = d; mejor = new Ref(e, k); }
            }
        }
        if (mejor == null && Math.hypot(x, y) <= tol) mejor = new Ref(null, -1);
        return mejor;
    }

    final ArrayList<Dim> dims = new ArrayList<>();

    /** Valor de la cota (mm o grados). */
    static double valor(Dim d) {
        double[] a = punto(d.a, d.ka), b = d.b == null && d.tipo != D_HOR && d.tipo != D_VER && d.tipo != D_ALI ? null : punto(d.b, d.kb);
        switch (d.tipo) {
            case D_HOR: return Math.abs(b[0] - a[0]);
            case D_VER: return Math.abs(b[1] - a[1]);
            case D_ALI: return Math.hypot(b[0] - a[0], b[1] - a[1]);
            case D_ANG: return angulo(d.a, d.b);
            case D_RAD: return d.a.d / 2;
            case D_DIA: return d.a.d;
            case D_ORX: return a[0];
            default: return a[1];
        }
    }

    /** Vértice entre dos líneas: la punta que comparten o el cruce de las dos rectas (null si son paralelas). */
    static double[] vertice(Ent a, Ent b) {
        double[][] pa = {{a.x1, a.y1}, {a.x2, a.y2}}, pb = {{b.x1, b.y1}, {b.x2, b.y2}};
        for (double[] u : pa) for (double[] v : pb) if (Math.hypot(u[0] - v[0], u[1] - v[1]) < 1e-6) return u;
        double dx1 = a.x2 - a.x1, dy1 = a.y2 - a.y1, dx2 = b.x2 - b.x1, dy2 = b.y2 - b.y1;
        double den = dx1 * dy2 - dy1 * dx2;
        if (Math.abs(den) < 1e-12) return null;
        double u = ((b.x1 - a.x1) * dy2 - (b.y1 - a.y1) * dx2) / den;
        return new double[]{a.x1 + u * dx1, a.y1 + u * dy1};
    }

    /** Dirección de la línea saliendo del vértice (hacia la punta más lejana). */
    static double[] dirDesde(Ent l, double[] v) {
        double d1 = Math.hypot(l.x1 - v[0], l.y1 - v[1]), d2 = Math.hypot(l.x2 - v[0], l.y2 - v[1]);
        return d2 >= d1 ? new double[]{l.x2 - v[0], l.y2 - v[1]} : new double[]{l.x1 - v[0], l.y1 - v[1]};
    }

    static double angulo(Ent a, Ent b) {
        if (a == null || b == null) return 0;
        double[] v = vertice(a, b);
        if (v == null) return 0;
        double[] u = dirDesde(a, v), w = dirDesde(b, v);
        double lu = Math.hypot(u[0], u[1]), lw = Math.hypot(w[0], w[1]);
        if (lu < 1e-9 || lw < 1e-9) return 0;
        double c = Math.max(-1, Math.min(1, (u[0] * w[0] + u[1] * w[1]) / (lu * lw)));
        return Math.toDegrees(Math.acos(c));
    }

    /** Mueve un punto y arrastra lo que estaba pegado (las líneas no se despegan). */
    void moverPunto(Ent e, int k, double nx, double ny) {
        if (e == null) return;
        double[] o = punto(e, k);
        if (e.tipo == LIN && k < 2) {
            if (k == 0) { e.x1 = nx; e.y1 = ny; } else { e.x2 = nx; e.y2 = ny; }
            arrastrar(e, o, nx, ny);
        } else if (e.tipo == LIN) {
            double[] p1 = {e.x1, e.y1}, p2 = {e.x2, e.y2};
            e.mover(nx - o[0], ny - o[1]);
            arrastrar(e, p1, e.x1, e.y1);
            arrastrar(e, p2, e.x2, e.y2);
        } else e.mover(nx - o[0], ny - o[1]);
    }

    void arrastrar(Ent e, double[] o, double nx, double ny) {
        for (Ent q : ents) {
            if (q == e || q.tipo != LIN) continue;
            if (Math.hypot(q.x1 - o[0], q.y1 - o[1]) < 1e-6) { q.x1 = nx; q.y1 = ny; if (q.rH) q.y2 = ny; if (q.rV) q.x2 = nx; }
            if (Math.hypot(q.x2 - o[0], q.y2 - o[1]) < 1e-6) { q.x2 = nx; q.y2 = ny; if (q.rH) q.y1 = ny; if (q.rV) q.x1 = nx; }
        }
    }

    /** v9.0 · ¿La figura está amarrada por cotas? (entonces MOVE y ROTATE no la mueven: se cambia la cota) */
    boolean amarrado(Ent e) {
        if (e == null) return false;
        if (e.amX || e.amY) return true;
        for (Dim d : dims) {
            if (d.a != e && d.b != e) continue;
            if (d.tipo == D_RAD || d.tipo == D_DIA || d.tipo == D_ANG) continue;
            if (d.a == e && d.b == e) continue;           // medida propia (largo, ancho): no la fija en el sitio
            return true;
        }
        return false;
    }

    /** v9.1 · ¿El punto está en el 0,0? Ahí queda con candado: no se mueve. */
    static boolean enOrigen(double x, double y) { return Math.hypot(x, y) < 1e-6; }

    /** v9.1 · ¿Esta cota mide lo mismo que el número propio de la figura (largo, ancho, alto, diámetro)? */
    static String medidaPropia(Dim d) {
        if (d.tipo == D_RAD || d.tipo == D_DIA) return "D";
        if (d.a == null || d.a != d.b) return null;
        if (d.a.tipo == LIN && d.tipo == D_ALI && d.ka + d.kb == 1) return "L";
        if (d.a.tipo == REC && d.tipo == D_ALI) {
            int lo = Math.min(d.ka, d.kb), hi = Math.max(d.ka, d.kb);
            if ((lo == 0 && hi == 1) || (lo == 2 && hi == 3)) return "W";
            if ((lo == 1 && hi == 2) || (lo == 0 && hi == 3)) return "H";
        }
        return null;
    }

    /** v9.1 · ¿Ya existe una cota igual (mismos dos puntos y mismo tipo)? */
    boolean repetida(Dim n) {
        for (Dim d : dims) {
            if (d.tipo != n.tipo) continue;
            boolean igual = d.a == n.a && d.ka == n.ka && d.b == n.b && d.kb == n.kb;
            boolean cruz = d.a == n.b && d.ka == n.kb && d.b == n.a && d.kb == n.ka;
            if (igual || cruz) return true;
        }
        return false;
    }

    void soltar(Ent e) {
        e.amX = false; e.amY = false;
        e.lkL = false; e.lkW = false; e.lkH = false; e.lkD = false;
        for (int i = dims.size() - 1; i >= 0; i--) {
            Dim d = dims.get(i);
            if ((d.a == e || d.b == e) && !(d.a == e && d.b == e) && d.tipo != D_RAD && d.tipo != D_DIA && d.tipo != D_ANG) dims.remove(i);
        }
    }

    void quitarDimsDe(Ent e) {
        for (int i = dims.size() - 1; i >= 0; i--) if (dims.get(i).a == e || dims.get(i).b == e) dims.remove(i);
    }

    /** Copia solo lo dibujado (figuras y sus cotas), sin la cara. */
    NBoceto copiaDibujo() {
        NBoceto b = new NBoceto();
        java.util.IdentityHashMap<Ent, Ent> m = new java.util.IdentityHashMap<>();
        for (Ent e : ents) { Ent c = e.copia(); m.put(e, c); b.ents.add(c); }
        for (Dim d : dims) b.dims.add(new Dim(d.tipo, d.a == null ? null : m.get(d.a), d.ka, d.b == null ? null : m.get(d.b), d.kb));
        return b;
    }

    // ---------------- v9.0 · figuras cerradas con sus figuras de origen (para UNION, SUBTRACT, REGION) ----------------

    static final class Lazo {
        double[][] p; final ArrayList<Ent> ents = new ArrayList<>();
    }

    List<Lazo> lazosEnts() { return cadenas(null); }

    /** La figura cerrada más pequeña que tiene adentro el punto (o null). */
    Lazo lazoEn(double x, double y) {
        Lazo mejor = null;
        double am = Double.MAX_VALUE;
        for (Lazo l : lazosEnts()) {
            if (!dentro(l.p, x, y)) continue;
            double a = Math.abs(area(l.p));
            if (a < am) { am = a; mejor = l; }
        }
        return mejor;
    }

    final ArrayList<Ent> ents = new ArrayList<>();
    /** Boceto sobre una cara: borde de la cara y sus huecos (solo para ver y amarrar). */
    double[][] contorno;
    final ArrayList<double[][]> huecosCara = new ArrayList<>();

    boolean vacio() { return ents.isEmpty(); }

    NBoceto copia() {
        NBoceto b = new NBoceto();
        for (Ent e : ents) b.ents.add(e.copia());
        b.contorno = contorno;
        b.huecosCara.addAll(huecosCara);
        return b;
    }

    /** Todos los puntos imán (los de la cara también). */
    List<Iman> imanes() {
        ArrayList<Iman> r = new ArrayList<>();
        r.add(new Iman("ORI", 0, 0));
        for (Ent e : ents) {
            if (e.tipo == LIN) {
                r.add(new Iman("END", e.x1, e.y1)); r.add(new Iman("END", e.x2, e.y2));
                r.add(new Iman("MID", (e.x1 + e.x2) / 2, (e.y1 + e.y2) / 2));
            } else if (e.tipo == REC) {
                double[][] q = e.esquinas();
                for (int i = 0; i < 4; i++) {
                    r.add(new Iman("END", q[i][0], q[i][1]));
                    r.add(new Iman("MID", (q[i][0] + q[(i + 1) % 4][0]) / 2, (q[i][1] + q[(i + 1) % 4][1]) / 2));
                }
                double[] c = e.centro();
                r.add(new Iman("CEN", c[0], c[1]));
            } else if (e.tipo == ARC) {
                double[] a = e.pArco(e.ga), b = e.pArco(e.gb), m = e.pArco(e.ga + e.barrido() / 2);
                r.add(new Iman("END", a[0], a[1])); r.add(new Iman("END", b[0], b[1]));
                r.add(new Iman("MID", m[0], m[1])); r.add(new Iman("CEN", e.cx, e.cy));
            } else {
                double rr = e.d / 2;
                r.add(new Iman("CEN", e.cx, e.cy));
                r.add(new Iman("QUA", e.cx + rr, e.cy)); r.add(new Iman("QUA", e.cx, e.cy + rr));
                r.add(new Iman("QUA", e.cx - rr, e.cy)); r.add(new Iman("QUA", e.cx, e.cy - rr));
            }
        }
        if (contorno != null) {
            int n = contorno.length;
            for (int i = 0; i < n; i++) {
                double[] a = contorno[i], b = contorno[(i + 1) % n];
                r.add(new Iman("END", a[0], a[1]));
                if (Math.hypot(b[0] - a[0], b[1] - a[1]) > 1) r.add(new Iman("MID", (a[0] + b[0]) / 2, (a[1] + b[1]) / 2));
            }
            double[] bb = caja(contorno);
            r.add(new Iman("CEN", (bb[0] + bb[2]) / 2, (bb[1] + bb[3]) / 2));
        }
        return r;
    }

    /** La entidad más cerca del punto (o null). */
    Ent tocar(double px, double py, double tol) {
        Ent mejor = null;
        double m = tol;
        for (Ent e : ents) {
            double d = e.dist(px, py);
            if (d <= m) { m = d; mejor = e; }
        }
        return mejor;
    }

    // ---------------- figuras cerradas ----------------

    /** Cada figura cerrada como polígono. En «sueltas» quedan los puntos de las líneas que no cierran. */
    List<double[][]> lazos(List<double[]> sueltas) {
        ArrayList<double[][]> r = new ArrayList<>();
        for (Lazo l : cadenas(sueltas)) r.add(l.p);
        return r;
    }

    /** v9.2 · Figuras cerradas: rectángulos, círculos y cadenas de líneas y arcos punta con punta. */
    List<Lazo> cadenas(List<double[]> sueltas) {
        ArrayList<Lazo> r = new ArrayList<>();
        ArrayList<Ent> tramos = new ArrayList<>();
        for (Ent e : ents) {
            if (e.tipo == REC) { if (Math.abs(e.w) > 1e-6 && Math.abs(e.h) > 1e-6) { Lazo l = new Lazo(); l.p = e.esquinas(); l.ents.add(e); r.add(l); } }
            else if (e.tipo == CIR) { if (e.d > 1e-6) { Lazo l = new Lazo(); l.p = circulo(e.cx, e.cy, e.d / 2, 48); l.ents.add(e); r.add(l); } }
            else if (e.tipo == ARC) { if (e.d > 1e-6) tramos.add(e); }
            else if (e.largo() > 1e-6) tramos.add(e);
        }
        final double tol = 0.05;
        boolean[] usada = new boolean[tramos.size()];
        for (int i = 0; i < tramos.size(); i++) {
            if (usada[i]) continue;
            Lazo lz = new Lazo();
            ArrayList<double[]> pts = new ArrayList<>(java.util.Arrays.asList(tramos.get(i).traza()));
            usada[i] = true;
            lz.ents.add(tramos.get(i));
            boolean cerro = false;
            while (true) {
                double[] fin = pts.get(pts.size() - 1);
                if (pts.size() >= 3 && Math.hypot(fin[0] - pts.get(0)[0], fin[1] - pts.get(0)[1]) < tol) { pts.remove(pts.size() - 1); cerro = true; break; }
                int sig = -1; boolean al = false;
                for (int j = 0; j < tramos.size(); j++) {
                    if (usada[j]) continue;
                    double[][] t = tramos.get(j).traza();
                    if (Math.hypot(t[0][0] - fin[0], t[0][1] - fin[1]) < tol) { sig = j; al = false; break; }
                    if (Math.hypot(t[t.length - 1][0] - fin[0], t[t.length - 1][1] - fin[1]) < tol) { sig = j; al = true; break; }
                }
                if (sig < 0) break;
                usada[sig] = true;
                lz.ents.add(tramos.get(sig));
                double[][] t = tramos.get(sig).traza();
                if (al) for (int k = t.length - 2; k >= 0; k--) pts.add(t[k]);
                else for (int k = 1; k < t.length; k++) pts.add(t[k]);
            }
            if (cerro && pts.size() >= 3) { lz.p = pts.toArray(new double[0][]); r.add(lz); }
            else if (sueltas != null) { sueltas.add(pts.get(0)); sueltas.add(pts.get(pts.size() - 1)); }
        }
        return r;
    }

    // ---------------- utilidades ----------------

    static double[][] circulo(double cx, double cy, double r, int n) {
        double[][] p = new double[n][];
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            p[i] = new double[]{cx + r * Math.cos(a), cy + r * Math.sin(a)};
        }
        return p;
    }

    static double area(double[][] p) {
        double a = 0;
        for (int i = 0; i < p.length; i++) {
            double[] u = p[i], v = p[(i + 1) % p.length];
            a += u[0] * v[1] - v[0] * u[1];
        }
        return a / 2;
    }

    static double[][] ccw(double[][] p) {
        if (area(p) >= 0) return p;
        double[][] q = new double[p.length][];
        for (int i = 0; i < p.length; i++) q[i] = p[p.length - 1 - i];
        return q;
    }

    static boolean dentro(double[][] p, double x, double y) {
        boolean in = false;
        for (int i = 0, j = p.length - 1; i < p.length; j = i++) {
            if ((p[i][1] > y) != (p[j][1] > y) && x < (p[j][0] - p[i][0]) * (y - p[i][1]) / (p[j][1] - p[i][1]) + p[i][0]) in = !in;
        }
        return in;
    }

    static double[] centroide(double[][] p) {
        double sx = 0, sy = 0;
        for (double[] q : p) { sx += q[0]; sy += q[1]; }
        return new double[]{sx / p.length, sy / p.length};
    }

    /** minX, minY, maxX, maxY */
    static double[] caja(double[][] p) {
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] q : p) {
            b[0] = Math.min(b[0], q[0]); b[1] = Math.min(b[1], q[1]);
            b[2] = Math.max(b[2], q[0]); b[3] = Math.max(b[3], q[1]);
        }
        return b;
    }

    static double distSeg(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
        double t = l2 < 1e-12 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / l2));
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    static double[] rot(double x, double y, double px, double py, double r) {
        double c = Math.cos(r), s = Math.sin(r), dx = x - px, dy = y - py;
        return new double[]{px + dx * c - dy * s, py + dx * s + dy * c};
    }

    // ---------------- archivo ----------------

    JSONObject json() throws Exception {
        JSONObject o = new JSONObject();
        JSONArray a = new JSONArray();
        for (Ent e : ents) a.put(e.json());
        o.put("ents", a);
        if (!dims.isEmpty()) {
            JSONArray ds = new JSONArray();
            for (Dim d : dims) {
                JSONObject q = new JSONObject();
                q.put("t", d.tipo);
                q.put("a", d.a == null ? -1 : ents.indexOf(d.a)); q.put("ka", d.ka);
                q.put("b", d.b == null ? -1 : ents.indexOf(d.b)); q.put("kb", d.kb);
                ds.put(q);
            }
            o.put("dims", ds);
        }
        return o;
    }

    static NBoceto deJson(JSONObject o) {
        NBoceto b = new NBoceto();
        JSONArray a = o == null ? null : o.optJSONArray("ents");
        if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject e = a.optJSONObject(i); if (e != null) b.ents.add(Ent.deJson(e)); }
        JSONArray ds = o == null ? null : o.optJSONArray("dims");
        if (ds != null) for (int i = 0; i < ds.length(); i++) {
            JSONObject q = ds.optJSONObject(i);
            if (q == null) continue;
            int ia = q.optInt("a", -1), ib = q.optInt("b", -1);
            Ent ea = ia >= 0 && ia < b.ents.size() ? b.ents.get(ia) : null, eb = ib >= 0 && ib < b.ents.size() ? b.ents.get(ib) : null;
            int t = q.optInt("t");
            if ((t == D_ANG || t == D_RAD || t == D_DIA) && ea == null) continue;
            if (t == D_ANG && eb == null) continue;
            b.dims.add(new Dim(t, ea, q.optInt("ka"), eb, q.optInt("kb")));
        }
        return b;
    }

    /** Número bonito: 300, 9.52, 12.5 */
    static String n(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return String.valueOf((long) Math.rint(v));
        String s = String.format(java.util.Locale.US, "%.2f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
