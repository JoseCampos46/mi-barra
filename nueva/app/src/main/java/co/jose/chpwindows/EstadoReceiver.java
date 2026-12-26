package co.jose.chpwindows;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Recibe la respuesta de Android cuando termina (o pide permiso) una instalación. */
public class EstadoReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int e = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        String p = i.getStringExtra("paquete");
        if (e == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent si = i.getParcelableExtra(Intent.EXTRA_INTENT);
            Instalador.avisar(p, "Toque «Actualizar» o «Instalar»", 0);
            try { c.startActivity(si.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception x) { Instalador.avisar(p, "No se pudo abrir la confirmación de Android", 2); }
            return;
        }
        if (e == PackageInstaller.STATUS_SUCCESS) Instalador.avisar(p, "✓ Lista", 1);
        else if (e == PackageInstaller.STATUS_FAILURE_ABORTED) Instalador.avisar(p, "Cancelada", 3);
        else if (e == PackageInstaller.STATUS_FAILURE_STORAGE) Instalador.avisar(p, "No hay espacio en el celular", 2);
        else if (e == PackageInstaller.STATUS_FAILURE_CONFLICT || e == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
            Instalador.avisar(p, "Choca con la que está instalada. No la desinstale todavía: mándele esto a Claude", 2);
        else Instalador.avisar(p, "No se pudo instalar", 2);
    }
}
