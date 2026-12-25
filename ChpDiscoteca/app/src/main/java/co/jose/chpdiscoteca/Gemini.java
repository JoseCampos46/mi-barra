package co.jose.chpdiscoteca;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Averigua ritmo, cantante y año de las canciones dudosas. A Gemini solo le van los nombres, nunca los audios. */
public class Gemini {

    static final String[] MODELOS = {"gemini-flash-latest", "gemini-3.5-flash", "gemini-2.5-flash"};
    public interface Aviso { void van(int hechas, int total); }

    /** Devuelve cuántas quedaron arregladas. Se corre en un hilo aparte. */
    public static int averiguar(Context c, List<Cancion> dudosas, Aviso av) throws Exception {
        int bien = 0;
        final int LOTE = 40;
        for (int p = 0; p < dudosas.size(); p += LOTE) {
            List<Cancion> l = dudosas.subList(p, Math.min(dudosas.size(), p + LOTE));
            StringBuilder s = new StringBuilder("Estas son canciones de un celular en Colombia. Para cada una diga el ritmo, el cantante y el año del disco original. "
                    + "El ritmo tiene que ser exactamente uno de estos: " + String.join(", ", Ritmos.TODOS) + ". "
                    + "Responda SOLO un arreglo JSON de objetos con: \"n\" (el número), \"ritmo\", \"cantante\", \"anio\" (número, 0 si no lo sabe), \"seguro\" (0 a 100). "
                    + "No invente: si no conoce la canción, ponga seguro en 0.\n");
            for (int i = 0; i < l.size(); i++) {
                Cancion x = l.get(i);
                s.append(i).append(". ").append(x.artista.isEmpty() ? "" : x.artista + " - ").append(x.titulo).append(" (carpeta ").append(x.carpeta.substring(x.carpeta.lastIndexOf('/') + 1)).append(")\n");
            }
            JSONArray r = new JSONArray(preguntar(c, s.toString()));
            for (int i = 0; i < r.length(); i++) {
                JSONObject j = r.optJSONObject(i);
                if (j == null) continue;
                int n = j.optInt("n", -1), seg = j.optInt("seguro");
                if (n < 0 || n >= l.size() || seg < 40) continue;
                Cancion x = l.get(n);
                String rit = Ritmos.normalizar(j.optString("ritmo"));
                int y = j.optInt("anio");
                if (!x.duda) { if (x.anio == 0 && y > 1900 && y < 2100) { Biblioteca.corregir(c, x, null, null, y, false); bien++; } continue; }
                if (rit.isEmpty()) continue;
                Biblioteca.corregir(c, x, rit, x.artista.isEmpty() ? j.optString("cantante") : null, x.anio == 0 && y > 1900 && y < 2100 ? y : 0, seg < 70);
                bien++;
            }
            Biblioteca.guardarArreglos(c);
            av.van(Math.min(dudosas.size(), p + LOTE), dudosas.size());
        }
        return bien;
    }

    static String preguntar(Context c, String texto) throws Exception {
        String clave = Datos.leer(c, "gemini");
        if (clave.isEmpty()) throw new Exception("Falta la clave gratis de Gemini. Póngala en el menú ☰.");
        JSONObject cuerpo = new JSONObject();
        cuerpo.put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", texto)))));
        cuerpo.put("generationConfig", new JSONObject().put("temperature", 0.1).put("responseMimeType", "application/json"));
        byte[] datos = cuerpo.toString().getBytes("UTF-8");
        List<String> probar = new ArrayList<>();
        String antes = Datos.leer(c, "gemini_modelo");
        if (!antes.isEmpty()) probar.add(antes);
        for (String m : MODELOS) if (!probar.contains(m)) probar.add(m);
        String error = "sin respuesta";
        try {
            for (String mo : probar) {
                HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + mo + ":generateContent").openConnection();
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setConnectTimeout(15000);
                h.setReadTimeout(90000);
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                h.setRequestProperty("x-goog-api-key", clave);
                try (OutputStream os = h.getOutputStream()) { os.write(datos); }
                int code = h.getResponseCode();
                String t = Datos.todo(code < 400 ? h.getInputStream() : h.getErrorStream());
                h.disconnect();
                if (code == 429) throw new Exception("Gemini dice que ya se gastó el cupo gratis por ahora. Lo que alcanzó a averiguar quedó guardado; siga más tarde.");
                if (code == 400 && t.contains("API key") || code == 401 || code == 403) throw new Exception("La clave de Gemini no sirve. Revísela en el menú ☰.");
                if (code >= 300) { error = "código " + code; continue; }
                JSONArray ps = new JSONObject(t).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < ps.length(); i++) if (!ps.getJSONObject(i).optBoolean("thought")) b.append(ps.getJSONObject(i).optString("text"));
                int a = b.indexOf("["), z = b.lastIndexOf("]");
                if (a < 0 || z <= a) { error = "respuesta rara"; continue; }
                Datos.guardar(c, "gemini_modelo", mo);
                return b.substring(a, z + 1);
            }
        } catch (java.net.UnknownHostException e) { throw new Exception("No hay internet para averiguar los ritmos.");
        } catch (java.net.SocketTimeoutException e) { throw new Exception("Gemini se demoró mucho. Intente otra vez."); }
        throw new Exception("No pude hablar con Gemini (" + error + ").");
    }
}
