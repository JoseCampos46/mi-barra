package co.jose.chpdxf;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** El DXF tal como viene: entidades y bloques, sin interpretar. */
final class Plano {
    static final class Ent {
        String tipo, capa = "0", txt = "", nom = "";
        double x, y, x2, y2, r, a1, a2, sx = 1, sy = 1, giro, ext = 1; int band, col = 1, fil = 1; double dcol, dfil;
        double[] v = new double[0]; int nv;   // vértices x,y,panza
        // v1.3: lo que hace falta para verlo tal cual
        int color = 256, rgb = -1, h72, h73, peso = -1; String tl = ""; double tls = 1, ancho, giroR; boolean dirX, invisible; double[] q = new double[8]; int hayq;   // q = puntos 13 a 16
        List<Object> crudo;   // achurados, multilíneas y multiguías: todos sus datos en orden
        final List<Double> nudos = new ArrayList<>(0), pesos = new ArrayList<>(0);
        void ver(double q) { if (nv + 3 > v.length) v = java.util.Arrays.copyOf(v, Math.max(24, v.length * 2)); v[nv] = q; v[nv + 1] = 0; v[nv + 2] = 0; nv += 3; }
    }
    static final class Blo { String nom; double bx, by; final List<Ent> e = new ArrayList<>(), atr = new ArrayList<>(); int textos, atributos; boolean achurado; }

    final Map<String, Blo> bloques = new HashMap<>();
    /** Una capa: color negativo = apagada. */
    static final class Cap { String nom = "0"; int color = 7, rgb = -1, band, peso = -3; boolean imprime = true; String tl = ""; }
    final Map<String, Cap> capas = new java.util.LinkedHashMap<>(); final Map<String, double[]> lineas = new HashMap<>(); double lts = 1, flecha = 2.5, escCota = 1;
    final List<Ent> ents = new ArrayList<>(), papel = new ArrayList<>(), atr = new ArrayList<>();
    final List<String> notas = new ArrayList<>();   // comentarios 999 de ChpDwgDxf
    int unidades = 0, metrico = -1;

    static Plano leer(BufferedReader in) throws IOException {
        Plano p = new Plano(); String c, v, sec = "", var = ""; Blo b = null; Ent e = null, poli = null; boolean papel = false, enBloque = false; Cap ca = null; String nl = null; List<Double> dl = null;
        while ((c = in.readLine()) != null && (v = in.readLine()) != null) {
            int k; try { k = Integer.parseInt(c.trim()); } catch (NumberFormatException x) { throw new IOException("no es DXF"); }
            if (k == 999) { p.notas.add(v); continue; }
            if (k == 0) {
                if (e != null) meter(p, b, e, poli, papel);
                if (ca != null) { p.capas.put(ca.nom, ca); ca = null; } if (nl != null) { double[] g = new double[dl.size()]; for (int i = 0; i < g.length; i++) g[i] = dl.get(i); p.lineas.put(nl.toUpperCase(java.util.Locale.ROOT), g); nl = null; }
                if (e != null && e.tipo.equals("POLYLINE")) poli = e;
                v = v.trim(); papel = false; e = null; enBloque = false;
                if (v.equals("SEQEND")) poli = null;
                if (v.equals("SECTION")) { sec = "?"; continue; }
                if (v.equals("ENDSEC") || v.equals("EOF")) { sec = ""; b = null; continue; }
                if (v.equals("BLOCK")) { b = new Blo(); enBloque = true; continue; }
                if (v.equals("ENDBLK")) { b = null; continue; }
                if (sec.equals("TABLES")) { if (v.equals("LAYER")) ca = new Cap(); else if (v.equals("LTYPE")) { nl = ""; dl = new ArrayList<>(); } }
                if (sec.equals("BLOCKS") || sec.equals("ENTITIES")) { e = new Ent(); e.tipo = v; if (v.equals("VERTEX")) e.sy = 0; if (v.equals("HATCH") || v.equals("MLINE") || v.equals("MULTILEADER") || v.equals("MLEADER") || v.equals("VIEWPORT") || v.equals("SOLID") || v.equals("TRACE") || v.equals("3DFACE")) e.crudo = new ArrayList<>(); }
                continue;
            }
            if (sec.equals("?") && k == 2) { sec = v.trim(); continue; }
            if (sec.equals("HEADER")) { if (k == 9) var = v.trim(); else if (k == 70 && var.equals("$INSUNITS")) p.unidades = (int) num(v); else if (k == 70 && var.equals("$MEASUREMENT")) p.metrico = (int) num(v); else if (k == 40) { if (var.equals("$LTSCALE")) p.lts = num(v); else if (var.equals("$DIMASZ")) p.flecha = num(v); else if (var.equals("$DIMSCALE")) p.escCota = num(v); } continue; }
            if (ca != null) { switch (k) { case 2: ca.nom = v.trim(); break; case 70: ca.band = (int) num(v); break; case 62: ca.color = (int) num(v); break; case 420: ca.rgb = (int) num(v) & 0xFFFFFF; break; case 6: ca.tl = v.trim(); break; case 290: ca.imprime = num(v) != 0; break; case 370: ca.peso = (int) num(v); break; default: break; } continue; }
            if (nl != null) { if (k == 2) nl = v.trim(); else if (k == 49) dl.add(num(v)); continue; }
            if (enBloque && b != null) { if (k == 2 && b.nom == null) { b.nom = v.trim(); p.bloques.put(b.nom, b); } else if (k == 10) b.bx = num(v); else if (k == 20) b.by = num(v); continue; }
            if (e == null) continue;
            if (e.crudo != null && k < 1000 && k != 5 && k != 330 && k != 100 && k != 102) { e.crudo.add(k); e.crudo.add(k == 1 || k == 2 || (k >= 300 && k < 310) ? (Object) v : (Object) num(v)); }
            switch (k) {
                case 62: e.color = (int) num(v); break; case 420: e.rgb = (int) num(v) & 0xFFFFFF; break; case 370: e.peso = (int) num(v); break; case 6: e.tl = v.trim(); break; case 48: e.tls = num(v); break; case 60: e.invisible = num(v) == 1; break;
                case 72: e.h72 = (int) num(v); break; case 73: e.h73 = (int) num(v); break; case 74: if (e.tipo.equals("ATTRIB")) e.h73 = (int) num(v); break; case 43: e.ancho = num(v); break;
                case 13: case 14: case 15: case 16: e.q[2 * (k - 13)] = num(v); e.hayq |= 1 << (k - 13); break; case 23: case 24: case 25: case 26: e.q[2 * (k - 23) + 1] = num(v); break; default: break;
            }
            boolean poly = e.tipo.equals("LWPOLYLINE") || e.tipo.equals("LEADER"), spl = e.tipo.equals("SPLINE");
            switch (k) {
                case 1: e.txt = e.txt + v; break;
                case 3: if (e.tipo.equals("MTEXT")) e.txt += v; break;
                case 2: if (e.nom.isEmpty()) e.nom = v.trim(); break;
                case 8: e.capa = v.trim(); break;
                case 10: if (poly || spl) e.ver(num(v)); else e.x = num(v); break;
                case 20: if (poly || spl) { if (e.nv > 0) e.v[e.nv - 2] = num(v); } else e.y = num(v); break;
                case 11: e.dirX = true; if (!spl) e.x2 = num(v); break;
                case 21: if (!spl) e.y2 = num(v); break;
                case 40: if (spl) e.nudos.add(num(v)); else e.r = num(v); break;
                case 41: e.sx = num(v); e.pesos.add(e.sx); break;
                case 42: if (poly) { if (e.nv > 0) e.v[e.nv - 1] = num(v); } else e.sy = num(v); break;
                case 44: e.dcol = num(v); break;
                case 45: e.dfil = num(v); break;
                case 50: e.a1 = num(v); break;
                case 51: e.a2 = num(v); break;
                case 67: papel = num(v) == 1 && sec.equals("ENTITIES"); break;
                case 70: e.band = (int) num(v); e.col = Math.max(1, e.band); break;
                case 71: e.fil = Math.max(1, (int) num(v)); break;
                case 230: e.ext = num(v); break;
                default: break;
            }
        }
        if (p.bloques.isEmpty() && p.ents.isEmpty()) throw new IOException("sin dibujo");
        return p;
    }

    private static void meter(Plano p, Blo b, Ent e, Ent poli, boolean papel) {
        if (e.tipo.equals("VERTEX")) { if (poli != null && (e.band & (16 | 128)) == 0) { poli.ver(e.x); poli.v[poli.nv - 2] = e.y; poli.v[poli.nv - 1] = e.sy; } return; }
        if (e.tipo.equals("ATTRIB")) { (b != null ? b.atr : papel ? p.papel : p.atr).add(e); return; }
        if (papel && b == null) { p.papel.add(e); return; }
        if (b != null) {
            if (e.tipo.equals("ATTDEF")) b.atributos++; else if (e.tipo.equals("TEXT") || e.tipo.equals("MTEXT")) { if (!e.txt.trim().isEmpty()) b.textos++; } else if (e.tipo.equals("HATCH")) b.achurado = true;
            b.e.add(e);
        } else p.ents.add(e);
    }

    static double num(String s) { try { return Double.parseDouble(s.trim()); } catch (Exception e) { return 0; } }

    private static int grupos;

    /** La entidad convertida en tramos (vacío si no es geometría). */
    static List<Curva> tramos(Ent e) {
        List<Curva> o = new ArrayList<>(); double s = e.ext < 0 ? -1 : 1;
        switch (e.tipo) {
            case "LINE": if (Math.hypot(e.x2 - e.x, e.y2 - e.y) > 1e-6) o.add(Curva.recta(e.x, e.y, e.x2, e.y2)); break;
            case "CIRCLE": if (e.r > 0) { o.add(Curva.arco(s * e.x, e.y, e.r, 0, Math.PI)); o.add(Curva.arco(s * e.x, e.y, e.r, Math.PI, Math.PI)); } break;
            case "ARC": { double a = Math.toRadians(e.a1), g = Math.toRadians(((e.a2 - e.a1) % 360 + 360) % 360); if (g < 1e-9) g = 2 * Math.PI; if (e.r > 0) o.add(s > 0 ? Curva.arco(e.x, e.y, e.r, a, g) : Curva.arco(-e.x, e.y, e.r, Math.PI - a, -g)); break; }
            case "LWPOLYLINE": case "POLYLINE": {
                if (e.tipo.equals("POLYLINE") && (e.band & (16 | 64)) != 0) break;
                int n = e.nv / 3; boolean c = (e.band & 1) != 0;
                for (int i = 0; i < (c ? n : n - 1); i++) { int j = (i + 1) % n; double x1 = s * e.v[3 * i], y1 = e.v[3 * i + 1], x2 = s * e.v[3 * j], y2 = e.v[3 * j + 1]; if (Math.hypot(x2 - x1, y2 - y1) > 1e-6) o.add(Curva.panza(x1, y1, x2, y2, s * e.v[3 * i + 2])); }
                break; }
            case "ELLIPSE": { double ax = e.x2, ay = e.y2, k = e.r * s, t0 = e.sx == 1 && e.sy == 1 ? 0 : e.sx, t1 = e.sy == 1 && e.sx == 1 ? 2 * Math.PI : e.sy; if (t1 <= t0) t1 += 2 * Math.PI;
                int n = (int) Math.max(8, Math.ceil((t1 - t0) / 0.08)); double px = 0, py = 0;
                for (int i = 0; i <= n; i++) { double t = t0 + (t1 - t0) * i / n, X = e.x + ax * Math.cos(t) - ay * k * Math.sin(t), Y = e.y + ay * Math.cos(t) + ax * k * Math.sin(t); if (i > 0) o.add(Curva.recta(px, py, X, Y)); px = X; py = Y; }
                break; }
            case "SPLINE": spline(e, o); break;
            default: break;
        }
        int g = 0;
        if (o.size() > 1 && !e.tipo.equals("ARC")) { Curva a = o.get(0), z = o.get(o.size() - 1); if (Math.hypot(a.x1 - z.x2, a.y1 - z.y2) < 0.02) g = ++grupos; }
        for (Curva c : o) { c.capa = e.capa; c.grupo = g; }
        return o;
    }

    private static void spline(Ent e, List<Curva> o) {
        int n = e.nv / 3, m = e.nudos.size(), g = m - n - 1; if (n < 2) return;
        if (g < 1 || g > 9) { for (int i = 1; i < n; i++) o.add(Curva.recta(e.v[3 * i - 3], e.v[3 * i - 2], e.v[3 * i], e.v[3 * i + 1])); return; }
        double t0 = e.nudos.get(g), t1 = e.nudos.get(n); int q = Math.min(400, Math.max(12, n * 6)); double px = 0, py = 0;
        for (int i = 0; i <= q; i++) {
            double t = i == q ? t1 : t0 + (t1 - t0) * i / q; int k = g; while (k < n - 1 && t >= e.nudos.get(k + 1)) k++;
            double[] X = new double[g + 1], Y = new double[g + 1], W = new double[g + 1];
            for (int j = 0; j <= g; j++) { int a = k - g + j; double w = e.pesos.size() == n ? e.pesos.get(a) : 1; W[j] = w; X[j] = e.v[3 * a] * w; Y[j] = e.v[3 * a + 1] * w; }
            for (int r = 1; r <= g; r++) for (int j = g; j >= r; j--) { double d = e.nudos.get(j + 1 + k - r) - e.nudos.get(j + k - g), a = d == 0 ? 0 : (t - e.nudos.get(j + k - g)) / d; X[j] = (1 - a) * X[j - 1] + a * X[j]; Y[j] = (1 - a) * Y[j - 1] + a * Y[j]; W[j] = (1 - a) * W[j - 1] + a * W[j]; }
            double x = X[g] / W[g], y = Y[g] / W[g]; if (i > 0 && Math.hypot(x - px, y - py) > 1e-6) o.add(Curva.recta(px, py, x, y)); px = x; py = y;
        }
    }

    /** La matriz de un INSERT (con giro, escala, espejo y punto base). */
    double[] matriz(Ent e, int c, int f) {
        double r = Math.toRadians(e.a1), co = Math.cos(r), s = Math.sin(r), ox = e.dcol * c, oy = e.dfil * f; Blo b = bloques.get(e.nom);
        double[] m = {co * e.sx, s * e.sx, -s * e.sy, co * e.sy, e.x + ox * co - oy * s, e.y + ox * s + oy * co};
        if (e.ext < 0) m = M.por(new double[]{-1, 0, 0, 1, 0, 0}, m);
        return b == null ? m : M.por(m, new double[]{1, 0, 0, 1, -b.bx, -b.by});
    }

    /** Texto limpio: sin códigos de formato; los renglones quedan separados por \n. */
    static String limpio(String t) {
        t = t.replaceAll("\\\\P|\\\\X", "\n").replaceAll("\\\\[ACFHQTWfp][^;]*;", "").replaceAll("\\\\[LlOoKk]", "").replaceAll("[{}]", "").replaceAll("(?i)%%[uod]", "").replaceAll("(?i)%%c", "Ø");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\\U\\+([0-9A-Fa-f]{4})").matcher(t); StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, java.util.regex.Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        return m.appendTail(b).toString().trim();
    }
}
