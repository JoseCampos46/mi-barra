package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Mi Inventor 5: amarres por ejes, ángulo, bisagra, paralelo, perpendicular, punto, fijar; planos, ejes y puntos de referencia.
 * Mi Inventor 4: amarrar tocando caras, perforar, cortar (inglete y tope), extruir el boceto a placas;
 * boceto 2D paramétrico (en mm) con lupa, imanes, herramientas de modificar, medir y DXF;
 * estructuras 3D en tubo, ángulo y platina (amarradas por cara),
 * y un mini Excel de medidas que manda en los dos. Lista de corte para comprar barras de 6 m.
 */
public class InventorActivity extends Activity {

    private static final String ULTIMO = "_ultimo";
    private static final float BARRA = 6000f, DISCO = 3f;   // barra de 6 m y lo que se come el disco al cortar
    private static final int ABRIR_ARCHIVO = 41, ABRIR_DXF = 42, GRABAR = 43;
    private static final int FONDO = 0xFF151A26;

    /** Versión que se ve en la pantalla (para saber en cuál va). */
    static final String VERSION = "ChpWork v10.2";
    private final List<Pieza> piezas = new ArrayList<>();
    // versión 5: planos, ejes y puntos de referencia
    private final List<Ref> refs = new ArrayList<>();
    private boolean verEjesPiezas = true;
    private TextView btnTerminar;
    private View raizPrincipal;
    private CasaEditor casa;   // v6.4: la casa con su editor de planta   // v6.2.1: dice 🟩 Pieza cuando el boceto ya tiene su pieza (o es un desarrollo)   // v6.2: lo redondo trae su eje a la vista (se puede ocultar)
    private final Medidas medidas = new Medidas();
    private Vista3D vista;
    private VistaBoceto boceto;
    private LinearLayout lista, listaMedidas;
    private FrameLayout contenedor;
    private View panel2D, panel3D, panelMedidas;
    private final TextView[] pestanas = new TextView[3];
    private final List<TextView> botonesModo3D = new ArrayList<>();
    private int esquina3D = 0;   // v8.6: arrancaba en -1 y la primera vez fallaba
    private boolean ladoDer;
    private String nombreProyecto = "Sin nombre";
    private int escogida = -1;
    private int pestana = 0;
    // versión 4.3: varios bocetos, cada uno en su plano (como en Inventor)
    private final List<Hoja> hojas = new ArrayList<>();
    private Hoja hoja;
    private TextView cabeza2D;

    // deshacer / rehacer: copias livianas del proyecto
    private final List<String> atras = new ArrayList<>(), adelante = new ArrayList<>();

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // v7.9.1: si la app se va a cerrar por un error, primero guarda el trabajo abierto (en _recuperacion) y anota la causa
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
            try { anotarError(android.util.Log.getStackTraceString(ex)); } catch (Throwable ignored) { }
            try { respaldo(); } catch (Throwable ignored) { }
            // v8.6: no se guarda encima de su archivo (lo dañado no se vuelve a abrir); la próxima vez arranca en cero
            try { getPreferences(MODE_PRIVATE).edit().putBoolean("cerroPorError", true).remove("docAct").commit(); } catch (Throwable ignored) { }
            if (antes != null) antes.uncaughtException(th, ex);
        });
        Tema.cargar(this);   // v6.9: pantalla negra o blanca (la que escogió)
        getWindow().setStatusBarColor(FONDO);
        getWindow().setNavigationBarColor(FONDO);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(FONDO);
        raiz.setPadding(dp(4), dp(4), dp(4), dp(4));

        contenedor = new FrameLayout(this);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, 0, 1f);
        raiz.addView(contenedor, cp);
        panel2D = armar2D();
        panel3D = armar3D();
        panelMedidas = armarMedidas();
        contenedor.addView(panel2D, new FrameLayout.LayoutParams(-1, -1));
        contenedor.addView(panel3D, new FrameLayout.LayoutParams(-1, -1));
        contenedor.addView(panelMedidas, new FrameLayout.LayoutParams(-1, -1));
        // versión 6: arriba no hay nada más que el ☰ (todo se escoge ahí)
        TextView menu = boton("☰", 0xEE263238, this::menuPrincipal);
        menu.setTextSize(24);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(dp(48), dp(44));
        mp.gravity = Gravity.TOP | Gravity.LEFT;
        contenedor.addView(menu, mp);
        TextView mas = boton("⋮", 0xEE263238, this::menuMas);   // v6.5: ⋮ a la derecha
        mas.setTextSize(24);
        FrameLayout.LayoutParams mq = new FrameLayout.LayoutParams(dp(48), dp(44));
        mq.gravity = Gravity.TOP | Gravity.RIGHT;
        contenedor.addView(mas, mq);
        // v6.6: 🎥 grabar pantalla y 📷 pantallazo, junto al ⋮, en todas las secciones
        View[] rf = botonesGrabar();
        FrameLayout.LayoutParams rq = new FrameLayout.LayoutParams(dp(56), dp(44));
        rq.gravity = Gravity.TOP | Gravity.RIGHT;
        rq.rightMargin = dp(52 + 54);
        contenedor.addView(rf[0], rq);
        FrameLayout.LayoutParams fq = new FrameLayout.LayoutParams(dp(50), dp(44));
        fq.gravity = Gravity.TOP | Gravity.RIGHT;
        fq.rightMargin = dp(52);
        contenedor.addView(rf[1], fq);
        setContentView(raiz);
        raizPrincipal = raiz;

        hojas.add(Hoja.nueva(1, 0));
        hoja = hojas.get(0);
        boceto.b = hoja.b;
        vista.hojas = hojas;
        // v8.6: ChpWork SIEMPRE arranca en cero (pantalla limpia); el trabajo se abre desde ☰ → Abrir de la librería
        casaDeEjemplo();
        final boolean porError = getPreferences(MODE_PRIVATE).getBoolean("cerroPorError", false);
        getPreferences(MODE_PRIVATE).edit().remove("cerroPorError").remove("docAct").apply();
        aplicarModo();
        pestana = 0;
        mostrar(pestana);
        recalcular();
        marcarGuardado();
        // v8.9: si entró por un ícono (Profile, House, Cut…), va directo a esa sección, sin bienvenida
        final String secc = getIntent() == null ? null : getIntent().getStringExtra(Iconos.EXTRA);
        if (secc != null && !secc.isEmpty()) {
            mostrarInicio();
            contenedor.post(() -> abrirSeccion(secc));
            if (porError) aviso("La vez pasada ChpWork se cerró por un error (quedó anotado en errores.txt). Sus trabajos siguen en la librería");
            return;
        }
        // v6.9: bienvenida y luego la pantalla limpia (se escoge en ☰ en qué trabajar)
        bienvenida(() -> {
            mostrarInicio();
            if (porError) aviso("La vez pasada ChpWork se cerró por un error (quedó anotado en errores.txt). Arrancó en cero; sus trabajos guardados siguen en la librería y hay copia en _recuperacion");
        });
    }

    // ---------------- v6.9: bienvenida y pantalla limpia ----------------

    private View inicio;

    private boolean tieneCopias(String n) {
        if (n == null || !nombreValido(n)) return false;
        File doc = archivoDoc(n);
        long base = Math.max(doc.exists() ? doc.lastModified() : 0, getPreferences(MODE_PRIVATE).getLong("descartado_" + n, 0));
        for (int i = 1; i <= 3; i++) {
            File f = new File(carpetaRec(), limpio(n) + "." + i + ".json");
            if (f.exists() && f.lastModified() > base + 1000) return true;
        }
        return false;
    }

    /** «Aquí tus sueños se hacen realidad»: sale unos 2 segundos (o se quita tocando). */
    private void bienvenida(Runnable despues) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF25344A, 0xFF0B0F16});
        b.setBackground(g);
        b.setClickable(true);
        String[][] ts = {{"📐", "90"}, {"ChpWork", "44"}, {VERSION.replace("ChpWork ", ""), "16"}, {"\nAquí tus sueños\nse hacen realidad", "28"}, {"\nChepe Gallego", "16"}};
        for (String[] t : ts) {
            TextView tv = new TextView(this);
            tv.setText(t[0]);
            tv.setTextSize(Float.parseFloat(t[1]));
            tv.setGravity(Gravity.CENTER);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setTextColor(t[0].equals("ChpWork") ? 0xFFFFB300 : t[1].equals("16") ? 0xFFB0BEC5 : Color.WHITE);
            b.addView(tv);
        }
        FrameLayout raizF = (FrameLayout) getWindow().getDecorView().findViewById(android.R.id.content);
        raizF.addView(b, new FrameLayout.LayoutParams(-1, -1));
        boolean[] listo = {false};
        Runnable quitar = () -> {
            if (listo[0]) return;
            listo[0] = true;
            raizF.removeView(b);
            despues.run();
        };
        b.setOnClickListener(v -> quitar.run());
        b.postDelayed(quitar, 4000);   // v7.1: 4 segundos para alcanzar a leer
    }

    /** Pantalla nueva y limpia: solo el ícono de colores de los ejes. Se quita al escoger algo en ☰. */
    private void mostrarInicio() {
        if (inicio != null || casa != null) return;
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Tema.fondo());
        f.setClickable(true);
        TextView h = new TextView(this);
        h.setText("toque ☰ para escoger\nen qué va a trabajar");
        h.setTextSize(18);
        h.setGravity(Gravity.CENTER);
        h.setTextColor(Tema.negro ? 0xFF607D8B : 0xFF90A4AE);
        f.addView(h, new FrameLayout.LayoutParams(-1, -1));
        View ucs = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(Canvas c) {
                float d = getResources().getDisplayMetrics().density, ox = 18 * d, oy = getHeight() - 18 * d, L = 40 * d;
                p.setStrokeWidth(3 * d);
                p.setTextSize(13 * d);
                p.setFakeBoldText(true);
                p.setColor(0xFFE53935); c.drawLine(ox, oy, ox + L, oy, p); c.drawText("X", ox + L + 3 * d, oy + 5 * d, p);
                p.setColor(0xFF43A047); c.drawLine(ox, oy, ox, oy - L, p); c.drawText("Y", ox - 4 * d, oy - L - 5 * d, p);
                p.setColor(0xFF1E88E5); c.drawLine(ox, oy, ox + L * 0.6f, oy - L * 0.55f, p); c.drawText("Z", ox + L * 0.6f + 3 * d, oy - L * 0.55f, p);
            }
        };
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(dp(90), dp(90));
        up.gravity = Gravity.BOTTOM | Gravity.LEFT;
        f.addView(ucs, up);
        contenedor.addView(f, 3, new FrameLayout.LayoutParams(-1, -1));
        inicio = f;
    }

    private void quitarInicio() {
        if (inicio == null) return;
        contenedor.removeView(inicio);
        inicio = null;
    }

    /** ⬛⬜ Pantalla negra o blanca. */
    private void escogerFondo() {
        new AlertDialog.Builder(this).setTitle("⬛⬜ Color de la pantalla de trabajo")
                .setItems(new String[]{"⬛ Negra (líneas blancas)", "⬜ Blanca (líneas negras)"}, (d, w) -> {
                    Tema.poner(this, w == 0);
                    if (inicio != null) { contenedor.removeView(inicio); inicio = null; mostrarInicio(); }
                    if (boceto != null) boceto.invalidate();
                    if (vista != null) vista.invalidate();
                    aviso(w == 0 ? "⬛ Pantalla negra" : "⬜ Pantalla blanca");
                }).show();
    }

    /** El tutorial de la sección donde está. */
    private int seccionActual() {
        if (casa != null) return Tutorial.CASA;
        if (MONTAJE.equals(modo)) return Tutorial.MONTAJE;
        if (LAMINA.equals(modo)) return esAlu() ? Tutorial.ALUCOBOND : Tutorial.LAMINA;
        return Tutorial.PIEZA;
    }

    @Override
    protected void onResume() {
        super.onResume();
        relojH.removeCallbacks(respaldoCada2);
        relojH.postDelayed(respaldoCada2, 120000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        relojH.removeCallbacks(respaldoCada2);
        // v6.7: al salir a otra app NO se guarda encima del trabajo: va a la copia de recuperación
        respaldo();
        getPreferences(MODE_PRIVATE).edit().putInt("pestana", pestana).apply();
        if (casa != null) getPreferences(MODE_PRIVATE).edit().putString("docAct", casa.nombre).apply();
    }

    private void cerrarApp() {
        if (!hayCambios()) {
            new AlertDialog.Builder(this).setMessage("¿Cerrar ChpWork?")
                    .setPositiveButton("✕ Cerrar", (d, w) -> finish())
                    .setNegativeButton("Seguir", null).show();
            return;
        }
        siGuarda(this::finish);
    }

    // =====================================================================
    //   v6.7: ¿Guardar cambios? (Guardar / No guardar) y copia de recuperación
    // =====================================================================

    private String guardadoTxt = null;   // cómo quedó el documento la última vez que se guardó o se abrió
    private String ultimoRespaldo = null;
    private final Runnable respaldoCada2 = new Runnable() {
        @Override public void run() { respaldo(); relojH.postDelayed(this, 120000); }
    };

    /** El documento como texto, sin lo que solo es "dónde estoy mirando". */
    private String huella() {
        try {
            if (casa != null) return casa.texto();
            JSONObject o = proyecto(true);
            o.remove("hojaAct");
            return o.toString();
        } catch (Exception e) { return ""; }
    }

    private String nombreAbierto() { return casa != null ? casa.nombre : nombreProyecto; }

    private boolean nombreValido(String n) { return n != null && !n.isEmpty() && !"Sin nombre".equals(n) && !n.startsWith("_"); }

    void marcarGuardado() {
        if (casa != null) { casa.marcarGuardado(); return; }
        guardadoTxt = huella();
    }

    boolean hayCambios() {
        if (casa != null) return casa.hayCambios();
        if (!nombreValido(nombreProyecto)) return false;
        return guardadoTxt != null && !guardadoTxt.equals(huella());
    }

    private void guardarAbierto() {
        if (casa != null) { casa.guardar(); aviso("💾 «" + casa.nombre + "» guardada"); }
        else guardarDoc(false);
    }

    /** Antes de pasar a otra sección o salir: si hay cambios, pregunta. Guardar / No guardar (decisión suya). */
    void siGuarda(Runnable seguir) {
        if (!hayCambios()) { seguir.run(); return; }
        String n = nombreAbierto();
        new AlertDialog.Builder(this).setTitle("💾 ¿Desea guardar?")
                .setMessage("«" + n + "» tiene cambios que no se han guardado.")
                .setPositiveButton("💾 Guardar", (d, w) -> { guardarAbierto(); seguir.run(); })
                .setNegativeButton("No guardar", (d, w) -> {
                    getPreferences(MODE_PRIVATE).edit().putLong("descartado_" + n, System.currentTimeMillis()).apply();
                    seguir.run();
                })
                .setNeutralButton("Cancelar", null)
                .setCancelable(false).show();
    }

    private File carpetaRec() {
        File f = new File(carpetaProyecto(), "_recuperacion");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    /** Copia de recuperación: aparte del archivo guardado; se guardan las 3 últimas. Nunca toca lo guardado. */
    void respaldo() {
        try {
            String n = nombreAbierto();
            if (!nombreValido(n)) return;
            String t;
            if (casa != null) t = casa.texto();
            else t = proyecto(true).toString();
            if (t.equals(ultimoRespaldo)) return;
            if (!hayCambios()) { ultimoRespaldo = t; return; }   // igual a lo guardado: no hace falta copia
            File c = carpetaRec();
            String b = limpio(n);
            new File(c, b + ".3.json").delete();
            new File(c, b + ".2.json").renameTo(new File(c, b + ".3.json"));
            new File(c, b + ".1.json").renameTo(new File(c, b + ".2.json"));
            try (FileWriter w = new FileWriter(new File(c, b + ".1.json"))) { w.write(t); }
            ultimoRespaldo = t;
        } catch (Exception ignored) { }
    }

    /** Al abrir: si quedó una copia más nueva que lo guardado (se cerró sin guardar o hubo un error), pregunta. */
    void ofrecerRecuperar(String n) {
        if (!nombreValido(n)) return;
        File doc = archivoDoc(n);
        long base = Math.max(doc.exists() ? doc.lastModified() : 0, getPreferences(MODE_PRIVATE).getLong("descartado_" + n, 0));
        List<File> copias = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            File f = new File(carpetaRec(), limpio(n) + "." + i + ".json");
            if (f.exists() && f.lastModified() > base + 1000) copias.add(f);
        }
        if (copias.isEmpty()) return;
        SimpleDateFormat hf = new SimpleDateFormat("d MMM · h:mm a", new Locale("es"));
        String[] it = new String[copias.size()];
        for (int i = 0; i < it.length; i++) it[i] = "♻ Copia de " + hf.format(new Date(copias.get(i).lastModified())) + (i == 0 ? "  (la más nueva)" : "");
        new AlertDialog.Builder(this).setTitle("♻ «" + n + "» tiene trabajo sin guardar")
                .setItems(it, (d, w) -> recuperar(copias.get(w)))
                .setNegativeButton("Dejar lo guardado", (d, w) ->
                        getPreferences(MODE_PRIVATE).edit().putLong("descartado_" + n, System.currentTimeMillis()).apply())
                .setCancelable(false).show();
    }

    private void recuperar(File f) {
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (casa != null) {
                casa.cargarRecuperado(CasaPlano.deJson(o.optJSONObject("plano")));
            } else {
                atras.clear(); adelante.clear();
                cargar(o);
                aplicarModo();
                vista.encuadrar();
                boceto.encuadrar();
                recalcular();
            }
            aviso("♻ Recuperado. Todavía NO está guardado: toque 💾 Guardar si lo quiere conservar");
        } catch (Exception e) { aviso("No se pudo recuperar esa copia"); }
    }

    @Override
    public void onBackPressed() {
        if (casa != null) { siGuarda(this::finish); return; }
        if (toquePanel) { cerrarPanel(); aviso("Cancelado"); return; }
        if (vista.pideToque != null) { vista.pideToque = null; vista.hojaResaltada = -1; vista.bordesNaranja = null; vista.invalidate(); aviso("Cancelado"); return; }
        if (barra3D != null && barra3D.getVisibility() == View.VISIBLE) { cerrarPanel(); return; }
        if (pestana == 0 && boceto.modo != VistaBoceto.VER) { listo2D(); return; }
        if (pestana == 0 && (!boceto.sel.isEmpty() || !boceto.selPts.isEmpty())) { boceto.limpiarSeleccion(); return; }
        siGuarda(this::finish);
    }

    private void mostrar(int k) {
        pestana = k;
        panel2D.setVisibility(k == 0 ? View.VISIBLE : View.GONE);
        panel3D.setVisibility(k == 1 ? View.VISIBLE : View.GONE);
        panelMedidas.setVisibility(k == 2 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 3; i++) if (pestanas[i] != null) colorear(pestanas[i], i == k ? 0xFF1E88E5 : 0xFF37474F);
        if (k == 2) pintarMedidas();
    }

    // ---------------- Ayudas ----------------

    private LinearLayout.LayoutParams peso() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
        p.setMargins(dp(2), 0, dp(2), 0);
        return p;
    }

    // v7.6: ícono arriba y el comando en inglés abajo (como AutoCAD)
    private static final Map<String, String> ICONOS = new HashMap<>();
    static {
        String[] d = {"LINE","╱","PLINE","⋀","RECTANG","▭","CIRCLE","◯","ARC","◠","POLYGON","⬡","TEXT","A","ORTHO","┼","POLAR","✳","TUBE","⧈","WALL","▥","CALCO DXF","📐",
            "ERASE","⌫","MOVE","✥","COPY","⧉","ROTATE","↻","OFFSET","⫴","TRIM","✂","EXTEND","⇥","MIRROR","⇋","FILLET","◜","CHAMFER","◸","ARRAY","⁙","SCALE","⤢",
            "REGION","▣","SUBTRACT","⊖","UNION","⊕","JOIN","⛓","EXPLODE","✸","BREAK","⫶","LENGTHEN","↔","STRETCH","⇲",
            "LINEAR","⟷","ALIGNED","⤡","ANGULAR","∠","CONTINUE","⇉","DIAMETER","⌀","RADIUS","R","DIVIDE","÷","BASELINE","⫦","PUNTO-LÍNEA","⊢","PARALELAS","∥","DIST","📏","AREA","▦","ANGLE","∡","DELCON","✕",
            "HORIZONTAL","━","VERTICAL","┃","PERPEND.","⊥","PARALLEL","∥","EQUAL","=","COINCIDENT","◉","TANGENT","⌒","FIX","🔒","MARKS","👁","DOCTOR","✚",
            "ORIGIN","⊙","PLANO","▱","3D UCS","⊿"};
        for (int i = 0; i + 1 < d.length; i += 2) ICONOS.put(d[i], d[i + 1]);
    }

    /** "LINE\nLínea" → "╱\nLINE". Si no conoce el comando, lo deja igual. */
    static String ico(String txt) {
        int n = txt.indexOf('\n');
        if (n < 0) return txt;
        String cmd = txt.substring(0, n).trim();
        String limpio = cmd.replaceFirst("^[0-9]+ ", "");
        String ic = ICONOS.get(limpio);
        if (ic == null) return txt;
        String resto = txt.substring(n + 1);
        if ("POLAR".equals(limpio) && resto.endsWith("°")) limpio = "POLAR " + resto;
        return ic + "\n" + limpio;
    }

    private TextView boton(String txt, int color, Runnable r) {
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(Color.WHITE);
        t.setTextSize(12);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        colorear(t, color);
        if (r != null) t.setOnClickListener(v -> r.run());
        return t;
    }

    private void colorear(TextView t, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(9));
        t.setBackground(g);
    }

    private LinearLayout fila(View... vs) {
        LinearLayout l = new LinearLayout(this);
        for (View v : vs) l.addView(v, peso());
        return l;
    }

    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private Pieza porId(int id) {
        for (Pieza p : piezas) if (p.id == id) return p;
        return null;
    }

    private Map<Integer, Pieza> mapa() {
        Map<Integer, Pieza> m = new HashMap<>();
        for (Pieza p : piezas) m.put(p.id, p);
        return m;
    }

    private int nuevoId() {
        int m = 0;
        for (Pieza p : piezas) m = Math.max(m, p.id);
        return m + 1;
    }

    // ---------------- Deshacer ----------------

    /** Guarda una copia antes de cambiar algo. */
    /** v6.7: en qué ambiente se hizo cada paso (un boceto o la pieza/montaje). «Atrás» solo deshace en el ambiente donde está. */
    private String ambiente() { return pestana == 0 && hoja != null ? "B" + hoja.id : "P"; }

    private static final char SEP = '\u0001';

    private static String jsonDe(String guardado) { int i = guardado.indexOf(SEP); return i >= 0 ? guardado.substring(i + 1) : guardado; }

    private static String ambDe(String guardado) { int i = guardado.indexOf(SEP); return i >= 0 ? guardado.substring(0, i) : ""; }

    private void antes() {
        try {
            atras.add(ambiente() + SEP + proyecto(false).toString());
            if (atras.size() > 60) atras.remove(0);
            adelante.clear();
        } catch (Exception ignored) {}
    }

    private void deshacer() {
        if (atras.isEmpty() || !ambiente().equals(ambDe(atras.get(atras.size() - 1)))) {
            aviso(pestana == 0 ? "↶ No hay más para deshacer en este boceto (la pieza no se toca)" : "No hay nada para deshacer");
            return;
        }
        try {
            adelante.add(ambiente() + SEP + proyecto(false).toString());
            cargarSinPerderCalcos(new JSONObject(jsonDe(atras.remove(atras.size() - 1))));
            recalcular();
        } catch (Exception e) { aviso("No se pudo deshacer"); }
    }

    private void rehacer() {
        if (adelante.isEmpty() || !ambiente().equals(ambDe(adelante.get(adelante.size() - 1)))) { aviso("No hay nada para rehacer"); return; }
        try {
            atras.add(ambiente() + SEP + proyecto(false).toString());
            cargarSinPerderCalcos(new JSONObject(jsonDe(adelante.remove(adelante.size() - 1))));
            recalcular();
        } catch (Exception e) { aviso("No se pudo rehacer"); }
    }

    /** Volver a la copia que se acaba de guardar (cuando algo no cuadró). */
    private void revertir() {
        if (atras.isEmpty()) return;
        try { cargarSinPerderCalcos(new JSONObject(jsonDe(atras.remove(atras.size() - 1)))); } catch (Exception ignored) {}
    }

    // ---------------- Todo se recalcula desde la tablita ----------------

    private void fijos() {
        medidas.fijos.clear();
        float total = 0;
        for (Pieza p : piezas) { medidas.fijos.put("T" + p.id, (double) p.largo); total += p.largo; }
        medidas.fijos.put("total", (double) total);
        medidas.fijos.put("piezas", (double) piezas.size());
    }

    /** Tablita → piezas 3D → boceto 2D. Devuelve true si el boceto cuadró. */
    private boolean recalcular() {
        fijos();
        medidas.calcular();
        String err = null;
        for (Pieza p : piezas) { String e = p.aplicarFormulas(medidas); if (err == null) err = e; }
        fijos();
        medidas.calcular();
        seguirPiezas();
        for (Hoja h : hojas) if (h != hoja) h.b.resolver(medidas, -1);
        boolean ok = boceto.b.resolver(medidas, -1);
        boceto.calco = hoja == null ? null : hoja.calco;
        boceto.limitarCara = hoja != null && hoja.pieza >= 0 && !esDesarrollo(hoja);
        boceto.verCalco = hoja == null || hoja.verCalco;
        boceto.revisar();
        pintarCabeza();
        actualizarPlacas();
        actualizarMaquinados();
        resolverLazos();   // v8.6: los amarres se quedan puestos
        pintarOps();
        boceto.invalidate();
        vista.escogida = escogida;
        lineasDoblez();
        vista.ejesVer = null;
        if (verEjesPiezas) {
            List<float[][]> ls = new ArrayList<>();
            for (EjeC e : ejesCandidatos()) if (e.pieza >= 0) ls.add(new float[][]{e.a, e.b});
            vista.ejesVer = ls;
        }
        vista.invalidate();
        pintarLista();
        if (pestana == 2) pintarMedidas();
        if (err != null) aviso("⚠ " + err);
        return ok;
    }

    // =====================================================================
    //                              BOCETO 2D
    // =====================================================================

    // Versión 3: abajo van 4 grupos (Dibujar, Modificar, Amarrar, Medir); cada uno muestra sus herramientas.
    // v7.3: cintas como AutoCAD: Draw, Modify, Dimension, Param (amarres) y UCS
    private static final int G_DIBUJAR = 0, G_MODIFICAR = 1, G_COTAS = 2, G_AMARRAR = 3, G_UCS = 4;
    private int grupo2D = G_DIBUJAR;
    private final TextView[] botonesGrupo = new TextView[4];
    private boolean herrAbiertas;   // v7.7: las herramientas se abren al tocar la pestaña y se recogen al escoger
    private LineaComandos lc;
    private View vistaOps;
    private final TextView[] botonesOsnap = new TextView[8];
    private String ultimoComando;
    private Runnable repetirUltimo;
    private int cotaPref;   // v7.3: 0 pregunta · 1 LINEAR (horizontal o vertical sola) · 2 ALIGNED
    private LinearLayout cajaHerr, casilla;
    private EditText casilla1, casilla2;
    private int ultimoModoCasilla = -1;
    private TextView casillaEt1, casillaEt2;
    private String herrActiva = "Ver";
    private final Map<String, TextView> botonesHerr = new HashMap<>();
    private double ultDesfase = 50, ultRadio = 20, ultChaflan = 20;

    private View armar2D() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        boceto = new VistaBoceto(this);
        boceto.medidas = medidas;
        boceto.orto = getPreferences(MODE_PRIVATE).getBoolean("orto", false);
        boceto.oyente = new VistaBoceto.Oyente() {
            @Override public void antes() { InventorActivity.this.antes(); }
            @Override public void cambio() { boceto.b.resolver(medidas, -1); boceto.revisar(); pintarCabeza(); boceto.invalidate(); }
            @Override public void pedirCota(Boceto.Restr nueva) { InventorActivity.this.pedirCota(nueva, null); }
            @Override public void pedirDistancia(int p1, int p2) { InventorActivity.this.pedirDistancia(p1, p2); }
            @Override public void editarCota(Boceto.Restr r) { InventorActivity.this.editarCota(r); }
            @Override public void pedirTexto(double x, double y) { InventorActivity.this.pedirTexto(x, y); }
            @Override public void seleccion() { }
            @Override public void aviso(String s) { InventorActivity.this.aviso(s); }
        };
        // versión 4.3: arriba dice qué boceto es, en qué plano y si ya está completo
        cabeza2D = new TextView(this);
        cabeza2D.setTextColor(Color.WHITE);
        cabeza2D.setTextSize(13);
        cabeza2D.setPadding(dp(56), dp(5), dp(165), dp(5));
        GradientDrawable gc = new GradientDrawable();
        gc.setColor(0xFF1A2F4A);
        gc.setCornerRadius(dp(8));
        cabeza2D.setBackground(gc);
        cabeza2D.setOnClickListener(v -> menuBocetos());
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-1, -2);
        chp.bottomMargin = dp(4);
        l.addView(cabeza2D, chp);
        // v7.3: la fila de referencias a objetos (Object Snaps), siempre a la vista
        l.addView(armarOsnap(), new LinearLayout.LayoutParams(-1, dp(32)));
        l.addView(boceto, new LinearLayout.LayoutParams(-1, 0, 1f));
        // v7.3: la línea de comandos con su mini teclado
        lc = new LineaComandos(this);
        lc.oyente = new LineaComandos.Oyente() {
            @Override public void enter(String t) { enterComando(t); }
            @Override public void esc() { cancelar2D(); lc.historial("*Cancelado*"); }
            @Override public void tecladoCambio(boolean ver) { InventorActivity.this.tecladoCambio(ver); }
        };
        boceto.alAyuda = s -> lc.indicacion(s);
        LinearLayout.LayoutParams lcp = new LinearLayout.LayoutParams(-1, -2);
        lcp.topMargin = dp(3);
        l.addView(lc, lcp);

        // la casilla para escribir medidas (línea, rectángulo, círculo, polígono)
        casilla = new LinearLayout(this);
        casilla.setGravity(Gravity.CENTER_VERTICAL);
        casillaEt1 = etiquetaCasilla();
        casilla1 = campoCasilla();
        casillaEt2 = etiquetaCasilla();
        casilla2 = campoCasilla();
        casilla.addView(casillaEt1, new LinearLayout.LayoutParams(-2, -1));
        casilla.addView(casilla1, new LinearLayout.LayoutParams(0, -1, 1f));
        casilla.addView(casillaEt2, new LinearLayout.LayoutParams(-2, -1));
        casilla.addView(casilla2, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView ok = boton("OK", 0xFF2E7D32, this::okCasilla);
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(dp(56), -1);
        okp.leftMargin = dp(4);
        casilla.addView(ok, okp);
        casilla.setVisibility(View.GONE);   // v7.3: las medidas se escriben en la línea de comandos

        // los 4 grupos
        LinearLayout grupos = new LinearLayout(this);
        filaGrupos = grupos;
        String[] ng = {"Draw ▾", "Modify ▾", "Dimension ▾", "Constrain ▾"};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            botonesGrupo[i] = boton(ng[i], 0xFF37474F, () -> tocarPestana(k));
            botonesGrupo[i].setTextSize(12);
            grupos.addView(botonesGrupo[i], peso());
        }
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(34));
        gp.topMargin = dp(4);
        l.addView(grupos, gp);

        cajaHerr = new LinearLayout(this);
        cajaHerr.setOrientation(LinearLayout.VERTICAL);
        cajaHerr.setVisibility(View.GONE);   // v7.7: recogidas hasta que toque una pestaña
        l.addView(cajaHerr, new LinearLayout.LayoutParams(-1, -2));

        // fila fija
        // v7.3: fila fija como AutoCAD
        LinearLayout f = new LinearLayout(this);
        f.addView(boton("↶\nUNDO", 0xFF5E35B1, this::deshacer), peso());
        f.addView(boton("↷\nREDO", 0xFF5E35B1, this::rehacer), peso());
        f.addView(boton("⛶\nZOOM E", 0xFF1565C0, () -> { boceto.guardarVista(); boceto.encuadrar(); lc.historial("ZOOM EXTENTS"); }), peso());
        f.addView(boton("🔍\nZOOM W·A", 0xFF1565C0, this::menuZoom), peso());
        f.addView(boton("⎋\nESC", 0xFF6D4C41, () -> { cancelar2D(); lc.historial("*Cancelado*"); }), peso());
        f.addView(boton("🟩\nPART", 0xFF00695C, this::volverPieza), peso());   // v6.7: vuelve a la pieza sin borrar nada
        btnTerminar = boton("✔\nFINISH", 0xFF2E7D32, this::listoTodo);
        f.addView(btnTerminar, peso());
        for (int i = 0; i < f.getChildCount(); i++) ((TextView) f.getChildAt(i)).setTextSize(10);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(44));
        fp.topMargin = dp(4);
        l.addView(f, fp);
        // versión 4.2: la lista de operaciones (se abre y se cierra)
        vistaOps = armarOps();
        l.addView(vistaOps);
        svOps = new ScrollView(this);
        listaOps = new LinearLayout(this);
        listaOps.setOrientation(LinearLayout.VERTICAL);
        svOps.addView(listaOps);
        // v7.7: la lista no ocupa el dibujo: se abre a pantalla completa al tocar la barra
        grupo2D(G_DIBUJAR);
        return l;
    }

    private TextView etiquetaCasilla() {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(4), 0, dp(4), 0);
        return t;
    }

    private EditText campoCasilla() {
        EditText e = new EditText(this);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setTextColor(Color.BLACK);
        e.setHintTextColor(0xFF90A4AE);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setPadding(dp(8), 0, dp(8), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(7));
        e.setBackground(g);
        // v6.4: sin el teclado del celular; sale el teclado propio de ChpWork
        e.setShowSoftInputOnFocus(false);
        e.setFocusable(false);
        e.setOnClickListener(v -> Teclado.pedirFormula(this, "Escriba la medida", Teclado.tx(e), t -> e.setText(t)));
        return e;
    }

    /** Muestra el grupo de herramientas (Dibujar, Modificar, Amarrar o Medir). */
    private LinearLayout filaGrupos;

    private void grupo2D(int k) {
        grupo2D = k;
        boolean des = esDesarrollo(hoja);   // v6.5: el desarrollo no lleva herramientas de dibujo, solo para sacarlo
        if (filaGrupos != null) filaGrupos.setVisibility(des ? View.GONE : View.VISIBLE);
        if (cajaHerr != null) cajaHerr.setVisibility(des || herrAbiertas ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) colorear(botonesGrupo[i], i == k && herrAbiertas ? 0xFF1E88E5 : 0xFF263238);
        cajaHerr.removeAllViews();
        botonesHerr.clear();
        List<Object[]> h = new ArrayList<>();   // {texto, color, acción}
        int gris = 0xFF2B3A55, verde = gris;   // v7.3: como las cintas de AutoCAD; solo se prende lo que está trabajando
        if (des) {
            h.add(new Object[]{"🖨\nPDF", 0xFFC62828, (Runnable) this::pdf2D});
            h.add(new Object[]{"🖼\nPNG", 0xFF6A1B9A, (Runnable) () -> png2D(false)});
            h.add(new Object[]{"📐\nDXF", 0xFF1565C0, (Runnable) this::exportarDxf});
            h.add(new Object[]{"💬\nWhatsApp", 0xFF25A244, (Runnable) () -> png2D(true)});
            h.add(new Object[]{"↩\nVolver a\nla lámina", 0xFF2E7D32, (Runnable) this::terminarBoceto});
        } else h.addAll(herramientas(k));
        LinearLayout fila = null;
        for (int i = 0; i < h.size(); i++) {
            if (i % 6 == 0) {
                fila = new LinearLayout(this);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(46));
                p.topMargin = dp(3);
                cajaHerr.addView(fila, p);
            }
            Object[] o = h.get(i);
            String txt = (String) o[0];
            final Runnable accion = (Runnable) o[2];
            final boolean esDes = des;
            TextView t = boton(ico(txt), (Integer) o[1], () -> { if (!esDes) cerrarHerr(); accion.run(); });
            t.setTextSize(10);
            t.setTag(o[1]);
            botonesHerr.put(txt.substring(txt.indexOf('\n') + 1), t);
            fila.addView(t, peso());
        }
        // la última fila se rellena para que los botones no queden anchos
        if (fila != null) for (int i = h.size() % 6; i > 0 && i < 6; i++) fila.addView(new View(this), peso());
        if (k != G_DIBUJAR) {
            if (boceto.modo != VistaBoceto.VER) { boceto.ponerModo(VistaBoceto.VER); herrActiva = "Ver"; }
        }
        boceto.medicion = null;
        boceto.lineaMedida = null;
        marcarHerr();
        mostrarCasilla();
    }


    /** v8.7: las herramientas de cada pestaña del boceto {texto, color, acción} (las usan los botones y los atajos del teclado). */
    private List<Object[]> herramientas(int k) {
        List<Object[]> h = new ArrayList<>();
        int gris = 0xFF2B3A55, verde = gris;
        switch (k) {
            case G_DIBUJAR:
                if (PIEZA.equals(modo) && hoja != null && hoja.pieza < 0)   // v7.5: tubo de una vez (sin dibujar)
                    h.add(new Object[]{"TUBE\nTubo", 0xFFEF6C00, (Runnable) this::tuboRapido});
                h.add(new Object[]{"LINE\nLínea", gris, (Runnable) () -> herr("Línea", VistaBoceto.LINEA)});
                h.add(new Object[]{"PLINE\nPolilínea", gris, (Runnable) () -> { herr("Polilínea", VistaBoceto.LINEA); boceto.polilinea = true; }});
                h.add(new Object[]{"RECTANG\nRectángulo", gris, (Runnable) () -> herr("Rectángulo", VistaBoceto.RECT)});
                h.add(new Object[]{"CIRCLE\nCírculo", gris, (Runnable) () -> herr("Círculo", VistaBoceto.CIRCULO)});
                h.add(new Object[]{"ARC\nArco", gris, (Runnable) () -> herr("Arco", VistaBoceto.ARCO)});
                h.add(new Object[]{"POLYGON\nPolígono", gris, (Runnable) () -> herr("Polígono", VistaBoceto.POLIGONO)});
                h.add(new Object[]{"TEXT\nTexto", gris, (Runnable) () -> herr("Texto", VistaBoceto.TEXTO)});
                h.add(new Object[]{"ORTHO\nOrto", boceto.orto ? 0xFF1E88E5 : gris, (Runnable) this::orto});
                h.add(new Object[]{"POLAR\n" + (boceto.polar ? Pieza.n((float) boceto.polarAng) + "°" : "Polar"), boceto.polar ? 0xFF1E88E5 : gris, (Runnable) this::polar});
                h.add(new Object[]{"CALCO DXF\nInsertar DXF", hoja != null && hoja.calco != null ? 0xFF1E88E5 : gris, (Runnable) this::menuCalco});
                h.add(new Object[]{"WALL\nPared tubo", gris, (Runnable) this::pared});
                break;
            case G_MODIFICAR:
                h.add(new Object[]{"ERASE\nBorrar", gris, (Runnable) this::borrar2D});
                h.add(new Object[]{"MOVE\nMover", gris, (Runnable) this::moverSel});
                h.add(new Object[]{"COPY\nCopiar", gris, (Runnable) this::copiarSel});
                h.add(new Object[]{"ROTATE\nRotar", gris, (Runnable) this::rotarSel});
                h.add(new Object[]{"OFFSET\nDesfase", gris, (Runnable) this::desfase});
                h.add(new Object[]{"TRIM\nRecortar", gris, (Runnable) this::recortar});
                h.add(new Object[]{"EXTEND\nExtender", gris, (Runnable) this::extender});
                h.add(new Object[]{"MIRROR\nEspejo (línea)", gris, (Runnable) this::espejoSel});
                h.add(new Object[]{"FILLET\nEmpalme", gris, (Runnable) () -> esquina(true)});
                h.add(new Object[]{"CHAMFER\nChaflán", gris, (Runnable) () -> esquina(false)});
                h.add(new Object[]{"RECT PATTERN\nArreglo", gris, (Runnable) () -> arregloLineal(null)});
                h.add(new Object[]{"CIRC PATTERN\nCircular", gris, (Runnable) () -> arregloCircular(null)});
                h.add(new Object[]{"SCALE\nEscalar", gris, (Runnable) this::escalarSel});
                h.add(new Object[]{"REGION\nRegión", gris, (Runnable) this::region});
                h.add(new Object[]{"SUBTRACT\nSustraer", gris, (Runnable) this::sustraer});
                h.add(new Object[]{"UNION\nUnir figuras", gris, (Runnable) this::unirFiguras});
                h.add(new Object[]{"JOIN\nUnir líneas", gris, (Runnable) this::unirLineas});
                h.add(new Object[]{"EXPLODE\nDescomponer", gris, (Runnable) this::descomponer});
                h.add(new Object[]{"BREAK\nPartir", gris, (Runnable) this::partir});
                h.add(new Object[]{"LENGTHEN\nLongitud", gris, (Runnable) this::longitud});
                h.add(new Object[]{"STRETCH\nArrastrar", gris, (Runnable) () -> herr("Arrastrar", VistaBoceto.MOVER)});
                break;
            case G_COTAS:
                h.add(new Object[]{"1 LINEAR\nhoriz./vertical", gris, (Runnable) () -> { cotaPref = 1; herr("horiz./vertical", VistaBoceto.COTA); }});
                h.add(new Object[]{"2 ALIGNED\nalineada", gris, (Runnable) () -> { cotaPref = 2; herr("alineada", VistaBoceto.COTA); }});
                h.add(new Object[]{"3 ANGULAR\nángulo", gris, (Runnable) this::cotaAngulo});
                h.add(new Object[]{"4 CONTINUE\ncontinua", gris, (Runnable) () -> cotasSeguidas(false)});
                h.add(new Object[]{"5 DIAMETER\ndiámetro", gris, (Runnable) () -> { cotaPref = 0; herr("diámetro", VistaBoceto.COTA); }});
                h.add(new Object[]{"6 RADIUS\nradio", gris, (Runnable) () -> { cotaPref = 0; herr("radio", VistaBoceto.COTA); }});
                h.add(new Object[]{"7 DIVIDE\npartes iguales", gris, (Runnable) this::dividir});
                h.add(new Object[]{"BASELINE\nlínea base", gris, (Runnable) () -> cotasSeguidas(true)});
                h.add(new Object[]{"PUNTO-LÍNEA\ndistancia", gris, (Runnable) this::cotaPuntoLinea});
                h.add(new Object[]{"PARALELAS\nentre dos", gris, (Runnable) this::cotaParalelas});
                h.add(new Object[]{"DIST\nmedir", gris, (Runnable) this::medirDistancia});
                h.add(new Object[]{"AREA\nmedir área", gris, (Runnable) this::medirArea});
                h.add(new Object[]{"ANGLE\nmedir ángulo", gris, (Runnable) this::medirAngulo});
                h.add(new Object[]{"DELCON\nquitar cota", gris, (Runnable) this::amarrar2D});
                break;
            case G_AMARRAR:
                h.add(new Object[]{"HORIZONTAL\nHorizontal", verde, (Runnable) () -> amarrar(Boceto.HORIZ)});
                h.add(new Object[]{"VERTICAL\nVertical", verde, (Runnable) () -> amarrar(Boceto.VERT)});
                h.add(new Object[]{"PERPEND.\n90°", verde, (Runnable) () -> amarrar(Boceto.PERP)});
                h.add(new Object[]{"PARALLEL\nParalela", verde, (Runnable) () -> amarrar(Boceto.PARAL)});
                h.add(new Object[]{"EQUAL\nIgual", verde, (Runnable) () -> amarrar(Boceto.IGUAL)});
                h.add(new Object[]{"COINCIDENT\nUnir punto", verde, (Runnable) () -> amarrar(Boceto.COINC)});
                h.add(new Object[]{"TANGENT\nTangente", verde, (Runnable) () -> amarrar(Boceto.TANG)});
                h.add(new Object[]{"FIX\nFijo", verde, (Runnable) () -> amarrar(Boceto.FIJO)});
                h.add(new Object[]{"SYMMETRIC\nSimetría", verde, (Runnable) this::amarreSimetria});
                h.add(new Object[]{"DELCON\nQuitar", gris, (Runnable) this::amarrar2D});
                h.add(new Object[]{"MARKS\nMarcas", boceto.marcas ? 0xFF1E88E5 : gris, (Runnable) () -> { boceto.marcas = !boceto.marcas; boceto.invalidate(); grupo2D(G_AMARRAR); }});
                h.add(new Object[]{"ORIGIN\nAl 0,0", gris, (Runnable) this::alCero});
                h.add(new Object[]{"DOCTOR\nrevisar", 0xFF388E3C, (Runnable) this::doctor});
                break;
            default:
                break;
        }
        return h;
    }

    // ---------------- v8.7: atajos de teclado como AutoCAD (portátil con BlueStacks o teclado físico) ----------------

    private Map<String, String> atajos;
    private String teclas = "";

    private static final String PGP_INICIAL =
            "; ChpWork · atajos del teclado (como el acad.pgp de AutoCAD)\n"
            + "; Escriba el atajo, una coma y el comando con asterisco. Las líneas con ; son notas.\n"
            + "; Después de cambiarlo, cierre y abra ChpWork.\n"
            + "L,  *LINE\nPL, *PLINE\nREC, *RECTANG\nC,  *CIRCLE\nA,  *ARC\nPOL, *POLYGON\nT,  *TEXT\n"
            + "E,  *ERASE\nM,  *MOVE\nCO, *COPY\nCP, *COPY\nRO, *ROTATE\nO,  *OFFSET\nTR, *TRIM\nEX, *EXTEND\nMI, *MIRROR\n"
            + "F,  *FILLET\nCHA, *CHAMFER\nAR, *RECT PATTERN\nARC2, *CIRC PATTERN\nSC, *SCALE\nREG, *REGION\nSU, *SUBTRACT\nUNI, *UNION\n"
            + "J,  *JOIN\nX,  *EXPLODE\nBR, *BREAK\nLEN, *LENGTHEN\nS,  *STRETCH\n"
            + "DLI, *LINEAR\nDAL, *ALIGNED\nDAN, *ANGULAR\nDCO, *CONTINUE\nDDI, *DIAMETER\nDRA, *RADIUS\nDBA, *BASELINE\nDIV, *DIVIDE\n"
            + "DI, *DIST\nAA, *AREA\nHOR, *HORIZONTAL\nVER, *VERTICAL\nPER, *PERPEND.\nPAR, *PARALLEL\nEQ, *EQUAL\nCOI, *COINCIDENT\nTAN, *TANGENT\nFIX, *FIX\nSYM, *SYMMETRIC\n"
            + "DOC, *DOCTOR\nOR, *ORIGIN\nZ,  *ZOOM\nZE, *ZOOM E\nOT, *ORTHO\nPO, *POLAR\n";

    private Map<String, String> atajos() {
        if (atajos != null) return atajos;
        atajos = new HashMap<>();
        String txt = PGP_INICIAL;
        try {
            File f = new File(raizChp(), "atajos.pgp");
            if (!f.exists()) Files.write(f.toPath(), PGP_INICIAL.getBytes(StandardCharsets.UTF_8));
            else txt = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
        for (String ln : txt.split("\n")) {
            String t = ln.trim();
            if (t.isEmpty() || t.startsWith(";")) continue;
            int c = t.indexOf(',');
            if (c <= 0) continue;
            String a = t.substring(0, c).trim().toUpperCase(Locale.ROOT), cmd = t.substring(c + 1).trim().replace("*", "").trim().toUpperCase(Locale.ROOT);
            if (!a.isEmpty() && !cmd.isEmpty()) atajos.put(a, cmd);
        }
        return atajos;
    }

    /** Busca el comando por su nombre en inglés (o por su atajo) y lo corre. true si lo encontró. */
    private boolean correrComando(String escrito) {
        if (boceto == null || hoja == null || pestana != 0 || esDesarrollo(hoja)) return false;
        String w = escrito.trim().toUpperCase(Locale.ROOT);
        if (w.isEmpty()) return false;
        String cmd = atajos().containsKey(w) ? atajos().get(w) : w;
        switch (cmd) {
            case "ZOOM": menuZoom(); lc.historial("ZOOM"); return true;
            case "ZOOM E": boceto.guardarVista(); boceto.encuadrar(); lc.historial("ZOOM EXTENTS"); return true;
            default: break;
        }
        for (int g = G_DIBUJAR; g <= G_AMARRAR; g++)
            for (Object[] o : herramientas(g)) {
                String t = (String) o[0];
                String nom = t.substring(0, t.indexOf('\n') < 0 ? t.length() : t.indexOf('\n')).trim().replaceFirst("^[0-9]+ ", "").toUpperCase(Locale.ROOT);
                if (nom.equals(cmd)) {
                    cerrarHerr();
                    lc.historial("Comando: " + nom + (cmd.equals(w) ? "" : " (" + w + ")"));
                    ((Runnable) o[2]).run();
                    return true;
                }
            }
        return false;
    }

    /** El teclado del portátil: letras y números van a la línea de comandos; ENTER o espacio corre; ESC cancela; F8 ORTHO, F10 POLAR, Ctrl+S guarda. */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        try {
            if (e.getAction() != android.view.KeyEvent.ACTION_DOWN || lc == null || boceto == null || pestana != 0 || hoja == null) return super.dispatchKeyEvent(e);
            View foco = getCurrentFocus();
            if (foco instanceof EditText && ((EditText) foco).getShowSoftInputOnFocus()) return super.dispatchKeyEvent(e);
            int k = e.getKeyCode();
            if (e.isCtrlPressed() && k == android.view.KeyEvent.KEYCODE_S) { guardarAbierto(); return true; }
            if (k == android.view.KeyEvent.KEYCODE_F8) { orto(); return true; }
            if (k == android.view.KeyEvent.KEYCODE_F10) { polar(); return true; }
            if (k == android.view.KeyEvent.KEYCODE_ESCAPE) { lc.teclaFisica("ESC"); return true; }
            if (k == android.view.KeyEvent.KEYCODE_ENTER || k == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || k == android.view.KeyEvent.KEYCODE_SPACE) { lc.teclaFisica("ENTER"); return true; }
            if (k == android.view.KeyEvent.KEYCODE_DEL) { lc.teclaFisica("⌫"); return true; }
            int u = e.getUnicodeChar();
            if (u > 0 && !e.isCtrlPressed() && !e.isAltPressed()) {
                char ch = Character.toUpperCase((char) u);
                if (Character.isLetterOrDigit(ch) || ",.<-+*/()".indexOf(ch) >= 0) { lc.teclaFisica(String.valueOf(ch)); return true; }
            }
        } catch (Exception ignored) { }
        return super.dispatchKeyEvent(e);
    }

    /** v7.7: tocar una pestaña abre su fila de herramientas; tocarla otra vez la recoge. */
    private void tocarPestana(int k) {
        volverAlTerminar = false;
        boolean abrir = !(herrAbiertas && grupo2D == k);
        herrAbiertas = abrir;
        grupo2D(k);
        cajaHerr.setVisibility(abrir ? View.VISIBLE : View.GONE);
        String[] nom = {"Draw · dibujar", "Modify · modificar", "Dimension · cotas (medidas paramétricas)", "Constrain · amarres"};
        if (abrir && lc != null) lc.indicacion(nom[k] + " · escoja la herramienta");
    }

    private void cerrarHerr() {
        herrAbiertas = false;
        if (cajaHerr != null) cajaHerr.setVisibility(View.GONE);
        for (int i = 0; i < 4; i++) if (botonesGrupo[i] != null) colorear(botonesGrupo[i], 0xFF263238);
    }

    // ---------------- v7.3: referencias a objetos (Object Snaps) ----------------

    private View armarOsnap() {
        LinearLayout f = new LinearLayout(this);
        f.setPadding(0, 0, 0, dp(2));
        String guardado = getPreferences(MODE_PRIVATE).getString("osnap", "11110000");
        for (int i = 0; i < 8; i++) {
            if (i < guardado.length()) boceto.osnap[i] = guardado.charAt(i) == '1';
            final int k = i;
            botonesOsnap[i] = boton(VistaBoceto.OSNAP[i], 0xFF2A3346, () -> {
                boceto.osnap[k] = !boceto.osnap[k];
                guardarOsnap();
                pintarOsnap();
                aviso(VistaBoceto.OSNAP[k] + (boceto.osnap[k] ? " prendido" : " apagado") + " · " + nombreOsnap(k));
            });
            botonesOsnap[i].setTextSize(10);
            f.addView(botonesOsnap[i], peso());
        }
        TextView pk = boton("□", 0xFF2A3346, this::ajustarCuadrito);
        pk.setTextSize(13);
        f.addView(pk, new LinearLayout.LayoutParams(dp(30), -1));
        float tam = getPreferences(MODE_PRIVATE).getFloat("pickTam", 22), alto = getPreferences(MODE_PRIVATE).getFloat("pickAlto", 70);
        boceto.pickTam = dp(tam);
        boceto.alzar = dp(alto);
        pintarOsnap();
        return f;
    }

    private static String nombreOsnap(int k) {
        return new String[]{"punto final", "punto medio", "centro", "intersección", "perpendicular", "tangente", "cercano (sobre la línea)", "cuadrante"}[k];
    }

    private void guardarOsnap() {
        StringBuilder sb = new StringBuilder();
        for (boolean b : boceto.osnap) sb.append(b ? '1' : '0');
        getPreferences(MODE_PRIVATE).edit().putString("osnap", sb.toString()).apply();
    }

    private void pintarOsnap() {
        for (int i = 0; i < 8; i++) if (botonesOsnap[i] != null) {
            colorear(botonesOsnap[i], boceto.osnap[i] ? 0xFFFFB300 : 0xFF2A3346);
            botonesOsnap[i].setTextColor(boceto.osnap[i] ? Color.BLACK : 0xFF9AA6B8);
        }
    }

    /** □: el tamaño del cuadrito de selección y qué tan arriba del dedo sale. */
    private void ajustarCuadrito() {
        String[] op = {"Cuadrito pequeño", "Cuadrito mediano", "Cuadrito grande", "Sale cerca del dedo", "Sale arriba del dedo (normal)", "Sale bien arriba del dedo"};
        new AlertDialog.Builder(this).setTitle("□ Cuadrito de selección").setItems(op, (d, w) -> {
            android.content.SharedPreferences.Editor ed = getPreferences(MODE_PRIVATE).edit();
            if (w < 3) { float t = w == 0 ? 14 : w == 1 ? 22 : 32; boceto.pickTam = dp(t); ed.putFloat("pickTam", t); }
            else { float a = w == 3 ? 45 : w == 4 ? 70 : 100; boceto.alzar = dp(a); ed.putFloat("pickAlto", a); }
            ed.apply();
            boceto.invalidate();
        }).show();
    }

    // ---------------- v7.3: la línea de comandos ----------------

    /** El mini teclado tapa las cintas mientras se escribe (así no se pierde pantalla de dibujo). */
    private void tecladoCambio(boolean ver) {
        boolean des = esDesarrollo(hoja);
        if (filaGrupos != null) filaGrupos.setVisibility(ver || des ? View.GONE : View.VISIBLE);
        cajaHerr.setVisibility(ver || !(herrAbiertas || esDesarrollo(hoja)) ? View.GONE : View.VISIBLE);
        if (vistaOps != null) vistaOps.setVisibility(ver ? View.GONE : View.VISIBLE);
    }

    private static String nombreCmd(int m) {
        switch (m) {
            case VistaBoceto.LINEA: return "LINE";
            case VistaBoceto.RECT: return "RECTANG";
            case VistaBoceto.CIRCULO: return "CIRCLE";
            case VistaBoceto.POLIGONO: return "POLYGON";
            case VistaBoceto.ARCO: return "ARC";
            case VistaBoceto.TEXTO: return "TEXT";
            case VistaBoceto.COTA: return "DIM";
            default: return "";
        }
    }

    /** ENTER de la línea de comandos: 100,100 (ancho,alto) · 100,90 (largo,ángulo) · 1/4 (pulgadas) · vacío = terminar o repetir. */
    private void enterComando(String t) {
        String tx = t == null ? "" : t.trim();
        int m = boceto.modo;
        if (tx.isEmpty()) {
            if (m != VistaBoceto.VER) { listo2D(); lc.historial("✓ Terminado"); return; }
            if (repetirUltimo != null) { lc.historial("Repite " + ultimoComando); repetirUltimo.run(); }
            return;
        }
        if (tx.matches("[A-Za-zÁÉÍÓÚÑáéíóúñ][A-Za-zÁÉÍÓÚÑáéíóúñ0-9 .]*") && correrComando(tx)) return;   // v8.7: comando o atajo escrito
        if (!boceto.esperaNumero()) {
            aviso("Escoja primero LINE, RECTANG, CIRCLE o POLYGON. Los demás comandos piden su medida en su cuadrito");
            return;
        }
        List<String> fs = new ArrayList<>();
        List<Double> vs = new ArrayList<>();
        for (String p : LineaComandos.partes(tx)) {
            String f = LineaComandos.aFormula(p);
            Double v = f.isEmpty() ? null : valorDe(f);
            if (v == null) { aviso("Revise lo escrito: «" + p + "»"); return; }
            fs.add(f);
            vs.add(v);
        }
        String err;
        antes();
        if (m == VistaBoceto.LINEA) {
            boceto.iniciarLinea();
            err = boceto.lineaPorMedida(fs.get(0), vs.get(0), vs.size() > 1 ? vs.get(1) : 0);
        } else if (m == VistaBoceto.RECT) {
            if (vs.size() < 2) { atras.remove(atras.size() - 1); aviso("RECTANG: escriba ancho,alto (ej. 100,100)"); return; }
            err = boceto.rectPorMedida(fs.get(0), vs.get(0), fs.get(1), vs.get(1));
        } else if (m == VistaBoceto.CIRCULO) {
            err = boceto.circuloPorMedida(fs.get(0), vs.get(0));
        } else {
            int n = (int) Math.round(vs.get(0));
            if (n < 3 || n > 60) { atras.remove(atras.size() - 1); aviso("POLYGON: los lados van de 3 a 60"); return; }
            boceto.lados = n;
            if (vs.size() < 2) { atras.remove(atras.size() - 1); aviso("POLYGON: " + n + " lados. Toque el centro y escriba lados,radio (ej. 6,50)"); return; }
            err = boceto.poligonoPorMedida(n, vs.get(1));
        }
        if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
        if (!recalcular()) { revertir(); recalcular(); aviso("⚠ No se puso: choca con otra medida o amarre"); return; }
        lc.historial(nombreCmd(m) + " " + tx + " ✓");
        // como AutoCAD: el rectángulo, el círculo y el polígono terminan el comando; ENTER vacío lo repite
        if (m != VistaBoceto.LINEA) listo2D();
    }

    /** Pone la herramienta de dibujo y la marca en naranja. */
    private void herr(String nombre, int modo) {
        herrActiva = nombre;
        if (modo != VistaBoceto.VER && nombreCmd(modo).length() > 0) { ultimoComando = nombreCmd(modo); repetirUltimo = () -> herr(nombre, modo); }
        boceto.ponerModo(modo);
        boceto.medicion = null;
        boceto.lineaMedida = null;
        marcarHerr();
        mostrarCasilla();
    }

    private void marcarHerr() {
        for (Map.Entry<String, TextView> e : botonesHerr.entrySet()) {
            TextView t = e.getValue();
            int base = t.getTag() instanceof Integer ? (Integer) t.getTag() : 0xFF455A64;
            boolean activa = e.getKey().equals(herrActiva) && !"Ver".equals(herrActiva) && !"Escoger".equals(herrActiva);
            colorear(t, activa ? 0xFFFF8F00 : base);
        }
    }

    /** Versión 6.1: ✖ Cancelar lo que se está haciendo (lo ya hecho se quita con ↶ Atrás). */
    private void cancelar2D() {
        boceto.terminar();
        boceto.b.limpiarPuntos();
        boceto.ponerModo(VistaBoceto.VER);
        boceto.limpiarSeleccion();
        boceto.medicion = null;
        boceto.lineaMedida = null;
        herrActiva = "Ver";
        marcarHerr();
        mostrarCasilla();
        recalcular();
        aviso("✖ Cancelado");
    }

    /** v6.3: ✓ Listo. Si hay una herramienta trabajando, la termina; si no, revisa el boceto y pasa a la pieza. */
    private void listoTodo() {
        // v7.7: FINISH con un solo toque: termina lo que esté dibujando y pasa de una a la pieza
        if (boceto.modo != VistaBoceto.VER) listo2D();
        // v7.7: si este boceto ya hace una perforación, corte o pieza, es un arreglo: se actualiza y vuelve a la pieza
        if (hoja != null && !esDesarrollo(hoja) && (usadaEnMaquinado(hoja) || !placasDe(hoja).isEmpty()) && !piezas.isEmpty()) {
            List<Integer> sueltas = Editar2D.puntasSueltas(hoja.b);
            if (!sueltas.isEmpty()) { boceto.sueltas = sueltas; boceto.invalidate(); aviso("🩺 La figura quedó abierta (" + sueltas.size() + " puntas rojas). Ciérrela para volver a la pieza"); return; }
            int nuevas = maquinarNuevas(hoja);   // v7.7.1: los círculos o figuras nuevas también se perforan
            vista.hojaResaltada = -1;
            mostrar(1);
            recalcular();
            respaldo();
            aviso("✔ Arreglado. " + hoja.nombre + " actualizó la pieza" + (nuevas > 0 ? " · " + nuevas + (nuevas == 1 ? " perforación nueva" : " perforaciones nuevas") : ""));
            return;
        }
        if (hoja != null && hoja.pieza >= 0 && !esDesarrollo(hoja)) pedirElevacion = false;   // sobre una cara arranca en perforar
        terminarBoceto();
    }

    /** v7.7.1: figuras nuevas en el boceto de una perforación → se perforan igual que la primera (mismo tipo y hondo). */
    private int maquinarNuevas(Hoja h) {
        Pieza dueno = null;
        Pieza.Hueco molde = null;
        Pieza.Corte moldeC = null;
        Set<Integer> usadas = new HashSet<>();
        for (Pieza p : piezas) {
            for (Pieza.Hueco hu : p.huecos) if (hu.hoja == h.id) { usadas.addAll(hu.ents); if (molde == null && moldeC == null) { molde = hu; dueno = p; } }
            for (Pieza.Corte co : p.cortes) if (co.hoja == h.id) { usadas.addAll(co.ents); if (molde == null && moldeC == null) { moldeC = co; dueno = p; } }
        }
        if (dueno == null) return 0;
        List<double[][]> pols = new ArrayList<>();
        List<List<Integer>> ls = Editar2D.figuras(h.b, pols);
        int n = 0;
        for (int i = 0; i < ls.size(); i++) {
            List<Integer> fig = ls.get(i);
            if (pols.get(i) == null || pols.get(i).length < 3) continue;
            boolean usada = false, todaPunteada = true;
            for (int id : fig) {
                if (usadas.contains(id)) usada = true;
                Boceto.Ent e = h.b.entPorId(id);
                if (e != null && !e.punteada) todaPunteada = false;
            }
            if (usada || todaPunteada) continue;
            Editar2D.Figura f = new Editar2D.Figura();
            f.borde = fig;
            f.pol = pols.get(i);
            int como;
            float hondo;
            if (molde != null) { como = molde.pasante ? 0 : molde.hondo > 0 ? 2 : 1; hondo = molde.hondo; tornilloPend = molde.tornillo; }
            else { como = moldeC.pasante ? 0 : 2; hondo = moldeC.hondo; }
            maquinar(h, f, dueno, como, hondo);
            tornilloPend = null;
            usadas.addAll(fig);
            n++;
        }
        return n;
    }

    /** v7.7: ¿este boceto ya hace una perforación o un corte en alguna pieza? */
    private boolean usadaEnMaquinado(Hoja h) {
        if (h == null) return false;
        for (Pieza p : piezas) {
            for (Pieza.Hueco hu : p.huecos) if (hu.hoja == h.id) return true;
            for (Pieza.Corte co : p.cortes) if (co.hoja == h.id) return true;
        }
        return false;
    }

    private boolean pedirElevacion;
    // v7: cambiar una operación de saliente a perforación (o al revés) con el mismo boceto
    private Runnable cambioPendiente;
    private int cambioHoja = -1;

    /** v6.5: en el boceto de una cara, la figura cerrada ¿perfora o eleva? */
    private void preguntaCara() {
        new AlertDialog.Builder(this).setTitle("¿Qué hace la figura sobre la cara?")
                .setItems(new String[]{"✂ Perforar / cortar (pasante o con hondo)", "⬆ Elevación (sale hacia afuera)", "✏ Seguir dibujando"}, (d, w) -> {
                    if (w == 2) return;
                    pedirElevacion = w == 1;
                    if (boceto.modo != VistaBoceto.VER) listo2D();
                    terminarBoceto();
                }).show();
    }

    /** v6.5: apenas la figura queda cerrada (rectángulo, círculo o polígono con OK) salen las herramientas del sólido. */
    private void figuraCerrada() {
        if (true) return;   // v7.7: nada interrumpe mientras dibuja; las preguntas salen con FINISH
        if (hoja == null || esMontaje() || esDesarrollo(hoja) || figurasDe(hoja) == 0) return;
        if (hoja.pieza >= 0) { preguntaCara(); return; }
        if (!placasDe(hoja).isEmpty()) return;   // ya es pieza: al terminar se actualiza sola
        String crear = LAMINA.equals(modo) ? "📐 Hacer la lámina (calibre)" : "⬆ Extruir (elevación)";
        new AlertDialog.Builder(this).setTitle("✔ Figura cerrada: ya puede ser sólido")
                .setItems(new String[]{crear, "✏ Seguir dibujando"}, (d, w) -> {
                    if (w != 0) return;
                    if (boceto.modo != VistaBoceto.VER) listo2D();
                    terminarBoceto();
                }).show();
    }

    /** v6.3: ⊕ Al 0,0: la figura se corre y queda pegada al 0,0 por el punto, la mitad de la línea, el centro del círculo o el centro de la figura. */
    private void alCero() {
        Boceto bb = boceto.b;
        if (hoja != null && hoja.pieza >= 0) { aviso("En un boceto sobre una cara se amarra a las aristas de la pieza (las líneas punteadas)"); return; }
        List<Integer> pts = new ArrayList<>();
        for (Integer id : boceto.selPts) if (bb.puntos.containsKey(id)) pts.add(id);
        List<Boceto.Ent> s = new ArrayList<>();
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo != Boceto.TEXTO) s.add(e); }
        if (pts.size() == 1 && s.isEmpty()) { Boceto.Punto p = bb.puntos.get(pts.get(0)); llevarCero(p.x, p.y, pts.get(0), null, null); return; }
        if (pts.isEmpty() && s.size() == 1) {
            Boceto.Ent e = s.get(0);
            if (e.tipo == Boceto.CIRCULO || e.tipo == Boceto.ARCO) { Boceto.Punto c = bb.puntos.get(e.a); llevarCero(c.x, c.y, e.a, null, null); return; }
            Boceto.Punto a = bb.puntos.get(e.a), b2 = bb.puntos.get(e.b);
            List<double[][]> pols = new ArrayList<>();
            List<List<Integer>> figs = Editar2D.figuras(bb, pols);
            List<Integer> fig = null;
            for (List<Integer> f : figs) if (f.contains(e.id)) fig = f;
            if (fig == null) { llevarCero((a.x + b2.x) / 2, (a.y + b2.y) / 2, -1, e, null); return; }
            final List<Integer> figF = fig;
            // v6.9: agarres de la figura: centro, mitad del lado o una esquina
            new AlertDialog.Builder(this).setTitle("⊕ ¿Qué punto va al 0,0?")
                    .setItems(new String[]{"✚ El centro de la figura", "🔵 La mitad de este lado", "🟡 Una esquina de este lado", "🟡 La otra esquina de este lado"}, (d, w) -> {
                        if (w == 0) centroAlCero(figF);
                        else if (w == 1) llevarCero((a.x + b2.x) / 2, (a.y + b2.y) / 2, -1, e, null);
                        else if (w == 2) llevarCero(a.x, a.y, e.a, null, null);
                        else llevarCero(b2.x, b2.y, e.b, null, null);
                    }).show();
            return;
        }
        aviso("⊕ Toque UNA cosa: un lado del rectángulo (centro, mitad o esquina), una esquina (punto) o un círculo (su centro), y luego ⊕ Al 0,0");
    }

    private void centroAlCero(List<Integer> fig) {
        Boceto bb = boceto.b;
        double x0 = 1e18, y0 = 1e18, x1 = -1e18, y1 = -1e18;
        List<Integer> ps = new ArrayList<>();
        for (Integer id : fig) {
            Boceto.Ent e = bb.entPorId(id);
            if (e == null) continue;
            for (int pid : new int[]{e.a, e.b, e.c}) {
                Boceto.Punto p = bb.puntos.get(pid);
                if (p == null || e.tipo != Boceto.LINEA && pid != e.b && pid != e.c) continue;
                ps.add(pid);
                x0 = Math.min(x0, p.x); y0 = Math.min(y0, p.y); x1 = Math.max(x1, p.x); y1 = Math.max(y1, p.y);
            }
        }
        if (ps.isEmpty()) return;
        // las dos esquinas opuestas: la más cerca de abajo-izquierda y la más cerca de arriba-derecha
        int pa = -1, pc = -1; double da = 1e18, dc = 1e18;
        for (int id : ps) {
            Boceto.Punto p = bb.puntos.get(id);
            double d1 = Math.hypot(p.x - x0, p.y - y0), d2 = Math.hypot(p.x - x1, p.y - y1);
            if (d1 < da) { da = d1; pa = id; }
            if (d2 < dc) { dc = d2; pc = id; }
        }
        if (pa == pc) { aviso("No encontré las esquinas de esa figura"); return; }
        Boceto.Punto A = bb.puntos.get(pa), C = bb.puntos.get(pc);
        llevarCero((A.x + C.x) / 2, (A.y + C.y) / 2, -1, null, new int[]{pa, pc});
    }

    /** Corre todo el boceto para que (x, y) quede en el 0,0 y lo deja amarrado ahí. */
    private void llevarCero(double x, double y, int punto, Boceto.Ent linea, int[] diagonal) {
        Boceto bb = boceto.b;
        antes();
        bb.restr.removeIf(r -> r.tipo == Boceto.FIJO);   // el amarre viejo al piso se cambia por el 0,0
        for (Boceto.Punto p : bb.puntos.values()) { p.fijo = false; p.x -= x; p.y -= y; }
        if (punto >= 0) bb.restriccion(Boceto.FIJO, -1, -1, punto, -1, null);
        else {
            Boceto.Punto o = bb.punto(0, 0);
            Boceto.Ent ref = linea;
            if (ref == null) {   // diagonal de construcción (punteada) para el centro de la figura
                ref = bb.linea(bb.puntos.get(diagonal[0]), bb.puntos.get(diagonal[1]));
                ref.punteada = true;
            }
            bb.restriccion(Boceto.MEDIO, ref.id, -1, o.id, -1, null);
            bb.restriccion(Boceto.FIJO, -1, -1, o.id, -1, null);
        }
        boceto.limpiarSeleccion();
        recalcular();
        boceto.encuadrar();
        // v6.9: el 0,0 se ve un momento para confirmar y luego se esconde (no sale en pantallazos)
        Tema.verCero = true;
        boceto.invalidate();
        boceto.postDelayed(() -> { Tema.verCero = false; boceto.invalidate(); }, 2500);
        aviso("⊕ Quedó pegado al 0,0. Así mismo llega la pieza al montaje");
    }

    /** v6.7: 🟩 Pieza: desde cualquier boceto se vuelve a la pieza tal como está. No borra nada.
     *  Si era un boceto sobre una cara y quedó vacío, no se crea ninguna operación. */
    private void volverPieza() {
        if (boceto.modo != VistaBoceto.VER) listo2D();
        boolean hayPieza = false;
        hayPieza = !piezas.isEmpty();
        if (!hayPieza && !esMontaje()) { aviso("Todavía no hay pieza: dibuje la figura y toque ✓ Listo para extruirla"); return; }
        quitarSiVacia(hoja);
        vista.hojaResaltada = -1;
        mostrar(1);
        recalcular();
        aviso("🟩 " + etiquetaModo() + ": quedó como estaba. Lo que dibujó sigue en su boceto (árbol de abajo)");
    }

    /** Un boceto sobre una cara que se abrió y no se usó no deja rastro. */
    private void quitarSiVacia(Hoja h) {
        if (h == null || h.pieza < 0 || esDesarrollo(h) || !placasDe(h).isEmpty()) return;
        for (Boceto.Ent e : h.b.ents) if (!e.punteada) return;
        hojas.remove(h);
        if (hoja == h) {
            hoja = hojas.isEmpty() ? null : hojas.get(0);
            if (hoja == null) { hojas.add(Hoja.nueva(1, 0)); hoja = hojas.get(0); }
            boceto.b = hoja.b;
            boceto.limpiarSeleccion();
        }
    }

    private void listo2D() {
        boceto.terminar();
        boceto.ponerModo(VistaBoceto.VER);
        herrActiva = "Ver";
        marcarHerr();
        mostrarCasilla();
        recalcular();
    }

    /** v7.4: ZOOM como AutoCAD: W ventana, E todo lo dibujado, A todo con el 0,0, P la vista anterior. */
    private void menuZoom() {
        String[] op = {"ZOOM W · ventana (arrastre el cuadro)", "ZOOM E · ver todo lo dibujado", "ZOOM A · ver todo, con el 0,0", "ZOOM P · volver a la vista anterior"};
        new AlertDialog.Builder(this).setTitle("🔍 ZOOM").setItems(op, (d, w) -> {
            switch (w) {
                case 0: boceto.guardarVista(); boceto.zoomW = true; boceto.invalidate(); lc.historial("ZOOM WINDOW"); break;
                case 1: boceto.guardarVista(); boceto.encuadrar(); lc.historial("ZOOM EXTENTS"); break;
                case 2: boceto.zoomTodo(); lc.historial("ZOOM ALL"); break;
                default: if (!boceto.vistaAnterior()) aviso("Todavía no hay vista anterior"); else lc.historial("ZOOM PREVIOUS");
            }
        }).show();
    }

    /** v7.4: POLAR aparte de ORTHO: la línea salta de 45 en 45° (o el ángulo que escoja). */
    private void polar() {
        if (boceto.polar) {
            boceto.polar = false;
            aviso("POLAR apagado");
            grupo2D(G_DIBUJAR);
            boceto.invalidate();
            return;
        }
        String[] ang = {"15°", "30°", "45°", "60°", "90°"};
        double[] val = {15, 30, 45, 60, 90};
        new AlertDialog.Builder(this).setTitle("POLAR · ¿cada cuántos grados?").setItems(ang, (d, w) -> {
            boceto.polarAng = val[w];
            boceto.polar = true;
            boceto.orto = false;
            getPreferences(MODE_PRIVATE).edit().putBoolean("orto", false).apply();
            aviso("POLAR prendido cada " + ang[w] + " (ORTHO apagado)");
            grupo2D(G_DIBUJAR);
            boceto.invalidate();
        }).show();
    }

    private void orto() {
        boceto.orto = !boceto.orto;
        if (boceto.orto) boceto.polar = false;   // v7.4: ORTHO y POLAR no van juntos
        getPreferences(MODE_PRIVATE).edit().putBoolean("orto", boceto.orto).apply();
        aviso(boceto.orto ? "Orto prendido: las líneas salen derechas o paradas" : "Orto apagado");
        grupo2D(G_DIBUJAR);
        boceto.invalidate();
    }

    // ---------------- La casilla de medidas ----------------

    private void mostrarCasilla() {
        int m = boceto.modo;
        if (lc != null) lc.mostrarTeclado(boceto.esperaNumero());   // v7.3: el mini teclado sale solo cuando el comando pide medidas
        boolean ver = m == VistaBoceto.LINEA || m == VistaBoceto.RECT || m == VistaBoceto.CIRCULO || m == VistaBoceto.POLIGONO;
        casilla.setVisibility(ver ? View.VISIBLE : View.GONE);
        if (!ver) return;
        if (m != ultimoModoCasilla) { casilla1.setText(""); casilla2.setText(""); ultimoModoCasilla = m; }   // v6.4: casillas limpias al cambiar de herramienta
        casilla2.setVisibility(m == VistaBoceto.CIRCULO ? View.GONE : View.VISIBLE);
        casillaEt2.setVisibility(m == VistaBoceto.CIRCULO ? View.GONE : View.VISIBLE);
        if (m == VistaBoceto.LINEA) { casillaEt1.setText("Largo"); casillaEt2.setText("Ángulo"); casilla1.setHint("mm"); casilla2.setHint("0°"); }
        else if (m == VistaBoceto.RECT) { casillaEt1.setText("Ancho"); casillaEt2.setText("Alto"); casilla1.setHint("mm"); casilla2.setHint("mm"); }
        else if (m == VistaBoceto.CIRCULO) { casillaEt1.setText("Diámetro"); casilla1.setHint("mm o fórmula"); }
        else { casillaEt1.setText("Lados"); casillaEt2.setText("Radio"); casilla1.setText(String.valueOf(boceto.lados)); casilla2.setHint("mm"); }
    }

    /** Evalúa lo escrito: un número o una fórmula de la tablita. */
    private Double valorDe(String txt) {
        String t = txt == null ? "" : txt.trim();
        if (t.isEmpty()) return null;
        Double n = Formula.numero(t);
        if (n != null) return n;
        try { return medidas.evaluar(t); } catch (Exception e) { aviso("⚠ " + e.getMessage()); return null; }
    }

    private void okCasilla() {
        int m = boceto.modo;
        String t1 = Teclado.tx(casilla1).trim(), t2 = Teclado.tx(casilla2).trim();
        Double v1 = valorDe(t1);
        if (v1 == null) { if (t1.isEmpty()) aviso("Escriba la medida"); return; }
        String err;
        antes();
        if (m == VistaBoceto.LINEA) {
            Double ang = t2.isEmpty() ? Double.valueOf(0) : valorDe(t2);
            if (ang == null) { atras.remove(atras.size() - 1); return; }
            err = boceto.lineaPorMedida(t1, v1, ang);
        } else if (m == VistaBoceto.RECT) {
            Double v2 = valorDe(t2);
            if (v2 == null) { atras.remove(atras.size() - 1); aviso("Escriba el alto"); return; }
            err = boceto.rectPorMedida(t1, v1, t2, v2);
        } else if (m == VistaBoceto.CIRCULO) {
            err = boceto.circuloPorMedida(t1, v1);
        } else {
            int n = (int) Math.round(v1);
            if (n < 3 || n > 60) { atras.remove(atras.size() - 1); aviso("Los lados van de 3 a 60"); return; }
            boceto.lados = n;
            Double v2 = valorDe(t2);
            if (v2 == null) { atras.remove(atras.size() - 1); aviso("Lados: " + n + ". Ahora toque el centro y una punta, o escriba el radio"); return; }
            err = boceto.poligonoPorMedida(n, v2);
        }
        if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
        if (!recalcular()) { revertir(); recalcular(); aviso("⚠ No se puso: choca con otra medida o amarre"); return; }
        if (m == VistaBoceto.LINEA) { casilla1.setText(""); casilla2.setText(""); casilla1.requestFocus(); }
        else { if (m != VistaBoceto.POLIGONO) { casilla1.setText(""); casilla2.setText(""); } figuraCerrada(); }
    }

    // ---------------- Modificar ----------------

    private List<Integer> escogidas() {
        List<Integer> l = new ArrayList<>();
        for (Integer id : boceto.sel) if (boceto.b.entPorId(id) != null) l.add(id);
        return l;
    }

    /** Si no hay nada escogido: avisa y deja la hoja en «escoger». */
    private boolean faltaEscoger(String que) {
        if (!escogidas().isEmpty()) return false;
        boceto.ponerModo(VistaBoceto.VER);
        herrActiva = "Ver";
        marcarHerr();
        aviso("Primero toque lo que quiere " + que + " (queda en naranja) y vuelva a tocar el botón");
        return true;
    }

    private VistaBoceto.Pedido pedido(String nombre, VistaBoceto.AlTerminar fin, String... ayudas) {
        herrActiva = nombre;
        marcarHerr();
        VistaBoceto.Pedido p = new VistaBoceto.Pedido(fin, ayudas);
        return p;
    }

    private void moverSel() {
        if (escogidas().isEmpty()) {
            herr("Mover", VistaBoceto.MOVER);
            aviso("Arrastre un punto. Para mover piezas enteras: escójalas primero y toque ✥ Mover");
            return;
        }
        List<Integer> s = escogidas();
        VistaBoceto.Pedido p = pedido("Mover", t -> {
            antes();
            Editar2D.transformar(boceto.b, s, Editar2D.traslado(t.get(1).x - t.get(0).x, t.get(1).y - t.get(0).y), true, 1, false);
            despuesDeModificar("Movido");
        }, "Mover: toque el punto de agarre (por ejemplo una esquina)", "Ahora toque a dónde va ese punto");
        p.fantasma = 1;
        boceto.pedir(p);
    }

    private void copiarSel() {
        if (faltaEscoger("copiar")) return;
        List<Integer> s = escogidas();
        VistaBoceto.Pedido p = pedido("Copiar", t -> {
            antes();
            List<Integer> nuevas = Editar2D.copiar(boceto.b, s, Editar2D.traslado(t.get(1).x - t.get(0).x, t.get(1).y - t.get(0).y), true, 1, false);
            boceto.sel.clear();
            boceto.sel.addAll(nuevas);
            despuesDeModificar("Copiado (la copia quedó escogida)");
        }, "Copiar: toque el punto de agarre", "Ahora toque dónde va la copia");
        p.fantasma = 1;
        boceto.pedir(p);
    }

    private void rotarSel() {
        if (faltaEscoger("rotar")) return;
        List<Integer> s = escogidas();
        boceto.pedir(pedido("Rotar", t -> {
            VistaBoceto.Toque c = t.get(0);
            Teclado.pedir(this, "⟳ Grados (negativo = con el reloj)", Double.NaN, gg -> {
                double g = gg;
                antes();
                // v6.5: rotar exacto: un 📌 de lo que gira (fuera del punto de giro) lo frenaba (90° salía 85°)
                Set<Integer> pts = new HashSet<>();
                for (Integer id : s) { Boceto.Ent e2 = boceto.b.entPorId(id); if (e2 != null) { pts.add(e2.a); pts.add(e2.b); pts.add(e2.c); } }
                boceto.b.restr.removeIf(r -> r.tipo == Boceto.FIJO && pts.contains(r.p1) && boceto.b.puntos.get(r.p1) != null
                        && Math.hypot(boceto.b.puntos.get(r.p1).x - c.x, boceto.b.puntos.get(r.p1).y - c.y) > 0.5);
                for (Integer id : pts) { Boceto.Punto q = boceto.b.puntos.get(id); if (q != null && Math.hypot(q.x - c.x, q.y - c.y) > 0.5) q.fijo = false; }
                int d = Editar2D.giroDerecho(g);
                Editar2D.transformar(boceto.b, s, Editar2D.giro(c.x, c.y, g), d >= 0, 1, d == 1);
                despuesDeModificar("Rotado " + Formula.n(g) + "°");
            });
        }, "Rotar: toque el punto alrededor del cual gira"));
    }

    // ---------------- v7.8: Mirror, Symmetric y Pattern paramétricos (como Inventor) ----------------

    /** La caja del borde de la cara (o del dibujo sin lo escogido): {x0, y0, x1, y1, 1 si es la cara}. */
    private double[] cajaReferencia(List<Integer> sin) {
        double x0 = 1e18, y0 = 1e18, x1 = -1e18, y1 = -1e18;
        boolean borde = hoja != null && hoja.pieza >= 0;
        for (Boceto.Ent e : boceto.b.ents) {
            if (borde && !e.punteada) continue;
            if (!borde && (e.punteada || sin.contains(e.id))) continue;
            for (int pid : new int[]{e.a, e.b, e.c}) {
                Boceto.Punto q = boceto.b.puntos.get(pid);
                if (q == null) continue;
                double r = e.tipo == Boceto.CIRCULO && pid == e.a ? e.r : 0;
                x0 = Math.min(x0, q.x - r); y0 = Math.min(y0, q.y - r); x1 = Math.max(x1, q.x + r); y1 = Math.max(y1, q.y + r);
            }
        }
        if (x0 > x1) return null;
        return new double[]{x0, y0, x1, y1, borde ? 1 : 0};
    }

    /** Una línea punteada fija en la mitad (para el espejo): vertical = izquierda ↔ derecha. */
    private int lineaMitad(double[] c, boolean vertical) {
        Boceto bb = boceto.b;
        double cx = (c[0] + c[2]) / 2, cy = (c[1] + c[3]) / 2;
        Boceto.Punto a = vertical ? bb.punto(cx, c[1]) : bb.punto(c[0], cy);
        Boceto.Punto b = vertical ? bb.punto(cx, c[3]) : bb.punto(c[2], cy);
        a.fijo = true; b.fijo = true;
        Boceto.Ent l = bb.linea(a, b);
        l.punteada = true;
        l.texto = "Mitad";
        return l.id;
    }

    /** Hace (o rehace) las copias de un arreglo, amarradas al original. */
    private void hacerCopias(Boceto bb, Boceto.Patron pt) {
        for (int id : new ArrayList<>(pt.copias)) {
            Boceto.Ent e = bb.entPorId(id);
            if (e != null) { bb.ents.remove(e); bb.restr.removeIf(r -> r.e1 == id || r.e2 == id); }
        }
        pt.copias.clear(); pt.pares.clear(); pt.radios.clear();
        Double d1 = valorDe(pt.dist), d2 = pt.dist2.trim().isEmpty() ? Double.valueOf(0) : valorDe(pt.dist2);
        if (d1 == null) d1 = 0.0;
        if (d2 == null) d2 = 0.0;
        List<double[]> pasos = new ArrayList<>();   // {k1, k2}
        if (pt.tipo == Boceto.PAT_LINEAL) { for (int i = 0; i < pt.n; i++) for (int j = 0; j < Math.max(1, pt.n2); j++) if (i + j > 0) pasos.add(new double[]{i, j}); }
        else if (pt.tipo == Boceto.PAT_CIRCULAR) { for (int i = 1; i < pt.n; i++) pasos.add(new double[]{i, 0}); }
        else pasos.add(new double[]{1, 0});
        Set<Integer> puntosOrig = new LinkedHashSet<>();
        for (int id : pt.orig) { Boceto.Ent e = bb.entPorId(id); if (e != null) for (int q : new int[]{e.a, e.b, e.c}) if (q >= 0) puntosOrig.add(q); }
        for (double[] k : pasos) {
            Editar2D.Mover mv;
            if (pt.tipo == Boceto.PAT_LINEAL) {
                double dx = k[0] * d1 * Math.cos(Math.toRadians(pt.ang)) + k[1] * d2 * Math.cos(Math.toRadians(pt.ang2));
                double dy = k[0] * d1 * Math.sin(Math.toRadians(pt.ang)) + k[1] * d2 * Math.sin(Math.toRadians(pt.ang2));
                mv = Editar2D.traslado(dx, dy);
            } else if (pt.tipo == Boceto.PAT_CIRCULAR) {
                Boceto.Punto c = bb.puntos.get(pt.centro);
                if (c == null) return;
                mv = Editar2D.giro(c.x, c.y, k[0] * d1);
            } else {
                Boceto.Ent l = bb.entPorId(pt.linea);
                if (l == null) return;
                Boceto.Punto a = bb.puntos.get(l.a), b = bb.puntos.get(l.b);
                mv = Editar2D.espejo(a.x, a.y, b.x, b.y);
            }
            List<Integer> nuevas = Editar2D.copiar(bb, pt.orig, mv, false, 1, false);
            Map<Integer, Integer> mapa = new HashMap<>(Editar2D.ultimoMapa);
            Set<Integer> nuevosPts = new HashSet<>();
            for (int q : puntosOrig) { Integer c = mapa.get(q); if (c != null) { pt.pares.add(new int[]{q, c, (int) k[0], (int) k[1]}); nuevosPts.add(c); } }
            for (int id : pt.orig) {
                Boceto.Ent e = bb.entPorId(id);
                Integer c = mapa.get(id);
                if (e != null && c != null && (e.tipo == Boceto.CIRCULO || e.tipo == Boceto.ARCO)) pt.radios.add(new int[]{id, c});
            }
            Set<Integer> ns = new HashSet<>(nuevas);
            bb.restr.removeIf(r -> ns.contains(r.e1) || ns.contains(r.e2) || nuevosPts.contains(r.p1) || nuevosPts.contains(r.p2));   // el arreglo las amarra
            pt.copias.addAll(nuevas);
        }
        bb.limpiarPuntos();
    }

    /** MIRROR · espejo con una línea de referencia (la copia sigue al original). */
    private void espejoSel() {
        if (faltaEscoger("voltear en espejo")) return;
        List<Integer> s = escogidas();
        double[] c = cajaReferencia(s);
        String mit = c != null && c[4] == 1 ? "de la cara" : "del dibujo";
        List<String> op = new ArrayList<>();
        op.add("✋ Tocar la línea de espejo");
        if (c != null) { op.add("↔ Mitad " + mit + " (izquierda ↔ derecha)"); op.add("↕ Mitad " + mit + " (arriba ↔ abajo)"); }
        new AlertDialog.Builder(this).setTitle("⇋ MIRROR · ¿con qué línea?").setItems(op.toArray(new String[0]), (d, w) -> {
            if (w == 0) {
                VistaBoceto.Pedido p = pedido("Espejo", t -> {
                    Boceto.Ent l = boceto.b.entPorId(t.get(0).ent);
                    if (l == null || l.tipo != Boceto.LINEA) { aviso("Eso no es una línea. Toque la línea de espejo"); return; }
                    if (s.contains(l.id)) { aviso("La línea de espejo no puede ser parte de lo que se copia"); return; }
                    crearEspejo(s, l.id);
                }, "MIRROR · toque la línea de espejo (puede ser punteada)");
                p.quiereEnt[0] = true;
                p.linea = false;
                boceto.pedir(p);
            } else {
                antes();
                crearEspejo(s, lineaMitad(c, w == 1));
            }
        }).setNegativeButton("Cancelar", null).show();
    }

    private void crearEspejo(List<Integer> s, int linea) {
        antes();
        Boceto.Patron pt = new Boceto.Patron();
        pt.id = boceto.b.nuevoId();
        pt.tipo = Boceto.PAT_ESPEJO;
        pt.linea = linea;
        pt.orig.addAll(s);
        boceto.b.patrones.add(pt);
        hacerCopias(boceto.b, pt);
        boceto.sel.clear();
        despuesDeModificar("⇋ Espejo hecho y amarrado: si cambia el original, la copia lo sigue");
        volverSiPieza();
    }

    /** SYMMETRIC · amarre: dos círculos (o dos líneas) ya dibujados quedan simétricos respecto a una línea. */
    private void amarreSimetria() {
        List<Integer> s = escogidas();
        Boceto bb = boceto.b;
        if (s.size() != 2) { faltaEscoger("hacer simétrico"); aviso("SYMMETRIC: escoja DOS círculos (o dos líneas) y vuelva a tocar el botón"); return; }
        Boceto.Ent a = bb.entPorId(s.get(0)), b = bb.entPorId(s.get(1));
        if (a == null || b == null || a.tipo != b.tipo || a.tipo == Boceto.TEXTO) { aviso("Las dos deben ser del mismo tipo (dos círculos o dos líneas)"); return; }
        VistaBoceto.Pedido p = pedido("Simetría", t -> {
            Boceto.Ent l = bb.entPorId(t.get(0).ent);
            if (l == null || l.tipo != Boceto.LINEA || s.contains(l.id)) { aviso("Toque la línea de simetría (otra línea, puede ser punteada)"); return; }
            antes();
            Boceto.Patron pt = new Boceto.Patron();
            pt.id = bb.nuevoId();
            pt.tipo = Boceto.PAT_ESPEJO;
            pt.simetria = true;
            pt.linea = l.id;
            pt.orig.add(a.id);
            pt.copias.add(b.id);
            if (a.tipo == Boceto.LINEA) {
                Boceto.Punto la = bb.puntos.get(l.a), lb = bb.puntos.get(l.b), a1 = bb.puntos.get(a.a), b1 = bb.puntos.get(b.a), b2 = bb.puntos.get(b.b);
                double[] r1 = Editar2D.espejo(la.x, la.y, lb.x, lb.y).a(a1.x, a1.y);
                boolean derecho = Math.hypot(r1[0] - b1.x, r1[1] - b1.y) <= Math.hypot(r1[0] - b2.x, r1[1] - b2.y);
                pt.pares.add(new int[]{a.a, derecho ? b.a : b.b, 1, 0});
                pt.pares.add(new int[]{a.b, derecho ? b.b : b.a, 1, 0});
            } else {
                pt.pares.add(new int[]{a.a, b.a, 1, 0});
                pt.radios.add(new int[]{a.id, b.id});
            }
            bb.patrones.add(pt);
            boceto.sel.clear();
            despuesDeModificar("⇋ Simetría amarrada");
        }, "SYMMETRIC · toque la línea de simetría");
        p.quiereEnt[0] = true;
        p.linea = false;
        boceto.pedir(p);
    }

    /** RECT PATTERN · repetir a una distancia (una o dos direcciones). pt != null = arreglar uno que ya existe. */
    private void arregloLineal(Boceto.Patron viejo) {
        List<Integer> s = viejo != null ? viejo.orig : escogidas();
        if (viejo == null && faltaEscoger("repetir")) return;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Dirección 1"));
        String[] dirs = {"→ Derecha", "↑ Arriba", "← Izquierda", "↓ Abajo"};
        int[] dir = {viejo == null ? dirInicial : (int) Math.round(((viejo.ang % 360) + 360) % 360 / 90.0) % 4};
        dirInicial = 0;
        grupoBotones(l, dirs, dir, 4, null);
        l.addView(etiqueta("Cuántas en total (contando la original)"));
        EditText n1 = campoTexto(viejo == null ? "2" : String.valueOf(viejo.n), ""); l.addView(n1);
        l.addView(etiqueta("Distancia entre una y otra (mm o fórmula)"));
        EditText d1 = campoTexto(viejo == null ? "100" : viejo.dist, ""); l.addView(d1);
        l.addView(etiqueta("Dirección 2 (opcional, de lado): cuántas · 1 = no lleva"));
        EditText n2 = campoTexto(viejo == null ? "1" : String.valueOf(viejo.n2), ""); l.addView(n2);
        l.addView(etiqueta("Distancia en la dirección 2 (mm)"));
        EditText d2 = campoTexto(viejo == null || viejo.dist2.isEmpty() ? "100" : viejo.dist2, ""); l.addView(d2);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        new AlertDialog.Builder(this).setTitle("▦ RECT PATTERN · arreglo").setView(sv)
                .setPositiveButton("✔ Hacer", (dd, w) -> {
                    Double a = valorDe(Teclado.tx(n1)), b = valorDe(Teclado.tx(n2));
                    if (a == null || b == null || valorDe(Teclado.tx(d1)) == null) { aviso("Revise los números"); return; }
                    int k1 = (int) Math.round(a), k2 = (int) Math.round(b);
                    if (k1 < 1 || k2 < 1 || k1 * k2 < 2 || k1 * k2 > 50) { aviso("Entre 2 y 50 en total (para que el celular no se ponga lento)"); return; }
                    antes();
                    Boceto.Patron pt = viejo;
                    if (pt == null) {
                        pt = new Boceto.Patron();
                        pt.id = boceto.b.nuevoId();
                        pt.tipo = Boceto.PAT_LINEAL;
                        pt.orig.addAll(s);
                        boceto.b.patrones.add(pt);
                    }
                    pt.ang = dir[0] * 90;
                    pt.ang2 = pt.ang + 90;
                    pt.n = k1; pt.n2 = k2;
                    pt.dist = Teclado.tx(d1).trim();
                    pt.dist2 = k2 > 1 ? Teclado.tx(d2).trim() : "";
                    hacerCopias(boceto.b, pt);
                    boceto.sel.clear();
                    despuesDeModificar("▦ Arreglo de " + (k1 * k2) + " amarrado: toque su renglón en Operaciones para cambiar cantidad o distancia");
                    volverSiPieza();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** CIRC PATTERN · repetir alrededor de un centro. */
    private void arregloCircular(Boceto.Patron viejo) {
        if (viejo != null) { dialogoCircular(viejo.orig, viejo.centro, viejo); return; }
        if (faltaEscoger("repetir en círculo")) return;
        List<Integer> s = escogidas();
        VistaBoceto.Pedido p = pedido("Arreglo circular", t -> {
            VistaBoceto.Toque c = t.get(0);
            int centro = c.punto;
            if (centro < 0) {   // centro nuevo: un circulito punteado de referencia (no se perfora), se puede acotar
                Boceto.Ent ref = boceto.b.ent(Boceto.CIRCULO);
                ref.a = boceto.b.punto(c.x, c.y).id;
                ref.r = 2;
                ref.punteada = true;
                ref.texto = "Centro";
                centro = ref.a;
            }
            dialogoCircular(s, centro, null);
        }, "CIRC PATTERN · toque el centro (un punto o el centro de un círculo)");
        p.linea = false;
        boceto.pedir(p);
    }

    private void dialogoCircular(List<Integer> s, int centro, Boceto.Patron viejo) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Cuántas en total (contando la original)"));
        EditText n = campoTexto(viejo == null ? "6" : String.valueOf(viejo.n), ""); l.addView(n);
        l.addView(etiqueta("Ángulo que ocupan (360 = la vuelta completa)"));
        double total = 360;
        if (viejo != null) {
            Double pz = valorDe(viejo.dist);
            if (pz != null && Math.abs(pz * viejo.n - 360) > 0.01) total = pz * (viejo.n - 1);
        }
        EditText g = campoTexto(Formula.n(Math.round(total * 1000) / 1000.0), ""); l.addView(g);
        new AlertDialog.Builder(this).setTitle("◎ CIRC PATTERN · arreglo circular").setView(l)
                .setPositiveButton("✔ Hacer", (d, w) -> {
                    Double nn = valorDe(Teclado.tx(n)), gg = valorDe(Teclado.tx(g));
                    if (nn == null || gg == null) return;
                    int k = (int) Math.round(nn);
                    if (k < 2 || k > 36) { aviso("Entre 2 y 36"); return; }
                    double paso = Math.abs(gg - 360) < 1e-6 ? 360.0 / k : gg / (k - 1);
                    antes();
                    Boceto.Patron pt = viejo;
                    if (pt == null) {
                        pt = new Boceto.Patron();
                        pt.id = boceto.b.nuevoId();
                        pt.tipo = Boceto.PAT_CIRCULAR;
                        pt.orig.addAll(s);
                        pt.centro = centro;
                        boceto.b.patrones.add(pt);
                    }
                    pt.n = k;
                    pt.dist = Formula.n(Math.round(paso * 1000) / 1000.0);
                    hacerCopias(boceto.b, pt);
                    boceto.sel.clear();
                    despuesDeModificar("◎ " + k + " en círculo, amarradas");
                    volverSiPieza();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Tocar el renglón de un arreglo en Operaciones: cambiarlo. */
    private void editarPatron(Boceto.Patron pt) {
        if (pt.tipo == Boceto.PAT_LINEAL) arregloLineal(pt);
        else if (pt.tipo == Boceto.PAT_CIRCULAR) arregloCircular(pt);
        else new AlertDialog.Builder(this).setTitle(pt.texto()).setMessage("La copia sigue al original. Para soltarla, use 🗑 en su renglón.").setPositiveButton("Listo", null).show();
    }

    /** v7.8: si el arreglo se pidió desde la pieza (3D), al terminar vuelve a la pieza con las perforaciones nuevas. */
    private boolean volverAlTerminar;
    private int dirInicial;

    /** ⁙ PATTERN en la pieza: espejo con plano o arreglo de una perforación/corte (se hace en su boceto y vuelve solo). */
    private void patron3D() {
        Pieza p = porId(escogida);
        if (p == null) p = piezaPrincipal();
        if (p == null) { aviso("Primero haga la pieza"); return; }
        final Pieza pz = p;
        List<String> nom = new ArrayList<>();
        List<Object[]> ops = new ArrayList<>();   // {hoja, ents}
        int k = 1;
        for (Pieza.Hueco hu : p.huecos) if (hu.hoja >= 0 && porHoja(hu.hoja) != null) { nom.add("⬤ Perforación " + k++ + (hu.tornillo != null ? " · 🔩 " + hu.tornillo : "")); ops.add(new Object[]{porHoja(hu.hoja), hu.ents}); }
        for (Pieza.Corte co : p.cortes) if (co.hoja >= 0 && porHoja(co.hoja) != null) { nom.add("✂ Corte " + k++); ops.add(new Object[]{porHoja(co.hoja), co.ents}); }
        if (ops.isEmpty()) { aviso("⁙ PATTERN repite perforaciones y cortes: primero haga uno (toque una cara → boceto → DONE)"); return; }
        new AlertDialog.Builder(this).setTitle("⁙ PATTERN · ¿qué repite?").setItems(nom.toArray(new String[0]), (d, w) -> {
            Hoja h = (Hoja) ops.get(w)[0];
            @SuppressWarnings("unchecked") List<Integer> ents = new ArrayList<>((List<Integer>) ops.get(w)[1]);
            float[] largo = Vista3D.ejes(pz)[0];
            boolean largoEnX = Math.abs(pp3(h.ex, largo)) >= Math.abs(pp3(h.ey, largo));
            new AlertDialog.Builder(this).setTitle("⁙ " + nom.get(w))
                    .setItems(new String[]{"⇋ MIRROR · plano por la mitad del largo", "⇋ MIRROR · plano por la mitad del ancho",
                            "▦ RECT PATTERN · a lo largo", "▦ RECT PATTERN · a lo ancho", "◎ CIRC PATTERN · alrededor de un centro"}, (d2, w2) -> {
                        abrirHoja(h);
                        boceto.sel.clear();
                        boceto.sel.addAll(ents);
                        boceto.invalidate();
                        volverAlTerminar = true;
                        if (w2 <= 1) {
                            double[] c = cajaReferencia(ents);
                            if (c == null) { volverAlTerminar = false; aviso("No encontré el borde de la cara"); return; }
                            boolean vertical = (w2 == 0) == largoEnX;   // mitad del largo: la línea corta el largo
                            crearEspejo(ents, lineaMitad(c, vertical));
                        } else if (w2 <= 3) {
                            dirInicial = (w2 == 2) == largoEnX ? 0 : 1;
                            arregloLineal(null);
                        } else arregloCircular(null);
                    }).setNegativeButton("Cancelar", null).show();
        }).setNegativeButton("Cancelar", null).show();
    }

    private void volverSiPieza() {
        if (!volverAlTerminar) return;
        volverAlTerminar = false;
        listoTodo();
    }

    private void escalarSel() {
        if (faltaEscoger("agrandar o achicar")) return;
        List<Integer> s = escogidas();
        boceto.pedir(pedido("Escalar", t -> {
            VistaBoceto.Toque c = t.get(0);
            EditText e = campoTexto("2", "");
            dialogo("⤢ Escalar: cuántas veces (2 = el doble, 0.5 = la mitad)", e, "Escalar", () -> {
                Double f = valorDe(Teclado.tx(e));
                if (f == null || f <= 0) { aviso("Escriba un número mayor que cero"); return; }
                antes();
                Editar2D.transformar(boceto.b, s, Editar2D.escala(c.x, c.y, f), true, f, false);
                despuesDeModificar("Escalado ×" + Formula.n(f));
            });
        }, "Escalar: toque el punto que se queda quieto"));
    }

    // ---------------- v7.2: ▭ Pared (tubo con una sola cota) y ◫ Región ----------------

    private double ultPared = 1.5;

    /** ▭ Pared: el rectángulo de adentro sale amarrado al de afuera con el espesor (una sola medida: E1). */
    private void pared() {
        EditText e = campoTexto(Formula.n(ultPared), "mm");
        dialogo("▭ Pared: espesor del tubo en mm (ej. 1.5)", e, "Seguir", () -> {
            String txt = Teclado.tx(e).trim();
            Double d = valorDe(txt);
            if (d == null || d <= 0) { aviso("Escriba un espesor mayor que cero"); return; }
            ultPared = d;
            VistaBoceto.Pedido p = pedido("Pared", t -> {
                antes();
                String err = Editar2D.paredAdentro(boceto.b, t.get(0).ent, d);
                if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
                String nom = null;
                for (int i = 1; i < 999; i++) if (medidas.buscar("E" + i) == null) { nom = "E" + i; break; }
                if (nom != null) medidas.filas.add(new Medidas.Fila(nom, txt));
                for (int[] par : Editar2D.ultimosPares) {
                    Boceto.Ent ln = boceto.b.entPorId(par[0]);
                    if (ln == null) continue;
                    Boceto.Restr r = new Boceto.Restr();
                    r.tipo = Boceto.C_PL;
                    r.e1 = par[1];
                    r.p1 = ln.a;
                    r.formula = nom != null ? nom : txt;
                    boceto.b.restr.add(r);
                }
                despuesDeModificar("Pared de " + Formula.n(d) + " mm" + (nom != null ? " (cota " + nom + ": cámbiela y el tubo se ajusta)" : "") + ". Toque entre los dos para extruir el tubo");
            }, "Pared " + Formula.n(d) + " mm: toque una línea de la figura de afuera");
            p.quiereEnt[0] = true;
            p.linea = false;
            boceto.pedir(p);
        });
    }

    /** ◫ Región: toque adentro y se ve qué área queda (como AutoCAD); luego se puede extruir de una. */
    private void region() {
        if (boceto.b.vacio()) { aviso("Primero dibuje figuras cerradas"); return; }
        VistaBoceto.Pedido p = pedido("Región", t -> {
            Editar2D.Figura f = Editar2D.figuraEn(boceto.b, t.get(0).x, t.get(0).y);
            if (f == null) { aviso("Ahí no hay figura cerrada"); return; }
            int nh = f.huecos.size();
            double area = Editar2D.areaPol(f.pol);
            for (double[][] q : f.polHuecos) area -= Editar2D.areaPol(q);
            String que = nh == 0 ? "una figura llena (sale maciza)" : "el área entre la figura y " + nh + (nh == 1 ? " hueco (sale hueca, como tubo)" : " huecos (sale con huecos)");
            new AlertDialog.Builder(this).setTitle("◫ Región")
                    .setMessage("Escogió " + que + ".\nÁrea: " + Formula.n(Math.round(area * 10) / 10.0) + " mm²")
                    .setPositiveButton("⬆ Extruir esta región", (d, w) -> dialogoExtruir(hoja, f, false))
                    .setNegativeButton("Cerrar", null).show();
        }, "Región: toque entre las dos figuras (tubo) o adentro de la pequeña (solo esa)");
        p.linea = false;
        p.crudo = true;
        boceto.pedir(p);
    }

    // ---------------- v7.3: SUBTRACT, UNION y DIVIDE ----------------

    /** La figura cerrada (lazo) que tiene esta línea, círculo o arco; -1 si no está en ninguna. */
    private static int lazoDe(List<List<Integer>> ls, int entId) {
        for (int i = 0; i < ls.size(); i++) if (ls.get(i).contains(entId)) return i;
        return -1;
    }

    /** SUBTRACT: toque la figura de afuera y la de adentro: queda la región con hueco (la pared del tubo). */
    private void sustraer() {
        if (boceto.b.vacio()) { aviso("Primero dibuje las dos figuras cerradas"); return; }
        VistaBoceto.Pedido p = pedido("Sustraer", t -> {
            List<double[][]> pols = new ArrayList<>();
            List<List<Integer>> ls = Editar2D.figuras(boceto.b, pols);
            int ia = lazoDe(ls, t.get(0).ent), ib = lazoDe(ls, t.get(1).ent);
            if (ia < 0 || ib < 0) { aviso("SUBTRACT: las dos tienen que ser figuras cerradas (use DOCTOR si alguna quedó abierta)"); return; }
            if (ia == ib) { aviso("SUBTRACT: tocó la misma figura dos veces. Toque la de afuera y luego la de adentro"); return; }
            double[][] pa = pols.get(ia), pb = pols.get(ib);
            if (pa == null || pb == null) { aviso("SUBTRACT: no pude leer la forma de esas figuras"); return; }
            if (Editar2D.areaPol(pb) > Editar2D.areaPol(pa)) { int x = ia; ia = ib; ib = x; double[][] y = pa; pa = pb; pb = y; }
            for (double[] q : pb) if (!Editar2D.adentro(pa, q[0], q[1])) { aviso("SUBTRACT: la figura de adentro tiene que quedar toda dentro de la de afuera"); return; }
            Editar2D.Figura f = new Editar2D.Figura();
            f.borde = ls.get(ia);
            f.pol = pa;
            f.huecos.add(ls.get(ib));
            f.polHuecos.add(pb);
            double area = Editar2D.areaPol(pa) - Editar2D.areaPol(pb);
            lc.historial("SUBTRACT ✓ región con hueco · " + Formula.n(Math.round(area * 10) / 10.0) + " mm²");
            final boolean lam = LAMINA.equals(modo) && hoja.pieza < 0;
            new AlertDialog.Builder(this).setTitle("SUBTRACT · región con hueco")
                    .setMessage("Quedó la figura de afuera menos la de adentro (como la pared de un tubo).\nÁrea: " + Formula.n(Math.round(area * 10) / 10.0) + " mm²")
                    .setPositiveButton("⬆ EXTRUDE (tubo hueco)", (d, w) -> dialogoExtruir(hoja, f, lam))
                    .setNegativeButton("Seguir dibujando", null).show();
        }, "SUBTRACT · Toque una línea de la figura de AFUERA", "SUBTRACT · Ahora toque una línea de la figura de ADENTRO (el hueco)");
        p.quiereEnt[0] = true;
        p.quiereEnt[1] = true;
        p.linea = false;
        boceto.pedir(p);
    }

    /** UNION: dos figuras que se tocan por un lado quedan como una sola: la línea del medio desaparece. */
    private void unirFiguras() {
        if (boceto.b.vacio()) { aviso("Primero dibuje las dos figuras cerradas"); return; }
        VistaBoceto.Pedido p = pedido("Unir figuras", t -> {
            antes();
            String err = Editar2D.unirFiguras(boceto.b, t.get(0).ent, t.get(1).ent);
            if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
            lc.historial("UNION ✓ una sola figura");
            despuesDeModificar("UNION: quedó una sola figura (se quitó la línea del medio)");
        }, "UNION · Toque una línea de la primera figura", "UNION · Ahora toque una línea de la otra figura (la que está pegada)");
        p.quiereEnt[0] = true;
        p.quiereEnt[1] = true;
        p.linea = false;
        boceto.pedir(p);
    }

    /** 7 DIVIDE: la línea queda partida en partes iguales (cada parte amarrada igual a la primera). */
    private void dividir() {
        VistaBoceto.Pedido p = pedido("partes iguales", t -> {
            Boceto bb = boceto.b;
            Boceto.Ent e = bb.entPorId(t.get(0).ent);
            if (e == null || e.tipo != Boceto.LINEA) { aviso("DIVIDE: toque una línea"); return; }
            Teclado.pedir(this, "DIVIDE: ¿en cuántas partes iguales?", 2, v -> {
                int n = (int) Math.round(v);
                if (n < 2 || n > 100) { aviso("DIVIDE: de 2 a 100 partes"); return; }
                Boceto.Punto a = bb.puntos.get(e.a), q = bb.puntos.get(e.b);
                if (a == null || q == null) return;
                antes();
                int hv = -1;
                for (Boceto.Restr r : bb.restr) if ((r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT) && r.e1 == e.id) hv = r.tipo;
                Boceto.Ent primera = null;
                Boceto.Punto ant = a;
                double ax = a.x, ay = a.y, bx = q.x, by = q.y;
                List<Boceto.Ent> nuevas = new ArrayList<>();
                for (int i = 1; i <= n; i++) {
                    Boceto.Punto sig = i == n ? q : bb.punto(ax + (bx - ax) * i / n, ay + (by - ay) * i / n);
                    Boceto.Ent ln = bb.linea(ant, sig);
                    nuevas.add(ln);
                    if (primera == null) primera = ln;
                    else {
                        bb.restriccion(Boceto.IGUAL, primera.id, ln.id, -1, -1, null);
                        if (hv < 0) bb.restriccion(Boceto.PARAL, primera.id, ln.id, -1, -1, null);
                    }
                    if (hv >= 0) bb.restriccion(hv, ln.id, -1, -1, -1, null);
                    ant = sig;
                }
                // las cotas y amarres de la línea vieja que eran de largo pasan a la suma; los demás se quitan con ella
                bb.ents.remove(e);
                bb.restr.removeIf(r -> r.e1 == e.id || r.e2 == e.id);
                bb.limpiarPuntos();
                recalcular();
                lc.historial("DIVIDE ✓ " + n + " partes iguales");
                aviso("DIVIDE: la línea quedó en " + n + " partes iguales de " + Formula.n(Math.hypot(bx - ax, by - ay) / n) + " mm");
            });
        }, "DIVIDE · Toque la línea que quiere partir en partes iguales");
        p.quiereEnt[0] = true;
        p.linea = false;
        boceto.pedir(p);
    }

    private void desfase() {
        EditText e = campoTexto(Formula.n(ultDesfase), "mm");
        dialogo("⫽ Desfase: a cuántos mm (o fórmula, ej. tubo)", e, "Seguir", () -> {
            Double d = valorDe(Teclado.tx(e));
            if (d == null || d <= 0) { aviso("Escriba una distancia mayor que cero"); return; }
            ultDesfase = d;
            VistaBoceto.Pedido p = pedido("Desfase", t -> {
                antes();
                String err = Editar2D.desfase(boceto.b, t.get(0).ent, d, t.get(1).x, t.get(1).y);
                if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
                despuesDeModificar(null);
            }, "Desfase " + Formula.n(d) + " mm: toque la línea, el círculo o el arco (una línea de un rectángulo desfasa todo el rectángulo)",
                    "Ahora toque hacia qué lado (adentro o afuera)");
            p.quiereEnt[0] = true;
            p.repetir = true;
            p.linea = false;
            boceto.pedir(p);
        });
    }

    private void recortar() {
        VistaBoceto.Pedido p = pedido("Recortar", t -> {
            antes();
            String err = Editar2D.recortar(boceto.b, t.get(0).ent, t.get(0).x, t.get(0).y);
            if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
            despuesDeModificar(null);
        }, "Recortar: toque el pedazo que sobra (se corta hasta donde cruza con otra cosa). Siga tocando; termine con ✓ Listo");
        p.quiereEnt[0] = true;
        p.repetir = true;
        p.linea = false;
        boceto.pedir(p);
    }

    private void extender() {
        VistaBoceto.Pedido p = pedido("Extender", t -> {
            antes();
            String err = Editar2D.extender(boceto.b, t.get(0).ent, t.get(0).x, t.get(0).y);
            if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
            despuesDeModificar(null);
        }, "Extender: toque la línea cerca de la punta que quiere alargar (llega hasta lo primero que encuentre)");
        p.quiereEnt[0] = true;
        p.repetir = true;
        p.linea = false;
        boceto.pedir(p);
    }

    private void partir() {
        VistaBoceto.Pedido p = pedido("Partir", t -> {
            antes();
            String err = Editar2D.partir(boceto.b, t.get(0).ent, t.get(0).x, t.get(0).y);
            if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
            despuesDeModificar(null);
        }, "Partir: toque la línea donde la quiere partir (sirve el imán de la mitad)");
        p.quiereEnt[0] = true;
        p.repetir = true;
        p.linea = false;
        boceto.pedir(p);
    }

    private void esquina(boolean redondo) {
        EditText e = campoTexto(Formula.n(redondo ? ultRadio : ultChaflan), "mm");
        dialogo(redondo ? "◜ Empalme: radio (mm o fórmula)" : "◸ Chaflán: cuánto se corta en cada lado (mm)", e, "Seguir", () -> {
            Double v = valorDe(Teclado.tx(e));
            if (v == null || v <= 0) { aviso("Escriba una medida mayor que cero"); return; }
            if (redondo) ultRadio = v; else ultChaflan = v;
            VistaBoceto.Pedido p = pedido(redondo ? "Empalme" : "Chaflán", t -> {
                antes();
                String err = Editar2D.esquina(boceto.b, t.get(0).punto, v, redondo);
                if (err != null) { atras.remove(atras.size() - 1); aviso(err); return; }
                despuesDeModificar(null);
            }, (redondo ? "Empalme R" : "Chaflán ") + Formula.n(v) + ": toque la esquina (el punto donde se juntan dos líneas)");
            p.quierePunto[0] = true;
            p.repetir = true;
            p.linea = false;
            boceto.pedir(p);
        });
    }

    private void matriz() {
        if (faltaEscoger("repetir")) return;
        List<Integer> s = escogidas();
        new AlertDialog.Builder(this).setTitle("▦ Matriz: repetir lo escogido")
                .setItems(new String[]{"▦ En filas y columnas", "◎ En círculo"}, (d, w) -> {
                    if (w == 0) matrizFilas(s); else matrizCirculo(s);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void matrizFilas(List<Integer> s) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Columnas (cuántas a lo ancho, contando la original)"));
        EditText col = campoTexto("4", ""); l.addView(col);
        l.addView(etiqueta("Distancia entre columnas (mm, negativo = a la izquierda)"));
        EditText dx = campoTexto("100", ""); l.addView(dx);
        l.addView(etiqueta("Filas (cuántas hacia arriba, contando la original)"));
        EditText fil = campoTexto("1", ""); l.addView(fil);
        l.addView(etiqueta("Distancia entre filas (mm, negativo = hacia abajo)"));
        EditText dy = campoTexto("100", ""); l.addView(dy);
        new AlertDialog.Builder(this).setTitle("▦ Matriz en filas y columnas").setView(l)
                .setPositiveButton("Hacer", (d, w) -> {
                    Double c = valorDe(Teclado.tx(col)), f = valorDe(Teclado.tx(fil));
                    Double x = valorDe(Teclado.tx(dx)), y = valorDe(Teclado.tx(dy));
                    if (c == null || f == null || x == null || y == null) return;
                    int nc = (int) Math.round(c), nf = (int) Math.round(f);
                    if (nc < 1 || nf < 1 || nc * nf > 400) { aviso("Entre 1 y 400 copias en total"); return; }
                    antes();
                    for (int i = 0; i < nc; i++) for (int j = 0; j < nf; j++) {
                        if (i == 0 && j == 0) continue;
                        Editar2D.copiar(boceto.b, s, Editar2D.traslado(i * x, j * y), true, 1, false);
                    }
                    despuesDeModificar((nc * nf - 1) + " copias");
                }).setNegativeButton("Cancelar", null).show();
    }

    private void matrizCirculo(List<Integer> s) {
        boceto.pedir(pedido("Matriz", t -> {
            VistaBoceto.Toque c = t.get(0);
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setPadding(dp(18), dp(4), dp(18), 0);
            l.addView(etiqueta("Cuántas en total (contando la original)"));
            EditText n = campoTexto("6", ""); l.addView(n);
            l.addView(etiqueta("Ángulo que ocupan (360 = la vuelta completa)"));
            EditText g = campoTexto("360", ""); l.addView(g);
            new AlertDialog.Builder(this).setTitle("◎ Matriz en círculo").setView(l)
                    .setPositiveButton("Hacer", (d, w) -> {
                        Double nn = valorDe(Teclado.tx(n)), gg = valorDe(Teclado.tx(g));
                        if (nn == null || gg == null) return;
                        int k = (int) Math.round(nn);
                        if (k < 2 || k > 360) { aviso("Entre 2 y 360"); return; }
                        double paso = Math.abs(gg - 360) < 1e-6 ? 360.0 / k : gg / (k - 1);
                        antes();
                        for (int i = 1; i < k; i++) {
                            int dd = Editar2D.giroDerecho(paso * i);
                            Editar2D.copiar(boceto.b, s, Editar2D.giro(c.x, c.y, paso * i), dd >= 0, 1, dd == 1);
                        }
                        despuesDeModificar((k - 1) + " copias en círculo");
                    }).setNegativeButton("Cancelar", null).show();
        }, "Matriz en círculo: toque el centro"));
    }

    /** Después de modificar: se resuelve; si algo no cuadró se avisa (se puede deshacer). */
    private void despuesDeModificar(String ok) {
        boolean bien = recalcular();
        if (!bien) aviso("⚠ Quedó algo que no cuadra con las medidas o amarres. Toque ↶ Atrás si no le gusta");
        else if (ok != null) aviso("✔ " + ok);
        if (boceto.pedido == null) { herrActiva = "Ver"; marcarHerr(); }
    }

    private void dialogo(String titulo, View v, String si, Runnable r) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(v);
        new AlertDialog.Builder(this).setTitle(titulo).setView(l)
                .setPositiveButton(si, (d, w) -> r.run())
                .setNegativeButton("Cancelar", null).show();
    }

    // ---------------- Amarrar (botones directos) ----------------

    private void amarrar(int tipo) {
        Boceto bb = boceto.b;
        List<Boceto.Ent> s = new ArrayList<>();
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null) s.add(e); }
        List<Integer> pts = new ArrayList<>();
        for (Integer id : boceto.selPts) if (bb.puntos.containsKey(id)) pts.add(id);
        if (boceto.modo != VistaBoceto.VER) { boceto.ponerModo(VistaBoceto.VER); herrActiva = "Ver"; marcarHerr(); mostrarCasilla(); }
        String falta = null;
        switch (tipo) {
            case Boceto.HORIZ: case Boceto.VERT: {
                List<Boceto.Ent> ls = new ArrayList<>();
                for (Boceto.Ent e : s) if (e.tipo == Boceto.LINEA) ls.add(e);
                if (ls.isEmpty()) { falta = "Toque una o varias líneas"; break; }
                antes();
                for (Boceto.Ent e : ls) {
                    bb.restr.removeIf(r -> (r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT) && r.e1 == e.id);
                    bb.restriccion(tipo, e.id, -1, -1, -1, null);
                }
                terminarAmarre();
                return;
            }
            case Boceto.PERP: case Boceto.PARAL:
                if (s.size() != 2 || s.get(0).tipo != Boceto.LINEA || s.get(1).tipo != Boceto.LINEA) { falta = "Toque exactamente dos líneas"; break; }
                poner(tipo, s.get(0).id, s.get(1).id, -1, -1);
                boceto.limpiarSeleccion();
                return;
            case Boceto.IGUAL:
                if (s.size() < 2) { falta = "Toque dos o más líneas (o círculos)"; break; }
                {
                    boolean lineas = s.get(0).tipo == Boceto.LINEA;
                    for (Boceto.Ent e : s) if ((e.tipo == Boceto.LINEA) != lineas || e.tipo == Boceto.TEXTO) { falta = "Todas deben ser líneas, o todas círculos y arcos"; break; }
                    if (falta != null) break;
                    antes();
                    for (int i = 1; i < s.size(); i++) bb.restriccion(Boceto.IGUAL, s.get(0).id, s.get(i).id, -1, -1, null);
                    terminarAmarre();
                    return;
                }
            case Boceto.COINC:
                if (pts.size() == 2) { poner(Boceto.COINC, -1, -1, pts.get(0), pts.get(1)); boceto.limpiarSeleccion(); return; }
                if (pts.size() == 1 && s.size() == 1 && s.get(0).tipo != Boceto.TEXTO) { poner(Boceto.SOBRE, s.get(0).id, -1, pts.get(0), -1); boceto.limpiarSeleccion(); return; }
                falta = "Toque dos puntos (quedan unidos), o un punto y una línea (el punto queda sobre la línea)";
                break;
            case Boceto.TANG: {
                Boceto.Ent ln = null, ci = null;
                for (Boceto.Ent e : s) { if (e.tipo == Boceto.LINEA) ln = e; else if (e.tipo == Boceto.CIRCULO || e.tipo == Boceto.ARCO) ci = e; }
                if (s.size() != 2 || ln == null || ci == null) { falta = "Toque una línea y un círculo (o arco)"; break; }
                poner(Boceto.TANG, ln.id, ci.id, -1, -1);
                boceto.limpiarSeleccion();
                return;
            }
            case Boceto.FIJO:
                if (pts.isEmpty()) { falta = "Toque uno o dos puntos para dejarlos fijos (o sueltos si ya estaban fijos)"; break; }
                antes();
                for (Integer p : pts) {
                    boolean ya = false;
                    for (Boceto.Restr r : bb.restr) if (r.tipo == Boceto.FIJO && r.p1 == p) ya = true;
                    if (ya) bb.restr.removeIf(r -> r.tipo == Boceto.FIJO && r.p1 == p);
                    else bb.restriccion(Boceto.FIJO, -1, -1, p, -1, null);
                }
                terminarAmarre();
                return;
        }
        if (falta != null) aviso(falta);
    }

    private void terminarAmarre() {
        if (!recalcular()) { revertir(); recalcular(); aviso("⚠ No se puso: choca con otra medida o amarre (sobraría)"); return; }
        boceto.limpiarSeleccion();
    }

    /** v6.3: ⫴ distancia entre dos líneas paralelas (por ejemplo, el grueso de un muro). */
    private void cotaParalelas() {
        Boceto bb = boceto.b;
        List<Boceto.Ent> s = new ArrayList<>();
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo == Boceto.LINEA) s.add(e); }
        if (s.size() != 2) { aviso("Toque las dos líneas paralelas y luego ⫴ Entre paral."); return; }
        Boceto.Ent l1 = s.get(0), l2 = s.get(1);
        boolean yaParal = false;
        for (Boceto.Restr r : bb.restr) {
            if (r.tipo == Boceto.PARAL && (r.e1 == l1.id && r.e2 == l2.id || r.e1 == l2.id && r.e2 == l1.id)) yaParal = true;
        }
        boolean hv1 = false, hv2 = false;
        for (Boceto.Restr r : bb.restr) if (r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT) { if (r.e1 == l1.id) hv1 = true; if (r.e1 == l2.id) hv2 = true; }
        // v6.6: un borde de la cara (punteado y fijo) ya está quieto: si la otra línea ya es ═ o ║, no se repite el amarre (eso chocaba)
        boolean f1 = fijaLinea(bb, l1), f2 = fijaLinea(bb, l2);
        if (!yaParal && !((hv1 || f1) && (hv2 || f2))) { antes(); bb.restriccion(Boceto.PARAL, l1.id, l2.id, -1, -1, null); }
        if (f1 && !f2) { Boceto.Ent t = l1; l1 = l2; l2 = t; }   // la cota va de la línea que se mueve al borde quieto
        Boceto.Restr r = new Boceto.Restr();
        r.tipo = Boceto.C_PL; r.e1 = l1.id; r.p1 = l2.a;
        pedirCota(r, null);
        boceto.limpiarSeleccion();
    }

    private static boolean fijaLinea(Boceto bb, Boceto.Ent e) {
        if (e.punteada) return true;
        Boceto.Punto a = bb.puntos.get(e.a), b = bb.puntos.get(e.b);
        return a != null && b != null && a.fijo && b.fijo;
    }

    /** v6.3: ⟂ distancia de un punto a una línea. */
    private void cotaPuntoLinea() {
        Boceto bb = boceto.b;
        Boceto.Ent ln = null;
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo == Boceto.LINEA) ln = e; }
        int pt = -1;
        for (Integer id : boceto.selPts) if (bb.puntos.containsKey(id)) pt = id;
        if (pt < 0) for (Integer id : boceto.sel) {   // v6.5: si escogió un círculo, vale su centro
            Boceto.Ent e = bb.entPorId(id);
            if (e != null && (e.tipo == Boceto.CIRCULO || e.tipo == Boceto.ARCO)) pt = e.a;
        }
        if (ln == null || pt < 0) { aviso("Toque el centro (o el círculo) y un borde, y luego ⟂ Punto-línea"); return; }
        Boceto.Restr r = new Boceto.Restr();
        r.tipo = Boceto.C_PL; r.e1 = ln.id; r.p1 = pt;
        pedirCota(r, null);
        boceto.limpiarSeleccion();
    }

    // ---------------- v6.6: herramientas de GnaCAD ----------------

    /** ⊶ Unir: dos líneas en fila (que se tocan o casi) quedan como una sola. */
    private void unirLineas() {
        Boceto bb = boceto.b;
        List<Boceto.Ent> ls = new ArrayList<>();
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo == Boceto.LINEA) ls.add(e); }
        if (ls.size() < 2) { aviso("Con ✋ Ver toque las líneas que quiere unir y luego ⊶ Unir"); return; }
        antes();
        int unidas = 0;
        boolean otra = true;
        while (otra) {
            otra = false;
            for (int i = 0; i < ls.size() && !otra; i++) for (int j = 0; j < ls.size() && !otra; j++) {
                if (i == j) continue;
                Boceto.Ent a = ls.get(i), b = ls.get(j);
                int[][] pares = {{a.b, b.a, a.a, b.b}, {a.b, b.b, a.a, b.a}, {a.a, b.a, a.b, b.b}, {a.a, b.b, a.b, b.a}};
                for (int[] q : pares) {
                    Boceto.Punto m1 = bb.puntos.get(q[0]), m2 = bb.puntos.get(q[1]), e1 = bb.puntos.get(q[2]), e2 = bb.puntos.get(q[3]);
                    if (m1 == null || m2 == null || e1 == null || e2 == null) continue;
                    if (Math.hypot(m1.x - m2.x, m1.y - m2.y) > 1) continue;
                    // en fila: la punta del medio está sobre la recta de las puntas de afuera
                    double L = Math.hypot(e2.x - e1.x, e2.y - e1.y);
                    if (L < 1) continue;
                    double dist = Math.abs((e2.x - e1.x) * (e1.y - m1.y) - (e1.x - m1.x) * (e2.y - e1.y)) / L;
                    if (dist > 0.5) continue;
                    Boceto.Ent n = bb.linea(e1, e2);
                    for (Boceto.Restr r : bb.restr) if ((r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT) && (r.e1 == a.id || r.e1 == b.id)) { bb.restriccion(r.tipo, n.id, -1, -1, -1, null); break; }
                    bb.borrar(a); bb.borrar(b);
                    ls.remove(a); ls.remove(b); ls.add(n);
                    unidas++; otra = true;
                    break;
                }
            }
        }
        boceto.limpiarSeleccion();
        recalcular();
        aviso(unidas == 0 ? "⚠ Esas líneas no están en fila o no se tocan" : "⊶ Unidas: " + unidas + (unidas == 1 ? " unión" : " uniones"));
    }

    /** ⊹ Descomponer: la figura queda como líneas sueltas, sin los amarres de forma (═ ║ ∥ ⊥ = ◡). */
    private void descomponer() {
        Boceto bb = boceto.b;
        Set<Integer> ids = new HashSet<>(boceto.sel);
        if (ids.isEmpty()) { aviso("Con ✋ Ver toque lo que quiere descomponer y luego ⊹ Descomponer"); return; }
        antes();
        int n0 = bb.restr.size();
        bb.restr.removeIf(r -> (r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT || r.tipo == Boceto.PARAL || r.tipo == Boceto.PERP || r.tipo == Boceto.IGUAL || r.tipo == Boceto.TANG)
                && (ids.contains(r.e1) || ids.contains(r.e2)));
        int q = n0 - bb.restr.size();
        boceto.limpiarSeleccion();
        recalcular();
        aviso("⊹ Descompuesta: se quitaron " + q + " amarres de forma; las cotas quedan");
    }

    /** ↦ Longitud: cambia el largo de la línea escribiendo la medida (queda como cota). */
    private void longitud() {
        Boceto bb = boceto.b;
        Boceto.Ent ln = null;
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo == Boceto.LINEA) ln = e; }
        if (ln == null) { aviso("Con ✋ Ver toque la línea y luego ↦ Longitud"); return; }
        final Boceto.Ent L = ln;
        Teclado.pedirFormula(this, "↦ Largo de la línea", Formula.n(Math.round(bb.largo(L) * 10) / 10.0), t -> {
            antes();
            Boceto.Restr c = null;
            for (Boceto.Restr r : bb.restr) if (r.tipo == Boceto.C_LARGO && r.e1 == L.id) c = r;
            if (c != null) c.formula = t; else bb.restriccion(Boceto.C_LARGO, L.id, -1, -1, -1, t);
            if (!recalcular()) { revertir(); recalcular(); aviso("⚠ No se pudo: choca con otra medida o amarre"); return; }
            boceto.limpiarSeleccion();
        });
    }

    private final List<Integer> cadenaCotas = new ArrayList<>();

    /** ⊢⊢ Cota continua (cada punto con el anterior) o ⊢ Línea base (todos desde el primero), como en AutoCAD. */
    private void cotasSeguidas(boolean base) {
        new AlertDialog.Builder(this).setTitle(base ? "⊢ Línea base" : "⊢⊢ Cota continua")
                .setItems(new String[]{"↔ Horizontales", "↕ Verticales"}, (d, w) -> {
                    cadenaCotas.clear();
                    final int tipo = w == 0 ? Boceto.C_HORIZ : Boceto.C_VERT;
                    VistaBoceto.Pedido p = pedido(base ? "Línea base" : "Cota continua", t -> {
                        int k = t.get(0).punto;
                        if (k < 0) { aviso("Toque encima de un punto"); return; }
                        if (!cadenaCotas.isEmpty()) {
                            int de = base ? cadenaCotas.get(0) : cadenaCotas.get(cadenaCotas.size() - 1);
                            Boceto.Punto a = boceto.b.puntos.get(de), b = boceto.b.puntos.get(k);
                            if (a != null && b != null && de != k) {
                                antes();
                                double v = Math.abs(tipo == Boceto.C_HORIZ ? b.x - a.x : b.y - a.y);
                                boceto.b.restriccion(tipo, -1, -1, de, k, Formula.n(Math.round(v * 10) / 10.0));
                                if (!recalcular()) { revertir(); recalcular(); aviso("⚠ Esa cota choca con otra"); return; }
                            }
                        }
                        cadenaCotas.add(k);
                        aviso(cadenaCotas.size() == 1 ? "Ahora toque el siguiente punto" : "Siga tocando puntos; ✓ Listo para terminar");
                    }, base ? "Línea base: toque el punto de arranque y luego los demás" : "Cota continua: toque los puntos en orden");
                    p.repetir = true;
                    p.linea = false;
                    p.quierePunto[0] = true;
                    boceto.pedir(p);
                }).show();
    }

    private void cotaAngulo() {
        Boceto bb = boceto.b;
        List<Boceto.Ent> s = new ArrayList<>();
        for (Integer id : boceto.sel) { Boceto.Ent e = bb.entPorId(id); if (e != null && e.tipo == Boceto.LINEA) s.add(e); }
        if (s.size() != 2) { boceto.ponerModo(VistaBoceto.VER); herrActiva = "Ver"; marcarHerr(); aviso("Toque dos líneas y luego ∠ Ángulo"); return; }
        Boceto.Restr r = new Boceto.Restr();
        r.tipo = Boceto.C_ANG; r.e1 = s.get(0).id; r.e2 = s.get(1).id;
        pedirCota(r, null);
        boceto.limpiarSeleccion();
    }

    // ---------------- Medir ----------------

    private void mostrarMedida(String txt, double[] linea) {
        boceto.medicion = txt;
        boceto.lineaMedida = linea;
        boceto.invalidate();
    }

    private void medirDistancia() {
        boceto.medicion = null;
        boceto.lineaMedida = null;
        VistaBoceto.Pedido p = pedido("Distancia", t -> {
            double ax = t.get(0).x, ay = t.get(0).y, bx = t.get(1).x, by = t.get(1).y;
            double d = Math.hypot(bx - ax, by - ay), g = Math.toDegrees(Math.atan2(by - ay, bx - ax));
            mostrarMedida("Distancia " + Formula.n(Math.round(d * 10) / 10.0) + " mm · ↔ " + Formula.n(Math.round(Math.abs(bx - ax) * 10) / 10.0)
                    + " · ↕ " + Formula.n(Math.round(Math.abs(by - ay) * 10) / 10.0) + " · " + Formula.n(Math.round(g * 10) / 10.0) + "°", new double[]{ax, ay, bx, by});
        }, "Distancia: toque el primer punto", "Ahora toque el segundo punto");
        p.repetir = true;
        boceto.pedir(p);
    }

    private void medirArea() {
        boceto.medicion = null;
        boceto.lineaMedida = null;
        VistaBoceto.Pedido p = pedido("Área", t -> {
            double[] a = Editar2D.area(boceto.b, t.get(0).x, t.get(0).y);
            if (a == null) { mostrarMedida(null, null); aviso("Toque adentro de una figura cerrada (rectángulo, polígono o círculo)"); return; }
            mostrarMedida("Área " + String.format(Locale.US, "%.3f", a[0] / 1e6) + " m² (" + Formula.n(Math.round(a[0])) + " mm²) · Perímetro "
                    + Formula.n(Math.round(a[1] * 10) / 10.0) + " mm", null);
        }, "Área: toque adentro de una figura cerrada");
        p.repetir = true;
        p.linea = false;
        p.crudo = true;
        boceto.pedir(p);
    }

    private void medirAngulo() {
        boceto.medicion = null;
        boceto.lineaMedida = null;
        VistaBoceto.Pedido p = pedido("Ángulo", t -> {
            Boceto.Ent e = boceto.b.entPorId(t.get(0).ent), f = boceto.b.entPorId(t.get(1).ent);
            if (e == null || f == null || e.tipo != Boceto.LINEA || f.tipo != Boceto.LINEA) { aviso("Toque dos líneas"); return; }
            double g = Editar2D.anguloEntre(boceto.b, e, f);
            mostrarMedida("Ángulo " + Formula.n(Math.round(g * 10) / 10.0) + "° (el otro lado " + Formula.n(Math.round((180 - g) * 10) / 10.0) + "°)", null);
        }, "Ángulo: toque la primera línea", "Ahora toque la segunda línea");
        p.quiereEnt[0] = true;
        p.quiereEnt[1] = true;
        p.repetir = true;
        p.linea = false;
        boceto.pedir(p);
    }

    private EditText campoTexto(String valor, String pista) {
        EditText e = new EditText(this);
        e.setTextSize(18);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        // v6.6: las casillas de medida salen VACÍAS y abren el teclado de ChpWork; las de nombre, el del celular solo al tocarlas
        boolean medida = Teclado.esNumero(valor) || pista != null && pista.matches("(?i).*(mm|grados|f[oó]rmula).*");
        if (medida) Teclado.numero(this, e, pista == null || pista.isEmpty() ? "Escriba la medida" : "Escriba la medida (" + pista + ")", valor);
        else {
            e.setText(valor);
            e.setHint(pista != null && pista.matches(".*[0-9].*") ? "" : pista);
            Teclado.letras(this, e);
        }
        return e;
    }

    private TextView etiqueta(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(0xFF90A4AE);
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    /** Escribir el valor de una cota nueva: un número (mm) o una fórmula de la tablita; y si quiere, ponerle nombre. */
    private void pedirCota(Boceto.Restr nueva, String sugerido) {
        Boceto bb = boceto.b;
        double actual = bb.medir(nueva);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Ahora mide: " + Formula.n(Math.round(actual * 10) / 10.0) + " mm"));
        l.addView(etiqueta("Toque la casilla y escriba la medida que debe tener (mm o fórmula). Si toca «Poner» sin escribir, queda con " + Formula.n(Math.round(actual * 10) / 10.0) + " mm"));
        EditText val = campoTexto(sugerido != null ? sugerido : Formula.n(Math.round(actual * 10) / 10.0), "");
        l.addView(val);
        l.addView(etiqueta("Nombre de la cota (para usarla en fórmulas, ej. L1 + 20). Bórrelo si no lo quiere"));
        EditText nom = campoTexto(nombreCotaNuevo(nueva.tipo), "sin nombre");
        l.addView(nom);
        new AlertDialog.Builder(this).setTitle("📏 " + Boceto.NOMBRES[nueva.tipo]).setView(l)
                .setPositiveButton("Poner", (d, w) -> {
                    String v = Teclado.tx(val).trim();
                    if (v.isEmpty()) return;
                    String n = Teclado.tx(nom).trim();
                    antes();
                    if (!n.isEmpty()) {
                        String ok = Medidas.nombreValido(n);
                        if (ok == null) { aviso("Ese nombre no sirve: use letras y números, sin espacios"); atras.remove(atras.size() - 1); return; }
                        Medidas.Fila f = medidas.buscar(ok);
                        if (f == null) { f = new Medidas.Fila(ok, v); medidas.filas.add(f); } else f.formula = v;
                        nueva.formula = ok;
                    } else nueva.formula = v;
                    bb.restr.add(nueva);
                    if (!recalcular() || nueva.error != null) {
                        String por = nueva.error != null ? nueva.error : "choca con otra medida o amarre";
                        revertir();
                        recalcular();
                        aviso("⚠ No se puso: " + por);
                    }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** v6.9: cada cota nace con letra y número (L1, L2… · ángulos A1, A2…) para poder hacer fórmulas. */
    private String nombreCotaNuevo(int tipo) {
        String letra = tipo == Boceto.C_ANG ? "A" : "L";
        for (int i = 1; i < 999; i++) if (medidas.buscar(letra + i) == null) return letra + i;
        return "";
    }

    private void pedirDistancia(int p1, int p2) {
        if (cotaPref == 1 || cotaPref == 2) {   // v7.3: 1 LINEAR = horizontal o vertical según cómo estén · 2 ALIGNED = en línea recta
            Boceto.Punto a = boceto.b.puntos.get(p1), q = boceto.b.puntos.get(p2);
            Boceto.Restr r = new Boceto.Restr();
            if (cotaPref == 2 || a == null || q == null) r.tipo = Boceto.C_DIST;
            else r.tipo = Math.abs(q.x - a.x) >= Math.abs(q.y - a.y) ? Boceto.C_HORIZ : Boceto.C_VERT;
            r.p1 = p1; r.p2 = p2;
            pedirCota(r, null);
            return;
        }
        new AlertDialog.Builder(this).setTitle("📏 Distancia entre los dos puntos")
                .setItems(new String[]{"↔ Horizontal", "↕ Vertical", "⤢ Alineada (en línea recta)"}, (d, w) -> {
                    Boceto.Restr r = new Boceto.Restr();
                    r.tipo = w == 0 ? Boceto.C_HORIZ : w == 1 ? Boceto.C_VERT : Boceto.C_DIST;
                    r.p1 = p1; r.p2 = p2;
                    pedirCota(r, null);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void editarCota(Boceto.Restr r) {
        // v7: cota con candado: no se cambia ni se borra hasta quitarle el candado
        if (r.candado) {
            new AlertDialog.Builder(this).setTitle("🔒 " + Boceto.NOMBRES[r.tipo])
                    .setMessage("Esta cota tiene candado: mide " + boceto.textoCota(r).replace("🔒", "") + " y no se puede cambiar ni borrar.")
                    .setPositiveButton("🔓 Quitar el candado", (d, w) -> { antes(); r.candado = false; recalcular(); aviso("🔓 Ya se puede cambiar"); })
                    .setNegativeButton("Dejarla así", null).show();
            return;
        }
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Hoy mide " + boceto.textoCota(r) + (r.error != null ? "\n⚠ " + r.error : "")));
        l.addView(etiqueta("Nuevo valor (mm) o fórmula"));
        EditText val = campoTexto(r.formula, "");
        l.addView(val);
        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        TextView cand = boton("🔒 Ponerle candado (dejarla fija)", 0xFF6D4C41, () -> {
            antes();
            r.candado = true;
            recalcular();
            if (dlg[0] != null) dlg[0].dismiss();
            aviso("🔒 Cota fija. Para cambiarla, tóquela y quite el candado");
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(12);
        l.addView(cand, cp);
        dlg[0] = new AlertDialog.Builder(this).setTitle("📏 " + Boceto.NOMBRES[r.tipo]).setView(l)
                .setPositiveButton("Cambiar", (d, w) -> {
                    String v = Teclado.tx(val).trim();
                    if (v.isEmpty() || v.equals(r.formula)) return;
                    antes();
                    int i = boceto.b.restr.indexOf(r);
                    // si la cota es solo el nombre de una fila, se cambia la fila (así se mueve todo lo que la usa)
                    Medidas.Fila f = medidas.buscar(r.formula);
                    if (f != null && Formula.numero(v) != null) f.formula = v; else r.formula = v;
                    boolean ok = recalcular();
                    Boceto.Restr rr = i >= 0 && i < boceto.b.restr.size() ? boceto.b.restr.get(i) : r;
                    if (!ok || rr.error != null) {
                        String por = rr.error != null ? rr.error : "choca con otra medida o amarre";
                        revertir();
                        recalcular();
                        aviso("⚠ No se cambió: " + por);
                    }
                })
                .setNeutralButton("🗑 Quitar cota", (d, w) -> { antes(); boceto.b.restr.remove(r); recalcular(); })
                .setNegativeButton("Cancelar", null).show();
    }

    private boolean conCandado(Boceto.Restr r) {
        if (r != null && r.candado) { aviso("🔒 Esa cota tiene candado. Tóquela y quite el candado primero"); return true; }
        return false;
    }

    private void pedirTexto(double x, double y) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        EditText t = campoTexto("", "Ej. COCINA");
        l.addView(t);
        l.addView(etiqueta("Alto de la letra (mm)"));
        EditText al = campoTexto("150", "");
        al.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        l.addView(al);
        new AlertDialog.Builder(this).setTitle("A Texto").setView(l)
                .setPositiveButton("Poner", (d, w) -> {
                    String s = Teclado.tx(t).trim();
                    if (s.isEmpty()) return;
                    antes();
                    Boceto.Punto p = boceto.b.punto(x, y);
                    Boceto.Ent e = boceto.b.ent(Boceto.TEXTO);
                    e.a = p.id;
                    e.texto = s;
                    Double h = Formula.numero(Teclado.tx(al));
                    e.r = h == null || h <= 0 ? 150 : h;
                    boceto.invalidate();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** 🗑 Quitar: los amarres y cotas de lo escogido, para quitar el que sobre. */
    private void amarrar2D() {
        Boceto bb = boceto.b;
        Set<Integer> s = new HashSet<>(boceto.sel), pts = new HashSet<>(boceto.selPts);
        List<Boceto.Restr> suyas = new ArrayList<>();
        for (Boceto.Restr r : bb.restr) {
            boolean es = s.contains(r.e1) || s.contains(r.e2) || pts.contains(r.p1) || pts.contains(r.p2);
            if (s.isEmpty() && pts.isEmpty()) es = true;
            if (es) suyas.add(r);
        }
        if (suyas.isEmpty()) {
            aviso(s.isEmpty() && pts.isEmpty() ? "No hay amarres ni cotas" : "Eso que escogió no tiene amarres ni cotas");
            return;
        }
        String[] nom = new String[suyas.size()];
        for (int i = 0; i < nom.length; i++) {
            Boceto.Restr r = suyas.get(i);
            nom[i] = "🗑 " + Boceto.NOMBRES[r.tipo] + (r.esCota() ? " (" + boceto.textoCota(r) + ")" : "");
        }
        new AlertDialog.Builder(this).setTitle(s.isEmpty() && pts.isEmpty() ? "🗑 Quitar (todos los amarres)" : "🗑 Quitar amarre de lo escogido")
                .setItems(nom, (d, w) -> { if (conCandado(suyas.get(w))) return; antes(); bb.restr.remove(suyas.get(w)); recalcular(); })
                .setNegativeButton("Cerrar", null).show();
    }

    private void poner(int tipo, int e1, int e2, int p1, int p2) {
        antes();
        boceto.b.restriccion(tipo, e1, e2, p1, p2, null);
        if (!recalcular()) {
            revertir();
            recalcular();
            aviso("⚠ No se puso: choca con otra medida o amarre (sobraría)");
        }
    }

    private void borrar2D() {
        Boceto bb = boceto.b;
        if (boceto.sel.isEmpty() && boceto.selPts.isEmpty()) {
            // v7.4: ERASE como AutoCAD: toque cada cosa que quiere borrar; termine con ✓ Listo o ESC
            VistaBoceto.Pedido p = pedido("Borrar", t -> {
                Boceto.Ent e = boceto.b.entPorId(t.get(0).ent);
                if (e == null) { aviso("Ahí no hay nada. Toque encima de la línea"); return; }
                antes();
                boceto.b.borrar(e);
                boceto.b.limpiarPuntos();
                recalcular();
                lc.historial("ERASE ✓");
            }, "ERASE · Toque lo que quiere borrar (siga tocando; termine con ✓ Listo o ESC)");
            p.quiereEnt[0] = true;
            p.repetir = true;
            p.linea = false;
            boceto.pedir(p);
            return;
        }
        antes();
        for (Integer id : new ArrayList<>(boceto.sel)) { Boceto.Ent e = bb.entPorId(id); if (e != null) bb.borrar(e); }
        for (Integer p : new ArrayList<>(boceto.selPts)) {
            for (Boceto.Ent e : new ArrayList<>(bb.ents)) if (e.a == p || e.b == p || e.c == p) bb.borrar(e);
            bb.puntos.remove(p);
            bb.limpiarPuntos();
        }
        boceto.limpiarSeleccion();
        recalcular();
    }

    /** El boceto en PDF tamaño carta, todo en negro nítido, con su escala. */
    private void pdf2D() {
        if (boceto.b.vacio()) { aviso("El boceto está vacío"); return; }
        try {
            PdfDocument doc = new PdfDocument();
            PdfDocument.Page pg = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, 1).create());
            hojaCarta(pg.getCanvas());
            doc.finishPage(pg);
            guardarPdf(doc, "ChpWork_Plano_");
        } catch (Exception ex) {
            aviso("No se pudo hacer el PDF");
        }
    }

    /** El plano en hoja carta (612 × 792 puntos): sirve para el PDF y para el PNG. */
    private void hojaCarta(Canvas c) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setTextSize(13);
        p.setFakeBoldText(true);
        c.drawText("CHEPE CAD · " + nombreProyecto, 40, 45, p);
        p.setFakeBoldText(false);
        p.setTextSize(9.5f);
        boceto.imprimir(c, 36, 60, 540, 640);
        double esc = boceto.escalaImpresa;   // puntos de papel por mm
        long e = Math.max(1, Math.round(1 / (esc / 72.0 * 25.4)));
        c.drawText("Medidas en milímetros · Escala aprox. 1:" + e + " · " + new SimpleDateFormat("dd/MM/yyyy", new Locale("es", "CO")).format(new Date()), 40, 735, p);
        // las medidas con nombre de la tablita, abajo
        StringBuilder sb = new StringBuilder();
        for (Medidas.Fila f : medidas.filas) {
            Double v = medidas.valorDe(f.nombre);
            if (sb.length() > 0) sb.append("   ");
            sb.append(f.nombre).append(" = ").append(v == null ? "⚠" : Formula.n(v));
        }
        if (sb.length() > 0) c.drawText(sb.length() > 110 ? sb.substring(0, 110) + "…" : sb.toString(), 40, 752, p);
        Paint marco = new Paint();
        marco.setStyle(Paint.Style.STROKE);
        marco.setColor(Color.BLACK);
        marco.setStrokeWidth(1);
        c.drawRect(30, 55, 582, 720, marco);
    }

    /** v6.5: el plano como imagen PNG (hoja carta a 150 ppp); con WhatsApp se manda de una. */
    private void png2D(boolean whatsapp) {
        if (boceto.b.vacio()) { aviso("El boceto está vacío"); return; }
        try {
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(1275, 1650, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.drawColor(Color.WHITE);
            c.scale(1275f / 612f, 1650f / 792f);
            hojaCarta(c);
            ContentValues cv = new ContentValues();
            String nom = "ChpWork_" + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + "_"
                    + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date()) + ".png";
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); }
            bm.recycle();
            if (!whatsapp) { aviso("✔ PNG guardado en Descargas/MiBarra/ChpWork"); return; }
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent w = new Intent(i).setPackage("com.whatsapp");
            try { startActivity(w); } catch (Exception e) { try { startActivity(Intent.createChooser(i, "Enviar el plano")); } catch (Exception ignored) {} }
        } catch (Exception ex) {
            aviso("No se pudo hacer la imagen");
        }
    }

    void guardarPdf(PdfDocument doc, String prefijo) throws Exception {
        ContentValues cv = new ContentValues();
        String nom = prefijo + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + "_"
                + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date()) + ".pdf";
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
        cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
        Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
        try (OutputStream o = getContentResolver().openOutputStream(u)) { doc.writeTo(o); }
        doc.close();
        aviso("✔ PDF guardado en Descargas/MiBarra/ChpWork");
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(i); } catch (Exception ignored) {}
    }

    // =====================================================================
    //                              MEDIDAS (mini Excel)
    // =====================================================================

    private View armarMedidas() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        TextView ay = new TextView(this);
        ay.setText("Cada medida tiene nombre y fórmula. Las cotas del 2D y las piezas del 3D pueden usar estos nombres: "
                + "cambia un número y se rehace todo. Funciones: redondear( ), arriba( ), abajo( ), min( ; ), max( ; ), si(cond; sí; no).");
        ay.setTextColor(0xFFB0BEC5);
        ay.setTextSize(13);
        ay.setPadding(dp(56), dp(4), dp(6), dp(6));
        l.addView(ay);
        ScrollView sv = new ScrollView(this);
        listaMedidas = new LinearLayout(this);
        listaMedidas.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listaMedidas);
        l.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout acc = fila(
                boton("➕ Agregar medida", 0xFF00897B, () -> editarFila(null)),
                boton("💬 WhatsApp", 0xFF25A244, () -> compartirTexto(textoMedidas())),
                boton("↶ Atrás", 0xFF5E35B1, this::deshacer));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, dp(46));
        ap.topMargin = dp(4);
        l.addView(acc, ap);
        return l;
    }

    private void pintarMedidas() {
        listaMedidas.removeAllViews();
        if (medidas.filas.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("Todavía no hay medidas. Toque ➕ Agregar medida, o en el 2D ponga una cota y escríbale un nombre.\n\n"
                    + "Ejemplo:\n  ancho = 4000\n  tubo = 40\n  travesano = ancho - 2*tubo\n  tubos_6m = arriba(total / 6000)");
            t.setTextColor(0xFFCFD8DC);
            t.setTextSize(15);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            listaMedidas.addView(t);
        }
        int n = 1;
        for (Medidas.Fila f : medidas.filas) {
            Double v = medidas.valorDe(f.nombre);
            String err = medidas.errorDe(f.nombre);
            boolean soloNumero = Formula.numero(f.formula) != null;
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(8), dp(6), dp(8), dp(6));
            GradientDrawable g = new GradientDrawable();
            g.setColor(err != null ? 0xFF4A1C1C : 0xFF1E2A3A);
            g.setCornerRadius(dp(8));
            r.setBackground(g);
            TextView num = new TextView(this);
            num.setText(String.valueOf(n++));
            num.setTextColor(0xFF78909C);
            num.setTextSize(12);
            r.addView(num, new LinearLayout.LayoutParams(dp(22), -2));
            TextView t = new TextView(this);
            t.setText(f.nombre + (soloNumero ? "" : "\n= " + f.formula));
            t.setTextColor(Color.WHITE);
            t.setTextSize(15);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView val = new TextView(this);
            val.setText(err != null ? "⚠ " + err : Formula.n(v == null ? 0 : v));
            val.setTextColor(err != null ? 0xFFFF8A80 : 0xFFFFD54A);
            val.setTextSize(err != null ? 12 : 17);
            val.setTypeface(Typeface.DEFAULT_BOLD);
            val.setGravity(Gravity.END);
            r.addView(val, new LinearLayout.LayoutParams(err != null ? dp(150) : -2, -2));
            r.setOnClickListener(x -> editarFila(f));
            r.setOnLongClickListener(x -> {
                new AlertDialog.Builder(this).setMessage("¿Borrar la medida «" + f.nombre + "»? Lo que la use quedará con error.")
                        .setPositiveButton("Borrar", (d, w) -> { antes(); medidas.filas.remove(f); recalcular(); })
                        .setNegativeButton("Cancelar", null).show();
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(4);
            listaMedidas.addView(r, lp);
        }
        // los valores que pone la app
        TextView sub = new TextView(this);
        StringBuilder s = new StringBuilder("Valores de la app (solo leer):\n");
        for (Map.Entry<String, Double> e : medidas.fijos.entrySet()) s.append(e.getKey()).append(" = ").append(Formula.n(e.getValue())).append("   ");
        sub.setText(s.toString().trim());
        sub.setTextColor(0xFF90A4AE);
        sub.setTextSize(13);
        sub.setPadding(dp(8), dp(12), dp(8), dp(8));
        listaMedidas.addView(sub);
    }

    private void editarFila(Medidas.Fila f) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Nombre (sin espacios, ej. ancho)"));
        EditText nom = campoTexto(f == null ? "" : f.nombre, "ancho");
        l.addView(nom);
        l.addView(etiqueta("Valor o fórmula (ej. 4000  ·  ancho - 2*tubo)"));
        EditText fo = campoTexto(f == null ? "" : f.formula, "4000");
        l.addView(fo);
        new AlertDialog.Builder(this).setTitle(f == null ? "➕ Medida nueva" : "✏ " + f.nombre).setView(l)
                .setPositiveButton("Guardar", (d, w) -> {
                    String n = Medidas.nombreValido(Teclado.tx(nom));
                    String v = Teclado.tx(fo).trim();
                    if (n == null) { aviso("El nombre debe empezar con letra, sin espacios ni signos (y no puede ser T1, total…)"); return; }
                    if (v.isEmpty()) { aviso("Escriba el valor o la fórmula"); return; }
                    Medidas.Fila otra = medidas.buscar(n);
                    if (otra != null && otra != f) { aviso("Ya hay una medida «" + n + "»"); return; }
                    antes();
                    String viejo = f == null ? null : f.nombre;
                    Medidas.Fila x = f == null ? new Medidas.Fila() : f;
                    x.nombre = n;
                    x.formula = v;
                    if (f == null) medidas.filas.add(x);
                    // si cambió el nombre, se cambia también donde se usaba
                    if (viejo != null && !Formula.plano(viejo).equals(Formula.plano(n))) renombrar(viejo, n);
                    if (!recalcular()) {
                        revertir();
                        recalcular();
                        aviso("⚠ Con ese valor el dibujo no cuadra: no se cambió");
                    }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Cambia un nombre dentro de todas las fórmulas. */
    private void renombrar(String viejo, String nuevo) {
        String re = "(?i)(?<![\\p{L}\\p{N}_])" + java.util.regex.Pattern.quote(viejo) + "(?![\\p{L}\\p{N}_])";
        for (Medidas.Fila f : medidas.filas) f.formula = f.formula.replaceAll(re, nuevo);
        for (Boceto.Restr r : boceto.b.restr) r.formula = r.formula.replaceAll(re, nuevo);
        for (Pieza p : piezas) for (Map.Entry<String, String> e : p.f.entrySet()) e.setValue(e.getValue().replaceAll(re, nuevo));
    }

    private String textoMedidas() {
        StringBuilder s = new StringBuilder("CHEPE CAD · MEDIDAS · ").append(nombreProyecto).append("\n\n");
        for (Medidas.Fila f : medidas.filas) {
            Double v = medidas.valorDe(f.nombre);
            s.append(f.nombre).append(" = ");
            if (Formula.numero(f.formula) == null) s.append(f.formula).append(" = ");
            s.append(v == null ? "⚠ error" : Formula.n(v)).append(" mm\n");
        }
        return s.toString();
    }

    // =====================================================================
    //                              3D
    // =====================================================================

    private boolean movioPieza, avisoFija;

    private View armar3D() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        vista = new Vista3D(this);
        vista.alFallar = () -> {   // v7.9.1: el 3D no se cierra; se anota y se avisa
            if (Vista3D.ultimoError == null) return;
            anotarError(Vista3D.ultimoError);
            Vista3D.ultimoError = null;
            aviso("⚠ El 3D tuvo un error en esta vista (anotado en errores.txt). Pruebe otra vista o ⛶; su trabajo sigue ahí");
        };
        vista.piezas = piezas;
        vista.refs = refs;
        vista.version = VERSION;
        vista.alCara = this::menuCara;
        vista.alCotaM = this::editarCotaM;   // v8.6
        vista.alDoble = this::menuDoble;
        vista.alEscoger = id -> {
            escogida = id; pintarLista();
            Pieza pz = porId(id);   // v6.6: el nombre sale un momento (en el 3D ya no hay letreros)
            if (pz != null) { if (toastNombre != null) toastNombre.cancel(); toastNombre = Toast.makeText(this, pz.nombre(), Toast.LENGTH_SHORT); toastNombre.show(); }
            refrescarT();   // v8.6: el panel de MOVE/COPY/ARRAY muestra la pieza escogida
        };
        vista.alMover = new Vista3D.AlMover() {
            @Override public void mover(int id, float dx, float dy, float dz) {
                Pieza p = porId(id);
                if (p == null) return;
                if (p.fija) { if (!avisoFija) { aviso("📌 " + p.nombre() + " está fija. Suéltela en 🔗 Amarrar → 📌 Fijar"); avisoFija = true; } return; }
                if (!p.lazos.isEmpty()) { if (!avisoFija) { aviso("🔗 " + p.nombre() + " está amarrada y no se mueve. El amarre se quita en Operaciones (🗑)"); avisoFija = true; } return; }   // v8.6
                if (!movioPieza) { antes(); movioPieza = true; }
                // v7.1: los perfiles unidos se mueven juntos
                for (Pieza q : unidos(p)) {
                    if (q != p && q.fija) continue;
                    q.cx += dx; q.cy += dy; q.cz += dz;
                    q.f.remove("cx"); q.f.remove("cy"); q.f.remove("cz");
                }
                vista.invalidate();
            }
            @Override public void soltar() { movioPieza = false; avisoFija = false; pintarLista(); }
        };
        raiz.addView(vista, new LinearLayout.LayoutParams(-1, 0, 1.15f));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = dp(4);
        raiz.addView(armarPanel3D(), pp);

        // v7.4: cinta de vistas en inglés, como AutoCAD (el nombre de la vista queda en la esquina)
        LinearLayout vistas = new LinearLayout(this);
        String[] nomV = {"Front", "Back", "Top", "Bottom", "Left", "Right"};
        float[][] angV = {{0, 0}, {180, 0}, {0, 89}, {0, -89}, {90, 0}, {-90, 0}};
        for (int i = 0; i < nomV.length; i++) {
            final int k = i;
            vistas.addView(boton(nomV[i], 0xFF37474F, () -> { vista.vista(angV[k][0], angV[k][1]); vista.nomVista = nomV[k]; vista.invalidate(); }), peso());
        }
        TextView b3d = boton("SW Iso", 0xFF37474F, null);
        String[] isos = {"SW Iso", "SE Iso", "NE Iso", "NW Iso"};
        b3d.setOnClickListener(x -> {
            try {   // v8.0: si algo falla aquí, se anota y la app sigue abierta
                vista.vista(-35 + 90 * esquina3D, 25);
                vista.nomVista = isos[esquina3D];
                vista.invalidate();
            } catch (Throwable t) {
                anotarError(android.util.Log.getStackTraceString(t));
                aviso("⚠ La vista " + isos[esquina3D] + " tuvo un error (anotado en errores.txt); su trabajo sigue ahí");
            }
            esquina3D = (esquina3D + 1) % 4;
            b3d.setText(isos[esquina3D]);
        });
        vistas.addView(b3d, peso());
        vistas.addView(boton("⛶", 0xFF37474F, () -> vista.encuadrar()), peso());
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, dp(36));
        vp.topMargin = dp(4);
        raiz.addView(vistas, vp);

        // Versión 2: qué hace un dedo (versión 6: «mover pieza» solo en el montaje)
        filaModos = new LinearLayout(this);
        String[][] md = {{"✋ PAN", "" + Vista3D.CORRER}, {"✥ MOVE", "" + Vista3D.MOVER}};
        for (String[] m : md) {
            final int k = Integer.parseInt(m[1]);
            TextView t = boton(m[0], 0xFF37474F, () -> modo3D(k));
            t.setTag(k);
            botonesModo3D.add(t);
            filaModos.addView(t, peso());
        }
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(36));
        mp.topMargin = dp(4);
        raiz.addView(filaModos, mp);

        // versión 6: los botones cambian según lo que se está haciendo (pieza, lámina, casa o montaje)
        cajaAcciones = new LinearLayout(this);
        cajaAcciones.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(cajaAcciones, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        sv.addView(lista);
        // v7.7: el árbol no le quita espacio al 3D: una barra que se abre a pantalla completa
        tiraArbol = boton("▲ Operaciones", 0xFF1565C0, null);
        tiraArbol.setTextSize(14);
        tiraArbol.setOnClickListener(v -> { pintarLista(); abrirOpsPantalla(svLista, esMontaje() ? "Árbol del montaje" : "Operaciones de la pieza"); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        lp.topMargin = dp(4);
        raiz.addView(tiraArbol, lp);
        svLista = sv;
        modo3D(Vista3D.CORRER);
        return raiz;
    }

    private void modo3D(int m) {
        if (vista.modo == m && m != Vista3D.CORRER) m = Vista3D.CORRER;   // versión 4.2: tocar otra vez lo apaga
        vista.modo = m;
        for (TextView t : botonesModo3D) colorear(t, ((Integer) t.getTag()) == m ? 0xFFFF8F00 : 0xFF37474F);
        if (m == Vista3D.MOVER) aviso("Arrastre la pieza con el dedo (se mueve de 5 en 5 mm)");
    }

    private String resumen(Pieza p) {
        StringBuilder s = new StringBuilder();
        s.append(p.fija ? "📌 " : "").append(p.unido.isEmpty() ? "" : "🔗" + p.unido + " · ").append(p.noImprimir ? "🖨✕ " : "").append(p.nombre()).append(" · ").append(p.referencia()).append("\n")
                .append(Pieza.n(p.largo)).append(" mm");
        if (p.f.containsKey("largo")) s.append(" (= ").append(p.f.get("largo")).append(")");
        if (!CASA.equals(modo)) { double kg = p.pesoKg(); if (kg > 0.0005) s.append(" · ⚖ ≈ ").append(Pieza.kg(kg)); }   // v7.5
        s.append(" · ").append(p.marco != null && p.tipo != Pieza.PLACA ? "⟳ girada" : Pieza.DIRS[p.dir].substring(0, 1));
        if (Math.abs(p.incl) > 0.01f) s.append(" inclinado ").append(Pieza.n(p.incl)).append("°");
        Pieza pp = porId(p.padre);
        if (pp != null) {
            s.append(" · unido a ").append(pp.nombre()).append(p.punto == 0 ? " (inicio" : p.punto == 1 ? " (final" : " (a " + Pieza.n(p.aMm) + " mm");
            s.append(p.cara > 0 ? ", " + Pieza.CARAS_UNION[p.cara].toLowerCase() : "").append(")");
            String cor = p.textoUnion();
            int k = cor.indexOf(" · corrido");
            if (k >= 0) s.append(cor.substring(k));
            if (Math.abs(p.sep) > 0.01f) s.append(" · separ. ").append(Pieza.n(p.sep)).append(" mm");
        }
        if (!p.huecos.isEmpty()) s.append(" · ").append(p.huecos.size()).append(p.huecos.size() == 1 ? " hueco" : " huecos");
        return s.toString();
    }

    private ScrollView svLista;
    private TextView tiraArbol;
    private Toast toastNombre;

    /** v6.6: la lista de abajo crece con lo que tiene, hasta un tercio de la pantalla. */
    private void ajustarLista() {
        // v7.7: la barra dice cuántas operaciones hay (la lista se ve a pantalla completa)
        if (tiraArbol == null || lista == null) return;
        int filas = 0;
        for (int i = 0; i < lista.getChildCount(); i++) if (lista.getChildAt(i) instanceof LinearLayout) filas++;
        tiraArbol.setText("▲ " + (esMontaje() ? "Árbol del montaje" : "Operaciones") + " (" + filas + ")");
    }

    // ---------------- v7.7: operaciones a pantalla completa ----------------

    private android.app.Dialog dlgOps;

    /** Abre la lista (del boceto o de la pieza) en toda la pantalla. Al tocar un renglón se cierra sola. */
    private void abrirOpsPantalla(ScrollView sv, String titulo) {
        if (sv == null) return;
        cerrarOps();
        if (sv.getParent() != null) ((android.view.ViewGroup) sv.getParent()).removeView(sv);
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(0xFF101820);
        c.setPadding(dp(6), dp(6), dp(6), dp(6));
        TextView cab = boton("▼ " + titulo + " · cerrar", 0xFF1565C0, d::dismiss);
        cab.setTextSize(15);
        c.addView(cab, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView ay = new TextView(this);
        ay.setText("Toque la operación que quiere arreglar");
        ay.setTextColor(0xFFB0BEC5);
        ay.setTextSize(13);
        ay.setPadding(dp(6), dp(6), dp(6), dp(4));
        c.addView(ay);
        c.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(c);
        d.setOnDismissListener(x -> { c.removeView(sv); if (dlgOps == d) dlgOps = null; });
        dlgOps = d;
        d.show();
    }

    private void cerrarOps() {
        if (dlgOps == null) return;
        android.app.Dialog d = dlgOps;
        dlgOps = null;
        try { d.dismiss(); } catch (Exception ignored) { }
    }

    private void pintarLista() {
        lista.post(this::ajustarLista);
        if (lista == null) return;
        lista.removeAllViews();
        if (!refs.isEmpty()) {
            tituloArbol("📏 Origen y referencias (no se imprimen; sirven para amarrar)");
            for (Ref r : new ArrayList<>(refs)) filaArbol(r.texto(), 0xFF2A2340, false, r.visible,
                    () -> aviso(r.nombre + (r.tipo == Ref.PLANO ? ": se puede usar para un boceto o para amarrar" : r.tipo == Ref.EJE ? ": aparece al amarrar por ejes" : "")),
                    () -> { r.visible = !r.visible; recalcular(); },
                    () -> editarRef(r),
                    () -> { antes(); refs.remove(r); recalcular(); });
        }
        // v7: en la pieza, el árbol es como el de Inventor (cada operación con su boceto debajo)
        if (!esMontaje() && !piezas.isEmpty()) { arbolInventor(); return; }
        boolean hayBoceto = false;
        if (!esMontaje()) for (Hoja h : hojas) if (!h.b.vacio() || hojas.size() > 1) hayBoceto = true;
        if (hayBoceto) {
            tituloArbol(esMontaje() ? "🌳 Árbol del montaje · ✏ Bocetos" : "🌳 Árbol de la pieza · ✏ Bocetos");
            for (Hoja h : hojas) filaArbol("✏ " + h.nombre + " · " + h.plano + usadoEn(h), 0xFF1A2F4A, false, h.visible,
                    () -> { vista.hojaResaltada = vista.hojaResaltada == h.id ? -1 : h.id; vista.invalidate(); },
                    () -> { h.visible = !h.visible; vista.invalidate(); pintarLista(); },
                    () -> abrirHoja(h), () -> borrarHoja(h));
            if (!piezas.isEmpty()) tituloArbol("🧩 Piezas");
        }
        if (!piezas.isEmpty()) {
            for (Pieza p : piezas) filaArbol((p.lamina ? "📐 " : p.tipo == Pieza.PLACA ? "⬆ " : "") + resumen(p), p.tipo == Pieza.PLACA ? 0xFF123044 : p.tipo == 3 ? 0xFF4E3B1A : p.tipo == 4 ? 0xFF37474F : 0xFF1E3A34,
                    p.id == escogida, !p.oculta,
                    () -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); pintarLista(); },
                    () -> { p.oculta = !p.oculta; if (p.oculta && escogida == p.id) escogida = -1; vista.escogida = escogida; vista.invalidate(); pintarLista(); },
                    () -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); if (esMontaje() && p.lib != null && !p.lib.isEmpty()) abrirPiezaDeMontaje(); else editar(p); },
                    () -> eliminar(p));
            // v6.9: cada perforación o corte es una operación con ✏ (como SolidWorks)
            if (!esMontaje()) for (Pieza p : piezas) {
                if (p.huecos.isEmpty() && p.cortes.isEmpty()) continue;
                tituloArbol("⬤ Operaciones de " + p.nombre() + " (✏ para cambiar)");
                int k = 1;
                for (Pieza.Hueco hu : new ArrayList<>(p.huecos)) {
                    Hoja hh = porHoja(hu.hoja);
                    String t = "⬤ Hueco " + k++ + " · " + (hu.tipo == 4 ? "" : hu.texto() + " · ") + (hu.pasante ? "pasante" : hu.hondo > 0 ? "hondo " + Pieza.n(hu.hondo) : "solo esa cara") + (hh != null ? " (de " + hh.nombre + ")" : "");
                    filaArbol(t, 0xFF2B2B3A, false, true, () -> editarOperacion(p, hu, null), () -> aviso("Para no verlo, apague su boceto"), () -> editarOperacion(p, hu, null),
                            () -> new AlertDialog.Builder(this).setMessage("¿Borrar esta perforación de " + p.nombre() + "?").setPositiveButton("🗑 Borrar", (d, w) -> { antes(); p.huecos.remove(hu); recalcular(); }).setNegativeButton("Dejarla", null).show());
                }
                for (Pieza.Corte co : new ArrayList<>(p.cortes)) {
                    Hoja hh = porHoja(co.hoja);
                    String t = "✂ Corte " + k++ + " · " + (co.pasante ? "pasante" : "hondo " + Pieza.n(co.hondo)) + (hh != null ? " (de " + hh.nombre + ")" : "");
                    filaArbol(t, 0xFF3A2B2B, false, true, () -> editarOperacion(p, null, co), () -> aviso("Para no verlo, apague su boceto"), () -> editarOperacion(p, null, co),
                            () -> new AlertDialog.Builder(this).setMessage("¿Borrar este corte de " + p.nombre() + "?").setPositiveButton("🗑 Borrar", (d, w) -> { antes(); p.cortes.remove(co); recalcular(); }).setNegativeButton("Dejarlo", null).show());
                }
            }
            if (!esMontaje()) for (Pieza p : piezas) {
                if (!p.lamina || p.dobleces.isEmpty()) continue;
                tituloArbol("↪ Dobleces de " + p.nombre() + " (toque para cambiar)");
                for (int i = 0; i < p.dobleces.size(); i++) {
                    final Pieza.Doblez db = p.dobleces.get(i);
                    final int k = i;
                    filaDoblez(p, db, k);
                }
            }
            if (esMontaje()) for (Pieza p : piezas) {
                List<String> am = new ArrayList<>(p.amarres);
                if (p.padre >= 0 && !hayPegada(p)) am.add(0, "🔗 pegada a " + (porId(p.padre) == null ? "otra pieza" : porId(p.padre).nombre()));
                if (p.fija) am.add(0, "📌 fija");
                if (am.isEmpty()) continue;
                tituloArbol("🔗 Amarres de " + p.nombre());
                for (String t : am) filaAmarre(p, t);
            }
            return;
        }
        if (hayBoceto) return;
        if (piezas.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("Toque ✏ Boceto para dibujar una figura y luego ⬆ Extruir, o ➕ Tubo para poner un tubo.\n\nCada pieza arranca en el punto 0 o pegada a otra pieza (al inicio, al final o a una medida), "
                    + "y puede quedar separada los milímetros que usted diga.\n\nUn dedo corre la vista (o gira con 🔄, o arrastra la pieza con ✥), dos dedos acercan. "
                    + "En el largo puede escribir una fórmula de la tablita, por ejemplo: ancho - 2*tubo.");
            t.setTextColor(0xFFCFD8DC);
            t.setTextSize(15);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            lista.addView(t);
            return;
        }
        for (Pieza p : piezas) {
            TextView t = new TextView(this);
            t.setText(resumen(p));
            t.setTextColor(p.id == escogida ? Color.BLACK : Color.WHITE);
            t.setTextSize(14);
            t.setPadding(dp(10), dp(7), dp(8), dp(7));
            GradientDrawable g = new GradientDrawable();
            g.setColor(p.id == escogida ? 0xFFFFB300 : p.tipo == 3 ? 0xFF4E3B1A : p.tipo == 4 ? 0xFF37474F : 0xFF1E3A34);
            g.setCornerRadius(dp(8));
            t.setBackground(g);
            t.setOnClickListener(v -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); pintarLista(); });
            t.setOnLongClickListener(v -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); pintarLista(); opcionesPieza(p); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(4);
            lista.addView(t, lp);
        }
    }

    /** v6.9: ✏ de una perforación o corte: pasante u hondo, o ir a su boceto (ubicación y medida). */
    private void editarOperacion(Pieza p, Pieza.Hueco hu, Pieza.Corte co) {
        Hoja hh = porHoja(hu != null ? hu.hoja : co.hoja);
        List<String> op = new ArrayList<>();
        List<Runnable> ac = new ArrayList<>();
        if (hh != null) { op.add("✏ Ir a su boceto (ubicación, diámetro y medidas)"); ac.add(() -> abrirHoja(hh)); }
        if (hh != null) {
            // v7: lo que se hizo por error como perforación se cambia a saliente (con el mismo boceto)
            op.add("🔁 Cambiar a saliente (que salga en vez de perforar)"); ac.add(() -> {
                cambioHoja = hh.id;
                cambioPendiente = () -> { if (hu != null) p.huecos.remove(hu); else p.cortes.remove(co); };
                pedirElevacion = true;
                extruirDe(hh, false);
            });
        }
        op.add("⇣ Que sea pasante (atraviesa todo)"); ac.add(() -> {
            antes();
            if (hu != null) { hu.pasante = true; hu.hondo = 0; } else { co.pasante = true; co.hondo = 0; }
            recalcular();
        });
        op.add("📏 Que tenga hondo (mm)"); ac.add(() -> Teclado.pedir(this, "Hondo del corte (mm)", hu != null ? hu.hondo : co.hondo, v -> {
            if (v <= 0) return;
            antes();
            if (hu != null) { hu.pasante = false; hu.hondo = (float) v; } else { co.pasante = false; co.hondo = (float) v; }
            recalcular();
        }));
        new AlertDialog.Builder(this).setTitle("✏ " + (hu != null ? "Perforación" : "Corte") + " de " + p.nombre())
                .setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
    }

    private void opcionesPieza(Pieza p) {
        new AlertDialog.Builder(this).setTitle(p.nombre())
                .setItems(new String[]{"✏ Editar", "⧉ Copiar (queda al lado, para amarrarla)", "⟳ Rotar", "🔗 Amarrar a otra pieza", "🗑 Eliminar"}, (d, w) -> {
                    if (w == 0) editar(p);
                    else if (w == 1) copiarEscogida();
                    else if (w == 2) rotar();
                    else if (w == 3) amarrar3D();
                    else eliminar(p);
                }).show();
    }

    private void copiarEscogida() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero una pieza"); return; }
        antes();
        Pieza c = p.copia(nuevoId());
        if (c == null) return;
        if (c.lib != null && !c.lib.isEmpty()) c.titulo = c.lib + ":" + (instancias(c.lib) + 1);
        else if (c.titulo != null && !c.titulo.isEmpty()) c.titulo = c.titulo + " copia";
        c.fija = false;
        c.amarres.clear();
        c.lazos.clear();   // v8.6: la copia llega suelta
        // v7.9: la copia queda AL LADO (mismo sitio que la original, corrida a un lado con una luz de 100 mm), suelta para amarrarla
        c.padre = p.padre; c.punto = p.punto; c.sep = p.sep; c.cara = p.cara; c.aMm = p.aMm;
        float lado = Math.max(Math.max(p.a, p.b), 50) + 100;
        if (p.tipo == Pieza.PLACA) lado = Math.max(lado, Math.min(p.a, p.b) + 100);
        c.cx = p.cx + lado; c.cy = p.cy; c.cz = p.cz;
        c.f.remove("sep"); c.f.remove("cx"); c.f.remove("cy"); c.f.remove("cz"); c.f.remove("aMm");
        if (c.tipo == Pieza.PLACA && c.hoja >= 0) {   // v7.4: la copia lleva su propio boceto (cambiarle el ancho no cambia el original)
            for (Hoja hs : new ArrayList<>(hojas)) if (hs.id == c.hoja) {
                try {
                    Hoja nh = Hoja.deJson(hs.json());
                    nh.id = nuevoIdHoja();
                    nh.nombre = hs.nombre + " copia";
                    hojas.add(nh);
                    c.hoja = nh.id;
                } catch (Exception ex) { }
                break;
            }
        }
        piezas.add(c);
        escogida = c.id;
        vista.encuadrar();
        recalcular();
        aviso("⧉ Copia " + c.nombre() + " al lado de " + p.nombre() + ": amárrela donde la necesite");
    }

    /** Las piezas que cuelgan de esta (para no amarrar en círculo y para rotar todo junto). */
    private Set<Integer> descendientes(int id) {
        Set<Integer> r = new HashSet<>();
        boolean cambio = true;
        r.add(id);
        while (cambio) {
            cambio = false;
            for (Pieza p : piezas) if (!r.contains(p.id) && r.contains(p.padre)) { r.add(p.id); cambio = true; }
        }
        return r;
    }

    /** Al eliminar o soltar, lo que estaba unido se queda en su puesto. */
    private void soltarEnSuPuesto(Pieza h) {
        Map<Integer, Pieza> m = mapa();
        float[] ini = h.inicio(m, 0), dir = h.direccion();
        h.padre = -1;
        h.cara = 0;
        h.cx = ini[0] - dir[0] * h.sep;
        h.cy = ini[1] - dir[1] * h.sep;
        h.cz = ini[2] - dir[2] * h.sep;
        h.f.remove("cx"); h.f.remove("cy"); h.f.remove("cz");
    }

    private void eliminar(Pieza p) {
        new AlertDialog.Builder(this).setMessage("¿Eliminar " + p.nombre() + "?")
                .setPositiveButton("Eliminar", (d, w) -> {
                    antes();
                    for (Pieza h : piezas) if (h.padre == p.id) soltarEnSuPuesto(h);
                    piezas.remove(p);
                    escogida = -1;
                    recalcular();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** ⟳ Rotar 90°: la pieza y todo lo que tiene pegado giran juntos. */
    private void rotar() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero una pieza"); return; }
        new AlertDialog.Builder(this).setTitle("⟳ Rotar " + p.nombre() + " (y lo que tiene pegado)")
                .setItems(new String[]{"↻ 90° en el piso (alrededor de Z)", "↻ 90° parándola (alrededor de X)", "↻ 90° de lado (alrededor de Y)",
                        "↕ Cambiar la inclinación…", "🔁 Girar la sección 90° (ángulo o platina)",
                        "∡ Girar a cualquier ángulo (X, Y o Z)…", "🚪 Girar sobre un eje o una arista…"}, (d, w) -> {
                    if (p.fija) { aviso("📌 " + p.nombre() + " está fija. Suéltela en 🔗 Amarrar → 📌 Fijar"); return; }
                    if (w == 3) {
                        if (p.marco != null && p.tipo != Pieza.PLACA) aviso("Esta pieza está girada libre: use ∡ Girar a cualquier ángulo");
                        else inclinacion(p);
                        return;
                    }
                    if (w == 5) { anguloLibre(p); return; }
                    if (w == 6) { empezarEjes(13); return; }
                    antes();
                    if (w == 4) {
                        if (p.marco != null) girarPieza(p, p.inicio(mapaPiezas(), 0), p.direccion(), 90, false);
                        else p.giro = (p.giro + 1) & 3;
                        recalcular();
                        return;
                    }
                    // versión 5: si alguna está girada libre (o es placa), se gira con cuentas exactas
                    boolean libre = false;
                    for (Integer id : descendientes(p.id)) { Pieza x = porId(id); if (x != null && x.marco != null) libre = true; }
                    if (libre) {
                        float[][] ax = {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}};
                        girarPieza(p, p.inicio(mapaPiezas(), 0), ax[w], 90, false);
                        vista.encuadrar();
                        recalcular();
                        return;
                    }
                    for (Integer id : descendientes(p.id)) {
                        Pieza x = porId(id);
                        if (x == null) continue;
                        x.dir = Pieza.girarDir(x.dir, w);
                        if (x != p) {
                            float[] v = Pieza.girarVec(new float[]{x.cx, x.cy, x.cz}, w);
                            x.cx = v[0]; x.cy = v[1]; x.cz = v[2];
                        }
                    }
                    vista.encuadrar();
                    recalcular();
                }).setNegativeButton("Cerrar", null).show();
    }

    private void inclinacion(Pieza p) {
        EditText e = campoTexto(Pieza.n(p.incl), "grados");
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        new AlertDialog.Builder(this).setTitle("Inclinación de " + p.nombre() + " (0 = derecho)").setView(e)
                .setPositiveButton("Listo", (d, w) -> {
                    Double v = Formula.numero(Teclado.tx(e));
                    if (v == null) return;
                    antes();
                    p.incl = v.floatValue();
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** 🔗 Amarrar la pieza escogida a otra (o soltarla dejándola en su puesto). */

    // ---------------- Versión 4.2: lista de operaciones del boceto 2D y tabla de propiedades ----------------

    private LinearLayout listaOps;
    private ScrollView svOps;
    private TextView tiraOps;
    private boolean opsAbiertas = true;

    private View armarOps() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        tiraOps = boton("▲ Operaciones del boceto", 0xFF1565C0, null);
        tiraOps.setTextSize(14);
        tiraOps.setOnClickListener(v -> { pintarOps(); abrirOpsPantalla(svOps, "Operaciones del boceto"); });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(44));
        tp.topMargin = dp(4);
        c.addView(tiraOps, tp);
        return c;
    }

    private String nombreEnt(Map<Integer, String> nom, int id) {
        String n = nom.get(id);
        return n == null ? "?" : n;
    }

    /** Nombres cortos: L1, L2… líneas · C1… círculos · A1… arcos · X1… textos. */
    private Map<Integer, String> nombres2D() {
        Map<Integer, String> m = new HashMap<>();
        int l = 0, c = 0, a = 0, x = 0;
        for (Boceto.Ent e : boceto.b.ents) {
            String n = e.tipo == Boceto.LINEA ? "L" + (++l) : e.tipo == Boceto.CIRCULO ? "C" + (++c) : e.tipo == Boceto.ARCO ? "A" + (++a) : "X" + (++x);
            m.put(e.id, n);
        }
        return m;
    }

    private void filaOp(String txt, int fondo, boolean escogida, View.OnClickListener al) { filaOp(txt, fondo, escogida, al, null); }

    /** v6.6: cada renglón con ✏ Arreglar y 🗑 Borrar. */
    private void filaOp(String txt, int fondo, boolean escogida, View.OnClickListener al, Runnable borrar) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(escogida ? Color.BLACK : Color.WHITE);
        t.setTextSize(14);
        t.setPadding(dp(10), dp(6), dp(8), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(escogida ? 0xFFFFB300 : fondo);
        g.setCornerRadius(dp(7));
        t.setBackground(g);
        t.setOnClickListener(v -> { cerrarOps(); al.onClick(v); });   // v7.7: toca y se cierra la lista
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (borrar != null) {
            TextView ar = boton("✏", 0xFF1565C0, () -> { cerrarOps(); al.onClick(t); });
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(44), dp(36));
            ap.leftMargin = dp(3);
            f.addView(ar, ap);
            TextView bo = boton("🗑", 0xFFC62828, () -> new AlertDialog.Builder(dlgOps != null ? dlgOps.getContext() : this).setTitle("🗑 ¿Borrar esta operación?")
                    .setMessage(txt).setPositiveButton("🗑 Borrar", (d, w) -> borrar.run()).setNegativeButton("Dejarla", null).show());
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(44), dp(36));
            bp.leftMargin = dp(3);
            f.addView(bo, bp);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(3);
        listaOps.addView(f, p);
    }

    private void pintarOps() {
        if (tiraOps == null) return;
        Boceto bb = boceto.b;
        int total = bb.ents.size() + bb.restr.size() + placasDe(hoja).size() + bb.patrones.size();
        tiraOps.setText("▲ Operaciones del boceto (" + total + ")");
        listaOps.removeAllViews();
        if (total == 0) { filaOp("Todavía no hay nada dibujado", 0xFF263238, false, v -> { }); return; }
        Map<Integer, String> nom = nombres2D();
        // v6.7: en el desarrollo no se listan las líneas del boceto original (confundían): es solo un plano de corte
        boolean desa = esDesarrollo(hoja);
        if (desa) filaOp("📄 Plano de corte de la lámina. Para cambiar dobleces o medidas, vuelva a la lámina (🟩 Pieza)", 0xFF263238, false, v -> volverPieza());
        for (Boceto.Ent e : bb.ents) {
            if (desa) break;
            Boceto.Punto a = bb.puntos.get(e.a);
            if (a == null) continue;
            String txt;
            if (e.tipo == Boceto.LINEA) {
                Boceto.Punto q = bb.puntos.get(e.b);
                if (q == null) continue;
                double ang = Math.toDegrees(Math.atan2(q.y - a.y, q.x - a.x));
                txt = nom.get(e.id) + " · Línea · " + Formula.n(Math.round(bb.largo(e) * 10) / 10.0) + " mm · " + Formula.n(Math.round(ang * 10) / 10.0) + "°";
                for (Boceto.Restr r : bb.restr) {
                    if (r.e1 != e.id) continue;
                    if (r.tipo == Boceto.HORIZ) txt += " · ═";
                    if (r.tipo == Boceto.VERT) txt += " · ║";
                }
            } else if (e.tipo == Boceto.CIRCULO) txt = nom.get(e.id) + " · Círculo · Ø " + Formula.n(Math.round(e.r * 20) / 10.0) + " · centro " + Formula.n(Math.round(a.x)) + ", " + Formula.n(Math.round(a.y));
            else if (e.tipo == Boceto.ARCO) txt = nom.get(e.id) + " · Arco · R " + Formula.n(Math.round(e.r * 10) / 10.0) + " · centro " + Formula.n(Math.round(a.x)) + ", " + Formula.n(Math.round(a.y));
            else txt = nom.get(e.id) + " · Texto · «" + e.texto + "»";
            final Boceto.Ent ent = e;
            boolean mala = boceto.sueltas != null && (boceto.sueltas.contains(e.a) || boceto.sueltas.contains(e.b));
            if (mala) txt += " · ⚠ abierta";
            if (e.punteada) { filaOp("┄ Borde de la cara (fijo, para acotar desde él) · " + Formula.n(Math.round(bb.largo(e) * 10) / 10.0) + " mm", 0xFF263238, false, v -> { }); continue; }
            filaOp(txt, mala ? 0xFF8E2424 : 0xFF1E3A34, boceto.sel.contains(e.id), v -> {
                boceto.sel.clear(); boceto.selPts.clear(); boceto.sel.add(ent.id); boceto.invalidate(); pintarOps();
                tablaEnt(ent);
            }, () -> { antes(); bb.borrar(ent); bb.limpiarPuntos(); boceto.limpiarSeleccion(); recalcular(); });
        }
        for (Boceto.Restr r : bb.restr) {
            final Boceto.Restr rr = r;
            String quien = (r.e1 >= 0 ? nombreEnt(nom, r.e1) : "") + (r.e2 >= 0 ? " y " + nombreEnt(nom, r.e2) : "")
                    + (r.p1 >= 0 ? (r.e1 >= 0 ? ", " : "") + "punto" : "");
            Runnable quitar = () -> { if (conCandado(rr)) return; antes(); bb.restr.remove(rr); recalcular(); };
            if (desa) { if (r.esCota()) filaOp("📏 " + boceto.textoCota(r) + " mm", 0xFF1A2F4A, false, v -> { }); continue; }
            if (r.esCota())
                filaOp("📏 Cota · " + Boceto.NOMBRES[r.tipo] + " = " + boceto.textoCota(r) + " (" + quien + ")", 0xFF1A2F4A, false, v -> editarCota(rr), quitar);
            else
                filaOp("🔗 Amarre · " + Boceto.NOMBRES[r.tipo] + " (" + quien + ")", 0xFF2A2F36, false, v ->
                        new AlertDialog.Builder(this).setTitle("🔗 " + Boceto.NOMBRES[rr.tipo])
                                .setMessage("¿Quitar este amarre?")
                                .setPositiveButton("🗑 Quitar", (d, w) -> quitar.run())
                                .setNegativeButton("Dejarlo", null).show(), quitar);
        }
        if (!desa) for (Boceto.Patron pt : new ArrayList<>(bb.patrones)) {   // v7.8
            final Boceto.Patron q = pt;
            filaOp(pt.texto() + " · " + (pt.copias.size()) + (pt.copias.size() == 1 ? " copia" : " copias") + " amarradas", 0xFF3B2A55, false, v -> editarPatron(q),
                    () -> { antes(); bb.patrones.remove(q); recalcular(); aviso("Las copias quedan sueltas (ya no siguen al original)"); });
        }
        for (Pieza p : placasDe(hoja))
            filaOp("⬆ Extrusión · " + p.nombre() + " · " + Pieza.n(p.largo) + " mm" + (p.agujeros.isEmpty() ? "" : " · " + p.agujeros.size() + " huecos"), 0xFF123044, false, v -> editarPlaca(p));
    }

    /** La tabla de propiedades de una línea, círculo, arco o texto del boceto. */
    private void tablaEnt(Boceto.Ent e) {
        Boceto bb = boceto.b;
        Boceto.Punto a = bb.puntos.get(e.a);
        if (a == null) return;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        String nombre = nombres2D().get(e.id);
        Boceto.Restr cota = null;
        for (Boceto.Restr r : bb.restr)
            if (r.e1 == e.id && (r.tipo == Boceto.C_LARGO || r.tipo == Boceto.C_DIAM || r.tipo == Boceto.C_RADIO)) cota = r;
        final Boceto.Restr cotaF = cota;
        if (e.tipo == Boceto.LINEA) {
            Boceto.Punto q = bb.puntos.get(e.b);
            EditText x1 = celda(l, "Inicio X", Formula.n(r2(a.x))), y1 = celda(l, "Inicio Y", Formula.n(r2(a.y)));
            EditText x2 = celda(l, "Final X", Formula.n(r2(q.x))), y2 = celda(l, "Final Y", Formula.n(r2(q.y)));
            String lg = cota != null ? cota.formula : Formula.n(r2(bb.largo(e)));
            EditText lar = celda(l, cota != null ? "Largo (cota)" : "Largo", lg);
            double ang0 = Math.toDegrees(Math.atan2(q.y - a.y, q.x - a.x));
            EditText ang = celda(l, "Ángulo (grados)", Formula.n(r2(ang0)));
            tablaDialogo("📋 " + nombre + " · Línea", l, e, () -> {
                Double vx1 = valorDe(Teclado.tx(x1)), vy1 = valorDe(Teclado.tx(y1)), vx2 = valorDe(Teclado.tx(x2)), vy2 = valorDe(Teclado.tx(y2));
                Double va = valorDe(Teclado.tx(ang));
                if (vx1 == null || vy1 == null || vx2 == null || vy2 == null || va == null) { aviso("Revise los números"); return false; }
                a.x = vx1; a.y = vy1; q.x = vx2; q.y = vy2;
                String tl = Teclado.tx(lar).trim();
                Double vl = valorDe(tl);
                if (Math.abs(va - ang0) > 0.01 || (vl != null && Math.abs(vl - Math.hypot(q.x - a.x, q.y - a.y)) > 0.01)) {
                    double L = vl != null ? vl : Math.hypot(q.x - a.x, q.y - a.y), an = Math.toRadians(va);
                    q.x = a.x + L * Math.cos(an); q.y = a.y + L * Math.sin(an);
                    if (Math.abs(va - ang0) > 0.01) bb.restr.removeIf(r -> (r.tipo == Boceto.HORIZ || r.tipo == Boceto.VERT) && r.e1 == e.id);
                }
                if (!tl.equals(lg) && vl != null) {
                    if (cotaF != null) cotaF.formula = tl;
                    else bb.restriccion(Boceto.C_LARGO, e.id, -1, -1, -1, tl);
                }
                return true;
            });
        } else if (e.tipo == Boceto.CIRCULO || e.tipo == Boceto.ARCO) {
            boolean circ = e.tipo == Boceto.CIRCULO;
            EditText cx = celda(l, "Centro X", Formula.n(r2(a.x))), cy = celda(l, "Centro Y", Formula.n(r2(a.y)));
            String md = cota != null ? cota.formula : Formula.n(r2(circ ? e.r * 2 : e.r));
            EditText med = celda(l, circ ? "Diámetro" : "Radio", md);
            tablaDialogo("📋 " + nombre + (circ ? " · Círculo" : " · Arco"), l, e, () -> {
                Double vx = valorDe(Teclado.tx(cx)), vy = valorDe(Teclado.tx(cy));
                String tm = Teclado.tx(med).trim();
                Double vm = valorDe(tm);
                if (vx == null || vy == null || vm == null || vm <= 0) { aviso("Revise los números"); return false; }
                double dx = vx - a.x, dy = vy - a.y;
                a.x = vx; a.y = vy;
                if (!circ) for (int k : new int[]{e.b, e.c}) { Boceto.Punto p = bb.puntos.get(k); if (p != null) { p.x += dx; p.y += dy; } }
                if (!tm.equals(md)) {
                    if (cotaF != null) cotaF.formula = tm;
                    else if (circ) bb.restriccion(Boceto.C_DIAM, e.id, -1, -1, -1, tm);
                    else bb.restriccion(Boceto.C_RADIO, e.id, -1, -1, -1, tm);
                }
                return true;
            });
        } else {
            EditText tx = celda(l, "Texto", e.texto);
            tx.setInputType(InputType.TYPE_CLASS_TEXT);
            EditText alto = celda(l, "Alto de letra (mm)", Formula.n(r2(e.r)));
            EditText px = celda(l, "X", Formula.n(r2(a.x))), py = celda(l, "Y", Formula.n(r2(a.y)));
            tablaDialogo("📋 " + nombre + " · Texto", l, e, () -> {
                Double va = valorDe(Teclado.tx(alto)), vx = valorDe(Teclado.tx(px)), vy = valorDe(Teclado.tx(py));
                if (va == null || vx == null || vy == null) { aviso("Revise los números"); return false; }
                e.texto = Teclado.tx(tx);
                e.r = va; a.x = vx; a.y = vy;
                return true;
            });
        }
    }

    private static double r2(double v) { return Math.round(v * 100) / 100.0; }

    /** Una fila de la tabla: el nombre a la izquierda y la casilla a la derecha (se corrige con el cursor). */
    private EditText celda(LinearLayout l, String etiqueta, String valor) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(etiqueta);
        t.setTextSize(14);
        t.setTextColor(Color.WHITE);
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        EditText e = campoCasilla();
        e.setText("");   // v6.6: vacía; lo que había queda guardado y sale en el teclado
        e.setTag(valor);
        f.addView(e, new LinearLayout.LayoutParams(0, dp(42), 1.2f));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(4);
        l.addView(f, p);
        return e;
    }

    private interface Guardar { boolean hacer(); }

    private void tablaDialogo(String titulo, LinearLayout l, Boceto.Ent e, Guardar g) {
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        new AlertDialog.Builder(this).setTitle(titulo).setView(sv)
                .setPositiveButton("✓ Guardar", (d, w) -> {
                    antes();
                    if (!g.hacer()) { atras.remove(atras.size() - 1); return; }
                    if (!recalcular()) { revertir(); recalcular(); aviso("⚠ No se pudo: choca con otra medida o amarre"); }
                })
                .setNeutralButton("🗑 Borrar", (d, w) -> { antes(); boceto.b.borrar(e); boceto.limpiarSeleccion(); recalcular(); })
                .setNegativeButton("Cancelar", null).show();
    }

    // =====================================================================
    //          VERSIÓN 4: amarrar tocando caras, perforar, cortar, extruir
    // =====================================================================

    private LinearLayout barra3D;
    private TextView panelTitulo;
    private LinearLayout panelCaja;

    private View armarPanel3D() {
        barra3D = new LinearLayout(this);
        barra3D.setOrientation(LinearLayout.VERTICAL);
        barra3D.setPadding(dp(6), dp(4), dp(6), dp(4));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF263238);
        g.setCornerRadius(dp(8));
        barra3D.setBackground(g);
        panelTitulo = new TextView(this);
        panelTitulo.setTextColor(Color.WHITE);
        panelTitulo.setTextSize(14);
        panelTitulo.setTypeface(Typeface.DEFAULT_BOLD);
        barra3D.addView(panelTitulo);
        panelCaja = new LinearLayout(this);
        panelCaja.setOrientation(LinearLayout.VERTICAL);
        barra3D.addView(panelCaja);
        barra3D.setVisibility(View.GONE);
        return barra3D;
    }

    private void panel(String titulo) {
        panelTitulo.setText(titulo);
        panelCaja.removeAllViews();
        barra3D.setVisibility(View.VISIBLE);
        if (cajaAcciones != null) cajaAcciones.setVisibility(View.GONE);   // v6.2: no tantos botones prendidos
    }

    private void cerrarPanel() {
        barra3D.setVisibility(View.GONE);
        if (cajaAcciones != null) cajaAcciones.setVisibility(View.VISIBLE);
        vista.pideCara = null;
        vista.aceptaPlanos = false;
        vista.marcas = null;
        vista.lineasEje = null;
        vista.ejeResaltado = -1;
        if (toquePanel) { vista.pideToque = null; vista.bordesNaranja = null; }
        toquePanel = false;
        vista.resA = vista.resB = -1;
        vista.resPtoA = vista.resPtoB = null;
        vista.invalidate();
    }

    private LinearLayout filaPanel() {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(42));
        p.topMargin = dp(4);
        panelCaja.addView(f, p);
        return f;
    }

    private EditText campoPanel(LinearLayout fila, String etiqueta, String valor) {
        TextView t = new TextView(this);
        t.setText(etiqueta);
        t.setTextColor(Color.WHITE);
        t.setTextSize(13);
        t.setPadding(dp(4), 0, dp(4), 0);
        fila.addView(t, new LinearLayout.LayoutParams(-2, -1));
        t.setGravity(Gravity.CENTER_VERTICAL);
        EditText e = campoCasilla();
        e.setText("");   // v6.6: vacía
        e.setTag(valor);
        fila.addView(e, new LinearLayout.LayoutParams(0, -1, 1f));
        return e;
    }

    private static float punto3(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private static float[] menos(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }

    private static float r5(float v) { return Math.round(v / 5f) * 5f; }

    private static float r1(float v) { return Math.round(v * 10f) / 10f; }

    private Map<Integer, Pieza> mapaPiezas() {
        Map<Integer, Pieza> m = new HashMap<>();
        for (Pieza p : piezas) m.put(p.id, p);
        return m;
    }

    /** La dirección (0..5) que más se parece al vector. */
    private static int dirMasCercana(float[] v) {
        float[][] base = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {-1, 0, 0}, {0, -1, 0}, {0, 0, -1}};
        int m = 0;
        float mejor = -9;
        for (int i = 0; i < 6; i++) { float k = punto3(base[i], v); if (k > mejor) { mejor = k; m = i; } }
        return m;
    }

    /** ¿b está pegada (directa o indirectamente) a a? */
    private boolean dependeDe(Pieza b, Pieza a) {
        Pieza x = b;
        for (int i = 0; i < 80 && x != null; i++) {
            if (x.id == a.id) return true;
            x = x.padre >= 0 ? porId(x.padre) : null;
        }
        return false;
    }

    // ---------------- 🔗 Amarrar tocando caras ----------------

    private int amA = -1, amTipoA, amClase, amPaso;
    private float[] amNrmA, amPuntoA, amN1, amQ1;
    private float[][] amPtsA;

    /** Versión 4.5: primero se escoge qué amarre (como en Inventor). */
    /** Versión 5: los 10 amarres del montaje (distintos a los del boceto). */
    /** v8.5: el cuadro de amarres como Inventor, con la figurita de cada uno. */
    private boolean enAmarre;   // v8.6: el cuadro de amarres queda abierto hasta tocar Cancelar

    /** v8.6: al terminar un amarre se vuelve al cuadro (no se cierra solo). */
    private void seguirAmarrando() {
        if (enAmarre) vista.post(this::amarrar3D);
    }

    private void amarrar3D() {
        enAmarre = true;
        mostrar(1);
        panel("🔗 CONSTRAIN · toque el amarre · cualquiera de las dos piezas puede ir primero · Cancelar = cerrar");
        LinearLayout f1 = filaPanel();
        f1.addView(ficha(IconoAmarre.MATE_ENFRENTADAS, "Mate", "cara con cara", () -> empezarAmarre(0)), peso());
        f1.addView(ficha(IconoAmarre.ANGULO, "Angle", "ángulo", () -> empezarAmarre(7)), peso());
        f1.addView(ficha(IconoAmarre.INSERTAR, "Insert", "meter en hueco", () -> empezarEjes(6)), peso());
        f1.addView(ficha(IconoAmarre.EJES, "Axis", "eje con eje", () -> empezarEjes(5)), peso());
        LinearLayout f2 = filaPanel();
        f2.addView(ficha(IconoAmarre.SIMETRIA, "Symmetry", "en la mitad", () -> empezarAmarre(3)), peso());
        f2.addView(ficha(IconoAmarre.PARALELO, "Parallel", "paralelo", () -> empezarAmarre(9)), peso());
        f2.addView(ficha(IconoAmarre.PERPENDICULAR, "Perpend.", "a 90°", () -> empezarAmarre(10)), peso());
        f2.addView(ficha(IconoAmarre.BISAGRA, "Hinge", "bisagra", () -> empezarEjes(8)), peso());
        LinearLayout f3 = filaPanel();
        f3.addView(ficha(IconoAmarre.PUNTO, "Point", "punto con punto", () -> empezarAmarre(11)), peso());
        f3.addView(ficha(IconoAmarre.FILO, "Edge", "filo de doblez", () -> empezarAmarre(4)), peso());
        f3.addView(ficha(IconoAmarre.FIJAR, "Ground", "fijar / soltar", this::fijar), peso());
        f3.addView(ficha(IconoAmarre.PARALELO, "Dimension", "cota filo a filo", () -> empezarAmarre(12)), peso());
        f3.addView(boton("Cancelar", 0xFF455A64, () -> { enAmarre = false; cerrarPanel(); }), peso());
    }

    /** Una ficha del cuadro de amarres: la figurita, el nombre (Inventor) y en español. */
    private View ficha(int icono, String nombre, String esp, Runnable al) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0xFFECEFF1);
        g.setCornerRadius(dp(8));
        v.setBackground(g);
        v.setPadding(dp(2), dp(4), dp(2), dp(4));
        v.addView(new IconoAmarre(this, icono), new LinearLayout.LayoutParams(-1, dp(46)));
        TextView t = new TextView(this);
        t.setText(nombre);
        t.setTextColor(0xFF000000);
        t.setTextSize(13);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        v.addView(t);
        TextView e = new TextView(this);
        e.setText(esp);
        e.setTextColor(0xFF263238);
        e.setTextSize(11);
        e.setGravity(Gravity.CENTER);
        v.addView(e);
        v.setOnClickListener(x -> al.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        v.setLayoutParams(lp);
        return v;
    }

    /** v8.5 · Mate como Inventor: enfrentadas o alineadas, con distancia, ⇄ y vista previa antes de aceptar. */
    private void dialogoMate(Pieza a, Pieza b, float[] nA, float[] qA, float[] nB, float[] qB, boolean pideAlineadas) {
        if (a.fija) { aviso("📌 " + a.nombre() + " está fija y no se mueve. Suéltela con Ground"); return; }
        final float dot = punto3(nA, nB);
        // v8.6: el amarre queda guardado en los ejes de cada pieza (antes de la vista previa)
        final float[] lqA = aLocal(a, qA), lnA = dirLocal(a, nA), lqB = aLocal(b, qB), lnB = dirLocal(b, nB);
        final int[] sol = {pideAlineadas ? 1 : dot > 0.5f ? 1 : 0};
        final float[] signo = {1}, puesto = {0, 0, 0};
        antes();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Solución"));
        LinearLayout fs = new LinearLayout(this);
        View[] fichas = new View[2];
        TextView aviso = new TextView(this);
        aviso.setTextColor(0xFFFFB74D);
        aviso.setTextSize(13);
        EditText dist = campoTexto("0", "");
        Runnable[] aplicar = new Runnable[1];
        Runnable marcar = () -> {
            for (int i = 0; i < 2; i++) fichas[i].setAlpha(i == sol[0] ? 1f : 0.35f);
            boolean ok = sol[0] == 0 ? dot < -0.95f : dot > 0.95f;
            aviso.setText(ok ? "" : sol[0] == 0 ? "⚠ Esas caras miran para el mismo lado: así quedan Alineadas. Para Enfrentadas toque la cara del otro lado o gire la pieza (ROTATE)"
                    : "⚠ Esas caras se miran de frente: así quedan Enfrentadas. Para Alineadas toque la cara que mira para el mismo lado");
        };
        fichas[0] = ficha(IconoAmarre.MATE_ENFRENTADAS, "Mate", "enfrentadas", () -> { sol[0] = 0; marcar.run(); aplicar[0].run(); });
        fichas[1] = ficha(IconoAmarre.MATE_ALINEADAS, "Flush", "alineadas (al ras)", () -> { sol[0] = 1; marcar.run(); aplicar[0].run(); });
        fs.addView(fichas[0]);
        fs.addView(fichas[1]);
        l.addView(fs);
        l.addView(aviso);
        l.addView(etiqueta("Distancia (mm) · 0 = pegadas o al ras"));
        LinearLayout fd = new LinearLayout(this);
        fd.addView(dist, new LinearLayout.LayoutParams(0, -2, 1f));
        fd.addView(boton("⇄ Al otro lado", 0xFF1565C0, () -> { signo[0] = -signo[0]; aplicar[0].run(); }), new LinearLayout.LayoutParams(0, dp(44), 1f));
        l.addView(fd);
        aplicar[0] = () -> {   // vista previa: la pieza se mueve mientras cambia los datos
            Double v = valorDe(Teclado.tx(dist));
            float off = (v == null ? 0 : (float) (double) v) * signo[0];
            float k = punto3(menos(qB, qA), nB) + off;
            float[] nuevo = escalar(nB, k);
            a.cx += nuevo[0] - puesto[0]; a.cy += nuevo[1] - puesto[1]; a.cz += nuevo[2] - puesto[2];
            puesto[0] = nuevo[0]; puesto[1] = nuevo[1]; puesto[2] = nuevo[2];
            a.f.remove("cx"); a.f.remove("cy"); a.f.remove("cz");
            recalcular();
        };
        dist.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int i, int j, int k) { }
            public void onTextChanged(CharSequence c, int i, int j, int k) { }
            public void afterTextChanged(android.text.Editable e) { aplicar[0].run(); }
        });
        marcar.run();
        aplicar[0].run();
        new AlertDialog.Builder(this).setTitle("🔗 Mate · " + a.nombre() + " con " + b.nombre()).setView(l)
                .setPositiveButton("✓ Listo", (d, w) -> {
                    Double v = valorDe(Teclado.tx(dist));
                    float off = (v == null ? 0 : (float) (double) v) * signo[0];
                    String que = (sol[0] == 0 ? "Mate enfrentada a " : "Flush (al ras) con ") + b.nombre() + (Math.abs(off) > 0.01f ? " · " + Pieza.n(off) + " mm" : "");
                    escogida = a.id;
                    anotarAmarre(a, que);
                    ponerLazo(a, 0, b.id, lqA, lnA, lqB, lnB, off, que, "");
                    recalcular();
                    respaldo();
                    aviso("✔ " + a.nombre() + ": " + que + " · queda amarrada (se suelta en Operaciones)");
                    seguirAmarrando();
                })
                .setNegativeButton("Cancelar", (d, w) -> { deshacerMate(a, puesto); seguirAmarrando(); })
                .setOnCancelListener(d -> { deshacerMate(a, puesto); seguirAmarrando(); }).show();
    }

    private void deshacerMate(Pieza a, float[] puesto) {
        a.cx -= puesto[0]; a.cy -= puesto[1]; a.cz -= puesto[2];
        puesto[0] = puesto[1] = puesto[2] = 0;
        recalcular();
    }

    /** 📌 Fijar o soltar la pieza escogida. */
    private void fijar() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero la pieza que quiere fijar"); return; }
        antes();
        p.fija = !p.fija;
        cerrarPanel();
        recalcular();
        aviso(p.fija ? "📌 " + p.nombre() + " quedó fija: no se mueve al amarrar ni al arrastrar" : "🔓 " + p.nombre() + " ya se puede mover");
    }

    private static String paso1(int clase) {
        switch (clase) {
            case 0: return "🔗 Mate · paso 1 de 2 (azul): toque la cara de la pieza que va a mover";
            case 1: return "▭ Al nivel · paso 1 de 2: toque la cara de la pieza que va a mover";
            case 3: return "⧉ Centrar · paso 1 de 3: toque la pieza que va a quedar en la mitad";
            case 4: return "📐 Filo · paso 1 de 2: toque el filo (el canto) de la lámina o la cara que va a mover";
            case 7: return "∠ Ángulo · paso 1 de 2: toque la cara de la pieza que va a girar";
            case 9: return "∥ Paralelo · paso 1 de 2: toque la cara de la pieza que va a girar";
            case 10: return "⊥ Perpendicular · paso 1 de 2: toque la cara de la pieza que va a girar";
            case 11: return "• Punto con punto · paso 1 de 2: toque cerca de la esquina (o mitad de arista) de la pieza que va a mover";
            default: return "Toque la cara de la pieza que va a mover";
        }
    }

    private static String paso2(int clase) {
        switch (clase) {
            case 0: return "paso 2 de 2 (gris): toque la cara fija (o un plano ▱) para ";
            case 1: return "paso 2 de 2: toque la cara (o un plano ▱) con la que queda al nivel ";
            case 3: return "paso 2 de 3: toque la primera cara de los lados de ";
            case 4: return "paso 2 de 2: toque la cara o filo donde se pega ";
            case 7: case 9: case 10: return "paso 2 de 2: toque la cara de la otra pieza (o un plano ▱) para ";
            case 11: return "paso 2 de 2: toque cerca de la esquina donde llega ";
            default: return "paso 2 de 2: toque la otra cara · ";
        }
    }

    private Ref refPorId(int id) {
        for (Ref r : refs) if (r.id == id) return r;
        return null;
    }

    private void moverA(Pieza a, float[] t, String que) {
        if (a.fija) { lazoPend = null; aviso("📌 " + a.nombre() + " está fija y no se mueve. Suéltela en 📌 Fijar"); seguirAmarrando(); return; }
        if (Math.abs(t[0]) + Math.abs(t[1]) + Math.abs(t[2]) < 0.01f) {
            if (lazoPend != null) { antes(); lazoPend.texto = "quedó " + que; a.lazos.add(lazoPend); lazoPend = null; anotarAmarre(a, "quedó " + que); recalcular(); }
            aviso("✔ " + a.nombre() + " ya estaba " + que + " · queda amarrada");
            seguirAmarrando();
            return;
        }
        antes();
        a.cx += t[0]; a.cy += t[1]; a.cz += t[2];
        a.f.remove("cx"); a.f.remove("cy"); a.f.remove("cz");
        subirSiBaja(a);   // v8.2: nada baja del plano XY
        escogida = a.id;
        anotarAmarre(a, "quedó " + que);
        if (lazoPend != null) { lazoPend.texto = "quedó " + que; a.lazos.add(lazoPend); lazoPend = null; }
        recalcular();
        aviso("✔ " + a.nombre() + " quedó " + que);
        seguirAmarrando();
    }

    // ---------------- v8.6: amarres que se quedan puestos ----------------

    private Pieza.Lazo lazoPend;   // el amarre que deja moverA (si hay)

    /** {inicio, eje 1, eje 2, eje 3} de la pieza, en el mundo. */
    private float[][] marcoDe(Pieza p) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        return new float[][]{ini, e[0], e[1], e[2]};
    }

    private float[] aLocal(Pieza p, float[] w) {
        float[][] m = marcoDe(p);
        float[] d = menos(w, m[0]);
        return new float[]{punto3(d, m[1]), punto3(d, m[2]), punto3(d, m[3])};
    }

    private float[] dirLocal(Pieza p, float[] v) {
        float[][] m = marcoDe(p);
        return new float[]{punto3(v, m[1]), punto3(v, m[2]), punto3(v, m[3])};
    }

    private static float[] deLocal(float[][] m, float[] l, boolean punto) {
        float[] r = new float[3];
        for (int k = 0; k < 3; k++) r[k] = (punto ? m[0][k] : 0) + m[1][k] * l[0] + m[2][k] * l[1] + m[3][k] * l[2];
        return r;
    }

    /** Pone un amarre fijo. otra ≥ 0: pieza (qB, nB locales de ella); otra ≤ -1000: referencia (qB, nB en el mundo). */
    private Pieza.Lazo ponerLazo(Pieza a, int tipo, int otra, float[] qA, float[] nA, float[] qB, float[] nB, float valor, String texto, String vistaN) {
        Pieza.Lazo z = new Pieza.Lazo();
        z.tipo = tipo; z.otra = otra; z.qA = qA; z.nA = nA; z.qB = qB; z.nB = nB; z.valor = valor; z.texto = texto; z.vista = vistaN == null ? "" : vistaN;
        a.lazos.add(z);
        return z;
    }

    private Pieza.Lazo nuevoLazo(int tipo, int otra, float[] qA, float[] nA, float[] qB, float[] nB, float valor) {
        Pieza.Lazo z = new Pieza.Lazo();
        z.tipo = tipo; z.otra = otra; z.qA = qA; z.nA = nA; z.qB = qB; z.nB = nB; z.valor = valor;
        return z;
    }

    /** ¿Está en una vista recta (Top, Front, Right…)? Las cotas del montaje se hacen y se ven solo ahí. */
    private boolean vistaRecta() {
        String n = vista.nomVista == null ? "" : vista.nomVista;
        return n.equals("Top") || n.equals("Front") || n.equals("Back") || n.equals("Left") || n.equals("Right") || n.equals("Bottom");
    }

    /** v8.6 · Cota de montaje de filo a filo: la luz libre entre dos caras; manda (si la cambia, la pieza se corre). */
    private void cotaM(Pieza a, Pieza b, float[] nA, float[] qA, float[] nB, float[] qB) {
        if (a == null || b == null) return;
        if (Math.abs(punto3(nA, nB)) < 0.95f) { aviso("Esos dos filos no van paralelos; toque filos que se miren"); return; }
        if (a.fija) { aviso("📌 " + a.nombre() + " está fija y no se mueve"); return; }
        vista.pideCara = null;
        cerrarPanel();
        final float cur = Math.abs(punto3(menos(qB, qA), nB));
        final float[] lqA = aLocal(a, qA), lnA = dirLocal(a, nA), lqB = aLocal(b, qB), lnB = dirLocal(b, nB);
        final String vistaN = vista.nomVista;
        EditText t = campoTexto(Pieza.n(cur), "");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Luz libre entre los dos filos (mm) · hoy mide " + Pieza.n(cur)));
        l.addView(t);
        new AlertDialog.Builder(this).setTitle("📏 " + a.nombre() + " ↔ " + b.nombre() + " · vista " + vistaN).setView(l)
                .setPositiveButton("✓ Listo", (d, w) -> {
                    Double v = valorDe(Teclado.tx(t));
                    if (v == null || v < 0) { aviso("Esa medida no sirve"); seguirAmarrando(); return; }
                    antes();
                    String que = "📏 " + Pieza.n((float) (double) v) + " mm a " + b.nombre() + " (" + vistaN + ")";
                    ponerLazo(a, 3, b.id, lqA, lnA, lqB, lnB, (float) (double) v, que, vistaN);
                    anotarAmarre(a, que);
                    escogida = a.id;
                    recalcular();
                    aviso("✔ Cota puesta: " + a.nombre() + " queda a " + Pieza.n((float) (double) v) + " mm de " + b.nombre() + ". Se ve solo en la vista " + vistaN + "; tóquela para cambiarla");
                    seguirAmarrando();
                }).setNegativeButton("Cancelar", (d, w) -> seguirAmarrando()).show();
    }

    /** Lleva cada pieza amarrada a su sitio (varias pasadas por si hay cadenas: A amarrada a B y B a C). */
    private void resolverLazos() {
        if (!esMontaje()) { vista.cotasM = null; return; }
        Map<Integer, Pieza> m = mapaPiezas();
        for (int pasada = 0; pasada < 6; pasada++) {
            boolean movio = false;
            for (Pieza a : piezas) {
                if (a.fija || a.lazos.isEmpty()) continue;
                for (Pieza.Lazo z : new ArrayList<>(a.lazos)) {
                    float[][] fa = marcoDe(a);
                    float[] qA = deLocal(fa, z.qA, true), nA = deLocal(fa, z.nA, false), qB, nB;
                    if (z.otra >= 0) {
                        Pieza b = m.get(z.otra);
                        if (b == null) { a.lazos.remove(z); continue; }   // la otra pieza se borró
                        float[][] fb = marcoDe(b);
                        qB = deLocal(fb, z.qB, true); nB = deLocal(fb, z.nB, false);
                    } else { qB = z.qB; nB = z.nB; }
                    float[] d;
                    if (z.tipo == 0) d = escalar(nB, punto3(menos(qB, qA), nB) + z.valor);
                    else if (z.tipo == 3) {
                        float cur = punto3(menos(qB, qA), nB);
                        float sg = cur >= -0.001f ? 1 : -1;
                        d = escalar(nB, cur - sg * z.valor);
                    } else if (z.tipo == 1) {
                        float[] w = menos(qB, qA);
                        d = menos(w, escalar(nB, punto3(w, nB)));
                    } else d = menos(qB, qA);
                    if (!Float.isFinite(d[0]) || !Float.isFinite(d[1]) || !Float.isFinite(d[2])) continue;
                    if (Math.abs(d[0]) + Math.abs(d[1]) + Math.abs(d[2]) < 0.01f) continue;
                    a.cx += d[0]; a.cy += d[1]; a.cz += d[2];
                    a.f.remove("cx"); a.f.remove("cy"); a.f.remove("cz");
                    movio = true;
                }
            }
            if (!movio) break;
        }
        // las cotas de montaje que se ven (cada una solo en su vista)
        List<Object[]> cs = new ArrayList<>();
        for (Pieza a : piezas) for (Pieza.Lazo z : a.lazos) {
            if (z.tipo != 3) continue;
            float[][] fa = marcoDe(a);
            float[] qA = deLocal(fa, z.qA, true), nB;
            Pieza b = z.otra >= 0 ? m.get(z.otra) : null;
            if (b == null) continue;
            float[][] fb = marcoDe(b);
            float[] qB = deLocal(fb, z.qB, true);
            nB = deLocal(fb, z.nB, false);
            float cur = punto3(menos(qB, qA), nB);
            float[] fin = Geo.add(qA, escalar(nB, cur));
            cs.add(new Object[]{qA, fin, Pieza.n(z.valor), z.vista, z, a});
        }
        vista.cotasM = cs;
    }

    /** Tocar una cota del montaje: cambiar la medida (la pieza se corre sola). */
    private void editarCotaM(Object[] c) {
        Pieza.Lazo z = (Pieza.Lazo) c[4];
        Pieza a = (Pieza) c[5];
        EditText t = campoTexto(Pieza.n(z.valor), "");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Luz libre entre las dos caras (mm)"));
        l.addView(t);
        new AlertDialog.Builder(this).setTitle("📏 Cota de " + a.nombre()).setView(l)
                .setPositiveButton("✓ Listo", (d, w) -> {
                    Double v = valorDe(Teclado.tx(t));
                    if (v == null || v < 0) { aviso("Esa medida no sirve"); return; }
                    antes();
                    String viejo = z.texto;
                    z.valor = (float) (double) v;
                    z.texto = z.texto.replaceFirst("📏 [0-9.,-]+ mm", "📏 " + Pieza.n(z.valor) + " mm");
                    int i = a.amarres.indexOf(viejo);
                    if (i >= 0) a.amarres.set(i, z.texto);
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Versión 6: cada amarre queda escrito en la pieza (se ve en el árbol con 🗑 para quitarlo). */
    private void anotarAmarre(Pieza a, String t) {
        if (a == null) return;
        a.amarres.remove(t);
        a.amarres.add(t);
        while (a.amarres.size() > 12) a.amarres.remove(0);
    }

    /** Quitar un amarre: la pieza queda suelta en su sitio para poderla cambiar de lugar. */
    private void quitarAmarre(Pieza p, String t) {
        antes();
        p.amarres.remove(t);
        for (Pieza.Lazo z : new ArrayList<>(p.lazos)) if (t.equals(z.texto)) p.lazos.remove(z);   // v8.6
        if (t.startsWith("🔗 pegada a") && p.padre >= 0) soltarEnSuPuesto(p);
        recalcular();
        aviso("🔓 Amarre quitado: " + p.nombre() + " queda suelta en su sitio (✥ Mover pieza para correrla)");
    }

    /** El centro de una pieza (mitad del largo y de la sección). */
    private float[] centroDe(Pieza p) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float cs = 0, cu = 0;
        if (p.tipo == Pieza.PLACA && p.contorno != null && p.contorno.length > 0) {
            for (float[] q : p.contorno) { cs += q[0]; cu += q[1]; }
            cs /= p.contorno.length; cu /= p.contorno.length;
        }
        float L = p.largo / 2;
        return new float[]{ini[0] + e[0][0] * L + e[1][0] * cs + e[2][0] * cu, ini[1] + e[0][1] * L + e[1][1] * cs + e[2][1] * cu, ini[2] + e[0][2] * L + e[1][2] * cs + e[2][2] * cu};
    }

    private static float[] escalar(float[] a, float k) { return new float[]{a[0] * k, a[1] * k, a[2] * k}; }

    private void empezarAmarre(int clase) {
        mostrar(1);
        amA = -1;
        amClase = clase;
        amPaso = 0;
        panel("🔗 " + paso1(clase));
        LinearLayout f = filaPanel();
        // v8.6: los amarres solo se sueltan desde Operaciones (el árbol de abajo)
        f.addView(boton("✋ Mover la vista", 0xFF37474F, () -> aviso("Con dos dedos puede correr y acercar la vista mientras amarra")), peso());
        f.addView(boton("⬅ Otro amarre", 0xFF455A64, this::amarrar3D), peso());
        if (clase == 12 && !vistaRecta()) aviso("📏 Para la cota póngase primero en Top, Front o Right (arriba), y toque cerca del filo");
        vista.resA = vista.resB = -1;
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            if (amA < 0) {
                if (tipo == 9) return;
                if (pieza <= -1000) { aviso("Primero toque la pieza que va a mover (no el plano)"); return; }
                Pieza pa = porId(pieza);
                if (pa == null) return;
                amA = pieza; amTipoA = tipo; amNrmA = nrm; amPuntoA = q;
                amPtsA = vista.caraPts;
                if (amClase == 12) {   // v8.6: cota de montaje: el filo más cercano al dedo, en la vista recta
                    if (!vistaRecta()) { amA = -1; aviso("📏 Póngase en Top, Front o Right para la cota"); return; }
                    float[][] fl = vista.filoCerca(amPtsA);
                    if (fl == null) { amA = -1; aviso("Toque más cerca del filo"); return; }
                    amPuntoA = fl[0]; amNrmA = fl[1];
                    List<float[]> mk = new ArrayList<>();
                    mk.add(amPuntoA);
                    vista.marcas = mk;
                }
                if (amClase == 11) {
                    amPuntoA = Vista3D.imantar(amPtsA, q, true);
                    List<float[]> mk = new ArrayList<>();
                    mk.add(amPuntoA);
                    vista.marcas = mk;
                }
                vista.aceptaPlanos = amClase == 0 || amClase == 1 || amClase == 2 || amClase == 7 || amClase == 9 || amClase == 10;   // v8.4: también eje con eje del origen
                vista.resA = pieza; vista.resNrmA = nrm; vista.resPtoA = vista.caraP0;
                vista.invalidate();
                String para = amClase == 7 ? "medir el ángulo" : amClase == 9 ? "quedar paralela" : amClase == 10 ? "quedar en escuadra" : pa.nombre();
                panelTitulo.setText("🔗 " + paso2(amClase) + para);
                return;
            }
            // versión 5: la segunda vez se puede tocar un plano de referencia
            if (pieza <= -1000) {
                Ref r = refPorId(-1000 - pieza);
                Pieza a = porId(amA);
                if (r == null || a == null) return;
                if (amClase == 0 || amClase == 1) {
                    vista.pideCara = null;
                    final float k = punto3(menos(q, amPuntoA), nrm);
                    final float[] nn = nrm.clone(), qR = q.clone(), qA0 = amPuntoA.clone(), nA0 = amNrmA.clone();
                    cerrarPanel();
                    // v8.2: plano con plano, al ras (0) o a una distancia, como Inventor
                    EditText dist = campoTexto("0", "");
                    LinearLayout ld = new LinearLayout(this);
                    ld.setOrientation(LinearLayout.VERTICAL);
                    ld.setPadding(dp(18), dp(4), dp(18), 0);
                    ld.addView(etiqueta("Distancia desde «" + r.nombre + "» (mm) · 0 = al ras"));
                    ld.addView(dist);
                    new AlertDialog.Builder(this).setTitle("▱ " + a.nombre() + " con " + r.nombre).setView(ld)
                            .setPositiveButton("✓ Listo", (dd, ww) -> {
                                Double v = valorDe(Teclado.tx(dist));
                                float off = v == null ? 0 : (float) (double) v;
                                lazoPend = nuevoLazo(0, -1000 - r.id, aLocal(a, qA0), dirLocal(a, nA0), qR, nn, off);
                                moverA(a, escalar(nn, k + off), (Math.abs(off) > 0.01f ? "a " + Pieza.n(off) + " mm de " : "al ras con ") + r.nombre);
                            }).setNegativeButton("Cancelar", (dd, ww) -> seguirAmarrando()).show();
                    return;
                }
                if (amClase == 7 || amClase == 9 || amClase == 10) { girarHacia(a, nrm, r.nombre); return; }
                if (amClase == 2 && r.tipo == Ref.EJE) {   // v8.4: eje de la pieza con un eje del origen (o de referencia)
                    vista.pideCara = null;
                    float[] cA = centroDe(a);
                    float[] w = Geo.sub(cA, r.o);
                    float[] sobre = Geo.add(r.o, Geo.mul(r.v, Geo.dot(w, r.v)));
                    cerrarPanel();
                    lazoPend = nuevoLazo(1, -1000 - r.id, aLocal(a, cA), dirLocal(a, a.direccion()), r.o.clone(), r.v.clone(), 0);
                    moverA(a, Geo.sub(sobre, cA), "en el " + r.nombre);
                    return;
                }
                aviso("Aquí toque una pieza, no un plano");
                return;
            }
            if (pieza == amA && amClase != 3) { aviso("Toque una cara de OTRA pieza"); return; }
            // v8.6: cualquiera de las dos puede ir primero: si la primera está fija (o sostiene a la otra), se mueve la segunda
            {
                Pieza p0 = porId(amA), p1 = porId(pieza);
                if (p0 != null && p1 != null && amClase != 3 && !p1.fija && ((p0.fija) || (dependeDe(p1, p0) && !dependeDe(p0, p1)))) {
                    int a0 = amA, t0 = amTipoA;
                    float[] n0 = amNrmA, q0 = amPuntoA;
                    float[][] pts0 = amPtsA;
                    amA = pieza; amTipoA = tipo; amNrmA = nrm; amPuntoA = q; amPtsA = vista.caraPts;
                    if (amClase == 12) { float[][] fl = vista.filoCerca(amPtsA); if (fl != null) { amPuntoA = fl[0]; amNrmA = fl[1]; } }
                    vista.caraPts = pts0;
                    aviso("Se mueve " + p1.nombre() + " (" + p0.nombre() + (p0.fija ? " está fija)" : " la sostiene)"));
                    if (amClase == 12) { vista.marcas = null; cotaM(porId(amA), p0, amNrmA, amPuntoA, n0, q0); return; }
                    vista.pideCara.tocada(a0, t0, n0, q0);
                    return;
                }
            }
            Pieza a = porId(amA), b = porId(pieza);
            if (a == null || b == null) return;
            if (amClase == 12) {
                float[][] fl = vista.filoCerca(vista.caraPts);
                if (fl == null) { aviso("Toque más cerca del filo"); return; }
                vista.marcas = null;
                cotaM(a, b, amNrmA, amPuntoA, fl[1], fl[0]);
                return;
            }
            if (amClase == 7 || amClase == 9 || amClase == 10 || amClase == 11) {
                if (dependeDe(b, a)) { aviso("No se puede: " + b.nombre() + " está pegada a " + a.nombre() + ". Amarre al revés."); return; }
                if (amClase == 11) {
                    vista.pideCara = null;
                    float[] pb = Vista3D.imantar(vista.caraPts, q, true);
                    cerrarPanel();
                    lazoPend = nuevoLazo(2, b.id, aLocal(a, amPuntoA), new float[]{1, 0, 0}, aLocal(b, pb), new float[]{1, 0, 0}, 0);
                    moverA(a, menos(pb, amPuntoA), "con su punto en el de " + b.nombre());
                    return;
                }
                girarHacia(a, nrm, b.nombre());
                return;
            }
            if ((amClase == 0 || amClase == 1) && amNrmA != null && amPuntoA != null) {   // v8.5: Mate como Inventor
                if (dependeDe(b, a)) { aviso("No se puede: " + b.nombre() + " está pegada a " + a.nombre() + ". Suéltela primero (🔓)"); return; }
                vista.pideCara = null;
                cerrarPanel();
                dialogoMate(a, b, amNrmA.clone(), amPuntoA.clone(), nrm.clone(), q.clone(), amClase == 1);
                return;
            }
            if (amClase == 1) {   // al ras: mismo lado, mismo plano
                if (punto3(amNrmA, nrm) < 0.7f) { aviso("Esas caras no miran para el mismo lado. Para que se toquen use 🟰 Cara con cara"); return; }
                vista.pideCara = null;
                float k = punto3(menos(q, amPuntoA), nrm);
                cerrarPanel();
                moverA(a, escalar(nrm, k), "al ras con " + b.nombre());
                return;
            }
            if (amClase == 2) {   // eje con eje
                float[] dA = a.direccion(), dB = b.direccion();
                if (Math.abs(punto3(dA, dB)) < 0.98f) { aviso("Esas piezas no van paralelas; primero gírela (⟳ Rotar)"); return; }
                vista.pideCara = null;
                float[] cA = centroDe(a), cB = centroDe(b);
                float[] t = menos(cB, cA);
                float k = punto3(t, dA);
                t = menos(t, escalar(dA, k));
                cerrarPanel();
                lazoPend = nuevoLazo(1, b.id, aLocal(a, cA), dirLocal(a, dA), aLocal(b, cB), dirLocal(b, dB), 0);
                moverA(a, t, "en el mismo eje de " + b.nombre());
                return;
            }
            if (amClase == 3) {   // centrar entre dos caras
                if (amPaso == 0) {
                    amN1 = nrm; amQ1 = q; amPaso = 1;
                    vista.resB = pieza; vista.resNrmB = nrm; vista.resPtoB = vista.caraP0;
                    vista.invalidate();
                    panelTitulo.setText("🔗 ⧉ Centrar · paso 3 de 3: toque la cara del otro lado");
                    return;
                }
                if (punto3(amN1, nrm) > -0.7f) { aviso("La segunda cara debe quedar enfrente de la primera"); return; }
                vista.pideCara = null;
                float mid = (punto3(amQ1, amN1) + punto3(q, amN1)) / 2;
                float k = mid - punto3(centroDe(a), amN1);
                cerrarPanel();
                moverA(a, escalar(amN1, k), "centrada entre las dos caras");
                return;
            }
            if (dependeDe(b, a)) { aviso("No se puede: " + b.nombre() + " está pegada a " + a.nombre() + ". Amarre al revés."); return; }
            // v8.0: perfiles de boceto (placas): cara contra cara de verdad, con la separación hacia afuera
            if (a.tipo == Pieza.PLACA && b.tipo == Pieza.PLACA && amNrmA != null && amPuntoA != null) {
                if (punto3(amNrmA, nrm) > -0.95f) { aviso("Esas caras no quedan enfrentadas. Gire la pieza (⟳ ROTATE) o toque la cara del otro lado"); return; }
                vista.pideCara = null;
                cerrarPanel();
                final float[] nB = nrm.clone(), qB = q.clone(), qA = amPuntoA.clone();
                EditText sep = campoTexto("0", "");
                LinearLayout ls = new LinearLayout(this);
                ls.setOrientation(LinearLayout.VERTICAL);
                ls.setPadding(dp(18), dp(4), dp(18), 0);
                ls.addView(etiqueta("Separación entre las dos caras (mm) · 0 = pegadas"));
                ls.addView(sep);
                new AlertDialog.Builder(this).setTitle("🟰 " + a.nombre() + " cara con cara a " + b.nombre()).setView(ls)
                        .setPositiveButton("✓ Listo", (d, w) -> {
                            Double v = valorDe(Teclado.tx(sep));
                            float k = punto3(menos(qB, qA), nB) + (v == null ? 0 : (float) (double) v);
                            moverA(a, escalar(nB, k), "cara con cara a " + b.nombre() + (v != null && v != 0 ? " con " + Pieza.n((float) (double) v) + " mm de luz" : ""));
                        }).setNegativeButton("Cancelar", null).show();
                return;
            }
            antes();
            aplicarAmarre(a, amTipoA, b, tipo, nrm, q);
            vista.pideCara = null;
            vista.resB = pieza; vista.resNrmB = nrm; vista.resPtoB = vista.caraP0;
            escogida = a.id;
            recalcular();
            panelAmarre(a, b);
        };
        vista.invalidate();
    }

    private void aplicarAmarre(Pieza a, int tipoA, Pieza b, int tipoB, float[] nB, float[] pB) {
        Map<Integer, Pieza> m = mapaPiezas();
        float[] dA = a.direccion();
        boolean punta = tipoA == 5 || tipoA == 6 || Math.abs(punto3(dA, nB)) > 0.7f;
        if (punta && a.tipo != Pieza.PLACA) {
            boolean recto = Math.max(Math.abs(nB[0]), Math.max(Math.abs(nB[1]), Math.abs(nB[2]))) > 0.999f;
            if (a.marco == null && recto) { a.dir = dirMasCercana(nB); a.incl = 0; }
            else girarEjes(a, Geo.rotEntre(a.direccion(), nB));   // versión 5: la punta queda exacta contra la cara
        }
        a.padre = b.id;
        a.sep = 0; a.luz = 0; a.en1 = 0; a.en2 = 0;
        a.cx = a.cy = a.cz = 0;
        for (String k : new String[]{"cx", "cy", "cz", "sep", "aMm"}) a.f.remove(k);
        float[] sB = b.inicio(m, 0), dB = b.direccion();
        float[][] eB = Vista3D.ejes(b);
        if (tipoB == 5 || tipoB == 6) {
            a.cara = 5;
            a.punto = tipoB == 5 ? 1 : 0;
            float[] org = a.punto == 1 ? new float[]{sB[0] + dB[0] * b.largo, sB[1] + dB[1] * b.largo, sB[2] + dB[2] * b.largo} : sB;
            float e1 = punto3(menos(pB, org), eB[1]), e2 = punto3(menos(pB, org), eB[2]);
            if (b.tipo == Pieza.PLACA) { a.en1 = r5(e1); a.en2 = r5(e2); }
        } else {
            float ks = punto3(nB, eB[1]), ku = punto3(nB, eB[2]);
            a.cara = Math.abs(ku) >= Math.abs(ks) ? (ku > 0 ? 1 : 2) : (ks > 0 ? 4 : 3);
            float t = punto3(menos(pB, sB), dB);
            float borde = Math.max(30, b.largo * 0.05f);
            if (t < borde) a.punto = 0;
            else if (t > b.largo - borde) a.punto = 1;
            else { a.punto = 2; a.aMm = r5(t); }
            if (b.tipo == Pieza.PLACA) {
                float[] t1 = Pieza.ejeT1(b, a.cara);
                float[] eje = {sB[0] + dB[0] * t, sB[1] + dB[1] * t, sB[2] + dB[2] * t};
                a.en1 = r5(punto3(menos(pB, eje), t1));
            }
        }
    }

    /** La barrita después de amarrar: separación, a lo largo, al ras, alineación, voltear. Los números se aplican al escribirlos. */
    private void panelAmarre(Pieza a, Pieza b) {
        panel("🔗 " + a.nombre() + " pegada a " + b.nombre() + " (" + Pieza.CARAS_UNION[a.cara].toLowerCase() + ")");
        LinearLayout f1 = filaPanel();
        EditText luz = campoPanel(f1, "Separación", Pieza.n(a.luz));
        EditText largo = campoPanel(f1, "A lo largo", Pieza.n(a.punto == 0 ? 0 : a.punto == 1 ? b.largo : a.aMm));
        final boolean[] quieto = {false};
        Runnable leer = () -> {
            if (quieto[0]) return;
            Double v = valorDe(Teclado.tx(luz));
            if (v != null) a.luz = v.floatValue();
            if (a.cara != 5) {
                Double w = valorDe(Teclado.tx(largo));
                if (w != null) { a.punto = 2; a.aMm = w.floatValue(); a.f.remove("aMm"); }
            }
            recalcular();
        };
        android.text.TextWatcher tw = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void afterTextChanged(android.text.Editable e) { leer.run(); }
        };
        luz.addTextChangedListener(tw);
        largo.addTextChangedListener(tw);
        // poner un número sin disparar el aplicar dos veces
        java.util.function.Consumer<Float> ponerLargo = v -> { quieto[0] = true; largo.setText(Pieza.n(v)); quieto[0] = false; };
        LinearLayout f2 = filaPanel();
        f2.addView(boton("⟵ Al inicio", 0xFF455A64, () -> { a.punto = 2; a.aMm = 0; ponerLargo.accept(0f); leer.run(); }), peso());
        f2.addView(boton("Al final ⟶", 0xFF455A64, () -> {
            // que las dos puntas queden parejas al final
            float k = punto3(a.direccion(), b.direccion());
            float v = k > 0.9f ? b.largo - a.largo : k < -0.9f ? b.largo : b.largo;
            a.punto = 2; a.aMm = Math.max(0, v);
            ponerLargo.accept(a.aMm);
            leer.run();
        }), peso());
        f2.addView(boton("Centrada", 0xFF455A64, () -> { alinear(a, b, 0); leer.run(); }), peso());
        f2.addView(boton("⇄ Voltear", 0xFF5E35B1, () -> {
            if (a.tipo != Pieza.PLACA) {
                if (a.marco != null) { for (int i : new int[]{3, 4, 5, 9, 10, 11}) a.marco[i] = -a.marco[i]; }
                else a.dir = (a.dir + 3) % 6;
            }
            leer.run();
        }), peso());
        LinearLayout f3 = filaPanel();
        f3.addView(boton("Borde 1", 0xFF455A64, () -> { alinear(a, b, 1); leer.run(); }), peso());
        f3.addView(boton("Borde 2", 0xFF455A64, () -> { alinear(a, b, 2); leer.run(); }), peso());
        f3.addView(boton("Cancelar", 0xFF455A64, () -> { revertir(); cerrarPanel(); recalcular(); seguirAmarrando(); }), peso());
        f3.addView(boton("✓ Listo", 0xFF2E7D32, () -> {
            leer.run();
            vista.post(this::seguirAmarrando);
            for (String x : new ArrayList<>(a.amarres)) if (x.startsWith("🔗 pegada a")) a.amarres.remove(x);
            anotarAmarre(a, "🔗 pegada a " + b.nombre() + " (" + Pieza.CARAS_UNION[a.cara].toLowerCase() + (Math.abs(a.luz) > 0.01f ? ", separada " + Pieza.n(a.luz) + " mm" : "") + ")");
            cerrarPanel(); recalcular(); aviso("✔ " + a.nombre() + " amarrada a " + b.nombre());
        }), peso());
    }

    private void alinear(Pieza a, Pieza b, int k) {
        float[] t1 = Pieza.ejeT1(b, a.cara);
        if (k == 0) { a.en1 = 0; if (a.cara == 5 && b.tipo != Pieza.PLACA) a.en2 = 0; return; }
        float[] nt = {-t1[0], -t1[1], -t1[2]};
        if (k == 1) a.en1 = -(b.alcance(nt) - a.alcance(nt));
        else a.en1 = b.alcance(t1) - a.alcance(t1);
    }

    // =====================================================================
    //          VERSIÓN 5: GIRAR LIBRE, AMARRES CON ÁNGULO Y POR EJES
    // =====================================================================

    private android.text.TextWatcher alEscribir(Runnable r) {
        return new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void afterTextChanged(android.text.Editable e) { r.run(); }
        };
    }

    /** Un punto o una dirección del mundo, medido en los ejes de la pieza. */
    private float[] aLocal(Pieza p, float[] w, boolean punto) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float[] v = punto ? Geo.sub(w, ini) : w;
        return new float[]{Geo.dot(v, e[0]), Geo.dot(v, e[1]), Geo.dot(v, e[2])};
    }

    /** Lo contrario: de los ejes de la pieza al mundo. */
    private float[] aMundo(Pieza p, float[] l, boolean punto) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float[] r = Geo.add(Geo.add(Geo.mul(e[0], l[0]), Geo.mul(e[1], l[1])), Geo.mul(e[2], l[2]));
        return punto ? Geo.add(ini, r) : r;
    }

    /** Correr la pieza (mm del mundo). */
    private void trasladar(Pieza a, float[] t) {
        a.cx += t[0]; a.cy += t[1]; a.cz += t[2];
        a.f.remove("cx"); a.f.remove("cy"); a.f.remove("cz");
    }

    /** Solo gira los ejes de la pieza (la cadena la pone en su sitio). */
    private void girarEjes(Pieza x, float[][] R) {
        float[] ini = x.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(x);
        float[] d = Geo.limpio(Geo.apl(R, e[0])), s = Geo.limpio(Geo.apl(R, e[1])), u = Geo.limpio(Geo.apl(R, e[2]));
        float[] o = x.alReves ? Geo.addk(ini, d, x.largo) : ini;
        x.marco = new float[]{o[0], o[1], o[2], s[0], s[1], s[2], u[0], u[1], u[2], d[0], d[1], d[2]};
    }

    private void girarPieza(Pieza p, float[] c, float[] k, float grados, boolean soltar) {
        girarPiezaR(p, c, Geo.rot(k, grados), soltar);
    }

    /**
     * Gira la pieza p (y todo lo que tiene pegado) con R alrededor del punto c.
     * soltar = true: la pieza queda suelta en su nuevo sitio (para bisagras y ángulos).
     */
    private void girarPiezaR(Pieza p, float[] c, float[][] R, boolean soltar) {
        Map<Integer, Pieza> m = mapaPiezas();
        Set<Integer> desc = descendientes(p.id);
        Map<Integer, float[]> inis = new HashMap<>();
        Map<Integer, float[][]> ejs = new HashMap<>();
        for (Integer id : desc) {
            Pieza x = porId(id);
            if (x == null) continue;
            inis.put(id, x.inicio(m, 0));
            ejs.put(id, Vista3D.ejes(x));
        }
        for (Integer id : desc) {
            Pieza x = porId(id);
            if (x == null || !inis.containsKey(id)) continue;
            float[] ini = inis.get(id);
            float[][] e = ejs.get(id);
            float[] d = Geo.limpio(Geo.apl(R, e[0])), s = Geo.limpio(Geo.apl(R, e[1])), u = Geo.limpio(Geo.apl(R, e[2]));
            float[] o;
            if (x == p) {
                float[] st = Geo.girarPunto(R, ini, c);
                if (soltar || x.padre < 0) {
                    if (soltar) {
                        x.padre = -1; x.cara = 0; x.punto = 1; x.sep = 0; x.luz = 0; x.en1 = 0; x.en2 = 0;
                        x.cx = 0; x.cy = 0; x.cz = 0;
                        for (String k : new String[]{"cx", "cy", "cz", "sep", "aMm"}) x.f.remove(k);
                    }
                    o = Geo.sub(Geo.sub(st, Geo.mul(d, x.sep)), new float[]{x.cx, x.cy, x.cz});
                } else o = st;
            } else {
                float[] cv = Geo.apl(R, new float[]{x.cx, x.cy, x.cz});
                x.cx = cv[0]; x.cy = cv[1]; x.cz = cv[2];
                x.f.remove("cx"); x.f.remove("cy"); x.f.remove("cz");
                o = Geo.girarPunto(R, ini, c);
            }
            if (x.alReves) o = Geo.addk(o, d, x.largo);
            x.marco = new float[]{o[0], o[1], o[2], s[0], s[1], s[2], u[0], u[1], u[2], d[0], d[1], d[2]};
        }
    }

    // ---------------- ∠ Ángulo, ∥ Paralelo, ⊥ Perpendicular ----------------

    private Pieza angA;
    private float[] angLocN, angLocP, angNB;

    private void girarHacia(Pieza a, float[] nB, String nomB) {
        vista.pideCara = null;
        vista.aceptaPlanos = false;
        angA = a;
        angNB = nB.clone();
        angLocN = aLocal(a, amNrmA, false);
        angLocP = aLocal(a, amPuntoA, true);
        float phi = Geo.angulo(amNrmA, nB);
        antes();
        if (amClase == 9) {
            aplicarAngulo(phi < 90 ? 0 : 180);
            anotarAmarre(a, "∥ paralela a " + nomB);
            cerrarPanel();
            recalcular();
            aviso("✔ " + a.nombre() + " quedó paralela a " + nomB);
            return;
        }
        if (amClase == 10) {
            aplicarAngulo(90);
            anotarAmarre(a, "⊥ en escuadra con " + nomB);
            cerrarPanel();
            recalcular();
            aviso("✔ " + a.nombre() + " quedó en escuadra con " + nomB);
            return;
        }
        panelAngulo(a, nomB, Math.round(phi));
    }

    /** Gira la pieza para que su cara quede a «theta» grados de la otra (0 = paralelas mirando igual, 90 = escuadra, 180 = enfrentadas). */
    private void aplicarAngulo(float theta) {
        Pieza a = angA;
        if (a == null) return;
        float[] nA = Geo.unit(aMundo(a, angLocN, false)), pv = aMundo(a, angLocP, true);
        float phi = Geo.angulo(nA, angNB);
        float[] k = Geo.cross(nA, angNB);
        if (Geo.len(k) < 1e-4f) {
            float[][] e = Vista3D.ejes(a);
            float[] w = Math.abs(Geo.dot(e[0], nA)) < 0.9f ? e[0] : e[1];
            k = Geo.sub(w, Geo.mul(nA, Geo.dot(w, nA)));
        }
        float alfa = phi - theta;
        if (Math.abs(alfa) < 0.01f) return;
        girarPieza(a, pv, Geo.unit(k), alfa, true);
    }

    private void panelAngulo(Pieza a, String nomB, float inicial) {
        panel("∠ " + a.nombre() + " a un ángulo de " + nomB);
        LinearLayout f1 = filaPanel();
        EditText ang = campoPanel(f1, "Ángulo °", Pieza.n(inicial));
        final boolean[] quieto = {false};
        Runnable leer = () -> {
            if (quieto[0]) return;
            Double v = valorDe(Teclado.tx(ang));
            if (v == null) return;
            aplicarAngulo(v.floatValue());
            recalcular();
        };
        ang.addTextChangedListener(alEscribir(leer));
        LinearLayout f2 = filaPanel();
        for (int g : new int[]{0, 45, 90, 135, 180}) {
            f2.addView(boton(g + "°", 0xFF455A64, () -> { quieto[0] = true; ang.setText(String.valueOf(g)); quieto[0] = false; leer.run(); }), peso());
        }
        LinearLayout f3 = filaPanel();
        f3.addView(boton("Cancelar", 0xFF455A64, () -> { revertir(); cerrarPanel(); recalcular(); }), peso());
        f3.addView(boton("✓ Listo", 0xFF2E7D32, () -> { anotarAmarre(a, "∠ a " + ang.getText() + "° de " + nomB); cerrarPanel(); recalcular(); aviso("✔ " + a.nombre() + " quedó a " + ang.getText() + "° de " + nomB); }), peso());
        aviso("0° = paralelas mirando igual · 90° = en escuadra · 180° = enfrentadas");
    }

    // ---------------- ⊙ Eje con eje, 🔩 Meter en hueco, 🚪 Bisagra (por ejes) ----------------

    /** Un eje que se puede escoger: el de un tubo, el de un hueco, una arista o un eje de referencia. */
    private static class EjeC {
        int pieza = -1;
        String nombre = "";
        float[] a, b;
        boolean filo;
    }

    private EjeC ejeC(int pieza, String nombre, float[] a, float[] b) {
        EjeC e = new EjeC();
        e.pieza = pieza; e.nombre = nombre; e.a = a; e.b = b;
        return e;
    }

    /** Todos los ejes: de cada tubo, de cada hueco (en tubos y en placas) y los ejes de referencia. */
    private List<EjeC> ejesCandidatos() {
        List<EjeC> r = new ArrayList<>();
        Map<Integer, Pieza> m = mapaPiezas();
        for (Pieza p : piezas) {
            if (p.oculta) continue;
            float[] ini = p.inicio(m, 0);
            float[][] e = Vista3D.ejes(p);
            float[] d = e[0];
            if (p.tipo != Pieza.PLACA) {
                r.add(ejeC(p.id, p.nombre() + " · eje del " + (p.tipo == 2 ? "tubo redondo" : "perfil"), ini, Geo.addk(ini, d, p.largo)));
                for (int i = 0; i < p.huecos.size(); i++) {
                    Pieza.Hueco h = p.huecos.get(i);
                    if (h.tipo == 4) continue;
                    float[] nrm = h.cara == 1 ? Geo.neg(e[2]) : h.cara == 2 ? e[1] : h.cara == 3 ? Geo.neg(e[1]) : e[2];
                    float[] c0 = Geo.addk(ini, d, h.pos);
                    r.add(ejeC(p.id, "hueco " + (i + 1) + " de " + p.nombre(), Geo.addk(c0, nrm, p.alcance(nrm)), Geo.addk(c0, nrm, -p.alcance(Geo.neg(nrm)))));
                }
            } else {
                List<float[]> cs = new ArrayList<>();
                // v6.2: una pieza redonda (barra o tubo dibujado con círculo) trae su eje
                if (p.contorno != null && p.contorno.length >= 12) {
                    float ss = 0, uu = 0;
                    for (float[] q : p.contorno) { ss += q[0]; uu += q[1]; }
                    ss /= p.contorno.length; uu /= p.contorno.length;
                    double rmin = 1e18, rmax = 0;
                    for (float[] q : p.contorno) { double rr = Math.hypot(q[0] - ss, q[1] - uu); rmin = Math.min(rmin, rr); rmax = Math.max(rmax, rr); }
                    if (rmax > 0 && (rmax - rmin) / rmax < 0.03) {
                        float[] c0 = Geo.add(Geo.addk(ini, e[1], ss), Geo.mul(e[2], uu));
                        r.add(ejeC(p.id, p.nombre() + " · eje de lo redondo", c0, Geo.addk(c0, d, p.largo)));
                    }
                }
                for (Pieza.Hueco h : p.huecos) if (h.tipo != 4) cs.add(new float[]{h.s, h.u});
                for (float[][] ag : p.agujeros) {
                    if (ag.length == 0) continue;
                    float ss = 0, uu = 0;
                    for (float[] q : ag) { ss += q[0]; uu += q[1]; }
                    cs.add(new float[]{ss / ag.length, uu / ag.length});
                }
                int i = 1;
                for (float[] su : cs) {
                    float[] c0 = Geo.add(Geo.addk(ini, e[1], su[0]), Geo.mul(e[2], su[1]));
                    r.add(ejeC(p.id, "hueco " + (i++) + " de " + p.nombre(), c0, Geo.addk(c0, d, p.largo)));
                }
            }
        }
        for (Ref f : refs) if (f.tipo == Ref.EJE && f.visible) r.add(ejeC(-1, f.nombre, Geo.addk(f.o, f.v, -f.tam / 2), Geo.addk(f.o, f.v, f.tam / 2)));
        return r;
    }

    private List<EjeC> ejesC = new ArrayList<>();
    private int ejA = -1;
    private boolean ejFinA, toquePanel;
    private Pieza ejPieza;
    private float[] ejC, ejT;
    private float ejGiro, ejSep;

    /** Las líneas moradas que se ven para escoger (las muy cortas se alargan para poder tocarlas). */
    private void mostrarEjes() {
        List<float[][]> ls = new ArrayList<>();
        for (EjeC e : ejesC) {
            float L = Geo.dist(e.a, e.b);
            if (L >= 120) ls.add(new float[][]{e.a, e.b});
            else {
                float[] mid = Geo.mul(Geo.add(e.a, e.b), 0.5f), k = Geo.unit(Geo.sub(e.b, e.a));
                ls.add(new float[][]{Geo.addk(mid, k, -60), Geo.addk(mid, k, 60)});
            }
        }
        vista.lineasEje = ls;
        vista.invalidate();
    }

    private void empezarEjes(int clase) {
        mostrar(1);
        if (clase == 13 && porId(escogida) == null) { aviso("Toque primero la pieza que va a girar"); return; }
        vista.pideCara = null;
        vista.aceptaPlanos = false;
        amClase = clase;
        ejA = -1;
        ejesC = ejesCandidatos();
        String t;
        switch (clase) {
            case 5: t = "⊙ Eje con eje · paso 1 de 2: toque el eje (línea morada) de la pieza que va a mover"; break;
            case 6: t = "🔩 Meter en hueco · paso 1 de 2: toque el eje del tornillo o pasador, cerca de la punta que entra"; break;
            case 8: t = "🚪 Bisagra · paso 1 de 2: toque el eje del hueco de la pieza que va a girar, cerca de la cara que se apoya"; break;
            default: t = "🚪 Girar " + porId(escogida).nombre() + ": toque el eje o la arista sobre la que gira";
        }
        panel(t);
        LinearLayout f = filaPanel();
        f.addView(boton("📐 Tomar una arista", 0xFF6D4C41, this::ejeDeArista), peso());
        f.addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        mostrarEjes();
        toquePanel = true;
        vista.pideToque = (x, y) -> {
            int i = vista.ejeCerca(x, y);
            if (i < 0) { aviso("Toque cerca de una línea morada punteada (un eje)"); return; }
            tocarEje(i, x, y);
        };
        if (ejesC.isEmpty()) aviso("No hay ejes: perfore las piezas (🔩 Perforar) o toque 📐 Tomar una arista");
    }

    /** Escoger una arista de una cara para usarla de eje. */
    private void ejeDeArista() {
        toquePanel = true;
        vista.pideToque = null;
        panelTitulo.setText("📐 Toque la cara que tiene la arista");
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            float[][] pts = vista.caraPts;
            if (pieza <= -1000 || pts == null || tipo == 9) return;
            vista.pideCara = null;
            List<float[][]> bs = new ArrayList<>();
            for (int i = 0; i < pts.length; i++) bs.add(new float[][]{pts[i], pts[(i + 1) % pts.length]});
            vista.bordesNaranja = bs;
            vista.invalidate();
            panelTitulo.setText("📐 Toque la arista (naranja) que sirve de eje, cerca de la punta que va a usar");
            vista.pideToque = (x, y) -> {
                int i = vista.bordeCerca(x, y);
                if (i < 0) { aviso("Toque cerca de una arista naranja"); return; }
                float[][] l = bs.get(i);
                vista.bordesNaranja = null;
                Pieza pz = porId(pieza);
                EjeC e = ejeC(pieza, "arista de " + (pz == null ? "pieza" : pz.nombre()), l[0], l[1]);
                e.filo = true;
                ejesC.add(e);
                mostrarEjes();
                vista.pideToque = (x2, y2) -> {
                    int j = vista.ejeCerca(x2, y2);
                    if (j < 0) { aviso("Toque cerca de una línea morada punteada (un eje)"); return; }
                    tocarEje(j, x2, y2);
                };
                tocarEje(ejesC.size() - 1, x, y);
            };
        };
    }

    private void terminarEjes() {
        vista.pideToque = null;
        vista.lineasEje = null;
        vista.ejeResaltado = -1;
        vista.bordesNaranja = null;
        toquePanel = false;
        ejA = -1;
    }

    private void tocarEje(int i, float x, float y) {
        if (i < 0 || i >= ejesC.size()) return;
        EjeC e = ejesC.get(i);
        float[] sa = vista.pantalla(e.a), sb = vista.pantalla(e.b);
        boolean finB = Math.hypot(x - sb[0], y - sb[1]) < Math.hypot(x - sa[0], y - sa[1]);
        if (amClase == 13) {   // ⟳ Rotar → girar sobre un eje
            Pieza a = porId(escogida);
            if (a == null) { cerrarPanel(); return; }
            Pieza b = e.pieza >= 0 ? porId(e.pieza) : null;
            if (b != null && b != a && dependeDe(b, a)) { aviso("Ese eje es de " + b.nombre() + ", que está pegada a " + a.nombre() + ". Escoja otro"); return; }
            if (a.fija) { aviso("📌 " + a.nombre() + " está fija"); return; }
            terminarEjes();
            antes();
            ejPieza = a;
            ejC = finB ? e.b.clone() : e.a.clone();
            ejT = Geo.unit(Geo.sub(e.b, e.a));
            ejGiro = 0; ejSep = 0;
            panelEjes("🚪 Girar " + a.nombre() + " sobre " + e.nombre);
            return;
        }
        if (ejA < 0) {
            if (e.pieza < 0) { aviso("Primero toque un eje de la pieza que va a mover (no una referencia)"); return; }
            Pieza a = porId(e.pieza);
            if (a == null) return;
            if (a.fija) { aviso("📌 " + a.nombre() + " está fija. Toque primero el eje de la pieza que se mueve"); return; }
            ejA = i;
            ejFinA = finB;
            vista.ejeResaltado = i;
            vista.invalidate();
            String t = amClase == 5 ? "⊙ paso 2 de 2: toque el eje donde va a quedar " : amClase == 6 ? "🔩 paso 2 de 2: toque el eje del hueco, cerca de la boca por donde entra "
                    : "🚪 paso 2 de 2: toque el eje del hueco de la otra pieza, cerca de la cara donde se apoya ";
            panelTitulo.setText(t + a.nombre());
            return;
        }
        EjeC ea = ejesC.get(ejA);
        if (e.pieza >= 0 && e.pieza == ea.pieza) { aviso("Toque un eje de OTRA pieza"); return; }
        Pieza a = porId(ea.pieza), b = e.pieza >= 0 ? porId(e.pieza) : null;
        if (a == null) return;
        if (b != null && dependeDe(b, a)) { aviso("No se puede: " + b.nombre() + " está pegada a " + a.nombre() + ". Amarre al revés."); return; }
        terminarEjes();
        float[] a0 = ejFinA ? ea.b : ea.a, a1 = ejFinA ? ea.a : ea.b;
        float[] b0 = finB ? e.b : e.a, b1 = finB ? e.a : e.b;
        float[] kA = Geo.unit(Geo.sub(a1, a0)), kB = Geo.unit(Geo.sub(b1, b0));
        boolean filo = ea.filo || e.filo;
        float[] t;
        if (amClase == 5 || filo) t = Geo.dot(kA, kB) >= 0 ? kB : Geo.neg(kB);   // el giro más corto
        else if (amClase == 6) t = kB;            // el pasador entra por donde entra el hueco
        else t = Geo.neg(kB);                       // bisagra: queda encima, apoyada
        antes();
        float[][] R = Geo.rotEntre(kA, t);
        if (!Geo.esNada(R)) girarPiezaR(a, a0, R, true);
        float[] v = Geo.sub(b0, a0);
        if (amClase == 5) v = Geo.sub(v, Geo.mul(t, Geo.dot(v, t)));
        trasladar(a, v);
        ejPieza = a;
        ejC = Geo.add(a0, v);
        ejT = t;
        ejGiro = 0; ejSep = 0;
        escogida = a.id;
        recalcular();
        String nb = b != null ? b.nombre() : e.nombre;
        panelEjes(amClase == 5 ? "⊙ " + a.nombre() + " en el eje de " + nb : amClase == 6 ? "🔩 " + a.nombre() + " metida en el " + e.nombre
                : "🚪 " + a.nombre() + " con bisagra en " + nb);
    }

    /** La barrita después de amarrar por ejes: girar sobre el eje, correr a lo largo, voltear. */
    private void panelEjes(String titulo) {
        panel(titulo);
        final float sg = amClase == 6 ? -1 : 1;   // en «meter en hueco», separar = sacarlo
        LinearLayout f1 = filaPanel();
        EditText giro = campoPanel(f1, "Giro °", "0");
        EditText corr = campoPanel(f1, amClase == 6 || amClase == 8 ? "Separación" : "Corrido", "0");
        final boolean[] quieto = {false};
        Runnable leer = () -> {
            if (quieto[0] || ejPieza == null) return;
            Double g = valorDe(Teclado.tx(giro)), s = valorDe(Teclado.tx(corr));
            if (g != null && Math.abs(g - ejGiro) > 0.001) { girarPieza(ejPieza, ejC, ejT, (float) (g - ejGiro), true); ejGiro = g.floatValue(); }
            if (s != null && Math.abs(s - ejSep) > 0.001) { trasladar(ejPieza, Geo.mul(ejT, sg * (float) (s - ejSep))); ejSep = s.floatValue(); }
            recalcular();
        };
        giro.addTextChangedListener(alEscribir(leer));
        corr.addTextChangedListener(alEscribir(leer));
        LinearLayout f2 = filaPanel();
        f2.addView(boton("−15°", 0xFF455A64, () -> { quieto[0] = true; giro.setText(Pieza.n(ejGiro - 15)); quieto[0] = false; leer.run(); }), peso());
        f2.addView(boton("+15°", 0xFF455A64, () -> { quieto[0] = true; giro.setText(Pieza.n(ejGiro + 15)); quieto[0] = false; leer.run(); }), peso());
        f2.addView(boton("⇄ Voltear", 0xFF5E35B1, () -> {
            if (ejPieza == null) return;
            float[] pv = Geo.addk(ejC, ejT, sg * ejSep);
            girarPieza(ejPieza, pv, Geo.perp(ejT), 180, true);
            recalcular();
        }), peso());
        LinearLayout f3 = filaPanel();
        f3.addView(boton("Cancelar", 0xFF455A64, () -> { revertir(); cerrarPanel(); recalcular(); }), peso());
        f3.addView(boton("✓ Listo", 0xFF2E7D32, () -> {
            cerrarPanel();
            recalcular();
            if (ejPieza != null) {
                anotarAmarre(ejPieza, Teclado.tx(panelTitulo).replaceFirst("^\\S+ \\S+ ", "") + (Math.abs(ejGiro) > 0.01f ? ", girada " + Pieza.n(ejGiro) + "°" : ""));
                aviso("✔ " + ejPieza.nombre() + " quedó amarrada" + (Math.abs(ejGiro) > 0.01f ? ", girada " + Pieza.n(ejGiro) + "°" : ""));
            }
        }), peso());
    }

    /** ∡ Girar a cualquier ángulo alrededor de X, Y o Z (en su punto de inicio). */
    private void anguloLibre(Pieza p) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] eje = {0};
        l.addView(etiqueta("Alrededor de"));
        grupoBotones(l, new String[]{"Z (en el piso)", "X (parándola)", "Y (de lado)"}, eje, 3, null);
        l.addView(etiqueta("Grados (+ o −)"));
        EditText g = campoTexto("30", "grados");
        g.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        l.addView(g);
        new AlertDialog.Builder(this).setTitle("∡ Girar " + p.nombre()).setView(l)
                .setPositiveButton("Girar", (d, w) -> {
                    Double v = valorDe(Teclado.tx(g));
                    if (v == null) return;
                    float[][] ax = {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}};
                    antes();
                    girarPieza(p, p.inicio(mapaPiezas(), 0), ax[eje[0]], v.floatValue(), false);
                    vista.encuadrar();
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    // =====================================================================
    //                 VERSIÓN 5: 📏 REFERENCIAS (planos, ejes, puntos)
    // =====================================================================

    private int nuevoIdRef() {
        int m = 0;
        for (Ref r : refs) m = Math.max(m, r.id);
        return m + 1;
    }

    private String nombreRef(int tipo) {
        int n = 1;
        for (Ref r : refs) if (r.tipo == tipo && !r.nombre.startsWith("Plano base")) n++;
        return Ref.TIPOS[tipo] + " " + n;
    }

    private void agregarRef(Ref r) {
        antes();
        refs.add(r);
        cerrarPanel();
        recalcular();
        aviso("✔ " + r.nombre + " listo. Se ve en el montaje y en el árbol (👁 para ocultarlo)");
    }

    private interface AlTocar { void tocada(int pieza, float[] q, float[] nrm, float[][] pts); }

    /** Pide tocar una cara (o un plano, si se deja). */
    private void pedirCara(String titulo, boolean planos, AlTocar al) {
        mostrar(1);
        panel(titulo);
        filaPanel().addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        vista.aceptaPlanos = planos;
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            if (tipo == 9) return;
            al.tocada(pieza, q, nrm, vista.caraPts);
        };
        vista.invalidate();
    }

    private interface AlArista { void arista(float[] a, float[] b, float[] nrm, int pieza); }

    /** Pide tocar una cara y luego una de sus aristas (naranja). */
    private void pedirArista(String titulo, AlArista al) {
        pedirCara(titulo + " · toque la cara que tiene la arista", false, (pieza, q, nrm, pts) -> {
            if (pts == null) return;
            vista.pideCara = null;
            List<float[][]> bs = new ArrayList<>();
            for (int i = 0; i < pts.length; i++) bs.add(new float[][]{pts[i], pts[(i + 1) % pts.length]});
            vista.bordesNaranja = bs;
            vista.invalidate();
            panelTitulo.setText(titulo + " · toque la arista naranja");
            toquePanel = true;
            vista.pideToque = (x, y) -> {
                int i = vista.bordeCerca(x, y);
                if (i < 0) { aviso("Toque cerca de una arista naranja"); return; }
                vista.bordesNaranja = null;
                vista.pideToque = null;
                al.arista(bs.get(i)[0], bs.get(i)[1], nrm, pieza);
            };
        });
    }

    /** Pide n puntos: cada toque se pega a la esquina, a la mitad de la arista o al centro de la cara más cercano. */
    private void pedirPuntos(String titulo, int n, java.util.function.Consumer<List<float[]>> al) {
        List<float[]> ps = new ArrayList<>();
        pedirCara(titulo + " · punto 1 de " + n, false, (pieza, q, nrm, pts) -> {
            if (pts == null) return;
            ps.add(Vista3D.imantar(pts, q, true));
            vista.marcas = new ArrayList<>(ps);
            vista.invalidate();
            if (ps.size() < n) { panelTitulo.setText(titulo + " · punto " + (ps.size() + 1) + " de " + n); return; }
            vista.pideCara = null;
            al.accept(ps);
        });
    }

    /** Pide un número y luego hace algo con él. */
    private void pedirNumero(String titulo, String valor, java.util.function.Consumer<Float> al) {
        EditText e = campoTexto(valor, "mm o grados");
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        new AlertDialog.Builder(this).setTitle(titulo).setView(e)
                .setPositiveButton("Listo", (d, w) -> { Double v = valorDe(Teclado.tx(e)); if (v != null) al.accept(v.floatValue()); else cerrarPanel(); })
                .setNegativeButton("Cancelar", (d, w) -> cerrarPanel()).show();
    }

    private List<Ref> planosRef() {
        List<Ref> l = new ArrayList<>();
        for (Ref r : refs) if (r.tipo == Ref.PLANO) l.add(r);
        return l;
    }

    /** Escoger un plano de referencia de una lista. */
    private void escogerPlano(String titulo, java.util.function.Consumer<Ref> al) {
        List<Ref> ps = planosRef();
        if (ps.isEmpty()) { aviso("No hay planos todavía: haga uno en 📏 Referencias (o prenda los planos base)"); return; }
        String[] nom = new String[ps.size()];
        for (int i = 0; i < nom.length; i++) nom[i] = "▱ " + ps.get(i).nombre;
        new AlertDialog.Builder(this).setTitle(titulo).setItems(nom, (d, w) -> al.accept(ps.get(w))).setNegativeButton("Cancelar", null).show();
    }

    private void referencias() {
        mostrar(1);
        String[] op = {"▱ Planos base XY · XZ · YZ (ver / ocultar)", "▱ Plano corrido desde una cara", "▱ Plano corrido desde otro plano",
                "▱ Plano girado sobre una arista", "▱ Plano por la mitad entre dos caras", "▱ Plano por tres puntos",
                "╱ Eje por dos puntos", "╱ Eje sobre una arista", "╱ Eje donde se cruzan dos planos",
                "• Punto en una esquina o mitad de arista", "• Punto en el centro de una cara",
                verEjesPiezas ? "👁 Ocultar los ejes de tubos y huecos" : "👁 Ver los ejes de tubos y huecos"};
        new AlertDialog.Builder(this).setTitle("📏 Referencias (no son piezas, son ayudas)").setItems(op, (d, w) -> {
            switch (w) {
                case 0: planosBase(); break;
                case 1:
                    pedirCara("▱ Plano corrido: toque la cara", false, (pieza, q, nrm, pts) -> {
                        vista.pideCara = null;
                        pedirNumero("¿A cuántos mm de la cara? (0 = sobre la cara, − = hacia adentro)", "0",
                                v -> agregarRef(Ref.plano(nuevoIdRef(), nombreRef(Ref.PLANO), Geo.addk(q, nrm, v), nrm)));
                    });
                    break;
                case 2:
                    escogerPlano("▱ ¿Desde qué plano?", r -> pedirNumero("¿A cuántos mm de " + r.nombre + "? (+ o −)", "100", v -> {
                        Ref n = Ref.plano(nuevoIdRef(), nombreRef(Ref.PLANO), Geo.addk(r.o, r.v, v), r.v);
                        n.ex = r.ex.clone();
                        n.tam = r.tam;
                        agregarRef(n);
                    }));
                    break;
                case 3:
                    pedirArista("▱ Plano girado", (a, b, nrm, pieza) -> pedirNumero("¿Cuántos grados se gira sobre la arista? (0 = sobre la cara)", "45", g -> {
                        float[] k = Geo.unit(Geo.sub(b, a));
                        float[] n = Geo.apl(Geo.rot(k, g), nrm);
                        Ref r = Ref.plano(nuevoIdRef(), nombreRef(Ref.PLANO), Geo.mul(Geo.add(a, b), 0.5f), n);
                        r.ex = k;
                        r.tam = Math.max(400, Geo.dist(a, b) + 200);
                        agregarRef(r);
                    }));
                    break;
                case 4: {
                    final float[][] uno = new float[2][];
                    pedirCara("▱ Plano por la mitad: toque la primera cara", false, (pieza, q, nrm, pts) -> {
                        if (uno[0] == null) {
                            uno[0] = q; uno[1] = nrm;
                            List<float[]> mk = new ArrayList<>();
                            mk.add(q);
                            vista.marcas = mk;
                            vista.invalidate();
                            panelTitulo.setText("▱ Plano por la mitad: toque la cara del otro lado");
                            return;
                        }
                        if (Math.abs(Geo.dot(uno[1], nrm)) < 0.95f) { aviso("Las dos caras deben ser paralelas (una frente a la otra)"); return; }
                        vista.pideCara = null;
                        agregarRef(Ref.plano(nuevoIdRef(), nombreRef(Ref.PLANO), Geo.mul(Geo.add(uno[0], q), 0.5f), uno[1]));
                    });
                    break;
                }
                case 5:
                    pedirPuntos("▱ Plano por tres puntos", 3, ps -> {
                        float[] n = Geo.cross(Geo.sub(ps.get(1), ps.get(0)), Geo.sub(ps.get(2), ps.get(0)));
                        if (Geo.len(n) < 1e-3f) { aviso("Esos tres puntos están en línea; escoja otros"); cerrarPanel(); return; }
                        float[] c = Geo.mul(Geo.add(Geo.add(ps.get(0), ps.get(1)), ps.get(2)), 1f / 3);
                        agregarRef(Ref.plano(nuevoIdRef(), nombreRef(Ref.PLANO), c, n));
                    });
                    break;
                case 6:
                    pedirPuntos("╱ Eje por dos puntos", 2, ps -> {
                        if (Geo.dist(ps.get(0), ps.get(1)) < 0.5f) { aviso("Los dos puntos son el mismo"); cerrarPanel(); return; }
                        agregarRef(Ref.eje(nuevoIdRef(), nombreRef(Ref.EJE), Geo.mul(Geo.add(ps.get(0), ps.get(1)), 0.5f), Geo.sub(ps.get(1), ps.get(0)), Geo.dist(ps.get(0), ps.get(1)) + 200));
                    });
                    break;
                case 7:
                    pedirArista("╱ Eje sobre una arista", (a, b, nrm, pieza) ->
                            agregarRef(Ref.eje(nuevoIdRef(), nombreRef(Ref.EJE), Geo.mul(Geo.add(a, b), 0.5f), Geo.sub(b, a), Geo.dist(a, b) + 200)));
                    break;
                case 8:
                    escogerPlano("╱ Primer plano", p1 -> escogerPlano("╱ Segundo plano", p2 -> {
                        float[] v = Geo.cross(p1.v, p2.v);
                        if (Geo.len(v) < 1e-3f) { aviso("Esos planos son paralelos: no se cruzan"); return; }
                        float d1 = Geo.dot(p1.v, p1.o), d2 = Geo.dot(p2.v, p2.o);
                        float[] q = Geo.mul(Geo.cross(Geo.sub(Geo.mul(p2.v, d1), Geo.mul(p1.v, d2)), v), 1f / Geo.dot(v, v));
                        float[] k = Geo.unit(v), mid = Geo.mul(Geo.add(p1.o, p2.o), 0.5f);
                        q = Geo.addk(q, k, Geo.dot(Geo.sub(mid, q), k));
                        agregarRef(Ref.eje(nuevoIdRef(), nombreRef(Ref.EJE), q, k, Math.max(p1.tam, p2.tam)));
                    }));
                    break;
                case 9:
                    pedirCara("• Punto: toque cerca de la esquina o de la mitad de la arista", false, (pieza, q, nrm, pts) -> {
                        if (pts == null) return;
                        vista.pideCara = null;
                        agregarRef(Ref.punto(nuevoIdRef(), nombreRef(Ref.PUNTO), Vista3D.imantar(pts, q, false)));
                    });
                    break;
                case 10:
                    pedirCara("• Punto: toque la cara", false, (pieza, q, nrm, pts) -> {
                        if (pts == null) return;
                        vista.pideCara = null;
                        float[] c = {0, 0, 0};
                        for (float[] x : pts) c = Geo.add(c, x);
                        agregarRef(Ref.punto(nuevoIdRef(), nombreRef(Ref.PUNTO), Geo.mul(c, 1f / pts.length)));
                    });
                    break;
                default:
                    verEjesPiezas = !verEjesPiezas;
                    recalcular();
                    aviso(verEjesPiezas ? "Los ejes de tubos y huecos se ven en morado punteado" : "Ejes ocultos");
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    /** Los tres planos base en el punto 0: se crean la primera vez; después se prenden o se apagan. */
    private void planosBase() {
        List<Ref> base = new ArrayList<>();
        for (Ref r : refs) if (r.tipo == Ref.PLANO && r.nombre.startsWith("Plano base")) base.add(r);
        antes();
        if (base.isEmpty()) {
            refs.add(Ref.plano(nuevoIdRef(), "Plano base XY (piso)", new float[]{0, 0, 0}, new float[]{0, 0, 1}));
            refs.add(Ref.plano(nuevoIdRef(), "Plano base XZ (frente)", new float[]{0, 0, 0}, new float[]{0, -1, 0}));
            refs.add(Ref.plano(nuevoIdRef(), "Plano base YZ (lado)", new float[]{0, 0, 0}, new float[]{1, 0, 0}));
            aviso("▱ Planos base listos (en azul)");
        } else {
            boolean ver = !base.get(0).visible;
            for (Ref r : base) r.visible = ver;
            aviso(ver ? "Planos base a la vista" : "Planos base ocultos");
        }
        recalcular();
    }

    private void editarRef(Ref r) {
        EditText t = campoTexto(r.nombre, "nombre");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Nombre"));
        l.addView(t);
        EditText tam = null;
        if (r.tipo != Ref.PUNTO) {
            l.addView(etiqueta(r.tipo == Ref.PLANO ? "Tamaño del cuadro (mm, solo para verlo)" : "Largo de la línea (mm, solo para verla)"));
            tam = campoTexto(Pieza.n(r.tam), "mm");
            l.addView(tam);
        }
        final EditText fTam = tam;
        new AlertDialog.Builder(this).setTitle("✏ " + r.nombre).setView(l)
                .setPositiveButton("Guardar", (d, w) -> {
                    antes();
                    String n = Teclado.tx(t).trim();
                    if (!n.isEmpty()) r.nombre = n;
                    if (fTam != null) { Double v = valorDe(Teclado.tx(fTam)); if (v != null && v > 10) r.tam = v.floatValue(); }
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    // =====================================================================
    //     VERSIÓN 6: COMO INVENTOR — PIEZA, LÁMINA, CASA Y MONTAJE APARTE
    // =====================================================================

    static final String PIEZA = "pieza", LAMINA = "lamina", CASA = "casa", MONTAJE = "montaje", PLANTA = "planta";
    /** v6.9: la lámina nueva es de Alucobond (Alucobond). */
    private boolean aluDoc;

    private boolean esAlu() {
        if (!LAMINA.equals(modo)) return false;
        if (aluDoc) return true;
        for (Pieza p : piezas) if (p.alucobond) return true;
        return false;
    }
    /** Qué documento está abierto: cada uno es un archivo aparte en la librería. */
    private String modo = PIEZA;
    private boolean modoFalta;
    /** Si se abrió una pieza desde un montaje, a qué montaje se vuelve. */
    private String volverA = "";
    private LinearLayout filaModos, cajaAcciones;

    private boolean esMontaje() { return MONTAJE.equals(modo); }

    private String etiquetaModo() {
        switch (modo) {
            case LAMINA: return (esAlu() ? "▦ Alucobond «" : "📐 Lámina «") + nombreProyecto + "»";
            case CASA: return "🧱 Casa «" + nombreProyecto + "»";
            case MONTAJE: return "🧩 Montaje «" + nombreProyecto + "»";
            default: return "🔩 Perfil " + matDoc + " «" + nombreProyecto + "»";
        }
    }

    // ---------------- v7.1: proyectos con una carpeta por material ----------------
    // Descargas/MiBarra/ChpWork/Proyectos/<proyecto>/<Hierro, Aluminio, Madera, Lamina, Alucobond, Vidrio, Casa, Montaje>
    static final String[] CARPETAS = {"Hierro", "Aluminio", "Madera", "Lamina", "Alucobond", "Vidrio", "Casa", "Montaje"};
    static final String ANTES = "Lo de antes (MiInventor)";
    /** De qué material es el perfil abierto (Perfil Hierro, Perfil Aluminio, Perfil Madera). */
    private String matDoc = "Hierro";
    private File raizCache;

    /** v7.9.1: deja la causa de un error en Descargas/MiBarra/ChpWork/errores.txt (para mandársela a Claude). */
    void anotarError(String txt) {
        try (FileWriter w = new FileWriter(new File(raizChp(), "errores.txt"), true)) {
            w.write("==== " + VERSION + " · " + new java.util.Date() + " · " + nombreAbierto() + "\n" + txt + "\n");
        } catch (Exception ignored) { }
    }

    private File raizChp() {
        if (raizCache != null && raizCache.isDirectory()) return raizCache;
        try {
            File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpWork");
            if (!f.exists()) f.mkdirs();
            File t = new File(f, "_prueba.json");
            try (FileWriter w = new FileWriter(t)) { w.write("{}"); }
            if (t.exists()) { t.delete(); raizCache = f; return f; }
        } catch (Exception ignored) { }
        File f = new File(getFilesDir(), "chpwork");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private File libViejaCache;

    /** La librería de antes (MiInventor/Libreria), para no perder nada. */
    private File libVieja() {
        if (libViejaCache != null) return libViejaCache;
        File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/MiInventor/Libreria");
        if (!f.isDirectory()) f = new File(getFilesDir(), "libreria");
        libViejaCache = f;
        return f;
    }

    String proyectoAct() {
        String p = getPreferences(MODE_PRIVATE).getString("proyecto", null);
        if (p != null) return p;
        // la primera vez: si ya tenía trabajos en MiInventor, se sigue con ellos (no se pierde nada)
        File[] v = libVieja().listFiles(x -> x.getName().endsWith(".json"));
        p = v != null && v.length > 0 ? ANTES : "General";
        getPreferences(MODE_PRIVATE).edit().putString("proyecto", p).apply();
        return p;
    }

    File carpetaProyecto() {
        String p = proyectoAct();
        File f = ANTES.equals(p) ? libVieja() : new File(raizChp(), "Proyectos/" + limpio(p));
        if (!f.exists()) f.mkdirs();
        return f;
    }

    File carpetaDe(String sub) {
        File f = new File(carpetaProyecto(), sub);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    /** La carpeta del documento abierto según su sección. */
    private String subDeModo() {
        if (LAMINA.equals(modo)) return aluDoc || esAlu() ? "Alucobond" : "Lamina";
        if (CASA.equals(modo) || PLANTA.equals(modo)) return "Casa";
        if (MONTAJE.equals(modo)) return "Montaje";
        return matDoc;
    }

    private File carpetaLib() { return carpetaDe(subDeModo()); }

    /** Dónde está un documento del proyecto (en cualquiera de sus carpetas); si no existe, dónde quedaría. */
    private File archivoDoc(String n) {
        String a = limpio(n) + ".json";
        File f = new File(carpetaLib(), a);
        if (f.exists()) return f;
        for (String s : CARPETAS) { File g = new File(new File(carpetaProyecto(), s), a); if (g.exists()) return g; }
        File r = new File(carpetaProyecto(), a);
        if (r.exists()) return r;
        return f;
    }

    /** ☰ Proyecto: escoger uno o crear uno nuevo (cada uno con sus carpetas por material). */
    void escogerProyecto() {
        List<String> ps = new ArrayList<>();
        File[] fs = new File(raizChp(), "Proyectos").listFiles(File::isDirectory);
        if (fs != null) for (File x : fs) ps.add(x.getName());
        if (!ps.contains("General")) ps.add(0, "General");
        if (libVieja().isDirectory()) ps.add(ANTES);
        String[] it = new String[ps.size() + 1];
        it[0] = "➕ Proyecto nuevo";
        for (int i = 0; i < ps.size(); i++) it[i + 1] = (ps.get(i).equals(proyectoAct()) ? "▶ " : "📁 ") + ps.get(i);
        new AlertDialog.Builder(this).setTitle("📁 Proyecto (ahora: " + proyectoAct() + ")").setItems(it, (d, w) -> {
            if (w == 0) {
                EditText e = campoTexto("", "Ej. Casa José");
                new AlertDialog.Builder(this).setTitle("Nombre del proyecto").setView(e).setPositiveButton("Crear", (d2, w2) -> {
                    String n = limpio(Teclado.tx(e));
                    if (n.isEmpty()) { aviso("Escriba un nombre"); return; }
                    ponerProyecto(n);
                }).setNegativeButton("Cancelar", null).show();
            } else ponerProyecto(ps.get(w - 1));
        }).show();
    }

    private void ponerProyecto(String n) {
        getPreferences(MODE_PRIVATE).edit().putString("proyecto", n).apply();
        if (!ANTES.equals(n)) for (String s : CARPETAS) carpetaDe(s);
        aviso("📁 Proyecto «" + n + "»: lo que haga se guarda en sus carpetas (Hierro, Aluminio, Lámina, Alucobond, Madera, Vidrio, Casa, Montaje)");
    }

    private static String limpio(String n) { return n == null ? "" : n.trim().replaceAll("[/\\\\:*?\"<>|]", "-"); }

    /** Guarda el documento abierto en la librería (con su nombre). */
    private void guardarDoc(boolean callado) {
        if (nombreProyecto == null || nombreProyecto.isEmpty() || "Sin nombre".equals(nombreProyecto)) return;
        try {
            try (FileWriter w = new FileWriter(new File(carpetaLib(), limpio(nombreProyecto) + ".json"))) { w.write(proyecto().toString()); }
            if (casa == null) guardadoTxt = huella();
            getPreferences(MODE_PRIVATE).edit().putString("docAct", limpio(nombreProyecto)).apply();
            if (!callado) aviso("💾 «" + nombreProyecto + "» guardado en el proyecto «" + proyectoAct() + "» · carpeta " + subDeModo());
        } catch (Exception e) {
            if (!callado) aviso("No se pudo guardar «" + nombreProyecto + "»");
        }
    }

    private JSONObject leerDoc(String nombre) {
        try {
            File f = archivoDoc(nombre);
            if (!f.exists()) return null;
            return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
    }

    /** Abre un documento de la librería (pieza, lámina, casa o montaje). */
    private void abrirDoc(String nombre, boolean callado) {
        JSONObject o = leerDoc(nombre);
        if (o == null) { aviso("No se encontró «" + nombre + "» en la librería"); return; }
        if (PLANTA.equals(o.optString("modo"))) { abrirCasa(nombre, CasaPlano.deJson(o.optJSONObject("plano"))); return; }
        try {
            atras.clear(); adelante.clear();
            cargar(o);
            nombreProyecto = nombre;
            murosDxf = -1;
            if (modoFalta) modo = MONTAJE;
            escogida = -1;
            if (esMontaje()) refrescarInstancias();
            getPreferences(MODE_PRIVATE).edit().putString("docAct", nombre).apply();
            aplicarModo();
            vista.encuadrar();
            boceto.encuadrar();
            mostrar(esMontaje() ? 1 : (piezas.isEmpty() ? 0 : 1));
            recalcular();
            guardadoTxt = huella();
            ultimoRespaldo = null;
            if (!callado) aviso(esMontaje() && piezas.isEmpty() ? "⚠ «" + nombre + "» está vacío: no tiene piezas guardadas. Use INSERT y luego SAVE"
                    : !esMontaje() && piezas.isEmpty() && (hoja == null || hoja.b.ents.isEmpty()) ? "⚠ «" + nombre + "» está vacío: se creó pero nunca se guardó nada. Puede borrarlo en la librería"
                    : "✔ Abierto: " + etiquetaModo());
        } catch (Exception e) { aviso("No se pudo abrir «" + nombre + "»"); }
    }

    // ---------------- v6.4: la casa por cuartos ----------------

    private void abrirCasa(String nombre, CasaPlano p) {
        casa = new CasaEditor(this, nombre, p, carpetaDe("Casa"));
        setContentView(casa.vista());
        getPreferences(MODE_PRIVATE).edit().putString("docAct", nombre).apply();
        if (!archivoDoc(nombre).exists()) casa.guardar();
        casa.marcarGuardado();
        ultimoRespaldo = null;
    }

    /** v6.7: ya se preguntó si guardaba; aquí solo se cierra. */
    private void cerrarCasa() {
        if (casa == null) return;
        casa = null;
        setContentView(raizPrincipal);
    }

    private void nuevaCasa() {
        List<String> ya = nombresLib();
        int n = 1;
        while (ya.contains("Casa " + n)) n++;
        EditText e = campoTexto("Casa " + n, "nombre");
        new AlertDialog.Builder(this).setTitle("🏠 Nombre de la casa").setView(e)
                .setPositiveButton("Crear", (d, w) -> {
                    String nom = limpio(Teclado.tx(e));
                    if (nom.isEmpty() || nom.startsWith("_")) { aviso("Escriba un nombre"); return; }
                    if (nombresLib().contains(nom)) { aviso("Ya hay uno que se llama «" + nom + "»"); return; }
                    CasaPlano p = new CasaPlano();
                    p.ancho = 8000; p.fondo = 6000;
                    casa = null;
                    abrirCasa(nom, p);
                    aviso("🏠 Toque 🏠 Casa para las medidas por fuera; ➕ Cuarto para ir armando");
                }).setNegativeButton("Cancelar", null).show();
    }

    /** La primera vez: la casa 111026 queda lista en la librería para verla y practicar. */
    private void casaDeEjemplo() {
        try {
            File f = new File(carpetaDe("Casa"), "Casa 111026.json");
            if (f.exists() || getPreferences(MODE_PRIVATE).getBoolean("ejemplo111026", false)) return;
            JSONObject o = new JSONObject();
            o.put("v", 7); o.put("modo", PLANTA); o.put("nombre", "Casa 111026"); o.put("plano", CasaPlano.casa111026().json());
            try (FileWriter w = new FileWriter(f)) { w.write(o.toString()); }
            getPreferences(MODE_PRIVATE).edit().putBoolean("ejemplo111026", true).apply();
        } catch (Exception ignored) { }
    }

    private List<String> nombresLib() {
        List<String> r = new ArrayList<>();
        // v7.1: todo lo del proyecto, de todas sus carpetas
        List<File> todos = new ArrayList<>();
        java.io.FileFilter ff = x -> x.getName().endsWith(".json") && !x.getName().startsWith("_");
        File[] raiz = carpetaProyecto().listFiles(ff);
        if (raiz != null) java.util.Collections.addAll(todos, raiz);
        for (String s : CARPETAS) { File[] fs = new File(carpetaProyecto(), s).listFiles(ff); if (fs != null) java.util.Collections.addAll(todos, fs); }
        todos.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File f : todos) { String n = f.getName().substring(0, f.getName().length() - 5); if (!r.contains(n)) r.add(n); }
        return r;
    }

    private String modoDe(String nombre) {
        JSONObject o = leerDoc(nombre);
        return o == null ? "" : o.optString("modo", MONTAJE);
    }

    private static String icono(String m) {
        return LAMINA.equals(m) ? "📐" : CASA.equals(m) ? "🧱" : PLANTA.equals(m) ? "🏠" : MONTAJE.equals(m) ? "🧩" : "🟩";
    }

    /** v8.9: abre directo la sección del ícono que tocó en el celular. */
    private void abrirSeccion(String k) {
        switch (k) {
            case "profile":
                new AlertDialog.Builder(this).setTitle("Profile · ¿qué perfil?")
                        .setItems(new String[]{"🔩 Perfil Hierro", "🪟 Perfil Aluminio", "📐 Perfil nuevo desde un DXF", "📚 Abrir de la librería"}, (d, w) -> {
                            quitarInicio(); aluDoc = false;
                            if (w == 0) { matDoc = "Hierro"; nuevoDoc(PIEZA); }
                            else if (w == 1) { matDoc = "Aluminio"; nuevoDoc(PIEZA); }
                            else if (w == 2) { dxfNuevo = true; nuevoDoc(PIEZA); }
                            else libreria();
                        }).show();
                break;
            case "dxf": quitarInicio(); perfilDelVisor(); break;   // v9.9
            case "sheet": quitarInicio(); aluDoc = false; nuevoDoc(LAMINA); break;
            case "alucobond": quitarInicio(); aluDoc = true; nuevoDoc(LAMINA); break;
            case "wood":
                new AlertDialog.Builder(this).setTitle("Wood · madera")
                        .setItems(new String[]{"🪵 Perfil Madera", "🚪 Clósets", "✂ Corte Madera"}, (d, w) -> {
                            if (w == 0) { quitarInicio(); aluDoc = false; matDoc = "Madera"; nuevoDoc(PIEZA); }
                            else if (w == 1) new Closets(this).abrir();
                            else new Cortes(this, carpetaDe("Madera")).pantallaLaminas(2);
                        }).show();
                break;
            case "cabinet": new Gabinetes(this, carpetaDe("Madera")).abrir(); break;
            case "house": quitarInicio(); nuevaCasa(); break;
            case "roof": quitarInicio(); techo(); break;
            case "pipe": new Redes(this).abrir(); break;
            case "assembly": quitarInicio(); aluDoc = false; nuevoDoc(MONTAJE); break;
            case "cut":
                new AlertDialog.Builder(this).setTitle("Cut · listas de corte")
                        .setItems(new String[]{"✂ Corte Hierro", "✂ Corte Aluminio", "✂ Corte Lámina", "✂ Corte Alucobond", "✂ Corte Madera", "✂ Corte Vidrio", "💰 Cotizar"}, (d, w) -> {
                            switch (w) {
                                case 0: new Cortes(this, carpetaDe("Hierro")).pantallaBarras(0); break;
                                case 1: new Cortes(this, carpetaDe("Aluminio")).pantallaBarras(1); break;
                                case 2: new Cortes(this, carpetaDe("Lamina")).pantallaLaminas(0); break;
                                case 3: new Cortes(this, carpetaDe("Alucobond")).pantallaLaminas(3); break;
                                case 4: new Cortes(this, carpetaDe("Madera")).pantallaLaminas(2); break;
                                case 5: new Cortes(this, carpetaDe("Vidrio")).pantallaLaminas(1); break;
                                default: new Cotizar(this).abrir();
                            }
                        }).show();
                break;
        }
    }

    /** ☰ El menú de las tres rayitas: aquí se escoge qué hacer (como en Inventor: Archivo → Nuevo). */
    /** v6.5: ☰ (izquierda) = solo para CREAR, como Inventor/SolidWorks. */
    void menuPrincipal() {
        List<String> op = new ArrayList<>();
        List<Runnable> ac = new ArrayList<>();
        Runnable salirCasa = () -> { if (casa != null) cerrarCasa(); };
        // v6.9: cada sección aparte, con su nombre «Chepe»; todo arranca nuevo
        if (casa == null && !volverA.isEmpty() && !esMontaje()) { op.add("⬅ Volver al montaje «" + volverA + "»"); ac.add(() -> { quitarInicio(); volverAlMontaje(); }); }
        // v7.1: ChpWork · el proyecto y luego cada sección con su nombre corto (cada una guarda en su carpeta)
        op.add("📐 Perfil nuevo desde un DXF"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; dxfNuevo = true; nuevoDoc(PIEZA); });
        op.add("📚 Abrir de la librería"); ac.add(() -> { salirCasa.run(); quitarInicio(); libreria(); });
        op.add("── DISEÑO ──"); ac.add(() -> { });
        op.add("🔩 Perfil Hierro"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; matDoc = "Hierro"; nuevoDoc(PIEZA); });
        op.add("🪟 Perfil Aluminio"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; matDoc = "Aluminio"; nuevoDoc(PIEZA); });
        op.add("🪵 Perfil Madera"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; matDoc = "Madera"; nuevoDoc(PIEZA); });
        op.add("📐 Lámina"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; nuevoDoc(LAMINA); });
        op.add("▦ Alucobond"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = true; nuevoDoc(LAMINA); });
        op.add("🗄 Gabinetes"); ac.add(() -> new Gabinetes(this, carpetaDe("Madera")).abrir());
        op.add("🚪 Clósets"); ac.add(() -> new Closets(this).abrir());   // v8.7
        op.add("🏠 Casa"); ac.add(() -> { quitarInicio(); nuevaCasa(); });
        op.add("⛺ Techo (dos aguas o una agua)"); ac.add(() -> { salirCasa.run(); quitarInicio(); techo(); });   // v8.1
        op.add("🧩 Montaje"); ac.add(() -> { salirCasa.run(); quitarInicio(); aluDoc = false; nuevoDoc(MONTAJE); });
        op.add("🚰 Instalaciones y Tubo PVC"); ac.add(() -> new Redes(this).abrir());   // v8.7
        op.add("── LISTAS DE CORTE ──"); ac.add(() -> { });
        op.add("✂ Corte Hierro"); ac.add(() -> new Cortes(this, carpetaDe("Hierro")).pantallaBarras(0));
        op.add("✂ Corte Aluminio"); ac.add(() -> new Cortes(this, carpetaDe("Aluminio")).pantallaBarras(1));
        op.add("✂ Corte Lámina"); ac.add(() -> new Cortes(this, carpetaDe("Lamina")).pantallaLaminas(0));
        op.add("✂ Corte Alucobond"); ac.add(() -> new Cortes(this, carpetaDe("Alucobond")).pantallaLaminas(3));
        op.add("✂ Corte Madera"); ac.add(() -> new Cortes(this, carpetaDe("Madera")).pantallaLaminas(2));
        op.add("✂ Corte Vidrio"); ac.add(() -> new Cortes(this, carpetaDe("Vidrio")).pantallaLaminas(1));
        op.add("💰 Cotizar (materiales, taller, transporte, instalación)"); ac.add(() -> new Cotizar(this).abrir());   // v8.7
        op.add("── MÁS ──"); ac.add(() -> { });
        op.add("▶ Aprender (videos para aprender)"); ac.add(() -> Aprender.lista(this));   // v8.9
        op.add("📖 Tutorial general"); ac.add(() -> Tutorial.mostrar(this, Tutorial.GENERAL));
        op.add("📖 Tutorial de cada sección"); ac.add(() -> new AlertDialog.Builder(this).setTitle("📖 ¿De qué sección?").setItems(Tutorial.TITULOS, (d, w) -> Tutorial.mostrar(this, w)).show());
        op.add("⬛⬜ Color de la pantalla (" + (Tema.negro ? "negra" : "blanca") + ")"); ac.add(this::escogerFondo);
        op.add("📁 Carpeta del trabajo: " + proyectoAct() + " (cambiar o crear una nueva)"); ac.add(this::escogerProyecto);
        // v6.7: antes de pasar a otra sección, pregunta si guarda los cambios (el tutorial y el color no cambian de sección)
        new AlertDialog.Builder(this).setTitle("☰ " + VERSION)
                .setItems(op.toArray(new String[0]), (d, w) -> {
                    String t = op.get(w);
                    if (t.startsWith("──")) { menuPrincipal(); return; }
                    if (t.startsWith("📖") || t.startsWith("⬛") || t.startsWith("📁") || t.startsWith("▶")) ac.get(w).run(); else siGuarda(ac.get(w));
                }).show();
    }

    /** v6.5: ⋮ (derecha) = todo lo demás: guardar, librería, archivo, enviar, ayuda, cerrar. */
    void menuMas() {
        List<String> op = new ArrayList<>();
        List<Runnable> ac = new ArrayList<>();
        if (casa != null) {
            op.add("📖 Tutorial de Casa"); ac.add(() -> Tutorial.mostrar(this, Tutorial.CASA));
            op.add("💾 Guardar «" + casa.nombre + "»"); ac.add(() -> { casa.guardar(); aviso("✔ Guardada"); });
            op.add("📚 Librería (abrir, copiar, cambiar nombre, borrar)"); ac.add(() -> siGuarda(() -> { cerrarCasa(); libreria(); }));
            op.add("📋 Lista de operaciones de la casa"); ac.add(() -> casa.operaciones());
            op.add("🖨 PDF carta de la planta"); ac.add(() -> casa.pdf());
            op.add("📥 Abrir archivo de casa (el que le manda Claude)"); ac.add(this::pedirArchivo);
            op.add(textoSonido()); ac.add(this::cambiarSonido);
            op.add("❓ Ayuda"); ac.add(this::ayuda);
            op.add("✕ Cerrar ChpWork"); ac.add(this::cerrarApp);
            new AlertDialog.Builder(this).setTitle("⋮ " + VERSION + " · 🏠 «" + casa.nombre + "»")
                    .setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
            return;
        }
        op.add("📖 Tutorial de esta sección"); ac.add(() -> Tutorial.mostrar(this, seccionActual()));
        op.add("💾 Guardar «" + nombreProyecto + "»"); ac.add(() -> guardarDoc(false));
        op.add("📚 Librería (abrir, copiar, cambiar nombre, borrar)"); ac.add(() -> { quitarInicio(); libreria(); });
        if (!esMontaje()) { op.add(pestana == 0 ? "🧊 Ver la pieza en 3D" : "✏ Ver el boceto"); ac.add(() -> mostrar(pestana == 0 ? 1 : 0)); }
        op.add("📂 Archivo (PDF, PNG, DXF)"); ac.add(this::menuProyecto);
        if (!piezas.isEmpty()) {
            op.add("🖨 Capas: qué sale impreso"); ac.add(this::capasImprimir);
            op.add("🖨 PDF de la vista 3D"); ac.add(() -> imprimir3D(0));
            op.add("🖼 PNG de la vista 3D"); ac.add(() -> imprimir3D(1));
            op.add("📲 Vista 3D por WhatsApp (PNG y PDF)"); ac.add(() -> imprimir3D(2));
        }
        if (esMontaje() && piezas.size() > 1) {
            op.add("🔗 Unir perfiles (forman uno solo)"); ac.add(this::unirPerfiles);
            op.add("✂ Soltar perfiles unidos"); ac.add(this::soltarPerfiles);
        }
        op.add("💬 Enviar el plano por WhatsApp"); ac.add(() -> png2D(true));
        op.add("📋 Lista de corte de este trabajo"); ac.add(this::listaCorte);
        op.add("📊 Medidas y fórmulas"); ac.add(() -> mostrar(2));
        op.add("📥 Abrir archivo de casa (el que le manda Claude)"); ac.add(this::pedirArchivo);
        op.add(textoSonido()); ac.add(this::cambiarSonido);
        op.add("❓ Ayuda"); ac.add(this::ayuda);
        op.add("✕ Cerrar ChpWork"); ac.add(this::cerrarApp);
        new AlertDialog.Builder(this).setTitle("⋮ " + VERSION + " · " + etiquetaModo())
                .setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
    }

    // ---------------- v6.6: grabadora y pantallazo ----------------

    private final List<TextView> botonesRec = new ArrayList<>();
    private final android.os.Handler relojH = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Los dos botones (sirven aquí y en la casa). */
    View[] botonesGrabar() {
        TextView rec = boton("🎥\nREC", 0xFFC62828, this::grabar);
        rec.setTextSize(11);
        botonesRec.add(rec);
        TextView foto = boton("📷\nFOTO", 0xEE37474F, this::foto);
        foto.setTextSize(11);
        return new View[]{rec, foto};
    }

    void grabar() {
        if (Grabadora.grabando) { Grabadora.detener(this); return; }   // ⏹ DETENER: para de una
        Grabadora.conSonido = getPreferences(MODE_PRIVATE).getBoolean("recSonido", false);
        if (Grabadora.conSonido && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 10);
            aviso("Permita el micrófono y toque 🎥 REC otra vez");
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9);
        try {
            android.media.projection.MediaProjectionManager mpm = (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), GRABAR);
            aviso("Toque «Empezar» para grabar " + (Grabadora.conSonido ? "(con sonido)" : "(sin sonido)"));
        } catch (Exception e) { aviso("Este celular no deja grabar la pantalla"); }
    }

    /** v6.7: el video sale sin sonido (pesa poco); aquí se activa el micrófono si lo necesita. */
    private String textoSonido() { return getPreferences(MODE_PRIVATE).getBoolean("recSonido", false) ? "🔊 Video CON sonido (toque para quitarlo)" : "🔇 Video sin sonido (toque para grabar con sonido)"; }

    private void cambiarSonido() {
        boolean n = !getPreferences(MODE_PRIVATE).getBoolean("recSonido", false);
        getPreferences(MODE_PRIVATE).edit().putBoolean("recSonido", n).apply();
        if (n && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 10);
        aviso(n ? "🔊 Los próximos videos llevan sonido (pesan un poco más)" : "🔇 Los próximos videos van sin sonido");
    }

    private void pintarRec() {
        String t;
        if (Grabadora.grabando) {
            long s = (System.currentTimeMillis() - Grabadora.inicio) / 1000;
            t = "⏹ " + s / 60 + ":" + String.format(Locale.US, "%02d", s % 60);
        } else t = "🎥\nREC";
        for (TextView b : botonesRec) { b.setText(t); colorear(b, Grabadora.grabando ? 0xFFB71C1C : 0xFFC62828); }
    }

    private void relojRec() {
        pintarRec();
        relojH.postDelayed(() -> { if (Grabadora.grabando || System.currentTimeMillis() - Grabadora.inicio < 4000) relojRec(); else pintarRec(); }, 1000);
    }

    /** 📷 Pantallazo de lo que se ve en ChpWork. */
    void foto() {
        try {
            View v = getWindow().getDecorView().getRootView();
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0) return;
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(bm));
            String nom = "ChpWork_foto_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + ".png";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
            // v6.9: las fotos se van juntando en su carpeta (no se borran); se mandan desde el chat con el «+»
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork/Fotos");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);
            bm.recycle();
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(bo.toByteArray()); }
            aviso("📷 Foto guardada en Descargas/MiBarra/ChpWork/Fotos");
        } catch (Exception e) { aviso("No se pudo tomar el pantallazo"); }
    }

    /** Ya quedó guardado en el celular; si quiere, se manda de una a Claude. */
    private void listoArchivo(Uri u, String nom, long bytes, boolean video) {
        // v6.9: el video se va derecho a Claude (y además queda guardado en la carpeta)
        String tam = bytes > 0 ? String.format(Locale.US, "%.1f MB", bytes / 1048576.0) : "";
        aviso((video ? "🎥 Video " : "📷 Foto ") + tam + " guardado en Descargas/MiBarra/ChpWork · enviando a Claude…");
        Intent i = new Intent(Intent.ACTION_SEND).setType(video ? "video/mp4" : "image/png").putExtra(Intent.EXTRA_STREAM, u)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(new Intent(i).setPackage("com.anthropic.claude")); }
        catch (Exception e) { try { startActivity(Intent.createChooser(i, "Enviar a Claude")); } catch (Exception ignored) { } }
    }

    private void pedirArchivo() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, ABRIR_ARCHIVO); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); }
    }

    private void ayuda() {
        new AlertDialog.Builder(this).setTitle("❓ Ayuda · " + VERSION).setMessage(
                "☰ (izquierda): crear pieza, lámina, casa, montaje o cortes.\n"
                + "⋮ (derecha): guardar, librería, archivos, WhatsApp, lista de corte, medidas.\n\n"
                + "BOCETO: dibuje con medidas y OK. Cuando la figura cierra sale ⬆ Extruir.\n"
                + "PIEZA: un toque en una cara = boceto en esa cara o color. Doble toque = cambiar el largo o ir al boceto original. 🔩 Agujero = escoja la broca y toque la cara.\n"
                + "DESARROLLO: solo para sacar PDF, PNG, DXF o WhatsApp.\n"
                + "🎥 REC graba la pantalla sin sonido; en ⋮ se activa el sonido (toque otra vez para detener). 📷 FOTO toma el pantallazo. Los dos ofrecen «Enviar a Claude».\n"
                + "💾 Al cambiar de sección o salir pregunta «¿Guardar cambios?». ♻ Cada 2 minutos guarda una copia de recuperación aparte (las 3 últimas).\n"
                + "🟩 PIEZA (en el boceto): vuelve a la pieza sin borrar nada. ↶ Atrás solo deshace en el boceto donde está.\n"
                + "🩺 DOCTOR: si la figura no cierra, muestra dónde y la arregla.\n"
                + "CASA: ✚ Cuarto, 🚪 Puerta, 🪟 Ventana, 🧱 Muro suelto; toque una cota para cambiarla.")
                .setPositiveButton("Entendido", null).show();
    }

    /** Documento nuevo: se guarda el que estaba, se pide el nombre y se empieza vacío. */
    private void nuevoDoc(String m) {
        List<String> ya = nombresLib();
        int n = 1;
        String base = PIEZA.equals(m) ? "T" : LAMINA.equals(m) ? (aluDoc ? "A" : "L") : CASA.equals(m) ? "Casa " : "Montaje ";
        while (ya.contains(base + n)) n++;
        EditText e = campoTexto(base + n, "nombre");
        new AlertDialog.Builder(this).setTitle(icono(m) + " Nombre de la " + (MONTAJE.equals(m) ? "nuevo montaje" : CASA.equals(m) ? "casa" : LAMINA.equals(m) ? "lámina" : "pieza"))
                .setView(e)
                .setPositiveButton("Crear", (d, w) -> {
                    String nom = limpio(Teclado.tx(e));
                    if (nom.isEmpty() || nom.startsWith("_")) { aviso("Escriba un nombre"); return; }
                    if (nombresLib().contains(nom)) { aviso("Ya hay uno que se llama «" + nom + "» en la librería"); return; }
                    if (MONTAJE.equals(m) || CASA.equals(m)) { crearDoc(m, nom, 0); return; }
                    // v6.2: como Inventor, primero se escoge el plano del boceto; así la pieza llega parada o acostada al montaje
                    // v8.0: siempre en el piso XY, como AutoCAD; hacia dónde sale se escoge al extruir
                    crearDoc(m, nom, 0);
                }).setNegativeButton("Cancelar", null).show();
    }

    /** v6.2: arma el documento nuevo con el boceto en el plano escogido (0 = XY, 1 = XZ, 2 = YZ). */
    private void crearDoc(String m, String nom, int plano) {
                    boceto.minimoEncuadre = 500;
                    atras.clear(); adelante.clear();
                    piezas.clear(); medidas.filas.clear(); refs.clear();
                    origen();   // v8.2: los 3 planos y los 3 ejes del origen (ocultos)
                    hojas.clear(); hojas.add(Hoja.nueva(1, plano)); hoja = hojas.get(0); boceto.b = hoja.b; boceto.anclarAuto = true; boceto.limpiarSeleccion();
                    escogida = -1;
                    nombreProyecto = nom;
                    murosDxf = -1;
                    modo = m;
                    if (!MONTAJE.equals(m)) volverA = "";
                    aplicarModo();
                    guardadoTxt = huella();   // v7.9: el archivo solo se crea cuando usted guarda (nada de archivos vacíos)
                    if (MONTAJE.equals(m)) {
                        mostrar(1);
                        vista.encuadrar();
                        recalcular();
                        // v7.6: el montaje arranca sin piso (el piso se hace en Casa)
                    } else {
                        mostrar(0);
                        boceto.encuadrar();
                        recalcular();
                        grupo2D(G_DIBUJAR);
                        if (dxfNuevo && dxfPendiente != null) { String t = dxfPendiente; dxfPendiente = null; dxfTexto(t); return; }   // v9.9
                        if (dxfNuevo) { pedirDxf(); return; }
                        if (LAMINA.equals(m)) { boceto.post(this::laminaRapida); return; }   // v7.4: ancho, alto y calibre de una vez
                        aviso(CASA.equals(m) ? "✏ Dibuje la planta de las paredes (con su grueso) y toque ✓ Listo"
                                : "✏ " + hoja.plano + ": dibuje el perfil desde el 0,0 y toque ✓ Listo para extruirlo");
                    }
    }

    // ---------------- v7.5: ⬜ TUBO de una vez (hierro con calibre, aluminio con espesor) ----------------

    static final String[] CAL_TUBO = {"Cal 20", "Cal 18", "Cal 16", "Cal 14", "Cal 12", "Macizo"};
    static final double[] CAL_TUBO_MM = {0.9, 1.2, 1.5, 1.9, 2.5};
    private int ultForma = 0, ultCal = 1;
    private String ultAn = "38", ultAl = "38", ultEsp = "1.2", ultLargo = "1000";

    /** ⬜ TUBO: forma, medidas (mm o pulgadas), calibre o espesor y largo; sale el tubo hueco con su boceto acotado y su peso. */
    private void tuboRapido() {
        if (hoja == null || hoja.pieza >= 0) { aviso("TUBO: solo en el boceto principal de un perfil nuevo"); return; }
        if (!boceto.b.vacio()) {
            new AlertDialog.Builder(this).setTitle("⬜ Tubo")
                    .setMessage("El tubo se arma en un boceto vacío.\nAbra ☰ → Perfil " + matDoc + " (nuevo) y toque TUBE · Tubo.")
                    .setPositiveButton("Entendido", null).show();
            return;
        }
        final boolean hierro = !"Aluminio".equals(matDoc) && !"Madera".equals(matDoc);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Forma"));
        final int[] forma = {ultForma};
        TextView tAn = etiqueta(""), tAl = etiqueta("Alto (mm o pulgadas)");
        EditText an = campoTexto(ultAn, "mm");
        EditText al = campoTexto(ultAl, "mm");
        Runnable verForma = () -> {
            tAn.setText(forma[0] == 2 ? "Diámetro (mm o pulgadas)" : forma[0] == 0 ? "Lado (mm o pulgadas)" : "Ancho (mm o pulgadas)");
            int v = forma[0] == 1 ? View.VISIBLE : View.GONE;
            tAl.setVisibility(v);
            al.setVisibility(v);
        };
        grupoBotones(l, new String[]{"Cuadrado", "Rectangular", "Redondo"}, forma, 3, verForma);
        l.addView(tAn);
        l.addView(an);
        l.addView(tAl);
        l.addView(al);
        final int[] cal = {ultCal};
        final int[] maz = {0};
        EditText esp = campoTexto(ultEsp, "mm");
        if (hierro) {
            l.addView(etiqueta("Calibre (20 = 0,9 · 18 = 1,2 · 16 = 1,5 · 14 = 1,9 · 12 = 2,5 mm)"));
            grupoBotones(l, CAL_TUBO, cal, 3, null);
        } else {
            l.addView(etiqueta("Espesor de la pared (mm)"));
            l.addView(esp);
            grupoBotones(l, new String[]{"Hueco", "Macizo"}, maz, 2, null);
        }
        l.addView(etiqueta("Largo del tubo (mm o fórmula)"));
        EditText lg = campoTexto(ultLargo, "mm");
        l.addView(lg);
        verForma.run();
        new AlertDialog.Builder(this).setTitle("⬜ Tubo de " + ("Hierro".equals(matDoc) || hierro ? "hierro" : matDoc.toLowerCase(Locale.ROOT)))
                .setView(l)
                .setPositiveButton("⬆ Hacer el tubo", (d, w) -> {
                    ultForma = forma[0];
                    Double va = valorDe(Teclado.tx(an));
                    Double vb = forma[0] == 1 ? valorDe(Teclado.tx(al)) : va;
                    if (va == null || vb == null || va <= 0 || vb <= 0) { aviso("Revise las medidas del tubo"); return; }
                    boolean macizo = hierro ? cal[0] == CAL_TUBO.length - 1 : maz[0] == 1;
                    double t;
                    String txtT;
                    if (hierro) {
                        ultCal = cal[0];
                        t = macizo ? 0 : CAL_TUBO_MM[cal[0]];
                        txtT = Formula.n(t);
                    } else {
                        txtT = Teclado.tx(esp).trim();
                        Double ve = valorDe(txtT);
                        t = macizo ? 0 : (ve == null ? 0 : ve);
                        if (!macizo && t <= 0) { aviso("Escriba el espesor de la pared"); return; }
                        ultEsp = txtT;
                    }
                    if (!macizo && t * 2 >= Math.min(va, vb)) { aviso("La pared es muy gruesa para ese tubo"); return; }
                    ultAn = Teclado.tx(an).trim();
                    if (forma[0] == 1) ultAl = Teclado.tx(al).trim();
                    String largoTxt = Teclado.tx(lg).trim();
                    ultLargo = largoTxt;
                    hacerTubo(forma[0], va, vb, macizo, t, txtT, hierro ? CAL_TUBO[cal[0]] : null, largoTxt);
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void hacerTubo(int forma, double an, double al, boolean macizo, double t, String txtT, String calibre, String largoTxt) {
        antes();
        Boceto bb = boceto.b;
        String fa = Pieza.n((float) an), fb = Pieza.n((float) al);
        if (forma == 2) {
            Boceto.Punto c = bb.punto(0, 0);
            Boceto.Ent e = bb.ent(Boceto.CIRCULO);
            e.a = c.id; e.r = an / 2;
            bb.restriccion(Boceto.C_DIAM, e.id, -1, -1, -1, fa);
            if (!macizo) {
                Boceto.Ent e2 = bb.ent(Boceto.CIRCULO);
                e2.a = c.id; e2.r = an / 2 - t;
                bb.restriccion(Boceto.C_DIAM, e2.id, -1, -1, -1, Formula.n(an - 2 * t));
            }
        } else {
            boceto.rectCentrado(an, al, fa, fb);
            if (!macizo) {
                int lin = -1;
                for (Boceto.Ent e : bb.ents) if (e.tipo == Boceto.LINEA) { lin = e.id; break; }
                String err = lin < 0 ? "No se pudo armar el rectángulo" : Editar2D.paredAdentro(bb, lin, t);
                if (err != null) { aviso("TUBO: " + err); recalcular(); return; }
                String nom = null;
                for (int i = 1; i < 999; i++) if (medidas.buscar("E" + i) == null) { nom = "E" + i; break; }
                if (nom != null) medidas.filas.add(new Medidas.Fila(nom, txtT));
                for (int[] par : Editar2D.ultimosPares) {
                    Boceto.Ent ln = bb.entPorId(par[0]);
                    if (ln == null) continue;
                    Boceto.Restr r = new Boceto.Restr();
                    r.tipo = Boceto.C_PL;
                    r.e1 = par[1];
                    r.p1 = ln.a;
                    r.formula = nom != null ? nom : txtT;
                    bb.restr.add(r);
                }
            }
        }
        recalcular();
        // la figura de afuera con su hueco
        List<double[][]> pols = new ArrayList<>();
        List<List<Integer>> ls = Editar2D.figuras(bb, pols);
        int ext = -1;
        for (int i = 0; i < ls.size(); i++) {
            if (pols.get(i) == null) continue;
            if (ext < 0 || Editar2D.areaPol(pols.get(i)) > Editar2D.areaPol(pols.get(ext))) ext = i;
        }
        if (ext < 0) { aviso("TUBO: no se pudo armar la figura. Dibújela con RECTANG y WALL"); return; }
        Editar2D.Figura f = new Editar2D.Figura();
        f.borde = ls.get(ext);
        f.pol = pols.get(ext);
        for (int i = 0; i < ls.size(); i++) {
            if (i == ext || pols.get(i) == null) continue;
            f.huecos.add(ls.get(i));
            f.polHuecos.add(pols.get(i));
        }
        String ref;
        if (macizo) ref = forma == 2 ? "Barra redonda Ø" + fa : forma == 0 ? "Barra cuadrada " + fa + "×" + fa : "Barra " + fa + "×" + fb;
        else ref = (forma == 2 ? "Tubo redondo Ø" + fa : forma == 0 ? "Tubo cuadrado " + fa + "×" + fa : "Tubo rectangular " + fa + "×" + fb)
                + (calibre != null ? " " + calibre : " e=" + Pieza.n((float) t));
        Pieza p = nuevaPlaca(hoja, f, nombreProyecto, false, false, 0, 0, largoTxt, false);
        p.ref = ref;
        escogida = p.id;
        boceto.ponerModo(VistaBoceto.VER);
        herrActiva = "Ver";
        mostrar(1);
        vista.encuadrar();
        recalcular();
        respaldo();
        aviso("✔ " + ref + " · " + Pieza.n(p.largo) + " mm · ⚖ ≈ " + Pieza.kg(p.pesoKg()) + ". Toque el árbol para cambiar el largo o el boceto");
    }

    /** v7.4: lámina o Alucobond nueva: ancho, alto y calibre (o 4/6 mm) en un solo cuadro, y sale de una vez en 3D. */
    private void laminaRapida() {
        final boolean alu = esAlu();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Ancho (mm)"));
        EditText an = campoTexto("1000", "");
        l.addView(an);
        l.addView(etiqueta("Alto (mm)"));
        EditText al = campoTexto("500", "");
        l.addView(al);
        final int[] cal = {3}, gA = {0};
        if (alu) {
            l.addView(etiqueta("Espesor del panel (aluminio 0,6 + plástico + aluminio 0,6)"));
            grupoBotones(l, new String[]{"4 mm", "6 mm"}, gA, 2, null);
        } else {
            l.addView(etiqueta("Calibre"));
            grupoBotones(l, Lamina.CALIBRES, cal, 3, null);
        }
        new AlertDialog.Builder(this).setTitle(alu ? "▦ Alucobond nuevo" : "📐 Lámina nueva")
                .setView(l)
                .setPositiveButton("✓ Hacer", (d, w) -> {
                    Double va = valorDe(Teclado.tx(an)), vh = valorDe(Teclado.tx(al));
                    if (va == null || vh == null || va <= 0 || vh <= 0) { aviso("Revise el ancho y el alto"); laminaRapida(); return; }
                    antes();
                    boceto.rectCentrado(va, vh, Pieza.n((float) (double) va), Pieza.n((float) (double) vh));
                    recalcular();
                    List<double[][]> pols = new ArrayList<>();
                    List<List<Integer>> ls = Editar2D.figuras(hoja.b, pols);
                    if (ls.isEmpty() || pols.get(0) == null) { aviso("No se pudo armar el rectángulo. Dibújelo con RECTANG"); return; }
                    Editar2D.Figura f = new Editar2D.Figura();
                    f.borde = ls.get(0);
                    f.pol = pols.get(0);
                    Pieza p = nuevaPlaca(hoja, f, nombreProyecto, true, alu, cal[0], gA[0], null, false);
                    escogida = p.id;
                    boceto.ponerModo(VistaBoceto.VER);
                    herrActiva = "Ver";
                    mostrar(1);
                    vista.encuadrar();
                    recalcular();
                    respaldo();
                    aviso("✔ " + p.nombre() + " " + Pieza.n((float) (double) va) + " × " + Pieza.n((float) (double) vh) + " (" + p.cal + "). Toque " + (alu ? "↪ Ruteo" : "↪ Doblez") + " en una arista");
                })
                .setNegativeButton("Dibujar yo", (d, w) -> aviso("✏ Dibuje la cara de la lámina y toque ✓ Listo"))
                .show();
    }

    /** v7.4: el piso del montaje: 12 000 × 8 000 y 100 de grueso, hacia abajo (lo de encima se para en el 0). Se cambia en el árbol y se puede copiar. */
    private void crearPiso() {
        if (hoja == null) return;
        boceto.b = hoja.b;
        hoja.nombre = "Boceto piso";
        boceto.rectCentrado(12000, 8000, "12000", "8000");
        recalcular();
        List<double[][]> pols = new ArrayList<>();
        List<List<Integer>> ls = Editar2D.figuras(hoja.b, pols);
        if (ls.isEmpty() || pols.get(0) == null) { aviso("🧩 Montaje vacío. Toque 📥 Insertar para traer piezas de la librería"); return; }
        Editar2D.Figura f = new Editar2D.Figura();
        f.borde = ls.get(0);
        f.pol = pols.get(0);
        Pieza p = nuevaPlaca(hoja, f, "Piso 1", false, false, 0, 0, "100", true);
        p.mat = "Piso";   // v7.5: el piso no suma peso
        p.fija = true;
        escogida = -1;
        mostrar(1);
        vista.encuadrar();
        recalcular();
        guardarDoc(true);
        aviso("🧩 Montaje con Piso 1 (12 000 × 8 000 × 100). Cámbielo en el árbol; ⧉ Copiar para más pisos; 🖨 para que no salga al imprimir");
    }

    /** v8.0: ZOOM como AutoCAD en el 3D. */
    private void zoom3D() {
        new AlertDialog.Builder(this).setTitle("🔍 ZOOM")
                .setItems(new String[]{"⛶ Extents · todo en pantalla", "➕ In · acercar al doble", "➖ Out · alejar a la mitad", "↩ Previous · como estaba antes"}, (d, w) -> {
                    if (w == 0) vista.encuadrar();
                    else if (w == 1) vista.zoomPor(2f);
                    else if (w == 2) vista.zoomPor(0.5f);
                    else vista.zoomAnterior();
                }).show();
    }

    /** v8.0: el punto amarillo de giro solo aparece cuando usted lo pone. */
    private void puntoGiro() {
        if (vista.tienePivote()) {
            vista.quitarPivote();
            aviso("📍 Punto de giro quitado: la vista gira alrededor del centro");
            return;
        }
        vista.ponerGiro = true;
        aviso("📍 Toque el sitio de la pieza donde quiere el punto de giro (esquina o mitad de arista)");
    }

    /** Los botones del 3D cambian según el documento. */
    private void aplicarModo() {
        if (vista == null || cajaAcciones == null) return;
        vista.version = VERSION + " · " + etiquetaModo();
        filaModos.setVisibility(esMontaje() ? View.VISIBLE : View.GONE);
        if (!esMontaje()) modo3D(Vista3D.CORRER);
        cajaAcciones.removeAllViews();
        List<Object[]> b = new ArrayList<>();
        if (esMontaje()) {
            b.add(new Object[]{"💾\nGUARDAR", 0xFF2E7D32, (Runnable) () -> guardarDoc(false)});   // v8.0
            b.add(new Object[]{"📥\nINSERT", 0xFF00897B, (Runnable) this::insertar});
            b.add(new Object[]{"🔗\nCONSTRAIN", 0xFF00897B, (Runnable) this::amarrar3D});
            b.add(new Object[]{"⬆\nSOBRE XY", 0xFF00897B, (Runnable) this::sobreXY});   // v8.2
            b.add(new Object[]{"⊕\nCENTRAR", 0xFF00897B, (Runnable) this::centrarSobre});   // v8.4
            b.add(new Object[]{"⟳\nROTATE", 0xFF6A1B9A, (Runnable) this::rotar});
            b.add(new Object[]{"✥\nMOVE", 0xFF5E35B1, (Runnable) () -> panelTransformar(0)});   // v8.6: por vista, con medida
            b.add(new Object[]{"⧉\nCOPY", 0xFF5E35B1, (Runnable) () -> panelTransformar(1)});
            b.add(new Object[]{"⇋\nMIRROR", 0xFF5E35B1, (Runnable) this::espejo});
            b.add(new Object[]{"▦\nARRAY", 0xFF5E35B1, (Runnable) () -> panelTransformar(2)});
            b.add(new Object[]{"🖨\nPLANO", 0xFF263238, (Runnable) this::abrirPlano});   // v8.6: hoja carta con vistas y detalles
            b.add(new Object[]{"✏\nOPEN PART", 0xFF1E88E5, (Runnable) this::abrirPiezaDeMontaje});
            b.add(new Object[]{"📏\nREFERENCE", 0xFF1565C0, (Runnable) this::referencias});
            b.add(new Object[]{"⌫\nERASE", 0xFFB71C1C, (Runnable) this::borrar3D});
            b.add(new Object[]{"🔍\nZOOM", 0xFF1565C0, (Runnable) this::zoom3D});
            b.add(new Object[]{"📍\nPUNTO GIRO", 0xFFF9A825, (Runnable) this::puntoGiro});
            b.add(new Object[]{"↶\nUNDO", 0xFF455A64, (Runnable) this::deshacer});
            b.add(new Object[]{"↷\nREDO", 0xFF455A64, (Runnable) this::rehacer});
        } else {
            b.add(new Object[]{"💾\nGUARDAR", 0xFF2E7D32, (Runnable) () -> guardarDoc(false)});   // v8.0: bien a la vista
            b.add(new Object[]{"✏\nSKETCH", 0xFF1565C0, (Runnable) this::arreglarBoceto});
            b.add(new Object[]{"🟩\nPART", 0xFF2E7D32, (Runnable) this::arreglarExtrusion});
            if (LAMINA.equals(modo)) {
                b.add(new Object[]{esAlu() ? "↪\nROUTE" : "↪\nBEND", 0xFF546E7A, (Runnable) () -> conLamina(this::pedirBorde)});
                b.add(new Object[]{"📄\nFLAT", 0xFF546E7A, (Runnable) this::desarrollo});
            }
            if (CASA.equals(modo)) b.add(new Object[]{"🧱\nBRICKS", 0xFF6D4C41, (Runnable) this::faroles});
            if (PIEZA.equals(modo) || LAMINA.equals(modo)) b.add(new Object[]{"🔩\nHOLE", 0xFF546E7A, (Runnable) this::agujero});
            if (PIEZA.equals(modo)) b.add(new Object[]{"✂\nCUT", 0xFFC62828, (Runnable) this::cortar3D});
            if (PIEZA.equals(modo) || LAMINA.equals(modo)) b.add(new Object[]{"⁙\nPATTERN", 0xFF6A1B9A, (Runnable) this::patron3D});
            b.add(new Object[]{"🔍\nZOOM", 0xFF1565C0, (Runnable) this::zoom3D});
            b.add(new Object[]{"📍\nPUNTO GIRO", 0xFFF9A825, (Runnable) this::puntoGiro});
            b.add(new Object[]{"↶\nUNDO", 0xFF455A64, (Runnable) this::deshacer});
            b.add(new Object[]{"↷\nREDO", 0xFF455A64, (Runnable) this::rehacer});
            if (!volverA.isEmpty()) b.add(new Object[]{"⬅\nASSEMBLY", 0xFF00897B, (Runnable) this::volverAlMontaje});
        }
        // filas de 3 o 4, sin huecos
        int n = b.size(), filas = (n + 3) / 4, i = 0;
        for (int f = 0; f < filas; f++) {
            int enEsta = (n - i) / (filas - f) + ((n - i) % (filas - f) > 0 ? 1 : 0);
            LinearLayout fila = new LinearLayout(this);
            for (int k = 0; k < enEsta && i < n; k++, i++) {
                Object[] o = b.get(i);
                Runnable r = (Runnable) o[2];
                fila.addView(boton((String) o[0], (Integer) o[1], r), peso());
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
            lp.topMargin = dp(4);
            cajaAcciones.addView(fila, lp);
        }
        pintarCabeza();
        vista.invalidate();
    }

    /** La pieza principal del documento (la primera que salió del boceto). */
    private Pieza piezaPrincipal() {
        for (Pieza p : piezas) if (p.tipo == Pieza.PLACA && p.hoja >= 0) return p;
        return piezas.isEmpty() ? null : piezas.get(0);
    }

    private void arreglarBoceto() {
        Pieza p = piezaPrincipal();
        Hoja h = p != null ? porHoja(p.hoja) : null;
        if (h == null) h = hoja;
        abrirHoja(h);
        aviso("✏ Arregle el boceto y toque ✓ Listo: la pieza cambia sola");
    }

    /** Cambiar el largo de la extrusión (o el calibre de la lámina, o la altura de la casa) y hacia qué lado sale. */
    private void arreglarExtrusion() {
        Pieza p = piezaPrincipal();
        if (p == null) { aviso("Primero haga el boceto y toque ✓ Listo"); return; }
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] cal = {Math.max(0, Arrays.asList(Lamina.CALIBRES).indexOf(p.cal))};
        final int[] lado = {p.alReves ? 1 : 0};
        EditText g = campoTexto(p.f.containsKey("largo") ? p.f.get("largo") : Pieza.n(p.largo), "mm o fórmula");
        if (p.lamina) {
            l.addView(etiqueta("Calibre"));
            grupoBotones(l, Lamina.CALIBRES, cal, 3, null);
        } else {
            l.addView(etiqueta(CASA.equals(modo) ? "Altura de las paredes (mm o fórmula)" : "Largo de la extrusión (mm o fórmula)"));
            l.addView(g);
        }
        l.addView(etiqueta("Hacia dónde sale del boceto"));
        grupoBotones(l, new String[]{"⬆ Para arriba", "⬇ Para abajo"}, lado, 2, null);
        new AlertDialog.Builder(this).setTitle("⬆ Extrusión de " + p.nombre()).setView(l)
                .setPositiveButton("Cambiar", (d, w) -> {
                    antes();
                    if (p.lamina) { p.cal = Lamina.CALIBRES[cal[0]]; p.largo = Lamina.GRUESOS[cal[0]]; }
                    else { leerCampo(p, "largo", Teclado.tx(g)); if (p.largo <= 0) p.largo = 6; }
                    p.alReves = lado[0] == 1;
                    vista.encuadrar();
                    recalcular();
                    respaldo();
                    aviso("✔ " + p.nombre() + ": " + Pieza.n(p.largo) + " mm. Al guardar, los montajes que la usan cambian al abrirlos");
                }).setNegativeButton("Cancelar", null).show();
    }

    // ---------------- 📚 Librería ----------------

    private void libreria() {
        List<String> ns = nombresLib();
        if (ns.isEmpty()) { aviso("La librería está vacía: haga una pieza en ☰ → 🟩 Pieza de acero nueva"); return; }
        String[] it = new String[ns.size()];
        for (int i = 0; i < it.length; i++) it[i] = icono(modoDe(ns.get(i))) + " " + ns.get(i) + (ns.get(i).equals(nombreProyecto) ? "  (abierto)" : "");
        new AlertDialog.Builder(this).setTitle("📚 Proyecto «" + proyectoAct() + "» · todas sus carpetas").setItems(it, (d, w) -> {
            String n = ns.get(w);
            new AlertDialog.Builder(this).setTitle(icono(modoDe(n)) + " " + n)
                    .setItems(new String[]{"📂 Abrir", "⧉ Copiar (con otro nombre)", "✎ Cambiar el nombre", "🗑 Borrar"}, (d2, w2) -> {
                        if (w2 == 0) { if (n.equals(nombreProyecto)) { aviso("Ya está abierto"); return; } siGuarda(() -> { volverA = ""; abrirDoc(n, false); }); }
                        else if (w2 == 1 || w2 == 2) {
                            EditText e = campoTexto(w2 == 1 ? siguienteNombre(n) : n, "nombre");
                            new AlertDialog.Builder(this).setTitle(w2 == 1 ? "⧉ Nombre de la copia" : "✎ Nombre nuevo").setView(e)
                                    .setPositiveButton("Listo", (d3, w3) -> copiarDoc(n, limpio(Teclado.tx(e)), w2 == 2))
                                    .setNegativeButton("Cancelar", null).show();
                        } else new AlertDialog.Builder(this).setMessage("¿Borrar «" + n + "» de la librería para siempre?\n\nLos montajes que la usan se quedan con la forma que tiene ahora.")
                                .setPositiveButton("🗑 Borrar", (d3, w3) -> {
                                    if (n.equals(nombreProyecto)) { aviso("Está abierto: abra otro primero"); return; }
                                    archivoDoc(n).delete();
                                    aviso("Borrado «" + n + "»");
                                }).setNegativeButton("Cancelar", null).show();
                    }).show();
        }).setNegativeButton("Cerrar", null).show();
    }

    /** T1 → T2, «Base» → «Base 2»… el primero que no exista. */
    private String siguienteNombre(String n) {
        List<String> ya = nombresLib();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*?)(\\d+)$").matcher(n);
        String base = m.matches() ? m.group(1) : n + " ";
        int k = m.matches() ? Integer.parseInt(m.group(2)) + 1 : 2;
        while (ya.contains(base + k)) k++;
        return base + k;
    }

    private void copiarDoc(String de, String a, boolean mover) {
        if (a.isEmpty() || a.startsWith("_")) { aviso("Escriba un nombre"); return; }
        if (a.equals(de)) return;
        if (nombresLib().contains(a)) { aviso("Ya existe «" + a + "»"); return; }
        try {
            JSONObject o = leerDoc(de);
            if (o == null) return;
            o.put("nombre", a);
            JSONArray ps = o.optJSONArray("piezas");
            if (ps != null) for (int i = 0; i < ps.length(); i++) {
                JSONObject x = ps.optJSONObject(i);
                if (x != null && de.equals(x.optString("tit", ""))) x.put("tit", a);
            }
            File origen = archivoDoc(de);
            try (FileWriter w = new FileWriter(new File(origen.getParentFile(), limpio(a) + ".json"))) { w.write(o.toString()); }
            if (mover) {
                origen.delete();
                if (de.equals(nombreProyecto)) { nombreProyecto = a; Pieza p = piezaPrincipal(); if (p != null && de.equals(p.titulo)) p.titulo = a; guardarDoc(true); aplicarModo(); }
                aviso("✔ Ahora se llama «" + a + "». Ojo: los montajes que la usaban la buscan con el nombre viejo");
            } else aviso("✔ Copia «" + a + "» en la librería. Ábrala y cámbiele lo que necesite");
        } catch (Exception e) { aviso("No se pudo"); }
    }

    // ---------------- 🧩 Montaje: piezas que vienen de la librería ----------------

    /** La forma (no el sitio) de la pieza de la librería. */
    private static void copiarForma(Pieza src, Pieza dst) {
        dst.tipo = src.tipo; dst.medida = src.medida; dst.a = src.a; dst.b = src.b; dst.t = src.t; dst.calibre = src.calibre;
        dst.largo = src.largo; dst.contorno = src.contorno; dst.alReves = src.alReves;
        dst.agujeros.clear(); dst.agujeros.addAll(src.agujeros);
        dst.huecos.clear();
        for (Pieza.Hueco h : src.huecos) { h.hoja = -1; h.ents = new ArrayList<>(); dst.huecos.add(h); }
        dst.cortes.clear();
        for (Pieza.Corte c : src.cortes) { c.hoja = -1; c.ents = new ArrayList<>(); dst.cortes.add(c); }
        dst.lamina = src.lamina; dst.alucobond = src.alucobond; dst.cal = src.cal; dst.radio = src.radio; dst.kFactor = src.kFactor;
        dst.dobleces = src.dobleces;
        dst.corteIni = src.corteIni; dst.corteFin = src.corteFin; dst.ciS = src.ciS; dst.ciU = src.ciU; dst.cfS = src.cfS; dst.cfU = src.cfU;
        dst.hoja = -1;
        dst.entsContorno = new ArrayList<>();
        dst.entsAgujeros.clear();
        dst.f.remove("largo");
    }

    private Pieza principalDe(JSONObject o) {
        JSONArray a = o == null ? null : o.optJSONArray("piezas");
        if (a == null || a.length() == 0) return null;
        Pieza mejor = null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            Pieza p = Pieza.deJson(x);
            if (mejor == null || (p.tipo == Pieza.PLACA && p.hoja >= 0 && !(mejor.tipo == Pieza.PLACA && mejor.hoja >= 0))) mejor = p;
        }
        return mejor;
    }

    /** Al abrir un montaje, cada pieza toma la forma que tiene hoy en la librería. */
    private void refrescarInstancias() {
        Map<String, Pieza> cache = new HashMap<>();
        List<String> faltan = new ArrayList<>();
        for (Pieza p : piezas) {
            if (p.lib == null || p.lib.isEmpty()) continue;
            if (!cache.containsKey(p.lib)) cache.put(p.lib, principalDe(leerDoc(p.lib)));
            Pieza src = cache.get(p.lib);
            if (src == null) { if (!faltan.contains(p.lib)) faltan.add(p.lib); continue; }
            copiarForma(src, p);
        }
        if (!faltan.isEmpty()) aviso("⚠ No están en la librería: " + String.join(", ", faltan) + " (se quedan como estaban)");
    }

    private void insertar() {
        new AlertDialog.Builder(this).setTitle("📥 Insertar en el montaje")
                .setItems(new String[]{"📚 Una pieza de la librería", "🟩 Un tubo del catálogo"}, (d, w) -> {
                    if (w == 1) { editar(null); return; }
                    List<String> ns = new ArrayList<>();
                    for (String n : nombresLib()) { String m = modoDe(n); if (!MONTAJE.equals(m) || !n.equals(nombreProyecto)) ns.add(n); }   // v8.2: también montajes (ej. un techo)
                    if (ns.isEmpty()) { aviso("La librería no tiene piezas: haga una en ☰ → 🟩 Pieza de acero nueva"); return; }
                    String[] it = new String[ns.size()];
                    for (int i = 0; i < it.length; i++) it[i] = icono(modoDe(ns.get(i))) + " " + ns.get(i);
                    new AlertDialog.Builder(this).setTitle("📚 ¿Cuál pieza?").setItems(it, (d2, w2) -> insertarDeLib(ns.get(w2))).show();
                }).show();
    }

    private int instancias(String lib) {
        int k = 0;
        for (Pieza p : piezas) if (lib.equals(p.lib)) k++;
        return k;
    }

    private void insertarDeLib(String lib) {
        if (MONTAJE.equals(modoDe(lib))) { insertarMontaje(lib); return; }   // v8.2
        JSONObject docLib = leerDoc(lib);
        Pieza src = principalDe(docLib);
        if (src == null) { aviso("«" + lib + "» todavía no tiene pieza: ábrala y toque ✓ Listo en su boceto"); return; }
        antes();
        Pieza p = src.copia(nuevoId());
        if (p == null) return;
        copiarForma(src, p);
        if ((p.mat == null || p.mat.isEmpty()) && docLib != null) p.mat = docLib.optString("mat", "");   // v7.5: para el peso
        p.lib = lib;
        p.titulo = lib + ":" + (instancias(lib) + 1);
        p.padre = -1; p.fija = piezas.isEmpty();
        p.oculta = false;
        piezas.add(p);
        subirSiBaja(p);   // v8.2: llega parada en el plano XY, nunca por debajo
        escogida = p.id;
        vista.encuadrar();
        recalcular();
        aviso("✔ " + p.titulo + " en el montaje" + (p.fija ? " (la primera queda 📌 fija, como en Inventor)" : ": muévala o amárrela"));
    }

    /** ✏ Abrir la pieza de la librería para cambiarla; luego ⬅ vuelve al montaje. */
    private void abrirPiezaDeMontaje() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero la pieza que quiere abrir"); return; }
        if (p.lib == null || p.lib.isEmpty()) { editar(p); return; }
        String m = nombreProyecto;
        siGuarda(() -> {
        abrirDoc(p.lib, true);
        volverA = m;
        aplicarModo();
        aviso("✏ " + p.lib + " abierta. Lo que cambie aquí cambia en todos los montajes. ☰ → ⬅ para volver");
        });
    }

    private void volverAlMontaje() {
        if (volverA.isEmpty()) return;
        String m = volverA;
        siGuarda(() -> { volverA = ""; abrirDoc(m, false); });
    }

    /** Versión 6: el proyecto viejo (todo junto) se vuelve un montaje; cada pieza de boceto pasa a la librería. */
    private void migrar() {
        modoFalta = false;
        if (piezas.isEmpty() && hojas.size() <= 1 && (hoja == null || hoja.b.vacio())) { modo = PIEZA; return; }
        modo = MONTAJE;
        List<String> ya = nombresLib();
        if ("Sin nombre".equals(nombreProyecto) || nombreProyecto.isEmpty()) {
            int n = 1;
            while (ya.contains("Montaje " + n)) n++;
            nombreProyecto = "Montaje " + n;
        }
        int pasadas = 0;
        for (Pieza p : piezas) {
            if (p.tipo != Pieza.PLACA || p.hoja < 0) continue;
            Hoja h = porHoja(p.hoja);
            if (h == null) continue;
            String nom = limpio(p.nombre());
            while (nombresLib().contains(nom)) nom = siguienteNombre(nom);
            try {
                JSONObject o = new JSONObject();
                o.put("v", 6);
                o.put("modo", p.lamina ? LAMINA : PIEZA);
                o.put("nombre", nom);
                Pieza c = p.copia(1);
                c.titulo = nom; c.padre = -1; c.cara = 0; c.fija = false;
                JSONArray pa = new JSONArray();
                pa.put(c.json());
                o.put("piezas", pa);
                o.put("medidas", medidas.json());
                JSONArray hs = new JSONArray();
                hs.put(h.json());
                o.put("bocetos", hs);
                o.put("hojaAct", h.id);
                try (FileWriter w = new FileWriter(new File(carpetaDe(p.lamina ? (p.alucobond ? "Alucobond" : "Lamina") : matDoc), nom + ".json"))) { w.write(o.toString()); }
                p.lib = nom;
                p.titulo = nom + ":1";
                p.hoja = -1;
                p.entsContorno = new ArrayList<>();
                p.entsAgujeros.clear();
                pasadas++;
            } catch (Exception ignored) { }
        }
        hojas.clear();
        hojas.add(Hoja.nueva(1, 0));
        hoja = hojas.get(0);
        boceto.b = hoja.b;
        guardarDoc(true);
        if (pasadas > 0) aviso("✔ Su trabajo quedó como «" + nombreProyecto + "»; " + pasadas + (pasadas == 1 ? " pieza pasó" : " piezas pasaron") + " a la librería");
    }

    // =====================================================================
    //                         VERSIÓN 6.1
    // =====================================================================

    /** Tocar una cara (sin comando): la barrita de la cara, como en Inventor. */
    private void menuCara(int pieza, float[] nrm, float[] q, float[][] pts) {
        Pieza p = porId(pieza);
        if (p == null || barra3D.getVisibility() == View.VISIBLE) return;   // v6.2: si hay otra cosa abierta (doblez, amarre), la cara no estorba
        if (vista.pideToque != null || vista.pideCara != null) return;
        panel("Cara de " + p.nombre());
        LinearLayout f = filaPanel();
        // v6.5: un toque = boceto en esta cara o color (el boceto inicial y el largo van con doble toque)
        if (agujeroDiam > 0 && !esMontaje()) { double dd = agujeroDiam; agujeroDiam = 0; cerrarPanel(); agujeroEnCara(p, nrm, q, pts, dd); return; }
        if (!esMontaje()) {
            f.addView(boton("➕ Boceto en esta cara", 0xFF00897B, () -> { cerrarPanel(); bocetoEnCara(p, nrm, q, pts); }), peso());
        } else {
            f.addView(boton("🔗 Amarrar", 0xFF00897B, () -> { cerrarPanel(); amarrar3D(); }), peso());
            if (p.lib != null && !p.lib.isEmpty()) f.addView(boton("✏ Abrir pieza", 0xFF1E88E5, () -> { cerrarPanel(); abrirPiezaDeMontaje(); }), peso());
        }
        f.addView(boton("🎨 Color", 0xFF6A1B9A, () -> colorCara(p, nrm)), peso());
        LinearLayout f2 = filaPanel();
        f2.addView(boton("✖ Cerrar", 0xFF455A64, this::cerrarPanel), peso());
    }

    /** v6.5: doble toque en la pieza. */
    private void menuDoble(int pieza) {
        Pieza p = porId(pieza);
        if (p == null) return;
        if (toquePanel || barra3D.getVisibility() == View.VISIBLE) cerrarPanel();
        if (esMontaje()) {
            if (p.lib != null && !p.lib.isEmpty()) new AlertDialog.Builder(this).setTitle(p.nombre())
                    .setItems(new String[]{"✏ Abrir la pieza para cambiarla", "🔗 Amarrar"}, (d, w) -> { if (w == 0) abrirPiezaDeMontaje(); else amarrar3D(); }).show();
            return;
        }
        String largo = LAMINA.equals(modo) ? "📏 Cambiar el calibre" : "⬆ Cambiar el largo (altura del sólido)";
        new AlertDialog.Builder(this).setTitle(p.nombre())
                .setItems(new String[]{largo, "✏ Ir al boceto original"}, (d, w) -> { if (w == 0) arreglarExtrusion(); else arreglarBoceto(); }).show();
    }

    // ---------------- v6.5: 🔩 Agujero (taladro) ----------------

    private double agujeroDiam;

    // ---------------- v7.7: librería de tornillos (informativa) ----------------

    private String tornilloPend;
    private static final String[] T_TIPOS = {"Lámina · redondo", "Lámina · avellanado", "Métrico · ordinaria", "Métrico · fina", "Pulgadas · UNC", "Pulgadas · UNF"};
    private static final String[][] T_MED = {
            {"#6", "#8", "#10", "#12", "#14"}, {"#6", "#8", "#10", "#12", "#14"},
            {"M3", "M4", "M5", "M6", "M8", "M10", "M12"}, {"M3×0,35", "M4×0,5", "M5×0,5", "M6×0,75", "M8×1", "M10×1,25", "M12×1,25"},
            {"#6-32", "#8-32", "#10-24", "1/4-20", "5/16-18", "3/8-16", "1/2-13"}, {"#6-40", "#8-36", "#10-32", "1/4-28", "5/16-24", "3/8-24", "1/2-20"}};
    // broca para roscar y para pasante (mm, aproximadas)
    private static final double[][] T_ROSCA = {
            {2.8, 3.5, 4.0, 4.5, 5.0}, {2.8, 3.5, 4.0, 4.5, 5.0},
            {2.5, 3.3, 4.2, 5.0, 6.8, 8.5, 10.2}, {2.65, 3.5, 4.5, 5.25, 7.0, 8.75, 10.75},
            {2.7, 3.45, 3.8, 5.1, 6.5, 7.9, 10.7}, {2.85, 3.45, 4.0, 5.4, 6.9, 8.4, 11.5}};
    private static final double[][] T_PASO = {
            {3.8, 4.5, 5.2, 5.8, 6.8}, {3.8, 4.5, 5.2, 5.8, 6.8},
            {3.4, 4.5, 5.5, 6.6, 9.0, 11.0, 13.5}, {3.4, 4.5, 5.5, 6.6, 9.0, 11.0, 13.5},
            {3.7, 4.4, 5.1, 6.7, 8.3, 10.0, 13.5}, {3.7, 4.4, 5.1, 6.7, 8.3, 10.0, 13.5}};
    private static final String[][] T_LARGO = {
            {"3/8\"", "1/2\"", "3/4\"", "1\"", "1 1/2\"", "2\""},
            {"10 mm", "12 mm", "16 mm", "20 mm", "25 mm", "30 mm", "40 mm", "50 mm"},
            {"3/8\"", "1/2\"", "3/4\"", "1\"", "1 1/2\"", "2\""}};

    /** 🔩 Tornillo: escoge el tornillo; la app dice la broca (roscar o pasante) y luego se toca la cara. */
    private void dialogoTornillo() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] tipo = {0}, med = {0}, lar = {2}, como = {0};
        LinearLayout cajaMed = new LinearLayout(this), cajaLar = new LinearLayout(this);
        cajaMed.setOrientation(LinearLayout.VERTICAL);
        cajaLar.setOrientation(LinearLayout.VERTICAL);
        TextView info = new TextView(this);
        info.setTextColor(Color.WHITE);
        info.setTextSize(15);
        info.setPadding(dp(8), dp(10), dp(8), dp(10));
        info.setBackgroundColor(0xFF263238);
        Runnable[] pintar = new Runnable[1];
        Runnable textoInfo = () -> {
            int t = tipo[0], m = Math.min(med[0], T_MED[t].length - 1);
            double br = como[0] == 0 ? T_ROSCA[t][m] : T_PASO[t][m];
            info.setText("🔩 " + T_MED[t][m] + " × " + T_LARGO[t / 2][Math.min(lar[0], T_LARGO[t / 2].length - 1)] + " · " + T_TIPOS[t]
                    + "\nBroca " + (como[0] == 0 ? "para roscar" : "para pasante") + ": ≈ " + Formula.n(br) + " mm\n(aproximada: verifíquela con su tabla)");
        };
        pintar[0] = () -> {
            cajaMed.removeAllViews();
            cajaLar.removeAllViews();
            if (med[0] >= T_MED[tipo[0]].length) med[0] = 0;
            if (lar[0] >= T_LARGO[tipo[0] / 2].length) lar[0] = 0;
            grupoBotones(cajaMed, T_MED[tipo[0]], med, 4, textoInfo);
            grupoBotones(cajaLar, T_LARGO[tipo[0] / 2], lar, 4, textoInfo);
            textoInfo.run();
        };
        l.addView(etiqueta("Tipo de tornillo"));
        grupoBotones(l, T_TIPOS, tipo, 2, () -> pintar[0].run());
        l.addView(etiqueta("Número o medida"));
        l.addView(cajaMed);
        l.addView(etiqueta("Largo"));
        l.addView(cajaLar);
        l.addView(etiqueta("El agujero"));
        grupoBotones(l, new String[]{"Rosca (el tornillo rosca)", "Pasante (pasa libre)"}, como, 2, textoInfo);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = dp(8);
        l.addView(info, ip);
        pintar[0].run();
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        new AlertDialog.Builder(this).setTitle("🔩 Tornillo").setView(sv)
                .setPositiveButton("✔ Tocar la cara", (d, w) -> {
                    int t = tipo[0], m = Math.min(med[0], T_MED[t].length - 1);
                    agujeroDiam = como[0] == 0 ? T_ROSCA[t][m] : T_PASO[t][m];
                    tornilloPend = T_MED[t][m] + " × " + T_LARGO[t / 2][Math.min(lar[0], T_LARGO[t / 2].length - 1)] + " " + T_TIPOS[t].toLowerCase() + (como[0] == 0 ? " · rosca" : " · pasante");
                    aviso("🔩 Toque la cara donde va el tornillo " + tornilloPend);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void agujero() {
        // v7.7: primero el tornillo (la app dice la broca); también se puede escoger solo la broca
        new AlertDialog.Builder(this).setTitle("🔩 HOLE · agujero")
                .setItems(new String[]{"🔩 Para un tornillo (lámina, métrico o pulgadas)", "⭕ Solo la broca"}, (d, w) -> {
                    if (w == 0) dialogoTornillo(); else { tornilloPend = null; agujeroBroca(); }
                }).show();
    }

    private void agujeroBroca() {
        String[] brocas = {"1/4\" (6,35 mm)", "5/16\" (7,94 mm)", "3/8\" (9,53 mm)", "1/2\" (12,7 mm)", "5/8\" (15,88 mm)", "3/4\" (19,05 mm)", "1\" (25,4 mm)", "Otra medida…"};
        double[] mm = {6.35, 7.94, 9.53, 12.7, 15.88, 19.05, 25.4, 0};
        new AlertDialog.Builder(this).setTitle("🔩 ¿Qué broca?").setItems(brocas, (d, w) -> {
            if (mm[w] > 0) { agujeroDiam = mm[w]; aviso("🔩 Toque la cara donde va el agujero de " + brocas[w]); }
            else Teclado.pedir(this, "Diámetro del agujero", Double.NaN, v -> { agujeroDiam = v; aviso("🔩 Toque la cara donde va el agujero de " + Pieza.n((float) v) + " mm"); });
        }).show();
    }

    private void agujeroEnCara(Pieza p, float[] nrm, float[] q, float[][] pts, double diam) {
        bocetoEnCara(p, nrm, q, pts);
        Boceto.Punto c = hoja.b.punto(0, 0);
        Boceto.Ent e = hoja.b.ent(Boceto.CIRCULO);
        e.a = c.id;
        e.r = diam / 2;
        hoja.b.restriccion(Boceto.C_DIAM, e.id, -1, -1, -1, Pieza.n((float) diam));
        recalcular();
        herrAbiertas = false;
        tocarPestana(G_COTAS);   // v7.7: se abre Dimension para acotar el agujero a los bordes
        aviso("🔩 Ubique el agujero: PUNTO-LÍNEA, toque el centro y un borde punteado (y lo mismo con el otro borde). Después FINISH");
    }

    /** ✏ Boceto sobre la cara tocada: el 0,0 queda donde tocó. Al terminar sale Cortar (pasante, a una profundidad) o Extruir. */
    private void bocetoEnCara(Pieza pz, float[] nrm, float[] q) { bocetoEnCara(pz, nrm, q, null); }

    private void bocetoEnCara(Pieza pz, float[] nrm, float[] q, float[][] pts) {
        Hoja h = new Hoja();
        h.id = nuevoIdHoja();
        h.nombre = "Boceto " + h.id;
        h.plano = "Cara de " + pz.nombre();
        float[] n = {nrm[0], nrm[1], nrm[2]};
        float[] ey = Math.abs(n[2]) < 0.9f ? new float[]{-n[0] * n[2], -n[1] * n[2], 1 - n[2] * n[2]} : new float[]{0, 1, 0};
        ey = Geo.unit(ey);
        h.ey = ey;
        h.ex = new float[]{ey[1] * n[2] - ey[2] * n[1], ey[2] * n[0] - ey[0] * n[2], ey[0] * n[1] - ey[1] * n[0]};
        h.o = new float[]{Math.round(q[0]), Math.round(q[1]), Math.round(q[2])};
        h.pieza = pz.id;
        h.rel = relativo(pz, h);
        // v6.3: las aristas de la cara quedan en el boceto (punteadas y fijas) para amarrar y acotar desde los bordes
        if (pts != null && pts.length >= 3) {
            int[] ids = new int[pts.length];
            for (int i = 0; i < pts.length; i++) {
                float[] d = Geo.sub(pts[i], h.o);
                Boceto.Punto bp = h.b.punto(Math.round(Geo.dot(d, h.ex) * 10) / 10.0, Math.round(Geo.dot(d, h.ey) * 10) / 10.0);
                bp.fijo = true;
                ids[i] = bp.id;
            }
            for (int i = 0; i < pts.length; i++) {
                Boceto.Ent e = h.b.linea(h.b.puntos.get(ids[i]), h.b.puntos.get(ids[(i + 1) % pts.length]));
                e.punteada = true;
            }
        }
        antes();
        hojas.add(h);
        abrirHoja(h);
        grupo2D(G_DIBUJAR);
        boceto.encuadrar();
        aviso("✏ Trabajo sobre " + pz.nombre() + ": las líneas punteadas son los bordes de la cara. Dibuje, amarre y acote desde ellos, y toque ✓ Listo → ✂ Cortar o ⬆ Elevación");
    }

    private void colorCara(Pieza p, float[] nrm) {
        String[] nom = {"🟥 Rojo", "🟧 Naranja", "🟨 Amarillo", "🟩 Verde", "🟦 Azul", "🟪 Morado", "⬜ Blanco", "⬛ Negro", "↺ Quitar el color"};
        int[] col = {0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF8E24AA, 0xFFF5F5F5, 0xFF212121, 0};
        new AlertDialog.Builder(this).setTitle("🎨 Color de la cara").setItems(nom, (d, w) -> {
            antes();
            float[][] e = Vista3D.ejes(p);
            double[] l = {Geo.dot(nrm, e[0]), Geo.dot(nrm, e[1]), Geo.dot(nrm, e[2])};
            p.colores.removeIf(c -> l[0] * c[0] + l[1] * c[1] + l[2] * c[2] > 0.995);
            if (col[w] != 0) p.colores.add(new double[]{l[0], l[1], l[2], col[w]});
            cerrarPanel();
            recalcular();
            respaldo();
        }).show();
    }

    private void medirCara(float[][] pts) {
        if (pts == null || pts.length < 3) return;
        StringBuilder sb = new StringBuilder("📏 Lados: ");
        double area = 0;
        float[] n = Geo.unit(Geo.cross(Geo.sub(pts[1], pts[0]), Geo.sub(pts[2], pts[0])));
        float[] acc = {0, 0, 0};
        for (int i = 0; i < pts.length; i++) {
            float[] a = pts[i], b = pts[(i + 1) % pts.length];
            if (pts.length <= 6) sb.append(i == 0 ? "" : " · ").append(Pieza.n(Geo.dist(a, b)));
            acc = Geo.add(acc, Geo.cross(a, b));
        }
        area = Math.abs(Geo.dot(acc, n)) / 2;
        if (pts.length > 6) sb.append(pts.length).append(" lados");
        sb.append(" mm\nÁrea: ").append(Pieza.n((float) area)).append(" mm² = ").append(String.format(Locale.US, "%.4f", area / 1e6)).append(" m²");
        new AlertDialog.Builder(this).setTitle("📏 Medida de la cara").setMessage(sb.toString()).setPositiveButton("Listo", null).show();
    }

    /** Las líneas de doblez de las láminas, punteadas en el 3D. */
    private void lineasDoblez() {
        List<float[][]> l = new ArrayList<>();
        for (Pieza p : piezas) {
            if (!p.lamina || p.dobleces.isEmpty() || p.marco == null || p.oculta) continue;
            try {
                Lamina.Borde[][] a = Lamina.armar(p, null);
                for (Lamina.Borde b : a[0]) if (b != null) l.add(new float[][]{b.a, b.b});
            } catch (Exception ignored) { }
        }
        vista.punteadas = l.isEmpty() ? null : l;
    }

    /** Terminar revisa que todo quede amarrado (paramétrico) antes de extruir. */
    private void revisarParametrico() {
        if (false && !esMontaje() && boceto.libres != null && hoja.b.gradosLibres > 0 && placasDe(hoja).isEmpty()) {
            new AlertDialog.Builder(this).setTitle("🩺 Revisión del boceto")
                    .setMessage("Faltan " + hoja.b.gradosLibres + " medidas o amarres (lo azul). Así se puede extruir, pero si cambia una medida, la figura se puede deformar.\n\nLo ideal: que todo quede negro.")
                    .setPositiveButton("⬆ Extruir igual", (d, w) -> irAlMontaje())
                    .setNegativeButton("✏ Lo arreglo", (d, w) -> grupo2D(G_AMARRAR)).show();
            return;
        }
        irAlMontaje();
    }

    // ---------------- ⇋ Espejo y ▦ Arreglo (montaje) ----------------

    /** ⇋ Espejo: una copia de la pieza al otro lado de un plano de referencia. */
    private void espejo() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero la pieza"); return; }
        if (planosRef().isEmpty()) { aviso("Primero haga un plano: 📏 Referencias"); return; }
        escogerPlano("⇋ ¿Con qué plano hago el espejo de " + p.nombre() + "?", r -> {
            antes();
            Map<Integer, Pieza> m = mapaPiezas();
            float[] ini = p.inicio(m, 0);
            float[][] e = Vista3D.ejes(p);
            Pieza c = p.copia(nuevoId());
            if (c == null) return;
            float[] n = r.v;
            java.util.function.Function<float[], float[]> refl = v -> Geo.sub(v, Geo.mul(n, 2 * Geo.dot(v, n)));
            float[] d = refl.apply(e[0]), s = Geo.neg(refl.apply(e[1])), u = refl.apply(e[2]);
            float[] st = Geo.add(r.o, refl.apply(Geo.sub(ini, r.o)));
            // la forma también se voltea (para que quede de verdad al espejo)
            if (c.contorno != null) for (float[] q : c.contorno) q[0] = -q[0];
            for (float[][] ag : c.agujeros) for (float[] q : ag) q[0] = -q[0];
            for (Pieza.Hueco h : c.huecos) { h.s = -h.s; if (h.forma != null && c.tipo == Pieza.PLACA) for (float[] q : h.forma) q[0] = -q[0]; }
            c.padre = -1; c.cara = 0; c.sep = 0; c.cx = c.cy = c.cz = 0; c.fija = false; c.amarres.clear();
            for (String k : new String[]{"cx", "cy", "cz", "sep", "aMm"}) c.f.remove(k);
            float[] o = c.alReves ? Geo.addk(st, d, c.largo) : st;
            c.marco = new float[]{o[0], o[1], o[2], s[0], s[1], s[2], u[0], u[1], u[2], d[0], d[1], d[2]};
            if (c.lib != null && !c.lib.isEmpty()) c.titulo = c.lib + ":" + (instancias(c.lib) + 1);
            else c.titulo = p.nombre() + " espejo";
            c.dobleces = new ArrayList<>();   // los dobleces de lámina no se voltean todavía
            for (Pieza.Doblez db : p.dobleces) { Pieza.Doblez x = new Pieza.Doblez(); x.padre = db.padre; x.borde = db.borde; x.angulo = db.angulo; x.largo = db.largo; x.abajo = db.abajo; x.porDentro = db.porDentro; c.dobleces.add(x); }
            piezas.add(c);
            escogida = c.id;
            anotarAmarre(c, "⇋ espejo de " + p.nombre() + " con " + r.nombre);
            vista.encuadrar();
            recalcular();
            aviso("✔ " + c.nombre() + ": espejo de " + p.nombre());
        });
    }

    /** ▦ Arreglo: repetir la pieza escogida en fila (X, Y, Z) o en círculo (alrededor de un eje). */
    private void arreglo() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero la pieza que quiere repetir"); return; }
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] tipo = {0};
        l.addView(etiqueta("Cómo se repite"));
        grupoBotones(l, new String[]{"→ En X", "↗ En Y", "↑ En Z", "◯ En círculo (Z)"}, tipo, 2, null);
        l.addView(etiqueta("Cuántas en total (contando la que hay)"));
        EditText cu = campoTexto("4", "");
        l.addView(cu);
        l.addView(etiqueta("Cada cuánto: mm en fila, o grados en círculo (0 = repartidas en 360°)"));
        EditText ca = campoTexto("500", "");
        l.addView(ca);
        new AlertDialog.Builder(this).setTitle("▦ Arreglo de " + p.nombre()).setView(l)
                .setPositiveButton("Repetir", (d, w) -> {
                    Double vn = valorDe(Teclado.tx(cu)), vc = valorDe(Teclado.tx(ca));
                    if (vn == null || vn < 2) { aviso("Ponga 2 o más"); return; }
                    int n = (int) Math.min(200, Math.round(vn));
                    float paso = vc == null ? 0 : vc.floatValue();
                    if (tipo[0] == 3 && Math.abs(paso) < 0.01f) paso = 360f / n;
                    antes();
                    float[] centro = p.inicio(mapaPiezas(), 0);
                    float[][] dirs = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
                    for (int i = 1; i < n; i++) {
                        Pieza c = p.copia(nuevoId());
                        if (c == null) continue;
                        c.fija = false; c.amarres.clear();
                        if (c.lib != null && !c.lib.isEmpty()) c.titulo = c.lib + ":" + (instancias(c.lib) + 1);
                        else c.titulo = p.nombre() + "." + (i + 1);
                        piezas.add(c);
                        if (tipo[0] < 3) trasladar(c, Geo.mul(dirs[tipo[0]], paso * i));
                        else girarPieza(c, new float[]{0, 0, 0}, new float[]{0, 0, 1}, paso * i, true);
                        anotarAmarre(c, "▦ arreglo de " + p.nombre());
                    }
                    if (tipo[0] == 3) aviso("◯ Giradas alrededor del eje Z que pasa por el punto 0,0");
                    vista.encuadrar();
                    recalcular();
                    aviso("✔ " + n + " en total");
                }).setNegativeButton("Cancelar", null).show();
    }

    // ---------------- 🧱 Casa: cantidad de faroles sin dibujarlos uno por uno ----------------

    private void faroles() {
        Pieza p = piezaPrincipal();
        if (p == null || p.contorno == null) { aviso("Primero haga el levantamiento (boceto → ✓ Listo)"); return; }
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Grueso del muro (mm)"));
        EditText gr = campoTexto("120", "");
        l.addView(gr);
        l.addView(etiqueta("Farol: largo × alto (mm)"));
        EditText fl = campoTexto("300", ""), fa = campoTexto("200", "");
        l.addView(fl); l.addView(fa);
        l.addView(etiqueta("Junta de pega (mm)"));
        EditText ju = campoTexto("10", "");
        l.addView(ju);
        l.addView(etiqueta("Desperdicio (%)"));
        EditText de = campoTexto("5", "");
        l.addView(de);
        l.addView(etiqueta("Puertas y ventanas: ancho x alto en mm, separadas por coma (ej. 900x2100, 1200x1000)"));
        EditText hu = campoTexto("", "900x2100, 1200x1000");
        l.addView(hu);
        new AlertDialog.Builder(this).setTitle("🧱 Cantidad de faroles").setView(l)
                .setPositiveButton("Calcular", (d, w) -> {
                    Double g = valorDe(Teclado.tx(gr)), L = valorDe(Teclado.tx(fl)), A = valorDe(Teclado.tx(fa)),
                            J = valorDe(Teclado.tx(ju)), D = valorDe(Teclado.tx(de));
                    if (g == null || L == null || A == null || g <= 0 || L <= 0 || A <= 0) { aviso("Revise las medidas"); return; }
                    double j = J == null ? 0 : J, des = D == null ? 0 : D;
                    double areaPlanta = Math.abs(Vista3D.area(p.contorno));
                    for (float[][] ag : p.agujeros) areaPlanta -= Math.abs(Vista3D.area(ag));
                    double largoMuros = areaPlanta / g;            // largo de muro por el centro
                    double alto = p.largo;
                    double huecos = 0;
                    int nh = 0;
                    for (String par : Teclado.tx(hu).split("[,;]")) {
                        String[] xy = par.trim().toLowerCase().split("[x×*]");
                        if (xy.length != 2) continue;
                        Double an = valorDe(xy[0].trim()), al = valorDe(xy[1].trim());
                        if (an != null && al != null && an > 0 && al > 0) { huecos += an * al; nh++; }
                    }
                    double areaMuro = largoMuros * alto - huecos;
                    double unidad = (L + j) * (A + j);
                    double n = areaMuro / unidad;
                    double total = Math.ceil(n * (1 + des / 100));
                    String m = "Largo de muros (por el centro): " + String.format(Locale.US, "%.2f", largoMuros / 1000) + " m\n"
                            + "Alto: " + String.format(Locale.US, "%.2f", alto / 1000) + " m\n"
                            + "Huecos de puertas y ventanas: " + nh + " (" + String.format(Locale.US, "%.2f", huecos / 1e6) + " m²)\n"
                            + "Muro neto: " + String.format(Locale.US, "%.2f", areaMuro / 1e6) + " m²\n\n"
                            + "Faroles: " + Math.round(Math.ceil(n)) + " + " + Pieza.n((float) des) + " % = " + Math.round(total) + " faroles";
                    new AlertDialog.Builder(this).setTitle("🧱 " + nombreProyecto).setMessage(m)
                            .setPositiveButton("Listo", null)
                            .setNeutralButton("📤 Enviar", (d2, w2) -> compartirTexto("🧱 " + nombreProyecto + "\n" + m)).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** ☰ → Pieza nueva desde DXF: se crea la pieza y el DXF queda como su boceto. */
    private boolean dxfNuevo;
    /** v9.9: el perfil que manda el visor de DXF (texto, nombre y material) para extruirlo. */
    static String dxfPendiente, dxfNombre = "", dxfMaterial = "Aluminio";

    private void perfilDelVisor() {
        if (dxfPendiente == null) return;
        String nom = limpio(dxfNombre); if (nom.isEmpty() || nom.startsWith("_")) nom = "Perfil";
        if (nombresLib().contains(nom)) nom = siguienteNombre(nom);
        aluDoc = false; matDoc = dxfMaterial; dxfNuevo = true;
        crearDoc(PIEZA, nom, 0);
    }

    // ---------------- 🔩 Perforar tocando la cara ----------------

    private void perforar() {
        mostrar(1);
        panel("🔩 Perforar: toque la cara donde va el hueco");
        filaPanel().addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            Pieza p = porId(pieza);
            if (p == null || tipo == 9) return;
            boolean placa = p.tipo == Pieza.PLACA;
            if (placa && tipo != 5 && tipo != 6) { aviso("En una placa, toque la cara de encima o la de abajo"); return; }
            if (!placa && (tipo == 5 || tipo == 6)) { aviso("Toque una cara a lo largo del tubo, no la punta"); return; }
            Map<Integer, Pieza> m = mapaPiezas();
            float[] s0 = p.inicio(m, 0), d = p.direccion();
            float[][] e = Vista3D.ejes(p);
            vista.pideCara = null;
            vista.resA = pieza; vista.resNrmA = nrm; vista.resPtoA = vista.caraP0;
            vista.invalidate();
            if (placa) {
                float[] org = tipo == 5 ? new float[]{s0[0] + d[0] * p.largo, s0[1] + d[1] * p.largo, s0[2] + d[2] * p.largo} : s0;
                panelPerforar(p, -1, 0, r5(punto3(menos(q, org), e[1])), r5(punto3(menos(q, org), e[2])));
            } else {
                float ks = punto3(nrm, e[1]), ku = punto3(nrm, e[2]);
                int cara = Math.abs(ku) >= Math.abs(ks) ? (ku > 0 ? 0 : 1) : (ks > 0 ? 2 : 3);
                panelPerforar(p, cara, Math.max(0, Math.min(p.largo, r5(punto3(menos(q, s0), d)))), 0, 0);
            }
        };
    }

    private void panelPerforar(Pieza p, int cara, float pos, float s, float u) {
        boolean placa = cara < 0;
        panel("🔩 Perforar " + p.nombre() + (placa ? "" : " · cara " + Pieza.CARAS[cara].toLowerCase()));
        final int[] tipo = {0};
        final boolean[] pasante = {true};
        LinearLayout f0 = filaPanel();
        List<TextView> bt = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final int k = i;
            TextView t = boton(Pieza.HUECOS[i], i == 0 ? 0xFFFF8F00 : 0xFF455A64, null);
            t.setTextSize(12);
            t.setOnClickListener(x -> { tipo[0] = k; for (int j = 0; j < bt.size(); j++) colorear(bt.get(j), j == k ? 0xFFFF8F00 : 0xFF455A64); });
            bt.add(t);
            f0.addView(t, peso());
        }
        LinearLayout f1 = filaPanel();
        EditText d1 = campoPanel(f1, "Ø / largo", "10");
        EditText d2 = campoPanel(f1, "Ancho ranura", "8");
        LinearLayout f2 = filaPanel();
        EditText ps = placa ? campoPanel(f2, "X", Pieza.n(s)) : campoPanel(f2, "Desde la punta", Pieza.n(pos));
        EditText pu = placa ? campoPanel(f2, "Y", Pieza.n(u)) : null;
        LinearLayout f3 = filaPanel();
        EditText cuantos = campoPanel(f3, "Cuántos", "1");
        EditText cada = campoPanel(f3, "Cada (mm)", "80");
        LinearLayout f4 = filaPanel();
        if (!placa) {
            TextView tp = boton("Pasante ✓", 0xFF00897B, null);
            tp.setOnClickListener(x -> { pasante[0] = !pasante[0]; tp.setText(pasante[0] ? "Pasante ✓" : "Solo esta cara"); colorear(tp, pasante[0] ? 0xFF00897B : 0xFF455A64); });
            f4.addView(tp, peso());
        }
        f4.addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        f4.addView(boton("✓ Perforar", 0xFF2E7D32, () -> {
            Double v1 = valorDe(Teclado.tx(d1)), v2 = valorDe(Teclado.tx(d2));
            Double vp = valorDe(Teclado.tx(ps)), vu = pu == null ? Double.valueOf(0) : valorDe(Teclado.tx(pu));
            Double vn = valorDe(Teclado.tx(cuantos)), vc = valorDe(Teclado.tx(cada));
            if (v1 == null || v1 <= 0 || vp == null || vu == null || vn == null || vc == null) { aviso("Revise las medidas"); return; }
            int n = Math.max(1, Math.min(200, (int) Math.round(vn)));
            antes();
            for (int i = 0; i < n; i++) {
                Pieza.Hueco h = new Pieza.Hueco();
                h.tipo = tipo[0];
                h.d1 = v1.floatValue();
                h.d2 = v2 == null ? 8 : v2.floatValue();
                if (placa) { h.s = (float) (vp + i * vc); h.u = vu.floatValue(); }
                else { h.cara = cara; h.pos = (float) (vp + i * vc); h.pasante = pasante[0]; }
                p.huecos.add(h);
            }
            cerrarPanel();
            recalcular();
            aviso("✔ " + n + (n == 1 ? " hueco" : " huecos") + " en " + p.nombre());
        }), peso());
    }

    // ---------------- ✂ Cortar ----------------

    private void cortar3D() {
        mostrar(1);
        new AlertDialog.Builder(this).setTitle("✂ Cortar")
                .setItems(new String[]{"◸ Inglete entre dos tubos (esquina)", "▮ Tope: un tubo llega recto a la cara de otro",
                        "∠ Punta a un ángulo (la pieza escogida)", "📏 Cambiar el largo (la pieza escogida)", "↺ Quitar los cortes inclinados (la escogida)"}, (d, w) -> {
                    if (w == 0) inglete();
                    else if (w == 1) tope();
                    else {
                        Pieza p = porId(escogida);
                        if (p == null) { aviso("Toque primero una pieza"); return; }
                        if (w == 2) cortarAngulo(p);
                        else if (w == 3) {
                            EditText e = campoTexto(p.f.containsKey("largo") ? p.f.get("largo") : Pieza.n(p.largo), "mm o fórmula");
                            dialogo("📏 Largo de " + p.nombre() + " (por el eje)", e, "Cambiar", () -> { antes(); leerCampo(p, "largo", Teclado.tx(e)); recalcular(); });
                        } else { antes(); p.corteIni = p.corteFin = 0; recalcular(); }
                    }
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Mueve el inicio de la pieza delta mm hacia adentro (el final queda quieto). */
    private void moverInicio(Pieza a, float delta) {
        if (a.padre >= 0) { a.sep += delta; a.f.remove("sep"); }
        else {
            float[] d = a.direccion();
            a.cx += d[0] * delta; a.cy += d[1] * delta; a.cz += d[2] * delta;
            for (String k : new String[]{"cx", "cy", "cz"}) a.f.remove(k);
        }
        a.largo -= delta;
        a.f.remove("largo");
    }

    private void inglete() {
        panel("◸ Inglete: toque el primer tubo de la esquina");
        filaPanel().addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        final int[] primero = {-1};
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            if (primero[0] < 0) {
                primero[0] = pieza;
                vista.resA = pieza; vista.resNrmA = nrm; vista.resPtoA = vista.caraP0;
                vista.invalidate();
                panelTitulo.setText("◸ Inglete: ahora toque el otro tubo de la esquina");
                return;
            }
            if (pieza == primero[0]) return;
            Pieza a = porId(primero[0]), b = porId(pieza);
            if (a == null || b == null) return;
            String err = hacerInglete(a, b);
            cerrarPanel();
            if (err != null) aviso(err); else { recalcular(); aviso("✔ Inglete hecho en " + a.nombre() + " y " + b.nombre()); }
        };
    }

    private String hacerInglete(Pieza a, Pieza b) {
        Map<Integer, Pieza> m = mapaPiezas();
        float[] sa = a.inicio(m, 0), da = a.direccion(), sb = b.inicio(m, 0), db = b.direccion();
        // puntos más cercanos de los dos ejes
        float[] w0 = menos(sa, sb);
        float aa = punto3(da, da), bb = punto3(da, db), cc = punto3(db, db), dd = punto3(da, w0), ee = punto3(db, w0);
        float den = aa * cc - bb * bb;
        if (Math.abs(den) < 1e-4f) return "Esos dos tubos van paralelos: no hacen esquina";
        float ta = (bb * ee - cc * dd) / den, tb = (aa * ee - bb * dd) / den;
        float[] ca = {sa[0] + da[0] * ta, sa[1] + da[1] * ta, sa[2] + da[2] * ta}, cb = {sb[0] + db[0] * tb, sb[1] + db[1] * tb, sb[2] + db[2] * tb};
        float sepEjes = (float) Math.sqrt(punto3(menos(ca, cb), menos(ca, cb)));
        if (sepEjes > Math.max(Math.max(a.a, a.b), Math.max(b.a, b.b))) return "Esos tubos no se juntan en una esquina (están separados " + Pieza.n(sepEjes) + " mm)";
        antes();
        boolean finA = ta > a.largo / 2, finB = tb > b.largo / 2;
        // hacia dónde sigue cada tubo desde la esquina
        float[] va = finA ? new float[]{-da[0], -da[1], -da[2]} : da, vb = finB ? new float[]{-db[0], -db[1], -db[2]} : db;
        float th = (float) Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, punto3(va, vb)))));
        float phi = (180 - th) / 2;
        if (b.padre == a.id && b.cara == 5) { b.cara = 0; b.en1 = b.en2 = 0; }
        if (a.padre == b.id && a.cara == 5) { a.cara = 0; a.en1 = a.en2 = 0; }
        ponerInglete(a, finA, ta, vb, phi);
        ponerInglete(b, finB, tb, va, phi);
        return null;
    }

    private void ponerInglete(Pieza p, boolean fin, float t, float[] otro, float phi) {
        float[][] e = Vista3D.ejes(p);
        float ds = punto3(otro, e[1]), du = punto3(otro, e[2]);
        float l = (float) Math.hypot(ds, du);
        if (l < 1e-4f) { ds = 1; du = 0; } else { ds /= l; du /= l; }
        if (fin) { p.largo = t; p.f.remove("largo"); p.corteFin = phi; p.cfS = ds; p.cfU = du; }
        else { moverInicio(p, t); p.corteIni = phi; p.ciS = ds; p.ciU = du; }
    }

    private void tope() {
        panel("▮ Tope: toque el tubo que se va a cortar");
        filaPanel().addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        final int[] primero = {-1};
        vista.pideCara = (pieza, tipo, nrm, q) -> {
            if (primero[0] < 0) {
                primero[0] = pieza;
                vista.resA = pieza; vista.resNrmA = nrm; vista.resPtoA = vista.caraP0;
                vista.invalidate();
                panelTitulo.setText("▮ Tope: ahora toque la cara contra la que llega");
                return;
            }
            if (pieza == primero[0]) return;
            Pieza a = porId(primero[0]);
            if (a == null) return;
            Map<Integer, Pieza> m = mapaPiezas();
            float[] sa = a.inicio(m, 0), da = a.direccion();
            float k = punto3(da, nrm);
            cerrarPanel();
            if (Math.abs(k) < 0.1f) { aviso("Ese tubo no llega de frente a esa cara"); return; }
            float t = punto3(menos(q, sa), nrm) / k;
            antes();
            if (t > a.largo / 2) { if (t <= 1) { revertir(); return; } a.largo = t; a.f.remove("largo"); a.corteFin = 0; }
            else { if (a.largo - t <= 1) { revertir(); return; } moverInicio(a, t); a.corteIni = 0; }
            recalcular();
            aviso("✔ " + a.nombre() + " llega recto a la cara · largo " + Pieza.n(a.largo) + " mm");
        };
    }

    private void cortarAngulo(Pieza p) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] punta = {1}, hacia = {0};
        l.addView(etiqueta("Qué punta"));
        grupoBotones(l, new String[]{"Inicio", "Final"}, punta, 2, null);
        l.addView(etiqueta("El corte se inclina hacia"));
        grupoBotones(l, new String[]{"Lo ancho", "Lo alto"}, hacia, 2, null);
        l.addView(etiqueta("Grados (0 = recto; negativo = al otro lado)"));
        EditText g = campoTexto(Pieza.n(punta[0] == 1 ? p.corteFin : p.corteIni), "");
        l.addView(g);
        new AlertDialog.Builder(this).setTitle("∠ Cortar la punta de " + p.nombre()).setView(l)
                .setPositiveButton("Cortar", (d, w) -> {
                    Double v = valorDe(Teclado.tx(g));
                    if (v == null || Math.abs(v) > 75) { aviso("Entre −75° y 75°"); return; }
                    antes();
                    float ds = hacia[0] == 0 ? 1 : 0, du = hacia[0] == 0 ? 0 : 1;
                    if (punta[0] == 1) { p.corteFin = v.floatValue(); p.cfS = ds; p.cfU = du; }
                    else { p.corteIni = v.floatValue(); p.ciS = ds; p.ciU = du; }
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    // ---------------- ⬆ Extruir el boceto ----------------

    private void extruir() {
        if (boceto.b.vacio()) { aviso("Primero dibuje una figura cerrada (rectángulo, polígono, círculo…)"); return; }
        VistaBoceto.Pedido p = pedido("Extruir", t -> {
            Editar2D.Figura f = Editar2D.figuraEn(boceto.b, t.get(0).x, t.get(0).y);
            if (f == null) { aviso("Toque adentro de una figura cerrada"); return; }
            dialogoExtruir(hoja, f, false);
        }, "Extruir: toque adentro de la figura cerrada (lo que tenga adentro queda como hueco)");
        p.linea = false;
        p.crudo = true;
        boceto.pedir(p);
    }

    private static float[][] aPlaca(double[][] pol) {
        // en la placa acostada: s va hacia −X y u hacia Y (así queda igual que en el boceto)
        float[][] r = new float[pol.length][2];
        for (int i = 0; i < pol.length; i++) { r[i][0] = (float) -pol[i][0]; r[i][1] = (float) pol[i][1]; }
        return r;
    }

    private List<Pieza> placas() {
        List<Pieza> l = new ArrayList<>();
        for (Pieza x : piezas) if (x.tipo == Pieza.PLACA) l.add(x);
        return l;
    }

    private void dialogoExtruir(Hoja h, Editar2D.Figura f, boolean lam) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Nombre de la pieza"));
        int nl = 0;
        for (Pieza x : piezas) if (x.lamina) nl++;
        String nomDef = !esMontaje() && placas().isEmpty() ? nombreProyecto : lam ? "Lámina " + (nl + 1) : "Pieza " + (placas().size() - nl + 1);
        EditText nom = campoTexto(nomDef, "");
        l.addView(nom);
        final int[] modo = {0}, lado = {0}, cal = {3};
        EditText g = campoTexto(CASA.equals(modo) ? "2500" : "1000", "");
        final boolean alu = lam && esAlu();
        final int[] gAlu = {0};
        if (alu) {
            l.addView(etiqueta("Grueso del panel de Alucobond (aluminio de 0,6 mm a lado y lado)"));
            grupoBotones(l, new String[]{"4 mm", "6 mm"}, gAlu, 2, null);
        } else if (lam) {
            l.addView(etiqueta("Calibre"));
            grupoBotones(l, Lamina.CALIBRES, cal, 3, null);
        } else {
            l.addView(etiqueta(CASA.equals(modo) ? "Altura de las paredes (mm o fórmula)" : "Largo de la extrusión (mm o fórmula)"));
            l.addView(g);
        }
        List<Pieza> ps = lam ? new ArrayList<>() : placasDe(h);
        Pieza sobre = lam ? null : porId(h.pieza);
        final int[] maq = {0};
        EditText hondo = campoTexto("10", "");
        if (sobre != null) {
            // versión 4.5: el boceto está sobre una pieza → maquinar
            modo[0] = 2;
            l.addView(etiqueta("Qué hacer"));
            final int[] sel = {pedirElevacion ? 0 : 1};
            if (pedirElevacion) modo[0] = 0;
            pedirElevacion = false;
            grupoBotones(l, new String[]{"⬆ Unir (elevación)", "➖ Sustraer (perforar/cortar) en " + sobre.nombre()}, sel, 2, () -> modo[0] = sel[0] == 1 ? 2 : 0);
            l.addView(etiqueta("Cómo se corta"));
            grupoBotones(l, new String[]{"Pasante", "Solo esta cara", "Hondo (mm)"}, maq, 3, null);
            l.addView(etiqueta("Hondo en mm (si escogió Hondo)"));
            l.addView(hondo);
        } else if (!ps.isEmpty()) {
            l.addView(etiqueta("Qué hacer"));
            grupoBotones(l, new String[]{"➕ Unir (pieza nueva)", "➖ Sustraer de una pieza"}, modo, 2, null);
        }
        l.addView(etiqueta("Hacia dónde sale el perfil"));
        final boolean seisDir = sobre == null && !lam && h.pieza < 0 && placasDe(h).isEmpty() && "Piso (XY)".equals(h.plano);
        grupoBotones(l, seisDir ? new String[]{"⬆ Arriba", "⬇ Abajo", "➡ Derecha", "⬅ Izquierda", "↙ Al frente", "↗ Atrás"} : new String[]{"⬆ Para arriba", "⬇ Para abajo"}, lado, seisDir ? 3 : 2, null);
        l.addView(etiqueta("Figura con " + f.huecos.size() + (f.huecos.size() == 1 ? " hueco" : " huecos") + " adentro · " + h.nombre + " · " + h.plano));
        new AlertDialog.Builder(this).setTitle(lam ? "📐 Lámina" : "⬆ Extruir").setView(l)
                .setPositiveButton("✓ Listo", (d, w) -> {
                    vista.hojaResaltada = -1;
                    // v7: cambiar saliente ↔ perforación: se quita la operación vieja y queda la nueva
                    if (cambioPendiente != null && cambioHoja == h.id) { antes(); cambioPendiente.run(); }
                    cambioPendiente = null;
                    if (modo[0] == 1) { cortarEnPlaca(f, ps); return; }
                    if (modo[0] == 2 && sobre != null) {
                        Double vh = valorDe(Teclado.tx(hondo));
                        maquinar(h, f, sobre, maq[0], vh == null ? 0 : (float) (double) vh);
                        return;
                    }
                    antes();
                    if (seisDir && lado[0] >= 2) ponerSalida(h, lado[0]);   // v8.0: el perfil llega acostado
                    Pieza p = nuevaPlaca(h, f, Teclado.tx(nom).trim(), lam, alu, cal[0], gAlu[0], Teclado.tx(g), lado[0] == 1);
                    escogida = p.id;
                    boceto.ponerModo(VistaBoceto.VER);
                    herrActiva = "Ver";
                    mostrar(1);
                    vista.encuadrar();
                    recalcular();
                    respaldo();
                    aviso(alu ? "✔ " + p.nombre() + " (" + p.cal + "). Ahora toque ↪ Ruteo en una arista para doblarla"
                            : lam ? "✔ " + p.nombre() + " (" + p.cal + "). Ahora toque ↪ Doblez para doblarla"
                            : "✔ " + p.nombre() + ": " + Pieza.n(p.largo) + " mm. Si cambia las cotas de " + h.nombre + ", la pieza cambia también");
                }).setNegativeButton("Cancelar", (d, w) -> { cambioPendiente = null; vista.hojaResaltada = -1; vista.invalidate(); })
                .setOnCancelListener(d -> cambioPendiente = null).show();
    }

    /** v8.0: el boceto (dibujado en XY) se acuesta para que el perfil salga a la derecha, izquierda, al frente o atrás. */
    private void ponerSalida(Hoja h, int k) {
        float[][] ex = {null, null, {0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}};
        String[] nom = {"", "", "Lado (sale a la derecha)", "Lado (sale a la izquierda)", "Frente (sale hacia usted)", "Frente (sale hacia atrás)"};
        h.ex = ex[k].clone();
        h.ey = new float[]{0, 0, 1};
        h.plano = nom[k];
    }

    /** v7.4: arma la placa (pieza, lámina o Alucobond) de una figura del boceto y la agrega. */
    private Pieza nuevaPlaca(Hoja h, Editar2D.Figura f, String titulo, boolean lam, boolean alu, int calI, int gA, String largoTxt, boolean alReves) {
        Pieza p = new Pieza();
        p.id = nuevoId();
        p.tipo = Pieza.PLACA;
        p.titulo = titulo;
        p.medida = "";
        p.calibre = "";
        p.dir = 2;
        p.hoja = h.id;
        p.mat = lam ? "Hierro" : matDoc;   // v7.5: para el peso
        float[] n = h.normal();
        p.marco = new float[]{h.o[0], h.o[1], h.o[2], h.ex[0], h.ex[1], h.ex[2], h.ey[0], h.ey[1], h.ey[2], n[0], n[1], n[2]};
        p.contorno = aF(f.pol);
        p.entsContorno = new ArrayList<>(f.borde);
        for (int i = 0; i < f.huecos.size(); i++) { p.agujeros.add(aF(f.polHuecos.get(i))); p.entsAgujeros.add(new ArrayList<>(f.huecos.get(i))); }
        p.largo = 6;
        if (alu) {
            p.lamina = true;
            p.alucobond = true;
            p.largo = gA == 1 ? 6 : 4;
            p.cal = "Alucobond " + (gA == 1 ? "6" : "4") + " mm";
            p.radio = 0.5f;
        } else if (lam) {
            p.lamina = true;
            p.cal = Lamina.CALIBRES[calI];
            p.largo = Lamina.GRUESOS[calI];
        } else leerCampo(p, "largo", largoTxt);
        if (p.largo <= 0) p.largo = 6;
        p.alReves = alReves;
        piezas.add(p);
        return p;
    }

    private static float[][] aF(double[][] pol) {
        float[][] r = new float[pol.length][2];
        for (int i = 0; i < pol.length; i++) { r[i][0] = (float) pol[i][0]; r[i][1] = (float) pol[i][1]; }
        return r;
    }

    /** La forma tal como se guarda en esa placa (las viejas, acostadas, van al revés en X). */
    private static float[][] enPlaca(Pieza p, double[][] pol) { return p.marco != null ? aF(pol) : aPlaca(pol); }

    private void cortarEnPlaca(Editar2D.Figura f, List<Pieza> ps) {
        String[] nom = new String[ps.size()];
        for (int i = 0; i < nom.length; i++) nom[i] = ps.get(i).nombre() + " · " + ps.get(i).referencia();
        new AlertDialog.Builder(this).setTitle("➖ Sustraer de qué pieza")
                .setItems(nom, (d, w) -> {
                    antes();
                    Pieza p = ps.get(w);
                    p.agujeros.add(enPlaca(p, f.pol));
                    p.entsAgujeros.add(new ArrayList<>(f.borde));
                    mostrar(1);
                    recalcular();
                    aviso("✔ Se cortó esa figura en " + p.nombre());
                }).setNegativeButton("Cancelar", null).show();
    }

    /** v7.2: una figura dibujada adentro del contorno de la pieza queda como hueco (tubo), como en Inventor. */
    private void agujerosNuevos(Pieza p, Hoja h, double[][] pol) {
        if (p.lamina) return;
        java.util.Set<Integer> usadas = new java.util.HashSet<>(p.entsContorno);
        for (List<Integer> hu : p.entsAgujeros) usadas.addAll(hu);
        for (Pieza o : piezas) if (o != p && o.tipo == Pieza.PLACA && o.hoja == h.id) usadas.addAll(o.entsContorno);
        List<double[][]> pols = new ArrayList<>();
        List<List<Integer>> ls = Editar2D.figuras(h.b, pols);
        List<Integer> cand = new ArrayList<>();
        for (int i = 0; i < ls.size(); i++) {
            double[][] q = pols.get(i);
            if (q == null || q.length < 3) continue;
            boolean toca = false;
            for (Integer id : ls.get(i)) if (usadas.contains(id)) toca = true;
            if (toca) continue;
            boolean todo = true;
            for (double[] x : q) if (!Editar2D.adentro(pol, x[0], x[1])) { todo = false; break; }
            if (todo) cand.add(i);
        }
        for (int i : cand) {
            boolean dentroDeOtro = false;
            for (int j : cand) {
                if (i == j || Editar2D.areaPol(pols.get(j)) <= Editar2D.areaPol(pols.get(i))) continue;
                boolean t = true;
                for (double[] x : pols.get(i)) if (!Editar2D.adentro(pols.get(j), x[0], x[1])) { t = false; break; }
                if (t) dentroDeOtro = true;
            }
            if (!dentroDeOtro) p.entsAgujeros.add(new ArrayList<>(ls.get(i)));
        }
    }

    /** Las piezas siguen a su boceto: si cambian las cotas, cambia su forma. */
    private void actualizarPlacas() {
        for (Pieza p : piezas) {
            if (p.tipo != Pieza.PLACA || p.entsContorno.isEmpty()) continue;
            Hoja h = porHoja(p.hoja);
            if (h == null) continue;
            double[][] pol = Editar2D.poligono(h.b, p.entsContorno);
            if (pol == null || pol.length < 3) continue;
            p.contorno = enPlaca(p, pol);
            p.agujeros.clear();
            agujerosNuevos(p, h, pol);
            for (List<Integer> hu : p.entsAgujeros) {
                double[][] ph = Editar2D.poligono(h.b, hu);
                if (ph != null && ph.length >= 3) p.agujeros.add(enPlaca(p, ph));
            }
        }
    }

    // ---------------- Versión 4.3: bocetos, montaje y árbol ----------------

    private Hoja porHoja(int id) {
        for (Hoja h : hojas) if (h.id == id) return h;
        return null;
    }

    private List<Pieza> placasDe(Hoja h) {
        List<Pieza> l = new ArrayList<>();
        if (h != null) for (Pieza x : piezas) if (x.tipo == Pieza.PLACA && x.hoja == h.id) l.add(x);
        return l;
    }

    private String usadoEn(Hoja h) {
        StringBuilder sb = new StringBuilder();
        for (Pieza p : placasDe(h)) sb.append(sb.length() == 0 ? "" : ", ").append(p.nombre());
        return sb.length() == 0 ? "" : " · usado en " + sb;
    }

    private int figurasDe(Hoja h) {
        try { return Editar2D.figuras(h.b, new ArrayList<>()).size(); } catch (Exception e) { return 0; }
    }

    /** v6.3: el desarrollo es solo un plano para cortar: no se extruye. */
    private boolean esDesarrollo(Hoja h) { return h != null && "plano para cortar".equals(h.plano); }

    /** v6.3: Terminar solo cuando el boceto todavía no es pieza; si ya es pieza (o es el desarrollo) el botón dice 🟩 Pieza. */
    private void ponerBotonTerminar() {
        if (btnTerminar == null) return;
        btnTerminar.setText("✔\nDONE");
    }

    private void pintarCabeza() {
        ponerBotonTerminar();
        if (cabeza2D == null || hoja == null) return;
        String estado;
        int nf = figurasDe(hoja);
        if (hoja.b.vacio()) estado = "Dibuje una figura cerrada";
        else if (boceto.libres == null) estado = nf + (nf == 1 ? " figura cerrada" : " figuras cerradas");
        else if (hoja.b.gradosLibres == 0) estado = "✔ Completo (todo negro) · " + nf + (nf == 1 ? " figura cerrada" : " figuras cerradas");
        else estado = "🔵 Faltan " + hoja.b.gradosLibres + " medidas o amarres (lo azul) · " + nf + (nf == 1 ? " figura cerrada" : " figuras cerradas");
        cabeza2D.setText(VERSION + " · " + etiquetaModo() + "\n✏ " + hoja.nombre + " · " + hoja.plano + usadoEn(hoja) + "  ▼\n" + estado);
    }

    private void menuBocetos() {
        List<String> op = new ArrayList<>();
        for (Hoja h : hojas) op.add((h == hoja ? "▶ " : "✏ ") + h.nombre + " · " + h.plano + usadoEn(h));
        op.add("➕ Boceto nuevo");
        op.add("✎ Cambiar el nombre de " + hoja.nombre);
        new AlertDialog.Builder(this).setTitle("Bocetos").setItems(op.toArray(new String[0]), (d, w) -> {
            if (w < hojas.size()) abrirHoja(hojas.get(w));
            else if (w == hojas.size()) nuevoBoceto();
            else {
                EditText t = campoTexto(hoja.nombre, "");
                new AlertDialog.Builder(this).setTitle("Nombre del boceto").setView(t)
                        .setPositiveButton("Guardar", (d2, w2) -> { antes(); hoja.nombre = Teclado.tx(t).trim().isEmpty() ? hoja.nombre : Teclado.tx(t).trim(); recalcular(); })
                        .setNegativeButton("Cancelar", null).show();
            }
        }).show();
    }

    /** Abrir un boceto: se pasa al 2D con ese boceto. */
    private void abrirHoja(Hoja h) {
        if (h == null) return;
        if (boceto.modo != VistaBoceto.VER) listo2D();
        if (hoja != h) quitarSiVacia(hoja);
        hoja = h;
        boceto.b = h.b;
        boceto.anclarAuto = h.pieza < 0;
        boceto.limitarCara = h.pieza >= 0 && !esDesarrollo(h);   // v7.7: no se sale de la cara
        boceto.limpiarSeleccion();
        grupo2D(esDesarrollo(h) ? G_DIBUJAR : grupo2D);
        mostrar(0);
        boceto.post(boceto::encuadrar);
        recalcular();
    }

    private int nuevoIdHoja() {
        int m = 0;
        for (Hoja h : hojas) m = Math.max(m, h.id);
        return m + 1;
    }

    /** ✏ Boceto nuevo: en el piso, el frente, el lado o sobre la cara de una pieza. */
    private void nuevoBoceto() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        final int[] plano = {0};
        l.addView(etiqueta("En qué plano"));
        grupoBotones(l, new String[]{"Piso (XY)", "Frente (XZ)", "Lado (YZ)", "🧱 Cara de una pieza", "▱ Plano de referencia"}, plano, 2, null);
        l.addView(etiqueta("Corrido desde el punto 0 (mm), hacia afuera del plano"));
        EditText cor = campoTexto("0", "");
        l.addView(cor);
        new AlertDialog.Builder(this).setTitle("✏ Boceto nuevo").setView(l)
                .setPositiveButton("Crear", (d, w) -> {
                    if (plano[0] == 4) {
                        escogerPlano("✏ ¿Sobre qué plano?", r -> {
                            antes();
                            Hoja h = new Hoja();
                            h.id = nuevoIdHoja();
                            h.nombre = "Boceto " + h.id;
                            h.plano = "Sobre " + r.nombre;
                            h.o = r.o.clone();
                            h.ex = r.ex.clone();
                            h.ey = r.ey();
                            hojas.add(h);
                            abrirHoja(h);
                            aviso("✏ " + h.nombre + " sobre " + r.nombre + ". El 0,0 es el centro del plano");
                        });
                        return;
                    }
                    if (plano[0] == 3) {
                        mostrar(1);
                        aviso("Toque la cara de la pieza donde va el boceto");
                        vista.pideCara = (pieza, tipo, nrm, q) -> {
                            vista.pideCara = null;
                            Pieza pz = porId(pieza);
                            Hoja h = new Hoja();
                            h.id = nuevoIdHoja();
                            h.nombre = "Boceto " + h.id;
                            h.plano = "Cara de " + (pz == null ? "pieza" : pz.nombre());
                            float[] n = {nrm[0], nrm[1], nrm[2]};
                            float[] ey = Math.abs(n[2]) < 0.9f ? new float[]{-n[0] * n[2], -n[1] * n[2], 1 - n[2] * n[2]} : new float[]{0, 1, 0};
                            float ly = (float) Math.sqrt(ey[0] * ey[0] + ey[1] * ey[1] + ey[2] * ey[2]);
                            ey = new float[]{ey[0] / ly, ey[1] / ly, ey[2] / ly};
                            h.ey = ey;
                            h.ex = new float[]{ey[1] * n[2] - ey[2] * n[1], ey[2] * n[0] - ey[0] * n[2], ey[0] * n[1] - ey[1] * n[0]};
                            h.o = new float[]{Math.round(q[0]), Math.round(q[1]), Math.round(q[2])};
                            if (pz != null) { h.pieza = pz.id; h.rel = relativo(pz, h); }
                            antes();
                            hojas.add(h);
                            abrirHoja(h);
                            aviso("✏ " + h.nombre + " sobre " + h.plano + ". El 0,0 quedó donde tocó");
                        };
                        return;
                    }
                    antes();
                    Hoja h = Hoja.nueva(nuevoIdHoja(), plano[0]);
                    Double c = valorDe(Teclado.tx(cor));
                    if (c != null && c != 0) {
                        float[] n = h.normal();
                        h.o = new float[]{(float) (n[0] * c), (float) (n[1] * c), (float) (n[2] * c)};
                        h.plano += " a " + Formula.n(c) + " mm";
                    }
                    hojas.add(h);
                    abrirHoja(h);
                }).setNegativeButton("Cancelar", null).show();
    }

    /** ✓ Listo boceto: se pasa al montaje para extruir. */
    private void terminarBoceto() {
        if (boceto.modo != VistaBoceto.VER) listo2D();
        if (esDesarrollo(hoja)) {   // v6.2.1: del desarrollo se vuelve a la pieza, sin hacer otra lámina
            vista.hojaResaltada = -1;
            mostrar(1);
            recalcular();
            aviso("🟩 De vuelta a la pieza. El desarrollo queda en el árbol para imprimirlo cuando quiera");
            return;
        }
        // versión 4.4: el doctor revisa si hay puntas abiertas
        List<Integer> sueltas = Editar2D.puntasSueltas(hoja.b);
        boceto.sueltas = sueltas.isEmpty() ? null : sueltas;
        boceto.invalidate();
        if (!sueltas.isEmpty()) {   // v6.6: no extruye; marca en rojo y el 🩺 Doctor lo arregla
            pintarOps();
            aviso("🩺 La figura está abierta (" + sueltas.size() + (sueltas.size() == 1 ? " punta roja" : " puntas rojas") + "). Toque 🩺 Doctor");
            return;
        }
        revisarParametrico();
    }

    /** v6.6: 🩺 Doctor: busca dónde está abierta la figura, líneas repetidas o encimadas, y las arregla o deja que usted las arregle. */
    private void doctor() {
        if (boceto.modo != VistaBoceto.VER) listo2D();
        Boceto bb = hoja.b;
        List<Integer> sueltas = Editar2D.puntasSueltas(bb);
        boceto.sueltas = sueltas.isEmpty() ? null : sueltas;
        // líneas repetidas: las dos puntas en el mismo sitio
        List<Boceto.Ent> repetidas = new ArrayList<>();
        List<Boceto.Ent> ls = new ArrayList<>();
        for (Boceto.Ent e : bb.ents) if (e.tipo == Boceto.LINEA && !e.punteada) ls.add(e);
        for (int i = 0; i < ls.size(); i++) for (int j = i + 1; j < ls.size(); j++) {
            Boceto.Punto a1 = bb.puntos.get(ls.get(i).a), b1 = bb.puntos.get(ls.get(i).b), a2 = bb.puntos.get(ls.get(j).a), b2 = bb.puntos.get(ls.get(j).b);
            if (a1 == null || b1 == null || a2 == null || b2 == null) continue;
            boolean igual = Math.hypot(a1.x - a2.x, a1.y - a2.y) < 0.5 && Math.hypot(b1.x - b2.x, b1.y - b2.y) < 0.5
                    || Math.hypot(a1.x - b2.x, a1.y - b2.y) < 0.5 && Math.hypot(b1.x - a2.x, b1.y - a2.y) < 0.5;
            if (igual && !repetidas.contains(ls.get(j))) repetidas.add(ls.get(j));
        }
        boceto.invalidate();
        pintarOps();
        if (sueltas.isEmpty() && repetidas.isEmpty()) {
            aviso(figurasDe(hoja) > 0 ? "🩺 Todo bien: la figura está cerrada. Toque ✓ Listo para extruir" : "🩺 No hay figuras cerradas todavía");
            return;
        }
        List<double[]> par = Editar2D.parejasSueltas(bb, sueltas);
        StringBuilder sb = new StringBuilder();
        if (!sueltas.isEmpty()) {
            sb.append("• ").append(sueltas.size()).append(sueltas.size() == 1 ? " punta suelta" : " puntas sueltas").append(" (en rojo en el dibujo y en la lista)");
            for (double[] q : par) sb.append("\n   abierta ").append(Formula.n(Math.round(q[2] * 10) / 10.0)).append(" mm");
        }
        if (!repetidas.isEmpty()) sb.append(sb.length() > 0 ? "\n" : "").append("• ").append(repetidas.size()).append(repetidas.size() == 1 ? " línea repetida (una encima de otra)" : " líneas repetidas");
        AlertDialog.Builder bd = new AlertDialog.Builder(this).setTitle("🩺 Doctor del boceto").setMessage(sb.toString())
                .setNegativeButton("✏ La arreglo yo", (d, w) -> aviso("Lo rojo es lo que falta. En la lista de abajo está marcado con ⚠"));
        if (!par.isEmpty() || !repetidas.isEmpty()) bd.setPositiveButton("🩺 Arreglarla sola", (d, w) -> {
            antes();
            for (Boceto.Ent e : repetidas) bb.borrar(e);
            for (double[] q : par) if (bb.puntos.get((int) q[0]) != null && bb.puntos.get((int) q[1]) != null) bb.unirPuntos((int) q[0], (int) q[1]);
            bb.limpiarPuntos();
            boceto.sueltas = null;
            recalcular();
            List<Integer> quedan = Editar2D.puntasSueltas(bb);
            boceto.sueltas = quedan.isEmpty() ? null : quedan;
            pintarOps();
            aviso(quedan.isEmpty() ? "🩺 Listo: la figura quedó cerrada. Toque ✓ Listo para extruir" : "🩺 Quedan puntas que no tienen pareja: termínelas o bórrelas");
        });
        bd.show();
    }

    private void irAlMontaje() {
        int nf = figurasDe(hoja);
        if (!esMontaje()) {
            if (nf == 0) { aviso("🩺 El boceto no tiene ninguna figura cerrada: ciérrela para poder extruir"); return; }
            if (placasDe(hoja).isEmpty()) {
                extruirDe(hoja, LAMINA.equals(modo) && hoja.pieza < 0);   // como Inventor: al terminar sale Extruir (o Cortar si está sobre una cara)
                return;
            }
            mostrar(1);
            vista.encuadrar();
            recalcular();
            respaldo();
            aviso("🏁 " + usadoEn(hoja).replace(" · usado en ", "") + " ya se actualizó. Toque 💾 Guardar para dejarla en la librería");
            return;
        }
        vista.hojaResaltada = nf > 0 ? hoja.id : -1;
        mostrar(1);
        vista.encuadrar();
        recalcular();
        if (nf == 0) aviso("🏁 " + hoja.nombre + " terminado, pero no tiene figuras cerradas para extruir");
        else if (!placasDe(hoja).isEmpty()) aviso("🏁 " + hoja.nombre + " terminado: " + usadoEn(hoja).replace(" · usado en ", "") + " ya se actualizó");
        else {
            final Hoja h = hoja;
            new AlertDialog.Builder(this).setTitle("🏁 " + h.nombre + " terminado").setMessage("¿Qué hacemos con la figura?")
                    .setPositiveButton("⬆ Extruir", (d, w) -> extruirDe(h, false))
                    .setNeutralButton("📐 Lámina", (d, w) -> extruirDe(h, true))
                    .setNegativeButton("Después", (d, w) -> aviso("Cuando quiera: en el árbol toque ✏ del boceto y luego ✓ Listo"))
                    .show();
        }
    }

    /** ⬆ Extruir en el montaje: se escoge el boceto y se toca la figura sombreada. */
    private void extruir3D(boolean lam) {
        List<Hoja> c = new ArrayList<>();
        if (hoja != null && figurasDe(hoja) > 0 && !esDesarrollo(hoja)) c.add(hoja);
        for (Hoja h : hojas) if (h != hoja && figurasDe(h) > 0 && !esDesarrollo(h)) c.add(h);
        if (c.isEmpty()) { aviso("Primero haga un boceto con una figura cerrada (✏ Boceto)"); return; }
        if (c.size() == 1) { extruirDe(c.get(0), lam); return; }
        String[] nom = new String[c.size()];
        for (int i = 0; i < nom.length; i++) nom[i] = c.get(i).nombre + " · " + c.get(i).plano + usadoEn(c.get(i));
        new AlertDialog.Builder(this).setTitle("⬆ Extruir: ¿de qué boceto?").setItems(nom, (d, w) -> extruirDe(c.get(w), lam)).show();
    }

    /** v7.9: el boceto que vino de un plano de casa (sus muros se elevan todos de una vez). */
    private int murosDxf = -1;

    /** v7.9: el doctor une las puntas sueltas que quedaron a menos de «tol» mm (errores del dibujo). */
    private int cerrarHuequitos(Boceto b, double tol) {
        int n = 0;
        List<Integer> s = Editar2D.puntasSueltas(b);
        Set<Integer> hechos = new HashSet<>();
        for (int i = 0; i < s.size(); i++) {
            int a = s.get(i);
            if (hechos.contains(a)) continue;
            Boceto.Punto pa = b.puntos.get(a);
            if (pa == null) continue;
            int mejor = -1;
            double dm = tol;
            for (int j = 0; j < s.size(); j++) {
                int c = s.get(j);
                if (c == a || hechos.contains(c)) continue;
                Boceto.Punto pc = b.puntos.get(c);
                if (pc == null) continue;
                double d = Math.hypot(pc.x - pa.x, pc.y - pa.y);
                if (d <= dm) { dm = d; mejor = c; }
            }
            if (mejor < 0) continue;
            for (Boceto.Ent e : b.ents) { if (e.a == mejor) e.a = a; if (e.b == mejor) e.b = a; if (e.c == mejor) e.c = a; }
            hechos.add(a); hechos.add(mejor);
            n++;
        }
        if (n > 0) b.limpiarPuntos();
        return n;
    }

    /** v7.9: eleva todos los muros del plano a la altura que diga (cada tramo es una pieza «Muro»). */
    private void elevarMuros(Hoja h, List<List<Integer>> ls, List<double[][]> pols) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Altura de los muros (mm)"));
        EditText g = campoTexto("2500", "");
        l.addView(g);
        new AlertDialog.Builder(this).setTitle("🏠 Elevar los " + ls.size() + " tramos de muro").setView(l)
                .setPositiveButton("⬆ Elevar", (d, w) -> {
                    antes();
                    int k = 0, ult = -1;
                    for (int i = 0; i < ls.size(); i++) {
                        if (pols.get(i) == null) continue;
                        Editar2D.Figura f = new Editar2D.Figura();
                        f.borde = ls.get(i);
                        f.pol = pols.get(i);
                        Pieza p = nuevaPlaca(h, f, "Muro " + (++k), false, false, 3, 0, Teclado.tx(g), false);
                        ult = p.id;
                    }
                    escogida = ult;
                    boceto.ponerModo(VistaBoceto.VER);
                    mostrar(1);
                    vista.encuadrar();
                    recalcular();
                    respaldo();
                    aviso("✔ " + k + " tramos de muro elevados a " + Teclado.tx(g) + " mm. Si cambia la altura de uno, use PART");
                }).setNegativeButton("Cancelar", null).show();
    }

    private void extruirDe(Hoja h, boolean lam) {
        if (cambioHoja != h.id) cambioPendiente = null;
        List<double[][]> pols = new ArrayList<>();
        List<List<Integer>> ls = Editar2D.figuras(h.b, pols);
        if (ls.size() > 1 && h.id == murosDxf && !lam) { elevarMuros(h, ls, pols); return; }
        if (ls.size() == 1 && pols.get(0) != null) {
            Editar2D.Figura f = new Editar2D.Figura();
            f.borde = ls.get(0);
            f.pol = pols.get(0);
            dialogoExtruir(h, f, lam);
            return;
        }
        // v7.3: si está en el boceto, se escoge ahí mismo (se ve bien el dibujo): entre las dos figuras = tubo hueco
        if (pestana == 0 && h == hoja) {
            mostrar(0);
            boceto.encuadrar();
            VistaBoceto.Pedido p = pedido("Extruir", t -> {
                Editar2D.Figura f = Editar2D.figuraEn(h.b, t.get(0).x, t.get(0).y);
                if (f == null) { aviso("Ahí no hay figura cerrada. Toque adentro del área que quiere extruir"); extruirDe(h, lam); return; }
                lc.historial("EXTRUDE · " + (f.huecos.isEmpty() ? "figura llena" : "región con " + f.huecos.size() + (f.huecos.size() == 1 ? " hueco (tubo)" : " huecos")));
                dialogoExtruir(h, f, lam);
            }, "EXTRUDE · Toque adentro del área: entre los dos rectángulos = tubo hueco · adentro del pequeño = solo ese");
            p.linea = false;
            p.crudo = true;
            boceto.pedir(p);
            return;
        }
        mostrar(1);
        vista.hojaResaltada = h.id;
        vista.encuadrar();
        vista.invalidate();
        aviso("Toque adentro de la figura sombreada " + (lam ? "que va a ser la lámina" : "que quiere extruir") + " (atrás = cancelar)");
        vista.pideToque = (x, y) -> {
            float[] w = vista.enPlano(x, y, h.o, h.normal());
            double[] q = h.local(w);
            Editar2D.Figura f = Editar2D.figuraEn(h.b, q[0], q[1]);
            if (f == null) { aviso("Ahí no hay figura cerrada de " + h.nombre + ". Toque adentro de lo sombreado"); return; }
            vista.pideToque = null;
            dialogoExtruir(h, f, lam);
        };
    }

    private void borrar3D() {
        Pieza p = porId(escogida);
        if (p == null) { aviso("Toque primero la pieza que quiere borrar (o use 🗑 en el árbol de abajo)"); return; }
        eliminar(p);
    }

    private void borrarHoja(Hoja h) {
        Pieza pp = piezaPrincipal();
        if (!esMontaje() && pp != null && pp.hoja == h.id) {
            aviso("🔒 " + h.nombre + " hace la pieza: no se borra aquí. Para quitar la pieza completa, bórrela desde 📚 Librería");
            return;
        }
        List<Pieza> us = placasDe(h);
        String msg = "¿Borrar " + h.nombre + "?" + (us.isEmpty() ? "" : "\n\nLas piezas " + usadoEn(h).replace(" · usado en ", "") + " se quedan con la forma que tienen, pero ya no se pueden cambiar desde el boceto.");
        new AlertDialog.Builder(this).setMessage(msg).setPositiveButton("🗑 Borrar", (d, w) -> {
            antes();
            for (Pieza p : us) { p.entsContorno.clear(); p.entsAgujeros.clear(); p.hoja = -1; }
            hojas.remove(h);
            if (hojas.isEmpty()) hojas.add(Hoja.nueva(1, 0));
            if (hoja == h) { hoja = hojas.get(hojas.size() - 1); boceto.b = hoja.b; boceto.limpiarSeleccion(); }
            recalcular();
        }).setNegativeButton("Cancelar", null).show();
    }

    /** Una fila del árbol: el nombre y los botones 👁 ✏ 🗑. */
    private void filaArbol(String txt, int fondo, boolean escogido, boolean visible, Runnable tocar, Runnable ojo, Runnable lapiz, Runnable basura) {
        LinearLayout f = new LinearLayout(this);
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(escogido ? Color.BLACK : visible ? Color.WHITE : 0xFF90A4AE);
        t.setTextSize(14);
        t.setPadding(dp(10), dp(7), dp(8), dp(7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(escogido ? 0xFFFFB300 : fondo);
        g.setCornerRadius(dp(8));
        t.setBackground(g);
        t.setOnClickListener(v -> { cerrarOps(); tocar.run(); });   // v7.7: toca y se cierra la lista
        f.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView[] bs = {boton(visible ? "👁" : "◌", 0xFF37474F, ojo), boton("✏", 0xFF1E88E5, () -> { cerrarOps(); lapiz.run(); }), boton("🗑", 0xFFC62828, () -> { cerrarOps(); basura.run(); })};
        for (TextView b : bs) {
            b.setTextSize(15);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(42), -1);
            bp.leftMargin = dp(3);
            f.addView(b, bp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        lista.addView(f, lp);
    }

    private boolean hayPegada(Pieza p) {
        for (String x : p.amarres) if (x.startsWith("🔗 pegada a")) return true;
        return false;
    }

    /** Una fila de amarre en el árbol: el texto y 🗑 para quitarlo. */
    private void filaAmarre(Pieza p, String t) {
        LinearLayout f = new LinearLayout(this);
        TextView tx = new TextView(this);
        tx.setText("   " + t);
        tx.setTextColor(0xFFB2DFDB);
        tx.setTextSize(13);
        tx.setPadding(dp(10), dp(5), dp(8), dp(5));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF16302C);
        g.setCornerRadius(dp(8));
        tx.setBackground(g);
        tx.setOnClickListener(v -> { cerrarOps(); escogida = p.id; vista.escogida = escogida; vista.invalidate(); pintarLista(); });
        f.addView(tx, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView b = boton("🗑", 0xFFC62828, () -> {
            if (t.equals("📌 fija")) { antes(); p.fija = false; recalcular(); aviso("🔓 " + p.nombre() + " ya se puede mover"); }
            else quitarAmarre(p, t);
        });
        b.setTextSize(15);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(42), -1);
        bp.leftMargin = dp(3);
        f.addView(b, bp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        lista.addView(f, lp);
    }

    // ---------------- v7: árbol como el de Inventor ----------------

    /** Una pieza que salió de un boceto puesto sobre la cara de otra pieza (saliente / elevación). */
    private Pieza salienteDe(Pieza q) {
        if (q.tipo != Pieza.PLACA) return null;
        Hoja h = porHoja(q.hoja);
        if (h == null || h.pieza < 0 || h.pieza == q.id) return null;
        return porId(h.pieza);
    }

    /** El árbol de la pieza: la pieza, su boceto, su extrusión y debajo cada perforación, corte o saliente con su propio boceto.
     *  Tocar un renglón lo abre (el boceto se abre para arreglarlo). */
    private void arbolInventor() {
        double kgTotal = 0;   // v7.5: peso aproximado de todo
        if (!CASA.equals(modo)) for (Pieza x : piezas) if (!x.oculta) kgTotal += x.pesoKg();
        tituloArbol("🌳 Árbol de operaciones · toque un renglón para abrirlo" + (kgTotal > 0.0005 ? " · ⚖ ≈ " + Pieza.kg(kgTotal) + " en total" : ""));
        // v7.7: lista de tornillos (cantidad por referencia)
        Map<String, Integer> tor = new LinkedHashMap<>();
        for (Pieza x : piezas) for (Pieza.Hueco hu : x.huecos) if (hu.tornillo != null) tor.merge(hu.tornillo.replace(" · rosca", "").replace(" · pasante", ""), 1, Integer::sum);
        if (!tor.isEmpty()) {
            StringBuilder sb = new StringBuilder("🔩 Tornillos (lista de materiales):");
            for (Map.Entry<String, Integer> en : tor.entrySet()) sb.append("\n   ").append(en.getValue()).append(" × ").append(en.getKey());
            tituloArbol(sb.toString());
        }
        Set<Integer> usadas = new HashSet<>();
        for (Pieza p : piezas) {
            if (salienteDe(p) != null) continue;
            filaArbol((p.lamina ? "📐 " : p.tipo == Pieza.PLACA ? "🧊 " : "") + resumen(p), p.tipo == Pieza.PLACA ? 0xFF123044 : p.tipo == 3 ? 0xFF4E3B1A : p.tipo == 4 ? 0xFF37474F : 0xFF1E3A34,
                    p.id == escogida, !p.oculta,
                    () -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); pintarLista(); },
                    () -> { p.oculta = !p.oculta; if (p.oculta && escogida == p.id) escogida = -1; vista.escogida = escogida; vista.invalidate(); pintarLista(); },
                    () -> { escogida = p.id; vista.escogida = escogida; vista.invalidate(); editar(p); },
                    () -> eliminar(p));
            Hoja hb = porHoja(p.hoja);
            if (hb != null) { usadas.add(hb.id); filaBoceto(hb, "   ↳ ✏ " + hb.nombre + " · forma de " + p.nombre()); }
            if (p.tipo == Pieza.PLACA && !p.lamina)
                filaArbol("   ↳ ⬆ Extrusión · " + Pieza.n(p.largo) + " mm" + (p.f.containsKey("largo") ? " (= " + p.f.get("largo") + ")" : ""), 0xFF1B3A4B, false, true,
                        () -> cambiarLargo(p), () -> aviso("Para no ver la pieza, use 👁 en su renglón"), () -> cambiarLargo(p),
                        () -> aviso("🔒 La extrusión hace la pieza. Para quitarla, borre la pieza"));
            int k = 1;
            for (Pieza.Hueco hu : new ArrayList<>(p.huecos)) {
                Hoja hh = porHoja(hu.hoja);
                String t = "   ↳ ⬤ Perforación " + k++ + " · " + (hu.tipo == 4 ? "" : hu.texto() + " · ") + (hu.pasante ? "pasante" : hu.hondo > 0 ? "hondo " + Pieza.n(hu.hondo) : "solo esa cara")
                        + (hu.tornillo != null ? "\n        🔩 " + hu.tornillo : "");
                filaArbol(t, 0xFF2B2B3A, false, true, () -> editarOperacion(p, hu, null), () -> aviso("Para no verla, apague su boceto"), () -> editarOperacion(p, hu, null),
                        () -> new AlertDialog.Builder(this).setMessage("¿Borrar esta perforación de " + p.nombre() + "?").setPositiveButton("🗑 Borrar", (d, w) -> { antes(); p.huecos.remove(hu); recalcular(); }).setNegativeButton("Dejarla", null).show());
                if (hh != null) { usadas.add(hh.id); filaBoceto(hh, "        ↳ ✏ " + hh.nombre + " · ubicación y medidas"); }
            }
            for (Pieza.Corte co : new ArrayList<>(p.cortes)) {
                Hoja hh = porHoja(co.hoja);
                String t = "   ↳ ✂ Corte " + k++ + " · " + (co.pasante ? "pasante" : "hondo " + Pieza.n(co.hondo));
                filaArbol(t, 0xFF3A2B2B, false, true, () -> editarOperacion(p, null, co), () -> aviso("Para no verlo, apague su boceto"), () -> editarOperacion(p, null, co),
                        () -> new AlertDialog.Builder(this).setMessage("¿Borrar este corte de " + p.nombre() + "?").setPositiveButton("🗑 Borrar", (d, w) -> { antes(); p.cortes.remove(co); recalcular(); }).setNegativeButton("Dejarlo", null).show());
                if (hh != null) { usadas.add(hh.id); filaBoceto(hh, "        ↳ ✏ " + hh.nombre + " · ubicación y medidas"); }
            }
            for (Pieza q : piezas) {
                if (salienteDe(q) != p) continue;
                Hoja hq = porHoja(q.hoja);
                filaArbol("   ↳ ⬆ Saliente " + k++ + " · " + q.nombre() + " · " + Pieza.n(q.largo) + " mm", 0xFF1E3A34, q.id == escogida, !q.oculta,
                        () -> editarSaliente(p, q),
                        () -> { q.oculta = !q.oculta; vista.invalidate(); pintarLista(); },
                        () -> editarSaliente(p, q), () -> eliminar(q));
                if (hq != null) { usadas.add(hq.id); filaBoceto(hq, "        ↳ ✏ " + hq.nombre + " · forma y ubicación"); }
            }
            if (p.lamina && !p.dobleces.isEmpty()) for (int i = 0; i < p.dobleces.size(); i++) filaDoblez(p, p.dobleces.get(i), i);
        }
        List<Hoja> sueltas = new ArrayList<>();
        for (Hoja h : hojas) if (!usadas.contains(h.id) && !h.b.vacio()) sueltas.add(h);
        if (!sueltas.isEmpty()) {
            tituloArbol("✏ Bocetos que todavía no hacen nada");
            for (Hoja h : sueltas) filaBoceto(h, "✏ " + h.nombre + " · " + h.plano);
        }
    }

    /** Un renglón de boceto: tocarlo lo abre para arreglarlo (como Inventor). */
    private void filaBoceto(Hoja h, String txt) {
        filaArbol(txt, 0xFF1A2F4A, vista.hojaResaltada == h.id, h.visible,
                () -> abrirHoja(h),
                () -> { h.visible = !h.visible; vista.invalidate(); pintarLista(); },
                () -> abrirHoja(h), () -> borrarHoja(h));
    }

    private void cambiarLargo(Pieza p) {
        String antesTxt = p.f.containsKey("largo") ? p.f.get("largo") : Pieza.n(p.largo);
        Teclado.pedirFormula(this, "Largo de la extrusión de " + p.nombre() + " (mm o fórmula)", antesTxt, t -> {
            if (t == null || t.trim().isEmpty()) return;
            antes();
            leerCampo(p, "largo", t.trim());
            if (p.largo <= 0) p.largo = 1;
            recalcular();
        });
    }

    /** v7: un saliente (elevación sobre la cara de otra pieza): su boceto, su largo, o cambiarlo a perforación. */
    private void editarSaliente(Pieza base, Pieza q) {
        Hoja hq = porHoja(q.hoja);
        List<String> op = new ArrayList<>();
        List<Runnable> ac = new ArrayList<>();
        if (hq != null) { op.add("✏ Ir a su boceto (forma y ubicación)"); ac.add(() -> abrirHoja(hq)); }
        op.add("📏 Largo del saliente: " + Pieza.n(q.largo) + " mm"); ac.add(() -> cambiarLargo(q));
        if (hq != null) {
            op.add("🔁 Cambiar a perforación (que perfore " + base.nombre() + ")"); ac.add(() -> {
                cambioHoja = hq.id;
                cambioPendiente = () -> {
                    for (Pieza h : piezas) if (h.padre == q.id) soltarEnSuPuesto(h);
                    piezas.remove(q);
                    if (escogida == q.id) escogida = base.id;
                };
                pedirElevacion = false;
                extruirDe(hq, false);
            });
        }
        op.add("🗑 Borrar el saliente"); ac.add(() -> eliminar(q));
        new AlertDialog.Builder(this).setTitle("⬆ Saliente " + q.nombre() + " sobre " + base.nombre())
                .setItems(op.toArray(new String[0]), (d, w) -> ac.get(w).run()).show();
    }

    // ---------------- v7.1: capas que no se imprimen, imprimir el 3D, unir y soltar perfiles ----------------

    /** Los que forman un solo perfil con esta pieza (ella incluida). */
    private List<Pieza> unidos(Pieza p) {
        List<Pieza> r = new ArrayList<>();
        if (p.unido == null || p.unido.isEmpty()) { r.add(p); return r; }
        for (Pieza q : piezas) if (p.unido.equals(q.unido)) r.add(q);
        return r;
    }

    /** 👁 se ve o no en pantalla; 🖨 sale o no en el PDF y la imagen (como apagar un layer solo para imprimir). */
    private void capasImprimir() {
        String[] nom = new String[piezas.size()];
        boolean[] sale = new boolean[piezas.size()];
        for (int i = 0; i < nom.length; i++) { Pieza p = piezas.get(i); nom[i] = p.nombre() + (p.unido.isEmpty() ? "" : " · 🔗 " + p.unido) + (p.oculta ? " · apagada" : ""); sale[i] = !p.noImprimir; }
        new AlertDialog.Builder(this).setTitle("🖨 Marque lo que SÍ sale impreso")
                .setMultiChoiceItems(nom, sale, (d, w, si) -> sale[w] = si)
                .setPositiveButton("✔ Listo", (d, w) -> {
                    antes();
                    int no = 0;
                    for (int i = 0; i < sale.length; i++) { piezas.get(i).noImprimir = !sale[i]; if (!sale[i]) no++; }
                    recalcular();
                    aviso(no == 0 ? "🖨 Todo sale impreso" : "🖨 " + no + (no == 1 ? " pieza no sale" : " piezas no salen") + " en el PDF ni en la imagen (en pantalla sí se ven)");
                }).setNegativeButton("Cancelar", null).show();
    }

    /** La vista 3D tal como se ve, sin lo marcado «no imprimir»: 0 PDF carta · 1 PNG carta · 2 WhatsApp (PNG y PDF). */
    private void imprimir3D(int como) {
        try {
            int w = Math.max(1, vista.getWidth()), h = Math.max(1, vista.getHeight());
            android.graphics.Bitmap vb = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            vista.imprimiendo = true;
            try { vista.draw(new Canvas(vb)); } finally { vista.imprimiendo = false; vista.invalidate(); }
            String titulo = "ChpWork · " + etiquetaModo().replaceAll("^[^A-Za-zÁÉÍÓÚ]+", "") + " · proyecto " + proyectoAct();
            String base = "ChpWork_3D_" + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date());
            List<Uri> us = new ArrayList<>();
            Uri pdfU = null;
            if (como != 1) {
                PdfDocument doc = new PdfDocument();
                PdfDocument.Page pg = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, 1).create());
                hoja3D(pg.getCanvas(), vb, titulo);
                doc.finishPage(pg);
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, base + ".pdf");
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
                pdfU = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                try (OutputStream o = getContentResolver().openOutputStream(pdfU)) { doc.writeTo(o); }
                doc.close();
            }
            if (como != 0) {
                android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(1275, 1650, android.graphics.Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bm);
                c.drawColor(Color.WHITE);
                c.scale(1275f / 612f, 1650f / 792f);
                hoja3D(c, vb, titulo);
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, base + ".png");
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                try (OutputStream o = getContentResolver().openOutputStream(u)) { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); }
                bm.recycle();
                us.add(u);
            }
            vb.recycle();
            if (como == 0) {
                aviso("✔ PDF en Descargas/MiBarra/ChpWork");
                try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(pdfU, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (Exception ignored) { }
                return;
            }
            if (como == 1) { aviso("✔ PNG en Descargas/MiBarra/ChpWork"); return; }
            if (pdfU != null) us.add(pdfU);
            Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(us)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent wa = new Intent(i).setPackage("com.whatsapp");
            try { startActivity(wa); } catch (Exception e) { try { startActivity(Intent.createChooser(i, "Enviar la vista 3D")); } catch (Exception ignored) { } }
        } catch (Exception e) {
            aviso("No se pudo hacer el archivo de la vista 3D");
        }
    }

    private void hoja3D(Canvas c, android.graphics.Bitmap vb, String titulo) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setFakeBoldText(true);
        p.setTextSize(12);
        c.drawText(titulo, 36, 40, p);
        float esc = Math.min(540f / vb.getWidth(), 700f / vb.getHeight());
        android.graphics.RectF r = new android.graphics.RectF(36, 56, 36 + vb.getWidth() * esc, 56 + vb.getHeight() * esc);
        c.drawBitmap(vb, null, r, new Paint(Paint.FILTER_BITMAP_FLAG));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.8f);
        c.drawRect(r, p);
    }

    /** 🔗 Unir: se escogen los perfiles que no necesitan moverse y quedan como uno solo (con su nombre). */
    private void unirPerfiles() {
        String[] nom = new String[piezas.size()];
        boolean[] sel = new boolean[piezas.size()];
        for (int i = 0; i < nom.length; i++) { Pieza p = piezas.get(i); nom[i] = p.nombre() + (p.unido.isEmpty() ? "" : " · ya unido en «" + p.unido + "»"); sel[i] = p.id == escogida; }
        new AlertDialog.Builder(this).setTitle("🔗 ¿Cuáles perfiles se unen?")
                .setMultiChoiceItems(nom, sel, (d, w, si) -> sel[w] = si)
                .setPositiveButton("Siguiente", (d, w) -> {
                    int n = 0;
                    for (boolean b : sel) if (b) n++;
                    if (n < 2) { aviso("Escoja por lo menos 2 perfiles"); return; }
                    int k = 1;
                    Set<String> ya = new HashSet<>();
                    for (Pieza p : piezas) ya.add(p.unido);
                    while (ya.contains("P" + (piezas.size() + k))) k++;
                    EditText e = campoTexto("P" + (piezas.size() + k), "Nombre del perfil unido");
                    new AlertDialog.Builder(this).setTitle("Nombre del perfil unido").setView(e).setPositiveButton("🔗 Unir", (d2, w2) -> {
                        String un = limpio(Teclado.tx(e));
                        if (un.isEmpty()) { aviso("Escriba un nombre"); return; }
                        antes();
                        for (int i = 0; i < sel.length; i++) if (sel[i]) piezas.get(i).unido = un;
                        recalcular();
                        aviso("🔗 «" + un + "»: " + "ya se mueven juntos como un solo perfil. ✂ Soltar los vuelve a separar");
                    }).setNegativeButton("Cancelar", null).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** ✂ Soltar: los perfiles unidos vuelven a ser piezas aparte (con sus amarres). */
    private void soltarPerfiles() {
        List<String> grupos = new ArrayList<>();
        for (Pieza p : piezas) if (!p.unido.isEmpty() && !grupos.contains(p.unido)) grupos.add(p.unido);
        if (grupos.isEmpty()) { aviso("No hay perfiles unidos"); return; }
        new AlertDialog.Builder(this).setTitle("✂ ¿Cuál perfil unido suelta?").setItems(grupos.toArray(new String[0]), (d, w) -> {
            antes();
            String g = grupos.get(w);
            for (Pieza p : piezas) if (g.equals(p.unido)) p.unido = "";
            recalcular();
            aviso("✂ «" + g + "» quedó suelto: cada perfil se maneja aparte");
        }).show();
    }

    private void tituloArbol(String txt) {
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(0xFFB0BEC5);
        t.setTextSize(13);
        t.setPadding(dp(6), dp(8), dp(6), dp(2));
        lista.addView(t);
    }

    /** Editar una placa: grueso, sitio, borrar. */
    private void editarPlaca(Pieza p) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        l.addView(etiqueta("Nombre de la pieza"));
        EditText tn = campoTexto(p.nombre(), "");
        l.addView(tn);
        l.addView(etiqueta("Grueso (mm o fórmula)"));
        EditText g = campoTexto(p.f.containsKey("largo") ? p.f.get("largo") : Pieza.n(p.largo), "");
        l.addView(g);
        final int[] lado = {p.alReves ? 1 : 0};
        if (p.marco != null) {
            l.addView(etiqueta("Hacia dónde sale del plano"));
            grupoBotones(l, new String[]{"⬆ Para arriba", "⬇ Para abajo"}, lado, 2, null);
        }
        l.addView(etiqueta("Corrida en X, Y, Z (mm)"));
        EditText x = campoTexto(Pieza.n(p.cx), ""), y = campoTexto(Pieza.n(p.cy), ""), z = campoTexto(Pieza.n(p.cz), "");
        l.addView(x); l.addView(y); l.addView(z);
        l.addView(etiqueta(p.huecos.size() + " huecos perforados · " + p.agujeros.size() + " huecos del boceto"));
        new AlertDialog.Builder(this).setTitle("✏ " + p.nombre() + " (placa)").setView(l)
                .setPositiveButton("Guardar", (d, w) -> {
                    antes();
                    String tt = Teclado.tx(tn).trim();
                    if (!tt.equals(p.nombre())) p.titulo = tt;
                    p.alReves = lado[0] == 1;
                    leerCampo(p, "largo", Teclado.tx(g));
                    leerCampo(p, "cx", Teclado.tx(x));
                    leerCampo(p, "cy", Teclado.tx(y));
                    leerCampo(p, "cz", Teclado.tx(z));
                    recalcular();
                })
                .setNeutralButton(porHoja(p.hoja) != null ? "✏ Su boceto" : "🗑 Eliminar", (d, w) -> { Hoja h = porHoja(p.hoja); if (h != null) abrirHoja(h); else eliminar(p); })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Versión 3: en una sola ventana: el punto, la cara donde se pega y la separación, con un dibujito de muestra. */
    private void dialogoAmarre(Pieza p, Pieza padre) {
        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), dp(4));
        sv.addView(l);
        final int[] punto = {p.padre == padre.id ? p.punto : 1};
        final int[] cara = {p.padre == padre.id ? p.cara : 0};
        View[] muestra = new View[1];
        l.addView(etiqueta("1. En qué punto de " + padre.nombre()));
        grupoBotones(l, new String[]{"Inicio", "Final", "A medida"}, punto, 3, () -> muestra[0].invalidate());
        EditText am = campoTexto(p.padre == padre.id ? (p.f.containsKey("aMm") ? p.f.get("aMm") : Pieza.n(p.aMm)) : "0", "");
        l.addView(etiqueta("Medida desde el inicio (mm o fórmula), si escogió «A medida»"));
        l.addView(am);
        l.addView(etiqueta("2. En qué cara de " + padre.nombre() + " se pega"));
        grupoBotones(l, new String[]{"Arriba", "Abajo", "Punta", "Izquierda", "Derecha", "Centrado"}, cara, 3, () -> muestra[0].invalidate());
        l.addView(etiqueta("3. Separación (luz libre, mm o fórmula)"));
        EditText se = campoTexto(p.padre == padre.id ? (p.f.containsKey("sep") ? p.f.get("sep") : Pieza.n(p.sep)) : "0", "");
        l.addView(se);
        muestra[0] = new View(this) {
            private final Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                c.drawColor(0xFF0D1117);
                float y0 = h * 0.55f, alto = h * 0.2f, x0 = w * 0.08f, x1 = w * 0.92f;
                pp.setColor(0xFF26A69A);
                c.drawRect(x0, y0, x1, y0 + alto, pp);
                pp.setTextSize(dp(12));
                pp.setColor(Color.WHITE);
                c.drawText(padre.nombre(), (x0 + x1) / 2 - dp(8), y0 + alto / 2 + dp(4), pp);
                int k = cara[0];
                float cw = alto * 0.9f, ch = h * 0.34f;
                float px = punto[0] == 0 ? x0 : punto[0] == 1 ? x1 : (x0 + x1) / 2;
                float cx = px - cw / 2, cy;
                String nota = "";
                switch (k) {
                    case 1: cy = y0 - ch; break;
                    case 2: cy = y0 + alto; break;
                    case 3: cy = y0 + alto / 2 - ch / 2; nota = " (al lado izquierdo)"; break;
                    case 4: cy = y0 + alto / 2 - ch / 2; nota = " (al lado derecho)"; break;
                    case 5: cy = y0 + alto / 2 - ch / 2; cx = punto[0] == 0 ? x0 - cw : x1; break;
                    default: cy = y0 + alto / 2 - ch / 2; nota = " (en el eje)";
                }
                pp.setColor(k == 3 || k == 4 ? 0x99FFB300 : 0xFFFFB300);
                c.drawRect(cx, cy, cx + cw, cy + ch, pp);
                pp.setColor(Color.WHITE);
                c.drawText(p.nombre() + " " + Pieza.CARAS_UNION[k].toLowerCase() + nota, dp(6), dp(16), pp);
            }
        };
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(110));
        mp.topMargin = dp(8);
        l.addView(muestra[0], mp);
        new AlertDialog.Builder(this).setTitle("🔗 Amarrar " + p.nombre() + " a " + padre.nombre()).setView(sv)
                .setPositiveButton("Amarrar", (d2, w2) -> {
                    antes();
                    p.padre = padre.id;
                    p.punto = punto[0];
                    p.cara = cara[0];
                    p.cx = p.cy = p.cz = 0;
                    p.f.remove("cx"); p.f.remove("cy"); p.f.remove("cz");
                    leerCampo(p, "aMm", Teclado.tx(am));
                    leerCampo(p, "sep", Teclado.tx(se));
                    vista.encuadrar();
                    recalcular();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Botones para escoger una opción (la escogida queda en naranja). Las opciones van en el orden de los valores: "Arriba" = 1… */
    private void grupoBotones(LinearLayout l, String[] ops, int[] valor, int columnas, Runnable alCambiar) {
        // la cara: los textos están en orden de pantalla; el valor real sale de CARAS_UNION
        List<TextView> bs = new ArrayList<>();
        LinearLayout fila = null;
        for (int i = 0; i < ops.length; i++) {
            if (i % columnas == 0) {
                fila = new LinearLayout(this);
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(42));
                fp.topMargin = dp(4);
                l.addView(fila, fp);
            }
            int v = Arrays.asList(Pieza.CARAS_UNION).indexOf(ops[i]);
            if (v < 0) v = i;
            final int val = v;
            TextView t = boton(ops[i], 0xFF455A64, null);
            t.setTag(val);
            t.setOnClickListener(x -> {
                valor[0] = val;
                for (TextView o : bs) colorear(o, ((Integer) o.getTag()) == valor[0] ? 0xFFFF8F00 : 0xFF455A64);
                if (alCambiar != null) alCambiar.run();
            });
            bs.add(t);
            fila.addView(t, peso());
        }
        for (TextView o : bs) colorear(o, ((Integer) o.getTag()) == valor[0] ? 0xFFFF8F00 : 0xFF455A64);
    }

    /** Un campo de la pieza: número fijo o fórmula de la tablita. */
    private void leerCampo(Pieza p, String k, String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) return;
        Double n = Formula.numero(t);
        if (n != null) { p.ponerCampo(k, n.floatValue()); p.f.remove(k); return; }
        fijos();
        medidas.calcular();
        try {
            double v = medidas.evaluar(t);
            p.ponerCampo(k, (float) v);
            p.f.put(k, t);
        } catch (Exception e) {
            aviso("⚠ " + p.nombre() + ": la fórmula «" + t + "» no sirve: " + e.getMessage());
        }
    }

    // ---------------- Formulario de una pieza ----------------

    private EditText numero(LinearLayout l, String etiqueta, float valor, boolean signo) {
        TextView t = new TextView(this);
        t.setText(etiqueta);
        t.setTextColor(0xFFFFD54A);
        t.setTextSize(13);
        t.setPadding(0, dp(8), 0, 0);
        l.addView(t);
        EditText e = new EditText(this);
        e.setTextSize(17);
        Teclado.numero(this, e, etiqueta, Pieza.n(valor));   // v6.6
        l.addView(e);
        return e;
    }

    /** Casilla que acepta número o fórmula (el teclado normal, para poder escribir nombres). */
    private EditText numeroOFormula(LinearLayout l, String etiqueta, Pieza p, String k) {
        TextView t = new TextView(this);
        t.setText(etiqueta);
        t.setTextColor(0xFFFFD54A);
        t.setTextSize(13);
        t.setPadding(0, dp(8), 0, 0);
        l.addView(t);
        EditText e = new EditText(this);
        String f = p.f.get(k);
        e.setTextSize(17);
        e.setSingleLine(true);
        Teclado.numero(this, e, etiqueta, f != null ? f : Pieza.n(p.campo(k)));   // v6.6
        l.addView(e);
        return e;
    }

    private EditText[] filaNumeros(LinearLayout l, String[] etiquetas, float[] valores, boolean signo) {
        LinearLayout fila = new LinearLayout(this);
        EditText[] r = new EditText[etiquetas.length];
        for (int i = 0; i < etiquetas.length; i++) {
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            r[i] = numero(c, etiquetas[i], valores[i], signo);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.setMargins(0, 0, dp(6), 0);
            fila.addView(c, p);
        }
        l.addView(fila);
        return r;
    }

    private Spinner lista(LinearLayout l, String etiqueta, String[] items, int sel) {
        TextView t = new TextView(this);
        t.setText(etiqueta);
        t.setTextColor(0xFFFFD54A);
        t.setTextSize(13);
        t.setPadding(0, dp(8), 0, 0);
        l.addView(t);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        s.setSelection(Math.max(0, Math.min(items.length - 1, sel)));
        l.addView(s, new LinearLayout.LayoutParams(-1, dp(48)));
        return s;
    }

    private static float leer(EditText e, float porDefecto) {
        try { return Float.parseFloat(Teclado.tx(e).trim().replace(',', '.')); } catch (Exception x) { return porDefecto; }
    }

    private static String[] nombresMedidas(int tipo) {
        Object[][] m = Pieza.MEDIDAS[tipo];
        String[] r = new String[m.length + 1];
        for (int i = 0; i < m.length; i++) r[i] = (String) m[i][0];
        r[m.length] = "Otra medida (escríbala abajo)";
        return r;
    }

    private void titulo(LinearLayout l, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(16), 0, dp(2));
        l.addView(t);
    }

    private void editar(Pieza original) {
        if (original != null && original.tipo == Pieza.PLACA) { editarPlaca(original); return; }
        final boolean nueva = original == null;
        final Pieza p;
        if (nueva) {
            p = new Pieza();
            p.id = nuevoId();
            Pieza ult = piezas.isEmpty() ? null : piezas.get(piezas.size() - 1);
            if (ult != null && ult.tipo != Pieza.PLACA) {   // por comodidad: la nueva sale igual a la anterior y pegada a su final (versión 6: no si la anterior es placa)
                p.tipo = ult.tipo; p.medida = ult.medida; p.a = ult.a; p.b = ult.b; p.t = ult.t; p.calibre = ult.calibre;
                p.padre = ult.id; p.punto = 1;
            }
        } else p = original;

        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), dp(10));
        sv.addView(l);
        if (!nueva) {
            // versión 4.2: dónde queda la pieza (se calcula sola)
            float[] ini = p.inicio(mapaPiezas(), 0), d = p.direccion();
            TextView co = etiqueta("Inicio X, Y, Z: " + Pieza.n(r1(ini[0])) + ", " + Pieza.n(r1(ini[1])) + ", " + Pieza.n(r1(ini[2]))
                    + "\nFinal X, Y, Z: " + Pieza.n(r1(ini[0] + d[0] * p.largo)) + ", " + Pieza.n(r1(ini[1] + d[1] * p.largo)) + ", " + Pieza.n(r1(ini[2] + d[2] * p.largo))
                    + "\nLargo de corte (punta larga): " + Pieza.n(r1(p.largoCorte())) + " mm");
            co.setTextColor(0xFF90A4AE);
            l.addView(co);
        }

        titulo(l, "1. El perfil");
        Spinner sTipo = lista(l, "Perfil", Pieza.TIPOS, p.tipo);
        int iMed = Arrays.asList(nombresMedidas(p.tipo)).indexOf(p.medida);
        Spinner sMed = lista(l, "Medida", nombresMedidas(p.tipo), iMed < 0 ? Pieza.MEDIDAS[p.tipo].length : iMed);
        EditText[] dims = filaNumeros(l, new String[]{"Ancho mm", "Alto mm", "Espesor mm"}, new float[]{p.a, p.b, p.t}, false);
        TextView tc = new TextView(this);
        tc.setText("Calibre (para pedirlo en la ferretería)");
        tc.setTextColor(0xFFFFD54A);
        tc.setTextSize(13);
        tc.setPadding(0, dp(8), 0, 0);
        l.addView(tc);
        EditText eCal = new EditText(this);
        eCal.setText(p.calibre);
        Teclado.letras(this, eCal);
        l.addView(eCal);
        final int[] tipoAntes = {p.tipo};
        sTipo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                if (pos == tipoAntes[0]) return;
                tipoAntes[0] = pos;
                sMed.setAdapter(new ArrayAdapter<>(InventorActivity.this, android.R.layout.simple_spinner_dropdown_item, nombresMedidas(pos)));
                sMed.setSelection(Math.min(2, Pieza.MEDIDAS[pos].length - 1));
                eCal.setText(pos <= 2 ? "Cal 18" : "");
            }
            @Override public void onNothingSelected(AdapterView<?> a) {}
        });
        sMed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                Object[][] m = Pieza.MEDIDAS[sTipo.getSelectedItemPosition()];
                if (pos >= m.length) return;
                dims[0].setText(Pieza.n((Float) m[pos][1]));
                dims[1].setText(Pieza.n((Float) m[pos][2]));
                dims[2].setText(Pieza.n((Float) m[pos][3]));
            }
            @Override public void onNothingSelected(AdapterView<?> a) {}
        });

        titulo(l, "2. Largo y hacia dónde va");
        EditText eLargo = numeroOFormula(l, "Largo de corte (mm o fórmula, ej. ancho - 2*tubo)", p, "largo");
        if (!nueva && p.marco != null) {
            TextView gl = etiqueta("⟳ Esta pieza está girada libre. Si cambia la dirección, la inclinación o el giro, se endereza.");
            gl.setTextColor(0xFFFFD54A);
            l.addView(gl);
        }
        Spinner sDir = lista(l, "Dirección", Pieza.DIRS, p.dir);
        EditText eIncl = numero(l, "Inclinación (grados, 0 = derecho)", p.incl, true);
        Spinner sGiro = lista(l, "Girar la sección (para ángulo o platina)", new String[]{"0°", "90°", "180°", "270°"}, p.giro);

        titulo(l, "3. Dónde se une");
        Set<Integer> no = nueva ? new HashSet<>() : descendientes(p.id);
        List<Pieza> posibles = new ArrayList<>();
        for (Pieza x : piezas) if (x != p && !no.contains(x.id)) posibles.add(x);
        String[] nomPadres = new String[posibles.size() + 1];
        nomPadres[0] = "En el punto 0 (suelta)";
        int selPadre = 0;
        for (int i = 0; i < posibles.size(); i++) {
            nomPadres[i + 1] = posibles.get(i).nombre() + " · " + posibles.get(i).referencia();
            if (posibles.get(i).id == p.padre) selPadre = i + 1;
        }
        Spinner sPadre = lista(l, "Va pegada a", nomPadres, selPadre);
        Spinner sPunto = lista(l, "En qué punto de esa pieza", new String[]{"Al inicio", "Al final", "A una medida del inicio"}, p.punto);
        Spinner sCara = lista(l, "En qué cara de esa pieza se pega", Pieza.CARAS_UNION, p.cara);
        EditText eAmm = numeroOFormula(l, "Medida desde el inicio (mm o fórmula), si escogió «a una medida»", p, "aMm");
        EditText eSep = numeroOFormula(l, "Separación (mm o fórmula) — luz entre las dos piezas", p, "sep");
        EditText eCx = numeroOFormula(l, "Correr X (mm o fórmula)", p, "cx");
        EditText eCy = numeroOFormula(l, "Correr Y (mm o fórmula)", p, "cy");
        EditText eCz = numeroOFormula(l, "Correr Z (mm o fórmula)", p, "cz");

        titulo(l, "4. Cortes de las puntas");
        EditText[] cortes = filaNumeros(l, new String[]{"Inicio (°)", "Final (°)"}, new float[]{p.corteIni, p.corteFin}, true);

        titulo(l, "5. Huecos y ranuras");
        LinearLayout cajaHuecos = new LinearLayout(this);
        cajaHuecos.setOrientation(LinearLayout.VERTICAL);
        l.addView(cajaHuecos);
        List<Object[]> filasHueco = new ArrayList<>();
        for (Pieza.Hueco h : p.huecos) agregarFilaHueco(cajaHuecos, filasHueco, h);
        TextView masH = boton("➕ Agregar hueco", 0xFF37474F, () -> agregarFilaHueco(cajaHuecos, filasHueco, new Pieza.Hueco()));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(44));
        mp.topMargin = dp(6);
        l.addView(masH, mp);

        new AlertDialog.Builder(this).setTitle(nueva ? "➕ Pieza nueva " + p.nombre() : "✏ " + p.nombre()).setView(sv)
                .setPositiveButton("Listo", (d, w) -> {
                    antes();
                    p.tipo = sTipo.getSelectedItemPosition();
                    int im = sMed.getSelectedItemPosition();
                    p.a = Math.max(1, leer(dims[0], p.a));
                    p.b = Math.max(1, leer(dims[1], p.b));
                    p.t = Math.max(0.3f, leer(dims[2], p.t));
                    p.medida = im < Pieza.MEDIDAS[p.tipo].length ? (String) Pieza.MEDIDAS[p.tipo][im][0]
                            : Pieza.n(p.a) + "x" + Pieza.n(p.b) + " mm";
                    p.calibre = Teclado.tx(eCal);
                    leerCampo(p, "largo", Teclado.tx(eLargo));
                    if (p.largo <= 0) p.largo = 1000;
                    boolean cambioDir = sDir.getSelectedItemPosition() != p.dir || Math.abs(leer(eIncl, 0) - p.incl) > 0.01f || sGiro.getSelectedItemPosition() != p.giro;
                    p.dir = sDir.getSelectedItemPosition();
                    p.incl = leer(eIncl, 0);
                    p.giro = sGiro.getSelectedItemPosition();
                    if (cambioDir) p.marco = null;
                    int ip = sPadre.getSelectedItemPosition();
                    p.padre = ip == 0 ? -1 : posibles.get(ip - 1).id;
                    p.punto = sPunto.getSelectedItemPosition();
                    p.cara = p.padre < 0 ? 0 : sCara.getSelectedItemPosition();
                    leerCampo(p, "aMm", Teclado.tx(eAmm));
                    leerCampo(p, "sep", Teclado.tx(eSep));
                    leerCampo(p, "cx", Teclado.tx(eCx));
                    leerCampo(p, "cy", Teclado.tx(eCy));
                    leerCampo(p, "cz", Teclado.tx(eCz));
                    p.corteIni = leer(cortes[0], 0); p.corteFin = leer(cortes[1], 0);
                    p.huecos.clear();
                    for (Object[] f : filasHueco) {
                        Pieza.Hueco h = new Pieza.Hueco();
                        h.tipo = ((Spinner) f[0]).getSelectedItemPosition();
                        h.d1 = Math.max(1, leer((EditText) f[1], 10));
                        h.d2 = Math.max(1, leer((EditText) f[2], 8));
                        h.pos = leer((EditText) f[3], 50);
                        h.cara = ((Spinner) f[4]).getSelectedItemPosition();
                        p.huecos.add(h);
                    }
                    if (nueva) piezas.add(p);
                    escogida = p.id;
                    vista.encuadrar();
                    recalcular();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Una fila de hueco: tipo, medidas, posición y cara. */
    private void agregarFilaHueco(LinearLayout caja, List<Object[]> filas, Pieza.Hueco h) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(8), dp(4), dp(8), dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF263238);
        g.setCornerRadius(dp(8));
        f.setBackground(g);
        Spinner sT = lista(f, "Hueco " + (filas.size() + 1), Pieza.HUECOS, h.tipo);
        EditText[] m = filaNumeros(f, new String[]{"Ø / lado / largo", "Ancho ranura", "A mm del inicio"}, new float[]{h.d1, h.d2, h.pos}, false);
        Spinner sC = lista(f, "En qué cara", Pieza.CARAS, h.cara);
        Object[] reg = {sT, m[0], m[1], m[2], sC, f};
        TextView quitar = boton("✕ Quitar este hueco", 0xFFC62828, () -> { caja.removeView(f); filas.remove(reg); });
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, dp(38));
        qp.topMargin = dp(6);
        f.addView(quitar, qp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        caja.addView(f, lp);
        filas.add(reg);
    }

    // ---------------- Lista de corte ----------------

    private String textoCorte() {
        Map<String, List<Pieza>> grupos = new LinkedHashMap<>();
        for (Pieza p : piezas) {
            if (p.tipo == Pieza.PLACA) continue;
            List<Pieza> g = grupos.get(p.referencia());
            if (g == null) { g = new ArrayList<>(); grupos.put(p.referencia(), g); }
            g.add(p);
        }
        StringBuilder s = new StringBuilder();
        s.append("CHEPE CAD - LISTA DE CORTE\n");
        s.append("Proyecto: ").append(nombreProyecto).append("\n");
        s.append(new SimpleDateFormat("dd/MM/yyyy h:mm a", new Locale("es", "CO")).format(new Date())).append("\n");
        s.append("Barras de 6 m · se descuentan 3 mm por cada corte\n");
        int totalBarras = 0;
        for (Map.Entry<String, List<Pieza>> en : grupos.entrySet()) {
            s.append("\n========================================\n");
            s.append(en.getKey().toUpperCase(new Locale("es", "CO"))).append("\n");
            s.append("========================================\n");
            float metros = 0;
            List<Float> largos = new ArrayList<>();
            List<String> largas = new ArrayList<>();
            int extra = 0;
            for (Pieza p : en.getValue()) {
                float lc = p.largoCorte();
                metros += lc;
                s.append(String.format(Locale.US, "%-4s %6s mm", p.nombre(), Pieza.n(lc)));
                if (Math.abs(p.corteIni) > 0.01f || Math.abs(p.corteFin) > 0.01f)
                    s.append("  (punta larga) cortes ").append(Pieza.n(Math.abs(p.corteIni))).append("° / ").append(Pieza.n(Math.abs(p.corteFin))).append("°")
                            .append(" · eje ").append(Pieza.n(p.largo));
                else s.append("  cortes rectos (90°)");
                s.append("\n");
                for (Pieza.Hueco h : p.huecos) s.append("        · ").append(h.texto()).append("\n");
                if (lc > BARRA) { largas.add(p.nombre() + " (" + Pieza.n(lc) + " mm)"); extra += (int) Math.ceil(lc / BARRA); }
                else largos.add(lc);
            }
            // acomodar los cortes en barras: primero los más largos
            largos.sort((x, y) -> Float.compare(y, x));
            List<List<Float>> barras = new ArrayList<>();
            List<Float> libre = new ArrayList<>();
            for (float L : largos) {
                int k = -1;
                for (int i = 0; i < barras.size(); i++) if (libre.get(i) >= L + (barras.get(i).isEmpty() ? 0 : DISCO)) { k = i; break; }
                if (k < 0) { barras.add(new ArrayList<>()); libre.add(BARRA); k = barras.size() - 1; }
                libre.set(k, libre.get(k) - L - (barras.get(k).isEmpty() ? 0 : DISCO));
                barras.get(k).add(L);
            }
            s.append("\nMetros lineales: ").append(String.format(Locale.US, "%.2f", metros / 1000f)).append(" m\n");
            for (int i = 0; i < barras.size(); i++) {
                s.append("Barra ").append(i + 1).append(": ");
                List<Float> b = barras.get(i);
                for (int j = 0; j < b.size(); j++) s.append(j == 0 ? "" : " + ").append(Pieza.n(b.get(j)));
                s.append("  (sobran ").append(Pieza.n(Math.max(0, libre.get(i)))).append(" mm)\n");
            }
            if (!largas.isEmpty()) s.append("Más largas que 6 m (van empatadas): ").append(String.join(", ", largas)).append("\n");
            int comprar = barras.size() + extra;
            totalBarras += comprar;
            s.append(">> COMPRAR: ").append(comprar).append(comprar == 1 ? " barra de 6 m\n" : " barras de 6 m\n");
        }
        // versión 4: las placas sacadas del boceto
        List<Pieza> pl = placas();
        if (!pl.isEmpty()) {
            s.append("\n========================================\nPLACAS (del boceto)\n========================================\n");
            for (Pieza p : pl) {
                float s0 = Float.MAX_VALUE, s1 = -Float.MAX_VALUE, u0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE;
                if (p.contorno != null) for (float[] q : p.contorno) { s0 = Math.min(s0, q[0]); s1 = Math.max(s1, q[0]); u0 = Math.min(u0, q[1]); u1 = Math.max(u1, q[1]); }
                float ar = p.contorno == null ? 0 : Math.abs(Vista3D.area(p.contorno));
                for (float[][] h : p.agujeros) ar -= Math.abs(Vista3D.area(h));
                s.append(p.nombre()).append("  ").append(Pieza.n(s1 - s0)).append(" x ").append(Pieza.n(u1 - u0)).append(" mm · grueso ")
                        .append(Pieza.n(p.largo)).append(" mm · área ").append(String.format(Locale.US, "%.3f", ar / 1e6f)).append(" m²");
                int nh = p.agujeros.size() + p.huecos.size();
                if (nh > 0) s.append(" · ").append(nh).append(nh == 1 ? " hueco" : " huecos");
                s.append("\n");
                for (Pieza.Hueco h : p.huecos) s.append("        · ").append(Pieza.HUECOS[h.tipo].toLowerCase()).append(" Ø").append(Pieza.n(h.d1))
                        .append(" en X ").append(Pieza.n(-h.s)).append(" Y ").append(Pieza.n(h.u)).append("\n");
            }
        }
        s.append("\n----------------------------------------\n");
        s.append("TOTAL: ").append(totalBarras).append(" barras de 6 m\n");
        return s.toString();
    }

    private void listaCorte() {
        if (piezas.isEmpty()) { aviso("Todavía no hay piezas en el 3D"); return; }
        String txt = textoCorte();
        ScrollView sv = new ScrollView(this);
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(12);
        t.setTextColor(Color.WHITE);
        t.setTextIsSelectable(true);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        sv.addView(t);
        new AlertDialog.Builder(this).setTitle("📋 Lista de corte").setView(sv)
                .setPositiveButton("📄 PDF carta", (d, w) -> pdf(txt))
                .setNeutralButton("📲 WhatsApp", (d, w) -> compartirTexto(txt))
                .setNegativeButton("Cerrar", null).show();
    }

    private void compartirTexto(String txt) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt);
        try { startActivity(new Intent(i).setPackage("com.whatsapp")); }
        catch (Exception e) { try { startActivity(Intent.createChooser(i, "Compartir")); } catch (Exception ignored) {} }
    }

    /** La lista en PDF tamaño carta, letras negras nítidas. */
    private void pdf(String txt) {
        try {
            PdfDocument doc = new PdfDocument();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.BLACK);
            p.setTypeface(Typeface.MONOSPACE);
            p.setTextSize(10.5f);
            String[] lineas = txt.split("\n");
            float alto = 14, arriba = 50, abajo = 792 - 45;
            int num = 1, i = 0;
            while (i < lineas.length) {
                PdfDocument.Page pg = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, num).create());
                Canvas c = pg.getCanvas();
                float y = arriba;
                while (i < lineas.length && y < abajo) {
                    String ln = lineas[i++];
                    p.setFakeBoldText(ln.startsWith(">>") || ln.startsWith("TOTAL") || ln.startsWith("CHEPE CAD") || (i > 1 && ln.equals(ln.toUpperCase()) && !ln.startsWith("=")));
                    c.drawText(ln, 45, y, p);
                    y += alto;
                }
                p.setFakeBoldText(false);
                c.drawText("Página " + num, 520, 775, p);
                doc.finishPage(pg);
                num++;
            }
            guardarPdf(doc, "ChpWork_Corte_");
        } catch (Exception e) {
            aviso("No se pudo hacer el PDF");
        }
    }

    // ---------------- Proyectos (archivos livianos) ----------------

    private File carpeta() {
        File f = new File(getFilesDir(), "proyectos");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private JSONObject proyecto() throws Exception { return proyecto(true); }

    /** conCalco = false: para deshacer (sin los DXF de referencia, para que no pese). */
    private JSONObject proyecto(boolean conCalco) throws Exception {
        JSONObject o = new JSONObject();
        o.put("v", 6);
        o.put("modo", modo);
        o.put("alu", aluDoc);
        o.put("mat", matDoc);
        JSONArray rf = new JSONArray();
        for (Ref r : refs) rf.put(r.json());
        o.put("refs", rf);
        o.put("nombre", nombreProyecto);
        JSONArray a = new JSONArray();
        for (Pieza p : piezas) a.put(p.json());
        o.put("piezas", a);
        o.put("medidas", medidas.json());
        JSONArray hs = new JSONArray();
        for (Hoja h : hojas) hs.put(h.json(conCalco));
        o.put("bocetos", hs);
        o.put("hojaAct", hoja == null ? 1 : hoja.id);
        return o;
    }

    /** Deshacer no guarda los DXF de referencia: se le vuelven a poner a cada boceto. */
    private void cargarSinPerderCalcos(JSONObject o) throws Exception {
        Map<Integer, Boceto> cal = new HashMap<>();
        for (Hoja h : hojas) if (h.calco != null) cal.put(h.id, h.calco);
        cargar(o);
        for (Hoja h : hojas) if (h.calco == null && cal.containsKey(h.id)) h.calco = cal.get(h.id);
    }

    private void cargar(JSONObject o) throws Exception {
        JSONArray a = o.optJSONArray("piezas");
        piezas.clear();
        if (a != null) for (int i = 0; i < a.length(); i++) piezas.add(Pieza.deJson(a.getJSONObject(i)));
        medidas.deJson(o.optJSONArray("medidas"));
        hojas.clear();
        JSONArray hs = o.optJSONArray("bocetos");
        if (hs != null) for (int i = 0; i < hs.length(); i++) hojas.add(Hoja.deJson(hs.getJSONObject(i)));
        else {
            // proyectos viejos: un solo boceto, en el piso
            Hoja h = Hoja.nueva(1, 0);
            h.b = Boceto.deJson(o.optJSONObject("boceto"));
            hojas.add(h);
            for (Pieza p : piezas) if (p.tipo == Pieza.PLACA && p.hoja < 0) p.hoja = 1;
        }
        if (hojas.isEmpty()) hojas.add(Hoja.nueva(1, 0));
        hoja = porHoja(o.optInt("hojaAct", hojas.get(0).id));
        if (hoja == null) hoja = hojas.get(0);
        boceto.b = hoja.b;
        boceto.limpiarSeleccion();
        nombreProyecto = o.optString("nombre", nombreProyecto);
        modoFalta = !o.has("modo");
        modo = o.optString("modo", MONTAJE);
        aluDoc = o.optBoolean("alu", false);
        matDoc = o.optString("mat", "Hierro");
        if (porId(escogida) == null) escogida = -1;
        refs.clear();
        JSONArray rf = o.optJSONArray("refs");
        if (rf != null) for (int i = 0; i < rf.length(); i++) { JSONObject x = rf.optJSONObject(i); if (x != null) refs.add(Ref.deJson(x)); }
        origen();   // v8.2: los archivos viejos también reciben su origen
    }

    private void menuProyecto() {
        new AlertDialog.Builder(this).setTitle("📂 Archivo · " + nombreProyecto)
                .setItems(new String[]{"📤 Enviar este archivo (liviano)", "📥 Abrir un archivo recibido",
                        "📄 PDF carta del plano 2D", "📐 Abrir un plano DXF (de AutoCAD)", "💾 Guardar el plano 2D en DXF", "🧹 Hoja 2D nueva (borra solo el 2D)"}, (d, w0) -> {
                    int w = new int[]{2, 3, 5, 6, 7, 8}[w0];
                    if (w == 0) pedirNombre();
                    else if (w == 1) listaProyectos();
                    else if (w == 2) enviarProyecto();
                    else if (w == 3) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                        try { startActivityForResult(i, ABRIR_ARCHIVO); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); }
                    } else if (w == 4) new AlertDialog.Builder(this).setMessage("¿Empezar vacío? Lo que no haya guardado con nombre se pierde (se puede deshacer con ↶).")
                                .setPositiveButton("Empezar", (d2, w2) -> {
                                    antes();
                                    piezas.clear(); medidas.filas.clear();
                                    hojas.clear(); hojas.add(Hoja.nueva(1, 0)); hoja = hojas.get(0); boceto.b = hoja.b;
                                    escogida = -1; nombreProyecto = "Sin nombre";
                                    vista.encuadrar(); boceto.encuadrar(); recalcular();
                                })
                                .setNegativeButton("Cancelar", null).show();
                    else if (w == 5) pdf2D();
                    else if (w == 6) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                        try { startActivityForResult(i, ABRIR_DXF); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); }
                    } else if (w == 7) exportarDxf();
                    else new AlertDialog.Builder(this).setMessage("¿Borrar todo el boceto 2D? (se puede deshacer con ↶)")
                                .setPositiveButton("Borrar", (d2, w2) -> { antes(); hoja.b = new Boceto(); boceto.b = hoja.b; boceto.limpiarSeleccion(); recalcular(); })
                                .setNegativeButton("Cancelar", null).show();
                }).show();
    }

    /** Versión 3: el plano 2D en DXF (se abre en AutoCAD y en cualquier programa de dibujo). */
    private void exportarDxf() {
        if (boceto.b.vacio()) { aviso("El boceto 2D está vacío"); return; }
        try {
            byte[] datos = Dxf.exportar(boceto.b, boceto).getBytes(StandardCharsets.UTF_8);
            ContentValues cv = new ContentValues();
            String nom = "ChpWork_" + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + "_"
                    + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date()) + ".dxf";
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/dxf");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(datos); }
            new AlertDialog.Builder(this).setTitle("✔ DXF guardado")
                    .setMessage(nom + "\n\nQuedó en Descargas/MiBarra/ChpWork (" + Math.max(1, datos.length / 1024) + " KB).\nMedidas en milímetros.")
                    .setPositiveButton("📤 Enviar", (d, w) -> {
                        Intent i = new Intent(Intent.ACTION_SEND).setType("application/dxf").putExtra(Intent.EXTRA_STREAM, u)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(Intent.createChooser(i, "Enviar el DXF")); } catch (Exception ignored) {}
                    })
                    .setNegativeButton("Listo", null).show();
        } catch (Exception e) {
            aviso("No se pudo guardar el DXF");
        }
    }

    /** Lee el DXF escogido y pregunta si reemplaza el boceto o se agrega. */
    private void abrirDxf(Uri u) {
        String texto;
        try (InputStream in = getContentResolver().openInputStream(u)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
                if (bo.size() > 40 * 1024 * 1024) { aviso("Ese plano es muy grande (más de 40 MB)"); return; }
            }
            byte[] datos = bo.toByteArray();
            String inicio = new String(datos, 0, Math.min(datos.length, 32), StandardCharsets.ISO_8859_1);
            if (inicio.startsWith("AC10") || inicio.startsWith("AC1.")) {
                new AlertDialog.Builder(this).setTitle("Ese archivo es DWG")
                        .setMessage("Conviértalo con su app ChpDwg→Dxf: es sin internet y queda listo para abrirlo aquí.")
                        .setPositiveButton("Entendido", null).show();
                return;
            }
            if (inicio.startsWith("AutoCAD Binary DXF")) { aviso("Ese DXF está en binario: guárdelo como DXF de texto (ASCII)"); return; }
            texto = new String(datos, StandardCharsets.UTF_8);
            if (!texto.contains("SECTION")) { aviso("Ese archivo no es un plano DXF"); return; }
        } catch (Exception e) {
            aviso("No se pudo leer el archivo");
            return;
        }
        dxfTexto(texto);
    }

    /** v9.9: un DXF de AutoCAD se limpia primero (cotas, textos, bloques y esquinas redondas). */
    private static String dxfLimpio(String t) {
        try {
            co.jose.chpdxf.Montaje m = co.jose.chpdxf.Lector.leer(t, "Perfil");
            if (m.solo() && m.bloques.get(0).cerrado()) return co.jose.chpdxf.Escritor.contorno(m.bloques.get(0));
        } catch (Exception ignored) { }
        return t;
    }

    private void dxfTexto(String texto) {
        final String t = (dxfNuevo && Dxf.capaMuros(texto) == null) || texto.contains("CHPPIEZA|") ? dxfLimpio(texto) : texto;
        if (dxfNuevo) {
            dxfNuevo = false;
            antes();
            String capa = Dxf.capaMuros(t);
            if (capa != null) {   // v7.9: plano de casa (Floor Plan): solo los muros, depurado
                Dxf.Resultado r = Dxf.importar(t, hoja.b, capa);
                int cerrados = cerrarHuequitos(hoja.b, 50);
                murosDxf = hoja.id;
                mostrar(0);
                boceto.encuadrar();
                recalcular();
                List<double[][]> pols = new ArrayList<>();
                int nf = Editar2D.figuras(hoja.b, pols).size();
                aviso("🏠 Plano de casa depurado: solo los muros (" + nf + " tramos" + (cerrados > 0 ? ", " + cerrados + " uniones arregladas por el doctor" : "")
                        + "). Se quitaron puertas, ventanas, textos y cotas (" + r.omitidos + " cosas). Toque DONE para elevarlos");
                return;
            }
            Dxf.Resultado r = Dxf.importar(t, hoja.b);
            mostrar(0);
            boceto.encuadrar();
            recalcular();
            boceto.minimoEncuadre = 40; boceto.postDelayed(() -> boceto.encuadrar(), 350);   // v9.9: ya con la pantalla armada
            aviso("✔ DXF abierto como boceto de " + nombreProyecto + " (" + r.lineas + " líneas, " + r.circulos + " círculos, " + r.arcos + " arcos). Revíselo y toque ✓ Listo");
            return;
        }
        new AlertDialog.Builder(this).setTitle("📐 Abrir DXF")
                .setItems(new String[]{"📐 Como calco (de referencia, para dibujar encima)", "Reemplazar el boceto 2D", "Agregarlo al boceto 2D que hay"}, (d, w0) -> {
                    if (w0 == 0) { ponerCalco(t); return; }
                    int w = w0 - 1;
                    antes();
                    if (w == 0) { hoja.b = new Boceto(); boceto.b = hoja.b; }
                    Dxf.Resultado r = Dxf.importar(t, boceto.b);
                    if (r.total() == 0) { revertir(); aviso("No se encontraron líneas, círculos, arcos ni textos"); return; }
                    boceto.limpiarSeleccion();
                    mostrar(0);
                    boceto.encuadrar();
                    recalcular();
                    String m = "✔ " + r.lineas + " líneas, " + r.circulos + " círculos, " + r.arcos + " arcos, " + r.textos + " textos";
                    if (!r.unidades.equals("mm")) m += " (venía en " + r.unidades + ", pasado a mm)";
                    if (r.omitidos > 0) m += ". " + r.omitidos + " cosas no se pudieron traer (bloques, sombreados o cotas)";
                    new AlertDialog.Builder(this).setTitle("Plano abierto").setMessage(m).setPositiveButton("Listo", null).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    // ---------------- Versión 5.1: 📐 Calco DXF (plano de referencia en el boceto) ----------------

    private void pedirDxf() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, ABRIR_DXF); } catch (Exception e) { aviso("No se pudo abrir el buscador de archivos"); }
    }

    private void menuCalco() {
        if (hoja == null) return;
        if (hoja.calco == null) {
            new AlertDialog.Builder(this).setTitle("📐 Calco DXF")
                    .setMessage("Abra un plano DXF de referencia: se ve en gris punteado y sus puntas y mitades son imanes, para dibujar el perfil encima. El calco no se extruye ni sale en la lista de corte.")
                    .setPositiveButton("📂 Abrir DXF", (d, w) -> pedirDxf())
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        String[] op = {hoja.verCalco ? "🙈 Ocultar el calco" : "👁 Ver el calco", "⌖ Llevar el calco al 0,0 (su esquina de abajo a la izquierda)",
                "↔ Correr el calco (X, Y)", "📂 Cambiar por otro DXF", "🗑 Quitar el calco"};
        new AlertDialog.Builder(this).setTitle("📐 Calco DXF de " + hoja.nombre).setItems(op, (d, w) -> {
            if (w == 0) { hoja.verCalco = !hoja.verCalco; recalcular(); grupo2D(G_DIBUJAR); }
            else if (w == 1) { double[] c = hoja.calco.caja(); correrCalco(-c[0], -c[1]); }
            else if (w == 2) {
                LinearLayout l = new LinearLayout(this);
                l.setOrientation(LinearLayout.VERTICAL);
                l.setPadding(dp(16), dp(4), dp(16), 0);
                l.addView(etiqueta("Correr en X (mm, + o −)"));
                EditText ex = campoTexto("0", "mm");
                l.addView(ex);
                l.addView(etiqueta("Correr en Y (mm, + o −)"));
                EditText ey = campoTexto("0", "mm");
                l.addView(ey);
                new AlertDialog.Builder(this).setTitle("↔ Correr el calco").setView(l)
                        .setPositiveButton("Correr", (d2, w2) -> {
                            Double vx = valorDe(Teclado.tx(ex)), vy = valorDe(Teclado.tx(ey));
                            correrCalco(vx == null ? 0 : vx, vy == null ? 0 : vy);
                        }).setNegativeButton("Cancelar", null).show();
            } else if (w == 3) pedirDxf();
            else new AlertDialog.Builder(this).setMessage("¿Quitar el calco de " + hoja.nombre + "? Lo que usted dibujó encima se queda.")
                        .setPositiveButton("🗑 Quitar", (d2, w2) -> { hoja.calco = null; recalcular(); grupo2D(G_DIBUJAR); aviso("Calco quitado"); })
                        .setNegativeButton("Cancelar", null).show();
        }).show();
    }

    private void correrCalco(double dx, double dy) {
        if (hoja == null || hoja.calco == null) return;
        for (Boceto.Punto p : hoja.calco.puntos.values()) { p.x += dx; p.y += dy; }
        recalcular();
        boceto.encuadrar();
    }

    /** El DXF queda de calco en el boceto activo (no se mezcla con el dibujo). */
    private void ponerCalco(String texto) {
        Boceto k = new Boceto();
        Dxf.Resultado r = Dxf.importar(texto, k);
        if (r.total() == 0) { aviso("No se encontraron líneas, círculos ni arcos"); return; }
        hoja.calco = k;
        hoja.verCalco = true;
        mostrar(0);
        recalcular();
        boceto.encuadrar();
        grupo2D(G_DIBUJAR);
        String m = "✔ Calco puesto: " + r.lineas + " líneas, " + r.circulos + " círculos, " + r.arcos + " arcos (en gris punteado).";
        if (!r.unidades.equals("mm")) m += " Venía en " + r.unidades + ", pasado a mm.";
        m += "\n\nDibuje encima con ╱ Línea, ▭ Rectáng. o ◯ Círculo: las puntas del calco jalan como imán (cuadrito con X).";
        new AlertDialog.Builder(this).setTitle("📐 Calco DXF").setMessage(m).setPositiveButton("Listo", null).show();
    }

    /** El proyecto es solo números y fórmulas: unos pocos KB. Se guarda en Descargas/MiBarra/ChpWork y se manda. */
    private void enviarProyecto() {
        try {
            byte[] datos = proyecto().toString().getBytes(StandardCharsets.UTF_8);
            ContentValues cv = new ContentValues();
            String nom = "ChpWork_" + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + ".miv.json";
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(datos); }
            aviso("✔ Archivo de " + Math.max(1, datos.length / 1024) + " KB en Descargas/MiBarra/ChpWork");
            Intent i = new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, u)
                    .putExtra(Intent.EXTRA_TEXT, "Proyecto de ChpWork: " + nombreProyecto).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Enviar el proyecto"));
        } catch (Exception e) {
            aviso("No se pudo preparar el archivo");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == GRABAR) {   // v6.6: el usuario dejó grabar la pantalla
            if (res != RESULT_OK || data == null) { aviso("No se empezó a grabar"); return; }
            Grabadora.codigo = res;
            Grabadora.permiso = data;
            Grabadora.alTerminar = (u, nom, bytes) -> runOnUiThread(() -> { pintarRec(); listoArchivo(u, nom, bytes, true); });
            startForegroundService(new Intent(this, Grabadora.class));
            relojRec();
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) { dxfNuevo = false; return; }
        if (req == ABRIR_DXF) { abrirDxf(data.getData()); return; }
        if (req != ABRIR_ARCHIVO) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            byte[] b = new byte[8192];
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            JSONObject o = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            if (PLANTA.equals(o.optString("modo"))) {   // v6.5: archivo de casa (por ejemplo el que manda Claude)
                String nom = limpio(o.optString("nombre", "Casa recibida"));
                if (nom.isEmpty()) nom = "Casa recibida";
                if (casa != null) cerrarCasa();
                if (nombresLib().contains(nom)) nom = siguienteNombre(nom);
                o.put("nombre", nom);
                try (FileWriter w = new FileWriter(new File(carpetaDe("Casa"), nom + ".json"))) { w.write(o.toString()); }
                abrirCasa(nom, CasaPlano.deJson(o.getJSONObject("plano")));
                aviso("✔ Casa «" + nom + "» abierta y guardada en la librería");
                return;
            }
            antes();
            cargar(o);
            if (modoFalta) migrar();
            aplicarModo();
            guardarDoc(true);
            vista.encuadrar();
            boceto.encuadrar();
            recalcular();
            aviso("✔ Abierto «" + nombreProyecto + "»");
        } catch (Exception e) {
            aviso("Ese archivo no es un proyecto de ChpWork");
        }
    }

    private void pedirNombre() {
        EditText e = new EditText(this);
        e.setText("Sin nombre".equals(nombreProyecto) ? "" : nombreProyecto);
        e.setHint("Por ejemplo: escalera");
        Teclado.letras(this, e);
        new AlertDialog.Builder(this).setTitle("Nombre del proyecto").setView(e)
                .setPositiveButton("Guardar", (d, w) -> {
                    String n = Teclado.tx(e).trim().replaceAll("[/\\\\:*?\"<>|]", "-");
                    if (n.isEmpty() || n.startsWith("_")) { aviso("Escriba un nombre"); return; }
                    nombreProyecto = n;
                    guardar(n, false);
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void guardar(String nombre, boolean callado) {
        try {
            try (FileWriter w = new FileWriter(new File(carpeta(), nombre + ".json"))) { w.write(proyecto().toString()); }
            if (!callado) aviso("✔ Guardado «" + nombre + "»");
        } catch (Exception e) {
            if (!callado) aviso("No se pudo guardar");
        }
    }

    private void abrir(String nombre, boolean callado) {
        try {
            File f = new File(carpeta(), nombre + ".json");
            if (!f.exists()) return;
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            cargar(o);
            escogida = -1;
            vista.encuadrar();
            boceto.encuadrar();
            recalcular();
            if (!callado) aviso("✔ Abierto «" + nombreProyecto + "»");
        } catch (Exception e) {
            if (!callado) aviso("No se pudo abrir");
        }
    }

    private void listaProyectos() {
        File[] fs = carpeta().listFiles(x -> x.getName().endsWith(".json") && !x.getName().startsWith("_"));
        if (fs == null || fs.length == 0) { aviso("Todavía no hay proyectos guardados con nombre"); return; }
        Arrays.sort(fs, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String[] nom = new String[fs.length];
        for (int i = 0; i < fs.length; i++) nom[i] = fs[i].getName().replace(".json", "") + "  (" + Math.max(1, fs[i].length() / 1024) + " KB)";
        new AlertDialog.Builder(this).setTitle("📂 Proyectos").setItems(nom, (d, w) -> {
            String n = fs[w].getName().replace(".json", "");
            new AlertDialog.Builder(this).setTitle(n).setItems(new String[]{"Abrir", "🗑 Borrar"}, (d2, w2) -> {
                if (w2 == 0) { antes(); abrir(n, false); }
                else new AlertDialog.Builder(this).setMessage("¿Borrar «" + n + "» para siempre?")
                        .setPositiveButton("Borrar", (d3, w3) -> { fs[w].delete(); aviso("Borrado"); })
                        .setNegativeButton("Cancelar", null).show();
            }).show();
        }).show();
    }

    // ---------------- Versión 4.4: insertar, lámina doblada y desarrollo ----------------

    /** 📥 Insertar en el montaje: un tubo o perfil del catálogo, o una copia de una pieza que ya está. */
    private Pieza laminaEscogida() {
        Pieza p = porId(escogida);
        return p != null && p.lamina ? p : null;
    }

    private void conLamina(java.util.function.Consumer<Pieza> hacer) {
        Pieza p = laminaEscogida();
        if (p != null) { hacer.accept(p); return; }
        List<Pieza> ls = new ArrayList<>();
        for (Pieza x : piezas) if (x.lamina) ls.add(x);
        if (ls.isEmpty()) { aviso("Primero haga una lámina: ✏ Boceto, luego 📐 Lámina"); return; }
        if (ls.size() == 1) { escogida = ls.get(0).id; vista.escogida = escogida; hacer.accept(ls.get(0)); return; }
        String[] nom = new String[ls.size()];
        for (int i = 0; i < nom.length; i++) nom[i] = ls.get(i).nombre() + " · " + ls.get(i).referencia();
        new AlertDialog.Builder(this).setTitle("¿Cuál lámina?").setItems(nom, (d, w) -> { escogida = ls.get(w).id; vista.escogida = escogida; hacer.accept(ls.get(w)); }).show();
    }

    /** Una fila de doblez en el árbol: tocar = cambiar · ⇅ = al otro lado · 🗑 = quitar. */
    private void filaDoblez(Pieza p, Pieza.Doblez db, int k) {
        LinearLayout f = new LinearLayout(this);
        TextView tx = new TextView(this);
        tx.setText("↪ " + textoDoblez(db, k));
        tx.setTextColor(Color.WHITE);
        tx.setTextSize(13);
        tx.setPadding(dp(10), dp(6), dp(8), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF263C45);
        g.setCornerRadius(dp(8));
        tx.setBackground(g);
        tx.setOnClickListener(v -> { cerrarOps(); dialogoDoblez(p, null, db); });
        f.addView(tx, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView[] bs = {boton("⇅", 0xFF5E35B1, () -> { antes(); db.abajo = !db.abajo; recalcular(); respaldo(); aviso("⇅ Doblez " + (k + 1) + " ahora va " + (db.abajo ? "⬇ abajo" : "⬆ arriba")); }),
                boton("🗑", 0xFFC62828, () -> quitarDoblez(p, k))};
        for (TextView b : bs) {
            b.setTextSize(15);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(42), -1);
            bp.leftMargin = dp(3);
            f.addView(b, bp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        lista.addView(f, lp);
    }

    /** Quitar un doblez (y los que salen de su punta). */
    private void quitarDoblez(Pieza p, int k) {
        if (k < 0 || k >= p.dobleces.size()) return;
        antes();
        java.util.Set<Integer> fuera = new java.util.HashSet<>();
        fuera.add(k);
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (int i = 0; i < p.dobleces.size(); i++) if (!fuera.contains(i) && fuera.contains(p.dobleces.get(i).padre)) { fuera.add(i); cambio = true; }
        }
        // los que quedan: se arreglan los números de padre
        List<Pieza.Doblez> quedan = new ArrayList<>();
        int[] nuevo = new int[p.dobleces.size()];
        for (int i = 0; i < p.dobleces.size(); i++) { if (fuera.contains(i)) nuevo[i] = -1; else { nuevo[i] = quedan.size(); quedan.add(p.dobleces.get(i)); } }
        for (Pieza.Doblez d : quedan) if (d.padre >= 0) d.padre = nuevo[d.padre];
        p.dobleces = quedan;
        recalcular();
        respaldo();
        aviso("🗑 Doblez " + (k + 1) + " quitado" + (fuera.size() > 1 ? " (y " + (fuera.size() - 1) + " que salían de él)" : ""));
    }

    private String textoDoblez(Pieza.Doblez d, int i) {
        return "Doblez " + (i + 1) + ": " + Pieza.n(d.angulo) + "° " + (d.abajo ? "⬇" : "⬆") + " · " + Pieza.n(d.largo) + " mm " + (d.porDentro ? "por dentro" : "por fuera")
                + (d.padre >= 0 ? " (sobre el doblez " + (d.padre + 1) + ")" : "");
    }

    /** ↪ Doblez: se toca un borde naranja de la lámina y se llena el cajetín. */
    private void doblez() {
        conLamina(p -> {
            if (p.dobleces.isEmpty()) { pedirBorde(p); return; }
            List<String> op = new ArrayList<>();
            op.add("➕ Doblez nuevo (tocar el borde)");
            for (int i = 0; i < p.dobleces.size(); i++) op.add("✏ " + textoDoblez(p.dobleces.get(i), i));
            op.add("🗑 Quitar el último doblez");
            new AlertDialog.Builder(this).setTitle("↪ Dobleces de " + p.nombre()).setItems(op.toArray(new String[0]), (d, w) -> {
                if (w == 0) pedirBorde(p);
                else if (w <= p.dobleces.size()) dialogoDoblez(p, null, p.dobleces.get(w - 1));
                else {
                    antes();
                    int ult = p.dobleces.size() - 1;
                    // también se van los que salen de ese doblez
                    p.dobleces.remove(ult);
                    for (int i = p.dobleces.size() - 1; i >= 0; i--) if (p.dobleces.get(i).padre >= ult) p.dobleces.remove(i);
                    recalcular();
                    aviso("Se quitó el doblez " + (ult + 1));
                }
            }).show();
        });
    }

    private void pedirBorde(Pieza p) {
        List<Lamina.Borde> bs = Lamina.bordesLibres(p);
        if (bs.isEmpty()) { aviso("Esta lámina ya no tiene bordes libres para doblar"); return; }
        List<float[][]> nar = new ArrayList<>();
        for (Lamina.Borde b : bs) nar.add(new float[][]{b.a, b.b});
        vista.bordesNaranja = nar;
        mostrar(1);
        vista.invalidate();
        aviso("Toque el borde naranja donde va el doblez (atrás = cancelar)");
        vista.pideToque = (x, y) -> {
            int i = vista.bordeCerca(x, y);
            if (i < 0) { aviso("Toque más cerca de una línea naranja"); return; }
            vista.pideToque = null;
            List<float[][]> uno = new ArrayList<>();
            uno.add(nar.get(i));
            vista.bordesNaranja = uno;
            vista.invalidate();
            dialogoDoblez(p, bs.get(i), null);
        };
    }

    /** El cajetín del doblez: ángulo, largo, hacia dónde y cómo se mide. b = borde nuevo, o d = doblez que se cambia. */
    private void dialogoDoblez(Pieza p, Lamina.Borde b, Pieza.Doblez viejo) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), 0);
        if (b != null) l.addView(etiqueta(b.nombre));
        float ang0 = viejo == null ? 90 : viejo.angulo;
        final int[] an = {ang0 == 90 ? 0 : ang0 == 45 ? 1 : ang0 == 135 ? 2 : 3};
        l.addView(etiqueta("Ángulo del doblez"));
        EditText otro = campoTexto(Pieza.n(ang0), "");
        grupoBotones(l, new String[]{"90°", "45°", "135°", "Otro"}, an, 4, null);
        l.addView(etiqueta("Grados (si escogió Otro)"));
        l.addView(otro);
        l.addView(etiqueta("Largo del doblez (mm)"));
        EditText la = campoTexto(viejo == null ? "50" : Pieza.n(viejo.largo), "");
        l.addView(la);
        final int[] ha = {viejo != null && viejo.abajo ? 1 : 0}, me = {viejo != null && viejo.porDentro ? 1 : 0};
        l.addView(etiqueta("Hacia dónde"));
        grupoBotones(l, new String[]{"⬆ Arriba", "⬇ Abajo"}, ha, 2, null);
        l.addView(etiqueta("La medida es"));
        grupoBotones(l, new String[]{"Por fuera", "Por dentro"}, me, 2, null);
        l.addView(etiqueta("Radio por dentro (mm) · lámina " + Pieza.n(Lamina.grueso(p)) + " mm"));
        EditText ra = campoTexto(Pieza.n(Lamina.radio(p)), "");
        l.addView(ra);
        new AlertDialog.Builder(this).setTitle(viejo == null ? "↪ Doblez nuevo" : "✏ Cambiar doblez").setView(l)
                .setPositiveButton("Doblar", (d, w) -> {
                    vista.bordesNaranja = null;
                    Double vl = valorDe(Teclado.tx(la)), vo = valorDe(Teclado.tx(otro)), vr = valorDe(Teclado.tx(ra));
                    if (vl == null || vl <= 0) { aviso("El largo del doblez no es válido"); vista.invalidate(); return; }
                    antes();
                    Pieza.Doblez q = viejo != null ? viejo : new Pieza.Doblez();
                    q.angulo = an[0] == 0 ? 90 : an[0] == 1 ? 45 : an[0] == 2 ? 135 : (float) Math.max(1, Math.min(179, vo == null ? 90 : vo));
                    q.largo = (float) (double) vl;
                    q.abajo = ha[0] == 1;
                    q.porDentro = me[0] == 1;
                    if (vr != null && vr > 0) p.radio = (float) (double) vr;
                    if (viejo == null) { q.padre = b.padre; q.borde = b.borde; p.dobleces.add(q); }
                    escogida = p.id;
                    recalcular();
                    aviso("✔ " + textoDoblez(q, p.dobleces.indexOf(q)) + ". Para el plano de corte: 📄 Desarrollo");
                })
                .setNegativeButton("Cancelar", (d, w) -> { vista.bordesNaranja = null; vista.invalidate(); }).show();
    }

    /** 📄 Desarrollo: la lámina estirada en un boceto nuevo, con los dobleces punteados. */
    private void desarrollo() {
        conLamina(p -> {
            if (p.contorno == null || p.contorno.length < 3) { aviso("Esa lámina no tiene forma"); return; }
            antes();
            Hoja h = Hoja.nueva(nuevoIdHoja(), 0);
            h.nombre = "Desarrollo de " + p.nombre();
            h.plano = "plano para cortar";
            double[] t = Lamina.desarrollo(p, h.b);
            hojas.add(h);
            abrirHoja(h);
            AlertDialog.Builder bd = new AlertDialog.Builder(this).setTitle("📄 Desarrollo de " + p.nombre())
                    .setMessage(p.alucobond
                            ? p.cal + " desarrollado: " + Formula.n(t[0]) + " × " + Formula.n(t[1]) + " mm (suma de las medidas por fuera, no suma ni resta).\nLas líneas punteadas son los ruteos en V."
                            : p.cal + " estirada: " + Formula.n(t[0]) + " × " + Formula.n(t[1]) + " mm.\nLas líneas punteadas son los dobleces (con su radio ya descontado).")
                    .setPositiveButton("Ver", null);
            // v6.9: la pieza pasa sola a Corte Lámina
            final String pzTxt = p.nombre().replaceAll("[0-9.]+x[0-9.]+", "").trim() + " " + Formula.n(Math.round(t[0] * 10) / 10.0) + "x" + Formula.n(Math.round(t[1] * 10) / 10.0) + "x1";
            bd.setNeutralButton("✂ Enviar a Corte Láminas", (d, w) -> new Cortes(this, carpetaDe(p.alucobond ? "Alucobond" : "Lamina")).abrirConPiezas(p.alucobond ? 3 : 0, nombreProyecto, pzTxt));
            bd.show();
        });
    }

    // ---------------- Versión 4.5: maquinado sobre una pieza ----------------

    private static float pp3(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    /** El boceto en los ejes de la pieza, para que se mueva con ella. */
    private float[] relativo(Pieza p, Hoja h) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float[] d = {h.o[0] - ini[0], h.o[1] - ini[1], h.o[2] - ini[2]};
        return new float[]{pp3(d, e[0]), pp3(d, e[1]), pp3(d, e[2]), pp3(h.ex, e[0]), pp3(h.ex, e[1]), pp3(h.ex, e[2]), pp3(h.ey, e[0]), pp3(h.ey, e[1]), pp3(h.ey, e[2])};
    }

    /** Los bocetos hechos sobre una pieza se van con ella si la pieza se mueve o se gira. */
    private void seguirPiezas() {
        for (Hoja h : hojas) {
            if (h.pieza < 0 || h.rel == null) continue;
            Pieza p = porId(h.pieza);
            if (p == null) { h.pieza = -1; continue; }
            float[] ini = p.inicio(mapaPiezas(), 0);
            float[][] e = Vista3D.ejes(p);
            float[] r = h.rel;
            for (int k = 0; k < 3; k++) {
                h.o[k] = ini[k] + e[0][k] * r[0] + e[1][k] * r[1] + e[2][k] * r[2];
                h.ex[k] = e[0][k] * r[3] + e[1][k] * r[4] + e[2][k] * r[5];
                h.ey[k] = e[0][k] * r[6] + e[1][k] * r[7] + e[2][k] * r[8];
            }
        }
    }

    /** La forma del boceto medida sobre la pieza. cara = cara del tubo (0..3) o -1 en placas. */
    private float[][] formaEn(Pieza p, Hoja h, double[][] pol, int cara) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float[] ax1 = p.tipo == Pieza.PLACA ? e[1] : e[0];
        float[] ax2 = p.tipo == Pieza.PLACA ? e[2] : (cara <= 1 ? e[1] : e[2]);
        float[][] r = new float[pol.length][2];
        for (int i = 0; i < pol.length; i++) {
            float[] w = h.mundo(pol[i][0], pol[i][1]);
            float[] d = {w[0] - ini[0], w[1] - ini[1], w[2] - ini[2]};
            r[i][0] = pp3(d, ax1);
            r[i][1] = pp3(d, ax2);
        }
        return r;
    }

    /** v6.3: los puntos del boceto en medidas de la pieza (d, s, u desde su inicio). */
    private float[][] formaEn3(Pieza p, Hoja h, double[][] pol) {
        float[] ini = p.inicio(mapaPiezas(), 0);
        float[][] e = Vista3D.ejes(p);
        float[][] r = new float[pol.length][3];
        for (int i = 0; i < pol.length; i++) {
            float[] w = h.mundo(pol[i][0], pol[i][1]);
            float[] d = {w[0] - ini[0], w[1] - ini[1], w[2] - ini[2]};
            r[i][0] = pp3(d, e[0]); r[i][1] = pp3(d, e[1]); r[i][2] = pp3(d, e[2]);
        }
        return r;
    }

    private void medirForma(Pieza.Hueco hu) {
        float a0 = Float.MAX_VALUE, a1 = -Float.MAX_VALUE, b0 = Float.MAX_VALUE, b1 = -Float.MAX_VALUE;
        for (float[] q : hu.forma) { a0 = Math.min(a0, q[0]); a1 = Math.max(a1, q[0]); b0 = Math.min(b0, q[1]); b1 = Math.max(b1, q[1]); }
        hu.d1 = a1 - a0; hu.d2 = b1 - b0; hu.pos = (a0 + a1) / 2; hu.s = (a0 + a1) / 2; hu.u = (b0 + b1) / 2;
    }

    private void maquinar(Hoja h, Editar2D.Figura f, Pieza p, int como, float hondo) {
        int cara = -1;
        if (p.tipo == Pieza.PLACA) {
            boolean deLado = Math.abs(pp3(h.normal(), Vista3D.ejes(p)[0])) < 0.9f;
            if (deLado || como == 2 && !p.lamina) {   // v6.3: corte en cualquier cara (lados y puntas) = resta de sólidos
                if (p.lamina && !p.dobleces.isEmpty()) { aviso("En una lámina doblada el corte se hace en la cara grande; los lados se trabajan en el desarrollo"); return; }
                antes();
                Pieza.Corte c = new Pieza.Corte();
                c.forma = formaEn3(p, h, f.pol);
                float[][] e = Vista3D.ejes(p);
                float[] n = h.normal();
                c.n = new float[]{pp3(n, e[0]), pp3(n, e[1]), pp3(n, e[2])};
                c.pasante = como != 2;
                c.hondo = como == 2 ? Math.max(0.1f, hondo) : 0;
                c.hoja = h.id;
                c.ents = new ArrayList<>(f.borde);
                p.cortes.add(c);
                escogida = p.id;
                vista.hojaResaltada = -1;
                mostrar(1);
                recalcular();
                aviso("✂ Corte hecho en " + p.nombre() + (c.pasante ? " (pasante)" : " (" + Pieza.n(c.hondo) + " mm de hondo)") + ". Si cambia " + h.nombre + ", el corte cambia solo");
                return;
            }
        }
        if (p.tipo != Pieza.PLACA) {
            float[][] e = Vista3D.ejes(p);
            float[] n = h.normal();
            float ku = pp3(n, e[2]), ks = pp3(n, e[1]);
            if (ku > 0.7f) cara = 0; else if (ku < -0.7f) cara = 1; else if (ks > 0.7f) cara = 2; else if (ks < -0.7f) cara = 3;
            else { aviso("Ese boceto no está sobre una cara plana de " + p.nombre() + " (las puntas no se maquinan aquí)"); return; }
        }
        antes();
        Pieza.Hueco hu = new Pieza.Hueco();
        hu.tipo = 4;
        hu.cara = Math.max(0, cara);
        hu.pasante = como == 0;
        hu.hondo = como == 2 ? Math.max(0.1f, hondo) : 0;
        hu.hoja = h.id;
        if (tornilloPend != null) { hu.tornillo = tornilloPend; tornilloPend = null; }   // v7.7
        hu.ents = new ArrayList<>(f.borde);
        hu.forma = formaEn(p, h, f.pol, cara);
        medirForma(hu);
        p.huecos.add(hu);
        escogida = p.id;
        vista.hojaResaltada = -1;
        mostrar(1);
        recalcular();
        aviso("✔ " + p.nombre() + ": " + hu.texto() + ". Si cambia " + h.nombre + ", el maquinado cambia solo");
    }

    /** Si cambian las cotas del boceto, el maquinado cambia. */
    private void actualizarMaquinados() {
        for (Pieza p : piezas) for (Pieza.Corte c : p.cortes) {   // v6.3
            if (c.hoja < 0 || c.ents.isEmpty()) continue;
            Hoja h = porHoja(c.hoja);
            if (h == null) continue;
            double[][] pol = Editar2D.poligono(h.b, c.ents);
            if (pol == null || pol.length < 3) continue;
            c.forma = formaEn3(p, h, pol);
        }
        for (Pieza p : piezas) for (Pieza.Hueco hu : p.huecos) {
            if (hu.tipo != 4 || hu.hoja < 0 || hu.ents.isEmpty()) continue;
            Hoja h = porHoja(hu.hoja);
            if (h == null) continue;
            double[][] pol = Editar2D.poligono(h.b, hu.ents);
            if (pol == null || pol.length < 3) continue;
            hu.forma = formaEn(p, h, pol, p.tipo == Pieza.PLACA ? -1 : hu.cara);
            medirForma(hu);
        }
    }

    // ---------------- v8.1: ⛺ TECHO de estructura metálica (dos aguas o una agua) ----------------

    /** Pide las medidas del techo y arma la estructura como un montaje nuevo: vigas inclinadas, cumbrera, correas y soleras. */
    private void techo() {
        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(4), dp(16), dp(8));
        sv.addView(l);
        TextView tt = new TextView(this); tt.setText("Tipo de techo"); tt.setTextColor(0xFFFFD54A); l.addView(tt);
        Spinner sT = new Spinner(this);
        sT.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"⛺ Dos aguas", "📐 Una agua", "🏯 Cuatro aguas"}));
        l.addView(sT);
        EditText eL = numero(l, "Largo de la casa, a lo largo de la cumbrera (mm)", 8000, false);
        EditText eA = numero(l, "Ancho de la casa, de muro a muro (mm)", 6000, false);
        EditText eH = numero(l, "Cuánto sube el techo desde el muro hasta la cumbrera (mm)", 1200, false);
        EditText eE = numero(l, "Alero: cuánto sale el techo por fuera del muro (mm)", 500, false);
        EditText eV = numero(l, "Separación entre vigas (mm)", 1000, false);
        EditText eC = numero(l, "Separación entre correas, medida sobre la viga (mm)", 700, false);
        String[] nombres = new String[Pieza.MEDIDAS[1].length];
        for (int i = 0; i < nombres.length; i++) nombres[i] = (String) Pieza.MEDIDAS[1][i][0];
        TextView tv = new TextView(this); tv.setText("Tubo de las vigas y la cumbrera"); tv.setTextColor(0xFFFFD54A); tv.setPadding(0, dp(8), 0, 0); l.addView(tv);
        Spinner sV = new Spinner(this); sV.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, nombres)); sV.setSelection(Math.min(4, nombres.length - 1)); l.addView(sV);
        TextView tc = new TextView(this); tc.setText("Tubo de las correas y soleras"); tc.setTextColor(0xFFFFD54A); tc.setPadding(0, dp(8), 0, 0); l.addView(tc);
        Spinner sC = new Spinner(this); sC.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, nombres)); sC.setSelection(0); l.addView(sC);
        String[] cals = {"Cal 20", "Cal 18", "Cal 16", "Cal 14", "Cal 12"};
        float[] grueso = {0.9f, 1.2f, 1.5f, 1.9f, 2.5f};
        TextView tk = new TextView(this); tk.setText("Calibre de los tubos"); tk.setTextColor(0xFFFFD54A); tk.setPadding(0, dp(8), 0, 0); l.addView(tk);
        Spinner sK = new Spinner(this); sK.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cals)); sK.setSelection(2); l.addView(sK);
        // v9.5 · la cubierta (tejas) y el agua lluvia
        TextView tq = new TextView(this); tq.setText("Tejas (cubierta)"); tq.setTextColor(0xFFFFD54A); tq.setPadding(0, dp(8), 0, 0); l.addView(tq);
        Spinner sQ = new Spinner(this); sQ.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Cubierta.TEJAS)); l.addView(sQ);
        TextView tn = new TextView(this); tn.setText("Canal y bajantes"); tn.setTextColor(0xFFFFD54A); tn.setPadding(0, dp(8), 0, 0); l.addView(tn);
        Spinner sN = new Spinner(this); sN.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Sin canal", Cubierta.CANALES[0], Cubierta.CANALES[1]})); sN.setSelection(1); l.addView(sN);
        EditText eB = numero(l, "Alto del piso a la canal, para las bajantes (mm)", 2500, false);
        Runnable verCubierta = () -> {
            Double L = valorDe(Teclado.tx(eL)), A = valorDe(Teclado.tx(eA)), H = valorDe(Teclado.tx(eH)), E = valorDe(Teclado.tx(eE)), B = valorDe(Teclado.tx(eB));
            if (L == null || A == null || H == null || E == null || L <= 0 || A <= 0 || H <= 0) { aviso("Revise las medidas del techo"); return; }
            String txt = Cubierta.materiales(sT.getSelectedItemPosition(), L, A, H, Math.max(0, E), sQ.getSelectedItemPosition(),
                    sN.getSelectedItemPosition() - 1, B == null ? 2500 : B);
            Ui.verTexto(this, "🧾 Cubierta y agua lluvia", txt, "Cubierta_");
        };
        new AlertDialog.Builder(this).setTitle("⛺ Techo de estructura metálica (nace en el piso XY)")
                .setNeutralButton("🧾 Tejas y canal", (d, w) -> verCubierta.run())
                .setView(sv)
                .setPositiveButton("Armar el techo", (d, w) -> {
                    Double L = valorDe(Teclado.tx(eL)), A = valorDe(Teclado.tx(eA)), H = valorDe(Teclado.tx(eH)), E = valorDe(Teclado.tx(eE)),
                            Z = 0.0, SV = valorDe(Teclado.tx(eV)), SC = valorDe(Teclado.tx(eC));
                    if (L == null || A == null || H == null || E == null || Z == null || SV == null || SC == null || L <= 0 || A <= 0 || H <= 0 || SV < 200 || SC < 200) {
                        aviso("Revise las medidas (separaciones de 200 mm o más)"); return;
                    }
                    int k = sK.getSelectedItemPosition();
                    List<String> ya = nombresLib();
                    int n = 1;
                    while (ya.contains("Techo " + n)) n++;
                    crearDoc(MONTAJE, "Techo " + n, 0);
                    if (sT.getSelectedItemPosition() == 2) {
                        armarTecho4(L.floatValue(), A.floatValue(), H.floatValue(), Math.max(0, E.floatValue()),
                                SV.floatValue(), SC.floatValue(), sV.getSelectedItemPosition(), sC.getSelectedItemPosition(), cals[k], grueso[k]);
                        contenedor.postDelayed(verCubierta, 600);
                        return;
                    }
                    armarTecho(sT.getSelectedItemPosition() == 1, L.floatValue(), A.floatValue(), H.floatValue(), Math.max(0, E.floatValue()), Z.floatValue(),
                            SV.floatValue(), SC.floatValue(), sV.getSelectedItemPosition(), sC.getSelectedItemPosition(), cals[k], grueso[k]);
                    contenedor.postDelayed(verCubierta, 600);      // v9.5: y de una la lista de tejas y canal
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private Pieza tuboTecho(int idx, String cal, float t, String titulo, int dir, float incl, float largo, float x, float y, float z) {
        Pieza p = new Pieza();
        p.id = nuevoId();
        p.tipo = 1;
        Object[] m = Pieza.MEDIDAS[1][Math.max(0, Math.min(Pieza.MEDIDAS[1].length - 1, idx))];
        p.medida = (String) m[0];
        p.a = (Float) m[1]; p.b = (Float) m[2]; p.t = t;
        p.calibre = cal;
        p.mat = "Hierro";
        p.titulo = titulo;
        p.dir = dir; p.incl = incl; p.largo = Math.round(largo);
        p.cx = x; p.cy = y; p.cz = z;
        piezas.add(p);
        return p;
    }

    /** Arma la estructura: X = a lo largo de la cumbrera, Y = de muro a muro, Z = altura. */
    private void armarTecho(boolean unaAgua, float L, float A, float H, float E, float Z, float sepV, float sepC,
                            int idxV, int idxC, String cal, float t) {
        float altoV = (Float) Pieza.MEDIDAS[1][idxV][2], altoC = (Float) Pieza.MEDIDAS[1][idxC][2];
        float corrida = unaAgua ? A : A / 2f;                       // lo que avanza cada viga en planta (sin alero)
        double th = Math.atan2(H, corrida);
        float grados = (float) Math.toDegrees(th);
        float c = (float) Math.cos(th), s = (float) Math.sin(th);
        float largoV = (corrida + E) / c;                          // viga desde la punta del alero hasta la cumbrera
        // v8.2: el techo aterriza en su plano XY: la punta del alero queda en el piso (z = 0) y todo crece hacia arriba
        Z = E * (float) Math.tan(th) + altoV / (2f * c);
        float zIni = Z - E * (float) Math.tan(th);
        // Vigas cada «sepV», la primera y la última en los muros de las puntas
        int nV = Math.max(2, (int) Math.ceil(L / sepV) + 1);
        float paso = L / (nV - 1);
        for (int i = 0; i < nV; i++) {
            float x = i * paso;
            tuboTecho(idxV, cal, t, "Viga " + (i + 1) + (unaAgua ? "" : " A"), 1, grados, largoV, x, -E, zIni);
            if (!unaAgua) tuboTecho(idxV, cal, t, "Viga " + (i + 1) + " B", 4, grados, largoV, x, A + E, zIni);
        }
        // Cumbrera (solo dos aguas), con el mismo alero en las puntas
        if (!unaAgua) tuboTecho(idxV, cal, t, "Cumbrera", 0, 0, L + 2 * E, -E, A / 2f, Z + H);
        // Soleras sobre los muros largos (donde se apoyan las vigas)
        tuboTecho(idxC, cal, t, "Solera 1", 0, 0, L, 0, 0, Z - altoC / 2f);
        tuboTecho(idxC, cal, t, "Solera 2", 0, 0, L, 0, A, (unaAgua ? Z + H : Z) - altoC / 2f);
        // Correas encima de las vigas, cada «sepC» medido sobre la viga
        float sobre = (altoV / 2f + altoC / 2f) / c;
        int nc = 0;
        for (int lado = 0; lado < (unaAgua ? 1 : 2); lado++) {
            for (float d = 0; d <= largoV + 1; d += sepC) {
                float dd = Math.min(d, largoV - altoC);
                float y = lado == 0 ? -E + dd * c : A + E - dd * c;
                float z = zIni + dd * s + sobre;
                tuboTecho(idxC, cal, t, "Correa " + (++nc), 0, 0, L + 2 * E, -E, y, z);
                if (dd >= largoV - altoC) break;
            }
        }
        recalcular();
        vista.encuadrar();
        aviso("⛺ Techo armado en el piso (su plano XY). Para montarlo: Montaje → INSERT → este techo → ⬆ SOBRE XY. " + nV * (unaAgua ? 1 : 2) + " vigas, " + nc + " correas · pendiente " + Math.round(grados) + "°. Toque 💾 GUARDAR");
    }

    // ---------------- v8.2: ORIGEN (3 planos y 3 ejes) y todo sobre el plano XY ----------------

    /** Los 3 planos y los 3 ejes del origen, como en Inventor: ocultos, no se imprimen, sirven para amarrar. */
    private void origen() {
        for (Ref r : refs) if (r.nombre.startsWith("Plano base") || r.nombre.startsWith("Eje base")) return;
        Ref xy = Ref.plano(nuevoIdRef(), "Plano base XY (piso)", new float[]{0, 0, 0}, new float[]{0, 0, 1});
        refs.add(xy);
        Ref xz = Ref.plano(nuevoIdRef(), "Plano base XZ (frente)", new float[]{0, 0, 0}, new float[]{0, -1, 0});
        refs.add(xz);
        Ref yz = Ref.plano(nuevoIdRef(), "Plano base YZ (lado)", new float[]{0, 0, 0}, new float[]{1, 0, 0});
        refs.add(yz);
        Ref ex = Ref.eje(nuevoIdRef(), "Eje base X", new float[]{0, 0, 0}, new float[]{1, 0, 0}, 1000);
        refs.add(ex);
        Ref ey = Ref.eje(nuevoIdRef(), "Eje base Y", new float[]{0, 0, 0}, new float[]{0, 1, 0}, 1000);
        refs.add(ey);
        Ref ez = Ref.eje(nuevoIdRef(), "Eje base Z", new float[]{0, 0, 0}, new float[]{0, 0, 1}, 1000);
        refs.add(ez);
        for (Ref r : new Ref[]{xy, xz, yz, ex, ey, ez}) r.visible = false;
    }

    /** El punto más bajo de una pieza (mm). */
    private float minZ(Pieza p) {
        Map<Integer, Pieza> m = mapaPiezas();
        float[] ini = p.inicio(m, 0), d = p.direccion();
        float z0 = ini[2], z1 = ini[2] + d[2] * p.largo;
        float baja = 0;
        try { baja = p.alcance(new float[]{0, 0, -1}); } catch (Throwable ignored) { }
        return Math.min(z0, z1) - baja;
    }

    /** El punto más bajo de la pieza y de todo lo que tiene pegado. */
    private float minZGrupo(Pieza a) {
        float z = minZ(a);
        for (int id : descendientes(a.id)) { Pieza x = porId(id); if (x != null && x != a) z = Math.min(z, minZ(x)); }
        return z;
    }

    /** v8.2: en el montaje nada baja del plano XY; si quedaría por debajo, se sube solo hasta tocarlo. */
    private void subirSiBaja(Pieza a) {
        if (!esMontaje() || a == null) return;
        float z = minZGrupo(a);
        if (z < -0.5f) {
            a.cz += -z;
            a.f.remove("cz");
            aviso("⬆ " + a.nombre() + " se subió al plano XY (nada va por debajo)");
        }
    }

    /** ⬆ SOBRE XY: pone la pieza (y lo que tiene pegado) con su punto más bajo a una altura sobre el plano XY del montaje. */
    private void sobreXY() {
        Pieza a = porId(escogida);
        if (a == null) { aviso("Toque primero la pieza (o el techo) y después ⬆ SOBRE XY"); return; }
        EditText h = campoTexto("0", "");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(4), dp(18), 0);
        l.addView(etiqueta("Su plano XY queda a esta altura del plano XY del montaje (mm). Ej.: un techo sobre muros de 2500 → 2500"));
        l.addView(h);
        new AlertDialog.Builder(this).setTitle("⬆ " + a.nombre() + " sobre el plano XY").setView(l)
                .setPositiveButton("✓ Listo", (d, w) -> {
                    Double v = valorDe(Teclado.tx(h));
                    float alt = v == null ? 0 : Math.max(0, (float) (double) v);
                    moverA(a, new float[]{0, 0, alt - minZGrupo(a)}, "con su plano XY a " + Pieza.n(alt) + " mm del piso");
                }).setNegativeButton("Cancelar", null).show();
    }

    /** v8.2: un montaje (ej. un techo) entra entero como grupo: todas sus piezas pegadas a la primera, que se mueve y se amarra. */
    private void insertarMontaje(String lib) {
        JSONObject o = leerDoc(lib);
        JSONArray a = o == null ? null : o.optJSONArray("piezas");
        if (a == null || a.length() == 0) { aviso("«" + lib + "» está vacío"); return; }
        List<Pieza> src = new ArrayList<>();
        Map<Integer, Pieza> ms = new HashMap<>();
        for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x == null) continue; Pieza p = Pieza.deJson(x); src.add(p); ms.put(p.id, p); }
        antes();
        Pieza jefe = null;
        float[] ij = null;
        int n = 0;
        for (Pieza s0 : src) {
            float[] abs = s0.inicio(ms, 0);
            Pieza p = s0.copia(nuevoId());
            if (p == null) continue;
            copiarForma(s0, p);
            p.amarres.clear();
            p.fija = false;
            p.titulo = lib + ":" + s0.nombre();
            if (jefe == null) {
                p.padre = -1; p.sep = 0; p.cara = 0;
                if (p.marco == null) { p.cx = abs[0]; p.cy = abs[1]; p.cz = abs[2]; }
                if (jefe == null && p.marco == null) { jefe = p; ij = abs; p.titulo = lib + " (grupo)"; }
            } else {
                p.padre = jefe.id; p.punto = 0; p.cara = 0; p.sep = 0; p.luz = 0; p.en1 = p.en2 = 0;
                p.cx = abs[0] - ij[0]; p.cy = abs[1] - ij[1]; p.cz = abs[2] - ij[2];
            }
            for (String k : new String[]{"cx", "cy", "cz", "sep", "aMm"}) p.f.remove(k);
            piezas.add(p);
            n++;
        }
        if (jefe == null) { aviso("No se pudo insertar «" + lib + "»"); return; }
        subirSiBaja(jefe);
        escogida = jefe.id;
        vista.encuadrar();
        recalcular();
        aviso("✔ «" + lib + "» entró con " + n + " piezas, pegadas a «" + jefe.nombre() + "». Toque ⬆ SOBRE XY para subirlo (ej. 2500)");
    }

    /** v8.3: tubo del techo en cualquier dirección (limatesas en diagonal). */
    private Pieza tuboTechoD(int idx, String cal, float t, String titulo, float[] d, float largo, float x, float y, float z) {
        Pieza p = tuboTecho(idx, cal, t, titulo, 0, 0, largo, 0, 0, 0);
        float[] u = Geo.unit(new float[]{-d[0] * d[2], -d[1] * d[2], 1 - d[2] * d[2]});
        float[] sx = Geo.unit(Geo.cross(d, u));
        p.marco = new float[]{x, y, z, sx[0], sx[1], sx[2], u[0], u[1], u[2], d[0], d[1], d[2]};
        return p;
    }

    /**
     * v8.3: techo a CUATRO AGUAS, en el piso XY. X = largo (cumbrera), Y = ancho. Todas las caídas con la misma pendiente:
     * cumbrera, 4 limatesas en diagonal, vigas completas en los lados largos, vigas cortas (pares) que llegan a las limatesas,
     * soleras y correas en las cuatro caídas.
     */
    private void armarTecho4(float L, float A, float H, float E, float sepV, float sepC, int idxV, int idxC, String cal, float t) {
        if (A > L) { float x = A; A = L; L = x; }               // la cumbrera siempre a lo largo
        float altoV = (Float) Pieza.MEDIDAS[1][idxV][2], altoC = (Float) Pieza.MEDIDAS[1][idxC][2];
        float run = A / 2f;
        double th = Math.atan2(H, run);
        float c = (float) Math.cos(th), sn = (float) Math.sin(th), tg = (float) Math.tan(th);
        float grados = (float) Math.toDegrees(th);
        float zIni = altoV / (2f * c);                          // la punta del alero en el piso (z = 0)
        float zMuro = zIni + E * tg;                            // altura donde pasa el muro
        float zCum = zMuro + H;
        float x1 = run, x2 = L - run;                           // puntas de la cumbrera
        int nv = 0, nc = 0;
        // Cumbrera
        if (x2 - x1 > 1) tuboTecho(idxV, cal, t, "Cumbrera", 0, 0, x2 - x1, x1, run, zCum);
        // 4 limatesas: de cada esquina del alero a la punta de la cumbrera
        float[][] esq = {{-E, -E, x1, run}, {L + E, -E, x2, run}, {L + E, A + E, x2, run}, {-E, A + E, x1, run}};
        for (int i = 0; i < 4; i++) {
            float[] o = {esq[i][0], esq[i][1], zIni}, f = {esq[i][2], esq[i][3], zCum};
            float[] v = Geo.sub(f, o);
            float lg = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            tuboTechoD(idxV, cal, t, "Limatesa " + (i + 1), Geo.unit(v), lg, o[0], o[1], o[2]);
        }
        // Vigas de los lados largos (Y): completas entre las puntas de la cumbrera, cortas (pares) hacia las limatesas
        int nX = Math.max(2, (int) Math.ceil(L / sepV) + 1);
        float pasoX = L / (nX - 1);
        for (int i = 0; i < nX; i++) {
            float x = i * pasoX;
            float plan = Math.min(run, Math.min(x, L - x)) + E;   // lo que avanza en planta hasta la cumbrera o la limatesa
            if (plan - E < 50) continue;                          // en la esquina ya está la limatesa
            float lg = plan / c;
            tuboTecho(idxV, cal, t, "Viga " + (++nv) + " A", 1, grados, lg, x, -E, zIni);
            tuboTecho(idxV, cal, t, "Viga " + nv + " B", 4, grados, lg, x, A + E, zIni);
        }
        // Vigas de las puntas (X): cortas hacia las limatesas y la del centro hasta la cumbrera
        int nY = Math.max(2, (int) Math.ceil(A / sepV) + 1);
        float pasoY = A / (nY - 1);
        for (int j = 0; j < nY; j++) {
            float y = j * pasoY;
            float plan = Math.min(y, A - y) + E;
            if (plan - E < 50) continue;
            float lg = plan / c;
            tuboTecho(idxV, cal, t, "Viga punta " + (++nv) + " A", 0, grados, lg, -E, y, zIni);
            tuboTecho(idxV, cal, t, "Viga punta " + nv + " B", 3, grados, lg, L + E, y, zIni);
        }
        // Soleras sobre los 4 muros
        float zs = zMuro - altoC / 2f;
        tuboTecho(idxC, cal, t, "Solera 1", 0, 0, L, 0, 0, zs);
        tuboTecho(idxC, cal, t, "Solera 2", 0, 0, L, 0, A, zs);
        tuboTecho(idxC, cal, t, "Solera 3", 1, 0, A, 0, 0, zs);
        tuboTecho(idxC, cal, t, "Solera 4", 1, 0, A, L, 0, zs);
        // Correas en las cuatro caídas, cortadas donde llegan a las limatesas
        float sobre = (altoV / 2f + altoC / 2f) / c;
        float largoV = (run + E) / c;
        for (float d = 0; d <= largoV - altoC; d += sepC) {
            float pl = d * c;                                     // lo que avanza en planta desde la punta del alero
            float z = zIni + d * sn + sobre;
            float lx = (L + 2 * E) - 2 * pl, ly = (A + 2 * E) - 2 * pl;
            if (lx > 100) {
                tuboTecho(idxC, cal, t, "Correa " + (++nc), 0, 0, lx, -E + pl, -E + pl, z);
                tuboTecho(idxC, cal, t, "Correa " + (++nc), 0, 0, lx, -E + pl, A + E - pl, z);
            }
            if (ly > 100) {
                tuboTecho(idxC, cal, t, "Correa " + (++nc), 1, 0, ly, -E + pl, -E + pl, z);
                tuboTecho(idxC, cal, t, "Correa " + (++nc), 1, 0, ly, L + E - pl, -E + pl, z);
            }
        }
        recalcular();
        vista.encuadrar();
        aviso("🏯 Techo a cuatro aguas en el piso XY: 4 limatesas, " + nv * 2 + " vigas, " + nc + " correas · pendiente " + Math.round(grados) + "°. Toque 💾 GUARDAR");
    }

    // ---------------- v8.4: ⊕ CENTRAR un grupo sobre otro (ej. el techo sobre la casa) ----------------

    /** La pieza de arriba de la cadena (la que manda el grupo). */
    private Pieza raiz(Pieza p) {
        int n = 0;
        while (p != null && p.padre >= 0 && n++ < 60) { Pieza q = porId(p.padre); if (q == null) break; p = q; }
        return p;
    }

    /** Caja en planta (x mín, y mín, x máx, y máx) del grupo que manda «r». */
    private float[] cajaXY(Pieza r) {
        Map<Integer, Pieza> m = mapaPiezas();
        float[] c = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        List<Pieza> g = new ArrayList<>();
        g.add(r);
        for (int id : descendientes(r.id)) { Pieza x = porId(id); if (x != null && x != r) g.add(x); }
        for (Pieza x : g) {
            float[] i = x.inicio(m, 0), d = x.direccion();
            float[] f = {i[0] + d[0] * x.largo, i[1] + d[1] * x.largo};
            float ax = 0, ay = 0;
            try { ax = Math.max(x.alcance(new float[]{1, 0, 0}), x.alcance(new float[]{-1, 0, 0})); ay = Math.max(x.alcance(new float[]{0, 1, 0}), x.alcance(new float[]{0, -1, 0})); } catch (Throwable ignored) { }
            c[0] = Math.min(c[0], Math.min(i[0], f[0]) - ax); c[2] = Math.max(c[2], Math.max(i[0], f[0]) + ax);
            c[1] = Math.min(c[1], Math.min(i[1], f[1]) - ay); c[3] = Math.max(c[3], Math.max(i[1], f[1]) + ay);
        }
        return c;
    }

    /** ⊕ CENTRAR: la pieza o grupo escogido queda centrado en planta sobre otro (la altura no cambia). */
    private void centrarSobre() {
        Pieza a = raiz(porId(escogida));
        if (a == null) { aviso("Toque primero lo que va a centrar (ej. el techo) y después ⊕ CENTRAR"); return; }
        List<Pieza> otros = new ArrayList<>();
        for (Pieza p : piezas) if (p.padre < 0 && p != a) otros.add(p);
        if (otros.isEmpty()) { aviso("No hay otra pieza o grupo para centrarlo encima"); return; }
        String[] it = new String[otros.size()];
        for (int i = 0; i < it.length; i++) it[i] = otros.get(i).nombre();
        new AlertDialog.Builder(this).setTitle("⊕ Centrar «" + a.nombre() + "» sobre…").setItems(it, (d, w) -> {
            Pieza b = otros.get(w);
            float[] ca = cajaXY(a), cb = cajaXY(b);
            float dx = (cb[0] + cb[2]) / 2 - (ca[0] + ca[2]) / 2, dy = (cb[1] + cb[3]) / 2 - (ca[1] + ca[3]) / 2;
            moverA(a, new float[]{dx, dy, 0}, "centrada sobre " + b.nombre());
        }).setNegativeButton("Cancelar", null).show();
    }

    // =====================================================================
    //   v8.6 · MOVE / COPY / ARRAY por vista: vista → dirección → medida (luz libre entre caras)
    // =====================================================================

    private String vistaT = "";
    private int dirT = -1;

    private static final String[] NOM_VT = {"Top", "Front", "Right"};
    private static final float[][] ANG_VT = {{0, 89}, {0, 0}, {-90, 0}};

    /** La dirección en el mundo de cada flecha (⬆ ⬇ ⬅ ➡) según la vista. */
    private static float[] direccionT(String v, int k) {
        float[] arriba = v.equals("Top") ? new float[]{0, 1, 0} : new float[]{0, 0, 1};
        float[] der = v.equals("Right") ? new float[]{0, 1, 0} : new float[]{1, 0, 0};
        switch (k) {
            case 0: return arriba;
            case 1: return new float[]{-arriba[0], -arriba[1], -arriba[2]};
            case 2: return new float[]{-der[0], -der[1], -der[2]};
            default: return der;
        }
    }

    private static String nombreEje(float[] d) {
        String e = Math.abs(d[0]) > 0.5f ? "X" : Math.abs(d[1]) > 0.5f ? "Y" : "Z";
        return ((d[0] + d[1] + d[2]) > 0 ? "+" : "−") + e;
    }

    private void panelTransformar(int que) {
        if (!esMontaje()) { aviso("Esto es del montaje"); return; }
        mostrar(1);
        String[] nom = {"✥ MOVE", "⧉ COPY", "▦ ARRAY"};
        Runnable titulo = () -> {
            Pieza p = porId(escogida);
            panelTitulo.setText(nom[que] + " · " + (vistaT.isEmpty() ? "1) escoja la vista" : "vista " + vistaT)
                    + " · " + (p == null ? "2) toque la pieza" : "pieza " + p.nombre())
                    + " · " + (dirT < 0 ? "3) la flecha" : "hacia " + nombreEje(direccionT(vistaT, dirT)))
                    + (que == 0 ? " · 4) cuánto se corre" : " · 4) la luz libre entre caras"));
        };
        panel("");
        vistaT = vista.nomVista != null && Arrays.asList(NOM_VT).contains(vista.nomVista) ? vista.nomVista : "";
        dirT = -1;
        LinearLayout f1 = filaPanel();
        List<TextView> bv = new ArrayList<>(), bd = new ArrayList<>();
        Runnable marcar = () -> {
            for (int i = 0; i < bv.size(); i++) bv.get(i).setAlpha(NOM_VT[i].equals(vistaT) ? 1f : 0.45f);
            String[] fl = {"⬆", "⬇", "⬅", "➡"};
            for (int i = 0; i < bd.size(); i++) {
                bd.get(i).setText(vistaT.isEmpty() ? fl[i] : fl[i] + " " + nombreEje(direccionT(vistaT, i)));
                bd.get(i).setAlpha(i == dirT ? 1f : 0.55f);
            }
            titulo.run();
        };
        String[] etV = {"Top (planta)", "Front (frente)", "Right (lado)"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            TextView t = boton(etV[i], 0xFF37474F, () -> {
                vistaT = NOM_VT[k];
                vista.vista(ANG_VT[k][0], ANG_VT[k][1]);
                vista.nomVista = NOM_VT[k];
                vista.invalidate();
                marcarPanel(bv, bd);
            });
            bv.add(t);
            f1.addView(t, peso());
        }
        LinearLayout f2 = filaPanel();
        for (int i = 0; i < 4; i++) {
            final int k = i;
            TextView t = boton("", 0xFF1565C0, () -> { dirT = k; marcarPanel(bv, bd); });
            bd.add(t);
            f2.addView(t, peso());
        }
        LinearLayout f3 = filaPanel();
        EditText dist = campoPanel(f3, que == 0 ? "Correr (mm)" : "Luz libre (mm)", que == 0 ? "100" : "500");
        EditText cuantas = que == 2 ? campoPanel(f3, "Cuántas en total", "4") : null;
        LinearLayout f4 = filaPanel();
        f4.addView(boton("✓ Aplicar", 0xFF2E7D32, () -> aplicarTransformar(que, dist, cuantas)), peso());
        if (que == 2) f4.addView(boton("◯ En círculo…", 0xFF5E35B1, this::arreglo), peso());
        f4.addView(boton("Cancelar", 0xFF455A64, this::cerrarPanel), peso());
        marcadorT = marcar;
        marcar.run();
    }

    private Runnable marcadorT;

    private void marcarPanel(List<TextView> bv, List<TextView> bd) { if (marcadorT != null) marcadorT.run(); }

    private void refrescarT() { if (marcadorT != null && barra3D.getVisibility() == View.VISIBLE) marcadorT.run(); }

    /** v8.6: hace el MOVE, COPY o ARRAY. El panel sigue abierto para hacer más (Cancelar lo cierra). */
    private void aplicarTransformar(int que, EditText dist, EditText cuantas) {
        if (vistaT.isEmpty()) { aviso("1) Primero escoja la vista: Top, Front o Right"); return; }
        Pieza p = porId(escogida);
        if (p == null) { aviso("2) Toque la pieza en el dibujo"); return; }
        if (dirT < 0) { aviso("3) Escoja la flecha: hacia dónde va"); return; }
        Double v = valorDe(Teclado.tx(dist));
        if (v == null) { aviso("4) Escriba la medida"); return; }
        float[] dv = direccionT(vistaT, dirT);
        float[] c = vista.limites(p);
        float ext = Math.abs(dv[0]) * (c[3] - c[0]) + Math.abs(dv[1]) * (c[4] - c[1]) + Math.abs(dv[2]) * (c[5] - c[2]);
        if (que == 0) {
            if (p.fija) { aviso("📌 " + p.nombre() + " está fija"); return; }
            if (!p.lazos.isEmpty()) { aviso("🔗 " + p.nombre() + " está amarrada; quite el amarre en Operaciones para correrla"); return; }
            antes();
            float k = (float) (double) v;
            for (Pieza q : unidos(p)) {
                if (q != p && q.fija) continue;
                q.cx += dv[0] * k; q.cy += dv[1] * k; q.cz += dv[2] * k;
                q.f.remove("cx"); q.f.remove("cy"); q.f.remove("cz");
            }
            subirSiBaja(p);
            recalcular();
            aviso("✥ " + p.nombre() + " se corrió " + Pieza.n(k) + " mm hacia " + nombreEje(dv));
            return;
        }
        int n = 2;
        if (que == 2) {
            Double cu = valorDe(Teclado.tx(cuantas));
            if (cu == null || cu < 2 || cu > 200) { aviso("Cuántas en total: de 2 a 200"); return; }
            n = (int) Math.round(cu);
        }
        antes();
        float paso = ext + (float) (double) v;
        Pieza ultima = null;
        for (int i = 1; i < n; i++) ultima = copiaCorrida(p, dv[0] * paso * i, dv[1] * paso * i, dv[2] * paso * i);
        if (que == 1 && ultima != null) escogida = ultima.id;   // la próxima COPY sale de la última
        recalcular();
        aviso(que == 1 ? "⧉ Copia a " + Pieza.n((float) (double) v) + " mm de luz libre hacia " + nombreEje(dv) + " (puede seguir: Aplicar otra vez)"
                : "▦ " + n + " en total, con " + Pieza.n((float) (double) v) + " mm de luz libre entre caras, hacia " + nombreEje(dv));
    }

    /** Una copia suelta corrida (dx, dy, dz) en el mundo. */
    private Pieza copiaCorrida(Pieza p, float dx, float dy, float dz) {
        Pieza c = p.copia(nuevoId());
        if (c == null) return null;
        if (c.lib != null && !c.lib.isEmpty()) c.titulo = c.lib + ":" + (instancias(c.lib) + 1);
        else if (c.titulo != null && !c.titulo.isEmpty()) c.titulo = c.titulo + " copia";
        c.fija = false;
        c.amarres.clear();
        c.lazos.clear();
        c.cx = p.cx + dx; c.cy = p.cy + dy; c.cz = p.cz + dz;
        c.f.remove("cx"); c.f.remove("cy"); c.f.remove("cz");
        if (c.tipo == Pieza.PLACA && c.hoja >= 0) {
            for (Hoja hs : new ArrayList<>(hojas)) if (hs.id == c.hoja) {
                try {
                    Hoja nh = Hoja.deJson(hs.json());
                    nh.id = nuevoIdHoja();
                    nh.nombre = hs.nombre + " copia";
                    hojas.add(nh);
                    c.hoja = nh.id;
                } catch (Exception ex) { }
                break;
            }
        }
        piezas.add(c);
        subirSiBaja(c);
        return c;
    }

    // =====================================================================
    //   v8.6 · 🖨 PLANO del montaje en hoja carta (como el plano de Inventor)
    // =====================================================================

    private void abrirPlano() {
        if (piezas.isEmpty()) { aviso("El montaje está vacío"); return; }
        aviso("Armando el plano…");
        HojaPlano hp = new HojaPlano(this);
        hp.trabajo = nombreProyecto;
        hp.version = VERSION;
        hp.caja = vista.limitesTodo();
        hp.cotas = vista.cotasM;
        float m = 22, top = 22, abajo = HojaPlano.ALTO - 14 - 50 - 8;
        float celdaW = (HojaPlano.ANCHO - 2 * m - 12) / 2, celdaH = (abajo - top - 12) / 2;
        float w = celdaW - 34, h = celdaH - 44;
        int W = Math.round(w * HojaPlano.RES), H = Math.round(h * HojaPlano.RES);
        String[] nom = {"VISTA SUPERIOR", "VISTA FRONTAL", "VISTA LATERAL"};
        float[][] ang = {{0, 89.9f}, {0, 0}, {-90, 0}};
        float[][] pos = {{m, top}, {m, top + celdaH + 12}, {m + celdaW + 12, top + celdaH + 12}};
        try {
            // una sola escala normal para las tres vistas rectas (1:N)
            float[][] enc = new float[3][];
            float nMax = 1;
            for (int i = 0; i < 3; i++) {
                enc[i] = vista.encuadre(ang[i][0], ang[i][1], W, H);
                nMax = Math.max(nMax, HojaPlano.RES / (enc[i][0] * HojaPlano.MM_PT));
            }
            int N = HojaPlano.escalaNormal(nMax);
            float esc = HojaPlano.RES / (HojaPlano.MM_PT * N);
            hp.escalaGeneral = N;
            for (int i = 0; i < 3; i++) {
                float r = esc / enc[i][0];
                HojaPlano.Vista v = new HojaPlano.Vista();
                v.tipo = i; v.nombre = nom[i]; v.escala = N;
                v.x = pos[i][0]; v.y = pos[i][1]; v.w = w; v.h = h;
                v.foto = vista.foto(ang[i][0], ang[i][1], W, H, new float[]{enc[i][1], enc[i][2], enc[i][3], enc[i][4] * r, enc[i][5] * r}, esc);
                hp.vistas.add(v);
            }
            HojaPlano.Vista iso = new HojaPlano.Vista();
            iso.tipo = 3; iso.nombre = "VISTA ISOMÉTRICA"; iso.escala = 0;
            iso.x = m + celdaW + 12; iso.y = top; iso.w = w; iso.h = h;
            iso.foto = vista.foto(-35, 28, W, H, null, 0);
            hp.vistas.add(iso);
        } catch (Throwable t) {
            anotarError(android.util.Log.getStackTraceString(t));
            aviso("No se pudo armar el plano (anotado en errores.txt)");
            return;
        }
        hp.alDetalle = (vi, sx, sy) -> detallePlano(hp, vi, sx, sy);

        android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(0xFF263238);
        TextView ayuda = new TextView(this);
        ayuda.setText("🖨 Plano · arrastre las vistas con el dedo · 🔍 Detalle: toque el botón y luego el sitio que quiere ampliar");
        ayuda.setTextColor(Color.WHITE);
        ayuda.setTextSize(12);
        ayuda.setPadding(dp(8), dp(6), dp(8), dp(4));
        l.addView(ayuda);
        l.addView(hp, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout f1 = new LinearLayout(this);
        f1.addView(boton("👁\nVistas", 0xFF37474F, () -> {
            String[] ns = new String[hp.vistas.size()];
            boolean[] on = new boolean[ns.length];
            for (int i = 0; i < ns.length; i++) { ns[i] = hp.vistas.get(i).nombre; on[i] = hp.vistas.get(i).visible; }
            new AlertDialog.Builder(this).setTitle("¿Qué vistas van en el plano?").setMultiChoiceItems(ns, on, (d, w2, si) -> on[w2] = si)
                    .setPositiveButton("✓ Listo", (d, w2) -> { for (int i = 0; i < ns.length; i++) hp.vistas.get(i).visible = on[i]; hp.invalidate(); })
                    .setNegativeButton("Cancelar", null).show();
        }), peso());
        f1.addView(boton("🔍\nDetalle", 0xFF1565C0, () -> { hp.poniendoDetalle = true; aviso("Toque el sitio de una vista que quiere ver ampliado"); }), peso());
        f1.addView(boton("🗑\nQuitar", 0xFFB71C1C, () -> {
            if (hp.escogida < 0) { aviso("Toque primero la vista que quiere quitar"); return; }
            HojaPlano.Vista v = hp.vistas.get(hp.escogida);
            if (v.tipo == 4) hp.vistas.remove(hp.escogida); else v.visible = false;
            hp.escogida = -1;
            hp.invalidate();
        }), peso());
        LinearLayout f2 = new LinearLayout(this);
        f2.addView(boton("📄\nPDF", 0xFF2E7D32, () -> {
            try {
                PdfDocument doc = new PdfDocument();
                PdfDocument.Page pg = doc.startPage(new PdfDocument.PageInfo.Builder(612, 792, 1).create());
                hp.dibujar(pg.getCanvas(), false);
                doc.finishPage(pg);
                guardarPdf(doc, "ChpWork_PlanoMontaje_");
            } catch (Throwable t) { anotarError(android.util.Log.getStackTraceString(t)); aviso("No se pudo hacer el PDF"); }
        }), peso());
        f2.addView(boton("🖼\nPNG", 0xFF2E7D32, () -> pngPlano(hp, false)), peso());
        f2.addView(boton("📲\nWhatsApp", 0xFF2E7D32, () -> pngPlano(hp, true)), peso());
        f2.addView(boton("✕\nCerrar", 0xFF455A64, dlg::dismiss), peso());
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(50));
        fp.topMargin = dp(4);
        l.addView(f1, fp);
        LinearLayout.LayoutParams fp2 = new LinearLayout.LayoutParams(-1, dp(50));
        fp2.topMargin = dp(4);
        fp2.bottomMargin = dp(4);
        l.addView(f2, fp2);
        dlg.setContentView(l);
        dlg.setOnDismissListener(d -> { for (HojaPlano.Vista v : hp.vistas) if (v.foto != null && v.foto.bmp != null) v.foto.bmp.recycle(); vista.invalidate(); });
        dlg.show();
    }

    /** Un detalle: el sitio tocado sale aparte a doble tamaño (escala normal), con su letra y su círculo. */
    private void detallePlano(HojaPlano hp, int vi, float sx, float sy) {
        try {
            HojaPlano.Vista pa = hp.vistas.get(vi);
            Vista3D.Foto pf = pa.foto;
            float[] w = pf.mundo(sx, sy);
            float nPadre = HojaPlano.RES / (pf.esc * HojaPlano.MM_PT);   // 1:N de la vista de donde sale
            int nd = 1;
            for (int e : HojaPlano.ESCALAS) if (e <= nPadre / 2 + 0.001f) nd = e;
            float esc = HojaPlano.RES / (HojaPlano.MM_PT * nd);
            float lado = 150;
            int px = Math.round(lado * HojaPlano.RES);
            HojaPlano.Vista d = new HojaPlano.Vista();
            d.tipo = 4;
            int n = 0;
            for (HojaPlano.Vista v : hp.vistas) if (v.tipo == 4) n++;
            d.letra = String.valueOf((char) ('A' + n));
            d.nombre = "DETALLE " + d.letra;
            d.escala = nd;
            d.padre = vi;
            d.w = lado; d.h = lado;
            d.foto = vista.foto(pf.giro, pf.elev, px, px, new float[]{w[0], w[1], w[2], 0, 0}, esc);
            d.circulo = new float[]{sx / HojaPlano.RES, sy / HojaPlano.RES, lado / 2 * nd / nPadre};
            float[] sitio = hp.sitioLibre(lado, lado);
            d.x = sitio[0]; d.y = sitio[1];
            hp.vistas.add(d);
            hp.escogida = hp.vistas.size() - 1;
            hp.invalidate();
            aviso("🔍 " + d.nombre + " a escala 1:" + nd + ". Arrástrelo donde lo quiera en la hoja");
        } catch (Throwable t) {
            anotarError(android.util.Log.getStackTraceString(t));
            aviso("No se pudo hacer el detalle");
        }
    }

    private void pngPlano(HojaPlano hp, boolean whatsapp) {
        try {
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(1275, 1650, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.drawColor(Color.WHITE);
            c.scale(1275f / 612f, 1650f / 792f);
            hp.dibujar(c, false);
            ContentValues cv = new ContentValues();
            String nom = "ChpWork_PlanoMontaje_" + nombreProyecto.replaceAll("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ]", "") + "_"
                    + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date()) + ".png";
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); }
            bm.recycle();
            if (!whatsapp) { aviso("✔ PNG guardado en Descargas/MiBarra/ChpWork"); return; }
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent wa = new Intent(i).setPackage("com.whatsapp");
            try { startActivity(wa); } catch (Exception e) { try { startActivity(Intent.createChooser(i, "Enviar el plano")); } catch (Exception ignored) { } }
        } catch (Throwable t) {
            anotarError(android.util.Log.getStackTraceString(t));
            aviso("No se pudo hacer la imagen");
        }
    }
}
