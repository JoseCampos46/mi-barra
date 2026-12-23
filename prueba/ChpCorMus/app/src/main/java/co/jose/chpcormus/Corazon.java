package co.jose.chpcormus;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.FloatBuffer;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/** El corazón: Alex escucha una canción UNA vez y deja todo listo para las demás apps. */
public final class Corazon {
    private Corazon() { }

    public static File analizar(Context ctx, String ruta, Mdx.Avance av) throws Exception {
        final boolean seis = !Fila.modoVoz(ctx, ruta);
        if (seis ? !IA.lista(ctx) : !IA.listaVoz(ctx)) throw new Exception("Primero hay que descargar la IA (una sola vez).");
        // 1) leer
        av.pct(0, "Leyendo la canción…");
        Cancion c = Lector.leer(ctx, ruta, null, (que, p) -> av.pct(p * 8 / 100, "Leyendo la canción…"));
        if (c.n < 44100 * 5) throw new Exception("La canción es muy cortica");
        // v2.0: si ya la conocía, solo se sacan los instrumentos: la voz, la música y las notas que ya hizo no se tocan
        File crudo = new File(ctx.getFilesDir(), "seis_" + Integer.toHexString((ruta + new File(ruta).length()).hashCode()));
        if (seis && Biblioteca.lista(ruta)) {
            Seis6.separar(ctx, c.L, c.R, 0, c.n, crudo, tramo(av, 8, 80));
            Seis6.guardar(crudo, Biblioteca.carpetaDe(ruta), c.n, ruta, 0, false, 88, 12, av);
            anotarSeis(ruta); limpiar(crudo); av.pct(100, "¡Listo!");
            return Biblioteca.carpetaDe(ruta);
        }
        // 2) ritmo y partes (con la canción completa)
        av.pct(8, "Alex escucha el ritmo…");
        c.analizar((que, p) -> av.pct(8 + p * 4 / 100, que));
        // 3) separar la voz con la IA
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        File trozos = new File(Biblioteca.carpetaDe(ruta), "trozos");
        Exportar.esconder(Biblioteca.carpetaDe(ruta));
        // el avance guardado solo sirve si es la misma canción (mismo tamaño)
        File marca = new File(trozos, "tamano.txt"); String tam = String.valueOf(new File(ruta).length());
        try {
            String vieja = "";
            if (marca.exists()) try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(marca))) { String l = br.readLine(); if (l != null) vieja = l.trim(); }
            if (!tam.equals(vieja)) { borrar(trozos); trozos.mkdirs(); try (java.io.FileWriter w = new java.io.FileWriter(marca)) { w.write(tam); } }
        } catch (Exception ignored) { }
        short[][] voz;
        if (seis) { Seis6.separar(ctx, c.L, c.R, 0, c.n, crudo, tramo(av, 12, 58)); voz = Seis6.leer(new File(crudo, Seis.VOZ + ".raw"), c.n); }
        else voz = separar(ctx, env, c.L, c.R, c.n, trozos, av, 12, 63);
        short[] vL = voz[0], vR = voz[1];
        // la pista = canción - voz (en el mismo sitio, para no gastar memoria)
        for (int i = 0; i < c.n; i++) {
            c.L[i] = (short) Math.max(-32767, Math.min(32767, c.L[i] - vL[i]));
            c.R[i] = (short) Math.max(-32767, Math.min(32767, c.R[i] - vR[i]));
        }
        // 4) notas con la IA de Basic Pitch
        byte[] bp = leerAsset(ctx, "nmp.onnx");
        List<NotasIA.Nota> melodia; float[][] notaPista;
        try (OrtSession ses = env.createSession(bp, new OrtSession.SessionOptions())) {
            String entrada = ses.getInputNames().iterator().next();
            NotasIA.ModeloBP mod = (v, nota, ataque) -> {
                try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(v), new long[]{1, NotasIA.VENT, 1});
                     OrtSession.Result r = ses.run(Collections.singletonMap(entrada, t))) {
                    ((OnnxTensor) r.get("StatefulPartitionedCall:1").get()).getFloatBuffer().get(nota);
                    ((OnnxTensor) r.get("StatefulPartitionedCall:2").get()).getFloatBuffer().get(ataque);
                }
            };
            float[] y = NotasIA.a22050(vL, vR, c.n);
            float[][][] pv = NotasIA.correr(y, mod, av, seis ? 70 : 75, seis ? 76 : 82);
            melodia = NotasIA.melodia(pv[0], pv[1], y);
            pv = null;
            float[] yp = NotasIA.a22050(c.L, c.R, c.n);
            notaPista = NotasIA.correr(yp, mod, av, seis ? 76 : 82, seis ? 82 : 90)[0];
        }
        // 5) acordes, tono, partes e instrumentos
        av.pct(seis ? 82 : 90, "Alex identifica acordes e instrumentos…");
        java.util.List<Cancion.Seccion> nuevas = Partes.marcar(c, melodia);
        c.secciones.clear(); c.secciones.addAll(nuevas);
        List<Armonia.Acorde> acordes = Armonia.acordes(notaPista, c.bpm, c.fase0, c.duracion());
        int[] tono = Armonia.tono(acordes, c.duracion(), melodia);
        // 6) guardar
        File d = Biblioteca.carpetaDe(ruta);
        if (!d.exists()) d.mkdirs();
        Exportar.esconder(d);
        final int g0 = seis ? 83 : 92;
        av.pct(g0, "Guardando la pista sin voz…");
        Codificador.guardar(c.L, c.R, c.n, new File(d, "pista.m4a"), 128, p -> av.pct(g0 + p * 3 / 100, "Guardando la pista sin voz…"));
        av.pct(g0 + 3, "Guardando la voz…");
        Codificador.guardar(vL, vR, c.n, new File(d, "voz.m4a"), 96, p -> av.pct(g0 + 3 + p * 2 / 100, "Guardando la voz…"));
        JSONObject o = new JSONObject();
        o.put("formato", "ChpCorMus 1");
        o.put("nombre", c.nombre); o.put("original", ruta); o.put("tamano", new File(ruta).length());
        o.put("duracion", r3(c.duracion())); o.put("bpm", r3(c.bpm)); o.put("fase0", r3(c.fase0));
        JSONObject jt = new JSONObject(); jt.put("raiz", tono[0]); jt.put("menor", tono[1] == 1);
        jt.put("nombre", Armonia.NOTAS[tono[0]] + (tono[1] == 1 ? " menor" : " mayor")); o.put("tono", jt);
        JSONArray partes = new JSONArray(); float[] total = new float[4]; int np = 0;
        for (int i = 0; i < c.secciones.size(); i++) {
            Cancion.Seccion s = c.secciones.get(i);
            double t1 = i + 1 < c.secciones.size() ? c.secciones.get(i + 1).t : c.duracion();
            float[] ins = Armonia.instrumentos(c.L, c.R, vL, vR, notaPista, s.t, t1);
            ins[0] = Partes.vozEn(melodia, s.t, t1);
            JSONObject j = new JSONObject();
            j.put("t", r3(s.t)); j.put("tipo", s.tipo); j.put("nombre", Cancion.NOMBRES[s.tipo]);
            j.put("voz", r2(ins[0])); j.put("bateria", r2(ins[1])); j.put("bajo", r2(ins[2])); j.put("armonia", r2(ins[3]));
            partes.put(j);
            double peso = t1 - s.t; for (int k = 0; k < 4; k++) total[k] += ins[k] * peso; np += peso;
        }
        o.put("partes", partes);
        JSONObject ins = new JSONObject();
        double dur = Math.max(1, c.duracion());
        ins.put("voz", r2(total[0] / dur)); ins.put("bateria", r2(total[1] / dur)); ins.put("bajo", r2(total[2] / dur)); ins.put("armonia", r2(total[3] / dur));
        o.put("instrumentos", ins);
        JSONArray fr = new JSONArray(); for (double t : c.finesFrase) fr.put(r3(t)); o.put("frases", fr);
        JSONArray nt = new JSONArray();
        for (NotasIA.Nota n : melodia) { JSONArray a = new JSONArray(); a.put(r3(n.t0)); a.put(r3(n.t1)); a.put(n.midi); a.put(r2(n.vel)); nt.put(a); }
        o.put("notas", nt);
        JSONArray ac = new JSONArray();
        for (Armonia.Acorde a : acordes) { JSONArray x = new JSONArray(); x.put(r3(a.t)); x.put(a.raiz); x.put(a.menor ? 1 : 0); x.put(a.bajo); ac.put(x); }
        o.put("acordes", ac);
        o.put("ia", (seis ? "HTDemucs 6s" : "UVR MDX-Net Voc_FT") + " + Basic Pitch (Spotify)");
        o.put("fecha", new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date()));
        Biblioteca.escribir(new File(d, "alex.json"), o);
        borrar(trozos);
        if (seis) { Seis6.guardar(crudo, d, c.n, ruta, 0, false, 88, 12, av); anotarSeis(ruta); limpiar(crudo); }
        av.pct(100, "¡Listo!");
        return d;
    }

    static Mdx.Avance tramo(Mdx.Avance av, int base, int ancho) {
        return new Mdx.Avance() { public void pct(int p, String q) { av.pct(base + p * ancho / 100, q); } public boolean cancelado() { return av.cancelado(); } };
    }
    /** Deja dicho en alex.json dónde está cada instrumento, para ChpPercusión, ChpCuerdas y ChpViento. */
    static void anotarSeis(String ruta) throws Exception {
        File j = new File(Biblioteca.carpetaDe(ruta), "alex.json"); JSONObject o = Biblioteca.leer(j), s = new JSONObject();
        for (String n : Seis.ARCHIVO) s.put(n, n + ".m4a");
        o.put("seis", s); Biblioteca.escribir(j, o);
    }
    /** Borra lo de trabajo de esta canción y lo abandonado hace más de 5 días (lo de otra a medio hacer se respeta). */
    static void limpiar(File crudo) {
        borrar(crudo);
        File[] fs = crudo.getParentFile().listFiles((d, n) -> n.startsWith("seis_"));
        if (fs != null) for (File f : fs) if (f.isDirectory() && System.currentTimeMillis() - f.lastModified() > 5 * 86400000L) borrar(f);
    }

    /** La IA de la voz. La primera vez Alex prueba dos maneras de trabajar (procesador normal y XNNPACK)
     *  y se queda con la más rápida para este celular. */
    /** Solo el pedazo entre los limitadores (rápido): devuelve la voz {vL, vR}. */
    public static short[][] separarPedazo(Context ctx, short[] L, short[] R, int n, Mdx.Avance av) throws Exception {
        if (!IA.lista(ctx) && !IA.listaVoz(ctx)) throw new Exception("Primero hay que descargar la IA (una sola vez).");
        if (!IA.listaVoz(ctx)) {   // v2.0: con el cerebro de seis también sale la voz
            File t = new File(ctx.getFilesDir(), "seis_pedazo"); borrar(t);
            try { Seis6.separar(ctx, L, R, 0, n, t, av); return Seis6.leer(new File(t, Seis.VOZ + ".raw"), n); } finally { borrar(t); }
        }
        return separar(ctx, OrtEnvironment.getEnvironment(), L, R, n, null, av, 0, 100);
    }

    static short[][] separar(Context ctx, OrtEnvironment env, short[] L, short[] R, int n, File trozos, Mdx.Avance av, int base, int ancho) throws Exception {
        android.content.SharedPreferences sp = ctx.getSharedPreferences("chp", 0);
        String modo = sp.getString("modoIA", "cpu");
        final int hilos = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors()));
        final String[] actual = {modo.isEmpty() ? "xnn" : modo};
        final OrtSession[] ses = {crear(env, ctx, actual[0], hilos)};
        if (ses[0] == null) { actual[0] = "cpu"; ses[0] = crear(env, ctx, "cpu", hilos); sp.edit().putString("modoIA", "cpu").apply(); }
        final long[] forma = {1, 4, Mdx.DIMF, Mdx.DIMT};
        final int[] vuelta = {0}; final long[] tiempo = new long[2]; final boolean probar = modo.isEmpty() && actual[0].equals("xnn");
        try {
            Mdx mdx = new Mdx();
            return mdx.separar(L, R, n, (in, out) -> {
                long t0 = System.currentTimeMillis();
                try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(in), forma);
                     OrtSession.Result r = ses[0].run(Collections.singletonMap("input", t))) {
                    ((OnnxTensor) r.get(0)).getFloatBuffer().get(out);
                }
                long dt = System.currentTimeMillis() - t0;
                if (probar && vuelta[0] < 2) {
                    tiempo[vuelta[0]] = dt;
                    if (vuelta[0] == 0) { ses[0].close(); ses[0] = crear(env, ctx, "cpu", hilos); actual[0] = "cpu"; }
                    else {
                        String mejor = tiempo[0] < tiempo[1] ? "xnn" : "cpu";
                        sp.edit().putString("modoIA", mejor).apply();
                        if (mejor.equals("xnn")) { ses[0].close(); ses[0] = crear(env, ctx, "xnn", hilos); actual[0] = "xnn"; }
                    }
                }
                vuelta[0]++;
            }, new Mdx.Avance() {
                public void pct(int p, String q) { av.pct(base + p * ancho / 100, q + (actual[0].equals("xnn") ? "  ⚡" : "")); }
                public boolean cancelado() { return av.cancelado(); }
            }, trozos);
        } finally { if (ses[0] != null) ses[0].close(); }
    }

    static OrtSession crear(OrtEnvironment env, Context ctx, String modo, int hilos) {
        try {
            OrtSession.SessionOptions so = new OrtSession.SessionOptions();
            so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            so.setCPUArenaAllocator(false); so.setMemoryPatternOptimization(false);   // v2.0: mucha menos memoria (antes el celular la cerraba)
            if (modo.equals("xnn")) {
                java.util.HashMap<String, String> op = new java.util.HashMap<>();
                op.put("intra_op_num_threads", String.valueOf(hilos));
                so.addXnnpack(op);
                so.setIntraOpNumThreads(1);
            } else so.setIntraOpNumThreads(hilos);
            return env.createSession(IA.archivo(ctx).getAbsolutePath(), so);
        } catch (Throwable e) {
            if (modo.equals("xnn")) return null;
            throw new RuntimeException(e);
        }
    }

    static void borrar(File d) { File[] fs = d.listFiles(); if (fs != null) for (File f : fs) f.delete(); d.delete(); }

    static double r3(double x) { return Math.round(x * 1000) / 1000.0; }
    static double r2(double x) { return Math.round(x * 100) / 100.0; }

    static byte[] leerAsset(Context c, String n) throws Exception {
        try (InputStream in = c.getAssets().open(n)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int k;
            while ((k = in.read(b)) > 0) bo.write(b, 0, k); return bo.toByteArray();
        }
    }
}
