package co.jose.miinventor;

import java.util.Locale;

/** v10.2 · Cómo va a salir la hoja: el papel, la posición, la escala, las plumas y el marco. */
final class Ajuste {
    static final String[] GRUPOS = {"Carta y familia (ANSI)", "Pliegos", "Serie A (ISO)", "Arquitectura (ARCH)"};
    static final Object[][] PAPELES = {
            {0, "Carta", 215.9, 279.4}, {0, "Oficio", 215.9, 330.2}, {0, "Legal", 215.9, 355.6}, {0, "Tabloide", 279.4, 431.8}, {0, "ANSI C", 431.8, 558.8}, {0, "ANSI D", 558.8, 863.6}, {0, "ANSI E", 863.6, 1117.6},
            {1, "Octavo de pliego", 250.0, 350.0}, {1, "Cuarto de pliego", 350.0, 500.0}, {1, "Medio pliego", 500.0, 700.0}, {1, "Pliego", 700.0, 1000.0},
            {2, "A5", 148.0, 210.0}, {2, "A4", 210.0, 297.0}, {2, "A3", 297.0, 420.0}, {2, "A2", 420.0, 594.0}, {2, "A1", 594.0, 841.0}, {2, "A0", 841.0, 1189.0},
            {3, "ARCH A", 228.6, 304.8}, {3, "ARCH B", 304.8, 457.2}, {3, "ARCH C", 457.2, 609.6}, {3, "ARCH D", 609.6, 914.4}, {3, "ARCH E1", 762.0, 1066.8}, {3, "ARCH E", 914.4, 1219.2}};
    /** Las escalas normales, de la que más agranda a la que más achica. */
    static final double[] ESC = {100, 10, 8, 5, 4, 2, 1, 1 / 2.0, 1 / 4.0, 1 / 5.0, 1 / 8.0, 1 / 10.0, 1 / 16.0, 1 / 20.0, 1 / 25.0, 1 / 30.0, 1 / 40.0, 1 / 50.0, 1 / 75.0, 1 / 100.0, 1 / 125.0, 1 / 200.0, 1 / 250.0, 1 / 500.0, 1 / 1000.0};
    /** Estas están en la lista, pero la app no las propone. */
    static boolean rara(double s) { return s == 100 || s == 8 || s == 1 / 8.0 || s == 1 / 16.0; }

    String papel = "Carta"; double w = 215.9, h = 279.4;   // parado
    int pos;            // 0 la app escoge, 1 vertical, 2 horizontal
    double s;           // milímetros de papel por milímetro de verdad; 0 = la app propone
    boolean marco = true; double unidad = 1;   // unidad: milímetros que vale una unidad del dibujo
    Plumas plumas;

    static String escala(double s) { if (s >= 1) return num(s) + ":1"; return "1:" + num(1 / s); }
    private static String num(double v) { double q = Math.round(v * 100) / 100.0; return q == Math.rint(q) ? String.valueOf((long) q) : String.valueOf(q).replace('.', ','); }
    static String medida(double w, double h) { return Math.round(w) + " × " + Math.round(h) + " mm"; }
    void poner(String n) { for (Object[] p : PAPELES) if (p[1].equals(n)) { papel = n; w = (double) p[2]; h = (double) p[3]; } }
    /** «1:75», «75» o «2:1»; 0 si no se entiende. */
    static double leer(String t) { try { t = t.trim().replace(',', '.'); int i = t.indexOf(':'); if (i < 0) i = t.indexOf('/'); double q = i < 0 ? 1 / Double.parseDouble(t) : Double.parseDouble(t.substring(0, i).trim()) / Double.parseDouble(t.substring(i + 1).trim()); return q > 0 && q < 1e6 ? q : 0; } catch (RuntimeException e) { return 0; } }
    @Override public String toString() { return String.format(Locale.US, "%s %.1fx%.1f", papel, w, h); }
}
