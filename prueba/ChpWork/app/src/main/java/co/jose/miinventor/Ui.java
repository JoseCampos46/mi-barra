package co.jose.miinventor;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** v8.7 · Ayudas comunes para las secciones nuevas (Clósets, Cotizar, Instalaciones y PVC). */
final class Ui {
    private Ui() { }

    static int dp(InventorActivity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    static void aviso(InventorActivity a, String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }

    static TextView boton(InventorActivity a, String txt, int color, Runnable r) {
        TextView t = new TextView(a);
        t.setText(txt);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(a, 5), dp(a, 9), dp(a, 5), dp(a, 9));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(a, 9));
        t.setBackground(gd);
        if (r != null) t.setOnClickListener(v -> r.run());
        return t;
    }

    static TextView etiqueta(InventorActivity a, String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(14);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(a, 6), 0, dp(a, 2));
        return t;
    }

    private static GradientDrawable blanco(InventorActivity a) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.WHITE);
        gd.setCornerRadius(dp(a, 7));
        return gd;
    }

    /** Casilla de número con el mini teclado de ChpWork. */
    static EditText numero(InventorActivity a, double v, String titulo) {
        EditText e = new EditText(a);
        e.setTextSize(16);
        e.setTextColor(Color.BLACK);
        e.setPadding(dp(a, 7), dp(a, 7), dp(a, 7), dp(a, 7));
        e.setBackground(blanco(a));
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        String s = Pieza.n((float) v);
        Teclado.numero(a, e, titulo, s);
        e.setText(s);
        return e;
    }

    /** Casilla de letras (nombres): el teclado del celular sale solo al tocarla. */
    static EditText letras(InventorActivity a, String v) {
        EditText e = new EditText(a);
        e.setTextSize(16);
        e.setTextColor(Color.BLACK);
        e.setPadding(dp(a, 7), dp(a, 7), dp(a, 7), dp(a, 7));
        e.setBackground(blanco(a));
        e.setSingleLine(true);
        e.setText(v);
        Teclado.letras(a, e);
        return e;
    }

    static double num(EditText e, double def) {
        try {
            String t = Teclado.tx(e).trim();
            if (t.isEmpty()) return def;
            return Formula.calcular(t, k -> null);
        } catch (Exception x) { return def; }
    }

    static String txt(EditText e) { return Teclado.tx(e).trim(); }

    static LinearLayout.LayoutParams peso(InventorActivity a, float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, w);
        p.setMargins(dp(a, 2), 0, dp(a, 2), 0);
        return p;
    }

    static LinearLayout columna(InventorActivity a, String titulo, android.view.View v) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(etiqueta(a, titulo));
        c.addView(v);
        return c;
    }

    /** Pesos colombianos con puntos de mil: $ 1.250.000 */
    static String plata(double v) {
        long r = Math.round(v);
        String s = String.format(Locale.US, "%,d", Math.abs(r)).replace(',', '.');
        return (r < 0 ? "-$ " : "$ ") + s;
    }

    static void copiar(InventorActivity a, String titulo, String texto) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(titulo, texto));
        aviso(a, "📋 Copiado");
    }

    static void whatsapp(InventorActivity a, String texto) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
        try { a.startActivity(new Intent(i).setPackage("com.whatsapp")); }
        catch (Exception e) { try { a.startActivity(Intent.createChooser(i, "Enviar")); } catch (Exception ignored) { } }
    }

    /** Texto en PDF tamaño carta, letras negras nítidas. Las líneas que empiezan con «#» salen en negrita (sin el #). */
    static void pdf(InventorActivity a, String titulo, String texto, String prefijo) {
        try {
            PdfDocument doc = new PdfDocument();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.BLACK);
            p.setTextSize(11f);
            List<String> lineas = new ArrayList<>();
            for (String ln : texto.split("\n")) partir(p, ln, 520, lineas);
            float alto = 15, arriba = 78, abajo = 792 - 45;
            int num = 1, i = 0;
            while (i < lineas.size() || num == 1) {
                PdfDocument.Page pg = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, num).create());
                Canvas c = pg.getCanvas();
                p.setTextSize(15f);
                p.setFakeBoldText(true);
                c.drawText(titulo, 45, 48, p);
                p.setStrokeWidth(1.2f);
                c.drawLine(45, 58, 567, 58, p);
                p.setTextSize(11f);
                float y = arriba;
                while (i < lineas.size() && y < abajo) {
                    String ln = lineas.get(i++);
                    boolean neg = ln.startsWith("#");
                    p.setFakeBoldText(neg);
                    c.drawText(neg ? ln.substring(1).trim() : ln, 45, y, p);
                    y += alto;
                }
                p.setFakeBoldText(false);
                c.drawText(InventorActivity.VERSION + " · Página " + num, 430, 775, p);
                doc.finishPage(pg);
                num++;
                if (i >= lineas.size()) break;
            }
            a.guardarPdf(doc, prefijo);
        } catch (Exception e) {
            aviso(a, "No se pudo hacer el PDF");
        }
    }

    private static void partir(Paint p, String ln, float ancho, List<String> out) {
        boolean neg = ln.startsWith("#");
        p.setFakeBoldText(neg);
        if (p.measureText(ln) <= ancho) { out.add(ln); return; }
        String[] ps = ln.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : ps) {
            String prueba = sb.length() == 0 ? w : sb + " " + w;
            if (p.measureText(prueba) > ancho && sb.length() > 0) {
                out.add(sb.toString());
                sb = new StringBuilder(neg ? "# " + w : "   " + w);
            } else sb = new StringBuilder(prueba);
        }
        if (sb.length() > 0) out.add(sb.toString());
    }

    /** Muestra un texto largo con botones: PDF carta, WhatsApp y copiar. */
    static void verTexto(InventorActivity a, String titulo, String texto, String prefijoPdf) {
        String limpio = texto.replace("\n# ", "\n").replace("\n#", "\n");
        if (limpio.startsWith("# ")) limpio = limpio.substring(2);
        else if (limpio.startsWith("#")) limpio = limpio.substring(1);
        final String paraVer = limpio;
        new AlertDialog.Builder(a).setTitle(titulo).setMessage(paraVer)
                .setPositiveButton("🖨 PDF carta", (d, w) -> pdf(a, titulo, texto, prefijoPdf))
                .setNeutralButton("💬 WhatsApp", (d, w) -> whatsapp(a, titulo + "\n\n" + paraVer))
                .setNegativeButton("Cerrar", null).show();
    }

    static String leer(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    static void escribir(File f, String s) throws Exception { Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); }

    static String limpio(String n) { return n.replaceAll("[/\\\\:*?\"<>|]", "-").trim(); }

    /** Pantalla completa oscura con ⬅, título y 📖 (tutorial); devuelve {diálogo, contenido}. */
    static Object[] pantalla(InventorActivity a, String titulo, int tutorial, Runnable alVolver) {
        android.app.Dialog dlg = new android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout raiz = new LinearLayout(a);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF151A26);
        raiz.setPadding(dp(a, 8), dp(a, 8), dp(a, 8), dp(a, 8));
        LinearLayout arriba = new LinearLayout(a);
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        arriba.addView(boton(a, "⬅", 0xFF37474F, () -> { if (alVolver != null) alVolver.run(); else dlg.dismiss(); }), new LinearLayout.LayoutParams(dp(a, 52), dp(a, 46)));
        TextView tt = new TextView(a);
        tt.setText(titulo + "\n" + InventorActivity.VERSION);
        tt.setTextColor(0xFFFFB300);
        tt.setTextSize(16);
        tt.setTypeface(Typeface.DEFAULT_BOLD);
        tt.setPadding(dp(a, 10), 0, 0, 0);
        arriba.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        if (tutorial >= 0) arriba.addView(boton(a, "📖", 0xFFFFB300, () -> Tutorial.mostrar(a, tutorial)), new LinearLayout.LayoutParams(dp(a, 52), dp(a, 46)));
        TextView x = boton(a, "✕", 0xFFC62828, () -> { if (alVolver != null) alVolver.run(); else dlg.dismiss(); });
        LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(dp(a, 46), dp(a, 46));
        xp.leftMargin = dp(a, 4);
        arriba.addView(x, xp);
        raiz.addView(arriba);
        dlg.setContentView(raiz);
        return new Object[]{dlg, raiz};
    }
}
