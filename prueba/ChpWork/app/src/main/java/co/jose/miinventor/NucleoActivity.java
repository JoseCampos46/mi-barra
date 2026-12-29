package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ChpWork v8.8 · EL CORAZÓN NUEVO (hecho de nuevo, simple y firme):
 * Boceto 1 → FINALIZAR → extrusión → pieza 3D → tocar la cara → boceto en esa cara →
 * círculo amarrado a los bordes → FINALIZAR → perforación con profundidad o pasante.
 * Con Alex 2 (voz) que pregunta cada paso. Las secciones de antes siguen en ☰.
 * v8.9: Ayudas ▾ (en vez de la fila de imanes), ESC en el teclado, el 0,0 titila, cambiar el largo
 * de una línea escogiendo la punta que se mueve (las líneas pegadas la siguen) y ▶ Aprender.
 * v9.0 (tanda 2): cotas de AutoCAD amarradas y editables (lineal, alineada, ángulo, radio, diámetro, coordenada,
 * línea base, continua, rápida), COPY, MIRROR, POLYGON, REGION, UNION, SUBTRACT, INTERSECT, el doctor y UCS (0,0 y giro).
 */
public class NucleoActivity extends Activity {

    static final String VERSION = "v10.2";
    static NBoceto pendiente; static String pendienteNombre;   // v10.2: un perfil DXF que entra como boceto cerrado

    private static final int BOCETO = 0, CARA = 1, TRES_D = 2;
    private static final int NADA = 0, LINE = 1, RECT = 2, CIRC = 3, MOVE = 4, ROT = 5, ERASE = 6, COTA = 7,
            PROF = 8, EXTR = 9, PROF_ED = 10, COTA_PUNTA = 11,
            COPY = 12, MIRROR = 13, DIM_PUNTOS = 14, DIM_ENT = 15, DIM_PUNTA = 16, DIM_LINEA = 17,
            BOOL = 18, REGION = 19, UCS_ORIGEN = 20, UCS_GIRO = 21, POLY = 22,
            ARRAY = 23, CHAMF = 24, DIST = 25, IDP = 26, ARCO = 27, FILLET = 28, MONT_XYZ = 29, RESTRIC = 30,
            OFFSET = 31, TRIM = 32, EXTEND = 33;
    private static final int GRABAR = 77, PERMISO_MIC = 21;

    private float dp;
    private SharedPreferences pref;
    private final Handler h = new Handler(Looper.getMainLooper());

    private TextView titulo, btnRec;
    private final TextView[] snapBtn = new TextView[5];
    private NVista2D v2;
    private NVista3D v3;
    private NTeclado tec;
    private Alex2 alex;
    private LinearLayout filaMenus, filaAcciones2D, filaAcciones3D, filaMontaje;
    private final ArrayList<NVista3D.Inst> mont = new ArrayList<>();
    private String montNombre = "";
    private TextView btnOps;

    private NPieza pieza = new NPieza();
    private boolean extruida, sucio, montajeActivo;
    private int modo = BOCETO, caraActual = NPieza.ARRIBA, perfEditando = -1, ladoActual = 0;
    private File archivo;

    private int cmd = NADA, paso;
    private double[] p0, ult, dirAnt;
    private double ancho, largoPend;
    // v9.0
    private int dimTipo, encadenar, boolOp, polyLados;
    // v9.1
    private int arrTipo, arrN1, arrN2, perfTipo, perfOp;
    private double arrD1, chafD, filR;
    private String perfRosca = "";
    private NBoceto.Ent chaf1;
    private NBoceto.Ref ref1;
    private NBoceto.Dim ultimaDim;
    private NBoceto.Ent ang1;
    private NBoceto.Lazo lazo1;
    private NBoceto.Ent selE;
    private double offD = 0;          // v9.7: distancia de OFFSET (se recuerda)
    private NVista2D.Cota cotaEd;
    private boolean eligiendo;
    private List<double[]> candidatos;

    private final ArrayList<String> atras = new ArrayList<>(), adelante = new ArrayList<>();

    // ==================================================================
    //  pantalla
    // ==================================================================

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        dp = getResources().getDisplayMetrics().density;
        pref = getPreferences(MODE_PRIVATE);
        getWindow().setStatusBarColor(0xFF0B0F16);
        getWindow().setNavigationBarColor(0xFF0B0F16);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF0E121A);

        // --- encabezado de una línea ---
        LinearLayout cab = new LinearLayout(this);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        cab.setBackgroundColor(0xFF18202E);
        cab.setPadding((int) (4 * dp), 0, (int) (4 * dp), 0);
        TextView menu = texto("☰", 24, 0xFFFFFFFF);
        menu.setOnClickListener(v -> menuPrincipal());
        cab.addView(menu, new LinearLayout.LayoutParams((int) (44 * dp), (int) (46 * dp)));
        titulo = texto("", 14, 0xFFFFFFFF);
        titulo.setGravity(Gravity.CENTER_VERTICAL);
        titulo.setSingleLine(true);
        titulo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        cab.addView(titulo, new LinearLayout.LayoutParams(0, (int) (46 * dp), 1));
        btnRec = boton("REC", 0xFFC62828, 12, this::grabar);
        LinearLayout.LayoutParams lr = new LinearLayout.LayoutParams((int) (58 * dp), (int) (32 * dp));
        lr.rightMargin = (int) (4 * dp);
        cab.addView(btnRec, lr);
        TextView mas = texto("⋮", 24, 0xFFFFFFFF);
        mas.setOnClickListener(v -> menuPuntos());
        cab.addView(mas, new LinearLayout.LayoutParams((int) (36 * dp), (int) (46 * dp)));
        TextView x = texto("✕", 20, 0xFFFFFFFF);
        x.setOnClickListener(v -> salir());
        cab.addView(x, new LinearLayout.LayoutParams((int) (36 * dp), (int) (46 * dp)));
        raiz.addView(cab);

        // v8.9: la fila de imanes de arriba se quitó: ahora están en Ayudas ▾ (más pantalla para dibujar)

        // --- hoja: boceto o 3D, y Alex encima ---
        FrameLayout hoja = new FrameLayout(this);
        v2 = new NVista2D(this);
        v3 = new NVista3D(this);
        v3.setVisibility(View.GONE);
        hoja.addView(v2, new FrameLayout.LayoutParams(-1, -1));
        hoja.addView(v3, new FrameLayout.LayoutParams(-1, -1));
        alex = new Alex2(this, new Alex2.Oyente() {
            @Override public void oir(String t) { oirVoz(t); }
            @Override public void estado(boolean a) { tec.alex(a); pref.edit().putBoolean("alexOn", a).apply(); }
        });
        alex.vista.fx = pref.getFloat("alexX", 0.97f);
        alex.vista.fy = pref.getFloat("alexY", 0.06f);
        alex.vista.opacidad = pref.getFloat("alexOp", 0.75f);
        alex.vista.tam = pref.getFloat("alexTam", 1f);
        hoja.addView(alex.vista, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(hoja, new LinearLayout.LayoutParams(-1, 0, 1));

        // --- línea de comandos y teclado ---
        tec = new NTeclado(this);
        raiz.addView(tec);

        // --- menús (2D) ---
        filaMenus = new LinearLayout(this);
        filaMenus.setPadding((int) (5 * dp), (int) (3 * dp), (int) (5 * dp), 0);
        String[] ms = {"Dibujar ▾", "Modificar ▾", "Cotas ▾", "Ayudas ▾"};
        Runnable[] ra = {this::menuDibujar, this::menuModificar, this::menuCotas, this::menuAyudas};
        for (int i = 0; i < ms.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (38 * dp), 1);
            lp.setMargins((int) (3 * dp), 0, (int) (3 * dp), 0);
            filaMenus.addView(boton(ms[i], 0xFF223047, 13, ra[i]), lp);
        }
        raiz.addView(filaMenus);

        // --- acciones (2D) ---
        filaAcciones2D = new LinearLayout(this);
        filaAcciones2D.setPadding((int) (5 * dp), (int) (5 * dp), (int) (5 * dp), (int) (5 * dp));
        accion(filaAcciones2D, "↶\nDESHACER", 0xFF6E46C8, 1, this::deshacer);
        accion(filaAcciones2D, "↷\nREHACER", 0xFF6E46C8, 1, this::rehacer);
        accion(filaAcciones2D, "⊕\nZOOM", 0xFF1E64D2, 1, () -> v2.zoomExtension());
        accion(filaAcciones2D, "×\nESC", 0xFF7A503C, 1, this::esc);
        accion(filaAcciones2D, "✔\nFINALIZAR", 0xFF2E9E43, 2.2f, this::finalizar);
        raiz.addView(filaAcciones2D);

        // --- acciones (3D) ---
        filaAcciones3D = new LinearLayout(this);
        filaAcciones3D.setPadding((int) (5 * dp), (int) (5 * dp), (int) (5 * dp), (int) (5 * dp));
        accion(filaAcciones3D, "◧\nVISTAS", 0xFF37474F, 1, this::vistas);
        accion(filaAcciones3D, "⊕\nZOOM", 0xFF1E64D2, 1, () -> v3.zoomExtension());
        btnOps = accion(filaAcciones3D, "▴\nOPERACIONES", 0xFF1565C0, 1.6f, this::operaciones);
        accion(filaAcciones3D, "📄\nPLANO", 0xFF6A1B9A, 1.2f, this::plano);
        accion(filaAcciones3D, "💾\nGUARDAR", 0xFF2E9E43, 1.4f, this::guardar);
        filaAcciones3D.setVisibility(View.GONE);
        raiz.addView(filaAcciones3D);
        // v9.2 · botones del montaje
        filaMontaje = new LinearLayout(this);
        filaMontaje.setPadding((int) (5 * dp), (int) (5 * dp), (int) (5 * dp), (int) (5 * dp));
        accion(filaMontaje, "➕\nPIEZA", 0xFF2E9E43, 1, this::montAgregar);
        accion(filaMontaje, "✥\nMOVER", 0xFF1565C0, 1, this::montMover);
        accion(filaMontaje, "⟳\nGIRAR", 0xFF37474F, 1, this::montGirar);
        accion(filaMontaje, "📋\nLISTA", 0xFF6A1B9A, 1, this::montLista);
        accion(filaMontaje, "💾\nGUARDAR", 0xFF2E7D32, 1.2f, this::montGuardar);
        accion(filaMontaje, "✕\nSALIR", 0xFF7A503C, 1, this::montSalir);
        filaMontaje.setVisibility(View.GONE);
        raiz.addView(filaMontaje);

        setContentView(raiz);

        // --- oyentes ---
        v2.b = pieza.base;
        v2.oyente = new NVista2D.Oyente() {
            @Override public void punto(double px, double py) { puntoRecibido(px, py); }
            @Override public void entidad(NBoceto.Ent e) { entidadTocada(e); }
            @Override public void cota(NVista2D.Cota c) { cotaTocada(c); }
            @Override public void etiqueta(int i) { elegir(i); }
        };
        v2.previa = this::previa;
        // v9.7 · COPY / MOVE: agarrar con el cuadrito, arrastrar y soltar donde quiere
        v2.agarre = new NVista2D.Agarre() {
            @Override public void agarro(NBoceto.Ent e, double bx, double by) {
                if (cmd == MOVE && v2.b.amarrado(e)) { selE = null; p0 = null; avisoAmarrado(e); return; }   // al soltar no pasa nada
                selE = e; v2.sel = e;
                p0 = new double[]{bx, by}; v2.base = p0; paso = 2;
                tec.linea.ponerAviso(nomCmd(cmd) + " · arrastre y suelte donde va (o escriba distancia<ángulo)");
            }
            @Override public void solto(double x, double y, boolean movio) {
                if (selE == null || p0 == null) return;
                if (!movio) { preguntar(null, nomCmd(cmd) + " · ¿Destino? Toque, o escriba distancia<ángulo", false, true, CHIPS_PUNTO); return; }
                if (cmd == COPY) copiarA(x - p0[0], y - p0[1]); else if (cmd == MOVE) moverA(x - p0[0], y - p0[1]);
            }
        };
        v3.oyente = this::caraTocada;
        tec.oyente = new NTeclado.Oyente() {
            @Override public void enter(String t) { NucleoActivity.this.enter(t.trim()); }
            @Override public void alex() { teclaAlex(); }
            @Override public void abc() { letras(); }
            @Override public void chip(String c) { NucleoActivity.this.chip(c); }
            @Override public void esc() { NucleoActivity.this.esc(); }
        };
        boolean fb = pref.getBoolean("fondoBlanco", false);
        v2.fondoBlanco = fb; v3.fondoBlanco = fb;
        cargarAyudas();
        pintarSnaps();
        reposo();
        refrescar();
        if (pref.getBoolean("alexOn", false) && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0)
            h.postDelayed(() -> alex.encender(), 600);
        recibirPerfil();
    }

    /** v10.2 · El perfil llega como boceto cerrado y de una pregunta el largo. */
    private void recibirPerfil() {
        NBoceto b = pendiente; if (b == null) return; pendiente = null; pieza = new NPieza(); pieza.nombre = pendienteNombre; pieza.base.ents.addAll(b.ents); archivo = null; sucio = false; extruida = false; irBoceto1();
        v2.postDelayed(() -> { v2.zoomExtension(); finalizar(); }, 500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        boolean on = alex.activo;
        alex.apagar();
        pref.edit().putBoolean("alexOn", on).apply();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pref.getBoolean("alexOn", false) && !alex.activo && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0)
            h.postDelayed(() -> { if (!alex.activo) alex.encender(); }, 500);
        pintarRec();
    }

    @Override
    protected void onDestroy() {
        alex.liberar();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (cmd != NADA || eligiendo) { esc(); return; }
        if (modo == CARA) { aviso("Boceto sin terminar: no se hizo nada"); ir3D(); return; }
        if (modo == BOCETO && extruida) { ir3D(); return; }
        salir();
    }

    private TextView texto(String t, int sp, int col) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(col);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private TextView boton(String t, int col, int sp, Runnable r) {
        TextView b = texto(t, sp, 0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(8 * dp);
        b.setBackground(g);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private TextView accion(LinearLayout fila, String t, int col, float peso, Runnable r) {
        TextView b = boton(t, col, 11, r);
        if (t.contains("FINALIZAR") || t.contains("GUARDAR")) b.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (50 * dp), peso);
        lp.setMargins((int) (3 * dp), 0, (int) (3 * dp), 0);
        fila.addView(b, lp);
        return b;
    }

    private void colorear(TextView b, int col) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(8 * dp);
        b.setBackground(g);
    }

    private void aviso(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    private void refrescar() {
        String nom = pieza.nombre == null || pieza.nombre.isEmpty() ? "sin nombre" : pieza.nombre;
        String donde;
        if (modo == BOCETO) donde = "Boceto 1";
        else if (modo == CARA) donde = "Boceto " + (perfEditando >= 0 ? perfEditando + 2 : pieza.perfs.size() + 2) + " (" + (caraActual == NPieza.ARRIBA ? "cara de arriba" : caraActual == NPieza.ABAJO ? "cara de abajo" : "lado " + (ladoActual + 1)) + ")";
        else donde = "Pieza";
        titulo.setText("ChpWork " + VERSION + " · " + nom + " · " + donde);
        boolean d3 = modo == TRES_D;
        v2.setVisibility(d3 ? View.GONE : View.VISIBLE);
        v3.setVisibility(d3 ? View.VISIBLE : View.GONE);
        filaMenus.setVisibility(d3 ? View.GONE : View.VISIBLE);
        filaAcciones2D.setVisibility(d3 ? View.GONE : View.VISIBLE);
        filaAcciones3D.setVisibility(d3 && !montajeActivo ? View.VISIBLE : View.GONE);
        filaMontaje.setVisibility(d3 && montajeActivo ? View.VISIBLE : View.GONE);
        if (montajeActivo) titulo.setText("ChpWork " + VERSION + " · Montaje " + (montNombre.isEmpty() ? "sin nombre" : montNombre) + " · " + mont.size() + " piezas");
        btnOps.setText("▴\nOPERACIONES (" + (1 + pieza.perfs.size()) + ")");
        v2.invalidate();
        v3.invalidate();
    }

    private void cambiarSnap(int k) {
        if (k == 0) v2.snapEnd = !v2.snapEnd;
        else if (k == 1) v2.snapMid = !v2.snapMid;
        else if (k == 2) v2.snapCen = !v2.snapCen;
        else if (k == 3) v2.snapQua = !v2.snapQua;
        else v2.orto = !v2.orto;
        pintarSnaps();
    }

    private void pintarSnaps() {
        if (snapBtn[0] == null) { v2.invalidate(); return; }   // v8.9: los imanes van en Ayudas ▾
        boolean[] on = {v2.snapEnd, v2.snapMid, v2.snapCen, v2.snapQua, v2.orto};
        for (int i = 0; i < 5; i++) {
            colorear(snapBtn[i], on[i] ? 0xFFFFB800 : 0xFF2A3446);
            snapBtn[i].setTextColor(on[i] ? 0xFF141414 : 0xFF96A0B4);
        }
    }

    // ==================================================================
    //  preguntar / estado
    // ==================================================================

    /** Pone la pregunta en la línea de comandos y Alex la dice. */
    private void preguntar(String voz, String aviso, boolean numero, boolean punto, String... chips) {
        tec.linea.ponerAviso(aviso);
        v2.esperaPunto = punto;
        v2.esperaEnt = false;
        tec.chips(chips);
        if (numero) tec.mostrarTeclas(true);
        if (alex.activo && voz != null) alex.decir(voz);
        else if (voz != null) alex.vista.burbuja = voz;
        v2.invalidate();
    }

    private static final String[] CHIPS_PUNTO = {"0,0", "CENTER", "MID", "END", "QUA", "LIBRE"};

    private void reposo() {
        cmd = NADA; paso = 0; eligiendo = false; candidatos = null;
        v2.esperaPunto = false; v2.esperaEnt = false;
        v2.agarrar = false; v2.agarrada = null; v2.rastreo.clear();
        v2.cajTitulo = null;
        v2.etiquetas.clear();
        v2.base = null;
        tec.chips();
        if (modo == TRES_D) tec.linea.ponerAviso("Pieza · toque la cara de arriba o de abajo para hacerle un boceto");
        else if (modo == CARA) tec.linea.ponerAviso("Boceto en la cara · dibuje la perforación (CIRCLE o RECTANG) y FINALIZAR");
        else tec.linea.ponerAviso("Comando: escoja Dibujar ▾ (LINE, RECTANG, CIRCLE) o dígale a Alex");
        v2.invalidate();
    }

    private void esc() {
        tec.linea.limpiar();
        v2.sel = null;
        v2.resaltar = null;
        v2.sueltas.clear();
        reposo();
        if (alex.activo) alex.decir("Cancelado.");
    }

    // ==================================================================
    //  comandos
    // ==================================================================

    private void menuDibujar() {
        lista("Dibujar", new String[]{"╱  LINE · Línea", "▭  RECTANG · Rectángulo", "◯  CIRCLE · Círculo", "⬡  POLYGON · Polígono",
                        "◠  ARC · Arco (centro, inicio, fin)"},
                i -> iniciar(i == 0 ? LINE : i == 1 ? RECT : i == 2 ? CIRC : i == 3 ? POLY : ARCO));
    }

    private void menuModificar() {
        lista("Modificar", new String[]{"✥  MOVE · Mover", "⧉  COPY · Copiar", "⟳  ROTATE · Rotar", "⇋  MIRROR · Espejo", "✕  ERASE · Borrar",
                "▣  REGION · Revisar una figura cerrada", "⊕  UNION · Unir dos figuras", "⊖  SUBTRACT · Restar (quitar una de la otra)",
                "⊗  INTERSECT · Dejar lo común", "🩺  Doctor · ¿dónde está abierto?",
                "▦  ARRAY · Patrón (filas y columnas, o en círculo)", "◣  CHAMFER · Chaflán en una esquina", "◜  FILLET · Redondear una esquina",
                "📏  DIST · Medir distancia", "📍  ID · Coordenada de un punto",
                "⫽  OFFSET · Copia paralela a una distancia", "✂  TRIM · Cortar hasta donde cruza", "⟼  EXTEND · Alargar hasta otra línea"}, i -> {
            switch (i) {
                case 0: iniciar(MOVE); break;
                case 1: iniciar(COPY); break;
                case 2: iniciar(ROT); break;
                case 3: iniciar(MIRROR); break;
                case 4: iniciar(ERASE); break;
                case 5: iniciar(REGION); break;
                case 6: boolOp = Booleana.UNION; iniciar(BOOL); break;
                case 7: boolOp = Booleana.RESTA; iniciar(BOOL); break;
                case 8: boolOp = Booleana.CRUCE; iniciar(BOOL); break;
                case 9: doctor(false); break;
                case 10: iniciar(ARRAY); break;
                case 11: iniciar(CHAMF); break;
                case 12: iniciar(FILLET); break;
                case 13: iniciar(DIST); break;
                case 14: iniciar(IDP); break;
                case 15: iniciar(OFFSET); break;
                case 16: iniciar(TRIM); break;
                default: iniciar(EXTEND);
            }
        });
    }

    private void menuCotas() {
        if (modo == TRES_D) return;
        String[] it = {"↔  DIMLINEAR · Lineal (horizontal o vertical)", "⤢  DIMALIGNED · Alineada", "∠  DIMANGULAR · Ángulo",
                "◔  DIMRADIUS · Radio", "⌀  DIMDIAMETER · Diámetro", "⟲  DIMJOGGED · Radio quebrado", "⌖  DIMORDINATE · Coordenada (X, Y desde el 0,0)",
                "⊢  DIMBASELINE · Línea base", "⊢⊢ DIMCONTINUE · Continua", "⚡  QDIM · Rápida (toque la figura)",
                "◜  DIMARC · Largo de arco", "⊥  RESTRICCIONES (como Inventor): horizontal, vertical, paralela…",
                (v2.verCotas ? "Ocultar" : "Mostrar") + " los números de las cotas", "❓  ¿Cómo cambio una medida?", "❓  ¿Cómo amarro el círculo al borde?"};
        lista("Cotas", it, i -> {
            switch (i) {
                case 0: empezarDim(NBoceto.D_HOR, 0); break;
                case 1: empezarDim(NBoceto.D_ALI, 0); break;
                case 2: empezarDimEnt(NBoceto.D_ANG); break;
                case 3: case 5: empezarDimEnt(NBoceto.D_RAD); break;
                case 4: empezarDimEnt(NBoceto.D_DIA); break;
                case 6: empezarDim(NBoceto.D_ORX, 0); break;
                case 7: case 8:
                    if (ultimaDim == null || (ultimaDim.tipo != NBoceto.D_HOR && ultimaDim.tipo != NBoceto.D_VER && ultimaDim.tipo != NBoceto.D_ALI)) {
                        info("Primero haga una cota Lineal o Alineada. Después, Línea base mide todo desde el mismo primer punto y Continua sigue una detrás de otra.");
                        return;
                    }
                    empezarDim(ultimaDim.tipo, i == 7 ? 1 : 2); break;
                case 9: empezarDimEnt(-1); break;
                case 10: empezarDimEnt(-2); break;
                case 11: menuRestric(); break;
                case 12: v2.verCotas = !v2.verCotas; v2.invalidate(); break;
                case 13: info("Toque el número suave (por ejemplo 200, 45° o Ø9.52). Escriba la medida nueva y ENTER.\n\nSi la cota une dos puntos, toque el punto que se mueve (1 o 2): el otro se queda quieto y las líneas pegadas lo siguen.\nSi es un ángulo, toque la línea que gira (1 o 2)."); break;
                default: info("En el boceto sobre la cara, cada círculo o rectángulo trae dos cotas suaves al borde más cercano (una horizontal y una vertical). Toque el número y escriba la distancia: la figura se mueve y queda amarrada.");
            }
        });
    }

    /** v8.9 · Ayudas ▾ como en AutoCAD: unas vienen prendidas; se prenden o apagan tocándolas. */
    private void menuAyudas() {
        final String[] nom = {"END · Endpoint (punta)", "MID · Midpoint (mitad)", "CEN · Center (centro)", "QUA · Quadrant (cuadrante)",
                "0,0 · Origen (titila)", "ORTHO · solo horizontal / vertical", "OTRACK · rastreo (línea punteada alineada)"};
        final boolean[] on = {v2.snapEnd, v2.snapMid, v2.snapCen, v2.snapQua, v2.snapOri, v2.orto, v2.otrack};
        new AlertDialog.Builder(this).setTitle("Ayudas · toque para prender o apagar")
                .setMultiChoiceItems(nom, on, (d, w, si) -> {
                    switch (w) {
                        case 0: v2.snapEnd = si; break;
                        case 1: v2.snapMid = si; break;
                        case 2: v2.snapCen = si; break;
                        case 3: v2.snapQua = si; break;
                        case 4: v2.snapOri = si; break;
                        case 6: v2.otrack = si; break;
                        default: v2.orto = si;
                    }
                    pref.edit().putBoolean("ay" + w, si).apply();
                    v2.invalidate();
                })
                .setPositiveButton("Listo", null)
                .setNeutralButton("UCS…", (d, w) -> menuUcs()).show();
    }

    /** v9.0 · UCS del boceto: el 0,0 donde usted quiera, o girar todo el dibujo alrededor del 0,0. */
    private void menuUcs() {
        if (modo != BOCETO) { info("En el boceto sobre la cara el 0,0 lo pone la cara de la pieza. El UCS se usa en el Boceto 1."); return; }
        lista("UCS · el plano XY del boceto", new String[]{"⌖  Poner el 0,0 en un punto (el dibujo se corre)", "⟳  Girar todo el dibujo alrededor del 0,0"},
                i -> iniciar(i == 0 ? UCS_ORIGEN : UCS_GIRO));
    }

    private void cargarAyudas() {
        v2.snapEnd = pref.getBoolean("ay0", true); v2.snapMid = pref.getBoolean("ay1", true);
        v2.snapCen = pref.getBoolean("ay2", true); v2.snapQua = pref.getBoolean("ay3", true);
        v2.snapOri = pref.getBoolean("ay4", true); v2.orto = pref.getBoolean("ay5", false);
        v2.otrack = pref.getBoolean("ay6", true);
    }

    private void info(String t) { new AlertDialog.Builder(this).setMessage(t).setPositiveButton("Entendido", null).show(); }

    interface Elige { void i(int w); }

    private void lista(String t, String[] it, Elige e) {
        new AlertDialog.Builder(this).setTitle(t).setItems(it, (d, w) -> e.i(w)).show();
    }

    private void iniciar(int c) {
        if (modo == TRES_D) return;
        tec.linea.limpiar();
        eligiendo = false;
        v2.etiquetas.clear();
        cmd = c; paso = 0;
        v2.resaltar = null;
        v2.cajTitulo = null;
        tec.linea.limpiar();
        NBoceto.Ent s = v2.sel;
        switch (c) {
            case POLY:
                preguntar("¿Centro?", "POLYGON · ¿Centro? Toque, o diga: cero cero, centro…", false, true, CHIPS_PUNTO);
                break;
            case ARRAY:
                if (s != null) { entidadTocada(s); return; }
                v2.esperaEnt = true; v2.esperaPunto = false;
                tec.chips();
                tec.linea.ponerAviso("ARRAY · toque la figura que se repite (ej. el círculo del hueco)");
                if (alex.activo) alex.decir("Toque la figura que se repite.");
                break;
            case ARCO:
                preguntar("¿Centro?", "ARC · ¿Centro del arco?", false, true, CHIPS_PUNTO);
                break;
            case FILLET:
                tec.linea.ponerTexto(filR > 0 ? NBoceto.n(filR) : "10");
                preguntar("¿Radio?", "FILLET · ¿Radio del redondeo (mm)? y ENTER", true, false);
                break;
            case CHAMF:
                tec.linea.ponerTexto(chafD > 0 ? NBoceto.n(chafD) : "10");
                preguntar("¿Distancia del chaflán?", "CHAMFER · ¿Distancia (mm) desde la esquina? y ENTER", true, false);
                break;
            case DIST:
                preguntar("¿Primer punto?", "DIST · ¿Primer punto?", false, true, CHIPS_PUNTO);
                break;
            case IDP:
                preguntar("¿Qué punto?", "ID · toque el punto (le digo su X, Y desde el 0,0)", false, true, CHIPS_PUNTO);
                break;
            case REGION:
                v2.esperaPunto = false; v2.esperaEnt = false;
                tec.chips();
                tec.linea.ponerAviso("REGION · toque ADENTRO de la figura que quiere revisar");
                if (alex.activo) alex.decir("Toque adentro de la figura.");
                break;
            case BOOL:
                tec.chips();
                v2.esperaPunto = false; v2.esperaEnt = false;
                tec.linea.ponerAviso(nomBool() + " · toque ADENTRO de la primera figura" + (boolOp == Booleana.RESTA ? " (la que se queda)" : ""));
                if (alex.activo) alex.decir("Toque adentro de la primera figura.");
                break;
            case UCS_ORIGEN:
                preguntar("¿Dónde va el cero cero?", "UCS · toque el punto que será el nuevo 0,0 (todo el dibujo se corre)", false, true, "CENTER", "MID", "END", "QUA", "LIBRE");
                break;
            case UCS_GIRO:
                preguntar("¿Ángulo?", "UCS · ¿cuántos grados gira todo el dibujo alrededor del 0,0? (+ contra las manecillas)", true, false);
                break;
            case LINE:
                preguntar("¿Primer punto?", "LINE · ¿Primer punto? Toque, o diga: cero cero, centro, midpoint, endpoint, libre", false, true, CHIPS_PUNTO);
                break;
            case RECT:
                if (modo == BOCETO && v2.b.vacio()) {   // el primero arranca en el 0,0 (origen del dibujo)
                    p0 = new double[]{0, 0}; paso = 1;
                    preguntar("¿Ancho X?", "RECTANG · ¿Ancho (X)? (o ancho,alto) y ENTER", true, false);
                } else preguntar("¿Primer punto?", "RECTANG · ¿Primer punto (esquina)?", false, true, CHIPS_PUNTO);
                break;
            case CIRC:
                preguntar("¿Centro?", "CIRCLE · ¿Centro? Toque, o diga: centro, cero cero, midpoint…", false, true, CHIPS_PUNTO);
                break;
            case OFFSET:
                tec.linea.ponerTexto(offD > 0 ? NBoceto.n(offD) : "10");
                preguntar("¿Distancia?", "OFFSET · ¿A qué distancia (mm)? y ENTER", true, false);
                break;
            case TRIM: case EXTEND:
                v2.sel = null;
                v2.esperaEnt = true; v2.esperaPunto = false;
                tec.chips();
                tec.linea.ponerAviso(c == TRIM ? "TRIM · toque con el cuadrito el pedazo que va a cortar (ESC termina)"
                        : "EXTEND · toque la línea cerca de la punta que va a alargar (ESC termina)");
                if (alex.activo) alex.decir(c == TRIM ? "Toque el pedazo que va a cortar." : "Toque la punta que va a alargar.");
                break;
            case MOVE: case ROT: case ERASE: case COPY: case MIRROR:
                if (s != null) { entidadTocada(s); return; }
                v2.esperaEnt = true; v2.esperaPunto = false;
                v2.agarrar = c == MOVE || c == COPY;
                tec.chips();
                tec.linea.ponerAviso(nomCmd(c) + (v2.agarrar ? " · ponga el cuadrito sobre el objeto, espere que lo agarre y arrástrelo" : " · toque el objeto con el cuadrito"));
                if (alex.activo) alex.decir("Toque el objeto.");
                break;
        }
        v2.invalidate();
    }

    private static String nomCmd(int c) {
        return c == MOVE ? "MOVE" : c == ROT ? "ROTATE" : c == ERASE ? "ERASE" : c == COPY ? "COPY" : c == OFFSET ? "OFFSET"
                : c == TRIM ? "TRIM" : c == EXTEND ? "EXTEND" : "MIRROR";
    }

    private String nomBool() { return boolOp == Booleana.UNION ? "UNION" : boolOp == Booleana.RESTA ? "SUBTRACT" : "INTERSECT"; }

    private void puntoRecibido(double x, double y) {
        if (eligiendo) return;
        double[] p = {x, y};
        switch (cmd) {
            case POLY:
                if (paso == 0) { p0 = p; paso = 1; preguntar("¿Cuántos lados?", "POLYGON · ¿Cuántos lados? (3 a 24) y ENTER", true, false); }
                break;
            case COPY:
                if (paso == 1) { p0 = p; v2.base = p; paso = 2; preguntar("¿Destino?", "COPY · ¿Destino? Toque o escriba distancia<ángulo (sigue copiando; ESC termina)", false, true, CHIPS_PUNTO); }
                else if (paso == 2) copiarA(p[0] - p0[0], p[1] - p0[1]);
                break;
            case OFFSET:
                if (paso == 2 && selE != null) {
                    NBoceto.Ent o = Recorte.offset(selE, offD, x, y);
                    if (o == null) { aviso("Con esa distancia no cabe (queda en cero)"); return; }
                    guardarAtras();
                    v2.b.ents.add(o);
                    sucio = true;
                    if (alex.activo) alex.decir("Listo.");
                    paso = 1; selE = null; v2.sel = null;
                    v2.esperaEnt = true; v2.esperaPunto = false;
                    tec.chips();
                    tec.linea.ponerAviso("OFFSET " + NBoceto.n(offD) + " · toque otro objeto con el cuadrito (ESC termina)");
                }
                break;
            case MIRROR:
                if (paso == 1) { p0 = p; v2.base = p; paso = 2; preguntar("¿Segundo punto?", "MIRROR · ¿Segundo punto de la línea de espejo? (ORTHO ayuda)", false, true, CHIPS_PUNTO); }
                else if (paso == 2) espejo(p0, p);
                break;
            case DIM_PUNTOS:
                dimPunto(x, y);
                return;
            case ARCO:
                if (paso == 0) { p0 = p; v2.base = p; paso = 1; preguntar("¿Inicio?", "ARC · ¿Punto donde empieza? (el radio sale de ahí)", false, true, CHIPS_PUNTO); }
                else if (paso == 1) {
                    if (Math.hypot(x - p0[0], y - p0[1]) < 1e-6) { aviso("El inicio no puede ser el centro"); return; }
                    ult = p; paso = 2;
                    preguntar("¿Fin?", "ARC · ¿Dónde termina? (gira contra las manecillas) · o escriba el ángulo del arco", false, true, CHIPS_PUNTO);
                } else {
                    double r = Math.hypot(ult[0] - p0[0], ult[1] - p0[1]);
                    double ga = Math.toDegrees(Math.atan2(ult[1] - p0[1], ult[0] - p0[0])), gb = Math.toDegrees(Math.atan2(y - p0[1], x - p0[0]));
                    hacerArco(r, ga, gb);
                }
                return;
            case ARRAY:
                if (arrTipo == 1 && paso == 1) {
                    p0 = p; paso = 2;
                    tec.linea.ponerTexto("6");
                    preguntar("¿Cuántas en total?", "ARRAY · ¿Cuántas en total alrededor? (contando la que ya está)", true, false);
                }
                return;
            case DIST:
                if (paso == 0) { p0 = p; v2.base = p; paso = 1; preguntar("¿Segundo punto?", "DIST · ¿Segundo punto?", false, true, CHIPS_PUNTO); return; }
                {
                    double dx = x - p0[0], dy = y - p0[1];
                    info("📏 Distancia: " + NBoceto.n(Math.hypot(dx, dy)) + " mm\nΔX: " + NBoceto.n(dx) + "   ΔY: " + NBoceto.n(dy)
                            + "\nÁngulo: " + NBoceto.n(Math.toDegrees(Math.atan2(dy, dx))) + "°");
                    reposo();
                }
                return;
            case IDP:
                info("📍 Punto\nX = " + NBoceto.n(x) + "\nY = " + NBoceto.n(y) + "\n(desde el 0,0)");
                reposo();
                return;
            case UCS_ORIGEN: {
                guardarAtras();
                for (NBoceto.Ent e : v2.b.ents) e.mover(-x, -y);
                sucio = true;
                if (alex.activo) alex.decir("Listo, ahí quedó el cero cero.");
                aviso("✔ El 0,0 quedó en ese punto");
                reposo();
                v2.zoomExtension();
                return;
            }
            case LINE:
                if (paso == 0) {
                    p0 = p; ult = p; dirAnt = null; v2.base = p; paso = 1;
                    preguntar("¿Siguiente punto?", "LINE · ¿Siguiente punto? (largo<ángulo) · FINALIZAR termina", false, true, CHIPS_PUNTO);
                } else {
                    if (Math.hypot(p[0] - ult[0], p[1] - ult[1]) < 1e-6) return;
                    guardarAtras();
                    v2.b.ents.add(NBoceto.Ent.linea(ult[0], ult[1], p[0], p[1]));
                    dirAnt = new double[]{p[0] - ult[0], p[1] - ult[1]};
                    ult = p; v2.base = p;
                    preguntar("¿Siguiente punto?", "LINE · ¿Siguiente punto? (largo<ángulo) · FINALIZAR termina", false, true, CHIPS_PUNTO);
                }
                break;
            case RECT:
                if (paso == 0) { p0 = p; paso = 1; preguntar("¿Ancho X?", "RECTANG · ¿Ancho (X)? (o ancho,alto) y ENTER", true, false); }
                break;
            case CIRC:
                if (paso == 0) { p0 = p; paso = 1; preguntar("¿Diámetro?", "CIRCLE · ¿Diámetro? (3/8 = pulgadas) y ENTER", true, false); }
                break;
            case MOVE:
                if (paso == 1) { p0 = p; v2.base = p; paso = 2; preguntar("¿Destino?", "MOVE · ¿Destino? Toque, o escriba distancia<ángulo", false, true, CHIPS_PUNTO); }
                else if (paso == 2) moverA(p[0] - p0[0], p[1] - p0[1]);
                break;
            case ROT:
                if (paso == 1) { p0 = p; v2.base = p; paso = 2; preguntar("¿Ángulo?", "ROTATE · gire con el dedo y suelte, o escriba el ángulo (+ contra las manecillas)", true, true); }
                else if (paso == 2 && p0 != null && Math.hypot(x - p0[0], y - p0[1]) > 1e-9) {
                    girarSel(Math.toDegrees(Math.atan2(y - p0[1], x - p0[0])));
                }
                break;
        }
        v2.invalidate();
    }

    private void entidadTocada(NBoceto.Ent e) {
        if (modo == TRES_D) return;
        if (cmd == DIM_ENT) { dimEnt(e); return; }
        if (cmd == RESTRIC) { restToque(e); return; }
        if (cmd == REGION || cmd == BOOL) { regionToque(v2.ultX, v2.ultY); return; }
        if (cmd == ARRAY && paso == 0) {
            if (e == null) return;
            selE = e; v2.sel = e; v2.esperaEnt = false;
            lista("ARRAY · ¿cómo se repite?", new String[]{"▦  Rectangular (columnas y filas)", "◎  Circular (alrededor de un centro)"}, i -> {
                arrTipo = i; paso = 1;
                if (i == 0) { tec.linea.ponerTexto("2"); preguntar("¿Cuántas columnas?", "ARRAY · ¿Cuántas columnas (hacia X)? (contando la que ya está)", true, false); }
                else preguntar("¿Centro?", "ARRAY · ¿Centro del círculo del patrón?", false, true, CHIPS_PUNTO);
            });
            return;
        }
        if (cmd == FILLET && paso == 1) {
            if (e == null || e.tipo != NBoceto.LIN) { aviso("Toque una línea"); return; }
            if (chaf1 == null) { chaf1 = e; v2.sel = e; tec.linea.ponerAviso("FILLET · toque la segunda línea de la esquina"); v2.invalidate(); return; }
            if (e == chaf1) return;
            NBoceto.Ent a = chaf1;
            chaf1 = null;
            guardarAtras();
            String err = redondear(a, e, filR, null);
            if (err != null) { aviso(err); atras.remove(atras.size() - 1); return; }
            sucio = true; v2.sel = null;
            if (alex.activo) alex.decir("Redondeo listo.");
            reposo();
            return;
        }
        if (cmd == CHAMF && paso == 1) {
            if (e == null || e.tipo != NBoceto.LIN) { aviso("Toque una línea"); return; }
            if (chaf1 == null) { chaf1 = e; v2.sel = e; tec.linea.ponerAviso("CHAMFER · toque la segunda línea de la esquina"); v2.invalidate(); return; }
            if (e == chaf1) return;
            chaflan(chaf1, e);
            return;
        }
        if (cmd == OFFSET && paso == 1) {
            if (e == null) return;
            selE = e; v2.sel = e; paso = 2;
            preguntar("¿Hacia qué lado?", "OFFSET · toque hacia qué lado va la copia (afuera o adentro)", false, true);
            return;
        }
        if (cmd == TRIM || cmd == EXTEND) {
            if (e == null) return;
            if (cmd == EXTEND) {
                if (e.tipo != NBoceto.LIN) { aviso("EXTEND alarga líneas"); return; }
                guardarAtras();
                if (!Recorte.extend(v2.b, e, v2.ultX, v2.ultY)) { atras.remove(atras.size() - 1); aviso("Adelante de esa punta no hay nada con qué tocarse"); return; }
                sucio = true;
                if (alex.activo) alex.decir("Alargada.");
                v2.invalidate();
                return;
            }
            guardarAtras();
            NBoceto.Ent cual = e;
            if (e.tipo == NBoceto.REC) {   // el rectángulo se vuelve 4 líneas para cortar un lado
                List<NBoceto.Ent> ls = Recorte.explotar(e);
                v2.b.quitarDimsDe(e);
                int k = v2.b.ents.indexOf(e);
                v2.b.ents.remove(e);
                v2.b.ents.addAll(k, ls);
                cual = v2.b.tocar(v2.ultX, v2.ultY, v2.tolMundo());
                if (cual == null) cual = ls.get(0);
            }
            List<NBoceto.Ent> quedan = Recorte.trim(v2.b, cual, v2.ultX, v2.ultY);
            if (quedan == null) {
                if (cual != e) { sucio = true; v2.invalidate(); }
                else atras.remove(atras.size() - 1);
                aviso("Ese pedazo no cruza con nada · para quitarlo entero use ERASE");
                return;
            }
            v2.b.quitarDimsDe(cual);
            int k = v2.b.ents.indexOf(cual);
            v2.b.ents.remove(cual);
            v2.b.ents.addAll(Math.max(0, k), quedan);
            sucio = true;
            if (alex.activo) alex.decir("Cortado.");
            v2.invalidate();
            return;
        }
        if (cmd == MOVE || cmd == ROT || cmd == ERASE || cmd == COPY || cmd == MIRROR) {
            if (e == null) return;
            if ((cmd == MOVE || cmd == ROT) && v2.b.amarrado(e)) { avisoAmarrado(e); return; }
            selE = e; v2.sel = e;
            v2.esperaEnt = false;
            if (cmd == ERASE) {
                guardarAtras();
                v2.b.quitarDimsDe(e);
                v2.b.ents.remove(e);
                v2.sel = null;
                sucio = true;
                if (alex.activo) alex.decir("Borrado.");
                reposo();
                return;
            }
            paso = 1;
            if (cmd == MIRROR) {
                preguntar("¿Primer punto del espejo?", "MIRROR · ¿Primer punto de la línea de espejo?", false, true, CHIPS_PUNTO);
                return;
            }
            preguntar("¿Punto base?", nomCmd(cmd) + " · ¿Punto " + (cmd == ROT ? "de giro" : "base") + "? Diga centro, endpoint, midpoint… o toque",
                    false, true, "CENTER", "END", "MID", "QUA", "0,0", "LIBRE");
            return;
        }
        if (cmd != NADA) return;
        v2.sel = e;
        if (e != null) {
            // v9.1: tocar la figura abre de una su medida (es paramétrico: el número es su cota)
            abrirMedida(e, e.tipo == NBoceto.LIN ? "L" : e.tipo == NBoceto.REC ? "W" : e.tipo == NBoceto.ARC ? "R" : "D");
            return;
        } else reposo();
        v2.invalidate();
    }

    private void cotaTocada(NVista2D.Cota c) {
        if (cmd != NADA || modo == TRES_D) return;
        cotaEd = c; cmd = COTA;
        v2.sel = c.e;
        v2.cajX = v2.mx(c.zona.centerX()); v2.cajY = v2.my(c.zona.centerY());
        v2.cajTexto = () -> tec.linea.buf.toString();
        if ("DIM".equals(c.clave)) {
            int t = c.dim.tipo;
            String que = t == NBoceto.D_ANG ? "Ángulo (grados)" : t == NBoceto.D_RAD ? "Radio" : t == NBoceto.D_DIA ? "Diámetro"
                    : t == NBoceto.D_ORX ? "X desde el 0,0" : t == NBoceto.D_ORY ? "Y desde el 0,0" : "Distancia";
            tec.linea.ponerTexto(NBoceto.n(c.valor));
            v2.cajTitulo = que;
            preguntar("¿" + que + "?", que + " · ahora " + NBoceto.n(c.valor) + " · escriba la nueva y ENTER", true, false);
            return;
        }
        if ("A".equals(c.clave)) {
            tec.linea.ponerTexto(NBoceto.n(c.valor));
            v2.cajTitulo = "Ángulo ° (0 = derecha, 90 = arriba)";
            preguntar("¿Ángulo?", "Ángulo de la línea · ahora " + NBoceto.n(c.valor) + "° · escriba el nuevo y ENTER", true, false);
            return;
        }
        String que = c.clave.equals("PX") ? "Distancia al borde (horizontal)" : c.clave.equals("PY") ? "Distancia al borde (vertical)"
                : c.clave.equals("D") ? "Diámetro" : c.clave.equals("R") ? "Radio" : c.clave.equals("W") ? "Ancho (X)" : c.clave.equals("H") ? "Alto (Y)" : "Largo";
        tec.linea.ponerTexto(NBoceto.n(c.valor));
        v2.cajTitulo = que;
        if ("W".equals(c.clave)) preguntar("¿" + que + "?", que + " · escriba y ENTER", true, false, "ALTO ↕");
        else if ("H".equals(c.clave)) preguntar("¿" + que + "?", que + " · escriba y ENTER", true, false, "ANCHO ↔");
        else preguntar("¿" + que + "?", que + " · ahora " + NBoceto.n(c.valor) + " · escriba la nueva y ENTER", true, false);
    }

    /** v9.1 · Tocar la figura (sin comando) abre de una el cajetín de su medida: línea = largo, rectángulo = ancho, círculo = Ø. */
    private void abrirMedida(NBoceto.Ent e, String clave) {
        NVista2D.Cota c = new NVista2D.Cota();
        c.e = e; c.clave = clave;
        c.valor = "L".equals(clave) ? e.largo() : "W".equals(clave) ? Math.abs(e.w) : "H".equals(clave) ? Math.abs(e.h) : "R".equals(clave) ? e.d / 2 : e.d;
        double[] ce = e.centro();
        if ("W".equals(clave)) { double[][] q = e.esquinas(); ce = new double[]{(q[0][0] + q[1][0]) / 2, (q[0][1] + q[1][1]) / 2}; }
        else if ("H".equals(clave)) { double[][] q = e.esquinas(); ce = new double[]{(q[0][0] + q[3][0]) / 2, (q[0][1] + q[3][1]) / 2}; }
        else if ("D".equals(clave)) ce = new double[]{e.cx, e.cy + e.d / 2};
        else if ("R".equals(clave)) ce = e.pArco(e.ga + e.barrido() / 2);
        float x = v2.sx(ce[0]), y = v2.sy(ce[1]);
        c.zona.set(x - 1, y - 1, x + 1, y + 1);
        cmd = NADA;
        cotaTocada(c);
    }

    // ---------------- texto (teclado o voz) ----------------

    private void enter(String t) {
        try {
            if (eligiendo) {
                int k = (int) Math.round(Formula2.eval(t)) - 1;
                elegir(k);
                return;
            }
            if (t.isEmpty()) {
                if (cmd == LINE) { esc(); return; }
                return;
            }
            switch (cmd) {
                case LINE: {
                    double[] p = textoPunto(t, paso == 0 ? null : ult, false, paso == 0 ? null : dirAnt);
                    if (p != null) puntoRecibido(p[0], p[1]);
                    return;
                }
                case RECT:
                    if (paso == 0) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    if (paso == 1) {
                        if (t.contains(",")) {
                            String[] a = t.split(",");
                            crearRect(Formula2.eval(a[0]), Formula2.eval(a[1]));
                            return;
                        }
                        ancho = Formula2.eval(t);
                        if (Math.abs(ancho) < 1e-9) { aviso("El ancho no puede ser 0"); return; }
                        paso = 2;
                        preguntar("¿Alto Y?", "RECTANG · ancho " + NBoceto.n(ancho) + " ✓ · ¿Alto (Y)? y ENTER", true, false);
                        return;
                    }
                    crearRect(ancho, Formula2.eval(t));
                    return;
                case CIRC:
                    if (paso == 0) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    double d = Formula2.eval(t);
                    if (d <= 0) { aviso("El diámetro debe ser mayor que 0"); return; }
                    guardarAtras();
                    nuevaEnCara(NBoceto.Ent.circ(p0[0], p0[1], d));
                    sucio = true;
                    if (alex.activo) alex.decir("Círculo listo.");
                    reposo();
                    return;
                case MOVE:
                    if (paso == 1) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    if (paso == 2) { double[] q = textoPunto(t, new double[]{0, 0}, true, null); if (q != null) moverA(q[0], q[1]); return; }
                    return;
                case ROT:
                    if (paso == 1) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    if (paso == 2) {
                        girarSel(Formula2.eval(t.replace("°", "")));
                    }
                    return;
                case ARRAY: {
                    if (arrTipo == 1 && paso == 1) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    double v = Formula2.eval(t);
                    if (arrTipo == 0) {
                        if (paso == 1) { arrN1 = (int) Math.round(v); if (arrN1 < 1) { aviso("Mínimo 1"); return; } paso = 2;
                            preguntar("¿Distancia entre columnas?", "ARRAY · ¿Distancia entre columnas (X, de centro a centro)? (− = a la izquierda)", true, false); return; }
                        if (paso == 2) { arrD1 = v; paso = 3; tec.linea.ponerTexto("1");
                            preguntar("¿Cuántas filas?", "ARRAY · ¿Cuántas filas (hacia Y)?", true, false); return; }
                        if (paso == 3) { arrN2 = (int) Math.round(v); if (arrN2 < 1) { aviso("Mínimo 1"); return; }
                            if (arrN2 == 1) { hacerArray(0); return; }
                            paso = 4; preguntar("¿Distancia entre filas?", "ARRAY · ¿Distancia entre filas (Y)? (− = hacia abajo)", true, false); return; }
                        hacerArray(v);
                        return;
                    }
                    if (paso == 2) { arrN1 = (int) Math.round(v); if (arrN1 < 2) { aviso("Mínimo 2"); return; } paso = 3; tec.linea.ponerTexto("360");
                        preguntar("¿Ángulo total?", "ARRAY · ¿Ángulo que cubren? (360 = vuelta completa)", true, false); return; }
                    if (paso == 3) { arrD1 = v; hacerArray(0); }
                    return;
                }
                case MONT_XYZ: {
                    String[] ps = t.replace(" ", "").split("[,;]");
                    double dx = ps.length > 0 && !ps[0].isEmpty() ? Formula2.eval(ps[0]) : 0, dy = ps.length > 1 ? Formula2.eval(ps[1]) : 0, dz = ps.length > 2 ? Formula2.eval(ps[2]) : 0;
                    NVista3D.Inst it = mont.get(v3.piezaSel);
                    it.x += dx; it.y += dy; it.z += dz;
                    sucio = true;
                    reposo(); tec.mostrarTeclas(false);
                    v3.invalidate();
                    return;
                }
                case ARCO: {
                    if (paso == 2 && !t.contains(",") && !t.contains("<")) {     // ángulo del arco
                        double a = Formula2.eval(t);
                        double r = Math.hypot(ult[0] - p0[0], ult[1] - p0[1]);
                        double ga = Math.toDegrees(Math.atan2(ult[1] - p0[1], ult[0] - p0[0]));
                        hacerArco(r, ga, ga + a);
                        return;
                    }
                    double[] p = textoPunto(t, paso == 0 ? null : p0, paso > 0, null);
                    if (p != null) puntoRecibido(p[0], p[1]);
                    return;
                }
                case FILLET: {
                    double v = Formula2.eval(t);
                    if (v <= 0) { aviso("Debe ser mayor que 0"); return; }
                    filR = v; paso = 1; chaf1 = null;
                    v2.esperaEnt = true; v2.esperaPunto = false;
                    tec.chips();
                    tec.linea.ponerAviso("FILLET R" + NBoceto.n(v) + " ✓ · toque la primera línea de la esquina");
                    if (alex.activo) alex.decir("Toque la primera línea.");
                    return;
                }
                case CHAMF: {
                    double v = Formula2.eval(t);
                    if (v <= 0) { aviso("Debe ser mayor que 0"); return; }
                    chafD = v; paso = 1; chaf1 = null;
                    v2.esperaEnt = true; v2.esperaPunto = false;
                    tec.chips();
                    tec.linea.ponerAviso("CHAMFER " + NBoceto.n(v) + " ✓ · toque la primera línea de la esquina");
                    if (alex.activo) alex.decir("Toque la primera línea.");
                    return;
                }
                case POLY: {
                    if (paso == 0) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    if (paso == 1) {
                        int n = (int) Math.round(Formula2.eval(t));
                        if (n < 3 || n > 24) { aviso("De 3 a 24 lados"); return; }
                        polyLados = n; paso = 2;
                        preguntar("¿Radio?", "POLYGON · " + n + " lados ✓ · ¿Radio (del centro a la punta)? y ENTER", true, false);
                        return;
                    }
                    double r = Formula2.eval(t);
                    if (r <= 0) { aviso("El radio debe ser mayor que 0"); return; }
                    guardarAtras();
                    double a0 = Math.PI / 2;
                    for (int k = 0; k < polyLados; k++) {
                        double a1 = a0 + 2 * Math.PI * k / polyLados, a2 = a0 + 2 * Math.PI * (k + 1) / polyLados;
                        v2.b.ents.add(NBoceto.Ent.linea(p0[0] + r * Math.cos(a1), p0[1] + r * Math.sin(a1), p0[0] + r * Math.cos(a2), p0[1] + r * Math.sin(a2)));
                    }
                    sucio = true;
                    if (alex.activo) alex.decir("Polígono listo.");
                    reposo();
                    return;
                }
                case OFFSET: {
                    if (paso == 0) {
                        double a = Formula2.eval(t);
                        if (a <= 0) { aviso("La distancia debe ser mayor que 0"); return; }
                        offD = a; paso = 1;
                        v2.esperaEnt = true; v2.esperaPunto = false;
                        tec.chips(); tec.mostrarTeclas(false);
                        tec.linea.ponerAviso("OFFSET " + NBoceto.n(a) + " · toque el objeto con el cuadrito");
                        if (alex.activo) alex.decir("Toque el objeto.");
                        v2.invalidate();
                    }
                    return;
                }
                case COPY:
                    if (paso == 1) { double[] p = textoPunto(t, null, false, null); if (p != null) puntoRecibido(p[0], p[1]); return; }
                    if (paso == 2) { double[] q = textoPunto(t, new double[]{0, 0}, true, null); if (q != null) copiarA(q[0], q[1]); return; }
                    return;
                case MIRROR: case DIM_PUNTOS: case UCS_ORIGEN: {
                    double[] p = textoPunto(t, null, false, null);
                    if (p != null) puntoRecibido(p[0], p[1]);
                    return;
                }
                case UCS_GIRO: {
                    double a = Formula2.eval(t.replace("°", ""));
                    guardarAtras();
                    for (NBoceto.Ent e : v2.b.ents) e.girar(0, 0, a);
                    sucio = true;
                    aviso("✔ Todo el dibujo giró " + NBoceto.n(a) + "° alrededor del 0,0");
                    reposo();
                    v2.zoomExtension();
                    return;
                }
                case COTA: {
                    double v = Formula2.eval(t);
                    if (cotaEd != null && "DIM".equals(cotaEd.clave)) { editarDim(cotaEd.dim, v); return; }
                    if (cotaEd != null && "A".equals(cotaEd.clave)) { aplicarAngulo(v); return; }
                    if (cotaEd != null && "L".equals(cotaEd.clave)) {
                        if (v <= 0) { aviso("La medida debe ser positiva"); return; }
                        largoPend = v;
                        NBoceto.Ent e = cotaEd.e;
                        boolean f1 = NBoceto.enOrigen(e.x1, e.y1), f2 = NBoceto.enOrigen(e.x2, e.y2);
                        if (f1 && f2) { aviso("Las dos puntas están amarradas al 0,0"); return; }
                        aplicarLargo(f2 ? 0 : 1);   // se queda quieta la del candado; si no hay, la del inicio
                        return;
                    }
                    aplicarCota(v);
                    return;
                }
                case EXTR: {
                    double a = Formula2.eval(t);
                    if (a <= 0) { aviso("Debe ser mayor que 0"); return; }
                    pieza.alto = a; extruida = true; sucio = true;
                    if (alex.activo) alex.decir("Pieza lista. Toque la cara donde va el hueco.");
                    ir3D();
                    return;
                }
                case PROF: {
                    double a = Formula2.eval(t);
                    if (a <= 0) { aviso("Debe ser mayor que 0"); return; }
                    crearPerf(false, a);
                    return;
                }
                case PROF_ED: {
                    double a = Formula2.eval(t);
                    if (a <= 0 || perfEditando < 0) return;
                    NPieza.Perf f = pieza.perfs.get(perfEditando);
                    f.prof = a; f.pasante = false;
                    perfEditando = -1; sucio = true;
                    reposo(); tec.mostrarTeclas(false); refrescar();
                    return;
                }
                default:
                    aviso("Escoja primero un comando (Dibujar ▾) o dígale a Alex");
            }
        } catch (Exception ex) {
            aviso("No entendí «" + t + "»");
            if (alex.activo) alex.decir("No entendí. Repita, por favor.");
        }
    }

    /** x,y absoluto · largo<ángulo desde ref · largo solo (sigue la dirección anterior). */
    private double[] textoPunto(String t, double[] ref, boolean xyRelativo, double[] dir) throws Exception {
        t = t.replace(" ", "");
        if (t.contains("<")) {
            if (ref == null) { aviso("Primero un punto; luego largo<ángulo"); return null; }
            String[] a = t.split("<");
            double L = Formula2.eval(a[0]), A = Math.toRadians(Formula2.eval(a[1].replace("°", "")));
            return new double[]{ref[0] + L * Math.cos(A), ref[1] + L * Math.sin(A)};
        }
        if (t.contains(",")) {
            String[] a = t.split(",");
            double x = Formula2.eval(a[0]), y = Formula2.eval(a[1]);
            return xyRelativo && ref != null ? new double[]{ref[0] + x, ref[1] + y} : new double[]{x, y};
        }
        if (ref != null) {
            double L = Formula2.eval(t), dx = 1, dy = 0;
            if (dir != null) { double m = Math.hypot(dir[0], dir[1]); if (m > 1e-9) { dx = dir[0] / m; dy = dir[1] / m; } }
            return new double[]{ref[0] + L * dx, ref[1] + L * dy};
        }
        aviso("Escriba x,y (ej. 0,0) o toque el punto");
        return null;
    }

    private void crearRect(double w, double hh) {
        if (Math.abs(w) < 1e-9 || Math.abs(hh) < 1e-9) { aviso("El ancho y el alto no pueden ser 0"); return; }
        guardarAtras();
        nuevaEnCara(NBoceto.Ent.rect(p0[0], p0[1], w, hh));
        sucio = true;
        if (alex.activo) alex.decir("Rectángulo listo.");
        reposo();
        v2.zoomExtension();
    }

    private void moverA(double dx, double dy) {
        guardarAtras();
        selE.mover(dx, dy);
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Movido.");
        volverCuadrito(MOVE);
    }

    private void aplicarCota(double v) {
        NVista2D.Cota c = cotaEd;
        NBoceto.Ent e = c.e;
        if (v < 0 && !c.clave.startsWith("P")) { aviso("La medida debe ser positiva"); return; }
        guardarAtras();
        switch (c.clave) {
            case "L": {
                double L = e.largo();
                if (L > 1e-9) { e.x2 = e.x1 + (e.x2 - e.x1) / L * v; e.y2 = e.y1 + (e.y2 - e.y1) / L * v; }
                break;
            }
            case "W": case "H": {
                int fijo = -1;
                double[][] q0 = e.esquinas();
                for (int k = 0; k < 4; k++) if (NBoceto.enOrigen(q0[k][0], q0[k][1])) fijo = k;
                if (c.clave.equals("W")) { e.w = Math.signum(e.w == 0 ? 1 : e.w) * v; e.lkW = true; }
                else { e.h = Math.signum(e.h == 0 ? 1 : e.h) * v; e.lkH = true; }
                if (fijo > 0) { double[] q = e.esquinas()[fijo]; e.mover(-q[0], -q[1]); }   // la esquina del 0,0 no se mueve
                break;
            }
            case "D": e.d = v; e.lkD = true; break;
            case "R": cambiarRadio(e, v); break;
            case "PX": {
                double[] ce = e.centro();
                double nx = c.borde + (ce[0] >= c.borde ? v : -v);
                e.mover(nx - ce[0], 0);
                e.amX = true; e.bx = c.borde;
                break;
            }
            case "PY": {
                double[] ce = e.centro();
                double ny = c.borde + (ce[1] >= c.borde ? v : -v);
                e.mover(0, ny - ce[1]);
                e.amY = true; e.by = c.borde;
                break;
            }
        }
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Medida cambiada.");
        reposo();
    }

    /** v8.9 · Largo nuevo de una línea: se escoge la punta que se mueve (la otra queda quieta). */
    private void pedirPunta(double v) {
        if (v <= 0) { aviso("La medida debe ser positiva"); return; }
        NBoceto.Ent e = cotaEd.e;
        largoPend = v;
        cmd = COTA_PUNTA;
        candidatos = new ArrayList<>();
        candidatos.add(new double[]{e.x1, e.y1, 0});
        candidatos.add(new double[]{e.x2, e.y2, 0});
        eligiendo = true;
        v2.etiquetas.clear();
        v2.etiquetas.addAll(candidatos);
        v2.sel = e;
        tec.chips("PUNTA 1", "PUNTA 2");
        tec.linea.ponerAviso("Largo " + NBoceto.n(v) + " ✓ · ¿Qué punta se mueve? toque 1 o 2 (la otra queda quieta)");
        if (alex.activo) alex.decir("¿Qué punta se mueve? Uno o dos.");
        v2.invalidate();
    }

    private void aplicarLargo(int punta) {
        NBoceto.Ent e = cotaEd.e;
        double L = e.largo();
        if (L < 1e-9) { reposo(); return; }
        guardarAtras();
        double ux = (e.x2 - e.x1) / L, uy = (e.y2 - e.y1) / L;
        double ox, oy, nx, ny;
        if (punta == 1) {   // se mueve la punta 2
            ox = e.x2; oy = e.y2; nx = e.x1 + ux * largoPend; ny = e.y1 + uy * largoPend;
            e.x2 = nx; e.y2 = ny;
        } else {            // se mueve la punta 1
            ox = e.x1; oy = e.y1; nx = e.x2 - ux * largoPend; ny = e.y2 - uy * largoPend;
            e.x1 = nx; e.y1 = ny;
        }
        e.lkL = true;                      // v9.1: queda amarrado 🔒
        // las líneas que estaban pegadas a esa punta la siguen (no se despegan)
        for (NBoceto.Ent o : v2.b.ents) {
            if (o == e || o.tipo != NBoceto.LIN) continue;
            if (Math.hypot(o.x1 - ox, o.y1 - oy) < 1e-6) { o.x1 = nx; o.y1 = ny; }
            if (Math.hypot(o.x2 - ox, o.y2 - oy) < 1e-6) { o.x2 = nx; o.y2 = ny; }
        }
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Medida cambiada.");
        reposo();
    }

    // ==================================================================
    //  v9.1 · ARRAY (patrón) y CHAMFER (chaflán)
    // ==================================================================

    private void hacerArray(double dFilas) {
        if (selE == null) { reposo(); return; }
        guardarAtras();
        int n = 0;
        if (arrTipo == 0) {
            for (int f = 0; f < arrN2; f++)
                for (int c = 0; c < arrN1; c++) {
                    if (f == 0 && c == 0) continue;
                    NBoceto.Ent e = selE.copia();
                    e.amX = false; e.amY = false;
                    e.mover(c * arrD1, f * dFilas);
                    v2.b.ents.add(e); n++;
                }
        } else {
            boolean completo = Math.abs(Math.abs(arrD1) - 360) < 1e-6;
            double paso = completo ? arrD1 / arrN1 : arrD1 / (arrN1 - 1);
            for (int k = 1; k < arrN1; k++) {
                NBoceto.Ent e = selE.copia();
                e.amX = false; e.amY = false;
                e.girar(p0[0], p0[1], paso * k);
                v2.b.ents.add(e); n++;
            }
        }
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Patrón listo.");
        aviso("✔ Patrón: " + n + " copias nuevas");
        reposo();
        v2.zoomExtension();
    }

    private void hacerArco(double r, double ga, double gb) {
        if (r <= 1e-6) { aviso("Radio 0"); return; }
        guardarAtras();
        nuevaEnCara(NBoceto.Ent.arco(p0[0], p0[1], r, ga, gb));
        sucio = true;
        if (alex.activo) alex.decir("Arco listo.");
        reposo();
    }

    /**
     * v9.2 · Redondeo (FILLET) entre dos líneas que se tocan en una esquina: recorta las dos y pone el arco tangente.
     * Si «arco» no es null, se reusa (para cambiar el radio de un redondeo ya hecho). Devuelve el aviso de error o null.
     */
    private String redondear(NBoceto.Ent a, NBoceto.Ent b, double R, NBoceto.Ent arco) {
        double[][] pa = {{a.x1, a.y1}, {a.x2, a.y2}}, pb = {{b.x1, b.y1}, {b.x2, b.y2}};
        int ia = -1, ib = -1;
        double[] v = null;
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++)
            if (Math.hypot(pa[i][0] - pb[j][0], pa[i][1] - pb[j][1]) < 1e-6) { v = pa[i]; ia = i; ib = j; }
        if (v == null) return "Las dos líneas deben tocarse en la esquina";
        double[] fa = pa[1 - ia], fb = pb[1 - ib];
        double la = Math.hypot(fa[0] - v[0], fa[1] - v[1]), lb = Math.hypot(fb[0] - v[0], fb[1] - v[1]);
        double[] ua = {(fa[0] - v[0]) / la, (fa[1] - v[1]) / la}, ub = {(fb[0] - v[0]) / lb, (fb[1] - v[1]) / lb};
        double cos = Math.max(-1, Math.min(1, ua[0] * ub[0] + ua[1] * ub[1]));
        double th = Math.acos(cos);
        if (th < 1e-3 || th > Math.PI - 1e-3) return "Las líneas están en línea recta: no hay esquina";
        double t = R / Math.tan(th / 2);
        if (t >= la - 1e-6 || t >= lb - 1e-6) return "El radio es muy grande para esas líneas";
        double[] bis = {ua[0] + ub[0], ua[1] + ub[1]};
        double lbis = Math.hypot(bis[0], bis[1]);
        double dc = R / Math.sin(th / 2);
        double[] C = {v[0] + bis[0] / lbis * dc, v[1] + bis[1] / lbis * dc};
        double[] ta = {v[0] + ua[0] * t, v[1] + ua[1] * t}, tb = {v[0] + ub[0] * t, v[1] + ub[1] * t};
        double g1 = Math.toDegrees(Math.atan2(ta[1] - C[1], ta[0] - C[0])), g2 = Math.toDegrees(Math.atan2(tb[1] - C[1], tb[0] - C[0]));
        double sw = g2 - g1;
        while (sw <= -180) sw += 360;
        while (sw > 180) sw -= 360;
        if (ia == 0) { a.x1 = ta[0]; a.y1 = ta[1]; } else { a.x2 = ta[0]; a.y2 = ta[1]; }
        if (ib == 0) { b.x1 = tb[0]; b.y1 = tb[1]; } else { b.x2 = tb[0]; b.y2 = tb[1]; }
        a.lkL = false; b.lkL = false;
        NBoceto.Ent r = arco != null ? arco : new NBoceto.Ent();
        r.tipo = NBoceto.ARC; r.cx = C[0]; r.cy = C[1]; r.d = 2 * R;
        if (sw >= 0) { r.ga = g1; r.gb = g2; } else { r.ga = g2; r.gb = g1; }
        r.fil = true; r.fx = v[0]; r.fy = v[1];
        if (arco == null) v2.b.ents.add(r);
        return null;
    }

    /** v9.2 · Cambiar el radio de un arco: si es redondeo, vuelve a la esquina y redondea de nuevo (las líneas lo siguen). */
    private void cambiarRadio(NBoceto.Ent arco, double R) {
        if (!arco.fil) { arco.d = 2 * R; arco.lkD = true; return; }
        double[] p1 = arco.pArco(arco.ga), p2 = arco.pArco(arco.gb);
        NBoceto.Ent a = null, b = null;
        for (NBoceto.Ent e : v2.b.ents) {
            if (e.tipo != NBoceto.LIN) continue;
            if (Math.hypot(e.x1 - p1[0], e.y1 - p1[1]) < 1e-4 || Math.hypot(e.x2 - p1[0], e.y2 - p1[1]) < 1e-4) { if (a == null) { a = e; continue; } }
            if (Math.hypot(e.x1 - p2[0], e.y1 - p2[1]) < 1e-4 || Math.hypot(e.x2 - p2[0], e.y2 - p2[1]) < 1e-4) { if (b == null) b = e; }
        }
        if (a == null || b == null) { arco.d = 2 * R; arco.lkD = true; return; }
        // las dos líneas vuelven a la esquina
        for (NBoceto.Ent e : new NBoceto.Ent[]{a, b}) {
            if (Math.hypot(e.x1 - p1[0], e.y1 - p1[1]) < 1e-4 || Math.hypot(e.x1 - p2[0], e.y1 - p2[1]) < 1e-4) { e.x1 = arco.fx; e.y1 = arco.fy; }
            else { e.x2 = arco.fx; e.y2 = arco.fy; }
        }
        String err = redondear(a, b, R, arco);
        if (err != null) aviso(err);
        arco.lkD = true;
    }

    private void chaflan(NBoceto.Ent a, NBoceto.Ent b) {
        double[] v = null;
        double[][] pa = {{a.x1, a.y1}, {a.x2, a.y2}}, pb = {{b.x1, b.y1}, {b.x2, b.y2}};
        int ia = -1, ib = -1;
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++)
            if (Math.hypot(pa[i][0] - pb[j][0], pa[i][1] - pb[j][1]) < 1e-6) { v = pa[i]; ia = i; ib = j; }
        if (v == null) { aviso("Las dos líneas deben tocarse en la esquina"); chaf1 = null; return; }
        if (a.largo() <= chafD + 1e-6 || b.largo() <= chafD + 1e-6) { aviso("El chaflán es más largo que una de las líneas"); chaf1 = null; return; }
        guardarAtras();
        double[] fa = pa[1 - ia], fb = pb[1 - ib];
        double la = a.largo(), lb = b.largo();
        double[] qa = {v[0] + (fa[0] - v[0]) / la * chafD, v[1] + (fa[1] - v[1]) / la * chafD};
        double[] qb = {v[0] + (fb[0] - v[0]) / lb * chafD, v[1] + (fb[1] - v[1]) / lb * chafD};
        if (ia == 0) { a.x1 = qa[0]; a.y1 = qa[1]; } else { a.x2 = qa[0]; a.y2 = qa[1]; }
        if (ib == 0) { b.x1 = qb[0]; b.y1 = qb[1]; } else { b.x2 = qb[0]; b.y2 = qb[1]; }
        a.lkL = false; b.lkL = false;
        v2.b.ents.add(NBoceto.Ent.linea(qa[0], qa[1], qb[0], qb[1]));
        sucio = true;
        chaf1 = null; v2.sel = null;
        if (alex.activo) alex.decir("Chaflán listo.");
        reposo();
    }

    // ==================================================================
    //  v9.0 · amarres paramétricos
    // ==================================================================

    /** La figura tiene cotas que la amarran: no se mueve con MOVE/ROTATE, se mueve cambiando la cota. */
    private void avisoAmarrado(NBoceto.Ent e) {
        final int c = cmd;
        v2.sel = e; v2.invalidate();
        if (alex.activo) alex.decir("Está amarrado. Toque la cota y cambie la medida.");
        new AlertDialog.Builder(this).setTitle("Está amarrado")
                .setMessage("Esta figura quedó amarrada con sus cotas. En el boceto todo es paramétrico: "
                        + "para moverla, toque la cota y escriba la medida nueva.\n\nSi de verdad quiere moverla libre, primero suelte los amarres.")
                .setPositiveButton("Entendido", (d, w) -> { v2.sel = null; reposo(); })
                .setNeutralButton("Soltar amarres", (d, w) -> {
                    guardarAtras();
                    v2.b.soltar(e);
                    sucio = true;
                    aviso("Amarres sueltos: ya se puede mover");
                    cmd = c; entidadTocada(e);
                })
                .setOnCancelListener(d -> { v2.sel = null; reposo(); })
                .show();
    }

    // ==================================================================
    //  v9.0 · COPY y MIRROR
    // ==================================================================

    private void copiarA(double dx, double dy) {
        if (selE == null) { reposo(); return; }
        guardarAtras();
        NBoceto.Ent c = selE.copia();
        c.amX = false; c.amY = false;
        c.mover(dx, dy);
        nuevaEnCara(c);
        sucio = true;
        if (alex.activo) alex.decir("Copiado.");
        tec.linea.limpiar();
        v2.sel = null;
        volverCuadrito(COPY);
    }

    private static double[] reflejar(double x, double y, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], L2 = dx * dx + dy * dy;
        double t = ((x - a[0]) * dx + (y - a[1]) * dy) / L2;
        double px = a[0] + t * dx, py = a[1] + t * dy;
        return new double[]{2 * px - x, 2 * py - y};
    }

    private void espejo(double[] a, double[] b) {
        if (selE == null || Math.hypot(b[0] - a[0], b[1] - a[1]) < 1e-9) { aviso("Los dos puntos del espejo deben ser distintos"); return; }
        guardarAtras();
        NBoceto.Ent c = reflejado(selE, a, b);
        v2.b.ents.add(c);
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Espejo listo.");
        volverCuadrito(MIRROR);
    }

    /** v9.7 · La copia reflejada (sirve para el espejo y para su vista previa). */
    private NBoceto.Ent reflejado(NBoceto.Ent e, double[] a, double[] b) {
        NBoceto.Ent c = e.copia();
        c.amX = false; c.amY = false;
        if (e.tipo == NBoceto.LIN) {
            double[] p = reflejar(e.x1, e.y1, a, b), q = reflejar(e.x2, e.y2, a, b);
            c.x1 = p[0]; c.y1 = p[1]; c.x2 = q[0]; c.y2 = q[1];
        } else if (e.tipo == NBoceto.CIR) {
            double[] p = reflejar(e.cx, e.cy, a, b);
            c.cx = p[0]; c.cy = p[1];
        } else if (e.tipo == NBoceto.ARC) {
            double[] p = reflejar(e.cx, e.cy, a, b);
            double phi = Math.toDegrees(Math.atan2(b[1] - a[1], b[0] - a[0]));
            c.cx = p[0]; c.cy = p[1];
            c.ga = 2 * phi - e.gb; c.gb = 2 * phi - e.ga;
            c.fil = false;
        } else {
            double[] p = reflejar(e.x, e.y, a, b);
            double phi = Math.toDegrees(Math.atan2(b[1] - a[1], b[0] - a[0]));
            c.x = p[0]; c.y = p[1]; c.ang = 2 * phi - e.ang; c.h = -e.h;
        }
        return c;
    }

    /** v9.7 · Como AutoCAD: terminado COPY / MOVE / ROTATE / MIRROR, vuelve el cuadrito para escoger otro objeto. ESC termina. */
    private void volverCuadrito(int c) {
        cmd = c; paso = 0; selE = null; p0 = null;
        v2.sel = null; v2.base = null; v2.cajTitulo = null;
        v2.esperaEnt = true; v2.esperaPunto = false;
        v2.agarrar = c == MOVE || c == COPY;
        v2.rastreo.clear();
        tec.chips();
        tec.linea.limpiar();
        tec.mostrarTeclas(false);
        tec.linea.ponerAviso(nomCmd(c) + " · otro objeto: toque con el cuadrito (ESC termina)");
        v2.invalidate();
    }

    /** v9.7 · ROTATE: gira lo escogido alrededor del punto base y vuelve el cuadrito. */
    private void girarSel(double a) {
        if (selE == null || p0 == null) { reposo(); return; }
        guardarAtras();
        selE.girar(p0[0], p0[1], a);
        sucio = true;
        if (alex.activo) alex.decir("Girado.");
        volverCuadrito(ROT);
    }

    /** v9.7 · Ángulo nuevo de una línea (como AutoCAD: desde la punta donde empezó; 0° derecha, 90° arriba).
     *  Se queda quieta la punta 1 (o la que esté en el 0,0); las líneas pegadas a la otra punta la siguen. */
    private void aplicarAngulo(double grados) {
        NBoceto.Ent e = cotaEd == null ? null : cotaEd.e;
        if (e == null || e.tipo != NBoceto.LIN) { reposo(); return; }
        double L = e.largo();
        if (L < 1e-9) { reposo(); return; }
        guardarAtras();
        double r = Math.toRadians(grados);
        boolean fija2 = NBoceto.enOrigen(e.x2, e.y2) && !NBoceto.enOrigen(e.x1, e.y1);
        double ox, oy, nx, ny;
        if (!fija2) { ox = e.x2; oy = e.y2; nx = e.x1 + L * Math.cos(r); ny = e.y1 + L * Math.sin(r); e.x2 = nx; e.y2 = ny; }
        else { ox = e.x1; oy = e.y1; nx = e.x2 - L * Math.cos(r); ny = e.y2 - L * Math.sin(r); e.x1 = nx; e.y1 = ny; }
        e.rH = false; e.rV = false;      // el ángulo escrito manda sobre la restricción horizontal / vertical
        for (NBoceto.Ent o : v2.b.ents) {
            if (o == e || o.tipo != NBoceto.LIN) continue;
            if (Math.hypot(o.x1 - ox, o.y1 - oy) < 1e-6) { o.x1 = nx; o.y1 = ny; }
            if (Math.hypot(o.x2 - ox, o.y2 - oy) < 1e-6) { o.x2 = nx; o.y2 = ny; }
        }
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Ángulo cambiado.");
        reposo();
    }

    // ==================================================================
    //  v9.0 · cotas de AutoCAD
    // ==================================================================

    private void empezarDim(int tipo, int enc) {
        if (modo == TRES_D) return;
        dimTipo = tipo; encadenar = enc;
        cmd = DIM_PUNTOS;
        v2.sel = null;
        if (enc == 0) {
            paso = 0; ref1 = null;
            String n = tipo == NBoceto.D_ALI ? "DIMALIGNED" : tipo == NBoceto.D_ORX ? "DIMORDINATE" : "DIMLINEAR";
            preguntar("¿Primer punto?", n + " · ¿Primer punto? (punta, mitad, centro o 0,0)", false, true, CHIPS_PUNTO);
        } else {
            paso = 1;
            ref1 = enc == 1 ? new NBoceto.Ref(ultimaDim.a, ultimaDim.ka) : new NBoceto.Ref(ultimaDim.b, ultimaDim.kb);
            preguntar("¿Siguiente punto?", (enc == 1 ? "DIMBASELINE" : "DIMCONTINUE") + " · ¿Siguiente punto? (ESC termina)", false, true, CHIPS_PUNTO);
        }
    }

    private void dimPunto(double x, double y) {
        NBoceto.Ref r = v2.b.refEn(x, y, v2.tolMundo());
        if (r == null) { aviso("Toque una punta, una mitad, un centro o el 0,0 (use los imanes)"); return; }
        if (dimTipo == NBoceto.D_ORX) {
            if (r.e == null) { aviso("El 0,0 ya es el 0,0 😉"); return; }
            guardarAtras();
            v2.b.dims.add(new NBoceto.Dim(NBoceto.D_ORX, r.e, r.k, null, -1));
            v2.b.dims.add(new NBoceto.Dim(NBoceto.D_ORY, r.e, r.k, null, -1));
            sucio = true;
            if (alex.activo) alex.decir("Coordenada lista.");
            reposo();
            return;
        }
        if (paso == 0) {
            ref1 = r; paso = 1;
            v2.base = NBoceto.punto(r.e, r.k);
            preguntar("¿Segundo punto?", "Cota · ¿Segundo punto?", false, true, CHIPS_PUNTO);
            return;
        }
        if (r.e == ref1.e && r.k == ref1.k) { aviso("Escoja otro punto"); return; }
        double[] a = NBoceto.punto(ref1.e, ref1.k), b = NBoceto.punto(r.e, r.k);
        double dx = Math.abs(b[0] - a[0]), dy = Math.abs(b[1] - a[1]);
        final NBoceto.Ref r1 = ref1;
        if (dimTipo == NBoceto.D_ALI || encadenar > 0 || dx < 1e-6 || dy < 1e-6) {
            int t = dimTipo == NBoceto.D_ALI ? NBoceto.D_ALI : encadenar > 0 ? dimTipo : dx >= dy ? NBoceto.D_HOR : NBoceto.D_VER;
            crearDim(t, r1, r);
            return;
        }
        lista("¿Qué mide la cota?", new String[]{"↔  Horizontal · " + NBoceto.n(dx), "↕  Vertical · " + NBoceto.n(dy)},
                i -> crearDim(i == 0 ? NBoceto.D_HOR : NBoceto.D_VER, r1, r));
    }

    /** v9.1 · Como Inventor: no se acepta doble acotado. Si es la medida propia, se amarra el número que ya tiene. */
    private boolean noDoble(NBoceto.Dim d) {
        String m = NBoceto.medidaPropia(d);
        if (m != null) {
            NBoceto.Ent e = d.a;
            guardarAtras();
            if (m.equals("L")) e.lkL = true; else if (m.equals("W")) e.lkW = true; else if (m.equals("H")) e.lkH = true; else e.lkD = true;
            sucio = true;
            v2.sel = e;
            aviso("Ya está acotada · toque su número para cambiar la medida");
            if (alex.activo) alex.decir("Ya está acotada. Toque su número para cambiarla.");
            v2.invalidate();
            return true;
        }
        if (v2.b.repetida(d)) {
            aviso("Esa cota ya existe (sobreacotado) · toque su número para cambiarla");
            if (alex.activo) alex.decir("Esa cota ya existe.");
            return true;
        }
        return false;
    }

    private void crearDim(int t, NBoceto.Ref r1, NBoceto.Ref r2) {
        NBoceto.Dim d = new NBoceto.Dim(t, r1.e, r1.k, r2.e, r2.k);
        if (noDoble(d)) { if (encadenar == 0) reposo(); return; }
        guardarAtras();
        v2.b.dims.add(d);
        ultimaDim = d;
        sucio = true;
        v2.base = null;
        if (alex.activo) alex.decir("Cota lista.");
        if (encadenar > 0) {
            if (encadenar == 2) ref1 = r2;
            dimTipo = t;
            tec.linea.limpiar();
            preguntar(null, (encadenar == 1 ? "DIMBASELINE" : "DIMCONTINUE") + " · ✓ " + NBoceto.n(NBoceto.valor(d)) + " · ¿Siguiente punto? (ESC termina)", false, true, CHIPS_PUNTO);
            v2.invalidate();
            return;
        }
        reposo();
    }

    private void empezarDimEnt(int tipo) {
        if (modo == TRES_D) return;
        dimTipo = tipo; ang1 = null; paso = 0;
        cmd = DIM_ENT;
        v2.sel = null;
        v2.esperaEnt = true; v2.esperaPunto = false;
        tec.chips();
        String t = tipo == NBoceto.D_ANG ? "DIMANGULAR · toque la primera línea"
                : tipo == NBoceto.D_RAD ? "DIMRADIUS · toque el círculo"
                : tipo == NBoceto.D_DIA ? "DIMDIAMETER · toque el círculo"
                : tipo == -2 ? "DIMARC · toque el arco"
                : "QDIM · toque cada figura (línea, rectángulo o círculo) · ESC termina";
        tec.linea.ponerAviso(t);
        if (alex.activo) alex.decir(tipo == NBoceto.D_ANG ? "Toque la primera línea." : "Toque la figura.");
        v2.invalidate();
    }

    private void dimEnt(NBoceto.Ent e) {
        if (e == null) return;
        if (dimTipo == NBoceto.D_ANG) {
            if (e.tipo != NBoceto.LIN) { aviso("El ángulo se mide entre dos líneas"); return; }
            if (ang1 == null) {
                ang1 = e; v2.sel = e;
                tec.linea.ponerAviso("DIMANGULAR · toque la segunda línea");
                if (alex.activo) alex.decir("Toque la segunda línea.");
                v2.invalidate();
                return;
            }
            if (e == ang1) return;
            if (NBoceto.vertice(ang1, e) == null) { aviso("Las dos líneas son paralelas: no hay ángulo"); return; }
            NBoceto.Dim da = new NBoceto.Dim(NBoceto.D_ANG, ang1, 0, e, 0);
            if (v2.b.repetida(da)) { aviso("Ese ángulo ya está acotado (sobreacotado)"); reposo(); return; }
            guardarAtras();
            v2.b.dims.add(da);
            sucio = true; v2.sel = null;
            if (alex.activo) alex.decir("Ángulo listo.");
            reposo();
            return;
        }
        if (dimTipo == -2) {
            if (e.tipo != NBoceto.ARC) { aviso("Toque un arco"); return; }
            double la = Math.PI * e.d * e.barrido() / 360.0;
            info("◜ Largo del arco: " + NBoceto.n(la) + " mm\nRadio " + NBoceto.n(e.d / 2) + " · ángulo " + NBoceto.n(e.barrido()) + "°\n\nPara cambiarlo, toque su R y escriba el radio.");
            reposo();
            return;
        }
        if (dimTipo == NBoceto.D_RAD || dimTipo == NBoceto.D_DIA) {
            if (e.tipo != NBoceto.CIR && e.tipo != NBoceto.ARC) { aviso("Toque un círculo o un arco"); return; }
            noDoble(new NBoceto.Dim(dimTipo, e, 0, null, -1));     // el Ø ya es su cota: queda amarrado
            reposo();
            return;
        }
        // QDIM rápida: las medidas propias ya son cotas → quedan amarradas 🔒 (sin repetir números)
        guardarAtras();
        if (e.tipo == NBoceto.LIN) e.lkL = true;
        else if (e.tipo == NBoceto.REC) { e.lkW = true; e.lkH = true; }
        else e.lkD = true;
        sucio = true;
        v2.invalidate();
        if (alex.activo) alex.decir("Amarrado.");
    }

    /** Cambiar el número de una cota de AutoCAD. */
    private NBoceto.Dim dimEd;
    private double dimValor;

    private void editarDim(NBoceto.Dim d, double v) {
        dimEd = d; dimValor = v;
        switch (d.tipo) {
            case NBoceto.D_RAD: case NBoceto.D_DIA:
                if (v <= 0) { aviso("La medida debe ser positiva"); return; }
                guardarAtras();
                d.a.d = d.tipo == NBoceto.D_RAD ? 2 * v : v;
                terminarEd();
                return;
            case NBoceto.D_ORX: case NBoceto.D_ORY: {
                guardarAtras();
                double[] p = NBoceto.punto(d.a, d.ka);
                if (d.tipo == NBoceto.D_ORX) v2.b.moverPunto(d.a, d.ka, v, p[1]); else v2.b.moverPunto(d.a, d.ka, p[0], v);
                terminarEd();
                return;
            }
            case NBoceto.D_ANG: {
                if (v <= 0 || v >= 180) { aviso("El ángulo va entre 0 y 180°"); return; }
                double[] vv = NBoceto.vertice(d.a, d.b);
                if (vv == null) { reposo(); return; }
                double[] u = NBoceto.dirDesde(d.a, vv), w = NBoceto.dirDesde(d.b, vv);
                candidatos = new ArrayList<>();
                candidatos.add(new double[]{vv[0] + u[0], vv[1] + u[1], 0});
                candidatos.add(new double[]{vv[0] + w[0], vv[1] + w[1], 0});
                // v9.1: gira la segunda línea; si ella tiene candado en el 0,0, gira la primera
                boolean f2 = NBoceto.enOrigen(d.b.x1, d.b.y1) && !NBoceto.enOrigen(vv[0], vv[1]) || NBoceto.enOrigen(d.b.x2, d.b.y2) && !NBoceto.enOrigen(vv[0], vv[1]);
                aplicarAng(f2 ? 0 : 1);
                return;
            }
            default: {
                if (v <= 0) { aviso("La medida debe ser positiva"); return; }
                candidatos = new ArrayList<>();
                double[] a = NBoceto.punto(d.a, d.ka), b = NBoceto.punto(d.b, d.kb);
                candidatos.add(new double[]{a[0], a[1], 0});
                candidatos.add(new double[]{b[0], b[1], 0});
                // v9.1: se queda quieto el punto con candado (0,0); si no hay, el primero
                boolean fa = d.a == null || NBoceto.enOrigen(a[0], a[1]), fb = d.b == null || NBoceto.enOrigen(b[0], b[1]);
                if (fa && fb) { aviso("Los dos puntos están amarrados"); return; }
                aplicarDim(fb ? 0 : 1);
            }
        }
    }

    private void pedir12(String aviso, String voz) {
        eligiendo = true;
        v2.etiquetas.clear();
        v2.etiquetas.addAll(candidatos);
        tec.chips("PUNTA 1", "PUNTA 2");
        tec.linea.ponerAviso(aviso);
        if (alex.activo) alex.decir(voz);
        v2.invalidate();
    }

    private void aplicarDim(int i) {
        NBoceto.Dim d = dimEd;
        double v = dimValor;
        NBoceto.Ent em = i == 0 ? d.a : d.b, ef = i == 0 ? d.b : d.a;
        int km = i == 0 ? d.ka : d.kb, kf = i == 0 ? d.kb : d.ka;
        double[] F = NBoceto.punto(ef, kf), M = NBoceto.punto(em, km);
        double nx = M[0], ny = M[1];
        if (d.tipo == NBoceto.D_HOR) nx = F[0] + (M[0] >= F[0] ? v : -v);
        else if (d.tipo == NBoceto.D_VER) ny = F[1] + (M[1] >= F[1] ? v : -v);
        else {
            double L = Math.hypot(M[0] - F[0], M[1] - F[1]);
            if (L < 1e-9) { reposo(); return; }
            nx = F[0] + (M[0] - F[0]) / L * v; ny = F[1] + (M[1] - F[1]) / L * v;
        }
        guardarAtras();
        if (d.a == d.b && d.a.tipo == NBoceto.REC) {
            // medida propia del rectángulo: cambia el ancho o el alto, el punto escogido se queda quieto
            NBoceto.Ent r = d.a;
            int lo = Math.min(d.ka, d.kb), hi = Math.max(d.ka, d.kb);
            boolean ancho = (lo == 0 && hi == 1) || (lo == 2 && hi == 3);
            if (r.w != 0 && ancho) r.w = Math.signum(r.w) * v; else if (r.h != 0) r.h = Math.signum(r.h) * v;
            double[] F2 = NBoceto.punto(r, kf);
            r.mover(F[0] - F2[0], F[1] - F2[1]);
        } else v2.b.moverPunto(em, km, nx, ny);
        terminarEd();
    }

    private void aplicarAng(int i) {
        NBoceto.Dim d = dimEd;
        NBoceto.Ent L = i == 0 ? d.a : d.b, O = i == 0 ? d.b : d.a;
        if ((L.rH || L.rV) && !(O.rH || O.rV)) { NBoceto.Ent t = L; L = O; O = t; }          // v9.6: la que tiene ═/‖ no gira
        else if (L.rH || L.rV) { aviso("Las dos líneas tienen restricción ═/‖: quite una para cambiar el ángulo"); return; }
        double[] vv = NBoceto.vertice(d.a, d.b);
        if (vv == null) { reposo(); return; }
        double[] uo = NBoceto.dirDesde(O, vv), ul = NBoceto.dirDesde(L, vv);
        double to = Math.toDegrees(Math.atan2(uo[1], uo[0])), tl = Math.toDegrees(Math.atan2(ul[1], ul[0]));
        double del = tl - to;
        while (del > 180) del -= 360;
        while (del <= -180) del += 360;
        double sg = del >= 0 ? 1 : -1;
        double giro = (to + sg * dimValor) - tl;
        guardarAtras();
        double[] p1 = {L.x1, L.y1}, p2 = {L.x2, L.y2};
        L.girar(vv[0], vv[1], giro);
        if (Math.hypot(p1[0] - vv[0], p1[1] - vv[1]) > 1e-6) v2.b.arrastrar(L, p1, L.x1, L.y1);
        if (Math.hypot(p2[0] - vv[0], p2[1] - vv[1]) > 1e-6) v2.b.arrastrar(L, p2, L.x2, L.y2);
        terminarEd();
    }

    private void terminarEd() {
        sucio = true;
        v2.sel = null;
        if (alex.activo) alex.decir("Medida cambiada.");
        reposo();
    }

    // ==================================================================
    //  v9.0 · REGION, UNION, SUBTRACT, INTERSECT y el doctor
    // ==================================================================

    private void regionToque(double x, double y) {
        NBoceto.Lazo l = v2.b.lazoEn(x, y);
        if (l == null) {
            aviso("Ahí no hay una figura cerrada");
            if (cmd == REGION) doctor(false);
            return;
        }
        v2.resaltar = l.p;
        v2.invalidate();
        if (cmd == REGION) {
            double per = 0;
            for (int i = 0; i < l.p.length; i++) per += Math.hypot(l.p[(i + 1) % l.p.length][0] - l.p[i][0], l.p[(i + 1) % l.p.length][1] - l.p[i][1]);
            double[] c = NBoceto.centroide(l.p);
            info("▣ Figura cerrada ✓\n\nÁrea: " + NBoceto.n(Math.abs(NBoceto.area(l.p))) + " mm²\nPerímetro: " + NBoceto.n(per)
                    + " mm\nCentro de gravedad: " + NBoceto.n(c[0]) + " , " + NBoceto.n(c[1]) + "\nPiezas que la forman: " + l.ents.size());
            return;
        }
        if (paso == 0) {
            lazo1 = l; paso = 1;
            tec.linea.ponerAviso(nomBool() + " · toque ADENTRO de la segunda figura" + (boolOp == Booleana.RESTA ? " (la que se quita)" : ""));
            if (alex.activo) alex.decir("Ahora la segunda figura.");
            return;
        }
        for (NBoceto.Ent e : l.ents) if (lazo1.ents.contains(e)) { aviso("Toque otra figura (no la misma)"); return; }
        if (boolOp == Booleana.RESTA && Booleana.adentro(lazo1.p, l.p)) {
            info("La segunda figura está completa adentro de la primera: ya queda como hueco (al FINALIZAR sale como perforación). No hay que hacer nada más.");
            reposo();
            return;
        }
        List<double[][]> res = Booleana.operar(lazo1.p, l.p, boolOp);
        if (res.isEmpty()) { aviso(boolOp == Booleana.CRUCE ? "Las dos figuras no se tocan: no queda nada en común" : "No queda nada"); reposo(); v2.resaltar = null; return; }
        guardarAtras();
        for (NBoceto.Ent e : lazo1.ents) { v2.b.quitarDimsDe(e); v2.b.ents.remove(e); }
        for (NBoceto.Ent e : l.ents) { v2.b.quitarDimsDe(e); v2.b.ents.remove(e); }
        for (double[][] p : res)
            for (int i = 0; i < p.length; i++)
                v2.b.ents.add(NBoceto.Ent.linea(p[i][0], p[i][1], p[(i + 1) % p.length][0], p[(i + 1) % p.length][1]));
        sucio = true;
        v2.resaltar = null;
        if (alex.activo) alex.decir("Listo.");
        aviso("✔ " + nomBool() + " listo");
        reposo();
    }

    /** El doctor: muestra dónde está abierto el boceto, cierra huecos pequeños y quita líneas repetidas. */
    private void doctor(boolean callado) {
        if (modo == TRES_D) return;
        v2.sueltas.clear();
        int cerradas = v2.b.lazos(v2.sueltas).size();
        // líneas repetidas o de largo 0
        int malas = 0;
        ArrayList<NBoceto.Ent> ls = new ArrayList<>();
        for (NBoceto.Ent e : v2.b.ents) if (e.tipo == NBoceto.LIN) ls.add(e);
        for (int i = 0; i < ls.size(); i++) {
            NBoceto.Ent a = ls.get(i);
            if (a.largo() < 1e-6) { malas++; continue; }
            for (int j = i + 1; j < ls.size(); j++) {
                NBoceto.Ent b = ls.get(j);
                boolean igual = (Math.hypot(a.x1 - b.x1, a.y1 - b.y1) < 1e-6 && Math.hypot(a.x2 - b.x2, a.y2 - b.y2) < 1e-6)
                        || (Math.hypot(a.x1 - b.x2, a.y1 - b.y2) < 1e-6 && Math.hypot(a.x2 - b.x1, a.y2 - b.y1) < 1e-6);
                if (igual) { malas++; break; }
            }
        }
        v2.invalidate();
        if (v2.sueltas.isEmpty() && malas == 0) {
            if (!callado) info("🩺 El doctor revisó: todo está cerrado ✓\n\nFiguras cerradas: " + cerradas);
            return;
        }
        double[] bb = cajaDibujo();
        final double maxHueco = Math.max(1, 0.02 * Math.max(bb[2] - bb[0], bb[3] - bb[1]));
        StringBuilder t = new StringBuilder("🩺 El doctor encontró:\n\n");
        if (!v2.sueltas.isEmpty()) {
            t.append("• ").append(v2.sueltas.size()).append(" puntas sueltas (titilan en rojo).\n");
            ArrayList<double[]> q = new ArrayList<>(v2.sueltas);
            boolean[] u = new boolean[q.size()];
            for (int i = 0; i < q.size(); i++) {
                if (u[i]) continue;
                int m = -1; double dm = Double.MAX_VALUE;
                for (int j = 0; j < q.size(); j++) {
                    if (j == i || u[j]) continue;
                    double dd = Math.hypot(q.get(j)[0] - q.get(i)[0], q.get(j)[1] - q.get(i)[1]);
                    if (dd < dm) { dm = dd; m = j; }
                }
                if (m < 0) break;
                u[i] = true; u[m] = true;
                t.append("   hueco de ").append(NBoceto.n(dm)).append(" mm").append(dm <= maxHueco ? " (pequeño)" : " (dibuje una LINE entre los dos puntos rojos)").append('\n');
            }
        }
        if (malas > 0) t.append("• ").append(malas).append(" líneas repetidas o de largo 0.\n");
        new AlertDialog.Builder(this).setMessage(t.toString())
                .setPositiveButton("Arreglar lo pequeño", (d, w) -> arreglarDoctor(maxHueco))
                .setNegativeButton("Lo arreglo yo", null).show();
    }

    private double[] cajaDibujo() {
        double x0 = 1e18, y0 = 1e18, x1 = -1e18, y1 = -1e18;
        for (NBoceto.Ent e : v2.b.ents) {
            double[][] ps = e.tipo == NBoceto.LIN ? new double[][]{{e.x1, e.y1}, {e.x2, e.y2}} : e.tipo == NBoceto.REC ? e.esquinas()
                    : new double[][]{{e.cx - e.d / 2, e.cy - e.d / 2}, {e.cx + e.d / 2, e.cy + e.d / 2}};
            for (double[] p : ps) { x0 = Math.min(x0, p[0]); y0 = Math.min(y0, p[1]); x1 = Math.max(x1, p[0]); y1 = Math.max(y1, p[1]); }
        }
        if (x0 > x1) return new double[]{0, 0, 100, 100};
        return new double[]{x0, y0, x1, y1};
    }

    private void arreglarDoctor(double maxHueco) {
        guardarAtras();
        // 1) quitar líneas de largo 0 y repetidas
        for (int i = v2.b.ents.size() - 1; i >= 0; i--) {
            NBoceto.Ent a = v2.b.ents.get(i);
            if (a.tipo != NBoceto.LIN) continue;
            boolean quitar = a.largo() < 1e-6;
            for (int j = 0; j < i && !quitar; j++) {
                NBoceto.Ent b = v2.b.ents.get(j);
                if (b.tipo != NBoceto.LIN) continue;
                quitar = (Math.hypot(a.x1 - b.x1, a.y1 - b.y1) < 1e-6 && Math.hypot(a.x2 - b.x2, a.y2 - b.y2) < 1e-6)
                        || (Math.hypot(a.x1 - b.x2, a.y1 - b.y2) < 1e-6 && Math.hypot(a.x2 - b.x1, a.y2 - b.y1) < 1e-6);
            }
            if (quitar) { v2.b.quitarDimsDe(a); v2.b.ents.remove(i); }
        }
        // 2) cerrar los huecos pequeños: la punta suelta va a la otra
        ArrayList<double[]> q = new ArrayList<>();
        v2.b.lazos(q);
        boolean[] u = new boolean[q.size()];
        int cerrados = 0;
        for (int i = 0; i < q.size(); i++) {
            if (u[i]) continue;
            int m = -1; double dm = Double.MAX_VALUE;
            for (int j = 0; j < q.size(); j++) {
                if (j == i || u[j]) continue;
                double dd = Math.hypot(q.get(j)[0] - q.get(i)[0], q.get(j)[1] - q.get(i)[1]);
                if (dd < dm) { dm = dd; m = j; }
            }
            if (m < 0 || dm > maxHueco) continue;
            u[i] = true; u[m] = true;
            double[] a = q.get(i), b = q.get(m);
            for (NBoceto.Ent e : v2.b.ents) {
                if (e.tipo != NBoceto.LIN) continue;
                if (Math.hypot(e.x1 - b[0], e.y1 - b[1]) < 1e-6) { e.x1 = a[0]; e.y1 = a[1]; }
                if (Math.hypot(e.x2 - b[0], e.y2 - b[1]) < 1e-6) { e.x2 = a[0]; e.y2 = a[1]; }
            }
            cerrados++;
        }
        sucio = true;
        v2.sueltas.clear();
        v2.b.lazos(v2.sueltas);
        v2.invalidate();
        aviso(v2.sueltas.isEmpty() ? "✔ Arreglado: todo cerrado" : "Cerré " + cerrados + " huecos; los rojos que quedan dibújelos con LINE");
    }

    // ---------------- imanes por voz o botón ----------------

    private void chip(String c) {
        switch (c) {
            case "0,0": if (v2.esperaPunto) puntoRecibido(0, 0); break;
            case "CENTER": candidatos("CEN"); break;
            case "MID": candidatos("MID"); break;
            case "END": candidatos("END"); break;
            case "QUA": candidatos("QUA"); break;
            case "LIBRE":
                tec.linea.ponerAviso("Toque el punto en la pantalla (el cursor va arriba del dedo)");
                if (alex.activo) alex.decir("Toque el punto.");
                break;
            case "PASANTE": if (cmd == PROF) crearPerf(true, pieza.alto); break;
            case "ROSCADO":
                if (cmd == PROF) {
                    final String[] ms = {"M3 (broca 2.5)", "M4 (broca 3.3)", "M5 (broca 4.2)", "M6 (broca 5)", "M8 (broca 6.8)", "M10 (broca 8.5)", "M12 (broca 10.2)", "1/4\" NC (broca 5.1)", "5/16\" NC (broca 6.6)", "3/8\" NC (broca 8)", "1/2\" NC (broca 10.7)"};
                    lista("¿Qué rosca?", ms, i -> {
                        perfTipo = 2; perfRosca = ms[i].substring(0, ms[i].indexOf(' '));
                        tec.linea.ponerAviso("Rosca " + perfRosca + " ✓ · ¿Profundidad (mm)? y ENTER · o PASANTE");
                        aviso("Rosca " + perfRosca + ": el diámetro del círculo es la broca");
                    });
                }
                break;
            case "AVELLANADO":
                if (cmd == PROF) { perfTipo = 1; tec.linea.ponerAviso("Avellanado 90° ✓ · ¿Profundidad (mm)? y ENTER · o PASANTE"); }
                break;
            case "ALTO ↕": if (cmd == COTA && cotaEd != null) { NBoceto.Ent e = cotaEd.e; reposo(); abrirMedida(e, "H"); } break;
            case "ANCHO ↔": if (cmd == COTA && cotaEd != null) { NBoceto.Ent e = cotaEd.e; reposo(); abrirMedida(e, "W"); } break;
            case "PUNTA 1": elegir(0); break;
            case "PUNTA 2": elegir(1); break;
        }
    }

    private void candidatos(String tipo) {
        if (!v2.esperaPunto) return;
        List<double[]> l = v2.imanesTipo(tipo);
        String nom = tipo.equals("CEN") ? "centro" : tipo.equals("MID") ? "midpoint" : tipo.equals("END") ? "endpoint" : "cuadrante";
        if (l.isEmpty()) { aviso("No encuentro ningún " + nom); if (alex.activo) alex.decir("No encuentro ningún " + nom + "."); return; }
        if (l.size() == 1) { puntoRecibido(l.get(0)[0], l.get(0)[1]); return; }
        candidatos = l;
        eligiendo = true;
        v2.etiquetas.clear();
        v2.etiquetas.addAll(l);
        tec.linea.ponerAviso("¿" + nom + " de cuál? diga o escriba 1 a " + l.size() + ", o toque el número amarillo");
        if (alex.activo) alex.decir("¿De cuál? Diga uno a " + l.size() + ".");
        v2.invalidate();
    }

    private void elegir(int i) {
        if (!eligiendo || candidatos == null || i < 0 || i >= candidatos.size()) return;
        if (cmd == COTA_PUNTA || cmd == DIM_PUNTA || cmd == DIM_LINEA) {
            int c = cmd;
            eligiendo = false; candidatos = null;
            v2.etiquetas.clear();
            if (c == COTA_PUNTA) aplicarLargo(i);
            else if (c == DIM_PUNTA) aplicarDim(i);
            else aplicarAng(i);
            return;
        }
        double[] q = candidatos.get(i);
        eligiendo = false; candidatos = null;
        v2.etiquetas.clear();
        puntoRecibido(q[0], q[1]);
    }

    // ---------------- la voz ----------------

    private void oirVoz(String t) {
        String n = Alex2.normal(t);
        tec.linea.ponerAviso("Alex oyó: «" + t + "»");
        if (eligiendo) {
            int k = numeroPalabra(n);
            if (k > 0) { elegir(k - 1); return; }
        }
        if (tiene(n, "finalizar", "terminar", "termine", "finaliza")) { finalizar(); return; }
        if (tiene(n, "deshacer", "deshaz")) { deshacer(); return; }
        if (tiene(n, "cancelar", "escape", "anular")) { esc(); return; }
        if (tiene(n, "zoom", "ver todo")) { if (modo == TRES_D) v3.zoomExtension(); else v2.zoomExtension(); return; }
        if (cmd == PROF && tiene(n, "pasante", "pasado", "de lado a lado")) { crearPerf(true, pieza.alto); return; }
        if (tiene(n, "horizontal")) { menuRestricDirecto(0); return; }
        if (tiene(n, "vertical")) { menuRestricDirecto(1); return; }
        if (tiene(n, "paralela")) { menuRestricDirecto(2); return; }
        if (tiene(n, "perpendicular")) { menuRestricDirecto(3); return; }
        if (tiene(n, "restriccion")) { menuRestric(); return; }
        if (tiene(n, "abre la casa", "casa", "house")) { abrirSeccion("house"); return; }
        if (tiene(n, "techo", "roof", "tejas")) { abrirSeccion("roof"); return; }
        if (tiene(n, "tuberia", "tubo pvc", "pipe", "instalacion")) { abrirSeccion("pipe"); return; }
        if (tiene(n, "lamina", "sheet")) { abrirSeccion("sheet"); return; }
        if (tiene(n, "corte", "cortes")) { abrirSeccion("cut"); return; }
        if (tiene(n, "aprender", "video")) { Aprender.lista(this); return; }
        if (tiene(n, "linea")) { iniciar(LINE); return; }
        if (tiene(n, "rectangulo", "rectangular")) { iniciar(RECT); return; }
        if (tiene(n, "circulo", "circunferencia")) { iniciar(CIRC); return; }
        if (tiene(n, "mover", "muevelo", "mueve")) { iniciar(MOVE); return; }
        if (tiene(n, "rotar", "girar", "gira")) { iniciar(ROT); return; }
        if (tiene(n, "borrar", "borra", "eliminar")) { iniciar(ERASE); return; }
        if (tiene(n, "organiza", "ordena") && tiene(n, "cota")) { pieza.planoOff.clear(); sucio = true; aviso("Cotas ordenadas"); return; }
        if (tiene(n, "plano", "imprimir")) { plano(); return; }
        if (tiene(n, "montaje", "armar")) { montEmpezar(null); return; }
        if (tiene(n, "peso", "material")) { materialPeso(); return; }
        if (tiene(n, "patron", "array", "repetir")) { iniciar(ARRAY); return; }
        if (tiene(n, "chaflan", "chamfer")) { iniciar(CHAMF); return; }
        if (tiene(n, "redondear", "redondeo", "fillet")) { iniciar(FILLET); return; }
        if (tiene(n, "arco")) { iniciar(ARCO); return; }
        if (tiene(n, "medir", "distancia")) { iniciar(DIST); return; }
        if (tiene(n, "copiar", "copia")) { iniciar(COPY); return; }
        if (tiene(n, "offset", "equidistante")) { iniciar(OFFSET); return; }
        if (tiene(n, "trim", "cortar", "recortar")) { iniciar(TRIM); return; }
        if (tiene(n, "extend", "alargar", "extender")) { iniciar(EXTEND); return; }
        if (tiene(n, "espejo", "reflejar", "mirror")) { iniciar(MIRROR); return; }
        if (tiene(n, "poligono", "hexagono")) { iniciar(POLY); return; }
        if (tiene(n, "doctor", "revisar", "donde esta abierto")) { doctor(false); return; }
        if (tiene(n, "region")) { iniciar(REGION); return; }
        if (tiene(n, "unir", "union", "juntar")) { boolOp = Booleana.UNION; iniciar(BOOL); return; }
        if (tiene(n, "restar", "sustraer", "quitar", "subtract")) { boolOp = Booleana.RESTA; iniciar(BOOL); return; }
        if (tiene(n, "interseccion", "lo comun", "intersect")) { boolOp = Booleana.CRUCE; iniciar(BOOL); return; }
        if (tiene(n, "cota de angulo", "angulo")) { empezarDimEnt(NBoceto.D_ANG); return; }
        if (tiene(n, "diametro")) { empezarDimEnt(NBoceto.D_DIA); return; }
        if (tiene(n, "radio")) { empezarDimEnt(NBoceto.D_RAD); return; }
        if (tiene(n, "acotar", "cota")) { empezarDim(NBoceto.D_HOR, 0); return; }
        if (v2.esperaPunto) {
            if (tiene(n, "cero cero", "origen", "0 0", "0,0", "00")) { puntoRecibido(0, 0); return; }
            if (tiene(n, "centro", "center", "centre", "sentro")) { candidatos("CEN"); return; }
            if (tiene(n, "midpoint", "mid point", "mitad", "medio", "mi point", "mit point")) { candidatos("MID"); return; }
            if (tiene(n, "endpoint", "end point", "en point", "punta", "final", "extremo")) { candidatos("END"); return; }
            if (tiene(n, "cuadrante", "quadrant")) { candidatos("QUA"); return; }
            if (tiene(n, "libre", "cualquiera", "cualquier", "equis") || n.equals("x")) { chip("LIBRE"); return; }
        }
        String num = numeros(n);
        if (num != null) { tec.linea.ponerTexto(num); enter(num); return; }
        if (alex.activo) alex.decir("No le entendí.");
    }

    private static boolean tiene(String n, String... ps) {
        for (String p : ps) if (n.contains(p)) return true;
        return false;
    }

    private static int numeroPalabra(String n) {
        String[] w = {"uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve"};
        for (int i = 0; i < w.length; i++) if (n.equals(w[i]) || n.endsWith(" " + w[i]) || n.startsWith(w[i] + " ")) return i + 1;
        if (n.equals("una") || n.equals("primero") || n.equals("el primero")) return 1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+").matcher(n);
        if (m.find()) return Integer.parseInt(m.group());
        return -1;
    }

    /** «300 a 90 grados» → 300<90 · «300 por 600» → 300,600 · «tres octavos» → 3/8 */
    private static String numeros(String n) {
        String s = " " + n + " ";
        s = s.replace(" tres octavos", " 3/8").replace(" un octavo", " 1/8").replace(" un cuarto", " 1/4").replace(" tres cuartos", " 3/4")
                .replace(" media pulgada", " 1/2").replace(" cinco octavos", " 5/8").replace(" pulgadas", "").replace(" pulgada", "");
        s = s.replace(" milimetros", "").replace(" mm", "").replace(" grados", "").replace(" grado", "");
        s = s.replace(" por ", ",").replace(" coma ", ".").replace(" menor que ", "<").replace(" menor ", "<").replace(" a ", "<").replace(" con ", ",");
        s = s.replace(" mas ", "+").replace(" menos ", "−");
        s = s.replaceAll("\\s+", "");
        if (!s.matches(".*\\d.*")) return null;
        if (!s.matches("[0-9.,<+\\-−/×÷()]+")) {
            s = s.replaceAll("[^0-9.,<+\\-−/×÷()]", "");
            if (s.isEmpty()) return null;
        }
        return s;
    }

    private void teclaAlex() {
        if (alex.activo) { alex.apagar(); return; }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, PERMISO_MIC);
            return;
        }
        alex.encender();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (req == PERMISO_MIC && r.length > 0 && r[0] == 0) alex.encender();
    }

    // ---------------- vista previa ----------------

    private void previa(Canvas c, NVista2D v, double mx, double my, boolean hay) {
        if (cmd == LINE && paso == 1 && hay && ult != null && !Double.isNaN(mx)) {
            v.previaLinea(c, ult[0], ult[1], mx, my);
            double L = Math.hypot(mx - ult[0], my - ult[1]), A = Math.toDegrees(Math.atan2(my - ult[1], mx - ult[0]));
            if (A < 0) A += 360;
            v.previaTexto(c, NBoceto.n(L) + " < " + NBoceto.n(A) + "°", mx, my);
        } else if (cmd == RECT && paso == 2 && p0 != null) {
            v.previaLinea(c, p0[0], p0[1], p0[0] + ancho, p0[1]);
            v.previaTexto(c, "X = " + NBoceto.n(ancho), p0[0] + ancho / 2, p0[1]);
        } else if (cmd == MOVE && paso == 2 && selE != null && hay && p0 != null && !Double.isNaN(mx)) {
            NBoceto.Ent k = selE.copia();
            k.mover(mx - p0[0], my - p0[1]);
            v.previaEnt(c, k);
            v.previaLinea(c, p0[0], p0[1], mx, my);
        } else if (cmd == COPY && paso == 2 && selE != null && hay && p0 != null && !Double.isNaN(mx)) {
            NBoceto.Ent k = selE.copia();
            k.mover(mx - p0[0], my - p0[1]);
            v.previaEnt(c, k);
            v.previaLinea(c, p0[0], p0[1], mx, my);
            v.previaTexto(c, NBoceto.n(Math.hypot(mx - p0[0], my - p0[1])), mx, my);
        } else if (cmd == ROT && paso == 2 && selE != null && hay && p0 != null && !Double.isNaN(mx)
                && Math.hypot(mx - p0[0], my - p0[1]) > 1e-9) {
            double a = Math.toDegrees(Math.atan2(my - p0[1], mx - p0[0]));
            NBoceto.Ent k = selE.copia();
            k.girar(p0[0], p0[1], a);
            v.previaEnt(c, k);
            v.previaLinea(c, p0[0], p0[1], mx, my);
            v.previaTexto(c, NBoceto.n(a < 0 ? a + 360 : a) + "°", mx, my);
        } else if (cmd == MIRROR && paso == 2 && selE != null && hay && p0 != null && !Double.isNaN(mx)
                && Math.hypot(mx - p0[0], my - p0[1]) > 1e-9) {
            v.previaEnt(c, reflejado(selE, p0, new double[]{mx, my}));   // v9.7: el espejo se ve antes de soltar
            v.previaLinea(c, p0[0], p0[1], mx, my);
        } else if (cmd == OFFSET && paso == 2 && selE != null && hay && !Double.isNaN(mx)) {
            NBoceto.Ent k = Recorte.offset(selE, offD, mx, my);
            if (k != null) v.previaEnt(c, k);
        } else if (cmd == CIRC && paso == 1 && p0 != null) {
            v.previaTexto(c, "centro", p0[0], p0[1]);
        }
    }

    // ---------------- deshacer ----------------

    private void guardarAtras() {
        try { atras.add(v2.b.json().toString()); adelante.clear(); } catch (Exception ignored) { }
        if (atras.size() > 60) atras.remove(0);
    }

    private void cargarBoceto(String s) {
        try {
            NBoceto n = NBoceto.deJson(new JSONObject(s));
            v2.b.ents.clear();
            v2.b.ents.addAll(n.ents);
            v2.b.dims.clear();                 // v9.1: las cotas vuelven con sus figuras (antes quedaban pegadas a las viejas)
            v2.b.dims.addAll(n.dims);
        } catch (Exception ignored) { }
    }

    private void deshacer() {
        if (cmd == LINE && paso == 1 && !atras.isEmpty()) {   // en la línea: quita el último tramo
            try { adelante.add(v2.b.json().toString()); } catch (Exception ignored) { }
            cargarBoceto(atras.remove(atras.size() - 1));
            if (!v2.b.ents.isEmpty() && v2.b.ents.get(v2.b.ents.size() - 1).tipo == NBoceto.LIN) {
                NBoceto.Ent u = v2.b.ents.get(v2.b.ents.size() - 1);
                ult = new double[]{u.x2, u.y2}; v2.base = ult;
            } else esc();
            v2.invalidate();
            return;
        }
        if (cmd != NADA) { esc(); return; }
        if (atras.isEmpty()) { aviso("No hay nada que deshacer"); return; }
        try { adelante.add(v2.b.json().toString()); } catch (Exception ignored) { }
        cargarBoceto(atras.remove(atras.size() - 1));
        v2.sel = null;
        v2.invalidate();
    }

    private void rehacer() {
        if (adelante.isEmpty()) { aviso("No hay nada que rehacer"); return; }
        try { atras.add(v2.b.json().toString()); } catch (Exception ignored) { }
        cargarBoceto(adelante.remove(adelante.size() - 1));
        v2.invalidate();
    }

    // ==================================================================
    //  FINALIZAR · pieza · cara · perforación
    // ==================================================================

    private void finalizar() {
        if (cmd == LINE) { tec.linea.limpiar(); reposo(); if (alex.activo) alex.decir("Listo."); return; }
        if (cmd != NADA && cmd != EXTR && cmd != PROF) { esc(); }
        if (modo == BOCETO) {
            String err = pieza.construir();
            v2.sueltas.clear();
            if (err != null) {
                if (alex.activo) alex.decir(err + ". Le muestro dónde.");
                doctor(true);
                if (v2.sueltas.isEmpty()) aviso(err);
                return;
            }
            if (extruida) { sucio = true; ir3D(); return; }
            cmd = EXTR;
            tec.linea.ponerTexto(NBoceto.n(pieza.alto));
            preguntar("¿Espesor?", "FINALIZAR · ¿Espesor o largo de la extrusión (mm)? y ENTER", true, false);
            return;
        }
        if (modo == CARA) {
            if (v2.b.lazos(null).isEmpty()) {
                if (!v2.b.vacio()) { aviso("La figura no cierra"); return; }
                aviso("No dibujó nada: no se hizo ninguna operación");
                ir3D();
                return;
            }
            // v9.4: nada por fuera de la cara
            boolean corrido = false;
            for (NBoceto.Ent e : v2.b.ents) corrido |= meterEnCara(e);
            if (corrido) { aviso("Había algo por fuera de la cara: lo metí. Revise y FINALIZAR otra vez"); v2.invalidate(); return; }
            final NPieza.Perf ed = perfEditando >= 0 && perfEditando < pieza.perfs.size() ? pieza.perfs.get(perfEditando) : null;
            lista("¿Qué hace con este boceto?", new String[]{"⬇  PERFORACIÓN (hueco hacia adentro)", "⬆  ELEVACIÓN (sube hacia afuera, como un taco)"}, k -> {
                if (k == 0) {
                    perfOp = 0;
                    cmd = PROF;
                    tec.linea.ponerTexto(NBoceto.n(ed != null && ed.op == 0 ? ed.prof : 10));
                    perfTipo = 0; perfRosca = "";
                    preguntar("¿Profundidad?", "Perforación · ¿Profundidad (mm)? y ENTER · o toque PASANTE", true, false, "PASANTE", "ROSCADO", "AVELLANADO");
                } else {
                    perfOp = 1;
                    cmd = PROF;
                    tec.linea.ponerTexto(NBoceto.n(ed != null && ed.op == 1 ? ed.prof : 10));
                    perfTipo = 0; perfRosca = "";
                    preguntar("¿Altura?", "Elevación · ¿Cuánto sube (mm)? y ENTER", true, false);
                }
            });
        }
    }

    private void crearPerf(boolean pasante, double prof) {
        NPieza.Perf f = new NPieza.Perf();
        f.bos = v2.b.copiaDibujo();
        f.tipo = perfTipo; f.rosca = perfRosca;
        f.cara = caraActual;
        f.op = perfOp;
        if (perfOp == 1) {                      // elevación: sube «prof» mm hacia afuera de la cara
            f.lado = ladoActual; f.pasante = false; f.prof = prof; f.tipo = 0;
        } else if (caraActual == NPieza.LADO) {
            f.lado = ladoActual;
            double su = 0; int nu = 0;
            for (double[][] q : NPieza.huecos(f)) for (double[] w : q) { su += w[0]; nu++; }
            double fondo = pieza.fondoPasante(ladoActual, nu == 0 ? 0 : su / nu);
            f.pasante = pasante || prof >= fondo - 1e-6;
            f.prof = f.pasante ? fondo : prof;
        } else {
            f.pasante = pasante || prof >= pieza.alto - 1e-6;
            f.prof = Math.min(prof, pieza.alto);
        }
        if (perfEditando >= 0 && perfEditando < pieza.perfs.size()) pieza.perfs.set(perfEditando, f);
        else pieza.perfs.add(f);
        perfEditando = -1;
        sucio = true;
        if (alex.activo) alex.decir(perfOp == 1 ? "Elevación lista." : "Perforación lista.");
        perfOp = 0;
        ir3D();
    }

    private void ir3D() {
        montajeActivo = false; v3.montaje = null;
        modo = TRES_D;
        tec.mostrarTeclas(false);
        tec.linea.limpiar();
        v3.pieza = pieza;
        v3.caraSel = -1;
        refrescar();
        reposo();
        v3.post(() -> v3.zoomExtension());
    }

    private void irBoceto1() {
        montajeActivo = false; v3.montaje = null;
        modo = BOCETO;
        v2.b = pieza.base;
        v2.b.contorno = null;
        v2.sel = null;
        atras.clear(); adelante.clear();
        refrescar();
        reposo();
        v2.post(() -> v2.zoomExtension());
    }

    private void irCara(int cara, NBoceto b) {
        modo = CARA;
        caraActual = cara;
        v2.b = b;
        v2.sel = null;
        v2.sueltas.clear();
        atras.clear(); adelante.clear();
        refrescar();
        reposo();
        v2.post(() -> v2.zoomExtension());
        if (alex.activo) alex.decir(cara == NPieza.LADO ? "Este es el lado. Dibuje el hueco y amárrelo a los bordes." : "Dibuje el círculo y amárrelo a los bordes.");
    }

    private void caraTocada(int t, int lado, int pz) {
        if (montajeActivo) { tocarMontaje(pz); return; }
        if (t == NVista3D.LADO && lado >= 0) {
            v3.caraSel = t; v3.ladoSel = lado;
            v3.invalidate();
            final int ld = lado;
            new AlertDialog.Builder(this).setTitle("Lado " + (lado + 1) + " · " + NBoceto.n(pieza.largoLado(lado)) + " × " + NBoceto.n(pieza.alto))
                    .setItems(new String[]{"✎  Boceto en este lado (perforar de lado)", "🎨  Color de la pieza"}, (d, w) -> {
                        if (w == 0) { perfEditando = -1; ladoActual = ld; irCara(NPieza.LADO, pieza.bocetoLado(ld, -1)); }
                        else colorPieza();
                    })
                    .setOnDismissListener(d -> { v3.caraSel = -1; v3.ladoSel = -1; v3.invalidate(); })
                    .show();
            return;
        }
        if (t == NVista3D.TOP || t == NVista3D.BOT) {
            v3.caraSel = t;
            v3.invalidate();
            final int cara = t == NVista3D.TOP ? NPieza.ARRIBA : NPieza.ABAJO;
            new AlertDialog.Builder(this).setTitle("Cara de " + (cara == NPieza.ARRIBA ? "arriba" : "abajo") + " · " + (pieza.nombre.isEmpty() ? "pieza" : pieza.nombre))
                    .setItems(new String[]{"✎  Boceto en esta cara", "🎨  Color de la pieza"}, (d, w) -> {
                        if (w == 0) { perfEditando = -1; irCara(cara, pieza.bocetoCara(cara)); }
                        else colorPieza();
                    })
                    .setOnDismissListener(d -> { v3.caraSel = -1; v3.invalidate(); })
                    .show();
        }
    }

    private void colorPieza() {
        final int[] cs = {0xFF5B8FD6, 0xFFB0855A, 0xFF9EA7B3, 0xFF4CAF50, 0xFFE57373, 0xFFFFC107};
        lista("Color", new String[]{"Azul", "Madera", "Acero", "Verde", "Rojo", "Amarillo"}, i -> { pieza.color = cs[i]; sucio = true; v3.invalidate(); });
    }

    private void vistas() {
        lista("Vistas", new String[]{"3D (isométrica)", "Frente", "Arriba", "Lado derecho", "Abajo"}, i -> {
            if (i == 0) v3.setVista(-35, 30);
            else if (i == 1) v3.setVista(0, 0);
            else if (i == 2) v3.setVista(0, 90);
            else if (i == 3) v3.setVista(-90, 0);
            else v3.setVista(0, -90);
            v3.zoomExtension();
        });
    }

    private void operaciones() {
        ArrayList<String> it = new ArrayList<>();
        it.add("1 · Boceto 1 → Extrusión " + NBoceto.n(pieza.alto) + " mm");
        for (int i = 0; i < pieza.perfs.size(); i++) it.add((i + 2) + " · Boceto " + (i + 2) + " → " + pieza.perfs.get(i).texto());
        lista("Operaciones de la pieza", it.toArray(new String[0]), w -> {
            if (w == 0) {
                lista("Boceto 1 → Extrusión", new String[]{"Cambiar el espesor / largo (" + NBoceto.n(pieza.alto) + ")", "Editar el Boceto 1"}, k -> {
                    if (k == 0) {
                        cmd = EXTR;
                        tec.linea.ponerTexto(NBoceto.n(pieza.alto));
                        preguntar("¿Espesor?", "¿Espesor o largo de la extrusión (mm)? y ENTER", true, false);
                    } else irBoceto1();
                });
                return;
            }
            final int i = w - 1;
            NPieza.Perf f = pieza.perfs.get(i);
            lista("Boceto " + (i + 2) + " → " + f.texto(), new String[]{"Editar su boceto (forma y ubicación)", "Cambiar la profundidad",
                    f.pasante ? "(ya es pasante)" : "Volverla pasante", "Borrar esta perforación"}, k -> {
                if (k == 0) editarPerf(i);
                else if (k == 1) {
                    perfEditando = i; cmd = PROF_ED;
                    tec.linea.ponerTexto(NBoceto.n(f.prof));
                    preguntar("¿Profundidad?", "Profundidad nueva (mm) y ENTER", true, false);
                } else if (k == 2) {
                    f.pasante = true;
                    if (f.cara == NPieza.LADO) {
                        double su = 0; int nu = 0;
                        for (double[][] q : NPieza.huecos(f)) for (double[] pt : q) { su += pt[0]; nu++; }
                        f.prof = pieza.fondoPasante(f.lado, nu == 0 ? 0 : su / nu);
                    } else f.prof = pieza.alto;
                    sucio = true; refrescar();
                }
                else new AlertDialog.Builder(this).setMessage("¿Borrar la perforación " + (i + 2) + "?")
                            .setPositiveButton("Borrar", (d, z) -> { pieza.perfs.remove(i); sucio = true; refrescar(); })
                            .setNegativeButton("No", null).show();
            });
        });
    }

    private void editarPerf(int i) {
        NPieza.Perf f = pieza.perfs.get(i);
        if (f.cara == NPieza.LADO) {
            NBoceto bl = pieza.bocetoLado(f.lado, i);
            NBoceto cp = f.bos.copiaDibujo();
            bl.ents.addAll(cp.ents); bl.dims.addAll(cp.dims);
            perfEditando = i; ladoActual = f.lado;
            irCara(NPieza.LADO, bl);
            return;
        }
        NBoceto b = new NBoceto();
        b.contorno = pieza.contorno;
        b.huecosCara.addAll(pieza.huecosBase);
        for (int j = 0; j < pieza.perfs.size(); j++) {
            if (j == i) continue;
            NPieza.Perf o = pieza.perfs.get(j);
            if (o.cara != NPieza.LADO && (o.pasante || o.cara == f.cara)) b.huecosCara.addAll(NPieza.huecos(o));
        }
        for (NBoceto.Ent e : f.bos.ents) b.ents.add(e.copia());
        perfEditando = i;
        irCara(f.cara, b);
    }

    // ==================================================================
    //  archivo
    // ==================================================================

    private File carpeta() {
        File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpWork/Piezas");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private void guardar() {
        if (!extruida) { aviso("Primero FINALIZAR el boceto para tener la pieza"); return; }
        if (pieza.nombre == null || pieza.nombre.trim().isEmpty()) { pedirNombre(this::guardar); return; }
        try {
            if (archivo == null) archivo = new File(carpeta(), limpio(pieza.nombre) + ".json");
            try (FileOutputStream o = new FileOutputStream(archivo)) { o.write(pieza.json().toString().getBytes(StandardCharsets.UTF_8)); }
            sucio = false;
            aviso("✔ Guardado: Descargas/MiBarra/ChpWork/Piezas/" + archivo.getName());
        } catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); }
    }

    private void pedirNombre(Runnable luego) {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setText(pieza.nombre);
        new AlertDialog.Builder(this).setTitle("Nombre de la pieza").setView(et)
                .setPositiveButton("Listo", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (n.isEmpty()) return;
                    pieza.nombre = n; archivo = null; refrescar();
                    if (luego != null) luego.run();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private static String limpio(String n) { return n.replaceAll("[^A-Za-z0-9áéíóúÁÉÍÓÚñÑ _.-]", "").trim(); }

    private void abrir() {
        File[] fs = carpeta().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (fs == null || fs.length == 0) { aviso("Todavía no hay piezas guardadas en Descargas/MiBarra/ChpWork/Piezas"); return; }
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] n = new String[fs.length];
        for (int i = 0; i < fs.length; i++) n[i] = fs[i].getName().replace(".json", "");
        lista("Abrir pieza", n, i -> {
            try (FileInputStream in = new FileInputStream(fs[i])) {
                byte[] b = new byte[(int) fs[i].length()];
                int r = 0, k;
                while (r < b.length && (k = in.read(b, r, b.length - r)) > 0) r += k;
                NPieza p = NPieza.deJson(new JSONObject(new String(b, 0, r, StandardCharsets.UTF_8)));
                pieza = p; archivo = fs[i]; sucio = false;
                extruida = p.contorno != null;
                if (extruida) ir3D(); else irBoceto1();
            } catch (Exception e) { aviso("No se pudo abrir: " + e.getMessage()); }
        });
    }

    private void nueva() {
        Runnable r = () -> {
            pieza = new NPieza(); archivo = null; sucio = false; extruida = false;
            irBoceto1();
            if (alex.activo) alex.decir("Dibujo nuevo. ¿Qué dibujamos?");
        };
        if (sucio && extruida) preguntarGuardar(r); else r.run();
    }

    private void preguntarGuardar(Runnable luego) {
        new AlertDialog.Builder(this).setTitle("¿Guardar cambios?")
                .setPositiveButton("Guardar", (d, w) -> { guardar(); if (!sucio) luego.run(); })
                .setNegativeButton("No guardar", (d, w) -> luego.run())
                .setNeutralButton("Cancelar", null).show();
    }

    private void salir() {
        if (sucio && extruida) preguntarGuardar(this::finish); else finish();
    }

    // ==================================================================
    //  menús ☰ y ⋮
    // ==================================================================

    private void menuPrincipal() {
        lista("☰ ChpWork " + VERSION, new String[]{"🆕  Pieza nueva", "📂  Abrir pieza", "💾  Guardar", "💾  Guardar como…",
                "▴  Operaciones de la pieza", "🧰  Secciones anteriores (Casa, Lámina, Cortes, Gabinetes…)", "❓  Ayuda rápida", "▶  Aprender (videos)",
                "📄  Plano para imprimir (PDF carta)", "⚖  Material y peso", "🔩  Montaje nuevo (armar piezas)", "🔩  Abrir montaje",
                "📐  Abrir DXF (perfil o montaje de aluminio)", "📏  Plano (dibujar en 2D como AutoCAD)"}, i -> {
            switch (i) {
                case 0: nueva(); break;
                case 1: abrir(); break;
                case 2: guardar(); break;
                case 3: if (extruida) pedirNombre(this::guardar); else aviso("Primero FINALIZAR el boceto"); break;
                case 4: if (extruida) operaciones(); else aviso("Todavía no hay pieza"); break;
                case 5: startActivity(new Intent(this, InventorActivity.class)); break;
                case 6: ayuda(); break;
                case 7: Aprender.lista(this); break;
                case 8: plano(); break;
                case 9: materialPeso(); break;
                case 10: montEmpezar(null); break;
                case 11: montAbrir(); break;
                case 12: startActivity(new Intent(this, VisorDxf.class)); break;   // v9.9
                case 13: startActivity(new Intent(this, PlanoActivity.class)); break;   // v10
            }
        });
    }

    // ==================================================================
    //  v9.6 · RESTRICCIONES (como Inventor): se aplican y la línea queda marcada (═ horizontal, ‖ vertical)
    // ==================================================================

    private int restTipo;
    private NBoceto.Ent rest1;

    private void menuRestricDirecto(int i) {
        restTipo = i; rest1 = null; cmd = RESTRIC; paso = 0;
        v2.esperaEnt = true; v2.esperaPunto = false;
        tec.chips();
        tec.linea.ponerAviso(i <= 1 ? "Toque la línea" : "Toque la primera línea (la que manda)");
        if (alex.activo) alex.decir("Toque la línea.");
    }

    /** v9.6 · Alex abre las otras secciones de ChpWork por voz (las mismas de los íconos). */
    private void abrirSeccion(String k) {
        android.content.Intent it = new android.content.Intent(this, InventorActivity.class);
        it.putExtra(Iconos.EXTRA, k);
        startActivity(it);
    }

    private void menuRestric() {
        if (modo == TRES_D) return;
        lista("Restricciones", new String[]{"═  Horizontal (toque una línea)", "‖  Vertical (toque una línea)", "∥  Paralela (dos líneas)",
                "⊥  Perpendicular (dos líneas)", "=  Igual largo (dos líneas)", "●  Coincidente (pegar las puntas de dos líneas)",
                "✕  Quitar restricciones de una línea"}, i -> {
            restTipo = i; rest1 = null;
            cmd = RESTRIC; paso = 0;
            v2.esperaEnt = true; v2.esperaPunto = false;
            tec.chips();
            tec.linea.ponerAviso(i <= 1 || i == 6 ? "Toque la línea" : "Toque la primera línea (la que manda)");
            if (alex.activo) alex.decir("Toque la línea.");
        });
    }

    private void restToque(NBoceto.Ent e) {
        if (e == null || e.tipo != NBoceto.LIN) { aviso("Toque una línea"); return; }
        if (restTipo <= 1 || restTipo == 6) {
            guardarAtras();
            if (restTipo == 6) { e.rH = false; e.rV = false; aviso("Restricciones quitadas"); }
            else girarA(e, restTipo == 0 ? 0 : 90, true);
            if (restTipo == 0) { e.rH = true; e.rV = false; }
            if (restTipo == 1) { e.rV = true; e.rH = false; }
            sucio = true; reposo();
            return;
        }
        if (rest1 == null) { rest1 = e; v2.sel = e; tec.linea.ponerAviso("Ahora toque la segunda línea (la que se acomoda)"); v2.invalidate(); return; }
        if (e == rest1) return;
        if (e.rH || e.rV) { aviso("Esa línea tiene restricción ═/‖: quítela primero"); return; }
        guardarAtras();
        double a1 = Math.toDegrees(Math.atan2(rest1.y2 - rest1.y1, rest1.x2 - rest1.x1));
        switch (restTipo) {
            case 2: girarA(e, a1, false); break;
            case 3: girarA(e, a1 + 90, false); break;
            case 4: {
                double L = rest1.largo(), l = e.largo();
                if (l < 1e-9) break;
                double[] o = {e.x2, e.y2};
                e.x2 = e.x1 + (e.x2 - e.x1) / l * L; e.y2 = e.y1 + (e.y2 - e.y1) / l * L;
                v2.b.arrastrar(e, o, e.x2, e.y2);
                break;
            }
            default: {
                double[][] pa = {{rest1.x1, rest1.y1}, {rest1.x2, rest1.y2}};
                double mejor = 1e18; int ia = 0, ib = 0;
                double[][] pb = {{e.x1, e.y1}, {e.x2, e.y2}};
                for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                    double d = Math.hypot(pa[i][0] - pb[j][0], pa[i][1] - pb[j][1]);
                    if (d < mejor) { mejor = d; ia = i; ib = j; }
                }
                double[] o = pb[ib];
                if (ib == 0) { e.x1 = pa[ia][0]; e.y1 = pa[ia][1]; } else { e.x2 = pa[ia][0]; e.y2 = pa[ia][1]; }
                v2.b.arrastrar(e, o, pa[ia][0], pa[ia][1]);
            }
        }
        sucio = true; v2.sel = null;
        if (alex.activo) alex.decir("Listo.");
        reposo();
    }

    /** Gira la línea alrededor de su primera punta para que quede a ese ángulo (sin cambiar el largo); lo pegado la sigue. */
    private void girarA(NBoceto.Ent e, double grados, boolean cualquierSentido) {
        double L = e.largo();
        if (L < 1e-9) return;
        double ux = Math.cos(Math.toRadians(grados)), uy = Math.sin(Math.toRadians(grados));
        // el sentido más parecido al que tenía (para no voltearla)
        if ((e.x2 - e.x1) * ux + (e.y2 - e.y1) * uy < 0) { ux = -ux; uy = -uy; }
        double[] o = {e.x2, e.y2};
        if (NBoceto.enOrigen(e.x2, e.y2) && !NBoceto.enOrigen(e.x1, e.y1)) {     // la punta del 0,0 no se mueve
            double[] o1 = {e.x1, e.y1};
            e.x1 = e.x2 - ux * L; e.y1 = e.y2 - uy * L;
            v2.b.arrastrar(e, o1, e.x1, e.y1);
            return;
        }
        e.x2 = e.x1 + ux * L; e.y2 = e.y1 + uy * L;
        v2.b.arrastrar(e, o, e.x2, e.y2);
    }

    // ==================================================================
    //  v9.4 · boceto en la cara: todo queda DENTRO de la cara y el círculo/rectángulo nace amarrado
    // ==================================================================

    private void nuevaEnCara(NBoceto.Ent e) {
        v2.b.ents.add(e);
        if (v2.b.contorno == null) return;
        if (meterEnCara(e)) aviso("Quedaba por fuera de la cara: la metí al borde de adentro");
        if (e.tipo == NBoceto.CIR || e.tipo == NBoceto.REC) {
            double[] bb = NBoceto.caja(v2.b.contorno), ce = e.centro();
            e.amX = true; e.bx = ce[0] - bb[0] <= bb[2] - ce[0] ? bb[0] : bb[2];
            e.amY = true; e.by = ce[1] - bb[1] <= bb[3] - ce[1] ? bb[1] : bb[3];
        }
    }

    /** Puntos que marcan el borde de la figura (para saber si se sale de la cara). */
    private static double[][] muestras(NBoceto.Ent e) {
        if (e.tipo == NBoceto.LIN) return new double[][]{{e.x1, e.y1}, {e.x2, e.y2}};
        if (e.tipo == NBoceto.REC) return e.esquinas();
        if (e.tipo == NBoceto.ARC) return e.traza();
        return NBoceto.circulo(e.cx, e.cy, e.d / 2, 24);
    }

    /** Corre la figura hacia adentro hasta que no se salga de la cara. Devuelve true si la tuvo que correr. */
    private boolean meterEnCara(NBoceto.Ent e) {
        double[][] C = v2.b.contorno;
        boolean movio = false;
        for (int vuelta = 0; vuelta < 12; vuelta++) {
            double peor = 0; double[] mv = null;
            for (double[] q : muestras(e)) {
                if (NBoceto.dentro(C, q[0], q[1])) continue;
                // borde más cercano y su normal hacia adentro (el contorno va contra las manecillas)
                double dm = 1e18; double[] emp = null;
                for (int i = 0; i < C.length; i++) {
                    double[] a = C[i], b = C[(i + 1) % C.length];
                    double ex = b[0] - a[0], ey = b[1] - a[1], L2 = ex * ex + ey * ey;
                    if (L2 < 1e-12) continue;
                    double t = Math.max(0, Math.min(1, ((q[0] - a[0]) * ex + (q[1] - a[1]) * ey) / L2));
                    double px = a[0] + ex * t, py = a[1] + ey * t, dd = Math.hypot(q[0] - px, q[1] - py);
                    if (dd < dm) { double L = Math.sqrt(L2); dm = dd; emp = new double[]{-ey / L * (dd + 0.5), ex / L * (dd + 0.5)}; }
                }
                if (emp != null && dm > peor) { peor = dm; mv = emp; }
            }
            if (mv == null) break;
            e.mover(mv[0], mv[1]);
            movio = true;
        }
        return movio;
    }

    // ==================================================================
    //  v9.2 · MONTAJE: traer piezas guardadas, amarrarlas (encima, al lado, centrar) y la lista de piezas
    // ==================================================================

    private File carpetaMontajes() {
        File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/ChpWork/Montajes");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private void montEmpezar(JSONObject o) {
        mont.clear();
        montNombre = "";
        if (o != null) {
            montNombre = o.optString("nombre", "");
            org.json.JSONArray a = o.optJSONArray("piezas");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject q = a.optJSONObject(i);
                if (q == null) continue;
                NVista3D.Inst it = new NVista3D.Inst();
                it.p = NPieza.deJson(q.optJSONObject("pieza"));
                it.archivo = q.optString("archivo", "");
                it.x = q.optDouble("x"); it.y = q.optDouble("y"); it.z = q.optDouble("z"); it.rot = q.optDouble("rot");
                it.bocaArriba[0] = q.optInt("acostada", 0);
                mont.add(it);
            }
        }
        montajeActivo = true;
        modo = TRES_D;
        v3.montaje = mont;
        v3.piezaSel = -1;
        tec.mostrarTeclas(false);
        refrescar();
        reposo();
        tec.linea.ponerAviso("Montaje · ➕ PIEZA trae una pieza guardada · toque una pieza para escogerla");
        v3.post(() -> v3.zoomExtension());
        if (mont.isEmpty()) montAgregar();
    }

    private void montAbrir() {
        File[] fs = carpetaMontajes().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (fs == null || fs.length == 0) { aviso("Todavía no hay montajes en Descargas/MiBarra/ChpWork/Montajes"); return; }
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] n = new String[fs.length];
        for (int i = 0; i < fs.length; i++) n[i] = fs[i].getName().replace(".json", "");
        lista("Abrir montaje", n, i -> {
            try { montEmpezar(new JSONObject(leer(fs[i]))); } catch (Exception e) { aviso("No se pudo abrir: " + e.getMessage()); }
        });
    }

    private static String leer(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int r = 0, k;
            while (r < b.length && (k = in.read(b, r, b.length - r)) > 0) r += k;
            return new String(b, 0, r, StandardCharsets.UTF_8);
        }
    }

    private void montAgregar() {
        File[] fs = carpeta().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (fs == null || fs.length == 0) { aviso("Primero guarde piezas (☰ → Guardar): quedan en Descargas/MiBarra/ChpWork/Piezas"); return; }
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] n = new String[fs.length];
        for (int i = 0; i < fs.length; i++) n[i] = fs[i].getName().replace(".json", "");
        lista("➕ ¿Qué pieza trae al montaje?", n, i -> {
            try {
                NVista3D.Inst it = new NVista3D.Inst();
                it.p = NPieza.deJson(new JSONObject(leer(fs[i])));
                if (it.p.contorno == null) { aviso("Esa pieza no tiene sólido (falta FINALIZAR)"); return; }
                it.archivo = fs[i].getName();
                double xmax = 0;
                for (NVista3D.Inst o : mont) xmax = Math.max(xmax, NVista3D.cajaInst(o)[3]);
                double[] bb = it.p.caja();
                it.x = (mont.isEmpty() ? 0 : xmax + 20) - bb[0]; it.y = -bb[1];
                mont.add(it);
                v3.piezaSel = mont.size() - 1;
                sucio = true;
                refrescar();
                v3.zoomExtension();
                aviso("✔ " + n[i] + " en el montaje · ✥ MOVER para amarrarla");
            } catch (Exception e) { aviso("No se pudo traer: " + e.getMessage()); }
        });
    }

    private void tocarMontaje(int pz) {
        v3.piezaSel = pz;
        v3.invalidate();
        if (pz >= 0 && pz < mont.size()) {
            NVista3D.Inst it = mont.get(pz);
            tec.linea.ponerAviso("Escogida: " + nombreInst(it) + " · ✥ MOVER o ⟳ GIRAR");
        } else tec.linea.ponerAviso("Montaje · toque una pieza para escogerla");
    }

    private String nombreInst(NVista3D.Inst it) {
        return it.p.nombre != null && !it.p.nombre.isEmpty() ? it.p.nombre : it.archivo.replace(".json", "");
    }

    private boolean montSel() {
        if (v3.piezaSel < 0 || v3.piezaSel >= mont.size()) { aviso("Primero toque la pieza que quiere mover"); return false; }
        return true;
    }

    /** Escoger otra pieza del montaje (distinta de la escogida) por su nombre. */
    private void otraPieza(String titulo, Elige e) {
        ArrayList<String> n = new ArrayList<>();
        final ArrayList<Integer> idx = new ArrayList<>();
        for (int i = 0; i < mont.size(); i++) if (i != v3.piezaSel) { n.add((i + 1) + " · " + nombreInst(mont.get(i))); idx.add(i); }
        if (n.isEmpty()) { aviso("Necesita otra pieza en el montaje"); return; }
        lista(titulo, n.toArray(new String[0]), k -> e.i(idx.get(k)));
    }

    private void montMover() {
        if (!montSel()) return;
        final NVista3D.Inst it = mont.get(v3.piezaSel);
        lista("✥ Mover · " + nombreInst(it), new String[]{"⬆  Ponerla ENCIMA de otra (cara con cara)", "➡  Al lado DERECHO de otra (cara con cara)",
                "⬅  Al lado IZQUIERDO de otra", "⤓  ADELANTE de otra", "⤒  ATRÁS de otra", "⊕  Centrar con otra (eje con eje)",
                "⌖  Escribir cuánto se corre (X, Y, Z)", "✕  Quitar del montaje"}, k -> {
            if (k == 6) {
                cmd = MONT_XYZ;
                tec.linea.ponerTexto("0,0,0");
                preguntar("¿Cuánto se corre?", "Escriba X,Y,Z en mm (ej. 50,0,10) y ENTER", true, false);
                return;
            }
            if (k == 7) { mont.remove(v3.piezaSel); v3.piezaSel = -1; sucio = true; refrescar(); return; }
            otraPieza(k == 0 ? "¿Encima de cuál?" : k == 5 ? "¿Centrar con cuál?" : "¿Junto a cuál?", j -> {
                double[] a = NVista3D.cajaInst(it), b = NVista3D.cajaInst(mont.get(j));
                switch (k) {
                    case 0: it.z += b[5] - a[2]; it.x += (b[0] + b[3]) / 2 - (a[0] + a[3]) / 2; it.y += (b[1] + b[4]) / 2 - (a[1] + a[4]) / 2; break;
                    case 1: it.x += b[3] - a[0]; it.y += b[1] - a[1]; it.z += b[2] - a[2]; break;
                    case 2: it.x += b[0] - a[3]; it.y += b[1] - a[1]; it.z += b[2] - a[2]; break;
                    case 3: it.y += b[1] - a[4]; it.x += b[0] - a[0]; it.z += b[2] - a[2]; break;
                    case 4: it.y += b[4] - a[1]; it.x += b[0] - a[0]; it.z += b[2] - a[2]; break;
                    default: it.x += (b[0] + b[3]) / 2 - (a[0] + a[3]) / 2; it.y += (b[1] + b[4]) / 2 - (a[1] + a[4]) / 2;
                }
                sucio = true;
                v3.invalidate();
                if (alex.activo) alex.decir("Listo, quedó amarrada.");
            });
        });
    }

    private void montGirar() {
        if (!montSel()) return;
        final NVista3D.Inst it = mont.get(v3.piezaSel);
        lista("⟳ Girar · " + nombreInst(it), new String[]{"⟳  Girar 90° (en el piso)", "⟲  Girar −90°", "⤵  Acostar / parar (90° hacia adelante)"}, k -> {
            double[] a = NVista3D.cajaInst(it);
            if (k == 0) it.rot += 90; else if (k == 1) it.rot -= 90; else it.bocaArriba[0] = 1 - it.bocaArriba[0];
            double[] b = NVista3D.cajaInst(it);          // que quede en el mismo sitio (misma esquina)
            it.x += a[0] - b[0]; it.y += a[1] - b[1]; it.z += a[2] - b[2];
            sucio = true;
            v3.invalidate();
        });
    }

    private void montLista() {
        if (mont.isEmpty()) { aviso("El montaje está vacío"); return; }
        java.util.LinkedHashMap<String, double[]> g = new java.util.LinkedHashMap<>();
        for (NVista3D.Inst it : mont) {
            String k = nombreInst(it) + " · " + NPieza.MATERIALES[Math.max(0, Math.min(it.p.material, NPieza.MATERIALES.length - 1))];
            double[] v = g.get(k);
            if (v == null) g.put(k, new double[]{1, it.p.pesoKg()}); else v[0]++;
        }
        StringBuilder t = new StringBuilder("📋 Lista de piezas\n\n");
        double tot = 0; int n = 0;
        for (java.util.Map.Entry<String, double[]> e : g.entrySet()) {
            double[] v = e.getValue();
            t.append(String.format(Locale.US, "%d × %s\n     %.3f kg c/u = %.3f kg\n", (int) v[0], e.getKey(), v[1], v[0] * v[1]));
            tot += v[0] * v[1]; n += (int) v[0];
        }
        t.append(String.format(Locale.US, "\nTotal: %d piezas · %.3f kg", n, tot));
        info(t.toString());
    }

    private void montGuardar() {
        if (mont.isEmpty()) { aviso("El montaje está vacío"); return; }
        if (montNombre.isEmpty()) {
            final EditText et = new EditText(this);
            et.setHint("Nombre del montaje");
            new AlertDialog.Builder(this).setTitle("Nombre del montaje").setView(et)
                    .setPositiveButton("Guardar", (d, w) -> { montNombre = et.getText().toString().trim(); if (!montNombre.isEmpty()) montGuardar(); })
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("tipo", "chpwork-montaje");
            o.put("nombre", montNombre);
            org.json.JSONArray a = new org.json.JSONArray();
            for (NVista3D.Inst it : mont) {
                JSONObject q = new JSONObject();
                q.put("archivo", it.archivo);
                q.put("pieza", it.p.json());
                q.put("x", it.x); q.put("y", it.y); q.put("z", it.z); q.put("rot", it.rot);
                q.put("acostada", it.bocaArriba[0]);
                a.put(q);
            }
            o.put("piezas", a);
            File f = new File(carpetaMontajes(), limpio(montNombre) + ".json");
            try (FileOutputStream os = new FileOutputStream(f)) { os.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            sucio = false;
            refrescar();
            aviso("✔ Montaje guardado: Descargas/MiBarra/ChpWork/Montajes/" + f.getName());
        } catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); }
    }

    private void montSalir() {
        montajeActivo = false;
        v3.montaje = null;
        v3.piezaSel = -1;
        if (extruida) ir3D(); else irBoceto1();
    }

    // ==================================================================
    //  v9.1 · plano para imprimir y material / peso
    // ==================================================================

    private void materialPeso() {
        if (!extruida) { aviso("Primero FINALIZAR el boceto (la pieza)"); return; }
        String[] it = new String[NPieza.MATERIALES.length];
        for (int i = 0; i < it.length; i++) it[i] = (i == pieza.material ? "✔ " : "   ") + NPieza.MATERIALES[i] + " · " + NBoceto.n(NPieza.DENSIDAD[i]) + " g/cm³";
        lista("Material de la pieza", it, i -> {
            pieza.material = i; sucio = true;
            info("⚖ " + NPieza.MATERIALES[i] + "\n\nVolumen: " + NBoceto.n(pieza.volumen() / 1000.0) + " cm³\nPeso: "
                    + String.format(Locale.US, "%.3f", pieza.pesoKg()) + " kg");
        });
    }

    private void plano() {
        if (!extruida || pieza.contorno == null) { aviso("Primero FINALIZAR el boceto (la pieza)"); return; }
        final NPlano pl = new NPlano(pieza);
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF2B2F36);
        TextView tit = new TextView(this);
        tit.setText("📄 Plano carta · toque en blanco = acercar · arrastre un número = correr la cota");
        tit.setTextColor(0xFFFFFFFF);
        tit.setPadding((int) (12 * dp), (int) (10 * dp), (int) (12 * dp), (int) (6 * dp));
        raiz.addView(tit);
        final NPlano.Hoja hoja = new NPlano.Hoja(this, pl);
        hoja.alMover = () -> sucio = true;
        raiz.addView(hoja, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout fila = new LinearLayout(this);
        fila.setPadding((int) (5 * dp), (int) (5 * dp), (int) (5 * dp), (int) (5 * dp));
        accion(fila, "💾\nGUARDAR PDF", 0xFF2E9E43, 1.6f, () -> guardarPdf(pl));
        accion(fila, "↺\nORDENAR", 0xFF1565C0, 1.2f, () -> {
            pieza.planoOff.clear(); sucio = true; hoja.invalidate();
            if (alex.activo) alex.decir("Listo, ordené las cotas.");
            aviso("Cotas en su sitio de nuevo");
        });
        // v9.7 · directriz con nota: toque NOTA, toque donde apunta la flecha y escriba
        accion(fila, "✎\nNOTA", 0xFF6A1B9A, 1f, () -> {
            hoja.modoNota = true;
            tit.setText("✎ Toque en la hoja donde apunta la flecha de la nota");
            if (alex.activo) alex.decir("Toque donde apunta la flecha.");
        });
        hoja.alNota = (hx, hy) -> {
            tit.setText("📄 Plano carta · toque en blanco = acercar · arrastre un número = correr la cota");
            pedirTextoNota("Nota del plano", "", t -> {
                if (t.isEmpty()) return;
                pieza.notaPt.add(new float[]{hx, hy}); pieza.notaTx.add(t);
                sucio = true; hoja.invalidate();
            });
        };
        hoja.alTocarNota = k -> {
            if (k >= pieza.notaTx.size()) return;
            lista("Nota: " + pieza.notaTx.get(k), new String[]{"✎  Cambiar el texto", "✕  Borrar la nota"}, i -> {
                if (i == 0) pedirTextoNota("Cambiar la nota", pieza.notaTx.get(k), t -> {
                    if (t.isEmpty()) return;
                    pieza.notaTx.set(k, t); sucio = true; hoja.invalidate();
                });
                else {
                    pieza.notaTx.remove(k); pieza.notaPt.remove(k);
                    // las notas que siguen cambian de número: se les borra el corrimiento para no mezclarlo
                    java.util.Iterator<String> it = pieza.planoOff.keySet().iterator();
                    while (it.hasNext()) if (it.next().startsWith("nota")) it.remove();
                    sucio = true; hoja.invalidate();
                }
            });
        };
        accion(fila, "⚖\nMATERIAL", 0xFF37474F, 1.2f, () -> { d.dismiss(); materialPeso(); });
        accion(fila, "✕\nCERRAR", 0xFF7A503C, 1f, d::dismiss);
        raiz.addView(fila);
        d.setContentView(raiz);
        d.show();
        if (alex.activo) alex.decir("Este es el plano. Arrastre una cota si estorba, o toque ordenar.");
    }

    /** v9.7 · Pide el texto de una nota del plano (con el teclado del celular, que permite dictar). */
    private void pedirTextoNota(String titulo, String ini, java.util.function.Consumer<String> listo) {
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setText(ini);
        et.setSelection(et.getText().length());
        et.setHint("Ej. Soldar por dentro · Pintar en negro");
        new AlertDialog.Builder(this).setTitle(titulo).setView(et)
                .setPositiveButton("Poner", (dd, w) -> listo.accept(et.getText().toString().trim()))
                .setNegativeButton("Cancelar", null).show();
    }

    private void guardarPdf(NPlano pl) {
        try {
            android.graphics.pdf.PdfDocument doc = new android.graphics.pdf.PdfDocument();
            android.graphics.pdf.PdfDocument.PageInfo pi = new android.graphics.pdf.PdfDocument.PageInfo.Builder(612, 792, 1).create();
            android.graphics.pdf.PdfDocument.Page pg = doc.startPage(pi);
            pl.dibujar(pg.getCanvas());
            doc.finishPage(pg);
            String nom = (pieza.nombre.isEmpty() ? "Pieza" : pieza.nombre.replaceAll("[^A-Za-z0-9 _.-]", "_"))
                    + "_plano_" + new SimpleDateFormat("ddMMyy_HHmm", Locale.US).format(new Date()) + ".pdf";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork/Planos");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (u == null) throw new Exception("sin acceso");
            try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) { doc.writeTo(os); }
            doc.close();
            aviso("✔ Plano en Descargas/MiBarra/ChpWork/Planos/" + nom);
            if (alex.activo) alex.decir("Plano guardado.");
        } catch (Exception e) {
            aviso("No se pudo guardar el PDF: " + e.getMessage());
        }
    }

    private void ayuda() {
        info("ChpWork " + VERSION + " · el camino de una pieza:\n\n"
                + "1. Dibujar ▾ → RECTANG: ancho (X) y alto (Y). El primero arranca en el 0,0.\n"
                + "2. FINALIZAR → escriba el espesor → sale la pieza en 3D.\n"
                + "3. Gire con las barras (abajo y a la derecha). Toque la cara de arriba → «Boceto en esta cara».\n"
                + "4. CIRCLE → centro → diámetro (3/8 = pulgadas).\n"
                + "5. Toque las dos cotas suaves al borde y escriba la distancia: queda amarrado.\n"
                + "6. FINALIZAR → profundidad o PASANTE.\n\n"
                + "ENTER = dar una medida. FINALIZAR = terminar el boceto.\n"
                + "ALEX (en el teclado) = verde titilando, le pregunta cada paso. Para callarlo: diga «cerrar» o toque ALEX otra vez.\n"
                + "Puntos por voz: «cero cero», «centro», «midpoint», «endpoint», «cuadrante», «libre».\n"
                + "Ayudas ▾ = prender o apagar END, MID, CEN, QUA, 0,0 y ORTHO. ESC (abajo o en el teclado) = soltar el comando.\n"
                + "Cotas ▾ = todas las cotas de AutoCAD; toque el número para cambiar la medida. Lo amarrado no se mueve solo: se mueve cambiando su cota. Cada línea muestra largo y ∠ángulo: toque cualquiera de los dos para cambiarlo.\n"
                + "Modificar ▾ = MOVE, COPY, ROTATE, MIRROR, ERASE, OFFSET, TRIM, EXTEND, REGION, UNION, SUBTRACT, INTERSECT y el doctor 🩺. Ayudas ▾ → UCS… = el 0,0 donde quiera.\n"
                + "COPY y MOVE: ponga el cuadrito sobre el objeto, espere el temblorcito (lo agarró), arrástrelo y suelte; vuelve el cuadrito para otro. ESC termina.\n"
                + "OTRACK (en Ayudas ▾): pase cerca de una punta, centro o mitad (sale una crucecita); al correrse sale la línea punteada alineada con ese punto.\n"
                + "Para cambiar una medida: toque la figura o su número; el cajetín sale ahí mismo. Lo que toca el 0,0 queda quieto.\n"
                + "En 3D: 📄 PLANO = hoja carta con todas las cotas en negro, para guardar en PDF. ☰ → ⚖ Material y peso.\n"
                + "Cotas ▾ → ⊥ Restricciones: horizontal, vertical, paralela, perpendicular, igual, coincidente (como Inventor).\n"
                + "Alex: diga «abre la casa», «techo», «tubería», «horizontal», «paralela», «plano», «montaje»…\n"
                + "Videos para aprender: ☰ → ▶ Aprender.");
    }

    private void menuPuntos() {
        boolean fb = pref.getBoolean("fondoBlanco", false), son = pref.getBoolean("recSonido", false);
        lista("⋮ " + VERSION, new String[]{"Alex 2 · opacidad", "Alex 2 · tamaño (S / M / L)", "Alex 2 · moverlo de sitio",
                fb ? "Fondo negro" : "Fondo blanco", son ? "🔊 Video con sonido (toque para quitar)" : "🔇 Video sin sonido (toque para poner)",
                "📷  Pantallazo"}, i -> {
            switch (i) {
                case 0: opacidad(); break;
                case 1: lista("Tamaño de Alex", new String[]{"S · pequeño", "M · mediano", "L · grande"}, k -> {
                    float t = k == 0 ? 1f : k == 1 ? 1.35f : 1.7f;
                    alex.vista.tam = t; pref.edit().putFloat("alexTam", t).apply(); alex.vista.invalidate();
                }); break;
                case 2: alex.vista.moviendo = true; alex.vista.visible(true); break;
                case 3: { boolean n = !fb; pref.edit().putBoolean("fondoBlanco", n).apply(); v2.fondoBlanco = n; v3.fondoBlanco = n; v2.invalidate(); v3.invalidate(); break; }
                case 4: pref.edit().putBoolean("recSonido", !son).apply(); aviso(!son ? "🔊 Los próximos videos llevan sonido" : "🔇 Los próximos videos van sin sonido"); break;
                case 5: foto(); break;
            }
        });
    }

    private void opacidad() {
        SeekBar sb = new SeekBar(this);
        sb.setMax(90);
        sb.setProgress((int) (alex.vista.opacidad * 100) - 10);
        sb.setPadding((int) (24 * dp), (int) (24 * dp), (int) (24 * dp), (int) (24 * dp));
        boolean estaba = alex.vista.ver;
        alex.vista.visible(true);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { alex.vista.opacidad = (p + 10) / 100f; alex.vista.invalidate(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        new AlertDialog.Builder(this).setTitle("Opacidad de Alex").setView(sb)
                .setPositiveButton("Listo", (d, w) -> pref.edit().putFloat("alexOp", alex.vista.opacidad).apply())
                .setOnDismissListener(d -> { if (!estaba && !alex.activo) alex.vista.visible(false); })
                .show();
    }

    // ==================================================================
    //  grabar (pantalla completa) y pantallazo
    // ==================================================================

    private void grabar() {
        if (Grabadora.grabando) { Grabadora.detener(this); h.postDelayed(this::pintarRec, 800); return; }
        Grabadora.conSonido = pref.getBoolean("recSonido", false);
        if (Grabadora.conSonido && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 10);
            aviso("Permita el micrófono y toque REC otra vez");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9);
        try {
            android.media.projection.MediaProjectionManager mpm = (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            Intent i;
            if (Build.VERSION.SDK_INT >= 34)   // ya escogida la pantalla completa: solo tocar «Iniciar»
                i = mpm.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay());
            else i = mpm.createScreenCaptureIntent();
            startActivityForResult(i, GRABAR);
        } catch (Exception e) { aviso("Este celular no deja grabar la pantalla"); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != GRABAR) return;
        if (res != RESULT_OK || data == null) { aviso("No se empezó a grabar"); return; }
        Grabadora.codigo = res;
        Grabadora.permiso = data;
        Grabadora.alTerminar = (u, nom, bytes) -> runOnUiThread(() -> {
            pintarRec();
            aviso("✔ Video en Descargas/MiBarra/ChpWork · " + (bytes / 1024) + " KB");
        });
        startForegroundService(new Intent(this, Grabadora.class));
        reloj();
    }

    private void reloj() {
        pintarRec();
        h.postDelayed(() -> { if (Grabadora.grabando || System.currentTimeMillis() - Grabadora.inicio < 4000) reloj(); else pintarRec(); }, 1000);
    }

    private void pintarRec() {
        if (btnRec == null) return;
        if (Grabadora.grabando) {
            long s = (System.currentTimeMillis() - Grabadora.inicio) / 1000;
            btnRec.setText("⏹ " + s / 60 + ":" + String.format(Locale.US, "%02d", s % 60));
        } else btnRec.setText("REC");
    }

    private void foto() {
        try {
            View v = getWindow().getDecorView().getRootView();
            Bitmap bm = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(bm));
            String nom = "ChpWork_foto_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + ".png";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nom);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork/Fotos");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { bm.compress(Bitmap.CompressFormat.PNG, 100, o); }
            bm.recycle();
            aviso("✔ Pantallazo en Descargas/MiBarra/ChpWork/Fotos");
        } catch (Exception e) { aviso("No se pudo tomar el pantallazo"); }
    }

    // ==================================================================
    //  letras (solo para nombres)
    // ==================================================================

    private void letras() {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setText(tec.linea.buf.toString());
        new AlertDialog.Builder(this).setTitle("Escribir con letras").setView(et)
                .setPositiveButton("Listo", (d, w) -> tec.linea.ponerTexto(et.getText().toString()))
                .setNegativeButton("Cancelar", null).show();
    }
}
