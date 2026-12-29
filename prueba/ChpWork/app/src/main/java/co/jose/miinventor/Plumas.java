package co.jose.miinventor;

import android.content.SharedPreferences;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import co.jose.chpdxf.Completo;
import co.jose.chpdxf.DibujoCapas;

/** v10.2 · Las plumas: un grosor para cada color del dibujo, como en AutoCAD. Se guardan varias hojas de plumas. */
final class Plumas implements DibujoCapas.Plumas {
    static final int NEGRO = 0, SENCILLA = 1, COLORES = 2, MAGENTA = 0xFFFF00FF, VERDE = 0xFF00FF00, AZUL = 0xFF0000FF;
    static final double[] GRUESOS = {0.05, 0.09, 0.13, 0.15, 0.18, 0.20, 0.25, 0.30, 0.35, 0.40, 0.50, 0.53, 0.60, 0.70, 0.80, 0.90, 1.00, 1.06, 1.20, 1.40, 1.58, 2.00, 2.11};
    private static final double PAREJO = 0.20;
    int modo; String nombre = "Normal"; private final Map<Integer, Double> mm = new HashMap<>(); private final SharedPreferences pr;

    Plumas(SharedPreferences pr) { this.pr = pr; modo = pr.getInt("pl_modo", NEGRO); abrir(pr.getString("pl_actual", "Normal")); }
    List<String> hojas() { return new ArrayList<>(Arrays.asList(pr.getString("pl_hojas", "Normal").split("\n"))); }
    void abrir(String n) { nombre = n; mm.clear(); for (String q : pr.getString("pl_h_" + n, "").split(",")) { int i = q.indexOf(':'); if (i > 0) try { mm.put(Integer.parseInt(q.substring(0, i)), Double.parseDouble(q.substring(i + 1))); } catch (NumberFormatException ignored) { } } pr.edit().putString("pl_actual", n).apply(); }
    /** Hoja nueva, copiada de la que está. */
    void nueva(String n) { List<String> l = hojas(); if (!l.contains(n)) l.add(n); pr.edit().putString("pl_hojas", String.join("\n", l)).apply(); nombre = n; guardar(); pr.edit().putString("pl_actual", n).apply(); }
    void borrar() { if (nombre.equals("Normal")) return; List<String> l = hojas(); l.remove(nombre); pr.edit().putString("pl_hojas", String.join("\n", l)).remove("pl_h_" + nombre).apply(); abrir("Normal"); }
    private void guardar() { StringBuilder s = new StringBuilder(); for (Map.Entry<Integer, Double> e : mm.entrySet()) s.append(s.length() > 0 ? "," : "").append(e.getKey()).append(':').append(e.getValue()); pr.edit().putString("pl_h_" + nombre, s.toString()).apply(); }
    void poner(int c, double g) { mm.put(c | 0xFF000000, g); guardar(); }
    void comoVenian() { mm.clear(); guardar(); }
    void modo(int m) { modo = m; pr.edit().putInt("pl_modo", m).apply(); }

    double pluma(int c) {
        Double g = mm.get(c | 0xFF000000); if (g != null) return g; int n = Completo.numero(c);
        switch (n) { case 6: return 0.70; case 3: return 0.50; case 1: return 0.35; case 4: case 5: return 0.18; case 8: case 9: return 0.13; default: return n >= 250 ? 0.13 : 0.25; }
    }
    static String uso(int c) { switch (Completo.numero(c)) { case 6: return "muros y márgenes"; case 3: return "piezas"; case 1: return "puertas, ventanas"; case 7: return "contornos"; case 2: return "textos"; case 4: case 5: return "cotas"; case 8: case 9: return "achurados"; default: return ""; } }
    @Override public int color(int c) { return modo == COLORES ? Completo.tono(c, false) : Color.BLACK; }
    @Override public double grosor(int c) { return modo == NEGRO ? pluma(c) : PAREJO; }
}
