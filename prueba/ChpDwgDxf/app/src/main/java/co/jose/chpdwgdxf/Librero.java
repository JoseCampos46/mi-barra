package co.jose.chpdwgdxf;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Curva;
import co.jose.chpdxf.Firma;
import co.jose.chpdxf.M;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;
import co.jose.chpdxf.Taller;

/** v1.3 · La librería de perfiles de él, leída una sola vez: con ella la app le pone el nombre a cada perfil. */
final class Librero {
    private static final class Leido { String sello; final List<Firma.Ficha> f = new ArrayList<>(); }
    private static Map<String, Leido> l; private static List<Firma.Ficha> mias; private static List<Firma.Ficha> todas;
    private Librero() { }

    static File carpeta(Context c) { String p = c.getSharedPreferences("a", 0).getString("libreria", ""); return p.isEmpty() ? null : new File(p); }
    static void carpeta(Context c, File f) { c.getSharedPreferences("a", 0).edit().putString("libreria", f == null ? "" : f.getPath()).apply(); todas = null; }

    /** La que se llama «Perfiles» y trae más DWG. */
    static File adivinar(Indice ind) {
        Map<String, Integer> n = new HashMap<>(); for (Indice.Uno u : ind.todos) for (File d = u.f.getParentFile(); d != null; d = d.getParentFile()) if (Indice.llano(d.getName()).startsWith("perfil")) n.merge(d.getPath(), 1, Integer::sum);
        String m = null; for (Map.Entry<String, Integer> e : n.entrySet()) if (m == null || e.getValue() > n.get(m) || (e.getValue().equals(n.get(m)) && e.getKey().length() < m.length())) m = e.getKey(); return m == null ? null : new File(m);
    }

    private static synchronized Map<String, Leido> leidos(Context c) {
        if (l != null) return l; l = new HashMap<>();
        try { for (String r : Motor.texto(new File(c.getFilesDir(), "libreria.txt")).split("\n")) { String[] q = r.split("\t", -1); if (q.length < 4) continue; Leido x = l.computeIfAbsent(q[0], k -> new Leido()); x.sello = q[1]; Firma f = q[3].isEmpty() ? null : Firma.leer(q[3]); if (f != null) x.f.add(new Firma.Ficha(q[2], f)); } } catch (Exception ignored) { } return l;
    }
    static synchronized void guardar(Context c) { if (l == null) return; StringBuilder s = new StringBuilder(); for (Map.Entry<String, Leido> e : l.entrySet()) { String a = e.getKey() + "\t" + e.getValue().sello + "\t"; if (e.getValue().f.isEmpty()) s.append(a).append("\t\n"); for (Firma.Ficha f : e.getValue().f) s.append(a).append(f.nombre.replaceAll("[\t\n]", " ")).append('\t').append(f.f.texto()).append('\n'); } try { Motor.escribir(new File(c.getFilesDir(), "libreria.txt"), s.toString()); } catch (Exception ignored) { } }

    /** Los DWG de la librería que todavía no se han leído (o que cambiaron). */
    static List<File> faltan(Context c, Indice ind) { List<File> o = new ArrayList<>(); File d = carpeta(c); if (d == null) return o; Map<String, Leido> m = leidos(c); for (Indice.Uno u : ind.bajo(d)) { Leido x = m.get(u.f.getPath()); if (x == null || !(u.peso + "/" + u.fecha).equals(x.sello)) o.add(u.f); } return o; }
    static int cuantos(Context c) { return fichas(c).size(); }

    static void leer(Context c, File f) {
        Leido x = new Leido(); x.sello = Motor.sello(f); File tmp = new File(c.getCacheDir(), "libro.dxf"); String nom = Motor.base(f.getName());
        try { File d = f; if (!nom.isEmpty() && f.getName().toLowerCase().endsWith(".dwg")) { Motor.crudo(c, f, tmp); d = tmp; } Montaje m = Motor.leer(d, nom); Set<String> ya = new HashSet<>();
            Bloque g = null; int n = 0; for (Bloque b : m.bloques) if (b.tipo == Bloque.PERFIL && !b.anillos.isEmpty()) { n++; if (g == null || b.anillos.get(0).area() > g.anillos.get(0).area()) g = b; }
            for (Bloque b : m.bloques) { if (b.tipo != Bloque.PERFIL && n > 0) continue; boolean auto = b.nombre.startsWith("Pieza "); if (m.bloques.size() > 1 && auto && !(n == 1 && b == g)) continue; String q = m.bloques.size() == 1 || auto ? nom : b.ref(); Firma z = Firma.de(b); if (z != null && ya.add(q)) x.f.add(new Firma.Ficha(q, z)); }
        } catch (Throwable ignored) { } finally { tmp.delete(); }
        synchronized (Librero.class) { leidos(c).put(f.getPath(), x); todas = null; }
    }

    static synchronized List<Firma.Ficha> fichas(Context c) { if (todas != null) return todas; List<Firma.Ficha> o = new ArrayList<>(); File d = carpeta(c); if (d != null) for (Map.Entry<String, Leido> e : leidos(c).entrySet()) if (e.getKey().startsWith(d.getPath() + "/")) o.addAll(e.getValue().f); return todas = o; }

    // ---------------- lo que él ha corregido ----------------

    private static synchronized List<Firma.Ficha> mias(Context c) { if (mias != null) return mias; mias = new ArrayList<>(); try { for (String r : Motor.texto(new File(c.getFilesDir(), "nombres.txt")).split("\n")) { String[] q = r.split("\t", 2); Firma f = q.length < 2 ? null : Firma.leer(q[1]); if (f != null) mias.add(0, new Firma.Ficha(q[0], f)); } } catch (Exception ignored) { } return mias; }
    static synchronized void aprender(Context c, Bloque b, String nombre) {
        Firma f = Firma.de(b); if (f == null) return; mias(c); mias.add(0, new Firma.Ficha(nombre, f)); try (FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), "nombres.txt"), true)) { o.write((nombre.replaceAll("[\t\n]", " ") + "\t" + f.texto() + "\n").getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
    }

    // ---------------- poner los nombres ----------------

    private static double escala(Montaje m, Bloque b) { for (Pieza p : m.piezas) if (p.b == b) return Math.hypot(p.m[0], p.m[1]); return 1; }
    static Firma.Hallado buscar(Context c, Montaje m, Bloque b) { String n = b.nombre.startsWith("Pieza ") ? "" : b.ref(); Firma.Hallado h = Firma.buscar(b, 1, fichas(c), n); double e = escala(m, b); if (h.parecidos.isEmpty() && Math.abs(e - 1) > 1e-3) h = Firma.buscar(b, e, fichas(c), n); return h; }

    static void nombrar(Context c, Montaje m) {
        List<Firma.Ficha> lib = fichas(c); Map<Bloque, String> letra = m.taller == null ? new HashMap<>() : flechas(m);
        for (Bloque b : m.bloques) {
            if (b.tipo != Bloque.PERFIL || b.anillos.isEmpty()) continue; boolean auto = b.nombre.startsWith("Pieza "); Firma.Hallado y = Firma.buscar(b, 1, mias(c), ""); if (!y.nombre.isEmpty()) { b.nombre = Firma.buscar(b, 1, mias(c).subList(0, primero(c, b) + 1), "").nombre; b.duda = ""; continue; }
            Firma.Hallado h = buscar(c, m, b); if (h.seguro) { b.nombre = h.nombre; b.duda = ""; continue; }
            if (!h.nombre.isEmpty()) { b.duda = "Hay varios iguales"; b.nombre = h.nombre; continue; }
            if (!auto) { b.duda = ""; continue; }   // el nombre que él le puso en el plano
            String t = letra.get(b); if (t != null) { b.nombre = t; b.duda = "Leído en el plano"; continue; }
            b.duda = lib.isEmpty() ? "Falta leer la librería" : h.parecidos.isEmpty() ? "No está en la librería" : h.parecidos.size() == 1 ? "Hay 1 parecido" : "Hay " + h.parecidos.size() + " parecidos";
        }
        // dos piezas distintas no pueden quedar con el mismo nombre dentro del plano
        Map<String, Integer> van = new HashMap<>(); for (Bloque b : m.bloques) { if (b.tipo != Bloque.PERFIL) continue; int k = van.merge(b.nombre, 1, Integer::sum); if (k > 1) b.nombre = b.nombre + " (" + k + ")"; }
    }
    private static int primero(Context c, Bloque b) { List<Firma.Ficha> l = mias(c); Firma f = Firma.de(b); for (int i = 0; i < l.size(); i++) if (Firma.lejos(b, 1, l.get(i).f, f) < 0.09) return i; return l.size() - 1; }

    /** La referencia escrita al final de la flecha que toca esa pieza. */
    private static Map<Bloque, String> flechas(Montaje m) {
        Map<Bloque, String> o = new HashMap<>(); Taller t = m.taller; java.util.regex.Pattern re = java.util.regex.Pattern.compile("\\b([A-ZÑ]{1,4}-?[A-Z]?-?\\d{2,4}[A-Z]{0,2})\\b");
        for (Taller.Puesto q : t.puestos) { if (!q.g.nombre.equals("Flecha") || q.g.rayas.isEmpty()) continue; Curva a = q.g.rayas.get(0), z = q.g.rayas.get(q.g.rayas.size() - 1); double x = M.x(q.m, a.x1, a.y1), y = M.y(q.m, a.x1, a.y1), fx = M.x(q.m, z.x2, z.y2), fy = M.y(q.m, z.x2, z.y2);
            Pieza p = m.en(x, y, 1.5); if (p == null || o.containsKey(p.b)) continue; String mejor = null; double dm = 1e30; for (Taller.Texto w : t.textos) { double d = Math.hypot(w.x - fx, w.y - fy); if (d > w.alto * 7 || d > dm) continue; java.util.regex.Matcher k = re.matcher(w.t.toUpperCase()); if (k.find()) { dm = d; mejor = k.group(1); } } if (mejor != null) o.put(p.b, mejor); }
        return o;
    }
}
