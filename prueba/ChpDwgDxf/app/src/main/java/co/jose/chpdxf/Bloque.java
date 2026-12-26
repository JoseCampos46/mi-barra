package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** Una pieza con nombre: perfil, vidrio, empaque, tornillo… */
public final class Bloque {
    public static final int PERFIL = 0, VIDRIO = 1, MADERA = 2, EMPAQUE = 3, CHAZO = 4, TORNILLO = 5, TUERCA = 6, REMACHE = 7, OTRO = 8;
    public static final String[] TIPOS = {"Perfil", "Vidrio", "Madera", "Empaque", "Chazo", "Tornillo", "Tuerca", "Remache", "Otra pieza"};
    public static final String[] CAPAS = {"PERFILES", "VIDRIOS", "MADERAS", "EMPAQUES", "CHAZOS", "TORNILLOS", "TUERCAS", "REMACHES", "OTROS"};

    public String nombre = "", funcion = "";
    public int tipo = PERFIL;
    public final List<Anillo> anillos = new ArrayList<>();
    /** Rayas finas propias: la cruz de la cabeza y la rosca. */
    public final List<Curva> marcas = new ArrayList<>();
    public boolean revisar;      // el largo del tornillo lo puso la app
    public double largo, grueso; // tornillos
    public double cabX, cabY, dirX, dirY;   // asiento y rumbo del cuerpo
    public String capa;          // v1.3: el layer que traía (null = el de su tipo)
    public String duda = "";     // v1.3: "" = el nombre está seguro; si no, por qué hay que revisarlo
    int cuerpo = -1;             // cuál anillo es el cuerpo
    private double[] caja;
    private List<double[]> achurado;

    /** Una copia aparte, para cambiarla sin tocar la otra. */
    public Bloque copia() { Bloque b = new Bloque(); b.nombre = nombre; b.funcion = funcion; b.tipo = tipo; b.anillos.addAll(anillos); b.marcas.addAll(marcas); b.revisar = revisar; b.largo = largo; b.grueso = grueso; b.cabX = cabX; b.cabY = cabY; b.dirX = dirX; b.dirY = dirY; b.cuerpo = cuerpo; b.capa = capa; b.duda = duda; return b; }
    public int cuerpo() { return cuerpo; }
    public void cuerpo(int i) { cuerpo = i; }

    public double[] caja() { if (caja == null) caja = Anillo.caja(anillos); return caja; }
    public void cambio() { caja = null; achurado = null; }
    /** El área sin los huecos. */
    public double neta() { double a = 0; for (int i = 0; i < anillos.size(); i++) a += i == 0 ? anillos.get(i).area() : -anillos.get(i).area(); return Math.max(0, a); }
    public boolean cerrado() { for (Anillo a : anillos) if (!a.cerrado) return false; return !anillos.isEmpty(); }
    public List<double[]> achurado() { if (achurado == null) achurado = Achurado.de(this); return achurado; }
    /** La referencia sin el número de la copia: «Madera 10 mm (3)» → «Madera 10 mm». */
    public String ref() { return nombre.replaceAll(" \\(\\d+\\)$", ""); }
    public String titulo() {
        String f = funcion.isEmpty() ? (tipo == PERFIL || tipo == OTRO ? "" : TIPOS[tipo]) : funcion;
        return f.isEmpty() || ref().toLowerCase().startsWith(f.toLowerCase()) ? ref() : ref() + " · " + f;
    }

    public boolean adentro(double x, double y) { boolean d = false; for (Anillo a : anillos) if (a.adentro(x, y)) d = !d; return d; }

    public double distancia(double x, double y) {
        double m = 1e30;
        for (Anillo a : anillos) { double[] p = a.puntos(); int n = p.length / 2;
            for (int i = 0; i < n; i++) { int j = (i + 1) % n; double dx = p[2 * j] - p[2 * i], dy = p[2 * j + 1] - p[2 * i + 1], l = dx * dx + dy * dy, t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - p[2 * i]) * dx + (y - p[2 * i + 1]) * dy) / l));
                m = Math.min(m, Math.hypot(p[2 * i] + t * dx - x, p[2 * i + 1] + t * dy - y)); } }
        return m;
    }

    /** Pone (o cambia) el cuerpo del tornillo: rectángulo alargado y punta cónica, con su rosca. */
    public void ponerCuerpo(double L, double d) {
        largo = L; grueso = d;
        double ux = dirX, uy = dirY, vx = -uy, vy = ux, h = d / 2, p = Math.min(L * 0.4, d * 1.05);
        double[][] q = {{0, -h}, {L - p, -h}, {L, 0}, {L - p, h}, {0, h}};
        Anillo a = new Anillo(); a.cerrado = true;
        for (int i = 0; i < 5; i++) { double[] s = q[i], t = q[(i + 1) % 5]; a.tramos.add(Curva.recta(cabX + ux * s[0] + vx * s[1], cabY + uy * s[0] + vy * s[1], cabX + ux * t[0] + vx * t[1], cabY + uy * t[0] + vy * t[1])); }
        if (cuerpo >= 0) anillos.set(cuerpo, a); else { cuerpo = 0; anillos.add(0, a); }
        marcas.clear();
        double paso = Math.max(1, d * 0.35), inc = d * 0.21;
        for (double s = d * 0.25; s + inc <= L - p; s += paso) marcas.add(Curva.recta(cabX + ux * s - vx * h, cabY + uy * s - vy * h, cabX + ux * (s + inc) + vx * h, cabY + uy * (s + inc) + vy * h));
        cambio();
    }
}
