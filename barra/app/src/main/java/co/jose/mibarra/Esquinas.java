package co.jose.mibarra;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PointF;

/**
 * Versión 51: el recorte de 4 esquinas que usan el Escáner y el Pantallazo.
 * - Arrastrar un lado (por cualquier parte de la línea): ese lado se corre.
 * - Tocar una esquina y arrastrar de una vez: el rectángulo NO se deforma (se mueven también las vecinas).
 * - Dejar el dedo 1 segundo en una esquina: vibra y esa esquina queda suelta (para cuadrar una hoja torcida).
 * Puntos en pixeles de la foto: 0 arriba-izq, 1 arriba-der, 2 abajo-der, 3 abajo-izq.
 */
final class Esquinas {
    final PointF[] p = new PointF[4];
    final float W, H;
    int agarre = -1;      // 0-3 esquinas, 4 arriba, 5 derecha, 6 abajo, 7 izquierda
    boolean suelta;       // la esquina agarrada se mueve sola (tras dejar el dedo 1 segundo)
    private float ux, uy;

    Esquinas(float w, float h, float margen) {
        W = w; H = h;
        p[0] = new PointF(w * margen, h * margen); p[1] = new PointF(w * (1 - margen), h * margen);
        p[2] = new PointF(w * (1 - margen), h * (1 - margen)); p[3] = new PointF(w * margen, h * (1 - margen));
    }

    void todo() { p[0].set(0, 0); p[1].set(W, 0); p[2].set(W, H); p[3].set(0, H); }

    /** ¿Es un rectángulo derecho? (entonces se recorta sin enderezar) */
    boolean derecho() {
        float t = Math.max(W, H) * 0.004f;
        return Math.abs(p[0].y - p[1].y) < t && Math.abs(p[3].y - p[2].y) < t && Math.abs(p[0].x - p[3].x) < t && Math.abs(p[1].x - p[2].x) < t;
    }

    /** Busca qué se agarró: primero las esquinas, después cualquier parte de un lado. lim en pixeles de la foto. */
    int buscar(float x, float y, float lim) {
        agarre = -1; suelta = false;
        float mejor = Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float d = (float) Math.hypot(p[i].x - x, p[i].y - y);
            if (d < lim && d < mejor) { mejor = d; agarre = i; }
        }
        if (agarre < 0) {
            mejor = Float.MAX_VALUE;
            for (int s = 0; s < 4; s++) {
                float d = aSegmento(x, y, p[s], p[(s + 1) % 4]);
                if (d < lim * 0.8f && d < mejor) { mejor = d; agarre = 4 + s; }
            }
        }
        ux = x; uy = y;
        return agarre;
    }

    void mover(float x, float y) {
        float dx = x - ux, dy = y - uy;
        ux = x; uy = y;
        if (agarre < 0) return;
        if (agarre < 4) {
            int i = agarre;
            if (suelta) { p[i].set(lim(x, W), lim(y, H)); return; }
            int hz = new int[]{1, 0, 3, 2}[i], vt = new int[]{3, 2, 1, 0}[i];
            p[i].offset(dx, dy);
            p[hz].y += dy;
            p[vt].x += dx;
        } else {
            int s = agarre - 4, a = s, b = (s + 1) % 4;
            if (s == 0 || s == 2) { p[a].y += dy; p[b].y += dy; } else { p[a].x += dx; p[b].x += dx; }
        }
        for (PointF q : p) q.set(lim(q.x, W), lim(q.y, H));
    }

    private static float lim(float v, float max) { return Math.max(0, Math.min(max, v)); }

    private static float aSegmento(float x, float y, PointF a, PointF b) {
        float vx = b.x - a.x, vy = b.y - a.y, l2 = vx * vx + vy * vy;
        float t = l2 == 0 ? 0 : Math.max(0.1f, Math.min(0.9f, ((x - a.x) * vx + (y - a.y) * vy) / l2));
        return (float) Math.hypot(x - (a.x + t * vx), y - (a.y + t * vy));
    }

    /**
     * Busca la hoja en la foto (hoja clara sobre una mesa más oscura) y pone las 4 esquinas.
     * Devuelve false si no la encuentra; entonces quedan las esquinas como estaban.
     */
    boolean buscarHoja(Bitmap foto) {
        try {
            int lado = 240;
            float e = Math.min(1f, lado / (float) Math.max(foto.getWidth(), foto.getHeight()));
            int w = Math.max(8, (int) (foto.getWidth() * e)), h = Math.max(8, (int) (foto.getHeight() * e));
            Bitmap chico = Bitmap.createScaledBitmap(foto, w, h, true);
            int[] px = new int[w * h];
            chico.getPixels(px, 0, w, 0, 0, w, h);
            if (chico != foto) chico.recycle();
            int[] gris = new int[w * h], hist = new int[256];
            for (int i = 0; i < px.length; i++) {
                int c = px[i], g = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
                gris[i] = g; hist[g]++;
            }
            // Otsu: el corte entre lo claro (hoja) y lo oscuro (mesa)
            long total = px.length, suma = 0;
            for (int i = 0; i < 256; i++) suma += (long) i * hist[i];
            long sB = 0, wB = 0; double mx = 0; int umbral = 128;
            for (int i = 0; i < 256; i++) {
                wB += hist[i]; if (wB == 0) continue;
                long wF = total - wB; if (wF == 0) break;
                sB += (long) i * hist[i];
                double mB = sB / (double) wB, mF = (suma - sB) / (double) wF, v = (double) wB * wF * (mB - mF) * (mB - mF);
                if (v > mx) { mx = v; umbral = i; }
            }
            // La mancha clara más grande que toque el centro de la foto
            byte[] vis = new byte[w * h];
            int[] pila = new int[w * h];
            int mejorN = 0; int[] mejor = null;
            for (int semilla : new int[]{(h / 2) * w + w / 2, (h / 3) * w + w / 2, (2 * h / 3) * w + w / 2, (h / 2) * w + w / 3, (h / 2) * w + 2 * w / 3}) {
                if (vis[semilla] != 0 || gris[semilla] <= umbral) continue;
                int n = 0, tope = 0;
                pila[tope++] = semilla; vis[semilla] = 1;
                int[] ext = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 0, 0, 0, 0};
                // ext: max(-x-y), max(x-y), max(x+y), max(-x+y) y sus posiciones
                int[] pos = new int[4];
                while (tope > 0) {
                    int k = pila[--tope]; n++;
                    int x = k % w, y = k / w;
                    int[] val = {-x - y, x - y, x + y, -x + y};
                    for (int j = 0; j < 4; j++) if (val[j] > ext[j]) { ext[j] = val[j]; pos[j] = k; }
                    if (x > 0 && vis[k - 1] == 0 && gris[k - 1] > umbral) { vis[k - 1] = 1; pila[tope++] = k - 1; }
                    if (x < w - 1 && vis[k + 1] == 0 && gris[k + 1] > umbral) { vis[k + 1] = 1; pila[tope++] = k + 1; }
                    if (y > 0 && vis[k - w] == 0 && gris[k - w] > umbral) { vis[k - w] = 1; pila[tope++] = k - w; }
                    if (y < h - 1 && vis[k + w] == 0 && gris[k + w] > umbral) { vis[k + w] = 1; pila[tope++] = k + w; }
                }
                if (n > mejorN) { mejorN = n; mejor = pos.clone(); }
            }
            float frac = mejorN / (float) total;
            if (mejor == null || frac < 0.12f || frac > 0.97f) return false;
            for (int j = 0; j < 4; j++) {
                int k = mejor[j];
                p[j].set(lim((k % w) / e, W), lim((k / w) / e, H));
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
