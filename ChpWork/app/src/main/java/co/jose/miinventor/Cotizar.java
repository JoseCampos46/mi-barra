package co.jose.miinventor;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * v8.7 · 💰 Cotizar: materiales (filas), trabajo en taller, transporte, instalación e imprevistos;
 * total, anticipo (50 % por defecto) y saldo. Sale en PDF carta o por WhatsApp.
 * Cada cotización es su archivo en la carpeta del trabajo / Cotizaciones.
 */
final class Cotizar {

    static final class Fila {
        String desc = "";
        double cant = 1, valor = 0;
        Fila() { }
        Fila(String d, double c, double v) { desc = d; cant = c; valor = v; }
    }

    static final class Cot {
        String nombre = "Cotización 1", cliente = "", trabajo = "";
        double taller = 0, transporte = 0, instalacion = 0, imprevistos = 0, anticipo = 50;
        final List<Fila> filas = new ArrayList<>();

        double materiales() { double t = 0; for (Fila f : filas) t += f.cant * f.valor; return t; }
        double subtotal() { return materiales() + taller + transporte + instalacion; }
        double total() { return subtotal() * (1 + imprevistos / 100.0); }

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("n", nombre); o.put("cli", cliente); o.put("tra", trabajo);
            o.put("tal", taller); o.put("trn", transporte); o.put("ins", instalacion); o.put("imp", imprevistos); o.put("ant", anticipo);
            JSONArray a = new JSONArray();
            for (Fila f : filas) a.put(new JSONArray().put(f.desc).put(f.cant).put(f.valor));
            o.put("f", a);
            return o;
        }

        static Cot de(JSONObject o) {
            Cot c = new Cot();
            c.nombre = o.optString("n", c.nombre); c.cliente = o.optString("cli", ""); c.trabajo = o.optString("tra", "");
            c.taller = o.optDouble("tal", 0); c.transporte = o.optDouble("trn", 0); c.instalacion = o.optDouble("ins", 0);
            c.imprevistos = o.optDouble("imp", 0); c.anticipo = o.optDouble("ant", 50);
            JSONArray a = o.optJSONArray("f");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONArray f = a.optJSONArray(i);
                if (f != null) c.filas.add(new Fila(f.optString(0), f.optDouble(1, 1), f.optDouble(2, 0)));
            }
            return c;
        }
    }

    private final InventorActivity act;
    private final File carpeta;
    private Cot c;

    Cotizar(InventorActivity act) {
        this.act = act;
        this.carpeta = act.carpetaDe("Cotizaciones");
    }

    /** La librería de cotizaciones de la carpeta del trabajo, o una nueva. */
    void abrir() {
        File[] fs = carpeta.listFiles(x -> x.getName().endsWith(".json"));
        List<File> l = new ArrayList<>();
        if (fs != null) for (File f : fs) l.add(f);
        l.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String[] it = new String[l.size() + 1];
        it[0] = "➕ Cotización nueva";
        for (int i = 0; i < l.size(); i++) it[i + 1] = "💰 " + l.get(i).getName().replace(".json", "");
        new AlertDialog.Builder(act).setTitle("💰 Cotizar · " + act.proyectoAct()).setItems(it, (d, w) -> {
            if (w == 0) {
                c = new Cot();
                int n = 1;
                while (new File(carpeta, "Cotización " + n + ".json").exists()) n++;
                c.nombre = "Cotización " + n;
                c.trabajo = act.proyectoAct();
                c.filas.add(new Fila("Material", 1, 0));
                pantalla();
            } else {
                try {
                    c = Cot.de(new JSONObject(Ui.leer(l.get(w - 1))));
                    pantalla();
                } catch (Exception e) { Ui.aviso(act, "No se pudo abrir esa cotización"); }
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    private void guardar() {
        try { Ui.escribir(new File(carpeta, Ui.limpio(c.nombre) + ".json"), c.json().toString()); }
        catch (Exception e) { Ui.aviso(act, "No se pudo guardar"); }
    }

    private void pantalla() {
        Runnable[] volver = new Runnable[1];
        Object[] pn = Ui.pantalla(act, "💰 Cotizar · «" + c.nombre + "»", -1, () -> volver[0].run());
        android.app.Dialog dlg = (android.app.Dialog) pn[0];
        LinearLayout raiz = (LinearLayout) pn[1];

        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(act);
        sv.addView(l);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        EditText cli = Ui.letras(act, c.cliente), tra = Ui.letras(act, c.trabajo);
        LinearLayout f0 = new LinearLayout(act);
        f0.addView(Ui.columna(act, "Cliente", cli), Ui.peso(act, 1));
        f0.addView(Ui.columna(act, "Trabajo", tra), Ui.peso(act, 1));
        l.addView(f0);

        l.addView(Ui.etiqueta(act, "MATERIALES (descripción, cantidad y valor de cada uno)"));
        LinearLayout lista = new LinearLayout(act);
        lista.setOrientation(LinearLayout.VERTICAL);
        l.addView(lista);
        List<EditText[]> campos = new ArrayList<>();
        TextView resumen = Ui.etiqueta(act, "");
        resumen.setTextColor(0xFF81C784);
        resumen.setTextSize(15);

        EditText tal = Ui.numero(act, c.taller, "Trabajo en taller ($)"), trn = Ui.numero(act, c.transporte, "Transporte ($)"),
                ins = Ui.numero(act, c.instalacion, "Instalación ($)"), imp = Ui.numero(act, c.imprevistos, "Imprevistos (%)"),
                ant = Ui.numero(act, c.anticipo, "Anticipo (%)");

        Runnable leer = () -> {
            c.cliente = Ui.txt(cli); c.trabajo = Ui.txt(tra);
            for (int i = 0; i < campos.size() && i < c.filas.size(); i++) {
                Fila f = c.filas.get(i);
                f.desc = Ui.txt(campos.get(i)[0]);
                f.cant = Math.max(0, Ui.num(campos.get(i)[1], f.cant));
                f.valor = Math.max(0, Ui.num(campos.get(i)[2], f.valor));
            }
            c.taller = Math.max(0, Ui.num(tal, c.taller)); c.transporte = Math.max(0, Ui.num(trn, c.transporte));
            c.instalacion = Math.max(0, Ui.num(ins, c.instalacion)); c.imprevistos = Math.max(0, Ui.num(imp, c.imprevistos));
            c.anticipo = Math.max(0, Math.min(100, Ui.num(ant, c.anticipo)));
        };
        Runnable refrescar = () -> {
            leer.run();
            double t = c.total(), an = t * c.anticipo / 100;
            resumen.setText("Materiales " + Ui.plata(c.materiales()) + "\nTOTAL " + Ui.plata(t)
                    + "\nAnticipo " + Pieza.n((float) c.anticipo) + " %: " + Ui.plata(an) + " · Saldo: " + Ui.plata(t - an));
        };
        android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int x, int y) { }
            public void onTextChanged(CharSequence a, int b, int x, int y) { }
            public void afterTextChanged(android.text.Editable e) { refrescar.run(); }
        };
        Runnable[] pintar = new Runnable[1];
        pintar[0] = () -> {
            lista.removeAllViews();
            campos.clear();
            int k = 1;
            for (Fila f : c.filas) {
                LinearLayout caja = new LinearLayout(act);
                caja.setOrientation(LinearLayout.VERTICAL);
                caja.setPadding(Ui.dp(act, 6), Ui.dp(act, 4), Ui.dp(act, 6), Ui.dp(act, 6));
                android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
                gd.setColor(0xFF222B3A);
                gd.setCornerRadius(Ui.dp(act, 8));
                caja.setBackground(gd);
                EditText de = Ui.letras(act, f.desc);
                de.setHint(k++ + ". Descripción (ej. Tubo 2x1 cal 18)");
                caja.addView(de);
                LinearLayout fl = new LinearLayout(act);
                fl.setGravity(Gravity.CENTER_VERTICAL);
                EditText ca = Ui.numero(act, f.cant, "Cantidad"), va = Ui.numero(act, f.valor, "Valor de cada uno ($)");
                ca.addTextChangedListener(tw);
                va.addTextChangedListener(tw);
                fl.addView(Ui.columna(act, "Cant.", ca), Ui.peso(act, 0.8f));
                fl.addView(Ui.columna(act, "Valor c/u", va), Ui.peso(act, 1.6f));
                fl.addView(Ui.boton(act, "🗑", 0xFFC62828, () -> { leer.run(); c.filas.remove(f); pintar[0].run(); refrescar.run(); }), new LinearLayout.LayoutParams(Ui.dp(act, 46), Ui.dp(act, 44)));
                caja.addView(fl);
                campos.add(new EditText[]{de, ca, va});
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
                cp.topMargin = Ui.dp(act, 5);
                lista.addView(caja, cp);
            }
        };
        pintar[0].run();
        l.addView(Ui.boton(act, "➕ Material", 0xFF1565C0, () -> { leer.run(); c.filas.add(new Fila()); pintar[0].run(); refrescar.run(); }));

        l.addView(Ui.etiqueta(act, "OTROS VALORES"));
        LinearLayout f1 = new LinearLayout(act);
        f1.addView(Ui.columna(act, "Taller", tal), Ui.peso(act, 1));
        f1.addView(Ui.columna(act, "Transporte", trn), Ui.peso(act, 1));
        f1.addView(Ui.columna(act, "Instalación", ins), Ui.peso(act, 1));
        l.addView(f1);
        LinearLayout f2 = new LinearLayout(act);
        f2.addView(Ui.columna(act, "Imprevistos %", imp), Ui.peso(act, 1));
        f2.addView(Ui.columna(act, "Anticipo %", ant), Ui.peso(act, 1));
        l.addView(f2);
        for (EditText e : new EditText[]{tal, trn, ins, imp, ant}) e.addTextChangedListener(tw);
        l.addView(resumen);
        refrescar.run();

        LinearLayout abajo = new LinearLayout(act);
        abajo.addView(Ui.boton(act, "💾 Guardar", 0xFF2E7D32, () -> { leer.run(); guardar(); Ui.aviso(act, "✔ Guardada «" + c.nombre + "»"); }), Ui.peso(act, 1));
        abajo.addView(Ui.boton(act, "🖨 PDF", 0xFF6A1B9A, () -> { leer.run(); guardar(); Ui.pdf(act, "COTIZACIÓN · " + c.trabajo, texto(), "Cotizacion_"); }), Ui.peso(act, 1));
        abajo.addView(Ui.boton(act, "💬 WhatsApp", 0xFF00897B, () -> { leer.run(); guardar(); Ui.whatsapp(act, texto().replace("# ", "").replace("#", "")); }), Ui.peso(act, 1.2f));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = Ui.dp(act, 6);
        raiz.addView(abajo, ap);

        volver[0] = () -> new AlertDialog.Builder(act).setTitle("¿Guardar los cambios?").setMessage("«" + c.nombre + "»")
                .setPositiveButton("💾 Guardar", (d, w) -> { leer.run(); guardar(); dlg.dismiss(); })
                .setNegativeButton("No guardar", (d, w) -> dlg.dismiss())
                .setNeutralButton("Seguir aquí", null).show();
        dlg.setOnCancelListener(d -> { });
        dlg.show();
    }

    private String texto() {
        StringBuilder sb = new StringBuilder();
        sb.append("# Cliente: ").append(c.cliente.isEmpty() ? "—" : c.cliente).append('\n');
        sb.append("Trabajo: ").append(c.trabajo).append('\n');
        sb.append("Fecha: ").append(new SimpleDateFormat("d/MM/yyyy", Locale.US).format(new Date())).append("\n\n");
        sb.append("# MATERIALES\n");
        int k = 1;
        for (Fila f : c.filas) {
            if (f.desc.isEmpty() && f.valor == 0) continue;
            sb.append(k++).append(". ").append(f.desc.isEmpty() ? "Material" : f.desc).append(" · ").append(Pieza.n((float) f.cant))
                    .append(" × ").append(Ui.plata(f.valor)).append(" = ").append(Ui.plata(f.cant * f.valor)).append('\n');
        }
        sb.append("# Total materiales: ").append(Ui.plata(c.materiales())).append("\n\n");
        if (c.taller > 0) sb.append("Trabajo en taller: ").append(Ui.plata(c.taller)).append('\n');
        if (c.transporte > 0) sb.append("Transporte: ").append(Ui.plata(c.transporte)).append('\n');
        if (c.instalacion > 0) sb.append("Instalación: ").append(Ui.plata(c.instalacion)).append('\n');
        if (c.imprevistos > 0) sb.append("Imprevistos (").append(Pieza.n((float) c.imprevistos)).append(" %): ").append(Ui.plata(c.subtotal() * c.imprevistos / 100)).append('\n');
        double t = c.total(), an = t * c.anticipo / 100;
        sb.append("\n# TOTAL: ").append(Ui.plata(t)).append('\n');
        sb.append("# Anticipo (").append(Pieza.n((float) c.anticipo)).append(" %): ").append(Ui.plata(an)).append('\n');
        sb.append("Saldo contra entrega: ").append(Ui.plata(t - an)).append('\n');
        return sb.toString();
    }
}
