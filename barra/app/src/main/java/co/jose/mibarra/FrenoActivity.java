package co.jose.mibarra;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Versión 90: ChpFreno — cerrar todo, pausar las apps que él escoja, las que nunca se cierran y qué usaba antes de un bloqueo. */
public class FrenoActivity extends Puente {
    private static final int VERDE = 0xFFC0DD97, VERDE_CLARO = 0xFFEAF3DE, ROJO_CLARO = 0xFFFCEBEB;
    private LinearLayout raiz, cuerpo;
    private String pantalla = "inicio";
    private float tam = 1f;
    private List<Freno.App> todas = new ArrayList<>();
    private final Set<String> marcadas = new HashSet<>(), cerrar = new HashSet<>();
    private boolean cerrarListo;
    private int tiempo = 60;                 // minutos; 0 = hasta que él diga
    private Dictado dic;
    private TextView mic;
    private EditText buscador;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Puerta.fijar(this);
        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        tam = Freno.prefs(this).getInt("tam", 100) / 100f;
        tiempo = Freno.prefs(this).getInt("tiempo", 60);
        // La primera vez WhatsApp ya sale marcado; después, lo último que escogió
        marcadas.addAll(Freno.prefs(this).getStringSet("ultimas", new HashSet<>(java.util.Collections.singletonList("com.whatsapp"))));
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(Color.WHITE);
        setContentView(raiz);
        mostrar("inicio");
        leer();
    }

    private void leer() {
        new Thread(() -> {
            List<Freno.App> l = Freno.apps(this);
            runOnUiThread(() -> { if (!isFinishing()) { todas = l; if (!pantalla.equals("ayuda")) mostrar(pantalla); } });
        }).start();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (i.getBooleanExtra("resultado", false)) mostrar("inicio"); }
    @Override protected void onResume() { super.onResume(); if (pantalla.equals("inicio")) mostrar("inicio"); }
    @Override protected void onPause() { super.onPause(); if (dic != null) dic.parar(); }
    @Override public void onBackPressed() { if (!pantalla.equals("inicio")) mostrar("inicio"); else super.onBackPressed(); }

    // ---------------- Piezas ----------------

    private int dp(float v) { return Util.dp(this, v); }

    private TextView t(String s, float n, boolean gruesa) {
        TextView v = new TextView(this);
        v.setText(s); v.setTextSize(n * tam); v.setTextColor(Color.BLACK);
        if (gruesa) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private GradientDrawable fondo(int color, boolean borde) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(10));
        if (borde) g.setStroke(dp(1), 0xFF5E5E5E);
        return g;
    }

    private TextView boton(String s, int color, Runnable r) {
        TextView v = t(s, 16, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(12), dp(11), dp(12), dp(11));
        v.setBackground(fondo(color, true));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private void agregar(LinearLayout l, View v, int arriba) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(arriba);
        l.addView(v, p);
    }

    private void cabeza(String titulo) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(6), dp(4), dp(6), dp(4));
        TextView izq = t(pantalla.equals("inicio") ? "☰" : "‹", 26, true);
        izq.setPadding(dp(12), dp(4), dp(16), dp(4));
        izq.setContentDescription(pantalla.equals("inicio") ? "Menú" : "Volver");
        izq.setOnClickListener(v -> { if (pantalla.equals("inicio")) menu(v); else mostrar("inicio"); });
        f.addView(izq);
        TextView m = t(titulo, 18, true);
        m.setMaxLines(1);
        f.addView(m, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView x = t("✕", 22, true);
        x.setPadding(dp(16), dp(6), dp(12), dp(6));
        x.setContentDescription("Cerrar");
        x.setOnClickListener(v -> finishAndRemoveTask());
        f.addView(x);
        raiz.addView(f);
        View r = new View(this);
        r.setBackgroundColor(0xFFB3B3B3);
        raiz.addView(r, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void menu(View v) {
        PopupMenu p = new PopupMenu(this, v);
        String[] o = {"🔒 Nunca se cierran", "🕘 Antes del bloqueo", "🔍 Tamaño de letra", "🔑 Permisos", "❓ Ayuda"};
        for (int i = 0; i < o.length; i++) p.getMenu().add(0, i, i, o[i]);
        p.setOnMenuItemClickListener(i -> {
            switch (i.getItemId()) {
                case 0: mostrar("nunca"); break;
                case 1: mostrar("antes"); break;
                case 2: tamano(); break;
                case 3: permisos(); break;
                default: mostrar("ayuda");
            }
            return true;
        });
        p.show();
    }

    private void tamano() {
        int[] n = {85, 100, 115, 130, 150};
        String[] s = {"85 %", "100 %", "115 %", "130 %", "150 %"};
        new AlertDialog.Builder(this).setTitle("Tamaño de letra").setItems(s, (d, w) -> {
            Freno.prefs(this).edit().putInt("tam", n[w]).apply(); tam = n[w] / 100f; mostrar(pantalla);
        }).show();
    }

    private void permisos() {
        new AlertDialog.Builder(this).setTitle("Permisos de ChpFreno")
                .setMessage((Freno.listo() ? "✔" : "✘") + " Accesibilidad de ChpBotón: para tocar «Forzar cierre» por usted.\n\n"
                        + (Freno.hayUso(this) ? "✔" : "✘") + " Acceso de uso: para saber qué apps ha abierto.")
                .setPositiveButton("Accesibilidad", (d, w) -> abrir(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                .setNeutralButton("Acceso de uso", (d, w) -> abrir(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                .setNegativeButton("Cerrar", null).show();
    }

    private void abrir(String a) {
        try { startActivity(new Intent(a)); } catch (Exception e) { Toast.makeText(this, "No se pudo abrir ese ajuste", Toast.LENGTH_LONG).show(); }
    }

    // ---------------- Pantallas ----------------

    private void mostrar(String cual) {
        if (dic != null) dic.parar();
        pantalla = cual;
        raiz.removeAllViews();
        buscador = null;
        switch (cual) {
            case "pausar": pausar(); return;
            case "cerrar": cerrar(); return;
            case "nunca": nunca(); return;
            case "antes": antes(); return;
            case "ayuda": ayuda(); return;
            default: inicio();
        }
    }

    private LinearLayout deslizable() {
        cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        cuerpo.setPadding(dp(10), dp(6), dp(10), dp(10));
        ScrollView sv = new ScrollView(this);
        sv.addView(cuerpo);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return cuerpo;
    }

    private View tarjeta(String titulo, String detalle, int color, Runnable r) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(12), dp(14), dp(12));
        l.setBackground(fondo(color, true));
        l.addView(t(titulo, 18, true));
        l.addView(t(detalle, 15, false));
        l.setOnClickListener(v -> r.run());
        return l;
    }

    private void inicio() {
        cabeza("ChpFreno v" + Freno.VERSION);
        LinearLayout l = deslizable();
        if (!Freno.listo()) agregar(l, tarjeta("⚠ ChpBotón está dormido", "Sin él, ChpFreno no puede cerrar nada. Toque aquí, busque ChpBotón y préndalo.", 0xFFFFF3C4,
                () -> abrir(Settings.ACTION_ACCESSIBILITY_SETTINGS)), 6);
        if (!Freno.resultado.isEmpty()) {
            TextView r = t(Freno.resultado, 16, true);
            r.setPadding(dp(14), dp(10), dp(14), dp(10));
            r.setBackground(fondo(0xFFE6F1FB, false));
            agregar(l, r, 6);
        }
        agregar(l, tarjeta("✋ Cerrar todo", "Cierra las apps abiertas, una por una", ROJO_CLARO, () -> mostrar("cerrar")), 8);
        agregar(l, tarjeta("⏸ Pausar apps", "WhatsApp o la que usted escoja", VERDE_CLARO, () -> mostrar("pausar")), 8);
        Map<String, Long> p = Freno.pausas(this);
        for (Freno.App a : todas) if (p.containsKey(a.clave)) {
            LinearLayout f = new LinearLayout(this);
            f.setGravity(Gravity.CENTER_VERTICAL);
            f.setPadding(dp(14), dp(6), dp(4), dp(6));
            long h = p.get(a.clave);
            f.addView(t("⏸ " + a.nombre + (Boolean.FALSE.equals(Freno.frenada(this, a)) ? ": se despertó" : h == 0 ? ": hasta que usted diga" : ": hasta las " + hora(h)), 16, true), new LinearLayout.LayoutParams(0, -2, 1f));
            f.addView(boton("Reanudar", VERDE, () -> { Freno.resultado = ""; Freno.reanudar(this, a); }));
            agregar(l, f, 6);
        }
        agregar(l, tarjeta("🔒 Nunca se cierran", "Teléfono, alarmas, teclado, Alex y las que usted agregue", Color.WHITE, () -> mostrar("nunca")), 8);
        agregar(l, tarjeta("🕘 Antes del bloqueo", "Qué apps usaba antes de reiniciar el celular", Color.WHITE, () -> mostrar("antes")), 8);
        // aquí mismo, las últimas antes del último reinicio
        LinearLayout ult = new LinearLayout(this);
        ult.setOrientation(LinearLayout.VERTICAL);
        ult.setPadding(dp(14), 0, dp(4), 0);
        agregar(l, ult, 4);
        if (Freno.hayUso(this)) new Thread(() -> {
            List<Freno.Reinicio> rs = Freno.reinicios(this);
            runOnUiThread(() -> {
                if (isFinishing() || !pantalla.equals("inicio")) return;
                ult.removeAllViews();
                for (Freno.Reinicio r : rs) {
                    if (r.cuando == 0 || r.antes.isEmpty()) continue;
                    ult.addView(t("El último reinicio: " + new SimpleDateFormat("EEEE d, h:mm a", new Locale("es", "CO")).format(new Date(r.cuando)), 15, true));
                    for (int i = 0; i < Math.min(4, r.antes.size()); i++)
                        ult.addView(t(hora((Long) r.antes.get(i)[1]) + "   " + r.antes.get(i)[0], 15, false));
                    break;
                }
            });
        }).start();
    }

    private static String hora(long t) { return new SimpleDateFormat("h:mm a", new Locale("es", "CO")).format(new Date(t)); }

    private interface Pintor { void con(String texto); }

    private void lupa(Pintor p) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(14), 0, dp(6), 0);
        f.addView(t("🔎", 16, false));
        buscador = new EditText(this);
        buscador.setHint("Buscar");
        buscador.setTextColor(Color.BLACK);
        buscador.setHintTextColor(0xFF5E5E5E);
        buscador.setTextSize(16 * tam);
        buscador.setSingleLine(true);
        buscador.setBackground(null);
        buscador.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { p.con(InicioActivity.entenderBusqueda(Freno.plano(s.toString()))); }
            @Override public void afterTextChanged(Editable s) {}
        });
        f.addView(buscador, new LinearLayout.LayoutParams(0, dp(46), 1f));
        mic = t("🎤", 18, false);
        mic.setPadding(dp(12), dp(8), dp(12), dp(8));
        mic.setContentDescription("Dictar");
        mic.setOnClickListener(v -> dictar());
        f.addView(mic);
        raiz.addView(f);
    }

    private void dictar() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7); return;
        }
        if (dic == null) dic = new Dictado(this, new Dictado.Oyente() {
            @Override public void parcial(String s) { if (buscador != null) buscador.setText(s); }
            @Override public void frase(String s) { if (buscador != null) buscador.setText(s.replaceAll("\\.$", "")); dic.parar(); }
            @Override public void estado(boolean o, String n) { if (mic != null) mic.setBackground(o ? fondo(0xFF7CB342, false) : null); }
            @Override public void faltaEspanol() { Toast.makeText(FrenoActivity.this, "Sin internet no puedo oír. Escríbalo.", Toast.LENGTH_LONG).show(); }
        });
        if (dic.oyendo()) dic.parar(); else dic.empezar();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { if (c == 7 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) dictar(); }

    private View renglon(Freno.App a, String derecha, int color, Runnable r) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(8), dp(7), dp(10), dp(7));
        f.setBackgroundColor(color);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(a.icono);
        f.addView(iv, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView n = t(a.nombre, 16, color != Color.WHITE);
        n.setPadding(dp(12), 0, dp(6), 0);
        f.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        f.addView(t(derecha, 15, true));
        if (r != null) f.setOnClickListener(v -> r.run());
        return f;
    }

    private void pausar() {
        cabeza("Pausar apps");
        String[] filtro = {""};
        TextView[] ok = new TextView[1];
        Runnable[] pintar = new Runnable[1];
        lupa(q -> { filtro[0] = q; pintar[0].run(); });
        LinearLayout l = deslizable();
        Set<String> no = Freno.intocables(this);
        Map<String, Long> enPausa = Freno.pausas(this);
        List<Freno.App> puedo = new ArrayList<>();
        for (Freno.App a : todas) if (!no.contains(a.paquete)) puedo.add(a);
        // lo marcado al abrir va de primero; mientras toca, nada cambia de puesto
        Set<String> alAbrir = new HashSet<>(marcadas);
        // primero los WhatsApp (1 y 2 juntos), luego lo que marcó la vez pasada
        puedo.sort((x, y) -> Integer.compare(x.paquete.startsWith("com.whatsapp") ? 0 : alAbrir.contains(x.clave) ? 1 : 2,
                y.paquete.startsWith("com.whatsapp") ? 0 : alAbrir.contains(y.clave) ? 1 : 2));
        pintar[0] = () -> {
            l.removeAllViews();
            int n = 0;
            for (Freno.App a : puedo) {
                boolean si = marcadas.contains(a.clave);
                if (si) n++;
                if (!filtro[0].isEmpty() && !Freno.plano(a.nombre).contains(filtro[0])) continue;
                l.addView(renglon(a, enPausa.containsKey(a.clave) ? "En pausa" : si ? "✔ Pausar" : "☐", si ? VERDE_CLARO : Color.WHITE, () -> {
                    if (!marcadas.remove(a.clave)) marcadas.add(a.clave);
                    pintar[0].run();
                }));
            }
            if (todas.isEmpty()) l.addView(t("Leyendo las apps…", 16, false));
            if (ok[0] != null) ok[0].setText(n == 0 ? "Escoja una app" : "⏸ Pausar " + n + (n == 1 ? " app" : " apps"));
        };
        LinearLayout tiempos = new LinearLayout(this);
        tiempos.setPadding(dp(8), dp(6), dp(8), 0);
        tiempos.setBaselineAligned(false);
        Runnable[] pt = new Runnable[1];
        pt[0] = () -> {
            tiempos.removeAllViews();
            int[] m = {30, 60, 0}; String[] s = {"30 min", "1 hora", "Hasta que\nyo diga"};
            for (int i = 0; i < 3; i++) {
                int k = m[i];
                TextView b = boton(s[i], tiempo == k ? VERDE : Color.WHITE, () -> { tiempo = k; Freno.prefs(this).edit().putInt("tiempo", k).apply(); pt[0].run(); });
                b.setTextSize(14 * tam);
                b.setIncludeFontPadding(false);
                b.setPadding(dp(4), dp(4), dp(4), dp(4));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Math.max(dp(46), (int) (dp(46) * tam)), 1f);
                p.setMargins(dp(3), 0, dp(3), 0);
                tiempos.addView(b, p);
            }
        };
        pt[0].run();
        raiz.addView(tiempos);
        ok[0] = boton("", VERDE, () -> {
            List<Freno.App> v = new ArrayList<>();
            for (Freno.App a : puedo) if (marcadas.contains(a.clave)) v.add(a);
            if (v.isEmpty()) { Toast.makeText(this, "Toque la app que quiere pausar", Toast.LENGTH_SHORT).show(); return; }
            Set<String> g = new HashSet<>();
            for (Freno.App a : v) g.add(a.clave);
            Freno.prefs(this).edit().putStringSet("ultimas", g).apply();
            trabajar(v, true, tiempo == 0 ? 0 : System.currentTimeMillis() + tiempo * 60_000L);
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(10), dp(8), dp(10), dp(8));
        raiz.addView(ok[0], p);
        pintar[0].run();
    }

    private void trabajar(List<Freno.App> l, boolean pausa, long hasta) {
        if (!Freno.listo()) { permisos(); return; }
        if (Freno.trabajando) return;
        Freno.frenar(l, pausa, hasta, true);
    }

    private void cerrar() {
        cabeza("Cerrar todo");
        LinearLayout l = deslizable();
        if (!Freno.hayUso(this)) {
            agregar(l, t("Para saber cuáles apps están abiertas, el celular pide un permiso, una sola vez:", 16, false), 8);
            agregar(l, t("1. Toque el botón verde.\n2. Busque ChpBotón.\n3. Préndalo.\n4. Vuelva aquí.", 16, true), 8);
            agregar(l, boton("🔑 Dar el permiso", VERDE, () -> abrir(Settings.ACTION_USAGE_ACCESS_SETTINGS)), 12);
            return;
        }
        l.addView(t("Buscando las apps abiertas…", 16, false));
        new Thread(() -> {
            List<Freno.App> ab = Freno.abiertas(this);
            runOnUiThread(() -> {
                if (isFinishing() || !pantalla.equals("cerrar")) return;
                cerrar.clear();
                for (Freno.App a : ab) cerrar.add(a.clave);
                TextView ok = boton("", 0xFFF09595, () -> {
                    List<Freno.App> v = new ArrayList<>();
                    for (Freno.App a : ab) if (cerrar.contains(a.clave)) v.add(a);
                    if (!v.isEmpty()) trabajar(v, false, 0);
                });
                Runnable[] pin = new Runnable[1];
                pin[0] = () -> {
                    l.removeAllViews();
                    if (ab.isEmpty()) { l.addView(t("✔ No hay apps para cerrar.", 17, true)); ok.setVisibility(View.GONE); return; }
                    l.addView(t("Guarde primero lo que tenga sin terminar. Quite el ✔ a la que no quiera cerrar.", 15, false));
                    for (Freno.App a : ab) l.addView(renglon(a, cerrar.contains(a.clave) ? "✔" : "☐", cerrar.contains(a.clave) ? ROJO_CLARO : Color.WHITE, () -> {
                        if (!cerrar.remove(a.clave)) cerrar.add(a.clave);
                        pin[0].run();
                    }));
                    ok.setText(cerrar.isEmpty() ? "Escoja una app" : "✋ Cerrar " + cerrar.size() + (cerrar.size() == 1 ? " app" : " apps"));
                };
                pin[0].run();
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
                p.setMargins(dp(10), dp(8), dp(10), dp(8));
                raiz.addView(ok, p);
            });
        }).start();
    }

    private void nunca() {
        cabeza("Nunca se cierran");
        String[] filtro = {""};
        Runnable[] pin = new Runnable[1];
        lupa(q -> { filtro[0] = q; pin[0].run(); });
        LinearLayout l = deslizable();
        Set<String> no = Freno.intocables(this);
        Set<String> antes = new HashSet<>();
        for (Freno.App a : todas) if (Freno.protegida(this, a, no)) antes.add(a.clave);
        List<Freno.App> orden = new ArrayList<>(todas);
        orden.sort((x, y) -> Boolean.compare(antes.contains(y.clave), antes.contains(x.clave)));
        pin[0] = () -> {
            l.removeAllViews();
            l.addView(t("«Cerrar todo» no toca las que tienen candado. Toque una para ponerlo o quitarlo.", 15, false));
            for (Freno.App a : orden) {
                if (!filtro[0].isEmpty() && !Freno.plano(a.nombre).contains(filtro[0])) continue;
                boolean fija = no.contains(a.paquete), si = Freno.protegida(this, a, no);
                l.addView(renglon(a, fija ? "🔒 Siempre" : si ? "🔒" : "☐", si ? VERDE_CLARO : Color.WHITE, () -> {
                    if (fija) { Toast.makeText(this, "Esta es del corazón del celular: no se puede quitar", Toast.LENGTH_LONG).show(); return; }
                    Freno.proteger(this, a.clave, !si);
                    pin[0].run();
                }));
            }
        };
        pin[0].run();
    }

    private void antes() {
        cabeza("Antes del bloqueo");
        LinearLayout l = deslizable();
        if (!Freno.hayUso(this)) {
            agregar(l, t("Falta un permiso para ver qué apps ha usado: busque ChpBotón y préndalo.", 16, false), 8);
            agregar(l, boton("🔑 Dar el permiso", VERDE, () -> abrir(Settings.ACTION_USAGE_ACCESS_SETTINGS)), 12);
            return;
        }
        l.addView(t("Buscando…", 16, false));
        new Thread(() -> {
            List<Freno.Reinicio> rs = Freno.reinicios(this);
            runOnUiThread(() -> {
                if (isFinishing() || !pantalla.equals("antes")) return;
                l.removeAllViews();
                l.addView(t("La de arriba es la última que usó. No siempre es la culpable, pero por ahí se empieza.", 15, false));
                SimpleDateFormat d = new SimpleDateFormat("EEEE d, h:mm a", new Locale("es", "CO"));
                for (Freno.Reinicio r : rs) {
                    if (r.antes.isEmpty()) continue;
                    TextView c = t(r.cuando == 0 ? "Ahora" : "🔄 Se prendió el " + d.format(new Date(r.cuando)), 17, true);
                    c.setPadding(dp(8), dp(6), dp(8), dp(6));
                    c.setBackground(fondo(r.cuando == 0 ? 0xFFEFEFEF : ROJO_CLARO, false));
                    agregar(l, c, 12);
                    for (Object[] o : r.antes) {
                        TextView x = t(hora((Long) o[1]) + "   " + o[0], 16, false);
                        x.setPadding(dp(8), dp(5), 0, dp(5));
                        l.addView(x);
                    }
                }
                if (rs.size() <= 1) agregar(l, t("El celular no tiene guardado ningún reinicio de los últimos días.", 15, false), 12);
            });
        }).start();
    }

    private void ayuda() {
        cabeza("Ayuda");
        LinearLayout l = deslizable();
        String[][] a = {
                {"✋ Cerrar todo", "Abre la información de cada app y toca «Forzar cierre» por usted. Verá pasar las páginas: es normal. Con PARAR se detiene."},
                {"⏸ Pausar apps", "Mientras está en pausa, la app normalmente no recibe mensajes ni llamadas. No se pierden: entran cuando vuelve a funcionar."},
                {"⏰ Cuando se acaba el tiempo", "A WhatsApp 1 lo despierto solo, si el celular me deja. Con las demás sale un aviso y usted toca «Abrirla»."},
                {"Si la abre antes", "Le pregunto si la freno otra vez o la dejo."},
                {"🔒 Nunca se cierran", "Alarmas, teléfono, teclado, Alex y WhatsApp vienen con candado para «Cerrar todo». Usted puede cambiarlo."},
                {"Si el celular se congela del todo", "Ninguna app responde, tampoco esta. Deje oprimido el botón de encendido de 10 a 20 segundos."},
                {"Batería", "ChpFreno no trabaja mientras no lo use. Cerrar todo a cada rato gasta más batería, no menos."}};
        for (String[] x : a) { agregar(l, t(x[0], 17, true), 12); l.addView(t(x[1], 16, false)); }
        agregar(l, t("ChpFreno v" + Freno.VERSION + " · viene dentro de ChpBotón v" + Util.version(this), 14, false), 16);
    }
}
