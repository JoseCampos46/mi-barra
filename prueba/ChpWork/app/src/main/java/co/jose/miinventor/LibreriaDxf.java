package co.jose.miinventor;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.Escritor;
import co.jose.chpdxf.Lector;
import co.jose.chpdxf.Montaje;

/** v10 · La librería del INSERT: los DXF que dejó ChpDwg→Dxf. Guarda la lista y solo la busca de nuevo cuando él lo pide. */
final class LibreriaDxf {
    static final class Uno { String nombre, carpeta, uri; Uno(String n, String c, String u) { nombre = n; carpeta = c; uri = u; } }
    static final int PEDIR = 41;
    private final Context c; private final SharedPreferences pr; List<Uno> todos = new ArrayList<>(); boolean buscando;
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> mem = new LruCache<>(150);
    private static final ThreadPoolExecutor ex = new ThreadPoolExecutor(2, 2, 8, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() { @Override public boolean offer(Runnable r) { return offerFirst(r); } });
    static { ex.allowCoreThreadTimeOut(true); }

    LibreriaDxf(Context c, SharedPreferences pr) { this.c = c; this.pr = pr; try { for (String l : new String(leer(new FileInputStream(archivo())), StandardCharsets.UTF_8).split("\n")) { String[] q = l.split("\t"); if (q.length == 3) todos.add(new Uno(q[0], q[1], q[2])); } } catch (Exception ignored) { } }
    private File archivo() { return new File(c.getFilesDir(), "libreria_dxf.txt"); }
    private void guardarLista() { StringBuilder s = new StringBuilder(); for (Uno u : todos) s.append(u.nombre).append('\t').append(u.carpeta).append('\t').append(u.uri).append('\n'); try (FileOutputStream o = new FileOutputStream(archivo())) { o.write(s.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { } }

    Uri carpeta() { String s = pr.getString("lib", ""); if (s.isEmpty()) return null; for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) if (p.getUri().toString().equals(s) && p.isReadPermission()) return p.getUri(); return null; }
    static Intent pedir() { return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION).putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/MiBarra/ChpDwgDxf")); }
    void quedo(Uri u) { c.getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); pr.edit().putString("lib", u.toString()).apply(); }

    interface Fin { void listo(int cuantos); }
    void buscar(Fin f) {
        Uri t = carpeta(); if (t == null || buscando) return; buscando = true;
        new Thread(() -> { Map<String, Uno> m = new LinkedHashMap<>(); try { entrar(t, DocumentsContract.getTreeDocumentId(t), "", m, 0); } catch (Exception ignored) { } List<Uno> l = new ArrayList<>(m.values()); l.sort((a, b) -> natural(a.nombre, b.nombre));
            ui.post(() -> { buscando = false; for (Uno u : todos) if (u.carpeta.equals("Modificados") && !u.uri.contains("/tree/")) { boolean ya = false; for (Uno x : l) if (x.nombre.equalsIgnoreCase(u.nombre)) ya = true; if (!ya) l.add(u); } todos = l; guardarLista(); f.listo(l.size()); }); }).start();
    }
    private void entrar(Uri t, String id, String donde, Map<String, Uno> m, int hondo) {
        if (hondo > 10) return; List<String[]> hijas = new ArrayList<>();
        try (Cursor q = c.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(t, id), new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            while (q != null && q.moveToNext()) { String i = q.getString(0), n = q.getString(1); if (DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(2))) hijas.add(new String[]{i, n}); else if (n != null && n.toLowerCase().endsWith(".dxf")) { String b = n.substring(0, n.length() - 4), k = llano(b); if (!m.containsKey(k)) m.put(k, new Uno(b, donde, DocumentsContract.buildDocumentUriUsingTree(t, i).toString())); } }
        }
        for (String[] h : hijas) if (!h[1].equals("Planos completos")) entrar(t, h[0], donde.isEmpty() ? h[1] : donde + "/" + h[1], m, hondo + 1);
    }

    static String llano(String t) { return Alex2.normal(t).replaceAll("[^a-z0-9]+", ""); }
    static int natural(String a, String b) {
        int i = 0, j = 0; a = a.toLowerCase(); b = b.toLowerCase(); while (i < a.length() && j < b.length()) { char x = a.charAt(i), y = b.charAt(j); if (Character.isDigit(x) && Character.isDigit(y)) { int p = i, q = j; while (p < a.length() && Character.isDigit(a.charAt(p))) p++; while (q < b.length() && Character.isDigit(b.charAt(q))) q++; String m = a.substring(i, p).replaceFirst("^0+(?=.)", ""), n = b.substring(j, q).replaceFirst("^0+(?=.)", ""); int r = m.length() != n.length() ? m.length() - n.length() : m.compareTo(n); if (r != 0) return r; i = p; j = q; continue; } if (x != y) return x - y; i++; j++; } return (a.length() - i) - (b.length() - j);
    }

    /** «ALH-173» exacto primero; después los que empiezan así, y después los que lo tienen adentro (173). */
    List<Uno> hallar(String q) {
        String t = llano(q); if (t.isEmpty()) return new ArrayList<>(todos); List<Uno> a = new ArrayList<>(), b = new ArrayList<>(), d = new ArrayList<>(); String[] ps = q.trim().split("\\s+");
        for (Uno u : todos) { String n = llano(u.nombre); if (n.equals(t)) a.add(u); else if (n.startsWith(t) || (t.matches("\\d+") && n.replaceAll("^[a-z]+", "").equals(t))) b.add(u); else { boolean si = true; for (String p : ps) if (!n.contains(llano(p))) si = false; if (si || n.contains(t)) d.add(u); } }
        a.addAll(b); a.addAll(d); return a;
    }
    /** Uno solo sin duda, o null. */
    Uno exacto(String q) { String t = llano(q); for (Uno u : todos) if (llano(u.nombre).equals(t)) return u; List<Uno> l = hallar(q); return l.size() == 1 ? l.get(0) : null; }

    private static byte[] leer(InputStream in) throws Exception { try (InputStream z = in) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[32768]; int n; while ((n = z.read(b)) > 0) o.write(b, 0, n); return o.toByteArray(); } }
    Montaje abrir(Uno u) throws Exception { try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getContentResolver().openInputStream(Uri.parse(u.uri)), StandardCharsets.UTF_8))) { Montaje m = Lector.leer(r, u.nombre); if (m.piezas.isEmpty()) throw new Exception("no trae ninguna figura cerrada"); return m; } }

    void foto(ImageView v, Uno u) {
        v.setTag(u.uri); Bitmap b = mem.get(u.uri); v.setImageBitmap(b); if (b != null) return;
        ex.execute(() -> { if (!u.uri.equals(v.getTag())) return; Bitmap x = null; try { x = foto(abrir(u)); } catch (Throwable ignored) { } Bitmap y = x; if (y != null) mem.put(u.uri, y); ui.post(() -> { if (y != null && u.uri.equals(v.getTag())) v.setImageBitmap(y); }); });
    }
    static Bitmap foto(Montaje m) { int W = 260, H = 200; double[] k = m.caja(); double w = Math.max(0.1, k[2] - k[0]), h = Math.max(0.1, k[3] - k[1]), e = Math.min((W - 20) / w, (H - 20) / h); Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565); Canvas q = new Canvas(b); q.drawColor(Color.WHITE); Dibujo d = new Dibujo(); boolean s = m.solo(); d.borde = s ? 3 : 1.3f; d.fino = s ? 2.2f : 1; d.raya = s ? 1 : 0.5f; d.minimo = 24; d.pintar(q, m, e, W / 2.0 - (k[0] + k[2]) / 2 * e, H / 2.0 + (k[1] + k[3]) / 2 * e); return b; }

    boolean existe(String n) { String t = llano(n); for (Uno u : todos) if (llano(u.nombre).equals(t)) return true; return false; }
    /** PX-101 → PX-101-A, y si ya está, PX-101-B… */
    String propuesta(String n) { String b = n.replaceAll("-[A-Z]$", ""); for (char k = 'A'; k <= 'Z'; k++) if (!existe(b + "-" + k)) return b + "-" + k; return b + "-nuevo"; }

    /** Un perfil nuevo, siempre en archivo aparte: Descargas/MiBarra/ChpDwgDxf/Modificados. */
    void guardarNuevo(Bloque b) throws Exception {
        ContentValues v = new ContentValues(); v.put(MediaStore.MediaColumns.DISPLAY_NAME, b.nombre + ".dxf"); v.put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream"); v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpDwgDxf/Modificados");
        Uri u = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); if (u == null) throw new Exception("el celular no dejó guardar"); try (OutputStream o = c.getContentResolver().openOutputStream(u)) { o.write(Escritor.pieza(b).getBytes(StandardCharsets.UTF_8)); }
        todos.add(new Uno(b.nombre, "Modificados", u.toString())); Collections.sort(todos, (x, y) -> natural(x.nombre, y.nombre)); guardarLista();
    }
}
