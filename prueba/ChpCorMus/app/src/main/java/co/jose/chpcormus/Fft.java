package co.jose.chpcormus;

/** Transformada rápida de Fourier (radix 2), para que Alex oiga el ritmo de la canción. */
public class Fft {
    final int n; final float[] cs, sn; final int[] rev;

    public Fft(int n) {
        this.n = n; cs = new float[n / 2]; sn = new float[n / 2]; rev = new int[n];
        for (int i = 0; i < n / 2; i++) { cs[i] = (float) Math.cos(-2 * Math.PI * i / n); sn[i] = (float) Math.sin(-2 * Math.PI * i / n); }
        int bits = Integer.numberOfTrailingZeros(n);
        for (int i = 0; i < n; i++) rev[i] = Integer.reverse(i) >>> (32 - bits);
    }

    public void hacer(float[] re, float[] im) {
        for (int i = 0; i < n; i++) {
            int j = rev[i];
            if (j > i) { float t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int tam = 2; tam <= n; tam <<= 1) {
            int mitad = tam >> 1, paso = n / tam;
            for (int i = 0; i < n; i += tam) {
                for (int k = 0; k < mitad; k++) {
                    float wr = cs[k * paso], wi = sn[k * paso];
                    int a = i + k, b = a + mitad;
                    float tr = re[b] * wr - im[b] * wi, ti = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - tr; im[b] = im[a] - ti;
                    re[a] += tr; im[a] += ti;
                }
            }
        }
    }
}
