package co.jose.mibarra;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Versión 63: ventanitas flotantes del botón flotante de ChpBotón.
 *  · Grabadora flotante: conteo arriba, Grabar · Pausa · Detener.
 *  · Calcu flotante: calculadora pequeña (la misma cuenta de la calculadora básica).
 *  · Word flotante: mini cuaderno; las hojas quedan en el Cuaderno de ChpBotón.
 * Cada una con su piñoncito ⚙ (opacidad, lugar donde queda, Soltar / Amarrar) y su X.
 * El mismo panel ⚙ lo usa el contador de arriba a la derecha.
 * Cuando están cerradas no hacen nada (no gastan batería).
 */
final class Flotantes {

    /** Lo que se puede ajustar desde el piñoncito. */
    interface Ajustable {
        void alfa(int pct);
        void lugar(int idx);
        void soltar(boolean suelto);
    }

    static final String[] LUGARES = {"Arriba\nizq.", "Arriba\ncentro", "Arriba\nder.", "Centro\nizq.", "Centro", "Centro\nder.", "Abajo\nizq.", "Abajo\ncentro", "Abajo\nder."};

    private final Context c;
    private final WindowManager wm;
    private final SharedPreferences prefs;
    private final Handler h;
    /** Al cerrar la grabadora flotante, BarraService vuelve a pintar el contador de arriba. */
    private final Runnable alCerrarGrabadora;

    private Ventana grab, calcu, word, excel;
    private View panelAjustes;

    Flotantes(Context c, WindowManager wm, SharedPreferences prefs, Handler h, Runnable alCerrarGrabadora) {
        this.c = c;
        this.wm = wm;
        this.prefs = prefs;
        this.h = h;
        this.alCerrarGrabadora = alCerrarGrabadora;
    }

    private int dp(float v) { return Util.dp(c, v); }

    private void aviso(String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    boolean grabadoraAbierta() { return botonGrab != null; }

    void cerrarTodo() {
        if (botonGrab != null) cerrarBotonGrab();
        if (calcu != null) calcu.cerrar();
        if (word != null) { guardarWord(false); word.cerrar(); }
        if (excel != null) excel.cerrar();
        quitar(panelAjustes); panelAjustes = null;
    }

    private void quitar(View v) {
        if (v != null && v.isAttachedToWindow()) { try { wm.removeView(v); } catch (Exception ignored) {} }
    }

    // =====================================================================================
    //  Ventana flotante genérica: barra de arriba (título, ⚙, X) y el contenido debajo
    // =====================================================================================

    private final class Ventana {
        final String clave;
        final boolean escribe;
        final TextView titulo;
        final LinearLayout cuerpo;
        final WindowManager.LayoutParams lp;
        final Raiz raiz;
        Runnable alCerrar;

        Ventana(String clave, String tit, int anchoPx, boolean escribe, int lugarInicial, int colorFondo, int colorTitulo) {
            this.clave = clave;
            this.escribe = escribe;
            raiz = new Raiz(c);
            raiz.v = this;
            raiz.setOrientation(LinearLayout.VERTICAL);
            raiz.setPadding(dp(8), dp(4), dp(8), dp(8));
            GradientDrawable g = new GradientDrawable();
            g.setColor(colorFondo);
            g.setCornerRadius(dp(16));
            g.setStroke(dp(2), colorTitulo == Color.WHITE ? Color.WHITE : colorTitulo);
            raiz.setBackground(g);

            LinearLayout barra = new LinearLayout(c);
            barra.setGravity(Gravity.CENTER_VERTICAL);
            titulo = new TextView(c);
            titulo.setText(tit);
            titulo.setTextColor(colorTitulo);
            titulo.setTextSize(15);
            titulo.setTypeface(Typeface.DEFAULT_BOLD);
            titulo.setSingleLine(true);
            barra.addView(titulo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // v80: botón amarillo «–» para minimizar (queda un cuadrito; al tocarlo vuelve igual)
            if (escribe) {
                botonMin = redondo("–", 0xFFFFA000);
                botonMin.setOnClickListener(x -> minimizar(!minimizada));
                barra.addView(botonMin, cuadro(dp(34), dp(4)));
            }
            TextView gear = redondo("⚙", 0xFF546E7A);
            this.gear = gear;
            gear.setOnClickListener(x -> ajustes(clave, tit, ajustableDe(this), false));
            barra.addView(gear, cuadro(dp(34), dp(4)));
            TextView xx = redondo("X", 0xFFC62828);
            xx.setOnClickListener(x -> cerrar());
            barra.addView(xx, cuadro(dp(34), 0));
            raiz.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
            arrastre(barra);

            cuerpo = new LinearLayout(c);
            cuerpo.setOrientation(LinearLayout.VERTICAL);
            raiz.addView(cuerpo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            if (!escribe) flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            lp = new WindowManager.LayoutParams(anchoPx, ViewGroup.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.alpha = prefs.getInt(clave + "Alfa", 100) / 100f;
            // v79: las que escriben usan su propio teclado; el del celular nunca sale
            lp.softInputMode = escribe ? WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN : WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
            lp.x = prefs.getInt(clave + "X", -1);
            lp.y = prefs.getInt(clave + "Y", -1);
            boolean sinSitio = lp.x < 0 || lp.y < 0;
            if (sinSitio) { lp.x = dp(8); lp.y = dp(40); }
            try { wm.addView(raiz, lp); } catch (Exception e) { aviso("No se pudo abrir la ventanita"); return; }
            if (sinSitio) {
                prefs.edit().putInt(clave + "Lugar", lugarInicial).apply();
                raiz.post(() -> ponerLugar(lugarInicial));
            }
        }

        boolean abierta() { return raiz.isAttachedToWindow(); }

        void cerrar() {
            quitar(raiz);
            if (alCerrar != null) { Runnable r = alCerrar; alCerrar = null; r.run(); }
        }

        void actualizar() { try { wm.updateViewLayout(raiz, lp); } catch (Exception ignored) {} }

        void ponerLugar(int idx) {
            int[] xy = xyLugar(idx, raiz.getWidth(), raiz.getHeight(), false);
            lp.x = xy[0]; lp.y = xy[1];
            actualizar();
            prefs.edit().putInt(clave + "X", lp.x).putInt(clave + "Y", lp.y).putInt(clave + "Lugar", idx).apply();
        }

        /** Las que escriben (Calcu y Word) toman el teclado solo mientras se tocan; al tocar afuera lo sueltan. */
        void enfocar(boolean si) {
            if (!escribe) return;
            boolean ya = (lp.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0;
            if (ya == si) return;
            if (si) lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            else lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            actualizar();
        }

        /** v79: la barra de arriba siempre se arrastra con el dedo (arriba, centro, abajo, donde quiera). */
        TextView botonMin, gear;
        boolean minimizada;
        int anchoNormal;

        /** v80: minimizar = solo queda la barrita con el nombre; tocarla (o ▢) la abre igual, con todo lo que tenía. */
        void minimizar(boolean si) {
            minimizada = si;
            if (si) { anchoNormal = lp.width; enfocar(false); }
            cuerpo.setVisibility(si ? View.GONE : View.VISIBLE);
            if (gear != null) gear.setVisibility(si ? View.GONE : View.VISIBLE);
            if (botonMin != null) botonMin.setText(si ? "▢" : "–");
            lp.width = si ? dp(230) : (anchoNormal > 0 ? anchoNormal : lp.width);
            actualizar();
        }

        private void arrastre(View barra) {
            final float[] ini = new float[4];
            titulo.setText("✥  " + titulo.getText());
            barra.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        ini[0] = e.getRawX(); ini[1] = e.getRawY(); ini[2] = lp.x; ini[3] = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = (int) Math.max(0, ini[2] + e.getRawX() - ini[0]);
                        lp.y = (int) Math.max(0, ini[3] + e.getRawY() - ini[1]);
                        actualizar();
                        return true;
                    case MotionEvent.ACTION_UP:
                        // v80: minimizada, un toque (sin arrastrar) la vuelve a abrir
                        if (minimizada && Math.abs(e.getRawX() - ini[0]) + Math.abs(e.getRawY() - ini[1]) < dp(10)) { minimizar(false); return true; }
                        prefs.edit().putInt(clave + "X", lp.x).putInt(clave + "Y", lp.y).apply();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        prefs.edit().putInt(clave + "X", lp.x).putInt(clave + "Y", lp.y).apply();
                        return true;
                }
                return false;
            });
        }
    }

    /** La raíz de cada ventana: se entera de los toques de afuera (para soltar el teclado) y de adentro. */
    private static final class Raiz extends LinearLayout {
        Ventana v;
        Raiz(Context c) { super(c); }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (v != null) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) { v.enfocar(false); return true; }
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.enfocar(true);
            }
            return super.dispatchTouchEvent(e);
        }
    }

    private Ajustable ajustableDe(Ventana v) {
        return new Ajustable() {
            @Override public void alfa(int pct) { v.lp.alpha = pct / 100f; v.actualizar(); }
            @Override public void lugar(int idx) { v.ponerLugar(idx); }
            @Override public void soltar(boolean suelto) { }
        };
    }

    /** Dónde queda cada uno de los 9 lugares. desdeDerecha = la ventana se mide desde el borde derecho (el contador). */
    int[] xyLugar(int idx, int w, int alto, boolean desdeDerecha) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int W = dm.widthPixels, H = dm.heightPixels, m = dp(6);
        if (w <= 0) w = dp(200);
        if (alto <= 0) alto = dp(80);
        int col = idx % 3, fil = idx / 3;
        int x = col == 0 ? m : col == 1 ? (W - w) / 2 : W - w - m;
        if (desdeDerecha) x = W - w - x;
        int y = fil == 0 ? dp(30) : fil == 1 ? (H - alto) / 2 : H - alto - dp(70);
        return new int[]{Math.max(0, x), Math.max(0, y)};
    }

    // =====================================================================================
    //  Panel del piñoncito ⚙: opacidad, lugar, Soltar / Amarrar
    // =====================================================================================

    void ajustes(String clave, String titulo, Ajustable a, boolean esContador) {
        quitar(panelAjustes);
        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF15193A);
        g.setCornerRadius(dp(16));
        g.setStroke(dp(2), Color.WHITE);
        p.setBackground(g);

        LinearLayout arriba = new LinearLayout(c);
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = texto("⚙ " + titulo.replace("\n", " "), 18, 0xFFFFD54A);
        arriba.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = redondo("X", 0xFFC62828);
        x.setOnClickListener(v -> { quitar(panelAjustes); panelAjustes = null; });
        arriba.addView(x, cuadro(dp(38), 0));
        p.addView(arriba);

        // ---- Opacidad ----
        int alfa = prefs.getInt(clave + "Alfa", 100);
        TextView lo = texto("Opacidad: " + alfa + " %", 16, Color.WHITE);
        lo.setPadding(0, dp(10), 0, dp(4));
        p.addView(lo);
        SeekBar sb = new SeekBar(c);
        sb.setMax(80);                       // de 20 % a 100 %
        sb.setProgress(Math.max(0, alfa - 20));
        p.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        LinearLayout pasos = new LinearLayout(c);
        TextView[] bp = new TextView[4];
        int[] valores = {25, 50, 75, 100};
        Runnable[] pintarPasos = new Runnable[1];
        pintarPasos[0] = () -> {
            int a0 = prefs.getInt(clave + "Alfa", 100);
            for (int i = 0; i < 4; i++) pintar(bp[i], Math.abs(a0 - valores[i]) <= 3 ? 0xFF2E7D32 : 0xFF37474F);
        };
        for (int i = 0; i < 4; i++) {
            final int val = valores[i];
            bp[i] = boton(val + " %", 0xFF37474F);
            bp[i].setOnClickListener(v -> sb.setProgress(val - 20));
            pasos.addView(bp[i], peso(dp(3)));
        }
        p.addView(pasos);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int pr, boolean u) {
                int v = pr + 20;
                prefs.edit().putInt(clave + "Alfa", v).apply();
                lo.setText("Opacidad: " + v + " %");
                a.alfa(v);
                pintarPasos[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        pintarPasos[0].run();

        // ---- Lugar (v79: solo para el contador; las ventanitas se arrastran desde arriba) ----
        if (esContador) {
        TextView ll = texto("Lugar donde queda", 16, Color.WHITE);
        ll.setPadding(0, dp(14), 0, dp(4));
        p.addView(ll);
        TextView[] bl = new TextView[9];
        Runnable[] pintarLugares = new Runnable[1];
        TextView[] bs = new TextView[2];
        Runnable pintarSoltar = () -> {
            boolean s = prefs.getBoolean(clave + "Suelto", false);
            pintar(bs[0], s ? 0xFF2E7D32 : 0xFF37474F);
            pintar(bs[1], s ? 0xFF37474F : 0xFF2E7D32);
        };
        pintarLugares[0] = () -> {
            boolean s = prefs.getBoolean(clave + "Suelto", false);
            int lu = prefs.getInt(clave + "Lugar", -1);
            for (int i = 0; i < 9; i++) pintar(bl[i], !s && lu == i ? 0xFF2E7D32 : 0xFF37474F);
        };
        LinearLayout fila = null;
        for (int i = 0; i < 9; i++) {
            if (i % 3 == 0) { fila = new LinearLayout(c); p.addView(fila); }
            final int idx = i;
            bl[i] = boton(LUGARES[i], 0xFF37474F);
            bl[i].setOnClickListener(v -> {
                prefs.edit().putInt(clave + "Lugar", idx).putBoolean(clave + "Suelto", false).apply();
                a.soltar(false);
                a.lugar(idx);
                pintarLugares[0].run();
                pintarSoltar.run();
            });
            fila.addView(bl[i], peso(dp(3)));
        }
        pintarLugares[0].run();

        // ---- Soltar / Amarrar ----
        LinearLayout sa = new LinearLayout(c);
        sa.setPadding(0, dp(8), 0, 0);
        bs[0] = boton("🔓 Soltar\n(arrastrar)", 0xFF37474F);
        bs[1] = boton("🔒 Amarrar", 0xFF37474F);
        bs[0].setOnClickListener(v -> {
            prefs.edit().putBoolean(clave + "Suelto", true).putInt(clave + "Lugar", -1).apply();
            a.soltar(true);
            aviso(esContador ? "🔓 Suelto: arrastre el contador con el dedo" : "🔓 Suelta: arrástrela con el dedo desde la barra de arriba");
            pintarSoltar.run(); pintarLugares[0].run();
        });
        bs[1].setOnClickListener(v -> {
            prefs.edit().putBoolean(clave + "Suelto", false).apply();
            a.soltar(false);
            aviso("🔒 Amarrada: ya no se mueve");
            pintarSoltar.run(); pintarLugares[0].run();
        });
        sa.addView(bs[0], peso(dp(3)));
        sa.addView(bs[1], peso(dp(3)));
        p.addView(sa);
        pintarSoltar.run();
        }

        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        WindowManager.LayoutParams lpp = new WindowManager.LayoutParams((int) (dm.widthPixels * 0.9f), ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lpp.gravity = Gravity.CENTER;
        p.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) { quitar(panelAjustes); panelAjustes = null; return true; }
            return false;
        });
        try { wm.addView(p, lpp); panelAjustes = p; } catch (Exception e) { aviso("No se pudo abrir el ⚙"); }
    }

    // =====================================================================================
    //  1) Grabadora flotante
    // =====================================================================================

    private int estado;
    private long segundos;

    /** v80: la grabadora flotante es UN solo botón (como el Ojo de puerta): rojo quieto; un toque graba y se pone verde
     *  con los minutos grandes y los segundos pequeños; otro toque para y guarda. Bolita x para cerrar; dejándolo
     *  presionado cambia la opacidad (100, 75, 50, 25 %). Sin rectángulo y sin contador arriba. */
    private android.widget.FrameLayout botonGrab;
    private TextView caraGrab;
    private WindowManager.LayoutParams lpGrab;

    void abrirGrabadora(int est, long seg) {
        if (botonGrab != null) { cerrarBotonGrab(); return; }
        final int tam = dp(72), x = dp(22);
        android.widget.FrameLayout marco = new android.widget.FrameLayout(c);
        marco.setClipChildren(false);
        caraGrab = new TextView(c);
        caraGrab.setGravity(Gravity.CENTER);
        caraGrab.setTextColor(Color.WHITE);
        caraGrab.setIncludeFontPadding(false);
        android.widget.FrameLayout.LayoutParams pc = new android.widget.FrameLayout.LayoutParams(tam, tam);
        pc.topMargin = dp(8); pc.rightMargin = dp(8);
        marco.addView(caraGrab, pc);
        TextView cerrar = new TextView(c);
        cerrar.setText("x");
        cerrar.setTextSize(13);
        cerrar.setTypeface(Typeface.DEFAULT_BOLD);
        cerrar.setTextColor(Color.WHITE);
        cerrar.setGravity(Gravity.CENTER);
        GradientDrawable gx = new GradientDrawable();
        gx.setShape(GradientDrawable.OVAL);
        gx.setColor(0xFFC62828);
        gx.setStroke(dp(2), Color.WHITE);
        cerrar.setBackground(gx);
        cerrar.setOnClickListener(v -> cerrarBotonGrab());
        marco.addView(cerrar, new android.widget.FrameLayout.LayoutParams(x, x, Gravity.TOP | Gravity.END));

        lpGrab = new WindowManager.LayoutParams(tam + dp(8), tam + dp(8),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        lpGrab.gravity = Gravity.TOP | Gravity.START;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        lpGrab.x = prefs.getInt("flotGrab1X", dm.widthPixels - tam - dp(30));
        lpGrab.y = prefs.getInt("flotGrab1Y", dm.heightPixels / 4);
        lpGrab.alpha = prefs.getInt("flotGrab1Alfa", 100) / 100f;

        // arrastrar = mover; toque corto = grabar/guardar; dejarlo presionado = opacidad
        final float[] ini = new float[4];
        final boolean[] movio = {false}, largo = {false};
        final Runnable alLargo = () -> {
            largo[0] = true;
            int[] niveles = {100, 75, 50, 25};
            int a = prefs.getInt("flotGrab1Alfa", 100), k = 0;
            for (int n = 0; n < niveles.length; n++) if (niveles[n] == a) k = n;
            int nuevo = niveles[(k + 1) % niveles.length];
            prefs.edit().putInt("flotGrab1Alfa", nuevo).apply();
            lpGrab.alpha = nuevo / 100f;
            try { wm.updateViewLayout(botonGrab, lpGrab); } catch (Exception ignored) {}
            aviso("Opacidad " + nuevo + " %  (déjelo presionado otra vez para cambiarla)");
        };
        caraGrab.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ini[0] = e.getRawX(); ini[1] = e.getRawY(); ini[2] = lpGrab.x; ini[3] = lpGrab.y;
                    movio[0] = false; largo[0] = false;
                    h.postDelayed(alLargo, 700);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - ini[0], dy = e.getRawY() - ini[1];
                    if (!movio[0] && Math.abs(dx) + Math.abs(dy) > dp(10)) { movio[0] = true; h.removeCallbacks(alLargo); }
                    if (movio[0]) {
                        lpGrab.x = (int) (ini[2] + dx); lpGrab.y = (int) (ini[3] + dy);
                        try { wm.updateViewLayout(botonGrab, lpGrab); } catch (Exception ignored) {}
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    h.removeCallbacks(alLargo);
                    if (movio[0]) prefs.edit().putInt("flotGrab1X", lpGrab.x).putInt("flotGrab1Y", lpGrab.y).apply();
                    else if (!largo[0]) tocarBotonGrab();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(alLargo);
                    return true;
            }
            return true;
        });
        try { wm.addView(marco, lpGrab); botonGrab = marco; }
        catch (Exception e) { aviso("No se pudo abrir la grabadora: " + e.getMessage()); return; }
        estado(est, seg);
    }

    private void cerrarBotonGrab() {
        if (botonGrab != null) { try { wm.removeView(botonGrab); } catch (Exception ignored) {} }
        botonGrab = null; caraGrab = null;
        alCerrarGrabadora.run();
    }

    /** Lo que avisa la grabadora cada segundo: 0 parada, 1 grabando, 2 pausa por silencio, 3 pausa. */
    void estado(int est, long seg) {
        estado = est;
        segundos = seg;
        if (caraGrab == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setStroke(dp(3), Color.WHITE);
        if (est == 0) {
            g.setColor(0xFFE53935);
            caraGrab.setTextSize(30);
            caraGrab.setText("⏺");
        } else {
            g.setColor(0xFF2E9E46);
            String min = String.valueOf(seg / 60), sg = (seg % 60) + " s";
            android.text.SpannableString sp = new android.text.SpannableString(min + "\n" + sg);
            sp.setSpan(new android.text.style.AbsoluteSizeSpan(min.length() > 2 ? 22 : 30, true), 0, min.length(), 0);
            sp.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, min.length(), 0);
            sp.setSpan(new android.text.style.AbsoluteSizeSpan(12, true), min.length() + 1, sp.length(), 0);
            caraGrab.setTextSize(12);
            caraGrab.setText(sp);
        }
        caraGrab.setBackground(g);
    }

    private void tocarBotonGrab() {
        if (estado != 0) {   // grabando (o en pausa): otro toque para y guarda
            servicio(GrabadoraService.PARAR);
            estado(0, 0);
            aviso("💾 Grabación guardada");
            return;
        }
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            aviso("🎙 Dele permiso al micrófono y vuelva a tocar");
            try { c.startActivity(new Intent(c, PermisoMicActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            return;
        }
        Intent g = new Intent(c, GrabadoraService.class).putExtra("sinContador", true);
        // por la puerta invisible de ChpBotón: así el micrófono arranca como si la app estuviera al frente
        try {
            c.startActivity(Puerta.orden("servicio_fg").setClassName(c.getPackageName(), PuertaActivity.class.getName())
                    .putExtra("puerta_intent", g));
        } catch (Exception e) {
            try { c.startForegroundService(g); }
            catch (Exception e2) { aviso("No se pudo grabar"); return; }
        }
        estado(1, 0);
    }

    private void servicio(String accion) {
        try { c.startService(new Intent(c, GrabadoraService.class).setAction(accion)); } catch (Exception e) { aviso("No se pudo"); }
    }

    // =====================================================================================
    //  2) Calcu flotante
    // =====================================================================================

    private EditText pantCalcu;
    private TextView resCalcu;

    void abrirCalcu() {
        if (calcu != null && calcu.abierta()) { calcu.cerrar(); return; }
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int ancho = Math.max(dp(270), dm.widthPixels / 2);
        calcu = new Ventana("flotCalcu", "Calcu", ancho, true, 5, 0xF015193A, 0xFFFFD54A);
        calcu.alCerrar = () -> calcu = null;

        LinearLayout caja = new LinearLayout(c);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setPadding(dp(8), dp(2), dp(8), dp(4));
        caja.setBackground(Comun.fondo(c, Color.WHITE, dp(8)));
        resCalcu = texto("", 13, 0xFF37474F);
        resCalcu.setGravity(Gravity.END);
        resCalcu.setSingleLine(true);
        caja.addView(resCalcu);
        pantCalcu = new EditText(c);
        pantCalcu.setShowSoftInputOnFocus(false);     // el cursor sí, el teclado del celular no
        pantCalcu.setSingleLine(true);
        pantCalcu.setTextSize(24);
        pantCalcu.setTextColor(Color.BLACK);
        pantCalcu.setTypeface(Typeface.DEFAULT_BOLD);
        pantCalcu.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        pantCalcu.setBackground(null);
        pantCalcu.setPadding(0, 0, 0, 0);
        pantCalcu.setText(prefs.getString("flotCalcuExpr", ""));
        pantCalcu.setSelection(pantCalcu.getText().length());
        pantCalcu.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) { vistaPrevia(); prefs.edit().putString("flotCalcuExpr", s.toString()).apply(); }
        });
        caja.addView(pantCalcu, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        calcu.cuerpo.addView(caja);

        String[][] teclas = {
                {"C", "(", ")", "⌫", "÷"},
                {"7", "8", "9", "%", "×"},
                {"4", "5", "6", "/", "−"},
                {"1", "2", "3", "Cop", "+"},
                {"0", ",", "◀▶", "Peg", "="},
        };
        for (String[] f : teclas) {
            LinearLayout fila = new LinearLayout(c);
            fila.setPadding(0, dp(5), 0, 0);
            for (String k : f) {
                int color = k.equals("C") ? 0xFFC62828 : k.equals("=") ? 0xFF2E7D32 : k.matches("[0-9,]") ? 0xFFECEFF1 : 0xFF455A64;
                TextView t = boton(k.equals("◀▶") ? "◀ ▶" : k, color);
                t.setTextSize(k.length() > 2 ? 15 : 21);
                t.setTextColor(k.matches("[0-9,]") ? Color.BLACK : Color.WHITE);
                t.setPadding(0, 0, 0, 0);
                if (k.equals("◀▶")) {
                    // mitad izquierda mueve el cursor a la izquierda, mitad derecha a la derecha
                    t.setOnTouchListener((v, e) -> {
                        if (e.getActionMasked() == MotionEvent.ACTION_UP)
                            Comun.mover(pantCalcu, e.getX() < v.getWidth() / 2f ? -1 : 1);
                        return true;
                    });
                } else t.setOnClickListener(v -> teclaCalcu(k));
                LinearLayout.LayoutParams lpk = new LinearLayout.LayoutParams(0, dp(44), 1f);
                lpk.setMargins(dp(2), 0, dp(2), 0);
                fila.addView(t, lpk);
            }
            calcu.cuerpo.addView(fila);
        }
        vistaPrevia();
    }

    private void vistaPrevia() {
        if (resCalcu == null || pantCalcu == null) return;
        String e = pantCalcu.getText().toString();
        if (e.trim().isEmpty()) { resCalcu.setText(prefs.getString("flotCalcuUltima", "")); return; }
        try {
            CalculadoraActivity.Fr r = new CalculadoraActivity.Calc(CalculadoraActivity.quebrados(e)).evaluar();
            resCalcu.setText("= " + r.decimal());
        } catch (Exception x) { resCalcu.setText(""); }
    }

    private void teclaCalcu(String k) {
        switch (k) {
            case "C": Comun.poner(pantCalcu, ""); prefs.edit().remove("flotCalcuUltima").apply(); vistaPrevia(); break;
            case "⌫": Comun.borrar(pantCalcu); break;
            case "Cop": {
                String e = pantCalcu.getText().toString();
                String r = e;
                try { r = new CalculadoraActivity.Calc(CalculadoraActivity.quebrados(e)).evaluar().decimal(); } catch (Exception ignored) {}
                if (r.trim().isEmpty()) { aviso("No hay nada para copiar"); return; }
                c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Calcu", r));
                aviso("📋 Copiado: " + r);
                break;
            }
            case "Peg": {
                try {
                    ClipData cd = c.getSystemService(ClipboardManager.class).getPrimaryClip();
                    CharSequence s = cd != null && cd.getItemCount() > 0 ? cd.getItemAt(0).coerceToText(c) : null;
                    String n = s == null ? "" : s.toString().replaceAll("[^0-9,.\\-]", "").replace(".", "");
                    if (n.isEmpty()) { aviso("No hay un número copiado"); return; }
                    Comun.meter(pantCalcu, n);
                } catch (Exception e) { aviso("No se pudo pegar"); }
                break;
            }
            case "=": {
                String e = pantCalcu.getText().toString();
                if (e.trim().isEmpty()) return;
                try {
                    CalculadoraActivity.Fr r = new CalculadoraActivity.Calc(CalculadoraActivity.quebrados(e)).evaluar();
                    prefs.edit().putString("flotCalcuUltima", e + " = " + r.decimal()).apply();
                    Comun.poner(pantCalcu, r.paraExpresion());
                    resCalcu.setText(e + " = " + r.decimal());
                } catch (Exception x) { resCalcu.setText("Revise la operación"); }
                break;
            }
            default: Comun.meter(pantCalcu, k);
        }
    }

    // =====================================================================================
    //  3) Word flotante (las hojas quedan en el Cuaderno)
    // =====================================================================================

    private static final String SEPARADOR = "---TEXTO---";
    private EditText hoja;
    private File archivoWord;
    private final Runnable guardarSolo = () -> guardarWord(false);

    void abrirWord() {
        if (word != null && word.abierta()) { guardarWord(false); word.cerrar(); return; }
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        word = new Ventana("flotWord", "Mini Word", anchoVentanita(), true, 1, 0xF8F5F5F5, 0xFF6A1B9A);   // v80: mismo ancho que el Mini Excel
        word.alCerrar = () -> { h.removeCallbacks(guardarSolo); guardarWord(false); word = null; hoja = null; };

        hoja = new EditText(c);
        hoja.setShowSoftInputOnFocus(false);   // v79: el teclado del celular no sale
        hoja.setTextSize(16);
        hoja.setTextColor(Color.BLACK);
        hoja.setHintTextColor(0xFF888888);
        hoja.setHint("Escriba o dicte aquí…");
        hoja.setGravity(Gravity.TOP | Gravity.START);
        hoja.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        hoja.setMinLines(8);   // v80: más o menos el mismo alto del Mini Excel
        hoja.setMaxLines(8);
        hoja.setVerticalScrollBarEnabled(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(8));
        g.setStroke(dp(1), 0xFFBBBBBB);
        hoja.setBackground(g);
        hoja.setPadding(dp(8), dp(6), dp(8), dp(6));
        word.cuerpo.addView(hoja, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout fila = new LinearLayout(c);
        fila.setPadding(0, dp(6), 0, 0);
        Object[][] bs = {
                {"B", (Runnable) this::negrilla},
                {"Guardar", (Runnable) () -> guardarWord(true)},
                {"Copiar", (Runnable) this::copiarWord},
                {"WhatsApp", (Runnable) this::whatsappWord},
                {"Hojas", (Runnable) this::hojasWord},
                {"Nueva", (Runnable) this::nuevaWord},
        };
        for (Object[] b : bs) {
            TextView t = boton((String) b[0], 0xFF6A1B9A);
            t.setTextSize(b[0].equals("B") ? 17 : 12);
            if (b[0].equals("B")) t.setTypeface(Typeface.DEFAULT_BOLD);
            Runnable r = (Runnable) b[1];
            t.setOnClickListener(v -> r.run());
            fila.addView(t, peso(dp(2)));
        }
        word.cuerpo.addView(fila);
        word.cuerpo.addView(new Teclado(() -> hoja, false, null).vista);   // v79: letras primero, 123 para números

        String guardado = prefs.getString("flotWordArchivo", "");
        File f = guardado.isEmpty() ? null : new File(guardado);
        if (f != null && f.exists()) { archivoWord = f; cargarWord(f); } else archivoWord = null;
        hoja.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) { h.removeCallbacks(guardarSolo); h.postDelayed(guardarSolo, 1500); }
        });
        h.postDelayed(() -> { if (hoja != null) { hoja.requestFocus(); hoja.setSelection(hoja.getText().length()); mostrarTeclado(); } }, 350);
    }

    private void mostrarTeclado() {
        if (hoja == null) return;
        hoja.requestFocus();
    }

    private File carpetaNotas() {
        File d = new File(c.getFilesDir(), "notas");
        d.mkdirs();
        return d;
    }

    private void guardarWord(boolean avisar) {
        if (hoja == null) return;
        Editable e = hoja.getText();
        if (e.length() == 0 && archivoWord == null) { if (avisar) aviso("La hoja está vacía"); return; }
        if (archivoWord == null) {
            archivoWord = new File(carpetaNotas(), System.currentTimeMillis() + ".txt");
            prefs.edit().putString("flotWordArchivo", archivoWord.getPath()).apply();
        }
        String nombre = prefs.getString("flotWordNombre_" + archivoWord.getName(), "");
        if (nombre.isEmpty()) {
            nombre = "Word flotante " + new java.text.SimpleDateFormat("dd/MM/yy h.mm a", new Locale("es")).format(new java.util.Date());
            prefs.edit().putString("flotWordNombre_" + archivoWord.getName(), nombre).apply();
        }
        StringBuilder s = new StringBuilder(nombre).append('\n');
        for (Object o : e.getSpans(0, e.length(), Object.class)) {
            int a = e.getSpanStart(o), b = e.getSpanEnd(o);
            if (a < 0 || b <= a) continue;
            if (o instanceof StyleSpan && ((StyleSpan) o).getStyle() == Typeface.BOLD) s.append("S\tB\t").append(a).append('\t').append(b).append("\t0\n");
            else if (o instanceof ForegroundColorSpan) s.append("S\tF\t").append(a).append('\t').append(b).append('\t').append(((ForegroundColorSpan) o).getForegroundColor()).append('\n');
            else if (o instanceof BackgroundColorSpan) s.append("S\tH\t").append(a).append('\t').append(b).append('\t').append(((BackgroundColorSpan) o).getBackgroundColor()).append('\n');
        }
        s.append(SEPARADOR).append('\n').append(e.toString());
        try {
            Files.write(archivoWord.toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
            if (avisar) aviso("💾 Guardada en el Cuaderno: " + nombre);
        } catch (Exception x) { if (avisar) aviso("No se pudo guardar"); }
    }

    private void cargarWord(File f) {
        try {
            String todo = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            int k = todo.indexOf("\n" + SEPARADOR + "\n");
            if (k < 0) return;
            String[] ls = todo.substring(0, k).split("\n");
            prefs.edit().putString("flotWordNombre_" + f.getName(), ls[0]).apply();
            SpannableStringBuilder sb = new SpannableStringBuilder(todo.substring(k + SEPARADOR.length() + 2));
            for (int i = 1; i < ls.length; i++) {
                String[] p = ls[i].split("\t");
                if (p.length < 5 || !"S".equals(p[0])) continue;
                int a = Integer.parseInt(p[2]), b = Integer.parseInt(p[3]), col = Integer.parseInt(p[4]);
                if (a < 0 || b > sb.length() || b <= a) continue;
                Object o = "B".equals(p[1]) ? new StyleSpan(Typeface.BOLD) : "F".equals(p[1]) ? new ForegroundColorSpan(col) : new BackgroundColorSpan(col);
                sb.setSpan(o, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            hoja.setText(sb);
        } catch (Exception e) { aviso("No se pudo abrir la hoja"); }
    }

    private void negrilla() {
        if (hoja == null) return;
        int a = Math.min(hoja.getSelectionStart(), hoja.getSelectionEnd()), b = Math.max(hoja.getSelectionStart(), hoja.getSelectionEnd());
        if (a < 0 || a == b) { aviso("Marque primero las palabras (deje el dedo sobre ellas)"); return; }
        Editable e = hoja.getText();
        boolean quitar = false;
        for (StyleSpan s : e.getSpans(a, b, StyleSpan.class))
            if (s.getStyle() == Typeface.BOLD) { e.removeSpan(s); quitar = true; }
        if (!quitar) e.setSpan(new StyleSpan(Typeface.BOLD), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        guardarWord(false);
    }

    private void copiarWord() {
        if (hoja == null || hoja.getText().length() == 0) { aviso("La hoja está vacía"); return; }
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Word flotante", hoja.getText().toString()));
        aviso("📋 Copiado. Péguelo donde quiera.");
    }

    /** WhatsApp con la negrilla como *asterisco* (así la muestra WhatsApp). */
    private void whatsappWord() {
        if (hoja == null || hoja.getText().length() == 0) { aviso("La hoja está vacía"); return; }
        guardarWord(false);
        Editable e = hoja.getText();
        StringBuilder s = new StringBuilder(e.toString());
        StyleSpan[] ns = e.getSpans(0, e.length(), StyleSpan.class);
        java.util.Arrays.sort(ns, (x, y) -> e.getSpanStart(y) - e.getSpanStart(x));   // de atrás hacia adelante
        for (StyleSpan n : ns) {
            if (n.getStyle() != Typeface.BOLD) continue;
            int a = e.getSpanStart(n), b = e.getSpanEnd(n);
            if (a < 0 || b <= a) continue;
            s.insert(b, '*').insert(a, '*');
        }
        mandarWhatsApp(s.toString(), word);
    }

    /** v79: si hay un chat de WhatsApp abierto, el texto queda escrito en su casilla; si no, se abre WhatsApp para escoger a quién. */
    private void mandarWhatsApp(String texto, Ventana v) {
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Para WhatsApp", texto));
        if (v != null) v.enfocar(false);
        h.postDelayed(() -> {
            BarraService b = BarraService.instancia;
            if (b != null && b.pegarSiHayChat(texto)) { aviso("✔ Quedó en el chat de WhatsApp: revise y toque enviar"); return; }
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
                    .setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(i); }
            catch (Exception x) {
                i.setPackage(null);
                try { c.startActivity(Intent.createChooser(i, "Enviar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Exception y) { aviso("📋 Quedó copiado: péguelo en WhatsApp"); }
            }
        }, 300);
    }

    /** Abre el Cuaderno de ChpBotón, donde están todas las hojas (también las del Word flotante). */
    private void hojasWord() {
        guardarWord(false);
        if (word != null) word.cerrar();
        try { c.startActivity(new Intent(c, NotasActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { aviso("No se pudo abrir el Cuaderno"); }
    }

    private void nuevaWord() {
        guardarWord(false);
        archivoWord = null;
        prefs.edit().remove("flotWordArchivo").apply();
        if (hoja != null) { hoja.setText(""); mostrarTeclado(); }
        aviso("📄 Hoja nueva");
    }

    // =====================================================================================
    //  v79: teclado propio de las ventanitas (letras ↔ números), con dictado
    // =====================================================================================

    interface Destino { EditText campo(); }

    private static final String[][] LETRAS = {
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"},
            {"⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"},
            {"123", ",", "espacio", ".", "🎤", "↵"},
    };
    private static final String[][] NUMEROS = {
            {"7", "8", "9", "÷", "⌫"},
            {"4", "5", "6", "×", "("},
            {"1", "2", "3", "−", ")"},
            {"ABC", "0", ",", "+", "↵"},
    };

    private final class Teclado {
        final LinearLayout vista = new LinearLayout(c);
        final Destino dst;
        final Runnable alEnter;   // null = salto de renglón
        boolean numeros, mayus;

        Teclado(Destino dst, boolean numeros, Runnable alEnter) {
            this.dst = dst;
            this.numeros = numeros;
            this.alEnter = alEnter;
            vista.setOrientation(LinearLayout.VERTICAL);
            vista.setPadding(0, dp(6), 0, 0);
            pintar();
        }

        void modo(boolean n) { if (numeros != n) { numeros = n; pintar(); } }

        void pintar() {
            vista.removeAllViews();
            for (String[] f : numeros ? NUMEROS : LETRAS) {
                LinearLayout fila = new LinearLayout(c);
                fila.setPadding(0, dp(3), 0, 0);
                for (String k : f) {
                    boolean especial = k.length() > 1 || "⇧⌫↵🎤".contains(k);
                    String etiqueta = mayus && k.length() == 1 && Character.isLetter(k.charAt(0)) ? k.toUpperCase(new Locale("es")) : k;
                    int color = k.equals("↵") ? 0xFF2E7D32 : k.equals("123") || k.equals("ABC") ? 0xFF1E6FD9
                            : k.equals("⌫") ? 0xFF7B4B4B : k.equals("⇧") && mayus ? 0xFFF9A825
                            : especial || "÷×−+()".contains(k) ? 0xFF5C5C7A : 0xFF3A3A55;
                    if (k.equals("🎤")) color = dic != null && dic.oyendo() ? 0xFF2E9E46 : 0xFF5C5C7A;   // v80: verde = oyendo
                    TextView t = boton(etiqueta, color);
                    if (k.equals("🎤")) micTecla = t;
                    t.setTextSize(k.equals("espacio") ? 15 : k.length() > 1 && !k.equals("🎤") ? 15 : 20);
                    t.setPadding(0, 0, 0, 0);
                    float peso = k.equals("espacio") ? 3.2f : k.equals("⇧") || k.equals("⌫") && !numeros || k.equals("123") || k.equals("↵") && !numeros ? 1.5f : 1f;
                    LinearLayout.LayoutParams lpk = new LinearLayout.LayoutParams(0, dp(numeros ? 46 : 42), peso);
                    lpk.setMargins(dp(2), 0, dp(2), 0);
                    t.setOnClickListener(v -> tecla(k));
                    fila.addView(t, lpk);
                }
                vista.addView(fila);
            }
        }

        void tecla(String k) {
            EditText e = dst.campo();
            switch (k) {
                case "123": modo(true); return;
                case "ABC": modo(false); return;
                case "⇧": mayus = !mayus; pintar(); return;
                case "🎤": dictar(e); return;
            }
            if (e == null) { aviso("Toque primero donde va a escribir"); return; }
            switch (k) {
                case "⌫": Comun.borrar(e); break;
                case "espacio": Comun.meter(e, " "); break;
                case "↵": if (alEnter != null) alEnter.run(); else Comun.meter(e, "\n"); break;
                default:
                    Comun.meter(e, mayus ? k.toUpperCase(new Locale("es")) : k);
                    if (mayus) { mayus = false; pintar(); }
            }
        }
    }

    private Dictado dic;
    private EditText dictarEn;
    private TextView micTecla;

    private void pintarMic(boolean oyendo) {
        if (micTecla != null) micTecla.setBackground(Comun.fondo(c, oyendo ? 0xFF2E9E46 : 0xFF5C5C7A, dp(10)));
    }

    private void dictar(EditText e) {
        if (e == null) { aviso("Toque primero donde va a escribir"); return; }
        if (dic != null && dic.oyendo()) { dic.parar(); return; }
        dictarEn = e;
        if (dic == null) dic = new Dictado(c, new Dictado.Oyente() {
            @Override public void parcial(String t) { }
            @Override public void frase(String t) {
                if (dictarEn != null && t != null && !t.trim().isEmpty()) Comun.meter(dictarEn, t.trim() + " ");
            }
            @Override public void estado(boolean oyendo, String nota) {
                pintarMic(oyendo);   // v80: solo se pone verde; sin avisos de «escuchando»
                if (!oyendo && nota != null && !nota.startsWith("🟢")) aviso(nota);
            }
            @Override public void faltaEspanol() { aviso("Sin internet: todavía no está guardado el español para dictar"); }
        });
        dic.empezar();
    }

    // =====================================================================================
    //  v80: Mini Excel 1 flotante (Lista rápida): Artículo · Cant. · Precio · Total (Cant. × Precio) y TOTAL abajo
    // =====================================================================================

    private static final int FILAS_EXCEL = 12;
    private EditText[][] celdas;       // [fila][0 artículo, 1 cantidad, 2 precio]
    private TextView[] totales;
    private TextView totalExcel;
    private EditText celdaActual;
    private Teclado tecExcel;
    private LinearLayout hojaExcel;    // lo que sale en la foto
    private final Runnable guardarExcelSolo = this::guardarExcel;

    /** v80: Mini Word y Mini Excel 1 del mismo ancho. */
    private int anchoVentanita() {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return dm.widthPixels - dp(16);
    }

    void abrirExcel() {
        if (excel != null && excel.abierta()) { guardarExcel(); excel.cerrar(); return; }
        excel = new Ventana("flotExcel", "Mini Excel 1", anchoVentanita(), true, 1, 0xF8F4FBF6, 0xFF1B7A4A);
        excel.alCerrar = () -> { h.removeCallbacks(guardarExcelSolo); guardarExcel(); excel = null; celdas = null; celdaActual = null; tecExcel = null; hojaExcel = null; };

        hojaExcel = new LinearLayout(c);
        hojaExcel.setOrientation(LinearLayout.VERTICAL);
        hojaExcel.setBackgroundColor(0xFFF4FBF6);
        LinearLayout enc = new LinearLayout(c);
        enc.addView(encabezado("#"), new LinearLayout.LayoutParams(dp(24), dp(28)));
        enc.addView(encabezado("Artículo"), pesoCelda(3.2f, dp(28)));
        enc.addView(encabezado("Cant."), pesoCelda(1.5f, dp(28)));
        enc.addView(encabezado("Precio"), pesoCelda(2.2f, dp(28)));
        enc.addView(encabezado("Total"), pesoCelda(2.4f, dp(28)));
        hojaExcel.addView(enc);

        LinearLayout tabla = new LinearLayout(c);
        tabla.setOrientation(LinearLayout.VERTICAL);
        celdas = new EditText[FILAS_EXCEL][3];
        totales = new TextView[FILAS_EXCEL];
        String[] datos = prefs.getString("flotExcel1Datos", "").split("\n", -1);
        float[] pesos = {3.2f, 1.5f, 2.2f};
        for (int r = 0; r < FILAS_EXCEL; r++) {
            LinearLayout fila = new LinearLayout(c);
            fila.setPadding(0, dp(2), 0, 0);
            TextView n = encabezado(String.valueOf(r + 1));
            n.setBackground(Comun.fondo(c, 0xFFDCEBE2, dp(4)));
            n.setTextColor(Color.BLACK);
            fila.addView(n, new LinearLayout.LayoutParams(dp(24), dp(32)));
            String[] dato = r < datos.length ? datos[r].split("\t", -1) : new String[0];
            for (int k = 0; k < 3; k++) {
                EditText e = celda(k == 0 ? Typeface.NORMAL : Typeface.BOLD);
                if (k > 0) e.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                e.setText(k < dato.length ? dato[k] : "");
                final boolean numeros = k > 0;
                e.setOnFocusChangeListener((v, si) -> {
                    if (!si) { v.setBackground(fondoCelda(false)); return; }
                    celdaActual = (EditText) v;
                    v.setBackground(fondoCelda(true));
                    if (tecExcel != null) tecExcel.modo(numeros);   // artículo: letras; cantidad y precio: números
                });
                e.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
                    @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
                    @Override public void afterTextChanged(Editable s) {
                        recalcular();
                        h.removeCallbacks(guardarExcelSolo); h.postDelayed(guardarExcelSolo, 1200);
                    }
                });
                celdas[r][k] = e;
                fila.addView(e, pesoCelda(pesos[k], dp(32)));
            }
            TextView t = encabezado("");
            t.setBackground(fondoCelda(false));   // v80: el Total también con su raya
            t.setTextColor(Color.BLACK);
            t.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            t.setPadding(0, 0, dp(5), 0);
            totales[r] = t;
            fila.addView(t, pesoCelda(2.4f, dp(32)));
            tabla.addView(fila);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.addView(tabla);
        hojaExcel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34 * 5)));

        LinearLayout pie = new LinearLayout(c);
        pie.setPadding(0, dp(3), 0, 0);
        pie.addView(new View(c), new LinearLayout.LayoutParams(dp(24), dp(32)));
        pie.addView(new View(c), pesoCelda(3.2f, dp(32)));
        pie.addView(new View(c), pesoCelda(1.5f, dp(32)));
        pie.addView(encabezado("TOTAL"), pesoCelda(2.2f, dp(32)));
        totalExcel = encabezado("");
        totalExcel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        totalExcel.setPadding(0, 0, dp(5), 0);
        pie.addView(totalExcel, pesoCelda(2.4f, dp(32)));
        hojaExcel.addView(pie);
        excel.cuerpo.addView(hojaExcel);

        LinearLayout bot = new LinearLayout(c);
        bot.setPadding(0, dp(4), 0, 0);
        Object[][] bs = {
                {"Copiar", (Runnable) () -> { c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Mini Excel", textoExcel())); aviso("📋 Copiado"); }},
                {"WhatsApp", (Runnable) () -> { String t = textoExcel(); if (t.isEmpty()) aviso("La lista está vacía"); else mandarWhatsApp(t, excel); }},
                {"Foto", (Runnable) this::fotoExcel},
                {"Nueva", (Runnable) this::nuevaExcel},
        };
        for (Object[] b : bs) {
            TextView t = boton((String) b[0], 0xFF1B7A4A);
            t.setTextSize(13);
            Runnable r = (Runnable) b[1];
            t.setOnClickListener(v -> r.run());
            bot.addView(t, peso(dp(2)));
        }
        excel.cuerpo.addView(bot);

        tecExcel = new Teclado(() -> celdaActual, true, this::siguienteCelda);
        excel.cuerpo.addView(tecExcel.vista);
        recalcular();
        h.postDelayed(() -> { if (celdas != null) celdas[0][0].requestFocus(); }, 300);
    }

    private TextView encabezado(String s) {
        TextView t = texto(s, 12, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setBackground(Comun.fondo(c, 0xFF1E6E46, dp(4)));
        return t;
    }

    private EditText celda(int estilo) {
        EditText e = new EditText(c);
        e.setShowSoftInputOnFocus(false);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(Color.BLACK);
        e.setTypeface(Typeface.DEFAULT, estilo);
        e.setPadding(dp(5), 0, dp(5), 0);
        e.setGravity(Gravity.CENTER_VERTICAL);
        e.setBackground(fondoCelda(false));
        return e;
    }

    private GradientDrawable fondoCelda(boolean activa) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(activa ? 0xFFFFFDE7 : Color.WHITE);
        g.setCornerRadius(dp(4));
        g.setStroke(dp(activa ? 2 : 1), activa ? 0xFFFFA000 : 0xFF8FA39A);
        return g;
    }

    private LinearLayout.LayoutParams pesoCelda(float p, int alto) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, alto, p);
        l.setMargins(dp(2), 0, 0, 0);
        return l;
    }

    /** ↵ pasa a la celda siguiente: Artículo → Cant. → Precio → Artículo de la fila de abajo. */
    private void siguienteCelda() {
        if (celdas == null || celdaActual == null) return;
        for (int r = 0; r < FILAS_EXCEL; r++)
            for (int k = 0; k < 3; k++)
                if (celdas[r][k] == celdaActual) {
                    int nr = k < 2 ? r : r + 1, nk = k < 2 ? k + 1 : 0;
                    if (nr < FILAS_EXCEL) celdas[nr][nk].requestFocus();
                    return;
                }
    }

    /** Un número o una cuenta («1,5», «3×2»); null si está vacío o no se entiende. */
    private static CalculadoraActivity.Fr valor(String ex) {
        ex = ex.trim();
        if (ex.isEmpty()) return null;
        try { return new CalculadoraActivity.Calc(CalculadoraActivity.quebrados(ex)).evaluar(); }
        catch (Exception e) { return null; }
    }

    private void recalcular() {
        if (celdas == null || totales == null) return;
        CalculadoraActivity.Fr suma = CalculadoraActivity.Fr.de(0);
        boolean alguno = false;
        for (int r = 0; r < FILAS_EXCEL; r++) {
            String sc = celdas[r][1].getText().toString().trim(), sp = celdas[r][2].getText().toString().trim();
            if (sc.isEmpty() && sp.isEmpty()) { totales[r].setText(""); continue; }
            CalculadoraActivity.Fr cant = sc.isEmpty() ? CalculadoraActivity.Fr.de(1) : valor(sc);
            CalculadoraActivity.Fr prec = sp.isEmpty() ? null : valor(sp);
            if (cant == null || (!sp.isEmpty() && prec == null)) { totales[r].setText("?"); continue; }
            if (prec == null) { totales[r].setText(""); continue; }   // falta el precio
            CalculadoraActivity.Fr t = cant.por(prec);
            totales[r].setText(t.decimal());
            suma = suma.mas(t);
            alguno = true;
        }
        if (totalExcel != null) totalExcel.setText(alguno ? suma.decimal() : "");
    }

    private void guardarExcel() {
        if (celdas == null) return;
        StringBuilder s = new StringBuilder();
        for (int r = 0; r < FILAS_EXCEL; r++) {
            if (r > 0) s.append('\n');
            for (int k = 0; k < 3; k++) {
                if (k > 0) s.append('\t');
                s.append(celdas[r][k].getText().toString().replace('\t', ' ').replace('\n', ' '));
            }
        }
        prefs.edit().putString("flotExcel1Datos", s.toString()).apply();
    }

    /** La lista como texto: «1. Papa: 1,5 × 2000 = 3.000» y el TOTAL al final. */
    private String textoExcel() {
        if (celdas == null) return "";
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (int r = 0; r < FILAS_EXCEL; r++) {
            String a = celdas[r][0].getText().toString().trim(), cn = celdas[r][1].getText().toString().trim(),
                    pr = celdas[r][2].getText().toString().trim(), t = totales[r].getText().toString();
            if (a.isEmpty() && cn.isEmpty() && pr.isEmpty()) continue;
            n++;
            s.append(n).append(". ").append(a.isEmpty() ? "(sin nombre)" : a);
            if (!pr.isEmpty()) s.append(": ").append(cn.isEmpty() ? "1" : cn).append(" × ").append(pr);
            if (!t.isEmpty()) s.append(" = ").append(t);
            s.append('\n');
        }
        if (n == 0) return "";
        String tot = totalExcel == null ? "" : totalExcel.getText().toString();
        if (!tot.isEmpty()) s.append("*TOTAL: ").append(tot).append('*');
        return s.toString().trim();
    }

    /** v80: la lista como foto liviana (JPG) en Descargas/MiBarra/MiniExcel, lista para WhatsApp. */
    private void fotoExcel() {
        if (hojaExcel == null || hojaExcel.getWidth() == 0) return;
        if (celdaActual != null) celdaActual.clearFocus();
        h.postDelayed(() -> {
            if (hojaExcel == null) return;
            try {
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(hojaExcel.getWidth(), hojaExcel.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas cv = new android.graphics.Canvas(b);
                cv.drawColor(Color.WHITE);
                hojaExcel.draw(cv);
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bo);
                String nombre = "MiniExcel_" + new java.text.SimpleDateFormat("dd_MM_yy_HH.mm.ss", Locale.US).format(new java.util.Date()) + ".jpg";
                android.net.Uri u = Util.guardarBytes(c, nombre, "image/jpeg", bo.toByteArray());
                aviso("📷 Foto guardada en Descargas/MiBarra/MiniExcel");
                if (excel != null) excel.enfocar(false);
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                try { c.startActivity(Intent.createChooser(i, "Enviar la foto").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            } catch (Exception e) { aviso("No se pudo sacar la foto"); }
        }, 150);
    }

    private void nuevaExcel() {
        if (celdas == null) return;
        for (EditText[] f : celdas) for (EditText e : f) e.setText("");
        prefs.edit().remove("flotExcel1Datos").apply();
        celdas[0][0].requestFocus();
        aviso("📄 Lista nueva");
    }

    // =====================================================================================
    //  Pedacitos
    // =====================================================================================

    private TextView texto(String s, float tam, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(tam);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView redondo(String s, int color) {
        TextView t = texto(s, 16, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        GradientDrawable o = new GradientDrawable();
        o.setShape(GradientDrawable.OVAL);
        o.setColor(color);
        t.setBackground(o);
        return t;
    }

    private TextView boton(String s, int color) {
        TextView t = texto(s, 14, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(2), dp(9), dp(2), dp(9));
        t.setLineSpacing(0, 0.9f);
        pintar(t, color);
        return t;
    }

    private void pintar(TextView t, int color) {
        if (t == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(10));
        t.setBackground(g);
    }

    private LinearLayout botonRedondo(TextView b, String icono, String nombre, int color, Runnable r) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setText(icono);
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable o = new GradientDrawable();
        o.setShape(GradientDrawable.OVAL);
        o.setColor(color);
        o.setStroke(dp(1), 0x66FFFFFF);
        b.setBackground(o);
        col.addView(b, new LinearLayout.LayoutParams(dp(50), dp(50)));
        TextView t = texto(nombre, 12, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        col.setOnClickListener(v -> r.run());
        b.setOnClickListener(v -> r.run());
        return col;
    }

    private LinearLayout.LayoutParams cuadro(int lado, int margenDer) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(lado, lado);
        l.setMargins(0, 0, margenDer, 0);
        return l;
    }

    private LinearLayout.LayoutParams peso(int margen) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l.setMargins(margen, margen, margen, margen);
        return l;
    }
}
