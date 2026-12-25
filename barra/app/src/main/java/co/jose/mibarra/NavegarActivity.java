package co.jose.mibarra;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Versión 69: el navegador propio de ChpGPS. Ruta fija (no se recalcula), sin internet, plano sencillo
 * con calles, sitios importantes y barrios. Avisos por voz, pitido y/o pantalla titilante.
 * Glorietas: repite la salida. Si se sale: marca el punto y lo obliga a regresar.
 * Descansos en viajes largos. Modo parabrisas (pantalla al revés para reflejarla en el vidrio).
 */
public class NavegarActivity extends Base implements LocationListener {

    private final Handler h = new Handler(Looper.getMainLooper());
    private RutaFija r;
    private double dLat, dLon;
    private String dNombre;

    private Plano plano;
    private TextView tFlecha, tDist, tFrase, tVel, tFalta, tEstado, tGlorieta;
    private LinearLayout banda, alerta;
    private View titilo;
    private FrameLayout raiz;
    private Button bVolver;

    private SharedPreferences sp;
    private TextToSpeech tts;
    private boolean ttsListo;
    private ToneGenerator pito;

    // estado de la navegación
    private int idx = 0;
    private float px, py, rumbo;
    private boolean hayPos, fuera, llego;
    private int fueraSeguidas;
    private double salLat, salLon;            // punto donde se salió
    private int pasoAnunciado = -1, nivelAnunciado = 0;
    private long ultimaGlorieta;
    private double velocidad;
    private long ultimaFix, movimientoMs, paradoDesde;
    private boolean avisoDescanso;
    private boolean parabrisas;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sp = getSharedPreferences("navegar", MODE_PRIVATE);
        dLat = getIntent().getDoubleExtra("lat", Double.NaN);
        dLon = getIntent().getDoubleExtra("lon", Double.NaN);
        dNombre = getIntent().getStringExtra("nombre");
        if (dNombre == null) dNombre = "Destino";
        setTitle("🧭 ChpGPS v" + Util.version(this) + " · " + dNombre);
        armarPantalla();
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                int x = tts.setLanguage(new Locale("es", "CO"));
                if (x < 0) x = tts.setLanguage(new Locale("es"));
                ttsListo = x >= 0;
            }
        });
        try { pito = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100); } catch (Exception ignored) {}
        if (Double.isNaN(dLat)) { aviso("No llegó el destino"); finish(); return; }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 7);
        } else prepararRuta();
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] g) {
        super.onRequestPermissionsResult(c, p, g);
        if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) prepararRuta();
        else { aviso("Sin permiso de ubicación no se puede navegar"); finish(); }
    }

    // ---------------- pantalla ----------------
    private void armarPantalla() {
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(0xFF1F2D3D);

        plano = new Plano(this);
        raiz.addView(plano, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout arriba = vertical();
        banda = horizontal();
        banda.setGravity(Gravity.CENTER_VERTICAL);
        banda.setBackgroundColor(0xFF2E7D32);
        banda.setPadding(dp(12), dp(8), dp(12), dp(8));
        tFlecha = texto("↑", 46, true);
        banda.addView(tFlecha);
        LinearLayout col = vertical();
        col.setPadding(dp(12), 0, 0, 0);
        tDist = texto("—", 26, true);
        tFrase = texto("Preparando la ruta…", 17, false);
        col.addView(tDist);
        col.addView(tFrase);
        banda.addView(col, peso(1));
        Button menu = boton("☰", 0xFF1B5E20);
        menu.setTextSize(22);
        menu.setOnClickListener(v -> ajustes());
        banda.addView(menu, new LinearLayout.LayoutParams(dp(54), dp(54)));
        arriba.addView(banda);

        alerta = vertical();
        alerta.setBackgroundColor(0xFFC62828);
        alerta.setPadding(dp(12), dp(8), dp(12), dp(8));
        tEstado = texto("", 18, true);
        alerta.addView(tEstado);
        bVolver = boton("Volver con Google Maps al punto", 0xFF8E0000);
        bVolver.setOnClickListener(v -> volverConGoogle());
        alerta.addView(bVolver, ancho(52));
        alerta.setVisibility(View.GONE);
        arriba.addView(alerta);
        raiz.addView(arriba, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        tGlorieta = texto("", 120, true);
        tGlorieta.setGravity(Gravity.CENTER);
        tGlorieta.setTextColor(0xFF00E676);
        tGlorieta.setShadowLayer(12, 0, 0, Color.BLACK);
        tGlorieta.setVisibility(View.GONE);
        raiz.addView(tGlorieta, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        LinearLayout abajo = horizontal();
        abajo.setPadding(dp(8), dp(6), dp(8), dp(8));
        tVel = texto("0 km/h", 20, true);
        tVel.setGravity(Gravity.CENTER);
        tVel.setBackgroundColor(0xFF0F1A26);
        abajo.addView(tVel, peso(1));
        tFalta = texto("", 18, true);
        tFalta.setGravity(Gravity.CENTER);
        tFalta.setBackgroundColor(0xFF0F1A26);
        LinearLayout.LayoutParams lf = peso(1.6f);
        lf.leftMargin = dp(6);
        abajo.addView(tFalta, lf);
        Button par = boton("🪞\nParabrisas", 0xFF37474F);
        par.setTextSize(11);
        par.setOnClickListener(v -> cambiarParabrisas());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(86), dp(56));
        lp.leftMargin = dp(6);
        abajo.addView(par, lp);
        raiz.addView(abajo, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        titilo = new View(this);
        titilo.setBackgroundColor(0xFFFFEB3B);
        titilo.setAlpha(0f);
        titilo.setClickable(false);
        raiz.addView(titilo, new FrameLayout.LayoutParams(-1, -1));

        setContentView(raiz);
    }

    private TextView texto(String s, float tam, boolean negrita) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tam);
        t.setTextColor(Color.WHITE);
        if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    // ---------------- la ruta ----------------
    private void prepararRuta() {
        tFrase.setText("Buscando dónde está…");
        LocationManager lm = getSystemService(LocationManager.class);
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this); } catch (SecurityException ignored) {}
        try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000, 0, this); } catch (Exception ignored) {}
        Location ultima = null;
        try {
            for (String pr : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(pr);
                if (l != null && (ultima == null || l.getTime() > ultima.getTime())) ultima = l;
            }
        } catch (SecurityException ignored) {}
        final Location ini = ultima;
        new Thread(() -> {
            Location o = ini;
            long fin = System.currentTimeMillis() + 15000;
            while ((o == null || System.currentTimeMillis() - o.getTime() > 120000) && System.currentTimeMillis() < fin) {
                if (ultimaPos != null) o = ultimaPos;
                try { Thread.sleep(400); } catch (InterruptedException ignored) {}
            }
            RutaFija lista = null;
            String error = null;
            if (o != null && hayInternet()) {
                try {
                    lista = RutaFija.bajar(this, o.getLatitude(), o.getLongitude(), dLat, dLon, dNombre, s -> h.post(() -> tFrase.setText(s)));
                } catch (Exception e) { error = e.getMessage(); }
            }
            if (lista == null) {
                RutaFija g = RutaFija.buscar(this, dLat, dLon);
                if (g != null) { lista = g; h.post(() -> aviso("Sin internet: uso la ruta guardada de " + new java.text.SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new java.util.Date(g.creada)))); }
            }
            final RutaFija fr = lista;
            final String fe = error;
            h.post(() -> {
                if (fr == null) {
                    new AlertDialog.Builder(this).setTitle("No se pudo sacar la ruta")
                            .setMessage((fe != null ? fe + "\n\n" : "") + "Necesita internet una vez para bajar la ruta y el plano de «" + dNombre + "». Después funciona sin internet.")
                            .setPositiveButton("Cerrar", (x, y) -> finish()).setCancelable(false).show();
                    return;
                }
                r = fr;
                plano.ruta = r;
                plano.armar();
                decir("Ruta fija lista. " + Math.round(r.distancia / 1000.0) + " kilómetros.", false);
                pintar();
            });
        }, "ruta").start();
    }

    private volatile Location ultimaPos;

    private boolean hayInternet() {
        try {
            android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
            android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return false; }
    }

    // ---------------- cada vez que llega la ubicación ----------------
    @Override
    public void onLocationChanged(Location l) {
        ultimaPos = l;
        if (r == null) return;
        if (LocationManager.NETWORK_PROVIDER.equals(l.getProvider()) && System.currentTimeMillis() - ultimaFix < 5000) return;
        long ahora = System.currentTimeMillis();
        if (LocationManager.GPS_PROVIDER.equals(l.getProvider())) ultimaFix = ahora;
        px = r.mx(l.getLongitude());
        py = r.my(l.getLatitude());
        hayPos = true;
        velocidad = l.hasSpeed() ? l.getSpeed() * 3.6 : 0;

        // dónde va en la ruta (solo hacia adelante, o un poquito atrás)
        int desde = Math.max(0, idx - 5), hasta = Math.min(r.rx.length - 1, idx + 400);
        double mejor = Double.MAX_VALUE; int mi = idx;
        for (int i = desde; i < hasta; i++) {
            double d = distSeg(px, py, r.rx[i], r.ry[i], r.rx[i + 1], r.ry[i + 1]);
            if (d < mejor) { mejor = d; mi = i; }
        }
        if (r.rx.length == 1) mejor = Math.hypot(px - r.rx[0], py - r.ry[0]);

        // rumbo: el de la moto si va andando; si no, el de la ruta
        if (l.hasBearing() && velocidad > 7) rumbo = l.getBearing();
        else if (mi + 1 < r.rx.length) rumbo = (float) Math.toDegrees(Math.atan2(r.rx[mi + 1] - r.rx[mi], r.ry[mi + 1] - r.ry[mi]));

        float prec = l.hasAccuracy() ? l.getAccuracy() : 20;
        if (!fuera) {
            if (mejor > Math.max(45, prec * 1.5)) {
                if (++fueraSeguidas >= 3) salirse();
            } else { fueraSeguidas = 0; idx = Math.max(idx, mi); }
        } else if (mejor < 25) volver(mi);

        // descansos (cuenta el tiempo andando)
        if (velocidad > 5) { movimientoMs += 1000; paradoDesde = 0; }
        else if (paradoDesde == 0) paradoDesde = ahora;
        else if (ahora - paradoDesde > 10 * 60000) { movimientoMs = 0; avisoDescanso = false; }
        int minDesc = sp.getInt("descansoMin", 120);
        if (minDesc > 0 && !avisoDescanso && movimientoMs >= minDesc * 60000L) descanso();

        if (!fuera) anunciar();
        pintar();
    }

    @Override public void onStatusChanged(String p, int s, Bundle e) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}

    private static double distSeg(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay;
        float l2 = dx * dx + dy * dy;
        float t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / l2));
        return Math.hypot(x - (ax + t * dx), y - (ay + t * dy));
    }

    // ---------------- avisos de giros ----------------
    private RutaFija.Paso siguiente() {
        for (int i = 0; i < r.pasos.size(); i++) {
            RutaFija.Paso p = r.pasos.get(i);
            if (p.idx > idx && RutaFija.anunciable(p)) return p;
        }
        return r.pasos.isEmpty() ? null : r.pasos.get(r.pasos.size() - 1);
    }

    private double faltaPara(RutaFija.Paso p) {
        double aqui = r.acum[Math.min(idx, r.acum.length - 1)];
        return Math.max(0, p.dist - aqui);
    }

    private void anunciar() {
        // ¿llegó?
        double alFinal = r.acum[r.acum.length - 1] - r.acum[Math.min(idx, r.acum.length - 1)];
        if (!llego && alFinal < 30) { llego = true; decir("Llegó a su destino, " + dNombre, true); return; }

        RutaFija.Paso p = siguiente();
        if (p == null) return;
        int n = r.pasos.indexOf(p);
        double d = faltaPara(p);
        double lejos = velocidad > 60 ? 800 : 300;
        int nivel = d < 25 ? 3 : d < 110 ? 2 : d < lejos ? 1 : 0;
        if (n != pasoAnunciado) { pasoAnunciado = n; nivelAnunciado = 0; }
        if (nivel > nivelAnunciado) {
            nivelAnunciado = nivel;
            String f = RutaFija.frase(p);
            if (nivel == 3) decir("Ahora, " + f, true);
            else decir("En " + metros(d) + ", " + f, true);
        }
        // glorieta: repite la salida mientras está dentro
        glorieta();
    }

    private void glorieta() {
        RutaFija.Paso dentro = null;
        for (int i = 0; i < r.pasos.size(); i++) {
            RutaFija.Paso p = r.pasos.get(i);
            if (!("roundabout".equals(p.tipo) || "rotary".equals(p.tipo))) continue;
            int sale = i + 1 < r.pasos.size() ? r.pasos.get(i + 1).idx : p.idx + 30;
            if (faltaPara(p) < 40 && idx < sale) { dentro = p; break; }
        }
        if (dentro == null) { tGlorieta.setVisibility(View.GONE); return; }
        int s = Math.max(1, dentro.salida);
        tGlorieta.setText(String.valueOf(s));
        tGlorieta.setVisibility(View.VISIBLE);
        long ahora = System.currentTimeMillis();
        if (ahora - ultimaGlorieta > 6000) { ultimaGlorieta = ahora; decir("Salida " + s + ". Salida " + s, true); }
    }

    private static String metros(double d) {
        if (d >= 1000) return String.format(Locale.US, "%.1f kilómetros", d / 1000.0).replace(".0 ", " ");
        return (Math.round(d / 10.0) * 10) + " metros";
    }

    // ---------------- si se sale: marca y obliga a regresar ----------------
    private void salirse() {
        fuera = true;
        fueraSeguidas = 0;
        int k = Math.min(idx, r.la.length - 1);
        salLat = r.la[k];
        salLon = r.lo[k];
        sp.edit().putString("ultimaSalida", salLat + "," + salLon + "," + System.currentTimeMillis()).apply();
        decir("Se salió de la ruta. Regrese al punto marcado.", true);
        alerta.setVisibility(View.VISIBLE);
        banda.setBackgroundColor(0xFFC62828);
    }

    private void volver(int mi) {
        fuera = false;
        idx = Math.max(idx, mi);
        alerta.setVisibility(View.GONE);
        banda.setBackgroundColor(0xFF2E7D32);
        decir("De nuevo en la ruta", true);
    }

    private void volverConGoogle() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(String.format(Locale.US, "google.navigation:q=%.6f,%.6f&mode=d", salLat, salLon))).setPackage("com.google.android.apps.maps"));
        } catch (Exception e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(String.format(Locale.US, "geo:0,0?q=%.6f,%.6f(Donde me salí)", salLat, salLon)))); }
            catch (Exception ignored) { aviso("No hay Google Maps"); }
        }
    }

    // ---------------- descansos ----------------
    private void descanso() {
        avisoDescanso = true;
        RutaFija.Sitio mejor = null; double md = Double.MAX_VALUE;
        for (RutaFija.Sitio s : r.sitios) {
            if (!("gasolinera".equals(s.clase) || "comedero".equals(s.clase))) continue;
            // que quede adelante y cerca de la ruta
            int ki = Math.min(r.rx.length - 1, idx + 1);
            double frente = (s.x - px) * Math.sin(Math.toRadians(rumbo)) + (s.y - py) * Math.cos(Math.toRadians(rumbo));
            double d = Math.hypot(s.x - px, s.y - py);
            if (frente > 0 && d < md && d < 25000) { md = d; mejor = s; }
            if (ki < 0) break;
        }
        String donde = mejor == null ? "" : " Más adelante: " + (mejor.nombre.isEmpty() ? (mejor.clase.equals("gasolinera") ? "una gasolinera" : "un comedero") : mejor.nombre) + ", a " + metros(md) + ".";
        decir("Hora de descansar." + donde, true);
        new AlertDialog.Builder(this).setTitle("☕ Hora de descansar")
                .setMessage("Lleva andando " + (movimientoMs / 60000) + " minutos." + donde)
                .setPositiveButton("Ya descansé", (x, y) -> { movimientoMs = 0; avisoDescanso = false; })
                .setNegativeButton("Después", (x, y) -> { movimientoMs = Math.max(0, movimientoMs - 20 * 60000L); avisoDescanso = false; })
                .show();
    }

    // ---------------- voz, pitido, titilar ----------------
    private void decir(String s, boolean importante) {
        if (sp.getBoolean("voz", true) && ttsListo) tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "chp" + System.nanoTime());
        if (importante && sp.getBoolean("pito", false) && pito != null) pito.startTone(ToneGenerator.TONE_PROP_BEEP2, 400);
        if (importante && sp.getBoolean("titilar", false)) titilar();
    }

    private void titilar() {
        for (int k = 0; k < 6; k++) {
            final float a = k % 2 == 0 ? 0.85f : 0f;
            h.postDelayed(() -> titilo.setAlpha(a), 180L * k);
        }
        h.postDelayed(() -> titilo.setAlpha(0f), 180L * 6);
    }

    // ---------------- pintar ----------------
    private void pintar() {
        if (r == null) return;
        RutaFija.Paso p = siguiente();
        if (fuera) {
            double d = RutaFija.distancia(ultimaPos == null ? salLat : ultimaPos.getLatitude(), ultimaPos == null ? salLon : ultimaPos.getLongitude(), salLat, salLon);
            float sx = r.mx(salLon) - px, sy = r.my(salLat) - py;
            float ang = (float) Math.toDegrees(Math.atan2(sx, sy)) - rumbo;
            tFlecha.setText("⬆");
            tFlecha.setRotation(ang);
            tDist.setText(metros(d));
            tFrase.setText("Regrese al punto donde se salió");
            tEstado.setText("⚠ Se salió de la ruta. ChpGPS no busca otro camino: regrese al punto marcado (" + metros(d) + ").");
        } else if (p != null) {
            tFlecha.setRotation(0);
            tFlecha.setText(RutaFija.flecha(p));
            tDist.setText(metros(faltaPara(p)));
            tFrase.setText(RutaFija.frase(p));
        }
        tVel.setText(Math.round(velocidad) + "\nkm/h");
        double falta = r.acum[r.acum.length - 1] - r.acum[Math.min(idx, r.acum.length - 1)];
        double vel = r.duracion > 0 ? r.distancia / r.duracion : 8;
        int min = (int) Math.round(falta / vel / 60.0);
        tFalta.setText((min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min") + "\n" + String.format(Locale.US, "%.1f km", falta / 1000.0));
        plano.invalidate();
    }

    private void cambiarParabrisas() {
        parabrisas = !parabrisas;
        // Reflejado en el vidrio se ve al derecho: se voltea de arriba a abajo
        raiz.setScaleY(parabrisas ? -1f : 1f);
        plano.hud = parabrisas;
        raiz.setBackgroundColor(parabrisas ? Color.BLACK : 0xFF1F2D3D);
        if (parabrisas) aviso("Modo parabrisas: ponga el celular acostado bajo el vidrio. Toque 🪞 para volver.");
        plano.invalidate();
    }

    // ---------------- ☰ ajustes ----------------
    private void ajustes() {
        String[] op = {"🔊 Voz en español", "📣 Pitido", "⚡ Pantalla titilante"};
        String[] k = {"voz", "pito", "titilar"};
        boolean[] v = {sp.getBoolean("voz", true), sp.getBoolean("pito", false), sp.getBoolean("titilar", false)};
        new AlertDialog.Builder(this).setTitle("☰ Avisos (sin nada marcado = sin sonido)")
                .setMultiChoiceItems(op, v, (d, i, s) -> sp.edit().putBoolean(k[i], s).apply())
                .setPositiveButton("Descansos", (d, w) -> descansos())
                .setNeutralButton("Sitios", (d, w) -> sitiosAjuste())
                .setNegativeButton("Listo", null).show();
    }

    private void descansos() {
        String[] op = {"Apagado", "Cada 1 hora", "Cada 1½ horas", "Cada 2 horas", "Cada 3 horas"};
        int[] min = {0, 60, 90, 120, 180};
        int act = sp.getInt("descansoMin", 120), sel = 3;
        for (int i = 0; i < min.length; i++) if (min[i] == act) sel = i;
        new AlertDialog.Builder(this).setTitle("☕ Descansos en el viaje")
                .setSingleChoiceItems(op, sel, (d, i) -> { sp.edit().putInt("descansoMin", min[i]).apply(); d.dismiss(); })
                .show();
    }

    static final String[] CLASES = {"gasolinera", "banco", "hospital", "comedero", "drogueria", "taller", "peaje", "policia", "hotel"};

    private void sitiosAjuste() {
        String[] op = new String[CLASES.length];
        boolean[] v = new boolean[CLASES.length];
        for (int i = 0; i < CLASES.length; i++) { op[i] = RutaFija.icono(CLASES[i]) + " " + CLASES[i]; v[i] = sp.getBoolean("ver_" + CLASES[i], true); }
        new AlertDialog.Builder(this).setTitle("Sitios que se ven en el plano")
                .setMultiChoiceItems(op, v, (d, i, s) -> { sp.edit().putBoolean("ver_" + CLASES[i], s).apply(); plano.invalidate(); })
                .setPositiveButton("Listo", null).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { getSystemService(LocationManager.class).removeUpdates(this); } catch (Exception ignored) {}
        if (tts != null) tts.shutdown();
        if (pito != null) pito.release();
        h.removeCallbacksAndMessages(null);
    }

    // =====================================================================
    /** El plano sencillo: calles con su nombre, la ruta fija, los sitios y los barrios. Gira con la moto. */
    private class Plano extends View {
        RutaFija ruta;
        boolean hud;
        private final Paint pCalle = new Paint(Paint.ANTI_ALIAS_FLAG), pPrinc = new Paint(Paint.ANTI_ALIAS_FLAG),
                pRuta = new Paint(Paint.ANTI_ALIAS_FLAG), pTxt = new Paint(Paint.ANTI_ALIAS_FLAG),
                pBarrio = new Paint(Paint.ANTI_ALIAS_FLAG), pIcon = new Paint(Paint.ANTI_ALIAS_FLAG),
                pYo = new Paint(Paint.ANTI_ALIAS_FLAG), pSal = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path pathRuta;
        private Path[] paths;
        private float escala = 0.9f;   // pixeles por metro
        private final Matrix m = new Matrix();
        private final float[] pt = new float[2];

        Plano(Context c) {
            super(c);
            pCalle.setStyle(Paint.Style.STROKE); pCalle.setColor(0xFF4A5D73); pCalle.setStrokeCap(Paint.Cap.ROUND); pCalle.setStrokeJoin(Paint.Join.ROUND);
            pPrinc.setStyle(Paint.Style.STROKE); pPrinc.setColor(0xFF7A8CA3); pPrinc.setStrokeCap(Paint.Cap.ROUND); pPrinc.setStrokeJoin(Paint.Join.ROUND);
            pRuta.setStyle(Paint.Style.STROKE); pRuta.setColor(0xFF00D0FF); pRuta.setStrokeCap(Paint.Cap.ROUND); pRuta.setStrokeJoin(Paint.Join.ROUND);
            pTxt.setColor(Color.WHITE); pTxt.setTextSize(Util.dp(c, 13)); pTxt.setShadowLayer(4, 0, 0, Color.BLACK);
            pBarrio.setColor(0xFFFFD54F); pBarrio.setTextSize(Util.dp(c, 20)); pBarrio.setTypeface(Typeface.DEFAULT_BOLD); pBarrio.setShadowLayer(6, 0, 0, Color.BLACK); pBarrio.setTextAlign(Paint.Align.CENTER);
            pIcon.setTextSize(Util.dp(c, 20)); pIcon.setTextAlign(Paint.Align.CENTER);
            pYo.setColor(Color.WHITE);
            pSal.setColor(0xFFFF1744);
        }

        void armar() {
            paths = new Path[ruta.vias.size()];
            for (int i = 0; i < paths.length; i++) {
                float[] xy = ruta.vias.get(i).xy;
                Path p = new Path();
                for (int k = 0; k + 1 < xy.length; k += 2) { if (k == 0) p.moveTo(xy[k], -xy[k + 1]); else p.lineTo(xy[k], -xy[k + 1]); }
                paths[i] = p;
            }
            pathRuta = new Path();
            for (int k = 0; k < ruta.rx.length; k++) { if (k == 0) pathRuta.moveTo(ruta.rx[k], -ruta.ry[k]); else pathRuta.lineTo(ruta.rx[k], -ruta.ry[k]); }
        }

        private float zoomInicial;

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            // dos dedos: acercar / alejar
            if (e.getPointerCount() == 2) {
                float d = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                if (e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) zoomInicial = d / escala;
                else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && zoomInicial > 0) { escala = Math.max(0.08f, Math.min(4f, d / zoomInicial)); invalidate(); }
                return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_UP && ruta != null) tocarSitio(e.getX(), e.getY());
            return true;
        }

        private void tocarSitio(float x, float y) {
            Matrix inv = new Matrix();
            m.invert(inv);
            RutaFija.Sitio mejor = null; float md = Util.dp(getContext(), 28);
            for (RutaFija.Sitio s : ruta.sitios) {
                pt[0] = s.x; pt[1] = -s.y;
                m.mapPoints(pt);
                float d = (float) Math.hypot(pt[0] - x, pt[1] - y);
                if (d < md) { md = d; mejor = s; }
            }
            if (mejor == null) return;
            final RutaFija.Sitio s = mejor;
            new AlertDialog.Builder(getContext()).setTitle(RutaFija.icono(s.clase) + " " + (s.nombre.isEmpty() ? s.clase : s.nombre))
                    .setMessage("¿Ir a este sitio? Se saca una ruta fija nueva hasta aquí (necesita internet).")
                    .setPositiveButton("Ir aquí", (d, w) -> {
                        startActivity(new Intent(getContext(), NavegarActivity.class).putExtra("lat", s.lat).putExtra("lon", s.lon)
                                .putExtra("nombre", s.nombre.isEmpty() ? s.clase : s.nombre));
                        finish();
                    })
                    .setNegativeButton("Cerrar", null).show();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (ruta == null || paths == null) return;
            float w = getWidth(), hh = getHeight();
            float cx = hayPos ? px : ruta.rx[0], cy = hayPos ? py : ruta.ry[0];
            m.reset();
            m.postTranslate(-cx, cy);              // y hacia arriba = norte
            m.postRotate(-rumbo);                  // el frente de la moto hacia arriba
            m.postScale(escala, escala);
            m.postTranslate(w / 2f, hh * 0.66f);

            if (hud) {   // parabrisas: solo la ruta, gruesa y clara
                c.save(); c.concat(m);
                pRuta.setStrokeWidth(Util.dp(getContext(), 14) / escala);
                c.drawPath(pathRuta, pRuta);
                c.restore();
                dibujarYo(c, w / 2f, hh * 0.66f);
                return;
            }

            float radio = Math.max(w, hh) / escala;
            c.save();
            c.concat(m);
            for (int i = 0; i < paths.length; i++) {
                RutaFija.Via v = ruta.vias.get(i);
                if (v.maxx < cx - radio || v.minx > cx + radio || v.maxy < cy - radio || v.miny > cy + radio) continue;
                boolean grande = v.tipo.startsWith("motorway") || v.tipo.startsWith("trunk") || v.tipo.startsWith("primary") || v.tipo.startsWith("secondary");
                Paint p = grande ? pPrinc : pCalle;
                p.setStrokeWidth(Util.dp(getContext(), grande ? 9 : 6) / escala);
                c.drawPath(paths[i], p);
            }
            pRuta.setStrokeWidth(Util.dp(getContext(), 8) / escala);
            c.drawPath(pathRuta, pRuta);
            c.restore();

            // nombres de calles (derechos, no giran)
            if (escala > 0.35f) for (RutaFija.Via v : ruta.vias) {
                if (v.nombre.isEmpty() || v.xy.length < 4) continue;
                int mid = (v.xy.length / 4) * 2;
                float vx = v.xy[mid], vy = v.xy[mid + 1];
                if (Math.abs(vx - cx) > radio || Math.abs(vy - cy) > radio) continue;
                pt[0] = vx; pt[1] = -vy; m.mapPoints(pt);
                c.drawText(v.nombre, pt[0] + 6, pt[1], pTxt);
            }
            // barrios
            for (RutaFija.Sitio b : ruta.barrios) {
                if (Math.abs(b.x - cx) > radio * 1.5 || Math.abs(b.y - cy) > radio * 1.5) continue;
                pt[0] = b.x; pt[1] = -b.y; m.mapPoints(pt);
                c.drawText(b.nombre, pt[0], pt[1], pBarrio);
            }
            // sitios importantes
            for (RutaFija.Sitio s : ruta.sitios) {
                if (!sp.getBoolean("ver_" + s.clase, true)) continue;
                if (Math.abs(s.x - cx) > radio || Math.abs(s.y - cy) > radio) continue;
                pt[0] = s.x; pt[1] = -s.y; m.mapPoints(pt);
                c.drawText(RutaFija.icono(s.clase), pt[0], pt[1], pIcon);
                if (escala > 0.5f && !s.nombre.isEmpty()) c.drawText(s.nombre, pt[0] + Util.dp(getContext(), 12), pt[1] - Util.dp(getContext(), 4), pTxt);
            }
            // el punto donde se salió
            if (fuera) {
                pt[0] = ruta.mx(salLon); pt[1] = -ruta.my(salLat); m.mapPoints(pt);
                c.drawCircle(pt[0], pt[1], Util.dp(getContext(), 12), pSal);
                c.drawText("Aquí se salió", pt[0] + Util.dp(getContext(), 14), pt[1], pTxt);
            }
            dibujarYo(c, w / 2f, hh * 0.66f);
        }

        private void dibujarYo(Canvas c, float x, float y) {
            float s = Util.dp(getContext(), 14);
            c.drawCircle(x, y, s, pYo);
            Path f = new Path();
            f.moveTo(x, y - s * 0.8f); f.lineTo(x + s * 0.6f, y + s * 0.6f); f.lineTo(x, y + s * 0.25f); f.lineTo(x - s * 0.6f, y + s * 0.6f); f.close();
            Paint a = new Paint(Paint.ANTI_ALIAS_FLAG);
            a.setColor(0xFF1565C0);
            c.drawPath(f, a);
        }
    }
}
