package co.jose.mibarra;

import android.app.Activity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;

/** Toda pantalla de ChpBar tiene arriba a la derecha: — minimizar y ✕ cerrar. */
public abstract class VentanaActivity extends Puente {
    private static final int MINIMIZAR = 901, CERRAR = 902, COMO = 903, VER = 904, ALEX = 905;

    /** v86: ChpNotas, ChpCompras, ChpEscribir y ChpCuentas devuelven su nombre y llevan ? Cómo se hace, Ver al y Alex. */
    protected String ayudanteId() { return null; }

    @Override
    public void setContentView(View v) {
        super.setContentView(v);
        if (ayudanteId() != null) Ayudante.instalar(this, ayudanteId());
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ayudanteId() != null) { Ayudante.alPausar(this); invalidateOptionsMenu(); }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && ayudanteId() != null) Ayudante.tocaron();
        return super.dispatchTouchEvent(e);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu m) {
        if (ayudanteId() != null) {
            m.add(0, COMO, 0, "?").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            m.add(0, VER, 0, "Ver").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            MenuItem al = m.add(0, ALEX, 0, "Alex");
            al.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            al.setActionView(Ayudante.botonAlex(this));      // v89: botón azul
        }
        m.add(0, MINIMIZAR, 0, "—").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        m.add(0, CERRAR, 1, "✕").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == COMO) { Ayudante.comoSeHace(this, ayudanteId()); return true; }
        if (i.getItemId() == VER) { Ayudante.verAl(this, ayudanteId()); return true; }
        if (i.getItemId() == ALEX) { Ayudante.alex(this); return true; }
        if (i.getItemId() == MINIMIZAR) {
            moveTaskToBack(true);
            return true;
        }
        if (i.getItemId() == CERRAR) {
            // Las pantallas guardan solas en onPause. La barra lateral sigue viva.
            finishAndRemoveTask();
            return true;
        }
        return super.onOptionsItemSelected(i);
    }
}
