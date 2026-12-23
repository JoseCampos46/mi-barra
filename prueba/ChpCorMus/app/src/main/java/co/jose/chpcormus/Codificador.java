package co.jose.chpcormus;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Guarda sonido estéreo (44100) en M4A liviano. */
public final class Codificador {
    private Codificador() { }
    public interface Fuente { int llenar(float[] l, float[] r, int max); }   // devuelve cuántas puso (0 = se acabó)
    public interface Avance { void pct(int p); }

    public static void guardar(short[] L, short[] R, int n, File salida, int kbps, Avance av) throws Exception {
        final int[] pos = {0};
        guardar(new Fuente() {
            public int llenar(float[] l, float[] r, int max) {
                int k = Math.min(max, n - pos[0]);
                for (int i = 0; i < k; i++) { l[i] = L[pos[0] + i] / 32768f; r[i] = R[pos[0] + i] / 32768f; }
                pos[0] += k; return k;
            }
        }, n, salida, kbps, av);
    }

    public static void guardar(Fuente f, long total, File salida, int kbps, Avance av) throws Exception {
        MediaFormat fmt = MediaFormat.createAudioFormat("audio/mp4a-latm", 44100, 2);
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, kbps * 1000);
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);
        MediaCodec enc = MediaCodec.createEncoderByType("audio/mp4a-latm");
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        enc.start();
        if (salida.exists()) salida.delete();
        MediaMuxer mux = new MediaMuxer(salida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int pista = -1; boolean enMarcha = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        float[] l = new float[2048], r = new float[2048];
        long hecho = 0; boolean finEntrada = false; int ultimo = -1;
        while (true) {
            if (!finEntrada) {
                int ib = enc.dequeueInputBuffer(5000);
                if (ib >= 0) {
                    ByteBuffer b = enc.getInputBuffer(ib); b.clear(); b.order(ByteOrder.LITTLE_ENDIAN);
                    int cabe = b.capacity() / 4, puestos = 0; boolean acabo = false;
                    while (puestos < cabe) {
                        int k = f.llenar(l, r, Math.min(2048, cabe - puestos));
                        if (k <= 0) { acabo = true; break; }
                        for (int i = 0; i < k; i++) {
                            b.putShort((short) Math.max(-32767, Math.min(32767, l[i] * 32767)));
                            b.putShort((short) Math.max(-32767, Math.min(32767, r[i] * 32767)));
                        }
                        puestos += k; hecho += k;
                    }
                    long pts = (hecho - puestos) * 1000000L / 44100;
                    enc.queueInputBuffer(ib, 0, puestos * 4, pts, acabo ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    if (acabo) finEntrada = true;
                    int pct = total > 0 ? (int) Math.min(100, hecho * 100 / total) : 0;
                    if (av != null && pct != ultimo) { ultimo = pct; av.pct(pct); }
                }
            }
            int ob = enc.dequeueOutputBuffer(info, 5000);
            if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { pista = mux.addTrack(enc.getOutputFormat()); mux.start(); enMarcha = true; }
            else if (ob >= 0) {
                ByteBuffer o = enc.getOutputBuffer(ob);
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                if (info.size > 0 && enMarcha && o != null) { o.position(info.offset); o.limit(info.offset + info.size); mux.writeSampleData(pista, o, info); }
                enc.releaseOutputBuffer(ob, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        }
        try { enc.stop(); } catch (Exception ignored) { }
        enc.release();
        if (enMarcha) mux.stop();
        mux.release();
    }
}
