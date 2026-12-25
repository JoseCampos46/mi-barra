package co.jose.mibarra.tel;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telecom.Call;
import android.widget.Toast;

/**
 * Versión 37: botones "Colgar" y "Contestador" del aviso de llamada.
 * Versión 60: aviso de si el mensaje de texto (modo reunión / botón «Mensaje») de verdad salió.
 */
public class AccionReceiver extends BroadcastReceiver {
    static final String COLGAR = "co.jose.mibarra.tel.COLGAR";
    static final String CONTESTADOR = "co.jose.mibarra.tel.CONTESTADOR";
    static final String SMS_SALIO = "co.jose.mibarra.tel.SMS_SALIO";

    @Override
    public void onReceive(Context c, Intent i) {
        if (SMS_SALIO.equals(i.getAction())) {
            String num = i.getStringExtra("numero");
            String txt = i.getStringExtra("texto");
            if (getResultCode() == Activity.RESULT_OK) {
                String n = Reglas.nombreContacto(c, num);
                try { Toast.makeText(c, "💬 Mensaje enviado a " + (n != null ? n : num), Toast.LENGTH_LONG).show(); } catch (Exception ignored) {}
            } else {
                noSalio(c, num, txt);
            }
            return;
        }
        Call k = LlamadaService.principal();
        if (k == null) return;
        if (COLGAR.equals(i.getAction())) LlamadaService.colgar(k);
        else if (CONTESTADOR.equals(i.getAction()) && LlamadaService.yo != null) LlamadaService.yo.irAlContestador(k);
    }

    /** El mensaje no salió: aviso que, al tocarlo, abre Mensajes con el texto listo para tocar Enviar. */
    static void noSalio(Context c, String numero, String texto) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("smsfallo", "Mensajes que no salieron", NotificationManager.IMPORTANCE_HIGH));
            Intent abrir = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(numero == null ? "" : numero)))
                    .putExtra("sms_body", texto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, 77, abrir, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String n = Reglas.nombreContacto(c, numero);
            android.app.Notification no = new android.app.Notification.Builder(c, "smsfallo")
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("❌ No salió el mensaje a " + (n != null ? n : numero))
                    .setContentText("Toque aquí y luego «Enviar» para mandarlo usted.")
                    .setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(7700, no);
        } catch (Exception ignored) {}
    }
}
