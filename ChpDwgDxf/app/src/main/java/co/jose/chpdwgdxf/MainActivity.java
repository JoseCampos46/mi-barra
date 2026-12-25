package co.jose.chpdwgdxf;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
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

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.VistaMontaje;

/** ChpDwg→Dxf: los planos DWG pasados a DXF limpio, por carpetas, sin internet. */
public class MainActivity extends Activity {
    static final String VERSION = "v1.1";
    private static final int AZUL = 0xFF0D47A1, VERDE = 0xFF2E7D32, GRISO = 0xFF555555;
    private float d;
    private LinearLayout raiz, cuerpo, pie;
    private TextView sub;
    private SharedPreferences pr;
    private Map<File, List<File>> planos = new TreeMap<>();
    private final Set<String> marcadas = new HashSet<>();
    private boolean buscando, buscado;
    // v1.1: el explorador de carpetas
    private Indice ind = new Indice(); private File aqui; private boolean detalles, desc, conBusca; private int orden; private String busca = ""; private final Set<String> sel = new HashSet<>(); private ListView lv; private int fila0, fila0y; private Oido oido; private TextView mic; private EditText campo;
    /** Pantallas: carpeta, inicio (marcar varias), tanda, resultado, archivos, visor. */
    private String donde = "carpeta", volverA = "inicio";
    private File carpeta, abierto;
    private VistaMontaje visor;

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
        sub = t("", 16, Color.BLACK, true); sub.setPadding(dp(14), dp(9), dp(14), dp(9)); raiz.addView(sub); raiz.addView(linea());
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
        if (donde.equals("visor")) { if (volverA.equals("archivos")) archivos(carpeta); else if (volverA.equals("resultado")) resultado(); else casa(); }
        else if (donde.equals("carpeta") && (conBusca || !sel.isEmpty())) { if (!sel.isEmpty()) sel.clear(); else { conBusca = false; busca = ""; } fila0 = 0; casa(); }
        else if (donde.equals("carpeta") && puedeSubir()) subir();
        else if (donde.equals("archivos") && carpeta != null && !carpeta.equals(Archivos.salida())) archivos(carpeta.getParentFile());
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

    private void limpiar(String que, String titulo) { donde = que; cuerpo.removeAllViews(); pie.removeAllViews(); visor = null; sub.setText(titulo); getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }

    /** Solo cuando él toca Actualizar (o la primera vez, que todavía no hay lista). */
    private void buscar() {
        if (buscando) return; if (!permiso()) { casa(); return; } buscando = true; boolean marcando = donde.equals("inicio"); if (marcando) inicio(); else casa();
        new Thread(() -> {
            Indice n = Indice.de(Archivos.buscar(this)); try { Motor.escribir(new File(getFilesDir(), "lista.txt"), n.texto()); } catch (Exception ignored) { }
            Set<String> a = new HashSet<>(), b = new HashSet<>(); for (Indice.Uno u : ind.todos) a.add(u.f.getPath()); for (Indice.Uno u : n.todos) b.add(u.f.getPath()); int nue = 0, men = 0; for (String x : b) if (!a.contains(x)) nue++; for (String x : a) if (!b.contains(x)) men++; int nn = nue, mm = men; boolean primera = ind.todos.isEmpty();
            runOnUiThread(() -> { if (isDestroyed()) return; buscando = false; buscado = true; ind = n; planos = n.porCarpeta(); if (donde.equals("inicio")) inicio(); else if (donde.equals("carpeta")) casa(); if (!primera) aviso(nn == 0 && mm == 0 ? "No hay archivos nuevos" : (nn > 0 ? (nn == 1 ? "Llegó " : "Llegaron ") + nn + (nn == 1 ? " archivo nuevo" : " archivos nuevos") : "") + (nn > 0 && mm > 0 ? " y " : "") + (mm > 0 ? mm + (mm == 1 ? " ya no está" : " ya no están") : "")); });
        }).start();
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
        List<Indice.Carpeta> car = conBusca ? ind.carpetas(busca) : ind.hijas(aqui); List<Indice.Uno> arch = conBusca ? ind.archivos(busca) : ind.en(aqui); if (!conBusca || orden != 0) ordenar(arch);
        // la fila de arriba: dónde está, o el buscador
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(8), dp(6), dp(8), dp(4)); cuerpo.addView(h);
        if (conBusca) {
            campo = new EditText(this); campo.setSingleLine(true); campo.setTextSize(17); campo.setTextColor(Color.BLACK); campo.setHint("Nombre de la carpeta o del perfil"); campo.setHintTextColor(0xFF666666); campo.setText(busca); campo.setSelection(busca.length()); campo.setBackground(caja(Color.WHITE, Color.BLACK, 8)); campo.setPadding(dp(10), dp(8), dp(10), dp(8)); campo.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); h.addView(campo, new LinearLayout.LayoutParams(0, dp(44), 1));
            mic = t("🎤", 20, Color.BLACK, false); mic.setGravity(Gravity.CENTER); mic.setContentDescription("Dictar"); mic.setBackground(caja(0xFFE3EEFB, Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(48), dp(44)); q.leftMargin = dp(6); h.addView(mic, q); mic.setOnClickListener(v -> dictar());
            TextView x = t("✕", 20, Color.BLACK, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Quitar la búsqueda"); x.setBackground(caja(Color.WHITE, Color.BLACK, 8)); LinearLayout.LayoutParams q2 = new LinearLayout.LayoutParams(dp(44), dp(44)); q2.leftMargin = dp(6); h.addView(x, q2); x.setOnClickListener(v -> { teclado(false); conBusca = false; busca = ""; sel.clear(); fila0 = 0; casa(); });
            campo.addTextChangedListener(new android.text.TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { } @Override public void onTextChanged(CharSequence s, int a, int b, int c) { } @Override public void afterTextChanged(android.text.Editable e) { busca = e.toString(); llenar(ind.carpetas(busca), ordenada(ind.archivos(busca))); } });
            campo.setOnEditorActionListener((v, a, e) -> { teclado(false); return true; });
        } else {
            boolean sube = puedeSubir(); if (sube) { TextView b = t("⬅", 20, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setContentDescription("Atrás"); b.setBackground(caja(AZUL, 0, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(48), dp(40)); q.rightMargin = dp(6); h.addView(b, q); b.setOnClickListener(v -> subir()); }
            TextView r = t(Archivos.corto(this, aqui).replace("/", " › "), 16, Color.BLACK, true); r.setSingleLine(true); r.setEllipsize(TextUtils.TruncateAt.START); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(10), 0, dp(10), 0); r.setBackground(caja(0xFFE3EEFB, Color.BLACK, 6)); h.addView(r, new LinearLayout.LayoutParams(0, dp(40), 1));
            if (rs.length > 1) { TextView m = t("💾", 18, Color.BLACK, false); m.setGravity(Gravity.CENTER); m.setContentDescription("Memoria o tarjeta"); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(dp(44), dp(40)); h.addView(m, q); m.setOnClickListener(v -> { String[] n = new String[rs.length]; for (int i = 0; i < n.length; i++) n[i] = i == 0 ? "Memoria del celular" : "Tarjeta " + (n.length > 2 ? i : ""); new AlertDialog.Builder(this).setTitle("¿Dónde busco?").setItems(n, (a, i) -> { if (ind.bajo(rs[i]).isEmpty()) aviso("Ahí no hay DWG"); else ir(rs[i]); }).show(); }); }
        }
        boolean ver = conBusca || !arch.isEmpty();
        if (ver) { LinearLayout g = new LinearLayout(this); g.setPadding(dp(8), dp(2), dp(8), dp(4)); for (int i = 0; i < 2; i++) { boolean de = i == 1, on = de == detalles; TextView b = t(de ? "☰  Detalles" : "▦  Imágenes", 16, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(on ? 0xFFFFE9A8 : Color.WHITE, Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, dp(38), 1); q.setMargins(dp(i * 4), 0, dp(4 - i * 4), 0); g.addView(b, q); b.setOnClickListener(v -> { if (detalles == de) return; detalles = de; pr.edit().putBoolean("detalles", de).apply(); fila0 = 0; casa(); }); } cuerpo.addView(g); }
        if (ver && detalles) { LinearLayout g = new LinearLayout(this); g.setPadding(dp(8), 0, dp(8), 0); String[] n = {"Nombre", "Peso", "Fecha"}; for (int i = 0; i < 3; i++) { int k = i; TextView b = t(n[i] + (orden == i ? desc ? " ▼" : " ▲" : ""), 15, Color.BLACK, true); b.setGravity(i == 0 ? Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL | Gravity.END); b.setPadding(i == 0 ? dp(56) : 0, 0, dp(6), 0); b.setBackgroundColor(0xFFE3EEFB); g.addView(b, i == 0 ? new LinearLayout.LayoutParams(0, dp(36), 1) : new LinearLayout.LayoutParams(dp(i == 1 ? 78 : 88), dp(36))); b.setOnClickListener(v -> { if (orden == k) desc = !desc; else { orden = k; desc = k != 0; } pr.edit().putInt("orden", orden).putBoolean("desc", desc).apply(); fila0 = 0; casa(); }); } cuerpo.addView(g); }
        lv = new ListView(this); lv.setDivider(null); lv.setSelector(android.R.color.transparent); lv.setPadding(dp(8), dp(2), dp(8), dp(4)); lv.setClipToPadding(false); lv.setFastScrollEnabled(true); cuerpo.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        lv.setOnScrollListener(new AbsListView.OnScrollListener() { @Override public void onScrollStateChanged(AbsListView v, int s) { if (s != SCROLL_STATE_IDLE && campo != null) teclado(false); } @Override public void onScroll(AbsListView v, int a, int b, int c) { } });
        int f0 = fila0, y0 = fila0y; llenar(car, arch); lv.setSelectionFromTop(f0, y0); pieCasa(); if (conBusca && busca.isEmpty()) { campo.requestFocus(); campo.postDelayed(() -> teclado(true), 200); }
    }

    private void pieCasa() {
        pie.removeAllViews(); abajo("📁", "Carpeta", () -> { conBusca = false; busca = ""; ir(principal()); }); abajo("🔍", "Buscar", () -> { conBusca = true; sel.clear(); fila0 = 0; casa(); }); abajo("🔄", buscando ? "Buscando…" : "Actualizar", this::buscar);
        abajo("➡", sel.isEmpty() ? "Convertir" : "Convertir " + sel.size(), this::convertirAqui);
    }

    private void teclado(boolean si) { android.view.inputmethod.InputMethodManager m = getSystemService(android.view.inputmethod.InputMethodManager.class); View v = campo != null ? campo : raiz; if (si) m.showSoftInput(v, 0); else m.hideSoftInputFromWindow(raiz.getWindowToken(), 0); }

    private void dictar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3); return; } teclado(false);
        if (oido == null) oido = new Oido(this, new Oido.Oyente() { @Override public void oyendo(boolean si) { if (mic != null) { mic.setBackground(caja(si ? 0xFF43C463 : 0xFFE3EEFB, Color.BLACK, 8)); if (si) sub.setText("Diga el nombre…"); } } @Override public void dijo(String s) { if (campo != null) { campo.setText(s); campo.setSelection(s.length()); } } @Override public void falla(String s) { aviso(s); } });
        oido.empezar();
    }

    private List<Indice.Uno> ordenada(List<Indice.Uno> l) { if (orden != 0) ordenar(l); return l; }
    private void ordenar(List<Indice.Uno> l) { l.sort((a, b) -> { int r = orden == 1 ? Long.compare(a.peso, b.peso) : orden == 2 ? Long.compare(a.fecha, b.fecha) : 0; if (r == 0) r = Indice.NATURAL.compare(a.f.getName(), b.f.getName()); return desc ? -r : r; }); }

    private void rotulo(int nc, int na) { sub.setText(!sel.isEmpty() ? (sel.size() == 1 ? "1 marcado" : sel.size() + " marcados") : conBusca ? (busca.trim().isEmpty() ? "Escriba o diga qué busca" : nc + na == 0 ? "No encontré «" + busca.trim() + "»" : (nc > 0 ? nc + (nc == 1 ? " carpeta" : " carpetas") : "") + (nc > 0 && na > 0 ? " y " : "") + (na > 0 ? na + (na == 1 ? " archivo" : " archivos") : "")) : na > 0 ? aqui.getName().replace("Download", "Descargas") + ": " + na + (na == 1 ? " archivo" : " archivos") : "Escoja la carpeta que quiere convertir"); }

    private void llenar(List<Indice.Carpeta> car, List<Indice.Uno> arch) {
        rotulo(car.size(), arch.size()); int col = detalles ? 1 : Math.max(2, Math.round(getResources().getDisplayMetrics().widthPixels / d / 190)); java.text.SimpleDateFormat fe = new java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.US);
        lv.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return car.size() + (arch.size() + col - 1) / col; }
            @Override public Object getItem(int i) { return i; }
            @Override public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int i) { return i < car.size() ? 0 : 1; }
            @Override public View getView(int i, View v, ViewGroup g) {
                if (i < car.size()) { LinearLayout f = v != null ? (LinearLayout) v : filaCarpeta(); Indice.Carpeta c = car.get(i); ((TextView) f.getChildAt(1)).setText(c.f.getName().equals("Download") ? "Descargas" : c.f.getName()); ((TextView) f.getChildAt(2)).setText(c.cuantos + " DWG  ▸"); f.setOnClickListener(q -> { teclado(false); conBusca = false; busca = ""; ir(c.f); }); return f; }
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
        File des = Archivos.destino(this, u.f.getParentFile()); boolean ya = Motor.alDia(this, u.f, des), si = sel.contains(u.f.getPath()); String nom = Motor.base(u.f.getName()); android.widget.FrameLayout m = (android.widget.FrameLayout) z.getChildAt(0); TextView no = (TextView) m.getChildAt(1); no.setText("");
        z.setBackground(new android.graphics.drawable.InsetDrawable(caja(si ? 0xFFFFE9A8 : Color.WHITE, si ? Color.BLACK : 0xFF777777, 6), detalles ? 0 : dp(2), dp(detalles ? 1 : 2), detalles ? 0 : dp(2), dp(detalles ? 1 : 2))); if (detalles) z.setPadding(dp(5), dp(5), dp(8), dp(5)); else z.setPadding(dp(9), dp(9), dp(9), dp(7));
        Mini.poner(this, (ImageView) m.getChildAt(0), u.f, u.peso, u.fecha, new File(des, nom + ".dxf"), ya, h -> no.setText(h ? "" : detalles ? "—" : "Sin imagen.\nSale al convertirlo"));
        android.text.SpannableString s = new android.text.SpannableString((si ? "☑ " : "") + nom + (ya ? " ✔" : "")); if (ya) s.setSpan(new android.text.style.ForegroundColorSpan(VERDE), s.length() - 1, s.length(), 0); ((TextView) z.getChildAt(1)).setText(s); z.setContentDescription(nom);
        if (detalles) { ((TextView) z.getChildAt(2)).setText(Indice.peso(u.peso)); ((TextView) z.getChildAt(3)).setText(fe.format(new java.util.Date(u.fecha))); }
        Runnable marcar = () -> { if (!sel.remove(u.f.getPath())) sel.add(u.f.getPath()); rotulo(nc, na); pieCasa(); ((BaseAdapter) lv.getAdapter()).notifyDataSetChanged(); };
        z.setOnClickListener(v -> { if (!sel.isEmpty()) { marcar.run(); return; } if (!u.f.exists()) { aviso("Ese archivo ya no está. Toque Actualizar"); return; } teclado(false); recordar(); uno(u.f); }); z.setOnLongClickListener(v -> { marcar.run(); return true; });
    }

    /** Los marcados o, si no marcó ninguno, toda la carpeta abierta. */
    private void convertirAqui() {
        if (Tanda.corriendo) { tanda(); return; } if (ind.todos.isEmpty()) return; List<File> todos = new ArrayList<>(), nue = new ArrayList<>(); String que;
        if (!sel.isEmpty()) { for (String p : sel) todos.add(new File(p)); que = "Los marcados"; } else if (conBusca) { for (Indice.Uno u : ind.archivos(busca)) todos.add(u.f); que = "Lo encontrado"; } else { for (Indice.Uno u : ind.bajo(aqui)) todos.add(u.f); que = Archivos.corto(this, aqui).replaceAll(".*/", ""); }
        todos.removeIf(f -> !f.exists()); if (todos.isEmpty()) { aviso("Primero busque algo para convertir"); return; } todos.sort((a, b) -> Indice.NATURAL.compare(a.getPath(), b.getPath())); for (File f : todos) if (!Motor.alDia(this, f, Archivos.destino(this, f.getParentFile()))) nue.add(f);
        int n = nue.size(), k = todos.size(); AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(que).setNegativeButton("Cancelar", null);
        if (n == 0) b.setMessage((k == 1 ? "Ya está convertido." : "Los " + k + " ya están convertidos.") + " ¿Lo repito?").setPositiveButton("Repetir", (x, y) -> dale(todos, 0));
        else { b.setMessage(n == k ? "¿Convierto " + (k == 1 ? "este plano?" : "estos " + k + " planos?") : "Son " + k + " planos y faltan " + n + " por convertir.").setPositiveButton(n == k ? "Convertir" : "Solo los " + n, (x, y) -> dale(nue, k - n)); if (n < k) b.setNeutralButton("Todos", (x, y) -> dale(todos, 0)); } b.show();
    }
    private void dale(List<File> l, int ya) { recordar(); sel.clear(); if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2); Tanda.empezar(this, l, ya); tanda(); }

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
            File k = e.getKey(), des = Archivos.destino(this, k); int n = 0; for (File f : e.getValue()) if (!Motor.alDia(this, f, des)) n++;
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
        String[] n = new String[l.size()]; File des = Archivos.destino(this, k); for (int i = 0; i < n.length; i++) n[i] = (Motor.alDia(this, l.get(i), des) ? "✔ " : "• ") + l.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Toque un plano para verlo").setItems(n, (a, i) -> uno(l.get(i))).setNegativeButton("Cerrar", null).show();
    }

    /** Un solo plano: se convierte (si hace falta) y se muestra de una vez. */
    private void uno(File f) {
        File des = Archivos.destino(this, f.getParentFile()); File x = new File(des, Motor.base(f.getName()) + ".dxf"); volverA = "inicio"; if (Motor.alDia(this, f, des)) { ver(x); return; } convertirUno(f, des);
    }

    private void convertirUno(File f, File des) {
        AlertDialog e = espere("Convirtiendo " + f.getName() + "…");
        new Thread(() -> { try { Motor.Hecho h = Motor.convertir(this, f, des); if (!f.getPath().startsWith(getCacheDir().getPath())) { Motor.anotar(this, f); Motor.guardarMemoria(this); } runOnUiThread(() -> { quitar(e); ver(h.dxf); }); }
            catch (Throwable t) { runOnUiThread(() -> { quitar(e); new AlertDialog.Builder(this).setTitle(f.getName()).setMessage("No se pudo convertir: " + (t.getMessage() == null ? t : t.getMessage())).setPositiveButton("Entendido", null).show(); }); } }).start();
    }

    private void convertirMarcadas(boolean repetir) {
        List<File> l = new ArrayList<>(); int ya = 0;
        for (Map.Entry<File, List<File>> e : planos.entrySet()) if (marcadas.contains(e.getKey().getPath())) { File des = Archivos.destino(this, e.getKey()); for (File f : e.getValue()) if (repetir || !Motor.alDia(this, f, des)) l.add(f); else ya++; }
        if (l.isEmpty()) return; if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2); Tanda.empezar(this, l, ya); tanda();
    }

    // ---------------- 2. convirtiendo ----------------

    private void tanda() {
        limpiar("tanda", "Convirtiendo…"); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cuerpo.setGravity(Gravity.CENTER); TextView n = t(Tanda.van + " de " + Tanda.total, 40, Color.BLACK, true); n.setGravity(Gravity.CENTER); cuerpo.addView(n);
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); b.setMax(Math.max(1, Tanda.total)); b.setProgress(Tanda.van); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(24)); p.setMargins(dp(30), dp(14), dp(30), dp(14)); cuerpo.addView(b, p);
        TextView a = t(Tanda.actual, 17, Color.BLACK, false); a.setGravity(Gravity.CENTER); cuerpo.addView(a);
        TextView q = t("Puede minimizar la app: sigue trabajando.", 15, 0xFF333333, false); q.setGravity(Gravity.CENTER); q.setPadding(0, dp(20), 0, 0); cuerpo.addView(q);
        abajo("⏹", "Parar", () -> { Tanda.parar = true; aviso("Termina este plano y para"); });
    }

    // ---------------- 3. resultado ----------------

    private void resultado() {
        limpiar("resultado", "Terminó"); LinearLayout l = lista(); int mon = 0, pie1 = 0; for (Motor.Hecho h : Tanda.listos) if (h.montaje) { mon++; pie1 += h.perfiles + h.accesorios; }
        l.addView(t("✔ " + Tanda.listos.size() + (Tanda.listos.size() == 1 ? " plano listo" : " planos listos"), 24, VERDE, true));
        StringBuilder s = new StringBuilder(); if (mon > 0) s.append(mon).append(mon == 1 ? " es montaje: sacó " : " son montajes: sacaron ").append(pie1).append(" piezas a Perfiles y Accesorios.\n"); if (Tanda.saltados > 0) s.append(Tanda.saltados).append(" ya estaban convertidos y no se tocaron.\n"); if (Tanda.van < Tanda.total) s.append("Paró en ").append(Tanda.van).append(" de ").append(Tanda.total).append(".\n");
        s.append("Quedaron en Descargas/MiBarra/ChpDwgDxf."); l.addView(parrafo(s.toString()));
        if (!Tanda.revisar.isEmpty()) {
            l.addView(t("⚠ " + Tanda.revisar.size() + " para revisar", 20, 0xFFB45309, true));
            for (String[] r : Tanda.revisar) { LinearLayout f = fila(); f.setOrientation(LinearLayout.VERTICAL); f.setGravity(Gravity.START); f.addView(t(r[0], 16, Color.BLACK, true)); f.addView(t(r[1], 14, Color.BLACK, false)); if (!r[2].isEmpty()) f.setOnClickListener(q -> { volverA = "resultado"; ver(new File(r[2])); }); l.addView(f); }
        }
        l.addView(t("Tamaños (ancho × alto)", 18, Color.BLACK, true)); int i = 0;
        for (Motor.Hecho h : Tanda.listos) { if (i++ > 300) break; LinearLayout f = fila(); TextView a = t(Motor.base(h.dxf.getName()), 16, Color.BLACK, true); f.addView(a, new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t(h.montaje ? "montaje, " + h.piezas + " piezas ▸" : Montaje.num(h.ancho) + " × " + Montaje.num(h.alto) + " mm ▸", 15, Color.BLACK, false)); f.setOnClickListener(q -> { volverA = "resultado"; ver(h.dxf); }); l.addView(f); }
        abajo("🏠", "Inicio", this::casa); abajo("📁", "Convertidos", () -> archivos(Archivos.salida())); abajo("📐", "ChpWork", () -> chpwork(null));
    }

    // ---------------- 4. convertidos ----------------

    private void archivos(File c) {
        carpeta = c; limpiar("archivos", c.equals(Archivos.salida()) ? "Convertidos" : c.getPath().substring(Archivos.salida().getPath().length() + 1)); LinearLayout l = lista(); File[] a = c.listFiles();
        if (a == null || a.length == 0) l.addView(parrafo("Todavía no hay planos convertidos aquí."));
        else { java.util.Arrays.sort(a, (x, y) -> x.isDirectory() != y.isDirectory() ? (x.isDirectory() ? -1 : 1) : x.getName().compareToIgnoreCase(y.getName()));
            for (File f : a) { if (!f.isDirectory() && !f.getName().endsWith(".dxf")) continue; LinearLayout q = fila(); q.addView(t(f.isDirectory() ? "📁  " : "📄  ", 20, Color.BLACK, false)); q.addView(t(f.isDirectory() ? f.getName() : Motor.base(f.getName()), 17, Color.BLACK, true), new LinearLayout.LayoutParams(0, -2, 1)); q.addView(t("▸", 18, AZUL, true)); q.setOnClickListener(z -> { if (f.isDirectory()) archivos(f); else { volverA = "archivos"; ver(f); } }); l.addView(q); } }
        abajo("🏠", "Inicio", this::casa); if (!c.equals(Archivos.salida())) abajo("⬆", "Subir", () -> archivos(c.getParentFile())); abajo("📐", "ChpWork", () -> chpwork(null));
    }

    // ---------------- 5. visor ----------------

    private void ver(File f) {
        AlertDialog e = espere("Abriendo…");
        new Thread(() -> { try { Montaje m = Motor.leer(f, Motor.base(f.getName())); if (m.piezas.isEmpty()) throw new Exception("no trae piezas"); runOnUiThread(() -> { quitar(e); mostrar(f, m); }); } catch (Throwable t) { runOnUiThread(() -> { quitar(e); aviso("No se pudo abrir: " + t.getMessage()); }); } }).start();
    }

    private void mostrar(File f, Montaje m) {
        String tit = m.nombre + (m.solo() ? " · " + medidas(m) : " · montaje"); limpiar("visor", tit); abierto = f; visor = new VistaMontaje(this); visor.segundos = pr.getInt("seg", 5); visor.dib.conFondo = pr.getBoolean("fondo", false); if (m.solo()) visor.dib.perfilSolido = false; visor.poner(m); cuerpo.setGravity(Gravity.TOP);
        cuerpo.addView(visor, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout ex = new LinearLayout(this); ex.setGravity(Gravity.CENTER); ex.setVisibility(View.GONE); cuerpo.addView(ex);
        visor.oyente = p -> { sub.setText(p == null ? tit : p.b.titulo()); ex.removeAllViews(); String g = p == null ? "" : m.agarre(p); ex.setVisibility(g.isEmpty() ? View.GONE : View.VISIBLE);
            if (!g.isEmpty()) { TextView t = t(g, 15, Color.BLACK, true); t.setPadding(dp(12), dp(8), dp(8), dp(8)); ex.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); TextView b = boton("Largo", AZUL, () -> largo(p, f, m)); b.setPadding(dp(16), dp(8), dp(16), dp(8)); ex.addView(b); } };
        abajo("🔍", "Zoom", () -> visor.zoom()); abajo("⛶", "Todo", () -> { String q = visor.todo(true); if (!q.isEmpty() && visor.elegida() == null) sub.setText(m.nombre + " · " + q); });
        if (m.solo() && f.getPath().startsWith(Archivos.salida().getPath())) abajo("📏", "Pulgadas", () -> new AlertDialog.Builder(this).setTitle("¿Venía en pulgadas?").setMessage("Ahora mide " + medidas(m) + ".\nSi estaba dibujado en pulgadas, quedaría de " + Montaje.num((m.caja()[2] - m.caja()[0]) * 25.4) + " × " + Montaje.num((m.caja()[3] - m.caja()[1]) * 25.4) + " mm.").setPositiveButton("Pasar a milímetros", (a, b) -> { m.escala(25.4); guardar(f, m); mostrar(f, m); }).setNegativeButton("Así está bien", null).show());
        abajo("📐", "ChpWork", () -> chpwork(f));
    }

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
        Intent i = f == null ? getPackageManager().getLaunchIntentForPackage("co.jose.miinventor") : new Intent(Intent.ACTION_VIEW).setPackage("co.jose.miinventor").setDataAndType(Proveedor.de(f), "application/dxf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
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
            volverA = "inicio"; if (ex.endsWith(".dxf")) ver(f); else convertirUno(f, Archivos.salida());
        } catch (Exception e) { aviso("No se pudo leer el archivo"); }
        return true;
    }

    // ---------------- menú ----------------

    private void menu(View v) {
        PopupMenu p = new PopupMenu(this, v); int s = pr.getInt("seg", 5); boolean f = pr.getBoolean("fondo", false);
        p.getMenu().add(0, 6, 0, "☑  Marcar varias carpetas"); p.getMenu().add(0, 7, 0, "📁  Convertidos"); p.getMenu().add(0, 8, 0, "📐  Abrir ChpWork"); p.getMenu().add(0, 1, 0, "⏱  Nombre y medidas: " + s + " segundos"); p.getMenu().add(0, 2, 0, (f ? "☑" : "☐") + "  Ver líneas del fondo (muros)"); p.getMenu().add(0, 3, 0, "🔄  Repetir todo lo marcado"); p.getMenu().add(0, 4, 0, "❓  Ayuda"); p.getMenu().add(0, 5, 0, "ℹ  Acerca de");
        p.setOnMenuItemClickListener(i -> {
            if (i.getItemId() == 1) { int[] q = {3, 5, 10, 20}; int k = 1; for (int j = 0; j < 4; j++) if (q[j] == s) k = j; new AlertDialog.Builder(this).setTitle("¿Cuánto dejo el nombre y las medidas?").setSingleChoiceItems(new String[]{"3 segundos", "5 segundos", "10 segundos", "20 segundos"}, k, (a, j) -> { pr.edit().putInt("seg", q[j]).apply(); if (visor != null) visor.segundos = q[j]; a.dismiss(); }).show(); }
            else if (i.getItemId() == 2) { pr.edit().putBoolean("fondo", !f).apply(); if (visor != null) { visor.dib.conFondo = !f; visor.invalidate(); } }
            else if (i.getItemId() == 6) { if (Tanda.corriendo) tanda(); else inicio(); } else if (i.getItemId() == 7) { if (Tanda.corriendo) tanda(); else archivos(Archivos.salida()); } else if (i.getItemId() == 8) chpwork(null);
            else if (i.getItemId() == 3) { if (Tanda.corriendo) aviso("Ya está convirtiendo"); else if (marcadas.isEmpty() || planos.isEmpty()) aviso("Primero marque sus carpetas en ☰ «Marcar varias carpetas»"); else convertirMarcadas(true); }
            else if (i.getItemId() == 4) texto("Ayuda", "1. Entre a la carpeta de sus DWG tocándola. La flecha azul ⬅ lo devuelve.\n\n2. «Imágenes» muestra los dibujos; «Detalles» muestra nombre, peso y fecha. En Detalles, toque el título para ordenar.\n\n3. Toque un plano y se abre en grande. Déjelo oprimido y queda marcado; después toque otros para marcarlos también.\n\n4. «Convertir» convierte toda la carpeta abierta, o solo los marcados. No necesita internet y sus DWG no se tocan.\n\n5. «Buscar» encuentra por nombre o por número: ALH 173, o solo 173. Con el micrófono 🎤 lo puede decir.\n\n6. Si pasa archivos nuevos al celular, toque «Actualizar».\n\n7. El ✔ verde quiere decir que ya está convertido. Los DXF quedan en Descargas/MiBarra/ChpDwgDxf, con las mismas carpetas y los mismos nombres.\n\n8. Si el plano es un montaje, cada pieza queda también suelta en Perfiles o en Accesorios.\n\n9. En el plano abierto, toque una pieza y le dice el nombre y las medidas. En un tornillo, «Largo» le cambia la medida.");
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
