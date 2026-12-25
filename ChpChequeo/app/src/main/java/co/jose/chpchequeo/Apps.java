package co.jose.chpchequeo;

import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Las apps, con semáforo. VERDE: de fábrica y sabemos que sobra. AMARILLO: de fábrica y no la conocemos (no se toca,
 * va al informe para Claude). ROJO: vital, bloqueada siempre. INSTALADA: la puso el dueño. SUYA: de las Chp.
 */
final class Apps {
    static final int TANDA = 5;
    static final long SIETE_DIAS = 7L * 86400000L;

    static final Map<String, String> VERDES = new LinkedHashMap<>();
    private static void v(String p, String q) { VERDES.put(p, q); }
    static {
        // Xiaomi
        v("com.miui.analytics", "Le manda a Xiaomi cómo usa el celular");
        v("com.miui.msa.global", "Pone la propaganda de Xiaomi");
        v("com.xiaomi.mipicks", "Tienda de apps de Xiaomi (GetApps), manda avisos");
        v("com.xiaomi.glgm", "Juegos de Xiaomi");
        v("com.miui.android.fashiongallery", "Carrusel de fotos y noticias en la pantalla de bloqueo");
        v("com.mi.globalbrowser", "Navegador de Xiaomi");
        v("com.mi.global.shop", "Tienda de productos Xiaomi");
        v("com.miui.videoplayer", "Mi Video, trae propaganda");
        v("com.miui.player", "Música de Xiaomi");
        v("com.miui.miservice", "Servicio al cliente de Xiaomi");
        v("com.miui.bugreport", "Informes de fallas para Xiaomi");
        v("com.miui.yellowpage", "Páginas amarillas de Xiaomi");
        v("com.miui.hybrid", "Mini apps rápidas de Xiaomi");
        v("com.miui.hybrid.accessory", "Mini apps rápidas de Xiaomi");
        // Motorola
        v("com.motorola.genie", "Ayuda y encuestas de Motorola");
        v("com.motorola.help", "Ayuda de Motorola");
        v("com.motorola.demo", "Demostración de vitrina");
        v("com.motorola.brapps", "Apps recomendadas de Motorola");
        v("com.dti.motorola", "Instala apps de propaganda");
        v("com.aura.oobe.motorola", "Instala apps de propaganda");
        // Propaganda e instaladores escondidos
        v("com.facebook.services", "Ayudante escondido de Facebook. La app de Facebook sigue funcionando");
        v("com.facebook.system", "Instalador escondido de Facebook. La app de Facebook sigue funcionando");
        v("com.facebook.appmanager", "Actualizador escondido de Facebook. Se actualiza por Play Store");
        v("com.amazon.appmanager", "Instalador escondido de Amazon");
        v("com.netflix.partner.activation", "Propaganda de Netflix de fábrica");
        v("com.opera.preinstall", "Instalador escondido de Opera");
        v("com.dti.att", "Instala apps de propaganda");
        v("com.digitalturbine.toolbar", "Instala apps de propaganda");
        // Google que casi nadie usa
        v("com.google.android.videos", "Google TV (películas para alquilar)");
        v("com.google.android.apps.magazines", "Google Noticias");
        v("com.google.android.feedback", "Encuestas de Google");
        v("com.android.egg", "Jueguito escondido de Android");
        v("com.android.dreams.basic", "Protector de pantalla");
        v("com.android.dreams.phototable", "Protector de pantalla con fotos");
        v("com.android.traceur", "Herramienta para ingenieros");
    }

    private static final Set<String> ROJAS = new HashSet<>();
    static {
        for (String p : new String[]{"android", "com.android.systemui", "com.android.settings", "com.android.phone", "com.android.server.telecom",
                "com.android.providers.telephony", "com.android.providers.contacts", "com.android.providers.settings", "com.android.providers.media",
                "com.android.providers.media.module", "com.google.android.providers.media.module", "com.android.providers.downloads",
                "com.android.packageinstaller", "com.google.android.packageinstaller", "com.miui.packageinstaller", "com.android.permissioncontroller",
                "com.google.android.permissioncontroller", "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
                "com.google.android.webview", "com.android.webview", "com.google.android.trichromelibrary", "com.android.chrome",
                "com.android.shell", "com.android.bluetooth", "com.android.nfc", "com.android.certinstaller", "com.android.keychain",
                "com.android.externalstorage", "com.android.documentsui", "com.google.android.documentsui", "com.google.android.ext.services",
                "com.miui.securitycenter", "com.miui.securitycore", "com.miui.home", "com.xiaomi.finddevice", "com.xiaomi.account",
                "com.lbe.security.miui", "com.miui.guardprovider", "com.xiaomi.xmsf", "com.miui.core", "com.miui.system", "com.miui.rom",
                "com.motorola.launcher3", "com.google.android.setupwizard", "com.android.stk", "com.android.emergency"}) ROJAS.add(p);
    }

    final Context c; final PackageManager pm; final Cambios cambios; final SharedPreferences prefs;

    Apps(Context c, Cambios k) { this.c = c; pm = c.getPackageManager(); cambios = k; prefs = c.getSharedPreferences("chpchequeo", Context.MODE_PRIVATE); }

    boolean puedeVerUso() {
        AppOpsManager a = c.getSystemService(AppOpsManager.class);
        return a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static boolean suya(String p) { return p.startsWith("co.jose.") || p.startsWith("com.chepe.") || p.startsWith("com.chepegallego."); }

    /** Las que el celular está usando ahora como principales: inicio, teléfono, mensajes, teclado, web… */
    Set<String> enUso() {
        Set<String> s = new HashSet<>(ROJAS);
        s.add(c.getPackageName()); s.add(Shell.PAQUETE);
        try { for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) s.add(r.activityInfo.packageName); } catch (Exception ignored) { }
        try { s.add(c.getSystemService(TelecomManager.class).getDefaultDialerPackage()); s.add(c.getSystemService(TelecomManager.class).getSystemDialerPackage()); } catch (Exception ignored) { }
        try { s.add(Telephony.Sms.getDefaultSmsPackage(c)); } catch (Exception ignored) { }
        try { for (InputMethodInfo i : c.getSystemService(InputMethodManager.class).getEnabledInputMethodList()) s.add(i.getPackageName()); } catch (Exception ignored) { }
        try { s.add(WebView.getCurrentWebViewPackage().packageName); } catch (Exception ignored) { }
        try { for (ComponentName a : c.getSystemService(DevicePolicyManager.class).getActiveAdmins()) s.add(a.getPackageName()); } catch (Exception ignored) { }
        String acc = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (acc != null) for (String x : acc.split(":")) { ComponentName n = ComponentName.unflattenFromString(x); if (n != null) s.add(n.getPackageName()); }
        s.remove(null);
        return s;
    }

    static boolean deFabrica(ApplicationInfo a) { return (a.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0; }

    String color(ApplicationInfo a, Set<String> uso) {
        String p = a.packageName;
        boolean fab = deFabrica(a);
        if (p.equals(c.getPackageName()) || p.equals(Shell.PAQUETE)) return "rojo";
        if (suya(p)) return "suya";
        if (uso.contains(p) || a.uid % 100000 < 10000 || (fab && (a.flags & ApplicationInfo.FLAG_PERSISTENT) != 0) || (fab && (p.contains(".overlay") || p.contains("auto_generated_rro")))) return "rojo";
        if (!fab) return "instalada";
        if (VERDES.containsKey(p) || aprobadas().contains(p)) return "verde";
        return "amarillo";
    }

    Set<String> aprobadas() { return prefs.getStringSet("aprobadas", new HashSet<>()); }

    /** Lee la respuesta de Claude: renglones «VERDE nombre.del.paquete». Lo vital sigue bloqueado aunque venga ahí. */
    int respuestaDeClaude(String t) {
        Set<String> s = new HashSet<>(aprobadas()), uso = enUso(); int n = 0;
        Matcher m = Pattern.compile("(?m)^\\W*VERDE\\s+([A-Za-z][\\w]*(?:\\.[\\w]+)+)").matcher(t);
        while (m.find()) try {
            ApplicationInfo a = pm.getApplicationInfo(m.group(1), PackageManager.MATCH_DISABLED_COMPONENTS);
            if (color(a, uso).equals("amarillo") && s.add(m.group(1))) n++;
        } catch (Exception ignored) { }
        prefs.edit().putStringSet("aprobadas", s).apply();
        return n;
    }

    boolean dormida(ApplicationInfo a) { return !a.enabled || (a.flags & ApplicationInfo.FLAG_SUSPENDED) != 0; }

    String nombre(String p) {
        try { return String.valueOf(pm.getApplicationInfo(p, PackageManager.MATCH_UNINSTALLED_PACKAGES | PackageManager.MATCH_DISABLED_COMPONENTS).loadLabel(pm)).trim(); }
        catch (Exception e) { return p; }
    }

    JSONObject revisar(Archivos.Avance av) throws Exception {
        List<PackageInfo> l = pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS);
        Set<String> uso = enUso();
        boolean ver = puedeVerUso();
        long ahora = System.currentTimeMillis();
        Map<String, UsageStats> us = new HashMap<>();
        if (ver) try { us = c.getSystemService(UsageStatsManager.class).queryAndAggregateUsageStats(ahora - 365L * 86400000L, ahora); } catch (Exception ignored) { }
        StorageStatsManager ssm = c.getSystemService(StorageStatsManager.class);
        JSONArray r = new JSONArray(); int i = 0;
        for (PackageInfo pi : l) {
            ApplicationInfo a = pi.applicationInfo;
            if (a == null) continue;
            if (++i % 15 == 0) av.va("Mirando apps: " + i + " de " + l.size(), 100 * i / l.size());
            JSONObject o = new JSONObject();
            o.put("paquete", a.packageName).put("nombre", String.valueOf(a.loadLabel(pm)).trim()).put("color", color(a, uso))
                    .put("fabrica", deFabrica(a)).put("dormida", dormida(a)).put("instalada", pi.firstInstallTime)
                    .put("icono", pm.getLaunchIntentForPackage(a.packageName) != null || !a.enabled);
            if (VERDES.containsKey(a.packageName)) o.put("que", VERDES.get(a.packageName));
            else if (aprobadas().contains(a.packageName)) o.put("que", "Claude dijo que se puede");
            if (ver) try {
                StorageStats s = ssm.queryStatsForPackage(a.storageUuid, a.packageName, Process.myUserHandle());
                o.put("peso", s.getAppBytes() + s.getDataBytes()).put("cache", s.getCacheBytes());
            } catch (Exception ignored) { }
            UsageStats u = us.get(a.packageName);
            long ult = u == null ? 0 : Math.max(u.getLastTimeUsed(), u.getLastTimeVisible());
            if (ult > 1500000000000L) o.put("uso", ult);
            r.put(o);
        }
        return new JSONObject().put("lista", r).put("uso", ver).put("shizuku", Shell.estado(c))
                .put("tanda", cambios.enEstaTanda()).put("tope", TANDA);
    }

    private ApplicationInfo info(String p) throws Exception {
        try { return pm.getApplicationInfo(p, PackageManager.MATCH_DISABLED_COMPONENTS); }
        catch (Exception e) { throw new Exception("esa app ya no está"); }
    }

    private void permitido(ApplicationInfo a) throws Exception {
        String k = color(a, enUso());
        if (k.equals("rojo")) throw new Exception("Esta es vital para el celular: está bloqueada y no se toca");
        if (k.equals("amarillo")) throw new Exception("Esta no la conocemos todavía. Guarde el informe y pregúntele a Claude");
        if (k.equals("suya")) throw new Exception("Esta es una de sus apps Chp: aquí no se toca");
        if (Shell.estado(c) != 3) throw new Exception("Falta prender Shizuku");
        if (cambios.enEstaTanda() >= TANDA) throw new Exception("Ya van " + TANDA + " apps en esta tanda. Reinicie el celular, mire que todo funcione y siga");
    }

    String congelar(String p) throws Exception {
        ApplicationInfo a = info(p);
        if (dormida(a)) throw new Exception("Ya estaba congelada");
        permitido(a);
        JSONObject k = cambios.anotar("congelar", nombre(p));
        k.put("paquete", p).put("modo", "disable"); cambios.actualizar();
        Shell.Res r = Shell.correr("pm", "disable-user", "--user", "0", p);
        if (!dormida(info(p))) {           // algunos Xiaomi no dejan apagarla, pero sí dormirla
            k.put("modo", "suspend"); cambios.actualizar();
            Shell.Res r2 = Shell.correr("pm", "suspend", "--user", "0", p);
            if (!dormida(info(p))) {
                Shell.correr("pm", "enable", "--user", "0", p);
                cambios.borrar(k.getLong("id"));
                throw new Exception("El celular no dejó congelarla. Quedó como estaba. (" + corto(r.texto + " " + r2.texto) + ")");
            }
        }
        return nombre(p) + " quedó congelada";
    }

    /** Solo apps de fábrica, y solo si ya llevan 7 días congeladas. La copia de fábrica sigue en el celular, por eso se puede devolver. */
    String quitar(long id) throws Exception {
        JSONObject k = cambios.buscar(id);
        if (k == null || !k.optString("tipo").equals("congelar")) throw new Exception("Primero hay que congelarla");
        String p = k.getString("paquete");
        ApplicationInfo a = info(p);
        if (!deFabrica(a)) throw new Exception("Esta la instaló usted: se quita normal, desde su información");
        if (System.currentTimeMillis() - k.getLong("cuando") < SIETE_DIAS) throw new Exception("Todavía no cumple 7 días congelada");
        permitido(a);
        k.put("tipo", "quitar").put("arranque2", Cambios.arranque(c)).put("quitada", System.currentTimeMillis()); cambios.actualizar();
        Shell.Res r = Shell.correr("pm", "uninstall", "-k", "--user", "0", p);
        if (esta(p)) { k.put("tipo", "congelar"); k.remove("arranque2"); k.remove("quitada"); cambios.actualizar(); throw new Exception("El celular no dejó quitarla; sigue congelada. (" + corto(r.texto) + ")"); }
        return k.optString("nombre") + " quedó quitada";
    }

    boolean esta(String p) { try { return (pm.getApplicationInfo(p, PackageManager.MATCH_DISABLED_COMPONENTS).flags & ApplicationInfo.FLAG_INSTALLED) != 0; } catch (Exception e) { return false; } }

    void devolver(JSONObject k) throws Exception {
        String p = k.getString("paquete");
        if (esta(p) && !dormida(info(p))) return;   // ya está despierta
        if (Shell.estado(c) != 3) throw new Exception("Para devolver " + k.optString("nombre") + " hay que prender Shizuku");
        String t = "";
        if (!esta(p)) {
            t = Shell.correr("cmd", "package", "install-existing", "--user", "0", p).texto;
            if (!esta(p)) throw new Exception("No se pudo devolver " + k.optString("nombre") + " (" + corto(t) + ")");
        }
        if (dormida(info(p))) t = Shell.correr("pm", "unsuspend", "--user", "0", p).texto;
        if (dormida(info(p))) t = Shell.correr("pm", "enable", "--user", "0", p).texto;
        if (dormida(info(p))) throw new Exception("No se pudo despertar " + k.optString("nombre") + " (" + corto(t) + ")");
    }

    static String corto(String s) { s = s.replaceAll("\\s+", " ").trim(); return s.length() > 140 ? s.substring(0, 140) + "…" : s; }

    /** Avisos que hicieron sonar o aparecer cada app en 7 días. Android ya los cuenta: aquí no hay nada vigilando. */
    Map<String, Integer> avisos() {
        Map<String, Integer> m = new HashMap<>();
        if (!puedeVerUso()) return m;
        long ahora = System.currentTimeMillis();
        try {
            UsageEvents ev = c.getSystemService(UsageStatsManager.class).queryEvents(ahora - 7L * 86400000L, ahora);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.getNextEvent(e)) if (e.getEventType() == 12) m.merge(e.getPackageName(), 1, Integer::sum);
        } catch (Exception ignored) { }
        return m;
    }
}
