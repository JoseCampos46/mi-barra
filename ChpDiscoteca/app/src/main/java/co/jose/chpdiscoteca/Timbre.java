package co.jose.chpdiscoteca;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Saca un pedazo de la canción a un M4A aparte para usarlo de timbre. La canción no se toca. */
public class Timbre {

    static MediaFormat abrir(Context c, MediaExtractor ex, Cancion x) throws Exception {
        ex.setDataSource(c, Biblioteca.uri(x), null);
        for (int i = 0; i < ex.getTrackCount(); i++) { MediaFormat q = ex.getTrackFormat(i); String m = q.getString(MediaFormat.KEY_MIME); if (m != null && m.startsWith("audio/")) { ex.selectTrack(i); return q; } }
        throw new Exception("La canción no se dejó leer");
    }

    /** Devuelve el timbre ya guardado entre los tonos del celular. En un hilo aparte. */
    public static Uri hacer(Context c, Cancion x, int desde, int dura) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec de = null;
        short[] pcm = null; int n = 0, sr = 44100, ch = 2;
        try {
            MediaFormat f = abrir(c, ex, x);
            sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            de = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            de.configure(f, null, null, 0); de.start();
            ex.seekTo(desde * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            boolean fin = false, flo = false; long quieto = System.currentTimeMillis();
            while (System.currentTimeMillis() - quieto < 5000) {
                if (!fin) { int i = de.dequeueInputBuffer(2000); if (i >= 0) { int k = ex.readSampleData(de.getInputBuffer(i), 0); if (k < 0) { de.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fin = true; } else { de.queueInputBuffer(i, 0, k, ex.getSampleTime(), 0); ex.advance(); } } }
                int o = de.dequeueOutputBuffer(bi, 2000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { MediaFormat g = de.getOutputFormat(); sr = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); flo = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT; }
                else if (o >= 0) {
                    quieto = System.currentTimeMillis();
                    if (pcm == null) pcm = new short[(int) ((long) sr * dura / 1000) * ch];
                    ByteBuffer b = de.getOutputBuffer(o); b.position(bi.offset).limit(bi.offset + bi.size); b.order(ByteOrder.nativeOrder());
                    long salta = Math.max(0, (desde * 1000L - bi.presentationTimeUs) * sr / 1000000) * ch;
                    int hay = bi.size / (flo ? 4 : 2);
                    for (int i = 0; i < hay && n < pcm.length; i++) { short s = flo ? (short) (Math.max(-1, Math.min(1, b.getFloat())) * 32767) : b.getShort(); if (i >= salta) pcm[n++] = s; }
                    boolean ultimo = (bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    de.releaseOutputBuffer(o, false);
                    if (ultimo || n >= pcm.length) break;
                }
            }
        } finally { if (de != null) try { de.release(); } catch (Throwable ignored) { } ex.release(); }
        if (n < sr * ch) throw new Exception("Ese pedazo es muy corto");
        // entra y sale suave, y queda bien duro sin reventarse
        int pico = 1; for (int i = 0; i < n; i++) pico = Math.max(pico, Math.abs((int) pcm[i]));
        float g = Math.min(4, 31000f / pico); int suave = Math.min(n / 4, sr * ch * 4 / 10);
        for (int i = 0; i < n; i++) pcm[i] = (short) (pcm[i] * g * Math.min(1, Math.min(i / (suave * 0.4f), (n - i) / (float) suave)));
        File t = new File(c.getCacheDir(), "timbre.m4a");
        guardar(pcm, n, sr, ch, t);
        String nombre = (x.titulo + (x.artista.isEmpty() ? "" : " - " + x.artista)).replaceAll("[\\\\/:*?\"<>|]", "_");
        if (nombre.length() > 70) nombre = nombre.substring(0, 70);
        copiar(t, new File(Datos.carpeta(c), "Timbres/" + nombre + ".m4a"));
        ContentValues v = new ContentValues();
        v.put(MediaStore.Audio.Media.TITLE, nombre);
        v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
        v.put(MediaStore.Audio.Media.IS_RINGTONE, true); v.put(MediaStore.Audio.Media.IS_MUSIC, false);
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, nombre + ".m4a"); v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Ringtones/ChpDiscoteca");
            Uri u = c.getContentResolver().insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
            try (InputStream in = new FileInputStream(t); OutputStream o = c.getContentResolver().openOutputStream(u)) { byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) o.write(b, 0, k); }
            return u;
        }
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), "ChpDiscoteca/" + nombre + ".m4a");
        copiar(t, d);
        v.put(MediaStore.MediaColumns.DATA, d.getPath());
        c.getContentResolver().delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "_data=?", new String[]{d.getPath()});
        return c.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
    }
    static void copiar(File a, File b) { b.getParentFile().mkdirs(); try (InputStream in = new FileInputStream(a); OutputStream o = new FileOutputStream(b)) { byte[] q = new byte[65536]; int k; while ((k = in.read(q)) > 0) o.write(q, 0, k); } catch (Exception ignored) { } }

    static void guardar(short[] pcm, int n, int sr, int ch, File f) throws Exception {
        MediaFormat g = MediaFormat.createAudioFormat("audio/mp4a-latm", sr, ch);
        g.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        g.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
        g.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec co = MediaCodec.createEncoderByType("audio/mp4a-latm");
        MediaMuxer mu = new MediaMuxer(f.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            co.configure(g, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); co.start();
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            int p = 0, pista = -1; boolean fin = false;
            while (true) {
                if (!fin) {
                    int i = co.dequeueInputBuffer(5000);
                    if (i >= 0) {
                        ByteBuffer b = co.getInputBuffer(i); b.clear(); b.order(ByteOrder.nativeOrder());
                        int k = Math.min(n - p, b.remaining() / 2 / ch * ch);
                        b.asShortBuffer().put(pcm, p, k);
                        long us = (long) (p / ch) * 1000000 / sr;
                        p += k; fin = p >= n;
                        co.queueInputBuffer(i, 0, k * 2, us, fin ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    }
                }
                int o = co.dequeueOutputBuffer(bi, 5000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { pista = mu.addTrack(co.getOutputFormat()); mu.start(); }
                else if (o >= 0) {
                    if (bi.size > 0 && (bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) mu.writeSampleData(pista, co.getOutputBuffer(o), bi);
                    co.releaseOutputBuffer(o, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            mu.stop();
        } finally { try { co.release(); } catch (Throwable ignored) { } try { mu.release(); } catch (Throwable ignored) { } }
    }
}
