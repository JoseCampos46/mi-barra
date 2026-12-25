package com.chepe.chppdf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ChpPdf 2.0: leer el PDF como cualquier lector (lupa, buscar) y marcarlo, firmarlo, oírlo y mandarlo. */
public class MainActivity extends Activity implements Visor.Avisos {
    static final String VER = "2.0";
    static final int ROJO = 0xFFC62828, OSCURO = 0xFF202124, GRIS = 0xFFF1F1F1;
    private static final int ABRIR = 1, SELLO = 2, FOTOFIRMA = 3, HOJAS = 4, ESCANER = 5;

    private Visor visor;
    private FrameLayout centro;
    private ScrollView inicio;
    private LinearLayout tiraBuscar, tira, pie, chapas;
    private HorizontalScrollView tiraS;
    private TextView tNombre, tHoja, tLupa, tHallados, tEspera;
    private EditText eBuscar;
    private View bBuscar;
    private final Map<String, LinearLayout> botones = new LinkedHashMap<>();
    private SharedPreferences prefs;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    private File carpeta;         // la carpeta privada del PDF abierto: doc.pdf, marcas.json, info.json
    private String nombre = "";
    private boolean sinGuardar, deAfuera;
    private PDDocument pd;        // solo se toca desde «hilo»
    private TextRecognizer ojo;
    private volatile int turnoBuscar;
    private String estadoTira = "";

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    void aviso(String s) { runOnUiThread(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(OSCURO); getWindow().setNavigationBarColor(OSCURO);
        prefs = getSharedPreferences("chppdf", MODE_PRIVATE);
        Pdf.preparar(this);
        armarPantalla();
        verInicio();
        Lector.de(this).avisos = lectura;
        if (b == null || !recibir(getIntent())) {
            String u = b == null ? null : b.getString("carpeta");
            if (u != null && new File(u, "doc.pdf").exists()) abrirCarpeta(new File(u));
        }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); recibir(i); }
    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); if (carpeta != null) o.putString("carpeta", carpeta.getPath()); }
    @Override protected void onPause() { super.onPause(); anotar(); }
    @Override protected void onDestroy() {
        if (isFinishing()) Lector.de(this).morir(); else Lector.de(this).avisos = null;
        visor.morir(); hilo.execute(this::soltarPd); hilo.shutdown(); super.onDestroy();
    }

    private boolean recibir(Intent i) {
        if (i == null) return false;
        Uri u = Intent.ACTION_VIEW.equals(i.getAction()) ? i.getData() : Intent.ACTION_SEND.equals(i.getAction()) ? (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM) : null;
        if (u == null) return false;
        i.setAction(Intent.ACTION_MAIN); i.setData(null);
        abrirUri(u, true); return true;
    }

    // ---------- pantalla ----------
    private void armarPantalla() {
        LinearLayout raiz = new LinearLayout(this); raiz.setOrientation(LinearLayout.VERTICAL); raiz.setBackgroundColor(Color.WHITE);
        LinearLayout top = fila(); top.setBackgroundColor(OSCURO); top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(botonIcono(Icono.MENU, "Menú", Color.WHITE, v -> menu()), new LinearLayout.LayoutParams(dp(50), dp(52)));
        LinearLayout tit = new LinearLayout(this); tit.setOrientation(LinearLayout.VERTICAL);
        LinearLayout t1 = fila(); t1.setGravity(Gravity.CENTER_VERTICAL);
        t1.addView(letra("ChpPdf", 17, Color.WHITE, true));
        TextView ver = letra(" v" + VER + " ", 12, Color.BLACK, true); GradientDrawable gv = new GradientDrawable(); gv.setColor(0xFFFFB4B4); gv.setCornerRadius(dp(4)); ver.setBackground(gv);
        LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-2, -2); lv.leftMargin = dp(6); t1.addView(ver, lv);
        tit.addView(t1);
        tNombre = letra("", 13, 0xFFDDDDDD, false); tNombre.setSingleLine(true); tNombre.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); tit.addView(tNombre);
        top.addView(tit, new LinearLayout.LayoutParams(0, -2, 1));
        bBuscar = botonIcono(Icono.BUSCAR, "Buscar", Color.WHITE, v -> abrirBuscar());
        top.addView(bBuscar, new LinearLayout.LayoutParams(dp(54), dp(52)));
        top.addView(botonIcono(Icono.CERRAR, "Cerrar", Color.WHITE, v -> cerrarApp()), new LinearLayout.LayoutParams(dp(54), dp(52)));
        raiz.addView(top, new LinearLayout.LayoutParams(-1, dp(52)));

        tiraBuscar = fila(); tiraBuscar.setGravity(Gravity.CENTER_VERTICAL); tiraBuscar.setBackgroundColor(GRIS); tiraBuscar.setVisibility(View.GONE);
        eBuscar = new EditText(this); eBuscar.setHint("Palabra que busca"); eBuscar.setSingleLine(true); eBuscar.setTextSize(17); eBuscar.setTextColor(Color.BLACK);
        eBuscar.setImeOptions(EditorInfo.IME_ACTION_SEARCH); eBuscar.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        eBuscar.setOnEditorActionListener((v, a, e) -> { teclado(eBuscar, false); if (visor.hallados.size() > 1) otroHallado(1); return true; });
        eBuscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {} public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { final int t = ++turnoBuscar; eBuscar.postDelayed(() -> { if (t == turnoBuscar) buscar(s.toString(), t); }, 450); }
        });
        tiraBuscar.addView(eBuscar, new LinearLayout.LayoutParams(0, dp(48), 1));
        tHallados = letra("", 14, Color.BLACK, true); tHallados.setPadding(dp(6), 0, dp(4), 0); tiraBuscar.addView(tHallados);
        tiraBuscar.addView(botonIcono(Icono.ARRIBA, "Anterior", Color.BLACK, v -> otroHallado(-1)), new LinearLayout.LayoutParams(dp(50), dp(50)));
        tiraBuscar.addView(botonIcono(Icono.ABAJO, "Siguiente", Color.BLACK, v -> otroHallado(1)), new LinearLayout.LayoutParams(dp(50), dp(50)));
        tiraBuscar.addView(botonIcono(Icono.CERRAR, "Quitar", Color.BLACK, v -> cerrarBuscar()), new LinearLayout.LayoutParams(dp(50), dp(50)));
        raiz.addView(tiraBuscar, new LinearLayout.LayoutParams(-1, -2));

        centro = new FrameLayout(this);
        visor = new Visor(this); visor.avisos = this; visor.noche = prefs.getBoolean("noche", false);
        centro.addView(visor, new FrameLayout.LayoutParams(-1, -1));
        chapas = fila(); chapas.setGravity(Gravity.CENTER_VERTICAL);
        tHoja = letra("", 14, Color.WHITE, true); tHoja.setBackground(chapa()); tHoja.setPadding(dp(12), dp(7), dp(12), dp(7)); tHoja.setOnClickListener(v -> irAHoja());
        chapas.addView(tHoja); chapas.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout lu = fila(); lu.setGravity(Gravity.CENTER_VERTICAL); lu.setBackground(chapa());
        lu.addView(masMenos("−", "Alejar", -0.25f)); tLupa = letra("100 %", 14, Color.WHITE, true); tLupa.setMinWidth(dp(52)); tLupa.setGravity(Gravity.CENTER); tLupa.setOnClickListener(v -> visor.animarLupa(1, visor.getWidth() / 2f, visor.getHeight() / 2f));
        lu.addView(tLupa); lu.addView(masMenos("+", "Acercar", 0.25f)); chapas.addView(lu);
        FrameLayout.LayoutParams lc = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); lc.setMargins(dp(8), 0, dp(8), dp(8)); centro.addView(chapas, lc);
        inicio = new ScrollView(this); inicio.setBackgroundColor(Color.WHITE); centro.addView(inicio, new FrameLayout.LayoutParams(-1, -1));
        tEspera = letra("", 18, Color.WHITE, true); tEspera.setGravity(Gravity.CENTER); tEspera.setBackgroundColor(0xB3000000); tEspera.setPadding(dp(20), 0, dp(20), 0); tEspera.setVisibility(View.GONE); tEspera.setClickable(true);
        centro.addView(tEspera, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(centro, new LinearLayout.LayoutParams(-1, 0, 1));

        tiraS = new HorizontalScrollView(this); tiraS.setHorizontalScrollBarEnabled(false); tiraS.setFillViewport(true); tiraS.setBackgroundColor(0xFFFFF3E0); tiraS.setVisibility(View.GONE);
        tira = fila(); tira.setGravity(Gravity.CENTER_VERTICAL); tira.setPadding(dp(4), dp(3), dp(4), dp(3)); tiraS.addView(tira, new FrameLayout.LayoutParams(-1, -2));
        raiz.addView(tiraS, new LinearLayout.LayoutParams(-1, -2));

        pie = new LinearLayout(this); pie.setOrientation(LinearLayout.VERTICAL); pie.setBackgroundColor(GRIS); pie.setPadding(dp(3), dp(3), dp(3), dp(4));
        LinearLayout f1 = fila(), f2 = fila();
        herramienta(f1, "Resaltar", Icono.RESALTAR, 0xFFF9A825, () -> modo(Visor.RESALTAR));
        herramienta(f1, "Dibujar", Icono.DIBUJAR, 0xFF1565C0, () -> modo(Visor.DIBUJAR));
        herramienta(f1, "Texto", Icono.TEXTO, 0xFF000000, () -> { modo(Visor.VER); escribir(null); });
        herramienta(f1, "Firmar", Icono.FIRMAR, 0xFF283593, () -> { modo(Visor.VER); firmar(); });
        herramienta(f1, "Copiar", Icono.COPIAR, 0xFF00695C, () -> modo(Visor.COPIAR));
        herramienta(f2, "Leer", Icono.LEER, 0xFF2E7D32, this::leer);
        herramienta(f2, "Hojas", Icono.HOJAS, ROJO, this::hojas);
        herramienta(f2, "Imprimir", Icono.IMPRIMIR, 0xFF6A1B9A, this::imprimir);
        herramienta(f2, "WhatsApp", Icono.WHATSAPP, 0xFF1B8E3E, this::whatsapp);
        herramienta(f2, "Guardar", Icono.GUARDAR, 0xFF1565C0, () -> guardar(null));
        pie.addView(f1); pie.addView(f2); raiz.addView(pie, new LinearLayout.LayoutParams(-1, -2));
        setContentView(raiz);
    }
    private LinearLayout fila() { LinearLayout l = new LinearLayout(this); l.setBaselineAligned(false); return l; }
    private TextView letra(String s, float tam, int color, boolean negra) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, tam); t.setTextColor(color); if (negra) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }
    private GradientDrawable chapa() { GradientDrawable g = new GradientDrawable(); g.setColor(0xCC202124); g.setCornerRadius(dp(18)); return g; }
    private TextView masMenos(String s, String d, float paso) {
        TextView t = letra(s, 22, Color.WHITE, true); t.setGravity(Gravity.CENTER); t.setMinWidth(dp(42)); t.setMinHeight(dp(34)); t.setContentDescription(d);
        t.setOnClickListener(v -> visor.animarLupa(Math.round((visor.lupa() + paso) * 4) / 4f, visor.getWidth() / 2f, visor.getHeight() / 2f)); return t;
    }
    /** Ícono arriba y nombre debajo. */
    private LinearLayout botonIcono(String icono, String n, int color, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER); b.setContentDescription(n); b.setClickable(true); b.setOnClickListener(l);
        ImageView i = new ImageView(this); i.setImageDrawable(new Icono(icono, color, dp(22))); b.addView(i, new LinearLayout.LayoutParams(dp(23), dp(23)));
        TextView t = letra(n, 11, color, false); t.setSingleLine(true); t.setGravity(Gravity.CENTER); t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); b.addView(t, new LinearLayout.LayoutParams(-2, -2));
        TypedValue tv = new TypedValue(); getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true); b.setBackgroundResource(tv.resourceId);
        return b;
    }
    private void herramienta(LinearLayout f, String n, String icono, int color, Runnable r) {
        LinearLayout b = botonIcono(icono, n, color, v -> { if (carpeta == null) { aviso("Primero abra un PDF"); return; } r.run(); });
        ((TextView) b.getChildAt(1)).setTextColor(Color.BLACK);
        botones.put(n, b); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(47), 1); p.setMargins(dp(3), dp(1), dp(3), dp(1)); f.addView(b, p);
    }
    private void prender(String n) {
        for (Map.Entry<String, LinearLayout> e : botones.entrySet()) {
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(8)); g.setColor(e.getKey().equals(n) ? 0xFFFBD9D9 : Color.TRANSPARENT); if (e.getKey().equals(n)) g.setStroke(dp(1), ROJO); e.getValue().setBackground(g);
        }
    }
    private void espera(String s) { runOnUiThread(() -> { tEspera.setText(s == null ? "" : s); tEspera.setVisibility(s == null ? View.GONE : View.VISIBLE); }); }
    private void teclado(View v, boolean si) {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (si) { v.requestFocus(); v.postDelayed(() -> m.showSoftInput(v, 0), 150); } else m.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    // ---------- inicio y recientes ----------
    private File raizAbiertos() { File f = new File(getFilesDir(), "abiertos"); f.mkdirs(); return f; }
    private void verInicio() {
        inicio.setVisibility(View.VISIBLE); pie.setVisibility(View.GONE); chapas.setVisibility(View.GONE); bBuscar.setVisibility(View.INVISIBLE); tNombre.setText("Lector y taller de PDF"); quitarTira(); cerrarBuscar();
        inicio.removeAllViews();
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout f = fila();
        grande(f, "Abrir PDF", Icono.ABRIR, ROJO, v -> escoger()); grande(f, "Escanear", Icono.ESCANEAR, 0xFF6A1B9A, v -> escanear()); grande(f, "Hojas", Icono.HOJAS, 0xFF00695C, v -> startActivityForResult(new Intent(this, HojasActivity.class), HOJAS));
        l.addView(f);
        File[] fs = recientes();
        TextView t = letra(fs.length == 0 ? "Toque «Abrir PDF» o abra uno desde WhatsApp. Los que abra quedan aquí." : "Recientes", 17, Color.BLACK, fs.length > 0); t.setPadding(dp(4), dp(16), 0, dp(6)); l.addView(t);
        SimpleDateFormat sf = new SimpleDateFormat("d MMM, h:mm a", new Locale("es", "CO"));
        for (File d : fs) {
            JSONObject o = info(d);
            LinearLayout r = fila(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(4), dp(7), 0, dp(7)); r.setClickable(true); r.setOnClickListener(v -> { deAfuera = false; abrirCarpeta(d); });
            ImageView m = new ImageView(this); m.setBackgroundColor(0xFFE0E0E0); m.setScaleType(ImageView.ScaleType.CENTER_CROP); m.setImageBitmap(BitmapFactory.decodeFile(new File(d, "mini.jpg").getPath()));
            r.addView(m, new LinearLayout.LayoutParams(dp(44), dp(57)));
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(dp(12), 0, dp(6), 0);
            TextView n = letra(o.optString("nombre", "PDF"), 16, Color.BLACK, true); n.setMaxLines(2); x.addView(n);
            int k = o.optInt("hojas"); x.addView(letra(k + (k == 1 ? " hoja" : " hojas") + " · " + sf.format(new Date(d.lastModified())) + (o.optBoolean("sinGuardar") ? " · sin guardar" : ""), 13, 0xFF333333, false));
            r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(botonIcono(Icono.CERRAR, "Quitar", 0xFF555555, v -> preguntar("¿Quitar «" + o.optString("nombre") + "» de esta lista? El archivo del celular no se borra." + (o.optBoolean("sinGuardar") ? " Lo que le puso y no guardó sí se pierde." : ""), "Quitar", () -> { borrar(d); verInicio(); })), new LinearLayout.LayoutParams(dp(56), dp(50)));
            l.addView(r);
            View raya = new View(this); raya.setBackgroundColor(0xFFE0E0E0); l.addView(raya, new LinearLayout.LayoutParams(-1, 1));
        }
        inicio.addView(l);
    }
    private void grande(LinearLayout f, String n, String ic, int color, View.OnClickListener c) {
        LinearLayout b = botonIcono(ic, n, Color.WHITE, c); GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(14)); b.setBackground(g);
        b.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30))); TextView t = (TextView) b.getChildAt(1); t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15); t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(78), 1); p.setMargins(dp(5), 0, dp(5), 0); f.addView(b, p);
    }
    private File[] recientes() {
        File[] fs = raizAbiertos().listFiles(x -> new File(x, "doc.pdf").exists()); if (fs == null) return new File[0];
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified())); return fs;
    }
    private static void borrar(File d) { File[] fs = d.listFiles(); if (fs != null) for (File f : fs) f.delete(); d.delete(); }
    private static String leerTexto(File f) { try (FileInputStream i = new FileInputStream(f)) { java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); Guardados.copiar(i, b); return b.toString("UTF-8"); } catch (Exception e) { return ""; } }
    private static void escribirTexto(File f, String s) { try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {} }
    private static JSONObject info(File d) { try { return new JSONObject(leerTexto(new File(d, "info.json"))); } catch (Exception e) { return new JSONObject(); } }

    private void escoger() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf");
        i.putExtra("android.provider.extra.INITIAL_URI", Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
        try { startActivityForResult(i, ABRIR); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); }
    }
    static boolean hayEscaner(Context c) { return new Intent("co.jose.chpescan.ESCANEAR").setPackage("co.jose.chpescan").resolveActivity(c.getPackageManager()) != null; }
    private void escanear() {
        if (hayEscaner(this)) startActivityForResult(new Intent("co.jose.chpescan.ESCANEAR").setPackage("co.jose.chpescan"), ESCANER);
        else startActivityForResult(new Intent(this, HojasActivity.class).putExtra("escanear", true), HOJAS);
    }

    private void abrirUri(Uri u, boolean afuera) {
        anotar(); espera("Abriendo…"); deAfuera = afuera;
        hilo.execute(() -> {
            File t = new File(getCacheDir(), "entra.pdf");
            try {
                String n = null;
                try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst()) n = c.getString(0); } catch (Exception ignored) {}
                if (n == null) n = u.getLastPathSegment();
                if (n == null) n = "Documento.pdf";
                java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                try (InputStream in = getContentResolver().openInputStream(u); FileOutputStream o = new FileOutputStream(t)) { byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) { o.write(b, 0, k); crc.update(b, 0, k); } }
                File d = new File(raizAbiertos(), Long.toHexString(crc.getValue()) + "_" + t.length());
                if (!new File(d, "doc.pdf").exists()) { d.mkdirs(); Guardados.copiar(t, new File(d, "doc.pdf")); escribirTexto(new File(d, "info.json"), new JSONObject().put("nombre", limpio(n)).toString()); }
                t.delete();
                runOnUiThread(() -> abrirCarpeta(d));
            } catch (Exception e) { espera(null); aviso("No se pudo abrir el PDF: " + e.getMessage()); }
        });
    }
    static String limpio(String n) { n = n.replaceAll("(?i)\\.pdf$", "").replaceAll("[\\\\/:*?\"<>|\\n]", "-").trim(); return n.isEmpty() ? "Documento" : n; }

    private void abrirCarpeta(File d) {
        if (!d.equals(carpeta)) { anotar(); Lector.de(this).parar(); }
        File doc = new File(d, "doc.pdf");
        try { visor.abrir(doc); }
        catch (SecurityException e) { espera(null); pedirClave(d); return; }
        catch (Exception e) { espera(null); aviso("Este archivo no se deja abrir: puede estar dañado o no ser un PDF"); if (!d.equals(carpeta)) borrar(d); return; }
        espera(null);
        carpeta = d; JSONObject o = info(d); nombre = o.optString("nombre", "Documento"); sinGuardar = o.optBoolean("sinGuardar"); d.setLastModified(System.currentTimeMillis());
        hilo.execute(this::soltarPd);
        visor.marcas.clear();
        try { JSONArray m = new JSONArray(leerTexto(new File(d, "marcas.json"))); for (int i = 0; i < m.length(); i++) visor.marcas.add(Marca.de(m.getJSONObject(i))); } catch (Exception ignored) {}
        modo(Visor.VER); cerrarBuscar();
        inicio.setVisibility(View.GONE); pie.setVisibility(View.VISIBLE); chapas.setVisibility(View.VISIBLE); bBuscar.setVisibility(View.VISIBLE); tNombre.setText(nombre);
        float q = (float) o.optDouble("pos", 0); if (q > 0) visor.ponerPosicion(q);
        eBuscar.setText("");
        final int hojas = visor.hojas(); final File ver = new File(d, "ver.pdf");
        if (ver.exists()) visor.cambiarImagen(ver);
        else hilo.execute(() -> {
            try (PDDocument p = Pdf.abrir(doc, "")) { if (Pdf.aplanar(p) > 0) { File t = new File(d, "ver.tmp"); p.save(t); t.renameTo(ver); runOnUiThread(() -> { if (d.equals(carpeta)) visor.cambiarImagen(ver); }); } }
            catch (Throwable e) { android.util.Log.w("ChpPdf", "aplanar", e); }
        });
        hilo.execute(() -> { try { File m = new File(d, "mini.jpg"); if (!m.exists()) { Bitmap b = visor.pintar(0, 132); try (FileOutputStream f = new FileOutputStream(m)) { b.compress(Bitmap.CompressFormat.JPEG, 80, f); } } } catch (Throwable ignored) {} });
        try { o.put("hojas", hojas); } catch (Exception ignored) {} escribirTexto(new File(d, "info.json"), o.toString());
        File[] r = recientes(); for (int i = 12; i < r.length; i++) if (!info(r[i]).optBoolean("sinGuardar")) borrar(r[i]);
        seMovio();
    }
    private void pedirClave(File d) {
        EditText e = campo("Clave del PDF", ""); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        cuadro("🔒 Este PDF tiene clave", e, "Abrir", () -> {
            espera("Quitando la clave…"); String k = e.getText().toString();
            hilo.execute(() -> {
                try { File t = new File(d, "abierto.tmp"); try (PDDocument p = Pdf.abrir(new File(d, "doc.pdf"), k)) { p.setAllSecurityToBeRemoved(true); p.save(t); } t.renameTo(new File(d, "doc.pdf")); runOnUiThread(() -> abrirCarpeta(d)); }
                catch (com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException x) { espera(null); aviso("Esa clave no es"); runOnUiThread(() -> pedirClave(d)); }
                catch (Exception x) { espera(null); aviso("No se pudo abrir: " + x.getMessage()); }
            });
        });
        teclado(e, true);
    }
    /** Deja anotado por dónde iba y lo que ha puesto encima (aunque no lo haya guardado). */
    private void anotar() {
        if (carpeta == null || !carpeta.exists()) return;
        try {
            JSONArray m = new JSONArray(); for (Marca x : visor.marcas) m.put(x.json()); escribirTexto(new File(carpeta, "marcas.json"), m.toString());
            JSONObject o = info(carpeta); o.put("nombre", nombre).put("pos", visor.posicion()).put("sinGuardar", sinGuardar); escribirTexto(new File(carpeta, "info.json"), o.toString());
        } catch (Exception ignored) {}
    }
    private void soltarPd() { if (pd != null) try { pd.close(); } catch (Exception ignored) {} pd = null; }

    // ---------- avisos de la hoja ----------
    @Override public void seMovio() {
        int n = visor.hojas(); tHoja.setText("Hoja " + (visor.hojaActual() + 1) + " de " + n); tLupa.setText(Math.round(visor.lupa() * 100) + " %");
    }
    @Override public void cambio() { sinGuardar = true; if (estadoTira.equals("mover") && visor.marcada == null) quitarTira(); }
    @Override public void toque() { if (visor.marcada != null) tiraMover(); else if (estadoTira.equals("mover")) quitarTira(); }
    @Override public void tocoMarca(Marca m) { if (m.tipo == Marca.TEXTO) escribir(m); }
    @Override public void pideTexto(int hoja, Runnable listo) { conTexto(hoja, t -> listo.run()); }
    @Override public void escogio(int hoja, int a, int b, boolean fin) {
        if (hoja < 0) { if (visor.modo == Visor.COPIAR) tiraCopiar(); else quitarTira(); return; }
        if (b <= a) { aviso("En esta hoja no encontré letras"); return; }
        tiraEscogido();
    }

    // ---------- el texto de las hojas ----------
    /** El texto de la hoja; si es una foto (escaneada), lo reconoce ahí mismo, sin internet. */
    private void conTexto(int hoja, Lector.Listas l) {
        TextoHoja t = visor.textos.get(hoja); if (t != null) { l.listas(t); return; }
        final File doc = new File(carpeta, "doc.pdf"); final File esta = carpeta;
        hilo.execute(() -> { final TextoHoja r = sacarTexto(doc, hoja); runOnUiThread(() -> { if (esta.equals(carpeta) && r != null) visor.textos.put(hoja, r); l.listas(r == null ? new TextoHoja() : r); visor.invalidate(); }); });
    }
    private TextoHoja sacarTexto(File doc, int hoja) {
        TextoHoja t = null;
        try { if (pd == null) pd = Pdf.abrir(doc, ""); t = Pdf.texto(pd, hoja); } catch (Throwable e) { android.util.Log.w("ChpPdf", "texto", e); }
        if (t == null || t.conSitio() < 12) { TextoHoja o = reconocer(hoja); if (o != null && (t == null || o.conSitio() > t.conSitio())) t = o; }
        return t;
    }
    private TextoHoja reconocer(int hoja) {
        try {
            Bitmap b = visor.pintar(hoja, 1700); if (b == null) return null;
            if (ojo == null) ojo = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            Text x = Tasks.await(ojo.process(InputImage.fromBitmap(b, 0)));
            float k = visor.ancho(hoja) / b.getWidth(); TextoHoja t = new TextoHoja(); t.reconocido = true;
            for (Text.TextBlock bl : x.getTextBlocks()) {
                for (Text.Line li : bl.getLines()) {
                    boolean pr = true;
                    for (Text.Element el : li.getElements()) { android.graphics.Rect r = el.getBoundingBox(); if (r == null) continue; if (!pr) t.poner(" ", null); pr = false; t.poner(el.getText(), new Letra(r.left * k, r.top * k, r.width() * k, r.height() * k)); }
                    t.poner("\n", null);
                }
                t.poner("\n", null);
            }
            return t;
        } catch (Throwable e) { android.util.Log.w("ChpPdf", "ojo", e); return null; }
    }

    // ---------- buscar ----------
    private void abrirBuscar() { if (carpeta == null) return; modo(Visor.VER); tiraBuscar.setVisibility(View.VISIBLE); teclado(eBuscar, true); if (eBuscar.length() > 0) buscar(eBuscar.getText().toString(), ++turnoBuscar); }
    private void cerrarBuscar() { turnoBuscar++; tiraBuscar.setVisibility(View.GONE); teclado(eBuscar, false); visor.hallados.clear(); visor.hallado = -1; tHallados.setText(""); visor.invalidate(); }
    private void buscar(String q, int turno) {
        visor.hallados.clear(); visor.hallado = -1; visor.invalidate();
        if (q.trim().length() < 2 || carpeta == null) { tHallados.setText(""); return; }
        buscarDesde(q, turno, 0);
    }
    private void buscarDesde(String q, int turno, int hoja) {
        if (turno != turnoBuscar || carpeta == null) return;
        int n = visor.hallados.size();
        if (hoja >= visor.hojas()) { tHallados.setText(n == 0 ? "No está" : (visor.hallado + 1) + " de " + n); return; }
        if (!visor.textos.containsKey(hoja)) tHallados.setText(n == 0 ? "Hoja " + (hoja + 1) + "…" : (visor.hallado + 1) + " de " + n + "…");
        conTexto(hoja, t -> {
            if (turno != turnoBuscar) return;
            int de = visor.hojaActual();
            for (int[] x : t.buscar(q)) visor.hallados.add(new int[]{hoja, x[0], x[1]});
            if (visor.hallado < 0 && !visor.hallados.isEmpty() && (hoja >= de || hoja == visor.hojas() - 1)) { for (int i = 0; i < visor.hallados.size(); i++) if (visor.hallados.get(i)[0] >= de) { visor.hallado = i; break; } if (visor.hallado < 0) visor.hallado = 0; irAHallado(); }
            visor.invalidate();
            if (hoja % 20 == 19) visor.post(() -> buscarDesde(q, turno, hoja + 1)); else buscarDesde(q, turno, hoja + 1);
        });
    }
    private void otroHallado(int d) { int n = visor.hallados.size(); if (n == 0) return; teclado(eBuscar, false); visor.hallado = ((visor.hallado + d) % n + n) % n; irAHallado(); }
    private void irAHallado() {
        int[] h = visor.hallados.get(visor.hallado); tHallados.setText((visor.hallado + 1) + " de " + visor.hallados.size());
        TextoHoja t = visor.textos.get(h[0]); if (t == null) return; List<RectF> r = t.cuadros(h[1], h[2]); if (!r.isEmpty()) visor.mostrar(h[0], r.get(0), false); visor.invalidate();
    }

    // ---------- herramientas ----------
    private void modo(int m) {
        if (m != Visor.VER && visor.modo == m) m = Visor.VER;
        visor.modo = m; visor.marcada = null; visor.soltarSeleccion();
        prender(m == Visor.RESALTAR ? "Resaltar" : m == Visor.DIBUJAR || m == Visor.BORRAR ? "Dibujar" : m == Visor.COPIAR ? "Copiar" : "");
        if (m == Visor.VER) quitarTira(); else if (m == Visor.COPIAR) tiraCopiar(); else tiraPincel();
    }
    private void quitarTira() { if (Lector.de(this).prendido) { tiraLeer(); return; } estadoTira = ""; tiraS.setVisibility(View.GONE); tira.removeAllViews(); }
    private float anchoTira = 60;
    private void nuevaTira(String que) { estadoTira = que; float w = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density - 8; anchoTira = que.equals("escogido") ? Math.max(48, Math.min(62, w / 7)) : que.equals("pincel") ? Math.max(49, Math.min(62, (w - 152) / 4)) : que.equals("leer") ? Math.max(46, Math.min(62, (w - 120) / 5)) : 60; tira.removeAllViews(); tiraS.setVisibility(View.VISIBLE); }
    private void enTira(String ic, String n, int color, Runnable r) { tira.addView(botonIcono(ic, n, color, v -> r.run()), new LinearLayout.LayoutParams(dp(anchoTira), dp(46))); }
    private void colores(int[] cs, int actual, java.util.function.IntConsumer f) {
        String[] ns = {"Color 1", "Color 2", "Color 3", "Color 4"}; int k = 0;
        for (int c : cs) {
            View v = new View(this); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(c); g.setStroke(dp(c == actual ? 4 : 1), c == actual ? Color.BLACK : 0xFF777777); v.setBackground(g); v.setContentDescription(ns[k++]); v.setOnClickListener(x -> f.accept(c));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(30), dp(30)); p.setMargins(dp(4), 0, dp(4), 0); tira.addView(v, p);
        }
    }
    private void tiraPincel() {
        nuevaTira("pincel"); boolean res = visor.modo == Visor.RESALTAR;
        if (res) colores(new int[]{0xFFFFEB3B, 0xFFA5F3A9, 0xFFFFB3C7, 0xFF9BE0FF}, visor.colorResalte, c -> { visor.colorResalte = c; tiraPincel(); });
        else {
            colores(new int[]{0xFF000000, 0xFF1A237E, 0xFFD50000, 0xFF1B8E3E}, visor.modo == Visor.BORRAR ? 0 : visor.colorTrazo, c -> { visor.colorTrazo = c; visor.modo = Visor.DIBUJAR; tiraPincel(); });
            tira.addView(botonIcono(Icono.DIBUJAR, visor.grueso < 2 ? "Fino" : visor.grueso < 4 ? "Medio" : "Grueso", Color.BLACK, v -> { visor.grueso = visor.grueso < 2 ? 2.2f : visor.grueso < 4 ? 5 : 1.2f; tiraPincel(); }), new LinearLayout.LayoutParams(dp(anchoTira), dp(46)));
        }
        tira.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (!res) enTira(Icono.BORRAR, visor.modo == Visor.BORRAR ? "Borrando" : "Borrar", ROJO, () -> { visor.modo = visor.modo == Visor.BORRAR ? Visor.DIBUJAR : Visor.BORRAR; if (visor.modo == Visor.BORRAR) aviso("Toque lo que quiera borrar"); tiraPincel(); });
        enTira(Icono.DESHACER, "Deshacer", Color.BLACK, this::deshacer);
        enTira(Icono.LISTO, "Listo", 0xFF1B8E3E, () -> modo(Visor.VER));
    }
    private void deshacer() { if (visor.marcas.isEmpty()) { aviso("No hay nada para deshacer"); return; } visor.marcada = null; visor.marcas.remove(visor.marcas.size() - 1); visor.invalidate(); cambio(); }
    private void tiraMover() {
        nuevaTira("mover"); Marca m = visor.marcada; if (m == null) return;
        TextView t = letra("  Arrástrela con el dedo", 14, Color.BLACK, false); tira.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (m.tipo == Marca.TEXTO) enTira(Icono.TEXTO, "Corregir", Color.BLACK, () -> { if (visor.marcada != null) escribir(visor.marcada); });
        enTira(Icono.COPIAR, "Repetir", Color.BLACK, () -> { try { Marca x = Marca.de(visor.marcada.json()); x.x += 12; x.y += 12; visor.marcada = x; visor.poner(x); } catch (Exception ignored) {} });
        enTira(Icono.LISTO, "Listo", 0xFF1B8E3E, () -> { visor.marcada = null; visor.invalidate(); quitarTira(); });
    }
    private void tiraCopiar() {
        nuevaTira("copiar"); tira.addView(letra("  Pase el dedo sobre las letras", 14, Color.BLACK, false), new LinearLayout.LayoutParams(0, -2, 1));
        enTira(Icono.HOJAS, "Toda la hoja", 0xFF00695C, this::todaLaHoja);
        enTira(Icono.LISTO, "Listo", 0xFF1B8E3E, () -> modo(Visor.VER));
    }
    private void todaLaHoja() {
        int h = visor.hojaActual(); if (!visor.textos.containsKey(h)) aviso("Leyendo la hoja…");
        conTexto(h, t -> { if (t.conSitio() == 0) { aviso("En esta hoja no encontré letras"); return; } visor.selHoja = h; visor.selA = 0; visor.selB = t.texto.length(); visor.invalidate(); tiraEscogido(); });
    }
    private String escogido() { TextoHoja t = visor.textos.get(visor.selHoja); return t == null ? "" : t.pedazo(visor.selA, visor.selB).replaceAll("\\n{3,}", "\n\n").trim(); }
    private void tiraEscogido() {
        nuevaTira("escogido");
        enTira(Icono.COPIAR, "Copiar", 0xFF00695C, () -> { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ChpPdf", escogido())); aviso("✔ Copiado. Ya lo puede pegar donde quiera"); });
        enTira(Icono.HOJAS, "Toda", Color.BLACK, this::todaLaHoja);
        enTira(Icono.RESALTAR, "Resaltar", 0xFFF9A825, () -> { TextoHoja t = visor.textos.get(visor.selHoja); if (t == null) return; Marca m = new Marca(Marca.RESALTE, visor.selHoja); m.color = visor.colorResalte; m.cuadros.addAll(t.cuadros(visor.selA, visor.selB)); visor.soltarSeleccion(); visor.poner(m); modo(Visor.VER); });
        enTira(Icono.TEXTO, "Cambiar", Color.BLACK, this::cambiarTexto);
        enTira(Icono.LEER, "Leer", 0xFF2E7D32, () -> { int h = visor.selHoja, a = visor.selA; modo(Visor.VER); leerDesde(h, a); });
        enTira(Icono.WHATSAPP, "WhatsApp", 0xFF1B8E3E, () -> aWhatsapp(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, escogido())));
        enTira(Icono.CERRAR, "Quitar", 0xFF555555, () -> { visor.soltarSeleccion(); if (visor.modo == Visor.COPIAR) tiraCopiar(); else quitarTira(); });
    }
    /** Tapa con blanco lo escogido y pone encima el texto corregido, del mismo tamaño. */
    private void cambiarTexto() {
        TextoHoja t = visor.textos.get(visor.selHoja); if (t == null) return; List<RectF> r = t.cuadros(visor.selA, visor.selB); if (r.isEmpty()) return;
        Marca m = new Marca(Marca.TEXTO, visor.selHoja); RectF c = new RectF(r.get(0)); for (RectF x : r) c.union(x);
        m.tapa = true; m.texto = escogido(); m.letra = 12; m.medirTexto();
        m.letra = Math.max(4, Math.min(90, 12 * c.width() / Math.max(1, m.w - 6))); m.medirTexto(); // del mismo ancho que lo de abajo
        RectF u = r.get(0); m.x = c.left - 3; m.y = Math.min(c.top, u.top + u.height() * 0.79f - 2 - m.letra); m.w = Math.max(m.w, c.width() + 6); m.h = Math.max(m.h, c.bottom - m.y);
        visor.soltarSeleccion(); modo(Visor.VER); editor(m, true);
    }

    // ---------- texto y firma ----------
    private void escribir(Marca m) {
        boolean nueva = m == null;
        if (nueva) { float[] c = visor.centro(); if (c == null) return; m = new Marca(Marca.TEXTO, (int) c[0]); m.x = c[1]; m.y = c[2]; m.letra = 13; }
        editor(m, nueva);
    }
    private void editor(Marca m, boolean nueva) {
        EditText e = campo("Escriba aquí", m.texto); e.setSingleLine(false); e.setMinLines(2); e.setGravity(Gravity.TOP); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.addView(e);
        LinearLayout f = fila(); f.setPadding(0, dp(8), 0, dp(4)); f.setGravity(Gravity.CENTER_VERTICAL); int[] cs = {0xFF000000, 0xFF1A237E, 0xFFD50000}; int[] col = {m.color}; View[] vs = new View[3];
        for (int i = 0; i < 3; i++) { final int k = i; vs[i] = new View(this); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(36), dp(36)); p.rightMargin = dp(14); f.addView(vs[i], p); vs[i].setOnClickListener(v -> { col[0] = cs[k]; bolas(vs, cs, col[0]); }); }
        bolas(vs, cs, col[0]);
        CheckBox tapa = new CheckBox(this); tapa.setText("Tapar lo de abajo"); tapa.setTextSize(15); tapa.setTextColor(Color.BLACK); tapa.setChecked(m.tapa); f.addView(tapa); l.addView(f);
        l.addView(letra("Después lo mueve con el dedo y lo agranda con la bolita azul.", 13, 0xFF333333, false));
        final float cx = m.x, cy = m.y;
        cuadro(nueva ? "T  Escribir en la hoja" : "T  Corregir el texto", l, "Poner", () -> {
            String s = e.getText().toString(); if (s.trim().isEmpty()) { if (!nueva) { visor.marcas.remove(m); visor.marcada = null; visor.invalidate(); cambio(); } return; }
            float wa = m.w, ha = m.h; boolean estaba = m.tapa;
            m.texto = s; m.color = col[0]; m.tapa = tapa.isChecked(); m.medirTexto(); if (m.tapa && estaba) { m.w = Math.max(m.w, wa); m.h = Math.max(m.h, ha); }
            if (nueva && !estaba) { float W = visor.ancho(m.hoja), H = visor.alto(m.hoja); if (m.w > W * 0.92f) { m.letra = Math.max(6, m.letra * W * 0.92f / m.w); m.medirTexto(); } m.x = Math.max(2, Math.min(W - m.w - 2, cx - m.w / 2)); m.y = Math.max(2, Math.min(H - m.h - 2, cy - m.h / 2)); }
            if (nueva) visor.poner(m); else cambio();
            visor.marcada = m; visor.invalidate(); tiraMover();
        });
        teclado(e, true);
    }
    private void bolas(View[] vs, int[] cs, int cual) { for (int i = 0; i < vs.length; i++) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(cs[i]); g.setStroke(dp(4), cs[i] == cual ? 0xFFFF9800 : Color.WHITE); vs[i].setBackground(g); } }

    File archivoFirma() { return new File(getFilesDir(), "firma.png"); }
    private void firmar() {
        boolean hay = archivoFirma().exists(); List<String> o = new ArrayList<>(); List<Runnable> r = new ArrayList<>();
        if (hay) { o.add("✍  Poner mi firma"); r.add(() -> ponerImagen(archivoFirma(), 0.28f)); }
        o.add(hay ? "✏  Hacer otra firma" : "✏  Hacer mi firma con el dedo"); r.add(this::hacerFirma);
        o.add("📷  Sacar la firma de una foto"); r.add(() -> pedirImagen(FOTOFIRMA));
        o.add("🖼  Poner un sello o una foto"); r.add(() -> pedirImagen(SELLO));
        o.add("📅  Poner la fecha de hoy"); r.add(() -> { float[] c = visor.centro(); if (c == null) return; Marca m = new Marca(Marca.TEXTO, (int) c[0]); m.texto = new SimpleDateFormat("d 'de' MMMM 'de' yyyy", new Locale("es", "CO")).format(new Date()); m.letra = 12; m.medirTexto(); m.x = Math.max(2, c[1] - m.w / 2); m.y = c[2]; visor.poner(m); visor.marcada = m; tiraMover(); });
        lista("Firmar", o, r);
    }
    private void ponerImagen(File f, float parte) {
        BitmapFactory.Options op = new BitmapFactory.Options(); op.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), op); if (op.outWidth <= 0) { aviso("No se pudo leer la imagen"); return; }
        try { if (f.equals(archivoFirma())) { File n = new File(carpeta, "img_" + f.lastModified() + ".png"); if (!n.exists()) Guardados.copiar(f, n); f = n; } } catch (Exception e) { return; }
        float[] c = visor.centro(); if (c == null) return; Marca m = new Marca(Marca.IMAGEN, (int) c[0]); m.archivo = f.getPath(); m.w = visor.ancho(m.hoja) * parte; m.h = m.w * op.outHeight / op.outWidth;
        m.x = Math.max(0, c[1] - m.w / 2); m.y = Math.max(0, c[2] - m.h / 2); visor.poner(m); visor.marcada = m; visor.invalidate(); tiraMover();
    }
    private void pedirImagen(int req) { try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), req); } catch (Exception e) { aviso("No se pudo abrir la galería"); } }
    private void hacerFirma() {
        final Path tr = new Path(); final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xFF0A0A40); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(3)); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        final boolean[] algo = {false};
        View v = new View(this) {
            float ax, ay;
            @Override protected void onDraw(Canvas c) { c.drawPath(tr, p); }
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { getParent().requestDisallowInterceptTouchEvent(true); tr.moveTo(ax = e.getX(), ay = e.getY()); }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) { algo[0] = true; float x = e.getX(), y = e.getY(); tr.quadTo(ax, ay, (ax + x) / 2, (ay + y) / 2); ax = x; ay = y; }
                invalidate(); return true;
            }
        };
        v.setContentDescription("Recuadro de la firma"); GradientDrawable g = new GradientDrawable(); g.setColor(Color.WHITE); g.setStroke(dp(2), ROJO); g.setCornerRadius(dp(8)); v.setBackground(g);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.addView(letra("Firme con el dedo dentro del recuadro", 15, Color.BLACK, false)); l.addView(v, new LinearLayout.LayoutParams(-1, dp(190)));
        Button b = new Button(this); b.setText("Borrar y firmar otra vez"); b.setAllCaps(false); b.setOnClickListener(x -> { tr.reset(); algo[0] = false; v.invalidate(); }); l.addView(b);
        cuadro("✍  Su firma", l, "Guardar firma", () -> {
            if (!algo[0]) { aviso("No firmó nada"); return; }
            RectF c = new RectF(); tr.computeBounds(c, true); c.inset(-dp(4), -dp(4));
            Bitmap bm = Bitmap.createBitmap(Math.max(1, (int) c.width()), Math.max(1, (int) c.height()), Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(bm); cv.translate(-c.left, -c.top); cv.drawPath(tr, p); guardarFirma(bm);
        });
    }
    private void guardarFirma(Bitmap b) { try (FileOutputStream o = new FileOutputStream(archivoFirma())) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } catch (Exception e) { aviso("No se pudo guardar la firma"); return; } ponerImagen(archivoFirma(), 0.28f); }
    private Bitmap leerImagen(Uri u, int max) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; try (InputStream i = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(i, null, o); }
        o.inJustDecodeBounds = false; o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) o.inSampleSize *= 2;
        try (InputStream i = getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(i, null, o); }
    }
    /** Deja solo la tinta (sin el papel) y recorta lo que sobra. */
    static Bitmap soloTinta(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(); int[] q = new int[w * h]; b.getPixels(q, 0, w, 0, 0, w, h); long s = 0; for (int c : q) s += (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
        float med = s / (float) q.length, hi = Math.min(215, med - 25), lo = hi - 70; int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int i = 0; i < q.length; i++) {
            int c = q[i], g = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10, a = g >= hi ? 0 : g <= lo ? 255 : Math.round((hi - g) / (hi - lo) * 255);
            q[i] = Color.argb(a, Math.min(60, Color.red(c)), Math.min(60, Color.green(c)), Math.min(90, Color.blue(c))); if (a > 60) { int x = i % w, y = i / w; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        }
        if (x1 < x0) return null; Bitmap r = Bitmap.createBitmap(q, w, h, Bitmap.Config.ARGB_8888); return Bitmap.createBitmap(r, x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    // ---------- leer en voz alta ----------
    private void leer() {
        Lector l = Lector.de(this); if (l.prendido) { l.parar(); quitarTira(); return; }
        if (l.motor() == null) { sinAcapela(); return; }
        int h = visor.hojaActual(); leerDesde(h, 0);
    }
    private void leerDesde(int h, int a) {
        Lector l = Lector.de(this); if (l.motor() == null) { sinAcapela(); return; }
        aviso("Preparando la voz…");
        l.conMotor(bien -> {
            if (!bien) { aviso("La voz " + l.nombreVoz() + " no quiso prender. Abra Acapela una vez y vuelva a tocar Leer"); return; }
            l.empezar(new Lector.Hoja() { public void frases(int hoja, Lector.Listas x) { conTexto(hoja, x); } public int cuantas() { return visor.hojas(); } }, h, a);
            tiraLeer(); prender("Leer");
        });
    }
    private final Lector.Avisos lectura = new Lector.Avisos() {
        public void frase(int hoja, int a, int b) { boolean otra = visor.leeHoja != hoja || visor.leeA != a; visor.leeHoja = hoja; visor.leeA = a; visor.leeB = b; TextoHoja t = visor.textos.get(hoja); if (t != null && otra) { List<RectF> r = t.cuadros(a, b); if (!r.isEmpty()) visor.mostrar(hoja, r.get(0), false); } visor.invalidate(); }
        public void estado() { if (!Lector.de(MainActivity.this).prendido) { visor.leeHoja = -1; visor.invalidate(); if (estadoTira.equals("leer")) { estadoTira = ""; tiraS.setVisibility(View.GONE); prender(""); } } else if (estadoTira.equals("leer") || estadoTira.isEmpty()) tiraLeer(); }
        public void aviso(String s) { MainActivity.this.aviso(s); }
    };
    private String leerPintado = "";
    private void tiraLeer() {
        Lector l = Lector.de(this); String como = l.sonando + "/" + l.vel() + "/" + l.nombreVoz(); if (estadoTira.equals("leer") && como.equals(leerPintado) && tira.getChildCount() > 0) return; leerPintado = como;
        nuevaTira("leer");
        enTira(Icono.ATRAS, "Atrás", Color.BLACK, () -> l.saltar(-1)); enTira(l.sonando ? Icono.PAUSA : Icono.PLAY, l.sonando ? "Pausa" : "Seguir", 0xFF2E7D32, l::pausar); enTira(Icono.SIGUE, "Adelante", Color.BLACK, () -> l.saltar(1));
        tira.addView(chico("−", "Más lento", () -> { l.ponerVel(l.vel() - 0.1f); tiraLeer(); })); TextView v = letra(Math.round(l.vel() * 100) + " %", 14, Color.BLACK, true); v.setGravity(Gravity.CENTER); v.setMinWidth(dp(46)); tira.addView(v); tira.addView(chico("+", "Más rápido", () -> { l.ponerVel(l.vel() + 0.1f); tiraLeer(); }));
        tira.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); enTira(Icono.LEER, "Voz", 0xFF1565C0, this::voz); enTira(Icono.CERRAR, "Parar", ROJO, () -> { l.parar(); quitarTira(); prender(""); });
    }
    private TextView chico(String s, String d, Runnable r) { TextView t = letra(s, 22, Color.BLACK, true); t.setGravity(Gravity.CENTER); t.setMinWidth(dp(36)); t.setMinHeight(dp(42)); t.setContentDescription(d); t.setOnClickListener(v -> r.run()); return t; }
    private void sinAcapela() {
        List<String> o = new ArrayList<>(); List<Runnable> r = new ArrayList<>();
        o.add("⚙  Abrir los ajustes de voz del celular"); r.add(() -> { try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); } catch (Exception e) { aviso("No se pudieron abrir los ajustes"); } });
        for (String[] m : Lector.motores(this)) { o.add("🗣  Usar " + m[0]); r.add(() -> { Lector.de(this).escogerMotor(m[1]); leer(); }); }
        lista("No encontré la voz de Antonio (Acapela)\n\nRevise que Acapela esté instalada en este celular. No cambio de voz sin que usted diga:", o, r);
    }
    private void voz() {
        Lector l = Lector.de(this); if (l.motor() == null) { sinAcapela(); return; }
        l.conMotor(b -> {
            List<String> o = new ArrayList<>(); List<Runnable> r = new ArrayList<>(); String mio = l.motor();
            if (b) { int k = 0; for (String v : l.voces()) { if (k++ > 40) break; o.add("🗣  " + v.replace('_', ' ')); r.add(() -> { l.escogerVoz(v); l.probar(); tiraSiLee(); }); } }
            for (String[] m : Lector.motores(this)) if (!m[1].equals(mio)) { o.add("➜  Usar " + m[0]); r.add(() -> { boolean s = l.prendido; l.parar(); l.escogerMotor(m[1]); if (s) leer(); else voz(); }); }
            o.add(l.latino() ? "☑  Acento latino (sin «th»)" : "☐  Acento latino (sin «th»)"); r.add(() -> { l.ponerLatino(!l.latino()); l.probar(); });
            lista("Voz: " + l.nombreVoz(), o, r);
        });
    }
    private void tiraSiLee() { if (Lector.de(this).prendido) tiraLeer(); }

    // ---------- guardar, imprimir, mandar ----------
    /** El PDF con todo lo que se le puso. Se arma en «hilo». */
    private File hornear(boolean plano) throws Exception {
        File f = hornear(), ver = new File(carpeta, "ver.pdf"); if (!plano || !ver.exists()) return f;
        File t = new File(getCacheDir(), "plano.pdf"); try (PDDocument d = Pdf.abrir(f, "")) { Pdf.aplanar(d); d.save(t); } return t;
    }
    private File hornear() throws Exception {
        List<Marca> ms = new ArrayList<>(visor.marcas); File doc = new File(carpeta, "doc.pdf"); if (ms.isEmpty()) return doc;
        File dir = new File(getCacheDir(), "sale"); dir.mkdirs(); File f = new File(dir, nombre + ".pdf");
        try (PDDocument d = Pdf.abrir(doc, "")) { Pdf.pegar(d, ms); d.save(f); }
        return f;
    }
    private interface ConArchivo { void con(File f) throws Exception; }
    private void conHorneado(String mensaje, ConArchivo c) { conHorneado(mensaje, false, c); }
    private void conHorneado(String mensaje, boolean plano, ConArchivo c) { visor.marcada = null; visor.invalidate(); espera(mensaje); hilo.execute(() -> { try { c.con(hornear(plano)); } catch (Throwable e) { android.util.Log.w("ChpPdf", "sale", e); aviso("No se pudo: " + e.getMessage()); } finally { espera(null); } }); }
    private void guardar(Runnable despues) {
        EditText e = campo("Nombre del PDF", nombre);
        cuadro("💾  Guardar PDF", e, "Guardar", () -> {
            String n = limpio(e.getText().toString()); conHorneado("Guardando…", f -> {
                String d; try (InputStream i = new FileInputStream(f)) { d = Guardados.enDescargas(this, "ChpPdf", n + ".pdf", "application/pdf", i); }
                aviso("✔ Guardado en " + d); runOnUiThread(() -> { sinGuardar = false; nombre = n; tNombre.setText(n); anotar(); if (despues != null) despues.run(); });
            });
        });
    }
    private void imprimir() {
        conHorneado("Preparando la impresión…", true, f -> {
            File c = new File(getCacheDir(), "imprime.pdf"); Guardados.copiar(f, c); final int n = visor.hojas();
            runOnUiThread(() -> ((PrintManager) getSystemService(PRINT_SERVICE)).print("ChpPdf " + nombre, new PrintDocumentAdapter() {
                @Override public void onLayout(PrintAttributes a, PrintAttributes b, CancellationSignal s, LayoutResultCallback r, Bundle x) { if (s.isCanceled()) { r.onLayoutCancelled(); return; } r.onLayoutFinished(new PrintDocumentInfo.Builder(nombre + ".pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(n).build(), !b.equals(a)); }
                @Override public void onWrite(PageRange[] p, ParcelFileDescriptor o, CancellationSignal s, WriteResultCallback r) { try (InputStream i = new FileInputStream(c); FileOutputStream q = new FileOutputStream(o.getFileDescriptor())) { Guardados.copiar(i, q); r.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES}); } catch (Exception e) { r.onWriteFailed(e.getMessage()); } }
            }, new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_LETTER).build()));
        });
    }
    private Uri uri(File f) { return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f); }
    private void whatsapp() {
        int n = visor.hojas(); List<String> o = new ArrayList<>(); List<Runnable> r = new ArrayList<>();
        o.add("📄  Mandar el PDF"); r.add(() -> mandarPdf(true));
        o.add(n == 1 ? "🖼  Mandar la hoja como foto" : "🖼  Mandar esta hoja como foto"); r.add(() -> mandarFotos(visor.hojaActual(), visor.hojaActual() + 1));
        if (n > 1) { o.add("🖼  Mandar las " + Math.min(n, 30) + " hojas como fotos"); r.add(() -> mandarFotos(0, Math.min(n, 30))); }
        o.add("➜  Mandar el PDF por otra aplicación"); r.add(() -> mandarPdf(false)); lista("WhatsApp", o, r);
    }
    private void mandarPdf(boolean ws) {
        conHorneado("Preparando…", f -> { File dir = new File(getCacheDir(), "sale"); dir.mkdirs(); File s = new File(dir, nombre + ".pdf"); if (!s.equals(f)) Guardados.copiar(f, s);
            Intent i = new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri(s)); i.setClipData(ClipData.newRawUri("", uri(s))); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); runOnUiThread(() -> { if (ws) aWhatsapp(i); else startActivity(Intent.createChooser(i, "Mandar el PDF")); }); });
    }
    private void mandarFotos(int a, int b) {
        conHorneado("Haciendo las fotos…", f -> { File dir = new File(getCacheDir(), "sale"); dir.mkdirs(); ArrayList<Uri> us = new ArrayList<>(); Visor v = visor;
            for (int i = a; i < b; i++) { espera("Foto " + (i - a + 1) + " de " + (b - a) + "…"); Bitmap m = v.pintar(i, 1400); Canvas c = new Canvas(m); float k = 1400f / v.ancho(i); c.scale(k, k); for (Marca x : new ArrayList<>(v.marcas)) if (x.hoja == i) x.dibujar(c, false); File s = new File(dir, nombre + "_hoja" + (i + 1) + ".jpg"); try (FileOutputStream o = new FileOutputStream(s)) { m.compress(Bitmap.CompressFormat.JPEG, 86, o); } m.recycle(); us.add(uri(s)); }
            Intent i = us.size() == 1 ? new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, us.get(0)) : new Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, us); i.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); ClipData cd = ClipData.newRawUri("", us.get(0)); for (int k = 1; k < us.size(); k++) cd.addItem(new ClipData.Item(us.get(k))); i.setClipData(cd); runOnUiThread(() -> aWhatsapp(i)); });
    }
    private void aWhatsapp(Intent i) { for (String p : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) try { startActivity(new Intent(i).setPackage(p)); return; } catch (Exception ignored) {} aviso("No encontré WhatsApp en este celular"); }

    // ---------- hojas ----------
    private void hojas() {
        Lector.de(this).parar();
        conHorneado("Abriendo las hojas…", true, f -> { File c = new File(getCacheDir(), "hojas_entra.pdf"); Guardados.copiar(f, c); runOnUiThread(() -> startActivityForResult(new Intent(this, HojasActivity.class).putExtra("ruta", c.getPath()).putExtra("nombre", nombre), HOJAS)); });
    }
    /** Cambia el PDF abierto por uno nuevo (lo que se le había puesto ya viene pegado). */
    private void reemplazar(File f, String n, boolean pendiente) {
        try {
            File vieja = carpeta, d = new File(raizAbiertos(), "nuevo_" + System.currentTimeMillis()); d.mkdirs();
            Guardados.copiar(f, new File(d, "doc.pdf")); f.delete();
            JSONObject o = info(d); o.put("nombre", n).put("sinGuardar", pendiente); escribirTexto(new File(d, "info.json"), o.toString()); if (vieja != null) o.put("pos", visor.posicion()); escribirTexto(new File(d, "info.json"), o.toString()); visor.marcas.clear(); carpeta = null; abrirCarpeta(d); if (vieja != null) borrar(vieja);
        } catch (Exception e) { aviso("No se pudo: " + e.getMessage()); }
    }
    private void girar(boolean todas) {
        int h = visor.hojaActual(); conHorneado("Girando…", f -> { File t = new File(getCacheDir(), "girado.pdf"); try (PDDocument d = Pdf.abrir(f, "")) { for (int i = 0; i < d.getNumberOfPages(); i++) if (todas || i == h) { PDPage p = d.getPage(i); p.setRotation((p.getRotation() + 90) % 360); } d.save(t); } runOnUiThread(() -> { reemplazar(t, nombre, true); visor.post(() -> visor.irA(h)); }); });
    }
    private void ponerClave() {
        EditText e = campo("Clave nueva", ""); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        cuadro("🔒  Guardar una copia con clave", e, "Guardar con clave", () -> { String k = e.getText().toString(); if (k.length() < 3) { aviso("Ponga una clave de 3 letras o números, o más"); return; }
            conHorneado("Poniendo la clave…", f -> { File t = new File(getCacheDir(), "clave.pdf"); try (PDDocument d = Pdf.abrir(f, "")) { Pdf.clave(d, k); d.save(t); } String s; try (InputStream i = new FileInputStream(t)) { s = Guardados.enDescargas(this, "ChpPdf", nombre + " con clave.pdf", "application/pdf", i); } t.delete(); aviso("🔒 Guardado en " + s); }); });
        teclado(e, true);
    }
    private void formulario() {
        espera("Buscando casillas…"); final File doc = new File(carpeta, "doc.pdf");
        hilo.execute(() -> {
            final List<String[]> cs = new ArrayList<>(); // nombre completo, título, tipo, valor
            try (PDDocument d = Pdf.abrir(doc, "")) { PDAcroForm a = d.getDocumentCatalog().getAcroForm(); if (a != null) for (PDField f : a.getFieldTree()) { boolean t = f instanceof PDTextField || f instanceof PDChoice, k = f instanceof PDCheckBox; if ((!t && !k) || f.isReadOnly()) continue; String ti = f.getAlternateFieldName(); cs.add(new String[]{f.getFullyQualifiedName(), ti == null || ti.isEmpty() ? f.getPartialName() : ti, k ? "k" : "t", k ? String.valueOf(((PDCheckBox) f).isChecked()) : f.getValueAsString()}); } } catch (Throwable e) { android.util.Log.w("ChpPdf", "form", e); }
            espera(null);
            runOnUiThread(() -> {
                if (cs.isEmpty()) { mensaje("Este PDF no tiene casillas para llenar", "Pero sí puede escribir encima: toque «Texto», escriba y póngalo donde va."); return; }
                LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); final List<View> vs = new ArrayList<>();
                for (String[] c : cs) if (c[2].equals("k")) { CheckBox b = new CheckBox(this); b.setText(c[1]); b.setTextSize(17); b.setTextColor(Color.BLACK); b.setChecked(c[3].equals("true")); l.addView(b); vs.add(b); } else { l.addView(letra(c[1], 14, 0xFF333333, true)); EditText e = campo("", c[3]); l.addView(e); vs.add(e); }
                cuadro("📋  Llenar las casillas", l, "Llenar", () -> conHorneado("Llenando…", f -> { File t = new File(getCacheDir(), "lleno.pdf");
                    try (PDDocument d = Pdf.abrir(f, "")) { PDAcroForm a = d.getDocumentCatalog().getAcroForm(); int mal = 0; for (int i = 0; i < cs.size(); i++) try { PDField x = a.getField(cs.get(i)[0]); if (x instanceof PDCheckBox) { if (((CheckBox) vs.get(i)).isChecked()) ((PDCheckBox) x).check(); else ((PDCheckBox) x).unCheck(); } else { String s = ((EditText) vs.get(i)).getText().toString(); if (!s.equals(cs.get(i)[3])) x.setValue(s); } } catch (Exception e) { mal++; android.util.Log.w("ChpPdf", "casilla", e); } d.save(t); if (mal > 0) aviso(mal + " casillas no se dejaron llenar: escríbalas con «Texto»"); }
                    runOnUiThread(() -> reemplazar(t, nombre, true)); }));
            });
        });
    }

    // ---------- menú ----------
    private void menu() {
        List<String> o = new ArrayList<>(); List<Runnable> r = new ArrayList<>(); boolean hay = carpeta != null && inicio.getVisibility() != View.VISIBLE;
        o.add("📂  Abrir otro PDF"); r.add(this::escoger); o.add("📷  Escanear papel"); r.add(this::escanear);
        if (hay) {
            o.add("🏠  Ir al inicio (recientes)"); r.add(() -> { anotar(); Lector.de(this).parar(); carpeta = null; visor.cerrar(); verInicio(); });
            o.add("🔢  Ir a la hoja…"); r.add(this::irAHoja); o.add("↻  Girar esta hoja"); r.add(() -> girar(false)); if (visor.hojas() > 1) { o.add("↻  Girar todas las hojas"); r.add(() -> girar(true)); }
            o.add("📋  Llenar formulario"); r.add(this::formulario); o.add("🔒  Poner clave"); r.add(this::ponerClave); o.add("↶  Deshacer lo último"); r.add(this::deshacer);
        }
        o.add(visor.noche ? "☀  Quitar modo noche" : "🌙  Modo noche"); r.add(() -> { visor.noche = !visor.noche; prefs.edit().putBoolean("noche", visor.noche).apply(); visor.invalidate(); });
        o.add("🗣  Voz para leer: " + Lector.de(this).nombreVoz()); r.add(this::voz); o.add("↔  Que WhatsApp use otro lector"); r.add(this::otroLector); o.add("❓  Ayuda"); r.add(this::ayuda);
        lista("ChpPdf  v" + VER, o, r);
    }
    private void irAHoja() { EditText e = campo("Número, de 1 a " + visor.hojas(), ""); e.setInputType(InputType.TYPE_CLASS_NUMBER); cuadro("Ir a la hoja", e, "Ir", () -> { try { visor.irA(Math.max(1, Math.min(visor.hojas(), Integer.parseInt(e.getText().toString()))) - 1); } catch (Exception ignored) {} }); teclado(e, true); }
    private void otroLector() {
        TextView t = letra("1. Toque «Abrir ajustes».\n2. Toque «Abrir de forma predeterminada».\n3. Toque «Borrar valores predeterminados».\n4. Abra un PDF en WhatsApp: el celular le pregunta con cuál. Escoja y toque «Siempre».", 16, Color.BLACK, false); t.setLineSpacing(0, 1.2f);
        cuadro("Que WhatsApp use otro lector", t, "Abrir ajustes", () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }
    private void ayuda() {
        mensaje("Ayuda de ChpPdf", "Leer: pase las hojas con el dedo. Con dos dedos hace lupa, o toque dos veces.\n\n🔍 Buscar: escriba una palabra y salen todas las que hay.\n\nResaltar: pase el dedo sobre las letras.\n\nDibujar: raye con un dedo. Con dos dedos mueve la hoja.\n\nTexto y Firmar: quedan en la hoja; arrástrelos con el dedo, agrándelos con la bolita azul y quítelos con la roja.\n\nCopiar: pase el dedo sobre las letras. Ahí mismo puede cambiar un texto: se tapa y se escribe encima.\n\nLeer: lee en voz alta con Antonio de Acapela, también con la pantalla apagada.\n\nHojas: juntar, quitar, girar y ordenar hojas.\n\nGuardar: queda en Descargas/ChpPdf. El original no se toca.\n\nSi el PDF es una foto (escaneado), ChpPdf reconoce las letras solo, sin internet. La letra a mano no la entiende bien: para eso está ChpScanPaper.");
    }

    // ---------- cuadros ----------
    private EditText campo(String pista, String s) { EditText e = new EditText(this); e.setHint(pista); e.setText(s); e.setTextSize(18); e.setTextColor(Color.BLACK); e.setSelection(e.length()); e.setSingleLine(true); return e; }
    private AlertDialog cuadro(String t, View v, String si, Runnable r) {
        ScrollView s = new ScrollView(this); FrameLayout f = new FrameLayout(this); f.setPadding(dp(20), dp(10), dp(20), 0); f.addView(v); s.addView(f);
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert).setTitle(t).setView(s).setNegativeButton("Cancelar", null).setPositiveButton(si, (x, y) -> r.run()).create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); d.show(); return d;
    }
    private void preguntar(String t, String si, Runnable r) { cuadro("ChpPdf", letra(t, 17, Color.BLACK, false), si, r); }
    private void mensaje(String t, String s) { TextView v = letra(s, 16, Color.BLACK, false); v.setLineSpacing(0, 1.15f); ScrollView sc = new ScrollView(this); v.setPadding(dp(20), dp(10), dp(20), dp(10)); sc.addView(v); new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert).setTitle(t).setView(sc).setPositiveButton("Entendido", null).show(); }
    private void lista(String t, List<String> o, List<Runnable> r) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); ScrollView s = new ScrollView(this); s.addView(l);
        TextView ti = letra(t, 18, Color.WHITE, true); ti.setBackgroundColor(ROJO); ti.setPadding(dp(18), dp(14), dp(18), dp(14));
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert).setCustomTitle(ti).setView(s).setNegativeButton("Cerrar", null).create();
        for (int i = 0; i < o.size(); i++) { final int k = i; TextView x = letra(o.get(i), 17, Color.BLACK, false); x.setPadding(dp(18), dp(12), dp(12), dp(12)); x.setOnClickListener(v -> { d.dismiss(); r.get(k).run(); }); l.addView(x); View y = new View(this); y.setBackgroundColor(0xFFE6E6E6); l.addView(y, new LinearLayout.LayoutParams(-1, 1)); }
        d.show();
    }

    // ---------- volver y cerrar ----------
    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d); if (res != RESULT_OK || d == null) return;
        try {
            if (req == ABRIR) abrirUri(d.getData(), false);
            else if (req == ESCANER) { if (d.getData() != null) abrirUri(d.getData(), false); }
            else if (req == HOJAS) { String ruta = d.getStringExtra("ruta"); if (ruta != null) { if (inicio.getVisibility() == View.VISIBLE) carpeta = null; reemplazar(new File(ruta), limpio(String.valueOf(d.getStringExtra("nombre"))), true); } }
            else if (carpeta != null) { Bitmap b = leerImagen(d.getData(), 1000); if (req == FOTOFIRMA) { Bitmap t = soloTinta(b); if (t == null) aviso("No encontré la firma en la foto"); else guardarFirma(t); } else { File f = new File(carpeta, "img_" + System.currentTimeMillis() + ".png"); try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } ponerImagen(f, 0.35f); } }
        } catch (Exception e) { aviso("No se pudo: " + e.getMessage()); }
    }
    @Override public void onBackPressed() {
        if (tiraBuscar.getVisibility() == View.VISIBLE) { cerrarBuscar(); return; }
        if (visor.marcada != null) { visor.marcada = null; visor.invalidate(); quitarTira(); return; }
        if (visor.modo != Visor.VER || visor.selHoja >= 0) { modo(Visor.VER); return; }
        if (carpeta != null && inicio.getVisibility() != View.VISIBLE && !deAfuera) { anotar(); Lector.de(this).parar(); carpeta = null; visor.cerrar(); verInicio(); return; }
        moveTaskToBack(true);
    }
    private void cerrarApp() {
        Lector.de(this).parar();
        if (carpeta == null || !sinGuardar || inicio.getVisibility() == View.VISIBLE) { finishAndRemoveTask(); return; }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("¿Guardar los cambios?").setMessage("Si no los guarda ahora, quedan esperando en Recientes.").setNegativeButton("Salir así", (a, b) -> finishAndRemoveTask()).setPositiveButton("Guardar", (a, b) -> guardar(this::finishAndRemoveTask)).show();
    }
}
