package co.jose.chpchequeo;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Size;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

/**
 * ChpChequeo v1.0 — revisa el celular a fondo, limpia, protege y TODO se puede devolver.
 * No trabaja solo ni deja nada vigilando: únicamente hace algo cuando está abierta.
 * La pantalla es una página (chequeo.html); aquí va lo del celular.
 */
public class MainActivity extends Activity {
    WebView web;
    SharedPreferences prefs;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService trabajo = Executors.newSingleThreadExecutor();
    Cambios cambios; Archivos archivos; Apps apps; Proteger proteger;
    final Shizuku.OnRequestPermissionResultListener permisoShizuku = (codigo, r) -> volvio();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        vigilarFallas(this);
        prefs = getSharedPreferences("chpchequeo", MODE_PRIVATE);
        cambios = new Cambios(this); archivos = new Archivos(this, cambios); apps = new Apps(this, cambios); proteger = new Proteger(this, apps, cambios);
        getWindow().setStatusBarColor(Color.parseColor("#F2F2F7"));
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        try { Shizuku.addRequestPermissionResultListener(permisoShizuku); } catch (Throwable ignored) { }
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setTextZoom(prefs.getInt("zoom", 100));
        web.setBackgroundColor(Color.parseColor("#F2F2F7"));
        web.addJavascriptInterface(new Puente(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
                if (!"chp.local".equals(r.getUrl().getHost())) return null;
                byte[] d = null;
                try { d = "/icono".equals(r.getUrl().getPath()) ? icono(r.getUrl().getQueryParameter("p")) : mini(r.getUrl().getQueryParameter("p")); } catch (Throwable ignored) { }
                if (d == null) return new WebResourceResponse("image/png", null, 404, "no", null, new ByteArrayInputStream(new byte[0]));
                return new WebResourceResponse("image/png", null, new ByteArrayInputStream(d));
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/chequeo.html");
    }

    @Override protected void onResume() { super.onResume(); volvio(); }
    void volvio() { ui.post(() -> { if (web != null) web.evaluateJavascript("window.volvio&&volvio()", null); }); }

    @Override public void onBackPressed() {
        web.evaluateJavascript("window.atras?atras():false", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    @Override protected void onDestroy() {
        try { Shizuku.removeRequestPermissionResultListener(permisoShizuku); } catch (Throwable ignored) { }
        Partes.parar = true;
        trabajo.shutdown();
        web.destroy(); web = null;
        super.onDestroy();
    }

    private byte[] png(Bitmap b, boolean foto) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(foto ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 75, o);
        return o.toByteArray();
    }

    private byte[] icono(String p) throws Exception {
        Drawable d = getPackageManager().getApplicationIcon(getPackageManager().getApplicationInfo(p, PackageManager.MATCH_UNINSTALLED_PACKAGES | PackageManager.MATCH_DISABLED_COMPONENTS));
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 96, 96); d.draw(new Canvas(b));
        return png(b, false);
    }

    private byte[] mini(String ruta) throws Exception {
        File f = new File(ruta); Size z = new Size(160, 160);
        int t = Archivos.tipo(f.getName().replaceFirst("^\\d+_", ""));
        if (t == 0) return png(ThumbnailUtils.createImageThumbnail(f, z, null), true);
        if (t == 1) return png(ThumbnailUtils.createVideoThumbnail(f, z, null), true);
        return null;
    }

    // ============================================================ el puente con la página

    boolean todosArchivos() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    class Puente {
        @JavascriptInterface public String version() { return version0(MainActivity.this); }
        @JavascriptInterface public String leer(String k) { return prefs.getString("w_" + k, ""); }
        @JavascriptInterface public void guardar(String k, String v) { prefs.edit().putString("w_" + k, v).apply(); }
        @JavascriptInterface public void parar() { Partes.parar = true; }
        @JavascriptInterface public void zoom(int z) { prefs.edit().putInt("zoom", z).apply(); ui.post(() -> web.getSettings().setTextZoom(z)); }
        @JavascriptInterface public int zoomAhora() { return prefs.getInt("zoom", 100); }
        @JavascriptInterface public void aviso(String t) { ui.post(() -> Toast.makeText(MainActivity.this, t, Toast.LENGTH_LONG).show()); }
        @JavascriptInterface public void cerrar() { ui.post(MainActivity.this::finishAndRemoveTask); }

        /** Cómo están los permisos: archivos, uso y Shizuku. */
        @JavascriptInterface public String permisos() {
            try {
                return new JSONObject().put("archivos", todosArchivos()).put("uso", apps.puedeVerUso()).put("shizuku", Shell.estado(MainActivity.this)).toString();
            } catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface public void copiar(String t) {
            ui.post(() -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ChpChequeo", t)));
        }

        @JavascriptInterface public void ir(String a, String p) { ui.post(() -> MainActivity.this.ir(a, p)); }

        /** Trabajos demorados: contesta después en la página con listo(id, bien, datos). */
        @JavascriptInterface public void pedir(int id, String que, String datos) {
            ui.post(() -> getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            trabajo.execute(() -> {
                boolean bien = true; Object r;
                try { r = hacer(que, new JSONObject(datos), avance()); }
                catch (Throwable e) { bien = false; r = String.valueOf(e.getMessage() == null ? e.toString() : e.getMessage()); }
                final String js = "listo(" + id + "," + bien + "," + (r instanceof JSONObject || r instanceof JSONArray ? r.toString() : JSONObject.quote(String.valueOf(r))) + ")";
                ui.post(() -> { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (web != null) web.evaluateJavascript(js.replace("\u2028", " ").replace("\u2029", " "), null); });
            });
        }
    }

    private Archivos.Avance avance() {
        final long[] ultimo = {0};
        return (t, p) -> {
            long a = System.currentTimeMillis();
            if (a - ultimo[0] < 150) return;
            ultimo[0] = a;
            ui.post(() -> { if (web != null) web.evaluateJavascript("avance(" + JSONObject.quote(t) + "," + p + ")", null); });
        };
    }

    private Object hacer(String que, JSONObject d, Archivos.Avance av) throws Exception {
        switch (que) {
            case "partes": return Partes.revisar(this);
            case "disco": return Partes.probarDisco(this, d.getLong("mb") << 20, av);
            case "archivos":
                if (!todosArchivos()) throw new Exception("Falta el permiso de archivos");
                return archivos.revisar(av);
            case "botar": return archivos.botar(d.getJSONArray("rutas"), d.optBoolean("copias"), av);
            case "vaciar": return archivos.vaciar(d.optBoolean("todo"));
            case "apps": return apps.revisar(av);
            case "congelar": return apps.congelar(d.getString("paquete"));
            case "quitar": return apps.quitar(d.getLong("id"));
            case "proteger": return proteger.revisar(av);
            case "filtro": return proteger.filtro();
            case "claude": return new JSONObject().put("n", apps.respuestaDeClaude(d.getString("texto")));
            case "cambios": return new JSONObject().put("lista", cambios.lista()).put("arranque", Cambios.arranque(this)).put("ahora", System.currentTimeMillis());
            case "devolver": return devolver(d.getJSONArray("ids"), av);
            case "informe": return informe(d.getString("texto"));
            default: throw new Exception("No sé hacer eso: " + que);
        }
    }

    /** Devuelve de lo último a lo primero, para quedar como estaba. */
    private JSONObject devolver(JSONArray ids, Archivos.Avance av) throws Exception {
        List<Long> l = new ArrayList<>(), hechos = new ArrayList<>();
        for (int i = 0; i < ids.length(); i++) l.add(ids.getLong(i));
        l.sort((a, b) -> Long.compare(b, a));
        JSONArray mal = new JSONArray(); int n = 0;
        try {
            for (long id : l) {
                JSONObject k = cambios.buscar(id);
                if (k == null) continue;
                av.va("Devolviendo " + (++n) + " de " + l.size(), 100 * n / l.size());
                try {
                    switch (k.optString("tipo")) {
                        case "archivo": archivos.devolver(k); break;
                        case "dns": proteger.devolver(k); break;
                        default: apps.devolver(k);
                    }
                    hechos.add(id);
                } catch (Exception e) { mal.put(k.optString("nombre") + ": " + e.getMessage()); }
            }
        } finally { if (!hechos.isEmpty()) cambios.quitar(hechos); }
        return new JSONObject().put("bien", hechos.size()).put("mal", mal);
    }

    private JSONObject informe(String t) throws Exception {
        if (!todosArchivos()) throw new Exception("Falta el permiso de archivos");
        File d = new File(Cambios.carpeta(), "Informes"); d.mkdirs();
        File f = new File(d, "ChpChequeo_Informe_" + new SimpleDateFormat("dd_MM_yy_HH.mm", Locale.US).format(new Date()) + ".txt");
        File falla = new File(getFilesDir(), "falla.txt");
        if (falla.exists()) t += "\n\nÚLTIMA FALLA DE LA APP\n" + new String(Files.readAllBytes(falla.toPath()), "UTF-8");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(t.getBytes("UTF-8")); }
        falla.delete();
        android.media.MediaScannerConnection.scanFile(this, new String[]{f.getPath()}, null, null);
        return new JSONObject().put("archivo", f.getName()).put("carpeta", "Descargas/MiBarra/ChpChequeo/Informes");
    }

    // ============================================================ abrir pantallas del celular

    private void ir(String a, String p) {
        Uri u = Uri.parse("package:" + (p.isEmpty() ? getPackageName() : p));
        try {
            switch (a) {
                case "archivos":
                    if (Build.VERSION.SDK_INT >= 30) startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, u));
                    else requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
                    break;
                case "uso":
                    try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, u)); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                    break;
                case "info": startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u)); break;
                case "avisos": startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, p)); break;
                case "encima": startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, u)); break;
                case "ajustes": startActivity(new Intent(Settings.ACTION_SETTINGS)); break;
                case "desinstalar": startActivity(new Intent(Intent.ACTION_DELETE, u)); break;
                case "playprotect": startActivity(new Intent("com.google.android.gms.settings.VERIFY_APPS_SETTINGS").setPackage("com.google.android.gms")); break;
                case "virustotal": startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/file/" + p))); break;
                case "tienda":
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + p))); }
                    catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + p))); }
                    break;
                case "app": startActivity(getPackageManager().getLaunchIntentForPackage(p)); break;
                case "shizuku":
                    int e = Shell.estado(this);
                    if (e == 0) ir("tienda", Shell.PAQUETE);
                    else if (e == 1) ir("app", Shell.PAQUETE);
                    else if (e == 2) Shizuku.requestPermission(7);
                    break;
                case "ver": {
                    // Sin prestar el archivo a otras apps no se puede ver grande: se usa la dirección del álbum del celular
                    String ext = p.substring(p.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                    android.media.MediaScannerConnection.scanFile(this, new String[]{p}, null, (r, uri) -> ui.post(() -> {
                        try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
                        catch (Exception x) { Toast.makeText(this, "No hay con qué abrirlo", Toast.LENGTH_LONG).show(); }
                    }));
                    break;
                }
            }
        } catch (Exception e) { Toast.makeText(this, "El celular no deja abrir esa pantalla desde aquí", Toast.LENGTH_LONG).show(); }
    }

    static String version0(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    /** Si la app se cierra sola, lo que pasó queda escrito y sale en el próximo informe para Claude. */
    static void vigilarFallas(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((h, e) -> {
            try {
                StringWriter w = new StringWriter(); e.printStackTrace(new PrintWriter(w));
                try (FileOutputStream o = new FileOutputStream(new File(app.getFilesDir(), "falla.txt"))) { o.write((new Date() + "\n" + w).getBytes("UTF-8")); }
            } catch (Throwable ignored) { }
            if (antes != null) antes.uncaughtException(h, e);
        });
    }
}
