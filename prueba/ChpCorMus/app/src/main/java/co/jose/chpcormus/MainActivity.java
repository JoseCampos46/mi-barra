package co.jose.chpcormus;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

/** ChpCorMus v1.1: el corazón musical. Pantalla principal con la canción abierta,
 *  las herramientas, las canciones que Alex ya conoce y lo que usted ha guardado. */
public class MainActivity extends Activity {
    public static final String VERSION = "v2.0";
    LinearLayout cuerpo; MediaPlayer mp; Runnable pendientePermiso;
    TextView txtAlex; ProgressBar barAlex; LinearLayout tarjetaAlex;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.cargarEscala(this);
        Registro.vigilar(this);
        armar();
        if (!permisoOk()) pedirPermiso(this::pintar);
        new Thread(() -> { for (File d : Biblioteca.canciones()) Exportar.esconder(d); }).start();
        manejar(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); manejar(i); }
    void manejar(Intent i) {
        String info = i.getStringExtra("info"); if (info != null) detalle(info);
        String ruta = i.getStringExtra("ruta"); if (ruta != null) abrirCancion(ruta);
    }

    @Override protected void onResume() {
        super.onResume();
        if (pendientePermiso != null && permisoOk()) { Runnable r = pendientePermiso; pendientePermiso = null; r.run(); }
        ServicioAlex.oyente = new ServicioAlex.Oyente() {
            public void avance(String c, int p, String q) { runOnUiThread(() -> mostrarAvance(c, p, q)); }
            public void termino(String c, File d, Exception e) { runOnUiThread(() -> { pintar(); if (e != null && e.getMessage() != null && !e.getMessage().startsWith("Detenido")) aviso("Alex no pudo con «" + c + "»: " + e.getMessage()); }); }
        };
        pintar();
    }
    @Override protected void onPause() { super.onPause(); ServicioAlex.oyente = null; }
    @Override protected void onDestroy() { parar(); super.onDestroy(); }

    // ===================================================================== pantalla
    void armar() {
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(Ui.FONDO);
        int p = Ui.dp(this, 8); col.setPadding(p, p / 2, p, 0);
        LinearLayout barra = new LinearLayout(this); barra.setGravity(Gravity.CENTER_VERTICAL);
        Button menu = Ui.boton(this, "☰", "Menú", Ui.PANEL2); menu.setMinWidth(0); menu.setMinimumWidth(0); menu.setOnClickListener(v -> menu()); barra.addView(menu, new LinearLayout.LayoutParams(Ui.dp(this, 62), -2));
        barra.addView(Ui.texto(this, " ChpCorMus", 17, Ui.TEXTO, true));
        TextView ver = Ui.texto(this, VERSION, 13, 0xFFFFFFFF, true); ver.setBackground(Ui.fondo(Ui.NARANJA, 8, this)); ver.setPadding(p / 2, 2, p / 2, 2);
        LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-2, -2); lv.leftMargin = p; barra.addView(ver, lv);
        barra.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        Button bus = Ui.boton(this, "🔍", "Buscar", Ui.PANEL2); bus.setMinWidth(0); bus.setMinimumWidth(0); bus.setOnClickListener(v -> buscar());
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(Ui.dp(this, 66), -2); lb.rightMargin = p / 2; barra.addView(bus, lb);
        Button cerrar = Ui.boton(this, "✕", "Cerrar", Ui.ROJO); cerrar.setMinWidth(0); cerrar.setMinimumWidth(0); cerrar.setOnClickListener(v -> { parar(); finishAndRemoveTask(); }); barra.addView(cerrar, new LinearLayout.LayoutParams(Ui.dp(this, 62), -2));
        col.addView(barra);
        ScrollView sv = new ScrollView(this); cuerpo = new LinearLayout(this); cuerpo.setOrientation(LinearLayout.VERTICAL); cuerpo.setPadding(0, 0, 0, p * 2);
        sv.addView(cuerpo); col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(col);
    }

    String ultima() { String r = getSharedPreferences("chp", 0).getString("ultima", null); return r != null && new File(r).exists() ? r : null; }

    void pintar() {
        cuerpo.removeAllViews();
        int p = Ui.dp(this, 8);
        // la IA
        if (!IA.lista(this)) {
            LinearLayout ia = tarjeta(); ia.setGravity(Gravity.CENTER_VERTICAL); ia.setOrientation(LinearLayout.HORIZONTAL);
            ia.addView(Ui.texto(this, "🧠 Falta la IA de Alex: se descarga UNA sola vez (54 MB, mejor con wifi)", 15, Ui.TEXTO, false), new LinearLayout.LayoutParams(0, -2, 1));
            Button b = Ui.boton(this, "⬇", "Descargar", Ui.AZUL); b.setOnClickListener(v -> descargarIA()); ia.addView(b);
            cuerpo.addView(ia, lp(p));
        }
        // Alex trabajando con OTRA canción (la abierta muestra su avance en su tarjeta)
        String u = ultima();
        boolean conEsta = u != null && ServicioAlex.trabajando && ServicioAlex.cancionActual.equals(Biblioteca.nombreDe(u));
        txtAlex = Ui.texto(this, "", 14, 0xFFFFC46B, true);
        barAlex = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); barAlex.setMax(100);
        tarjetaAlex = tarjeta();
        if (ServicioAlex.trabajando && !conEsta) {
            tarjetaAlex.addView(txtAlex); tarjetaAlex.addView(barAlex, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
            cuerpo.addView(tarjetaAlex, lp(p));
        }
        // la canción abierta
        LinearLayout ab = tarjeta();
        if (u != null) {
            boolean lista = Biblioteca.lista(u), enFila = Fila.lista(this).contains(u);
            ab.addView(Ui.texto(this, "🎵 " + Biblioteca.nombreDe(u), 17, Ui.TEXTO, true));
            if (conEsta || enFila) {
                ab.addView(txtAlex); ab.addView(barAlex, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
                if (!conEsta) txtAlex.setText(ServicioAlex.trabajando ? "⏳ En la fila de Alex" : "⏳ En la fila: Alex arranca en un momento");
            } else ab.addView(Ui.texto(this, Biblioteca.lista6(u) ? "❤ Alex ya sacó los seis instrumentos" : lista ? "❤ Alex ya la conoce: música y voz separadas" : "Alex todavía no la ha escuchado", 13, lista ? 0xFFFFC46B : Ui.GRIS, false));
            LinearLayout f = new LinearLayout(this);
            Button pl = Ui.boton(this, u.equals(sonando) ? "⏹" : "▶", u.equals(sonando) ? "Stop" : "Play", Ui.VERDE); pl.setOnClickListener(v -> alternar(u));
            Button ed = Ui.boton(this, "✂", "Editar", Ui.VERDE); ed.setOnClickListener(v -> editor(u, 0, null));
            Button mas = Ui.boton(this, "⋯", "Más", Ui.PANEL2); mas.setOnClickListener(v -> masCancion(u, lista, enFila));
            Button pa = Ui.boton(this, "🎛", "Partes", 0xFFC8553D); pa.setOnClickListener(v -> partes(u));
            for (Button x : new Button[]{pl, pa, ed, mas}) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); l.setMargins(2, p / 2, 2, 0); f.addView(x, l); }
            ab.addView(f);
        } else {
            ab.addView(Ui.texto(this, "Busque una canción para empezar", 15, Ui.TEXTO, false));
            Button b = Ui.boton(this, "🔍", "Buscar canción", Ui.VERDE); b.setOnClickListener(v -> buscar());
            ab.addView(b, new LinearLayout.LayoutParams(-1, -2));
        }
        cuerpo.addView(ab, lp(p));
        if (ServicioAlex.trabajando) mostrarAvance(ServicioAlex.cancionActual, ServicioAlex.pctActual, ServicioAlex.queActual);
        Ui.pantallaEncendida(this, ServicioAlex.trabajando || !Fila.lista(this).isEmpty());   // mientras Alex separa, la pantalla no se apaga
        seccionGuardado(p);
    }

    /** Al abrir una canción, Alex empieza solo a separar voz y música (sin preguntar). */
    static void separarSola(android.content.Context c, String ruta) {
        // v2.0: la primera vez se hace antes la prueba de 30 segundos, para saber cuánto se demora este celular
        if (!Biblioteca.separable(ruta) || Biblioteca.lista(ruta) || Seis6.velocidad(c) == 0) return;
        Fila.agregar(c, ruta);
        if (!ServicioAlex.trabajando) ServicioAlex.arrancar(c);
    }

    /** ⋯ de la canción abierta. */
    void masCancion(String u, boolean lista, boolean enFila) {
        java.util.List<String> op = new java.util.ArrayList<>(); java.util.List<Runnable> ac = new java.util.ArrayList<>();
        if (!lista && !enFila) { op.add("🧠 Que Alex la escuche (toda)"); ac.add(() -> escuchar(u)); }
        if (lista) { op.add("ℹ Lo que oyó Alex"); ac.add(() -> detalle(u)); }
        op.add("🎸 Música sin voz"); ac.add(() -> herramientaIA(1));
        op.add("🎤 Solo voz"); ac.add(() -> herramientaIA(2));
        op.add("🔍 Abrir otra canción"); ac.add(this::buscar);
        if (ServicioAlex.trabajando || enFila) { op.add("🌙 Pantalla de Alex (no se apaga)"); ac.add(() -> startActivity(new Intent(this, PantallaAlex.class))); }
        if (ServicioAlex.trabajando) { op.add("✋ Detener a Alex"); ac.add(() -> new AlertDialog.Builder(this).setMessage("¿Detener a Alex? Lo que alcanzó a escuchar queda guardado: cuando la vuelva a poner, sigue desde ahí.").setPositiveButton("Detener", (d, w) -> ServicioAlex.detener()).setNegativeButton("Seguir", null).show()); }
        new AlertDialog.Builder(this).setTitle("⋯ " + Biblioteca.nombreDe(u)).setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
    }

    /** ✂ Herramientas (antes estaban en la pantalla principal). */
    void herramientas() {
        String[] op = {"✂ Dejar solo un pedazo", "🗑 Eliminar un pedazo", "🔇 Silencio", "🌗 Fade", "🔊 Volumen", "🔗 Unir canciones", "✨ Quitar silencios", "📋 Copiar y pegar"};
        String[] h = {"Dejar solo esto", "Eliminar pedazo", "Silencio", "Fade", "Volumen", "Unir canción", "Quitar silencios", "Copiar"};
        new AlertDialog.Builder(this).setTitle("✂ Herramientas").setItems(op, (d, w) -> herramienta(0, h[w])).show();
    }

    /** ❤ Las canciones que Alex ya conoce. */
    void conocidas() {
        List<File> cs = Biblioteca.canciones();
        if (cs.isEmpty()) { aviso("Alex todavía no conoce ninguna canción."); return; }
        java.util.List<String> nom = new java.util.ArrayList<>(), ori = new java.util.ArrayList<>();
        for (File d : cs) {
            try { JSONObject o = Biblioteca.leer(new File(d, "alex.json")); nom.add("❤ " + o.optString("nombre") + "  ·  " + Ui.tiempo(o.optDouble("duracion"))); ori.add(o.optString("original")); } catch (Exception ignored) { }
        }
        new AlertDialog.Builder(this).setTitle("❤ Canciones que Alex conoce").setItems(nom.toArray(new String[0]), (d, w) -> {
            String o = ori.get(w); if (new File(o).exists()) abrirCancion(o); else aviso("No encuentro la canción original. La música sin voz y la voz siguen guardadas por Alex.");
        }).show();
    }

    void seccionGuardado(int p) {
        // lo guardado (arriba, para encontrarlo fácil)
        List<File> gl = Exportar.todo(); File[] gs = gl.toArray(new File[0]);
        titulo("📁 Lo guardado");
        if (gs == null || gs.length == 0) cuerpo.addView(Ui.texto(this, "Todavía no ha guardado nada. En el editor toque 💾 Guardar cuando quiera.", 14, Ui.GRIS, false));
        else {
            cuerpo.addView(Ui.texto(this, "En el celular: Música › ChpCorMus", 13, Ui.GRIS, false));
            for (File f : gs) {
                LinearLayout r = tarjeta(); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = Ui.texto(this, "🎵 " + f.getName() + "\n" + String.format(java.util.Locale.US, "%.1f MB", f.length() / 1048576.0), 14, Ui.TEXTO, false);
                r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                String ra = f.getAbsolutePath(); boolean suena = ra.equals(sonando);
                Button pl = Ui.boton(this, suena ? "⏹" : "▶", suena ? "Stop" : "Play", Ui.VERDE); pl.setOnClickListener(v -> alternar(ra));
                Button mas = Ui.boton(this, "⋯", "Más", Ui.PANEL2); mas.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(f.getName())
                        .setItems(new String[]{"✂ Editar", "🗑 Borrar"}, (d, w) -> {
                            if (w == 0) editor(ra, 0, null);
                            else new AlertDialog.Builder(this).setMessage("¿Borrar «" + f.getName() + "»?").setPositiveButton("Borrar", (d2, w2) -> { if (ra.equals(sonando)) parar(); f.delete(); Exportar.avisar(this, f); pintar(); }).setNegativeButton("No", null).show();
                        }).show());
                LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(Ui.dp(this, 64), -2); l1.leftMargin = 3;
                r.addView(pl, l1); r.addView(mas, new LinearLayout.LayoutParams(l1));
                cuerpo.addView(r, lp(p / 2));
            }
        }
    }

    LinearLayout tarjeta() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setBackground(Ui.fondo(Ui.PANEL, 12, this)); int p = Ui.dp(this, 10); l.setPadding(p, p / 2, p, p / 2); return l; }
    LinearLayout.LayoutParams lp(int top) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = top; return l; }
    void titulo(String s) { TextView t = Ui.texto(this, s, 16, Ui.TEXTO, true); t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4)); cuerpo.addView(t); }
    GridLayout grilla() { GridLayout g = new GridLayout(this); g.setColumnCount(4); return g; }
    void mosaico(GridLayout g, String ic, String nom, int color, Runnable r) {
        Button b = new Button(this); b.setAllCaps(false); b.setText(ic + "\n" + nom); b.setTextSize(13 * Ui.escala); b.setTextColor(0xFFFFFFFF);
        b.setBackground(Ui.fondo(color, 10, this)); b.setOnClickListener(v -> r.run());
        GridLayout.LayoutParams l = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        l.width = 0; l.height = Ui.dp(this, 74 * Ui.escala); l.setMargins(3, 3, 3, 3);
        g.addView(b, l);
    }

    void mostrarAvance(String c, int p, String q) {
        if (tarjetaAlex == null) return;
        if (txtAlex.getParent() == null) { pintar(); return; }
        barAlex.setProgress(p);
        txtAlex.setText("🧠 Alex escuchando: " + p + " %  ·  " + q + (ServicioAlex.cancionActual.equals(c) && tarjetaAlex.getParent() != null ? "\n" + c : ""));
        barAlex.setProgress(p);
    }

    // ===================================================================== acciones
    void escoger() {
        if (!permisoOk()) { pedirPermiso(this::escoger); return; }
        Explorador.mostrar(this, this::abrirCancion);
    }
    void abrirCancion(String ruta) {
        getSharedPreferences("chp", 0).edit().putString("ultima", ruta).apply();
        separarSola(this, ruta);
        pintar();
        if (Biblioteca.separable(ruta)) partes(ruta); else editor(ruta, 0, null);
    }
    void partes(String ruta) { parar(); startActivity(new Intent(this, SeisActivity.class).putExtra("ruta", ruta)); }
    void editor(String ruta, int pestana, String herr) {
        Intent i = new Intent(this, EditorActivity.class); i.putExtra("ruta", ruta); i.putExtra("pestana", pestana);
        if (herr != null) i.putExtra("herramienta", herr);
        startActivity(i);
    }
    void editorDesdeCarpeta(File d) { aviso("No encuentro la canción original de «" + d.getName() + "». La música sin voz y la voz siguen guardadas por Alex."); }
    void herramienta(int pestana, String herr) {
        String u = ultima();
        if (u == null) { Explorador.mostrar(this, r -> { getSharedPreferences("chp", 0).edit().putString("ultima", r).apply(); pintar(); editor(r, pestana, herr); }); return; }
        editor(u, pestana, herr);
    }
    void herramientaIA(int pestana) {
        String u = ultima();
        if (u == null) { Explorador.mostrar(this, r -> { getSharedPreferences("chp", 0).edit().putString("ultima", r).apply(); pintar(); herramientaIA(pestana); }); return; }
        if (Biblioteca.lista(u)) editor(u, pestana, null);
        else new AlertDialog.Builder(this).setTitle("🧠 Alex tiene que escucharla primero")
                .setMessage("Para separar la música y la voz de «" + Biblioteca.nombreDe(u) + "», Alex la escucha UNA sola vez. Puede apagar la pantalla o usar otra app mientras tanto; le aviso al terminar.")
                .setPositiveButton("Que la escuche", (d, w) -> escuchar(u)).setNegativeButton("Ahora no", null).show();
    }
    void escuchar(String ruta) {
        if (!IA.lista(this)) { new AlertDialog.Builder(this).setMessage("Primero hay que descargar la IA (una sola vez, 54 MB). Se descarga y de una vez Alex escucha la canción.").setPositiveButton("Sí", (d, w) -> encolar(ruta)).setNegativeButton("Ahora no", null).show(); return; }
        encolar(ruta);
    }
    void encolar(String ruta) {
        Fila.modoVoz(this, ruta, false);
        pedirNotificaciones();
        pedirBateria();
        Fila.agregar(this, ruta); ServicioAlex.arrancar(this);
        Toast.makeText(this, "🧠 Alex está escuchando. Le aviso con una notificación.", Toast.LENGTH_LONG).show();
        pintar();
    }
    /** Una sola vez: pedir que el celular no le corte el trabajo a Alex (ahorro de batería). */
    void pedirBateria() {
        android.content.SharedPreferences sp = getSharedPreferences("chp", 0);
        if (sp.getBoolean("pidioBateria", false)) return;
        sp.edit().putBoolean("pidioBateria", true).apply();
        new AlertDialog.Builder(this).setTitle("🔋 Para que Alex no se detenga")
                .setMessage("Algunos celulares (Xiaomi sobre todo) cierran las apps para ahorrar batería y Alex se queda a medias.\n\n1. Toque «Permitir» y diga que sí.\n2. Si es Xiaomi, toque también «Ajustes de la app»: en Ahorro de batería escoja «Sin restricciones» y active «Inicio automático».\n\nEsto queda también en ☰ Menú.")
                .setPositiveButton("Permitir", (d, w) -> abrirBateria())
                .setNeutralButton("Ajustes de la app", (d, w) -> abrirAjustesApp())
                .setNegativeButton("Después", null).show();
    }
    void abrirBateria() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) { abrirAjustesApp(); }
    }
    void abrirAjustesApp() {
        try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) { }
    }

    void descargarIA() {
        String u = ultima();
        if (u != null && !Biblioteca.lista(u)) { encolar(u); return; }
        // solo la IA
        LinearLayout c = tarjeta(); TextView t = Ui.texto(this, "⬇ Descargando la IA…", 15, Ui.TEXTO, true); c.addView(t);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); pb.setMax(100); c.addView(pb);
        cuerpo.addView(c, 0);
        Ui.pantallaEncendida(this, true);
        new Thread(() -> {
            Exception err = null;
            try { IA.descargar(this, new IA.Avance() { public void pct(int p, long b) { runOnUiThread(() -> { pb.setProgress(p); t.setText("⬇ Descargando la IA: " + p + " %  (" + (b >> 20) + " de 54 MB)"); }); } public boolean cancelado() { return false; } }); }
            catch (Exception e) { err = e; }
            final Exception fe = err;
            runOnUiThread(() -> { Ui.pantallaEncendida(this, false); pintar(); if (fe != null) aviso(fe.getMessage()); else Toast.makeText(this, "🧠 ¡IA lista!", Toast.LENGTH_LONG).show(); });
        }).start();
    }

    void filaNoche() {
        List<String> f = Fila.lista(this);
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 14); c.setPadding(p, p / 2, p, 0);
        c.addView(Ui.texto(this, "Deje varias canciones en fila: Alex las escucha una tras otra, aunque la pantalla esté apagada.", 14, Ui.TEXTO, false));
        if (f.isEmpty()) c.addView(Ui.texto(this, "\n(La fila está vacía)", 14, Ui.GRIS, false));
        for (int i = 0; i < f.size(); i++) c.addView(Ui.texto(this, (i + 1) + ". " + Biblioteca.nombreDe(f.get(i)) + (i == 0 && ServicioAlex.trabajando ? "  ⏳" : ""), 15, Ui.TEXTO, false));
        android.widget.CheckBox cb = new android.widget.CheckBox(this); cb.setText("Empezar solo cuando el celular esté cargando"); cb.setTextColor(Ui.TEXTO); cb.setChecked(Fila.soloCargando(this));
        cb.setOnCheckedChangeListener((v, s) -> Fila.soloCargando(this, s)); c.addView(cb);
        new AlertDialog.Builder(this).setTitle("🌙 Fila de noche").setView(c)
                .setPositiveButton("➕ Agregar canción", (d, w) -> Explorador.mostrar(this, r -> { Fila.agregar(this, r); Toast.makeText(this, "Agregada a la fila", Toast.LENGTH_SHORT).show(); filaNoche(); }))
                .setNeutralButton(f.isEmpty() ? "Cerrar" : (ServicioAlex.trabajando ? "Cerrar" : "▶ Empezar"), (d, w) -> { if (!f.isEmpty() && !ServicioAlex.trabajando) { pedirNotificaciones(); ServicioAlex.arrancar(this); pintar(); } })
                .setNegativeButton(f.isEmpty() ? null : "🗑 Vaciar fila", f.isEmpty() ? null : (d, w) -> { for (String s : Fila.lista(this)) Fila.quitar(this, s); pintar(); })
                .show();
    }

    // ===================================================================== lo que oyó Alex
    void detalle(String ruta) {
        File d = Biblioteca.carpetaDe(ruta);
        try {
            JSONObject o = Biblioteca.leer(new File(d, "alex.json"));
            StringBuilder s = new StringBuilder();
            s.append("⏱ ").append(Ui.tiempo(o.optDouble("duracion"))).append("   🥁 ").append(Math.round(o.optDouble("bpm"))).append(" golpes por minuto\n");
            s.append("🎼 Tono: ").append(o.optJSONObject("tono").optString("nombre")).append("\n");
            s.append("👂 Alex oyó: ").append(oyo(o.optJSONObject("instrumentos"))).append("\n\nLas partes:\n");
            JSONArray pa = o.optJSONArray("partes");
            for (int i = 0; pa != null && i < pa.length(); i++) {
                JSONObject j = pa.getJSONObject(i);
                s.append("  ").append(Ui.tiempo(j.optDouble("t"))).append("  ").append(j.optString("nombre")).append(j.optDouble("voz") > 0.2 ? "  · canta" : "  · sin voz").append("\n");
            }
            s.append("\nLos acordes (el principio): ");
            JSONArray ac = o.optJSONArray("acordes");
            for (int i = 0; ac != null && i < Math.min(16, ac.length()); i++) { JSONArray a = ac.getJSONArray(i); s.append(Armonia.NOTAS[a.getInt(1)]).append(a.getInt(2) == 1 ? "m" : "").append(i < 15 ? " · " : "…"); }
            TextView t = Ui.texto(this, s.toString(), 15, Ui.TEXTO, false); int p = Ui.dp(this, 16); t.setPadding(p, p / 2, p, 0);
            ScrollView sv = new ScrollView(this); sv.addView(t);
            new AlertDialog.Builder(this).setTitle("ℹ Lo que oyó Alex · " + o.optString("nombre")).setView(sv)
                    .setPositiveButton("Cerrar", null)
                    .setNeutralButton("🗑 Olvidar", (x, y) -> new AlertDialog.Builder(this).setMessage("¿Que Alex olvide lo que aprendió de esta canción? (la canción original no se toca)").setPositiveButton("Olvidar", (q, w) -> { Biblioteca.borrar(d); pintar(); }).setNegativeButton("No", null).show())
                    .show();
        } catch (Exception e) { aviso("Alex todavía no conoce esta canción."); }
    }
    static String oyo(JSONObject i) {
        if (i == null) return "";
        StringBuilder s = new StringBuilder();
        if (i.optDouble("voz") > 0.15) s.append("🎤 voz  ");
        if (i.optDouble("bateria") > 0.15) s.append("🥁 batería  ");
        if (i.optDouble("bajo") > 0.15) s.append("🎸 bajo  ");
        if (i.optDouble("armonia") > 0.15) s.append("🎹 acordes (guitarra o teclado)");
        return s.length() == 0 ? "música suave" : s.toString();
    }

    String sonando;
    /** Play: si ya suena, la para (no pausa); si no, la toca desde el principio. */
    void alternar(String ruta) { if (ruta.equals(sonando)) { parar(); pintar(); } else sonar(ruta); }
    void sonar(String ruta) {
        parar();
        try { mp = new MediaPlayer(); mp.setDataSource(ruta); mp.prepare(); mp.start(); sonando = ruta;
              mp.setOnCompletionListener(m -> { parar(); pintar(); });
        } catch (Exception e) { Toast.makeText(this, "No se pudo sonar", Toast.LENGTH_SHORT).show(); }
        pintar();
    }
    void parar() { sonando = null; if (mp != null) { try { mp.stop(); } catch (Exception ignored) { } mp.release(); mp = null; } }
    void buscar() {
        if (!permisoOk()) { pedirPermiso(this::buscar); return; }
        Explorador.buscar(this, this::abrirCancion);
    }

    // ===================================================================== menú ☰
    void menu() {
        String[] op = {"🔍 Buscar canción", "🌙 Fila de noche", "🧠 Estado de la IA", "🔠 Tamaño de letra", "❓ Cómo se usa", "🔐 Permiso de archivos", "🔋 Que Alex no se detenga", "ℹ Acerca de ChpCorMus",
                "✂ Herramientas", "❤ Canciones que Alex conoce", "ℹ Lo que oyó Alex", "📝 Qué pasó (para Claude)"};
        new AlertDialog.Builder(this).setTitle("☰ Menú").setItems(op, (d, w) -> {
            switch (w) {
                case 0: buscar(); break;
                case 8: herramientas(); break;
                case 9: conocidas(); break;
                case 10: { String x = ultima(); if (x != null && Biblioteca.lista(x)) detalle(x); else aviso("Primero abra una canción que Alex ya conozca (❤)."); break; }
                case 11: { String t = Registro.leer(); aviso(t.isEmpty() ? "No hay nada anotado: todo ha ido bien." : "Esto quedó anotado en Descargas › MiBarra › ChpCorMus › que_paso.txt. Si Alex falla, súbame ese archivo al chat.\n\n" + t); break; }
                case 1: filaNoche(); break;
                case 2: { String m = getSharedPreferences("chp", 0).getString("modoIA6", ""); float ve = Seis6.velocidad(this); aviso(IA.lista(this) ? "🧠 La IA está en el celular (54 MB) y funciona sin internet.\nManera de trabajar: " + (m.isEmpty() ? "Alex la escoge la primera vez" : m.startsWith("xnn") ? "⚡ rápida (XNNPACK)" : "procesador, " + m.charAt(3) + " hilos") + (ve > 0 ? "\n\nUna canción de 4 minutos se demora unos " + Seis6.demora(this, 240) + " en este celular." : "\n\nHaga la prueba de 30 segundos para saber cuánto se demora.") + (IA.listaVoz(this) ? "\n\nTambién está el cerebro de antes (solo voz y música, 64 MB)." : "") : "La IA todavía no está. Se descarga la primera vez que Alex escuche una canción."); break; }
                case 3: dialogoLetra(this, () -> { armar(); pintar(); }); break;
                case 4: aviso("1. Toque 🔍 Buscar: busca música en todo el celular (Descargas, WhatsApp, Música…). Sin escribir, salen las más recientes.\n\n2. Se abren las partes: toque ✨ Sacar todo y Alex saca voz, batería, bajo, guitarra, piano y lo demás. La primera vez haga ✂ Solo un pedazo (30 segundos): le dice cuánto se demora la canción completa. Para cortar la onda: ⋮ › Editar la onda.\n\n3. Sacar todo se hace UNA sola vez por canción y puede apagar la pantalla o cerrar la app; si el celular lo detiene, Alex sigue desde donde iba. Para algo rápido, en el editor use «Solo el pedazo».\n\n4. 🌙 Fila de noche: deje varias canciones para que Alex las escuche mientras el celular carga.\n\n5. Nada se guarda solo: en el editor toque 💾 Guardar. Queda en Música › ChpCorMus, en M4A liviano: sale en Audio y en WhatsApp, y se oye tocándolo en el gestor de archivos.\n\nChpViento y las demás apps de música buscan solas lo que Alex aprendió."); break;
                case 5: pedirPermiso(this::pintar); break;
                case 6: getSharedPreferences("chp", 0).edit().putBoolean("pidioBateria", false).apply(); pedirBateria(); break;
                case 7: aviso("ChpCorMus " + VERSION + "\n\nEl corazón musical de las apps de José William Campos (DJ Chepe Gallego).\n\nIA gratis y sin internet:\n• HTDemucs 6s (Meta): saca los seis instrumentos.\n• UVR MDX-Net Voc_FT: el de antes, solo voz y música.\n• Basic Pitch (Spotify): lee las notas.\n\nHecho con Claude.");
            }
        }).show();
    }

    static void dialogoLetra(Activity a, Runnable listo) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(40, 20, 40, 0);
        TextView t = new TextView(a); t.setTextSize(18); t.setTextColor(Ui.TEXTO); c.addView(t);
        SeekBar sb = new SeekBar(a); sb.setMax(70); int act = Math.round(Ui.escala * 100); sb.setProgress(act - 80); t.setText("Letra: " + act + " %");
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) { t.setText("Letra: " + (v + 80) + " %"); }
            public void onStartTrackingTouch(SeekBar s) { } public void onStopTrackingTouch(SeekBar s) { }
        });
        c.addView(sb);
        new AlertDialog.Builder(a).setTitle("🔠 Tamaño de letra").setView(c).setPositiveButton("Listo", (d, w) -> { Ui.guardarEscala(a, sb.getProgress() + 80); listo.run(); }).show();
    }

    void aviso(String s) { new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Entendido", null).show(); }

    // ===================================================================== permisos
    void pedirNotificaciones() { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9); }
    boolean permisoOk() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0;
    }
    void pedirPermiso(Runnable despues) {
        pendientePermiso = despues;
        if (Build.VERSION.SDK_INT >= 30) {
            new AlertDialog.Builder(this).setTitle("Permiso para sus canciones")
                    .setMessage("Para buscar sus canciones por carpetas y guardar en Descargas/MiBarra/ChpCorMus, active «Acceso a todos los archivos» en la pantalla que se abre y vuelva a la app.")
                    .setPositiveButton("Abrir", (d, w) -> {
                        try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                        catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                    }).setNegativeButton("Ahora no", (d, w) -> pendientePermiso = null).show();
        } else requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 7);
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        super.onRequestPermissionsResult(rc, p, g);
        if (permisoOk() && pendientePermiso != null) { Runnable r = pendientePermiso; pendientePermiso = null; r.run(); }
    }
    @Override public void onBackPressed() { moveTaskToBack(true); }
}
