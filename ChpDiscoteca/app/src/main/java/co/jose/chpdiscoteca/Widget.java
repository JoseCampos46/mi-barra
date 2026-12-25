package co.jose.chpdiscoteca;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.widget.RemoteViews;

/** Los botones de la música en la pantalla de inicio del celular. */
public class Widget extends AppWidgetProvider {

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { m.updateAppWidget(ids, vista(c, MusicaService.yo == null ? null : MusicaService.yo.caratula)); }

    static PendingIntent orden(Context c, String a) {
        Intent i = new Intent(c, MusicaService.class).setAction(a);
        return Build.VERSION.SDK_INT >= 26 ? PendingIntent.getForegroundService(c, a.hashCode(), i, PendingIntent.FLAG_IMMUTABLE) : PendingIntent.getService(c, a.hashCode(), i, PendingIntent.FLAG_IMMUTABLE);
    }
    static RemoteViews vista(Context c, Bitmap b) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        Cancion x = MusicaService.actual();
        v.setTextViewText(R.id.w_t, x == null ? "ChpDiscoteca" : x.titulo);
        v.setTextViewText(R.id.w_a, x == null ? "Toque Play" : x.quien());
        if (b != null && x != null) v.setImageViewBitmap(R.id.w_f, Bitmap.createScaledBitmap(b, 160, 160, true)); else v.setImageViewResource(R.id.w_f, R.mipmap.ic_launcher);
        v.setImageViewResource(R.id.w_pi, MusicaService.sonando ? R.drawable.ic_stop : R.drawable.ic_play);
        v.setTextViewText(R.id.w_pt, MusicaService.sonando ? "Parar" : "Play");
        v.setOnClickPendingIntent(R.id.w_p, orden(c, MusicaService.W_PLAY));
        v.setOnClickPendingIntent(R.id.w_s, orden(c, MusicaService.W_SIGUE));
        v.setOnClickPendingIntent(R.id.w_r, orden(c, MusicaService.W_ANTES));
        PendingIntent abre = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_f, abre); v.setOnClickPendingIntent(R.id.w_x, abre);
        return v;
    }
    static void pintar(Context c, Bitmap b) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m == null ? null : m.getAppWidgetIds(new ComponentName(c, Widget.class));
            if (ids != null && ids.length > 0) m.updateAppWidget(ids, vista(c, b));
        } catch (Throwable ignored) { }
    }
}
