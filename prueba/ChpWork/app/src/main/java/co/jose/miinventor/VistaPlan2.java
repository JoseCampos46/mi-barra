package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Completo;
import co.jose.chpdxf.Curva;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.DibujoCapas;
import co.jose.chpdxf.Grupo;
import co.jose.chpdxf.M;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.Trazo;

/** v10 · La hoja del Plano: pinta, busca con el cuadrito y agarra los puntos con imán. */
final class VistaPlan2 extends View {
    static final int LIBRE = 0, CUADRITO = 1, PUNTO = 2, AGARRAR = 3, VENTANA = 4;

    /** Un punto imantado. ref/k dicen de quién es, para poder amarrarlo. */
    static final class Iman { double x, y; String n; Plan2.Ref ref, otra; int k; Iman(double x, double y, String n, Plan2.Ref r, int k) { this.x = x; this.y = y; this.n = n; ref = r; this.k = k; } }

    interface Oyente {
        void toque(double x, double y, Plan2.Ref r, Plan2.Amarre a);
        void punto(double x, double y, Iman i);
        void solto(Set<Integer> g, Iman desde, double dx, double dy);      // MOVE / COPY
        void punta(Plan2.Ent e, int k, double x, double y, Iman i);        // estirar
        void cotaMovida(Plan2.Amarre a);
        void ventana(double x0, double y0, double x1, double y1, boolean toca);   // v10.2: el recuadro para coger varias
    }

    Plan2 p = new Plan2(); Oyente oy; int modo = LIBRE;
    final Dibujo dib = new Dibujo(); private Montaje mon = new Montaje(); private DibujoCapas dc;
    final Set<Integer> sel = new java.util.LinkedHashSet<>(); private int fondo = Color.BLACK; private boolean os = true;   // sel: lo escogido con la ventana; os: el fondo es oscuro
    boolean orto, verAmarres = true, conFondo; final Set<String> imanes = new HashSet<>(java.util.Arrays.asList("END", "MID", "CEN", "INT", "PER", "QUA"));
    double[] base; int goma = -1;                     // goma: qué se previsualiza (LIN, CIR, rectángulo = 9)
    final List<double[]> puntos = new ArrayList<>();  // los ya puestos del comando
    int elegida = -1; Plan2.Amarre amElegido; final Set<Integer> rojas = new HashSet<>(); final Set<Integer> rojosAm = new HashSet<>();
    final List<Object[]> cuadros = new ArrayList<>(); // {Ref, x, y} con su número
    List<Curva> fantasma; final List<Plan2.Ref> luces = new ArrayList<>();   // lo que se va a poner, y las líneas que une un amarre
    double esc = 2, ox, oyy; private boolean puesto;
    double curX, curY, crudoX, crudoY; boolean cursor; Iman iman;
    private final float d; private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); private final ScaleGestureDetector z; private boolean dos, movio; private float dx0, dy0, ux, uy; private double fx, fy;
    private List<Iman> lista = new ArrayList<>(); private final List<double[]> rastro = new ArrayList<>(); private double[] guiaX, guiaY;
    private float venX, venY, venA, venB; private boolean ventana;
    private Set<Integer> agarrado; private Iman desde; private double agX, agY; private int punta = -1; private Plan2.Amarre cotaMano;
    private final List<Object[]> iconos = new ArrayList<>();   // {RectF, Amarre}
    private boolean late; private final Runnable latido = new Runnable() { @Override public void run() { late = !late; if (p.vacio() || modo == PUNTO) { invalidate(); } postDelayed(this, 600); } };

    VistaPlan2(Context c) {
        super(c); d = getResources().getDisplayMetrics().density; fondo(Color.BLACK); dib.minimo = 13 * d; dib.sinApagar = true;
        z = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() { @Override public boolean onScale(ScaleGestureDetector e) { acercar(e.getScaleFactor(), e.getFocusX(), e.getFocusY()); return true; } });
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); postDelayed(latido, 600); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(latido); super.onDetachedFromWindow(); }

    void fondo(int c) { fondo = c; os = Completo.oscuro(c); setBackgroundColor(c); dib.fondo = c; if (dc != null) dc.fondo = c; invalidate(); }
    /** El color, acomodado al fondo: negro sobre negro no se vería. */
    private int tin(int c) { return !os ? c : c == Color.BLACK ? Color.WHITE : c == 0xFF1565C0 ? 0xFF6FB8FF : c == 0xFFD32F2F ? 0xFFFF6B6B : c; }

    /** El dibujo cambió: se rehace lo que se pinta y la lista de imanes. */
    void cambio() {
        mon = p.montaje(); dc = new DibujoCapas(p.trazos()); dc.fondo = fondo; sel.retainAll(p.ents.keySet()); lista = new ArrayList<>(); lista.add(new Iman(0, 0, "0,0", null, 0));
        for (Plan2.Ent e : p.ents.values()) {
            if (e.oculta) continue; Plan2.Ref r = Plan2.ref(e);
            if (e.tipo == Plan2.LIN) { lista.add(new Iman(e.v[0], e.v[1], "END", r, 0)); lista.add(new Iman(e.v[2], e.v[3], "END", r, 1)); lista.add(new Iman((e.v[0] + e.v[2]) / 2, (e.v[1] + e.v[3]) / 2, "MID", r, 2)); }
            else if (e.tipo == Plan2.GRU) { lista.add(new Iman(e.v[0], e.v[1], "MID", null, 0)); List<Curva> l = e.bordes(); if (e.g.clase == Grupo.ACHURADO || l.size() > 600) continue; double[] m = e.matriz(); for (Curva c : l) lista.add(new Iman(M.x(m, c.x1, c.y1), M.y(m, c.x1, c.y1), "END", null, 0)); }
            else if (e.tipo == Plan2.TXT) lista.add(new Iman(e.v[0], e.v[1], "END", null, 0));
            else if (e.tipo == Plan2.BLO) { double[] m = e.matriz(); List<Curva> l = e.bordes(); for (int s = 0; s < l.size(); s++) { Curva c = l.get(s); Plan2.Ref b = new Plan2.Ref(e.id, s); lista.add(new Iman(M.x(m, c.x1, c.y1), M.y(m, c.x1, c.y1), "END", b, 0)); if (c.arco()) lista.add(new Iman(M.x(m, c.cx, c.cy), M.y(m, c.cx, c.cy), "CEN", b, 2)); else lista.add(new Iman(M.x(m, (c.x1 + c.x2) / 2, (c.y1 + c.y2) / 2), M.y(m, (c.x1 + c.x2) / 2, (c.y1 + c.y2) / 2), "MID", b, 2)); } }
            else { lista.add(new Iman(e.v[0], e.v[1], "CEN", r, 2)); if (e.tipo == Plan2.ARC) for (int k = 0; k < 2; k++) { double[] w = p.punto(r, k); lista.add(new Iman(w[0], w[1], "END", r, k)); } else for (int i = 0; i < 4; i++) lista.add(new Iman(e.v[0] + e.v[2] * Math.cos(i * Math.PI / 2), e.v[1] + e.v[2] * Math.sin(i * Math.PI / 2), "QUA", r, -1)); }
        }
        invalidate();
    }

    // ---------------- pantalla ↔ dibujo ----------------

    double mx(float x) { return (x - ox) / esc; } double my(float y) { return (oyy - y) / esc; }
    float px(double x) { return (float) (x * esc + ox); } float py(double y) { return (float) (oyy - y * esc); }
    void acercar(double f, float x, float y) { double e = Math.max(1e-5, Math.min(5000, esc * f)); f = e / esc; ox = x - (x - ox) * f; oyy = y - (y - oyy) * f; esc = e; quieta = false; invalidate(); }
    boolean todoTodo, lejos, quieta;   // lejos: hay algo suelto lejísimos, que dejaría el dibujo como un punto
    void todo() { if (getWidth() == 0) return; double[] c = p.caja(); if (p.ents.size() > 7) { List<double[]> l = new ArrayList<>(); for (Plan2.Ent e : p.ents.values()) if (!e.oculta) l.add(p.caja(e)); double[] k = Completo.principal(l); if (k != null && !todoTodo) c = k; lejos = k != null; } if (c == null) c = new double[]{-20, -20, 180, 180}; double w = Math.max(5, c[2] - c[0]), h = Math.max(5, c[3] - c[1]); esc = Math.min((getWidth() - 56 * d) / w, (getHeight() - 56 * d) / h); ox = getWidth() / 2.0 - (c[0] + c[2]) / 2 * esc; oyy = getHeight() / 2.0 + (c[1] + c[3]) / 2 * esc; quieta = true; invalidate(); }
    /** Todo, pero dejando campo alrededor para seguir poniendo piezas. */
    void todoConSitio() { todo(); acercar(0.5, getWidth() / 2f, getHeight() / 2f); }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { if ((!puesto || quieta) && w > 0) { puesto = true; todo(); } else if (b > 0) { oyy += (h - b) / 2.0; ox += (w - a) / 2.0; } }

    // ---------------- buscar con el cuadrito ----------------

    Plan2.Ref buscar(double x, double y, double tol) {
        Plan2.Ref mejor = null; double dm = tol;
        for (Plan2.Ent e : p.ents.values()) {
            if (e.oculta) continue; double[] c = p.caja(e); if (x < c[0] - tol || x > c[2] + tol || y < c[1] - tol || y > c[3] + tol) continue;
            if (e.tipo == Plan2.TXT) { if (dm > tol * 0.5) { dm = tol * 0.5; mejor = Plan2.ref(e); } continue; }
            if (e.tipo == Plan2.LIN) { double w = NBoceto.distSeg(x, y, e.v[0], e.v[1], e.v[2], e.v[3]) * 0.9; if (w < dm) { dm = w; mejor = Plan2.ref(e); } continue; }
            if (e.tipo == Plan2.CIR) { double w = Math.abs(Math.hypot(x - e.v[0], y - e.v[1]) - e.v[2]) * 0.9; if (w < dm) { dm = w; mejor = Plan2.ref(e); } continue; }
            if (e.tipo == Plan2.ARC) { double w = distCurva(Plan2.arco(e), x, y) * 0.9; if (w < dm) { dm = w; mejor = Plan2.ref(e); } continue; }
            double[] i = M.alReves(e.matriz()); double lx = M.x(i, x, y), ly = M.y(i, x, y); if (e.tipo == Plan2.GRU) { double w = 1e30; for (Curva k : e.bordes()) w = Math.min(w, distCurva(k, lx, ly) * e.sx); for (Trazo t : e.g.t) if (t.txt != null || t.lleno) { double[] b = {1e30, 1e30, -1e30, -1e30}; t.caja(b); if (lx >= b[0] && lx <= b[2] && ly >= b[1] && ly <= b[3]) w = Math.min(w, tol * 0.55); } if (e.g.clase == Grupo.ACHURADO) w = Math.max(w, tol * 0.6); if (w < dm) { dm = w; mejor = Plan2.ref(e); } continue; } List<Curva> l = e.bordes(); for (int s = 0; s < l.size(); s++) { double w = distCurva(l.get(s), lx, ly) * e.sx; if (w < dm) { dm = w; mejor = new Plan2.Ref(e.id, s); } }
        }
        if (mejor == null) for (Plan2.Ent e : p.ents.values()) if (e.tipo == Plan2.BLO && !e.oculta) { double[] i = M.alReves(e.matriz()); if (e.b.adentro(M.x(i, x, y), M.y(i, x, y))) mejor = new Plan2.Ref(e.id, -1); }
        return mejor;
    }
    private static double distCurva(Curva c, double x, double y) {
        if (!c.arco()) return NBoceto.distSeg(x, y, c.x1, c.y1, c.x2, c.y2); double a = Math.atan2(y - c.cy, x - c.cx), t = c.giro >= 0 ? a - c.a0 : c.a0 - a; t %= 2 * Math.PI; if (t < 0) t += 2 * Math.PI;
        return t <= Math.abs(c.giro) ? Math.abs(Math.hypot(x - c.cx, y - c.cy) - c.r) : Math.min(Math.hypot(x - c.x1, y - c.y1), Math.hypot(x - c.x2, y - c.y2));
    }

    /** El imán: devuelve el punto especial más cercano, o null. */
    private Iman imantar(double x, double y) {
        double tol = 14 * d / esc, dm = tol; Iman m = null; Set<Integer> fuera = agarrado == null ? new HashSet<>() : agarrado;
        for (Iman i : lista) { if (!i.n.equals("0,0") && !imanes.contains(i.n)) continue; if (i.ref != null && fuera.contains(i.ref.e)) continue; double w = Math.hypot(i.x - x, i.y - y) * (i.n.equals("MID") || i.n.equals("QUA") ? 1.25 : 1); if (w < dm) { dm = w; m = i; } }
        for (double[] v : puntos) { double w = Math.hypot(v[0] - x, v[1] - y); if (w < dm) { dm = w; m = new Iman(v[0], v[1], "END", null, 0); } }
        if (m != null) return m;
        // cruces y perpendiculares: solo con lo que está cerca del dedo
        List<Plan2.Ref> cer = new ArrayList<>(); List<double[]> ls = new ArrayList<>();
        for (Plan2.Ent e : p.ents.values()) { if (e.oculta || e.tipo == Plan2.TXT || fuera.contains(e.id) || cer.size() > 14) continue; double[] c = p.caja(e); if (x < c[0] - tol || x > c[2] + tol || y < c[1] - tol || y > c[3] + tol) continue; int n = e.tipo == Plan2.BLO ? e.bordes().size() : 1; for (int s = 0; s < n; s++) { Plan2.Ref r = new Plan2.Ref(e.id, e.tipo == Plan2.BLO ? s : -1); if (!p.esLinea(r)) continue; double[] l = p.linea(r); if (NBoceto.distSeg(x, y, l[0], l[1], l[2], l[3]) < tol) { cer.add(r); ls.add(l.clone()); } } }
        if (imanes.contains("INT")) for (int i = 0; i < ls.size(); i++) for (int j = i + 1; j < ls.size(); j++) { double[] c = Plan2.cruce(ls.get(i), ls.get(j)); if (c == null) continue; double w = Math.hypot(c[0] - x, c[1] - y); if (w < dm) { dm = w; m = new Iman(c[0], c[1], "INT", cer.get(i), 3); m.otra = cer.get(j); } }
        if (m == null && base != null && imanes.contains("PER")) for (int i = 0; i < ls.size(); i++) { double[] l = ls.get(i); double n = Plan2.largo(l), s = Plan2.lado(l, base[0], base[1]); double bx = base[0] + s * (l[3] - l[1]) / n, by = base[1] - s * (l[2] - l[0]) / n, w = Math.hypot(bx - x, by - y); if (w < dm) { dm = w; m = new Iman(bx, by, "PER", cer.get(i), -1); } }
        if (m == null && imanes.contains("NEA")) for (int i = 0; i < ls.size(); i++) { double[] l = ls.get(i); double n = Plan2.largo(l), t = Math.max(0, Math.min(1, ((x - l[0]) * (l[2] - l[0]) + (y - l[1]) * (l[3] - l[1])) / (n * n))); double bx = l[0] + t * (l[2] - l[0]), by = l[1] + t * (l[3] - l[1]), w = Math.hypot(bx - x, by - y); if (w < dm) { dm = w; m = new Iman(bx, by, "NEA", cer.get(i), -1); } }
        return m;
    }

    private void mira(double x, double y) {
        guiaX = guiaY = null; iman = imantar(x, y); if (iman != null) { curX = iman.x; curY = iman.y; if (rastro.isEmpty() || Math.hypot(rastro.get(rastro.size() - 1)[0] - curX, rastro.get(rastro.size() - 1)[1] - curY) > 1e-6) { rastro.add(new double[]{curX, curY}); if (rastro.size() > 3) rastro.remove(0); } if (!orto || base == null) return; iman = null; x = curX; y = curY; }
        double t = 9 * d / esc; for (double[] r : rastro) { if (Math.abs(r[0] - x) < t) { x = r[0]; guiaX = r; } if (Math.abs(r[1] - y) < t) { y = r[1]; guiaY = r; } }
        if (base != null && goma != 9) { double ax = Math.abs(x - base[0]), ay = Math.abs(y - base[1]); if (orto) { if (ax >= ay) y = base[1]; else x = base[0]; } else if (ay < ax * 0.035) y = base[1]; else if (ax < ay * 0.035) x = base[0]; }
        curX = x; curY = y;
    }

    // ---------------- el dedo ----------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        z.onTouchEvent(e); int n = e.getPointerCount(), a = e.getActionMasked();
        if (n >= 2) {
            float x = (e.getX(0) + e.getX(1)) / 2, y = (e.getY(0) + e.getY(1)) / 2; if (!dos) { dos = true; cursor = false; ventana = false; agarrado = null; desde = null; punta = -1; cotaMano = null; } else if (a == MotionEvent.ACTION_MOVE) { ox += x - ux; oyy += y - uy; quieta = false; } ux = x; uy = y; invalidate(); return true;
        }
        if (dos) { if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) dos = false; return true; }
        float x = e.getX(), y = e.getY();
        switch (a) {
            case MotionEvent.ACTION_DOWN: {
                dx0 = ux = x; dy0 = uy = y; movio = false; cotaMano = null; punta = -1; agarrado = null;
                if (modo == VENTANA) { venX = x; venY = y; }
                else if (modo == PUNTO) { cursor = true; mira(mx(x), my(y)); }
                else if (modo == AGARRAR && !sel.isEmpty()) { desde = imantar(mx(x), my(y)); agarrado = new HashSet<>(sel); agX = desde != null ? desde.x : mx(x); agY = desde != null ? desde.y : my(y); }
                else if (modo == AGARRAR) { Plan2.Ref r = buscar(mx(x), my(y), 18 * d / esc); if (r != null) { desde = null; Iman i = imantar(mx(x), my(y)); agarrado = p.figura(r.e); if (i != null && i.ref != null && agarrado.contains(i.ref.e)) desde = i; agX = desde != null ? desde.x : mx(x); agY = desde != null ? desde.y : my(y); elegida = r.e; } }
                else if (modo == LIBRE) { cotaMano = cotaEn(x, y); if (cotaMano == null && elegida >= 0 && p.ents.containsKey(elegida)) { Plan2.Ent en = p.ents.get(elegida); int ks = en.tipo == Plan2.LIN ? 2 : 0; for (int k = 0; k < ks; k++) { double[] w = p.punto(Plan2.ref(en), k); if (Math.hypot(px(w[0]) - x, py(w[1]) - y) < 22 * d) punta = k; } if (en.tipo == Plan2.CIR || en.tipo == Plan2.ARC) if (Math.hypot(px(en.v[0]) - x, py(en.v[1]) - y) < 20 * d) punta = 2; } }
                invalidate(); return true; }
            case MotionEvent.ACTION_MOVE: {
                if (!movio && Math.hypot(x - dx0, y - dy0) < 9 * d) return true;
                if (!movio) { movio = true; ux = x; uy = y; }
                if (modo == VENTANA) { venA = x; venB = y; ventana = true; }
                else if (modo == PUNTO) mira(mx(x), my(y));
                else if (agarrado != null) { base = new double[]{agX, agY}; int g = goma; goma = -1; mira(mx(x), my(y)); goma = g; cursor = true; }
                else if (punta >= 0) { base = null; mira(mx(x), my(y)); cursor = true; }
                else if (cotaMano != null) moverCota(cotaMano, mx(x), my(y));
                else { ox += x - ux; oyy += y - uy; quieta = false; }
                ux = x; uy = y; invalidate(); return true; }
            case MotionEvent.ACTION_UP: {
                boolean arr = movio; Set<Integer> g = agarrado; int pu = punta; Plan2.Amarre cm = cotaMano; agarrado = null; punta = -1; cotaMano = null; double wx = mx(x), wy = my(y);
                if (modo == VENTANA && ventana) { ventana = false; oy.ventana(Math.min(mx(venX), wx), Math.min(my(venY), wy), Math.max(mx(venX), wx), Math.max(my(venY), wy), x < venX); }
                else if (modo == PUNTO) { crudoX = wx; crudoY = wy; mira(wx, wy); cursor = false; oy.punto(curX, curY, iman); }
                else if (g != null) { cursor = false; double bx = agX, by = agY; base = null; if (arr) oy.solto(g, desde, curX - bx, curY - by); else oy.toque(wx, wy, buscar(wx, wy, 18 * d / esc), null); }
                else if (pu >= 0 && arr) { cursor = false; oy.punta(p.ents.get(elegida), pu, curX, curY, iman); }
                else if (cm != null && arr) oy.cotaMovida(cm);
                else if (!arr) { Plan2.Amarre t = cm != null ? cm : cotaEn(x, y); if (t == null) t = iconoEn(x, y); oy.toque(wx, wy, buscar(wx, wy, 18 * d / esc), t); }
                invalidate(); return true; }
            case MotionEvent.ACTION_CANCEL: cursor = false; agarrado = null; punta = -1; cotaMano = null; invalidate(); return true;
            default: return true;
        }
    }

    private Plan2.Amarre cotaEn(float x, float y) { Plan2.Amarre m = null; double dm = 24 * d; for (Plan2.Amarre a : p.amarres) { if (!a.cota() || !p.viva(a)) continue; Plan2.Cota c = p.cota(a); if (c == null) continue; double w = Math.hypot((px(c.tx) - x) / 1.3, py(c.ty) - y); if (w < dm) { dm = w; m = a; } } return m; }
    private Plan2.Amarre iconoEn(float x, float y) { for (Object[] o : iconos) { RectF r = new RectF((RectF) o[0]); r.inset(-5 * d, -5 * d); if (r.contains(x, y)) return (Plan2.Amarre) o[1]; } return null; }

    private void moverCota(Plan2.Amarre a, double x, double y) {
        Plan2.Ref r = a.r[0];
        switch (a.tipo) {
            case Plan2.LAR: case Plan2.PED: { double[] l = p.linea(r); double s = Plan2.lado(l, x, y); if (a.tipo == Plan2.PED) { double[] u = p.puntoPed(a, 1), w = p.puntoPed(a, 2); if ((w[0] - u[0]) * (l[2] - l[0]) + (w[1] - u[1]) * (l[3] - l[1]) < 0) s = -s; } a.off = s; break; }
            case Plan2.ANG: { double[] c = Plan2.cruce(p.linea(r), p.linea(a.r[1])); if (c != null) a.off = Math.hypot(x - c[0], y - c[1]); break; }
            case Plan2.RAD: case Plan2.DIA: { double[] c = p.curva(r); a.off = Math.max(1, Math.hypot(x - c[0], y - c[1]) - c[2]); break; }
            default: { Plan2.Cota c = p.cota(a); if (c == null || c.rayas.isEmpty()) return; double[] k = c.rayas.get(0); boolean lin = p.esLinea(a.r[0]) || p.esLinea(a.r[1]); double s = Plan2.lado(k, x, y); if (!lin) a.off += s; else { double[] l = p.linea(p.esLinea(a.r[0]) ? a.r[0] : a.r[1]); double n = Plan2.largo(l); a.off += ((x - k[0]) * (l[2] - l[0]) + (y - k[1]) * (l[3] - l[1])) / n; } }
        }
    }

    // ---------------- pintar ----------------

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c); iconos.clear(); dib.borde = (float) Math.max(0.7 * d, Math.min(1.9 * d, 0.45 * esc)); dib.fino = (float) Math.max(0.5 * d, Math.min(d, 0.25 * esc)); dib.raya = (float) Math.max(0.35 * d, Math.min(0.6 * d, 0.12 * esc)); dib.conFondo = conFondo;
        origen(c); dib.pintar(c, mon, esc, ox, oyy);
        if (dc != null) { dc.fino = 1.35f * d; dc.pintar(c, false, esc, ox, oyy, getWidth(), getHeight()); }
        for (int id : sel) { Plan2.Ent e = p.ents.get(id); if (e != null && !e.oculta) ent(c, e, 0xFFFFA000, 2.8f * d, 0, 0); }
        for (int id : rojas) { Plan2.Ent e = p.ents.get(id); if (e != null && !e.oculta) ent(c, e, tin(0xFFD32F2F), 3 * d, 0, 0); }
        { Plan2.Ent e = p.ents.get(elegida); if (e != null && !e.oculta && !rojas.contains(elegida)) ent(c, e, tin(0xFF1565C0), 3 * d, 0, 0); if (modo == LIBRE && e != null && e.tipo == Plan2.BLO && !e.oculta && !e.b.cotas.isEmpty()) DibujoCapas.cotas(c, e.b.cotas, e.matriz(), esc, ox, oyy, d, os); }   // las cotas que trae el perfil, solo al tocarlo
        for (Plan2.Amarre a : p.amarres) if (a.cota() && p.viva(a)) cota(c, a, rojosAm.contains(a.id) ? tin(0xFFD32F2F) : a == amElegido ? 0xFFFF8F00 : tin(0xFF1565C0));
        if (verAmarres) amarres(c);
        for (Plan2.Ref x : luces) borde(c, x, 0xFFD32F2F, 4 * d, 0, 0);
        if (modo == LIBRE && elegida >= 0 && p.ents.containsKey(elegida)) agarres(c, p.ents.get(elegida));
        if (agarrado != null && movio && agarrado.size() > 250) { double[] k = {1e30, 1e30, -1e30, -1e30}; for (int id : agarrado) { Plan2.Ent e = p.ents.get(id); if (e == null) continue; double[] z = p.caja(e); k[0] = Math.min(k[0], z[0]); k[1] = Math.min(k[1], z[1]); k[2] = Math.max(k[2], z[2]); k[3] = Math.max(k[3], z[3]); } double u = curX - agX, w = curY - agY; lapiz(tin(0xFF1565C0), 2 * d); c.drawRect(px(k[0] + u), py(k[3] + w), px(k[2] + u), py(k[1] + w), q); }
        else if (agarrado != null && movio) for (int id : agarrado) { Plan2.Ent e = p.ents.get(id); if (e != null) { if (e.tipo == Plan2.BLO) borde(c, new Plan2.Ref(id, -1), tin(0xFF1565C0), 1.6f * d, curX - agX, curY - agY); else ent(c, e, tin(0xFF1565C0), 1.6f * d, curX - agX, curY - agY); } }
        if (punta >= 0 && movio) { Plan2.Ent e = p.ents.get(elegida); if (e != null && e.tipo == Plan2.LIN) { double[] o = p.punto(Plan2.ref(e), 1 - punta); goma(c, o[0], o[1], curX, curY); } }
        int k = 0; for (Object[] o : cuadros) cuadrito(c, (Plan2.Ref) o[0], (double) o[1], (double) o[2], ++k);
        if (modo == PUNTO) previa(c); if (cursor) cruz(c);
        if (ventana) { boolean cr = venA < venX; q.setPathEffect(null); q.setStyle(Paint.Style.FILL); q.setColor(cr ? 0x3343A047 : 0x331E88E5); RectF w = new RectF(Math.min(venX, venA), Math.min(venY, venB), Math.max(venX, venA), Math.max(venY, venB)); c.drawRect(w, q); lapiz(cr ? 0xFF43A047 : 0xFF1E88E5, 2 * d); if (cr) q.setPathEffect(new DashPathEffect(new float[]{8 * d, 6 * d}, 0)); c.drawRect(w, q); q.setPathEffect(null); }
    }

    private void lapiz(int col, float w) { q.setStyle(Paint.Style.STROKE); q.setColor(col); q.setStrokeWidth(w); q.setPathEffect(null); q.setStrokeCap(Paint.Cap.ROUND); }
    private void letra(int col, float sp, Paint.Align a) { q.setStyle(Paint.Style.FILL); q.setColor(col); q.setTextSize(sp * d); q.setTextAlign(a); q.setTypeface(Typeface.DEFAULT_BOLD); q.setPathEffect(null); }

    private void origen(Canvas c) {
        float x = px(0), y = py(0); lapiz(0xFFE57373, 1.2f * d); c.drawLine(x, y, x + 34 * d, y, q); q.setColor(0xFF81C784); c.drawLine(x, y, x, y - 34 * d, q); letra(os ? 0xFFFF6B6B : 0xFFC62828, 11, Paint.Align.LEFT); c.drawText("X", x + 37 * d, y + 4 * d, q); q.setColor(0xFF2E7D32); c.drawText("Y", x - 4 * d, y - 38 * d, q);
        if (p.vacio() || modo == PUNTO) { q.setStyle(Paint.Style.FILL); q.setColor(late ? 0xFFFF6F00 : 0xFFFFD180); c.drawCircle(x, y, (late ? 7 : 5) * d, q); letra(tin(Color.BLACK), 12, Paint.Align.RIGHT); c.drawText("0,0", x - 9 * d, y + 16 * d, q); }
    }

    private void curva(Canvas c, Curva k, double dx, double dy) {
        if (!k.arco()) { c.drawLine(px(k.x1 + dx), py(k.y1 + dy), px(k.x2 + dx), py(k.y2 + dy), q); return; } float x = px(k.cx + dx), y = py(k.cy + dy), r = (float) (k.r * esc); c.drawArc(x - r, y - r, x + r, y + r, (float) -Math.toDegrees(k.a0), (float) -Math.toDegrees(k.giro), false, q);
    }
    private void ent(Canvas c, Plan2.Ent e, int col, float w, double dx, double dy) {
        if (e.tipo == Plan2.BLO) { borde(c, new Plan2.Ref(e.id, -1), col, w, dx, dy); return; }
        lapiz(col, w); if (e.tipo == Plan2.LIN) c.drawLine(px(e.v[0] + dx), py(e.v[1] + dy), px(e.v[2] + dx), py(e.v[3] + dy), q); else if (e.tipo == Plan2.CIR) c.drawCircle(px(e.v[0] + dx), py(e.v[1] + dy), (float) (e.v[2] * esc), q); else if (e.tipo == Plan2.ARC) curva(c, Plan2.arco(e), dx, dy);
        else if (e.tipo == Plan2.TXT) { letra(col, 10, Paint.Align.LEFT); Trazo t = Plan2.letrero(e); t.x += dx; t.y += dy; DibujoCapas.letra(c, q, t, px(t.x), py(t.y), (float) (e.alto * esc)); double[] k = p.caja(e); lapiz(col, d); c.drawRect(px(k[0] + dx) - 3 * d, py(k[3] + dy) - 3 * d, px(k[2] + dx) + 3 * d, py(k[1] + dy) + 3 * d, q); }
        else if (e.tipo == Plan2.GRU) { double[] m = e.matriz(); boolean ach = e.g.clase == Grupo.ACHURADO; if (ach) lapiz(col, d); int n = 0; for (Trazo o : e.g.t) { if (!p.seVe(e, o) || ++n > 3000) continue; Trazo t = o.mover(m); if (t.txt != null) { letra(col, 10, Paint.Align.LEFT); DibujoCapas.letra(c, q, t, px(t.x + dx), py(t.y + dy), (float) (t.alto * esc)); lapiz(col, ach ? d : w); continue; } int k = t.p.length / 2; float[] f = new float[4 * k]; int j = 0; for (int i = 0; i < (t.cerrado && t.cortes == null ? k : k - 1); i++) { int z = (i + 1) % k; f[j++] = px(t.p[2 * i] + dx); f[j++] = py(t.p[2 * i + 1] + dy); f[j++] = px(t.p[2 * z] + dx); f[j++] = py(t.p[2 * z + 1] + dy); } c.drawLines(f, 0, j, q); } }
    }
    private void borde(Canvas c, Plan2.Ref r, int col, float w, double dx, double dy) { Plan2.Ent e = p.ents.get(r.e); if (e == null) return; if (e.tipo != Plan2.BLO) { ent(c, e, col, w, dx, dy); return; } lapiz(col, w); double[] m = e.matriz(); List<Curva> l = e.bordes(); for (int s = 0; s < l.size(); s++) if (r.s < 0 || r.s == s) for (Curva k : l.get(s).mover(m)) curva(c, k, dx, dy); }

    private void cota(Canvas c, Plan2.Amarre a, int col) {
        Plan2.Cota k = p.cota(a); if (k == null) return; lapiz(col, 1.1f * d); if (a.apagado) q.setPathEffect(new DashPathEffect(new float[]{5 * d, 4 * d}, 0)); for (double[] r : k.rayas) c.drawLine(px(r[0]), py(r[1]), px(r[2]), py(r[3]), q); if (k.arco != null) curva(c, Curva.arco(k.arco[0], k.arco[1], k.arco[2], k.arco[3], k.arco[4]), 0, 0);
        String t = a.valor(); letra(tin(Color.BLACK), 14, Paint.Align.CENTER); float x = px(k.tx), y = py(k.ty), w = q.measureText(t) / 2 + 3 * d; c.save(); c.rotate((float) -Math.toDegrees(k.giro), x, y); q.setColor(a == amElegido ? 0xFFFFE082 : fondo); c.drawRect(x - w, y - 9 * d, x + w, y + 9 * d, q); q.setColor(a == amElegido ? Color.BLACK : col == tin(0xFFD32F2F) ? col : tin(Color.BLACK)); c.drawText(t, x, y + 5 * d, q); c.restore();
    }

    private void amarres(Canvas c) {
        java.util.Map<Integer, Integer> van = new java.util.HashMap<>();
        for (Plan2.Amarre a : p.amarres) { if (a.cota() || a.tipo == Plan2.UNI || !p.viva(a)) continue; if (a.tipo == Plan2.GAP) { separacion(c, a); continue; } boolean ro = rojosAm.contains(a.id), el = a == amElegido;
            for (Plan2.Ref r : a.tipo == Plan2.MED ? new Plan2.Ref[]{a.r[2]} : a.r) { Plan2.Ent e = p.ents.get(r.e); if (e == null || e.oculta) continue; int n = van.merge(r.e, 1, Integer::sum) - 1; double[] w; float ax = 0, ay = 1; if (p.esLinea(r)) { double[] l = p.linea(r); w = new double[]{(l[0] + l[2]) / 2, (l[1] + l[3]) / 2}; double g = Plan2.largo(l); ax = (float) ((l[3] - l[1]) / g); ay = (float) ((l[2] - l[0]) / g); for (Plan2.Amarre z : p.amarres) if (z.tipo == Plan2.LAR && z.r[0].e == r.e && z.off < 0) { ax = -ax; ay = -ay; break; } if (g * esc < 26 * d && !ro && !el) continue; } else if (r.s < 0 && e.tipo == Plan2.BLO) w = new double[]{e.v[0], e.v[1]}; else { double[] k = p.curva(r); w = new double[]{k[0], k[1]}; }
                float x = px(w[0]) + ax * 15 * d + n * 21 * d * Math.abs(ay), y = py(w[1]) + ay * 15 * d + n * 21 * d * Math.abs(ax); RectF b = new RectF(x - 9 * d, y - 9 * d, x + 9 * d, y + 9 * d); q.setPathEffect(null); q.setStyle(Paint.Style.FILL); q.setColor(ro ? 0xFFFFCDD2 : el ? 0xFFFFB300 : a.apagado ? 0xFFE0E0E0 : 0xFFFFE082); c.drawRoundRect(b, 4 * d, 4 * d, q); lapiz(ro ? 0xFFD32F2F : Color.BLACK, (el ? 2 : 1) * d); c.drawRoundRect(b, 4 * d, 4 * d, q); simbolo(c, a.tipo, x, y, 6 * d, Color.BLACK, 1.5f * d); iconos.add(new Object[]{b, a}); } }
    }

    /** El letrerito amarillo de Separar: ahí no cabe una cota. */
    private void separacion(Canvas c, Plan2.Amarre a) {
        double[] u, w; if (p.esLinea(a.r[0]) && p.esLinea(a.r[1])) { double[] l = p.linea(a.r[0]), m = p.linea(a.r[1]); double n = Plan2.largo(l), ux = (l[2] - l[0]) / n, uy = (l[3] - l[1]) / n, t0 = (m[0] - l[0]) * ux + (m[1] - l[1]) * uy, t1 = (m[2] - l[0]) * ux + (m[3] - l[1]) * uy, t = (Math.max(0, Math.min(t0, t1)) + Math.min(n, Math.max(t0, t1))) / 2; u = w = new double[]{l[0] + t * ux, l[1] + t * uy}; }
        else { u = p.punto(a.r[0], 2); w = p.punto(a.r[1], 2); }
        double[] ce = p.esLinea(a.r[0]) && p.esLinea(a.r[1]) ? null : w; float x = px((u[0] + (ce == null ? u[0] : ce[0])) / 2), y = py((u[1] + (ce == null ? u[1] : ce[1])) / 2); boolean ro = rojosAm.contains(a.id), el = a == amElegido; String t = a.valor(); letra(Color.BLACK, 13, Paint.Align.CENTER); float an = q.measureText(t) / 2 + 6 * d; RectF b = new RectF(x - an, y - 11 * d, x + an, y + 11 * d);
        q.setColor(ro ? 0xFFFFCDD2 : el ? 0xFFFFB300 : 0xFFFFD633); c.drawRoundRect(b, 4 * d, 4 * d, q); lapiz(ro ? 0xFFD32F2F : Color.BLACK, (el ? 2 : 1.2f) * d); c.drawRoundRect(b, 4 * d, 4 * d, q); letra(Color.BLACK, 13, Paint.Align.CENTER); c.drawText(t, x, y + 4.7f * d, q); iconos.add(new Object[]{b, a});
    }

    /** El dibujito de cada amarre (hecho a mano: así se ve igual en cualquier celular). */
    void simbolo(Canvas c, int t, float x, float y, float r, int col, float w) {
        lapiz(col, w);
        switch (t) {
            case Plan2.PAR: c.drawLine(x - r * .35f, y - r, x - r * .35f, y + r, q); c.drawLine(x + r * .35f, y - r, x + r * .35f, y + r, q); break;
            case Plan2.PER: c.drawLine(x - r, y + r * .8f, x + r, y + r * .8f, q); c.drawLine(x, y - r, x, y + r * .8f, q); break;
            case Plan2.HOR: c.drawLine(x - r, y, x + r, y, q); break;
            case Plan2.VER: c.drawLine(x, y - r, x, y + r, q); break;
            case Plan2.COL: c.drawLine(x - r, y, x - r * .25f, y, q); c.drawLine(x + r * .25f, y, x + r, y, q); break;
            case Plan2.TAN: c.drawCircle(x, y + r * .25f, r * .65f, q); c.drawLine(x - r, y - r * .5f, x + r, y - r * .5f, q); break;
            case Plan2.CON: c.drawCircle(x, y, r * .95f, q); c.drawCircle(x, y, r * .4f, q); break;
            case Plan2.UNI: c.drawLine(x - r, y + r, x, y - r * .4f, q); c.drawLine(x, y - r * .4f, x + r, y + r, q); q.setStyle(Paint.Style.FILL); q.setColor(0xFF43A047); c.drawCircle(x, y - r * .4f, r * .38f, q); break;
            case Plan2.IGU: c.drawLine(x - r * .8f, y - r * .35f, x + r * .8f, y - r * .35f, q); c.drawLine(x - r * .8f, y + r * .35f, x + r * .8f, y + r * .35f, q); break;
            case Plan2.SIM: c.drawLine(x, y - r, x, y + r, q); c.drawLine(x - r * .9f, y + r * .6f, x - r * .3f, y - r * .6f, q); c.drawLine(x + r * .9f, y + r * .6f, x + r * .3f, y - r * .6f, q); break;
            case Plan2.SUA: c.drawArc(x - r, y - r * .5f, x, y + r * .5f, 180, 180, false, q); c.drawArc(x, y - r * .5f, x + r, y + r * .5f, 180, -180, false, q); break;
            case Plan2.MED: q.setStyle(Paint.Style.FILL); q.setTypeface(Typeface.DEFAULT_BOLD); q.setTextAlign(Paint.Align.CENTER); q.setTextSize(r * 2.5f); c.drawText("½", x, y + r * .9f, q); break;
            case Plan2.GAP: c.drawLine(x - r * .8f, y - r, x - r * .8f, y + r, q); c.drawLine(x + r * .8f, y - r, x + r * .8f, y + r, q); c.drawLine(x - r * .35f, y, x + r * .35f, y, q); break;
            default: c.drawLine(x, y - r, x, y + r * .2f, q); c.drawLine(x - r * .8f, y + r * .2f, x + r * .8f, y + r * .2f, q); for (int i = -1; i < 2; i++) c.drawLine(x + i * r * .55f, y + r * .2f, x + i * r * .55f - r * .3f, y + r * .8f, q);
        }
    }

    private void agarres(Canvas c, Plan2.Ent e) {
        if (e.tipo == Plan2.LIN) {
            for (int k = 0; k < 2; k++) { float x = px(e.v[2 * k]), y = py(e.v[2 * k + 1]); q.setPathEffect(null); q.setStyle(Paint.Style.FILL); q.setColor(0xFF1565C0); c.drawRect(x - 6 * d, y - 6 * d, x + 6 * d, y + 6 * d, q); }
            boolean ya = false; for (Plan2.Amarre a : p.amarres) if (a.tipo == Plan2.LAR && a.r[0].e == e.id) ya = true; double an = Math.toDegrees(Math.atan2(e.v[3] - e.v[1], e.v[2] - e.v[0])); if (an < 0) an += 360; String t = (ya ? "" : Plan2.num2(Plan2.largo(e.v)) + " ") + "∠" + Montaje.num(an) + "°"; double n = Plan2.largo(e.v); float x = px((e.v[0] + e.v[2]) / 2) - (float) ((e.v[3] - e.v[1]) / n) * 26 * d, y = py((e.v[1] + e.v[3]) / 2) - (float) ((e.v[2] - e.v[0]) / n) * 26 * d; cartel(c, t, x, y);
        } else if (e.tipo == Plan2.CIR || e.tipo == Plan2.ARC) { q.setStyle(Paint.Style.FILL); q.setColor(0xFF1565C0); q.setPathEffect(null); float x = px(e.v[0]), y = py(e.v[1]); c.drawRect(x - 6 * d, y - 6 * d, x + 6 * d, y + 6 * d, q); cartel(c, "Ø" + Plan2.num2(2 * e.v[2]), x, y - (float) (e.v[2] * esc) - 18 * d); }
    }
    private void cartel(Canvas c, String t, float x, float y) { letra(Color.BLACK, 14, Paint.Align.CENTER); float w = q.measureText(t) / 2 + 7 * d; x = Math.max(w + 2 * d, Math.min(getWidth() - w - 2 * d, x)); y = Math.max(14 * d, Math.min(getHeight() - 14 * d, y)); RectF r = new RectF(x - w, y - 12 * d, x + w, y + 12 * d); q.setColor(0xFFE3F2FD); c.drawRoundRect(r, 6 * d, 6 * d, q); lapiz(0xFF1565C0, 1.2f * d); c.drawRoundRect(r, 6 * d, 6 * d, q); letra(Color.BLACK, 14, Paint.Align.CENTER); c.drawText(t, x, y + 5 * d, q); }

    private void cuadrito(Canvas c, Plan2.Ref r, double x, double y, int n) {
        if (r != null) borde(c, r, 0xFFD32F2F, 3.4f * d, 0, 0); float a = px(x), b = py(y); q.setPathEffect(null); q.setStyle(Paint.Style.FILL); q.setColor(0x99FFE082); c.drawRect(a - 10 * d, b - 10 * d, a + 10 * d, b + 10 * d, q); lapiz(0xFFD32F2F, 2.4f * d); c.drawRect(a - 10 * d, b - 10 * d, a + 10 * d, b + 10 * d, q); q.setStyle(Paint.Style.FILL); q.setColor(0xFFD32F2F); c.drawCircle(a + 18 * d, b - 18 * d, 10 * d, q); letra(Color.WHITE, 13, Paint.Align.CENTER); c.drawText(String.valueOf(n), a + 18 * d, b - 13.5f * d, q);
    }

    private void previa(Canvas c) {
        for (double[] v : puntos) { q.setPathEffect(null); q.setStyle(Paint.Style.FILL); q.setColor(0xFF43A047); c.drawCircle(px(v[0]), py(v[1]), 5 * d, q); lapiz(Color.BLACK, d); c.drawCircle(px(v[0]), py(v[1]), 5 * d, q); }
        if (cursor && fantasma != null) { lapiz(tin(0xFF1565C0), 1.6f * d); for (Curva k : fantasma) curva(c, k, curX, curY); }
        if (!cursor || base == null) return; if (goma == Plan2.LIN) goma(c, base[0], base[1], curX, curY); else if (goma == Plan2.CIR) { lapiz(tin(0xFF1565C0), 1.6f * d); double r = Math.hypot(curX - base[0], curY - base[1]); c.drawCircle(px(base[0]), py(base[1]), (float) (r * esc), q); cartel(c, "Ø" + Plan2.num2(2 * r), px(curX), py(curY) - 44 * d); } else if (goma == 9) { lapiz(tin(0xFF1565C0), 1.6f * d); c.drawRect(Math.min(px(base[0]), px(curX)), Math.min(py(base[1]), py(curY)), Math.max(px(base[0]), px(curX)), Math.max(py(base[1]), py(curY)), q); cartel(c, Plan2.num2(Math.abs(curX - base[0])) + " × " + Plan2.num2(Math.abs(curY - base[1])), px(curX), py(curY) - 44 * d); }
    }
    private void goma(Canvas c, double x0, double y0, double x1, double y1) { lapiz(tin(0xFF1565C0), 1.8f * d); c.drawLine(px(x0), py(y0), px(x1), py(y1), q); double a = Math.toDegrees(Math.atan2(y1 - y0, x1 - x0)); if (a < 0) a += 360; cartel(c, Plan2.num2(Math.hypot(x1 - x0, y1 - y0)) + " ∠" + Montaje.num(a) + "°", px(x1), py(y1) - 44 * d); }

    private void cruz(Canvas c) {
        float x = px(curX), y = py(curY); lapiz(0xFF9E9E9E, d); q.setPathEffect(new DashPathEffect(new float[]{6 * d, 5 * d}, 0)); if (guiaX != null) { q.setColor(0xFF43A047); c.drawLine(px(guiaX[0]), py(guiaX[1]), x, y, q); } if (guiaY != null) { q.setColor(0xFF43A047); c.drawLine(px(guiaY[0]), py(guiaY[1]), x, y, q); }
        lapiz(tin(Color.BLACK), d); c.drawLine(x - 26 * d, y, x + 26 * d, y, q); c.drawLine(x, y - 26 * d, x, y + 26 * d, q);
        if (iman != null) { lapiz(0xFFFF6F00, 2.6f * d); c.drawRect(x - 9 * d, y - 9 * d, x + 9 * d, y + 9 * d, q); letra(os ? 0xFFFFB74D : 0xFFE65100, 14, Paint.Align.LEFT); c.drawText(iman.n, x + 14 * d, y - 13 * d, q); }
    }
}
