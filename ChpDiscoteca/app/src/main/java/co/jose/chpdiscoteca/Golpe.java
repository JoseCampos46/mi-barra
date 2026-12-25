package co.jose.chpdiscoteca;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Oye el golpe de la canción: qué tan rápido va y cómo cae el bajo y el raspado. Con eso propone el ritmo. */
public class Golpe {

    public static final int N = 42;   // 0 rapidez, 1 compás de tres, 2 qué tan marcado, 3 golpes por segundo, 4-19 bajo, 20-35 agudos, 36-41 color

    /** x: unos 40 segundos en un solo canal. null si no hay qué medir. */
    public static float[] medir(float[] x, int hz) {
        int sal = Math.max(1, Math.round(hz / 22050f));
        int n = x.length / sal; float fs = hz / (float) sal;
        final int T = 1024, H = 256;
        int m = (n - T) / H;
        if (m < 600) return null;
        double[] re = new double[T], im = new double[T], v = new double[T];
        for (int i = 0; i < T; i++) v[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / T);
        float[] y = new float[n];
        for (int i = 0; i < n; i++) { float s = 0; for (int k = 0; k < sal; k++) s += x[i * sal + k]; y[i] = s / sal; }
        float[] corte = {40, 160, 500, 1500, 4000, 10000};
        double[][] e = new double[5][m]; double[] color = new double[5];
        for (int f = 0; f < m; f++) {
            for (int i = 0; i < T; i++) { re[i] = y[f * H + i] * v[i]; im[i] = 0; }
            Oido.fft(re, im);
            int b = 0; double s = 0;
            for (int k = 1; k < T / 2; k++) {
                float q = k * fs / T;
                if (q < corte[0]) continue;
                while (b < 5 && q >= corte[b + 1]) { e[b][f] = s; s = 0; b++; }
                if (b == 5) break;
                s += re[k] * re[k] + im[k] * im[k];
            }
            if (b < 5) e[b][f] = s;
            for (int q = 0; q < 5; q++) { color[q] += e[q][f]; e[q][f] = Math.log(e[q][f] + 1e-4); }
        }
        // lo que entra de golpe en cada franja
        double[][] g = new double[5][m];
        double[] todo = new double[m];
        for (int q = 0; q < 5; q++) {
            double med = 0;
            for (int f = 2; f < m; f++) { g[q][f] = Math.max(0, e[q][f] - e[q][f - 2]); med += g[q][f]; }
            med /= m;
            double des = 0;
            for (int f = 0; f < m; f++) { g[q][f] -= med; des += g[q][f] * g[q][f]; }
            des = Math.sqrt(des / m) + 1e-6;
            for (int f = 0; f < m; f++) { g[q][f] /= des; todo[f] += g[q][f]; }
        }
        double cps = fs / H;
        double a0 = ac(todo, 0);
        if (a0 <= 0) return null;
        double mejor = -9, L = 0;
        for (double bpm = 60; bpm <= 200; bpm *= 1.005) {
            double lag = cps * 60 / bpm, z = Math.log(bpm / 115) / Math.log(2);
            double p = (ac(todo, lag) + 0.5 * ac(todo, 2 * lag) + 0.35 * ac(todo, 4 * lag) + 0.25 * ac(todo, lag / 2)) / a0 * Math.exp(-0.5 * z * z / 0.7);
            if (p > mejor) { mejor = p; L = lag; }
        }
        float[] r = new float[N];
        r[0] = (float) (cps * 60 / L);
        r[1] = (float) ((ac(todo, 3 * L) - (ac(todo, 2 * L) + ac(todo, 4 * L)) / 2) / a0);
        r[2] = (float) (ac(todo, L) / a0);
        int c = 0;
        for (int f = 2; f < m - 2; f++) if (todo[f] > 4 && todo[f] >= todo[f - 1] && todo[f] > todo[f + 1]) c++;
        r[3] = (float) (c / (m / cps));
        double b0 = ac(g[0], 0) + 1e-9, h0 = ac(g[4], 0) + 1e-9;
        for (int k = 0; k < 16; k++) { r[4 + k] = (float) (ac(g[0], L * (k + 1) / 4) / b0); r[20 + k] = (float) (ac(g[4], L * (k + 1) / 4) / h0); }
        double tot = 1e-9; for (double q : color) tot += q;
        for (int q = 0; q < 5; q++) r[36 + q] = (float) Math.log10(color[q] / tot + 1e-5);
        r[41] = (float) (Math.log10(tot / m + 1e-6));
        for (int i = 0; i < N; i++) r[i] = Math.round(r[i] * 100) / 100f;
        return r;
    }
    static double ac(double[] x, double lag) {
        int a = (int) lag; double f = lag - a; int n = x.length - a - 1; double s = 0;
        for (int i = 0; i < n; i++) s += x[i] * (x[i + a] * (1 - f) + x[i + a + 1] * f);
        return s / Math.max(1, n);
    }

    static final float[] PESO = new float[N];
    static { for (int i = 0; i < N; i++) PESO[i] = i == 1 ? 2f : i < 4 ? 1.2f : i < 36 ? 0.35f : i < 41 ? 0.7f : 0.2f; }

    /** Los tres ritmos más probables, comparando con las canciones suyas que ya se saben. */
    public static List<String> proponer(Cancion x, float[] g, List<Cancion> todas, Map<String, float[]> medidas) {
        Map<String, Double> p = new HashMap<>();
        Map<String, Integer> cuantas = new HashMap<>(), vecinas = new HashMap<>();
        int nv = 0, nt = 0;
        for (Cancion c : todas) if (!c.duda && !c.ritmo.isEmpty() && c != x) { cuantas.merge(c.ritmo, 1, Integer::sum); nt++; if (c.carpeta.equals(x.carpeta)) { vecinas.merge(c.ritmo, 1, Integer::sum); nv++; } }
        for (Map.Entry<String, Integer> q : cuantas.entrySet()) p.merge(q.getKey(), 0.15 * q.getValue() / nt, Double::sum);
        for (Map.Entry<String, Integer> q : vecinas.entrySet()) p.merge(q.getKey(), 0.35 * q.getValue() / nv, Double::sum);
        if (!x.ritmo.isEmpty()) p.merge(x.ritmo, 0.3, Double::sum);
        if (g != null) {
            List<double[]> cerca = new ArrayList<>(); List<String> de = new ArrayList<>(); Map<String, Integer> hay = new HashMap<>();
            for (Cancion c : todas) {
                if (c.duda || c.ritmo.isEmpty() || c == x) continue;
                float[] o = medidas.get(c.ruta);
                if (o == null) continue;
                de.add(c.ritmo); hay.merge(c.ritmo, 1, Integer::sum);
                cerca.add(new double[]{lejos(g, o), de.size() - 1});
            }
            Map<String, Double> s = new HashMap<>(); double t = 0;
            if (de.size() >= 30) {
                cerca.sort((a, b) -> Double.compare(a[0], b[0]));
                for (int i = 0; i < Math.min(12, cerca.size()); i++) { String r = de.get((int) cerca.get(i)[1]); double w = 1 / (0.3 + cerca.get(i)[0]) / Math.sqrt(hay.get(r)); s.merge(r, w, Double::sum); t += w; }
            } else for (Object[] m : MOLDES) { double w = molde(g, m); s.merge((String) m[0], w, Double::sum); t += w; }
            if (t > 0) for (Map.Entry<String, Double> q : s.entrySet()) p.merge(q.getKey(), 0.5 * q.getValue() / t * (de.size() >= 30 ? 1 : 2), Double::sum);
        }
        List<String> l = new ArrayList<>(p.keySet());
        l.sort((a, b) -> Double.compare(p.get(b), p.get(a)));
        for (Object[] m : MOLDES) if (l.size() < 2 && !l.contains(m[0])) l.add((String) m[0]);
        return l.size() > 3 ? new ArrayList<>(l.subList(0, 3)) : l;
    }
    static double lejos(float[] a, float[] b) {
        double s = 0;
        for (int i = 1; i < N; i++) { double d = (a[i] - b[i]) * PESO[i] * (i == 3 ? 0.4 : i == 1 || i == 2 ? 4 : i < 36 ? 3 : 1); s += d * d; }
        double z = Math.abs(Math.log(a[0] / b[0]) / Math.log(2)); z = Math.min(z, Math.abs(z - 1) + 0.15);
        return Math.sqrt(s / 6 + z * z * 16);
    }
    // cuando todavía no hay canciones suyas medidas: rapidez de siempre de cada ritmo, y si va en tres
    static final Object[][] MOLDES = {{"Cumbia", 92, 0, 1.5}, {"Porro y tropical", 105, 0, 1.2}, {"Chucu-chucu", 112, 0, 1.0}, {"Salsa", 188, 0, 1.4}, {"Merengue", 140, 0, 1.2}, {"Bachata", 126, 0, 1.0}, {"Vallenato", 100, 0, 1.0}, {"Vallenato", 150, 1, 0.8},
            {"Balada", 72, 0, 1.0}, {"Bolero", 105, 0, 0.6}, {"Ranchera", 105, 1, 1.2}, {"Vals y pasodoble", 170, 1, 0.8}, {"Popular y carrilera", 115, 1, 0.9}, {"Pasillo y bambuco", 180, 1, 0.7}, {"Reguetón", 94, 0, 0.8}, {"Rock", 125, 0, 0.8}, {"Disco y dance", 122, 0, 0.8}, {"Tango", 64, 0, 0.5}};
    static double molde(float[] g, Object[] m) {
        double z = Math.abs(Math.log(g[0] / (Integer) m[1]) / Math.log(2)); z = Math.min(z, Math.abs(z - 1) + 0.12);
        boolean tres = g[1] > 0.05;
        return (Double) m[3] * Math.exp(-z * z / 0.03) * (tres == ((Integer) m[2] == 1) ? 1 : 0.3) + 0.001;
    }
    /** «golpe parejo, 92 por minuto» */
    public static String decir(float[] g) { return g == null ? "" : (g[1] > 0.05 ? "va en tres, como vals" : g[2] > 0.35 ? "golpe bien marcado" : g[2] > 0.15 ? "golpe parejo" : "golpe suave") + ", " + Math.round(g[0]) + " por minuto"; }
}
