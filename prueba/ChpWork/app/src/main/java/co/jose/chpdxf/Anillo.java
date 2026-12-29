package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Una cadena de tramos pegados punta con punta; cerrada = contorno de una pieza. */
public final class Anillo {
    public final List<Curva> tramos = new ArrayList<>();
    public boolean cerrado;
    public String capa = "0";
    private double[] q;

    public double[] puntos() {
        if (q != null) return q;
        ArrayList<double[]> l = new ArrayList<>(); int n = 2;
        for (Curva c : tramos) { double[] p = c.puntos(0.12); l.add(p); n += p.length - 2; }
        double[] o = new double[tramos.isEmpty() ? 0 : n]; int k = 0;
        for (int i = 0; i < l.size(); i++) { double[] p = l.get(i); int d = i == 0 ? 0 : 2; System.arraycopy(p, d, o, k, p.length - d); k += p.length - d; }
        return q = o;
    }

    public double area() {
        double[] p = puntos(); double a = 0; int n = p.length / 2;
        for (int i = 0; i < n; i++) { int j = (i + 1) % n; a += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1]; }
        return Math.abs(a) / 2;
    }

    public boolean adentro(double x, double y) { return cruces(puntos(), x, y); }

    static boolean cruces(double[] p, double x, double y) {
        boolean d = false; int n = p.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++)
            if ((p[2 * i + 1] > y) != (p[2 * j + 1] > y) && x < (p[2 * j] - p[2 * i]) * (y - p[2 * i + 1]) / (p[2 * j + 1] - p[2 * i + 1]) + p[2 * i]) d = !d;
        return d;
    }

    /** ¿Es un rectángulo de 4 lados derechos? Devuelve {cx, cy, ángulo del lado largo, largo, grueso} o null. */
    public double[] rectangulo() {
        if (!cerrado) return null;
        double[] p = puntos(); ArrayList<double[]> v = new ArrayList<>(); int n = p.length / 2;
        for (Curva c : tramos) if (c.arco()) return null;
        for (int i = 0; i < n; i++) if (v.isEmpty() || Math.hypot(v.get(v.size() - 1)[0] - p[2 * i], v.get(v.size() - 1)[1] - p[2 * i + 1]) > 0.02) v.add(new double[]{p[2 * i], p[2 * i + 1]});
        if (v.size() > 1 && Math.hypot(v.get(0)[0] - v.get(v.size() - 1)[0], v.get(0)[1] - v.get(v.size() - 1)[1]) < 0.02) v.remove(v.size() - 1);
        for (int i = 0; i < v.size() && v.size() > 4; i++) {   // puntos de sobra en la mitad de un lado
            double[] a = v.get((i + v.size() - 1) % v.size()), b = v.get(i), c = v.get((i + 1) % v.size());
            if (Math.abs((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])) < 1e-3 * Math.hypot(c[0] - a[0], c[1] - a[1])) { v.remove(i); i--; }
        }
        if (v.size() != 4) return null;
        double[] a = v.get(0), b = v.get(1), c = v.get(2), d = v.get(3);
        double l1 = Math.hypot(b[0] - a[0], b[1] - a[1]), l2 = Math.hypot(c[0] - b[0], c[1] - b[1]);
        if (Math.abs(a[0] + c[0] - b[0] - d[0]) > 0.05 || Math.abs(a[1] + c[1] - b[1] - d[1]) > 0.05) return null;
        if (Math.abs((b[0] - a[0]) * (c[0] - b[0]) + (b[1] - a[1]) * (c[1] - b[1])) > 0.01 * l1 * l2) return null;
        double an = l1 >= l2 ? Math.atan2(b[1] - a[1], b[0] - a[0]) : Math.atan2(c[1] - b[1], c[0] - b[0]);
        an = Math.atan(Math.tan(an)); if (Math.abs(Math.abs(an) - Math.PI / 2) < 1e-6) an = Math.PI / 2; if (Math.abs(an) < 1e-9) an = 0;
        return new double[]{(a[0] + c[0]) / 2, (a[1] + c[1]) / 2, an, Math.max(l1, l2), Math.min(l1, l2)};
    }

    public static double[] caja(Iterable<Anillo> l) {
        double[] b = {1e30, 1e30, -1e30, -1e30};
        for (Anillo a : l) { double[] p = a.puntos(); for (int i = 0; i + 1 < p.length; i += 2) meter(b, p[i], p[i + 1]); }
        return b;
    }
    public static void meter(double[] b, double x, double y) { b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.max(b[2], x); b[3] = Math.max(b[3], y); }

    // ---------------- unir tramos sueltos ----------------

    /** Une tramos punta con punta (tolerancia en mm). Donde se juntan más de dos, la cadena se corta. */
    public static List<Anillo> unir(List<Curva> cs, double tol) {
        Map<Long, List<Integer>> celdas = new HashMap<>(); List<double[]> nodos = new ArrayList<>(); int n = cs.size();
        int[] ini = new int[n], fin = new int[n]; List<List<Integer>> tocan = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Curva c = cs.get(i);
            ini[i] = nodo(c.x1, c.y1, tol, celdas, nodos, tocan); fin[i] = nodo(c.x2, c.y2, tol, celdas, nodos, tocan);
            tocan.get(ini[i]).add(i); tocan.get(fin[i]).add(i);
        }
        boolean[] usado = new boolean[n]; List<Anillo> out = new ArrayList<>();
        for (int vuelta = 0; vuelta < 2; vuelta++) for (int i = 0; i < n; i++) {
            if (usado[i]) continue;
            // primero las que tienen una punta suelta (o en un cruce); después los ciclos
            int desde = tocan.get(ini[i]).size() != 2 ? ini[i] : tocan.get(fin[i]).size() != 2 ? fin[i] : -1;
            if (vuelta == 0 && desde < 0) continue;
            if (desde < 0) desde = ini[i];
            Anillo a = new Anillo(); a.capa = cs.get(i).capa; int en = desde, t = i;
            while (true) {
                usado[t] = true; Curva c = cs.get(t);
                if (ini[t] == en) { a.tramos.add(c); en = fin[t]; } else { a.tramos.add(c.alReves()); en = ini[t]; }
                if (en == desde) { a.cerrado = true; break; }
                List<Integer> v = tocan.get(en); if (v.size() != 2) break;
                int s = v.get(0) == t ? v.get(1) : v.get(0); if (usado[s]) break; t = s;
            }
            out.add(a);
        }
        return out;
    }

    private static int nodo(double x, double y, double tol, Map<Long, List<Integer>> celdas, List<double[]> nodos, List<List<Integer>> tocan) {
        long i = (long) Math.floor(x / tol), j = (long) Math.floor(y / tol);
        for (long a = i - 1; a <= i + 1; a++) for (long b = j - 1; b <= j + 1; b++) {
            List<Integer> l = celdas.get(a * 1000003L + b);
            if (l != null) for (int k : l) if (Math.hypot(nodos.get(k)[0] - x, nodos.get(k)[1] - y) <= tol) return k;
        }
        nodos.add(new double[]{x, y}); tocan.add(new ArrayList<>());
        celdas.computeIfAbsent(i * 1000003L + j, z -> new ArrayList<>()).add(nodos.size() - 1);
        return nodos.size() - 1;
    }
}
