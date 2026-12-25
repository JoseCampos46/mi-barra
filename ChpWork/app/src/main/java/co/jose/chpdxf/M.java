package co.jose.chpdxf;

/** Matrices de 2D: {a,b,c,d,e,f}. */
public final class M {
    private M() { }
    public static double[] nada() { return new double[]{1, 0, 0, 1, 0, 0}; }
    public static double x(double[] m, double x, double y) { return m[0] * x + m[2] * y + m[4]; }
    public static double y(double[] m, double x, double y) { return m[1] * x + m[3] * y + m[5]; }
    /** Primero n y después m. */
    public static double[] por(double[] m, double[] n) {
        return new double[]{m[0] * n[0] + m[2] * n[1], m[1] * n[0] + m[3] * n[1], m[0] * n[2] + m[2] * n[3], m[1] * n[2] + m[3] * n[3],
                m[0] * n[4] + m[2] * n[5] + m[4], m[1] * n[4] + m[3] * n[5] + m[5]};
    }
    public static double[] alReves(double[] m) {
        double d = m[0] * m[3] - m[1] * m[2];
        if (Math.abs(d) < 1e-15) return nada();
        double a = m[3] / d, b = -m[1] / d, c = -m[2] / d, e = m[0] / d;
        return new double[]{a, b, c, e, -(a * m[4] + c * m[5]), -(b * m[4] + e * m[5])};
    }
    public static double[] giro(double ang, double x, double y) { return new double[]{Math.cos(ang), Math.sin(ang), -Math.sin(ang), Math.cos(ang), x, y}; }
}
