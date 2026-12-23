package co.jose.chpcormus;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.File;

/** Alex escucha en segundo plano: con la pantalla apagada o mientras usted usa otra app.
 *  Avisa con una notificación cuando termina. Solo trabaja mientras hay canciones en la fila. */
public class ServicioAlex extends Service {
    public interface Oyente { void avance(String cancion, int pct, String que); void termino(String cancion, File carpeta, Exception error); }
    public static volatile Oyente oyente;
    public static volatile boolean trabajando = false;
    public static volatile String cancionActual = ""; public static volatile int pctActual = 0; public static volatile String queActual = "";
    static volatile boolean cancelar = false;
    /** v2.0: lo último que falló, para decírselo en la pantalla de las partes. */
    static volatile String fallo = "";
    static final String CANAL = "alex"; static final int ID = 71, ID_FIN = 72;
    Thread hilo; PowerManager.WakeLock candado;

    public static void arrancar(Context c) {
        Intent i = new Intent(c, ServicioAlex.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        Registro.anotar(c, "Pidieron a Alex que escuche", null);
    }
    public static void detener() { cancelar = true; }

    @Override public IBinder onBind(Intent i) { return null; }

    // registro: cuándo arranca, cuándo lo cierran y cuándo el celular pide memoria
    @Override public void onCreate() { super.onCreate(); Registro.anotar(this, "Alex arrancó (fila: " + Fila.lista(this).size() + ")", null); }
    @Override public void onDestroy() { Registro.anotar(this, "Alex se cerró (cancelado=" + cancelar + ", trabajando=" + trabajando + ")", null); super.onDestroy(); }
    @Override public void onTrimMemory(int nivel) { super.onTrimMemory(nivel); if (nivel >= TRIM_MEMORY_RUNNING_LOW) Registro.anotar(this, "El celular pidió memoria (nivel " + nivel + ") a " + pctActual + " %", null); }
    @Override public void onLowMemory() { super.onLowMemory(); Registro.anotar(this, "Memoria muy baja a " + pctActual + " %", null); }

    @Override public int onStartCommand(Intent i, int f, int id) {
        Registro.vigilar(this);
        if (i == null) Registro.anotar(this, "Android volvió a arrancar a Alex (lo habían cerrado)", null);
        canal();
        Notification n = notif("🧠 Alex va a escuchar", "Preparando…", 0, true);
        // Android 14 y 15: «uso especial», que no tiene el límite de 6 horas de «sincronizar datos»
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(ID, n);
        } catch (Throwable e) {
            Registro.anotar(this, "No pude arrancar en segundo plano", e);
            stopSelf(); return START_NOT_STICKY;
        }
        if (hilo == null || !hilo.isAlive()) {
            cancelar = false;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            candado = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChpCorMus:Alex");
            candado.acquire(6 * 3600 * 1000L);
            hilo = new Thread(this::trabajar, "AlexFila"); hilo.start();
        }
        // si el celular la cierra, Android la vuelve a arrancar y Alex sigue donde iba
        return START_STICKY;
    }

    void trabajar() {
        trabajando = true; int hechas = 0; String ultima = "";
        try {
            String ruta;
            while (!cancelar && (ruta = Fila.primera(this)) != null) {
                // si así lo pidió: esperar a que el celular esté cargando
                while (!cancelar && Fila.soloCargando(this) && !cargando()) {
                    actualizar("🌙 Esperando el cargador", "Alex empieza cuando conecte el celular a cargar", 0, true);
                    try { Thread.sleep(30000); } catch (InterruptedException ignored) { }
                }
                if (cancelar) break;
                final String r = ruta; final String nom = Biblioteca.nombreDe(r);
                cancionActual = nom; pctActual = 0; queActual = "";
                File d = null; Exception err = null;
                if (!new File(r).exists()) { Fila.quitar(this, r); continue; }
                if (Fila.modoVoz(this, r) ? Biblioteca.lista(r) : Biblioteca.lista6(r)) { Fila.quitar(this, r); intentos(r, 0); continue; }
                // si ya se cayó 3 veces con esta canción, no seguir reiniciando sin fin
                int k = intentos(r, -1) + 1;
                if (k > 3) {
                    Fila.quitar(this, r); intentos(r, 0);
                    Oyente o0 = oyente; Exception ex = new Exception("Se detuvo 3 veces con esta canción. Mire ☰ Menú › Qué pasó (la causa quedó anotada para Claude).");
                    if (o0 != null) o0.termino(nom, null, ex); else avisarFin("⚠ Alex no pudo con «" + nom + "»");
                    continue;
                }
                intentos(r, k);
                try {
                    final boolean viejo = Fila.modoVoz(this, r), sabia = Biblioteca.lista(r);
                    if (viejo ? !IA.listaVoz(this) : !IA.lista(this)) {
                        IA.Avance ba = new IA.Avance() {
                            public void pct(int p, long b) { pctActual = 0; queActual = "Descargando la IA (una sola vez): " + p + " %"; Oyente o = oyente; if (o != null) o.avance(nom, 0, queActual); actualizar("🧠 Descargando la IA", p + " % (" + (b >> 20) + " de " + (viejo ? 64 : 54) + " MB)", p, false); }
                            public boolean cancelado() { return cancelar; }
                        };
                        if (viejo) IA.descargarVoz(this, ba); else IA.descargar(this, ba);
                    }
                    d = Corazon.analizar(this, r, new Mdx.Avance() {
                        long ult = 0;
                        public void pct(int p, String q) {
                            pctActual = p; queActual = q;
                            Oyente o = oyente; if (o != null) o.avance(nom, p, q);
                            long now = System.currentTimeMillis();
                            if (now - ult > 1500) { ult = now; actualizar("🧠 Alex escucha: " + nom, p + " % · " + q, p, false); }
                        }
                        public boolean cancelado() { return cancelar; }
                    });
                    hechas++; ultima = nom; intentos(r, 0);
                    if (!sabia) Exportar.entregar(this, r);   // las dos pistas quedan solas en Música › ChpCorMus
                } catch (InterruptedException e) { err = new Exception("Detenido. Lo que alcanzó a escuchar quedó guardado."); }
                catch (OutOfMemoryError e) { err = new Exception("El celular se quedó sin memoria con esta canción."); Registro.anotar(this, "Sin memoria con «" + nom + "»", e); intentos(r, 0); }
                catch (Exception e) { err = e; Registro.anotar(this, "Alex con «" + nom + "»", e); intentos(r, 0); }
                Fila.quitar(this, r);
                if (err != null && !cancelar) fallo = "Alex no pudo con «" + nom + "»: " + err.getMessage();
                Oyente o = oyente; if (o != null) { fallo = ""; o.termino(nom, d, err); }
                System.gc();
            }
        } finally {
            trabajando = false; cancionActual = "";
            if (candado != null && candado.isHeld()) candado.release();
            if (hechas > 0) avisarFin(hechas == 1 ? "✅ «" + ultima + "»: ya están los instrumentos por separado" : "✅ Alex separó " + hechas + " canciones");
            stopForeground(true); stopSelf();
        }
    }

    /** Cuántas veces ha arrancado con esta canción sin terminar (-1 = solo leer). */
    int intentos(String ruta, int v) {
        android.content.SharedPreferences sp = getSharedPreferences("chp", 0); String k = "int_" + ruta.hashCode();
        if (v < 0) return sp.getInt(k, 0);
        sp.edit().putInt(k, v).commit(); return v;
    }

    /** Android avisa que se acabó el tiempo permitido: parar con calma, lo hecho queda guardado. */
    @Override public void onTimeout(int startId, int fgsType) {
        Registro.anotar(this, "Android le acabó el tiempo a Alex (tipo " + fgsType + ")", null);
        cancelar = true; stopForeground(true); stopSelf();
    }

    /** Si usted quita la app de las recientes, Alex se vuelve a poner a trabajar solo. */
    @Override public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (Fila.primera(this) == null || cancelar) return;
        try {
            Intent i = new Intent(getApplicationContext(), ServicioAlex.class);
            PendingIntent pi = Build.VERSION.SDK_INT >= 26
                    ? PendingIntent.getForegroundService(this, 5, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)
                    : PendingIntent.getService(this, 5, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + 3000, pi);
        } catch (Throwable ignored) { }
    }

    boolean cargando() {
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int s = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL;
    }

    void canal() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CANAL, "Alex escuchando", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }
    Notification notif(String tit, String txt, int pct, boolean indet) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return b.setSmallIcon(android.R.drawable.ic_popup_sync).setContentTitle(tit).setContentText(txt).setOngoing(true)
                .setProgress(100, pct, indet).setContentIntent(pi).setOnlyAlertOnce(true).build();
    }
    void actualizar(String tit, String txt, int pct, boolean indet) {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, notif(tit, txt, pct, indet));
    }
    void avisarFin(String txt) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        PendingIntent pi = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID_FIN, b.setSmallIcon(android.R.drawable.ic_popup_sync)
                .setContentTitle("ChpCorMus").setContentText(txt).setAutoCancel(true).setContentIntent(pi).build());
    }
}
