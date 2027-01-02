// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.List;

import app.forja.core.VigiaDoGerador;
import dev.peanuts.ui.Toasts;

/**
 * O que deixa um jogo de Switch mais leve, cada um com a sua chave:
 *  - ritmo igual: o motor segura a taxa que o jogo aguenta (60, 40 ou 30), em vez de oscilar. De fábrica só nos aparelhos mais simples;
 *  - tela em 720p: o jogo sai em 720 linhas, e a própria tela amplia. De fábrica só nos aparelhos mais simples;
 *  - modo leve: sem as sombras. Muda a imagem, então nunca liga sozinho;
 *  - 30 reais, 60 na tela: o jogo preso em 30 e um quadro criado entre dois. Nunca liga sozinho, e para quando os 30 não se sustentam ou o aparelho esquenta.
 */
public final class Leve {
    private Leve() {}

    private static final String RITMO = "ritmo_igual", TELA = "tela_720", SOMBRAS = "modo_leve", GERADOR = "gerador_leve", TOTK = "0100F2C0115B6000";
    public static final int LINHAS = 720;

    private static SharedPreferences p(Context c) { return Prefs.of(c); }
    private static void poe(Context c, String k, boolean on) { p(c).edit().putBoolean(k, on).commit(); }

    // ---- Ritmo igual ----

    /** Só nos jogos com limite de quadros que aceitam 30 e 40 e medem o tempo de verdade: nos de passo fixo, uma taxa menor deixaria o jogo lento */
    static boolean podeRitmo(Context c, String id) {
        Profile q = Profile.of(id);
        if (q == null || !Prefs.limited(id) || !q.fpsModes.isEmpty() || FrameRateCaps.steps(q)) return false;
        int[] v = Prefs.paceOffered(c, id);
        return FrameRateCaps.contains(v, 30) && FrameRateCaps.contains(v, 40);
    }
    static boolean ritmo(Context c, String id) { return podeRitmo(c, id) && !gerador(c, id) && MotorDoForja.ligado(c, id) && p(c).getBoolean(Prefs.gameKey(RITMO, id), Aparelho.fraco(c)); }

    // ---- Tela em 720p ----

    static boolean tela(Context c) { return p(c).getBoolean(TELA, Aparelho.fraco(c)); }
    /** As linhas da imagem que sai para a tela; 0: as da própria tela */
    public static int linhas(Context c) { return tela(c) ? LINHAS : 0; }

    // ---- Modo leve ----

    static boolean semSombras(Context c, String id) { return p(c).getBoolean(Prefs.gameKey(SOMBRAS, id), false); }

    // ---- 30 reais, 60 na tela ----

    static boolean podeGerador(Context c, String id) { return BuildConfig.NX_LSFG && BuildConfig.NX_ZEROFG && Qualidade.segura30(c, id); }
    static boolean gerador(Context c, String id) { return p(c).getBoolean(Prefs.gameKey(GERADOR, id), false); }

    /** A pessoa escolheu outro gerador no menu do jogo: vale o dela */
    static void larga(Context c, String id) { if (gerador(c, id)) p(c).edit().remove(Prefs.gameKey(GERADOR, id)).commit(); }

    // ---- Antes de abrir ----

    static void env(Context c, String id, List<String> env) {
        if (TOTK.equals(id)) env.add("DM_VK_FB_SNAP=1");   // o chão dos santuários lido de uma cópia
        if (ritmo(c, id)) { env.add("DM_FPS_SMOOTH=1"); env.add("DM_DISPLAY_HZ=" + Math.max(60, Prefs.displayMaxHz(c))); }
        if (semSombras(c, id)) env.add("DM_VK_NO_SHADOWS=1");
        if (gerador(c, id)) env.add("DM_LSFG_MIN_FPS=" + (int) VigiaDoGerador.MINIMO);
        vigia = gerador(c, id) ? new VigiaDoGerador() : null;
    }

    // ---- Com o jogo aberto ----

    private static VigiaDoGerador vigia;
    private static final float[] lido = new float[6];

    /** Duas vezes por segundo, com o jogo na tela (GameActivity.fpsTick) */
    static void bate(GameActivity a, String id) {
        if (vigia == null) return;
        if (!gerador(a, id)) { vigia = null; return; }
        if (!Native.fps(lido) || !(lido[0] > 1)) return;
        PowerManager pm = a.getSystemService(PowerManager.class);
        boolean frio = pm == null || pm.getCurrentThermalStatus() < PowerManager.THERMAL_STATUS_MODERATE;
        boolean antes = vigia.ligado, agora = vigia.le(lido[0], frio, SystemClock.elapsedRealtime());
        if (agora == antes) return;
        Native.frameGenSet(agora, 2, 0, Lsfg.flow(a));
        Native.note("gerador leve: " + (agora ? "volta" : frio ? "para, o jogo não segura 30 com ele" : "para, o aparelho esquentou"));
        if (!agora) Toasts.makeText(a, frio ? "O jogo não segurou os 30 quadros, então o app parou de criar quadros por enquanto" : "O aparelho esquentou, então o app parou de criar quadros por enquanto", Toast.LENGTH_LONG).show();
    }

    /** Só para o teste: o que este aparelho começa usando, sem abrir jogo nenhum */
    static void prova(Context c, String id) {
        List<String> l = new java.util.ArrayList<>();
        Qualidade.abre(c, id);
        Qualidade.env(c, id, l); ScreenMode.env(c, id, l); ResScale.env(c, id, l); env(c, id, l); Lsfg.env(c, id, l);
        android.util.Log.i("Forja", "leve: " + Aparelho.placa(c) + ", força " + Aparelho.forca(c) + ", tela " + linhas(c) + ", começo " + Qualidade.partida(c) + ", nível " + Qualidade.degrau(c, id)
                + ", taxa " + (Prefs.limited(id) ? Prefs.paceCap(c, id) : Prefs.fpsCap(c, id)) + ", ritmo " + ritmo(c, id) + ", segura 30 " + Qualidade.segura30(c, id) + ", núcleos " + Prefs.pinThreads(c, id) + ", turnip " + DriverDoForja.semVulkan(c) + ", env " + l);
    }

    // ---- As linhas ----

    static Ui.Setting linhaTela(MainActivity a) {
        return new Ui.Setting(a, "📱", "Tela em 720p", null).toggle(a, tela(a), (b, on) -> poe(a, TELA, on))
                .says("O jogo sai em 720p e a tela amplia. Esquenta menos", "O jogo sai na resolução da tela");
    }
    /** null onde não serve */
    static Ui.Setting linhaRitmo(MainActivity a, String id) {
        if (!podeRitmo(a, id)) return null;
        return new Ui.Setting(a, "🎵", "Ritmo igual", null).toggle(a, p(a).getBoolean(Prefs.gameKey(RITMO, id), Aparelho.fraco(a)), (b, on) -> poe(a, Prefs.gameKey(RITMO, id), on))
                .says("Fica firme em 60, 40 ou 30, o que o jogo aguentar", "A taxa de quadros varia com a cena");
    }
    static Ui.Setting linhaSombras(MainActivity a, String id) {
        return new Ui.Setting(a, "🪶", "Modo leve", null).toggle(a, semSombras(a, id), (b, on) -> poe(a, Prefs.gameKey(SOMBRAS, id), on))
                .says("Sem as sombras do jogo: mais quadros e uma imagem mais chapada", "Com as sombras do jogo");
    }
    static Ui.Setting linhaGerador(MainActivity a, String id, Runnable de_novo) {
        if (!podeGerador(a, id)) return null;
        return new Ui.Setting(a, "✨", "30 reais, 60 na tela", null).toggle(a, gerador(a, id), (b, on) -> { poe(a, Prefs.gameKey(GERADOR, id), on); Qualidade.prende(a, id, on); de_novo.run(); })
                .says("O jogo fica em 30 e o app cria um quadro entre dois. O controle responde um pouco depois", "Só os quadros do próprio jogo");
    }
}
