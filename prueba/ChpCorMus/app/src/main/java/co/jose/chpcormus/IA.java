package co.jose.chpcormus;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** La IA que separa la voz: se descarga UNA sola vez (54 MB) y queda guardada en el celular.
 *  Primero se busca en el GitHub de Jose (mi-barra) y, si no está, en el original de UVR. */
public final class IA {
    private IA() { }
    public static final long TAMANO = 66762490L, TAMANO6 = 56835345L;
    static final String[] FUENTES6 = {
            "https://github.com/JoseCampos46/mi-barra/releases/download/chpcormus-ia/seis.onnx",
            "https://huggingface.co/Andremi/audioweb-models/resolve/main/demucs_htdemucs_6s_s39_fp16w_ca.onnx"};
    static final String[] FUENTES = {
            "https://github.com/JoseCampos46/mi-barra/releases/download/chpcormus-ia/voc_ft.onnx",
            "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Voc_FT.onnx"};

    public interface Avance { void pct(int p, long bytes); boolean cancelado(); }

    public static File archivo(Context c) { return new File(c.getFilesDir(), "voc_ft.onnx"); }
    public static File archivo6(Context c) { return new File(c.getFilesDir(), "seis.onnx"); }
    /** ¿Está el cerebro de las seis partes? (el que se usa siempre desde la v2.0) */
    public static boolean lista(Context c) { File f = archivo6(c); return f.exists() && f.length() == TAMANO6; }
    /** ¿Está el cerebro de antes, el de solo voz y música? */
    public static boolean listaVoz(Context c) { File f = archivo(c); return f.exists() && f.length() == TAMANO; }

    public static void descargar(Context c, Avance av) throws Exception { bajarla(archivo6(c), FUENTES6, TAMANO6, av); }
    public static void descargarVoz(Context c, Avance av) throws Exception { bajarla(archivo(c), FUENTES, TAMANO, av); }

    static synchronized void bajarla(File dest, String[] fuentes, long tamano, Avance av) throws Exception {
        if (dest.exists() && dest.length() == tamano) return;
        File tmp = new File(dest.getPath() + ".tmp");
        Exception ultimo = null;
        for (String u : fuentes) {
            for (int intento = 0; intento < 2; intento++) {
                try { bajar(u, tmp, tamano, av); }
                catch (InterruptedException e) { tmp.delete(); throw e; }
                catch (Exception e) { ultimo = e; continue; }
                if (tmp.length() == tamano) { if (dest.exists()) dest.delete(); if (!tmp.renameTo(dest)) throw new Exception("No se pudo guardar la IA"); return; }
                ultimo = new Exception("La descarga quedó incompleta");
            }
        }
        tmp.delete();
        throw new Exception("No se pudo descargar la IA. Revise el internet e intente otra vez." + (ultimo != null ? "\n(" + ultimo.getMessage() + ")" : ""));
    }

    static void bajar(String url, File tmp, long tamano, Avance av) throws Exception {
        String u = url;
        HttpURLConnection con = null;
        for (int r = 0; r < 6; r++) {   // seguir redirecciones (GitHub manda a otro servidor)
            con = (HttpURLConnection) new URL(u).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(20000); con.setReadTimeout(30000);
            con.setRequestProperty("User-Agent", "ChpCorMus");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) { u = con.getHeaderField("Location"); con.disconnect(); continue; }
            if (code != 200) { con.disconnect(); throw new Exception("Servidor respondió " + code); }
            break;
        }
        try (InputStream in = con.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] b = new byte[1 << 16]; long tot = 0; int k, ult = -1;
            while ((k = in.read(b)) > 0) {
                if (av != null && av.cancelado()) throw new InterruptedException();
                out.write(b, 0, k); tot += k;
                int p = (int) (tot * 100 / tamano);
                if (av != null && p != ult) { ult = p; av.pct(p, tot); }
            }
        } finally { con.disconnect(); }
    }
}
