package co.jose.miinventor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * v8.9 · Los íconos de ChpWork en el celular (una sola app, un solo corazón).
 * Cada ícono es una puerta: abre directo su sección y vive en su propia tarea,
 * así cada uno queda abierto aparte, como una app suelta.
 */
public class Iconos {

    static final String EXTRA = "chp.seccion";

    /** Puerta común: abre ChpWork en la sección y se quita del medio. */
    public static class Puerta extends Activity {
        String seccion() { return ""; }

        @Override
        protected void onCreate(Bundle b) {
            super.onCreate(b);
            Intent i = new Intent(this, InventorActivity.class);
            i.putExtra(EXTRA, seccion());
            startActivity(i);
            overridePendingTransition(0, 0);
            finish();
        }
    }

    public static class Profile extends Puerta { @Override String seccion() { return "profile"; } }
    public static class Sheet extends Puerta { @Override String seccion() { return "sheet"; } }
    public static class Alucobond extends Puerta { @Override String seccion() { return "alucobond"; } }
    public static class Wood extends Puerta { @Override String seccion() { return "wood"; } }
    public static class Cabinet extends Puerta { @Override String seccion() { return "cabinet"; } }
    public static class House extends Puerta { @Override String seccion() { return "house"; } }
    public static class Roof extends Puerta { @Override String seccion() { return "roof"; } }
    public static class Pipe extends Puerta { @Override String seccion() { return "pipe"; } }
    public static class Assembly extends Puerta { @Override String seccion() { return "assembly"; } }
    public static class Cut extends Puerta { @Override String seccion() { return "cut"; } }
}
