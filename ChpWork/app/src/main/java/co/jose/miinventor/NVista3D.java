package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * v8.8 · La pieza en 3D (sólida, sin ver lo de atrás).
 * Girar: barra de abajo (a los lados) y barra de la derecha (arriba/abajo), sin tope.
 * Un dedo corre la vista, dos dedos zoom, un toque escoge la cara.
 */
final class NVista3D extends View {

    interface Oyente { void cara(int tipo, int lado, int pieza); }

    /** v9.2 · Una pieza puesta en el montaje: corrida (x, y, z) y girada «rot» grados alrededor de Z. */
    static final class Inst {
        NPieza p; String archivo = ""; double x, y, z, rot;
        int[] bocaArriba = {0};   // 0 normal · 1 acostada (girada 90° en X)
    }

    static final int TOP = 0, BOT = 1, LADO = 2, HUECO = 3, FONDO = 4, SAL = 5, SALTAPA = 6;

    private static final class Cara {
        double[][] p;                 // puntos 3D
        List<double[][]> huecos;      // v9.2: huecos en 3D (cualquier cara)
        int lado = -1, npz = 0;       // v9.2: número del lado y de la pieza (montaje)
        int salCara = -1;             // v9.4: elevación sobre la cara 0 arriba · 1 abajo · 2 lado
        double z;
        double nx, ny, nz;
        int tipo;
        boolean[] filo;               // para los lados: dibujar la arista vertical de la izquierda
    }

    NPieza pieza;
    List<Inst> montaje;              // v9.2: si no es null, se ven todas las piezas del montaje
    int piezaSel = -1;
    Oyente oyente;
    int caraSel = -1, ladoSel = -1;
    boolean fondoBlanco;

    double yaw = -35, pitch = 30, s = 1, panX, panY;
    private boolean listo;
    final float dp;
    private final Paint pf = new Paint(Paint.ANTI_ALIAS_FLAG), pl = new Paint(Paint.ANTI_ALIAS_FLAG), pt = new Paint(Paint.ANTI_ALIAS_FLAG);

    // caras proyectadas del último dibujo (para tocar)
    private final ArrayList<Object[]> pantalla = new ArrayList<>();

    NVista3D(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        pl.setStyle(Paint.Style.STROKE);
        pl.setStrokeJoin(Paint.Join.ROUND);
        pt.setTextSize(12 * dp);
    }

    void setVista(double y, double p) { yaw = y; pitch = p; invalidate(); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!listo && w > 0) { listo = true; zoomExtension(); }
    }

    void zoomExtension() {
        int w = getWidth() - (int) (44 * dp), h = getHeight() - (int) (56 * dp);
        if (w <= 0 || h <= 0 || pieza == null) return;
        cache = null;
        double[] bb = caja3();
        if (bb == null) return;
        double diag = Math.sqrt(Math.pow(bb[3] - bb[0], 2) + Math.pow(bb[4] - bb[1], 2) + Math.pow(bb[5] - bb[2], 2));
        s = Math.min(w, h) * 0.85 / Math.max(diag, 1);
        panX = 0; panY = 0;
        invalidate();
    }

    // ---------------- armar las caras ----------------

    private List<Cara> cache;

    /** Avisar que la pieza o el montaje cambió (para rehacer las caras). */
    void cambio() { cache = null; invalidate(); }

    private List<Cara> caras() {
        if (cache != null) return cache;
        ArrayList<Cara> r = new ArrayList<>();
        if (montaje != null) {
            for (int i = 0; i < montaje.size(); i++) {
                Inst it = montaje.get(i);
                if (it.p == null || it.p.contorno == null) continue;
                for (Cara k : carasDe(it.p)) { mover(k, it); k.npz = i; r.add(k); }
            }
        } else if (pieza != null && pieza.contorno != null) r.addAll(carasDe(pieza));
        cache = r;
        return r;
    }

    /** v9.2 · Pone la cara de una pieza en su sitio del montaje (acostar, girar en Z, correr). */
    private static void mover(Cara k, Inst it) {
        double a = Math.toRadians(it.rot), c = Math.cos(a), sn = Math.sin(a);
        boolean ac = it.bocaArriba[0] == 1;
        for (double[] q : k.p) t(q, ac, c, sn, it);
        if (k.huecos != null) for (double[][] h : k.huecos) for (double[] q : h) t(q, ac, c, sn, it);
        double[] n = {k.nx, k.ny, k.nz};
        if (ac) n = new double[]{n[0], -n[2], n[1]};
        k.nx = n[0] * c - n[1] * sn; k.ny = n[0] * sn + n[1] * c; k.nz = n[2];
    }

    /** v9.2 · Caja de una pieza ya puesta en el montaje: {x0, y0, z0, x1, y1, z1}. */
    static double[] cajaInst(Inst it) {
        double a = Math.toRadians(it.rot), c = Math.cos(a), sn = Math.sin(a);
        boolean ac = it.bocaArriba[0] == 1;
        double[] b = {1e18, 1e18, 1e18, -1e18, -1e18, -1e18};
        if (it.p == null || it.p.contorno == null) return new double[]{it.x, it.y, it.z, it.x, it.y, it.z};
        for (double[] q0 : it.p.contorno) for (double z : new double[]{0, it.p.alto}) {
            double[] q = {q0[0], q0[1], z};
            t(q, ac, c, sn, it);
            for (int i = 0; i < 3; i++) { b[i] = Math.min(b[i], q[i]); b[i + 3] = Math.max(b[i + 3], q[i]); }
        }
        return b;
    }

    private static void t(double[] q, boolean ac, double c, double sn, Inst it) {
        double x = q[0], y = q[1], z = q[2];
        if (ac) { double yy = -z, zz = y; y = yy; z = zz; }
        q[0] = x * c - y * sn + it.x; q[1] = x * sn + y * c + it.y; q[2] = z + it.z;
    }

    private List<Cara> carasDe(NPieza p) {
        ArrayList<Cara> r = new ArrayList<>();
        if (p == null || p.contorno == null) return r;
        double H = p.alto;
        double[][] C = p.contorno;
        ArrayList<double[][]> hTop = new ArrayList<>(p.huecosBase), hBot = new ArrayList<>(p.huecosBase);
        ArrayList<Object[]> pozos = new ArrayList<>();   // {pol, z0, z1, fondoZ o NaN, arriba?}
        for (double[][] q : p.huecosBase) pozos.add(new Object[]{q, 0.0, H, Double.NaN, true});
        ArrayList<NPieza.Perf> deLado = new ArrayList<>();
        for (NPieza.Perf f : p.perfs) {
            if (f.op == 1) { elevacion(r, p, f); continue; }
            if (f.cara == NPieza.LADO) { deLado.add(f); continue; }
            double pr = Math.min(Math.max(f.prof, 0.1), H);
            boolean pas = f.pasante || pr >= H - 1e-6;
            for (double[][] q : NPieza.huecos(f)) {
                if (pas) { hTop.add(q); hBot.add(q); pozos.add(new Object[]{q, 0.0, H, Double.NaN, true}); }
                else if (f.cara == NPieza.ARRIBA) { hTop.add(q); pozos.add(new Object[]{q, H - pr, H, H - pr, true}); }
                else { hBot.add(q); pozos.add(new Object[]{q, 0.0, pr, pr, false}); }
            }
        }
        Cara t = new Cara(); t.p = a3(C, H); t.huecos = a3s(hTop, H); t.z = H; t.nz = 1; t.tipo = TOP; r.add(t);
        Cara b = new Cara(); b.p = a3(C, 0); b.huecos = a3s(hBot, 0); b.z = 0; b.nz = -1; b.tipo = BOT; r.add(b);
        int n = C.length;
        for (int i = 0; i < n; i++) {
            double[] a = C[i], q = C[(i + 1) % n];
            double dx = q[0] - a[0], dy = q[1] - a[1], L = Math.hypot(dx, dy);
            if (L < 1e-9) continue;
            Cara k = new Cara();
            k.p = new double[][]{{a[0], a[1], 0}, {q[0], q[1], 0}, {q[0], q[1], H}, {a[0], a[1], H}};
            k.nx = dy / L; k.ny = -dx / L; k.tipo = LADO; k.lado = i;
            k.filo = new boolean[]{esquina(C, i)};
            // v9.2: huecos que entran por este lado
            for (NPieza.Perf f : deLado) {
                if (f.lado != i) continue;
                double prof = f.pasante ? p.fondoPasante(i, centroU(f)) : f.prof;
                for (double[][] hq : NPieza.huecos(f)) {
                    double[][] h3 = new double[hq.length][];
                    for (int j = 0; j < hq.length; j++) h3[j] = p.enLado(i, hq[j][0], hq[j][1], 0);
                    if (k.huecos == null) k.huecos = new ArrayList<>();
                    k.huecos.add(h3);
                    // paredes del hueco hacia adentro
                    double[] cen = new double[3];
                    for (double[] w : h3) { cen[0] += w[0] / h3.length; cen[1] += w[1] / h3.length; cen[2] += w[2] / h3.length; }
                    for (int j = 0; j < hq.length; j++) {
                        double[] a0 = p.enLado(i, hq[j][0], hq[j][1], 0), a1 = p.enLado(i, hq[(j + 1) % hq.length][0], hq[(j + 1) % hq.length][1], 0);
                        double[] b1 = p.enLado(i, hq[(j + 1) % hq.length][0], hq[(j + 1) % hq.length][1], prof), b0 = p.enLado(i, hq[j][0], hq[j][1], prof);
                        Cara w = new Cara();
                        w.p = new double[][]{a0, a1, b1, b0};
                        double[] u = {a1[0] - a0[0], a1[1] - a0[1], a1[2] - a0[2]}, v = {b0[0] - a0[0], b0[1] - a0[1], b0[2] - a0[2]};
                        double[] nn = {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]};
                        double ln = Math.sqrt(nn[0] * nn[0] + nn[1] * nn[1] + nn[2] * nn[2]);
                        if (ln < 1e-12) continue;
                        double[] m = {(a0[0] + a1[0]) / 2 - cen[0], (a0[1] + a1[1]) / 2 - cen[1], (a0[2] + a1[2]) / 2 - cen[2]};
                        if (nn[0] * m[0] + nn[1] * m[1] + nn[2] * m[2] > 0) { nn[0] = -nn[0]; nn[1] = -nn[1]; nn[2] = -nn[2]; }
                        w.nx = nn[0] / ln; w.ny = nn[1] / ln; w.nz = nn[2] / ln;
                        w.tipo = HUECO;
                        r.add(w);
                    }
                    if (!f.pasante) {
                        Cara fo = new Cara();
                        fo.p = new double[hq.length][];
                        for (int j = 0; j < hq.length; j++) fo.p[j] = p.enLado(i, hq[j][0], hq[j][1], prof);
                        fo.nx = k.nx; fo.ny = k.ny; fo.tipo = FONDO;
                        r.add(fo);
                    }
                }
            }
            r.add(k);
        }
        for (Object[] z : pozos) {
            double[][] q = (double[][]) z[0];
            double z0 = (Double) z[1], z1 = (Double) z[2], fz = (Double) z[3];
            int m = q.length;
            for (int i = 0; i < m; i++) {
                double[] a = q[i], c2 = q[(i + 1) % m];
                double dx = c2[0] - a[0], dy = c2[1] - a[1], L = Math.hypot(dx, dy);
                if (L < 1e-9) continue;
                Cara k = new Cara();
                k.p = new double[][]{{a[0], a[1], z0}, {c2[0], c2[1], z0}, {c2[0], c2[1], z1}, {a[0], a[1], z1}};
                k.nx = -dy / L; k.ny = dx / L; k.tipo = HUECO;
                k.filo = new boolean[]{esquina(q, i)};
                r.add(k);
            }
            if (!Double.isNaN(fz)) {
                Cara f = new Cara(); f.p = a3(q, fz); f.z = fz; f.nz = (Boolean) z[4] ? 1 : -1; f.tipo = FONDO; r.add(f);
            }
        }
        return r;
    }

    private static boolean esquina(double[][] q, int i) {
        int n = q.length;
        double[] a = q[(i - 1 + n) % n], b = q[i], c = q[(i + 1) % n];
        double ux = b[0] - a[0], uy = b[1] - a[1], vx = c[0] - b[0], vy = c[1] - b[1];
        double lu = Math.hypot(ux, uy), lv = Math.hypot(vx, vy);
        if (lu < 1e-9 || lv < 1e-9) return false;
        double cos = (ux * vx + uy * vy) / (lu * lv);
        return cos < Math.cos(Math.toRadians(20));
    }

    /** v9.4 · Elevación (saliente): la figura sube «prof» mm hacia afuera de su cara, con paredes y tapa. */
    private static void elevacion(List<Cara> r, NPieza p, NPieza.Perf f) {
        double H = p.alto, h = f.prof;
        for (double[][] q : NPieza.huecos(f)) {
            int m = q.length;
            double[][] base = new double[m][], tapa = new double[m][];
            double[] nTapa;
            for (int i = 0; i < m; i++) {
                if (f.cara == NPieza.ARRIBA) { base[i] = new double[]{q[i][0], q[i][1], H}; tapa[i] = new double[]{q[i][0], q[i][1], H + h}; }
                else if (f.cara == NPieza.ABAJO) { base[i] = new double[]{q[i][0], q[i][1], 0}; tapa[i] = new double[]{q[i][0], q[i][1], -h}; }
                else { base[i] = p.enLado(f.lado, q[i][0], q[i][1], 0); tapa[i] = p.enLado(f.lado, q[i][0], q[i][1], -h); }
            }
            if (f.cara == NPieza.ARRIBA) nTapa = new double[]{0, 0, 1};
            else if (f.cara == NPieza.ABAJO) nTapa = new double[]{0, 0, -1};
            else {
                double[] a = p.contorno[f.lado], b = p.contorno[(f.lado + 1) % p.contorno.length];
                double L = Math.max(1e-9, Math.hypot(b[0] - a[0], b[1] - a[1]));
                nTapa = new double[]{(b[1] - a[1]) / L, -(b[0] - a[0]) / L, 0};
            }
            double[] cen = new double[3];
            for (double[] w : tapa) { cen[0] += w[0] / m; cen[1] += w[1] / m; cen[2] += w[2] / m; }
            for (int i = 0; i < m; i++) {
                double[] a0 = base[i], a1 = base[(i + 1) % m], b1 = tapa[(i + 1) % m], b0 = tapa[i];
                double[] u = {a1[0] - a0[0], a1[1] - a0[1], a1[2] - a0[2]}, v = {b0[0] - a0[0], b0[1] - a0[1], b0[2] - a0[2]};
                double[] nn = {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]};
                double ln = Math.sqrt(nn[0] * nn[0] + nn[1] * nn[1] + nn[2] * nn[2]);
                if (ln < 1e-12) continue;
                // hacia afuera de la elevación
                double[] mm = {(b0[0] + b1[0]) / 2 - cen[0], (b0[1] + b1[1]) / 2 - cen[1], (b0[2] + b1[2]) / 2 - cen[2]};
                if (nn[0] * mm[0] + nn[1] * mm[1] + nn[2] * mm[2] < 0) { nn[0] = -nn[0]; nn[1] = -nn[1]; nn[2] = -nn[2]; }
                Cara w = new Cara();
                w.p = new double[][]{a0, a1, b1, b0};
                w.nx = nn[0] / ln; w.ny = nn[1] / ln; w.nz = nn[2] / ln;
                w.tipo = SAL; w.salCara = f.cara;
                w.filo = new boolean[]{esquina(q, i)};
                r.add(w);
            }
            Cara t = new Cara();
            t.p = tapa; t.nx = nTapa[0]; t.ny = nTapa[1]; t.nz = nTapa[2]; t.tipo = SALTAPA; t.salCara = f.cara;
            r.add(t);
        }
    }

    /** Capa de pintado: elevaciones tapadas por la pieza (-1), adentro de huecos (0), caras de afuera (1), elevaciones a la vista (2). */
    private static int capa(Cara k, boolean arribaSeVe) {
        if (k.tipo == HUECO || k.tipo == FONDO) return 0;
        if (k.tipo == SAL || k.tipo == SALTAPA) {
            if (k.salCara == NPieza.ARRIBA) return arribaSeVe ? 2 : -1;
            if (k.salCara == NPieza.ABAJO) return arribaSeVe ? -1 : 2;
            return 2;
        }
        return 1;
    }

    private static double centroU(NPieza.Perf f) {
        double s = 0; int n = 0;
        for (double[][] q : NPieza.huecos(f)) for (double[] w : q) { s += w[0]; n++; }
        return n == 0 ? 0 : s / n;
    }

    private static List<double[][]> a3s(List<double[][]> hs, double z) {
        ArrayList<double[][]> r = new ArrayList<>();
        for (double[][] q : hs) r.add(a3(q, z));
        return r;
    }

    private static double[][] a3(double[][] q, double z) {
        double[][] r = new double[q.length][];
        for (int i = 0; i < q.length; i++) r[i] = new double[]{q[i][0], q[i][1], z};
        return r;
    }

    // ---------------- proyección ----------------

    private double cX, cY, cZ, cy_, sy_, cp, sp;

    private void prep() {
        double[] bb = caja3();
        if (bb == null) bb = new double[]{0, 0, 0, 1, 1, 1};
        cX = (bb[0] + bb[3]) / 2; cY = (bb[1] + bb[4]) / 2; cZ = (bb[2] + bb[5]) / 2;
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        cy_ = Math.cos(a); sy_ = Math.sin(a); cp = Math.cos(b); sp = Math.sin(b);
    }

    /** x pantalla, y pantalla, profundidad */
    /** v9.2 · Caja 3D de todo lo que se ve: {x0, y0, z0, x1, y1, z1}. */
    double[] caja3() {
        List<Cara> cs = caras();
        if (cs.isEmpty()) return null;
        double[] b = {1e18, 1e18, 1e18, -1e18, -1e18, -1e18};
        for (Cara k : cs) for (double[] q : k.p) for (int i = 0; i < 3; i++) { b[i] = Math.min(b[i], q[i]); b[i + 3] = Math.max(b[i + 3], q[i]); }
        return b;
    }

    private double[] pr(double x, double y, double z) {
        x -= cX; y -= cY; z -= cZ;
        double x1 = x * cy_ - y * sy_, y1 = x * sy_ + y * cy_;
        double y2 = y1 * cp - z * sp, z2 = y1 * sp + z * cp;
        double ox = (getWidth() - 44 * dp) / 2.0 + panX, oy = (getHeight() - 56 * dp) / 2.0 + panY;
        return new double[]{ox + x1 * s, oy - z2 * s, y2};
    }

    private double[] nv(double nx, double ny, double nz) {
        double x1 = nx * cy_ - ny * sy_, y1 = nx * sy_ + ny * cy_;
        return new double[]{x1, y1 * cp - nz * sp, y1 * sp + nz * cp};
    }

    // ---------------- dibujo ----------------

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(fondoBlanco ? 0xFFFFFFFF : 0xFF0E121A);
        pantalla.clear();
        cache = null;      // se arma una vez por dibujo
        if ((pieza != null && pieza.contorno != null) || montaje != null) {
            prep();
            ArrayList<Object[]> lista = new ArrayList<>();   // {cara, path, prof, nvista}
            for (Cara k : caras()) {
                double[] n = nv(k.nx, k.ny, k.nz);
                if (n[1] >= -1e-6) continue;   // de espaldas: no se ve
                Path path = new Path();
                double prof = 0;
                for (int i = 0; i < k.p.length; i++) {
                    double[] q = pr(k.p[i][0], k.p[i][1], k.p[i][2]);
                    prof += q[2];
                    if (i == 0) path.moveTo((float) q[0], (float) q[1]); else path.lineTo((float) q[0], (float) q[1]);
                }
                path.close();
                prof /= k.p.length;
                if (k.huecos != null) {
                    for (double[][] hq : k.huecos) {
                        for (int i = 0; i < hq.length; i++) {
                            double[] q = pr(hq[i][0], hq[i][1], hq[i][2]);
                            if (i == 0) path.moveTo((float) q[0], (float) q[1]); else path.lineTo((float) q[0], (float) q[1]);
                        }
                        path.close();
                    }
                    path.setFillType(Path.FillType.EVEN_ODD);
                }
                lista.add(new Object[]{k, path, prof, n});
            }
            // v9.4 · orden de pintado: pieza por pieza (la más lejana primero); dentro de cada pieza, primero lo de
            // adentro de los huecos (paredes y fondos) y después las caras de afuera, que lo tapan menos por el hueco.
            // Antes se ordenaba solo por el centro de cada cara, y una cara grande podía quedar «detrás» de las
            // paredes del hueco: se veía como un tubo parado encima de la lámina.
            final java.util.HashMap<Integer, double[]> pz = new java.util.HashMap<>();
            for (Object[] o : lista) {
                double[] a = pz.get(((Cara) o[0]).npz);
                if (a == null) { a = new double[2]; pz.put(((Cara) o[0]).npz, a); }
                a[0] += (Double) o[2]; a[1]++;
            }
            final boolean arribaSeVe = nv(0, 0, 1)[1] < 0;
            lista.sort((u, v) -> {
                Cara ku = (Cara) u[0], kv = (Cara) v[0];
                if (ku.npz != kv.npz) {
                    double[] au = pz.get(ku.npz), av = pz.get(kv.npz);
                    return Double.compare(av[0] / av[1], au[0] / au[1]);
                }
                int lu = capa(ku, arribaSeVe), lv = capa(kv, arribaSeVe);
                if (lu != lv) return Integer.compare(lu, lv);
                return Double.compare((Double) v[2], (Double) u[2]);
            });
            for (Object[] o : lista) {
                Cara k = (Cara) o[0];
                int base = montaje != null ? (montaje.get(k.npz).p.color) : pieza.color;
                if (montaje != null && k.npz == piezaSel) base = 0xFFFFA63C;
                Path path = (Path) o[1];
                double[] n = (double[]) o[3];
                double luz = Math.max(0, -0.30 * n[0] - 0.78 * n[1] + 0.55 * n[2]);
                double f = 0.42 + 0.58 * Math.min(1, luz);
                if (k.tipo == HUECO || k.tipo == FONDO) f *= 0.62;
                boolean marcada = montaje == null && caraSel == k.tipo && (k.tipo == TOP || k.tipo == BOT || (k.tipo == LADO && k.lado == ladoSel));
                int col = marcada ? 0xFFFFA63C : sombra(base, f);
                pf.setColor(col);
                c.drawPath(path, pf);
                pl.setColor(fondoBlanco ? 0xFF222222 : 0xFFE8EEF8);
                pl.setStrokeWidth((k.tipo == TOP || k.tipo == BOT ? 1.6f : 1.2f) * dp);
                if (k.tipo == TOP || k.tipo == BOT || k.tipo == FONDO || k.tipo == SALTAPA) c.drawPath(path, pl);
                else if (k.tipo == LADO && k.huecos != null) {
                    for (double[][] hq : k.huecos) {
                        Path hp = new Path();
                        for (int i = 0; i < hq.length; i++) {
                            double[] q = pr(hq[i][0], hq[i][1], hq[i][2]);
                            if (i == 0) hp.moveTo((float) q[0], (float) q[1]); else hp.lineTo((float) q[0], (float) q[1]);
                        }
                        hp.close();
                        c.drawPath(hp, pl);
                    }
                }
                else if (k.filo != null && k.filo[0]) {
                    double[] a = pr(k.p[0][0], k.p[0][1], k.p[0][2]), b = pr(k.p[3][0], k.p[3][1], k.p[3][2]);
                    c.drawLine((float) a[0], (float) a[1], (float) b[0], (float) b[1], pl);
                }
                if (k.tipo == TOP || k.tipo == BOT || k.tipo == LADO) pantalla.add(new Object[]{k.tipo, path, k.lado, k.npz});
            }
        }
        barras(c);
    }

    private static int sombra(int c, double f) {
        int r = (int) Math.min(255, ((c >> 16) & 255) * f), g = (int) Math.min(255, ((c >> 8) & 255) * f), b = (int) Math.min(255, (c & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void barras(Canvas c) {
        int w = getWidth(), h = getHeight();
        float hb = 56 * dp, wb = 44 * dp;
        // horizontal (girar a los lados)
        pf.setColor(fondoBlanco ? 0xFFDDE3EC : 0xFF222C3E);
        c.drawRoundRect(16 * dp, h - hb + 22 * dp, w - wb - 10 * dp, h - hb + 44 * dp, 11 * dp, 11 * dp, pf);
        float ancho = w - wb - 26 * dp - 16 * dp;
        double fy = ((yaw % 360) + 360) % 360 / 360.0;
        pf.setColor(0xFFFF9800);
        c.drawCircle((float) (16 * dp + 10 * dp + fy * (ancho - 20 * dp)), h - hb + 33 * dp, 11 * dp, pf);
        pt.setColor(fondoBlanco ? 0xFF555555 : 0xFF8C9BB4);
        pt.setTextAlign(Paint.Align.CENTER);
        c.drawText("◀ Girar " + Math.round(((yaw % 360) + 360) % 360) + "° ▶", (w - wb) / 2f, h - hb + 16 * dp, pt);
        // vertical (girar arriba/abajo)
        pf.setColor(fondoBlanco ? 0xFFDDE3EC : 0xFF222C3E);
        c.drawRoundRect(w - wb + 11 * dp, 16 * dp, w - wb + 33 * dp, h - hb - 10 * dp, 11 * dp, 11 * dp, pf);
        float alto = h - hb - 26 * dp - 16 * dp;
        double fp = ((pitch % 360) + 360) % 360 / 360.0;
        pf.setColor(0xFFFF9800);
        c.drawCircle(w - wb + 22 * dp, (float) (16 * dp + 10 * dp + fp * (alto - 20 * dp)), 11 * dp, pf);
    }

    // ---------------- toques ----------------

    private float x0, y0, lx, ly, d0;
    private double s0;
    private boolean movio, dos;
    private int zona;   // 0 dibujo, 1 barra horizontal, 2 barra vertical

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        int w = getWidth(), h = getHeight();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = lx = x; y0 = ly = y; movio = false; dos = false;
                zona = y > h - 56 * dp && x < w - 44 * dp ? 1 : x > w - 44 * dp ? 2 : 0;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() >= 2) { dos = true; d0 = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); s0 = s; }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dos && e.getPointerCount() >= 2) {
                    float d = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                    if (d0 > 10) s = Math.max(0.01, Math.min(500, s0 * d / d0));
                } else if (!dos) {
                    if (Math.hypot(x - x0, y - y0) > 8 * dp) movio = true;
                    if (zona == 1) yaw += (x - lx) * 0.45;
                    else if (zona == 2) pitch += (y - ly) * 0.45;
                    else if (movio) { panX += x - lx; panY += y - ly; }
                }
                lx = x; ly = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (!dos && !movio && zona == 0) toque(x, y);
                dos = false;
                return true;
        }
        return true;
    }

    private void toque(float x, float y) {
        // la cara que se ve encima: la última dibujada que contiene el punto
        android.graphics.RectF rf = new android.graphics.RectF();
        android.graphics.Region clip = new android.graphics.Region(0, 0, getWidth(), getHeight());
        for (int i = pantalla.size() - 1; i >= 0; i--) {
            Object[] o = pantalla.get(i);
            Path p = (Path) o[1];
            p.computeBounds(rf, true);
            android.graphics.Region r = new android.graphics.Region();
            r.setPath(p, clip);
            if (r.contains((int) x, (int) y)) {
                int t = (Integer) o[0];
                if (oyente != null) oyente.cara(t, (Integer) o[2], (Integer) o[3]);
                return;
            }
        }
        if (oyente != null) oyente.cara(-1, -1, -1);
    }
}
