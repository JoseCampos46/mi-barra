package co.jose.chpdiscoteca;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URLEncoder;

/** La carátula que trae el archivo; si no trae, un disco de color con la inicial. */
public class Caratulas {
    static final int[] COLORES = {0xFF185FA5, 0xFF0F6E56, 0xFF993C1D, 0xFF993556, 0xFF534AB7, 0xFF854F0B, 0xFF3B6D11, 0xFFA32D2D};

    public static Bitmap de(Context c, Cancion x, int lado) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(c, Biblioteca.uri(x));
            byte[] b = r.getEmbeddedPicture();
            if (b != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(b, 0, b.length, o);
                o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / lado);
                o.inJustDecodeBounds = false;
                Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length, o);
                if (m != null) {
                    int l = Math.min(m.getWidth(), m.getHeight());
                    return Bitmap.createScaledBitmap(Bitmap.createBitmap(m, (m.getWidth() - l) / 2, (m.getHeight() - l) / 2, l, l), lado, lado, true);
                }
            }
        } catch (Throwable ignored) {
        } finally { try { r.release(); } catch (Throwable ignored) { } }
        File f = archivo(c, x);
        if (f.length() > 0) { Bitmap m = BitmapFactory.decodeFile(f.getPath()); if (m != null) { int l = Math.min(m.getWidth(), m.getHeight()); return Bitmap.createScaledBitmap(Bitmap.createBitmap(m, (m.getWidth() - l) / 2, (m.getHeight() - l) / 2, l, l), lado, lado, true); } }
        return dibujada(x, lado);
    }

    // ------------------------------------------------ la foto del disco, en internet (gratis y sin clave)

    /** Sube cada vez que llega una foto nueva, para que la pantalla se pinte otra vez. */
    public static volatile int cambios;
    static File archivo(Context c, Cancion x) { File d = new File(c.getFilesDir(), "caratulas"); d.mkdirs(); return new File(d, Integer.toHexString((Ritmos.limpio(x.artista) + "|" + Ritmos.limpio(x.titulo)).hashCode()) + ".jpg"); }

    static boolean trae(Context c, Cancion x) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(c, Biblioteca.uri(x)); return r.getEmbeddedPicture() != null; } catch (Throwable e) { return true; } finally { try { r.release(); } catch (Throwable ignored) { } }
    }
    /** Mientras suena: solo con Wi-Fi, solo si el disco no trae foto, y una sola vez por canción. */
    public static boolean buscarSola(Context c, Cancion x) {
        if (!Datos.si(c, "caratulas", true) || x.artista.isEmpty() || archivo(c, x).exists()) return false;
        android.net.ConnectivityManager n = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (n == null || n.isActiveNetworkMetered() || n.getActiveNetwork() == null || trae(c, x)) return false;
        try { return buscar(c, x); } catch (Exception e) { return false; }
    }
    /** true si encontró la foto. */
    public static boolean buscar(Context c, Cancion x) throws Exception {
        JSONArray a = new JSONObject(new String(Letras.bajar("https://itunes.apple.com/search?media=music&entity=song&limit=15&country=CO&term=" + URLEncoder.encode(x.artista + " " + x.titulo, "UTF-8")), "UTF-8")).getJSONArray("results");
        String t = Ritmos.limpio(x.titulo), q = Ritmos.limpio(x.artista), de = null;
        for (int v = 0; v < 2 && de == null; v++) for (int i = 0; i < a.length() && de == null; i++) {
            JSONObject o = a.getJSONObject(i);
            String art = Ritmos.limpio(o.optString("artistName")), tit = Ritmos.limpio(o.optString("trackName"));
            if (!q.isEmpty() && !art.contains(q) && !q.contains(art)) continue;
            if (v == 0 ? tit.startsWith(t) || t.startsWith(tit) : tit.contains(t) || t.contains(tit)) de = o.optString("artworkUrl100");
        }
        File f = archivo(c, x);
        if (de == null || de.isEmpty()) { new FileOutputStream(f).close(); return false; }     // vacío: ya se buscó y no hay
        byte[] b = Letras.bajar(de.replace("100x100", "600x600"));
        Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length);
        if (m == null) return false;
        try (FileOutputStream o = new FileOutputStream(f)) { m.compress(Bitmap.CompressFormat.JPEG, 82, o); }
        cambios++;
        return true;
    }

    static Bitmap dibujada(Cancion x, int l) {
        Bitmap m = Bitmap.createBitmap(l, l, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        String n = x.artista.isEmpty() ? x.titulo : x.artista;
        int col = COLORES[Math.abs(Ritmos.limpio(n).hashCode() % COLORES.length)];
        k.drawColor(col);
        p.setColor(0xFF141414);
        k.drawCircle(l / 2f, l / 2f, l * 0.42f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(l * 0.004f);
        p.setColor(0xFF3A3A3A);
        for (float r = 0.21f; r < 0.41f; r += 0.022f) k.drawCircle(l / 2f, l / 2f, l * r, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        k.drawCircle(l / 2f, l / 2f, l * 0.17f, p);
        p.setColor(col);
        p.setTextSize(l * 0.2f);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        k.drawText(n.isEmpty() ? "♪" : n.substring(0, 1).toUpperCase(), l / 2f, l * 0.572f, p);
        return m;
    }

    /** Color parejo de la carátula, oscurecido para que las letras blancas se lean. */
    public static int fondo(Bitmap m) {
        // manda el color de los bordes, que es lo que toca con el fondo
        long r = 0, g = 0, b = 0, n = 0;
        int l = m.getWidth(), paso = Math.max(1, l / 40);
        for (int i = 0; i < l; i += paso) for (int j : new int[]{l / 50, l - 1 - l / 50}) for (int c : new int[]{m.getPixel(i, j), m.getPixel(j, i)}) { r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++; }
        float[] h = new float[3];
        Color.RGBToHSV((int) (r / n), (int) (g / n), (int) (b / n), h);
        h[1] = Math.min(1, h[1] * 1.1f);
        h[2] = Math.min(0.34f, Math.max(0.16f, h[2] * 0.55f));
        return Color.HSVToColor(h);
    }
}
