package co.jose.chpcormus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** La canción en estéreo (lado izquierdo y derecho) y lo que Alex le oyó:
 *  la velocidad (golpes por minuto), dónde cae el primer golpe, las partes
 *  (intro, verso, coro, puente, final) y dónde termina cada frase de la voz. */
public class Cancion {
    public static final int SR = 44100;
    /** cada punto de la onda resume 256 muestras */
    public static final int PASO_PICO = 256;

    public short[] L = new short[0], R = new short[0];
    public int n;                      // cuántas muestras tiene (por lado)
    public String nombre = "", ruta = "";
    public float[] picos = new float[0];

    public double bpm = 120, fase0 = 0;   // golpes por minuto y segundo del primer golpe
    public final List<Seccion> secciones = new ArrayList<>();
    public double[] finesFrase = new double[0];

    public interface Progreso { void avance(String que, int pct); }

    public static class Seccion {
        public double t;      // segundo donde empieza
        public int tipo;      // ver NOMBRES
        public Seccion(double t, int tipo) { this.t = t; this.tipo = tipo; }
        public Seccion copia() { return new Seccion(t, tipo); }
    }
    public static final String[] NOMBRES = {"Intro", "Verso", "Coro", "Puente", "Final"};
    public static final int INTRO = 0, VERSO = 1, CORO = 2, PUENTE = 3, FINAL = 4;

    public double duracion() { return n / (double) SR; }
    public double golpe() { return 60.0 / bpm; }

    /** El golpe más cercano a un segundo dado (para el imán). */
    public double alGolpe(double t) {
        double b = golpe();
        return Math.max(0, Math.min(duracion(), fase0 + Math.round((t - fase0) / b) * b));
    }

    /** Qué parte suena en el segundo t. */
    public int seccionEn(double t) {
        int tipo = VERSO;
        for (Seccion s : secciones) { if (s.t <= t + 1e-6) tipo = s.tipo; else break; }
        return tipo;
    }

    // ================================================================== la onda (para dibujar)
    public void hacerPicos() {
        int k = (n + PASO_PICO - 1) / PASO_PICO;
        float[] p = new float[Math.max(1, k)];
        float mx = 1;
        for (int i = 0; i < k; i++) {
            int a = i * PASO_PICO, b = Math.min(n, a + PASO_PICO); int m = 0;
            for (int j = a; j < b; j += 2) { int v = Math.max(Math.abs(L[j]), Math.abs(R[j])); if (v > m) m = v; }
            p[i] = m; if (m > mx) mx = m;
        }
        for (int i = 0; i < k; i++) p[i] /= mx;
        picos = p;
    }

    // ================================================================== Alex escucha
    static final int HOP = 512, NFFT = 1024;

    public void analizar(Progreso pr) {
        if (n < SR * 2) { bpm = 120; fase0 = 0; secciones.clear(); secciones.add(new Seccion(0, VERSO)); finesFrase = new double[0]; return; }
        // ---- golpes (cambios bruscos de sonido)
        int frames = (n - NFFT) / HOP;
        float[] flujo = new float[frames];
        float[] win = new float[NFFT];
        for (int i = 0; i < NFFT; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (NFFT - 1)));
        float[] re = new float[NFFT], im = new float[NFFT], prev = new float[NFFT / 2], act = new float[NFFT / 2];
        Fft fft = new Fft(NFFT);
        int kMax = (int) (8000.0 * NFFT / SR);
        for (int f = 0; f < frames; f++) {
            int o = f * HOP;
            for (int i = 0; i < NFFT; i++) { re[i] = (L[o + i] + R[o + i]) / 65536f * win[i]; im[i] = 0; }
            fft.hacer(re, im);
            float fl = 0;
            for (int k = 1; k < kMax; k++) {
                float mag = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                float l = (float) Math.log(1 + 20 * mag);
                act[k] = l; float d = l - prev[k]; if (d > 0) fl += d;
            }
            flujo[f] = fl;
            float[] t = prev; prev = act; act = t;
            if (pr != null && f % 3000 == 0) pr.avance("Alex escucha el ritmo…", f * 50 / frames);
        }
        float[] oe = quitarMedia(flujo, 20);
        double fps = SR / (double) HOP;
        // ---- velocidad
        int lagMin = (int) Math.floor(fps * 60 / 185), lagMax = (int) Math.ceil(fps * 60 / 68);
        double mejor = -1e18; int mejorLag = (int) (fps * 0.5);
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double s = 0;
            for (int i = lag; i < oe.length; i++) s += oe[i] * oe[i - lag];
            s /= (oe.length - lag);
            double b = 60 * fps / lag;
            double peso = Math.exp(-0.5 * Math.pow(Math.log(b / 120.0) / Math.log(2) / 0.9, 2));
            s *= peso;
            if (s > mejor) { mejor = s; mejorLag = lag; }
        }
        // afinar el período con interpolación parabólica
        double lagFino = mejorLag;
        {
            double a = auto(oe, mejorLag - 1), b = auto(oe, mejorLag), c = auto(oe, mejorLag + 1);
            double den = a - 2 * b + c;
            if (Math.abs(den) > 1e-12) lagFino = mejorLag + 0.5 * (a - c) / den;
        }
        bpm = 60 * fps / lagFino;
        // ---- primer golpe (la fase que más golpes acierta)
        double mejorF = -1e18; double fase = 0;
        int pasos = 64;
        for (int q = 0; q < pasos; q++) {
            double ph = q * lagFino / pasos; double s = 0;
            for (double x = ph; x < oe.length; x += lagFino) { int i = (int) Math.round(x); if (i < oe.length) s += Math.max(0, oe[i]); }
            if (s > mejorF) { mejorF = s; fase = ph; }
        }
        fase0 = (fase * HOP + NFFT * 0.5) / SR;
        fase0 = fase0 % golpe();
        if (pr != null) pr.avance("Alex marca las partes…", 60);
        marcarPartes();
        if (pr != null) pr.avance("Alex busca dónde termina cada frase…", 85);
        buscarFrases();
        if (pr != null) pr.avance("Listo", 100);
    }

    static double auto(float[] x, int lag) {
        if (lag <= 0 || lag >= x.length) return 0;
        double s = 0; for (int i = lag; i < x.length; i++) s += x[i] * x[i - lag]; return s / (x.length - lag);
    }

    static float[] quitarMedia(float[] x, int r) {
        float[] o = new float[x.length]; double acc = 0; int cnt = 0;
        double[] pre = new double[x.length + 1];
        for (int i = 0; i < x.length; i++) pre[i + 1] = pre[i] + x[i];
        double sd = 0;
        for (int i = 0; i < x.length; i++) {
            int a = Math.max(0, i - r), b = Math.min(x.length, i + r + 1);
            double m = (pre[b] - pre[a]) / (b - a);
            o[i] = (float) Math.max(0, x[i] - m);
            sd += o[i] * o[i];
        }
        sd = Math.sqrt(sd / Math.max(1, x.length)) + 1e-9;
        for (int i = 0; i < x.length; i++) o[i] /= sd;
        return o;
    }

    /** Fuerza (RMS) en ventanas de "seg" segundos. */
    public float[] fuerza(double seg) {
        int w = Math.max(1, (int) (seg * SR));
        int k = n / w; float[] e = new float[Math.max(1, k)];
        for (int i = 0; i < k; i++) {
            double s = 0; int a = i * w;
            for (int j = a; j < a + w; j += 4) { double m = (L[j] + R[j]) / 65536.0; s += m * m; }
            e[i] = (float) Math.sqrt(s / (w / 4.0));
        }
        return e;
    }

    /** Alex parte la canción en bloques de 8 golpes y le pone nombre a cada parte por su fuerza. */
    public void marcarPartes() {
        secciones.clear();
        double blq = golpe() * 8;
        while (blq < 6) blq *= 2;
        while (blq > 20) blq /= 2;
        int nb = (int) Math.ceil((duracion() - fase0) / blq);
        if (nb < 3) { secciones.add(new Seccion(0, VERSO)); return; }
        float[] e = fuerza(0.25);
        double[] eb = new double[nb];
        for (int b = 0; b < nb; b++) {
            double t0 = fase0 + b * blq, t1 = Math.min(duracion(), t0 + blq);
            int a = (int) (t0 / 0.25), c = Math.min(e.length, (int) (t1 / 0.25));
            double s = 0; int k = 0; for (int i = a; i < c; i++) { s += e[i]; k++; }
            eb[b] = k > 0 ? s / k : 0;
        }
        double[] ord = eb.clone(); Arrays.sort(ord);
        double alto = ord[(int) (ord.length * 0.62)], bajo = ord[(int) (ord.length * 0.30)];
        int[] tipo = new int[nb];
        for (int b = 0; b < nb; b++) tipo[b] = eb[b] >= alto ? CORO : VERSO;
        // intro: los bloques suaves del comienzo
        for (int b = 0; b < nb && b < 4; b++) { if (eb[b] <= bajo) tipo[b] = INTRO; else break; }
        // final: los bloques suaves del final
        for (int b = nb - 1; b >= 0 && b >= nb - 4; b--) { if (eb[b] <= bajo || b == nb - 1 && eb[b] < alto) tipo[b] = FINAL; else break; }
        // un coro solito de un bloque entre versos se vuelve puente si es más suave que el resto de coros
        for (int b = 1; b < nb - 1; b++)
            if (tipo[b] == CORO && tipo[b - 1] == VERSO && tipo[b + 1] == VERSO) tipo[b] = PUENTE;
        double t = 0; int ult = -1;
        for (int b = 0; b < nb; b++) {
            double t0 = b == 0 ? 0 : fase0 + b * blq;
            if (tipo[b] != ult) { secciones.add(new Seccion(t0, tipo[b])); ult = tipo[b]; }
        }
    }

    /** Fin de frase: donde la voz del centro venía sonando y se cae. */
    public void buscarFrases() {
        int w = SR / 20; // 50 ms
        int k = n / w;
        if (k < 10) { finesFrase = new double[0]; return; }
        float[] c = new float[k];
        // centro (lo que suena igual a los dos lados) menos los lados, más o menos donde vive la voz
        double hp = 0, lp = 0, prevIn = 0;
        double aHp = Math.exp(-2 * Math.PI * 220.0 / SR), aLp = Math.exp(-2 * Math.PI * 3500.0 / SR);
        for (int i = 0; i < k; i++) {
            double s = 0, sl = 0; int a = i * w;
            for (int j = a; j < a + w; j++) {
                double mid = (L[j] + R[j]) / 65536.0, side = (L[j] - R[j]) / 65536.0;
                hp = aHp * (hp + mid - prevIn); prevIn = mid;
                lp = aLp * lp + (1 - aLp) * hp;
                s += lp * lp; sl += side * side;
            }
            double ce = Math.sqrt(s / w) - 0.5 * Math.sqrt(sl / w);
            c[i] = (float) Math.max(0, ce);
        }
        // suavizar
        float[] sm = new float[k];
        for (int i = 0; i < k; i++) { double s = 0; int q = 0; for (int j = Math.max(0, i - 2); j <= Math.min(k - 1, i + 2); j++) { s += c[j]; q++; } sm[i] = (float) (s / q); }
        ArrayList<Double> out = new ArrayList<>();
        int ventana = 80; // 4 s
        int arriba = 0; double ultimo = -10;
        for (int i = 1; i < k; i++) {
            float mx = 1e-6f; for (int j = Math.max(0, i - ventana); j < Math.min(k, i + ventana); j++) mx = Math.max(mx, sm[j]);
            float r = sm[i] / mx;
            if (r > 0.5f) arriba++;
            else if (r < 0.28f) {
                double t = i * 0.05;
                if (arriba >= 12 && t - ultimo > 1.5) { out.add(t); ultimo = t; }
                arriba = 0;
            }
        }
        finesFrase = new double[out.size()];
        for (int i = 0; i < out.size(); i++) finesFrase[i] = out.get(i);
    }

    // ================================================================== cortar, dejar y alargar
    /** Saca [a,b) (en muestras) y lo devuelve (para poder deshacer). */
    public short[][] cortar(int a, int b) {
        a = clamp(a); b = clamp(b); if (b <= a) return new short[][]{new short[0], new short[0]};
        short[] rl = Arrays.copyOfRange(L, a, b), rr = Arrays.copyOfRange(R, a, b);
        int m = n - (b - a);
        short[] nl = new short[m], nr = new short[m];
        System.arraycopy(L, 0, nl, 0, a); System.arraycopy(L, b, nl, a, n - b);
        System.arraycopy(R, 0, nr, 0, a); System.arraycopy(R, b, nr, a, n - b);
        L = nl; R = nr; n = m;
        suavizarUnion(a);
        hacerPicos();
        return new short[][]{rl, rr};
    }

    /** Mete un pedazo en la posición a. */
    public void insertar(int a, short[] pl, short[] pr, boolean suavizar) {
        a = clamp(a); int k = pl.length; int m = n + k;
        short[] nl = new short[m], nr = new short[m];
        System.arraycopy(L, 0, nl, 0, a); System.arraycopy(pl, 0, nl, a, k); System.arraycopy(L, a, nl, a + k, n - a);
        System.arraycopy(R, 0, nr, 0, a); System.arraycopy(pr, 0, nr, a, k); System.arraycopy(R, a, nr, a + k, n - a);
        L = nl; R = nr; n = m;
        if (suavizar) { suavizarUnion(a); suavizarUnion(a + k); }
        hacerPicos();
    }

    /** Deja solo [a,b); devuelve {cabezaL, cabezaR, colaL, colaR} para deshacer. */
    public short[][] dejar(int a, int b) {
        a = clamp(a); b = clamp(b);
        short[][] r = {Arrays.copyOfRange(L, 0, a), Arrays.copyOfRange(R, 0, a), Arrays.copyOfRange(L, b, n), Arrays.copyOfRange(R, b, n)};
        L = Arrays.copyOfRange(L, a, b); R = Arrays.copyOfRange(R, a, b); n = b - a;
        // entrada y salida suaves
        int f = Math.min(n / 4, SR / 100);
        for (int i = 0; i < f; i++) { float g = i / (float) f; L[i] = (short) (L[i] * g); R[i] = (short) (R[i] * g); L[n - 1 - i] = (short) (L[n - 1 - i] * g); R[n - 1 - i] = (short) (R[n - 1 - i] * g); }
        hacerPicos();
        return r;
    }

    /** Deshace "dejar": vuelve a pegar la cabeza y la cola. */
    public void reponer(short[][] r) {
        int m = r[0].length + n + r[2].length;
        short[] nl = new short[m], nr = new short[m];
        System.arraycopy(r[0], 0, nl, 0, r[0].length); System.arraycopy(L, 0, nl, r[0].length, n); System.arraycopy(r[2], 0, nl, r[0].length + n, r[2].length);
        System.arraycopy(r[1], 0, nr, 0, r[1].length); System.arraycopy(R, 0, nr, r[1].length, n); System.arraycopy(r[3], 0, nr, r[1].length + n, r[3].length);
        L = nl; R = nr; n = m;
        hacerPicos();
    }

    int clamp(int x) { return Math.max(0, Math.min(n, x)); }

    /** Pule la unión de dos pedazos (10 ms) para que no suene un "tac". */
    void suavizarUnion(int p) {
        int f = SR / 100;
        int a = Math.max(1, p - f), b = Math.min(n - 1, p + f);
        if (b - a < 4) return;
        // mezcla lineal entre el valor de antes y el de después alrededor del punto
        float l0 = L[a - 1], r0 = R[a - 1];
        for (int i = a; i < b; i++) {
            float g = (i - a) / (float) (b - a);
            float w = (float) (0.5 - 0.5 * Math.cos(Math.PI * g));
            // atenuar un poco en la mitad y volver: suaviza saltos
            float dip = 1f - 0.35f * (float) Math.sin(Math.PI * g);
            L[i] = (short) (L[i] * dip); R[i] = (short) (R[i] * dip);
        }
    }
}
