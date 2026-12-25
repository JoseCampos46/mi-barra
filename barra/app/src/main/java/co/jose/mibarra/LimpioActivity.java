package co.jose.mibarra;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Versión 91: «Pasar a limpio». Un dibujo a mano queda en líneas; un escrito a mano queda en letra de máquina. Sin pedir escala ni medidas. */
public class LimpioActivity extends Base {
    private static final String LEER = "Eres un transcriptor. Te doy la foto de un escrito a mano en español de Colombia. Escribe exactamente lo que dice, palabra por palabra, con los mismos renglones y en el mismo orden. "
            + "No corrijas la redacción, no resumas, no completes, no inventes y no expliques nada. Deja iguales los números, medidas, precios, nombres y direcciones. "
            + "Cuando no estés seguro de una palabra o de un número, escribe tu mejor lectura entre dobles corchetes, así: [[palabra]]. Si algo no se puede leer, pon [[?]]. "
            + "Si la foto no tiene ningún escrito responde solamente: NO HAY TEXTO. Tu respuesta debe ser únicamente el texto.";
    private static final String LETREROS = "Te doy la foto de un dibujo o plano hecho a mano alzada. Encuentra TODOS los letreros, números y medidas escritos a mano y dime dónde está cada uno. "
            + "Responde solamente con una lista JSON, sin nada más, así: [{\"t\":\"Alcoba 1\",\"c\":[y_arriba,x_izquierda,y_abajo,x_derecha],\"d\":false}]. "
            + "Los números de «c» van de 0 a 1000 sobre el tamaño de la foto. En «t» escribe exactamente lo que dice, sin corregir medidas. Pon «d» en true si no estás seguro de haberlo leído bien. Si no hay letreros responde [].";

    private File archivo;
    private Bitmap foto;
    private int[] gris;
    private List<Lineas.Cosa> cosas = new ArrayList<>();
    private final List<List<Lineas.Cosa>> antes = new ArrayList<>();
    private JSONArray letreros;
    private double giro;
    private int fuerza = 50, pagina = -1;
    private boolean enderezar = true, borrar, leyendo, tocado;
    private Dibujo dibujo;
    private EditText texto;
    private TextView nota;
    private FrameLayout centro;
    private LinearLayout pestanas, barra, abajo;
    private String loLeido;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("✨ Pasar a limpio");
        archivo = new File(String.valueOf(getIntent().getStringExtra("foto")));
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(archivo.getPath(), op);
        if (op.outWidth <= 0) { aviso("No se pudo abrir la foto"); finish(); return; }
        op.inJustDecodeBounds = false;
        op.inSampleSize = Math.max(op.outWidth, op.outHeight) > 3200 ? 2 : 1;
        Bitmap x = BitmapFactory.decodeFile(archivo.getPath(), op);
        float e = 1500f / Math.max(x.getWidth(), x.getHeight());
        foto = Bitmap.createScaledBitmap(x, Math.max(1, Math.round(x.getWidth() * e)), Math.max(1, Math.round(x.getHeight() * e)), true);

        LinearLayout raiz = vertical();
        raiz.setBackgroundColor(Color.WHITE);
        pestanas = horizontal();
        pestanas.setPadding(dp(4), dp(3), dp(4), 0);
        raiz.addView(pestanas);
        barra = horizontal();
        barra.setPadding(dp(4), 0, dp(4), dp(2));
        raiz.addView(barra);
        nota = new TextView(this);
        nota.setTextSize(15);
        nota.setTextColor(Color.BLACK);
        nota.setPadding(dp(10), dp(4), dp(10), dp(4));
        raiz.addView(nota);
        centro = new FrameLayout(this);
        dibujo = new Dibujo(this);
        centro.addView(dibujo, new FrameLayout.LayoutParams(-1, -1));
        texto = new EditText(this);
        texto.setGravity(Gravity.TOP);
        texto.setTextSize(18);
        texto.setTextColor(Color.BLACK);
        texto.setTypeface(Typeface.MONOSPACE);
        texto.setBackgroundColor(Color.WHITE);
        texto.setPadding(dp(12), dp(8), dp(12), dp(8));
        texto.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        texto.setContentDescription("Texto leído");
        centro.addView(texto, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(centro, new LinearLayout.LayoutParams(-1, 0, 1));
        abajo = horizontal();
        abajo.setPadding(dp(3), dp(3), dp(3), dp(3));
        raiz.addView(abajo);
        setContentView(raiz);
        ver(getIntent().getIntExtra("modo", 0));
    }

    @Override
    public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "☰").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return super.onCreateOptionsMenu(m);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() != 1) return super.onOptionsItemSelected(i);
        new AlertDialog.Builder(this).setTitle("ChpScanPaper v" + EscanerActivity.version(this))
                .setItems(new String[]{"🔑  Llave de Gemini (para leer la letra)", "❓  Ayuda"}, (d, k) -> { if (k == 0) startActivity(new Intent(this, LlaveActivity.class)); else ayuda(); }).show();
        return true;
    }

    private void ayuda() {
        new AlertDialog.Builder(this).setTitle("Pasar a limpio").setPositiveButton("Entendido", null).setMessage(
                "DIBUJO: lo hecho a mano alzada queda en líneas derechas. No pide medidas ni escala.\n\n"
                + "• Detalle: con + coge rayas más suaves; con − quita manchas.\n"
                + "• Escuadra: endereza lo que casi está derecho.\n"
                + "• Borrar: toque la línea que sobra.\n"
                + "• Letras: lee los letreros y medidas y los pone en letra de máquina.\n\n"
                + "PARA CLAUDE guarda un solo archivo liviano con las líneas (DXF) y su foto. Lo sube al chat y Claude lo hace a escala real para ChpWork.\n\n"
                + "TEXTO: lo escrito a mano queda en letra de máquina. Lo amarillo es lo que no se leyó con seguridad: revíselo.\n\n"
                + "Las líneas salen sin internet. Para leer letras sí necesita internet: la foto se manda a Gemini, de Google.").show();
    }

    private void ver(int p) {
        pagina = p;
        pestanas.removeAllViews();
        String[] n = {"📐 Dibujo", "✍ Texto", "📷 Foto"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            Button b = boton(n[i], i == p ? 0xFF8E24AA : 0xFF90A4AE);
            b.setOnClickListener(v -> ver(k));
            pestanas.addView(b, new LinearLayout.LayoutParams(0, dp(42), 1));
            ((LinearLayout.LayoutParams) b.getLayoutParams()).setMargins(dp(3), 0, dp(3), 0);
        }
        texto.setVisibility(p == 1 ? View.VISIBLE : View.GONE);
        dibujo.setVisibility(p == 1 ? View.GONE : View.VISIBLE);
        dibujo.soloFoto = p == 2;
        dibujo.invalidate();
        barra.removeAllViews();
        abajo.removeAllViews();
        nota.setVisibility(View.VISIBLE);
        if (p == 0) {
            chico(barra, "−\nDetalle", 0xFF455A64, () -> detalle(-10));
            chico(barra, "+\nDetalle", 0xFF455A64, () -> detalle(10));
            chico(barra, (enderezar ? "☑" : "☐") + "\nEscuadra", 0xFF00695C, () -> conPermiso(() -> { enderezar = !enderezar; calcular(); ver(0); }));
            chico(barra, borrar ? "✋\nBorrando" : "🧽\nBorrar", borrar ? 0xFFC62828 : 0xFF6D4C41, () -> { borrar = !borrar; ver(0); });
            chico(barra, "↶\nDeshacer", 0xFF455A64, this::deshacer);
            chico(barra, "🔤\nLetras", 0xFF1565C0, this::leerLetreros);
            chico(abajo, "🤖\nPara Claude", 0xFF8E24AA, this::paraClaude);
            chico(abajo, "📐\nDXF", 0xFF1565C0, this::guardarDxf);
            chico(abajo, "📄\nPDF carta", 0xFFC62828, this::guardarPdf);
            chico(abajo, "💬\nWhatsApp", 0xFF25A244, () -> { Uri u = guardarPng(limpioImagen(1600), "Dibujo_limpio"); if (u != null) enviar(WHATSAPP, "image/png", u); });
            if (cosas.isEmpty() && !tocado) calcular(); else contar();
        } else if (p == 1) {
            chico(abajo, "📋\nCopiar", 0xFF00695C, () -> { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ChpScanPaper", escrito())); aviso("✔ Copiado"); });
            chico(abajo, "📝\nChpTexto", 0xFF1565C0, this::aChpTexto);
            chico(abajo, "💬\nWhatsApp", 0xFF25A244, () -> { if (escrito().isEmpty()) aviso("Todavía no hay texto"); else textoWhatsapp(escrito()); });
            chico(abajo, "🔄\nLeer otra vez", 0xFF455A64, () -> { if (texto.length() == 0) leerTexto(); else new AlertDialog.Builder(this).setMessage("¿Leer otra vez la foto? Se pierde lo que haya corregido.").setNegativeButton("No", null).setPositiveButton("Leer otra vez", (d, w) -> leerTexto()).show(); });
            if (loLeido == null) leerTexto(); else notaTexto();
        } else nota.setText("La foto original. Con dos dedos la acerca.");
    }

    private void chico(LinearLayout l, String t, int color, Runnable r) {
        Button b = boton(t, color);
        b.setTextSize(12);
        b.setMaxLines(2);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setIncludeFontPadding(false);
        b.setContentDescription(t.substring(t.indexOf('\n') + 1) + (t.startsWith("−") ? " menos" : t.startsWith("+") ? " más" : ""));
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1);
        p.setMargins(dp(3), dp(2), dp(3), dp(2));
        l.addView(b, p);
    }

    // ================= Dibujo =================
    private void detalle(int d) { conPermiso(() -> { fuerza = Math.max(0, Math.min(100, fuerza + d)); calcular(); }); }

    /** Volver a sacar las líneas bota lo que él haya borrado o corregido: se le pregunta. */
    private void conPermiso(Runnable r) {
        if (!tocado) { r.run(); return; }
        new AlertDialog.Builder(this).setMessage("Al cambiar esto se vuelven a sacar las líneas y se pierde lo que borró o corrigió a mano. ¿Sigo?").setNegativeButton("No", null).setPositiveButton("Sí", (d, w) -> r.run()).show();
    }

    private void calcular() {
        nota.setText("⏳ Sacando las líneas…");
        final int f = fuerza; final boolean en = enderezar;
        new Thread(() -> {
            try {
                int w = foto.getWidth(), h = foto.getHeight();
                if (gris == null) {
                    int[] q = new int[w * h];
                    foto.getPixels(q, 0, w, 0, 0, w, h);
                    for (int i = 0; i < q.length; i++) { int c = q[i]; q[i] = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10; }
                    gris = q;
                }
                double[] g = {0};
                List<Lineas.Cosa> r = Lineas.sacar(gris, w, h, f, en, g);
                runOnUiThread(() -> { cosas = r; giro = g[0]; tocado = false; antes.clear(); ponerLetreros(); dibujo.invalidate(); if (pagina == 0) contar(); });
            } catch (Throwable t) { runOnUiThread(() -> nota.setText("No se pudieron sacar las líneas: " + t.getMessage())); }
        }).start();
    }

    private void contar() {
        int l = 0, r = 0, t = 0, d = 0;
        for (Lineas.Cosa c : cosas) { if (c.tipo == Lineas.LINEA) l++; else if (c.tipo == Lineas.TEXTO) { t++; if (c.duda) d++; } else if (c.tipo != Lineas.TRAZO) r++; }
        if (cosas.isEmpty()) nota.setText("No encontré rayas. Toque «+ Detalle».");
        else if (borrar) nota.setText("🧽 Toque la línea que sobra y se borra.");
        else nota.setText("✔ " + l + " líneas" + (r > 0 ? ", " + r + " curvas" : "") + (t > 0 ? ", " + t + " letreros" : "") + (d > 0 ? ". Revise lo amarillo: tóquelo para corregirlo" : ". Detalle " + fuerza + " %"));
    }

    private void recordar() { antes.add(new ArrayList<>(cosas)); if (antes.size() > 40) antes.remove(0); tocado = true; }
    private void deshacer() { if (antes.isEmpty()) { aviso("No hay nada para deshacer"); return; } cosas = antes.remove(antes.size() - 1); dibujo.invalidate(); contar(); }

    private void leerLetreros() {
        if (leyendo) return;
        if (!hayLlave()) return;
        leyendo = true;
        nota.setText("🔤 Leyendo los letreros… (con internet)");
        Gemini.conFoto(this, LETREROS, "Los letreros de este dibujo.", jpeg(1500, 82), new Gemini.Respuesta() {
            @Override public void listo(String s) {
                runOnUiThread(() -> {
                    leyendo = false;
                    try {
                        letreros = new JSONArray(s.substring(s.indexOf('['), s.lastIndexOf(']') + 1));
                        if (letreros.length() == 0) { contar(); aviso("No encontré letreros en el dibujo"); return; }
                        recordar(); ponerLetreros(); dibujo.invalidate(); contar();
                    } catch (Exception e) { contar(); aviso("No se entendió la respuesta. Toque «Letras» otra vez."); }
                });
            }
            @Override public void error(String m) { runOnUiThread(() -> { leyendo = false; contar(); aviso(m); }); }
        });
    }

    /** Cambia los trazos de las letras a mano por el letrero en letra de máquina, en el mismo sitio. */
    private void ponerLetreros() {
        if (letreros == null) return;
        int w = foto.getWidth(), h = foto.getHeight();
        double co = Math.cos(giro), se = Math.sin(giro);
        List<Lineas.Cosa> n = new ArrayList<>();
        for (Lineas.Cosa c : cosas) if (c.tipo != Lineas.TEXTO) n.add(c);
        for (int i = 0; i < letreros.length(); i++) {
            JSONObject o = letreros.optJSONObject(i);
            JSONArray q = o == null ? null : o.optJSONArray("c");
            if (q == null || q.length() < 4 || o.optString("t").trim().isEmpty()) continue;
            double y0 = q.optDouble(0) * h / 1000, x0 = q.optDouble(1) * w / 1000, y1 = q.optDouble(2) * h / 1000, x1 = q.optDouble(3) * w / 1000;
            double cx = (x0 + x1) / 2 - w / 2.0, cy = (y0 + y1) / 2 - h / 2.0, mx = w / 2.0 + cx * co - cy * se, my = h / 2.0 + cx * se + cy * co, an = Math.abs(x1 - x0), al = Math.abs(y1 - y0);
            if (an < 2 || al < 2) continue;
            double pad = al * 0.25, izq = mx - an / 2, der = mx + an / 2;
            // el sitio que da Gemini a veces queda corto: se estira hasta coger la palabra completa
            for (boolean mas = true; mas; ) { mas = false; for (Lineas.Cosa c : n) { if (!c.letra) continue; double[] j = c.caja(); double py = (j[1] + j[3]) / 2; if (py < my - al / 2 || py > my + al / 2 || j[3] - j[1] > al * 1.5) continue; if (j[0] < izq && j[2] > izq - al * 0.4) { izq = j[0]; mas = true; } if (j[2] > der && j[0] < der + al * 0.4) { der = j[2]; mas = true; } } }
            for (int k = n.size() - 1; k >= 0; k--) {
                Lineas.Cosa c = n.get(k);
                if (!c.letra) continue;
                double[] j = c.caja(); double px = (j[0] + j[2]) / 2, py = (j[1] + j[3]) / 2;
                if (px > izq - pad && px < der + pad && py > my - al / 2 - pad && py < my + al / 2 + pad) n.remove(k);
            }
            Lineas.Cosa t = new Lineas.Cosa(Lineas.TEXTO);
            t.texto = o.optString("t").replace('\n', ' ').trim(); t.duda = o.optBoolean("d");
            t.alto = Math.max(10, Math.min(al * 0.72, 1.9 * an / Math.max(1, t.texto.length())));
            if (al > an * 1.8 && t.texto.length() > 2) t.alto = Math.max(10, an * 0.72); // letrero parado: queda acostado
            t.x1 = mx - t.texto.length() * t.alto * 0.3; t.y1 = my + t.alto * 0.36;
            n.add(t);
        }
        cosas = n;
    }

    private void corregir(Lineas.Cosa t) {
        EditText e = campoTexto("Letrero", t.texto);
        e.setTextSize(19); e.setTextColor(Color.BLACK); e.setSelection(e.length());
        new AlertDialog.Builder(this).setTitle("Corregir el letrero").setView(e).setNegativeButton("Quitarlo", (d, w) -> { recordar(); cosas.remove(t); dibujo.invalidate(); contar(); })
                .setPositiveButton("Listo", (d, w) -> { t.texto = e.getText().toString().trim(); t.duda = false; if (t.texto.isEmpty()) cosas.remove(t); tocado = true; dibujo.invalidate(); contar(); }).show();
    }

    // ----- pintar y guardar -----
    private static void pintar(Canvas c, List<Lineas.Cosa> cs, float grueso, boolean dudas) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        for (Lineas.Cosa k : cs) {
            p.setColor(Color.BLACK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(k.letra ? grueso * 0.8f : grueso);
            if (k.tipo == Lineas.LINEA) c.drawLine((float) k.x1, (float) k.y1, (float) k.x2, (float) k.y2, p);
            else if (k.tipo == Lineas.CIRCULO) c.drawCircle((float) k.cx, (float) k.cy, (float) k.r, p);
            else if (k.tipo == Lineas.ARCO) c.drawArc(new RectF((float) (k.cx - k.r), (float) (k.cy - k.r), (float) (k.cx + k.r), (float) (k.cy + k.r)), (float) Math.toDegrees(k.a1), (float) Math.toDegrees(k.giro), false, p);
            else if (k.tipo == Lineas.TRAZO) { Path t = new Path(); t.moveTo((float) k.p[0], (float) k.p[1]); for (int i = 2; i + 1 < k.p.length; i += 2) t.lineTo((float) k.p[i], (float) k.p[i + 1]); c.drawPath(t, p); }
            else {
                p.setStyle(Paint.Style.FILL); p.setTextSize((float) (k.alto * 1.38)); float a = p.measureText(k.texto);
                if (dudas && k.duda) { p.setColor(0xFFFFEB3B); c.drawRect((float) k.x1 - 4, (float) (k.y1 - k.alto * 1.25), (float) k.x1 + a + 4, (float) (k.y1 + k.alto * 0.35), p); p.setColor(Color.BLACK); }
                c.drawText(k.texto, (float) k.x1, (float) k.y1, p);
            }
        }
    }

    private Bitmap limpioImagen(int lado) {
        float e = lado / (float) Math.max(foto.getWidth(), foto.getHeight());
        Bitmap b = Bitmap.createBitmap(Math.round(foto.getWidth() * e), Math.round(foto.getHeight() * e), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.drawColor(Color.WHITE); c.scale(e, e); pintar(c, cosas, 3.2f, false);
        return b;
    }

    private byte[] jpeg(int lado, int calidad) {
        float e = Math.min(1f, lado / (float) Math.max(foto.getWidth(), foto.getHeight()));
        Bitmap b = e < 1 ? Bitmap.createScaledBitmap(foto, Math.round(foto.getWidth() * e), Math.round(foto.getHeight() * e), true) : foto;
        ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, calidad, o); return o.toByteArray();
    }

    private String dxf() { return Lineas.dxf(cosas, foto.getWidth(), foto.getHeight()); }

    private void guardarDxf() {
        if (cosas.isEmpty()) { aviso("No hay líneas para guardar"); return; }
        try { Util.guardarBytes(this, "Dibujo_" + Util.fecha() + ".dxf", "application/dxf", dxf().getBytes(StandardCharsets.UTF_8)); aviso("📐 DXF guardado en Descargas/MiBarra/Escaneos. Está sin escala."); }
        catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); }
    }

    private void guardarPdf() {
        if (cosas.isEmpty()) { aviso("No hay líneas para guardar"); return; }
        PdfDocument d = new PdfDocument();
        try {
            boolean ac = foto.getWidth() > foto.getHeight(); int pw = ac ? 792 : 612, ph = ac ? 612 : 792;
            PdfDocument.Page g = d.startPage(new PdfDocument.PageInfo.Builder(pw, ph, 1).create());
            float e = Math.min((pw - 36f) / foto.getWidth(), (ph - 36f) / foto.getHeight()); Canvas c = g.getCanvas();
            c.translate((pw - foto.getWidth() * e) / 2, (ph - foto.getHeight() * e) / 2); c.scale(e, e); pintar(c, cosas, 1.2f / e, false); d.finishPage(g);
            ByteArrayOutputStream o = new ByteArrayOutputStream(); d.writeTo(o);
            Uri u = Util.guardarBytes(this, "Dibujo_limpio_" + Util.fecha() + ".pdf", "application/pdf", o.toByteArray());
            aviso("📄 PDF tamaño carta guardado en Descargas/MiBarra/Escaneos");
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setPackage("com.chepe.chppdf");
            try { startActivity(i); } catch (Exception ignored) {}
        } catch (Exception e) { aviso("No se pudo hacer el PDF: " + e.getMessage()); } finally { d.close(); }
    }

    /** Un solo archivo liviano: las líneas, la foto y lo que se leyó. */
    private void paraClaude() {
        if (cosas.isEmpty()) { aviso("No hay líneas para mandar"); return; }
        try {
            StringBuilder m = new StringBuilder("Para: Claude\r\nDe: ChpScanPaper v" + EscanerActivity.version(this) + "\r\nFecha: " + Util.fecha() + "\r\n\r\n"
                    + "Este es un dibujo hecho a mano alzada y pasado a líneas en el celular.\r\nPor favor hágalo a escala real para trabajarlo en ChpWork.\r\n\r\n"
                    + "dibujo.dxf: las líneas, SIN escala (la hoja mide 279 mm por el lado largo).\r\nfoto.jpg: el papel original. Si algo no coincide, vale la foto.\r\n\r\nLetreros y medidas leídos:\r\n");
            int n = 0; for (Lineas.Cosa c : cosas) if (c.tipo == Lineas.TEXTO) { n++; m.append("- ").append(c.texto).append(c.duda ? "   (dudoso: confirmar con Jose)" : "").append("\r\n"); }
            if (n == 0) m.append("(No se leyeron: están a mano en la foto)\r\n");
            if (loLeido != null && !escrito().isEmpty()) m.append("\r\nTexto de la hoja:\r\n").append(escrito()).append("\r\n");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (ZipOutputStream z = new ZipOutputStream(o)) {
                meter(z, "mensaje.txt", m.toString().getBytes(StandardCharsets.UTF_8)); meter(z, "dibujo.dxf", dxf().getBytes(StandardCharsets.UTF_8)); meter(z, "foto.jpg", jpeg(1500, 80));
            }
            String nom = "Dibujo_Claude_" + Util.fecha() + ".zip";
            Util.guardarBytes(this, nom, "application/zip", o.toByteArray());
            new AlertDialog.Builder(this).setTitle("✔ Listo para Claude (" + Math.max(1, o.size() / 1024) + " KB)").setPositiveButton("Entendido", null)
                    .setMessage("Quedó en:\nDescargas/MiBarra/Escaneos\n" + nom + "\n\n1. Abra el chat de Claude.\n2. Toque el + (o el clip).\n3. Escoja ese archivo y mándelo.\n\nClaude lo devuelve a escala real para ChpWork.").show();
        } catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); }
    }
    private static void meter(ZipOutputStream z, String n, byte[] d) throws Exception { z.putNextEntry(new ZipEntry(n)); z.write(d); z.closeEntry(); }

    // ================= Texto =================
    private boolean hayLlave() {
        if (Gemini.hayLlave(this)) return true;
        new AlertDialog.Builder(this).setTitle("🔑 Falta la llave de Gemini").setMessage("Para leer la letra a mano necesito la llave gratis de Google, la misma que ya usa en ✨ Organizar. Se pega una sola vez en esta aplicación.\n\nLas líneas del dibujo sí salen sin llave.")
                .setNegativeButton("Ahora no", null).setPositiveButton("Poner la llave", (d, w) -> startActivity(new Intent(this, LlaveActivity.class))).show();
        return false;
    }

    private void leerTexto() {
        if (leyendo) return;
        if (!hayLlave()) { nota.setText("Falta la llave de Gemini. Cuando la ponga, toque «Leer otra vez»."); return; }
        leyendo = true;
        nota.setText("✍ Leyendo lo escrito a mano… (con internet)");
        Gemini.conFoto(this, LEER, "Transcribe este escrito.", jpeg(1500, 85), new Gemini.Respuesta() {
            @Override public void listo(String s) { runOnUiThread(() -> { leyendo = false; ponerTexto(s); }); }
            @Override public void error(String m) { runOnUiThread(() -> { leyendo = false; nota.setText(m); }); }
        });
    }

    private void ponerTexto(String s) {
        s = s.replace("```", "").replace("**", "").trim();
        if (s.toUpperCase().startsWith("NO HAY TEXTO")) { loLeido = ""; texto.setText(""); nota.setText("No encontré nada escrito en esta hoja."); return; }
        loLeido = s;
        SpannableStringBuilder b = new SpannableStringBuilder();
        int i = 0;
        while (i < s.length()) {
            int a = s.indexOf("[[", i), z = a < 0 ? -1 : s.indexOf("]]", a);
            if (a < 0 || z < 0) { b.append(s.substring(i)); break; }
            b.append(s, i, a);
            int d = b.length(); b.append(s, a + 2, z);
            if (b.length() > d) b.setSpan(new BackgroundColorSpan(0xFFFFEB3B), d, b.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            i = z + 2;
        }
        texto.setText(b);
        notaTexto();
    }
    private void notaTexto() {
        Editable e = texto.getText(); int n = e.getSpans(0, e.length(), BackgroundColorSpan.class).length;
        nota.setText(loLeido.isEmpty() ? "No encontré nada escrito en esta hoja." : n == 0 ? "✔ Listo. Toque el texto si quiere corregir algo." : "⚠ Revise lo amarillo (" + n + "): no se leyó con seguridad.");
    }
    private String escrito() { return texto.getText().toString().trim(); }

    private void aChpTexto() {
        if (escrito().isEmpty()) { aviso("Todavía no hay texto"); return; }
        try {
            List<String> l = new ArrayList<>(Arrays.asList(escrito().split("\n", -1))); String t = l.remove(0);
            String mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            Uri u = Util.guardarBytes(this, "Escrito_" + Util.fecha() + ".docx", mime, Util.crearDocx(t, l));
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setPackage("com.chepe.chptexto");
            try { startActivity(i); } catch (Exception e) { aviso("Guardado en Descargas/MiBarra/Escaneos. No encontré ChpTexto en este celular."); }
        } catch (Exception e) { aviso("No se pudo: " + e.getMessage()); }
    }

    // ================= La hoja con lupa =================
    private final class Dibujo extends View {
        boolean soloFoto;
        private float z = 1, ox, oy, ux, uy; private boolean movio, dos;
        private final ScaleGestureDetector lupa;
        Dibujo(Context c) {
            super(c); setContentDescription("Dibujo en limpio");
            lupa = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector g) { float n = Math.max(1, Math.min(10, z * g.getScaleFactor())), k = n / z; ox = (ox + g.getFocusX()) * k - g.getFocusX(); oy = (oy + g.getFocusY()) * k - g.getFocusY(); z = n; limites(); return true; }
            });
        }
        private float base() { return Math.min(getWidth() / (float) foto.getWidth(), getHeight() / (float) foto.getHeight()); }
        private Matrix matriz() { float e = base(); Matrix m = new Matrix(); m.setScale(e * z, e * z); m.postTranslate((getWidth() - foto.getWidth() * e) / 2 * z - ox, (getHeight() - foto.getHeight() * e) / 2 * z - oy); return m; }
        private void limites() { ox = Math.max(0, Math.min(getWidth() * (z - 1), ox)); oy = Math.max(0, Math.min(getHeight() * (z - 1), oy)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            c.drawColor(0xFFCFD8DC); c.concat(matriz()); Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            if (soloFoto) { c.drawBitmap(foto, 0, 0, p); return; }
            p.setColor(Color.WHITE); c.drawRect(0, 0, foto.getWidth(), foto.getHeight(), p); c.clipRect(0, 0, foto.getWidth(), foto.getHeight());
            pintar(c, cosas, Math.max(2.4f, 2f * getResources().getDisplayMetrics().density / (base() * z) * 0.8f), true);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            lupa.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: ux = e.getX(); uy = e.getY(); movio = dos = false; break;
                case MotionEvent.ACTION_POINTER_DOWN: dos = true; break;
                case MotionEvent.ACTION_MOVE:
                    if (dos) break;
                    if (!movio && Math.hypot(e.getX() - ux, e.getY() - uy) < dp(8)) break;
                    movio = true; ox -= e.getX() - ux; oy -= e.getY() - uy; ux = e.getX(); uy = e.getY(); limites(); break;
                case MotionEvent.ACTION_UP: if (!movio && !dos && !soloFoto) toque(e.getX(), e.getY()); break;
                default:
            }
            return true;
        }
        private void toque(float x, float y) {
            Matrix i = new Matrix(); matriz().invert(i); float[] p = {x, y}; i.mapPoints(p); double lim = dp(16) / (base() * z), mejor = lim; Lineas.Cosa cual = null;
            for (Lineas.Cosa c : cosas) { double d = Lineas.distancia(c, p[0], p[1]); if (d < mejor) { mejor = d; cual = c; } }
            if (cual == null) return;
            if (borrar) { recordar(); cosas.remove(cual); invalidate(); contar(); } else if (cual.tipo == Lineas.TEXTO) corregir(cual);
        }
    }
}
