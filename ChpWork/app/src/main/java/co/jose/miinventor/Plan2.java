package co.jose.miinventor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import co.jose.chpdxf.Anillo;
import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Curva;
import co.jose.chpdxf.M;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;

/**
 * v10 · El corazón del PLANO (2D, como AutoCAD): líneas, círculos, arcos y bloques amarrados
 * con cotas y con los 12 amarres geométricos. No usa Android, para poderlo probar aparte.
 * Regla: el primero que se toca manda y el segundo se acomoda. Un bloque se mueve o gira entero.
 */
final class Plan2 {
    static final int LIN = 0, CIR = 1, ARC = 2, BLO = 3, TXT = 4;
    // los 12 amarres
    static final int PAR = 0, PER = 1, HOR = 2, VER = 3, COL = 4, TAN = 5, CON = 6, UNI = 7, IGU = 8, SIM = 9, SUA = 10, FIJ = 11, MED = 12;
    // las cotas
    static final int LAR = 20, ANG = 21, DIS = 22, PED = 23, RAD = 24, DIA = 25, GAP = 26;
    static final String[] NOMBRES = {"Paralela", "Perpendicular", "Horizontal", "Vertical", "Colineal", "Tangente", "Concéntrica", "Unidas", "Igual", "Simétrica", "Suave", "Fija", "Centrada"};
    static final String[] SIGNOS = {"∥", "⊥", "—", "❘", "⋯", "⌒", "◎", "•", "=", "⋈", "∿", "⏚", "½"};

    static final class Ent {
        int id, tipo; double[] v;            // LIN x1 y1 x2 y2 · CIR cx cy r · ARC cx cy r a0 a1 · BLO px py giro · TXT x y
        Bloque b; double sx = 1, sy = 1, cx, cy;   // bloque: escala/espejo y su centro propio
        int color; boolean solido, oculta; String txt = ""; double alto = 5;
        double[] par; int num;               // par: lo que se puede medir: {0 rectángulo / 1 vidrio, ancho, alto, vidrio 1, vidrio 2, separación}; num: Vidrio 1, Vidrio 2…
        List<Curva> bordes;                  // los tramos del bloque, en orden
        Ent copia() { Ent e = new Ent(); e.id = id; e.tipo = tipo; e.v = v.clone(); e.b = b; e.sx = sx; e.sy = sy; e.cx = cx; e.cy = cy; e.color = color; e.solido = solido; e.oculta = oculta; e.txt = txt; e.alto = alto; e.bordes = bordes; e.par = par == null ? null : par.clone(); e.num = num; return e; }
        boolean rect() { return tipo == BLO && par != null && par[0] == 0; }
        boolean vidrio() { return tipo == BLO && par != null && par[0] == 1; }
        /** De la librería: no se le cambia la forma. */
        boolean intocable() { return tipo == BLO && par == null; }
        double[] matriz() {
            double c = Math.cos(v[2]), s = Math.sin(v[2]), a = c * sx, b1 = s * sx, c1 = -s * sy, d = c * sy;
            return new double[]{a, b1, c1, d, v[0] - a * cx - c1 * cy, v[1] - b1 * cx - d * cy};
        }
        List<Curva> bordes() { if (bordes == null) { bordes = new ArrayList<>(); for (Anillo a : b.anillos) bordes.addAll(a.tramos); } return bordes; }
    }

    /** Lo que tocó el cuadrito: una entidad y, si es bloque, cuál de sus bordes. */
    static final class Ref {
        final int e, s; Ref(int e, int s) { this.e = e; this.s = s; }
        boolean es(Ref o) { return o != null && o.e == e && o.s == s; }
    }

    static final class Amarre {
        int id, tipo; Ref[] r; int[] k = {-1, -1, -1}; double val; boolean apagado;
        int s1 = 1, s2 = 1, s3 = 1;          // sentidos, para que no se voltee
        double off = 10;                      // separación de la cota
        boolean cota() { return tipo >= LAR && tipo != GAP; }
        boolean conValor() { return tipo >= LAR; }
        Amarre copia() { Amarre a = new Amarre(); a.id = id; a.tipo = tipo; a.r = r.clone(); a.k = k.clone(); a.val = val; a.apagado = apagado; a.s1 = s1; a.s2 = s2; a.s3 = s3; a.off = off; return a; }
        boolean toca(int id) { for (Ref q : r) if (q != null && q.e == id) return true; return false; }
        String nombre() { switch (tipo) { case LAR: return "Cota de largo"; case ANG: return "Cota de ángulo"; case DIS: return "Cota de distancia"; case PED: return "Cota de un pedazo"; case RAD: return "Radio"; case DIA: return "Diámetro"; case GAP: return "Separación"; default: return NOMBRES[tipo]; } }
        String valor() { return !conValor() ? "" : tipo == ANG ? Montaje.num(Math.toDegrees(val)) + "°" : (tipo == RAD ? "R" : tipo == DIA ? "Ø" : "") + num2(val); }
    }

    static String num2(double v) { double q = Math.round(v * 100) / 100.0; return q == Math.rint(q) ? String.valueOf((long) q) : String.valueOf(q).replace('.', ','); }

    final Map<Integer, Ent> ents = new LinkedHashMap<>();
    final List<Amarre> amarres = new ArrayList<>();
    List<Curva> fondo = new ArrayList<>();
    String nombre = "";
    private int sig = 1;
    String error = "";

    Plan2 copia() {
        Plan2 p = new Plan2(); for (Ent e : ents.values()) p.ents.put(e.id, e.copia()); for (Amarre a : amarres) p.amarres.add(a.copia()); p.fondo = fondo; p.nombre = nombre; p.sig = sig; return p;
    }
    void poner(Plan2 o) {   // las que siguen vivas conservan su objeto, para que nadie se quede con una vieja en la mano
        Map<Integer, Ent> ya = new HashMap<>(ents); Map<Integer, Amarre> am = new HashMap<>(); for (Amarre a : amarres) am.put(a.id, a); Plan2 c = o.copia(); ents.clear(); amarres.clear();
        for (Ent e : c.ents.values()) { Ent v = ya.get(e.id); if (v == null || v.tipo != e.tipo) { ents.put(e.id, e); continue; } v.v = e.v; v.b = e.b; v.bordes = e.bordes; v.sx = e.sx; v.sy = e.sy; v.cx = e.cx; v.cy = e.cy; v.color = e.color; v.solido = e.solido; v.oculta = e.oculta; v.txt = e.txt; v.alto = e.alto; v.par = e.par; v.num = e.num; ents.put(e.id, v); }
        for (Amarre a : c.amarres) { Amarre v = am.get(a.id); if (v == null) { amarres.add(a); continue; } v.tipo = a.tipo; v.r = a.r; v.k = a.k; v.val = a.val; v.apagado = a.apagado; v.s1 = a.s1; v.s2 = a.s2; v.s3 = a.s3; v.off = a.off; amarres.add(v); }
        fondo = o.fondo; nombre = o.nombre; sig = o.sig; }
    boolean vacio() { return ents.isEmpty(); }

    // ---------------- crear ----------------

    Ent nueva(int tipo, double... v) { Ent e = new Ent(); e.id = sig++; e.tipo = tipo; e.v = v; ents.put(e.id, e); return e; }
    Ent bloque(Bloque b, double[] m) {
        Ent e = nueva(BLO, 0, 0, 0); e.b = b; double[] c = b.caja(); e.cx = (c[0] + c[2]) / 2; e.cy = (c[1] + c[3]) / 2;
        e.sx = Math.hypot(m[0], m[1]); e.sy = (m[0] * m[3] - m[1] * m[2]) / e.sx; e.v[2] = Math.atan2(m[1], m[0]); e.v[0] = M.x(m, e.cx, e.cy); e.v[1] = M.y(m, e.cx, e.cy); return e;
    }
    Amarre amarre(int tipo, Ref... r) { Amarre a = new Amarre(); a.id = sig++; a.tipo = tipo; a.r = r; return a; }

    static Ref ref(Ent e) { return new Ref(e.id, -1); }

    // ---------------- geometría de lo tocado ----------------

    boolean esLinea(Ref r) { Ent e = ents.get(r.e); return e != null && (e.tipo == LIN || (e.tipo == BLO && r.s >= 0 && !e.bordes().get(r.s).arco())); }
    boolean esCurva(Ref r) { Ent e = ents.get(r.e); return e != null && (e.tipo == CIR || e.tipo == ARC || (e.tipo == BLO && r.s >= 0 && e.bordes().get(r.s).arco())); }

    double[] linea(Ref r) {
        Ent e = ents.get(r.e); if (e.tipo == LIN) return e.v; Curva c = e.bordes().get(r.s); double[] m = e.matriz();
        return new double[]{M.x(m, c.x1, c.y1), M.y(m, c.x1, c.y1), M.x(m, c.x2, c.y2), M.y(m, c.x2, c.y2)};
    }
    /** cx, cy, r */
    double[] curva(Ref r) {
        Ent e = ents.get(r.e); if (e.tipo != BLO) return e.v; Curva c = e.bordes().get(r.s); double[] m = e.matriz(); return new double[]{M.x(m, c.cx, c.cy), M.y(m, c.cx, c.cy), c.r * e.sx};
    }
    /** k: 0 y 1 = puntas, 2 = centro (o mitad de la línea). */
    double[] punto(Ref r, int k) {
        Ent e = ents.get(r.e);
        if (e.tipo == TXT) return new double[]{e.v[0], e.v[1]};
        if (esLinea(r)) { double[] l = linea(r); return k == 0 ? new double[]{l[0], l[1]} : k == 1 ? new double[]{l[2], l[3]} : new double[]{(l[0] + l[2]) / 2, (l[1] + l[3]) / 2}; }
        if (e.tipo == BLO && r.s < 0) return new double[]{e.v[0], e.v[1]};
        if (k == 2 || e.tipo == CIR) { double[] c = curva(r); return new double[]{c[0], c[1]}; }
        if (e.tipo == ARC) { double a = k == 0 ? e.v[3] : e.v[4]; return new double[]{e.v[0] + e.v[2] * Math.cos(a), e.v[1] + e.v[2] * Math.sin(a)}; }
        Curva c = e.bordes().get(r.s); double[] m = e.matriz(); return k == 0 ? new double[]{M.x(m, c.x1, c.y1), M.y(m, c.x1, c.y1)} : new double[]{M.x(m, c.x2, c.y2), M.y(m, c.x2, c.y2)};
    }
    static double largo(double[] l) { return Math.hypot(l[2] - l[0], l[3] - l[1]); }
    static double[] cruce(double[] a, double[] b) {
        double dx = a[2] - a[0], dy = a[3] - a[1], ex = b[2] - b[0], ey = b[3] - b[1], d = dx * ey - dy * ex; if (Math.abs(d) < 1e-9 * largo(a) * largo(b)) return null;
        double t = ((b[0] - a[0]) * ey - (b[1] - a[1]) * ex) / d; return new double[]{a[0] + t * dx, a[1] + t * dy, t};
    }
    /** Punto de una cota de pedazo: punta, centro, o cruce con otra línea (k = 3). */
    double[] puntoPed(Amarre a, int i) { if (a.k[i] == 3) { double[] c = cruce(linea(a.r[0]), linea(a.r[i])); return c == null ? new double[]{0, 0} : c; } return punto(a.r[i], a.k[i]); }

    static double lado(double[] l, double x, double y) { double n = largo(l); return ((l[2] - l[0]) * (y - l[1]) - (l[3] - l[1]) * (x - l[0])) / Math.max(1e-12, n); }
    static double wrap(double a) { while (a > Math.PI) a -= 2 * Math.PI; while (a <= -Math.PI) a += 2 * Math.PI; return a; }
    private static double ang(double[] l, int s) { return s > 0 ? Math.atan2(l[3] - l[1], l[2] - l[0]) : Math.atan2(l[1] - l[3], l[0] - l[2]); }

    double[] caja(Ent e) {
        double[] c = {1e30, 1e30, -1e30, -1e30};
        switch (e.tipo) {
            case LIN: Anillo.meter(c, e.v[0], e.v[1]); Anillo.meter(c, e.v[2], e.v[3]); break;
            case CIR: Anillo.meter(c, e.v[0] - e.v[2], e.v[1] - e.v[2]); Anillo.meter(c, e.v[0] + e.v[2], e.v[1] + e.v[2]); break;
            case ARC: { double[] q = arco(e).puntos(0.1); for (int i = 0; i < q.length; i += 2) Anillo.meter(c, q[i], q[i + 1]); break; }
            case BLO: return new Pieza(e.b, e.matriz()).caja();
            default: Anillo.meter(c, e.v[0], e.v[1]); Anillo.meter(c, e.v[0] + e.alto * 0.62 * Math.max(1, e.txt.length()), e.v[1] + e.alto);
        }
        return c;
    }
    static Curva arco(Ent e) { return Curva.arco(e.v[0], e.v[1], e.v[2], e.v[3], e.v[4] - e.v[3]); }

    // ---------------- lo que exige cada amarre ----------------

    private static final double ANGESC = 60;   // un radián pesa como 60 mm

    /** Lo que le falta a cada amarre para cumplirse (ceros = cumplido). */
    private double[] falta(Amarre a) {
        Ref p = a.r[0], q = a.r.length > 1 ? a.r[1] : null;
        switch (a.tipo) {
            case PAR: return new double[]{ANGESC * Math.sin(ang(linea(q), 1) - ang(linea(p), 1))};
            case PER: return new double[]{ANGESC * Math.cos(ang(linea(q), 1) - ang(linea(p), 1))};
            case HOR: { double[] l = linea(p); return new double[]{l[3] - l[1]}; }
            case VER: { double[] l = linea(p); return new double[]{l[2] - l[0]}; }
            case COL: { double[] l = linea(p), m = linea(q); return new double[]{lado(l, m[0], m[1]), lado(l, m[2], m[3])}; }
            case TAN: if (esLinea(p) || esLinea(q)) { double[] l = linea(esLinea(p) ? p : q), c = curva(esLinea(p) ? q : p); return new double[]{lado(l, c[0], c[1]) - a.s1 * c[2]}; }
                else { double[] c = curva(p), e = curva(q); return new double[]{Math.hypot(e[0] - c[0], e[1] - c[1]) - (a.s1 > 0 ? c[2] + e[2] : Math.abs(c[2] - e[2]))}; }
            case CON: { double[] c = curva(p), e = curva(q); return new double[]{e[0] - c[0], e[1] - c[1]}; }
            case UNI: { double[] c = punto(p, a.k[0]), e = punto(q, a.k[1]); return new double[]{e[0] - c[0], e[1] - c[1]}; }
            case IGU: return new double[]{esLinea(p) ? largo(linea(q)) - largo(linea(p)) : curva(q)[2] - curva(p)[2]};
            case SIM: { double[] ej = linea(a.r[2]);
                if (esLinea(p)) { double[] u = refl(ej, punto(p, 0)), w = refl(ej, punto(p, 1)), x = punto(q, a.s1 > 0 ? 0 : 1), y = punto(q, a.s1 > 0 ? 1 : 0); return new double[]{x[0] - u[0], x[1] - u[1], y[0] - w[0], y[1] - w[1]}; }
                double[] u = refl(ej, punto(p, 2)), x = curva(q); return new double[]{x[0] - u[0], x[1] - u[1], x[2] - curva(p)[2]}; }
            case SUA: { double[] c = punto(p, a.k[0]), e = punto(q, a.k[1]); return new double[]{e[0] - c[0], e[1] - c[1], ANGESC * Math.sin(tangente(q, a.k[1]) - tangente(p, a.k[0]))}; }
            case LAR: return new double[]{largo(linea(p)) - a.val};
            case ANG: return new double[]{ANGESC * wrap(ang(linea(q), a.s2) - ang(linea(p), a.s1) - a.s3 * a.val)};
            case DIS: {
                if (esLinea(p)) { double[] c = punto(q, 2); return new double[]{lado(linea(p), c[0], c[1]) - a.s1 * a.val}; }
                if (esLinea(q)) { double[] c = punto(p, 2); return new double[]{lado(linea(q), c[0], c[1]) - a.s1 * a.val}; }
                double[] c = punto(p, 2), e = punto(q, 2); return new double[]{Math.hypot(e[0] - c[0], e[1] - c[1]) - a.val}; }
            case PED: { double[] l = linea(p), c = puntoPed(a, 1), e = puntoPed(a, 2); double n = largo(l); return new double[]{((e[0] - c[0]) * (l[2] - l[0]) + (e[1] - c[1]) * (l[3] - l[1])) / n - a.s1 * a.val}; }
            case GAP: {
                if (esLinea(p) && esLinea(q)) { double[] l = linea(p), m = linea(q); return new double[]{lado(l, m[0], m[1]) - a.s1 * a.val, lado(l, m[2], m[3]) - a.s1 * a.val}; }
                if (esLinea(p) || esLinea(q)) { double[] c = curva(esLinea(p) ? q : p); return new double[]{lado(linea(esLinea(p) ? p : q), c[0], c[1]) - a.s1 * (a.val + c[2])}; }
                double[] c = curva(p), e = curva(q); return new double[]{Math.hypot(e[0] - c[0], e[1] - c[1]) - c[2] - e[2] - a.val}; }
            case MED: { double[] l = linea(p), m = punto(q, 2); double d = lado(l, m[0], m[1]) / 2; Ref z = a.r[2];
                if (esLinea(z)) { double[] k = linea(z); return new double[]{lado(l, k[0], k[1]) - d, lado(l, k[2], k[3]) - d}; } double[] c = punto(z, 2); return new double[]{lado(l, c[0], c[1]) - d}; }
            case RAD: return new double[]{curva(p)[2] - a.val};
            case DIA: return new double[]{2 * curva(p)[2] - a.val};
            default: return new double[0];
        }
    }
    static double seg(double x, double y, double x1, double y1, double x2, double y2) { double dx = x2 - x1, dy = y2 - y1, n = dx * dx + dy * dy, t = n == 0 ? 0 : Math.max(0, Math.min(1, ((x - x1) * dx + (y - y1) * dy) / n)); return Math.hypot(x1 + t * dx - x, y1 + t * dy - y); }
    static double[] refl(double[] l, double[] p) { double d = lado(l, p[0], p[1]), n = largo(l), nx = -(l[3] - l[1]) / n, ny = (l[2] - l[0]) / n; return new double[]{p[0] - 2 * d * nx, p[1] - 2 * d * ny}; }
    private double tangente(Ref r, int k) { if (esLinea(r)) return ang(linea(r), 1); double[] c = curva(r), p = punto(r, k); return Math.atan2(p[1] - c[1], p[0] - c[0]) + Math.PI / 2; }

    /** Mira cómo está el dibujo ahora y guarda los sentidos (de qué lado, hacia dónde abre), para que después no se voltee. */
    void orientar(Amarre a) {
        Ref p = a.r[0], q = a.r.length > 1 ? a.r[1] : null;
        switch (a.tipo) {
            case TAN: if (esLinea(p) || esLinea(q)) { double[] c = curva(esLinea(p) ? q : p); a.s1 = lado(linea(esLinea(p) ? p : q), c[0], c[1]) >= 0 ? 1 : -1; }
                else { double[] c = curva(p), e = curva(q); double d = Math.hypot(e[0] - c[0], e[1] - c[1]); a.s1 = Math.abs(d - c[2] - e[2]) <= Math.abs(d - Math.abs(c[2] - e[2])) ? 1 : -1; } break;
            case SIM: if (esLinea(p)) { double[] u = refl(linea(a.r[2]), punto(p, 0)), x = punto(q, 0), y = punto(q, 1); a.s1 = Math.hypot(x[0] - u[0], x[1] - u[1]) <= Math.hypot(y[0] - u[0], y[1] - u[1]) ? 1 : -1; } break;
            case ANG: { double[] l = linea(p), m = linea(q), c = cruce(l, m); double x = c == null ? l[0] : c[0], y = c == null ? l[1] : c[1];
                a.s1 = Math.hypot(l[0] - x, l[1] - y) <= Math.hypot(l[2] - x, l[3] - y) ? 1 : -1; a.s2 = Math.hypot(m[0] - x, m[1] - y) <= Math.hypot(m[2] - x, m[3] - y) ? 1 : -1; a.s3 = wrap(ang(m, a.s2) - ang(l, a.s1)) >= 0 ? 1 : -1; break; }
            case DIS: if (esLinea(p)) { double[] c = punto(q, 2); a.s1 = lado(linea(p), c[0], c[1]) >= 0 ? 1 : -1; } else if (esLinea(q)) { double[] c = punto(p, 2); a.s1 = lado(linea(q), c[0], c[1]) >= 0 ? 1 : -1; } break;
            case GAP: { boolean lp = esLinea(p); if (!lp && !esLinea(q)) break; double[] l = linea(lp ? p : q); Ref o = lp ? q : p; double[] m = punto(o, 2); double d = lado(l, m[0], m[1]); Ent e = ents.get(o.e); double[] k = e.tipo == BLO ? new double[]{e.v[0], e.v[1]} : medio(figura(o.e)); double dc = lado(l, k[0], k[1]); a.s1 = (Math.abs(dc) > Math.abs(d) ? dc : d) >= 0 ? 1 : -1; break; }
            case PED: a.s1 = 1; { double v = a.val; a.val = 0; a.s1 = falta(a)[0] >= 0 ? 1 : -1; a.val = v; } break;
            default: break;
        }
    }

    /** Cuánto mide hoy lo que esa cota acota. */
    double medir(Amarre a) {
        Ref p = a.r[0], q = a.r.length > 1 ? a.r[1] : null;
        switch (a.tipo) {
            case LAR: return largo(linea(p));
            case ANG: return Math.abs(wrap(ang(linea(q), a.s2) - ang(linea(p), a.s1)));
            case RAD: return curva(p)[2];
            case DIA: return 2 * curva(p)[2];
            case GAP: { double v = a.val; a.val = 0; double f = falta(a)[0] * (esLinea(p) || esLinea(q) ? a.s1 : 1); a.val = v; return Math.max(0, f); }
            default: { double v = a.val; a.val = 0; double f = Math.abs(falta(a)[0]); a.val = v; return f; }
        }
    }

    // ---------------- el que resuelve ----------------

    boolean viva(Amarre a) { return vale(a); }
    private boolean vale(Amarre a) { if (a.apagado) return false; for (Ref q : a.r) if (!ents.containsKey(q.e)) return false; return true; }

    private boolean fija(int id) { for (Amarre a : amarres) if (a.tipo == FIJ && !a.apagado && a.r[0].e == id) return true; return false; }

    /** Todo lo que está amarrado, directa o indirectamente, con esas entidades. */
    private Set<Integer> cadena(Set<Integer> ini) {
        Set<Integer> s = new LinkedHashSet<>(ini); boolean mas = true;
        while (mas) { mas = false; for (Amarre a : amarres) { if (!vale(a) || a.tipo == FIJ) continue; boolean t = false; for (Ref q : a.r) if (s.contains(q.e) && !fija(q.e)) t = true; if (t) for (Ref q : a.r) if (s.add(q.e)) mas = true; } }
        return s;
    }

    private double[] pesos(Ent e, double f) {
        double[] w = new double[e.v.length]; Arrays.fill(w, f);
        if (e.tipo == BLO) { double[] c = e.b.caja(); double r = Math.max(1, Math.hypot(c[2] - c[0], c[3] - c[1]) / 2 * e.sx); w[2] = f / (r * r); }
        if (e.tipo == ARC) { double r = Math.max(0.1, e.v[2]); w[3] = w[4] = f / (r * r); w[2] = f * 1e-3; }
        // un círculo no cambia de tamaño solo
        if (e.tipo == CIR) { boolean puede = false; for (Amarre a : amarres) if (!a.apagado && (a.tipo == IGU || a.tipo == SIM || a.tipo == TAN || a.tipo == SUA || a.tipo == RAD || a.tipo == DIA) && a.toca(e.id)) puede = true; if (!puede) w[2] = 0; }
        // una punta en el 0,0 prefiere quedarse quieta
        if (e.tipo == LIN) for (int i = 0; i < 4; i += 2) if (Math.hypot(e.v[i], e.v[i + 1]) < 1e-9) w[i] = w[i + 1] = f * 1e-3;
        return w;
    }

    private double[][] jaco; private double[] resto; private int[][] donde; private double[] peso; private double[][] vars;

    private void sistema(List<Amarre> l, Map<Integer, Integer> base, int n) {
        List<double[]> f = new ArrayList<>(); List<Double> r = new ArrayList<>();
        for (Amarre a : l) {
            double[] f0 = falta(a); int k0 = f.size(); for (double q : f0) { f.add(new double[n]); r.add(q); }
            Set<Integer> ya = new HashSet<>();
            for (Ref q : a.r) { if (!ya.add(q.e) || !base.containsKey(q.e)) continue; Ent e = ents.get(q.e); int b = base.get(q.e);
                for (int i = 0; i < e.v.length; i++) { double h = 1e-5 * (peso[b + i] < 0.5e-3 ? 0.1 : 1), v = e.v[i]; e.v[i] = v + h; double[] fa = falta(a); e.v[i] = v - h; double[] fb = falta(a); e.v[i] = v; for (int j = 0; j < f0.length; j++) f.get(k0 + j)[b + i] = (fa[j] - fb[j]) / (2 * h); } }
        }
        jaco = f.toArray(new double[0][]); resto = new double[r.size()]; for (int i = 0; i < resto.length; i++) resto[i] = r.get(i);
    }

    private static double norma(double[] r) { double m = 0; for (double q : r) m += q * q; return Math.sqrt(m); }

    /** Acomoda lo amarrado a «ini» moviendo lo menos posible. jefes = los que mandan (casi no se mueven). quietas: índice del vértice de una línea que no se mueve. */
    boolean resolver(Set<Integer> ini, Set<Integer> jefes, Map<Integer, Integer> quietas) {
        Set<Integer> s = cadena(ini); List<Amarre> l = new ArrayList<>(); for (Amarre a : amarres) if (vale(a) && a.tipo != FIJ) { boolean t = false; for (Ref q : a.r) if (s.contains(q.e)) t = true; if (t) l.add(a); }
        if (l.isEmpty()) return true;
        Map<Integer, Integer> base = new HashMap<>(); int n = 0; List<Double> w = new ArrayList<>();
        Set<Integer> quietos = new HashSet<>(); for (Amarre a : l) if (a.tipo == MED) { quietos.add(a.r[0].e); quietos.add(a.r[1].e); }   // lo que se centra es lo que se corre
        for (int id : s) { if (fija(id)) continue; Ent e = ents.get(id); base.put(id, n); double[] p = pesos(e, jefes != null && jefes.contains(id) ? 1e-8 : quietos.contains(id) ? 1e-7 : 1); if (quietas != null && quietas.containsKey(id)) { int k = quietas.get(id) * 2; p[k] *= 1e-4; p[k + 1] *= 1e-4; } for (double q : p) w.add(q); n += e.v.length; }
        peso = new double[n]; for (int i = 0; i < n; i++) peso[i] = w.get(i);
        if (l.size() > 900) { error = "Son demasiados amarres juntos"; return false; }
        sistema(l, base, n); double nr = norma(resto);
        for (int it = 0; it < 80; it++) {
            double mx = 0; for (double q : resto) mx = Math.max(mx, Math.abs(q)); if (mx < 1e-8) break;
            int m = resto.length; double[][] A = new double[m][m]; double tr = 0;
            for (int i = 0; i < m; i++) for (int j = i; j < m; j++) { double t = 0; double[] a = jaco[i], b = jaco[j]; for (int k = 0; k < n; k++) if (a[k] != 0 && b[k] != 0) t += a[k] * peso[k] * b[k]; A[i][j] = A[j][i] = t; if (i == j) tr = Math.max(tr, t); }
            if (tr == 0) break;
            // fila por fila en su propia escala, para que un jefe (peso chiquito) no se pierda en el redondeo
            double[] es = new double[m]; for (int i = 0; i < m; i++) es[i] = A[i][i] > 0 ? 1 / Math.sqrt(A[i][i]) : 0; for (int i = 0; i < m; i++) for (int j = 0; j < m; j++) A[i][j] *= es[i] * es[j];
            double[] y = new double[m]; for (int i = 0; i < m; i++) { y[i] = -resto[i] * es[i]; A[i][i] += 1e-10; }
            if (!cholesky(A, y)) break;
            double[] dx = new double[n]; for (int i = 0; i < m; i++) { double t = y[i] * es[i]; if (t != 0) for (int k = 0; k < n; k++) dx[k] += peso[k] * jaco[i][k] * t; }
            Map<Integer, double[]> antes = new HashMap<>(); for (int id : base.keySet()) antes.put(id, ents.get(id).v.clone());
            double paso = 1; boolean mejor = false;
            for (int b = 0; b < 12; b++, paso *= 0.5) {
                for (Map.Entry<Integer, Integer> e : base.entrySet()) { double[] v = ents.get(e.getKey()).v, a = antes.get(e.getKey()); for (int k = 0; k < v.length; k++) v[k] = a[k] + paso * dx[e.getValue() + k]; }
                double t = 0; for (Amarre a : l) for (double q : falta(a)) t += q * q; t = Math.sqrt(t); if (t < nr * (1 - 1e-4 * paso) || t < 1e-9) { mejor = true; nr = t; break; }
            }
            if (!mejor) { for (Map.Entry<Integer, double[]> e : antes.entrySet()) System.arraycopy(e.getValue(), 0, ents.get(e.getKey()).v, 0, e.getValue().length); break; }
            sistema(l, base, n);
        }
        double mx = 0; for (double q : resto) mx = Math.max(mx, Math.abs(q));
        if (!(mx < 1e-5)) return false;
        for (int id : base.keySet()) { Ent e = ents.get(id); for (double q : e.v) if (Double.isNaN(q) || Math.abs(q) > 1e7) return false; if (e.tipo == LIN && largo(e.v) < 1e-3) return false; if ((e.tipo == CIR || e.tipo == ARC) && e.v[2] < 1e-3) return false; }
        return true;
    }

    private static boolean cholesky(double[][] A, double[] y) {
        int m = y.length;
        for (int i = 0; i < m; i++) for (int j = 0; j <= i; j++) { double t = A[i][j]; for (int k = 0; k < j; k++) t -= A[i][k] * A[j][k]; if (i == j) { if (t < 1e-13) t = 1e30; A[i][i] = Math.sqrt(t); } else A[i][j] = t / A[j][j]; }
        for (int i = 0; i < m; i++) { double t = y[i]; for (int k = 0; k < i; k++) t -= A[i][k] * y[k]; y[i] = t / A[i][i]; }
        for (int i = m - 1; i >= 0; i--) { double t = y[i]; for (int k = i + 1; k < m; k++) t -= A[k][i] * y[k]; y[i] = t / A[i][i]; }
        return true;
    }

    /** ¿Ese amarre ya lo mandan los otros? (el dibujo tiene que estar cumpliéndolo). */
    boolean sobra(Amarre n) {
        if (n.tipo == FIJ) return fija(n.r[0].e);
        Set<Integer> ini = new HashSet<>(); for (Ref q : n.r) ini.add(q.e); boolean tenia = amarres.remove(n); Set<Integer> s = cadena(ini);
        List<Amarre> l = new ArrayList<>(); for (Amarre a : amarres) if (vale(a) && a.tipo != FIJ) for (Ref q : a.r) if (s.contains(q.e)) { l.add(a); break; }
        Map<Integer, Integer> base = new HashMap<>(); int t = 0; List<Double> w = new ArrayList<>(); for (int id : s) if (!fija(id)) { base.put(id, t); for (double q : pesos(ents.get(id), 1)) w.add(q); t += ents.get(id).v.length; }
        peso = new double[t]; for (int i = 0; i < t; i++) peso[i] = Math.max(w.get(i), 1e-9); int m0 = 0; for (Amarre a : l) m0 += falta(a).length; l.add(n); sistema(l, base, t); if (tenia) amarres.add(n);
        List<double[]> or = new ArrayList<>(); int nuevos = 0;
        for (int i = 0; i < jaco.length; i++) {
            double[] f = jaco[i].clone(); for (int k = 0; k < t; k++) f[k] *= Math.sqrt(peso[k]); double n0 = norma(f); if (n0 < 1e-9) continue;
            for (int v = 0; v < 2; v++) for (double[] o : or) { double p = 0; for (int k = 0; k < t; k++) p += f[k] * o[k]; if (p != 0) for (int k = 0; k < t; k++) f[k] -= p * o[k]; }
            double n1 = norma(f); if (n1 > 1e-5 * n0) { for (int k = 0; k < t; k++) f[k] /= n1; or.add(f); if (i >= m0) nuevos++; }
        }
        return nuevos == 0;
    }

    // ---------------- poner un amarre ----------------

    /** ¿Se puede poner ese amarre en lo que tocó? "" = sí; si no, qué tocar. */
    String sirve(int tipo, Ref... r) {
        for (int i = 0; i < r.length; i++) for (int j = 0; j < i; j++) if (r[i].es(r[j])) return "Tocó la misma dos veces. Toque la otra";
        if (r.length > 1 && r[0].e == r[1].e && tipo != MED) return "Las dos son del mismo bloque, y el bloque no se deforma";
        boolean a = esLinea(r[0]), b = r.length > 1 && esLinea(r[1]);
        switch (tipo) {
            case GAP: for (Ref q : r) if (!esLinea(q) && !esCurva(q)) return "Toque una línea del borde"; return "";
            case PAR: case PER: case COL: case ANG: return a && (r.length < 2 || b) ? "" : "Ese amarre es entre líneas. Toque una línea";
            case HOR: case VER: case PED: return a ? "" : "Toque una línea derecha";
            case LAR: return !a ? "Toque una línea (para un círculo use Diámetro)" : ents.get(r[0].e).intocable() ? "Ese borde es de su librería y no se cambia. Para cambiarlo use Modificar" : ents.get(r[0].e).vidrio() && r[0].s % 2 == 0 ? "El espesor se cambia tocando el vidrio" : "";
            case TAN: return r.length < 2 || !a || !b ? "" : "Una de las dos tiene que ser círculo o arco";
            case CON: return esCurva(r[0]) && (r.length < 2 || esCurva(r[1])) ? "" : "Toque círculos o arcos";
            case IGU: if (r.length > 1 && a != b) return "Las dos líneas, o los dos círculos"; if (r.length > 1 && ents.get(r[0].e).tipo == BLO && ents.get(r[1].e).tipo == BLO) return "Los bloques no cambian de tamaño"; return "";
            case SIM: if (r.length > 1 && a != b) return "Las dos líneas, o los dos círculos"; return r.length > 2 && !esLinea(r[2]) ? "El eje tiene que ser una línea" : "";
            case SUA: return r.length < 2 || esCurva(r[0]) || esCurva(r[1]) ? "" : "Una de las dos tiene que ser arco";
            case RAD: case DIA: return !esCurva(r[0]) ? "Toque un círculo o un arco" : ents.get(r[0].e).tipo == BLO ? "Ese arco es de su librería y no se cambia" : "";
            default: return "";
        }
    }

    /** Pone el amarre: el primero manda, el segundo se acomoda. Si choca con otro, no cambia nada y deja el motivo en «error». */
    boolean aplicar(Amarre a) {
        error = ""; Plan2 antes = copia();
        if (a.tipo == FIJ) { if (fija(a.r[0].e)) { error = "Ya estaba fija"; return false; } amarres.add(a); return true; }
        if (a.tipo == LAR && ents.get(a.r[0].e).tipo == BLO) { Ent e = ents.get(a.r[0].e); int eje = a.r[0].s % 2; for (Amarre q : amarres) if (q.tipo == LAR && q.r[0].e == e.id && q.r[0].s % 2 == eje) { error = "Esa medida ya la manda otra cota"; return false; } if (!medida(e, eje, a.val)) return false; amarres.add(a); return true; }
        for (int intento = 0; intento < 2; intento++) {
            if (intento == 0) { try { acomodar(a); } catch (RuntimeException e) { poner(antes); continue; } }
            amarres.add(a); Set<Integer> ini = new LinkedHashSet<>(), jefe = new HashSet<>(); for (Ref q : a.r) ini.add(q.e); jefe.add(a.r[0].e); if (a.r.length == 1 && (a.tipo != LAR || intento == 1)) jefe.clear(); if (a.tipo == SIM) jefe.add(a.r[2].e); if (a.tipo == MED) jefe.add(a.r[1].e); if (a.tipo == PED) { jefe.clear(); jefe.add(a.r[1].e); if (a.r[0].e != a.r[2].e) jefe.add(a.r[0].e); }
            if (resolver(ini, jefe, a.tipo == LAR ? quieta(a.r[0].e) : null)) {
                if (sobra(a)) { int t = a.tipo; poner(antes); error = t >= LAR ? "Esa medida ya la mandan otros amarres" : "Ya está así por otros amarres; no hace falta"; return false; }
                return true;
            }
            poner(antes);
        }
        Amarre cu = culpable(a); error = cu == null ? "No cabe: choca con otro amarre. No cambié nada" : "No se deja: la agarra " + detalle(cu) + ". No cambié nada"; return false;
    }

    /** Al cambiar el largo se queda quieta la punta que tiene más amarres (o la primera). */
    private Map<Integer, Integer> quieta(int id) {
        int[] n = new int[2]; for (Amarre a : amarres) if (a.tipo == UNI && !a.apagado) for (int i = 0; i < 2; i++) if (a.r[i].e == id && a.k[i] < 2) n[a.k[i]]++;
        Map<Integer, Integer> m = new HashMap<>(); m.put(id, punta >= 0 ? 1 - punta : n[1] > n[0] ? 1 : 0); return m;
    }
    /** Punta que él escogió para que se mueva (-1 = la app decide). */
    int punta = -1;

    /** Mueve el segundo entero (sin deformarlo) hasta donde pide el amarre; después el que resuelve cuadra lo demás. */
    private void acomodar(Amarre a) {
        Ref p = a.r[0], q = a.r.length > 1 ? a.r[1] : null; boolean suelta = q == null || !fija(q.e);
        switch (a.tipo) {
            case HOR: case VER: { double[] l = linea(p); double t = Math.atan2(l[3] - l[1], l[2] - l[0]), z = a.tipo == HOR ? (Math.cos(t) >= 0 ? 0 : Math.PI) : (Math.sin(t) >= 0 ? Math.PI / 2 : -Math.PI / 2); double[] g = giroDe(p); if (!fija(p.e)) girar(ents.get(p.e), wrap(z - t), g[0], g[1]); if (ents.get(p.e).tipo == LIN) { double[] v = ents.get(p.e).v; if (a.tipo == HOR) v[3] = v[1]; else v[2] = v[0]; } break; }
            case PAR: case PER: { double t = ang(linea(q), 1) - ang(linea(p), 1) - (a.tipo == PER ? Math.PI / 2 : 0); t = wrap(t); if (t > Math.PI / 2) t -= Math.PI; if (t < -Math.PI / 2) t += Math.PI; double[] g = giroDe(q); if (suelta) girar(ents.get(q.e), -t, g[0], g[1]); break; }
            case COL: { double t = wrap(ang(linea(q), 1) - ang(linea(p), 1)); if (t > Math.PI / 2) t -= Math.PI; if (t < -Math.PI / 2) t += Math.PI; double[] g = giroDe(q); if (!suelta) break; girar(ents.get(q.e), -t, g[0], g[1]); double[] l = linea(p), m = linea(q); double s = lado(l, m[0], m[1]), n = largo(l); mover(ents.get(q.e), s * (l[3] - l[1]) / n, -s * (l[2] - l[0]) / n); break; }
            case CON: { double[] c = curva(p), e = curva(q); if (suelta) mover(ents.get(q.e), c[0] - e[0], c[1] - e[1]); break; }
            case UNI: { double[] c = punto(p, a.k[0]), e = punto(q, a.k[1]); if (suelta) mover(ents.get(q.e), c[0] - e[0], c[1] - e[1]); break; }
            case IGU: { Ent e = ents.get(q.e); if (e.tipo == LIN) { double k = largo(linea(p)) / largo(e.v); e.v[2] = e.v[0] + (e.v[2] - e.v[0]) * k; e.v[3] = e.v[1] + (e.v[3] - e.v[1]) * k; } else if (e.tipo != BLO) e.v[2] = curva(p)[2]; break; }
            case TAN: orientar(a); { if (!suelta) break; boolean lp = esLinea(p);
                if (lp || esLinea(q)) { double[] l = linea(lp ? p : q), c = curva(lp ? q : p); double s = lado(l, c[0], c[1]) - a.s1 * c[2], n = largo(l), nx = -(l[3] - l[1]) / n, ny = (l[2] - l[0]) / n, w = lp ? -s : s; mover(ents.get(q.e), nx * w, ny * w); }
                else { double[] c = curva(p), e = curva(q); double d = Math.hypot(e[0] - c[0], e[1] - c[1]), z = a.s1 > 0 ? c[2] + e[2] : Math.abs(c[2] - e[2]); if (d > 1e-9) mover(ents.get(q.e), (e[0] - c[0]) * (z / d - 1), (e[1] - c[1]) * (z / d - 1)); } break; }
            case SIM: orientar(a); { Ent e = ents.get(q.e); double[] ej = linea(a.r[2]); if (e.tipo == LIN) { double[] u = refl(ej, punto(p, 0)), w = refl(ej, punto(p, 1)); int i = a.s1 > 0 ? 0 : 2; e.v[i] = u[0]; e.v[i + 1] = u[1]; e.v[2 - i] = w[0]; e.v[3 - i] = w[1]; } else if (e.tipo != BLO) { double[] u = refl(ej, punto(p, 2)); e.v[0] = u[0]; e.v[1] = u[1]; e.v[2] = curva(p)[2]; } break; }
            case SUA: { double[] c = punto(p, a.k[0]), e = punto(q, a.k[1]); if (!suelta) break; mover(ents.get(q.e), c[0] - e[0], c[1] - e[1]); double t = wrap(tangente(q, a.k[1]) - tangente(p, a.k[0])); if (t > Math.PI / 2) t -= Math.PI; if (t < -Math.PI / 2) t += Math.PI; girar(ents.get(q.e), -t, c[0], c[1]); break; }
            case LAR: { Ent e = ents.get(p.e); int k = quieta(p.e).get(p.e) * 2, o = 2 - k; double f = a.val / largo(e.v); e.v[o] = e.v[k] + (e.v[o] - e.v[k]) * f; e.v[o + 1] = e.v[k + 1] + (e.v[o + 1] - e.v[k + 1]) * f; break; }
            case ANG: { double t = wrap(ang(linea(q), a.s2) - ang(linea(p), a.s1) - a.s3 * a.val); double[] c = cruce(linea(p), linea(q)), m = linea(q); double x = a.s2 > 0 ? m[0] : m[2], y = a.s2 > 0 ? m[1] : m[3]; if (c != null && Math.hypot(c[0] - x, c[1] - y) < 3 * largo(m)) { x = c[0]; y = c[1]; } if (suelta) girar(ents.get(q.e), -t, x, y); break; }
            case DIS: { if (!suelta) break; double f = falta(a)[0]; if (esLinea(p) || esLinea(q)) { boolean lp = esLinea(p); double[] l = linea(lp ? p : q); double n = largo(l), nx = -(l[3] - l[1]) / n, ny = (l[2] - l[0]) / n, w = lp ? -f : f; mover(ents.get(q.e), nx * w, ny * w); } else { double[] c = punto(p, 2), e = punto(q, 2); double d = Math.hypot(e[0] - c[0], e[1] - c[1]); if (d > 1e-9) mover(ents.get(q.e), -(e[0] - c[0]) * f / d, -(e[1] - c[1]) * f / d); } break; }
            case PED: { Ref z = a.r[2]; if (z.e == a.r[1].e || z.e == p.e || fija(z.e)) break; double[] l = linea(p); double n = largo(l), f = falta(a)[0]; mover(ents.get(z.e), -f * (l[2] - l[0]) / n, -f * (l[3] - l[1]) / n); break; }
            case GAP: { if (!suelta) break; boolean lp = esLinea(p), lq = esLinea(q);
                if (lp && lq) { double t = wrap(ang(linea(q), 1) - ang(linea(p), 1)); if (t > Math.PI / 2) t -= Math.PI; if (t < -Math.PI / 2) t += Math.PI; double[] g = giroDe(q); if (Math.abs(t) > 1e-10) girar(ents.get(q.e), -t, g[0], g[1]); }
                double f = falta(a)[0]; if (lp || lq) { double[] l = linea(lp ? p : q); double n = largo(l), nx = -(l[3] - l[1]) / n, ny = (l[2] - l[0]) / n, w = lp ? -f : f; mover(ents.get(q.e), nx * w, ny * w); }
                else { double[] c = curva(p), e = curva(q); double d = Math.hypot(e[0] - c[0], e[1] - c[1]); if (d > 1e-9) mover(ents.get(q.e), -(e[0] - c[0]) * f / d, -(e[1] - c[1]) * f / d); } break; }
            case MED: { Ref z = a.r[2]; if (fija(z.e)) break; if (esLinea(z)) { double t = wrap(ang(linea(z), 1) - ang(linea(p), 1)); if (t > Math.PI / 2) t -= Math.PI; if (t < -Math.PI / 2) t += Math.PI; double[] m = punto(z, 2); if (Math.abs(t) > 1e-10) girar(ents.get(z.e), -t, m[0], m[1]); }
                double[] l = linea(p); double n = largo(l), f = falta(a)[0]; mover(ents.get(z.e), (l[3] - l[1]) / n * f, -(l[2] - l[0]) / n * f); break; }
            case RAD: ents.get(p.e).v[2] = a.val; break;
            case DIA: ents.get(p.e).v[2] = a.val / 2; break;
            default: break;
        }
    }
    /** Alrededor de qué punto gira: la punta que ya está unida a algo; si no, la primera (o el centro del bloque). */
    private double[] giroDe(Ref r) {
        Ent e = ents.get(r.e); if (e.tipo == BLO) return new double[]{e.v[0], e.v[1]};
        int[] n = new int[2]; for (Amarre a : amarres) if (a.tipo == UNI && !a.apagado) for (int i = 0; i < 2; i++) if (a.r[i].e == r.e && a.k[i] < 2) n[a.k[i]]++;
        return punto(r, n[1] > n[0] ? 1 : 0);
    }

    static void mover(Ent e, double dx, double dy) { e.v[0] += dx; e.v[1] += dy; if (e.tipo == LIN) { e.v[2] += dx; e.v[3] += dy; } }
    static void girar(Ent e, double t, double x, double y) {
        double c = Math.cos(t), s = Math.sin(t), a = e.v[0] - x, b = e.v[1] - y; e.v[0] = x + a * c - b * s; e.v[1] = y + a * s + b * c;
        if (e.tipo == LIN) { a = e.v[2] - x; b = e.v[3] - y; e.v[2] = x + a * c - b * s; e.v[3] = y + a * s + b * c; } else if (e.tipo == BLO) e.v[2] += t; else if (e.tipo == ARC) { e.v[3] += t; e.v[4] += t; }
    }

    /** Cambia la medida de una cota que ya está. */
    boolean cambiar(Amarre a, double v) { return cambiar(a, v, -1); }
    /** mueve = la pieza que se corre (la que él tocó), o -1: manda la primera del amarre. */
    boolean cambiar(Amarre a, double v, int mueve) {
        if (mueve >= 0 && a.r.length == 2 && a.r[0].e == mueve && a.r[1].e != mueve && !fija(mueve) && !a.apagado && (v > 0 || (a.tipo == GAP && v == 0)) && !(a.tipo == ANG && v >= Math.PI)) {
            Plan2 antes = copia(); double viejo = a.val; Set<Integer> ini = new LinkedHashSet<>(), jefe = new HashSet<>(); ini.add(a.r[0].e); ini.add(a.r[1].e); jefe.add(a.r[1].e); error = ""; a.val = v; if (resolver(ini, jefe, null)) return true; volver(antes); a.val = viejo;
        }
        error = ""; if (a.tipo == LAR && ents.get(a.r[0].e).tipo == BLO) return v > 0 && medida(ents.get(a.r[0].e), a.r[0].s % 2, v); if (!(v > 0 || (a.tipo == GAP && v == 0)) || (a.tipo == ANG && v >= Math.PI)) { error = "Esa medida no sirve"; return false; } double viejo = a.val; Plan2 antes = copia();
        Set<Integer> ini = new LinkedHashSet<>(), jefe = new HashSet<>(); for (Ref q : a.r) ini.add(q.e); if (a.r.length > 1) jefe.add(a.r[0].e);
        for (int i = 0; i < 2; i++) {
            a.val = v; if (!a.apagado) { if (i == 0) { try { acomodar(a); } catch (RuntimeException ignored) { } } if (!(a.tipo == LAR && i == 0 && resolver(ini, ini, null)) && !resolver(ini, jefe, a.tipo == LAR ? quieta(a.r[0].e) : null)) { volver(antes); a.val = viejo; continue; } } return true;
        }
        // de a poquitos, para los cambios grandes
        boolean bien = true; for (int i = 1; i <= 10 && bien; i++) { a.val = viejo + (v - viejo) * i / 10; bien = resolver(ini, jefe, a.tipo == LAR ? quieta(a.r[0].e) : null); } if (bien) return true;
        volver(antes); a.val = viejo; error = "Con esa medida no cierra: choca con otro amarre. No cambié nada"; return false;
    }
    private void volver(Plan2 o) { for (Ent e : o.ents.values()) if (ents.containsKey(e.id)) System.arraycopy(e.v, 0, ents.get(e.id).v, 0, e.v.length); }

    /** Mueve un grupo entero; lo que está amarrado lo acompaña. */
    boolean moverGrupo(Set<Integer> g, double dx, double dy) {
        error = ""; for (int id : g) if (fija(id)) { error = "Está fija. Quítele el amarre «Fija» para moverla"; return false; }
        Plan2 antes = copia(); for (int id : g) mover(ents.get(id), dx, dy); if (resolver(g, g, null)) return true; volver(antes); error = "Está amarrada a algo que no la deja"; return false;
    }
    /** Lleva una punta (o el centro, k = 2) a otro sitio, estirando. */
    boolean llevar(Ent e, int k, double x, double y) {
        error = ""; if (fija(e.id)) { error = "Está fija"; return false; } Plan2 antes = copia();
        if (e.tipo == LIN && k < 2) { e.v[2 * k] = x; e.v[2 * k + 1] = y; } else if (e.tipo == LIN) mover(e, x - (e.v[0] + e.v[2]) / 2, y - (e.v[1] + e.v[3]) / 2); else { e.v[0] = x; e.v[1] = y; }
        Set<Integer> s = new HashSet<>(); s.add(e.id); if (resolver(s, null, e.tipo == LIN && k < 2 ? java.util.Collections.singletonMap(e.id, k) : null)) return true; volver(antes); error = "Sus amarres no la dejan mover hasta ahí"; return false;
    }

    /** La figura: lo que está unido punta con punta con esa entidad. */
    Set<Integer> figura(int id) {
        Set<Integer> s = new LinkedHashSet<>(); s.add(id); boolean mas = true;
        while (mas) { mas = false; for (Amarre a : amarres) if (!a.apagado && (a.tipo == UNI || a.tipo == SUA) && ents.containsKey(a.r[0].e) && ents.containsKey(a.r[1].e) && ents.get(a.r[0].e).tipo != BLO && ents.get(a.r[1].e).tipo != BLO && (s.contains(a.r[0].e) ^ s.contains(a.r[1].e))) { s.add(a.r[0].e); s.add(a.r[1].e); mas = true; } }
        return s;
    }

    boolean rotarGrupo(Set<Integer> g, double t, double x, double y) {
        error = ""; for (int id : g) if (fija(id)) { error = "Está fija"; return false; } Plan2 antes = copia();
        boolean recto = Math.abs(Math.sin(2 * t)) < 1e-9; for (int i = amarres.size() - 1; i >= 0; i--) { Amarre a = amarres.get(i); if ((a.tipo != HOR && a.tipo != VER) || !g.contains(a.r[0].e)) continue; if (!recto) amarres.remove(i); else if (Math.abs(Math.sin(t)) > 0.5) a.tipo = a.tipo == HOR ? VER : HOR; }
        for (int id : g) girar(ents.get(id), t, x, y); if (resolver(g, g, null)) return true; poner(antes); error = "Está amarrada a algo que no la deja girar"; return false;
    }

    /** Copia un grupo con los amarres que tiene por dentro. espejo = línea del espejo, o null. */
    Set<Integer> copiar(Set<Integer> g, double dx, double dy, double[] espejo) {
        Map<Integer, Integer> nue = new HashMap<>(); Set<Integer> out = new LinkedHashSet<>(); boolean hv = espejo == null || Math.abs(espejo[0] - espejo[2]) < 1e-6 || Math.abs(espejo[1] - espejo[3]) < 1e-6;
        for (int id : g) { Ent c = ents.get(id).copia(); c.id = sig++; if (espejo != null) reflejar(c, espejo); else mover(c, dx, dy); ents.put(c.id, c); nue.put(id, c.id); out.add(c.id); }
        for (Amarre a : new ArrayList<>(amarres)) { boolean t = a.tipo != FIJ; for (Ref q : a.r) if (!g.contains(q.e)) t = false; if (!t || (!hv && (a.tipo == HOR || a.tipo == VER))) continue; Amarre b = a.copia(); b.id = sig++; for (int i = 0; i < b.r.length; i++) { int s = b.r[i].s; b.r[i] = new Ref(nue.get(b.r[i].e), s); if (espejo != null && ents.get(b.r[i].e).tipo == ARC && b.k[i] >= 0 && b.k[i] < 2) b.k[i] = 1 - b.k[i]; } orientar(b); if (espejo != null) b.off = -b.off; amarres.add(b); }
        return out;
    }
    static void reflejar(Ent e, double[] l) {
        double t = Math.atan2(l[3] - l[1], l[2] - l[0]); double[] p = refl(l, new double[]{e.v[0], e.v[1]}); e.v[0] = p[0]; e.v[1] = p[1];
        if (e.tipo == LIN) { p = refl(l, new double[]{e.v[2], e.v[3]}); e.v[2] = p[0]; e.v[3] = p[1]; } else if (e.tipo == ARC) { double a = e.v[3], b = e.v[4]; e.v[3] = 2 * t - b; e.v[4] = 2 * t - a; } else if (e.tipo == BLO) { e.sy = -e.sy; e.v[2] = 2 * t - e.v[2]; }
    }

    void borrar(int id) { ents.remove(id); for (int i = amarres.size() - 1; i >= 0; i--) if (amarres.get(i).toca(id)) amarres.remove(i); }
    List<Amarre> de(int id) { List<Amarre> l = new ArrayList<>(); for (Amarre a : amarres) if (a.toca(id)) l.add(a); return l; }

    // ---------------- v10: lo que se mide (rectángulos y vidrios) ----------------

    static Bloque forma(double[] p) {
        Bloque b = new Bloque(); b.tipo = p[0] == 1 ? Bloque.VIDRIO : Bloque.OTRO; b.nombre = p[0] == 0 ? "Rectángulo" : "Vidrio " + (p[4] > 0 ? num2(p[3]) + "+" + num2(p[4]) : num2(p[3])) + " mm";
        if (p[0] == 0) b.anillos.add(marco(0, p[1], p[2])); else { b.anillos.add(marco(0, p[3], p[2])); if (p[4] > 0) b.anillos.add(marco(p[3] + p[5], p[4], p[2])); } return b;
    }
    private static Anillo marco(double x, double w, double h) { Anillo a = new Anillo(); a.cerrado = true; a.tramos.add(Curva.recta(x, 0, x + w, 0)); a.tramos.add(Curva.recta(x + w, 0, x + w, h)); a.tramos.add(Curva.recta(x + w, h, x, h)); a.tramos.add(Curva.recta(x, h, x, 0)); return a; }
    static double[] deVidrio(double t1, double t2, double sep, double largo) { return new double[]{1, t1 + (t2 > 0 ? sep + t2 : 0), largo, t1, t2, sep}; }
    /** Con la esquina de abajo a la izquierda en el 0,0. */
    Ent medible(double[] par) { Ent e = nueva(BLO, 0, 0, 0); e.par = par; e.b = forma(par); if (par[0] == 1) { e.color = 2; e.solido = true; } e.cx = e.v[0] = par[1] / 2; e.cy = e.v[1] = par[2] / 2; return e; }
    Ent rect(double x, double y, double w, double h) { Ent e = medible(new double[]{0, Math.abs(w), Math.abs(h), 0, 0, 0}); mover(e, Math.min(x, x + w), Math.min(y, y + h)); return e; }

    /** eje 0 = ancho (o espesor), 1 = alto (o largo). */
    boolean medida(Ent e, int eje, double v) { double[] p = e.par.clone(); if (e.vidrio() && eje == 0) { p[3] = v; p[4] = 0; } else p[1 + eje] = v; return remedir(e, p); }

    /** Cambia las medidas dejando quieto el lado que está amarrado; si no hay ninguno, el de la izquierda y el de abajo. */
    boolean remedir(Ent e, double[] p) {
        error = ""; if (p[0] == 1) p[1] = p[3] + (p[4] > 0 ? p[5] + p[4] : 0); if (!(p[1] > 0.009) || !(p[2] > 0.009)) { error = "Esa medida no sirve"; return false; }
        Plan2 antes = copia(); boolean dos = e.par[0] == 1 && e.par[4] > 0, van2 = p[0] == 1 && p[4] > 0; int der = dos ? 5 : 1; int[] n = new int[5];
        for (Amarre a : amarres) if (!a.apagado && a.tipo != LAR) for (Ref q : a.r) if (q.e == e.id && (a.tipo != MED || q == a.r[2])) { if (q.s < 0) n[4]++; else if (q.s == 3) n[0]++; else if (q.s == der) n[1]++; else if (q.s % 4 == 0) n[2]++; else if (q.s % 4 == 2) n[3]++; }
        double fx = n[0] > 0 ? 0 : n[1] > 0 ? 1 : n[4] > 0 ? 0.5 : 0, fy = n[2] > 0 ? 0 : n[3] > 0 ? 1 : n[4] > 0 && n[0] + n[1] == 0 ? 0.5 : 0;
        double[] m = e.matriz(); double ax = M.x(m, fx * e.par[1], fy * e.par[2]), ay = M.y(m, fx * e.par[1], fy * e.par[2]);
        e.par = p; e.b = forma(p); e.bordes = null; e.cx = p[1] / 2; e.cy = p[2] / 2; m = e.matriz(); mover(e, ax - M.x(m, fx * p[1], fy * p[2]), ay - M.y(m, fx * p[1], fy * p[2]));
        for (int i = amarres.size() - 1; i >= 0; i--) { Amarre a = amarres.get(i); boolean fuera = false; for (int k = 0; k < a.r.length; k++) { Ref q = a.r[k]; if (q.e != e.id || q.s < 0 || dos == van2) continue; int s = q.s; if (van2) s = s == 1 ? 5 : s; else if (s == 5) s = 1; else if (s == 1 || s == 7) { fuera = true; break; } else s %= 4; a.r[k] = new Ref(e.id, s); } if (fuera) { amarres.remove(i); continue; } if (a.tipo == LAR && a.r[0].e == e.id) a.val = p[1 + a.r[0].s % 2]; }
        Set<Integer> yo = new HashSet<>(); yo.add(e.id); if (resolver(yo, yo, null)) return true; poner(antes); error = "Los dos lados están amarrados y no se dejan correr. Quite uno de sus amarres y vuelva a cambiarla"; return false;
    }

    private double[] medio(Set<Integer> g) { double[] c = {1e30, 1e30, -1e30, -1e30}; for (int id : g) { double[] q = caja(ents.get(id)); Anillo.meter(c, q[0], q[1]); Anillo.meter(c, q[2], q[3]); } return new double[]{(c[0] + c[2]) / 2, (c[1] + c[3]) / 2}; }

    // ---------------- v10: Centrar ----------------

    /** Con lo que tocó (lo que se centra y las dos piezas) arma el amarre: busca las dos caras que se miran. null = no se puede, y «error» dice por qué. */
    Amarre centrar(Ref que, Ref a, Ref b) {
        error = ""; if (que.e == a.e || que.e == b.e) { error = "Primero toque lo que va a centrar, y después las dos piezas"; return null; } Ent w = ents.get(que.e); Ref z = w.tipo == BLO ? new Ref(que.e, -1) : que; Ref[] m = null;
        if ((a.e == b.e || (ents.get(a.e).tipo == LIN && ents.get(b.e).tipo == LIN && figura(a.e).contains(b.e))) && esLinea(a) && esLinea(b) && !a.es(b)) m = new Ref[]{a, b};
        else if (a.e == b.e) { error = "Tocó la misma pieza dos veces. Toque la otra"; return null; }
        else m = caras(w.tipo == LIN ? linea(z) : null, lineas(a), lineas(b));
        if (m == null) { error = "Esas dos piezas no tienen caras paralelas que se miren"; return null; }
        double[] l = linea(m[0]), k = linea(m[1]); if (Math.abs(Math.sin(ang(l, 1) - ang(k, 1))) > 0.01 || Math.abs(lado(l, k[0], k[1])) < 1e-6) { error = "Esas dos líneas no son paralelas"; return null; }
        return amarre(MED, m[0], m[1], z);
    }
    private List<Ref> lineas(Ref r) { List<Ref> l = new ArrayList<>(); Ent e = ents.get(r.e); if (e.tipo == BLO) { for (int i = 0; i < e.bordes().size(); i++) if (!e.bordes().get(i).arco()) l.add(new Ref(e.id, i)); } else for (int id : figura(r.e)) if (ents.get(id).tipo == LIN) l.add(ref(ents.get(id))); return l; }
    private Ref[] caras(double[] eje, List<Ref> A, List<Ref> B) {
        Ref[] mejor = null; double nota = -1e30;
        for (Ref a : A) { double[] l = linea(a); double n = largo(l); if (n < 0.05) continue; double nx = -(l[3] - l[1]) / n, ny = (l[2] - l[0]) / n;
            double amax = -1e30, amin = 1e30, bmax = -1e30, bmin = 1e30; for (Ref q : A) { double[] k = linea(q); for (int i = 0; i < 4; i += 2) { double t = k[i] * nx + k[i + 1] * ny; amax = Math.max(amax, t); amin = Math.min(amin, t); } } for (Ref q : B) { double[] k = linea(q); for (int i = 0; i < 4; i += 2) { double t = k[i] * nx + k[i + 1] * ny; bmax = Math.max(bmax, t); bmin = Math.min(bmin, t); } }
            double ta = l[0] * nx + l[1] * ny; boolean arriba = bmin > amax - 1e-6, abajo = bmax < amin + 1e-6; if (!arriba && !abajo) continue; double hueco = arriba ? bmin - amax : amin - bmax; if (Math.abs(ta - (arriba ? amax : amin)) > 0.6) continue;
            for (Ref b : B) { double[] k = linea(b); double nk = largo(k); if (nk < 0.05 || Math.abs(Math.sin(ang(k, 1) - ang(l, 1))) > 0.01) continue; double tb = k[0] * nx + k[1] * ny; if (Math.abs(tb - (arriba ? bmin : bmax)) > 0.6) continue;
                double al = eje == null ? 0 : Math.abs(Math.cos(ang(eje, 1) - ang(l, 1))), v = (al > 0.7 ? 1e9 : 0) + hueco * 1000 + Math.min(n, nk); if (v > nota) { nota = v; mejor = new Ref[]{a, b}; } } }
        return mejor;
    }

    // ---------------- v10: nombres, para el cuadro de operaciones ----------------

    private static String clase(Ent e) { return e.tipo == LIN ? "Línea" : e.tipo == CIR ? "Círculo" : e.tipo == ARC ? "Arco" : e.tipo == TXT ? "Texto" : e.rect() ? "Rectángulo" : e.vidrio() ? "Vidrio" : e.b.ref(); }
    String nombre(int id) {
        Ent e = ents.get(id); if (e == null) return "?"; String c = clase(e); if (e.num == 0) { int m = 0; for (Ent o : ents.values()) if (o != e && clase(o).equals(c)) m = Math.max(m, o.num); e.num = m + 1; }
        if (!e.intocable()) return c + " " + e.num; int n = 0; for (Ent o : ents.values()) if (o.intocable() && clase(o).equals(c)) n++; return n > 1 ? c + " (" + e.num + ")" : c;
    }
    /** Cómo se lee ese amarre parado en la pieza «id». */
    String leer(Amarre a, int id) {
        String o = ""; for (Ref q : a.r) if (q.e != id && !o.contains(nombre(q.e))) o += (o.isEmpty() ? "" : " y ") + nombre(q.e);
        switch (a.tipo) {
            case PAR: return "Paralela a " + o; case PER: return "Perpendicular a " + o; case COL: return "Colineal con " + o; case TAN: return "Tangente a " + o; case CON: return "Concéntrica con " + o; case UNI: return "Unida a " + o; case IGU: return "Igual a " + o; case SIM: return "Simétrica con " + o; case SUA: return "Suave con " + o;
            case MED: return a.r[2].e == id ? "Centrada entre " + o : "Tiene centrada a " + nombre(a.r[2].e);
            case GAP: return "Separada de " + o; case ANG: return "Ángulo con " + o;
            case DIS: { Ref c = !esLinea(a.r[0]) ? a.r[0] : !esLinea(a.r[1]) ? a.r[1] : null, l = c == a.r[0] ? a.r[1] : a.r[0]; if (c != null && esLinea(l)) { double[] k = linea(l); if (Math.abs(k[2] - k[0]) < 1e-6) return "Centro en X" + (c.e == id ? "" : " de " + o); if (Math.abs(k[3] - k[1]) < 1e-6) return "Centro en Y" + (c.e == id ? "" : " de " + o); } return "Distancia a " + o; }
            default: return a.nombre();
        }
    }
    /** «la cota de distancia 76 con Vidrio 1» */
    String detalle(Amarre a) { String o = ""; for (Ref q : a.r) if (!o.contains(nombre(q.e))) o += (o.isEmpty() ? "" : " y ") + nombre(q.e); return a.nombre().toLowerCase() + (a.conValor() ? " " + a.valor() : "") + " de " + o; }

    /** Cuál de los que ya están no deja poner el nuevo: se prueba quitándolos de a uno. */
    private boolean probando;
    Amarre culpable(Amarre n) {
        if (probando) return null; List<Amarre> l = new ArrayList<>(); for (Ref q : n.r) for (Amarre a : de(q.e)) if (!l.contains(a) && a.tipo != UNI && a.tipo != SUA) l.add(a); if (l.size() > 14 || ents.size() > 400) return null; for (Ref q : n.r) if (fija(q.e)) for (Amarre a : de(q.e)) if (a.tipo == FIJ) return a;
        for (int i = l.size() - 1; i >= 0; i--) { Plan2 p = copia(); p.probando = true; int id = l.get(i).id; p.amarres.removeIf(a -> a.id == id); if (p.aplicar(n.copia())) return l.get(i); } return null;
    }

    // ---------------- v10: hacer un perfil con lo dibujado ----------------

    /** Las líneas sueltas pasan a ser un bloque; null si algún contorno no cierra. */
    Bloque perfil(String nombre, Bloque molde) {
        List<Curva> l = new ArrayList<>(); Bloque b = new Bloque(); for (Ent e : ents.values()) { if (e.oculta) continue; if (e.tipo == LIN) l.add(Curva.recta(e.v[0], e.v[1], e.v[2], e.v[3])); else if (e.tipo == ARC) l.add(arco(e)); else if (e.tipo == CIR) { l.add(Curva.arco(e.v[0], e.v[1], e.v[2], 0, Math.PI)); l.add(Curva.arco(e.v[0], e.v[1], e.v[2], Math.PI, Math.PI)); } else if (e.tipo == BLO) { double[] m = e.matriz(); for (Curva c : e.bordes()) l.addAll(c.mover(m)); } }
        for (Anillo a : Anillo.unir(l, 0.01)) { if (!a.cerrado) { error = "Hay un contorno abierto: una punta quedó suelta"; Curva c = a.tramos.get(0); abierto = new double[]{c.x1, c.y1}; return null; } b.anillos.add(a); }
        if (b.anillos.isEmpty()) { error = "No hay nada dibujado"; return null; } b.nombre = nombre; if (molde != null) { b.funcion = molde.funcion; b.tipo = molde.tipo; } return b;
    }
    double[] abierto;

    // ---------------- dibujar y modificar ----------------

    void unir(Ent a, int ka, Ent b, int kb) { Amarre u = amarre(UNI, ref(a), ref(b)); u.k[0] = ka; u.k[1] = kb; amarres.add(u); }

    Ent[] rectangulo(double x, double y, double w, double h) {
        Ent a = nueva(LIN, x, y, x + w, y), b = nueva(LIN, x + w, y, x + w, y + h), c = nueva(LIN, x + w, y + h, x, y + h), d = nueva(LIN, x, y + h, x, y);
        unir(a, 1, b, 0); unir(b, 1, c, 0); unir(c, 1, d, 0); unir(d, 1, a, 0); amarres.add(amarre(HOR, ref(a))); amarres.add(amarre(VER, ref(b))); amarres.add(amarre(HOR, ref(c))); amarres.add(amarre(VER, ref(d))); return new Ent[]{a, b, c, d};
    }

    /** Arco por tres puntos (null si están en línea). */
    Ent arco3(double[] a, double[] b, double[] c) {
        double d = 2 * (a[0] * (b[1] - c[1]) + b[0] * (c[1] - a[1]) + c[0] * (a[1] - b[1])); if (Math.abs(d) < 1e-9) return null; double p = a[0] * a[0] + a[1] * a[1], q = b[0] * b[0] + b[1] * b[1], r = c[0] * c[0] + c[1] * c[1];
        double x = (p * (b[1] - c[1]) + q * (c[1] - a[1]) + r * (a[1] - b[1])) / d, y = (p * (c[0] - b[0]) + q * (a[0] - c[0]) + r * (b[0] - a[0])) / d, a0 = Math.atan2(a[1] - y, a[0] - x), am = Math.atan2(b[1] - y, b[0] - x), a1 = Math.atan2(c[1] - y, c[0] - x);
        if (pos(am - a0) > pos(a1 - a0)) { double t = a0; a0 = a1; a1 = t; } return nueva(ARC, x, y, Math.hypot(a[0] - x, a[1] - y), a0, a0 + pos(a1 - a0));
    }
    private static double pos(double a) { a %= 2 * Math.PI; return a < 0 ? a + 2 * Math.PI : a; }

    /** Todos los cruces de una línea con lo demás, como fracción t de la línea. */
    private List<Double> cruces(Ent e) {
        List<Double> l = new ArrayList<>(); double[] v = e.v; double n = largo(v);
        for (Ent o : ents.values()) { if (o == e || o.oculta || o.tipo == TXT) continue; List<Curva> c = new ArrayList<>(); if (o.tipo == LIN) c.add(Curva.recta(o.v[0], o.v[1], o.v[2], o.v[3])); else if (o.tipo == CIR) c.add(Curva.arco(o.v[0], o.v[1], o.v[2], 0, 2 * Math.PI)); else if (o.tipo == ARC) c.add(arco(o)); else { double[] m = o.matriz(); for (Curva k : o.bordes()) c.addAll(k.mover(m)); }
            for (Curva k : c) { if (!k.arco()) { double[] q = {k.x1, k.y1, k.x2, k.y2}, z = cruce(v, q); if (z == null) continue; double s = ((z[0] - q[0]) * (q[2] - q[0]) + (z[1] - q[1]) * (q[3] - q[1])) / Math.pow(largo(q), 2); if (s > -1e-6 && s < 1 + 1e-6) l.add(z[2]); }
                else { double ux = (v[2] - v[0]) / n, uy = (v[3] - v[1]) / n, b = (k.cx - v[0]) * ux + (k.cy - v[1]) * uy, h = Math.abs(lado(v, k.cx, k.cy)); if (h > k.r) continue; double w = Math.sqrt(k.r * k.r - h * h); for (int g = -1; g < 2; g += 2) { double t = b + g * w, a = Math.atan2(v[1] + uy * t - k.cy, v[0] + ux * t - k.cx); double pz = k.giro >= 0 ? pos(a - k.a0) : pos(k.a0 - a); if (pz <= Math.abs(k.giro) + 1e-7) l.add(t / n); } } } }
        java.util.Collections.sort(l); return l;
    }

    /** TRIM: quita el pedazo de línea que se tocó, entre los dos cruces de los lados. */
    boolean cortar(Ent e, double x, double y) {
        error = ""; if (e.rect()) { Ent m = null; double dm = 1e30; for (Ent q : descomponer(e)) { double w = q.tipo == LIN ? seg(x, y, q.v[0], q.v[1], q.v[2], q.v[3]) : 1e30; if (w < dm) { dm = w; m = q; } } e = m; } if (e.tipo != LIN) { error = e.intocable() ? "Es de su librería: no se corta. Use Modificar" : "TRIM corta líneas"; return false; } double n = largo(e.v), t = ((x - e.v[0]) * (e.v[2] - e.v[0]) + (y - e.v[1]) * (e.v[3] - e.v[1])) / (n * n), a = 0, b = 1; boolean hay = false;
        for (double c : cruces(e)) { if (c < 1e-6 || c > 1 - 1e-6) continue; hay = true; if (c <= t) a = Math.max(a, c); else b = Math.min(b, c); } if (!hay) { error = "Esa línea no se cruza con ninguna otra"; return false; }
        double[] v = e.v.clone(); double[] pa = {v[0] + a * (v[2] - v[0]), v[1] + a * (v[3] - v[1])}, pb = {v[0] + b * (v[2] - v[0]), v[1] + b * (v[3] - v[1])};
        for (int i = amarres.size() - 1; i >= 0; i--) { Amarre q = amarres.get(i); if (!q.toca(e.id)) continue; if (q.tipo == LAR || q.tipo == IGU || q.tipo == SIM || q.tipo == PED || q.tipo == DIS) { amarres.remove(i); continue; } if (q.tipo == UNI || q.tipo == SUA) for (int j = 0; j < 2; j++) if (q.r[j].e == e.id && ((q.k[j] == 0 && a == 0) || (q.k[j] == 1 && b == 1) || q.k[j] == 2)) { amarres.remove(i); break; } }
        if (a > 0 && b < 1) { Ent o = nueva(LIN, pb[0], pb[1], v[2], v[3]); for (Amarre q : amarres) if (q.tipo == UNI || q.tipo == SUA) for (int j = 0; j < 2; j++) if (q.r[j].e == e.id && q.k[j] == 1) q.r[j] = ref(o); amarres.add(amarre(COL, ref(e), ref(o))); e.v[2] = pa[0]; e.v[3] = pa[1]; }
        else if (a > 0) { e.v[2] = pa[0]; e.v[3] = pa[1]; } else { e.v[0] = pb[0]; e.v[1] = pb[1]; } return true;
    }

    /** EXTEND: alarga la punta más cercana al toque hasta lo primero que encuentre. */
    boolean alargar(Ent e, double x, double y) {
        error = ""; if (e.tipo != LIN) { error = e.intocable() ? "Es de su librería: no se alarga. Use Modificar" : e.tipo == BLO ? "Tóquelo sin comando y cámbiele la medida" : "EXTEND alarga líneas"; return false; } boolean fin = Math.hypot(x - e.v[2], y - e.v[3]) < Math.hypot(x - e.v[0], y - e.v[1]); double m = fin ? 1e30 : -1e30;
        // la línea se mira como infinita
        for (double c : cruces(e)) if (fin && c > 1 + 1e-6) m = Math.min(m, c); else if (!fin && c < -1e-6) m = Math.max(m, c); if (Math.abs(m) > 1e29) { error = "Por ese lado no hay nada hasta donde alargar"; return false; }
        for (int i = amarres.size() - 1; i >= 0; i--) { Amarre q = amarres.get(i); if (!q.toca(e.id)) continue; if (q.tipo == LAR || q.tipo == IGU) amarres.remove(i); else if (q.tipo == UNI) for (int j = 0; j < 2; j++) if (q.r[j].e == e.id && q.k[j] == (fin ? 1 : 0)) { amarres.remove(i); break; } }
        double nx = e.v[0] + m * (e.v[2] - e.v[0]), ny = e.v[1] + m * (e.v[3] - e.v[1]); if (fin) { e.v[2] = nx; e.v[3] = ny; } else { e.v[0] = nx; e.v[1] = ny; } return true;
    }

    /** OFFSET: una igual, corrida esa distancia hacia el lado que se tocó. */
    Ent paralela(Ent e, double dist, double x, double y) {
        if (e.tipo == LIN) { double s = lado(e.v, x, y) >= 0 ? 1 : -1, n = largo(e.v), nx = -(e.v[3] - e.v[1]) / n * s * dist, ny = (e.v[2] - e.v[0]) / n * s * dist; return nueva(LIN, e.v[0] + nx, e.v[1] + ny, e.v[2] + nx, e.v[3] + ny); }
        if (e.tipo == CIR || e.tipo == ARC) { double r = e.v[2] + (Math.hypot(x - e.v[0], y - e.v[1]) > e.v[2] ? dist : -dist); if (r < 0.01) return null; double[] v = e.v.clone(); v[2] = r; return nueva(e.tipo, v); }
        if (e.rect()) { boolean af = !e.b.adentro(M.x(M.alReves(e.matriz()), x, y), M.y(M.alReves(e.matriz()), x, y)); double w = e.par[1] + (af ? 2 : -2) * dist, h = e.par[2] + (af ? 2 : -2) * dist; if (w < 0.01 || h < 0.01) return null; Ent n = medible(new double[]{0, w, h, 0, 0, 0}); n.v[0] = e.v[0]; n.v[1] = e.v[1]; n.v[2] = e.v[2]; return n; } return null;
    }

    /** EXPLODE: queda en líneas y arcos sueltos, unidos punta con punta. Los amarres que tenía cada borde se conservan. */
    List<Ent> descomponer(Ent e) {
        List<Ent> todo = new ArrayList<>(); Map<Integer, Ent> de = new HashMap<>(); double[] m = e.matriz(); int s = 0; Set<Integer> yo = new HashSet<>(); yo.add(e.id);
        for (Anillo a : e.b.anillos) { List<Ent> l = new ArrayList<>(); List<Boolean> rev = new ArrayList<>(); for (Curva t : a.tramos) { List<Curva> mv = t.mover(m); for (Curva c : mv) if (c.arco() && Math.abs(c.giro) > 2 * Math.PI - 1e-6) { l.add(nueva(CIR, c.cx, c.cy, c.r)); rev.add(false); } else if (c.arco()) { l.add(nueva(ARC, c.cx, c.cy, c.r, c.giro > 0 ? c.a0 : c.a0 + c.giro, c.giro > 0 ? c.a0 + c.giro : c.a0)); rev.add(c.giro < 0); } else { l.add(nueva(LIN, c.x1, c.y1, c.x2, c.y2)); rev.add(false); } if (mv.size() == 1) de.put(s, l.get(l.size() - 1)); s++; }
            if (l.size() == 2 && l.get(0).tipo == ARC && l.get(1).tipo == ARC && a.cerrado && Math.hypot(l.get(0).v[0] - l.get(1).v[0], l.get(0).v[1] - l.get(1).v[1]) < 1e-6 && Math.abs(l.get(0).v[2] - l.get(1).v[2]) < 1e-6) { Ent c = nueva(CIR, l.get(0).v[0], l.get(0).v[1], l.get(0).v[2]); ents.remove(l.get(0).id); ents.remove(l.get(1).id); de.put(s - 1, c); de.put(s - 2, c); todo.add(c); continue; }
            for (int i = 0; i < l.size(); i++) { int j = (i + 1) % l.size(); if (j != i && (j > 0 || a.cerrado) && l.get(i).tipo != CIR && l.get(j).tipo != CIR) { int ki = rev.get(i) ? 0 : 1, kj = rev.get(j) ? 1 : 0; Ent p = l.get(i), q = l.get(j); Amarre u = amarre((p.tipo == ARC) != (q.tipo == ARC) && Math.abs(Math.sin(tangente(ref(p), ki) - tangente(ref(q), kj))) < 1e-4 ? SUA : UNI, ref(p), ref(q)); u.k[0] = ki; u.k[1] = kj; amarres.add(u); } }
            for (Ent q : l) if (q.tipo == LIN) { if (Math.abs(q.v[3] - q.v[1]) < 1e-6) amarres.add(amarre(HOR, ref(q))); else if (Math.abs(q.v[2] - q.v[0]) < 1e-6) amarres.add(amarre(VER, ref(q))); } todo.addAll(l); }
        for (int i = amarres.size() - 1; i >= 0; i--) { Amarre a = amarres.get(i); if (!a.toca(e.id)) continue; boolean va = a.tipo != HOR && a.tipo != VER && a.tipo != FIJ; for (Ref q : a.r) if (q.e == e.id && (q.s < 0 || !de.containsKey(q.s))) va = false; if (!va) { amarres.remove(i); continue; } for (int k = 0; k < a.r.length; k++) if (a.r[k].e == e.id) a.r[k] = ref(de.get(a.r[k].s)); }
        ents.remove(e.id); return todo;
    }

    /** Auto: pone los amarres que se ven claros. Devuelve cuántos puso. */
    int auto(double tol) {
        int n = 0; List<Ent> l = new ArrayList<>(); for (Ent e : ents.values()) if (e.tipo == LIN || e.tipo == ARC || e.tipo == CIR) l.add(e); if (l.size() > 150) { error = "Son muchas líneas para el Auto; amárrelas por partes"; return 0; }
        for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) { if (l.get(i).tipo == CIR || l.get(j).tipo == CIR) continue; for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) { double[] p = punto(ref(l.get(i)), a), q = punto(ref(l.get(j)), b); if (Math.hypot(p[0] - q[0], p[1] - q[1]) > tol) continue; Amarre u = amarre(UNI, ref(l.get(i)), ref(l.get(j))); u.k[0] = a; u.k[1] = b; if (pon(u)) n++; } }
        for (Ent e : l) if (e.tipo == LIN) { double t = Math.toDegrees(Math.atan2(e.v[3] - e.v[1], e.v[2] - e.v[0])), h = Math.abs(((t % 180) + 180) % 180); if (h < 3 || h > 177) { if (pon(amarre(HOR, ref(e)))) n++; } else if (Math.abs(h - 90) < 3) { if (pon(amarre(VER, ref(e)))) n++; } }
        for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) { Ent a = l.get(i), b = l.get(j); if (a.tipo == LIN && b.tipo == LIN) { double t = Math.toDegrees(ang(b.v, 1) - ang(a.v, 1)), h = ((t % 180) + 180) % 180; if (h < 2 || h > 178) { if (pon(amarre(PAR, ref(a), ref(b)))) n++; } else if (Math.abs(h - 90) < 2) if (pon(amarre(PER, ref(a), ref(b)))) n++; } else if (a.tipo != LIN && b.tipo != LIN && Math.hypot(a.v[0] - b.v[0], a.v[1] - b.v[1]) < tol) if (pon(amarre(CON, ref(a), ref(b)))) n++; }
        return n;
    }
    private boolean pon(Amarre a) { for (Amarre b : amarres) if (b.tipo == a.tipo && b.r.length == a.r.length) { boolean ig = true; for (int i = 0; i < a.r.length; i++) if (!a.r[i].es(b.r[i]) || (a.tipo == UNI && a.k[i] != b.k[i])) ig = false; if (ig) return false; } orientar(a); return aplicar(a); }

    // ---------------- pasar a montaje (para pintar y para la hoja) ----------------

    Montaje montaje() { Montaje m = new Montaje(); m.nombre = nombre; m.fondo.addAll(fondo); for (Ent e : ents.values()) if (e.tipo == BLO && !e.oculta && !e.rect()) { Pieza p = new Pieza(e.b, e.matriz()); p.color = e.color; p.solido = e.solido; m.piezas.add(p); if (!m.bloques.contains(e.b)) m.bloques.add(e.b); } return m; }

    double[] caja() {
        double[] c = {1e30, 1e30, -1e30, -1e30}; for (Ent e : ents.values()) if (!e.oculta) { double[] q = caja(e); Anillo.meter(c, q[0], q[1]); Anillo.meter(c, q[2], q[3]); }
        for (Amarre a : amarres) if (a.cota() && vale(a)) { Cota k = cota(a); if (k != null) for (double[] q : k.rayas) { Anillo.meter(c, q[0], q[1]); Anillo.meter(c, q[2], q[3]); } } return c[0] > c[2] ? null : c;
    }

    // ---------------- el dibujo de las cotas ----------------

    static final class Cota { final List<double[]> rayas = new ArrayList<>(); double[] arco; double tx, ty, giro; }   // arco: cx cy r a0 giro

    Cota cota(Amarre a) {
        Cota c = new Cota(); Ref p = a.r[0], q = a.r.length > 1 ? a.r[1] : null; double[] u, w;
        switch (a.tipo) {
            case LAR: { double[] l = linea(p); u = new double[]{l[0], l[1]}; w = new double[]{l[2], l[3]}; break; }
            case PED: u = puntoPed(a, 1); w = puntoPed(a, 2); { double[] l = linea(p); double n = largo(l), t = ((w[0] - u[0]) * (l[2] - l[0]) + (w[1] - u[1]) * (l[3] - l[1])) / n; w = new double[]{u[0] + t * (l[2] - l[0]) / n, u[1] + t * (l[3] - l[1]) / n}; } break;
            case DIS: { boolean lp = esLinea(p); if (!lp && !esLinea(q)) { u = punto(p, 2); w = punto(q, 2); break; }
                Ref li = lp ? p : q, o = lp ? q : p; double[] l = linea(li); double n = largo(l), ux = (l[2] - l[0]) / n, uy = (l[3] - l[1]) / n; double[] m = punto(o, 2); double d = lado(l, m[0], m[1]), t = (m[0] - l[0]) * ux + (m[1] - l[1]) * uy;
                // la cota va por fuera de las dos líneas, a «off» de las puntas
                double t0 = Math.max(0, n), t1 = t; if (esLinea(o)) { double[] k = linea(o); double e0 = (k[0] - l[0]) * ux + (k[1] - l[1]) * uy, e1 = (k[2] - l[0]) * ux + (k[3] - l[1]) * uy; t1 = Math.max(e0, e1); } double z = Math.max(t0, t1) + a.off; double fx = l[0] + z * ux, fy = l[1] + z * uy, gx = fx - uy * d, gy = fy + ux * d, b = 1.5 * Math.signum(a.off == 0 ? 1 : a.off);
                c.rayas.add(new double[]{fx, fy, gx, gy}); c.rayas.add(new double[]{l[0] + (t0 + Math.min(2, a.off / 4)) * ux, l[1] + (t0 + Math.min(2, a.off / 4)) * uy, fx + b * ux, fy + b * uy}); c.rayas.add(new double[]{l[0] + (t1 + Math.min(2, a.off / 4)) * ux - uy * d, l[1] + (t1 + Math.min(2, a.off / 4)) * uy + ux * d, gx + b * ux, gy + b * uy}); c.tx = (fx + gx) / 2; c.ty = (fy + gy) / 2; c.giro = derecho(Math.atan2(gy - fy, gx - fx)); return c; }
            case ANG: { double[] l = linea(p), m = linea(q), x = cruce(l, m); if (x == null) return null; double r = Math.max(Math.abs(a.off), 0.1), a0 = ang(l, a.s1); c.arco = new double[]{x[0], x[1], r, a0, a.s3 * medir(a)};
                for (int i = 0; i < 2; i++) { double[] k = i == 0 ? l : m; int s = i == 0 ? a.s1 : a.s2; double t = ang(k, s), n = Math.hypot((s > 0 ? k[0] : k[2]) - x[0], (s > 0 ? k[1] : k[3]) - x[1]), f = n + largo(k); if (r > f) c.rayas.add(new double[]{x[0] + f * Math.cos(t), x[1] + f * Math.sin(t), x[0] + r * Math.cos(t), x[1] + r * Math.sin(t)}); else if (r < n) c.rayas.add(new double[]{x[0] + r * Math.cos(t), x[1] + r * Math.sin(t), x[0] + n * Math.cos(t), x[1] + n * Math.sin(t)}); }
                double t = a0 + a.s3 * medir(a) / 2; c.tx = x[0] + r * Math.cos(t); c.ty = x[1] + r * Math.sin(t); return c; }
            case RAD: case DIA: { double[] k = curva(p); Ent e = ents.get(p.e); double t = e.tipo == ARC ? (e.v[3] + e.v[4]) / 2 : Math.PI / 4, R = k[2] + Math.abs(a.off); double x = k[0] + R * Math.cos(t), y = k[1] + R * Math.sin(t); c.rayas.add(new double[]{a.tipo == DIA ? k[0] - k[2] * Math.cos(t) : k[0], a.tipo == DIA ? k[1] - k[2] * Math.sin(t) : k[1], x, y}); c.tx = x; c.ty = y; return c; }
            default: return null;
        }
        double n = Math.hypot(w[0] - u[0], w[1] - u[1]); if (n < 1e-9) return null; double nx = -(w[1] - u[1]) / n, ny = (w[0] - u[0]) / n, o = a.off, g = Math.signum(o == 0 ? 1 : o);
        double ax = u[0] + nx * o, ay = u[1] + ny * o, bx = w[0] + nx * o, by = w[1] + ny * o, h = Math.min(2, Math.abs(o) / 4) * g, z = 1.5 * g;
        c.rayas.add(new double[]{ax, ay, bx, by}); c.rayas.add(new double[]{u[0] + nx * h, u[1] + ny * h, ax + nx * z, ay + ny * z}); c.rayas.add(new double[]{w[0] + nx * h, w[1] + ny * h, bx + nx * z, by + ny * z}); c.tx = (ax + bx) / 2; c.ty = (ay + by) / 2; c.giro = derecho(Math.atan2(by - ay, bx - ax)); return c;
    }
    private static double derecho(double t) { t = wrap(t); if (t > Math.PI / 2 + 1e-9) t -= Math.PI; if (t <= -Math.PI / 2 + 1e-9) t += Math.PI; return t; }

    // ---------------- guardar y leer ----------------

    String json() throws JSONException {
        JSONObject o = new JSONObject(); o.put("n", nombre); o.put("s", sig); JSONArray bl = new JSONArray(), es = new JSONArray(), am = new JSONArray(), fo = new JSONArray(); List<Bloque> bs = new ArrayList<>();
        for (Ent e : ents.values()) { JSONObject j = new JSONObject(); j.put("i", e.id); j.put("t", e.tipo); JSONArray v = new JSONArray(); for (double q : e.v) v.put(red(q)); j.put("v", v); if (e.oculta) j.put("h", 1); if (e.tipo == TXT) { j.put("x", e.txt); j.put("a", e.alto); } if (e.tipo == BLO) { int k = bs.indexOf(e.b); if (k < 0) { k = bs.size(); bs.add(e.b); } j.put("b", k); j.put("sx", e.sx); j.put("sy", e.sy); if (e.color != 0) j.put("c", e.color); if (e.solido) j.put("so", 1); if (e.par != null) { JSONArray q = new JSONArray(); for (double z : e.par) q.put(red(z)); j.put("pa", q); } } if (e.num > 0) j.put("u", e.num); es.put(j); }
        for (Bloque b : bs) { JSONObject j = new JSONObject(); j.put("n", b.nombre); j.put("f", b.funcion); j.put("t", b.tipo); j.put("l", b.largo); j.put("g", b.grueso); j.put("p", new JSONArray().put(b.cabX).put(b.cabY).put(b.dirX).put(b.dirY)); j.put("re", b.revisar); j.put("cu", b.cuerpo()); JSONArray an = new JSONArray(); for (Anillo a : b.anillos) { JSONArray r = new JSONArray(); r.put(a.cerrado ? 1 : 0); for (Curva c : a.tramos) r.put(cur(c)); an.put(r); } j.put("a", an); JSONArray m = new JSONArray(); for (Curva c : b.marcas) m.put(cur(c)); j.put("m", m); bl.put(j); }
        for (Amarre a : amarres) { JSONObject j = new JSONObject(); j.put("i", a.id); j.put("t", a.tipo); JSONArray r = new JSONArray(); for (Ref q : a.r) r.put(q.e).put(q.s); j.put("r", r); j.put("k", new JSONArray().put(a.k[0]).put(a.k[1]).put(a.k[2])); j.put("v", a.val); j.put("z", new JSONArray().put(a.s1).put(a.s2).put(a.s3)); j.put("o", a.off); if (a.apagado) j.put("q", 1); am.put(j); }
        for (Curva c : fondo) fo.put(cur(c)); o.put("b", bl); o.put("e", es); o.put("m", am); o.put("fo", fo); return o.toString();
    }
    private static double red(double v) { return Math.round(v * 1e8) / 1e8; }
    private static JSONArray cur(Curva c) throws JSONException { JSONArray a = new JSONArray(); if (c.arco()) a.put(red(c.cx)).put(red(c.cy)).put(red(c.r)).put(red(c.a0)).put(red(c.giro)); else a.put(red(c.x1)).put(red(c.y1)).put(red(c.x2)).put(red(c.y2)); return a; }
    private static Curva cur(JSONArray a) throws JSONException { return a.length() == 5 ? Curva.arco(a.getDouble(0), a.getDouble(1), a.getDouble(2), a.getDouble(3), a.getDouble(4)) : Curva.recta(a.getDouble(0), a.getDouble(1), a.getDouble(2), a.getDouble(3)); }

    static Plan2 deJson(String t) throws JSONException {
        JSONObject o = new JSONObject(t); Plan2 p = new Plan2(); p.nombre = o.optString("n"); p.sig = o.getInt("s"); List<Bloque> bs = new ArrayList<>(); JSONArray l = o.getJSONArray("b");
        for (int i = 0; i < l.length(); i++) { JSONObject j = l.getJSONObject(i); Bloque b = new Bloque(); b.nombre = j.getString("n"); b.funcion = j.getString("f"); b.tipo = j.getInt("t"); b.largo = j.getDouble("l"); b.grueso = j.getDouble("g"); JSONArray q = j.getJSONArray("p"); b.cabX = q.getDouble(0); b.cabY = q.getDouble(1); b.dirX = q.getDouble(2); b.dirY = q.getDouble(3); b.revisar = j.optBoolean("re"); b.cuerpo(j.optInt("cu", -1)); JSONArray an = j.getJSONArray("a"); for (int k = 0; k < an.length(); k++) { JSONArray r = an.getJSONArray(k); Anillo a = new Anillo(); a.cerrado = r.getInt(0) == 1; for (int z = 1; z < r.length(); z++) a.tramos.add(cur(r.getJSONArray(z))); b.anillos.add(a); } JSONArray m = j.getJSONArray("m"); for (int k = 0; k < m.length(); k++) b.marcas.add(cur(m.getJSONArray(k))); bs.add(b); }
        l = o.getJSONArray("e"); for (int i = 0; i < l.length(); i++) { JSONObject j = l.getJSONObject(i); Ent e = new Ent(); e.id = j.getInt("i"); e.tipo = j.getInt("t"); JSONArray v = j.getJSONArray("v"); e.v = new double[v.length()]; for (int k = 0; k < e.v.length; k++) e.v[k] = v.getDouble(k); e.oculta = j.optInt("h") == 1; if (e.tipo == TXT) { e.txt = j.getString("x"); e.alto = j.getDouble("a"); } if (e.tipo == BLO) { e.b = bs.get(j.getInt("b")); double[] c = e.b.caja(); e.cx = (c[0] + c[2]) / 2; e.cy = (c[1] + c[3]) / 2; e.sx = j.getDouble("sx"); e.sy = j.getDouble("sy"); e.color = j.optInt("c"); e.solido = j.optInt("so") == 1; JSONArray pa = j.optJSONArray("pa"); if (pa != null) { e.par = new double[pa.length()]; for (int k = 0; k < e.par.length; k++) e.par[k] = pa.getDouble(k); } } e.num = j.optInt("u"); p.ents.put(e.id, e); }
        l = o.getJSONArray("m"); for (int i = 0; i < l.length(); i++) { JSONObject j = l.getJSONObject(i); Amarre a = new Amarre(); a.id = j.getInt("i"); a.tipo = j.getInt("t"); JSONArray r = j.getJSONArray("r"), k = j.getJSONArray("k"), z = j.getJSONArray("z"); a.r = new Ref[r.length() / 2]; for (int q = 0; q < a.r.length; q++) a.r[q] = new Ref(r.getInt(2 * q), r.getInt(2 * q + 1)); for (int q = 0; q < 3; q++) a.k[q] = k.getInt(q); a.val = j.getDouble("v"); a.s1 = z.getInt(0); a.s2 = z.getInt(1); a.s3 = z.getInt(2); a.off = j.getDouble("o"); a.apagado = j.optInt("q") == 1; p.amarres.add(a); }
        l = o.getJSONArray("fo"); for (int i = 0; i < l.length(); i++) p.fondo.add(cur(l.getJSONArray(i))); return p;
    }
}
