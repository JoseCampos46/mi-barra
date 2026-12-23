package co.jose.chpcormus;

import android.content.Context;
import android.media.MediaScannerConnection;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;

/** Guardar lo que usted escoja, en M4A (liviano), en Música/ChpCorMus (una sola copia).
 *  Después le avisa al celular para que salga en Audio, WhatsApp y los reproductores. */
public final class Exportar {
    private Exportar() { }

    public static File carpeta() {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "ChpCorMus");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** La carpeta vieja (v1.1 y v1.2), para seguir mostrando lo que ya guardó allá. */
    public static File carpetaVieja() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpCorMus/Guardados"); }
    public static java.util.List<File> todo() {
        java.util.List<File> r = new java.util.ArrayList<>();
        for (File d : new File[]{carpeta(), carpetaVieja()}) { File[] fs = d.listFiles((dd, n) -> n.toLowerCase().endsWith(".m4a")); if (fs != null) java.util.Collections.addAll(r, fs); }
        java.util.Collections.sort(r, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return r;
    }

    /** Al terminar Alex: deja las dos pistas en Música › ChpCorMus, listas para el gestor de archivos. */
    public static void entregar(Context c, String ruta) {
        try {
            File d = Biblioteca.carpetaDe(ruta); String base = Biblioteca.nombreDe(ruta);
            String[][] par = {{"pista.m4a", base + " (sin voz).m4a"}, {"voz.m4a", base + " (solo voz).m4a"}};
            for (String[] x : par) {
                File o = new File(d, x[0]), dst = new File(carpeta(), x[1]);
                if (!o.exists()) continue;
                try (java.io.FileInputStream in = new java.io.FileInputStream(o); FileOutputStream out = new FileOutputStream(dst)) {
                    byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) out.write(b, 0, k);
                }
                avisar(c, dst);
            }
        } catch (Exception e) { Registro.anotar(c, "No pude dejar las pistas en Música", e); }
    }

    /** Peso aproximado en MB. */
    public static double megas(double seg, int kbps) { return seg * kbps / 8.0 / 1024.0; }

    public static File libre(String nombre, String ext) {
        String base = Biblioteca.limpio(nombre);
        File f = new File(carpeta(), base + "." + ext); int k = 2;
        while (f.exists()) f = new File(carpeta(), base + " (" + (k++) + ")." + ext);
        return f;
    }

    /** Guarda [ini,fin) en M4A (el formato más liviano de todas sus apps de sonido). */
    public static File guardar(Context c, short[] L, short[] R, int ini, int fin, String nombre, int kbps, Codificador.Avance av) throws Exception {
        File f = libre(nombre, "m4a");
        final int[] pos = {ini};
        Codificador.guardar((l, r, max) -> {
            int k = Math.min(max, fin - pos[0]);
            for (int i = 0; i < k; i++) { l[i] = L[pos[0] + i] / 32768f; r[i] = R[pos[0] + i] / 32768f; }
            pos[0] += k; return k;
        }, fin - ini, f, kbps, av);
        avisar(c, f);
        return f;
    }

    /** Que el celular sepa que hay un archivo nuevo (sale en Audio y en WhatsApp). */
    public static void avisar(Context c, File f) {
        try { MediaScannerConnection.scanFile(c.getApplicationContext(), new String[]{f.getAbsolutePath()}, null, null); } catch (Exception ignored) { }
    }

    /** Lo de Alex queda escondido (no sale en Audio). */
    public static void esconder(File carpeta) {
        try { File n = new File(carpeta, ".nomedia"); if (!n.exists()) new FileOutputStream(n).close(); } catch (Exception ignored) { }
    }
}
