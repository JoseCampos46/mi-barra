package co.jose.chpdiscoteca;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
                x.titulo0 = nn(q.getString(2));
                x.artista0 = nn(q.getString(3));
                x.album = nn(q.getString(4));
                if (x.album.equals(x.carpeta.substring(x.carpeta.lastIndexOf('/') + 1))) x.album = "";     // Android pone la carpeta cuando el disco no trae álbum
                x.anio0 = q.getInt(5);
                x.agregada = q.getLong(7);
                x.peso = q.getLong(8);
                if (col.size() > 9) x.etiqueta = nn(q.getString(9));
                r.add(x);
            }
        } catch (Exception ignored) { }
        return r;
    }

    static String nn(String s) { return s == null ? "" : s.trim(); }

    // ------------------------------------------------ la lista guardada: así entra de una vez

    static final int FORMATO = 1, SABER = 11;     // SABER sube cuando la app aprende ritmos o cantantes nuevos

    static File guardada(Context c) { return new File(c.getFilesDir(), "biblioteca.dat"); }
    public static boolean hayGuardada(Context c) { return guardada(c).exists(); }

    static synchronized void guardar(Context c) {
        File t = new File(c.getFilesDir(), "biblioteca.nuevo");
        try (DataOutputStream o = new DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(t), 65536))) {
            o.writeInt(FORMATO); o.writeInt(SABER); o.writeInt(todas.size());
            for (Cancion x : todas) {
                o.writeLong(x.id); o.writeLong(x.duracion); o.writeLong(x.agregada); o.writeLong(x.peso); o.writeInt(x.anio0); o.writeInt(x.anio); o.writeBoolean(x.duda);
                for (String s : new String[]{x.ruta, x.titulo, x.artista, x.album, x.ritmo, x.titulo0, x.artista0, x.etiqueta}) o.writeUTF(s.length() > 4000 ? s.substring(0, 4000) : s);
            }
        } catch (Exception e) { return; }
        t.renameTo(guardada(c));
    }

    /** Abre la lista que ya estaba organizada, sin buscar nada en el celular. false si no hay. En un hilo aparte. */
    public static synchronized boolean abrir(Context c) {
        if (cargada) return true;
        leerAjustes(c);
        List<Cancion> l = new ArrayList<>();
        int saber;
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(guardada(c)), 65536))) {
            if (in.readInt() != FORMATO) return false;
            saber = in.readInt();
            for (int n = in.readInt(); n > 0; n--) {
                Cancion x = new Cancion();
                x.id = in.readLong(); x.duracion = in.readLong(); x.agregada = in.readLong(); x.peso = in.readLong(); x.anio0 = in.readInt(); x.anio = in.readInt(); x.duda = in.readBoolean();
                x.ruta = in.readUTF(); x.titulo = in.readUTF(); x.artista = in.readUTF(); x.album = in.readUTF(); x.ritmo = in.readUTF(); x.titulo0 = in.readUTF(); x.artista0 = in.readUTF(); x.etiqueta = in.readUTF();
                x.carpeta = x.ruta.lastIndexOf('/') > 0 ? x.ruta.substring(0, x.ruta.lastIndexOf('/')) : "/";
                l.add(x);
            }
        } catch (Exception e) { return false; }
        if (saber != SABER) Ritmos.organizar(l, l);
        publicar(l);
        if (saber != SABER) guardar(c);
        return true;
    }
    static void leerAjustes(Context c) {
        arreglos = Datos.json(c, "arreglos.json");
        oidas = Datos.json(c, "oidas.json");
        listas = Datos.json(c, "listas.json");
        Datos.noSon.addAll(Datos.prefs(c).getStringSet("no_son", new java.util.HashSet<>()));
        aprendido = Datos.json(c, "aprendido.json");
        JSONObject q = aprendido.optJSONObject("cantantes"), j = aprendido.optJSONObject("juntados");
        if (q != null) for (java.util.Iterator<String> i = q.keys(); i.hasNext(); ) { String k = i.next(); Nombres.ensenar(k, q.optString(k)); }
        if (j != null) for (java.util.Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); Nombres.juntar(k, j.optString(k)); }
    }
    static void publicar(List<Cancion> l) {
        for (Cancion x : l) { aplicar(x); x.armarClave(); }
        Map<Cancion, String> k = new java.util.IdentityHashMap<>();
        for (Cancion x : l) k.put(x, Ritmos.limpio(x.titulo));
        l.sort((a, b) -> k.get(a).compareTo(k.get(b)));
        todas = l;
        cargada = true;
    }

    /**
     * El botón Actualizar: mira solo las carpetas escogidas, deja quieto lo viejo y organiza lo nuevo.
     * Devuelve {cuántas llegaron, cuántas ya no están}. En un hilo aparte.
     */
    public static synchronized int[] actualizar(Context c) {
        if (!cargada && !abrir(c)) leerAjustes(c);
        Map<String, Cancion> antes = new HashMap<>();
        for (Cancion x : todas) antes.put(x.ruta, x);
        List<Cancion> l = leer(c, Datos.carpetas(c)), nuevas = new ArrayList<>(), quedan = new ArrayList<>();
        for (Cancion x : l) {
            Cancion v = antes.remove(x.ruta);
            if (v != null && v.peso == x.peso) { v.id = x.id; v.agregada = x.agregada; quedan.add(v); } else { nuevas.add(x); quedan.add(x); }
        }
        // las que cambiaron de carpeta conservan lo suyo: favoritas, estrellas, correcciones y listas
        Map<String, Cancion> perdidas = new HashMap<>();
        for (Cancion v : antes.values()) perdidas.put(v.ruta.substring(v.ruta.lastIndexOf('/') + 1) + "|" + v.peso, v);
        boolean mudo = false;
        for (Cancion x : nuevas) { Cancion v = perdidas.get(x.ruta.substring(x.ruta.lastIndexOf('/') + 1) + "|" + x.peso); if (v != null) { mudar(c, v.ruta, x.ruta); mudo = true; } }
        if (mudo) { Datos.json(c, "arreglos.json", arreglos); Datos.json(c, "oidas.json", oidas); Datos.json(c, "listas.json", listas); }
        int fuera = antes.size();
        etiquetas(c, nuevas);
        Ritmos.organizar(nuevas, quedan);
        // la canción que suena sigue siendo la misma en la lista
        publicar(quedan);
        guardar(c);
        return new int[]{nuevas.size(), fuera};
    }
    static void mudar(Context c, String de, String a) {
        try {
            if (arreglos.has(de)) arreglos.put(a, arreglos.remove(de));
            if (oidas.has(de)) oidas.put(a, oidas.remove(de));
            Medidas.Una u = Medidas.TODAS.get(de);
            if (u != null) Medidas.anotar(c, a, u);
            for (String n : nombresListas()) { JSONArray l = listas.optJSONArray(n); if (l != null) for (int i = 0; i < l.length(); i++) if (de.equals(l.optString(i))) l.put(i, a); }
        } catch (Exception ignored) { }
    }

    /** Vuelve a acomodar todo con lo que usted acaba de enseñar. No lee los archivos. En un hilo aparte. */
    public static synchronized void reorganizar(Context c) {
        List<Cancion> l = new ArrayList<>(todas);
        Ritmos.organizar(l, l);
        publicar(l);
        guardar(c);
    }

    static JSONObject aprendido = new JSONObject();   // {cantantes: {nombre: ritmo}, juntados: {otro nombre: nombre}}

    public static synchronized void ensenar(Context c, String cantante, String ritmo, Cancion menos) {
        try {
            JSONObject q = aprendido.optJSONObject("cantantes");
            if (q == null) aprendido.put("cantantes", q = new JSONObject());
            q.put(cantante, ritmo);
            Datos.json(c, "aprendido.json", aprendido);
            Nombres.ensenar(cantante, ritmo);
            for (Cancion x : todas) if (x != menos && x.artista.equals(cantante)) { JSONObject a = arreglos.optJSONObject(x.ruta); if (a != null) { a.remove("r"); a.remove("d"); } }
            guardarArreglos(c);
        } catch (Exception ignored) { }
    }
    public static synchronized void juntar(Context c, List<String> otros, String nombre) {
        try {
            JSONObject q = aprendido.optJSONObject("juntados");
            if (q == null) aprendido.put("juntados", q = new JSONObject());
            for (String o : otros) if (!o.equals(nombre)) { q.put(o, nombre); Nombres.juntar(o, nombre); }
            Datos.json(c, "aprendido.json", aprendido);
            for (Cancion x : todas) { JSONObject a = arreglos.optJSONObject(x.ruta); if (a != null && otros.contains(a.optString("a"))) a.put("a", nombre); }
            guardarArreglos(c);
        } catch (Exception ignored) { }
    }

    /** Año y ritmo escritos dentro del MP3, cuando Android no los vio. */
    static void etiquetas(Context c, List<Cancion> l) {
        JSONObject s = Datos.json(c, "etiquetas.json");    // lo que ya había leído la v1.0
        for (Cancion x : l) {
            if (x.anio0 > 0 && !x.etiqueta.isEmpty() || !x.ruta.toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")) continue;
            try {
                JSONObject j = s.optJSONObject(x.ruta);
                int y; String r;
                if (j != null) { y = j.optInt("y"); r = j.optString("r"); }
                else { Etiquetas e = Etiquetas.leer(c.getContentResolver().openInputStream(uri(x))); y = e.anio; r = e.ritmo; }
                if (x.anio0 == 0) x.anio0 = y;
                if (x.etiqueta.isEmpty()) x.etiqueta = r;
            } catch (Exception ignored) { }
        }
    }

    static void aplicar(Cancion x) {
        JSONObject a = arreglos.optJSONObject(x.ruta);
        if (a != null) {
            if (!a.optString("a").isEmpty()) x.artista = a.optString("a");
            if (a.optInt("y") > 0) x.anio = a.optInt("y");
            if (!a.optString("r").isEmpty()) { x.ritmo = a.optString("r"); x.duda = a.optBoolean("d"); }
        }
        JSONObject o = oidas.optJSONObject(x.ruta);
        if (o != null) {
            x.veces = o.optInt("n"); x.favorita = o.optBoolean("f"); x.estrellas = o.optInt("e"); x.ultima = o.optLong("u");
            JSONArray h = o.optJSONArray("h");
            if (h != null) for (int i = 0; i < 4; i++) x.horas[i] = h.optInt(i);
        }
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
            x.armarClave();
        } catch (Exception ignored) { }
    }
    public static synchronized void guardarArreglos(Context c) { Datos.json(c, "arreglos.json", arreglos); }

    static void anotar(Context c, Cancion x) {
        final Context k = c.getApplicationContext();
        Datos.DISCO.execute(() -> {
            synchronized (Biblioteca.class) {
                try {
                    JSONArray h = new JSONArray(); for (int q : x.horas) h.put(q);
                    oidas.put(x.ruta, new JSONObject().put("n", x.veces).put("f", x.favorita).put("e", x.estrellas).put("u", x.ultima).put("h", h));
                } catch (Exception ignored) { }
                Datos.json(k, "oidas.json", oidas);
            }
        });
    }
    static int parte() { return java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) / 6; }
    public static void oida(Context c, Cancion x) { x.veces++; x.ultima = System.currentTimeMillis() / 1000; x.horas[parte()]++; anotar(c, x); }
    public static void favorita(Context c, Cancion x) { x.favorita = !x.favorita; anotar(c, x); }
    public static void estrellas(Context c, Cancion x, int n) { x.estrellas = n; anotar(c, x); }

    // ------------------------------------------------ grupos

    public interface Clave { String de(Cancion c); }

    public static Map<String, List<Cancion>> grupos(Clave k) {
        return grupos(todas, k);
    }
    public static Map<String, List<Cancion>> grupos(List<Cancion> de, Clave k) {
        Map<String, List<Cancion>> h = new HashMap<>();
        for (Cancion c : de) h.computeIfAbsent(k.de(c), z -> new ArrayList<>()).add(c);
        Map<String, String> li = new HashMap<>();
        for (String s : h.keySet()) li.put(s, Ritmos.limpio(s));
        List<String> o = new ArrayList<>(h.keySet());
        o.sort((a, b) -> { int r = li.get(a).compareTo(li.get(b)); return r != 0 ? r : a.compareTo(b); });
        Map<String, List<Cancion>> m = new LinkedHashMap<>();
        for (String s : o) m.put(s, h.get(s));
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
    // ------------------------------------------------ listas que se arman solas

    /** Las que le gustaban y lleva más de un mes sin oír. */
    public static List<Cancion> haceRato() {
        long h = System.currentTimeMillis() / 1000 - 30 * 86400L;
        List<Cancion> l = new ArrayList<>();
        for (Cancion c : todas) if (c.veces > 0 && c.ultima > 0 && c.ultima < h) l.add(c);
        l.sort((a, b) -> Long.compare(a.ultima, b.ultima));
        return l;
    }
    public static List<Cancion> nuncaOidas() { List<Cancion> l = new ArrayList<>(); for (Cancion c : todas) if (c.veces == 0) l.add(c); return l; }
    static final String[] PARTES = {"lo que oye en la madrugada", "lo que oye por la mañana", "lo que oye por la tarde", "lo que oye por la noche"};
    public static List<Cancion> deEstaHora() {
        int p = parte();
        List<Cancion> l = new ArrayList<>();
        for (Cancion c : todas) if (c.horas[p] > 0) l.add(c);
        l.sort((a, b) -> b.horas[p] - a.horas[p]);
        return l.size() > 100 ? new ArrayList<>(l.subList(0, 100)) : l;
    }
    public static List<Cancion> cincoEstrellas() { List<Cancion> l = new ArrayList<>(); for (Cancion c : todas) if (c.estrellas == 5) l.add(c); return l; }
    /** Sesenta de todo un poco, dándoles gusto a las que casi no oye. */
    public static List<Cancion> sorprendame() {
        List<Cancion> l = alAzar(todas), r = new ArrayList<>();
        long h = System.currentTimeMillis() / 1000 - 7 * 86400L;
        for (Cancion c : l) if (r.size() < 60 && c.ultima < h) r.add(c);
        for (Cancion c : l) if (r.size() < 60 && !r.contains(c)) r.add(c);
        return r;
    }
    /** Del mismo estilo: mismo ritmo, golpe y época parecidos. */
    public static List<Cancion> parecidas(Cancion x, int cuantas) {
        final Map<Cancion, Double> p = new java.util.IdentityHashMap<>();
        java.util.Random az = new java.util.Random();
        float[] g = Medidas.GOLPES.get(x.ruta);
        List<Cancion> l = new ArrayList<>();
        for (Cancion c : todas) {
            if (c == x) continue;
            double v = az.nextDouble() * 0.8;
            if (!x.ritmo.isEmpty() && c.ritmo.equals(x.ritmo)) v += c.duda ? 2 : 3; else { String a = familia(x.ritmo); if (!a.isEmpty() && a.equals(familia(c.ritmo))) v += 1; }
            if (x.anio > 0 && c.anio > 0) v += Math.max(0, 0.8 - Math.abs(x.anio - c.anio) / 20.0);
            if (!x.artista.isEmpty() && x.artista.equals(c.artista)) v += 0.5;
            float[] o = g == null ? null : Medidas.GOLPES.get(c.ruta);
            if (o != null) v += Math.max(0, 1.2 - Golpe.lejos(g, o) * 0.5);
            if (c.favorita) v += 0.2;
            p.put(c, v); l.add(c);
        }
        l.sort((a, b) -> Double.compare(p.get(b), p.get(a)));
        return alAzar(l.size() > cuantas ? l.subList(0, cuantas) : l);
    }
    static String familia(String r) { if (!r.isEmpty()) for (Map.Entry<String, List<String>> f : Ritmos.FAMILIAS.entrySet()) if (f.getValue().contains(r)) return f.getKey(); return ""; }

    /** El ritmo que más canta. */
    public static String ritmoDe(List<Cancion> l) {
        Map<String, Integer> m = new HashMap<>(); String r = ""; int n = 0;
        for (Cancion c : l) if (!c.ritmo.isEmpty()) { int k = m.merge(c.ritmo, 1, Integer::sum); if (k > n) { n = k; r = c.ritmo; } }
        return r;
    }
    /** Nombres casi iguales que deben ser el mismo cantante. */
    public static List<List<String>> repetidos() {
        Map<String, List<String>> porCorto = new LinkedHashMap<>();
        Map<String, Integer> n = new HashMap<>();
        for (Cancion c : todas) if (!c.artista.isEmpty()) n.merge(c.artista, 1, Integer::sum);
        List<String> l = new ArrayList<>(n.keySet());
        l.sort((a, b) -> n.get(b) - n.get(a));
        for (String s : l) {
            String k = Nombres.corto(Ritmos.limpio(s)), cual = null;
            if (k.length() < 5) continue;
            boolean sabe = Nombres.EXACTOS.containsKey(Ritmos.limpio(s));
            if (porCorto.containsKey(k)) cual = k;
            else if (k.length() >= 8) for (String o : porCorto.keySet())
                if (Math.abs(o.length() - k.length()) <= 1 && o.charAt(0) == k.charAt(0) && !(sabe && Nombres.EXACTOS.containsKey(Ritmos.limpio(porCorto.get(o).get(0)))) && Nombres.palabras(o) == Nombres.palabras(k) && o.replaceAll("[^0-9]", "").equals(k.replaceAll("[^0-9]", "")) && Nombres.distancia(o, k, 1) <= 1) { cual = o; break; }
            porCorto.computeIfAbsent(cual == null ? k : cual, z -> new ArrayList<>()).add(s);
        }
        List<List<String>> r = new ArrayList<>();
        for (List<String> g : porCorto.values()) if (g.size() > 1 && !Datos.noSon.contains(g.get(0))) r.add(g);
        return r;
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
    static List<Cancion> dePor; static Map<String, Cancion> por;
    static synchronized Map<String, Cancion> porRuta() {
        if (dePor != todas) { Map<String, Cancion> m = new HashMap<>(); for (Cancion c : todas) m.put(c.ruta, c); por = m; dePor = todas; }
        return por;
    }
    public static List<Cancion> lista(String nombre) {
        Map<String, Cancion> por = porRuta();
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
