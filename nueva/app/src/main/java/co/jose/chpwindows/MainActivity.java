package co.jose.chpwindows;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * ChpWindows v1.2 — escritorio propio tipo PC (liviano como Linux, cómodo como Windows, bonito como Apple).
 * Muestra el escritorio (escritorio.html) con Explorador, Papelera y Actualizar en ventanas,
 * abre cada app separada a pantalla completa, y hace de touchpad/teclado para otro aparato.
 */
public class MainActivity extends Activity {

    static final String BASE = "MiBarra/ChpWindows";
    static final int ARCHIVO = 7;

    WebView web;
    final Handler ui = new Handler(Looper.getMainLooper());
    ValueCallback<Uri[]> archivoCb;

    // ------------------------------------------------------------ touchpad (este aparato manda)

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ClaudeActivity.vigilarFallas(this);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        WebView.setWebContentsDebuggingEnabled(true); web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B2A55"));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Chp(), "Chp");
        Instalador.oyente = (pk, t, cod) -> js("window.estadoApp&&estadoApp(" + JSONObject.quote(pk == null ? "" : pk) + "," + JSONObject.quote(t) + "," + cod + ")");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (archivoCb != null) archivoCb.onReceiveValue(null);
                archivoCb = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, ARCHIVO);
                    return true;
                } catch (Exception e) {
                    archivoCb = null;
                    aviso("No se pudo abrir: " + e.getMessage());
                    return false;
                }
            }
        });
        web.loadUrl("file:///android_asset/escritorio.html");
        pantallaCompleta();
    }

    /** Aprovecha el 100 % de la pantalla: esconde las barras de Android (se sacan deslizando del borde). */
    void pantallaCompleta() {
        boolean completa = CursorService.prefs(this).getBoolean("completa", true);
        if (Build.VERSION.SDK_INT < 30) {   // celulares viejitos
            getWindow().getDecorView().setSystemUiVisibility(completa
                    ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    : View.SYSTEM_UI_FLAG_VISIBLE);
            return;
        }
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        if (completa) {
            c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            c.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
        }
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) pantallaCompleta(); }

    @Override
    protected void onResume() {
        super.onResume();
        js("window.alVolver&&alVolver()");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != ARCHIVO || archivoCb == null) return;
        Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                out = new Uri[n];
                for (int k = 0; k < n; k++) out[k] = data.getClipData().getItemAt(k).getUri();
            } else if (data.getData() != null) out = new Uri[]{data.getData()};
        }
        archivoCb.onReceiveValue(out);
        archivoCb = null;
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.atras&&atras()", v -> {
            if (!"true".equals(v) && !esInicio()) moveTaskToBack(true);   // se minimiza, no se cierra
        });
    }

    @Override
    protected void onDestroy() {
        desconectar();
        Instalador.oyente = null;
        hiloVer.shutdownNow(); hiloMini.shutdownNow(); hiloCambios.shutdown();   // lo que se esté copiando termina
        super.onDestroy();
    }

    void js(String c) { ui.post(() -> { if (web != null) web.evaluateJavascript(c, null); }); }
    void aviso(String m) { ui.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    ComponentName alias() { return new ComponentName(this, getPackageName() + ".Inicio"); }

    boolean esInicio() {
        return getPackageManager().getComponentEnabledSetting(alias()) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    // ------------------------------------------------------------ apps del aparato

    String iconoB64(Drawable d) {
        try {
            int t = 96;
            Bitmap bm = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, t, t);
            d.draw(c);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP, 80, bo);   // lo más liviano sin perder calidad
            bm.recycle();
            return "data:image/webp;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    void cargarApps() {
        new Thread(() -> {
            try {
                PackageManager pm = getPackageManager();
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> l = pm.queryIntentActivities(i, 0);
                JSONArray a = new JSONArray();
                Set<String> vistos = new HashSet<>();
                for (ResolveInfo r : l) {
                    String pk = r.activityInfo.packageName;
                    if (pk.equals(getPackageName()) || !vistos.add(pk)) continue;
                    JSONObject o = new JSONObject();
                    o.put("n", r.loadLabel(pm).toString());
                    o.put("p", pk);
                    o.put("i", iconoB64(r.loadIcon(pm)));
                    a.put(o);
                }
                js("recibirApps(" + JSONObject.quote(a.toString()) + ")");
            } catch (Exception e) {
                js("recibirApps('[]')");
            }
        }, "chpw-apps").start();
    }

    // ------------------------------------------------------------ mandar órdenes (touchpad)

    void buscarAparatos() {
        new Thread(() -> {
            JSONArray hallados = new JSONArray();
            Set<String> ya = new HashSet<>();
            WifiManager.MulticastLock candado = null;
            try {
                WifiManager w = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                candado = w.createMulticastLock("chpwindows-buscar");
                candado.acquire();
            } catch (Exception ignored) { }
            try (DatagramSocket s = new DatagramSocket()) {
                s.setBroadcast(true);
                s.setSoTimeout(400);
                byte[] q = "CHPW?".getBytes(StandardCharsets.UTF_8);
                Set<InetAddress> destinos = new HashSet<>();
                destinos.add(InetAddress.getByName("255.255.255.255"));
                for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!ni.isUp() || ni.isLoopback()) continue;
                    for (InterfaceAddress ia : ni.getInterfaceAddresses())
                        if (ia.getBroadcast() != null) destinos.add(ia.getBroadcast());
                }
                String yo = miIp();
                long fin = System.currentTimeMillis() + 2500;
                int vuelta = 0;
                while (System.currentTimeMillis() < fin) {
                    if (vuelta++ % 3 == 0)
                        for (InetAddress d : destinos)
                            try { s.send(new DatagramPacket(q, q.length, d, CursorService.PUERTO_BUSCAR)); } catch (Exception ignored) { }
                    try {
                        byte[] b = new byte[256];
                        DatagramPacket p = new DatagramPacket(b, b.length);
                        s.receive(p);
                        String t = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                        String ip = p.getAddress().getHostAddress();
                        if (t.startsWith("CHPW|") && !ip.equals(yo) && ya.add(ip)) {
                            String[] x = t.split("\\|");
                            JSONObject o = new JSONObject();
                            o.put("ip", ip);
                            o.put("n", x.length > 1 ? x[1] : ip);
                            o.put("t", x.length > 2 ? x[2] : "");
                            int num = 1;
                            try { num = Integer.parseInt(x.length > 3 ? x[3] : "1"); } catch (Exception ignored) { }
                            o.put("num", num);
                            hallados.put(o);
                        }
                    } catch (Exception ignored) { }
                }
            } catch (Exception ignored) { }
            try { if (candado != null) candado.release(); } catch (Exception ignored) { }
            js("aparatosHallados(" + JSONObject.quote(hallados.toString()) + ")");
        }, "chpw-buscar").start();
    }

    /** Una conexión con una pantalla (Motorola 1, Motorola 2, portátil…). */
    class Pantalla {
        final String ip, nombre; final int num;
        volatile Socket s;
        final LinkedBlockingQueue<String> cola = new LinkedBlockingQueue<>();
        Pantalla(String ip, String nombre, int num) { this.ip = ip; this.nombre = nombre; this.num = num; }
    }

    final java.util.concurrent.CopyOnWriteArrayList<Pantalla> pantallas = new java.util.concurrent.CopyOnWriteArrayList<>();
    volatile Pantalla activa;

    Pantalla buscarPantalla(String ip) { for (Pantalla p : pantallas) if (p.ip.equals(ip)) return p; return null; }

    void conectar(String ip, String nombre, int num) {
        if (buscarPantalla(ip) != null) return;
        Pantalla p = new Pantalla(ip, nombre, num);
        pantallas.add(p);
        pantallas.sort((x, y) -> Integer.compare(x.num, y.num));
        new Thread(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(ip, CursorService.PUERTO_ORDENES), 4000);
                s.setTcpNoDelay(true);
                p.s = s;
                if (activa == null) { activa = p; p.cola.offer("P centro 0.5"); }
                new Thread(() -> mandar(p), "chpw-mandar").start();
                new Thread(() -> escuchar(p), "chpw-escuchar").start();
                avisarEstado();
            } catch (Exception e) {
                pantallas.remove(p);
                js("noConecto(" + JSONObject.quote(nombre) + ")");
                avisarEstado();
            }
        }, "chpw-conectar").start();
    }

    void mandar(Pantalla p) {
        Socket s = p.s;
        try {
            OutputStream os = s.getOutputStream();
            while (pantallas.contains(p) && !s.isClosed()) {
                String l = p.cola.poll(5, java.util.concurrent.TimeUnit.SECONDS);
                if (l == null) l = "H";   // «sigo aquí» cada 5 s
                StringBuilder sb = new StringBuilder(l).append('\n');
                String mas;
                while ((mas = p.cola.poll()) != null) sb.append(mas).append('\n');   // junta lo pendiente: más fluido
                os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } catch (Exception e) { soltar(p); }
    }

    /** La pantalla avisa «la flecha llegó al borde»: se pasa a la de al lado. */
    void escuchar(Pantalla p) {
        try {
            java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(p.s.getInputStream(), StandardCharsets.UTF_8));
            String l;
            while ((l = in.readLine()) != null) {
                String[] x = l.trim().split(" ");
                if (x.length >= 3 && x[0].equals("E") && p == activa) {
                    int i = pantallas.indexOf(p) + (x[1].equals("der") ? 1 : -1);
                    if (i >= 0 && i < pantallas.size()) pasarA(pantallas.get(i), x[1].equals("der") ? "izq" : "der", x[2]);
                }
            }
        } catch (Exception ignored) { }
        soltar(p);
    }

    void pasarA(Pantalla nueva, String lado, String alto) {
        Pantalla vieja = activa;
        if (nueva == vieja || nueva.s == null) return;
        if (vieja != null) vieja.cola.offer("X");
        activa = nueva;
        nueva.cola.offer("P " + lado + " " + alto);
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createOneShot(25, 120)); else v.vibrate(25);
        } catch (Exception ignored) { }
        avisarEstado();
    }

    void soltar(Pantalla p) {
        if (!pantallas.remove(p)) return;
        try { if (p.s != null) p.s.close(); } catch (Exception ignored) { }
        if (activa == p) activa = pantallas.isEmpty() ? null : pantallas.get(0);
        avisarEstado();
    }

    void desconectar() {
        for (Pantalla p : pantallas) soltar(p);
        activa = null;
        avisarEstado();
    }

    void avisarEstado() {
        try {
            JSONArray a = new JSONArray();
            for (Pantalla p : pantallas) {
                JSONObject o = new JSONObject();
                o.put("ip", p.ip); o.put("n", p.nombre); o.put("num", p.num); o.put("activa", p == activa); o.put("lista", p.s != null);
                a.put(o);
            }
            js("estadoPantallas(" + JSONObject.quote(a.toString()) + ")");
        } catch (Exception ignored) { }
    }

    static String miIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof java.net.Inet4Address) return a.getHostAddress();
            }
        } catch (Exception ignored) { }
        return "";
    }

    // ------------------------------------------------------------ puente del escritorio

    class Chp {
        @JavascriptInterface public String version() { return ClaudeActivity.version(MainActivity.this); }
        @JavascriptInterface public void apps() { cargarApps(); }

        @JavascriptInterface public boolean abrirApp(String pk) {
            try {
                Intent i = getPackageManager().getLaunchIntentForPackage(pk);
                if (i == null) return false;
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ui.post(() -> startActivity(i));
                return true;
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface public boolean instalada(String pk) {
            try { getPackageManager().getPackageInfo(pk, 0); return true; } catch (Exception e) { return false; }
        }

        @JavascriptInterface public void ajustesApp(String pk) {
            ui.post(() -> { try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pk))); } catch (Exception ignored) { } });
        }

        @JavascriptInterface public void claude(String asunto, String mensaje) {
            if (Build.VERSION.SDK_INT < 29) { aviso("El botón Claude funciona desde Android 10. En este celular use ChpWindows como touchpad."); return; }
            ui.post(() -> startActivity(new Intent(MainActivity.this, ClaudeActivity.class)
                    .putExtra("asunto", asunto).putExtra("mensaje", mensaje)));
        }

        @JavascriptInterface public void escaner() {
            if (Build.VERSION.SDK_INT < 29) { aviso("El escáner funciona desde Android 10."); return; }
            ui.post(() -> startActivity(new Intent(MainActivity.this, ClaudeActivity.class)
                    .putExtra("escaner", true).putExtra("asunto", "Escaneo para ChpWindows")));
        }

        @JavascriptInterface public void minimizar() { ui.post(() -> moveTaskToBack(true)); }
        @JavascriptInterface public void cerrar() { ui.post(() -> { desconectar(); finishAndRemoveTask(); }); }
        @JavascriptInterface public void vibrar() {
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createOneShot(15, 60)); else v.vibrate(15);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface public void pantallaCompleta(boolean si) {
            CursorService.prefs(MainActivity.this).edit().putBoolean("completa", si).apply();
            ui.post(MainActivity.this::pantallaCompleta);
        }

        // pantalla de inicio
        @JavascriptInterface public boolean esInicio() { return MainActivity.this.esInicio(); }
        @JavascriptInterface public void usarComoInicio(boolean si) {
            getPackageManager().setComponentEnabledSetting(alias(),
                    si ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            if (si) ui.postDelayed(() -> { try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); } catch (Exception ignored) { } }, 400);
        }

        // este aparato RECIBE el touchpad (tablet, Motorola…)
        @JavascriptInterface public boolean permisoFlecha() { return CursorService.activo(); }
        @JavascriptInterface public void abrirPermisoFlecha() {
            ui.post(() -> { try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { } });
        }
        // v1.1: el ⋮ (mouse en pantalla y mini teclados)
        @JavascriptInterface public boolean menuFlotante() { return CursorService.abrirMenuFlotante(); }
        @JavascriptInterface public boolean puntico() { return CursorService.prefs(MainActivity.this).getBoolean("puntico", true); }
        @JavascriptInterface public void ponerPuntico(boolean si) { CursorService.puntico(MainActivity.this, si); }
        @JavascriptInterface public boolean recibiendo() { return CursorService.recibiendo(); }
        @JavascriptInterface public void recibir(boolean si) { CursorService.cambiar(MainActivity.this, si); }
        @JavascriptInterface public String quienManeja() { return CursorService.quien(); }
        @JavascriptInterface public String miIp() { return MainActivity.miIp(); }
        @JavascriptInterface public String nombreAparato() {
            return CursorService.prefs(MainActivity.this).getString("nombre", android.os.Build.MODEL);
        }
        @JavascriptInterface public void ponerNombre(String n) {
            CursorService.prefs(MainActivity.this).edit().putString("nombre", n).apply();
        }

        // este aparato MANDA (es el touchpad y teclado)
        @JavascriptInterface public void buscar() { buscarAparatos(); }
        @JavascriptInterface public void conectar(String ip, String nombre, int num) { MainActivity.this.conectar(ip, nombre, num); }
        @JavascriptInterface public void desconectar() { MainActivity.this.desconectar(); }
        @JavascriptInterface public void estado() { avisarEstado(); }
        @JavascriptInterface public void usar(String ip) { Pantalla p = buscarPantalla(ip); if (p != null) pasarA(p, "centro", "0.5"); }
        @JavascriptInterface public void orden(String l) { Pantalla p = activa; if (p != null) p.cola.offer(l); }
        @JavascriptInterface public void texto(String t) {
            Pantalla p = activa;
            if (p != null) p.cola.offer("T " + Base64.encodeToString(t.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        }
        // este aparato es pantalla número N (1 = principal, 2 = monitor 2…)
        @JavascriptInterface public int numeroPantalla() { return CursorService.prefs(MainActivity.this).getInt("numero", 1); }
        @JavascriptInterface public void ponerNumeroPantalla(int n) { CursorService.prefs(MainActivity.this).edit().putInt("numero", n).apply(); }
        @JavascriptInterface public int android() { return Build.VERSION.SDK_INT; }

        /** Guarda en Descargas sin pedir permiso (para el rescate de trabajos). */
        @JavascriptInterface public String guardar(String sub, String name, String b64, String mime) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT < 29) {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), sub);
                    if (!dir.exists()) dir.mkdirs();
                    try (FileOutputStream fo = new FileOutputStream(new File(dir, name))) { fo.write(data); }
                    return "Descargas/" + sub + "/" + name;
                }
                String rel = Environment.DIRECTORY_DOWNLOADS + "/" + sub + "/";
                Uri uri = null;
                OutputStream os = null;
                Cursor q = getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.MediaColumns._ID},
                        MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                        new String[]{name, rel}, null);
                if (q != null) {
                    if (q.moveToFirst()) {
                        Uri old = android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, q.getLong(0));
                        try { os = getContentResolver().openOutputStream(old, "wt"); uri = old; } catch (Exception ignored) { os = null; }
                    }
                    q.close();
                }
                if (os == null) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
                    uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) return "ERROR: sin permiso de Descargas";
                    os = getContentResolver().openOutputStream(uri);
                }
                os.write(data);
                os.close();
                String real = name;
                Cursor c = getContentResolver().query(uri, new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null);
                if (c != null) { if (c.moveToFirst()) real = c.getString(0); c.close(); }
                return "Descargas/" + sub + "/" + real;
            } catch (Exception e) {
                return "ERROR: " + e.getMessage();
            }
        }


        // ------------------------------------------------ v1.2: carpetas
        /** Pide algo del Explorador; la respuesta llega a responde(id, …). */
        @JavascriptInterface public void archivos(int id, String op, String datos) {
            java.util.concurrent.ExecutorService cola = op.equals("mini") ? hiloMini : op.equals("copiar") || op.equals("mover") || op.equals("eliminar") || op.equals("restaurar") || op.equals("vaciar") || op.equals("devolver") ? hiloCambios : hiloVer;
            final Archivos ar = cola == hiloCambios ? cambios : op.equals("buscar") || op.equals("propiedades") ? busca : new Archivos(MainActivity.this);
            cola.execute(() -> {
                JSONObject r;
                try { r = ar.hacer(op, new JSONObject(datos), (t, pct) -> js("avance(" + id + "," + JSONObject.quote(t) + "," + pct + ")")); }
                catch (Throwable e) { r = new JSONObject(); try { r.put("error", e.getMessage() == null ? "No se pudo" : e.getMessage()); } catch (Exception ignored) { } }
                js("responde(" + id + "," + JSONObject.quote(r.toString()) + ")");
            });
        }
        @JavascriptInterface public void cancelarArchivos(boolean cambio) { (cambio ? cambios : busca).cancelar = true; }

        @JavascriptInterface public boolean permisoArchivos() { return MainActivity.this.permisoArchivos(); }
        @JavascriptInterface public void pedirArchivos() {
            ui.post(() -> {
                if (Build.VERSION.SDK_INT < 30) { requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 9); return; }
                try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception ignored) { aviso("Android no abrió ese permiso"); } }
            });
        }

        /** Abre un archivo en su app. preferida = paquete de la app Chp que le toca; vacío = que él escoja. */
        @JavascriptInterface public String abrirArchivo(String ruta, String preferida, boolean escoger) {
            File f = new File(ruta);
            if (!f.isFile()) return "Ese archivo ya no está";
            Uri u = Proveedor.de(f);
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, Proveedor.tipo(f.getName()))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            i.setClipData(android.content.ClipData.newRawUri("", u));
            try {
                if (!escoger && !preferida.isEmpty() && instalada(preferida)) {
                    Intent k = new Intent(i).setPackage(preferida);
                    if (!getPackageManager().queryIntentActivities(k, 0).isEmpty()) { startActivity(k); return ""; }
                }
                if (escoger) i = Intent.createChooser(i, "Abrir con").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
                return "";
            } catch (Exception e) { return "No hay ninguna app que abra «" + f.getName() + "»"; }
        }

        // ------------------------------------------------ v1.2: actualizar
        @JavascriptInterface public void revisarApps(boolean internet) {
            hiloVer.execute(() -> {
                String r;
                try { r = Instalador.revisar(MainActivity.this, internet).toString(); }
                catch (Exception e) { r = "{\"l\":[],\"sin\":\"No pude leer la lista\"}"; }
                js("listaApps(" + JSONObject.quote(r) + ")");
            });
        }
        @JavascriptInterface public void instalarApp(String paquete, String url, double tam) {
            new Thread(() -> Instalador.instalar(MainActivity.this, paquete, url, (long) tam), "chpw-instalar").start();
        }
        @JavascriptInterface public void pararInstalar() { Instalador.parar = true; }
        @JavascriptInterface public boolean permisoInstalar() { return Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls(); }
        @JavascriptInterface public void pedirInstalar() {
            ui.post(() -> { try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); } catch (Exception e) { aviso("Android no abrió ese permiso"); } });
        }
    }

    final Archivos cambios = new Archivos(this), busca = new Archivos(this);
    final java.util.concurrent.ExecutorService hiloVer = java.util.concurrent.Executors.newFixedThreadPool(2),
            hiloMini = java.util.concurrent.Executors.newSingleThreadExecutor(), hiloCambios = java.util.concurrent.Executors.newSingleThreadExecutor();

    boolean permisoArchivos() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                : checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { super.onRequestPermissionsResult(r, p, g); js("window.alVolver&&alVolver()"); }
}
