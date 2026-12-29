package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** El achurado (HATCH) como lo trae el plano: relleno sólido o sus rayas, cortadas con el contorno. */
final class Achure {
    private final List<Object> c; private int i;
    private Achure(List<Object> c) { this.c = c; }
    private int k() { return i + 1 < c.size() ? (Integer) c.get(i) : -1; }
    private double d() { Object o = c.get(i + 1); i += 2; return o instanceof Double ? (Double) o : 0; }
    /** Avanza hasta ese código y lo lee. */
    private double lee(int q) { while (k() != q) { if (k() < 0) throw new IllegalStateException(); i += 2; } return d(); }

    static void de(Plano.Ent e, double[] m, List<Trazo> o) {
        Achure a = new Achure(e.crudo); if (e.ext < 0) m = M.por(m, new double[]{-1, 0, 0, 1, 0, 0}); boolean solido = a.lee(70) == 1; int n = (int) a.lee(91); List<double[]> l = new ArrayList<>(); for (int j = 0; j < n && j < 20000; j++) { double[] q = a.contorno(); if (q.length >= 6) l.add(q); } if (l.isEmpty()) return;
        if (solido) { int t = 0; int[] co = new int[l.size()]; for (int j = 0; j < co.length; j++) { co[j] = t; t += l.get(j).length; } double[] z = new double[t]; for (int j = 0; j < co.length; j++) System.arraycopy(l.get(j), 0, z, co[j], l.get(j).length); Trazo r = Trazo.relleno(z); r.cortes = co; o.add(r.mover(m)); return; }
        int f = 0; try { f = (int) a.lee(78); } catch (RuntimeException x) { return; } int[] tope = {60000};
        for (int j = 0; j < f; j++) { double g = Math.toRadians(a.lee(53)), bx = a.lee(43), by = a.lee(44), ox = a.lee(45), oy = a.lee(46); double[] r = new double[(int) a.lee(79)]; for (int q = 0; q < r.length; q++) r[q] = a.lee(49); familia(l, g, bx, by, ox, oy, r, m, o, tope); }
    }

    private double[] contorno() {
        int b = (int) lee(92); List<Double> p = new ArrayList<>();
        if ((b & 2) != 0) {
            boolean pz = lee(72) != 0; lee(73); int n = (int) lee(93); double[] v = new double[3 * n]; for (int j = 0; j < n; j++) { v[3 * j] = lee(10); v[3 * j + 1] = lee(20); if (pz && k() == 42) v[3 * j + 2] = d(); }
            for (int j = 0; j < n; j++) { int s = (j + 1) % n; suma(p, Curva.panza(v[3 * j], v[3 * j + 1], v[3 * s], v[3 * s + 1], v[3 * j + 2]).puntos(0.12)); }
        } else {
            int n = (int) lee(93);
            for (int j = 0; j < n; j++) { int t = (int) lee(72); double[] q = null;
                if (t == 1) { double x = lee(10), y = lee(20), X = lee(11), Y = lee(21); q = new double[]{x, y, X, Y}; }
                else if (t == 2) { double x = lee(10), y = lee(20), r = lee(40), a = Math.toRadians(lee(50)), z = Math.toRadians(lee(51)); boolean ccw = lee(73) != 0; if (z <= a) z += 2 * Math.PI; q = ccw ? Curva.arco(x, y, r, a, z - a).puntos(0.12) : Curva.arco(x, y, r, -a, -(z - a)).puntos(0.12); }
                else if (t == 3) { double x = lee(10), y = lee(20), ax = lee(11), ay = lee(21), r = lee(40), a = Math.toRadians(lee(50)), z = Math.toRadians(lee(51)); boolean ccw = lee(73) != 0; if (z <= a) z += 2 * Math.PI; if (!ccw) { a = -a; z = -z; } q = new double[82]; for (int w = 0; w <= 40; w++) { double u = a + (z - a) * w / 40; q[2 * w] = x + ax * Math.cos(u) - ay * r * Math.sin(u); q[2 * w + 1] = y + ay * Math.cos(u) + ax * r * Math.sin(u); } }
                else if (t == 4) { Plano.Ent s = new Plano.Ent(); s.tipo = "SPLINE"; lee(94); boolean ra = lee(73) != 0; lee(74); int nk = (int) lee(95), nc = (int) lee(96); for (int w = 0; w < nk; w++) s.nudos.add(lee(40)); for (int w = 0; w < nc; w++) { s.ver(lee(10)); s.v[s.nv - 2] = lee(20); if (ra && k() == 42) s.pesos.add(d()); } List<Curva> l = Plano.tramos(s); q = new double[2 * l.size() + 2]; if (l.isEmpty()) continue; q[0] = l.get(0).x1; q[1] = l.get(0).y1; for (int w = 0; w < l.size(); w++) { q[2 * w + 2] = l.get(w).x2; q[2 * w + 3] = l.get(w).y2; } }
                if (q == null) continue; int z = p.size(); if (z >= 2 && q.length >= 4) { double x = p.get(z - 2), y = p.get(z - 1); int u = q.length; if (Math.hypot(q[u - 2] - x, q[u - 1] - y) < Math.hypot(q[0] - x, q[1] - y)) { double[] w = new double[u]; for (int s = 0; s < u; s += 2) { w[s] = q[u - 2 - s]; w[s + 1] = q[u - 1 - s]; } q = w; } } suma(p, q); }
        }
        double[] r = new double[p.size()]; for (int j = 0; j < r.length; j++) r[j] = p.get(j); return r;
    }
    private static void suma(List<Double> p, double[] q) { for (int j = 0; j + 1 < q.length; j += 2) { int z = p.size(); if (z >= 2 && Math.abs(p.get(z - 2) - q[j]) < 1e-9 && Math.abs(p.get(z - 1) - q[j + 1]) < 1e-9) continue; p.add(q[j]); p.add(q[j + 1]); } }

    private static void familia(List<double[]> l, double g, double bx, double by, double ox, double oy, double[] ra, double[] m, List<Trazo> o, int[] tope) {
        double c = Math.cos(g), s = Math.sin(g), paso = -ox * s + oy * c, corre = ox * c + oy * s, lo = 1e300, hi = -1e300; if (Math.abs(paso) < 1e-9) return; if (paso < 0) { paso = -paso; corre = -corre; }
        for (double[] q : l) for (int j = 0; j < q.length; j += 2) { double v = -(q[j] - bx) * s + (q[j + 1] - by) * c; lo = Math.min(lo, v); hi = Math.max(hi, v); }
        long a = (long) Math.ceil(lo / paso), b = (long) Math.floor(hi / paso); if (b - a > 6000) return; double t = 0; for (double r : ra) t += Math.abs(r); List<Double> x = new ArrayList<>();
        for (long n = a; n <= b; n++) {
            double v = n * paso + 1e-7 * paso; x.clear(); for (double[] q : l) for (int j = 0, z = q.length / 2; j < z; j++) { int w = (j + 1) % z; double u1 = (q[2 * j] - bx) * c + (q[2 * j + 1] - by) * s, v1 = -(q[2 * j] - bx) * s + (q[2 * j + 1] - by) * c, u2 = (q[2 * w] - bx) * c + (q[2 * w + 1] - by) * s, v2 = -(q[2 * w] - bx) * s + (q[2 * w + 1] - by) * c; if (v1 > v != v2 > v) x.add(u1 + (u2 - u1) * (v - v1) / (v2 - v1)); }
            java.util.Collections.sort(x);
            for (int j = 0; j + 1 < x.size(); j += 2) { double p = x.get(j), f = x.get(j + 1); if (f - p < 1e-9) continue;
                if (t < 1e-9 || (f - p) / t > 4000) { raya(o, m, bx, by, c, s, v, p, f, tope); continue; }
                double fase = n * corre, k = Math.floor((p - fase) / t) * t + fase; for (; k < f; k += t) { double u = k; for (double r : ra) { double e = u + Math.abs(r); if (r >= 0) { double A = Math.max(u, p), B = Math.min(e, f); if (r == 0 ? u >= p && u <= f : B > A) raya(o, m, bx, by, c, s, v, A, r == 0 ? A + t * 0.01 : B, tope); } u = e; } } }
        }
    }
    private static void raya(List<Trazo> o, double[] m, double bx, double by, double c, double s, double v, double a, double b, int[] tope) { if (tope[0]-- <= 0) return; o.add(Trazo.linea(bx + a * c - v * s, by + a * s + v * c, bx + b * c - v * s, by + b * s + v * c).mover(m)); }
}
