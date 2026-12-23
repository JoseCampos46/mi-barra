package co.jose.chpcormus;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** Lee una canción del celular (MP3, M4A, WAV, OGG…) y la deja en estéreo a 44100. */
public final class Lector {
    private Lector() { }

    public static Cancion leer(Context ctx, String ruta, Uri uri, Cancion.Progreso pr) throws Exception {
        Cancion c = new Cancion();
        c.ruta = ruta != null ? ruta : (uri != null ? uri.toString() : "");
        String n = ruta != null ? new File(ruta).getName() : "Canción";
        int punto = n.lastIndexOf('.');
        c.nombre = punto > 0 ? n.substring(0, punto) : n;
        short[][] st = decodificar(ctx, ruta, uri, pr, 600);
        c.L = st[0]; c.R = st[1]; c.n = st[0].length;
        c.hacerPicos();
        return c;
    }

    /** Lee solo el sonido (para la cuña de su voz), en estéreo flotante. */
    public static float[][] leerCorto(Context ctx, String ruta, Uri uri) throws Exception {
        short[][] st = decodificar(ctx, ruta, uri, null, 30);
        int n = st[0].length; float[][] o = new float[2][n];
        float mx = 1;
        for (int i = 0; i < n; i++) { mx = Math.max(mx, Math.max(Math.abs(st[0][i]), Math.abs(st[1][i]))); }
        float g = 0.9f / (mx / 32768f);
        for (int i = 0; i < n; i++) { o[0][i] = st[0][i] / 32768f * g; o[1][i] = st[1][i] / 32768f * g; }
        return o;
    }

    static short[][] decodificar(Context ctx, String ruta, Uri uri, Cancion.Progreso pr, int maxSeg) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        if (ruta != null) ex.setDataSource(ruta); else ex.setDataSource(ctx, uri, null);
        int pista = -1; MediaFormat f = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat ff = ex.getTrackFormat(i);
            String mime = ff.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { pista = i; f = ff; break; }
        }
        if (pista < 0) { ex.release(); throw new Exception("El archivo no tiene sonido"); }
        ex.selectTrack(pista);
        int sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        long durUs = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
        MediaCodec dec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
        dec.configure(f, null, null, 0);
        dec.start();
        boolean flotante = false;
        int cap = durUs > 0 ? (int) Math.min((long) sr * (maxSeg + 10), durUs * sr / 1000000L + sr) : sr * 60;
        short[] l = new short[Math.max(sr, cap)], r = new short[Math.max(sr, cap)]; int m = 0;
        long maxMuestras = (long) sr * maxSeg;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean finEntrada = false, finSalida = false;
        int ultimoPct = -1;
        while (!finSalida) {
            if (!finEntrada) {
                int ib = dec.dequeueInputBuffer(10000);
                if (ib >= 0) {
                    ByteBuffer b = dec.getInputBuffer(ib);
                    int k = b == null ? -1 : ex.readSampleData(b, 0);
                    if (k < 0 || m >= maxMuestras) { dec.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntrada = true; }
                    else { dec.queueInputBuffer(ib, 0, k, ex.getSampleTime(), 0); ex.advance(); }
                }
            }
            int ob = dec.dequeueOutputBuffer(info, 10000);
            if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat of = dec.getOutputFormat();
                if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                if (of.containsKey("pcm-encoding")) flotante = of.getInteger("pcm-encoding") == 4;
            } else if (ob >= 0) {
                ByteBuffer b = dec.getOutputBuffer(ob);
                if (b != null && info.size > 0) {
                    b.position(info.offset); b.limit(info.offset + info.size); b.order(ByteOrder.LITTLE_ENDIAN);
                    int canales = Math.max(1, ch);
                    if (flotante) {
                        FloatBuffer fb = b.asFloatBuffer(); int tot = fb.remaining() / canales;
                        if (m + tot > l.length) { l = crecer(l, m + tot); r = crecer(r, m + tot); }
                        for (int i = 0; i < tot; i++) {
                            float a = fb.get(), c = canales > 1 ? fb.get() : a;
                            for (int q = 2; q < canales; q++) fb.get();
                            l[m] = (short) Math.max(-32767, Math.min(32767, a * 32767)); r[m] = (short) Math.max(-32767, Math.min(32767, c * 32767)); m++;
                        }
                    } else {
                        ShortBuffer sb = b.asShortBuffer(); int tot = sb.remaining() / canales;
                        if (m + tot > l.length) { l = crecer(l, m + tot); r = crecer(r, m + tot); }
                        for (int i = 0; i < tot; i++) {
                            short a = sb.get(), c = canales > 1 ? sb.get() : a;
                            for (int q = 2; q < canales; q++) sb.get();
                            l[m] = a; r[m] = c; m++;
                        }
                    }
                }
                dec.releaseOutputBuffer(ob, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) finSalida = true;
                if (pr != null && durUs > 0) {
                    int pct = (int) Math.min(100, info.presentationTimeUs * 100 / durUs);
                    if (pct != ultimoPct && pct % 5 == 0) { ultimoPct = pct; pr.avance("Leyendo la canción…", pct); }
                }
            }
        }
        try { dec.stop(); } catch (Exception ignored) { }
        dec.release(); ex.release();
        if (m == 0) throw new Exception("No se pudo leer el sonido de la canción");
        if (sr == Cancion.SR) {
            short[] ol = new short[m], or = new short[m];
            System.arraycopy(l, 0, ol, 0, m); System.arraycopy(r, 0, or, 0, m);
            return new short[][]{ol, or};
        }
        int nn = (int) ((long) m * Cancion.SR / sr);
        short[] ol = new short[nn], or = new short[nn];
        double paso = sr / (double) Cancion.SR;
        for (int i = 0; i < nn; i++) {
            double x = i * paso; int j = (int) x; double fr = x - j;
            int j2 = Math.min(m - 1, j + 1); j = Math.min(m - 1, j);
            ol[i] = (short) (l[j] + (l[j2] - l[j]) * fr);
            or[i] = (short) (r[j] + (r[j2] - r[j]) * fr);
        }
        return new short[][]{ol, or};
    }

    static short[] crecer(short[] a, int min) {
        int n = Math.max(min, a.length + a.length / 2);
        short[] b = new short[n]; System.arraycopy(a, 0, b, 0, a.length); return b;
    }
}
