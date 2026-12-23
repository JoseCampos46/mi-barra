package co.jose.chpcormus;

/** La IA que separa la voz (red MDX de UVR, gratis). Aquí va la parte de matemáticas:
 *  pasar el sonido a "colores" (espectro), dárselo a la red y volverlo sonido.
 *  La red en sí la corre {@link Modelo} (en el celular, ONNX Runtime). */
public final class Mdx {
    public interface Modelo { void correr(float[] entrada, float[] salida) throws Exception; }
    public interface Avance { void pct(int p, String que); boolean cancelado(); }

    public static final int NFFT = 7680, HOP = 1024, DIMF = 3072, DIMT = 256;
    public static final float COMP = 1.021f;
    public static final int CHUNK = HOP * (DIMT - 1), TRIM = NFFT / 2, GEN = CHUNK - 2 * TRIM;

    final FftMixto fft = new FftMixto(NFFT);
    final float[] win = new float[NFFT];
    final float[] wsum;               // suma de ventanas al cuadrado (igual para todos los pedazos)
    final float[] re = new float[NFFT], im = new float[NFFT];
    final float[] entrada = new float[4 * DIMF * DIMT], salida = new float[4 * DIMF * DIMT];
    final float[] pad = new float[CHUNK + NFFT];
    final float[] ola = new float[NFFT + HOP * (DIMT - 1)];

    public Mdx() {
        for (int i = 0; i < NFFT; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / NFFT));
        wsum = new float[NFFT + HOP * (DIMT - 1)];
        for (int t = 0; t < DIMT; t++) for (int i = 0; i < NFFT; i++) wsum[t * HOP + i] += win[i] * win[i];
    }

    /** Separa la voz de una canción estéreo (L,R a 44100). Devuelve la voz {vL, vR}. */
    public short[][] separar(short[] L, short[] R, int n, Modelo mod, Avance av) throws Exception { return separar(L, R, n, mod, av, null); }

    /** Igual, pero guarda cada pedazo ya hecho en la carpeta «trozos»: si el celular cierra la app,
     *  al volver Alex sigue desde donde iba y no empieza de cero. */
    public short[][] separar(short[] L, short[] R, int n, Modelo mod, Avance av, java.io.File trozos) throws Exception {
        if (trozos != null) trozos.mkdirs();
        int padFin = GEN - n % GEN;
        int total = n + padFin;
        short[] vL = new short[n], vR = new short[n];
        float[][] w = new float[2][CHUNK];
        int pedazos = total / GEN, k = 0;
        long t0 = System.currentTimeMillis(); int hechos = 0;
        for (int i = 0; i < total; i += GEN, k++) {
            if (av != null && av.cancelado()) throw new InterruptedException();
            java.io.File tf = trozos == null ? null : new java.io.File(trozos, k + ".raw");
            if (tf != null && tf.length() == (long) Math.min(GEN, n - i) * 4) {
                // este pedazo ya estaba hecho de antes
                leerTrozo(tf, vL, vR, i, Math.min(GEN, n - i));
                if (av != null) av.pct((k + 1) * 100 / pedazos, "Siguiendo donde iba…");
                continue;
            }
            // ventana de la mezcla: [i - TRIM, i - TRIM + CHUNK) con ceros afuera
            for (int c = 0; c < 2; c++) {
                short[] s = c == 0 ? L : R; float[] d = w[c];
                for (int j = 0; j < CHUNK; j++) { int q = i - TRIM + j; d[j] = (q >= 0 && q < n) ? s[q] / 32768f : 0f; }
            }
            // espectro de los dos lados -> entrada [1,4,F,T]: L re, L im, R re, R im
            for (int c = 0; c < 2; c++) stft(w[c], c);
            mod.correr(entrada, salida);
            for (int c = 0; c < 2; c++) {
                float[] out = istft(c);
                short[] dst = c == 0 ? vL : vR;
                for (int j = 0; j < GEN; j++) {
                    int q = i + j; if (q >= n) break;
                    float v = out[TRIM + j] * COMP * 32768f;
                    dst[q] = (short) Math.max(-32767, Math.min(32767, v));
                }
            }
            if (tf != null) escribirTrozo(tf, vL, vR, i, Math.min(GEN, n - i));
            hechos++;
            if (av != null) {
                long seg = (System.currentTimeMillis() - t0) / 1000;
                long falta = seg * (pedazos - k - 1) / hechos;
                av.pct((k + 1) * 100 / pedazos, "Separando la voz · faltan " + (falta >= 60 ? (falta / 60) + " min " : "") + (falta % 60) + " s");
            }
        }
        return new short[][]{vL, vR};
    }

    static void escribirTrozo(java.io.File f, short[] a, short[] b, int i, int m) throws java.io.IOException {
        java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocate(m * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int j = 0; j < m; j++) { bb.putShort(a[i + j]); bb.putShort(b[i + j]); }
        java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(tmp)) { o.write(bb.array()); o.getFD().sync(); }
        if (!tmp.renameTo(f)) throw new java.io.IOException("no se pudo guardar el avance");
    }
    static void leerTrozo(java.io.File f, short[] a, short[] b, int i, int m) throws java.io.IOException {
        byte[] x = new byte[m * 4];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f))) { in.readFully(x); }
        java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(x).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int j = 0; j < m; j++) { a[i + j] = bb.getShort(); b[i + j] = bb.getShort(); }
    }

    /** STFT al estilo de torch (center=True, reflejo) para un lado; llena la entrada. */
    void stft(float[] x, int lado) {
        int h = NFFT / 2;
        // reflejo en los bordes
        for (int j = 0; j < CHUNK + NFFT; j++) {
            int q = j - h;
            if (q < 0) q = -q; else if (q >= CHUNK) q = 2 * (CHUNK - 1) - q;
            pad[j] = x[q];
        }
        int base = lado * 2 * DIMF * DIMT;
        for (int t = 0; t < DIMT; t++) {
            int o = t * HOP;
            for (int i = 0; i < NFFT; i++) { re[i] = pad[o + i] * win[i]; im[i] = 0; }
            fft.directa(re, im);
            for (int f = 0; f < DIMF; f++) {
                entrada[base + f * DIMT + t] = re[f];
                entrada[base + DIMF * DIMT + f * DIMT + t] = im[f];
            }
        }
    }

    /** Vuelve sonido la salida de la red (un lado). Devuelve CHUNK muestras en ola[h..h+CHUNK). */
    float[] istft(int lado) {
        java.util.Arrays.fill(ola, 0f);
        int base = lado * 2 * DIMF * DIMT;
        for (int t = 0; t < DIMT; t++) {
            java.util.Arrays.fill(re, 0f); java.util.Arrays.fill(im, 0f);
            for (int f = 0; f < DIMF; f++) {
                re[f] = salida[base + f * DIMT + t];
                im[f] = salida[base + DIMF * DIMT + f * DIMT + t];
            }
            // espectro hermítico para que salga real
            for (int f = 1; f < DIMF; f++) { re[NFFT - f] = re[f]; im[NFFT - f] = -im[f]; }
            im[0] = 0;
            fft.inversa(re, im);
            int o = t * HOP;
            for (int i = 0; i < NFFT; i++) ola[o + i] += re[i] * win[i];
        }
        int h = NFFT / 2;
        float[] r = new float[CHUNK];
        for (int j = 0; j < CHUNK; j++) { float ws = wsum[h + j]; r[j] = ws > 1e-8f ? ola[h + j] / ws : 0f; }
        return r;
    }
}
