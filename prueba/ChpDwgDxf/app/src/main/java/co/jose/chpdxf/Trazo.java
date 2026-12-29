package co.jose.chpdxf;

/** Algo que se pinta: una línea seguida de puntos, un relleno o un letrero. */
public final class Trazo {
    public int capa, capa2 = -1, color = 0xFF000000;   // capa2 = la del bloque, si está congelada
    public double[] p;                // x,y seguidos
    public boolean lleno, cerrado, infinita;
    public int[] cortes;              // en un relleno con huecos: dónde empieza cada contorno
    public double[] guiones; public double grosor;     // grosor en unidades del dibujo; negativo = centésimas de milímetro en el papel
    public String txt; public double x, y, alto, giro, estira = 1; public int ax, ay;   // ax 0 izq 1 centro 2 der · ay 0 piso 1 abajo 2 medio 3 arriba

    public static Trazo linea(double... p) { Trazo t = new Trazo(); t.p = p; return t; }
    public static Trazo relleno(double... p) { Trazo t = new Trazo(); t.p = p; t.lleno = true; t.cerrado = true; return t; }
    public static Trazo letrero(String s, double x, double y, double alto, double giro) { Trazo t = new Trazo(); t.txt = s; t.x = x; t.y = y; t.alto = alto; t.giro = giro; t.ax = 1; t.ay = 2; return t; }

    /** Copia pasada por la matriz. */
    public Trazo mover(double[] m) {
        Trazo t = new Trazo(); t.capa = capa; t.capa2 = capa2; t.color = color; t.lleno = lleno; t.cerrado = cerrado; t.cortes = cortes; t.guiones = guiones; t.infinita = infinita; double e = Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2])); t.grosor = grosor > 0 ? grosor * e : grosor;
        if (p != null) { t.p = new double[p.length]; for (int i = 0; i + 1 < p.length; i += 2) { t.p[i] = M.x(m, p[i], p[i + 1]); t.p[i + 1] = M.y(m, p[i], p[i + 1]); } }
        if (txt != null) {
            t.txt = txt; t.x = M.x(m, x, y); t.y = M.y(m, x, y); double c = Math.cos(giro), s = Math.sin(giro), dx = m[0] * c + m[2] * s, dy = m[1] * c + m[3] * s, ux = -m[0] * s + m[2] * c, uy = -m[1] * s + m[3] * c, ld = Math.hypot(dx, dy), lu = Math.hypot(ux, uy); t.giro = Math.atan2(dy, dx); t.alto = alto * lu; t.estira = lu < 1e-9 ? estira : estira * ld / lu; t.ax = ax; t.ay = ay;
            if (dx * uy - dy * ux < 0) {   // espejo: el letrero se sigue leyendo al derecho
                if (Math.cos(t.giro) < -1e-6) { t.giro += Math.PI; t.ax = 2 - ax; } else t.ay = ay == 0 || ay == 1 ? 3 : ay == 3 ? 1 : 2; }
        }
        return t;
    }

    public void caja(double[] b) {
        if (p != null && !infinita) for (int i = 0; i + 1 < p.length; i += 2) Anillo.meter(b, p[i], p[i + 1]);
        if (txt != null) { double w = ancho(), h = alto, x0 = ax == 0 ? 0 : ax == 1 ? -w / 2 : -w, y0 = ay == 3 ? -h : ay == 2 ? -h / 2 : 0, c = Math.cos(giro), s = Math.sin(giro); for (int i = 0; i < 4; i++) { double X = x0 + (i % 2) * w, Y = y0 + (i / 2) * h; Anillo.meter(b, x + X * c - Y * s, y + X * s + Y * c); } }
    }
    public double ancho() { return txt == null ? 0 : txt.length() * alto * 0.78 * estira; }
}
