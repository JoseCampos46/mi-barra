package co.jose.mibarra;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Versión 71: ventanita invisible que solo pide el permiso del micrófono.
 * Al aceptar, arranca la grabación de una vez (con la app «al frente», como Android exige)
 * y se cierra sola. Reemplaza el salto a la pantalla grande de la Grabadora.
 */
public class PermisoMicActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { grabar(); return; }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 71);
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) grabar();
        else {
            Toast.makeText(this, "Sin permiso del micrófono no se puede grabar. Ajustes → Aplicaciones → "
                    + getApplicationInfo().loadLabel(getPackageManager()) + " → Permisos → Micrófono", Toast.LENGTH_LONG).show();
            cerrar();
        }
    }

    private void grabar() {
        Intent g = getIntent().getParcelableExtra("grabar");
        if (g == null) g = new Intent(this, GrabadoraService.class);
        try { startForegroundService(g); } catch (Exception e) { Toast.makeText(this, "No se pudo grabar", Toast.LENGTH_SHORT).show(); }
        cerrar();
    }

    private void cerrar() {
        finish();
        overridePendingTransition(0, 0);
    }
}
