package co.jose.chpdiscoteca;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Oye cada disco una sola vez, entero, y guarda qué tan duro suena, sus bajos y agudos, y su golpe. No toca el archivo. */
public class Medidas {

    public static class Una { public float lufs, pico; public float[] bandas = new float[Oido.N]; public float[] golpe; }

    static final Map<String, Una> TODAS = new ConcurrentHashMap<>();
    static final Map<String, float[]> GOLPES = new ConcurrentHashMap<>();
    static final Set<String> EN_ESO = Collections.synchronizedSet(new HashSet<>()), DANADAS = Collections.synchronizedSet(new HashSet<>());
    static volatile boolean leidas;

    static File archivo(Context c) { return new File(c.getFilesDir(), "medidas.txt"); }

    static void abrir(Context c) { if (!leidas) leer(c); }
    private static synchronized void leer(Context c) {
        if (leidas) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(archivo(c)), "UTF-8"), 65536)) {
            String s;
            while ((s = r.readLine()) != null) try {
                String[] p = s.split("\t");
                Una u = new Una();
                u.lufs = Float.parseFloat(p[1]); u.pico = Float.parseFloat(p[2]);
                u.bandas = numeros(p[3], Oido.N);
                if (p.length > 4 && !p[4].isEmpty()) u.golpe = numeros(p[4], Golpe.N);
                poner(p[0], u);
            } catch (Exception ignored) { }
        } catch (Exception ignored) { }
        leidas = true;
    }
    static void poner(String ruta, Una u) { TODAS.put(ruta, u); if (u.golpe != null) GOLPES.put(ruta, u.golpe); }
    static float[] numeros(String s, int n) { String[] p = s.split(","); float[] r = new float[n]; for (int i = 0; i < n && i < p.length; i++) r[i] = Float.parseFloat(p[i]); return r; }
    static String linea(float[] a) { StringBuilder b = new StringBuilder(); for (float x : a) { if (b.length() > 0) b.append(','); b.append(x); } return b.toString(); }
    static synchronized void anotar(Context c, String ruta, Una u) {
        poner(ruta, u);
        String s = ruta.replace('\t', ' ').replace('\n', ' ') + "\t" + u.lufs + "\t" + u.pico + "\t" + linea(u.bandas) + "\t" + (u.golpe == null ? "" : linea(u.golpe)) + "\n";
        try (FileOutputStream o = new FileOutputStream(archivo(c), true)) { o.write(s.getBytes("UTF-8")); } catch (Exception ignored) { }
    }

    public static Una de(Context c, Cancion x) { abrir(c); return x == null ? null : TODAS.get(x.ruta); }

    public interface Seguir { boolean si(); }

    /** Mide el disco si no está medido. En un hilo aparte. */
    public static Una medir(Context c, Cancion x, Seguir seguir) {
        Una u = de(c, x);
        if (u != null) return u;
        if (DANADAS.contains(x.ruta)) return null;
        if (!EN_ESO.add(x.ruta)) {      // otro hilo ya la está oyendo
            for (int i = 0; i < 600 && EN_ESO.contains(x.ruta) && seguir.si(); i++) try { Thread.sleep(100); } catch (InterruptedException e) { return null; }
            return de(c, x);
        }
        try {
            u = oir(c, x, seguir);
            if (u != null) anotar(c, x.ruta, u);
            return u;
        } catch (Throwable e) { DANADAS.add(x.ruta); return null; }
        finally { EN_ESO.remove(x.ruta); }
    }

    static Una oir(Context c, Cancion x, Seguir seguir) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec cod = null;
        try {
            ex.setDataSource(c, Biblioteca.uri(x), null);
            MediaFormat f = null;
            for (int i = 0; i < ex.getTrackCount(); i++) { MediaFormat q = ex.getTrackFormat(i); String mi = q.getString(MediaFormat.KEY_MIME); if (mi != null && mi.startsWith("audio/")) { f = q; ex.selectTrack(i); break; } }
            if (f == null) throw new Exception("sin audio");
            int sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean flotante = false;
            cod = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            cod.configure(f, null, null, 0);
            cod.start();
            long dur = Math.max(1000, x.duracion);
            // las mezclas largas no se oyen completas: doce pedazos de 30 segundos
            boolean larga = dur > 12 * 60000L;
            int tramos = larga ? 12 : 1;
            Sonoridad so = null;
            float[] trozos = null, medio = null;
            int nt = 0, nm = 0;
            long leido = 0;            // cuadros en este tramo
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            short[] sh = new short[8192]; float[] fl = new float[8192];
            for (int t = 0; t < tramos; t++) {
                if (larga) { ex.seekTo(dur * 1000 * (t * 2 + 1) / (tramos * 2), MediaExtractor.SEEK_TO_CLOSEST_SYNC); if (t > 0) cod.flush(); }
                leido = 0;
                boolean fin = false, acabo = false;
                long quieto = System.currentTimeMillis();
                while (!acabo) {
                    if (!seguir.si()) return null;
                    if (!fin) {
                        int i = cod.dequeueInputBuffer(2000);
                        if (i >= 0) {
                            ByteBuffer b = cod.getInputBuffer(i);
                            int k = ex.readSampleData(b, 0);
                            if (k < 0) { cod.queueInputBuffer(i, 0, 0, 0, larga ? 0 : MediaCodec.BUFFER_FLAG_END_OF_STREAM); fin = true; }
                            else { cod.queueInputBuffer(i, 0, k, ex.getSampleTime(), 0); ex.advance(); }
                        }
                    }
                    int o = cod.dequeueOutputBuffer(bi, 2000);
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat g = cod.getOutputFormat();
                        ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); sr = g.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        flotante = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT;
                    } else if (o >= 0) {
                        quieto = System.currentTimeMillis();
                        ByteBuffer b = cod.getOutputBuffer(o);
                        b.position(bi.offset).limit(bi.offset + bi.size);
                        b.order(ByteOrder.nativeOrder());
                        int n = bi.size / (flotante ? 4 : 2);
                        if (fl.length < n) { fl = new float[n]; sh = new short[n]; }
                        if (flotante) b.asFloatBuffer().get(fl, 0, n); else { b.asShortBuffer().get(sh, 0, n); for (int i = 0; i < n; i++) fl[i] = sh[i] / 32768f; }
                        cod.releaseOutputBuffer(o, false);
                        if (so == null) { so = new Sonoridad(sr); trozos = new float[sr * 24]; medio = new float[sr * 42]; }
                        long total = larga ? 0 : dur * sr / 1000;
                        for (int i = 0; i + ch <= n; i += ch) {
                            float l = fl[i], r = ch > 1 ? fl[i + 1] : l;
                            so.oir(l, r);
                            float m = (l + r) / 2;
                            if (larga) { if (leido < sr * 2L && nt < trozos.length) trozos[nt++] = m; if (t == 5 && nm < medio.length) medio[nm++] = m; }
                            else {
                                for (int q = 1; q <= 3; q++) if (leido >= total * q / 4 && leido < total * q / 4 + sr * 8L && nt < trozos.length) { trozos[nt++] = m; break; }
                                if (leido >= total * 35 / 100 && nm < medio.length) medio[nm++] = m;
                            }
                            leido++;
                        }
                        if (larga && leido > sr * (t == 5 ? 41L : 30L)) acabo = true;
                        if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) acabo = true;
                    } else if (System.currentTimeMillis() - quieto > (fin ? 700 : 8000)) acabo = true;
                }
            }
            if (so == null) throw new Exception("sin sonido");
            Una u = new Una();
            double lu = so.lufs();
            if (Double.isNaN(lu)) throw new Exception("silencio");
            u.lufs = Math.round(lu * 10) / 10f; u.pico = Math.round(so.pico * 1000) / 1000f;
            if (nt > sr * 3) u.bandas = Oido.calcular(java.util.Arrays.copyOf(trozos, nt), sr).bandas;
            if (nm > sr * 20) u.golpe = Golpe.medir(java.util.Arrays.copyOf(medio, nm), sr);
            return u;
        } finally {
            if (cod != null) try { cod.release(); } catch (Throwable ignored) { }
            ex.release();
        }
    }

    // ------------------------------------------------ volumen parejo

    public static boolean parejo(Context c) { return Datos.si(c, "parejo", true); }
    static final float[] METAS = {-18, -14, -11};     // suave, normal, duro

    /** Cuántos decibeles subirle o bajarle a este disco. Si no está medido, arranca un poco más suave. */
    public static float ganancia(Context c, Cancion x) {
        if (!parejo(c)) return 0;
        Una u = de(c, x);
        float meta = METAS[Math.max(0, Math.min(2, Datos.num(c, "duro", 1)))];
        if (u == null) return meta + 9;      // como si fuera de los más duros, para que no le brinque
        return Math.max(-16, Math.min(12, meta - u.lufs));
    }
    public static int cuantas(Context c, List<Cancion> l) { abrir(c); int n = 0; for (Cancion x : l) if (TODAS.containsKey(x.ruta) || DANADAS.contains(x.ruta)) n++; return n; }
    static String decir(float g) { return Math.abs(g) < 0.5f ? "ya venía parejo" : String.format(Locale.US, g > 0 ? "le sube %.0f" : "le baja %.0f", Math.abs(g)); }
}
