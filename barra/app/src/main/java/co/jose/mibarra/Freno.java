package co.jose.mibarra;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Versión 90: ChpFreno. Cierra apps «a mano» como lo haría él: abre la información de la app, toca
 * «Forzar cierre» y acepta. Después le pregunta a Android si de verdad quedó quieta (no se adivina).
 * No trabaja solo ni gasta batería: solo mira cuando se prende la pantalla o se cumple la hora de una pausa.
 * Clave de cada app: "paquete" (normal) o "paquete@serie" (gemela del Xiaomi).
 */
final class Freno {
    static final String VERSION = "1.0";

    static class App {
        String clave, paquete, nombre;
        UserHandle usuario;
        ComponentName entrada;
        Drawable icono;
        long ultima;
        boolean gemela() { return clave.indexOf('@') > 0; }
    }

    // ---------------- Lo guardado ----------------

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("freno", Context.MODE_PRIVATE); }

    /** clave → hasta cuándo (0 = hasta que él diga). */
    static Map<String, Long> pausas(Context c) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String x : prefs(c).getString("pausas", "").split("\\n")) {
            int k = x.lastIndexOf('|');
            if (k > 0) try { m.put(x.substring(0, k), Long.parseLong(x.substring(k + 1))); } catch (Exception ignored) {}
        }
        return m;
    }

    private static void guardarPausas(Context c, Map<String, Long> m) {
        StringBuilder sb = new StringBuilder();
        Set<String> paq = new HashSet<>();
        for (Map.Entry<String, Long> e : m.entrySet()) {
            sb.append(e.getKey()).append('|').append(e.getValue()).append('\n');
            paq.add(paqueteDe(e.getKey()));
        }
        prefs(c).edit().putString("pausas", sb.toString()).apply();
        paquetesPausados = paq;
        programar(c, m);
    }

    static volatile Set<String> paquetesPausados = new HashSet<>();

    static String paqueteDe(String clave) { int a = clave.indexOf('@'); return a > 0 ? clave.substring(0, a) : clave; }

    // ---------------- Las apps ----------------

    static List<App> apps(Context c) {
        List<App> r = new ArrayList<>();
        LauncherApps la = c.getSystemService(LauncherApps.class);
        UserManager um = c.getSystemService(UserManager.class);
        UserHandle yo = Process.myUserHandle();
        List<UserHandle> us = new ArrayList<>();
        us.add(yo);
        try { for (UserHandle u : la.getProfiles()) if (!us.contains(u)) us.add(u); } catch (Throwable ignored) {}
        UserHandle x999 = UserHandle.getUserHandleForUid(999 * 100000 + 10000);   // ahí guarda el Xiaomi las gemelas
        if (!us.contains(x999)) us.add(x999);
        Set<String> ya = new HashSet<>();
        for (UserHandle u : us) {
            List<LauncherActivityInfo> l;
            try { l = la.getActivityList(null, u); } catch (Throwable e) { continue; }
            boolean gem = !u.equals(yo);
            long serie = 999;
            if (gem) try { serie = um.getSerialNumberForUser(u); } catch (Throwable ignored) {}
            for (LauncherActivityInfo ai : l) try {
                App a = new App();
                a.paquete = ai.getComponentName().getPackageName();
                a.clave = a.paquete + (gem ? "@" + serie : "");
                if (!ya.add(a.clave)) continue;
                a.usuario = u;
                a.entrada = ai.getComponentName();
                a.nombre = String.valueOf(ai.getApplicationInfo().loadLabel(c.getPackageManager())).trim();
                a.icono = gem ? ai.getBadgedIcon(0) : ai.getApplicationInfo().loadIcon(c.getPackageManager());
                r.add(a);
            } catch (Throwable ignored) {}
        }
        // Los mismos nombres de ChpInicio: WhatsApp 1 (original) y WhatsApp 2 (gemelo)
        boolean dos = false;
        for (App a : r) if (a.gemela() && a.paquete.equals("com.whatsapp")) dos = true;
        for (App a : r) {
            if (a.gemela()) a.nombre += " 2";
            else if (dos && a.paquete.equals("com.whatsapp")) a.nombre += " 1";
        }
        r.sort((x, y) -> plano(x.nombre).compareTo(plano(y.nombre)));
        return r;
    }

    static String plano(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** ¿Android dice que está frenada del todo? null = no se deja preguntar. */
    static Boolean frenada(Context c, App a) {
        try {
            ApplicationInfo ai = a.gemela() ? c.getSystemService(LauncherApps.class).getApplicationInfo(a.paquete, 0, a.usuario)
                    : c.getPackageManager().getApplicationInfo(a.paquete, 0);
            return (ai.flags & ApplicationInfo.FLAG_STOPPED) != 0;
        } catch (Throwable t) { return null; }
    }

    // ---------------- Nunca se cierran ----------------

    /** Las del corazón del celular: no se pueden quitar de la lista. */
    static Set<String> intocables(Context c) {
        Set<String> s = new HashSet<>(Arrays.asList(c.getPackageName(), "co.jose.chpinicio", "co.jose.chpalex", "co.jose.mibarra", "android",
                "com.android.systemui", "com.android.settings", "com.miui.securitycenter", "com.google.android.gms", "com.android.phone",
                "com.android.server.telecom", "com.miui.home", "com.google.android.permissioncontroller", "com.google.android.packageinstaller"));
        try {
            for (android.content.pm.ResolveInfo ri : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0))
                s.add(ri.activityInfo.packageName);
        } catch (Throwable ignored) {}
        // si se frena una app con permiso de Accesibilidad, Android le quita el permiso
        for (String k : new String[]{Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, Settings.Secure.DEFAULT_INPUT_METHOD, "enabled_input_methods"})
            try {
                String v = Settings.Secure.getString(c.getContentResolver(), k);
                if (v != null) for (String x : v.split(":")) if (x.indexOf('/') > 0) s.add(x.substring(0, x.indexOf('/')));
            } catch (Throwable ignored) {}
        try { s.add(c.getSystemService(android.telecom.TelecomManager.class).getDefaultDialerPackage()); } catch (Throwable ignored) {}
        s.addAll(Arrays.asList("co.jose.chptelefono", "co.jose.chpteclado", "com.google.android.dialer", "com.google.android.contacts"));
        s.remove(null);
        return s;
    }

    /** Vienen protegidas, pero él las puede soltar: alarmas y mensajes. */
    static final List<String> PROTEGIDAS = Arrays.asList("co.jose.chprecordatorios", "co.jose.misalud", "com.chepegallego.misalud", "com.android.deskclock",
            "com.google.android.deskclock", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "com.google.android.apps.messaging", "com.android.mms", "co.jose.chpcormus");

    static boolean protegida(Context c, App a, Set<String> intocables) {
        if (intocables.contains(a.paquete)) return true;
        SharedPreferences p = prefs(c);
        if (p.getStringSet("sueltas", new HashSet<>()).contains(a.clave)) return false;
        if (p.getStringSet("cuidadas", new HashSet<>()).contains(a.clave)) return true;
        if (PROTEGIDAS.contains(a.paquete)) return true;
        String n = plano(a.nombre);
        return n.contains("alarma") || n.contains("salud") || n.contains("recordatorio");
    }

    static void proteger(Context c, String clave, boolean si) {
        SharedPreferences p = prefs(c);
        Set<String> cu = new HashSet<>(p.getStringSet("cuidadas", new HashSet<>())), su = new HashSet<>(p.getStringSet("sueltas", new HashSet<>()));
        if (si) { cu.add(clave); su.remove(clave); } else { su.add(clave); cu.remove(clave); }
        p.edit().putStringSet("cuidadas", cu).putStringSet("sueltas", su).apply();
    }

    // ---------------- Uso ----------------

    static boolean hayUso(Context c) {
        try {
            android.app.AppOpsManager o = c.getSystemService(android.app.AppOpsManager.class);
            return o.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) { return false; }
    }

    /** Las que abrió en el último día (o desde que se prendió el celular) y que todavía no están quietas. */
    static List<App> abiertas(Context c) {
        List<App> r = new ArrayList<>();
        long ahora = System.currentTimeMillis();
        long desde = Math.max(ahora - 24 * 3600_000L, ahora - android.os.SystemClock.elapsedRealtime());
        Map<String, Long> ult = new HashMap<>();
        try {
            List<UsageStats> l = c.getSystemService(UsageStatsManager.class).queryUsageStats(UsageStatsManager.INTERVAL_DAILY, desde, ahora);
            if (l != null) for (UsageStats u : l) if (u.getLastTimeUsed() >= desde && u.getTotalTimeInForeground() > 0)
                ult.merge(u.getPackageName(), u.getLastTimeUsed(), Math::max);
        } catch (Throwable ignored) {}
        Set<String> no = intocables(c);
        for (App a : apps(c)) {
            Long t = ult.get(a.paquete);
            if (t == null || a.gemela() || protegida(c, a, no)) continue;
            try {
                int f = c.getPackageManager().getApplicationInfo(a.paquete, 0).flags;
                if ((f & ApplicationInfo.FLAG_SYSTEM) != 0 && (f & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) continue;
            } catch (Exception e) { continue; }
            if (Boolean.TRUE.equals(frenada(c, a))) continue;
            a.ultima = t;
            r.add(a);
        }
        r.sort((x, y) -> Long.compare(y.ultima, x.ultima));
        return r;
    }

    static class Reinicio { long cuando; List<Object[]> antes = new ArrayList<>(); }   // {nombre, hora}

    /** Los reinicios de los últimos días y las apps que estaba usando antes de cada uno. */
    static List<Reinicio> reinicios(Context c) {
        List<Reinicio> r = new ArrayList<>();
        try {
            long ahora = System.currentTimeMillis();
            UsageEvents ev = c.getSystemService(UsageStatsManager.class).queryEvents(ahora - 5 * 24 * 3600_000L, ahora);
            List<Object[]> cola = new ArrayList<>();
            PackageManager pm = c.getPackageManager();
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.DEVICE_STARTUP) {
                    Reinicio x = new Reinicio();
                    x.cuando = e.getTimeStamp();
                    for (int i = cola.size() - 1; i >= 0 && x.antes.size() < 8; i--) x.antes.add(cola.get(i));
                    r.add(0, x);
                    cola.clear();
                } else if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                    String p = e.getPackageName();
                    if (p.contains("launcher") || p.equals("co.jose.chpinicio") || p.equals("com.miui.home") || p.equals("android")) continue;
                    String n = p;
                    try { n = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0))); } catch (Exception ignored) {}
                    if (!cola.isEmpty() && cola.get(cola.size() - 1)[0].equals(n)) cola.get(cola.size() - 1)[1] = e.getTimeStamp();
                    else cola.add(new Object[]{n, e.getTimeStamp()});
                }
            }
            Reinicio hoy = new Reinicio();   // cuando = 0: lo de ahora
            for (int i = cola.size() - 1; i >= 0 && hoy.antes.size() < 8; i--) hoy.antes.add(cola.get(i));
            r.add(0, hoy);
        } catch (Throwable ignored) {}
        return r;
    }

    // ---------------- El motor: una por una ----------------

    private static final Handler h = new Handler(Looper.getMainLooper());
    static volatile boolean trabajando;
    static volatile String resultado = "";
    private static boolean parar;
    private static List<App> cola = new ArrayList<>();
    private static final List<String> bien = new ArrayList<>(), mal = new ArrayList<>();
    private static int idx, paso;
    private static long hasta, t0, tPaso;
    private static boolean esPausa, volver;
    private static Boolean originalAntes;
    private static View letrero;
    private static TextView letreroTxt;

    private static final List<String> AJUSTES = Arrays.asList("com.android.settings", "com.miui.securitycenter", "com.miui.securityadd", "com.google.android.settings");
    private static final List<String> FORZAR = Arrays.asList("forzar cierre", "forzar detencion", "forzar la detencion", "forzar parada", "forzar interrupcion",
            "forzar el cierre", "force stop", "force close");
    private static final List<String> ACEPTAR = Arrays.asList("aceptar", "ok", "forzar cierre", "forzar detencion", "force stop");

    static boolean listo() { return BarraService.instancia != null; }

    /** hastaCuando solo cuenta si pausa = true. volverAqui: al terminar vuelve a la pantalla de ChpFreno. */
    static void frenar(List<App> l, boolean pausa, long hastaCuando, boolean volverAqui) {
        BarraService s = BarraService.instancia;
        if (s == null || trabajando || l.isEmpty()) return;
        trabajando = true; parar = false; resultado = "";
        cola = new ArrayList<>(l); idx = -1; bien.clear(); mal.clear();
        esPausa = pausa; hasta = hastaCuando; volver = volverAqui;
        quitarTarjeta();
        ponerLetrero(s);
        siguiente();
    }

    private static void siguiente() {
        BarraService s = BarraService.instancia;
        idx++;
        if (s == null || parar || idx >= cola.size()) { terminar(); return; }
        App a = cola.get(idx);
        if (letreroTxt != null) letreroTxt.setText("Frenando " + (idx + 1) + " de " + cola.size() + ": " + a.nombre);
        if (Boolean.TRUE.equals(frenada(s, a))) { anotar(a, true); h.postDelayed(Freno::siguiente, 150); return; }
        originalAntes = null;
        if (a.gemela()) originalAntes = frenada(s, original(a));
        if (!abrirInfo(s, a)) { anotar(a, false); h.postDelayed(Freno::siguiente, 150); return; }
        paso = 1; t0 = tPaso = System.currentTimeMillis();
        h.postDelayed(Freno::mirar, 350);
    }

    private static App original(App g) {
        App o = new App();
        o.paquete = g.paquete; o.clave = g.paquete; o.nombre = g.paquete;
        return o;
    }

    private static boolean abrirInfo(BarraService s, App a) {
        try {
            if (a.gemela()) { s.getSystemService(LauncherApps.class).startAppDetailsActivity(a.entrada, a.usuario, null, null); return true; }
            s.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.paquete, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            return true;
        } catch (Throwable t) { return false; }
    }

    private static void mirar() {
        BarraService s = BarraService.instancia;
        if (s == null || parar) { terminar(); return; }
        App a = cola.get(idx);
        long ya = System.currentTimeMillis();
        try {
            Boolean f = frenada(s, a);
            if (Boolean.TRUE.equals(f)) { pasar(s, a, true); return; }
            if (paso == 1) {
                AccessibilityNodeInfo b = botonForzar(s, a);
                if (b != null && b.isEnabled() && b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { paso = 2; tPaso = ya; }
            } else if (paso == 2) {
                AccessibilityNodeInfo b = botonAceptar(s);
                if (b != null && b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { paso = 3; tPaso = ya; }
                else if (ya - tPaso > 3000) paso = 1;         // no salió la pregunta: se intenta otra vez
            } else if (f == null && ya - tPaso > 900) {
                // no se deja preguntar: se da por hecha solo si ya aceptó, pero se avisa
                pasar(s, a, false); return;
            }
        } catch (Throwable ignored) {}
        if (ya - t0 > 9000) { pasar(s, a, false); return; }
        h.postDelayed(Freno::mirar, 200);
    }

    private static void pasar(BarraService s, App a, boolean ok) {
        if (a.gemela() && Boolean.FALSE.equals(originalAntes) && Boolean.TRUE.equals(frenada(s, original(a)))) {
            anotar(a, false);
            resultado = "⚠ El Xiaomi frenó el original en vez del gemelo. Ábralo una vez para que vuelva a recibir mensajes.\n";
        } else anotar(a, ok);
        s.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        h.postDelayed(Freno::siguiente, 600);
    }

    private static void anotar(App a, boolean ok) { (ok ? bien : mal).add(ok ? a.clave : a.nombre); }

    private static List<AccessibilityNodeInfo> raices(BarraService s) {
        List<AccessibilityNodeInfo> r = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : s.getWindows()) {
                AccessibilityNodeInfo n = w.getRoot();
                if (n != null && n.getPackageName() != null && AJUSTES.contains(n.getPackageName().toString())) r.add(n);
            }
        } catch (Throwable ignored) {}
        return r;
    }

    /** El botón «Forzar cierre», solo si la página abierta es la de esa app. */
    private static AccessibilityNodeInfo botonForzar(BarraService s, App a) {
        String et = a.nombre;
        try { et = String.valueOf(s.getPackageManager().getApplicationLabel(s.getPackageManager().getApplicationInfo(a.paquete, 0))).trim(); } catch (Exception ignored) {}
        for (AccessibilityNodeInfo r : raices(s)) {
            if (!tieneTexto(r, plano(et), 0)) continue;
            AccessibilityNodeInfo b = porTexto(r, FORZAR, 0);
            if (b != null) return b;
        }
        return null;
    }

    /** En Android 15 la página de Ajustes no contesta la búsqueda normal por texto: se recorre a mano. */
    private static boolean tieneTexto(AccessibilityNodeInfo n, String t, int prof) {
        if (n == null || prof > 40) return false;
        if (n.getText() != null && plano(n.getText().toString()).trim().equals(t)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (tieneTexto(n.getChild(i), t, prof + 1)) return true;
        return false;
    }

    private static AccessibilityNodeInfo botonAceptar(BarraService s) {
        for (AccessibilityNodeInfo r : raices(s))
            for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId("android:id/button1"))
                if (n.isClickable() && n.isEnabled()) return n;
        // la ventana del Xiaomi puede no usar el nombre de Android: tiene que haber «Cancelar» al lado
        for (AccessibilityNodeInfo r : raices(s))
            if (porTexto(r, Arrays.asList("cancelar", "cancel"), 0) != null) {
                AccessibilityNodeInfo b = porTexto(r, ACEPTAR, 0);
                if (b != null && b.isEnabled()) return b;
            }
        return null;
    }

    private static AccessibilityNodeInfo porTexto(AccessibilityNodeInfo n, List<String> textos, int prof) {
        if (n == null || prof > 40) return null;
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        if (t != null && textos.contains(plano(t.toString().trim()))) {
            AccessibilityNodeInfo x = n;
            int sube = 0;
            while (x != null && !x.isClickable() && sube++ < 4) x = x.getParent();
            if (x != null && x.isClickable()) return x;
            if (!n.isEnabled()) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = porTexto(n.getChild(i), textos, prof + 1);
            if (r != null) return r;
        }
        return null;
    }

    private static void terminar() {
        h.removeCallbacksAndMessages(null);
        BarraService s = BarraService.instancia;
        quitarLetrero();
        trabajando = false;
        if (s == null) return;
        if (esPausa && !bien.isEmpty()) {
            Map<String, Long> m = pausas(s);
            for (String k : bien) { m.put(k, hasta); avisadas.remove(k); }
            guardarPausas(s, m);
        }
        StringBuilder sb = new StringBuilder(resultado);
        if (!bien.isEmpty()) sb.append("✔ ").append(bien.size() == 1 ? "1 app quedó " : bien.size() + " apps quedaron ").append(esPausa ? "en pausa." : bien.size() == 1 ? "cerrada." : "cerradas.");
        if (!mal.isEmpty()) sb.append(sb.length() > 0 ? "\n" : "").append("✘ No pude con: ").append(String.join(", ", mal)).append('.');
        if (parar) sb.append(sb.length() > 0 ? "\n" : "").append("Usted lo paró.");
        resultado = sb.toString();
        if (volver) try {
            s.startActivity(new Intent(s, FrenoActivity.class).putExtra("resultado", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (Throwable ignored) {}
        else {
            s.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            android.widget.Toast.makeText(s, resultado, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    // ---------------- Pausas: terminar y vigilar (sin gastar batería) ----------------

    private static final Set<String> avisadas = new HashSet<>();

    static void arrancar(BarraService s) { guardarPausas(s, pausas(s)); revisar(s); }

    private static void programar(Context c, Map<String, Long> m) {
        long primera = Long.MAX_VALUE, ya = System.currentTimeMillis();
        for (long t : m.values()) if (t > ya) primera = Math.min(primera, t);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 90, new Intent(BarraService.AVISO_BARRA).setPackage(c.getPackageName()).putExtra("freno", true),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (primera != Long.MAX_VALUE) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, primera, pi);
    }

    private static App buscar(Context c, String clave) {
        for (App a : apps(c)) if (a.clave.equals(clave)) return a;
        return null;
    }

    /** Se llama al prender la pantalla y cuando se cumple una hora. */
    static void revisar(BarraService s) {
        Map<String, Long> m = pausas(s);
        if (m.isEmpty() || trabajando) return;
        new Thread(() -> {
            Map<String, App> todas = new HashMap<>();
            for (App a : apps(s)) todas.put(a.clave, a);
            boolean cambio = false;
            App pedir = null; boolean vencio = false;
            for (Map.Entry<String, Long> e : new ArrayList<>(m.entrySet())) {
                App a = todas.get(e.getKey());
                if (a == null) { if (!a_gemela(e.getKey())) { m.remove(e.getKey()); cambio = true; } continue; }
                boolean quieta = !Boolean.FALSE.equals(frenada(s, a));
                boolean fin = e.getValue() > 0 && System.currentTimeMillis() >= e.getValue();
                if (fin) {
                    if (quieta) quieta = !despertar(s, a);
                    if (!quieta) { m.remove(a.clave); cambio = true; }
                    else if (pedir == null) { pedir = a; vencio = true; }
                } else if (!quieta && pedir == null && !avisadas.contains(a.clave)) pedir = a;
            }
            final App p = pedir; final boolean v = vencio, cb = cambio;
            h.post(() -> {
                if (cb) guardarPausas(s, m); else programar(s, m);
                if (p != null) preguntar(s, p, v);
            });
        }).start();
    }

    private static boolean a_gemela(String k) { return k.indexOf('@') > 0; }

    /** Él abrió una app que estaba en pausa. */
    static void abrieron(BarraService s, String paquete) {
        if (trabajando) return;
        h.postDelayed(() -> {
            for (String k : pausas(s).keySet()) if (paqueteDe(k).equals(paquete) && !avisadas.contains(k)) {
                App a = buscar(s, k);
                if (a != null && Boolean.FALSE.equals(frenada(s, a))) { preguntar(s, a, false); return; }
            }
        }, 700);
    }

    /** Despierta la app sin abrirla en la pantalla. Solo WhatsApp tiene una puerta para eso (la de los stickers). */
    private static boolean despertar(Context c, App a) {
        if (a.gemela() || !(a.paquete.equals("com.whatsapp") || a.paquete.equals("com.whatsapp.w4b"))) return false;
        try (android.database.Cursor q = c.getContentResolver().query(Uri.parse("content://" + a.paquete + ".provider.sticker_whitelist_check/is_whitelisted?authority=x&identifier=x"),
                null, null, null, null)) { /* basta con preguntar */ } catch (Throwable ignored) {}
        for (int i = 0; i < 10; i++) {
            if (Boolean.FALSE.equals(frenada(c, a))) return true;
            try { Thread.sleep(200); } catch (InterruptedException ignored) {}
        }
        return false;
    }

    /** Quita la pausa y abre la app: así vuelve a recibir. */
    static void reanudar(Context c, App a) {
        Map<String, Long> m = pausas(c);
        m.remove(a.clave); avisadas.remove(a.clave);
        guardarPausas(c, m);
        try { c.getSystemService(LauncherApps.class).startMainActivity(a.entrada, a.usuario, null, null); }
        catch (Throwable t) { android.widget.Toast.makeText(c, "Ábrala usted para que vuelva a recibir", android.widget.Toast.LENGTH_LONG).show(); }
    }

    // ---------------- Lo que se ve encima ----------------

    private static View tarjeta;

    private static void quitarTarjeta() {
        BarraService s = BarraService.instancia;
        if (tarjeta != null && s != null) try { s.getSystemService(WindowManager.class).removeView(tarjeta); } catch (Throwable ignored) {}
        tarjeta = null;
    }

    private static void quitarLetrero() {
        BarraService s = BarraService.instancia;
        if (letrero != null && s != null) try { s.getSystemService(WindowManager.class).removeView(letrero); } catch (Throwable ignored) {}
        letrero = null; letreroTxt = null;
    }

    private static TextView txt(Context c, String t, float tam, int color) {
        TextView v = new TextView(c);
        v.setText(t); v.setTextSize(tam); v.setTextColor(color); v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private static TextView bot(Context c, String t, int fondo, int letra, Runnable r) {
        TextView v = txt(c, t, 15, letra);
        v.setGravity(Gravity.CENTER);
        int p = Util.dp(c, 10);
        v.setPadding(p, p, p, p);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fondo); g.setCornerRadius(Util.dp(c, 10));
        v.setBackground(g);
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private static LinearLayout caja(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Util.dp(c, 12);
        l.setPadding(p, p, p, p);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE); g.setCornerRadius(Util.dp(c, 14)); g.setStroke(Util.dp(c, 2), 0xFFC62828);
        l.setBackground(g);
        return l;
    }

    private static boolean poner(BarraService s, View v, int gravedad) {
        try {
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(s.getResources().getDisplayMetrics().widthPixels - Util.dp(s, 24), -2,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
            p.gravity = gravedad;
            p.y = Util.dp(s, 40);
            s.getSystemService(WindowManager.class).addView(v, p);
            return true;
        } catch (Throwable t) { return false; }
    }

    private static void ponerLetrero(BarraService s) {
        LinearLayout l = caja(s);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        letreroTxt = txt(s, "Frenando…", 15, Color.BLACK);
        l.addView(letreroTxt, new LinearLayout.LayoutParams(0, -2, 1f));
        l.addView(bot(s, "PARAR", 0xFFC62828, Color.WHITE, () -> parar = true));
        if (poner(s, l, Gravity.TOP | Gravity.CENTER_HORIZONTAL)) letrero = l;
    }

    private static void preguntar(BarraService s, App a, boolean vencio) {
        quitarTarjeta();
        LinearLayout l = caja(s);
        l.addView(txt(s, vencio ? "⏰ Terminó la pausa de " + a.nombre : "⏸ " + a.nombre + " estaba en pausa y se despertó", 16, Color.BLACK));
        TextView d = txt(s, vencio ? "Para que vuelva a recibir mensajes hay que abrirla." : "¿La freno otra vez?", 14, Color.BLACK);
        d.setTypeface(Typeface.DEFAULT);
        l.addView(d);
        LinearLayout f = new LinearLayout(s);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -2, 1f), p2 = new LinearLayout.LayoutParams(0, -2, 1f);
        p1.setMargins(0, Util.dp(s, 8), Util.dp(s, 6), 0); p2.setMargins(Util.dp(s, 6), Util.dp(s, 8), 0, 0);
        if (vencio) {
            f.addView(bot(s, "Abrirla", 0xFF2E7D32, Color.WHITE, () -> { quitarTarjeta(); reanudar(s, a); }), p1);
            f.addView(bot(s, "Ahora no", 0xFFE0E0E0, Color.BLACK, Freno::quitarTarjeta), p2);   // vuelve a preguntar al prender la pantalla
        } else {
            avisadas.add(a.clave);
            Long cuando = pausas(s).get(a.clave);
            f.addView(bot(s, "Frenarla", 0xFFC62828, Color.WHITE, () -> { quitarTarjeta(); frenar(Collections.singletonList(a), true, cuando == null ? 0 : cuando, false); }), p1);
            f.addView(bot(s, "Dejarla", 0xFF2E7D32, Color.WHITE, () -> {
                quitarTarjeta();
                Map<String, Long> m = pausas(s); m.remove(a.clave); avisadas.remove(a.clave); guardarPausas(s, m);
            }), p2);
        }
        l.addView(f);
        if (poner(s, l, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)) tarjeta = l;
    }

    private Freno() {}
}
