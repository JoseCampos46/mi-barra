package co.jose.chpwindows;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * v1.1 — Lo que flota encima de todas las apps (también encima de ChpWork):
 *  · el puntico ⋮ (arriba a la derecha) con su menú
 *  · «Mouse en pantalla»: la misma pantalla hace de touchpad, con flecha
 *  · mini teclado de números (con / y " para pulgadas) y mini teclado de letras, flotantes o fijos
 * Todo vive dentro del permiso de la flecha (CursorService); quieto no gasta batería.
 */
class Flotantes {

    final CursorService s;
    final WindowManager wm;
    final float d;
    final SharedPreferences pref;

    View puntico, menu, pad, tecNum, tecLet;
    WindowManager.LayoutParams lpPuntico, lpPad, lpNum, lpLet;
    boolean mayusculas = true;

    Flotantes(CursorService s) {
        this.s = s;
        wm = s.wm;
        d = s.getResources().getDisplayMetrics().density;
        pref = CursorService.prefs(s);
    }

    int dp(float v) { return Math.round(v * d); }

    WindowManager.LayoutParams lp(int w, int h, boolean tocable) {
        int f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | (tocable ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, f, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        return p;
    }

    void poner(View v, WindowManager.LayoutParams p) { try { wm.addView(v, p); } catch (Exception ignored) { } }
    void quitar(View v) { if (v != null) try { wm.removeView(v); } catch (Exception ignored) { } }
    void actualizar(View v, WindowManager.LayoutParams p) { if (v != null) try { wm.updateViewLayout(v, p); } catch (Exception ignored) { } }

    static GradientDrawable fondo(int color, float radio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radio);
        return g;
    }

    /** Lo de encima queda encima: flecha, teclados y puntico se vuelven a poner arriba del pad. */
    void subirAlFrente() {
        if (s.flecha != null) { s.quitarFlecha(); s.ponerFlecha(); }
        if (tecNum != null) { quitar(tecNum); poner(tecNum, lpNum); }
        if (tecLet != null) { quitar(tecLet); poner(tecLet, lpLet); }
        if (puntico != null) { quitar(puntico); poner(puntico, lpPuntico); }
    }

    // ------------------------------------------------------------ el puntico ⋮

    void ponerPuntico() {
        if (puntico != null || !pref.getBoolean("puntico", true)) return;
        TextView t = new TextView(s);
        t.setText("⋮");
        t.setTextColor(Color.WHITE);
        t.setTextSize(22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setBackground(fondo(0xCC0C447C, dp(20)));
        int tam = dp(40);
        lpPuntico = lp(tam, tam, true);
        Rect r = s.pantalla();
        lpPuntico.x = pref.getInt("punticoX", r.width() - tam - dp(6));
        lpPuntico.y = pref.getInt("punticoY", dp(70));
        final float[] ini = new float[4];
        final boolean[] movio = {false};
        t.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ini[0] = e.getRawX(); ini[1] = e.getRawY(); ini[2] = lpPuntico.x; ini[3] = lpPuntico.y; movio[0] = false; return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - ini[0], dy = e.getRawY() - ini[1];
                    if (Math.abs(dx) + Math.abs(dy) > dp(8)) movio[0] = true;
                    if (movio[0]) { lpPuntico.x = (int) (ini[2] + dx); lpPuntico.y = (int) (ini[3] + dy); actualizar(puntico, lpPuntico); }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (movio[0]) pref.edit().putInt("punticoX", lpPuntico.x).putInt("punticoY", lpPuntico.y).apply();
                    else alternarMenu();
                    return true;
            }
            return true;
        });
        puntico = t;
        poner(puntico, lpPuntico);
    }

    void quitarPuntico() { cerrarMenu(); quitar(puntico); puntico = null; }

    // ------------------------------------------------------------ el menú

    void alternarMenu() { if (menu != null) cerrarMenu(); else abrirMenu(); }

    void cerrarMenu() { quitar(menu); menu = null; }

    void abrirMenu() {
        cerrarMenu();
        LinearLayout m = new LinearLayout(s);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setPadding(dp(4), dp(4), dp(4), dp(4));
        m.setBackground(fondo(0xF0042C53, dp(12)));
        opcion(m, pad != null ? "🖱️  Quitar mouse en pantalla" : "🖱️  Mouse en pantalla", () -> { if (pad != null) quitarPad(); else ponerPad(); });
        opcion(m, tecNum != null ? "🔢  Quitar teclado números" : "🔢  Teclado números", () -> { if (tecNum != null) cerrarTeclado(true); else abrirTeclado(true); });
        opcion(m, tecLet != null ? "🔤  Quitar teclado letras" : "🔤  Teclado letras", () -> { if (tecLet != null) cerrarTeclado(false); else abrirTeclado(false); });
        opcion(m, "🪟  Abrir ChpWindows", () -> {
            Intent i = new Intent(s, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { s.startActivity(i); } catch (Exception ignored) { }
        });
        opcion(m, "✕  Cerrar este menú", () -> { });
        WindowManager.LayoutParams p = lp(dp(250), WindowManager.LayoutParams.WRAP_CONTENT, true);
        p.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        Rect r = s.pantalla();
        int bx = lpPuntico != null ? lpPuntico.x : r.width() - dp(46), by = lpPuntico != null ? lpPuntico.y : dp(4);
        p.x = Math.max(dp(4), Math.min(r.width() - dp(254), bx - dp(210)));
        p.y = by + dp(44);
        if (p.y > r.height() - dp(280)) p.y = Math.max(dp(4), by - dp(270));
        m.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) cerrarMenu(); return false; });
        menu = m;
        poner(menu, p);
    }

    void opcion(LinearLayout m, String texto, Runnable r) {
        TextView t = new TextView(s);
        t.setText(texto);
        t.setTextColor(0xFFE6F1FB);
        t.setTextSize(16);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        t.setOnClickListener(v -> { cerrarMenu(); s.vibrar(); r.run(); });
        m.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    // ------------------------------------------------------------ mouse en pantalla

    /** La pantalla entera es el touchpad. Para tocar de verdad, el pad se hace a un lado un momentico. */
    class Pad extends View {
        final Paint letra = new Paint(Paint.ANTI_ALIAS_FLAG), caja = new Paint(Paint.ANTI_ALIAS_FLAG);
        float ux, uy, movido, acS;
        long inicio;
        int maxDedos;
        boolean arrastre;
        final Runnable largo = () -> {
            if (movido < dp(8) && maxDedos == 1) { arrastre = true; s.orden("D"); s.vibrar(); }
        };

        Pad(Context c) {
            super(c);
            letra.setColor(Color.WHITE);
            letra.setTextSize(13 * d);
            caja.setColor(0xCC042C53);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(0x10000000);
            String t = "🖱️ Mouse en pantalla · para salir: ⋮";
            float w = letra.measureText(t);
            float x = (getWidth() - w) / 2f, y = getHeight() - dp(16);
            c.drawRoundRect(x - dp(10), y - dp(20), x + w + dp(10), y + dp(8), dp(10), dp(10), caja);
            c.drawText(t, x, y, letra);
        }

        float promY(MotionEvent e) { float t = 0; for (int i = 0; i < e.getPointerCount(); i++) t += e.getY(i); return t / e.getPointerCount(); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ux = e.getX(); uy = e.getY(); movido = 0; acS = 0; maxDedos = 1; arrastre = false;
                    inicio = System.currentTimeMillis();
                    removeCallbacks(largo); postDelayed(largo, 450);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    maxDedos = Math.max(maxDedos, e.getPointerCount());
                    removeCallbacks(largo);
                    uy = promY(e);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (e.getPointerCount() == 1) {
                        float dx = e.getX() - ux, dy = e.getY() - uy;
                        ux = e.getX(); uy = e.getY();
                        movido += Math.abs(dx) + Math.abs(dy);
                        float rapidez = (float) Math.hypot(dx, dy) / d;
                        float f = 1.2f * (1 + Math.min(rapidez, 40) / 14f);   // más rápido = llega más lejos
                        s.mover(dx * f, dy * f);
                    } else {
                        float y = promY(e);
                        movido += Math.abs(y - uy);
                        acS += y - uy; uy = y;
                        if (Math.abs(acS) > dp(14)) { s.orden("S " + (acS / 4f)); acS = 0; movido = dp(20); }
                    }
                    break;
                case MotionEvent.ACTION_POINTER_UP: {
                    int queda = e.getActionIndex() == 0 ? 1 : 0;   // el dedo que sigue puesto
                    ux = e.getX(queda); uy = e.getY(queda);
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(largo);
                    boolean corto = System.currentTimeMillis() - inicio < 260 && movido < dp(10);
                    if (arrastre) { arrastre = false; s.orden("U"); }
                    else if (corto && maxDedos >= 2) { s.orden("R"); s.vibrar(); }
                    else if (corto) s.orden("C");
                    maxDedos = 0;
                    break;
            }
            return true;
        }
    }

    void ponerPad() {
        if (pad != null) return;
        pad = new Pad(s);
        lpPad = lp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, true);
        lpPad.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        poner(pad, lpPad);
        if (s.flecha == null) {
            Rect r = s.pantalla();
            s.x = r.width() / 2f; s.y = r.height() / 2f;
            s.ponerFlecha();
        }
        subirAlFrente();
    }

    void quitarPad() {
        quitar(pad); pad = null;
        if (s.salida == null) s.quitarFlecha();   // si nadie la maneja desde otro celular, la flecha se va
    }

    /** Mientras se hace un toque de verdad, el pad deja pasar el dedo (si no, se tocaría a sí mismo). */
    void dejarPasar(boolean si) {
        if (pad == null || lpPad == null) return;
        if (si) lpPad.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else lpPad.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        actualizar(pad, lpPad);
    }

    // ------------------------------------------------------------ mini teclados

    static final String[][] NUMEROS = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"+", "−", "×", "÷", "/", ".", "\"", "␣", "⌫", "⏎"}};
    static final String[][] LETRAS = {
            {"A", "B", "C", "D", "E", "F", "G", "H", "I", "J"},
            {"K", "L", "M", "N", "Ñ", "O", "P", "Q", "R", "S"},
            {"T", "U", "V", "W", "X", "Y", "Z", "␣", "⌫", "⏎"}};

    int colorTecla(String k) {
        switch (k) {
            case "+": case "−": case "×": case "÷": case "/": return 0xFF854F0B;
            case "\"": return 0xFF3C3489;
            case "⌫": return 0xFF791F1F;
            case "⏎": return 0xFF3B6D11;
            default: return 0xFF444444;
        }
    }

    void abrirTeclado(boolean numeros) {
        cerrarTeclado(numeros);
        final String nombre = numeros ? "num" : "let";
        Rect r = s.pantalla();
        int ancho = Math.min(r.width() - dp(12), dp(440));
        LinearLayout t = new LinearLayout(s);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(5), dp(3), dp(5), dp(5));
        t.setBackground(fondo(0xF22C2C2C, dp(12)));

        // cabeza: ✥ para arrastrar, 🔒 fijar, ✕ cerrar
        LinearLayout cab = new LinearLayout(s);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        TextView mover = texto("✥ " + (numeros ? "Números" : "Letras"), 12);
        cab.addView(mover, new LinearLayout.LayoutParams(0, dp(26), 1f));
        if (!numeros) {
            TextView abc = texto(mayusculas ? "ABC" : "abc", 12);
            abc.setPadding(dp(10), 0, dp(10), 0);
            abc.setOnClickListener(v -> { mayusculas = !mayusculas; abrirTeclado(false); });
            cab.addView(abc, new LinearLayout.LayoutParams(-2, dp(26)));
        }
        final boolean[] fijo = {pref.getBoolean("fijo_" + nombre, false)};
        TextView candado = texto(fijo[0] ? "🔒" : "🔓", 14);
        candado.setPadding(dp(10), 0, dp(10), 0);
        candado.setOnClickListener(v -> {
            fijo[0] = !fijo[0];
            pref.edit().putBoolean("fijo_" + nombre, fijo[0]).apply();
            candado.setText(fijo[0] ? "🔒" : "🔓");
            s.vibrar();
        });
        cab.addView(candado, new LinearLayout.LayoutParams(-2, dp(26)));
        TextView x = texto("✕", 15);
        x.setPadding(dp(12), 0, dp(6), 0);
        x.setOnClickListener(v -> cerrarTeclado(numeros));
        cab.addView(x, new LinearLayout.LayoutParams(-2, dp(26)));
        t.addView(cab);

        for (String[] fila : numeros ? NUMEROS : LETRAS) {
            LinearLayout f = new LinearLayout(s);
            for (String k0 : fila) {
                final String k = (!numeros && !mayusculas && k0.length() == 1 && Character.isLetter(k0.charAt(0))) ? k0.toLowerCase() : k0;
                TextView b = texto(k, k.length() > 1 ? 13 : 16);
                b.setBackground(fondo(colorTecla(k), dp(6)));
                b.setOnTouchListener((v, e) -> {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { v.setAlpha(.55f); pulsar(k); }
                    else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) v.setAlpha(1f);
                    return true;
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(34), 1f);
                p.setMargins(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f));
                f.addView(b, p);
            }
            t.addView(f);
        }

        WindowManager.LayoutParams p = lp(ancho, WindowManager.LayoutParams.WRAP_CONTENT, true);
        int altoAprox = dp(26 + 8) + dp(37) * (numeros ? 2 : 3);
        p.x = pref.getInt("x_" + nombre, (r.width() - ancho) / 2);
        p.y = pref.getInt("y_" + nombre, r.height() - altoAprox - dp(numeros ? 60 : 60 + 90));
        p.x = Math.max(0, Math.min(r.width() - dp(60), p.x));
        p.y = Math.max(0, Math.min(r.height() - dp(40), p.y));
        final float[] ini = new float[4];
        mover.setOnTouchListener((v, e) -> {
            if (fijo[0]) return true;
            WindowManager.LayoutParams q = numeros ? lpNum : lpLet;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: ini[0] = e.getRawX(); ini[1] = e.getRawY(); ini[2] = q.x; ini[3] = q.y; break;
                case MotionEvent.ACTION_MOVE:
                    q.x = (int) (ini[2] + e.getRawX() - ini[0]); q.y = (int) (ini[3] + e.getRawY() - ini[1]);
                    actualizar(numeros ? tecNum : tecLet, q);
                    break;
                case MotionEvent.ACTION_UP: pref.edit().putInt("x_" + nombre, q.x).putInt("y_" + nombre, q.y).apply(); break;
            }
            return true;
        });
        if (numeros) { tecNum = t; lpNum = p; } else { tecLet = t; lpLet = p; }
        poner(t, p);
        if (puntico != null) { quitar(puntico); poner(puntico, lpPuntico); }
    }

    void cerrarTeclado(boolean numeros) {
        if (numeros) { quitar(tecNum); tecNum = null; } else { quitar(tecLet); tecLet = null; }
    }

    TextView texto(String t, float tam) {
        TextView v = new TextView(s);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setTextSize(tam);
        v.setGravity(Gravity.CENTER);
        v.setIncludeFontPadding(false);
        return v;
    }

    void pulsar(String k) {
        s.vibrar();
        switch (k) {
            case "⌫": s.borrar(); break;
            case "⏎": s.tecla("enter"); break;
            case "␣": s.insertar(" "); break;
            case "−": s.insertar("-"); break;
            case "×": s.insertar("*"); break;
            case "÷": s.insertar("/"); break;
            default: s.insertar(k);
        }
    }

    void quitarTodo() {
        cerrarMenu();
        quitar(pad); pad = null;
        cerrarTeclado(true); cerrarTeclado(false);
        quitar(puntico); puntico = null;
    }
}
