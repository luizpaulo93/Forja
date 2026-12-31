// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.io.InputStream;

/**
 * Forja: o driver aberto que vem no app para as placas Adreno (o Turnip da Mesa, .github/workflows/driver-adreno.yml). O motor de PS Vita usa recursos que o da Qualcomm não
 * aguenta, então no automático ele é o do PS Vita, e só dele. Fica em gpu_drivers/ como os outros, e a pessoa pode escolhê-lo nos demais consoles.
 */
final class DriverDoVita {
    private DriverDoVita() {}

    private static final String NO_APK = "forja/driver-adreno.zip", GUARDADO = "forja_turnip_pasta";

    static boolean serve(Context c) {
        if (Drivers.placa(c) != app.forja.core.DriverDeVideo.Placa.ADRENO) return false;
        try (InputStream in = c.getAssets().open(NO_APK)) { return true; } catch (IOException e) { return false; }
    }

    /** Uma cópia só por versão do app. Quem tinha escolhido a antiga passa para a nova */
    static synchronized GpuDriver.Info instala(Context c) throws IOException {
        String versao;
        try { versao = String.valueOf(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode()); } catch (android.content.pm.PackageManager.NameNotFoundException e) { versao = ""; }
        SharedPreferences p = Prefs.of(c);
        String pasta = p.getString(GUARDADO, "");
        if (versao.equals(p.getString(GUARDADO + "_app", "")))
            for (GpuDriver.Info i : GpuDriver.installed(c)) if (i.dir.getName().equals(pasta)) return i;
        try (InputStream in = c.getAssets().open(NO_APK)) {
            GpuDriver.Info i = GpuDriver.install(c, in, "Turnip do Forja");
            p.edit().putString(GUARDADO, i.dir.getName()).putString(GUARDADO + "_app", versao).commit();
            Drivers.trocou(c, pasta, i.dir.getName());
            return i;
        }
    }
}
