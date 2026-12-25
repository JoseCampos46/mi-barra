package co.jose.chpdiscoteca;

import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Las opciones nuevas de la v1.1: letra, velocidad, pedazo, timbre, volumen parejo, ¿qué ritmo es?, juntar cantantes y fijar arriba. */
class Extras {
    final MainActivity a;
    Extras(MainActivity a) { this.a = a; }

    static final int NEGRO = MainActivity.NEGRO, GRIS = MainActivity.GRIS, AZUL = MainActivity.AZUL, CELESTE = MainActivity.CELESTE, AMARILLO = MainActivity.AMARILLO, VERDE = MainActivity.VERDE;

    interface Texto { void con(String s); }

    // ================================================================ letra

    void letra() {
        if (MusicaService.actual() == null) { a.aviso("Primero ponga una canción"); return; }
        Dialog d = a.completo();
        LinearLayout l = a.col(); l.setBackgroundColor(0xFF111111);
        l.addView(a.cabeza(d, "Letra"));
        TextView t = a.texto("", 17, Color.WHITE, true); t.setGravity(Gravity.CENTER); t.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(4)); t.setMaxLines(2);
        l.addView(t);
        ScrollView s = new ScrollView(a); LinearLayout c = a.col(); c.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(60)); s.addView(c);
        l.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout f = a.fila(); f.setBackgroundColor(MainActivity.BARRA); f.setPadding(0, a.dp(4), 0, a.dp(6));
        final Cancion[] de = {null}; final List<Letras.Renglon> rs = new ArrayList<>(); final List<TextView> vs = new ArrayList<>(); final int[] va = {-1};
        final long[] toco = {0};
        s.setOnTouchListener((v, e) -> { toco[0] = System.currentTimeMillis(); return false; });
        Texto pintar = x -> {
            c.removeAllViews(); rs.clear(); vs.clear(); va[0] = -1;
            if (x.isEmpty()) { c.addView(a.centro(a.texto("No encontré la letra de esta canción.\n\nSi la tiene copiada, toque «Pegar».", 17, Color.WHITE, false))); return; }
            rs.addAll(Letras.renglones(x));
            for (Letras.Renglon r : rs) {
                TextView v = a.texto(r.t.isEmpty() ? " " : r.t, 19, r.ms < 0 ? Color.WHITE : 0xFFB5B5B5, false);
                v.setGravity(Gravity.CENTER); v.setPadding(0, a.dp(5), 0, a.dp(5));
                if (r.ms >= 0) v.setOnClickListener(q -> { if (MusicaService.yo != null) MusicaService.yo.ir(r.ms); toco[0] = 0; });
                c.addView(v); vs.add(v);
            }
            s.scrollTo(0, 0);
        };
        Runnable cargar = () -> {
            final Cancion x = MusicaService.actual();
            de[0] = x;
            if (x == null) return;
            t.setText(x.titulo + (x.artista.isEmpty() ? "" : "\n" + x.artista));
            c.removeAllViews(); rs.clear(); vs.clear();
            c.addView(a.centro(a.texto("Buscando la letra…", 17, Color.WHITE, false)));
            new Thread(() -> {
                String q = Letras.guardada(a, x), m = "";
                if (q.isEmpty()) try { q = Letras.buscar(a, x); } catch (Exception e) { m = "No hay internet para buscar la letra."; }
                final String k = q, no = m;
                a.ui.post(() -> { if (de[0] != x || !d.isShowing()) return; if (no.isEmpty()) pintar.con(k); else { c.removeAllViews(); c.addView(a.centro(a.texto(no, 17, Color.WHITE, false))); } });
            }).start();
        };
        a.uno(f, a.conNombre(R.drawable.ic_anterior, "Anterior", Color.WHITE, v -> { if (MusicaService.yo != null) MusicaService.yo.anterior(); }));
        LinearLayout pl = a.conNombre(R.drawable.ic_play, "Play", Color.WHITE, v -> a.play());
        a.uno(f, pl);
        a.uno(f, a.conNombre(R.drawable.ic_siguiente, "Siguiente", Color.WHITE, v -> a.sigue()));
        a.uno(f, a.conNombre(R.drawable.ic_letra, "Pegar", Color.WHITE, v -> {
            final Cancion x = de[0];
            if (x == null) return;
            EditText e = new EditText(a); e.setMinLines(6); e.setMaxLines(12); e.setGravity(Gravity.TOP); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            ClipboardManager cb = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            try { if (cb.hasPrimaryClip()) e.setText(cb.getPrimaryClip().getItemAt(0).coerceToText(a)); } catch (Exception ignored) { }
            new AlertDialog.Builder(a).setTitle("Letra de " + x.titulo).setView(e).setNegativeButton("Cancelar", null).setPositiveButton("Guardar", (q, w) -> { Letras.guardar(a, x, e.getText().toString()); if (de[0] == x) pintar.con(e.getText().toString().trim()); }).show();
        }));
        l.addView(f);
        final Runnable[] reloj = new Runnable[1];
        reloj[0] = () -> {
            if (!d.isShowing()) return;
            if (MusicaService.actual() != de[0]) cargar.run();
            ((ImageView) pl.getChildAt(0)).setImageResource(MusicaService.sonando ? R.drawable.ic_stop : R.drawable.ic_play); ((TextView) pl.getChildAt(1)).setText(MusicaService.sonando ? "Parar" : "Play");
            if (!rs.isEmpty() && rs.get(0).ms >= 0) {
                int p = MusicaService.ahora() + 250, k = -1;
                for (int i = 0; i < rs.size() && rs.get(i).ms <= p; i++) k = i;
                if (k != va[0]) {
                    if (va[0] >= 0 && va[0] < vs.size()) { vs.get(va[0]).setTextColor(0xFFB5B5B5); vs.get(va[0]).setTypeface(Typeface.DEFAULT); }
                    va[0] = k;
                    if (k >= 0) { TextView v = vs.get(k); v.setTextColor(Color.WHITE); v.setTypeface(Typeface.DEFAULT_BOLD); if (System.currentTimeMillis() - toco[0] > 4000) s.smoothScrollTo(0, Math.max(0, v.getTop() - s.getHeight() / 2)); }
                }
            }
            a.ui.postDelayed(reloj[0], 250);
        };
        d.setContentView(l); d.show();
        cargar.run(); reloj[0].run();
    }

    // ================================================================ velocidad, pedazo

    void velocidad() {
        final int[] v = {60, 70, 80, 90, 100, 110, 125, 150};
        String[] t = new String[v.length]; int ya = 4;
        for (int i = 0; i < v.length; i++) { t[i] = v[i] == 100 ? "Normal" : v[i] + " %" + (v[i] < 100 ? ", más lenta" : ", más rápida"); if (v[i] == MusicaService.rapidez) ya = i; }
        new AlertDialog.Builder(a).setTitle("Velocidad (no cambia el tono)").setSingleChoiceItems(t, ya, (d, i) -> { MusicaService.rapidez(v[i]); d.dismiss(); a.alCambiar(); }).show();
    }
    /** Tres toques: empieza, termina, soltar. */
    void pedazo() {
        if (MusicaService.actual() == null || !MusicaService.sonando && !MusicaService.pausada) { a.aviso("Primero ponga la canción"); return; }
        int p = MusicaService.ahora();
        if (MusicaService.pedB > 0) { MusicaService.pedA = MusicaService.pedB = -1; a.aviso("Listo: sigue normal"); }
        else if (MusicaService.pedA < 0) { MusicaService.pedA = p; a.aviso("Empieza en " + Cancion.tiempo(p) + ". Toque otra vez donde termina."); }
        else if (p - MusicaService.pedA < 1000) a.aviso("Déjela sonar un poco más y toque donde termina");
        else { MusicaService.pedB = p; a.aviso("Repite de " + Cancion.tiempo(MusicaService.pedA) + " a " + Cancion.tiempo(p) + ". Toque otra vez para soltarlo."); if (MusicaService.yo != null) MusicaService.yo.latir(); }
        a.alCambiar();
    }
    static String nombrePedazo() { return MusicaService.pedB > 0 ? "Soltar" : MusicaService.pedA >= 0 ? "Termina" : "Pedazo"; }

    // ================================================================ timbre

    Uri porPoner;
    void timbre(Cancion x) {
        Dialog d = a.completo();
        LinearLayout l = a.col(); l.setBackgroundColor(Color.WHITE);
        l.addView(a.cabeza(d, "Poner de timbre"));
        LinearLayout c = a.col(); c.setPadding(a.dp(16), a.dp(10), a.dp(16), a.dp(16));
        ScrollView sv = new ScrollView(a); sv.addView(c); l.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        c.addView(a.texto(x.titulo, 19, NEGRO, true)); c.addView(a.texto(x.quien(), 15, GRIS, false));
        final int[] v = {0, 30000}; int total = (int) x.duracion;
        if (MusicaService.actual() == x && MusicaService.pedB > 0) { v[0] = MusicaService.pedA; v[1] = Math.max(5000, Math.min(45000, MusicaService.pedB - MusicaService.pedA)); }
        else if (MusicaService.actual() == x) v[0] = Math.max(0, Math.min(total - 30000, MusicaService.ahora()));
        TextView e = a.texto("", 17, NEGRO, true), q = a.texto("", 17, NEGRO, true);
        SeekBar se = new SeekBar(a), sq = new SeekBar(a);
        se.setMax(Math.max(1, (total - 5000) / 500)); sq.setMax(40);
        Runnable ver = () -> { e.setText("Empieza en " + Cancion.tiempo(v[0])); q.setText("Dura " + v[1] / 1000 + " segundos"); };
        se.setProgress(v[0] / 500); sq.setProgress(v[1] / 1000 - 5); ver.run();
        final Runnable[] oir = new Runnable[1];
        SeekBar.OnSeekBarChangeListener k = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { if (!u) return; if (s == se) v[0] = p * 500; else v[1] = (p + 5) * 1000; ver.run(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { if (s == se && MusicaService.actual() == x && MusicaService.sonando) oir[0].run(); }
        };
        se.setOnSeekBarChangeListener(k); sq.setOnSeekBarChangeListener(k);
        c.addView(e, a.lp(-1, -2, 0, 18, 0, 0)); c.addView(se, a.lp(-1, a.dp(40), 0, 0, 0, 0));
        LinearLayout f = a.fila();
        for (int m : new int[]{-5000, -500, 500, 5000}) { TextView b = a.botonBorde((m > 0 ? "+" : "−") + (Math.abs(m) == 500 ? "½" : "5") + " seg"); b.setOnClickListener(w -> { v[0] = Math.max(0, Math.min(total - 5000, v[0] + m)); se.setProgress(v[0] / 500); ver.run(); }); f.addView(b, a.lp(0, -2, m == -5000 ? 0 : 6, 0, 0, 0, 1)); }
        c.addView(f);
        c.addView(q, a.lp(-1, -2, 0, 18, 0, 0)); c.addView(sq, a.lp(-1, a.dp(40), 0, 0, 0, 0));
        oir[0] = () -> { if (MusicaService.actual() != x || !MusicaService.sonando) { a.ponerLista(new ArrayList<>(java.util.Collections.singletonList(x)), 0, x.titulo); a.ui.postDelayed(() -> { if (MusicaService.yo != null) MusicaService.yo.ir(v[0]); }, 900); } else MusicaService.yo.ir(v[0]); };
        TextView o = a.botonBorde("Oír desde ahí"); o.setOnClickListener(w -> oir[0].run()); c.addView(o, a.lp(-1, -2, 0, 14, 0, 0));
        TextView g = a.boton("Dejarlo de timbre");
        g.setOnClickListener(w -> {
            g.setText("Haciendo el timbre…"); g.setEnabled(false);
            new Thread(() -> {
                Uri u = null; String m = "";
                try { u = Timbre.hacer(a.getApplicationContext(), x, v[0], Math.min(v[1], total - v[0])); } catch (Exception z) { m = z.getMessage() == null ? "Este celular no dejó hacer el timbre." : z.getMessage(); }
                final Uri h = u; final String no = m;
                a.ui.post(() -> { if (a.isFinishing()) return; if (h == null) { g.setText("Dejarlo de timbre"); g.setEnabled(true); a.dialogo("Timbre", no); return; } d.dismiss(); porPoner = h; ponerTimbre(true); });
            }).start();
        });
        c.addView(g, a.lp(-1, -2, 0, 10, 0, 0));
        c.addView(a.texto("La canción no se toca: se saca una copia del pedazo. También queda en Descargas/MiBarra/ChpDiscoteca/Timbres.", 14, GRIS, false), a.lp(-1, -2, 0, 12, 0, 0));
        d.setContentView(l); d.show();
    }
    void ponerTimbre(boolean pedir) {
        if (porPoner == null) return;
        if (Settings.System.canWrite(a)) {
            try { RingtoneManager.setActualDefaultRingtoneUri(a, RingtoneManager.TYPE_RINGTONE, porPoner); a.dialogo("Timbre", "Listo: así sonará cuando lo llamen."); } catch (Exception e) { a.dialogo("Timbre", "El timbre quedó guardado. Escójalo en Ajustes, Sonido, Tono de llamada."); }
            porPoner = null;
        } else if (pedir) new AlertDialog.Builder(a).setTitle("Falta un permiso").setMessage("El timbre ya está hecho. Para dejarlo puesto:\n\n1. Toque «Dar permiso».\n2. Prenda el botón de «Permitir modificar los ajustes».\n3. Vuelva a ChpDiscoteca.")
                .setNegativeButton("Después", (d, w) -> porPoner = null).setPositiveButton("Dar permiso", (d, w) -> { try { a.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.getPackageName()))); } catch (Exception e) { a.dialogo("Timbre", "El timbre quedó guardado. Escójalo en Ajustes, Sonido, Tono de llamada."); porPoner = null; } }).show();
    }

    // ================================================================ volumen parejo

    /** La parte de arriba de Ecualizar. */
    void volumen(LinearLayout t) {
        t.addView(a.titulo("Volumen parejo"));
        LinearLayout f = a.fila();
        LinearLayout q = a.col(); q.addView(a.texto("Todas suenan igual de duro", 16, NEGRO, false));
        TextView nota = a.texto("", 13, GRIS, false); q.addView(nota);
        f.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        TextView si = a.boton(""); f.addView(si, new LinearLayout.LayoutParams(a.dp(70), -2));
        t.addView(f);
        LinearLayout h = a.fila(); final TextView[] bs = new TextView[3]; String[] n = {"Suave", "Normal", "Duro"};
        Runnable ver = () -> {
            boolean p = Medidas.parejo(a);
            si.setText(p ? "SÍ" : "NO"); si.setBackground(a.fondo(p ? 0xFF3B6D11 : 0xFF6B6B6B, 8, 0));
            for (int i = 0; i < 3; i++) { boolean e = Datos.num(a, "duro", 1) == i; bs[i].setBackground(a.fondo(e ? CELESTE : Color.WHITE, 8, e ? AZUL : 0xFF878787)); bs[i].setTypeface(e ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); bs[i].setAlpha(p ? 1 : 0.45f); }
            Cancion x = MusicaService.actual(); Medidas.Una u = x == null ? null : Medidas.TODAS.get(x.ruta);
            nota.setText(!p ? "Cada disco suena como viene" : u == null ? "Mide cada disco una sola vez, sin tocarlo" : "A esta canción " + Medidas.decir(Medidas.ganancia(a, x)));
        };
        for (int i = 0; i < 3; i++) { final int k = i; bs[i] = a.texto(n[i], 15, NEGRO, false); bs[i].setGravity(Gravity.CENTER); bs[i].setPadding(0, a.dp(8), 0, a.dp(8)); bs[i].setOnClickListener(v -> { Datos.ponerNum(a, "duro", k); if (MusicaService.yo != null) MusicaService.yo.reajustar(); ver.run(); }); h.addView(bs[i], a.lp(0, -2, i == 0 ? 0 : 6, 0, 0, 0, 1)); }
        si.setOnClickListener(v -> { Datos.poner(a, "parejo", !Medidas.parejo(a)); if (MusicaService.yo != null) MusicaService.yo.reajustar(); ver.run(); });
        t.addView(h, a.lp(-1, -2, 0, 8, 0, 0));
        TextView todo = a.botonBorde("Medir todo"); t.addView(todo, a.lp(-1, -2, 0, 8, 0, 8));
        todo.setOnClickListener(v -> medirTodo());
        verVolumen = ver; ver.run();
    }
    Runnable verVolumen;

    void medirTodo() {
        LinearLayout l = a.col(); l.setPadding(a.dp(20), a.dp(6), a.dp(20), 0);
        TextView t = a.texto("", 17, NEGRO, true), q = a.texto("", 15, NEGRO, false);
        ProgressBar p = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        l.addView(t); l.addView(p, a.lp(-1, -2, 0, 10, 0, 10)); l.addView(q);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Medir todo").setView(l).setPositiveButton("Empezar", null).setNegativeButton("Cerrar", null).create();
        d.show();
        final int total = Biblioteca.todas.size();
        final Runnable[] r = new Runnable[1];
        r[0] = () -> {
            if (!d.isShowing()) return;
            int n = Medidas.cuantas(a, Biblioteca.todas);
            p.setMax(Math.max(1, total)); p.setProgress(n);
            t.setText(n + " de " + total);
            boolean va = MedirService.midiendo;
            q.setText(n >= total ? "Ya están todas medidas." : (MedirService.falta().isEmpty() ? "" : MedirService.falta() + ".\n\n") + "No hace falta para oír música: la app mide sola la que suena y las que siguen.\n\nSi las quiere todas listas, déjelo de noche con el celular cargando. Puede parar y seguir otro día; lo medido queda guardado.");
            d.getButton(AlertDialog.BUTTON_POSITIVE).setText(va ? "Parar" : "Empezar");
            d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(va || n < total);
            a.ui.postDelayed(r[0], 1000);
        };
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { if (MedirService.midiendo) a.startService(new Intent(a, MedirService.class).setAction(MedirService.PARAR)); else try { MedirService.empezar(a); } catch (Exception e) { a.aviso("El celular no dejó empezar. Intente otra vez."); } });
        r[0].run();
    }

    // ================================================================ ¿qué ritmo es?

    /** Oye las que están en duda, una por una, y propone. Solo cuando usted entra aquí. */
    void queRitmo() {
        final List<Cancion> l = a.dudosas();
        if (l.isEmpty()) { a.aviso("Todas las canciones ya tienen ritmo"); return; }
        Dialog d = a.completo();
        LinearLayout v = a.col(); v.setBackgroundColor(Color.WHITE);
        v.addView(a.cabeza(d, "¿Qué ritmo es?"));
        ScrollView sv = new ScrollView(a); LinearLayout c = a.col(); c.setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(14)); sv.addView(c); v.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        final int[] k = {0};
        final Runnable[] ir = new Runnable[1];
        Medidas.Seguir va = d::isShowing;
        ir[0] = () -> {
            if (!d.isShowing()) return;
            while (k[0] < l.size() && !l.get(k[0]).duda) k[0]++;
            c.removeAllViews();
            if (k[0] >= l.size()) { c.addView(a.centro(a.texto("Listo, no quedan más por revisar.", 18, NEGRO, true))); return; }
            final Cancion x = l.get(k[0]);
            c.addView(a.texto((k[0] + 1) + " de " + l.size(), 14, GRIS, false));
            c.addView(a.texto(x.titulo, 20, NEGRO, true)); c.addView(a.texto(x.quien(), 16, GRIS, false));
            TextView e = a.texto("Oyéndola…", 16, 0xFF412402, true); e.setBackground(a.fondo(AMARILLO, 8, 0)); e.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10));
            c.addView(e, a.lp(-1, -2, 0, 10, 0, 4));
            LinearLayout op = a.col(); c.addView(op);
            LinearLayout f = a.fila();
            TextView o = a.botonBorde("Oír"), s = a.botonBorde("Saltar");
            o.setOnClickListener(w -> { if (MusicaService.actual() == x && MusicaService.sonando) a.play(); else a.ponerLista(new ArrayList<>(java.util.Collections.singletonList(x)), 0, x.titulo); a.ui.postDelayed(() -> o.setText(MusicaService.actual() == x && MusicaService.sonando ? "Parar" : "Oír"), 400); });
            s.setOnClickListener(w -> { k[0]++; ir[0].run(); });
            f.addView(o, a.lp(0, -2, 0, 0, 8, 0, 1)); f.addView(s, a.lp(0, -2, 0, 0, 0, 0, 1)); c.addView(f, a.lp(-1, -2, 0, 14, 0, 0));
            new Thread(() -> {
                Medidas.Una u = Medidas.medir(a.getApplicationContext(), x, va);
                float[] g = u == null ? null : u.golpe;
                List<String> p = Golpe.proponer(x, g, Biblioteca.todas, Medidas.GOLPES);
                a.ui.post(() -> {
                    if (!d.isShowing() || k[0] >= l.size() || l.get(k[0]) != x) return;
                    e.setText(g == null ? "No la pude oír bien. Puede ser:" : "La app la oyó y cree que es:");
                    for (int i = 0; i <= Math.min(2, p.size()); i++) {
                        final boolean otro = i == Math.min(2, p.size());
                        final String r = otro ? "Otro ritmo" : p.get(i);
                        LinearLayout q = a.fila(); q.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10)); q.setBackground(a.fondo(i == 0 ? CELESTE : Color.WHITE, 8, i == 0 ? AZUL : 0xFF878787));
                        TextView n = a.texto("" + (i + 1), 22, NEGRO, true); q.addView(n, new LinearLayout.LayoutParams(a.dp(34), -2));
                        LinearLayout z = a.col(); z.addView(a.texto(r, 18, NEGRO, true)); z.addView(a.texto(otro ? "lo escojo yo" : i == 0 ? g == null ? "por las demás de esa carpeta" : Golpe.decir(g) : "también puede ser", 14, GRIS, false)); q.addView(z);
                        q.setOnClickListener(w -> { if (otro) escogerRitmo("Ritmo de " + x.titulo, y -> quedo(x, y, () -> { k[0]++; ir[0].run(); })); else quedo(x, r, () -> { k[0]++; ir[0].run(); }); });
                        op.addView(q, a.lp(-1, -2, 0, 8, 0, 0));
                    }
                });
                // va adelantando la que sigue
                if (k[0] + 1 < l.size() && va.si()) Medidas.medir(a.getApplicationContext(), l.get(k[0] + 1), va);
            }).start();
        };
        d.setOnDismissListener(x -> a.pintar());
        d.setContentView(v); d.show();
        ir[0].run();
    }
    void escogerRitmo(String t, Texto con) { new AlertDialog.Builder(a).setTitle(t).setItems(Ritmos.TODOS, (d, i) -> con.con(Ritmos.TODOS[i])).setNegativeButton("Cancelar", null).show(); }

    void quedo(Cancion x, String ritmo, Runnable despues) {
        Biblioteca.corregir(a, x, ritmo, null, 0, false);
        Biblioteca.guardarArreglos(a);
        otras(x, despues);
    }
    /** «Tiene 34 más de Vicente Fernández»: 1 todas, 2 solo esta. */
    void otras(Cancion x, Runnable despues) {
        int n = 0;
        if (!x.artista.isEmpty()) for (Cancion c : Biblioteca.todas) if (c != x && c.artista.equals(x.artista) && (!c.ritmo.equals(x.ritmo) || c.duda)) n++;
        if (n == 0 || x.ritmo.isEmpty()) { despues.run(); return; }
        final int cu = n;
        LinearLayout l = a.col(); l.setPadding(a.dp(20), a.dp(4), a.dp(20), a.dp(10));
        l.addView(a.texto("Tiene " + n + " más de " + x.artista + " en otro ritmo o en duda.", 16, NEGRO, false));
        final AlertDialog[] d = new AlertDialog[1];
        String[] t = {n == 1 ? "1.  Cambiar la otra también" : "1.  Cambiar las " + n + " también", "2.  Solo esta"};
        for (int i = 0; i < 2; i++) {
            final int k = i;
            TextView b = a.texto(t[i], 18, NEGRO, true); b.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12)); b.setBackground(a.fondo(i == 0 ? CELESTE : Color.WHITE, 8, i == 0 ? AZUL : 0xFF878787));
            b.setOnClickListener(v -> {
                d[0].setOnDismissListener(null); d[0].dismiss();
                if (k == 1) { despues.run(); return; }
                trabajo("Acomodando…", () -> { Biblioteca.ensenar(a, x.artista, x.ritmo, null); Biblioteca.reorganizar(a); }, () -> { a.aviso("Quedaron " + (cu + 1) + " en " + x.ritmo + ". Los discos nuevos de " + x.artista + " entran ahí directo."); despues.run(); });
            });
            l.addView(b, a.lp(-1, -2, 0, 10, 0, 0));
        }
        d[0] = new AlertDialog.Builder(a).setTitle("✔ Quedó en " + x.ritmo).setView(l).create();
        d[0].setOnDismissListener(q -> despues.run());
        d[0].show();
    }
    /** Algo que se demora un momento, sin trabar la pantalla. */
    void trabajo(String t, Runnable que, Runnable luego) {
        LinearLayout l = a.fila(); l.setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(16)); l.addView(new ProgressBar(a)); TextView v = a.texto(t, 17, NEGRO, false); v.setPadding(a.dp(14), 0, 0, 0); l.addView(v);
        AlertDialog d = new AlertDialog.Builder(a).setView(l).setCancelable(false).create(); d.show();
        new Thread(() -> { try { que.run(); } catch (Throwable ignored) { } a.ui.post(() -> { if (a.isFinishing()) return; d.dismiss(); luego.run(); }); }).start();
    }

    // ================================================================ cantantes

    void agregarCantante() {
        LinearLayout l = a.col(); l.setPadding(a.dp(20), a.dp(4), a.dp(20), 0);
        EditText e = a.caja(""); e.setHint("Nombre del cantante"); l.addView(e);
        new AlertDialog.Builder(a).setTitle("Agregar un cantante").setView(l).setNegativeButton("Cancelar", null).setPositiveButton("Escoger ritmo", (d, w) -> {
            String n = Nombres.nombreBonito(e.getText().toString().trim());
            if (n.length() < 2) { a.aviso("Escriba el nombre"); return; }
            escogerRitmo(n + " canta…", r -> ensenar(n, r));
        }).show();
    }
    void ensenar(String n, String r) { trabajo("Acomodando…", () -> { Biblioteca.ensenar(a, n, r, null); Biblioteca.reorganizar(a); }, () -> { a.pintar(); int k = 0; for (Cancion c : Biblioteca.todas) if (c.artista.equals(n)) k++; a.aviso(n + " quedó en " + r + (k > 0 ? ": " + MusicaService.cuantas(k) : "")); }); }

    void juntar() {
        List<List<String>> g = Biblioteca.repetidos();
        if (g.isEmpty()) { a.aviso("No hay nombres repetidos"); a.pintar(); return; }
        final List<String> l = g.get(0).size() > 8 ? g.get(0).subList(0, 8) : g.get(0);
        LinearLayout v = a.col(); v.setPadding(a.dp(20), a.dp(4), a.dp(20), a.dp(12));
        final List<CheckBox> cs = new ArrayList<>();
        for (String s : l) { int n = 0; for (Cancion c : Biblioteca.todas) if (c.artista.equals(s)) n++; CheckBox c = new CheckBox(a); c.setText(s + "\n" + MusicaService.cuantas(n)); c.setTextSize(16 * a.escala()); c.setTextColor(NEGRO); c.setChecked(true); cs.add(c); v.addView(c); }
        TextView si = a.boton("Juntar en " + l.get(0)), no = a.botonBorde("No son el mismo"), de = a.botonBorde("Después");
        v.addView(si, a.lp(-1, -2, 0, 12, 0, 0)); v.addView(no, a.lp(-1, -2, 0, 8, 0, 0)); v.addView(de, a.lp(-1, -2, 0, 8, 0, 0));
        ScrollView sv = new ScrollView(a); sv.addView(v);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(l.size() + " nombres, ¿un cantante?").setView(sv).create();
        Runnable otro = () -> { if (!Biblioteca.repetidos().isEmpty()) juntar(); else a.pintar(); };
        si.setOnClickListener(w -> {
            d.dismiss();
            List<String> o = new ArrayList<>(); for (int i = 1; i < l.size(); i++) if (cs.get(i).isChecked()) o.add(l.get(i));
            if (o.isEmpty() || !cs.get(0).isChecked()) { Datos.noEs(a, l.get(0)); otro.run(); return; }
            if (o.size() < l.size() - 1) Datos.noEs(a, l.get(0));
            trabajo("Juntando…", () -> { Biblioteca.juntar(a, o, l.get(0)); Biblioteca.reorganizar(a); }, () -> { a.pintar(); otro.run(); });
        });
        no.setOnClickListener(w -> { d.dismiss(); Datos.noEs(a, l.get(0)); otro.run(); });
        de.setOnClickListener(w -> { d.dismiss(); a.pintar(); });
        d.show();
    }

    // ================================================================ fijar arriba

    static List<String> fijados(Context c) { List<String> l = new ArrayList<>(); try { JSONArray j = new JSONArray(Datos.leer(c, "fijados")); for (int i = 0; i < j.length(); i++) l.add(j.getString(i)); } catch (Exception ignored) { } return l; }
    boolean fijo(String tipo, String v) { return fijados(a).contains(tipo + "|" + v); }
    void fijar(String tipo, String v) {
        List<String> l = fijados(a); String k = tipo + "|" + v;
        boolean ya = l.remove(k);
        if (!ya) l.add(0, k);
        Datos.guardar(a, "fijados", new JSONArray(l).toString());
        a.aviso(ya ? "Ya no está fijo arriba" : "Quedó fijo arriba");
        a.pintar();
    }

    // ================================================================ botones en la pantalla del celular

    void enPantalla() {
        AppWidgetManager m = AppWidgetManager.getInstance(a);
        if (Build.VERSION.SDK_INT >= 26 && m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(a, Widget.class), null, null)) return;
        a.dialogo("Botones en la pantalla", "1. Deje oprimido un espacio vacío de la pantalla de inicio.\n2. Toque «Widgets» (así se llaman en el celular).\n3. Busque ChpDiscoteca.\n4. Arrástrelo a la pantalla.");
    }
}
