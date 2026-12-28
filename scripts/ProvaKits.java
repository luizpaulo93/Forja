// SPDX-License-Identifier: GPL-3.0-or-later
import android.content.Context;
import android.content.ContextWrapper;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.MessageDigest;
import java.util.*;

/** Roda no celular virtual com o app já instalado (app_process): pede ao próprio app o kit de cada jogo, sem internet e sem permissão de baixar, e confere o SHA-256. */
public class ProvaKits {
    public static void main(String[] v) throws Exception {
        android.os.Looper.prepareMainLooper();
        Class<?> at = Class.forName("android.app.ActivityThread");
        Context sis = (Context) at.getMethod("getSystemContext").invoke(at.getMethod("systemMain").invoke(null));
        Context app = sis.createPackageContext("app.forja.emu", Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
        File casa = new File(v[0]);
        Context c = new ContextWrapper(app) {
            @Override public File getFilesDir() { return casa; }
            @Override public Context getApplicationContext() { return this; }
        };
        Class<?> K = app.getClassLoader().loadClass("dev.peanuts.build.Kits");
        Class<?> P = app.getClassLoader().loadClass("dev.peanuts.build.Kits$Progress"), L = app.getClassLoader().loadClass("dev.peanuts.build.Kits$Log");
        List<String> log = new ArrayList<>();
        Object l = Proxy.newProxyInstance(L.getClassLoader(), new Class<?>[] {L}, (p, m, a) -> { if (a != null && a.length == 1 && a[0] instanceof String) log.add((String) a[0]); return null; });
        Method fetch = K.getMethod("fetch", Context.class, String.class, String.class, P, L);
        System.out.println("downloads permitidos: " + K.getMethod("allowed", Context.class).invoke(null, c) + ", kits no app: " + K.getMethod("inApp", Context.class).invoke(null, c));
        int certos = 0, voltou = 0, n = 0;
        try (Scanner s = new Scanner(app.getAssets().open("kits/manifest.tsv"), "UTF-8")) {
            while (s.hasNextLine()) {
                String[] x = s.nextLine().split("\t");
                if (!x[0].matches("[0-9A-F]{16}")) continue;
                n++;
                try {
                    File f = (File) fetch.invoke(null, c, x[0], x[0], null, l);
                    if (f.length() == Long.parseLong(x[3]) && sha(f).equals(x[4])) certos++; else System.out.println("errado: " + x[0]);
                    if (n % 20 == 0) {   // uma cópia estragada no celular: o app põe a certa no lugar
                        try (RandomAccessFile r = new RandomAccessFile(f, "rw")) { r.seek(100); r.write(new byte[64]); }
                        f = (File) fetch.invoke(null, c, x[0], x[0], null, l);
                        if (sha(f).equals(x[4])) voltou++;
                    }
                } catch (java.lang.reflect.InvocationTargetException e) { System.out.println("falhou: " + x[0] + ": " + e.getCause()); }
            }
        }
        System.out.println("kits certos: " + certos + " de " + n + "; estragados que voltaram: " + voltou + " de " + n / 20);
        for (int i = 0; i < Math.min(4, log.size()); i++) System.out.println("  " + log.get(i));
        System.exit(certos == n && n > 0 ? 0 : 1);
    }

    static String sha(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(f)) { byte[] b = new byte[1 << 16]; for (int r; (r = in.read(b)) > 0; ) d.update(b, 0, r); }
        StringBuilder s = new StringBuilder(); for (byte b : d.digest()) s.append(String.format("%02x", b)); return s.toString();
    }
}
