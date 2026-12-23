package co.jose.chpcormus;

/** Transformada de Fourier para tamaños como 7680 = 15 x 512 (un pedazo impar chiquito
 *  por una potencia de 2). La usa la IA que separa la voz. No pide memoria nueva al trabajar. */
public final class FftMixto {
    public final int n, m, p;          // n = m * p ; m impar pequeño, p potencia de 2
    final Fft fftP;
    final float[] dCos, dSin;          // DFT de tamaño m
    final float[] tCos, tSin;          // giros W_n^(n2*k1)
    final float[] aRe, aIm, bRe, bIm;  // trabajo

    public FftMixto(int n) {
        this.n = n;
        int q = n; int pp = 1;
        while (q % 2 == 0) { q /= 2; pp *= 2; }
        m = q; p = pp;
        fftP = new Fft(p);
        dCos = new float[m * m]; dSin = new float[m * m];
        for (int a = 0; a < m; a++) for (int b = 0; b < m; b++) {
            double ang = -2 * Math.PI * ((long) a * b % m) / m;
            dCos[a * m + b] = (float) Math.cos(ang); dSin[a * m + b] = (float) Math.sin(ang);
        }
        tCos = new float[m * p]; tSin = new float[m * p];
        for (int k1 = 0; k1 < m; k1++) for (int n2 = 0; n2 < p; n2++) {
            double ang = -2 * Math.PI * ((long) n2 * k1 % n) / n;
            tCos[k1 * p + n2] = (float) Math.cos(ang); tSin[k1 * p + n2] = (float) Math.sin(ang);
        }
        aRe = new float[n]; aIm = new float[n]; bRe = new float[p]; bIm = new float[p];
    }

    /** Transformada directa en el sitio. x[n1*p + n2] -> X[k1 + m*k2]. */
    public void directa(float[] re, float[] im) {
        // 1) DFT de tamaño m sobre n1, para cada n2; guardar en a[k1*p + n2] y girar
        for (int n2 = 0; n2 < p; n2++) {
            for (int k1 = 0; k1 < m; k1++) {
                float sr = 0, si = 0; int base = k1 * m;
                for (int n1 = 0; n1 < m; n1++) {
                    float xr = re[n1 * p + n2], xi = im[n1 * p + n2];
                    float c = dCos[base + n1], s = dSin[base + n1];
                    sr += xr * c - xi * s; si += xr * s + xi * c;
                }
                int t = k1 * p + n2; float c = tCos[t], s = tSin[t];
                aRe[t] = sr * c - si * s; aIm[t] = sr * s + si * c;
            }
        }
        // 2) FFT de tamaño p sobre n2 para cada k1
        for (int k1 = 0; k1 < m; k1++) {
            System.arraycopy(aRe, k1 * p, bRe, 0, p); System.arraycopy(aIm, k1 * p, bIm, 0, p);
            fftP.hacer(bRe, bIm);
            for (int k2 = 0; k2 < p; k2++) { re[k1 + m * k2] = bRe[k2]; im[k1 + m * k2] = bIm[k2]; }
        }
    }

    /** Inversa (con la división por n). */
    public void inversa(float[] re, float[] im) {
        for (int i = 0; i < n; i++) im[i] = -im[i];
        directa(re, im);
        float g = 1f / n;
        for (int i = 0; i < n; i++) { re[i] *= g; im[i] = -im[i] * g; }
    }
}
