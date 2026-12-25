package co.jose.mibarra.tel;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

import co.jose.mibarra.R;

/**
 * Versión 59: ChpTeléfono hace sonar el timbre él mismo (como el iPhone):
 * timbres llamativos propios, timbre por contacto, formas de vibrar, modo calle
 * (vibración fuerte + timbre al máximo, y baja el timbre al sacarlo del bolsillo).
 * Solo trabaja mientras está entrando una llamada: no gasta batería el resto del tiempo.
 */
final class Timbre {

    static final String[] IDS = {"sistema", "antiguo", "campana", "sirena", "alarma", "moto", "oficina", "marimba", "cancion"};
    static final String[] NOMBRES = {"Timbre del celular", "Teléfono antiguo", "Campana de colegio", "Sirena corta",
            "Alarma de reloj", "Pito de moto", "Timbre de oficina", "Marimba fuerte", "Mi canción (de mis archivos)"};
    static final String[] VIBRAS = {"Martillo", "Corazón", "Sirena", "Continua"};
    static final String[] VIBRAS_DIBUJO = {"— — — — —", "— · — · —", "——— ———", "——————"};

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static MediaPlayer mp;
    private static Vibrator vib;
    private static SensorManager sm;
    private static SensorEventListener oido;
    private static int volumenAntes = -1;
    private static boolean estuvoCerca;
    private static boolean enPrueba;
    private static final Runnable finPrueba = () -> parar(null);

    private Timbre() {}

    // ---------- Qué timbre y qué vibración ----------

    static int raw(String id) {
        switch (id) {
            case "antiguo": return R.raw.timbre_antiguo;
            case "campana": return R.raw.timbre_campana;
            case "sirena": return R.raw.timbre_sirena;
            case "alarma": return R.raw.timbre_alarma;
            case "moto": return R.raw.timbre_moto;
            case "oficina": return R.raw.timbre_oficina;
            case "marimba": return R.raw.timbre_marimba;
            default: return 0;
        }
    }

    static String nombre(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NOMBRES[i];
        return NOMBRES[1];
    }

    static String general(Context c) {
        return Reglas.p(c).getString("timbre", "antiguo");
    }

    private static String clave(String numero) {
        String d = Reglas.digitos(numero);
        if (d.length() > 10) d = d.substring(d.length() - 10);
        return "tc_" + d;
    }

    /** El timbre propio del contacto, o null si usa el general. */
    static String propio(Context c, String numero) {
        if (Reglas.digitos(numero).length() < 7) return null;
        return Reglas.p(c).getString(clave(numero), null);
    }

    static void ponerPropio(Context c, String numero, String id) {
        if (Reglas.digitos(numero).length() < 7) return;
        SharedPreferences.Editor e = Reglas.p(c).edit();
        if (id == null) e.remove(clave(numero)); else e.putString(clave(numero), id);
        e.apply();
    }

    static String paraLlamada(Context c, String numero) {
        String p = propio(c, numero);
        return p != null ? p : general(c);
    }

    static Uri uri(Context c, String id) {
        if ("cancion".equals(id)) {
            String u = Reglas.p(c).getString("cancionUri", "");
            if (!u.isEmpty()) return Uri.parse(u);
            id = "antiguo";
        }
        int r = raw(id);
        if (r != 0) return Uri.parse("android.resource://" + c.getPackageName() + "/" + r);
        Uri s = null;
        try { s = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE); } catch (Exception ignored) {}
        return s != null ? s : Settings.System.DEFAULT_RINGTONE_URI;
    }

    static int vibraElegida(Context c) {
        return Reglas.p(c).getInt("vibra", 0);
    }

    private static long[] tiempos(int i) {
        switch (i) {
            case 1: return new long[]{0, 120, 100, 350, 700};
            case 2: return new long[]{0, 900, 300};
            case 3: return new long[]{0, 2000, 80};
            default: return new long[]{0, 300, 120, 300, 120, 300, 120, 300, 600};
        }
    }

    private static VibrationEffect efecto(Vibrator v, int i, boolean fuerte, boolean repetir) {
        long[] t = tiempos(i);
        if (v.hasAmplitudeControl()) {
            int[] a = new int[t.length];
            for (int k = 0; k < t.length; k++) a[k] = k % 2 == 0 ? 0 : (fuerte ? 255 : 190);
            return VibrationEffect.createWaveform(t, a, repetir ? 0 : -1);
        }
        return VibrationEffect.createWaveform(t, repetir ? 0 : -1);
    }

    private static AudioAttributes atributos() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    // ---------- Sonar cuando entra una llamada ----------

    /** ¿No molestar deja pasar esta llamada? (en modo prioridad solo los favoritos ⭐) */
    private static boolean pasaNoMolestar(Context c, String numero) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            int f = nm.getCurrentInterruptionFilter();
            if (f == NotificationManager.INTERRUPTION_FILTER_NONE || f == NotificationManager.INTERRUPTION_FILTER_ALARMS) return false;
            if (f == NotificationManager.INTERRUPTION_FILTER_PRIORITY) return Reglas.esFavorito(c, numero);
        } catch (Exception ignored) {}
        return true;
    }

    static synchronized void sonar(Context c, String numero) {
        parar(c);
        Context app = c.getApplicationContext();
        if (!pasaNoMolestar(app, numero)) return;
        SharedPreferences sp = Reglas.p(app);
        AudioManager am = app.getSystemService(AudioManager.class);
        int modo = am == null ? AudioManager.RINGER_MODE_NORMAL : am.getRingerMode();
        boolean calle = sp.getBoolean("modoCalle", false);
        // Versión 60: con el celular en Silencio no suena, pero SÍ vibra (como el iPhone)
        boolean enSilencio = modo == AudioManager.RINGER_MODE_SILENT;
        boolean conSonido = modo == AudioManager.RINGER_MODE_NORMAL;
        boolean conVibra = enSilencio || calle || modo == AudioManager.RINGER_MODE_VIBRATE || sp.getBoolean("vibrarAlTimbrar", true);

        if (conVibra) {
            try {
                vib = app.getSystemService(Vibrator.class);
                if (vib != null && vib.hasVibrator()) {
                    // en Silencio Android calla la vibración "de timbre"; se pide como alarma para que sí vibre
                    AudioAttributes aa = enSilencio ? new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build() : atributos();
                    vib.vibrate(efecto(vib, calle ? 0 : vibraElegida(app), calle, true), aa);
                }
            } catch (Exception ignored) {}
        }
        if (!conSonido) return;

        if (calle && am != null) {
            try {
                volumenAntes = am.getStreamVolume(AudioManager.STREAM_RING);
                am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING), 0);
            } catch (Exception e) { volumenAntes = -1; }
            if (sp.getBoolean("bajarAlSacar", true)) vigilarBolsillo(app, am);
        }
        if (!tocar(app, uri(app, paraLlamada(app, numero)))) {
            tocar(app, uri(app, "antiguo"));
        }
    }

    private static boolean tocar(Context app, Uri u) {
        try {
            MediaPlayer m = new MediaPlayer();
            m.setAudioAttributes(atributos());
            m.setDataSource(app, u);
            m.setLooping(true);
            m.prepare();
            m.start();
            mp = m;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Modo calle: mientras está en el bolsillo suena al máximo; al sacarlo, baja el timbre. */
    private static void vigilarBolsillo(Context app, AudioManager am) {
        try {
            sm = app.getSystemService(SensorManager.class);
            Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_PROXIMITY);
            if (s == null) return;
            final float lejos = s.getMaximumRange();
            estuvoCerca = false;
            oido = new SensorEventListener() {
                @Override
                public void onSensorChanged(SensorEvent e) {
                    boolean cerca = e.values[0] < lejos && e.values[0] < 5f;
                    if (cerca) estuvoCerca = true;
                    else if (estuvoCerca) {
                        try {
                            int max = am.getStreamMaxVolume(AudioManager.STREAM_RING);
                            am.setStreamVolume(AudioManager.STREAM_RING, Math.max(1, max * 4 / 10), 0);
                        } catch (Exception ignored) {}
                    }
                }

                @Override
                public void onAccuracyChanged(Sensor sensor, int i) {}
            };
            sm.registerListener(oido, s, SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Exception ignored) {}
    }

    /** Para solo la prueba de Ajustes (nunca un timbre de llamada de verdad). */
    static synchronized void pararPrueba(Context c) {
        if (enPrueba) parar(c);
    }

    static synchronized void parar(Context c) {
        enPrueba = false;
        h.removeCallbacks(finPrueba);
        MediaPlayer m = mp;
        mp = null;
        if (m != null) {
            try { m.stop(); } catch (Exception ignored) {}
            try { m.release(); } catch (Exception ignored) {}
        }
        if (vib != null) {
            try { vib.cancel(); } catch (Exception ignored) {}
            vib = null;
        }
        if (sm != null && oido != null) {
            try { sm.unregisterListener(oido); } catch (Exception ignored) {}
        }
        sm = null;
        oido = null;
        if (volumenAntes >= 0 && c != null) {
            try {
                AudioManager am = c.getApplicationContext().getSystemService(AudioManager.class);
                am.setStreamVolume(AudioManager.STREAM_RING, volumenAntes, 0);
            } catch (Exception ignored) {}
        }
        volumenAntes = -1;
    }

    // ---------- Probar en Ajustes ----------

    /** Suena 5 segundos para escogerlo (por el volumen de música, para oírlo aunque esté en silencio). */
    static synchronized void probar(Context c, String id) {
        parar(c);
        Context app = c.getApplicationContext();
        try {
            MediaPlayer m = new MediaPlayer();
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            m.setDataSource(app, uri(app, id));
            m.setLooping(true);
            m.prepare();
            m.start();
            mp = m;
            enPrueba = true;
            h.postDelayed(finPrueba, 5000);
        } catch (Exception ignored) {}
    }

    static synchronized void probarVibra(Context c, int i, boolean fuerte) {
        parar(c);
        try {
            vib = c.getApplicationContext().getSystemService(Vibrator.class);
            if (vib != null) vib.vibrate(efecto(vib, i, fuerte, false));
            enPrueba = true;
        } catch (Exception ignored) {}
    }
}
