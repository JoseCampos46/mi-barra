package co.jose.chpdwgdxf;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** v1.1 · La lista guardada de los DWG: la app entra con ella y solo busca de nuevo cuando él toca Actualizar. */
final class Indice {
    static final class Uno { final File f; final long peso, fecha; Uno(File f, long p, long t) { this.f = f; peso = p; fecha = t; } }
    /** Una carpeta que tiene DWG adentro (de ella o de sus hijas). */
    static final class Carpeta { final File f; int cuantos; Carpeta(File f) { this.f = f; } }

    final List<Uno> todos = new ArrayList<>();
    private final Map<String, String> llano = new java.util.HashMap<>();

    static Indice de(Map<File, List<File>> m) { Indice x = new Indice(); for (List<File> l : m.values()) for (File f : l) x.todos.add(new Uno(f, f.length(), f.lastModified())); return x; }

    String texto() { StringBuilder s = new StringBuilder("1\n"); for (Uno u : todos) s.append(u.peso).append('\t').append(u.fecha).append('\t').append(u.f.getPath()).append('\n'); return s.toString(); }
    static Indice leer(String t) {
        Indice x = new Indice(); String[] l = t.split("\n"); for (int i = 1; i < l.length; i++) { String[] c = l[i].split("\t", 3); if (c.length == 3) try { x.todos.add(new Uno(new File(c[2]), Long.parseLong(c[0]), Long.parseLong(c[1]))); } catch (NumberFormatException ignored) { } } return x;
    }

    Map<File, List<File>> porCarpeta() { Map<File, List<File>> m = new TreeMap<>(); for (Uno u : todos) m.computeIfAbsent(u.f.getParentFile(), k -> new ArrayList<>()).add(u.f); return m; }

    private static boolean dentro(File d, File f) { return d == null || f.getPath().startsWith(d.getPath() + "/"); }

    /** Los que están en esa carpeta, sin entrar a las de adentro. */
    List<Uno> en(File d) { List<Uno> l = new ArrayList<>(); if (d != null) for (Uno u : todos) if (d.equals(u.f.getParentFile())) l.add(u); return l; }
    /** Los de esa carpeta y todas las de adentro. */
    List<Uno> bajo(File d) { List<Uno> l = new ArrayList<>(); for (Uno u : todos) if (dentro(d, u.f)) l.add(u); return l; }

    List<Carpeta> hijas(File d) {
        Map<String, Carpeta> m = new TreeMap<>(NATURAL); int n = d.getPath().length() + 1;
        for (Uno u : todos) { if (!dentro(d, u.f)) continue; String p = u.f.getPath(); int i = p.indexOf('/', n); if (i < 0) continue; String k = p.substring(n, i); m.computeIfAbsent(k, z -> new Carpeta(new File(d, z))).cuantos++; }
        return new ArrayList<>(m.values());
    }

    /** La carpeta más honda que contiene todo: ahí empieza la primera vez. */
    File comun() {
        File c = null; for (Uno u : todos) { File p = u.f.getParentFile(); if (c == null) { c = p; continue; } while (c != null && !p.equals(c) && !dentro(c, new File(p, "x"))) c = c.getParentFile(); } return c;
    }

    static String llano(String t) { return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", ""); }
    private String ll(File f) { return llano.computeIfAbsent(f.getPath(), k -> llano(f.getName().replaceAll("(?i)\\.dwg$", ""))); }

    /** Busca por pedazos: «alh 173», «ALH-173», «173» o «puertas». */
    List<Uno> archivos(String q) {
        String todo = llano(q); String[] p = q.trim().split("\\s+"); List<Uno> a = new ArrayList<>(), b = new ArrayList<>(); if (todo.isEmpty()) return a;
        for (Uno u : todos) { String n = ll(u.f); if (n.startsWith(todo)) { a.add(u); continue; } boolean si = true; for (String x : p) if (!n.contains(llano(x))) { si = false; break; } if (si || n.contains(todo)) b.add(u); }
        Comparator<Uno> c = (x, y) -> NATURAL.compare(x.f.getName(), y.f.getName()); Collections.sort(a, c); Collections.sort(b, c); a.addAll(b); return a;
    }
    List<Carpeta> carpetas(String q) {
        String t = llano(q); Set<String> ya = new HashSet<>(); List<Carpeta> l = new ArrayList<>(); if (t.isEmpty()) return l;
        for (Uno u : todos) for (File d = u.f.getParentFile(); d != null && ya.add(d.getPath()); d = d.getParentFile()) if (!d.getPath().matches("/|/storage(/emulated(/0)?|/[^/]+)?") && llano(d.getName()).contains(t)) l.add(new Carpeta(d));
        for (Carpeta c : l) c.cuantos = bajo(c.f).size(); l.sort((x, y) -> NATURAL.compare(x.f.getName(), y.f.getName())); return l;
    }

    /** ALH-9 va antes que ALH-10. */
    static final Comparator<String> NATURAL = (a, b) -> {
        int i = 0, j = 0; while (i < a.length() && j < b.length()) {
            char c = a.charAt(i), e = b.charAt(j);
            if (Character.isDigit(c) && Character.isDigit(e)) { int x = i, y = j; while (x < a.length() && Character.isDigit(a.charAt(x))) x++; while (y < b.length() && Character.isDigit(b.charAt(y))) y++; String m = a.substring(i, x).replaceFirst("^0+(?=.)", ""), n = b.substring(j, y).replaceFirst("^0+(?=.)", ""); int r = m.length() != n.length() ? m.length() - n.length() : m.compareTo(n); if (r != 0) return r; i = x; j = y; continue; }
            int r = Character.toLowerCase(c) - Character.toLowerCase(e); if (r != 0) return r; i++; j++;
        }
        int r = (a.length() - i) - (b.length() - j); return r != 0 ? r : a.compareTo(b);
    };

    static String peso(long b) { return b < 1024 * 1000 ? Math.max(1, Math.round(b / 1024.0)) + " KB" : String.format(Locale.US, "%.1f MB", b / 1048576.0).replace('.', ','); }
}
