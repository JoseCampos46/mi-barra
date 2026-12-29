package co.jose.miinventor;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import java.util.ArrayList;
import android.app.Activity;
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
    private static final int VERDE = 0xFF2E7D32, AZUL = 0xFF0D47A1;
    private final Activity a; private final SharedPreferences pr; private final float d; private Montaje m;

    EnvioDxf(Activity a, SharedPreferences pr) { this.a = a; this.pr = pr; d = a.getResources().getDisplayMetrics().density; }

    private interface Fabrica { HojaDxf hoja(Ajuste j); }
    private int[] e; private Ajuste j; private HojaDxf hoja; private Fabrica fab; private ImageView foto; private TextView info, bPapel, bEscala, bPlumas; private List<Integer> colores; private Runnable calc;
    private static final int PER = 0, ACC = 1, COMO = 2, VISTA = 3, MED = 4, MODO = 5, POS = 6, MARCO = 7, UNI = 8;
    private static final double[] UNIDADES = {1, 10, 1000, 25.4};

    /** plan = null para un montaje de solo piezas. */
    void abrir(Montaje m, Plan2 plan, boolean conFondo) {
        this.m = m; List<double[]> vis = m.vistas(); double[] todo = m.caja();
        if (plan != null) { List<double[]> l = new ArrayList<>(); for (Plan2.Ent x : plan.ents.values()) if (!x.oculta) l.add(plan.caja(x)); for (Plan2.Amarre x : plan.amarres) if (x.cota() && plan.viva(x)) { Plan2.Cota c = plan.cota(x); if (c != null) for (double[] r : c.rayas) l.add(new double[]{Math.min(r[0], r[2]), Math.min(r[1], r[3]), Math.max(r[0], r[2]), Math.max(r[1], r[3])}); } double[] k = co.jose.chpdxf.Completo.principal(l); todo = k != null ? k : plan.caja(); boolean deAfuera = false; for (Plan2.Ent x : plan.ents.values()) if (x.tipo == Plan2.GRU) deAfuera = true; vis = deAfuera || l.size() > 800 ? new ArrayList<>() : Montaje.agrupar(l); }
        final List<double[]> vistas = vis; final double[] entero = todo; boolean solo = plan == null && m.solo(); String que = plan != null ? "Plano" : solo ? "Perfil" : "Montaje";
        boolean per = false, acc = false; for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL) per = true; else acc = true;
        e = new int[]{pr.getInt("env_per", 0), pr.getInt("env_acc", 1), pr.getInt("env_sale", 0), vistas.size() > 1 ? 1 : 0, solo ? pr.getInt("env_med_solo", 0) : pr.getInt("env_med", 1), 0, 0, pr.getInt("env_marco", 0), 0};
        java.util.TreeMap<Integer, Integer> cs = new java.util.TreeMap<>(); if (plan != null) { for (co.jose.chpdxf.Trazo t : plan.trazos().modelo) cs.put(orden(t.color), t.color); for (Plan2.Amarre x : plan.amarres) if (x.cota()) cs.put(orden(Plumas.AZUL), Plumas.AZUL); for (int i = 0; i < UNIDADES.length; i++) if (UNIDADES[i] == plan.unidad) e[UNI] = i; } if (!m.piezas.isEmpty()) cs.put(orden(Plumas.VERDE), Plumas.VERDE); colores = new ArrayList<>(cs.values());
        fab = q -> { HojaDxf h = new HojaDxf(m, plan, e[VISTA] == 0 ? entero : vistas.get(e[VISTA] - 1), m.nombre, e[VISTA] == 0 ? que : que + " · vista " + e[VISTA], q, e[MED] == 1 && plan == null || e[MED] == 1 && !m.piezas.isEmpty()); h.perfilSolido = e[PER] == 0; h.accesorioSolido = e[ACC] == 0; h.conFondo = conFondo; if (plan != null) plan.unidad = q.unidad; return h; };
        boolean fp = per, fa = acc; cuadro(l -> {
            if (vistas.size() > 1) { String[] n = new String[vistas.size() + 1]; n[0] = "Todo el plano"; for (int i = 1; i < n.length; i++) n[i] = "Solo la vista " + i + (i == 1 ? " (la de la izquierda)" : i == n.length - 1 ? " (la de la derecha)" : ""); grupo(l, "¿Qué parte?", e, VISTA, n, calc); }
            if (fp) grupo(l, "Perfiles", e, PER, new String[]{"Con sólido", "Solo la línea"}, calc); if (fa) grupo(l, "Accesorios", e, ACC, new String[]{"Con sólido", "Con rayitas (achurado)"}, calc); if (plan == null) grupo(l, "Medidas", e, MED, new String[]{"No salen", "Ancho y alto en la hoja"}, calc);
            if (plan != null) fichas(l, "El plano está dibujado en", UNI, "Milímetros", "Centímetros", "Metros", "Pulgadas");
        }, () -> pr.edit().putInt("env_per", e[PER]).putInt("env_acc", e[ACC]).putInt(solo ? "env_med_solo" : "env_med", e[MED]).apply());
    }
    private static int orden(int c) { return co.jose.chpdxf.Completo.numero(c) * 1000 + (c & 255) % 1000; }

    /** v10.1 · Un plano completo, tal cual: solo lo que se ve. */
    void abrir(co.jose.chpdxf.DibujoCapas dib, boolean enHoja) {
        m = new Montaje(); m.nombre = dib.c.nombre; e = new int[]{0, 0, pr.getInt("env_sale", 0), 0, 0, 0, 0, 1, 0}; java.util.TreeMap<Integer, Integer> cs = new java.util.TreeMap<>(); for (co.jose.chpdxf.Trazo t : dib.c.modelo) if (dib.c.ve(t)) cs.put(orden(t.color), t.color); if (enHoja) for (co.jose.chpdxf.Trazo t : dib.c.hoja) if (dib.c.ve(t)) cs.put(orden(t.color), t.color); colores = new ArrayList<>(cs.values()); int u = dib.c.unidades(); e[UNI] = enHoja ? 0 : u == 5 ? 1 : u == 6 ? 2 : 0;
        fab = q -> new HojaCapas(dib, enHoja, q); cuadro(l -> fichas(l, "El plano está dibujado en", UNI, "Milímetros", "Centímetros", "Metros", "Pulgadas"), null);
    }

    /** La ventana de imprimir. */
    private void cuadro(java.util.function.Consumer<LinearLayout> propio, Runnable guarda) {
        j = new Ajuste(); j.plumas = new Plumas(pr); e[MODO] = j.plumas.modo; Dialog dl = new Dialog(a, android.R.style.Theme_Material_Light_NoActionBar); LinearLayout todo = new LinearLayout(a); todo.setOrientation(LinearLayout.VERTICAL); todo.setBackgroundColor(Color.WHITE);
        LinearLayout h = new LinearLayout(a); h.setGravity(Gravity.CENTER_VERTICAL); h.setBackgroundColor(AZUL); TextView ti = t("Imprimir o enviar", 19, Color.WHITE, true); ti.setPadding(dp(16), 0, 0, 0); h.addView(ti, new LinearLayout.LayoutParams(0, -2, 1)); TextView x = t("✕", 21, Color.WHITE, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Cerrar"); x.setOnClickListener(q -> dl.dismiss()); h.addView(x, new LinearLayout.LayoutParams(dp(50), dp(48))); todo.addView(h);
        LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(10), dp(14), dp(12)); ScrollView sc = new ScrollView(a); sc.addView(l); todo.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        foto = new ImageView(a); foto.setAdjustViewBounds(true); foto.setMaxHeight(dp(330)); foto.setBackground(caja(Color.WHITE, Color.BLACK, 2)); foto.setPadding(dp(2), dp(2), dp(2), dp(2)); foto.setContentDescription("Así sale la hoja"); LinearLayout.LayoutParams qf = new LinearLayout.LayoutParams(-2, -2); qf.gravity = Gravity.CENTER_HORIZONTAL; l.addView(foto, qf);
        info = t("", 16, Color.BLACK, true); info.setPadding(dp(12), dp(8), dp(12), dp(8)); LinearLayout.LayoutParams qi = new LinearLayout.LayoutParams(-1, -2); qi.topMargin = dp(8); l.addView(info, qi);
        calc = () -> { j.pos = e[POS]; j.marco = e[MARCO] == 0; j.unidad = UNIDADES[e[UNI]]; if (j.plumas.modo != e[MODO]) j.plumas.modo(e[MODO]); hoja = fab.hoja(j); foto.setImageBitmap(hoja.vistazo()); double[] c = hoja.c; info.setText("Escala " + hoja.textoEscala() + (hoja.propuesta ? " (la propone la app)" : "") + "\n" + j.papel + " " + Ajuste.medida(hoja.ancho, hoja.alto) + "\nEl dibujo ocupa " + Ajuste.medida((c[2] - c[0]) * hoja.escala, (c[3] - c[1]) * hoja.escala) + (hoja.cabe ? "" : "\n✋ No cabe: se sale de la hoja")); info.setBackground(caja(hoja.cabe ? 0xFFE3EEFB : 0xFFFFCDD2, Color.BLACK, 8));
            bPapel.setText("📄  " + j.papel + " · " + Ajuste.medida(j.w, j.h) + "   ▾"); bEscala.setText("📏  " + hoja.textoEscala() + (hoja.propuesta ? " · la propone la app" : "") + "   ▾"); bPlumas.setText("🖊  Hoja de plumas: " + j.plumas.nombre + "   ▾"); bPlumas.setVisibility(e[MODO] == 0 ? View.VISIBLE : View.GONE); };
        rotulo(l, "Papel"); bPapel = lista(l, this::papeles); rotulo(l, "Escala"); bEscala = lista(l, this::escalas);
        grupo(l, "¿Cómo sale?", e, MODO, new String[]{"Plumas en negro: cada color con su grosor", "Sencilla: negro, todo del mismo grosor", "A colores: los colores del dibujo"}, () -> calc.run()); bPlumas = lista(l, this::plumas);
        fichas(l, "Posición", POS, "La app escoge", "Vertical", "Horizontal"); fichas(l, "Marco y rótulo", MARCO, "Sí", "No"); propio.accept(l);
        LinearLayout f = new LinearLayout(a); f.setPadding(dp(10), dp(6), dp(10), dp(8)); String[] n = {"PDF", "Imagen", "Impresora"}; int[] col = {0xFFC62828, AZUL, VERDE};
        for (int i = 0; i < 3; i++) { int k = i; LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(dp(4), 0, dp(4), 0); f.addView(boton(n[i], col[i], () -> { if (guarda != null) guarda.run(); pr.edit().putInt("env_marco", e[MARCO]).apply(); if (k == 1 && hoja.ancho * hoja.alto > 200000) { new AlertDialog.Builder(a).setTitle("Ese papel es grande").setMessage("En imagen pesa mucho y pierde nitidez. En PDF sale perfecto.").setPositiveButton("Mejor PDF", (z, y) -> { dl.dismiss(); mandar(hoja, 1); }).setNegativeButton("Imagen", (z, y) -> { dl.dismiss(); mandar(hoja, 0); }).show(); return; } dl.dismiss(); mandar(hoja, k == 0 ? 1 : k == 1 ? 0 : 2); }), p); }
        View ra = new View(a); ra.setBackgroundColor(Color.BLACK); todo.addView(ra, new LinearLayout.LayoutParams(-1, dp(1))); todo.addView(f); calc.run(); dl.setContentView(todo); dl.show();
    }

    private void papeles() {
        Dialog d = new Dialog(a); d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = hojita(d, "Tamaño del papel"); int g = -1;
        for (Object[] p : Ajuste.PAPELES) { if ((int) p[0] != g) { g = (int) p[0]; TextView r = t(Ajuste.GRUPOS[g], 15, Color.BLACK, true); r.setBackgroundColor(0xFFE3EEFB); r.setPadding(dp(10), dp(6), dp(10), dp(6)); l.addView(r); } String n = (String) p[1]; renglon(l, n, Ajuste.medida((double) p[2], (double) p[3]), n.equals(j.papel), true, () -> { j.poner(n); d.dismiss(); calc.run(); }); }
        renglon(l, "Otro tamaño", "usted pone la medida", j.papel.equals("Otro"), true, () -> { d.dismiss(); EditText w = campo("Ancho en mm", j.w), h = campo("Alto en mm", j.h); LinearLayout v = new LinearLayout(a); v.setOrientation(LinearLayout.VERTICAL); v.setPadding(dp(20), dp(8), dp(20), 0); v.addView(t("Ancho en milímetros", 15, Color.BLACK, true)); v.addView(w); v.addView(t("Alto en milímetros", 15, Color.BLACK, true)); v.addView(h); new AlertDialog.Builder(a).setTitle("Otro tamaño").setView(v).setPositiveButton("Listo", (q, z) -> { double x = num(w), y = num(h); if (x < 50 || y < 50 || x > 6000 || y > 6000) { aviso("Ponga medidas entre 50 y 6000 mm"); return; } j.papel = "Otro"; j.w = Math.min(x, y); j.h = Math.max(x, y); calc.run(); }).setNegativeButton("Cancelar", null).show(); }); d.show(); ancha(d);
    }
    private void escalas() {
        Dialog d = new Dialog(a); d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = hojita(d, "Escala en " + j.papel.toLowerCase(Locale.ROOT)); double ya = j.s; j.s = 0; HojaDxf p = fab.hoja(j); j.s = ya;
        renglon(l, "La que propone la app", p.textoEscala(), ya == 0, true, () -> { j.s = 0; d.dismiss(); calc.run(); });
        for (double s : Ajuste.ESC) renglon(l, Ajuste.escala(s), p.cabria(s) ? s == 1 ? "tamaño real" : "" : "no cabe", ya == s, p.cabria(s), () -> { j.s = s; d.dismiss(); calc.run(); });
        renglon(l, "Otra escala", "usted la escribe", false, true, () -> { d.dismiss(); EditText w = new EditText(a); w.setText("1:"); w.setSelection(2); w.setTextSize(20); w.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); new AlertDialog.Builder(a).setTitle("Escriba la escala (1:75)").setView(w).setPositiveButton("Listo", (q, z) -> { double x = Ajuste.leer(w.getText().toString()); if (x <= 0) { aviso("Escríbala así: 1:75"); return; } j.s = x; calc.run(); }).setNegativeButton("Cancelar", null).show(); }); d.show(); ancha(d);
    }
    private void plumas() {
        Dialog d = new Dialog(a); d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = hojita(d, "Plumas · " + j.plumas.nombre); TextView s = t("Toque un color para cambiarle el grosor. Queda guardado para todos los planos.", 15, Color.BLACK, false); s.setPadding(dp(4), dp(4), dp(4), dp(8)); l.addView(s);
        for (int c : colores) {
            LinearLayout f = new LinearLayout(a); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(dp(6), dp(8), dp(6), dp(8)); View q = new View(a); q.setBackground(caja(c, Color.BLACK, 3)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(24), dp(24)); p.rightMargin = dp(10); f.addView(q, p); String u = Plumas.uso(c), n = co.jose.chpdxf.Completo.nombreColor(c); LinearLayout z = new LinearLayout(a); z.setOrientation(LinearLayout.VERTICAL); z.addView(t(n, 16, Color.BLACK, true)); if (!u.isEmpty()) z.addView(t(u, 13, 0xFF333333, false)); f.addView(z, new LinearLayout.LayoutParams(0, -2, 1.3f));
            View ra = new View(a); ra.setBackgroundColor(Color.BLACK); LinearLayout.LayoutParams pr2 = new LinearLayout.LayoutParams(0, Math.max(1, Math.round((float) (j.plumas.pluma(c) / 25.4 * 160 * this.d))), 1); pr2.rightMargin = dp(12); f.addView(ra, pr2); TextView v = t(mm(j.plumas.pluma(c)) + "  ▾", 17, Color.BLACK, true); v.setGravity(Gravity.CENTER); v.setPadding(dp(10), dp(7), dp(10), dp(7)); v.setBackground(caja(Color.WHITE, Color.BLACK, 8)); f.addView(v); f.setContentDescription("Pluma " + n); l.addView(f);
            f.setOnClickListener(w -> { String[] o = new String[Plumas.GRUESOS.length]; int k = -1; for (int i = 0; i < o.length; i++) { o[i] = mm(Plumas.GRUESOS[i]) + " mm"; if (Math.abs(Plumas.GRUESOS[i] - j.plumas.pluma(c)) < 1e-6) k = i; } new AlertDialog.Builder(a).setTitle(n + " · grosor en el papel").setSingleChoiceItems(o, k, (y, i) -> { j.plumas.poner(c, Plumas.GRUESOS[i]); y.dismiss(); d.dismiss(); calc.run(); plumas(); }).show(); });
        }
        LinearLayout b = new LinearLayout(a); b.setPadding(0, dp(10), 0, 0); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(dp(3), 0, dp(3), 0);
        b.addView(chico("Otra hoja", 0xFF37474F, () -> { List<String> hs = j.plumas.hojas(); List<String> o = new ArrayList<>(hs); o.add("＋  Hacer una nueva"); boolean bo = !j.plumas.nombre.equals("Normal"); if (bo) o.add("✕  Borrar «" + j.plumas.nombre + "»"); new AlertDialog.Builder(a).setTitle("Hojas de plumas").setItems(o.toArray(new String[0]), (y, i) -> { if (i < hs.size()) { j.plumas.abrir(hs.get(i)); d.dismiss(); calc.run(); plumas(); } else if (i == hs.size()) { EditText w = new EditText(a); w.setHint("Aluminio, Casa…"); new AlertDialog.Builder(a).setTitle("Nombre de la hoja").setView(w).setPositiveButton("Crear", (q, z) -> { String n = w.getText().toString().replaceAll("[\\n,:]", " ").trim(); if (n.isEmpty()) return; j.plumas.nueva(n); d.dismiss(); calc.run(); plumas(); }).setNegativeButton("Cancelar", null).show(); } else { j.plumas.borrar(); d.dismiss(); calc.run(); plumas(); } }).show(); }), p);
        b.addView(chico("Como venían", 0xFF7A503C, () -> { j.plumas.comoVenian(); d.dismiss(); calc.run(); plumas(); }), p); b.addView(chico("Listo", VERDE, d::dismiss), p); l.addView(b); d.show(); ancha(d);
    }
    private static String mm(double g) { return String.format(Locale.US, "%.2f", g).replace('.', ','); }
    private EditText campo(String h, double v) { EditText w = new EditText(a); w.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL); w.setText(String.valueOf(Math.round(v))); w.setContentDescription(h); w.setTextSize(18); return w; }
    private static double num(EditText w) { try { return Double.parseDouble(w.getText().toString().replace(',', '.')); } catch (NumberFormatException x) { return 0; } }
    private LinearLayout hojita(Dialog d, String tit) { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(12), dp(14), dp(12)); l.setBackgroundColor(Color.WHITE); l.addView(t(tit, 20, Color.BLACK, true)); ScrollView s = new ScrollView(a); s.setBackgroundColor(Color.WHITE); s.addView(l); d.setContentView(s); return l; }
    private void ancha(Dialog d) { d.getWindow().setLayout(-1, -2); }
    private void renglon(LinearLayout l, String n, String m, boolean on, boolean cabe, Runnable r) { LinearLayout f = new LinearLayout(a); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(dp(12), dp(11), dp(12), dp(11)); f.setBackground(caja(on ? 0xFFDFF0DF : cabe ? Color.WHITE : 0xFFE4E4E4, on ? Color.BLACK : 0, on ? 8 : 0)); f.addView(t((on ? "✔ " : "") + n, 17, Color.BLACK, true), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t(m, 15, Color.BLACK, false)); f.setContentDescription(n); f.setOnClickListener(q -> r.run()); l.addView(f); View v = new View(a); v.setBackgroundColor(0xFFBDBDBD); l.addView(v, new LinearLayout.LayoutParams(-1, dp(0.7f))); }
    private void rotulo(LinearLayout l, String s) { TextView x = t(s, 17, Color.BLACK, true); x.setPadding(0, dp(12), 0, dp(3)); l.addView(x); }
    private TextView lista(LinearLayout l, Runnable r) { TextView b = t("", 16, Color.BLACK, true); b.setPadding(dp(12), dp(11), dp(12), dp(11)); b.setBackground(caja(0xFFFFF3D1, Color.BLACK, 8)); b.setOnClickListener(q -> r.run()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(3); l.addView(b, p); return b; }
    private void fichas(LinearLayout l, String tit, int k, String... n) { rotulo(l, tit); LinearLayout f = new LinearLayout(a); TextView[] o = new TextView[n.length]; for (int i = 0; i < n.length; i++) { int z = i; TextView b = t(n[i], n.length > 3 ? 13 : 15, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setSingleLine(true); b.setPadding(dp(2), dp(10), dp(2), dp(10)); b.setBackground(caja(e[k] == i ? 0xFFCFE8CF : Color.WHITE, Color.BLACK, 8)); o[i] = b; LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(dp(2), 0, dp(2), 0); f.addView(b, p); b.setOnClickListener(q -> { e[k] = z; for (int w = 0; w < o.length; w++) o[w].setBackground(caja(w == z ? 0xFFCFE8CF : Color.WHITE, Color.BLACK, 8)); calc.run(); }); } l.addView(f); }
    private TextView chico(String s, int c, Runnable r) { TextView b = boton(s, c, r); b.setTextSize(15); b.setSingleLine(true); b.setPadding(dp(4), dp(11), dp(4), dp(11)); return b; }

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
        }, new PrintAttributes.Builder().setMediaSize(papel(h, ac)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build());
    }

    private static PrintAttributes.MediaSize papel(HojaDxf h, boolean ac) {
        PrintAttributes.MediaSize s; switch (h.j.papel) { case "Carta": s = PrintAttributes.MediaSize.NA_LETTER; break; case "Legal": s = PrintAttributes.MediaSize.NA_LEGAL; break; case "Tabloide": s = PrintAttributes.MediaSize.NA_TABLOID; break; case "A5": s = PrintAttributes.MediaSize.ISO_A5; break; case "A4": s = PrintAttributes.MediaSize.ISO_A4; break; case "A3": s = PrintAttributes.MediaSize.ISO_A3; break; case "A2": s = PrintAttributes.MediaSize.ISO_A2; break; case "A1": s = PrintAttributes.MediaSize.ISO_A1; break; case "A0": s = PrintAttributes.MediaSize.ISO_A0; break;
            default: s = new PrintAttributes.MediaSize("CHP_" + Math.round(h.j.w) + "x" + Math.round(h.j.h), h.j.papel, (int) Math.round(h.j.w / 0.0254), (int) Math.round(h.j.h / 0.0254)); }
        return ac ? s.asLandscape() : s.asPortrait();
    }

    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView q = new TextView(a); q.setText(s); q.setTextSize(z); q.setTextColor(c); if (n) q.setTypeface(Typeface.DEFAULT_BOLD); return q; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.4f), borde); return g; }
    private TextView opcion(String s) { TextView o = t(s, 16, Color.BLACK, false); o.setTag(s); o.setPadding(dp(12), dp(10), dp(12), dp(10)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(3), 0, dp(3)); o.setLayoutParams(p); return o; }
    private void marcar(TextView o, boolean si) { o.setText((si ? "◉  " : "◯  ") + o.getTag()); o.setBackground(caja(si ? 0xFFDFF0DF : Color.WHITE, Color.BLACK, 8)); }
    private TextView boton(String s, int c, Runnable r) { TextView b = t(s, 17, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(c, 0, 9)); b.setPadding(dp(12), dp(12), dp(12), dp(12)); b.setOnClickListener(q -> r.run()); return b; }
    private void aviso(String s) { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); }
}
