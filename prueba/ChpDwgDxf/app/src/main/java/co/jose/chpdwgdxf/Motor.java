package co.jose.chpdwgdxf;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import co.jose.chpdxf.Bloque;
import co.jose.chpdxf.Completo;
import co.jose.chpdxf.Escritor;
import co.jose.chpdxf.Lector;
import co.jose.chpdxf.Montaje;

/** Convierte un DWG en DXF dentro del celular. El original nunca se toca. */
final class Motor {
    static final class Hecho { File dxf; List<String> avisos = new ArrayList<>(); int piezas, perfiles, accesorios; boolean montaje; int modo = MATRIZ, capas; double ancho, alto; }

    /** v1.3 · Cómo sale: el plano tal cual, la matriz limpia, o que la app decida. */
    static final int PLANO = 1, MATRIZ = 2, DECIDE = 3;
    private Motor() { }

    /** DWG → DXF crudo, en un programa aparte: si un plano viene dañado, la app no se cierra. */
    static void crudo(Context c, File dwg, File dxf) throws IOException {
        File prog = new File(c.getApplicationInfo().nativeLibraryDir, "libdwgdxf.so"), sal = new File(c.getCacheDir(), "motor.txt"); dxf.delete();
        Process p = new ProcessBuilder(prog.getPath(), dwg.getPath(), dxf.getPath()).redirectErrorStream(true).redirectOutput(sal).start(); int r = -1;
        try { if (!p.waitFor(3, TimeUnit.MINUTES)) { p.destroyForcibly(); throw new IOException("el plano es demasiado pesado"); } r = p.exitValue(); }
        catch (InterruptedException e) { p.destroyForcibly(); throw new IOException("se paró"); }
        finally { sal.delete(); }
        if (dxf.length() < 200) throw new IOException(r == 1 ? "el DWG está dañado o es de un programa muy nuevo" : "no se pudo leer el DWG");
    }

    static Montaje leer(File dxf, String nombre) throws IOException { try (BufferedReader r = abrir(dxf)) { return Lector.leer(r, nombre); } catch (OutOfMemoryError e) { throw new IOException("el plano es demasiado pesado para el celular"); } }
    static Completo completo(File dxf, String nombre) throws IOException { try (BufferedReader r = abrir(dxf)) { return Completo.leer(r, nombre); } catch (OutOfMemoryError e) { throw new IOException("el plano es demasiado pesado para el celular"); } }

    private static BufferedReader abrir(File dxf) throws IOException {
        Charset cs = StandardCharsets.ISO_8859_1; byte[] b = new byte[4096]; int n;
        try (InputStream in = new FileInputStream(dxf)) { n = Math.max(0, in.read(b)); }
        String h = new String(b, 0, n, StandardCharsets.ISO_8859_1); int i = h.indexOf("AC10");
        if (h.startsWith("AutoCAD Binary")) throw new IOException("ese DXF es binario; guárdelo como DXF de texto");
        if (i >= 0 && i + 6 <= h.length() && h.substring(i, i + 6).compareTo("AC1021") >= 0) cs = StandardCharsets.UTF_8;
        return new BufferedReader(new InputStreamReader(new FileInputStream(dxf), h.contains("ChpDwgDxf") ? StandardCharsets.UTF_8 : cs), 1 << 16);
    }

    static String base(String n) { int p = n.lastIndexOf('.'); return p > 0 ? n.substring(0, p) : n; }
    static String limpio(String n) { return n.replaceAll("[\\\\/:*?\"<>|]+", "_").trim(); }

    /** Como plano: el DXF completo, en la carpeta «Planos completos». Como matriz: el DXF limpio con su mismo nombre y, si trae varias piezas, cada una en Perfiles o Accesorios. */
    static Hecho convertir(Context c, File dwg, File carpeta, int modo) throws IOException {
        Hecho h = new Hecho(); File tmp = new File(c.getCacheDir(), "crudo.dxf"); String nom = base(dwg.getName());
        try {
            File f = dwg; if (!dwg.getName().toLowerCase().endsWith(".dxf")) { crudo(c, dwg, tmp); f = tmp; }
            Completo t = completo(f, nom); Montaje m = modo == PLANO ? null : t.piezas(); if (modo == DECIDE) modo = Completo.esMatriz(m) ? MATRIZ : PLANO;
            if (modo == PLANO) { if (t.modelo.isEmpty()) throw new IOException("el plano está vacío o trae cosas que no se pueden pintar"); tal(t, f, new File(carpeta, "Planos completos/" + nom + ".dxf"), h); return h; }
            if (m.piezas.isEmpty()) throw new IOException("no encontré un perfil cerrado para sacarlo como matriz: conviértalo como Plano");
            h.dxf = new File(carpeta, nom + ".dxf"); guardar(m, h.dxf, h); return h;
        } finally { tmp.delete(); }
    }

    /** El plano tal cual: no se le quita ni se le cambia nada. */
    private static void tal(Completo t, File de, File a, Hecho h) throws IOException {
        h.modo = PLANO; h.dxf = a; for (Completo.Capa q : t.capas) if (q.cuantos > 0) h.capas++; a.getParentFile().mkdirs(); File x = new File(a.getPath() + ".parte"); byte[] b = new byte[65536]; int n;
        try (InputStream in = new FileInputStream(de); FileOutputStream o = new FileOutputStream(x)) { if (!t.marcado) o.write(("999\n" + Completo.MARCA + "\n").getBytes(StandardCharsets.US_ASCII)); while ((n = in.read(b)) > 0) o.write(b, 0, n); }
        if (!x.renameTo(a)) { a.delete(); if (!x.renameTo(a)) throw new IOException("no se pudo guardar en la carpeta"); }
    }

    static void guardar(Montaje m, File dxf, Hecho h) throws IOException {
        File carpeta = dxf.getParentFile(); carpeta.mkdirs(); h.dxf = dxf; h.avisos.addAll(m.avisos); h.piezas = m.piezas.size(); h.montaje = !m.solo();
        double[] k = m.caja(); h.ancho = k[2] - k[0]; h.alto = k[3] - k[1];
        if (m.solo()) {
            escribir(dxf, Escritor.pieza(m.bloques.get(0)));
            if (m.pulgadas && Math.max(h.ancho, h.alto) < 12) h.avisos.add("Mide solo " + Montaje.num(h.ancho) + " × " + Montaje.num(h.alto) + ": parece dibujado en pulgadas");
            return;
        }
        escribir(dxf, Escritor.montaje(m));
        // de cada vidrio o madera se guarda uno solo por grueso: el pedazo más largo
        Map<String, Bloque> uno = new HashMap<>(); Set<Bloque> van = new HashSet<>();
        for (Bloque b : m.bloques) { if (b.tipo != Bloque.VIDRIO && b.tipo != Bloque.MADERA) { van.add(b); continue; } Bloque o = uno.get(b.ref()); if (o == null || largo(b) > largo(o)) uno.put(b.ref(), b); }
        van.addAll(uno.values());
        for (Bloque b : m.bloques) if (van.contains(b)) {
            boolean per = b.tipo == Bloque.PERFIL; File d = new File(carpeta, per ? "Perfiles" : "Accesorios"); d.mkdirs(); String t = Escritor.pieza(b), n = limpio((b.ref().startsWith("Pieza ") ? m.nombre + " " : "") + b.ref());
            for (int i = 1; ; i++) { File f = new File(d, n + (i == 1 ? "" : "_" + i) + ".dxf"); if (!f.exists()) { escribir(f, t); break; } if (f.length() == t.getBytes(StandardCharsets.UTF_8).length && texto(f).equals(t)) break; if (i > 30) break; }
            if (per) h.perfiles++; else h.accesorios++;
        }
    }

    private static double largo(Bloque b) { double[] c = b.caja(); return Math.max(c[2] - c[0], c[3] - c[1]); }

    static void escribir(File f, String t) throws IOException {
        File x = new File(f.getPath() + ".parte"); try (FileOutputStream o = new FileOutputStream(x)) { o.write(t.getBytes(StandardCharsets.UTF_8)); }
        if (!x.renameTo(f)) { f.delete(); if (!x.renameTo(f)) throw new IOException("no se pudo guardar en la carpeta"); }
    }

    static String texto(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return new String(o.toByteArray(), StandardCharsets.UTF_8); }
    }

    // ---------------- memoria: qué ya se convirtió ----------------

    private static JSONObject memo; private static File fm;
    static synchronized JSONObject memoria(Context c) { if (memo == null) { fm = new File(c.getFilesDir(), "convertidos.json"); try { memo = new JSONObject(texto(fm)); } catch (Exception e) { memo = new JSONObject(); } } return memo; }
    static String sello(File f) { return f.length() + "/" + f.lastModified(); }
    /** El DXF ya hecho de ese DWG, de ese modo (o el más nuevo, con DECIDE); null si no está o si el DWG cambió. */
    static synchronized File hecho(Context c, File dwg, File carpeta, int modo) {
        String s = sello(dwg), n = base(dwg.getName()) + ".dxf"; File m = new File(carpeta, n), p = new File(carpeta, "Planos completos/" + n); boolean hm = modo != PLANO && s.equals(memoria(c).optString(dwg.getPath())) && m.exists(), hp = modo != MATRIZ && s.equals(memoria(c).optString(dwg.getPath() + "|P")) && p.exists();
        return hm && hp ? p.lastModified() > m.lastModified() ? p : m : hm ? m : hp ? p : null;
    }
    static boolean alDia(Context c, File dwg, File carpeta) { return hecho(c, dwg, carpeta, DECIDE) != null; }
    static synchronized void anotar(Context c, File dwg, int modo) { try { memoria(c).put(dwg.getPath() + (modo == PLANO ? "|P" : ""), sello(dwg)); } catch (Exception ignored) { } }
    static synchronized void guardarMemoria(Context c) { try { memoria(c); escribir(new File(c.getFilesDir(), "convertidos.json"), memo.toString()); } catch (Exception ignored) { } }
}
