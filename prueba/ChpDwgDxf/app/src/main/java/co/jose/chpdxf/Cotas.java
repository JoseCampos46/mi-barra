package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** Las cotas de una matriz: van en la capa COTAS, azul y apagada. */
public final class Cotas {
    private Cotas() { }

    /** Cota derecha entre dos puntos, medida en el rumbo a; (px, py) = por donde pasa su línea. */
    static List<Trazo> lineal(double x1, double y1, double x2, double y2, double a, double px, double py, String t, double h) {
        List<Trazo> l = new ArrayList<>(); double c = Math.cos(a), s = Math.sin(a), u1 = (x1 - px) * c + (y1 - py) * s, u2 = (x2 - px) * c + (y2 - py) * s; if (u1 > u2) { double q = u1; u1 = u2; u2 = q; q = x1; x1 = x2; x2 = q; q = y1; y1 = y2; y2 = q; }
        double ax = px + u1 * c, ay = py + u1 * s, bx = px + u2 * c, by = py + u2 * s, f = h, g = f * 0.18; l.add(Trazo.linea(ax, ay, bx, by));
        guia(l, x1, y1, ax, ay, h); guia(l, x2, y2, bx, by, h); boolean cabe = u2 - u1 > 2.4 * f; double k = cabe ? 1 : -1;
        l.add(Trazo.relleno(ax, ay, ax + k * f * c - g * s, ay + k * f * s + g * c, ax + k * f * c + g * s, ay + k * f * s - g * c)); l.add(Trazo.relleno(bx, by, bx - k * f * c - g * s, by - k * f * s + g * c, bx - k * f * c + g * s, by - k * f * s - g * c));
        if (!cabe) { l.add(Trazo.linea(ax - 2 * f * c, ay - 2 * f * s, ax, ay)); l.add(Trazo.linea(bx, by, bx + 2 * f * c, by + 2 * f * s)); }
        double r = a; while (r > Math.PI / 2 + 1e-6) r -= Math.PI; while (r <= -Math.PI / 2 + 1e-6) r += Math.PI;
        l.add(Trazo.letrero(t, (ax + bx) / 2 - Math.sin(r) * h * 0.95, (ay + by) / 2 + Math.cos(r) * h * 0.95, h, r)); return l;
    }
    private static void guia(List<Trazo> l, double x, double y, double a, double b, double h) { double d = Math.hypot(a - x, b - y); if (d < h * 0.5) return; double c = (a - x) / d, s = (b - y) / d; l.add(Trazo.linea(x + c * h * 0.35, y + s * h * 0.35, a + c * h * 0.5, b + s * h * 0.5)); }

    /** Cuando el plano no trae cotas: el ancho arriba y el alto a la izquierda. */
    public static List<Trazo> deCaja(double[] c) {
        double w = c[2] - c[0], a = c[3] - c[1], h = Math.max(0.4, Math.max(w, a) / 17); List<Trazo> l = new ArrayList<>(lineal(c[0], c[3], c[2], c[3], 0, 0, c[3] + 2.2 * h, Montaje.num(w), h));
        l.addAll(lineal(c[0], c[1], c[0], c[3], Math.PI / 2, c[0] - 2.2 * h, 0, Montaje.num(a), h)); return l;
    }

    /** Lo que se ve de una cota del plano; vacío si no se puede saber. */
    static List<Trazo> de(Plano p, Plano.Ent e, Completo c) {
        List<Trazo> l = new ArrayList<>(); Plano.Blo b = p.bloques.get(e.nom);
        if (b != null) for (Plano.Ent x : b.e) if (!x.capa.equalsIgnoreCase("DEFPOINTS") && !x.tipo.equals("POINT")) c.poner(x, M.nada(), l, 0, e.capa, 5, -1, 0);
        if (l.isEmpty() && (e.band & 7) <= 1 && (e.hayq & 3) == 3) { double a = (e.band & 7) == 1 ? Math.atan2(e.q[3] - e.q[1], e.q[2] - e.q[0]) : Math.toRadians(e.a1), m = Math.abs((e.q[2] - e.q[0]) * Math.cos(a) + (e.q[3] - e.q[1]) * Math.sin(a)); l.addAll(lineal(e.q[0], e.q[1], e.q[2], e.q[3], a, e.x, e.y, e.txt.isEmpty() || e.txt.contains("<>") ? Montaje.num(m) : Completo.renglones(e.txt).get(0), Math.max(0.5, p.flecha * (p.escCota > 0 ? p.escCota : 1)))); }
        for (Trazo t : l) { t.guiones = null; t.grosor = 0; } return l;
    }

    /** Los puntos que mide la cota (no por dónde pasa su línea). */
    static double[] puntos(Plano.Ent e) {
        int t = e.band & 7; if (t == 3) return new double[]{e.x, e.y, e.q[4], e.q[5]}; if (t == 4) return new double[]{e.q[4], e.q[5]}; if (t == 6) return new double[]{e.q[0], e.q[1]};
        return (e.hayq & 3) == 3 ? new double[]{e.q[0], e.q[1], e.q[2], e.q[3]} : new double[0];
    }
}
