package co.jose.mibarra;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Versión 91: pasa un dibujo a mano alzada a líneas (sin internet y sin inventar medidas).
 * Entra la foto en grises; salen líneas, círculos, arcos y trazos sueltos en pixeles de esa foto.
 */
final class Lineas {
    static final int LINEA = 1, CIRCULO = 2, ARCO = 3, TRAZO = 4, TEXTO = 5;

    static final class Cosa {
        int tipo; double x1, y1, x2, y2;          // línea
        double cx, cy, r, a1, giro;               // círculo o arco: desde a1, «giro» radianes (con y hacia abajo)
        double[] p;                               // trazo: x,y,x,y…
        boolean letra;                            // parece parte de una letra o un número
        String texto = ""; double alto; boolean duda; // texto: x1,y1 abajo a la izquierda
        Cosa(int t) { tipo = t; }
        double largo() { return Math.hypot(x2 - x1, y2 - y1); }
        double[] caja() {
            if (tipo == LINEA) return new double[]{Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2)};
            if (tipo == CIRCULO || tipo == ARCO) return new double[]{cx - r, cy - r, cx + r, cy + r};
            if (tipo == TEXTO) return new double[]{x1, y1 - alto, x1 + Math.max(alto, texto.length() * alto * 0.6), y1 + alto * 0.2};
            double[] c = {1e9, 1e9, -1e9, -1e9};
            for (int i = 0; i + 1 < p.length; i += 2) { c[0] = Math.min(c[0], p[i]); c[1] = Math.min(c[1], p[i + 1]); c[2] = Math.max(c[2], p[i]); c[3] = Math.max(c[3], p[i + 1]); }
            return c;
        }
    }

    private Lineas() {}

    /** fuerza: 0 (solo lo bien marcado) a 100 (hasta lo más suave). enderezar: deja a escuadra lo que casi lo está. */
    static List<Cosa> sacar(int[] gris, int w, int h, int fuerza, boolean enderezar) { return sacar(gris, w, h, fuerza, enderezar, new double[1]); }

    /** giro[0]: cuánto se enderezó todo el dibujo (radianes, alrededor del centro). */
    static List<Cosa> sacar(int[] gris, int w, int h, int fuerza, boolean enderezar, double[] giro) {
        byte[] t = tinta(gris, w, h, fuerza);
        int m = Math.max(w, h);
        List<Cosa> puntos = limpiar(t, w, h, m);
        int[] grupo = new int[w * h];
        List<int[]> cajas = grupos(t, w, h, grupo);
        adelgazar(t, w, h);
        List<Cosa> r = new ArrayList<>();
        double tol = Math.max(3.5, m * 0.004), ancho = Math.max(4, m * 0.012);
        boolean[] esLetra = new boolean[cajas.size() + 1];
        for (int i = 0; i < cajas.size(); i++) { int[] c = cajas.get(i); int an = c[2] - c[0], al = c[3] - c[1], mn = Math.min(an, al), mx = Math.max(an, al); esLetra[i + 1] = mn < m * 0.042 && mx < m * 0.12 && !(mn < m * 0.012 && mx > m * 0.03); }
        for (List<double[]> cadena : cadenas(t, w, h, ancho, grupo, esLetra)) {
            double[] q = cadena.get(0);
            int k = grupo[(int) q[1] * w + (int) q[0]];
            for (int i = 1; k == 0 && i < cadena.size(); i++) { q = cadena.get(i); k = grupo[(int) q[1] * w + (int) q[0]]; }
            boolean letra = esLetra[k];
            if (letra) { Cosa z = new Cosa(TRAZO); z.p = simple(cadena, Math.max(1.2, m * 0.0012)); z.letra = true; r.add(z); }
            else partir(cadena, 0, cadena.size() - 1, tol, r, m, 0);
        }
        r.addAll(puntos);
        unir(r, m);
        if (enderezar) giro[0] = escuadra(r, w, h);
        esquinas(r, m);
        if (enderezar) { alinear(r, m); esquinas(r, m); }
        unir(r, m);
        for (int i = r.size() - 1; i >= 0; i--) if (r.get(i).tipo == LINEA && r.get(i).largo() < m * 0.008) r.remove(i);
        return r;
    }

    // ---------- la tinta ----------
    private static byte[] tinta(int[] g, int w, int h, int fuerza) {
        long[] s = new long[(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) { long f = 0; for (int x = 0; x < w; x++) { f += g[y * w + x]; s[(y + 1) * (w + 1) + x + 1] = s[y * (w + 1) + x + 1] + f; } }
        int r = Math.max(8, Math.max(w, h) / 40), borde = Math.max(2, Math.max(w, h) / 160);
        double k = 0.62 + 0.30 * Math.max(0, Math.min(100, fuerza)) / 100.0;
        byte[] t = new byte[w * h];
        for (int y = borde; y < h - borde; y++) for (int x = borde; x < w - borde; x++) {
            int x0 = Math.max(0, x - r), x1 = Math.min(w, x + r + 1), y0 = Math.max(0, y - r), y1 = Math.min(h, y + r + 1);
            double med = (s[y1 * (w + 1) + x1] - s[y0 * (w + 1) + x1] - s[y1 * (w + 1) + x0] + s[y0 * (w + 1) + x0]) / (double) ((x1 - x0) * (y1 - y0));
            if (g[y * w + x] < med * k) t[y * w + x] = 1;
        }
        // cierra huequitos de un pixel
        byte[] d = new byte[w * h], e = new byte[w * h];
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; if (t[i] + t[i - 1] + t[i + 1] + t[i - w] + t[i + w] > 0) d[i] = 1; }
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; if (d[i] + d[i - 1] + d[i + 1] + d[i - w] + d[i + w] == 5) e[i] = 1; }
        for (int i = 0; i < t.length; i++) if (t[i] != 0) e[i] = 1;
        return e;
    }

    /** Quita las motas; las que están al pie de una letra (el punto de «7.20», la i) se guardan aparte. */
    private static List<Cosa> limpiar(byte[] t, int w, int h, int m) {
        int[] grupo = new int[w * h]; List<int[]> cs = grupos(t, w, h, grupo); boolean[] mota = new boolean[cs.size()];
        for (int i = 0; i < mota.length; i++) { int[] c = cs.get(i); mota[i] = Math.max(c[2] - c[0], c[3] - c[1]) < m * 0.0065 || c[4] < 10; }
        List<Cosa> r = new ArrayList<>();
        for (int i = 0; i < mota.length; i++) {
            int[] c = cs.get(i); if (!mota[i] || c[4] < Math.max(6, m * 0.005)) continue; double x = (c[0] + c[2]) / 2.0, y = (c[1] + c[3]) / 2.0;
            for (int k = 0; k < mota.length; k++) {
                int[] q = cs.get(k); int an = q[2] - q[0], al = q[3] - q[1]; if (mota[k] || Math.max(an, al) > m * 0.05 || Math.max(an, al) < m * 0.01) continue;
                if (x > q[0] - al && x < q[2] + al && y > q[1] - al * 0.6 && y < q[3] + al * 0.4) { Cosa p = new Cosa(TRAZO); p.letra = true; p.p = new double[]{x - 1, y, x + 1, y}; r.add(p); break; }
            }
        }
        for (int i = 0; i < t.length; i++) if (grupo[i] > 0 && mota[grupo[i] - 1]) t[i] = 0;
        return r;
    }

    static double distancia(Cosa c, double x, double y) {
        if (c.tipo == LINEA) return seg(x, y, c.x1, c.y1, c.x2, c.y2);
        if (c.tipo == CIRCULO || c.tipo == ARCO) {
            double d = Math.abs(Math.hypot(x - c.cx, y - c.cy) - c.r); if (c.tipo == CIRCULO) return d;
            double a = Math.atan2(y - c.cy, x - c.cx) - c.a1, g = c.giro; if (g < 0) { a = -a; g = -g; } a = (a % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI); return a <= g + 0.15 || a > 2 * Math.PI - 0.15 ? d : 1e9;
        }
        if (c.tipo == TEXTO) { double[] b = c.caja(); return x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3] ? 0 : Math.hypot(Math.max(0, Math.max(b[0] - x, x - b[2])), Math.max(0, Math.max(b[1] - y, y - b[3]))); }
        double m = 1e9; for (int i = 0; i + 3 < c.p.length; i += 2) m = Math.min(m, seg(x, y, c.p[i], c.p[i + 1], c.p[i + 2], c.p[i + 3])); return m;
    }
    private static double seg(double x, double y, double ax, double ay, double bx, double by) { double vx = bx - ax, vy = by - ay, l = vx * vx + vy * vy, t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * vx + (y - ay) * vy) / l)); return Math.hypot(x - ax - t * vx, y - ay - t * vy); }

    /** Manchas separadas: {x0,y0,x1,y1,pixeles}. */
    private static List<int[]> grupos(byte[] t, int w, int h, int[] grupo) {
        List<int[]> r = new ArrayList<>(); int[] pila = new int[w * h];
        for (int s = 0; s < t.length; s++) {
            if (t[s] == 0 || grupo[s] != 0) continue;
            int n = 0, id = r.size() + 1; pila[n++] = s; grupo[s] = id; int[] c = {w, h, 0, 0, 0};
            while (n > 0) {
                int i = pila[--n], x = i % w, y = i / w;
                c[0] = Math.min(c[0], x); c[1] = Math.min(c[1], y); c[2] = Math.max(c[2], x); c[3] = Math.max(c[3], y); c[4]++;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int a = x + dx, b = y + dy; if (a < 0 || b < 0 || a >= w || b >= h) continue;
                    int j = b * w + a; if (t[j] != 0 && grupo[j] == 0) { grupo[j] = id; pila[n++] = j; }
                }
            }
            r.add(c);
        }
        return r;
    }

    /** Deja el trazo de un pixel de grueso (Zhang-Suen), revisando solo la tinta que queda. */
    private static void adelgazar(byte[] t, int w, int h) {
        int n = 0; int[] v = new int[t.length];
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) if (t[y * w + x] != 0) v[n++] = y * w + x;
        int[] quitar = new int[n]; boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (int paso = 0; paso < 2; paso++) {
                int q = 0;
                for (int k = 0; k < n; k++) {
                    int i = v[k]; if (t[i] == 0) continue;
                    int p2 = t[i - w], p3 = t[i - w + 1], p4 = t[i + 1], p5 = t[i + w + 1], p6 = t[i + w], p7 = t[i + w - 1], p8 = t[i - 1], p9 = t[i - w - 1];
                    int b = p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9; if (b < 2 || b > 6) continue;
                    int a = (p2 == 0 && p3 == 1 ? 1 : 0) + (p3 == 0 && p4 == 1 ? 1 : 0) + (p4 == 0 && p5 == 1 ? 1 : 0) + (p5 == 0 && p6 == 1 ? 1 : 0) + (p6 == 0 && p7 == 1 ? 1 : 0) + (p7 == 0 && p8 == 1 ? 1 : 0) + (p8 == 0 && p9 == 1 ? 1 : 0) + (p9 == 0 && p2 == 1 ? 1 : 0);
                    if (a != 1) continue;
                    if (paso == 0 ? p2 * p4 * p6 == 0 && p4 * p6 * p8 == 0 : p2 * p4 * p8 == 0 && p2 * p6 * p8 == 0) quitar[q++] = i;
                }
                for (int k = 0; k < q; k++) t[quitar[k]] = 0;
                if (q > 0) cambio = true;
            }
            int j = 0; for (int k = 0; k < n; k++) if (t[v[k]] != 0) v[j++] = v[k]; n = j;
        }
    }

    // ---------- del trazo fino a cadenas de puntos ----------
    private static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1}, DY = {-1, 0, 1, 0, -1, 1, 1, -1};

    private static final class Tramo { int a, b; List<double[]> p; boolean vivo = true; }

    private static List<List<double[]>> cadenas(byte[] t, int w, int h, double espuela, int[] grupo, boolean[] esLetra) {
        // nudos: puntas y cruces (los cruces pegados se juntan en uno)
        int[] nudo = new int[t.length]; List<double[]> sitio = new ArrayList<>();
        boolean[] cruce = new boolean[t.length];
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; if (t[i] != 0) { int c = cambios(t, i, w), v = vecinos(t, i, w); if (c >= 3 || v >= 5) cruce[i] = true; } }
        int[] pila = new int[t.length];
        for (int i = 0; i < t.length; i++) {
            if (!cruce[i] || nudo[i] != 0) continue;
            int n = 0, id = sitio.size() + 1, k = 0; double sx = 0, sy = 0; pila[n++] = i; nudo[i] = id;
            while (n > 0) { int j = pila[--n]; sx += j % w; sy += j / w; k++; for (int d = 0; d < 8; d++) { int q = j + DY[d] * w + DX[d]; if (cruce[q] && nudo[q] == 0) { nudo[q] = id; pila[n++] = q; } } }
            sitio.add(new double[]{sx / k, sy / k});
        }
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; if (t[i] != 0 && nudo[i] == 0 && vecinos(t, i, w) <= 1) { sitio.add(new double[]{x, y}); nudo[i] = sitio.size(); } }
        boolean[] ido = new boolean[t.length]; List<Tramo> ts = new ArrayList<>();
        for (int i = 0; i < t.length; i++) {
            if (nudo[i] == 0) continue;
            for (int d = 0; d < 8; d++) {
                int j = i + DY[d] * w + DX[d]; if (t[j] == 0 || nudo[j] == nudo[i]) continue;
                if (nudo[j] != 0) { if (nudo[i] < nudo[j]) { Tramo r = new Tramo(); r.a = nudo[i]; r.b = nudo[j]; r.p = new ArrayList<>(Arrays.asList(sitio.get(r.a - 1).clone(), sitio.get(r.b - 1).clone())); ts.add(r); } continue; }
                if (ido[j]) continue;
                Tramo r = new Tramo(); r.a = nudo[i]; r.p = new ArrayList<>(); r.p.add(sitio.get(r.a - 1).clone());
                int antes = i, aqui = j; r.b = 0;
                while (true) {
                    ido[aqui] = true; r.p.add(new double[]{aqui % w, aqui / w});
                    int sig = -1, fin = -1;
                    for (int e = 0; e < 8; e++) { int q = aqui + DY[e] * w + DX[e]; if (q == antes || t[q] == 0) continue; if (nudo[q] != 0) { if (nudo[q] != r.a || r.p.size() > 4) fin = nudo[q]; } else if (!ido[q] && sig < 0) sig = q; }
                    if (fin > 0) { r.b = fin; r.p.add(sitio.get(fin - 1).clone()); break; }
                    if (sig < 0) break;
                    antes = aqui; aqui = sig;
                }
                ts.add(r);
            }
        }
        List<List<double[]>> sale = new ArrayList<>();
        // vueltas cerradas sin nudos
        for (int i = 0; i < t.length; i++) {
            if (t[i] == 0 || nudo[i] != 0 || ido[i]) continue;
            List<double[]> p = new ArrayList<>(); int aqui = i;
            while (aqui >= 0) { ido[aqui] = true; p.add(new double[]{aqui % w, aqui / w}); int s = -1; for (int e = 0; e < 8; e++) { int q = aqui + DY[e] * w + DX[e]; if (t[q] != 0 && nudo[q] == 0 && !ido[q]) { s = q; break; } } aqui = s; }
            if (p.size() > 6) { p.add(p.get(0).clone()); sale.add(p); }
        }
        // quita los pelitos que salen de un cruce y une lo que quedó seguido
        boolean cambio = true;
        while (cambio) {
            cambio = false; int[] gr = new int[sitio.size() + 1]; for (Tramo r : ts) if (r.vivo) { gr[r.a]++; gr[r.b]++; }
            for (Tramo r : ts) if (r.vivo && largo(r.p) < (esLetra[grupo[(int) r.p.get(r.p.size() / 2)[1] * w + (int) r.p.get(r.p.size() / 2)[0]]] ? espuela * 0.25 : espuela) && r.b > 0 && (gr[r.a] == 1) != (gr[r.b] == 1) && Math.max(gr[r.a], gr[r.b]) >= 3) { r.vivo = false; gr[r.a]--; gr[r.b]--; cambio = true; }
            for (int n = 1; n < gr.length; n++) {
                if (gr[n] != 2) continue; Tramo u = null, v = null;
                for (Tramo r : ts) if (r.vivo && (r.a == n || r.b == n)) { if (u == null) u = r; else v = r; }
                if (u == null || v == null) continue;
                if (u.a == n) voltear(u); if (v.b == n) voltear(v);
                u.p.addAll(v.p.subList(1, v.p.size())); u.b = v.b; v.vivo = false; cambio = true;
            }
        }
        for (Tramo r : ts) if (r.vivo && r.p.size() > 1) sale.add(r.p);
        return sale;
    }
    private static void voltear(Tramo r) { java.util.Collections.reverse(r.p); int x = r.a; r.a = r.b; r.b = x; }
    private static double largo(List<double[]> p) { double s = 0; for (int i = 1; i < p.size(); i++) s += Math.hypot(p.get(i)[0] - p.get(i - 1)[0], p.get(i)[1] - p.get(i - 1)[1]); return s; }
    private static int vecinos(byte[] t, int i, int w) { return t[i - w - 1] + t[i - w] + t[i - w + 1] + t[i - 1] + t[i + 1] + t[i + w - 1] + t[i + w] + t[i + w + 1]; }
    private static int cambios(byte[] t, int i, int w) {
        int[] v = {t[i - w], t[i - w + 1], t[i + 1], t[i + w + 1], t[i + w], t[i + w - 1], t[i - 1], t[i - w - 1]}; int c = 0;
        for (int k = 0; k < 8; k++) if (v[k] == 0 && v[(k + 1) % 8] == 1) c++; return c;
    }

    // ---------- de cadenas a líneas, círculos y arcos ----------
    private static double[] simple(List<double[]> p, double tol) {
        boolean[] q = new boolean[p.size()]; q[0] = q[p.size() - 1] = true; dp(p, 0, p.size() - 1, tol, q);
        int n = 0; for (boolean b : q) if (b) n++; double[] r = new double[n * 2]; int k = 0;
        for (int i = 0; i < q.length; i++) if (q[i]) { r[k++] = p.get(i)[0]; r[k++] = p.get(i)[1]; } return r;
    }
    private static void dp(List<double[]> p, int a, int b, double tol, boolean[] q) { if (b - a < 2) return; double[] f = lejos(p, a, b); if (f[1] > tol) { int m = (int) f[0]; q[m] = true; dp(p, a, m, tol, q); dp(p, m, b, tol, q); } }
    /** {cuál, qué tan lejos} del punto que más se aparta de la recta a-b. */
    private static double[] lejos(List<double[]> p, int a, int b) {
        double ax = p.get(a)[0], ay = p.get(a)[1], vx = p.get(b)[0] - ax, vy = p.get(b)[1] - ay, l = Math.hypot(vx, vy), md = -1; int m = a;
        for (int i = a + 1; i < b; i++) { double x = p.get(i)[0] - ax, y = p.get(i)[1] - ay, d = l < 2 ? Math.hypot(x, y) : Math.abs(x * vy - y * vx) / l; if (d > md) { md = d; m = i; } }
        return new double[]{m, md};
    }

    private static void partir(List<double[]> p, int a, int b, double tol, List<Cosa> r, int m, int hondo) {
        if (b <= a) return;
        double[] f = lejos(p, a, b); double cuerda = Math.hypot(p.get(b)[0] - p.get(a)[0], p.get(b)[1] - p.get(a)[1]);
        if (b - a < 2 || cuerda > 2 && f[1] <= Math.max(tol, Math.min(cuerda * 0.028, m * 0.012))) { recta(p, a, b, r); return; }
        Cosa c = redondo(p, a, b, m); if (c != null) { r.add(c); return; }
        if (hondo > 40) return;
        int k = (int) f[0]; partir(p, a, k, tol, r, m, hondo + 1); partir(p, k, b, tol, r, m, hondo + 1);
    }

    /** La recta que mejor pasa por todos los puntos (no solo por las puntas, que a mano salen torcidas). */
    private static void recta(List<double[]> p, int a, int b, List<Cosa> r) {
        Cosa c = new Cosa(LINEA); double[] u = p.get(a), v = p.get(b); c.x1 = u[0]; c.y1 = u[1]; c.x2 = v[0]; c.y2 = v[1];
        int n = b - a + 1;
        if (n > 12) {
            int s = n / 12; double mx = 0, my = 0, xx = 0, yy = 0, xy = 0; int k = 0;
            for (int i = a + s; i <= b - s; i++) { mx += p.get(i)[0]; my += p.get(i)[1]; k++; } mx /= k; my /= k;
            for (int i = a + s; i <= b - s; i++) { double x = p.get(i)[0] - mx, y = p.get(i)[1] - my; xx += x * x; yy += y * y; xy += x * y; }
            double an = 0.5 * Math.atan2(2 * xy, xx - yy), dx = Math.cos(an), dy = Math.sin(an);
            double t1 = (u[0] - mx) * dx + (u[1] - my) * dy, t2 = (v[0] - mx) * dx + (v[1] - my) * dy;
            c.x1 = mx + t1 * dx; c.y1 = my + t1 * dy; c.x2 = mx + t2 * dx; c.y2 = my + t2 * dy;
        }
        r.add(c);
    }

    private static Cosa redondo(List<double[]> p, int a, int b, int m) {
        int n = b - a + 1; if (n < 14) return null;
        double sx = 0, sy = 0; for (int i = a; i <= b; i++) { sx += p.get(i)[0]; sy += p.get(i)[1]; } sx /= n; sy /= n;
        double uu = 0, vv = 0, uv = 0, uuu = 0, vvv = 0, uvv = 0, vuu = 0;
        for (int i = a; i <= b; i++) { double u = p.get(i)[0] - sx, v = p.get(i)[1] - sy; uu += u * u; vv += v * v; uv += u * v; uuu += u * u * u; vvv += v * v * v; uvv += u * v * v; vuu += v * u * u; }
        double det = uu * vv - uv * uv; if (Math.abs(det) < 1e-6) return null;
        double c1 = (uuu + uvv) / 2, c2 = (vvv + vuu) / 2, uc = (c1 * vv - c2 * uv) / det, vc = (c2 * uu - c1 * uv) / det, r = Math.sqrt(uc * uc + vc * vc + (uu + vv) / n), cx = uc + sx, cy = vc + sy;
        if (r < m * 0.006 || r > m * 0.8) return null;
        double tol = Math.max(3, r * 0.11), giro = 0, antes = 0, s2 = 0;
        for (int i = a; i <= b; i++) {
            double dx = p.get(i)[0] - cx, dy = p.get(i)[1] - cy, e = Math.abs(Math.hypot(dx, dy) - r); if (e > tol) return null; s2 += e * e;
            double an = Math.atan2(dy, dx); if (i > a) { double d = an - antes; while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; giro += d; } antes = an;
        }
        if (Math.sqrt(s2 / n) > Math.max(1.8, r * 0.05) || Math.abs(giro) < 0.95) return null;
        Cosa c = new Cosa(Math.abs(giro) > 5.4 ? CIRCULO : ARCO); c.cx = cx; c.cy = cy; c.r = r; c.a1 = Math.atan2(p.get(a)[1] - cy, p.get(a)[0] - cx); c.giro = giro; return c;
    }

    // ---------- arreglos ----------
    private static double angulo(Cosa c) { double a = Math.atan2(c.y2 - c.y1, c.x2 - c.x1); if (a < 0) a += Math.PI; if (a >= Math.PI) a -= Math.PI; return a; }
    private static double entre(double a, double b) { double d = Math.abs(a - b) % Math.PI; return Math.min(d, Math.PI - d); }

    /** Une rectas que son la misma (cortadas por un cruce o repasadas). */
    private static void unir(List<Cosa> r, int m) {
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            r.sort(Comparator.comparingDouble((Cosa c) -> c.tipo == LINEA ? -c.largo() : 1));
            otra:
            for (int i = 0; i < r.size(); i++) {
                Cosa a = r.get(i); if (a.tipo != LINEA) break; double la = a.largo(); if (la < 1) continue;
                double dx = (a.x2 - a.x1) / la, dy = (a.y2 - a.y1) / la;
                for (int j = i + 1; j < r.size(); j++) {
                    Cosa b = r.get(j); if (b.tipo != LINEA) break; double lb = b.largo();
                    if (lb > m * 0.02 && entre(angulo(a), angulo(b)) > 0.12) continue;
                    double p1 = (b.x1 - a.x1) * dy - (b.y1 - a.y1) * dx, p2 = (b.x2 - a.x1) * dy - (b.y2 - a.y1) * dx, lim = Math.max(3, m * 0.006);
                    if (Math.abs(p1) > lim || Math.abs(p2) > lim) continue;
                    double t1 = (b.x1 - a.x1) * dx + (b.y1 - a.y1) * dy, t2 = (b.x2 - a.x1) * dx + (b.y2 - a.y1) * dy, mn = Math.min(t1, t2), mx = Math.max(t1, t2);
                    if (mn > la + m * 0.009 || mx < -m * 0.009) continue;
                    if (mn >= -2 && mx <= la + 2) { r.remove(j); cambio = true; break otra; }
                    double[][] q = {{a.x1, a.y1, 0}, {a.x2, a.y2, la}, {b.x1, b.y1, t1}, {b.x2, b.y2, t2}}; Arrays.sort(q, Comparator.comparingDouble(z -> z[2]));
                    a.x1 = q[0][0]; a.y1 = q[0][1]; a.x2 = q[3][0]; a.y2 = q[3][1]; r.remove(j); cambio = true; break otra;
                }
            }
        }
    }

    /** Si el dibujo está un poco torcido lo endereza todo, y deja a escuadra las rectas que casi lo están. */
    private static double escuadra(List<Cosa> r, int w, int h) {
        double[] cub = new double[90]; for (Cosa c : r) if (c.tipo == LINEA) { double g = Math.toDegrees(angulo(c)) % 90; cub[(int) Math.min(89, g)] += c.largo(); }
        int mj = 0; double v = -1; for (int i = 0; i < 90; i++) { double s = 0; for (int k = -3; k <= 3; k++) s += cub[(i + k + 90) % 90]; if (s > v) { v = s; mj = i; } }
        double sx = 0, sy = 0; for (Cosa c : r) if (c.tipo == LINEA) { double g = Math.toDegrees(angulo(c)) % 90, d = g - mj - 0.5; if (d > 45) d -= 90; if (d < -45) d += 90; if (Math.abs(d) < 5) { sx += c.largo(); sy += d * c.largo(); } }
        double giro = 0, base = sx == 0 ? 0 : mj + 0.5 + sy / sx; if (base > 45) base -= 90;
        if (Math.abs(base) < 12 && Math.abs(base) > 0.05) { double a = giro = -Math.toRadians(base), co = Math.cos(a), se = Math.sin(a); for (Cosa c : r) girar(c, w / 2.0, h / 2.0, co, se, a); }
        for (Cosa c : r) {
            if (c.tipo != LINEA) continue; double g = Math.toDegrees(angulo(c)); double lim = c.largo() < Math.max(w, h) * 0.04 ? 14 : 8;
            double mx = (c.x1 + c.x2) / 2, my = (c.y1 + c.y2) / 2;
            if (g < lim || g > 180 - lim) { c.y1 = c.y2 = my; } else if (Math.abs(g - 90) < lim) { c.x1 = c.x2 = mx; }
        }
        return giro;
    }
    private static void girar(Cosa c, double ox, double oy, double co, double se, double a) {
        double x = c.x1 - ox, y = c.y1 - oy; c.x1 = ox + x * co - y * se; c.y1 = oy + x * se + y * co; x = c.x2 - ox; y = c.y2 - oy; c.x2 = ox + x * co - y * se; c.y2 = oy + x * se + y * co;
        x = c.cx - ox; y = c.cy - oy; c.cx = ox + x * co - y * se; c.cy = oy + x * se + y * co; c.a1 += a;
        if (c.p != null) for (int i = 0; i + 1 < c.p.length; i += 2) { x = c.p[i] - ox; y = c.p[i + 1] - oy; c.p[i] = ox + x * co - y * se; c.p[i + 1] = oy + x * se + y * co; }
    }

    /** Cierra las esquinas y arrima las puntas a la línea que tocan. */
    private static void esquinas(List<Cosa> r, int m) {
        double tol = m * 0.016; List<Cosa> l = new ArrayList<>(); for (Cosa c : r) if (c.tipo == LINEA && c.largo() > m * 0.012) l.add(c);
        for (int i = 0; i < l.size(); i++) for (int k = 0; k < 2; k++) {
            Cosa a = l.get(i); double px = k == 0 ? a.x1 : a.x2, py = k == 0 ? a.y1 : a.y2, mejor = tol; double[] q = null; Cosa con = null; int punta = -1;
            for (int j = 0; j < l.size(); j++) {
                if (j == i) continue; Cosa b = l.get(j); if (entre(angulo(a), angulo(b)) < 0.25) continue;
                double[] x = cruce(a, b); if (x == null) continue; double d = Math.hypot(x[0] - px, x[1] - py); if (d >= mejor) continue;
                double e1 = Math.hypot(x[0] - b.x1, x[1] - b.y1), e2 = Math.hypot(x[0] - b.x2, x[1] - b.y2), lb = b.largo();
                boolean dentro = e1 <= lb + 0.5 && e2 <= lb + 0.5; if (!dentro && Math.min(e1, e2) > tol) continue;
                mejor = d; q = x; con = b; punta = Math.min(e1, e2) <= tol ? (e1 < e2 ? 0 : 1) : -1;
            }
            if (q == null) continue;
            if (k == 0) { a.x1 = q[0]; a.y1 = q[1]; } else { a.x2 = q[0]; a.y2 = q[1]; }
            if (punta == 0) { con.x1 = q[0]; con.y1 = q[1]; } else if (punta == 1) { con.x2 = q[0]; con.y2 = q[1]; }
        }
    }
    private static double[] cruce(Cosa a, Cosa b) {
        double x1 = a.x2 - a.x1, y1 = a.y2 - a.y1, x2 = b.x2 - b.x1, y2 = b.y2 - b.y1, d = x1 * y2 - y1 * x2; if (Math.abs(d) < 1e-9) return null;
        double t = ((b.x1 - a.x1) * y2 - (b.y1 - a.y1) * x2) / d; return new double[]{a.x1 + t * x1, a.y1 + t * y1};
    }

    /** Lo que quedó casi a la misma altura (o en la misma columna) se deja igual. */
    private static void alinear(List<Cosa> r, int m) {
        for (int eje = 0; eje < 2; eje++) {
            List<Cosa> l = new ArrayList<>(); for (Cosa c : r) if (c.tipo == LINEA && c.largo() > m * 0.02 && (eje == 0 ? c.y1 == c.y2 : c.x1 == c.x2)) l.add(c);
            final int e = eje; l.sort(Comparator.comparingDouble(c -> e == 0 ? c.y1 : c.x1));
            for (int i = 0; i < l.size(); ) {
                double v0 = eje == 0 ? l.get(i).y1 : l.get(i).x1, s = 0, p = 0; int j = i;
                while (j < l.size() && (eje == 0 ? l.get(j).y1 : l.get(j).x1) - v0 < m * 0.009) { double q = l.get(j).largo(); s += (eje == 0 ? l.get(j).y1 : l.get(j).x1) * q; p += q; j++; }
                for (int k = i; k < j; k++) { Cosa c = l.get(k); if (eje == 0) c.y1 = c.y2 = s / p; else c.x1 = c.x2 = s / p; }
                i = j;
            }
        }
    }

    // ---------- archivo para AutoCAD / ChpWork ----------
    /** DXF sencillo (R12). Sin escala: el lado largo de la hoja queda de 279 mm (carta). */
    static String dxf(List<Cosa> cs, int w, int h) {
        double e = 279.4 / Math.max(w, h); StringBuilder b = new StringBuilder("0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1009\n9\n$INSUNITS\n70\n4\n0\nENDSEC\n0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n70\n3\n");
        String[] cap = {"DIBUJO", "7", "LETRAS_A_MANO", "8", "TEXTO", "5"}; for (int i = 0; i < 6; i += 2) b.append("0\nLAYER\n2\n").append(cap[i]).append("\n70\n0\n62\n").append(cap[i + 1]).append("\n6\nCONTINUOUS\n");
        b.append("0\nENDTAB\n0\nENDSEC\n0\nSECTION\n2\nENTITIES\n");
        for (Cosa c : cs) {
            String capa = c.tipo == TEXTO ? "TEXTO" : c.letra ? "LETRAS_A_MANO" : "DIBUJO";
            if (c.tipo == LINEA) b.append("0\nLINE\n8\n").append(capa).append(n(10, c.x1 * e)).append(n(20, (h - c.y1) * e)).append(n(30, 0)).append(n(11, c.x2 * e)).append(n(21, (h - c.y2) * e)).append(n(31, 0)).append("\n");
            else if (c.tipo == CIRCULO) b.append("0\nCIRCLE\n8\n").append(capa).append(n(10, c.cx * e)).append(n(20, (h - c.cy) * e)).append(n(30, 0)).append(n(40, c.r * e)).append("\n");
            else if (c.tipo == ARCO) { double a = -c.a1, z = a - c.giro, i = c.giro > 0 ? z : a, f = c.giro > 0 ? a : z; b.append("0\nARC\n8\n").append(capa).append(n(10, c.cx * e)).append(n(20, (h - c.cy) * e)).append(n(30, 0)).append(n(40, c.r * e)).append(n(50, grados(i))).append(n(51, grados(f))).append("\n"); }
            else if (c.tipo == TEXTO) b.append("0\nTEXT\n8\n").append(capa).append(n(10, c.x1 * e)).append(n(20, (h - c.y1) * e)).append(n(30, 0)).append(n(40, c.alto * e)).append("\n1\n").append(paraDxf(c.texto)).append("\n");
            else { b.append("0\nPOLYLINE\n8\n").append(capa).append("\n66\n1\n70\n0\n"); for (int i = 0; i + 1 < c.p.length; i += 2) b.append("0\nVERTEX\n8\n").append(capa).append(n(10, c.p[i] * e)).append(n(20, (h - c.p[i + 1]) * e)).append(n(30, 0)).append("\n"); b.append("0\nSEQEND\n8\n").append(capa).append("\n"); }
        }
        return b.append("0\nENDSEC\n0\nEOF\n").toString();
    }
    private static double grados(double r) { double g = Math.toDegrees(r) % 360; return g < 0 ? g + 360 : g; }
    private static String n(int cod, double v) { return "\n" + cod + "\n" + String.format(java.util.Locale.US, "%.3f", v); }
    private static String paraDxf(String s) { StringBuilder b = new StringBuilder(); for (char c : s.replace('\n', ' ').toCharArray()) if (c < 128) b.append(c); else b.append(String.format("\\U+%04X", (int) c)); return b.toString(); }
}
