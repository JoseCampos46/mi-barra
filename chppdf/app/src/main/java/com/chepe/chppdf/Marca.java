package com.chepe.chppdf;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lo que se le pone encima a una hoja: resaltado, trazo, texto o imagen (firma/sello). Medidas en puntos de la hoja. */
final class Marca {
    static final int RESALTE = 1, TRAZO = 2, TEXTO = 3, IMAGEN = 4;
    int tipo, hoja, color = Color.BLACK;
    float x, y, w, h, grueso = 2, letra = 12;
    boolean tapa;            // texto con fondo blanco (para escribir encima de lo que había)
    String texto = "", archivo = "";
    final List<RectF> cuadros = new ArrayList<>();
    final List<Float> puntos = new ArrayList<>();
    private Bitmap img;

    Marca(int tipo, int hoja) { this.tipo = tipo; this.hoja = hoja; }

    static Typeface TIPO = Typeface.create("sans-serif", Typeface.NORMAL);

    void medirTexto() {
        Paint p = new Paint(); p.setTypeface(TIPO); p.setTextSize(letra * 10);
        float m = 0; String[] ls = texto.split("\n", -1);
        for (String l : ls) m = Math.max(m, p.measureText(l) / 10);
        w = m + 6; h = ls.length * letra * 1.25f + 4;
    }

    float anchoDe(String t) { Paint p = new Paint(); p.setTypeface(TIPO); p.setTextSize(letra * 10); return p.measureText(t) / 10; }

    Bitmap imagen() {
        if (img == null && !archivo.isEmpty()) img = BitmapFactory.decodeFile(archivo);
        return img;
    }

    RectF caja() {
        if (tipo == TEXTO || tipo == IMAGEN) return new RectF(x, y, x + w, y + h);
        RectF r = null;
        for (RectF c : cuadros) if (r == null) r = new RectF(c); else r.union(c);
        for (int i = 0; i + 1 < puntos.size(); i += 2) {
            float a = puntos.get(i), b = puntos.get(i + 1);
            if (r == null) r = new RectF(a, b, a, b); else r.union(a, b);
        }
        return r == null ? new RectF() : r;
    }

    boolean toca(float px, float py, float lim) {
        if (tipo == TEXTO || tipo == IMAGEN) { RectF c = caja(); c.inset(-lim, -lim); return c.contains(px, py); }
        for (RectF c : cuadros) { RectF d = new RectF(c); d.inset(-lim / 2, -lim / 2); if (d.contains(px, py)) return true; }
        for (int i = 0; i + 3 < puntos.size(); i += 2) {
            float ax = puntos.get(i), ay = puntos.get(i + 1), bx = puntos.get(i + 2), by = puntos.get(i + 3);
            float vx = bx - ax, vy = by - ay, l2 = vx * vx + vy * vy;
            float t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * vx + (py - ay) * vy) / l2));
            if (Math.hypot(px - ax - t * vx, py - ay - t * vy) < lim + grueso / 2) return true;
        }
        return false;
    }

    /** El lienzo ya viene en puntos de la hoja. */
    void dibujar(Canvas c, boolean noche) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (tipo == RESALTE) {
            p.setColor(color);
            if (noche) p.setAlpha(110); else p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
            for (RectF r : cuadros) c.drawRect(r, p);
        } else if (tipo == TRAZO) {
            p.setColor(noche && color == Color.BLACK ? Color.WHITE : color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(grueso);
            p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            Path t = new Path();
            for (int i = 0; i + 1 < puntos.size(); i += 2) if (i == 0) t.moveTo(puntos.get(0), puntos.get(1)); else t.lineTo(puntos.get(i), puntos.get(i + 1));
            if (puntos.size() == 2) t.lineTo(puntos.get(0) + 0.1f, puntos.get(1));
            c.drawPath(t, p);
        } else if (tipo == TEXTO) {
            if (tapa) { p.setColor(noche ? Color.BLACK : Color.WHITE); c.drawRect(caja(), p); }
            p.setColor(noche && color == Color.BLACK ? Color.WHITE : color); p.setTypeface(TIPO); p.setTextSize(letra); p.setSubpixelText(true);
            String[] ls = texto.split("\n", -1);
            for (int i = 0; i < ls.length; i++) c.drawText(ls[i], x + 3, y + 2 + letra * (1 + i * 1.25f), p);
        } else {
            Bitmap b = imagen();
            if (noche) { p.setColor(0xFFEEEEEE); c.drawRect(caja(), p); }
            if (b != null) c.drawBitmap(b, null, caja(), p);
        }
    }

    JSONObject json() throws Exception {
        JSONObject o = new JSONObject().put("t", tipo).put("n", hoja).put("c", color).put("x", x).put("y", y).put("w", w).put("h", h)
                .put("g", grueso).put("l", letra).put("p", tapa).put("s", texto).put("a", archivo);
        JSONArray q = new JSONArray();
        for (RectF r : cuadros) q.put(r.left).put(r.top).put(r.right).put(r.bottom);
        JSONArray t = new JSONArray();
        for (float f : puntos) t.put(f);
        return o.put("q", q).put("z", t);
    }

    static Marca de(JSONObject o) throws Exception {
        Marca m = new Marca(o.getInt("t"), o.getInt("n"));
        m.color = o.getInt("c"); m.x = (float) o.getDouble("x"); m.y = (float) o.getDouble("y"); m.w = (float) o.getDouble("w"); m.h = (float) o.getDouble("h");
        m.grueso = (float) o.getDouble("g"); m.letra = (float) o.getDouble("l"); m.tapa = o.getBoolean("p"); m.texto = o.getString("s"); m.archivo = o.getString("a");
        JSONArray q = o.getJSONArray("q"), t = o.getJSONArray("z");
        for (int i = 0; i + 3 < q.length(); i += 4) m.cuadros.add(new RectF((float) q.getDouble(i), (float) q.getDouble(i + 1), (float) q.getDouble(i + 2), (float) q.getDouble(i + 3)));
        for (int i = 0; i < t.length(); i++) m.puntos.add((float) t.getDouble(i));
        return m;
    }
}
