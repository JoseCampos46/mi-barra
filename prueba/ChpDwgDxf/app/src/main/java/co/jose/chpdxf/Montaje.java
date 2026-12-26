package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** Un plano ya entendido: sus bloques, dónde va cada uno y las líneas del fondo. */
public final class Montaje {
    public String nombre = "";
    public final List<Bloque> bloques = new ArrayList<>();
    public final List<Pieza> piezas = new ArrayList<>();
    public final List<Curva> fondo = new ArrayList<>();
    public final List<String> avisos = new ArrayList<>();
    public Taller taller;      // v1.3: no es null si es un plano de taller completo
    public boolean pulgadas;   // el archivo dice que está en pulgadas

    /** Un solo perfil: su archivo va sin relleno, listo para extruir. */
    public boolean solo() { return piezas.size() == 1 && taller == null; }

    public double[] caja() {
        double[] c = {1e30, 1e30, -1e30, -1e30};
        for (Pieza p : piezas) { double[] b = p.caja(); Anillo.meter(c, b[0], b[1]); Anillo.meter(c, b[2], b[3]); }
        if (taller != null) { double[] t = taller.caja(); if (t[0] <= t[2]) { Anillo.meter(c, t[0], t[1]); Anillo.meter(c, t[2], t[3]); } }
        if (c[0] > c[2]) return new double[]{0, 0, 1, 1};
        return c;
    }

    public Bloque bloque(String n) { for (Bloque b : bloques) if (b.nombre.equalsIgnoreCase(n)) return b; return null; }
    public int cuantas(Bloque b) { int n = 0; for (Pieza p : piezas) if (p.b == b) n++; return n; }

    static int orden(Bloque b) { return b.tipo == Bloque.VIDRIO || b.tipo == Bloque.MADERA || b.tipo == Bloque.CHAZO ? 0 : b.tipo == Bloque.EMPAQUE || b.tipo == Bloque.OTRO ? 1 : b.tipo == Bloque.PERFIL ? 2 : 3; }

    /** Las vistas del plano (grupos de piezas separados más de 40 mm), de izquierda a derecha: {x0,y0,x1,y1}. */
    public List<double[]> vistas() { List<double[]> l = new ArrayList<>(); for (Pieza p : piezas) l.add(p.caja()); return agrupar(l); }

    public static List<double[]> agrupar(List<double[]> cajas) {
        List<double[]> g = new ArrayList<>();
        for (double[] k : cajas) {
            double[] c = k.clone(); boolean junto = true;
            while (junto) {
                junto = false;
                for (int i = 0; i < g.size(); i++) { double[] o = g.get(i);
                    if (c[0] - 40 < o[2] && c[2] + 40 > o[0] && c[1] - 40 < o[3] && c[3] + 40 > o[1]) {
                        c = new double[]{Math.min(c[0], o[0]), Math.min(c[1], o[1]), Math.max(c[2], o[2]), Math.max(c[3], o[3])}; g.remove(i); junto = true; break; } }
            }
            g.add(c);
        }
        g.sort((a, b) -> Double.compare(a[0], b[0]));
        return g;
    }

    /** Qué pieza está en ese punto (la de más encima); con un margen para el dedo. */
    public Pieza en(double x, double y, double margen) {
        Pieza mejor = null; double dm = 1e30;
        for (Pieza p : piezas) {
            double[] c = p.caja(); if (x < c[0] - margen || x > c[2] + margen || y < c[1] - margen || y > c[3] + margen) continue;
            double[] i = M.alReves(p.m); double lx = M.x(i, x, y), ly = M.y(i, x, y), d;
            if (p.b.adentro(lx, ly)) d = -1 - orden(p.b); else { d = p.b.distancia(lx, ly) * Math.hypot(p.m[0], p.m[1]); if (d > margen) continue; }
            if (d < dm) { dm = d; mejor = p; }
        }
        return mejor;
    }

    /** Lo que atraviesa y agarra un tornillo, en palabras. */
    public String agarre(Pieza t) {
        if (t.b.tipo != Bloque.TORNILLO || t.b.largo <= 0) return "";
        java.util.LinkedHashMap<String, Integer> q = new java.util.LinkedHashMap<>(); int n = (int) (t.b.largo * 10);
        for (int i = 0; i < n; i++) { double u = (i + 0.5) / 10, x = t.b.cabX + t.b.dirX * u, y = t.b.cabY + t.b.dirY * u, X = M.x(t.m, x, y), Y = M.y(t.m, x, y);
            for (Pieza p : piezas) { if (p == t || p.b.tipo == Bloque.TORNILLO) continue; double[] v = M.alReves(p.m);
                if (p.b.adentro(M.x(v, X, Y), M.y(v, X, Y))) { q.merge(p.b.tipo == Bloque.PERFIL ? p.b.nombre : p.b.tipo == Bloque.CHAZO ? "el chazo" : p.b.titulo(), 1, Integer::sum); break; } } }
        StringBuilder s = new StringBuilder("Largo " + num(t.b.largo) + " mm");
        for (java.util.Map.Entry<String, Integer> e : q.entrySet()) if (e.getValue() >= 3) s.append(" · agarra ").append(num(e.getValue() / 10.0)).append(" mm en ").append(e.getKey());
        return s.toString();
    }

    /** 29.4 → «29,4»; 38.0 → «38». */
    public static String num(double v) { double r = Math.round(v * 10) / 10.0; return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r).replace('.', ','); }

    /** Pasa todo de pulgadas a milímetros. */
    public void escala(double f) {
        double[] e = {f, 0, 0, f, 0, 0};
        for (Bloque b : bloques) {
            List<Anillo> l = b.anillos;
            for (int i = 0; i < l.size(); i++) {
                Anillo n = new Anillo(); n.cerrado = l.get(i).cerrado; n.capa = l.get(i).capa;
                for (Curva c : l.get(i).tramos) n.tramos.addAll(c.mover(e));
                l.set(i, n);
            }
            List<Curva> m = new ArrayList<>(); for (Curva c : b.marcas) m.addAll(c.mover(e)); b.marcas.clear(); b.marcas.addAll(m);
            b.largo *= f; b.grueso *= f; b.cabX *= f; b.cabY *= f; b.cambio();
        }
        for (Pieza p : piezas) { p.m[4] *= f; p.m[5] *= f; }
        List<Curva> g = new ArrayList<>(); for (Curva c : fondo) g.addAll(c.mover(e)); fondo.clear(); fondo.addAll(g);
    }
}
