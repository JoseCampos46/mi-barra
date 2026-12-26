package co.jose.chpwindows;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * v8: botón Claude. Cuaderno tipo correo (para Claude, asunto, mensaje, adjuntos).
 * Arma UN solo archivo liviano en Descargas/MiBarra/Claude/Enviados, que Jose sube a mano
 * al chat del proyecto ChpWindows. También lee el archivo de respuesta de Claude.
 */
public class ClaudeActivity extends Activity {

    static final String ENVIADOS = "MiBarra/Claude/Enviados";
    static final int ADJUNTAR = 1, FOTO = 2, RESPUESTA = 3;

    private EditText asunto, mensaje;
    private TextView cuantos;
    private final List<Uri> adjuntos = new ArrayList<>();
    private Uri fotoUri;

    // ------------------------------------------------------------ si la app se cae

    /** Si ChpWindows se cae, deja un archivito en Claude/Enviados para mandárselo a Claude. */
    private static boolean vigilando;

    static void vigilarFallas(Context c) {
        if (vigilando) return;
        vigilando = true;
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((h, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String t = "PARA: Claude (proyecto ChpWindows)\nDE: Chepe Gallego · ChpWindows v" + version(app)
                        + "\nFECHA: " + fecha() + "\nASUNTO: ChpWindows se cerró sola\n"
                        + "Celular: " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + "\n\n" + sw;
                guardar(app, "Claude_ChpWindows_falla_" + fecha() + ".txt", "text/plain", t.getBytes("UTF-8"));
            } catch (Throwable ignored) {}
            if (antes != null) antes.uncaughtException(h, e);
        });
    }

    static String fecha() { return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()); }

    static String version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    static Uri guardar(Context c, String nombre, String mime, byte[] datos) throws Exception {
        ContentResolver cr = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, nombre);
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + ENVIADOS);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (u == null) throw new Exception("no se pudo crear el archivo");
        try (OutputStream os = cr.openOutputStream(u)) { os.write(datos); }
        ContentValues ok = new ContentValues();
        ok.put(MediaStore.MediaColumns.IS_PENDING, 0);
        cr.update(u, ok, null, null);
        return u;
    }

    // ------------------------------------------------------------ pantalla

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable fondo(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    private TextView boton(String s, int bg, int fg, Runnable r) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setTextColor(fg);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(14), dp(6), dp(14));
        t.setBackground(fondo(bg, 12));
        t.setOnClickListener(v -> r.run());
        return t;
    }

    private LinearLayout fila(View... vs) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.HORIZONTAL);
        f.setPadding(dp(10), dp(4), dp(10), dp(4));
        for (int i = 0; i < vs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.setMarginStart(dp(8));
            f.addView(vs[i], lp);
        }
        return f;
    }

    private EditText campo(String pista, int lineas) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setTextSize(16);
        e.setTextColor(Color.BLACK);
        e.setHintTextColor(0xFF555555);
        e.setBackground(fondo(0xFFF4F4F4, 10));
        e.setPadding(dp(10), dp(10), dp(10), dp(10));
        e.setGravity(Gravity.TOP | Gravity.START);
        if (lineas > 1) {
            e.setMinLines(lineas);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.WHITE);

        // barra de arriba: título y la X
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFFC15F3C);
        top.setPadding(dp(12), dp(8), dp(8), dp(8));
        TextView tit = new TextView(this);
        tit.setText("✉ Claude");
        tit.setTextSize(20);
        tit.setTextColor(Color.WHITE);
        tit.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(tit, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout x = new LinearLayout(this);
        x.setOrientation(LinearLayout.VERTICAL);
        x.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView xi = new TextView(this);
        xi.setText("✕");
        xi.setTextSize(20);
        xi.setTextColor(0xFFE24B4A);
        xi.setTypeface(Typeface.DEFAULT_BOLD);
        xi.setGravity(Gravity.CENTER);
        xi.setBackground(fondo(Color.WHITE, 12));
        x.addView(xi, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView xl = new TextView(this);
        xl.setText("Cerrar");
        xl.setTextSize(11);
        xl.setTextColor(Color.WHITE);
        xl.setTypeface(Typeface.DEFAULT_BOLD);
        x.addView(xl);
        x.setOnClickListener(v -> finish());
        top.addView(x);
        raiz.addView(top);

        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        TextView para = new TextView(this);
        para.setText("Para:  Claude  ·  proyecto ChpWindows");
        para.setTextSize(16);
        para.setTextColor(Color.BLACK);
        para.setTypeface(Typeface.DEFAULT_BOLD);
        para.setPadding(dp(12), dp(10), dp(12), dp(4));
        cuerpo.addView(para);

        asunto = campo("Asunto (ej: analizar este video)", 1);
        mensaje = campo("Mensaje…", 6);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.setMargins(dp(12), dp(6), dp(12), dp(6));
        cuerpo.addView(asunto, cl);
        cuerpo.addView(mensaje, new LinearLayout.LayoutParams(cl));

        cuantos = new TextView(this);
        cuantos.setTextSize(14);
        cuantos.setTextColor(Color.BLACK);
        cuantos.setPadding(dp(12), dp(2), dp(12), dp(2));
        cuerpo.addView(cuantos);
        pintarCuantos();

        cuerpo.addView(fila(
                boton("📎 Adjuntar", 0xFF455A64, Color.WHITE, this::adjuntar),
                boton("📷 Foto", 0xFF1565C0, Color.WHITE, this::tomarFoto),
                boton("📄 Escáner", 0xFF8E24AA, Color.WHITE, this::escaner)));
        cuerpo.addView(fila(boton("📦  Crear el paquete para Claude", 0xFFC15F3C, Color.WHITE, this::crearPaquete)));
        cuerpo.addView(fila(
                boton("📥 Leer respuesta", 0xFFE1F5EE, 0xFF085041, this::leerRespuesta),
                boton("🗑 Borrar enviados", 0xFFF1EFE8, Color.BLACK, this::borrarEnviados)));

        TextView nota = new TextView(this);
        nota.setText("El paquete queda en Descargas/MiBarra/Claude/Enviados. Súbalo a mano al chat del proyecto ChpWindows.");
        nota.setTextSize(14);
        nota.setTextColor(Color.BLACK);
        nota.setBackgroundColor(0xFFFFF4D6);
        nota.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.setMargins(0, dp(10), 0, 0);
        cuerpo.addView(nota, nl);

        ScrollView sv = new ScrollView(this);
        sv.addView(cuerpo);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(raiz);

        String a = getIntent().getStringExtra("asunto");
        if (a != null) asunto.setText(a);
        String m = getIntent().getStringExtra("mensaje");
        if (m != null) mensaje.setText(m);
        String[] adjs = getIntent().getStringArrayExtra("adjuntos");
        if (adjs != null) for (String adj : adjs)
            if (adj != null && new java.io.File(adj).exists()) adjuntos.add(Uri.fromFile(new java.io.File(adj)));
        pintarCuantos();
        if (getIntent().getBooleanExtra("escaner", false)) tomarFoto();
    }

    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void pintarCuantos() {
        cuantos.setText(adjuntos.isEmpty() ? "Sin adjuntos" : "📎 " + adjuntos.size() + (adjuntos.size() == 1 ? " adjunto" : " adjuntos"));
    }

    private void adjuntar() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, ADJUNTAR); } catch (Exception e) { aviso("No se pudo abrir el escogedor de archivos"); }
    }

    /** Foto con la cámara; queda en Descargas/MiBarra/ChpWindows/Escaneos y se adjunta sola. */
    private void tomarFoto() {
        try {
            fotoUri = nuevaFoto(this);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, fotoUri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i, FOTO);
        } catch (Exception e) { aviso("No se pudo abrir la cámara"); }
    }

    static Uri nuevaFoto(Context c) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "Escaneo_" + fecha() + ".jpg");
        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + MainActivity.BASE + "/Escaneos");
        Uri u = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (u == null) throw new Exception("sin archivo");
        return u;
    }

    /** El escáner que ya maneja (ChpEscán); si no está instalado, la cámara. */
    private void escaner() {
        Intent i = getPackageManager().getLaunchIntentForPackage("co.jose.chpescan");
        if (i != null) {
            aviso("Escanee en ChpEscán, guarde, y vuelva aquí a 📎 Adjuntar");
            try { startActivity(i); return; } catch (Exception ignored) {}
        }
        tomarFoto();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == FOTO) {
            if (res == RESULT_OK && fotoUri != null) { adjuntos.add(fotoUri); pintarCuantos(); aviso("📷 Foto adjunta"); }
            else if (fotoUri != null) { try { getContentResolver().delete(fotoUri, null, null); } catch (Exception ignored) {} }
            fotoUri = null;
            return;
        }
        if (res != RESULT_OK || data == null) return;
        if (req == ADJUNTAR) {
            if (data.getClipData() != null) {
                for (int k = 0; k < data.getClipData().getItemCount(); k++) adjuntos.add(data.getClipData().getItemAt(k).getUri());
            } else if (data.getData() != null) adjuntos.add(data.getData());
            pintarCuantos();
        } else if (req == RESPUESTA && data.getData() != null) mostrarRespuesta(data.getData());
    }

    private String nombre(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        String s = u.getLastPathSegment();
        return s == null ? "archivo" : s.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private byte[] leer(Uri u) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(u)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    /** Fotos achicadas (lado mayor 1600 px) para que el paquete pese poco. */
    private byte[] achicar(byte[] crudo) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(crudo, 0, crudo.length, o);
            int lado = Math.max(o.outWidth, o.outHeight), s = 1;
            while (lado / (s * 2) >= 1600) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            Bitmap bm = BitmapFactory.decodeByteArray(crudo, 0, crudo.length, o2);
            if (bm == null) return crudo;
            int m = Math.max(bm.getWidth(), bm.getHeight());
            if (m > 1600) {
                float f = 1600f / m;
                Bitmap b2 = Bitmap.createScaledBitmap(bm, Math.round(bm.getWidth() * f), Math.round(bm.getHeight() * f), true);
                if (b2 != bm) bm.recycle();
                bm = b2;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 82, bo);
            bm.recycle();
            return bo.toByteArray();
        } catch (Throwable t) { return crudo; }
    }

    private void crearPaquete() {
        final String as = asunto.getText().toString().trim();
        final String me = mensaje.getText().toString().trim();
        if (as.isEmpty() && me.isEmpty() && adjuntos.isEmpty()) { aviso("Escriba algo o adjunte un archivo"); return; }
        aviso("📦 Armando el paquete…");
        final List<Uri> lista = new ArrayList<>(adjuntos);
        new Thread(() -> {
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (ZipOutputStream z = new ZipOutputStream(bo)) {
                    String txt = "PARA: Claude (proyecto ChpWindows)\nDE: Chepe Gallego · ChpWindows v" + version(this)
                            + "\nFECHA: " + fecha() + "\nCELULAR: " + Build.MANUFACTURER + " " + Build.MODEL
                            + "\nASUNTO: " + as + "\n\n" + me + "\n";
                    z.putNextEntry(new ZipEntry("mensaje.txt"));
                    z.write(txt.getBytes("UTF-8"));
                    z.closeEntry();
                    int n = 1;
                    for (Uri u : lista) {
                        String nom = nombre(u);
                        String tipo = getContentResolver().getType(u);
                        boolean foto = (tipo != null && tipo.startsWith("image/")) || nom.toLowerCase(Locale.US).endsWith(".jpg");
                        byte[] datos = foto ? achicar(leer(u)) : leer(u);
                        if (foto) nom = nom.replaceAll("\\.[^.]+$", "") + ".jpg";
                        z.putNextEntry(new ZipEntry(String.format(Locale.US, "%02d_%s", n++, nom)));
                        z.write(datos);
                        z.closeEntry();
                    }
                }
                String base = "Claude_ChpWindows_" + fecha() + ".zip";
                guardar(this, base, "application/zip", bo.toByteArray());
                final long kb = Math.max(1, bo.size() / 1024);
                runOnUiThread(() -> {
                    adjuntos.clear();
                    pintarCuantos();
                    asunto.setText("");
                    mensaje.setText("");
                    new AlertDialog.Builder(this)
                            .setTitle("📦 Paquete listo")
                            .setMessage(base + " (" + kb + " KB)\n\nEstá en Descargas/MiBarra/Claude/Enviados.\nÁbralo desde el chat del proyecto ChpWindows con el clip 📎.")
                            .setPositiveButton("Abrir Claude", (d, w) -> {
                                Intent i = getPackageManager().getLaunchIntentForPackage("com.anthropic.claude");
                                if (i != null) startActivity(i); else aviso("No encontré la app Claude");
                            })
                            .setNegativeButton("Listo", null).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> aviso("No se pudo crear el paquete: " + e.getMessage()));
            }
        }).start();
    }

    private void leerRespuesta() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, RESPUESTA); } catch (Exception e) { aviso("No se pudo abrir el escogedor de archivos"); }
    }

    /** Muestra el texto de la respuesta (un .txt, o el .txt que venga dentro de un .zip). */
    private void mostrarRespuesta(Uri u) {
        new Thread(() -> {
            String t;
            try {
                byte[] b = leer(u);
                if (b.length > 1 && b[0] == 'P' && b[1] == 'K') {
                    StringBuilder sb = new StringBuilder();
                    try (ZipInputStream z = new ZipInputStream(new java.io.ByteArrayInputStream(b))) {
                        ZipEntry e;
                        while ((e = z.getNextEntry()) != null) {
                            String n = e.getName().toLowerCase(Locale.US);
                            if (n.endsWith(".txt") || n.endsWith(".md")) {
                                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int k;
                                while ((k = z.read(buf)) > 0) bo.write(buf, 0, k);
                                sb.append(bo.toString("UTF-8")).append("\n\n");
                            }
                        }
                    }
                    t = sb.length() == 0 ? "El paquete no trae texto para leer." : sb.toString();
                } else t = new String(b, "UTF-8");
            } catch (Exception e) { t = "No se pudo leer: " + e.getMessage(); }
            final String txt = t;
            runOnUiThread(() -> {
                TextView tv = new TextView(this);
                tv.setText(txt);
                tv.setTextSize(16);
                tv.setTextColor(Color.BLACK);
                tv.setTextIsSelectable(true);
                tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                ScrollView sv = new ScrollView(this);
                sv.addView(tv);
                new AlertDialog.Builder(this).setTitle("📥 Respuesta de Claude").setView(sv)
                        .setPositiveButton("Cerrar", null).show();
            });
        }).start();
    }

    /** Borra los paquetes que ChpWindows mandó (libera espacio). */
    private void borrarEnviados() {
        new AlertDialog.Builder(this).setTitle("🗑 Borrar enviados")
                .setMessage("¿Borrar los paquetes de ChpWindows que ya mandó a Claude?")
                .setPositiveButton("Borrar", (d, w) -> {
                    int n = 0;
                    try {
                        n = getContentResolver().delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
                                new String[]{"%" + ENVIADOS + "%", "Claude_ChpWindows_%"});
                    } catch (Exception ignored) {}
                    aviso(n == 0 ? "No hay paquetes para borrar" : "🗑 Borrados " + n + " paquetes enviados");
                })
                .setNegativeButton("No", null).show();
    }
}
