package co.jose.mibarra;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Versión 75: el detector de voz de las pantallas (Escribir bien…), sin la ventana de Google y sin pitos.
 * Con internet usa el mismo motor de Google que usa Gboard, pero escondido y callado.
 * Sin internet (o si Google falla) sigue con el oído propio (Vosk, español guardado en el celular).
 * Escucha seguido: cada frase se escribe sola. Se apaga cuando él deja de hablar unos segundos o toca 🎤 otra vez.
 */
final class Dictado {

    interface Oyente {
        void parcial(String t);
        void frase(String t);
        /** oyendo = micrófono en verde. nota = letrero corto (o null). */
        void estado(boolean oyendo, String nota);
        /** No hay internet y todavía no está guardado el español. */
        void faltaEspanol();
    }

    private static final long SILENCIO_MAX = 6_000L;   // se apaga solo después de 6 s sin oír nada

    private final Context c;
    private final Oyente o;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SpeechRecognizer sr;
    private Intent pedido;
    private boolean oyendo, local;
    private long ultimaVoz;
    private int errores;

    Dictado(Context c, Oyente o) { this.c = c; this.o = o; }

    boolean oyendo() { return oyendo; }

    void empezar() {
        if (oyendo) return;
        oyendo = true;
        errores = 0;
        ultimaVoz = System.currentTimeMillis();
        // v80: primero el oído propio (gratis, guardado en el celular); si no está, Google escondido y callado
        if (VozLocal.listo(c)) conOidoPropio();
        else if (hayInternet(c) && SpeechRecognizer.isRecognitionAvailable(c)) google();
        else conOidoPropio();
    }

    void parar() {
        boolean estaba = oyendo;
        oyendo = false;
        h.removeCallbacksAndMessages(null);
        if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) {} sr = null; }
        if (local) { try { VozLocal.parar(); } catch (Throwable ignored) {} local = false; }
        devolverSonido(1200);
        if (estaba) o.estado(false, null);
    }

    // ---------------- Google escondido ----------------

    private SpeechRecognizer reconocedor() {
        try {
            for (android.content.pm.ResolveInfo ri : c.getPackageManager().queryIntentServices(
                    new Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0))
                if (ri.serviceInfo != null && "com.google.android.googlequicksearchbox".equals(ri.serviceInfo.packageName))
                    return SpeechRecognizer.createSpeechRecognizer(c,
                            new android.content.ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name));
        } catch (Exception ignored) {}
        return SpeechRecognizer.createSpeechRecognizer(c);
    }

    private void google() {
        silenciar();
        sr = reconocedor();
        sr.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { if (oyendo) o.estado(true, "🟢 Escuchando… hable tranquilo"); }
            @Override public void onBeginningOfSpeech() { ultimaVoz = System.currentTimeMillis(); }
            @Override public void onRmsChanged(float v) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) { ultimaVoz = System.currentTimeMillis(); o.parcial(r.get(0)); }
            }
            @Override public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) { o.frase(r.get(0).trim()); ultimaVoz = System.currentTimeMillis(); }
                errores = 0;
                seguir();
            }
            @Override public void onError(int e) {
                if (!oyendo) return;
                boolean sinRed = e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER;
                boolean callado = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { parar(); o.estado(false, "Falta el permiso del micrófono"); return; }
                if (sinRed) { cambiarAPropio(); return; }
                if (callado) { seguir(); return; }
                // Otros tropiezos de Google: reintenta 2 veces y luego pasa al oído propio
                if (++errores >= 3) { cambiarAPropio(); return; }
                if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) {} sr = null; }
                h.postDelayed(() -> { if (oyendo && !local) google(); },
                        e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT ? 900 : 200);
            }
            @Override public void onEvent(int t, Bundle b) {}
        });
        pedido = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.getPackageName());
        try { sr.startListening(pedido); } catch (Exception ex) { cambiarAPropio(); }
    }

    /** Vuelve a escuchar de una vez (sin cerrar el oído) mientras no lleve 6 s callado. */
    private void seguir() {
        if (!oyendo) return;
        if (System.currentTimeMillis() - ultimaVoz > SILENCIO_MAX) { parar(); return; }
        try { sr.startListening(pedido); }
        catch (Exception ex) {
            if (sr != null) { try { sr.destroy(); } catch (Exception ignored) {} sr = null; }
            h.postDelayed(() -> { if (oyendo && !local) google(); }, 150);
        }
    }

    private void cambiarAPropio() {
        if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) {} sr = null; }
        conOidoPropio();
    }

    // ---------------- Oído propio (sin internet) ----------------

    private void conOidoPropio() {
        if (!oyendo) return;
        if (!VozLocal.listo(c)) {
            oyendo = false;
            devolverSonido(300);
            o.estado(false, null);
            o.faltaEspanol();
            return;
        }
        local = true;
        o.estado(true, "🟢 Escuchando sin internet… hable tranquilo");
        VozLocal.escuchar(c, new VozLocal.Oido() {
            @Override public void parcial(String t) { if (!oyendo) return; ultimaVoz = System.currentTimeMillis(); o.parcial(t); }
            @Override public void frase(String t) { if (!oyendo) return; ultimaVoz = System.currentTimeMillis(); o.frase(t); }
            @Override public void error(String txt) {
                if (!oyendo) return;
                // v80: si el propio falla y hay internet, sigue con Google escondido (sin pitos)
                if (hayInternet(c) && SpeechRecognizer.isRecognitionAvailable(c)) {
                    try { VozLocal.parar(); } catch (Throwable ignored) {}
                    local = false;
                    h.post(Dictado.this::google);
                    return;
                }
                parar(); o.estado(false, txt);
            }
            @Override public void terminado() { if (oyendo) parar(); }
        });
        vigilarSilencioPropio();
    }

    private void vigilarSilencioPropio() {
        h.postDelayed(() -> {
            if (!oyendo || !local) return;
            if (System.currentTimeMillis() - ultimaVoz > SILENCIO_MAX) { parar(); return; }
            vigilarSilencioPropio();
        }, 500);
    }

    // ---------------- Sin pitos ----------------

    private static final int[] CANALES = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION};
    private final boolean[] yaMudo = new boolean[CANALES.length];
    private boolean silenciado;
    private final Runnable devolver = this::devolverAhora;

    private void devolverAhora() {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            for (int i = 0; i < CANALES.length; i++)
                if (!yaMudo[i]) am.adjustStreamVolume(CANALES[i], AudioManager.ADJUST_UNMUTE, 0);
        } catch (Exception ignored) {}
        silenciado = false;
    }

    private void silenciar() {
        h.removeCallbacks(devolver);
        if (!silenciado) {
            try {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                for (int i = 0; i < CANALES.length; i++) {
                    yaMudo[i] = am.isStreamMute(CANALES[i]);
                    if (!yaMudo[i]) am.adjustStreamVolume(CANALES[i], AudioManager.ADJUST_MUTE, 0);
                }
                silenciado = true;
            } catch (Exception ignored) { silenciado = false; }
        }
        // por si acaso, el sonido nunca queda apagado para siempre
        new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!oyendo && silenciado) devolver.run(); }, 5 * 60_000);
    }

    private void devolverSonido(long espera) {
        if (!silenciado) return;
        new Handler(Looper.getMainLooper()).postDelayed(devolver, espera);
    }

    // ---------------- Internet ----------------

    static boolean hayInternet(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return false; }
    }

    static boolean conWifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return hayInternet(c) && !cm.isActiveNetworkMetered();
        } catch (Exception e) { return false; }
    }
}
