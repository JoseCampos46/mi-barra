package co.jose.chpcormus;

import android.app.Activity;

import java.io.File;

/** Corre la descarga de la IA y el análisis en otro hilo y avisa a la pantalla. */
public class Trabajo {
    public interface Fin { void listo(File carpeta, Exception error); }
    volatile boolean cancelado = false;
    public void cancelar() { cancelado = true; }

    public void analizar(Activity a, String ruta, Progreso pv, Fin fin) {
        new Thread(() -> {
            File d = null; Exception err = null;
            try {
                if (!IA.lista(a)) {
                    a.runOnUiThread(() -> pv.ir(0, "Descargando la IA (54 MB, una sola vez)…"));
                    IA.descargar(a, new IA.Avance() {
                        public void pct(int p, long b) { a.runOnUiThread(() -> pv.ir(0, "Descargando la IA: " + p + " %  (" + (b >> 20) + " de 54 MB)")); }
                        public boolean cancelado() { return cancelado; }
                    });
                }
                d = Corazon.analizar(a, ruta, new Mdx.Avance() {
                    int ult = -1; String uq = "";
                    public void pct(int p, String q) { if (p != ult || !q.equals(uq)) { ult = p; uq = q; a.runOnUiThread(() -> pv.ir(p, q)); } }
                    public boolean cancelado() { return cancelado; }
                });
            } catch (InterruptedException e) { err = new Exception("Cancelado"); }
            catch (OutOfMemoryError e) { err = new Exception("El celular se quedó sin memoria con esta canción. Cierre otras apps e intente otra vez."); }
            catch (Exception e) { err = e; }
            final File fd = d; final Exception fe = err;
            System.gc();
            a.runOnUiThread(() -> fin.listo(fd, fe));
        }, "AlexEscucha").start();
    }
}
