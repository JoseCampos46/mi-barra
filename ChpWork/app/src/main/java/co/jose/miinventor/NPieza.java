package co.jose.miinventor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * v8.8 · La pieza del corazón nuevo: Boceto 1 + extrusión, y encima las perforaciones,
 * cada una con su propio boceto sobre la cara de arriba o la de abajo.
 */
final class NPieza {

    static final int ARRIBA = 0, ABAJO = 1, LADO = 2;

    static final class Perf {
        NBoceto bos;
        int cara;           // ARRIBA o ABAJO
        boolean pasante;
        double prof;
        int tipo;           // v9.1: 0 simple · 1 avellanado · 2 roscado
        int op;             // v9.4: 0 perforación · 1 elevación (sube «prof» mm hacia afuera)
        int lado;           // v9.2: si cara == LADO, el número del lado del contorno (de la punta lado a la punta lado+1)
        String rosca = "";  // ej. M8

        String texto() {
            StringBuilder s = new StringBuilder(op == 1 ? "" : "Perforación ");
            String forma = "";
            for (NBoceto.Ent e : bos.ents) {
                if (e.tipo == NBoceto.CIR) { forma = "Ø" + NBoceto.n(e.d); break; }
                if (e.tipo == NBoceto.REC) { forma = NBoceto.n(Math.abs(e.w)) + "×" + NBoceto.n(Math.abs(e.h)); break; }
            }
            if (tipo == 2) forma = rosca + " roscado (broca " + forma + ")";
            else if (tipo == 1) forma = forma + " avellanado 90°";
            if (op == 1) s.append("⬆ Elevación ").append(forma).append(" · sube ").append(NBoceto.n(prof)).append(" mm");
            else s.append(forma).append(pasante ? " · pasante" : " × " + NBoceto.n(prof) + " mm");
            s.append(cara == ARRIBA ? " · cara de arriba" : cara == ABAJO ? " · cara de abajo" : " · lado " + (lado + 1));
            return s.toString();
        }
    }

    String nombre = "";
    NBoceto base = new NBoceto();
    double alto = 15;
    int color = 0xFF5B8FD6;
    int material = 0;    // v9.1: índice en MATERIALES
    final java.util.HashMap<String, float[]> planoOff = new java.util.HashMap<>();
    /** v9.7 · Notas con directriz en el plano: {x, y} en la hoja (punta de la flecha) y el texto. */
    final java.util.ArrayList<float[]> notaPt = new java.util.ArrayList<>();
    final java.util.ArrayList<String> notaTx = new java.util.ArrayList<>();   // v9.2: cotas del plano corridas a mano

    static final String[] MATERIALES = {"Acero (hierro)", "Acero inoxidable", "Aluminio", "Madera pino", "MDF", "Acrílico", "Madera plástica", "Bronce"};
    static final double[] DENSIDAD = {7.85, 8.0, 2.70, 0.50, 0.75, 1.19, 0.95, 8.5};   // g/cm³

    /** v9.1 · Volumen en mm³ (base menos huecos y perforaciones). */
    double volumen() {
        if (contorno == null) return 0;
        double a = Math.abs(NBoceto.area(contorno));
        for (double[][] h : huecosBase) a -= Math.abs(NBoceto.area(h));
        double v = a * alto;
        for (Perf f : perfs) for (double[][] h : huecos(f)) {
            if (f.op == 1) v += Math.abs(NBoceto.area(h)) * f.prof;
            else v -= Math.abs(NBoceto.area(h)) * (f.pasante ? alto : Math.min(f.prof, alto));
        }
        return Math.max(0, v);
    }

    double pesoKg() { return volumen() / 1000.0 * DENSIDAD[Math.max(0, Math.min(material, DENSIDAD.length - 1))] / 1000.0; }
    final ArrayList<Perf> perfs = new ArrayList<>();

    // lo que sale de construir()
    double[][] contorno;                                   // CCW
    final ArrayList<double[][]> huecosBase = new ArrayList<>();   // CW no importa: se ordenan al dibujar

    /** Arma el contorno y los huecos con el Boceto 1. Devuelve el aviso de error o null. */
    String construir() {
        ArrayList<double[]> sueltas = new ArrayList<>();
        List<double[][]> ls = base.lazos(sueltas);
        if (ls.isEmpty()) return sueltas.isEmpty() ? "No hay ninguna figura cerrada en el boceto" : "Las líneas no cierran: revise las puntas marcadas en rojo";
        double[][] mayor = null;
        double am = -1;
        for (double[][] l : ls) { double a = Math.abs(NBoceto.area(l)); if (a > am) { am = a; mayor = l; } }
        contorno = NBoceto.ccw(mayor);
        huecosBase.clear();
        for (double[][] l : ls) {
            if (l == mayor) continue;
            double[] c = NBoceto.centroide(l);
            if (NBoceto.dentro(contorno, c[0], c[1])) huecosBase.add(NBoceto.ccw(l));
        }
        return null;
    }

    /** Huecos de una perforación (cada figura cerrada de su boceto). */
    static List<double[][]> huecos(Perf p) {
        ArrayList<double[][]> r = new ArrayList<>();
        for (double[][] l : p.bos.lazos(null)) r.add(NBoceto.ccw(l));
        return r;
    }

    /** Boceto nuevo sobre una cara: lleva el borde y los huecos que ya se ven en esa cara. */
    NBoceto bocetoCara(int cara) {
        NBoceto b = new NBoceto();
        b.contorno = contorno;
        b.huecosCara.addAll(huecosBase);
        for (Perf p : perfs) if (p.op == 0 && p.cara != LADO && (p.pasante || p.cara == cara)) b.huecosCara.addAll(huecos(p));
        return b;
    }

    // ---------------- v9.2 · caras de los lados ----------------
    // En el lado i: u corre por el lado (de la punta i a la i+1), v sube (0 abajo, alto arriba).

    double largoLado(int i) {
        double[] a = contorno[i], b = contorno[(i + 1) % contorno.length];
        return Math.hypot(b[0] - a[0], b[1] - a[1]);
    }

    /** Boceto sobre la cara del lado i: un rectángulo largo × alto, con los huecos que ya tiene ese lado. */
    NBoceto bocetoLado(int i, int saltar) {
        NBoceto b = new NBoceto();
        double L = largoLado(i);
        b.contorno = new double[][]{{0, 0}, {L, 0}, {L, alto}, {0, alto}};
        for (int j = 0; j < perfs.size(); j++) {
            Perf p = perfs.get(j);
            if (j != saltar && p.op == 0 && p.cara == LADO && p.lado == i) b.huecosCara.addAll(huecos(p));
        }
        return b;
    }

    /** Punto (u, v) del lado i → punto 3D, metido «t» mm hacia adentro de la pieza. */
    double[] enLado(int i, double u, double v, double t) {
        double[] a = contorno[i], b = contorno[(i + 1) % contorno.length];
        double L = Math.max(1e-9, Math.hypot(b[0] - a[0], b[1] - a[1]));
        double ex = (b[0] - a[0]) / L, ey = (b[1] - a[1]) / L;
        double nx = ey, ny = -ex;                          // normal hacia afuera (contorno contra las manecillas)
        return new double[]{a[0] + ex * u - nx * t, a[1] + ey * u - ny * t, v};
    }

    /** Hasta dónde llega un hueco pasante desde el lado i en la posición u: el otro borde de la pieza. */
    double fondoPasante(int i, double u) {
        double[] p = enLado(i, u, 0, 0), q = enLado(i, u, 0, 1);
        double dx = q[0] - p[0], dy = q[1] - p[1];
        double mejor = -1;
        int n = contorno.length;
        for (int k = 0; k < n; k++) {
            if (k == i) continue;
            double[] a = contorno[k], b = contorno[(k + 1) % n];
            double ex = b[0] - a[0], ey = b[1] - a[1];
            double den = dx * ey - dy * ex;
            if (Math.abs(den) < 1e-12) continue;
            double t = ((a[0] - p[0]) * ey - (a[1] - p[1]) * ex) / den;
            double w = ((a[0] - p[0]) * dy - (a[1] - p[1]) * dx) / den;
            if (t > 1e-6 && w >= -1e-9 && w <= 1 + 1e-9 && (mejor < 0 || t < mejor)) mejor = t;
        }
        return mejor < 0 ? 10 : mejor;
    }

    double[] caja() {
        return contorno == null ? new double[]{0, 0, 100, 100} : NBoceto.caja(contorno);
    }

    // ---------------- archivo ----------------

    JSONObject json() throws Exception {
        JSONObject o = new JSONObject();
        o.put("tipo", "chpwork-pieza");
        o.put("version", 1);
        o.put("nombre", nombre);
        o.put("alto", alto);
        o.put("color", color);
        o.put("material", material);
        if (!planoOff.isEmpty()) {
            JSONObject po = new JSONObject();
            for (java.util.Map.Entry<String, float[]> e : planoOff.entrySet()) po.put(e.getKey(), e.getValue()[0] + "," + e.getValue()[1]);
            o.put("planoOff", po);
        }
        if (!notaTx.isEmpty()) {
            JSONArray na = new JSONArray();
            for (int i = 0; i < notaTx.size(); i++) {
                JSONObject q = new JSONObject();
                q.put("x", notaPt.get(i)[0]); q.put("y", notaPt.get(i)[1]); q.put("t", notaTx.get(i));
                na.put(q);
            }
            o.put("notasPlano", na);
        }
        o.put("base", base.json());
        JSONArray a = new JSONArray();
        for (Perf p : perfs) {
            JSONObject q = new JSONObject();
            q.put("bos", p.bos.json());
            q.put("cara", p.cara);
            q.put("pasante", p.pasante);
            q.put("prof", p.prof);
            if (p.tipo != 0) { q.put("tipo", p.tipo); q.put("rosca", p.rosca); }
            if (p.cara == LADO) q.put("lado", p.lado);
            if (p.op != 0) q.put("op", p.op);
            a.put(q);
        }
        o.put("perfs", a);
        return o;
    }

    static NPieza deJson(JSONObject o) {
        NPieza p = new NPieza();
        p.nombre = o.optString("nombre", "");
        p.alto = o.optDouble("alto", 15);
        p.color = o.optInt("color", 0xFF5B8FD6);
        p.material = o.optInt("material", 0);
        JSONArray na = o.optJSONArray("notasPlano");
        if (na != null) for (int i = 0; i < na.length(); i++) {
            JSONObject q = na.optJSONObject(i);
            if (q == null) continue;
            p.notaPt.add(new float[]{(float) q.optDouble("x", 0), (float) q.optDouble("y", 0)});
            p.notaTx.add(q.optString("t", ""));
        }
        JSONObject po = o.optJSONObject("planoOff");
        if (po != null) for (java.util.Iterator<String> it = po.keys(); it.hasNext(); ) {
            String k = it.next();
            String[] v = po.optString(k, "0,0").split(",");
            try { p.planoOff.put(k, new float[]{Float.parseFloat(v[0]), Float.parseFloat(v[1])}); } catch (Exception ignored) { }
        }
        p.base = NBoceto.deJson(o.optJSONObject("base"));
        JSONArray a = o.optJSONArray("perfs");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject q = a.optJSONObject(i);
            if (q == null) continue;
            Perf f = new Perf();
            f.bos = NBoceto.deJson(q.optJSONObject("bos"));
            f.cara = q.optInt("cara", ARRIBA);
            f.pasante = q.optBoolean("pasante", false);
            f.prof = q.optDouble("prof", 10);
            f.tipo = q.optInt("tipo", 0);
            f.rosca = q.optString("rosca", "");
            f.lado = q.optInt("lado", 0);
            f.op = q.optInt("op", 0);
            p.perfs.add(f);
        }
        p.construir();
        return p;
    }
}
