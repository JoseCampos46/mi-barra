package co.jose.chpdiscoteca;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;

/** Ecualizador de 10 bandas y «Mejorar»: la app oye cada canción y la empareja sola. */
public class Efectos {

    public static final Map<String, float[]> SONIDOS = new LinkedHashMap<>();
    static {
        //                                      31    62   125   250   500    1k    2k    4k    8k   16k
        SONIDOS.put("Normal", new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        SONIDOS.put("Tropical", new float[]{2, 4, 3, 0, -1, 0, 2, 3, 3, 2});
        SONIDOS.put("Rock", new float[]{3, 4, 2, 0, -1, 0, 2, 3, 3, 2});
        SONIDOS.put("Balada", new float[]{0, 1, 2, 1, 0, 1, 2, 2, 1, 1});
        SONIDOS.put("Voz clara", new float[]{-4, -3, -1, 0, 1, 3, 4, 3, 1, 0});
        SONIDOS.put("Más bajos", new float[]{5, 6, 4, 2, 0, 0, 0, 0, 0, 0});
        SONIDOS.put("Carro", new float[]{2, 4, 2, -1, -1, 0, 2, 3, 3, 3});
        SONIDOS.put("Parlante pequeño", new float[]{-6, -2, 4, 3, 1, 0, 1, 2, 2, 1});
        SONIDOS.put("De noche", new float[]{-4, -3, 0, 1, 2, 2, 1, 0, -1, -2});
    }

    final Context c;
    DynamicsProcessing dp;
    Equalizer eq;
    BassBoost bajos;
    LoudnessEnhancer fuerte;
    Oido.Mejora mejora;       // la de la canción que suena
    boolean sinNada;          // mientras deja oprimido «Oír sin mejora»
    public String motor = "ninguno";

    public Efectos(Context c, int sesion) {
        this.c = c;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2, true, Oido.N, true, 3, false, 0, true).setPreferredFrameDuration(10f).build();
                dp = new DynamicsProcessing(0, sesion, cfg);
                motor = "10 bandas";
            } catch (Throwable e) { dp = null; }
        }
        if (dp == null) {
            try { eq = new Equalizer(0, sesion); motor = eq.getNumberOfBands() + " bandas"; } catch (Throwable e) { eq = null; }
            try { bajos = new BassBoost(0, sesion); } catch (Throwable e) { bajos = null; }
            try { fuerte = new LoudnessEnhancer(sesion); } catch (Throwable e) { fuerte = null; }
        }
        aplicar();
    }

    public static boolean encendido(Context c) { return Datos.si(c, "eq", false); }
    public static boolean mejorando(Context c) { return Datos.si(c, "mejorar", true); }
    public static float[] manual(Context c) { try { return Datos.numeros(new JSONArray(Datos.leer(c, "bandas")), Oido.N); } catch (Exception e) { return new float[Oido.N]; } }

    /** Suma lo que puso usted en el ecualizador y lo que calculó la mejora. */
    public void aplicar() {
        float[] g = new float[Oido.N];
        float vol = 0;
        boolean e = encendido(c) && !sinNada, m = mejorando(c) && mejora != null && !sinNada;
        if (e) { float[] a = manual(c); for (int i = 0; i < g.length; i++) g[i] += a[i]; }
        if (m) { for (int i = 0; i < g.length; i++) g[i] += mejora.bandas[i]; vol = mejora.volumen; }
        try {
            if (dp != null && Build.VERSION.SDK_INT >= 28) {
                for (int i = 0; i < Oido.N; i++) dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, Oido.CORTE[i], g[i]));
                float[] hasta = {200, 3000, 20000};
                for (int i = 0; i < 3; i++)   // compresión muy suave: junta lo bajito con lo fuerte sin aplastar
                    dp.setMbcBandAllChannelsTo(i, new DynamicsProcessing.MbcBand(true, hasta[i], 15, 150, m ? 1.6f : 1f, -22, 8, -90, 1, 0, m ? 1.5f : 0));
                dp.setInputGainAllChannelsTo(vol);
                dp.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true, true, 0, 1, 60, 10, -1.5f, 0));   // evita que se reviente
                dp.setEnabled(e || m);
            } else {
                if (eq != null) {
                    short lo = eq.getBandLevelRange()[0], hi = eq.getBandLevelRange()[1];
                    for (short b = 0; b < eq.getNumberOfBands(); b++) {
                        double f = eq.getCenterFreq(b) / 1000.0;
                        int k = 0;
                        while (k < Oido.N - 1 && f > Oido.CORTE[k]) k++;
                        eq.setBandLevel(b, (short) Math.max(lo, Math.min(hi, g[k] * 100)));
                    }
                    eq.setEnabled(e || m);
                }
                if (bajos != null && bajos.getStrengthSupported()) { bajos.setStrength((short) Math.max(0, Math.min(500, g[1] * 60))); bajos.setEnabled((e || m) && g[1] > 0); }
                if (fuerte != null) { fuerte.setTargetGain((int) Math.max(0, vol * 100)); fuerte.setEnabled(m); }
            }
        } catch (Throwable ignored) { }
    }

    public void soltar() {
        try { if (dp != null) dp.release(); } catch (Throwable ignored) { }
        try { if (eq != null) eq.release(); } catch (Throwable ignored) { }
        try { if (bajos != null) bajos.release(); } catch (Throwable ignored) { }
        try { if (fuerte != null) fuerte.release(); } catch (Throwable ignored) { }
    }

    // ------------------------------------------------ oír la canción por dentro

    static JSONObject sabidas;

    public static synchronized Oido.Mejora guardada(Context c, Cancion x) {
        if (sabidas == null) sabidas = Datos.json(c, "mejoras.json");
        JSONObject j = sabidas.optJSONObject(x.ruta);
        if (j == null) return null;
        Oido.Mejora m = new Oido.Mejora();
        m.bandas = Datos.numeros(j.optJSONArray("b"), Oido.N);
        m.volumen = (float) j.optDouble("v", 0);
        return m;
    }

    /** Oye tres pedazos de la canción y calcula la mejora. En un hilo aparte; queda guardada para siempre. */
    public static Oido.Mejora analizar(Context c, Cancion x) {
        Oido.Mejora m = guardada(c, x);
        if (m != null) return m;
        try {
            int[] hz = new int[1];
            float[] s = pedazos(c, x, 3, 8, hz);
            m = Oido.calcular(s, hz[0]);
            synchronized (Efectos.class) {
                sabidas.put(x.ruta, new JSONObject().put("b", Datos.numeros(m.bandas)).put("v", (double) m.volumen));
                Datos.json(c, "mejoras.json", sabidas);
            }
            return m;
        } catch (Throwable e) { return null; }
    }

    static float[] pedazos(Context c, Cancion x, int cuantos, int segundos, int[] hz) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec cod = null;
        try {
            ex.setDataSource(c, Biblioteca.uri(x), null);
            MediaFormat f = null;
            for (int i = 0; i < ex.getTrackCount(); i++) { MediaFormat q = ex.getTrackFormat(i); if (q.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { f = q; ex.selectTrack(i); break; } }
            if (f == null) throw new Exception("sin audio");
            int sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean flotante = false;
            cod = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            cod.configure(f, null, null, 0);
            cod.start();
            float[] out = new float[sr * segundos * cuantos + 16];
            int n = 0;
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            for (int p = 0; p < cuantos; p++) {
                ex.seekTo(x.duracion * 1000 * (p + 1) / (cuantos + 1), MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                if (p > 0) cod.flush();
                int meta = Math.min(out.length, sr * segundos * (p + 1));
                boolean fin = false;
                long limite = System.currentTimeMillis() + 15000;
                while (n < meta && System.currentTimeMillis() < limite) {
                    if (!fin) {
                        int i = cod.dequeueInputBuffer(5000);
                        if (i >= 0) {
                            ByteBuffer b = cod.getInputBuffer(i);
                            int k = ex.readSampleData(b, 0);
                            if (k < 0) { cod.queueInputBuffer(i, 0, 0, 0, 0); fin = true; limite = Math.min(limite, System.currentTimeMillis() + 500); }
                            else { cod.queueInputBuffer(i, 0, k, ex.getSampleTime(), 0); ex.advance(); }
                        }
                    }
                    int o = cod.dequeueOutputBuffer(bi, 5000);
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat g = cod.getOutputFormat();
                        ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        sr = g.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        flotante = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT;
                    } else if (o >= 0) {
                        ByteBuffer b = cod.getOutputBuffer(o);
                        b.position(bi.offset).limit(bi.offset + bi.size);
                        b.order(ByteOrder.nativeOrder());
                        while (n < meta && b.remaining() >= ch * (flotante ? 4 : 2)) {
                            float v = 0;
                            for (int q = 0; q < ch; q++) v += flotante ? b.getFloat() : b.getShort() / 32768f;
                            out[n++] = v / ch;
                        }
                        cod.releaseOutputBuffer(o, false);
                    }
                }
            }
            hz[0] = sr;
            if (n < sr) throw new Exception("muy poco audio");
            return java.util.Arrays.copyOf(out, n);
        } finally {
            if (cod != null) try { cod.release(); } catch (Throwable ignored) { }
            ex.release();
        }
    }
}
