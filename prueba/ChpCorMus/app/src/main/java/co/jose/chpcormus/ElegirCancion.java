package co.jose.chpcormus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Buscar una canción guardada en el celular (MP3, M4A…): Descargas, Música, WhatsApp, grabaciones. */
public class ElegirCancion {
    public interface Listo { void cancion(String ruta); }
    public static final int PEDIDO = 4711;
    static final String[] EXT = {".mp3", ".m4a", ".aac", ".wav", ".ogg", ".opus", ".flac", ".amr", ".3gp"};
    static ArrayList<File> cache;

    public static void mostrar(Activity a, Listo l) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(20, 10, 20, 0);
        EditText buscar = new EditText(a); buscar.setHint("🔍 Escriba parte del nombre"); buscar.setSingleLine(true);
        c.addView(buscar);
        TextView estado = new TextView(a); estado.setText("Buscando canciones en el celular…"); estado.setPadding(4, 6, 4, 6);
        c.addView(estado);
        ListView lv = new ListView(a);
        c.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (a.getResources().getDisplayMetrics().heightPixels * 0.45f)));
        Button otra = new Button(a); otra.setAllCaps(false); otra.setText("📂 Buscar en otra parte del celular");
        c.addView(otra);
        AlertDialog dlg = new AlertDialog.Builder(a).setTitle("💿 Escoja la canción").setView(c).setNegativeButton("Cancelar", null).create();
        final ArrayList<File> vistos = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(ad);
        Runnable filtrar = () -> {
            String q = quitarTildes(buscar.getText().toString().toLowerCase(Locale.ROOT).trim());
            ad.clear(); vistos.clear();
            if (cache == null) return;
            for (File f : cache) {
                String n = f.getName();
                if (!q.isEmpty() && !quitarTildes(n.toLowerCase(Locale.ROOT)).contains(q)) continue;
                vistos.add(f);
                String carpeta = f.getParentFile() == null ? "" : f.getParentFile().getName();
                ad.add("🎵 " + n + "\n      📁 " + carpeta);
                if (vistos.size() >= 400) break;
            }
            ad.notifyDataSetChanged();
            estado.setText(cache.isEmpty() ? "No encontré canciones. Toque «Buscar en otra parte»." : vistos.size() + " canciones · toque una");
        };
        buscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int co, int af) { }
            public void onTextChanged(CharSequence s, int st, int be, int co) { }
            public void afterTextChanged(Editable e) { filtrar.run(); }
        });
        lv.setOnItemClickListener((p, v, pos, id) -> { if (pos < vistos.size()) { dlg.dismiss(); l.cancion(vistos.get(pos).getAbsolutePath()); } });
        otra.setOnClickListener(v -> {
            dlg.dismiss();
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("audio/*");
            try { a.startActivityForResult(i, PEDIDO); } catch (Exception e) { Toast.makeText(a, "No se pudo abrir el buscador", Toast.LENGTH_SHORT).show(); }
        });
        dlg.show();
        if (cache != null) filtrar.run();
        new Thread(() -> {
            ArrayList<File> l2 = buscarTodas();
            a.runOnUiThread(() -> { cache = l2; filtrar.run(); });
        }).start();
    }

    /** Lo que llega de "Buscar en otra parte": se copia a Descargas/MiBarra/Canciones (así todas las apps de música la encuentran). */
    public static void recibir(Activity a, Intent data, Listo l) {
        if (data == null || data.getData() == null) return;
        Uri u = data.getData();
        new Thread(() -> {
            try {
                String nombre = "Cancion_" + System.currentTimeMillis() + ".mp3";
                try (android.database.Cursor cu = a.getContentResolver().query(u, null, null, null, null)) {
                    if (cu != null && cu.moveToFirst()) {
                        int i = cu.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (i >= 0 && cu.getString(i) != null) nombre = cu.getString(i);
                    }
                }
                File dest = new File(carpetaCanciones(), nombre.replaceAll("[/\\\\:*?\"<>|]", "_"));
                InputStream in = a.getContentResolver().openInputStream(u);
                FileOutputStream out = new FileOutputStream(dest);
                byte[] buf = new byte[65536]; int k;
                while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                in.close(); out.close();
                cache = null;
                a.runOnUiThread(() -> l.cancion(dest.getAbsolutePath()));
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, "No se pudo traer la canción: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    public static File carpetaCanciones() {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MiBarra/Canciones");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static ArrayList<File> buscarTodas() {
        ArrayList<File> out = new ArrayList<>();
        File raiz = Environment.getExternalStorageDirectory();
        String[] sitios = {"Download", "Music", "Documents", "Recordings", "Audiobooks", "Podcasts", "Ringtones", "Notifications", "Bluetooth",
                "WhatsApp/Media/WhatsApp Audio", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio",
                "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents", "Telegram/Telegram Audio", "Suno", "MIUI/sound_recorder", "Sounds"};
        for (String s : sitios) recorrer(new File(raiz, s), out, 0);
        java.util.LinkedHashMap<String, File> unico = new java.util.LinkedHashMap<>();
        for (File f : out) unico.put(f.getAbsolutePath(), f);
        out.clear(); out.addAll(unico.values());
        Collections.sort(out, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        return out;
    }

    static void recorrer(File d, ArrayList<File> out, int prof) {
        if (prof > 5 || out.size() > 3000) return;
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) { if (!f.getName().startsWith(".") && !f.getName().equals("ChpCorMus")) recorrer(f, out, prof + 1); continue; }
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.length() < 30000) continue; // notas de voz cortitas y tonos no
            for (String e : EXT) if (n.endsWith(e)) { out.add(f); break; }
        }
    }

    public static String quitarTildes(String s) {
        return s.replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o').replace('ú', 'u').replace('ü', 'u').replace('ñ', 'n');
    }
}
