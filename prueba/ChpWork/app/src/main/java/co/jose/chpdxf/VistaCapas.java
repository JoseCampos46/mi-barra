package co.jose.chpdxf;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/** El plano tal cual en la pantalla: dos dedos acercan, un dedo mueve, un toque dice en qué capa está esa línea. */
public class VistaCapas extends View {
    public interface Oyente { void toco(String t); }
    public final DibujoCapas dib; public final Completo c; public Oyente oyente; public boolean hoja;
    private double esc = 1, ox, oy; private boolean encuadrado; private final float d; private final GestureDetector g; private final ScaleGestureDetector z; private final Runnable quitar = () -> { if (oyente != null) oyente.toco(null); };

    public VistaCapas(Context x, Completo c) {
        super(x); this.c = c; dib = new DibujoCapas(c); d = getResources().getDisplayMetrics().density; dib.fino = Math.max(1.5f, 0.75f * d); fondo(Color.WHITE);
        z = new ScaleGestureDetector(x, new ScaleGestureDetector.SimpleOnScaleGestureListener() { @Override public boolean onScale(ScaleGestureDetector e) { acercar(e.getScaleFactor(), e.getFocusX(), e.getFocusY()); return true; } });
        g = new GestureDetector(x, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { ox -= dx; oy -= dy; invalidate(); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { acercar(2, e.getX(), e.getY()); return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { String s = capaEn((e.getX() - ox) / esc, (oy - e.getY()) / esc, 14 * d / esc); removeCallbacks(quitar); if (oyente != null) oyente.toco(s); if (s != null) postDelayed(quitar, 5000); return true; }
        });
    }

    /** El color de atrás; las líneas se acomodan para que se vean. */
    public void fondo(int c) { dib.fondo = c; setBackgroundColor(c); invalidate(); }
    public void acercar(double f, float x, float y) { double e = Math.max(1e-6, Math.min(1e6, esc * f)); f = e / esc; ox = x - (x - ox) * f; oy = y - (y - oy) * f; esc = e; invalidate(); }
    public void zoom() { acercar(1.6, getWidth() / 2f, getHeight() / 2f); }
    /** El botón «Todo»: si hay algo suelto muy lejos, cada toque cambia entre el dibujo y todo. Devuelve el aviso, o null. */
    public String cambiar() { if (!hoja && c.hayLejos()) c.entero = !c.entero; todo(); return hoja || !c.hayLejos() ? null : c.entero ? "Todo, con lo que está suelto lejos" : "Solo el dibujo principal"; }
    public void todo() { if (getWidth() == 0) return; double[] k = c.caja(hoja); double w = Math.max(1e-6, k[2] - k[0]), h = Math.max(1e-6, k[3] - k[1]); esc = Math.min((getWidth() - 20 * d) / w, (getHeight() - 20 * d) / h); ox = getWidth() / 2.0 - (k[0] + k[2]) / 2 * esc; oy = getHeight() / 2.0 + (k[1] + k[3]) / 2 * esc; invalidate(); }

    /** El nombre de la capa de lo que hay en ese punto, y su letrero si es un texto. */
    public String capaEn(double x, double y, double tol) {
        double m = tol; Trazo r = null;
        for (Trazo t : hoja ? c.hoja : c.modelo) {
            if (!c.ve(t)) continue; if (t.txt != null) { double[] b = {1e30, 1e30, -1e30, -1e30}; t.caja(b); if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) { r = t; m = -1; } continue; } if (t.p == null) continue; int n = t.p.length / 2;
            for (int i = 0; i < (t.cerrado ? n : n - 1); i++) { int j = (i + 1) % n; double ax = t.p[2 * i], ay = t.p[2 * i + 1], dx = t.p[2 * j] - ax, dy = t.p[2 * j + 1] - ay, l = dx * dx + dy * dy, q = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / l)), e = Math.hypot(ax + q * dx - x, ay + q * dy - y); if (e < m) { m = e; r = t; } }
        }
        return r == null ? null : "Capa " + c.capas.get(r.capa).nombre + (r.txt == null ? "" : " · " + r.txt.trim());
    }

    @Override protected void onDetachedFromWindow() { removeCallbacks(quitar); super.onDetachedFromWindow(); }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { encuadrado = false; }
    @Override public boolean onTouchEvent(MotionEvent e) { z.onTouchEvent(e); if (!z.isInProgress()) g.onTouchEvent(e); return true; }
    @Override protected void onDraw(Canvas k) { super.onDraw(k); if (!encuadrado) { encuadrado = true; todo(); } dib.pintar(k, hoja, esc, ox, oy, getWidth(), getHeight()); }

    // ---------------- la lista de capas ----------------

    /** Prender y apagar capas (solo para mirar e imprimir: el archivo no cambia). */
    public void capas(Activity a) {
        Dialog dl = new Dialog(a); dl.requestWindowFeature(Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(12), dp(14), dp(12)); l.setBackgroundColor(Color.WHITE); TextView t = t(a, "Capas del plano", 20, true); l.addView(t);
        TextView s = t(a, "Toque una para verla o esconderla. Lo escondido no se imprime.", 15, false); s.setPadding(0, dp(2), 0, dp(8)); l.addView(s); java.util.List<Completo.Capa> v = new java.util.ArrayList<>(); for (Completo.Capa q : c.capas) if (q.cuantos > 0) v.add(q); v.sort((x, y) -> x.nombre.compareToIgnoreCase(y.nombre)); ListView li = new ListView(a); li.setDividerHeight(dp(1)); boolean[] antes = new boolean[c.capas.size()]; for (int i = 0; i < antes.length; i++) antes[i] = c.capas.get(i).ve;
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return v.size(); } @Override public Object getItem(int i) { return i; } @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View x, ViewGroup g) {
                LinearLayout f = (LinearLayout) x; if (f == null) { f = new LinearLayout(a); f.setGravity(Gravity.CENTER_VERTICAL); f.setPadding(dp(4), dp(10), dp(12), dp(10)); f.addView(t(a, "", 20, true), new LinearLayout.LayoutParams(dp(38), -2)); View co = new View(a); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(22), dp(22)); p.rightMargin = dp(10); f.addView(co, p); f.addView(t(a, "", 17, true), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(t(a, "", 14, false)); }
                Completo.Capa q = v.get(i); ((TextView) f.getChildAt(0)).setText(q.ve ? "☑" : "☐"); GradientDrawable r = new GradientDrawable(); r.setColor(q.color); r.setStroke(dp(1), Color.BLACK); f.getChildAt(1).setBackground(r); ((TextView) f.getChildAt(2)).setText(q.nombre); ((TextView) f.getChildAt(3)).setText(q.ve ? "se ve" : "apagada"); f.setContentDescription("Capa " + q.nombre); return f; } };
        li.setAdapter(ad); li.setOnItemClickListener((p, x, i, q) -> { v.get(i).ve = !v.get(i).ve; ad.notifyDataSetChanged(); invalidate(); }); l.addView(li, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout f = new LinearLayout(a); f.setPadding(0, dp(8), 0, 0); boton(a, f, "Todas", 0xFF0D47A1, () -> { for (Completo.Capa q : c.capas) q.ve = true; ad.notifyDataSetChanged(); invalidate(); }); boton(a, f, "Como venían", 0xFF555555, () -> { for (int i = 0; i < antes.length; i++) c.capas.get(i).ve = antes0 == null ? antes[i] : antes0[i]; ad.notifyDataSetChanged(); invalidate(); }); boton(a, f, "Listo", 0xFF2E7D32, dl::dismiss); l.addView(f);
        if (antes0 == null) antes0 = antes; dl.setContentView(l); dl.show(); int alto = getResources().getDisplayMetrics().heightPixels; dl.getWindow().setLayout(-1, Math.min((int) (alto * 0.85), dp(190) + v.size() * dp(48)));
    }
    private boolean[] antes0;
    private int dp(float x) { return Math.round(x * d); }
    private static TextView t(Context a, String s, float z, boolean n) { TextView t = new TextView(a); t.setText(s); t.setTextSize(z); t.setTextColor(Color.BLACK); if (n) t.setTypeface(Typeface.DEFAULT_BOLD); return t; }
    private void boton(Context a, LinearLayout f, String s, int c, Runnable r) { TextView b = t(a, s, 15, true); b.setTextColor(Color.WHITE); b.setGravity(Gravity.CENTER); b.setSingleLine(true); GradientDrawable g = new GradientDrawable(); g.setColor(c); g.setCornerRadius(8 * d); b.setBackground(g); b.setPadding(dp(4), dp(11), dp(4), dp(11)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(dp(3), 0, dp(3), 0); b.setOnClickListener(q -> r.run()); f.addView(b, p); }
}
