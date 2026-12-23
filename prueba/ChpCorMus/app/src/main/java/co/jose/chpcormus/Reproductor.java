package co.jose.chpcormus;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;

/** Suena lo que se está editando. Solo trabaja mientras suena (no gasta batería). */
public class Reproductor {
    public interface Fin { void termino(); }
    volatile boolean vivo; Thread hilo; public volatile int pos; volatile int hasta;

    public boolean sonando() { return vivo; }

    public synchronized void tocar(Sonido s, int desde, int hastaM, Fin fin) {
        parar();
        pos = Math.max(0, Math.min(s.n, desde)); hasta = Math.min(s.n, hastaM);
        int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack at = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min, 8192)).setTransferMode(AudioTrack.MODE_STREAM).build();
        at.play(); vivo = true;
        hilo = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            short[] o = new short[2048];
            while (vivo && pos < hasta) {
                short[] L = s.L, R = s.R; int k = Math.min(1024, hasta - pos);
                for (int i = 0; i < k; i++) { o[2 * i] = L[pos + i]; o[2 * i + 1] = R[pos + i]; }
                at.write(o, 0, k * 2);
                pos += k;
            }
            boolean natural = vivo;
            vivo = false;
            try { at.stop(); } catch (Exception ignored) { }
            at.release();
            if (natural && fin != null) fin.termino();
        }, "Sonando");
        hilo.start();
    }

    public void parar() {
        vivo = false;
        Thread h = hilo; if (h != null) { try { h.join(300); } catch (InterruptedException ignored) { } }
        hilo = null;
    }
}
