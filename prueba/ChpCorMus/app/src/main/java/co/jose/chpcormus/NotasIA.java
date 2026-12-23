package co.jose.chpcormus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** La IA que lee las notas (Basic Pitch de Spotify, gratis). Aquí va el antes y el después:
 *  preparar el sonido a 22050 y convertir lo que dice la red en notas con principio y fin. */
public final class NotasIA {
    public interface ModeloBP { void correr(float[] ventana, float[] nota, float[] ataque) throws Exception; }

    public static final int SRB = 22050, VENT = 43844, SOLAPE = 7680, PASO_V = VENT - SOLAPE, FR = 172, QUITA = 15;
    public static final double FPS = SRB / 256.0;

    public static class Nota {
        public double t0, t1; public int midi; public float vel;
        public Nota(double a, double b, int m, float v) { t0 = a; t1 = b; midi = m; vel = v; }
        public double dur() { return t1 - t0; }
    }

    /** Mezcla a un solo lado y baja a 22050 con un filtro para que no se ensucie. */
    public static float[] a22050(short[] L, short[] R, int n) {
        int m = n / 2; float[] y = new float[m];
        // filtro de media banda (15 puntos)
        double[] h = new double[15]; double s = 0;
        for (int i = 0; i < 15; i++) {
            double x = i - 7; double sinc = x == 0 ? 0.5 : Math.sin(Math.PI * x / 2) / (Math.PI * x);
            double w = 0.54 - 0.46 * Math.cos(2 * Math.PI * i / 14); h[i] = sinc * w; s += h[i];
        }
        for (int i = 0; i < 15; i++) h[i] /= s;
        float mx = 1e-6f;
        for (int j = 0; j < m; j++) {
            double acc = 0; int c = 2 * j;
            for (int k = 0; k < 15; k++) { int q = c + k - 7; if (q >= 0 && q < n) acc += h[k] * (L[q] + R[q]) / 65536.0; }
            y[j] = (float) acc; mx = Math.max(mx, Math.abs(y[j]));
        }
        for (int j = 0; j < m; j++) y[j] /= mx;
        return y;
    }

    /** Corre la red por ventanas y devuelve {nota[F][88], ataque[F][88]}. */
    public static float[][][] correr(float[] y, ModeloBP mod, Mdx.Avance av, int pct0, int pct1) throws Exception {
        int largo = y.length + SOLAPE / 2;
        int nv = (int) Math.ceil(largo / (double) PASO_V);
        int nf = y.length / 256;
        float[][] nota = new float[nf][88], ataque = new float[nf][88];
        float[] v = new float[VENT], on = new float[FR * 88], at = new float[FR * 88];
        int f = 0;
        for (int w = 0; w < nv && f < nf; w++) {
            if (av != null && av.cancelado()) throw new InterruptedException();
            int ini = w * PASO_V - SOLAPE / 2;
            for (int i = 0; i < VENT; i++) { int q = ini + i; v[i] = q >= 0 && q < y.length ? y[q] : 0f; }
            mod.correr(v, on, at);
            for (int k = QUITA; k < FR - QUITA && f < nf; k++, f++) {
                System.arraycopy(on, k * 88, nota[f], 0, 88);
                System.arraycopy(at, k * 88, ataque[f], 0, 88);
            }
            if (av != null) av.pct(pct0 + (pct1 - pct0) * (w + 1) / nv, "Alex lee las notas…");
        }
        return new float[][][]{nota, ataque};
    }

    /** Notas de una sola voz (la del cantante). y = la voz a 22050 para medir la fuerza. */
    public static List<Nota> melodia(float[][] nota, float[][] ataque, float[] y) {
        int F = nota.length;
        int[] am = new int[F]; float[] mx = new float[F]; float[] om = new float[F];
        for (int i = 0; i < F; i++) {
            int b = 0; float m = -1, o = 0;
            for (int p = 0; p < 88; p++) { if (nota[i][p] > m) { m = nota[i][p]; b = p; } o = Math.max(o, ataque[i][p]); }
            am[i] = b; mx[i] = m; om[i] = o;
        }
        am = mediana(am, 5);
        boolean[] act = new boolean[F];
        for (int i = 0; i < F; i++) act[i] = mx[i] > 0.35f;
        act = cerrar(act, 4);
        boolean[] pico = new boolean[F]; int ult = -100;
        for (int i = 1; i < F - 1; i++)
            if (om[i] > 0.45f && om[i] >= om[i - 1] && om[i] >= om[i + 1] && i - ult >= 6) { pico[i] = true; ult = i; }
        ArrayList<Nota> notas = new ArrayList<>();
        int i = 0;
        while (i < F) {
            if (!act[i]) { i++; continue; }
            int j = i + 1;
            while (j < F && act[j] && am[j] == am[i] && !(pico[j] && j - i > 6)) j++;
            if (j - i >= 8) notas.add(new Nota(i / FPS, j / FPS, am[i] + 21, 0));
            else if (!notas.isEmpty()) {
                Nota u = notas.get(notas.size() - 1);
                if (u.midi == am[i] + 21 && i / FPS - u.t1 < 0.06) u.t1 = j / FPS;
            }
            i = j;
        }
        // unir iguales pegadas (sin ataque nuevo)
        ArrayList<Nota> m = new ArrayList<>();
        for (Nota n : notas) {
            if (!m.isEmpty()) {
                Nota u = m.get(m.size() - 1);
                int fr = (int) Math.round(n.t0 * FPS);
                boolean atq = false; for (int q = Math.max(0, fr - 2); q <= Math.min(F - 1, fr + 2); q++) atq |= pico[q];
                if (n.midi == u.midi && n.t0 - u.t1 < 0.05 && !atq) { u.t1 = n.t1; continue; }
            }
            m.add(n);
        }
        // fuerza de cada nota y quitar las que son puro eco de fondo
        float[] env = envolvente(y, 256);
        double[] en = new double[m.size()];
        for (int k = 0; k < m.size(); k++) en[k] = pct(env, (int) (m.get(k).t0 * FPS), (int) (m.get(k).t1 * FPS) + 1, 0.8);
        double[] o = en.clone(); Arrays.sort(o);
        double ref = o.length > 0 ? o[(int) (o.length * 0.7)] : 1;
        ArrayList<Nota> out = new ArrayList<>();
        for (int k = 0; k < m.size(); k++) if (en[k] > 0.12 * ref) { Nota n = m.get(k); n.vel = (float) Math.min(1, en[k] / (ref * 1.2)); out.add(n); }
        return out;
    }

    static float[] envolvente(float[] y, int paso) {
        int k = y.length / paso; float[] e = new float[k];
        for (int i = 0; i < k; i++) { double s = 0; for (int j = 0; j < paso; j++) { float v = y[i * paso + j]; s += v * v; } e[i] = (float) Math.sqrt(s / paso); }
        // suavizar ~35 ms
        float[] o = new float[k];
        for (int i = 0; i < k; i++) { double s = 0; int c = 0; for (int j = Math.max(0, i - 1); j <= Math.min(k - 1, i + 1); j++) { s += e[j]; c++; } o[i] = (float) (s / c); }
        return o;
    }

    static double pct(float[] e, int a, int b, double q) {
        a = Math.max(0, Math.min(e.length - 1, a)); b = Math.max(a + 1, Math.min(e.length, b));
        float[] s = Arrays.copyOfRange(e, a, b); Arrays.sort(s);
        return s[Math.min(s.length - 1, (int) (s.length * q))];
    }

    static int[] mediana(int[] x, int w) {
        int[] o = new int[x.length]; int h = w / 2; int[] t = new int[w];
        for (int i = 0; i < x.length; i++) {
            int c = 0; for (int j = i - h; j <= i + h; j++) t[c++] = x[Math.max(0, Math.min(x.length - 1, j))];
            int[] s = Arrays.copyOf(t, c); Arrays.sort(s); o[i] = s[c / 2];
        }
        return o;
    }

    /** Cierre (rellena huecos cortos de menos de w cuadros). */
    static boolean[] cerrar(boolean[] a, int w) {
        boolean[] o = a.clone(); int i = 0;
        while (i < a.length) {
            if (a[i]) { i++; continue; }
            int j = i; while (j < a.length && !a[j]) j++;
            if (i > 0 && j < a.length && j - i < w) for (int k = i; k < j; k++) o[k] = true;
            i = j;
        }
        return o;
    }
}
