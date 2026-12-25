package co.jose.chpdiscoteca;

/** Una canción del celular. El archivo nunca se mueve ni se cambia. */
public class Cancion {
    public long id;
    public String ruta = "", carpeta = "", titulo = "", artista = "", album = "", ritmo = "";
    public int anio;          // 0 = no se sabe
    public long duracion;     // milisegundos
    public long agregada;     // segundos
    public long peso;
    public boolean duda;      // el ritmo se adivinó: sale en amarillo
    public int veces;         // cuántas veces se ha oído
    public boolean favorita;

    public String quien() { return artista.isEmpty() ? "Sin cantante" : artista; }
    public String epoca() { return anio < 1900 ? "Sin fecha" : anio < 1950 ? "Antes de 1950" : anio < 2000 ? "Años " + (anio / 10 % 10) + "0" : anio < 2010 ? "Años 2000" : anio < 2020 ? "Años 2010" : "De 2020 para acá"; }
    public String tiempo() { return tiempo(duracion); }
    public static String tiempo(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
