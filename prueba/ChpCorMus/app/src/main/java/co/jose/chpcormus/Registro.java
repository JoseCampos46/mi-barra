package co.jose.chpcormus;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Anota en un archivo de texto qué pasó cuando algo falla, para que Claude lo pueda ver.
 *  Queda en Descargas › MiBarra › ChpCorMus › que_paso.txt */
public final class Registro {
    private Registro() { }

    public static File archivo() { return new File(Biblioteca.carpeta(), "que_paso.txt"); }

    public static synchronized void anotar(Context c, String que, Throwable e) {
        try {
            File f = archivo();
            if (f.length() > 200_000) f.delete();
            try (PrintWriter w = new PrintWriter(new FileWriter(f, true))) {
                w.println("==== " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date()) + "  ChpCorMus " + MainActivity.VERSION
                        + "  Android " + android.os.Build.VERSION.RELEASE + "  " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
                w.println(que);
                if (e != null) { StringWriter sw = new StringWriter(); e.printStackTrace(new PrintWriter(sw)); w.println(sw); }
            }
        } catch (Throwable ignored) { }
    }

    /** Si la app se cae por cualquier cosa, que quede anotado. */
    public static void vigilar(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        if (antes instanceof Vigia) return;
        Thread.setDefaultUncaughtExceptionHandler(new Vigia(app, antes));
    }
    static final class Vigia implements Thread.UncaughtExceptionHandler {
        final Context c; final Thread.UncaughtExceptionHandler antes;
        Vigia(Context c, Thread.UncaughtExceptionHandler a) { this.c = c; antes = a; }
        public void uncaughtException(Thread t, Throwable e) {
            anotar(c, "La app se cerró sola (hilo " + t.getName() + ")", e);
            if (antes != null) antes.uncaughtException(t, e);
        }
    }

    public static String leer() {
        File f = archivo(); if (!f.exists()) return "";
        try { byte[] b = new byte[(int) Math.min(f.length(), 6000)]; try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(f, "r")) { r.seek(Math.max(0, f.length() - b.length)); r.readFully(b); } return new String(b, "UTF-8"); }
        catch (Exception e) { return ""; }
    }
}
