package co.jose.chpdiscoteca;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** La letra: primero la que trae el archivo; si no, una página gratis donde la gente las comparte (LRCLIB). */
public class Letras {

    public static class Renglon { public final int ms; public final String t; Renglon(int ms, String t) { this.ms = ms; this.t = t; } }

    static File archivo(Context c, Cancion x) { File d = new File(c.getFilesDir(), "letras"); d.mkdirs(); return new File(d, Integer.toHexString((Ritmos.limpio(x.artista) + "|" + Ritmos.limpio(x.titulo)).hashCode()) + ".txt"); }

    /** "" si no hay en el archivo ni guardada. En un hilo aparte. */
    public static String guardada(Context c, Cancion x) {
        File f = archivo(c, x);
        if (f.exists()) try { String s = Datos.todo(new FileInputStream(f)).trim(); if (!s.isEmpty()) return s; } catch (Exception ignored) { }
        try { File l = new File(x.ruta.replaceAll("\\.[^.]+$", ".lrc")); if (l.canRead()) return Datos.todo(new FileInputStream(l)).trim(); } catch (Exception ignored) { }
        try (InputStream in = c.getContentResolver().openInputStream(Biblioteca.uri(x))) { return x.peso > 40_000_000 ? "" : dentro(leer(in, x.ruta.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3") ? 3_000_000 : 40_000_000)); } catch (Throwable e) { return ""; }
    }
    static byte[] leer(InputStream in, int tope) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] q = new byte[65536]; int n;
        while (b.size() < tope && (n = in.read(q)) > 0) b.write(q, 0, n);
        return b.toByteArray();
    }
    /** Busca la letra metida en el MP3 (USLT) o en el M4A. */
    static String dentro(byte[] b) {
        if (b.length > 10 && b[0] == 'I' && b[1] == 'D' && b[2] == '3') {
            int v = b[3], fin = Math.min(b.length, 10 + Etiquetas.suave(b, 6)), p = 10;
            if (v > 2 && (b[5] & 0x40) != 0) p += v == 4 ? Etiquetas.suave(b, 10) : Etiquetas.grande(b, 10, 4) + 4;
            int cab = v == 2 ? 6 : 10;
            while (p + cab < fin && b[p] != 0) {
                String id = new String(b, p, v == 2 ? 3 : 4, StandardCharsets.ISO_8859_1);
                int t = v == 2 ? Etiquetas.grande(b, p + 3, 3) : v == 4 ? Etiquetas.suave(b, p + 4) : Etiquetas.grande(b, p + 4, 4);
                if (t <= 0 || p + cab + t > fin) break;
                if ((id.equals("USLT") || id.equals("ULT")) && t > 6) {
                    int a = p + cab, e = b[a], i = a + 4, z = a + t;
                    boolean dos = e == 1 || e == 2;
                    while (i < z && !(b[i] == 0 && (!dos || i + 1 < z && b[i + 1] == 0 && (i - a) % 2 == 0))) i++;     // salta la descripción
                    i += dos ? 2 : 1;
                    Charset c = e == 1 ? StandardCharsets.UTF_16 : e == 2 ? StandardCharsets.UTF_16BE : e == 3 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
                    if (i < z) { String s = new String(b, i, z - i, c).replace("\0", "").replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').trim(); if (s.length() > 20) return s; }
                }
                p += cab + t;
            }
            return "";
        }
        for (int i = 4; i + 24 < b.length; i++) if (b[i] == (byte) 0xA9 && b[i + 1] == 'l' && b[i + 2] == 'y' && b[i + 3] == 'r' && b[i + 8] == 'd' && b[i + 9] == 'a' && b[i + 10] == 't' && b[i + 11] == 'a') {
            int t = Etiquetas.grande(b, i + 4, 4) - 16;
            if (t > 0 && i + 20 + t <= b.length) return new String(b, i + 20, t, StandardCharsets.UTF_8).replace('\r', '\n').trim();
        }
        return "";
    }

    static byte[] bajar(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(12000); h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "ChpDiscoteca/" + Datos.VERSION + " (Android; uso personal)");
        try {
            int c = h.getResponseCode();
            if (c == 404) throw new java.io.FileNotFoundException();
            if (c >= 300) throw new Exception("La página respondió con el código " + c);
            return leer(h.getInputStream(), 12_000_000);
        } finally { h.disconnect(); }
    }

    /** "" si nadie la ha compartido. */
    public static String buscar(Context c, Cancion x) throws Exception {
        String u = "https://lrclib.net/api/search?track_name=" + URLEncoder.encode(x.titulo.replaceAll("\\s*[\\(\\[].*", ""), "UTF-8") + (x.artista.isEmpty() ? "" : "&artist_name=" + URLEncoder.encode(x.artista, "UTF-8"));
        JSONArray a;
        try { a = new JSONArray(new String(bajar(u), "UTF-8")); } catch (java.io.FileNotFoundException e) { return ""; }
        String mejor = ""; double nota = 1e9;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            double d = Math.abs(o.optDouble("duration", 0) - x.duracion / 1000.0);
            String si = o.isNull("syncedLyrics") ? "" : o.optString("syncedLyrics"), no = o.isNull("plainLyrics") ? "" : o.optString("plainLyrics");
            boolean pega = !si.isEmpty() && d <= 4;       // los tiempos solo sirven si es la misma grabación
            String l = pega ? si : no;
            double n = d + (pega ? 0 : 30);
            if (!l.trim().isEmpty() && n < nota) { nota = n; mejor = l.trim(); }
        }
        if (!mejor.isEmpty()) guardar(c, x, mejor);
        return mejor;
    }
    public static void guardar(Context c, Cancion x, String s) { Datos.texto(archivo(c, x), s); }

    static final Pattern HORA = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    /** Renglones con su tiempo; ms = -1 cuando la letra no trae tiempos. */
    public static List<Renglon> renglones(String s) {
        List<Renglon> l = new ArrayList<>();
        boolean con = HORA.matcher(s).find();
        for (String r : s.split("\n", -1)) {
            if (!con) { l.add(new Renglon(-1, r.trim())); continue; }
            Matcher m = HORA.matcher(r);
            List<Integer> t = new ArrayList<>(); int fin = 0;
            while (m.find()) { String f = m.group(3); int ms = f == null ? 0 : (int) (Double.parseDouble("0." + f) * 1000); t.add((Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2))) * 1000 + ms); fin = m.end(); }
            for (int q : t) l.add(new Renglon(q, r.substring(fin).trim()));
        }
        if (con) l.sort((a, b) -> a.ms - b.ms);
        return l;
    }
}
