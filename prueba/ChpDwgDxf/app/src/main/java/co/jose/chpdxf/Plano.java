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
        double x, y, x2, y2, x3, y3, x4, y4, r, a1, a2, sx = 1, sy = 1, giro, ext = 1; boolean con11, invisible; int h72, h73, h74; String lt = "", estilo = ""; List<double[]> crudo; int band, col = 1, fil = 1; double dcol, dfil;
        double[] v = new double[0]; int nv;   // vértices x,y,panza
        final List<Double> nudos = new ArrayList<>(0), pesos = new ArrayList<>(0);
        void ver(double q) { if (nv + 3 > v.length) v = java.util.Arrays.copyOf(v, Math.max(24, v.length * 2)); v[nv] = q; v[nv + 1] = 0; v[nv + 2] = 0; nv += 3; }
    }
    /** v1.3 · Un layer del plano: apagado o congelado no se ve. */
    static final class Capa { String nom = "0", lt = "CONTINUOUS"; int color = 7; boolean apagada, congelada; }
    static final class Blo { String nom; double bx, by; final List<Ent> e = new ArrayList<>(); int textos, atributos; boolean achurado; }

    final Map<String, Blo> bloques = new HashMap<>();
    final List<Ent> ents = new ArrayList<>();
    final List<String> notas = new ArrayList<>();   // comentarios 999 de ChpDwgDxf
    int unidades = 0, metrico = -1;
    final Map<String, Capa> capas = new HashMap<>(); final Map<String, double[]> tipos = new HashMap<>(); final Map<String, Double> flechas = new HashMap<>(); double escalaTipos = 1;
    final List<Ent> atributos = new ArrayList<>(); int enPapel;
    Capa capa(String n) { return capas.get(n.toUpperCase(java.util.Locale.ROOT)); }
    boolean congelada(String n) { Capa c = capa(n); return c != null && c.congelada; }
    boolean seVe(String n) { Capa c = capa(n); return c == null || !(c.apagada || c.congelada); }

    static Plano leer(BufferedReader in) throws IOException {
        Plano p = new Plano(); String c, v, sec = "", var = ""; Blo b = null; Ent e = null, poli = null; boolean papel = false, enBloque = false; String tabla = ""; Capa ca = null; List<Double> tl = null; double[] fl = null; String nl = "";
        while ((c = in.readLine()) != null && (v = in.readLine()) != null) {
            int k; try { k = Integer.parseInt(c.trim()); } catch (NumberFormatException x) { throw new IOException("no es DXF"); }
            if (k == 999) { p.notas.add(v); continue; }
            if (k == 0) {
                if (e != null && papel && !e.tipo.equals("VIEWPORT")) p.enPapel++;
                if (e != null && !papel) meter(p, b, e, poli);
                if (ca != null) p.capas.put(ca.nom.toUpperCase(java.util.Locale.ROOT), ca); if (tl != null && !nl.isEmpty()) { double[] q = new double[tl.size()]; for (int i = 0; i < q.length; i++) q[i] = tl.get(i); p.tipos.put(nl.toUpperCase(java.util.Locale.ROOT), q); } if (fl != null && !nl.isEmpty()) p.flechas.put(nl.toUpperCase(java.util.Locale.ROOT), fl[0] * (fl[1] <= 0 ? 1 : fl[1])); ca = null; tl = null; fl = null; nl = "";
                if (e != null && e.tipo.equals("POLYLINE")) poli = e;
                v = v.trim(); papel = false; e = null; enBloque = false;
                if (v.equals("SEQEND")) poli = null;
                if (v.equals("SECTION")) { sec = "?"; continue; }
                if (v.equals("ENDSEC") || v.equals("EOF")) { sec = ""; b = null; continue; }
                if (v.equals("BLOCK")) { b = new Blo(); enBloque = true; continue; }
                if (v.equals("ENDBLK")) { b = null; continue; }
                if (sec.equals("TABLES")) { if (v.equals("LAYER")) ca = new Capa(); else if (v.equals("LTYPE")) tl = new ArrayList<>(); else if (v.equals("DIMSTYLE")) fl = new double[]{2.5, 1}; continue; }
                if (sec.equals("BLOCKS") || sec.equals("ENTITIES")) { e = new Ent(); e.tipo = v; if (v.equals("HATCH")) e.crudo = new ArrayList<>(); if (v.equals("VERTEX")) e.sy = 0; }
                continue;
            }
            if (sec.equals("?") && k == 2) { sec = v.trim(); continue; }
            if (sec.equals("HEADER")) { if (k == 9) var = v.trim(); else if (k == 70 && var.equals("$INSUNITS")) p.unidades = (int) num(v); else if (k == 70 && var.equals("$MEASUREMENT")) p.metrico = (int) num(v); else if (k == 40 && var.equals("$LTSCALE")) p.escalaTipos = num(v) > 0 ? num(v) : 1; continue; }
            if (sec.equals("TABLES")) {
                if (ca != null) { if (k == 2) ca.nom = v.trim(); else if (k == 62) { int q = (int) num(v); ca.color = Math.abs(q); ca.apagada = q < 0; } else if (k == 70) ca.congelada = ((int) num(v) & 1) != 0; else if (k == 6) ca.lt = v.trim(); }
                else if (tl != null) { if (k == 2) nl = v.trim(); else if (k == 49) tl.add(num(v)); }
                else if (fl != null) { if (k == 2) nl = v.trim(); else if (k == 41) fl[0] = num(v); else if (k == 40) fl[1] = num(v); }
                continue;
            }
            if (enBloque && b != null) { if (k == 2 && b.nom == null) { b.nom = v.trim(); p.bloques.put(b.nom, b); } else if (k == 10) b.bx = num(v); else if (k == 20) b.by = num(v); continue; }
            if (e == null) continue;
            if (e.crudo != null && k < 1000 && k != 5 && k != 330 && k != 100 && k != 8 && k != 6 && k != 2) e.crudo.add(new double[]{k, num(v)});
            boolean poly = e.tipo.equals("LWPOLYLINE") || e.tipo.equals("LEADER"), spl = e.tipo.equals("SPLINE");
            switch (k) {
                case 1: e.txt = e.txt + v; break;
                case 3: if (e.tipo.equals("MTEXT")) e.txt += v; else if (e.estilo.isEmpty()) e.estilo = v.trim(); break;
                case 2: if (e.nom.isEmpty()) e.nom = v.trim(); break;
                case 8: e.capa = v.trim(); break;
                case 10: if (poly || spl) e.ver(num(v)); else e.x = num(v); break;
                case 20: if (poly || spl) { if (e.nv > 0) e.v[e.nv - 2] = num(v); } else e.y = num(v); break;
                case 11: if (!spl) { e.x2 = num(v); e.con11 = true; } break;
                case 12: e.x3 = num(v); break;
                case 22: e.y3 = num(v); break;
                case 13: e.x4 = num(v); break;
                case 23: e.y4 = num(v); break;
                case 14: if (e.tipo.endsWith("DIMENSION")) e.dcol = num(v); break;
                case 24: if (e.tipo.endsWith("DIMENSION")) e.dfil = num(v); break;
                case 6: e.lt = v.trim(); break;
                case 60: e.invisible = num(v) == 1; break;
                case 72: e.h72 = (int) num(v); break;
                case 73: e.h73 = (int) num(v); break;
                case 74: e.h74 = (int) num(v); break;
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

    private static void meter(Plano p, Blo b, Ent e, Ent poli) {
        if (e.tipo.equals("VERTEX")) { if (poli != null && (e.band & (16 | 128)) == 0) { poli.ver(e.x); poli.v[poli.nv - 2] = e.y; poli.v[poli.nv - 1] = e.sy; } return; }
        if (e.tipo.equals("ATTRIB")) { if (b == null) p.atributos.add(e); return; }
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
        int pl = o.size() > 1 && !e.tipo.equals("CIRCLE") ? ++grupos : 0; for (Curva c : o) { c.capa = e.capa; c.grupo = g; c.poli = pl; c.lt = e.lt.isEmpty() ? null : e.lt; }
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
        t = t.replaceAll("\\\\P|\\\\X", "\n").replaceAll("\\\\[ACFHQTWfp][^;]*;", "").replaceAll("\\\\[LlOoKk]", "").replaceAll("[{}]", "").replaceAll("(?i)%%[uok]", "").replaceAll("(?i)%%d", "°").replaceAll("(?i)%%p", "±").replaceAll("(?i)%%c", "Ø").replaceAll("\\\\~", " ");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\\U\\+([0-9A-Fa-f]{4})").matcher(t); StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, java.util.regex.Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        return m.appendTail(b).toString().trim();
    }
}
