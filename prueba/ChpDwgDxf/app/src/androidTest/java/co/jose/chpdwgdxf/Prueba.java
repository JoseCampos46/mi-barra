package co.jose.chpdwgdxf;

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
    UiObject2 hay(BySelector s) { UiObject2 o = u.wait(Until.findObject(s), 15000); assertNotNull("No salió: " + s, o); return o; }
    void toque(String t) { hay(By.text(t)).click(); u.waitForIdle(1500); }
    static String texto(File f) throws Exception { return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"); }
    static final File LIB = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Libreria");

    @Test public void a_convertir() throws Exception {
        assertTrue(Environment.isExternalStorageManager()); File t = new File(c.getCacheDir(), "t"); t.mkdirs();
        for (String n : new String[]{"TS1.dwg", "example_2018.dwg", "muestra_plano.dxf", "muestra_matriz.dxf"}) copiar(n, new File(t, n));
        for (String n : new String[]{"TS1.dwg", "example_2018.dwg"}) { File crudo = new File(t, "crudo.dxf"); Motor.crudo(c, new File(t, n), crudo); Motor.Hecho h = Motor.convertir(c, new File(t, n), t, Motor.PLANO); assertEquals(Motor.PLANO, h.modo); assertEquals("Planos completos", h.dxf.getParentFile().getName()); String s = texto(h.dxf); assertTrue(s.startsWith("999\nCHPCOMPLETO\n")); assertEquals("tal cual", texto(crudo), s.substring(16)); assertTrue(Motor.completo(h.dxf, "x").marcado); }
        Motor.Hecho d = Motor.convertir(c, new File(t, "muestra_plano.dxf"), new File(t, "s"), Motor.DECIDE); assertEquals(Motor.PLANO, d.modo); Completo k = Motor.completo(d.dxf, "x"); boolean off = false; for (Completo.Capa q : k.capas) { if (q.nombre.equals("CONSTRUCCION")) off = !q.ve; if (q.nombre.equals("COTAS")) assertTrue(q.ve); } assertTrue("la apagada sigue apagada", off);
        Motor.Hecho m = Motor.convertir(c, new File(t, "muestra_matriz.dxf"), new File(t, "s"), Motor.DECIDE); assertEquals(Motor.MATRIZ, m.modo); String s = texto(m.dxf); Set<String> capas = new HashSet<>(); String[] l = s.substring(s.indexOf("\nENTITIES\n")).split("\n"); for (int i = 2; i + 1 < l.length; i += 2) if (l[i].equals("8")) capas.add(l[i + 1]);
        assertEquals(new HashSet<>(Arrays.asList("0", "COTAS")), capas); assertTrue("apagada y azul", s.contains("LAYER\n2\nCOTAS\n70\n0\n62\n-5\n")); assertTrue(s.contains("\n76.0\n") && s.contains("\n38.0\n"));
        Montaje x = Motor.leer(m.dxf, "x"); assertTrue(x.solo() && x.bloques.get(0).cerrado()); assertEquals(1, x.bloques.get(0).anillos.size()); assertEquals(20, x.bloques.get(0).cotas.size());
        Motor.Hecho v = Motor.convertir(c, new File(t, "muestra_plano.dxf"), new File(t, "v"), Motor.MATRIZ); assertEquals(2, v.perfiles); assertEquals(1, v.accesorios); assertEquals(2, new File(t, "v/Perfiles").list().length);
    }

    @Test public void b_pantallas() throws Exception {
        copiar("TS1.dwg", new File(LIB, "TS1.dwg")); copiar("example_2018.dwg", new File(LIB, "Ejemplo.dwg")); File sal = new File(Archivos.salida(), "Libreria"); copiar("muestra_plano.dxf", new File(LIB, "Marco 4425.dxf")); copiar("muestra_matriz.dxf", new File(LIB, "Perfil 4425.dxf"));
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); hay(By.text("Convertir")); SystemClock.sleep(2500); pantallazo("01_inicio"); toque("Convertir"); hay(By.text("¿Cómo lo convierto?")); pantallazo("02_como"); hay(By.desc("3  La app decide")).click();
        hay(By.textContains("listos")); pantallazo("03_resultado"); assertTrue(new File(sal, "Planos completos/TS1.dxf").exists()); hay(By.textStartsWith("plano, ")).click(); hay(By.text("Capas")); SystemClock.sleep(4000); pantallazo("04_plano_dwg"); u.pressBack(); hay(By.text("Terminó"));
        for (String n : new String[]{"Marco 4425", "Perfil 4425"}) { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.fromFile(new File(LIB, n + ".dxf"))).setClass(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); hay(By.textStartsWith(n + " ·")); pantallazo("05_" + n); if (n.startsWith("Marco")) { toque("Capas"); pantallazo("06_capas"); hay(By.desc("Capa COTAS")).click(); hay(By.desc("Capa CONSTRUCCION")).click(); toque("Listo"); pantallazo("07_sin_cotas"); toque("Matriz"); SystemClock.sleep(2500); pantallazo("08_matriz_de_plano"); } else { u.click(u.getDisplayWidth() / 2, u.getDisplayHeight() / 2 - 60); SystemClock.sleep(300); pantallazo("09_centro"); } }
        Motor.Hecho m = Motor.convertir(c, new File(LIB, "Perfil 4425.dxf"), sal, Motor.MATRIZ); c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.fromFile(m.dxf)).setClass(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); hay(By.textStartsWith("Perfil 4425 ·")); pantallazo("10_matriz"); int[] p = piso(); u.click(p[0], p[1]); pantallazo("11_matriz_tocada"); u.click(p[0], p[1]); pantallazo("12_matriz_otra_vez");
        u.pressBack(); SystemClock.sleep(1500); pantallazo("13_carpeta");
    }

    /** Un punto del perfil: el primer renglón oscuro de abajo hacia arriba, en la zona del dibujo. */
    int[] piso() { Bitmap b = in.getUiAutomation().takeScreenshot().copy(Bitmap.Config.ARGB_8888, false); int x = b.getWidth() / 2 + 90; for (int y = (int) (b.getHeight() * 0.88) - 60; y > b.getHeight() * 0.2; y--) if ((b.getPixel(x, y) & 0xFF) < 90) return new int[]{x, y - 4}; return new int[]{x, b.getHeight() / 2}; }
}
