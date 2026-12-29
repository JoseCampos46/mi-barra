package co.jose.miinventor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Locale;

/**
 * v8.8 · Alex 2: el ayudante de voz que trabaja DENTRO de la app.
 * Se prende y se apaga con la tecla ALEX; también se apaga diciendo «cerrar».
 * Escucha sin pitos (silencia los sonidos del sistema mientras está prendido) y,
 * mientras habla, no escucha (para no oírse a sí mismo).
 */
final class Alex2 {

    interface Oyente { void oir(String texto); void estado(boolean activo); }

    private final Activity act;
    private final Oyente oyente;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private boolean ttsListo, hablando, escuchando;
    boolean activo;
    final Vista vista;

    static final String[] PALABRAS = {"línea", "rectángulo", "círculo", "mover", "rotar", "borrar", "finalizar", "cerrar",
            "cero cero", "centro", "midpoint", "endpoint", "cuadrante", "libre", "cualquiera", "pasante", "deshacer", "zoom"};

    Alex2(Activity a, Oyente o) {
        act = a;
        oyente = o;
        vista = new Vista(a);
    }

    void encender() {
        if (activo) return;
        if (!SpeechRecognizer.isRecognitionAvailable(act)) {
            vista.decir("Este celular no tiene reconocimiento de voz");
            return;
        }
        activo = true;
        silenciar(true);
        if (tts == null) {
            tts = new TextToSpeech(act, st -> {
                if (st == TextToSpeech.SUCCESS) {
                    tts.setLanguage(new Locale("es", "CO"));
                    tts.setSpeechRate(1.05f);
                    ttsListo = true;
                }
            });
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { h.post(() -> { hablando = false; escuchar(); }); }
                @Override public void onError(String id) { h.post(() -> { hablando = false; escuchar(); }); }
            });
        }
        if (sr == null) {
            sr = SpeechRecognizer.createSpeechRecognizer(act);
            sr.setRecognitionListener(new Escucha());
        }
        vista.visible(true);
        oyente.estado(true);
        decir("Hola, José. ¿Qué dibujamos?");
    }

    void apagar() {
        if (!activo) return;
        activo = false;
        h.removeCallbacksAndMessages(null);
        try { if (sr != null) sr.cancel(); } catch (Throwable ignored) { }
        try { if (tts != null) tts.stop(); } catch (Throwable ignored) { }
        escuchando = false; hablando = false;
        silenciar(false);
        vista.visible(false);
        oyente.estado(false);
    }

    void liberar() {
        apagar();
        try { if (sr != null) sr.destroy(); } catch (Throwable ignored) { }
        try { if (tts != null) tts.shutdown(); } catch (Throwable ignored) { }
        sr = null; tts = null;
    }

    /** Dice el mensaje (burbuja + voz corta) y luego vuelve a escuchar. */
    void decir(String t) {
        vista.decir(t);
        if (!activo) return;
        try { if (sr != null && escuchando) sr.cancel(); } catch (Throwable ignored) { }
        escuchando = false;
        if (ttsListo && tts != null) {
            hablando = true;
            Bundle b = new Bundle();
            tts.speak(t.replace("¿", "").replace("(", "").replace(")", ""), TextToSpeech.QUEUE_FLUSH, b, "alex" + System.nanoTime());
        } else h.postDelayed(this::escuchar, 250);
    }

    private void escuchar() {
        if (!activo || hablando || escuchando || sr == null) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.getPackageName());
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L);
        if (Build.VERSION.SDK_INT >= 33) {
            ArrayList<String> p = new ArrayList<>();
            for (String s : PALABRAS) p.add(s);
            i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, p);
        }
        try { sr.startListening(i); escuchando = true; vista.oyendo(true); }
        catch (Throwable t) { escuchando = false; h.postDelayed(this::escuchar, 800); }
    }

    private final class Escucha implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle b) { vista.oyendo(true); }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { vista.oyendo(false); }
        @Override public void onPartialResults(Bundle b) { }
        @Override public void onEvent(int t, Bundle b) { }

        @Override
        public void onError(int e) {
            escuchando = false;
            vista.oyendo(false);
            if (!activo) return;
            if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                act.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 21);
                vista.decir("Permita el micrófono y toque ALEX otra vez");
                apagar();
                return;
            }
            h.postDelayed(Alex2.this::escuchar, e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 700 : 250);
        }

        @Override
        public void onResults(Bundle b) {
            escuchando = false;
            vista.oyendo(false);
            ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String t = r != null && !r.isEmpty() ? r.get(0) : "";
            if (activo && !t.trim().isEmpty()) {
                String n = normal(t);
                if (n.contains("cerrar")) { vista.decir("Listo, me callo."); apagar(); return; }
                oyente.oir(t);
            }
            h.postDelayed(Alex2.this::escuchar, 200);
        }
    }

    /** Sin pitos: mientras Alex está prendido se silencian los sonidos del sistema. */
    private void silenciar(boolean si) {
        try {
            AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
            int f = si ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE;
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, f, 0);
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, f, 0);
        } catch (Throwable ignored) { }
    }

    /** minúsculas y sin tildes */
    static String normal(String t) {
        String s = java.text.Normalizer.normalize(t.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD);
        return s.replaceAll("\\p{M}", "").trim();
    }

    // ---------------- el muñequito ----------------

    /**
     * Muñequito azul pequeño, semitransparente. NO estorba: los toques lo atraviesan
     * (si hay una línea debajo, se agarra la línea). Solo la palabra «Cerrar» se puede tocar.
     */
    final class Vista extends View {
        float fx = 0.97f, fy = 0.08f;          // posición (fracción de la pantalla)
        float opacidad = 0.75f, tam = 1f;
        String burbuja = "";
        boolean ver, oye, moviendo;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cerrar = new RectF();
        private final float dp;

        Vista(Context c) {
            super(c);
            dp = c.getResources().getDisplayMetrics().density;
            setVisibility(GONE);
        }

        void visible(boolean v) { ver = v; setVisibility(v ? VISIBLE : GONE); invalidate(); }
        void decir(String t) { burbuja = t; if (!ver) { visible(true); h.postDelayed(() -> { if (!activo) visible(false); }, 2500); } invalidate(); }
        void oyendo(boolean o) { oye = o; invalidate(); }

        private int a(int col) { return ((int) (opacidad * 255) << 24) | (col & 0xFFFFFF); }

        @Override
        protected void onDraw(Canvas c) {
            float k = dp * tam;
            float x = fx * getWidth(), y = fy * getHeight();
            x = Math.max(16 * k, Math.min(getWidth() - 16 * k, x));
            y = Math.max(14 * k, Math.min(getHeight() - 50 * k, y));
            int azul = oye ? 0x2EDC5A : 0x1E6EFF;
            p.setStyle(Paint.Style.FILL);
            p.setColor(a(azul));
            c.drawCircle(x, y, 8 * k, p);
            c.drawRoundRect(x - 9 * k, y + 9 * k, x + 9 * k, y + 26 * k, 7 * k, 7 * k, p);
            p.setColor(a(0xFFFFFF));
            c.drawCircle(x - 3 * k, y - 1 * k, 1.5f * k, p);
            c.drawCircle(x + 3 * k, y - 1 * k, 1.5f * k, p);
            p.setTextSize(10 * k);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            float tw = p.measureText("Cerrar");
            cerrar.set(x - tw / 2 - 5 * k, y + 29 * k, x + tw / 2 + 5 * k, y + 44 * k);
            p.setColor(a(0xE6EEFF));
            c.drawRoundRect(cerrar, 4 * k, 4 * k, p);
            p.setColor(0xFF14285A);
            c.drawText("Cerrar", x, y + 40 * k, p);
            if (burbuja != null && !burbuja.isEmpty()) {
                p.setTextSize(13 * dp);
                p.setTextAlign(Paint.Align.LEFT);
                String[] ls = burbuja.split("\n");
                float bw = 0;
                for (String l : ls) bw = Math.max(bw, p.measureText(l));
                bw += 20 * dp;
                float bh = ls.length * 19 * dp + 10 * dp;
                boolean izq = x > getWidth() / 2f;
                float bx = izq ? x - 18 * k - bw : x + 18 * k;
                bx = Math.max(4 * dp, Math.min(getWidth() - bw - 4 * dp, bx));
                float by = y - bh / 2 + 6 * k;
                by = Math.max(4 * dp, by);
                p.setColor(a(0xE1ECFF));
                c.drawRoundRect(bx, by, bx + bw, by + bh, 10 * dp, 10 * dp, p);
                p.setColor(0xFF0A1E50);
                for (int i = 0; i < ls.length; i++) c.drawText(ls[i], bx + 10 * dp, by + 19 * dp + i * 19 * dp, p);
            }
            if (moviendo) {
                p.setTextSize(14 * dp); p.setTextAlign(Paint.Align.CENTER); p.setColor(0xFFFFDC00);
                c.drawText("Toque donde quiere a Alex", getWidth() / 2f, getHeight() / 2f, p);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (moviendo) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    fx = e.getX() / Math.max(1, getWidth());
                    fy = e.getY() / Math.max(1, getHeight());
                    moviendo = false;
                    act.getPreferences(Context.MODE_PRIVATE).edit().putFloat("alexX", fx).putFloat("alexY", fy).apply();
                    if (!activo) visible(false);
                    invalidate();
                }
                return true;
            }
            RectF r = new RectF(cerrar);
            r.inset(-8 * dp, -8 * dp);
            if (ver && r.contains(e.getX(), e.getY())) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) apagar();
                return true;
            }
            return false;   // el toque pasa a lo que hay debajo
        }
    }
}
