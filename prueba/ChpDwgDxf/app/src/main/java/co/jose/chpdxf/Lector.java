package co.jose.chpdxf;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Entiende un plano: separa los perfiles y accesorios (cada uno un bloque con nombre),
 * y deja por fuera cotas, textos, flechas, achurados viejos, marco y rótulo.
 */
public final class Lector {
    private Plano p;
    private final Montaje m = new Montaje();
    private final Map<String, Bloque> hechos = new HashMap<>();
    private final List<Object[]> cabezas = new ArrayList<>();   // {Bloque cabeza, matriz}
    private final List<Curva> sueltas = new ArrayList<>();
    private final Map<String, String[]> notas = new HashMap<>();
    private final List<String[]> letreros = new ArrayList<>();  // {texto}
    private final List<double[]> puntas = new ArrayList<>();    // punta de la flecha de cada letrero (o null)
    private boolean propio, todoSeVe;

    public static Montaje leer(String dxf, String nombre) throws IOException { return leer(new BufferedReader(new StringReader(dxf)), nombre); }

    public static Montaje leer(BufferedReader in, String nombre) throws IOException {
        Lector l = new Lector(); l.p = Plano.leer(in); l.m.nombre = nombre; l.armar(); if (!l.m.piezas.isEmpty() || l.m.taller != null) return l.m;
        Lector o = new Lector(); o.p = l.p; o.todoSeVe = true; o.m.nombre = nombre; o.armar(); return o.m.piezas.isEmpty() ? l.m : o.m;   // los layers apagados solo se miran si no quedó nada
    }

    /** v1.3 · Plano de taller: todo lo que se ve, sin basura. */
    public static Montaje taller(BufferedReader in, String nombre) throws IOException {
        Lector l = new Lector(); l.p = Plano.leer(in); l.m.nombre = nombre; Taller.armar(l.p, l, l.m, false); l.cerrarTaller(); return l.m;
    }
    private void cerrarTaller() {
        Map<Bloque, Boolean> ya = new java.util.LinkedHashMap<>(); for (Pieza q : m.piezas) ya.put(q.b, true); m.bloques.addAll(ya.keySet()); Set<String> n = new HashSet<>(); int k = 0;
        for (Bloque b : m.bloques) { if (b.nombre.startsWith("Pieza ")) { do b.nombre = "Pieza " + (++k); while (!n.add(b.nombre)); } else n.add(b.nombre); }
    }
    private boolean seVe(Plano.Ent e, String en) { return todoSeVe || (!e.invisible && p.seVe(en != null && e.capa.equals("0") ? en : e.capa));
    }

    // ---------------- capas que no son piezas ----------------

    private static boolean basura(String capa) {
        String c = capa.toUpperCase(Locale.ROOT);
        return c.matches(".*(COTA|DIMEN|TEXT|LETR|FORMATO|MARGEN|MARCO|DEFPOINT|ROTUL|TITLE|VIEWPORT|VENTANA_|ACHUR|HATCH|RELLENO|RAYAD|EJES?$|^EJE|AXIS|CENTER).*") || c.equals("DIM") || c.startsWith("DIM_");
    }
    private static boolean oculta(String capa) { return capa.toUpperCase(Locale.ROOT).matches(".*(OCULT|HIDDEN|DASH|PUNTEAD).*"); }

    // ---------------- armado ----------------
    private int colorPropio;

    private void armar() {
        m.pulgadas = p.unidades == 1 || (p.unidades == 0 && p.metrico == 0);
        for (String n : p.notas) if (n.startsWith("CHPDXF|")) { propio = true; String[] q = n.split("\\|", -1); if (q.length >= 12) notas.put(q[1], q); }
        for (String n : p.notas) if (n.startsWith("CHPPIEZA|")) { unaPieza(n.split("\\|", -1)); if (!m.piezas.isEmpty()) return; }
        if (propio) m.pulgadas = false;
        int color = 0; boolean taller = false; Map<String, String> dudas = new HashMap<>(); for (String n : p.notas) { if (n.startsWith("CHPCOLOR|")) color = ent(n.substring(9)); if (n.startsWith("CHPTALLER|")) taller = true; if (n.startsWith("CHPDUDA|")) { String[] q = n.split("\\|", -1); if (q.length > 2) dudas.put(q[1], q[2]); } }
        if (taller) { propio = true; Taller.armar(p, this, m, true); for (Pieza q : m.piezas) if (!m.bloques.contains(q.b)) m.bloques.add(q.b); }
        for (Map.Entry<String, String> d : dudas.entrySet()) if (p.bloques.containsKey(d.getKey())) { Bloque b = bloque(p.bloques.get(d.getKey())); if (b != null) b.duda = d.getValue(); }
        if (taller) return; colorPropio = color;
        letreros();
        recorrer(p.ents, M.nada(), 0);
        if (!propio) { tornillos(); sueltas(); vidriosDobles(); nombres(); }
        else for (Curva c : sueltas) m.fondo.add(c);
        if (m.piezas.size() == 1) {
            Bloque b = m.piezas.get(0).b;
            if (!propio && !m.nombre.isEmpty() && (b.nombre.startsWith("Pieza ") || p.ents.size() <= 3)) b.nombre = m.nombre;
            if (!propio && b.tipo == Bloque.OTRO) b.tipo = porNombre(b.nombre);
        }
        if (colorPropio > 0) for (Pieza q : m.piezas) if (q.b.tipo == Bloque.PERFIL) q.color = colorPropio;
        Collections.sort(m.piezas, (a, b) -> Montaje.orden(a.b) - Montaje.orden(b.b));
        for (Pieza q : m.piezas) if (!m.bloques.contains(q.b)) m.bloques.add(q.b);
        for (Bloque b : m.bloques) {
            if (b.revisar) m.avisos.add(b.nombre + ": el plano no trae el largo del tornillo; quedó de " + Montaje.num(b.largo) + " mm");
            if (!b.cerrado() && b.tipo == Bloque.PERFIL) m.avisos.add(b.nombre + ": el contorno no cierra");
        }
    }

    /** Un perfil que ya salió de ChpDwgDxf: todo lo que trae es una sola pieza. */
    private void unaPieza(String[] n) {
        if (n.length < 4) return;
        Bloque b = new Bloque(); b.nombre = n[1]; b.funcion = n[2]; b.tipo = ent(n[3]); List<Curva> l = new ArrayList<>();
        for (Plano.Ent e : p.ents) l.addAll(Plano.tramos(e));
        for (Anillo a : anillos(l)) if (a.cerrado) b.anillos.add(a);
        if (b.anillos.isEmpty()) return;
        Collections.sort(b.anillos, (x, y) -> Double.compare(y.area(), x.area()));
        m.pulgadas = false; Pieza z = new Pieza(b, M.nada()); if (n.length > 4) { z.color = Math.max(0, Math.min(7, ent(n[4]))); z.solido = true; } m.piezas.add(z); m.bloques.add(b);
    }

    private void letreros() {
        List<Plano.Ent> t = new ArrayList<>(), f = new ArrayList<>();
        for (Plano.Ent e : p.ents) { if (e.tipo.equals("MTEXT") || e.tipo.equals("TEXT")) t.add(e); else if (e.tipo.equals("LEADER") && e.nv >= 6) f.add(e); }
        for (Plano.Ent e : t) {
            String s = Plano.limpio(e.txt); if (s.isEmpty()) continue;
            double d = 1e30; double[] q = null;
            for (Plano.Ent g : f) { double a = Math.hypot(g.v[g.nv - 3] - e.x, g.v[g.nv - 2] - e.y); if (a < d) { d = a; q = new double[]{g.v[0], g.v[1], a}; } }
            letreros.add(new String[]{s}); puntas.add(q != null && d < Math.max(12, e.r * 6) ? q : null);
        }
    }

    private void recorrer(List<Plano.Ent> l, double[] mat, int hondo) {
        if (hondo > 8) return;
        for (Plano.Ent e : l) {
            if (!seVe(e, null)) continue;
            if (e.tipo.equals("INSERT")) {
                Plano.Blo b = p.bloques.get(e.nom);
                if (b == null || rotulo(b) || e.nom.toUpperCase(Locale.ROOT).startsWith("*D") || e.nom.toUpperCase(Locale.ROOT).startsWith("*X")) continue;
                boolean grupo = false; for (Plano.Ent x : b.e) if (x.tipo.equals("INSERT") && p.bloques.containsKey(x.nom)) { grupo = true; break; }
                for (int f = 0; f < Math.min(e.fil, 60); f++) for (int c = 0; c < Math.min(e.col, 60); c++) {
                    double[] q = M.por(mat, p.matriz(e, c, f));
                    if (grupo) { recorrer(b.e, q, hondo + 1); continue; }
                    Bloque o = bloque(b);
                    if (o != null) { if (o.cuerpo == -2) cabezas.add(new Object[]{o, q}); else m.piezas.add(new Pieza(o, q)); }
                    else if (!basura(e.capa)) for (Plano.Ent x : b.e) if (!basura(x.capa)) for (Curva k : Plano.tramos(x)) sueltas.addAll(k.mover(q));
                }
            } else if (!basura(e.capa)) for (Curva k : Plano.tramos(e)) sueltas.addAll(k.mover(mat));
        }
    }

    /** Marco con rótulo, burbujas de detalle y demás cosas con letreros por dentro. */
    boolean rotulo(Plano.Blo b) {
        if (propio) return false;
        if (b.nom.toUpperCase(Locale.ROOT).matches("(FORM|FORMATO|MARCO|ROTULO|TITLE|MARGEN|CAJETIN).*")) return true;
        if (b.textos + b.atributos >= 6) { for (Plano.Ent e : b.e) if (e.tipo.endsWith("POLYLINE") && (e.band & 1) != 0 && e.nv > 24 && !basura(e.capa)) return false; return true; }
        if (b.atributos > 0) { for (Plano.Ent e : b.e) if (e.tipo.endsWith("POLYLINE") || e.tipo.equals("INSERT")) return false; return true; }
        return false;
    }

    // ---------------- un bloque del plano → una pieza ----------------

    Bloque bloque(Plano.Blo b) {
        if (hechos.containsKey(b.nom)) return hechos.get(b.nom);
        Bloque o = new Bloque(); o.nombre = b.nom.startsWith("*") ? "Pieza " + b.nom.substring(1) : b.nom.replaceAll("^A\\$C", "Pieza ");
        String[] n = notas.get(b.nom);
        List<Curva> buenas = new ArrayList<>(); double[] eje = null;
        for (Plano.Ent e : b.e) {
            if (!propio && !seVe(e, null)) continue;
            if (!propio && basura(e.capa)) { if (e.tipo.equals("LINE")) eje = new double[]{e.x, e.y, e.x2, e.y2}; continue; }
            for (Curva c : Plano.tramos(e)) if (propio && c.capa.equals("ROSCAS")) o.marcas.add(c); else if (!propio || !c.capa.equals("RAYITAS")) buenas.add(c);
        }
        List<Anillo> abiertas = new ArrayList<>();
        for (Anillo a : anillos(buenas)) if (a.cerrado && a.area() > 0.05) o.anillos.add(a); else abiertas.add(a);
        if (o.anillos.isEmpty()) {   // no cerró: segundo intento con las puntas a medio milímetro
            for (Anillo a : Anillo.unir(buenas, 0.5)) if (a.cerrado && a.area() > 0.05) o.anillos.add(a);
            if (o.anillos.isEmpty()) { hechos.put(b.nom, null); return null; }
        }
        Collections.sort(o.anillos, (x, y) -> Double.compare(y.area(), x.area()));
        if (n != null) {
            o.nombre = n[2]; o.funcion = n[3]; o.tipo = ent(n[4]); o.revisar = n[5].equals("1"); o.largo = Plano.num(n[6]); o.grueso = Plano.num(n[7]);
            o.cabX = Plano.num(n[8]); o.cabY = Plano.num(n[9]); o.dirX = Plano.num(n[10]); o.dirY = Plano.num(n[11]);
            if (o.tipo == Bloque.TORNILLO && o.largo > 0) for (int i = 0; i < o.anillos.size(); i++) if (o.anillos.get(i).capa.equals("TORNILLOS_CUERPO")) o.cuerpo = i;
        } else clasificar(o, b, abiertas, eje);
        hechos.put(b.nom, o); return o;
    }

    static List<Anillo> anillos(List<Curva> l) {
        Map<String, List<Curva>> g = new java.util.LinkedHashMap<>(); List<Anillo> o = new ArrayList<>(); for (Curva c : l) if (c.vuelta()) { Anillo a = new Anillo(); a.capa = c.capa; a.cerrado = true; a.tramos.add(c); o.add(a); } else g.computeIfAbsent(c.capa + "|" + c.grupo, k -> new ArrayList<>()).add(c);
        for (List<Curva> c : g.values()) o.addAll(Anillo.unir(c, 0.02));
        return o;
    }

    static int ent(String s) { return (int) Plano.num(s); }

    static int porNombre(String n) {
        n = sinTildes(n).toUpperCase(Locale.ROOT);
        if (n.matches(".*(CHAZO|TACO|ANCLA).*")) return Bloque.CHAZO;
        if (n.matches(".*(REMACHE|RIVET|POP).*")) return Bloque.REMACHE;
        if (n.matches(".*(TUERCA|ARANDELA|\\bNUT\\b).*")) return Bloque.TUERCA;
        if (n.matches(".*(TORNILLO|SCREW|PERNO|BOLT).*")) return Bloque.TORNILLO;
        if (n.matches(".*(EMPAQUE|CAUCHO|FELPA|GASKET|CALZO|BURLETE|SILICONA).*") || n.matches("E-?\\d.*")) return Bloque.EMPAQUE;
        if (n.matches(".*(VIDRIO|CRISTAL|GLASS).*") || n.matches("V-?\\d{1,2}(\\+\\d+)?")) return Bloque.VIDRIO;
        if (n.matches(".*(MADERA|TABLERO|MDF|TRIPLEX|WOOD).*")) return Bloque.MADERA;
        return Bloque.PERFIL;
    }

    private void clasificar(Bloque o, Plano.Blo b, List<Anillo> abiertas, double[] eje) {
        double[] c = o.caja(); double w = c[2] - c[0], h = c[3] - c[1], g = Math.max(w, h); Anillo f = o.anillos.get(0);
        o.tipo = porNombre(o.nombre);
        // líneas de adentro: rayitas del vidrio, cruz del calzo, ranura del tornillo
        int paralelas = 0; double[] r = f.rectangulo(); List<Curva> dentro = new ArrayList<>();
        for (Anillo a : abiertas) for (Curva k : a.tramos) { dentro.add(k); if (r != null && !k.arco() && Math.abs(Math.sin(Math.atan2(k.y2 - k.y1, k.x2 - k.x1) - r[2])) < 0.01 && k.largo() > r[3] * 0.8) paralelas++; }
        if (o.tipo == Bloque.PERFIL && r != null && (paralelas >= 2 || o.nombre.toUpperCase(Locale.ROOT).matches("V-?\\d{1,2}"))) o.tipo = Bloque.VIDRIO;
        if (o.tipo == Bloque.PERFIL && g <= 26) {
            boolean cruz = false; for (Anillo a : o.anillos) if (a != f && redondo(f)) cruz = true;
            if (redondo(f) && cruz) { o.tipo = Bloque.TORNILLO; o.funcion = "Tornillo de frente"; }
            else if (cabeza(o, f, eje)) { o.tipo = Bloque.TORNILLO; o.funcion = "Tornillo Phillips"; }
            else if (b.achurado && g <= 16) o.tipo = Bloque.EMPAQUE;
        } else if (o.tipo == Bloque.TORNILLO && g <= 26) cabeza(o, f, eje);
        if (o.tipo == Bloque.EMPAQUE && o.funcion.isEmpty()) {
            int inc = 0; for (Curva k : dentro) if (!k.arco() && Math.abs(k.x2 - k.x1) > 0.3 && Math.abs(k.y2 - k.y1) > 0.3) inc++;
            o.funcion = inc >= 2 || sinTildes(o.nombre).toUpperCase(Locale.ROOT).contains("CALZO") ? "Calzo" : "Empaque";
        }
        if (o.tipo == Bloque.TORNILLO || o.tipo == Bloque.REMACHE || o.tipo == Bloque.TUERCA) o.marcas.addAll(dentro);
    }

    static boolean redondo(Anillo a) {
        double cx = 0, cy = 0, R = 0; for (Curva k : a.tramos) { if (!k.arco()) return false; if (R > 0 && (Math.abs(k.r - R) > 0.01 || Math.hypot(k.cx - cx, k.cy - cy) > 0.01)) return false; cx = k.cx; cy = k.cy; R = k.r; } return R > 0;
    }

    /** ¿Es una cabeza de tornillo vista de lado? Asiento derecho a todo lo ancho y el resto redondeado hacia un solo lado. */
    private static boolean cabeza(Bloque o, Anillo f, double[] eje) {
        Curva base = null; boolean arco = false;
        for (Curva k : f.tramos) if (k.arco()) arco = true; else if (base == null || k.largo() > base.largo()) base = k;
        if (base == null) return false; double L = base.largo();
        if (L < 4 || L > 25) return false;
        double ux = (base.x2 - base.x1) / L, uy = (base.y2 - base.y1) / L, mx = (base.x1 + base.x2) / 2, my = (base.y1 + base.y2) / 2, arr = 0, aba = 0, lado = 0;
        double[] q = f.puntos();
        for (int i = 0; i < q.length; i += 2) { double dx = q[i] - mx, dy = q[i + 1] - my, v = -dx * uy + dy * ux; arr = Math.max(arr, v); aba = Math.min(aba, v); lado = Math.max(lado, Math.abs(dx * ux + dy * uy)); }
        if (Math.min(arr, -aba) > 0.05 || lado > L * 0.53) return false;
        double alto = Math.max(arr, -aba); if (alto < L * 0.12 || alto > L * 0.85 || !(arco || eje != null)) return false;
        double s = arr > -aba ? -1 : 1;   // el cuerpo sale para el lado contrario de la cabeza
        o.cabX = mx; o.cabY = my; o.dirX = -uy * s; o.dirY = ux * s; o.grueso = L; o.cuerpo = -2;
        return true;
    }

    // ---------------- tornillos: buscarle el cuerpo a cada cabeza ----------------

    private void tornillos() {
        Map<String, Bloque> var = new HashMap<>(); Map<String, Bloque> chazos = new HashMap<>(); Set<Curva> usadas = new HashSet<>();
        for (Object[] t : cabezas) {
            Bloque cab = (Bloque) t[0]; double[] q = (double[]) t[1], inv = M.alReves(q); double ancho = cab.grueso, L = 0, D = 0;
            // las líneas sueltas, vistas desde el tornillo: u a lo largo, v de lado
            List<double[]> uv = new ArrayList<>(); List<Curva> cual = new ArrayList<>();
            for (Curva c : sueltas) {
                double[] a = local(cab, inv, c.x1, c.y1), b = local(cab, inv, c.x2, c.y2);
                if (Math.min(a[0], b[0]) < -1 || Math.max(a[0], b[0]) > 160 || Math.max(Math.abs(a[1]), Math.abs(b[1])) > ancho * 0.8) continue;
                uv.add(new double[]{Math.min(a[0], b[0]), Math.max(a[0], b[0]), a[1], b[1]}); cual.add(c);
            }
            for (double[] a : uv) for (double[] b : uv) {
                if (a[2] < ancho * 0.1 || Math.abs(a[2] - a[3]) > 0.05 || Math.abs(b[2] - b[3]) > 0.05 || Math.abs(a[2] + b[2]) > 0.2 || a[0] > 3 || b[0] > 3 || a[2] > ancho * 0.48) continue;
                double l = Math.max(a[1], b[1]); if (l > L && l > 4) { L = l; D = a[2] - b[2]; }
            }
            boolean rev = L == 0; if (rev) { L = 13; D = ancho * 0.45; }
            L = Math.round(L * 10) / 10.0; D = Math.round(D * 10) / 10.0; double[] ch = null;
            if (!rev) {
                double u0 = 1e30, u1 = -1e30, v1 = 0, v2 = 0;
                for (int i = 0; i < uv.size(); i++) { double[] a = uv.get(i); double mx = Math.max(a[2], a[3]), mn = Math.min(a[2], a[3]);
                    if (a[1] > L + 2) continue;
                    if (a[0] < -0.5 && a[1] > 1) continue;
                    if ((mx > D / 2 + 0.3 || mn < -D / 2 - 0.3) && a[0] > 1) { u0 = Math.min(u0, a[0]); u1 = Math.max(u1, a[1]); v1 = Math.max(v1, mx); v2 = Math.min(v2, mn); usadas.add(cual.get(i)); }
                    else if (mx <= D / 2 + 0.3 && mn >= -D / 2 - 0.3) usadas.add(cual.get(i)); }
                if (u1 - u0 > 6 && v1 > 0 && v2 < 0 && Math.abs(v1 + v2) < 0.6) ch = new double[]{Math.round(u0 * 10) / 10.0, Math.round(Math.min(u1, L) * 10) / 10.0, Math.round((v1 - v2) * 10) / 10.0};
            }
            String k = cab.nombre + "/" + L; Bloque b = var.get(k);
            if (b == null) {
                b = new Bloque(); b.nombre = cab.nombre; for (Bloque x : var.values()) if (x.nombre.equals(cab.nombre)) { b.nombre = cab.nombre + "-" + (int) Math.round(L); break; }
                b.funcion = cab.funcion.isEmpty() ? "Tornillo" : cab.funcion; b.tipo = Bloque.TORNILLO; b.anillos.addAll(cab.anillos); List<Curva> ran = new ArrayList<>(cab.marcas);
                b.cabX = cab.cabX; b.cabY = cab.cabY; b.dirX = cab.dirX; b.dirY = cab.dirY; b.revisar = rev; b.ponerCuerpo(L, D); b.marcas.addAll(ran); var.put(k, b);
            }
            m.piezas.add(new Pieza(b, q));
            if (ch != null) {
                String kc = ch[0] + "/" + ch[1] + "/" + ch[2]; Bloque z = chazos.get(kc);
                if (z == null) for (Bloque y : chazos.values()) { double[] w = y.caja(); if (Math.abs(w[2] - ch[1] + ch[0]) < 0.35 && Math.abs(w[3] - ch[2]) < 0.35) { z = y; break; } }
                if (z == null) { z = new Bloque(); z.nombre = "Chazo" + (chazos.isEmpty() ? "" : " " + (chazos.size() + 1)); z.tipo = Bloque.CHAZO; z.anillos.add(rect(0, 0, ch[1] - ch[0], ch[2])); chazos.put(kc, z); }
                double x = cab.cabX + cab.dirX * ch[0], y = cab.cabY + cab.dirY * ch[0];
                m.piezas.add(new Pieza(z, M.por(q, M.por(M.giro(Math.atan2(cab.dirY, cab.dirX), x, y), new double[]{1, 0, 0, 1, 0, -ch[2] / 2}))));
            }
        }
        sueltas.removeAll(usadas);
    }

    private static double[] local(Bloque b, double[] inv, double x, double y) {
        double X = M.x(inv, x, y) - b.cabX, Y = M.y(inv, x, y) - b.cabY; return new double[]{X * b.dirX + Y * b.dirY, -X * b.dirY + Y * b.dirX};
    }

    static Anillo rect(double x, double y, double w, double h) {
        Anillo a = new Anillo(); a.cerrado = true; a.tramos.add(Curva.recta(x, y, x + w, y)); a.tramos.add(Curva.recta(x + w, y, x + w, y + h)); a.tramos.add(Curva.recta(x + w, y + h, x, y + h)); a.tramos.add(Curva.recta(x, y + h, x, y)); return a;
    }

    // ---------------- lo que viene suelto, sin bloque ----------------

    private void sueltas() {
        List<Anillo> cer = new ArrayList<>(), abi = new ArrayList<>(); List<Curva> vis = new ArrayList<>();
        for (Curva c : sueltas) if (oculta(c.capa)) m.fondo.add(c); else vis.add(c);
        for (Anillo a : anillos(vis)) if (a.cerrado && a.area() > 0.5) cer.add(a); else abi.add(a);
        if (cer.isEmpty() && m.piezas.isEmpty() && !vis.isEmpty()) {
            abi.clear(); for (Anillo a : Anillo.unir(vis, 0.5)) if (a.cerrado && a.area() > 0.5) cer.add(a); else abi.add(a);
        }
        Collections.sort(cer, (x, y) -> Double.compare(y.area(), x.area()));
        // el marco de la hoja: un rectángulo grande con casi todo adentro
        double[] todo = m.piezas.isEmpty() ? Anillo.caja(cer) : m.caja();
        for (int i = cer.size() - 1; i >= 0; i--) { Anillo a = cer.get(i); double[] r = a.rectangulo(); if (r == null || cer.size() + m.piezas.size() < 3) continue; int d = 0, n = 0;
            for (Anillo b : cer) if (b != a) { n++; double[] q = b.puntos(); if (a.adentro(q[0], q[1])) d++; }
            for (Pieza z : m.piezas) { n++; double[] c = z.caja(); if (a.adentro((c[0] + c[2]) / 2, (c[1] + c[3]) / 2)) d++; }
            if (n >= 2 && d > n * 0.6 && r[3] > 150 && r[3] >= 0.9 * Math.max(todo[2] - todo[0], todo[3] - todo[1])) cer.remove(i); }
        int[] hondo = new int[cer.size()]; int[] papa = new int[cer.size()];
        for (int i = 0; i < cer.size(); i++) { papa[i] = -1; double[] q = cer.get(i).puntos(); for (int j = 0; j < i; j++) if (cer.get(j).adentro(q[0], q[1]) && cer.get(j).adentro(q[2], q[3])) { hondo[i]++; papa[i] = j; } }
        int num = 0; List<Curva> fuera = new ArrayList<>(); for (Anillo a : abi) fuera.addAll(a.tramos);
        for (int i = 0; i < cer.size(); i++) {
            if (hondo[i] % 2 != 0) continue;
            Anillo a = cer.get(i); List<Anillo> g = new ArrayList<>(); g.add(a); for (int j = i + 1; j < cer.size(); j++) if (papa[j] == i && hondo[j] == hondo[i] + 1) g.add(cer.get(j));
            double[] r = g.size() == 1 ? a.rectangulo() : null; int par = 0, inclinadas = 0;
            for (int j = fuera.size() - 1; j >= 0; j--) { Curva k = fuera.get(j); double x = (k.x1 + k.x2) / 2, y = (k.y1 + k.y2) / 2;
                if (!a.adentro(x, y) || !cercaOAdentro(a, k.x1, k.y1) || !cercaOAdentro(a, k.x2, k.y2)) continue;
                if (r != null && !k.arco() && Math.abs(Math.sin(Math.atan2(k.y2 - k.y1, k.x2 - k.x1) - r[2])) < 0.01 && k.largo() > r[3] * 0.8) par++; else inclinadas++;
                fuera.remove(j); }
            Bloque b; double[] q;
            if (r != null) {
                int t = par >= 2 ? Bloque.VIDRIO : porCapa(a.capa); if (t == Bloque.PERFIL && !m.piezas.isEmpty()) t = Bloque.OTRO;
                b = rectangular(r[3], r[4], t, a.capa, ++num); q = M.por(M.giro(r[2], r[0], r[1]), new double[]{1, 0, 0, 1, -r[3] / 2, -r[4] / 2});
            } else {
                double[] c = a.puntos(); double x0 = 1e30, y0 = 1e30; for (int j = 0; j < c.length; j += 2) { x0 = Math.min(x0, c[j]); y0 = Math.min(y0, c[j + 1]); }
                b = new Bloque(); b.nombre = "Pieza " + (++num); b.funcion = ""; b.tipo = porCapa(a.capa); capas.put(b, a.capa);
                double[] mv = {1, 0, 0, 1, -x0, -y0};
                for (Anillo z : g) { Anillo w = new Anillo(); w.cerrado = true; for (Curva k : z.tramos) w.tramos.addAll(k.mover(mv)); b.anillos.add(w); }
                q = new double[]{1, 0, 0, 1, x0, y0};
                for (Bloque z : capas.keySet()) if (z != b && igual(z, b)) { b = z; num--; break; }
            }
            m.piezas.add(new Pieza(b, q));
        }
        m.fondo.addAll(fuera);
        if (m.piezas.isEmpty()) m.avisos.add("Sus líneas no cierran ninguna pieza: hay que señalarlas");
        else if (cabezas.isEmpty() && cer.isEmpty() && fuera.size() > 0 && m.piezas.size() == 1) m.avisos.add("Quedaron " + fuera.size() + " líneas sueltas por fuera de la pieza");
    }

    private final Map<Bloque, String> capas = new java.util.LinkedHashMap<>();

    private static boolean cercaOAdentro(Anillo a, double x, double y) { if (a.adentro(x, y)) return true; Bloque b = new Bloque(); b.anillos.add(a); return b.distancia(x, y) < 0.05; }

    static boolean igual(Bloque a, Bloque b) {
        if (a.anillos.size() != b.anillos.size()) return false;
        for (int i = 0; i < a.anillos.size(); i++) { double[] p = a.anillos.get(i).puntos(), q = b.anillos.get(i).puntos(); if (p.length != q.length || Math.abs(a.anillos.get(i).area() - b.anillos.get(i).area()) > 0.01) return false;
            for (int j = 0; j < p.length; j += 2) if (b.anillos.get(i).tramos.size() > 0 && Math.abs(b.distancia(p[j], p[j + 1])) > 0.02) return false; }
        return true;
    }

    private static int porCapa(String c) { int t = porNombre(c); return t; }

    private Bloque rectangular(double L, double G, int tipo, String capa, int num) {
        for (Map.Entry<Bloque, String> e : capas.entrySet()) { Bloque b = e.getKey(); double[] c = b.caja(); if (b.tipo == tipo && b.anillos.size() == 1 && b.anillos.get(0).rectangulo() != null && Math.abs(c[2] - L) < 0.05 && Math.abs(c[3] - G) < 0.05) return b; }
        Bloque b = new Bloque(); b.tipo = tipo; b.nombre = "Pieza " + num; b.anillos.add(rect(0, 0, L, G)); capas.put(b, capa); return b;
    }

    // ---------------- vidrio laminado: dos hojas pegadas = un solo vidrio ----------------

    private void vidriosDobles() {
        Map<String, Bloque> hechos2 = new HashMap<>();
        for (int i = 0; i < m.piezas.size(); i++) for (int j = i + 1; j < m.piezas.size(); j++) {
            Pieza a = m.piezas.get(i), b = m.piezas.get(j); if (a.b.tipo != Bloque.VIDRIO || b.b.tipo != Bloque.VIDRIO) continue;
            double[] r = puesto(a), s = puesto(b); if (r == null || s == null || Math.abs(Math.sin(r[2] - s[2])) > 0.001 || Math.abs(r[3] - s[3]) > 0.1) continue;
            double dx = s[0] - r[0], dy = s[1] - r[1], u = dx * Math.cos(r[2]) + dy * Math.sin(r[2]), v = -dx * Math.sin(r[2]) + dy * Math.cos(r[2]), hueco = Math.abs(v) - (r[4] + s[4]) / 2;
            if (Math.abs(u) > 0.1 || hueco < -0.05 || hueco > 1.6) continue;
            double G = r[4] + s[4] + Math.max(0, hueco), cv = v > 0 ? (v + s[4] / 2 - r[4] / 2) / 2 : (v - s[4] / 2 + r[4] / 2) / 2, cx = r[0] - Math.sin(r[2]) * cv, cy = r[1] + Math.cos(r[2]) * cv;
            String k = Math.round(r[3] * 10) + "/" + Math.round(G * 10); Bloque n = hechos2.get(k);
            if (n == null) { n = new Bloque(); n.tipo = Bloque.VIDRIO; n.nombre = "Vidrio " + Math.round(r[4]) + "+" + Math.round(s[4]); n.anillos.add(rect(0, 0, r[3], G)); hechos2.put(k, n); }
            m.piezas.set(i, new Pieza(n, M.por(M.giro(r[2], cx, cy), new double[]{1, 0, 0, 1, -r[3] / 2, -G / 2}))); m.piezas.remove(j); j = i;
        }
    }

    private static double[] puesto(Pieza p) {
        if (p.b.anillos.size() != 1) return null; Anillo a = new Anillo(); a.cerrado = true; for (Curva c : p.b.anillos.get(0).tramos) a.tramos.addAll(c.mover(p.m)); return a.rectangulo();
    }

    // ---------------- nombres y funciones, sacados de los letreros ----------------

    private void nombres() {
        Map<Bloque, List<String>> fun = new HashMap<>(); Set<Bloque> todos = new java.util.LinkedHashSet<>(); for (Pieza q : m.piezas) todos.add(q.b);
        for (int i = 0; i < letreros.size(); i++) {
            String t = letreros.get(i)[0]; Bloque con = null; String ref = "";
            for (Bloque b : todos) { String n = b.nombre.toUpperCase(Locale.ROOT); if (n.length() >= 3 && n.length() > ref.length() && java.util.regex.Pattern.compile("(^|\\s)[A-Z]{0,2}" + java.util.regex.Pattern.quote(n) + "(\\s|$)").matcher(t.toUpperCase(Locale.ROOT)).find()) { con = b; ref = n; } }
            if (con != null) { String f = bonito(t.replaceAll("(?i)[A-Z]{0,2}" + java.util.regex.Pattern.quote(con.nombre), " ")); if (!f.isEmpty() && f.length() < 40) fun.computeIfAbsent(con, k -> new ArrayList<>()).add(f); continue; }
            double[] q = puntas.get(i); int mat = porNombre(t); if (q == null || mat == Bloque.PERFIL) continue;
            Pieza z = m.en(q[0], q[1], 1.5); if (z == null || (z.b.tipo != Bloque.OTRO && !(z.b.tipo == Bloque.PERFIL && z.b.nombre.startsWith("Pieza ")))) continue;
            double[] c = z.b.caja(); double g = Math.min(c[2] - c[0], c[3] - c[1]); String capa = capas.get(z.b);
            for (Bloque b : todos) { double[] d = b.caja(); if (b == z.b || (b.tipo == z.b.tipo && java.util.Objects.equals(capas.get(b), capa) && b.anillos.size() == 1 && Math.abs(Math.min(d[2] - d[0], d[3] - d[1]) - g) < 0.05)) { b.nombre = ""; } }
            for (Bloque b : todos) if (b.nombre.isEmpty() && b.tipo != mat) b.tipo = mat;
        }
        for (Map.Entry<Bloque, List<String>> e : fun.entrySet()) {
            List<String> u = new ArrayList<>(); Collections.sort(e.getValue(), (a, b) -> a.length() - b.length());
            for (String s : e.getValue()) { boolean ya = false; for (String x : u) if (s.toLowerCase().startsWith(x.toLowerCase())) ya = true; if (!ya) u.add(s); }
            StringBuilder s = new StringBuilder(u.get(0)); for (int i = 1; i < Math.min(2, u.size()); i++) s.append(" y ").append(u.get(i).toLowerCase()); e.getKey().funcion = s.toString();
            if (e.getKey().tipo == Bloque.PERFIL || e.getKey().tipo == Bloque.OTRO) { int t = porNombre(s.toString()); if (t == Bloque.EMPAQUE || t == Bloque.MADERA || t == Bloque.CHAZO) e.getKey().tipo = t; }
        }
        // «Madera 10 mm», «Vidrio 4+4»… y si hay varios largos, numerados
        Map<String, Integer> van = new HashMap<>(), cuantos = new HashMap<>();
        for (int v = 0; v < 2; v++) for (Bloque b : todos) {
            boolean vid = b.nombre.startsWith("Vidrio "), auto = b.nombre.isEmpty() || (b.nombre.startsWith("Pieza ") && b.tipo == Bloque.VIDRIO); if (!vid && !auto) continue;
            double[] c = b.caja(); double g = Math.min(c[2] - c[0], c[3] - c[1]); String n = vid ? b.nombre : (b.tipo == Bloque.VIDRIO ? "Vidrio " : Bloque.TIPOS[b.tipo] + " ") + Montaje.num(g) + " mm";
            if (v == 0) cuantos.merge(n, 1, Integer::sum); else { int k = van.merge(n, 1, Integer::sum); b.nombre = cuantos.get(n) > 1 ? n + " (" + k + ")" : n; }
        }
    }

    static String sinTildes(String s) { return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", ""); }

    private static String bonito(String s) {
        s = s.replaceAll("[\\n:;·]+", " ").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT); if (s.isEmpty()) return "";
        String[][] ab = {{"vert\\.", "vertical"}, {"hor\\.", "horizontal"}, {"inf\\.", "inferior"}, {"sup\\.", "superior"}, {"lat\\.", "lateral"}, {"rmte\\.?", "remate"}, {"\\btipico", "típico"}, {"\\bzocalo", "zócalo"}, {"\\bangulo", "ángulo"}, {"\\btapon", "tapón"}};
        for (String[] a : ab) s = s.replaceAll(a[0], a[1]);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
