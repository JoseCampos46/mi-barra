package co.jose.chpchequeo;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Virus, avisos molestos, ventanas encima, publicidad y permisos. Acompaña a Play Protect; no lo reemplaza. */
final class Proteger {
    static final String DNS = "dns.adguard-dns.com";
    /** Huella del archivo de prueba EICAR: todos los antivirus la conocen. Sirve para saber si la lista contesta. */
    static final String PRUEBA = "44d88612fea8a8f36de82e1278abb02f";

    final Context c; final PackageManager pm; final Apps apps; final Cambios cambios;
    Proteger(Context c, Apps a, Cambios k) { this.c = c; pm = c.getPackageManager(); apps = a; cambios = k; }

    /** 1 = virus conocido · 0 = no está en la lista · -1 = no contestó. Solo se manda la huella, nunca la app ni archivos. */
    static int consultar(String md5) {
        ExecutorService x = Executors.newSingleThreadExecutor();
        Future<Integer> f = x.submit(() -> {
            try { return InetAddress.getByName(md5 + ".malware.hash.cymru.com").getHostAddress().startsWith("127.0.0.") ? 1 : 0; }
            catch (java.net.UnknownHostException e) { return 0; }
        });
        try { return f.get(8, TimeUnit.SECONDS); } catch (Exception e) { return -1; } finally { x.shutdownNow(); }
    }

    private String origen(String p) {
        try {
            if (Build.VERSION.SDK_INT >= 30) return pm.getInstallSourceInfo(p).getInstallingPackageName();
            return pm.getInstallerPackageName(p);
        } catch (Exception e) { return null; }
    }

    private boolean tiene(PackageInfo pi, String permiso) {
        if (pi.requestedPermissions == null) return false;
        for (int i = 0; i < pi.requestedPermissions.length; i++)
            if (permiso.equals(pi.requestedPermissions[i])) return (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
        return false;
    }

    private boolean pide(PackageInfo pi, String permiso) {
        if (pi.requestedPermissions != null) for (String s : pi.requestedPermissions) if (permiso.equals(s)) return true;
        return false;
    }

    private Set<String> componentes(String clave) {
        Set<String> s = new HashSet<>();
        String v = Settings.Secure.getString(c.getContentResolver(), clave);
        if (v != null) for (String x : v.split(":")) { ComponentName n = ComponentName.unflattenFromString(x); if (n != null) s.add(n.getPackageName()); }
        return s;
    }

    JSONObject revisar(Archivos.Avance av) throws Exception {
        JSONObject o = new JSONObject();
        // Play Protect: 1 aceptado, -1 apagado. Si el celular no deja leerlo, se dice.
        String pp = "nose";
        try {
            int a = Settings.Global.getInt(c.getContentResolver(), "package_verifier_user_consent", 0);
            int b = Settings.Global.getInt(c.getContentResolver(), "package_verifier_enable", 1);
            pp = a == -1 || b == 0 ? "apagado" : a == 1 ? "prendido" : "nose";
        } catch (Throwable ignored) { }
        o.put("playProtect", pp);

        // Filtro de publicidad (DNS privado)
        String dns = "";
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            LinkProperties lp = cm.getLinkProperties(cm.getActiveNetwork());
            if (lp != null && lp.getPrivateDnsServerName() != null) dns = lp.getPrivateDnsServerName();
        } catch (Exception ignored) { }
        o.put("dns", dns).put("filtro", dns.contains("adguard"));
        try { o.put("usb", Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1); } catch (Throwable ignored) { }

        List<PackageInfo> l = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
        Set<String> acc = componentes(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), oyen = componentes("enabled_notification_listeners"), adm = new HashSet<>();
        try { for (ComponentName a : c.getSystemService(DevicePolicyManager.class).getActiveAdmins()) adm.add(a.getPackageName()); } catch (Exception ignored) { }
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        JSONArray encima = new JSONArray(), sosp = new JSONArray(), noti = new JSONArray(), permisos = new JSONArray();
        Map<String, String[]> grupos = new java.util.LinkedHashMap<>();
        grupos.put("Micrófono", new String[]{Manifest.permission.RECORD_AUDIO});
        grupos.put("Cámara", new String[]{Manifest.permission.CAMERA});
        grupos.put("Ubicación", new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        grupos.put("Contactos", new String[]{Manifest.permission.READ_CONTACTS});
        grupos.put("Mensajes de texto", new String[]{Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS});
        Map<String, JSONArray> quien = new java.util.HashMap<>();
        for (String g : grupos.keySet()) quien.put(g, new JSONArray());
        List<PackageInfo> revisar = new ArrayList<>();

        for (PackageInfo pi : l) {
            ApplicationInfo a = pi.applicationInfo;
            if (a == null) continue;
            String p = a.packageName;
            boolean fab = Apps.deFabrica(a);
            if (fab || p.equals(c.getPackageName())) continue;
            JSONObject q = new JSONObject().put("paquete", p).put("nombre", String.valueOf(a.loadLabel(pm)).trim());
            for (Map.Entry<String, String[]> g : grupos.entrySet()) for (String per : g.getValue()) if (tiene(pi, per)) { quien.get(g.getKey()).put(q); break; }
            boolean tapa = false;
            if (pide(pi, Manifest.permission.SYSTEM_ALERT_WINDOW)) try { tapa = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, a.uid, p) == AppOpsManager.MODE_ALLOWED; } catch (Exception ignored) { }
            boolean suya = Apps.suya(p);
            if (tapa) encima.put(new JSONObject(q.toString()).put("suya", suya));
            String or = origen(p);
            boolean play = "com.android.vending".equals(or);
            if (!play) revisar.add(pi);
            // Señales raras: se suman; una sola no dice nada
            if (!suya && !p.equals(Shell.PAQUETE)) {
                JSONArray s = new JSONArray();
                if (!play) s.put("no vino de Play Store");
                if (acc.contains(p)) s.put("puede leer y tocar la pantalla");
                if (adm.contains(p)) s.put("es administradora del celular");
                if (oyen.contains(p)) s.put("lee todos sus avisos");
                if (tiene(pi, Manifest.permission.READ_SMS) || tiene(pi, Manifest.permission.RECEIVE_SMS)) s.put("lee mensajes de texto");
                if (tapa) s.put("puede tapar la pantalla");
                if (pm.getLaunchIntentForPackage(p) == null) s.put("está escondida, sin ícono");
                if (a.targetSdkVersion < 28) s.put("es muy vieja");
                if (s.length() >= (play ? 4 : 3)) sosp.put(q.put("senales", s));
            }
        }
        o.put("encima", encima).put("sospechosas", sosp);
        for (String g : grupos.keySet()) permisos.put(new JSONObject().put("nombre", g).put("apps", quien.get(g)));
        o.put("permisos", permisos);

        // Avisos
        List<Map.Entry<String, Integer>> av7 = new ArrayList<>(apps.avisos().entrySet());
        av7.sort((x, y) -> y.getValue() - x.getValue());
        for (Map.Entry<String, Integer> e : av7) if (noti.length() < 12 && e.getValue() >= 5 && !e.getKey().equals("android") && !e.getKey().equals("com.android.systemui"))
            noti.put(new JSONObject().put("paquete", e.getKey()).put("nombre", apps.nombre(e.getKey())).put("cuantos", e.getValue()));
        o.put("avisos", noti).put("uso", apps.puedeVerUso());

        // Virus: las que no vinieron de Play Store y los instaladores guardados en Descargas
        JSONArray virus = new JSONArray(); int n = 0, sinResp = 0;
        av.va("Preguntando a la lista mundial de virus", 5);
        boolean contesta = consultar(PRUEBA) == 1;
        List<Object[]> mirar = new ArrayList<>();
        for (PackageInfo pi : revisar) mirar.add(new Object[]{pi.applicationInfo.sourceDir, String.valueOf(pi.applicationInfo.loadLabel(pm)), pi.packageName});
        apks(new File(Archivos.raiz(), "Download"), mirar, 0);
        if (contesta) for (Object[] m : mirar) {
            av.va("Revisando " + m[1], 5 + 95 * n / Math.max(1, mirar.size()));
            n++;
            String h = Archivos.huella(new File((String) m[0]), "MD5");
            int r = h == null ? -1 : consultar(h);
            if (r < 0) sinResp++;
            if (r == 1) virus.put(new JSONObject().put("nombre", m[1]).put("paquete", m[2] == null ? "" : m[2]).put("ruta", m[0]).put("md5", h));
        }
        o.put("virus", virus).put("revisadas", n - sinResp).put("sinRespuesta", sinResp).put("listaContesta", contesta);
        return o;
    }

    private void apks(File d, List<Object[]> l, int hondo) {
        File[] fs = d.listFiles();
        if (fs == null || hondo > 4) return;
        for (File f : fs) {
            if (l.size() >= 400) return;
            if (f.isDirectory() && !f.getName().startsWith(".")) apks(f, l, hondo + 1);
            else if (f.getName().toLowerCase().endsWith(".apk")) l.add(new Object[]{f.getPath(), f.getName(), null});
        }
    }

    /** Prende el filtro de publicidad con Shizuku y anota cómo estaba antes. */
    String filtro() throws Exception {
        if (Shell.estado(c) != 3) throw new Exception("sin shizuku");
        String modo = Shell.correr("settings", "get", "global", "private_dns_mode").texto, quien = Shell.correr("settings", "get", "global", "private_dns_specifier").texto;
        if (modo.equals("hostname") && quien.equals(DNS)) return "El filtro ya estaba prendido";
        JSONObject k = cambios.anotar("dns", "Filtro de publicidad");
        k.put("modo", modo).put("quien", quien); cambios.actualizar();
        Shell.correr("settings", "put", "global", "private_dns_specifier", DNS);
        Shell.Res r = Shell.correr("settings", "put", "global", "private_dns_mode", "hostname");
        if (!Shell.correr("settings", "get", "global", "private_dns_mode").texto.equals("hostname")) { cambios.borrar(k.getLong("id")); throw new Exception("El celular no dejó: " + Apps.corto(r.texto)); }
        return "Filtro de publicidad prendido";
    }

    void devolver(JSONObject k) throws Exception {
        if (Shell.estado(c) != 3) throw new Exception("Para devolver el filtro hay que prender Shizuku, o ponerlo en Automático a mano");
        poner("private_dns_mode", k.optString("modo"));
        poner("private_dns_specifier", k.optString("quien"));
    }

    private void poner(String clave, String v) throws Exception {
        Shell.Res r = v.isEmpty() || v.equals("null") ? Shell.correr("settings", "delete", "global", clave) : Shell.correr("settings", "put", "global", clave, v);
        if (!r.bien()) throw new Exception("El celular no dejó: " + Apps.corto(r.texto));
    }
}
