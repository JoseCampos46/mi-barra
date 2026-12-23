package co.jose.chpcormus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** La onda de una parte, con la aguja. Se toca o se arrastra para escoger desde dónde suena. */
final class OndaParte extends View {
    interface Mover { void a(double frac, boolean solto); }
    byte[] picos = new byte[0]; double aguja = 0; int color; boolean apagada; Mover mover; String letrero = "";
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    OndaParte(Context c, int color) { super(c); this.color = color; setBackground(Ui.fondo(0xFF151B25, 6, c)); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), paso = Ui.dp(getContext(), 3); int n = (int) (w / paso);
        p.setColor(apagada ? 0xFF3A4454 : color); p.setStrokeWidth(paso * 0.62f); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < n && picos.length > 0; i++) {
            int a = i * picos.length / n, b = Math.max(a + 1, (i + 1) * picos.length / n), m = 0;
            for (int j = a; j < b && j < picos.length; j++) m = Math.max(m, picos[j] & 255);
            float y = Math.max(1, m / 255f * h * 0.46f), x = (i + 0.5f) * paso; c.drawLine(x, h / 2 - y, x, h / 2 + y, p);
        }
        if (!letrero.isEmpty()) { p.setColor(Ui.GRIS); p.setTextSize(Ui.dp(getContext(), 12) * Ui.escala); c.drawText(letrero, Ui.dp(getContext(), 8), h / 2 + p.getTextSize() / 3, p); }
        if (picos.length > 0) { p.setColor(0xFFFFFFFF); p.setStrokeWidth(Ui.dp(getContext(), 2)); float x = (float) (aguja * w); c.drawLine(x, 0, x, h, p); }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (picos.length == 0 || mover == null) return false;
        getParent().requestDisallowInterceptTouchEvent(true);
        mover.a(Math.max(0, Math.min(1, e.getX() / getWidth())), e.getActionMasked() == MotionEvent.ACTION_UP);
        return true;
    }
}
