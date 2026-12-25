package com.chepe.chppdf;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Guarda en Descargas/ChpPdf. Si ya hay uno con ese nombre hecho por la app, lo reemplaza. */
final class Guardados {
    static void copiar(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }
    static void copiar(File de, File a) throws IOException {
        try (InputStream i = new FileInputStream(de); OutputStream o = new FileOutputStream(a)) { copiar(i, o); }
    }

    /** Devuelve la dirección que ve José: Descargas/… */
    static String enDescargas(Context c, String sub, String nombre, String mime, InputStream datos) throws IOException {
        if (Build.VERSION.SDK_INT < 29) {
            File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), sub);
            if (!d.exists()) d.mkdirs();
            try (OutputStream o = new FileOutputStream(new File(d, nombre))) { copiar(datos, o); }
            return "Descargas/" + sub + "/" + nombre;
        }
        String rel = Environment.DIRECTORY_DOWNLOADS + "/" + sub + "/";
        Uri base = MediaStore.Downloads.EXTERNAL_CONTENT_URI, u = null; OutputStream os = null;
        try (Cursor q = c.getContentResolver().query(base, new String[]{MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[]{nombre, rel}, null)) {
            if (q != null && q.moveToFirst()) {
                u = ContentUris.withAppendedId(base, q.getLong(0));
                try { os = c.getContentResolver().openOutputStream(u, "wt"); } catch (Exception e) { os = null; }
            }
        }
        if (os == null) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, nombre); v.put(MediaStore.MediaColumns.MIME_TYPE, mime); v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
            u = c.getContentResolver().insert(base, v);
            if (u == null) throw new IOException("sin permiso de Descargas");
            os = c.getContentResolver().openOutputStream(u);
        }
        try (OutputStream o = os) { copiar(datos, o); }
        String real = nombre;
        try (Cursor q = c.getContentResolver().query(u, new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) { if (q != null && q.moveToFirst()) real = q.getString(0); }
        return "Descargas/" + sub + "/" + real;
    }
}
