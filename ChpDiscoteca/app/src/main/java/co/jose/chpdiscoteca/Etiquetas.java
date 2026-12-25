package co.jose.chpdiscoteca;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee el año y el ritmo dentro del MP3 (etiqueta ID3), porque Android no reconoce todas las formas de escribirlos. */
public class Etiquetas {
    public int anio;
    public String ritmo = "";
    static final Pattern ANIO = Pattern.compile("(19[0-9]{2}|20[0-9]{2})");

    public static Etiquetas leer(InputStream entrada) {
        Etiquetas e = new Etiquetas();
        int original = 0;
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(entrada, 16384))) {
            byte[] h = new byte[10];
            in.readFully(h);
            if (h[0] != 'I' || h[1] != 'D' || h[2] != '3') return e;
            int v = h[3], total = suave(h, 6), leido = 0;
            boolean corto = v == 2;
            if (!corto && (h[5] & 0x40) != 0) { byte[] x = new byte[4]; in.readFully(x); int t = v == 4 ? suave(x, 0) - 4 : grande(x, 0, 4); saltar(in, t); leido += t + 4; }
            int cab = corto ? 6 : 10;
            while (leido + cab < total) {
                byte[] f = new byte[cab];
                in.readFully(f);
                if (f[0] == 0) break;
                String id = new String(f, 0, corto ? 3 : 4, StandardCharsets.ISO_8859_1);
                int t = corto ? grande(f, 3, 3) : v == 4 ? suave(f, 4) : grande(f, 4, 4);
                if (t < 0 || t > total - leido) break;
                leido += cab + t;
                boolean sirve = id.equals("TDRC") || id.equals("TYER") || id.equals("TYE") || id.equals("TDRL") || id.equals("TDOR") || id.equals("TORY") || id.equals("TOR") || id.equals("TCON") || id.equals("TCO");
                if (!sirve || t < 2 || t > 2000) { saltar(in, t); continue; }
                byte[] d = new byte[t];
                in.readFully(d);
                Charset c = d[0] == 1 ? StandardCharsets.UTF_16 : d[0] == 2 ? StandardCharsets.UTF_16BE : d[0] == 3 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
                String s = new String(d, 1, t - 1, c).replace('\0', ' ').trim();
                if (id.startsWith("TCO")) { e.ritmo = s; continue; }
                Matcher m = ANIO.matcher(s);
                if (!m.find()) continue;
                int y = Integer.parseInt(m.group(1));
                if (id.equals("TDOR") || id.startsWith("TOR")) original = y; else if (e.anio == 0) e.anio = y;
            }
        } catch (Exception ignored) { }
        if (original > 0) e.anio = original;   // el año del disco original vale más que el de la recopilación
        return e;
    }
    static int suave(byte[] b, int p) { return (b[p] & 127) << 21 | (b[p + 1] & 127) << 14 | (b[p + 2] & 127) << 7 | b[p + 3] & 127; }
    static int grande(byte[] b, int p, int n) { int r = 0; for (int i = 0; i < n; i++) r = r << 8 | b[p + i] & 255; return r; }
    static void saltar(DataInputStream in, int n) throws Exception { while (n > 0) { int k = in.skipBytes(n); if (k <= 0) throw new Exception("fin"); n -= k; } }
}
