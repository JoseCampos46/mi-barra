package co.jose.mibarra;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v89: cuentas de «Mis gastos» de ChpCompras. Sin nada de Android (se prueba suelto).
 *  Semana de lunes a domingo; quincena del 1 al 15 y del 16 a fin de mes; mes y año del almanaque. */
final class GastosCompras {
    private GastosCompras() {}

    static final int SEMANA = 0, QUINCENA = 1, MES = 2, ANO = 3;
    static final Locale ES = new Locale("es", "CO");
    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};

    /** Una lista ya comprada (o todavía no). */
    static final class Compra {
        long cuando, total; String almacen = ""; boolean comprado;
        List<String[]> filas = new ArrayList<>();      // {artículo, cantidad con unidad, valor, total}
    }

    static final class Tienda { String nombre; long total; int pct; }

    /** {inicio, fin (sin incluir)} del periodo; atras = 0 es el de hoy, 1 el anterior… */
    static long[] periodo(int tipo, int atras, long hoy) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(hoy);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long a;
        if (tipo == SEMANA) {
            int d = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;      // lunes = 0
            c.add(Calendar.DAY_OF_MONTH, -d - 7 * atras);
            a = c.getTimeInMillis();
            c.add(Calendar.DAY_OF_MONTH, 7);
        } else if (tipo == QUINCENA) {
            int q = c.get(Calendar.YEAR) * 24 + c.get(Calendar.MONTH) * 2 + (c.get(Calendar.DAY_OF_MONTH) > 15 ? 1 : 0) - atras;
            c.set(q / 24, (q % 24) / 2, q % 2 == 0 ? 1 : 16);
            a = c.getTimeInMillis();
            q++;
            c.set(q / 24, (q % 24) / 2, q % 2 == 0 ? 1 : 16);
        } else if (tipo == MES) {
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.add(Calendar.MONTH, -atras);
            a = c.getTimeInMillis();
            c.add(Calendar.MONTH, 1);
        } else {
            c.set(c.get(Calendar.YEAR) - atras, Calendar.JANUARY, 1);
            a = c.getTimeInMillis();
            c.add(Calendar.YEAR, 1);
        }
        return new long[]{a, c.getTimeInMillis()};
    }

    static String nombre(int tipo, long[] p) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(p[0]);
        b.setTimeInMillis(p[1] - 1);
        String ma = MESES[a.get(Calendar.MONTH)], mb = MESES[b.get(Calendar.MONTH)];
        if (tipo == ANO) return "Año " + a.get(Calendar.YEAR);
        if (tipo == MES) return ma + " " + a.get(Calendar.YEAR);
        String x = ma.equals(mb) ? "" : " " + ma.substring(0, 3).toLowerCase();
        return a.get(Calendar.DAY_OF_MONTH) + x + " al " + b.get(Calendar.DAY_OF_MONTH) + " " + mb.substring(0, 3).toLowerCase() + " " + b.get(Calendar.YEAR);
    }

    static List<Compra> dentro(List<Compra> l, long[] p, boolean comprado) {
        List<Compra> r = new ArrayList<>();
        for (Compra c : l) if (c.comprado == comprado && c.cuando >= p[0] && c.cuando < p[1]) r.add(c);
        Collections.sort(r, (x, y) -> Long.compare(x.cuando, y.cuando));
        return r;
    }

    static long suma(List<Compra> l) { long s = 0; for (Compra c : l) s += c.total; return s; }

    /** Por almacén, del que más al que menos, con su porcentaje. */
    static List<Tienda> tiendas(List<Compra> l) {
        Map<String, Tienda> m = new LinkedHashMap<>();
        long s = suma(l);
        for (Compra c : l) {
            String n = c.almacen.trim().isEmpty() ? "Sin almacén" : c.almacen.trim();
            Tienda t = m.get(CompraVoz.nrm(n));
            if (t == null) { t = new Tienda(); t.nombre = n; m.put(CompraVoz.nrm(n), t); }
            t.total += c.total;
        }
        List<Tienda> r = new ArrayList<>(m.values());
        for (Tienda t : r) t.pct = s == 0 ? 0 : (int) Math.round(100.0 * t.total / s);
        Collections.sort(r, (x, y) -> Long.compare(y.total, x.total));
        return r;
    }

    /** «20 % menos que noviembre 2026». Vacío si antes no hubo gastos. */
    static String compara(long ahora, long antes, String nombreAntes, boolean vaCorriendo) {
        if (antes <= 0) return "";
        String lleva = vaCorriendo ? "Hasta hoy, " : "";
        if (ahora == antes) return lleva + "igual que " + nombreAntes;
        long p = Math.round(100.0 * Math.abs(ahora - antes) / antes);
        String s = p + " % " + (ahora < antes ? "menos" : "más") + " que " + nombreAntes;
        return vaCorriendo ? lleva + s : s;
    }

    /** Lo que se le pregunta a Alex: {tipo, atrás, 1 si pregunta por el almacén}, o null si no es de gastos. */
    static int[] pregunta(String dicho) {
        String t = CompraVoz.nrm(dicho).replaceFirst("^(?:oye |hey )?(?:alex|alexa|alec|alice|alis)[ ,]+", "").replaceAll("[¿?¡!.,]", "").trim();
        if (!t.matches(".*\\bgast(?:e|o|os|ado|amos|ando)\\b.*")) return null;
        if (!t.matches("^(?:y |dime |digame |muestra |muestrame |muestreme |abre |abra |ver |a ver )*(?:cuanto|cuanta|donde|en (?:que|cual|donde)|que (?:almacen|supermercado|tienda)|cual|mis gastos|los gastos|gastos|el gasto|lo que).*")) return null;
        boolean donde = t.matches(".*\\b(?:donde|almacen|supermercado|tienda)\\b.*");
        boolean pasado = t.matches(".*\\b(?:pasad[oa]|anterior|antepasad[oa])\\b.*");
        int tipo = t.contains("semana") ? SEMANA : t.matches(".*\\b(?:quincena|quince dias|15 dias)\\b.*") ? QUINCENA : t.matches(".*\\bano\\b.*") ? ANO : t.matches(".*\\bmes\\b.*") ? MES : donde ? ANO : MES;
        return new int[]{tipo, pasado ? 1 : 0, donde ? 1 : 0};
    }
}
