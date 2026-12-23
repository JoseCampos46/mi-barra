package co.jose.chpcormus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.util.Locale;

/** v2.0: las seis partes de la canción. Cada una se calla, se oye sola, se le sube o baja, y se guarda aparte. */
public class SeisActivity extends Activity {
    /** El orden en la pantalla (la voz arriba). */
    static final int[] ORDEN = {Seis.VOZ, Seis.BATERIA, Seis.BAJO, Seis.GUITARRA, Seis.PIANO, Seis.DEMAS};
    static final String[] ICONO = {"🥁", "🎸", "🎺", "🎤", "🎸", "🎹"}, NOMBRE = {"Batería", "Bajo", "Lo demás", "Voz", "Guitarra", "Piano"};
    static final String[] PARA = {"→ ChpPercusión", "→ ChpCuerdas", "→ ChpViento", "ChpViento la acompaña", "→ ChpCuerdas", "se deja o se quita"};
    static final String[] AL_GUARDAR = {"batería", "bajo", "lo demás", "voz", "guitarra", "piano"};
    static final int[] COLOR = {0xFFF2A33A, 0xFF4FB3F0, 0xFF7CC47F, 0xFFFF8A80, 0xFF4DD0E1, 0xFFCE93D8};

    String ruta, nombre; boolean verPedazo, hayTodo, hayPedazo; double desde, dur; long cuadro;
    final Mezclador mez = new Mezclador(); MediaPlayer original; volatile boolean parar; boolean haciendo;
    FrameLayout raiz; TextView titulo, aviso; ProgressBar barra; Button bPlay, bTodo; final OndaParte[] onda = new OndaParte[6]; final Button[] bCallar = new Button[6], bSola = new Button[6]; final SeekBar[] vol = new SeekBar[6];
    final Handler h = new Handler(Looper.getMainLooper()); long inicioToque;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.cargarEscala(this); Registro.vigilar(this);
        ruta = getIntent().getStringExtra("ruta"); nombre = Biblioteca.nombreDe(ruta);
        armar(); leer(); h.post(vigia);
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); }
    @Override protected void onPause() { super.onPause(); if (!isChangingConfigurations()) callarTodo(); }
    @Override protected void onDestroy() { parar = true; h.removeCallbacks(vigia); callarTodo(); super.onDestroy(); }

    // ===================================================================== pantalla
    Button boton(String ic, String nom, int color) {
        Button b = Ui.boton(this, ic, nom, color); b.setMinWidth(0); b.setMinimumWidth(0); b.setMaxLines(2); b.setPadding(2, Ui.dp(this, 3), 2, Ui.dp(this, 3)); b.setTextSize(12 * Ui.escala);
        if (android.os.Build.VERSION.SDK_INT >= 26) b.setAutoSizeTextTypeUniformWithConfiguration(8, Math.max(9, (int) (12 * Ui.escala)), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return b;
    }
    Button chico(String t) { Button b = new Button(this); b.setAllCaps(false); b.setText(t); b.setTextSize(12 * Ui.escala); b.setTextColor(0xFFFFFFFF); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0); b.setPadding(0, 0, 0, 0); return b; }

    void armar() {
        raiz = new FrameLayout(this); raiz.setBackgroundColor(Ui.FONDO);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 6); col.setPadding(p, p / 2, p, p / 2);
        LinearLayout ba = new LinearLayout(this); ba.setGravity(Gravity.CENTER_VERTICAL);
        int ab = Ui.dp(this, 48), al = Ui.dp(this, 46 * Ui.escala);
        Button me = boton("☰", "Menú", Ui.PANEL2); me.setOnClickListener(v -> ayuda()); ba.addView(me, new LinearLayout.LayoutParams(ab, al));
        LinearLayout tc = new LinearLayout(this); tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(p, 0, p, 0);
        LinearLayout tv = new LinearLayout(this); tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.addView(Ui.texto(this, "ChpCorMus ", 16, Ui.TEXTO, true)); TextView ver = Ui.texto(this, MainActivity.VERSION, 12, 0xFFFFFFFF, true); ver.setBackground(Ui.fondo(Ui.NARANJA, 6, this)); ver.setPadding(p, 0, p, 0); tv.addView(ver); tc.addView(tv);
        titulo = Ui.texto(this, "", 13, Ui.GRIS, false); titulo.setSingleLine(true); titulo.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); tc.addView(titulo);
        ba.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        Button ma = boton("⋮", "Más", Ui.PANEL2); ma.setOnClickListener(v -> mas()); LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(ab, al); lm.rightMargin = p / 2; ba.addView(ma, lm);
        Button ce = boton("✕", "Cerrar", Ui.ROJO); ce.setOnClickListener(v -> finish()); ba.addView(ce, new LinearLayout.LayoutParams(ab, al));
        col.addView(ba);
        aviso = Ui.texto(this, "", 13, 0xFFFFC46B, true); aviso.setPadding(p / 2, p / 2, 0, 0); col.addView(aviso);
        barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); barra.setMax(100); col.addView(barra, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
        for (int k : ORDEN) col.addView(fila(k, p), pesoFila(p));
        LinearLayout ab2 = new LinearLayout(this); int alto = Ui.dp(this, 50 * Ui.escala);
        Button abrir = boton("📂", "Abrir", Ui.PANEL2); abrir.setOnClickListener(v -> { callarTodo(); Explorador.buscar(this, r -> { getSharedPreferences("chp", 0).edit().putString("ultima", r).apply(); if (!Biblioteca.separable(r)) { startActivity(new Intent(this, EditorActivity.class).putExtra("ruta", r)); return; } MainActivity.separarSola(this, r); ruta = r; nombre = Biblioteca.nombreDe(r); cuadro = 0; verPedazo = false; leer(); }); });
        bPlay = boton("▶", "Play", Ui.VERDE); bPlay.setOnClickListener(v -> tocar());
        bTodo = boton("✨", "Sacar todo", 0xFFC8553D); bTodo.setOnClickListener(v -> sacarTodo());
        Button pe = boton("✂", "Un pedazo", Ui.PANEL2); pe.setOnClickListener(v -> pedirPedazo());
        Button gu = boton("💾", "Guardar", 0xFF1B57C0); gu.setOnClickListener(v -> guardar());
        for (Button x : new Button[]{abrir, bPlay, bTodo, pe, gu}) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, alto, 1); l.setMargins(2, p / 2, 2, 0); ab2.addView(x, l); }
        col.addView(ab2);
        raiz.addView(col); setContentView(raiz);
    }
    LinearLayout.LayoutParams pesoFila(int p) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, 0, 1); l.topMargin = p / 2; return l; }

    /** 🥁 Batería | la onda y su volumen | 🔊 Callar y Solo. */
    View fila(int k, int p) {
        LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(Ui.fondo(Ui.PANEL, 8, this)); f.setPadding(p, p / 2, p, p / 2);
        LinearLayout n = new LinearLayout(this); n.setOrientation(LinearLayout.VERTICAL); n.setGravity(Gravity.CENTER_VERTICAL);
        TextView a = Ui.texto(this, ICONO[k] + " " + NOMBRE[k], 14, Ui.TEXTO, true); a.setSingleLine(true); n.addView(a);
        TextView b = Ui.texto(this, PARA[k], 10, COLOR[k], false); b.setMaxLines(2); n.addView(b);
        f.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 96 * Ui.escala), -1));
        LinearLayout m = new LinearLayout(this); m.setOrientation(LinearLayout.VERTICAL);
        onda[k] = new OndaParte(this, COLOR[k]); onda[k].mover = (x, solto) -> aguja(x, solto); m.addView(onda[k], new LinearLayout.LayoutParams(-1, 0, 1));
        vol[k] = new SeekBar(this); vol[k].setMax(150); vol[k].setProgress(100); vol[k].setPadding(p * 2, 0, p * 2, 0); vol[k].setProgressTintList(android.content.res.ColorStateList.valueOf(COLOR[k])); vol[k].setThumbTintList(android.content.res.ColorStateList.valueOf(COLOR[k])); vol[k].setContentDescription("Volumen de " + NOMBRE[k]);
        vol[k].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) { if (Math.abs(v - 100) < 4 && u) s.setProgress(v = 100); mez.volumen[k] = v / 100f; }
            public void onStartTrackingTouch(SeekBar s) { } public void onStopTrackingTouch(SeekBar s) { Toast.makeText(SeisActivity.this, NOMBRE[k] + ": " + s.getProgress() + " %", Toast.LENGTH_SHORT).show(); }
        });
        m.addView(vol[k], new LinearLayout.LayoutParams(-1, Ui.dp(this, 22)));
        LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(0, -1, 1); lm.setMargins(p / 2, 0, p, 0); f.addView(m, lm);
        LinearLayout d = new LinearLayout(this); d.setOrientation(LinearLayout.VERTICAL);
        bCallar[k] = chico("🔊"); bCallar[k].setOnClickListener(v -> { mez.callada[k] = !mez.callada[k]; if (mez.callada[k]) mez.sola[k] = false; pintarBotones(); });
        bSola[k] = chico("Solo"); bSola[k].setOnClickListener(v -> { mez.sola[k] = !mez.sola[k]; if (mez.sola[k]) mez.callada[k] = false; pintarBotones(); });
        for (Button x : new Button[]{bCallar[k], bSola[k]}) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, 0, 1); l.setMargins(0, 1, 0, 1); d.addView(x, l); }
        f.addView(d, new LinearLayout.LayoutParams(Ui.dp(this, 46 * Ui.escala), -1));
        return f;
    }
    void pintarBotones() {
        for (int k = 0; k < 6; k++) {
            bCallar[k].setText(mez.callada[k] ? "🔇" : "🔊"); bCallar[k].setBackground(Ui.fondo(mez.callada[k] ? Ui.ROJO : Ui.PANEL2, 6, this));
            bSola[k].setBackground(Ui.fondo(mez.sola[k] ? Ui.VERDE : Ui.PANEL2, 6, this));
            boolean ap = mez.ganancia(k) == 0 && vol[k].getProgress() > 0; if (onda[k].apagada != ap) { onda[k].apagada = ap; onda[k].invalidate(); }
        }
    }

    // ===================================================================== datos
    File carpeta() { return verPedazo ? Seis6.carpetaPedazo(ruta) : Biblioteca.carpetaDe(ruta); }
    boolean lista() { return verPedazo ? hayPedazo : hayTodo; }
    void leer() {
        callarTodo();
        hayTodo = Biblioteca.lista6(ruta); hayPedazo = Seis6.completas(Seis6.carpetaPedazo(ruta), ruta);
        if (!hayTodo && hayPedazo) verPedazo = true; else if (!hayPedazo) verPedazo = false;
        desde = 0; dur = 0;
        JSONObject o = null; if (lista()) try { o = Biblioteca.leer(new File(carpeta(), "partes.json")); } catch (Exception ignored) { }
        for (int k = 0; k < 6; k++) {
            onda[k].picos = o == null ? new byte[0] : Base64.decode(o.optJSONObject("picos").optString(Seis.ARCHIVO[k]), 0);
            onda[k].letrero = o != null && !o.optJSONObject("suena").optBoolean(Seis.ARCHIVO[k], true) ? "casi no suena en esta canción" : "";
        }
        if (o != null) { desde = o.optDouble("desde"); dur = o.optDouble("duracion"); }
        if (cuadro > dur * 44100) cuadro = 0;
        pintarBotones(); pintarAguja(); estado();
    }
    void pintarAguja() {
        for (OndaParte x : onda) { x.aguja = dur > 0 ? cuadro / 44100.0 / dur : 0; x.invalidate(); }
        titulo.setText("💿 " + nombre + (dur > 0 ? " · " + Ui.tiempo(cuadro / 44100.0) + " / " + Ui.tiempo(dur) : ""));
    }
    void estado() {
        boolean cola = Fila.lista(this).contains(ruta), esta = ServicioAlex.trabajando && ServicioAlex.cancionActual.equals(nombre);
        String t; int pct = 0;
        if (esta) { t = "🧠 " + ServicioAlex.pctActual + " % · " + ServicioAlex.queActual; pct = Math.max(1, ServicioAlex.pctActual); }
        else if (cola) t = Fila.soloCargando(this) ? "🌙 En la fila: empieza cuando ponga a cargar el celular" : "⏳ En la fila de Alex";
        else if (verPedazo) t = "✂ Pedazo de " + Math.round(dur) + " s, desde " + Ui.tiempo(desde) + (hayTodo ? "" : ". Para la canción completa: ✨ Sacar todo");
        else if (hayTodo) t = "";
        else if (Seis6.velocidad(this) == 0) t = "Primero pruebe con ✂ Un pedazo: 30 segundos, y le digo cuánto se demora la canción completa.";
        else t = "Toque ✨ Sacar todo para separar los seis instrumentos.";
        aviso.setText(t); aviso.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE); barra.setVisibility(pct > 0 ? View.VISIBLE : View.GONE); barra.setProgress(pct);
        bTodo.setAlpha(hayTodo || cola || esta ? 0.45f : 1f);
        Ui.pantallaEncendida(this, haciendo || esta || cola);
    }
    /** Cada segundo mira cómo va Alex; cuando termina, las partes aparecen solas. */
    final Runnable vigia = new Runnable() { public void run() {
        if (!hayTodo && Biblioteca.lista6(ruta) && !haciendo) {
            boolean suena = mez.vivo || original != null; if (!suena) { verPedazo = false; cuadro = 0; leer(); Toast.makeText(SeisActivity.this, "✅ Ya están los seis instrumentos", Toast.LENGTH_LONG).show(); }
        } else estado();
        String f = ServicioAlex.fallo; if (!f.isEmpty() && hasWindowFocus()) { ServicioAlex.fallo = ""; avisar(f); }
        h.postDelayed(this, 1000);
    } };

    // ===================================================================== sonar
    void aguja(double x, boolean solto) {
        boolean sonaba = mez.vivo; if (sonaba && !solto) return;   // al soltar, salta allá y sigue sonando
        cuadro = (long) (x * dur * 44100); pintarAguja(); if (sonaba) empezar();
    }
    void tocar() {
        if (mez.vivo) { mez.parar(); cuadro = inicioToque; quieto(); return; }   // Play otra vez: para y vuelve a donde empezó
        if (original != null) { callarTodo(); return; }
        if (!lista()) {   // todavía no hay partes: suena la canción como es
            try { original = new MediaPlayer(); original.setDataSource(ruta); original.prepare(); original.start(); original.setOnCompletionListener(m -> callarTodo()); bPlay.setText("⏹\nStop"); }
            catch (Exception e) { original = null; Toast.makeText(this, "No se pudo sonar", Toast.LENGTH_SHORT).show(); }
            return;
        }
        if (cuadro > (dur - 0.3) * 44100) cuadro = 0;
        inicioToque = cuadro; empezar();
    }
    void empezar() {
        final Object turno = turnoActual = new Object();
        mez.tocar(Seis6.archivos(carpeta()), cuadro, e -> runOnUiThread(() -> { if (turno != turnoActual) return; if (e != null) { Registro.anotar(this, "Sonar las seis partes", e); Toast.makeText(this, "No se pudo sonar: " + e.getMessage(), Toast.LENGTH_LONG).show(); } cuadro = inicioToque; quieto(); }));
        bPlay.setText("⏹\nStop"); h.removeCallbacks(mover); h.post(mover);
    }
    Object turnoActual;
    final Runnable mover = new Runnable() { public void run() { if (!mez.vivo) return; cuadro = mez.cuadro; pintarAguja(); h.postDelayed(this, 60); } };
    void quieto() { bPlay.setText("▶\nPlay"); pintarAguja(); }
    void callarTodo() { turnoActual = null; if (mez.vivo) cuadro = inicioToque; mez.parar(); if (original != null) { try { original.release(); } catch (Exception ignored) { } original = null; } if (bPlay != null) quieto(); }

    // ===================================================================== sacar las partes
    double largo() {
        float g = getSharedPreferences("chp", 0).getFloat("dur_" + ruta.hashCode(), 0); if (g > 0) return g;
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try { r.setDataSource(ruta); return Long.parseLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)) / 1000.0; } catch (Exception e) { return 0; } finally { try { r.release(); } catch (Exception ignored) { } }
    }
    void sacarTodo() {
        if (hayTodo) { verPedazo = false; leer(); Toast.makeText(this, "Esta canción ya tiene sus seis partes", Toast.LENGTH_SHORT).show(); return; }
        if (Fila.lista(this).contains(ruta)) { Toast.makeText(this, "Alex ya está en eso", Toast.LENGTH_SHORT).show(); return; }
        double l = largo();
        if (Seis6.velocidad(this) == 0) { new AlertDialog.Builder(this).setTitle("✨ Sacar todo").setMessage("Todavía no sé cuánto se demora este celular. Le recomiendo probar primero con 30 segundos.").setPositiveButton("✂ Probar 30 segundos", (d, w) -> pedirPedazo()).setNeutralButton("Sacar todo ya", (d, w) -> encolar()).setNegativeButton("Cancelar", null).show(); return; }
        new AlertDialog.Builder(this).setTitle("✨ Sacar todo").setMessage("«" + nombre + "» se demora unos " + Seis6.demora(this, l) + ".\n\nPuede usar otras apps mientras tanto. Ojalá deje el celular cargando.").setPositiveButton("Sacar todo", (d, w) -> encolar()).setNegativeButton("Después", null).show();
    }
    void encolar() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9);
        Fila.modoVoz(this, ruta, false); Fila.agregar(this, ruta); ServicioAlex.arrancar(this); estado();
    }
    void pedirPedazo() {
        if (haciendo) return;
        if (ServicioAlex.trabajando) { Toast.makeText(this, "Alex está trabajando con «" + ServicioAlex.cancionActual + "». Espere a que termine.", Toast.LENGTH_LONG).show(); return; }
        double l = largo();
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 18); c.setPadding(p, p / 2, p, 0);
        int max = (int) Math.max(0, l - 30); TextView t = Ui.texto(this, "", 17, Ui.TEXTO, true); c.addView(t);
        SeekBar s = new SeekBar(this); s.setMax(Math.max(1, max)); int ini = (int) Math.min(max, l * 0.3); s.setProgress(ini);
        Runnable r = () -> t.setText("Desde " + Ui.tiempo(s.getProgress()) + " hasta " + Ui.tiempo(Math.min(l, s.getProgress() + 30))); r.run(); c.addView(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { public void onProgressChanged(SeekBar x, int v, boolean u) { r.run(); } public void onStartTrackingTouch(SeekBar x) { } public void onStopTrackingTouch(SeekBar x) { } });
        c.addView(Ui.texto(this, IA.lista(this) ? "Escoja un pedazo donde canten y suenen los instrumentos." : "La primera vez se baja el cerebro que separa (54 MB, una sola vez). Mejor con wifi.", 13, Ui.GRIS, false));
        new AlertDialog.Builder(this).setTitle("✂ Un pedazo de 30 segundos").setView(c).setPositiveButton("Empezar", (d, w) -> pedazo(s.getProgress(), l)).setNegativeButton("Cancelar", null).show();
    }
    void pedazo(int ini, double largo) {
        callarTodo(); haciendo = true; parar = false; final String r = ruta;
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xE0000000); c.setClickable(true); int p = Ui.dp(this, 20); c.setPadding(p, 0, p, 0);
        TextView tx = Ui.texto(this, "🧠 Preparando…", 17, Ui.TEXTO, true); tx.setGravity(Gravity.CENTER); c.addView(tx);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); pb.setMax(100); c.addView(pb, new LinearLayout.LayoutParams(-1, Ui.dp(this, 22)));
        Button st = boton("⏹", "Stop", Ui.ROJO); st.setOnClickListener(v -> { parar = true; tx.setText("Parando…"); }); c.addView(st, new LinearLayout.LayoutParams(Ui.dp(this, 90), Ui.dp(this, 50)));
        raiz.addView(c, new FrameLayout.LayoutParams(-1, -1)); Ui.pantallaEncendida(this, true);
        new Thread(() -> {
            Throwable err = null; long seg = 0;
            try {
                if (!IA.lista(this)) IA.descargar(this, new IA.Avance() { public void pct(int q, long b) { runOnUiThread(() -> { pb.setProgress(q); tx.setText("⬇ Bajando el cerebro que separa (una sola vez)\n" + (b >> 20) + " de 54 MB"); }); } public boolean cancelado() { return parar; } });
                long t0 = System.currentTimeMillis();
                Seis6.pedazo(getApplicationContext(), r, ini, 30, new Mdx.Avance() { public void pct(int q, String s) { runOnUiThread(() -> { pb.setProgress(q); tx.setText("🧠 " + q + " %\n" + s); }); } public boolean cancelado() { return parar; } });
                seg = (System.currentTimeMillis() - t0) / 1000;
            } catch (Throwable e) { err = e; if (!parar) Registro.anotar(this, "Pedazo de prueba", e); }
            final Throwable fe = err; final long fs = seg;
            runOnUiThread(() -> {
                haciendo = false; if (isDestroyed()) return;
                raiz.removeView(c); if (parar) { estado(); return; }
                if (fe != null) { avisar(fe instanceof OutOfMemoryError ? "El celular se quedó sin memoria. Cierre otras apps e intente otra vez." : "No se pudo: " + fe.getMessage()); estado(); return; }
                if (r.equals(ruta)) { verPedazo = true; cuadro = 0; leer(); }
                AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle("✅ Listo el pedazo").setMessage("Se demoró " + (fs < 60 ? fs + " segundos" : fs / 60 + " min " + fs % 60 + " s") + ".\n\nLa canción completa (" + Ui.tiempo(largo) + ") se demoraría unos " + Seis6.demora(this, largo) + ".\n\nOiga primero cómo quedó: toque Play, y 🔊 o Solo en cada instrumento.").setPositiveButton("Oírlo", (x, w) -> tocar());
                if (!Biblioteca.lista6(ruta)) d.setNeutralButton("✨ Sacar todo", (x, w) -> encolar()); d.show();
            });
        }, "Pedazo").start();
    }

    // ===================================================================== guardar
    static String mb(double b) { return String.format(Locale.US, "%.1f MB", b / 1048576.0); }
    void guardar() {
        if (!lista()) { Toast.makeText(this, "Primero saque las partes (✨ o ✂)", Toast.LENGTH_SHORT).show(); return; }
        callarTodo(); File[] f = Seis6.archivos(carpeta());
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 16); c.setPadding(p, p / 2, p, 0);
        EditText nom = new EditText(this); nom.setText(nombre + (verPedazo ? " (pedazo)" : "")); nom.setTextColor(Ui.TEXTO); c.addView(nom);
        TextView tot = Ui.texto(this, "", 14, 0xFFFFC46B, true); CheckBox[] cb = new CheckBox[7]; final double pesoMez = dur * 128000 / 8;
        Runnable sum = () -> { double s = 0; int q = 0; for (int i = 0; i < 7; i++) if (cb[i] != null && cb[i].isChecked()) { q++; s += i == 6 ? pesoMez : f[ORDEN[i]].length(); } tot.setText(q == 0 ? "Escoja qué guardar" : q + (q == 1 ? " archivo · " : " archivos · ") + mb(s)); };
        for (int i = 0; i < 7; i++) {
            cb[i] = new CheckBox(this); cb[i].setTextColor(Ui.TEXTO); cb[i].setTextSize(15 * Ui.escala);
            if (i == 6) cb[i].setText("🎛 La mezcla como la tengo ahora · " + mb(pesoMez)); else { int k = ORDEN[i]; cb[i].setText(ICONO[k] + " " + NOMBRE[k] + " · " + mb(f[k].length())); cb[i].setChecked(onda[k].letrero.isEmpty() && mez.ganancia(k) > 0); }
            cb[i].setOnCheckedChangeListener((v, x) -> sum.run()); c.addView(cb[i]);
        }
        sum.run(); c.addView(tot); c.addView(Ui.texto(this, "Quedan en Música › ChpCorMus, en M4A. Se oyen tocándolos en el gestor de archivos.", 12, Ui.GRIS, false));
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.addView(c);
        new AlertDialog.Builder(this).setTitle("💾 ¿Cuáles guardo?").setView(sv).setPositiveButton("Guardar", (d, w) -> { boolean[] q = new boolean[7]; boolean hay = false; for (int i = 0; i < 7; i++) hay |= q[i] = cb[i].isChecked(); if (hay) escribir(nom.getText().toString().trim(), q, f); }).setNegativeButton("Cancelar", null).show();
    }
    void escribir(String nom, boolean[] q, File[] f) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xCC000000); c.setClickable(true);
        c.addView(new ProgressBar(this)); TextView tx = Ui.texto(this, "💾 Guardando…", 18, Ui.TEXTO, true); tx.setGravity(Gravity.CENTER); c.addView(tx); raiz.addView(c, new FrameLayout.LayoutParams(-1, -1));
        final long total = (long) (dur * 44100);
        new Thread(() -> {
            StringBuilder s = new StringBuilder(); Throwable err = null;
            try {
                for (int i = 0; i < 6; i++) if (q[i]) {
                    int k = ORDEN[i]; File d = Exportar.libre(nom + " (" + AL_GUARDAR[k] + ")", "m4a");
                    try (java.io.FileInputStream in = new java.io.FileInputStream(f[k]); java.io.FileOutputStream out = new java.io.FileOutputStream(d)) { byte[] b = new byte[65536]; int r; while ((r = in.read(b)) > 0) out.write(b, 0, r); }
                    Exportar.avisar(this, d); s.append("• ").append(d.getName()).append("\n");
                }
                if (q[6]) {
                    File d = Exportar.libre(nom + " (mezcla)", "m4a"); PistaViva[] pv = Mezclador.abrir(f, 0);
                    try {
                        float[] o = new float[4096], ant = new float[6]; for (int k = 0; k < 6; k++) ant[k] = mez.ganancia(k); long[] van = {0};
                        Codificador.guardar((l, r, max) -> { int k = (int) Math.min(Math.min(2048, max), total - van[0]); if (k <= 0) return 0; k = mez.mezclar(pv, o, k, ant); for (int i = 0; i < k; i++) { l[i] = o[2 * i] / 32768f; r[i] = o[2 * i + 1] / 32768f; } van[0] += k; return k; }, total, d, 128, pc -> runOnUiThread(() -> tx.setText("💾 Guardando la mezcla… " + pc + " %")));
                    } finally { Mezclador.cerrar(pv); }
                    Exportar.avisar(this, d); s.append("• ").append(d.getName()).append("\n");
                }
            } catch (Throwable e) { err = e; Registro.anotar(this, "Guardar partes", e); }
            final Throwable fe = err;
            runOnUiThread(() -> { if (isDestroyed()) return; raiz.removeView(c); avisar(fe != null ? "No se pudo guardar: " + fe.getMessage() : "✅ Guardado en Música › ChpCorMus:\n\n" + s); });
        }).start();
    }

    // ===================================================================== menús
    void mas() {
        java.util.List<String> op = new java.util.ArrayList<>(); java.util.List<Runnable> ac = new java.util.ArrayList<>();
        op.add("✂ Editar la onda (cortar, fade, unir…)"); ac.add(() -> { callarTodo(); startActivity(new Intent(this, EditorActivity.class).putExtra("ruta", ruta)); });
        if (hayTodo && hayPedazo) { op.add(verPedazo ? "💿 Ver la canción completa" : "✂ Ver el pedazo de 30 segundos"); ac.add(() -> { verPedazo = !verPedazo; cuadro = 0; leer(); }); }
        op.add("↺ Volumen y botones como al principio"); ac.add(() -> { for (int k = 0; k < 6; k++) { mez.callada[k] = mez.sola[k] = false; vol[k].setProgress(100); } pintarBotones(); });
        if (!Biblioteca.lista(ruta)) { op.add("🎤 Solo voz y música (el cerebro de antes)"); ac.add(() -> new AlertDialog.Builder(this).setMessage("El cerebro de antes saca dos partes nada más: la voz y la música. Se demora más que el nuevo.").setPositiveButton("Usarlo", (d, w) -> { if (Fila.lista(this).contains(ruta)) { Toast.makeText(this, "Alex ya está en eso", Toast.LENGTH_SHORT).show(); return; } Fila.modoVoz(this, ruta, true); Fila.agregar(this, ruta); ServicioAlex.arrancar(this); estado(); }).setNegativeButton("No", null).show()); }
        if (Biblioteca.lista(ruta)) { op.add("ℹ Lo que oyó Alex"); ac.add(() -> { callarTodo(); startActivity(new Intent(this, MainActivity.class).putExtra("info", ruta)); }); }
        if (ServicioAlex.trabajando) {
            op.add("🌙 Pantalla de Alex (no se apaga)"); ac.add(() -> startActivity(new Intent(this, PantallaAlex.class)));
            op.add("✋ Detener a Alex"); ac.add(() -> new AlertDialog.Builder(this).setMessage("¿Detener a Alex? Lo que lleva queda guardado: cuando lo vuelva a poner, sigue desde ahí.").setPositiveButton("Detener", (d, w) -> ServicioAlex.detener()).setNegativeButton("Seguir", null).show());
        }
        new AlertDialog.Builder(this).setTitle("⋮ Más").setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
    }
    void ayuda() {
        new AlertDialog.Builder(this).setTitle("☰ Menú").setItems(new String[]{"🏠 Pantalla principal", "🔠 Tamaño de letra", "❓ Cómo se usa"}, (d, w) -> {
            if (w == 0) { startActivity(new Intent(this, MainActivity.class)); finish(); }
            else if (w == 1) MainActivity.dialogoLetra(this, () -> { callarTodo(); armar(); leer(); });
            else avisar("1. 📂 Abrir: busque la canción.\n\n2. ✂ Un pedazo: saca 30 segundos, para oír cómo queda y saber cuánto se demora la canción completa.\n\n3. ✨ Sacar todo: saca los seis instrumentos de toda la canción. Se hace una sola vez y trabaja en segundo plano.\n\n4. 🔊 calla un instrumento. «Solo» lo deja sonando solito. La rayita de color le sube o le baja.\n\n5. Toque la onda para escoger desde dónde suena. Play empieza; otra vez Play, para.\n\n6. 💾 Guardar: escoja cuáles guarda y vea cuánto pesa cada uno.\n\nLa voz, la batería y el bajo salen muy bien; la guitarra, aceptable; el piano, regular. «Lo demás» trae juntos trompetas, saxofón, violines y acordeón.\n\nPalabras en inglés: Play = tocar · Stop = parar.");
        }).show();
    }
    void avisar(String s) { if (!isFinishing()) new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Entendido", null).show(); }
}
