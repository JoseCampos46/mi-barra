package co.jose.miinventor;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * v9.1 · El plano de la pieza en hoja CARTA (612 × 792 puntos), todo en negro nítido:
 * vista de arriba, de frente y del lado derecho, con TODAS las cotas completas
 * (medida total, cada lado, cada hueco con su Ø y su ubicación desde el borde) y el rótulo.
 */
final class NPlano {

    static final float W = 612, H = 792, MARGEN = 24, ROTULO = 78;
    private static final float MM = 72f / 25.4f;                // puntos por mm (escala 1:1)
    private static final double[][] ESCALAS = {{5, 1}, {2, 1}, {1, 1}, {1, 1.5}, {1, 2}, {1, 2.5}, {1, 3}, {1, 4}, {1, 5}, {1, 10}, {1, 20}, {1, 25}, {1, 50}, {1, 100}};

    private final NPieza p;
    private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG), fino = new Paint(Paint.ANTI_ALIAS_FLAG),
            oculto = new Paint(Paint.ANTI_ALIAS_FLAG), eje = new Paint(Paint.ANTI_ALIAS_FLAG),
            txt = new Paint(Paint.ANTI_ALIAS_FLAG), relleno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float k;                 // puntos de papel por mm de la pieza
    /** v9.2 · Dónde quedó el número de cada cota: {clave, RectF} (para correrlas con el dedo). */
    final ArrayList<Object[]> zonas = new ArrayList<>();

    private float[] off(String clave) {
        float[] o = p.planoOff.get(clave);
        return o == null ? new float[]{0, 0} : o;
    }
    private String escala = "1:1";
    private boolean abajo;           // v9.8: la vista del lado va debajo del frente
    private float limArriba = Float.NaN, limAbajo = Float.NaN;   // v9.8: la nota del hueco no se monta en la raya

    NPlano(NPieza p) {
        this.p = p;
        linea.setStyle(Paint.Style.STROKE); linea.setStrokeWidth(1.4f); linea.setColor(0xFF000000);
        fino.setStyle(Paint.Style.STROKE); fino.setStrokeWidth(0.5f); fino.setColor(0xFF000000);
        oculto.setStyle(Paint.Style.STROKE); oculto.setStrokeWidth(0.7f); oculto.setColor(0xFF000000);
        oculto.setPathEffect(new DashPathEffect(new float[]{4, 2.5f}, 0));
        eje.setStyle(Paint.Style.STROKE); eje.setStrokeWidth(0.45f); eje.setColor(0xFF000000);
        eje.setPathEffect(new DashPathEffect(new float[]{9, 2, 2, 2}, 0));
        txt.setColor(0xFF000000); txt.setTextSize(8);
        relleno.setStyle(Paint.Style.FILL); relleno.setColor(0xFF000000);
    }

    /** Dibuja la hoja completa en un lienzo de 612 × 792 (para PDF o vista previa). */
    void dibujar(Canvas c) {
        zonas.clear();
        c.drawColor(0xFFFFFFFF);
        if (p.contorno == null) return;
        double[] bb = p.caja();
        double bw = bb[2] - bb[0], bh = bb[3] - bb[1], al = p.alto;

        // escala normalizada que quepa: ancho = arriba + lado; alto = arriba + frente (+ espacio de cotas)
        float libreW = W - 2 * MARGEN - 150, libreH = H - 2 * MARGEN - ROTULO - 190;
        k = MM; escala = "1:1";
        // v9.8: dos maneras de acomodar las vistas; se escoge la que deja la pieza más grande (sin hoja vacía)
        //  A: el lado a la derecha del frente · B: el lado debajo del frente (para piezas anchas)
        abajo = false;
        float kA = 0, kB = 0;
        for (double[] e : ESCALAS) { float kk = (float) (MM * e[0] / e[1]); if (kA == 0 && (bw + bh) * kk <= libreW && (bh + al) * kk <= libreH) kA = kk; }
        for (double[] e : ESCALAS) { float kk = (float) (MM * e[0] / e[1]); if (kB == 0 && bw * kk <= libreW && (2 * bh + al) * kk <= libreH - 95) kB = kk; }
        abajo = kB > kA * 1.01f;
        for (double[] e : ESCALAS) {
            float kk = (float) (MM * e[0] / e[1]);
            boolean cabe = abajo ? bw * kk <= libreW && (2 * bh + al) * kk <= libreH - 95 : (bw + bh) * kk <= libreW && (bh + al) * kk <= libreH;
            if (cabe) {
                k = kk;
                escala = (e[0] == (long) e[0] ? String.valueOf((long) e[0]) : String.valueOf(e[0])) + ":" + (e[1] == (long) e[1] ? String.valueOf((long) e[1]) : String.valueOf(e[1]));
                break;
            }
            k = kk;
            escala = (long) e[0] + ":" + (e[1] == (long) e[1] ? String.valueOf((long) e[1]) : String.valueOf(e[1]));
        }

        c.drawRect(MARGEN, MARGEN, W - MARGEN, H - MARGEN, linea);

        // posiciones: arriba (planta) arriba a la izquierda, frente debajo, lado a la derecha del frente
        float x0 = MARGEN + 70, yTop = MARGEN + 70;
        float topH = (float) (bh * k), frH = (float) (al * k);
        float yFr = yTop + topH + 95;
        float xLado = x0 + (float) (bw * k) + 85;
        float yLado = abajo ? yFr + frH + 95 : yFr;
        float xNotas = xLado;
        if (abajo) xLado = x0;

        vistaArriba(c, x0, yTop, bb);
        vistaFrente(c, x0, yFr, bb);
        vistaLado(c, xLado, yLado, bb);

        titulo(c, "VISTA DE ARRIBA", x0, yTop - 52);
        titulo(c, "VISTA DE FRENTE", x0, yFr - 30);
        titulo(c, "VISTA LADO DERECHO", xLado, yLado - 30);

        notas(c, xNotas, yTop - 10, bh);
        rotulo(c);
        // v9.7 · directrices con nota que puso el usuario (la flecha apunta donde tocó; el texto se puede correr)
        for (int i = 0; i < p.notaTx.size(); i++) {
            float[] q = p.notaPt.get(i);
            directriz(c, q[0], q[1], p.notaTx.get(i), "nota" + i);
        }
    }

    // ------------------------------------------------------------------
    //  vistas
    // ------------------------------------------------------------------

    /** Punto de la pieza (mm) → papel, en la vista de arriba con origen en la esquina de abajo-izquierda de la caja. */
    private float px(double x, double[] bb, float x0) { return x0 + (float) ((x - bb[0]) * k); }
    private float py(double y, double[] bb, float y0) { return y0 + (float) ((bb[3] - y) * k); }

    private void vistaArriba(Canvas c, float x0, float y0, double[] bb) {
        c.drawPath(poli(p.contorno, bb, x0, y0), linea);
        for (double[][] h : p.huecosBase) c.drawPath(poli(h, bb, x0, y0), linea);

        // huecos de las perforaciones: de arriba o pasantes = línea llena; de abajo sin pasar = oculta
        ArrayList<double[]> centros = new ArrayList<>();     // {cx, cy, d o -1}
        int nh = 0;
        for (NPieza.Perf f : p.perfs) {
            nh++;
            if (f.op == 1 && f.cara == NPieza.LADO) continue;      // v9.4: elevación de lado: se ve en frente/lado
            if (f.cara == NPieza.LADO) {                     // v9.2: hueco de lado → visto de arriba es oculto
                double u0 = 1e18, u1 = -1e18;
                for (double[][] q : NPieza.huecos(f)) for (double[] w : q) { u0 = Math.min(u0, w[0]); u1 = Math.max(u1, w[0]); }
                if (u0 > u1) continue;
                double[][] pie = {p.enLado(f.lado, u0, 0, 0), p.enLado(f.lado, u1, 0, 0), p.enLado(f.lado, u1, 0, f.prof), p.enLado(f.lado, u0, 0, f.prof)};
                c.drawPath(poli(pie, bb, x0, y0), oculto);
                double[] m0 = p.enLado(f.lado, (u0 + u1) / 2, 0, -4), m1 = p.enLado(f.lado, (u0 + u1) / 2, 0, f.prof + 4);
                c.drawLine(px(m0[0], bb, x0), py(m0[1], bb, y0), px(m1[0], bb, x0), py(m1[1], bb, y0), eje);
                continue;
            }
            Paint pp = (f.pasante || f.cara == NPieza.ARRIBA) ? linea : oculto;
            if (f.op == 1 && f.cara == NPieza.LADO) continue;     // elevación de lado: se ve en frente/lado
            for (NBoceto.Ent e : f.bos.ents) {
                if (e.tipo == NBoceto.CIR) {
                    float cx = px(e.cx, bb, x0), cy = py(e.cy, bb, y0), r = (float) (e.d / 2 * k);
                    c.drawCircle(cx, cy, r, pp);
                    if (f.tipo == 2) {                                // rosca: 3/4 de círculo fino por fuera
                        RectF o = new RectF(cx - r * 1.18f, cy - r * 1.18f, cx + r * 1.18f, cy + r * 1.18f);
                        c.drawArc(o, 0, 270, false, fino);
                    }
                    if (f.tipo == 1) c.drawCircle(cx, cy, r * 1.8f, pp);   // avellanado
                    c.drawLine(cx - r - 5, cy, cx + r + 5, cy, eje);
                    c.drawLine(cx, cy - r - 5, cx, cy + r + 5, eje);
                    centros.add(new double[]{e.cx, e.cy});
                    String t = f.op == 1 ? "Ø" + NBoceto.n(e.d) + " elevación " + NBoceto.n(f.prof)
                            : (f.tipo == 2 ? f.rosca + " (broca Ø" + NBoceto.n(e.d) + ")" : "Ø" + NBoceto.n(e.d))
                            + (f.tipo == 1 ? " avell. 90°" : "") + (f.pasante ? " pasante" : " × " + NBoceto.n(f.prof));
                    limArriba = y0; limAbajo = y0 + (float) ((bb[3] - bb[1]) * k);
                    directriz(c, cx + r * 0.7f, cy - r * 0.7f, t, "hd" + nh + "_" + centros.size());
                    limArriba = Float.NaN; limAbajo = Float.NaN;
                } else if (e.tipo == NBoceto.REC) {
                    c.drawPath(poli(e.esquinas(), bb, x0, y0), pp);
                    double[] ce = e.centro();
                    centros.add(new double[]{ce[0], ce[1]});
                    double[][] q = e.esquinas();
                    directriz(c, px(q[2][0], bb, x0), py(q[2][1], bb, y0),
                            NBoceto.n(Math.abs(e.w)) + "×" + NBoceto.n(Math.abs(e.h)) + (f.op == 1 ? " elevación " + NBoceto.n(f.prof) : f.pasante ? " pasante" : " × " + NBoceto.n(f.prof)), "hr" + nh + "_" + centros.size());
                } else if (e.tipo == NBoceto.LIN) {
                    c.drawLine(px(e.x1, bb, x0), py(e.y1, bb, y0), px(e.x2, bb, x0), py(e.y2, bb, y0), pp);
                }
            }
        }

        // cotas totales: ancho abajo, alto a la izquierda
        float bot = py(bb[1], bb, y0), izq = px(bb[0], bb, x0), der = px(bb[2], bb, x0), arr = py(bb[3], bb, y0);
        cotaH(c, izq, der, bot, bot + 34, NBoceto.n(bb[2] - bb[0]), "tw");
        cotaV(c, arr, bot, izq, izq - 40, NBoceto.n(bb[3] - bb[1]), "th");

        // si no es un rectángulo derecho: cada línea con su largo y cada arco con su radio
        boolean hayArco = false;
        for (NBoceto.Ent e : p.base.ents) if (e.tipo == NBoceto.ARC) hayArco = true;
        if (hayArco) {
            int i = 0;
            for (NBoceto.Ent e : p.base.ents) {
                i++;
                if (e.tipo == NBoceto.LIN) {
                    // que la cota quede por fuera: el contorno va contra las manecillas en la pieza (en el papel, al revés)
                    double mx = (e.x1 + e.x2) / 2, my = (e.y1 + e.y2) / 2, L = Math.max(1e-9, e.largo());
                    double nx = (e.y2 - e.y1) / L, ny = -(e.x2 - e.x1) / L;
                    boolean afuera = !NBoceto.dentro(p.contorno, mx + nx * 0.5, my + ny * 0.5);
                    double[] a = afuera ? new double[]{e.x1, e.y1} : new double[]{e.x2, e.y2}, b = afuera ? new double[]{e.x2, e.y2} : new double[]{e.x1, e.y1};
                    cotaAlineada(c, px(a[0], bb, x0), py(a[1], bb, y0), px(b[0], bb, x0), py(b[1], bb, y0), 14, NBoceto.n(L), "e" + i);
                } else if (e.tipo == NBoceto.ARC) {
                    double[] m = e.pArco(e.ga + e.barrido() / 2);
                    directriz(c, px(m[0], bb, x0), py(m[1], bb, y0), "R" + NBoceto.n(e.d / 2), "r" + i);
                }
            }
        } else if (!esRectDerecho(p.contorno)) {
            double[][] C = p.contorno;
            for (int i = 0; i < C.length; i++) {
                double[] a = C[i], b = C[(i + 1) % C.length];
                cotaAlineada(c, px(a[0], bb, x0), py(a[1], bb, y0), px(b[0], bb, x0), py(b[1], bb, y0), 14,
                        NBoceto.n(Math.hypot(b[0] - a[0], b[1] - a[1])), "e" + i);
            }
        }

        // ubicación de los huecos: desde el borde izquierdo (arriba, en escalera) y desde abajo (a la derecha)
        ArrayList<Double> xs = new ArrayList<>(), ys = new ArrayList<>();
        for (double[] q : centros) { agregarUnico(xs, q[0]); agregarUnico(ys, q[1]); }
        java.util.Collections.sort(xs);
        java.util.Collections.sort(ys);
        int n = 0;
        for (double x : xs) {
            if (Math.abs(x - bb[0]) < 1e-6) continue;
            cotaH(c, izq, px(x, bb, x0), arr, arr - 14 - 12 * n, NBoceto.n(x - bb[0]), "hx" + n);
            n++;
        }
        n = 0;
        for (double y : ys) {
            if (Math.abs(y - bb[1]) < 1e-6) continue;
            cotaV(c, py(y, bb, y0), bot, der, der + 16 + 13 * n, NBoceto.n(y - bb[1]), "hy" + n);
            n++;
        }
    }

    private void vistaFrente(Canvas c, float x0, float y0, double[] bb) {
        float w = (float) ((bb[2] - bb[0]) * k), h = (float) (p.alto * k);
        c.drawRect(x0, y0, x0 + w, y0 + h, linea);
        // huecos vistos de frente: líneas ocultas por el ancho del hueco y su profundidad
        int ne = 0;
        for (NPieza.Perf f : p.perfs) {
            if (f.op == 1) { elevEnVista(c, f, bb, x0, y0, h, 0, "fe" + (ne++)); continue; }
            if (f.cara == NPieza.LADO) { ladoEnVista(c, f, bb, x0, y0, h, 0, -1); continue; }
            for (double[][] q : NPieza.huecos(f)) {
                double[] cb = NBoceto.caja(q);
                float a = x0 + (float) ((cb[0] - bb[0]) * k), b = x0 + (float) ((cb[2] - bb[0]) * k);
                float prof = (float) ((f.pasante ? p.alto : f.prof) * k);
                float ya = f.cara == NPieza.ARRIBA || f.pasante ? y0 : y0 + h - prof, yb = f.cara == NPieza.ARRIBA || f.pasante ? y0 + prof : y0 + h;
                c.drawLine(a, ya, a, yb, oculto);
                c.drawLine(b, ya, b, yb, oculto);
                if (!f.pasante) c.drawLine(a, f.cara == NPieza.ARRIBA ? yb : ya, b, f.cara == NPieza.ARRIBA ? yb : ya, oculto);
                c.drawLine((a + b) / 2, ya - 4, (a + b) / 2, yb + 4, eje);
            }
        }
        cotaV(c, y0, y0 + h, x0, x0 - 30, NBoceto.n(p.alto), "fa");
        // profundidades que no pasan
        int n = 0;
        for (NPieza.Perf f : p.perfs) {
            if (f.pasante || f.cara == NPieza.LADO || f.op == 1) continue;
            float prof = (float) (f.prof * k);
            float ya = f.cara == NPieza.ARRIBA ? y0 : y0 + h - prof, yb = f.cara == NPieza.ARRIBA ? y0 + prof : y0 + h;
            cotaV(c, ya, yb, x0 + w, x0 + w + 16 + 13 * n, NBoceto.n(f.prof), "fp" + n);
            n++;
        }
    }

    private void vistaLado(Canvas c, float x0, float y0, double[] bb) {
        float w = (float) ((bb[3] - bb[1]) * k), h = (float) (p.alto * k);
        c.drawRect(x0, y0, x0 + w, y0 + h, linea);
        for (NPieza.Perf f : p.perfs) {
            if (f.op == 1) { elevEnVista(c, f, bb, x0, y0, h, 1, null); continue; }
            if (f.cara == NPieza.LADO) { ladoEnVista(c, f, bb, x0, y0, h, 1, 1); continue; }
            for (double[][] q : NPieza.huecos(f)) {
                double[] cb = NBoceto.caja(q);
                float a = x0 + (float) ((cb[1] - bb[1]) * k), b = x0 + (float) ((cb[3] - bb[1]) * k);
                float prof = (float) ((f.pasante ? p.alto : f.prof) * k);
                float ya = f.cara == NPieza.ARRIBA || f.pasante ? y0 : y0 + h - prof, yb = f.cara == NPieza.ARRIBA || f.pasante ? y0 + prof : y0 + h;
                c.drawLine(a, ya, a, yb, oculto);
                c.drawLine(b, ya, b, yb, oculto);
                c.drawLine((a + b) / 2, ya - 4, (a + b) / 2, yb + 4, eje);
            }
        }
        cotaH(c, x0, x0 + w, y0 + h, y0 + h + 26, NBoceto.n(bb[3] - bb[1]), "lw");
    }

    /** v9.4 · Elevación vista de frente (eje 0) o de lado (eje 1): un rectángulo que sale de la cara, con la cota de lo que sube. */
    private void elevEnVista(Canvas c, NPieza.Perf f, double[] bb, float x0, float y0, float h, int eje1, String clave) {
        for (double[][] q : NPieza.huecos(f)) {
            double lo = 1e18, hi = -1e18, zlo = 1e18, zhi = -1e18;
            for (double[] w0 : q) {
                double[] w = f.cara == NPieza.LADO ? p.enLado(f.lado, w0[0], w0[1], -f.prof) : new double[]{w0[0], w0[1], 0};
                double[] w2 = f.cara == NPieza.LADO ? p.enLado(f.lado, w0[0], w0[1], 0) : w;
                for (double[] ww : new double[][]{w, w2}) {
                    double u = eje1 == 0 ? ww[0] - bb[0] : ww[1] - bb[1];
                    lo = Math.min(lo, u); hi = Math.max(hi, u);
                    zlo = Math.min(zlo, ww[2]); zhi = Math.max(zhi, ww[2]);
                }
            }
            float xa = x0 + (float) (lo * k), xb = x0 + (float) (hi * k), ya, yb;
            if (f.cara == NPieza.ARRIBA) { ya = y0 - (float) (f.prof * k); yb = y0; }
            else if (f.cara == NPieza.ABAJO) { ya = y0 + h; yb = y0 + h + (float) (f.prof * k); }
            else { ya = y0 + h - (float) (zhi * k); yb = y0 + h - (float) (zlo * k); }
            c.drawRect(xa, ya, xb, yb, linea);
            if (clave != null && f.cara != NPieza.LADO) cotaV(c, ya, yb, xb, xb + 14, NBoceto.n(f.prof), clave);
        }
    }

    /**
     * v9.2 · Un hueco hecho de lado, en la vista de frente (eje 0: x, mira hacia −y) o la del lado derecho (eje 1: y, mira hacia +x).
     * Si ese lado da de cara a la vista, se ve el hueco con su forma; si no, sus líneas ocultas.
     */
    private void ladoEnVista(Canvas c, NPieza.Perf f, double[] bb, float x0, float y0, float h, int eje1, int signo) {
        int n = p.contorno.length;
        double[] a = p.contorno[f.lado], b = p.contorno[(f.lado + 1) % n];
        double L = Math.max(1e-9, Math.hypot(b[0] - a[0], b[1] - a[1]));
        double nx = (b[1] - a[1]) / L, ny = -(b[0] - a[0]) / L;
        boolean deFrente = eje1 == 0 ? ny < -0.99 : nx > 0.99;
        for (double[][] q : NPieza.huecos(f)) {
            Path pa = new Path();
            for (int i = 0; i < q.length; i++) {
                double[] w = p.enLado(f.lado, q[i][0], q[i][1], 0);
                float x = x0 + (float) (((eje1 == 0 ? w[0] : w[1]) - (eje1 == 0 ? bb[0] : bb[1])) * k), y = y0 + h - (float) (w[2] * k);
                if (i == 0) pa.moveTo(x, y); else pa.lineTo(x, y);
            }
            pa.close();
            c.drawPath(pa, deFrente ? linea : oculto);
            double[] cb = NBoceto.caja(q);
            double[] cw = p.enLado(f.lado, (cb[0] + cb[2]) / 2, (cb[1] + cb[3]) / 2, 0);
            float cx = x0 + (float) (((eje1 == 0 ? cw[0] : cw[1]) - (eje1 == 0 ? bb[0] : bb[1])) * k), cy = y0 + h - (float) (cw[2] * k);
            c.drawLine(cx - 6, cy, cx + 6, cy, eje);
            c.drawLine(cx, cy - 6, cx, cy + 6, eje);
        }
    }

    // ------------------------------------------------------------------
    //  cotas completas (como AutoCAD): líneas de extensión, flechas y número
    // ------------------------------------------------------------------

    private void flecha(Canvas c, float x, float y, float dx, float dy) {
        float L = (float) Math.hypot(dx, dy);
        if (L < 1e-3) return;
        float ux = dx / L, uy = dy / L, s = 5.5f, a = 1.6f;
        Path pa = new Path();
        pa.moveTo(x, y);
        pa.lineTo(x - ux * s - uy * a, y - uy * s + ux * a);
        pa.lineTo(x - ux * s + uy * a, y - uy * s - ux * a);
        pa.close();
        c.drawPath(pa, relleno);
    }

    private void cotaH(Canvas c, float xa, float xb, float yObj, float yCota, String t, String clave) {
        if (Math.abs(xb - xa) < 0.5f) return;
        float[] o = off(clave);
        yCota += o[1];
        float sg = yCota > yObj ? 1 : -1;
        c.drawLine(xa, yObj + 2 * sg, xa, yCota + 3 * sg, fino);
        c.drawLine(xb, yObj + 2 * sg, xb, yCota + 3 * sg, fino);
        c.drawLine(xa, yCota, xb, yCota, fino);
        float lo = Math.min(xa, xb), hi = Math.max(xa, xb);
        flecha(c, lo, yCota, -1, 0);
        flecha(c, hi, yCota, 1, 0);
        txt.setTextAlign(Paint.Align.CENTER);
        float tw = txt.measureText(t);
        float tx = (lo + hi) / 2;
        if (tw + 6 > hi - lo) tx = hi + tw / 2 + 4;          // no cabe: afuera
        tx += o[0];
        c.drawText(t, tx, yCota - 2.5f, txt);
        zonas.add(new Object[]{clave, new RectF(tx - tw / 2 - 3, yCota - 12, tx + tw / 2 + 3, yCota + 3)});
    }

    private void cotaV(Canvas c, float ya, float yb, float xObj, float xCota, String t, String clave) {
        if (Math.abs(yb - ya) < 0.5f) return;
        float[] o = off(clave);
        xCota += o[0];
        float sg = xCota > xObj ? 1 : -1;
        c.drawLine(xObj + 2 * sg, ya, xCota + 3 * sg, ya, fino);
        c.drawLine(xObj + 2 * sg, yb, xCota + 3 * sg, yb, fino);
        c.drawLine(xCota, ya, xCota, yb, fino);
        float lo = Math.min(ya, yb), hi = Math.max(ya, yb);
        flecha(c, xCota, lo, 0, -1);
        flecha(c, xCota, hi, 0, 1);
        c.save();
        float ty = (lo + hi) / 2;
        float tw = txt.measureText(t);
        if (tw + 6 > hi - lo) ty = lo - tw / 2 - 4;
        ty += o[1];
        zonas.add(new Object[]{clave, new RectF(xCota - 13, ty - tw / 2 - 3, xCota + 3, ty + tw / 2 + 3)});
        c.rotate(-90, xCota - 2.5f, ty);
        txt.setTextAlign(Paint.Align.CENTER);
        c.drawText(t, xCota - 2.5f, ty, txt);
        c.restore();
    }

    private void cotaAlineada(Canvas c, float ax, float ay, float bx, float by, float sep, String t, String clave) {
        float dx = bx - ax, dy = by - ay, L = (float) Math.hypot(dx, dy);
        if (L < 1) return;
        float[] o = off(clave);
        sep += o[1];
        float nx = dy / L, ny = -dx / L;          // normal hacia afuera (contorno al derecho en el papel)
        float a2x = ax + nx * sep, a2y = ay + ny * sep, b2x = bx + nx * sep, b2y = by + ny * sep;
        c.drawLine(ax + nx * 2, ay + ny * 2, a2x + nx * 3, a2y + ny * 3, fino);
        c.drawLine(bx + nx * 2, by + ny * 2, b2x + nx * 3, b2y + ny * 3, fino);
        c.drawLine(a2x, a2y, b2x, b2y, fino);
        flecha(c, a2x, a2y, -dx, -dy);
        flecha(c, b2x, b2y, dx, dy);
        float ang = (float) Math.toDegrees(Math.atan2(dy, dx));
        if (ang > 90) ang -= 180;
        if (ang < -90) ang += 180;
        c.save();
        float mx = (a2x + b2x) / 2 + nx * 3, my = (a2y + b2y) / 2 + ny * 3;
        c.rotate(ang, mx, my);
        txt.setTextAlign(Paint.Align.CENTER);
        c.drawText(t, mx, my, txt);
        c.restore();
        float tw = txt.measureText(t);
        zonas.add(new Object[]{clave, new RectF(mx - tw / 2 - 3, my - tw / 2 - 3, mx + tw / 2 + 3, my + tw / 2 + 3), nx, ny});
    }

    private void directriz(Canvas c, float x, float y, String t, String clave) {
        float[] o = off(clave);
        float ex = x + 22 + o[0], ey = y - 18 + o[1];
        // v9.8: si el letrero cae sobre la raya de arriba (o de abajo) de la pieza, se corre para que quede despejado
        if (!Float.isNaN(limArriba) && o[0] == 0 && o[1] == 0) {
            if (ey > limArriba - 12 && ey < limArriba + 13) ey = Math.min(limAbajo - 4, limArriba + 13);
            if (ey > limAbajo - 4 && ey < limAbajo + 12) ey = limAbajo + 13;
        }
        c.drawLine(x, y, ex, ey, fino);
        flecha(c, x, y, x - ex, y - ey);
        txt.setTextAlign(Paint.Align.LEFT);
        float tw = txt.measureText(t);
        c.drawLine(ex, ey, ex + tw + 4, ey, fino);
        c.drawText(t, ex + 2, ey - 2, txt);
        zonas.add(new Object[]{clave, new RectF(ex - 2, ey - 12, ex + tw + 6, ey + 3), "libre"});
    }

    // ------------------------------------------------------------------
    //  rótulo y notas
    // ------------------------------------------------------------------

    private void titulo(Canvas c, String t, float x, float y) {
        txt.setTextAlign(Paint.Align.LEFT);
        txt.setTextSize(9);
        txt.setFakeBoldText(true);
        c.drawText(t, x, y, txt);
        txt.setFakeBoldText(false);
        txt.setTextSize(8);
    }

    private void notas(Canvas c, float x, float y, double bh) {
        ArrayList<String> ls = new ArrayList<>();
        ls.add("NOTAS:");
        ls.add("Medidas en milímetros (mm).");
        ls.add("Espesor / largo: " + NBoceto.n(p.alto) + " mm.");
        int i = 1;
        for (NPieza.Perf f : p.perfs) ls.add((i++) + ". " + f.texto());
        txt.setTextAlign(Paint.Align.LEFT);
        float yy = y;
        for (String s : ls) {
            if (yy > H - MARGEN - ROTULO - 8) break;
            c.drawText(recortar(s, 230), x, yy, txt);
            yy += 11;
        }
    }

    private String recortar(String s, float max) {
        if (txt.measureText(s) <= max) return s;
        while (s.length() > 3 && txt.measureText(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void rotulo(Canvas c) {
        float y0 = H - MARGEN - ROTULO, x0 = MARGEN, x1 = W - MARGEN;
        c.drawRect(x0, y0, x1, H - MARGEN, linea);
        float[] cols = {x0, x0 + 230, x0 + 340, x0 + 450, x1};
        for (int i = 1; i < cols.length - 1; i++) c.drawLine(cols[i], y0, cols[i], H - MARGEN, fino);
        c.drawLine(x0, y0 + ROTULO / 2, x1, y0 + ROTULO / 2, fino);
        String fecha = new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date());
        String[][] celdas = {
                {"PIEZA", p.nombre.isEmpty() ? "sin nombre" : p.nombre},
                {"MATERIAL", NPieza.MATERIALES[Math.max(0, Math.min(p.material, NPieza.MATERIALES.length - 1))]},
                {"PESO", String.format(Locale.US, "%.3f kg", p.pesoKg())},
                {"ESCALA", escala},
                {"HOJA", "Carta · 1 de 1"},
                {"FECHA", fecha},
                {"PROGRAMA", "ChpWork " + NucleoActivity.VERSION},
                {"DIBUJÓ", "Chepe Gallego"}};
        for (int i = 0; i < 8; i++) {
            int col = i % 4, fila = i / 4;
            float cx = cols[col] + 4, cy = y0 + fila * ROTULO / 2;
            txt.setTextAlign(Paint.Align.LEFT);
            txt.setTextSize(6.5f);
            c.drawText(celdas[i][0], cx, cy + 9, txt);
            txt.setTextSize(i == 0 ? 13 : 10);
            txt.setFakeBoldText(i == 0);
            c.drawText(recortar(celdas[i][1], cols[col + 1] - cols[col] - 8), cx, cy + 28, txt);
            txt.setFakeBoldText(false);
        }
        txt.setTextSize(8);
    }

    // ------------------------------------------------------------------
    //  ayudas
    // ------------------------------------------------------------------

    private Path poli(double[][] q, double[] bb, float x0, float y0) {
        Path pa = new Path();
        for (int i = 0; i < q.length; i++) {
            float x = px(q[i][0], bb, x0), y = py(q[i][1], bb, y0);
            if (i == 0) pa.moveTo(x, y); else pa.lineTo(x, y);
        }
        pa.close();
        return pa;
    }

    private static boolean esRectDerecho(double[][] q) {
        if (q.length != 4) return false;
        for (int i = 0; i < 4; i++) {
            double[] a = q[i], b = q[(i + 1) % 4];
            if (Math.abs(a[0] - b[0]) > 1e-6 && Math.abs(a[1] - b[1]) > 1e-6) return false;
        }
        return true;
    }

    private static void agregarUnico(List<Double> l, double v) {
        for (double x : l) if (Math.abs(x - v) < 1e-6) return;
        l.add(v);
    }

    // ------------------------------------------------------------------
    //  v9.2 · La hoja en pantalla: se ve como sale impresa; el número de una cota se corre con el dedo
    // ------------------------------------------------------------------

    static final class Hoja extends android.view.View {
        final NPlano pl;
        Runnable alMover;
        /** v9.7 · modo NOTA: el siguiente toque pone la punta de la flecha. */
        boolean modoNota;
        java.util.function.BiConsumer<Float, Float> alNota;
        java.util.function.IntConsumer alTocarNota;
        private float esc = 1, zoom = 1, panX, panY, lx, ly, x0, y0;
        private String agarrada;
        private boolean libre, movio;
        private float nxA, nyA;

        Hoja(android.content.Context c, NPlano pl) { super(c); this.pl = pl; }

        @Override
        protected void onDraw(Canvas c) {
            c.drawColor(0xFF2B2F36);
            esc = Math.min(getWidth() / W, getHeight() / H) * zoom;
            c.save();
            float ox = (getWidth() - W * esc) / 2 + panX, oy = (getHeight() - H * esc) / 2 + panY;
            c.translate(ox, oy);
            c.scale(esc, esc);
            pl.dibujar(c);
            if (agarrada != null) {
                for (Object[] z : pl.zonas) if (agarrada.equals(z[0])) {
                    Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
                    m.setStyle(Paint.Style.STROKE); m.setStrokeWidth(1.2f); m.setColor(0xFFFF9800);
                    c.drawRect((RectF) z[1], m);
                }
            }
            c.restore();
        }

        private float[] aHoja(float x, float y) {
            float ox = (getWidth() - W * esc) / 2 + panX, oy = (getHeight() - H * esc) / 2 + panY;
            return new float[]{(x - ox) / esc, (y - oy) / esc};
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    x0 = lx = x; y0 = ly = y; movio = false; agarrada = null;
                    float[] h = aHoja(x, y);
                    for (int i = pl.zonas.size() - 1; i >= 0; i--) {
                        Object[] z = pl.zonas.get(i);
                        RectF r = new RectF((RectF) z[1]);
                        r.inset(-8, -8);
                        if (r.contains(h[0], h[1])) {
                            agarrada = (String) z[0];
                            libre = z.length > 2 && "libre".equals(z[2]);
                            if (z.length > 3) { nxA = (Float) z[2]; nyA = (Float) z[3]; } else { nxA = 0; nyA = 0; }
                            break;
                        }
                    }
                    invalidate();
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE: {
                    if (Math.hypot(x - x0, y - y0) > 6) movio = true;
                    float dx = (x - lx) / esc, dy = (y - ly) / esc;
                    if (agarrada != null) {
                        float[] o = pl.p.planoOff.get(agarrada);
                        if (o == null) { o = new float[]{0, 0}; pl.p.planoOff.put(agarrada, o); }
                        if (nxA != 0 || nyA != 0) o[1] += dx * nxA + dy * nyA;        // alineada: se aleja o se acerca
                        else { o[0] += dx; o[1] += dy; }
                        if (alMover != null) alMover.run();
                    } else if (zoom > 1) { panX += x - lx; panY += y - ly; }
                    lx = x; ly = y;
                    invalidate();
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                    if (!movio && modoNota) {
                        modoNota = false;
                        float[] h = aHoja(x, y);
                        agarrada = null;
                        if (alNota != null) alNota.accept(h[0], h[1]);
                        invalidate();
                        return true;
                    }
                    if (!movio && agarrada != null && agarrada.startsWith("nota") && alTocarNota != null) {
                        int k = -1;
                        try { k = Integer.parseInt(agarrada.substring(4)); } catch (Exception ignored) { }
                        agarrada = null;
                        if (k >= 0) alTocarNota.accept(k);
                        invalidate();
                        return true;
                    }
                    if (!movio && agarrada == null) {          // toque en blanco: acercar / alejar
                        zoom = zoom > 1.5f ? 1 : 2.4f;
                        if (zoom == 1) { panX = 0; panY = 0; }
                        else {
                            float[] h = aHoja(x, y);
                            panX = (W / 2 - h[0]) * Math.min(getWidth() / W, getHeight() / H) * zoom;
                            panY = (H / 2 - h[1]) * Math.min(getWidth() / W, getHeight() / H) * zoom;
                        }
                    }
                    agarrada = null;
                    invalidate();
                    return true;
            }
            return true;
        }
    }
}
