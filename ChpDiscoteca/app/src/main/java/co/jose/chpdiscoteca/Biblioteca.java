package co.jose.chpdiscoteca;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Todas las canciones de las carpetas escogidas, con sus ritmos, listas y favoritas. */
public class Biblioteca {

    public static volatile List<Cancion> todas = new ArrayList<>();
    public static volatile boolean cargada;
    static JSONObject arreglos = new JSONObject();  // ruta → {r: ritmo, a: cantante, y: año}  (lo que usted o Gemini corrigió)
    static JSONObject oidas = new JSONObject();     // ruta → {n: veces, f: favorita}
    static JSONObject listas = new JSONObject();    // nombre → [rutas]

    public static Uri uri(Cancion c) { return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.id); }

    /** Carpetas del celular que tienen música, con cuántas canciones. Las de más música van primero. */
    public static List<Map.Entry<String, Integer>> carpetas(Context c) {
        Map<String, Integer> m = new HashMap<>();
        for (Cancion x : leer(c, null)) m.merge(x.carpeta, 1, Integer::sum);
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        return l;
    }

    static List<Cancion> leer(Context c, Set<String> solo) {
        List<Cancion> r = new ArrayList<>();
        List<String> col = new ArrayList<>(java.util.Arrays.asList("_id", "_data", "title", "artist", "album", "year", "duration", "date_added", "_size"));
        if (Build.VERSION.SDK_INT >= 30) col.add("genre");
        try (Cursor q = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, col.toArray(new String[0]), null, null, "title")) {
            while (q != null && q.moveToNext()) {
                Cancion x = new Cancion();
                x.id = q.getLong(0);
                x.ruta = nn(q.getString(1));
                x.duracion = q.getLong(6);
                if (x.ruta.isEmpty() || x.duracion < 30000) continue;   // pitos, notas de voz cortas y timbres no son canciones
                int s = x.ruta.lastIndexOf('/');
                x.carpeta = s > 0 ? x.ruta.substring(0, s) : "/";
                if (solo != null && !solo.contains(x.carpeta)) continue;
                x.titulo = nn(q.getString(2));
                x.artista = nn(q.getString(3));
                x.album = nn(q.getString(4));
                x.anio = q.getInt(5);
                x.agregada = q.getLong(7);
                x.peso = q.getLong(8);
                if (solo != null) {
                    Ritmos.porNombre(x);
                    Ritmos.clasificar(x, col.size() > 9 ? nn(q.getString(9)) : "");
                }
                r.add(x);
            }
        } catch (Exception ignored) { }
        return r;
    }

    static String nn(String s) { return s == null ? "" : s.trim(); }

    /** Se corre en un hilo aparte. */
    public static synchronized void cargar(Context c) {
        arreglos = Datos.json(c, "arreglos.json");
        oidas = Datos.json(c, "oidas.json");
        listas = Datos.json(c, "listas.json");
        List<Cancion> l = leer(c, Datos.carpetas(c));
        etiquetas(c, l);
        for (Cancion x : l) aplicar(x);
        l.sort((a, b) -> Ritmos.limpio(a.titulo).compareTo(Ritmos.limpio(b.titulo)));
        todas = l;
        cargada = true;
    }

    /** Año y ritmo escritos dentro del MP3, cuando Android no los vio. Cada archivo se lee una sola vez. */
    static void etiquetas(Context c, List<Cancion> l) {
        JSONObject s = Datos.json(c, "etiquetas.json");
        boolean nuevas = false;
        for (Cancion x : l) {
            if (x.anio > 0 && !x.duda || !x.ruta.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")) continue;
            try {
                JSONObject j = s.optJSONObject(x.ruta);
                if (j == null) {
                    Etiquetas e = Etiquetas.leer(c.getContentResolver().openInputStream(uri(x)));
                    j = new JSONObject().put("y", e.anio).put("r", e.ritmo);
                    s.put(x.ruta, j);
                    nuevas = true;
                }
                if (x.anio == 0) x.anio = j.optInt("y");
                if (x.duda && !j.optString("r").isEmpty()) Ritmos.clasificar(x, j.optString("r"));
            } catch (Exception ignored) { }
        }
        if (nuevas) Datos.json(c, "etiquetas.json", s);
    }

    static void aplicar(Cancion x) {
        JSONObject a = arreglos.optJSONObject(x.ruta);
        if (a != null) {
            if (!a.optString("a").isEmpty()) x.artista = a.optString("a");
            if (a.optInt("y") > 0) x.anio = a.optInt("y");
            if (!a.optString("r").isEmpty()) { x.ritmo = a.optString("r"); x.duda = a.optBoolean("d"); }
        }
        JSONObject o = oidas.optJSONObject(x.ruta);
        if (o != null) { x.veces = o.optInt("n"); x.favorita = o.optBoolean("f"); }
    }

    public static synchronized void corregir(Context c, Cancion x, String ritmo, String artista, int anio, boolean duda) {
        try {
            JSONObject a = arreglos.optJSONObject(x.ruta);
            if (a == null) a = new JSONObject();
            if (ritmo != null && !ritmo.isEmpty()) a.put("r", ritmo).put("d", duda);
            if (artista != null && !artista.isEmpty()) a.put("a", artista);
            if (anio > 0) a.put("y", anio);
            arreglos.put(x.ruta, a);
            aplicar(x);
        } catch (Exception ignored) { }
    }
    public static synchronized void guardarArreglos(Context c) { Datos.json(c, "arreglos.json", arreglos); }

    static synchronized void anotar(Context c, Cancion x) {
        try { oidas.put(x.ruta, new JSONObject().put("n", x.veces).put("f", x.favorita)); } catch (Exception ignored) { }
        Datos.json(c, "oidas.json", oidas);
    }
    public static void oida(Context c, Cancion x) { x.veces++; anotar(c, x); }
    public static void favorita(Context c, Cancion x) { x.favorita = !x.favorita; anotar(c, x); }

    // ------------------------------------------------ grupos

    public interface Clave { String de(Cancion c); }

    public static Map<String, List<Cancion>> grupos(Clave k) {
        Map<String, List<Cancion>> m = new TreeMap<>((a, b) -> { int r = Ritmos.limpio(a).compareTo(Ritmos.limpio(b)); return r != 0 ? r : a.compareTo(b); });
        for (Cancion c : todas) m.computeIfAbsent(k.de(c), z -> new ArrayList<>()).add(c);
        return m;
    }
    public static String ritmoDe(Cancion c) { return c.ritmo.isEmpty() ? "Sin ritmo todavía" : c.ritmo; }

    /** Ritmos ordenados por cantidad, dejando los que faltan al final. */
    public static Map<String, List<Cancion>> ritmos() {
        List<Map.Entry<String, List<Cancion>>> l = new ArrayList<>(grupos(Biblioteca::ritmoDe).entrySet());
        l.sort((a, b) -> { boolean x = a.getKey().startsWith("Sin ritmo"), y = b.getKey().startsWith("Sin ritmo"); return x != y ? (x ? 1 : -1) : b.getValue().size() - a.getValue().size(); });
        Map<String, List<Cancion>> m = new LinkedHashMap<>();
        for (Map.Entry<String, List<Cancion>> e : l) m.put(e.getKey(), e.getValue());
        return m;
    }

    static int ordenEpoca(String e) {
        if (e.equals("Sin fecha")) return 9999;
        if (e.startsWith("Antes")) return 0;
        if (e.startsWith("De 2020")) return 2020;
        int n = Integer.parseInt(e.replaceAll("[^0-9]", ""));
        return n < 100 ? 1900 + n : n;
    }
    public static Map<String, List<Cancion>> epocas() {
        Map<String, List<Cancion>> g = grupos(Cancion::epoca), m = new LinkedHashMap<>();
        List<String> k = new ArrayList<>(g.keySet());
        k.sort((a, b) -> ordenEpoca(a) - ordenEpoca(b));
        for (String s : k) m.put(s, g.get(s));
        return m;
    }

    /** Botones de «Ármeme una lista de», solo con lo que de verdad hay. */
    public static Map<String, List<Cancion>> familias() {
        Map<String, List<Cancion>> m = new LinkedHashMap<>();
        List<Cancion> v = new ArrayList<>();
        for (Cancion c : todas) if (Ritmos.vieja(c)) v.add(c);
        if (!v.isEmpty()) m.put("Música vieja", v);
        for (Map.Entry<String, List<String>> f : Ritmos.FAMILIAS.entrySet()) {
            List<Cancion> l = new ArrayList<>();
            for (Cancion c : todas) if (f.getValue().contains(c.ritmo)) l.add(c);
            if (!l.isEmpty()) m.put(f.getKey(), l);
        }
        List<Cancion> fav = favoritas();
        if (!fav.isEmpty()) m.put("Mis favoritas", fav);
        if (!todas.isEmpty()) m.put("De todo un poco", todas);
        return m;
    }

    public static List<Cancion> favoritas() { List<Cancion> l = new ArrayList<>(); for (Cancion c : todas) if (c.favorita) l.add(c); return l; }
    public static List<Cancion> masOidas() {
        List<Cancion> l = new ArrayList<>();
        for (Cancion c : todas) if (c.veces > 0) l.add(c);
        l.sort((a, b) -> b.veces - a.veces);
        return l.size() > 100 ? l.subList(0, 100) : l;
    }
    public static List<Cancion> recientes() {
        List<Cancion> l = new ArrayList<>(todas);
        l.sort((a, b) -> Long.compare(b.agregada, a.agregada));
        return l.size() > 100 ? new ArrayList<>(l.subList(0, 100)) : l;
    }
    /** Mismo título, mismo cantante y casi la misma duración. */
    public static List<Cancion> repetidas() {
        List<Cancion> r = new ArrayList<>();
        for (List<Cancion> g : grupos(c -> Ritmos.limpio(c.titulo) + "|" + Ritmos.limpio(c.artista)).values()) {
            if (g.size() < 2) continue;
            for (Cancion a : g) for (Cancion b : g) if (a != b && Math.abs(a.duracion - b.duracion) < 4000) { r.add(a); break; }
        }
        return r;
    }

    // ------------------------------------------------ listas de reproducción

    public static List<String> nombresListas() {
        List<String> l = new ArrayList<>();
        for (java.util.Iterator<String> i = listas.keys(); i.hasNext(); ) l.add(i.next());
        Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
        return l;
    }
    public static List<Cancion> lista(String nombre) {
        Map<String, Cancion> por = new HashMap<>();
        for (Cancion c : todas) por.put(c.ruta, c);
        List<Cancion> l = new ArrayList<>();
        JSONArray a = listas.optJSONArray(nombre);
        if (a != null) for (int i = 0; i < a.length(); i++) { Cancion c = por.get(a.optString(i)); if (c != null) l.add(c); }
        return l;
    }
    /** Guarda la lista y deja una copia .m3u que abre cualquier reproductor. */
    public static synchronized void guardarLista(Context c, String nombre, List<Cancion> l) {
        JSONArray a = new JSONArray();
        StringBuilder s = new StringBuilder("#EXTM3U\n");
        for (Cancion x : l) { a.put(x.ruta); s.append("#EXTINF:").append(x.duracion / 1000).append(',').append(x.artista.isEmpty() ? "" : x.artista + " - ").append(x.titulo).append('\n').append(x.ruta).append('\n'); }
        try { listas.put(nombre, a); } catch (Exception ignored) { }
        Datos.json(c, "listas.json", listas);
        // Algunos Android no dejan guardar .m3u en Descargas: ahí queda como texto
        if (!Datos.texto(archivo(c, nombre, ".m3u"), s.toString())) Datos.texto(archivo(c, nombre, ".txt"), s.toString());
    }
    public static synchronized void borrarLista(Context c, String nombre) {
        listas.remove(nombre);
        Datos.json(c, "listas.json", listas);
        archivo(c, nombre, ".m3u").delete();
        archivo(c, nombre, ".txt").delete();
    }
    static File archivo(Context c, String nombre, String fin) { return new File(Datos.carpeta(c), "Listas/" + nombre.replaceAll("[\\\\/:*?\"<>|]", "_") + fin); }

    /** Al azar, pero sin dos seguidas del mismo cantante cuando se puede. */
    public static List<Cancion> alAzar(List<Cancion> l) {
        List<Cancion> r = new ArrayList<>(l);
        Collections.shuffle(r);
        for (int i = 1; i < r.size(); i++) {
            if (r.get(i).artista.isEmpty() || !r.get(i).artista.equals(r.get(i - 1).artista)) continue;
            for (int j = i + 1; j < r.size(); j++) if (!r.get(j).artista.equals(r.get(i - 1).artista)) { Collections.swap(r, i, j); break; }
        }
        return r;
    }
}
