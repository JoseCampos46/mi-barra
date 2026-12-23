package co.jose.chpcormus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Con la voz ya separada, Alex marca mejor las partes: donde no canta al principio es la intro,
 *  al final es el final, en el medio sin voz es el puente, y con voz: lo más fuerte es el coro. */
public final class Partes {
    private Partes() { }

    public static List<Cancion.Seccion> marcar(Cancion c, List<NotasIA.Nota> mel) {
        double dur = c.duracion(), golpe = c.golpe();
        double blq = golpe * 8; while (blq < 6) blq *= 2; while (blq > 16) blq /= 2;
        int nb = (int) Math.ceil((dur - c.fase0) / blq);
        ArrayList<Cancion.Seccion> out = new ArrayList<>();
        if (nb < 3) { out.add(new Cancion.Seccion(0, Cancion.VERSO)); return out; }
        double[] voz = new double[nb], fuerza = new double[nb];
        for (NotasIA.Nota n : mel) {
            for (int b = 0; b < nb; b++) {
                double a = b == 0 ? 0 : c.fase0 + b * blq, z = c.fase0 + (b + 1) * blq;
                double s = Math.max(a, n.t0), e = Math.min(z, n.t1);
                if (e > s) voz[b] += (e - s) / blq;
            }
        }
        float[] f = c.fuerza(0.25);
        for (int b = 0; b < nb; b++) {
            double a = b == 0 ? 0 : c.fase0 + b * blq, z = Math.min(dur, c.fase0 + (b + 1) * blq);
            int i0 = (int) (a / 0.25), i1 = Math.min(f.length, (int) (z / 0.25));
            double s = 0; int k = 0; for (int i = i0; i < i1; i++) { s += f[i]; k++; }
            fuerza[b] = k > 0 ? s / k : 0;
        }
        boolean[] canta = new boolean[nb];
        for (int b = 0; b < nb; b++) canta[b] = voz[b] > 0.15;
        int[] tipo = new int[nb];
        int pri = 0; while (pri < nb && !canta[pri]) pri++;
        int ult = nb - 1; while (ult >= 0 && !canta[ult]) ult--;
        // fuerza de los bloques que cantan: el 40 % más fuerte es coro
        ArrayList<Double> fv = new ArrayList<>();
        for (int b = 0; b < nb; b++) if (canta[b]) fv.add(fuerza[b]);
        double[] o = new double[fv.size()]; for (int i = 0; i < o.length; i++) o[i] = fv.get(i); Arrays.sort(o);
        double umbral = o.length > 0 ? o[(int) (o.length * 0.6)] : 1e9;
        for (int b = 0; b < nb; b++) {
            if (b < pri) tipo[b] = Cancion.INTRO;
            else if (b > ult) tipo[b] = Cancion.FINAL;
            else if (!canta[b]) tipo[b] = Cancion.PUENTE;
            else tipo[b] = fuerza[b] >= umbral ? Cancion.CORO : Cancion.VERSO;
        }
        // un verso o coro solitario entre dos del otro tipo se une (que no brinque tanto)
        for (int b = 1; b < nb - 1; b++)
            if ((tipo[b] == Cancion.CORO || tipo[b] == Cancion.VERSO) && tipo[b - 1] == tipo[b + 1] && tipo[b - 1] != tipo[b]
                    && (tipo[b - 1] == Cancion.CORO || tipo[b - 1] == Cancion.VERSO)) tipo[b] = tipo[b - 1];
        int ant = -1;
        for (int b = 0; b < nb; b++) {
            double t0 = b == 0 ? 0 : c.fase0 + b * blq;
            // la intro termina justo un poquito antes de la primera nota cantada
            if (b == pri && pri > 0 && !mel.isEmpty()) t0 = Math.max(t0 - blq * 0.0, Math.min(t0, mel.get(0).t0 - 0.3));
            if (tipo[b] != ant) { out.add(new Cancion.Seccion(t0, tipo[b])); ant = tipo[b]; }
        }
        return out;
    }

    /** Qué tanto canta en [t0,t1) según las notas (0..1). */
    public static float vozEn(List<NotasIA.Nota> mel, double t0, double t1) {
        double s = 0;
        for (NotasIA.Nota n : mel) { double a = Math.max(t0, n.t0), b = Math.min(t1, n.t1); if (b > a) s += b - a; }
        return (float) Math.min(1, s / Math.max(0.1, t1 - t0) * 2);
    }
}
