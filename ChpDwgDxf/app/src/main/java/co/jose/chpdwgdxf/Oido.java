package co.jose.chpdwgdxf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/** v1.1 · Un solo dictado, sin pitos, para el buscador. */
final class Oido implements RecognitionListener {
    interface Oyente { void oyendo(boolean si); void dijo(String t); void falla(String t); }
    private final Activity a; private final Oyente o; private SpeechRecognizer s;
    Oido(Activity a, Oyente o) { this.a = a; this.o = o; }

    void empezar() {
        parar(); if (!SpeechRecognizer.isRecognitionAvailable(a)) { o.falla("Este celular no tiene el dictado de Google instalado"); return; }
        mudo(true); s = SpeechRecognizer.createSpeechRecognizer(a); s.setRecognitionListener(this);
        s.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO").putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName())); o.oyendo(true);
    }
    void parar() { if (s == null) return; try { s.destroy(); } catch (Exception ignored) { } s = null; o.oyendo(false); new Handler(Looper.getMainLooper()).postDelayed(() -> mudo(false), 500); }
    private void mudo(boolean si) { try { AudioManager m = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE); int f = si ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE; m.adjustStreamVolume(AudioManager.STREAM_SYSTEM, f, 0); m.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, f, 0); } catch (Throwable ignored) { } }

    @Override public void onResults(Bundle b) { ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); parar(); if (l != null && !l.isEmpty()) o.dijo(l.get(0)); }
    @Override public void onError(int e) { parar(); if (e != SpeechRecognizer.ERROR_CLIENT) o.falla(e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ? "Para dictar hace falta internet" : "No le oí. Toque el micrófono otra vez"); }
    @Override public void onReadyForSpeech(Bundle b) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float v) { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onPartialResults(Bundle b) { }
    @Override public void onEvent(int t, Bundle b) { }
}
