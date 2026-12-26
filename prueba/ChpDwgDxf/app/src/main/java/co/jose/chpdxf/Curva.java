package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** Un tramo: recta (a0 = NaN) de (x1,y1) a (x2,y2), o arco con centro, radio, inicio y barrido. */
public final class Curva {
    public double x1, y1, x2, y2, cx, cy, r, a0 = Double.NaN, giro;
    public String capa = "0";
    int grupo;   // tramos de una misma polilínea cerrada
    public String lt;   // v1.3: tipo de línea (null = continua)
    public int poli;    // v1.3: tramos de una misma polilínea, en orden (0 = suelta)
    Curva como(Curva o) { capa = o.capa; grupo = o.grupo; lt = o.lt; poli = o.poli; return this; }
    public boolean vuelta() { return arco() && Math.abs(giro) > 2 * Math.PI - 1e-6; }

    public boolean arco() { return !Double.isNaN(a0); }

    public static Curva recta(double x1, double y1, double x2, double y2) {
        Curva c = new Curva(); c.x1 = x1; c.y1 = y1; c.x2 = x2; c.y2 = y2; return c;
    }

    /** a0 y giro en radianes; giro positivo = contra el reloj. */
    public static Curva arco(double cx, double cy, double r, double a0, double giro) {
        Curva c = new Curva(); c.cx = cx; c.cy = cy; c.r = r; c.a0 = a0; c.giro = giro;
        c.x1 = cx + r * Math.cos(a0); c.y1 = cy + r * Math.sin(a0);
        c.x2 = cx + r * Math.cos(a0 + giro); c.y2 = cy + r * Math.sin(a0 + giro);
        return c;
    }

    /** Tramo de polilínea con «bulge» (la panza de AutoCAD): así las esquinas redondas no se enderezan. */
    public static Curva panza(double x1, double y1, double x2, double y2, double b) {
        double l = Math.hypot(x2 - x1, y2 - y1);
        if (Math.abs(b) < 1e-9 || l < 1e-9) return recta(x1, y1, x2, y2);
        double t = 4 * Math.atan(b), k = (1 - b * b) / (4 * b);
        double cx = (x1 + x2) / 2 - (y2 - y1) * k, cy = (y1 + y2) / 2 + (x2 - x1) * k;
        Curva c = arco(cx, cy, Math.hypot(x1 - cx, y1 - cy), Math.atan2(y1 - cy, x1 - cx), t);
        c.x1 = x1; c.y1 = y1; c.x2 = x2; c.y2 = y2;
        return c;
    }

    public Curva alReves() {
        Curva c = arco() ? arco(cx, cy, r, a0 + giro, -giro) : new Curva();
        c.x1 = x2; c.y1 = y2; c.x2 = x1; c.y2 = y1; c.como(this);
        return c;
    }

    public double largo() { return arco() ? Math.abs(giro) * r : Math.hypot(x2 - x1, y2 - y1); }

    /** Copia transformada por la matriz {a,b,c,d,e,f} (x' = a·x + c·y + e, y' = b·x + d·y + f). Los arcos con escala dispareja se parten en rectas. */
    public List<Curva> mover(double[] m) {
        List<Curva> o = new ArrayList<>();
        double sx = Math.hypot(m[0], m[1]), sy = Math.hypot(m[2], m[3]), det = m[0] * m[3] - m[1] * m[2];
        if (!arco()) {
            Curva c = recta(M.x(m, x1, y1), M.y(m, x1, y1), M.x(m, x2, y2), M.y(m, x2, y2)); c.como(this); o.add(c);
        } else if (Math.abs(sx - sy) < 1e-6 * Math.max(1, sx)) {
            double X = M.x(m, cx, cy), Y = M.y(m, cx, cy), px = M.x(m, x1, y1), py = M.y(m, x1, y1);
            Curva c = arco(X, Y, r * sx, Math.atan2(py - Y, px - X), det < 0 ? -giro : giro); c.como(this);
            c.x1 = px; c.y1 = py; c.x2 = M.x(m, x2, y2); c.y2 = M.y(m, x2, y2); o.add(c);
        } else {
            double[] q = puntos(0.1);
            for (int i = 0; i + 3 < q.length; i += 2) { Curva c = recta(M.x(m, q[i], q[i + 1]), M.y(m, q[i], q[i + 1]), M.x(m, q[i + 2], q[i + 3]), M.y(m, q[i + 2], q[i + 3])); c.como(this); o.add(c); }
        }
        return o;
    }

    /** Puntos x,y seguidos, de punta a punta. paso = radianes por pedacito de arco. */
    public double[] puntos(double paso) {
        if (!arco()) return new double[]{x1, y1, x2, y2};
        int n = Math.max(2, (int) Math.ceil(Math.abs(giro) / paso));
        double[] q = new double[2 * (n + 1)];
        for (int i = 0; i <= n; i++) { double a = a0 + giro * i / n; q[2 * i] = cx + r * Math.cos(a); q[2 * i + 1] = cy + r * Math.sin(a); }
        q[0] = x1; q[1] = y1; q[2 * n] = x2; q[2 * n + 1] = y2;
        return q;
    }
}
