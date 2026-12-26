package co.jose.chpwindows;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/** Le presta a otra app el archivo que usted tocó en el Explorador (solo ese, y solo a esa app). */
public class Proveedor extends ContentProvider {
    static Uri de(File f) { return new Uri.Builder().scheme("content").authority("co.jose.chpwindows.archivos").path(f.getPath()).build(); }

    static String ext(String n) { int k = n.lastIndexOf('.'); return k < 0 ? "" : n.substring(k + 1).toLowerCase(Locale.ROOT); }

    static String tipo(String n) {
        String e = ext(n);
        switch (e) {
            case "dxf": return "application/dxf";
            case "chpdraw": case "chpshow": case "chpproy": case "chpobra": return "application/json";
            case "xlsx": return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "docx": return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "csv": return "text/csv";
            case "apk": return "application/vnd.android.package-archive";
            case "m4a": return "audio/mp4";
        }
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        return m == null ? "application/octet-stream" : m;
    }

    private File archivo(Uri u) throws FileNotFoundException {
        try {
            File f = new File(u.getPath()).getCanonicalFile();
            for (File d : new Archivos(getContext()).discos()) if (Archivos.dentro(d.getCanonicalFile(), f) && f.isFile()) return f;
        } catch (java.io.IOException ignored) { }
        throw new FileNotFoundException();
    }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String m) throws FileNotFoundException { return ParcelFileDescriptor.open(archivo(u), ParcelFileDescriptor.parseMode(m)); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        try {
            File f = archivo(u);
            String[] col = p == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : p;
            Object[] v = new Object[col.length];
            for (int i = 0; i < col.length; i++) v[i] = OpenableColumns.DISPLAY_NAME.equals(col[i]) ? f.getName() : OpenableColumns.SIZE.equals(col[i]) ? (Object) f.length() : null;
            MatrixCursor c = new MatrixCursor(col); c.addRow(v); return c;
        } catch (Exception e) { return null; }
    }
    @Override public String getType(Uri u) { return tipo(u.getPath()); }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
