package co.jose.chpcormus;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** La fila de canciones que Alex va a escuchar (por ejemplo de noche, cargando). */
public final class Fila {
    private Fila() { }
    public static synchronized List<String> lista(Context c) {
        ArrayList<String> r = new ArrayList<>();
        try { JSONArray a = new JSONArray(c.getSharedPreferences("chp", 0).getString("fila", "[]")); for (int i = 0; i < a.length(); i++) r.add(a.getString(i)); } catch (Exception ignored) { }
        return r;
    }
    static synchronized void guardar(Context c, List<String> l) {
        JSONArray a = new JSONArray(); for (String s : l) a.put(s);
        c.getSharedPreferences("chp", 0).edit().putString("fila", a.toString()).apply();
    }
    public static synchronized void agregar(Context c, String ruta) { List<String> l = lista(c); if (!l.contains(ruta)) { l.add(ruta); guardar(c, l); } }
    public static synchronized void quitar(Context c, String ruta) { List<String> l = lista(c); l.remove(ruta); guardar(c, l); }
    public static synchronized String primera(Context c) { List<String> l = lista(c); return l.isEmpty() ? null : l.get(0); }
    /** v2.0: ¿esta canción se pidió solo con voz y música (el cerebro de antes)? */
    public static boolean modoVoz(Context c, String ruta) { return c.getSharedPreferences("chp", 0).getBoolean("voz_" + ruta.hashCode(), false); }
    public static void modoVoz(Context c, String ruta, boolean v) { android.content.SharedPreferences.Editor e = c.getSharedPreferences("chp", 0).edit(); if (v) e.putBoolean("voz_" + ruta.hashCode(), true); else e.remove("voz_" + ruta.hashCode()); e.commit(); }
    public static boolean soloCargando(Context c) { return c.getSharedPreferences("chp", 0).getBoolean("soloCargando", false); }
    public static void soloCargando(Context c, boolean v) { c.getSharedPreferences("chp", 0).edit().putBoolean("soloCargando", v).apply(); }
}
