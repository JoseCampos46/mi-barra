package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * v8.8 · Línea de comandos + teclado propio grande (para el dedo).
 * v8.9: tecla ESC en el teclado (suelta el comando, como AutoCAD).
 * Tecla ALEX: verde titilando = Alex trabajando; otro toque la apaga. Tecla «<» para largo<ángulo.
 * El cursor se mueve con ◀ ▶ o tocando el número, para corregir sin borrar todo.
 */
final class NTeclado extends LinearLayout {

    interface Oyente {
        void enter(String t);
        void alex();
        void abc();
        void chip(String c);
        void esc();
    }

    Oyente oyente;
    final Linea linea;
    private final LinearLayout chips, teclas;
    private final HorizontalScrollView chipsScroll;
    private final TextView btnTeclado, btnAlexMini;
    private final ArrayList<TextView> alexTeclas = new ArrayList<>();
    private boolean alexOn, parpadeo;
    private final Handler h = new Handler(Looper.getMainLooper());
    final float dp;

    static final String[][] KEYS = {
            {"7", "8", "9", "/", "(", ")", "⌫"},
            {"4", "5", "6", "×", "÷", "◀", "▶"},
            {"1", "2", "3", "−", "+", "<", ","},
            {"ALEX", "0", ".", "ESC", "ABC", "ENTER"}};

    NTeclado(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setPadding((int) (6 * dp), (int) (4 * dp), (int) (6 * dp), (int) (2 * dp));

        LinearLayout fila = new LinearLayout(c);
        fila.setOrientation(HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        linea = new Linea(c);
        fila.addView(linea, new LayoutParams(0, (int) (44 * dp), 1));
        btnAlexMini = boton("ALEX", 0xFF2E7D32, 12);
        btnAlexMini.setOnClickListener(v -> { if (oyente != null) oyente.alex(); });
        alexTeclas.add(btnAlexMini);
        LayoutParams lp = new LayoutParams((int) (58 * dp), (int) (40 * dp));
        lp.leftMargin = (int) (5 * dp);
        fila.addView(btnAlexMini, lp);
        btnTeclado = boton("⌨", 0xFF1565C0, 18);
        btnTeclado.setOnClickListener(v -> mostrarTeclas(!tecladoVisible()));
        LayoutParams lp2 = new LayoutParams((int) (48 * dp), (int) (40 * dp));
        lp2.leftMargin = (int) (5 * dp);
        fila.addView(btnTeclado, lp2);
        addView(fila);

        chipsScroll = new HorizontalScrollView(c);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(c);
        chips.setOrientation(HORIZONTAL);
        chipsScroll.addView(chips);
        LayoutParams lc = new LayoutParams(LayoutParams.MATCH_PARENT, (int) (40 * dp));
        lc.topMargin = (int) (4 * dp);
        addView(chipsScroll, lc);
        chipsScroll.setVisibility(GONE);

        teclas = new LinearLayout(c);
        teclas.setOrientation(VERTICAL);
        for (String[] r : KEYS) {
            LinearLayout fr = new LinearLayout(c);
            fr.setOrientation(HORIZONTAL);
            for (String k : r) {
                int col = 0xFFE6EAF0, fg = 0xFF141414;
                switch (k) {
                    case "ENTER": col = 0xFF2E9E43; fg = 0xFFFFFFFF; break;
                    case "⌫": col = 0xFFC62828; fg = 0xFFFFFFFF; break;
                    case "ABC": col = 0xFF1565C0; fg = 0xFFFFFFFF; break;
                    case "ALEX": col = 0xFF2E7D32; fg = 0xFFFFFFFF; break;
                    case "<": col = 0xFFFF9800; break;
                    case "ESC": col = 0xFF7A503C; fg = 0xFFFFFFFF; break;
                }
                TextView t = boton(k, col, k.length() > 2 ? 14 : 22);
                t.setTextColor(fg);
                final String key = k;
                t.setOnClickListener(v -> tecla(key));
                if (k.equals("ALEX")) alexTeclas.add(t);
                LayoutParams p = new LayoutParams(0, (int) (50 * dp), k.equals("ENTER") ? 2.4f : 1);
                p.setMargins((int) (3 * dp), (int) (3 * dp), (int) (3 * dp), (int) (3 * dp));
                fr.addView(t, p);
            }
            teclas.addView(fr);
        }
        addView(teclas);
        mostrarTeclas(false);
    }

    private TextView boton(String t, int col, int sp) {
        TextView b = new TextView(getContext());
        b.setText(t);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(sp);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFFFFFFFF);
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(9 * dp);
        b.setBackground(g);
        return b;
    }

    void mostrarTeclas(boolean si) {
        teclas.setVisibility(si ? VISIBLE : GONE);
        btnAlexMini.setVisibility(si ? GONE : VISIBLE);
    }

    boolean tecladoVisible() { return teclas.getVisibility() == VISIBLE; }

    void chips(String... cs) {
        chips.removeAllViews();
        if (cs == null || cs.length == 0) { chipsScroll.setVisibility(GONE); return; }
        chipsScroll.setVisibility(VISIBLE);
        for (String c : cs) {
            int col = c.equals("PASANTE") ? 0xFFFF9800 : c.equals("LIBRE") ? 0xFF455A64 : 0xFF1565C0;
            TextView b = boton(c, col, 14);
            b.setPadding((int) (14 * dp), 0, (int) (14 * dp), 0);
            final String k = c;
            b.setOnClickListener(v -> { if (oyente != null) oyente.chip(k); });
            LayoutParams p = new LayoutParams(LayoutParams.WRAP_CONTENT, (int) (36 * dp));
            p.rightMargin = (int) (6 * dp);
            chips.addView(b, p);
        }
    }

    private void tecla(String k) {
        switch (k) {
            case "ENTER": { String t = linea.buf.toString(); linea.limpiar(); if (oyente != null) oyente.enter(t); return; }
            case "ALEX": if (oyente != null) oyente.alex(); return;
            case "ABC": if (oyente != null) oyente.abc(); return;
            case "ESC": linea.limpiar(); if (oyente != null) oyente.esc(); return;
            case "⌫": linea.borrar(); return;
            case "◀": linea.mover(-1); return;
            case "▶": linea.mover(1); return;
            default: linea.poner(k);
        }
    }

    // ---------------- Alex titilando ----------------

    void alex(boolean on) {
        alexOn = on;
        h.removeCallbacksAndMessages(null);
        if (on) titilar(); else pintarAlex(false);
    }

    private void titilar() {
        if (!alexOn) return;
        parpadeo = !parpadeo;
        pintarAlex(true);
        h.postDelayed(this::titilar, 550);
    }

    private void pintarAlex(boolean on) {
        for (TextView t : alexTeclas) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(9 * dp);
            if (on) {
                g.setColor(parpadeo ? 0xFF2EDC5A : 0xFF1B8E3A);
                g.setStroke((int) (3 * dp), 0xFFB9FFC9);
            } else g.setColor(0xFF2E7D32);
            t.setBackground(g);
        }
    }

    // ---------------- la línea de comandos ----------------

    final class Linea extends View {
        String aviso = "Comando: escoja un botón";
        final StringBuilder buf = new StringBuilder();
        int cur;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Linea(Context c) {
            super(c);
            p.setTypeface(Typeface.MONOSPACE);
            setBackground(fondo());
        }

        private GradientDrawable fondo() {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFF080C12);
            g.setStroke((int) dp, 0xFF32405A);
            g.setCornerRadius(6 * dp);
            return g;
        }

        void ponerAviso(String a) { aviso = a; invalidate(); }
        void limpiar() { buf.setLength(0); cur = 0; invalidate(); }
        void ponerTexto(String t) { buf.setLength(0); buf.append(t); cur = buf.length(); invalidate(); }
        void poner(String k) { buf.insert(cur, k); cur += k.length(); invalidate(); }
        void borrar() { if (cur > 0) { buf.deleteCharAt(cur - 1); cur--; invalidate(); } }
        void mover(int d) { cur = Math.max(0, Math.min(buf.length(), cur + d)); invalidate(); }

        private float x0() { p.setTextSize(15 * dp); return 8 * dp + p.measureText("» "); }

        @Override
        protected void onDraw(Canvas c) {
            p.setTextSize(11.5f * dp);
            p.setColor(0xFFC8D2E1);
            String a = aviso;
            float max = getWidth() - 12 * dp;
            while (a.length() > 4 && p.measureText(a) > max) a = a.substring(0, a.length() - 2);
            if (!a.equals(aviso)) a = a + "…";
            c.drawText(a, 8 * dp, 15 * dp, p);
            p.setTextSize(15 * dp);
            p.setColor(0xFFFFC83C);
            c.drawText("» " + buf, 8 * dp, 36 * dp, p);
            float cx = x0() + p.measureText(buf.substring(0, cur));
            p.setColor(0xFFFFC83C);
            c.drawRect(cx, 23 * dp, cx + 2 * dp, 39 * dp, p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                p.setTextSize(15 * dp);
                float x = e.getX() - x0();
                int best = buf.length();
                for (int i = 0; i <= buf.length(); i++) {
                    if (p.measureText(buf.substring(0, i)) >= x) {
                        best = i > 0 && x - p.measureText(buf.substring(0, i - 1)) < p.measureText(buf.substring(0, i)) - x ? i - 1 : i;
                        break;
                    }
                }
                cur = Math.max(0, Math.min(buf.length(), best));
                invalidate();
                if (!tecladoVisible()) mostrarTeclas(true);
            }
            return true;
        }
    }
}
