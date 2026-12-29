package co.jose.miinventor;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.*;

import org.junit.*;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.io.*;
import java.util.*;

import co.jose.chpdxf.*;

@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class Prueba {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation(); final Context c = in.getTargetContext(); final UiDevice u = UiDevice.getInstance(in);
    void pantallazo(String n) throws Exception { SystemClock.sleep(900); File d = new File(c.getFilesDir(), "prueba"); d.mkdirs(); Bitmap b = in.getUiAutomation().takeScreenshot(); if (b != null) try (FileOutputStream o = new FileOutputStream(new File(d, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    void copiar(String de, File a) throws Exception { a.getParentFile().mkdirs(); try (InputStream i = in.getContext().getAssets().open(de); FileOutputStream o = new FileOutputStream(a)) { byte[] b = new byte[65536]; int k; while ((k = i.read(b)) > 0) o.write(b, 0, k); } }
    UiObject2 hay(BySelector s) { UiObject2 o = u.wait(Until.findObject(s), 15000); if (o == null) try { pantallazo("falla_" + System.currentTimeMillis() % 100000); u.dumpWindowHierarchy(new File(c.getFilesDir(), "prueba/falla.xml")); } catch (Exception e) { throw new RuntimeException(e); } assertNotNull("No salió: " + s, o); return o; }
    void toque(String t) { hay(By.text(t)).click(); u.waitForIdle(1500); }
    static String texto(File f) throws Exception { return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"); }
    File matriz() throws Exception { File a = new File(c.getFilesDir(), "Perfil 4425.dxf"), t = new File(c.getCacheDir(), "m.dxf"); copiar("muestra_matriz.dxf", t); Montaje m = Lector.leer(texto(t), "Perfil 4425"); try (FileOutputStream o = new FileOutputStream(a)) { o.write(Escritor.pieza(m.bloques.get(0)).getBytes("UTF-8")); } return a; }
    void abrir(File f) { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.fromFile(f)).setClass(c, VisorDxf.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); }
    int[] piso() { return piso(0.88); }
    int[] piso(double desde) { Bitmap b = in.getUiAutomation().takeScreenshot().copy(Bitmap.Config.ARGB_8888, false); int x = b.getWidth() / 2 + 90; for (int y = (int) (b.getHeight() * desde) - 60; y > b.getHeight() * 0.2; y--) if ((b.getPixel(x, y) & 0xFF) < 90) return new int[]{x, y - 4}; return new int[]{x, b.getHeight() / 2}; }

    @Test public void a_plano() throws Exception {
        File f = new File(c.getFilesDir(), "Marco 4425.dxf"); copiar("muestra_plano.dxf", f); abrir(f); hay(By.textStartsWith("Marco 4425 · plano")); pantallazo("01_plano"); toque("Capas"); pantallazo("02_capas"); hay(By.desc("Capa EJES")).click(); toque("Listo"); pantallazo("03_sin_ejes");
        toque("Enviar"); hay(By.text("¿Cómo lo enviamos?")); pantallazo("04_enviar"); u.pressBack(); toque("Piezas"); hay(By.text("Extruir")); pantallazo("05_piezas"); u.pressBack(); hay(By.text("Piezas")); pantallazo("06_volvio");
    }

    @Test public void b_matriz() throws Exception {
        abrir(matriz()); hay(By.text("Extruir")); pantallazo("11_matriz"); int[] p = piso(); u.click(p[0], p[1]); pantallazo("12_tocada"); u.click(p[0], p[1]); pantallazo("13_otra_vez");
        toque("Enviar"); hay(By.text("¿Cómo lo enviamos?")); pantallazo("14_enviar"); u.pressBack(); toque("Plano"); SystemClock.sleep(2500); pantallazo("15_en_el_plano"); p = piso(0.72); u.click(p[0], p[1]); pantallazo("16_plano_tocado");
    }

    @Test public void c_extruir() throws Exception { abrir(matriz()); String s = Escritor.contorno(Lector.leer(texto(matriz()), "x").bloques.get(0)); assertFalse(s.contains("COTAS")); toque("Extruir"); SystemClock.sleep(5000); pantallazo("21_extruir"); }

    @Test public void e_muchasVeces() throws Exception { for (int i = 0; i < 12; i++) { abrir(matriz()); hay(By.text("Extruir")); if (i % 3 == 0) { toque("Plano"); SystemClock.sleep(900); } } }

    @Test public void d_guardarEnElPlano() throws Exception {
        Montaje m = Lector.leer(texto(matriz()), "x"); assertEquals(20, m.bloques.get(0).cotas.size()); Plan2 p = new Plan2(); p.nombre = "x"; p.bloque(m.bloques.get(0), M.nada()); Plan2 q = PlanoDxf.leer(PlanoDxf.escribir(p)); int n = 0; for (Plan2.Ent e : q.ents.values()) if (e.b != null) { assertEquals(20, e.b.cotas.size()); boolean si = false; for (Trazo t : e.b.cotas) if ("76.0".equals(t.txt)) si = true; assertTrue(si); n++; } assertEquals(1, n);
    }
}
