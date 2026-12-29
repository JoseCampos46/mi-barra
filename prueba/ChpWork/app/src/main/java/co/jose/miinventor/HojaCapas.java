package co.jose.miinventor;

import android.graphics.Canvas;
import android.graphics.Paint;

import co.jose.chpdxf.DibujoCapas;
import co.jose.chpdxf.Montaje;

/** v10.1 · Un plano completo en la hoja, tal cual. v10.2: con plumas, y en cualquier papel. */
final class HojaCapas extends HojaDxf {
    private final DibujoCapas d; private final boolean hoja;

    HojaCapas(DibujoCapas d, boolean hoja, Ajuste j) { super(new Montaje(), null, d.c.caja(hoja), d.c.nombre, "Plano", j, false); this.d = d; this.hoja = hoja; }

    @Override void dibujo(Canvas k, Paint q, float u, double px, double py) {
        boolean p = d.papel; float f = d.fino; d.papel = true; d.plumas = j.plumas; d.u = u; d.fino = 0.18f * u;
        try { d.pintar(k, hoja, escala * u, px * u, py * u, (float) ancho * u, (float) alto * u); } finally { d.papel = p; d.fino = f; d.u = 1; d.plumas = null; }
    }
}
