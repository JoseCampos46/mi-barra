package co.jose.mibarra;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Versión 64: ChpCorreo. Sus 13 cuentas (Hotmail y Gmail) en 4 grupos: Principal, Proyectos, Personales y Familia.
 * Un toque abre la cuenta DENTRO de la app (ventana de Chrome por dentro): usa la misma huella y sesión de Chrome,
 * en versión de celular. ✉ escribe desde esa cuenta. "Todo lo nuevo" abre Gmail con todas las bandejas.
 * La app no lee los correos ni guarda claves: la huella y las claves las guarda Google/Microsoft.
 */
public class CorreosActivity extends Base {

    private static final int REQ_ADJ = 61;
    private static final int ROJO_G = 0xFFE24B4A, AZUL_H = 0xFF185FA5;
    private static final String[] GRUPOS = {"Principal", "Proyectos", "Personales", "Familia"};
    private static final int[] COLOR_G = {0xFF185FA5, 0xFFBA7517, 0xFF3B6D11, 0xFFA32D2D};
    private static final int[] FONDO_G = {0xFFE6F1FB, 0xFFFAEEDA, 0xFFEAF3DE, 0xFFFCEBEB};

    /** Las cuentas de Jose (10 dic 2026). Se agregan solas la primera vez, sin borrar las que ya tenía. */
    private static final String[][] INICIALES = {
            {"Trabajo", "jwcamposs@hotmail.com", "Principal"},
            {"Willy Nike", "willynike@hotmail.com", "Principal"},
            {"Chepe Gallego", "chepegallego46@gmail.com", "Proyectos"},
            {"Recetas", "recetasjose64@gmail.com", "Proyectos"},
            {"Medicina", "medicinajose46@gmail.com", "Proyectos"},
            {"Excel", "excelljose46@gmail.com", "Proyectos"},
            {"Surychata (Drive pagado)", "surychata98@gmail.com", "Personales"},
            {"W1ll14m C4mp05", "w1ll14mc4mp05@gmail.com", "Personales"},
            {"Joselito Sedano", "joselitosedano95@gmail.com", "Personales"},
            {"jose campos", "jwcs7164@gmail.com", "Personales"},
            {"Jose Campos", "josewcamposs@gmail.com", "Personales"},
            {"jose william campos sedano", "j0s3c4mp05@gmail.com", "Personales"},
            {"María Doly", "mdolygranados@gmail.com", "Familia"},
    };

    private SharedPreferences prefs;
    private final List<String[]> cuentas = new ArrayList<>(); // {nombre, correo, grupo}
    private LinearLayout lista, panel;
    private EditText buscar;
    private TextView titulo;
    // escribir
    private String[] desde;
    private AutoCompleteTextView para;
    private EditText asunto, mensaje;
    private final List<Uri> adjuntos = new ArrayList<>();
    private TextView adjTxt;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("ChpCorreo v" + Util.version(this));
        prefs = getSharedPreferences("barra", MODE_PRIVATE);
        cargar();
        LinearLayout l = vertical();
        l.setPadding(dp(10), dp(8), dp(10), dp(24));

        LinearLayout top = horizontal();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(herramienta("☰", 0xFF444441, Color.WHITE, true, v -> menu()), new LinearLayout.LayoutParams(dp(56), -2));
        titulo = titulo("📧 ChpCorreo");
        titulo.setPadding(dp(8), 0, 0, 0);
        top.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView ver = new TextView(this);
        ver.setText("v" + Util.version(this));
        ver.setTextSize(15);
        ver.setTypeface(Typeface.DEFAULT_BOLD);
        ver.setTextColor(0xFF185FA5);
        ver.setPadding(dp(6), 0, dp(6), 0);
        top.addView(ver);
        top.addView(herramienta("➕", 0xFF0F6E56, Color.WHITE, true, v -> editar(-1)), new LinearLayout.LayoutParams(dp(56), -2));
        l.addView(top);

        TextView todo = new TextView(this);
        todo.setText("📥  Todo lo nuevo (todas las cuentas)");
        todo.setTextSize(17);
        todo.setTypeface(Typeface.DEFAULT_BOLD);
        todo.setTextColor(0xFF0C447C);
        todo.setPadding(dp(14), dp(12), dp(14), dp(12));
        todo.setBackground(Comun.fondo(this, 0xFFE6F1FB, 12));
        todo.setOnClickListener(v -> todoLoNuevo());
        LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(-1, -2);
        lt.topMargin = dp(8);
        l.addView(todo, lt);

        buscar = new EditText(this);
        buscar.setHint("🔍 Buscar cuenta (ej. recetas, Doly)");
        buscar.setSingleLine(true);
        buscar.setTextSize(16);
        buscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void afterTextChanged(Editable e) { pintar(); }
        });
        l.addView(buscar);

        lista = vertical();
        l.addView(lista);
        panel = vertical();
        l.addView(panel);

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
        pintar();
    }

    // ---------------- guardar cuentas

    private static boolean esGmail(String correo) {
        String c = correo.toLowerCase(Locale.ROOT);
        return c.endsWith("@gmail.com") || c.endsWith("@googlemail.com");
    }

    private static boolean esMicrosoft(String correo) {
        String c = correo.toLowerCase(Locale.ROOT);
        return c.contains("@hotmail.") || c.contains("@outlook.") || c.contains("@live.") || c.contains("@msn.");
    }

    private static int grupo(String g) {
        for (int i = 0; i < GRUPOS.length; i++) if (GRUPOS[i].equalsIgnoreCase(g)) return i;
        return 2;
    }

    private void cargar() {
        cuentas.clear();
        for (String x : prefs.getString("correos", "").split("\n")) {
            String[] p = x.split("\t");
            if (p.length >= 2 && p[1].contains("@")) {
                String g = p.length >= 3 ? p[2] : (esMicrosoft(p[1]) ? "Principal" : "Personales");
                cuentas.add(new String[]{p[0], p[1].trim(), GRUPOS[grupo(g)]});
            }
        }
        if (!prefs.getBoolean("correos64", false)) {
            for (String[] ini : INICIALES) {
                boolean esta = false;
                for (String[] c : cuentas) {
                    if (c[1].equalsIgnoreCase(ini[1])) { esta = true; c[2] = ini[2]; break; }
                }
                if (!esta) cuentas.add(ini.clone());
            }
            guardar();
            prefs.edit().putBoolean("correos64", true).apply();
        }
    }

    private void guardar() {
        StringBuilder sb = new StringBuilder();
        for (String[] c : cuentas)
            sb.append(c[0].replace("\t", " ")).append('\t').append(c[1].trim()).append('\t').append(c[2]).append('\n');
        prefs.edit().putString("correos", sb.toString()).apply();
    }

    // ---------------- lista por grupos

    private void pintar() {
        lista.removeAllViews();
        titulo.setText("📧 ChpCorreo · " + cuentas.size());
        String q = buscar.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (int gi = 0; gi < GRUPOS.length; gi++) {
            boolean cabecera = false;
            for (int i = 0; i < cuentas.size(); i++) {
                final int k = i;
                final String[] c = cuentas.get(i);
                if (grupo(c[2]) != gi) continue;
                if (!q.isEmpty() && !(c[0] + " " + c[1]).toLowerCase(Locale.ROOT).contains(q)) continue;
                if (!cabecera) {
                    TextView h = new TextView(this);
                    h.setText(GRUPOS[gi] + (gi == 0 ? " · Hotmail (entra con huella)" : ""));
                    h.setTextSize(14);
                    h.setTypeface(Typeface.DEFAULT_BOLD);
                    h.setTextColor(COLOR_G[gi]);
                    h.setPadding(0, dp(12), 0, dp(2));
                    lista.addView(h);
                    cabecera = true;
                }
                LinearLayout fila = horizontal();
                fila.setGravity(Gravity.CENTER_VERTICAL);
                fila.setPadding(0, dp(5), 0, dp(5));
                TextView letra = new TextView(this);
                letra.setText(c[0].isEmpty() ? "?" : c[0].substring(0, 1).toUpperCase(Locale.ROOT));
                letra.setTextSize(17);
                letra.setTypeface(Typeface.DEFAULT_BOLD);
                letra.setGravity(Gravity.CENTER);
                letra.setTextColor(COLOR_G[gi]);
                letra.setBackground(Comun.fondo(this, FONDO_G[gi], 100));
                fila.addView(letra, new LinearLayout.LayoutParams(dp(40), dp(40)));
                TextView t = new TextView(this);
                t.setText(c[0] + "\n" + c[1]);
                t.setTextSize(15);
                t.setTextColor(Color.BLACK);
                t.setPadding(dp(10), 0, dp(4), 0);
                fila.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
                fila.addView(chico("✉", 0xFFEAF3DE, v -> escribirDesde(c)));
                fila.setOnClickListener(v -> abrirDentro(c[1]));
                fila.setOnLongClickListener(v -> { editar(k); return true; });
                lista.addView(fila);
                View linea = new View(this);
                linea.setBackgroundColor(0xFFE0E0E0);
                lista.addView(linea, new LinearLayout.LayoutParams(-1, 1));
            }
        }
        TextView nota = new TextView(this);
        nota.setText("Toque una cuenta para abrirla aquí mismo. ✉ escribe desde esa cuenta. Deje el dedo sobre una cuenta para cambiarle el nombre, el grupo o borrarla.");
        nota.setTextSize(13);
        nota.setTextColor(0xFF444441);
        nota.setPadding(0, dp(8), 0, dp(6));
        lista.addView(nota);
    }

    private TextView chico(String s, int fondo, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(22);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Comun.fondo(this, fondo, 10));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(50), dp(50));
        lp.setMarginStart(dp(4));
        t.setLayoutParams(lp);
        return t;
    }

    private void editar(final int i) {
        LinearLayout f = vertical();
        f.setPadding(dp(16), dp(8), dp(16), 0);
        final EditText nom = new EditText(this);
        nom.setHint("Nombre fácil (Trabajo, Recetas, Doly…)");
        final EditText cor = new EditText(this);
        cor.setHint("correo@gmail.com");
        cor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final RadioGroup rg = new RadioGroup(this);
        for (int g = 0; g < GRUPOS.length; g++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(GRUPOS[g]);
            rb.setId(1000 + g);
            rg.addView(rb);
        }
        int actual = i >= 0 ? grupo(cuentas.get(i)[2]) : 2;
        rg.check(1000 + actual);
        if (i >= 0) { nom.setText(cuentas.get(i)[0]); cor.setText(cuentas.get(i)[1]); }
        f.addView(nom);
        f.addView(cor);
        f.addView(rg);
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle(i >= 0 ? "Cambiar cuenta" : "➕ Agregar cuenta").setView(f)
                .setPositiveButton("Guardar", (x, w) -> {
                    String n = nom.getText().toString().trim(), c = cor.getText().toString().trim();
                    if (!c.contains("@")) { aviso("Escriba el correo completo, con @"); return; }
                    if (n.isEmpty()) n = c.substring(0, c.indexOf('@'));
                    int gsel = rg.getCheckedRadioButtonId() - 1000;
                    if (gsel < 0 || gsel >= GRUPOS.length) gsel = 2;
                    String[] nueva = {n, c, GRUPOS[gsel]};
                    if (i >= 0) cuentas.set(i, nueva); else cuentas.add(nueva);
                    guardar();
                    pintar();
                })
                .setNegativeButton("Cancelar", null);
        if (i >= 0) d.setNeutralButton("🗑 Borrar", (x, w) -> { cuentas.remove(i); guardar(); pintar(); });
        d.show();
    }

    // ---------------- menú ☰

    private void menu() {
        String[] op = {"➕ Agregar cuenta", "🖨 Cómo imprimir un correo", "🌐 Abrir una cuenta en Chrome normal", "❓ Ayuda"};
        new AlertDialog.Builder(this).setTitle("☰ ChpCorreo v" + Util.version(this)).setItems(op, (x, w) -> {
            if (w == 0) editar(-1);
            else if (w == 1) ayuda("🖨 Imprimir un correo",
                    "1. Toque la cuenta y abra el correo.\n2. Toque los tres puntos ⋮ de arriba a la derecha.\n3. Toque \"Compartir\".\n4. Escoja \"Imprimir\".\n5. Escoja su impresora y tamaño Carta.");
            else if (w == 2) escogerCuenta();
            else ayuda("❓ Ayuda de ChpCorreo",
                    "• Toque una cuenta: se abre aquí mismo, en versión de celular.\n"
                            + "• Hotmail entra con su huella, igual que en Chrome.\n"
                            + "• Gmail entra solo, porque sus cuentas ya están en el celular.\n"
                            + "• Para volver a la lista: toque la X de arriba a la izquierda de la ventana del correo.\n"
                            + "• ✉ escribe un correo desde esa cuenta.\n"
                            + "• Todo lo nuevo: abre Gmail; toque ☰ allá y escoja \"Todas las bandejas de entrada\".\n"
                            + "• Si un correo sale diminuto: en Chrome toque ⋮ y quite el chulo de \"Sitio de escritorio\".\n"
                            + "• Deje el dedo sobre una cuenta para cambiarle nombre o grupo.");
        }).show();
    }

    private void ayuda(String t, String m) {
        new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("Entendido", null).show();
    }

    private void escogerCuenta() {
        String[] nombres = new String[cuentas.size()];
        for (int i = 0; i < cuentas.size(); i++) nombres[i] = cuentas.get(i)[0] + " · " + cuentas.get(i)[1];
        new AlertDialog.Builder(this).setTitle("Abrir en Chrome normal").setItems(nombres, (x, w) -> web(url(cuentas.get(w)[1]), false)).show();
    }

    // ---------------- abrir

    private boolean instalada(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    private static String url(String correo) {
        String e = Uri.encode(correo);
        return esGmail(correo) || !esMicrosoft(correo)
                ? "https://mail.google.com/mail/?authuser=" + e
                : "https://outlook.live.com/mail/0/?login_hint=" + e;
    }

    private void abrirDentro(String correo) {
        web(url(correo), true);
    }

    private void todoLoNuevo() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.google.android.gm");
        if (i == null) { web("https://mail.google.com/mail/", true); return; }
        aviso("En Gmail toque ☰ y escoja \"Todas las bandejas de entrada\"");
        startActivity(i);
    }

    /** dentro = ventana de Chrome dentro de ChpCorreo (Custom Tab): misma huella y sesión que Chrome. */
    private void web(String url, boolean dentro) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (instalada("com.android.chrome")) i.setPackage("com.android.chrome");
        if (dentro) {
            Bundle extras = new Bundle();
            extras.putBinder("android.support.customtabs.extra.SESSION", null);
            i.putExtras(extras);
            i.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF185FA5);
            i.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
            i.putExtra("android.support.customtabs.extra.SHARE_STATE", 1);
        }
        try { startActivity(i); } catch (Exception ex) {
            i.setPackage(null);
            try { startActivity(i); } catch (Exception ignored) { aviso("No hay navegador para abrir el correo"); }
        }
    }

    private void web(String url) { web(url, true); }

    // ---------------- escribir

    private void escribirDesde(String[] c) {
        desde = c;
        adjuntos.clear();
        panel.removeAllViews();
        LinearLayout p = vertical();
        p.setPadding(dp(10), dp(10), dp(10), dp(10));
        p.setBackground(Comun.fondo(this, 0xFFEAF3DE, 12));
        TextView t = new TextView(this);
        t.setText("✉ Escribir desde: " + c[0] + "\n" + c[1]);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF27500A);
        p.addView(t);
        para = new AutoCompleteTextView(this);
        para.setHint("Para: correo de la persona");
        para.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        para.setThreshold(1);
        para.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, recientes()));
        p.addView(para);
        asunto = new EditText(this);
        asunto.setHint("Asunto");
        p.addView(asunto);
        mensaje = new EditText(this);
        mensaje.setHint("🎤 Dicte o escriba el mensaje…");
        mensaje.setMinLines(5);
        mensaje.setGravity(Gravity.TOP);
        p.addView(mensaje);
        adjTxt = new TextView(this);
        adjTxt.setTextSize(13);
        adjTxt.setTextColor(0xFF27500A);
        p.addView(adjTxt);
        LinearLayout f = horizontal();
        f.addView(herramienta("📎 Adjuntar", 0xFFFFFFFF, 0xFF27500A, true, v -> adjuntar()), peso(1));
        f.addView(herramienta("Enviar ➜", 0xFF0F6E56, Color.WHITE, true, v -> enviar()), peso(1));
        p.addView(f);
        f.addView(herramienta("✕", 0xFF888780, Color.WHITE, true, v -> panel.removeAllViews()), peso(0.5f));
        panel.addView(p);
        pintarAdj();
        para.requestFocus();
        panel.post(() -> { View sv = (View) panel.getParent().getParent(); if (sv instanceof ScrollView) ((ScrollView) sv).smoothScrollTo(0, panel.getTop()); });
    }

    private List<String> recientes() {
        List<String> r = new ArrayList<>();
        for (String x : prefs.getString("correosPara", "").split("\n")) if (x.contains("@")) r.add(x);
        return r;
    }

    private void recordar(String correo) {
        List<String> r = recientes();
        for (String x : correo.split("[,;\\s]+")) {
            if (!x.contains("@")) continue;
            r.remove(x);
            r.add(0, x);
        }
        while (r.size() > 200) r.remove(r.size() - 1);
        prefs.edit().putString("correosPara", String.join("\n", r)).apply();
    }

    private void adjuntar() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_ADJ); } catch (Exception e) { aviso("No pude abrir sus archivos"); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ADJ || res != RESULT_OK || data == null) return;
        if (data.getClipData() != null) {
            ClipData cd = data.getClipData();
            for (int i = 0; i < cd.getItemCount(); i++) adjuntos.add(cd.getItemAt(i).getUri());
        } else if (data.getData() != null) adjuntos.add(data.getData());
        pintarAdj();
    }

    private void pintarAdj() {
        if (adjTxt == null) return;
        adjTxt.setText(adjuntos.isEmpty() ? "" : "📎 " + adjuntos.size() + (adjuntos.size() == 1 ? " archivo adjunto" : " archivos adjuntos"));
    }

    private void enviar() {
        if (desde == null) return;
        String to = para.getText().toString().trim();
        String su = asunto.getText().toString();
        String body = mensaje.getText().toString();
        if (!to.contains("@")) { aviso("Falta el correo de la persona"); return; }
        recordar(to);
        if (!adjuntos.isEmpty()) {
            // con adjuntos va por la app (Chrome no deja adjuntar desde un enlace)
            Intent i = new Intent(adjuntos.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_EMAIL, to.split("[,;\\s]+"));
            i.putExtra(Intent.EXTRA_SUBJECT, su);
            i.putExtra(Intent.EXTRA_TEXT, body);
            if (adjuntos.size() == 1) i.putExtra(Intent.EXTRA_STREAM, adjuntos.get(0));
            else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(adjuntos));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String pkg = esGmail(desde[1]) ? "com.google.android.gm" : "com.microsoft.office.outlook";
            if (instalada(pkg)) i.setPackage(pkg);
            aviso("Revise arriba que diga De: " + desde[1] + " y toque enviar");
            try { startActivity(i); } catch (Exception e) {
                i.setPackage(null);
                try { startActivity(Intent.createChooser(i, "Enviar con")); } catch (Exception ignored) {}
            }
            return;
        }
        // sin adjuntos: se abre ya escrito en esa cuenta exacta
        String url;
        if (esGmail(desde[1]) || !esMicrosoft(desde[1]))
            url = "https://mail.google.com/mail/?authuser=" + Uri.encode(desde[1]) + "&view=cm&fs=1&to=" + Uri.encode(to)
                    + "&su=" + Uri.encode(su) + "&body=" + Uri.encode(body);
        else
            url = "https://outlook.live.com/mail/deeplink/compose?login_hint=" + Uri.encode(desde[1]) + "&to=" + Uri.encode(to)
                    + "&subject=" + Uri.encode(su) + "&body=" + Uri.encode(body);
        aviso("Se abre listo para enviar desde " + desde[1]);
        web(url);
    }
}
