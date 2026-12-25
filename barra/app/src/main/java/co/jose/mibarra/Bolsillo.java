package co.jose.mibarra;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.view.WindowManager;

/** Versión 87: los relojes no se quedan encendidos en el bolsillo.
 *  Sin cargador: la pantalla se apaga con el tiempo normal del celular, y apenas algo tapa el sensor de arriba
 *  (bolsillo, boca abajo) se apaga de una. Con cargador (mesa de noche) queda prendida como siempre. */
final class Bolsillo {
    private PowerManager.WakeLock tapa;

    static boolean cargando(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    /** siempre = la pantalla debe seguir prendida aunque no esté cargando (ej. un temporizador contando). */
    void poner(Activity a, boolean siempre) {
        boolean carga = cargando(a);
        if (carga || siempre) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (carga) { quitar(); return; }
        try {
            PowerManager pm = a.getSystemService(PowerManager.class);
            if (tapa == null && pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                tapa = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "chp:bolsillo");
                tapa.setReferenceCounted(false);
            }
            if (tapa != null && !tapa.isHeld()) tapa.acquire(6 * 3600 * 1000L);
        } catch (Exception ignored) {}
    }

    void quitar() { try { if (tapa != null && tapa.isHeld()) tapa.release(); } catch (Exception ignored) {} }
}
