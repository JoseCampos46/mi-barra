package co.jose.chpdiscoteca;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

/** Las 10 perillas del ecualizador. Azul: lo que usted mueve. Verde: lo que la app le puso a esta canción. */
public class EqView extends View {
    static final float MAX = 12;
    static final String[] N = {"31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"};
    float[] v = new float[Oido.N];
    float[] auto;
    Runnable alMover;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float d;

    public EqView(Context c) { super(c); d = c.getResources().getDisplayMetrics().density; setContentDescription("Ecualizador de 10 bandas"); }

    float x(int i) { return getWidth() * (i + 0.5f) / Oido.N; }
    float arriba() { return 26 * d; }
    float abajo() { return getHeight() - 26 * d; }
    float y(float g) { return arriba() + (MAX - g) / (2 * MAX) * (abajo() - arriba()); }

    @Override protected void onDraw(Canvas k) {
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(12 * d);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFB3B3B3);
        k.drawRect(0, y(0) - d / 2, getWidth(), y(0) + d / 2, p);
        for (int i = 0; i < Oido.N; i++) {
            float x = x(i);
            p.setColor(0xFFD1D1D1);
            k.drawRoundRect(x - 2 * d, arriba(), x + 2 * d, abajo(), 2 * d, 2 * d, p);
            p.setColor(0xFF185FA5);
            k.drawRect(x - 2 * d, Math.min(y(0), y(v[i])), x + 2 * d, Math.max(y(0), y(v[i])), p);
            k.drawCircle(x, y(v[i]), 10 * d, p);
            p.setColor(0xFFFFFFFF);
            k.drawCircle(x, y(v[i]), 4 * d, p);
            p.setColor(0xFF111111);
            k.drawText(N[i], x, getHeight() - 6 * d, p);
            int g = Math.round(v[i]);
            k.drawText(g > 0 ? "+" + g : "" + g, x, 14 * d, p);
        }
        if (auto != null) {
            Path t = new Path();
            for (int i = 0; i < Oido.N; i++) if (i == 0) t.moveTo(x(i), y(auto[i])); else { float m = (x(i - 1) + x(i)) / 2; t.cubicTo(m, y(auto[i - 1]), m, y(auto[i]), x(i), y(auto[i])); }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3 * d);
            p.setColor(0xFF639922);
            k.drawPath(t, p);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        getParent().requestDisallowInterceptTouchEvent(true);
        int i = Math.max(0, Math.min(Oido.N - 1, (int) (e.getX() / getWidth() * Oido.N)));
        float g = MAX - (e.getY() - arriba()) / (abajo() - arriba()) * 2 * MAX;
        v[i] = Math.round(Math.max(-MAX, Math.min(MAX, g)));
        invalidate();
        if (alMover != null) alMover.run();
        return true;
    }
}
