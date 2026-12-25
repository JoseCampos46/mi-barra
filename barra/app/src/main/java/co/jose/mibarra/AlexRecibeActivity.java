package co.jose.mibarra;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Versión 87: Alex entrega aquí las notas y las listas de compras. Guarda y se cierra sola, sin mostrar nada.
 *  Solo puede agregar hojas de Alex («alex_…»): no toca ni lee las suyas. */
public class AlexRecibeActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { guardar(getIntent()); } catch (Throwable ignored) {}
        finish();
    }

    private void guardar(Intent i) throws Exception {
        String tipo = i.getStringExtra("tipo"), id = i.getStringExtra("id"), titulo = i.getStringExtra("titulo"), texto = i.getStringExtra("texto");
        if (texto == null || texto.length() > 200000 || id == null || !id.matches("alex_[a-z0-9]{1,30}")) return;
        titulo = titulo == null ? "Alex" : titulo.replace('\n', ' ').trim();
        boolean compras = "compras".equals(tipo);
        File dir = new File(getFilesDir(), compras ? "listas" : "notas");
        dir.mkdirs();
        File f = new File(dir, id + ".txt");
        String todo;
        if (compras) todo = titulo + "\n" + texto;
        else {
            String antes = "";
            if (i.getBooleanExtra("sumar", false) && f.exists()) {
                String v = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                int k = v.indexOf(NotasActivity.SEPARADOR + "\n");
                if (k >= 0) antes = "\n" + v.substring(k + NotasActivity.SEPARADOR.length() + 1);
            }
            todo = titulo + "\n" + NotasActivity.SEPARADOR + "\n" + texto + antes;   // lo último queda de primero
        }
        File tmp = new File(dir, id + ".tmp");
        Files.write(tmp.toPath(), todo.getBytes(StandardCharsets.UTF_8));
        if (!tmp.renameTo(f)) tmp.delete();
    }
}
