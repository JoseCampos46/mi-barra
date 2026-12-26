package co.jose.chepeinstalador;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** v18: cuando ChpApps se actualiza a sí mismo, Android lo cierra; aquí se vuelve a abrir solo. */
public class ReabrirReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
        if (!c.getSharedPreferences("v18", Context.MODE_PRIVATE).getBoolean("meActualice", false)) return;
        try { c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }
}
