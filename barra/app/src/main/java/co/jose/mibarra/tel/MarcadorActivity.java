package co.jose.mibarra.tel;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import co.jose.mibarra.Util;

/**
 * Versión 59: ChpTeléfono, lo más parecido al iPhone.
 * Abajo: Favoritos, Recientes, Contactos, Teclado y Grabadas (cada uno con su dibujo y el nombre debajo).
 * Arriba: ☰ (Ajustes, Escáner, Claude, Ayuda), el nombre con la versión y la ✕.
 * Botones rápidos: 🔔 Sonido / 🔕 Silencio, 🤝 Modo reunión y 🏍 Modo calle.
 * Los mensajes de voz los recibe el buzón de Móvil Éxito (ya no hay contestador propio).
 */
public class MarcadorActivity extends TelBase {

    static final int FAV = 0, REC = 1, CON = 2, TEC = 3, GRAB = 4, AJU = 5;
    private static final String[] DIBUJOS = {"⭐", "🕘", "👤", "⌨", "🎙"};
    private static final String[] NOMBRES = {"Favoritos", "Recientes", "Contactos", "Teclado", "Grabadas"};

    private int pestana = -1;
    private LinearLayout raiz, contenido;
    private EditText numero;
    private LinearLayout sugerencias;
    private EditText buscar;
    private LinearLayout listaContactos;
    private final List<String[]> contactos = new ArrayList<>();
    private boolean soloPerdidas = false;
    private final Runnable miCambio = this::pintar;
    private MediaPlayer reproductor;
    private String sonando = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(FONDO);
        getWindow().setNavigationBarColor(FONDO);
        raiz = vertical();
        raiz.setBackgroundColor(FONDO);
        setContentView(raiz);

        numero = new EditText(this);
        numero.setShowSoftInputOnFocus(false);
        numero.setTextColor(BLANCO);
        numero.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        numero.setGravity(Gravity.CENTER);
        numero.setSingleLine(true);
        numero.setBackground(null);
        numero.setHint("Escriba el número");
        numero.setHintTextColor(0xFF888780);
        numero.setTextSize(34);
        numero.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { llenarSugerencias(); }
        });
        sugerencias = vertical();

        pestana = Reglas.p(this).getInt("ultimaPestana", TEC);
        leerIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        leerIntent(i);
        pintar();
    }

    /** Pestañas viejas (v37–v58): 0 Marcar, 1 Recientes, 2 Contactos, 3 Grabadas, 4 Ajustes. */
    private void leerIntent(Intent i) {
        if (i == null) return;
        if (i.hasExtra("pestanaNueva")) pestana = i.getIntExtra("pestanaNueva", TEC);
        else if (i.hasExtra("pestana")) {
            int[] vieja = {TEC, REC, CON, GRAB, AJU};
            int v = i.getIntExtra("pestana", 0);
            pestana = v >= 0 && v < vieja.length ? vieja[v] : TEC;
        }
        if (i.getData() != null && "tel".equals(i.getData().getScheme())) {
            numero.setText(i.getData().getSchemeSpecificPart());
            numero.setSelection(numero.getText().length());
            pestana = TEC;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        LlamadaService.alCambiar = miCambio;
        pintar();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (LlamadaService.alCambiar == miCambio) LlamadaService.alCambiar = null;
        pararAudio();
        Timbre.pararPrueba(this);
    }

    // ================= Armado general =================

    private void irA(int p) {
        pestana = p;
        if (p != AJU) Reglas.p(this).edit().putInt("ultimaPestana", p).apply();
        pintar();
    }

    private void pintar() {
        raiz.removeAllViews();

        LinearLayout cabeza = horizontal();
        cabeza.setGravity(Gravity.CENTER_VERTICAL);
        cabeza.setPadding(dp(4), dp(6), dp(6), dp(2));
        if (pestana == AJU) {
            Button volver = boton("‹ Volver", TARJETA, BLANCO, 16);
            volver.setOnClickListener(v -> irA(Reglas.p(this).getInt("ultimaPestana", TEC)));
            cabeza.addView(volver, new LinearLayout.LayoutParams(dp(96), dp(46)));
        } else {
            TextView menu = texto("☰", 28, true, BLANCO);
            menu.setGravity(Gravity.CENTER);
            menu.setOnClickListener(v -> menu());
            cabeza.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(46)));
        }
        TextView tit = texto((pestana == AJU ? "⚙ Ajustes" : "📞 ChpTeléfono") + "  v" + Util.version(this), 20, true, BLANCO);
        tit.setPadding(dp(6), 0, 0, 0);
        cabeza.addView(tit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button cerrar = boton("✕", ROJO, BLANCO, 20);
        cerrar.setOnClickListener(v -> finishAndRemoveTask());
        cabeza.addView(cerrar, new LinearLayout.LayoutParams(dp(52), dp(46)));
        raiz.addView(cabeza, ancho());

        if (!esTelefonoPrincipal() || !permisosOk()) {
            TextView t = texto("⚠ Falta activar ChpTeléfono. Toque aquí.", 17, true, BLANCO);
            t.setBackground(fondo(ROJO, dp(10)));
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> irA(AJU));
            raiz.addView(t, ancho());
        }

        if (pestana != AJU) raiz.addView(rapidos(), alto(66));

        contenido = vertical();
        raiz.addView(contenido, relleno());
        switch (pestana) {
            case FAV: pintarFavoritos(); break;
            case REC: pintarRecientes(); break;
            case CON: pintarContactos(); break;
            case GRAB: pintarGrabadas(); break;
            case AJU: pintarAjustes(); break;
            default: pintarTeclado();
        }

        if (pestana != AJU) {
            LinearLayout tabs = horizontal();
            tabs.setPadding(dp(2), dp(2), dp(2), dp(2));
            tabs.setBackgroundColor(0xFF0B111D);
            for (int i = 0; i < NOMBRES.length; i++) {
                final int n = i;
                boolean sel = i == pestana;
                LinearLayout t = vertical();
                t.setGravity(Gravity.CENTER);
                t.addView(centrado(texto(DIBUJOS[i], 22, false, BLANCO)));
                t.addView(centrado(texto(NOMBRES[i], 12, true, sel ? AZUL_VIVO : GRIS)));
                if (sel) t.setBackground(fondo(0xFF1C2A44, dp(10)));
                t.setOnClickListener(v -> irA(n));
                tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
            raiz.addView(tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));
        }
    }

    private TextView centrado(TextView t) {
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private static void soltar(View v) {
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }

    // ================= Botones rápidos: sonido, reunión y calle =================

    private boolean enSilencio() {
        try {
            return getSystemService(AudioManager.class).getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
        } catch (Exception e) {
            return false;
        }
    }

    private View rapidos() {
        SharedPreferences sp = Reglas.p(this);
        boolean silencio = enSilencio();
        boolean reunion = sp.getBoolean("modoReunion", false);
        boolean calle = sp.getBoolean("modoCalle", false);
        LinearLayout f = horizontal();
        f.addView(chip(silencio ? "🔕" : "🔔", silencio ? "Silencio" : "Sonido", silencio, MORADO, this::campanita), peso(1));
        f.addView(chip("🤝", "Reunión", reunion, AZUL, this::cambiarReunion), peso(1));
        f.addView(chip("🏍", "Calle", calle, NARANJA, this::cambiarCalle), peso(1));
        return f;
    }

    private View chip(String dibujo, String nombre, boolean activo, int color, Runnable alTocar) {
        LinearLayout c = vertical();
        c.setGravity(Gravity.CENTER);
        c.setBackground(fondo(activo ? color : TARJETA, dp(14)));
        c.addView(centrado(texto(dibujo, 20, false, BLANCO)));
        c.addView(centrado(texto(nombre + (activo && !"Sonido".equals(nombre) && !"Silencio".equals(nombre) ? ": SÍ" : ""), 13, true, BLANCO)));
        c.setOnClickListener(v -> alTocar.run());
        return c;
    }

    /** La campanita: quita o pone el sonido del teléfono (en silencio solo vibra, como el iPhone). */
    private void campanita() {
        AudioManager am = getSystemService(AudioManager.class);
        boolean silencio = enSilencio();
        try {
            am.setRingerMode(silencio ? AudioManager.RINGER_MODE_NORMAL : AudioManager.RINGER_MODE_VIBRATE);
            if (!silencio) {
                Reglas.p(this).edit().putBoolean("modoCalle", false).apply();
                aviso("🔕 Silencio: las llamadas y WhatsApp no suenan (solo vibran)");
            } else aviso("🔔 Con sonido");
        } catch (Exception e) {
            aviso("Permita a ChpTeléfono el acceso a «No molestar» y vuelva a tocar la campanita");
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); } catch (Exception ignored) {}
        }
        pintar();
    }

    private void cambiarReunion() {
        SharedPreferences sp = Reglas.p(this);
        boolean ya = sp.getBoolean("modoReunion", false);
        sp.edit().putBoolean("modoReunion", !ya).apply();
        if (!ya) {
            aviso("🤝 Modo reunión: las llamadas no suenan y se les manda su mensaje. Los favoritos ⭐ sí suenan.");
            if (!Reglas.puede(this, Manifest.permission.SEND_SMS)) {
                requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 16);
            }
        } else aviso("🤝 Modo reunión apagado");
        pintar();
    }

    private void cambiarCalle() {
        SharedPreferences sp = Reglas.p(this);
        boolean ya = sp.getBoolean("modoCalle", false);
        sp.edit().putBoolean("modoCalle", !ya).apply();
        if (!ya) {
            try { getSystemService(AudioManager.class).setRingerMode(AudioManager.RINGER_MODE_NORMAL); } catch (Exception ignored) {}
            aviso("🏍 Modo calle: vibración fuerte y timbre al máximo");
        } else aviso("🏍 Modo calle apagado");
        pintar();
    }

    // ================= Menú ☰ =================

    private void menu() {
        String[] op = {"⚙  Ajustes (timbres, vibración, modos)", "📄  Escáner", "✉  Escribirle a Claude", "❓  Ayuda"};
        new AlertDialog.Builder(this).setTitle("☰  ChpTeléfono v" + Util.version(this)).setItems(op, (d, w) -> {
            try {
                if (w == 0) irA(AJU);
                else if (w == 1) startActivity(new Intent().setClassName(this, "co.jose.mibarra.EscanerActivity"));
                else if (w == 2) startActivity(new Intent().setClassName(this, "co.jose.mibarra.ClaudeActivity"));
                else ayuda();
            } catch (Exception e) { aviso("No se pudo abrir"); }
        }).setNegativeButton("Cerrar", null).show();
    }

    private void ayuda() {
        new AlertDialog.Builder(this).setTitle("❓ Ayuda de ChpTeléfono")
                .setMessage("Abajo: ⭐ Favoritos, 🕘 Recientes, 👤 Contactos, ⌨ Teclado y 🎙 Grabadas.\n\n"
                        + "🔔 Sonido / 🔕 Silencio: quita o pone el sonido del teléfono (en silencio solo vibra).\n\n"
                        + "🤝 Reunión: las llamadas no suenan; se cuelgan solas y a la persona le llega su mensaje de texto. "
                        + "Los favoritos ⭐ sí suenan.\n\n"
                        + "🏍 Calle: vibración fuerte y timbre al máximo para el bolsillo. Al sacar el celular, el timbre baja.\n\n"
                        + "Timbres: ☰ → Ajustes. Cada contacto puede tener su propio timbre: tóquelo → 🔔 Timbre propio.\n\n"
                        + "Mensajes de voz: los recibe el buzón de Móvil Éxito (🎙 Grabadas → Escuchar buzón).\n\n"
                        + "Las llamadas grabadas quedan en Descargas/MiBarra/Llamadas.")
                .setPositiveButton("Entendido", null).show();
    }

    // ================= Favoritos =================

    private void pintarFavoritos() {
        ScrollView sc = new ScrollView(this);
        LinearLayout l = vertical();
        sc.addView(l);
        contenido.addView(sc, relleno());
        if (!Reglas.puede(this, Manifest.permission.READ_CONTACTS)) {
            l.addView(nota("Falta el permiso de contactos. Toque ☰ → Ajustes y active los permisos."));
            return;
        }
        List<String[]> fav = Reglas.favoritos(this);
        for (String[] k : fav) {
            String t = Timbre.propio(this, k[1]);
            String det = Reglas.formato(k[1]) + (t != null ? "  ·  🔔 " + Timbre.nombre(t) : "") + "  ·  toque para llamar";
            l.addView(fila("⭐", NARANJA, k[0], det, () -> llamarConSim(k[1]), () -> opciones(k[0], k[1])));
        }
        if (fav.isEmpty()) {
            l.addView(nota("Todavía no tiene favoritos.\n\nVaya a 👤 Contactos, toque una persona y escoja «⭐ Marcar como favorito».\n\n"
                    + "Los favoritos se llaman con un solo toque y suenan aunque esté en modo reunión."));
        } else {
            l.addView(nota("Toque para llamar. Deje el dedo para ver más opciones."));
        }
    }

    // ================= Teclado =================

    private void pintarTeclado() {
        soltar(numero);
        soltar(sugerencias);
        contenido.addView(numero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));
        contenido.addView(sugerencias, ancho());
        if (contactos.isEmpty() && Reglas.puede(this, Manifest.permission.READ_CONTACTS)) cargarContactos();
        llenarSugerencias();

        // Versión 59: sin letras, números grandes (como lo pidió)
        String[] t = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        LinearLayout tecl = vertical();
        tecl.setPadding(dp(4), 0, dp(4), 0);
        for (int f = 0; f < 4; f++) {
            LinearLayout fila = horizontal();
            for (int c = 0; c < 3; c++) {
                String k = t[f * 3 + c];
                Button b = boton(k, TARJETA, BLANCO, 34);
                b.setOnClickListener(v -> meter(k));
                if ("0".equals(k)) b.setOnLongClickListener(v -> {
                    meter("+");
                    return true;
                });
                fila.addView(b, peso(1));
            }
            tecl.addView(fila, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        contenido.addView(tecl, relleno());

        LinearLayout abajo = horizontal();
        abajo.setPadding(dp(4), 0, dp(4), dp(4));
        Button guardar = boton("👤+\nGuardar", NARANJA, BLANCO, 15);
        guardar.setOnClickListener(v -> guardarContacto(numero.getText().toString()));
        abajo.addView(guardar, peso(0.8f));
        List<PhoneAccountHandle> sims = sims();
        if (sims.size() >= 2) {
            for (int i = 0; i < sims.size() && i < 2; i++) {
                PhoneAccountHandle ph = sims.get(i);
                Button b = boton("📞 SIM " + (i + 1) + "\n" + etiqueta(ph), VERDE, BLANCO, 16);
                b.setOnClickListener(v -> llamar(numero.getText().toString(), ph));
                abajo.addView(b, peso(1));
            }
        } else {
            Button b = boton("📞 Llamar", VERDE, BLANCO, 22);
            b.setOnClickListener(v -> llamar(numero.getText().toString(), sims.isEmpty() ? null : sims.get(0)));
            abajo.addView(b, peso(2));
        }
        Button borrar = boton("⌫", ROJO, BLANCO, 26);
        borrar.setOnClickListener(v -> borrar());
        borrar.setOnLongClickListener(v -> {
            numero.setText("");
            return true;
        });
        abajo.addView(borrar, peso(0.7f));
        contenido.addView(abajo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(78)));
    }

    /** Escribe donde está el cursor (o reemplaza lo seleccionado). */
    private void meter(String s) {
        int a = Math.max(0, numero.getSelectionStart()), b = Math.max(0, numero.getSelectionEnd());
        numero.getText().replace(Math.min(a, b), Math.max(a, b), s);
    }

    private void borrar() {
        int a = Math.max(0, numero.getSelectionStart()), b = Math.max(0, numero.getSelectionEnd());
        if (a != b) numero.getText().replace(Math.min(a, b), Math.max(a, b), "");
        else if (a > 0) numero.getText().delete(a - 1, a);
    }

    /** Versión 59: mientras marca, salen los contactos cuyo número coincide (toque para llamar). */
    private void llenarSugerencias() {
        if (sugerencias == null) return;
        sugerencias.removeAllViews();
        String n = numero.getText().toString();
        String d = Reglas.digitos(n);
        if (Reglas.esBloqueado(this, n)) {
            TextView b = texto("🚫 Este número está bloqueado (estafa)", 15, true, ROJO);
            b.setGravity(Gravity.CENTER);
            sugerencias.addView(b);
        }
        if (d.length() < 3) return;
        int puestos = 0;
        Set<String> vistos = new HashSet<>();
        for (String[] k : contactos) {
            String kd = Reglas.digitos(k[1]);
            if (!kd.contains(d)) continue;
            String clave = kd.length() > 10 ? kd.substring(kd.length() - 10) : kd;
            if (!vistos.add(clave)) continue;
            LinearLayout f = horizontal();
            f.setGravity(Gravity.CENTER_VERTICAL);
            f.setBackground(fondo(TARJETA, dp(10)));
            f.setPadding(dp(10), dp(4), dp(6), dp(4));
            LinearLayout v = vertical();
            v.addView(texto("👤 " + k[0], 17, true, BLANCO));
            v.addView(texto(Reglas.formato(k[1]), 14, false, AZUL_CLARO));
            f.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button ll = boton("📞", VERDE, BLANCO, 18);
            ll.setOnClickListener(x -> llamarConSim(k[1]));
            f.addView(ll, new LinearLayout.LayoutParams(dp(56), dp(44)));
            f.setOnClickListener(x -> {
                numero.setText(Reglas.digitos(k[1]));
                numero.setSelection(numero.getText().length());
            });
            LinearLayout.LayoutParams lp = ancho();
            lp.setMargins(dp(6), dp(2), dp(6), dp(2));
            sugerencias.addView(f, lp);
            if (++puestos >= 2) break;
        }
    }

    private List<PhoneAccountHandle> sims() {
        List<PhoneAccountHandle> l = new ArrayList<>();
        if (!Reglas.puede(this, Manifest.permission.READ_PHONE_STATE)) return l;
        try { l.addAll(getSystemService(TelecomManager.class).getCallCapablePhoneAccounts()); } catch (Exception ignored) {}
        return l;
    }

    private String etiqueta(PhoneAccountHandle ph) {
        try {
            PhoneAccount a = getSystemService(TelecomManager.class).getPhoneAccount(ph);
            if (a != null && a.getLabel() != null) {
                String s = a.getLabel().toString();
                if (s.length() > 10) s = s.substring(0, 10);
                return s;
            }
        } catch (Exception ignored) {}
        return "";
    }

    private void llamar(String n, PhoneAccountHandle ph) {
        n = n.trim();
        if (Reglas.digitos(n).isEmpty() && !n.contains("*") && !n.contains("#")) {
            aviso("Escriba un número primero");
            return;
        }
        if (!Reglas.puede(this, Manifest.permission.CALL_PHONE)) {
            aviso("Falta el permiso de llamadas. Toque ☰ → Ajustes y active los permisos.");
            return;
        }
        try {
            Bundle ex = new Bundle();
            if (ph != null) ex.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, ph);
            getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel", n, null), ex);
        } catch (Exception e) {
            aviso("No se pudo llamar: " + e.getMessage());
        }
    }

    private void llamarConSim(String num) {
        List<PhoneAccountHandle> s = sims();
        if (s.size() >= 2) {
            new AlertDialog.Builder(this).setTitle("¿Con cuál SIM?")
                    .setItems(new String[]{"SIM 1 · " + etiqueta(s.get(0)), "SIM 2 · " + etiqueta(s.get(1))},
                            (d2, w2) -> llamar(num, s.get(w2))).show();
        } else llamar(num, s.isEmpty() ? null : s.get(0));
    }

    /** Llama al buzón de voz del operador (Móvil Éxito). */
    private void llamarBuzon() {
        if (!Reglas.puede(this, Manifest.permission.CALL_PHONE)) {
            aviso("Falta el permiso de llamadas. Toque ☰ → Ajustes y active los permisos.");
            return;
        }
        try {
            getSystemService(TelecomManager.class).placeCall(Uri.fromParts(PhoneAccount.SCHEME_VOICEMAIL, "", null), new Bundle());
        } catch (Exception e) {
            aviso("No se pudo llamar al buzón. Pregunte a Móvil Éxito el número del buzón de voz.");
        }
    }

    private void abrirWhatsApp(String n) {
        String d = Reglas.digitos(n);
        if (d.length() < 7) {
            aviso("Escriba un número primero");
            return;
        }
        if (d.length() == 10) d = "57" + d;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + d));
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try {
                startActivity(new Intent(i).setPackage(pkg));
                return;
            } catch (Exception ignored) {}
        }
        try { startActivity(i); } catch (Exception e) { aviso("No encontré WhatsApp"); }
    }

    // ================= Guardar contacto =================

    private void guardarContacto(String num) {
        if (Reglas.digitos(num).length() < 7) {
            aviso("Escriba primero el número");
            return;
        }
        if (!Reglas.puede(this, Manifest.permission.WRITE_CONTACTS)) {
            requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS}, 14);
            aviso("Permita los contactos y vuelva a tocar Guardar");
            return;
        }
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(18), dp(8), dp(18), 0);
        EditText nom = new EditText(this);
        nom.setHint("Nombre");
        nom.setTextSize(20);
        nom.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        v.addView(nom);
        EditText nu = new EditText(this);
        nu.setText(num.trim());
        nu.setTextSize(22);
        nu.setInputType(InputType.TYPE_CLASS_PHONE);
        v.addView(nu);
        new AlertDialog.Builder(this).setTitle("👤 Guardar contacto").setView(v)
                .setPositiveButton("Guardar", (d, w) -> {
                    String n = nom.getText().toString().trim();
                    String x = nu.getText().toString().trim();
                    if (n.isEmpty()) {
                        aviso("Escriba el nombre");
                        return;
                    }
                    try {
                        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build());
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, n).build());
                        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, x)
                                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build());
                        getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
                        aviso("✅ " + n + " quedó guardado");
                        contactos.clear();
                        pintar();
                    } catch (Exception e) {
                        aviso("No se pudo guardar: " + e.getMessage());
                    }
                }).setNegativeButton("Cancelar", null).show();
    }

    // ================= Recientes =================

    private void pintarRecientes() {
        LinearLayout filtro = horizontal();
        Button todas = boton("Todas", soloPerdidas ? TARJETA : AZUL_VIVO, BLANCO, 16);
        todas.setOnClickListener(v -> {
            soloPerdidas = false;
            pintar();
        });
        Button perd = boton("Perdidas", soloPerdidas ? ROJO : TARJETA, BLANCO, 16);
        perd.setOnClickListener(v -> {
            soloPerdidas = true;
            pintar();
        });
        filtro.addView(todas, peso(1));
        filtro.addView(perd, peso(1));
        contenido.addView(filtro, alto(48));

        ScrollView sc = new ScrollView(this);
        LinearLayout l = vertical();
        sc.addView(l);
        contenido.addView(sc, relleno());
        if (!Reglas.puede(this, Manifest.permission.READ_CALL_LOG)) {
            l.addView(nota("Falta el permiso para ver las llamadas. Toque ☰ → Ajustes y active los permisos."));
            return;
        }
        try (Cursor c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                        CallLog.Calls.DATE, CallLog.Calls.DURATION},
                soloPerdidas ? CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE : null, null, CallLog.Calls.DATE + " DESC")) {
            int n = 0;
            while (c != null && c.moveToNext() && n < 200) {
                String num = c.getString(0) == null ? "" : c.getString(0);
                String nom = c.getString(1);
                int tipo = c.getInt(2);
                long fecha = c.getLong(3);
                long dur = c.getLong(4);
                String sim;
                int col;
                String extra = "";
                switch (tipo) {
                    case CallLog.Calls.INCOMING_TYPE: sim = "↙"; col = VERDE_CLARO; extra = " · entró"; break;
                    case CallLog.Calls.OUTGOING_TYPE: sim = "↗"; col = AZUL_CLARO; extra = " · salió"; break;
                    case CallLog.Calls.MISSED_TYPE: sim = "↙"; col = ROJO; extra = " · perdida"; break;
                    case CallLog.Calls.REJECTED_TYPE: sim = "✕"; col = GRIS; extra = " · no sonó / rechazada"; break;
                    case CallLog.Calls.BLOCKED_TYPE: sim = "🚫"; col = GRIS; extra = " · bloqueada"; break;
                    case CallLog.Calls.VOICEMAIL_TYPE: sim = "📼"; col = AMARILLO; extra = " · buzón"; break;
                    default: sim = "•"; col = GRIS;
                }
                String titulo = nom != null && !nom.isEmpty() ? nom : (num.isEmpty() ? "Número privado" : Reglas.formato(num));
                String det = Reglas.fecha(fecha) + (dur > 0 ? " · " + (dur / 60) + ":" + String.format(Locale.US, "%02d", dur % 60) : "") + extra;
                final String fn = nom;
                l.addView(fila(sim, col, titulo, det, () -> opciones(fn, num), null));
                n++;
            }
            if (n == 0) l.addView(nota(soloPerdidas ? "No hay llamadas perdidas." : "No hay llamadas todavía."));
        } catch (Exception e) {
            l.addView(nota("No se pudo leer el registro de llamadas."));
        }
    }

    private TextView nota(String s) {
        TextView t = texto(s, 17, false, GRIS);
        t.setPadding(dp(14), dp(16), dp(14), dp(16));
        return t;
    }

    private View fila(String simbolo, int color, String titulo, String detalle, Runnable alTocar, Runnable alDejar) {
        LinearLayout f = horizontal();
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(10), dp(9), dp(10), dp(9));
        TextView s = texto(simbolo, 24, true, color);
        s.setGravity(Gravity.CENTER);
        f.addView(s, new LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout v = vertical();
        v.addView(texto(titulo, 19, true, BLANCO));
        v.addView(texto(detalle, 14, false, GRIS));
        f.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        f.setOnClickListener(x -> alTocar.run());
        if (alDejar != null) f.setOnLongClickListener(x -> {
            alDejar.run();
            return true;
        });
        LinearLayout envol = vertical();
        envol.addView(f);
        envol.addView(separador());
        return envol;
    }

    private void opciones(String nombre, String num) {
        String titulo = nombre != null && !nombre.isEmpty() ? nombre : (Reglas.digitos(num).isEmpty() ? "Número privado" : Reglas.formato(num));
        boolean guardado = Reglas.nombreContacto(this, num) != null;
        boolean fav = guardado && Reglas.esFavorito(this, num);
        String propio = Timbre.propio(this, num);
        List<String> op = new ArrayList<>();
        op.add("📞  Llamar");
        op.add("💬  Escribir por WhatsApp");
        if (!guardado) op.add("👤  Guardar en contactos");
        else op.add(fav ? "☆  Quitar de favoritos" : "⭐  Marcar como favorito");
        if (Reglas.digitos(num).length() >= 7) op.add("🔔  Timbre propio: " + (propio == null ? "el general" : Timbre.nombre(propio)));
        op.add("📋  Copiar número");
        op.add("⌨  Pasar al teclado");
        op.add("⋯  Más…");
        new AlertDialog.Builder(this).setTitle(titulo).setItems(op.toArray(new String[0]), (d, w) -> {
            String o = op.get(w);
            if (o.contains("Llamar")) llamarConSim(num);
            else if (o.contains("WhatsApp")) abrirWhatsApp(num);
            else if (o.contains("Guardar")) guardarContacto(num);
            else if (o.contains("favorito")) {
                if (!Reglas.puede(this, Manifest.permission.WRITE_CONTACTS)) {
                    requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS}, 14);
                    aviso("Permita los contactos y vuelva a intentarlo");
                } else if (Reglas.ponerFavorito(this, num, !fav)) {
                    aviso(fav ? "☆ " + titulo + " ya no es favorito" : "⭐ " + titulo + " quedó en favoritos");
                } else aviso("No se pudo cambiar");
                pintar();
            } else if (o.contains("Timbre propio")) escogerTimbrePropio(num, titulo);
            else if (o.contains("Copiar")) {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("número", Reglas.digitos(num)));
                aviso("Número copiado");
            } else if (o.contains("teclado")) {
                numero.setText(Reglas.digitos(num));
                numero.setSelection(numero.getText().length());
                irA(TEC);
            } else mas(nombre, num, titulo);
        }).show();
    }

    /** Versión 59: cada persona importante con su propio sonido. */
    private void escogerTimbrePropio(String num, String titulo) {
        List<String> op = new ArrayList<>();
        op.add("↩  Usar el timbre general (" + Timbre.nombre(Timbre.general(this)) + ")");
        for (int i = 1; i < Timbre.IDS.length; i++) op.add("🔔  " + Timbre.NOMBRES[i]);
        new AlertDialog.Builder(this).setTitle("🔔 Timbre de " + titulo).setItems(op.toArray(new String[0]), (d, w) -> {
            if (w == 0) {
                Timbre.ponerPropio(this, num, null);
                aviso(titulo + " usa el timbre general");
            } else {
                String id = Timbre.IDS[w];
                if ("cancion".equals(id) && Reglas.p(this).getString("cancionUri", "").isEmpty()) {
                    aviso("Primero escoja su canción en ☰ → Ajustes → Timbre → Mi canción");
                    return;
                }
                Timbre.ponerPropio(this, num, id);
                Timbre.probar(this, id);
                aviso("🔔 " + titulo + ": " + Timbre.nombre(id));
            }
            pintar();
        }).setNegativeButton("Cancelar", null).show();
    }

    /** El bloqueo de estafas va escondido aquí. */
    private void mas(String nombre, String num, String titulo) {
        if (Reglas.digitos(num).isEmpty()) {
            aviso("Los números privados se bloquean en ☰ → Ajustes");
            return;
        }
        boolean bloq = Reglas.esBloqueado(this, num);
        String[] op = {bloq ? "✅  Desbloquear" : "🚫  Bloquear (estafa): no vuelve a sonar"};
        new AlertDialog.Builder(this).setTitle(titulo).setItems(op, (d, w) -> {
            if (bloq) {
                Reglas.quitar(this, num);
                aviso(titulo + " ya puede llamar otra vez");
            } else {
                new AlertDialog.Builder(this).setTitle("¿Bloquear " + titulo + "?")
                        .setMessage("No le sonará ni le aparecerá en pantalla. Lo puede desbloquear en ☰ → Ajustes.")
                        .setPositiveButton("Bloquear", (d2, w2) -> {
                            Reglas.agregar(this, nombre == null ? "" : nombre, num);
                            aviso("🚫 " + titulo + " quedó bloqueado");
                            pintar();
                        }).setNegativeButton("Cancelar", null).show();
            }
            pintar();
        }).show();
    }

    // ================= Contactos =================

    private void pintarContactos() {
        if (!Reglas.puede(this, Manifest.permission.READ_CONTACTS)) {
            contenido.addView(nota("Falta el permiso de contactos. Toque ☰ → Ajustes y active los permisos."));
            return;
        }
        if (contactos.isEmpty()) cargarContactos();
        if (buscar == null) {
            buscar = new EditText(this);
            buscar.setHint("🔍 Buscar por nombre o número");
            buscar.setHintTextColor(GRIS);
            buscar.setTextSize(19);
            buscar.setTextColor(BLANCO);
            buscar.setSingleLine(true);
            buscar.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(Editable e) { llenarContactos(); }
            });
        }
        soltar(buscar);
        contenido.addView(buscar, ancho());
        ScrollView sc = new ScrollView(this);
        listaContactos = vertical();
        sc.addView(listaContactos);
        contenido.addView(sc, relleno());
        llenarContactos();
    }

    private void cargarContactos() {
        Set<String> vistos = new HashSet<>();
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")) {
            while (c != null && c.moveToNext()) {
                String nom = c.getString(0) == null ? "" : c.getString(0);
                String num = c.getString(1) == null ? "" : c.getString(1);
                String d = Reglas.digitos(num);
                String clave = nom + "|" + (d.length() > 10 ? d.substring(d.length() - 10) : d);
                if (vistos.add(clave)) contactos.add(new String[]{nom, num});
            }
        } catch (Exception ignored) {}
    }

    private void llenarContactos() {
        if (listaContactos == null) return;
        listaContactos.removeAllViews();
        String q = buscar.getText().toString().trim().toLowerCase(Locale.ROOT);
        String qd = Reglas.digitos(q);
        int n = 0;
        for (String[] k : contactos) {
            boolean ok = q.isEmpty() || k[0].toLowerCase(Locale.ROOT).contains(q) || (!qd.isEmpty() && Reglas.digitos(k[1]).contains(qd));
            if (!ok) continue;
            listaContactos.addView(fila("●", AZUL_VIVO, k[0], Reglas.formato(k[1]), () -> opciones(k[0], k[1]), null));
            if (++n >= 300) break;
        }
        if (n == 0) listaContactos.addView(nota("No encontré contactos con eso."));
    }

    // ================= Grabadas =================

    private void pintarGrabadas() {
        Button buzon = boton("📼  Escuchar el buzón de voz (Móvil Éxito)", AZUL, BLANCO, 16);
        buzon.setOnClickListener(v -> llamarBuzon());
        contenido.addView(buzon, alto(54));
        if (reproductor != null) {
            Button parar = boton("⏹  Parar el audio: " + sonando, ROJO, BLANCO, 17);
            parar.setOnClickListener(v -> {
                pararAudio();
                pintar();
            });
            contenido.addView(parar, alto(54));
        }
        TextView donde = texto("Llamadas grabadas → Descargas/MiBarra/Llamadas", 13, false, AMARILLO);
        donde.setPadding(dp(10), dp(4), dp(10), dp(4));
        contenido.addView(donde, ancho());
        ScrollView sc = new ScrollView(this);
        LinearLayout l = vertical();
        sc.addView(l);
        contenido.addView(sc, relleno());
        int n = 0;
        Uri col = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        try (Cursor c = getContentResolver().query(col,
                new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.RELATIVE_PATH},
                MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? OR " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                new String[]{"Download/MiBarra/Llamadas%", "Download/MiBarra/Contestador%"},
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext() && n < 300) {
                long id = c.getLong(0);
                String nombre = c.getString(1) == null ? "" : c.getString(1);
                long fecha = c.getLong(2) * 1000L;
                long tam = c.getLong(3);
                String ruta = c.getString(4) == null ? "" : c.getString(4);
                boolean mensaje = ruta.contains("Contestador");
                Uri u = ContentUris.withAppendedId(col, id);
                String limpio = nombre.replace(".m4a", "").replace('_', ' ');
                limpio = limpio.replaceAll(" \\d{4}-\\d{2}-\\d{2} \\d{2}-\\d{2}$", "");
                String det = Reglas.fecha(fecha) + " · " + Math.max(1, tam / 1024) + " KB" + (mensaje ? " · mensaje viejo" : " · llamada");
                String titulo = limpio;
                l.addView(fila(mensaje ? "📼" : "🎙", mensaje ? AMARILLO : AZUL_CLARO, titulo, det, () -> opcionesAudio(u, titulo), null));
                n++;
            }
        } catch (Exception e) {
            l.addView(nota("No se pudo leer la carpeta."));
        }
        if (n == 0) l.addView(nota("Todavía no hay llamadas grabadas."));
    }

    private void opcionesAudio(Uri u, String titulo) {
        String[] op = {"▶  Oír aquí", "💬  Enviar por WhatsApp", "📤  Compartir", "🗑  Borrar"};
        new AlertDialog.Builder(this).setTitle(titulo).setItems(op, (d, w) -> {
            if (w == 0) oir(u, titulo);
            else if (w == 1 || w == 2) {
                Intent s = new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, u)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (w == 1) {
                    try {
                        startActivity(new Intent(s).setPackage("com.whatsapp"));
                        return;
                    } catch (Exception ignored) {}
                }
                try { startActivity(Intent.createChooser(s, "Enviar audio")); } catch (Exception e) { aviso("No se pudo compartir"); }
            } else {
                new AlertDialog.Builder(this).setTitle("¿Borrar " + titulo + "?")
                        .setPositiveButton("Borrar", (d2, w2) -> {
                            pararAudio();
                            try { getContentResolver().delete(u, null, null); } catch (Exception e) { aviso("No se pudo borrar"); }
                            pintar();
                        }).setNegativeButton("Cancelar", null).show();
            }
        }).show();
    }

    private void oir(Uri u, String titulo) {
        pararAudio();
        try {
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(this, u);
            m.setOnCompletionListener(x -> {
                pararAudio();
                pintar();
            });
            m.prepare();
            m.start();
            reproductor = m;
            sonando = titulo;
        } catch (Exception e) {
            aviso("No se pudo oír");
        }
        pintar();
    }

    private void pararAudio() {
        MediaPlayer m = reproductor;
        reproductor = null;
        sonando = "";
        if (m != null) {
            try { m.stop(); } catch (Exception ignored) {}
            try { m.release(); } catch (Exception ignored) {}
        }
    }

    // ================= Ajustes =================

    private void pintarAjustes() {
        ScrollView sc = new ScrollView(this);
        LinearLayout l = vertical();
        l.setPadding(dp(6), dp(6), dp(6), dp(14));
        sc.addView(l);
        contenido.addView(sc, relleno());
        SharedPreferences sp = Reglas.p(this);

        // 1. Activar
        l.addView(subtitulo("1. Activar ChpTeléfono (una sola vez)"));
        l.addView(permiso("App de teléfono principal",
                "Android le pregunta cuál app usar para llamar: escoja \"ChpTeléfono\".",
                esTelefonoPrincipal(), this::pedirTelefonoPrincipal));
        l.addView(permiso("Llamadas, contactos y micrófono",
                "Le salen varias ventanas: a todas toque \"Permitir\".",
                permisosOk(), () -> requestPermissions(permisosNecesarios(), 11)));
        l.addView(permiso("Accesibilidad de ChpTeléfono (para grabar)",
                "Sin esto Android no deja grabar durante la llamada. Busque \"ChpTeléfono\" y actívelo.",
                accesibilidadOk(), () -> abrirAjuste(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Button xi = boton("📱 En Xiaomi: permisos de pantalla de bloqueo", TARJETA, BLANCO, 15);
        xi.setOnClickListener(v -> {
            aviso("Toque \"Otros permisos\" y active: Mostrar en pantalla de bloqueo, y Abrir ventanas en segundo plano");
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        });
        l.addView(xi, alto(58));

        // 2. Timbre
        l.addView(subtitulo("2. 🔔 Timbre (toque ▶ para oírlo)"));
        String gen = Timbre.general(this);
        for (int i = 0; i < Timbre.IDS.length; i++) {
            String id = Timbre.IDS[i];
            boolean sel = id.equals(gen);
            LinearLayout f = horizontal();
            String txt = (sel ? "✓  " : "") + Timbre.NOMBRES[i];
            Button esc = boton(txt, sel ? AZUL : TARJETA, BLANCO, 16);
            esc.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            esc.setPadding(dp(14), 0, dp(6), 0);
            esc.setOnClickListener(v -> {
                if ("cancion".equals(id)) {
                    escogerCancion();
                    return;
                }
                sp.edit().putString("timbre", id).apply();
                Timbre.probar(this, id);
                pintar();
            });
            f.addView(esc, peso(1));
            Button oirT = boton("▶", "cancion".equals(id) ? NARANJA : VERDE, BLANCO, 20);
            oirT.setOnClickListener(v -> {
                if ("cancion".equals(id) && sp.getString("cancionUri", "").isEmpty()) escogerCancion();
                else Timbre.probar(this, id);
            });
            f.addView(oirT, new LinearLayout.LayoutParams(dp(62), ViewGroup.LayoutParams.MATCH_PARENT));
            l.addView(f, alto(54));
        }
        Button pararT = boton("⏹ Parar el sonido", TARJETA, BLANCO, 15);
        pararT.setOnClickListener(v -> Timbre.pararPrueba(this));
        l.addView(pararT, alto(48));
        TextView tc = texto("Para que una persona tenga su propio timbre: 👤 Contactos → tóquela → 🔔 Timbre propio.", 14, false, GRIS);
        tc.setPadding(dp(8), dp(2), dp(8), dp(2));
        l.addView(tc);

        // 3. Vibración
        l.addView(subtitulo("3. 📳 Forma de vibrar"));
        int vib = Timbre.vibraElegida(this);
        LinearLayout g1 = horizontal(), g2 = horizontal();
        for (int i = 0; i < Timbre.VIBRAS.length; i++) {
            final int n = i;
            Button b = boton(Timbre.VIBRAS[i] + "\n" + Timbre.VIBRAS_DIBUJO[i], i == vib ? AZUL : TARJETA, BLANCO, 15);
            b.setOnClickListener(v -> {
                sp.edit().putInt("vibra", n).apply();
                Timbre.probarVibra(this, n, false);
                pintar();
            });
            (i < 2 ? g1 : g2).addView(b, peso(1));
        }
        l.addView(g1, alto(68));
        l.addView(g2, alto(68));
        boolean vat = sp.getBoolean("vibrarAlTimbrar", true);
        Button bv = boton(vat ? "📳 Vibrar también cuando suena: SÍ" : "📳 Vibrar también cuando suena: NO", vat ? AZUL : TARJETA, BLANCO, 15);
        bv.setOnClickListener(v -> {
            sp.edit().putBoolean("vibrarAlTimbrar", !vat).apply();
            pintar();
        });
        l.addView(bv, alto(54));

        // 4. Modo calle
        l.addView(subtitulo("4. 🏍 Modo calle (celular en el bolsillo)"));
        boolean calle = sp.getBoolean("modoCalle", false);
        Button bc = boton(calle ? "🏍 Modo calle: PRENDIDO" : "🏍 Modo calle: APAGADO", calle ? NARANJA : TARJETA, BLANCO, 17);
        bc.setOnClickListener(v -> cambiarCalle());
        l.addView(bc, alto(58));
        boolean baja = sp.getBoolean("bajarAlSacar", true);
        Button bb = boton(baja ? "Al sacarlo del bolsillo, baja el timbre: SÍ" : "Al sacarlo del bolsillo, baja el timbre: NO", baja ? AZUL : TARJETA, BLANCO, 15);
        bb.setOnClickListener(v -> {
            sp.edit().putBoolean("bajarAlSacar", !baja).apply();
            pintar();
        });
        l.addView(bb, alto(54));
        Button pv = boton("📳 Probar la vibración del modo calle", VERDE, BLANCO, 15);
        pv.setOnClickListener(v -> Timbre.probarVibra(this, 0, true));
        l.addView(pv, alto(54));

        // 5. Modo reunión
        l.addView(subtitulo("5. 🤝 Modo reunión"));
        boolean reunion = sp.getBoolean("modoReunion", false);
        Button br = boton(reunion ? "🤝 Modo reunión: PRENDIDO" : "🤝 Modo reunión: APAGADO", reunion ? AZUL : TARJETA, BLANCO, 17);
        br.setOnClickListener(v -> cambiarReunion());
        l.addView(br, alto(58));
        TextView msg = texto("Mensaje: «" + Reglas.mensajeReunion(this) + "»  (toque para cambiarlo)", 15, true, AMARILLO);
        msg.setPadding(dp(10), dp(8), dp(10), dp(8));
        msg.setBackground(fondo(TARJETA, dp(12)));
        msg.setOnClickListener(v -> {
            EditText et = new EditText(this);
            et.setText(Reglas.mensajeReunion(this));
            et.setTextSize(19);
            new AlertDialog.Builder(this).setTitle("Mensaje del modo reunión").setView(et)
                    .setPositiveButton("Guardar", (d, w) -> {
                        sp.edit().putString("msgReunion", et.getText().toString().trim()).apply();
                        pintar();
                    }).setNegativeButton("Cancelar", null).show();
        });
        l.addView(msg, ancho());
        l.addView(permiso("Permiso para mandar el mensaje",
                "Ojo: cada mensaje de texto puede costar según su plan de Móvil Éxito.",
                Reglas.puede(this, Manifest.permission.SEND_SMS),
                () -> requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 16)));
        TextView rf = texto("Los favoritos ⭐ sí suenan aunque esté en reunión.", 14, false, GRIS);
        rf.setPadding(dp(8), dp(2), dp(8), dp(2));
        l.addView(rf);

        // 6. Grabar llamadas
        l.addView(subtitulo("6. 🎙 Grabar llamadas"));
        boolean todas = sp.getBoolean("grabarTodas", true);
        Button g = boton(todas ? "🔴 Altavoz y grabación automáticos: SÍ" : "⚪ Altavoz y grabación automáticos: NO",
                todas ? ROJO : TARJETA, BLANCO, 16);
        g.setOnClickListener(v -> {
            sp.edit().putBoolean("grabarTodas", !sp.getBoolean("grabarTodas", true)).apply();
            pintar();
        });
        l.addView(g, alto(58));

        // 7. Mensajes de voz
        l.addView(subtitulo("7. 📼 Mensajes de voz"));
        TextView bz = texto("Si no contesta, la persona le deja el mensaje en el buzón de voz de Móvil Éxito.", 15, false, GRIS);
        bz.setPadding(dp(8), dp(2), dp(8), dp(4));
        l.addView(bz);
        Button bzb = boton("📼 Escuchar el buzón de voz", AZUL, BLANCO, 16);
        bzb.setOnClickListener(v -> llamarBuzon());
        l.addView(bzb, alto(54));

        // 8. Bloqueados
        l.addView(subtitulo("8. 🚫 Bloqueados (estafa)"));
        List<Reglas.Entrada> lista = Reglas.lista(this);
        if (lista.isEmpty()) l.addView(nota("No hay números bloqueados. Para bloquear: toque el número en Recientes o Contactos → Más…"));
        for (Reglas.Entrada e : lista) {
            l.addView(fila("🚫", ROJO, e.titulo(), Reglas.formato(e.numero) + " · toque para desbloquear", () ->
                    new AlertDialog.Builder(this).setTitle("¿Desbloquear " + e.titulo() + "?")
                            .setPositiveButton("Desbloquear", (d, w) -> {
                                Reglas.quitar(this, e.numero);
                                pintar();
                            }).setNegativeButton("Cancelar", null).show(), null));
        }
        Button nuevo = boton("➕ Bloquear un número escribiéndolo", TARJETA, BLANCO, 15);
        nuevo.setOnClickListener(v -> {
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_PHONE);
            et.setTextSize(22);
            new AlertDialog.Builder(this).setTitle("Número de estafa").setView(et)
                    .setPositiveButton("Bloquear", (d, w) -> {
                        Reglas.agregar(this, "", et.getText().toString());
                        pintar();
                    }).setNegativeButton("Cancelar", null).show();
        });
        l.addView(nuevo, alto(54));
        boolean ocultos = sp.getBoolean("ocultos", false);
        Button bo = boton(ocultos ? "Números privados u ocultos: BLOQUEADOS" : "Números privados u ocultos: suenan normal", ocultos ? ROJO : TARJETA, BLANCO, 15);
        bo.setOnClickListener(v -> {
            sp.edit().putBoolean("ocultos", !sp.getBoolean("ocultos", false)).apply();
            pintar();
        });
        l.addView(bo, alto(54));

        // 9. Llamadas que no sonaron
        List<Reglas.Bloqueada> bl = Reglas.bloqueadas(this);
        if (!bl.isEmpty()) {
            l.addView(subtitulo("9. Llamadas que no sonaron"));
            for (int i = 0; i < bl.size() && i < 15; i++) {
                Reglas.Bloqueada b = bl.get(i);
                String quien = b.nombre.isEmpty() ? (b.numero.isEmpty() ? "Número privado" : Reglas.formato(b.numero)) : b.nombre;
                String numB = b.numero;
                l.addView(fila("✕", GRIS, quien, Reglas.fecha(b.cuando) + " · " + b.motivo, () -> {
                    if (!numB.isEmpty()) opciones(b.nombre, numB);
                }, null));
            }
        }
    }

    /** "Mi canción": cualquier audio de sus archivos como timbre. */
    private void escogerCancion() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
            startActivityForResult(i, 30);
        } catch (Exception e) {
            aviso("No se pudo abrir sus archivos");
        }
    }

    private TextView subtitulo(String s) {
        TextView t = texto(s, 19, true, AZUL_CLARO);
        t.setPadding(dp(6), dp(16), dp(6), dp(4));
        return t;
    }

    private View permiso(String titulo, String explica, boolean listo, Runnable activar) {
        LinearLayout f = horizontal();
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(6), dp(8), dp(6), dp(8));
        LinearLayout v = vertical();
        v.addView(texto(titulo, 17, true, BLANCO));
        v.addView(texto(explica, 14, false, GRIS));
        f.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (listo) {
            TextView ok = texto("Listo ✓", 16, true, VERDE_CLARO);
            ok.setGravity(Gravity.CENTER);
            f.addView(ok, new LinearLayout.LayoutParams(dp(96), dp(50)));
        } else {
            Button b = boton("Activar", ROJO, BLANCO, 16);
            b.setOnClickListener(x -> activar.run());
            f.addView(b, new LinearLayout.LayoutParams(dp(96), dp(50)));
        }
        LinearLayout envol = vertical();
        envol.addView(f);
        envol.addView(separador());
        return envol;
    }

    // ================= Permisos =================

    private boolean esTelefonoPrincipal() {
        try {
            RoleManager rm = getSystemService(RoleManager.class);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
        } catch (Exception e) {
            return false;
        }
    }

    private void pedirTelefonoPrincipal() {
        try {
            RoleManager rm = getSystemService(RoleManager.class);
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), 10);
        } catch (Exception e) {
            abrirAjuste(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
            aviso("Busque \"App de teléfono\" y escoja ChpTeléfono");
        }
    }

    private String[] permisosNecesarios() {
        List<String> l = new ArrayList<>();
        l.add(Manifest.permission.CALL_PHONE);
        l.add(Manifest.permission.READ_CALL_LOG);
        l.add(Manifest.permission.WRITE_CALL_LOG);
        l.add(Manifest.permission.READ_CONTACTS);
        l.add(Manifest.permission.WRITE_CONTACTS);
        l.add(Manifest.permission.READ_PHONE_STATE);
        if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS);
        l.add(Manifest.permission.RECORD_AUDIO);
        return l.toArray(new String[0]);
    }

    private boolean permisosOk() {
        for (String p : permisosNecesarios()) if (!Reglas.puede(this, p)) return false;
        return true;
    }

    private boolean accesibilidadOk() {
        try {
            String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return s != null && s.contains(getPackageName() + "/");
        } catch (Exception e) {
            return false;
        }
    }

    private void abrirAjuste(String accion) {
        try {
            startActivity(new Intent(accion));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        contactos.clear();
        pintar();
    }

    @Override
    protected void onActivityResult(int code, int res, Intent data) {
        super.onActivityResult(code, res, data);
        if (code == 30 && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            Reglas.p(this).edit().putString("cancionUri", u.toString()).putString("timbre", "cancion").apply();
            Timbre.probar(this, "cancion");
            aviso("🎵 Su canción quedó como timbre");
        }
        pintar();
    }
}
