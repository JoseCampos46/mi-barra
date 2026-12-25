package co.jose.chpdiscoteca;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** ChpDiscoteca v1.1: su música organizada, con mejora automática, ecualizador, parlantes y carro. */
public class MainActivity extends Activity {

    static final int BARRA = 0xFF202124, NEGRO = 0xFF111111, GRIS = 0xFF555555, RAYA = 0xFFD1D1D1, AZUL = 0xFF185FA5, CELESTE = 0xFFE6F1FB, VERDE = 0xFF97C459, AMARILLO = 0xFFFAEEDA, ROJO = 0xFFE24B4A;
    static final int P_MUSICA = 1, P_MIC = 2, P_BT = 3, P_AVISO = 4, R_BORRAR = 11;

    final Handler ui = new Handler(Looper.getMainLooper());
    FrameLayout raiz, cuerpo;
    LinearLayout abajo, tabs;
    LinearLayout volver;
    final List<LinearLayout> botonesTab = new ArrayList<>();
    final ArrayDeque<String[]> atras = new ArrayDeque<>();
    String[] aqui = {"ritmos", ""};
    ListView lv;
    String buscado = "";
    boolean trabajando, enCarpetas;
    final Extras ex = new Extras(this);
    int vistas;      // carátulas nuevas que ya se pintaron

    // barra de abajo
    ImageView miniFoto, bPlay, bFav;
    TextView miniT, miniA, tPlay;
    LinearLayout bMejorar;
    ProgressBar miniP;
    Cancion pintada;

    // pantalla grande
    LinearLayout grande;
    ImageView gFoto, gPlay, gFav, gRep;
    TextView gT, gA, gR, gAhora, gTotal, gtPlay, gtRep;
    SeekBar gBarra;
    LinearLayout gMejorar, gVel, gPed;
    final ImageView[] gEst = new ImageView[5];
    boolean arrastrando;

    // ================================================================ inicio

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        cuidarFallas();
        getWindow().setStatusBarColor(BARRA);
        getWindow().setNavigationBarColor(BARRA);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        armar();
        MusicaService.alCambiar = this::alCambiar;
        if (tienePermiso()) entrar(); else bienvenida();
        pedido(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); pedido(i); }
    @Override protected void onResume() { super.onResume(); alFrente = true; alCambiar(); ex.ponerTimbre(false); }
    boolean alFrente;
    @Override protected void onPause() { super.onPause(); alFrente = false; ui.removeCallbacks(reloj); oidoParar(); }
    @Override protected void onDestroy() { if (MusicaService.alCambiar != null && isFinishing()) MusicaService.alCambiar = null; btParar(); super.onDestroy(); }

    @Override public void onBackPressed() {
        if (grande.getVisibility() == View.VISIBLE) { grande.setVisibility(View.GONE); return; }
        if (enCarpetas && !Datos.carpetas(this).isEmpty()) { enCarpetas = false; organizar(false); return; }
        if (enCarpetas) { aviso("Marque sus carpetas y toque Organizar"); return; }
        if (aqui[0].equals("buscar") && atras.isEmpty() && !buscado.isEmpty()) { buscado = ""; pintar(); return; }
        if (!atras.isEmpty()) { aqui = atras.pop(); pintar(); return; }
        if (!aqui[0].equals("ritmos")) { cerrarTeclado(); aqui = new String[]{"ritmos", ""}; pintar(); return; }
        aviso("Para salir toque la ✕ de arriba");      // no se sale con la reversa
    }

    /** Si algo revienta, deja el motivo en Descargas/MiBarra/ChpDiscoteca/informe.txt para mostrárselo a Claude. */
    void cuidarFallas() {
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        final Context c = getApplicationContext();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            String s = informe() + "\n" + android.util.Log.getStackTraceString(e);
            Datos.prefs(c).edit().putString("falla", s).commit();
            Datos.texto(new File(Datos.carpeta(c), "informe.txt"), s);
            if (antes != null) antes.uncaughtException(t, e);
        });
    }
    static String informe() { return "ChpDiscoteca " + Datos.VERSION + " · " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " · " + new java.util.Date(); }

    static String permisoMusica() { return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Build.VERSION.SDK_INT >= 30 ? Manifest.permission.READ_EXTERNAL_STORAGE : Manifest.permission.WRITE_EXTERNAL_STORAGE; }
    boolean tienePermiso() { return checkSelfPermission(permisoMusica()) == PackageManager.PERMISSION_GRANTED; }

    void bienvenida() {
        tabs.setVisibility(View.GONE); abajo.setVisibility(View.GONE);
        LinearLayout l = hoja();
        l.setGravity(Gravity.CENTER);
        l.addView(centro(texto("ChpDiscoteca", 28, NEGRO, true)));
        l.addView(centro(texto("Para encontrar su música necesito permiso de ver los audios del celular. No se mueve ni se borra nada.", 17, NEGRO, false)));
        TextView b = boton("Buscar mi música");
        b.setOnClickListener(v -> pedirMusica());
        l.addView(b, lp(-1, -2, 0, 16, 0, 0));
    }
    void pedirMusica() {
        List<String> p = new ArrayList<>(Collections.singletonList(permisoMusica()));
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(p.toArray(new String[0]), P_MUSICA);
    }

    void entrar() {
        if (Datos.carpetas(this).isEmpty()) { pantallaCarpetas(); return; }
        organizar(false);
    }

    /** nuevas = true: busca discos en las carpetas (botón Actualizar). Si no, abre de una vez con la lista guardada. */
    void organizar(boolean nuevas) {
        tabs.setVisibility(View.VISIBLE); abajo.setVisibility(View.VISIBLE);
        if (Biblioteca.cargada && !nuevas) { pintar(); alCambiar(); return; }
        final boolean primera = nuevas || !Biblioteca.hayGuardada(this);
        LinearLayout l = hoja(); l.setGravity(Gravity.CENTER); l.addView(new ProgressBar(this)); l.addView(centro(texto(primera ? "Organizando su música…" : "Abriendo su música…", 17, NEGRO, false)));
        new Thread(() -> {
            Context c = getApplicationContext();
            boolean habia = Biblioteca.cargada || Biblioteca.hayGuardada(c);
            int[] n = nuevas || !Biblioteca.abrir(c) ? Biblioteca.actualizar(c) : null;
            ui.post(() -> {
                MusicaService.restaurar(this);
                if (nuevas) { atras.clear(); aqui = new String[]{"ritmos", ""}; }
                pintar(); alCambiar();
                if (n != null && habia) aviso(n[0] == 0 && n[1] == 0 ? "No hay canciones nuevas" : (n[0] == 0 ? "" : n[0] == 1 ? "Llegó 1 canción. " : "Llegaron " + n[0] + " canciones. ") + (n[1] == 0 ? "" : n[1] == 1 ? "1 ya no está." : n[1] + " ya no están."));
            });
            Medidas.abrir(c);
        }).start();
    }
    void actualizar() { if (Datos.carpetas(this).isEmpty()) pantallaCarpetas(); else organizar(true); }

    /** Lo que pide Alex, el asistente o el carro. */
    void pedido(Intent i) {
        if (i == null || i.getAction() == null) return;
        String q = null;
        if (i.getAction().equals("co.jose.chpdiscoteca.PONER")) q = i.getStringExtra("que");
        else if (i.getAction().equals("android.media.action.MEDIA_PLAY_FROM_SEARCH")) q = i.getStringExtra("query");
        else return;
        final String que = q == null ? "" : q;
        i.setAction(null);
        if (!tienePermiso()) return;
        new Thread(() -> {
            if (!Biblioteca.abrir(getApplicationContext())) Biblioteca.actualizar(getApplicationContext());
            List<Cancion> l = que.trim().isEmpty() ? Biblioteca.todas : Ritmos.pedir(Biblioteca.todas, que);
            ui.post(() -> { if (l.isEmpty()) aviso("No encontré «" + que + "» en sus carpetas."); else ponerLista(Biblioteca.alAzar(l), 0, que.isEmpty() ? "De todo un poco" : que); });
        }).start();
    }

    // ================================================================ armazón

    void armar() {
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.WHITE);
        raiz.setFitsSystemWindows(true);
        LinearLayout t = col();
        LinearLayout a = fila();
        a.setBackgroundColor(BARRA);
        a.setPadding(dp(4), dp(4), dp(4), dp(4));
        volver = conNombre(R.drawable.ic_volver, "Atrás", Color.WHITE, v -> { cerrarTeclado(); onBackPressed(); });
        a.addView(volver, new LinearLayout.LayoutParams(dp(50), -2));
        a.addView(conNombre(R.drawable.ic_menu, "Menú", Color.WHITE, v -> menu()), new LinearLayout.LayoutParams(dp(50), -2));
        TextView n = texto("ChpDiscoteca", 21, Color.WHITE, true);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20 * Math.min(escala(), 1.05f));
        n.setSingleLine(); n.setPadding(dp(4), 0, dp(6), 0);
        a.addView(n);
        TextView ver = texto(Datos.VERSION, 13, 0xFF501313, true); ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13 * Math.min(escala(), 1.05f));
        ver.setBackground(fondo(0xFFF7C1C1, 5, 0)); ver.setPadding(dp(6), dp(1), dp(6), dp(1));
        a.addView(ver);
        a.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        a.addView(conNombre(R.drawable.ic_cerrar, "Cerrar", Color.WHITE, v -> salir()), new LinearLayout.LayoutParams(dp(54), -2));
        t.addView(a);

        tabs = fila();
        tabs.setPadding(dp(2), dp(6), dp(2), dp(4));
        Object[][] q = {{R.drawable.ic_buscar, "Buscar", "buscar"}, {R.drawable.ic_ritmo, "Ritmo", "ritmos"}, {R.drawable.ic_cantante, "Cantante", "cantantes"}, {R.drawable.ic_epoca, "Época", "epocas"}, {R.drawable.ic_lista, "Mis listas", "listas"}};
        for (Object[] x : q) {
            LinearLayout b = conNombre((Integer) x[0], (String) x[1], NEGRO, v -> { atras.clear(); aqui = new String[]{(String) x[2], ""}; buscado = ""; pintar(); });
            b.setTag(x[2]);
            botonesTab.add(b);
            tabs.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        t.addView(tabs);
        t.addView(raya());
        cuerpo = new FrameLayout(this);
        t.addView(cuerpo, new LinearLayout.LayoutParams(-1, 0, 1));
        abajo = barraAbajo();
        t.addView(abajo);
        raiz.addView(t);
        grande = pantallaGrande();
        grande.setVisibility(View.GONE);
        raiz.addView(grande);
        setContentView(raiz);
    }

    LinearLayout barraAbajo() {
        LinearLayout l = col();
        l.setBackgroundColor(BARRA);
        miniP = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        miniP.setMax(1000);
        miniP.setProgressTintList(ColorStateList.valueOf(VERDE));
        l.addView(miniP, new LinearLayout.LayoutParams(-1, dp(4)));
        LinearLayout f = fila();
        f.setPadding(dp(8), dp(4), dp(4), 0);
        miniFoto = new ImageView(this);
        f.addView(miniFoto, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout tx = col();
        tx.setPadding(dp(8), 0, dp(4), 0);
        miniT = texto("", 15, Color.WHITE, true); una(miniT);
        miniA = texto("", 13, 0xFFD1D1D1, false); una(miniA);
        tx.addView(miniT); tx.addView(miniA);
        f.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        View.OnClickListener ab = v -> abrirGrande();
        miniFoto.setOnClickListener(ab); tx.setOnClickListener(ab);
        deslizar(tx, ab, false); deslizar(miniFoto, ab, false);
        bMejorar = conNombre(R.drawable.ic_mejorar, "Mejorar", Color.WHITE, v -> alternarMejora());
        f.addView(bMejorar, new LinearLayout.LayoutParams(dp(56), -2));
        f.addView(conNombre(R.drawable.ic_ecualizar, "Ecualizar", Color.WHITE, v -> ecualizador()), new LinearLayout.LayoutParams(dp(58), -2));
        f.addView(conNombre(R.drawable.ic_parlante, "Parlante", Color.WHITE, v -> parlantes()), new LinearLayout.LayoutParams(dp(56), -2));
        l.addView(f);
        LinearLayout c = fila();
        c.setPadding(0, dp(2), 0, dp(6));
        uno(c, conNombre(R.drawable.ic_azar, "Al azar", Color.WHITE, v -> alAzar()));
        uno(c, conNombre(R.drawable.ic_anterior, "Anterior", Color.WHITE, v -> { if (MusicaService.yo != null) MusicaService.yo.anterior(); }));
        LinearLayout pl = conNombre(R.drawable.ic_play, "Play", Color.WHITE, v -> play());
        pl.setOnLongClickListener(v -> pausaLarga());
        bPlay = (ImageView) pl.getChildAt(0); tPlay = (TextView) pl.getChildAt(1);
        uno(c, pl);
        uno(c, conNombre(R.drawable.ic_siguiente, "Siguiente", Color.WHITE, v -> sigue()));
        LinearLayout fv = conNombre(R.drawable.ic_favorita, "Favorita", Color.WHITE, v -> favorita());
        bFav = (ImageView) fv.getChildAt(0);
        uno(c, fv);
        l.addView(c);
        return l;
    }

    LinearLayout pantallaGrande() {
        LinearLayout l = col();
        l.setClickable(true);
        LinearLayout a = fila();
        a.setPadding(dp(4), dp(4), dp(4), 0);
        a.addView(conNombre(R.drawable.ic_bajar, "Bajar", Color.WHITE, v -> grande.setVisibility(View.GONE)), new LinearLayout.LayoutParams(dp(56), -2));
        gR = texto("", 14, Color.WHITE, false); gR.setGravity(Gravity.CENTER); una(gR);
        a.addView(gR, new LinearLayout.LayoutParams(0, -2, 1));
        a.addView(conNombre(R.drawable.ic_mas, "Más", Color.WHITE, v -> { Cancion x = MusicaService.actual(); if (x != null) opciones(v, x, null, 0); }), new LinearLayout.LayoutParams(dp(50), -2));
        a.addView(conNombre(R.drawable.ic_cerrar, "Cerrar", Color.WHITE, v -> salir()), new LinearLayout.LayoutParams(dp(54), -2));
        l.addView(a);
        gFoto = new ImageView(this);
        gFoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
        deslizar(gFoto, null, true);
        l.addView(gFoto, lp(-1, 0, 24, 8, 24, 4, 1));
        gT = texto("", 22, Color.WHITE, true); gT.setMaxLines(2); gT.setEllipsize(TextUtils.TruncateAt.END);
        gA = texto("", 17, 0xFFE5E5E5, false); una(gA);
        l.addView(gT, lp(-1, -2, 24, 0, 24, 0)); l.addView(gA, lp(-1, -2, 24, 0, 24, 4));
        LinearLayout es = fila();
        for (int i = 0; i < 5; i++) {
            final int k = i + 1;
            gEst[i] = icono(R.drawable.ic_estrella, 0xFF8A8A8A, 24);
            gEst[i].setContentDescription(k + (k == 1 ? " estrella" : " estrellas"));
            gEst[i].setOnClickListener(v -> { Cancion x = MusicaService.actual(); if (x == null) return; Biblioteca.estrellas(this, x, x.estrellas == k ? 0 : k); alCambiar(); });
            es.addView(gEst[i], new LinearLayout.LayoutParams(dp(42), dp(34)));
        }
        l.addView(es, lp(-2, -2, 18, 0, 18, 0));
        gBarra = new SeekBar(this);
        gBarra.setMax(1000);
        gBarra.setProgressTintList(ColorStateList.valueOf(Color.WHITE)); gBarra.setThumbTintList(ColorStateList.valueOf(Color.WHITE)); gBarra.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFCCCCCC));
        gBarra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { Cancion x = MusicaService.actual(); if (u && x != null) gAhora.setText(Cancion.tiempo(x.duracion * p / 1000)); }
            @Override public void onStartTrackingTouch(SeekBar s) { arrastrando = true; }
            @Override public void onStopTrackingTouch(SeekBar s) { arrastrando = false; Cancion x = MusicaService.actual(); if (x != null && MusicaService.yo != null) MusicaService.yo.ir((int) (x.duracion * s.getProgress() / 1000)); }
        });
        l.addView(gBarra, lp(-1, dp(32), 10, 0, 10, 0));
        LinearLayout h = fila();
        gAhora = texto("0:00", 14, Color.WHITE, false); gTotal = texto("0:00", 14, Color.WHITE, false); gTotal.setGravity(Gravity.END);
        h.addView(gAhora, new LinearLayout.LayoutParams(0, -2, 1)); h.addView(gTotal, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(h, lp(-1, -2, 24, 0, 24, 6));
        LinearLayout c = fila();
        uno(c, conNombre(R.drawable.ic_azar, "Al azar", Color.WHITE, v -> alAzar(), 28));
        uno(c, conNombre(R.drawable.ic_anterior, "Anterior", Color.WHITE, v -> { if (MusicaService.yo != null) MusicaService.yo.anterior(); }, 40));
        LinearLayout pl = conNombre(R.drawable.ic_play, "Play", Color.WHITE, v -> play(), 54);
        pl.setOnLongClickListener(v -> pausaLarga());
        gPlay = (ImageView) pl.getChildAt(0); gtPlay = (TextView) pl.getChildAt(1);
        uno(c, pl);
        uno(c, conNombre(R.drawable.ic_siguiente, "Siguiente", Color.WHITE, v -> sigue(), 40));
        LinearLayout rp = conNombre(R.drawable.ic_repetir, "Repetir", Color.WHITE, v -> { Datos.ponerNum(this, "repetir", (Datos.num(this, "repetir", 0) + 1) % 3); alCambiar(); }, 28);
        gRep = (ImageView) rp.getChildAt(0); gtRep = (TextView) rp.getChildAt(1);
        uno(c, rp);
        l.addView(c, lp(-1, -2, 4, 0, 4, 10));
        LinearLayout e = fila();
        gMejorar = conNombre(R.drawable.ic_mejorar, "Mejorar", Color.WHITE, v -> alternarMejora());
        uno(e, gMejorar);
        uno(e, conNombre(R.drawable.ic_ecualizar, "Ecualizar", Color.WHITE, v -> ecualizador()));
        uno(e, conNombre(R.drawable.ic_parlante, "Parlante", Color.WHITE, v -> parlantes()));
        LinearLayout fv = conNombre(R.drawable.ic_favorita, "Favorita", Color.WHITE, v -> favorita());
        gFav = (ImageView) fv.getChildAt(0);
        uno(e, fv);
        uno(e, conNombre(R.drawable.ic_lista, "En fila", Color.WHITE, v -> { grande.setVisibility(View.GONE); abrir("cola", ""); }));
        l.addView(e, lp(-1, -2, 4, 0, 4, 8));
        LinearLayout o = fila();
        uno(o, conNombre(R.drawable.ic_letra, "Letra", Color.WHITE, v -> ex.letra()));
        gVel = conNombre(R.drawable.ic_velocidad, "Velocidad", Color.WHITE, v -> ex.velocidad()); uno(o, gVel);
        uno(o, conNombre(R.drawable.ic_parecidas, "Parecidas", Color.WHITE, v -> { Cancion x = MusicaService.actual(); if (x != null) parecidas(x); }));
        gPed = conNombre(R.drawable.ic_pedazo, "Pedazo", Color.WHITE, v -> ex.pedazo()); uno(o, gPed);
        uno(o, conNombre(R.drawable.ic_dormir, "Dormir", Color.WHITE, v -> dormir()));
        l.addView(o, lp(-1, -2, 4, 0, 4, 12));
        return l;
    }
    void parecidas(Cancion x) {
        new Thread(() -> { Medidas.abrir(getApplicationContext()); ui.post(() -> { MusicaService.parecidas(this, x); aviso("Siguen canciones parecidas a " + x.titulo); if (aqui[0].equals("cola")) pintar(); }); }).start();
    }
    /** Dedo hacia la izquierda: la siguiente. Hacia la derecha: la anterior. Hacia abajo: baja la pantalla grande. */
    void deslizar(View v, View.OnClickListener toque, boolean gran) {
        final float[] p = new float[2];
        v.setOnTouchListener((w, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { p[0] = e.getX(); p[1] = e.getY(); return true; }
            if (e.getAction() == MotionEvent.ACTION_MOVE) { if (gran) w.setTranslationX((e.getX() - p[0] + w.getTranslationX()) * 0.5f); return true; }
            if (gran) w.animate().translationX(0).setDuration(150).start();
            if (e.getAction() != MotionEvent.ACTION_UP) return true;
            float x = e.getX() + (gran ? w.getTranslationX() : 0) - p[0], y = e.getY() - p[1];
            if (Math.abs(x) > dp(45) && Math.abs(x) > Math.abs(y)) { if (x < 0) sigue(); else if (MusicaService.yo != null) MusicaService.yo.anterior(); }
            else if (gran && y > dp(70)) grande.setVisibility(View.GONE);
            else if (Math.abs(x) < dp(12) && Math.abs(y) < dp(12) && toque != null) toque.onClick(w);
            return true;
        });
    }
    void abrirGrande() { if (MusicaService.actual() == null) return; grande.setVisibility(View.VISIBLE); alCambiar(); }

    // ================================================================ páginas

    void abrir(String tipo, String valor) { atras.push(aqui); aqui = new String[]{tipo, valor}; pintar(); }

    /** Una fila de la lista: grupo (nombre y cuántas) o canción. */
    static class Fila { String t, s, tipo, valor; Cancion c; int n; Fila(String t, String s, String tipo, String valor) { this.t = t; this.s = s; this.tipo = tipo; this.valor = valor; } Fila(Cancion c, int n) { this.c = c; this.n = n; } }

    void pintar() {
        ex.verVolumen = null;
        for (LinearLayout b : botonesTab) {
            String raizTab = atras.isEmpty() ? aqui[0] : atras.peekLast()[0];
            int c = b.getTag().equals(raizTab) ? AZUL : NEGRO;
            ((ImageView) b.getChildAt(0)).setColorFilter(c); ((TextView) b.getChildAt(1)).setTextColor(c);
        }
        if (enCarpetas) return;
        LinearLayout cab = col();
        cab.setPadding(dp(12), dp(8), dp(12), dp(4));
        List<Fila> fs = new ArrayList<>();
        List<Cancion> cs = null;
        String nombre = aqui[1];
        switch (aqui[0]) {
            case "buscar": buscador(); return;
            case "ritmos":
                if (Biblioteca.todas.isEmpty()) cab.addView(texto("No hay canciones en las carpetas escogidas. Toque ☰ y luego «Mis carpetas».", 17, NEGRO, false));
                else { botonera(cab); avisoDudas(cab); cab.addView(conBoton("Ritmos", "Actualizar", R.drawable.ic_actualizar, v -> actualizar())); }
                for (Map.Entry<String, List<Cancion>> g : Biblioteca.ritmos().entrySet()) fs.add(new Fila(g.getKey(), MusicaService.cuantas(g.getValue().size()), "ritmo", g.getKey()));
                break;
            case "cantantes": cantantes(cab, fs); break;
            case "epocas": avisoDudas(cab); cab.addView(titulo("Épocas"));
                for (Map.Entry<String, List<Cancion>> g : Biblioteca.epocas().entrySet()) fs.add(new Fila(g.getKey(), MusicaService.cuantas(g.getValue().size()), "epoca", g.getKey())); break;
            case "albumes": cab.addView(titulo("Álbumes"));
                for (Map.Entry<String, List<Cancion>> g : Biblioteca.grupos(c -> c.album.isEmpty() ? "Sin álbum" : c.album).entrySet()) fs.add(new Fila(g.getKey(), MusicaService.cuantas(g.getValue().size()), "album", g.getKey())); break;
            case "porcarpeta": cab.addView(titulo("Por carpeta"));
                for (Map.Entry<String, List<Cancion>> g : Biblioteca.grupos(c -> c.carpeta).entrySet()) fs.add(new Fila(corto(g.getKey()), MusicaService.cuantas(g.getValue().size()), "carpeta", g.getKey())); break;
            case "listas":
                TextView nv = boton("+ Hacer una lista nueva"); nv.setOnClickListener(v -> listaNueva(null)); cab.addView(nv);
                fs.add(new Fila("Mis listas", null, "raya", ""));
                fs.add(new Fila("Mis favoritas", MusicaService.cuantas(Biblioteca.favoritas().size()), "favoritas", ""));
                fs.add(new Fila("Las más oídas", MusicaService.cuantas(Biblioteca.masOidas().size()), "masoidas", ""));
                fs.add(new Fila("Las últimas que llegaron", MusicaService.cuantas(Biblioteca.recientes().size()), "recientes", ""));
                for (String n : Biblioteca.nombresListas()) fs.add(new Fila(n, MusicaService.cuantas(Biblioteca.lista(n).size()), "lista", n));
                fs.add(new Fila("Se arman solas", null, "raya", ""));
                fs.add(new Fila("Hace rato no las oye", MusicaService.cuantas(Biblioteca.haceRato().size()), "hacerato", ""));
                fs.add(new Fila("Nunca las ha oído", MusicaService.cuantas(Biblioteca.nuncaOidas().size()), "nunca", ""));
                fs.add(new Fila("De esta hora", Biblioteca.PARTES[Biblioteca.parte()], "hora", ""));
                fs.add(new Fila("Cinco estrellas", MusicaService.cuantas(Biblioteca.cincoEstrellas().size()), "cinco", ""));
                fs.add(new Fila("Sorpréndame", "de todo un poco", "sorpresa", ""));
                break;
            case "album": cs = Biblioteca.grupos(c -> c.album.isEmpty() ? "Sin álbum" : c.album).get(aqui[1]); break;
            case "carpeta": cs = Biblioteca.grupos(c -> c.carpeta).get(aqui[1]); nombre = corto(aqui[1]); break;
            case "masoidas": cs = Biblioteca.masOidas(); nombre = "Las más oídas"; break;
            case "recientes": cs = Biblioteca.recientes(); nombre = "Las últimas que llegaron"; break;
            case "hacerato": cs = Biblioteca.haceRato(); nombre = "Hace rato no las oye"; break;
            case "nunca": cs = Biblioteca.nuncaOidas(); nombre = "Nunca las ha oído"; break;
            case "hora": cs = Biblioteca.deEstaHora(); nombre = "De esta hora"; break;
            case "cinco": cs = Biblioteca.cincoEstrellas(); nombre = "Cinco estrellas"; break;
            case "sorpresa": cs = Biblioteca.sorprendame(); nombre = "Sorpréndame"; break;
            case "cantante": cs = MusicaService.del("cantante", aqui[1]); hojaCantante(cab, fs, cs); break;
            case "cant_oidas": cs = new ArrayList<>(); for (Cancion c : MusicaService.del("cantante", aqui[1])) if (c.veces > 0) cs.add(c); cs.sort((x, y) -> y.veces - x.veces); nombre = "Lo más oído de " + aqui[1]; break;
            case "cant_otros": cs = conOtros(aqui[1]); nombre = aqui[1] + " con otros"; break;
            case "cant_discos": cab.addView(titulo("Discos de " + aqui[1]));
                for (Map.Entry<String, List<Cancion>> g : discosDe(aqui[1]).entrySet()) fs.add(new Fila(g.getKey(), MusicaService.cuantas(g.getValue().size()), "album", g.getKey())); break;
            case "favoritas": cs = Biblioteca.favoritas(); nombre = "Mis favoritas"; break;
            case "repetidas": cs = Biblioteca.repetidas(); nombre = "Repetidas"; break;
            case "dudosas": cs = dudosas(); nombre = "Ritmo por revisar"; break;
            case "cola": cs = MusicaService.cola; nombre = MusicaService.nombreCola; botonera(cab); break;
            default: cs = MusicaService.del(aqui[0], aqui[1]);
        }
        if (aqui[0].equals("buscar")) return;     // esa página se arma aparte
        final List<Cancion> canciones = cs == null ? new ArrayList<>() : cs;
        if (cs != null && !aqui[0].equals("cantante")) encabezado(cab, nombre, canciones);
        if (cs != null) for (int i = 0; i < canciones.size(); i++) fs.add(new Fila(canciones.get(i), i));
        final String nom = nombre;
        fijadosArriba(fs);
        lv = new ListView(this);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(RAYA));
        lv.setDividerHeight(1);
        lv.addHeaderView(cab, null, false);
        lv.setFastScrollEnabled(fs.size() > 40);
        lv.setAdapter(new Filas(fs, canciones, nom));
        cuerpo.removeAllViews();
        cuerpo.addView(lv);
        if (aqui[0].equals("cola") && MusicaService.pos > 3) lv.setSelection(MusicaService.pos);
    }

    void encabezado(LinearLayout cab, String nombre, List<Cancion> l) {
        long t = 0;
        for (Cancion c : l) t += c.duracion;
        cab.addView(titulo(nombre));
        if (l.isEmpty()) { cab.addView(texto(aqui[0].equals("cinco") ? "Póngale cinco estrellas a una canción mientras suena, y sale aquí." : aqui[0].equals("hacerato") ? "Aquí salen las que ya oyó y lleva más de un mes sin poner." : aqui[0].equals("hora") ? "La app va aprendiendo qué oye a esta hora." : "Todavía no hay canciones aquí.", 16, GRIS, false)); return; }
        cab.addView(texto(MusicaService.cuantas(l.size()) + " · " + Cancion.tiempo(t), 14, GRIS, false));
        if (aqui[0].equals("repetidas")) cab.addView(texto("Mismo título, cantante y duración. Con los tres puntos ve dónde está cada una y puede borrar la que sobra.", 14, NEGRO, false));
        LinearLayout f = fila();
        final List<Cancion> k = l; final String n = nombre;
        if (!aqui[0].equals("cola")) {
            TextView a = boton("Play"), b = boton("Al azar");
            a.setOnClickListener(v -> ponerLista(k, 0, n)); b.setOnClickListener(v -> ponerLista(Biblioteca.alAzar(k), 0, n + ", al azar"));
            f.addView(a, lp(0, -2, 0, 6, 8, 4, 1)); f.addView(b, lp(0, -2, 0, 6, 0, 4, 1));
        }
        TextView g = botonBorde(aqui[0].equals("cola") ? "Guardar esta lista" : aqui[0].equals("lista") ? "Borrar lista" : "Guardar");
        g.setOnClickListener(v -> { if (aqui[0].equals("lista")) borrarLista(aqui[1]); else listaNueva(k); });
        f.addView(g, lp(0, -2, aqui[0].equals("cola") ? 0 : 8, 6, 0, 4, 1));
        cab.addView(f);
    }

    LinearLayout conBoton(String t, String b, int ic, View.OnClickListener k) {
        LinearLayout f = fila();
        f.addView(titulo(t), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout q = fila(); q.setPadding(dp(10), dp(5), dp(12), dp(5)); q.setBackground(fondo(Color.WHITE, 8, AZUL)); q.setOnClickListener(k); q.setContentDescription(b);
        ImageView i = new ImageView(this); i.setImageResource(ic); i.setColorFilter(AZUL); q.addView(i, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView x = texto(b, 15, AZUL, true); x.setPadding(dp(6), 0, 0, 0); q.addView(x);
        f.addView(q);
        f.setPadding(0, dp(2), 0, dp(4));
        return f;
    }

    void cantantes(LinearLayout cab, List<Fila> fs) {
        cab.addView(conBoton("Cantantes", "Agregar", R.drawable.ic_cantante, v -> ex.agregarCantante()));
        Map<String, List<Cancion>> g = Biblioteca.grupos(Cancion::quien);
        final int rep = Biblioteca.repetidos().size();
        if (rep > 0) {
            LinearLayout f = fila(); f.setBackground(fondo(AMARILLO, 8, 0)); f.setPadding(dp(10), dp(6), dp(6), dp(6));
            f.addView(texto(rep == 1 ? "1 cantante con el nombre repetido" : rep + " cantantes con el nombre repetido", 15, 0xFF412402, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView b = texto("Juntar", 15, 0xFF412402, true); b.setPadding(dp(10), dp(8), dp(10), dp(8)); b.setBackground(fondo(0xFFFAC775, 8, 0)); b.setOnClickListener(v -> ex.juntar()); f.addView(b);
            cab.addView(f, lp(-1, -2, 0, 2, 0, 4));
        }
        // la fila de letras: un toque y salta
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(this); h.setHorizontalScrollBarEnabled(false);
        LinearLayout le = fila(); h.addView(le); cab.addView(h);
        char antes = 0;
        for (Map.Entry<String, List<Cancion>> e : g.entrySet()) {
            String n = e.getKey(), rit = Biblioteca.ritmoDe(e.getValue());
            String k = Ritmos.limpio(n);
            char c = k.isEmpty() ? '#' : Character.isDigit(k.charAt(0)) ? '#' : Character.toUpperCase(k.charAt(0));
            if (c != antes) {
                antes = c;
                final Fila[] a = new Fila[1];
                TextView t = texto("" + c, 17, AZUL, true); t.setGravity(Gravity.CENTER); t.setPadding(dp(11), dp(6), dp(11), dp(6));
                final String primero = n;
                t.setOnClickListener(v -> { Filas ad = filas(); if (ad != null) for (int i = 0; i < ad.l.size(); i++) if (primero.equals(ad.l.get(i).valor) && !ad.l.get(i).t.startsWith("▲")) { lv.setSelection(i + lv.getHeaderViewsCount()); break; } });
                le.addView(t);
            }
            fs.add(new Fila(n, e.getValue().size() + (rit.isEmpty() ? e.getValue().size() == 1 ? " canción" : " canciones" : " · " + rit), "cantante", n));
        }
    }
    Filas filas() { if (lv == null) return null; android.widget.ListAdapter a = lv.getAdapter(); if (a instanceof android.widget.HeaderViewListAdapter) a = ((android.widget.HeaderViewListAdapter) a).getWrappedAdapter(); return a instanceof Filas ? (Filas) a : null; }

    /** Los fijados van de primeros en su página. */
    void fijadosArriba(List<Fila> fs) {
        if (!(aqui[0].equals("cantantes") || aqui[0].equals("ritmos") || aqui[0].equals("listas") || aqui[0].equals("albumes"))) return;
        List<Fila> arriba = new ArrayList<>();
        for (String k : Extras.fijados(this)) for (Fila f : fs) if (f.c == null && (f.tipo + "|" + f.valor).equals(k)) { arriba.add(new Fila("▲ " + f.t, f.s, f.tipo, f.valor)); break; }
        if (arriba.isEmpty()) return;
        for (Fila a : arriba) fs.removeIf(f -> f.c == null && f.tipo.equals(a.tipo) && f.valor.equals(a.valor) && !aqui[0].equals("cantantes"));
        fs.addAll(0, arriba);
    }

    Map<String, List<Cancion>> discosDe(String n) { List<Cancion> l = new ArrayList<>(); for (Cancion c : MusicaService.del("cantante", n)) if (!Nombres.relleno(c.album)) l.add(c); return Biblioteca.grupos(l, c -> c.album); }
    /** Donde lo nombran sin ser el principal: «feat.», «con», «y». */
    List<Cancion> conOtros(String n) {
        List<Cancion> l = new ArrayList<>(); String k = Ritmos.limpio(n);
        if (k.length() < 4) return l;
        for (Cancion c : Biblioteca.todas) {
            String q = Ritmos.limpio(c.artista0 + " " + c.titulo0);
            if (c.artista.equals(n) ? Ritmos.tiene(q, "feat|ft|featuring|vs|duo|dueto") : (" " + q + " ").contains(" " + k + " ")) l.add(c);
        }
        return l;
    }
    void hojaCantante(LinearLayout cab, List<Fila> fs, List<Cancion> cs) {
        final String n = aqui[1], rit = Biblioteca.ritmoDe(cs);
        int col = Caratulas.COLORES[Math.abs(Ritmos.limpio(n).hashCode() % Caratulas.COLORES.length)];
        cab.setPadding(0, 0, 0, 0);
        LinearLayout h = col(); h.setGravity(Gravity.CENTER_HORIZONTAL); h.setPadding(dp(12), dp(12), dp(12), dp(8));
        h.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{col, oscuro(col)}));
        TextView i = texto(n.substring(0, 1).toUpperCase(), 30, col, true); i.setGravity(Gravity.CENTER); i.setBackground(fondo(Color.WHITE, 40, 0));
        h.addView(i, new LinearLayout.LayoutParams(dp(58), dp(58)));
        TextView t = texto(n, 22, Color.WHITE, true); t.setGravity(Gravity.CENTER); h.addView(t);
        TextView su = texto((rit.isEmpty() ? "" : rit + " · ") + MusicaService.cuantas(cs.size()), 15, Color.WHITE, false); su.setGravity(Gravity.CENTER); h.addView(su, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout b = fila();
        uno(b, conNombre(R.drawable.ic_play, "Play", Color.WHITE, v -> ponerLista(cs, 0, n)));
        uno(b, conNombre(R.drawable.ic_azar, "Al azar", Color.WHITE, v -> ponerLista(Biblioteca.alAzar(cs), 0, n + ", al azar")));
        uno(b, conNombre(R.drawable.ic_parecidas, "Parecidos", Color.WHITE, v -> { if (!cs.isEmpty()) parecidas(cs.get(new java.util.Random().nextInt(cs.size()))); }));
        uno(b, conNombre(R.drawable.ic_ritmo, "Ritmo", Color.WHITE, v -> { if (!n.equals("Sin cantante")) ex.escogerRitmo("¿Qué canta " + n + "?", r -> ex.ensenar(n, r)); }));
        uno(b, conNombre(R.drawable.ic_fijar, ex.fijo("cantante", n) ? "Soltar" : "Fijar", Color.WHITE, v -> ex.fijar("cantante", n)));
        uno(b, conNombre(R.drawable.ic_lista, "Guardar", Color.WHITE, v -> listaNueva(cs)));
        h.addView(b, lp(-1, -2, 0, 8, 0, 0));
        cab.addView(h);
        if (n.equals("Sin cantante")) return;
        int o = 0; for (Cancion c : cs) if (c.veces > 0) o++;
        int d = discosDe(n).size(), q = conOtros(n).size();
        if (o > 0) fs.add(new Fila("Sus más oídas", MusicaService.cuantas(o), "cant_oidas", n));
        if (d > 0) fs.add(new Fila("Sus discos", d == 1 ? "1 álbum" : d + " álbumes", "cant_discos", n));
        if (q > 0) fs.add(new Fila("Con otros", MusicaService.cuantas(q), "cant_otros", n));
        if (!fs.isEmpty()) fs.add(new Fila("Todas", null, "raya", ""));
    }
    static int oscuro(int c) { return Color.rgb(Color.red(c) * 2 / 5, Color.green(c) * 2 / 5, Color.blue(c) * 2 / 5); }

    /** «Ármeme una lista de»: un toque y suena. */
    void botonera(LinearLayout cab) {
        cab.addView(titulo("Ármeme una lista de"));
        LinearLayout f = null;
        int i = 0;
        for (Map.Entry<String, List<Cancion>> g : Biblioteca.familias().entrySet()) {
            if (i++ % 2 == 0) { f = fila(); cab.addView(f, lp(-1, -2, 0, 0, 0, 8)); }
            boolean es = MusicaService.nombreCola.equals(g.getKey() + ", al azar") && !MusicaService.cola.isEmpty();
            TextView b = texto(g.getKey(), 16, es ? 0xFF0C447C : NEGRO, es);
            b.setGravity(Gravity.CENTER); una(b);
            b.setPadding(dp(4), dp(8), dp(4), dp(8));
            b.setBackground(fondo(es ? CELESTE : Color.WHITE, 8, es ? AZUL : 0xFF878787));
            b.setOnClickListener(v -> { ponerLista(Biblioteca.alAzar(g.getValue()), 0, g.getKey() + ", al azar"); if (!aqui[0].equals("cola")) abrir("cola", ""); else pintar(); });
            f.addView(b, lp(0, -2, i % 2 == 1 ? 0 : 8, 0, 0, 0, 1));
        }
        if (i % 2 == 1 && f != null) f.addView(new View(this), lp(0, 1, 8, 0, 0, 0, 1));
    }

    List<Cancion> dudosas() { List<Cancion> l = new ArrayList<>(); for (Cancion c : Biblioteca.todas) if (c.duda) l.add(c); return l; }
    List<Cancion> sinFecha() { List<Cancion> l = new ArrayList<>(); for (Cancion c : Biblioteca.todas) if (c.anio == 0) l.add(c); return l; }
    void avisoDudas(LinearLayout cab) {
        final boolean ep = aqui[0].equals("epocas");
        int n = ep ? sinFecha().size() : dudosas().size();
        if (n == 0) return;
        LinearLayout f = fila();
        f.setBackground(fondo(AMARILLO, 8, 0));
        f.setPadding(dp(10), dp(6), dp(6), dp(6));
        TextView que = texto(MusicaService.cuantas(n) + (ep ? " sin fecha" : " con el ritmo en duda"), 15, 0xFF412402, false); que.setPadding(0, 0, dp(10), 0);
        f.addView(que, new LinearLayout.LayoutParams(0, -2, 1));
        if (!ep) {
            TextView o = texto("Oír", 15, 0xFF412402, true); o.setPadding(dp(12), dp(8), dp(12), dp(8)); o.setBackground(fondo(0xFFFAC775, 8, 0));
            o.setOnClickListener(v -> ex.queRitmo()); f.addView(o, lp(-2, -2, 0, 0, 8, 0));
        }
        TextView b = texto("Averiguar", 15, 0xFF412402, true);
        b.setPadding(dp(10), dp(8), dp(10), dp(8)); b.setBackground(fondo(0xFFFAC775, 8, 0));
        b.setOnClickListener(v -> averiguar());
        if (!ep) f.setOnClickListener(v -> abrir("dudosas", ""));
        f.addView(b);
        cab.addView(f, lp(-1, -2, 0, 2, 0, 4));
    }

    class Filas extends BaseAdapter {
        final List<Fila> l; final List<Cancion> cs; final String nombre;
        Filas(List<Fila> l, List<Cancion> cs, String nombre) { this.l = l; this.cs = cs; this.nombre = nombre; }
        @Override public int getCount() { return l.size(); }
        @Override public Object getItem(int i) { return l.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return l.get(i).c == null && l.get(i).tipo.equals("raya") ? 1 : 0; }
        @Override public View getView(int i, View v, ViewGroup g) {
            Fila x = l.get(i);
            if (x.c == null && x.tipo.equals("raya")) { TextView r = texto(x.t, 15, 0xFF0C447C, true); r.setBackgroundColor(CELESTE); r.setPadding(dp(12), dp(6), dp(12), dp(6)); r.setOnClickListener(w -> { }); return r; }
            LinearLayout f = v instanceof LinearLayout ? (LinearLayout) v : null;
            if (f == null) {
                f = fila();
                f.setPadding(dp(12), dp(7), dp(2), dp(7));
                LinearLayout t = col();
                TextView a = texto("", 16, NEGRO, false), b = texto("", 13, GRIS, false);
                una(a); una(b);
                t.addView(a); t.addView(b);
                f.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                TextView d = texto("", 14, NEGRO, false);
                d.setPadding(dp(8), dp(6), dp(4), dp(6));
                f.addView(d);
                ImageView m = icono(R.drawable.ic_mas, NEGRO, 24);
                m.setContentDescription("Más opciones");
                f.addView(m, new LinearLayout.LayoutParams(dp(42), dp(42)));
                TextView q = texto("", 18, Color.WHITE, true); q.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lq = new LinearLayout.LayoutParams(dp(38), dp(38)); lq.setMargins(0, 0, dp(10), 0);
                f.addView(q, 0, lq);
            }
            TextView ini = (TextView) f.getChildAt(0);
            LinearLayout t = (LinearLayout) f.getChildAt(1);
            TextView a = (TextView) t.getChildAt(0), b = (TextView) t.getChildAt(1), d = (TextView) f.getChildAt(2);
            View m = f.getChildAt(3);
            d.setOnClickListener(null); d.setClickable(false);
            if (x.c == null) {
                a.setText(x.t); b.setText(x.s); d.setText("›"); m.setVisibility(View.GONE);
                a.setTypeface(Typeface.DEFAULT); a.setTextColor(NEGRO); d.setTypeface(Typeface.DEFAULT);
                f.setBackgroundColor(Color.WHITE);
                f.setOnClickListener(w -> abrir(x.tipo, x.valor));
                f.setOnLongClickListener(w -> { if (!x.tipo.equals("cantante") && !x.tipo.equals("ritmo") && !x.tipo.equals("lista") && !x.tipo.equals("album")) return false; ex.fijar(x.tipo, x.valor); return true; });
                String z = Ritmos.limpio(x.t); ini.setVisibility(View.VISIBLE);
                ini.setText(z.isEmpty() ? "♪" : z.substring(0, 1).toUpperCase());
                ini.setBackground(fondo(Caratulas.COLORES[Math.abs(z.hashCode() % Caratulas.COLORES.length)], 7, 0));
                return f;
            }
            Cancion c = x.c;
            ini.setVisibility(View.GONE);
            boolean suena = c == MusicaService.actual() && (MusicaService.sonando || MusicaService.pausada);
            a.setText((x.n + 1) + ". " + c.titulo);
            b.setText(c.quien() + (c.ritmo.isEmpty() ? "" : " · " + c.ritmo) + (c.anio > 0 ? " · " + c.anio : "") + (c.estrellas > 0 ? " · " + "★★★★★".substring(0, c.estrellas) : ""));
            a.setTypeface(suena ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            a.setTextColor(suena ? 0xFF173404 : NEGRO);
            m.setVisibility(View.VISIBLE);
            f.setBackgroundColor(suena ? 0xFFEAF3DE : c.duda ? AMARILLO : Color.WHITE);
            d.setText(c.duda ? "Corregir" : c.tiempo());
            d.setTypeface(c.duda ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            if (c.duda) d.setOnClickListener(w -> corregir(c));
            f.setOnClickListener(w -> { cerrarTeclado(); ponerLista(cs, x.n, nombre); });
            f.setOnLongClickListener(w -> { opciones(m, c, cs, x.n); return true; });
            m.setOnClickListener(w -> opciones(m, c, cs, x.n));
            return f;
        }
    }

    // ================================================================ buscar, escribiendo o hablando

    EditText campo;
    ImageView mic;
    SpeechRecognizer oido;
    boolean silenciado;

    /** El campo queda quieto arriba y solo cambia la lista: así no se pierde el teclado. */
    void buscador() {
        LinearLayout t = col();
        LinearLayout f = fila(); f.setPadding(dp(12), dp(4), dp(4), dp(4));
        campo = new EditText(this);
        campo.setSingleLine();
        campo.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * escala());
        campo.setTextColor(NEGRO);
        campo.setHint("Un cantante, salsa vieja…");
        campo.setText(buscado);
        campo.setSelection(buscado.length());
        campo.setOnEditorActionListener((v, a, e) -> { cerrarTeclado(); return true; });
        f.addView(campo, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout bo = conNombre(R.drawable.ic_cerrar, "Borrar", NEGRO, v -> campo.setText(""), 24);
        bo.setVisibility(buscado.isEmpty() ? View.GONE : View.VISIBLE);
        f.addView(bo, new LinearLayout.LayoutParams(dp(54), -2));
        LinearLayout m = conNombre(R.drawable.ic_cantante, "Hablar", NEGRO, v -> hablar());
        mic = (ImageView) m.getChildAt(0);
        f.addView(m, new LinearLayout.LayoutParams(dp(56), -2));
        t.addView(f); t.addView(raya());
        lv = new ListView(this);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(RAYA)); lv.setDividerHeight(1);
        lv.setAdapter(new Filas(new ArrayList<>(), new ArrayList<>(), ""));
        t.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        cuerpo.removeAllViews(); cuerpo.addView(t);
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { buscado = e.toString(); bo.setVisibility(buscado.isEmpty() ? View.GONE : View.VISIBLE); ui.removeCallbacks(buscar); ui.postDelayed(buscar, 120); }
        });
        buscar.run();
    }
    static final java.util.concurrent.ExecutorService BUSCA = java.util.concurrent.Executors.newSingleThreadExecutor();
    volatile int vuelta;
    /** Busca por detrás; si usted sigue escribiendo, lo viejo se descarta. */
    final Runnable buscar = () -> {
        final int k = ++vuelta;
        final String q = buscado;
        BUSCA.execute(() -> {
            if (k != vuelta) return;
            final List<Fila> fs = new ArrayList<>();
            final List<Cancion> cs = q.trim().isEmpty() ? new ArrayList<>() : Ritmos.pedir(Biblioteca.todas, q);
            if (!q.trim().isEmpty()) {
                String z = Ritmos.limpio(q);
                Nombres.Quien con = Nombres.conocido(q);
                List<Fila> ca = new ArrayList<>(), otros = new ArrayList<>();
                for (Map.Entry<String, List<Cancion>> g : Biblioteca.grupos(Cancion::quien).entrySet()) {
                    if (g.getKey().equals("Sin cantante")) continue;
                    String n = Ritmos.limpio(g.getKey());
                    boolean es = n.startsWith(z) || con != null && con.nombre.equals(g.getKey());
                    if (es || (" " + n).contains(" " + z)) (es ? ca : otros).add(new Fila(g.getKey(), MusicaService.cuantas(g.getValue().size()), "cantante", g.getKey()));
                }
                ca.addAll(otros);
                if (!ca.isEmpty()) { fs.add(new Fila("Cantantes", null, "raya", "")); fs.addAll(ca.size() > 8 ? ca.subList(0, 8) : ca); }
                fs.add(new Fila(cs.isEmpty() ? "No encontré canciones con «" + q.trim() + "»" : "Canciones: " + cs.size(), null, "raya", ""));
                for (int i = 0; i < cs.size(); i++) fs.add(new Fila(cs.get(i), i));
            }
            ui.post(() -> { if (k == vuelta && aqui[0].equals("buscar") && lv != null) { lv.setFastScrollEnabled(fs.size() > 40); lv.setAdapter(new Filas(fs, cs, q.trim())); } });
        });
    };
    void cerrarTeclado() { View v = getCurrentFocus(); if (v != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0); }

    void hablar() {
        if (oido != null) { oidoParar(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, P_MIC); return; }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { aviso("Este celular no tiene el dictado de Google activado."); return; }
        silencio(true);
        oido = SpeechRecognizer.createSpeechRecognizer(this);
        oido.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { if (mic != null) mic.setColorFilter(0xFF3B6D11); if (campo != null) campo.setHint("Oyendo… diga qué quiere oír"); }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float r) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onError(int e) { oidoParar(); if (campo != null) campo.setHint("No le entendí. Toque Hablar otra vez"); }
            @Override public void onResults(Bundle b) { poner(b); oidoParar(); }
            @Override public void onPartialResults(Bundle b) { poner(b); }
            @Override public void onEvent(int t, Bundle b) { }
            void poner(Bundle b) { ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (l != null && !l.isEmpty() && !l.get(0).isEmpty() && campo != null) { campo.setText(l.get(0)); campo.setSelection(campo.length()); } }
        });
        oido.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
    }
    void oidoParar() {
        if (oido != null) { try { oido.destroy(); } catch (Exception ignored) { } oido = null; }
        if (mic != null) mic.setColorFilter(NEGRO);
        ui.postDelayed(() -> silencio(false), 500);
    }
    /** Calla el pito de Google (y la música) mientras oye. */
    void silencio(boolean si) {
        if (si == silenciado) return;
        silenciado = si;
        try { ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(AudioManager.STREAM_MUSIC, si ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); } catch (Exception ignored) { }
    }

    // ================================================================ controles

    void ponerLista(List<Cancion> l, int d, String n) {
        if (l.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !Datos.si(this, "pidio_aviso", false)) { Datos.poner(this, "pidio_aviso", true); requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, P_AVISO); }
        MusicaService.tocar(this, l, d, n);
    }
    void play() {
        if (MusicaService.actual() == null) { if (!Biblioteca.todas.isEmpty()) ponerLista(Biblioteca.alAzar(Biblioteca.todas), 0, "De todo un poco, al azar"); return; }
        MusicaService.play(this);
    }
    boolean pausaLarga() { MusicaService s = MusicaService.yo; if (s == null) return true; if (MusicaService.sonando) { s.pausar(); aviso("En pausa. Toque Play para seguir donde iba."); } return true; }
    void sigue() { if (MusicaService.yo != null) MusicaService.yo.siguiente(true); else if (!MusicaService.cola.isEmpty()) { MusicaService.pos = (MusicaService.pos + 1) % MusicaService.cola.size(); MusicaService.arrancar(this); } }
    void alAzar() {
        if (MusicaService.actual() == null) { play(); return; }
        if (MusicaService.yo != null) MusicaService.yo.mezclar(); else ponerLista(Biblioteca.alAzar(MusicaService.cola), 0, MusicaService.nombreCola);
        aviso("Lista revuelta");
        if (aqui[0].equals("cola")) pintar();
    }
    void favorita() { Cancion x = MusicaService.actual(); if (x == null) return; Biblioteca.favorita(this, x); alCambiar(); aviso(x.favorita ? "Guardada en Mis favoritas" : "Ya no está en Mis favoritas"); }
    void alternarMejora() {
        boolean si = !Efectos.mejorando(this);
        Datos.poner(this, "mejorar", si);
        MusicaService s = MusicaService.yo;
        if (s != null) { Cancion x = MusicaService.actual(); if (si && x != null) s.mejorarla(x); else s.efectos.aplicar(); }
        aviso(si ? "Mejorar encendido: arregla bajos y agudos de cada canción" : "Mejorar apagado: suena como viene el archivo");
        alCambiar();
    }

    /** Refresca todo lo que depende de la canción que suena. */
    void alCambiar() {
        Cancion x = MusicaService.actual();
        boolean so = MusicaService.sonando;
        int ic = so ? R.drawable.ic_stop : R.drawable.ic_play;
        bPlay.setImageResource(ic); gPlay.setImageResource(ic);
        tPlay.setText(so ? "Parar" : "Play"); gtPlay.setText(so ? "Parar" : "Play");
        miniT.setText(x == null ? "Toque Play" : x.titulo);
        miniA.setText(x == null ? "" : x.quien());
        gT.setText(x == null ? "" : x.titulo); gA.setText(x == null ? "" : x.quien());
        gR.setText(x == null ? "" : (x.ritmo.isEmpty() ? "" : x.ritmo) + (x.anio > 0 ? " · " + x.anio : ""));
        gTotal.setText(x == null ? "" : x.tiempo());
        int fv = x != null && x.favorita ? ROJO : Color.WHITE;
        bFav.setColorFilter(fv); gFav.setColorFilter(fv);
        boolean me = Efectos.mejorando(this);
        for (LinearLayout b : new LinearLayout[]{bMejorar, gMejorar}) { ((ImageView) b.getChildAt(0)).setColorFilter(me ? VERDE : Color.WHITE); ((TextView) b.getChildAt(1)).setTextColor(me ? VERDE : Color.WHITE); }
        int r = Datos.num(this, "repetir", 0);
        gRep.setColorFilter(r > 0 ? VERDE : Color.WHITE);
        gtRep.setText(r == 0 ? "Repetir" : r == 1 ? "Toda la lista" : "Esta sola"); gtRep.setTextColor(r > 0 ? VERDE : Color.WHITE);
        for (int i = 0; i < 5; i++) gEst[i].setColorFilter(x != null && x.estrellas > i ? 0xFFFFC83D : 0xFF8A8A8A);
        boolean ve = MusicaService.rapidez != 100, pe = MusicaService.pedA >= 0;
        ((ImageView) gVel.getChildAt(0)).setColorFilter(ve ? VERDE : Color.WHITE); ((TextView) gVel.getChildAt(1)).setText(ve ? MusicaService.rapidez + " %" : "Velocidad"); ((TextView) gVel.getChildAt(1)).setTextColor(ve ? VERDE : Color.WHITE);
        ((ImageView) gPed.getChildAt(0)).setColorFilter(pe ? VERDE : Color.WHITE); ((TextView) gPed.getChildAt(1)).setText(Extras.nombrePedazo()); ((TextView) gPed.getChildAt(1)).setTextColor(pe ? VERDE : Color.WHITE);
        if (ex.verVolumen != null) ex.verVolumen.run();
        if (x != pintada || vistas != Caratulas.cambios) {
            pintada = x; vistas = Caratulas.cambios;
            if (x == null) miniFoto.setImageDrawable(null);
            else new Thread(() -> { Bitmap b = Caratulas.de(this, x, 640); int c = Caratulas.fondo(b); ui.post(() -> { if (pintada == x) { miniFoto.setImageBitmap(b); gFoto.setImageBitmap(b); grande.setBackgroundColor(c); } }); }).start();
        }
        if (lv != null && lv.getAdapter() != null) {
            android.widget.ListAdapter a = lv.getAdapter();
            if (a instanceof android.widget.HeaderViewListAdapter) a = ((android.widget.HeaderViewListAdapter) a).getWrappedAdapter();
            ((BaseAdapter) a).notifyDataSetChanged();
        }
        if (carroPantalla != null) carroPantalla.run();
        if (eqRefrescar != null) eqRefrescar.run();
        ui.removeCallbacks(reloj);
        if (alFrente) ui.post(reloj);
    }
    void avance() {
        Cancion x = MusicaService.actual();
        int p = MusicaService.ahora();
        int m = x == null || x.duracion == 0 ? 0 : (int) Math.min(1000, p * 1000L / x.duracion);
        miniP.setProgress(m);
        if (!arrastrando && grande.getVisibility() == View.VISIBLE) { gBarra.setProgress(m); gAhora.setText(Cancion.tiempo(p)); }
    }
    final Runnable reloj = new Runnable() { @Override public void run() { avance(); if (MusicaService.sonando) ui.postDelayed(this, 1000); } };

    // ================================================================ opciones de una canción

    void opciones(View ancla, Cancion c, List<Cancion> donde, int n) {
        PopupMenu m = new PopupMenu(this, ancla);
        final boolean enLista = aqui[0].equals("lista") && donde != null, enCola = aqui[0].equals("cola") && donde != null;
        List<String> o = new ArrayList<>(Arrays.asList("Poner de siguiente", "Agregar a una lista", c.favorita ? "Quitar de favoritas" : "Marcar favorita", "Corregir ritmo o cantante", "Ver más del cantante", "Poner parecidas", "Estrellas", "Poner de timbre", "Buscar carátula", "Enviar", "Dónde está"));
        if (enLista) o.add("Quitar de esta lista");
        if (enCola && c != MusicaService.actual()) o.add("Quitar de la fila");
        if (Build.VERSION.SDK_INT >= 30) o.add("Borrar del celular");
        for (String s : o) m.getMenu().add(s);
        m.setOnMenuItemClickListener(i -> {
            switch (i.getTitle().toString()) {
                case "Poner de siguiente":
                    if (MusicaService.actual() == null) ponerLista(Collections.singletonList(c), 0, c.titulo);
                    else { MusicaService.cola.add(MusicaService.pos + 1, c); MusicaService.guardarCola(this); aviso("Suena después de esta"); if (aqui[0].equals("cola")) pintar(); }
                    break;
                case "Agregar a una lista": agregarA(c); break;
                case "Marcar favorita": case "Quitar de favoritas": Biblioteca.favorita(this, c); alCambiar(); if (aqui[0].equals("favoritas")) pintar(); break;
                case "Corregir ritmo o cantante": corregir(c); break;
                case "Ver más del cantante": grande.setVisibility(View.GONE); abrir("cantante", c.quien()); break;
                case "Poner parecidas": parecidas(c); break;
                case "Estrellas": new AlertDialog.Builder(this).setTitle(c.titulo).setItems(new String[]{"Sin estrellas", "★", "★★", "★★★", "★★★★", "★★★★★"}, (d, k) -> { Biblioteca.estrellas(this, c, k); alCambiar(); }).show(); break;
                case "Poner de timbre": ex.timbre(c); break;
                case "Buscar carátula": aviso("Buscando la foto del disco…"); new Thread(() -> { String s; try { s = Caratulas.trae(getApplicationContext(), c) ? "Esta canción ya trae su foto" : Caratulas.buscar(getApplicationContext(), c) ? "Lista la carátula" : "No encontré la foto de ese disco"; } catch (Exception e) { s = "No hay internet para buscarla"; } final String t = s; ui.post(() -> { aviso(t); alCambiar(); }); }).start(); break;
                case "Enviar":
                    startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, Biblioteca.uri(c)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Enviar canción")); break;
                case "Dónde está": dialogo(c.titulo, "Carpeta:\n" + corto(c.carpeta) + "\n\nArchivo:\n" + c.ruta.substring(c.ruta.lastIndexOf('/') + 1) + "\n\nPeso: " + String.format(java.util.Locale.US, "%.1f MB", c.peso / 1048576f) + "\nOída " + c.veces + (c.veces == 1 ? " vez" : " veces")); break;
                case "Quitar de esta lista": { List<Cancion> l = Biblioteca.lista(aqui[1]); if (n < l.size()) l.remove(n); Biblioteca.guardarLista(this, aqui[1], l); pintar(); break; }
                case "Quitar de la fila": if (n < MusicaService.cola.size() && n != MusicaService.pos) { MusicaService.cola.remove(n); if (n < MusicaService.pos) MusicaService.pos--; MusicaService.guardarCola(this); pintar(); } break;
                case "Borrar del celular": borrar(c); break;
            }
            return true;
        });
        m.show();
    }

    Cancion porBorrar;
    void borrar(Cancion c) {
        if (Build.VERSION.SDK_INT < 30) return;
        porBorrar = c;
        try { startIntentSenderForResult(MediaStore.createDeleteRequest(getContentResolver(), Collections.singletonList(Biblioteca.uri(c))).getIntentSender(), R_BORRAR, null, 0, 0, 0); } catch (Exception e) { aviso("El celular no dejó borrarla."); }
    }
    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d);
        if (q == R_BORRAR && r == RESULT_OK && porBorrar != null) { List<Cancion> l = new ArrayList<>(Biblioteca.todas); l.remove(porBorrar); Biblioteca.todas = l; int i = MusicaService.cola.indexOf(porBorrar); if (i >= 0 && i != MusicaService.pos) { MusicaService.cola.remove(i); if (i < MusicaService.pos) MusicaService.pos--; } porBorrar = null; pintar(); aviso("Borrada"); }
    }

    void corregir(Cancion c) {
        LinearLayout l = col();
        l.setPadding(dp(20), dp(4), dp(20), 0);
        l.addView(texto("Cantante", 14, GRIS, false));
        EditText a = caja(c.artista); l.addView(a);
        l.addView(texto("Año", 14, GRIS, false));
        EditText y = caja(c.anio > 0 ? "" + c.anio : ""); y.setInputType(InputType.TYPE_CLASS_NUMBER); l.addView(y);
        l.addView(texto("Ritmo (toque uno)", 14, GRIS, false));
        final String[] esc = {c.ritmo};
        final List<TextView> bs = new ArrayList<>();
        LinearLayout f = null;
        for (int i = 0; i < Ritmos.TODOS.length; i++) {
            if (i % 2 == 0) { f = fila(); l.addView(f, lp(-1, -2, 0, 6, 0, 0)); }
            String r = Ritmos.TODOS[i];
            TextView b = texto(r, 15, NEGRO, false);
            b.setGravity(Gravity.CENTER); una(b); b.setPadding(dp(2), dp(8), dp(2), dp(8));
            b.setBackground(fondo(r.equals(esc[0]) ? CELESTE : Color.WHITE, 8, r.equals(esc[0]) ? AZUL : 0xFF878787));
            b.setOnClickListener(v -> { esc[0] = r; for (TextView q : bs) { boolean s = q.getText().toString().equals(r); q.setBackground(fondo(s ? CELESTE : Color.WHITE, 8, s ? AZUL : 0xFF878787)); } });
            bs.add(b);
            f.addView(b, lp(0, -2, i % 2 == 0 ? 0 : 8, 0, 0, 0, 1));
        }
        ScrollView s = new ScrollView(this); s.addView(l);
        new AlertDialog.Builder(this).setTitle(c.titulo).setView(s).setNegativeButton("Cancelar", null).setPositiveButton("Guardar", (d, w) -> {
            int an = 0; try { an = Integer.parseInt(y.getText().toString().trim()); } catch (Exception ignored) { }
            Biblioteca.corregir(this, c, esc[0], a.getText().toString().trim(), an >= 1900 && an < 2100 ? an : 0, false);
            Biblioteca.guardarArreglos(this);
            int p = lv == null ? 0 : lv.getFirstVisiblePosition();
            Runnable fin = () -> { pintar(); if (lv != null) lv.setSelection(p); alCambiar(); };
            ex.otras(c, fin);
        }).show();
    }

    // ================================================================ listas

    void listaNueva(List<Cancion> con) {
        EditText e = caja("");
        e.setHint("Nombre, por ejemplo: Para la moto");
        FrameLayout f = new FrameLayout(this); f.setPadding(dp(20), 0, dp(20), 0); f.addView(e);
        new AlertDialog.Builder(this).setTitle(con == null ? "Lista nueva" : "Guardar " + MusicaService.cuantas(con.size())).setView(f).setNegativeButton("Cancelar", null).setPositiveButton("Guardar", (d, w) -> {
            String n = e.getText().toString().trim();
            if (n.isEmpty()) { aviso("Póngale un nombre a la lista"); return; }
            if (Biblioteca.nombresListas().contains(n)) { aviso("Ya hay una lista con ese nombre"); return; }
            if (con != null) { Biblioteca.guardarLista(this, n, con); aviso("Quedó en Mis listas"); if (aqui[0].equals("listas")) pintar(); }
            else escoger(n);
        }).show();
    }
    /** Marcar canciones con casillas para una lista. */
    void escoger(String n) {
        final List<Cancion> marcadas = new ArrayList<>(Biblioteca.lista(n));
        Dialog d = completo();
        LinearLayout l = col(); l.setBackgroundColor(Color.WHITE);
        l.addView(cabeza(d, n));
        EditText b = caja(""); b.setHint("Buscar para marcar");
        l.addView(b, lp(-1, -2, 12, 4, 12, 0));
        ListView v = new ListView(this);
        final List<Cancion> ve = new ArrayList<>(Biblioteca.todas);
        TextView g = boton("Guardar " + MusicaService.cuantas(marcadas.size()));
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return ve.size(); }
            @Override public Object getItem(int i) { return null; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View w, ViewGroup p) {
                CheckBox c = w instanceof CheckBox ? (CheckBox) w : new CheckBox(MainActivity.this);
                Cancion x = ve.get(i);
                c.setOnCheckedChangeListener(null);
                c.setText(x.titulo + "\n" + x.quien()); c.setTextColor(NEGRO); c.setMaxLines(2); c.setEllipsize(TextUtils.TruncateAt.END);
                c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15 * escala()); c.setPadding(dp(8), dp(8), dp(8), dp(8));
                c.setChecked(marcadas.contains(x));
                c.setOnCheckedChangeListener((q, s) -> { if (s) marcadas.add(x); else marcadas.remove(x); g.setText("Guardar " + MusicaService.cuantas(marcadas.size())); });
                return c;
            }
        };
        v.setAdapter(ad); v.setFastScrollEnabled(true);
        b.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int q, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int q, int c) { }
            @Override public void afterTextChanged(Editable e) { ve.clear(); ve.addAll(e.length() == 0 ? Biblioteca.todas : Ritmos.buscar(Biblioteca.todas, e.toString())); ad.notifyDataSetChanged(); }
        });
        l.addView(v, new LinearLayout.LayoutParams(-1, 0, 1));
        g.setOnClickListener(w -> { Biblioteca.guardarLista(this, n, marcadas); d.dismiss(); if (aqui[0].equals("listas") || aqui[0].equals("lista")) pintar(); aviso("Quedó en Mis listas"); });
        l.addView(g, lp(-1, -2, 12, 6, 12, 10));
        d.setContentView(l); d.show();
    }
    void agregarA(Cancion c) {
        List<String> n = Biblioteca.nombresListas(); n.add("+ Lista nueva");
        new AlertDialog.Builder(this).setTitle("Agregar a").setItems(n.toArray(new String[0]), (d, i) -> {
            if (i == n.size() - 1) { listaNueva(new ArrayList<>(Collections.singletonList(c))); return; }
            List<Cancion> l = Biblioteca.lista(n.get(i));
            if (l.contains(c)) { aviso("Ya está en esa lista"); return; }
            l.add(c); Biblioteca.guardarLista(this, n.get(i), l); aviso("Agregada a " + n.get(i));
        }).show();
    }
    void borrarLista(String n) {
        new AlertDialog.Builder(this).setTitle("¿Borrar la lista «" + n + "»?").setMessage("Solo se borra la lista. Las canciones siguen en el celular.").setNegativeButton("No", null)
                .setPositiveButton("Sí, borrar", (d, w) -> { Biblioteca.borrarLista(this, n); onBackPressed(); }).show();
    }

    // ================================================================ mis carpetas

    void pantallaCarpetas() {
        enCarpetas = true;
        tabs.setVisibility(View.GONE); abajo.setVisibility(View.GONE);
        LinearLayout e = hoja(); e.setGravity(Gravity.CENTER); e.addView(new ProgressBar(this)); e.addView(centro(texto("Buscando carpetas con música…", 17, NEGRO, false)));
        new Thread(() -> {
            List<Map.Entry<String, Integer>> l = Biblioteca.carpetas(this);
            ui.post(() -> mostrarCarpetas(l));
        }).start();
    }
    void mostrarCarpetas(List<Map.Entry<String, Integer>> l) {
        LinearLayout t = col();
        t.addView(titulo("Escoja las carpetas de música"), lp(-1, -2, 12, 8, 12, 0));
        Set<String> si = Datos.carpetas(this);
        if (l.isEmpty()) t.addView(texto("No encontré audios de más de 30 segundos en este celular.", 16, NEGRO, false), lp(-1, -2, 12, 4, 12, 0));
        ScrollView s = new ScrollView(this);
        LinearLayout f = col(); s.addView(f);
        TextView b = boton("");
        Runnable cuenta = () -> b.setText(si.isEmpty() ? "Marque una carpeta" : "Organizar " + (si.size() == 1 ? "1 carpeta" : si.size() + " carpetas"));
        for (Map.Entry<String, Integer> x : l) {
            LinearLayout r = fila();
            r.setPadding(dp(8), dp(4), dp(14), dp(4));
            CheckBox c = new CheckBox(this);
            c.setChecked(si.contains(x.getKey()));
            c.setClickable(false);
            r.addView(c);
            LinearLayout q = col();
            q.addView(texto(x.getKey().substring(x.getKey().lastIndexOf('/') + 1), 17, NEGRO, false)); q.addView(texto(corto(x.getKey()), 12, GRIS, false));
            r.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(texto("" + x.getValue(), 16, NEGRO, false));
            r.setOnClickListener(v -> { c.setChecked(!c.isChecked()); if (c.isChecked()) si.add(x.getKey()); else si.remove(x.getKey()); cuenta.run(); });
            f.addView(r); f.addView(raya());
        }
        t.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        cuenta.run();
        b.setOnClickListener(v -> { if (si.isEmpty()) { aviso("Marque por lo menos una carpeta"); return; } Datos.carpetas(this, si); enCarpetas = false; organizar(true); });
        t.addView(b, lp(-1, -2, 12, 8, 12, 10));
        cuerpo.removeAllViews(); cuerpo.addView(t);
    }
    static String corto(String r) { return r.replaceFirst("^/storage/emulated/0/?", "Celular/").replaceFirst("^/storage/[0-9A-F]{4}-[0-9A-F]{4}", "Tarjeta de memoria"); }

    // ================================================================ averiguar ritmos

    void averiguar() {
        List<Cancion> l = dudosas();
        for (Cancion c : sinFecha()) if (!l.contains(c)) l.add(c);
        if (l.isEmpty()) { aviso("Todas las canciones ya tienen ritmo y año"); return; }
        if (Datos.leer(this, "gemini").isEmpty()) { clave(true); return; }
        if (trabajando) return;
        trabajando = true;
        LinearLayout h = hoja(); h.setGravity(Gravity.CENTER);
        TextView t = texto("Averiguando ritmo y año de " + MusicaService.cuantas(l.size()) + "…", 18, NEGRO, true);
        ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); p.setMax(l.size());
        h.addView(centro(t)); h.addView(p, lp(-1, -2, 0, 14, 0, 14)); h.addView(centro(texto("Puede seguir oyendo música mientras tanto. Solo se envían los nombres, no los audios.", 15, GRIS, false)));
        new Thread(() -> {
            String m;
            try { int n = Gemini.averiguar(getApplicationContext(), l, (a, b) -> ui.post(() -> p.setProgress(a))); m = "Averigüé " + n + " de " + l.size() + ". Lo que sigue en amarillo lo corrige usted."; } catch (Exception e) { m = e.getMessage() == null ? "No se pudo averiguar" : e.getMessage(); }
            final String f = m;
            ui.post(() -> { trabajando = false; if (isFinishing()) return; pintar(); dialogo("Ritmos", f); });
        }).start();
    }
    void clave(boolean seguir) {
        LinearLayout l = col(); l.setPadding(dp(20), dp(4), dp(20), 0);
        l.addView(texto("Es la misma clave gratis que usa en ChpMusic.\n\n1. Toque «Sacar clave».\n2. Entre con su Gmail y toque «Create API key» (crear clave).\n3. Cópiela y péguela aquí.", 15, NEGRO, false));
        EditText e = caja(Datos.leer(this, "gemini")); e.setHint("Pegue aquí la clave"); l.addView(e);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Clave de Gemini").setView(l).setNeutralButton("Sacar clave", null).setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (x, w) -> { Datos.guardar(this, "gemini", e.getText().toString()); if (seguir && !Datos.leer(this, "gemini").isEmpty()) averiguar(); }).create();
        d.show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))));
    }

    // ================================================================ ecualizador

    Runnable eqRefrescar;

    void ecualizador() {
        Dialog d = completo();
        LinearLayout l = col(); l.setBackgroundColor(Color.WHITE);
        l.addView(cabeza(d, "Ecualizar"));
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true);
        LinearLayout t = col(); t.setPadding(dp(12), dp(8), dp(12), dp(12)); sv.addView(t);
        l.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        ex.volumen(t);
        t.addView(titulo("Mejorar: arregla bajos y agudos"));
        TextView me = boton("");
        TextView nota = texto("", 14, GRIS, false);
        t.addView(me); t.addView(nota, lp(-1, -2, 0, 4, 0, 6));
        EqView eq = new EqView(this);
        eq.v = Efectos.encendido(this) ? Efectos.manual(this) : new float[Oido.N];
        t.addView(eq, new LinearLayout.LayoutParams(-1, dp(230)));
        t.addView(titulo("Sonidos listos"));
        final List<TextView> bs = new ArrayList<>();
        Runnable marcar = () -> { for (TextView b : bs) { boolean s = Arrays.equals(Efectos.SONIDOS.get(b.getText().toString()), eq.v); b.setBackground(fondo(s ? CELESTE : Color.WHITE, 8, s ? AZUL : 0xFF878787)); } };
        Runnable guardar = () -> {
            boolean algo = false; for (float x : eq.v) if (x != 0) algo = true;
            Datos.prefs(this).edit().putString("bandas", Datos.numeros(eq.v).toString()).putBoolean("eq", algo).apply();
            if (MusicaService.yo != null) MusicaService.yo.efectos.aplicar();
            marcar.run();
        };
        eq.alMover = guardar;
        LinearLayout f = null; int i = 0;
        for (String n : Efectos.SONIDOS.keySet()) {
            if (i % 3 == 0) { f = fila(); t.addView(f, lp(-1, -2, 0, 0, 0, 8)); }
            TextView b = texto(n, 14, NEGRO, false); b.setGravity(Gravity.CENTER); una(b); b.setPadding(dp(2), dp(9), dp(2), dp(9));
            b.setOnClickListener(v -> { eq.v = Efectos.SONIDOS.get(n).clone(); eq.invalidate(); guardar.run(); });
            bs.add(b); f.addView(b, lp(0, -2, i % 3 == 0 ? 0 : 6, 0, 0, 0, 1)); i++;
        }
        TextView comp = botonBorde("Mantenga oprimido para oír sin mejora");
        comp.setOnTouchListener((v, e) -> {
            MusicaService s = MusicaService.yo;
            if (s != null && (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)) { s.efectos.sinNada = e.getAction() == MotionEvent.ACTION_DOWN; s.efectos.aplicar(); v.setBackground(fondo(s.efectos.sinNada ? AMARILLO : Color.WHITE, 8, AZUL)); }
            return true;
        });
        t.addView(comp, lp(-1, -2, 0, 6, 0, 0));
        eqRefrescar = () -> {
            boolean m = Efectos.mejorando(this);
            me.setText(m ? "Mejorar: encendido" : "Que la app ecualice sola");
            me.setBackground(fondo(m ? 0xFF3B6D11 : AZUL, 8, 0));
            MusicaService s = MusicaService.yo;
            float[] j = s == null || !m ? null : s.efectos.mejora;
            eq.auto = j;
            nota.setText(!m ? "La app oye cada canción y le empareja bajos, voces y agudos." : j == null ? (MusicaService.sonando ? "Oyendo la canción para emparejarla…" : "Ponga una canción y la app la empareja.") : "Verde: lo que la app le puso a esta canción. Azul: lo que mueve usted.");
            eq.invalidate();
        };
        me.setOnClickListener(v -> alternarMejora());
        eqRefrescar.run(); marcar.run();
        d.setOnDismissListener(x -> { eqRefrescar = null; ex.verVolumen = null; if (MusicaService.yo != null) { MusicaService.yo.efectos.sinNada = false; MusicaService.yo.efectos.aplicar(); } });
        d.setContentView(l); d.show();
    }

    // ================================================================ parlantes Bluetooth

    BroadcastReceiver btOye;
    final List<BluetoothDevice> cerca = new ArrayList<>();
    LinearLayout btLista;
    TextView btEstado;

    static BluetoothAdapter bt(Context c) { android.bluetooth.BluetoothManager m = (android.bluetooth.BluetoothManager) c.getSystemService(BLUETOOTH_SERVICE); return m == null ? null : m.getAdapter(); }
    String[] permisosBt() { return Build.VERSION.SDK_INT >= 31 ? new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN} : new String[]{Manifest.permission.ACCESS_FINE_LOCATION}; }
    boolean btPermitido() { for (String p : permisosBt()) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false; return true; }

    void parlantes() {
        Dialog d = completo();
        LinearLayout l = col(); l.setBackgroundColor(Color.WHITE);
        l.addView(cabeza(d, "Parlante"));
        ScrollView s = new ScrollView(this);
        btLista = col(); btLista.setPadding(dp(12), dp(4), dp(12), dp(12)); s.addView(btLista);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView b = boton("Buscar parlantes cerca");
        b.setOnClickListener(v -> { if (!btPermitido()) requestPermissions(permisosBt(), P_BT); else buscarBt(); });
        l.addView(b, lp(-1, -2, 12, 6, 12, 10));
        cerca.clear();
        listaBt("");
        d.setOnDismissListener(x -> { btParar(); btLista = null; });
        d.setContentView(l); d.show();
    }

    @SuppressWarnings("MissingPermission")
    void listaBt(String estado) {
        if (btLista == null) return;
        btLista.removeAllViews();
        btLista.addView(titulo("Sonando por"));
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        List<String> ya = new ArrayList<>();
        boolean hay = false;
        for (AudioDeviceInfo a : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t = a.getType();
            String n = t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ? "Este celular" : t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_USB_HEADSET ? "Audífonos de cable"
                    : t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == 26 || t == 27 ? "" + a.getProductName() : t == AudioDeviceInfo.TYPE_HDMI ? "Televisor" : t == AudioDeviceInfo.TYPE_USB_DEVICE ? "Aparato USB" : null;
            if (n == null || ya.contains(n)) continue;
            ya.add(n); hay = true;
            boolean es = MusicaService.salida == a.getId();
            btLista.addView(filaBt(n, es ? "Escogido" : t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ? "Tocar para usarlo" : "Conectado", es, v -> { MusicaService.salirPor(es ? 0 : a.getId()); listaBt(""); }));
        }
        if (!hay) btLista.addView(texto("No encontré por dónde sonar.", 15, GRIS, false));
        BluetoothAdapter b = bt(this);
        if (b == null) { btLista.addView(texto("Este aparato no tiene Bluetooth.", 15, GRIS, false)); return; }
        if (!btPermitido()) { btLista.addView(texto("Para ver sus parlantes, toque «Buscar parlantes cerca» y dé el permiso.", 15, GRIS, false), lp(-1, -2, 0, 12, 0, 0)); return; }
        try {
            btLista.addView(titulo("Mis parlantes"));
            int n = 0;
            for (BluetoothDevice x : b.getBondedDevices()) if (deAudio(x) && !ya.contains(nombre(x))) { n++; btLista.addView(filaBt(nombre(x), "Tocar para conectar", false, v -> conectar(x))); }
            if (n == 0) btLista.addView(texto("Los demás parlantes guardados salen aquí.", 14, GRIS, false));
            if (!estado.isEmpty() || !cerca.isEmpty()) {
                btLista.addView(titulo("Cerca"));
                for (BluetoothDevice x : cerca) btLista.addView(filaBt(nombre(x), "Nuevo: tocar para unirlo", false, v -> conectar(x)));
                btEstado = texto(estado, 15, GRIS, false); btLista.addView(btEstado, lp(-1, -2, 0, 8, 0, 0));
            }
        } catch (SecurityException e) { btLista.addView(texto("Falta el permiso de Bluetooth.", 15, GRIS, false)); }
        TextView aj = texto("Abrir los ajustes de Bluetooth del celular", 15, AZUL, true);
        aj.setPadding(0, dp(16), 0, dp(10));
        aj.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        btLista.addView(aj);
    }
    View filaBt(String t, String s, boolean es, View.OnClickListener k) {
        LinearLayout f = fila();
        f.setPadding(dp(10), dp(8), dp(10), dp(8));
        f.setBackground(fondo(es ? CELESTE : Color.WHITE, 8, es ? AZUL : RAYA));
        f.addView(icono(R.drawable.ic_parlante, es ? AZUL : NEGRO, 26), new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout c = col(); c.setPadding(dp(8), 0, 0, 0);
        c.addView(texto(t, 16, NEGRO, es)); c.addView(texto(s, 13, GRIS, false));
        f.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        f.setOnClickListener(k);
        f.setLayoutParams(lp(-1, -2, 0, 6, 0, 0));
        return f;
    }
    @SuppressWarnings("MissingPermission")
    static String nombre(BluetoothDevice x) { try { String n = x.getName(); return n == null || n.isEmpty() ? "Sin nombre" : n; } catch (SecurityException e) { return "Sin nombre"; } }
    @SuppressWarnings("MissingPermission")
    static boolean deAudio(BluetoothDevice x) { try { BluetoothClass c = x.getBluetoothClass(); return c != null && (c.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO || c.hasService(BluetoothClass.Service.RENDER)); } catch (SecurityException e) { return false; } }

    @SuppressWarnings("MissingPermission")
    void buscarBt() {
        BluetoothAdapter b = bt(this);
        if (b == null) return;
        try {
            if (!b.isEnabled()) { startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); aviso("Prenda el Bluetooth y toque Buscar otra vez"); return; }
            btParar(); cerca.clear();
            btOye = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if (BluetoothDevice.ACTION_FOUND.equals(i.getAction())) {
                        @SuppressWarnings("deprecation") BluetoothDevice x = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        if (x != null && deAudio(x) && x.getBondState() != BluetoothDevice.BOND_BONDED && !cerca.contains(x)) { cerca.add(x); listaBt("Buscando…"); }
                    } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction())) listaBt(cerca.isEmpty() ? "No vi ninguno. Ponga el parlante en modo de unir (la luz titila) y busque otra vez." : "Esos son los que hay cerca.");
                    else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(i.getAction())) {
                        @SuppressWarnings("deprecation") BluetoothDevice x = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        if (x != null && x.getBondState() == BluetoothDevice.BOND_BONDED) { cerca.remove(x); conectar(x); }
                    }
                }
            };
            IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED); f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            registerReceiver(btOye, f);
            boolean va = b.startDiscovery();
            listaBt(va ? "Buscando… ponga el parlante en modo de unir (la luz titila)." : "El celular no dejó buscar. En Android 11 o menor, prenda la ubicación (GPS) y busque otra vez.");
        } catch (SecurityException e) { aviso("Falta el permiso de Bluetooth"); }
    }
    /** Une el parlante si es nuevo y le pide al celular que lo conecte. Si el celular no deja, abre los ajustes. */
    @SuppressWarnings("MissingPermission")
    void conectar(BluetoothDevice x) {
        BluetoothAdapter b = bt(this);
        if (b == null) return;
        try {
            b.cancelDiscovery();
            if (x.getBondState() != BluetoothDevice.BOND_BONDED) { aviso("Uniendo " + nombre(x) + "…"); x.createBond(); return; }
            aviso("Conectando " + nombre(x) + "…");
            b.getProfileProxy(getApplicationContext(), new android.bluetooth.BluetoothProfile.ServiceListener() {
                @Override public void onServiceConnected(int p, android.bluetooth.BluetoothProfile a) {
                    boolean ok = false;
                    try { ok = a.getConnectionState(x) == android.bluetooth.BluetoothProfile.STATE_CONNECTED || Boolean.TRUE.equals(a.getClass().getMethod("connect", BluetoothDevice.class).invoke(a, x)); } catch (Throwable ignored) { }
                    final boolean pidio = ok;
                    ui.postDelayed(() -> {
                        boolean con = false;
                        try { con = a.getConnectionState(x) == android.bluetooth.BluetoothProfile.STATE_CONNECTED; } catch (Exception ignored) { }
                        b.closeProfileProxy(p, a);
                        if (isFinishing()) return;
                        if (con) { aviso("Listo: suena por " + nombre(x)); listaBt(""); }
                        else { aviso("Toque " + nombre(x) + " en esta pantalla para conectarlo"); startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
                    }, pidio ? 5000 : 2500);
                }
                @Override public void onServiceDisconnected(int p) { }
            }, android.bluetooth.BluetoothProfile.A2DP);
        } catch (SecurityException e) { aviso("Falta el permiso de Bluetooth"); }
    }
    @SuppressWarnings("MissingPermission")
    void btParar() { if (btOye != null) { try { unregisterReceiver(btOye); } catch (Exception ignored) { } btOye = null; } try { BluetoothAdapter b = bt(this); if (b != null && btPermitido()) b.cancelDiscovery(); } catch (Exception ignored) { } }

    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) {
        super.onRequestPermissionsResult(q, p, r);
        if (q == P_MUSICA) {
            if (tienePermiso()) entrar();
            else if (!shouldShowRequestPermissionRationale(permisoMusica())) { aviso("Dé el permiso de música y audio en esta pantalla"); startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
        } else if (q == P_MIC && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) hablar();
        else if (q == P_BT) { if (btPermitido()) buscarBt(); else aviso("Sin ese permiso no puedo ver los parlantes"); }
    }

    // ================================================================ carro

    Runnable carroPantalla;

    /** Botones grandotes para el carro que no tiene Android Auto. */
    void modoCarro() {
        Dialog d = completo();
        LinearLayout l = col(); l.setBackgroundColor(Color.BLACK); l.setPadding(dp(12), dp(8), dp(12), dp(16));
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout a = fila();
        a.addView(texto("Modo carro", 20, Color.WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        a.addView(conNombre(R.drawable.ic_cerrar, "Cerrar", Color.WHITE, v -> d.dismiss()), new LinearLayout.LayoutParams(dp(64), -2));
        l.addView(a);
        TextView t = texto("", 30, Color.WHITE, true), q = texto("", 22, 0xFFD1D1D1, false);
        t.setMaxLines(3); t.setEllipsize(TextUtils.TruncateAt.END); t.setGravity(Gravity.CENTER); q.setGravity(Gravity.CENTER); una(q);
        l.addView(t, lp(-1, 0, 0, 10, 0, 0, 1)); l.addView(q);
        LinearLayout pl = conNombre(R.drawable.ic_play, "Play", Color.WHITE, v -> play(), 110);
        l.addView(pl, lp(-1, -2, 0, 12, 0, 12));
        LinearLayout f = fila();
        uno(f, conNombre(R.drawable.ic_anterior, "Anterior", Color.WHITE, v -> { if (MusicaService.yo != null) MusicaService.yo.anterior(); }, 88));
        uno(f, conNombre(R.drawable.ic_siguiente, "Siguiente", Color.WHITE, v -> sigue(), 88));
        l.addView(f);
        carroPantalla = () -> {
            Cancion x = MusicaService.actual();
            t.setText(x == null ? "Toque Play" : x.titulo); q.setText(x == null ? "" : x.quien());
            ((ImageView) pl.getChildAt(0)).setImageResource(MusicaService.sonando ? R.drawable.ic_stop : R.drawable.ic_play); ((TextView) pl.getChildAt(1)).setText(MusicaService.sonando ? "Parar" : "Play");
        };
        carroPantalla.run();
        d.setOnDismissListener(x -> carroPantalla = null);
        d.setContentView(l); d.show();
    }
    void ayudaCarro() {
        dialogo("Android Auto", "Para que ChpDiscoteca salga en la pantalla del carro, una sola vez:\n\n1. Abra Ajustes del celular y busque «Android Auto».\n2. Baje hasta «Versión» y tóquela varias veces, hasta que salga «Modo desarrollador». Toque Aceptar.\n3. Toque los tres puntos de arriba.\n4. Toque «Ajustes para desarrolladores».\n5. Marque «Fuentes desconocidas».\n6. Vuelva atrás y toque «Personalizar el menú de aplicaciones».\n7. Marque ChpDiscoteca.\n8. Desconecte y vuelva a conectar el celular al carro.\n\nSe necesita porque la app no viene de la Play Store.\n\nSi el carro solo tiene Bluetooth: conéctelo en Parlante. Los botones del timón cambian la canción.");
    }

    // ================================================================ menú ☰

    void menu() {
        String[] o = {"Actualizar: buscar discos nuevos", "Mis carpetas", "¿Qué ritmo es? (oír las dudosas)", "Averiguar ritmos con Gemini", "Agregar un cantante", "Juntar cantantes repetidos", "Álbumes", "Ver por carpeta", "Repetidas", "Volumen parejo", "Dormir: apagar sola", "Mezcla suave entre canciones", "Modo carro", "Android Auto",
                "Botones en la pantalla del celular", "Buscar carátulas solas: " + (Datos.si(this, "caratulas", true) ? "SÍ (con Wi-Fi)" : "NO"), "Tamaño de la letra", "Clave de Gemini", "Informe para Claude", "Ayuda"};
        new AlertDialog.Builder(this).setTitle("ChpDiscoteca " + Datos.VERSION).setItems(o, (d, i) -> {
            if (!Biblioteca.cargada && (i >= 2 && i <= 8)) { aviso("Primero escoja las carpetas"); return; }
            switch (i) {
                case 0: if (tienePermiso()) actualizar(); else pedirMusica(); break;
                case 1: if (tienePermiso()) pantallaCarpetas(); else pedirMusica(); break;
                case 2: ex.queRitmo(); break;
                case 3: averiguar(); break;
                case 4: ex.agregarCantante(); break;
                case 5: ex.juntar(); break;
                case 6: abrir("albumes", ""); break;
                case 7: abrir("porcarpeta", ""); break;
                case 8: abrir("repetidas", ""); break;
                case 9: ecualizador(); break;
                case 10: dormir(); break;
                case 11: mezcla(); break;
                case 12: modoCarro(); break;
                case 13: ayudaCarro(); break;
                case 14: ex.enPantalla(); break;
                case 15: Datos.poner(this, "caratulas", !Datos.si(this, "caratulas", true)); aviso(Datos.si(this, "caratulas", true) ? "Busca la foto del disco cuando no la trae, solo con Wi-Fi" : "No busca fotos en internet"); break;
                case 16: letra(); break;
                case 17: clave(false); break;
                case 18: informar(); break;
                default: ayuda();
            }
        }).setNegativeButton("Cerrar", null).show();
    }
    void dormir() {
        final int[] m = {0, 15, 30, 45, 60, 90, -1};
        String[] t = {"No apagar", "En 15 minutos", "En 30 minutos", "En 45 minutos", "En 1 hora", "En hora y media", "Al terminar esta canción"};
        new AlertDialog.Builder(this).setTitle("Dormir").setItems(t, (d, i) -> { MusicaService.dormirA = m[i] <= 0 ? m[i] : System.currentTimeMillis() + m[i] * 60000L; aviso(i == 0 ? "No se apaga sola" : t[i] + " baja el volumen y se apaga"); if (MusicaService.yo != null) MusicaService.yo.latir(); }).show();
    }
    void mezcla() {
        final int[] s = {0, 2, 4, 6, 8, 12};
        String[] t = {"Sin mezcla", "2 segundos", "4 segundos", "6 segundos", "8 segundos", "12 segundos"};
        int ya = 0; for (int i = 0; i < s.length; i++) if (s[i] == Datos.num(this, "cruce", 0)) ya = i;
        new AlertDialog.Builder(this).setTitle("Una canción entra mientras la otra se va").setSingleChoiceItems(t, ya, (d, i) -> { Datos.ponerNum(this, "cruce", s[i]); d.dismiss(); aviso(t[i]); }).show();
    }
    void letra() {
        final int[] p = {85, 100, 115, 130, 150};
        String[] t = {"85 %", "100 %", "115 %", "130 %", "150 %"};
        int ya = 1; for (int i = 0; i < p.length; i++) if (p[i] == Datos.num(this, "letra", 100)) ya = i;
        new AlertDialog.Builder(this).setTitle("Tamaño de la letra").setSingleChoiceItems(t, ya, (d, i) -> { Datos.ponerNum(this, "letra", p[i]); d.dismiss(); botonesTab.clear(); pintada = null; armar(); if (Biblioteca.cargada) pintar(); else entrar(); alCambiar(); }).show();
    }
    void informar() {
        int d = dudosas().size();
        String s = informe() + "\nCanciones: " + Biblioteca.todas.size() + " · por averiguar: " + d + "\nEcualizador: " + (MusicaService.yo == null ? "sin prender" : MusicaService.yo.efectos.motor) + "\nÚltima falla: " + (Datos.leer(this, "falla").isEmpty() ? "ninguna" : Datos.leer(this, "falla"));
        Datos.texto(new File(Datos.carpeta(this), "informe.txt"), s);
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("informe", s));
        dialogo("Informe copiado", "Péguelo en el chat de Claude y cuente qué pasó. También quedó en Descargas/MiBarra/ChpDiscoteca/informe.txt\n\n" + (s.length() > 500 ? s.substring(0, 500) + "…" : s));
    }
    void ayuda() {
        dialogo("Ayuda", "ENTRAR\nAbre con la lista guardada. Cuando cargue discos nuevos, toque Actualizar.\n\nATRÁS (←)\nVuelve un paso. La reversa del celular hace lo mismo. Para salir está la ✕.\n\nPLAY\nUn toque inicia y otro para. Manténgalo oprimido para dejarla en pausa. Deslice el dedo sobre la canción para cambiarla.\n\nRITMOS\nAmarillo: el ritmo está en duda. Toque Corregir, o toque Oír y la app le propone. Si corrige una, le pregunta si cambia todas las de ese cantante.\n\nCANTANTES\nToque una letra para saltar. Agregar: enseñe uno que falte. Deje oprimido un nombre para fijarlo arriba.\n\nVOLUMEN PAREJO (en Ecualizar)\nTodas suenan igual de duro. No toca los archivos.\n\nMEJORAR\nVerde = encendido. Arregla bajos y agudos.\n\nPANTALLA GRANDE\nToque la canción de abajo. Ahí están la letra, la velocidad, las parecidas, el pedazo y las estrellas.\n\nPEDAZO\nUn toque donde empieza, otro donde termina, y otro para soltarlo.\n\nTRES PUNTOS\nPoner de siguiente, agregar a una lista, timbre, carátula, enviar o borrar.\n\nBUSCAR\nEscriba o diga un cantante, «salsa vieja» o «rock de los 80».\n\nSus archivos no se mueven ni se cambian. Las listas quedan también en Descargas/MiBarra/ChpDiscoteca/Listas.");
    }
    void salir() { MusicaService.rapidez = 100; if (MusicaService.yo != null) MusicaService.yo.cerrar(); finishAndRemoveTask(); }

    // ================================================================ piezas

    float escala() { return Datos.num(this, "letra", 100) / 100f; }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    LinearLayout col() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout fila() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    TextView texto(String s, float t, int c, boolean g) { TextView v = new TextView(this); v.setText(s); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, t * escala()); v.setTextColor(c); if (g) v.setTypeface(Typeface.DEFAULT_BOLD); return v; }
    void una(TextView t) { t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); }
    TextView centro(TextView t) { t.setGravity(Gravity.CENTER); t.setPadding(0, dp(8), 0, 0); return t; }
    TextView titulo(String s) { TextView t = texto(s, 18, NEGRO, true); t.setPadding(0, dp(6), 0, dp(6)); return t; }
    TextView boton(String s) { TextView t = texto(s, 16, Color.WHITE, true); t.setGravity(Gravity.CENTER); una(t); t.setPadding(dp(6), dp(11), dp(6), dp(11)); t.setBackground(fondo(AZUL, 8, 0)); return t; }
    TextView botonBorde(String s) { TextView t = texto(s, 16, AZUL, true); t.setGravity(Gravity.CENTER); una(t); t.setPadding(dp(4), dp(10), dp(4), dp(10)); t.setBackground(fondo(Color.WHITE, 8, AZUL)); return t; }
    EditText caja(String s) { EditText e = new EditText(this); e.setText(s); e.setSingleLine(); e.setTextColor(NEGRO); e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17 * escala()); return e; }
    GradientDrawable fondo(int c, int r, int borde) { GradientDrawable g = new GradientDrawable(); g.setColor(c); g.setCornerRadius(dp(r)); if (borde != 0) g.setStroke(dp(1), borde); return g; }
    View raya() { View v = new View(this); v.setBackgroundColor(RAYA); v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1)); return v; }
    ImageView icono(int r, int c, int t) { ImageView i = new ImageView(this); i.setImageResource(r); i.setColorFilter(c); i.setScaleType(ImageView.ScaleType.CENTER_INSIDE); int p = dp(4); i.setPadding(p, p, p, p); return i; }
    LinearLayout conNombre(int r, String n, int c, View.OnClickListener k) { return conNombre(r, n, c, k, 26); }
    LinearLayout conNombre(int r, String n, int c, View.OnClickListener k, int t) {
        LinearLayout l = col();
        l.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        ImageView i = new ImageView(this); i.setImageResource(r); i.setColorFilter(c);
        l.addView(i, new LinearLayout.LayoutParams(dp(t), dp(t)));
        TextView x = texto(n, 12, c, false); x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12 * Math.min(escala(), 1.05f)); x.setSingleLine(); x.setGravity(Gravity.CENTER);
        l.addView(x);
        l.setPadding(0, dp(3), 0, dp(3));
        l.setOnClickListener(k);
        l.setContentDescription(n);
        return l;
    }
    void uno(LinearLayout f, View v) { f.addView(v, new LinearLayout.LayoutParams(0, -1, 1)); }
    LinearLayout.LayoutParams lp(int w, int h, int a, int b, int c, int d) { return lp(w, h, a, b, c, d, 0); }
    LinearLayout.LayoutParams lp(int w, int h, int a, int b, int c, int d, float p) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h, p); l.setMargins(dp(a), dp(b), dp(c), dp(d)); return l; }
    LinearLayout hoja() { LinearLayout l = col(); l.setPadding(dp(20), dp(12), dp(20), dp(12)); cuerpo.removeAllViews(); lv = null; cuerpo.addView(l, new FrameLayout.LayoutParams(-1, -1)); return l; }
    Dialog completo() { Dialog d = new Dialog(this, R.style.Tema); d.getWindow().setStatusBarColor(BARRA); d.getWindow().setNavigationBarColor(BARRA); return d; }
    LinearLayout cabeza(Dialog d, String t) {
        LinearLayout a = fila(); a.setBackgroundColor(BARRA); a.setPadding(dp(14), dp(4), dp(4), dp(4));
        TextView x = texto(t, 21, Color.WHITE, true); una(x);
        a.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        a.addView(conNombre(R.drawable.ic_cerrar, "Cerrar", Color.WHITE, v -> d.dismiss()), new LinearLayout.LayoutParams(dp(54), -2));
        return a;
    }
    void dialogo(String t, String m) { if (!isFinishing()) new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("Listo", null).show(); }
    void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
