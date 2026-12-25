package com.chepe.chppdf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;

/** Las hojas en cuadrícula (lo que ya hacía la v1.0): juntar, ordenar, girar, soltar. v2.0: las hojas que no se tocan conservan su texto. */
public class HojasActivity extends Activity {
    private static final int FILE_REQ = 7, ESCANER = 8;
    private WebView web;
    private WebView printView;
    private ValueCallback<Uri[]> fileCb;
    private Uri camUri;
    private boolean pageReady = false;
    private final HashMap<Integer, File> archivos = new HashMap<>();
    private final HashMap<Integer, PdfRenderer> renderers = new HashMap<>();
    private int pdfSeq = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Pdf.preparar(this);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(0xFF202124); getWindow().setNavigationBarColor(0xFF202124);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "ChpAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                pageReady = true;
                alAbrir();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                camUri = null;
                try {
                    Intent i;
                    if (p.isCaptureEnabled()) {
                        File f = new File(getExternalCacheDir(), "escaneo_" + System.currentTimeMillis() + ".jpg");
                        camUri = FileProvider.getUriForFile(HojasActivity.this, getPackageName() + ".fileprovider", f);
                        i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        i.putExtra(MediaStore.EXTRA_OUTPUT, camUri);
                        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } else {
                        i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(i, FILE_REQ);
                } catch (Exception e) {
                    fileCb = null;
                    Toast.makeText(HojasActivity.this, "No se pudo abrir: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == ESCANER && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                File f = File.createTempFile("escaneo_", ".pdf", getCacheDir());
                try (InputStream i = getContentResolver().openInputStream(data.getData()); FileOutputStream o = new FileOutputStream(f)) { Guardados.copiar(i, o); }
                meter(f, "Escaneo.pdf", false);
            } catch (Exception e) { Toast.makeText(this, "No llegó el escaneo: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
            return;
        }
        if (req != FILE_REQ || fileCb == null) return;
        Uri[] out = null;
        if (res == RESULT_OK) {
            if (camUri != null) out = new Uri[]{camUri};
            else if (data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    out = new Uri[n];
                    for (int k = 0; k < n; k++) out[k] = data.getClipData().getItemAt(k).getUri();
                } else if (data.getData() != null) out = new Uri[]{data.getData()};
            }
        }
        fileCb.onReceiveValue(out);
        fileCb = null;
        camUri = null;
    }

    private void alAbrir() {
        String ruta = getIntent().getStringExtra("ruta");
        if (ruta != null) meter(new File(ruta), getIntent().getStringExtra("nombre") + ".pdf", true);
        else if (getIntent().getBooleanExtra("escanear", false)) web.evaluateJavascript("abrirCamara()", null);
    }
    /** Mete las hojas de un PDF del celular en la cuadrícula. */
    private void meter(File f, String nombre, boolean primero) {
        String r = registrar(f);
        if (r.startsWith("ERROR")) { Toast.makeText(this, r, Toast.LENGTH_LONG).show(); return; }
        String[] x = r.split("\\|");
        web.evaluateJavascript("addPdfId(" + x[0] + "," + x[1] + "," + JSONObject.quote(nombre) + "," + primero + ")", null);
    }
    private String registrar(File f) {
        synchronized (renderers) {
            try {
                PdfRenderer r = new PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
                pdfSeq++; renderers.put(pdfSeq, r); archivos.put(pdfSeq, f);
                return pdfSeq + "|" + r.getPageCount();
            } catch (SecurityException e) { return "ERROR: ese PDF tiene clave. Ábralo primero en el lector";
            } catch (Exception e) { return "ERROR: " + e.getMessage(); }
        }
    }
    @Override
    protected void onDestroy() {
        synchronized (renderers) { for (PdfRenderer r : renderers.values()) try { r.close(); } catch (Exception ignored) { } renderers.clear(); }
        for (File f : archivos.values()) f.delete();
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.chpBack&&window.chpBack()", v -> {
            if (!"true".equals(v)) web.evaluateJavascript("salir()", null);
        });
    }

    private class Bridge {
        @JavascriptInterface
        public String saveFile(String sub, String name, String b64, String mime) {
            try {
                return Guardados.enDescargas(HojasActivity.this, sub, name, mime, new java.io.ByteArrayInputStream(Base64.decode(b64, Base64.DEFAULT)));
            } catch (Exception e) {
                return "ERROR: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public void print(final String html, final String job, final boolean landscape) {
            runOnUiThread(() -> {
                WebView pw = new WebView(HojasActivity.this);
                pw.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView v, String url) {
                        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                        PrintAttributes.MediaSize ms = PrintAttributes.MediaSize.NA_LETTER;
                        if (landscape) ms = ms.asLandscape();
                        PrintAttributes attrs = new PrintAttributes.Builder().setMediaSize(ms).build();
                        pm.print(job, v.createPrintDocumentAdapter(job), attrs);
                    }
                });
                pw.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
                printView = pw;
            });
        }

        @JavascriptInterface
        public String pdfOpen(String b64) {
            try {
                File f = File.createTempFile("hojas_", ".pdf", getCacheDir());
                try (FileOutputStream fo = new FileOutputStream(f)) { fo.write(Base64.decode(b64, Base64.DEFAULT)); }
                return registrar(f);
            } catch (Exception e) { return "ERROR: " + e.getMessage(); }
        }

        /** Arma el PDF: las hojas sin tocar van tal cual (con su texto) y las demás como foto. */
        @JavascriptInterface
        public String armar(String lista, String sub, String nombre) {
            File t = new File(getCacheDir(), "armado.pdf");
            try {
                Pdf.armar(new org.json.JSONArray(lista), archivos, t);
                try (InputStream i = new java.io.FileInputStream(t)) { return Guardados.enDescargas(HojasActivity.this, sub, nombre, "application/pdf", i); }
            } catch (Throwable e) { android.util.Log.w("ChpPdf", "armar", e); return "ERROR: " + e.getMessage(); } finally { t.delete(); }
        }

        /** Vuelve al lector con las hojas como quedaron. */
        @JavascriptInterface
        public String listo(String lista, String nombre) {
            File t = new File(getCacheDir(), "listo.pdf");
            try { Pdf.armar(new org.json.JSONArray(lista), archivos, t); } catch (Throwable e) { android.util.Log.w("ChpPdf", "listo", e); return "ERROR: " + e.getMessage(); }
            runOnUiThread(() -> { setResult(RESULT_OK, new Intent().putExtra("ruta", t.getPath()).putExtra("nombre", nombre)); finish(); });
            return "ok";
        }

        @JavascriptInterface
        public boolean hayEscaner() { return MainActivity.hayEscaner(HojasActivity.this); }

        @JavascriptInterface
        public void escanear() { runOnUiThread(() -> startActivityForResult(new Intent("co.jose.chpescan.ESCANEAR").setPackage("co.jose.chpescan"), ESCANER)); }

        /** La misma firma para el lector y para la cuadrícula. */
        @JavascriptInterface
        public String firma(String deAqui) {
            File f = new File(getFilesDir(), "firma.png");
            try {
                if (!f.exists() && deAqui != null && deAqui.startsWith("data:image/png")) { try (FileOutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(deAqui.substring(deAqui.indexOf(',') + 1), Base64.DEFAULT)); } return ""; }
                if (f.exists()) { ByteArrayOutputStream b = new ByteArrayOutputStream(); try (InputStream i = new java.io.FileInputStream(f)) { Guardados.copiar(i, b); } return "data:image/png;base64," + Base64.encodeToString(b.toByteArray(), Base64.NO_WRAP); }
            } catch (Exception ignored) { }
            return "";
        }

        @JavascriptInterface
        public String pdfPage(int id, int index, int width) {
            synchronized (renderers) {
                try {
                    PdfRenderer r = renderers.get(id);
                    if (r == null) return "ERROR: PDF cerrado";
                    PdfRenderer.Page pg = r.openPage(index);
                    int h = (int) ((long) width * pg.getHeight() / pg.getWidth());
                    Bitmap bm = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888);
                    bm.eraseColor(Color.WHITE);
                    pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    pg.close();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.JPEG, 85, bo);
                    bm.recycle();
                    return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
                } catch (Exception e) {
                    return "ERROR: " + e.getMessage();
                }
            }
        }

        @JavascriptInterface
        public void pdfClose(int id) {
            synchronized (renderers) {
                try { PdfRenderer r = renderers.remove(id); if (r != null) r.close(); } catch (Exception ignored) { }
            }
        }

        @JavascriptInterface
        public void close() {
            runOnUiThread(() -> finish());
        }

        @JavascriptInterface
        public void toast(final String m) {
            runOnUiThread(() -> Toast.makeText(HojasActivity.this, m, Toast.LENGTH_LONG).show());
        }
    }
}
