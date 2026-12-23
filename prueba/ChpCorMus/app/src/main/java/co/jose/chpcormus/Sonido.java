package co.jose.chpcormus;

import java.util.ArrayList;

/** El sonido que se está editando (estéreo, 44100) con deshacer y rehacer.
 *  Toda edición es "cambiar el pedazo [pos, pos+largo) por otro", así deshacer es fácil. */
public class Sonido {
    public static final int SR = 44100;
    public short[] L, R; public int n;
    public boolean cambiado = false;

    static class Paso { int pos, largoNuevo; short[] viejoL, viejoR; String que; Paso[] varios; }
    final ArrayList<Paso> atras = new ArrayList<>(), adelante = new ArrayList<>();
    static final int MAX = 30;

    public Sonido(short[] l, short[] r, int n) { L = l; R = r; this.n = n; }

    public double dur() { return n / (double) SR; }

    /** Cambia [pos,pos+largo) por nl/nr. Devuelve el paso para deshacer. */
    Paso cambiar(int pos, int largo, short[] nl, short[] nr, String que) {
        pos = Math.max(0, Math.min(n, pos)); largo = Math.max(0, Math.min(n - pos, largo));
        int nuevo = nl == null ? 0 : nl.length;
        Paso p = new Paso(); p.pos = pos; p.largoNuevo = nuevo; p.que = que;
        p.viejoL = new short[largo]; p.viejoR = new short[largo];
        System.arraycopy(L, pos, p.viejoL, 0, largo); System.arraycopy(R, pos, p.viejoR, 0, largo);
        if (nuevo == largo) {
            if (nuevo > 0) { System.arraycopy(nl, 0, L, pos, nuevo); System.arraycopy(nr, 0, R, pos, nuevo); }
        } else {
            int m = n - largo + nuevo;
            short[] a = new short[m], b = new short[m];
            System.arraycopy(L, 0, a, 0, pos); System.arraycopy(R, 0, b, 0, pos);
            if (nuevo > 0) { System.arraycopy(nl, 0, a, pos, nuevo); System.arraycopy(nr, 0, b, pos, nuevo); }
            System.arraycopy(L, pos + largo, a, pos + nuevo, n - pos - largo); System.arraycopy(R, pos + largo, b, pos + nuevo, n - pos - largo);
            L = a; R = b; n = m;
        }
        cambiado = true;
        return p;
    }

    void guardarPaso(Paso p) { atras.add(p); if (atras.size() > MAX) atras.remove(0); adelante.clear(); }

    Paso aplicarInverso(Paso p) {
        if (p.varios != null) {
            Paso v = new Paso(); v.que = p.que; v.varios = new Paso[p.varios.length];
            for (int i = p.varios.length - 1, k = 0; i >= 0; i--, k++) v.varios[k] = aplicarInverso(p.varios[i]);
            return v;
        }
        return cambiar(p.pos, p.largoNuevo, p.viejoL, p.viejoR, p.que);
    }

    public String deshacer() { if (atras.isEmpty()) return null; Paso p = atras.remove(atras.size() - 1); adelante.add(aplicarInverso(p)); return p.que; }
    public String rehacer() { if (adelante.isEmpty()) return null; Paso p = adelante.remove(adelante.size() - 1); atras.add(aplicarInverso(p)); return p.que; }
    public boolean puedeDeshacer() { return !atras.isEmpty(); }
    public boolean puedeRehacer() { return !adelante.isEmpty(); }

    short[][] copia(int a, int b) {
        short[] l = new short[b - a], r = new short[b - a];
        System.arraycopy(L, a, l, 0, b - a); System.arraycopy(R, a, r, 0, b - a);
        return new short[][]{l, r};
    }

    // ----------------------------------------------------------- herramientas
    public void eliminar(int a, int b) { guardarPaso(cambiar(a, b - a, null, null, "Eliminar")); }

    public void dejar(int a, int b) {
        Paso p = new Paso(); p.que = "Dejar solo el pedazo";
        Paso cola = cambiar(b, n - b, null, null, p.que);
        Paso cabeza = cambiar(0, a, null, null, p.que);
        p.varios = new Paso[]{cola, cabeza};
        guardarPaso(p);
    }

    public void silencio(int a, int b) {
        guardarPaso(cambiar(a, b - a, new short[b - a], new short[b - a], "Silencio"));
    }

    /** entrada = sube de a poquito; si no, baja de a poquito. */
    public void fade(int a, int b, boolean entrada) {
        short[][] c = copia(a, b); int m = b - a;
        for (int i = 0; i < m; i++) {
            double x = m > 1 ? i / (double) (m - 1) : 1; double g = entrada ? x : 1 - x; g = g * g * (3 - 2 * g);
            c[0][i] = (short) (c[0][i] * g); c[1][i] = (short) (c[1][i] * g);
        }
        guardarPaso(cambiar(a, m, c[0], c[1], entrada ? "Fade de entrada" : "Fade de salida"));
    }

    public void volumen(int a, int b, double db) {
        short[][] c = copia(a, b); double g = Math.pow(10, db / 20.0);
        for (int i = 0; i < c[0].length; i++) {
            c[0][i] = (short) Math.max(-32767, Math.min(32767, Math.round(c[0][i] * g)));
            c[1][i] = (short) Math.max(-32767, Math.min(32767, Math.round(c[1][i] * g)));
        }
        guardarPaso(cambiar(a, b - a, c[0], c[1], "Volumen"));
    }

    public void pegar(int pos, short[] l, short[] r, String que) { guardarPaso(cambiar(pos, 0, l, r, que)); }

    /** Quita el silencio del principio y del final. Devuelve los segundos quitados. */
    public double quitarSilencios() {
        int umbral = 180, a = 0, b = n;
        while (a < n && Math.abs(L[a]) < umbral && Math.abs(R[a]) < umbral) a++;
        while (b > a && Math.abs(L[b - 1]) < umbral && Math.abs(R[b - 1]) < umbral) b--;
        a = Math.max(0, a - SR / 20); b = Math.min(n, b + SR / 10);
        if (a == 0 && b == n) return 0;
        double quitado = (a + (n - b)) / (double) SR;
        dejar(a, b);
        atras.get(atras.size() - 1).que = "Quitar silencios";
        return quitado;
    }

    /** Picos (mín y máx) por grupos de "paso" muestras, para dibujar rápido. */
    public short[] picos(int paso) {
        int k = (n + paso - 1) / paso; short[] p = new short[k * 2];
        for (int i = 0; i < k; i++) {
            int a = i * paso, b = Math.min(n, a + paso); short mn = 0, mx = 0;
            for (int j = a; j < b; j++) { int v = (L[j] + R[j]) >> 1; if (v < mn) mn = (short) v; if (v > mx) mx = (short) v; }
            p[2 * i] = mn; p[2 * i + 1] = mx;
        }
        return p;
    }
}
