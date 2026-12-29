package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.CRC32;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Completo;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.Escritor;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.VistaCapas;
import co.jose.chpdxf.VistaMontaje;

/** v9.9 · Abre un DXF tocándolo en el gestor de archivos: perfil suelto (para extruir) o montaje (colores, medidas, enviar). */
public class VisorDxf extends Activity {
    private static final int AZUL = 0xFF0D47A1, VERDE = 0xFF2E7D32;
    private float d;
    private LinearLayout raiz, medio, pie;
    private TextView sub, dato;
    private VistaMontaje v;
    private Montaje m;
    static Completo ultimo;   // v10.2: el último plano abierto, para verlo tal cual desde el Plano
    private VistaCapas vc; private Completo co; private boolean enPiezas;   // v10.1: el plano tal cual, con sus capas
    private String titulo = "", llave = "";
    private SharedPreferences pr, colores;

    // ---------------- pantalla ----------------

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); d = getResources().getDisplayMetrics().density; pr = getSharedPreferences("visordxf", MODE_PRIVATE); colores = getSharedPreferences("visordxf_colores", MODE_PRIVATE); getWindow().setStatusBarColor(AZUL);
        raiz = new LinearLayout(this); raiz.setOrientation(LinearLayout.VERTICAL); raiz.setBackgroundColor(Color.WHITE); setContentView(raiz);
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setBackgroundColor(AZUL); raiz.addView(h, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView me = t("☰", 24, Color.WHITE, true); me.setGravity(Gravity.CENTER); me.setContentDescription("Menú"); me.setOnClickListener(this::menu); h.addView(me, new LinearLayout.LayoutParams(dp(54), -1));
        LinearLayout ce = new LinearLayout(this); ce.setGravity(Gravity.CENTER); h.addView(ce, new LinearLayout.LayoutParams(0, -1, 1)); ce.addView(t("ChpWork", 20, Color.WHITE, true));
        TextView ve = t(NucleoActivity.VERSION, 14, Color.BLACK, true); ve.setPadding(dp(7), dp(1), dp(7), dp(1)); ve.setBackground(caja(Color.WHITE, 0, 6)); LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-2, -2); lv.leftMargin = dp(8); ce.addView(ve, lv);
        TextView x = t("✕", 22, Color.WHITE, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Cerrar"); x.setOnClickListener(q -> finish()); h.addView(x, new LinearLayout.LayoutParams(dp(54), -1));
        sub = t("Abriendo…", 16, Color.BLACK, true); sub.setPadding(dp(14), dp(9), dp(14), dp(9)); raiz.addView(sub); raiz.addView(linea());
        medio = new LinearLayout(this); medio.setOrientation(LinearLayout.VERTICAL); raiz.addView(medio, new LinearLayout.LayoutParams(-1, 0, 1));
        dato = t("", 15, Color.BLACK, true); dato.setPadding(dp(14), dp(7), dp(14), dp(7)); dato.setVisibility(View.GONE); raiz.addView(dato);
        raiz.addView(linea()); pie = new LinearLayout(this); raiz.addView(pie, new LinearLayout.LayoutParams(-1, dp(62)));
        recibir(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); recibir(i); }

    @SuppressWarnings("deprecation")
    private void recibir(Intent i) {
        if (i != null && i.getBooleanExtra("ver", false) && ultimo != null) { mostrar(ultimo); return; }
        Uri u = i == null ? null : Intent.ACTION_SEND.equals(i.getAction()) ? (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM) : i.getData();
        if (u != null) abrir(u); else buscar();
    }

    private void buscar() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/MiBarra/ChpDwgDxf"));
        try { startActivityForResult(i, 7); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); finish(); }
    }

    @Override protected void onActivityResult(int q, int r, Intent i) { super.onActivityResult(q, r, i); if (q != 7) return; if (r == RESULT_OK && i != null && i.getData() != null) abrir(i.getData()); else if (m == null) finish(); }

    // ---------------- abrir ----------------

    private void abrir(Uri u) {
        sub.setText("Abriendo…"); String n = null;
        try { if (ContentResolver.SCHEME_FILE.equals(u.getScheme())) n = new File(u.getPath()).getName(); else try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst()) n = c.getString(0); } } catch (Exception ignored) { }
        final String nom = n == null ? "Plano" : n.replaceAll("\\.[A-Za-z0-9]{1,4}$", "");
        new Thread(() -> {
            try {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); try (InputStream in = getContentResolver().openInputStream(u)) { byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) { o.write(b, 0, k); if (o.size() > 60 << 20) throw new Exception("ese plano es muy grande"); } }
                byte[] b = o.toByteArray(); String ini = new String(b, 0, Math.min(b.length, 4096), StandardCharsets.ISO_8859_1);
                if (ini.startsWith("AC10") || ini.startsWith("AC1.")) { runOnUiThread(() -> esDwg(u)); return; }
                if (ini.startsWith("AutoCAD Binary")) throw new Exception("ese DXF es binario: guárdelo como DXF de texto");
                int p = ini.indexOf("AC10"); Charset cs = p >= 0 && p + 6 <= ini.length() && ini.substring(p, p + 6).compareTo("AC1021") < 0 && !ini.contains("ChpDwgDxf") ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8;
                String todo = new String(b, cs); Plan2 pl = PlanoDxf.leer(todo); if (pl != null) { if (pl.nombre.isEmpty()) pl.nombre = nom; runOnUiThread(() -> { if (isFinishing()) return; PlanoActivity.pendiente = pl; startActivity(new Intent(this, PlanoActivity.class)); if (m == null) finish(); else sub.setText(titulo); }); return; }
                Completo t = Completo.leer(new BufferedReader(new InputStreamReader(new ByteArrayInputStream(b), cs)), nom); Montaje x = t.marcado ? null : t.piezas(); if ((x == null || !t.propio && !Completo.esMatriz(x)) && !t.modelo.isEmpty()) {   // v10.2: el plano entra de una al AutoCAD clásico, para corregirlo
                    Plan2 q = Plan2.de(t); ultimo = t; if (q.vacio()) { runOnUiThread(() -> mostrar(t)); return; } runOnUiThread(() -> { if (isFinishing()) return; PlanoActivity.pendiente = q; PlanoActivity.avisoPendiente = t.faltan.isEmpty() ? null : "No se pudo traer: " + String.join(", ", t.faltan); startActivity(new Intent(this, PlanoActivity.class)); if (m == null) finish(); else sub.setText(titulo); }); return; } if (x.piezas.isEmpty()) throw new Exception("no trae ninguna figura cerrada");
                CRC32 z = new CRC32(); z.update(b); runOnUiThread(() -> { co = null; vc = null; enPiezas = false; mostrar(x, z.getValue() + "_" + b.length); });
            } catch (Throwable e) { String s = e instanceof OutOfMemoryError ? "es demasiado pesado para el celular" : "no es DXF".equals(e.getMessage()) || "sin dibujo".equals(e.getMessage()) ? "ese archivo no es un plano DXF" : String.valueOf(e.getMessage());
                runOnUiThread(() -> { if (isFinishing()) return; new AlertDialog.Builder(this).setTitle(nom).setMessage("No se pudo abrir: " + s).setPositiveButton("Entendido", (a, q) -> { if (m == null) finish(); else sub.setText(titulo); }).setOnCancelListener(a -> { if (m == null) finish(); }).show(); }); }
        }).start();
    }

    private void esDwg(Uri u) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this).setTitle("Ese archivo es DWG").setMessage("ChpDwg→Dxf lo convierte sin internet y después ChpWork lo abre.")
                .setPositiveButton("Convertirlo", (a, b) -> { try { startActivity(new Intent(Intent.ACTION_VIEW).setPackage("co.jose.chpdwgdxf").setDataAndType(u, "application/octet-stream").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (Exception e) { aviso("Instale ChpDwg→Dxf desde ChpApps"); } finish(); })
                .setNegativeButton("Cancelar", (a, b) -> { if (m == null) finish(); }).setCancelable(false).show();
    }

    /** v10.1 · El plano con detalles, tal cual: sus capas se prenden y se apagan. */
    private void mostrar(Completo t) {
        if (isFinishing()) return; co = t; enPiezas = false; m = new Montaje(); m.nombre = t.nombre; v = null; medio.removeAllViews(); pie.removeAllViews(); dato.setVisibility(View.GONE); int n = 0; for (Completo.Capa q : t.capas) if (q.cuantos > 0) n++; String tit = titulo = t.nombre + " · plano, " + n + (n == 1 ? " capa" : " capas"); sub.setText(tit);
        if (vc == null || vc.c != t) vc = new VistaCapas(this, t); VistaCapas w = vc; w.fondo(fondo()); medio.addView(w, new LinearLayout.LayoutParams(-1, 0, 1)); w.oyente = s -> sub.setText(s == null ? tit : s);
        abajo("🔍", "Zoom", w::zoom); abajo("⛶", "Todo", () -> { String q = w.cambiar(); if (q != null) aviso(q); }); abajo("☰", "Capas", () -> w.capas(this)); if (w.dib.hayHoja()) abajo("📄", "Hoja", () -> { w.hoja = !w.hoja; w.todo(); aviso(w.hoja ? "La hoja para imprimir" : "El dibujo"); });
        abajo("🧩", "Piezas", () -> { aviso("Separando las piezas…"); new Thread(() -> { Montaje x = null; try { x = t.piezas(); } catch (Throwable ignored) { } Montaje y = x; runOnUiThread(() -> { if (isFinishing() || co != t) return; if (y == null || y.piezas.isEmpty()) { aviso("Este plano no trae figuras cerradas"); return; } enPiezas = true; mostrar(y, "plano_" + t.nombre + "_" + y.piezas.size()); }); }).start(); });
        abajo("📤", "Enviar", () -> new EnvioDxf(this, pr).abrir(w.dib, w.hoja)); if (!t.faltan.isEmpty()) aviso("No se pintan: " + String.join(", ", t.faltan));
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (enPiezas && co != null) mostrar(co); else super.onBackPressed(); }

    private void mostrar(Montaje x, String k) {
        if (isFinishing()) return; m = x; llave = k; medio.removeAllViews(); pie.removeAllViews(); dato.setVisibility(View.GONE); double[] c = m.caja();
        titulo = m.nombre + (m.solo() ? " · " + Montaje.num(c[2] - c[0]) + " × " + Montaje.num(c[3] - c[1]) + " mm" : " · montaje"); sub.setText(titulo);
        try { JSONArray a = new JSONArray(colores.getString(llave, "[]")); if (a.length() == m.piezas.size()) for (int i = 0; i < a.length(); i++) { int q = a.getInt(i); m.piezas.get(i).color = q & 7; m.piezas.get(i).solido = (q & 8) != 0; } } catch (Exception ignored) { }
        v = new VistaMontaje(this); v.segundos = pr.getInt("seg", 5); v.dib.conFondo = pr.getBoolean("fondo", false); v.poner(m); v.fondo(fondo()); medio.addView(v, new LinearLayout.LayoutParams(-1, 0, 1));
        v.oyente = p -> { sub.setText(p == null ? titulo : p.b.titulo()); String g = p == null ? "" : m.agarre(p); dato.setText(g); dato.setVisibility(g.isEmpty() ? View.GONE : View.VISIBLE); };
        abajo("🔍", "Zoom", () -> v.zoom()); abajo("⛶", "Todo", () -> { String q = v.todo(true); if (!q.isEmpty() && v.elegida() == null) sub.setText(m.nombre + " · " + q); });
        abajo("🎨", "Color", this::color); abajo("⬆", "Extruir", this::extruir); abajo("📐", "Plano", this::alPlano); abajo("📤", "Enviar", this::enviar);
    }

    // ---------------- colores ----------------

    private void color() {
        Pieza p = m.solo() ? m.piezas.get(0) : v.elegida(); if (p == null) { aviso("Primero toque la pieza"); return; }
        v.sostener(true); boolean per = p.b.tipo == Bloque.PERFIL; int n = 0; for (Pieza q : m.piezas) if (q.b.ref().equals(p.b.ref())) n++;
        boolean[] todas = {n > 1 && pr.getBoolean("todas", true)}; Dialog dl = new Dialog(this); dl.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(14), dp(16), dp(14)); l.setBackgroundColor(Color.WHITE);
        l.addView(t(p.b.titulo(), 18, Color.BLACK, true));
        if (n > 1) { TextView a = opcion("Solo esta"), b = opcion("Todas las " + p.b.ref() + " (" + n + ")"); Runnable pinta = () -> { marcar(a, !todas[0]); marcar(b, todas[0]); }; a.setOnClickListener(q -> { todas[0] = false; pr.edit().putBoolean("todas", false).apply(); pinta.run(); }); b.setOnClickListener(q -> { todas[0] = true; pr.edit().putBoolean("todas", true).apply(); pinta.run(); }); pinta.run(); l.addView(a); l.addView(b); }
        LinearLayout fila = null;
        for (int i = 0; i < Dibujo.TONOS.length; i++) {
            if (i % 4 == 0) { fila = new LinearLayout(this); l.addView(fila); } int k = i; TextView c = t(Dibujo.NOMBRES[i], 14, Color.BLACK, true); c.setGravity(Gravity.CENTER); c.setBackground(caja(Dibujo.TONOS[i], Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, dp(54), 1); q.setMargins(dp(3), dp(4), dp(3), dp(4));
            c.setOnClickListener(z -> { pintar(p, todas[0], k, true); dl.dismiss(); }); fila.addView(c, q);
        }
        if (!per) { TextView r = boton("Con rayitas (achurado)", 0xFF555555, () -> { pintar(p, todas[0], 0, false); dl.dismiss(); }); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, -2); q.topMargin = dp(8); l.addView(r, q); }
        ScrollView s = new ScrollView(this); s.addView(l); dl.setContentView(s); dl.setOnDismissListener(q -> v.sostener(false)); dl.show(); dl.getWindow().setLayout(-1, -2);
    }

    private void pintar(Pieza p, boolean todas, int k, boolean solido) {
        for (Pieza q : m.piezas) if (q == p || (todas && q.b.ref().equals(p.b.ref()))) { q.color = k; q.solido = solido && p.b.tipo != Bloque.PERFIL; }
        JSONArray a = new JSONArray(); for (Pieza q : m.piezas) a.put(q.color | (q.solido ? 8 : 0)); colores.edit().putString(llave, a.toString()).apply(); v.elegir(null);
    }

    // ---------------- v10: pasar al Plano, para dibujar y amarrar ----------------

    private int fondo() { return getSharedPreferences("plano", MODE_PRIVATE).getInt("fondoColor", Color.BLACK); }
    private void alPlano() {
        Plan2 p = new Plan2(); p.nombre = m.nombre; for (Pieza z : m.piezas) { Plan2.Ent e = p.bloque(z.b, z.m); e.color = z.color; e.solido = z.solido; } p.fondo.addAll(m.fondo);
        PlanoActivity.pendiente = p; startActivity(new Intent(this, PlanoActivity.class));
    }

    // ---------------- extruir ----------------

    private void extruir() {
        Pieza p = m.solo() ? m.piezas.get(0) : v.elegida(); if (p == null) { aviso("Primero toque el perfil que va a extruir"); return; }
        if (!p.b.cerrado()) { aviso("Ese contorno no cierra; así no se puede extruir"); return; }
        // v10.2: entra al boceto nuevo como figura cerrada; ahí se le da el largo
        NBoceto n = new NBoceto(); double[] c = p.b.caja(); for (co.jose.chpdxf.Anillo q : p.b.anillos) { double g = 0; boolean uno = true; co.jose.chpdxf.Curva k0 = q.tramos.get(0); for (co.jose.chpdxf.Curva k : q.tramos) { if (!k.arco() || Math.hypot(k.cx - k0.cx, k.cy - k0.cy) > 1e-3 || Math.abs(k.r - k0.r) > 1e-3) uno = false; g += k.giro; }
            if (uno && Math.abs(Math.abs(g) - 2 * Math.PI) < 1e-3) { n.ents.add(NBoceto.Ent.circ(k0.cx - c[0], k0.cy - c[1], 2 * k0.r)); continue; }
            for (co.jose.chpdxf.Curva k : q.tramos) n.ents.add(k.arco() ? NBoceto.Ent.arco(k.cx - c[0], k.cy - c[1], k.r, Math.toDegrees(k.giro > 0 ? k.a0 : k.a0 + k.giro), Math.toDegrees(k.giro > 0 ? k.a0 + k.giro : k.a0)) : NBoceto.Ent.linea(k.x1 - c[0], k.y1 - c[1], k.x2 - c[0], k.y2 - c[1])); }
        NucleoActivity.pendiente = n; NucleoActivity.pendienteNombre = p.b.ref(); startActivity(new Intent(this, NucleoActivity.class));
    }

    // ---------------- ¿cómo lo enviamos? ----------------

    private void enviar() { new EnvioDxf(this, pr).abrir(m, null, v.dib.conFondo); }

    // ---------------- menú ----------------

    private void menu(View w) {
        PopupMenu p = new PopupMenu(this, w); int s = pr.getInt("seg", 5); boolean f = pr.getBoolean("fondo", false);
        p.getMenu().add(0, 1, 0, "📂  Abrir otro DXF"); p.getMenu().add(0, 2, 0, "⏱  Nombre y medidas: " + s + " segundos"); p.getMenu().add(0, 3, 0, (f ? "☑" : "☐") + "  Ver líneas del fondo (muros)"); p.getMenu().add(0, 4, 0, "🎨  Volver todo a gris"); p.getMenu().add(0, 5, 0, "❓  Ayuda");
        p.setOnMenuItemClickListener(i -> {
            int q = i.getItemId(); if (q == 1) buscar(); if (m == null) return true; if (v == null && q >= 2 && q <= 4) { aviso("Eso es para las piezas: toque primero «Piezas»"); return true; }
            if (q == 2) { int[] z = {3, 5, 10, 20}; int k = 1; for (int j = 0; j < 4; j++) if (z[j] == s) k = j; new AlertDialog.Builder(this).setTitle("¿Cuánto dejo el nombre y las medidas?").setSingleChoiceItems(new String[]{"3 segundos", "5 segundos", "10 segundos", "20 segundos"}, k, (a, j) -> { pr.edit().putInt("seg", z[j]).apply(); v.segundos = z[j]; a.dismiss(); }).show(); }
            if (q == 3) { pr.edit().putBoolean("fondo", !f).apply(); v.dib.conFondo = !f; v.invalidate(); }
            if (q == 4) { for (Pieza x : m.piezas) { x.color = 0; x.solido = false; } colores.edit().remove(llave).apply(); v.invalidate(); }
            if (q == 5) new AlertDialog.Builder(this).setTitle("Ayuda").setMessage("• Un plano con detalles se abre tal cual: «Capas» prende y apaga capas, y al tocar una línea dice en qué capa está. «Piezas» separa los perfiles, y con la flecha de atrás vuelve al plano.\n\n• Toque una pieza: sale el nombre y las medidas, y se quitan solos. Si la matriz trae cotas, salen en azul y se quedan hasta que vuelva a tocar; nunca se imprimen.\n\n• Color: toque la pieza y escoja el tono, para esa sola o para todas las iguales.\n\n• Extruir: toque el perfil y pasa a ChpWork como boceto, listo para darle el largo.\n\n• Enviar: escoge cómo sale (imagen, PDF o impresora). Siempre en carta; los colores se imprimen en gris claro y las líneas en negro.\n\n• Todo: muestra el plano completo; si trae varias vistas, cada toque pasa a la siguiente.").setPositiveButton("Entendido", null).show();
            return true; }); p.show();
    }

    // ---------------- piezas de la pantalla ----------------

    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView q = new TextView(this); q.setText(s); q.setTextSize(z); q.setTextColor(c); if (n) q.setTypeface(Typeface.DEFAULT_BOLD); return q; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.4f), borde); return g; }
    private View linea() { View q = new View(this); q.setBackgroundColor(Color.BLACK); q.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1))); return q; }
    private TextView opcion(String s) { TextView o = t(s, 16, Color.BLACK, false); o.setTag(s); o.setPadding(dp(12), dp(10), dp(12), dp(10)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(3), 0, dp(3)); o.setLayoutParams(p); return o; }
    private void marcar(TextView o, boolean si) { o.setText((si ? "◉  " : "◯  ") + o.getTag()); o.setBackground(caja(si ? 0xFFDFF0DF : Color.WHITE, Color.BLACK, 8)); }
    private TextView boton(String s, int c, Runnable r) { TextView b = t(s, 17, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(c, 0, 9)); b.setPadding(dp(12), dp(12), dp(12), dp(12)); b.setOnClickListener(q -> r.run()); return b; }
    private void abajo(String ic, String n, Runnable r) { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER); TextView i = t(ic, 20, Color.BLACK, false), x = t(n, 13, Color.BLACK, true); i.setGravity(Gravity.CENTER); x.setGravity(Gravity.CENTER); b.addView(i); b.addView(x); b.setOnClickListener(q -> r.run()); pie.addView(b, new LinearLayout.LayoutParams(0, -1, 1)); }
    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
