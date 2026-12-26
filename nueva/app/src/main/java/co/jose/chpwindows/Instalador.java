package co.jose.chpwindows;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.StatFs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * v1.2: «Actualizar» de ChpWindows. No tiene lista propia: lee la misma lista de ChpApps
 * (catalogo.json y versiones.json) y mira qué hay en el celular. Trabaja solo cuando se abre.
 */
class Instalador {
    static final String BASE = "https://raw.githubusercontent.com/JoseCampos46/mi-barra/main/";

    interface Aviso { void estado(String paquete, String texto, int codigo); }   // codigo: 0 va, 1 quedó, 2 no se pudo, 3 cancelada

    static volatile Aviso oyente;
    static volatile PackageInstaller.Session bajando;
    static volatile boolean parar;

    static String leerWeb(String dir) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(dir).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "ChpWindows");
        try {
            if (c.getResponseCode() != 200) throw new Exception("respondió " + c.getResponseCode());
            return texto(c.getInputStream());
        } finally { c.disconnect(); }
    }
    static String texto(InputStream in) throws Exception {
        try (InputStream i = in) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
            while ((n = i.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        }
    }

    static int[] numeros(String v) {
        String t = v == null ? "" : v.replaceAll("[^0-9]+", " ").trim();
        if (t.isEmpty()) return new int[0];
        String[] p = t.split(" "); int[] r = new int[p.length];
        for (int i = 0; i < p.length; i++) try { r[i] = Integer.parseInt(p[i]); } catch (Exception e) { r[i] = 0; }
        return r;
    }
    static int comparar(String a, String b) {
        int[] x = numeros(a), y = numeros(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? x[i] : 0, q = i < y.length ? y[i] : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }
    /** Las mismas reglas de ChpApps para leer la versión instalada. */
    static String normalizar(String v, String regla) {
        int[] n = numeros(v);
        if (n.length == 0) return v == null ? "?" : v;
        if ("primero".equals(regla)) return "" + n[0];
        if ("ultimo".equals(regla)) return "" + n[n.length - 1];
        return v.replaceAll("[^0-9.]", "");
    }
    static String deEtiqueta(String tag, String pre) {
        if (tag == null || !tag.startsWith(pre) || tag.length() <= pre.length()) return null;
        String r = tag.substring(pre.length());
        if (!Character.isDigit(r.charAt(0))) return null;
        if (pre.equals("chepevideo-v") && r.matches("6[0-9]")) return "6." + r.charAt(1);
        return r;
    }

    /** {l:[{n,p,git,cel,url,tam,trae,nueva}], sin:"…" si no hubo internet} */
    static JSONObject revisar(Context c, boolean conInternet) throws Exception {
        String cat = null, ver = null, falla = null;
        File fc = new File(c.getFilesDir(), "catalogo.json"), fv = new File(c.getFilesDir(), "versiones.json");
        if (conInternet) try {
            String m = "?m=" + System.currentTimeMillis() / 60000;
            ver = leerWeb(BASE + "versiones.json" + m); new JSONObject(ver).getJSONObject("repos");
            Archivos.escribir(fv, ver);
            cat = leerWeb(BASE + "catalogo.json" + m); new JSONObject(cat).getJSONArray("apps");
            Archivos.escribir(fc, cat);
        } catch (Exception e) { falla = "No pude revisar ahora (sin conexión). Lo que ve es de la última revisión."; cat = null; }
        if (cat == null) cat = fc.exists() ? Archivos.leer(fc) : texto(c.getAssets().open("catalogo.json"));
        if (ver == null) ver = fv.exists() ? Archivos.leer(fv) : "{\"repos\":{}}";
        JSONObject repos = new JSONObject(ver).getJSONObject("repos");
        JSONArray apps = new JSONObject(cat).getJSONArray("apps"), out = new JSONArray();
        PackageManager pm = c.getPackageManager();
        for (int i = 0; i < apps.length(); i++) {
            JSONArray a = apps.getJSONArray(i);
            String git = null, url = "", trae = ""; long tam = 0;
            JSONArray rel = repos.optJSONArray(a.getString(1));
            if (rel != null) for (int k = 0; k < rel.length(); k++) {
                JSONObject r = rel.getJSONObject(k);
                String v = deEtiqueta(r.optString("tag_name"), a.getString(2));
                JSONArray as = r.optJSONArray("assets");
                if (v == null || as == null || as.length() == 0) continue;
                if (git == null || comparar(v, git) > 0) {
                    git = v; url = as.getJSONObject(0).optString("browser_download_url"); tam = as.getJSONObject(0).optLong("size"); trae = r.optString("que_trae");
                }
            }
            String cel = null; long tamCel = -1;
            try {
                PackageInfo p = pm.getPackageInfo(a.getString(3), 0);
                cel = normalizar(p.versionName, a.getString(4));
                tamCel = new File(p.applicationInfo.sourceDir).length();
            } catch (Exception ignored) { }
            JSONObject o = new JSONObject();
            o.put("n", a.getString(0)); o.put("p", a.getString(3)); o.put("git", git == null ? "" : git); o.put("cel", cel == null ? "" : cel);
            o.put("url", url); o.put("tam", tam); o.put("trae", trae);
            o.put("nueva", cel != null && git != null && comparar(cel, git) < 0 && tamCel != tam);
            out.put(o);
        }
        JSONObject r = new JSONObject().put("l", out);
        if (falla != null) r.put("sin", falla);
        r.put("permiso", Build.VERSION.SDK_INT < 26 || pm.canRequestPackageInstalls());
        return r;
    }

    /** Baja e instala una. La respuesta llega por el oyente. */
    static void instalar(Context c, String paquete, String url, long tam) {
        PackageInstaller.Session s = null;
        parar = false;
        try {
            if (!url.startsWith("https://github.com/JoseCampos46/")) throw new Exception("ese instalador no es de su GitHub");
            long libre = new StatFs(c.getFilesDir().getPath()).getAvailableBytes();
            if (libre < tam * 3 + 100L * 1048576) throw new Exception("no hay espacio en el celular");
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(paquete);   // Android rechaza el archivo si trae otra app
            if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            int id = pi.createSession(p);
            s = pi.openSession(id); bajando = s;
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(20000); h.setReadTimeout(30000); h.setRequestProperty("User-Agent", "ChpWindows");
            try {
                if (h.getResponseCode() != 200) throw new Exception("la descarga respondió " + h.getResponseCode());
                long total = h.getContentLengthLong(); if (total <= 0) total = tam;
                try (InputStream in = h.getInputStream(); OutputStream out = s.openWrite("app.apk", 0, total > 0 ? total : -1)) {
                    byte[] b = new byte[65536]; long llevo = 0; int n, ult = -1;
                    while ((n = in.read(b)) > 0) {
                        if (parar) throw new Exception("parada");
                        out.write(b, 0, n); llevo += n;
                        int pct = total > 0 ? (int) (llevo * 100 / total) : 0;
                        if (pct != ult && pct % 5 == 0) { ult = pct; avisar(paquete, "Bajando " + pct + " %", 0); }
                    }
                    s.fsync(out);
                }
            } finally { h.disconnect(); }
            avisar(paquete, "Instalando…", 0);
            Intent i = new Intent(c, EstadoReceiver.class).setAction("co.jose.chpwindows.ESTADO." + id).putExtra("paquete", paquete);
            PendingIntent pe = PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            s.commit(pe.getIntentSender());
            s.close();
        } catch (Exception e) {
            if (s != null) try { s.abandon(); } catch (Exception ignored) { }
            avisar(paquete, parar ? "Parada" : "No se pudo: " + (e.getMessage() == null ? "falla de la descarga" : e.getMessage()), 2);
        } finally { bajando = null; }
    }

    static void avisar(String paquete, String t, int codigo) { Aviso a = oyente; if (a != null) a.estado(paquete, t, codigo); }
}
