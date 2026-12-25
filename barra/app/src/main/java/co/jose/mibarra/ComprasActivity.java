package co.jose.mibarra;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Calculadora de compras: listas guardadas dentro de la app, sin límite.
 *  v88: casilla del almacén, unidades (libra, caja, paquete…), «trae 12: sale a $… cada una» y Alex llena las casillas con lo que oye. */
public class ComprasActivity extends VentanaActivity implements Ayudante.Oyente {
    @Override protected String ayudanteId() { return "compras"; } // v86

    private static class Fila {
        View vista;
        EditText art, cant, valor, trae;
        Button unidad;
        TextView num, total, sale;
        LinearLayout lTrae;
        String traeQue = "unidades";
    }

    private File carpeta, actual;
    private LinearLayout filas;
    private EditText nombre, almacen;
    private TextView granTotal;
    private FrameLayout lugarAlex;
    private ScrollView rollo;
    private LinearLayout raizLista;
    private String antes;              // v88: como estaba la lista antes de lo último que hizo Alex («deshacer»)
    private boolean armando;
    private boolean comprado;          // v89: solo las listas compradas suman en «Mis gastos»
    private Button bComprado;
    private boolean enGastos;
    private int gTipo = GastosCompras.MES, gAtras = 0;
    private static final int AMARILLO = 0xFFFFF176;
    private static final String[] TIENDAS = {"D1", "Galerías", "Comfandi", "Dollarcity"};
    private final List<Fila> lista = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.app.ActionBar ab = getActionBar();
        if (ab != null) {      // el nombre completo y la versión, bien visibles
            android.text.SpannableString t = new android.text.SpannableString("ChpCompras");
            t.setSpan(new android.text.style.RelativeSizeSpan(0.72f), 0, t.length(), 0);
            ab.setTitle(t);
            ab.setSubtitle("v" + Util.version(this));
        }
        carpeta = new File(getFilesDir(), "listas");
        carpeta.mkdirs();
        mostrarListas();
    }

    @Override
    protected void onPause() {
        super.onPause();
        guardar(false);
    }

    @Override
    public void onBackPressed() {
        if (actual != null) {
            guardar(false);
            mostrarListas();
        } else if (enGastos) {
            mostrarListas();
        } else {
            super.onBackPressed();
        }
    }

    // ---------------- Pantalla: mis listas ----------------

    private void mostrarListas() {
        actual = null;
        enGastos = false;
        lista.clear();
        antes = null;
        lugarAlex = new FrameLayout(this);
        LinearLayout l = vertical();
        int p = dp(16);
        l.setPadding(p, p, p, p);
        l.addView(titulo("🛒 Mis listas de compras"));
        l.addView(lugarAlex);
        Button nueva = boton("＋  Nueva lista", 0xFF2E7D32);
        nueva.setOnClickListener(v -> abrirLista(new File(carpeta, System.currentTimeMillis() + ".txt"), true));
        l.addView(nueva, ancho(48));
        Button gastos = boton("📊  Mis gastos", 0xFF00695C);
        gastos.setOnClickListener(v -> mostrarGastos(GastosCompras.MES, 0));
        l.addView(gastos, ancho(48));

        File[] fs = carpeta.listFiles();
        if (fs == null || fs.length == 0) {
            TextView t = new TextView(this);
            t.setText("\nTodavía no hay listas guardadas.");
            t.setTextSize(16);
            l.addView(t);
        } else {
            Arrays.sort(fs, (a, c) -> Long.compare(c.lastModified(), a.lastModified()));
            for (File f : fs) {
                String[] r = resumen(f);
                Button bt = boton(r[0] + "\n" + r[1], 0xFF37474F);
                bt.setOnClickListener(v -> abrirLista(f, false));
                l.addView(bt, ancho(72));
            }
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
    }

    private String[] resumen(File f) {
        try {
            List<String> ls = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            String[] cab = (ls.isEmpty() ? "Lista" : ls.get(0)).split("\t", -1);
            String n = conHora(cab[0], f) + (cab.length > 1 && !cab[1].isEmpty() ? "  ·  " + cab[1] : "");
            String ya = cab.length > 2 && "C".equals(cab[2]) ? "   ✔ Comprado" : "";
            long g = 0;
            for (int i = 1; i < ls.size(); i++) {
                String[] p = ls.get(i).split("\t", -1);
                if (p.length >= 4) g += Math.round(Util.cantidad(p[1]) * Util.valor(p[3]));
            }
            return new String[]{n, Util.pesos(g) + ya};
        } catch (Exception e) {
            return new String[]{"Lista", ""};
        }
    }

    // ---------------- La hora de la compra (cuando se empezó la lista) ----------------

    private static long cuando(File f) {
        String n = f.getName().replaceAll("[^0-9]", "");
        try { if (n.length() == 13) return Long.parseLong(n); } catch (Exception ignored) {}
        return f.lastModified() > 0 ? f.lastModified() : System.currentTimeMillis();
    }

    private static String fechaHora(long t) { return new SimpleDateFormat("dd MM yy HH:mm", Locale.US).format(new Date(t)); }

    /** «Compras 23 12 26 08:11». Las listas viejas («Compras 23-12-2026») también quedan con su hora. */
    private static String conHora(String nombre, File f) {
        String n = nombre.trim(), h = fechaHora(cuando(f));
        if (n.isEmpty()) return "Compras " + h;
        if (n.matches(".*\\d\\d \\d\\d \\d\\d \\d\\d:\\d\\d.*")) return n;
        if (n.matches("Compras \\d\\d-\\d\\d-\\d{4}")) return "Compras " + h;
        return n + " " + h;
    }

    private String titulo() { return conHora(nombre.getText().toString(), actual); }

    // ---------------- Pantalla: una lista ----------------

    private void abrirLista(File f, boolean nueva) {
        actual = f;
        lista.clear();
        antes = null;
        enGastos = false;
        comprado = false;
        armando = true;
        int p = dp(8);

        LinearLayout raiz = vertical();
        raizLista = raiz;
        raiz.setPadding(p, dp(4), p, dp(4));
        raiz.setFocusableInTouchMode(true);     // ninguna casilla queda escogida sola: Alex llena; la que usted toque, esa corrige

        LinearLayout arriba = horizontal();
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        Button volver = boton("← Mis listas", 0xFF546E7A);
        volver.setTextSize(14);
        volver.setPadding(dp(6), 0, dp(6), 0);
        volver.setOnClickListener(v -> onBackPressed());
        arriba.addView(volver, new LinearLayout.LayoutParams(dp(112), dp(40)));
        nombre = new EditText(this);
        nombre.setHint("Nombre de la lista");
        nombre.setTextSize(16);
        nombre.setTypeface(Typeface.DEFAULT_BOLD);
        nombre.setSingleLine(true);
        arriba.addView(nombre, peso(1));
        raiz.addView(arriba);

        // el almacén: se dice («almacén D1»), se toca o se escribe
        LinearLayout tienda = horizontal();
        tienda.setGravity(Gravity.CENTER_VERTICAL);
        TextView ta = new TextView(this);
        ta.setText("🏪 Almacén");
        ta.setTextSize(16);
        ta.setTextColor(Color.BLACK);
        tienda.addView(ta);
        almacen = campo("¿Cuál almacén?", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        almacen.setTextSize(18);
        almacen.setTypeface(Typeface.DEFAULT_BOLD);
        almacen.setTextColor(Color.BLACK);
        almacen.addTextChangedListener(vigila());
        tienda.addView(almacen, peso(1));
        bComprado = boton("", 0);
        bComprado.setTextSize(14);
        bComprado.setPadding(dp(8), 0, dp(8), 0);
        bComprado.setOnClickListener(v -> { marcar(!comprado); guardar(false); });
        tienda.addView(bComprado, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        raiz.addView(tienda);
        LinearLayout chips = horizontal();
        for (String x : TIENDAS) chips.addView(chip(x, v -> { almacen.setText(x); soltar(); }));
        chips.addView(chip("＋ Otro", v -> { almacen.setText(""); teclear(almacen); }));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        raiz.addView(hs);

        filas = vertical();
        rollo = new ScrollView(this);
        rollo.addView(filas);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rp.topMargin = dp(4);
        raiz.addView(rollo, rp);

        lugarAlex = new FrameLayout(this);      // Alex tiene su propio renglón: no tapa ningún botón
        raiz.addView(lugarAlex, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout suma = horizontal();
        suma.setGravity(Gravity.CENTER_VERTICAL);
        Button agregar = boton("＋ Agregar a mano", 0xFF2E7D32);
        agregar.setTextSize(14);
        agregar.setPadding(dp(8), 0, dp(8), 0);
        agregar.setOnClickListener(v -> {
            Fila r = agregarFila("", "", "", "", "", "");
            recalcular();
            teclear(r.art);
            abajo();
        });
        suma.addView(agregar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)));
        granTotal = new TextView(this);
        granTotal.setTextSize(20);
        granTotal.setTextColor(Color.BLACK);
        granTotal.setTypeface(Typeface.DEFAULT_BOLD);
        granTotal.setGravity(Gravity.END);
        suma.addView(granTotal, peso(1));
        raiz.addView(suma);

        LinearLayout a1 = horizontal();
        a1.addView(accion("💾", "Guardar", 0xFF1565C0, v -> guardar(true)), peso(1));
        a1.addView(accion("📤", "WhatsApp", 0xFF1B7E34, v -> compartir()), peso(1));
        a1.addView(accion("🖨", "Imprimir", 0xFF6A1B9A, v -> imprimir()), peso(1));
        a1.addView(accion("⬇", "Excel", 0xFF00695C, v -> exportar()), peso(1));
        a1.addView(accion("🗑", "Borrar", 0xFFC62828, v -> borrar()), peso(1));
        raiz.addView(a1);

        setContentView(raiz);
        raiz.requestFocus();

        if (!nueva) cargar(f);
        if (nombre.getText().length() == 0 || nombre.getText().toString().trim().matches("Compras \\d\\d-\\d\\d-\\d{4}"))
            nombre.setText(conHora(nombre.getText().toString(), f));
        marcar(comprado);
        if (lista.isEmpty()) agregarFila("", "", "", "", "", "");
        armando = false;
        recalcular();
    }

    private void marcar(boolean si) {
        comprado = si;
        if (bComprado == null) return;
        bComprado.setText(si ? "✔ Comprado" : "☐ Comprado");
        bComprado.setTextColor(si ? Color.WHITE : Color.BLACK);
        GradientDrawable g = new GradientDrawable();
        g.setColor(si ? 0xFF2E7D32 : 0xFFFFFFFF);
        g.setStroke(dp(2), 0xFF2E7D32);
        g.setCornerRadius(dp(10));
        bComprado.setBackground(g);
    }

    private Fila agregarFila(String art, String cant, String uni, String val, String trae, String que) {
        Fila r = new Fila();
        LinearLayout card = vertical();
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFFFFF);
        g.setStroke(dp(1), 0xFFB0BEC5);
        g.setCornerRadius(dp(10));
        card.setBackground(g);
        card.setPadding(dp(8), dp(2), dp(4), dp(2));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = dp(6);

        LinearLayout l1 = horizontal();
        l1.setGravity(Gravity.CENTER_VERTICAL);
        r.num = texto("", 16, true);
        l1.addView(r.num);
        r.art = campo("Artículo", art,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        r.art.setTypeface(Typeface.DEFAULT_BOLD);
        l1.addView(r.art, peso(1));
        TextView x = texto("✕", 18, true);
        x.setGravity(Gravity.CENTER);
        x.setContentDescription("Quitar este artículo");
        x.setOnClickListener(v -> {
            filas.removeView(card);
            lista.remove(r);
            recalcular();
        });
        l1.addView(x, new LinearLayout.LayoutParams(dp(44), dp(40)));
        card.addView(l1);

        LinearLayout l2 = horizontal();
        l2.setGravity(Gravity.CENTER_VERTICAL);
        r.cant = campo("Cant.", cant, InputType.TYPE_CLASS_NUMBER);
        r.cant.setKeyListener(DigitsKeyListener.getInstance("0123456789.,"));
        r.cant.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        l2.addView(r.cant, peso(0.9f));

        r.unidad = new Button(this);
        r.unidad.setAllCaps(false);
        r.unidad.setTextSize(14);
        r.unidad.setTextColor(Color.BLACK);
        r.unidad.setSingleLine(true);
        r.unidad.setMinWidth(0);
        r.unidad.setMinimumWidth(0);
        r.unidad.setPadding(dp(2), 0, dp(2), 0);
        r.unidad.setOnClickListener(v -> escogerUnidad(r));
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(0, dp(38), 1.3f);
        up.setMargins(dp(2), dp(2), dp(2), dp(2));
        l2.addView(r.unidad, up);

        r.valor = campo("Valor", val, InputType.TYPE_CLASS_NUMBER);
        l2.addView(r.valor, peso(1.4f));

        r.total = texto("", 16, true);
        r.total.setGravity(Gravity.END);
        r.total.setSingleLine(true);
        l2.addView(r.total, peso(1.6f));
        card.addView(l2);

        // «Trae 12 unidades: sale a $ 3.500 cada una»
        r.lTrae = horizontal();
        r.lTrae.setGravity(Gravity.CENTER_VERTICAL);
        r.lTrae.addView(texto("Trae", 15, false));
        r.trae = campo("¿cuántas?", trae, InputType.TYPE_CLASS_NUMBER);
        r.trae.setTextSize(15);
        r.trae.setMinWidth(dp(48));
        r.trae.setGravity(Gravity.CENTER);
        r.lTrae.addView(r.trae);
        r.sale = texto("", 15, false);
        r.lTrae.addView(r.sale, peso(1));
        card.addView(r.lTrae);
        if (que != null && !que.isEmpty()) r.traeQue = que;
        r.lTrae.setVisibility(trae.isEmpty() ? View.GONE : View.VISIBLE);

        ponerUnidad(r, uni);
        TextWatcher w = vigila();
        r.art.addTextChangedListener(w);
        r.cant.addTextChangedListener(w);
        r.valor.addTextChangedListener(w);
        r.trae.addTextChangedListener(w);

        filas.addView(card, cp);
        r.vista = card;
        lista.add(r);
        return r;
    }

    private TextWatcher vigila() {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { recalcular(); }
        };
    }

    /** Listas viejas y las de ChpAlex traen «k» y «u». */
    private void ponerUnidad(Fila r, String u) {
        r.unidad.setTag("k".equalsIgnoreCase(u) ? "kilo" : "u".equalsIgnoreCase(u) ? "unidad" : u == null ? "" : u);
    }

    private void escogerUnidad(Fila r) {
        String[] us = {"unidad", "libra", "kilo", "caja", "paquete", "bolsa", "docena", "botella", "frasco", "tarro", "lata", "litro", "bandeja", "cubeta", "rollo", "bulto"};
        new AlertDialog.Builder(this).setTitle("¿Libra, unidad o caja?").setItems(us, (d, w) -> {
            ponerUnidad(r, us[w]);
            if (us[w].matches("caja|paquete|bolsa|bandeja|cubeta")) r.lTrae.setVisibility(View.VISIBLE);
            recalcular();
        }).show();
    }

    private String uni(Fila r) { Object u = r.unidad.getTag(); return u == null ? "" : u.toString(); }
    private double cuanto(Fila r) { return Util.cantidad(r.cant.getText().toString()); }
    private String uniTxt(Fila r) { return uni(r).isEmpty() ? "u" : CompraVoz.plural(uni(r), cuanto(r)); }

    /** «trae 12 unidades a $ 3.500 cada una», o vacío. */
    private String traeTxt(Fila r) {
        long n = Util.valor(r.trae.getText().toString()), v = Util.valor(r.valor.getText().toString());
        if (n <= 0) return "";
        return "trae " + n + " " + r.traeQue + (v > 0 ? " a " + Util.pesos(Math.round((double) v / n)) + " " + CompraVoz.cada(r.traeQue) : "");
    }

    private long total(Fila r) {
        return Math.round(Util.cantidad(r.cant.getText().toString()) * Util.valor(r.valor.getText().toString()));
    }

    private boolean vacia(Fila r) {
        return r.art.getText().toString().trim().isEmpty() && r.valor.getText().toString().trim().isEmpty();
    }

    /** Ni una letra: la fila en blanco que espera el siguiente artículo. */
    private boolean enBlanco(Fila r) {
        return vacia(r) && r.cant.getText().length() == 0 && r.trae.getText().length() == 0 && uni(r).isEmpty();
    }

    private void recalcular() {
        if (granTotal == null || armando) return;
        long g = 0;
        int n = 0;
        for (Fila r : lista) {
            long t = total(r);
            g += t;
            r.num.setText((++n) + ".");
            r.total.setText(Util.pesos(t));
            boolean blanca = enBlanco(r);
            r.unidad.setText(uni(r).isEmpty() ? "unidad?" : CompraVoz.plural(uni(r), cuanto(r)));
            falta(r.art, !blanca && r.art.getText().toString().trim().isEmpty());
            falta(r.cant, !blanca && r.cant.getText().toString().trim().isEmpty());
            falta(r.valor, !blanca && r.valor.getText().toString().trim().isEmpty());
            GradientDrawable u = new GradientDrawable();
            u.setColor(!blanca && uni(r).isEmpty() ? AMARILLO : 0xFFE3E8EC);
            u.setCornerRadius(dp(8));
            r.unidad.setBackground(u);
            long tr = Util.valor(r.trae.getText().toString()), v = Util.valor(r.valor.getText().toString());
            r.sale.setText(tr > 0 && v > 0 ? r.traeQue + ": sale a " + Util.pesos(Math.round((double) v / tr)) + " " + CompraVoz.cada(r.traeQue) : r.traeQue);
        }
        falta(almacen, almacen != null && almacen.getText().toString().trim().isEmpty());
        granTotal.setText("TOTAL: " + Util.pesos(g));
    }

    /** Lo que no se dijo queda en amarillo; al llenarlo vuelve a su color. */
    private void falta(EditText e, boolean si) {
        if (e == null) return;
        boolean estaba = e.getTag() != null;
        if (si == estaba) return;
        int a = e.getPaddingLeft(), b = e.getPaddingTop(), c = e.getPaddingRight(), d = e.getPaddingBottom();
        if (si) {
            e.setTag(e.getBackground() == null ? new GradientDrawable() : e.getBackground());
            GradientDrawable g = new GradientDrawable();
            g.setColor(AMARILLO);
            g.setCornerRadius(dp(6));
            e.setBackground(g);
        } else {
            e.setBackground((android.graphics.drawable.Drawable) e.getTag());
            e.setTag(null);
        }
        e.setPadding(a, b, c, d);
    }

    // ---------------- v88: Alex oye y llena ----------------

    @Override public ViewGroup lugarAlex() { return lugarAlex; }
    @Override public String saludoAlex() { return "Diga: «almacén D1», «una caja de leche, 42.000, trae 12»"; }

    @Override
    public String oir(String dicho) {
        int[] g = GastosCompras.pregunta(dicho);
        if (g != null) { guardar(false); return mostrarGastos(g[0], g[1], g[2] == 1); }
        String ya = CompraVoz.nrm(dicho).replaceFirst("^(?:alex|alexa|alice)[ ,]+", "").replaceAll("[.,]+$", "");
        if (ya.matches("(?:mis listas|ver mis listas|volver)")) { guardar(false); mostrarListas(); return "Sus listas"; }
        if (actual != null && ya.matches("(?:no comprado|no esta comprad[oa]|quitar comprado|sin comprar)")) { marcar(false); guardar(false); return "Sin comprar: no suma en Mis gastos"; }
        if (actual != null && ya.matches("(?:comprado|comprada|ya compre|ya pague|pagado|lista comprada|ya esta comprad[oa]|marcar comprado)")) { marcar(true); guardar(false); return "✔ Comprado: ya suma en Mis gastos"; }
        if (actual == null) abrirLista(new File(carpeta, System.currentTimeMillis() + ".txt"), true);   // sin lista abierta: empieza una
        View foco = getCurrentFocus();
        CompraVoz.Cambio c = CompraVoz.orden(dicho);
        String t = CompraVoz.nrm(dicho).replaceFirst("^alex[ ,]+", "").replaceAll("[.,]+$", "");
        if (t.matches("^(guardar|guarda|guarde)( la lista)?$")) { guardar(false); return "Lista guardada"; }
        if (t.matches("^(cuanto llevo|cuanto va|total|el total)$")) return granTotal.getText().toString();
        if (t.matches("^(siguiente|baja|bajar|listo|okay|ok|sigue)$")) { soltar(); return "Diga el siguiente artículo"; }
        String copia = comoTexto();
        String r = c != null ? cambiar(c, copia) : enCasilla(foco, dicho);
        if (r == null) r = anotar(dicho);
        if (r == null) return "No entendí: " + dicho;
        if (c == null || !"deshacer".equals(c.que)) if (!copia.equals(comoTexto())) antes = copia;
        soltar();
        recalcular();
        guardar(false);
        return r;
    }

    /** Usted tocó una casilla: lo que diga va ahí, si es un dato de esa casilla. */
    private String enCasilla(View foco, String dicho) {
        if (!(foco instanceof EditText)) return null;
        CompraVoz.Dicho d = CompraVoz.entender(dicho);
        if (foco == nombre) {
            if (d.almacen != null || !d.items.isEmpty() && d.items.get(0).valor != null) return null;
            nombre.setText(CompraVoz.mayus(dicho));
            return "Nombre: " + nombre.getText();
        }
        if (foco == almacen) {
            if (d.almacen == null && !d.items.isEmpty() && (d.items.get(0).valor != null || d.items.get(0).cant != null)) return null;
            almacen.setText(d.almacen != null ? d.almacen : CompraVoz.mayus(dicho));
            return "Almacén: " + almacen.getText();
        }
        if (d.almacen != null) return null;
        for (Fila r : lista) {
            Double n = CompraVoz.numero(dicho.replaceAll("(?i)\\s*(pesos|unidades)\\s*$", ""));
            if (n != null) {
                if (foco == r.cant) { r.cant.setText(Util.cant(n)); return "Cantidad: " + Util.cant(n); }
                if (foco == r.valor) { r.valor.setText(String.valueOf(Math.round(n))); return "Valor: " + Util.pesos(Math.round(n)); }
                if (foco == r.trae) { r.trae.setText(String.valueOf(Math.round(n))); return "Trae " + Math.round(n); }
            }
            if (foco == r.art && d.items.size() == 1) {
                CompraVoz.Item i = d.items.get(0);
                if (!i.solo() && i.valor == null && i.cant == null && i.trae == null) { r.art.setText(i.nombre); return "Artículo: " + i.nombre; }
            }
        }
        return null;
    }

    private String anotar(String dicho) {
        CompraVoz.Dicho d = CompraVoz.entender(dicho);
        if (d.almacen == null && d.items.isEmpty()) return null;
        StringBuilder s = new StringBuilder();
        if (d.almacen != null) { almacen.setText(d.almacen); s.append("Almacén ").append(d.almacen); }
        for (CompraVoz.Item i : d.items) {
            Fila u = null;
            for (Fila r : lista) if (!enBlanco(r)) u = r;            // el último escrito
            boolean sinNombre = u != null && u.art.getText().toString().trim().isEmpty();
            boolean sigue = u != null && (i.solo() || sinNombre && i.cant == null);   // «…vale 42.000» después de una pausa
            // otra cantidad con el artículo anterior ya completo: es uno nuevo, aunque falte el nombre
            if (sigue && i.solo() && i.cant != null && u.cant.getText().length() > 0 && !sinNombre) sigue = false;
            Fila r = sigue ? u : null;
            if (r == null) {
                for (Fila x : lista) if (enBlanco(x)) { r = x; break; }
                if (r == null) r = agregarFila("", "", "", "", "", "");
            }
            if (!i.solo()) r.art.setText(i.nombre);
            if (i.cant != null) r.cant.setText(Util.cant(i.cant));
            if (i.unidad != null) ponerUnidad(r, i.unidad);
            if (i.valor != null) r.valor.setText(String.valueOf(i.valor));
            if (i.trae != null) {
                r.traeQue = i.traeQue;
                r.trae.setText(String.valueOf(i.trae));
                r.lTrae.setVisibility(View.VISIBLE);
            }
            if (s.length() > 0) s.append(" · ");
            s.append(r.art.getText().length() > 0 ? r.art.getText().toString() : "Anotado");
            if (r.valor.getText().length() > 0) s.append(" ").append(Util.pesos(Util.valor(r.valor.getText().toString())));
        }
        abajo();
        return s.toString();
    }

    private String cambiar(CompraVoz.Cambio c, String copia) {
        if ("deshacer".equals(c.que)) {
            if (antes == null) return "No hay nada que deshacer";
            armando = true;
            filas.removeAllViews();
            lista.clear();
            ponerTexto(Arrays.asList(antes.split("\n", -1)));
            if (lista.isEmpty()) agregarFila("", "", "", "", "", "");
            armando = false;
            antes = copia;
            return "Quedó como estaba antes";
        }
        if ("almacen".equals(c.que)) { if (!c.texto.isEmpty()) almacen.setText(c.texto); return "Almacén: " + almacen.getText(); }
        Fila r = null;
        if (c.numero > 0) { if (c.numero <= lista.size()) r = lista.get(c.numero - 1); else return "No hay artículo " + c.numero; }
        else if (!c.donde.isEmpty()) {
            for (Fila x : lista) if (CompraVoz.nrm(x.art.getText().toString()).contains(c.donde)) r = x;
            if (r == null) return "No encontré «" + c.donde + "»";
        } else for (Fila x : lista) if (!enBlanco(x)) r = x;
        if (r == null) return "La lista está vacía";
        String q = r.art.getText().toString().trim();
        if ("borrar".equals(c.que)) {
            filas.removeView(r.vista);
            lista.remove(r);
            return "Quité " + (q.isEmpty() ? "el último" : q) + " (diga «deshacer» si no era)";
        }
        if ("nombre".equals(c.que)) { if (c.texto.isEmpty()) return "Diga: corrige el nombre, y cómo se llama"; r.art.setText(CompraVoz.mayus(c.texto)); return "Artículo: " + r.art.getText(); }
        if ("unidad".equals(c.que)) { if (c.texto.isEmpty()) return "Diga: corrige la unidad, libra"; ponerUnidad(r, c.texto); return q + ": " + c.texto; }
        if (c.num == null) return "Diga también el número. Ej.: corrige el precio, 45.000";
        if ("valor".equals(c.que)) { r.valor.setText(String.valueOf(Math.round(c.num))); return q + ": " + Util.pesos(Math.round(c.num)); }
        if ("trae".equals(c.que)) { r.trae.setText(String.valueOf(Math.round(c.num))); r.lTrae.setVisibility(View.VISIBLE); return q + ": trae " + Math.round(c.num); }
        r.cant.setText(Util.cant(c.num));
        return q + ": cantidad " + Util.cant(c.num);
    }

    private void soltar() { if (raizLista != null) raizLista.requestFocus(); }
    private void abajo() { if (rollo != null) rollo.postDelayed(() -> rollo.scrollTo(0, filas.getHeight()), 120); }

    private void teclear(EditText e) {
        e.requestFocus();
        e.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(e, 0), 150);
    }

    // ---------------- Guardar / cargar ----------------

    private static String limpio(String s) { return s.replace('\t', ' ').replace('\n', ' ').trim(); }

    /** Primera línea: nombre y almacén. Luego, por artículo: nombre, cantidad, unidad, valor, cuántas trae y de qué. */
    private String comoTexto() {
        StringBuilder s = new StringBuilder(limpio(nombre.getText().toString())).append('\t')
                .append(limpio(almacen.getText().toString())).append('\t').append(comprado ? "C" : "").append('\n');
        for (Fila r : lista) {
            if (enBlanco(r)) continue;
            s.append(limpio(r.art.getText().toString())).append('\t')
             .append(limpio(r.cant.getText().toString())).append('\t')
             .append(uni(r)).append('\t')
             .append(limpio(r.valor.getText().toString())).append('\t')
             .append(limpio(r.trae.getText().toString())).append('\t')
             .append(limpio(r.traeQue)).append('\n');
        }
        return s.toString();
    }

    private void ponerTexto(List<String> ls) {
        if (ls.isEmpty()) return;
        String[] cab = ls.get(0).split("\t", -1);
        nombre.setText(cab[0]);
        almacen.setText(cab.length > 1 ? cab[1] : "");
        marcar(cab.length > 2 && "C".equals(cab[2]));
        for (int i = 1; i < ls.size(); i++) {
            String[] p = ls.get(i).split("\t", -1);
            if (p.length < 4) continue;
            String art = p[0], u = p[2];
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.+) \\(([^()]+)\\)$").matcher(art);
            if ("u".equals(u) && m.find() && CompraVoz.unidadDe(m.group(2)) != null) { art = m.group(1); u = CompraVoz.unidadDe(m.group(2)); }   // «Arroz (libra)» de ChpAlex
            agregarFila(art, p[1], u, p[3], p.length > 4 ? p[4] : "", p.length > 5 ? p[5] : "");
        }
    }

    private void guardar(boolean avisar) {
        if (actual == null || nombre == null) return;
        boolean hay = !almacen.getText().toString().trim().isEmpty();
        for (Fila r : lista) if (!enBlanco(r)) hay = true;
        if (!hay && !actual.exists()) {
            if (avisar) aviso("La lista está vacía");
            return;
        }
        try {
            Files.write(actual.toPath(), comoTexto().getBytes(StandardCharsets.UTF_8));
            if (avisar) aviso("💾 Lista guardada");
        } catch (Exception e) {
            aviso("No se pudo guardar: " + e.getMessage());
        }
    }

    private void cargar(File f) {
        try {
            ponerTexto(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            aviso("No se pudo abrir la lista: " + e.getMessage());
        }
    }

    // ---------------- Compartir, imprimir, CSV, borrar ----------------

    private String tienda() { return almacen.getText().toString().trim(); }

    private String textoLista() {
        StringBuilder s = new StringBuilder("🛒 ").append(titulo()).append('\n');
        if (!tienda().isEmpty()) s.append("🏪 Almacén: ").append(tienda()).append('\n');
        s.append('\n');
        long g = 0;
        for (Fila r : lista) {
            if (vacia(r)) continue;
            long t = total(r);
            g += t;
            s.append("• ").append(r.art.getText().toString().trim()).append(" — ")
             .append(Util.cant(Util.cantidad(r.cant.getText().toString()))).append(' ').append(uniTxt(r))
             .append(" × ").append(Util.pesos(Util.valor(r.valor.getText().toString())))
             .append(" = ").append(Util.pesos(t)).append('\n');
            if (!traeTxt(r).isEmpty()) s.append("   (").append(traeTxt(r)).append(")\n");
        }
        s.append("\nTOTAL: ").append(Util.pesos(g));
        return s.toString();
    }

    private void compartir() {
        guardar(false);
        enviar(textoLista());
    }

    private void enviar(String texto) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
        i.setPackage("com.whatsapp");
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            i.setPackage(null);
            startActivity(Intent.createChooser(i, "Compartir lista"));
        }
    }

    private void imprimir() {
        guardar(false);
        StringBuilder h = new StringBuilder("<html><head><meta charset='utf-8'><style>")
                .append("body{font-family:sans-serif;font-size:14px}table{border-collapse:collapse;width:100%}")
                .append("td,th{border:1px solid #888;padding:6px}th{background:#eee}.n{text-align:right}")
                .append("</style></head><body><h2>").append(Util.xml(titulo())).append("</h2>")
                .append(tienda().isEmpty() ? "" : "<p><b>Almacén: " + Util.xml(tienda()) + "</b></p>")
                .append("<table><tr><th>Artículo</th><th>Cant.</th><th>Unidad</th><th>Valor unidad</th><th>Total</th></tr>");
        long g = 0;
        for (Fila r : lista) {
            if (vacia(r)) continue;
            long t = total(r);
            g += t;
            h.append("<tr><td>").append(Util.xml(r.art.getText().toString()))
             .append(traeTxt(r).isEmpty() ? "" : "<br><small>" + Util.xml(traeTxt(r)) + "</small>").append("</td><td class='n'>")
             .append(Util.cant(Util.cantidad(r.cant.getText().toString()))).append("</td><td>").append(uniTxt(r))
             .append("</td><td class='n'>").append(Util.pesos(Util.valor(r.valor.getText().toString())))
             .append("</td><td class='n'>").append(Util.pesos(t)).append("</td></tr>");
        }
        h.append("<tr><th colspan='4' style='text-align:right'>TOTAL</th><th class='n'>")
         .append(Util.pesos(g)).append("</th></tr></table></body></html>");
        startActivity(new Intent(this, PrintActivity.class)
                .putExtra("html", h.toString())
                .putExtra("titulo", titulo()));
    }

    private static String csv(String s) {
        if (s.contains(";") || s.contains("\"")) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    private void exportar() {
        guardar(false);
        StringBuilder s = new StringBuilder("﻿" + (tienda().isEmpty() ? "" : "Almacén: " + csv(tienda()) + ";;;;\n") + titulo().replace(';', ' ') + ";;;;\n" + "Artículo;Cantidad;Unidad;Valor unidad;Total\n");
        long g = 0;
        for (Fila r : lista) {
            if (vacia(r)) continue;
            long t = total(r);
            g += t;
            s.append(csv(r.art.getText().toString().trim() + (traeTxt(r).isEmpty() ? "" : " (" + traeTxt(r) + ")"))).append(';')
             .append(Util.cant(Util.cantidad(r.cant.getText().toString()))).append(';')
             .append(uniTxt(r)).append(';')
             .append(Util.valor(r.valor.getText().toString())).append(';')
             .append(t).append('\n');
        }
        s.append("TOTAL;;;;").append(g).append('\n');
        String base = titulo().trim().replaceAll("[^\\p{L}\\p{N}]+", "_");
        if (base.isEmpty()) base = "Compras";
        try {
            aExcel(base + ".csv", s.toString());
        } catch (Exception e) {
            aviso("No se pudo guardar: " + e.getMessage());
        }
    }

    /** Guarda en Descargas/MiBarra/Compras y lo abre en nuestro ChpExcel. */
    private void aExcel(String archivo, String texto) throws Exception {
        android.net.Uri u = Util.guardarBytes(this, archivo, "text/csv", texto.getBytes(StandardCharsets.UTF_8));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, "text/csv").setPackage("com.chepe.chphoja")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            aviso("⬇ Quedó guardado en Descargas. Para abrirlo aquí mismo, instale ChpExcel desde ChpApps");
        }
    }

    // ---------------- v89: Mis gastos ----------------

    private List<GastosCompras.Compra> todas() {
        List<GastosCompras.Compra> r = new ArrayList<>();
        File[] fs = carpeta.listFiles();
        if (fs == null) return r;
        for (File f : fs) {
            if (!f.getName().endsWith(".txt")) continue;
            try {
                List<String> ls = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                if (ls.isEmpty()) continue;
                GastosCompras.Compra c = new GastosCompras.Compra();
                String[] cab = ls.get(0).split("\t", -1);
                c.cuando = cuando(f);
                c.almacen = cab.length > 1 ? cab[1] : "";
                c.comprado = cab.length > 2 && "C".equals(cab[2]);
                for (int i = 1; i < ls.size(); i++) {
                    String[] p = ls.get(i).split("\t", -1);
                    if (p.length < 4) continue;
                    double n = Util.cantidad(p[1]);
                    long v = Util.valor(p[3]), t = Math.round(n * v);
                    c.total += t;
                    String u = "k".equals(p[2]) ? "kilo" : "u".equals(p[2]) ? "unidad" : p[2];
                    c.filas.add(new String[]{p[0], (Util.cant(n) + " " + CompraVoz.plural(u, n)).trim(), String.valueOf(v), String.valueOf(t)});
                }
                if (!c.filas.isEmpty()) r.add(c);
            } catch (Exception ignored) {}
        }
        return r;
    }

    private void mostrarGastos(int tipo, int atras) { mostrarGastos(tipo, atras, false); }

    /** Pinta los gastos y devuelve la respuesta corta para Alex. */
    private String mostrarGastos(int tipo, int atras, boolean preguntaTienda) {
        actual = null;
        lista.clear();
        enGastos = true;
        gTipo = tipo;
        gAtras = Math.max(0, atras);
        long hoy = System.currentTimeMillis();
        List<GastosCompras.Compra> todas = todas();
        long[] p = GastosCompras.periodo(tipo, gAtras, hoy), q = GastosCompras.periodo(tipo, gAtras + 1, hoy);
        String nom = GastosCompras.nombre(tipo, p);
        List<GastosCompras.Compra> l = GastosCompras.dentro(todas, p, true), sin = GastosCompras.dentro(todas, p, false);
        long total = GastosCompras.suma(l), previo = GastosCompras.suma(GastosCompras.dentro(todas, q, true));
        List<GastosCompras.Tienda> ts = GastosCompras.tiendas(l);

        LinearLayout raiz = vertical();
        raiz.setPadding(dp(10), dp(6), dp(10), dp(6));
        LinearLayout arriba = horizontal();
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        Button volver = boton("← Mis listas", 0xFF546E7A);
        volver.setTextSize(14);
        volver.setPadding(dp(6), 0, dp(6), 0);
        volver.setOnClickListener(v -> mostrarListas());
        arriba.addView(volver, new LinearLayout.LayoutParams(dp(112), dp(40)));
        TextView ti = texto("  📊 Mis gastos", 20, true);
        arriba.addView(ti);
        raiz.addView(arriba);

        LinearLayout tipos = horizontal();
        String[] ns = {"Semana", "15 días", "Mes", "Año"};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            Button b = boton(ns[i], i == tipo ? 0xFF2E7D32 : 0xFFE3E8EC);
            b.setTextColor(i == tipo ? Color.WHITE : Color.BLACK);
            b.setTextSize(15);
            b.setPadding(0, 0, 0, 0);
            b.setOnClickListener(v -> mostrarGastos(k, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1);
            lp.setMargins(dp(2), dp(6), dp(2), dp(4));
            tipos.addView(b, lp);
        }
        raiz.addView(tipos);

        LinearLayout cuerpo = vertical();
        LinearLayout c1 = tarjeta(cuerpo);
        LinearLayout nav = horizontal();
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(flecha("◀", v -> mostrarGastos(gTipo, gAtras + 1)), new LinearLayout.LayoutParams(dp(48), dp(40)));
        TextView tn = texto(nom, 17, true);
        tn.setGravity(Gravity.CENTER);
        nav.addView(tn, peso(1));
        TextView der = flecha(gAtras > 0 ? "▶" : "", v -> { if (gAtras > 0) mostrarGastos(gTipo, gAtras - 1); });
        nav.addView(der, new LinearLayout.LayoutParams(dp(48), dp(40)));
        c1.addView(nav);
        TextView tt = texto(Util.pesos(total), 28, true);
        tt.setGravity(Gravity.CENTER);
        c1.addView(tt);
        String cmp = GastosCompras.compara(total, previo, GastosCompras.nombre(tipo, q), gAtras == 0);
        if (!cmp.isEmpty()) {
            TextView tc = texto(cmp + " (" + Util.pesos(previo) + ")", 15, true);
            tc.setGravity(Gravity.CENTER);
            tc.setTextColor(total <= previo ? 0xFF1B6B22 : 0xFFB71C1C);
            c1.addView(tc);
        }
        if (l.isEmpty()) {
            TextView v0 = texto("No hay compras marcadas «✔ Comprado» en estas fechas.", 15, false);
            v0.setGravity(Gravity.CENTER);
            c1.addView(v0);
        }
        if (!sin.isEmpty())
            c1.addView(texto("⚠ " + sin.size() + (sin.size() == 1 ? " lista sin marcar" : " listas sin marcar") + " «✔ Comprado» (" + Util.pesos(GastosCompras.suma(sin)) + "): no se sumó.", 14, false));

        if (!ts.isEmpty()) {
            LinearLayout c2 = tarjeta(cuerpo);
            c2.addView(texto("¿En qué almacén gastó más?", 16, true));
            int i = 0;
            for (GastosCompras.Tienda t : ts) {
                LinearLayout f = horizontal();
                f.addView(texto((++i) + ". " + t.nombre, 15, i == 1), peso(1));
                f.addView(texto(Util.pesos(t.total) + "  ·  " + t.pct + " %", 15, true));
                c2.addView(f);
                LinearLayout barra = horizontal();
                barra.setBackgroundColor(0xFFE3E8EC);
                View lleno = new View(this);
                lleno.setBackgroundColor(0xFF185FA5);
                barra.addView(lleno, new LinearLayout.LayoutParams(0, dp(9), Math.max(1, t.pct)));
                barra.addView(new View(this), new LinearLayout.LayoutParams(0, dp(9), Math.max(0, 100 - t.pct)));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(9));
                bp.bottomMargin = dp(7);
                c2.addView(barra, bp);
            }
        }

        LinearLayout c3 = tarjeta(cuerpo);
        renglon(c3, "Mes pasado", GastosCompras.suma(GastosCompras.dentro(todas, GastosCompras.periodo(GastosCompras.MES, 1, hoy), true)));
        renglon(c3, "Este mes", GastosCompras.suma(GastosCompras.dentro(todas, GastosCompras.periodo(GastosCompras.MES, 0, hoy), true)));
        renglon(c3, "Este año, hasta hoy", GastosCompras.suma(GastosCompras.dentro(todas, GastosCompras.periodo(GastosCompras.ANO, 0, hoy), true)));

        ScrollView sv = new ScrollView(this);
        sv.addView(cuerpo);
        raiz.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        lugarAlex = new FrameLayout(this);
        raiz.addView(lugarAlex);
        LinearLayout ac = horizontal();
        ac.addView(accion("📗", "ChpExcel", 0xFF00695C, v -> gastosExcel(nom, l, ts, total)), peso(1));
        ac.addView(accion("📤", "WhatsApp", 0xFF1B7E34, v -> enviar(gastosTexto(nom, ts, total, cmp))), peso(1));
        ac.addView(accion("🖨", "Imprimir", 0xFF6A1B9A, v -> gastosImprimir(nom, l, ts, total, cmp)), peso(1));
        raiz.addView(ac);
        setContentView(raiz);

        if (l.isEmpty()) return nom + ": no hay compras marcadas";
        if (preguntaTienda) return nom + ": donde más gastó fue en " + ts.get(0).nombre + ", " + Util.pesos(ts.get(0).total) + " (" + ts.get(0).pct + " %)";
        return nom + ": " + Util.pesos(total);
    }

    private LinearLayout tarjeta(LinearLayout donde) {
        LinearLayout c = vertical();
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFFFFF);
        g.setStroke(dp(1), 0xFFB0BEC5);
        g.setCornerRadius(dp(12));
        c.setBackground(g);
        c.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(6);
        donde.addView(c, p);
        return c;
    }

    private TextView flecha(String t, View.OnClickListener l) {
        TextView v = texto(t, 22, true);
        v.setGravity(Gravity.CENTER);
        v.setOnClickListener(l);
        return v;
    }

    private void renglon(LinearLayout c, String t, long v) {
        LinearLayout f = horizontal();
        f.setPadding(0, dp(3), 0, dp(3));
        f.addView(texto(t, 16, false), peso(1));
        f.addView(texto(Util.pesos(v), 16, true));
        c.addView(f);
    }

    private String gastosTexto(String nom, List<GastosCompras.Tienda> ts, long total, String cmp) {
        StringBuilder s = new StringBuilder("📊 Mis gastos: ").append(nom).append("\nHecho ").append(fechaHora(System.currentTimeMillis())).append("\n\n");
        for (GastosCompras.Tienda t : ts) s.append("• ").append(t.nombre).append(" — ").append(Util.pesos(t.total)).append(" (").append(t.pct).append(" %)\n");
        s.append("\nTOTAL: ").append(Util.pesos(total));
        if (!cmp.isEmpty()) s.append('\n').append(cmp);
        return s.toString();
    }

    private void gastosExcel(String nom, List<GastosCompras.Compra> l, List<GastosCompras.Tienda> ts, long total) {
        if (l.isEmpty()) { aviso("No hay compras marcadas «✔ Comprado» en estas fechas"); return; }
        StringBuilder s = new StringBuilder("\uFEFFFecha;Almacén;Artículo;Cantidad;Valor;Total\n");
        for (GastosCompras.Compra c : l) for (String[] f : c.filas)
            s.append(fechaHora(c.cuando)).append(';').append(csv(c.almacen)).append(';').append(csv(f[0])).append(';').append(csv(f[1])).append(';').append(f[2]).append(';').append(f[3]).append('\n');
        s.append("TOTAL;;;;;").append(total).append("\n;;;;;\nAlmacén;Gastado;Porcentaje;;;\n");
        for (GastosCompras.Tienda t : ts) s.append(csv(t.nombre)).append(';').append(t.total).append(';').append(t.pct).append(" %;;;\n");
        try {
            aExcel("Gastos_" + nom.replace(' ', '_') + ".csv", s.toString());
        } catch (Exception e) {
            aviso("No se pudo guardar: " + e.getMessage());
        }
    }

    private void gastosImprimir(String nom, List<GastosCompras.Compra> l, List<GastosCompras.Tienda> ts, long total, String cmp) {
        StringBuilder h = new StringBuilder("<html><head><meta charset='utf-8'><style>body{font-family:sans-serif;font-size:14px;color:#000}table{border-collapse:collapse;width:100%;margin-bottom:14px}td,th{border:1px solid #000;padding:5px}.n{text-align:right}</style></head><body><h2>Mis gastos: ")
                .append(Util.xml(nom)).append("</h2><table><tr><th>Almacén</th><th>Gastado</th><th>%</th></tr>");
        for (GastosCompras.Tienda t : ts) h.append("<tr><td>").append(Util.xml(t.nombre)).append("</td><td class='n'>").append(Util.pesos(t.total)).append("</td><td class='n'>").append(t.pct).append(" %</td></tr>");
        h.append("<tr><th>TOTAL</th><th class='n'>").append(Util.pesos(total)).append("</th><th></th></tr></table><p>").append(Util.xml(cmp))
         .append("</p><table><tr><th>Fecha</th><th>Almacén</th><th>Compra</th></tr>");
        for (GastosCompras.Compra c : l) h.append("<tr><td>").append(fechaHora(c.cuando)).append("</td><td>").append(Util.xml(c.almacen)).append("</td><td class='n'>").append(Util.pesos(c.total)).append("</td></tr>");
        h.append("</table></body></html>");
        startActivity(new Intent(this, PrintActivity.class).putExtra("html", h.toString()).putExtra("titulo", "Mis gastos " + nom));
    }

    private void borrar() {
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar esta lista?")
                .setMessage("Se borra de la aplicación. Los archivos que ya guardó en Descargas no se tocan.")
                .setPositiveButton("Sí, borrar", (d, w) -> {
                    if (actual != null) actual.delete();
                    actual = null;
                    nombre = null;
                    mostrarListas();
                })
                .setNegativeButton("No", null)
                .show();
    }

    // ---------------- Ayudas de diseño ----------------

    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private int dp(float v) { return Util.dp(this, v); }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams ancho(int altoDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(altoDp));
        p.topMargin = dp(8);
        return p;
    }

    private LinearLayout.LayoutParams peso(float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        p.setMargins(dp(2), dp(2), dp(2), dp(2));
        return p;
    }

    private TextView titulo(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(22);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private Button boton(String t, int color) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(10));
        b.setBackground(g);
        return b;
    }

    /** Botón delgado: ícono arriba y nombre debajo, todos iguales. */
    private Button accion(String icono, String t, int color, View.OnClickListener l) {
        android.text.SpannableString s = new android.text.SpannableString(icono + "\n" + t);
        s.setSpan(new android.text.style.RelativeSizeSpan(1.35f), 0, icono.length(), 0);
        Button b = boton("", color);
        b.setText(s);
        b.setTextSize(12);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, dp(4), 0, dp(4));
        b.setOnClickListener(l);
        return b;
    }

    private TextView chip(String t, View.OnClickListener l) {
        TextView v = texto(t, 13, true);
        v.setSingleLine(true);
        v.setPadding(dp(8), dp(7), dp(8), dp(7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFE8F5E9);
        g.setStroke(dp(1), 0xFF2E7D32);
        g.setCornerRadius(dp(16));
        v.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(1), dp(2), dp(3), dp(2));
        v.setLayoutParams(p);
        v.setOnClickListener(l);
        return v;
    }

    private TextView texto(String t, int sp, boolean negrilla) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(Color.BLACK);
        if (negrilla) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private EditText campo(String pista, String texto, int tipo) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setText(texto);
        e.setInputType(tipo);
        e.setTextSize(16);
        e.setTextColor(Color.BLACK);
        e.setSingleLine(true);
        return e;
    }
}
