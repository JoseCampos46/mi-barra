package co.jose.miinventor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import co.jose.chpdxf.Curva;
import co.jose.chpdxf.Escritor;

/** v10 · El Plano guardado en DXF: AutoCAD lo ve dibujado, y ChpWork recupera además las cotas y los amarres. */
final class PlanoDxf {
    static final String MARCA = "CHPPLANO|";
    private PlanoDxf() { }

    static String escribir(Plan2 p) throws Exception {
        Escritor.Extra x = new Escritor.Extra(); ByteArrayOutputStream o = new ByteArrayOutputStream(); try (DeflaterOutputStream z = new DeflaterOutputStream(o)) { z.write(p.json().getBytes(StandardCharsets.UTF_8)); }
        String b = Base64.getEncoder().encodeToString(o.toByteArray()); for (int i = 0; i < b.length(); i += 200) x.notas.add(MARCA + b.substring(i, Math.min(b.length(), i + 200)));
        x.capas.add("DIBUJO"); x.capas.add("COTAS"); x.capas.add("TEXTOS"); double[] k = p.caja(); double tam = k == null ? 3 : Math.max(1.5, Math.max(k[2] - k[0], k[3] - k[1]) / 90);
        for (Plan2.Ent e : p.ents.values()) { if (e.oculta) continue; if (e.rect()) for (int s = 0; s < 4; s++) { double[] l = p.linea(new Plan2.Ref(e.id, s)); x.curva(Curva.recta(l[0], l[1], l[2], l[3]), "DIBUJO"); } else if (e.tipo == Plan2.LIN) x.curva(Curva.recta(e.v[0], e.v[1], e.v[2], e.v[3]), "DIBUJO"); else if (e.tipo == Plan2.CIR) { x.curva(Curva.arco(e.v[0], e.v[1], e.v[2], 0, Math.PI), "DIBUJO"); x.curva(Curva.arco(e.v[0], e.v[1], e.v[2], Math.PI, Math.PI), "DIBUJO"); } else if (e.tipo == Plan2.ARC) x.curva(Plan2.arco(e), "DIBUJO"); else if (e.tipo == Plan2.TXT) x.texto(e.txt, e.v[0], e.v[1], e.alto, 0, "TEXTOS", false); }
        int n = 0; for (Plan2.Amarre a : p.amarres) { if (!a.cota()) continue; Plan2.Cota c = p.cota(a); if (c == null) continue; String nom = "COTA_" + (++n); x.bloque(nom); for (double[] r : c.rayas) if (Math.hypot(r[2] - r[0], r[3] - r[1]) > 1e-6) x.curva(Curva.recta(r[0], r[1], r[2], r[3]), "COTAS"); if (c.arco != null) x.curva(Curva.arco(c.arco[0], c.arco[1], c.arco[2], c.arco[3], c.arco[4]), "COTAS"); x.texto(a.valor(), c.tx - Math.sin(c.giro) * tam * 0.9, c.ty + Math.cos(c.giro) * tam * 0.9, tam, Math.toDegrees(c.giro), "COTAS", true); x.finBloque(nom, "COTAS"); }
        return Escritor.montaje(p.montaje(), x);
    }

    /** null si el archivo no es un Plano de ChpWork. */
    static Plan2 leer(String t) throws Exception {
        int i = t.indexOf(MARCA); if (i < 0) return null; StringBuilder b = new StringBuilder();
        while (i >= 0) { int f = i; while (f < t.length() && t.charAt(f) != '\n' && t.charAt(f) != '\r') f++; b.append(t, i + MARCA.length(), f); i = t.indexOf(MARCA, f); }
        ByteArrayOutputStream o = new ByteArrayOutputStream(); try (InputStream z = new InflaterInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(b.toString())))) { byte[] q = new byte[16384]; int n; while ((n = z.read(q)) > 0) o.write(q, 0, n); }
        return Plan2.deJson(new String(o.toByteArray(), StandardCharsets.UTF_8));
    }
}
