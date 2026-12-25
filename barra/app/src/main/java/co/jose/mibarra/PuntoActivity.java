package co.jose.mibarra;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Address;
import android.location.Geocoder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versión 66: un solo ícono «ChpBar» en «Abrir con». Toca la ubicación en WhatsApp, escoge ChpBar
 * y el punto queda guardado ahí mismo en ⭐ Mis lugares, con la foto de calles y barrio.
 * Solo se le pone el nombre. Para mandárselo a Claude: Mis lugares → 📋 Claude (copia coordenadas).
 */
public class PuntoActivity extends Base {

    private final Handler h = new Handler(Looper.getMainLooper());
    private double lat = Double.NaN, lon = Double.NaN;
    private String dir = "", lugar = "", nombreGuardado = null;
    private long cuando = 0;
    private boolean terminado = false;
    private EditText eNombre;
    private ImageView foto;
    private TextView tDir;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("📍 Punto GPS · ChpGPS v" + Util.version(this) + "");

        LinearLayout l = vertical();
        l.setPadding(dp(12), dp(8), dp(12), dp(12));
        l.setBackgroundColor(Color.WHITE);

        foto = new ImageView(this);
        foto.setAdjustViewBounds(true);
        foto.setBackgroundColor(0xFFDCEBD5);
        foto.setMinimumHeight(dp(220));
        l.addView(foto, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tDir = new TextView(this);
        tDir.setText("Buscando calles y barrio…");
        tDir.setTextSize(17);
        tDir.setTextColor(Color.BLACK);
        tDir.setPadding(0, dp(8), 0, dp(6));
        l.addView(tDir);

        TextView et = new TextView(this);
        et.setText("Nombre");
        et.setTextSize(16);
        et.setTextColor(Color.BLACK);
        et.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(et);
        eNombre = new EditText(this);
        eNombre.setHint("Ej. Casa Morichal – Fernanda Herrera");
        eNombre.setTextSize(19);
        eNombre.setTextColor(Color.BLACK);
        eNombre.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        l.addView(eNombre, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button listo = boton("✔  Listo", 0xFF2E7D32);
        listo.setTextSize(20);
        listo.setOnClickListener(v -> { cerrarGuardando(); finish(); });
        l.addView(listo, ancho(60));

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);

        Intent i = getIntent();
        Uri u = i == null ? null : i.getData();
        String txt = u != null ? u.toString() : (i != null ? i.getStringExtra(Intent.EXTRA_TEXT) : null);
        if (txt == null) { aviso("No llegó ningún punto"); finish(); return; }
        String etiqueta = etiqueta(txt);
        if (!etiqueta.isEmpty()) eNombre.setText(etiqueta);

        final String llega = txt;
        new Thread(() -> {
            double[] ll = ParadasActivity.coordenadas(decodificar(llega));
            if (ll == null && llega.startsWith("http")) ll = ParadasActivity.coordenadas(decodificar(seguir(llega)));
            if (ll == null) { h.post(() -> { aviso("Ese enlace no trae el punto GPS"); finish(); }); return; }
            lat = ll[0];
            lon = ll[1];
            buscarDireccion();
            h.post(() -> {
                tDir.setText((dir.isEmpty() ? "" : "🏠 " + dir + "\n") + (lugar.isEmpty() ? "" : lugar + "\n")
                        + String.format(Locale.US, "%.6f, %.6f", lat, lon));
                if (eNombre.getText().toString().trim().isEmpty() && !dir.isEmpty()) eNombre.setHint(dir);
                guardarYa();   // queda guardado de una vez, aunque no toque Listo
            });
            try {
                Bitmap bm = MapaFoto.crear(lat, lon, "📍 " + nombreActual(), lugar);
                if (bm != null) h.post(() -> foto.setImageBitmap(bm));
            } catch (Exception ignored) {}
        }, "punto").start();
    }

    private void buscarDireccion() {
        try {
            List<Address> r = new Geocoder(this, new Locale("es", "CO")).getFromLocation(lat, lon, 3);
            if (r == null || r.isEmpty()) return;
            Address a = r.get(0);
            String calle = a.getThoroughfare(), num = a.getSubThoroughfare(), barrio = null, ciudad = null;
            for (Address x : r) {
                if (barrio == null) barrio = x.getSubLocality();
                if (ciudad == null) ciudad = x.getLocality() != null ? x.getLocality() : x.getSubAdminArea();
            }
            if (calle != null) dir = calle + (num != null ? Lugar.numero(num) : "");
            StringBuilder s = new StringBuilder();
            if (barrio != null) s.append("Barrio ").append(barrio);
            if (ciudad != null) s.append(s.length() > 0 ? " · " : "").append(ciudad);
            lugar = s.toString();
        } catch (Exception ignored) {}
    }

    private String nombreActual() {
        String n = eNombre.getText().toString().trim();
        if (!n.isEmpty()) return n;
        if (!dir.isEmpty()) return dir;
        return "Punto de WhatsApp";
    }

    private void guardarYa() {
        if (Double.isNaN(lat)) return;
        String n = nombreActual();
        cuando = MisLugares.agregar(this, n, dir, lugar, "", lat, lon);
        nombreGuardado = n;
    }

    /** Si le cambió el nombre, se guarda con el nombre nuevo; y la foto del mapa va a Descargas/MiBarra/GPS/Fotos. */
    private void cerrarGuardando() {
        if (terminado || Double.isNaN(lat)) return;
        terminado = true;
        final String n = nombreActual();
        if (nombreGuardado == null) guardarYa();
        else if (!n.equals(nombreGuardado)) {
            MisLugares.borrar(this, cuando);
            guardarYa();
        }
        final android.content.Context c = getApplicationContext();
        final double la = lat, lo = lon;
        final String lg = lugar;
        new Thread(() -> {
            try {
                String calles = Lugar.describir(c, la, lo).split("\\n")[0].trim();
                if (!calles.isEmpty()) MisLugares.ponerCalles(c, la, lo, n, calles);
            } catch (Exception ignored) {}
            try {
                Bitmap bm = MapaFoto.crear(la, lo, "📍 " + n, lg);
                if (bm == null) return;
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                bm.compress(Bitmap.CompressFormat.JPEG, 85, o);   // liviano y nítido
                String limpio = n.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
                if (limpio.isEmpty()) limpio = "Lugar";
                Direcciones.escribirEnDescargas(c, "GPS/Fotos", limpio + ".jpg", "image/jpeg", o.toByteArray());
            } catch (Exception ignored) {}
        }, "puntofoto").start();
        aviso("💾 Guardado en Mis lugares: " + n);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isFinishing()) cerrarGuardando();   // con la ✕ o con atrás también queda guardado
    }

    /** WhatsApp manda geo:lat,lon?q=lat,lon(Nombre): el nombre entre paréntesis se pone de una vez. */
    static String etiqueta(String s) {
        Matcher m = Pattern.compile("\\(([^)]+)\\)").matcher(decodificar(s));
        return m.find() ? m.group(1).trim() : "";
    }

    static String decodificar(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    /** Los enlaces cortos de Maps (maps.app.goo.gl) se siguen hasta encontrar el punto. */
    static String seguir(String url) {
        String actual = url;
        try {
            for (int k = 0; k < 6; k++) {
                HttpURLConnection c = (HttpURLConnection) new URL(actual).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                String sig = c.getHeaderField("Location");
                c.disconnect();
                if (sig == null) break;
                actual = sig;
                if (ParadasActivity.coordenadas(decodificar(actual)) != null) break;
            }
        } catch (Exception ignored) {}
        return actual;
    }
}
