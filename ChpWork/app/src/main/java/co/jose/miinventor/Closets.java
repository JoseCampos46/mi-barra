package co.jose.miinventor;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v8.7 · 🚪 Clósets paramétricos: luz entre muro y muro, alto, fondo y tablero; cuerpos de izquierda a derecha
 * (cada uno con su luz libre); maletero arriba; puertas batientes, corredizas o sin puertas.
 * Sale: despiece (a Corte Madera), materiales con herrajes y la UBICACIÓN de bisagras y manijas.
 * Cada clóset es su archivo (carpeta del trabajo / Madera / _closets).
 */
final class Closets {

    static final String[] TIPOS = {"Colgador largo", "Colgador doble (2 barras)", "Entrepaños", "Cajonero + colgador", "Zapatero"};
    static final String[] PUERTAS = {"Batientes (con bisagras)", "Corredizas (con riel)", "Sin puertas"};

    static final class Cuerpo {
        int tipo; double luz;
        Cuerpo(int t, double l) { tipo = t; luz = l; }
    }

    static final class Clo {
        String nombre = "Clóset 1";
        double luz = 2000, alto = 2400, fondo = 600, tablero = 15, maletero = 400, zocalo = 80;
        int puertas = 0;
        final List<Cuerpo> cuerpos = new ArrayList<>();

        /** Ancho exterior que ocupan los cuerpos: luces libres + tableros. */
        double usado() { double s = tablero * (cuerpos.size() + 1); for (Cuerpo c : cuerpos) s += c.luz; return s; }
        double zPiso() { return zocalo; }                                   // cara de abajo del piso
        double zTecho() { return alto - tablero; }                          // cara de abajo del techo
        double zMaletero() { return maletero > 0 ? alto - tablero - maletero - tablero : zTecho(); }  // cara de abajo de la tabla del maletero
        double altoCuerpo() { return zMaletero() - (zocalo + tablero); }    // luz libre de alto de cada cuerpo

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("n", nombre); o.put("luz", luz); o.put("alto", alto); o.put("fondo", fondo); o.put("tab", tablero);
            o.put("mal", maletero); o.put("zoc", zocalo); o.put("pu", puertas);
            JSONArray a = new JSONArray();
            for (Cuerpo c : cuerpos) a.put(new JSONArray().put(c.tipo).put(c.luz));
            o.put("c", a);
            return o;
        }

        static Clo de(JSONObject o) {
            Clo k = new Clo();
            k.nombre = o.optString("n", k.nombre); k.luz = o.optDouble("luz", 2000); k.alto = o.optDouble("alto", 2400);
            k.fondo = o.optDouble("fondo", 600); k.tablero = o.optDouble("tab", 15); k.maletero = o.optDouble("mal", 400);
            k.zocalo = o.optDouble("zoc", 80); k.puertas = o.optInt("pu", 0);
            JSONArray a = o.optJSONArray("c");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONArray c = a.optJSONArray(i);
                if (c != null) k.cuerpos.add(new Cuerpo(c.optInt(0), c.optDouble(1, 600)));
            }
            return k;
        }
    }

    private static double r1(double x) { return Math.round(x * 10) / 10.0; }
    private static String n(double v) { return Pieza.n((float) r1(v)); }

    /** Cuántas bisagras lleva una puerta según su alto. */
    static int bisagras(double alto) { return alto <= 900 ? 2 : alto <= 1600 ? 3 : alto <= 2000 ? 4 : 5; }

    /** Dónde van las bisagras (medido desde abajo de la puerta): a 100 mm de cada punta y las demás repartidas. */
    static String ubicaBisagras(double alto) {
        int k = bisagras(alto);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k; i++) {
            double z = 100 + (alto - 200) * i / (k - 1);
            if (i > 0) sb.append(", ");
            sb.append(n(z));
        }
        return sb.toString();
    }

    /** Las puertas de un cuerpo: una si la luz es hasta 600, dos si es más. */
    static int hojas(Cuerpo c) { return c.luz <= 600 ? 1 : 2; }

    /** Despiece en tablero del grueso escogido (nombre, largo, ancho, cuántas, canto). */
    static List<Gabinetes.Pz> despiece(Clo k, List<String> aparte) {
        List<Gabinetes.Pz> r = new ArrayList<>();
        double t = k.tablero, D = k.fondo, A = k.alto;
        double interior = k.usado() - 2 * t;
        int nc = k.cuerpos.size();
        r.add(new Gabinetes.Pz("Lateral", A, D, 2, "F"));
        r.add(new Gabinetes.Pz("Techo", r1(interior), D, 1, "F"));
        r.add(new Gabinetes.Pz("Piso", r1(interior), D, 1, "F"));
        if (k.maletero > 0) r.add(new Gabinetes.Pz("Tabla del maletero", r1(interior), D, 1, "F"));
        if (nc > 1) r.add(new Gabinetes.Pz("División", r1(k.altoCuerpo()), D, nc - 1, "F"));
        if (k.zocalo > 0) r.add(new Gabinetes.Pz("Zócalo (frente)", r1(interior), r1(k.zocalo), 1, "F"));
        double hc = k.altoCuerpo();
        int i = 1;
        for (Cuerpo c : k.cuerpos) {
            String s = "C" + i++;
            double w = c.luz, ent = r1(D - 20);
            switch (c.tipo) {
                case 0:
                    r.add(new Gabinetes.Pz(s + " entrepaño", r1(w), ent, 1, "F"));
                    aparte.add(s + ": 1 tubo colgador de " + n(w) + " mm a " + n(hc - 60) + " mm del piso del cuerpo");
                    break;
                case 1:
                    r.add(new Gabinetes.Pz(s + " entrepaño", r1(w), ent, 1, "F"));
                    aparte.add(s + ": 2 tubos colgadores de " + n(w) + " mm, a " + n(hc - 60) + " y " + n(hc / 2 - 60) + " mm del piso del cuerpo");
                    break;
                case 2: {
                    int ne = (int) Math.max(1, Math.floor(hc / 350) - 1);
                    r.add(new Gabinetes.Pz(s + " entrepaño", r1(w), ent, ne, "F"));
                    aparte.add(s + ": " + ne + " entrepaños, uno cada " + n((hc - ne * t) / (ne + 1)) + " mm");
                    break;
                }
                case 3: {
                    double hCaj = 180, frente = 3 * hCaj + 2 * 3;
                    r.add(new Gabinetes.Pz(s + " tapa del cajonero", r1(w), ent, 1, "F"));
                    r.add(new Gabinetes.Pz(s + " frente de cajón", r1(hCaj), r1(w - 4), 3, "F A I D"));
                    double lado = Math.floor((D - 50) / 50) * 50;
                    r.add(new Gabinetes.Pz(s + " costado de cajón", lado, 150, 6, ""));
                    r.add(new Gabinetes.Pz(s + " trasera y delantera de cajón", r1(w - 26 - 2 * t), 150, 6, ""));
                    aparte.add(s + ": 3 cajones (frente de " + n(frente) + " mm en total) · 3 pares de correderas de " + n(lado) + " mm · pisos de cajón en triplex 4 mm de " + n(w - 26) + " × " + n(lado));
                    aparte.add(s + ": 1 tubo colgador de " + n(w) + " mm a " + n(hc - 60) + " mm del piso del cuerpo");
                    break;
                }
                default: {
                    int ne = (int) Math.max(1, Math.floor(hc / 200) - 1);
                    r.add(new Gabinetes.Pz(s + " repisa de zapatos", r1(w), ent, ne, "F"));
                    aparte.add(s + ": " + ne + " repisas para zapatos, una cada " + n((hc - ne * t) / (ne + 1)) + " mm");
                }
            }
        }
        // puertas
        double hPuerta = k.maletero > 0 ? k.zMaletero() + t / 2 - k.zocalo - 3 : A - k.zocalo - 3;
        double hMal = k.maletero > 0 ? A - (k.zMaletero() + t / 2) - 3 : 0;
        if (k.puertas == 0) {
            int j = 1;
            for (Cuerpo c : k.cuerpos) {
                int h = hojas(c);
                double ancho = r1((c.luz + t) / h - 3);
                r.add(new Gabinetes.Pz("C" + j + " puerta", r1(hPuerta), ancho, h, "F A I D"));
                if (hMal > 50) r.add(new Gabinetes.Pz("C" + j + " puerta del maletero", r1(hMal), ancho, h, "F A I D"));
                j++;
            }
        } else if (k.puertas == 1) {
            int hojas = k.usado() > 2400 ? 3 : 2;
            double ancho = r1((k.usado() - 2 * t) / hojas + 40);
            r.add(new Gabinetes.Pz("Hoja corrediza", r1(A - k.zocalo - 2 * t - 25), ancho, hojas, "F A I D"));
            aparte.add("Riel superior e inferior para corredizas: " + n(k.usado() - 2 * t) + " mm cada uno · " + hojas + " juegos de ruedas · las hojas se traslapan 40 mm");
        }
        aparte.add("Fondo (triplex 4 mm): " + n(k.usado()) + " × " + n(A - k.zocalo) + " × 1");
        if (Math.abs(k.usado() - k.luz) > 0.5) aparte.add("⚠ Los cuerpos suman " + n(k.usado()) + " mm y la luz entre muros es " + n(k.luz) + " mm");
        return r;
    }

    // =====================================================================
    //                              La pantalla
    // =====================================================================

    private final InventorActivity act;
    private final File carpeta;
    private Clo k;

    Closets(InventorActivity act) {
        this.act = act;
        this.carpeta = new File(act.carpetaDe("Madera"), "_closets");
        if (!carpeta.exists()) carpeta.mkdirs();
    }

    void abrir() {
        File[] fs = carpeta.listFiles(x -> x.getName().endsWith(".json"));
        List<File> l = new ArrayList<>();
        if (fs != null) for (File f : fs) l.add(f);
        l.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String[] it = new String[l.size() + 1];
        it[0] = "➕ Clóset nuevo (entre muro y muro)";
        for (int i = 0; i < l.size(); i++) it[i + 1] = "🚪 " + l.get(i).getName().replace(".json", "");
        new AlertDialog.Builder(act).setTitle("🚪 Clósets · librería").setItems(it, (d, w) -> {
            if (w == 0) {
                k = new Clo();
                k.cuerpos.add(new Cuerpo(3, 800));
                k.cuerpos.add(new Cuerpo(2, 500));
                k.cuerpos.add(new Cuerpo(1, 640));
                k.luz = k.usado();
                int n = 1;
                while (new File(carpeta, "Clóset " + n + ".json").exists()) n++;
                k.nombre = "Clóset " + n;
                pantalla();
            } else {
                try { k = Clo.de(new JSONObject(Ui.leer(l.get(w - 1)))); pantalla(); }
                catch (Exception e) { Ui.aviso(act, "No se pudo abrir ese clóset"); }
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    private void guardar() {
        try { Ui.escribir(new File(carpeta, Ui.limpio(k.nombre) + ".json"), k.json().toString()); }
        catch (Exception e) { Ui.aviso(act, "No se pudo guardar"); }
    }

    private boolean verPuertas = false;

    /** Las cajas del clóset para la vista 3D (x a lo ancho, y hacia el fondo, z para arriba). */
    private void armar(List<Cajas3D.Caja> cs, List<float[][]> rs) {
        float t = (float) k.tablero, D = (float) k.fondo, A = (float) k.alto, W = (float) k.usado(), Z = (float) k.zocalo;
        int madera = 0xFFA1683A, interior = 0xFFD7B48A;
        cs.add(new Cajas3D.Caja(0, 0, 0, t, D, A, madera));
        cs.add(new Cajas3D.Caja(W - t, 0, 0, W, D, A, madera));
        cs.add(new Cajas3D.Caja(t, 0, A - t, W - t, D, A, madera));
        cs.add(new Cajas3D.Caja(t, 0, Z, W - t, D, Z + t, madera));
        if (Z > 0) cs.add(new Cajas3D.Caja(t, 20, 0, W - t, 20 + t, Z, 0xFF424242));
        float zm = (float) k.zMaletero();
        if (k.maletero > 0) cs.add(new Cajas3D.Caja(t, 0, zm, W - t, D, zm + t, madera));
        cs.add(new Cajas3D.Caja(0, D, 0, W, D + 4, A, 0xFF8D6E63));   // fondo
        float x = t, hc = (float) k.altoCuerpo(), z0 = Z + t;
        for (int i = 0; i < k.cuerpos.size(); i++) {
            Cuerpo c = k.cuerpos.get(i);
            float w = (float) c.luz;
            switch (c.tipo) {
                case 0:
                    cs.add(new Cajas3D.Caja(x, 10, z0 + hc - 300 - t, x + w, D - 10, z0 + hc - 300, interior));
                    rs.add(Cajas3D.raya(new float[]{x, D / 2, z0 + hc - 360}, new float[]{x + w, D / 2, z0 + hc - 360}, 0xB0BEC5));
                    break;
                case 1:
                    cs.add(new Cajas3D.Caja(x, 10, z0 + hc / 2 - t, x + w, D - 10, z0 + hc / 2, interior));
                    rs.add(Cajas3D.raya(new float[]{x, D / 2, z0 + hc - 60}, new float[]{x + w, D / 2, z0 + hc - 60}, 0xB0BEC5));
                    rs.add(Cajas3D.raya(new float[]{x, D / 2, z0 + hc / 2 - 60}, new float[]{x + w, D / 2, z0 + hc / 2 - 60}, 0xB0BEC5));
                    break;
                case 2: case 4: {
                    int ne = (int) Math.max(1, Math.floor(hc / (c.tipo == 2 ? 350 : 200)) - 1);
                    float paso = (hc - ne * t) / (ne + 1);
                    for (int j = 1; j <= ne; j++) { float zz = z0 + paso * j + t * (j - 1); cs.add(new Cajas3D.Caja(x, 10, zz, x + w, D - 10, zz + t, interior)); }
                    break;
                }
                default: {
                    for (int j = 0; j < 3; j++) cs.add(new Cajas3D.Caja(x + 2, 2, z0 + j * 183, x + w - 2, 2 + t, z0 + j * 183 + 180, 0xFFC08A55));
                    cs.add(new Cajas3D.Caja(x, 10, z0 + 555, x + w, D - 10, z0 + 555 + t, interior));
                    rs.add(Cajas3D.raya(new float[]{x, D / 2, z0 + hc - 60}, new float[]{x + w, D / 2, z0 + hc - 60}, 0xB0BEC5));
                }
            }
            x += w;
            if (i < k.cuerpos.size() - 1) { cs.add(new Cajas3D.Caja(x, 0, z0, x + t, D, z0 + hc, madera)); x += t; }
        }
        if (verPuertas && k.puertas == 0) {
            float xx = 0;
            for (Cuerpo c : k.cuerpos) {
                int h = hojas(c);
                float ancho = (float) ((c.luz + t) / h - 3), ztop = k.maletero > 0 ? zm + t / 2 : A;
                for (int j = 0; j < h; j++) {
                    float a0 = xx + t / 2 + j * (ancho + 3) + 1.5f;
                    cs.add(new Cajas3D.Caja(a0, -t - 2, Z + 1.5f, a0 + ancho, -2, ztop - 1.5f, 0xE0B07A48));
                    float mx = j == h - 1 && h == 2 ? a0 + 50 : a0 + ancho - 50;
                    if (h == 1) mx = a0 + ancho - 50;
                    rs.add(Cajas3D.raya(new float[]{mx, -t - 4, Z + 950}, new float[]{mx, -t - 4, Z + 1150}, 0x212121));
                    if (k.maletero > 0) cs.add(new Cajas3D.Caja(a0, -t - 2, ztop + 1.5f, a0 + ancho, -2, A - 1.5f, 0xE0B07A48));
                }
                xx += c.luz + t;
            }
        } else if (verPuertas && k.puertas == 1) {
            int hojas = k.usado() > 2400 ? 3 : 2;
            float ancho = (float) ((k.usado() - 2 * t) / hojas + 40);
            for (int j = 0; j < hojas; j++) {
                float a0 = t + j * (ancho - 40), y = (j % 2 == 0) ? -2 * t - 10 : -t - 4;
                cs.add(new Cajas3D.Caja(a0, y, Z + t, a0 + ancho, y + t, A - t - 10, 0xE09E7B5A));
            }
        }
    }

    private void cotas(Canvas c, Cajas3D v) {
        float d = act.getResources().getDisplayMetrics().density;
        float t = (float) k.tablero, A = (float) k.alto, W = (float) k.usado();
        float[] a = v.pantalla(0, 0, A), b = v.pantalla(W, 0, A);
        v.cotaH(c, a[0], b[0], a[1] - 18 * d, "total " + n(W));
        float x = t;
        float yb = v.pantalla(0, 0, 0)[1] + 16 * d;
        for (Cuerpo cu : k.cuerpos) {
            float[] p0 = v.pantalla(x, 0, 0), p1 = v.pantalla(x + (float) cu.luz, 0, 0);
            v.cotaH(c, p0[0], p1[0], yb, n(cu.luz));
            x += cu.luz + t;
        }
        float[] z0 = v.pantalla(W, 0, 0), z1 = v.pantalla(W, 0, A);
        v.cotaV(c, z0[0] + 20 * d, z1[1], z0[1], n(A));
        float zCu0 = (float) (k.zocalo + t), zCu1 = (float) k.zMaletero();
        float[] q0 = v.pantalla(0, 0, zCu0), q1 = v.pantalla(0, 0, zCu1);
        v.cotaV(c, q0[0] - 12 * d, q1[1], q0[1], n(k.altoCuerpo()));
        if (k.maletero > 0) {
            float[] m0 = v.pantalla(0, 0, zCu1 + t), m1 = v.pantalla(0, 0, A - t);
            v.cotaV(c, m0[0] - 12 * d, m1[1], m0[1], n(k.maletero));
        }
    }

    private void pantalla() {
        Runnable[] volver = new Runnable[1];
        Object[] pn = Ui.pantalla(act, "🚪 Clóset · «" + k.nombre + "»", Tutorial.CLOSETS, () -> volver[0].run());
        android.app.Dialog dlg = (android.app.Dialog) pn[0];
        LinearLayout raiz = (LinearLayout) pn[1];

        Cajas3D dib = new Cajas3D(act, this::armar);
        dib.cotas = this::cotas;
        LinearLayout vistas = new LinearLayout(act);
        TextView bf = Ui.boton(act, "▭ Frente", 0xFF00897B, null), bi = Ui.boton(act, "🧊 3D", 0xFF00897B, null), bp = Ui.boton(act, "🚪 Ver puertas", 0xFF5D4037, null);
        bf.setOnClickListener(v -> dib.frente());
        bi.setOnClickListener(v -> dib.iso());
        bp.setOnClickListener(v -> { verPuertas = !verPuertas; bp.setText(verPuertas ? "🚪 Ver por dentro" : "🚪 Ver puertas"); dib.invalidate(); });
        vistas.addView(bf, Ui.peso(act, 1)); vistas.addView(bi, Ui.peso(act, 1)); vistas.addView(bp, Ui.peso(act, 1.6f));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = Ui.dp(act, 4);
        raiz.addView(vistas, vp);
        LinearLayout.LayoutParams dp1 = new LinearLayout.LayoutParams(-1, Ui.dp(act, 290));
        dp1.topMargin = Ui.dp(act, 4);
        raiz.addView(dib, dp1);

        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(act);
        sv.addView(l);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        EditText luz = Ui.numero(act, k.luz, "Luz entre muro y muro (mm)"), alto = Ui.numero(act, k.alto, "Alto total (mm)"),
                fondo = Ui.numero(act, k.fondo, "Fondo (mm)"), tab = Ui.numero(act, k.tablero, "Grueso del tablero (15 o 18 mm)"),
                mal = Ui.numero(act, k.maletero, "Alto libre del maletero (0 = sin maletero)"), zoc = Ui.numero(act, k.zocalo, "Zócalo (mm)");
        LinearLayout f1 = new LinearLayout(act);
        f1.addView(Ui.columna(act, "Luz muros", luz), Ui.peso(act, 1));
        f1.addView(Ui.columna(act, "Alto", alto), Ui.peso(act, 1));
        f1.addView(Ui.columna(act, "Fondo", fondo), Ui.peso(act, 1));
        l.addView(f1);
        LinearLayout f2 = new LinearLayout(act);
        f2.addView(Ui.columna(act, "Tablero", tab), Ui.peso(act, 1));
        f2.addView(Ui.columna(act, "Maletero", mal), Ui.peso(act, 1));
        f2.addView(Ui.columna(act, "Zócalo", zoc), Ui.peso(act, 1));
        l.addView(f2);
        TextView pu = Ui.boton(act, "Puertas: " + PUERTAS[k.puertas], 0xFF5D4037, null);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = Ui.dp(act, 6);
        l.addView(pu, pp);

        TextView estado = Ui.etiqueta(act, "");
        LinearLayout lista = new LinearLayout(act);
        lista.setOrientation(LinearLayout.VERTICAL);
        List<EditText> luces = new ArrayList<>();
        Runnable leer = () -> {
            k.luz = Math.max(300, Ui.num(luz, k.luz));
            k.alto = Math.max(600, Ui.num(alto, k.alto));
            k.fondo = Math.max(200, Ui.num(fondo, k.fondo));
            k.tablero = Math.max(3, Ui.num(tab, k.tablero));
            k.maletero = Math.max(0, Ui.num(mal, k.maletero));
            k.zocalo = Math.max(0, Ui.num(zoc, k.zocalo));
            for (int i = 0; i < luces.size() && i < k.cuerpos.size(); i++) k.cuerpos.get(i).luz = Math.max(150, Ui.num(luces.get(i), k.cuerpos.get(i).luz));
        };
        Runnable refrescar = () -> {
            leer.run();
            double falta = k.luz - k.usado();
            estado.setText(Math.abs(falta) < 0.5 ? "✔ Los cuerpos llenan la luz entre muros" : falta > 0 ? "⚠ Faltan " + n(falta) + " mm para llegar al otro muro" : "⚠ Se pasan " + n(-falta) + " mm de la luz entre muros");
            estado.setTextColor(Math.abs(falta) < 0.5 ? 0xFF81C784 : 0xFFFF8A65);
            dib.invalidate();
        };
        pu.setOnClickListener(v -> new AlertDialog.Builder(act).setTitle("Puertas").setItems(PUERTAS, (d, w) -> { k.puertas = w; pu.setText("Puertas: " + PUERTAS[w]); refrescar.run(); }).show());
        android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int e) { }
            public void onTextChanged(CharSequence a, int b, int c, int e) { }
            public void afterTextChanged(android.text.Editable e) { refrescar.run(); }
        };
        Runnable[] pintar = new Runnable[1];
        pintar[0] = () -> {
            lista.removeAllViews();
            luces.clear();
            int i = 1;
            for (Cuerpo c : k.cuerpos) {
                LinearLayout f = new LinearLayout(act);
                f.setGravity(Gravity.CENTER_VERTICAL);
                TextView tipo = Ui.boton(act, "C" + i++ + " · " + TIPOS[c.tipo], 0xFF5D4037, null);
                tipo.setTextSize(13);
                tipo.setOnClickListener(v -> new AlertDialog.Builder(act).setTitle("¿Qué cuerpo es?").setItems(TIPOS, (d, w) -> { leer.run(); c.tipo = w; pintar[0].run(); refrescar.run(); }).show());
                f.addView(tipo, Ui.peso(act, 1.7f));
                EditText e = Ui.numero(act, c.luz, "Luz libre del cuerpo (mm)");
                e.addTextChangedListener(tw);
                luces.add(e);
                f.addView(e, Ui.peso(act, 1));
                f.addView(Ui.boton(act, "🗑", 0xFFC62828, () -> { leer.run(); k.cuerpos.remove(c); pintar[0].run(); refrescar.run(); }), new LinearLayout.LayoutParams(Ui.dp(act, 46), Ui.dp(act, 44)));
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
                fp.topMargin = Ui.dp(act, 4);
                lista.addView(f, fp);
            }
        };
        l.addView(Ui.etiqueta(act, "Cuerpos de izquierda a derecha (luz libre de cada uno)"));
        l.addView(lista);
        LinearLayout f3 = new LinearLayout(act);
        f3.addView(Ui.boton(act, "➕ Cuerpo", 0xFF1565C0, () -> { leer.run(); k.cuerpos.add(new Cuerpo(2, 500)); pintar[0].run(); refrescar.run(); }), Ui.peso(act, 1));
        f3.addView(Ui.boton(act, "↔ Ajustar el último a la luz", 0xFF00897B, () -> {
            leer.run();
            if (k.cuerpos.isEmpty()) return;
            Cuerpo u = k.cuerpos.get(k.cuerpos.size() - 1);
            double nuevo = u.luz + k.luz - k.usado();
            if (nuevo < 150) { Ui.aviso(act, "El último cuerpo quedaría muy angosto"); return; }
            u.luz = r1(nuevo);
            pintar[0].run(); refrescar.run();
        }), Ui.peso(act, 1.5f));
        LinearLayout.LayoutParams f3p = new LinearLayout.LayoutParams(-1, -2);
        f3p.topMargin = Ui.dp(act, 6);
        l.addView(f3, f3p);
        l.addView(estado);
        for (EditText e : new EditText[]{luz, alto, fondo, tab, mal, zoc}) e.addTextChangedListener(tw);
        pintar[0].run();
        refrescar.run();

        LinearLayout abajo = new LinearLayout(act);
        abajo.addView(Ui.boton(act, "💾 Guardar", 0xFF2E7D32, () -> { leer.run(); guardar(); Ui.aviso(act, "✔ Guardado «" + k.nombre + "»"); }), Ui.peso(act, 1));
        abajo.addView(Ui.boton(act, "📋 Despiece", 0xFF6A1B9A, () -> { leer.run(); verDespiece(); }), Ui.peso(act, 1));
        abajo.addView(Ui.boton(act, "🧾 Materiales", 0xFF00838F, () -> { leer.run(); Ui.verTexto(act, "🧾 Materiales · " + k.nombre, materiales(), "Closet_"); }), Ui.peso(act, 1.1f));
        abajo.addView(Ui.boton(act, "✂ A Corte", 0xFFC62828, () -> {
            leer.run();
            guardar();
            new Cortes(act, act.carpetaDe("Madera")).abrirConPiezas(2, k.nombre, Gabinetes.textoCorte(despiece(k, new ArrayList<>())));
        }), Ui.peso(act, 1));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = Ui.dp(act, 6);
        raiz.addView(abajo, ap);

        volver[0] = () -> new AlertDialog.Builder(act).setTitle("¿Guardar los cambios?").setMessage("«" + k.nombre + "»")
                .setPositiveButton("💾 Guardar", (d, w) -> { leer.run(); guardar(); dlg.dismiss(); })
                .setNegativeButton("No guardar", (d, w) -> dlg.dismiss())
                .setNeutralButton("Seguir aquí", null).show();
        dlg.setOnCancelListener(d -> { });
        dlg.show();
    }

    private void verDespiece() {
        List<String> aparte = new ArrayList<>();
        List<Gabinetes.Pz> ps = despiece(k, aparte);
        StringBuilder sb = new StringBuilder();
        sb.append("# Tablero de ").append(n(k.tablero)).append(" mm (largo × ancho × cuántas · canto)\n");
        for (Gabinetes.Pz p : ps) sb.append("• ").append(p.nombre).append(": ").append(n(p.l)).append(" × ").append(n(p.a)).append(" × ").append(p.n).append("  ").append(p.canto).append('\n');
        sb.append(String.format(Locale.US, "\nCanto: %.2f metros lineales\n", canto(ps) / 1000));
        if (!aparte.isEmpty()) { sb.append("\n# Aparte\n"); for (String s : aparte) sb.append("• ").append(s).append('\n'); }
        sb.append("\n# Bisagras y manijas\n").append(herrajesTexto());
        Ui.verTexto(act, "📋 Despiece · " + k.nombre, sb.toString(), "Closet_");
    }

    private static double canto(List<Gabinetes.Pz> ps) {
        double c = 0;
        for (Gabinetes.Pz p : ps) for (String s : p.canto.split(" ")) {
            if (s.equals("F") || s.equals("A")) c += p.l * p.n;
            else if (s.equals("I") || s.equals("D")) c += p.a * p.n;
        }
        return c;
    }

    /** Dónde van las bisagras y las manijas de cada puerta (lo que pedía mejorar de las guías). */
    private String herrajesTexto() {
        StringBuilder sb = new StringBuilder();
        double t = k.tablero;
        if (k.puertas == 1) {
            sb.append("Corredizas: manija de embutir a 50 mm del canto de cada hoja, a 1000 mm del piso.\n");
            return sb.toString();
        }
        if (k.puertas == 2) return "Sin puertas: no lleva bisagras ni manijas.\n";
        double hPuerta = k.maletero > 0 ? k.zMaletero() + t / 2 - k.zocalo - 3 : k.alto - k.zocalo - 3;
        double hMal = k.maletero > 0 ? k.alto - (k.zMaletero() + t / 2) - 3 : 0;
        sb.append("Bisagra de cazoleta 35 mm, a 22 mm del canto de la puerta (centro de la cazoleta).\n");
        sb.append("Puerta de ").append(n(hPuerta)).append(" mm: ").append(bisagras(hPuerta)).append(" bisagras a ").append(ubicaBisagras(hPuerta)).append(" mm desde abajo.\n");
        if (hMal > 50) sb.append("Puerta del maletero de ").append(n(hMal)).append(" mm: ").append(bisagras(hMal)).append(" bisagras a ").append(ubicaBisagras(hMal)).append(" mm desde abajo.\n");
        sb.append("Manijas: verticales, a 50 mm del canto que abre, centradas a ").append(n(Math.min(1050, hPuerta / 2))).append(" mm del borde de abajo de la puerta");
        if (hMal > 50) sb.append("; en el maletero, a 50 mm del borde de abajo");
        sb.append(".\n");
        return sb.toString();
    }

    private String materiales() {
        List<String> aparte = new ArrayList<>();
        List<Gabinetes.Pz> ps = despiece(k, aparte);
        double area = 0;
        for (Gabinetes.Pz p : ps) area += p.l * p.a * p.n;
        int laminas = (int) Math.ceil(area / (1830.0 * 2440.0) * 1.15);
        int puertas = 0, tubos = 0, cajones = 0;
        double t = k.tablero;
        double hPuerta = k.maletero > 0 ? k.zMaletero() + t / 2 - k.zocalo - 3 : k.alto - k.zocalo - 3;
        double hMal = k.maletero > 0 ? k.alto - (k.zMaletero() + t / 2) - 3 : 0;
        int bisag = 0;
        for (Cuerpo c : k.cuerpos) {
            if (k.puertas == 0) {
                int h = hojas(c);
                puertas += h;
                bisag += h * bisagras(hPuerta);
                if (hMal > 50) { puertas += h; bisag += h * bisagras(hMal); }
            }
            if (c.tipo == 0 || c.tipo == 3) tubos++;
            if (c.tipo == 1) tubos += 2;
            if (c.tipo == 3) cajones += 3;
        }
        double lado = Math.floor((k.fondo - 50) / 50) * 50;
        StringBuilder sb = new StringBuilder();
        sb.append("# MADERA\n");
        sb.append("• Tablero de ").append(n(k.tablero)).append(" mm (1,83 × 2,44): ≈ ").append(laminas).append(laminas == 1 ? " lámina" : " láminas").append(" (exacto en ✂ A Corte)\n");
        sb.append(String.format(Locale.US, "• Canto: %.1f m (compre %.0f m)\n", canto(ps) / 1000, Math.ceil(canto(ps) / 1000 * 1.1)));
        sb.append("• Triplex 4 mm para el fondo").append(cajones > 0 ? " y los pisos de cajón" : "").append(": 1 o 2 láminas\n");
        sb.append("\n# HERRAJES\n");
        if (bisag > 0) sb.append("• Bisagras de cazoleta 35 mm: ").append(bisag).append(" (").append(puertas).append(" puertas)\n");
        if (k.puertas == 1) sb.append("• Riel superior e inferior de ").append(n(k.usado() - 2 * t)).append(" mm y ").append(k.usado() > 2400 ? 3 : 2).append(" juegos de ruedas\n");
        if (cajones > 0) sb.append("• Correderas: ").append(cajones).append(" pares de ").append(n(lado)).append(" mm\n");
        int manijas = (k.puertas == 0 ? puertas : k.puertas == 1 ? (k.usado() > 2400 ? 3 : 2) : 0) + cajones;
        if (manijas > 0) sb.append("• Manijas: ").append(manijas).append("\n");
        if (tubos > 0) sb.append("• Tubo colgador: ").append(tubos).append(" (con 2 soportes cada uno = ").append(tubos * 2).append(" soportes)\n");
        sb.append("• Soportes de entrepaño (pin): 4 por entrepaño\n");
        sb.append("• Tornillos para madera 4 × 1¼\": ≈ ").append(40 + k.cuerpos.size() * 16 + cajones * 8).append("\n");
        sb.append("\n# Ubicación de herrajes\n").append(herrajesTexto());
        sb.append("\n# Cuidados\n");
        sb.append("• Nivele el piso del clóset antes de fijar los laterales; el zócalo absorbe el desnivel.\n");
        sb.append("• Fije el clóset al muro por arriba (2 escuadras) para que no se vaya hacia adelante.\n");
        sb.append("• Haga las cazoletas con broca Forstner de 35 mm a 12 mm de hondo, sin atravesar la puerta.\n");
        sb.append("\nCantidades de herrajes aproximadas: revíselas antes del pedido.");
        return sb.toString();
    }
}
