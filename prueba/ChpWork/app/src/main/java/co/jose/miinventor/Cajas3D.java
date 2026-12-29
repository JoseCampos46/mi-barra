package co.jose.miinventor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * v8.7 · Vista sencilla de cajas en 3D (clósets, redes): un dedo gira, dos dedos acercan.
 * «De frente» = giro 0 e inclinación 0, y ahí se dibujan las cotas.
 */
class Cajas3D extends View {

    static final class Caja {
        float x0, y0, z0, x1, y1, z1;
        int color;
        Caja(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
            this.x0 = Math.min(x0, x1); this.x1 = Math.max(x0, x1);
            this.y0 = Math.min(y0, y1); this.y1 = Math.max(y0, y1);
            this.z0 = Math.min(z0, z1); this.z1 = Math.max(z0, z1);
            this.color = color;
        }
    }

    /** Una raya (puertas, manijas, tubos) de a hasta b, con su color. */
    static float[][] raya(float[] a, float[] b, int color) { return new float[][]{a, b, {color & 0xFFFFFF}}; }

    interface Fuente { void armar(List<Caja> cajas, List<float[][]> rayas); }
    interface Cotas { void pintar(Canvas c, Cajas3D v); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Fuente fuente;
    Cotas cotas;
    float giro = -30, inclin = 20, zoom = 1;
    private float tx0, ty0, dist0;
    // la última proyección (para las cotas)
    private float cx, cy, cz, esc, ox, oy;

    Cajas3D(Context c, Fuente f) { super(c); fuente = f; }

    boolean deFrente() { return Math.abs(giro) < 0.01f && Math.abs(inclin) < 0.01f; }

    void frente() { giro = 0; inclin = 0; zoom = 1; invalidate(); }

    void iso() { giro = -30; inclin = 20; zoom = 1; invalidate(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        getParent().requestDisallowInterceptTouchEvent(true);
        int a = e.getActionMasked();
        if (e.getPointerCount() >= 2) {
            float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1), dd = (float) Math.hypot(dx, dy);
            if (a == MotionEvent.ACTION_POINTER_DOWN || dist0 <= 0) dist0 = dd;
            else { zoom = Math.max(0.4f, Math.min(6f, zoom * dd / dist0)); dist0 = dd; invalidate(); }
            return true;
        }
        if (a == MotionEvent.ACTION_DOWN) { tx0 = e.getX(); ty0 = e.getY(); dist0 = 0; return true; }
        if (a == MotionEvent.ACTION_MOVE && dist0 <= 0) {
            giro += (e.getX() - tx0) * 0.35f;
            inclin = Math.max(-85, Math.min(85, inclin + (e.getY() - ty0) * 0.25f));
            tx0 = e.getX(); ty0 = e.getY();
            invalidate();
        }
        if (a == MotionEvent.ACTION_UP) dist0 = 0;
        return true;
    }

    private static final float RAD = (float) (Math.PI / 180);

    /** x (a lo ancho), alto en pantalla, hondo. */
    private float[] ver(float x, float y, float z) {
        x -= cx; y -= cy; z -= cz;
        float cg = (float) Math.cos(giro * RAD), sg = (float) Math.sin(giro * RAD);
        float x1 = x * cg - y * sg, y1 = x * sg + y * cg;
        float ci = (float) Math.cos(inclin * RAD), si = (float) Math.sin(inclin * RAD);
        float y2 = y1 * ci - z * si, z2 = y1 * si + z * ci;
        return new float[]{x1, z2, y2};
    }

    /** Punto del mundo (mm) a la pantalla. */
    float[] pantalla(float x, float y, float z) {
        float[] q = ver(x, y, z);
        return new float[]{ox + q[0] * esc, oy - q[1] * esc};
    }

    float escala() { return esc; }

    @Override
    protected void onDraw(Canvas c) {
        boolean negro = Tema.negro;
        int fondo = negro ? 0xFF0D1018 : Color.WHITE, linea = negro ? Color.WHITE : Color.BLACK;
        c.drawColor(fondo);
        List<Caja> cajas = new ArrayList<>();
        List<float[][]> rayas = new ArrayList<>();
        fuente.armar(cajas, rayas);
        if (cajas.isEmpty()) return;
        float mnx = Float.MAX_VALUE, mny = Float.MAX_VALUE, mnz = Float.MAX_VALUE, mxx = -Float.MAX_VALUE, mxy = -Float.MAX_VALUE, mxz = -Float.MAX_VALUE;
        for (Caja k : cajas) {
            mnx = Math.min(mnx, k.x0); mxx = Math.max(mxx, k.x1);
            mny = Math.min(mny, k.y0); mxy = Math.max(mxy, k.y1);
            mnz = Math.min(mnz, k.z0); mxz = Math.max(mxz, k.z1);
        }
        cx = (mnx + mxx) / 2; cy = (mny + mxy) / 2; cz = (mnz + mxz) / 2;
        float d = getResources().getDisplayMetrics().density;
        float margen = (cotas != null && deFrente()) ? 46 * d : 12 * d;
        if (deFrente()) esc = Math.min((getWidth() - 2 * margen) / Math.max(1, mxx - mnx), (getHeight() - 2 * margen) / Math.max(1, mxz - mnz)) * zoom;
        else {
            float rad = (float) Math.sqrt((mxx - mnx) * (mxx - mnx) + (mxy - mny) * (mxy - mny) + (mxz - mnz) * (mxz - mnz)) / 2;
            esc = Math.min(getWidth(), getHeight()) * 0.47f / Math.max(1, rad) * zoom;
        }
        ox = getWidth() / 2f; oy = getHeight() / 2f;
        // caras visibles, de la más honda a la más cercana
        List<float[][]> caras = new ArrayList<>();
        List<Integer> colores = new ArrayList<>();
        List<Float> hondos = new ArrayList<>();
        List<Float> luces = new ArrayList<>();
        int[][] f = {{0, 1, 5, 4}, {2, 3, 7, 6}, {3, 0, 4, 7}, {1, 2, 6, 5}, {4, 5, 6, 7}, {3, 2, 1, 0}};
        float[][] n = {{0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
        for (Caja k : cajas) {
            float[][] v = {{k.x0, k.y0, k.z0}, {k.x1, k.y0, k.z0}, {k.x1, k.y1, k.z0}, {k.x0, k.y1, k.z0},
                    {k.x0, k.y0, k.z1}, {k.x1, k.y0, k.z1}, {k.x1, k.y1, k.z1}, {k.x0, k.y1, k.z1}};
            for (int i = 0; i < 6; i++) {
                float[] nn = ver(n[i][0] + cx, n[i][1] + cy, n[i][2] + cz);
                if (nn[2] > -0.01f) continue;
                float[][] q = new float[4][];
                float h = 0;
                for (int j = 0; j < 4; j++) { float[] w = v[f[i][j]]; q[j] = ver(w[0], w[1], w[2]); h += q[j][2]; }
                caras.add(q);
                colores.add(k.color);
                hondos.add(h / 4);
                luces.add(n[i][2] > 0.5f ? 1f : n[i][1] < -0.5f ? 0.9f : 0.74f);
            }
        }
        Integer[] orden = new Integer[caras.size()];
        for (int i = 0; i < orden.length; i++) orden[i] = i;
        java.util.Arrays.sort(orden, (a, b) -> Float.compare(hondos.get(b), hondos.get(a)));
        Path path = new Path();
        p.setStrokeWidth(1.1f * d);
        for (int k : orden) {
            float[][] q = caras.get(k);
            path.reset();
            for (int i = 0; i < 4; i++) { float sx = ox + q[i][0] * esc, sy = oy - q[i][1] * esc; if (i == 0) path.moveTo(sx, sy); else path.lineTo(sx, sy); }
            path.close();
            int col = colores.get(k);
            float lz = luces.get(k);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((col >>> 24) & 255, (int) (((col >> 16) & 255) * lz), (int) (((col >> 8) & 255) * lz), (int) ((col & 255) * lz)));
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(linea);
            c.drawPath(path, p);
        }
        p.setStrokeWidth(2.2f * d);
        for (float[][] r : rayas) {
            float[] a = pantalla(r[0][0], r[0][1], r[0][2]), b = pantalla(r[1][0], r[1][1], r[1][2]);
            p.setColor(r.length > 2 ? (0xFF000000 | (int) r[2][0]) : 0xFFFFE0B2);
            c.drawLine(a[0], a[1], b[0], b[1], p);
        }
        if (cotas != null && deFrente()) cotas.pintar(c, this);
        p.setStyle(Paint.Style.FILL);
        p.setColor(linea);
        p.setTextSize(11 * d);
        c.drawText(deFrente() ? "De frente · arrastre para girar" : "Un dedo gira · dos dedos acercan", 8 * d, getHeight() - 8 * d, p);
    }

    /** Cota horizontal en pantalla (de a a b, a la altura y), con su texto encima. Letras y líneas nítidas. */
    void cotaH(Canvas c, float xa, float xb, float y, String s) {
        float d = getResources().getDisplayMetrics().density;
        int col = Tema.negro ? Color.WHITE : Color.BLACK;
        p.setStyle(Paint.Style.STROKE);
        p.setColor(col);
        p.setStrokeWidth(1 * d);
        c.drawLine(xa, y, xb, y, p);
        c.drawLine(xa, y - 4 * d, xa, y + 4 * d, p);
        c.drawLine(xb, y - 4 * d, xb, y + 4 * d, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(11 * d);
        p.setFakeBoldText(true);
        c.drawText(s, (xa + xb) / 2 - p.measureText(s) / 2, y - 3 * d, p);
        p.setFakeBoldText(false);
    }

    void cotaV(Canvas c, float x, float ya, float yb, String s) {
        float d = getResources().getDisplayMetrics().density;
        int col = Tema.negro ? Color.WHITE : Color.BLACK;
        p.setStyle(Paint.Style.STROKE);
        p.setColor(col);
        p.setStrokeWidth(1 * d);
        c.drawLine(x, ya, x, yb, p);
        c.drawLine(x - 4 * d, ya, x + 4 * d, ya, p);
        c.drawLine(x - 4 * d, yb, x + 4 * d, yb, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(11 * d);
        p.setFakeBoldText(true);
        c.save();
        c.rotate(-90, x - 3 * d, (ya + yb) / 2);
        c.drawText(s, x - 3 * d - p.measureText(s) / 2, (ya + yb) / 2, p);
        c.restore();
        p.setFakeBoldText(false);
    }
}
