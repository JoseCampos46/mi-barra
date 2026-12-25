package co.jose.mibarra;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Versión 67: ChpBar desaparece. La primera vez que se abre cada app Chp, se trae de ChpBar
 * lo que él tenía guardado (lugares, cuaderno, recibos, ajustes…). No borra nada de la app:
 * si el archivo ya existe se deja; si es una lista (.json) se juntan las dos sin repetir.
 */
final class Mudanza {
    private Mudanza() {}

    private static final String AUT = "co.jose.mibarra.datos";

    static void siHaceFalta(Context c) {
        if (Puerta.CHPBAR_VIEJA.equals(c.getPackageName())) return;
        if (c.getSharedPreferences("mudanza", Context.MODE_PRIVATE).getBoolean("hecha", false)) return;
        try { c.getPackageManager().getPackageInfo(Puerta.CHPBAR_VIEJA, 0); } catch (Exception e) { return; }
        int n = traer(c);
        if (n >= 0) {
            c.getSharedPreferences("mudanza", Context.MODE_PRIVATE).edit().putBoolean("hecha", true).commit();
            if (n > 0) android.widget.Toast.makeText(c, "📦 Se trajeron sus datos de ChpBar (" + n + ")", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Devuelve cuántos archivos trajo, o -1 si ChpBar no respondió (se intenta la próxima vez). */
    private static int traer(Context c) {
        ArrayList<String> lista;
        try {
            Bundle b = c.getContentResolver().call(Uri.parse("content://" + AUT), "lista", null, null);
            lista = b == null ? null : b.getStringArrayList("archivos");
        } catch (Exception e) { return -1; }
        if (lista == null) return -1;
        File prefs = new File(c.getApplicationInfo().dataDir, "shared_prefs");
        int n = 0;
        for (String nom : lista) {
            if (nom.equals("p/mudanza.xml")) continue;
            File destino = nom.startsWith("p/") ? new File(prefs, nom.substring(2)) : new File(c.getFilesDir(), nom.substring(2));
            byte[] datos = leer(c, nom);
            if (datos == null) continue;
            try {
                if (destino.getParentFile() != null) destino.getParentFile().mkdirs();
                if (!destino.exists()) { escribir(destino, datos); n++; }
                else if (nom.endsWith(".json")) { if (juntar(destino, datos)) n++; }
            } catch (Exception ignored) {}
        }
        return n;
    }

    private static byte[] leer(Context c, String nom) {
        Uri.Builder u = new Uri.Builder().scheme("content").authority(AUT);
        for (String parte : nom.split("/")) u.appendPath(parte);
        try (InputStream in = c.getContentResolver().openInputStream(u.build())) {
            if (in == null) return null;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int k;
            while ((k = in.read(buf)) > 0) o.write(buf, 0, k);
            return o.toByteArray();
        } catch (Exception e) { return null; }
    }

    private static void escribir(File f, byte[] d) throws Exception {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(d); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    /** Las listas se juntan: lo de esta app primero y luego lo de ChpBar que no esté. */
    private static boolean juntar(File f, byte[] deChpBar) {
        try {
            JSONArray mia = new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            JSONArray otra = new JSONArray(new String(deChpBar, StandardCharsets.UTF_8));
            Set<String> ya = new HashSet<>();
            for (int i = 0; i < mia.length(); i++) ya.add(String.valueOf(mia.get(i)));
            boolean cambio = false;
            for (int i = 0; i < otra.length(); i++) {
                Object x = otra.get(i);
                if (ya.add(String.valueOf(x))) { mia.put(x); cambio = true; }
            }
            if (cambio) escribir(f, mia.toString().getBytes(StandardCharsets.UTF_8));
            return cambio;
        } catch (Exception e) { return false; }
    }
}
