package co.jose.miinventor;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * v9.3 · House: materiales de los muros.
 * Usted escoge el ladrillo (farol o tolete) o escribe sus medidas: ancho × alto × largo.
 * La app mide los muros de la planta (largo × altura), descuenta puertas, ventanas y pasos,
 * y saca: ladrillos, mortero de pega (cemento y arena) y, si quiere, pañete por las dos caras.
 */
final class MaterialesCasa {

    /** Nombre, ancho (grueso del muro), alto, largo en cm. Medidas comunes en Colombia; se pueden cambiar. */
    static final String[] NOMBRES = {"Farol No. 4 (10×20×30)", "Farol No. 5 (12×20×30)", "Farol No. 6 (15×20×30)",
            "Tolete común (6×12×24.5)", "Bloque de cemento (10×20×40)", "Otro (escribo las medidas)"};
    static final double[][] MEDIDAS = {{10, 20, 30}, {12, 20, 30}, {15, 20, 30}, {6, 12, 24.5}, {10, 20, 40}, {10, 20, 30}};

    private final InventorActivity act;
    private final CasaPlano p;
    private final String nombre;

    MaterialesCasa(InventorActivity act, CasaPlano p, String nombre) { this.act = act; this.p = p; this.nombre = nombre; }

    void abrir() {
        new AlertDialog.Builder(act).setTitle("🧱 ¿Qué ladrillo lleva la casa?")
                .setItems(NOMBRES, (d, i) -> pedirMedidas(i)).setNegativeButton("Cerrar", null).show();
    }

    private void pedirMedidas(int tipo) {
        SharedPreferences pr = act.getSharedPreferences("materiales_casa", Context.MODE_PRIVATE);
        double[] m = MEDIDAS[tipo].clone();
        if (tipo == NOMBRES.length - 1) for (int i = 0; i < 3; i++) m[i] = pr.getFloat("m" + i, (float) m[i]);
        LinearLayout ly = new LinearLayout(act);
        ly.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * act.getResources().getDisplayMetrics().density);
        ly.setPadding(pad, pad / 2, pad, 0);
        String[] et = {"Ancho del ladrillo (cm) = grueso del muro", "Alto (cm)", "Largo (cm)", "Junta de mortero (cm)", "Desperdicio (%)"};
        double[] val = {m[0], m[1], m[2], pr.getFloat("junta", 1f), pr.getFloat("desp", 5f)};
        final EditText[] cs = new EditText[5];
        for (int i = 0; i < 5; i++) {
            TextView t = new TextView(act);
            t.setText(et[i]);
            ly.addView(t);
            cs[i] = new EditText(act);
            cs[i].setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            cs[i].setText(NBoceto.n(val[i]));
            cs[i].setSelectAllOnFocus(false);
            ly.addView(cs[i]);
        }
        final android.widget.CheckBox pan = new android.widget.CheckBox(act);
        pan.setText("Pañete por las dos caras (1.5 cm)");
        pan.setChecked(pr.getBoolean("panete", true));
        ly.addView(pan);
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.addView(ly);
        new AlertDialog.Builder(act).setTitle("🧱 " + NOMBRES[tipo]).setView(sv)
                .setPositiveButton("Calcular", (d, w) -> {
                    double[] v = new double[5];
                    try { for (int i = 0; i < 5; i++) v[i] = Double.parseDouble(cs[i].getText().toString().replace(',', '.')); }
                    catch (Exception e) { Toast.makeText(act, "Revise los números", Toast.LENGTH_LONG).show(); return; }
                    if (v[0] <= 0 || v[1] <= 0 || v[2] <= 0) { Toast.makeText(act, "Las medidas deben ser mayores que 0", Toast.LENGTH_LONG).show(); return; }
                    SharedPreferences.Editor ed = pr.edit();
                    if (tipo == NOMBRES.length - 1) for (int i = 0; i < 3; i++) ed.putFloat("m" + i, (float) v[i]);
                    ed.putFloat("junta", (float) v[3]).putFloat("desp", (float) v[4]).putBoolean("panete", pan.isChecked()).apply();
                    mostrar(calcular(NOMBRES[tipo], v, pan.isChecked()));
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Arma el texto de materiales. Medidas del ladrillo en cm; la casa en mm. */
    String calcular(String nomLad, double[] v, boolean panete) {
        double anchoL = v[0] / 100, altoL = v[1] / 100, largoL = v[2] / 100, junta = v[3] / 100, desp = v[4] / 100;
        double H = p.alto / 1000.0;
        // largo de muros: cada celda de muro de la planta es un rectángulo; su lado largo es el largo del muro
        List<float[]> cs = p.celdasMuro(null);
        double largo = 0;
        for (float[] c : cs) {
            double dx = (c[2] - c[0]) / 1000.0, dy = (c[3] - c[1]) / 1000.0;
            largo += Math.max(dx, dy);
        }
        double bruto = largo * H;
        double huecos = 0;
        int puertas = 0, ventanas = 0, pasos = 0;
        StringBuilder det = new StringBuilder();
        for (CasaPlano.Abertura a : p.aberturas) {
            double ar = a.ancho / 1000.0 * Math.min(a.alto, Math.max(0, p.alto - a.ante)) / 1000.0;
            huecos += ar;
            String q = a.tipo == 1 ? "Ventana" : a.tipo == 2 ? "Paso" : a.tipo == 3 ? "Puerta doble" : a.tipo == 4 ? "Puerta corrediza" : "Puerta";
            if (a.tipo == 1) ventanas++; else if (a.tipo == 2) pasos++; else puertas++;
            det.append(String.format(Locale.US, "  • %s %.2f × %.2f m%s\n", q, a.ancho / 1000.0, a.alto / 1000.0,
                    a.tipo == 1 ? String.format(Locale.US, " (antepecho %.2f m)", a.ante / 1000.0) : ""));
        }
        double neto = Math.max(0, bruto - huecos);
        double porM2 = 1.0 / ((largoL + junta) * (altoL + junta));
        double ladrillos = Math.ceil(neto * porM2 * (1 + desp));
        // mortero de pega: el muro de ladrillo menos lo que ocupan los ladrillos
        double volMuro = neto * anchoL;
        double volLad = neto * porM2 * largoL * altoL * anchoL;
        double pega = Math.max(0, volMuro - volLad) * 1.15;          // +15 % de pérdida
        double pan = panete ? neto * 2 * 0.015 * 1.10 : 0;            // dos caras, 1.5 cm, +10 %
        double mort = pega + pan;
        // mortero 1:4 → por m³: 8 bultos de cemento de 50 kg y 1.10 m³ de arena
        double bultos = Math.ceil(mort * 8 * 2) / 2.0;
        double arena = Math.ceil(mort * 1.10 * 10) / 10.0;

        StringBuilder t = new StringBuilder();
        t.append("# MATERIALES DE MUROS · Casa «").append(nombre).append("»\n");
        t.append(String.format(Locale.US, "Ladrillo: %s\n", nomLad));
        t.append(String.format(Locale.US, "Medidas: %s × %s × %s cm · junta %s cm\n\n", NBoceto.n(v[0]), NBoceto.n(v[1]), NBoceto.n(v[2]), NBoceto.n(v[3])));
        t.append("# MUROS\n");
        t.append(String.format(Locale.US, "Largo de muros: %.2f m · altura %.2f m\n", largo, H));
        t.append(String.format(Locale.US, "Área bruta: %.2f m²\n", bruto));
        t.append(String.format(Locale.US, "Menos huecos (%d puertas, %d ventanas, %d pasos): %.2f m²\n", puertas, ventanas, pasos, huecos));
        t.append(det);
        t.append(String.format(Locale.US, "Área neta de muro: %.2f m²\n\n", neto));
        t.append("# LISTA PARA COMPRAR\n");
        t.append(String.format(Locale.US, "🧱 Ladrillos: %d  (%.1f por m² + %s%% de desperdicio)\n", (long) ladrillos, porM2, NBoceto.n(v[4])));
        t.append(String.format(Locale.US, "🪣 Cemento: %s bultos de 50 kg\n", NBoceto.n(bultos)));
        t.append(String.format(Locale.US, "⛰ Arena: %s m³\n", NBoceto.n(arena)));
        t.append(String.format(Locale.US, "   (mortero 1:4 · pega %.2f m³%s)\n\n", pega, panete ? String.format(Locale.US, " + pañete %.2f m³", pan) : ""));
        t.append("# OJO\n");
        t.append("Es un cálculo para comprar: no incluye columnas, vigas, cimientos ni piso.\n");
        t.append("Confirme el precio y la medida real del ladrillo en el depósito (cambian de una ladrillera a otra).\n");
        return t.toString();
    }

    private void mostrar(String t) {
        TextView tv = new TextView(act);
        tv.setText(t.replace("# ", ""));
        tv.setTextSize(15);
        tv.setTextColor(0xFF000000);
        tv.setBackgroundColor(0xFFFFFFFF);
        int pad = (int) (14 * act.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTextIsSelectable(true);
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.addView(tv);
        new AlertDialog.Builder(act).setTitle("🧱 Materiales de muros").setView(sv)
                .setPositiveButton("🖨 PDF carta", (d, w) -> Ui.pdf(act, "Materiales de muros · " + nombre, t, "Materiales_" + nombre))
                .setNeutralButton("📋 Copiar", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("materiales", t.replace("# ", "")));
                    Toast.makeText(act, "Copiado: péguelo en WhatsApp", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Cerrar", null).show();
    }
}
