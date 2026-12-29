package co.jose.miinventor;

import java.util.ArrayList;
import java.util.List;

/**
 * v9.7 · OFFSET, TRIM y EXTEND como en AutoCAD.
 * Geometría sencilla: líneas, lados de rectángulo, círculos y arcos como "bordes" que cortan.
 */
final class Recorte {

    private Recorte() {}

    /** Un borde: segmento (tipo 0) o circunferencia (tipo 1, con arco opcional ga..gb). */
    static final class Borde {
        int tipo; double x1, y1, x2, y2, cx, cy, r, ga, gb; boolean arco;
    }

    static List<Borde> bordes(NBoceto b, NBoceto.Ent menos) {
        List<Borde> r = new ArrayList<>();
        for (NBoceto.Ent e : b.ents) {
            if (e == menos) continue;
            if (e.tipo == NBoceto.LIN) r.add(seg(e.x1, e.y1, e.x2, e.y2));
            else if (e.tipo == NBoceto.REC) {
                double[][] q = e.esquinas();
                for (int i = 0; i < 4; i++) r.add(seg(q[i][0], q[i][1], q[(i + 1) % 4][0], q[(i + 1) % 4][1]));
            } else {
                Borde k = new Borde();
                k.tipo = 1; k.cx = e.cx; k.cy = e.cy; k.r = e.d / 2;
                if (e.tipo == NBoceto.ARC) { k.arco = true; k.ga = e.ga; k.gb = e.gb; }
                r.add(k);
            }
        }
        if (b.contorno != null) for (int i = 0; i < b.contorno.length; i++) {
            double[] a = b.contorno[i], c = b.contorno[(i + 1) % b.contorno.length];
            r.add(seg(a[0], a[1], c[0], c[1]));
        }
        return r;
    }

    private static Borde seg(double a, double b, double c, double d) { Borde k = new Borde(); k.x1 = a; k.y1 = b; k.x2 = c; k.y2 = d; return k; }

    private static boolean enArco(Borde k, double x, double y) {
        if (!k.arco) return true;
        double g = Math.toDegrees(Math.atan2(y - k.cy, x - k.cx));
        double b = k.gb - k.ga; while (b <= 0) b += 360; while (b > 360) b -= 360;
        double t = g - k.ga; while (t < 0) t += 360; while (t >= 360) t -= 360;
        return t <= b + 1e-6;
    }

    /** Parámetros t (en la recta p + t·u, u unitario) donde la recta cruza los bordes. */
    static List<Double> cortesRecta(double px, double py, double ux, double uy, List<Borde> bs) {
        List<Double> r = new ArrayList<>();
        for (Borde k : bs) {
            if (k.tipo == 0) {
                double vx = k.x2 - k.x1, vy = k.y2 - k.y1;
                double den = ux * vy - uy * vx;
                if (Math.abs(den) < 1e-12) continue;
                double wx = k.x1 - px, wy = k.y1 - py;
                double t = (wx * vy - wy * vx) / den;
                double s = (wx * uy - wy * ux) / den;
                if (s >= -1e-9 && s <= 1 + 1e-9) r.add(t);
            } else {
                double fx = px - k.cx, fy = py - k.cy;
                double bb = fx * ux + fy * uy, cc = fx * fx + fy * fy - k.r * k.r;
                double disc = bb * bb - cc;
                if (disc < 0) continue;
                double sq = Math.sqrt(disc);
                for (double t : new double[]{-bb - sq, -bb + sq}) {
                    double x = px + t * ux, y = py + t * uy;
                    if (enArco(k, x, y)) r.add(t);
                }
            }
        }
        return r;
    }

    /** Ángulos (grados) donde la circunferencia (cx, cy, R) cruza los bordes. */
    static List<Double> cortesCirculo(double cx, double cy, double R, List<Borde> bs) {
        List<Double> r = new ArrayList<>();
        for (Borde k : bs) {
            if (k.tipo == 0) {
                double dx = k.x2 - k.x1, dy = k.y2 - k.y1, L = Math.hypot(dx, dy);
                if (L < 1e-12) continue;
                double ux = dx / L, uy = dy / L;
                double fx = k.x1 - cx, fy = k.y1 - cy;
                double bb = fx * ux + fy * uy, cc = fx * fx + fy * fy - R * R, disc = bb * bb - cc;
                if (disc < 0) continue;
                double sq = Math.sqrt(disc);
                for (double t : new double[]{-bb - sq, -bb + sq}) if (t >= -1e-9 && t <= L + 1e-9)
                    r.add(Math.toDegrees(Math.atan2(k.y1 + t * uy - cy, k.x1 + t * ux - cx)));
            } else {
                double dx = k.cx - cx, dy = k.cy - cy, d = Math.hypot(dx, dy);
                if (d < 1e-12 || d > R + k.r || d < Math.abs(R - k.r)) continue;
                double a = (R * R - k.r * k.r + d * d) / (2 * d), hh = Math.sqrt(Math.max(0, R * R - a * a));
                double mx = cx + a * dx / d, my = cy + a * dy / d;
                for (int sg = -1; sg <= 1; sg += 2) {
                    double x = mx + sg * hh * (-dy) / d, y = my + sg * hh * dx / d;
                    if (enArco(k, x, y)) r.add(Math.toDegrees(Math.atan2(y - cy, x - cx)));
                }
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ OFFSET

    /** Copia paralela a la distancia d, hacia el lado del punto (sx, sy). null si no se puede. */
    static NBoceto.Ent offset(NBoceto.Ent e, double d, double sx, double sy) {
        NBoceto.Ent c = e.copia();
        c.amX = false; c.amY = false; c.lkL = c.lkW = c.lkH = c.lkD = false; c.fil = false;
        if (e.tipo == NBoceto.LIN) {
            double dx = e.x2 - e.x1, dy = e.y2 - e.y1, L = Math.hypot(dx, dy);
            if (L < 1e-9) return null;
            double nx = -dy / L, ny = dx / L;
            double lado = (sx - e.x1) * nx + (sy - e.y1) * ny >= 0 ? 1 : -1;
            c.mover(nx * d * lado, ny * d * lado);
            return c;
        }
        if (e.tipo == NBoceto.CIR || e.tipo == NBoceto.ARC) {
            double R = e.d / 2, fuera = Math.hypot(sx - e.cx, sy - e.cy) >= R ? 1 : -1;
            double nr = R + fuera * d;
            if (nr <= 1e-6) return null;
            c.d = 2 * nr;
            return c;
        }
        // rectángulo: afuera crece, adentro se achica (por los 4 lados)
        double[][] q = e.esquinas();
        boolean adentro = dentro(q, sx, sy);
        double k = adentro ? -d : d;
        double sw = Math.signum(e.w == 0 ? 1 : e.w), sh = Math.signum(e.h == 0 ? 1 : e.h);
        double nw = Math.abs(e.w) + 2 * k, nh = Math.abs(e.h) + 2 * k;
        if (nw <= 1e-6 || nh <= 1e-6) return null;
        double r = Math.toRadians(e.ang), co = Math.cos(r), si = Math.sin(r);
        // la esquina se corre -k en la dirección del ancho y -k en la del alto (con su signo)
        double ox = -k * sw, oy = -k * sh;
        c.x = e.x + ox * co - oy * si;
        c.y = e.y + ox * si + oy * co;
        c.w = sw * nw; c.h = sh * nh;
        return c;
    }

    private static boolean dentro(double[][] q, double x, double y) {
        boolean in = false;
        for (int i = 0, j = q.length - 1; i < q.length; j = i++)
            if ((q[i][1] > y) != (q[j][1] > y) && x < (q[j][0] - q[i][0]) * (y - q[i][1]) / (q[j][1] - q[i][1]) + q[i][0]) in = !in;
        return in;
    }

    // ------------------------------------------------------------------ TRIM

    /**
     * Corta el pedazo tocado. Devuelve las piezas que quedan (0, 1 o 2) o null si no cruza con nada.
     * Línea → 0..2 líneas. Círculo → 1 arco. Arco → 0..2 arcos.
     */
    static List<NBoceto.Ent> trim(NBoceto b, NBoceto.Ent e, double tx, double ty) {
        List<Borde> bs = bordes(b, e);
        List<NBoceto.Ent> r = new ArrayList<>();
        if (e.tipo == NBoceto.LIN) {
            double dx = e.x2 - e.x1, dy = e.y2 - e.y1, L = Math.hypot(dx, dy);
            if (L < 1e-9) return null;
            double ux = dx / L, uy = dy / L;
            double tt = (tx - e.x1) * ux + (ty - e.y1) * uy;
            double a = -1, c = Double.MAX_VALUE;
            boolean hay = false;
            for (double t : cortesRecta(e.x1, e.y1, ux, uy, bs)) {
                if (t <= 1e-6 || t >= L - 1e-6) continue;
                hay = true;
                if (t < tt && t > a) a = t;
                if (t > tt && t < c) c = t;
            }
            if (!hay) return null;
            if (a > 0) r.add(NBoceto.Ent.linea(e.x1, e.y1, e.x1 + ux * a, e.y1 + uy * a));
            if (c < L) r.add(NBoceto.Ent.linea(e.x1 + ux * c, e.y1 + uy * c, e.x2, e.y2));
            return r;
        }
        if (e.tipo == NBoceto.CIR || e.tipo == NBoceto.ARC) {
            double R = e.d / 2;
            double gt = Math.toDegrees(Math.atan2(ty - e.cy, tx - e.cx));
            double ini = e.tipo == NBoceto.ARC ? e.ga : gt, bar = e.tipo == NBoceto.ARC ? e.barrido() : 360;
            List<Double> cs = new ArrayList<>();
            for (double g : cortesCirculo(e.cx, e.cy, R, bs)) {
                double t = g - ini; while (t < 0) t += 360; while (t >= 360) t -= 360;
                if (t > 1e-4 && t < bar - 1e-4) cs.add(t);
            }
            if (cs.isEmpty()) return null;
            if (e.tipo == NBoceto.CIR) {
                if (cs.size() < 2) return null;
                // queda el arco que NO tiene el punto tocado: del último corte (antes de volver al toque) al primero
                double p = Double.MAX_VALUE, u = -1;
                for (double t : cs) { if (t < p) p = t; if (t > u) u = t; }
                r.add(NBoceto.Ent.arco(e.cx, e.cy, R, gt + p, gt + u));
                return r;
            }
            double tt = gt - ini; while (tt < 0) tt += 360; while (tt >= 360) tt -= 360;
            double a = -1, c = Double.MAX_VALUE;
            for (double t : cs) { if (t < tt && t > a) a = t; if (t > tt && t < c) c = t; }
            if (a > 0) r.add(NBoceto.Ent.arco(e.cx, e.cy, R, ini, ini + a));
            if (c < bar) r.add(NBoceto.Ent.arco(e.cx, e.cy, R, ini + c, ini + bar));
            return r;
        }
        return null;   // rectángulo: primero hay que separarlo en líneas
    }

    // ------------------------------------------------------------------ EXTEND

    /** Alarga la punta más cercana al toque hasta el primer borde que encuentre. false si no hay nada adelante. */
    static boolean extend(NBoceto b, NBoceto.Ent e, double tx, double ty) {
        if (e.tipo != NBoceto.LIN) return false;
        boolean p2 = Math.hypot(tx - e.x2, ty - e.y2) <= Math.hypot(tx - e.x1, ty - e.y1);
        double ox = p2 ? e.x2 : e.x1, oy = p2 ? e.y2 : e.y1, fx = p2 ? e.x1 : e.x2, fy = p2 ? e.y1 : e.y2;
        double dx = ox - fx, dy = oy - fy, L = Math.hypot(dx, dy);
        if (L < 1e-9) return false;
        double ux = dx / L, uy = dy / L, best = Double.MAX_VALUE;
        for (double t : cortesRecta(ox, oy, ux, uy, bordes(b, e))) if (t > 1e-6 && t < best) best = t;
        if (best == Double.MAX_VALUE) return false;
        double nx = ox + ux * best, ny = oy + uy * best;
        if (p2) { e.x2 = nx; e.y2 = ny; } else { e.x1 = nx; e.y1 = ny; }
        e.lkL = false;
        return true;
    }

    /** Rectángulo → 4 líneas (para poder cortar un lado). */
    static List<NBoceto.Ent> explotar(NBoceto.Ent e) {
        List<NBoceto.Ent> r = new ArrayList<>();
        double[][] q = e.esquinas();
        for (int i = 0; i < 4; i++) r.add(NBoceto.Ent.linea(q[i][0], q[i][1], q[(i + 1) % 4][0], q[(i + 1) % 4][1]));
        return r;
    }
}
