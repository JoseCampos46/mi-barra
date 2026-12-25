package com.chepe.chppdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RectF;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission;
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import com.tom_roush.pdfbox.pdmodel.font.PDFont;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode;
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;
import com.tom_roush.pdfbox.util.Matrix;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Todo lo que toca el PDF por dentro (sin volverlo foto): leer el texto, pegar marcas, clave, girar y armar. */
final class Pdf {
    private static boolean listo;

    static synchronized void preparar(Context c) {
        if (!listo) { PDFBoxResourceLoader.init(c.getApplicationContext()); listo = true; }
    }

    static PDDocument abrir(File f, String clave) throws IOException {
        return PDDocument.load(f, clave == null ? "" : clave, MemoryUsageSetting.setupMixed(24L * 1024 * 1024));
    }

    /** El texto de una hoja (0 = la primera), con el sitio de cada letra. */
    static TextoHoja texto(PDDocument d, int hoja) throws IOException {
        final TextoHoja r = new TextoHoja();
        PDFTextStripper s = new PDFTextStripper() {
            @Override protected void writeString(String t, List<TextPosition> ps) {
                for (TextPosition p : ps) {
                    String u = p.getUnicode();
                    if (u == null || u.isEmpty()) continue;
                    float alto = Math.max(p.getHeight(), p.getFontSizeInPt() * 0.5f);
                    r.poner(u, u.trim().isEmpty() ? null : new Letra(p.getX(), p.getY() - alto * 1.3f, Math.max(p.getWidth(), 1), alto * 1.65f));
                }
            }
            @Override protected void writeWordSeparator() { r.poner(" ", null); }
            @Override protected void writeLineSeparator() { r.poner("\n", null); }
            @Override protected void writeParagraphStart() { if (r.texto.length() > 0) r.poner("\n", null); }
        };
        s.setSortByPosition(true);
        s.setStartPage(hoja + 1);
        s.setEndPage(hoja + 1);
        s.writeText(d, new OutputStreamWriter(new java.io.ByteArrayOutputStream()));
        return r;
    }

    /** De la hoja como se ve (arriba-izquierda, hacia abajo) a como la guarda el PDF por dentro. */
    private static Matrix aAdentro(PDPage p) {
        PDRectangle c = p.getCropBox();
        float x = c.getLowerLeftX(), y = c.getLowerLeftY(), w = c.getWidth(), h = c.getHeight();
        switch (((p.getRotation() % 360) + 360) % 360) {
            case 90: return new Matrix(0, 1, 1, 0, x, y);
            case 180: return new Matrix(-1, 0, 0, 1, x + w, y);
            case 270: return new Matrix(0, -1, -1, 0, x + w, y + h);
            default: return new Matrix(1, 0, 0, -1, x, y + h);
        }
    }

    static void color(PDPageContentStream cs, int c, boolean linea) throws IOException {
        float r = Color.red(c) / 255f, g = Color.green(c) / 255f, b = Color.blue(c) / 255f;
        if (linea) cs.setStrokingColor(r, g, b); else cs.setNonStrokingColor(r, g, b);
    }

    /** Pega las marcas en las hojas; el texto del PDF sigue siendo texto. */
    static void pegar(PDDocument d, List<Marca> marcas) throws IOException {
        Map<String, PDImageXObject> imgs = new HashMap<>();
        for (int n = 0; n < d.getNumberOfPages(); n++) {
            boolean hay = false;
            for (Marca m : marcas) if (m.hoja == n) { hay = true; break; }
            if (!hay) continue;
            PDPage pg = d.getPage(n);
            try (PDPageContentStream cs = new PDPageContentStream(d, pg, PDPageContentStream.AppendMode.APPEND, true, true)) {
                cs.transform(aAdentro(pg));
                for (Marca m : marcas) {
                    if (m.hoja != n) continue;
                    if (m.tipo == Marca.RESALTE) {
                        cs.saveGraphicsState();
                        PDExtendedGraphicsState g = new PDExtendedGraphicsState();
                        g.setBlendMode(BlendMode.MULTIPLY);
                        cs.setGraphicsStateParameters(g);
                        color(cs, m.color, false);
                        for (RectF r : m.cuadros) cs.addRect(r.left, r.top, r.width(), r.height());
                        cs.fill();
                        cs.restoreGraphicsState();
                    } else if (m.tipo == Marca.TRAZO) {
                        if (m.puntos.size() < 2) continue;
                        color(cs, m.color, true);
                        cs.setLineWidth(m.grueso); cs.setLineCapStyle(1); cs.setLineJoinStyle(1);
                        cs.moveTo(m.puntos.get(0), m.puntos.get(1));
                        for (int i = 2; i + 1 < m.puntos.size(); i += 2) cs.lineTo(m.puntos.get(i), m.puntos.get(i + 1));
                        if (m.puntos.size() == 2) cs.lineTo(m.puntos.get(0) + 0.1f, m.puntos.get(1));
                        cs.stroke();
                    } else if (m.tipo == Marca.TEXTO) {
                        if (m.tapa) { cs.setNonStrokingColor(1f, 1f, 1f); cs.addRect(m.x, m.y, m.w, m.h); cs.fill(); }
                        color(cs, m.color, false);
                        PDFont f = PDType1Font.HELVETICA;
                        String[] ls = m.texto.split("\n", -1);
                        for (int i = 0; i < ls.length; i++) {
                            String t = soloLatin(f, ls[i]);
                            if (t.isEmpty()) continue;
                            cs.beginText();
                            cs.setFont(f, m.letra);
                            float aqui = f.getStringWidth(t) / 1000f * m.letra, kx = aqui < 0.5f ? 1 : Math.max(0.7f, Math.min(1.35f, m.anchoDe(t) / aqui)); // del mismo ancho que se ve en la pantalla
                            cs.setTextMatrix(new Matrix(kx, 0, 0, -1, m.x + 3, m.y + 2 + m.letra * (1 + i * 1.25f)));
                            cs.showText(t);
                            cs.endText();
                        }
                    } else {
                        PDImageXObject im = imgs.get(m.archivo);
                        if (im == null) {
                            Bitmap b = m.imagen();
                            if (b == null) continue;
                            im = LosslessFactory.createFromImage(d, b);
                            imgs.put(m.archivo, im);
                        }
                        cs.drawImage(im, new Matrix(m.w, 0, 0, -m.h, m.x, m.y + m.h));
                    }
                }
            }
        }
    }

    /** Las casillas llenas, sellos y notas de otros programas no se ven en el lector del celular: aquí se pegan a la hoja. Devuelve cuántas. */
    static int aplanar(PDDocument d) throws IOException {
        int k = 0;
        for (int n = 0; n < d.getNumberOfPages(); n++) {
            PDPage pg = d.getPage(n);
            List<PDAnnotation> as;
            try { as = pg.getAnnotations(); } catch (Exception e) { continue; }
            if (as.isEmpty()) continue;
            java.util.List<PDAnnotation> quedan = new java.util.ArrayList<>();
            PDPageContentStream cs = null;
            try {
                for (PDAnnotation a : as) {
                    String t = String.valueOf(a.getSubtype());
                    PDAppearanceStream ap = null;
                    try { ap = a.getNormalAppearanceStream(); } catch (Exception ignored) {}
                    PDRectangle r = a.getRectangle();
                    if (t.equals("Link") || t.equals("Popup") || a.isHidden() || a.isNoView() || ap == null || r == null || ap.getBBox() == null) { quedan.add(a); continue; }
                    PDRectangle q = ap.getBBox();
                    float[] v = {q.getLowerLeftX(), q.getLowerLeftY(), q.getUpperRightX(), q.getLowerLeftY(), q.getUpperRightX(), q.getUpperRightY(), q.getLowerLeftX(), q.getUpperRightY()};
                    Matrix m = ap.getMatrix(); float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
                    for (int i = 0; i < 8; i += 2) { float x = v[i] * m.getScaleX() + v[i + 1] * m.getShearX() + m.getTranslateX(), y = v[i] * m.getShearY() + v[i + 1] * m.getScaleY() + m.getTranslateY(); x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
                    if (x1 - x0 < 0.01f || y1 - y0 < 0.01f) { quedan.add(a); continue; }
                    float ex = r.getWidth() / (x1 - x0), ey = r.getHeight() / (y1 - y0);
                    if (cs == null) cs = new PDPageContentStream(d, pg, PDPageContentStream.AppendMode.APPEND, true, true);
                    cs.saveGraphicsState();
                    cs.transform(new Matrix(ex, 0, 0, ey, r.getLowerLeftX() - x0 * ex, r.getLowerLeftY() - y0 * ey));
                    cs.drawForm(ap);
                    cs.restoreGraphicsState();
                    k++;
                }
            } finally { if (cs != null) cs.close(); }
            pg.setAnnotations(quedan);
        }
        if (k > 0) d.getDocumentCatalog().setAcroForm(null);
        return k;
    }

    private static String soloLatin(PDFont f, String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            String c = s.substring(i, i + 1);
            if (c.charAt(0) < 32) c = " ";
            try { f.encode(c); b.append(c); } catch (Exception e) { if (!Character.isSurrogate(c.charAt(0))) b.append("?"); }
        }
        return b.toString();
    }

    static void clave(PDDocument d, String clave) throws IOException {
        AccessPermission ap = new AccessPermission();
        StandardProtectionPolicy p = new StandardProtectionPolicy(clave, clave, ap);
        p.setEncryptionKeyLength(128);
        d.protect(p);
    }

    /** Arma un PDF con hojas de otros PDF (quedan con su texto) y con fotos (hoja carta).
     *  lista: [{f:número del archivo, i:hoja, r:giro}] o [{img:base64 jpg}] */
    static void armar(JSONArray lista, Map<Integer, File> archivos, File sale) throws Exception {
        Map<Integer, PDDocument> abiertos = new HashMap<>();
        PDDocument d = new PDDocument(MemoryUsageSetting.setupMixed(24L * 1024 * 1024));
        try {
            for (int k = 0; k < lista.length(); k++) {
                JSONObject o = lista.getJSONObject(k);
                if (o.has("img")) {
                    byte[] j = android.util.Base64.decode(o.getString("img"), android.util.Base64.DEFAULT);
                    BitmapFactory.Options op = new BitmapFactory.Options(); op.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(j, 0, j.length, op);
                    boolean acostada = op.outWidth > op.outHeight;
                    PDPage p = new PDPage(acostada ? new PDRectangle(792, 612) : new PDRectangle(612, 792));
                    d.addPage(p);
                    float W = p.getMediaBox().getWidth(), H = p.getMediaBox().getHeight(), e = Math.min(W / op.outWidth, H / op.outHeight);
                    PDImageXObject im = JPEGFactory.createFromStream(d, new ByteArrayInputStream(j));
                    try (PDPageContentStream cs = new PDPageContentStream(d, p)) {
                        cs.drawImage(im, (W - op.outWidth * e) / 2, (H - op.outHeight * e) / 2, op.outWidth * e, op.outHeight * e);
                    }
                } else {
                    int f = o.getInt("f");
                    PDDocument s = abiertos.get(f);
                    if (s == null) { s = abrir(archivos.get(f), ""); s.setAllSecurityToBeRemoved(true); abiertos.put(f, s); }
                    PDPage v = s.getPage(o.getInt("i"));
                    PDPage p = d.importPage(v);
                    p.setResources(v.getResources());
                    p.setMediaBox(v.getMediaBox()); p.setCropBox(v.getCropBox());
                    p.setRotation(((v.getRotation() + o.optInt("r")) % 360 + 360) % 360);
                }
            }
            d.save(sale);
        } finally {
            d.close();
            for (PDDocument s : abiertos.values()) s.close();
        }
    }
}
