package co.jose.mibarra;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;

/**
 * Versión 61: cuenta los mensajes y llamadas sin ver de cada app (y de cada gemela) para la
 * bolita roja con número de ChpInicio, como el iPhone. No hace nada por su cuenta:
 * solo cuenta cuando Android le avisa que llegó o se quitó una notificación (no gasta batería).
 */
public class NotiContador extends NotificationListenerService {
    static final String CAMBIO = "co.jose.mibarra.NOTI_CAMBIO";
    /** clave "paquete@serieDelPerfil" → cuántos sin ver */
    static volatile Map<String, Integer> cuentas = new HashMap<>();

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable contar = this::recontar;

    /** ¿Ya le dieron a ChpInicio el «Acceso a notificaciones»? */
    static boolean tienePermiso(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return s != null && s.contains(c.getPackageName() + "/");
        } catch (Throwable t) { return false; }
    }

    @Override public void onListenerConnected() { pedirConteo(); }
    @Override public void onListenerDisconnected() { cuentas = new HashMap<>(); avisar(); }
    @Override public void onNotificationPosted(StatusBarNotification sbn) { pedirConteo(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { pedirConteo(); }

    /** Si llegan varias juntas, se cuenta una sola vez. */
    private void pedirConteo() { h.removeCallbacks(contar); h.postDelayed(contar, 400); }

    private void recontar() {
        Map<String, Integer> r = new HashMap<>();
        try {
            android.os.UserManager um = getSystemService(android.os.UserManager.class);
            StatusBarNotification[] activas = getActiveNotifications();
            if (activas != null) for (StatusBarNotification s : activas) {
                Notification n = s.getNotification();
                if (n == null || s.isOngoing()) continue;                                   // música, grabando, descargas…
                if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;             // el resumen del grupo no se cuenta doble
                if ((n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) continue;
                if (getPackageName().equals(s.getPackageName())) continue;
                int cuantos = 1;
                if (n.number > 0) cuantos = n.number;
                else try {
                    Parcelable[] msgs = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                    if (msgs != null && msgs.length > 0) cuantos = msgs.length;           // WhatsApp: los mensajes de ese chat
                } catch (Throwable ignored) {}
                long serie = 0;
                try { serie = um.getSerialNumberForUser(s.getUser()); } catch (Throwable ignored) {}
                String clave = s.getPackageName() + "@" + serie;
                Integer v = r.get(clave);
                r.put(clave, (v == null ? 0 : v) + cuantos);
            }
        } catch (Throwable ignored) {}
        cuentas = r;
        avisar();
    }

    private void avisar() {
        try { sendBroadcast(new Intent(CAMBIO).setPackage(getPackageName())); } catch (Throwable ignored) {}
    }
}
