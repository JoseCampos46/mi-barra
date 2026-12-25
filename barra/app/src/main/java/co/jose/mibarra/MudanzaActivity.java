package co.jose.mibarra;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Versión 67: ChpBar ya se repartió en apps sueltas. Esta es la única pantalla que le queda:
 * muestra qué apps ya están instaladas, guarda los datos para que cada una se los lleve,
 * y al final trae el botón para desinstalar ChpBar.
 */
public class MudanzaActivity extends VentanaActivity {

    private static final String[][] APPS = {
            {"co.jose.chpboton", "🟠 ChpBotón", "botón flotante, pantallazo, grabar pantalla, ✨ Organizar"},
            {"co.jose.chpteclado", "⌨ ChpTeclado", "el teclado"},
            {"co.jose.chpgps", "🧭 ChpGPS", "GPS, rutas, recorridos, Mis lugares, puntos de WhatsApp"},
            {"co.jose.chpnotas", "📝 ChpNotas", "cuaderno, lista de compras, escribir bien"},
            {"co.jose.chpcobro", "🧾 ChpCobro", "cuenta de cobro, recibos, proveedores, abonos"},
            {"co.jose.chpradio", "📻 ChpRadio", "radio, radio reloj, reloj de cocina, TV gratis"},
            {"co.jose.chpred", "🛜 ChpRed", "Wi‑Fi, señal, Bluetooth"},
            {"co.jose.chptelefono", "📞 ChpTeléfono", "teléfono y bloqueos"},
            {"co.jose.chpcalcu", "🧮 ChpCalcu", "calculadora de obra"},
            {"co.jose.chpnivel", "📐 ChpNivel", "nivel"},
            {"co.jose.chpgrabar", "🎙 ChpGrabar", "grabadora"},
            {"co.jose.chpescan", "📄 ChpScanPaper", "escáner"},
            {"co.jose.chpcamara", "📷 ChpCámara", "cámara y ojo de puerta"},
            {"co.jose.chpcorreo", "📧 ChpCorreo", "correos"},
            {"co.jose.chpenciclo", "📚 ChpEnciclo", "enciclopedia"},
            {"co.jose.chpmedir", "📏 ChpMedir", "tomar medidas"},
    };

    private LinearLayout lista;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("ChpBar v" + Util.version(this) + " · Mudanza");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(Color.WHITE);
        l.setPadding(Util.dp(this, 14), Util.dp(this, 10), Util.dp(this, 14), Util.dp(this, 16));
        l.addView(texto("📦 ChpBar ya se repartió en apps sueltas", 21, true));
        l.addView(texto("1. Instale con Chepe Instalador las que salen en rojo.\n"
                + "2. Abra cada una una vez: ella sola se trae sus datos de aquí.\n"
                + "3. Active «ChpBotón» en Accesibilidad y «ChpTeclado» en Teclados.\n"
                + "4. Cuando todas estén en verde, toque «Desinstalar ChpBar».", 16, false));
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        l.addView(lista);
        Button quitar = new Button(this);
        quitar.setText("🗑  Desinstalar ChpBar");
        quitar.setTextSize(18);
        quitar.setTextColor(Color.WHITE);
        quitar.setBackgroundColor(0xFFC62828);
        quitar.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { android.widget.Toast.makeText(this, "Desinstálela desde Ajustes → Aplicaciones", android.widget.Toast.LENGTH_LONG).show(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Util.dp(this, 58));
        lp.topMargin = Util.dp(this, 14);
        l.addView(quitar, lp);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        lista.removeAllViews();
        for (String[] a : APPS) {
            boolean ok = Grupos.instalada(this, a[0]);
            TextView t = texto((ok ? "✔ " : "✖ ") + a[1] + "\n     " + a[2], 16, true);
            t.setTextColor(ok ? 0xFF1B5E20 : 0xFFC62828);
            t.setPadding(0, Util.dp(this, 6), 0, Util.dp(this, 6));
            lista.addView(t);
        }
    }

    private TextView texto(String s, float tam, boolean negrita) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tam);
        t.setTextColor(Color.BLACK);
        t.setGravity(Gravity.START);
        t.setPadding(0, Util.dp(this, 6), 0, Util.dp(this, 6));
        if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
}
