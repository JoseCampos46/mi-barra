package co.jose.chpchequeo;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.telephony.TelephonyManager;
import android.util.DisplayMetrics;
import android.util.Size;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.util.Locale;
import java.util.TreeMap;

/** Las partes del aparato: lo que dice el sistema y las señales de que alguien lo maquilló. */
final class Partes {

    static String linea(String archivo) {
        try (BufferedReader r = new BufferedReader(new FileReader(archivo))) { return r.readLine(); } catch (Exception e) { return null; }
    }

    static long memInfo() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String l;
            while ((l = r.readLine()) != null) if (l.startsWith("MemTotal")) return Long.parseLong(l.replaceAll("\\D", "")) * 1024;
        } catch (Exception ignored) { }
        return 0;
    }

    /** Las memorias se venden de 1, 2, 3, 4, 6, 8… y siempre se ve un poco menos porque el sistema aparta su parte. */
    static int comercial(long bytes, int[] tamanos) {
        double g = bytes / 1073741824.0;
        for (int t : tamanos) if (g <= t) return t;
        return (int) Math.ceil(g);
    }

    static final int[] RAM = {1, 2, 3, 4, 6, 8, 10, 12, 16, 18, 24};

    static boolean existe(String clase) { try { Class.forName(clase); return true; } catch (Throwable e) { return false; } }

    static JSONObject revisar(Context c) throws Exception {
        JSONObject o = new JSONObject();
        JSONArray raro = new JSONArray();
        o.put("marca", Build.MANUFACTURER).put("modelo", Build.MODEL).put("aparato", Build.DEVICE).put("tarjeta", Build.BOARD + " / " + Build.HARDWARE);

        // Android
        o.put("android", Build.VERSION.RELEASE).put("nivel", Build.VERSION.SDK_INT).put("parche", Build.VERSION.SECURITY_PATCH);
        String kernel = System.getProperty("os.version", "");
        o.put("kernel", kernel);
        String[][] marca = {{"31", "android.window.SplashScreen"}, {"33", "android.app.LocaleManager"}, {"34", "android.app.GrammaticalInflectionManager"}, {"35", "android.app.ApplicationStartInfo"}};
        for (String[] m : marca) if (Build.VERSION.SDK_INT >= Integer.parseInt(m[0]) && !existe(m[1])) {
            raro.put("Dice Android " + Build.VERSION.RELEASE + ", pero le faltan piezas de esa versión: es un Android más viejo maquillado"); break;
        }
        int[] rel = {29, 10, 30, 11, 31, 12, 32, 12, 33, 13, 34, 14, 35, 15, 36, 16};
        for (int i = 0; i < rel.length; i += 2) if (rel[i] == Build.VERSION.SDK_INT) try {
            int dice = Integer.parseInt(Build.VERSION.RELEASE.split("\\.")[0]);
            if (dice != rel[i + 1]) raro.put("Dice Android " + dice + " pero por dentro es Android " + rel[i + 1]);
        } catch (Exception ignored) { }
        try {
            String[] k = kernel.split("[.\\-+]");
            int kv = Integer.parseInt(k[0]) * 1000 + Integer.parseInt(k[1]);
            // Lo mínimo que Google le exige a cada versión, contando celulares actualizados desde versiones viejas
            int min = Build.VERSION.SDK_INT >= 34 ? 4014 : Build.VERSION.SDK_INT >= 31 ? 4004 : 4004;
            if (Build.VERSION.SDK_INT >= 31 && kv < min) raro.put("El motor interno (kernel " + k[0] + "." + k[1] + ") es muy viejo para Android " + Build.VERSION.RELEASE);
        } catch (Exception ignored) { }
        if (Build.TAGS != null && Build.TAGS.contains("test-keys")) raro.put("El sistema no está firmado por la fábrica (test-keys)");
        for (String s : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su"}) if (new File(s).exists()) { raro.put("Tiene la llave maestra abierta (root)"); break; }
        try {
            long dias = (System.currentTimeMillis() - java.sql.Date.valueOf(Build.VERSION.SECURITY_PATCH).getTime()) / 86400000L;
            o.put("diasParche", dias);
        } catch (Exception ignored) { }

        // Cerebro
        String soc = Build.VERSION.SDK_INT >= 31 ? (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL).trim() : "";
        if (soc.isEmpty() || soc.toLowerCase(Locale.ROOT).contains("unknown")) soc = Build.HARDWARE;
        o.put("cerebro", soc);
        int nucleos = 0; TreeMap<Integer, Integer> vel = new TreeMap<>();
        while (new File("/sys/devices/system/cpu/cpu" + nucleos).isDirectory()) {
            String f = linea("/sys/devices/system/cpu/cpu" + nucleos + "/cpufreq/cpuinfo_max_freq");
            if (f != null) try { int mhz = Integer.parseInt(f.trim()) / 1000; if (mhz >= 300) vel.merge(mhz, 1, Integer::sum); } catch (Exception ignored) { }
            nucleos++;
        }
        if (nucleos == 0) nucleos = Runtime.getRuntime().availableProcessors();
        o.put("nucleos", nucleos);
        StringBuilder sv = new StringBuilder();
        for (Integer k : vel.descendingKeySet()) sv.append(sv.length() > 0 ? " + " : "").append(vel.get(k)).append(" de ").append(String.format(Locale.US, "%.1f", k / 1000.0)).append(" GHz");
        o.put("velocidad", sv.toString()).put("bits", Build.SUPPORTED_64_BIT_ABIS.length > 0 ? 64 : 32);
        o.put("fuerza", fuerza());

        // Memoria
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        long proc = memInfo();
        long menor = proc > 0 ? Math.min(proc, mi.totalMem) : mi.totalMem;
        o.put("ram", mi.totalMem).put("ramLibre", mi.availMem).put("ramGB", comercial(menor, RAM));
        if (proc > 0 && Math.abs(proc - mi.totalMem) > mi.totalMem / 8) raro.put("La memoria no cuadra: Android dice " + gb(mi.totalMem) + " y el motor interno dice " + gb(proc));

        // Espacio
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        long total = 0;
        try { total = c.getSystemService(StorageStatsManager.class).getTotalBytes(StorageManager.UUID_DEFAULT); } catch (Exception ignored) { }
        o.put("disco", Math.max(total, s.getTotalBytes())).put("discoDatos", s.getTotalBytes()).put("discoLibre", s.getAvailableBytes());

        // Batería
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int nivel = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            int salud = b.getIntExtra(BatteryManager.EXTRA_HEALTH, 1);
            o.put("bateria", nivel).put("batTemp", b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
                    .put("batSalud", salud == 2 ? "Buena" : salud == 3 ? "Muy caliente" : salud == 4 ? "Dañada" : salud == 5 ? "Voltaje alto" : salud == 7 ? "Muy fría" : "No informa");
            int ciclos = b.getIntExtra("android.os.extra.CYCLE_COUNT", -1);
            if (ciclos > 0) o.put("batCiclos", ciclos);
            try {
                Object pp = Class.forName("com.android.internal.os.PowerProfile").getConstructor(Context.class).newInstance(c);
                double fab = (Double) pp.getClass().getMethod("getBatteryCapacity").invoke(pp);
                if (fab > 500) o.put("batFabrica", Math.round(fab));
            } catch (Throwable ignored) { }
            long uah = c.getSystemService(BatteryManager.class).getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if (uah > 100000 && nivel >= 30) o.put("batReal", Math.round(uah / 1000.0 / nivel * 100 / 10) * 10);
        }

        // Pantalla, cámaras, sensores
        DisplayMetrics d = new DisplayMetrics();
        c.getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(d);
        o.put("pantalla", Math.min(d.widthPixels, d.heightPixels) + " × " + Math.max(d.widthPixels, d.heightPixels));
        JSONArray cam = new JSONArray();
        try {
            CameraManager cm = c.getSystemService(CameraManager.class);
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Size z = cc.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                Integer lado = cc.get(CameraCharacteristics.LENS_FACING);
                if (z != null) cam.put((lado != null && lado == CameraCharacteristics.LENS_FACING_FRONT ? "Selfie " : "Atrás ") + String.format(Locale.US, "%.1f", z.getWidth() * (double) z.getHeight() / 1e6) + " MP");
            }
        } catch (Throwable ignored) { }
        o.put("camaras", cam);
        SensorManager sm = c.getSystemService(SensorManager.class);
        JSONArray sin = new JSONArray();
        int[] ss = {Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_PROXIMITY, Sensor.TYPE_LIGHT};
        String[] sn = {"movimiento", "giroscopio", "brújula", "proximidad", "luz"};
        for (int i = 0; i < ss.length; i++) if (sm.getDefaultSensor(ss[i]) == null) sin.put(sn[i]);
        o.put("sinSensores", sin);

        // Señal de llamadas (sin pedir permisos ni leer el número ni el IMEI)
        TelephonyManager tm = c.getSystemService(TelephonyManager.class);
        int e = tm.getSimState();
        String op = tm.getNetworkOperatorName();
        o.put("sim", tm.getPhoneType() == TelephonyManager.PHONE_TYPE_NONE ? "Este aparato no es para llamadas"
                : e == TelephonyManager.SIM_STATE_ABSENT ? "Sin SIM puesta"
                : e != TelephonyManager.SIM_STATE_READY ? "SIM puesta, pero no está lista"
                : op == null || op.trim().isEmpty() ? "SIM lista, pero SIN señal" : "SIM lista, señal de " + op);
        o.put("clave", c.getSystemService(KeyguardManager.class).isDeviceSecure());
        o.put("raro", raro);
        return o;
    }

    static String gb(long b) { return String.format(new Locale("es", "CO"), "%.1f GB", b / 1073741824.0); }

    /** Cuentas por segundo en un solo núcleo (millones): sirve para comparar sus aparatos entre sí. */
    static long fuerza() {
        long mejor = 0;
        for (int v = 0; v < 3; v++) {
            long x = 88172645463325252L, t = System.nanoTime();
            for (int i = 0; i < 8000000; i++) { x ^= x << 13; x ^= x >>> 7; x ^= x << 17; }
            long d = System.nanoTime() - t;
            if (x != 0) mejor = Math.max(mejor, 8000000L * 1000 / Math.max(1, d));
        }
        return mejor;
    }

    static volatile boolean parar;

    /**
     * Prueba del espacio: escribe datos distintos en cada pedazo y los vuelve a leer. Si la memoria es falsa,
     * lo leído no es igual a lo escrito. Solo prueba hasta donde escribe. Al final borra lo que escribió.
     */
    static JSONObject probarDisco(Context c, long bytes, Archivos.Avance av) throws Exception {
        parar = false;
        File dir = new File(c.getFilesDir(), "prueba");
        borrar(dir); dir.mkdirs();
        long libre = new StatFs(dir.getPath()).getAvailableBytes() - (1L << 30);   // siempre deja 1 GB libre
        if (libre < (256L << 20)) throw new Exception("No hay espacio libre para la prueba: se necesita más de 1,3 GB libre");
        long va = Math.min(bytes, libre), pedazo = 64L << 20;
        int n = (int) (va / pedazo), escritos = 0, malos = 0;
        long tEsc = 0, tLee = 0;
        byte[] b = new byte[1 << 20];
        try {
            for (int i = 0; i < n && !parar; i++) {
                long t = System.nanoTime();
                try (FileOutputStream o = new FileOutputStream(new File(dir, "p" + i))) {
                    for (int k = 0; k < 64; k++) { llenar(b, i * 64L + k); o.write(b); }
                    o.getFD().sync();
                } catch (java.io.IOException e) { malos++; break; }
                tEsc += System.nanoTime() - t; escritos++;
                av.va("Escribiendo: " + (i + 1) * 64 + " de " + n * 64 + " MB", 60 * (i + 1) / n);
            }
            byte[] q = new byte[1 << 20];
            for (int i = 0; i < escritos && !parar; i++) {
                long t = System.nanoTime(); boolean bien = true;
                try (FileInputStream in = new FileInputStream(new File(dir, "p" + i))) {
                    for (int k = 0; k < 64 && bien; k++) {
                        int p = 0, r;
                        while (p < q.length && (r = in.read(q, p, q.length - p)) > 0) p += r;
                        llenar(b, i * 64L + k);
                        bien = p == q.length && java.util.Arrays.equals(b, q);
                    }
                } catch (java.io.IOException e) { bien = false; }
                if (!bien) malos++;
                tLee += System.nanoTime() - t;
                av.va("Leyendo y comparando: " + (i + 1) * 64 + " MB", 60 + 40 * (i + 1) / Math.max(1, escritos));
            }
        } finally { borrar(dir); }
        long mb = escritos * 64L;
        return new JSONObject().put("mb", mb).put("malos", malos).put("parada", parar)
                .put("escribe", Math.round(mb * 1e9 / Math.max(1, tEsc)));
    }

    private static void llenar(byte[] b, long semilla) {
        long x = semilla * 0x9E3779B97F4A7C15L + 0x1234567L; if (x == 0) x = 1;
        java.nio.LongBuffer l = java.nio.ByteBuffer.wrap(b).asLongBuffer();
        while (l.hasRemaining()) { x ^= x << 13; x ^= x >>> 7; x ^= x << 17; l.put(x); }
    }

    static void borrar(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) f.delete(); d.delete(); }
}
