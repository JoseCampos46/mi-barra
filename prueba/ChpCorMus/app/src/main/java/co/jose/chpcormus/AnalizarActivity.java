package co.jose.chpcormus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;

import java.io.File;

/** La llaman las otras apps (ChpViento, ChpRemix...): "Alex, escucha esta canción".
 *  Si ya la escuchó, devuelve la carpeta de una vez. */
public class AnalizarActivity extends Activity {
    Trabajo trabajo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.cargarEscala(this);
        String ruta = getIntent().getStringExtra("ruta");
        if (ruta == null || !new File(ruta).exists()) { setResult(RESULT_CANCELED); finish(); return; }
        if (Biblioteca.lista(ruta)) { volver(Biblioteca.carpetaDe(ruta)); return; }
        Progreso pv = new Progreso(this, Biblioteca.nombreDe(ruta));
        setContentView(pv);
        Ui.pantallaEncendida(this, true);
        trabajo = new Trabajo();
        pv.cancelar.setOnClickListener(v -> trabajo.cancelar());
        trabajo.analizar(this, ruta, pv, (d, e) -> {
            Ui.pantallaEncendida(this, false);
            if (e != null) {
                new AlertDialog.Builder(this).setTitle("No se pudo").setMessage(e.getMessage())
                        .setPositiveButton("Volver", (x, y) -> { setResult(RESULT_CANCELED); finish(); }).setCancelable(false).show();
            } else volver(d);
        });
    }

    void volver(File d) {
        Intent r = new Intent(); r.putExtra("carpeta", d.getAbsolutePath());
        setResult(RESULT_OK, r); finish();
    }

    @Override public void onBackPressed() {
        new AlertDialog.Builder(this).setMessage("¿Detener a Alex? Lo que lleva se pierde.")
                .setPositiveButton("Detener", (x, y) -> { if (trabajo != null) trabajo.cancelar(); })
                .setNegativeButton("Seguir", null).show();
    }
}
