package co.jose.chepeinstalador;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ChpApps v1: muestra todas las apps de Jose, qué versión tiene en el celular,
 * cuál hay en GitHub, y las instala o actualiza con un toque. Solo trabaja mientras está abierta.
 */
public class MainActivity extends Activity {

    static final String VERSION = "v44";
    static final String DUENO = "JoseCampos46";

    /** Una app del catálogo. regla = cómo leer la versión instalada para compararla con la de GitHub. */
    static class App {
        String nombre, repo, prefijo, paquete, regla;
        String versionGit, url, fecha; long tamano;
        String queTrae = ""; // v23: qué trae la versión nueva
        String todas = ""; // v24: todas las versiones publicadas, separadas por coma
        long tamCel = -1; // v24: tamaño del instalador que tiene el celular
        String versionCel; // null = no instalada
        String estado = ""; // texto mientras baja o instala
        boolean marcada; // ya se encontró en esta revisión
        int intentos; // v10: reintentos automáticos cuando Android cancela
        App(String n, String r, String p, String pk, String rg) { nombre = n; repo = r; prefijo = p; paquete = pk; regla = rg; }
    }

    /** v35: apps que vienen dentro de otra instalación: {nombre, dibujo, paquete de la que las trae, su entrada}. */
    static final String[][] PARTES = {
            {"ChpCompras", "🛒", "co.jose.chpnotas", "co.jose.mibarra.ComprasAlias"},
            {"ChpEscribir", "✍", "co.jose.chpnotas", "co.jose.mibarra.EscribirAlias"},
            {"ChpCuentas", "🧮", "co.jose.chpnotas", "co.jose.mibarra.CuentasAlias"},
            {"ChpFreno", "🛑", "co.jose.chpboton", "co.jose.mibarra.FrenoAlias"}};

    final List<App> apps = new ArrayList<>();
    final Handler ui = new Handler(Looper.getMainLooper());
    final List<App> cola = new ArrayList<>();
    App instalando = null;
    LinearLayout lista;
    TextView aviso, resumen;
    Button botonTodas;
    LinearLayout bannerPermiso;
    static MainActivity yo;
    /** v10: las que no quedaron en esta tanda, para el botón Reintentar. */
    final List<App> fallidas = new ArrayList<>();
    /** v11: las que usted desmarcó (no se actualizan con el botón verde). */
    final java.util.Set<String> desmarcadas = new java.util.HashSet<>();
    boolean pararDespues = false;     // v11: «Terminar después de esta»
    boolean tandaEnCurso = false;     // v11: al terminar la tanda sin fallas, se cierra solo
    Button botonParar;

    void catalogo() {
        apps.clear();
        // Versión 3: todas las apps Chp (las sueltas de ChpBar, ChpBiblia y las de otros repositorios)
        apps.add(new App("ChpBar", "mi-barra", "v", "co.jose.mibarra", "punto"));
        // Versión 17: ChpBar se repartió; lo último que tenía quedó en ChpBotón y ChpTeclado
        apps.add(new App("ChpBotón", "mi-barra", "chpboton-v", "co.jose.chpboton", "punto"));
        apps.add(new App("ChpTeclado", "mi-barra", "chpteclado-v", "co.jose.chpteclado", "punto"));
        apps.add(new App("ChpInicio", "mi-barra", "chpinicio-v", "co.jose.chpinicio", "punto"));
        apps.add(new App("ChpWork", "mi-inventor", "v", "co.jose.miinventor", "punto"));
        apps.add(new App("ChpMente", "mi-barra", "chpmente-v", "com.chepegallego.chpmente", "punto"));
        apps.add(new App("ChpAyuda", "mi-barra", "chpayuda-v", "com.chepegallego.chpayuda", "punto"));
        apps.add(new App("ChpBiblia", "mi-barra", "chpbiblia-v", "com.chepegallego.chpbiblia", "punto"));
        apps.add(new App("ChpRecordatorios", "mi-barra", "chprecordatorios-v", "co.jose.chprecordatorios", "punto"));
        apps.add(new App("ChpCalcu", "mi-barra", "chpcalcu-v", "co.jose.chpcalcu", "punto"));
        apps.add(new App("ChpNivel", "mi-barra", "chpnivel-v", "co.jose.chpnivel", "punto"));
        apps.add(new App("ChpRadio", "mi-barra", "chpradio-v", "co.jose.chpradio", "punto"));
        apps.add(new App("ChpGrabar", "mi-barra", "chpgrabar-v", "co.jose.chpgrabar", "punto"));
        apps.add(new App("ChpScanPaper", "mi-barra", "chpescan-v", "co.jose.chpescan", "punto"));
        apps.add(new App("ChpGPS", "mi-barra", "chpgps-v", "co.jose.chpgps", "punto"));
        apps.add(new App("ChpTeléfono", "mi-barra", "chptelefono-v", "co.jose.chptelefono", "punto"));
        apps.add(new App("ChpCorreo", "mi-barra", "chpcorreo-v", "co.jose.chpcorreo", "punto"));
        apps.add(new App("ChpCobro", "mi-barra", "chpcobro-v", "co.jose.chpcobro", "punto"));
        apps.add(new App("ChpNotas", "mi-barra", "chpnotas-v", "co.jose.chpnotas", "punto"));   // v29: trae 4 íconos: ChpNotas, ChpCompras, ChpEscribir y ChpCuentas
        apps.add(new App("ChpMedir", "mi-barra", "chpmedir-v", "co.jose.chpmedir", "punto"));
        apps.add(new App("ChpCámara", "mi-barra", "chpcamara-v", "co.jose.chpcamara", "punto"));
        apps.add(new App("ChpRed", "mi-barra", "chpred-v", "co.jose.chpred", "punto"));
        apps.add(new App("ChpEnciclo", "mi-barra", "chpenciclo-v", "co.jose.chpenciclo", "punto"));
        apps.add(new App("ChpTronic", "mi-barra", "chptronic-v", "co.jose.chptronic", "punto"));   // v11: antes leía 1.0 como 0
        apps.add(new App("ChpBusca", "ChpBusca", "v", "com.chepegallego.chpbusca", "punto"));
        apps.add(new App("ChpComercial", "ChpComercial", "v", "com.chepegallego.chpcomercial", "punto"));
        apps.add(new App("ChpPagos", "ChpPagos", "v", "com.chepegallego.chppagos", "ultimo"));
        apps.add(new App("ChpSaludos", "mi-barra", "chpsaludos-v", "co.jose.chpsaludos", "punto"));
        // Versión 7: ChpStickers (stickers animados para WhatsApp)
        apps.add(new App("ChpStickers", "mi-barra", "chpstickers-v", "com.chepe.chpstickers", "punto"));
        // Versión 8: ChpMeme (memes con letras que se mueven y sonido chistoso)
        apps.add(new App("ChpMeme", "mi-barra", "chpmeme-v", "co.jose.chpmeme", "punto"));
        // Versión 9: ChpLinks (enlaces de Facebook, Play Store, Chrome y tiendas con el análisis de Claude)
        apps.add(new App("ChpLinks", "mi-barra", "chplinks-v", "co.jose.chplinks", "punto"));
        // Versión 41: ChpEscán ahora se llama ChpScanPaper y ChpScan se llama ChpScanFace (son las mismas apps, se actualizan encima)
        // Versión 12: ChpScan (cara 3D, carro, moto, electrodoméstico, casa y punto)
        apps.add(new App("ChpScanFace", "mi-barra", "chpscan-v", "com.chepegallego.chpscan", "punto"));
        // Versión 13: ChpChange (su cara en otro cuerpo, cara perfecta con IA y animación)
        apps.add(new App("ChpChange", "mi-barra", "chpchange-v", "co.jose.chpchange", "punto"));
        // Versión 14: ChpRemoto (ver y manejar otro aparato, chat, voz, archivos y reunión)
        apps.add(new App("ChpRemoto", "mi-barra", "chpremoto-v", "co.jose.chpremoto", "punto"));
        // Versión 16: ChpWeb (navegador propio con escudo tipo Brave, traductor y Biblioteca)
        apps.add(new App("ChpWeb", "mi-barra", "chpweb-v", "co.jose.chpweb", "punto"));
        // Versión 20: ChpWindows (escritorio tipo PC, pantalla 1 y 2, touchpad y teclado)
        apps.add(new App("ChpWindows", "mi-barra", "chpwindows-v", "co.jose.chpwindows", "punto"));
        // Versión 21: ChpSplit (dos apps a media pantalla, o una flotante)
        apps.add(new App("ChpSplit", "mi-barra", "chpsplit-v", "co.jose.chpsplit", "punto"));
        // Versión 25: ChpAlex (asistente de voz: llamar, WhatsApp, abrir apps, parlante Alexa, preguntas)
        apps.add(new App("ChpAlex", "mi-barra", "chpalex-v", "co.jose.chpalex", "punto"));
        // Versión 28: ChpMusic (escucha un disco, dice el nombre y lo busca en YouTube)
        apps.add(new App("ChpMusic", "mi-barra", "chpmusic-v", "co.jose.chpmusic", "punto"));
        // Versión 42: ChpDwg→Dxf (convierte los planos DWG a DXF por carpetas, sin internet; ChpWork los abre)
        apps.add(new App("ChpDwg→Dxf", "mi-barra", "chpdwgdxf-v", "co.jose.chpdwgdxf", "punto"));
        // Versión 40: ChpDiscoteca (su música por ritmo, cantante y época; mejora sola, ecualizador, parlantes y carro)
        apps.add(new App("ChpDiscoteca", "mi-barra", "chpdiscoteca-v", "co.jose.chpdiscoteca", "punto"));
        // Versión 43: ChpChequeo (revisa el celular a fondo, limpia, protege y todo se puede devolver)
        apps.add(new App("ChpChequeo", "mi-barra", "chpchequeo-v", "co.jose.chpchequeo", "punto"));
        // Versión 30: ChpCuerdas (8 instrumentos de cuerda para aprender con las dos manos)
        apps.add(new App("ChpCuerdas", "mi-barra", "chpcuerdas-v", "co.jose.chpcuerdas", "punto"));
        // Versión 31: ChpPercusión (batería, latinos y marimba; Alex acompaña sus canciones)
        apps.add(new App("ChpPercusión", "mi-barra", "chppercusion-v", "co.jose.chppercusion", "punto"));
        // Versión 32: ChpRemix (remezclas: onda por colores, barras de efectos, sonidos de emisora, cortar y alargar)
        apps.add(new App("ChpRemix", "mi-barra", "chpremix-v", "co.jose.chpremix", "punto"));
        // Versión 33: ChpCorMus (el corazón musical con IA: separa la voz, saca notas, acordes, ritmo y partes) y ChpViento (instrumentos de viento)
        apps.add(new App("ChpCorMus", "mi-barra", "chpcormus-v", "co.jose.chpcormus", "punto"));
        apps.add(new App("ChpViento", "mi-barra", "chpviento-v", "co.jose.chpviento", "punto"));
        // Versión 34: ChpVoz (lee sus escritos con su propia voz, gratis y dentro del celular)
        apps.add(new App("ChpVoz", "mi-barra", "chpvoz-v", "co.jose.chpvoz", "punto"));
        // Versión 36: ChpBelleza (centro de estética con Alex: maquillaje, cejas, labios, pelo, barba y pigmentación)
        apps.add(new App("ChpBelleza", "mi-barra", "chpbelleza-v", "co.jose.chpbelleza", "punto"));
        // Versión 39: ChpWom (la app para Doly: calendario, cuentas, alarmas, compras, calculadora, Alex y el botón morado)
        apps.add(new App("ChpWom", "mi-barra", "chpwom-v", "co.jose.chpwom", "punto"));
        // Versión 38: ChpVial (vías de Cali, Candelaria y Medellín sin internet: hoy, mejora y boyas)
        apps.add(new App("ChpVial", "mi-barra", "chpvial-v", "co.jose.chpvial", "punto"));
        // Versión 29: ChpExcel (antes ChpHoja) y las demás apps de oficina, que no salían en la lista
        apps.add(new App("ChpExcel", "mi-barra", "chphoja-v", "com.chepe.chphoja", "punto"));
        apps.add(new App("ChpTexto", "mi-barra", "chptexto-v", "com.chepe.chptexto", "punto"));
        apps.add(new App("ChpPdf", "mi-barra", "chppdf-v", "com.chepe.chppdf", "punto"));
        apps.add(new App("ChpDraw", "mi-barra", "chpdraw-v", "com.chepe.chpdraw", "punto"));
        apps.add(new App("ChpShow", "mi-barra", "chpshow-v", "com.chepe.chpshow", "punto"));
        apps.add(new App("ChpProyecto", "mi-barra", "chpproyecto-v", "com.chepe.chpproyecto", "punto"));
        // Versión 44: ChpObra (albañilería), que ya estaba publicada y no salía en la lista
        apps.add(new App("ChpObra", "mi-barra", "chpobra-v", "com.chepe.chpobra", "punto"));
        // Versión 26: ChpArchivos (gestor de archivos; recibe órdenes de Alex)
        apps.add(new App("ChpArchivos", "ChpArchivos", "v", "com.chepegallego.chparchivos", "ultimo"));
        // Versión 22: ChpCine (historias, películas y música en Brave; clásicos aquí mismo)
        apps.add(new App("ChpCine", "mi-barra", "chpcine-v", "co.jose.chpcine", "punto"));
        apps.add(new App("ChpChat", "mi-barra", "mischats-v", "co.jose.mischats", "punto"));   // v11: antes leía 4.1 como 4
        apps.add(new App("ChpVideo", "mi-barra", "chepevideo-v", "co.jose.chepevideo", "punto"));   // v11: las etiquetas 61-63 son 6.1-6.3
        apps.add(new App("ChpDj", "mi-barra", "djchepe-v", "co.jose.djchepe", "punto"));
        apps.add(new App("ChpFoto", "mi-barra", "fotoshop-v", "co.jose.fotoshop", "punto"));
        apps.add(new App("Chepe Estudio", "mi-barra", "chepeestudio-v", "co.jose.chepeestudio", "punto"));
        apps.add(new App("Mi Catálogo", "mi-barra", "micatalogo-v", "co.jose.micatalogo", "punto"));
        apps.add(new App("Mi Control", "mi-barra", "micontrol-v", "co.jose.micontrol", "punto"));
        apps.add(new App("Play Doly", "mi-barra", "playdoly-v", "co.jose.playdoly", "primero"));
        apps.add(new App("Scanner Chepe Gallego", "mi-barra", "scanner-v", "co.jose.scannerchepe", "primero"));
        apps.add(new App("Mi Salud", "mi-salud", "v", "com.chepegallego.misalud", "ultimo"));
        // Versión 15: Hablemos English ahora es ChpIngles (etiquetas chpingles-v2.0, las viejas v1-v3 ya no cuentan)
        apps.add(new App("ChpIngles", "hablemos-english", "chpingles-v", "com.josecampos.hablemos", "punto"));
        apps.add(new App("ChpApps", "mi-barra", "chepeinstalador-v", "co.jose.chepeinstalador", "punto"));
    }

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        yo = this;
        cache = getCacheDir();
        catalogo();
        getWindow().setStatusBarColor(Color.parseColor("#0D47A1"));

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.WHITE);

        // Barra de arriba: nombre, versión y menú ☰
        LinearLayout barra = new LinearLayout(this);
        barra.setBackgroundColor(Color.parseColor("#0D47A1"));
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setPadding(dp(12), dp(8), dp(4), dp(8));
        TextView titulo = new TextView(this);
        titulo.setText("ChpApps  " + VERSION);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(22);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        barra.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1));
        Button buscar = boton("⟳", Color.parseColor("#1565C0"), Color.WHITE);
        buscar.setTextSize(24);
        buscar.setOnClickListener(v -> buscarEnGitHub());
        barra.addView(buscar, new LinearLayout.LayoutParams(dp(56), dp(52)));
        Button menu = boton("☰", Color.parseColor("#1565C0"), Color.WHITE);
        menu.setTextSize(24);
        menu.setOnClickListener(this::abrirMenu);
        LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(dp(56), dp(52));
        lm.leftMargin = dp(6);
        barra.addView(menu, lm);
        // v24: X para cerrar, como todas sus apps
        Button cerrar = boton("✕", Color.parseColor("#C62828"), Color.WHITE);
        cerrar.setTextSize(22);
        cerrar.setOnClickListener(v -> finishAndRemoveTask());
        LinearLayout.LayoutParams lx = new LinearLayout.LayoutParams(dp(52), dp(52));
        lx.leftMargin = dp(6);
        barra.addView(cerrar, lx);
        raiz.addView(barra);

        // Aviso del permiso (solo la primera vez)
        bannerPermiso = new LinearLayout(this);
        bannerPermiso.setOrientation(LinearLayout.VERTICAL);
        bannerPermiso.setBackgroundColor(Color.parseColor("#FFE082"));
        bannerPermiso.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView tp = new TextView(this);
        tp.setText("Primer paso (una sola vez): toque aquí y prenda «Permitir de esta fuente» para que ChpApps pueda instalar sus apps.");
        tp.setTextColor(Color.BLACK);
        tp.setTextSize(17);
        bannerPermiso.addView(tp);
        bannerPermiso.setOnClickListener(v -> abrirPermiso());
        raiz.addView(bannerPermiso);

        // Resumen + Actualizar todas
        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        fila.setPadding(dp(12), dp(8), dp(12), dp(8));
        resumen = new TextView(this);
        resumen.setTextColor(Color.BLACK);
        resumen.setTextSize(17);
        fila.addView(resumen, new LinearLayout.LayoutParams(0, -2, 1));
        botonTodas = boton("ACTUALIZAR TODAS", Color.parseColor("#1B8F3A"), Color.WHITE);
        botonTodas.setOnClickListener(v -> actualizarTodas());
        fila.addView(botonTodas, new LinearLayout.LayoutParams(-2, dp(52)));
        raiz.addView(fila);
        botonParar = boton("⏹ TERMINAR DESPUÉS DE ESTA", Color.parseColor("#C62828"), Color.WHITE);
        botonParar.setOnClickListener(v -> {
            pararDespues = true;
            cola.clear();
            Toast.makeText(this, "Termina la que va y se cierra", Toast.LENGTH_LONG).show();
            pintar();
        });
        LinearLayout.LayoutParams lpp = new LinearLayout.LayoutParams(-1, dp(50));
        lpp.setMargins(dp(12), 0, dp(12), dp(6));
        raiz.addView(botonParar, lpp);

        // v24: lupa para buscar con la parte final del nombre (sin escribir Chp)
        lupa = new android.widget.EditText(this);
        lupa.setHint("🔍 Buscar app (ej.: nivel, sin escribir Chp)");
        lupa.setTextSize(18);
        lupa.setTextColor(Color.BLACK);
        lupa.setSingleLine(true);
        lupa.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable gl = new GradientDrawable();
        gl.setColor(Color.WHITE);
        gl.setStroke(dp(2), Color.parseColor("#185FA5"));
        gl.setCornerRadius(dp(10));
        lupa.setBackground(gl);
        lupa.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) { filtro = limpiar(e.toString()); pintar(); }
        });
        // v27: al tocar la lupa vacía, salen las apps que ha buscado antes (hasta abajo de la pantalla)
        lupa.setOnFocusChangeListener((v, f) -> { lupaActiva = f; pintar(); });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, dp(52));
        llp.setMargins(dp(12), 0, dp(12), dp(6));
        raiz.addView(lupa, llp);

        aviso = new TextView(this);
        aviso.setTextColor(Color.BLACK);
        aviso.setTextSize(15);
        aviso.setPadding(dp(12), 0, dp(12), dp(6));
        raiz.addView(aviso);

        ScrollView sv = new ScrollView(this);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(8), 0, dp(8), dp(16));
        sv.addView(lista);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(raiz);
        raiz.setFocusableInTouchMode(true);   // v27: al abrir, la lupa no queda escogida (sale la lista normal)
        raiz.requestFocus();

        cargarGuardado();
        leerCelular();
        pintar();
        buscarEnGitHub();
    }

    @Override
    protected void onResume() {
        super.onResume();
        yo = this;
        if (getSharedPreferences("v18", MODE_PRIVATE).getBoolean("meActualice", false)) {
            getSharedPreferences("v18", MODE_PRIVATE).edit().putBoolean("meActualice", false).apply();
            Toast.makeText(this, "✔ ChpApps quedó en " + VERSION + ". Ya no necesita SAI.", Toast.LENGTH_LONG).show();
        }
        bannerPermiso.setVisibility(getPackageManager().canRequestPackageInstalls() ? View.GONE : View.VISIBLE);
        leerCelular();
        pintar();
    }

    @Override
    protected void onDestroy() {
        if (yo == this) yo = null;
        super.onDestroy();
    }

    Button boton(String t, int fondo, int letra) {
        Button bt = new Button(this);
        bt.setText(t);
        bt.setAllCaps(false);
        bt.setTextColor(letra);
        bt.setTextSize(16);
        bt.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fondo);
        g.setCornerRadius(dp(10));
        bt.setBackground(g);
        bt.setPadding(dp(10), 0, dp(10), 0);
        return bt;
    }

    // ---------------- Versiones ----------------

    /** Convierte una versión en números para comparar: "6.7" → [6,7]. */
    static int[] numeros(String v) {
        if (v == null) return new int[0];
        String[] partes = v.replaceAll("[^0-9]+", " ").trim().split(" ");
        if (partes.length == 1 && partes[0].isEmpty()) return new int[0];
        int[] r = new int[partes.length];
        for (int i = 0; i < partes.length; i++) {
            try { r[i] = Integer.parseInt(partes[i]); } catch (Exception e) { r[i] = 0; }
        }
        return r;
    }

    static int comparar(String a, String b) {
        int[] x = numeros(a), y = numeros(b);
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int p = i < x.length ? x[i] : 0, q = i < y.length ? y[i] : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    /** Pasa el versionName del celular al mismo formato del número de GitHub. */
    static String normalizar(String nombreVersion, String regla) {
        if (nombreVersion == null) return null;
        int[] n = numeros(nombreVersion);
        if (n.length == 0) return nombreVersion;
        switch (regla) {
            case "digitos": return nombreVersion.replaceAll("[^0-9]", "");
            case "primero": return String.valueOf(n[0]);
            case "ultimo": return String.valueOf(n[n.length - 1]);
            default: return nombreVersion.replaceAll("[^0-9.]", "");
        }
    }

    void leerCelular() {
        PackageManager pm = getPackageManager();
        for (App a : apps) {
            try {
                PackageInfo pi = pm.getPackageInfo(a.paquete, 0);
                a.versionCel = normalizar(pi.versionName == null ? "?" : pi.versionName, a.regla);
                try { a.tamCel = new java.io.File(pi.applicationInfo.sourceDir).length(); } catch (Exception e2) { a.tamCel = -1; }
            } catch (Exception e) {
                a.versionCel = null;
                a.tamCel = -1;
            }
        }
    }

    boolean hayNueva(App a) {
        return a.versionCel != null && a.versionGit != null && comparar(a.versionCel, a.versionGit) < 0 && !mismoArchivo(a);
    }

    /** v24: si el instalador de GitHub pesa exactamente lo mismo que el del celular, es la misma app con otro número: no se cuenta. */
    boolean mismoArchivo(App a) {
        return a.tamano > 0 && a.tamCel > 0 && a.tamano == a.tamCel;
    }

    /** v24: cuántas versiones publicadas lleva sin instalar. */
    int atrasadas(App a) {
        if (!hayNueva(a)) return 0;
        int n = 0;
        if (a.todas != null) for (String v : a.todas.split(",")) if (!v.isEmpty() && comparar(v, a.versionCel) > 0) n++;
        return Math.max(1, n);
    }

    /** v24: texto de la lupa: sin tildes, en minúscula y sin el «Chp» del comienzo. */
    String filtro = "";
    android.widget.EditText lupa;
    boolean lupaActiva = false;

    // ---------- v27: lo que ha buscado antes ----------
    List<String> buscadas() {
        String s = getSharedPreferences("v27", MODE_PRIVATE).getString("buscadas", "");
        List<String> l = new ArrayList<>();
        for (String x : s.split("\n")) if (!x.trim().isEmpty()) { String n = x.trim().equals("ChpEscán") ? "ChpScanPaper" : x.trim().equals("ChpScan") ? "ChpScanFace" : x.trim(); if (!l.contains(n)) l.add(n); }
        return l;
    }

    /** v41: el nombre que tenía antes, para que la lupa también la encuentre por ese. */
    static String nombreViejo(String n) { return "ChpScanPaper".equals(n) ? "ChpEscán escaner" : "ChpScanFace".equals(n) ? "ChpScan cara 3D" : n; }

    void recordarBusqueda(App a) { recordarBusqueda(a.nombre); }

    void recordarBusqueda(String nombre) {
        if (filtro.isEmpty()) return;
        List<String> l = buscadas();
        l.remove(nombre);
        l.add(0, nombre);
        while (l.size() > 60) l.remove(l.size() - 1);
        getSharedPreferences("v27", MODE_PRIVATE).edit().putString("buscadas", String.join("\n", l)).apply();
    }

    void pintarBuscadas(List<String> l) {
        TextView t = new TextView(this);
        t.setText("🕘 Buscadas antes · toque una");
        t.setTextColor(Color.BLACK);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(8), dp(10), dp(8), dp(4));
        lista.addView(t);
        for (String n : l) {
            App a = null;
            for (App x : apps) if (x.nombre.equals(n)) a = x;
            if (a != null) lista.addView(tarjeta(a));
            for (String[] p : PARTES) if (p[0].equals(n)) for (App x : apps) if (x.paquete.equals(p[2])) lista.addView(tarjeta(x, p));
        }
        TextView borrar = new TextView(this);
        borrar.setText("🗑 Borrar lo buscado");
        borrar.setTextColor(Color.parseColor("#A32D2D"));
        borrar.setTextSize(15);
        borrar.setPadding(dp(8), dp(14), dp(8), dp(14));
        borrar.setOnClickListener(v -> { getSharedPreferences("v27", MODE_PRIVATE).edit().remove("buscadas").apply(); pintar(); });
        lista.addView(borrar);
    }
    static String limpiar(String t) {
        String s = java.text.Normalizer.normalize(t == null ? "" : t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
        if (s.startsWith("chp")) s = s.substring(3);
        if (s.startsWith("chepe")) s = s.substring(5);
        return s.trim();
    }

    // ---------------- GitHub ----------------

    void cargarGuardado() {
        SharedPreferences sp = getSharedPreferences("datos", MODE_PRIVATE);
        for (App a : apps) {
            String k = a.repo + "|" + a.prefijo;
            a.versionGit = sp.getString(k + "|v", null);
            a.url = sp.getString(k + "|u", null);
            a.fecha = sp.getString(k + "|f", "");
            a.tamano = sp.getLong(k + "|t", 0);
            a.queTrae = sp.getString(k + "|q", "");
            a.todas = sp.getString(k + "|todas", "");
        }
        String cuando = sp.getString("cuando", null);
        if (cuando != null) aviso.setText("Última revisión: " + cuando);
    }

    void guardar() {
        SharedPreferences.Editor e = getSharedPreferences("datos", MODE_PRIVATE).edit();
        for (App a : apps) {
            String k = a.repo + "|" + a.prefijo;
            if (a.versionGit != null) {
                e.putString(k + "|v", a.versionGit).putString(k + "|u", a.url)
                        .putString(k + "|f", a.fecha).putLong(k + "|t", a.tamano)
                        .putString(k + "|q", a.queTrae == null ? "" : a.queTrae)
                        .putString(k + "|todas", a.todas == null ? "" : a.todas);
            }
        }
        e.putString("cuando", new java.text.SimpleDateFormat("d MMM, h:mm a", new java.util.Locale("es", "CO")).format(new java.util.Date()));
        e.apply();
    }

    /** v19: guarda lo último que dijo GitHub. Si no hay nada nuevo, GitHub responde «sin cambios» (304) y no lo cuenta en el límite. */
    static java.io.File cache;

    static String leerTexto(String direccion) throws Exception {
        java.io.File cuerpo = null, marca = null;
        if (cache != null) {
            String n = Integer.toHexString(direccion.hashCode());
            cuerpo = new java.io.File(cache, "gh_" + n + ".json");
            marca = new java.io.File(cache, "gh_" + n + ".etag");
        }
        HttpURLConnection c = (HttpURLConnection) new URL(direccion).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "ChepeInstalador");
        try {
            if (cuerpo != null && cuerpo.exists() && marca.exists())
                c.setRequestProperty("If-None-Match", new String(java.nio.file.Files.readAllBytes(marca.toPath()), "UTF-8").trim());
        } catch (Exception ignored) { }
        int code = c.getResponseCode();
        if (code == 304 && cuerpo != null && cuerpo.exists()) {
            c.disconnect();
            return new String(java.nio.file.Files.readAllBytes(cuerpo.toPath()), "UTF-8");
        }
        if (code == 403 || code == 429) {
            c.disconnect();
            // v23: ya no se usa lo viejo a escondidas; se avisa que no se pudo revisar
            throw new Exception("espere");
        }
        if (code != 200) throw new Exception("GitHub respondió " + code);
        String txt;
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            txt = o.toString("UTF-8");
        } finally { c.disconnect(); }
        try {
            String et = c.getHeaderField("ETag");
            if (cuerpo != null && et != null) {
                java.nio.file.Files.write(cuerpo.toPath(), txt.getBytes("UTF-8"));
                java.nio.file.Files.write(marca.toPath(), et.getBytes("UTF-8"));
            }
        } catch (Exception ignored) { }
        return txt;
    }

    /** ¿La etiqueta es de esta app? "v42" con prefijo "v" sí; "micontrol-v2" con prefijo "v" no. */
    static String versionDeEtiqueta(String tag, String prefijo) {
        if (tag == null || !tag.startsWith(prefijo) || tag.length() <= prefijo.length()) return null;
        String resto = tag.substring(prefijo.length());
        if (!Character.isDigit(resto.charAt(0))) return null;
        // v11: ChpVideo publicó 6.1, 6.2 y 6.3 como "61", "62" y "63"; no son más nuevas que la 9
        if (prefijo.equals("chepevideo-v") && resto.matches("6[0-9]")) return "6." + resto.charAt(1);
        return resto;
    }

    /** v23: una sola lista con las versiones de todas las apps (la arma GitHub sola cada vez que se sube una app). */
    static final String LISTA = "https://raw.githubusercontent.com/" + DUENO + "/mi-barra/main/versiones.json";
    /** v23: true cuando no se pudo revisar y lo que se ve es de la última revisión buena. */
    boolean revisionVieja = false;

    static String leerSimple(String direccion) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(direccion).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "ChepeInstalador");
        c.setUseCaches(false);
        int code = c.getResponseCode();
        if (code != 200) { c.disconnect(); throw new Exception("respondió " + code); }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    void buscarEnGitHub() {
        aviso.setText("Buscando versiones nuevas…");
        new Thread(() -> {
            String error = null;
            Map<String, List<App>> porRepo = new HashMap<>();
            for (App a : apps) {
                List<App> l = porRepo.get(a.repo);
                if (l == null) { l = new ArrayList<>(); porRepo.put(a.repo, l); }
                l.add(a);
            }
            Map<String, JSONArray> datos = new HashMap<>();
            // Plan A: la lista única (no tiene tope de consultas)
            try {
                JSONObject j = new JSONObject(leerSimple(LISTA + "?m=" + (System.currentTimeMillis() / 60000))).getJSONObject("repos");
                for (String repo : porRepo.keySet()) {
                    JSONArray arr = j.optJSONArray(repo);
                    if (arr == null) throw new Exception("falta " + repo);
                    datos.put(repo, arr);
                }
            } catch (Exception e) {
                datos.clear();
                // Plan B: preguntarle a GitHub repositorio por repositorio
                try {
                    for (String repo : porRepo.keySet()) {
                        JSONArray todo = new JSONArray();
                        for (int pagina = 1; pagina <= 6; pagina++) {
                            JSONArray arr = new JSONArray(leerTexto("https://api.github.com/repos/" + DUENO + "/" + repo
                                    + "/releases?per_page=100&page=" + pagina));
                            for (int i = 0; i < arr.length(); i++) todo.put(arr.get(i));
                            if (arr.length() < 100) break;
                        }
                        datos.put(repo, todo);
                    }
                } catch (Exception e2) {
                    error = "espere".equals(e2.getMessage()) ? "espere" : "sin";
                }
            }
            if (error == null) {
                try {
                    for (Map.Entry<String, JSONArray> ent : datos.entrySet()) {
                        JSONArray arr = ent.getValue();
                        List<App> lista = porRepo.get(ent.getKey());
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject r = arr.getJSONObject(i);
                            if (r.optBoolean("draft")) continue;
                            String tag = r.optString("tag_name");
                            JSONArray assets = r.optJSONArray("assets");
                            String url = null; long tam = 0;
                            if (assets != null) for (int k = 0; k < assets.length(); k++) {
                                JSONObject as = assets.getJSONObject(k);
                                if (as.optString("name").toLowerCase().endsWith(".apk")) {
                                    url = as.optString("browser_download_url");
                                    tam = as.optLong("size");
                                    break;
                                }
                            }
                            if (url == null) continue;
                            for (App a : lista) {
                                String v = versionDeEtiqueta(tag, a.prefijo);
                                if (v == null) continue;
                                if (!a.marcada) a.todas = "";
                                a.todas = a.todas + v + ",";
                                if (!a.marcada || comparar(v, a.versionGit) > 0) {
                                    a.versionGit = v;
                                    a.url = url;
                                    a.tamano = tam;
                                    String f = r.optString("published_at", "");
                                    a.fecha = f.length() >= 10 ? f.substring(0, 10) : "";
                                    a.queTrae = r.optString("que_trae", "");
                                    a.marcada = true;
                                }
                            }
                        }
                    }
                } catch (Exception e3) { error = "sin"; }
            }
            for (App a : apps) a.marcada = false;
            final String err = error;
            ui.post(() -> {
                if (err == null) {
                    guardar();
                    revisionVieja = false;
                    aviso.setText("Revisado a las " + new java.text.SimpleDateFormat("h:mm a", new java.util.Locale("es", "CO")).format(new java.util.Date()) + ".");
                } else {
                    revisionVieja = true;
                    String cuando = getSharedPreferences("datos", MODE_PRIVATE).getString("cuando", "antes");
                    aviso.setText("⚠ No pude revisar ahora" + ("espere".equals(err) ? " (GitHub pide esperar)" : " (sin conexión)")
                            + ". Lo que ve es de la revisión del " + cuando + ". Toque ⟳ en un rato.");
                }
                leerCelular();
                pintar();
            });
        }).start();
    }

    // ---------------- Pantalla ----------------

    void pintar() {
        lista.removeAllViews();
        List<App> orden = new ArrayList<>();
        // v24: si ChpApps misma tiene versión nueva, va de primera para no quedarse atrás
        for (App a : apps) if (a.paquete.equals(getPackageName()) && hayNueva(a)) orden.add(a);
        for (App a : apps) if (hayNueva(a) && !orden.contains(a)) orden.add(a);
        for (App a : apps) if (!orden.contains(a) && a.versionCel != null) orden.add(a);
        for (App a : apps) if (!orden.contains(a)) orden.add(a);
        int nuevas = 0;
        for (App a : apps) if (hayNueva(a)) nuevas++;
        resumen.setText(nuevas == 0 ? "Todas al día ✓" : (nuevas == 1 ? "1 app tiene versión nueva" : nuevas + " apps tienen versión nueva"));
        if (revisionVieja) resumen.setText("⚠ No pude revisar (datos viejos)");
        int marcadas = 0;
        for (App a : apps) if (hayNueva(a) && !desmarcadas.contains(a.paquete)) marcadas++;
        botonTodas.setText("ACTUALIZAR MARCADAS (" + marcadas + ")");
        botonTodas.setVisibility(nuevas >= 1 ? View.VISIBLE : View.GONE);
        boolean trabajando = instalando != null || !cola.isEmpty();
        botonParar.setVisibility(trabajando && !pararDespues ? View.VISIBLE : View.GONE);
        if (filtro.isEmpty() && lupaActiva && !buscadas().isEmpty()) { pintarBuscadas(buscadas()); return; }
        int vistas = 0;
        for (App a : orden) {
            if (filtro.isEmpty() || limpiar(a.nombre).contains(filtro) || limpiar(nombreViejo(a.nombre)).contains(filtro)) { lista.addView(tarjeta(a)); vistas++; }
            for (String[] p : PARTES)
                if (p[2].equals(a.paquete) && (filtro.isEmpty() || limpiar(p[0]).contains(filtro))) { lista.addView(tarjeta(a, p)); vistas++; }
        }
        if (vistas == 0 && !filtro.isEmpty()) {
            TextView nada = new TextView(this);
            nada.setText("No hay ninguna app con «" + filtro + "».");
            nada.setTextColor(Color.BLACK);
            nada.setTextSize(17);
            nada.setPadding(dp(8), dp(16), dp(8), dp(8));
            lista.addView(nada);
        }
    }

    View tarjeta(App a) { return tarjeta(a, null); }

    /** parte = null: la app misma; si no, una que viene con ella (mismo instalador, su propio nombre y entrada). */
    View tarjeta(App a, String[] parte) {
        LinearLayout t = new LinearLayout(this);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(12), dp(10), dp(10), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(hayNueva(a) ? Color.parseColor("#E8F5E9") : Color.parseColor("#F5F5F5"));
        g.setStroke(dp(1), Color.parseColor("#9E9E9E"));
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);

        if (parte == null && hayNueva(a) && a != instalando && !cola.contains(a)) {
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(!desmarcadas.contains(a.paquete));
            cb.setScaleX(1.4f);
            cb.setScaleY(1.4f);
            cb.setOnCheckedChangeListener((v, si) -> {
                if (si) desmarcadas.remove(a.paquete); else desmarcadas.add(a.paquete);
                pintar();
            });
            t.addView(cb, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        LinearLayout textos = new LinearLayout(this);
        textos.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(parte == null ? a.nombre : parte[1] + " " + parte[0]);
        n.setTextColor(Color.BLACK);
        n.setTextSize(20);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        textos.addView(n);
        TextView d = new TextView(this);
        d.setTextColor(Color.BLACK);
        d.setTextSize(15);
        String cel = a.versionCel == null ? "No instalada" : "En el celular: " + a.versionCel;
        String git = a.versionGit == null ? "En GitHub: —" : "En GitHub: " + a.versionGit
                + (a.tamano > 0 ? "  (" + Math.max(1, Math.round(a.tamano / 1048576.0)) + " MB)" : "");
        d.setText((parte == null ? "" : "Viene con " + a.nombre + "\n") + cel + "\n" + git + (a.estado.isEmpty() ? "" : "\n" + a.estado));
        textos.addView(d);
        int at = atrasadas(a);
        if (at > 0 && parte == null) {
            TextView r = new TextView(this);
            r.setText(at == 1 ? "Lleva 1 actualización sin hacer" : "Lleva " + at + " actualizaciones sin hacer");
            r.setTextColor(Color.WHITE);
            r.setTextSize(14);
            r.setTypeface(Typeface.DEFAULT_BOLD);
            r.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable gr = new GradientDrawable();
            gr.setColor(Color.parseColor("#C62828"));
            gr.setCornerRadius(dp(6));
            r.setBackground(gr);
            LinearLayout.LayoutParams lr = new LinearLayout.LayoutParams(-2, -2);
            lr.topMargin = dp(4);
            textos.addView(r, lr);
        }
        if (hayNueva(a) && a.queTrae != null && !a.queTrae.trim().isEmpty()) {
            TextView q = new TextView(this);
            q.setText("Qué trae: " + a.queTrae.trim());
            q.setTextColor(Color.parseColor("#0F6E56"));
            q.setTextSize(14);
            q.setMaxLines(3);
            textos.addView(q);
        }
        t.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));

        Button bt;
        if (a == instalando || cola.contains(a)) {
            bt = boton(a == instalando ? "TRABAJANDO…" : "EN FILA", Color.parseColor("#FFB300"), Color.BLACK);
            bt.setEnabled(false);
        } else if (hayNueva(a)) {
            bt = boton("ACTUALIZAR", Color.parseColor("#1B8F3A"), Color.WHITE);
            bt.setOnClickListener(v -> empezar(a));
        } else if (a.versionCel == null) {
            bt = boton("INSTALAR", Color.parseColor("#1565C0"), Color.WHITE);
            bt.setOnClickListener(v -> empezar(a));
            if (a.url == null) bt.setEnabled(false);
        } else {
            bt = boton("ABRIR", Color.parseColor("#E0E0E0"), Color.BLACK);
            bt.setOnClickListener(v -> { if (parte == null) abrirApp(a); else abrirParte(a, parte); });
        }
        t.addView(bt, new LinearLayout.LayoutParams(dp(132), dp(56)));
        t.setOnLongClickListener(v -> {
            if (a.url == null) return true;
            new AlertDialog.Builder(this).setTitle(a.nombre)
                    .setMessage("¿Instalar otra vez la versión " + a.versionGit + " de GitHub?\n(No se borra nada de lo que tiene guardado.)")
                    .setPositiveButton("Instalar otra vez", (x, y) -> empezar(a))
                    .setNegativeButton("Cancelar", null).show();
            return true;
        });
        return t;
    }

    void abrirParte(App a, String[] parte) {
        recordarBusqueda(parte[0]);
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(new android.content.ComponentName(parte[2], parte[3])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { abrirApp(a); }
    }

    void abrirApp(App a) {
        recordarBusqueda(a);
        if (a.paquete.equals(getPackageName())) { Toast.makeText(this, "Ya está abierta 🙂", Toast.LENGTH_SHORT).show(); return; }
        Intent i = getPackageManager().getLaunchIntentForPackage(a.paquete);
        if (i != null) startActivity(i);
        else Toast.makeText(this, "No se pudo abrir " + a.nombre, Toast.LENGTH_SHORT).show();
    }

    void abrirMenu(View ancla) {
        PopupMenu pm = new PopupMenu(this, ancla);
        pm.getMenu().add(0, 1, 0, "⟳ Buscar versiones nuevas");
        pm.getMenu().add(0, 2, 1, "🔓 Permiso para instalar");
        pm.getMenu().add(0, 3, 2, "🌐 Ver las descargas en GitHub");
        pm.getMenu().add(0, 4, 3, "❓ Ayuda");
        pm.getMenu().add(0, 5, 4, "✕ Cerrar");
        pm.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: buscarEnGitHub(); break;
                case 2: abrirPermiso(); break;
                case 3: startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + DUENO + "/mi-barra/releases"))); break;
                case 4: ayuda(); break;
                case 5: finish(); break;
            }
            return true;
        });
        pm.show();
    }

    void ayuda() {
        new AlertDialog.Builder(this).setTitle("Cómo se usa")
                .setMessage("1. La primera vez, dé el permiso (franja amarilla de arriba).\n"
                        + "2. Al abrir, la app revisa sola en GitHub.\n"
                        + "3. Verde «ACTUALIZAR» = hay versión nueva. Tóquelo, o marque las casillas y toque «ACTUALIZAR MARCADAS»: van una tras otra y al final se cierra sola.\n"
                        + "   «TERMINAR DESPUÉS DE ESTA» acaba la que va y se cierra.\n"
                        + "4. Android pregunta «¿Actualizar?». Toque «Actualizar».\n"
                        + "5. Gris «ABRIR» = ya está al día.\n\n"
                        + "Deje el dedo sobre una app para instalarla otra vez.\n"
                        + "Actualizar no borra los archivos que usted tiene guardados.\n"
                        + "Esta app no gasta batería: solo trabaja mientras está abierta.\n\n"
                        + "Si toca un APK en Descargas o WhatsApp, escoja ChpApps y «Siempre»: así no vuelve a salir SAI.")
                .setPositiveButton("Entendido", null).show();
    }

    void abrirPermiso() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // ---------------- Instalar ----------------

    /** v18: para ponerse encima de la pantalla de Xiaomi y seguir solo, Android pide «Mostrar sobre otras apps» (una vez). */
    boolean faltaEncima() {
        if (Settings.canDrawOverlays(this) || getSharedPreferences("v18", MODE_PRIVATE).getBoolean("sinEncima", false)) return false;
        new AlertDialog.Builder(this).setTitle("Un permiso, una sola vez")
                .setMessage("Para actualizar todo solo, sin que usted toque nada, prenda «Mostrar sobre otras apps» para ChpApps.\n\n"
                        + "En Xiaomi prenda también, en Otros permisos, «Mostrar ventanas emergentes mientras se ejecuta en segundo plano».")
                .setPositiveButton("Ir al permiso", (x, y) -> {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { abrirPermiso(); }
                })
                .setNegativeButton("Seguir sin él", (x, y) -> { getSharedPreferences("v18", MODE_PRIVATE).edit().putBoolean("sinEncima", true).apply(); actualizarTodas(); })
                .show();
        return true;
    }

    void actualizarTodas() {
        if (faltaEncima()) return;
        for (App a : apps) if (hayNueva(a) && !desmarcadas.contains(a.paquete) && a != instalando && !cola.contains(a)) cola.add(a);
        if (cola.isEmpty() && instalando == null) { Toast.makeText(this, "No hay ninguna marcada", Toast.LENGTH_LONG).show(); return; }
        tandaEnCurso = true;
        pararDespues = false;
        // ChpApps de último, para no cerrarse a mitad del trabajo
        for (App a : new ArrayList<>(cola)) if (a.paquete.equals(getPackageName())) { cola.remove(a); cola.add(a); }
        siguiente();
    }

    void empezar(App a) {
        recordarBusqueda(a);
        if (!getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this).setTitle("Falta el permiso")
                    .setMessage("Primero prenda «Permitir de esta fuente» para ChpApps. Es una sola vez.")
                    .setPositiveButton("Ir al permiso", (x, y) -> abrirPermiso())
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        if (a == instalando || cola.contains(a)) return;
        cola.add(a);
        siguiente();
    }

    void siguiente() {
        if (instalando != null) { pintar(); return; }
        if (cola.isEmpty()) { pintar(); mostrarFallidas(); return; }
        App prox = cola.get(0);
        long libre = new android.os.StatFs(getFilesDir().getPath()).getAvailableBytes();
        long necesita = Math.max(prox.tamano, 1) * 3 + 500L * 1024 * 1024;
        if (libre < necesita) { sinEspacio(prox, libre, necesita); return; }
        instalando = cola.remove(0);
        instalando.estado = "Bajando…";
        pintar();
        final App a = instalando;
        new Thread(() -> bajarEInstalar(a)).start();
    }

    /** v18: lo único que para la fila: el celular sin espacio. Avisa qué pasó para no dejarlo saturado. */
    void sinEspacio(App a, long libre, long necesita) {
        final int quedan = cola.size();
        cola.clear();
        tandaEnCurso = false;
        a.estado = "⏸ Sin espacio: quedan " + mb(libre) + ", necesita " + mb(necesita);
        pintar();
        String txt = "Se paró para no saturar el celular.\n\nQuedan libres " + mb(libre) + " y para " + a.nombre
                + " hacen falta " + mb(necesita) + " (la app y un margen de seguridad).\n\nFaltaron " + quedan
                + " apps. Libere espacio (fotos, videos, Descargas) y toque otra vez «Actualizar marcadas».";
        volverAlFrente();
        try { new AlertDialog.Builder(this).setTitle("⏸ Sin espacio en el celular").setMessage(txt).setPositiveButton("Entendido", null).show(); }
        catch (Exception e) { Toast.makeText(this, txt, Toast.LENGTH_LONG).show(); }
    }

    static String mb(long b) {
        long m = b / (1024 * 1024);
        return m >= 1024 ? String.format(java.util.Locale.US, "%.1f GB", m / 1024.0) : m + " MB";
    }

    void ponerEstado(App a, String s) {
        ui.post(() -> { a.estado = s; pintar(); });
    }

    void bajarEInstalar(App a) {
        PackageInstaller.Session sesion = null;
        try {
            PackageInstaller pi = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(a.paquete);
            if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            if (Build.VERSION.SDK_INT >= 34) p.setRequestUpdateOwnership(true);   // v18: de aquí en adelante, sin preguntar
            int id = pi.createSession(p);
            sesion = pi.openSession(id);

            HttpURLConnection c = (HttpURLConnection) new URL(a.url).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "ChepeInstalador");
            if (c.getResponseCode() != 200) throw new Exception("La descarga respondió " + c.getResponseCode());
            long total = c.getContentLengthLong();
            if (total <= 0) total = a.tamano;
            try (InputStream in = c.getInputStream();
                 OutputStream out = sesion.openWrite("app.apk", 0, total > 0 ? total : -1)) {
                byte[] buf = new byte[65536];
                long llevo = 0; int n, ultimo = -1;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    llevo += n;
                    if (total > 0) {
                        int pct = (int) (llevo * 100 / total);
                        if (pct != ultimo && pct % 5 == 0) { ultimo = pct; ponerEstado(a, "Bajando " + pct + " %"); }
                    }
                }
                sesion.fsync(out);
            } finally { c.disconnect(); }

            ponerEstado(a, "Instalando…");
            if (a.paquete.equals(getPackageName()))   // v18: al cambiarse a sí mismo, Android lo cierra; se vuelve a abrir solo
                getSharedPreferences("v18", MODE_PRIVATE).edit().putBoolean("meActualice", true).apply();
            Intent i = new Intent(this, EstadoReceiver.class);
            i.setAction("co.jose.chepeinstalador.ESTADO." + id);
            i.putExtra("paquete", a.paquete);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pend = PendingIntent.getBroadcast(this, id, i, flags);
            sesion.commit(pend.getIntentSender());
            sesion.close();
        } catch (Exception e) {
            if (sesion != null) try { sesion.abandon(); } catch (Exception ignored) { }
            final String m = e.getMessage();
            ui.post(() -> terminar(a, false, "No se pudo: " + (m == null ? "error de descarga" : m)));
        }
    }

    /** Lo llama EstadoReceiver cuando Android termina. */
    static void avisarEstado(String paquete, int estado, String mensaje) {
        MainActivity m = yo;
        if (m == null) return;
        m.ui.post(() -> {
            App a = null;
            for (App x : m.apps) if (x.paquete.equals(paquete)) a = x;
            if (a == null) return;
            if (estado == PackageInstaller.STATUS_SUCCESS) m.terminar(a, true, "✓ Listo, quedó actualizada");
            else if (estado == PackageInstaller.STATUS_FAILURE_ABORTED) m.terminar(a, false, "Cancelada");
            else if (estado == PackageInstaller.STATUS_FAILURE_CONFLICT || estado == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                m.terminar(a, false, "No se pudo: la app del celular tiene otra firma. Desinstálela y toque INSTALAR.");
            else if (estado == PackageInstaller.STATUS_FAILURE_STORAGE)
                m.terminar(a, false, "No se pudo: falta espacio en el celular.");
            else m.terminar(a, false, "No se pudo" + (mensaje == null ? "" : ": " + mensaje));
        });
    }

    void terminar(App a, boolean bien, String texto) {
        if (instalando == a) instalando = null;
        leerCelular();
        volverAlFrente();
        if (bien) {
            a.estado = texto;
            a.intentos = 0;
            fallidas.remove(a);
        } else if ("Cancelada".equals(texto) && a.intentos < 1) {
            // v10: el Xiaomi suele cancelar el primer intento; se vuelve a intentar solo una vez
            a.intentos++;
            a.estado = "Reintentando…";
            cola.add(0, a);
            pintar();
            ui.postDelayed(this::siguiente, 1500);
            return;
        } else {
            // v10: no se para toda la fila; sigue con las demás y al final se puede reintentar
            a.estado = texto;
            a.intentos = 0;
            if (!fallidas.contains(a)) fallidas.add(a);
        }
        if (pararDespues && instalando == null) {
            pintar();
            cerrarPronto("⏹ Terminó la que iba. ChpApps se cierra.");
            return;
        }
        pintar();
        siguiente();
    }

    /** v11: después de cada instalación intenta volver al frente (tapa la pantalla de seguridad del Xiaomi). */
    void volverAlFrente() {
        try {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }

    void cerrarPronto(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
        tandaEnCurso = false;
        pararDespues = false;
        ui.postDelayed(() -> { try { finishAndRemoveTask(); } catch (Exception ignored) { } }, 2500);
    }

    /** v10: al terminar la tanda, dice cuáles no quedaron y deja reintentarlas. */
    void mostrarFallidas() {
        if (fallidas.isEmpty()) {
            if (tandaEnCurso) cerrarPronto("✓ Listas todas las marcadas. ChpApps se cierra.");
            return;
        }
        tandaEnCurso = false;
        StringBuilder sb = new StringBuilder();
        for (App a : fallidas) sb.append("• ").append(a.nombre).append(" — ").append(a.estado).append("\n");
        final List<App> otra = new ArrayList<>(fallidas);
        fallidas.clear();
        try {
            new AlertDialog.Builder(this).setTitle("Estas no quedaron")
                    .setMessage(sb.toString() + "\nPuede volver a intentarlo.")
                    .setPositiveButton("🔁 Reintentar", (d, w) -> {
                        for (App a : otra) if (a != instalando && !cola.contains(a)) { a.intentos = 0; cola.add(a); }
                        siguiente();
                    })
                    .setNegativeButton("Cerrar", null).show();
        } catch (Exception ignored) { }
    }
}
