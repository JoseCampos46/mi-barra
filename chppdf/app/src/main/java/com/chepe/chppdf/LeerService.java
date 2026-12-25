package com.chepe.chppdf;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Mantiene viva la lectura con la pantalla apagada. Solo existe mientras está leyendo. */
public class LeerService extends Service {
    private PowerManager.WakeLock luz;
    private static LeerService yo;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        yo = this;
        String a = i == null ? null : i.getAction();
        Lector l = Lector.de(this);
        if ("PAUSA".equals(a)) l.pausar();
        else if ("PARAR".equals(a)) { l.parar(); return START_NOT_STICKY; }
        if (!l.prendido) { stopSelf(); return START_NOT_STICKY; }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(5, nota(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(5, nota());
        } catch (Exception e) { android.util.Log.w("ChpPdf", "servicio", e); }
        if (luz == null) { luz = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chppdf:leer"); luz.acquire(3 * 60 * 60 * 1000L); }
        return START_NOT_STICKY;
    }
    static void pintar(Context c) { if (yo != null && Lector.de(c).prendido) try { ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).notify(5, yo.nota()); } catch (Exception ignored) {} }

    private Notification nota() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) { nm.createNotificationChannel(new NotificationChannel("leer", "Lectura en voz alta", NotificationManager.IMPORTANCE_LOW)); b = new Notification.Builder(this, "leer"); }
        else b = new Notification.Builder(this);
        int fl = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent ir = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl);
        PendingIntent pa = PendingIntent.getService(this, 2, new Intent(this, LeerService.class).setAction("PAUSA"), fl);
        PendingIntent st = PendingIntent.getService(this, 3, new Intent(this, LeerService.class).setAction("PARAR"), fl);
        boolean s = Lector.de(this).sonando;
        return b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(s ? "Leyendo el PDF" : "Lectura en pausa").setContentText("Toque para volver a la hoja").setContentIntent(ir).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, s ? "Pausa" : "Seguir", pa).build())
                .addAction(new Notification.Action.Builder(null, "Parar", st).build()).build();
    }
    @Override public void onDestroy() { if (luz != null && luz.isHeld()) luz.release(); luz = null; yo = null; super.onDestroy(); }
}
