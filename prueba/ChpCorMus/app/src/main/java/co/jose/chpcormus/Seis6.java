package co.jose.chpcormus;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/** Las seis partes en el celular: corre la red, guarda cada parte en M4A y recuerda qué tan rápido trabaja este celular. */
final class Seis6 {
    private Seis6() { }
    static final int PICOS = 1200;

    // ---------------------------------------------------------------- dónde quedan
    static File carpetaPedazo(String ruta) { return new File(Biblioteca.carpetaDe(ruta), "pedazo"); }
    static File[] archivos(File d) { File[] f = new File[6]; for (int k = 0; k < 6; k++) f[k] = new File(d, Seis.ARCHIVO[k] + ".m4a"); return f; }
    static boolean completas(File d, String ruta) {
        File j = new File(d, "partes.json"); if (!j.exists()) return false;
        for (File f : archivos(d)) if (!f.exists()) return false;
        try { return Biblioteca.leer(j).optLong("tamano") == new File(ruta).length(); } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- la velocidad de este celular
    /** Segundos de trabajo por cada segundo de música (0 = todavía no se ha medido). */
    static float velocidad(Context c) { return c.getSharedPreferences("chp", 0).getFloat("vel6", 0); }
    static String demora(Context c, double segundos) {
        double m = segundos * velocidad(c) * 1.25 / 60 + 0.5;   // y un poquito más para notas, acordes y guardar
        return m < 1.5 ? "1 minuto" : m < 90 ? Math.round(m) + " minutos" : String.format(java.util.Locale.US, "%.1f horas", m / 60).replace('.', ',');
    }

    // ---------------------------------------------------------------- la red
    static OrtSession crear(OrtEnvironment env, Context ctx, String modo) throws Exception {
        OrtSession.SessionOptions so = new OrtSession.SessionOptions();
        so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        so.setCPUArenaAllocator(false); so.setMemoryPatternOptimization(false);   // gasta mucha menos memoria
        int hilos = Math.max(1, Math.min(Runtime.getRuntime().availableProcessors(), modo.charAt(3) - '0'));
        if (modo.startsWith("xnn")) { HashMap<String, String> op = new HashMap<>(); op.put("intra_op_num_threads", String.valueOf(hilos)); so.addXnnpack(op); so.setIntraOpNumThreads(1); }
        else so.setIntraOpNumThreads(hilos);
        return env.createSession(IA.archivo6(ctx).getAbsolutePath(), so);
    }

    /** Los primeros pedacitos se hacen de maneras distintas y se queda con la más rápida para este celular. */
    static void separar(Context ctx, short[] L, short[] R, int ini, int n, File dir, Mdx.Avance av) throws Exception {
        if (dir.getParentFile() != null) dir.getParentFile().mkdirs();
        long falta = n * 4L * 6 + 60_000_000L - pesoDe(dir), libre = ctx.getFilesDir().getUsableSpace();
        if (libre < falta) throw new Exception("Falta espacio en el celular: se necesitan unos " + (falta >> 20) + " MB libres mientras trabaja (después se borran). Hay " + (libre >> 20) + " MB.");
        OrtEnvironment env = OrtEnvironment.getEnvironment(); SharedPreferences sp = ctx.getSharedPreferences("chp", 0);
        final String[] pruebas = {"cpu4", "cpu8", "xnn4"}; String modo = sp.getString("modoIA6", "");
        final boolean probar = modo.isEmpty(); final int[] vuelta = {0}; final long[] dur = new long[pruebas.length];
        final String[] actual = {probar ? pruebas[0] : modo};
        if (probar) sp.edit().putString("modoIA6", "cpu4").commit();   // si una prueba tumba la app, la próxima vez ya va por la segura
        final OrtSession[] ses = {crear(env, ctx, actual[0])};
        final long[] fm = {1, 2, Seis.LARGO}, fe = {1, 2, Seis.F, Seis.T, 2};
        long t0 = System.currentTimeMillis(); final int[] corridas = {0};
        try {
            new Seis().separar(L, R, ini, n, (mz, es, fr, ti) -> {
                long t = System.currentTimeMillis();
                Map<String, OnnxTensor> en = new HashMap<>();
                try (OnnxTensor a = OnnxTensor.createTensor(env, FloatBuffer.wrap(mz), fm); OnnxTensor b = OnnxTensor.createTensor(env, FloatBuffer.wrap(es), fe)) {
                    en.put("mix", a); en.put("spec", b);
                    try (OrtSession.Result r = ses[0].run(en)) {
                        ((OnnxTensor) r.get("freq").get()).getFloatBuffer().get(fr); ((OnnxTensor) r.get("time").get()).getFloatBuffer().get(ti);
                    }
                }
                corridas[0]++;
                if (probar && vuelta[0] < pruebas.length) {
                    dur[vuelta[0]] = System.currentTimeMillis() - t; vuelta[0]++;
                    String sig;
                    if (vuelta[0] < pruebas.length) sig = pruebas[vuelta[0]];
                    else { int m = 0; for (int i = 1; i < dur.length; i++) if (dur[i] < dur[m]) m = i; sig = pruebas[m]; sp.edit().putString("modoIA6", sig).apply(); Registro.anotar(ctx, "Seis partes: " + dur[0] + " / " + dur[1] + " / " + dur[2] + " ms → " + sig, null); }
                    if (!sig.equals(actual[0])) {
                        ses[0].close(); ses[0] = null;
                        try { ses[0] = crear(env, ctx, sig); actual[0] = sig; }
                        catch (Throwable e) { ses[0] = crear(env, ctx, "cpu4"); actual[0] = "cpu4"; }
                    }
                }
            }, av, dir);
        } finally { if (ses[0] != null) ses[0].close(); }
        if (corridas[0] >= 5) sp.edit().putFloat("vel6", (System.currentTimeMillis() - t0) / 1000f / (corridas[0] * Seis.PASO / 44100f)).apply();
    }
    static long pesoDe(File d) { long s = 0; File[] fs = d.listFiles(); if (fs != null) for (File f : fs) s += f.length(); return s; }

    // ---------------------------------------------------------------- guardar cada parte
    /** Pasa las partes de «dir» a M4A en «dest» (menos las que se digan) y anota las ondas y cuáles casi no suenan. */
    static void guardar(File dir, File dest, int n, String ruta, double desde, boolean conVoz, int base, int ancho, Mdx.Avance av) throws Exception {
        dest.mkdirs(); Exportar.esconder(dest);
        String[] nombre = {"la batería", "el bajo", "lo demás", "la voz", "la guitarra", "el piano"};
        JSONObject o = new JSONObject(), pi = new JSONObject(), su = new JSONObject(); double[] fuerza = new double[6]; double mayor = 1;
        for (int k = 0; k < 6; k++) {
            if (av.cancelado()) throw new InterruptedException();
            final int q = k; final byte[] pic = new byte[PICOS]; final int[] mx = new int[PICOS]; final double[] s2 = {0}; final long[] pos = {0};
            final byte[] b = new byte[2048 * 4];
            File sal = new File(dest, Seis.ARCHIVO[k] + ".m4a"), tmp = new File(dest, Seis.ARCHIVO[k] + ".tmp");
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(new File(dir, k + ".raw")), 1 << 16))) {
                Codificador.Fuente f = (l, r, max) -> {
                    int c = (int) Math.min(Math.min(max, 2048), n - pos[0]); if (c <= 0) return 0;
                    try { in.readFully(b, 0, c * 4); } catch (Exception e) { return 0; }
                    for (int i = 0; i < c; i++) {
                        short a = (short) ((b[4 * i] & 255) | b[4 * i + 1] << 8), d = (short) ((b[4 * i + 2] & 255) | b[4 * i + 3] << 8);
                        l[i] = a / 32768f; r[i] = d / 32768f; s2[0] += (double) a * a + (double) d * d;
                        int z = (int) ((pos[0] + i) * PICOS / n); mx[z] = Math.max(mx[z], Math.max(Math.abs(a), Math.abs(d)));
                    }
                    pos[0] += c; return c;
                };
                Codificador.Avance pa = p -> av.pct(base + (q * 100 + p) * ancho / 600, "Guardando " + nombre[q] + "…");
                if (k == Seis.VOZ && !conVoz) { float[] l = new float[2048], r = new float[2048]; while (f.llenar(l, r, 2048) > 0) { } }
                else { Codificador.guardar(f, n, tmp, k == Seis.BATERIA || k == Seis.DEMAS ? 128 : 96, pa); if (sal.exists()) sal.delete(); if (!tmp.renameTo(sal)) throw new Exception("No se pudo guardar " + nombre[k]); }
            }
            fuerza[k] = Math.sqrt(s2[0] / Math.max(1, 2.0 * n)); mayor = Math.max(mayor, fuerza[k]);
            int top = 1; for (int v : mx) top = Math.max(top, v);
            // la onda se dibuja comparada consigo misma, pero una parte casi muda se ve chiquita
            double tope = Math.max(top, 3000); for (int i = 0; i < PICOS; i++) pic[i] = (byte) (int) (255 * Math.min(1, mx[i] / tope));
            pi.put(Seis.ARCHIVO[k], Base64.encodeToString(pic, Base64.NO_WRAP));
        }
        for (int k = 0; k < 6; k++) su.put(Seis.ARCHIVO[k], fuerza[k] > mayor * 0.03);
        o.put("formato", "ChpCorMus 2 seis partes"); o.put("tamano", new File(ruta).length()); o.put("desde", Corazon.r3(desde)); o.put("duracion", Corazon.r3(n / 44100.0));
        o.put("suena", su); o.put("picos", pi); o.put("ia", "HTDemucs 6s (Meta, MIT)");
        Biblioteca.escribir(new File(dest, "partes.json"), o);
    }

    /** El pedacito de prueba (30 s): separa, guarda y mide. */
    static void pedazo(Context ctx, String ruta, double desde, double seg, Mdx.Avance av) throws Exception {
        av.pct(0, "Abriendo la canción…");
        Cancion c = Lector.leer(ctx, ruta, null, null);
        int n = (int) Math.min(c.n, seg * 44100), ini = (int) Math.max(0, Math.min(c.n - n, desde * 44100));
        File dir = new File(ctx.getFilesDir(), "seis_pedazo"); Corazon.borrar(dir);
        try {
            separar(ctx, c.L, c.R, ini, n, dir, new Mdx.Avance() { public void pct(int p, String q) { av.pct(p * 85 / 100, q); } public boolean cancelado() { return av.cancelado(); } });
            guardar(dir, carpetaPedazo(ruta), n, ruta, ini / 44100.0, true, 85, 15, av);
        } finally { Corazon.borrar(dir); }
        ctx.getSharedPreferences("chp", 0).edit().putFloat("dur_" + ruta.hashCode(), (float) c.duracion()).apply();
        av.pct(100, "¡Listo!");
    }

    /** Lee una parte recién sacada (para la voz). */
    static short[][] leer(File raw, int n) throws Exception {
        short[] l = new short[n], r = new short[n]; byte[] b = new byte[1 << 16]; int i = 0;
        try (DataInputStream in = new DataInputStream(new FileInputStream(raw))) {
            while (i < n) { int c = Math.min(b.length / 4, n - i); in.readFully(b, 0, c * 4);
                for (int j = 0; j < c; j++) { l[i + j] = (short) ((b[4 * j] & 255) | b[4 * j + 1] << 8); r[i + j] = (short) ((b[4 * j + 2] & 255) | b[4 * j + 3] << 8); } i += c; }
        }
        return new short[][]{l, r};
    }
}
