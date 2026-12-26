package co.jose.chpwindows;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * La flecha del mouse en esta pantalla (tablet o celular).
 * Solo trabaja cuando Jose prende «Recibir touchpad» en ChpWindows; si está apagado no abre nada
 * ni gasta batería. Recibe por Wi‑Fi las órdenes del celular que hace de touchpad:
 *   M dx dy · C · CC · R · D · U · S dy · T base64 · K tecla
 */
public class CursorService extends AccessibilityService {

    static final int PUERTO_BUSCAR = 47800, PUERTO_ORDENES = 47801;
    static volatile CursorService yo;

    final Handler ui = new Handler(Looper.getMainLooper());
    WindowManager wm;
    Flecha flecha;
    WindowManager.LayoutParams lp;
    float x = 300, y = 300;
    float arrastreX, arrastreY;
    boolean arrastrando;
    volatile boolean prendido;
    ServerSocket servidor;
    DatagramSocket buscador;
    WifiManager.MulticastLock candado;
    String conectado = "";
    volatile java.io.OutputStream salida;
    float sobra;   // cuánto empuja la flecha contra el borde
    final java.util.concurrent.ExecutorService envios = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Le avisa al touchpad (por ejemplo «E der 0.42»: la flecha se salió por la derecha). */
    void avisar(String l) {
        final java.io.OutputStream o = salida;
        if (o == null) return;
        envios.execute(() -> { try { o.write((l + "\n").getBytes(StandardCharsets.UTF_8)); o.flush(); } catch (Exception ignored) { } });
    }

    Flotantes flot;

    @Override protected void onServiceConnected() {
        yo = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        flot = new Flotantes(this);
        flot.ponerPuntico();
        if (prefs(this).getBoolean("recibir", false)) prender();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { apagar(); if (flot != null) flot.quitarTodo(); if (yo == this) yo = null; super.onDestroy(); }

    /** Desde ChpWindows: ⋮ de arriba, y el interruptor del puntico. */
    static boolean abrirMenuFlotante() {
        CursorService c = yo;
        if (c == null) return false;
        c.ui.post(() -> c.flot.abrirMenu());
        return true;
    }
    static void puntico(Context ctx, boolean si) {
        prefs(ctx).edit().putBoolean("puntico", si).apply();
        CursorService c = yo;
        if (c != null) c.ui.post(() -> { if (si) c.flot.ponerPuntico(); else c.flot.quitarPuntico(); });
    }

    void vibrar() {
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createOneShot(12, 60)); else v.vibrate(12);
        } catch (Exception ignored) { }
    }

    /** La flecha se va solo si no está prendido «Mouse en pantalla». */
    void soltarFlecha() { if (flot == null || flot.pad == null) quitarFlecha(); }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("chpwindows", MODE_PRIVATE); }
    static boolean activo() { return yo != null; }
    static boolean recibiendo() { return yo != null && yo.prendido; }
    static String quien() { return yo == null ? "" : yo.conectado; }

    /** Lo llama ChpWindows con el interruptor «Recibir touchpad». */
    static void cambiar(Context c, boolean si) {
        prefs(c).edit().putBoolean("recibir", si).apply();
        if (yo != null) { if (si) yo.prender(); else yo.apagar(); }
    }

    // ------------------------------------------------------------ prender / apagar

    synchronized void prender() {
        if (prendido) return;
        prendido = true;
        try {
            WifiManager w = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            candado = w.createMulticastLock("chpwindows");
            candado.acquire();
        } catch (Exception ignored) { }
        new Thread(this::responderBusquedas, "chpw-buscar").start();
        new Thread(this::recibirOrdenes, "chpw-ordenes").start();
    }

    synchronized void apagar() {
        prendido = false;
        try { if (servidor != null) servidor.close(); } catch (Exception ignored) { }
        try { if (buscador != null) buscador.close(); } catch (Exception ignored) { }
        try { if (candado != null && candado.isHeld()) candado.release(); } catch (Exception ignored) { }
        conectado = "";
        ui.post(this::soltarFlecha);
    }

    /** Contesta «aquí estoy» cuando el celular busca aparatos en el Wi‑Fi. */
    void responderBusquedas() {
        try (DatagramSocket s = new DatagramSocket(null)) {
            buscador = s;
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress(PUERTO_BUSCAR));
            byte[] b = new byte[256];
            while (prendido) {
                DatagramPacket p = new DatagramPacket(b, b.length);
                s.receive(p);
                String t = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                if (!t.startsWith("CHPW?")) continue;
                String nombre = prefs(this).getString("nombre", android.os.Build.MODEL);
                byte[] r = ("CHPW|" + nombre + "|pantalla|" + prefs(this).getInt("numero", 1)).getBytes(StandardCharsets.UTF_8);
                s.send(new DatagramPacket(r, r.length, p.getAddress(), p.getPort()));
            }
        } catch (Exception ignored) { }
    }

    void recibirOrdenes() {
        try (ServerSocket ss = new ServerSocket()) {
            servidor = ss;
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(PUERTO_ORDENES));
            while (prendido) {
                try (Socket c = ss.accept()) {
                    c.setTcpNoDelay(true);
                    c.setSoTimeout(15000);   // el celular manda «H» cada 5 s; si se va, se suelta
                    conectado = c.getInetAddress().getHostAddress();
                    salida = c.getOutputStream();
                    BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                    String linea;
                    while (prendido && (linea = in.readLine()) != null) {
                        final String l = linea.trim();
                        if (!l.isEmpty()) ui.post(() -> orden(l));
                    }
                } catch (Exception ignored) { }
                conectado = "";
                salida = null;
                ui.post(this::soltarFlecha);
            }
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------ la flecha

    static class Flecha extends View {
        final Paint relleno = new Paint(Paint.ANTI_ALIAS_FLAG), borde = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path p = new Path();
        Flecha(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            relleno.setColor(0xFFFFFFFF);
            borde.setColor(0xFF000000);
            borde.setStyle(Paint.Style.STROKE);
            borde.setStrokeWidth(1.6f * d);
            borde.setStrokeJoin(Paint.Join.ROUND);
            float s = d * 1.15f;
            p.moveTo(2 * s, 2 * s); p.lineTo(2 * s, 22 * s); p.lineTo(7 * s, 17 * s); p.lineTo(10.5f * s, 25 * s);
            p.lineTo(14 * s, 23.5f * s); p.lineTo(10.5f * s, 16 * s); p.lineTo(17.5f * s, 16 * s); p.close();
        }
        @Override protected void onDraw(Canvas c) { c.drawPath(p, relleno); c.drawPath(p, borde); }
    }

    Rect pantalla() {
        if (android.os.Build.VERSION.SDK_INT >= 30) return wm.getCurrentWindowMetrics().getBounds();
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return new Rect(0, 0, m.widthPixels, m.heightPixels);
    }

    void ponerFlecha() {
        if (flecha != null) return;
        flecha = new Flecha(this);
        int t = (int) (34 * getResources().getDisplayMetrics().density);
        lp = new WindowManager.LayoutParams(t, t, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = (int) x; lp.y = (int) y;
        try { wm.addView(flecha, lp); } catch (Exception e) { flecha = null; }
    }

    void quitarFlecha() {
        if (flecha == null) return;
        try { wm.removeView(flecha); } catch (Exception ignored) { }
        flecha = null;
    }

    void mover(float dx, float dy) {
        Rect r = pantalla();
        // ¿empuja contra el borde izquierdo o derecho? → pasa a la otra pantalla
        if ((x + dx > r.width() - 2 && dx > 0) || (x + dx < 0 && dx < 0)) {
            sobra += Math.abs(dx);
            if (sobra > 40) {
                sobra = 0;
                avisar("E " + (dx > 0 ? "der" : "izq") + " " + String.format(java.util.Locale.US, "%.3f", y / r.height()));
            }
        } else sobra = 0;
        x = Math.max(0, Math.min(r.width() - 2, x + dx));
        y = Math.max(0, Math.min(r.height() - 2, y + dy));
        if (flecha == null) ponerFlecha();
        if (flecha != null) {
            lp.x = (int) x; lp.y = (int) y;
            try { wm.updateViewLayout(flecha, lp); } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------ órdenes

    void orden(String l) {
        String[] p = l.split(" ", 2);
        String a = p.length > 1 ? p[1] : "";
        try {
            switch (p[0]) {
                case "M": { String[] d = a.split(" "); mover(Float.parseFloat(d[0]), Float.parseFloat(d[1])); break; }
                case "C": toque(60); break;
                case "CC": toque(50); ui.postDelayed(() -> toque(50), 120); break;
                case "R": toque(650); break;
                case "D": arrastrando = true; arrastreX = x; arrastreY = y; break;
                case "U":
                    if (arrastrando) {
                        arrastrando = false;
                        if (Math.abs(x - arrastreX) + Math.abs(y - arrastreY) < 12) toque(60);   // apretar y soltar = clic
                        else deslizar(arrastreX, arrastreY, x, y, 600);
                    }
                    break;
                case "S": {
                    float dy = Float.parseFloat(a);
                    // el dedo baja → la página baja con él, como al tocar la pantalla
                    float largo = Math.max(-pantalla().height() / 3f, Math.min(pantalla().height() / 3f, dy * 6));
                    deslizar(x, y, x, y + largo, 180);
                    break;
                }
                case "T": escribir(new String(Base64.decode(a, Base64.DEFAULT), StandardCharsets.UTF_8)); break;
                case "K": tecla(a); break;
                case "H": break;
                case "X": soltarFlecha(); break;   // la flecha se fue a la otra pantalla
                case "P": {   // la flecha llega: P izq|der|centro altura
                    String[] d = a.split(" ");
                    Rect r = pantalla();
                    float alto = d.length > 1 ? Float.parseFloat(d[1]) : 0.5f;
                    x = d[0].equals("izq") ? 2 : d[0].equals("der") ? r.width() - 6 : r.width() / 2f;
                    y = Math.max(0, Math.min(r.height() - 2, alto * r.height()));
                    sobra = 0;
                    if (flecha == null) ponerFlecha();
                    if (flecha != null) { lp.x = (int) x; lp.y = (int) y; try { wm.updateViewLayout(flecha, lp); } catch (Exception ignored) { } }
                    break;
                }
            }
        } catch (Exception ignored) { }
    }

    void toque(int ms) {
        Path p = new Path();
        p.moveTo(x + 1, y + 1);
        gesto(p, ms);
    }

    void deslizar(float x1, float y1, float x2, float y2, int ms) {
        Path p = new Path();
        p.moveTo(x1 + 1, y1 + 1);
        p.lineTo(x2 + 1, Math.max(1, y2 + 1));
        gesto(p, ms);
    }

    void gesto(Path p, int ms) {
        try {
            GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(1, ms))).build();
            if (flot != null) flot.dejarPasar(true);   // el mouse en pantalla deja pasar el toque
            boolean ok = dispatchGesture(g, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription gd) { volver(); }
                @Override public void onCancelled(GestureDescription gd) { volver(); }
            }, null);
            if (!ok) volver();
        } catch (Exception e) { volver(); }
    }

    void volver() { ui.postDelayed(() -> { if (flot != null) flot.dejarPasar(false); }, 40); }

    AccessibilityNodeInfo campo() {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        return raiz == null ? null : raiz.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    }

    String textoDe(AccessibilityNodeInfo n) {
        CharSequence t = n.getText();
        if (t == null) return "";
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            CharSequence pista = n.getHintText();
            if (pista != null && pista.toString().equals(t.toString())) return "";
        }
        return t.toString();
    }

    void ponerTexto(AccessibilityNodeInfo n, String t) {
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t);
        n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    void escribir(String s) { insertar(s); }

    /** Escribe donde está el cursor (se puede corregir en medio, sin borrar toda la fila). */
    void insertar(String add) {
        AccessibilityNodeInfo n = campo();
        if (n == null) return;
        String t = textoDe(n);
        int a = n.getTextSelectionStart(), b = n.getTextSelectionEnd();
        if (a < 0 || a > t.length()) a = t.length();
        if (b < a || b > t.length()) b = a;
        ponerTexto(n, t.substring(0, a) + add + t.substring(b));
        cursorEn(n, a + add.length());
    }

    void borrar() {
        AccessibilityNodeInfo n = campo();
        if (n == null) return;
        String t = textoDe(n);
        int a = n.getTextSelectionStart(), b = n.getTextSelectionEnd();
        if (a < 0 || a > t.length()) a = t.length();
        if (b < a || b > t.length()) b = a;
        if (b > a) { ponerTexto(n, t.substring(0, a) + t.substring(b)); cursorEn(n, a); }
        else if (a > 0) { ponerTexto(n, t.substring(0, a - 1) + t.substring(a)); cursorEn(n, a - 1); }
    }

    void cursorEn(AccessibilityNodeInfo n, int pos) {
        Bundle b = new Bundle();
        b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, pos);
        b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, pos);
        n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b);
    }

    void tecla(String k) {
        switch (k) {
            case "back": borrar(); break;
            case "enter": {
                AccessibilityNodeInfo n = campo();
                if (n != null && android.os.Build.VERSION.SDK_INT >= 30) n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
                break;
            }
            case "esc": case "atras": performGlobalAction(GLOBAL_ACTION_BACK); break;
            case "win": case "inicio": performGlobalAction(GLOBAL_ACTION_HOME); break;
            case "alttab": case "recientes": performGlobalAction(GLOBAL_ACTION_RECENTS); break;
            case "avisos": performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); break;
            case "pantallazo": if (android.os.Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT); break;
            case "up": deslizar(x, y, x, y + 250, 200); break;
            case "down": deslizar(x, y, x, y - 250, 200); break;
            case "copiar": { AccessibilityNodeInfo n = campo(); if (n != null) n.performAction(AccessibilityNodeInfo.ACTION_COPY); break; }
            case "pegar": { AccessibilityNodeInfo n = campo(); if (n != null) n.performAction(AccessibilityNodeInfo.ACTION_PASTE); break; }
            case "cortar": { AccessibilityNodeInfo n = campo(); if (n != null) n.performAction(AccessibilityNodeInfo.ACTION_CUT); break; }
            case "todo": {
                AccessibilityNodeInfo n = campo();
                if (n != null) {
                    Bundle b = new Bundle();
                    b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0);
                    b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, textoDe(n).length());
                    n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b);
                }
                break;
            }
        }
    }
}
