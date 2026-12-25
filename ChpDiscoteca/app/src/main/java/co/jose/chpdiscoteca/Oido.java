package co.jose.chpdiscoteca;

/** El «oído» de la mejora automática: mide la canción en 10 bandas y calcula cómo emparejarla. No usa internet. */
public class Oido {

    public static final int N = 10;
    public static final float[] CENTRO = {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    /** Hasta dónde llega cada banda. */
    public static final float[] CORTE = {44, 88, 177, 354, 707, 1414, 2828, 5657, 11314, 20000};
    /** Cómo suena una grabación bien hecha: decibeles de cada banda. */
    static final float[] META = {-6, 0, 0, -2, -4, -6.5f, -9, -12, -16, -23};

    public static class Mejora {
        public float[] bandas = new float[N];
        public float volumen;   // decibeles para que todas suenen parejo
    }

    public static Mejora calcular(float[] x, int hz) {
        Mejora m = new Mejora();
        final int T = 4096;
        double[] pot = new double[N];
        double suma = 0;
        for (float v : x) suma += v * v;
        double rms = 10 * Math.log10(suma / Math.max(1, x.length) + 1e-12);
        if (x.length < T || rms < -60) return m;   // silencio: no se toca
        double[] re = new double[T], im = new double[T], ven = new double[T];
        for (int i = 0; i < T; i++) ven[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / T);
        int bandaDe[] = new int[T / 2];
        for (int k = 0; k < T / 2; k++) {
            double f = k * (double) hz / T;
            bandaDe[k] = -1;
            if (f < 22) continue;
            for (int b = 0; b < N; b++) if (f <= CORTE[b]) { bandaDe[k] = b; break; }
        }
        for (int p = 0; p + T <= x.length; p += T) {
            for (int i = 0; i < T; i++) { re[i] = x[p + i] * ven[i]; im[i] = 0; }
            fft(re, im);
            for (int k = 1; k < T / 2; k++) if (bandaDe[k] >= 0) pot[bandaDe[k]] += re[k] * re[k] + im[k] * im[k];
        }
        double[] nivel = new double[N];
        double max = -999;
        for (int b = 0; b < N; b++) { nivel[b] = 10 * Math.log10(pot[b] + 1e-12); max = Math.max(max, nivel[b]); }
        double centro = 0;
        for (int b = 2; b <= 7; b++) centro += META[b] - nivel[b];
        centro /= 6;
        float[] g = new float[N];
        for (int b = 0; b < N; b++) {
            double falta = META[b] - nivel[b] - centro;
            // si la banda casi no existe (archivo muy comprimido o grabación vieja), subirla solo mete ruido
            if (nivel[b] < max - 55 || (falta > 20)) { g[b] = 0; continue; }
            g[b] = (float) Math.max(-4, Math.min(4.5, falta * 0.5));
        }
        for (int b = 0; b < N; b++) {
            float a = g[Math.max(0, b - 1)], z = g[Math.min(N - 1, b + 1)];
            m.bandas[b] = Math.round((a * 0.2f + g[b] * 0.6f + z * 0.2f) * 10) / 10f;
        }
        m.volumen = (float) Math.round(Math.max(-6, Math.min(7, -15 - rms)) * 10) / 10f;
        return m;
    }

    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int l = 2; l <= n; l <<= 1) {
            double a = -2 * Math.PI / l, wr = Math.cos(a), wi = Math.sin(a);
            for (int i = 0; i < n; i += l) {
                double cr = 1, ci = 0;
                for (int k = 0; k < l / 2; k++) {
                    int u = i + k, v = u + l / 2;
                    double xr = re[v] * cr - im[v] * ci, xi = re[v] * ci + im[v] * cr;
                    re[v] = re[u] - xr; im[v] = im[u] - xi;
                    re[u] += xr; im[u] += xi;
                    double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }
}
