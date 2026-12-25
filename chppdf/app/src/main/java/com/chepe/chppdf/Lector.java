package com.chepe.chppdf;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Lee el PDF en voz alta con Antonio de Acapela. Si Acapela no está, avisa; nunca cambia de voz por su cuenta. */
final class Lector {
    static final String ACAPELA = "com.acapelagroup.android.tts";

    interface Hoja { void frases(int hoja, Listas l); int cuantas(); }
    interface Listas { void listas(TextoHoja t); }
    interface Avisos { void frase(int hoja, int a, int b); void estado(); void aviso(String s); }

    private static Lector uno;
    static synchronized Lector de(Context c) { if (uno == null) uno = new Lector(c.getApplicationContext()); return uno; }

    private final Context c; private final SharedPreferences p; private final Handler ui = new Handler(Looper.getMainLooper());
    private TextToSpeech tts; private String motorListo; private boolean lista;
    Hoja fuente; Avisos avisos;
    boolean prendido, sonando;
    int hoja, frase; private TextoHoja texto; private List<int[]> frases = new ArrayList<>();
    private int vuelta, encolada = -1, callado;

    private Lector(Context c) { this.c = c; p = c.getSharedPreferences("lector", Context.MODE_PRIVATE); }

    /** Las apps de voz del celular: {nombre, paquete}. */
    static List<String[]> motores(Context c) {
        List<String[]> r = new ArrayList<>();
        try {
            for (ResolveInfo i : c.getPackageManager().queryIntentServices(new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0))
                r.add(new String[]{String.valueOf(i.loadLabel(c.getPackageManager())), i.serviceInfo.packageName});
        } catch (Exception ignored) {}
        boolean esta = false;
        for (String[] m : r) if (m[1].toLowerCase(Locale.ROOT).contains("acapela")) esta = true;
        if (!esta) try { c.getPackageManager().getPackageInfo(ACAPELA, 0); r.add(0, new String[]{"Acapela", ACAPELA}); } catch (Exception ignored) {}
        return r;
    }
    static String acapela(Context c) { for (String[] m : motores(c)) if (m[1].toLowerCase(Locale.ROOT).contains("acapela")) return m[1]; return null; }

    /** El motor que toca: el que él escogió o Acapela. null = hay que preguntarle. */
    String motor() {
        String m = p.getString("motor", null);
        if (m != null) for (String[] x : motores(c)) if (x[1].equals(m)) return m;
        return acapela(c);
    }
    String nombreVoz() {
        String m = motor();
        if (m == null) return "Sin voz";
        String v = p.getString("voz_" + m, "");
        String n = v.toLowerCase(Locale.ROOT).contains("antonio") || v.isEmpty() && m.contains("acapela") ? "Antonio" : v.isEmpty() ? "del celular" : v;
        return m.contains("acapela") ? n + " (Acapela)" : n;
    }
    void escogerMotor(String m) { p.edit().putString("motor", m).apply(); apagarMotor(); }
    void escogerVoz(String v) { p.edit().putString("voz_" + motor(), v).apply(); ponerVoz(); repetir(); }

    float vel() { return p.getInt("vel", 95) / 100f; }
    void ponerVel(float v) { p.edit().putInt("vel", Math.round(Math.max(0.5f, Math.min(2f, v)) * 100)).apply(); if (lista) tts.setSpeechRate(vel()); repetir(); }
    boolean latino() { return p.getBoolean("latino", true); }
    void ponerLatino(boolean b) { p.edit().putBoolean("latino", b).apply(); repetir(); }

    interface Listo { void listo(boolean bien); }
    void conMotor(final Listo l) {
        final String m = motor();
        if (m == null) { l.listo(false); return; }
        if (lista && m.equals(motorListo)) { l.listo(true); return; }
        apagarMotor();
        final TextToSpeech[] este = new TextToSpeech[1];
        este[0] = new TextToSpeech(c, s -> ui.post(() -> {
            if (este[0] != tts) return;
            lista = s == TextToSpeech.SUCCESS; motorListo = m;
            if (lista) { ponerVoz(); tts.setOnUtteranceProgressListener(oido); }
            l.listo(lista);
        }), m);
        tts = este[0];
    }
    private void apagarMotor() { lista = false; motorListo = null; if (tts != null) try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {} tts = null; }

    static boolean espanol(Voice v) {
        Locale l = v.getLocale(); if (l == null) return false;
        String iso; try { iso = l.getISO3Language(); } catch (Exception e) { iso = ""; }
        return "es".equals(l.getLanguage()) || "spa".equals(l.getLanguage()) || "spa".equals(iso) || String.valueOf(v.getName()).toLowerCase(Locale.ROOT).contains("antonio");
    }
    /** Las voces en español del motor (si el motor no dice el idioma, todas). */
    List<String> voces() {
        List<String> es = new ArrayList<>(), todas = new ArrayList<>();
        try { for (Voice v : tts.getVoices()) { todas.add(v.getName()); if (espanol(v)) es.add(v.getName()); } } catch (Exception ignored) {}
        List<String> r = es.isEmpty() ? todas : es; java.util.Collections.sort(r); return r;
    }
    private void ponerVoz() {
        if (!lista) return;
        try { tts.setLanguage(new Locale("es", "ES")); } catch (Exception ignored) {}
        String q = p.getString("voz_" + motorListo, "");
        try {
            Voice escogida = null;
            for (Voice v : tts.getVoices()) {
                String n = String.valueOf(v.getName());
                if (n.equals(q)) { escogida = v; break; }
                if (q.isEmpty() && n.toLowerCase(Locale.ROOT).contains("antonio")) escogida = v;
            }
            if (escogida != null) tts.setVoice(escogida);
        } catch (Exception ignored) {}
        tts.setSpeechRate(vel());
        tts.setPitch(motorListo.contains("acapela") ? 0.9f : 1f);
    }

    // ---------- leer ----------
    void empezar(Hoja f, int h, int desde) {
        fuente = f; prendido = true; sonando = true; vuelta++;
        c.startService(new Intent(c, LeerService.class));
        cargar(h, desde, 0);
        ui.removeCallbacks(vigia); ui.postDelayed(vigia, 4000);
    }
    private void cargar(final int h, final int desde, final int vacias) {
        if (fuente == null || h < 0 || h >= fuente.cuantas()) {
            boolean nada = vacias > 0 && fuente != null && vacias >= fuente.cuantas();
            parar(); if (avisos != null) avisos.aviso(nada ? "Este PDF no tiene letras para leer" : "✔ Terminó de leer"); return;
        }
        hoja = h; encolada = -1; final int v = vuelta;
        fuente.frases(h, t -> ui.post(() -> {
            if (v != vuelta || !prendido) return;
            texto = t; frases = t == null ? new ArrayList<>() : t.frases(); frase = 0;
            while (frase < frases.size() && frases.get(frase)[1] <= desde) frase++;
            if (frase >= frases.size()) { cargar(h + 1, 0, vacias + 1); return; }
            decir(true);
        }));
    }
    private void decir(boolean cortar) {
        if (!prendido || !sonando || !lista || frase >= frases.size()) { avisar(); return; }
        if (cortar) { tts.stop(); encolada = frase - 1; }
        // siempre van dos frases en fila: así no hay huecos ni se corta
        while (encolada < Math.min(frase + 1, frases.size() - 1)) {
            encolada++;
            int[] f = frases.get(encolada);
            tts.speak(preparar(texto.pedazo(f[0], f[1])), TextToSpeech.QUEUE_ADD, new Bundle(), vuelta + ":" + hoja + ":" + encolada);
        }
        callado = 0; avisar();
    }
    private final UtteranceProgressListener oido = new UtteranceProgressListener() {
        @Override public void onStart(String id) { ui.post(() -> { int k = mia(id); if (k < 0) return; frase = k; callado = 0; decir(false); }); }
        @Override public void onDone(String id) { ui.post(() -> { int k = mia(id); if (k < 0) return; if (k >= frases.size() - 1) cargar(hoja + 1, 0, 0); }); }
        @Override public void onError(String id) { onDone(id); }
    };
    private int mia(String id) {
        try { String[] x = id.split(":"); return prendido && sonando && Integer.parseInt(x[0]) == vuelta && Integer.parseInt(x[1]) == hoja ? Integer.parseInt(x[2]) : -1; } catch (Exception e) { return -1; }
    }
    /** Si la voz se queda callada sin haber terminado, sigue en la misma frase. */
    private final Runnable vigia = new Runnable() { public void run() {
        if (!prendido) return;
        if (sonando && lista && frases.size() > 0) {
            boolean habla = false; try { habla = tts.isSpeaking(); } catch (Exception ignored) {}
            if (habla) callado = 0; else if (++callado >= 2) { vuelta++; decir(true); }
        }
        ui.postDelayed(this, 2500);
    }};
    private void avisar() {
        if (avisos == null) return;
        if (frase < frases.size()) avisos.frase(hoja, frases.get(frase)[0], frases.get(frase)[1]);
        avisos.estado();
    }
    private void repetir() { if (prendido && sonando && lista) { vuelta++; decir(true); } }
    void pausar() { if (!prendido) return; sonando = !sonando; vuelta++; if (sonando) decir(true); else { if (tts != null) tts.stop(); avisar(); } LeerService.pintar(c); }
    void saltar(int n) {
        if (!prendido) return; vuelta++; int k = frase + n;
        if (k < 0) { if (hoja > 0) cargar(hoja - 1, 0, 0); else { frase = 0; decir(true); } }
        else if (k >= frases.size()) cargar(hoja + 1, 0, 0);
        else { frase = k; if (sonando) decir(true); else avisar(); }
    }
    void parar() {
        prendido = sonando = false; vuelta++; if (tts != null) try { tts.stop(); } catch (Exception ignored) {}
        c.stopService(new Intent(c, LeerService.class));
        if (avisos != null) avisos.estado();
    }
    void morir() { parar(); apagarMotor(); fuente = null; avisos = null; }
    void probar() { if (lista && !(prendido && sonando)) tts.speak(preparar("Hola José. Así suena esta voz."), TextToSpeech.QUEUE_FLUSH, null, "prueba"); }

    String preparar(String t) {
        String s = TextoHoja.paraLeer(t).replace("*", "").replace("•", "").replace("_", " ").replaceAll("[.·…]{4,}", " ").replaceAll("\\$\\s?([\\d.,]*\\d)", "$1 pesos");
        if (latino() && motorListo != null && motorListo.contains("acapela"))
            s = s.replace('z', 's').replace('Z', 'S').replaceAll("c([eéií])", "s$1").replaceAll("C([eEéÉiIíÍ])", "S$1");
        return s;
    }
}
