package co.jose.chpcormus;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;

/** v2.0: el cerebro que saca SEIS partes (HTDemucs 6s, gratis): batería, bajo, lo demás, voz, guitarra y piano.
 *  Aquí van las matemáticas; la red la corre {@link Modelo} (en el celular, ONNX Runtime).
 *  Cada parte se va escribiendo en el disco mientras sale, para no llenar la memoria del celular. */
public final class Seis {
    public interface Modelo { void correr(float[] mezcla, float[] espectro, float[] frec, float[] tiempo) throws Exception; }

    /** Orden en que las entrega la red. */
    public static final int BATERIA = 0, BAJO = 1, DEMAS = 2, VOZ = 3, GUITARRA = 4, PIANO = 5;
    public static final String[] ARCHIVO = {"bateria", "bajo", "demas", "voz", "guitarra", "piano"};

    public static final int LARGO = 171990, HOP = 1024, NFFT = 4096, F = 2048, T = 168, BORDE = HOP / 2 * 3;
    /** Cada pedazo nuevo arranca aquí; el resto se cruza con el anterior para que no se oiga la unión. */
    public static final int PASO = LARGO * 3 / 4;

    final Fft fft = new Fft(NFFT);
    final float[] win = new float[NFFT], re = new float[NFFT], im = new float[NFFT];
    final float[] mezcla = new float[2 * LARGO], espectro = new float[2 * F * T * 2];
    final float[] frec = new float[6 * 4 * F * T], tiempo = new float[6 * 2 * LARGO];
    final float[] relleno = new float[2 * (BORDE * 2 + T * HOP)], suma = new float[2 * (BORDE * 2 + T * HOP + NFFT)];
    final float[] peso = new float[LARGO];

    public Seis() {
        for (int i = 0; i < NFFT; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / NFFT));
        for (int i = 0; i < LARGO; i++) peso[i] = Math.min(i + 1, LARGO - i) / (LARGO / 2f);
    }

    public static int pedazos(int n) { return (n + PASO - 1) / PASO; }

    /** Separa [ini, ini+n) y deja 0.raw … 5.raw (estéreo de 16 bits) en la carpeta. Si ya había algo hecho, sigue desde ahí. */
    public void separar(short[] L, short[] R, int ini, int n, Modelo mod, Mdx.Avance av, File dir) throws Exception {
        dir.mkdirs();
        double s = 0, s2 = 0;
        for (int i = 0; i < n; i++) { double v = (L[ini + i] + R[ini + i]) / 65536.0; s += v; s2 += v * v; }
        float media = (float) (s / n), desv = (float) Math.sqrt(Math.max(1e-12, s2 / n - (s / n) * (s / n))) + 1e-5f;
        int total = pedazos(n), hechos = total;
        RandomAccessFile[] sal = new RandomAccessFile[6];
        try {
            for (int k = 0; k < 6; k++) { sal[k] = new RandomAccessFile(new File(dir, k + ".raw"), "rw"); hechos = Math.min(hechos, sal[k].length() >= n * 4L ? total : (int) (sal[k].length() / (PASO * 4L))); }
            if (hechos >= total) return;
            for (int k = 0; k < 6; k++) { sal[k].setLength(hechos * (PASO * 4L)); sal[k].seek(hechos * (PASO * 4L)); }
            float[] acum = new float[12 * LARGO], pes = new float[LARGO];
            byte[] b = new byte[PASO * 4];
            long t0 = System.currentTimeMillis(); int nuevos = 0;
            for (int k = Math.max(0, hechos - 1); k < total; k++) {
                if (av != null && av.cancelado()) throw new InterruptedException();
                int a = k * PASO, util = Math.min(LARGO, n - a);
                for (int c = 0; c < 2; c++) {
                    short[] x = c == 0 ? L : R;
                    for (int i = 0; i < LARGO; i++) mezcla[c * LARGO + i] = i < util ? (x[ini + a + i] / 32768f - media) / desv : 0f;
                }
                directa();
                mod.correr(mezcla, espectro, frec, tiempo);
                for (int q = 0; q < 6; q++) {
                    inversa(q);
                    for (int c = 0; c < 2; c++) {
                        int o = (q * 2 + c) * LARGO, h = c * (suma.length / 2) + BORDE;
                        for (int i = 0; i < util; i++) acum[o + i] += (suma[h + i] / 1.5f + tiempo[o + i]) * peso[i];
                    }
                }
                for (int i = 0; i < util; i++) pes[i] += peso[i];
                int listo = Math.min(PASO, n - a);
                if (k >= hechos) for (int q = 0; q < 6; q++) {
                    int o = q * 2 * LARGO;
                    for (int i = 0; i < listo; i++) {
                        // la media solo va una vez en la mezcla: se reparte entre las seis
                        int l = corto((acum[o + i] / pes[i] * desv + media / 6) * 32768f), r = corto((acum[o + LARGO + i] / pes[i] * desv + media / 6) * 32768f);
                        b[4 * i] = (byte) l; b[4 * i + 1] = (byte) (l >> 8); b[4 * i + 2] = (byte) r; b[4 * i + 3] = (byte) (r >> 8);
                    }
                    sal[q].write(b, 0, listo * 4);
                }
                // correr lo que se cruza con el siguiente
                int cola = LARGO - PASO;
                for (int q = 0; q < 12; q++) { System.arraycopy(acum, q * LARGO + PASO, acum, q * LARGO, cola); java.util.Arrays.fill(acum, q * LARGO + cola, (q + 1) * LARGO, 0f); }
                System.arraycopy(pes, PASO, pes, 0, cola); java.util.Arrays.fill(pes, cola, LARGO, 0f);
                nuevos++;
                if (av != null) {
                    long falta = (System.currentTimeMillis() - t0) * (total - k - 1) / nuevos / 1000;
                    av.pct((k + 1) * 100 / total, "Sacando los instrumentos" + (k + 1 < total ? " · faltan " + (falta >= 60 ? (falta + 30) / 60 + " min" : falta + " s") : ""));
                }
            }
        } finally { for (RandomAccessFile f : sal) if (f != null) f.close(); }
    }

    static int corto(float v) { return Math.max(-32767, Math.min(32767, Math.round(v))); }

    /** Los dos lados se pasan juntos (uno en la parte real y otro en la imaginaria): la mitad del trabajo. */
    void directa() {
        int m = relleno.length / 2, der = m - BORDE - LARGO;
        for (int c = 0; c < 2; c++) {
            int o = c * m, x = c * LARGO;
            for (int i = 0; i < BORDE; i++) relleno[o + i] = mezcla[x + BORDE - i];
            System.arraycopy(mezcla, x, relleno, o + BORDE, LARGO);
            for (int i = 0; i < der; i++) relleno[o + BORDE + LARGO + i] = mezcla[x + LARGO - 2 - i];
        }
        float g = 1f / 64f;   // raíz de 4096
        for (int t = 0; t < T; t++) {
            int o = t * HOP;
            for (int i = 0; i < NFFT; i++) { re[i] = relleno[o + i] * win[i]; im[i] = relleno[m + o + i] * win[i]; }
            fft.hacer(re, im);
            for (int f = 0; f < F; f++) {
                int e = (NFFT - f) & (NFFT - 1);
                int a = (f * T + t) * 2, b = (F * T + f * T + t) * 2;
                espectro[a] = (re[f] + re[e]) * 0.5f * g; espectro[a + 1] = (im[f] - im[e]) * 0.5f * g;
                espectro[b] = (im[f] + im[e]) * 0.5f * g; espectro[b + 1] = (re[e] - re[f]) * 0.5f * g;
            }
        }
    }

    /** Vuelve sonido la parte q; queda en «suma» (lado izquierdo y derecho). */
    void inversa(int q) {
        java.util.Arrays.fill(suma, 0f);
        int m = suma.length / 2, FT = F * T, base = q * 4 * FT;
        float g = 1f / 64f;
        for (int t = 0; t < T; t++) {
            re[F] = 0; im[F] = 0;
            for (int f = 0; f < F; f++) {
                int p = base + f * T + t;
                float a = frec[p], b = frec[p + FT], c = frec[p + 2 * FT], d = frec[p + 3 * FT];
                if (f == 0) { re[0] = a; im[0] = -c; continue; }
                // se guarda conjugado: la inversa sale con la misma transformada
                re[f] = a - d; im[f] = -(b + c);
                re[NFFT - f] = a + d; im[NFFT - f] = -(c - b);
            }
            fft.hacer(re, im);
            int o = t * HOP;
            for (int i = 0; i < NFFT; i++) { float w = win[i] * g; suma[o + i] += re[i] * w; suma[m + o + i] -= im[i] * w; }
        }
    }
}
