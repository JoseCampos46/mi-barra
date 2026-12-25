package co.jose.chpdxf;

/** Un bloque puesto en el montaje. */
public final class Pieza {
    public Bloque b;
    public double[] m;
    public int color;          // índice en Dibujo.TONOS (0 = gris)
    public boolean solido;     // accesorios: false = achurado, true = color sólido
    public Pieza(Bloque b, double[] m) { this.b = b; this.m = m; }

    public double[] caja() {
        double[] c = {1e30, 1e30, -1e30, -1e30};
        for (Anillo a : b.anillos) { double[] p = a.puntos(); for (int i = 0; i + 1 < p.length; i += 2) Anillo.meter(c, M.x(m, p[i], p[i + 1]), M.y(m, p[i], p[i + 1])); }
        return c;
    }
}
