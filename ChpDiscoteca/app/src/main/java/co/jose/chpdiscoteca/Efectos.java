package co.jose.chpdiscoteca;

import android.content.Context;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Build;

import org.json.JSONArray;

import java.util.LinkedHashMap;
import java.util.Map;

/** Ecualizador de 10 bandas, «Mejorar» (bajos y agudos) y el empuje de «Volumen parejo». */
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
    float[] mejora;           // bajos y agudos que calculó para la canción que suena
    float empuje;             // decibeles que se le suben a todo para emparejar el volumen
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
        float vol = empuje;
        boolean e = encendido(c) && !sinNada, m = mejorando(c) && mejora != null && !sinNada;
        if (e) { float[] a = manual(c); for (int i = 0; i < g.length; i++) g[i] += a[i]; }
        if (m) { for (int i = 0; i < g.length; i++) g[i] += mejora[i]; }
        try {
            if (dp != null && Build.VERSION.SDK_INT >= 28) {
                for (int i = 0; i < Oido.N; i++) dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, Oido.CORTE[i], g[i]));
                float[] hasta = {200, 3000, 20000};
                for (int i = 0; i < 3; i++)   // compresión muy suave: junta lo bajito con lo fuerte sin aplastar
                    dp.setMbcBandAllChannelsTo(i, new DynamicsProcessing.MbcBand(true, hasta[i], 15, 150, m ? 1.6f : 1f, -22, 8, -90, 1, 0, m ? 1.5f : 0));
                dp.setInputGainAllChannelsTo(vol);
                dp.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true, true, 0, 1, 60, 10, -1.5f, 0));   // evita que se reviente
                dp.setEnabled(e || m || vol != 0);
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
                if (fuerte != null) { fuerte.setTargetGain((int) Math.max(0, vol * 100)); fuerte.setEnabled(vol > 0); }
            }
        } catch (Throwable ignored) { }
    }

    /** Si este celular deja subir el volumen de los discos bajitos. */
    boolean puedeSubir() { return dp != null || fuerte != null; }

    public void soltar() {
        try { if (dp != null) dp.release(); } catch (Throwable ignored) { }
        try { if (eq != null) eq.release(); } catch (Throwable ignored) { }
        try { if (bajos != null) bajos.release(); } catch (Throwable ignored) { }
        try { if (fuerte != null) fuerte.release(); } catch (Throwable ignored) { }
    }
}
