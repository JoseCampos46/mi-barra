package co.jose.chpchequeo;

import android.content.Context;
import android.media.MediaScannerConnection;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Recorre los archivos, encuentra los repetidos de verdad (mismo contenido) y maneja la papelera. */
final class Archivos {
    interface Avance { void va(String texto, int por); }

    static final long GRANDE = 50L << 20;
    static final long MINIMO = 10 << 10;
    static final String[] TIPOS = {"Fotos", "Videos", "Audios", "Documentos", "Instaladores", "Otros"};

    static class Arch { String ruta; long peso, fecha; int tipo; boolean whats, mio; }

    final Context c;
    final Cambios cambios;
    /** Lo que se encontró en la última revisión: solo eso se puede mandar a la papelera. */
    private final Map<String, Arch> vistos = new HashMap<>();
    /** copia → original que se queda */
    private final Map<String, String> original = new HashMap<>();

    Archivos(Context c, Cambios k) { this.c = c; cambios = k; }

    static File raiz() { return Environment.getExternalStorageDirectory(); }

    static int tipo(String n) {
        n = n.toLowerCase(Locale.ROOT);
        int p = n.lastIndexOf('.');
        String e = p < 0 ? "" : n.substring(p + 1);
        switch (e) {
            case "jpg": case "jpeg": case "png": case "webp": case "gif": case "heic": case "heif": case "bmp": case "dng": return 0;
            case "mp4": case "mkv": case "mov": case "avi": case "3gp": case "webm": case "ts": return 1;
            case "mp3": case "m4a": case "opus": case "ogg": case "wav": case "aac": case "flac": case "amr": return 2;
            case "pdf": case "doc": case "docx": case "xls": case "xlsx": case "ppt": case "pptx": case "txt": case "csv":
            case "dwg": case "dxf": case "zip": case "rar": return 3;
            case "apk": case "xapk": case "apks": case "apkm": return 4;
            default: return 5;
        }
    }

    /** Carpetas que no se miran: privadas de las apps, escondidas, y las copias de seguridad de los chats. */
    private static boolean saltar(File d, String rel) {
        String n = d.getName();
        if (n.startsWith(".")) return true;
        if (rel.equals("Android/data") || rel.equals("Android/obb")) return true;
        return rel.contains("WhatsApp") && (n.equals("Databases") || n.equals("Backups") || n.equals("databases"));
    }

    private void caminar(File d, String rel, List<Arch> sale, Avance av, int hondo) {
        File[] l = d.listFiles();
        if (l == null || hondo > 25) return;
        for (File f : l) {
            String r = rel.isEmpty() ? f.getName() : rel + "/" + f.getName();
            if (f.isDirectory()) {
                if (!saltar(f, r)) caminar(f, r, sale, av, hondo + 1);
            } else if (f.isFile()) {
                if (f.getName().startsWith(".")) continue;
                Arch a = new Arch();
                a.ruta = f.getPath(); a.peso = f.length(); a.fecha = f.lastModified(); a.tipo = tipo(f.getName());
                a.whats = r.contains("WhatsApp");
                a.mio = r.startsWith("Download/MiBarra/");
                sale.add(a);
                if (sale.size() % 400 == 0) av.va("Mirando archivos: " + sale.size(), 10);
            }
        }
    }

    synchronized JSONObject revisar(Avance av) throws Exception {
        vistos.clear(); original.clear();
        List<Arch> l = new ArrayList<>();
        caminar(raiz(), "", l, av, 0);
        long[] peso = new long[TIPOS.length]; int[] cuantos = new int[TIPOS.length];
        long whats = 0;
        Map<Long, List<Arch>> porPeso = new HashMap<>();
        for (Arch a : l) {
            vistos.put(a.ruta, a);
            peso[a.tipo] += a.peso; cuantos[a.tipo]++;
            if (a.whats) whats += a.peso;
            if (a.peso >= MINIMO) porPeso.computeIfAbsent(a.peso, k -> new ArrayList<>()).add(a);
        }
        // Repetidos: primero igual peso, luego igual comienzo y final, y al final TODO el contenido
        List<Arch> dudosos = new ArrayList<>();
        Map<String, List<Arch>> pinta = new HashMap<>();
        for (List<Arch> g : porPeso.values()) if (g.size() > 1) dudosos.addAll(g);
        int i = 0;
        for (Arch a : dudosos) {
            if (++i % 25 == 0) av.va("Comparando " + i + " de " + dudosos.size(), 10 + 40 * i / dudosos.size());
            String h = huellaCorta(a);
            if (h != null) pinta.computeIfAbsent(a.peso + h, k -> new ArrayList<>()).add(a);
        }
        long falta = 0, van = 0;
        for (List<Arch> g : pinta.values()) if (g.size() > 1) for (Arch a : g) falta += a.peso;
        Map<String, List<Arch>> iguales = new HashMap<>();
        for (List<Arch> g : pinta.values()) if (g.size() > 1) for (Arch a : g) {
            String h = huella(new File(a.ruta), "SHA-256");
            van += a.peso;
            av.va("Confirmando repetidos, todo el contenido", 50 + (int) (48 * van / Math.max(1, falta)));
            if (h != null) iguales.computeIfAbsent(h, k -> new ArrayList<>()).add(a);
        }
        List<List<Arch>> grupos = new ArrayList<>();
        for (List<Arch> g : iguales.values()) if (g.size() > 1) {
            // se queda la copia más antigua
            g.sort((x, y) -> x.fecha != y.fecha ? Long.compare(x.fecha, y.fecha) : x.ruta.compareTo(y.ruta));
            grupos.add(g);
        }
        grupos.sort((x, y) -> Long.compare(y.get(0).peso * (y.size() - 1), x.get(0).peso * (x.size() - 1)));
        JSONArray jg = new JSONArray();
        long sobra = 0; int copias = 0; long sobraWhats = 0;
        for (List<Arch> g : grupos) {
            JSONArray cs = new JSONArray();
            for (int k = 1; k < g.size(); k++) {
                Arch a = g.get(k);
                original.put(a.ruta, g.get(0).ruta);
                cs.put(json(a));
                if (!a.mio) { copias++; sobra += a.peso; if (a.whats) sobraWhats += a.peso; }
            }
            if (jg.length() < 1500) jg.put(new JSONObject().put("queda", json(g.get(0))).put("copias", cs));
        }
        List<Arch> gr = new ArrayList<>();
        for (Arch a : l) if (a.peso >= GRANDE) gr.add(a);
        gr.sort((x, y) -> Long.compare(y.peso, x.peso));
        JSONArray jgr = new JSONArray();
        for (Arch a : gr) if (jgr.length() < 200) jgr.put(json(a));
        JSONArray inst = new JSONArray(); long pInst = 0;
        for (Arch a : l) if (a.tipo == 4) { inst.put(json(a)); pInst += a.peso; }
        JSONArray t = new JSONArray();
        for (int k = 0; k < TIPOS.length; k++) t.put(new JSONObject().put("nombre", TIPOS[k]).put("peso", peso[k]).put("cuantos", cuantos[k]));
        return new JSONObject().put("total", l.size()).put("tipos", t).put("whats", whats)
                .put("grupos", jg).put("copias", copias).put("sobra", sobra).put("sobraWhats", sobraWhats)
                .put("grandes", jgr).put("instaladores", inst).put("pesoInstaladores", pInst)
                .put("gemelo", new File("/storage/emulated/999/Android/media/com.whatsapp").canRead());
    }

    private JSONObject json(Arch a) throws Exception {
        String rel = a.ruta.startsWith(raiz().getPath()) ? a.ruta.substring(raiz().getPath().length() + 1) : a.ruta;
        int p = rel.lastIndexOf('/');
        return new JSONObject().put("ruta", a.ruta).put("nombre", rel.substring(p + 1)).put("carpeta", p < 0 ? "" : rel.substring(0, p))
                .put("peso", a.peso).put("fecha", a.fecha).put("tipo", a.tipo).put("whats", a.whats).put("mio", a.mio);
    }

    private static String huellaCorta(Arch a) {
        try (RandomAccessFile f = new RandomAccessFile(a.ruta, "r")) {
            MessageDigest m = MessageDigest.getInstance("MD5");
            byte[] b = new byte[16384];
            int n = f.read(b); if (n > 0) m.update(b, 0, n);
            if (a.peso > 32768) { f.seek(a.peso - 16384); n = f.read(b); if (n > 0) m.update(b, 0, n); }
            return hex(m.digest());
        } catch (Exception e) { return null; }
    }

    static String huella(File f, String cual) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest m = MessageDigest.getInstance(cual);
            byte[] b = new byte[1 << 17]; int n;
            while ((n = in.read(b)) > 0) m.update(b, 0, n);
            return hex(m.digest());
        } catch (Exception e) { return null; }
    }

    static String hex(byte[] d) {
        StringBuilder s = new StringBuilder();
        for (byte x : d) s.append(String.format("%02x", x));
        return s.toString();
    }

    /** Pasa a la papelera. Si es una copia, revisa otra vez que el original siga ahí, sano. Devuelve cuántas y qué falló. */
    synchronized JSONObject botar(JSONArray rutas, boolean soloCopias, Avance av) throws Exception {
        int bien = 0; long peso = 0; JSONArray mal = new JSONArray();
        List<String> avisar = new ArrayList<>();
        List<JSONObject> tanda = new ArrayList<>();
        Set<String> yendose = new HashSet<>();
        for (int i = 0; i < rutas.length(); i++) yendose.add(rutas.getString(i));
        File sinFotos = new File(Cambios.papelera(), ".nomedia");
        Cambios.papelera().mkdirs();
        if (!sinFotos.exists()) sinFotos.createNewFile();
        for (int i = 0; i < rutas.length(); i++) {
            String ruta = rutas.getString(i);
            Arch a = vistos.get(ruta);
            File f = new File(ruta);
            if (i % 10 == 0) av.va("Pasando a la papelera " + (i + 1) + " de " + rutas.length(), 100 * i / rutas.length());
            String porque = null;
            if (a == null) porque = "no salió en la revisión";
            else if (!f.isFile() || f.length() != a.peso || f.lastModified() != a.fecha) porque = "cambió después de la revisión";
            else if (soloCopias) {
                String q = original.get(ruta);
                Arch o = q == null ? null : vistos.get(q);
                File fo = q == null ? null : new File(q);
                if (o == null || yendose.contains(q) || !fo.isFile() || fo.length() != o.peso || fo.lastModified() != o.fecha)
                    porque = "el original ya no está igual";
            }
            if (porque != null) { mal.put(f.getName() + ": " + porque); continue; }
            JSONObject k = cambios.nuevo("archivo", f.getName());
            k.put("de", ruta).put("en", new File(Cambios.papelera(), k.getLong("id") + "_" + f.getName()).getPath()).put("peso", a.peso);
            tanda.add(k);
            if (tanda.size() >= 200) { long[] r = moverTanda(tanda, mal, avisar); bien += r[0]; peso += r[1]; }
        }
        long[] r = moverTanda(tanda, mal, avisar); bien += r[0]; peso += r[1];
        if (!avisar.isEmpty()) MediaScannerConnection.scanFile(c, avisar.toArray(new String[0]), null, null);
        return new JSONObject().put("bien", bien).put("peso", peso).put("mal", mal);
    }

    /** Primero queda escrito en la libreta y después se mueve: si el celular se apaga en la mitad, todo se puede devolver. */
    private long[] moverTanda(List<JSONObject> tanda, JSONArray mal, List<String> avisar) throws Exception {
        long bien = 0, peso = 0;
        if (tanda.isEmpty()) return new long[]{0, 0};
        cambios.actualizar();
        List<Long> fallo = new ArrayList<>();
        for (JSONObject k : tanda) {
            String ruta = k.getString("de");
            try {
                mover(new File(ruta), new File(k.getString("en")));
                bien++; peso += k.getLong("peso"); avisar.add(ruta); vistos.remove(ruta); original.remove(ruta);
            } catch (Exception e) { fallo.add(k.getLong("id")); mal.put(k.getString("nombre") + ": " + e.getMessage()); }
        }
        if (!fallo.isEmpty()) cambios.quitar(fallo);
        tanda.clear();
        return new long[]{bien, peso};
    }

    void devolver(JSONObject k) throws Exception {
        File en = new File(k.getString("en")), de = new File(k.getString("de"));
        if (!en.isFile()) {
            if (de.isFile() && de.length() == k.optLong("peso")) return;   // nunca alcanzó a moverse
            throw new Exception("ya no está en la papelera");
        }
        File va = de;
        for (int n = 1; va.exists(); n++) {
            String s = de.getName(); int p = s.lastIndexOf('.');
            va = new File(de.getParentFile(), p > 0 ? s.substring(0, p) + " devuelto " + n + s.substring(p) : s + " devuelto " + n);
        }
        va.getParentFile().mkdirs();
        mover(en, va);
        MediaScannerConnection.scanFile(c, new String[]{va.getPath()}, null, null);
    }

    static void mover(File a, File b) throws Exception {
        if (b.exists()) throw new Exception("ya hay un archivo con ese nombre");
        long fecha = a.lastModified();
        if (a.renameTo(b)) return;
        try {
            try (InputStream in = new FileInputStream(a); FileOutputStream o = new FileOutputStream(b)) {
                byte[] x = new byte[1 << 17]; int n;
                while ((n = in.read(x)) > 0) o.write(x, 0, n);
                o.getFD().sync();
            }
            String h = huella(a, "SHA-256");
            if (h == null || !h.equals(huella(b, "SHA-256"))) throw new Exception("la copia no quedó igual");
        } catch (Exception e) { b.delete(); throw e; }
        b.setLastModified(fecha);
        if (!a.delete()) { b.delete(); throw new Exception("Android no dejó moverlo"); }
    }

    /** Vacía la papelera: todo, o solo lo que ya cumplió los 30 días. Esto sí es para siempre. */
    synchronized JSONObject vaciar(boolean todo) throws Exception {
        long limite = System.currentTimeMillis() - 30L * 86400000L, peso = 0; int n = 0;
        List<Long> fuera = new ArrayList<>();
        for (int i = 0; i < cambios.lista().length(); i++) {
            JSONObject k = cambios.lista().getJSONObject(i);
            if (!k.optString("tipo").equals("archivo") || (!todo && k.optLong("cuando") > limite)) continue;
            File f = new File(k.optString("en"));
            if (!f.exists() || f.delete()) { fuera.add(k.getLong("id")); peso += k.optLong("peso"); n++; }
        }
        cambios.quitar(fuera);
        return new JSONObject().put("bien", n).put("peso", peso);
    }
}
