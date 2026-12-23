package co.jose.chpcormus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;

/** El editor de la onda: estirar, limitadores, − y ＋, cortar, silencio, fade, volumen,
 *  copiar y pegar, unir, deshacer y rehacer. Nada se guarda solo: usted toca 💾 Guardar. */
public class EditorActivity extends Activity {
    static final String[] PESTANAS = {"Original", "Música sin voz", "Solo voz"};
    static final String[] SUFIJO = {"", " (sin voz)", " (solo voz)"};
    static short[][] portapapeles;

    String ruta, nombre; int pestana = 0;
    Sonido son; VistaEditor vista; Reproductor rep = new Reproductor();
    FrameLayout raiz; TextView reloj, campoA, campoB; Button bIman, bTocar, bDeshacer, bRehacer; Button[] tabs = new Button[3];
    double paso = -1; boolean cargando; int inicioToque;
    short[][] pedVoz, pedPista;   // «Solo el pedazo»: voz y música del pedazo, mientras Alex no conozca toda la canción
    final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.cargarEscala(this);
        ruta = getIntent().getStringExtra("ruta");
        pestana = getIntent().getIntExtra("pestana", 0);
        nombre = Biblioteca.nombreDe(ruta);
        armar();
        cargar(pestana);
        MainActivity.separarSola(this, ruta);
        h.post(vigia);
        String herr = getIntent().getStringExtra("herramienta");
        if (herr != null) Toast.makeText(this, "Ponga los limitadores en el pedazo y toque «" + herr + "» (si no está a la vista, búsquelo en ⋯ Más)", Toast.LENGTH_LONG).show();
    }

    /** Cada 2 s: avance de Alex en las pestañas; pantalla encendida mientras separa (y oscura si no la tocan). */
    long ultimoToque = System.currentTimeMillis(); boolean oscura; boolean estabaLista;
    final Runnable vigia = new Runnable() { public void run() {
        boolean lista = Biblioteca.lista(ruta);
        boolean trabajando = !lista && Fila.lista(EditorActivity.this).contains(ruta);
        boolean esta = trabajando && ServicioAlex.trabajando && ServicioAlex.cancionActual.equals(nombre);
        String extra = lista || pedVoz != null ? "" : esta ? "\n" + ServicioAlex.pctActual + " %" : trabajando ? "\nen fila" : "";
        tabs[1].setText("Sin voz" + extra); tabs[2].setText("Solo voz" + extra);
        if (lista && !estabaLista && trabajandoAntes) Toast.makeText(EditorActivity.this, "✅ Listo: sin voz y solo voz quedaron en Música › ChpCorMus", Toast.LENGTH_LONG).show();
        estabaLista = lista; trabajandoAntes = trabajando;
        boolean alexOcupado = ServicioAlex.trabajando || !Fila.lista(EditorActivity.this).isEmpty();
        Ui.pantallaEncendida(EditorActivity.this, alexOcupado);
        boolean debeOscura = alexOcupado && System.currentTimeMillis() - ultimoToque > 60000 && !rep.sonando();
        if (debeOscura != oscura) { oscura = debeOscura; android.view.WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = oscura ? 0.01f : -1f; getWindow().setAttributes(lp); }
        h.postDelayed(this, 2000);
    } };
    boolean trabajandoAntes;
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        ultimoToque = System.currentTimeMillis();
        if (oscura) { oscura = false; android.view.WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = -1f; getWindow().setAttributes(lp); }
        return super.dispatchTouchEvent(e);
    }
    @Override protected void onDestroy() { h.removeCallbacks(vigia); super.onDestroy(); }

    @Override protected void onPause() { super.onPause(); rep.parar(); bTocar.setText("▶\nPlay"); }

    // ===================================================================== pantalla
    void armar() {
        raiz = new FrameLayout(this); raiz.setBackgroundColor(Ui.FONDO);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 6); col.setPadding(p, p / 2, p, p / 2);
        // barra de arriba: ☰ · nombre · 💾 Guardar · ✕ (siempre a la vista)
        LinearLayout barra = new LinearLayout(this); barra.setGravity(Gravity.CENTER_VERTICAL);
        Button menu = boton("☰", "Menú", Ui.PANEL2); menu.setOnClickListener(v -> menu()); barra.addView(menu, new LinearLayout.LayoutParams(Ui.dp(this, 58), -2));
        LinearLayout tc = new LinearLayout(this); tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(p, 0, p, 0);
        TextView tit = Ui.texto(this, "ChpCorMus " + MainActivity.VERSION, 15, Ui.TEXTO, true); tit.setSingleLine(true); tc.addView(tit);
        TextView can = Ui.texto(this, nombre, 12, Ui.GRIS, false); can.setSingleLine(true); can.setEllipsize(android.text.TextUtils.TruncateAt.END); tc.addView(can);
        barra.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        Button guardar = boton("💾", "Guardar", Ui.VERDE); guardar.setTextSize(15 * Ui.escala); guardar.setOnClickListener(v -> guardar());
        LinearLayout.LayoutParams lg = new LinearLayout.LayoutParams(Ui.dp(this, 96), -2); lg.rightMargin = p; barra.addView(guardar, lg);
        Button cerrar = boton("✕", "Cerrar", Ui.ROJO); cerrar.setOnClickListener(v -> salir()); barra.addView(cerrar, new LinearLayout.LayoutParams(Ui.dp(this, 58), -2));
        col.addView(barra);
        // pestañas
        LinearLayout pt = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            final int k = i; tabs[i] = boton("", new String[]{"Original", "Sin voz", "Solo voz"}[i], Ui.PANEL2);
            tabs[i].setText(new String[]{"Original", "Sin voz", "Solo voz"}[i]); tabs[i].setTextSize(14 * Ui.escala);
            tabs[i].setOnClickListener(v -> cambiarPestana(k));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); l.setMargins(2, p / 2, 2, p / 2); pt.addView(tabs[i], l);
        }
        col.addView(pt);
        // una sola franja: la onda grande
        vista = new VistaEditor(this);
        vista.oyente = this::refrescar;
        vista.oyenteAguja = () -> { if (rep.sonando()) { rep.parar(); bTocar.setText("▶\nPlay"); } };
        col.addView(vista, new LinearLayout.LayoutParams(-1, 0, 1));
        // fila de controles, todos iguales y a la vista
        reloj = Ui.texto(this, "", 14, Ui.TEXTO, true); reloj.setGravity(Gravity.CENTER); reloj.setPadding(0, p / 2, 0, 0);
        col.addView(reloj);
        LinearLayout f1 = new LinearLayout(this);
        Button bIni = boton("⏮", "Inicio", Ui.PANEL2); bIni.setOnClickListener(v -> { vista.cabeza = vista.selA; vista.asegurarVisible(vista.cabeza); refrescar(); });
        Button bFin = boton("⏭", "Fin", Ui.PANEL2); bFin.setOnClickListener(v -> { vista.cabeza = vista.selB; vista.asegurarVisible(vista.cabeza); refrescar(); });
        Button zmas = boton("🔍", "Acercar", Ui.PANEL2); zmas.setOnClickListener(v -> vista.acercar());
        Button zmen = boton("🔎", "Alejar", Ui.PANEL2); zmen.setOnClickListener(v -> vista.alejar());
        bIman = boton("🧲", "Imán", Ui.PANEL2); bIman.setOnClickListener(v -> { vista.iman = !vista.iman; refrescar(); });
        bDeshacer = boton("↶", "Deshacer", Ui.PANEL2); bDeshacer.setOnClickListener(v -> deshacer(true));
        bRehacer = boton("↷", "Rehacer", Ui.PANEL2); bRehacer.setOnClickListener(v -> deshacer(false));
        fila(f1, p, bIni, bFin, zmas, zmen, bIman, bDeshacer, bRehacer);
        col.addView(f1);
        // ajuste fino: − inicio ＋   − fin ＋
        LinearLayout f2 = new LinearLayout(this); f2.setGravity(Gravity.CENTER_VERTICAL);
        campoA = tiempoCampo(true); campoB = tiempoCampo(false);
        f2.addView(ajuste(true, campoA), pesoUno(p)); f2.addView(ajuste(false, campoB), pesoUno(p));
        col.addView(f2);
        // herramientas: dos filas completas, sin correr de lado
        bTocar = boton("▶", "Play", Ui.VERDE); bTocar.setOnClickListener(v -> tocar(false));
        Button dejar = herr("✂", "Dejar", Ui.ROJO, this::dejar);
        Button elim = herr("🗑", "Eliminar", Ui.ROJO, this::eliminar);
        Button mas = boton("⋯", "Más", Ui.PANEL2); mas.setOnClickListener(v -> { if (son == null || cargando) return; rep.parar(); bTocar.setText("▶\nPlay"); masHerramientas(); });
        LinearLayout f3 = new LinearLayout(this);
        fila(f3, p, bTocar, dejar, elim, mas);
        col.addView(f3);
        raiz.addView(col);
        setContentView(raiz);
    }

    /** Botón sin ancho mínimo (el ancho mínimo de Android era el que descuadraba todo). */
    Button boton(String ic, String nom, int color) {
        Button b = Ui.boton(this, ic, nom, color);
        if (ic.isEmpty()) b.setText(nom);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setSingleLine(false); b.setMaxLines(2);
        b.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4));
        b.setTextSize(12 * Ui.escala);
        return b;
    }
    void fila(LinearLayout f, int p, Button... bs) {
        int alto = Ui.dp(this, 50 * Ui.escala);
        for (Button x : bs) {
            // la letra se achica sola si el nombre no cabe (para que nunca se corte)
            if (android.os.Build.VERSION.SDK_INT >= 26) x.setAutoSizeTextTypeUniformWithConfiguration(8, Math.max(9, (int) (12 * Ui.escala)), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, alto, 1); l.setMargins(2, p / 3, 2, 0); f.addView(x, l);
        }
    }
    LinearLayout.LayoutParams pesoUno(int p) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); l.setMargins(2, p / 3, 2, 0); return l; }
    /** − [0:28.340] ＋ en un solo cuadro. Tocando el número se escribe o se cambia el paso. */
    LinearLayout ajuste(boolean inicio, TextView campo) {
        LinearLayout c = new LinearLayout(this); c.setGravity(Gravity.CENTER_VERTICAL); c.setBackground(Ui.fondo(Ui.PANEL2, 10, this));
        Button menos = boton("", "−", Ui.PANEL2); menos.setTextSize(22 * Ui.escala); menos.setOnClickListener(v -> correr(inicio, -1));
        Button masB = boton("", "＋", Ui.PANEL2); masB.setTextSize(22 * Ui.escala); masB.setOnClickListener(v -> correr(inicio, 1));
        LinearLayout medio = new LinearLayout(this); medio.setOrientation(LinearLayout.VERTICAL); medio.setGravity(Gravity.CENTER);
        TextView et = Ui.texto(this, inicio ? "inicio" : "fin", 11, Ui.GRIS, false); et.setGravity(Gravity.CENTER); medio.addView(et);
        medio.addView(campo);
        c.addView(menos, new LinearLayout.LayoutParams(Ui.dp(this, 44), -2));
        c.addView(medio, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(masB, new LinearLayout.LayoutParams(Ui.dp(this, 44), -2));
        return c;
    }
    TextView tiempoCampo(boolean inicio) {
        TextView t = Ui.texto(this, "", 15, 0xFFFFC46B, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true);
        t.setOnClickListener(v -> escribirTiempo(inicio));
        return t;
    }
    void escribirTiempo(boolean inicio) {
        if (son == null) return;
        EditText e = new EditText(this); e.setText(fino((inicio ? vista.selA : vista.selB) / 44100.0)); e.setTextColor(Ui.TEXTO);
        e.setInputType(InputType.TYPE_CLASS_TEXT); e.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle(inicio ? "Punto de inicio (m:ss.mmm)" : "Punto de fin (m:ss.mmm)").setView(e)
                .setPositiveButton("Listo", (d, w) -> {
                    try { double t = leerTiempo(e.getText().toString()) * 44100;
                        if (inicio) vista.selA = (int) Math.max(0, Math.min(vista.selB, t)); else vista.selB = (int) Math.max(vista.selA, Math.min(son.n, t));
                        vista.asegurarVisible(inicio ? vista.selA : vista.selB); refrescar();
                    } catch (Exception ignored) { Toast.makeText(this, "Escríbalo así: 1:23.450", Toast.LENGTH_SHORT).show(); }
                })
                .setNeutralButton("Paso de − y ＋", (d, w) -> escogerPaso())
                .setNegativeButton("Cancelar", null).show();
    }
    void dejar() { if (pedazoOk()) { son.dejar(vista.selA, vista.selB); vista.selA = 0; vista.selB = son.n; despues("Quedó solo el pedazo"); } }
    void eliminar() { if (pedazoOk()) { son.eliminar(vista.selA, vista.selB); vista.selB = vista.selA; vista.cabeza = vista.selA; despues("Pedazo eliminado"); } }

    /** ⋯ Más: todas las demás herramientas (no se quitó ninguna). */
    void masHerramientas() {
        String[] op = {"✂ Separar voz solo de este pedazo (rápido)", "🎧 Oír solo el pedazo", "🔇 Silencio en el pedazo", "🌗 Fade (subir o bajar de a poquito)", "🔊 Volumen del pedazo",
                "📋 Copiar el pedazo", "📥 Pegar donde está la aguja", "🔗 Unir otra canción", "✨ Quitar silencios",
                "→| Poner el inicio en la aguja", "|← Poner el fin en la aguja", "📏 Paso de − y ＋ (ahora: " + textoPaso() + ")"};
        new AlertDialog.Builder(this).setTitle("⋯ Más").setItems(op, (d, w) -> {
            switch (w - 1) {
                case -1: pedazo(1); break;
                case 0: tocar(true); break;
                case 1: if (pedazoOk()) { son.silencio(vista.selA, vista.selB); despues("Silencio puesto"); } break;
                case 2: fade(); break;
                case 3: volumen(); break;
                case 4: if (pedazoOk()) { portapapeles = son.copia(vista.selA, vista.selB); Toast.makeText(this, "Copiado " + Ui.tiempo(portapapeles[0].length / 44100.0) + ". Para pegar: ⋯ Más › Pegar.", Toast.LENGTH_SHORT).show(); } break;
                case 5:
                    if (portapapeles == null) { Toast.makeText(this, "Primero copie un pedazo", Toast.LENGTH_SHORT).show(); break; }
                    son.pegar(vista.cabeza, portapapeles[0].clone(), portapapeles[1].clone(), "Pegar"); vista.selA = vista.cabeza; vista.selB = vista.cabeza + portapapeles[0].length; despues("Pegado donde está la aguja"); break;
                case 6: unir(); break;
                case 7: { double q = son.quitarSilencios(); if (q > 0) { vista.selA = 0; vista.selB = son.n; despues("Quité " + String.format(java.util.Locale.US, "%.1f", q) + " s de silencio"); } else Toast.makeText(this, "No tiene silencios al principio ni al final", Toast.LENGTH_SHORT).show(); break; }
                case 8: vista.selA = Math.min(vista.cabeza, vista.selB); vista.invalidate(); refrescar(); break;
                case 9: vista.selB = Math.max(vista.cabeza, vista.selA); vista.invalidate(); refrescar(); break;
                default: escogerPaso();
            }
        }).show();
    }
    Button herr(String ic, String nom, int color, Runnable r) {
        Button b = boton(ic, nom, color);
        b.setOnClickListener(v -> { if (son == null || cargando) return; rep.parar(); bTocar.setText("▶\nPlay"); r.run(); });
        return b;
    }

    // ===================================================================== cargar
    String fuente(int k) {
        if (k == 0) return ruta;
        File d = Biblioteca.carpetaDe(ruta);
        return new File(d, k == 1 ? "pista.m4a" : "voz.m4a").getAbsolutePath();
    }

    void cambiarPestana(int k) {
        if (k == pestana || cargando) return;
        if (k > 0 && !Biblioteca.lista(ruta) && pedVoz == null) {
            // sin avisos: Alex ya está separando (o empieza ya); la pestaña muestra cuánto va
            if (!Biblioteca.separable(ruta)) { Toast.makeText(this, "Esta ya es una pista separada", Toast.LENGTH_SHORT).show(); return; }
            if (Seis6.velocidad(this) == 0 && !Fila.lista(this).contains(ruta)) { startActivity(new Intent(this, SeisActivity.class).putExtra("ruta", ruta)); return; }
            MainActivity.separarSola(this, ruta);
            boolean esta = ServicioAlex.trabajando && ServicioAlex.cancionActual.equals(nombre);
            Toast.makeText(this, esta ? "Alex va en " + ServicioAlex.pctActual + " %" : "Alex la está separando", Toast.LENGTH_SHORT).show();
            return;
        }
        if (son != null && son.cambiado) {
            new AlertDialog.Builder(this).setMessage("Tiene cambios sin guardar en «" + PESTANAS[pestana] + "».")
                    .setPositiveButton("💾 Guardar primero", (d, w) -> guardar())
                    .setNeutralButton("Cambiar sin guardar", (d, w) -> cargar(k))
                    .setNegativeButton("Seguir aquí", null).show();
            return;
        }
        cargar(k);
    }

    void cargar(int k) {
        rep.parar(); cargando = true; pestana = k;
        for (int i = 0; i < 3; i++) tabs[i].setBackground(Ui.fondo(i == k ? Ui.VERDE : Ui.PANEL2, 10, this));
        View tapa = espera("Abriendo " + PESTANAS[k].toLowerCase() + "…");
        new Thread(() -> {
            try {
                Sonido s;
                if (k > 0 && !Biblioteca.lista(ruta) && pedVoz != null) { short[][] q = k == 1 ? pedPista : pedVoz; s = new Sonido(q[0].clone(), q[1].clone(), q[0].length); }
                else { Cancion c = Lector.leer(this, fuente(k), null, null); s = new Sonido(c.L, c.R, c.n); }
                double bpm = 0, fase = 0; double[] sil = new double[0];
                File j = new File(Biblioteca.carpetaDe(ruta), "alex.json");
                if (j.exists()) {
                    JSONObject o = Biblioteca.leer(j); bpm = o.optDouble("bpm", 0); fase = o.optDouble("fase0", 0);
                    JSONArray ns = o.optJSONArray("notas");
                    if (ns != null) { sil = new double[ns.length()]; for (int i = 0; i < sil.length; i++) sil[i] = ns.getJSONArray(i).getDouble(0); }
                }
                final double fb = bpm, ff = fase; final double[] fs = sil;
                runOnUiThread(() -> {
                    raiz.removeView(tapa); cargando = false;
                    son = s; vista.bpm = fb; vista.fase0 = ff; vista.silabas = fs;
                    vista.selA = 0; vista.selB = s.n; vista.cabeza = 0;   // limitadores de inicio a fin
                    vista.poner(s); refrescar();
                });
            } catch (Throwable e) {
                runOnUiThread(() -> { raiz.removeView(tapa); cargando = false; aviso("No se pudo abrir: " + e.getMessage()); });
            }
        }).start();
    }

    // ===================================================================== datos en pantalla
    void refrescar() {
        if (son == null) return;
        if (rep.sonando()) vista.cabeza = rep.pos;
        reloj.setText(Ui.tiempo(vista.cabeza / 44100.0) + " / " + Ui.tiempo(son.dur()));
        campoA.setText(fino(vista.selA / 44100.0));
        campoB.setText(fino(vista.selB / 44100.0));
        bIman.setBackground(Ui.fondo(vista.iman ? Ui.MORADO : Ui.PANEL2, 10, this));
        bDeshacer.setAlpha(son.puedeDeshacer() ? 1f : 0.4f); bRehacer.setAlpha(son.puedeRehacer() ? 1f : 0.4f);
    }

    static String fino(double s) { int m = (int) (s / 60); return m + ":" + String.format(java.util.Locale.US, "%06.3f", s - m * 60); }
    static double leerTiempo(String t) {
        t = t.trim().replace(',', '.'); double v = 0;
        for (String p : t.split(":")) v = v * 60 + Double.parseDouble(p.isEmpty() ? "0" : p);
        return v;
    }
    void leerCampos() {
        if (son == null) return;
        try { vista.selA = (int) Math.max(0, Math.min(son.n, leerTiempo(campoA.getText().toString()) * 44100)); } catch (Exception ignored) { }
        try { vista.selB = (int) Math.max(vista.selA, Math.min(son.n, leerTiempo(campoB.getText().toString()) * 44100)); } catch (Exception ignored) { }
        vista.invalidate(); refrescar();
    }

    double pasoReal() {
        if (paso > 0) return paso;
        if (paso == -2 && vista.bpm > 0) return 60 / vista.bpm;
        double v = vista.segundosVisibles();
        return v > 60 ? 1 : v > 10 ? 0.1 : v > 1 ? 0.01 : 0.001;
    }
    String textoPaso() {
        if (paso == -2) return "1 golpe";
        double q = pasoReal(); String s = q >= 1 ? ((int) q) + " seg" : q + " seg";
        return (paso < 0 ? "auto " : "") + s;
    }
    void escogerPaso() {
        String[] op = {"Automático (según la lupa)", "1 golpe de la música", "1 segundo", "0.1 segundo", "0.01 segundo", "0.001 segundo"};
        double[] val = {-1, -2, 1, 0.1, 0.01, 0.001};
        new AlertDialog.Builder(this).setTitle("¿Cuánto corre cada − y ＋?").setItems(op, (d, w) -> { paso = val[w]; refrescar(); }).show();
    }
    void correr(boolean inicio, int dir) {
        if (son == null) return;
        int dm = (int) Math.round(pasoReal() * 44100) * dir;
        if (inicio) vista.selA = Math.max(0, Math.min(vista.selB, vista.selA + dm)); else vista.selB = Math.min(son.n, Math.max(vista.selA, vista.selB + dm));
        vista.asegurarVisible(inicio ? vista.selA : vista.selB);
        refrescar();
    }

    // ===================================================================== sonar
    void tocar(boolean pedazo) {
        if (son == null) return;
        if (rep.sonando()) { rep.parar(); bTocar.setText("▶\nPlay"); vista.cabeza = inicioToque; vista.asegurarVisible(vista.cabeza); refrescar(); return; }   // Stop: para y vuelve al inicio (no es pausa)
        // suena desde la aguja hasta el limitador del final (así oye lo que va a quedar)
        int desde = pedazo ? vista.selA : vista.cabeza, hasta = vista.selB;
        if (desde < vista.selA || desde >= hasta - 10) desde = vista.selA;
        if (hasta - desde < 10) { desde = 0; hasta = son.n; }
        inicioToque = desde;
        rep.tocar(son, desde, hasta, () -> runOnUiThread(() -> { bTocar.setText("▶\nPlay"); refrescar(); }));
        bTocar.setText("⏹\nStop");
        h.post(new Runnable() { public void run() { if (rep.sonando()) { vista.cabeza = rep.pos; vista.asegurarVisible(vista.cabeza); refrescar(); h.postDelayed(this, 60); } } });
    }

    // ===================================================================== herramientas
    boolean pedazoOk() {
        if (vista.selB - vista.selA < 441) { Toast.makeText(this, "Primero abra los limitadores sobre el pedazo", Toast.LENGTH_SHORT).show(); return false; }
        return true;
    }
    void despues(String que) { vista.recalcular(); refrescar(); Toast.makeText(this, que + "  (↶ para deshacer)", Toast.LENGTH_SHORT).show(); }
    void deshacer(boolean atras) {
        if (son == null) return; rep.parar();
        String q = atras ? son.deshacer() : son.rehacer();
        if (q == null) { Toast.makeText(this, atras ? "No hay nada que deshacer" : "No hay nada que rehacer", Toast.LENGTH_SHORT).show(); return; }
        vista.recalcular(); refrescar(); Toast.makeText(this, (atras ? "Deshice: " : "Rehice: ") + q, Toast.LENGTH_SHORT).show();
    }
    void fade() {
        if (!pedazoOk()) return;
        String[] op = {"🌅 Subir de a poquito (entrada)", "🌇 Bajar de a poquito (salida)"};
        new AlertDialog.Builder(this).setTitle("🌗 Fade en el pedazo").setItems(op, (d, w) -> { son.fade(vista.selA, vista.selB, w == 0); despues(w == 0 ? "Fade de entrada" : "Fade de salida"); }).show();
    }
    void volumen() {
        if (!pedazoOk()) return;
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(40, 20, 40, 0);
        TextView t = Ui.texto(this, "0 dB (igual)", 18, Ui.TEXTO, true); c.addView(t);
        SeekBar sb = new SeekBar(this); sb.setMax(24); sb.setProgress(12); c.addView(sb);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) { int db = v - 12; t.setText((db > 0 ? "+" : "") + db + " dB  " + (db > 0 ? "(más fuerte)" : db < 0 ? "(más suave)" : "(igual)")); }
            public void onStartTrackingTouch(SeekBar s) { } public void onStopTrackingTouch(SeekBar s) { }
        });
        new AlertDialog.Builder(this).setTitle("🔊 Volumen del pedazo").setView(c)
                .setPositiveButton("Aplicar", (d, w) -> { int db = sb.getProgress() - 12; if (db != 0) { son.volumen(vista.selA, vista.selB, db); despues("Volumen " + (db > 0 ? "+" : "") + db + " dB"); } })
                .setNegativeButton("Cancelar", null).show();
    }
    void unir() {
        Explorador.mostrar(this, otra -> {
            String[] op = {"Al final", "Donde va sonando"};
            new AlertDialog.Builder(this).setTitle("🔗 ¿Dónde la pego?").setItems(op, (d, w) -> {
                View tapa = espera("Uniendo…");
                new Thread(() -> {
                    try {
                        Cancion c = Lector.leer(this, otra, null, null);
                        short[] l = java.util.Arrays.copyOf(c.L, c.n), r = java.util.Arrays.copyOf(c.R, c.n);
                        runOnUiThread(() -> {
                            raiz.removeView(tapa);
                            int pos = w == 0 ? son.n : vista.cabeza;
                            son.pegar(pos, l, r, "Unir canción"); vista.selA = pos; vista.selB = pos + l.length;
                            despues("Unida: " + new File(otra).getName());
                        });
                    } catch (Throwable e) { runOnUiThread(() -> { raiz.removeView(tapa); aviso("No se pudo unir: " + e.getMessage()); }); }
                }).start();
            }).show();
        });
    }

    /** «Solo el pedazo»: Alex separa únicamente lo que está entre los limitadores, aquí mismo. */
    void pedazo(int k) {
        if (son == null || cargando) return;
        if (pestana != 0) { Toast.makeText(this, "Abra la pestaña Original, ponga los limitadores y vuelva a tocar", Toast.LENGTH_LONG).show(); return; }
        if (!IA.lista(this) && !IA.listaVoz(this)) { aviso("Primero hay que descargar la IA de Alex (una sola vez, 54 MB). Vaya a 🎛 Partes y haga la prueba de 30 segundos."); return; }
        if (vista.selB - vista.selA < 44100) { aviso("Abra los limitadores sobre el pedazo (al menos 1 segundo)."); return; }
        final int a = vista.selA, b = vista.selB, n = b - a;
        short[] L = java.util.Arrays.copyOfRange(son.L, a, b), R = java.util.Arrays.copyOfRange(son.R, a, b);
        rep.parar();
        final boolean[] parar = {false};
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xCC000000); c.setClickable(true);
        TextView tx = Ui.texto(this, "🧠 Alex escucha el pedazo…", 17, Ui.TEXTO, true); tx.setGravity(Gravity.CENTER); c.addView(tx);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); pb.setMax(100); c.addView(pb, new LinearLayout.LayoutParams(Ui.dp(this, 300), Ui.dp(this, 22)));
        Button st = boton("⏹", "Stop", Ui.PANEL2); st.setOnClickListener(v -> parar[0] = true); c.addView(st, new LinearLayout.LayoutParams(Ui.dp(this, 90), Ui.dp(this, 50)));
        raiz.addView(c, new FrameLayout.LayoutParams(-1, -1));
        Ui.pantallaEncendida(this, true); cargando = true;
        new Thread(() -> {
            try {
                short[][] v = Corazon.separarPedazo(this, L, R, n, new Mdx.Avance() {
                    public void pct(int p, String q) { runOnUiThread(() -> { pb.setProgress(p); tx.setText("🧠 Alex escucha el pedazo… " + p + " %\n" + q); }); }
                    public boolean cancelado() { return parar[0]; }
                });
                short[] pl = new short[n], pr = new short[n];
                for (int i = 0; i < n; i++) { pl[i] = (short) Math.max(-32767, Math.min(32767, L[i] - v[0][i])); pr[i] = (short) Math.max(-32767, Math.min(32767, R[i] - v[1][i])); }
                runOnUiThread(() -> {
                    raiz.removeView(c); Ui.pantallaEncendida(this, false); cargando = false;
                    pedVoz = v; pedPista = new short[][]{pl, pr};
                    cargar(k);
                    Toast.makeText(this, "Listo. Toque 💾 Guardar si le gusta.", Toast.LENGTH_LONG).show();
                });
            } catch (Throwable e) {
                runOnUiThread(() -> { raiz.removeView(c); Ui.pantallaEncendida(this, false); cargando = false; if (!parar[0]) aviso("No se pudo: " + e.getMessage()); });
            }
        }).start();
    }

    // ===================================================================== guardar (solo cuando usted dice)
    void guardar() {
        if (son == null) return; rep.parar();
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 16); c.setPadding(p, p / 2, p, 0);
        c.addView(Ui.texto(this, "Nombre", 13, Ui.GRIS, false));
        boolean esPedazo = pestana > 0 && pedVoz != null && !Biblioteca.lista(ruta);
        EditText nom = new EditText(this); nom.setText(nombre + (esPedazo ? " (pedazo)" : "")); nom.setTextColor(Ui.TEXTO); c.addView(nom);
        // con la voz separada: guardar las dos pistas de una vez (para luego arreglarlas en ChpRemix)
        boolean dosPosible = pestana > 0 && (Biblioteca.lista(ruta) || pedVoz != null);
        RadioGroup cuales = new RadioGroup(this); RadioButton rDos = radio("🎸+🎤 Las dos: música sin voz y voz"), rUna = radio("Solo " + PESTANAS[pestana].toLowerCase());
        rDos.setId(View.generateViewId()); rUna.setId(View.generateViewId());
        if (dosPosible) { c.addView(Ui.texto(this, "¿Cuáles?", 13, Ui.GRIS, false)); cuales.addView(rDos); cuales.addView(rUna); cuales.check(rDos.getId()); c.addView(cuales); }
        c.addView(Ui.texto(this, "¿Qué guardo?", 13, Ui.GRIS, false));
        RadioGroup que = new RadioGroup(this);
        RadioButton todo = radio("Todo (" + Ui.tiempo(son.dur()) + ")"), ped = radio("Solo el pedazo entre los limitadores (" + Ui.tiempo((vista.selB - vista.selA) / 44100.0) + ")");
        todo.setId(View.generateViewId()); ped.setId(View.generateViewId()); que.addView(todo); que.addView(ped); que.check(todo.getId()); c.addView(que);
        c.addView(Ui.texto(this, "Calidad (M4A, el más liviano)", 13, Ui.GRIS, false));
        RadioGroup cal = new RadioGroup(this);
        int[] kb = {64, 128, 192}; String[] nk = {"Liviana (para WhatsApp)", "Normal", "Alta"};
        RadioButton[] rc = new RadioButton[3];
        Runnable pesos = () -> {
            double seg = (que.getCheckedRadioButtonId() == ped.getId() ? (vista.selB - vista.selA) / 44100.0 : son.dur()) * (dosPosible && cuales.getCheckedRadioButtonId() == rDos.getId() ? 2 : 1);
            for (int i = 0; i < 3; i++) rc[i].setText(nk[i] + " · unos " + String.format(java.util.Locale.US, "%.1f", Exportar.megas(seg, kb[i])) + " MB");
        };
        for (int i = 0; i < 3; i++) { rc[i] = radio(""); rc[i].setId(View.generateViewId()); cal.addView(rc[i]); }
        cal.check(rc[1].getId()); pesos.run();
        que.setOnCheckedChangeListener((g, id) -> pesos.run());
        cuales.setOnCheckedChangeListener((g, id) -> pesos.run());
        c.addView(cal);
        TextView donde = Ui.texto(this, "Queda en Música › ChpCorMus (se oye tocándolo en el gestor de archivos)", 12, Ui.GRIS, false); donde.setPadding(0, p / 2, 0, 0); c.addView(donde);
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.addView(c);
        new AlertDialog.Builder(this).setTitle("💾 Guardar").setView(sv)
                .setPositiveButton("Guardar", (d, w) -> {
                    int k = 1; for (int i = 0; i < 3; i++) if (cal.getCheckedRadioButtonId() == rc[i].getId()) k = i;
                    boolean soloPedazo = que.getCheckedRadioButtonId() == ped.getId();
                    boolean dos = dosPosible && cuales.getCheckedRadioButtonId() == rDos.getId();
                    exportar(nom.getText().toString(), soloPedazo ? vista.selA : 0, soloPedazo ? vista.selB : son.n, kb[k], soloPedazo, dos);
                }).setNegativeButton("Cancelar", null).show();
    }
    RadioButton radio(String t) { RadioButton r = new RadioButton(this); r.setText(t); r.setTextColor(Ui.TEXTO); r.setTextSize(15 * Ui.escala); return r; }

    void exportar(String nom, int a, int b, int kbps, boolean pedazo, boolean dos) {
        if (b - a < 4410) { aviso("Es muy cortico para guardar"); return; }
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xCC000000); c.setClickable(true);
        TextView tx = Ui.texto(this, "💾 Guardando…", 18, Ui.TEXTO, true); tx.setGravity(Gravity.CENTER); c.addView(tx);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); pb.setMax(100); c.addView(pb, new LinearLayout.LayoutParams(Ui.dp(this, 300), Ui.dp(this, 22)));
        raiz.addView(c, new FrameLayout.LayoutParams(-1, -1));
        Ui.pantallaEncendida(this, true);
        short[] L = son.L, R = son.R; final int n = son.n, k = pestana;
        new Thread(() -> {
            try {
                int partes = dos ? 2 : 1;
                File f = Exportar.guardar(this, L, R, a, b, nom + SUFIJO[k], kbps, pc -> runOnUiThread(() -> { pb.setProgress(pc / partes); tx.setText("💾 Guardando… " + pc / partes + " %"); }));
                String nota = "";
                if (dos) {
                    // la otra pista: la que hizo Alex (toda la canción o el pedazo)
                    int k2 = 3 - k; short[] oL, oR; int on;
                    if (!Biblioteca.lista(ruta) && pedVoz != null) { short[][] q = k2 == 1 ? pedPista : pedVoz; oL = q[0]; oR = q[1]; on = q[0].length; }
                    else { Cancion c2 = Lector.leer(this, fuente(k2), null, null); oL = c2.L; oR = c2.R; on = c2.n; }
                    if (Math.abs(on - n) > 4410) nota = "\n\n⚠ " + PESTANAS[k2] + " no se guardó: esta pestaña tiene cortes y ya no coinciden. Guárdela desde su pestaña.";
                    else {
                        File f2 = Exportar.guardar(this, oL, oR, Math.min(a, on), Math.min(b, on), nom + SUFIJO[k2], kbps, pc -> runOnUiThread(() -> { pb.setProgress(50 + pc / 2); tx.setText("💾 Guardando… " + (50 + pc / 2) + " %"); }));
                        nota = "\n" + f2.getName() + "  ·  " + String.format(java.util.Locale.US, "%.1f MB", f2.length() / 1048576.0);
                    }
                }
                final String notaF = nota;
                runOnUiThread(() -> {
                    raiz.removeView(c); Ui.pantallaEncendida(this, false);
                    if (!pedazo) son.cambiado = false;
                    android.media.MediaPlayer[] mp = {null};
                    AlertDialog dl = new AlertDialog.Builder(this).setTitle("✅ Guardado")
                            .setMessage(f.getName() + "  ·  " + String.format(java.util.Locale.US, "%.1f MB", f.length() / 1048576.0) + notaF + "\n\nEstá en Música › ChpCorMus: sale en Audio y en WhatsApp, y suena tocándolo en el gestor de archivos.")
                            .setPositiveButton("Entendido", null)
                            .setNeutralButton("▶ Play", null).create();
                    dl.setOnShowListener(x -> dl.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                        Button bt = (Button) v;
                        if (mp[0] != null) { mp[0].release(); mp[0] = null; bt.setText("▶ Play"); return; }
                        try { mp[0] = new android.media.MediaPlayer(); mp[0].setDataSource(f.getAbsolutePath()); mp[0].prepare(); mp[0].start(); bt.setText("⏹ Stop");
                              mp[0].setOnCompletionListener(m -> { m.release(); mp[0] = null; bt.setText("▶ Play"); });
                        } catch (Exception e) { Toast.makeText(this, "No pude sonarlo: " + e.getMessage(), Toast.LENGTH_SHORT).show(); }
                    }));
                    dl.setOnDismissListener(x -> { if (mp[0] != null) { mp[0].release(); mp[0] = null; } });
                    dl.show();
                });
            } catch (Throwable e) { runOnUiThread(() -> { raiz.removeView(c); Ui.pantallaEncendida(this, false); aviso("No se pudo guardar: " + e.getMessage()); }); }
        }).start();
    }

    // ===================================================================== menú, salir
    void menu() {
        String[] op = {"ℹ Lo que oyó Alex", "🔍 Ver toda la canción", "🔠 Tamaño de letra", "❓ Cómo se usa"};
        new AlertDialog.Builder(this).setTitle("☰ Menú").setItems(op, (d, w) -> {
            if (w == 0) { Intent i = new Intent(this, MainActivity.class); i.putExtra("info", ruta); startActivity(i); }
            else if (w == 1) vista.verTodo();
            else if (w == 2) MainActivity.dialogoLetra(this, () -> { armar(); cargar(pestana); });
            else aviso("1. Arriba escoja: Original, Música sin voz o Solo voz.\n\n2. Estire la onda con dos dedos o con Acercar y Alejar. Corra la onda con un dedo.\n\n3. Mueva los limitadores con las agarraderas grises (arriba el inicio, abajo el fin), o con − y ＋. Toque el número para escribirlo o cambiar el paso.\n\n4. Toque la onda para poner dónde va sonando. 🧲 Imán: cae en el golpe o en la sílaba.\n\n5. Abajo: Play, Dejar (deja solo el pedazo), Eliminar (borra el pedazo) y ⋯ Más (Oír el pedazo, Silencio, Fade, Volumen, Copiar, Pegar, Unir, Quitar silencios). ↶ deshace.\n\n6. Nada se guarda solo: toque 💾 Guardar (arriba, verde) cuando quiera. Queda en Música › ChpCorMus.\n\n7. La aguja blanca (lo que va sonando) se arrastra con el dedo desde el circulito de abajo. Play suena desde la aguja hasta el limitador del final; tocándolo otra vez, para y la aguja vuelve a donde empezó.\n\n8. Al abrir una canción, Alex empieza solo a separar la voz y la música (las pestañas muestran cuánto va). Al terminar, «sin voz» y «solo voz» quedan solas en Música › ChpCorMus. Mientras separa, la pantalla no se apaga y se oscurece si no la toca. Para algo rápido: ⋯ Más › Separar voz solo de este pedazo.\n\nPalabras en inglés: Play = tocar · Stop = parar.");
        }).show();
    }

    void salir() {
        rep.parar();
        if (son != null && son.cambiado) {
            new AlertDialog.Builder(this).setTitle("¿Guardar los cambios?").setMessage("Hizo cambios que no ha guardado.")
                    .setPositiveButton("💾 Guardar", (d, w) -> guardar())
                    .setNeutralButton("Salir sin guardar", (d, w) -> finish())
                    .setNegativeButton("Seguir editando", null).show();
        } else finish();
    }
    @Override public void onBackPressed() { salir(); }

    void aviso(String s) { new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Entendido", null).show(); }
    View espera(String txt) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xCC000000); c.setClickable(true);
        c.addView(new ProgressBar(this));
        TextView t = Ui.texto(this, txt, 18, Ui.TEXTO, true); t.setGravity(Gravity.CENTER); c.addView(t);
        raiz.addView(c, new FrameLayout.LayoutParams(-1, -1));
        return c;
    }
}
