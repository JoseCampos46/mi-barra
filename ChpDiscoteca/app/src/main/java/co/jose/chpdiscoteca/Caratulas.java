package co.jose.chpdiscoteca;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;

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
        return dibujada(x, lado);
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
