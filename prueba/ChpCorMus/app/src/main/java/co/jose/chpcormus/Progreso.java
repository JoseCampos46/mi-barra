package co.jose.chpcormus;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** La pantalla mientras Alex escucha: los pasos con su chulito y la barra. */
public class Progreso extends LinearLayout {
    static final String[] PASOS = {"Leer la canción", "Oír el ritmo y las partes", "Separar la voz (IA)", "Leer las notas (IA)", "Acordes e instrumentos", "Guardar todo"};
    static final int[] DESDE = {0, 8, 12, 75, 90, 92};
    final TextView[] filas = new TextView[PASOS.length];
    final ProgressBar barra; final TextView detalle, titulo; public final Button cancelar;

    public Progreso(Activity a, String cancion) {
        super(a);
        setOrientation(VERTICAL); setBackgroundColor(Ui.FONDO); setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(a, 18); setPadding(p, p, p, p);
        titulo = Ui.texto(a, "🧠 Alex está escuchando\n" + cancion, 20, Ui.TEXTO, true);
        titulo.setGravity(Gravity.CENTER); addView(titulo);
        LinearLayout lista = new LinearLayout(a); lista.setOrientation(VERTICAL);
        lista.setBackground(Ui.fondo(Ui.PANEL, 14, a)); lista.setPadding(p, p / 2, p, p / 2);
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT); lp.topMargin = p;
        for (int i = 0; i < PASOS.length; i++) {
            filas[i] = Ui.texto(a, "○  " + PASOS[i], 16, Ui.GRIS, false); filas[i].setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5));
            lista.addView(filas[i]);
        }
        addView(lista, lp);
        barra = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal); barra.setMax(100);
        LayoutParams lb = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(a, 22)); lb.topMargin = p;
        addView(barra, lb);
        detalle = Ui.texto(a, "", 15, Ui.TEXTO, false); detalle.setGravity(Gravity.CENTER); addView(detalle);
        TextView nota = Ui.texto(a, "Deje la pantalla prendida. Se hace una sola vez por canción;\nla próxima vez abre de una en todas sus apps de música.", 13, Ui.GRIS, false);
        nota.setGravity(Gravity.CENTER); nota.setPadding(0, p / 2, 0, p / 2); addView(nota);
        cancelar = Ui.boton(a, "✋", "Cancelar", Ui.PANEL2); addView(cancelar);
    }

    public void ir(int pct, String que) {
        barra.setProgress(pct);
        detalle.setText(pct + " %  ·  " + que);
        for (int i = 0; i < PASOS.length; i++) {
            boolean hecho = i + 1 < PASOS.length ? pct >= DESDE[i + 1] : pct >= 100;
            boolean ahora = !hecho && pct >= DESDE[i];
            filas[i].setText((hecho ? "✅  " : ahora ? "⏳  " : "○  ") + PASOS[i]);
            filas[i].setTextColor(hecho ? Color.WHITE : ahora ? 0xFFFFC46B : Ui.GRIS);
        }
    }
}
