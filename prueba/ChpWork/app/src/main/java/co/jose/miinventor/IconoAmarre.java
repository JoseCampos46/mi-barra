package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * v8.5 · Las figuritas de los amarres, como en Inventor: cada tipo y cada solución con su dibujo.
 * Azul = la pieza que se mueve · gris = la fija · rojo = las caras o ejes que se amarran.
 */
final class IconoAmarre extends View {

    static final int MATE_ENFRENTADAS = 0, MATE_ALINEADAS = 1, ANGULO = 2, INSERTAR = 3, EJES = 4, SIMETRIA = 5,
            PARALELO = 6, PERPENDICULAR = 7, BISAGRA = 8, PUNTO = 9, FILO = 10, FIJAR = 11;

    private final int tipo;
    private final Paint fija = new Paint(Paint.ANTI_ALIAS_FLAG), mueve = new Paint(Paint.ANTI_ALIAS_FLAG),
            rojo = new Paint(Paint.ANTI_ALIAS_FLAG), borde = new Paint(Paint.ANTI_ALIAS_FLAG);

    IconoAmarre(Context c, int tipo) {
        super(c);
        this.tipo = tipo;
        fija.setColor(0xFF90A4AE);
        mueve.setColor(0xFF42A5F5);
        rojo.setColor(0xFFE53935);
        rojo.setStyle(Paint.Style.STROKE);
        borde.setColor(0xFF263238);
        borde.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), s = Math.min(w, h);
        float cx = w / 2, cy = h / 2, u = s / 10f;
        rojo.setStrokeWidth(Math.max(2, u * 0.35f));
        borde.setStrokeWidth(Math.max(1, u * 0.12f));
        switch (tipo) {
            case MATE_ENFRENTADAS: {   // dos bloques, caras rojas una contra otra
                caja(c, cx - 3.6f * u, cy - 2 * u, cx - 0.4f * u, cy + 2 * u, fija);
                caja(c, cx + 0.4f * u, cy - 2 * u, cx + 3.6f * u, cy + 2 * u, mueve);
                c.drawLine(cx - 0.4f * u, cy - 2.6f * u, cx - 0.4f * u, cy + 2.6f * u, rojo);
                c.drawLine(cx + 0.4f * u, cy - 2.6f * u, cx + 0.4f * u, cy + 2.6f * u, rojo);
                break;
            }
            case MATE_ALINEADAS: {   // dos bloques, frentes en la misma línea
                caja(c, cx - 3.6f * u, cy - 1 * u, cx - 0.6f * u, cy + 2.5f * u, fija);
                caja(c, cx + 0.6f * u, cy - 2.5f * u, cx + 3.6f * u, cy + 2.5f * u, mueve);
                discontinua(c, cx - 4.2f * u, cy + 2.5f * u, cx + 4.2f * u, cy + 2.5f * u);
                break;
            }
            case ANGULO: {
                caja(c, cx - 3.5f * u, cy + 1.5f * u, cx + 3.5f * u, cy + 2.5f * u, fija);
                c.save(); c.rotate(-35, cx - 3 * u, cy + 1.5f * u);
                caja(c, cx - 3 * u, cy + 0.5f * u, cx + 3.5f * u, cy + 1.5f * u, mueve);
                c.restore();
                c.drawArc(new RectF(cx - 5 * u, cy - 0.5f * u, cx - 1 * u, cy + 3.5f * u), -35, 35, false, rojo);
                break;
            }
            case INSERTAR: {   // tornillo entrando al hueco, con la cara de apoyo
                caja(c, cx - 3.5f * u, cy, cx - 0.8f * u, cy + 3 * u, fija);
                caja(c, cx + 0.8f * u, cy, cx + 3.5f * u, cy + 3 * u, fija);
                caja(c, cx - 1.6f * u, cy - 2.8f * u, cx + 1.6f * u, cy - 1.8f * u, mueve);
                caja(c, cx - 0.6f * u, cy - 1.8f * u, cx + 0.6f * u, cy + 2.6f * u, mueve);
                c.drawLine(cx, cy - 3.6f * u, cx, cy + 3.6f * u, rojo);
                break;
            }
            case EJES: {   // dos cilindros en el mismo eje
                caja(c, cx - 4 * u, cy - 1.2f * u, cx - 0.5f * u, cy + 1.2f * u, fija);
                caja(c, cx + 0.5f * u, cy - 1.2f * u, cx + 4 * u, cy + 1.2f * u, mueve);
                discontinua(c, cx - 4.6f * u, cy, cx + 4.6f * u, cy);
                break;
            }
            case SIMETRIA: {
                caja(c, cx - 4 * u, cy - 1.5f * u, cx - 1.5f * u, cy + 1.5f * u, fija);
                caja(c, cx + 1.5f * u, cy - 1.5f * u, cx + 4 * u, cy + 1.5f * u, mueve);
                discontinua(c, cx, cy - 3.5f * u, cx, cy + 3.5f * u);
                break;
            }
            case PARALELO: {
                caja(c, cx - 3.5f * u, cy - 2 * u, cx + 3.5f * u, cy - 1 * u, fija);
                caja(c, cx - 3.5f * u, cy + 1 * u, cx + 3.5f * u, cy + 2 * u, mueve);
                break;
            }
            case PERPENDICULAR: {
                caja(c, cx - 3.5f * u, cy + 1.5f * u, cx + 3.5f * u, cy + 2.5f * u, fija);
                caja(c, cx - 0.5f * u, cy - 3 * u, cx + 0.5f * u, cy + 1.5f * u, mueve);
                c.drawRect(cx + 0.5f * u, cy + 0.5f * u, cx + 1.5f * u, cy + 1.5f * u, rojo);
                break;
            }
            case BISAGRA: {
                caja(c, cx - 4 * u, cy - 2.5f * u, cx - 0.4f * u, cy + 2.5f * u, fija);
                c.save(); c.rotate(25, cx, cy);
                caja(c, cx + 0.4f * u, cy - 2.5f * u, cx + 3.6f * u, cy + 2.5f * u, mueve);
                c.restore();
                c.drawCircle(cx, cy, 0.7f * u, rojo);
                break;
            }
            case PUNTO: {
                caja(c, cx - 3.5f * u, cy - 0.5f * u, cx, cy + 3 * u, fija);
                caja(c, cx, cy - 3 * u, cx + 3.5f * u, cy - 0.5f * u, mueve);
                Paint p = new Paint(rojo); p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - 0.5f * u, 0.7f * u, p);
                break;
            }
            case FILO: {
                Path pt = new Path();
                pt.moveTo(cx - 4 * u, cy + 2 * u); pt.lineTo(cx, cy + 2 * u); pt.lineTo(cx, cy - 2.5f * u);
                Paint p = new Paint(fija); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(u * 0.9f);
                c.drawPath(pt, p);
                caja(c, cx + 0.5f * u, cy - 2.5f * u, cx + 4 * u, cy - 1.5f * u, mueve);
                c.drawLine(cx, cy - 3 * u, cx, cy - 1 * u, rojo);
                break;
            }
            default: {   // fijar: candado
                caja(c, cx - 2 * u, cy - 0.5f * u, cx + 2 * u, cy + 3 * u, fija);
                Paint p = new Paint(fija); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(u * 0.6f);
                c.drawArc(new RectF(cx - 1.4f * u, cy - 3 * u, cx + 1.4f * u, cy + 0.5f * u), 180, 180, false, p);
            }
        }
    }

    private void caja(Canvas c, float x0, float y0, float x1, float y1, Paint relleno) {
        c.drawRect(x0, y0, x1, y1, relleno);
        c.drawRect(x0, y0, x1, y1, borde);
    }

    private void discontinua(Canvas c, float x0, float y0, float x1, float y1) {
        float L = (float) Math.hypot(x1 - x0, y1 - y0), paso = Math.max(6, L / 14);
        for (float t = 0; t < L; t += paso * 2) {
            float a = t / L, b = Math.min(1, (t + paso) / L);
            c.drawLine(x0 + (x1 - x0) * a, y0 + (y1 - y0) * a, x0 + (x1 - x0) * b, y0 + (y1 - y0) * b, rojo);
        }
    }
}
