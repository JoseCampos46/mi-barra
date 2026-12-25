package co.jose.mibarra;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Versión 67: cada app Chp tiene solo lo suyo. Si una pantalla pide abrir algo que vive en otra app
 * (ej. el Cuaderno desde la calculadora), aquí se manda a esa app; si no está instalada, se avisa.
 */
public class Puente extends Activity {
    @Override
    public void startActivityForResult(Intent i, int codigo, Bundle opciones) {
        Intent r = Ruta.resolver(this, i);
        if (r == null) return;
        if (r != i) { super.startActivityForResult(r, -1, opciones); return; }
        super.startActivityForResult(i, codigo, opciones);
    }
}
