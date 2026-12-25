package co.jose.mibarra;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Versión 69: la ruta fija del navegador propio de ChpGPS.
 * Con internet se saca UNA vez (servidor gratis OSRM) y se baja el plano de la franja de la ruta
 * (calles con su nombre, sitios importantes y barrios, de OpenStreetMap). Después se navega sin internet.
 */
final class RutaFija {

    /** Un paso de la ruta: girar, glorieta, llegar… */
    static final class Paso {
        double lat, lon; String tipo, mod, calle; int salida; int idx; double dist;
    }
    static final class Via { String nombre, tipo; float[] xy; float minx, miny, maxx, maxy; }
    static final class Sitio { String clase, nombre; double lat, lon; float x, y; }

    String nombre = "";
    double destLat, destLon;
    long creada;
    double distancia, duracion;
    double lat0, lon0;               // origen del plano (metros)
    double[] la, lo;                 // la ruta
    float[] rx, ry;                  // la ruta en metros
    double[] acum;                   // distancia acumulada
    final List<Paso> pasos = new ArrayList<>();
    final List<Via> vias = new ArrayList<>();
    final List<Sitio> sitios = new ArrayList<>();
    final List<Sitio> barrios = new ArrayList<>();

    interface Avance { void dice(String s); }

    // ---------------- metros ----------------
    float mx(double lon) { return (float) ((lon - lon0) * Math.cos(Math.toRadians(lat0)) * 111320.0); }
    float my(double lat) { return (float) ((lat - lat0) * 110540.0); }

    // ---------------- bajar ----------------
    static RutaFija bajar(Context c, double oLat, double oLon, double dLat, double dLon, String nombre, Avance av) throws Exception {
        av.dice("Sacando la ruta…");
        String u = String.format(Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=polyline6&steps=true",
                oLon, oLat, dLon, dLat);
        JSONObject r = new JSONObject(leer(u, null));
        if (!"Ok".equals(r.optString("code"))) throw new Exception("No se encontró camino hasta ese lugar");
        JSONObject ruta = r.getJSONArray("routes").getJSONObject(0);
        JSONObject j = new JSONObject();
        j.put("nombre", nombre);
        j.put("destLat", dLat);
        j.put("destLon", dLon);
        j.put("creada", System.currentTimeMillis());
        j.put("distancia", ruta.optDouble("distance"));
        j.put("duracion", ruta.optDouble("duration"));
        List<double[]> pts = polilinea(ruta.getString("geometry"), 1e6);
        JSONArray rr = new JSONArray();
        for (double[] p : pts) { rr.put(red(p[0])); rr.put(red(p[1])); }
        j.put("ruta", rr);
        JSONArray pasos = new JSONArray();
        JSONArray legs = ruta.getJSONArray("legs");
        for (int L = 0; L < legs.length(); L++) {
            JSONArray st = legs.getJSONObject(L).getJSONArray("steps");
            for (int i = 0; i < st.length(); i++) {
                JSONObject s = st.getJSONObject(i);
                JSONObject m = s.getJSONObject("maneuver");
                JSONArray loc = m.getJSONArray("location");
                JSONObject p = new JSONObject();
                p.put("lat", loc.getDouble(1));
                p.put("lon", loc.getDouble(0));
                p.put("tipo", m.optString("type"));
                p.put("mod", m.optString("modifier"));
                p.put("salida", m.optInt("exit", 0));
                p.put("calle", s.optString("name"));
                pasos.put(p);
            }
        }
        j.put("pasos", pasos);

        // El plano de la franja: puntos de la ruta cada ~300 m, por tandas
        List<double[]> muestra = new ArrayList<>();
        double ac = 0;
        double[] ant = null;
        for (double[] p : pts) {
            if (ant == null) { muestra.add(p); ant = p; continue; }
            ac += distancia(ant[0], ant[1], p[0], p[1]);
            ant = p;
            if (ac >= 300) { muestra.add(p); ac = 0; }
        }
        muestra.add(pts.get(pts.size() - 1));
        JSONArray vias = new JSONArray(), sitios = new JSONArray(), barrios = new JSONArray();
        Set<Long> ya = new HashSet<>();
        int tandas = (muestra.size() + 59) / 60;
        for (int t = 0; t < tandas; t++) {
            av.dice("Bajando el plano " + (t + 1) + " de " + tandas + "…");
            StringBuilder poly = new StringBuilder();
            for (int i = t * 60; i < Math.min(muestra.size(), (t + 1) * 60 + 1); i++) {
                if (poly.length() > 0) poly.append(',');
                poly.append(String.format(Locale.US, "%.5f,%.5f", muestra.get(i)[0], muestra.get(i)[1]));
            }
            String P = poly.toString();
            String q = "[out:json][timeout:90];("
                    + "way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$\"](around:250," + P + ");"
                    + "nwr[\"amenity\"~\"^(fuel|bank|atm|hospital|clinic|restaurant|fast_food|cafe|pharmacy|police)$\"](around:400," + P + ");"
                    + "nwr[\"shop\"~\"^(car_repair|motorcycle|motorcycle_repair|tyres)$\"](around:400," + P + ");"
                    + "node[\"barrier\"=\"toll_booth\"](around:300," + P + ");"
                    + "nwr[\"tourism\"~\"^(hotel|motel|guest_house)$\"](around:400," + P + ");"
                    + "node[\"place\"~\"^(neighbourhood|suburb|quarter|village|town|city|hamlet)$\"](around:1500," + P + ");"
                    + ");out geom qt;";
            JSONObject o;
            try { o = new JSONObject(leer("https://overpass-api.de/api/interpreter", "data=" + URLEncoder.encode(q, "UTF-8"))); }
            catch (Exception e) { o = new JSONObject(leer("https://overpass.kumi.systems/api/interpreter", "data=" + URLEncoder.encode(q, "UTF-8"))); }
            JSONArray el = o.optJSONArray("elements");
            if (el == null) continue;
            for (int i = 0; i < el.length(); i++) {
                JSONObject e = el.getJSONObject(i);
                long id = e.optLong("id") * 4 + ("node".equals(e.optString("type")) ? 1 : 2);
                if (!ya.add(id)) continue;
                JSONObject tg = e.optJSONObject("tags");
                if (tg == null) tg = new JSONObject();
                double cla = e.optDouble("lat", Double.NaN), clo = e.optDouble("lon", Double.NaN);
                JSONArray geo = e.optJSONArray("geometry");
                if (geo != null && Double.isNaN(cla)) {
                    double sa = 0, so = 0; int n = 0;
                    for (int k = 0; k < geo.length(); k++) { JSONObject g = geo.optJSONObject(k); if (g == null) continue; sa += g.optDouble("lat"); so += g.optDouble("lon"); n++; }
                    if (n > 0) { cla = sa / n; clo = so / n; }
                }
                if (tg.has("highway") && geo != null && "way".equals(e.optString("type"))) {
                    JSONObject v = new JSONObject();
                    v.put("n", tg.optString("name", tg.optString("ref", "")));
                    v.put("t", tg.optString("highway"));
                    JSONArray p = new JSONArray();
                    for (int k = 0; k < geo.length(); k++) { JSONObject g = geo.optJSONObject(k); if (g == null) continue; p.put(red(g.optDouble("lat"))); p.put(red(g.optDouble("lon"))); }
                    v.put("p", p);
                    vias.put(v);
                } else if (tg.has("place")) {
                    if (Double.isNaN(cla) || !tg.has("name")) continue;
                    JSONObject b = new JSONObject();
                    b.put("n", tg.optString("name")); b.put("lat", red(cla)); b.put("lon", red(clo)); b.put("k", tg.optString("place"));
                    barrios.put(b);
                } else {
                    if (Double.isNaN(cla)) continue;
                    String k = tg.has("amenity") ? tg.optString("amenity") : tg.has("shop") ? "taller" : tg.has("barrier") ? "peaje" : "hotel";
                    JSONObject s = new JSONObject();
                    s.put("k", clase(k)); s.put("n", tg.optString("name", "")); s.put("lat", red(cla)); s.put("lon", red(clo));
                    sitios.put(s);
                }
            }
        }
        j.put("vias", vias);
        j.put("sitios", sitios);
        j.put("barrios", barrios);
        guardar(c, j);
        return desde(j);
    }

    static String clase(String k) {
        switch (k) {
            case "fuel": return "gasolinera";
            case "bank": case "atm": return "banco";
            case "hospital": case "clinic": return "hospital";
            case "restaurant": case "fast_food": case "cafe": return "comedero";
            case "pharmacy": return "drogueria";
            case "police": return "policia";
            default: return k;
        }
    }

    static String icono(String clase) {
        switch (clase) {
            case "gasolinera": return "⛽";
            case "banco": return "🏦";
            case "hospital": return "🏥";
            case "comedero": return "🍽";
            case "drogueria": return "💊";
            case "policia": return "👮";
            case "taller": return "🔧";
            case "peaje": return "🚧";
            case "hotel": return "🛏";
            default: return "📍";
        }
    }

    // ---------------- guardar / cargar ----------------
    static File carpeta(Context c) { File d = new File(c.getFilesDir(), "rutasfijas"); d.mkdirs(); return d; }

    static String archivo(String nombre) {
        String s = nombre.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
        return (s.isEmpty() ? "Ruta" : s) + ".json.gz";
    }

    static void guardar(Context c, JSONObject j) throws Exception {
        byte[] d = j.toString().getBytes(StandardCharsets.UTF_8);
        File f = new File(carpeta(c), archivo(j.optString("nombre")));
        try (OutputStream o = new GZIPOutputStream(new FileOutputStream(f))) { o.write(d); }
        // copia para él, en Descargas/MiBarra/GPS/Rutas (comprimida: pesa poco)
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (OutputStream o = new GZIPOutputStream(b)) { o.write(d); }
            Direcciones.escribirEnDescargas(c, "GPS/Rutas", archivo(j.optString("nombre")), "application/gzip", b.toByteArray());
        } catch (Exception ignored) {}
    }

    /** La última ruta guardada que llega a ese punto (para usarla sin internet). */
    static RutaFija buscar(Context c, double dLat, double dLon) {
        File[] fs = carpeta(c).listFiles();
        RutaFija mejor = null;
        if (fs == null) return null;
        for (File f : fs) {
            try {
                RutaFija r = cargar(f);
                if (distancia(r.destLat, r.destLon, dLat, dLon) < 80 && (mejor == null || r.creada > mejor.creada)) mejor = r;
            } catch (Exception ignored) {}
        }
        return mejor;
    }

    static RutaFija cargar(File f) throws Exception {
        try (InputStream in = new GZIPInputStream(new FileInputStream(f))) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[32768]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return desde(new JSONObject(o.toString("UTF-8")));
        }
    }

    static RutaFija desde(JSONObject j) throws Exception {
        RutaFija r = new RutaFija();
        r.nombre = j.optString("nombre");
        r.destLat = j.optDouble("destLat"); r.destLon = j.optDouble("destLon");
        r.creada = j.optLong("creada");
        r.distancia = j.optDouble("distancia"); r.duracion = j.optDouble("duracion");
        JSONArray rr = j.getJSONArray("ruta");
        int n = rr.length() / 2;
        r.la = new double[n]; r.lo = new double[n];
        for (int i = 0; i < n; i++) { r.la[i] = rr.getDouble(2 * i); r.lo[i] = rr.getDouble(2 * i + 1); }
        r.lat0 = r.la[0]; r.lon0 = r.lo[0];
        r.rx = new float[n]; r.ry = new float[n]; r.acum = new double[n];
        for (int i = 0; i < n; i++) {
            r.rx[i] = r.mx(r.lo[i]); r.ry[i] = r.my(r.la[i]);
            if (i > 0) r.acum[i] = r.acum[i - 1] + Math.hypot(r.rx[i] - r.rx[i - 1], r.ry[i] - r.ry[i - 1]);
        }
        JSONArray ps = j.getJSONArray("pasos");
        int desdeIdx = 0;
        for (int i = 0; i < ps.length(); i++) {
            JSONObject o = ps.getJSONObject(i);
            Paso p = new Paso();
            p.lat = o.getDouble("lat"); p.lon = o.getDouble("lon");
            p.tipo = o.optString("tipo"); p.mod = o.optString("mod"); p.salida = o.optInt("salida"); p.calle = o.optString("calle");
            float px = r.mx(p.lon), py = r.my(p.lat);
            int best = desdeIdx; double bd = Double.MAX_VALUE;
            for (int k = desdeIdx; k < n; k++) {
                double d = Math.hypot(r.rx[k] - px, r.ry[k] - py);
                if (d < bd) { bd = d; best = k; }
                if (bd < 3 && d > 200) break;
            }
            p.idx = best; p.dist = r.acum[best];
            desdeIdx = best;
            r.pasos.add(p);
        }
        JSONArray vs = j.optJSONArray("vias");
        if (vs != null) for (int i = 0; i < vs.length(); i++) {
            JSONObject o = vs.getJSONObject(i);
            JSONArray p = o.getJSONArray("p");
            Via v = new Via();
            v.nombre = o.optString("n"); v.tipo = o.optString("t");
            v.xy = new float[p.length()];
            v.minx = v.miny = Float.MAX_VALUE; v.maxx = v.maxy = -Float.MAX_VALUE;
            for (int k = 0; k + 1 < p.length(); k += 2) {
                float x = r.mx(p.getDouble(k + 1)), y = r.my(p.getDouble(k));
                v.xy[k] = x; v.xy[k + 1] = y;
                v.minx = Math.min(v.minx, x); v.maxx = Math.max(v.maxx, x);
                v.miny = Math.min(v.miny, y); v.maxy = Math.max(v.maxy, y);
            }
            r.vias.add(v);
        }
        JSONArray ss = j.optJSONArray("sitios");
        if (ss != null) for (int i = 0; i < ss.length(); i++) {
            JSONObject o = ss.getJSONObject(i);
            Sitio s = new Sitio();
            s.clase = o.optString("k"); s.nombre = o.optString("n"); s.lat = o.optDouble("lat"); s.lon = o.optDouble("lon");
            s.x = r.mx(s.lon); s.y = r.my(s.lat);
            r.sitios.add(s);
        }
        JSONArray bs = j.optJSONArray("barrios");
        if (bs != null) for (int i = 0; i < bs.length(); i++) {
            JSONObject o = bs.getJSONObject(i);
            Sitio s = new Sitio();
            s.clase = o.optString("k"); s.nombre = o.optString("n"); s.lat = o.optDouble("lat"); s.lon = o.optDouble("lon");
            s.x = r.mx(s.lon); s.y = r.my(s.lat);
            r.barrios.add(s);
        }
        return r;
    }

    // ---------------- ayudas ----------------
    static double red(double v) { return Math.round(v * 1e5) / 1e5; }

    static double distancia(double a1, double o1, double a2, double o2) {
        double R = 6371000, dA = Math.toRadians(a2 - a1), dO = Math.toRadians(o2 - o1);
        double h = Math.sin(dA / 2) * Math.sin(dA / 2) + Math.cos(Math.toRadians(a1)) * Math.cos(Math.toRadians(a2)) * Math.sin(dO / 2) * Math.sin(dO / 2);
        return 2 * R * Math.asin(Math.sqrt(h));
    }

    static List<double[]> polilinea(String s, double factor) {
        List<double[]> out = new ArrayList<>();
        int i = 0, lat = 0, lon = 0;
        while (i < s.length()) {
            int b, sh = 0, res = 0;
            do { b = s.charAt(i++) - 63; res |= (b & 0x1f) << sh; sh += 5; } while (b >= 0x20);
            lat += ((res & 1) != 0 ? ~(res >> 1) : (res >> 1));
            sh = 0; res = 0;
            do { b = s.charAt(i++) - 63; res |= (b & 0x1f) << sh; sh += 5; } while (b >= 0x20);
            lon += ((res & 1) != 0 ? ~(res >> 1) : (res >> 1));
            out.add(new double[]{lat / factor, lon / factor});
        }
        return out;
    }

    static String leer(String url, String post) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setRequestProperty("User-Agent", "ChpGPS (app personal)");
        if (post != null) {
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream o = c.getOutputStream()) { o.write(post.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("El servidor respondió " + code);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[32768]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    // ---------------- textos de los pasos ----------------
    static String flecha(Paso p) {
        if ("roundabout".equals(p.tipo) || "rotary".equals(p.tipo)) return "⟳";
        if ("arrive".equals(p.tipo)) return "🏁";
        String m = p.mod == null ? "" : p.mod;
        switch (m) {
            case "left": case "sharp left": return "↰";
            case "right": case "sharp right": return "↱";
            case "slight left": return "↖";
            case "slight right": return "↗";
            case "uturn": return "⮌";
            default: return "↑";
        }
    }

    static String frase(Paso p) {
        String calle = p.calle == null || p.calle.isEmpty() ? "" : " por " + p.calle;
        if ("roundabout".equals(p.tipo) || "rotary".equals(p.tipo))
            return "En la glorieta, tome la salida " + Math.max(1, p.salida) + calle;
        if ("arrive".equals(p.tipo)) return "Llegó a su destino";
        if ("depart".equals(p.tipo)) return "Arranque" + calle;
        String m = p.mod == null ? "" : p.mod;
        switch (m) {
            case "left": return "Gire a la izquierda" + calle;
            case "right": return "Gire a la derecha" + calle;
            case "sharp left": return "Gire cerrado a la izquierda" + calle;
            case "sharp right": return "Gire cerrado a la derecha" + calle;
            case "slight left": return "Tome levemente a la izquierda" + calle;
            case "slight right": return "Tome levemente a la derecha" + calle;
            case "uturn": return "Dé la vuelta en U" + calle;
            default: return "Siga derecho" + calle;
        }
    }

    /** Los pasos que no piden hacer nada (siga derecho por la misma vía) no se anuncian. */
    static boolean anunciable(Paso p) {
        if ("depart".equals(p.tipo) || "exit roundabout".equals(p.tipo) || "exit rotary".equals(p.tipo)) return false;
        if (("new name".equals(p.tipo) || "continue".equals(p.tipo)) && (p.mod == null || p.mod.equals("straight") || p.mod.isEmpty())) return false;
        return true;
    }
}
