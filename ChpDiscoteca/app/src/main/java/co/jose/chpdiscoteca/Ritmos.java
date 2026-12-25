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

    public static final String[] TODOS = {"Salsa", "Merengue", "Cumbia", "Vallenato", "Bachata", "Porro y tropical", "Bolero", "Balada", "Ranchera",
            "Popular y carrilera", "Tango", "Rock", "Rock en español", "Pop", "Reguetón", "Rap y hip hop", "Reggae", "Jazz", "Blues y country", "Disco y dance", "Electrónica",
            "Clásica", "Instrumental", "Folclor", "Cristiana", "Navidad", "Infantil", "Otros"};

    /** Los botones de «Ármeme una lista de»: nombre y ritmos que junta. */
    public static final Map<String, List<String>> FAMILIAS = new LinkedHashMap<>();
    static {
        FAMILIAS.put("Tropical", Arrays.asList("Salsa", "Merengue", "Cumbia", "Bachata", "Vallenato", "Porro y tropical"));
        FAMILIAS.put("Rock", Arrays.asList("Rock", "Rock en español"));
        FAMILIAS.put("Baladas", Arrays.asList("Balada", "Bolero"));
        FAMILIAS.put("Para el despecho", Arrays.asList("Popular y carrilera", "Ranchera", "Tango"));
        FAMILIAS.put("Fiesta moderna", Arrays.asList("Reguetón", "Disco y dance", "Electrónica", "Pop"));
        FAMILIAS.put("Suave", Arrays.asList("Jazz", "Blues y country", "Clásica", "Instrumental"));
        FAMILIAS.put("Navidad", Arrays.asList("Navidad"));
    }

    // palabra → ritmo. El orden importa: lo más preciso va primero.
    static final String[][] PALABRAS = {
            {"rock en espanol|latin rock|rock latino|rock en tu idioma", "Rock en español"},
            {"villancico|navidad|navidena|navidenas|christmas|novena|decembrina|decembrinas", "Navidad"},
            {"salsa|salsas|guaguanco|timba|boogaloo", "Salsa"}, {"merengue|merengues", "Merengue"}, {"bachata|bachatas", "Bachata"},
            {"vallenato|vallenatos|vallenata", "Vallenato"}, {"cumbia|cumbias", "Cumbia"},
            {"porro|porros|gaita|gaitas|tropical|tropicales|chucu chucu|fandango|parrandera|parranderas|son cubano|charanga|pachanga|mambo|chachacha|cha cha cha", "Porro y tropical"},
            {"bolero|boleros", "Bolero"}, {"balada|baladas|romantica|romanticas|ballad|ballads|plancha", "Balada"},
            {"ranchera|rancheras|mariachi|mariachis|norteno|nortena|nortenas|corrido|corridos|regional mexicano|banda", "Ranchera"},
            {"carrilera|carrileras|guasca|despecho|cantina|musica popular|popular colombiana", "Popular y carrilera"},
            {"tango|tangos|milonga", "Tango"}, {"regueton|reggaeton|urbano|urbana|dembow|trap|perreo", "Reguetón"},
            {"reggae|ska|dub", "Reggae"}, {"hip hop|rap", "Rap y hip hop"},
            {"jazz|swing|bossa nova|bossa", "Jazz"}, {"blues|country|bluegrass", "Blues y country"},
            {"techno|house|electronica|electronic|electro|trance|edm|dubstep|guaracha", "Electrónica"},
            {"disco music|dance|funk|eurodance|hi nrg|euro disco", "Disco y dance"},
            {"clasica|classical|sinfonia|symphony|sonata|opera|concerto|concierto para", "Clásica"},
            {"instrumental|instrumentales|soundtrack|banda sonora|new age|ambient|relajacion|relajante", "Instrumental"},
            {"cristiana|cristianas|alabanza|alabanzas|adoracion|gospel|worship|christian", "Cristiana"},
            {"pasillo|pasillos|bambuco|bambucos|joropo|joropos|llanera|llaneras|folclor|folklore|folclorica|andina|andinas|folk|currulao|carranga", "Folclor"},
            {"infantil|infantiles|children|kids|ronda infantil", "Infantil"},
            {"rock|metal|punk|grunge|hard rock|indie|alternative", "Rock"}, {"pop", "Pop"}
    };

    // cantantes conocidos por ritmo
    static final String[][] CANTANTES = {
            {"Salsa", "grupo niche|niche|joe arroyo|hector lavoe|willie colon|ruben blades|fruko|fruko y sus tesos|oscar d leon|celia cruz|el gran combo|gran combo|guayacan|guayacan orquesta|eddie santiago|frankie ruiz|jerry rivera|gilberto santa rosa|ismael rivera|sonora poncena|richie ray|ricardo ray|bobby cruz|cheo feliciano|la 33|tito nieves|lalo rodriguez|marc anthony|victor manuelle|grupo gale|orquesta la identidad|the latin brothers|latin brothers|willie rosario|roberto roena|larry harlow|henry fiol|hansel y raul|luis enrique|david pabon|adalberto santiago|maelo ruiz|la suprema corte|adolescentes|adolescent s orquesta"},
            {"Merengue", "wilfrido vargas|juan luis guerra|las chicas del can|los hermanos rosario|hermanos rosario|sergio vargas|elvis crespo|oro solido|eddy herrera|rikarena|tono rosario|johnny ventura|bonny cepeda|olga tanon|la makina|grupo mania|jossie esteban|los toros band|cuco valoy|proyecto uno|ilegales"},
            {"Bachata", "aventura|romeo santos|prince royce|monchy y alexandra|monchy alexandra|frank reyes|zacarias ferreira|antony santos|luis vargas|raulin rodriguez"},
            {"Vallenato", "diomedes diaz|rafael orozco|binomio de oro|el binomio de oro|binomio de oro de america|los diablitos|jorge onate|poncho zuleta|los hermanos zuleta|alfredo gutierrez|carlos vives|los gigantes del vallenato|miguel morales|patricia teheran|las diosas del vallenato|ivan villazon|silvestre dangond|jorge celedon|peter manjarres|felipe pelaez|los inquietos|kaleth morales|nelson velasquez|los betos|alejo duran|enrique diaz|lisandro meza|jean carlos centeno|martin elias|omar geles|beto zabaleta|farid ortiz"},
            {"Cumbia", "los angeles azules|los corraleros de majagual|toto la momposina|celso pina|andres landero|los destellos|rodolfo aicardi|la sonora dinamita|sonora dinamita|margarita la diosa de la cumbia|los angeles negros de la cumbia|armando hernandez|gabriel romero"},
            {"Porro y tropical", "pastor lopez|los hispanos|los graduados|gustavo quintero|lucho bermudez|pacho galan|los melodicos|billo s caracas boys|la billo s|los 50 de joselito|nelson henriquez|los blanco|rodolfo y su tipica|perez prado|damaso perez prado|benny more|compay segundo|buena vista social club|la sonora matancera|sonora matancera|guillermo buitrago|tito cortes|alfredo gutierrez y los caporales|los golden boys|los black stars|la orquesta aragon|los teen agers"},
            {"Bolero", "los panchos|trio los panchos|los tres ases|los tres diamantes|daniel santos|olimpo cardenas|julio jaramillo|leo marini|bienvenido granda|alci acosta|tito rodriguez|lucho gatica|agustin lara|armando manzanero|orlando contreras|virginia lopez|carmen delia dipini|javier solis"},
            {"Balada", "camilo sesto|nino bravo|raphael|jose jose|leo dan|roberto carlos|rocio durcal|jose luis perales|julio iglesias|sandro|leonardo favio|palito ortega|piero|los angeles negros|los terricolas|los pasteles verdes|yuri|ana gabriel|ricardo montaner|franco de vita|myriam hernandez|rocio jurado|dyango|emmanuel|juan gabriel|luis miguel|claudia de colombia|oscar golden|harold|vicky|jeanette|mocedades|pimpinela|paloma san basilio|isabel pantoja|braulio|jose feliciano|marco antonio solis|los bukis|los temerarios|cristian castro|amanda miguel|diego verdaguer|manolo galvan|king clave|heleno|nelson ned|alvaro torres|rudy la scala|kiara|karina|lucia mendez|guillermo davila|basilio|los iracundos|hernaldo zuniga|galy galiano|ricardo arjona|laura pausini|eros ramazzotti|alejandro sanz|chayanne|air supply|bonnie tyler|celine dion|whitney houston"},
            {"Ranchera", "vicente fernandez|pedro infante|jorge negrete|antonio aguilar|jose alfredo jimenez|lola beltran|alejandro fernandez|pepe aguilar|chavela vargas|cornelio reyna|los tigres del norte|ramon ayala|los cadetes de linares|miguel aceves mejia|helenita vargas|lucha villa|flor silvestre|cuco sanchez|gerardo reyes|yolanda del rio|aida cuevas"},
            {"Popular y carrilera", "dario gomez|el charrito negro|charrito negro|luis alberto posada|las hermanitas calle|hermanitas calle|jhonny rivera|johnny rivera|yeison jimenez|jessi uribe|pipe bueno|jhon alex castano|arelys henao|francy|luisito munoz|giovany ayala|dario dario|alzate|paola jara|el caballero gaucho|caballero gaucho|los relicarios|octavio mesa|jose munoz|los trovadores del cuyo|lucio feuillet|fernando burbano|joaquin guiller|grupo exterminador|agustin bedoya|la pava|los legendarios"},
            {"Tango", "carlos gardel|alfredo de angelis|juan d arienzo|osvaldo pugliese|anibal troilo|astor piazzolla|oscar larroca|roberto goyeneche|julio sosa|armando moreno|hugo del carril|libertad lamarque|francisco canaro|enrique rodriguez|agustin magaldi|charlo|alberto castillo"},
            {"Rock en español", "soda stereo|gustavo cerati|enanitos verdes|los enanitos verdes|hombres g|heroes del silencio|los prisioneros|caifanes|mana|charly garcia|fito paez|andres calamaro|los fabulosos cadillacs|cafe tacuba|cafe tacvba|aterciopelados|kraken|miguel mateos|vilma palma|vilma palma e vampiros|git|virus|los toreros muertos|duncan dhu|la union|mecano|nacha pop|danza invisible|compania ilimitada|pasaporte|estados alterados|bunbury|juanes|ekhymosis|los autenticos decadentes|rata blanca|mago de oz|miguel rios|alaska y dinarama|bersuit vergarabat|molotov|la ley|jarabe de palo"},
            {"Rock", "the beatles|beatles|queen|led zeppelin|pink floyd|the rolling stones|rolling stones|guns n roses|ac dc|metallica|nirvana|bon jovi|aerosmith|scorpions|deep purple|black sabbath|kiss|u2|the police|dire straits|creedence clearwater revival|creedence|eagles|the eagles|the doors|jimi hendrix|the who|journey|toto|europe|def leppard|van halen|iron maiden|santana|bruce springsteen|elvis presley|chuck berry|little richard|fleetwood mac|genesis|phil collins|david bowie|the cure|depeche mode|pearl jam|linkin park|coldplay|foreigner|whitesnake|poison|ozzy osbourne|green day|radiohead|the animals|bryan adams|rod stewart|joan jett"},
            {"Pop", "michael jackson|madonna|shakira|abba|britney spears|elton john|george michael|wham|cyndi lauper|ricky martin|thalia|paulina rubio|taylor swift|ed sheeran|adele|bruno mars|lady gaga|katy perry|roxette|a ha|morat|sebastian yatra|camilo|enrique iglesias|carly rae jepsen|backstreet boys|prince"},
            {"Reguetón", "daddy yankee|don omar|wisin y yandel|wisin yandel|maluma|j balvin|karol g|bad bunny|ozuna|nicky jam|anuel aa|feid|tego calderon|zion y lennox|ryan castro|blessd|rauw alejandro|vico c|el general|chino y nacho"},
            {"Reggae", "bob marley|bob marley the wailers|peter tosh|jimmy cliff|ub40|inner circle|gondwana|los pericos|big mountain|shaggy"},
            {"Jazz", "louis armstrong|ella fitzgerald|miles davis|john coltrane|duke ellington|frank sinatra|nat king cole|billie holiday|glenn miller|dave brubeck|george benson|kenny g|norah jones|michael buble|chet baker|charlie parker|stan getz|antonio carlos jobim|diana krall"},
            {"Blues y country", "b b king|bb king|muddy waters|eric clapton|stevie ray vaughan|johnny cash|willie nelson|dolly parton|kenny rogers|john denver|howlin wolf|buddy guy|etta james"},
            {"Disco y dance", "bee gees|donna summer|gloria gaynor|village people|boney m|kc and the sunshine band|earth wind fire|earth wind and fire|chic|modern talking|kool the gang|kool and the gang|sister sledge|la bouche|haddaway|ace of base|eiffel 65|technotronic|snap|dj bobo|corona|sandra|gazebo|c c catch|barry white"},
            {"Electrónica", "david guetta|avicii|tiesto|calvin harris|daft punk|martin garrix|kraftwerk|the chemical brothers|deadmau5|swedish house mafia|jean michel jarre|marshmello|armin van buuren"},
            {"Clásica", "mozart|wolfgang amadeus mozart|beethoven|ludwig van beethoven|bach|johann sebastian bach|vivaldi|antonio vivaldi|chopin|frederic chopin|tchaikovsky|johann strauss|luciano pavarotti|andrea bocelli|handel|debussy"},
            {"Instrumental", "richard clayderman|paul mauriat|ray conniff|franck pourcel|raul di blasio|yanni|enya|ennio morricone|kitaro|fausto papetti|bert kaempfert|la orquesta de james last|james last|percy faith|billy vaughn"},
            {"Folclor", "garzon y collazos|silva y villalba|jorge velosa|los carrangueros|mercedes sosa|los chalchaleros|jorge villamil|inti illimani|quilapayun|los kjarkas|atahualpa yupanqui|facundo cabral|reynaldo armas|simon diaz|cholo valderrama|aries vigoth|luis silva|beatriz arellano|obdulio y julian"},
            {"Cristiana", "marcos witt|jesus adrian romero|alex campos|marcela gandara|hillsong|marco barrientos|danilo montero|rescate|lilly goodman|christine d clario"},
            {"Infantil", "cri cri|topo gigio|xuxa|cantoalegre|pinkfong|la gallina pintadita|la vaca lola"}
    };
    static final Map<String, String> POR_CANTANTE = new java.util.HashMap<>();
    static { for (String[] c : CANTANTES) for (String n : c[1].split("\\|")) if (!POR_CANTANTE.containsKey(n)) POR_CANTANTE.put(n, c[0]); }

    /** Minúsculas, sin tildes ni signos, para comparar. */
    public static String limpio(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        return n.replaceAll("[^a-z0-9]+", " ").trim();
    }

    static boolean tiene(String limpio, String palabras) {
        String t = " " + limpio + " ";
        for (String p : palabras.split("\\|")) if (t.contains(" " + p + " ")) return true;
        return false;
    }

    /** Busca una palabra de ritmo dentro de un texto. "" si no hay. */
    public static String porPalabra(String texto) {
        String t = limpio(texto);
        if (t.isEmpty()) return "";
        for (String[] p : PALABRAS) if (tiene(t, p[0])) return p[1];
        return "";
    }

    public static String porCantante(String artista) {
        String t = limpio(artista);
        if (t.isEmpty()) return "";
        String r = POR_CANTANTE.get(t);
        if (r != null) return r;
        for (String parte : artista.split("(?i)\\s+(feat\\.?|ft\\.?|featuring|con|y su|y sus|&|x|vs\\.?)\\s+|[,;/]")) {
            r = POR_CANTANTE.get(limpio(parte));
            if (r != null) return r;
        }
        return "";
    }

    /** Pasa cualquier nombre de ritmo a uno de los de la app. "" si no lo conoce. */
    public static String normalizar(String r) {
        String t = limpio(r);
        if (t.isEmpty()) return "";
        for (String x : TODOS) if (limpio(x).equals(t)) return x;
        return porPalabra(r);
    }

    /** Pone el ritmo sin internet: etiqueta del archivo, luego el cantante, y si no, carpeta o título (con duda). */
    public static void clasificar(Cancion c, String etiqueta) {
        c.duda = false;
        String tag = normalizar(etiqueta);
        String cant = porCantante(c.artista);
        String nom = porPalabra(c.titulo);
        if (nom.equals("Navidad")) { c.ritmo = nom; return; }
        if (!cant.isEmpty() && (tag.isEmpty() || tag.equals("Pop") || tag.equals("Rock") || tag.equals("Porro y tropical") || tag.equals("Otros"))) { c.ritmo = cant; return; }
        if (!tag.isEmpty()) { c.ritmo = tag; return; }
        String car = porPalabra(c.carpeta);
        if (!car.isEmpty()) { c.ritmo = car; c.duda = true; return; }
        if (!nom.isEmpty()) { c.ritmo = nom; c.duda = true; return; }
        c.ritmo = "";
        c.duda = true;
    }

    static final String BASURA = "(?i)\\s*[\\(\\[][^\\)\\]]*(official|oficial|video|audio|lyric|letra|hd|hq|4k|remaster|visualizer|kbps|karaoke version)[^\\)\\]]*[\\)\\]]|\\s*[\\(\\[]?\\b(\\d{2,3} ?kbps|official (music )?video|video oficial|audio oficial|con letra)\\b[\\)\\]]?";

    /** Saca cantante y título del nombre del archivo: «01. Cantante - Título (Video Oficial).mp3». */
    public static void porNombre(Cancion c) {
        String base = c.ruta.substring(c.ruta.lastIndexOf('/') + 1);
        int p = base.lastIndexOf('.');
        if (p > 0) base = base.substring(0, p);
        base = base.replace('_', ' ').replaceAll(BASURA, "").replaceAll("^\\s*\\d{1,3}\\s*[.\\-)]\\s*", "").replaceAll("\\s+", " ").trim();
        boolean sinArtista = c.artista.isEmpty() || c.artista.equalsIgnoreCase("<unknown>");
        if (sinArtista) c.artista = "";
        String t = c.titulo.replace('_', ' ').replaceAll(BASURA, "").replaceAll("\\s+", " ").trim();
        if (sinArtista) {
            String[] a = base.split("\\s+[-–—]\\s+", 2);
            if (a.length == 2 && !a[0].trim().isEmpty() && !a[1].trim().isEmpty()) {
                String x = a[0].trim(), y = a[1].trim();
                boolean alReves = porCantante(x).isEmpty() && !porCantante(y).isEmpty(); // «Título - Cantante»
                c.artista = alReves ? y : x;
                t = alReves ? x : y;
            } else if (t.isEmpty()) t = base;
        }
        c.titulo = t.isEmpty() ? (base.isEmpty() ? "Sin nombre" : base) : t;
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
        if (rit == null) { String x = porPalabra(resto); if (!x.isEmpty()) rit = Arrays.asList(x); }
        boolean conFecha = desde > 0, filtra = conFecha || vieja;
        final boolean v = vieja;
        if (rit != null || (filtra && resto.isEmpty()) || (filtra && resto.equals("musica"))) {
            for (Cancion c : todas) if ((rit == null || rit.contains(c.ritmo)) && (!conFecha || (c.anio >= desde && c.anio <= hasta)) && (!v || vieja(c))) r.add(c);
            if (!r.isEmpty()) return r;
        }
        return buscar(todas, q);
    }

    /** Búsqueda normal: todas las palabras en título, cantante, álbum, ritmo o carpeta. */
    public static List<Cancion> buscar(List<Cancion> todas, String texto) {
        List<Cancion> r = new ArrayList<>();
        String q = limpio(texto);
        if (q.isEmpty()) return r;
        String[] ps = q.split(" ");
        for (Cancion c : todas) {
            String h = limpio(c.titulo + " " + c.artista + " " + c.album + " " + c.ritmo + " " + c.carpeta.substring(c.carpeta.lastIndexOf('/') + 1));
            boolean si = true;
            for (String p : ps) if (!h.contains(p)) { si = false; break; }
            if (si) r.add(c);
        }
        return r;
    }
}
