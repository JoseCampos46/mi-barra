package co.jose.mibarra;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Versión 87: la linterna se queda abierta esperando a que él la apague (antes tocaba volver a buscarla).
 *  Se prende al abrir. Botón grande: apaga y prende. Con ✕ (o atrás) se cierra y se apaga la luz.
 *  Si la minimiza, la luz sigue prendida; al volver a tocar Linterna sale esta misma pantalla. */
public class LinternaActivity extends Activity {
    static volatile boolean prendida;
    private CameraManager cm;
    private String id;
    private TextView boton, dibujo;
    private CameraManager.TorchCallback vigia;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        cm = getSystemService(CameraManager.class);
        try {
            for (String x : cm.getCameraIdList())
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(x).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { id = x; break; }
        } catch (Exception ignored) {}
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(0xFF101628);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        dibujo = texto("🔦", 90);
        l.addView(dibujo);
        boton = texto("", 26);
        boton.setTypeface(Typeface.DEFAULT_BOLD);
        boton.setOnClickListener(v -> poner(!prendida));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(260), dp(120));
        bp.topMargin = dp(30);
        l.addView(boton, bp);
        raiz.addView(l, new FrameLayout.LayoutParams(-1, -1));
        TextView v = texto("Linterna  v" + Util.version(this), 15);
        v.setTextColor(0xFFFFD54F);
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        vp.setMargins(dp(18), dp(46), 0, 0);
        raiz.addView(v, vp);
        TextView x = texto("✕", 24);
        x.setPadding(dp(18), dp(10), dp(18), dp(10));
        x.setOnClickListener(w -> finish());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        xp.setMargins(0, dp(34), dp(6), 0);
        raiz.addView(x, xp);
        setContentView(raiz);
        vigia = new CameraManager.TorchCallback() {
            @Override public void onTorchModeChanged(String cam, boolean si) { if (cam.equals(id)) { prendida = si; pintar(); } }
        };
        poner(true);
        try { cm.registerTorchCallback(vigia, new Handler(Looper.getMainLooper())); } catch (Exception ignored) {}
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); pintar(); }

    private void poner(boolean si) {
        if (id == null) { boton.setText("Este celular\nno tiene linterna"); return; }
        try { cm.setTorchMode(id, si); prendida = si; }
        catch (Exception e) { android.widget.Toast.makeText(this, "La linterna está ocupada (¿cámara abierta?)", android.widget.Toast.LENGTH_LONG).show(); }
        pintar();
    }

    private void pintar() {
        if (id == null) return;
        boton.setText(prendida ? "APAGAR" : "PRENDER");
        boton.setTextColor(prendida ? Color.BLACK : Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(28));
        g.setColor(prendida ? 0xFFFFD54F : 0xFF3B3F4D);
        boton.setBackground(g);
        dibujo.setAlpha(prendida ? 1f : 0.35f);
    }

    @Override protected void onDestroy() {
        try { cm.unregisterTorchCallback(vigia); } catch (Exception ignored) {}
        if (isFinishing() && id != null) try { cm.setTorchMode(id, false); prendida = false; } catch (Exception ignored) {}
        super.onDestroy();
    }

    private int dp(float v) { return Util.dp(this, v); }
    private TextView texto(String s, float t) {
        TextView x = new TextView(this);
        x.setText(s); x.setTextSize(t); x.setTextColor(Color.WHITE); x.setGravity(Gravity.CENTER);
        return x;
    }
}
