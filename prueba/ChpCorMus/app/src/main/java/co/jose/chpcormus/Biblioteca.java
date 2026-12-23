package co.jose.chpcormus;

import android.os.Environment;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dónde vive lo que Alex aprende de cada canción: Descargas/MiBarra/ChpCorMus/<canción>/
 *  pista.m4a (sin voz), voz.m4a (solo la voz) y alex.json (notas, acordes, ritmo, partes...).
 *  Todas las apps de música (ChpViento, ChpRemix, ChpDj, ChpVideo...) leen de aquí. */
public final class Biblioteca {
    private Biblioteca() { }

    public static File carpeta() {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpCorMus");
        if (!d.exists()) d.mkdirs();
        return d;
    }
    public static String limpio(String s) {
        String x = s.replaceAll("[^A-Za-z0-9 ÁÉÍÓÚáéíóúÑñÜü_.-]", "").trim();
        if (x.isEmpty()) x = "Cancion";
        if (x.length() > 60) x = x.substring(0, 60).trim();
        return x;
    }
    public static String nombreDe(String ruta) {
        String n = new File(ruta).getName(); int p = n.lastIndexOf('.');
        return limpio(p > 0 ? n.substring(0, p) : n);
    }
    public static File carpetaDe(String ruta) { return new File(carpeta(), nombreDe(ruta)); }

    /** ¿Alex debe separarla sola al abrirla? No a lo que ya es resultado (sin voz / solo voz) ni a lo guardado. */
    public static boolean separable(String ruta) {
        if (ruta == null) return false;
        File f = new File(ruta); String n = f.getName().toLowerCase();
        if (n.contains("(sin voz)") || n.contains("(solo voz)") || n.contains("(pedazo)")) return false;
        String p = f.getAbsolutePath();
        if (p.startsWith(Exportar.carpeta().getAbsolutePath()) || p.startsWith(Exportar.carpetaVieja().getAbsolutePath()) || p.startsWith(carpeta().getAbsolutePath())) return false;
        return f.length() > 200_000;
    }

    /** ¿Ya la analizó Alex? (mismo archivo, mismo tamaño) */
    public static boolean lista(String ruta) {
        File d = carpetaDe(ruta), j = new File(d, "alex.json");
        if (!j.exists() || !new File(d, "pista.m4a").exists()) return false;
        try {
            JSONObject o = leer(j);
            long t = new File(ruta).length();
            return o.optLong("tamano", -1) == t || t == 0;
        } catch (Exception e) { return false; }
    }

    /** v2.0: ¿ya tiene los seis instrumentos aparte? */
    public static boolean lista6(String ruta) { return lista(ruta) && Seis6.completas(carpetaDe(ruta), ruta); }

    public static List<File> canciones() {
        File[] fs = carpeta().listFiles(f -> f.isDirectory() && new File(f, "alex.json").exists());
        if (fs == null) return new ArrayList<>();
        Arrays.sort(fs, (a, b) -> Long.compare(new File(b, "alex.json").lastModified(), new File(a, "alex.json").lastModified()));
        return new ArrayList<>(Arrays.asList(fs));
    }

    public static JSONObject leer(File f) throws Exception {
        byte[] b = new byte[(int) f.length()]; int k = 0;
        try (FileInputStream is = new FileInputStream(f)) { while (k < b.length) { int r = is.read(b, k, b.length - k); if (r < 0) break; k += r; } }
        return new JSONObject(new String(b, 0, k, "UTF-8"));
    }
    public static void escribir(File f, JSONObject o) throws Exception {
        try (FileOutputStream os = new FileOutputStream(f)) { os.write(o.toString().getBytes("UTF-8")); }
    }
    public static void borrar(File d) {
        File[] fs = d.listFiles(); if (fs != null) for (File f : fs) { if (f.isDirectory()) borrar(f); else f.delete(); } d.delete();
    }
}
