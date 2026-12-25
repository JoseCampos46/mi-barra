package com.chepe.chppdf;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.core.graphics.PathParser;

/** Íconos dibujados con líneas (24 x 24), nítidos a cualquier tamaño. */
final class Icono extends Drawable {
    static final String
        RESALTAR = "M9,11 L15,17 L10,20 L6,20 L6,16 Z M9,11 L16,3 L21,8 L15,17 M3,22 L14,22",
        DIBUJAR = "M4,20 L5,15 L16,4 L20,8 L9,19 Z M14,6 L18,10",
        TEXTO = "M5,7 L5,4 L19,4 L19,7 M12,4 L12,20 M9,20 L15,20",
        FIRMAR = "M3,16 C6,8 9,6 9,9 C9,13 5,17 8,17 C11,17 12,11 14,11 C16,11 13,17 16,16 C18,15 18,14 21,14 M3,21 L21,21",
        COPIAR = "M9,8 L20,8 L20,21 L9,21 Z M15,8 L15,3 L4,3 L4,16 L9,16",
        LEER = "M4,9 L4,15 L8,15 L13,20 L13,4 L8,9 Z M16,9 C18,10.5 18,13.5 16,15 M18.5,6 C22,9 22,15 18.5,18",
        HOJAS = "M4,4 L10,4 L10,11 L4,11 Z M14,4 L20,4 L20,11 L14,11 Z M4,14 L10,14 L10,21 L4,21 Z M14,14 L20,14 L20,21 L14,21 Z",
        IMPRIMIR = "M7,9 L7,3 L17,3 L17,9 M7,17 L4,17 L4,9 L20,9 L20,17 L17,17 M7,14 L17,14 L17,21 L7,21 Z",
        WHATSAPP = "M4,20 L5.2,16 C2,10 6,4 12,4 C17,4 20.5,8 20.5,12 C20.5,17 16,21 9,19 Z M9,8.5 C8.5,12 12,15.5 15.5,15 L15.8,13.2 L13.8,12.4 L13,13.2 C12,12.8 11.2,12 10.8,11 L11.6,10.2 L10.8,8.2 Z",
        GUARDAR = "M4,4 L17,4 L20,7 L20,20 L4,20 Z M8,4 L8,9 L15,9 L15,4 M7,20 L7,13 L17,13 L17,20",
        MENU = "M4,6 L20,6 M4,12 L20,12 M4,18 L20,18",
        BUSCAR = "M10.5,4 A6.5,6.5 0 1,1 10.49,4 Z M15.5,15.5 L21,21",
        CERRAR = "M5,5 L19,19 M19,5 L5,19",
        PLAY = "M7,4 L20,12 L7,20 Z",
        PAUSA = "M8,4 L8,20 M16,4 L16,20",
        ATRAS = "M18,5 L8,12 L18,19 Z M5,5 L5,19",
        SIGUE = "M6,5 L16,12 L6,19 Z M19,5 L19,19",
        DESHACER = "M9,5 L4,10 L9,15 M4,10 L14,10 C22,10 22,20 14,20 L10,20",
        BORRAR = "M8,19 L3,14 L13,4 L20,11 L12,19 Z M8,19 L21,19 M8,9 L15,16",
        ABRIR = "M3,19 L3,5 L9,5 L11,8 L19,8 L19,11 M3,19 L6,11 L22,11 L19,19 Z",
        ESCANEAR = "M4,8 L4,4 L8,4 M16,4 L20,4 L20,8 M20,16 L20,20 L16,20 M8,20 L4,20 L4,16 M3,12 L21,12",
        ARRIBA = "M5,15 L12,8 L19,15", ABAJO = "M5,9 L12,16 L19,9", LISTO = "M4,13 L10,19 L21,6";

    private final Path base; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final int tam;

    Icono(String d, int color, int tamPx) {
        base = PathParser.createPathFromPathData(d); tam = tamPx;
        p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override public void draw(Canvas c) {
        Rect b = getBounds(); float e = Math.min(b.width(), b.height()) / 24f;
        Matrix m = new Matrix(); m.setScale(e, e); m.postTranslate(b.left + (b.width() - 24 * e) / 2, b.top + (b.height() - 24 * e) / 2);
        Path q = new Path(); base.transform(m, q); p.setStrokeWidth(1.9f * e); c.drawPath(q, p);
    }
    @Override public int getIntrinsicWidth() { return tam; }
    @Override public int getIntrinsicHeight() { return tam; }
    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
