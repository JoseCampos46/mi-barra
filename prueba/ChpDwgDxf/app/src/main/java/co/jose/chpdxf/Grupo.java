package co.jose.chpdxf;

import java.util.ArrayList;
import java.util.List;

/** v10.2 · Algo del plano que se coge completo: una cota, un achurado, una puerta… */
public final class Grupo {
    public static final int BLOQUE = 0, COTA = 1, ACHURADO = 2;
    public String nombre = ""; public int clase;
    /** color 0 = el de la entidad. La capa de cada trazo es un número en «capas». */
    public final List<Trazo> t = new ArrayList<>();
    public String[] capas = {"0"};
    private double[] caja; private List<Curva> bordes;

    public double[] caja() { if (caja == null) { caja = new double[]{1e30, 1e30, -1e30, -1e30}; for (Trazo q : t) q.caja(caja); } return caja; }
    /** Por dónde se puede coger con el cuadrito. */
    public List<Curva> bordes() {
        if (bordes == null) { bordes = new ArrayList<>(); for (Trazo q : t) { if (q.p == null) continue; int n = q.p.length / 2, s = 0, ini = 0; for (int i = 0; i < n; i++) { if (q.cortes != null && s < q.cortes.length && q.cortes[s] == 2 * i) { ini = i; s++; } int j = i + 1; boolean fin = j == n || (q.cortes != null && s < q.cortes.length && q.cortes[s] == 2 * j); if (fin) { if (!q.cerrado) continue; j = ini; } bordes.add(Curva.recta(q.p[2 * i], q.p[2 * i + 1], q.p[2 * j], q.p[2 * j + 1])); } } }
        return bordes;
    }
}
