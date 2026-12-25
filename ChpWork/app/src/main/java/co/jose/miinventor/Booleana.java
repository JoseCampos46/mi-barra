package co.jose.miinventor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * v9.0 · UNION, SUBTRACT e INTERSECT de dos figuras cerradas del boceto (como en AutoCAD).
 * Método de franjas: se corta el plano en franjas verticales donde no se cruza nada; en cada franja
 * se ve qué queda adentro, y luego se juntan los bordes en figuras cerradas (sin la línea del medio).
 */
final class Booleana {

    static final int UNION = 0, RESTA = 1, CRUCE = 2;
    private static final double EPS = 1e-7;

    private Booleana() { }

    private static final class Seg {
        final double xa, ya, xb, yb; final int dueno;
        Seg(double xa, double ya, double xb, double yb, int d) {
            if (xa <= xb) { this.xa = xa; this.ya = ya; this.xb = xb; this.yb = yb; }
            else { this.xa = xb; this.ya = yb; this.xb = xa; this.yb = ya; }
            dueno = d;
        }
        boolean vertical() { return Math.abs(xb - xa) < EPS; }
        double y(double x) { return ya + (yb - ya) * (x - xa) / (xb - xa); }
    }

    /** Resultado: figuras cerradas (las de afuera al derecho; los huecos al revés). */
    static List<double[][]> operar(double[][] A, double[][] B, int op) {
        ArrayList<Seg> segs = new ArrayList<>();
        agregar(segs, A, 0);
        agregar(segs, B, 1);
        // cortes: todas las x de las puntas y de los cruces
        ArrayList<Double> xs = new ArrayList<>();
        for (double[] p : A) xs.add(p[0]);
        for (double[] p : B) xs.add(p[0]);
        for (int i = 0; i < segs.size(); i++)
            for (int j = i + 1; j < segs.size(); j++) {
                double[] q = cruce(segs.get(i), segs.get(j));
                if (q != null) xs.add(q[0]);
            }
        Collections.sort(xs);
        ArrayList<Double> cx = new ArrayList<>();
        for (double x : xs) if (cx.isEmpty() || x - cx.get(cx.size() - 1) > 1e-6) cx.add(x);

        ArrayList<double[]> bordes = new ArrayList<>();   // {x1,y1,x2,y2}
        List<double[]> anterior = new ArrayList<>();       // intervalos de la franja de la izquierda, en su x final
        for (int i = 0; i + 1 < cx.size(); i++) {
            double x0 = cx.get(i), x1 = cx.get(i + 1), xm = (x0 + x1) / 2;
            List<Seg[]> iv = intervalos(segs, x0, x1, xm, op);
            ArrayList<double[]> izq = new ArrayList<>(), der = new ArrayList<>();
            for (Seg[] s : iv) {
                double b0 = s[0].y(x0), b1 = s[0].y(x1), t0 = s[1].y(x0), t1 = s[1].y(x1);
                bordes.add(new double[]{x0, b0, x1, b1});     // abajo: de izquierda a derecha
                bordes.add(new double[]{x1, t1, x0, t0});     // arriba: de derecha a izquierda
                izq.add(new double[]{b0, t0});
                der.add(new double[]{b1, t1});
            }
            verticales(bordes, x0, anterior, izq);
            anterior = der;
        }
        if (!cx.isEmpty()) verticales(bordes, cx.get(cx.size() - 1), anterior, new ArrayList<>());
        return encadenar(bordes);
    }

    private static void agregar(List<Seg> segs, double[][] p, int d) {
        for (int i = 0; i < p.length; i++) {
            double[] a = p[i], b = p[(i + 1) % p.length];
            if (Math.hypot(b[0] - a[0], b[1] - a[1]) > EPS) segs.add(new Seg(a[0], a[1], b[0], b[1], d));
        }
    }

    private static double[] cruce(Seg s, Seg t) {
        double dx1 = s.xb - s.xa, dy1 = s.yb - s.ya, dx2 = t.xb - t.xa, dy2 = t.yb - t.ya;
        double den = dx1 * dy2 - dy1 * dx2;
        if (Math.abs(den) < 1e-12) return null;
        double u = ((t.xa - s.xa) * dy2 - (t.ya - s.ya) * dx2) / den;
        double v = ((t.xa - s.xa) * dy1 - (t.ya - s.ya) * dx1) / den;
        if (u < -1e-9 || u > 1 + 1e-9 || v < -1e-9 || v > 1 + 1e-9) return null;
        return new double[]{s.xa + u * dx1, s.ya + u * dy1};
    }

    /** En la franja: pares {abajo, arriba} de lo que queda adentro según la operación. */
    private static List<Seg[]> intervalos(List<Seg> segs, double x0, double x1, double xm, int op) {
        ArrayList<Seg> c = new ArrayList<>();
        for (Seg s : segs) if (!s.vertical() && s.xa <= x0 + 1e-6 && s.xb >= x1 - 1e-6) c.add(s);
        c.sort((p, q) -> Double.compare(p.y(xm), q.y(xm)));
        ArrayList<Seg[]> r = new ArrayList<>();
        boolean inA = false, inB = false, dentro = false;
        Seg abajo = null;
        int i = 0;
        while (i < c.size()) {
            double y = c.get(i).y(xm);
            int j = i;
            Seg rep = c.get(i);
            while (j < c.size() && Math.abs(c.get(j).y(xm) - y) < EPS) {
                if (c.get(j).dueno == 0) inA = !inA; else inB = !inB;
                j++;
            }
            boolean ahora = op == UNION ? (inA || inB) : op == RESTA ? (inA && !inB) : (inA && inB);
            if (ahora && !dentro) abajo = rep;
            else if (!ahora && dentro && abajo != null) r.add(new Seg[]{abajo, rep});
            dentro = ahora;
            i = j;
        }
        return r;
    }

    /** Bordes verticales en x: donde la izquierda y la derecha no coinciden. */
    private static void verticales(List<double[]> bordes, double x, List<double[]> izq, List<double[]> der) {
        ArrayList<Double> ys = new ArrayList<>();
        for (double[] v : izq) { ys.add(v[0]); ys.add(v[1]); }
        for (double[] v : der) { ys.add(v[0]); ys.add(v[1]); }
        Collections.sort(ys);
        double y0 = 0; int tipo0 = 0; boolean abierto = false;
        for (int i = 0; i + 1 < ys.size(); i++) {
            double a = ys.get(i), b = ys.get(i + 1);
            if (b - a < 1e-9) continue;
            double m = (a + b) / 2;
            boolean l = cubre(izq, m), rr = cubre(der, m);
            int t = l == rr ? 0 : l ? 1 : -1;          // 1: adentro a la izquierda (sube) · -1: adentro a la derecha (baja)
            if (abierto && t != tipo0) { cerrarVertical(bordes, x, y0, a, tipo0); abierto = false; }
            if (!abierto && t != 0) { y0 = a; tipo0 = t; abierto = true; }
        }
        if (abierto && !ys.isEmpty()) cerrarVertical(bordes, x, y0, ys.get(ys.size() - 1), tipo0);
    }

    private static void cerrarVertical(List<double[]> bordes, double x, double y0, double y1, int t) {
        if (y1 - y0 < 1e-9) return;
        if (t > 0) bordes.add(new double[]{x, y0, x, y1}); else bordes.add(new double[]{x, y1, x, y0});
    }

    private static boolean cubre(List<double[]> iv, double y) {
        for (double[] v : iv) if (y > v[0] && y < v[1]) return true;
        return false;
    }

    /** Junta los bordes punta con punta en figuras cerradas y quita los puntos que sobran en línea recta. */
    private static List<double[][]> encadenar(List<double[]> bordes) {
        ArrayList<double[]> e = new ArrayList<>();
        for (double[] b : bordes) if (Math.hypot(b[2] - b[0], b[3] - b[1]) > 1e-7) e.add(b);
        boolean[] usado = new boolean[e.size()];
        ArrayList<double[][]> r = new ArrayList<>();
        for (int i = 0; i < e.size(); i++) {
            if (usado[i]) continue;
            ArrayList<double[]> pts = new ArrayList<>();
            double[] ini = {e.get(i)[0], e.get(i)[1]};
            int act = i;
            int vueltas = 0;
            while (act >= 0 && vueltas++ < 100000) {
                usado[act] = true;
                double[] s = e.get(act);
                pts.add(new double[]{s[0], s[1]});
                double fx = s[2], fy = s[3];
                if (Math.hypot(fx - ini[0], fy - ini[1]) < 1e-5) break;
                int sig = -1;
                for (int j = 0; j < e.size(); j++) {
                    if (usado[j]) continue;
                    if (Math.hypot(e.get(j)[0] - fx, e.get(j)[1] - fy) < 1e-5) { sig = j; break; }
                }
                act = sig;
            }
            double[][] p = limpiar(pts);
            if (p.length >= 3 && Math.abs(NBoceto.area(p)) > 1e-6) r.add(p);
        }
        return r;
    }

    private static double[][] limpiar(List<double[]> pts) {
        ArrayList<double[]> q = new ArrayList<>(pts);
        boolean cambio = true;
        while (cambio && q.size() >= 3) {
            cambio = false;
            for (int i = 0; i < q.size(); i++) {
                double[] a = q.get((i - 1 + q.size()) % q.size()), b = q.get(i), c = q.get((i + 1) % q.size());
                double ux = b[0] - a[0], uy = b[1] - a[1], vx = c[0] - b[0], vy = c[1] - b[1];
                double lu = Math.hypot(ux, uy), lv = Math.hypot(vx, vy);
                boolean igual = lu < 1e-6;
                boolean recto = lu > 1e-9 && lv > 1e-9 && Math.abs(ux * vy - uy * vx) / (lu * lv) < 1e-6 && (ux * vx + uy * vy) > 0;
                if (igual || recto) { q.remove(i); cambio = true; break; }
            }
        }
        return q.toArray(new double[0][]);
    }

    /** ¿B queda completo adentro de A sin tocar el borde? (entonces SUBTRACT es un hueco, como un tubo) */
    static boolean adentro(double[][] A, double[][] B) {
        for (double[] p : B) if (!NBoceto.dentro(A, p[0], p[1])) return false;
        ArrayList<Seg> sa = new ArrayList<>(), sb = new ArrayList<>();
        agregar(sa, A, 0);
        agregar(sb, B, 1);
        for (Seg s : sa) for (Seg t : sb) if (cruce(s, t) != null) return false;
        return true;
    }
}
