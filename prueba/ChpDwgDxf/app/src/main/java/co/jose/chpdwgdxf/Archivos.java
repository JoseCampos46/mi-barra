package co.jose.chpdwgdxf;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Busca los DWG en todo el celular y dice a qué carpeta va cada convertido. */
final class Archivos {
    private Archivos() { }

    static File salida() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpDwgDxf"); }

    private static List<File> rs;
    static synchronized List<File> raices(Context c) { if (rs == null) rs = mirar(c); return rs; }
    private static List<File> mirar(Context c) {
        List<File> l = new ArrayList<>(); l.add(Environment.getExternalStorageDirectory());
        for (File f : c.getExternalFilesDirs(null)) if (f != null) { String p = f.getPath(); int i = p.indexOf("/Android/"); if (i > 0) { File r = new File(p.substring(0, i)); if (!l.contains(r) && r.canRead()) l.add(r); } }
        return l;
    }

    /** Carpeta → sus DWG, ordenadas por nombre. */
    static Map<File, List<File>> buscar(Context c) {
        rs = null; Map<File, List<File>> m = new TreeMap<>(); for (File r : raices(c)) entrar(r, m, 0); return m;
    }

    private static void entrar(File d, Map<File, List<File>> m, int hondo) {
        if (hondo > 14 || d.getName().startsWith(".") || d.getPath().matches(".*/Android/(data|obb)") || d.equals(salida())) return;
        File[] l = d.listFiles(); if (l == null) return; java.util.Arrays.sort(l); List<File> x = null;
        for (File f : l) if (f.isDirectory()) entrar(f, m, hondo + 1); else if (f.getName().toLowerCase().endsWith(".dwg") && f.length() > 100) { if (x == null) x = new ArrayList<>(); x.add(f); }
        if (x != null) m.put(d, x);
    }

    /** Dónde queda lo convertido: el mismo árbol de carpetas, dentro de Descargas/MiBarra/ChpDwgDxf. */
    static File destino(Context c, File carpeta) {
        String p = carpeta.getPath();
        for (File r : raices(c)) if (p.startsWith(r.getPath())) { p = p.substring(r.getPath().length()); break; }
        p = p.replaceAll("^/+", "").replaceAll("^Download(/|$)", ""); return p.isEmpty() ? salida() : new File(salida(), p);
    }

    /** v1.3 · Los planos de taller en «Planos» y los perfiles en «Perfiles». */
    static File destino(Context c, File carpeta, int modo) { String s = modo == Motor.PLANO ? "Planos" : "Perfiles", a = salida().getPath(), p = carpeta.getPath().startsWith(c.getCacheDir().getPath()) ? a : destino(c, carpeta).getPath(); return new File(salida(), s + p.substring(a.length())); }

    static String corto(Context c, File carpeta) {
        String p = carpeta.getPath(), r0 = Environment.getExternalStorageDirectory().getPath();
        if (p.startsWith(r0)) p = p.substring(r0.length()); else p = p.replaceFirst("^/storage/[^/]+", "Tarjeta");
        p = p.replaceAll("^/+", "").replaceAll("^Download", "Descargas"); return p.isEmpty() ? "Memoria del celular" : p;
    }
}
