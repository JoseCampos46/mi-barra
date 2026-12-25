package com.chepe.chppdf;

/** Una letra de la hoja con su sitio, en puntos de la hoja como se ve (arriba-izquierda es 0,0). */
final class Letra {
    final float x, y, w, h;
    Letra(float x, float y, float w, float h) { this.x = x; this.y = y; this.w = w; this.h = h; }
}
