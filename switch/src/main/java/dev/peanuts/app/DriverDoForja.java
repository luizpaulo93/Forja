// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.provider.Settings;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Forja: o driver de vídeo de código aberto que vem no app para as GPUs Xclipse (Galaxy com Exynos). O driver do aparelho não tem os mapas de memória que o motor de
 * Switch pede, e o jogo roda com som e tela preta. Só os jogos de Switch usam este driver, e só depois de a pessoa aceitar.
 * O driver é compilado neste repositório (.github/workflows/driver.yml) a partir de https://github.com/JimVulkan/radv-xclipse (MIT).
 *
 * E o Turnip, da Mesa (MIT, .github/workflows/driver-turnip.yml), para os celulares com GPU Adreno cujo driver de fábrica ainda não tem o Vulkan 1.3 que o motor de
 * Switch pede, como o POCO X6. Nesses o jogo não abriria de jeito nenhum, então ele entra sozinho, e só quando a pessoa não escolheu outro. Onde o driver do aparelho já
 * serve, nada muda.
 */
public final class DriverDoForja {
    private DriverDoForja() {}

    static final String NO_APK = "forja/driver-xclipse.zip", TURNIP = "forja/driver-turnip.zip";
    private static final String GUARDADO = "forja_driver_pasta", ACEITO = "forja_driver_aceito";

    /** O nome da GPU, como o Android diz; vazio enquanto não se sabe */
    static String gpu(Context c) { String n = GpuGl.name(); return n == null ? "" : n; }

    static boolean xclipse(Context c) {
        if (gpu(c).toLowerCase(java.util.Locale.ROOT).contains("xclipse")) return true;
        try { return Long.decode(Prefs.facts(c, Recommend.SYSTEM).getOrDefault("gpu.vendor", "0").trim()) == 0x144d; } catch (NumberFormatException e) { return false; }
    }

    /** A Xclipse 530 (Galaxy A55) não aguenta mapear a memória do jogo: o autor do driver desliga esse recurso nela, e a tela continuaria preta */
    static boolean serve(Context c) { return xclipse(c) && !gpu(c).contains("530") && noApk(c); }

    private static final int VULKAN_1_3 = 1 << 22 | 3 << 12;
    /** Uma Adreno cujo driver de fábrica não tem o Vulkan 1.3. Da série 6 em diante, que são as que o Turnip conhece */
    static boolean semVulkan(Context c) {
        return app.forja.core.Forca.turnipServe(gpu(c)) && !c.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, VULKAN_1_3);
    }
    static boolean turnip(Context c) { return semVulkan(c) && noApk(c, TURNIP); }
    private static String arquivo(Context c) { return xclipse(c) ? NO_APK : TURNIP; }

    static boolean noApk(Context c) { return noApk(c, NO_APK); }
    private static boolean noApk(Context c, String nome) { try (InputStream in = c.getAssets().open(nome)) { return true; } catch (IOException e) { return false; } }

    static boolean ehEle(Context c, GpuDriver.Info i) { return i != null && i.dir.getName().equals(Prefs.of(c).getString(GUARDADO, "")); }

    /** Põe a cópia do APK entre os drivers instalados (uma vez por versão do app) e a devolve. Lê arquivos: fora da linha principal */
    static synchronized GpuDriver.Info instala(Context c) throws IOException {
        String versao;
        try { versao = String.valueOf(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode()); } catch (android.content.pm.PackageManager.NameNotFoundException e) { versao = ""; }
        String pasta = Prefs.of(c).getString(GUARDADO, "");
        if (versao.equals(Prefs.of(c).getString(GUARDADO + "_app", "")))
            for (GpuDriver.Info i : GpuDriver.installed(c)) if (i.dir.getName().equals(pasta)) return i;
        try (InputStream in = c.getAssets().open(arquivo(c))) {
            GpuDriver.Info i = GpuDriver.install(c, in, xclipse(c) ? "RADV Xclipse" : "Turnip do Forja");
            android.content.SharedPreferences p = Prefs.of(c);
            boolean usava = !pasta.isEmpty() && pasta.equals(p.getString("gpu_driver", ""));
            p.edit().putString(GUARDADO, i.dir.getName()).putString(GUARDADO + "_app", versao).commit();
            if (usava) GpuDriver.select(c, i);   // a versão nova toma o lugar da antiga na escolha da pessoa
            return i;
        }
    }

    // ---- antes de abrir um jogo de Switch (MainActivity.start) ----

    /** Pergunta o que for preciso e chama abre quando puder; false: não é assunto deste driver, e o app segue como sempre */
    static boolean antes(Activity a, String titleId, String nome, Runnable abre) {
        if (turnip(a)) return turnipAntes(a, titleId, abre);
        if (!xclipse(a)) return false;
        GpuDriver.Info atual = GpuDriver.launchesSystem(a, titleId) ? null : GpuDriver.selected(a, titleId);
        if (atual != null) {
            if (!ehEle(a, atual)) return false;
            String fim = comoTerminou(a);
            if (fim == null) return false;
            new dev.peanuts.ui.Sheet(a).setTitle("A última partida não terminou bem")
                    .setMessage(fim + " com o driver de vídeo do Forja, que ainda é experimental.\n\nVocê pode tentar de novo ou voltar ao driver do celular. Com o do celular nada trava, mas os jogos de "
                            + "Switch ficam com a tela preta.")
                    .setPositiveButton("Tentar de novo", (d, w) -> abre.run())
                    .setNeutralButton("Usar o do celular", (d, w) -> { GpuDriver.select(a, null); GpuDriver.choice(a, titleId, null); })
                    .setNegativeButton("Cancelar", null).show();
            return true;
        }
        if (!serve(a)) {
            new dev.peanuts.ui.Sheet(a).setTitle("Sem imagem neste celular")
                    .setMessage("A GPU deste celular (" + (gpu(a).isEmpty() ? "Xclipse" : gpu(a)) + ") não tem um driver que mostre os jogos de Switch. Se abrir assim, " + nome + " toca o som e a tela fica preta.\n\n"
                            + "Os jogos de PS2 não usam esse driver e funcionam.")
                    .setPositiveButton("Entendi", null).setNeutralButton("Abrir mesmo assim", (d, w) -> abre.run()).show();
            return true;
        }
        boolean jaAceitou = Prefs.of(a).getBoolean(ACEITO, false);
        new dev.peanuts.ui.Sheet(a).setTitle("Este celular precisa de outro driver de vídeo")
                .setMessage("O driver da Samsung deixa os jogos de Switch com som e tela preta. O Forja traz um driver de código aberto, o RADV, feito para esta GPU (" + gpu(a) + ").\n\n"
                        + "Ele é experimental: se um jogo travar, o celular pode reiniciar sozinho. Salve o que estiver aberto antes.\n\n"
                        + "Só os jogos de Switch usam este driver. O PS2 e o resto do celular ficam como estão, e você volta ao da Samsung quando quiser em Ajustes › Gráficos › Driver de vídeo.")
                .setPositiveButton(jaAceitou ? "Usar o driver do Forja" : "Aceitar e usar", (d, w) -> usa(a, titleId, abre))
                .setNeutralButton("Abrir com a tela preta", (d, w) -> abre.run())
                .setNegativeButton("Cancelar", null).show();
        return true;
    }

    /** O driver do celular não abre jogo nenhum de Switch: o Turnip entra sozinho, e a pessoa fica sabendo uma vez */
    private static boolean turnipAntes(Activity a, String titleId, Runnable abre) {
        GpuDriver.Info atual = GpuDriver.launchesSystem(a, titleId) ? null : GpuDriver.selected(a, titleId);
        if (atual == null) {
            if (!Prefs.of(a).getBoolean(ACEITO, false)) dev.peanuts.ui.Toasts.makeText(a, "O driver de vídeo deste celular é antigo para os jogos de Switch. O Forja usa o Turnip, que já vem no app", android.widget.Toast.LENGTH_LONG).show();
            usa(a, titleId, abre);
            return true;
        }
        if (!ehEle(a, atual)) return false;
        String fim = comoTerminou(a);
        if (fim == null) return false;
        new dev.peanuts.ui.Sheet(a).setTitle("A última partida não terminou bem")
                .setMessage(fim + " com o Turnip, o driver de vídeo que vem no Forja.\n\nVocê pode tentar de novo ou escolher outro Turnip, feito para a sua GPU (" + gpu(a) + "). O driver do próprio celular não abre os jogos de Switch.")
                .setPositiveButton("Tentar de novo", (d, w) -> abre.run())
                .setNeutralButton("Escolher outro driver", (d, w) -> dev.peanuts.ui.DriverActivity.openForGame(a, titleId, null))
                .setNegativeButton("Cancelar", null).show();
        return true;
    }

    private static void usa(Activity a, String titleId, Runnable abre) {
        Context app = a.getApplicationContext();
        new Thread(() -> {
            String erro = null;
            try { GpuDriver.select(app, instala(app)); GpuDriver.choice(app, titleId, null); Prefs.of(app).edit().putBoolean(ACEITO, true).commit(); }
            catch (IOException | RuntimeException e) { erro = GpuDriver.why(e); }
            String f = erro;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (f == null) abre.run();
                else new dev.peanuts.ui.Sheet(a).setTitle("O driver não foi instalado").setMessage(f + "\n\nNada mudou no celular. Confira se há espaço livre e tente de novo.").setPositiveButton("Entendi", null).show();
            });
        }, "driver-do-forja").start();
    }

    /** Antes de montar um jogo: em GPU onde ele abriria com a tela preta, avisa primeiro. segue: a montagem */
    public static boolean antesDeMontar(Activity a, String nome, Runnable segue) {
        String g = gpu(a).toLowerCase(java.util.Locale.ROOT);
        boolean mali = g.contains("mali") || g.contains("immortalis"), powervr = g.contains("powervr"), sem = xclipse(a) && !serve(a);
        if (!mali && !powervr && !sem || GpuDriver.selected(a) != null) return false;
        new dev.peanuts.ui.Sheet(a).setTitle("Este celular pode ficar sem imagem")
                .setMessage("A GPU (" + gpu(a) + ") não mostra os jogos de Switch com o driver que veio no celular: o jogo toca o som e a tela fica preta."
                        + (mali ? " Um driver PanVK feito para o seu modelo pode resolver, em Ajustes › Gráficos › Driver de vídeo." : " Ainda não há um driver que resolva.")
                        + "\n\nMontar " + nome + " leva alguns minutos e ocupa espaço. Os jogos de PS2 funcionam sem isso.")
                .setPositiveButton("Montar mesmo assim", (d, w) -> segue.run()).setNegativeButton("Cancelar", null).show();
        return true;
    }

    /** As linhas que este driver leva para o jogo: sem traçado de raios, que trava a GPU na Xclipse 950 e na 960 */
    static void ambiente(Context c, GpuDriver.Info i, java.util.List<String> env) { if (xclipse(c) && ehEle(c, i)) env.add("RADV_DEBUG=nort"); }

    // ---- como a última partida terminou: um arquivo escrito na abertura e apagado na saída normal ----

    private static File marca(Context c) { return new File(c.getFilesDir(), "forja-partida-com-driver"); }

    private static String ligadas(Context c) { return String.valueOf(Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0)); }

    static void comecou(Context c, String titleId) {
        if (GpuDriver.launchesSystem(c, titleId) || !ehEle(c, GpuDriver.selected(c, titleId))) { terminou(c); return; }
        try { Files.write(marca(c).toPath(), (ligadas(c) + " " + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* sem a marca, só não pergunta */ }
    }

    static void terminou(Context c) { marca(c).delete(); }

    /** null: terminou bem, ou não dá para dizer que foi o driver */
    private static String comoTerminou(Context c) {
        File m = marca(c);
        if (!m.isFile()) return null;
        String[] v;
        try { v = new String(Files.readAllBytes(m.toPath()), StandardCharsets.UTF_8).trim().split(" "); } catch (IOException e) { v = new String[0]; }
        terminou(c);
        if (v.length < 2) return null;
        if (!v[0].equals(ligadas(c))) return "O celular reiniciou durante uma partida";
        long desde;
        try { desde = Long.parseLong(v[1]); } catch (NumberFormatException e) { return null; }
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (ApplicationExitInfo e : am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 16)) {
            if (e.getTimestamp() < desde || e.getProcessName() == null || !e.getProcessName().endsWith(":game")) continue;
            int r = e.getReason();
            if (r == ApplicationExitInfo.REASON_CRASH || r == ApplicationExitInfo.REASON_CRASH_NATIVE || r == ApplicationExitInfo.REASON_ANR) return "O jogo travou";
        }
        return null;
    }
}
