package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;

/** v10 · «¿Cómo lo enviamos?»: imagen, PDF o impresora, siempre en carta, con vista previa. Lo usan el visor de DXF y el Plano. */
final class EnvioDxf {
    private static final int VERDE = 0xFF2E7D32;
    private final Activity a; private final SharedPreferences pr; private final float d; private Montaje m;

    EnvioDxf(Activity a, SharedPreferences pr) { this.a = a; this.pr = pr; d = a.getResources().getDisplayMetrics().density; }

    /** plan = null para un montaje de solo piezas. */
    void abrir(Montaje m, Plan2 plan, boolean conFondo) {
        this.m = m; List<double[]> vis = m.vistas(); double[] todo = m.caja();
        if (plan != null) { List<double[]> l = new java.util.ArrayList<>(); for (Plan2.Ent x : plan.ents.values()) if (!x.oculta) l.add(plan.caja(x)); for (Plan2.Amarre x : plan.amarres) if (x.cota() && plan.viva(x)) { Plan2.Cota c = plan.cota(x); if (c != null) for (double[] r : c.rayas) l.add(new double[]{Math.min(r[0], r[2]), Math.min(r[1], r[3]), Math.max(r[0], r[2]), Math.max(r[1], r[3])}); } vis = Montaje.agrupar(l); todo = plan.caja(); }
        final List<double[]> vistas = vis; final double[] entero = todo; boolean solo = plan == null && m.solo();
        int[] e = {pr.getInt("env_per", 0), pr.getInt("env_acc", 1), pr.getInt("env_como", 0), vistas.size() > 1 ? 1 : 0}; Dialog dl = new Dialog(a, android.R.style.Theme_Material_Light_NoActionBar); LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(12), dp(16), dp(12)); l.setBackgroundColor(Color.WHITE);
        l.addView(t("¿Cómo lo enviamos?", 21, Color.BLACK, true)); TextView info = t("", 16, Color.BLACK, true); info.setPadding(dp(12), dp(10), dp(12), dp(10)); info.setBackground(caja(0xFFE3EEFB, Color.BLACK, 8)); HojaDxf[] hoja = {null};
        ImageView foto = new ImageView(a); foto.setAdjustViewBounds(true); foto.setBackground(caja(Color.WHITE, Color.BLACK, 2)); foto.setPadding(dp(2), dp(2), dp(2), dp(2));
        String que = plan != null ? "Plano" : solo ? "Perfil" : "Montaje";
        Runnable calc = () -> { hoja[0] = new HojaDxf(m, plan, e[3] == 0 ? entero : vistas.get(e[3] - 1), m.nombre, e[3] == 0 ? que : que + " · vista " + e[3]); hoja[0].perfilSolido = e[0] == 0; hoja[0].accesorioSolido = e[1] == 0; hoja[0].conFondo = conFondo; foto.setImageBitmap(hoja[0].vistazo()); info.setText("Hoja carta · Escala " + hoja[0].textoEscala() + "\nLa app escogió la mejor escala"); };
        boolean per = false, acc = false; for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL) per = true; else acc = true;
        if (vistas.size() > 1) { String[] n = new String[vistas.size() + 1]; n[0] = "Todo el plano"; for (int i = 1; i < n.length; i++) n[i] = "Solo la vista " + i + (i == 1 ? " (la de la izquierda)" : i == n.length - 1 ? " (la de la derecha)" : ""); grupo(l, "¿Qué parte?", e, 3, n, calc); }
        if (per) grupo(l, "Perfiles", e, 0, new String[]{"Con sólido gris claro", "Solo la línea"}, calc); if (acc) grupo(l, "Accesorios", e, 1, new String[]{"Con sólido gris claro", "Con rayitas (achurado)"}, calc); grupo(l, "Enviar como", e, 2, new String[]{"Imagen (la más liviana)", "PDF", "Imprimir"}, null);
        calc.run(); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, -2); q.topMargin = dp(12); l.addView(info, q); LinearLayout.LayoutParams qf = new LinearLayout.LayoutParams(-1, -2); qf.topMargin = dp(8); l.addView(foto, qf);
        LinearLayout f = new LinearLayout(a); LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(0, -2, 1); pa.setMargins(0, dp(12), dp(6), 0); LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, -2, 1); b.setMargins(dp(6), dp(12), 0, 0);
        f.addView(boton("Cancelar", 0xFF555555, dl::dismiss), pa); f.addView(boton("Enviar", VERDE, () -> { dl.dismiss(); pr.edit().putInt("env_per", e[0]).putInt("env_acc", e[1]).putInt("env_como", e[2]).apply(); mandar(hoja[0], e[2]); }), b); l.addView(f);
        ScrollView s = new ScrollView(a); s.addView(l); dl.setContentView(s); dl.show();
    }

    private void grupo(LinearLayout l, String tit, int[] e, int k, String[] n, Runnable al) {
        TextView x = t(tit, 17, Color.BLACK, true); x.setPadding(0, dp(12), 0, dp(2)); l.addView(x); TextView[] o = new TextView[n.length];
        for (int i = 0; i < n.length; i++) { int j = i; o[i] = opcion(n[i]); marcar(o[i], e[k] == i); o[i].setOnClickListener(q -> { e[k] = j; for (int z = 0; z < o.length; z++) marcar(o[z], z == j); if (al != null) al.run(); }); l.addView(o[i]); }
    }

    private void mandar(HojaDxf h, int como) {
        String nom = m.nombre.replaceAll("[^\\p{L}0-9 ._-]", "_") + "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        if (como == 2) { imprimir(h, nom); return; }
        aviso("Preparando…");
        new Thread(() -> {
            try {
                String tipo = como == 0 ? "image/png" : "application/pdf"; ContentValues cv = new ContentValues(); cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom + (como == 0 ? ".png" : ".pdf")); cv.put(MediaStore.MediaColumns.MIME_TYPE, tipo); cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork/Planos");
                Uri u = a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv); try (OutputStream o = a.getContentResolver().openOutputStream(u)) { if (como == 0) h.png(o); else h.pdf(o); }
                a.runOnUiThread(() -> { Intent i = new Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(android.content.ClipData.newRawUri("", u)); a.startActivity(Intent.createChooser(i, "Enviar el plano")); aviso("También quedó en Descargas/MiBarra/ChpWork/Planos"); });
            } catch (Throwable e) { a.runOnUiThread(() -> aviso("No se pudo guardar el plano: " + e.getMessage())); }
        }).start();
    }

    private void imprimir(HojaDxf h, String nom) {
        PrintManager pm = (PrintManager) a.getSystemService(Context.PRINT_SERVICE); boolean ac = h.ancho > h.alto;
        pm.print(nom, new PrintDocumentAdapter() {
            @Override public void onLayout(PrintAttributes a1, PrintAttributes b1, CancellationSignal c, LayoutResultCallback r, Bundle x) { if (c.isCanceled()) { r.onLayoutCancelled(); return; } r.onLayoutFinished(new PrintDocumentInfo.Builder(nom + ".pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), true); }
            @Override public void onWrite(PageRange[] p, ParcelFileDescriptor f, CancellationSignal c, WriteResultCallback r) { try (OutputStream o = new FileOutputStream(f.getFileDescriptor())) { h.pdf(o); r.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES}); } catch (Exception e) { r.onWriteFailed(String.valueOf(e.getMessage())); } }
        }, new PrintAttributes.Builder().setMediaSize(ac ? PrintAttributes.MediaSize.NA_LETTER.asLandscape() : PrintAttributes.MediaSize.NA_LETTER.asPortrait()).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build());
    }

    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView q = new TextView(a); q.setText(s); q.setTextSize(z); q.setTextColor(c); if (n) q.setTypeface(Typeface.DEFAULT_BOLD); return q; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.4f), borde); return g; }
    private TextView opcion(String s) { TextView o = t(s, 16, Color.BLACK, false); o.setTag(s); o.setPadding(dp(12), dp(10), dp(12), dp(10)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(3), 0, dp(3)); o.setLayoutParams(p); return o; }
    private void marcar(TextView o, boolean si) { o.setText((si ? "◉  " : "◯  ") + o.getTag()); o.setBackground(caja(si ? 0xFFDFF0DF : Color.WHITE, Color.BLACK, 8)); }
    private TextView boton(String s, int c, Runnable r) { TextView b = t(s, 17, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(c, 0, 9)); b.setPadding(dp(12), dp(12), dp(12), dp(12)); b.setOnClickListener(q -> r.run()); return b; }
    private void aviso(String s) { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); }
}
