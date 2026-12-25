package co.jose.miinventor;

/**
 * v8.8 · Cuentas del teclado: + − × ÷ ( ) y la barra «/» para pulgadas (3/8 → 9.525 mm).
 */
final class Formula2 {
    private final String s;
    private int i;

    private Formula2(String s) { this.s = s; }

    static double eval(String t) throws Exception {
        String x = t.replace(" ", "").replace("mm", "").replace("°", "").replace("−", "-").replace("×", "*").replace("x", "*").replace("X", "*");
        if (x.isEmpty()) throw new Exception("vacío");
        Formula2 f = new Formula2(x);
        double v = f.suma();
        if (f.i != x.length()) throw new Exception("sobra «" + x.substring(f.i) + "»");
        return v;
    }

    private char ver() { return i < s.length() ? s.charAt(i) : 0; }

    private double suma() throws Exception {
        double v = prod();
        while (true) {
            char c = ver();
            if (c == '+') { i++; v += prod(); }
            else if (c == '-') { i++; v -= prod(); }
            else return v;
        }
    }

    private double prod() throws Exception {
        double v = factor();
        while (true) {
            char c = ver();
            if (c == '*') { i++; v *= factor(); }
            else if (c == '÷') { i++; double d = factor(); if (d == 0) throw new Exception("÷0"); v /= d; }
            else return v;
        }
    }

    private double factor() throws Exception {
        char c = ver();
        if (c == '-') { i++; return -factor(); }
        if (c == '+') { i++; return factor(); }
        if (c == '(') {
            i++;
            double v = suma();
            if (ver() != ')') throw new Exception("falta )");
            i++;
            return v;
        }
        double a = numero();
        if (ver() == '/') {   // fracción de pulgada
            i++;
            double b = numero();
            if (b == 0) throw new Exception("/0");
            return a / b * 25.4;
        }
        return a;
    }

    private double numero() throws Exception {
        int k = i;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
        if (k == i) throw new Exception("número");
        return Double.parseDouble(s.substring(k, i));
    }
}
