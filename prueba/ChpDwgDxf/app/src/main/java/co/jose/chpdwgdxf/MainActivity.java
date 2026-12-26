package co.jose.chpdwgdxf;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import co.jose.chpbuscar.Buscador;
import co.jose.chpbuscar.Todo;
import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.Escritor;
import co.jose.chpdxf.Firma;
import co.jose.chpdxf.M;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.VistaMontaje;

/** ChpDwg→Dxf: los planos DWG pasados a DXF limpio, por carpetas, sin internet. */
public class MainActivity extends Activity {
    static final String VERSION = "v1.3";
    private static final int AZUL = 0xFF0D47A1, VERDE = 0xFF2E7D32, GRISO = 0xFF555555;
    private float d;
    private LinearLayout raiz, cuerpo, pie;
    private TextView sub;
    private SharedPreferences pr;
    private Map<File, List<File>> planos = new TreeMap<>();
    private final Set<String> marcadas = new HashSet<>();
    private boolean buscando, buscado;
    // v1.1: el explorador de carpetas
    private Indice ind = new Indice(); private File aqui; private boolean detalles, desc; private int orden; private final Set<String> sel = new HashSet<>(); private ListView lv; private int fila0, fila0y; private Oido oido; private TextView mic; private EditText campo;
    /** Pantallas: carpeta, inicio (marcar varias), tanda, resultado, archivos, visor. */
    private String donde = "carpeta", volverA = "inicio";
    private File carpeta, abierto, origen; private Montaje abiertoM;
    // v1.3: cómo se convierte
    private final List<File> porHacer = new ArrayList<>(); private final Map<String, Integer> modos = new java.util.HashMap<>(); private String queHago = ""; private int tono;
    private VistaMontaje visor;
    private Buscador bus; private View rayita;

    // ---------------- arranque ----------------

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); d = getResources().getDisplayMetrics().density; pr = getSharedPreferences("a", MODE_PRIVATE); marcadas.addAll(pr.getStringSet("marcadas", new HashSet<>())); detalles = pr.getBoolean("detalles", false); orden = pr.getInt("orden", 0); desc = pr.getBoolean("desc", false);
        try { ind = Indice.leer(Motor.texto(new File(getFilesDir(), "lista.txt"))); planos = ind.porCarpeta(); buscado = true; String p = pr.getString("aqui", ""); aqui = p.isEmpty() ? null : new File(p); } catch (Exception ignored) { }
        getWindow().setStatusBarColor(AZUL);
        raiz = new LinearLayout(this); raiz.setOrientation(LinearLayout.VERTICAL); raiz.setBackgroundColor(Color.WHITE); setContentView(raiz);
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setBackgroundColor(AZUL); raiz.addView(h, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView m = t("☰", 24, Color.WHITE, true); m.setGravity(Gravity.CENTER); m.setContentDescription("Menú"); m.setOnClickListener(this::menu); h.addView(m, new LinearLayout.LayoutParams(dp(54), -1));
        LinearLayout ce = new LinearLayout(this); ce.setGravity(Gravity.CENTER); h.addView(ce, new LinearLayout.LayoutParams(0, -1, 1));
        ce.addView(t("ChpDwg→Dxf", 20, Color.WHITE, true)); TextView v = t(VERSION, 14, Color.BLACK, true); v.setPadding(dp(7), dp(1), dp(7), dp(1)); v.setBackground(caja(Color.WHITE, 0, 6)); LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-2, -2); lv.leftMargin = dp(8); ce.addView(v, lv);
        TextView x = t("✕", 22, Color.WHITE, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Cerrar"); x.setOnClickListener(q -> cerrar()); h.addView(x, new LinearLayout.LayoutParams(dp(54), -1));
        sub = t("", 16, Color.BLACK, true); sub.setPadding(dp(14), dp(9), dp(14), dp(9)); raiz.addView(sub); rayita = linea(); raiz.addView(rayita);
        cuerpo = new LinearLayout(this); cuerpo.setOrientation(LinearLayout.VERTICAL); raiz.addView(cuerpo, new LinearLayout.LayoutParams(-1, 0, 1));
        raiz.addView(linea()); pie = new LinearLayout(this); raiz.addView(pie, new LinearLayout.LayoutParams(-1, dp(62)));
        Tanda.avisar = () -> { if (donde.equals("tanda")) { if (Tanda.corriendo) tanda(); else resultado(); } };
        if (!recibir(getIntent())) { if (Tanda.corriendo) tanda(); else casa(); }
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (!recibir(i) && Tanda.corriendo) tanda(); }
    @Override protected void onResume() { super.onResume(); if (!donde.equals("carpeta") || Tanda.corriendo) return; if (permiso() && !buscado) buscar(); else if (!buscado) casa(); }
    @Override protected void onDestroy() { if (oido != null) oido.parar(); Tanda.avisar = null; super.onDestroy(); }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (donde.equals("modo")) { if (volverA.equals("visor") && abiertoM != null) mostrar(abierto, abiertoM); else if (volverA.equals("buscar")) buscador(); else casa(); return; }
        if (donde.equals("nombres")) { mostrar(abierto, abiertoM); return; }
        if (donde.equals("visor")) { if (volverA.equals("buscar")) buscador(); else if (volverA.equals("resultado") && !Tanda.listos.isEmpty()) resultado(); else casa(); }
        else if (donde.equals("buscar")) { if (!sel.isEmpty()) { sel.clear(); bus.marcas(); pieBuscar(); } else if (!bus.atras()) casa(); }
        else if (donde.equals("carpeta") && !sel.isEmpty()) { sel.clear(); fila0 = 0; casa(); }
        else if (donde.equals("carpeta") && puedeSubir()) subir();
        else if (!donde.equals("carpeta") && !donde.equals("tanda")) casa(); else moveTaskToBack(true);
    }

    private void cerrar() {
        if (Tanda.corriendo) new AlertDialog.Builder(this).setMessage("Está convirtiendo planos. ¿Parar y cerrar?").setPositiveButton("Parar y cerrar", (a, b) -> { Tanda.parar = true; finishAndRemoveTask(); }).setNegativeButton("Seguir", null).show();
        else finishAndRemoveTask();
    }

    // ---------------- permiso de archivos ----------------

    private boolean permiso() { return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() : checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0; }

    private void pedirPermiso() {
        if (Build.VERSION.SDK_INT >= 30) { try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } }
        else requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (r == 1 && permiso()) buscar(); else if (r == 3 && g.length > 0 && g[0] == 0) dictar(); }

    // ---------------- 1. inicio: escoger carpetas ----------------

    private void limpiar(String que, String titulo) { donde = que; cuerpo.removeAllViews(); pie.removeAllViews(); visor = null; sub.setText(titulo); sub.setVisibility(View.VISIBLE); rayita.setVisibility(View.VISIBLE); getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }

    /** Solo cuando él toca Actualizar (o la primera vez, que todavía no hay lista). */
    private void buscar() {
        if (buscando) return; if (!permiso()) { casa(); return; } buscando = true; boolean marcando = donde.equals("inicio"); if (marcando) inicio(); else casa();
        new Thread(() -> {
            nuevo(Indice.de(Archivos.buscar(this)));
        }).start();
    }

    /** Llegó la lista nueva de los DWG (por detrás): se guarda y se muestra. */
    private void nuevo(Indice n) {
            try { Motor.escribir(new File(getFilesDir(), "lista.txt"), n.texto()); } catch (Exception ignored) { }
            Set<String> a = new HashSet<>(), b = new HashSet<>(); for (Indice.Uno u : ind.todos) a.add(u.f.getPath()); for (Indice.Uno u : n.todos) b.add(u.f.getPath()); int nue = 0, men = 0; for (String x : b) if (!a.contains(x)) nue++; for (String x : a) if (!b.contains(x)) men++; int nn = nue, mm = men; boolean primera = ind.todos.isEmpty();
            runOnUiThread(() -> { if (isDestroyed()) return; buscando = false; buscado = true; ind = n; planos = n.porCarpeta(); if (donde.equals("inicio")) inicio(); else if (donde.equals("carpeta")) casa(); else if (donde.equals("buscar")) { bus.refrescar(); pieBuscar(); } int lf = Librero.cuantos(this) == 0 ? 0 : Librero.faltan(this, n).size(); if (lf > 0 && !Tanda.corriendo && !donde.equals("modo")) new AlertDialog.Builder(this).setTitle("Su librería").setMessage("Hay " + lf + (lf == 1 ? " perfil nuevo" : " perfiles nuevos") + " sin leer. ¿Los leo para reconocerlos en los planos?").setPositiveButton("Leerlos", (a1, b1) -> { List<Tanda.Tarea> l = new ArrayList<>(); for (File f : Librero.faltan(this, n)) l.add(new Tanda.Tarea(f, Tanda.LEER)); arrancar(l); }).setNegativeButton("Después", null).show();
                if (!primera) aviso(nn == 0 && mm == 0 ? "No hay archivos nuevos" : (nn > 0 ? (nn == 1 ? "Llegó " : "Llegaron ") + nn + (nn == 1 ? " archivo nuevo" : " archivos nuevos") : "") + (nn > 0 && mm > 0 ? " y " : "") + (mm > 0 ? mm + (mm == 1 ? " ya no está" : " ya no están") : "")); });
    }

    // ---------------- v1.1: el explorador, como en Windows ----------------

    private boolean hayAqui() { return aqui != null && !ind.bajo(aqui).isEmpty(); }
    private File principal() { File c = ind.comun(); for (File r : Archivos.raices(this)) if (c != null && (c.equals(r) || c.getPath().startsWith(r.getPath() + "/"))) return c; for (File r : Archivos.raices(this)) if (!ind.bajo(r).isEmpty()) return r; return Archivos.raices(this).get(0); }
    private boolean esRaiz(File f) { for (File r : Archivos.raices(this)) if (r.equals(f)) return true; return false; }
    private boolean puedeSubir() { if (aqui == null || esRaiz(aqui)) return false; File p = aqui.getParentFile(); return p != null && ind.bajo(p).size() > 0; }
    private void ir(File f) { aqui = f; sel.clear(); fila0 = 0; fila0y = 0; pr.edit().putString("aqui", f == null ? "" : f.getPath()).apply(); casa(); }
    private void subir() { ir(aqui.getParentFile()); }
    private void recordar() { if (lv != null && lv.getChildCount() > 0) { fila0 = lv.getFirstVisiblePosition(); fila0y = lv.getChildAt(0).getTop(); } }

    /** La pantalla de entrada: la carpeta abierta, en imágenes o en detalles. */
    private void casa() {
        if (oido != null) oido.parar(); limpiar("carpeta", "Escoja la carpeta que quiere convertir"); cuerpo.setGravity(Gravity.TOP); lv = null; campo = null; mic = null;
        if (!permiso()) { inicio(); donde = "carpeta"; return; }
        if (buscando && ind.todos.isEmpty()) { LinearLayout l = lista(); l.addView(parrafo("Buscando los DWG del celular…\n\nEsto es solo la primera vez. Después entra con la lista guardada.")); l.addView(new ProgressBar(this)); return; }
        if (ind.todos.isEmpty()) { LinearLayout l = lista(); l.addView(parrafo("No encontré archivos DWG en el celular.\n\nPase su librería a la memoria del celular (por cable, por Drive o por WhatsApp) y toque Actualizar.")); pieCasa(); return; }
        if (!hayAqui()) aqui = principal(); File[] rs = Archivos.raices(this).toArray(new File[0]);
        List<Indice.Carpeta> car = ind.hijas(aqui); List<Indice.Uno> arch = ind.en(aqui); ordenar(arch);
        // la fila de arriba: dónde está
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(8), dp(6), dp(8), dp(4)); cuerpo.addView(h);
        {
            boolean sube = puedeSubir(); if (sube) { TextView b = t("⬅", 20, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setContentDescription("Atrás"); b.setBackground(caja(AZUL, 0, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(48), dp(40)); q.rightMargin = dp(6); h.addView(b, q); b.setOnClickListener(v -> subir()); }
            TextView r = t(Archivos.corto(this, aqui).replace("/", " › "), 16, Color.BLACK, true); r.setSingleLine(true); r.setEllipsize(TextUtils.TruncateAt.START); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(10), 0, dp(10), 0); r.setBackground(caja(0xFFE3EEFB, Color.BLACK, 6)); h.addView(r, new LinearLayout.LayoutParams(0, dp(40), 1));
            if (rs.length > 1) { TextView m = t("💾", 18, Color.BLACK, false); m.setGravity(Gravity.CENTER); m.setContentDescription("Memoria o tarjeta"); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(44), dp(40)); h.addView(m, q); m.setOnClickListener(v -> { String[] n = new String[rs.length]; for (int i = 0; i < n.length; i++) n[i] = i == 0 ? "Memoria del celular" : "Tarjeta " + (n.length > 2 ? i : ""); new AlertDialog.Builder(this).setTitle("¿Dónde busco?").setItems(n, (a, i) -> { if (ind.bajo(rs[i]).isEmpty()) aviso("Ahí no hay DWG"); else ir(rs[i]); }).show(); }); }
        }
        boolean ver = !arch.isEmpty();
        if (ver) { LinearLayout g = new LinearLayout(this); g.setPadding(dp(8), dp(2), dp(8), dp(4)); for (int i = 0; i < 2; i++) { boolean de = i == 1, on = de == detalles; TextView b = t(de ? "☰  Lista" : "▦  Imágenes", 16, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(on ? 0xFFFFE9A8 : Color.WHITE, Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, dp(38), 1); q.setMargins(dp(i * 4), 0, dp(4 - i * 4), 0); g.addView(b, q); b.setOnClickListener(v -> { if (detalles == de) return; detalles = de; pr.edit().putBoolean("detalles", de).apply(); fila0 = 0; casa(); }); } cuerpo.addView(g); }
        if (ver && detalles) { LinearLayout g = new LinearLayout(this); g.setPadding(dp(8), 0, dp(8), 0); String[] n = {"Nombre", "Peso", "Fecha"}; for (int i = 0; i < 3; i++) { int k = i; TextView b = t(n[i] + (orden == i ? desc ? " ▼" : " ▲" : ""), 15, Color.BLACK, true); b.setGravity(i == 0 ? Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL | Gravity.END); b.setPadding(i == 0 ? dp(56) : 0, 0, dp(6), 0); b.setBackgroundColor(0xFFE3EEFB); g.addView(b, i == 0 ? new LinearLayout.LayoutParams(0, dp(36), 1) : new LinearLayout.LayoutParams(dp(i == 1 ? 78 : 88), dp(36))); b.setOnClickListener(v -> { if (orden == k) desc = !desc; else { orden = k; desc = k != 0; } pr.edit().putInt("orden", orden).putBoolean("desc", desc).apply(); fila0 = 0; casa(); }); } cuerpo.addView(g); }
        lv = new ListView(this); lv.setDivider(null); lv.setSelector(android.R.color.transparent); lv.setPadding(dp(8), dp(2), dp(8), dp(4)); lv.setClipToPadding(false); lv.setFastScrollEnabled(true); cuerpo.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        lv.setOnScrollListener(new AbsListView.OnScrollListener() { @Override public void onScrollStateChanged(AbsListView v, int s) { if (s != SCROLL_STATE_IDLE && campo != null) teclado(false); } @Override public void onScroll(AbsListView v, int a, int b, int c) { } });
        int f0 = fila0, y0 = fila0y; llenar(car, arch); lv.setSelectionFromTop(f0, y0); pieCasa();
    }

    private void pieCasa() {
        pie.removeAllViews(); abajo("📁", "Carpeta", () -> ir(principal())); abajo("🔍", "Buscar", this::buscarTodo); abajo("🔄", buscando ? "Buscando…" : "Actualizar", this::buscar);
        abajo("➡", sel.isEmpty() ? "Convertir" : "Convertir " + sel.size(), this::convertirAqui);
    }

    private void teclado(boolean si) { if (!si) getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(raiz.getWindowToken(), 0); }

    private void dictar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3); return; } teclado(false);
        if (oido == null) oido = new Oido(this, new Oido.Oyente() { @Override public void oyendo(boolean si) { if (mic != null) { mic.setBackground(caja(si ? 0xFF43C463 : 0xFFE3EEFB, Color.BLACK, 8)); if (campo != null && si) campo.setHint("Diga el nombre…"); } } @Override public void dijo(String s) { if (campo != null) { campo.setText(s); campo.setSelection(s.length()); } } @Override public void falla(String s) { aviso(s); } });
        oido.empezar();
    }

    private void ordenar(List<Indice.Uno> l) { l.sort((a, b) -> { int r = orden == 1 ? Long.compare(a.peso, b.peso) : orden == 2 ? Long.compare(a.fecha, b.fecha) : 0; if (r == 0) r = Indice.NATURAL.compare(a.f.getName(), b.f.getName()); return desc ? -r : r; }); }

    private void rotulo(int nc, int na) { sub.setText(!sel.isEmpty() ? (sel.size() == 1 ? "1 marcado" : sel.size() + " marcados") : na > 0 ? aqui.getName().replace("Download", "Descargas") + ": " + na + (na == 1 ? " archivo" : " archivos") : "Escoja la carpeta que quiere convertir"); }

    private void llenar(List<Indice.Carpeta> car, List<Indice.Uno> arch) {
        rotulo(car.size(), arch.size()); int col = detalles ? 1 : Math.max(2, Math.round(getResources().getDisplayMetrics().widthPixels / d / 190)); java.text.SimpleDateFormat fe = new java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.US);
        lv.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return car.size() + (arch.size() + col - 1) / col; }
            @Override public Object getItem(int i) { return i; }
            @Override public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int i) { return i < car.size() ? 0 : 1; }
            @Override public View getView(int i, View v, ViewGroup g) {
                if (i < car.size()) { LinearLayout f = v != null ? (LinearLayout) v : filaCarpeta(); Indice.Carpeta c = car.get(i); ((TextView) f.getChildAt(1)).setText(c.f.getName().equals("Download") ? "Descargas" : c.f.getName()); ((TextView) f.getChildAt(2)).setText(c.cuantos + " DWG  ▸"); f.setOnClickListener(q -> { ir(c.f); }); return f; }
                int k = (i - car.size()) * col; LinearLayout f = (LinearLayout) v; if (f == null) { f = new LinearLayout(MainActivity.this); for (int j = 0; j < col; j++) f.addView(detalles ? filaDetalle() : celda(), new LinearLayout.LayoutParams(0, -2, 1)); }
                for (int j = 0; j < col; j++) { LinearLayout z = (LinearLayout) f.getChildAt(j); if (k + j >= arch.size()) { z.setVisibility(View.INVISIBLE); z.setOnClickListener(null); continue; } z.setVisibility(View.VISIBLE); pintar(z, arch.get(k + j), fe, car.size(), arch.size()); } return f;
            }
        });
    }

    private LinearLayout filaCarpeta() { LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(new android.graphics.drawable.InsetDrawable(caja(Color.WHITE, 0xFF777777, 7), 0, dp(2), 0, dp(2))); f.setPadding(dp(10), dp(12), dp(10), dp(12)); f.addView(t("📁", 24, Color.BLACK, false)); TextView n = t("", 17, Color.BLACK, true); n.setPadding(dp(10), 0, dp(8), 0); f.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t("", 15, Color.BLACK, true)); return f; }
    private LinearLayout celda() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setPadding(dp(8), dp(8), dp(8), dp(6)); android.widget.FrameLayout m = new android.widget.FrameLayout(this); ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.FIT_CENTER); m.addView(v, new android.widget.FrameLayout.LayoutParams(-1, -1)); TextView no = t("", 13, 0xFF333333, false); no.setGravity(Gravity.CENTER); m.addView(no, new android.widget.FrameLayout.LayoutParams(-1, -1)); c.addView(m, new LinearLayout.LayoutParams(-1, dp(104)));
        TextView n = t("", 15, Color.BLACK, true); n.setGravity(Gravity.CENTER); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.MIDDLE); c.addView(n, new LinearLayout.LayoutParams(-1, dp(22))); return c;
    }
    private LinearLayout filaDetalle() {
        LinearLayout c = new LinearLayout(this); c.setGravity(Gravity.CENTER_VERTICAL); c.setPadding(dp(4), dp(3), dp(6), dp(3)); android.widget.FrameLayout m = new android.widget.FrameLayout(this); ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.FIT_CENTER); m.addView(v, new android.widget.FrameLayout.LayoutParams(-1, -1)); TextView no = t("", 12, 0xFF333333, false); no.setGravity(Gravity.CENTER); m.addView(no, new android.widget.FrameLayout.LayoutParams(-1, -1)); c.addView(m, new LinearLayout.LayoutParams(dp(46), dp(40)));
        TextView n = t("", 16, Color.BLACK, true); n.setPadding(dp(6), 0, dp(4), 0); n.setMaxLines(2); c.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); TextView p = t("", 14, Color.BLACK, false); p.setGravity(Gravity.END); c.addView(p, new LinearLayout.LayoutParams(dp(72), -2)); TextView q = t("", 14, Color.BLACK, false); q.setGravity(Gravity.END); c.addView(q, new LinearLayout.LayoutParams(dp(82), -2)); return c;
    }

    private void pintar(LinearLayout z, Indice.Uno u, java.text.SimpleDateFormat fe, int nc, int na) {
        File dx = Motor.listo(this, u.f); boolean ya = dx != null, si = sel.contains(u.f.getPath()); String nom = Motor.base(u.f.getName()); android.widget.FrameLayout m = (android.widget.FrameLayout) z.getChildAt(0); TextView no = (TextView) m.getChildAt(1); no.setText("");
        z.setBackground(new android.graphics.drawable.InsetDrawable(caja(si ? 0xFFFFE9A8 : Color.WHITE, si ? Color.BLACK : 0xFF777777, 6), detalles ? 0 : dp(2), dp(detalles ? 1 : 2), detalles ? 0 : dp(2), dp(detalles ? 1 : 2))); if (detalles) z.setPadding(dp(5), dp(5), dp(8), dp(5)); else z.setPadding(dp(9), dp(9), dp(9), dp(7));
        Mini.poner(this, (ImageView) m.getChildAt(0), u.f, u.peso, u.fecha, ya ? dx : u.f, ya, h -> no.setText(h ? "" : detalles ? "—" : "Sin imagen.\nSale al convertirlo"));
        android.text.SpannableString s = new android.text.SpannableString((si ? "☑ " : "") + nom + (ya ? " ✔" : "")); if (ya) s.setSpan(new android.text.style.ForegroundColorSpan(VERDE), s.length() - 1, s.length(), 0); ((TextView) z.getChildAt(1)).setText(s); z.setContentDescription(nom);
        if (detalles) { ((TextView) z.getChildAt(2)).setText(Indice.peso(u.peso)); ((TextView) z.getChildAt(3)).setText(fe.format(new java.util.Date(u.fecha))); }
        Runnable marcar = () -> { if (!sel.remove(u.f.getPath())) sel.add(u.f.getPath()); rotulo(nc, na); pieCasa(); ((BaseAdapter) lv.getAdapter()).notifyDataSetChanged(); };
        z.setOnClickListener(v -> { if (!sel.isEmpty()) { marcar.run(); return; } if (!u.f.exists()) { aviso("Ese archivo ya no está. Toque Actualizar"); return; } teclado(false); recordar(); uno(u.f); }); z.setOnLongClickListener(v -> { marcar.run(); return true; });
    }

    /** Los marcados o, si no marcó ninguno, toda la carpeta abierta. */
    private void convertirAqui() {
        if (Tanda.corriendo) { tanda(); return; } List<File> todos = new ArrayList<>(), nue = new ArrayList<>(); String que;
        if (!sel.isEmpty()) { for (String p : sel) todos.add(new File(p)); que = "Los marcados"; } else if (donde.equals("buscar")) { todos.addAll(bus.mios()); que = bus.nombre(); } else { for (Indice.Uno u : ind.bajo(aqui)) todos.add(u.f); que = Archivos.corto(this, aqui).replaceAll(".*/", ""); }
        todos.removeIf(f -> !f.exists()); if (todos.isEmpty()) { aviso("Primero entre a la carpeta que quiere convertir"); return; } todos.sort((a, b) -> Indice.NATURAL.compare(a.getPath(), b.getPath())); for (File f : todos) if (Motor.listo(this, f) == null) nue.add(f);
        int n = nue.size(), k = todos.size(); volverA = donde.equals("buscar") ? "buscar" : "inicio"; if (n == 0 || n == k) { modo(todos, que); return; }
        new AlertDialog.Builder(this).setTitle(que).setMessage("Son " + k + " planos y faltan " + n + " por convertir.").setPositiveButton("Solo los " + n, (x, y) -> modo(nue, que)).setNeutralButton("Todos", (x, y) -> modo(todos, que)).setNegativeButton("Cancelar", null).show();
    }

    // ---------------- v1.3: ¿cómo lo convierto? ----------------

    private void modo(List<File> l, String que) { recordar(); porHacer.clear(); porHacer.addAll(l); queHago = que; tono = pr.getInt("tono", 0); if (Librero.carpeta(this) == null) { File g = Librero.adivinar(ind); if (g != null) Librero.carpeta(this, g); } modos.clear(); File lib = Librero.carpeta(this); for (File f : l) modos.put(f.getPath(), lib != null && f.getPath().startsWith(lib.getPath() + "/") ? Motor.PERFIL : Motor.PLANO); modo(); }

    private int cuantos(int m) { int n = 0; for (int x : modos.values()) if (x == m) n++; return n; }

    private void modo() {
        boolean uno = porHacer.size() == 1; limpiar("modo", uno ? porHacer.get(0).getName() + " · ¿Cómo lo convierto?" : queHago + " · ¿Cómo la convierto?"); cuerpo.setGravity(Gravity.TOP); LinearLayout a = new LinearLayout(this); a.setOrientation(LinearLayout.VERTICAL); a.setPadding(dp(10), dp(6), dp(10), dp(4)); cuerpo.addView(a);
        int pl = cuantos(Motor.PLANO), pe = cuantos(Motor.PERFIL);
        a.addView(opcion(Motor.PLANO, uno ? "Plano de taller" : "Todos: Plano de taller", "Con cotas y textos, sin basura", pe == 0)); a.addView(opcion(Motor.PERFIL, uno ? "Perfil" : "Todos: Perfil", "Limpio, en sólido; cotas al tocarlo", pl == 0));
        if (pe > 0) { a.addView(t("Color del sólido: " + Dibujo.NOMBRES[tono], 15, Color.BLACK, true)); LinearLayout f = new LinearLayout(this); f.setPadding(0, dp(3), 0, dp(3)); for (int i = 0; i < Dibujo.TONOS.length; i++) { int k = i; View v = new View(this); GradientDrawable g = caja(Dibujo.TONOS[i], Color.BLACK, 6); g.setStroke(dp(i == tono ? 3.2f : 1), Color.BLACK); v.setBackground(g); v.setContentDescription(Dibujo.NOMBRES[i]); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(36), 1); p.setMargins(dp(2), 0, dp(2), 0); f.addView(v, p); v.setOnClickListener(q -> { tono = k; pr.edit().putInt("tono", k).apply(); modo(); }); } a.addView(f); }
        if (uno) { a.addView(boton("➡  Convertir", AZUL, this::listoModo), new LinearLayout.LayoutParams(-1, -2)); ((LinearLayout.LayoutParams) a.getChildAt(a.getChildCount() - 1).getLayoutParams()).topMargin = dp(8); TextView n = t("El DWG original no se toca.", 14, Color.BLACK, false); n.setPadding(0, dp(6), 0, dp(4)); a.addView(n); ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.FIT_CENTER); im.setPadding(dp(10), dp(6), dp(10), dp(10)); cuerpo.addView(im, new LinearLayout.LayoutParams(-1, 0, 1)); File f = porHacer.get(0), dx = f.getPath().startsWith(getCacheDir().getPath()) ? null : Motor.listo(this, f); Mini.poner(this, im, f, f.length(), f.lastModified(), dx == null ? f : dx, dx != null, h -> { }); }
        else {
            a.addView(t("O archivo por archivo (tóquelo y cambia):", 15, Color.BLACK, true)); ListView v = new ListView(this); v.setDivider(null); v.setPadding(dp(10), 0, dp(10), 0); v.setFastScrollEnabled(true); cuerpo.addView(v, new LinearLayout.LayoutParams(-1, 0, 1));
            v.setAdapter(new BaseAdapter() { @Override public int getCount() { return porHacer.size(); } @Override public Object getItem(int i) { return i; } @Override public long getItemId(int i) { return i; }
                @Override public View getView(int i, View z, ViewGroup g) { LinearLayout f = (LinearLayout) z; if (f == null) { f = new LinearLayout(MainActivity.this); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(new android.graphics.drawable.InsetDrawable(caja(Color.WHITE, 0xFF777777, 6), 0, dp(1), 0, dp(1))); f.setPadding(dp(8), dp(4), dp(6), dp(4)); ImageView im = new ImageView(MainActivity.this); im.setScaleType(ImageView.ScaleType.FIT_CENTER); f.addView(im, new LinearLayout.LayoutParams(dp(46), dp(36))); TextView n = t("", 15, Color.BLACK, true); n.setPadding(dp(8), 0, dp(6), 0); n.setMaxLines(2); f.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); TextView m = t("", 15, Color.BLACK, true); m.setGravity(Gravity.CENTER); f.addView(m, new LinearLayout.LayoutParams(dp(80), dp(34))); }
                    File x = porHacer.get(i), dx = Motor.listo(MainActivity.this, x); boolean per = modos.get(x.getPath()) == Motor.PERFIL; Mini.poner(MainActivity.this, (ImageView) f.getChildAt(0), x, x.length(), x.lastModified(), dx == null ? x : dx, dx != null, h -> { }); ((TextView) f.getChildAt(1)).setText(Motor.base(x.getName())); TextView m = (TextView) f.getChildAt(2); m.setText(per ? "Perfil" : "Plano"); m.setBackground(caja(per ? 0xFFFFE9A8 : 0xFFDFEAFA, Color.BLACK, 7));
                    f.setOnClickListener(q -> { boolean antes = cuantos(Motor.PERFIL) > 0; modos.put(x.getPath(), per ? Motor.PLANO : Motor.PERFIL); if (antes != cuantos(Motor.PERFIL) > 0 || cuantos(Motor.PLANO) == 0) { int y = v.getFirstVisiblePosition(); modo(); ListView w = listaModo; if (w != null) w.setSelection(y); } else notifyDataSetChanged(); }); return f; } });
            listaModo = v; TextView b = boton("➡  Convertir " + porHacer.size(), AZUL, this::listoModo); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(dp(10), dp(6), dp(10), dp(6)); cuerpo.addView(b, p);
        }
        abajo("🏠", "Inicio", this::casa); abajo("📚", "Librería", this::libreria); abajo("↩", "Atrás", this::onBackPressed);
    }
    private ListView listaModo;

    private View opcion(int m, String n, String s, boolean on) {
        LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(dp(10), dp(8), dp(10), dp(8)); GradientDrawable g = caja(on ? 0xFFFFE9A8 : Color.WHITE, Color.BLACK, 10); if (on) g.setStroke(dp(2.6f), Color.BLACK); f.setBackground(g); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(3), 0, dp(4)); f.setLayoutParams(p);
        ImageView im = new ImageView(this); im.setImageBitmap(muestra(m)); f.addView(im, new LinearLayout.LayoutParams(dp(74), dp(54))); LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(dp(12), 0, 0, 0); f.addView(x, new LinearLayout.LayoutParams(0, -2, 1)); x.addView(t(n, 18, Color.BLACK, true)); x.addView(t(s, 14, Color.BLACK, false));
        f.setOnClickListener(v -> { for (File q : porHacer) modos.put(q.getPath(), m); modo(); }); return f;
    }
    /** El dibujito de cada opción. */
    private Bitmap muestra(int m) {
        Bitmap b = Bitmap.createBitmap(222, 162, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); android.graphics.Path p = new android.graphics.Path(); float e = m == Motor.PLANO ? 1.05f : 1.7f, x = m == Motor.PLANO ? 58 : 26, y = m == Motor.PLANO ? 50 : 28; float[] v = {0, 0, 100, 0, 100, 60, 78, 60, 78, 53, 92, 53, 92, 8, 8, 8, 8, 53, 22, 53, 22, 60, 0, 60}; for (int i = 0; i < v.length; i += 2) if (i == 0) p.moveTo(x, y); else p.lineTo(x + v[i] * e, y + v[i + 1] * e); p.close();
        if (m == Motor.PLANO) { q.setColor(Color.WHITE); c.drawRect(3, 3, 219, 159, q); } q.setStyle(android.graphics.Paint.Style.FILL); q.setColor(m == Motor.PLANO ? Color.WHITE : Dibujo.TONOS[tono]); c.drawPath(p, q); q.setStyle(android.graphics.Paint.Style.STROKE); q.setColor(Color.BLACK); q.setStrokeWidth(4); c.drawPath(p, q);
        if (m == Motor.PLANO) { q.setStrokeWidth(3); c.drawRect(3, 3, 219, 159, q); c.drawRect(120, 128, 219, 159, q); q.setStrokeWidth(2.4f); c.drawLine(58, 30, 163, 30, q); c.drawLine(58, 20, 58, 44, q); c.drawLine(163, 20, 163, 44, q); q.setStyle(android.graphics.Paint.Style.FILL); q.setTextSize(20); q.setTextAlign(android.graphics.Paint.Align.CENTER); q.setTypeface(Typeface.DEFAULT_BOLD); c.drawText("100", 110, 25, q); } return b;
    }

    /** Antes de convertir: si la librería no se ha leído, se lee una sola vez. */
    private void listoModo() {
        if (Tanda.corriendo) { tanda(); return; } List<File> fa = Librero.faltan(this, ind); boolean hacen = false; File lib = Librero.carpeta(this); for (File f : porHacer) if (lib == null || !f.getPath().startsWith(lib.getPath() + "/")) hacen = true;
        if (fa.isEmpty() || !hacen) { dale(new ArrayList<>()); return; }
        boolean primera = Librero.cuantos(this) == 0; new AlertDialog.Builder(this).setTitle("Los nombres de los perfiles").setMessage(primera ? "Para ponerles el nombre, primero leo su librería: «" + Archivos.corto(this, lib).replaceAll(".*/", "") + "», " + fa.size() + " DWG.\n\nSe demora unos minutos, pero es una sola vez. Puede minimizar la app." : "En su librería hay " + fa.size() + (fa.size() == 1 ? " perfil nuevo" : " perfiles nuevos") + " sin leer.")
                .setPositiveButton(primera ? "Leerla y convertir" : "Leerlos y convertir", (a, b) -> dale(fa)).setNeutralButton("Convertir sin leer", (a, b) -> dale(new ArrayList<>())).setNegativeButton("Cancelar", null).show();
    }
    private void dale(List<File> leer) {
        sel.clear(); if (porHacer.size() == 1 && leer.isEmpty()) { File f = porHacer.get(0); convertirUno(f, modos.get(f.getPath())); return; }
        List<Tanda.Tarea> l = new ArrayList<>(); for (File f : leer) l.add(new Tanda.Tarea(f, Tanda.LEER)); for (File f : porHacer) l.add(new Tanda.Tarea(f, modos.get(f.getPath()))); arrancar(l);
    }
    private void arrancar(List<Tanda.Tarea> l) { if (l.isEmpty()) return; if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2); Tanda.empezar(this, l, 0, tono); tanda(); }

    // ---------------- v1.3: la librería de perfiles ----------------

    private void libreria() {
        if (Tanda.corriendo) { tanda(); return; } File lib = Librero.carpeta(this); if (lib == null) { lib = Librero.adivinar(ind); if (lib != null) Librero.carpeta(this, lib); } File q = lib; int fa = Librero.faltan(this, ind).size(), n = Librero.cuantos(this);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Librería de perfiles").setNegativeButton("Cerrar", null).setNeutralButton("Cambiar carpeta", (x, y) -> escogerLibreria());
        b.setMessage(lib == null ? "Todavía no sé dónde está su librería. Toque «Cambiar carpeta» y escójala." : "Carpeta: " + Archivos.corto(this, lib).replace("/", " › ") + "\n\nPerfiles leídos: " + n + (fa > 0 ? "\nFaltan por leer: " + fa + " DWG" : "\nEstá al día ✔") + "\n\nCon ella la app reconoce cada perfil de sus planos y le pone el nombre.");
        if (lib != null && fa > 0) b.setPositiveButton("Leerla ahora", (x, y) -> { List<Tanda.Tarea> l = new ArrayList<>(); for (File f : Librero.faltan(this, ind)) l.add(new Tanda.Tarea(f, Tanda.LEER)); arrancar(l); }); b.show();
    }
    private void escogerLibreria() {
        Map<String, Integer> n = new java.util.HashMap<>(); for (Indice.Uno u : ind.todos) for (File d = u.f.getParentFile(); d != null && !esRaiz(d); d = d.getParentFile()) n.merge(d.getPath(), 1, Integer::sum); List<String> l = new ArrayList<>(n.keySet());
        l.sort((a, b) -> { boolean pa = Indice.llano(new File(a).getName()).startsWith("perfil"), pb = Indice.llano(new File(b).getName()).startsWith("perfil"); return pa != pb ? (pa ? -1 : 1) : Indice.NATURAL.compare(a, b); }); String[] v = new String[l.size()]; for (int i = 0; i < v.length; i++) v[i] = Archivos.corto(this, new File(l.get(i))).replace("/", " › ") + "  (" + n.get(l.get(i)) + ")";
        new AlertDialog.Builder(this).setTitle("¿Dónde está su librería?").setItems(v, (a, i) -> { Librero.carpeta(this, new File(l.get(i))); libreria(); }).setNegativeButton("Cancelar", null).show();
    }

    private void inicio() {
        limpiar("inicio", "Marque las carpetas que quiere convertir");
        if (!permiso()) {
            sub.setText("Falta un permiso"); LinearLayout l = lista();
            l.addView(parrafo("Para encontrar sus planos DWG, la app necesita ver los archivos del celular.\n\n1. Toque el botón verde.\n2. Encienda «Permitir acceso para administrar todos los archivos».\n3. Vuelva con la flecha de atrás."));
            l.addView(boton("Dar el permiso", VERDE, this::pedirPermiso)); return;
        }
        if (buscando) { LinearLayout l = lista(); l.addView(parrafo("Buscando los DWG del celular…")); l.addView(new ProgressBar(this)); return; }
        LinearLayout l = lista(); int nuevos = 0, sel = 0;
        if (planos.isEmpty()) l.addView(parrafo("No encontré archivos DWG en el celular.\n\nPase su librería a la memoria del celular (por cable, por Drive o por WhatsApp) y toque Actualizar."));
        for (Map.Entry<File, List<File>> e : planos.entrySet()) {
            File k = e.getKey(); int n = 0; for (File f : e.getValue()) if (Motor.listo(this, f) == null) n++;
            boolean on = marcadas.contains(k.getPath()); if (on) { sel++; nuevos += n; }
            LinearLayout f = fila(); CheckBox c = new CheckBox(this); c.setChecked(on); c.setClickable(false); f.addView(c);
            LinearLayout tx = new LinearLayout(this); tx.setOrientation(LinearLayout.VERTICAL); f.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
            tx.addView(t(k.getName().equals("Download") ? "Descargas" : Archivos.corto(this, k).replaceAll(".*/", ""), 17, Color.BLACK, true)); TextView r = t(Archivos.corto(this, k), 13, 0xFF333333, false); r.setEllipsize(TextUtils.TruncateAt.START); r.setSingleLine(true); tx.addView(r);
            tx.addView(t(e.getValue().size() + (e.getValue().size() == 1 ? " plano" : " planos") + (n == 0 ? " · ya convertidos ✔" : n == e.getValue().size() ? "" : " · " + n + " nuevos"), 14, Color.BLACK, false));
            TextView ver = t("Ver ▸", 15, AZUL, true); ver.setPadding(dp(12), dp(12), dp(6), dp(12)); ver.setOnClickListener(q -> planosDe(k, e.getValue())); f.addView(ver);
            f.setOnClickListener(q -> { if (!marcadas.remove(k.getPath())) marcadas.add(k.getPath()); pr.edit().putStringSet("marcadas", new HashSet<>(marcadas)).apply(); int y = desliz(); inicio(); alli(y); }); l.addView(f);
        }
        if (sel > 0) { int nn = nuevos; TextView b = boton(nn == 0 ? "Ya están convertidos · repetir" : "Convertir " + nn + (nn == 1 ? " plano" : " planos"), VERDE, () -> convertirMarcadas(nn == 0)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(50)); p.setMargins(dp(12), dp(8), dp(12), dp(8)); cuerpo.addView(b, p); }
        boolean todas = sel > 0 && sel >= planos.size();
        abajo("☑", todas ? "Ninguna" : "Todas", () -> { marcadas.clear(); if (!todas) for (File k : planos.keySet()) marcadas.add(k.getPath()); pr.edit().putStringSet("marcadas", new HashSet<>(marcadas)).apply(); inicio(); });
        abajo("🔄", "Actualizar", this::buscar); abajo("🏠", "Inicio", this::casa); abajo("📐", "ChpWork", () -> chpwork(null));
    }

    private int desliz() { return cuerpo.getChildCount() > 0 && cuerpo.getChildAt(0) instanceof ScrollView ? cuerpo.getChildAt(0).getScrollY() : 0; }
    private void alli(int y) { if (cuerpo.getChildCount() > 0) { View s = cuerpo.getChildAt(0); s.post(() -> s.scrollTo(0, y)); } }

    private void planosDe(File k, List<File> l) {
        String[] n = new String[l.size()]; for (int i = 0; i < n.length; i++) n[i] = (Motor.listo(this, l.get(i)) != null ? "✔ " : "• ") + l.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Toque un plano para verlo").setItems(n, (a, i) -> uno(l.get(i))).setNegativeButton("Cerrar", null).show();
    }

    /** Un solo plano: si ya está convertido se abre; si no, pregunta cómo. */
    private void uno(File f) { volverA = "inicio"; File x = Motor.listo(this, f); origen = f; if (x != null) { ver(x); return; } modo(java.util.Collections.singletonList(f), f.getName()); }

    private void convertirUno(File f, int modo) {
        AlertDialog e = espere("Convirtiendo " + f.getName() + "…"); int c = tono;
        new Thread(() -> { try { Motor.Hecho h = Motor.convertir(this, f, modo, c, false); if (!f.getPath().startsWith(getCacheDir().getPath())) { Motor.anotar(this, f, h.modo); Motor.guardarMemoria(this); } runOnUiThread(() -> { quitar(e); origen = f; if (volverA.equals("visor")) volverA = "inicio"; reciente = h; ver(h.dxf); }); }
            catch (Motor.SinPerfiles t) { runOnUiThread(() -> { quitar(e); new AlertDialog.Builder(this).setTitle(f.getName()).setMessage("Este plano no trae perfiles cerrados. Parece un plano, un formato o una tabla.\n\n¿Lo paso como Plano de taller, con todo lo suyo?").setPositiveButton("Sí, como Plano", (a, b) -> convertirUno(f, Motor.PLANO)).setNegativeButton("No", null).show(); }); }
            catch (Throwable t) { runOnUiThread(() -> { quitar(e); new AlertDialog.Builder(this).setTitle(f.getName()).setMessage("No se pudo convertir: " + (t.getMessage() == null ? t : t.getMessage())).setPositiveButton("Entendido", null).show(); }); } }).start();
    }
    private Motor.Hecho reciente;
    /** «DWG 47 KB → DXF 11 KB (con basura pesaba 117 KB)». */
    private static String pesos(Motor.Hecho h) { return "DWG " + Indice.peso(h.pesoDwg) + " → DXF " + Indice.peso(h.pesoDxf) + (h.pesoCrudo > h.pesoDxf && h.pesoCrudo != h.pesoDwg ? " (con basura pesaba " + Indice.peso(h.pesoCrudo) + ")" : ""); }

    private void convertirMarcadas(boolean repetir) {
        List<File> l = new ArrayList<>(); for (Map.Entry<File, List<File>> e : planos.entrySet()) if (marcadas.contains(e.getKey().getPath())) for (File f : e.getValue()) if (repetir || Motor.listo(this, f) == null) l.add(f);
        if (l.isEmpty()) return; volverA = "inicio"; modo(l, "Lo marcado");
    }

    // ---------------- 2. convirtiendo ----------------

    private void tanda() {
        limpiar("tanda", Tanda.leyendo ? "Leyendo su librería (una sola vez)…" : "Convirtiendo…"); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cuerpo.setGravity(Gravity.CENTER); TextView n = t(Tanda.van + " de " + Tanda.total, 40, Color.BLACK, true); n.setGravity(Gravity.CENTER); cuerpo.addView(n);
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); b.setMax(Math.max(1, Tanda.total)); b.setProgress(Tanda.van); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(24)); p.setMargins(dp(30), dp(14), dp(30), dp(14)); cuerpo.addView(b, p);
        TextView a = t(Tanda.actual, 17, Color.BLACK, false); a.setGravity(Gravity.CENTER); cuerpo.addView(a);
        TextView q = t("Puede minimizar la app: sigue trabajando.", 15, 0xFF333333, false); q.setGravity(Gravity.CENTER); q.setPadding(0, dp(20), 0, 0); cuerpo.addView(q);
        abajo("⏹", "Parar", () -> { Tanda.parar = true; aviso("Termina este plano y para"); });
    }

    // ---------------- 3. resultado ----------------

    private void resultado() {
        limpiar("resultado", "Terminó"); LinearLayout l = lista(); int mon = 0, pie1 = 0, npl = 0, npe = 0, nd = 0; long pb = 0, pn = 0; for (Motor.Hecho h : Tanda.listos) { if (h.modo == Motor.PLANO) npl++; else npe++; if (h.dudas > 0) nd++; pb += h.pesoCrudo; pn += h.pesoDxf; } for (Motor.Hecho h : Tanda.listos) if (h.montaje && h.modo == Motor.PERFIL) { mon++; pie1 += h.perfiles + h.accesorios; }
        if (Tanda.leidos > 0) l.addView(parrafo("📚 Leí " + Tanda.leidos + " DWG de su librería: la app ya conoce " + Librero.cuantos(this) + " perfiles."));
        if (Tanda.listos.isEmpty() && Tanda.revisar.isEmpty()) { abajo("🏠", "Inicio", this::casa); return; }
        l.addView(t("✔ " + Tanda.listos.size() + (Tanda.listos.size() == 1 ? " plano listo" : " planos listos"), 24, VERDE, true));
        StringBuilder s = new StringBuilder(); s.append(npl).append(npl == 1 ? " plano de taller y " : " planos de taller y ").append(npe).append(npe == 1 ? " perfil.\n" : " perfiles.\n"); if (Tanda.cambiados > 0) s.append(Tanda.cambiados).append(Tanda.cambiados == 1 ? " no traía perfiles y pasó como Plano de taller.\n" : " no traían perfiles y pasaron como Plano de taller.\n"); int no = 0; for (String[] r : Tanda.revisar) if (r[2].isEmpty()) no++; if (no > 0) s.append(no).append(no == 1 ? " no se pudo convertir (está abajo).\n" : " no se pudieron convertir (están abajo).\n"); if (pb > pn && pn > 0) s.append("Con la basura pesaban ").append(Indice.peso(pb)).append("; quedaron en ").append(Indice.peso(pn)).append(".\n"); if (mon > 0) s.append(mon).append(mon == 1 ? " es montaje: sacó " : " son montajes: sacaron ").append(pie1).append(" piezas a Perfiles y Accesorios.\n"); if (Tanda.saltados > 0) s.append(Tanda.saltados).append(" ya estaban convertidos y no se tocaron.\n"); if (Tanda.van < Tanda.total) s.append("Paró en ").append(Tanda.van).append(" de ").append(Tanda.total).append(".\n");
        s.append("Quedaron en Descargas/MiBarra/ChpDwgDxf, en las carpetas «Planos» y «Perfiles»."); l.addView(parrafo(s.toString()));
        if (nd > 0) { l.addView(t("🏷 " + nd + (nd == 1 ? " plano con nombres por revisar" : " planos con nombres por revisar"), 20, 0xFFB45309, true)); for (Motor.Hecho h : Tanda.listos) if (h.dudas > 0) { LinearLayout f = fila(); f.setBackground(caja(0xFFFFE9A8, 0xFF999999, 8)); f.addView(t(Motor.base(h.dxf.getName()), 16, Color.BLACK, true), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t(h.dudas + (h.dudas == 1 ? " perfil ▸" : " perfiles ▸"), 15, Color.BLACK, true)); f.setOnClickListener(q -> { volverA = "resultado"; origen = h.dwg; irNombres = true; ver(h.dxf); }); l.addView(f); } }
        if (!Tanda.revisar.isEmpty()) {
            l.addView(t("⚠ " + Tanda.revisar.size() + " para revisar", 20, 0xFFB45309, true));
            for (String[] r : Tanda.revisar) { LinearLayout f = fila(); f.setOrientation(LinearLayout.VERTICAL); f.setGravity(Gravity.START); f.addView(t(r[0], 16, Color.BLACK, true)); f.addView(t(r[1], 14, Color.BLACK, false)); if (!r[2].isEmpty()) f.setOnClickListener(q -> { volverA = "resultado"; origen = new File(r[3]); ver(new File(r[2])); }); l.addView(f); }
        }
        if (!Tanda.listos.isEmpty()) l.addView(t("Los convertidos", 18, Color.BLACK, true)); int i = 0;
        for (Motor.Hecho h : Tanda.listos) { if (i++ > 300) break; LinearLayout f = fila(); TextView a = t(Motor.base(h.dxf.getName()), 16, Color.BLACK, true); f.addView(a, new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t(h.modo == Motor.PLANO ? "plano, " + Indice.peso(h.pesoDxf) + " ▸" : h.montaje ? "montaje, " + h.piezas + " piezas ▸" : Montaje.num(h.ancho) + " × " + Montaje.num(h.alto) + " mm ▸", 15, Color.BLACK, false)); f.setOnClickListener(q -> { volverA = "resultado"; origen = h.dwg; ver(h.dxf); }); l.addView(f); }
        abajo("🏠", "Inicio", this::casa); abajo("📁", "Convertidos", () -> archivos(Archivos.salida())); abajo("📐", "ChpWork", () -> chpwork(null));
    }

    // ---------------- 4. buscar en todo el celular, y los convertidos ----------------

    /** «Buscar» abre siempre con todos los lugares a la vista. */
    private void buscarTodo() { if (!permiso()) { casa(); return; } sel.clear(); boolean estaba = donde.equals("buscar"); if (bus == null) hacerBuscador(); bus.inicio(); if (!estaba) buscador(); }
    private void archivos(File c) { if (!permiso()) { casa(); return; } sel.clear(); boolean estaba = donde.equals("buscar"); if (bus == null) hacerBuscador(); bus.inicio(); bus.carpeta(c); if (!estaba) buscador(); }

    /** Vuelve a mostrar el buscador donde iba. */
    private void buscador() {
        if (oido != null) oido.parar(); if (!permiso()) { casa(); return; } if (bus == null) { hacerBuscador(); bus.inicio(); }
        limpiar("buscar", ""); sub.setVisibility(View.GONE); rayita.setVisibility(View.GONE); lv = null; campo = bus.campo; mic = bus.mic; cuerpo.setGravity(Gravity.TOP); cuerpo.addView(bus, new LinearLayout.LayoutParams(-1, -1)); bus.refrescar();
    }

    private void pieBuscar() {
        if (!donde.equals("buscar")) return; pie.removeAllViews(); abajo("📁", "Carpeta", () -> ir(principal())); abajo("🔍", "Buscar", this::buscarTodo); pie.getChildAt(1).setBackground(new android.graphics.drawable.InsetDrawable(caja(0xFFFFE9A8, 0, 8), dp(4)));
        abajo("🔄", Todo.andando() ? "Mirando…" : "Actualizar", () -> { if (Todo.andando()) return; bus.actualizar(() -> { Map<File, List<File>> m = new TreeMap<>(); for (Todo.Uno u : Todo.archivos()) if (esDwg(u.f) && u.peso > 100) m.computeIfAbsent(u.f.getParentFile(), k -> new ArrayList<>()).add(u.f); new Thread(() -> nuevo(Indice.de(m))).start(); }); pieBuscar(); });
        if (bus.enPropia()) abajo("📐", "ChpWork", () -> chpwork(null)); else abajo("➡", sel.isEmpty() ? "Convertir" : "Convertir " + sel.size(), this::convertirAqui);
    }

    private static boolean esDwg(File f) { return f.getName().toLowerCase().endsWith(".dwg") && !f.getPath().startsWith(Archivos.salida().getPath() + "/"); }

    private void hacerBuscador() {
        bus = new Buscador(this, pr, new Buscador.Casa() {
            @Override public void abrir(File f) { MainActivity.this.abrir(f); }
            @Override public void nube() { try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7); } catch (Exception e) { aviso("Este celular no tiene cómo abrir la nube"); } }
            @Override public void dictar() { MainActivity.this.dictar(); }
            @Override public File propia() { return Archivos.salida(); }
            @Override public Map<String, Integer> mios(File c) { Map<String, Integer> m = new java.util.HashMap<>(); for (Indice.Carpeta x : ind.hijas(c)) m.put(x.f.getName(), x.cuantos); return m; }
            @Override public String sigla() { return "DWG"; }
            @Override public void dibujo(ImageView v, File f, long peso, long fecha, Runnable falla) { boolean dxf = f.getName().toLowerCase().endsWith(".dxf"); File dx = dxf ? f : Motor.listo(MainActivity.this, f); Mini.poner(MainActivity.this, v, f, peso, fecha, dx == null ? f : dx, dx != null, h -> { if (!h) falla.run(); }); }
            @Override public boolean hecho(File f) { return esDwg(f) && Motor.listo(MainActivity.this, f) != null; }
            @Override public boolean marcable(File f) { return esDwg(f); }
            @Override public boolean marcado(File f) { return sel.contains(f.getPath()); }
            @Override public boolean hayMarcas() { return !sel.isEmpty(); }
            @Override public void marcar(File f) { if (!sel.remove(f.getPath())) sel.add(f.getPath()); bus.marcas(); pieBuscar(); }
            @Override public void cambio() { pieBuscar(); }
            /** Un DWG que llegó después de la última vez: queda en la lista sin tener que tocar Actualizar. */
            @Override public void vio(List<Todo.Uno> l) {
                Set<String> ya = null; boolean hubo = false; for (Todo.Uno u : l) if (u.peso > 100 && esDwg(u.f)) { if (ya == null) { ya = new HashSet<>(); for (Indice.Uno x : ind.en(u.f.getParentFile())) ya.add(x.f.getPath()); } if (ya.add(u.f.getPath())) { ind.todos.add(new Indice.Uno(u.f, u.peso, u.fecha)); hubo = true; } }
                if (hubo) { planos = ind.porCarpeta(); String t = ind.texto(); new Thread(() -> { try { Motor.escribir(new File(getFilesDir(), "lista.txt"), t); } catch (Exception ignored) { } }).start(); }
            }
        });
    }

    /** Un archivo tocado en el buscador: los planos se abren aquí; lo demás, con la app del celular. */
    private void abrir(File f) {
        if (!f.exists()) { aviso("Ese archivo ya no está. Toque Actualizar"); return; } String n = f.getName().toLowerCase();
        if (n.endsWith(".dwg")) { uno(f); volverA = "buscar"; return; } if (n.endsWith(".dxf")) { volverA = "buscar"; origen = null; ver(f); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Proveedor.prestar(f), Proveedor.clase(n)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (Exception e) { aviso("No hay una app para abrir ese archivo"); }
    }

    @Override protected void onActivityResult(int r, int s, Intent i) { super.onActivityResult(r, s, i); if (r == 7 && s == RESULT_OK && i != null && i.getData() != null) { recibir(new Intent(Intent.ACTION_VIEW, i.getData())); buscador(); volverA = "buscar"; } }

    // ---------------- 5. visor ----------------

    private void ver(File f) {
        AlertDialog e = espere("Abriendo…");
        new Thread(() -> { try { Montaje m = Motor.leer(f, Motor.base(f.getName())); if (m.piezas.isEmpty() && m.taller == null) throw new Exception("no trae piezas"); runOnUiThread(() -> { quitar(e); int du = 0; for (Bloque b : m.bloques) if (!b.duda.isEmpty()) du++; boolean ya = irNombres || (reciente != null && du > 0); irNombres = false; mostrar(f, m); if (ya) nombres(); }); } catch (Throwable t) { runOnUiThread(() -> { irNombres = false; quitar(e); aviso("No se pudo abrir: " + t.getMessage()); }); } }).start();
    }

    private void mostrar(File f, Montaje m) {
        String tit = m.nombre + (m.solo() ? " · " + medidas(m) : m.taller != null ? " · plano de taller" : " · montaje"); limpiar("visor", tit); abierto = f; abiertoM = m; visor = new VistaMontaje(this); visor.segundos = pr.getInt("seg", 5); visor.dib.conFondo = pr.getBoolean("fondo", false); if (m.solo()) visor.dib.perfilSolido = m.piezas.get(0).solido; visor.poner(m); boolean mio = f.getPath().startsWith(Archivos.salida().getPath() + "/"); if (reciente != null && f.equals(reciente.dxf)) aviso(pesos(reciente)); reciente = null; cuerpo.setGravity(Gravity.TOP);
        cuerpo.addView(visor, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ex = new LinearLayout(this); ex.setGravity(Gravity.CENTER); ex.setVisibility(View.GONE); cuerpo.addView(ex);
        visor.oyente = p -> { sub.setText(p == null ? tit : p.b.titulo() + (p.b.duda.isEmpty() ? "" : "  (? " + p.b.duda.toLowerCase() + ")")); ex.removeAllViews(); String g = p == null ? "" : m.agarre(p); boolean per = p != null && mio && p.b.tipo == Bloque.PERFIL; ex.setVisibility(g.isEmpty() && !per ? View.GONE : View.VISIBLE); ex.setPadding(dp(8), dp(4), dp(8), dp(4));
            if (per) { if (!m.solo()) ex.addView(chico("✎  Nombre", AZUL, () -> nombre(p.b, p))); if (m.taller == null) ex.addView(chico("🎨  Color", VERDE, () -> colores(f, m))); }
            if (!g.isEmpty()) { TextView t = t(g, 15, Color.BLACK, true); t.setPadding(dp(12), dp(8), dp(8), dp(8)); ex.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); TextView b = boton("Largo", AZUL, () -> largo(p, f, m)); b.setPadding(dp(16), dp(8), dp(16), dp(8)); ex.addView(b); } };
        abajo("🔍", "Zoom", () -> visor.zoom()); abajo("⛶", "Todo", () -> { String q = visor.todo(true); if (!q.isEmpty() && visor.elegida() == null) sub.setText(m.nombre + " · " + q); });
        if (!m.solo() && mio && conNombre(m) > 0) { int du = 0; for (Bloque b : m.bloques) if (!b.duda.isEmpty()) du++; abajo("🏷", du > 0 ? "Nombres " + du + "?" : "Nombres", this::nombres); if (du > 0) pie.getChildAt(pie.getChildCount() - 1).setBackground(new android.graphics.drawable.InsetDrawable(caja(0xFFFFE9A8, 0, 8), dp(4))); }
        if (mio && origen != null && origen.exists() && Motor.base(origen.getName()).equals(m.nombre)) { File o = origen; abajo("🔁", "Cambiar", () -> { String v = volverA; modo(java.util.Collections.singletonList(o), o.getName()); volverA = "visor"; }); }
        if (m.solo() && f.getPath().startsWith(Archivos.salida().getPath())) abajo("📏", "Pulgadas", () -> new AlertDialog.Builder(this).setTitle("¿Venía en pulgadas?").setMessage("Ahora mide " + medidas(m) + ".\nSi estaba dibujado en pulgadas, quedaría de " + Montaje.num((m.caja()[2] - m.caja()[0]) * 25.4) + " × " + Montaje.num((m.caja()[3] - m.caja()[1]) * 25.4) + " mm.").setPositiveButton("Pasar a milímetros", (a, b) -> { m.escala(25.4); guardar(f, m); mostrar(f, m); }).setNegativeButton("Así está bien", null).show());
        abajo("📐", "ChpWork", () -> chpwork(f));
    }

    private TextView chico(String s, int c, Runnable r) { TextView b = boton(s, c, r); b.setTextSize(15); b.setPadding(dp(14), dp(8), dp(14), dp(8)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(dp(5), 0, dp(5), 0); b.setLayoutParams(p); return b; }

    private void colores(File f, Montaje m) { visor.sostener(true); new AlertDialog.Builder(this).setTitle("Color del sólido").setItems(Dibujo.NOMBRES, (a, i) -> { for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL) { p.color = i; p.solido = m.solo(); } guardar(f, m); mostrar(f, m); }).setOnDismissListener(a -> { if (visor != null) visor.sostener(false); }).setNegativeButton("Dejar así", null).show(); }

    // ---------------- v1.3: los nombres de los perfiles ----------------

    private boolean irNombres;
    private static int conNombre(Montaje m) { int n = 0; for (Bloque b : m.bloques) if (b.tipo == Bloque.PERFIL && !b.anillos.isEmpty()) n++; return n; }

    private Bitmap dibujito(Bloque b, int w, int h) { Montaje m = new Montaje(); Pieza p = new Pieza(b, M.nada()); p.solido = true; m.piezas.add(p); double[] c = b.caja(); double e = Math.min((w - 12) / Math.max(0.1, c[2] - c[0]), (h - 12) / Math.max(0.1, c[3] - c[1])); Bitmap x = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Dibujo g = new Dibujo(); g.borde = 2.4f; g.fino = 1.2f; g.raya = 1; g.pintar(new Canvas(x), m, e, w / 2.0 - (c[0] + c[2]) / 2 * e, h / 2.0 + (c[1] + c[3]) / 2 * e); return x; }

    private void nombres() {
        Montaje m = abiertoM; if (m == null) return; limpiar("nombres", "Perfiles encontrados: " + conNombre(m)); LinearLayout l = lista(); List<Bloque> v = new ArrayList<>(); int du = 0; for (Bloque b : m.bloques) if (b.tipo == Bloque.PERFIL && !b.anillos.isEmpty()) { v.add(b); if (!b.duda.isEmpty()) du++; } v.sort((a, b) -> Boolean.compare(a.duda.isEmpty(), b.duda.isEmpty()));
        for (Bloque b : v) { LinearLayout f = fila(); boolean si = b.duda.isEmpty(); f.setBackground(caja(si ? Color.WHITE : 0xFFFFE9A8, Color.BLACK, 8)); ImageView im = new ImageView(this); im.setImageBitmap(dibujito(b, dp(84), dp(56))); f.addView(im, new LinearLayout.LayoutParams(dp(84), dp(56))); LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(dp(12), 0, dp(6), 0); f.addView(x, new LinearLayout.LayoutParams(0, -2, 1)); x.addView(t(b.nombre, 18, Color.BLACK, true)); double[] c = b.caja(); int n = m.cuantas(b); x.addView(t(si ? Montaje.num(c[2] - c[0]) + " × " + Montaje.num(c[3] - c[1]) + (n > 1 ? " · hay " + n : "") : b.duda, 14, Color.BLACK, false)); f.addView(t(si ? "✔" : "?", 24, si ? VERDE : Color.BLACK, true)); f.setOnClickListener(q -> nombre(b, null)); l.addView(f); }
        TextView no = t(du > 0 ? "Amarillo = revíselo usted. Toque uno para cambiarle el nombre." : "Toque uno para cambiarle el nombre.", 14, Color.BLACK, true); no.setPadding(0, dp(8), 0, dp(4)); l.addView(no);
        TextView g = boton("✔  Guardar nombres", AZUL, () -> { boolean hubo = false; for (Bloque b : m.bloques) if (!b.duda.isEmpty()) { b.duda = ""; hubo = true; } if (hubo) guardar(abierto, m); mostrar(abierto, m); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(dp(12), dp(4), dp(12), dp(8)); cuerpo.addView(g, p);
        abajo("👁", "Ver plano", () -> mostrar(abierto, m)); abajo("📚", "Librería", this::libreria); abajo("🏠", "Inicio", this::casa);
    }

    /** ¿Cómo se llama este perfil? p = la pieza que tocó en el plano, o null si vino de la lista. */
    private void nombre(Bloque b, Pieza p) {
        Montaje m = abiertoM; if (visor != null) visor.sostener(true); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(10), dp(16), dp(4)); ScrollView sc = new ScrollView(this); sc.addView(l);
        ImageView im = new ImageView(this); im.setImageBitmap(dibujito(b, dp(220), dp(120))); l.addView(im, new LinearLayout.LayoutParams(-1, dp(120))); double[] c = b.caja(); TextView me = t(Montaje.num(c[2] - c[0]) + " × " + Montaje.num(c[3] - c[1]) + " mm", 16, Color.BLACK, true); me.setGravity(Gravity.CENTER); l.addView(me);
        LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(0, dp(8), 0, dp(6)); EditText et = new EditText(this); et.setText(b.nombre); et.setSelection(b.nombre.length()); et.setTextSize(19); et.setTypeface(Typeface.DEFAULT_BOLD); et.setTextColor(Color.BLACK); et.setSingleLine(true); et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); et.setBackground(caja(Color.WHITE, Color.BLACK, 8)); et.setPadding(dp(10), dp(9), dp(10), dp(9)); f.addView(et, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mi = t("🎤", 21, Color.BLACK, false); mi.setGravity(Gravity.CENTER); mi.setContentDescription("Dictar el nombre"); mi.setBackground(caja(0xFFE3EEFB, Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(48), dp(46)); q.leftMargin = dp(6); f.addView(mi, q); l.addView(f); EditText ca = campo; TextView mc = mic; campo = et; mic = mi; mi.setOnClickListener(v -> dictar());
        Firma.Hallado h = Librero.buscar(this, m, b); if (!h.parecidos.isEmpty()) { l.addView(t("O escoja otro de la librería:", 15, Color.BLACK, true)); LinearLayout g = null; int k = 0; for (String n : h.parecidos) { if (k % 3 == 0) { g = new LinearLayout(this); l.addView(g); } TextView x = t(n, 14, Color.BLACK, true); x.setGravity(Gravity.CENTER); x.setSingleLine(true); x.setEllipsize(TextUtils.TruncateAt.MIDDLE); x.setPadding(dp(4), dp(10), dp(4), dp(10)); x.setBackground(caja(0xFFDFEAFA, Color.BLACK, 8)); LinearLayout.LayoutParams z = new LinearLayout.LayoutParams(0, -2, 1); z.setMargins(dp(3), dp(4), dp(3), dp(2)); g.addView(x, z); x.setOnClickListener(v -> { et.setText(n); et.setSelection(n.length()); }); k++; } while (k % 3 != 0) { g.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); k++; } }
        int cu = m.cuantas(b); CheckBox ch = new CheckBox(this); ch.setText("Cambiar todos los iguales (" + cu + ")"); ch.setTextSize(16); ch.setTextColor(Color.BLACK); ch.setChecked(true); if (p != null && cu > 1) l.addView(ch);
        AlertDialog a = new AlertDialog.Builder(this).setTitle("¿Cómo se llama este perfil?").setView(sc).setPositiveButton("✔ Guardar", null).setNegativeButton("Dejar así", null).create();
        a.setOnDismissListener(z -> { if (oido != null) oido.parar(); campo = ca; mic = mc; if (visor != null) visor.sostener(false); }); a.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = et.getText().toString().replaceAll("[|\\t\\n]+", " ").trim(); if (n.isEmpty()) { aviso("Escriba o dicte el nombre"); return; } boolean todos = p == null || cu < 2 || ch.isChecked(); Bloque x = b; String viejo = b.ref(); String suelta = m.taller == null ? Escritor.pieza(b, colorDe(m)) : "";
            if (!todos) { x = b.copia(); p.b = x; m.bloques.add(x); if (visor != null) visor.elegir(null); } x.nombre = ""; String u = n; for (int i = 2; m.bloque(u) != null; i++) u = n + " (" + i + ")"; x.nombre = u; x.duda = ""; if (todos) { Librero.aprender(this, x, n); if (m.taller == null) borrarSuelta(viejo, m, suelta); }
            guardar(abierto, m); boolean lis = donde.equals("nombres"); a.dismiss(); if (lis) nombres(); else mostrar(abierto, m); });
    }
    private static int colorDe(Montaje m) { for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL) return p.color; return 0; }
    /** La pieza suelta que había quedado con el nombre viejo (solo si es exactamente la que hizo la app). */
    private void borrarSuelta(String viejo, Montaje m, String t) { try { String n = Motor.limpio((viejo.startsWith("Pieza ") ? m.nombre + " " : "") + viejo); File f = new File(new File(abierto.getParentFile(), "Perfiles"), n + ".dxf"); if (f.exists() && Motor.texto(f).equals(t)) f.delete(); } catch (Exception ignored) { } }

    private static String medidas(Montaje m) { double[] c = m.caja(); return Montaje.num(c[2] - c[0]) + " × " + Montaje.num(c[3] - c[1]) + " mm"; }

    private void guardar(File f, Montaje m) { try { Motor.guardar(m, f, new Motor.Hecho()); } catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); } }

    /** El largo del tornillo: medidas comerciales. */
    private void largo(Pieza p, File f, Montaje m) {
        String[] n = {"3/8\"", "1/2\"", "3/4\"", "1\"", "1 1/4\"", "1 1/2\"", "2\"", "2 1/2\"", "3\""}; double[] mm = {9.5, 12.7, 19.1, 25.4, 31.8, 38.1, 50.8, 63.5, 76.2}; String[] q = new String[n.length]; for (int i = 0; i < n.length; i++) q[i] = n[i] + "   (" + Montaje.num(mm[i]) + " mm)";
        visor.sostener(true);
        new AlertDialog.Builder(this).setTitle("Largo de " + p.b.ref()).setItems(q, (a, i) -> { p.b.ponerCuerpo(mm[i], p.b.grueso); p.b.revisar = false; m.avisos.clear(); visor.dib.olvidar(p.b); guardar(f, m); visor.elegir(p); }).setOnDismissListener(a -> { if (visor != null) visor.sostener(false); }).setNegativeButton("Dejar así", null).show();
    }

    // ---------------- abrir en ChpWork ----------------

    private void chpwork(File f) {
        Intent i = f == null ? getPackageManager().getLaunchIntentForPackage("co.jose.miinventor") : new Intent(Intent.ACTION_VIEW).setPackage("co.jose.miinventor").setDataAndType(Proveedor.prestar(f), "application/dxf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { if (i == null) throw new Exception(); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
        catch (Exception e) { new AlertDialog.Builder(this).setMessage(f == null ? "ChpWork no está instalada. Instálela desde ChpApps." : "Para abrir el DXF de un toque necesita ChpWork v9.9 o más nueva. Actualícela desde ChpApps.").setPositiveButton("Entendido", null).show(); }
    }

    /** Un DWG o DXF tocado en el gestor de archivos, o enviado desde WhatsApp. */
    @SuppressWarnings("deprecation")
    private boolean recibir(Intent i) {
        if (i == null || i.getAction() == null) return false; Uri u = Intent.ACTION_VIEW.equals(i.getAction()) ? i.getData() : Intent.ACTION_SEND.equals(i.getAction()) ? (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM) : null; if (u == null) return false; i.setAction(null);
        casa(); if (!permiso()) { aviso("Primero dé el permiso y vuelva a tocar el archivo"); return true; }
        try {
            String n = null; if (ContentResolver.SCHEME_FILE.equals(u.getScheme())) n = new File(u.getPath()).getName(); else try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst()) n = c.getString(0); }
            if (n == null) n = "Plano.dwg"; n = Motor.limpio(n); String ex = n.toLowerCase(); if (!ex.endsWith(".dwg") && !ex.endsWith(".dxf")) { aviso("Ese archivo no es DWG ni DXF"); return true; }
            File d = new File(getCacheDir(), "recibido"); d.mkdirs(); File f = new File(d, n); try (InputStream in = getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(f)) { byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) o.write(b, 0, k); }
            volverA = "inicio"; if (ex.endsWith(".dxf")) { origen = null; ver(f); } else modo(java.util.Collections.singletonList(f), n);
        } catch (Exception e) { aviso("No se pudo leer el archivo"); }
        return true;
    }

    // ---------------- menú ----------------

    private void menu(View v) {
        PopupMenu p = new PopupMenu(this, v); int s = pr.getInt("seg", 5); boolean f = pr.getBoolean("fondo", false);
        p.getMenu().add(0, 6, 0, "☑  Marcar varias carpetas"); p.getMenu().add(0, 7, 0, "📁  Convertidos"); p.getMenu().add(0, 9, 0, "📚  Librería de perfiles"); p.getMenu().add(0, 8, 0, "📐  Abrir ChpWork"); p.getMenu().add(0, 1, 0, "⏱  Nombre y medidas: " + s + " segundos"); p.getMenu().add(0, 2, 0, (f ? "☑" : "☐") + "  Ver líneas del fondo (muros)"); p.getMenu().add(0, 3, 0, "🔄  Repetir todo lo marcado"); p.getMenu().add(0, 4, 0, "❓  Ayuda"); p.getMenu().add(0, 5, 0, "ℹ  Acerca de");
        p.setOnMenuItemClickListener(i -> {
            if (i.getItemId() == 1) { int[] q = {3, 5, 10, 20}; int k = 1; for (int j = 0; j < 4; j++) if (q[j] == s) k = j; new AlertDialog.Builder(this).setTitle("¿Cuánto dejo el nombre y las medidas?").setSingleChoiceItems(new String[]{"3 segundos", "5 segundos", "10 segundos", "20 segundos"}, k, (a, j) -> { pr.edit().putInt("seg", q[j]).apply(); if (visor != null) visor.segundos = q[j]; a.dismiss(); }).show(); }
            else if (i.getItemId() == 2) { pr.edit().putBoolean("fondo", !f).apply(); if (visor != null) { visor.dib.conFondo = !f; visor.invalidate(); } }
            else if (i.getItemId() == 6) { if (Tanda.corriendo) tanda(); else inicio(); } else if (i.getItemId() == 7) { if (Tanda.corriendo) tanda(); else archivos(Archivos.salida()); } else if (i.getItemId() == 8) chpwork(null); else if (i.getItemId() == 9) { if (permiso()) libreria(); }
            else if (i.getItemId() == 3) { if (Tanda.corriendo) aviso("Ya está convirtiendo"); else if (marcadas.isEmpty() || planos.isEmpty()) aviso("Primero marque sus carpetas en ☰ «Marcar varias carpetas»"); else convertirMarcadas(true); }
            else if (i.getItemId() == 4) texto("Ayuda", "1. Entre a la carpeta de sus DWG tocándola. La flecha azul ⬅ lo devuelve.\n\n2. «Imágenes» muestra los dibujos; «Lista» muestra nombre, peso y fecha. En la lista, toque el título para ordenar.\n\n3. Toque un plano y se abre en grande. Déjelo oprimido y queda marcado; después toque otros para marcarlos también.\n\n4. «Convertir» convierte toda la carpeta abierta, o solo los marcados, y le pregunta cómo:\n• Plano de taller: pasa con cotas, textos, achurados y rótulo, sin la basura. Solo pasan los layers prendidos.\n• Perfil: queda limpio, en sólido y con el color que escoja; las medidas salen al tocarlo.\nNo necesita internet y sus DWG no se tocan.\n\n5. «Buscar» muestra todos los lugares y todas las carpetas del celular. Escriba arriba, o dígalo con el micrófono 🎤, y busca en todo el celular: ALH 173, o solo 173.\n\n6. Si pasa archivos nuevos al celular, toque «Actualizar».\n\n7. El ✔ verde quiere decir que ya está convertido. Para ver sus DXF toque «Buscar» y luego «Convertidos» (la carpeta verde). Quedan en Descargas/MiBarra/ChpDwgDxf, en «Planos» y en «Perfiles», con las mismas carpetas y los mismos nombres.\n\n8. Si el plano es un montaje, cada pieza queda también suelta en Perfiles o en Accesorios.\n\n9. En el plano abierto, toque una pieza y le dice el nombre y las medidas. En un tornillo, «Largo» le cambia la medida.\n\n10. La app les pone el nombre a los perfiles comparándolos con su librería (☰ Librería de perfiles). Si no está segura, salen en amarillo en «Nombres». Toque uno para corregirlo; ella se acuerda para la próxima.\n\n11. «Cambiar» lo vuelve a convertir de la otra forma.");
            else texto("ChpDwg→Dxf " + VERSION, "Hecha para Chepe Gallego.\n\nLee los DWG con LibreDWG, un programa libre (licencia GPL v3). El código de esta app está en github.com/JoseCampos46/mi-barra.");
            return true; }); p.show();
    }

    private void texto(String a, String b) { new AlertDialog.Builder(this).setTitle(a).setMessage(b).setPositiveButton("Entendido", null).show(); }

    // ---------------- piezas de la pantalla ----------------

    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView v = new TextView(this); v.setText(s); v.setTextSize(z); v.setTextColor(c); if (n) v.setTypeface(Typeface.DEFAULT_BOLD); return v; }
    private TextView parrafo(String s) { TextView v = t(s, 16, Color.BLACK, false); v.setPadding(0, dp(8), 0, dp(14)); return v; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.2f), borde); return g; }
    private View linea() { View v = new View(this); v.setBackgroundColor(Color.BLACK); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1))); return v; }
    private LinearLayout lista() { cuerpo.setGravity(Gravity.TOP); ScrollView s = new ScrollView(this); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(12), dp(8), dp(12), dp(8)); s.addView(l); cuerpo.addView(s, new LinearLayout.LayoutParams(-1, 0, 1)); return l; }
    private LinearLayout fila() { LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(dp(8), dp(9), dp(8), dp(9)); f.setBackground(caja(Color.WHITE, 0xFF999999, 8)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(3), 0, dp(3)); f.setLayoutParams(p); return f; }
    private TextView boton(String s, int c, Runnable r) { TextView b = t(s, 17, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(c, 0, 9)); b.setPadding(dp(12), dp(12), dp(12), dp(12)); b.setOnClickListener(v -> r.run()); return b; }
    private void abajo(String ic, String n, Runnable r) { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER); TextView i = t(ic, 20, Color.BLACK, false), x = t(n, 13, Color.BLACK, true); i.setGravity(Gravity.CENTER); x.setGravity(Gravity.CENTER); b.addView(i); b.addView(x); b.setOnClickListener(v -> r.run()); pie.addView(b, new LinearLayout.LayoutParams(0, -1, 1)); }
    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private AlertDialog espere(String s) { return new AlertDialog.Builder(this).setMessage(s).setCancelable(false).show(); }
    private void quitar(AlertDialog e) { try { e.dismiss(); } catch (Exception ignored) { } }
}
