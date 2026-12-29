package co.jose.chpdxf;

/** v10.2 · Una cosa del plano, lista para corregirla: un tramo, un letrero o un grupo. */
public final class Suelto {
    public String capa = "0"; public int color;      // color 0 = el de su capa
    public double[] guiones; public double grosor; public int seguida;   // seguida: tramos de una misma polilínea
    public Curva curva; public boolean vuelta;       // vuelta = círculo completo
    public Trazo letra; public Grupo grupo;
}
