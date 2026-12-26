package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** v1.3 · La «huella digital» de un perfil: sirve para reconocerlo aunque esté girado o volteado (espejo). No usa Android. */
public final class Firma {
    static final int N = 72;
    public double area, neta, perim, hueco; public int huecos; public float[] r;   // r: distancia del centro al borde, dando la vuelta

    public static Firma de(Bloque b) { return de(b, 1); }
    /** esc: a cuánto está puesto en el plano. */
    public static Firma de(Bloque b, double esc) { if (b.anillos.isEmpty() || !b.anillos.get(0).cerrado) return null; Firma f = de(b.anillos.get(0).puntos(), 0, false, esc); f.huecos = b.anillos.size() - 1; double h = 0; for (int i = 1; i < b.anillos.size(); i++) h += b.anillos.get(i).area(); f.hueco = h * esc * esc; f.neta = f.area - f.hueco; return f; }

    /** cual: desde cuál de los puntos más lejanos arranca; rev: dando la vuelta al contrario. */
    private static Firma de(double[] p, int cual, boolean rev, double esc) {
        int n = p.length / 2; if (n > 1 && Math.hypot(p[0] - p[2 * n - 2], p[1] - p[2 * n - 1]) < 1e-6) n--; double a = 0, cx = 0, cy = 0, L = 0; double x0 = p[0], y0 = p[1];
        for (int i = 0; i < n; i++) { int j = (i + 1) % n; double ax = p[2 * i] - x0, ay = p[2 * i + 1] - y0, bx = p[2 * j] - x0, by = p[2 * j + 1] - y0, z = ax * by - bx * ay; a += z; cx += (ax + bx) * z; cy += (ay + by) * z; L += Math.hypot(bx - ax, by - ay); }
        a /= 2; cx = cx / (6 * a) + x0; cy = cy / (6 * a) + y0; Firma f = new Firma(); f.area = Math.abs(a) * esc * esc; f.perim = L * esc; boolean hor = (a < 0) != rev;
        double mx = 0; for (int i = 0; i < n; i++) mx = Math.max(mx, Math.hypot(p[2 * i] - cx, p[2 * i + 1] - cy)); int ini = -1, k = 0; for (int i = 0; i < n; i++) if (Math.hypot(p[2 * i] - cx, p[2 * i + 1] - cy) > mx - 0.06 / esc) { if (k++ == cual) { ini = i; break; } } if (ini < 0) return null;
        f.r = new float[N]; double paso = L / N, falta = 0, van = 0; int en = ini; double ex = p[2 * ini], ey = p[2 * ini + 1]; f.r[0] = (float) (Math.hypot(ex - cx, ey - cy) * esc); int s = 1; falta = paso;
        for (int t = 0; t < 2 * n + 2 && s < N; t++) { int j = hor ? (en + n - 1) % n : (en + 1) % n; double bx = p[2 * j], by = p[2 * j + 1], d = Math.hypot(bx - p[2 * en], by - p[2 * en + 1]); while (s < N && falta <= van + d + 1e-12) { double u = d == 0 ? 0 : (falta - van) / d; double X = p[2 * en] + u * (bx - p[2 * en]), Y = p[2 * en + 1] + u * (by - p[2 * en + 1]); f.r[s++] = (float) (Math.hypot(X - cx, Y - cy) * esc); falta += paso; } van += d; en = j; }
        return f;
    }

    /** Cuánto se diferencian, en milímetros (1e9 = nada que ver). Se prueba girado y en espejo. */
    public static double lejos(Bloque b, double esc, Firma f, Firma propia) {
        if (propia == null || f == null || f.r == null) return 1e9; double t = Math.sqrt(f.area); if (Math.abs(propia.area - f.area) > 0.12 * f.area || Math.abs(propia.perim - f.perim) > 0.15 * f.perim || (propia.huecos == 0) != (f.huecos == 0)) return 1e9;
        double mejor = 1e9; double[] p = b.anillos.get(0).puntos(); for (int v = 0; v < 2; v++) for (int c = 0; c < 24; c++) { Firma g = de(p, c, v == 1, esc); if (g == null) break; double m = 0, s = 0; for (int i = 0; i < N; i++) { double d = Math.abs(g.r[i] - f.r[i]); m = Math.max(m, d); s += d; } mejor = Math.min(mejor, s / N + m * 0.15); }
        return mejor + Math.abs(propia.neta - f.neta) / Math.max(1, f.perim) * 2 + Math.abs(propia.huecos - f.huecos) * 0.05 + Math.abs(propia.area - f.area) / Math.max(1, t) * 0.2;
    }

    public String texto() { StringBuilder s = new StringBuilder(String.format(Locale.US, "%.3f;%.3f;%.3f;%d;%.3f", area, neta, perim, huecos, hueco)); for (float v : r) s.append(';').append(Math.round(v * 1000)); return s.toString(); }
    public static Firma leer(String t) { try { String[] q = t.split(";"); if (q.length != 5 + N) return null; Firma f = new Firma(); f.area = Double.parseDouble(q[0]); f.neta = Double.parseDouble(q[1]); f.perim = Double.parseDouble(q[2]); f.huecos = Integer.parseInt(q[3]); f.hueco = Double.parseDouble(q[4]); f.r = new float[N]; for (int i = 0; i < N; i++) f.r[i] = Integer.parseInt(q[5 + i]) / 1000f; return f; } catch (RuntimeException e) { return null; } }

    // ---------------- la librería ----------------

    public static final class Ficha { public String nombre; public Firma f; public Ficha(String n, Firma f) { nombre = n; this.f = f; } }
    public static final class Hallado { public String nombre = ""; public boolean seguro; public final List<String> parecidos = new ArrayList<>(); }

    /** Busca el perfil en la librería. seguro = hay uno igual y es uno solo. */
    public static Hallado buscar(Bloque b, double esc, List<Ficha> lib, String delPlano) {
        Hallado h = new Hallado(); Firma p = de(b, esc); if (p == null) return h; List<Object[]> l = new ArrayList<>(); for (Ficha x : lib) { double d = lejos(b, esc, x.f, p); double tope = Math.max(0.8, Math.sqrt(p.area) * 0.05); if (d < tope) l.add(new Object[]{d, x.nombre}); }
        l.sort((a, c) -> Double.compare((double) a[0], (double) c[0])); String dp = llano(delPlano); List<String> iguales = new ArrayList<>(); for (Object[] o : l) { String n = (String) o[1]; if ((double) o[0] < 0.09 && !tiene(iguales, n)) iguales.add(n); if (!tiene(h.parecidos, n) && h.parecidos.size() < 8) h.parecidos.add(n); }
        for (String n : iguales) if (!dp.isEmpty() && llano(n).equals(dp)) { h.nombre = n; h.seguro = true; return h; }
        if (!iguales.isEmpty()) { h.nombre = iguales.get(0); h.seguro = iguales.size() == 1; } return h;
    }
    private static boolean tiene(List<String> l, String n) { for (String x : l) if (llano(x).equals(llano(n))) return true; return false; }
    public static String llano(String t) { return t == null ? "" : Lector.sinTildes(t).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", ""); }
}
