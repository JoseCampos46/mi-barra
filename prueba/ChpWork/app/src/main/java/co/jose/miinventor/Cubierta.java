package co.jose.miinventor;

import java.util.Locale;

/**
 * v9.5 · Roof: lo que va ENCIMA de la estructura del techo.
 * Tejas (lámina galvanizada / zinc, Eternit de fibrocemento, PVC termoacústica), caballete de la cumbrera,
 * tornillos o ganchos, y el agua lluvia: canal, bajantes, soportes, uniones y tapas.
 * Medidas comunes de Colombia (cambian de una marca a otra: confirmar en el depósito).
 */
final class Cubierta {

    static final String[] TEJAS = {"Lámina galvanizada ondulada (zinc)", "Eternit · fibrocemento perfil 7", "Teja PVC / termoacústica"};
    /** ancho útil (m), traslapo de punta (m), tornillos o ganchos por teja, ancho útil del caballete (m). */
    static final double[][] DATOS = {{0.76, 0.15, 6, 0.70}, {0.873, 0.14, 4, 0.87}, {0.94, 0.0, 6, 0.90}};
    /** Largos que venden (m). La PVC se pide a la medida (hasta 11.8 m). */
    static final double[][] LARGOS = {{1.83, 2.13, 2.44, 3.05, 3.66}, {1.22, 1.52, 1.83, 2.44, 3.05}, {}};
    static final String[] CANALES = {"Canal galvanizada (tramos de 3 m)", "Canal PVC (tramos de 3 m)"};

    /**
     * tipo: 0 dos aguas · 1 una agua · 2 cuatro aguas. Medidas de la casa en mm (L a lo largo de la cumbrera, A de muro a muro,
     * H lo que sube, E el alero). teja: índice en TEJAS; canal: -1 sin canal, 0 galvanizada, 1 PVC; altoCanal: del piso a la canal (mm).
     */
    static String materiales(int tipo, double L, double A, double H, double E, int teja, int canal, double altoCanal) {
        double l = (L + 2 * E) / 1000.0;                     // largo del techo con aleros
        double run = (tipo == 1 ? A + 2 * E : A / 2 + E) / 1000.0, h = H / 1000.0;
        double sinAlero = (tipo == 1 ? A : A / 2) / 1000.0;
        double pend = h / Math.max(1e-6, sinAlero);                       // la pendiente sigue igual por el alero
        double caida = run * Math.sqrt(1 + pend * pend);                  // largo inclinado de cada agua, con el alero
        int aguas = tipo == 1 ? 1 : 2;
        double wu = DATOS[teja][0], tras = DATOS[teja][1];
        StringBuilder t = new StringBuilder();
        t.append("# CUBIERTA · ").append(TEJAS[teja]).append('\n');
        t.append(String.format(Locale.US, "Techo %s · %.2f m de largo con aleros · caída de cada agua %.2f m\n",
                tipo == 0 ? "a dos aguas" : tipo == 1 ? "a una agua" : "a cuatro aguas", l, caida));
        double area;
        if (tipo == 2) {
            double a2 = (A + 2 * E) / 1000.0;
            area = l * a2 * caida / Math.max(1e-6, run);
        } else area = l * caida * aguas;
        t.append(String.format(Locale.US, "Área inclinada del techo: %.2f m²\n\n", area));

        t.append("# LISTA PARA COMPRAR\n");
        int columnas = (int) Math.ceil(l / wu);
        long tejas;
        String detalle;
        if (LARGOS[teja].length == 0) {                      // PVC a la medida: una teja por columna, del largo de la caída
            tejas = (long) columnas * aguas;
            if (tipo == 2) tejas = (long) Math.ceil(area / (wu * caida) * 1.10);
            detalle = String.format(Locale.US, "de %.2f m (pídalas a la medida)", caida);
        } else {
            // escoger el largo de teja que menos desperdicia para cubrir la caída con sus traslapos
            double mejorDesp = 1e9; int mejorN = 1; double mejorL = LARGOS[teja][0];
            for (double lt : LARGOS[teja]) {
                int n = lt >= caida ? 1 : 1 + (int) Math.ceil((caida - lt) / (lt - tras));
                double cubre = lt + (n - 1) * (lt - tras), desp = cubre - caida;
                if (desp < mejorDesp - 1e-6 || (Math.abs(desp - mejorDesp) < 0.05 && n < mejorN)) { mejorDesp = desp; mejorN = n; mejorL = lt; }
            }
            tejas = (long) columnas * mejorN * aguas;
            if (tipo == 2) tejas = (long) Math.ceil(tejas * 1.12);   // cortes de las limatesas
            detalle = String.format(Locale.US, "de %.2f m (%d por cada caída)", mejorL, mejorN);
        }
        t.append(String.format(Locale.US, "🟫 Tejas: %d %s\n", tejas, detalle));
        long tornillos = (long) Math.ceil(tejas * DATOS[teja][2] * 1.05);
        t.append(String.format(Locale.US, "🔩 %s: %d\n", teja == 1 ? "Ganchos con capuchón" : "Tornillos autoperforantes con arandela de caucho", tornillos));
        double cumbrera = tipo == 1 ? 0 : tipo == 0 ? l : (L - A) / 1000.0 + 4 * Math.hypot(Math.hypot((A / 2 + E) / 1000.0, (A / 2 + E) / 1000.0), h);
        if (cumbrera > 0) {
            long cab = (long) Math.ceil(cumbrera / DATOS[teja][3]);
            t.append(String.format(Locale.US, "⛰ Caballetes (cumbrera%s): %d  (%.2f m)\n", tipo == 2 ? " y limatesas" : "", cab, cumbrera));
        } else t.append("⛰ Remate de la parte alta (flanche): " + (long) Math.ceil(l / 2.44) + " de 2.44 m\n");

        if (canal >= 0) {
            double mc = tipo == 1 ? l : tipo == 0 ? 2 * l : 2 * l + 2 * (A + 2 * E) / 1000.0;
            long tramos = (long) Math.ceil(mc * 1.05 / 3.0);
            int bajantes = Math.max(tipo == 1 ? 1 : 2, (int) Math.ceil(mc / 10.0));
            if (tipo == 2) bajantes = Math.max(4, bajantes);
            double altoB = altoCanal / 1000.0;
            long tubosB = (long) Math.ceil(bajantes * altoB / 3.0);
            t.append('\n').append("# AGUA LLUVIA · ").append(CANALES[canal]).append('\n');
            t.append(String.format(Locale.US, "Canal: %.2f m → %d tramos de 3 m\n", mc, tramos));
            t.append(String.format(Locale.US, "Soportes de canal (cada 60 cm): %d\n", (long) Math.ceil(mc / 0.6)));
            int corridas = tipo == 1 ? 1 : tipo == 0 ? 2 : 1;
            t.append(String.format(Locale.US, "Uniones de canal: %d · Tapas de canal: %d%s\n", Math.max(0, tramos - corridas), tipo == 2 ? 0 : 2 * corridas,
                    tipo == 2 ? " · Esquineros: 4" : ""));
            t.append(String.format(Locale.US, "Bajantes: %d (una cada 10 m de canal) · salida de canal: %d\n", bajantes, bajantes));
            t.append(String.format(Locale.US, "Tubo bajante 3\" de 3 m: %d (%.2f m de alto c/u) · codos 3\": %d · abrazaderas: %d\n",
                    tubosB, altoB, bajantes * 2, (long) Math.ceil(bajantes * altoB / 1.2)));
            t.append(canal == 1 ? "Soldadura PVC para canal: 1 tarro\n" : "Sellador para canal galvanizada: 1 tubo por cada 10 m\n");
        }
        t.append('\n').append("# OJO\n");
        t.append("La estructura (vigas, correas, soleras) sale en el montaje del techo, con su lista de cortes.\n");
        t.append("Medidas de tejas comunes; confirme ancho útil, largos y precio en el depósito.\n");
        return t.toString();
    }
}
