package co.jose.mibarra;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * v86: ayudante común de ChpNotas, ChpCompras, ChpEscribir y ChpCuentas.
 *  - "Ver al": porcentaje de visualización (75 %, 100 %, 125 %, 150 %, − y +), se recuerda por app.
 *  - Alex 2: tirita pequeña y transparente abajo (no estorba: se toca lo de abajo); oye sin ventana ni pitos;
 *    escribe donde está el cursor; "baja", "sube", "borrar", "cerrar". Si usted toca algo, dice "Okay" y sigue.
 *  - "? Cómo se hace": pasos lentos (10 s cada uno), sin sonido, con lo que hay que tocar titilando.
 */
final class Ayudante {
    private Ayudante() {}

    /** v88: la pantalla que entiende sola lo que oye Alex (ChpCompras): llena sus casillas y le da su propio renglón a la tirita. */
    interface Oyente {
        String oir(String dicho);      // lo que quedó hecho, para mostrarlo
        ViewGroup lugarAlex();
        String saludoAlex();
    }
    private static String parcial = "";

    private static final Map<TextView, Float> BASE = new WeakHashMap<>();
    private static SpeechRecognizer sr;
    private static boolean alexOn = false, silenciado = false;
    private static Activity actual;
    private static TextView tirita;
    private static final Handler H = new Handler(Looper.getMainLooper());

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ayudante", Context.MODE_PRIVATE); }

    // ================= Ver al (zoom) =================
    static int zoom(Activity a, String id) { return prefs(a).getInt("zoom_" + id, 100); }

    static void aplicarZoom(Activity a, String id) {
        View raiz = a.findViewById(android.R.id.content);
        if (raiz == null) return;
        float f = zoom(a, id) / 100f;
        recorrer(raiz, f);
    }

    private static void recorrer(View v, float f) {
        if (v == tirita) return;
        if (v instanceof TextView && !(v instanceof Button)) {
            TextView t = (TextView) v;
            Float b = BASE.get(t);
            if (b == null) { b = t.getTextSize(); BASE.put(t, b); }
            float quiere = b * f;
            if (Math.abs(t.getTextSize() - quiere) > 0.5f) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, quiere);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) recorrer(g.getChildAt(i), f);
        }
    }

    /** Se llama después de cada setContentView: aplica el zoom también a las filas que se van agregando. */
    static void instalar(final Activity a, final String id) {
        final View raiz = a.findViewById(android.R.id.content);
        if (raiz == null) return;
        aplicarZoom(a, id);
        raiz.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (zoom(a, id) != 100) aplicarZoom(a, id);
        });
        if (alexOn && actual == a) ponerTirita(a);
    }

    static void verAl(final Activity a, final String id) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 14);
        l.setPadding(p, p, p, p);
        final TextView val = new TextView(a);
        val.setTextSize(26);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setTextColor(Color.BLACK);
        val.setGravity(Gravity.CENTER);
        val.setText(zoom(a, id) + " %");
        l.addView(val);
        LinearLayout fila = new LinearLayout(a);
        LinearLayout fila2 = new LinearLayout(a);
        final int[] pcts = {75, 100, 125, 150};
        for (final int pc : pcts) {
            Button b = boton(a, pc + "%", 0xFF107C41);
            b.setOnClickListener(v -> { poner(a, id, pc); val.setText(pc + " %"); });
            fila.addView(b, new LinearLayout.LayoutParams(0, dp(a, 52), 1));
        }
        Button menos = boton(a, "−  5", 0xFF455A64), mas = boton(a, "+  5", 0xFF455A64);
        menos.setOnClickListener(v -> { int z = Math.max(50, zoom(a, id) - 5); poner(a, id, z); val.setText(z + " %"); });
        mas.setOnClickListener(v -> { int z = Math.min(200, zoom(a, id) + 5); poner(a, id, z); val.setText(z + " %"); });
        fila2.addView(menos, new LinearLayout.LayoutParams(0, dp(a, 52), 1));
        fila2.addView(mas, new LinearLayout.LayoutParams(0, dp(a, 52), 1));
        l.addView(fila);
        l.addView(fila2);
        TextView nota = new TextView(a);
        nota.setText("La app recuerda el porcentaje que usted deje.");
        nota.setTextColor(Color.BLACK);
        nota.setTextSize(15);
        l.addView(nota);
        Button ba = boton(a, "🧑 Alex: tamaño y opacidad", 0xFF1E6EE6);
        ba.setOnClickListener(v -> ajustesAlex(a));
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 48));
        lpa.topMargin = dp(a, 10);
        l.addView(ba, lpa);
        new AlertDialog.Builder(a).setTitle("Ver al").setView(l).setPositiveButton("Listo", null).show();
    }

    private static void poner(Activity a, String id, int z) {
        prefs(a).edit().putInt("zoom_" + id, z).apply();
        aplicarZoom(a, id);
    }

    // ================= Alex 2 =================
    static boolean alexActivo() { return alexOn; }

    static void alex(final Activity a) {
        if (alexOn) { parar(); a.invalidateOptionsMenu(); return; }
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 4711);
            toast(a, "Permita el micrófono y toque Alex otra vez");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(a)) { toast(a, "Este celular no tiene reconocimiento de voz"); return; }
        actual = a;
        alexOn = true;
        silenciar(a, true);
        ponerTirita(a);
        parcial = "";
        decir(a instanceof Oyente ? ((Oyente) a).saludoAlex() : "Alex: diga la orden o dicte");
        if (sr != null) { try { sr.destroy(); } catch (Exception ignored) {} }
        sr = SpeechRecognizer.createSpeechRecognizer(a);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) { titilar(true); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { titilar(false); }
            public void onError(int e) {
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { parar(); return; }
                if (alexOn && actual instanceof Oyente && !parcial.isEmpty()) { String p = parcial; parcial = ""; orden(p); }   // v88: lo oyó pero no cerró la frase: igual se anota
                if (alexOn) H.postDelayed(Ayudante::escuchar, e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 800 : 300);
            }
            public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String p = parcial;
                parcial = "";
                if (!alexOn) return;
                if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) orden(r.get(0));
                else if (actual instanceof Oyente && !p.isEmpty()) orden(p);
                if (alexOn) H.postDelayed(Ayudante::escuchar, 200);
            }
            public void onPartialResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && r.get(0).length() > 0) {
                    parcial = r.get(0);
                    if (CompraVoz.cerrar(parcial)) { String p = parcial; parcial = ""; H.post(() -> { if (alexOn) orden(p); }); return; }   // v89: se cierra de una
                    decir("… " + r.get(0));
                }
            }
            public void onEvent(int t, Bundle b) {}
        });
        escuchar();
        a.invalidateOptionsMenu();
    }

    private static void escuchar() {
        if (!alexOn || sr == null || actual == null) return;
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, actual instanceof Oyente ? 1000 : 1500);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, actual.getPackageName());
            sr.startListening(i);
        } catch (Exception e) { H.postDelayed(Ayudante::escuchar, 800); }
    }

    static void parar() {
        alexOn = false;
        H.removeCallbacksAndMessages(null);
        try { if (sr != null) { sr.cancel(); sr.destroy(); } } catch (Exception ignored) {}
        sr = null;
        if (tirita != null && tirita.getParent() instanceof ViewGroup) ((ViewGroup) tirita.getParent()).removeView(tirita);
        tirita = null;
        final Activity a = actual;
        if (a != null) H.postDelayed(() -> silenciar(a, false), 400);
    }

    /** Si la pantalla se minimiza, Alex se apaga (no gasta batería). */
    static void alPausar(Activity a) { if (alexOn && actual == a) { parar(); } }

    /** Usted tocó algo mientras Alex oye: dice "Okay" y sigue. */
    static void tocaron() { if (alexOn) decir("Okay, sigo oyendo"); }

    private static void silenciar(Context c, boolean on) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (on && !silenciado) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0); silenciado = true; }
            else if (!on && silenciado) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); silenciado = false; }
        } catch (Exception ignored) {}
    }

    private static void ponerTirita(Activity a) {
        boolean propio = a instanceof Oyente && ((Oyente) a).lugarAlex() != null;
        ViewGroup c = propio ? ((Oyente) a).lugarAlex() : a.findViewById(android.R.id.content);
        if (c == null) return;
        if (tirita != null && tirita.getParent() == c) return;
        if (tirita != null && tirita.getParent() instanceof ViewGroup) ((ViewGroup) tirita.getParent()).removeView(tirita);
        SharedPreferences p = prefs(a);
        int op = p.getInt("alex_op", 75);
        String tam = p.getString("alex_tam", "M");
        TextView t = new TextView(a);
        t.setTextSize("S".equals(tam) ? 13 : "L".equals(tam) ? 18 : 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF0B2E66);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(a, 12), dp(a, 5), dp(a, 12), dp(a, 5));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.argb(op * 255 / 100, 220, 232, 255));
        g.setStroke(dp(a, 2), 0xFF1E6EE6);
        g.setCornerRadius(dp(a, 22));
        t.setBackground(g);
        fondoTirita = g;
        t.setClickable(false);
        t.setFocusable(false);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(dp(a, 8), 0, dp(a, 8), dp(a, 64));
        t.setMaxWidth(a.getResources().getDisplayMetrics().widthPixels * 3 / 4);
        if (propio) { lp.width = ViewGroup.LayoutParams.MATCH_PARENT; lp.setMargins(0, dp(a, 3), 0, dp(a, 3)); t.setMaxWidth(Integer.MAX_VALUE); t.setSingleLine(false); t.setMaxLines(2); }
        c.addView(t, lp);
        tirita = t;
    }

    private static void decir(String s) { if (tirita != null) tirita.setText("🧑 " + s); }

    // v89: titila solo el borde; la letra queda siempre nítida
    private static GradientDrawable fondoTirita;
    private static boolean bordeVerde;
    private static final Runnable BORDE = new Runnable() {
        @Override public void run() {
            if (tirita == null || fondoTirita == null || !alexOn) return;
            bordeVerde = !bordeVerde;
            fondoTirita.setStroke(dp(tirita.getContext(), 2), bordeVerde ? 0xFF2E7D32 : 0xFF1E6EE6);
            tirita.invalidate();
            H.postDelayed(this, 600);
        }
    };

    private static void titilar(boolean on) {
        H.removeCallbacks(BORDE);
        if (tirita == null || fondoTirita == null) return;
        if (on) BORDE.run();
        else { fondoTirita.setStroke(dp(tirita.getContext(), 2), 0xFF1E6EE6); tirita.invalidate(); }
    }

    /** v89: el botón de Alex, siempre azul y notorio; oyendo lleva un punto verde que titila. */
    static View botonAlex(final Activity a) {
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(a, 12), dp(a, 7), dp(a, 12), dp(a, 7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF185FA5);
        g.setCornerRadius(dp(a, 10));
        b.setBackground(g);
        if (alexOn) {
            View p = new View(a);
            GradientDrawable v = new GradientDrawable();
            v.setShape(GradientDrawable.OVAL);
            v.setColor(0xFF7CFC5A);
            v.setStroke(dp(a, 1), Color.WHITE);
            p.setBackground(v);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 12), dp(a, 12));
            lp.rightMargin = dp(a, 6);
            b.addView(p, lp);
            AlphaAnimation an = new AlphaAnimation(1f, 0.15f);
            an.setDuration(600);
            an.setRepeatMode(Animation.REVERSE);
            an.setRepeatCount(Animation.INFINITE);
            p.startAnimation(an);
        }
        TextView t = new TextView(a);
        t.setText("Alex");
        t.setTextSize(18);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setSingleLine(true);
        b.addView(t);
        b.setContentDescription(alexOn ? "Alex está oyendo. Toque para cerrarlo" : "Prender a Alex");
        b.setOnClickListener(v -> alex(a));
        return b;
    }

    private static String nrm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
    }

    private static void orden(String dicho) {
        Activity a = actual;
        if (a == null || dicho == null) return;
        String s = nrm(dicho);
        View f = a.getCurrentFocus();
        EditText e = f instanceof EditText ? (EditText) f : null;
        if (CompraVoz.cerrar(dicho)) { parar(); a.invalidateOptionsMenu(); toast(a, "Alex cerrado"); return; }
        if (a instanceof Oyente) {
            String r, solo = CompraVoz.antesDeCerrar(dicho);      // «…arroz 3000, cerrar»: anota y se cierra
            try { r = ((Oyente) a).oir(solo != null ? solo : dicho); } catch (Exception x) { r = "No pude anotar eso, dígalo otra vez"; }
            decir("✔ " + r);
            if (solo != null) { parar(); a.invalidateOptionsMenu(); toast(a, r + ". Alex cerrado"); }
            return;
        }
        if (s.matches("^(baja|bajar|abajo|siguiente)\\b.*")) { mover(f, View.FOCUS_DOWN); decir("Okay: abajo"); return; }
        if (s.matches("^(sube|subir|arriba)\\b.*")) { mover(f, View.FOCUS_UP); decir("Okay: arriba"); return; }
        if (s.matches("^(derecha|al lado)\\b.*")) { mover(f, View.FOCUS_RIGHT); decir("Okay: derecha"); return; }
        if (s.matches("^(izquierda)\\b.*")) { mover(f, View.FOCUS_LEFT); decir("Okay: izquierda"); return; }
        if (e == null) { decir("Toque dónde quiere escribir"); return; }
        Editable t = e.getText();
        int cur = Math.max(0, e.getSelectionStart());
        if (s.matches("^(borrar todo|borra todo)$")) { t.clear(); decir("Okay: borrado"); return; }
        if (s.matches("^(borrar|borra|borre)( la)?( ultima)? palabra$") || s.equals("borrar") || s.equals("borra")) {
            if (s.contains("palabra")) {
                int i = cur;
                while (i > 0 && t.charAt(i - 1) == ' ') i--;
                while (i > 0 && t.charAt(i - 1) != ' ' && t.charAt(i - 1) != '\n') i--;
                t.delete(i, cur);
            } else t.clear();
            decir("Okay: borrado");
            return;
        }
        String ins;
        if (s.equals("punto")) ins = ".";
        else if (s.equals("coma")) ins = ",";
        else if (s.matches("^(nueva linea|nuevo renglon|enter)$")) ins = "\n";
        else {
            ins = dicho.trim();
            if (cur > 0) {
                char ant = t.charAt(cur - 1);
                if (ant != ' ' && ant != '\n') ins = " " + ins;
                if (ant == '.' || ant == '\n') ins = mayuscula(ins);
            } else ins = mayuscula(ins);
        }
        t.insert(cur, ins);
        decir("Okay: " + ins.trim());
    }

    private static String mayuscula(String s) {
        String x = s.trim();
        if (x.isEmpty()) return s;
        int k = s.indexOf(x.charAt(0));
        return s.substring(0, k) + Character.toUpperCase(x.charAt(0)) + s.substring(k + 1);
    }

    private static void mover(View f, int dir) {
        if (f == null) return;
        View n = f.focusSearch(dir);
        if (n != null) n.requestFocus();
    }

    static void ajustesAlex(final Activity a) {
        final SharedPreferences p = prefs(a);
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(a, 14), dp(a, 8), dp(a, 14), dp(a, 8));
        final TextView t = new TextView(a);
        t.setTextColor(Color.BLACK);
        t.setTextSize(16);
        t.setText("Opacidad: " + p.getInt("alex_op", 75) + " %");
        l.addView(t);
        android.widget.SeekBar sb = new android.widget.SeekBar(a);
        sb.setMax(80);
        sb.setProgress(p.getInt("alex_op", 75) - 20);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int v, boolean u) { t.setText("Opacidad: " + (v + 20) + " %"); p.edit().putInt("alex_op", v + 20).apply(); }
            public void onStartTrackingTouch(android.widget.SeekBar s) {}
            public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        l.addView(sb);
        LinearLayout f = new LinearLayout(a);
        String[][] ts = {{"S", "Pequeño"}, {"M", "Mediano"}, {"L", "Grande"}};
        for (final String[] x : ts) {
            Button b = boton(a, x[1], 0xFF1E6EE6);
            b.setOnClickListener(v -> { p.edit().putString("alex_tam", x[0]).apply(); toast(a, "Tamaño: " + x[1]); });
            f.addView(b, new LinearLayout.LayoutParams(0, dp(a, 48), 1));
        }
        l.addView(f);
        new AlertDialog.Builder(a).setTitle("Alex: cómo se ve").setView(l).setPositiveButton("Listo", (d, w) -> {
            if (alexOn && actual == a) { if (tirita != null && tirita.getParent() instanceof ViewGroup) ((ViewGroup) tirita.getParent()).removeView(tirita); tirita = null; ponerTirita(a); decir("Alex oyendo"); }
        }).show();
    }

    // ================= ? Cómo se hace =================
    private static String[][][] temas(String id) {
        String[][] alex = {{"Alex", "Toque «Alex» arriba: abajo aparece la tirita azul."}, {"Toque donde va a escribir", "Toque el renglón o la casilla."}, {"Hable", "Lo que dicte queda escrito ahí. Diga «baja» para pasar a la siguiente casilla."}, {"«Cerrar»", "Diga «cerrar» o «Alex, cerrar», o toque otra vez el botón azul."}};
        String[][] ver = {{"Ver", "Toque «Ver» arriba."}, {"75 %  100 %  125 %  150 %", "Escoja el tamaño de la letra. Con − y + ajusta de 5 en 5."}, {"Listo", "La app recuerda el tamaño que dejó."}};
        switch (id) {
            case "compras":
                return new String[][][]{
                        {{"Comprar hablando con Alex"}, {"Alex", "Toque «Alex» arriba y hable. No tiene que tocar ninguna casilla."}, {"«Almacén D1»", "Diga el almacén. También puede tocarlo."}, {"«Una caja de leche, 42.000, trae 12»", "Diga cantidad, artículo, valor y cuántas trae. Alex llena todo."}, {"Casilla amarilla", "Es algo que no se dijo o no se entendió. Tóquela y dígalo o escríbalo."}},
                        {{"Ver cuánto he gastado"}, {"✔ Comprado", "Al pagar, toque «Comprado» en la lista (o diga «comprado»). Solo esas suman."}, {"← Mis listas", "Toque ← Mis listas."}, {"📊 Mis gastos", "Escoja semana, 15 días, mes o año. Con ◀ ▶ ve los anteriores."}, {"ChpExcel", "Toque ChpExcel para pasar todo a nuestro Excel."}, {"«¿Cuánto gasté este mes?»", "También se lo puede preguntar a Alex."}},
                        {{"Corregir hablando"}, {"«Corrige el precio, 45.000»", "Cambia el último artículo."}, {"«Corrige la leche, 45.000»", "Cambia el artículo que usted nombra."}, {"«Borra el artículo 2»", "Lo quita de la lista."}, {"«Deshacer»", "Deja la lista como estaba antes."}},
                        {{"Hacer una lista nueva"}, {"＋  Nueva lista", "Toque ＋ Nueva lista."}, {"Nombre de la lista", "Escriba el nombre (ej. Mercado D1)."}, {"＋ Agregar a mano", "Toque ＋ Agregar a mano por cada cosa."}, {"Cantidad y precio", "Escriba cuánto y el precio: el total se saca solo."}, {"TOTAL", "Abajo ve el total de toda la lista."}},
                        {{"Abrir una lista guardada"}, {"←  Mis listas", "Toque ← Mis listas."}, {"Toque la lista", "Toque la que quiere abrir."}},
                        {{"Ver más grande"}, ver[0], ver[1], ver[2]}};
            case "escribir":
                return new String[][][]{
                        {{"Corregir un escrito"}, {"Escriba o dicte", "Escriba o dicte el mensaje en la hoja."}, {"✨ Corregir", "Toque ✨ Corregir: lo que cambie queda en amarillo."}, {"Palabra amarilla", "Si no le gusta un cambio, toque la palabra amarilla y se deshace."}},
                        {{"Organizar con Gemini"}, {"📋 Organizar", "Toque 📋 Organizar para dejar el escrito bien redactado."}, {"Revise", "Lea cómo quedó antes de enviarlo."}},
                        {{"Oírlo con voz de locutor"}, {"🔊 Escuchar", "Toque 🔊 Escuchar para oír el escrito."}, {"Deje presionado 🔊", "Para graduar tono y velocidad."}},
                        {{"Trabajar con Alex"}, alex[0], alex[1], alex[2], alex[3]},
                        {{"Ver más grande"}, ver[0], ver[1], ver[2]}};
            case "cuentas":
                return new String[][][]{
                        {{"Hacer una cuenta"}, {"＋  Nueva hoja", "Toque ＋ Nueva hoja."}, {"Toque la casilla", "Toque la casilla donde va el dato."}, {"Escriba", "Escriba el número o el texto y toque ✓."}},
                        {{"Multiplicar y sumar"}, {"=B2*C2", "En la casilla del total escriba =B2*C2 (cantidad por precio)."}, {"⬇ Copiar abajo", "Toque ⬇ Copiar abajo para repetirlo en las demás filas."}, {"Σ", "Toque Σ para sumar la columna."}},
                        {{"Borrar"}, {"🗑 Borrar", "Toque la casilla y luego 🗑 Borrar."}},
                        {{"Trabajar con Alex"}, alex[0], alex[1], alex[2], alex[3]},
                        {{"Ver más grande"}, ver[0], ver[1], ver[2]}};
            default:
                return new String[][][]{
                        {{"Escribir una nota"}, {"＋  Nueva hoja", "Toque ＋ Nueva hoja."}, {"Escriba aquí…", "Toque la hoja y escriba (o dicte con 🎤)."}, {"💾 Guardar", "Abajo toque 💾 Guardar. También PNG, Imprimir o WhatsApp."}},
                        {{"Dar formato"}, {"Seleccione el texto", "Deje el dedo sobre una palabra y arrastre."}, {"B   A   resaltador", "Toque B (negrilla), una A de color o un resaltador."}, {"↶ Deshacer", "Si se equivocó, toque ↶ Deshacer."}},
                        {{"Trabajar con Alex"}, alex[0], alex[1], alex[2], alex[3]},
                        {{"Ver más grande"}, ver[0], ver[1], ver[2]}};
        }
    }

    static void comoSeHace(final Activity a, String id) {
        final String[][][] ts = temas(id);
        String[] nombres = new String[ts.length];
        for (int i = 0; i < ts.length; i++) nombres[i] = (i + 1) + ". " + ts[i][0][0];
        new AlertDialog.Builder(a).setTitle("Cómo se hace").setItems(nombres, (d, w) -> reproducir(a, ts[w])).setNegativeButton("Cerrar", null).show();
    }

    private static void reproducir(final Activity a, final String[][] tema) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = dp(a, 16);
        l.setPadding(p, p, p, p);
        final TextView tgt = new TextView(a);
        tgt.setTextSize(22);
        tgt.setTypeface(Typeface.DEFAULT_BOLD);
        tgt.setTextColor(Color.BLACK);
        tgt.setGravity(Gravity.CENTER);
        tgt.setPadding(dp(a, 14), dp(a, 8), dp(a, 14), dp(a, 8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(a, 3), 0xFFC62828);
        g.setCornerRadius(dp(a, 10));
        tgt.setBackground(g);
        final TextView tx = new TextView(a);
        tx.setTextSize(18);
        tx.setTextColor(Color.BLACK);
        tx.setGravity(Gravity.CENTER);
        tx.setPadding(0, dp(a, 14), 0, dp(a, 6));
        final TextView paso = new TextView(a);
        paso.setTextSize(14);
        paso.setTextColor(Color.BLACK);
        final ProgressBar barra = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        barra.setMax(100);
        l.addView(tgt);
        l.addView(tx);
        l.addView(paso);
        l.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 10)));
        AlphaAnimation an = new AlphaAnimation(1f, 0.25f);
        an.setDuration(550);
        an.setRepeatMode(Animation.REVERSE);
        an.setRepeatCount(Animation.INFINITE);
        tgt.startAnimation(an);
        final int[] k = {1};
        final long[] t0 = {System.currentTimeMillis()};
        final Runnable mostrar = () -> {
            tgt.setText(tema[k[0]][0]);
            tx.setText(tema[k[0]][1]);
            paso.setText("Paso " + k[0] + " de " + (tema.length - 1));
            t0[0] = System.currentTimeMillis();
        };
        mostrar.run();
        final AlertDialog d = new AlertDialog.Builder(a).setTitle(tema[0][0]).setView(l)
                .setNegativeButton("◀ Atrás", null).setNeutralButton("Siguiente ▶", null).setPositiveButton("Cerrar", null).create();
        final Runnable[] tic = new Runnable[1];
        tic[0] = () -> {
            if (!d.isShowing()) return;
            long ms = System.currentTimeMillis() - t0[0];
            barra.setProgress((int) Math.min(100, ms / 100));
            if (ms >= 10000) { k[0] = k[0] % (tema.length - 1) + 1; mostrar.run(); }
            H.postDelayed(tic[0], 200);
        };
        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> { k[0] = Math.max(1, k[0] - 1); mostrar.run(); });
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> { k[0] = k[0] % (tema.length - 1) + 1; mostrar.run(); });
            H.postDelayed(tic[0], 200);
        });
        d.show();
    }

    // ================= utilidades =================
    static void toast(Context c, String m) { android.widget.Toast.makeText(c, m, android.widget.Toast.LENGTH_LONG).show(); }
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private static Button boton(Context c, String t, int color) {
        Button b = new Button(c);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 10));
        b.setBackground(g);
        return b;
    }
}
