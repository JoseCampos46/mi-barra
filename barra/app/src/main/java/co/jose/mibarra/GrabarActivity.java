package co.jose.mibarra;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Versión 15: graba sin sonido.
 * Versión 61: antes de grabar sale una ventanita con la casilla «🔊 Con sonido».
 * La casilla arranca SIEMPRE vacía: si no la toca, graba sin sonido como siempre.
 * Pide el permiso de Android (lo exige cada vez) ya escogiendo "pantalla completa",
 * y al terminar vuelve a la app que estaba viendo (no al escritorio).
 */
public class GrabarActivity extends Puente {

    private boolean conSonido;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        preguntar();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private boolean decidido;

    /**
     * Versión 68: como grabar un audio. Sale 2 segundos un letrero; si no lo toca, graba sin sonido.
     * Si lo toca es porque lo quiere 🔊 con sonido. La pregunta de Android la acepta sola ChpBotón.
     */
    private void preguntar() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(dp(22), dp(20), dp(22), dp(20));
        GradientDrawable fondo = new GradientDrawable();
        fondo.setColor(Color.WHITE);
        fondo.setCornerRadius(dp(16));
        l.setBackground(fondo);

        TextView t = new TextView(this);
        t.setText("🎥 Grabando sin sonido en 2…");
        t.setTextSize(20);
        t.setTextColor(Color.BLACK);
        t.setGravity(Gravity.CENTER);
        l.addView(t);

        android.widget.ProgressBar barra = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barra.setMax(20);
        barra.setProgress(20);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(-1, dp(10));
        lb.topMargin = dp(12);
        l.addView(barra, lb);

        TextView son = new TextView(this);
        son.setText("Toque aquí si la quiere 🔊 con sonido");
        son.setTextSize(17);
        son.setTextColor(0xFF37474F);
        son.setGravity(Gravity.CENTER);
        son.setPadding(0, dp(12), 0, 0);
        l.addView(son);

        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        d.setContentView(l);
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        d.setOnCancelListener(x -> { decidido = true; salir(); });
        l.setOnClickListener(v -> { if (decidido) return; decidido = true; d.dismiss(); conSonido = true; arrancar(); });
        d.show();

        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        for (int k = 1; k <= 20; k++) {
            final int q = 20 - k;
            h.postDelayed(() -> {
                if (decidido) return;
                barra.setProgress(q);
                t.setText("🎥 Grabando sin sonido en " + (q > 10 ? 2 : 1) + "…");
                if (q == 0) { decidido = true; d.dismiss(); conSonido = false; arrancar(); }
            }, 100L * k);
        }
    }

    private void arrancar() {
        if (conSonido && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
        } else {
            pedirPantalla();
        }
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permisos, int[] r) {
        super.onRequestPermissionsResult(pedido, permisos, r);
        if (pedido != 2) return;
        if (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED) {
            conSonido = false;
            Toast.makeText(this, "Sin permiso del micrófono: se graba sin sonido", Toast.LENGTH_LONG).show();
        }
        pedirPantalla();
    }

    private void pedirPantalla() {
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        Intent pedir;
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                pedir = m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay());
            } catch (Throwable t) {
                pedir = m.createScreenCaptureIntent();
            }
        } else {
            pedir = m.createScreenCaptureIntent();
        }
        // ChpBotón toca solo «Comenzar ahora» (él ya decidió grabar)
        try { sendBroadcast(new Intent(BarraService.AVISO_BARRA).setPackage(getPackageName()).putExtra("aceptarGrabar", true)); } catch (Exception ignored) {}
        try {
            startActivityForResult(pedir, 1);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo grabar la pantalla", Toast.LENGTH_SHORT).show();
            salir();
        }
    }

    private void salir() {
        finishAndRemoveTask();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent datos) {
        super.onActivityResult(pedido, resultado, datos);
        if (resultado == RESULT_OK && datos != null) {
            startForegroundService(new Intent(this, GrabarService.class)
                    .putExtra("codigo", resultado).putExtra("datos", datos).putExtra("audio", conSonido));
        } else {
            Toast.makeText(this, "Grabación cancelada", Toast.LENGTH_SHORT).show();
        }
        salir();
    }
}
