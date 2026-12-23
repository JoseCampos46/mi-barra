package co.jose.chpcormus;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;

import java.io.File;

/** Suena las seis partes juntas. Callar, dejar sola o cambiar el volumen se oye de inmediato. */
final class Mezclador {
    interface Fin { void termino(Throwable error); }
    /** Volumen de cada parte (0 a 1.5), si está callada y cuál está sola. */
    final float[] volumen = {1, 1, 1, 1, 1, 1}; final boolean[] callada = new boolean[6], sola = new boolean[6];
    volatile boolean vivo; volatile long cuadro; Thread hilo;

    float ganancia(int k) {
        boolean hay = false; for (boolean s : sola) hay |= s;
        return hay ? (sola[k] ? volumen[k] : 0) : callada[k] ? 0 : volumen[k];
    }

    static PistaViva[] abrir(File[] f, long desde) throws Exception {
        PistaViva[] p = new PistaViva[f.length];
        try { for (int k = 0; k < f.length; k++) if (f[k] != null && f[k].exists()) p[k] = new PistaViva(f[k], desde); return p; }
        catch (Exception e) { cerrar(p); throw e; }
    }
    static void cerrar(PistaViva[] p) { for (PistaViva x : p) if (x != null) x.cerrar(); }

    /** Llena un pedacito de la mezcla. ant = volumen que traía cada parte (para que no suene «clic»). */
    int mezclar(PistaViva[] p, float[] o, int k, float[] ant) {
        java.util.Arrays.fill(o, 0, 2 * k, 0f); int mx = 0;
        for (int q = 0; q < p.length; q++) if (p[q] != null) { float g = ganancia(q); mx = Math.max(mx, p[q].sumar(o, k, ant[q], g)); ant[q] = g; }
        return mx;
    }

    synchronized void tocar(File[] f, long desde, Fin fin) {
        parar(); vivo = true; cuadro = desde;
        hilo = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            PistaViva[] p = null; AudioTrack at = null; Throwable err = null; boolean natural = false;
            try {
                p = abrir(f, desde);
                int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                at = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(Math.max(min, 32768)).setTransferMode(AudioTrack.MODE_STREAM).build();
                float[] o = new float[2048], ant = new float[6]; short[] s = new short[2048];
                at.play(); long puestos = 0;
                while (vivo) {
                    int k = mezclar(p, o, 1024, ant); if (k == 0) { natural = true; break; }
                    for (int i = 0; i < 2 * k; i++) s[i] = (short) Math.max(-32767, Math.min(32767, o[i]));
                    at.write(s, 0, 2 * k); puestos += k;
                    cuadro = desde + Math.max(0, Math.min(puestos, at.getPlaybackHeadPosition() & 0xffffffffL));
                }
                if (natural) at.stop(); else { at.pause(); at.flush(); }
            } catch (Throwable e) { err = e; }
            if (at != null) at.release(); if (p != null) cerrar(p);
            boolean avisar = vivo; vivo = false;
            if (avisar && fin != null) fin.termino(err);
        }, "SeisPartes");
        hilo.start();
    }

    void parar() {
        vivo = false; Thread h = hilo;
        if (h != null && h != Thread.currentThread()) try { h.join(800); } catch (InterruptedException ignored) { }
        hilo = null;
    }
}
