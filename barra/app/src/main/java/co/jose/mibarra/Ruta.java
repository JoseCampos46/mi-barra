package co.jose.mibarra;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Versión 67: a qué app mandar una pantalla que no vive en esta app. */
final class Ruta {
    private Ruta() {}

    /** Pantallas que viven en apps que no salen de este proyecto. */
    private static String[] externa(String clase) {
        String c = clase.substring(clase.lastIndexOf('.') + 1);
        switch (c) {
            case "SaludosActivity": return new String[]{"co.jose.chpsaludos", "ChpSaludos"};
            case "ControlTvActivity": return new String[]{"co.jose.micontrol", "Mi Control"};
            case "PreciosActivity": return new String[]{"com.chepegallego.chpbusca", "ChpBusca"};
            case "GastosActivity": return new String[]{"com.chepegallego.chppagos", "ChpPagos"};
            case "RecordatoriosActivity": case "AlarmasActivity": return new String[]{Puerta.CHPRECORD, "ChpRecordatorios"};
            case "InicioActivity": case "AppsActivity": return new String[]{Puerta.CHPINICIO, "ChpInicio"};
            default: return null;
        }
    }

    /** Devuelve el intent que sí se puede abrir, o null (y avisa) si esa app no está instalada. */
    static Intent resolver(Context c, Intent i) {
        if (i == null) return null;
        ComponentName cn = i.getComponent();
        if (cn == null || !c.getPackageName().equals(cn.getPackageName())) return i;
        try { c.getPackageManager().getActivityInfo(cn, 0); return i; } catch (Exception ignored) {}
        Intent g = Grupos.desviar(c, i);
        if (g != null) return g;
        String clase = cn.getClassName();
        Grupos.Grupo gr = Grupos.deClase(clase);
        String nombre;
        if (gr != null) nombre = gr.nombre;
        else {
            String[] ex = externa(clase);
            if (ex != null) {
                Intent l = c.getPackageManager().getLaunchIntentForPackage(ex[0]);
                if (l != null) return l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                nombre = ex[1];
            } else nombre = null;
        }
        Toast.makeText(c, nombre != null ? "Eso está en la app " + nombre + ". Instálela con Chepe Instalador."
                : "Esa herramienta no está en esta app", Toast.LENGTH_LONG).show();
        return null;
    }
}
