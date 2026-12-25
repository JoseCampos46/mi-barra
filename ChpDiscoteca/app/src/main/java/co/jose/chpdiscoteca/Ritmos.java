package co.jose.chpdiscoteca;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lo que la app sabe de ritmos y cantantes, sin internet. */
public class Ritmos {

    public static final String[] TODOS = {"Salsa", "Salsa romántica", "Salsa choke", "Merengue", "Cumbia", "Vallenato", "Bachata", "Porro y tropical", "Chucu-chucu", "Champeta", "Guaracha", "Son cubano",
            "Bolero", "Balada", "Balada en inglés", "Ranchera", "Norteña y corridos", "Popular y carrilera", "Tango", "Vals y pasodoble", "Trova y canción social", "Llanera", "Carranga", "Pasillo y bambuco", "Folclor",
            "Rock", "Rock en español", "Metal", "Pop", "Reguetón", "Rap y hip hop", "Reggae", "Jazz", "Blues y country", "Disco y dance", "Electrónica",
            "Clásica", "Instrumental", "Cristiana", "Navidad", "Infantil", "Otros"};

    /** Los botones de «Ármeme una lista de»: nombre y ritmos que junta. */
    public static final Map<String, List<String>> FAMILIAS = new LinkedHashMap<>();
    /** Si pide «salsa», entran también sus hijas. */
    static final Map<String, List<String>> HIJOS = new java.util.HashMap<>();
    static {
        FAMILIAS.put("Tropical", Arrays.asList("Salsa", "Salsa romántica", "Salsa choke", "Merengue", "Cumbia", "Bachata", "Vallenato", "Porro y tropical", "Chucu-chucu", "Champeta", "Son cubano"));
        FAMILIAS.put("Rock", Arrays.asList("Rock", "Rock en español", "Metal"));
        FAMILIAS.put("Baladas", Arrays.asList("Balada", "Balada en inglés", "Bolero"));
        FAMILIAS.put("Para el despecho", Arrays.asList("Popular y carrilera", "Ranchera", "Norteña y corridos", "Tango"));
        FAMILIAS.put("Fiesta moderna", Arrays.asList("Reguetón", "Disco y dance", "Electrónica", "Guaracha", "Salsa choke", "Champeta", "Pop"));
        FAMILIAS.put("Suave", Arrays.asList("Jazz", "Blues y country", "Clásica", "Instrumental"));
        FAMILIAS.put("Campesina", Arrays.asList("Llanera", "Carranga", "Pasillo y bambuco", "Folclor"));
        FAMILIAS.put("Navidad", Arrays.asList("Navidad"));
        HIJOS.put("Salsa", Arrays.asList("Salsa", "Salsa romántica", "Salsa choke"));
        HIJOS.put("Ranchera", Arrays.asList("Ranchera", "Norteña y corridos"));
        HIJOS.put("Balada", Arrays.asList("Balada", "Balada en inglés"));
        HIJOS.put("Porro y tropical", Arrays.asList("Porro y tropical", "Chucu-chucu"));
        HIJOS.put("Folclor", Arrays.asList("Folclor", "Llanera", "Carranga", "Pasillo y bambuco"));
    }

    // palabra → ritmo. El orden importa: lo más preciso va primero.
    static final String[][] PALABRAS = {
            {"rock en espanol|latin rock|rock latino|rock en tu idioma", "Rock en español"},
            {"villancico|villancicos|navidad|navidena|navidenas|christmas|novena|decembrina|decembrinas", "Navidad"},
            {"salsa choke|choke", "Salsa choke"}, {"salsa romantica|salsas romanticas|salsa rosa|salsa erotica|salsa cama", "Salsa romántica"},
            {"carranga|carranguera|carrangueras", "Carranga"}, {"champeta|champetas|champetua", "Champeta"}, {"guaracha|guarachas|aleteo|zapateo|tribal guarachero", "Guaracha"},
            {"son cubano|son montuno|danzon|trova santiaguera", "Son cubano"},
            {"salsa|salsas|guaguanco|timba|boogaloo", "Salsa"}, {"merengue|merengues", "Merengue"}, {"bachata|bachatas", "Bachata"},
            {"vallenato|vallenatos|vallenata", "Vallenato"}, {"cumbia|cumbias", "Cumbia"},
            {"chucu chucu", "Chucu-chucu"},
            {"porro|porros|gaita|gaitas|tropical|tropicales|fandango|parrandera|parranderas|charanga|pachanga|mambo|chachacha|cha cha cha", "Porro y tropical"},
            {"bolero|boleros", "Bolero"}, {"balada en ingles|baladas en ingles|ballad|ballads|soft rock", "Balada en inglés"}, {"balada|baladas|romantica|romanticas|plancha|para planchar", "Balada"},
            {"norteno|nortena|nortenas|nortenos|corrido|corridos|regional mexicano|banda|grupera|tejano|tex mex", "Norteña y corridos"},
            {"ranchera|rancheras|mariachi|mariachis", "Ranchera"},
            {"carrilera|carrileras|guasca|guascas|despecho|cantina|musica popular|popular colombiana|parrilla", "Popular y carrilera"},
            {"tango|tangos|milonga", "Tango"}, {"vals|valses|pasodoble|pasodobles|waltz", "Vals y pasodoble"},
            {"trova|nueva trova|cancion social|musica social|protesta|cantautor", "Trova y canción social"},
            {"regueton|reggaeton|urbano|urbana|urbano latino|dembow|trap|perreo", "Reguetón"},
            {"reggae|ska|dub", "Reggae"}, {"hip hop|rap", "Rap y hip hop"},
            {"jazz|swing|bossa nova|bossa", "Jazz"}, {"blues|country|bluegrass", "Blues y country"},
            {"techno|house|electronica|electronic|electro|trance|edm|dubstep", "Electrónica"},
            {"disco music|dance|funk|eurodance|hi nrg|euro disco", "Disco y dance"},
            {"clasica|classical|sinfonia|symphony|sonata|opera|concerto|concierto para", "Clásica"},
            {"instrumental|instrumentales|soundtrack|banda sonora|new age|ambient|relajacion|relajante", "Instrumental"},
            {"cristiana|cristianas|alabanza|alabanzas|adoracion|gospel|worship|christian", "Cristiana"},
            {"joropo|joropos|llanera|llaneras|llanero", "Llanera"}, {"pasillo|pasillos|bambuco|bambucos|guabina|torbellino|musica colombiana", "Pasillo y bambuco"},
            {"folclor|folklore|folclorica|andina|andinas|folk|currulao|flamenco|huayno", "Folclor"},
            {"infantil|infantiles|children|kids|ronda infantil", "Infantil"},
            {"heavy metal|metal|thrash|metalcore", "Metal"},
            {"rock|punk|grunge|hard rock|indie|alternative", "Rock"}, {"pop", "Pop"}
    };
    /** Palabras que en un título casi nunca dicen el ritmo («La banda», «House of…»). */
    static final List<String> NO_EN_TITULO = Arrays.asList("Pop", "Rock", "Metal", "Electrónica", "Disco y dance", "Norteña y corridos", "Reguetón", "Clásica", "Jazz", "Blues y country", "Folclor", "Rap y hip hop", "Reggae", "Infantil", "Cristiana", "Trova y canción social");

    // números que usan algunos MP3 viejos en vez del nombre del ritmo
    static final Map<String, String> NUMEROS = new java.util.HashMap<>();
    static { for (String x : "0 Blues,2 Country,3 Dance,4 Disco,7 Hip hop,8 Jazz,9 Metal,13 Pop,15 Rap,16 Reggae,17 Rock,18 Techno,31 Trance,32 Clasica,33 Instrumental,35 House,38 Gospel,52 Electronic,80 Folklore,113 Tango,116 Ballad,142 Merengue,143 Salsa".split(",")) NUMEROS.put(x.substring(0, x.indexOf(' ')), x.substring(x.indexOf(' ') + 1)); }

    /** Minúsculas, sin tildes ni signos, para comparar. */
    public static String limpio(String s) {
        if (s == null) return "";
        boolean raro = false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) { raro = true; break; }
        if (raro) s = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(s.length());
        boolean hueco = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') c += 32;
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') { if (hueco && b.length() > 0) b.append(' '); hueco = false; b.append(c); }
            else if (c < 0x300 || c > 0x36F) hueco = true;    // las tildes sueltas no separan
        }
        return b.toString();
    }

    static boolean tiene(String limpio, String palabras) {
        String t = " " + limpio + " ";
        for (int a = 0, z; a <= palabras.length(); a = z + 1) { z = palabras.indexOf('|', a); if (z < 0) z = palabras.length(); if (t.contains(" " + palabras.substring(a, z) + " ")) return true; }
        return false;
    }

    /** Busca una palabra de ritmo dentro de un texto. "" si no hay. */
    public static String porPalabra(String texto) {
        String t = limpio(texto);
        if (t.isEmpty()) return "";
        for (String[] p : PALABRAS) if (tiene(t, p[0])) return p[1];
        return "";
    }

    public static String porCantante(String artista) { Nombres.Quien q = Nombres.conocido(artista); return q == null ? "" : q.ritmo; }

    /** Pasa cualquier nombre de ritmo a uno de los de la app. "" si no lo conoce. */
    public static String normalizar(String r) {
        String t = limpio(r);
        if (t.isEmpty()) return "";
        for (String x : TODOS) if (limpio(x).equals(t)) return x;
        String n = NUMEROS.get(t);
        return porPalabra(n != null ? n : r);
    }

    static boolean flojo(String tag) { return tag.isEmpty() || tag.equals("Pop") || tag.equals("Rock") || tag.equals("Porro y tropical") || tag.equals("Otros") || tag.equals("Folclor") || tag.equals("Balada"); }

    /** Pone el ritmo sin internet: primero el cantante (si solo canta uno), luego la etiqueta, y si no, carpeta o título. */
    public static void clasificar(Cancion c) {
        c.duda = false;
        String nom = porPalabra(c.titulo);
        if (nom.equals("Navidad")) { c.ritmo = nom; return; }
        String tag = normalizar(c.etiqueta);
        Nombres.Quien q = Nombres.conocido(c.artista);
        if (q != null && !q.ritmo.isEmpty() && (!q.varios || flojo(tag))) { c.ritmo = q.ritmo; return; }
        if (!tag.isEmpty() && !tag.equals("Otros")) { c.ritmo = tag; return; }
        String car = porPalabra(c.carpeta.substring(c.carpeta.lastIndexOf('/') + 1));
        if (!car.isEmpty()) { c.ritmo = car; return; }      // la carpeta la nombró usted
        car = porPalabra(c.carpeta);
        c.duda = true;
        c.ritmo = !nom.isEmpty() && !NO_EN_TITULO.contains(nom) ? nom : car;
    }

    /** Segunda vuelta: lo que no se supo se deduce de las demás del mismo cantante y del mismo disco. */
    static void deLasDemas(List<Cancion> l, List<Cancion> todas) {
        for (int v = 0; v < 2; v++) {
            Map<String, Map<String, Integer>> m = new java.util.HashMap<>();
            Map<String, Integer> total = new java.util.HashMap<>();
            for (Cancion c : todas) { String k = grupo(c, v); if (k != null) total.merge(k, 1, Integer::sum); }
            for (Cancion c : todas) if (!c.duda && !c.ritmo.isEmpty() && !c.ritmo.equals("Navidad")) { String k = grupo(c, v); if (k != null) m.computeIfAbsent(k, z -> new java.util.HashMap<>()).merge(c.ritmo, 1, Integer::sum); }
            for (Cancion c : l) {
                if (!c.duda) continue;
                Map<String, Integer> g = m.get(grupo(c, v) + "");
                if (g == null) continue;
                int t = 0, x = 0; String r = "";
                for (Map.Entry<String, Integer> e : g.entrySet()) { t += e.getValue(); if (e.getValue() > x) { x = e.getValue(); r = e.getKey(); } }
                if (x >= 2 && x * 10 >= t * 7 && (v == 0 || t * 3 >= total.get(grupo(c, v)))) { c.ritmo = r; c.duda = false; }
            }
        }
    }
    private static String grupo(Cancion c, int v) { return v == 0 ? c.artista.isEmpty() ? null : limpio(c.artista) : Nombres.relleno(c.album) ? null : c.carpeta + "|" + limpio(c.album); }

    /** Todo el proceso para las canciones nuevas, mirando también las que ya estaban. */
    public static void organizar(List<Cancion> nuevas, List<Cancion> todas) {
        for (Cancion c : nuevas) { c.anio = c.anio0; Nombres.ordenar(c); }
        Nombres.deSaberOrden(nuevas, todas);
        for (Cancion c : nuevas) clasificar(c);
        deLasDemas(nuevas, todas);
    }

    /** Vieja por el año, o porque la carpeta lo dice («Salsa vieja»). */
    public static boolean vieja(Cancion c) {
        return c.anio > 0 ? c.anio < 1990 : tiene(limpio(c.carpeta.substring(c.carpeta.lastIndexOf('/') + 1)), "vieja|viejas|viejo|viejos|antigua|antiguas|recuerdo|recuerdos|clasicos");
    }

    /** Entiende «salsa vieja», «rock de los 80», «Darío Gómez»: devuelve las canciones que caen ahí. */
    public static List<Cancion> pedir(List<Cancion> todas, String pedido) {
        String q = limpio(pedido).replaceAll("^(alex )?(pongame|ponga|ponme|pon|quiero oir|quiero|toque|reproduce|reproducir|armeme|arme)\\b", "").trim();
        q = q.replaceAll("^(una lista de|una lista|musica de|musica|canciones de|canciones|lista de|algo de|unas|unos)\\b", "").trim();
        List<Cancion> r = new ArrayList<>();
        if (q.isEmpty()) return r;
        int desde = 0, hasta = 9999;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(?:de )?(?:los )?(?:anos )?(19[0-9]0|20[0-2]0|[2-9]0)s?\\b").matcher(q);
        String resto = q;
        boolean vieja = false;
        if (m.find()) {
            int d = Integer.parseInt(m.group(1));
            if (d < 100) d += 1900;
            desde = d; hasta = d + 9;
            resto = (q.substring(0, m.start()) + " " + q.substring(m.end())).trim();
        }
        if (tiene(resto, "vieja|viejas|viejo|antigua|antiguas|del recuerdo|clasicos")) {
            vieja = true;
            resto = (" " + resto + " ").replaceAll(" (viejas?|viejo|antiguas?|del recuerdo|clasicos) ", " ").trim();
        }
        List<String> rit = null;
        for (Map.Entry<String, List<String>> f : FAMILIAS.entrySet()) if (limpio(f.getKey()).equals(resto)) rit = f.getValue();
        if (rit == null) for (String x : TODOS) if (limpio(x).equals(resto)) rit = HIJOS.containsKey(x) ? HIJOS.get(x) : Arrays.asList(x);
        if (rit == null && Nombres.EXACTOS.get(resto) == null) { String x = porPalabra(resto); if (!x.isEmpty()) rit = HIJOS.containsKey(x) ? HIJOS.get(x) : Arrays.asList(x); }
        boolean conFecha = desde > 0, filtra = conFecha || vieja;
        final boolean v = vieja;
        if (rit != null || (filtra && resto.isEmpty()) || (filtra && resto.equals("musica"))) {
            for (Cancion c : todas) if ((rit == null || rit.contains(c.ritmo)) && (!conFecha || (c.anio >= desde && c.anio <= hasta)) && (!v || vieja(c))) r.add(c);
            if (!r.isEmpty()) return r;
        }
        return buscar(todas, q);
    }

    /** Búsqueda normal: todas las palabras en título, cantante, álbum, ritmo o carpeta. Primero las que empiezan así. */
    public static List<Cancion> buscar(List<Cancion> todas, String texto) {
        List<Cancion> r = new ArrayList<>(), otras = new ArrayList<>();
        String q = limpio(texto);
        if (q.isEmpty()) return r;
        String[] ps = q.split(" ");
        for (int i = 0; i < ps.length; i++) ps[i] = " " + ps[i];
        for (Cancion c : todas) {
            String h = " " + c.clave;
            boolean si = true;
            for (String p : ps) if (!h.contains(p)) { si = false; break; }
            if (si) { r.add(c); continue; }
            if (q.length() < 3) continue;
            si = true;
            for (String p : ps) if (!c.clave.contains(p.substring(1))) { si = false; break; }
            if (si) otras.add(c);
        }
        r.addAll(otras);
        if (r.isEmpty()) {     // mal escrito: «dario gomes»
            Nombres.Quien k = Nombres.conocido(texto);
            if (k != null) for (Cancion c : todas) if (c.artista.equals(k.nombre)) r.add(c);
        }
        return r;
    }
}
