package co.jose.chpcormus;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Mientras Alex escucha: la pantalla NO se apaga (así el celular no lo detiene),
 *  pero queda oscura, con el brillo al mínimo, para gastar poca batería.
 *  Toque la pantalla para volver a la app; Alex sigue trabajando. */
public class PantallaAlex extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    TextView pct, que, nom; ProgressBar barra; boolean vioTrabajar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.cargarEscala(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = 0.01f; getWindow().setAttributes(lp);
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setBackgroundColor(0xFF050608);
        int p = Ui.dp(this, 24); c.setPadding(p, p, p, p);
        c.addView(centro(Ui.texto(this, "🧠", 40, Color.WHITE, false)));
        c.addView(centro(Ui.texto(this, "Alex escuchando", 18, 0xFFC9D1D9, true)));
        nom = centro(Ui.texto(this, "", 15, 0xFFC9D1D9, false)); c.addView(nom);
        pct = centro(Ui.texto(this, "0 %", 44, 0xFFEF9F27, true)); c.addView(pct);
        barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); barra.setMax(100);
        c.addView(barra, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
        que = centro(Ui.texto(this, "", 14, 0xFF9AA6B5, false)); que.setPadding(0, p / 2, 0, 0); c.addView(que);
        TextView ayuda = centro(Ui.texto(this, "\nPantalla oscura para gastar poca batería.\nDeje el celular quieto, ojalá cargando.\nToque la pantalla para volver a la app: Alex sigue trabajando.", 13, 0xFF6B7280, false));
        c.addView(ayuda);
        Button det = Ui.boton(this, "⏹", "Detener", 0xFF1A1F27); det.setMinWidth(0);
        det.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("¿Detener a Alex? Lo que alcanzó a escuchar queda guardado.")
                .setPositiveButton("Detener", (d, w) -> { ServicioAlex.detener(); finish(); }).setNegativeButton("Seguir", null).show());
        LinearLayout.LayoutParams ld = new LinearLayout.LayoutParams(Ui.dp(this, 120), -2); ld.topMargin = p; ld.gravity = Gravity.CENTER_HORIZONTAL; c.addView(det, ld);
        c.setOnClickListener(v -> finish());
        setContentView(c);
    }

    TextView centro(TextView t) { t.setGravity(Gravity.CENTER); return t; }

    @Override protected void onResume() { super.onResume(); h.post(mirar); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(mirar); }

    final Runnable mirar = new Runnable() { public void run() {
        if (ServicioAlex.trabajando) {
            vioTrabajar = true;
            nom.setText(ServicioAlex.cancionActual);
            pct.setText(ServicioAlex.pctActual + " %"); barra.setProgress(ServicioAlex.pctActual);
            que.setText(ServicioAlex.queActual);
        } else if (vioTrabajar || Fila.primera(PantallaAlex.this) == null) {
            pct.setText("✅"); que.setText("Alex terminó. Ya puede tocar la pantalla."); barra.setProgress(100);
            WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = -1f; getWindow().setAttributes(lp);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);   // ya puede apagarse
            return;
        } else que.setText("Arrancando…");
        h.postDelayed(this, 1000);
    } };
}
