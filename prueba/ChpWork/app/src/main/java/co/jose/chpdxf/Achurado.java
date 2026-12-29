package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** El achurado de cada material, en líneas {x1,y1,x2,y2,...} dentro de la pieza (un punto = línea de largo cero). */
final class Achurado {
    private Achurado() { }

    /** v10.2 · HATCH: 0 rayas a 45°, 1 cruzado, 2 punteado (concreto), 3 sólido. */
    static Grupo relleno(Bloque b, int como, double paso) {
        Grupo g = new Grupo(); g.clase = Grupo.ACHURADO; g.nombre = "Achurado"; double[] c = b.caja(); double lado = Math.max(c[2] - c[0], c[3] - c[1]); paso = Math.max(paso, lado / (como == 2 ? 60 : 700));
        if (como == 3) { int n = 0; for (Anillo a : b.anillos) n += a.puntos().length; double[] p = new double[n]; int[] k = new int[b.anillos.size()]; int i = 0, j = 0; for (Anillo a : b.anillos) { double[] q = a.puntos(); k[j++] = i; System.arraycopy(q, 0, p, i, q.length); i += q.length; } Trazo t = Trazo.relleno(p); t.cortes = k; t.color = 0; g.t.add(t); return g; }
        List<double[]> l = new ArrayList<>(); if (como == 2) puntos(b, paso, l); else { rayas(b, Math.PI / 4, paso, l); if (como == 1) rayas(b, -Math.PI / 4, paso, l); }
        for (double[] q : l) { if (q.length == 4 && q[0] == q[2] && q[1] == q[3]) q = new double[]{q[0], q[1], q[0] + paso * 0.06, q[1]}; Trazo t = Trazo.linea(q); t.color = 0; g.t.add(t); } return g;
    }

    static List<double[]> de(Bloque b) {
        List<double[]> o = new ArrayList<>();
        if (!b.cerrado()) return o;
        double[] c = b.caja(); double g = Math.min(c[2] - c[0], c[3] - c[1]);
        switch (b.tipo) {
            case Bloque.EMPAQUE: { double e = Math.max(0.6, Math.min(2, g * 0.28)); rayas(b, Math.PI / 4, e, o); rayas(b, -Math.PI / 4, e, o); break; }
            case Bloque.TUERCA: rayas(b, Math.PI / 4, Math.max(0.6, g * 0.16), o); break;
            case Bloque.CHAZO: puntos(b, Math.max(0.8, g * 0.17), o); break;
            case Bloque.VIDRIO: { double[] r = b.anillos.get(0).rectangulo(); if (r == null) { rayas(b, 0, Math.max(0.8, g / 6), o); break; }
                int n = r[4] < 5 ? 3 : 5; for (int i = 1; i <= n; i++) o.add(enRect(r, 0, r[4] * i / (n + 1), r[3], r[4] * i / (n + 1))); break; }
            case Bloque.MADERA: { double[] r = b.anillos.get(0).rectangulo(); if (r == null) rayas(b, 0, Math.max(0.8, g / 7), o); else vetas(r, o); break; }
            default: break;
        }
        return o;
    }

    private static double[] enRect(double[] r, double... uv) {
        double c = Math.cos(r[2]), s = Math.sin(r[2]); double[] o = new double[uv.length];
        for (int i = 0; i < uv.length; i += 2) { double u = uv[i] - r[3] / 2, v = uv[i + 1] - r[4] / 2; o[i] = r[0] + u * c - v * s; o[i + 1] = r[1] + u * s + v * c; }
        return o;
    }

    /** Vetas de pino: líneas largas que se abren alrededor de unos nudos. */
    private static void vetas(double[] r, List<double[]> o) {
        double L = r[3], G = r[4], e = G / 10; int nn = Math.max(1, (int) Math.round(L / (4.2 * G))); if (nn > 40) nn = 40;
        double[][] nudo = new double[nn][];
        for (int i = 0; i < nn; i++) nudo[i] = new double[]{L * (i + 0.5) / nn, G * (i % 2 == 0 ? 0.62 : 0.38)};
        int pasos = (int) Math.min(600, Math.ceil(L / (e * 0.8)));
        for (int j = 1; j < 8; j++) {
            double v0 = G * j / 8; double[] uv = new double[2 * (pasos + 1)];
            for (int i = 0; i <= pasos; i++) {
                double u = L * i / pasos, v = v0 + 0.18 * e * Math.sin(u / (5 * e) + j);
                for (double[] d : nudo) { double t = v0 - d[1], k = Math.exp(-Math.pow((u - d[0]) / (3.4 * e), 2)); v += (t >= 0 ? 1 : -1) * 1.5 * e * k * Math.exp(-Math.abs(t) / (2.6 * e)); }
                uv[2 * i] = u; uv[2 * i + 1] = Math.min(G * 0.97, Math.max(G * 0.03, v));
            }
            o.add(enRect(r, uv));
        }
        for (double[] d : nudo) for (double m = 1; m > 0.4; m -= 0.5) {
            double[] uv = new double[34];
            for (int i = 0; i <= 16; i++) { double a = Math.PI * 2 * i / 16; uv[2 * i] = d[0] + 1.9 * e * m * Math.cos(a); uv[2 * i + 1] = d[1] + 0.85 * e * m * Math.sin(a); }
            o.add(enRect(r, uv));
        }
    }

    /** Rayas a un ángulo, recortadas al contorno (par-impar: respeta los huecos). */
    private static void rayas(Bloque b, double ang, double paso, List<double[]> o) {
        double c = Math.cos(ang), s = Math.sin(ang), v0 = 1e30, v1 = -1e30;
        for (Anillo a : b.anillos) { double[] p = a.puntos(); for (int i = 0; i < p.length; i += 2) { double v = -p[i] * s + p[i + 1] * c; v0 = Math.min(v0, v); v1 = Math.max(v1, v); } }
        if ((v1 - v0) / paso > 1500) paso = (v1 - v0) / 1500;
        for (double v = Math.floor(v0 / paso) * paso + paso * 0.5; v < v1; v += paso) {
            double[] u = cortes(b, c, s, v);
            for (int i = 0; i + 1 < u.length; i += 2) if (u[i + 1] - u[i] > 1e-3) o.add(new double[]{u[i] * c - v * s, u[i] * s + v * c, u[i + 1] * c - v * s, u[i + 1] * s + v * c});
        }
    }

    private static double[] cortes(Bloque b, double c, double s, double v) {
        double[] u = new double[16]; int n = 0;
        for (Anillo a : b.anillos) {
            double[] p = a.puntos(); int k = p.length / 2;
            for (int i = 0; i < k; i++) {
                int j = (i + 1) % k; double va = -p[2 * i] * s + p[2 * i + 1] * c, vb = -p[2 * j] * s + p[2 * j + 1] * c;
                if ((va > v) == (vb > v)) continue;
                double ua = p[2 * i] * c + p[2 * i + 1] * s, ub = p[2 * j] * c + p[2 * j + 1] * s;
                if (n == u.length) u = Arrays.copyOf(u, n * 2);
                u[n++] = ua + (ub - ua) * (v - va) / (vb - va);
            }
        }
        u = Arrays.copyOf(u, n); Arrays.sort(u); return u;
    }

    private static void puntos(Bloque b, double e, List<double[]> o) {
        double[] c = b.caja(); int f = 0;
        for (double y = c[1] + e * 0.5; y < c[3]; y += e * 0.5, f++) for (double x = c[0] + e * (f % 2 == 0 ? 0.25 : 0.75); x < c[2]; x += e)
            if (o.size() < 4000 && b.adentro(x, y)) o.add(new double[]{x, y, x, y});
    }
}
