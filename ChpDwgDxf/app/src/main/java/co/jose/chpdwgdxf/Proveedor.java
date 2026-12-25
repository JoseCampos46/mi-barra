package co.jose.chpdwgdxf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Le presta un DXF convertido a ChpWork (solo lectura, y solo .dxf). */
public class Proveedor extends ContentProvider {
    static Uri de(File f) { return new Uri.Builder().scheme("content").authority("co.jose.chpdwgdxf.archivos").path(f.getPath()).build(); }

    private File archivo(Uri u) throws FileNotFoundException {
        try {
            File f = new File(u.getPath()).getCanonicalFile(); String p = f.getPath(), a = Archivos.salida().getCanonicalPath() + "/", b = new File(getContext().getCacheDir(), "recibido").getCanonicalPath() + "/";
            if (p.toLowerCase().endsWith(".dxf") && (p.startsWith(a) || p.startsWith(b)) && f.isFile()) return f;
        } catch (java.io.IOException ignored) { }
        throw new FileNotFoundException();
    }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String m) throws FileNotFoundException { return ParcelFileDescriptor.open(archivo(u), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { try { File f = archivo(u); MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}); c.addRow(new Object[]{f.getName(), f.length()}); return c; } catch (Exception e) { return null; } }
    @Override public String getType(Uri u) { return "application/dxf"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
