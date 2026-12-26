package co.jose.chepeinstalador;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Versión 6: cuando José toca un APK (en Descargas, WhatsApp, Drive…), se abre ChpApps
 * en lugar de SAI u otra app. Aquí se muestra cuál app es y se instala con un toque.
 */
public class AbrirApkActivity extends Activity {

    static AbrirApkActivity yo;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView estado, nombre;
    private Button instalar, abrir;
    private File copia;
    private String paquete, etiqueta;

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    private Button boton(String t, int fondo) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(20);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fondo);
        g.setCornerRadius(dp(14));
        b.setBackground(g);
        return b;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        yo = this;
        getWindow().setStatusBarColor(Color.parseColor("#0D47A1"));
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.WHITE);

        LinearLayout barra = new LinearLayout(this);
        barra.setBackgroundColor(Color.parseColor("#0D47A1"));
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setPadding(dp(12), dp(4), dp(4), dp(4));
        TextView t = new TextView(this);
        t.setText("ChpApps  " + MainActivity.VERSION);
        t.setTextColor(Color.WHITE);
        t.setTextSize(22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        barra.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button x = new Button(this);
        x.setText("✕");
        x.setTextSize(26);
        x.setTextColor(Color.WHITE);
        x.setBackgroundColor(Color.TRANSPARENT);
        x.setOnClickListener(v -> finish());
        barra.addView(x, new LinearLayout.LayoutParams(dp(52), dp(52)));
        raiz.addView(barra);

        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(24), dp(18), dp(18));
        nombre = new TextView(this);
        nombre.setTextColor(Color.BLACK);
        nombre.setTextSize(26);
        nombre.setTypeface(Typeface.DEFAULT_BOLD);
        nombre.setGravity(Gravity.CENTER);
        nombre.setText("Leyendo el archivo…");
        l.addView(nombre);
        estado = new TextView(this);
        estado.setTextColor(Color.BLACK);
        estado.setTextSize(18);
        estado.setGravity(Gravity.CENTER);
        estado.setPadding(0, dp(16), 0, dp(24));
        l.addView(estado);
        instalar = boton("⬇  Instalar", Color.parseColor("#2E7D32"));
        instalar.setVisibility(View.GONE);
        instalar.setOnClickListener(v -> instalar());
        l.addView(instalar, new LinearLayout.LayoutParams(-1, dp(70)));
        abrir = boton("▶  Abrir la app", Color.parseColor("#1565C0"));
        abrir.setVisibility(View.GONE);
        abrir.setOnClickListener(v -> {
            Intent i = getPackageManager().getLaunchIntentForPackage(paquete);
            if (i != null) startActivity(i);
            finish();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(70));
        lp.topMargin = dp(12);
        l.addView(abrir, lp);
        Button lista = boton("📋  Ver todas mis apps", Color.parseColor("#455A64"));
        lista.setOnClickListener(v -> { startActivity(new Intent(this, MainActivity.class)); finish(); });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, dp(60));
        lp2.topMargin = dp(12);
        l.addView(lista, lp2);
        raiz.addView(l);
        setContentView(raiz);

        leer(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        leer(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        yo = this;
    }

    @Override
    protected void onDestroy() {
        if (yo == this) yo = null;
        super.onDestroy();
    }

    private void leer(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null && i != null) u = i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (u == null) { nombre.setText("No llegó ningún archivo"); return; }
        final Uri uri = u;
        instalar.setVisibility(View.GONE);
        abrir.setVisibility(View.GONE);
        estado.setText("Un momento…");
        new Thread(() -> {
            try {
                copia = new File(getCacheDir(), "abierto.apk");
                try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(copia)) {
                    if (in == null) throw new Exception("no se pudo leer");
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                }
                PackageManager pm = getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(copia.getAbsolutePath(), 0);
                if (pi == null) throw new Exception("el archivo no es una app (APK) o está dañado");
                pi.applicationInfo.sourceDir = copia.getAbsolutePath();
                pi.applicationInfo.publicSourceDir = copia.getAbsolutePath();
                paquete = pi.packageName;
                etiqueta = String.valueOf(pi.applicationInfo.loadLabel(pm));
                String nueva = pi.versionName == null ? "?" : pi.versionName;
                String tengo = null;
                try { tengo = pm.getPackageInfo(paquete, 0).versionName; } catch (Exception ignored) { }
                final String msg = tengo == null ? "Versión " + nueva + "\n(no está instalada todavía)"
                        : "En el celular: versión " + tengo + "\nEste archivo: versión " + nueva;
                ui.post(() -> {
                    nombre.setText(etiqueta);
                    estado.setText(msg);
                    instalar.setVisibility(View.VISIBLE);
                });
            } catch (Exception e) {
                final String m = e.getMessage();
                ui.post(() -> { nombre.setText("No se pudo abrir"); estado.setText(m == null ? "error" : m); });
            }
        }).start();
    }

    private void instalar() {
        if (!getPackageManager().canRequestPackageInstalls()) {
            estado.setText("Primero dele permiso a ChpApps para instalar apps (se abre la pantalla: active el interruptor y vuelva).");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) { }
            return;
        }
        instalar.setEnabled(false);
        estado.setText("Instalando… (Android le va a preguntar)");
        new Thread(() -> {
            PackageInstaller.Session s = null;
            try {
                PackageInstaller pi = getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(paquete);
                if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                int id = pi.createSession(p);
                s = pi.openSession(id);
                try (InputStream in = new FileInputStream(copia); OutputStream out = s.openWrite("app.apk", 0, copia.length())) {
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    s.fsync(out);
                }
                Intent i = new Intent(this, EstadoReceiver.class);
                i.setAction("co.jose.chepeinstalador.ARCHIVO." + id);
                i.putExtra("paquete", "#archivo");
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(this, id, i, flags).getIntentSender());
                s.close();
            } catch (Exception e) {
                if (s != null) try { s.abandon(); } catch (Exception ignored) { }
                final String m = e.getMessage();
                ui.post(() -> { instalar.setEnabled(true); estado.setText("No se pudo: " + m); });
            }
        }).start();
    }

    /** Lo llama EstadoReceiver cuando Android termina de instalar un archivo abierto. */
    static void avisar(int st, String mensaje) {
        AbrirApkActivity a = yo;
        if (a == null) return;
        a.ui.post(() -> {
            a.instalar.setEnabled(true);
            if (st == PackageInstaller.STATUS_SUCCESS) {
                a.estado.setText("✓ Listo, " + a.etiqueta + " quedó instalada");
                a.instalar.setVisibility(View.GONE);
                a.abrir.setVisibility(View.VISIBLE);
                if (a.copia != null) a.copia.delete();
            } else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) a.estado.setText("Cancelada");
            else if (st == PackageInstaller.STATUS_FAILURE_CONFLICT || st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                a.estado.setText("No se pudo: la app del celular tiene otra firma. Desinstálela y toque Instalar otra vez.");
            else if (st == PackageInstaller.STATUS_FAILURE_STORAGE) a.estado.setText("No se pudo: falta espacio en el celular.");
            else a.estado.setText("No se pudo" + (mensaje == null ? "" : ": " + mensaje));
        });
    }
}
