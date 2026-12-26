package co.jose.chpbuscar;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Todo lo que hay en el celular: se revisa una sola vez, por detrás, mientras él ya está usando el buscador. */
public final class Todo {
    public static final int CARPETA = -1, OTRO = 0, IMAGEN = 1, AUDIO = 2, VIDEO = 3, DOCUMENTO = 4, DIBUJO = 5;

    public static final class Uno {
        public final File f; public final long peso, fecha; public final int tipo; final String ll;
        /** Solo en las carpetas: cuántas cosas tiene adentro (-1: Android no deja mirar). */
        int adentro;
        Uno(File f, long peso, long fecha, int tipo) { this.f = f; this.peso = peso; this.fecha = fecha; this.tipo = tipo; ll = llano(f.getName()); }
    }

    private static volatile List<Uno> archivos = new ArrayList<>(), carpetas = new ArrayList<>();
    private static volatile boolean listo, andando;
    private static volatile int van;
    private static final List<Runnable> esperan = new ArrayList<>();   // solo en el hilo de la pantalla
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private Todo() { }

    public static boolean listo() { return listo; }
    public static boolean andando() { return andando; }
    public static int van() { return van; }
    public static List<Uno> archivos() { return archivos; }
    public static List<Uno> carpetas() { return carpetas; }

    /** Avisa cuando termina. Si ya había una lista, se sigue usando mientras llega la nueva. */
    public static void leer(Context c, boolean otraVez, Runnable fin) {
        if (listo && !otraVez && !andando) { if (fin != null) fin.run(); return; }
        if (fin != null) esperan.add(fin); if (andando) return; andando = true; van = 0; Context a = c.getApplicationContext();
        Thread t = new Thread(() -> {
            List<Uno> x = new ArrayList<>(), d = new ArrayList<>();
            try { for (File r : raices(a)) entrar(r, x, d, 0); } finally {
                ui.post(() -> { archivos = x; carpetas = d; listo = true; andando = false; List<Runnable> l = new ArrayList<>(esperan); esperan.clear(); for (Runnable r : l) r.run(); });
            }
        }, "todo");
        t.start();
    }

    private static void entrar(File d, List<Uno> x, List<Uno> c, int hondo) {
        if (hondo > 16) return; File[] l = d.listFiles(); if (l == null) return;
        for (File f : l) {
            String n = f.getName(); if (n.startsWith(".")) continue;
            if (f.isDirectory()) { Uno u = new Uno(f, 0, 0, CARPETA); u.adentro = -2; c.add(u); if (d.getName().equals("Android") && (n.equals("data") || n.equals("obb"))) continue; entrar(f, x, c, hondo + 1); }
            else { x.add(new Uno(f, f.length(), f.lastModified(), tipo(n))); van++; }
        }
    }

    /** La memoria del celular y, si tiene, la tarjeta. */
    public static List<File> raices(Context c) {
        List<File> l = new ArrayList<>(); l.add(Environment.getExternalStorageDirectory());
        for (File f : c.getExternalFilesDirs(null)) if (f != null) { int i = f.getPath().indexOf("/Android/"); if (i > 0) { File r = new File(f.getPath().substring(0, i)); if (!l.contains(r) && r.canRead()) l.add(r); } }
        return l;
    }

    /** Lo que hay en una carpeta, de una vez y sin entrar a las de adentro. Primero las carpetas. */
    static List<Uno> en(File d) {
        List<Uno> c = new ArrayList<>(), a = new ArrayList<>(); File[] l = d.listFiles(); if (l == null) return null;
        for (File f : l) { if (f.getName().startsWith(".")) continue; if (f.isDirectory()) { Uno u = new Uno(f, 0, f.lastModified(), CARPETA); String[] q = f.list(); u.adentro = q == null ? -1 : 0; if (q != null) for (String s : q) if (!s.startsWith(".")) u.adentro++; c.add(u); } else a.add(new Uno(f, f.length(), f.lastModified(), tipo(f.getName()))); }
        c.addAll(a); return c;
    }

    public static int tipo(String n) {
        int i = n.lastIndexOf('.'); if (i < 0) return OTRO;
        switch (n.substring(i + 1).toLowerCase(Locale.ROOT)) {
            case "jpg": case "jpeg": case "png": case "webp": case "gif": case "bmp": case "heic": case "heif": return IMAGEN;
            case "mp3": case "m4a": case "aac": case "ogg": case "opus": case "wav": case "flac": case "amr": case "wma": case "mid": return AUDIO;
            case "mp4": case "mkv": case "webm": case "3gp": case "mov": case "avi": case "m4v": return VIDEO;
            case "pdf": case "doc": case "docx": case "xls": case "xlsx": case "ppt": case "pptx": case "txt": case "csv": case "rtf": case "odt": case "ods": case "epub": return DOCUMENTO;
            case "dwg": case "dxf": return DIBUJO;
            default: return OTRO;
        }
    }

    static String llano(String t) { return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", ""); }

    /** Todas las palabras tienen que estar en el nombre. Los que empiezan así van de primeros. */
    static List<Uno> con(List<Uno> l, String q, int tipo) {
        List<Uno> a = new ArrayList<>(), b = new ArrayList<>(); String todo = llano(q); if (todo.isEmpty()) return a; List<String> p = new ArrayList<>(); for (String s : q.trim().split("\\s+")) { s = llano(s); if (!s.isEmpty()) p.add(s); }
        for (Uno u : l) { if (tipo != 0 && u.tipo != tipo) continue; if (u.ll.startsWith(todo)) { a.add(u); continue; } boolean si = true; for (String s : p) if (!u.ll.contains(s)) { si = false; break; } if (si) b.add(u); }
        a.addAll(b); return a;
    }

    /** ALH-9 va antes que ALH-10. */
    public static final java.util.Comparator<String> NATURAL = (a, b) -> {
        int i = 0, j = 0; while (i < a.length() && j < b.length()) {
            char c = a.charAt(i), e = b.charAt(j);
            if (Character.isDigit(c) && Character.isDigit(e)) { int x = i, y = j; while (x < a.length() && Character.isDigit(a.charAt(x))) x++; while (y < b.length() && Character.isDigit(b.charAt(y))) y++; String m = a.substring(i, x).replaceFirst("^0+(?=.)", ""), n = b.substring(j, y).replaceFirst("^0+(?=.)", ""); int r = m.length() != n.length() ? m.length() - n.length() : m.compareTo(n); if (r != 0) return r; i = x; j = y; continue; }
            int r = Character.toLowerCase(c) - Character.toLowerCase(e); if (r != 0) return r; i++; j++;
        }
        int r = (a.length() - i) - (b.length() - j); return r != 0 ? r : a.compareTo(b);
    };
}
