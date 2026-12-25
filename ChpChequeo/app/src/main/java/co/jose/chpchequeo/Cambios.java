package co.jose.chpchequeo;

import android.content.Context;
import android.os.Environment;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;

/**
 * La libreta de todo lo que ChpChequeo ha cambiado, para poder devolverlo.
 * Se guarda dos veces: dentro de la app y en Descargas/MiBarra/ChpChequeo (así no se pierde si la app se desinstala).
 * Se anota ANTES de hacer el cambio.
 */
final class Cambios {
    private final Context c;
    private JSONObject todo;

    Cambios(Context c) { this.c = c.getApplicationContext(); }

    static File carpeta() { return new File(Environment.getExternalStorageDirectory(), "Download/MiBarra/ChpChequeo"); }
    static File papelera() { return new File(carpeta(), ".Papelera"); }

    private File dentro() { return new File(c.getFilesDir(), "cambios.json"); }
    private File afuera() { return new File(carpeta(), "cambios.json"); }

    private static JSONObject leer(File f) {
        try { return new JSONObject(new String(Files.readAllBytes(f.toPath()), "UTF-8")); } catch (Exception e) { return null; }
    }

    private synchronized JSONObject todo() {
        JSONObject a = todo != null ? todo : leer(dentro()), b = leer(afuera());
        if (a == null || (b != null && b.optLong("n") > a.optLong("n"))) a = b;
        if (a == null) a = new JSONObject();
        try { if (!a.has("lista")) a.put("lista", new JSONArray()); } catch (JSONException ignored) { }
        return todo = a;
    }

    synchronized JSONArray lista() { return todo().optJSONArray("lista"); }

    private void guardar() throws Exception {
        todo().put("n", todo().optLong("n") + 1);
        byte[] d = todo().toString().getBytes("UTF-8");
        escribir(dentro(), d);
        try { carpeta().mkdirs(); escribir(afuera(), d); } catch (Exception ignored) { }
    }

    private static void escribir(File f, byte[] d) throws Exception {
        File t = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(d); o.getFD().sync(); }
        if (!t.renameTo(f)) throw new Exception("no se pudo anotar el cambio");
    }

    /** tipo: archivo, congelar, quitar, dns */
    synchronized JSONObject anotar(String tipo, String nombre) throws Exception {
        JSONObject o = nuevo(tipo, nombre);
        guardar();
        return o;
    }

    /** Igual que anotar, pero sin escribir todavía: hay que llamar a actualizar() antes de tocar nada. */
    synchronized JSONObject nuevo(String tipo, String nombre) throws Exception {
        long id = todo().optLong("id") + 1;
        todo().put("id", id);
        JSONObject o = new JSONObject().put("id", id).put("tipo", tipo).put("nombre", nombre)
                .put("cuando", System.currentTimeMillis()).put("arranque", arranque(c));
        lista().put(o);
        return o;
    }

    synchronized void actualizar() throws Exception { guardar(); }

    synchronized JSONObject buscar(long id) {
        for (int i = 0; i < lista().length(); i++) if (lista().optJSONObject(i).optLong("id") == id) return lista().optJSONObject(i);
        return null;
    }

    synchronized void borrar(long id) throws Exception { quitar(java.util.Collections.singleton(id)); }

    synchronized void quitar(java.util.Collection<Long> ids) throws Exception {
        JSONArray l = new JSONArray();
        for (int i = 0; i < lista().length(); i++) if (!ids.contains(lista().optJSONObject(i).optLong("id"))) l.put(lista().optJSONObject(i));
        todo().put("lista", l);
        guardar();
    }

    /** Cuántas apps se han tocado desde que se prendió el celular (máximo 5 por tanda). */
    synchronized int enEstaTanda() {
        int n = 0, a = arranque(c);
        for (int i = 0; i < lista().length(); i++) {
            JSONObject o = lista().optJSONObject(i);
            String t = o.optString("tipo");
            if ((t.equals("congelar") || t.equals("quitar")) && Math.max(o.optInt("arranque"), o.optInt("arranque2")) == a) n++;
        }
        return n;
    }

    static int arranque(Context c) { return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0); }
}
