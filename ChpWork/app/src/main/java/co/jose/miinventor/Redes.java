package co.jose.miinventor;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v8.7 · 🚰 Instalaciones y Tubo PVC: cada sistema con su color (agua fría, agua caliente, desagüe, eléctrica,
 * TV/internet y gas). Por cada sistema se anotan tramos (diámetro y largo), accesorios y puntos;
 * la app saca cuántos tubos comprar (aprovechando los pedazos), los accesorios, el cable y lo que hay que pegar.
 * Cada instalación es su archivo (carpeta del trabajo / Instalaciones).
 */
final class Redes {

    static final String[] SIS = {"💧 Agua fría · PVC presión", "🔥 Agua caliente · CPVC", "🟫 Desagüe · PVC sanitaria",
            "⚡ Eléctrica · tubo conduit", "📺 TV, internet y teléfono", "🔶 Gas", "🔩 Agua · tubo galvanizado"};
    static final String[] CORTO = {"Agua fría", "Agua caliente", "Desagüe", "Eléctrica", "TV/Internet", "Gas", "Galvanizado"};
    static final int[] COLOR = {0xFF1E88E5, 0xFFE53935, 0xFF8D6E63, 0xFFF9A825, 0xFF8E24AA, 0xFFFB8C00, 0xFF607D8B};
    /** Largo del tubo que se compra (mm); 0 = se compra por metros. */
    static final double[] TUBO = {6000, 3000, 6000, 3000, 3000, 0, 6000};
    static final String[][] DIAM = {
            {"1/2\"", "3/4\"", "1\"", "1 1/4\"", "1 1/2\"", "2\""},
            {"1/2\"", "3/4\"", "1\""},
            {"1 1/2\"", "2\"", "3\"", "4\"", "6\""},
            {"1/2\"", "3/4\"", "1\""},
            {"1/2\"", "3/4\""},
            {"1/2\"", "3/4\"", "1\""},
            {"1/2\"", "3/4\"", "1\"", "1 1/4\"", "1 1/2\"", "2\""}};
    /** Accesorios de cada sistema y cuántas bocas se pegan en cada uno. */
    static final String[][] ACC = {
            {"Codo 90°", "Codo 45°", "Tee", "Unión", "Tapón", "Adaptador macho", "Adaptador hembra", "Buje de reducción", "Llave de paso / registro"},
            {"Codo 90°", "Codo 45°", "Tee", "Unión", "Tapón", "Adaptador macho", "Adaptador hembra", "Llave de paso"},
            {"Codo 90°", "Codo 45°", "Yee", "Tee sanitaria", "Sifón", "Unión", "Reducción", "Tapón de prueba", "Rejilla de piso"},
            {"Curva 90°", "Unión", "Adaptador terminal", "Caja 2x4", "Caja octagonal", "Caja 4x4"},
            {"Curva 90°", "Unión", "Adaptador terminal", "Caja 2x4", "Caja 4x4"},
            {"Codo", "Tee", "Unión", "Llave de gas", "Adaptador"},
            {"Codo 90°", "Codo 45°", "Tee", "Unión universal", "Unión", "Niple", "Buje de reducción", "Tapón", "Llave de paso"}};
    static final int[][] BOCAS = {
            {2, 2, 3, 2, 1, 1, 1, 2, 2},
            {2, 2, 3, 2, 1, 1, 1, 2},
            {2, 2, 3, 3, 2, 2, 2, 1, 1},
            {2, 2, 1, 0, 0, 0},
            {2, 2, 1, 0, 0},
            {0, 0, 0, 0, 0},
            {2, 2, 3, 2, 2, 2, 2, 1, 2}};
    static final String[][] PUNTOS = {
            {"Lavamanos", "Sanitario", "Ducha", "Lavaplatos", "Lavadero", "Lavadora", "Llave de jardín", "Calentador"},
            {"Ducha", "Lavamanos", "Lavaplatos", "Calentador"},
            {"Lavamanos", "Sanitario", "Ducha", "Lavaplatos", "Lavadero", "Lavadora", "Bajante de techo", "Caja de inspección"},
            {"Toma doble", "Toma 220 V", "Interruptor sencillo", "Interruptor doble", "Conmutable", "Lámpara / roseta", "Tablero de breakers"},
            {"Salida de TV", "Salida de internet", "Salida de teléfono"},
            {"Estufa", "Calentador", "Secadora", "Medidor"},
            {"Lavamanos", "Sanitario", "Ducha", "Lavaplatos", "Lavadero", "Llave de jardín", "Tanque", "Medidor"}};

    /** v9.5 · Lo que lleva cada punto, por si no lo anotó: {accesorio, diámetro, cantidad} por sistema y punto. */
    static final int[][][][] KIT = {
            {   // agua fría
                    {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{0, 0, 2}, {6, 0, 1}},
                    {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{5, 0, 1}, {0, 0, 1}}, {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}},
                    {{6, 0, 1}, {0, 0, 1}}, {{5, 0, 2}, {8, 0, 1}}},
            {   // agua caliente
                    {{0, 0, 2}, {6, 0, 1}}, {{5, 0, 1}, {0, 0, 1}}, {{5, 0, 1}, {0, 0, 1}}, {{5, 0, 2}, {7, 0, 1}}},
            {   // desagüe
                    {{4, 0, 1}, {0, 0, 1}}, {{0, 3, 1}}, {{4, 1, 1}, {8, 1, 1}}, {{4, 0, 1}, {0, 0, 1}},
                    {{4, 1, 1}, {0, 1, 1}}, {{4, 1, 1}, {0, 1, 1}}, {{1, 2, 1}, {0, 2, 1}}, {}},
            {}, {}, {},
            {   // galvanizado
                    {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{0, 0, 2}, {5, 0, 1}},
                    {{5, 0, 1}, {0, 0, 1}, {8, 0, 1}}, {{5, 0, 1}, {0, 0, 1}}, {{5, 0, 1}, {0, 0, 1}},
                    {{3, 1, 2}, {8, 1, 1}}, {{3, 0, 2}, {8, 0, 1}}}};

    static final class Fila {
        int sis, clase, item, diam, cant = 1, hilos = 3;   // clase: 0 tramo · 1 accesorio · 2 punto
        double largo = 3000;
        Fila(int sis, int clase) { this.sis = sis; this.clase = clase; }

        JSONArray json() throws Exception { return new JSONArray().put(sis).put(clase).put(item).put(diam).put(cant).put(hilos).put(largo); }

        static Fila de(JSONArray a) {
            Fila f = new Fila(a.optInt(0), a.optInt(1));
            f.item = a.optInt(2); f.diam = a.optInt(3); f.cant = a.optInt(4, 1); f.hilos = a.optInt(5, 3); f.largo = a.optDouble(6, 3000);
            return f;
        }

        String nombre() {
            if (clase == 0) return "Tramo Ø" + DIAM[sis][Math.min(diam, DIAM[sis].length - 1)];
            if (clase == 1) return ACC[sis][Math.min(item, ACC[sis].length - 1)] + " Ø" + DIAM[sis][Math.min(diam, DIAM[sis].length - 1)];
            return "Punto: " + PUNTOS[sis][Math.min(item, PUNTOS[sis].length - 1)];
        }
    }

    static final class Red {
        String nombre = "Instalación 1", calibre = "12 AWG";
        final List<Fila> filas = new ArrayList<>();

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("n", nombre); o.put("cal", calibre);
            JSONArray a = new JSONArray();
            for (Fila f : filas) a.put(f.json());
            o.put("f", a);
            return o;
        }

        static Red de(JSONObject o) {
            Red r = new Red();
            r.nombre = o.optString("n", r.nombre); r.calibre = o.optString("cal", "12 AWG");
            JSONArray a = o.optJSONArray("f");
            if (a != null) for (int i = 0; i < a.length(); i++) { JSONArray x = a.optJSONArray(i); if (x != null) r.filas.add(Fila.de(x)); }
            return r;
        }
    }

    /** Cuántos tubos de largo L salen para estos pedazos (el más largo primero, cada uno en el primer tubo donde quepa). */
    static int[] tubos(List<Double> pedazos, double L) {
        List<Double> ps = new ArrayList<>();
        int uniones = 0;
        for (double p : pedazos) {
            while (p > L + 0.5) { ps.add(L); p -= L; uniones++; }   // tramo más largo que el tubo: tubos enteros + unión
            if (p > 0.5) ps.add(p);
        }
        Collections.sort(ps, Collections.reverseOrder());
        List<Double> libres = new ArrayList<>();
        for (double p : ps) {
            boolean puesto = false;
            for (int i = 0; i < libres.size(); i++) if (libres.get(i) >= p - 0.5) { libres.set(i, libres.get(i) - p); puesto = true; break; }
            if (!puesto) libres.add(L - p);
        }
        return new int[]{libres.size(), uniones};
    }

    private static String m(double mm) { return String.format(Locale.US, "%.2f m", mm / 1000); }

    /** La lista de materiales de toda la instalación, sistema por sistema. */
    static String materiales(Red r) {
        StringBuilder sb = new StringBuilder();
        for (int s = 0; s < SIS.length; s++) {
            List<Fila> fs = new ArrayList<>();
            for (Fila f : r.filas) if (f.sis == s) fs.add(f);
            if (fs.isEmpty()) continue;
            sb.append("# ").append(SIS[s].substring(SIS[s].indexOf(' ') + 1)).append('\n');
            Map<Integer, List<Double>> porDiam = new LinkedHashMap<>();
            double cable = 0;
            int bocas = 0;
            for (Fila f : fs) if (f.clase == 0) {
                porDiam.computeIfAbsent(f.diam, k -> new ArrayList<>()).add(f.largo);
                bocas += 0;
                if (s == 3) cable += f.largo * Math.max(1, f.hilos);
            }
            for (Map.Entry<Integer, List<Double>> e : porDiam.entrySet()) {
                double tot = 0;
                for (double p : e.getValue()) tot += p;
                String d = DIAM[s][Math.min(e.getKey(), DIAM[s].length - 1)];
                if (TUBO[s] > 0) {
                    int[] t = tubos(e.getValue(), TUBO[s]);
                    double aprov = t[0] > 0 ? tot / (t[0] * TUBO[s]) * 100 : 0;
                    sb.append("• Tubo Ø").append(d).append(" de ").append(Pieza.n((float) (TUBO[s] / 1000))).append(" m: ").append(t[0])
                            .append(t[0] == 1 ? " tubo" : " tubos").append(" (").append(m(tot)).append(" de tramos, aprovechamiento ")
                            .append(Math.round(aprov)).append(" %)\n");
                    if (t[1] > 0) { sb.append("  + ").append(t[1]).append(" uniones Ø").append(d).append(" (tramos más largos que el tubo)\n"); bocas += t[1] * 2; }
                } else sb.append("• Tubería Ø").append(d).append(": ").append(m(tot * 1.05)).append(" (con 5 % de más)\n");
            }
            Map<String, Integer> acc = new LinkedHashMap<>();
            for (Fila f : fs) if (f.clase == 1) {
                String k = ACC[s][Math.min(f.item, ACC[s].length - 1)] + " Ø" + DIAM[s][Math.min(f.diam, DIAM[s].length - 1)];
                acc.put(k, acc.getOrDefault(k, 0) + f.cant);
                bocas += f.cant * BOCAS[s][Math.min(f.item, BOCAS[s].length - 1)];
            }
            for (Map.Entry<String, Integer> e : acc.entrySet()) sb.append("• ").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
            Map<String, Integer> pts = new LinkedHashMap<>();
            for (Fila f : fs) if (f.clase == 2) {
                String k = PUNTOS[s][Math.min(f.item, PUNTOS[s].length - 1)];
                pts.put(k, pts.getOrDefault(k, 0) + f.cant);
            }
            // v9.5: lo que traen los puntos, si no anotó accesorios
            boolean hayAcc = false;
            for (Fila f : fs) if (f.clase == 1) hayAcc = true;
            if (!hayAcc && s < KIT.length && KIT[s].length > 0) {
                Map<String, Integer> kit = new LinkedHashMap<>();
                for (Fila f : fs) if (f.clase == 2) {
                    int it = Math.min(f.item, KIT[s].length - 1);
                    for (int[] k : KIT[s][it]) {
                        String nk = ACC[s][Math.min(k[0], ACC[s].length - 1)] + " Ø" + DIAM[s][Math.min(k[1], DIAM[s].length - 1)];
                        kit.put(nk, kit.getOrDefault(nk, 0) + k[2] * f.cant);
                        if (s <= 2 || s == 6) bocas += k[2] * f.cant * BOCAS[s][Math.min(k[0], BOCAS[s].length - 1)];
                    }
                }
                if (!kit.isEmpty()) {
                    sb.append("Accesorios que llevan los puntos (sugeridos):\n");
                    for (Map.Entry<String, Integer> e : kit.entrySet()) sb.append("• ").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
                }
            }
            if (!pts.isEmpty()) {
                sb.append("Puntos: ");
                boolean primero = true;
                for (Map.Entry<String, Integer> e : pts.entrySet()) { sb.append(primero ? "" : ", ").append(e.getValue()).append(" ").append(e.getKey().toLowerCase()); primero = false; }
                sb.append('\n');
                if (s == 3) {
                    int cajas = 0;
                    for (Map.Entry<String, Integer> e : pts.entrySet()) if (!e.getKey().startsWith("Tablero")) cajas += e.getValue();
                    sb.append("• Cajas para los puntos (2x4 u octagonal según el punto): ").append(cajas).append('\n');
                    // v9.5 · circuitos y breakers sugeridos
                    int tomas = 0, luces = 0, t220 = 0;
                    for (Map.Entry<String, Integer> e : pts.entrySet()) {
                        String k = e.getKey();
                        if (k.startsWith("Toma doble")) tomas += e.getValue();
                        else if (k.startsWith("Toma 220")) t220 += e.getValue();
                        else if (k.startsWith("Lámpara")) luces += e.getValue();
                    }
                    int cT = (int) Math.ceil(tomas / 8.0), cL = (int) Math.ceil(luces / 10.0);
                    int circ = cT + cL + t220;
                    if (circ > 0) {
                        sb.append("Circuitos sugeridos:\n");
                        if (cL > 0) sb.append("• Iluminación: ").append(cL).append(" × breaker 1×15 A con cable 14 AWG (hasta 10 lámparas c/u)\n");
                        if (cT > 0) sb.append("• Tomas: ").append(cT).append(" × breaker 1×20 A con cable 12 AWG (hasta 8 tomas c/u)\n");
                        if (t220 > 0) sb.append("• Tomas 220 V: ").append(t220).append(" × breaker 2×30 A con cable 10 AWG (uno por cada toma)\n");
                        sb.append("• Tablero de ").append(Math.max(4, ((circ + 2 + 1) / 2) * 2)).append(" circuitos (deja espacio de reserva)\n");
                        sb.append("  Esto es una guía: la instalación la debe revisar un electricista certificado (RETIE)\n");
                    }
                }
            }
            if (s == 3 && cable > 0) {
                sb.append("• Cable ").append(r.calibre).append(": ").append(m(cable * 1.1)).append(" (todos los hilos de los tramos + 10 %)\n");
                sb.append("  Compre por colores: fase, neutro (blanco) y tierra (verde)\n");
            }
            if ((s <= 2) && bocas > 0) sb.append("• Bocas para pegar con soldadura: ").append(bocas).append(" (limpiador y soldadura ").append(s == 1 ? "CPVC" : "PVC").append(")\n");
            if (s == 6 && bocas > 0) sb.append("• Roscas: ").append(bocas).append(" · cinta teflón: ").append((int) Math.ceil(bocas / 12.0)).append(" rollos\n");
            if (s == 5) sb.append("• La instalación de gas la debe revisar y certificar un instalador autorizado\n");
            sb.append('\n');
        }
        if (sb.length() == 0) return "Todavía no hay tramos, accesorios ni puntos.";
        sb.append("Cantidades aproximadas: revíselas antes del pedido.");
        return sb.toString();
    }

    // =====================================================================
    //                              La pantalla
    // =====================================================================

    private final InventorActivity act;
    private final File carpeta;
    private Red r;
    private int sis = 0;

    Redes(InventorActivity act) {
        this.act = act;
        this.carpeta = act.carpetaDe("Instalaciones");
    }

    void abrir() {
        File[] fs = carpeta.listFiles(x -> x.getName().endsWith(".json"));
        List<File> l = new ArrayList<>();
        if (fs != null) for (File f : fs) l.add(f);
        l.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String[] it = new String[l.size() + 1];
        it[0] = "➕ Instalación nueva";
        for (int i = 0; i < l.size(); i++) it[i + 1] = "🚰 " + l.get(i).getName().replace(".json", "");
        new AlertDialog.Builder(act).setTitle("🚰 Instalaciones y Tubo PVC").setItems(it, (d, w) -> {
            if (w == 0) {
                r = new Red();
                int n = 1;
                while (new File(carpeta, "Instalación " + n + ".json").exists()) n++;
                r.nombre = "Instalación " + n;
                pantalla();
            } else {
                try { r = Red.de(new JSONObject(Ui.leer(l.get(w - 1)))); pantalla(); }
                catch (Exception e) { Ui.aviso(act, "No se pudo abrir esa instalación"); }
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    private void guardar() {
        try { Ui.escribir(new File(carpeta, Ui.limpio(r.nombre) + ".json"), r.json().toString()); }
        catch (Exception e) { Ui.aviso(act, "No se pudo guardar"); }
    }

    private void pantalla() {
        Runnable[] volver = new Runnable[1];
        Object[] pn = Ui.pantalla(act, "🚰 Instalaciones · «" + r.nombre + "»", Tutorial.INSTALACIONES, () -> volver[0].run());
        android.app.Dialog dlg = (android.app.Dialog) pn[0];
        LinearLayout raiz = (LinearLayout) pn[1];

        // fila de sistemas (cada uno con su color)
        HorizontalScrollView hs = new HorizontalScrollView(act);
        LinearLayout chips = new LinearLayout(act);
        hs.addView(chips);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Ui.dp(act, 6);
        raiz.addView(hs, hp);
        TextView titulo = Ui.etiqueta(act, "");
        titulo.setTextSize(16);
        raiz.addView(titulo);

        LinearLayout lista = new LinearLayout(act);
        lista.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(act);
        sv.addView(lista);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView total = Ui.etiqueta(act, "");
        total.setTextColor(0xFF81C784);
        raiz.addView(total);

        List<Object[]> campos = new ArrayList<>();   // {fila, casilla número, casilla hilos o null}
        Runnable leer = () -> {
            for (Object[] c : campos) {
                Fila f = (Fila) c[0];
                EditText e = (EditText) c[1];
                if (f.clase == 0) f.largo = Math.max(10, Ui.num(e, f.largo));
                else f.cant = (int) Math.max(1, Math.round(Ui.num(e, f.cant)));
                if (c[2] != null) f.hilos = (int) Math.max(1, Math.min(6, Math.round(Ui.num((EditText) c[2], f.hilos))));
            }
        };
        Runnable resumen = () -> {
            leer.run();
            double t = 0; int a = 0, p = 0;
            for (Fila f : r.filas) if (f.sis == sis) { if (f.clase == 0) t += f.largo; else if (f.clase == 1) a += f.cant; else p += f.cant; }
            total.setText(CORTO[sis] + ": " + m(t) + " de tramos · " + a + " accesorios · " + p + " puntos");
        };
        android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int b, int c, int e) { }
            public void onTextChanged(CharSequence x, int b, int c, int e) { }
            public void afterTextChanged(android.text.Editable e) { resumen.run(); }
        };
        Runnable[] pintar = new Runnable[1];
        Runnable[] pintarChips = new Runnable[1];
        pintarChips[0] = () -> {
            chips.removeAllViews();
            for (int s = 0; s < SIS.length; s++) {
                final int ss = s;
                int n = 0;
                for (Fila f : r.filas) if (f.sis == s) n++;
                TextView ch = Ui.boton(act, CORTO[s] + (n > 0 ? " (" + n + ")" : ""), s == sis ? COLOR[s] : 0xFF37474F, () -> { leer.run(); sis = ss; pintar[0].run(); });
                ch.setTextSize(13);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, Ui.dp(act, 44));
                cp.rightMargin = Ui.dp(act, 4);
                chips.addView(ch, cp);
            }
        };
        pintar[0] = () -> {
            pintarChips[0].run();
            titulo.setText(SIS[sis] + (TUBO[sis] > 0 ? " · tubo de " + Pieza.n((float) (TUBO[sis] / 1000)) + " m" : " · por metros") + (sis == 3 ? " · cable " + r.calibre : ""));
            titulo.setTextColor(COLOR[sis]);
            lista.removeAllViews();
            campos.clear();
            for (Fila f : r.filas) {
                if (f.sis != sis) continue;
                LinearLayout fl = new LinearLayout(act);
                fl.setGravity(Gravity.CENTER_VERTICAL);
                TextView nom = Ui.boton(act, f.nombre(), f.clase == 0 ? COLOR[sis] : f.clase == 1 ? 0xFF455A64 : 0xFF5D4037, null);
                nom.setTextSize(13);
                nom.setOnClickListener(v -> cambiar(f, () -> { leer.run(); pintar[0].run(); }));
                fl.addView(nom, Ui.peso(act, 1.8f));
                EditText e = f.clase == 0 ? Ui.numero(act, f.largo, "Largo del tramo (mm)") : Ui.numero(act, f.cant, "¿Cuántos?");
                e.addTextChangedListener(tw);
                fl.addView(Ui.columna(act, f.clase == 0 ? "Largo mm" : "Cuántos", e), Ui.peso(act, 1));
                EditText hilos = null;
                if (f.clase == 0 && sis == 3) {
                    hilos = Ui.numero(act, f.hilos, "Hilos de cable en este tramo");
                    hilos.addTextChangedListener(tw);
                    fl.addView(Ui.columna(act, "Hilos", hilos), Ui.peso(act, 0.6f));
                }
                fl.addView(Ui.boton(act, "🗑", 0xFFC62828, () -> { leer.run(); r.filas.remove(f); pintar[0].run(); }), new LinearLayout.LayoutParams(Ui.dp(act, 44), Ui.dp(act, 44)));
                campos.add(new Object[]{f, e, hilos});
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
                fp.topMargin = Ui.dp(act, 4);
                lista.addView(fl, fp);
            }
            if (campos.isEmpty()) {
                TextView v = Ui.etiqueta(act, "Agregue tramos, accesorios y puntos con los botones de abajo.");
                v.setTextColor(0xFFB0BEC5);
                lista.addView(v);
            }
            resumen.run();
        };

        LinearLayout agregar = new LinearLayout(act);
        agregar.addView(Ui.boton(act, "➕ Tramo", 0xFF1565C0, () -> {
            leer.run();
            Fila f = new Fila(sis, 0);
            int ult = -1;
            for (Fila x : r.filas) if (x.sis == sis && x.clase == 0) ult = x.diam;
            f.diam = ult >= 0 ? ult : 0;
            r.filas.add(f);
            pintar[0].run();
        }), Ui.peso(act, 1));
        agregar.addView(Ui.boton(act, "➕ Accesorio", 0xFF455A64, () -> {
            leer.run();
            new AlertDialog.Builder(act).setTitle("Accesorio · " + CORTO[sis]).setItems(ACC[sis], (d, w) -> {
                Fila f = new Fila(sis, 1);
                f.item = w;
                int ult = -1;
                for (Fila x : r.filas) if (x.sis == sis && x.clase != 2) ult = x.diam;
                f.diam = ult >= 0 ? ult : 0;
                r.filas.add(f);
                pintar[0].run();
            }).show();
        }), Ui.peso(act, 1.2f));
        agregar.addView(Ui.boton(act, "➕ Punto", 0xFF5D4037, () -> {
            leer.run();
            new AlertDialog.Builder(act).setTitle("Punto · " + CORTO[sis]).setItems(PUNTOS[sis], (d, w) -> {
                Fila f = new Fila(sis, 2);
                f.item = w;
                r.filas.add(f);
                pintar[0].run();
            }).show();
        }), Ui.peso(act, 1));
        LinearLayout.LayoutParams agp = new LinearLayout.LayoutParams(-1, -2);
        agp.topMargin = Ui.dp(act, 4);
        raiz.addView(agregar, agp);

        LinearLayout abajo = new LinearLayout(act);
        abajo.addView(Ui.boton(act, "💾 Guardar", 0xFF2E7D32, () -> { leer.run(); guardar(); Ui.aviso(act, "✔ Guardada «" + r.nombre + "»"); }), Ui.peso(act, 1));
        abajo.addView(Ui.boton(act, "🧾 Materiales", 0xFF00838F, () -> { leer.run(); Ui.verTexto(act, "🧾 Materiales · " + r.nombre, materiales(r), "Instalacion_"); }), Ui.peso(act, 1.2f));
        abajo.addView(Ui.boton(act, "⚡ Cable", 0xFFF9A825, () -> {
            String[] cs = {"14 AWG (iluminación)", "12 AWG (tomas)", "10 AWG (ducha eléctrica, estufa)", "8 AWG (acometida)"};
            new AlertDialog.Builder(act).setTitle("Calibre del cable de la eléctrica").setItems(cs, (d, w) -> { r.calibre = cs[w].substring(0, cs[w].indexOf(' ') + 4).trim(); pintar[0].run(); }).show();
        }), Ui.peso(act, 0.9f));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = Ui.dp(act, 4);
        raiz.addView(abajo, ap);
        pintar[0].run();

        volver[0] = () -> new AlertDialog.Builder(act).setTitle("¿Guardar los cambios?").setMessage("«" + r.nombre + "»")
                .setPositiveButton("💾 Guardar", (d, w) -> { leer.run(); guardar(); dlg.dismiss(); })
                .setNegativeButton("No guardar", (d, w) -> dlg.dismiss())
                .setNeutralButton("Seguir aquí", null).show();
        dlg.setOnCancelListener(d -> { });
        dlg.show();
    }

    /** Tocar el nombre de una fila: cambiar el diámetro (tramos y accesorios) o el punto. */
    private void cambiar(Fila f, Runnable listo) {
        if (f.clase == 2) {
            new AlertDialog.Builder(act).setTitle("¿Qué punto es?").setItems(PUNTOS[f.sis], (d, w) -> { f.item = w; listo.run(); }).show();
            return;
        }
        new AlertDialog.Builder(act).setTitle("Diámetro · " + f.nombre()).setItems(DIAM[f.sis], (d, w) -> { f.diam = w; listo.run(); }).show();
    }
}
