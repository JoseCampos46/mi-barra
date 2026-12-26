package co.jose.chpbuscar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** La imagen pequeña de cada foto y de cada video, y cuánto dura un video o un disco. Queda guardada para la próxima vez. */
final class Foto {
    private static final int W = 320;
    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(24 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private static final Map<String, String> dura = new ConcurrentHashMap<>();
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor ex = new ThreadPoolExecutor(2, 2, 8, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() { @Override public boolean offer(Runnable r) { return offerFirst(r); } }, r -> { Thread t = new Thread(r, "foto"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    static { ex.allowCoreThreadTimeOut(true); }
    private Foto() { }

    private static String clave(Todo.Uno u) { return u.f.getPath() + "|" + u.peso + "|" + u.fecha; }

    /** alla: qué hacer si no se pudo sacar la imagen. */
    static void poner(Context c, ImageView v, TextView tiempo, Todo.Uno u, Runnable falla) {
        String k = clave(u); v.setTag(k); Bitmap b = mem.get(k); String d = dura.get(k); if (tiempo != null) { tiempo.setTag(k); tiempo.setText(d == null ? "" : d); } v.setImageBitmap(b); boolean video = u.tipo == Todo.VIDEO;
        if (b != null && (!video || d != null)) return; Context a = c.getApplicationContext();
        ex.execute(() -> {
            if (!k.equals(v.getTag())) return; Bitmap x = mem.get(k); File g = new File(a.getCacheDir(), "fotos/" + Integer.toHexString(k.hashCode()) + "_" + k.length() + ".jpg"); String t = d;
            try {
                if (x == null && g.exists()) x = BitmapFactory.decodeFile(g.getPath()); boolean nueva = x == null;
                if (video && (t == null || x == null)) { MediaMetadataRetriever m = new MediaMetadataRetriever(); try { m.setDataSource(u.f.getPath()); t = tiempo(m); if (x == null) x = chica(m.getFrameAtTime(1000000)); } finally { m.release(); } }
                else if (x == null) x = foto(u.f);
                if (nueva && x != null) { g.getParentFile().mkdirs(); try (FileOutputStream o = new FileOutputStream(g)) { x.compress(Bitmap.CompressFormat.JPEG, 82, o); } }
            } catch (Throwable ignored) { }
            if (t != null) dura.put(k, t); if (x != null) mem.put(k, x); Bitmap y = x; String z = t;
            ui.post(() -> { if (!k.equals(v.getTag())) return; if (y != null) v.setImageBitmap(y); else falla.run(); if (tiempo != null && z != null) tiempo.setText(z); });
        });
    }

    static void duracion(TextView v, Todo.Uno u) {
        String k = clave(u), d = dura.get(k); v.setTag(k); v.setText(d == null ? "" : d); if (d != null) return;
        ex.execute(() -> { if (!k.equals(v.getTag())) return; String t = ""; try { MediaMetadataRetriever m = new MediaMetadataRetriever(); try { m.setDataSource(u.f.getPath()); t = tiempo(m); } finally { m.release(); } } catch (Throwable ignored) { } String z = t; dura.put(k, z); ui.post(() -> { if (k.equals(v.getTag())) v.setText(z); }); });
    }

    private static String tiempo(MediaMetadataRetriever m) { String s = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION); if (s == null) return ""; long n = Math.round(Long.parseLong(s) / 1000.0); return n >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", n / 3600, n / 60 % 60, n % 60) : String.format(Locale.US, "%d:%02d", n / 60, n % 60); }

    private static Bitmap chica(Bitmap b) { if (b == null) return null; float e = W / (float) Math.min(b.getWidth(), b.getHeight()); return e >= 1 ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * e)), Math.max(1, Math.round(b.getHeight() * e)), true); }

    private static Bitmap foto(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); if (o.outWidth <= 0) return null;
        int s = 1; while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= W) s *= 2; o = new BitmapFactory.Options(); o.inSampleSize = s; Bitmap b = chica(BitmapFactory.decodeFile(f.getPath(), o)); if (b == null) return null;
        int g = 0; try { int r = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); g = r == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : r == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : r == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0; } catch (Exception ignored) { }
        if (g != 0) { Matrix m = new Matrix(); m.postRotate(g); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
        if (b.hasAlpha()) { Bitmap w = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.RGB_565); android.graphics.Canvas c = new android.graphics.Canvas(w); c.drawColor(0xFFFFFFFF); c.drawBitmap(b, 0, 0, null); b = w; }
        return b;
    }
}
