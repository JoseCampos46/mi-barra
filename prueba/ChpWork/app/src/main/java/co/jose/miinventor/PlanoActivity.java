package co.jose.miinventor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Completo;
import co.jose.chpdxf.Curva;
import co.jose.chpdxf.Dibujo;
import co.jose.chpdxf.Grupo;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.Trazo;

/** v10 · El PLANO: el AutoCAD de Chepe. 2D, paramétrico, con cuadro de operaciones, INSERT por nombre y Alex. */
public class PlanoActivity extends Activity implements VistaPlan2.Oyente {
    static Plan2 pendiente; static String avisoPendiente;   // lo que manda el visor de DXF

    private static final int AZUL = 0xFF0D47A1, VERDE = 0xFF2E7D32, MIC = 31;
    private static final String[] TABS = {"Dibujar", "Modificar", "Cotas", "Amarres", "Bloques", "Capas"};
    private static final String[][] BOT = {
            {"LINE", "PLINE", "RECTANG", "CIRCLE", "ARC", "TEXT", "LEADER", "HATCH", "Vidrio", "INSERT"},
            {"Ventana", "MOVE", "COPY", "ERASE", "TRIM", "EXTEND", "OFFSET", "ROTATE", "MIRROR", "FILLET", "CHAMFER", "STRETCH", "SCALE", "ARRAY", "JOIN", "EXPLODE"},
            {"Acotar", "Pedazo", "Ángulo", "Radio", "Diámetro", "DIST", "AREA"},
            {"Separar", "Centrar", "Paralela", "Perpend.", "Horizontal", "Vertical", "Colineal", "Tangente", "Concéntr.", "Unidas", "Igual", "Simétrica", "Suave", "Fija", "Auto"},
            {"INSERT", "Modificar", "Color", "Vidrio", "EXPLODE", "Librería"},
            {"LAYER", "Color", "MATCHPROP"}};
    private static final String[] AMARRES = {"Paralela", "Perpend.", "Horizontal", "Vertical", "Colineal", "Tangente", "Concéntr.", "Unidas", "Igual", "Simétrica", "Suave", "Fija"};

    private float d; private SharedPreferences pr; private final Handler h = new Handler(Looper.getMainLooper());
    private VistaPlan2 v; private NTeclado tec; private Alex2 alex; private TextView titulo, msg, btnFin; private LinearLayout tabs, iconos, filaIco, panel, panelCuerpo, filaAcc; private TextView panelTit, btnOrto; private FrameLayout hoja; private ScrollView panelSc; private View pregunta;
    private LibreriaDxf lib;
    private int tab = 0; private String cmd = ""; private int panelEnt = -1; private boolean panelLista;
    private final List<Plan2.Ref> refs = new ArrayList<>(); private final List<double[]> toques = new ArrayList<>();
    private DoubleConsumer pido; private Runnable vacio;
    private final ArrayDeque<Plan2> atras = new ArrayDeque<>(), adelante = new ArrayDeque<>();
    private Plan2.Ent ultima, primera; private double[] fin2, marcoVen; private int sigPl, comoAch; private double pasoAch; private double[] ini; private double ancho;           // LINE y RECTANG
    private Montaje poner; private String ponerNombre = ""; private double[] ultVidrio;    // INSERT y Vidrio
    private double ultSep = 0.2, ultOff = 20; private IntConsumer opciones; private int nOpciones; private boolean sucio;
    // Modificar: el plano grande espera mientras se cambia el perfil
    private Plan2 afuera; private String refNueva; private Bloque molde; private int idModif; private boolean sucioAfuera; private final List<Plan2> atrasAfuera = new ArrayList<>(); private String insertarLuego;

    // ==================================================================
    //  pantalla
    // ==================================================================

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); d = getResources().getDisplayMetrics().density; pr = getSharedPreferences("plano", MODE_PRIVATE); getWindow().setStatusBarColor(AZUL); lib = new LibreriaDxf(this, pr); ultSep = pr.getFloat("sep", 0.2f);
        LinearLayout raiz = new LinearLayout(this); raiz.setOrientation(LinearLayout.VERTICAL); raiz.setBackgroundColor(Color.WHITE); setContentView(raiz);
        LinearLayout ca = new LinearLayout(this); ca.setGravity(Gravity.CENTER_VERTICAL); ca.setBackgroundColor(AZUL); raiz.addView(ca, new LinearLayout.LayoutParams(-1, dp(46)));
        TextView me = t("☰", 23, Color.WHITE, true); me.setGravity(Gravity.CENTER); me.setContentDescription("Menú"); me.setOnClickListener(q -> menu()); ca.addView(me, new LinearLayout.LayoutParams(dp(50), -1));
        titulo = t("Plano", 18, Color.WHITE, true); titulo.setSingleLine(true); titulo.setEllipsize(android.text.TextUtils.TruncateAt.END); ca.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ve = t(NucleoActivity.VERSION, 14, Color.BLACK, true); ve.setPadding(dp(7), dp(1), dp(7), dp(1)); ve.setBackground(caja(Color.WHITE, 0, 6)); ca.addView(ve);
        TextView x = t("✕", 21, Color.WHITE, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Cerrar"); x.setOnClickListener(q -> cerrar()); ca.addView(x, new LinearLayout.LayoutParams(dp(50), -1));
        msg = t("", 15.5f, Color.BLACK, true); msg.setBackgroundColor(0xFFDFF0DF); msg.setPadding(dp(12), dp(5), dp(12), dp(5)); msg.setGravity(Gravity.CENTER_VERTICAL); msg.setMaxLines(2); raiz.addView(msg, new LinearLayout.LayoutParams(-1, dp(50))); raiz.addView(linea());

        hoja = new FrameLayout(this); v = new VistaPlan2(this); v.oy = this; v.setContentDescription("Hoja del plano"); hoja.addView(v, new FrameLayout.LayoutParams(-1, -1));
        alex = new Alex2(this, new Alex2.Oyente() { @Override public void oir(String s) { voz(s); } @Override public void estado(boolean a) { tec.alex(a); } });
        SharedPreferences al = getPreferences(MODE_PRIVATE); alex.vista.fx = al.getFloat("alexX", 0.97f); alex.vista.fy = al.getFloat("alexY", 0.06f); hoja.addView(alex.vista, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(hoja, new LinearLayout.LayoutParams(-1, 0, 1));

        // el cuadro de operaciones
        panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setBackgroundColor(Color.WHITE); panel.setPadding(dp(8), dp(4), dp(8), dp(4)); panel.setVisibility(View.GONE);
        LinearLayout pc = new LinearLayout(this); pc.setGravity(Gravity.CENTER_VERTICAL); pc.setBackgroundColor(AZUL); panelTit = t("", 16, Color.WHITE, true); panelTit.setPadding(dp(10), 0, 0, 0); pc.addView(panelTit, new LinearLayout.LayoutParams(0, dp(34), 1)); panelTit.setGravity(Gravity.CENTER_VERTICAL);
        TextView px = t("▼ Cerrar", 14, Color.WHITE, true); px.setGravity(Gravity.CENTER); px.setPadding(dp(14), 0, dp(14), 0); px.setContentDescription("Cerrar el cuadro"); px.setOnClickListener(q -> soltar()); pc.addView(px, new LinearLayout.LayoutParams(-2, dp(34))); panel.addView(pc);
        panelSc = new ScrollView(this) { @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(Math.round(PlanoActivity.this.getResources().getDisplayMetrics().heightPixels * 0.40f), MeasureSpec.AT_MOST)); } }; panelCuerpo = new LinearLayout(this); panelCuerpo.setOrientation(LinearLayout.VERTICAL); panelSc.addView(panelCuerpo); panel.addView(panelSc); raiz.addView(panel);

        tec = new NTeclado(this); tec.setBackgroundColor(0xFFF2F4F7); raiz.addView(tec);
        tec.oyente = new NTeclado.Oyente() { @Override public void enter(String s) { entra(s.trim()); } @Override public void alex() { teclaAlex(); } @Override public void abc() { letras(""); } @Override public void chip(String c) { ficha(c); } @Override public void esc() { reposo("Cancelado"); } };

        tabs = new LinearLayout(this); tabs.setPadding(dp(4), dp(3), dp(4), 0); raiz.addView(tabs);
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); filaIco = new LinearLayout(this); filaIco.setPadding(dp(2), 0, dp(2), 0); hs.addView(filaIco); iconos = new LinearLayout(this); iconos.addView(hs, new LinearLayout.LayoutParams(-1, dp(58))); raiz.addView(iconos); raiz.addView(linea());
        filaAcc = new LinearLayout(this); filaAcc.setPadding(dp(3), dp(3), dp(3), dp(3)); raiz.addView(filaAcc);
        accion("↶", "Deshacer", 0xFF6E46C8, 1, this::deshacer); accion("↷", "Rehacer", 0xFF6E46C8, 1, this::rehacer); accion("⛶", "Todo", 0xFF1E64D2, 0.9f, () -> { if (v.lejos) v.todoTodo = !v.todoTodo; v.todo(); }); btnOrto = accion("∟", "ORTHO", 0xFF546E7A, 0.9f, this::orto); accion("☰", "Operac.", 0xFF1565C0, 1, this::operaciones); btnFin = accion("✔", "FINALIZAR", VERDE, 1.35f, this::finalizar);
        pintarTabs();
        for (String s : pr.getString("imanes", "END,MID,CEN,INT,PER,QUA").split(",")) v.imanes.add(s); v.imanes.retainAll(new HashSet<>(java.util.Arrays.asList(pr.getString("imanes", "END,MID,CEN,INT,PER,QUA").split(",")))); v.orto = pr.getBoolean("orto", false); v.verAmarres = pr.getBoolean("verAm", true); v.conFondo = pr.getBoolean("fondo", false); pintarOrto();
        v.fondo(pr.getInt("fondoColor", Color.BLACK)); recuperar(); v.post(() -> v.todo()); reposo(null); recibir();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); recibir(); }
    @Override protected void onPause() { super.onPause(); alex.apagar(); recordar(); }
    @Override protected void onDestroy() { alex.liberar(); h.removeCallbacksAndMessages(null); super.onDestroy(); }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (pregunta != null) { quitarPregunta(); return; } if (tec.tecladoVisible()) { tec.mostrarTeclas(false); return; } if (!cmd.isEmpty() || panel.getVisibility() == View.VISIBLE || pido != null) { reposo(null); return; } if (afuera != null) { salirPerfil(); return; } moveTaskToBack(true); }

    private void recibir() {
        Plan2 n = pendiente; if (n == null) return; pendiente = null;
        if (v.p.vacio() || !sucio) { abrirPlan(n, false); return; }
        preguntar("Tiene otro plano sin guardar", new String[]{"Guardarlo y abrir el nuevo", "Abrir el nuevo sin guardar", "Seguir con el que estaba"}, i -> { if (i == 0) guardar(() -> abrirPlan(n, false)); else if (i == 1) abrirPlan(n, false); });
    }
    private void abrirPlan(Plan2 n, boolean su) { if (afuera != null) { afuera = null; btnFin.setText("✔\nFINALIZAR"); } v.p = n; atras.clear(); adelante.clear(); sucio = su; v.elegida = -1; v.sel.clear(); v.todoTodo = false; v.cambio(); v.post(() -> v.todo()); reposo(null); if (avisoPendiente != null) { aviso(avisoPendiente); avisoPendiente = null; } recordar(); }

    private void pintarTitulo() { titulo.setText(afuera != null ? "Modificando " + refNueva : "Plano" + (v.p.nombre.isEmpty() ? "" : " · " + v.p.nombre) + (sucio ? " *" : "")); }

    private void pintarTabs() {
        tabs.removeAllViews(); for (int i = 0; i < TABS.length; i++) { int k = i; TextView b = t(TABS[i], 12.5f, i == tab ? Color.WHITE : Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setSingleLine(true); b.setBackground(caja(i == tab ? AZUL : 0xFFE3EEFB, i == tab ? 0 : 0xFF90A4AE, 7)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(32), TABS[i].length() + 2.5f); p.setMargins(dp(1.5f), 0, dp(1.5f), 0); tabs.addView(b, p); b.setOnClickListener(q -> { tab = k; pintarTabs(); }); }
        filaIco.removeAllViews(); for (String s : BOT[tab]) { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER); b.setPadding(dp(2), dp(3), dp(2), dp(3)); b.setContentDescription(s); boolean on = s.equals(cmd); if (on) b.setBackground(caja(0xFFFFE9A8, Color.BLACK, 8)); b.addView(new Icono(this, s), new LinearLayout.LayoutParams(dp(28), dp(28))); TextView n = t(s, 12, Color.BLACK, true); n.setGravity(Gravity.CENTER); n.setSingleLine(true); b.addView(n, new LinearLayout.LayoutParams(-2, -2)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -1); p.setMargins(dp(1), dp(3), dp(1), dp(3)); b.setMinimumWidth(dp(BOT[tab].length > 7 ? 58 : 46)); filaIco.addView(b, p); b.setOnClickListener(q -> empezar(s)); }
    }

    /** Los dibujitos de los botones. */
    private final class Icono extends View {
        private final String s; private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icono(Context c, String s) { super(c); this.s = s; }
        private void l(Canvas c, float... p) { float k = getWidth() / 30f; for (int i = 0; i + 3 < p.length; i += 2) c.drawLine(p[i] * k, p[i + 1] * k, p[i + 2] * k, p[i + 3] * k, q); }
        @Override protected void onDraw(Canvas c) {
            float k = getWidth() / 30f; q.setColor(Color.BLACK); for (int i = 0; i < AMARRES.length; i++) if (AMARRES[i].equals(s)) { v.simbolo(c, i, 15 * k, 15 * k, 10 * k, Color.BLACK, 2.4f * k); return; }
            if (s.equals("Centrar")) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(2.4f * k); c.drawRect(2 * k, 6 * k, 9 * k, 24 * k, q); c.drawRect(21 * k, 6 * k, 28 * k, 24 * k, q); q.setColor(0xFFD32F2F); l(c, 15, 2, 15, 28); return; } if (s.equals("Separar")) { v.simbolo(c, Plan2.GAP, 15 * k, 15 * k, 10 * k, Color.BLACK, 2.6f * k); return; }
            q.setColor(Color.BLACK); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(2.4f * k); q.setStrokeCap(Paint.Cap.ROUND);
            switch (s) {
                case "LINE": l(c, 5, 25, 25, 5); break;
                case "RECTANG": c.drawRect(4 * k, 8 * k, 26 * k, 22 * k, q); break;
                case "CIRCLE": c.drawCircle(15 * k, 15 * k, 10 * k, q); break;
                case "ARC": c.drawArc(4 * k, 7 * k, 26 * k, 29 * k, 180, 180, false, q); break;
                case "TEXT": q.setStyle(Paint.Style.FILL); q.setTypeface(Typeface.DEFAULT_BOLD); q.setTextAlign(Paint.Align.CENTER); q.setTextSize(26 * k); c.drawText("A", 15 * k, 24 * k, q); break;
                case "Vidrio": q.setStyle(Paint.Style.FILL); q.setColor(0xFFBFE0F2); c.drawRect(8 * k, 4 * k, 14 * k, 26 * k, q); c.drawRect(16 * k, 4 * k, 22 * k, 26 * k, q); q.setStyle(Paint.Style.STROKE); q.setColor(Color.BLACK); q.setStrokeWidth(2 * k); c.drawRect(8 * k, 4 * k, 14 * k, 26 * k, q); c.drawRect(16 * k, 4 * k, 22 * k, 26 * k, q); break;
                case "INSERT": c.drawRect(4 * k, 12 * k, 26 * k, 26 * k, q); l(c, 15, 2, 15, 19); l(c, 10, 14, 15, 19, 20, 14); break;
                case "MOVE": l(c, 15, 3, 15, 27); l(c, 3, 15, 27, 15); l(c, 11, 7, 15, 3, 19, 7); l(c, 11, 23, 15, 27, 19, 23); l(c, 7, 11, 3, 15, 7, 19); l(c, 23, 11, 27, 15, 23, 19); break;
                case "COPY": c.drawRect(4 * k, 4 * k, 18 * k, 18 * k, q); c.drawRect(12 * k, 12 * k, 26 * k, 26 * k, q); break;
                case "ROTATE": c.drawArc(5 * k, 5 * k, 25 * k, 25 * k, -30, 300, false, q); l(c, 24, 3, 23.7f, 10, 17, 9); break;
                case "MIRROR": l(c, 15, 3, 15, 27); l(c, 11, 8, 3, 22, 11, 22, 11, 8); l(c, 19, 8, 27, 22, 19, 22, 19, 8); break;
                case "OFFSET": l(c, 8, 4, 8, 26); l(c, 18, 4, 18, 26); q.setColor(0xFFD32F2F); l(c, 11, 15, 15, 15); break;
                case "TRIM": l(c, 15, 3, 15, 27); l(c, 3, 15, 11, 15); q.setColor(0xFFD32F2F); l(c, 19, 11, 27, 19); l(c, 27, 11, 19, 19); break;
                case "EXTEND": l(c, 25, 3, 25, 27); l(c, 3, 15, 12, 15); q.setColor(0xFFD32F2F); l(c, 12, 15, 22, 15); l(c, 18, 11, 22, 15, 18, 19); break;
                case "ERASE": l(c, 6, 6, 24, 24); l(c, 24, 6, 6, 24); break;
                case "EXPLODE": l(c, 4, 4, 12, 4); l(c, 4, 4, 4, 12); l(c, 26, 26, 18, 26); l(c, 26, 26, 26, 18); l(c, 18, 4, 26, 4, 26, 12); l(c, 4, 18, 4, 26, 12, 26); break;
                case "Acotar": case "Pedazo": l(c, 4, 6, 4, 24); l(c, 26, 6, 26, 24); l(c, 4, 15, 26, 15); l(c, 8, 11, 4, 15, 8, 19); l(c, 22, 11, 26, 15, 22, 19); if (s.equals("Pedazo")) l(c, 15, 10, 15, 20); break;
                case "Ángulo": l(c, 26, 25, 4, 25, 20, 5); c.drawArc(-8 * k, 13 * k, 16 * k, 37 * k, -51, 51, false, q); break;
                case "Radio": c.drawCircle(15 * k, 15 * k, 11 * k, q); l(c, 15, 15, 23, 7); break;
                case "Diámetro": c.drawCircle(15 * k, 15 * k, 10 * k, q); l(c, 5, 25, 25, 5); break;
                case "Modificar": l(c, 5, 25, 7, 18, 20, 5, 25, 10, 12, 23, 5, 25); break;
                case "Color": q.setStyle(Paint.Style.FILL); int[] z = {0xFFCFE8CF, 0xFFCFE0F5, 0xFFFAF0B4, 0xFFF6D3D8}; for (int i = 0; i < 4; i++) { q.setColor(z[i]); c.drawRect((4 + 11 * (i % 2)) * k, (4 + 11 * (i / 2)) * k, (15 + 11 * (i % 2)) * k, (15 + 11 * (i / 2)) * k, q); } q.setStyle(Paint.Style.STROKE); q.setColor(Color.BLACK); c.drawRect(4 * k, 4 * k, 26 * k, 26 * k, q); break;
                case "PLINE": l(c, 3, 25, 9, 8, 18, 18, 27, 5); break;
                case "LEADER": l(c, 5, 25, 16, 11, 27, 11); l(c, 5, 25, 6, 17); l(c, 5, 25, 13, 23); break;
                case "HATCH": c.drawRect(4 * k, 4 * k, 26 * k, 26 * k, q); q.setStrokeWidth(1.5f * k); l(c, 4, 14, 14, 4); l(c, 4, 24, 24, 4); l(c, 8, 26, 26, 8); l(c, 18, 26, 26, 18); break;
                case "Ventana": q.setPathEffect(new android.graphics.DashPathEffect(new float[]{4 * k, 3 * k}, 0)); c.drawRect(3 * k, 5 * k, 27 * k, 25 * k, q); q.setPathEffect(null); l(c, 10, 15, 20, 15); l(c, 15, 10, 15, 20); break;
                case "FILLET": l(c, 5, 27, 5, 17); l(c, 17, 5, 27, 5); c.drawArc(5 * k, 5 * k, 29 * k, 29 * k, 180, 90, false, q); break;
                case "CHAMFER": l(c, 5, 27, 5, 16, 16, 5, 27, 5); break;
                case "STRETCH": c.drawRect(3 * k, 9 * k, 15 * k, 21 * k, q); l(c, 17, 15, 27, 15); l(c, 23, 11, 27, 15, 23, 19); break;
                case "SCALE": c.drawRect(4 * k, 16 * k, 14 * k, 26 * k, q); l(c, 4, 12, 4, 4, 26, 4, 26, 26, 18, 26); l(c, 15, 15, 22, 8); break;
                case "ARRAY": for (int i = 0; i < 9; i++) c.drawRect((3 + 9 * (i % 3)) * k, (3 + 9 * (i / 3)) * k, (9 + 9 * (i % 3)) * k, (9 + 9 * (i / 3)) * k, q); break;
                case "JOIN": l(c, 3, 22, 13, 12); l(c, 17, 12, 27, 22); q.setColor(0xFFD32F2F); l(c, 13, 12, 17, 12); break;
                case "DIST": l(c, 5, 25, 25, 5); q.setStyle(Paint.Style.FILL); c.drawCircle(5 * k, 25 * k, 3.4f * k, q); c.drawCircle(25 * k, 5 * k, 3.4f * k, q); break;
                case "AREA": q.setStyle(Paint.Style.FILL); q.setColor(0xFFBFE0F2); c.drawRect(4 * k, 7 * k, 26 * k, 23 * k, q); q.setStyle(Paint.Style.STROKE); q.setColor(Color.BLACK); c.drawRect(4 * k, 7 * k, 26 * k, 23 * k, q); break;
                case "LAYER": l(c, 15, 4, 27, 10, 15, 16, 3, 10, 15, 4); l(c, 3, 15, 15, 21, 27, 15); l(c, 3, 20, 15, 26, 27, 20); break;
                case "MATCHPROP": l(c, 6, 24, 16, 14); l(c, 13, 6, 24, 17); l(c, 17, 4, 26, 13); l(c, 13, 6, 17, 4); l(c, 24, 17, 26, 13); break;
                case "Librería": l(c, 3, 8, 12, 8, 15, 12, 27, 12, 27, 25, 3, 25, 3, 8); break;
                case "Auto": q.setStyle(Paint.Style.FILL); q.setTypeface(Typeface.DEFAULT_BOLD); q.setTextAlign(Paint.Align.CENTER); q.setTextSize(23 * k); c.drawText("⚡", 15 * k, 23 * k, q); break;
                default: break;
            }
        }
    }

    private TextView accion(String ic, String n, int col, float peso, Runnable r) { TextView b = t(ic + "\n" + n, 12, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setMaxLines(2); b.setBackground(caja(col, 0, 8)); b.setContentDescription(n); b.setOnClickListener(q -> r.run()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), peso); p.setMargins(dp(2), 0, dp(2), 0); filaAcc.addView(b, p); return b; }
    private void orto() { v.orto = !v.orto; pr.edit().putBoolean("orto", v.orto).apply(); pintarOrto(); aviso(v.orto ? "ORTHO encendido: todo sale derecho" : "ORTHO apagado: libre"); }
    private void pintarOrto() { btnOrto.setBackground(caja(v.orto ? 0xFFEF6C00 : 0xFF546E7A, 0, 8)); }

    // ==================================================================
    //  mensajes y preguntas
    // ==================================================================

    private void di(String s) { msg.setText(s); tec.linea.ponerAviso(s); if (alex.activo) alex.vista.decir(s.length() > 46 ? s.substring(0, 44) + "…" : s); }
    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private void falla(String s) { msg.setText("✋ " + s); if (alex.activo) alex.vista.decir("No se pudo"); msg.setBackgroundColor(0xFFFFE0B2); h.postDelayed(() -> msg.setBackgroundColor(0xFFDFF0DF), 2600); }

    /** Pide un número en la línea de comandos. ahora = lo que mide hoy (o NaN). */
    private void pedir(String que, double ahora, DoubleConsumer f, Runnable sinNada) { pido = f; vacio = sinNada; tec.linea.limpiar(); tec.mostrarTeclas(true); tabs.setVisibility(View.GONE); iconos.setVisibility(View.GONE); panelSc.setVisibility(View.GONE); di(que + (Double.isNaN(ahora) ? "" : " · ahora " + Plan2.num2(ahora))); }
    private void finPedir() { pido = null; vacio = null; tec.linea.limpiar(); tec.mostrarTeclas(false); panelSc.setVisibility(View.VISIBLE); if (panel.getVisibility() != View.VISIBLE) { tabs.setVisibility(View.VISIBLE); iconos.setVisibility(View.VISIBLE); } }

    /** Aviso con opciones 1, 2, 3: las toca o las dice. */
    private void preguntar(String tit, String[] op, IntConsumer f) {
        quitarPregunta(); FrameLayout fo = new FrameLayout(this); fo.setBackgroundColor(0x55000000); fo.setClickable(true); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(12), dp(14), dp(12)); l.setBackground(caja(Color.WHITE, 0xFFEF6C00, 12));
        l.addView(t(tit, 17, Color.BLACK, true)); for (int i = 0; i < op.length; i++) { int k = i; TextView b = t((i + 1) + "   " + op[i], 16, Color.BLACK, true); b.setPadding(dp(12), dp(11), dp(12), dp(11)); b.setBackground(caja(0xFFFFF3D1, Color.BLACK, 8)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(7); l.addView(b, p); b.setOnClickListener(q -> { quitarPregunta(); f.accept(k); }); }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); p.setMargins(dp(20), 0, dp(20), 0); fo.addView(l, p); hoja.addView(fo, new FrameLayout.LayoutParams(-1, -1)); pregunta = fo; opciones = f; nOpciones = op.length; if (alex.activo) alex.vista.decir("Diga 1 a " + op.length);
    }
    private void quitarPregunta() { if (pregunta != null) hoja.removeView(pregunta); pregunta = null; opciones = null; v.rojas.clear(); v.rojosAm.clear(); v.invalidate(); }

    // ==================================================================
    //  deshacer
    // ==================================================================

    private Plan2 foto() { return v.p.copia(); }
    /** Cierra un cambio que salió bien. antes = cómo estaba. */
    private void hecho(Plan2 antes) { atras.push(antes); if (atras.size() > (v.p.ents.size() > 3000 ? 20 : 60)) atras.removeLast(); adelante.clear(); sucio = true; pinta(); h.removeCallbacks(grabar); h.postDelayed(grabar, 1500); }
    private void pinta() { v.cambio(); pintarTitulo(); if (panel.getVisibility() == View.VISIBLE) { if (panelLista) operaciones(); else if (v.p.ents.containsKey(panelEnt)) cuadro(panelEnt); else soltar(); } }
    private final Runnable grabar = this::recordar;
    private void deshacer() { if (atras.isEmpty()) { aviso("No hay más para deshacer"); return; } adelante.push(foto()); v.p.poner(atras.pop()); sucio = true; limpiarComando(); if (!v.p.ents.containsKey(v.elegida)) v.elegida = -1; pinta(); reposo("Deshecho"); }
    private void rehacer() { if (adelante.isEmpty()) { aviso("No hay más para rehacer"); return; } atras.push(foto()); v.p.poner(adelante.pop()); sucio = true; limpiarComando(); pinta(); reposo("Rehecho"); }

    // ==================================================================
    //  comandos
    // ==================================================================

    private void limpiarComando() { refs.clear(); toques.clear(); v.cuadros.clear(); v.puntos.clear(); v.base = null; v.goma = -1; v.fantasma = null; v.luces.clear(); v.amElegido = null; ultima = primera = null; ini = null; fin2 = null; poner = null; finPedir(); tec.chips(); }
    private boolean conservar;   // la selección sigue viva para el próximo comando
    private void reposo(String s) { cmd = ""; if (!conservar) v.sel.clear(); limpiarComando(); v.modo = VistaPlan2.LIBRE; if (panel.getVisibility() != View.VISIBLE || panelLista) v.elegida = -1; pintarTabs(); if (panel.getVisibility() == View.VISIBLE) soltar(); di((s == null ? "" : s + ". ") + (afuera != null ? "Cambie el perfil y toque GUARDAR" : v.p.vacio() ? "Plano nuevo: escoja un botón para empezar" : !v.sel.isEmpty() ? "Hay " + v.sel.size() + " escogidas: toque MOVE, COPY, ERASE…" : "Toque una pieza, o escoja un botón")); pintarTitulo(); v.invalidate(); }

    private static final String[][] ALIAS = {{"LINE", "l", "line", "linea"}, {"RECTANG", "rec", "rectang", "rectangle", "rectangulo"}, {"CIRCLE", "c", "circle", "circulo"}, {"ARC", "a", "arc", "arco"}, {"TEXT", "t", "text", "texto", "mtext"}, {"Vidrio", "glass", "vidrio"}, {"INSERT", "i", "insert", "insertar", "inserte", "inserta"}, {"MOVE", "m", "move", "mover"}, {"COPY", "co", "cp", "copy", "copiar"}, {"ROTATE", "ro", "rotate", "rotar", "girar"}, {"MIRROR", "mi", "mirror", "espejo"}, {"OFFSET", "o", "offset", "equidistante"}, {"TRIM", "tr", "trim", "cortar", "recortar"}, {"EXTEND", "ex", "extend", "alargar"}, {"ERASE", "e", "erase", "borrar", "delete"}, {"EXPLODE", "x", "explode", "explotar"}, {"Acotar", "dim", "d", "dli", "dal", "dimlinear", "acotar", "cota"}, {"Ángulo", "dan", "angulo"}, {"Radio", "dra", "radio"}, {"Diámetro", "ddi", "diametro"}, {"Separar", "gap", "separar", "separe"}, {"Centrar", "center", "centrar", "centre"}, {"Modificar", "bedit", "be", "modificar"}, {"Auto", "auto"}, {"Color", "color"}, {"PLINE", "pl", "pline", "polilinea"}, {"LEADER", "le", "leader", "flecha"}, {"HATCH", "h", "bh", "hatch", "achurar", "achurado"}, {"Ventana", "w", "select", "ventana", "seleccionar"}, {"FILLET", "f", "fillet", "redondear"}, {"CHAMFER", "cha", "chamfer", "chaflan"}, {"STRETCH", "s", "stretch", "estirar"}, {"SCALE", "sc", "scale", "escala", "escalar"}, {"ARRAY", "ar", "array", "repetir"}, {"JOIN", "j", "join", "juntar"}, {"DIST", "di", "dist", "distancia"}, {"AREA", "aa", "area"}, {"LAYER", "la", "layer", "capas"}, {"MATCHPROP", "ma", "matchprop", "igualar"}};

    private void empezar(String s) {
        if (pregunta != null) quitarPregunta(); if (s.equals(cmd) && !s.equals("INSERT") && !s.equals("Vidrio")) { reposo(null); return; } int sel = v.elegida; soltar(); limpiarComando(); cmd = s; int ns = v.sel.size(); String las = ns == 1 ? "la escogida" : "las " + ns + " escogidas"; boolean esta = false; for (String q : BOT[tab]) if (q.equals(s)) esta = true; if (!esta) for (int i = 0; i < BOT.length; i++) for (String q : BOT[i]) if (q.equals(s)) { tab = i; i = BOT.length - 1; break; } pintarTabs(); v.elegida = -1;
        switch (s) {
            case "LINE": punto("LINE · toque el primer punto (o el 0,0)", -1); break;
            case "RECTANG": punto("RECTANG · toque la primera esquina (o el 0,0)", -1); break;
            case "CIRCLE": punto("CIRCLE · toque el centro", -1); break;
            case "ARC": punto("ARC · toque donde empieza el arco", -1); break;
            case "TEXT": punto("TEXT · toque donde va el texto", -1); break;
            case "Vidrio": vidrio(); break;
            case "INSERT": pedirInsert(""); break;
            case "MOVE": case "COPY": if (ns > 0) { v.modo = VistaPlan2.AGARRAR; di(s + " · arrastre " + las + ", o tóquelas para escribir la distancia"); break; } v.modo = VistaPlan2.AGARRAR; di(s + " · toque la figura con el cuadrito y arrástrela"); break;
            case "PLINE": sigPl = 0; punto("PLINE · toque el primer punto. Queda como una sola línea seguida", -1); break;
            case "LEADER": punto("LEADER · toque lo que señala la flecha", -1); break;
            case "HATCH": preguntar("¿Qué achurado?", new String[]{"Rayas", "Cruzado", "Punteado (concreto)", "Relleno sólido"}, i -> { comoAch = i; if (i == 3) { adentro("HATCH · toque adentro de lo que va a rellenar"); return; } double ya = pr.getFloat("ach", 0); if (!(ya > 0)) { double[] c = v.p.caja(); ya = c == null ? 5 : redondo(Math.max(c[2] - c[0], c[3] - c[1]) / 60); } double z = ya; pedir("HATCH · ¿a qué distancia van las rayas?", z, q -> { if (!(q > 0)) return; pasoAch = q; pr.edit().putFloat("ach", (float) q).apply(); adentro("HATCH · toque adentro"); }, () -> { pasoAch = z; adentro("HATCH · toque adentro"); }); }); break;
            case "Ventana": v.modo = VistaPlan2.VENTANA; di("Arrastre: a la derecha coge lo de adentro; a la izquierda, también lo que toca"); break;
            case "FILLET": pedir("FILLET · ¿qué radio? (0 cierra la esquina)", pr.getFloat("radio", 10), x -> { if (x < 0) return; pr.edit().putFloat("radio", (float) x).apply(); paso("FILLET " + Plan2.num2(x) + " · toque la primera línea"); }, () -> paso("FILLET " + Plan2.num2(pr.getFloat("radio", 10)) + " · toque la primera línea")); break;
            case "CHAMFER": pedir("CHAMFER · ¿a qué distancia de la esquina?", pr.getFloat("chaf", 10), x -> { if (!(x > 0)) return; pr.edit().putFloat("chaf", (float) x).apply(); paso("CHAMFER " + Plan2.num2(x) + " · toque la primera línea"); }, () -> paso("CHAMFER " + Plan2.num2(pr.getFloat("chaf", 10)) + " · toque la primera línea")); break;
            case "STRETCH": v.sel.clear(); v.modo = VistaPlan2.VENTANA; di("STRETCH · encierre con el dedo las puntas que se van a correr"); break;
            case "SCALE": if (ns > 0) punto("SCALE · toque el punto que se queda quieto", -1); else cuadro1("SCALE · toque lo que va a agrandar o achicar"); break;
            case "ARRAY": if (ns > 0) repetir(); else cuadro1("ARRAY · toque lo que va a repetir"); break;
            case "JOIN": if (ns > 1) { Plan2 z = foto(); String q = v.p.juntar(new HashSet<>(v.sel)); if (q == null) { String f = v.p.error; reposo(null); falla(f); } else { hecho(z); reposo(q); } } else { v.sel.clear(); cuadro1("JOIN · toque la primera línea"); } break;
            case "DIST": punto("DIST · toque el primer punto", -1); break;
            case "AREA": adentro("AREA · toque adentro de una figura cerrada"); break;
            case "LAYER": capas(); break;
            case "MATCHPROP": cuadro1("MATCHPROP · toque la que tiene la capa y el color buenos"); break;
            case "ROTATE": if (ns > 0) { punto("ROTATE · toque el punto de giro", -1); break; } cuadro1("ROTATE · toque lo que va a girar"); break;
            case "MIRROR": cuadro1(ns > 0 ? "MIRROR · toque la línea que hace de espejo" : "MIRROR · toque lo que va a reflejar"); break;
            case "OFFSET": pedir("OFFSET · ¿a qué distancia?", ultOff, x -> { if (x > 0) { ultOff = x; paso("OFFSET " + Plan2.num2(ultOff) + " · toque la línea"); } }, () -> paso("OFFSET " + Plan2.num2(ultOff) + " · toque la línea")); break;
            case "TRIM": cuadro1("TRIM · toque el pedazo que va a cortar"); break;
            case "EXTEND": cuadro1("EXTEND · toque la línea cerca de la punta que va a alargar"); break;
            case "ERASE": if (ns > 0) { Set<Integer> g = new HashSet<>(v.sel); preguntar("¿Borro " + las + "?", new String[]{"Borrarlas", "No borrar nada"}, i -> { if (i == 0) { Plan2 z = foto(); v.p.borrar(g); hecho(z); reposo("Borradas. Deshacer las devuelve"); } else reposo(null); }); break; } cuadro1("ERASE · toque lo que va a borrar (pieza, cota o amarre)"); break;
            case "EXPLODE": cuadro1("EXPLODE · toque lo que va a descomponer (rectángulo, cota, bloque…)"); break;
            case "Acotar": cuadro1("Acotar · toque la línea con el cuadrito"); break;
            case "Pedazo": cuadro1("Pedazo · toque la línea que va a acotar por partes"); break;
            case "Ángulo": cuadro1("Ángulo · toque la primera línea"); break;
            case "Radio": case "Diámetro": cuadro1(s + " · toque el círculo o el arco"); break;
            case "Separar": cuadro1("Separar · toque la línea que se va a mover"); break;
            case "Centrar": cuadro1("Centrar · toque lo que va en la mitad"); break;
            case "Auto": { Plan2 a = foto(); v.p.error = ""; int n = v.p.auto(0.05); if (n > 0) hecho(a); reposo(n > 0 ? "Auto puso " + n + (n == 1 ? " amarre" : " amarres") : v.p.error.isEmpty() ? "No encontré amarres claros" : v.p.error); break; }
            case "Modificar": if (sel >= 0 && v.p.ents.containsKey(sel) && v.p.ents.get(sel).intocable()) modificar(sel); else cuadro1("Modificar · toque el perfil que quiere cambiar"); break;
            case "Color": if (ns > 0) { tintar(new HashSet<>(v.sel)); break; } if (sel >= 0 && v.p.ents.containsKey(sel) && suelta(v.p.ents.get(sel))) { tintar(java.util.Collections.singleton(sel)); break; } if (sel >= 0 && v.p.ents.containsKey(sel) && v.p.ents.get(sel).tipo == Plan2.BLO) { color(sel); } else cuadro1("Color · toque la pieza"); break;
            case "Librería": libreria(); break;
            default: { int k = amarreDe(s); if (k >= 0) cuadro1(s + " · toque " + (k == Plan2.HOR || k == Plan2.VER ? "la línea" : k == Plan2.FIJ ? "la pieza que no se debe mover" : k == Plan2.UNI || k == Plan2.SUA ? "la primera línea, cerca de la punta" : "la primera, que es la que manda")); }
        }
    }
    private static int amarreDe(String s) { for (int i = 0; i < AMARRES.length; i++) if (AMARRES[i].equals(s)) return i; return -1; }
    private static boolean suelta(Plan2.Ent e) { return e.tipo != Plan2.BLO || e.rect(); }
    private void adentro(String s) { finPedir(); punto(s, -1); }
    private static String metros(double mm2) { return mm2 >= 1e4 ? Plan2.num2(mm2 / 1e6).equals("0") ? Plan2.num2(mm2 / 100) + " cm²" : Plan2.num2(mm2 / 1e6) + " m²" : Plan2.num2(mm2) + " mm²"; }

    /** El recuadro del dedo. */
    @Override public void ventana(double x0, double y0, double x1, double y1, boolean toca) {
        Set<Integer> s = v.p.ventana(x0, y0, x1, y1, toca || cmd.equals("STRETCH")); if (s.isEmpty()) { falla("No cogió nada. Arrastre el recuadro por encima"); return; } v.sel.addAll(s);
        if (cmd.equals("STRETCH")) { marcoVen = new double[]{x0, y0, x1, y1}; punto("STRETCH · toque de dónde la coge", -1); return; } conservar = true; reposo(null); conservar = false;
    }

    /** ARRAY: en filas y columnas, o en círculo. */
    private void repetir() {
        preguntar("¿Cómo la repito?", new String[]{"En filas y columnas", "En círculo"}, i -> { if (i == 1) { punto("ARRAY · toque el centro del círculo", -1); return; } double[] c = centro(v.sel), n = new double[4]; tec.chips("1", "2", "3", "4", "5");
            pedir("ARRAY · ¿cuántas columnas (hacia la derecha)?", Double.NaN, a -> { n[0] = Math.rint(a); if (n[0] < 1 || n[0] > 500) return; pedir("ARRAY · ¿cuántas filas (hacia arriba)?", Double.NaN, b -> { n[1] = Math.rint(b); if (n[1] < 1 || n[1] > 500 || n[0] * n[1] < 2) { falla("Escriba más de una"); return; } if (n[0] * n[1] * v.sel.size() > 8000) { falla("Son demasiadas para el celular"); return; } tec.chips(); if (n[0] > 1) pedir("ARRAY · ¿cada cuánto van las columnas?", Double.NaN, x -> { n[2] = x; if (n[1] > 1) pedir("ARRAY · ¿cada cuánto van las filas?", Double.NaN, y -> { n[3] = y; filas(n); }, null); else filas(n); }, null); else pedir("ARRAY · ¿cada cuánto van las filas?", Double.NaN, y -> { n[3] = y; filas(n); }, null); }, null); }, null); });
    }
    private void filas(double[] n) { finPedir(); Set<Integer> g = new HashSet<>(v.sel); Plan2 z = foto(); for (int i = 0; i < n[0]; i++) for (int j = 0; j < n[1]; j++) if (i + j > 0) v.p.copiar(g, i * n[2], j * n[3], null); hecho(z); if (fuera(v.p.caja())) v.todo(); reposo("Quedaron " + (int) (n[0] * n[1])); }

    /** LAYER: prender, apagar, dibujar en otra, color, y pasar lo escogido. */
    private void capas() {
        Plan2 p = v.p; p.laCapa("0"); p.laCapa(p.capa); Dialog dl = new Dialog(this); dl.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(12), dp(12), dp(12), dp(12)); l.setBackgroundColor(Color.WHITE); l.addView(t("Capas", 20, Color.BLACK, true)); Set<Integer> es = new HashSet<>(v.sel);
        TextView a = t(es.isEmpty() ? "La casilla la prende o la apaga. El nombre: ahí queda dibujando. El cuadro: su color." : "Toque el nombre de la capa a donde pasan las " + es.size() + " escogidas.", 14.5f, Color.BLACK, false); a.setPadding(0, dp(3), 0, dp(8)); l.addView(a); java.util.Map<String, Integer> n = new java.util.HashMap<>(); for (Plan2.Ent e : p.ents.values()) if (e.tipo == Plan2.GRU) { boolean[] ya = new boolean[e.g.capas.length]; for (Trazo t : e.g.t) if (!ya[t.capa]) { ya[t.capa] = true; n.merge(e.g.capas[t.capa], 1, Integer::sum); } } else n.merge(e.capa, 1, Integer::sum);
        List<String> nom = new ArrayList<>(); for (String s : p.capas.keySet()) if (n.containsKey(s) || s.equals("0") || s.equals(p.capa)) nom.add(s); nom.sort(String::compareToIgnoreCase); LinearLayout li = new LinearLayout(this); li.setOrientation(LinearLayout.VERTICAL); ScrollView sc = new ScrollView(this); sc.addView(li); l.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        for (String s : nom) { int[] c = p.laCapa(s); LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(caja(s.equals(p.capa) ? 0xFFDFF0DF : Color.WHITE, 0xFFBDBDBD, 0)); TextView ch = t(c[0] == 1 ? "☑" : "☐", 23, Color.BLACK, true); ch.setGravity(Gravity.CENTER); ch.setContentDescription((c[0] == 1 ? "Apagar " : "Prender ") + s); f.addView(ch, new LinearLayout.LayoutParams(dp(46), dp(46))); ch.setOnClickListener(q -> { Plan2 z = foto(); p.apagar(s, c[0] == 0); ch.setText(c[0] == 1 ? "☑" : "☐"); hecho(z); });
            View co = new View(this); co.setBackground(caja(c[1], Color.BLACK, 3)); co.setContentDescription("Color de " + s); LinearLayout.LayoutParams pc = new LinearLayout.LayoutParams(dp(28), dp(28)); pc.rightMargin = dp(10); f.addView(co, pc); co.setOnClickListener(q -> paleta("Color de la capa " + s, false, k -> { Plan2 z = foto(); p.laCapa(s)[1] = k; co.setBackground(caja(k, Color.BLACK, 3)); hecho(z); }));
            TextView x = t(s + (s.equals(p.capa) ? "  ✎" : ""), 16.5f, Color.BLACK, true); f.addView(x, new LinearLayout.LayoutParams(0, -2, 1)); Integer m = n.get(s); f.addView(t(m == null ? "vacía" : String.valueOf(m), 14, Color.BLACK, false)); f.setPadding(0, 0, dp(10), 0); f.setContentDescription("Capa " + s); f.setOnClickListener(q -> { dl.dismiss(); if (!es.isEmpty()) { Plan2 z = foto(); p.aCapa(es, s); hecho(z); reposo("Pasaron a la capa " + s); } else { p.capa = s; if (p.laCapa(s)[0] == 0) p.apagar(s, true); v.cambio(); reposo("Ahora dibuja en la capa " + s); } }); li.addView(f); }
        LinearLayout b = new LinearLayout(this); b.setPadding(0, dp(8), 0, 0); chico(b, "＋ Nueva", AZUL, () -> { EditText et = campo(""); new AlertDialog.Builder(this).setTitle("Nombre de la capa").setView(et).setPositiveButton("Crear", (q, w) -> { String s = et.getText().toString().trim(); if (s.isEmpty()) return; p.laCapa(s); p.capa = s; dl.dismiss(); capas(); }).setNegativeButton("Cancelar", null).show(); });
        chico(b, "Todas", 0xFF37474F, () -> { Plan2 z = foto(); for (String s : new ArrayList<>(p.capas.keySet())) p.laCapa(s)[0] = 1; p.apagar("0", true); hecho(z); dl.dismiss(); capas(); }); chico(b, "Listo", VERDE, dl::dismiss); l.addView(b);
        dl.setOnDismissListener(q -> { if (cmd.equals("LAYER") && !dl.isShowing()) { conservar = !es.isEmpty(); reposo(null); conservar = false; } }); dl.setContentView(l); dl.show(); dl.getWindow().setLayout(-1, Math.min((int) (getResources().getDisplayMetrics().heightPixels * 0.85), dp(175) + nom.size() * dp(47)));
    }
    /** Los colores de AutoCAD. porCapa: también «el de su capa» (0). */
    private void paleta(String tit, boolean porCapa, IntConsumer f) {
        Dialog dl = new Dialog(this); dl.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14), dp(12), dp(14), dp(14)); l.setBackgroundColor(Color.WHITE); l.addView(t(tit, 18, Color.BLACK, true)); int[] c = {1, 2, 3, 4, 5, 6, 7, 8, 9, 30, 40, 94, 150, 200, 34}; LinearLayout g = null;
        for (int i = 0; i < c.length; i++) { if (i % 3 == 0) { g = new LinearLayout(this); l.addView(g); } int k = Completo.aci(c[i]); TextView b = t(i < 9 ? Completo.nombreColor(k) : new String[]{"Naranja", "Mostaza", "Verde oscuro", "Azul claro", "Morado", "Café"}[i - 9], 13.5f, Completo.oscuro(k) ? Color.WHITE : Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(k, Color.BLACK, 8)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1); p.setMargins(dp(3), dp(4), dp(3), dp(3)); g.addView(b, p); b.setOnClickListener(q -> { dl.dismiss(); f.accept(k); }); }
        if (porCapa) { TextView b = boton("El color de su capa", 0xFF555555, () -> { dl.dismiss(); f.accept(0); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(8); l.addView(b, p); } dl.setContentView(l); dl.show(); dl.getWindow().setLayout(-1, -2);
    }
    private void tintar(Set<Integer> g) { paleta(g.size() == 1 ? "Color de " + v.p.nombre(g.iterator().next()) : "Color de las " + g.size(), true, k -> { Plan2 z = foto(); for (int id : g) { Plan2.Ent e = v.p.ents.get(id); if (e != null && suelta(e)) e.tinta = k; } hecho(z); if (cmd.equals("Color")) reposo("Color puesto"); }); }

    private void cuadro1(String s) { v.modo = VistaPlan2.CUADRITO; di(s); }
    private void paso(String s) { finPedir(); v.modo = VistaPlan2.CUADRITO; di(s); }
    private void punto(String s, int goma) { v.modo = VistaPlan2.PUNTO; v.goma = goma; di(s); }
    /** El comando sigue listo para otro. */
    private void otra(String s) { String c = cmd; limpiarComando(); cmd = c; v.modo = VistaPlan2.CUADRITO; di(s + ". ¿Otra? Toque, o FINALIZAR"); v.invalidate(); }

    private void finalizar() {
        if (pido != null && vacio != null && cmd.isEmpty()) { finPedir(); reposo(null); return; }
        if (!cmd.isEmpty() || pido != null) { if (cmd.equals("Acotar") && refs.size() == 1) { sola(); return; } reposo("Listo"); return; }
        if (afuera != null) { guardarPerfil(); return; } if (panel.getVisibility() == View.VISIBLE) { soltar(); reposo(null); return; } if (v.p.vacio()) { aviso("Todavía no hay nada dibujado"); return; } guardar(null);
    }

    // ---------------- lo que toca ----------------

    @Override public void toque(double x, double y, Plan2.Ref r, Plan2.Amarre a) {
        if (cmd.isEmpty()) { if (a != null) { tocarAmarre(a); return; } if (r != null) { v.sel.clear(); finPedir(); v.luces.clear(); v.amElegido = null; cuadro(r.e); return; } soltar(); reposo(null); return; }
        if (cmd.equals("Ventana")) { if (r == null) { di("Arrastre el dedo para hacer el recuadro, o toque las piezas una por una"); return; } Set<Integer> f = v.p.figura(r.e); if (v.sel.containsAll(f)) v.sel.removeAll(f); else v.sel.addAll(f); di("Van " + v.sel.size() + " escogidas. Toque otra, o MOVE, COPY, ERASE…"); v.invalidate(); return; }
        if (cmd.equals("MOVE") || cmd.equals("COPY")) { if (r == null && v.sel.isEmpty()) { di(cmd + " · no tocó ninguna pieza. Acérquese un poco"); return; } Set<Integer> g = v.sel.isEmpty() ? v.p.figura(r.e) : new HashSet<>(v.sel); if (v.sel.isEmpty()) v.elegida = r.e; pedir(cmd + " · escriba distancia<ángulo (30<90) o arrástrela", Double.NaN, q -> { solto(g, null, q, 0); finPedir(); }, () -> reposo(null)); return; }
        if (cmd.equals("ERASE") && a != null) { borrarAmarre(a); return; }
        if (r == null) { falla(cmd.equals("Acotar") || cmd.equals("Ángulo") || cmd.equals("Pedazo") ? "Esa cota quedó suelta. Toque la línea con el cuadrito" : "No tocó ninguna línea. Acérquese un poco"); return; }
        Plan2 p = v.p; Plan2.Ent e = p.ents.get(r.e); int k = amarreDe(cmd);
        switch (cmd) {
            case "ERASE": borrarPieza(r.e); return;
            case "TRIM": { Plan2 z = foto(); if (p.cortar(e, x, y)) { hecho(z); otra("Cortada"); } else falla(p.error); return; }
            case "EXTEND": { Plan2 z = foto(); if (p.alargar(e, x, y)) { hecho(z); otra("Alargada"); } else falla(p.error); return; }
            case "EXPLODE": { if (e.tipo == Plan2.GRU) { Plan2 z = foto(); p.desarmar(e); hecho(z); otra("Quedó en líneas y letreros sueltos"); return; } if (e.poli > 0) { Plan2 z = foto(); int q = e.poli; for (Plan2.Ent o : p.ents.values()) if (o.poli == q) o.poli = 0; hecho(z); otra("La línea seguida quedó en pedazos sueltos"); return; } if (e.tipo != Plan2.BLO) { falla("Eso ya está en líneas sueltas"); return; } if (e.intocable()) { falla(p.nombre(e.id) + " es de su librería y no se desarma. Use Modificar"); return; } Plan2 z = foto(); p.descomponer(e); hecho(z); otra("Quedó en líneas sueltas, unidas en las esquinas"); return; }
            case "Modificar": if (!e.intocable()) { falla("Eso no es de la librería: tóquelo sin comando y cambie sus medidas"); return; } modificar(e.id); return;
            case "Color": if (suelta(e)) { tintar(p.figura(e.id)); return; } color(e.id); return;
            case "SCALE": v.sel.addAll(p.figura(e.id)); punto("SCALE · toque el punto que se queda quieto", -1); v.invalidate(); return;
            case "ARRAY": v.sel.addAll(p.figura(e.id)); v.invalidate(); repetir(); return;
            case "JOIN": { if (e.tipo != Plan2.LIN && e.tipo != Plan2.ARC) { falla("JOIN une líneas y arcos sueltos"); return; } refs.add(r); v.cuadros.add(new Object[]{r, x, y}); v.invalidate(); if (refs.size() == 1) { di("JOIN · toque la otra línea"); return; } Set<Integer> g = new HashSet<>(); g.addAll(p.figura(refs.get(0).e)); g.addAll(p.figura(refs.get(1).e)); g.removeIf(k2 -> p.ents.get(k2).poli == 0 && k2 != refs.get(0).e && k2 != refs.get(1).e); Plan2 z = foto(); String q = p.juntar(g); if (q == null) { String f = p.error; empezarOtra(); falla(f); } else { hecho(z); otra(q); } return; }
            case "FILLET": case "CHAMFER": { if (!p.esLinea(r)) { falla("Toque una línea derecha"); return; } refs.add(r); toques.add(new double[]{x, y}); v.cuadros.add(new Object[]{r, x, y}); v.invalidate(); if (refs.size() == 1) { di(cmd + " · ahora toque la otra línea"); return; } boolean ch = cmd.equals("CHAMFER"); double[] a1 = toques.get(0); Plan2 z = foto(); if (p.esquina(refs.get(0), a1[0], a1[1], r, x, y, pr.getFloat(ch ? "chaf" : "radio", 10), ch)) { hecho(z); otra(ch ? "Chaflán listo" : "Esquina lista"); } else { String f = p.error; otra("Otra vez"); falla(f); } return; }
            case "MATCHPROP": { if (refs.isEmpty()) { refs.add(r); v.cuadros.add(new Object[]{r, x, y}); if (!v.sel.isEmpty()) { Plan2 z = foto(); for (int id : v.sel) if (id != e.id) p.igualar(e, p.ents.get(id)); hecho(z); reposo("Quedaron iguales"); return; } di("MATCHPROP · ahora toque las que van a quedar igual"); v.invalidate(); return; } Plan2.Ent o = p.ents.get(refs.get(0).e); if (o == null) { empezarOtra(); return; } Plan2 z = foto(); for (int id : p.figura(e.id)) p.igualar(o, p.ents.get(id)); hecho(z); di("Igualada. Toque otra, o FINALIZAR"); return; }
            case "ROTATE": { Set<Integer> g = p.figura(e.id); v.elegida = e.id; double[] c = centro(g); tec.chips("90", "−90", "180", "45"); pedir("ROTATE · ¿cuántos grados? (− hacia la derecha)", Double.NaN, q -> { Plan2 z = foto(); if (p.rotarGrupo(g, Math.toRadians(q), c[0], c[1])) { hecho(z); otra("Girada " + Plan2.num2(q) + "°"); } else falla(p.error); }, null); return; }
            case "MIRROR": { boolean conSel = !v.sel.isEmpty(); if (!conSel && refs.isEmpty()) { refs.add(r); v.elegida = e.id; di("MIRROR · ahora toque la línea que hace de espejo"); return; } if (!p.esLinea(r)) { falla("El espejo tiene que ser una línea"); return; } double[] l = p.linea(r).clone(); Set<Integer> g = conSel ? new HashSet<>(v.sel) : p.figura(refs.get(0).e); if (g.contains(r.e)) { falla("Esa línea es de la misma figura. Toque otra"); return; } preguntar("¿Dejo también la original?", new String[]{"Sí, quedan las dos", "No, solo la reflejada"}, i -> { Plan2 z = foto(); p.copiar(g, 0, 0, l); if (i == 1) p.borrar(g); hecho(z); v.sel.clear(); otra("Reflejada"); }); return; }
            case "OFFSET": { if (refs.isEmpty()) { if (e.intocable() || e.vidrio() || e.tipo == Plan2.TXT) { falla("OFFSET es para líneas, círculos y rectángulos"); return; } refs.add(r); v.cuadros.add(new Object[]{r, x, y}); v.modo = VistaPlan2.PUNTO; v.goma = -1; di("OFFSET · toque hacia qué lado"); v.invalidate(); } return; }
            case "Pedazo": if (refs.isEmpty()) { String s = p.sirve(Plan2.PED, r); if (!s.isEmpty()) { falla(s); return; } refs.add(r); v.cuadros.add(new Object[]{r, x, y}); punto("Pedazo · toque el primer punto (punta, mitad o cruce)", -1); v.invalidate(); } return;
            case "Radio": case "Diámetro": { int t = cmd.equals("Radio") ? Plan2.RAD : Plan2.DIA; String s = p.sirve(t, r); if (!s.isEmpty()) { falla(s); return; } cotar(p.amarre(t, new Plan2.Ref(r.e, r.s))); return; }
            case "Acotar": case "Ángulo": acotar(r, x, y); return;
            case "Separar": {
                if (r.s < 0 && e.tipo == Plan2.BLO) { falla("Toque el borde, no el centro de la pieza"); return; } String s = p.sirve(Plan2.GAP, refs.isEmpty() ? new Plan2.Ref[]{r} : new Plan2.Ref[]{r, refs.get(0)}); if (!s.isEmpty()) { falla(s); return; } refs.add(r); v.cuadros.add(new Object[]{r, x, y}); v.invalidate(); if (refs.size() == 1) { di("Separar · ahora toque la línea que se queda quieta"); return; }
                pedir("Separar · ¿a qué distancia? ENTER = " + Plan2.num2(ultSep), Double.NaN, this::separar, () -> separar(ultSep)); return; }
            case "Centrar": { refs.add(r); v.cuadros.add(new Object[]{refs.size() == 1 && e.tipo == Plan2.BLO ? new Plan2.Ref(r.e, -1) : r, x, y}); v.invalidate(); if (refs.size() == 1) { di("Centrar · toque la primera pieza del lado"); return; } if (refs.size() == 2) { di("Centrar · toque la pieza del otro lado"); return; }
                Plan2.Amarre n = p.centrar(refs.get(0), refs.get(1), refs.get(2)); if (n == null) { String s = p.error; empezarOtra(); falla(s); return; } Plan2 z = foto(); if (p.aplicar(n)) { hecho(z); otra("Quedó en la mitad"); } else { String s = p.error; empezarOtra(); falla(s); } return; }
            default: if (k >= 0) amarrar(k, r, x, y);
        }
    }
    private void empezarOtra() { String c = cmd; limpiarComando(); cmd = ""; empezar(c); }
    private double[] centro(Set<Integer> g) { double[] c = {1e30, 1e30, -1e30, -1e30}; for (int id : g) { double[] q = v.p.caja(v.p.ents.get(id)); c[0] = Math.min(c[0], q[0]); c[1] = Math.min(c[1], q[1]); c[2] = Math.max(c[2], q[2]); c[3] = Math.max(c[3], q[3]); } return new double[]{(c[0] + c[2]) / 2, (c[1] + c[3]) / 2}; }

    private void separar(double s) {
        if (refs.size() < 2) return; if (s < 0) { falla("Esa separación no sirve"); return; } Plan2.Amarre n = v.p.amarre(Plan2.GAP, refs.get(1), refs.get(0)); n.val = s; v.p.orientar(n); Plan2 z = foto();
        if (v.p.aplicar(n)) { ultSep = s; pr.edit().putFloat("sep", (float) s).apply(); hecho(z); otra("Quedó a " + Plan2.num2(s) + " mm"); } else { String q = v.p.error; empezarOtra(); falla(q); }
    }

    private void amarrar(int k, Plan2.Ref r, double x, double y) {
        Plan2 p = v.p; if (k == Plan2.FIJ) r = new Plan2.Ref(r.e, -1); int nec = k == Plan2.HOR || k == Plan2.VER || k == Plan2.FIJ ? 1 : k == Plan2.SIM ? 3 : 2; List<Plan2.Ref> l = new ArrayList<>(refs); l.add(r); String s = p.sirve(k, l.toArray(new Plan2.Ref[0])); if (!s.isEmpty()) { falla(s); return; }
        refs.add(r); toques.add(new double[]{x, y}); v.cuadros.add(new Object[]{r, x, y}); v.invalidate(); if (refs.size() < nec) { di(cmd + " · " + (k == Plan2.SIM && refs.size() == 2 ? "toque la línea del centro (el eje)" : k == Plan2.UNI || k == Plan2.SUA ? "toque la otra, cerca de la punta que se va a pegar" : "ahora toque la que se acomoda")); return; }
        Plan2.Amarre a = p.amarre(k, refs.toArray(new Plan2.Ref[0])); if (k == Plan2.UNI || k == Plan2.SUA) for (int i = 0; i < 2; i++) { double[] q = toques.get(i), u = p.punto(refs.get(i), 0), w = p.punto(refs.get(i), 1); a.k[i] = Math.hypot(u[0] - q[0], u[1] - q[1]) <= Math.hypot(w[0] - q[0], w[1] - q[1]) ? 0 : 1; }
        p.orientar(a); Plan2 z = foto(); String n = a.nombre(); if (p.aplicar(a)) { hecho(z); otra(k == Plan2.FIJ ? "Quedó fija" : n + " lista"); } else { String q = p.error; empezarOtra(); falla(q); }
    }

    // ---------------- cotas ----------------

    private void acotar(Plan2.Ref r, double x, double y) {
        Plan2 p = v.p; if (r.s < 0 && p.ents.get(r.e).tipo == Plan2.BLO) { falla("Toque un borde de la pieza"); return; } if (p.ents.get(r.e).tipo == Plan2.TXT) { falla("Toque una línea o un círculo"); return; }
        if (cmd.equals("Ángulo") && !p.esLinea(r)) { falla("El ángulo es entre dos líneas"); return; }
        if (refs.isEmpty()) { refs.add(r); v.cuadros.add(new Object[]{r, x, y}); v.invalidate(); if (cmd.equals("Ángulo")) { di("Ángulo · toque la segunda línea"); return; } if (!p.esLinea(r) && p.sirve(Plan2.DIA, r).isEmpty() || p.esLinea(r) && p.sirve(Plan2.LAR, r).isEmpty()) tec.chips(p.esLinea(r) ? "Solo el largo" : "Solo el diámetro"); di("Acotar · toque la otra línea" + (p.esLinea(r) && p.sirve(Plan2.LAR, r).isEmpty() ? ", o «Solo el largo»" : !p.esLinea(r) ? ", o «Solo el diámetro»" : "")); return; }
        Plan2.Ref a = refs.get(0); if (a.es(r)) { sola(); return; } String s = p.sirve(Plan2.DIS, a, r); if (!s.isEmpty()) { falla(s); return; }
        boolean dos = p.esLinea(a) && p.esLinea(r); double[] l = dos ? p.linea(a) : null, m = dos ? p.linea(r) : null; boolean par = dos && Math.abs((l[2] - l[0]) * (m[3] - m[1]) - (l[3] - l[1]) * (m[2] - m[0])) < 0.009 * Plan2.largo(l) * Plan2.largo(m); if (cmd.equals("Ángulo") && par) { falla("Son paralelas: no hacen ángulo"); return; } v.cuadros.add(new Object[]{r, x, y}); cotar(p.amarre(dos && !par ? Plan2.ANG : Plan2.DIS, a, r));
    }
    private void sola() { Plan2.Ref a = refs.get(0); int t = v.p.esLinea(a) ? Plan2.LAR : Plan2.DIA; String s = v.p.sirve(t, a); if (!s.isEmpty()) { empezarOtra(); falla(s); return; } cotar(v.p.amarre(t, a)); }

    /** Pone la cota con lo que mide hoy, y deja cambiar el número de una vez. */
    private void cotar(Plan2.Amarre a) {
        Plan2 p = v.p; float e = (float) v.esc; a.off = (a.tipo == Plan2.ANG ? 62 : a.tipo == Plan2.RAD || a.tipo == Plan2.DIA ? 20 : 40) * d / e; if (a.tipo == Plan2.LAR) { double[] c = p.caja(), l = p.linea(a.r[0]); if (c != null && Plan2.lado(l, (c[0] + c[2]) / 2, (c[1] + c[3]) / 2) > 0) a.off = -a.off; } int ya = 0; for (Plan2.Amarre o : p.amarres) if (o.cota() && o.r[0].es(a.r[0])) ya++; a.off *= 1 + ya * 0.9;
        p.orientar(a); if (a.tipo != Plan2.LAR || p.ents.get(a.r[0].e).tipo != Plan2.BLO) a.val = p.medir(a); else a.val = Plan2.largo(p.linea(a.r[0])); if (a.val < 1e-6 && a.tipo != Plan2.DIS) { empezarOtra(); falla("Ahí no hay nada que medir"); return; }
        Plan2 z = foto(); if (!p.aplicar(a)) { String s = p.error; empezarOtra(); falla(s); return; } hecho(z); refs.clear(); v.cuadros.clear(); tec.chips(); v.amElegido = a; pedirCota(a, true);
    }
    private void pedirCota(Plan2.Amarre a, boolean sigue) {
        boolean g = a.tipo == Plan2.ANG; Runnable fin = () -> { v.amElegido = null; v.luces.clear(); if (sigue) otra("Cota lista"); else { finPedir(); if (panel.getVisibility() == View.VISIBLE) pinta(); else reposo("Listo"); } };
        pedir((!sigue && panelEnt >= 0 && a.toca(panelEnt) ? v.p.leer(a, panelEnt) : a.nombre()) + (sigue ? " · ENTER la deja así, o escriba otra" : " · escriba la medida nueva"), g ? Math.toDegrees(a.val) : a.val, q -> { Plan2 z = foto(); if (v.p.cambiar(a, g ? Math.toRadians(q) : q, panel.getVisibility() == View.VISIBLE && !panelLista ? panelEnt : -1)) { hecho(z); if (a.tipo == Plan2.GAP) { ultSep = q; } fin.run(); } else falla(v.p.error); }, fin); v.invalidate(); verlo();
    }
    private void tocarAmarre(Plan2.Amarre a) { v.amElegido = a; v.luces.clear(); for (Plan2.Ref r : a.r) v.luces.add(r); v.invalidate(); if (a.conValor()) { pedirCota(a, false); return; } preguntar(v.p.detalle(a).substring(0, 1).toUpperCase() + v.p.detalle(a).substring(1), new String[]{"Quitar este amarre", "Dejarlo así"}, i -> { v.luces.clear(); v.amElegido = null; if (i == 0) { Plan2 z = foto(); v.p.amarres.remove(a); hecho(z); aviso("Amarre quitado"); } v.invalidate(); }); }
    @Override public void cotaMovida(Plan2.Amarre a) { sucio = true; v.cambio(); }

    // ---------------- puntos ----------------

    @Override public void punto(double x, double y, VistaPlan2.Iman i) {
        Plan2 p = v.p;
        switch (cmd) {
            case "LINE": case "PLINE": {
                if (ini == null) { ini = new double[]{x, y}; desdeIman = i; v.base = ini; v.puntos.add(ini); v.goma = Plan2.LIN; tec.chips("Finalizar"); di(cmd + " · toque el siguiente punto, o escriba largo<ángulo"); tec.linea.limpiar(); return; }
                double[] a = ultima == null ? ini : new double[]{ultima.v[2], ultima.v[3]}; if (Math.hypot(x - a[0], y - a[1]) < 1e-6) return; nuevaLinea(a[0], a[1], x, y, i, Double.NaN); return; }
            case "RECTANG": { if (ini == null) { ini = new double[]{x, y}; v.base = ini; v.puntos.add(ini); v.goma = 9; pedir("RECTANG · ¿ancho? (o toque la otra esquina)", Double.NaN, w -> { ancho = w; pedir("RECTANG · ancho " + Plan2.num2(w) + ". ¿Alto?", Double.NaN, q -> rectangulo(ancho, q), null); }, null); return; } if (Math.abs(x - ini[0]) > 0.01 && Math.abs(y - ini[1]) > 0.01) rectangulo(x - ini[0], y - ini[1]); return; }
            case "CIRCLE": { if (ini == null) { ini = new double[]{x, y}; v.base = ini; v.puntos.add(ini); v.goma = Plan2.CIR; pedir("CIRCLE · ¿diámetro? (o toque el borde)", Double.NaN, this::circulo, null); return; } double r = Math.hypot(x - ini[0], y - ini[1]); if (r > 0.01) circulo(2 * r); return; }
            case "ARC": { v.puntos.add(new double[]{x, y}); v.base = v.puntos.get(v.puntos.size() - 1); v.goma = Plan2.LIN; if (v.puntos.size() == 1) di("ARC · toque un punto de la panza"); else if (v.puntos.size() == 2) di("ARC · toque donde termina"); else { Plan2 z = foto(); if (p.arco3(v.puntos.get(0), v.puntos.get(1), v.puntos.get(2)) == null) { empezarOtra(); falla("Los tres puntos quedaron derechos: no hacen arco"); } else { hecho(z); empezarOtra(); } } return; }
            case "LEADER": { if (ini == null) { ini = new double[]{x, y}; v.base = ini; v.puntos.add(ini); v.goma = Plan2.LIN; di("LEADER · toque dónde va el letrero"); return; } double[] a = ini; double al = redondo(13 * d / v.esc); EditText et = campo(""); new AlertDialog.Builder(this).setTitle("¿Qué dice el letrero?").setView(et).setPositiveButton("Poner", (q, w) -> { Plan2 z = foto(); p.flecha(a[0], a[1], x, y, al, et.getText().toString().trim()); hecho(z); empezarOtra(); }).setNegativeButton("Cancelar", (q, w) -> empezarOtra()).show(); return; }
            case "HATCH": { Bloque b = p.region(v.crudoX, v.crudoY); if (b == null) { falla("Ahí no cierra: una línea quedó abierta. Toque adentro de una figura cerrada"); return; } Plan2 z = foto(); p.grupo(b.relleno(comoAch, pasoAch > 0 ? pasoAch : 5), co.jose.chpdxf.M.nada()); hecho(z); di("Achurado listo. Toque adentro de otra, o FINALIZAR"); return; }
            case "AREA": { Bloque b = p.region(v.crudoX, v.crudoY); if (b == null) { falla("Ahí no cierra. Toque adentro de una figura cerrada"); return; } double ar = 0, pe = 0; for (int k = 0; k < b.anillos.size(); k++) { ar += (k == 0 ? 1 : -1) * Math.abs(b.anillos.get(k).area()); if (k == 0) for (Curva c : b.anillos.get(k).tramos) pe += c.largo(); } double u = p.unidad; String q = "Área " + metros(ar * u * u) + " · perímetro " + (pe * u >= 1000 ? Plan2.num2(pe * u / 1000) + " m" : Plan2.num2(pe * u) + " mm"); v.fantasma = null; di(q + ". Toque otra, o FINALIZAR"); aviso(q); return; }
            case "DIST": { if (ini == null || fin2 != null) { fin2 = null; ini = new double[]{x, y}; v.puntos.clear(); v.base = ini; v.puntos.add(ini); v.goma = Plan2.LIN; di("DIST · toque el segundo punto"); return; } double dx = x - ini[0], dy = y - ini[1], an = Math.toDegrees(Math.atan2(dy, dx)); fin2 = new double[]{x, y}; v.puntos.add(fin2); v.base = null; di("Distancia " + Plan2.num2(Math.hypot(dx, dy)) + " · X " + Plan2.num2(Math.abs(dx)) + " · Y " + Plan2.num2(Math.abs(dy)) + " · " + Plan2.num2(an < 0 ? an + 360 : an) + "°. Toque otro punto, o FINALIZAR"); return; }
            case "STRETCH": { if (ini == null) { ini = new double[]{x, y}; v.base = ini; v.puntos.add(ini); v.goma = Plan2.LIN; di("STRETCH · toque hasta dónde, o escriba distancia<ángulo"); return; } estira(x - ini[0], y - ini[1]); return; }
            case "SCALE": { ini = new double[]{x, y}; v.puntos.clear(); v.puntos.add(ini); double[] a = ini; tec.chips("2", "0,5", "10", "0,1"); pedir("SCALE · ¿por cuánto? (2 = el doble, 0,5 = la mitad)", Double.NaN, q -> { Plan2 z = foto(); if (p.escalar(new HashSet<>(v.sel), q, a[0], a[1])) { hecho(z); if (fuera(p.caja())) v.todo(); reposo("Quedó por " + Plan2.num2(q)); } else falla(p.error); }, null); return; }
            case "ROTATE": { double[] a = {x, y}; v.puntos.clear(); v.puntos.add(a); tec.chips("90", "−90", "180", "45"); pedir("ROTATE · ¿cuántos grados? (− hacia la derecha)", Double.NaN, q -> { Plan2 z = foto(); if (p.rotarGrupo(new HashSet<>(v.sel), Math.toRadians(q), a[0], a[1])) { hecho(z); reposo("Giradas " + Plan2.num2(q) + "°"); } else falla(p.error); }, null); return; }
            case "ARRAY": { double[] a = {x, y}; v.puntos.clear(); v.puntos.add(a); tec.chips("3", "4", "6", "8", "12"); pedir("ARRAY · ¿cuántas en total, alrededor de ese centro?", Double.NaN, q -> { int n = (int) Math.rint(q); if (n < 2 || n > 360) { falla("Escriba entre 2 y 360"); return; } Set<Integer> g = new HashSet<>(v.sel); Plan2 z = foto(); for (int k = 1; k < n; k++) { Set<Integer> c = p.copiar(g, 0, 0, null); if (!p.rotarGrupo(c, 2 * Math.PI * k / n, x, y)) { p.poner(z); falla(p.error); return; } } hecho(z); if (fuera(p.caja())) v.todo(); reposo("Quedaron " + n + " en círculo"); }, null); return; }
            case "TEXT": { EditText et = campo(""); new AlertDialog.Builder(this).setTitle("¿Qué dice el texto?").setView(et).setPositiveButton("Poner", (a, b) -> { String s = et.getText().toString().trim(); if (s.isEmpty()) return; Plan2 z = foto(); Plan2.Ent e = p.nueva(Plan2.TXT, x, y); e.txt = s; e.alto = redondo(13 * d / v.esc); hecho(z); empezarOtra(); }).setNegativeButton("Cancelar", null).show(); return; }
            case "Vidrio": if (ultVidrio != null) { Plan2 z = foto(); Plan2.Ent e = p.medible(ultVidrio.clone()); Plan2.mover(e, x - ultVidrio[1] / 2, y); hecho(z); if (z.vacio()) v.todoConSitio(); di("¿Otro igual? Toque dónde va, o FINALIZAR"); } return;
            case "INSERT": if (poner != null) { double[] c = poner.caja(); Plan2 z = foto(); for (Pieza q : poner.piezas) { double[] m = q.m.clone(); m[4] += x - c[0]; m[5] += y - c[1]; Plan2.Ent e = p.bloque(q.b, m); e.color = q.color; e.solido = q.solido; } hecho(z); if (z.vacio()) v.todoConSitio(); di("¿Otro " + ponerNombre + "? Toque dónde va, o FINALIZAR"); } return;
            case "OFFSET": if (!refs.isEmpty()) { Plan2 z = foto(); Plan2.Ent n = p.paralela(p.ents.get(refs.get(0).e), ultOff, x, y); if (n == null) { empezarOtra(); falla("Con esa distancia no cabe"); return; } hecho(z); otra("Lista"); } return;
            case "Pedazo": {
                if (refs.isEmpty()) return; if (i == null || i.ref == null || i.k < 0 || i.n.equals("QUA")) { falla("Ese punto quedó suelto. Toque una punta, una mitad o un cruce"); return; } Plan2.Ref li = refs.get(0); Plan2.Ref o = i.ref; int k = i.k; if (k == 3) { if (i.ref.es(li)) o = i.otra; else if (!i.otra.es(li)) { falla("Ese cruce no es de la línea que tocó"); return; } }
                refs.add(o); toques.add(new double[]{k}); v.puntos.add(new double[]{x, y}); if (refs.size() == 2) { di("Pedazo · toque el segundo punto"); return; }
                Plan2.Amarre a = p.amarre(Plan2.PED, li, refs.get(1), refs.get(2)); a.k[1] = (int) toques.get(0)[0]; a.k[2] = (int) toques.get(1)[0]; v.puntos.clear(); v.modo = VistaPlan2.CUADRITO; cotar(a); return; }
            default: break;
        }
    }
    private void estira(double dx, double dy) { if (marcoVen == null) return; double[] m = marcoVen; Plan2 z = foto(); if (v.p.estirar(new HashSet<>(v.sel), m[0], m[1], m[2], m[3], dx, dy)) { hecho(z); v.sel.clear(); empezarOtra(); di("Estirado. Encierre otras puntas, o FINALIZAR"); } else { String f = v.p.error; v.sel.clear(); empezarOtra(); falla(f); } }
    private VistaPlan2.Iman desdeIman;
    private static double redondo(double q) { double p = Math.pow(10, Math.floor(Math.log10(q))); return Math.max(0.5, Math.round(q / p * 2) / 2.0 * p); }

    private void pegar(Plan2.Ent e, int k, VistaPlan2.Iman i) { if (i == null || i.ref == null || i.k < 0 || i.k > 1 || i.ref.e == e.id || !i.n.equals("END")) return; Plan2.Amarre u = v.p.amarre(Plan2.UNI, i.ref, Plan2.ref(e)); u.k[0] = i.k; u.k[1] = k; v.p.amarres.add(u); }

    private void nuevaLinea(double x0, double y0, double x1, double y1, VistaPlan2.Iman i, double largo) {
        Plan2 p = v.p, z = foto(); Plan2.Ent e = p.nueva(Plan2.LIN, x0, y0, x1, y1); if (ultima != null) p.unir(ultima, 1, e, 0); else pegar(e, 0, desdeIman);
        if (Math.abs(y1 - y0) < 1e-7) p.amarres.add(p.amarre(Plan2.HOR, Plan2.ref(e))); else if (Math.abs(x1 - x0) < 1e-7) p.amarres.add(p.amarre(Plan2.VER, Plan2.ref(e)));
        if (cmd.equals("PLINE")) { if (sigPl == 0 || ultima == null) sigPl = p.sigPoli++; e.poli = sigPl; } if (primera == null) primera = e; boolean cierra = e != primera && Math.hypot(x1 - ini[0], y1 - ini[1]) < 1e-6; if (cierra) p.unir(e, 1, primera, 0); else pegar(e, 1, i);
        if (!Double.isNaN(largo)) { Plan2.Amarre a = p.amarre(Plan2.LAR, Plan2.ref(e)); a.val = largo; a.off = -28 * d / v.esc; p.aplicar(a); }
        ultima = e; hecho(z); v.puntos.clear(); if (cierra) { empezarOtra(); di("Figura cerrada. " + cmd + " · toque el primer punto de otra, o FINALIZAR"); return; } v.base = new double[]{x1, y1}; v.puntos.add(ini); v.puntos.add(v.base); v.goma = Plan2.LIN; di(cmd + " · siguiente punto, o FINALIZAR");
        // si quedó por fuera de la pantalla, se acomoda
        if (v.px(x1) < 0 || v.px(x1) > v.getWidth() || v.py(y1) < 0 || v.py(y1) > v.getHeight()) v.todo();
    }

    private void rectangulo(double w, double al) { if (ini == null || Math.abs(w) < 0.01 || Math.abs(al) < 0.01) { falla("Esa medida no sirve"); return; } Plan2 z = foto(); v.p.rect(ini[0], ini[1], w, al); hecho(z); if (fuera(v.p.caja())) v.todo(); empezarOtra(); di("Rectángulo listo. Toque la esquina de otro, o FINALIZAR"); }
    private boolean fuera(double[] c) { return c != null && (v.px(c[0]) < 0 || v.px(c[2]) > v.getWidth() || v.py(c[3]) < 0 || v.py(c[1]) > v.getHeight()); }
    private void circulo(double di) {
        if (ini == null || di < 0.01) { falla("Ese diámetro no sirve"); return; } Plan2 p = v.p, z = foto(); Plan2.Ent c = p.nueva(Plan2.CIR, ini[0], ini[1], di / 2); boolean am = false;
        // adentro de un rectángulo queda amarrado de una vez al lado izquierdo y al de abajo
        for (Plan2.Ent r : new ArrayList<>(p.ents.values())) if (r.rect() && !am) { double[] i = co.jose.chpdxf.M.alReves(r.matriz()); if (!r.b.adentro(co.jose.chpdxf.M.x(i, ini[0], ini[1]), co.jose.chpdxf.M.y(i, ini[0], ini[1]))) continue; am = true; for (int s : new int[]{3, 0}) { Plan2.Amarre a = p.amarre(Plan2.DIS, new Plan2.Ref(r.id, s), Plan2.ref(c)); p.orientar(a); a.val = p.medir(a); a.off = (s == 3 ? 26 : 26) * d / v.esc; p.aplicar(a); } }
        hecho(z); empezarOtra(); di("Círculo listo" + (am ? ", amarrado a los bordes" : "") + ". Toque el centro de otro, o FINALIZAR");
    }

    @Override public void solto(Set<Integer> g, VistaPlan2.Iman desde, double dx, double dy) {
        Plan2 p = v.p; if (Math.hypot(dx, dy) < 1e-9) return; Plan2 z = foto();
        if (cmd.equals("COPY")) { p.copiar(g, dx, dy, null); hecho(z); di("COPY · copiado. Toque otra, o FINALIZAR"); } else { if (p.moverGrupo(g, dx, dy)) { hecho(z); v.sel.clear(); di("MOVE · movido. Toque otra, o FINALIZAR"); } else { falla(p.error); v.cambio(); } } v.elegida = -1; v.modo = VistaPlan2.AGARRAR; v.invalidate();
    }
    @Override public void punta(Plan2.Ent e, int k, double x, double y, VistaPlan2.Iman i) { Plan2 z = foto(); if (v.p.llevar(e, k, x, y)) hecho(z); else { falla(v.p.error); v.cambio(); } }

    // ---------------- lo que escribe ----------------

    private Double numero(String s) { try { return Formula.calcular(s, q -> null); } catch (RuntimeException e) { return null; } }

    private void entra(String s) {
        if (s.isEmpty()) {
            if (vacio != null) { vacio.run(); return; } if (pido != null) { aviso("Escriba el número"); return; } if (cmd.equals("Acotar") && refs.size() == 1) { sola(); return; } if (!cmd.isEmpty()) reposo("Listo"); return;
        }
        if (s.matches(".*[A-Za-zÁÉÍÓÚáéíóúÑñ].*")) { palabra(s); return; }
        if (cmd.equals("MOVE") || cmd.equals("COPY")) if (pido != null && (v.elegida >= 0 || !v.sel.isEmpty())) { double[] q = salto(s, 0, 0); if (q == null) { aviso("Escriba así: 30<90"); return; } Set<Integer> g = v.sel.isEmpty() ? v.p.figura(v.elegida) : new HashSet<>(v.sel); finPedir(); solto(g, null, q[0], q[1]); return; }
        if (pido != null) { Double n = numero(s); if (n == null) { aviso("Ese número no lo entendí"); return; } pido.accept(n); return; }
        if (v.modo == VistaPlan2.PUNTO) {
            if (cmd.equals("STRETCH") && ini != null) { double[] q = salto(s, 0, 0); if (q == null) { aviso("Escriba así: 300<90"); return; } estira(q[0], q[1]); return; }
            if ((cmd.equals("LINE") || cmd.equals("PLINE")) && ini != null) { double[] a = ultima == null ? ini : new double[]{ultima.v[2], ultima.v[3]}; double[] q = salto(s, a[0], a[1]); if (q == null) { aviso("Escriba así: 300<90"); return; } double l = Math.hypot(q[0] - a[0], q[1] - a[1]); if (l > 1e-6) nuevaLinea(a[0], a[1], q[0], q[1], null, s.contains("<") || !s.contains(",") ? l : Double.NaN); return; }
            double[] q = par(s); if (q == null) { aviso("Escriba el punto así: 100,50"); return; } punto(q[0], q[1], null); return;
        }
        aviso("Primero escoja un botón");
    }
    private double[] par(String s) { int i = s.indexOf(','); if (i <= 0) return null; Double a = numero(s.substring(0, i)), b = numero(s.substring(i + 1)); return a == null || b == null ? null : new double[]{a, b}; }
    /** largo<ángulo, solo el largo (hacia donde va el dedo), o x,y contados desde el último punto. */
    private double[] salto(String s, double x, double y) {
        int i = s.indexOf('<'); if (i > 0) { Double l = numero(s.substring(0, i)), a = numero(s.substring(i + 1)); if (l == null || a == null) return null; double c = Math.cos(Math.toRadians(a)), n = Math.sin(Math.toRadians(a)); if (Math.abs(c) < 1e-12) c = 0; if (Math.abs(n) < 1e-12) n = 0; return new double[]{x + l * c, y + l * n}; }
        double[] q = par(s); if (q != null) return new double[]{x + q[0], y + q[1]}; Double l = numero(s); if (l == null) return null; double dx = v.curX - x, dy = v.curY - y, k = Math.hypot(dx, dy); if (k < 1e-6 || Math.abs(dx) >= Math.abs(dy) && Math.abs(dy) < Math.abs(dx) * 0.06) return new double[]{x + (dx < -1e-6 ? -l : l), y}; if (Math.abs(dx) < Math.abs(dy) * 0.06) return new double[]{x, y + (dy < 0 ? -l : l)}; return new double[]{x + dx / k * l, y + dy / k * l};
    }

    private void palabra(String s) {
        String n = Alex2.normal(s); String[] w = n.split("\\s+", 2); for (String[] a : ALIAS) for (int i = 1; i < a.length; i++) if (w[0].equals(a[i])) { if (a[0].equals("INSERT") && w.length > 1) { empezarInsert(s.trim().split("\\s+", 2)[1]); return; } empezar(a[0]); if (w.length > 1) { Double q = numero(w[1]); if (q != null && pido != null) pido.accept(q); } return; }
        for (String a : AMARRES) if (Alex2.normal(a).startsWith(w[0]) && w[0].length() > 3) { empezar(a); return; } if (w[0].equals("u")) { deshacer(); return; } if (w[0].equals("z")) { v.todo(); return; }
        if (cmd.equals("INSERT") || !lib.hallar(s).isEmpty()) { empezarInsert(s); return; } aviso("No conozco «" + s + "»");
    }
    private void ficha(String c) { if (c.startsWith("Solo")) sola(); else if (c.equals("Finalizar")) reposo("Listo"); else if (pido != null) { Double n = numero(c); if (n != null) pido.accept(n); } }
    private void letras(String ya) { EditText et = campo(ya.isEmpty() ? cmd.equals("INSERT") ? "" : tec.linea.buf.toString() : ya); et.setHint("INSERT PX-101, LINE, GAP…"); AlertDialog a = new AlertDialog.Builder(this).setTitle("Comando o referencia").setView(et).setPositiveButton("ENTER", (x, y) -> { tec.linea.limpiar(); entra(et.getText().toString().trim()); }).setNegativeButton("Cancelar", null).create(); a.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE); a.show(); et.requestFocus(); }
    private EditText campo(String s) { EditText et = new EditText(this); et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); et.setTextColor(Color.BLACK); et.setText(s); et.setSelection(s.length()); return et; }

    // ==================================================================
    //  borrar, con aviso
    // ==================================================================

    private void borrarAmarre(Plan2.Amarre a) {
        v.rojosAm.add(a.id); Set<Integer> l = new HashSet<>(); for (Plan2.Ref r : a.r) if (v.p.ents.get(r.e).tipo != Plan2.BLO) l.add(r.e); boolean linea = a.cota() && !l.isEmpty(); for (int id : l) v.rojas.add(id); v.invalidate(); Plan2 p = v.p;
        String q = p.detalle(a); q = q.substring(0, 1).toUpperCase() + q.substring(1);
        if (!linea) { v.rojas.clear(); preguntar("¿Quito «" + q + "»?", new String[]{"Quitarlo. La pieza queda donde está", "No borrar nada"}, i -> { if (i == 0) { Plan2 z = foto(); p.amarres.remove(a); hecho(z); if (!cmd.isEmpty()) otra("Quitado"); } }); return; }
        preguntar("Esa cota manda " + (l.size() == 1 ? "una línea" : "dos líneas"), new String[]{"Borrar la cota y la línea", "Solo la cota. La línea queda suelta", "No borrar nada"}, i -> { if (i == 2) return; Plan2 z = foto(); p.amarres.remove(a); if (i == 0) p.borrar(a.r[a.r.length > 1 && l.contains(a.r[1].e) ? 1 : 0].e); hecho(z); if (!cmd.isEmpty()) otra("Borrado"); });
    }
    private void borrarPieza(int id) {
        Plan2 p = v.p; int pl = p.ents.get(id).poli; if (pl > 0) { Set<Integer> g = new HashSet<>(); for (Plan2.Ent o : p.ents.values()) if (o.poli == pl) g.add(o.id); if (g.size() > 1) { Plan2 z = foto(); p.borrar(g); hecho(z); if (!cmd.isEmpty()) otra("Línea seguida borrada"); else { soltar(); reposo("Borrada completa. Deshacer la devuelve"); } return; } } List<Plan2.Amarre> l = p.de(id); int c = 0, a = 0; for (Plan2.Amarre q : l) if (q.cota()) c++; else if (q.tipo != Plan2.UNI) a++; v.rojas.add(id); for (Plan2.Amarre q : l) v.rojosAm.add(q.id); v.invalidate(); String que = p.nombre(id);
        IntConsumer f = i -> { if (i != 0) { if (cmd.isEmpty()) return; otra("No borré nada"); return; } Plan2 z = foto(); p.borrar(id); if (v.elegida == id) v.elegida = -1; hecho(z); if (!cmd.isEmpty()) otra(que + " borrada"); else { soltar(); reposo("Borrada. Deshacer la devuelve"); } };
        if (c + a == 0) { v.rojas.clear(); v.rojosAm.clear(); f.accept(0); return; } preguntar(que + " tiene " + (c > 0 ? c + (c == 1 ? " cota" : " cotas") : "") + (c > 0 && a > 0 ? " y " : "") + (a > 0 ? a + (a == 1 ? " amarre" : " amarres") : ""), new String[]{"Borrar la pieza con todo eso", "No borrar nada"}, f);
    }

    // ==================================================================
    //  el cuadro de operaciones
    // ==================================================================

    private void soltar() { panel.setVisibility(View.GONE); tabs.setVisibility(View.VISIBLE); iconos.setVisibility(View.VISIBLE); panelEnt = -1; panelLista = false; v.elegida = -1; v.luces.clear(); v.amElegido = null; if (pido != null && cmd.isEmpty()) finPedir(); v.invalidate(); }
    private void mostrarPanel(String tit) { panelTit.setText(tit); panelCuerpo.removeAllViews(); boolean nuevo = panel.getVisibility() != View.VISIBLE; panel.setVisibility(View.VISIBLE); tabs.setVisibility(View.GONE); iconos.setVisibility(View.GONE); if (nuevo) panelSc.scrollTo(0, 0); }

    private void rotulo(String s) { TextView q = t(s, 14, Color.BLACK, true); q.setBackgroundColor(0xFFE3EEFB); q.setPadding(dp(10), dp(4), dp(10), dp(4)); panelCuerpo.addView(q); }
    private void fila(String a, String val, Runnable r, Runnable quitar) {
        LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(caja(Color.WHITE, 0xFF555555, 0)); TextView x = t(a, 15.5f, Color.BLACK, true); x.setPadding(dp(10), dp(8), dp(4), dp(8)); f.addView(x, new LinearLayout.LayoutParams(0, -2, 1)); TextView y = t(val, 16, r != null && !val.isEmpty() ? AZUL : Color.BLACK, true); y.setPadding(dp(4), 0, dp(12), 0); f.addView(y); if (r != null) { f.setContentDescription(a); f.setOnClickListener(q -> r.run()); }
        if (quitar != null) { TextView z = t("✕", 17, 0xFFC62828, true); z.setGravity(Gravity.CENTER); z.setContentDescription("Quitar " + a); z.setBackground(caja(0xFFFFF5F5, 0xFF555555, 0)); f.addView(z, new LinearLayout.LayoutParams(dp(46), dp(38))); z.setOnClickListener(q -> quitar.run()); } panelCuerpo.addView(f);
    }
    private void cambia(String que, double ahora, java.util.function.DoublePredicate f) { pedir(que + " · escriba la medida nueva", ahora, q -> { Plan2 z = foto(); v.p.error = ""; if (f.test(q)) { finPedir(); hecho(z); di(que + ": " + Plan2.num2(q) + " ✔"); } else falla(v.p.error.isEmpty() ? "Esa medida no sirve" : v.p.error); }, () -> { finPedir(); di("Quedó como estaba"); }); verlo(); }
    /** Con el teclado abierto queda menos hoja: si el dibujo se sale, se acomoda. */
    private void verlo() { v.postDelayed(() -> { if (pido != null && fuera(v.p.caja())) v.todo(); }, 120); }

    /** Toca una pieza y sale todo lo que tiene: sus medidas y sus amarres. */
    private void cuadro(int id) {
        Plan2 p = v.p; Plan2.Ent e = p.ents.get(id); if (e == null) return; panelEnt = id; panelLista = false; v.elegida = id; String nom = p.nombre(id); mostrarPanel(nom); if (pido == null) di(nom + " · toque lo que quiera cambiar");
        rotulo(e.intocable() ? "Medidas (de su librería, no se cambian)" : "Medidas"); double gi = giro(e);
        if (e.tipo == Plan2.LIN) {
            fila("Largo", Plan2.num2(Plan2.largo(e.v)), () -> cambia("Largo", Plan2.largo(e.v), q -> { for (Plan2.Amarre a : p.amarres) if (a.tipo == Plan2.LAR && !a.apagado && a.r[0].e == id) return p.cambiar(a, q); if (!(q > 0)) return false; if (e.poli > 0) { double l0 = Plan2.largo(e.v); return p.llevar(e, 1, e.v[0] + (e.v[2] - e.v[0]) / l0 * q, e.v[1] + (e.v[3] - e.v[1]) / l0 * q); } Plan2.Amarre a = p.amarre(Plan2.LAR, Plan2.ref(e)); a.val = q; a.off = -28 * d / v.esc; return p.aplicar(a); }), null);
            fila("Ángulo", Plan2.num2(gi) + "°", () -> cambia("Ángulo", gi, q -> p.rotarGrupo(java.util.Collections.singleton(id), Math.toRadians(q - gi), e.v[0], e.v[1])), null);
        } else if (e.tipo == Plan2.GRU) { double[] c = p.caja(e); fila("Qué es", e.g.clase == Grupo.COTA ? "cota del plano: es dibujo" : e.g.clase == Grupo.ACHURADO ? "achurado" : "bloque", null, null); fila("Ocupa", Plan2.num2(c[2] - c[0]) + " × " + Plan2.num2(c[3] - c[1]), null, null); }
        else if (e.tipo == Plan2.CIR || e.tipo == Plan2.ARC) fila("Diámetro", Plan2.num2(2 * e.v[2]), () -> cambia("Diámetro", 2 * e.v[2], q -> { if (!(q > 0.01)) return false; for (Plan2.Amarre a : p.amarres) if ((a.tipo == Plan2.DIA || a.tipo == Plan2.RAD) && a.r[0].e == id) return p.cambiar(a, a.tipo == Plan2.DIA ? q : q / 2); Plan2 z = foto(); e.v[2] = q / 2; Set<Integer> s = java.util.Collections.singleton(id); if (p.resolver(s, s, null)) return true; p.poner(z); p.error = "Sus amarres no lo dejan cambiar"; return false; }), null);
        else if (e.tipo == Plan2.TXT) { fila("Texto", e.txt, () -> { EditText et = campo(e.txt); new AlertDialog.Builder(this).setTitle("Texto").setView(et).setPositiveButton("Cambiar", (a, b) -> { Plan2 z = foto(); e.txt = et.getText().toString(); hecho(z); }).setNegativeButton("Cancelar", null).show(); }, null); fila("Alto de la letra", Plan2.num2(e.alto), () -> cambia("Alto de la letra", e.alto, q -> { if (!(q > 0)) return false; e.alto = q; return true; }), null); }
        else if (e.rect()) { fila("Ancho", Plan2.num2(e.par[1]), () -> cambia("Ancho", e.par[1], q -> p.medida(e, 0, q)), null); fila("Alto", Plan2.num2(e.par[2]), () -> cambia("Alto", e.par[2], q -> p.medida(e, 1, q)), null); }
        else if (e.vidrio()) {
            boolean la = e.par[4] > 0; fila("Vidrio", la ? "Laminado " + Plan2.num2(e.par[3]) + "+" + Plan2.num2(e.par[4]) : "Sencillo de " + Plan2.num2(e.par[3]), () -> cuadroVidrio(e.par, "Cambiar", q -> { Plan2 z = foto(); if (p.remedir(e, q)) { hecho(z); di("Cambiado ✔"); } else falla(p.error); }), null);
            if (!la) fila("Espesor", Plan2.num2(e.par[3]), () -> cambia("Espesor", e.par[3], q -> p.medida(e, 0, q)), null); else { fila("Separación", Plan2.num2(e.par[5]), () -> cambia("Separación", e.par[5], q -> { if (q < 0) return false; double[] n = e.par.clone(); n[5] = q; return p.remedir(e, n); }), null); fila("Espesor total", Plan2.num2(e.par[1]), null, null); }
            fila("Largo", Plan2.num2(e.par[2]), () -> cambia("Largo", e.par[2], q -> p.medida(e, 1, q)), null);
        } else {
            double[] c = e.b.caja(); fila("Ancho × alto", Plan2.num2((c[2] - c[0]) * e.sx) + " × " + Plan2.num2((c[3] - c[1]) * Math.abs(e.sy)), () -> falla("Es de su librería: no se le cambia la forma. Use Modificar"), null);
            if (e.b.tipo == Bloque.TORNILLO && e.b.largo > 0) fila("Largo del tornillo", Plan2.num2(e.b.largo), () -> cambia("Largo del tornillo", e.b.largo, q -> { if (!(q > 2)) return false; double[] m = e.matriz(); Bloque b = e.b.copia(); b.ponerCuerpo(q, b.grueso); b.revisar = false; e.b = b; e.bordes = null; double[] k = b.caja(); e.cx = (k[0] + k[2]) / 2; e.cy = (k[1] + k[3]) / 2; e.v[0] = co.jose.chpdxf.M.x(m, e.cx, e.cy); e.v[1] = co.jose.chpdxf.M.y(m, e.cx, e.cy); return true; }), null);
        }
        if (suelta(e)) { fila("Capa", e.capa, () -> { v.sel.clear(); v.sel.addAll(p.figura(id)); empezar("LAYER"); }, null); fila("Color", e.tinta == 0 ? "el de su capa" : Completo.nombreColor(e.tinta), () -> tintar(p.figura(id)), null); }
        if (e.tipo == Plan2.BLO || e.tipo == Plan2.GRU || e.tipo == Plan2.TXT) fila("Giro", Plan2.num2(gi) + "°", () -> cambia("Giro", gi, q -> p.rotarGrupo(java.util.Collections.singleton(id), Math.toRadians(q - gi), e.v[0], e.v[1])), null);
        List<Plan2.Amarre> l = new ArrayList<>(p.de(id)); l.removeIf(a -> a.tipo == Plan2.LAR && a.r[0].e == id || a.tipo == Plan2.DIA || a.tipo == Plan2.RAD); rotulo(l.isEmpty() ? "Amarres: no tiene, está suelta" : "Amarres"); l.sort((a, b) -> Integer.compare(a.tipo == Plan2.UNI ? 1 : 0, b.tipo == Plan2.UNI ? 1 : 0));
        for (Plan2.Amarre a : l) fila(p.leer(a, id), a.valor(), () -> { v.amElegido = a; v.luces.clear(); for (Plan2.Ref r : a.r) v.luces.add(r); if (a.conValor()) pedirCota(a, false); else { finPedir(); di(p.leer(a, id) + ". Para quitarlo toque la ✕"); } v.invalidate(); }, () -> { v.amElegido = a; v.rojosAm.add(a.id); preguntar("¿Quito «" + p.leer(a, id) + (a.valor().isEmpty() ? "" : " " + a.valor()) + "»?", new String[]{"Quitarlo. La pieza queda donde está", "Dejarlo"}, i -> { v.amElegido = null; if (i == 0) { Plan2 z = foto(); p.amarres.remove(a); hecho(z); } v.invalidate(); }); });
        LinearLayout f = new LinearLayout(this); f.setPadding(0, dp(5), 0, dp(2)); if (e.intocable()) chico(f, "Modificar", AZUL, () -> modificar(id)); if (e.tipo == Plan2.BLO && !e.rect()) chico(f, "Color", 0xFF6A1B9A, () -> color(id)); if (e.tipo == Plan2.GRU || e.poli > 0) chico(f, "Desarmar", 0xFF6A1B9A, () -> { Plan2 z = foto(); if (e.tipo == Plan2.GRU) p.desarmar(e); else { int q = e.poli; for (Plan2.Ent o : p.ents.values()) if (o.poli == q) o.poli = 0; } hecho(z); soltar(); reposo("Quedó en partes sueltas"); }); if (!e.intocable() && e.tipo == Plan2.BLO) chico(f, "Otro igual", 0xFF37474F, () -> { Plan2 z = foto(); double[] c = p.caja(e); p.copiar(java.util.Collections.singleton(id), c[2] - c[0] + 12 * d / v.esc, 0, null); hecho(z); }); chico(f, "Borrar", 0xFFC62828, () -> borrarPieza(id)); panelCuerpo.addView(f);
        double[] c = p.caja(e); v.post(() -> { if (v.px(c[2]) < 0 || v.px(c[0]) > v.getWidth() || v.py(c[1]) < 0 || v.py(c[3]) > v.getHeight() || (p.ents.size() < 60 && fuera(c))) v.todo(); }); v.invalidate();
    }
    private void chico(LinearLayout f, String s, int col, Runnable r) { TextView b = t(s, 14.5f, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(col, 0, 8)); b.setOnClickListener(q -> r.run()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(38), 1); p.setMargins(dp(3), 0, dp(3), 0); f.addView(b, p); }
    private static double giro(Plan2.Ent e) { double g = e.tipo == Plan2.LIN ? Math.toDegrees(Math.atan2(e.v[3] - e.v[1], e.v[2] - e.v[0])) : e.tipo == Plan2.TXT ? Math.toDegrees(e.giro) : e.tipo == Plan2.BLO || e.tipo == Plan2.GRU ? Math.toDegrees(e.v[2]) : 0; g %= 360; if (g < -1e-7) g += 360; return Math.abs(g - 360) < 1e-6 || Math.abs(g) < 1e-6 ? 0 : g; }

    /** La lista de todo lo que hay en el plano. */
    private void operaciones() {
        if (!cmd.isEmpty()) reposo(null); Plan2 p = v.p; if (p.vacio()) { aviso("Todavía no hay nada dibujado"); return; } finPedir(); panelEnt = -1; v.elegida = -1; mostrarPanel("Operaciones · " + p.ents.size() + (p.ents.size() == 1 ? " pieza" : " piezas")); panelLista = true; di("Toque una para ver sus medidas y amarres"); int n = 0;
        for (Plan2.Ent e : new ArrayList<>(p.ents.values())) { if (++n > 300) { rotulo("… y " + (p.ents.size() - 300) + " más"); break; } int c = 0; for (Plan2.Amarre a : p.de(e.id)) if (a.tipo != Plan2.UNI) c++; fila(p.nombre(e.id), c == 0 ? "suelta" : c == 1 ? "1 amarre" : c + " amarres", () -> { cuadro(e.id); panelSc.scrollTo(0, 0); }, () -> borrarPieza(e.id)); } v.invalidate();
    }

    // ==================================================================
    //  vidrio y color
    // ==================================================================

    private void vidrio() { float t1 = pr.getFloat("v1", 6), t2 = pr.getFloat("v2", 0), se = pr.getFloat("vs", 0.2f), la = pr.getFloat("vl", 150); cuadroVidrio(Plan2.deVidrio(r2(t1), r2(t2), r2(se), r2(la)), "Listo", q -> { ultVidrio = q; pr.edit().putFloat("v1", (float) q[3]).putFloat("v2", (float) q[4]).putFloat("vl", (float) q[2]).apply(); if (q[4] > 0) pr.edit().putFloat("vs", (float) q[5]).apply(); v.fantasma = new ArrayList<>(); for (co.jose.chpdxf.Anillo a : Plan2.forma(q).anillos) for (Curva c : a.tramos) v.fantasma.addAll(c.mover(new double[]{1, 0, 0, 1, -q[1] / 2, 0})); punto("Vidrio " + (q[4] > 0 ? Plan2.num2(q[3]) + "+" + Plan2.num2(q[4]) : Plan2.num2(q[3])) + " · toque dónde va (el punto es abajo, en el centro)", -1); }); }
    private static double r2(double x) { return Math.round(x * 1000) / 1000.0; }

    private void cuadroVidrio(double[] ya, String ok, java.util.function.Consumer<double[]> f) {
        double[] q = {ya[3], ya[4], ya[4] > 0 ? ya[5] : r2(pr.getFloat("vs", 0.2f)), ya[2]}; boolean[] lam = {ya[4] > 0}; Dialog dl = new Dialog(this); dl.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(14), dp(16), dp(14)); l.setBackgroundColor(Color.WHITE); EditText se = num(q[2]), la = num(q[3]), ot = num(q[0]); Runnable[] pinta = {null}; String[] simple = {"4", "5", "6"}, doble = {"3+3", "4+4", "5+5", "6+6"};
        LinearLayout cu = new LinearLayout(this); cu.setOrientation(LinearLayout.VERTICAL); l.addView(cu); boolean[] otro = {!lam[0] && q[0] != 4 && q[0] != 5 && q[0] != 6};
        pinta[0] = () -> { for (EditText z : new EditText[]{se, la, ot}) if (z.getParent() != null) ((ViewGroup) z.getParent()).removeView(z); cu.removeAllViews(); cu.addView(t("Tipo", 16, Color.BLACK, true)); botones(cu, new String[]{"Sencillo", "Laminado"}, lam[0] ? "Laminado" : "Sencillo", s -> { lam[0] = s.equals("Laminado"); if (lam[0] && q[1] == 0) q[0] = q[1] = q[0] == 3 || q[0] == 4 || q[0] == 5 || q[0] == 6 ? q[0] : 4; if (!lam[0]) { q[1] = 0; otro[0] = q[0] != 4 && q[0] != 5 && q[0] != 6; } pinta[0].run(); });
            if (!lam[0]) { cu.addView(t("Espesor en mm", 16, Color.BLACK, true)); botones(cu, new String[]{"4", "5", "6", "Otro"}, otro[0] ? "Otro" : Plan2.num2(q[0]), s -> { otro[0] = s.equals("Otro"); if (!otro[0]) q[0] = Double.parseDouble(s); pinta[0].run(); }); if (otro[0]) cu.addView(ot, new LinearLayout.LayoutParams(-1, dp(46))); }
            else { cu.addView(t("Vidrios en mm", 16, Color.BLACK, true)); botones(cu, doble, Plan2.num2(q[0]) + "+" + Plan2.num2(q[1]), s -> { q[0] = q[1] = Double.parseDouble(s.substring(0, 1)); pinta[0].run(); }); cu.addView(t("Separación entre los dos", 16, Color.BLACK, true)); cu.addView(se, new LinearLayout.LayoutParams(-1, dp(46))); cu.addView(t("El laminado de verdad trae 0,38 adentro", 13, 0xFF333333, false)); }
            cu.addView(t("Largo", 16, Color.BLACK, true)); cu.addView(la, new LinearLayout.LayoutParams(-1, dp(46))); }; pinta[0].run();
        TextView b = boton(ok, VERDE, () -> { Double s = numero(se.getText().toString()), a = numero(la.getText().toString()), o = numero(ot.getText().toString()); if (otro[0] && !lam[0]) q[0] = o == null ? 0 : o; if (a == null || a < 0.1 || q[0] < 0.1 || (lam[0] && (s == null || s < 0))) { aviso("Revise las medidas"); return; } dl.dismiss(); f.accept(Plan2.deVidrio(q[0], lam[0] ? q[1] : 0, lam[0] ? s : 0, a)); }); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(12); l.addView(b, p);
        dl.setOnCancelListener(z -> { if (cmd.equals("Vidrio")) reposo(null); }); ScrollView sc = new ScrollView(this); sc.addView(l); dl.setContentView(sc); dl.show(); dl.getWindow().setLayout(-1, -2);
    }
    private EditText num(double x) { EditText e = new EditText(this); e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,")); e.setTextColor(Color.BLACK); e.setTextSize(18); e.setGravity(Gravity.CENTER); e.setText(Plan2.num2(x)); e.setSelectAllOnFocus(true); e.setBackground(caja(Color.WHITE, Color.BLACK, 8)); return e; }
    private void botones(LinearLayout l, String[] n, String on, java.util.function.Consumer<String> f) { LinearLayout g = new LinearLayout(this); g.setPadding(0, dp(4), 0, dp(10)); for (String s : n) { TextView b = t(s, 16, Color.BLACK, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(s.equals(on) ? 0xFFFFE9A8 : Color.WHITE, Color.BLACK, 8)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1); p.setMargins(dp(2), 0, dp(2), 0); g.addView(b, p); b.setOnClickListener(q -> f.accept(s)); } l.addView(g); }

    private void color(int id) {
        Plan2 p = v.p; Plan2.Ent e = p.ents.get(id); if (e.rect()) { falla("El color es para perfiles, vidrios y accesorios"); return; } int n = 0; for (Plan2.Ent o : p.ents.values()) if (o.tipo == Plan2.BLO && !o.rect() && o.b.ref().equals(e.b.ref())) n++; boolean[] todas = {n > 1}; Dialog dl = new Dialog(this); dl.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(16), dp(14), dp(16), dp(14)); l.setBackgroundColor(Color.WHITE); l.addView(t(p.nombre(id), 18, Color.BLACK, true));
        if (n > 1) { LinearLayout g = new LinearLayout(this); g.setOrientation(LinearLayout.VERTICAL); l.addView(g); int nn = n; Runnable[] r = {null}; r[0] = () -> { g.removeAllViews(); botones(g, new String[]{"Solo esta", "Las " + nn + " iguales"}, todas[0] ? "Las " + nn + " iguales" : "Solo esta", s -> { todas[0] = !s.equals("Solo esta"); r[0].run(); }); }; r[0].run(); }
        java.util.function.BiConsumer<Integer, Boolean> f = (k, so) -> { Plan2 z = foto(); for (Plan2.Ent o : p.ents.values()) if (o == e || (todas[0] && o.tipo == Plan2.BLO && !o.rect() && o.b.ref().equals(e.b.ref()))) { o.color = k; o.solido = so && o.b.tipo != Bloque.PERFIL; } dl.dismiss(); hecho(z); if (cmd.equals("Color")) otra("Color puesto"); }; LinearLayout g = null;
        for (int i = 0; i < Dibujo.TONOS.length; i++) { if (i % 4 == 0) { g = new LinearLayout(this); l.addView(g); } int k = i; TextView c = t(Dibujo.NOMBRES[i], 14, Color.BLACK, true); c.setGravity(Gravity.CENTER); c.setBackground(caja(Dibujo.TONOS[i], Color.BLACK, 8)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, dp(52), 1); q.setMargins(dp(3), dp(4), dp(3), dp(4)); g.addView(c, q); c.setOnClickListener(z -> f.accept(k, true)); }
        if (e.b.tipo != Bloque.PERFIL) { TextView b = boton("Con rayitas (achurado)", 0xFF555555, () -> f.accept(0, false)); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, -2); q.topMargin = dp(8); l.addView(b, q); } dl.setContentView(l); dl.show(); dl.getWindow().setLayout(-1, -2);
    }

    // ==================================================================
    //  INSERT por nombre
    // ==================================================================

    private void empezarInsert(String q) { soltar(); limpiarComando(); cmd = "INSERT"; tab = 0; pintarTabs(); pedirInsert(q); }

    private void pedirInsert(String q) {
        if (lib.todos.isEmpty()) {
            insertarLuego = q; if (lib.carpeta() != null) { di("Buscando su librería…"); lib.buscar(n -> { if (n == 0) { reposo(null); falla("Esa carpeta no tiene DXF. Escójala otra vez en ☰ Librería"); } else if (cmd.equals("INSERT")) pedirInsert(insertarLuego); }); return; }
            new AlertDialog.Builder(this).setTitle("La primera vez, dígame dónde está su librería").setMessage("Es la carpeta donde ChpDwg→Dxf dejó los convertidos:\nDescargas › MiBarra › ChpDwgDxf\n\n1. Toque «Buscarla».\n2. Si ya está adentro, toque abajo «Usar esta carpeta».\n3. Toque «Permitir».\n\nSolo se hace una vez.").setPositiveButton("Buscarla", (a, b) -> { try { startActivityForResult(LibreriaDxf.pedir(), LibreriaDxf.PEDIR); } catch (Exception e) { reposo("No se pudo abrir el buscador de carpetas"); } }).setNegativeButton("Cancelar", (a, b) -> reposo(null)).setOnCancelListener(a -> reposo(null)).show(); return;
        }
        if (!q.isEmpty()) { LibreriaDxf.Uno u = lib.exacto(q); if (u != null && (LibreriaDxf.llano(u.nombre).equals(LibreriaDxf.llano(q)) ? versiones(u) == 1 : true)) { traer(u); return; } }
        listaInsert(q);
    }
    /** Cuántos hay de esa referencia, con sus modificados (PX-101, PX-101-A…). */
    private int versiones(LibreriaDxf.Uno u) { int n = 0; for (LibreriaDxf.Uno o : lib.todos) if (o == u || o.nombre.toLowerCase().matches(java.util.regex.Pattern.quote(u.nombre.toLowerCase()) + "-[a-z]")) n++; return n; }

    private void listaInsert(String q) {
        Dialog dl = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setBackgroundColor(Color.WHITE); LinearLayout ca = new LinearLayout(this); ca.setGravity(Gravity.CENTER_VERTICAL); ca.setBackgroundColor(AZUL); TextView ti = t("", 17, Color.WHITE, true); ti.setPadding(dp(14), 0, 0, 0); ca.addView(ti, new LinearLayout.LayoutParams(0, -2, 1)); TextView x = t("✕", 21, Color.WHITE, true); x.setGravity(Gravity.CENTER); x.setContentDescription("Cerrar la lista"); x.setOnClickListener(z -> dl.cancel()); ca.addView(x, new LinearLayout.LayoutParams(dp(50), dp(46))); l.addView(ca);
        EditText et = campo(q); et.setHint("Referencia: PX-101, o solo 101"); et.setHintTextColor(0xFF666666); et.setTextSize(17); et.setBackground(caja(Color.WHITE, Color.BLACK, 8)); et.setPadding(dp(12), 0, dp(12), 0); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(46)); p.setMargins(dp(10), dp(8), dp(10), dp(6)); l.addView(et, p); ListView lv = new ListView(this); lv.setDivider(null); lv.setFastScrollEnabled(true); l.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        List<LibreriaDxf.Uno> r = new ArrayList<>(); int col = 2; BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return (r.size() + col - 1) / col; } @Override public Object getItem(int i) { return i; } @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View w, ViewGroup g) { LinearLayout f = (LinearLayout) w; if (f == null) { f = new LinearLayout(PlanoActivity.this); f.setPadding(dp(8), 0, dp(8), 0); for (int j = 0; j < col; j++) { LinearLayout c = new LinearLayout(PlanoActivity.this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(6), dp(6), dp(6), dp(5)); c.setBackground(caja(Color.WHITE, 0xFF777777, 7)); ImageView im = new ImageView(PlanoActivity.this); im.setScaleType(ImageView.ScaleType.FIT_CENTER); c.addView(im, new LinearLayout.LayoutParams(-1, dp(100))); TextView n = t("", 15.5f, Color.BLACK, true); n.setGravity(Gravity.CENTER); n.setSingleLine(true); c.addView(n); TextView k = t("", 12, 0xFF333333, false); k.setGravity(Gravity.CENTER); k.setSingleLine(true); k.setEllipsize(android.text.TextUtils.TruncateAt.START); c.addView(k); LinearLayout.LayoutParams q1 = new LinearLayout.LayoutParams(0, -2, 1); q1.setMargins(dp(3), dp(3), dp(3), dp(3)); f.addView(c, q1); } }
                for (int j = 0; j < col; j++) { LinearLayout c = (LinearLayout) f.getChildAt(j); int k = i * col + j; if (k >= r.size()) { c.setVisibility(View.INVISIBLE); continue; } c.setVisibility(View.VISIBLE); LibreriaDxf.Uno u = r.get(k); lib.foto((ImageView) c.getChildAt(0), u); ((TextView) c.getChildAt(1)).setText(u.nombre); ((TextView) c.getChildAt(2)).setText(u.carpeta.isEmpty() ? " " : u.carpeta); c.setContentDescription(u.nombre); c.setOnClickListener(z -> { dl.dismiss(); traer(u); }); } return f; } };
        Runnable llena = () -> { r.clear(); r.addAll(lib.hallar(et.getText().toString())); ti.setText("INSERT · " + (r.isEmpty() ? "no encontré esa" : r.size() + (r.size() == 1 ? " pieza" : " piezas"))); ad.notifyDataSetChanged(); }; lv.setAdapter(ad); llena.run(); et.addTextChangedListener(new android.text.TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { } @Override public void onTextChanged(CharSequence s, int a, int b, int c) { } @Override public void afterTextChanged(android.text.Editable e) { llena.run(); lv.setSelection(0); } });
        dl.setOnCancelListener(z -> reposo(null)); dl.setContentView(l); if (q.isEmpty()) dl.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN); dl.show();
    }

    private void traer(LibreriaDxf.Uno u) { di("Trayendo " + u.nombre + "…"); new Thread(() -> { try { Montaje m = lib.abrir(u); if (m.solo()) m.piezas.get(0).b.nombre = u.nombre; runOnUiThread(() -> { if (isFinishing()) return; alistar(m, u.nombre); }); } catch (Throwable e) { runOnUiThread(() -> { reposo(null); falla(u.nombre + " no se pudo abrir: " + (e instanceof java.io.FileNotFoundException || e instanceof SecurityException ? "ya no está ahí. Use ☰ Librería › Actualizar" : e.getMessage())); }); } }).start(); }
    private void alistar(Montaje m, String n) { cmd = "INSERT"; poner = m; ponerNombre = n; double[] c = m.caja(); v.fantasma = new ArrayList<>(); if (m.piezas.size() < 60) for (Pieza q : m.piezas) { double[] k = q.m.clone(); k[4] -= c[0]; k[5] -= c[1]; for (co.jose.chpdxf.Anillo a : q.b.anillos) for (Curva z : a.tramos) v.fantasma.addAll(z.mover(k)); } pintarTabs(); punto(n + " · toque dónde va su esquina de abajo a la izquierda (o el 0,0)", -1); }

    private void libreria() {
        cmd = ""; pintarTabs(); preguntar("Librería: " + (lib.todos.isEmpty() ? "todavía no la he visto" : lib.todos.size() + " piezas"), new String[]{"Actualizar (si convirtió más planos)", "Escoger otra carpeta", "Cerrar"}, i -> {
            if (i == 0) { if (lib.carpeta() == null) { startActivityForResult(LibreriaDxf.pedir(), LibreriaDxf.PEDIR); return; } int antes = lib.todos.size(); di("Buscando en su librería…"); lib.buscar(n -> reposo(n > antes ? "Llegaron " + (n - antes) + " piezas nuevas" : "Librería al día: " + n + " piezas")); }
            else if (i == 1) startActivityForResult(LibreriaDxf.pedir(), LibreriaDxf.PEDIR); else reposo(null); });
    }
    @Override protected void onActivityResult(int q, int r, Intent i) { super.onActivityResult(q, r, i); if (q != LibreriaDxf.PEDIR) return; if (r != RESULT_OK || i == null || i.getData() == null) { reposo(null); return; } lib.quedo(i.getData()); di("Buscando su librería…"); String s = insertarLuego; insertarLuego = null; lib.buscar(n -> { if (n == 0) { reposo(null); falla("Esa carpeta no tiene DXF"); return; } aviso("Librería lista: " + n + " piezas"); if (s != null) empezarInsert(s); else reposo(null); }); }

    // ==================================================================
    //  Modificar: el original no se toca, sale otro archivo
    // ==================================================================

    private void modificar(int id) {
        if (afuera != null) { aviso("Primero termine el perfil que está modificando"); return; } Plan2.Ent e = v.p.ents.get(id); String n = e.b.ref(); EditText et = campo(lib.propuesta(n));
        AlertDialog a = new AlertDialog.Builder(this).setTitle("El original no se toca").setMessage(n + " queda igual. Se hace un archivo nuevo con otra referencia:").setView(et).setPositiveButton("Crear", null).setNegativeButton("Cancelar", (x, y) -> reposo(null)).setOnCancelListener(x -> reposo(null)).show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(z -> { String s = et.getText().toString().trim().replaceAll("[\\\\/:*?\"<>|\\t]+", "_"); if (s.isEmpty()) return; if (LibreriaDxf.llano(s).equals(LibreriaDxf.llano(n)) || lib.existe(s)) { et.setError("Ya hay uno con ese nombre. Escriba otro"); return; } a.dismiss(); entrarPerfil(id, s); });
    }
    private void entrarPerfil(int id, String s) {
        soltar(); limpiarComando(); recordar(); Plan2.Ent e = v.p.ents.get(id); afuera = v.p; sucioAfuera = sucio; refNueva = s; molde = e.b; idModif = id; Plan2 n = new Plan2(); n.nombre = s; double[] c = e.b.caja(); Plan2.Ent k = n.bloque(e.b, new double[]{1, 0, 0, 1, -c[0], -c[1]}); n.descomponer(k); v.p = n; atrasAfuera.clear(); atrasAfuera.addAll(atras); atras.clear(); adelante.clear(); btnFin.setText("✔\nGUARDAR"); btnFin.setContentDescription("Guardar perfil"); v.elegida = -1; v.cambio(); v.post(() -> v.todo()); reposo("Está cambiando " + s);
    }
    private void volverAfuera() { v.p = afuera; afuera = null; sucio = sucioAfuera; atras.clear(); atras.addAll(atrasAfuera); adelante.clear(); btnFin.setText("✔\nFINALIZAR"); btnFin.setContentDescription("FINALIZAR"); v.elegida = -1; v.cambio(); v.post(() -> v.todo()); }
    private void salirPerfil() { preguntar("¿Qué hago con " + refNueva + "?", new String[]{"Guardarlo", "Salir sin guardar", "Seguir cambiándolo"}, i -> { if (i == 0) guardarPerfil(); else if (i == 1) { volverAfuera(); reposo("No se guardó nada"); } }); }
    private void guardarPerfil() {
        Bloque b = v.p.perfil(refNueva, molde); if (b == null) { if (v.p.abierto != null) { v.puntos.clear(); v.puntos.add(v.p.abierto); v.modo = VistaPlan2.PUNTO; v.invalidate(); h.postDelayed(() -> { if (cmd.isEmpty()) { v.puntos.clear(); v.modo = VistaPlan2.LIBRE; v.invalidate(); } }, 6000); } falla(v.p.error + ". Le marqué dónde con un punto verde"); return; }
        try { lib.guardarNuevo(b); } catch (Exception e) { falla("No se pudo guardar: " + e.getMessage()); return; } int id = idModif; String viejo = molde.ref(); volverAfuera(); reposo(b.nombre + " guardado como archivo nuevo"); Plan2 p = v.p; int n = 0; for (Plan2.Ent o : p.ents.values()) if (o.intocable() && o.b.ref().equals(viejo)) n++; int nn = n;
        preguntar(b.nombre + " quedó guardado. ¿Lo cambio en este plano?", nn > 1 ? new String[]{"Cambiar solo este", "Cambiar los " + nn + " iguales", "Dejar el original"} : new String[]{"Cambiarlo", "Dejar el original"}, i -> { if (i == (nn > 1 ? 2 : 1)) return; Plan2 z = foto(); for (Plan2.Ent o : new ArrayList<>(p.ents.values())) if (o.id == id || (i == 1 && o.intocable() && o.b.ref().equals(viejo))) cambiarBloque(o, b); hecho(z); aviso("Cambiado. Revise los amarres de esa pieza"); });
    }
    /** La pieza nueva entra en el mismo sitio, con la esquina de abajo a la izquierda donde estaba. Los amarres a bordes que ya no son los mismos se sueltan. */
    private void cambiarBloque(Plan2.Ent o, Bloque b) {
        double[] m = o.matriz(), k = o.b.caja(), c = b.caja(); List<Curva> va = new ArrayList<>(o.bordes()); double wx = co.jose.chpdxf.M.x(m, k[0], k[1]), wy = co.jose.chpdxf.M.y(m, k[0], k[1]); o.b = b; o.bordes = null; o.cx = (c[0] + c[2]) / 2; o.cy = (c[1] + c[3]) / 2; double[] q = o.matriz(); Plan2.mover(o, wx - co.jose.chpdxf.M.x(q, c[0], c[1]), wy - co.jose.chpdxf.M.y(q, c[0], c[1]));
        List<Curva> nb = o.bordes(); for (int i = v.p.amarres.size() - 1; i >= 0; i--) { Plan2.Amarre a = v.p.amarres.get(i); if (!a.toca(o.id)) continue; boolean va2 = true; for (int j = 0; j < a.r.length; j++) if (a.r[j].e == o.id && a.r[j].s >= 0) { Curva x = va.get(a.r[j].s); int mejor = -1; double dm = 0.02; for (int s = 0; s < nb.size(); s++) { Curva y = nb.get(s); if (x.arco() != y.arco()) continue; double w; if (x.arco()) w = Math.hypot(x.cx - k[0] - y.cx + c[0], x.cy - k[1] - y.cy + c[1]) + Math.abs(x.r - y.r); else { double[] l = {y.x1 - c[0], y.y1 - c[1], y.x2 - c[0], y.y2 - c[1]}; w = Math.max(Math.abs(Plan2.lado(l, x.x1 - k[0], x.y1 - k[1])), Math.abs(Plan2.lado(l, x.x2 - k[0], x.y2 - k[1]))); } if (w < dm) { dm = w; mejor = s; } } if (mejor < 0) va2 = false; else a.r[j] = new Plan2.Ref(o.id, mejor); } if (!va2) v.p.amarres.remove(i); }
    }

    // ==================================================================
    //  guardar, abrir, recuperar
    // ==================================================================

    private static final String DONDE = Environment.DIRECTORY_DOWNLOADS + "/MiBarra/ChpWork/Planos/";
    private void guardar(Runnable luego) { if (v.p.nombre.isEmpty()) { guardarComo(luego); return; } escribir(v.p.nombre, luego); }
    private void guardarComo(Runnable luego) { EditText et = campo(v.p.nombre.isEmpty() ? "Plano " + new java.text.SimpleDateFormat("dd-MM-yy HH.mm", java.util.Locale.US).format(new java.util.Date()) : v.p.nombre); new AlertDialog.Builder(this).setTitle("¿Con qué nombre lo guardo?").setView(et).setPositiveButton("Guardar", (a, b) -> { String s = et.getText().toString().trim().replaceAll("[\\\\/:*?\"<>|]+", "_"); if (!s.isEmpty()) { v.p.nombre = s; escribir(s, luego); } }).setNegativeButton("Cancelar", null).show(); }
    private void escribir(String n, Runnable luego) {
        try { String t = PlanoDxf.escribir(v.p); Uri u = null; try (Cursor q = getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, new String[]{MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[]{n + ".dxf", DONDE}, null)) { if (q != null && q.moveToFirst()) u = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, q.getString(0)); }
            if (u == null) { ContentValues c = new ContentValues(); c.put(MediaStore.MediaColumns.DISPLAY_NAME, n + ".dxf"); c.put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream"); c.put(MediaStore.MediaColumns.RELATIVE_PATH, DONDE); u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c); } if (u == null) throw new Exception("el celular no dejó"); try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) { o.write(t.getBytes(StandardCharsets.UTF_8)); }
            sucio = false; recordar(); pintarTitulo(); di("Guardado en Descargas/MiBarra/ChpWork/Planos"); aviso("Guardado: " + n); if (luego != null) luego.run(); } catch (Exception e) { falla("No se pudo guardar: " + e.getMessage()); }
    }
    private void abrir() {
        List<String> n = new ArrayList<>(), id = new ArrayList<>(); try (Cursor q = getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME}, MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[]{DONDE}, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) { while (q != null && q.moveToNext()) if (q.getString(1).endsWith(".dxf")) { id.add(q.getString(0)); n.add("📄  " + q.getString(1).replaceAll("\\.dxf$", "")); } } catch (Exception ignored) { } n.add("📂  Buscar otro archivo DXF…");
        new AlertDialog.Builder(this).setTitle("Abrir plano").setItems(n.toArray(new String[0]), (a, i) -> { if (i == id.size()) { startActivity(new Intent(this, VisorDxf.class)); return; } try (InputStream in = getContentResolver().openInputStream(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.get(i)))) { Plan2 p = PlanoDxf.leer(todo(in)); if (p == null) throw new Exception("no es un plano de ChpWork"); if (p.nombre.isEmpty()) p.nombre = n.get(i).substring(4).trim(); pendiente = p; recibir(); } catch (Exception e) { falla("No se pudo abrir: " + e.getMessage()); } }).show();
    }
    private static String todo(InputStream in) throws Exception { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[32768]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return new String(o.toByteArray(), StandardCharsets.UTF_8); }
    /** Si el celular cierra la app, el plano se recupera solo. */
    private static final java.util.concurrent.ExecutorService guardador = java.util.concurrent.Executors.newSingleThreadExecutor();
    private void recordar() { Plan2 p = (afuera != null ? afuera : v.p).copia(); String su = (afuera != null ? sucioAfuera : sucio) ? "1" : "0"; File dir = getFilesDir(); guardador.execute(() -> { try { File f = new File(dir, "plano_actual.json"), x = new File(dir, "plano_actual.tmp"); try (FileOutputStream o = new FileOutputStream(x)) { o.write(su.getBytes()); o.write(p.json().getBytes(StandardCharsets.UTF_8)); } x.renameTo(f); } catch (Exception | OutOfMemoryError ignored) { } }); }
    private void recuperar() { try (InputStream in = new FileInputStream(new File(getFilesDir(), "plano_actual.json"))) { String s = todo(in); v.p = Plan2.deJson(s.substring(1)); sucio = s.charAt(0) == '1'; v.cambio(); } catch (Exception ignored) { } }

    private void cerrar() {
        if (afuera != null) { salirPerfil(); return; } if (!sucio || v.p.vacio()) { finishAndRemoveTask(); return; }
        preguntar("¿Guardo el plano antes de cerrar?", new String[]{"Guardar y cerrar", "Cerrar sin guardar en archivo", "Seguir dibujando"}, i -> { if (i == 0) guardar(this::finishAndRemoveTask); else if (i == 1) finishAndRemoveTask(); });
    }

    // ==================================================================
    //  menú
    // ==================================================================

    private void menu() {
        if (pregunta != null) quitarPregunta(); String[] n = {"🆕  Plano nuevo", "📂  Abrir plano", "💾  Guardar", "💾  Guardar con otro nombre", "🖨  Imprimir o enviar", "🧲  Ayudas (imanes)", "📚  Librería de INSERT", (v.verAmarres ? "☑" : "☐") + "  Ver los amarres en amarillo", (v.conFondo ? "☑" : "☐") + "  Ver líneas del fondo", "▶  Aprender (videos)", "❓  Ayuda", "🔩  Ir a Sólidos (ChpWork)", "🎨  Color del fondo", "👁  Ver el plano tal cual (hoja y piezas)"};
        new AlertDialog.Builder(this).setTitle("Plano " + NucleoActivity.VERSION).setItems(n, (a, i) -> { if (afuera != null && (i < 5)) { aviso("Primero termine el perfil que está modificando"); return; } switch (i) {
            case 0: if (sucio && !v.p.vacio()) preguntar("¿Guardo el plano que tiene?", new String[]{"Guardarlo y empezar otro", "Empezar otro sin guardar", "Seguir con este"}, k -> { if (k == 0) guardar(() -> abrirPlan(new Plan2(), false)); else if (k == 1) abrirPlan(new Plan2(), false); }); else abrirPlan(new Plan2(), false); break;
            case 1: abrir(); break; case 2: guardar(null); break; case 3: guardarComo(null); break; case 4: if (v.p.vacio()) aviso("Todavía no hay nada dibujado"); else { reposo(null); new EnvioDxf(this, pr).abrir(v.p.montaje(), v.p, v.conFondo); } break;
            case 5: imanes(); break; case 6: libreria(); break; case 7: v.verAmarres = !v.verAmarres; pr.edit().putBoolean("verAm", v.verAmarres).apply(); v.invalidate(); break; case 8: v.conFondo = !v.conFondo; pr.edit().putBoolean("fondo", v.conFondo).apply(); v.invalidate(); break; case 9: Aprender.lista(this); break; case 10: ayuda(); break; case 12: fondo(); break; case 13: if (VisorDxf.ultimo == null) aviso("Primero abra un plano DXF"); else startActivity(new Intent(this, VisorDxf.class).putExtra("ver", true)); break; default: startActivity(new Intent(this, NucleoActivity.class)); } }).show();
    }
    static final int[] FONDOS = {0xFF000000, 0xFF30343A, 0xFF0A1C3C, 0xFFFFFFFF}; static final String[] NFONDOS = {"Negro", "Gris oscuro", "Azul oscuro", "Blanco"};
    private void fondo() { int k = 0, ya = pr.getInt("fondoColor", Color.BLACK); for (int i = 0; i < 4; i++) if (FONDOS[i] == ya) k = i; new AlertDialog.Builder(this).setTitle("Color del fondo").setSingleChoiceItems(NFONDOS, k, (a, i) -> { pr.edit().putInt("fondoColor", FONDOS[i]).apply(); v.fondo(FONDOS[i]); a.dismiss(); }).show(); }
    private void imanes() { String[] k = {"END", "MID", "CEN", "INT", "PER", "QUA", "NEA"}, n = {"END · la punta", "MID · la mitad", "CEN · el centro del círculo", "INT · donde se cruzan", "PER · perpendicular", "QUA · los cuatro lados del círculo", "NEA · cualquier punto de la línea"}; boolean[] on = new boolean[k.length]; for (int i = 0; i < k.length; i++) on[i] = v.imanes.contains(k[i]); new AlertDialog.Builder(this).setTitle("Ayudas (imanes)").setMultiChoiceItems(n, on, (a, i, b) -> { if (b) v.imanes.add(k[i]); else v.imanes.remove(k[i]); pr.edit().putString("imanes", String.join(",", v.imanes)).apply(); }).setPositiveButton("Listo", null).show(); }
    private void ayuda() { new AlertDialog.Builder(this).setTitle("Ayuda del Plano").setMessage("• Toque una pieza: sale el cuadro con sus medidas y sus amarres. Toque el número para cambiarlo, o la ✕ para quitar el amarre.\n\n• INSERT: escriba o diga la referencia (PX-101, o solo 101) y toque dónde va.\n\n• Los perfiles de la librería no se cambian. «Modificar» hace un archivo nuevo con otra referencia.\n\n• Separar: toque la línea que se mueve, después la que queda quieta, y diga la distancia.\n\n• Centrar: toque lo que va en la mitad y después las dos piezas de los lados.\n\n• En los demás amarres, la primera que toca es la que manda.\n\n• Acotar: una línea y ENTER da el largo; dos líneas dan la distancia o el ángulo.\n\n• Con dos dedos se acerca y se corre la hoja. «Todo» muestra el dibujo completo.\n\n• Ventana: arrastre el dedo para coger varias, y después toque MOVE, COPY, ERASE, SCALE o LAYER.\n\n• LAYER: prenda y apague capas, o escoja en cuál dibujar.\n\n• Las cotas que ya traía el plano son dibujo: se mueven y se borran, pero no cambian solas. Las que usted pone con «Acotar» sí mandan.\n\n• HATCH y AREA: toque adentro de una figura cerrada.\n\n• Guardar deja su plano corregido en Descargas/MiBarra/ChpWork/Planos. El archivo original no se toca.\n\n• El color del fondo se cambia en ☰.\n\n• FINALIZAR termina el comando; si no hay comando, guarda el plano.").setPositiveButton("Entendido", null).show(); }

    // ==================================================================
    //  Alex
    // ==================================================================

    private void teclaAlex() { if (alex.activo) { alex.apagar(); return; } if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) { requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC); return; } alex.encender(); }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { super.onRequestPermissionsResult(q, p, r); if (q == MIC && r.length > 0 && r[0] == 0) alex.encender(); }

    private static final String[] CIFRAS = {"cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez"};
    private static String cifras(String n) { String s = " " + n + " "; for (int i = 0; i < CIFRAS.length; i++) s = s.replace(" " + CIFRAS[i] + " ", " " + i + " "); return s.replaceAll("(\\d) (?:coma|punto) (\\d)", "$1.$2").replaceAll("(\\d) milimetros?", "$1").trim(); }
    /** «cero coma dos» → 0.2; null si no hay número. */
    static Double numeroDicho(String t) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("-?\\d+(?:[.,]\\d+)?").matcher(cifras(Alex2.normal(t)).replace("menos ", "-")); return m.find() ? Double.valueOf(m.group().replace(',', '.')) : null; }

    private void voz(String t) {
        String n = Alex2.normal(t).replaceFirst("^alex[, ]*", ""); tec.linea.ponerAviso("Alex oyó: «" + t + "»"); Double q = numeroDicho(n);
        if (opciones != null) { if (q != null && q >= 1 && q <= nOpciones) { IntConsumer f = opciones; int k = (int) (double) q - 1; quitarPregunta(); f.accept(k); } else alex.vista.decir("Diga 1 a " + nOpciones); return; }
        if (n.matches(".*\\b(finalizar|terminar|listo|enter)\\b.*")) { if (pido != null || !cmd.isEmpty()) entra(""); else finalizar(); return; } if (n.matches(".*\\b(cancelar|escape)\\b.*")) { reposo("Cancelado"); return; } if (n.contains("deshacer") || n.contains("deshaz")) { deshacer(); return; } if (n.contains("ver todo") || n.equals("todo") || n.contains("zoom")) { v.todo(); return; } if (n.contains("operaciones")) { operaciones(); return; } if (n.contains("guardar")) { guardar(null); return; }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(?:insert\\w*|traiga|ponga)\\b(?: el| la| un| una)?(?: perfil| pieza)? ?(.*)").matcher(n); if (m.find()) { empezarInsert(cifras(m.group(1))); return; }
        if (n.matches(".*\\bsepar\\w*.*")) { if (q != null) { ultSep = q; } empezar("Separar"); return; } if (n.matches(".*\\bcentr(e|ar|ala|elo|alo)\\b.*")) { empezar("Centrar"); return; } if (n.contains("vidrio")) { empezar("Vidrio"); return; }
        if (pido != null && q != null) { pido.accept(q); return; } if (cmd.equals("INSERT") && poner == null) { empezarInsert(cifras(n)); return; }
        for (String w : n.split("\\s+")) for (String[] a : ALIAS) for (int i = 1; i < a.length; i++) if (a[i].length() > 3 && w.startsWith(a[i].substring(0, a[i].length() - 1))) { empezar(a[0]); return; } for (String w : n.split("\\s+")) for (String a : AMARRES) if (w.length() > 3 && Alex2.normal(a).replace(".", "").startsWith(w.substring(0, Math.min(w.length(), 6)))) { empezar(a); return; }
        if (v.modo == VistaPlan2.PUNTO && (n.contains("cero cero") || n.contains("origen") || n.equals("0 0") || n.equals("00"))) { punto(0, 0, null); return; } if (v.modo == VistaPlan2.PUNTO && n.matches(".*\\d.* (a|por) .*\\d.*")) { entra(cifras(n).replaceAll(" ?grados?", "").replaceAll(" a ", "<").replaceAll(" por ", ",").replaceAll("[^0-9.,<-]", "")); return; } alex.vista.decir("No le entendí");
    }

    // ==================================================================
    //  piezas de la pantalla
    // ==================================================================

    private int dp(float x) { return Math.round(x * d); }
    private TextView t(String s, float z, int c, boolean n) { TextView q = new TextView(this); q.setText(s); q.setTextSize(z); q.setTextColor(c); if (n) q.setTypeface(Typeface.DEFAULT_BOLD); return q; }
    private GradientDrawable caja(int fondo, int borde, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fondo); g.setCornerRadius(r * d); if (borde != 0) g.setStroke(dp(1.1f), borde); return g; }
    private View linea() { View q = new View(this); q.setBackgroundColor(Color.BLACK); q.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1))); return q; }
    private TextView boton(String s, int c, Runnable r) { TextView b = t(s, 17, Color.WHITE, true); b.setGravity(Gravity.CENTER); b.setBackground(caja(c, 0, 9)); b.setPadding(dp(12), dp(11), dp(12), dp(11)); b.setOnClickListener(q -> r.run()); return b; }
}
