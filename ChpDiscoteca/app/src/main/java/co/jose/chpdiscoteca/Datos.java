package co.jose.chpdiscoteca;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/** Ajustes y archivos de ChpDiscoteca. Las listas quedan también en Descargas/MiBarra/ChpDiscoteca. */
public class Datos {

    public static final String VERSION = "v1.1";

    /** Un solo hilo para escribir en el disco sin trabar la pantalla. */
    static final Set<String> noSon = new HashSet<>();     // parecidos que usted dijo que no son el mismo
    static final java.util.concurrent.ExecutorService DISCO = java.util.concurrent.Executors.newSingleThreadExecutor();

    static void noEs(Context c, String n) { noSon.add(n); prefs(c).edit().putStringSet("no_son", new HashSet<>(noSon)).apply(); }

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("discoteca", Context.MODE_PRIVATE); }
    public static String leer(Context c, String k) { return prefs(c).getString(k, "").trim(); }
    public static void guardar(Context c, String k, String v) { prefs(c).edit().putString(k, v == null ? "" : v.trim()).apply(); }
    public static int num(Context c, String k, int d) { return prefs(c).getInt(k, d); }
    public static void ponerNum(Context c, String k, int v) { prefs(c).edit().putInt(k, v).apply(); }
    public static boolean si(Context c, String k, boolean d) { return prefs(c).getBoolean(k, d); }
    public static void poner(Context c, String k, boolean v) { prefs(c).edit().putBoolean(k, v).apply(); }

    public static Set<String> carpetas(Context c) { return new HashSet<>(prefs(c).getStringSet("carpetas", new HashSet<>())); }
    public static void carpetas(Context c, Set<String> s) { prefs(c).edit().putStringSet("carpetas", new HashSet<>(s)).apply(); }

    /** Descargas/MiBarra/ChpDiscoteca; si la movieron o la borraron, la vuelve a crear. */
    public static File carpeta(Context c) {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpDiscoteca");
        if (!d.exists()) d.mkdirs();
        if (d.isDirectory()) return d;
        File r = new File(c.getExternalFilesDir(null), "ChpDiscoteca");
        if (!r.exists()) r.mkdirs();
        return r;
    }

    public static synchronized JSONObject json(Context c, String nombre) {
        File f = new File(c.getFilesDir(), nombre);
        if (f.exists()) try (FileInputStream in = new FileInputStream(f)) { return new JSONObject(todo(in)); } catch (Exception ignored) { }
        return new JSONObject();
    }

    /** Escribe primero en un archivo aparte, para no dañar el bueno si se apaga el celular. */
    public static synchronized void json(Context c, String nombre, JSONObject j) {
        File f = new File(c.getFilesDir(), nombre), t = new File(c.getFilesDir(), nombre + ".nuevo");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(j.toString().getBytes("UTF-8")); } catch (Exception e) { return; }
        t.renameTo(f);
    }

    public static boolean texto(File f, String s) {
        File p = f.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); return true; } catch (Exception e) { return false; }
    }

    public static String todo(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    public static float[] numeros(JSONArray a, int n) {
        float[] r = new float[n];
        if (a != null) for (int i = 0; i < n && i < a.length(); i++) r[i] = (float) a.optDouble(i, 0);
        return r;
    }
    public static JSONArray numeros(float[] a) {
        JSONArray j = new JSONArray();
        for (float x : a) try { j.put((double) x); } catch (Exception ignored) { }
        return j;
    }
}
