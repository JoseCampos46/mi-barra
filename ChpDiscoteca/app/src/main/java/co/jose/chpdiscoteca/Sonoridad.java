package co.jose.chpdiscoteca;

/** Mide qué tan duro suena un disco entero, como lo siente el oído (norma BS.1770, la misma de la radio y Spotify). */
public class Sonoridad {
    final double[][] z = new double[2][4];
    final int paso; int n; double suma;
    double[] cuartos = new double[4096]; int nc;
    public float pico;

    public Sonoridad(int hz) {
        double K = Math.tan(Math.PI * 1681.974450955533 / hz), Q = 0.7071752369554196, Vh = Math.pow(10, 3.999843853973347 / 20), Vb = Math.pow(Vh, 0.4996667741545416), a0 = 1 + K / Q + K * K;
        b1[0] = (Vh + Vb * K / Q + K * K) / a0; b1[1] = 2 * (K * K - Vh) / a0; b1[2] = (Vh - Vb * K / Q + K * K) / a0; a1[1] = 2 * (K * K - 1) / a0; a1[2] = (1 - K / Q + K * K) / a0;
        K = Math.tan(Math.PI * 38.13547087602444 / hz); Q = 0.5003270373238773; a0 = 1 + K / Q + K * K;
        a2[1] = 2 * (K * K - 1) / a0; a2[2] = (1 - K / Q + K * K) / a0;
        paso = hz / 10;
    }
    final double[] b1 = new double[3], a1 = new double[3], a2 = new double[3];

    public void oir(float l, float r) {
        float m = Math.max(Math.abs(l), Math.abs(r));
        if (m > pico) pico = m;
        double x = filtro(l, z[0]), y = filtro(r, z[1]);
        suma += x * x + y * y;
        if (++n == paso) { if (nc == cuartos.length) cuartos = java.util.Arrays.copyOf(cuartos, nc * 2); cuartos[nc++] = suma / paso; suma = 0; n = 0; }
    }
    double filtro(double x, double[] s) {
        double y = b1[0] * x + s[0];
        s[0] = b1[1] * x - a1[1] * y + s[1]; s[1] = b1[2] * x - a1[2] * y;
        double w = y + s[2];
        s[2] = -2 * y - a2[1] * w + s[3]; s[3] = y - a2[2] * w;
        return w;
    }
    /** En LUFS: un disco moderno muy duro da -8; uno viejo y bajito, -22. NaN si es silencio. */
    public double lufs() {
        double[] q = new double[Math.max(0, nc - 3)];
        for (int i = 0; i < q.length; i++) q[i] = (cuartos[i] + cuartos[i + 1] + cuartos[i + 2] + cuartos[i + 3]) / 4;
        double s = 0; int k = 0;
        double t = Math.pow(10, (-70 + 0.691) / 10);
        for (double v : q) if (v > t) { s += v; k++; }
        if (k == 0) return Double.NaN;
        t = Math.max(t, s / k / 10);
        s = 0; k = 0;
        for (double v : q) if (v > t) { s += v; k++; }
        return k == 0 ? Double.NaN : -0.691 + 10 * Math.log10(s / k);
    }
}
