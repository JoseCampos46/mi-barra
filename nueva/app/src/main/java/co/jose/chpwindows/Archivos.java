package co.jose.chpwindows;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaScannerConnection;
import android.media.ThumbnailUtils;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.MediaStore;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v1.2: manejo de carpetas como en Windows. Reglas de oro:
 * nunca monta un archivo encima de otro, y eliminar es siempre llevar a la Papelera.
 */
class Archivos {
    interface Avance { void va(String texto, int pct); }

    final Context c;
    volatile boolean cancelar = false;
    private long hecho, total, ultimoAviso;

    Archivos(Context c) { this.c = c; }

    // ------------------------------------------------------------ discos

    static File interno() { return Environment.getExternalStorageDirectory(); }

    List<File> discos() {
        List<File> l = new ArrayList<>();
        l.add(interno());
        for (File f : c.getExternalFilesDirs(null)) {
            if (f == null) continue;
            int k = f.getPath().indexOf("/Android/");
            if (k > 0) agregar(l, new File(f.getPath().substring(0, k)));
        }
        if (Build.VERSION.SDK_INT >= 30) try {
            for (StorageVolume v : c.getSystemService(StorageManager.class).getStorageVolumes())
                if (v.getDirectory() != null && Environment.MEDIA_MOUNTED.equals(v.getState())) agregar(l, v.getDirectory());
        } catch (Exception ignored) { }
        return l;
    }

    private static void agregar(List<File> l, File f) { for (File x : l) if (x.getPath().equals(f.getPath())) return; l.add(f); }

    /** El disco donde está un archivo (para que la Papelera quede en el mismo y no haya que copiar). */
    File discoDe(File f) {
        File mejor = null;
        for (File d : discos()) if (dentro(d, f) && (mejor == null || d.getPath().length() > mejor.getPath().length())) mejor = d;
        return mejor;
    }

    static boolean dentro(File padre, File f) { return f.getPath().equals(padre.getPath()) || f.getPath().startsWith(padre.getPath() + "/"); }

    File papeleraDe(File disco) {
        return disco.getPath().equals(interno().getPath())
                ? new File(disco, "Download/MiBarra/ChpWindows/.Papelera") : new File(disco, ".Papelera_ChpWindows");
    }

    // ------------------------------------------------------------ órdenes

    JSONObject hacer(String op, JSONObject a, Avance av) throws Exception {
        cancelar = false; hecho = 0; total = 0; ultimoAviso = 0;
        JSONObject r = new JSONObject();
        switch (op) {
            case "discos": {
                JSONArray l = new JSONArray();
                char letra = 'C';
                for (File d : discos()) {
                    JSONObject o = new JSONObject();
                    o.put("n", letra == 'C' ? "Celular (C:)" : "microSD (" + letra + ":)");
                    o.put("p", d.getPath());
                    try { StatFs s = new StatFs(d.getPath()); o.put("libre", s.getAvailableBytes()); o.put("total", s.getTotalBytes()); } catch (Exception ignored) { }
                    l.put(o); letra++;
                }
                r.put("l", l);
                int n = 0;
                for (File d : discos()) { File[] f = papeleraDe(d).listFiles((x, s) -> s.endsWith(".json")); if (f != null) n += f.length; }
                r.put("papelera", n);
                break;
            }
            case "listar": r.put("l", listar(new File(a.getString("p")), a.optBoolean("ocultos"))); break;
            case "nueva": {
                File f = libre(new File(a.getString("p"), nombre(a.getString("n"))));
                if (!f.mkdirs()) throw new IOException("Android no dejó crear la carpeta aquí");
                r.put("p", f.getPath()); break;
            }
            case "renombrar": {
                File f = new File(a.getString("p")); cuidar(f);
                String n = nombre(a.getString("n"));
                File d = new File(f.getParentFile(), n);
                if (d.getPath().equals(f.getPath())) { r.put("p", f.getPath()); break; }
                boolean soloMayusculas = n.equalsIgnoreCase(f.getName());
                if (d.exists() && !soloMayusculas) throw new IOException("Ya hay algo con el nombre «" + n + "»");
                if (soloMayusculas) {   // el celular no distingue mayúsculas: se pasa por un nombre prestado
                    File t = libre(new File(f.getParentFile(), n + ".tmpchp"));
                    if (!f.renameTo(t)) throw new IOException("Android no dejó cambiar el nombre");
                    if (!t.renameTo(d)) { t.renameTo(f); throw new IOException("Android no dejó cambiar el nombre"); }
                } else if (!f.renameTo(d)) throw new IOException("Android no dejó cambiar el nombre");
                avisarGaleria(f, d);
                r.put("p", d.getPath()); break;
            }
            case "copiar": r.put("l", pasar(lista(a), new File(a.getString("d")), false, av)); break;
            case "mover": r.put("l", pasar(lista(a), new File(a.getString("d")), true, av)); break;
            case "devolver": {   // deshacer un mover: cada cosa a su sitio exacto
                JSONArray l = a.getJSONArray("l"); int n = 0;
                for (int i = 0; i < l.length(); i++) {
                    File de = new File(l.getJSONObject(i).getString("a")), a1 = libre(new File(l.getJSONObject(i).getString("de")));
                    if (!de.exists()) continue;
                    if (a1.getParentFile() != null) a1.getParentFile().mkdirs();
                    if (!de.renameTo(a1)) { copiar(de, a1, av); borrar(de); }
                    avisarGaleria(de, a1); n++;
                }
                r.put("n", n); break;
            }
            case "eliminar": r.put("ids", aPapelera(lista(a), av)); break;
            case "papelera": r.put("l", verPapelera()); break;
            case "restaurar": r.put("n", restaurar(a.getJSONArray("ids"), av)); break;
            case "vaciar": r.put("n", vaciar(a.optJSONArray("ids"))); break;
            case "buscar": {
                JSONArray l = new JSONArray();
                buscar(new File(a.getString("p")), llano(a.getString("q")), l, 0);
                r.put("l", l); break;
            }
            case "propiedades": {
                long[] n = new long[3];
                for (File f : lista(a)) contar(f, n);
                r.put("tam", n[0]); r.put("archivos", n[1]); r.put("carpetas", n[2]);
                break;
            }
            case "mini": r.put("i", mini(new File(a.getString("p")))); break;
            default: throw new IOException("No conozco esa orden");
        }
        return r;
    }

    private static List<File> lista(JSONObject a) throws Exception {
        List<File> l = new ArrayList<>(); JSONArray j = a.getJSONArray("l");
        for (int i = 0; i < j.length(); i++) l.add(new File(j.getString(i)));
        return l;
    }

    static String nombre(String n) throws IOException {
        n = n.trim();
        if (n.isEmpty() || n.equals(".") || n.equals("..")) throw new IOException("Falta el nombre");
        if (n.matches(".*[\\\\/:*?\"<>|].*")) throw new IOException("El nombre no puede llevar \\ / : * ? \" < > |");
        return n;
    }

    /** Las raíces y las carpetas propias de Android no se mueven, no se renombran y no se eliminan. */
    private void cuidar(File f) throws IOException {
        for (File d : discos()) {
            if (f.getPath().equals(d.getPath())) throw new IOException("Ese es el disco completo; no se puede tocar");
            if (dentro(new File(d, "Android"), f)) throw new IOException("La carpeta Android es del sistema; no se toca");
            if (d.getPath().equals(f.getParent()) && f.getName().matches("Download|Documents|Pictures|DCIM|Music|Movies|Podcasts|Ringtones|Alarms|Notifications"))
                throw new IOException("«" + f.getName() + "» es una carpeta principal del celular; no se toca. Lo de adentro sí");
            if (dentro(f, papeleraDe(d))) throw new IOException("Ahí adentro está la Papelera; esa carpeta no se puede mover ni eliminar");
        }
    }

    static File libre(File f) {
        if (!f.exists()) return f;
        String n = f.getName(), ext = ""; int k = n.lastIndexOf('.');
        if (k > 0 && !f.isDirectory()) { ext = n.substring(k); n = n.substring(0, k); }
        for (int i = 2; ; i++) { File g = new File(f.getParentFile(), n + " (" + i + ")" + ext); if (!g.exists()) return g; }
    }

    // ------------------------------------------------------------ ver y buscar

    private JSONObject ficha(File f) throws Exception {
        JSONObject o = new JSONObject();
        boolean d = f.isDirectory();
        o.put("n", f.getName()); o.put("p", f.getPath()); o.put("d", d);
        o.put("t", d ? 0 : f.length()); o.put("m", f.lastModified());
        return o;
    }

    private JSONArray listar(File d, boolean ocultos) throws Exception {
        File[] l = d.listFiles();
        if (l == null) throw new IOException(d.exists() ? "Android no deja ver esta carpeta" : "Esa carpeta ya no está");
        JSONArray j = new JSONArray();
        for (File f : l) if (ocultos || !f.getName().startsWith(".")) j.put(ficha(f));
        return j;
    }

    static String llano(String s) { return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", ""); }

    private void buscar(File d, String q, JSONArray out, int hondo) throws Exception {
        if (cancelar || out.length() >= 500 || hondo > 25) return;
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (llano(f.getName()).contains(q)) out.put(ficha(f));
            if (out.length() >= 500) return;
            if (f.isDirectory()) buscar(f, q, out, hondo + 1);
        }
    }

    private void contar(File f, long[] n) {
        if (cancelar) return;
        if (f.isDirectory()) { n[2]++; File[] l = f.listFiles(); if (l != null) for (File x : l) contar(x, n); }
        else { n[0] += f.length(); n[1]++; }
    }

    private String mini(File f) {
        try {
            String x = f.getName().toLowerCase(Locale.ROOT);
            Bitmap b;
            if (x.matches(".*\\.(mp4|mkv|3gp|webm|mov)$")) {
                b = Build.VERSION.SDK_INT >= 29 ? ThumbnailUtils.createVideoThumbnail(f, new android.util.Size(160, 160), null)
                        : ThumbnailUtils.createVideoThumbnail(f.getPath(), MediaStore.Images.Thumbnails.MINI_KIND);
            } else {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
                int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 160) s *= 2;
                o.inJustDecodeBounds = false; o.inSampleSize = s;
                b = BitmapFactory.decodeFile(f.getPath(), o);
            }
            if (b == null) return "";
            Bitmap m = ThumbnailUtils.extractThumbnail(b, 120, 120);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            m.compress(Bitmap.CompressFormat.JPEG, 70, bo);
            return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable e) { return ""; }
    }

    // ------------------------------------------------------------ copiar y mover

    private JSONArray pasar(List<File> l, File destino, boolean mover, Avance av) throws Exception {
        if (!destino.isDirectory()) throw new IOException("Esa carpeta ya no está");
        for (File f : l) {
            if (!f.exists()) throw new IOException("«" + f.getName() + "» ya no está");
            if (mover) cuidar(f);
            if (f.isDirectory() && dentro(f, destino)) throw new IOException("No se puede pasar una carpeta adentro de ella misma");
        }
        long falta = 0;
        for (File f : l) if (!mover || discoDe(f) == null || !discoDe(f).equals(discoDe(destino))) { long[] n = new long[3]; contar(f, n); falta += n[0]; }
        if (falta > 0 && new StatFs(destino.getPath()).getAvailableBytes() < falta + 50L * 1024 * 1024)
            throw new IOException("No cabe: hacen falta " + (falta / 1048576) + " MB");
        total = falta;
        JSONArray r = new JSONArray();
        for (File f : l) {
            if (cancelar) break;
            if (mover && f.getParentFile() != null && f.getParentFile().getPath().equals(destino.getPath())) continue;
            File a = libre(new File(destino, f.getName()));
            if (!mover || !f.renameTo(a)) {
                try { copiar(f, a, av); }
                catch (IOException e) { borrar(a); if (cancelar) break; throw e; }   // lo que quedó a medias se quita; el original no se tocó
                if (mover) {
                    long[] x = new long[3], y = new long[3]; contar(f, x); contar(a, y);
                    if (x[0] != y[0] || x[1] != y[1]) throw new IOException("La copia de «" + f.getName() + "» no quedó igual; el original sigue en su sitio");
                    borrar(f);
                }
            }
            avisarGaleria(mover ? f : null, a);
            r.put(new JSONObject().put("de", f.getPath()).put("a", a.getPath()));
        }
        return r;
    }

    private void copiar(File de, File a, Avance av) throws IOException {
        if (cancelar) throw new IOException("Cancelado");
        if (de.isDirectory()) {
            if (!a.isDirectory() && !a.mkdirs()) throw new IOException("Android no dejó crear «" + a.getName() + "»");
            File[] l = de.listFiles();
            if (l == null) throw new IOException("Android no deja ver «" + de.getName() + "»");
            for (File f : l) copiar(f, new File(a, f.getName()), av);
        } else {
            try (FileInputStream in = new FileInputStream(de); FileOutputStream out = new FileOutputStream(a)) {
                byte[] b = new byte[262144]; int n;
                while ((n = in.read(b)) > 0) {
                    if (cancelar) throw new IOException("Cancelado");
                    out.write(b, 0, n); hecho += n;
                    long t = System.currentTimeMillis();
                    if (av != null && t - ultimoAviso > 250) { ultimoAviso = t; av.va(de.getName(), total > 0 ? (int) Math.min(99, hecho * 100 / total) : 0); }
                }
                out.getFD().sync();
            }
        }
        a.setLastModified(de.lastModified());
    }

    /** Solo para lo que ya está copiado en otro lado o para vaciar la Papelera. */
    private static boolean borrar(File f) {
        if (f.isDirectory() && !esEnlace(f)) { File[] l = f.listFiles(); if (l != null) for (File x : l) borrar(x); }
        return f.delete();
    }
    private static boolean esEnlace(File f) { try { return !f.getCanonicalFile().getName().equals(f.getName()) && !f.getCanonicalFile().getName().equalsIgnoreCase(f.getName()); } catch (IOException e) { return true; } }

    // ------------------------------------------------------------ Papelera

    private JSONArray aPapelera(List<File> l, Avance av) throws Exception {
        for (File f : l) { cuidar(f); if (!f.exists()) throw new IOException("«" + f.getName() + "» ya no está"); }
        JSONArray ids = new JSONArray();
        for (File f : l) {
            File disco = discoDe(f);
            if (disco == null) throw new IOException("No reconozco el disco de «" + f.getName() + "»");
            File p = papeleraDe(disco);
            if (!p.isDirectory() && !p.mkdirs()) throw new IOException("Android no dejó crear la Papelera; no se eliminó nada");
            new File(p, ".nomedia").createNewFile();
            String id = Long.toString(System.currentTimeMillis(), 36) + "_" + ids.length();
            while (new File(p, id).exists()) id += "x";
            File caja = new File(p, id), nota = new File(p, id + ".json");
            if (!caja.mkdirs()) throw new IOException("Android no dejó usar la Papelera");
            long[] n = new long[3]; contar(f, n);
            JSONObject o = new JSONObject().put("id", id).put("n", f.getName()).put("de", f.getPath()).put("d", f.isDirectory()).put("t", n[0]).put("m", System.currentTimeMillis());
            escribir(nota, o.toString());   // primero queda anotado de dónde salió
            File a = new File(caja, f.getName());
            if (!f.renameTo(a)) { nota.delete(); caja.delete(); throw new IOException("Android no dejó eliminar «" + f.getName() + "»"); }
            avisarGaleria(f, null);
            ids.put(id);
        }
        return ids;
    }

    private JSONArray verPapelera() throws Exception {
        List<JSONObject> l = new ArrayList<>();
        for (File d : discos()) {
            File[] n = papeleraDe(d).listFiles((x, s) -> s.endsWith(".json"));
            if (n != null) for (File f : n) try {
                JSONObject o = new JSONObject(leer(f));
                if (new File(papeleraDe(d), o.getString("id")).isDirectory()) l.add(o);
            } catch (Exception ignored) { }
        }
        l.sort((x, y) -> Long.compare(y.optLong("m"), x.optLong("m")));
        return new JSONArray(l);
    }

    private int restaurar(JSONArray ids, Avance av) throws Exception {
        int n = 0;
        for (int i = 0; i < ids.length(); i++) for (File d : discos()) {
            File p = papeleraDe(d), nota = new File(p, ids.getString(i) + ".json"), caja = new File(p, ids.getString(i));
            if (!nota.exists()) continue;
            JSONObject o = new JSONObject(leer(nota));
            File de = new File(caja, o.getString("n")), a = new File(o.getString("de"));
            if (a.getParentFile() != null && !a.getParentFile().isDirectory() && !a.getParentFile().mkdirs()) throw new IOException("Android no dejó volver a crear la carpeta de «" + o.getString("n") + "»");
            a = libre(a);
            if (!de.renameTo(a)) throw new IOException("Android no dejó restaurar «" + o.getString("n") + "»; sigue en la Papelera");
            nota.delete(); caja.delete(); avisarGaleria(null, a); n++;
        }
        return n;
    }

    /** ids = null vacía toda la Papelera. Es lo único que borra de verdad, y solo cuando él lo confirma. */
    private int vaciar(JSONArray ids) throws Exception {
        int n = 0; JSONArray todos = verPapelera();
        for (int i = 0; i < todos.length(); i++) {
            String id = todos.getJSONObject(i).getString("id");
            boolean si = ids == null;
            if (!si) for (int k = 0; k < ids.length(); k++) si |= id.equals(ids.getString(k));
            if (si) for (File d : discos()) {
                File caja = new File(papeleraDe(d), id), nota = new File(papeleraDe(d), id + ".json");
                if (nota.exists()) { borrar(caja); nota.delete(); n++; }
            }
        }
        return n;
    }

    static void escribir(File f, String s) throws IOException { try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); } }
    static String leer(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; int n;
            while ((n = in.read(x)) > 0) b.write(x, 0, n);
            return b.toString("UTF-8");
        }
    }

    /** Para que la Galería y la música se enteren del cambio. */
    private void avisarGaleria(File antes, File ahora) {
        List<String> l = new ArrayList<>();
        if (antes != null) l.add(antes.getPath());
        if (ahora != null) juntar(ahora, l);
        try { MediaScannerConnection.scanFile(c, l.toArray(new String[0]), null, null); } catch (Exception ignored) { }
    }
    private static void juntar(File f, List<String> l) {
        if (l.size() > 1500) return;
        l.add(f.getPath());
        if (f.isDirectory()) { File[] x = f.listFiles(); if (x != null) for (File y : x) juntar(y, l); }
    }
}
