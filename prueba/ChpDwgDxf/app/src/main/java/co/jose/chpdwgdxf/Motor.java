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
import co.jose.chpdxf.Escritor;
import co.jose.chpdxf.Lector;
import co.jose.chpdxf.Montaje;
import co.jose.chpdxf.Pieza;

/** Convierte un DWG en DXF dentro del celular. El original nunca se toca. */
final class Motor {
    static final int PLANO = 0, PERFIL = 1;
    static final class Hecho { File dxf, dwg; int modo; boolean cambio; int dudas, layers, basura, repetidas; long pesoDwg, pesoCrudo, pesoDxf; List<String> avisos = new ArrayList<>(); int piezas, perfiles, accesorios; boolean montaje; double ancho, alto; }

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

    static Montaje leer(File dxf, String nombre) throws IOException { return leer(dxf, nombre, false); }
    static Montaje leer(File dxf, String nombre, boolean taller) throws IOException {
        Charset cs = StandardCharsets.ISO_8859_1; byte[] b = new byte[4096]; int n;
        try (InputStream in = new FileInputStream(dxf)) { n = Math.max(0, in.read(b)); }
        String h = new String(b, 0, n, StandardCharsets.ISO_8859_1); int i = h.indexOf("AC10");
        if (h.startsWith("AutoCAD Binary")) throw new IOException("ese DXF es binario; guárdelo como DXF de texto");
        if (i >= 0 && i + 6 <= h.length() && h.substring(i, i + 6).compareTo("AC1021") >= 0) cs = StandardCharsets.UTF_8;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(dxf), cs), 1 << 16)) { return taller ? Lector.taller(r, nombre) : Lector.leer(r, nombre); }
        catch (OutOfMemoryError e) { throw new IOException("el plano es demasiado pesado para el celular"); }
    }

    static String base(String n) { int p = n.lastIndexOf('.'); return p > 0 ? n.substring(0, p) : n; }
    static String limpio(String n) { return n.replaceAll("[\\\\/:*?\"<>|]+", "_").trim(); }

    /** Convierte uno y deja: el DXF con su mismo nombre y, si es montaje, cada pieza en Perfiles o Accesorios. */
    static Hecho convertir(Context c, File dwg, int modo, int color, boolean siNoPlano) throws IOException {
        Hecho h = new Hecho(); h.dwg = dwg; h.modo = modo; File tmp = new File(c.getCacheDir(), "crudo.dxf"); String nom = base(dwg.getName());
        try {
            File f = dwg; if (!dwg.getName().toLowerCase().endsWith(".dxf")) { crudo(c, dwg, tmp); f = tmp; }
            h.pesoDwg = dwg.length(); h.pesoCrudo = f.length(); Montaje m = leer(f, nom, modo == PLANO);
            if (modo == PERFIL && m.piezas.isEmpty()) { if (!siNoPlano) throw new SinPerfiles(); h.modo = modo = PLANO; h.cambio = true; m = leer(f, nom, true); }
            if (modo == PLANO && m.piezas.isEmpty() && m.taller.vacio()) throw new IOException(m.avisos.isEmpty() ? "el plano está vacío (o todo está en layers apagados)" : m.avisos.get(0));
            if (modo == PLANO) { h.layers = m.taller.layersQuitados; h.basura = m.taller.bloquesQuitados; h.repetidas = m.taller.repetidas; } else for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL || m.solo()) { p.color = p.b.tipo == Bloque.PERFIL ? color : 0; p.solido = m.solo() && p.b.tipo == Bloque.PERFIL; }
            if (!m.solo()) Librero.nombrar(c, m); for (Bloque b : m.bloques) if (!b.duda.isEmpty()) h.dudas++;
            h.dxf = new File(Archivos.destino(c, dwg.getParentFile(), modo), nom + ".dxf"); guardar(m, h.dxf, h); h.pesoDxf = h.dxf.length(); return h;
        } finally { tmp.delete(); }
    }

    static final class SinPerfiles extends IOException { SinPerfiles() { super("Este plano no trae perfiles cerrados"); } }

    static void guardar(Montaje m, File dxf, Hecho h) throws IOException {
        File carpeta = dxf.getParentFile(); carpeta.mkdirs(); h.dxf = dxf; h.avisos.addAll(m.avisos); h.piezas = m.piezas.size(); h.montaje = !m.solo();
        double[] k = m.caja(); h.ancho = k[2] - k[0]; h.alto = k[3] - k[1];
        if (m.solo()) {
            escribir(dxf, Escritor.pieza(m.bloques.get(0), m.piezas.get(0).solido ? m.piezas.get(0).color : -1));
            if (m.pulgadas && Math.max(h.ancho, h.alto) < 12) h.avisos.add("Mide solo " + Montaje.num(h.ancho) + " × " + Montaje.num(h.alto) + ": parece dibujado en pulgadas");
            return;
        }
        escribir(dxf, Escritor.montaje(m)); if (m.taller != null) return;
        int color = 0; for (Pieza p : m.piezas) if (p.b.tipo == Bloque.PERFIL) { color = p.color; break; }
        // de cada vidrio o madera se guarda uno solo por grueso: el pedazo más largo
        Map<String, Bloque> uno = new HashMap<>(); Set<Bloque> van = new HashSet<>();
        for (Bloque b : m.bloques) { if (b.tipo != Bloque.VIDRIO && b.tipo != Bloque.MADERA) { van.add(b); continue; } Bloque o = uno.get(b.ref()); if (o == null || largo(b) > largo(o)) uno.put(b.ref(), b); }
        van.addAll(uno.values());
        for (Bloque b : m.bloques) if (van.contains(b)) {
            boolean per = b.tipo == Bloque.PERFIL; File d = new File(carpeta, per ? "Perfiles" : "Accesorios"); d.mkdirs(); String t = Escritor.pieza(b, per ? color : -1), n = limpio((b.ref().startsWith("Pieza ") ? m.nombre + " " : "") + b.ref());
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
    private static String llave(File dwg, int modo) { return (modo == PLANO ? "plano|" : "perfil|") + dwg.getPath(); }
    /** El DXF de ese DWG en ese modo, si está al día; si no, null. Lo convertido con las versiones de antes vale como perfil. */
    static synchronized File listo(Context c, File dwg, int modo) {
        String s = sello(dwg), n = base(dwg.getName()) + ".dxf"; if (s.equals(memoria(c).optString(llave(dwg, modo)))) { File f = new File(Archivos.destino(c, dwg.getParentFile(), modo), n); if (f.exists()) return f; }
        if (modo == PERFIL && s.equals(memoria(c).optString(dwg.getPath()))) { File f = new File(Archivos.destino(c, dwg.getParentFile()), n); if (f.exists()) return f; } return null;
    }
    /** El último que se hizo, sea plano o perfil. */
    static File listo(Context c, File dwg) { File a = listo(c, dwg, PLANO), b = listo(c, dwg, PERFIL); return a == null ? b : b == null || a.lastModified() >= b.lastModified() ? a : b; }
    static synchronized void anotar(Context c, File dwg, int modo) { try { memoria(c).put(llave(dwg, modo), sello(dwg)); } catch (Exception ignored) { } }
    static synchronized void guardarMemoria(Context c) { try { memoria(c); escribir(new File(c.getFilesDir(), "convertidos.json"), memo.toString()); } catch (Exception ignored) { } }
}
