package co.jose.chpbuscar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Environment;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import co.jose.chpdwgdxf.R;

/**
 * El buscador igual para todas las apps Chp: todos los lugares del celular, todas las carpetas, y cada archivo como se debe ver
 * (fotos, dibujos y videos en imagen o en lista; la música siempre en lista). Cada app solo dice qué hace con el archivo escogido.
 */
public final class Buscador extends LinearLayout {
    /** Lo que pone cada app. */
    public interface Casa {
        void abrir(File f);
        void nube();
        void dictar();
        /** La carpeta de lo que esta app produce. */
        File propia();
        /** Carpeta → cuántos archivos de los de esta app tiene adentro, contando las de más adentro. */
        Map<String, Integer> mios(File carpeta);
        String sigla();
        void dibujo(ImageView v, File f, long peso, long fecha, Runnable falla);
        boolean hecho(File f);
        boolean marcable(File f);
        boolean marcado(File f);
        boolean hayMarcas();
        void marcar(File f);
        /** Cambió lo que se está mirando. */
        void cambio();
        void vio(List<Todo.Uno> l);
    }

    private static final int INICIO = 0, RAICES = 1, CARPETA = 2, TIPO = 3, RECIENTES = 4;
    private static final class Lugar { final int que, tipo; final File f; int pos, y; String q = ""; Lugar(int q, int t, File f) { que = q; tipo = t; this.f = f; } }

    private final Activity a; private final Casa casa; private final SharedPreferences pr; private final float d; private final SimpleDateFormat fe = new SimpleDateFormat("dd/MM/yy", Locale.US);
    private final Deque<Lugar> camino = new ArrayDeque<>(); private Lugar aqui = new Lugar(INICIO, 0, null);
    private final LinearLayout zona; public final EditText campo; public final TextView mic; private final TextView borrar;
    private ListView lv; private String busca = ""; private int turno; private boolean lista, callado, espero; private int orden = -1; private boolean baja;
    private List<Todo.Uno> hay = new ArrayList<>();
    private final Runnable buscarYa = this::pintar;

    public Buscador(Activity a, SharedPreferences pr, Casa c) {
        super(a); this.a = a; this.pr = pr; casa = c; d = getResources().getDisplayMetrics().density; lista = pr.getBoolean("detalles", false); setOrientation(VERTICAL); setBackgroundColor(Color.WHITE);
        setFocusable(true); setFocusableInTouchMode(true);   // para que el teclado salga solo cuando él toca el cuadro
        LinearLayout h = new LinearLayout(a); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(10), dp(9), dp(10), dp(8)); addView(h);
        FrameLayout m = new FrameLayout(a); h.addView(m, new LayoutParams(0, dp(48), 1));
        campo = new EditText(a); campo.setSingleLine(true); campo.setTextSize(17); campo.setTextColor(Color.BLACK); campo.setHintTextColor(0xFF444444); campo.setBackground(caja(Color.WHITE, Color.BLACK, 9)); campo.setPadding(dp(12), 0, dp(44), 0); campo.setImeOptions(EditorInfo.IME_ACTION_SEARCH); m.addView(campo, new FrameLayout.LayoutParams(-1, -1));
        borrar = t("✕", 19, Color.BLACK, true); borrar.setGravity(Gravity.CENTER); borrar.setContentDescription("Borrar lo escrito"); borrar.setVisibility(GONE); m.addView(borrar, new FrameLayout.LayoutParams(dp(44), -1, Gravity.END)); borrar.setOnClickListener(v -> campo.setText(""));
        mic = t("🎤", 21, Color.BLACK, false); mic.setGravity(Gravity.CENTER); mic.setContentDescription("Dictar"); mic.setBackground(caja(0xFFE3EEFB, Color.BLACK, 9)); LayoutParams q = new LayoutParams(dp(50), dp(48)); q.leftMargin = dp(8); h.addView(mic, q); mic.setOnClickListener(v -> casa.dictar());
        zona = new LinearLayout(a); zona.setOrientation(VERTICAL); addView(zona, new LayoutParams(-1, 0, 1));
        campo.addTextChangedListener(new TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { } @Override public void onTextChanged(CharSequence s, int x, int y, int z) { } @Override public void afterTextChanged(Editable e) { if (callado) return; busca = e.toString(); borrar.setVisibility(busca.isEmpty() ? GONE : VISIBLE); removeCallbacks(buscarYa); postDelayed(buscarYa, busca.isEmpty() ? 0 : 180); } });
        campo.setOnEditorActionListener((v, i, e) -> { teclado(); return true; });
    }

    // ---------------- lo que le pide la app ----------------

    /** Todos los lugares a la vista. */
    public void inicio() { camino.clear(); aqui = new Lugar(INICIO, 0, null); limpio(); pintar(); }
    public void carpeta(File f) { if (aqui.f == null || !aqui.f.equals(f)) { if (aqui.que != INICIO) camino.push(aqui); aqui = new Lugar(CARPETA, 0, f); } limpio(); pintar(); }
    public void refrescar() { recordar(); pintar(); }
    /** Vuelve a mirar todo el celular. */
    public void actualizar(Runnable fin) { Todo.leer(a, true, () -> { if (isAttachedToWindow()) refrescar(); fin.run(); }); recordar(); if (aqui.que == INICIO || buscando()) pintar(); }
    public boolean enPropia() { File p = casa.propia(); return !buscando() && aqui.f != null && (aqui.f.equals(p) || aqui.f.getPath().startsWith(p.getPath() + "/")); }
    public String nombre() { return buscando() ? "Lo encontrado" : aqui.que == TIPO ? titulo(aqui.tipo) : aqui.f == null ? "" : corto(aqui.f); }
    /** Los archivos de esta app en lo que él está mirando; en una carpeta, también los de más adentro. */
    public List<File> mios() {
        List<File> l = new ArrayList<>(); if (!buscando() && aqui.que == CARPETA && aqui.f != null) { String p = aqui.f.getPath() + "/"; java.util.LinkedHashSet<File> s = new java.util.LinkedHashSet<>(); for (Todo.Uno u : hay) if (casa.marcable(u.f)) s.add(u.f); for (Todo.Uno u : Todo.archivos()) if (u.tipo == Todo.DIBUJO && u.f.getPath().startsWith(p) && casa.marcable(u.f)) s.add(u.f); l.addAll(s); }
        else if (buscando() || aqui.que == TIPO) for (Todo.Uno u : hay) if (casa.marcable(u.f)) l.add(u.f); return l;
    }
    public boolean atras() { teclado(); if (buscando()) { campo.setText(""); return true; } if (aqui.que == INICIO) return false; if (camino.isEmpty()) aqui = new Lugar(INICIO, 0, null); else aqui = camino.pop(); limpio(); if (!aqui.q.isEmpty()) { callado = true; campo.setText(aqui.q); callado = false; busca = aqui.q; aqui.q = ""; borrar.setVisibility(VISIBLE); } pintar(); return true; }
    public void marcas() { if (lv != null) ((BaseAdapter) lv.getAdapter()).notifyDataSetChanged(); }
    public void teclado() { campo.clearFocus(); a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0); }

    private void ir(Lugar l) { teclado(); recordar(); aqui.q = busca; camino.push(aqui); aqui = l; limpio(); pintar(); }
    private void limpio() { removeCallbacks(buscarYa); callado = true; campo.setText(""); callado = false; busca = ""; borrar.setVisibility(GONE); orden = -1; }
    private boolean buscando() { return !busca.trim().isEmpty(); }
    private void recordar() { if (lv != null && lv.getChildCount() > 0 && !buscando()) { aqui.pos = lv.getFirstVisiblePosition(); aqui.y = lv.getChildAt(0).getTop(); } }

    // ---------------- pantallas ----------------

    private void pintar() {
        int yo = ++turno; zona.removeAllViews(); lv = null; hay = new ArrayList<>(); int tipo = aqui.que == TIPO ? aqui.tipo : 0; campo.setHint(tipo == Todo.IMAGEN ? "Buscar imagen" : tipo == Todo.VIDEO ? "Buscar video" : tipo == Todo.AUDIO ? "Buscar disco" : tipo == Todo.DIBUJO ? "Buscar dibujo" : tipo == Todo.DOCUMENTO ? "Buscar documento" : "Nombre de carpeta o archivo");
        if (!Todo.listo() && !espero) { espero = true; Todo.leer(a, false, () -> { espero = false; if (isAttachedToWindow() && (buscando() || aqui.que == INICIO || aqui.que == TIPO || aqui.que == RECIENTES)) { recordar(); pintar(); } }); }
        if (buscando()) { encontrados(tipo); casa.cambio(); return; }
        if (aqui.que == INICIO) { lugares(); casa.cambio(); return; }
        franja(ruta(), true);
        if (aqui.que == RAICES) { List<Todo.Uno> l = new ArrayList<>(); for (File r : Todo.raices(a)) { Todo.Uno u = new Todo.Uno(r, 0, 0, Todo.CARPETA); String[] q = r.list(); u.adentro = q == null ? -1 : q.length; l.add(u); } mostrar(l); }
        else if (aqui.que == CARPETA) {
            File f = aqui.f; ProgressBar b = new ProgressBar(a); LayoutParams p = new LayoutParams(dp(40), dp(40)); p.gravity = Gravity.CENTER_HORIZONTAL; p.topMargin = dp(20); b.setVisibility(INVISIBLE); b.postDelayed(() -> b.setVisibility(VISIBLE), 250); zona.addView(b, p);
            new Thread(() -> { List<Todo.Uno> l = Todo.en(f); post(() -> { if (yo != turno) return; zona.removeView(b); if (l == null || l.isEmpty()) { nota(f.equals(casa.propia()) ? "Todavía no hay planos convertidos.\n\n1. Toque Carpeta, abajo.\n2. Entre a la carpeta de sus DWG.\n3. Toque Convertir." : l == null ? (f.exists() ? "Android no deja mirar esta carpeta." : f.equals(casa.propia()) ? "" : "Esta carpeta ya no está.") : "Esta carpeta está vacía."); casa.cambio(); return; } casa.vio(l); mostrar(l); casa.cambio(); }); }).start();
        } else {
            if (!Todo.listo()) { revisando(); casa.cambio(); return; } List<Todo.Uno> l = new ArrayList<>(); String p = casa.propia().getPath() + "/";
            for (Todo.Uno u : Todo.archivos()) if (aqui.que == RECIENTES ? u.tipo != Todo.OTRO : u.tipo == aqui.tipo && !(aqui.tipo == Todo.DIBUJO && u.f.getPath().startsWith(p))) l.add(u);
            if (aqui.que == RECIENTES) { l.sort((x, y) -> Long.compare(y.fecha, x.fecha)); if (l.size() > 200) l = new ArrayList<>(l.subList(0, 200)); }
            if (l.isEmpty()) nota("No encontré " + titulo(aqui.tipo).toLowerCase(Locale.ROOT) + " en el celular."); else mostrar(l);
        }
        casa.cambio();
    }

    private void revisando() { LinearLayout l = new LinearLayout(a); l.setOrientation(VERTICAL); l.setGravity(Gravity.CENTER_HORIZONTAL); l.setPadding(dp(16), dp(24), dp(16), 0); l.addView(new ProgressBar(a)); TextView n = t("", 17, Color.BLACK, true); n.setGravity(Gravity.CENTER); n.setPadding(0, dp(12), 0, 0); l.addView(n); zona.addView(l); int yo = turno; new Runnable() { @Override public void run() { if (yo != turno) return; n.setText("Mirando todo el celular…\n" + Todo.van() + " archivos"); postDelayed(this, 250); } }.run(); }
    private void nota(String s) { TextView n = t(s, 17, Color.BLACK, false); n.setPadding(dp(16), dp(18), dp(16), dp(10)); zona.addView(n); }

    /** La franja azul: Atrás y dónde está. */
    private void franja(String s, boolean atras) {
        LinearLayout f = new LinearLayout(a); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackgroundColor(0xFFE3EEFB); f.setPadding(dp(4), 0, dp(10), 0);
        if (atras) { TextView b = t("←  Atrás", 16, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setPadding(dp(10), 0, dp(14), 0); b.setOnClickListener(v -> atras()); f.addView(b, new LayoutParams(-2, dp(42))); }
        TextView r = t(s, 16, Color.BLACK, true); r.setSingleLine(true); r.setEllipsize(TextUtils.TruncateAt.START); r.setGravity(Gravity.CENTER_VERTICAL); if (!atras) r.setPadding(dp(10), 0, 0, 0); f.addView(r, new LayoutParams(0, dp(42), 1)); zona.addView(f);
    }

    private String ruta() { return aqui.que == RAICES ? "Todo el celular" : aqui.que == RECIENTES ? "Recientes" : aqui.que == TIPO ? (aqui.tipo == Todo.IMAGEN ? "Todas las imágenes" : aqui.tipo == Todo.VIDEO ? "Todos los videos" : aqui.tipo == Todo.AUDIO ? "Toda la música" : aqui.tipo == Todo.DIBUJO ? "Todos los dibujos" : "Todos los documentos") : lindo(aqui.f); }
    private String lindo(File f) {
        String p = f.getPath(), c = casa.propia().getPath(); if (p.equals(c)) return "Convertidos"; if (p.startsWith(c + "/")) return "Convertidos › " + p.substring(c.length() + 1).replace("/", " › ");
        String r = Environment.getExternalStorageDirectory().getPath(); if (p.equals(r)) return "Todo el celular"; p = p.startsWith(r + "/") ? p.substring(r.length() + 1) : p.replaceFirst("^/storage/[^/]+", "Tarjeta"); return p.replaceFirst("^Download(?=/|$)", "Descargas").replace("/", " › ");
    }
    private String corto(File f) { String s = lindo(f); return s.substring(s.lastIndexOf('›') + 1).trim(); }
    private static String titulo(int t) { return t == Todo.IMAGEN ? "Imágenes" : t == Todo.VIDEO ? "Videos" : t == Todo.AUDIO ? "Música" : t == Todo.DIBUJO ? "Dibujos" : t == Todo.DOCUMENTO ? "Documentos" : "archivos"; }

    // ---------------- 1. todos los lugares ----------------

    private void lugares() {
        int[] n = new int[6]; boolean si = Todo.listo(); if (si) { String p = casa.propia().getPath() + "/"; for (Todo.Uno u : Todo.archivos()) if (!(u.tipo == Todo.DIBUJO && u.f.getPath().startsWith(p))) n[u.tipo]++; SharedPreferences.Editor e = pr.edit(); for (int i = 1; i < 6; i++) e.putInt("hay" + i, n[i]); e.apply(); } else for (int i = 1; i < 6; i++) n[i] = pr.getInt("hay" + i, -1);
        ScrollView s = new ScrollView(a); LinearLayout g = new LinearLayout(a); g.setOrientation(VERTICAL); g.setPadding(dp(4), dp(4), dp(4), dp(6)); s.addView(g); zona.addView(s, new LayoutParams(-1, 0, 1));
        File bajadas = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS); List<File> rs = Todo.raices(a); Integer mb = casa.mios(rs.get(0)).get(bajadas.getName());
        List<View> l = new ArrayList<>();
        l.add(lugar(R.drawable.bq_todo, "Todo el celular", espacio(), () -> ir(rs.size() > 1 ? new Lugar(RAICES, 0, null) : new Lugar(CARPETA, 0, rs.get(0)))));
        l.add(lugar(R.drawable.bq_descargas, "Descargas", mb == null ? "" : mb + " " + casa.sigla(), () -> ir(new Lugar(CARPETA, 0, bajadas))));
        l.add(lugar(R.drawable.bq_recientes, "Recientes", "lo último", () -> ir(new Lugar(RECIENTES, 0, null))));
        l.add(tipo(R.drawable.bq_imagenes, "Imágenes", Todo.IMAGEN, n)); l.add(tipo(R.drawable.bq_audio, "Audio", Todo.AUDIO, n)); l.add(tipo(R.drawable.bq_videos, "Videos", Todo.VIDEO, n)); l.add(tipo(R.drawable.bq_documentos, "Documentos", Todo.DOCUMENTO, n));
        l.add(lugar(R.drawable.bq_nube, "Nube", "Google Drive", casa::nube)); l.add(lugar(R.drawable.bq_convertidos, "Convertidos", "sus DXF", () -> ir(new Lugar(CARPETA, 0, casa.propia())))); l.add(tipo(R.drawable.bq_dibujos, "Dibujos", Todo.DIBUJO, n));
        int col = Math.max(3, Math.round(getResources().getDisplayMetrics().widthPixels / d / 140)); LinearLayout f = null; int filas = (l.size() + col - 1) / col, alto = Math.max(dp(110), Math.min(dp(150), (getResources().getDisplayMetrics().heightPixels - dp(262)) / filas));   // que quepan todos sin tener que bajar
        for (int i = 0; i < l.size(); i++) { if (i % col == 0) { f = new LinearLayout(a); g.addView(f, new LayoutParams(-1, alto)); } f.addView(l.get(i), new LayoutParams(0, -1, 1)); }
        while (f != null && f.getChildCount() < col) f.addView(new View(a), new LayoutParams(0, 1, 1));
    }
    private View tipo(int ic, String n, int t, int[] c) { return lugar(ic, n, c[t] < 0 ? "contando…" : c[t] + "", () -> ir(new Lugar(TIPO, t, null))); }
    private View lugar(int ic, String n, String s, Runnable r) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(VERTICAL); c.setGravity(Gravity.CENTER); c.setPadding(dp(2), dp(8), dp(2), dp(8)); ImageView i = new ImageView(a); i.setImageResource(ic); c.addView(i, new LayoutParams(dp(58), dp(58)));
        TextView x = t(n, 15, Color.BLACK, true); x.setGravity(Gravity.CENTER); x.setPadding(0, dp(5), 0, 0); c.addView(x); TextView y = t(s, 13, Color.BLACK, false); y.setGravity(Gravity.CENTER); c.addView(y); c.setContentDescription(n); c.setOnClickListener(v -> r.run()); return c;
    }
    private static String espacio() { try { StatFs s = new StatFs(Environment.getDataDirectory().getPath()); double t = s.getTotalBytes() / 1e9; int g = 8; while (g < t) g *= 2; return Math.round(g - s.getAvailableBytes() / 1e9) + " de " + g + " GB"; } catch (Exception e) { return ""; } }

    // ---------------- 3. lo que encontró por el nombre ----------------

    private void encontrados(int tipo) {
        franja(tipo == 0 ? "Resultados en todo el celular" : "Resultados en " + ruta().toLowerCase(Locale.ROOT), true); if (!Todo.listo()) { revisando(); return; }
        List<Object> f = new ArrayList<>(); List<Todo.Uno> c = tipo == 0 ? Todo.con(Todo.carpetas(), busca, 0) : new ArrayList<>(), x = Todo.con(Todo.archivos(), busca, tipo), z = new ArrayList<>();
        for (Todo.Uno u : x) if (u.tipo == Todo.DIBUJO) z.add(u); for (Todo.Uno u : x) if (u.tipo != Todo.DIBUJO && u.tipo != Todo.OTRO) z.add(u); for (Todo.Uno u : x) if (u.tipo == Todo.OTRO) z.add(u);
        if (c.isEmpty() && z.isEmpty()) { nota("No encontré «" + busca.trim() + "».\n\nSi el archivo es nuevo, toque Actualizar."); return; }
        if (!c.isEmpty()) { f.add("CARPETAS (" + c.size() + ")"); f.addAll(c); } if (!z.isEmpty()) { f.add("ARCHIVOS (" + z.size() + ")"); f.addAll(z); } hay = z; llenar(f, 1, true, new HashMap<>());
    }

    // ---------------- 2. una carpeta o un tipo de archivo ----------------

    private void mostrar(List<Todo.Uno> l) {
        List<Todo.Uno> c = new ArrayList<>(), x = new ArrayList<>(); boolean ver = false, soloVideo = true; for (Todo.Uno u : l) { if (u.tipo == Todo.CARPETA) c.add(u); else { x.add(u); if (u.tipo == Todo.IMAGEN || u.tipo == Todo.VIDEO || u.tipo == Todo.DIBUJO) ver = true; if (u.tipo != Todo.VIDEO) soloVideo = false; } } hay = x;
        if (orden < 0) { orden = aqui.que == RECIENTES || (aqui.que == TIPO && (aqui.tipo == Todo.IMAGEN || aqui.tipo == Todo.VIDEO || aqui.tipo == Todo.DOCUMENTO)) ? 2 : 0; baja = orden == 2; }
        c.sort((p, q) -> Todo.NATURAL.compare(p.f.getName(), q.f.getName())); int o = orden; boolean b = baja;
        x.sort((p, q) -> { int r = o == 1 ? Long.compare(p.peso, q.peso) : o == 2 ? Long.compare(p.fecha, q.fecha) : 0; if (r == 0) r = Todo.NATURAL.compare(p.f.getName(), q.f.getName()); return b ? -r : r; });
        if (ver) botones(); boolean fila = lista || !ver; if (ver && lista) titulos();
        int col = fila ? 1 : Math.max(2, Math.round(getResources().getDisplayMetrics().widthPixels / d / (soloVideo ? 180 : 122))); llenar(new ArrayList<>(c), x, col, fila); 
    }
    private void llenar(List<Object> c, List<Todo.Uno> x, int col, boolean fila) {
        List<Object> f = new ArrayList<>(c); if (fila) f.addAll(x); else for (int i = 0; i < x.size(); i += col) f.add(x.subList(i, Math.min(x.size(), i + col)).toArray(new Todo.Uno[0]));
        llenar(f, col, false, aqui.f == null ? new HashMap<>() : casa.mios(aqui.f)); lv.setSelectionFromTop(aqui.pos, aqui.y);
    }

    private void botones() {
        LinearLayout g = new LinearLayout(a); g.setPadding(dp(8), dp(6), dp(8), dp(4));
        for (int i = 0; i < 2; i++) { boolean de = i == 1; TextView b = t(de ? "☰  Lista" : "▦  Imágenes", 16, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(de == lista ? 0xFFFFE9A8 : Color.WHITE, Color.BLACK, 8)); LayoutParams q = new LayoutParams(0, dp(38), 1); q.setMargins(dp(i * 5), 0, dp(5 - i * 5), 0); g.addView(b, q); b.setOnClickListener(v -> { if (lista == de) return; lista = de; pr.edit().putBoolean("detalles", de).apply(); aqui.pos = 0; aqui.y = 0; pintar(); }); } zona.addView(g);
    }
    private void titulos() {
        LinearLayout g = new LinearLayout(a); g.setPadding(dp(8), 0, dp(8), 0); String[] n = {"Nombre", "Peso", "Fecha"};
        for (int i = 0; i < 3; i++) { int k = i; TextView b = t(n[i] + (orden == i ? baja ? " ▼" : " ▲" : ""), 15, Color.BLACK, true); b.setGravity(i == 0 ? Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL | Gravity.END); b.setPadding(i == 0 ? dp(58) : 0, 0, dp(6), 0); b.setBackgroundColor(0xFFE3EEFB); g.addView(b, i == 0 ? new LayoutParams(0, dp(34), 1) : new LayoutParams(dp(i == 1 ? 78 : 86), dp(34))); b.setOnClickListener(v -> { if (orden == k) baja = !baja; else { orden = k; baja = k != 0; } aqui.pos = 0; aqui.y = 0; pintar(); }); } zona.addView(g);
    }

    /** f: letreros (texto), carpetas y archivos (uno por fila), o filas de imágenes (varios). */
    private void llenar(List<Object> f, int col, boolean donde, Map<String, Integer> mios) {
        lv = new ListView(a); lv.setDivider(null); lv.setSelector(android.R.color.transparent); lv.setPadding(dp(8), dp(2), dp(8), dp(4)); lv.setClipToPadding(false); lv.setFastScrollEnabled(f.size() > 60); zona.addView(lv, new LayoutParams(-1, 0, 1));
        lv.setOnScrollListener(new AbsListView.OnScrollListener() { @Override public void onScrollStateChanged(AbsListView v, int s) { if (s != SCROLL_STATE_IDLE && campo.hasFocus()) teclado(); } @Override public void onScroll(AbsListView v, int x, int y, int z) { } });
        lv.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return f.size(); }
            @Override public Object getItem(int i) { return f.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 3; }
            @Override public int getItemViewType(int i) { Object o = f.get(i); return o instanceof String ? 0 : o instanceof Todo.Uno ? 1 : 2; }
            @Override public View getView(int i, View v, ViewGroup g) {
                Object o = f.get(i);
                if (o instanceof String) { TextView x = v != null ? (TextView) v : t("", 15, Color.BLACK, true); x.setPadding(dp(4), dp(12), 0, dp(4)); x.setText((String) o); return x; }
                if (o instanceof Todo.Uno) { LinearLayout x = v != null ? (LinearLayout) v : fila(); renglon(x, (Todo.Uno) o, donde, mios); return x; }
                Todo.Uno[] u = (Todo.Uno[]) o; LinearLayout x = (LinearLayout) v; if (x == null) { x = new LinearLayout(a); int w = (getResources().getDisplayMetrics().widthPixels - dp(16)) / col; for (int j = 0; j < col; j++) x.addView(cuadro(w), new LayoutParams(0, -2, 1)); }
                for (int j = 0; j < col; j++) { LinearLayout z = (LinearLayout) x.getChildAt(j); z.setVisibility(j < u.length ? VISIBLE : INVISIBLE); if (j < u.length) cuadro(z, u[j]); } return x;
            }
        });
    }

    private LinearLayout fila() {
        LinearLayout c = new LinearLayout(a); c.setGravity(Gravity.CENTER_VERTICAL); c.setPadding(dp(6), dp(5), dp(6), dp(5)); c.addView(marco(false), new LayoutParams(dp(44), dp(44)));
        LinearLayout m = new LinearLayout(a); m.setOrientation(VERTICAL); m.setPadding(dp(10), 0, dp(6), 0); TextView n = t("", 16, Color.BLACK, true); n.setMaxLines(2); n.setEllipsize(TextUtils.TruncateAt.MIDDLE); m.addView(n); TextView s = t("", 13, Color.BLACK, false); s.setSingleLine(true); s.setEllipsize(TextUtils.TruncateAt.START); m.addView(s); c.addView(m, new LayoutParams(0, -2, 1));
        TextView p = t("", 14, Color.BLACK, false); p.setGravity(Gravity.END); c.addView(p); TextView q = t("", 14, Color.BLACK, false); q.setGravity(Gravity.END); c.addView(q, new LayoutParams(dp(80), -2)); return c;
    }
    private FrameLayout marco(boolean grande) {
        FrameLayout m = new FrameLayout(a); ImageView v = new ImageView(a); m.addView(v, new FrameLayout.LayoutParams(-1, -1)); ImageView p = new ImageView(a); p.setImageResource(R.drawable.bq_play); m.addView(p, new FrameLayout.LayoutParams(dp(grande ? 38 : 20), dp(grande ? 38 : 20), Gravity.CENTER));
        TextView t = t("", 13, Color.WHITE, true); t.setBackgroundColor(0xDD000000); t.setPadding(dp(5), dp(1), dp(5), dp(1)); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.BOTTOM); q.setMargins(0, 0, dp(4), dp(4)); m.addView(t, q); return m;
    }
    private LinearLayout cuadro(int w) { LinearLayout c = new LinearLayout(a); c.setOrientation(VERTICAL); c.setPadding(dp(5), dp(5), dp(5), dp(4)); c.addView(marco(true), new LayoutParams(-1, Math.round(w * (w > dp(160) ? 0.72f : 0.85f)))); TextView n = t("", 13, Color.BLACK, true); n.setGravity(Gravity.CENTER); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.MIDDLE); n.setPadding(0, dp(3), 0, 0); c.addView(n); return c; }

    /** Cada archivo se ve según lo que es. */
    private void ver(FrameLayout m, Todo.Uno u, boolean grande) {
        ImageView v = (ImageView) m.getChildAt(0); TextView tm = (TextView) m.getChildAt(2); boolean im = u.tipo == Todo.IMAGEN, vi = u.tipo == Todo.VIDEO; m.getChildAt(1).setVisibility(vi ? VISIBLE : GONE); tm.setVisibility(vi && grande ? VISIBLE : GONE);
        int ic = u.tipo == Todo.CARPETA ? (u.f.equals(casa.propia()) ? R.drawable.bq_convertidos : u.f.getName().equals("Download") ? R.drawable.bq_descargas : R.drawable.bq_carpeta) : u.tipo == Todo.AUDIO ? R.drawable.bq_audio : u.tipo == Todo.DOCUMENTO ? R.drawable.bq_documentos : u.tipo == Todo.DIBUJO ? R.drawable.bq_dibujos : im ? R.drawable.bq_imagenes : vi ? R.drawable.bq_videos : R.drawable.bq_archivo;
        int hueco = grande ? dp(24) : 0; Runnable solo = () -> { v.setPadding(hueco, hueco, hueco, hueco); v.setScaleType(ImageView.ScaleType.FIT_CENTER); v.setImageResource(ic); };
        if (im || vi) { v.setPadding(0, 0, 0, 0); v.setScaleType(ImageView.ScaleType.CENTER_CROP); Foto.poner(a, v, vi && grande ? tm : null, u, solo); }
        else if (u.tipo == Todo.DIBUJO) { v.setPadding(0, 0, 0, 0); v.setScaleType(ImageView.ScaleType.FIT_CENTER); casa.dibujo(v, u.f, u.peso, u.fecha, solo); }
        else { v.setTag(null); solo.run(); }
    }

    private void cuadro(LinearLayout z, Todo.Uno u) { boolean si = casa.marcado(u.f); z.setBackground(new InsetDrawable(caja(si ? 0xFFFFE9A8 : Color.WHITE, si ? Color.BLACK : 0xFF777777, 6), dp(2))); z.setPadding(dp(5), dp(5), dp(5), dp(4)); ver((FrameLayout) z.getChildAt(0), u, true); nombre((TextView) z.getChildAt(1), u, si); toques(z, u); }
    private void nombre(TextView v, Todo.Uno u, boolean si) { boolean ya = casa.hecho(u.f); String n = u.f.getName(); android.text.SpannableString s = new android.text.SpannableString((si ? "☑ " : "") + n + (ya ? " ✔" : "")); if (ya) s.setSpan(new android.text.style.ForegroundColorSpan(0xFF2E7D32), s.length() - 1, s.length(), 0); v.setText(s); v.setContentDescription(n); }

    private void renglon(LinearLayout c, Todo.Uno u, boolean donde, Map<String, Integer> mios) {
        boolean dir = u.tipo == Todo.CARPETA, si = !dir && casa.marcado(u.f), au = u.tipo == Todo.AUDIO; c.setBackground(new InsetDrawable(caja(si ? 0xFFFFE9A8 : Color.WHITE, si ? Color.BLACK : 0xFFAAAAAA, 6), 0, dp(1), 0, dp(1))); c.setPadding(dp(6), dp(5), dp(8), dp(5)); ver((FrameLayout) c.getChildAt(0), u, false);
        LinearLayout m = (LinearLayout) c.getChildAt(1); TextView n = (TextView) m.getChildAt(0), s = (TextView) m.getChildAt(1), p = (TextView) c.getChildAt(2), q = (TextView) c.getChildAt(3);
        if (dir) { n.setText(aqui.que == RAICES && !donde ? (u.f.equals(Environment.getExternalStorageDirectory()) ? "Memoria del celular" : "Tarjeta") : u.f.getName().equals("Download") ? "Download (Descargas)" : u.f.getName()); n.setContentDescription(u.f.getName()); } else nombre(n, u, si);
        boolean lugar = donde || au || aqui.que == RECIENTES || aqui.que == TIPO && (lista || aqui.tipo == Todo.DOCUMENTO); String sub = dir && !donde ? (u.adentro < 0 ? "Android no deja mirarla" : u.adentro + (u.adentro == 1 ? " elemento" : " elementos")) : lugar ? lindo(u.f.getParentFile()) : ""; s.setText(sub); s.setVisibility(sub.isEmpty() ? GONE : VISIBLE);
        if (dir) { Integer k = donde ? null : mios.get(u.f.getName()); p.setText(donde ? "Abrir" : k == null ? "" : k + " " + casa.sigla()); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTag(null); q.setVisibility(GONE); }
        else { p.setTypeface(au ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); if (au) Foto.duracion(p, u); else { p.setTag(null); p.setText(peso(u.peso)); } q.setVisibility(donde || au ? GONE : VISIBLE); q.setText(fe.format(new Date(u.fecha))); }
        if (dir) { c.setOnLongClickListener(null); c.setLongClickable(false); c.setOnClickListener(v -> ir(new Lugar(CARPETA, 0, u.f))); } else toques(c, u);
    }
    private void toques(View z, Todo.Uno u) {
        z.setOnClickListener(v -> { if (casa.hayMarcas() && casa.marcable(u.f)) { casa.marcar(u.f); return; } teclado(); recordar(); casa.abrir(u.f); });
        z.setOnLongClickListener(v -> { if (!casa.marcable(u.f)) return false; casa.marcar(u.f); return true; });
    }

    // ---------------- piezas ----------------

    private static String peso(long b) { return b < 1024 * 1000 ? Math.max(1, Math.round(b / 1024.0)) + " KB" : b < 1000L << 20 ? String.format(Locale.US, "%.1f MB", b / 1048576.0).replace('.', ',') : String.format(Locale.US, "%.1f GB", b / 1073741824.0).replace('.', ','); }
    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView v = new TextView(a); v.setText(s); v.setTextSize(z); v.setTextColor(c); if (n) v.setTypeface(Typeface.DEFAULT_BOLD); return v; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.2f), borde); return g; }
}
