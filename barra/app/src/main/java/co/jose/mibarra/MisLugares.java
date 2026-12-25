package co.jose.mibarra;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Versión 55: los lugares que él guarda a propósito (💾 Guardar donde estoy o ⭐ Guardar este destino).
 * Aparte de las direcciones buscadas, para que la lista no se llene de basura.
 * Copia legible en Descargas/MiBarra/GPS/Mis lugares.txt y la foto del mapa en Descargas/MiBarra/GPS/Fotos.
 */
final class MisLugares {

    private MisLugares() {}

    private static File archivo(Context c) { return new File(c.getFilesDir(), "gps_lugares.json"); }

    static synchronized JSONArray lista(Context c) {
        try {
            File f = archivo(c);
            if (f.exists()) return new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
        return new JSONArray();
    }

    static synchronized void guardar(Context c, JSONArray a) {
        try { Files.write(archivo(c).toPath(), a.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {}
        StringBuilder sb = new StringBuilder("MIS LUGARES GUARDADOS (ChpGPS)\n\n");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            sb.append(i + 1).append(". ").append(x.optString("nombre")).append("\n");
            if (!x.optString("dir").isEmpty()) sb.append("   ").append(x.optString("dir")).append("\n");
            if (!x.optString("lugar").isEmpty()) sb.append("   ").append(x.optString("lugar")).append("\n");
            if (!x.optString("calles").isEmpty()) sb.append("   🧭 ").append(x.optString("calles")).append("\n");
            sb.append("   ").append(new java.text.SimpleDateFormat("dd/MM/yyyy h:mm a", Locale.US).format(new java.util.Date(x.optLong("cuando"))));
            sb.append(String.format(Locale.US, "\n   https://maps.google.com/?q=%.6f,%.6f\n\n", x.optDouble("lat"), x.optDouble("lon")));
        }
        Direcciones.escribirEnDescargas(c, "GPS", "Mis lugares.txt", "text/plain", sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Lo pone de primero; si ya había uno en el mismo punto (a menos de ~10 m) con el mismo nombre, lo reemplaza. */
    static synchronized long agregar(Context c, String nombre, String dir, String lugar, String calles, double lat, double lon) {
        long ahora = System.currentTimeMillis();
        try {
            JSONArray viejo = lista(c), nuevo = new JSONArray();
            JSONObject o = new JSONObject();
            o.put("nombre", nombre);
            o.put("dir", dir == null ? "" : dir.replace("# #", "#"));
            o.put("lugar", lugar == null ? "" : lugar);
            o.put("calles", calles == null ? "" : calles);
            o.put("lat", lat);
            o.put("lon", lon);
            o.put("cuando", ahora);
            nuevo.put(o);
            for (int i = 0; i < viejo.length(); i++) {
                JSONObject x = viejo.getJSONObject(i);
                if (Math.abs(x.optDouble("lat") - lat) < 1e-4 && Math.abs(x.optDouble("lon") - lon) < 1e-4
                        && x.optString("nombre").equalsIgnoreCase(nombre)) continue;
                nuevo.put(x);
            }
            guardar(c, nuevo);
        } catch (Exception ignored) {}
        return ahora;
    }

    /** Versión 66: le pone las calles y carreras a un lugar ya guardado (se buscan después, con internet). */
    static synchronized void ponerCalles(Context c, double lat, double lon, String nombre, String calles) {
        try {
            JSONArray a = lista(c);
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (Math.abs(x.optDouble("lat") - lat) < 1e-6 && Math.abs(x.optDouble("lon") - lon) < 1e-6
                        && x.optString("nombre").equals(nombre)) { x.put("calles", calles); guardar(c, a); return; }
            }
        } catch (Exception ignored) {}
    }

    /** Versión 69: corregir el nombre de un lugar guardado. */
    static synchronized void renombrar(Context c, long cuando, String nuevo) {
        try {
            JSONArray a = lista(c);
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (x.optLong("cuando") == cuando) { x.put("nombre", nuevo); guardar(c, a); return; }
            }
        } catch (Exception ignored) {}
    }

    /** Versión 68: para Claude solo el nombre y las coordenadas (lo demás va por WhatsApp con la foto). */
    static String paraClaude(JSONObject x) {
        return "📍 " + x.optString("nombre") + String.format(Locale.US, "\nCoordenadas: %.6f, %.6f", x.optDouble("lat"), x.optDouble("lon"));
    }

    /** Versión 68: una sola lista. Los lugares de la lista vieja (lugares.tsv) se pasan aquí una sola vez. */
    static synchronized void pasarViejos(Context c) {
        if (c.getSharedPreferences("barra", Context.MODE_PRIVATE).getBoolean("lugaresViejosPasados", false)) return;
        try {
            File f = new File(c.getFilesDir(), "lugares.tsv");
            if (f.exists()) {
                java.util.List<String> filas = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                java.util.Collections.reverse(filas);   // agregar() pone de primero: así quedan en el mismo orden
                for (String fila : filas) {
                    String[] p = fila.split("\t", -1);
                    if (p.length < 7) continue;
                    double la = Double.NaN, lo = Double.NaN;
                    try { la = Double.parseDouble(p[2]); lo = Double.parseDouble(p[3]); } catch (Exception ignored) {}
                    if (Double.isNaN(la)) { double[] ll = ParadasActivity.coordenadas(p[4]); if (ll != null) { la = ll[0]; lo = ll[1]; } }
                    if (Double.isNaN(la)) continue;
                    agregar(c, p[1].isEmpty() ? "Lugar" : p[1], p[5], "", "", la, lo);
                }
            }
        } catch (Exception ignored) {}
        c.getSharedPreferences("barra", Context.MODE_PRIVATE).edit().putBoolean("lugaresViejosPasados", true).apply();
    }

    static synchronized void borrar(Context c, long cuando) {
        JSONArray a = lista(c), n = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && x.optLong("cuando") != cuando) n.put(x);
        }
        guardar(c, n);
    }
}
