package co.jose.chpdiscoteca;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** «Medir todo»: oye los discos que faltan. Solo cuando usted lo pide; se puede parar y seguir otro día. */
public class MedirService extends Service {

    static final String PARAR = "co.jose.chpdiscoteca.MEDIR_PARAR";
    public static volatile boolean midiendo;
    public static volatile int hechas, total;
    public static volatile long empezo; public static volatile int llevaba;
    PowerManager.WakeLock despierto;
    final Handler ui = new Handler(Looper.getMainLooper());

    static void empezar(Context c) { Intent i = new Intent(c, MedirService.class); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }

    @Override public IBinder onBind(Intent i) { return null; }

    Notification nota() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("medir", "Midiendo volumen", NotificationManager.IMPORTANCE_LOW));
        @SuppressWarnings("deprecation") Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "medir") : new Notification.Builder(this);
        return n.setSmallIcon(R.drawable.ic_mejorar).setContentTitle("Volumen parejo").setContentText("Midiendo " + hechas + " de " + total).setProgress(Math.max(1, total), hechas, false).setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(null, "Parar", PendingIntent.getService(this, 9, new Intent(this, MedirService.class).setAction(PARAR), PendingIntent.FLAG_IMMUTABLE)).build()).build();
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        try { if (Build.VERSION.SDK_INT >= 29) startForeground(8, nota(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(8, nota()); } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        if (i != null && PARAR.equals(i.getAction())) { acabar(); return START_NOT_STICKY; }
        if (midiendo) return START_NOT_STICKY;
        midiendo = true;
        despierto = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChpDiscoteca:medir");
        despierto.acquire(12 * 3600_000L);
        new Thread(() -> {
            Context c = getApplicationContext();
            if (!Biblioteca.abrir(c)) { ui.post(this::acabar); return; }
            Medidas.abrir(c);
            List<Cancion> l = new ArrayList<>();
            for (Cancion x : Biblioteca.todas) if (Medidas.de(c, x) == null && !Medidas.DANADAS.contains(x.ruta)) l.add(x);
            total = Biblioteca.todas.size(); hechas = llevaba = total - l.size(); empezo = System.currentTimeMillis();
            AtomicInteger va = new AtomicInteger(), faltan = new AtomicInteger(2);
            for (int h = 0; h < 2; h++) new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                int k;
                while (midiendo && (k = va.getAndIncrement()) < l.size()) {
                    Medidas.medir(c, l.get(k), () -> midiendo);
                    if (!midiendo) break;
                    synchronized (MedirService.class) { hechas++; }
                    if (hechas % 5 == 0) try { getSystemService(NotificationManager.class).notify(8, nota()); } catch (Exception ignored) { }
                }
                if (faltan.decrementAndGet() == 0) ui.post(this::acabar);
            }).start();
        }).start();
        return START_NOT_STICKY;
    }
    void acabar() {
        midiendo = false;
        try { if (despierto != null && despierto.isHeld()) despierto.release(); } catch (Exception ignored) { }
        stopForeground(true);
        stopSelf();
    }
    @Override public void onDestroy() { midiendo = false; try { if (despierto != null && despierto.isHeld()) despierto.release(); } catch (Exception ignored) { } super.onDestroy(); }

    /** «falta como 1 hora y 20 minutos» */
    static String falta() {
        int n = hechas - llevaba;
        if (!midiendo || n < 10) return "";
        long s = (System.currentTimeMillis() - empezo) / 1000 * (total - hechas) / n;
        return s < 90 ? "Falta como un minuto" : s < 5400 ? "Faltan como " + (s + 30) / 60 + " minutos" : "Faltan como " + (s + 1800) / 3600 + " horas";
    }
}
