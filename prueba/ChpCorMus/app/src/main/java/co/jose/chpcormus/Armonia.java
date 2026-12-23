package co.jose.chpcormus;

import java.util.ArrayList;
import java.util.List;

/** Alex oye la música sin la voz: los acordes de cada golpe, la línea del bajo, el tono
 *  de la canción y qué instrumentos suenan en cada parte. */
public final class Armonia {
    public static final String[] NOTAS = {"Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"};

    public static class Acorde {
        public double t; public int raiz; public boolean menor; public int bajo;
        public Acorde(double t, int r, boolean m, int b) { this.t = t; raiz = r; menor = m; bajo = b; }
        public String nombre() { return NOTAS[raiz] + (menor ? "m" : ""); }
    }

    /** Un acorde por golpe (luego se juntan los iguales). nota = salida de la IA sobre la pista. */
    public static List<Acorde> acordes(float[][] nota, double bpm, double fase0, double dur) {
        double golpe = 60.0 / bpm;
        ArrayList<Acorde> out = new ArrayList<>();
        int nb = (int) ((dur - fase0) / golpe);
        double[][] ch = new double[nb][12]; int[] bajo = new int[nb];
        for (int b = 0; b < nb; b++) {
            int a = (int) ((fase0 + b * golpe) * NotasIA.FPS), c = Math.min(nota.length, (int) ((fase0 + (b + 1) * golpe) * NotasIA.FPS));
            double[] bajoP = new double[88];
            for (int f = a; f < c; f++) for (int p = 0; p < 88; p++) {
                float v = nota[f][p]; if (v < 0.25f) continue;
                int midi = p + 21; double w = v * (midi < 48 ? 1.5 : 1.0);
                ch[b][midi % 12] += w;
                if (midi < 55) bajoP[p] += v;
            }
            int bb = -1; double bm = 0.5 * Math.max(1, c - a) * 0.3;
            for (int p = 0; p < 88; p++) if (bajoP[p] > bm) { bb = p + 21; break; }
            bajo[b] = bb;
        }
        // plantillas mayor / menor
        int[] mejor = new int[nb]; double[][] punt = new double[nb][24];
        for (int b = 0; b < nb; b++) {
            double nn = 1e-9; for (int k = 0; k < 12; k++) nn += ch[b][k] * ch[b][k]; nn = Math.sqrt(nn);
            for (int r = 0; r < 12; r++) for (int mm = 0; mm < 2; mm++) {
                int t3 = (r + (mm == 1 ? 3 : 4)) % 12, t5 = (r + 7) % 12;
                double s = (ch[b][r] * 1.0 + ch[b][t3] * 0.8 + ch[b][t5] * 0.8) / (nn * Math.sqrt(1 + 0.64 + 0.64));
                if (bajo[b] >= 0 && bajo[b] % 12 == r) s += 0.08;
                punt[b][r * 2 + mm] = s;
            }
        }
        // camino más probable (cambiar cuesta un poco: los acordes duran)
        double cambio = 0.12;
        double[] dp = new double[24]; int[][] de = new int[nb][24];
        for (int b = 0; b < nb; b++) {
            double[] nd = new double[24];
            double mejorAnt = -1e9; int iMejor = 0;
            if (b > 0) for (int k = 0; k < 24; k++) if (dp[k] > mejorAnt) { mejorAnt = dp[k]; iMejor = k; }
            for (int k = 0; k < 24; k++) {
                if (b == 0) { nd[k] = punt[b][k]; continue; }
                double quedar = dp[k], saltar = mejorAnt - cambio;
                if (quedar >= saltar) { nd[k] = quedar + punt[b][k]; de[b][k] = k; } else { nd[k] = saltar + punt[b][k]; de[b][k] = iMejor; }
            }
            dp = nd;
        }
        if (nb == 0) return out;
        int k = 0; for (int q = 1; q < 24; q++) if (dp[q] > dp[k]) k = q;
        for (int b = nb - 1; b >= 0; b--) { mejor[b] = k; k = de[b][k]; }
        for (int b = 0; b < nb; b++) {
            double s = 0; for (int q = 0; q < 12; q++) s += ch[b][q];
            if (s < 1e-3) continue;   // silencio
            if (out.isEmpty() || out.get(out.size() - 1).raiz * 2 + (out.get(out.size() - 1).menor ? 1 : 0) != mejor[b])
                out.add(new Acorde(fase0 + b * golpe, mejor[b] / 2, mejor[b] % 2 == 1, bajo[b]));
        }
        return out;
    }

    /** Tono de la canción (Krumhansl). Devuelve {raiz, menor?1:0}. */
    public static int[] tono(List<Acorde> acordes, double dur, List<NotasIA.Nota> melodia) {
        double[] ch = new double[12];
        for (int i = 0; i < acordes.size(); i++) {
            Acorde a = acordes.get(i); double d = (i + 1 < acordes.size() ? acordes.get(i + 1).t : dur) - a.t;
            ch[a.raiz] += d; ch[(a.raiz + (a.menor ? 3 : 4)) % 12] += d * 0.8; ch[(a.raiz + 7) % 12] += d * 0.8;
        }
        double tm = 0; for (NotasIA.Nota n : melodia) tm += n.dur();
        double tc = 0; for (double v : ch) tc += v;
        if (tm > 0) for (NotasIA.Nota n : melodia) ch[n.midi % 12] += n.dur() * tc / tm * 0.6;
        double[] may = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
        double[] men = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};
        double best = -9; int br = 0, bm = 0;
        for (int r = 0; r < 12; r++) for (int m = 0; m < 2; m++) {
            double[] pf = m == 0 ? may : men; double c = corr(ch, pf, r);
            if (c > best) { best = c; br = r; bm = m; }
        }
        return new int[]{br, bm};
    }

    static double corr(double[] x, double[] p, int r) {
        double mx = 0, mp = 0; for (int i = 0; i < 12; i++) { mx += x[i]; mp += p[i]; } mx /= 12; mp /= 12;
        double s = 0, sx = 0, sp = 0;
        for (int i = 0; i < 12; i++) { double a = x[(i + r) % 12] - mx, b = p[i] - mp; s += a * b; sx += a * a; sp += b * b; }
        return s / Math.sqrt(sx * sp + 1e-12);
    }

    /** Qué tanto suena cada cosa (0..1) en [t0,t1): voz, batería, bajo, armonía. */
    public static float[] instrumentos(short[] pL, short[] pR, short[] vL, short[] vR, float[][] notaPista, double t0, double t1) {
        int SR = 44100; int a = (int) (t0 * SR), b = (int) Math.min(pL.length, t1 * SR);
        if (b - a < SR / 2) return new float[4];
        double ev = 0, ep = 0, eb = 0, perc = 0; double lp = 0, prevHi = 0, hp = 0, prevX = 0;
        double aLp = Math.exp(-2 * Math.PI * 150.0 / SR), aHp = Math.exp(-2 * Math.PI * 5000.0 / SR);
        int cnt = 0; double hiFrame = 0; int frames = 0; double flux = 0;
        for (int i = a; i < b; i += 2) {
            double x = (pL[i] + pR[i]) / 65536.0, v = (vL[i] + vR[i]) / 65536.0;
            ev += v * v; ep += x * x;
            lp = aLp * lp + (1 - aLp) * x; eb += lp * lp;
            hp = aHp * (hp + x - prevX); prevX = x; hiFrame += hp * hp;
            cnt++;
            if (cnt % 256 == 0) { double e = Math.sqrt(hiFrame / 256); if (e > prevHi * 1.8 && e > 0.004) flux++; prevHi = e; hiFrame = 0; frames++; }
        }
        float voz = (float) Math.min(1, Math.sqrt(ev / Math.max(1e-12, ep + ev)) * 2.2);
        float bajo = (float) Math.max(0, Math.min(1, (Math.sqrt(eb / Math.max(1e-12, ep)) - 0.15) / 0.35));
        double segs = (b - a) / (double) SR;
        float bat = (float) Math.min(1, flux / segs / 4.0);
        double poli = 0; int nf = 0;
        int fa = (int) (t0 * NotasIA.FPS), fb = Math.min(notaPista.length, (int) (t1 * NotasIA.FPS));
        for (int f = fa; f < fb; f++) { int c = 0; for (int p = 0; p < 88; p++) if (notaPista[f][p] > 0.4f) c++; poli += c; nf++; }
        float arm = (float) Math.min(1, nf > 0 ? poli / nf / 3.0 : 0);
        return new float[]{voz, bat, bajo, arm};
    }
}
