package co.jose.chpdiscoteca;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Saca el cantante y el título de nombres enredados: «0002--QUEDEZAINA.----CELIA CRUZ» → Celia Cruz, Quedezaina. */
public class Nombres {

    public static class Quien {
        public final String nombre, ritmo; public final boolean varios;
        Quien(String n, String r, boolean v) { nombre = n; ritmo = r; varios = v; }
    }

    static final Map<String, Quien> EXACTOS = new HashMap<>(8192), CORTOS = new HashMap<>(8192);
    static final Map<Integer, List<String>> PARECIDOS = new HashMap<>();   // primera letra y largo → nombres
    static final String[][] MISMOS = {{"el binomio de oro", "binomio de oro"}, {"binomio de oro de america", "binomio de oro"}, {"el binomio de oro de america", "binomio de oro"}, {"joe arroyo y la verdad", "joe arroyo"},
            {"guayacan", "guayacan orquesta"}, {"el gran combo de puerto rico", "el gran combo"}, {"dario gomez y los legendarios", "dario gomez"}, {"los adolescentes", "adolescentes"}, {"adolescent s orquesta", "adolescentes"}, {"adolescentes orquesta", "adolescentes"},
            {"los corraleros", "los corraleros de majagual"}, {"wolfgang amadeus mozart", "mozart"}, {"ludwig van beethoven", "beethoven"}, {"johnny rivera", "jhonny rivera"}, {"los chiches", "los chiches del vallenato"}, {"los chiches vallenatos", "los chiches del vallenato"},
            {"los diablitos del vallenato", "los diablitos"}, {"los gigantes", "los gigantes del vallenato"}, {"los inquietos del vallenato", "los inquietos"}, {"alejandro duran", "alejo duran"}, {"la billo s", "billo s caracas boys"}, {"la billos", "billo s caracas boys"},
            {"creedence", "creedence clearwater revival"}, {"kaleth", "kaleth morales"}, {"damaso perez prado", "perez prado"}, {"pipe pelaez", "felipe pelaez"}, {"anthony santos", "antony santos"}, {"giovanny ayala", "giovany ayala"}, {"beny more", "benny more"}, {"orlando cholo valderrama", "cholo valderrama"},
            {"margarita", "margarita la diosa de la cumbia"}, {"juancho polo", "juancho polo valencia"}, {"pete el conde rodriguez", "pete conde rodriguez"}, {"richie ray y bobby cruz", "richie ray"}, {"ricardo ray", "richie ray"}, {"juan luis guerra 4 40", "juan luis guerra"}};
    static {
        for (String[] g : Cantantes.LISTA) for (String n : g[1].split(";")) {
            boolean v = n.startsWith("*");
            if (v) n = n.substring(1);
            String k = Ritmos.limpio(n);
            if (EXACTOS.containsKey(k)) continue;
            Quien q = CORTOS.get(corto(k));
            if (q == null || !q.ritmo.equals(g[0])) q = new Quien(n, g[0], v);
            EXACTOS.put(k, q);
            CORTOS.putIfAbsent(corto(k), q);
            if (k.length() >= 8) PARECIDOS.computeIfAbsent(k.charAt(0) * 100 + k.length(), z -> new ArrayList<>()).add(k);
        }
        for (String[] m : MISMOS) { Quien q = EXACTOS.get(m[1]); if (q != null) EXACTOS.put(m[0], q); }
    }
    public static int cuantos() { return EXACTOS.size(); }

    /** «Los Hispanos», «Hispanos» y «Los Hispanos y su conjunto» son los mismos. */
    static String corto(String k) {
        int i = k.indexOf(" y su ");
        if (i < 0) i = k.indexOf(" y sus ");
        if (i > 3) k = k.substring(0, i);
        for (String a : new String[]{"los ", "las ", "la ", "el ", "the ", "grupo ", "orquesta ", "trio ", "conjunto ", "dueto ", "duo "}) if (k.startsWith(a) && k.length() - a.length() >= 5) return k.substring(a.length());
        return k;
    }

    // ------------------------------------------------ lo que usted enseñó

    static final Map<String, Quien> ENSENADOS = new ConcurrentHashMap<>();
    static final Map<String, String> JUNTADOS = new ConcurrentHashMap<>();      // nombre limpio → nombre que usted escogió
    static final Map<String, Object> YA = new ConcurrentHashMap<>();
    static final Object NADIE = new Object();

    static void ensenar(String nombre, String ritmo) { ENSENADOS.put(Ritmos.limpio(nombre), new Quien(nombre, ritmo, false)); YA.clear(); }
    static void juntar(String otro, String nombre) { JUNTADOS.put(Ritmos.limpio(otro), nombre); YA.clear(); }

    static final Pattern CON = Pattern.compile("(?i)\\s+(feat\\.?|ft\\.?|featuring|con|y|and|e|&|x|vs\\.?|part\\.?)\\s+|\\s*[,;/&+]\\s*|\\s*\\(");

    /** El cantante conocido que corresponde a ese nombre, aunque tenga un error de escritura. null si no lo conoce. */
    public static Quien conocido(String artista) {
        String t = Ritmos.limpio(artista);
        if (t.length() < 2) return null;
        Object o = YA.get(t);
        if (o != null) return o == NADIE ? null : (Quien) o;
        Quien q = exacto(t);
        if (q == null) for (String p : CON.split(artista)) { String k = Ritmos.limpio(p); if (k.length() > 2 && !k.equals(t) && (q = exacto(k)) != null) break; }
        if (q == null) q = parecido(t);
        if (YA.size() > 20000) YA.clear();
        YA.put(t, q == null ? NADIE : q);
        return q;
    }
    static Quien exacto(String k) {
        String j = JUNTADOS.get(k);
        if (j != null) { String z = Ritmos.limpio(j); Quien q = ENSENADOS.get(z); if (q == null) q = EXACTOS.get(z); return q != null ? q : new Quien(j, "", true); }
        Quien q = ENSENADOS.get(k);
        if (q == null) q = EXACTOS.get(k);
        if (q == null) q = CORTOS.get(corto(k));
        if (q != null && ENSENADOS.containsKey(Ritmos.limpio(q.nombre))) q = ENSENADOS.get(Ritmos.limpio(q.nombre));
        return q;
    }
    static Quien parecido(String k) {
        int n = k.length();
        if (n < 8) return null;
        int tope = n >= 14 ? 2 : 1, mejor = tope + 1;
        String cual = null;
        int pal = palabras(k);
        for (int d = -tope; d <= tope; d++) {
            List<String> l = PARECIDOS.get(k.charAt(0) * 100 + n + d);
            if (l != null) for (String s : l) if (palabras(s) == pal) { int e = distancia(k, s, tope); if (e < mejor) { mejor = e; cual = s; } }
        }
        return cual == null ? null : exacto(cual);
    }
    static int palabras(String s) { int n = 1; for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ' ') n++; return n; }
    /** Cuántas letras hay que cambiar para pasar de uno al otro (contando dos letras volteadas como un solo error). */
    static int distancia(String a, String b, int tope) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > tope) return tope + 1;
        int[] p2 = new int[m + 1], p = new int[m + 1], c = new int[m + 1];
        for (int j = 0; j <= m; j++) p[j] = j;
        for (int i = 1; i <= n; i++) {
            c[0] = i; int min = i;
            for (int j = 1; j <= m; j++) {
                int k = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                c[j] = Math.min(Math.min(c[j - 1], p[j]) + 1, p[j - 1] + k);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) c[j] = Math.min(c[j], p2[j - 2] + 1);
                min = Math.min(min, c[j]);
            }
            if (min > tope) return tope + 1;
            int[] z = p2; p2 = p; p = c; c = z;
        }
        return p[m];
    }

    // ------------------------------------------------ limpiar

    static final Set<String> RELLENO = new HashSet<>(Arrays.asList("artist", "artista", "unknown", "unknown artist", "artista desconocido", "desconocido", "interprete", "interprete desconocido", "various", "various artists", "varios",
            "varios artistas", "varios interpretes", "sin artista", "no artist", "none", "null", "na", "n a", "track", "audio", "youtube", "music", "musica", "va", "v a", "cd", "mp3", "autor", "artiste inconnu", "variados", "exitos", "album", "unknown album", "title", "titulo", "sin titulo", "untitled", "unknown title"));
    static boolean relleno(String s) {
        String k = Ritmos.limpio(s);
        return k.isEmpty() || RELLENO.contains(k) || k.matches("(track|pista|audio track|cancion|titulo|artist|artista|cd|disco|audio) ?\\d{1,4}") || k.matches("\\d+") || k.matches("www .*|.* (com|net|org|info)");
    }

    static final Pattern BASURA = Pattern.compile("(?i)\\s*[\\(\\[][^\\)\\]]*(official|oficial|video|audio|lyric|letra|hd|hq|4k|remaster|visualizer|kbps|karaoke version|mp3|y2mate|www\\.|copia)[^\\)\\]]*[\\)\\]]"
            + "|\\s*[\\(\\[]?\\b(\\d{2,3} ?kbps|official (music )?video|video ?clip oficial|video oficial|audio oficial|con letra|lyrics video)\\b[\\)\\]]?|\\b(www\\.\\S+|\\S+\\.(com|net|org|info)\\b\\S*)|\\s*\\(\\d{1,2}\\)\\s*$|\\s+-\\s+copia$|\\.mp3\\b");
    static final Pattern NUMERO = Pattern.compile("^\\s*(?:[\\(\\[]?\\d{1,4}[\\)\\]]?\\s*[-–—._)\\]]+(?!\\d)|0\\d{1,3}(?=\\s*\\D))\\s*");
    static final Pattern FUERTE = Pattern.compile("\\s*(?:[-–—]{2,}|\\s[-–—]\\s*|\\s*[-–—]\\s|[|•~]|\\.\\s*[-–—]+|//|\\s{3,})\\s*");

    static String sinRuido(String s) {
        s = s.replace('_', ' ');
        s = BASURA.matcher(s).replaceAll("");
        for (int i = 0; i < 2; i++) s = NUMERO.matcher(s).replaceFirst("");
        return orillas(s.replaceAll("\\s{2}(?!\\s)", " "));
    }
    static String orillas(String s) { return s.replaceAll("^[\\s\\-–—._,;:|~]+", "").replaceAll("[\\s\\-–—_,;:|~]+$|(?<!\\.[A-Za-z]|\\b[A-Z])\\.+$", "").replaceAll("\\s+", " ").trim(); }

    static final Set<String> CHICAS = new HashSet<>(Arrays.asList("de", "del", "la", "las", "los", "el", "y", "e", "en", "con", "su", "sus", "a", "al", "o", "the", "and", "of"));
    static final Pattern SIGLA = Pattern.compile("(?<![\\p{L}])(\\p{L}\\.){2,}\\p{L}?(?![\\p{L}])");
    /** De mayúsculas sostenidas a letra normal. */
    static String tituloBonito(String s) {
        boolean may = false, min = false; int n = 0;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (Character.isLetter(c)) { n++; if (Character.isUpperCase(c)) may = true; else min = true; } }
        if (n < 3) return s;
        if (may && !min) {
            java.util.regex.Matcher m = SIGLA.matcher(s.toLowerCase(Locale.ROOT));
            StringBuffer b = new StringBuffer();
            while (m.find()) m.appendReplacement(b, m.group().toUpperCase(Locale.ROOT));
            s = m.appendTail(b).toString();
        } else if (may) return s;
        for (int i = 0; i < s.length() && !Character.isDigit(s.charAt(i)); i++) if (Character.isLetter(s.charAt(i))) return s.substring(0, i) + Character.toUpperCase(s.charAt(i)) + s.substring(i + 1);
        return s;
    }
    static String nombreBonito(String s) {
        boolean may = false, min = false; int n = 0;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (Character.isLetter(c)) { n++; if (Character.isUpperCase(c)) may = true; else min = true; } }
        if (n < 4 || may && min) return s;
        StringBuilder b = new StringBuilder();
        for (String p : s.toLowerCase(Locale.ROOT).split(" ")) {
            if (b.length() > 0) b.append(' ');
            if (p.isEmpty() || b.length() > 0 && CHICAS.contains(p) || p.contains(".")) b.append(p.contains(".") ? p.toUpperCase(Locale.ROOT) : p); else b.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return b.toString();
    }

    // ------------------------------------------------ separar

    // nombres de cantantes que también son palabras corrientes: dentro de un título no cuentan
    static final Set<String> CORRIENTES = new HashSet<>(Arrays.asList("son de cali", "mar azul", "un corazon", "casa de dios", "baby shark", "alma llanera", "plan b", "secret garden", "take that", "talk talk", "third world", "black box", "bad company", "deep forest",
            "son de azucar", "new order", "simple minds", "big country", "golden earring", "su presencia", "pica pica", "pin pon", "plaza sesamo", "san miguelito", "nueva colombia", "azucar negra", "tierra santa", "sin bandera", "mar de copas", "bajo tierra", "zona 8", "zona roja",
            "angel gabriel", "carlos david", "canta juego", "son 14", "seguridad social", "danza invisible", "radio futura", "nueva colombia", "men at work", "campo y sabor", "palos y cuerdas", "en espiritu y en verdad", "sin animo de lucro", "24 horas", "alerta kamarada", "savia nueva", "buena fe",
            "santa esmeralda", "voz de mando", "culture beat", "bad boys blue", "big mountain", "inner circle", "green day", "pearl jam", "real mccoy", "one direction", "golpe a golpe", "zona ganjah", "burning spear", "black eyed peas", "luis pastor", "grupo extra", "jorge gonzalez", "son palenque", "son karey", "new wine", "sun records", "alma del valle"));

    /** Busca un cantante conocido al principio o al final de un texto corrido. Devuelve {desde, hasta} en palabras, o null. */
    static int[] dentro(String[] w, Quien[] cual) {
        for (int n = Math.min(6, w.length); n >= 2; n--) for (int lado = 0; lado < 2; lado++) {
            int a = lado == 0 ? w.length - n : 0;
            StringBuilder b = new StringBuilder(w[a]);
            for (int i = 1; i < n; i++) b.append(' ').append(w[a + i]);
            String k = b.toString();
            if (k.length() < 7 || CORRIENTES.contains(k)) continue;
            boolean art = w[a].equals("la") || w[a].equals("el") || w[a].equals("los") || w[a].equals("las") || w[a].equals("un") || w[a].equals("una") || w[a].equals("the");
            if (art && n == 2 && k.length() < 11) continue;    // «La noche…» al principio es título
            if (CHICAS.contains(w[a]) && !art) continue;
            Quien q = ENSENADOS.get(k);
            if (q == null) q = EXACTOS.get(k);
            if (q == null && k.length() >= 10 && !art) q = parecido(k);
            if (q != null) { cual[0] = q; return new int[]{a, a + n}; }
        }
        return null;
    }

    /** Pone cantante y título limpios. Lo que venía en el archivo queda en titulo0 y artista0. */
    public static void ordenar(Cancion c) {
        c.orden = 0; c.otro = "";
        String base = c.ruta.substring(c.ruta.lastIndexOf('/') + 1);
        int p = base.lastIndexOf('.');
        if (p > 0) base = base.substring(0, p);
        String tag = relleno(c.artista0) ? "" : orillas(c.artista0.replace('_', ' '));
        Quien q = tag.isEmpty() ? null : conocido(tag);
        String crudo = relleno(c.titulo0) ? base : c.titulo0;
        String[] r = partir(crudo, c, q);
        if (r[0].isEmpty() && tag.isEmpty() && !crudo.equals(base)) {     // el título no dijo quién canta: se mira el nombre del archivo
            int o = c.orden; String ot = c.otro;
            String[] z = partir(base, c, null);
            if (!z[0].isEmpty() && (conocido(z[0]) != null || !z[1].isEmpty())) { r[0] = z[0]; if (conocido(z[0]) == null && c.orden == 2) { r[1] = z[1]; } else c.orden = 0; }
            else { c.orden = o; c.otro = ot; }
        }
        if (q != null) c.artista = q.nombre;
        else if (!tag.isEmpty()) { Quien k = r[0].isEmpty() ? null : conocido(r[0]); if (k != null && c.orden != 2) c.artista = k.nombre; else { c.artista = nombreBonito(tag); if (c.orden == 2) { r[1] = Ritmos.limpio(r[0]).equals(Ritmos.limpio(tag)) ? r[1] : sinRuido(crudo); } c.orden = 0; } }
        else { Quien k = r[0].isEmpty() ? null : conocido(r[0]); c.artista = k != null ? k.nombre : nombreBonito(r[0]); }
        String j = JUNTADOS.get(Ritmos.limpio(c.artista));
        if (j != null) c.artista = j;
        c.titulo = tituloBonito(r[1].isEmpty() ? sinRuido(crudo) : r[1]);
        if (c.titulo.isEmpty()) c.titulo = base.isEmpty() ? "Sin nombre" : base;
    }

    /** {cantante, título}. Si no conoce a ninguno de los dos lados, deja orden = 2 para decidirlo mirando toda la carpeta. */
    static String[] partir(String crudo, Cancion c, Quien ya) {
        String s = sinRuido(crudo);
        List<String> l = new ArrayList<>();
        for (String x : FUERTE.split(crudo.equals(s) ? s : preparar(crudo))) { x = orillas(x); if (!x.isEmpty() && !relleno(x)) l.add(x); }
        if (l.isEmpty()) return new String[]{"", s};
        // un pedazo que es un cantante conocido
        if (l.size() > 1) {
            int k = -1;
            for (int i = 0; i < l.size(); i++) { Quien q = conocido(l.get(i)); if (q != null && (ya == null || q.nombre.equals(ya.nombre)) && (i == 0 || i == l.size() - 1 || k < 0)) { if (k < 0 || i == 0) k = i; } }
            if (k >= 0) {
                String a = l.remove(k);
                c.orden = k == 0 ? 1 : -1;
                return new String[]{a, String.join(" - ", l)};
            }
            if (ya != null) return new String[]{"", String.join(" - ", l)};
        } else {
            // una sola raya pegada o un punto pegado: solo si al otro lado hay un conocido
            String u = l.get(0);
            for (int i = 1; i < u.length() - 2; i++) {
                char ch = u.charAt(i);
                if (ch != '-' && ch != '–' && ch != '.' && ch != ',' && ch != '(') continue;
                String a = orillas(u.substring(0, i)), b = orillas(u.substring(i + 1).replace(")", ""));
                if (a.length() < 2 || b.length() < 2) continue;
                Quien x = conocido(a), y = conocido(b);
                if (ya != null) { if (x != null && !x.nombre.equals(ya.nombre)) x = null; if (y != null && !y.nombre.equals(ya.nombre)) y = null; }
                if (y != null && !CORRIENTES.contains(Ritmos.limpio(b))) { c.orden = -1; return new String[]{b, a}; }
                if (x != null && !CORRIENTES.contains(Ritmos.limpio(a))) { c.orden = 1; return new String[]{a, b}; }
            }
        }
        // corrido, sin raya: «Dario Gomes nadie es eterno»
        for (int i = 0; i < l.size(); i++) {
            String x = l.get(i);
            List<int[]> pos = new ArrayList<>(); List<String> w = new ArrayList<>();
            for (int a = 0; a < x.length(); ) { if (!Character.isLetterOrDigit(x.charAt(a))) { a++; continue; } int b = a; while (b < x.length() && Character.isLetterOrDigit(x.charAt(b))) b++; pos.add(new int[]{a, b}); w.add(Ritmos.limpio(x.substring(a, b))); a = b; }
            if (w.size() < 2) continue;
            Quien[] q = new Quien[1];
            int[] d = dentro(w.toArray(new String[0]), q);
            if (d == null || ya != null && !q[0].nombre.equals(ya.nombre)) continue;
            String resto = orillas(d[0] == 0 ? d[1] < pos.size() ? x.substring(pos.get(d[1])[0]) : "" : x.substring(0, pos.get(d[0])[0])).replaceAll("(?i)\\s+(por|con|de|by)$", "");
            l.remove(i);
            if (!resto.isEmpty()) l.add(i, resto);
            c.orden = 0;
            return new String[]{q[0].nombre, String.join(" - ", l)};
        }
        if (l.size() == 1 || ya != null) return new String[]{"", String.join(" - ", l)};
        c.orden = 2;
        c.otro = l.get(l.size() - 1);
        return new String[]{l.get(0), String.join(" - ", l.subList(1, l.size()))};
    }
    static String preparar(String s) { s = BASURA.matcher(s.replace('_', ' ')).replaceAll(""); for (int i = 0; i < 2; i++) s = NUMERO.matcher(s).replaceFirst(""); return s; }

    /** Segunda vuelta, mirando todas juntas: decide el orden dudoso por lo que se repite y por la costumbre de cada carpeta. */
    static void deSaberOrden(List<Cancion> l, List<Cancion> todas) {
        Map<String, Integer> veces = new HashMap<>(), costumbre = new HashMap<>();
        for (Cancion c : todas) {
            if (c.orden == 1 || c.orden == -1) costumbre.merge(c.carpeta, c.orden, Integer::sum);
            if (c.orden == 2) { veces.merge(Ritmos.limpio(c.artista), 1, Integer::sum); veces.merge(Ritmos.limpio(c.otro), 1, Integer::sum); }
            else if (!c.artista.isEmpty()) veces.merge(Ritmos.limpio(c.artista), 1, Integer::sum);
        }
        for (Cancion c : l) {
            if (c.orden != 2) continue;
            int a = veces.getOrDefault(Ritmos.limpio(c.artista), 0), b = veces.getOrDefault(Ritmos.limpio(c.otro), 0);
            boolean voltear = b >= a + 2 || b >= a && costumbre.getOrDefault(c.carpeta, 0) < -2;
            if (a >= b + 2) voltear = false;
            if (voltear) {
                String t = c.artista;
                int f = c.titulo.toLowerCase(Locale.ROOT).lastIndexOf(c.otro.toLowerCase(Locale.ROOT));
                String medio = f > 0 ? orillas(c.titulo.substring(0, f)) : "";
                c.artista = nombreBonito(c.otro);
                c.titulo = tituloBonito(medio.isEmpty() ? t : t + " - " + medio);
            }
        }
    }
}
