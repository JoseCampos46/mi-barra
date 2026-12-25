package co.jose.mibarra;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v88: entiende lo que se dice comprando: «almacén D1», «una caja de leche que vale 42.000 y trae 12 unidades».
 * No usa internet ni nada de Android (se prueba suelto). No pregunta: lo que no se dijo queda vacío (null).
 */
final class CompraVoz {
    private CompraVoz() {}

    /** Un artículo (o un pedazo de artículo) de lo que se dijo. */
    static final class Item {
        String nombre = "";
        Double cant;
        String unidad;      // libra, kilo, unidad, caja… null = no se dijo
        Long valor;         // de cada unidad
        Integer trae;
        String traeQue;     // unidades, paqueticos…
        boolean solo() { return nombre.isEmpty(); }
        boolean nada() { return nombre.isEmpty() && cant == null && unidad == null && valor == null && trae == null; }
    }

    static final class Dicho {
        String almacen;
        final List<Item> items = new ArrayList<>();
    }

    static String nrm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
    }

    static String mayus(String s) {
        s = s.trim();
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---------------- Unidades ----------------
    private static final Map<String, String> UNI = new HashMap<>();
    static {
        String[][] u = {{"libra", "libras", "lb", "lbs"}, {"kilo", "kilos", "kg", "kilogramo", "kilogramos"}, {"unidad", "unidades", "und"},
                {"caja", "cajas", "cajita", "cajitas"}, {"paquete", "paquetes", "paquetico", "paqueticos", "paca", "pacas"}, {"bolsa", "bolsas", "bolsita", "bolsitas"},
                {"docena", "docenas"}, {"botella", "botellas"}, {"frasco", "frascos"}, {"tarro", "tarros"}, {"lata", "latas"}, {"litro", "litros"},
                {"galon", "galones"}, {"bandeja", "bandejas"}, {"cubeta", "cubetas", "panal", "panales"}, {"rollo", "rollos"}, {"sobre", "sobres"},
                {"bulto", "bultos"}, {"arroba", "arrobas"}, {"atado", "atados", "manojo", "manojos"}, {"par", "pares"}, {"barra", "barras"}, {"tira", "tiras"}};
        for (String[] g : u) for (String x : g) UNI.put(x, g[0]);
        UNI.put("paca", "paca"); UNI.put("pacas", "paca");
    }

    static String plural(String u, double n) {
        if (u == null) return "";
        if (n == 1 || n == 0.5) return u;
        if (u.equals("unidad")) return "unidades";
        if (u.equals("galon")) return "galones";
        if (u.equals("par")) return "pares";
        return u + "s";
    }

    /** «cada una» o «cada uno» según lo que trae. */
    static String cada(String que) {
        String q = que == null ? "" : nrm(que);
        return q.matches(".*(o|os|sobres?|paquetes?|panes|pan|jabones|pares)$") ? "cada uno" : "cada una";
    }

    // ---------------- Almacenes ----------------
    private static final String[][] TIENDAS = {
            {"D1", "(?:tiendas? )?(?:d ?1|de ?1|de ?uno?|d ?uno|di uno|deuno|the one)"},
            {"Galerías", "galerias?(?: plaza)?"},
            {"Comfandi", "(?:com|con|kon) ?fand[iy]"},
            {"Dollarcity", "(?:dollar|dolar|dolares) ?(?:city|siti|citi|sity)"},
            {"Ara", "(?:tiendas? )?ara"}, {"Metro", "metro"}, {"Éxito", "exito"}, {"Jumbo", "jumbo"}, {"Olímpica", "(?:super ?tiendas? )?olimpica"},
            {"Homecenter", "home ?center"}, {"Alkosto", "alkosto|alcosto"}, {"Makro", "makro|macro"}, {"Carulla", "carulla"}, {"Super Inter", "super ?inter"}, {"VO5", "v ?o ?5"}};

    private static final String ANTES = "(?:(?:estoy|estamos|ando|andamos|ya|voy|vamos|entre|llegue|compro|comprando|compras?|es)\\b ?)*(?:en|a|al)? ?(?:el|la|los|las)? ?";

    /** {almacén, resto de la frase} o null si no nombró almacén. */
    private static String[] tienda(String o) {
        String t = igualLargo(o);
        for (String[] x : TIENDAS) {
            // «almacén D1», «estoy en el D1», «en el D1»; o la frase entera es el almacén
            Matcher m = Pattern.compile("(?:^|(?<= ))(?:" + ANTES + "(?:almacen|supermercado|tienda) (?:es |de |del |el |la )?|(?:estoy|estamos|ando|voy|vamos|llegue|comprando|comprar) (?:en|a|al) (?:el |la |las |los )?|en (?:el |la |las |los )?)(?:" + x[1] + ")(?= |$)").matcher(t);
            if (m.find()) return new String[]{x[0], (o.substring(0, m.start()) + " " + o.substring(m.end())).trim()};
            if (t.matches("(?:el |la |las |los )?(?:" + x[1] + ")")) return new String[]{x[0], ""};
        }
        Matcher m = Pattern.compile("^" + ANTES + "(?:almacen|supermercado|tienda) (?:es |se llama )?(.{2,40}?)(?= (?:voy a|un|una|\\d+|quiero|comprar)(?: |$)|$)").matcher(t);
        if (m.find()) return new String[]{mayus(o.substring(m.start(1), m.end(1))), o.substring(m.end()).trim()};
        return null;
    }

    /** Minúsculas sin tildes, letra por letra (mismo largo que el original). */
    private static String igualLargo(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            String n = nrm(String.valueOf(s.charAt(i)));
            b.append(n.isEmpty() ? s.charAt(i) : n.charAt(0));
        }
        return b.toString();
    }

    // ---------------- Números ----------------
    private static final Map<String, Integer> NUM = new HashMap<>();
    static {
        String[] a = {"cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte",
                "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve"};
        for (int i = 0; i < a.length; i++) NUM.put(a[i], i);
        NUM.put("un", 1); NUM.put("una", 1); NUM.put("veintiun", 21); NUM.put("veintiuna", 21);
        String[] d = {"treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"};
        for (int i = 0; i < d.length; i++) NUM.put(d[i], 30 + 10 * i);
        String[] c = {"cien", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos"};
        for (int i = 0; i < c.length; i++) NUM.put(c[i], 100 * (i + 1));
        NUM.put("ciento", 100);
    }

    /** Una palabra de la frase; si es número trae su valor. */
    private static final class Pal {
        String o, n; Double v; boolean plata, corte;
        Pal(String o) { this.o = o; this.n = nrm(o); }
    }

    private static Double cifra(String n) {
        if (n.matches("\\d{1,3}(?:[.,]\\d{3})+")) return Double.parseDouble(n.replaceAll("[.,]", ""));
        if (n.matches("\\d+[.,]\\d{1,2}")) return Double.parseDouble(n.replace(',', '.'));
        if (n.matches("\\d{1,9}")) return Double.parseDouble(n);
        return null;
    }

    private static List<Pal> palabras(String frase) {
        List<Pal> crudas = new ArrayList<>();
        for (String w : frase.replace("$", " $").replaceAll("\\$\\s+", "\\$").trim().split("\\s+")) {
            boolean plata = w.startsWith("$");
            boolean corte = w.matches(".*[,;.:]$");
            w = w.replaceAll("^[$¿¡(\"]+|[,;.:)?!\"]+$", "");
            if (w.isEmpty()) continue;
            Matcher pg = Pattern.compile("^(\\d+(?:[.,]\\d+)?)(kg|kilos?|lbs?|libras?|mil)$", Pattern.CASE_INSENSITIVE).matcher(w);
            if (pg.matches()) { Pal a = new Pal(pg.group(1)); a.plata = plata; crudas.add(a); w = pg.group(2); plata = false; }
            Pal p = new Pal(w);
            p.plata = plata; p.corte = corte;
            crudas.add(p);
        }
        List<Pal> r = new ArrayList<>();
        int i = 0;
        while (i < crudas.size()) {
            Pal p = crudas.get(i);
            Double c = cifra(p.n);
            if (c != null || NUM.containsKey(p.n) || p.n.equals("mil")) {
                double total = 0, grupo = 0;
                int j = i; boolean seguir = true, corte = false;
                double ult = Double.MAX_VALUE;      // cada parte debe ser menor que la anterior: 42 mil 500, no «2 2»
                StringBuilder txt = new StringBuilder();
                while (j < crudas.size() && seguir) {
                    Pal q = crudas.get(j);
                    Double cq = cifra(q.n);
                    if (q.n.equals("mil") || q.n.matches("lucas?")) {
                        if (total > 0) break;
                        total = (grupo == 0 ? 1 : grupo) * 1000; grupo = 0; ult = 1000;
                    } else if (cq != null) {
                        if (j > i && !(total > 0 && grupo == 0 && cq < 1000)) break;
                        grupo += cq; ult = 1;
                    } else if (NUM.containsKey(q.n)) {
                        int v = NUM.get(q.n);
                        if (grupo > 0 && !(v < ult && (ult >= 100 && ult % 100 == 0 && v < 100 || ult >= 30 && ult < 100 && v < 10))) break;
                        if (total > 0 && grupo == 0 && v >= 1000) break;
                        // «cuarenta una bolsa»: sin la «y» no se pega
                        if (grupo > 0 && ult < 100 && !(j > 0 && crudas.get(j - 1).n.equals("y"))) break;
                        grupo += v; ult = v;
                    } else if (q.n.equals("y") && grupo > 0 && ult >= 30 && ult < 100 && j + 1 < crudas.size()
                            && NUM.containsKey(crudas.get(j + 1).n) && NUM.get(crudas.get(j + 1).n) < 10
                            && !(j + 2 < crudas.size() && UNI.containsKey(crudas.get(j + 2).n) && crudas.get(j + 1).n.startsWith("un"))) {
                        j++; continue;
                    } else break;
                    txt.append(txt.length() > 0 ? " " : "").append(q.o);
                    corte = q.corte;
                    j++;
                    if (q.corte) seguir = false;
                }
                Pal x = new Pal(txt.toString());
                x.v = total + grupo; x.plata = p.plata; x.corte = corte;
                r.add(x);
                i = Math.max(j, i + 1);
            } else {
                if (p.n.equals("medio") || p.n.equals("media")) {
                    // «dos libras y media», «libra y media», «2 y medio kilos»
                    int k = r.size();
                    if (k >= 2 && r.get(k - 1).n.equals("y")) {
                        Pal u = r.get(k - 2);
                        if (UNI.containsKey(u.n)) {
                            if (k >= 3 && r.get(k - 3).v != null) { r.get(k - 3).v += 0.5; r.remove(k - 1); u.corte = p.corte; i++; continue; }
                            Pal uno = new Pal("uno"); uno.v = 1.5; r.remove(k - 1); r.add(k - 2, uno); i++; continue;
                        }
                        if (u.v != null) { u.v += 0.5; r.remove(k - 1); i++; continue; }
                    }
                    if (i + 1 < crudas.size() && UNI.containsKey(crudas.get(i + 1).n)) p.v = 0.5;
                }
                r.add(p);
                i++;
            }
        }
        // «un cuarto de libra»
        for (int k = 0; k + 3 < r.size(); k++)
            if (r.get(k).v != null && r.get(k).v == 1 && r.get(k + 1).n.equals("cuarto") && r.get(k + 2).n.equals("de") && UNI.containsKey(r.get(k + 3).n)) {
                r.get(k).v = 0.25; r.remove(k + 2); r.remove(k + 1);
            }
        return r;
    }

    // ---------------- Artículos ----------------
    private static final String RELLENO = "voy|vamos|a|comprar|llevar|llevo|llevamos|compre|compro|quiero|necesito|apunta|apunte|anota|anote|agrega|agregue|pon|ponga|escribe|escriba|tambien|ademas|luego|despues|ahora|entonces|bueno|listo|okay|ok|y|que|e|siguiente|otro|articulo|producto|me|le|por|favor|alex|alexa|alice|eh|este|pues";

    static Dicho entender(String frase) {
        Dicho d = new Dicho();
        String f = frase.trim().replaceAll("\\s+", " ").replaceFirst("(?i)^(?:oye |hey |ey )?(?:alex|alexa|álex|alec|alice|alis)[,. ]+(?=\\S)", "");
        String limpia = f.replaceAll("[,;:]+(?= )|[.](?= |$)", " ,").replaceAll("\\s+", " ").trim();
        String[] t = tienda(limpia.replace(" ,", ""));
        if (t != null) { d.almacen = t[0]; f = t[1]; }
        if (f.trim().isEmpty()) return d;
        for (List<Pal> p : partir(palabras(f))) {
            Item it = uno(p);
            if (!it.nada()) d.items.add(it);
        }
        return d;
    }

    private static boolean es(List<Pal> l, int i, String re) { return i >= 0 && i < l.size() && l.get(i).n.matches(re); }
    private static boolean esUni(List<Pal> l, int i) { return i >= 0 && i < l.size() && l.get(i).v == null && UNI.containsKey(l.get(i).n); }
    private static final String TRAE = "trae|traen|viene|vienen|contiene|contienen|tiene|tienen";
    private static final String VALE = "vale|valen|cuesta|cuestan|valor|precio|costo|cobran|valio|costo|sale|salen|dan";
    private static final String MEDIDA = "gramos?|gr?|grs|ml|mililitros?|cc|centimetros?|cm|metros?|mts?|litros?|lt?|onzas?|oz|pulgadas?|watts?|vatios|w|voltios|por|%|porciento|anos|meses";

    /** Varios artículos dichos de corrido: corta en «voy a comprar» y cuando, ya dicho el precio, empieza otra cantidad con su unidad. */
    private static List<List<Pal>> partir(List<Pal> p) {
        List<List<Pal>> r = new ArrayList<>();
        List<Pal> a = new ArrayList<>();
        boolean precio = false;
        for (int i = 0; i < p.size(); i++) {
            boolean corta = false;
            if (es(p, i, "voy|vamos") && es(p, i + 1, "a") && es(p, i + 2, "comprar|llevar|apuntar")) corta = true;
            else if (es(p, i, "tambien|ademas|siguiente") && !a.isEmpty()) corta = true;
            else if (precio && p.get(i).v != null && !p.get(i).plata && esUni(p, i + 1) && !es(p, i - 1, TRAE + "|con|de|por|son|a")) corta = true;
            else if (precio && p.get(i).v != null && !p.get(i).plata && p.get(i).v < 100 && i + 1 < p.size() && p.get(i + 1).v == null
                    && !es(p, i + 1, "y|que|" + MEDIDA + "|" + VALE + "|pesos?") && !es(p, i - 1, TRAE + "|con|de|por|son|a|cada")) corta = true;
            if (corta && !a.isEmpty()) { r.add(a); a = new ArrayList<>(); precio = false; }
            a.add(p.get(i));
            if (p.get(i).v != null && esPrecio(p, i)) precio = true;
        }
        if (!a.isEmpty()) r.add(a);
        return r;
    }

    private static boolean esPrecio(List<Pal> p, int i) {
        Pal x = p.get(i);
        if (x.v == null || es(p, i + 1, MEDIDA)) return false;
        if (x.plata || es(p, i + 1, "pesos?|barras") && x.v >= 50) return true;
        if (es(p, i - 1, TRAE)) return false;
        if (es(p, i - 1, VALE) || es(p, i - 1, "a|de|es|en") && es(p, i - 2, VALE)) return true;
        return x.v >= 100 && !esUni(p, i + 1);
    }

    private static Item uno(List<Pal> l) {
        l = new ArrayList<>(l);
        Item it = new Item();
        while (!l.isEmpty() && l.get(0).v == null && l.get(0).n.matches(RELLENO) && !(es(l, 0, "a|por") && l.size() > 1 && l.get(1).v != null)) l.remove(0);

        // 1. cuántas trae
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).v != null || !l.get(i).n.matches(TRAE)) continue;
            int j = i + 1;
            while (es(l, j, "con|de|por|a|en|como")) j++;
            if (j >= l.size() || l.get(j).v == null || l.get(j).plata) continue;
            it.trae = (int) Math.round(l.get(j).v);
            int fin = j + 1;
            if (fin < l.size() && !l.get(j).corte && l.get(fin).v == null && !es(l, fin, "y|que|a|de|en|" + VALE + "|" + RELLENO)) it.traeQue = l.get(fin++).n.isEmpty() ? null : l.get(fin - 1).o.toLowerCase();
            int ini = i;
            while (ini > 0 && es(l, ini - 1, "que|y|el|la|cual")) ini--;
            l.subList(ini, fin).clear();
            break;
        }
        if (it.trae == null) for (int i = 1; i + 1 < l.size(); i++)      // «caja de leche por 12 unidades»
            if (es(l, i - 1, "por|de|x") && l.get(i).v != null && l.get(i).v >= 2 && l.get(i).v == Math.rint(l.get(i).v) && es(l, i + 1, "unidades|und") && i > 1) {
                it.trae = (int) Math.round(l.get(i).v); it.traeQue = "unidades";
                l.subList(i - 1, i + 2).clear();
                break;
            }
        if (it.trae != null && it.trae < 1) it.trae = null;
        if (it.trae != null && it.traeQue == null) it.traeQue = "unidades";

        // 2. el valor
        int k = -1;
        for (int i = 0; i < l.size() && k < 0; i++) if (l.get(i).v != null && esPrecio(l, i) && (l.get(i).plata || es(l, i - 1, VALE) || es(l, i - 2, VALE))) k = i;
        for (int i = l.size() - 1; i >= 0 && k < 0; i--) if (l.get(i).v != null && esPrecio(l, i)) k = i;
        boolean todo = false; String porUni = null;
        if (k >= 0) {
            double v = l.get(k).v;
            it.valor = Math.round(v);
            int fin = k + 1;
            while (es(l, fin, "pesos?|barras")) fin++;
            int g = fin;
            while (es(l, g, "en|por|el|la|las|los|cada|de")) g++;
            if (es(l, g, "total|todos?|todas?")) { todo = true; fin = g + 1; }
            else if (g > fin && es(l, g, "una?|uno")) fin = g + 1;
            else if (g > fin && esUni(l, g)) { porUni = UNI.get(l.get(g).n); fin = g + 1; }
            else if (g > fin && es(l, fin, "por") && g < l.size() && l.get(g).v != null) { todo = true; fin = g + 1; }
            else if (es(l, fin, "cada") && fin + 1 < l.size() && l.get(fin + 1).v != null) fin += 2;
            int ini = k;
            while (ini > 0 && es(l, ini - 1, "a|de|en|por|es|que|y|se|el|la|su|" + VALE)) {
                if (es(l, ini - 1, "de|el|la|su|que|y|se") && !es(l, ini, VALE) && ini != k) break;
                ini--;
            }
            l.subList(ini, fin).clear();
        }

        // 3. cantidad y unidad: al principio, o después del nombre
        int q = -1;
        while (es(l, 0, "el|la|los|las|unos|unas") && l.size() > 1) l.remove(0);
        if (!l.isEmpty() && l.get(0).v != null && !es(l, 1, MEDIDA) ) q = 0;
        else if (!l.isEmpty() && l.get(0).v != null && esUni(l, 1)) q = 0;     // litros
        else for (int i = 1; i + 1 < l.size(); i++) if (l.get(i).v != null && esUni(l, i + 1) && !es(l, i - 1, "de|por|x") && !es(l, i + 1, "litros?")) { q = i; break; }
        if (q >= 0) {
            it.cant = l.get(q).v;
            int fin = q + 1;
            if (esUni(l, fin)) { it.unidad = UNI.get(l.get(fin).n); fin++; if (es(l, fin, "de|del")) fin++; }
            l.subList(q, fin).clear();
        } else if (esUni(l, 0) && (l.size() == 1 || es(l, 1, "de"))) {          // «caja de leche»
            it.cant = 1.0; it.unidad = UNI.get(l.get(0).n);
            l.subList(0, Math.min(2, l.size())).clear();
        }
        // «paquetes rosquillas»: la unidad no se repite en el nombre
        if (l.size() > 1 && esUni(l, 0)) {
            String u = UNI.get(l.get(0).n);
            if (u.equals(it.unidad)) l.remove(0);
            else if (it.unidad == null && u.matches("paquete|libra|kilo|docena|unidad")) {
                it.unidad = u;
                if (it.cant == null && l.get(0).n.equals(u)) it.cant = 1.0;
                l.remove(0);
            }
        }
        if (it.valor != null && todo && it.cant != null && it.cant > 0) it.valor = Math.round(it.valor / it.cant);
        if (it.valor != null && porUni != null) {
            if (it.unidad == null) { it.unidad = porUni; }
            else if (it.unidad.equals("kilo") && porUni.equals("libra")) it.valor *= 2;
            else if (it.unidad.equals("libra") && porUni.equals("kilo")) it.valor = Math.round(it.valor / 2.0);
        }

        // 4. lo que queda es el nombre
        while (!l.isEmpty() && es(l, 0, "de|del|y|que|a|en|" + VALE + "|" + TRAE) ) l.remove(0);
        while (!l.isEmpty() && es(l, l.size() - 1, "de|del|y|que|a|en|por|con|pesos?|cada|" + VALE + "|" + TRAE + "|voy|el|la|listo")) l.remove(l.size() - 1);
        StringBuilder b = new StringBuilder();
        for (Pal x : l) b.append(b.length() > 0 ? " " : "").append(x.o);
        it.nombre = mayus(b.toString());
        return it;
    }

    // ---------------- Correcciones ----------------
    static final class Cambio {
        String que;          // valor, cant, nombre, unidad, trae, almacen, borrar, deshacer
        int numero = 0;      // artículo 2; 0 = no dijo número
        String donde = "";   // «de la leche»
        String texto = "";
        Double num;
    }

    /** «corrige el precio, 45.000», «cambia la cantidad del artículo 2 a 3», «borra la leche», «deshacer». Si no es orden, null. */
    static Cambio orden(String frase) {
        String f = frase.trim().replaceFirst("(?i)^(?:oye |hey |ey )?(?:alex|alexa|álex|alec|alice|alis)[,. ]+(?=\\S)", "").replaceAll("[,;:]+(?= |$)", "").replaceAll("[.]$", "").replaceAll("\\s+", " ").trim();
        String t = igualLargo(f);
        Cambio c = new Cambio();
        if (t.matches("(?:deshacer|deshaga|deshaz|devuelva|devuelve)(?: eso| lo ultimo)?")) { c.que = "deshacer"; return c; }
        Matcher b = Pattern.compile("^(?:borrar?|borre|quitar?|quite|elimina|elimine|saca|saque) ?(.*)$").matcher(t);
        if (b.find()) { c.que = "borrar"; donde(c, b.group(1)); return c; }
        Matcher m = Pattern.compile("^(?:corregir|corrige|corrija|corrijo|cambia|cambie|cambiar|arregla|arregle) ?(.*)$").matcher(t);
        if (!m.find()) return null;
        String o = f.substring(m.start(1)), r = m.group(1);
        String[][] campos = {{"valor", "(?:el )?(?:precio|valor|costo)"}, {"cant", "(?:la )?cantidad"}, {"nombre", "(?:el )?(?:nombre|articulo(?! \\d| numero))"}, {"unidad", "(?:la )?unidad"}, {"trae", "(?:lo que |cuantos |cuantas )?(?:trae|traen)"}, {"almacen", "(?:el )?almacen"}};
        for (String[] x : campos) {
            Matcher q = Pattern.compile("^" + x[1] + "(?= |$) ?").matcher(r);
            if (q.find()) { c.que = x[0]; o = o.substring(q.end()); r = r.substring(q.end()); break; }
        }
        if ("almacen".equals(c.que)) {
            c.texto = o.replaceFirst("(?i)^(?:a|por|es)\\s+", "").trim();
            String[] x = tienda("almacen " + c.texto);
            c.texto = x != null ? x[0] : mayus(c.texto);
            return c;
        }
        // de cuál: «del artículo 2», «de la leche … a 45000»
        Matcher n = Pattern.compile("^(?:de |del )?(?:el |la )?(?:articulo|numero|fila|renglon)(?: numero)? (\\S+) ?").matcher(r);
        if (n.find()) {
            Double v = numero(n.group(1));
            if (v != null) { c.numero = v.intValue(); o = o.substring(n.end()); r = r.substring(n.end()); }
        }
        List<Pal> p = palabras(o);
        while (es(p, 0, "a|por|es|son|de|del|el|la|los|las") ) p.remove(0);
        if (c.que != null && c.que.matches("nombre|unidad")) {
            StringBuilder s = new StringBuilder();
            for (Pal x : p) s.append(s.length() > 0 ? " " : "").append(x.o);
            c.texto = s.toString();
            if (c.que.equals("unidad")) { String u = UNI.get(nrm(c.texto)); if (u == null) return c.texto.isEmpty() ? c : null; c.texto = u; }
            return c;
        }
        int k = -1;
        for (int i = p.size() - 1; i >= 0; i--) if (p.get(i).v != null) { k = i; break; }
        if (k < 0) return c.que == null ? null : c;
        c.num = p.get(k).v;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < k; i++) if (!es(p, i, "a|por|es|de|del|el|la|vale|precio|valor|que")) s.append(s.length() > 0 ? " " : "").append(p.get(i).n);
        c.donde = s.toString();
        if (c.que == null) c.que = c.num >= 100 ? "valor" : "cant";
        return c;
    }

    private static void donde(Cambio c, String r) {
        Matcher n = Pattern.compile("^(?:el |la )?(?:articulo|numero|fila|renglon)(?: numero)? (\\S+)$").matcher(r);
        if (n.find() && numero(n.group(1)) != null) { c.numero = numero(n.group(1)).intValue(); return; }
        c.donde = r.replaceFirst("^(?:el |la |los |las )", "").replaceFirst("^(?:ultimo|ultima|articulo|ultimo articulo|eso|ese)$", "").trim();
    }

    static Double numero(String s) {
        List<Pal> p = palabras(s);
        return p.size() == 1 ? p.get(0).v : null;
    }

    /** «cerrar», «Alex, cerrar», «ya, cierre», «cerrar Alex». */
    static boolean cerrar(String dicho) {
        return nrm(dicho).replaceAll("[.,;:!¡]", " ").replaceAll("\\s+", " ").trim()
                .matches("(?:(?:ya|a|oye|hey|bueno|listo|okay|ok|y|alex|alexa|alec|alice|alis|ales) )*(?:cerrar|cierra|cierre|cierrate|cierrese|cerrate)(?: (?:cerrar|cierra|cierre|ya|por favor|alex|alexa|alice|alis))*");
    }

    /** «dos libras de arroz 3000 cerrar»: lo que va antes de la orden, o null si no termina en cerrar. */
    static String antesDeCerrar(String dicho) {
        Matcher m = Pattern.compile("^(.*?\\S)[ ,.]+(?:(?:ya|alex|alexa|álex|alice)[ ,]+)*cerrar[.]?$", Pattern.CASE_INSENSITIVE).matcher(dicho.trim());
        return m.find() && !cerrar(dicho) ? m.group(1) : null;
    }

    static String unidadDe(String s) { return UNI.get(nrm(s)); }
}
