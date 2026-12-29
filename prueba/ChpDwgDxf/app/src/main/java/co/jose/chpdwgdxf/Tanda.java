package co.jose.chpdwgdxf;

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

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** La conversión de muchos planos: sigue aunque se minimice la app y se apaga sola al terminar. */
public class Tanda extends Service {
    static List<File> cola = new ArrayList<>();
    static final List<Motor.Hecho> listos = new ArrayList<>();
    static final List<File> deListo = new ArrayList<>();
    static final List<String[]> revisar = new ArrayList<>();   // {nombre, motivo, dxf o "", dwg}
    static volatile int van, total, saltados, modo = Motor.DECIDE;
    static volatile String actual = "";
    static volatile boolean corriendo, parar;
    static Runnable avisar;   // la pantalla que está mirando
    private static final Handler ui = new Handler(Looper.getMainLooper());

    static void empezar(Context c, List<File> l, int yaListos, int como) {
        if (corriendo) return; modo = como; cola = new ArrayList<>(l); listos.clear(); deListo.clear(); revisar.clear(); van = 0; total = l.size(); saltados = yaListos; parar = false; corriendo = true; actual = "";
        c.startForegroundService(new Intent(c, Tanda.class));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel("tanda", "Conversión", NotificationManager.IMPORTANCE_LOW));
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, nota(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, nota());
        if (!corriendo) { stopSelf(); return START_NOT_STICKY; }
        new Thread(() -> {
            try { trabajar(nm); } finally { Motor.guardarMemoria(this); corriendo = false; actual = ""; mostrar(); stopForeground(true); stopSelf(); }
        }, "tanda").start();
        return START_NOT_STICKY;
    }

    private void trabajar(NotificationManager nm) {
        for (File d : cola) {
            if (parar) return; actual = d.getName(); mostrar(); nm.notify(1, nota());
            try {
                Motor.Hecho h = Motor.convertir(this, d, Archivos.destino(this, d.getParentFile()), modo); Motor.anotar(this, d, h.modo);
                listos.add(h); deListo.add(d); if (!h.avisos.isEmpty()) revisar.add(new String[]{d.getName(), String.join("\n", h.avisos), h.dxf.getPath(), d.getPath()});
            } catch (Throwable e) { String m = e instanceof java.io.IOException && e.getMessage() != null ? e.getMessage() : "falló: " + e; revisar.add(new String[]{d.getName(), m, "", d.getPath()}); }
            van++; if (van % 20 == 0) Motor.guardarMemoria(this);
        }
    }

    private static void mostrar() { ui.post(() -> { if (avisar != null) avisar.run(); }); }

    private Notification nota() {
        return new Notification.Builder(this, "tanda").setSmallIcon(R.drawable.ic_nota).setContentTitle("Convirtiendo planos").setContentText(van + " de " + total + (actual.isEmpty() ? "" : " · " + actual)).setProgress(Math.max(1, total), van, false).setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build();
    }
}
