package co.jose.chpcormus;

import android.app.Activity;
import android.app.Dialog;
import android.database.Cursor;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Buscar canciones como en el gestor de archivos: por carpetas, con accesos rápidos,
 *  la ruta de dónde está parado y una lupa que busca dentro de esa carpeta. */
public final class Explorador {
    public interface Escogio { void ruta(String r); }
    static final String[] EXT = {".mp3", ".m4a", ".aac", ".wav", ".ogg", ".opus", ".flac", ".amr", ".wma"};
    static File ultima;

    public static void mostrar(Activity a, Escogio e) { new Explorador(a, e).abrir(); }
    /** 🔍 Buscar: pantalla completa, lista de una con las más recientes y el teclado listo. */
    public static void buscar(Activity a, Escogio e) { Explorador x = new Explorador(a, e); x.modoBuscar = true; x.abrir(); }
    boolean modoBuscar;

    final Activity a; final Escogio e; Dialog d; LinearLayout lista; TextView ruta; EditText lupa; File actual; boolean recientes;
    final HashMap<String, Long> duraciones = new HashMap<>();
    volatile int busqueda = 0;

    Explorador(Activity a, Escogio e) { this.a = a; this.e = e; }

    static File raiz() { return Environment.getExternalStorageDirectory(); }

    void abrir() {
        d = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(Ui.FONDO);
        int p = Ui.dp(a, 8); col.setPadding(p, p, p, p);
        LinearLayout barra = new LinearLayout(a); barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.addView(Ui.texto(a, modoBuscar ? "🔍 Buscar música" : "📂 Escoger canción", 19, Ui.TEXTO, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button x = Ui.boton(a, "✕", "Cerrar", Ui.ROJO); x.setOnClickListener(v -> d.dismiss()); barra.addView(x);
        col.addView(barra);
        // accesos rápidos
        HorizontalScrollView hs = new HorizontalScrollView(a); LinearLayout ch = new LinearLayout(a);
        Object[][] ac = {{"📱", "Raíz", raiz()}, {"⬇", "Descargas", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)},
                {"🎵", "Música", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)}, {"💬", "WhatsApp", whatsapp()},
                {"⭐", "Recientes", null}, {"💾", "Guardados", Exportar.carpeta()}};
        for (Object[] o : ac) {
            Button b = Ui.boton(a, (String) o[0], (String) o[1], Ui.PANEL2);
            File f = (File) o[2];
            b.setOnClickListener(v -> { if (f == null) verRecientes(); else ir(f); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.setMargins(2, p / 2, 2, p / 2); ch.addView(b, l);
        }
        hs.addView(ch); col.addView(hs);
        lupa = new EditText(a); lupa.setHint("🔍 Buscar música en todo el celular…"); lupa.setTextColor(Ui.TEXTO); lupa.setHintTextColor(Ui.GRIS); lupa.setSingleLine(true);
        lupa.setBackground(Ui.fondo(Ui.PANEL, 10, a)); lupa.setPadding(p, p, p, p); lupa.setTextSize(15 * Ui.escala);
        lupa.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int c, int af) { }
            public void onTextChanged(CharSequence s, int i, int b, int c) { }
            public void afterTextChanged(Editable s) { buscar(s.toString().trim()); }
        });
        col.addView(lupa);
        ruta = Ui.texto(a, "", 14, 0xFFFFC46B, true); ruta.setPadding(0, p / 2, 0, p / 2); col.addView(ruta);
        ScrollView sv = new ScrollView(a); lista = new LinearLayout(a); lista.setOrientation(LinearLayout.VERTICAL); sv.addView(lista);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(col);
        d.show();
        new Thread(this::leerDuraciones).start();
        if (modoBuscar) {
            verRecientes();
            lupa.requestFocus();
            d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        } else ir(ultima != null && ultima.exists() ? ultima : Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
    }

    static File whatsapp() {
        File[] c = {new File(raiz(), "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio"), new File(raiz(), "WhatsApp/Media/WhatsApp Audio"), new File(raiz(), "Android/media/com.whatsapp/WhatsApp/Media")};
        for (File f : c) if (f.exists()) return f;
        return c[0];
    }

    void leerDuraciones() {
        try (Cursor cu = a.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[]{MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION}, null, null, null)) {
            if (cu != null) while (cu.moveToNext()) { String r = cu.getString(0); if (r != null) duraciones.put(r, cu.getLong(1)); }
        } catch (Exception ignored) { }
        a.runOnUiThread(() -> { if (!recientes && actual != null && lupa.getText().length() == 0) pintar(); });
    }

    static boolean esSonido(File f) { String n = f.getName().toLowerCase(Locale.US); for (String x : EXT) if (n.endsWith(x)) return true; return false; }

    void ir(File f) {
        if (f == null) return;
        if (!f.exists()) f.mkdirs();
        actual = f; ultima = f; recientes = false; busqueda++;
        if (lupa.getText().length() > 0) { lupa.setText(""); return; }
        pintar();
    }

    String rutaBonita(File f) {
        String r = f.getAbsolutePath(), base = raiz().getAbsolutePath();
        if (r.startsWith(base)) r = "📱 Raíz" + r.substring(base.length()).replace("/", " › ");
        return r;
    }

    void pintar() {
        lista.removeAllViews();
        if (recientes) return;
        ruta.setText(rutaBonita(actual));
        File padre = actual.getParentFile();
        if (padre != null && actual.getAbsolutePath().length() > raiz().getAbsolutePath().length())
            fila("⬆", "Subir una carpeta", "", () -> ir(padre));
        File[] fs = actual.listFiles();
        if (fs == null) { lista.addView(Ui.texto(a, "No se puede abrir esta carpeta (falta el permiso de archivos).", 15, Ui.GRIS, false)); return; }
        Arrays.sort(fs, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
        int sonidos = 0;
        for (File f : fs) if (f.isDirectory() && !f.getName().startsWith(".")) {
            int c = contar(f);
            fila("📁", f.getName(), c > 0 ? "· " + c : "", () -> ir(f));
        }
        for (File f : fs) if (f.isFile() && esSonido(f)) { cancion(f); sonidos++; }
        if (sonidos == 0 && lista.getChildCount() <= 1) lista.addView(Ui.texto(a, "Esta carpeta no tiene canciones.", 15, Ui.GRIS, false));
    }

    static int contar(File d) { String[] n = d.list(); if (n == null) return 0; int c = 0; for (String s : n) { String l = s.toLowerCase(Locale.US); for (String x : EXT) if (l.endsWith(x)) { c++; break; } } return c; }

    void cancion(File f) {
        Long ms = duraciones.get(f.getAbsolutePath());
        String extra = (ms != null && ms > 0 ? Ui.tiempo(ms / 1000.0) + "  " : "") + String.format(Locale.US, "%.1f MB", f.length() / 1048576.0) + (Biblioteca.lista(f.getAbsolutePath()) ? "  ❤" : "");
        fila("🎵", f.getName(), extra, () -> { d.dismiss(); e.ruta(f.getAbsolutePath()); });
    }

    /** En la búsqueda: debajo del nombre, la carpeta donde está. */
    void cancionCon(File f) {
        String carpeta = rutaBonita(f.getParentFile());
        String extra = String.format(Locale.US, "%.1f MB", f.length() / 1048576.0) + (Biblioteca.lista(f.getAbsolutePath()) ? "  ❤" : "");
        fila("🎵", f.getName() + "\n" + carpeta, extra, () -> { d.dismiss(); e.ruta(f.getAbsolutePath()); });
    }

    void fila(String ic, String nom, String extra, Runnable r) {
        LinearLayout f = new LinearLayout(a); f.setGravity(Gravity.CENTER_VERTICAL); f.setBackground(Ui.fondo(Ui.PANEL, 8, a));
        int p = Ui.dp(a, 10); f.setPadding(p, p, p, p);
        TextView t = Ui.texto(a, ic + "  " + nom, 16, Ui.TEXTO, false); f.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (!extra.isEmpty()) f.addView(Ui.texto(a, extra, 13, Ui.GRIS, false));
        f.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = 3; lista.addView(f, l);
    }

    void verRecientes() {
        recientes = true; busqueda++; lista.removeAllViews(); ruta.setText("⭐ Las canciones más recientes del celular");
        List<File> r = new ArrayList<>();
        try (Cursor cu = a.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[]{MediaStore.Audio.Media.DATA}, null, null, MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            if (cu != null) while (cu.moveToNext() && r.size() < 80) { String s = cu.getString(0); if (s != null) { File f = new File(s); if (f.exists()) r.add(f); } }
        } catch (Exception ignored) { }
        if (r.isEmpty()) lista.addView(Ui.texto(a, "No encontré canciones recientes.", 15, Ui.GRIS, false));
        for (File f : r) cancion(f);
    }

    /** Busca dentro de la carpeta donde está parado (y sus subcarpetas). */
    void buscar(String q) {
        final int id = ++busqueda;
        if (q.isEmpty()) { if (recientes) verRecientes(); else pintar(); return; }
        lista.removeAllViews(); ruta.setText("🔍 Buscando «" + q + "» en todo el celular…");
        String ql = q.toLowerCase(Locale.US);
        new Thread(() -> {
            List<File> r = new ArrayList<>(); recorrer(raiz(), ql, r, 0, id);
            a.runOnUiThread(() -> {
                if (id != busqueda) return;
                lista.removeAllViews();
                ruta.setText("🔍 «" + q + "»: " + r.size() + (r.size() == 1 ? " canción" : " canciones") + " en todo el celular");
                if (r.isEmpty()) lista.addView(Ui.texto(a, "No encontré canciones con «" + q + "» en el celular.", 15, Ui.GRIS, false));
                for (File f : r) cancionCon(f);
            });
        }).start();
    }
    void recorrer(File d, String q, List<File> r, int prof, int id) {
        if (prof > 8 || r.size() >= 300 || id != busqueda) return;
        File[] fs = d.listFiles(); if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (prof == 1 && d.getName().equals("Android") && !f.getName().equals("media")) continue;   // de Android solo «media» (ahí están los audios de WhatsApp)
            if (f.isDirectory()) recorrer(f, q, r, prof + 1, id);
            else if (esSonido(f) && f.getName().toLowerCase(Locale.US).contains(q)) r.add(f);
        }
    }
}
