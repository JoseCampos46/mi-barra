package co.jose.chpchequeo;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Órdenes al sistema con el permiso prestado de Shizuku. Sin Shizuku, nada de esto se puede (y se avisa). */
final class Shell {
    static final String PAQUETE = "moe.shizuku.privileged.api";

    static class Res { int codigo = -1; String texto = ""; boolean bien() { return codigo == 0; } }

    /** 0 no instalada · 1 instalada pero apagada · 2 prendida sin permiso · 3 lista */
    static int estado(Context c) {
        try {
            if (Shizuku.pingBinder()) {
                if (Shizuku.isPreV11()) return 1;
                return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ? 3 : 2;
            }
        } catch (Throwable ignored) { }
        try { c.getPackageManager().getPackageInfo(PAQUETE, 0); return 1; } catch (Exception e) { return 0; }
    }

    static Res correr(String... orden) {
        Res r = new Res();
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            final Process p = (Process) m.invoke(null, orden, null, null);
            final ByteArrayOutputStream sale = new ByteArrayOutputStream(), error = new ByteArrayOutputStream();
            Thread a = chupar(p.getInputStream(), sale), b = chupar(p.getErrorStream(), error);
            a.join(20000); b.join(2000);
            if (a.isAlive()) { p.destroy(); r.texto = "se demoró demasiado"; return r; }
            r.codigo = p.waitFor();
            r.texto = (sale.toString("UTF-8") + error.toString("UTF-8")).trim();
        } catch (Throwable e) {
            Throwable x = e.getCause() != null ? e.getCause() : e;
            r.texto = String.valueOf(x.getMessage());
        }
        return r;
    }

    private static Thread chupar(InputStream in, ByteArrayOutputStream o) {
        Thread t = new Thread(() -> {
            byte[] b = new byte[4096]; int n;
            try { while ((n = in.read(b)) > 0) o.write(b, 0, n); } catch (Exception ignored) { }
        });
        t.start();
        return t;
    }
}
