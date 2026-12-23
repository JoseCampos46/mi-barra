package co.jose.chpcormus;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** Colores y botones de la casa (todos con su nombre debajo del ícono). */
public final class Ui {
    private Ui() { }
    public static final int FONDO = 0xFF141A23, PANEL = 0xFF1E2633, PANEL2 = 0xFF2A3342, TEXTO = 0xFFEEF2F7, GRIS = 0xFF9AA6B5,
            ROJO = 0xFFA32D2D, NARANJA = 0xFFE07B2E, VERDE = 0xFF0F6E56, AZUL = 0xFF378ADD, MORADO = 0xFF7F77DD;
    public static float escala = 1f;

    public static void cargarEscala(Context c) { escala = c.getSharedPreferences("chp", 0).getInt("letra", 100) / 100f; }
    public static void guardarEscala(Context c, int pct) { c.getSharedPreferences("chp", 0).edit().putInt("letra", pct).apply(); escala = pct / 100f; }

    public static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }

    public static GradientDrawable fondo(int color, float radio, Context c) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(c, radio)); return g;
    }

    public static TextView texto(Context c, String s, float sp, int color, boolean negrita) {
        TextView t = new TextView(c); t.setText(s); t.setTextSize(sp * escala); t.setTextColor(color);
        if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Botón con ícono arriba y nombre debajo. */
    public static Button boton(Context c, String icono, String nombre, int color) {
        Button b = new Button(c); b.setAllCaps(false);
        b.setText(icono + "\n" + nombre); b.setTextSize(13 * escala); b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER); b.setPadding(dp(c, 6), dp(c, 4), dp(c, 6), dp(c, 4));
        b.setBackground(fondo(color, 10, c)); b.setMinHeight(0); b.setMinimumHeight(0);
        return b;
    }

    public static String tiempo(double s) {
        int t = (int) Math.round(s); return (t / 60) + ":" + String.format(java.util.Locale.US, "%02d", t % 60);
    }

    public static void pantallaEncendida(Activity a, boolean si) {
        if (si) a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
}
