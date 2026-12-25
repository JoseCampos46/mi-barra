package com.chepe.chppdf;

import android.graphics.RectF;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** El texto de una hoja: cada carácter del texto con su sitio (null si es un espacio o un cambio de renglón). */
final class TextoHoja {
    final StringBuilder texto = new StringBuilder();
    final ArrayList<Letra> letras = new ArrayList<>();
    boolean reconocido; // salió de una foto (hoja escaneada)
    private String plano;

    void poner(String s, Letra l) {
        for (int i = 0; i < s.length(); i++) {
            texto.append(s.charAt(i));
            letras.add(l == null ? null : s.length() == 1 ? l : new Letra(l.x + l.w * i / s.length(), l.y, l.w / s.length(), l.h));
        }
    }

    int conSitio() { int n = 0; for (Letra l : letras) if (l != null) n++; return n; }

    /** Sin tildes y en minúscula, con el MISMO largo del texto (para encontrar «camion» en «Camión»). */
    static String plano(CharSequence t) {
        StringBuilder b = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || c == 0xA0) { b.append(' '); continue; }
            if (c > 127) {
                String n = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD);
                c = n.isEmpty() ? c : n.charAt(0);
            }
            String m = String.valueOf(c).toLowerCase(Locale.ROOT);
            b.append(m.length() == 1 ? m.charAt(0) : c);
        }
        return b.toString();
    }

    /** Dónde está la palabra: pares {desde, hasta}. */
    List<int[]> buscar(String que) {
        List<int[]> r = new ArrayList<>();
        String q = plano(que).trim();
        if (q.isEmpty()) return r;
        if (plano == null || plano.length() != texto.length()) plano = plano(texto);
        int i = 0;
        while ((i = plano.indexOf(q, i)) >= 0) { r.add(new int[]{i, i + q.length()}); i += q.length(); }
        return r;
    }

    /** Los rectángulos que tapan ese pedazo de texto, uno por renglón. */
    List<RectF> cuadros(int desde, int hasta) {
        List<RectF> r = new ArrayList<>();
        RectF a = null;
        for (int i = Math.max(0, desde); i < Math.min(hasta, letras.size()); i++) {
            Letra l = letras.get(i);
            if (l == null) { if (texto.charAt(i) == '\n') a = null; continue; }
            RectF b = new RectF(l.x, l.y, l.x + l.w, l.y + l.h);
            if (a != null && Math.abs(a.centerY() - b.centerY()) < Math.max(a.height(), b.height()) * 0.6f && b.left > a.left - 2) a.union(b);
            else { a = b; r.add(a); }
        }
        return r;
    }

    /** La letra más cercana a ese punto (-1 si la hoja no tiene texto). */
    int cerca(float x, float y) {
        int mejor = -1; float dm = Float.MAX_VALUE;
        for (int i = 0; i < letras.size(); i++) {
            Letra l = letras.get(i);
            if (l == null) continue;
            float dx = x < l.x ? l.x - x : x > l.x + l.w ? x - l.x - l.w : 0;
            float dy = y < l.y ? l.y - y : y > l.y + l.h ? y - l.y - l.h : 0;
            float d = dx + dy * 4; // primero el renglón, luego la letra
            if (d < dm) { dm = d; mejor = i; }
        }
        return mejor;
    }

    int[] palabra(int i) {
        int a = i, b = i + 1;
        while (a > 0 && !Character.isWhitespace(texto.charAt(a - 1))) a--;
        while (b < texto.length() && !Character.isWhitespace(texto.charAt(b))) b++;
        return new int[]{a, b};
    }

    /** Parte la hoja en frases para leerlas en voz alta. */
    List<int[]> frases() {
        List<int[]> r = new ArrayList<>();
        int n = texto.length(), a = 0;
        for (int i = 0; i < n; i++) {
            char c = texto.charAt(i);
            boolean fin = false;
            char sig = i + 1 < n ? texto.charAt(i + 1) : '\n';
            if ((c == '.' || c == '?' || c == '!' || c == ';' || c == ':') && Character.isWhitespace(sig)) fin = true;
            else if (c == '\n' && i + 1 < n && texto.charAt(i + 1) == '\n') fin = true;
            else if (i - a > 220 && Character.isWhitespace(c)) fin = true;
            if (fin || i == n - 1) {
                if (hayLetras(a, i + 1)) r.add(new int[]{a, i + 1});
                a = i + 1;
            }
        }
        return r;
    }

    private boolean hayLetras(int a, int b) {
        for (int i = a; i < b; i++) if (Character.isLetterOrDigit(texto.charAt(i))) return true;
        return false;
    }

    String pedazo(int a, int b) { return texto.substring(Math.max(0, a), Math.min(texto.length(), b)); }

    /** Para leer: une los renglones cortados y las palabras partidas con guion. */
    static String paraLeer(String s) {
        return s.replaceAll("([\\p{L}])-\\n([\\p{Ll}])", "$1$2").replace('\n', ' ').replaceAll("[ \\t]+", " ").trim();
    }
}
