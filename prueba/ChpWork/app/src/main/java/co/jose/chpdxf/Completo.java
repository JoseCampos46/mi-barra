package co.jose.chpdxf;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** v1.3 · El plano tal cual: todas sus capas, colores, cotas, textos y achurados, listo para pintarlo. */
public final class Completo {
    /** La primera línea del DXF que sale como «Plano». */
    public static final String MARCA = "CHPCOMPLETO";
    public static final class Capa { public String nombre; public int color, cuantos; public boolean ve, imprime = true; double[] guiones; int peso; }
    /** Una ventana de la hoja: por ella se ve el dibujo del modelo. */
    public static final class Ventana { public double x, y, w, h, cx, cy, vh, giro; }

    public String nombre = "";
    public final List<Capa> capas = new ArrayList<>();
    public final List<Trazo> modelo = new ArrayList<>(), hoja = new ArrayList<>();
    public final List<Ventana> ventanas = new ArrayList<>();
    public final Set<String> faltan = new HashSet<>();   // lo que no se sabe pintar
    public boolean propio, marcado; private final Plano p; private final Map<String, Integer> num = new HashMap<>(); private int puestos;

    public static Completo leer(BufferedReader in, String nombre) throws IOException { Completo c = new Completo(Plano.leer(in)); c.nombre = nombre; c.armar(); return c; }
    /** Las piezas del mismo plano (perfiles, vidrios…), sin volver a leer el archivo. */
    public Montaje piezas() { return Lector.de(p, nombre); }

    /** Plano o matriz: un solo perfil cerrado es matriz; lo demás es plano. */
    public static boolean esMatriz(Montaje m) { return m.solo() && m.bloques.get(0).cerrado(); }

    /** Vacío, para armarlo a mano (el Plano de ChpWork). */
    public Completo(String nombre) { p = null; this.nombre = nombre; }
    public Capa nueva(String n, int color, boolean ve, boolean imprime) { Capa c = new Capa(); c.nombre = n; c.color = color; c.ve = ve; c.imprime = imprime; num.put(n.toUpperCase(Locale.ROOT), capas.size()); capas.add(c); return c; }
    /** Unidades que dice el archivo: 1 pulgadas, 4 mm, 5 cm, 6 metros. */
    public int unidades() { return p == null ? 4 : p.unidades; }

    private Suelto suelto(Plano.Ent e, Trazo t) { Suelto o = new Suelto(); o.capa = capas.get(t.capa).nombre; o.color = e.color == 256 && e.rgb < 0 ? 0 : t.color; o.guiones = t.guiones; o.grosor = t.grosor; return o; }
    /** Todo lo del plano, cosa por cosa, para poderlo corregir. */
    public List<Suelto> sueltos() {
        List<Suelto> l = new ArrayList<>(); int seg = 0; String[] nom = new String[0]; List<Plano.Ent> todas = new ArrayList<>(p.ents.isEmpty() ? p.papel : p.ents); todas.addAll(p.atr);
        for (Plano.Ent e : todas) {
            List<Trazo> o = new ArrayList<>(); puestos = 0; poner(e, M.nada(), o, 0, "0", 7, -1, 0); if (o.isEmpty()) continue; Trazo t = o.get(0); if (t.infinita) { faltan.add("líneas sin fin"); continue; }
            switch (e.tipo) {
                case "LINE": case "ARC": case "CIRCLE": case "LWPOLYLINE": case "POLYLINE": {
                    if (e.tipo.equals("CIRCLE")) { Suelto s = suelto(e, t); s.curva = Curva.arco(e.ext < 0 ? -e.x : e.x, e.y, e.r, 0, 2 * Math.PI); s.vuelta = true; l.add(s); break; }
                    List<Curva> q = Plano.tramos(e); if (q.size() > 1) seg++; for (Curva c : q) { Suelto s = suelto(e, t); s.curva = c; s.seguida = q.size() > 1 ? seg : 0; l.add(s); } break; }
                case "TEXT": case "ATTRIB": case "MTEXT": for (Trazo x : o) { Suelto s = suelto(e, x); s.letra = x; l.add(s); } break;
                default: {
                    if (nom.length != capas.size()) { nom = new String[capas.size()]; for (int i = 0; i < nom.length; i++) nom[i] = capas.get(i).nombre; }
                    Suelto s = suelto(e, t); s.capa = e.capa; s.color = 0; s.grosor = 0; s.guiones = null; Grupo g = new Grupo(); g.capas = nom; g.t.addAll(o); g.clase = e.tipo.contains("DIMENSION") ? Grupo.COTA : e.tipo.equals("HATCH") ? Grupo.ACHURADO : Grupo.BLOQUE;
                    g.nombre = g.clase == Grupo.COTA ? "Cota" : g.clase == Grupo.ACHURADO ? "Achurado" : e.tipo.equals("INSERT") ? e.nom.startsWith("*") || e.nom.isEmpty() ? "Bloque" : e.nom : e.tipo.contains("LEADER") ? "Flecha" : e.tipo.equals("ELLIPSE") ? "Elipse" : e.tipo.equals("SPLINE") ? "Curva" : e.tipo.equals("SOLID") ? "Relleno" : e.tipo.equals("ACAD_TABLE") ? "Tabla" : "Figura"; s.grupo = g; l.add(s); }
            }
        }
        return l;
    }

    Completo(Plano p) {
        this.p = p; for (String n : p.notas) { if (n.startsWith("CHPDXF|") || n.startsWith("CHPPIEZA|")) propio = true; if (n.startsWith(MARCA)) marcado = true; }
        for (Plano.Cap q : p.capas.values()) { Capa c = new Capa(); c.nombre = q.nom; c.color = q.rgb >= 0 ? 0xFF000000 | q.rgb : aci(Math.abs(q.color)); c.ve = q.color >= 0 && (q.band & 1) == 0; c.imprime = q.imprime; c.guiones = p.lineas.get(q.tl.toUpperCase(Locale.ROOT)); c.peso = q.peso; num.put(q.nom.toUpperCase(Locale.ROOT), capas.size()); capas.add(c); }
    }

    private int capa(String n) { Integer i = num.get(n.toUpperCase(Locale.ROOT)); if (i != null) return i; Capa c = new Capa(); c.nombre = n; c.color = 0xFFFFFFFF; c.ve = true; num.put(n.toUpperCase(Locale.ROOT), capas.size()); capas.add(c); return capas.size() - 1; }

    private void armar() {
        List<double[]> cs = new ArrayList<>(); for (Plano.Ent e : p.ents) { int n = modelo.size(); poner(e, M.nada(), modelo, 0, "0", 7, -1, 0); double[] b = {1e30, 1e30, -1e30, -1e30}; for (int i = n; i < modelo.size(); i++) if (ve(modelo.get(i))) modelo.get(i).caja(b); if (b[0] <= b[2]) cs.add(b); } principal = principal(cs); for (Plano.Ent e : p.atr) poner(e, M.nada(), modelo, 0, "0", 7, -1, 0); puestos = 0;
        for (Plano.Ent e : p.papel) { if (e.tipo.equals("VIEWPORT")) ventana(e); else poner(e, M.nada(), hoja, 0, "0", 7, -1, 0); }
        if (hoja.isEmpty()) ventanas.clear(); if (modelo.isEmpty() && !hoja.isEmpty()) { modelo.addAll(hoja); hoja.clear(); ventanas.clear(); }
        for (Trazo t : modelo) capas.get(t.capa).cuantos++; for (Trazo t : hoja) capas.get(t.capa).cuantos++;
    }

    private void ventana(Plano.Ent e) {
        Ventana v = new Ventana(); int id = 0, on = 1; for (int i = 0; i + 1 < e.crudo.size(); i += 2) { int k = (Integer) e.crudo.get(i); if (!(e.crudo.get(i + 1) instanceof Double)) continue; double d = (Double) e.crudo.get(i + 1); switch (k) { case 10: v.x = d; break; case 20: v.y = d; break; case 40: v.w = d; break; case 41: v.h = d; break; case 12: v.cx = d; break; case 22: v.cy = d; break; case 45: v.vh = d; break; case 51: v.giro = d; break; case 69: id = (int) d; break; case 68: on = (int) d; break; default: break; } }
        if (id != 1 && on != 0 && v.w > 0 && v.h > 0 && v.vh > 0) ventanas.add(v);
    }

    /** Donde está el dibujo de verdad, cuando hay alguna cosa suelta lejísimos que lo dejaría como un punto; si no, null. */
    private double[] principal; public boolean entero;
    public boolean hayLejos() { return principal != null; }
    public static double[] principal(List<double[]> l) {
        int n = l.size(); if (n < 8) return null; double[] x = new double[n], y = new double[n], r = new double[n], t = {1e30, 1e30, -1e30, -1e30}, k = t.clone(); for (int i = 0; i < n; i++) { double[] b = l.get(i); x[i] = (b[0] + b[2]) / 2; y[i] = (b[1] + b[3]) / 2; Anillo.meter(t, b[0], b[1]); Anillo.meter(t, b[2], b[3]); }
        java.util.Arrays.sort(x); java.util.Arrays.sort(y); double mx = x[n / 2], my = y[n / 2]; for (int i = 0; i < n; i++) { double[] b = l.get(i); r[i] = Math.hypot(Math.max(Math.abs(b[0] - mx), Math.abs(b[2] - mx)), Math.max(Math.abs(b[1] - my), Math.abs(b[3] - my))); } double[] q = r.clone(); java.util.Arrays.sort(q); int d = n; for (int i = n - 1; i > 0 && n - i <= Math.max(3, n / 100); i--) if (q[i] > 4 * q[i - 1]) d = i; if (d == n) return null; double lim = q[d - 1];   // solo unas pocas, y lejísimos de todas las demás
        for (int i = 0; i < n; i++) if (r[i] <= lim) { double[] b = l.get(i); Anillo.meter(k, b[0], b[1]); Anillo.meter(k, b[2], b[3]); } return Math.max(k[2] - k[0], k[3] - k[1]) * 6 < Math.max(t[2] - t[0], t[3] - t[1]) ? k : null;
    }

    /** La caja de lo que se ve (o de todo, si no se ve nada). */
    public double[] caja(boolean enHoja) {
        if (!enHoja && principal != null && !entero) return principal.clone();
        double[] b = {1e30, 1e30, -1e30, -1e30}; List<Trazo> l = enHoja ? hoja : modelo; for (Trazo t : l) if (ve(t)) t.caja(b); if (enHoja) for (Ventana v : ventanas) { Anillo.meter(b, v.x - v.w / 2, v.y - v.h / 2); Anillo.meter(b, v.x + v.w / 2, v.y + v.h / 2); }
        if (b[0] > b[2]) for (Trazo t : l) t.caja(b); return b[0] > b[2] ? new double[]{0, 0, 1, 1} : b;
    }
    public boolean ve(Trazo t) { return capas.get(t.capa).ve && (t.capa2 < 0 || capas.get(t.capa2).ve); }

    // ---------------- de entidades a trazos ----------------

    /** capaB, colB: los del bloque que la contiene (para «por bloque» y la capa 0). */
    void poner(Plano.Ent e, double[] m, List<Trazo> o, int hondo, String capaB, int colB, int cong, int nada) {
        if (e.invisible || hondo > 10 || puestos > 400000) return; String cn = hondo > 0 || !capaB.equals("0") ? e.capa.equals("0") ? capaB : e.capa : e.capa; int ci = capa(cn), col = e.rgb >= 0 ? 0xFF000000 | e.rgb : e.color == 256 ? capas.get(ci).color : e.color == 0 ? (colB & 0xFF000000) != 0 ? colB : aci(colB) : aci(Math.abs(e.color));
        int n0 = o.size();
        switch (e.tipo) {
            case "INSERT": case "DIMENSION": case "ARC_DIMENSION": case "ACAD_TABLE": case "LARGE_RADIAL_DIMENSION": {
                Plano.Blo b = p.bloques.get(e.nom); if (b == null) { if (e.tipo.equals("INSERT")) break; if (e.tipo.equals("DIMENSION") && (e.band & 7) <= 1) { for (Trazo t : Cotas.de(p, e, this)) o.add(t.mover(m)); break; } faltan.add("cotas sin dibujo"); break; }
                Plano.Cap q = p.capas.get(cn); int cg = cong >= 0 ? cong : q != null && (q.band & 1) != 0 ? ci : -1; boolean ins = e.tipo.equals("INSERT");
                for (int f = 0; f < (ins ? Math.min(e.fil, 200) : 1); f++) for (int c = 0; c < (ins ? Math.min(e.col, 200) : 1); c++) {
                    double[] k = ins ? M.por(m, p.matriz(e, c, f)) : e.tipo.equals("ACAD_TABLE") ? M.por(m, new double[]{1, 0, 0, 1, e.x - b.bx, e.y - b.by}) : m;
                    for (Plano.Ent x : b.e) if (!x.tipo.equals("ATTDEF")) poner(x, k, o, hondo + 1, cn, col, cg, 0); for (Plano.Ent x : b.atr) poner(x, k, o, hondo + 1, cn, col, cg, 0);
                }
                return; }
            case "TEXT": case "ATTRIB": if (e.tipo.equals("ATTRIB") && (e.band & 1) != 0) break; texto(e, o, m); break;
            case "MTEXT": mtexto(e, o, m); break;
            case "HATCH": try { Achure.de(e, m, o); } catch (RuntimeException x) { faltan.add("un achurado"); } break;
            case "SOLID": case "TRACE": { double[] q = cuatro(e); if (e.ext < 0) for (int i = 0; i < 8; i += 2) q[i] = -q[i]; o.add(Trazo.relleno(q[0], q[1], q[2], q[3], q[6], q[7], q[4], q[5]).mover(m)); break; }
            case "3DFACE": { double[] q = cuatro(e); Trazo t = Trazo.linea(q); t.cerrado = true; o.add(t.mover(m)); break; }
            case "POINT": { double h = 1e-3; o.add(Trazo.linea(e.x - h, e.y, e.x + h, e.y).mover(m)); break; }
            case "LEADER": { if (e.nv < 6) break; double[] q = new double[e.nv / 3 * 2]; for (int i = 0; i < q.length / 2; i++) { q[2 * i] = e.v[3 * i]; q[2 * i + 1] = e.v[3 * i + 1]; } o.add(Trazo.linea(q).mover(m)); if (e.fil != 0) punta(o, m, q[0], q[1], q[2], q[3], p.flecha * (p.escCota > 0 ? p.escCota : 1)); break; }
            case "MULTILEADER": case "MLEADER": guia(e, m, o); break;
            case "MLINE": multilinea(e, m, o); break;
            case "XLINE": case "RAY": { double l = 1e4; Trazo t = Trazo.linea(e.tipo.equals("RAY") ? e.x : e.x - e.x2 * l, e.tipo.equals("RAY") ? e.y : e.y - e.y2 * l, e.x + e.x2 * l, e.y + e.y2 * l); t.infinita = true; o.add(t.mover(m)); break; }
            case "POLYLINE": if ((e.band & 16) != 0 || (e.band & 64) != 0) { faltan.add("mallas 3D"); break; }
            case "LINE": case "CIRCLE": case "ARC": case "LWPOLYLINE": case "ELLIPSE": case "SPLINE": seguida(Plano.tramos(e), m, o, e.tipo.endsWith("POLYLINE") ? e.ancho : 0); break;
            case "VIEWPORT": case "ATTDEF": case "WIPEOUT": case "SEQEND": case "LIGHT": break;
            case "TOLERANCE": { Trazo t = Trazo.letrero(String.join(" ", renglones(e.txt)), e.x, e.y, 2.5, 0); t.ax = 0; o.add(t.mover(m)); break; }
            case "IMAGE": faltan.add("fotos pegadas"); break; case "OLE2FRAME": case "OLEFRAME": faltan.add("tablas pegadas de otro programa"); break;
            default: faltan.add("sólidos 3D"); break;
        }
        double[] g = e.tl.isEmpty() || e.tl.equalsIgnoreCase("BYLAYER") ? capas.get(ci).guiones : p.lineas.get(e.tl.toUpperCase(Locale.ROOT)); if (g != null && g.length < 2) g = null; if (g != null) { double k = p.lts * e.tls, s = 0; double[] z = new double[g.length]; for (int i = 0; i < g.length; i++) { z[i] = g[i] * k; s += Math.abs(z[i]); } g = s > 1e-9 ? z : null; }
        int pe = e.peso >= 0 ? e.peso : capas.get(ci).peso;
        for (int i = n0; i < o.size(); i++) { Trazo t = o.get(i); t.capa = ci; t.capa2 = cong; t.color = col; if (!t.lleno && t.txt == null && !e.tipo.equals("HATCH")) t.guiones = g; if (t.grosor == 0 && pe > 0) t.grosor = -pe; puestos++; }
    }

    private static double[] cuatro(Plano.Ent e) { double[] q = new double[8]; boolean c4 = false; for (int i = 0; i + 1 < e.crudo.size(); i += 2) { int k = (Integer) e.crudo.get(i); if (k >= 10 && k <= 13) { q[2 * (k - 10)] = (Double) e.crudo.get(i + 1); if (k == 13) c4 = true; } else if (k >= 20 && k <= 23) q[2 * (k - 20) + 1] = (Double) e.crudo.get(i + 1); } if (!c4) { q[6] = q[4]; q[7] = q[5]; } return q; }

    private static void seguida(List<Curva> l, double[] m, List<Trazo> o, double ancho) {
        List<double[]> t = new ArrayList<>(); int n = 0; double x = 1e300, y = 0; List<Curva> r = new ArrayList<>();
        for (Curva c : l) { if (!r.isEmpty() && Math.hypot(c.x1 - x, c.y1 - y) > 1e-6) { cerrar(r, m, o, ancho); r = new ArrayList<>(); } r.add(c); x = c.x2; y = c.y2; } if (!r.isEmpty()) cerrar(r, m, o, ancho);
    }
    private static void cerrar(List<Curva> l, double[] m, List<Trazo> o, double ancho) { Anillo a = new Anillo(); a.tramos.addAll(l); Trazo t = Trazo.linea(a.puntos()); int n = t.p.length; t.cerrado = n > 6 && Math.hypot(t.p[0] - t.p[n - 2], t.p[1] - t.p[n - 1]) < 1e-6; t.grosor = ancho; o.add(t.mover(m)); }

    private static void punta(List<Trazo> o, double[] m, double x, double y, double x2, double y2, double f) { double d = Math.hypot(x2 - x, y2 - y); if (d < 1e-9) return; double c = (x2 - x) / d, s = (y2 - y) / d, g = f / 6; o.add(Trazo.relleno(x, y, x + f * c - g * s, y + f * s + g * c, x + f * c + g * s, y + f * s - g * c).mover(m)); }

    // ---------------- letreros ----------------

    private void texto(Plano.Ent e, List<Trazo> o, double[] m) {
        String s = codigos(e.txt); if (s.trim().isEmpty() || e.r <= 0) return; Trazo t = Trazo.letrero(s, e.x, e.y, e.r, Math.toRadians(e.a1)); t.ax = 0; t.ay = 0; t.estira = e.sx > 0 ? e.sx : 1;
        if (e.h72 == 3 || e.h72 == 5) { double d = Math.hypot(e.x2 - e.x, e.y2 - e.y); if (d > 1e-9) { t.giro = Math.atan2(e.y2 - e.y, e.x2 - e.x); t.estira = 1; t.estira = d / Math.max(1e-9, t.ancho()); } }
        else if ((e.h72 != 0 || e.h73 != 0) && e.dirX) { t.x = e.x2; t.y = e.y2; t.ax = e.h72 == 1 || e.h72 == 4 ? 1 : e.h72 == 2 ? 2 : 0; t.ay = e.h72 == 4 ? 2 : e.h73; }
        if (e.ext < 0) { m = M.por(m, new double[]{-1, 0, 0, 1, 0, 0}); } o.add(t.mover(m));
    }

    private void mtexto(Plano.Ent e, List<Trazo> o, double[] m) {
        List<String> r = renglones(e.txt), l = new ArrayList<>(); double h = e.r > 0 ? e.r : 2.5; java.util.regex.Matcher q = java.util.regex.Pattern.compile("^\\{*\\\\H([0-9.]+)(x?);").matcher(e.txt); if (q.find()) { double z = Plano.num(q.group(1)); h = q.group(2).isEmpty() ? z : h * z; }
        double w = e.sx > 1 ? e.sx : e.sx != 1 && e.sx > 0 ? e.sx : 0; int cab = w > 0 ? (int) Math.max(3, Math.floor(w * 1.12 / (h * 0.78))) : 100000;
        for (String s : r) { while (s.length() > cab) { int i = s.lastIndexOf(' ', cab); if (i <= 0) i = s.indexOf(' ', cab); if (i <= 0) break; l.add(s.substring(0, i)); s = s.substring(i + 1); } l.add(s); }
        int at = e.fil < 1 || e.fil > 9 ? 1 : e.fil, ax = (at - 1) % 3, fi = (at - 1) / 3; double a = e.dirX && (e.x2 != 0 || e.y2 != 0) ? Math.atan2(e.y2, e.x2) : Math.toRadians(e.a1), paso = h * 5 / 3, todo = h + (l.size() - 1) * paso, y = fi == 0 ? 0 : fi == 1 ? todo / 2 : todo;
        for (int i = 0; i < l.size(); i++) { if (l.get(i).trim().isEmpty()) continue; double d = y - i * paso; Trazo t = Trazo.letrero(l.get(i), e.x - Math.sin(a) * d, e.y + Math.cos(a) * d, h, a); t.ax = ax; t.ay = 3; o.add(t.mover(m)); }
    }

    static String codigos(String t) {
        t = t.replaceAll("(?i)%%[uok]", "").replaceAll("(?i)%%d", "°").replaceAll("(?i)%%c", "Ø").replaceAll("(?i)%%p", "±").replaceAll("%%%", "%"); java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\\U\\+([0-9A-Fa-f]{4})").matcher(t); StringBuffer b = new StringBuffer(); while (m.find()) m.appendReplacement(b, java.util.regex.Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16)))); return m.appendTail(b).toString();
    }

    /** El texto de varios renglones, sin sus códigos de letra, color y tamaño. */
    static List<String> renglones(String t) {
        t = codigos(t); StringBuilder b = new StringBuilder(); List<String> l = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i); if (c == '{' || c == '}') continue; if (c == '^' && i + 1 < t.length()) { char q = t.charAt(++i); if (q == 'J') { l.add(b.toString()); b.setLength(0); } else if (q == 'I') b.append("  "); continue; } if (c != '\\' || i + 1 >= t.length()) { b.append(c); continue; }
            char q = t.charAt(++i); if (q == 'P' || q == 'X' || q == 'N') { l.add(b.toString()); b.setLength(0); } else if (q == '~') b.append(' '); else if (q == '\\' || q == '{' || q == '}') b.append(q);
            else if ("ACcFfHQTWp".indexOf(q) >= 0) { int f = t.indexOf(';', i); if (f < 0) break; i = f; } else if (q == 'S') { int f = t.indexOf(';', i); if (f < 0) break; String s = t.substring(i + 1, f); if (s.startsWith("+") || s.contains("^")) { s = s.replace("^", " "); b.append(' ').append(s.trim()); } else { if (b.length() > 0 && Character.isDigit(b.charAt(b.length() - 1))) b.append(' '); b.append(s.replace('#', '/')); } i = f; }
        }
        l.add(b.toString()); return l;
    }

    // ---------------- guías y líneas múltiples ----------------

    private void guia(Plano.Ent e, double[] m, List<Trazo> o) {
        String s = null; double x = 0, y = 0, h = 0, fx = 0, fy = 0, f = p.flecha * (p.escCota > 0 ? p.escCota : 1); boolean en = false, lin = false; List<Double> v = new ArrayList<>(); double[] pie = null; double dx = 0, dy = 0; List<double[]> ls = new ArrayList<>();
        for (int i = 0; i + 1 < e.crudo.size(); i += 2) {
            int k = (Integer) e.crudo.get(i); Object w = e.crudo.get(i + 1);
            if (k == 304) { String q = ((String) w).trim(); if (q.startsWith("LEADER_LINE")) { lin = true; v = new ArrayList<>(); } else if (s == null) s = (String) w; continue; }
            if (k == 305) { if (lin) { double[] q = new double[v.size()]; for (int j = 0; j < q.length; j++) q[j] = v.get(j); if (q.length >= 2) ls.add(q); } lin = false; continue; } if (k == 302) { en = true; continue; } if (k == 303 || k == 301) { en = false; continue; }
            if (!(w instanceof Double)) continue; double d = (Double) w; if (lin) { if (k == 10 || k == 20) v.add(d); continue; } if (en) { if (k == 10) { pie = new double[]{d, 0}; } else if (k == 20 && pie != null) pie[1] = d; else if (k == 11) dx = d; else if (k == 21) dy = d; else if (k == 40) fx = d; continue; }
            if (k == 12 && h > 0 && x == 0) x = d; else if (k == 22 && y == 0) y = d; else if (k == 41 && h == 0) h = d; else if (k == 140 && h > 0) f = f > 0 ? f : d;
        }
        for (double[] q : ls) { double[] z = pie == null ? q : java.util.Arrays.copyOf(q, q.length + 2); if (pie != null) { z[q.length] = pie[0]; z[q.length + 1] = pie[1]; } if (z.length >= 4) { o.add(Trazo.linea(z).mover(m)); punta(o, m, z[0], z[1], z[2], z[3], h > 0 ? h : f); } }
        if (pie != null && fx > 0) o.add(Trazo.linea(pie[0], pie[1], pie[0] + dx * fx, pie[1] + dy * fx).mover(m));
        if (s != null && h > 0) { List<String> r = renglones(s); for (int i = 0; i < r.size(); i++) if (!r.get(i).trim().isEmpty()) { Trazo t = Trazo.letrero(r.get(i), x, y - i * h * 5 / 3, h, 0); t.ax = 0; t.ay = 3; o.add(t.mover(m)); } }
    }

    private static void multilinea(Plano.Ent e, double[] m, List<Trazo> o) {
        List<List<Double>> l = new ArrayList<>(); double x = 0, y = 0, mx = 0, my = 0; int el = -1; boolean falta = false;
        for (int i = 0; i + 1 < e.crudo.size(); i += 2) { int k = (Integer) e.crudo.get(i); if (!(e.crudo.get(i + 1) instanceof Double)) continue; double d = (Double) e.crudo.get(i + 1);
            if (k == 11) { x = d; el = -1; } else if (k == 21) y = d; else if (k == 13) mx = d; else if (k == 23) my = d; else if (k == 74) { el++; falta = d > 0; } else if (k == 41 && falta) { falta = false; while (l.size() <= el) l.add(new ArrayList<>()); l.get(el).add(x + mx * d); l.get(el).add(y + my * d); } }
        for (List<Double> q : l) { double[] z = new double[q.size()]; for (int i = 0; i < z.length; i++) z[i] = q.get(i); if (z.length < 4) continue; Trazo t = Trazo.linea(z); t.cerrado = (e.fil & 2) != 0; o.add(t.mover(m)); }
    }

    // ---------------- colores ----------------

    /** El color de AutoCAD por su número, tal como es (el 7 es blanco). */
    public static int aci(int i) {
        if (i == 0 || i == 7 || i > 254 || i < 0) return 0xFFFFFFFF; if (i < 7) return 0xFF000000 | new int[]{0xFF0000, 0xFFFF00, 0x00FF00, 0x00FFFF, 0x0000FF, 0xFF00FF}[i - 1]; if (i == 8) return 0xFF808080; if (i == 9) return 0xFFC0C0C0; if (i >= 250) return 0xFF000000 | new int[]{0x33, 0x50, 0x69, 0x82, 0xBE}[i - 250] * 0x010101;
        double h = (i / 10 - 1) * 15 / 60.0, v = new double[]{1, 0.74, 0.6, 0.45, 0.3}[i % 10 / 2], s = i % 2 == 0 ? 1 : 0.5, f = h - Math.floor(h), a = v * (1 - s), b = v * (1 - s * f), c = v * (1 - s * (1 - f)); double[][] q = {{v, c, a}, {b, v, a}, {a, v, c}, {a, b, v}, {c, a, v}, {v, a, b}}; double[] k = q[(int) h % 6];
        return 0xFF000000 | (int) (k[0] * 255) << 16 | (int) (k[1] * 255) << 8 | (int) (k[2] * 255);
    }
    /** El número de AutoCAD más parecido a ese color. */
    public static int numero(int c) { int m = 7; long d = Long.MAX_VALUE; for (int i = 1; i < 255; i++) { int q = aci(i); long x = (q >> 16 & 255) - (c >> 16 & 255), y = (q >> 8 & 255) - (c >> 8 & 255), z = (q & 255) - (c & 255), w = x * x + y * y + z * z; if (w < d) { d = w; m = i; } } return m; }
    static final String[] NOMBRES = {"Rojo", "Amarillo", "Verde", "Cian", "Azul", "Magenta", "Blanco", "Gris oscuro", "Gris"};
    public static String nombreColor(int c) { int n = numero(c); return n <= 9 ? aci(n) == c ? NOMBRES[n - 1] : NOMBRES[n - 1] + " parecido" : "Color " + n; }
    /** Cómo se ve ese color: en fondo claro se oscurecen los claros, y en fondo oscuro se aclaran los oscuros. */
    public static int tono(int c, boolean oscuro) {
        if (!oscuro) return legible(c); int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; double l = 0.3 * r + 0.59 * g + 0.11 * b; if (l < 8) return 0xFFFFFFFF; if (l >= 95) return 0xFF000000 | c; double t = Math.min(0.55, (95 - l) / (255 - l)); return 0xFF000000 | (int) (r + (255 - r) * t) << 16 | (int) (g + (255 - g) * t) << 8 | (int) (b + (255 - b) * t);
    }
    public static boolean oscuro(int fondo) { return 0.3 * (fondo >> 16 & 255) + 0.59 * (fondo >> 8 & 255) + 0.11 * (fondo & 255) < 128; }
    /** Amarillos, cianes y claros se oscurecen: en blanco no se verían. */
    static int legible(int c) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; if (r == 255 && g == 255 && b == 255) return 0xFF000000; double l = 0.3 * r + 0.59 * g + 0.11 * b, f = l > 125 ? 125 / l : 1; return 0xFF000000 | (int) (r * f) << 16 | (int) (g * f) << 8 | (int) (b * f); }
}
