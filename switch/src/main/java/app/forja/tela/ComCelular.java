// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.widget.LinearLayout;

import java.io.File;

import app.forja.core.Pastas.Console;
import app.forja.core.movimento.JogosDeMovimento;
import dev.peanuts.ui.Sheet;

/** Jogar com um celular no lugar do controle de movimento: a opção na página dos jogos que a aceitam, e o que a pessoa escolheu. Quem fala com o celular é app.forja.movimento */
public final class ComCelular {
    private ComCelular() {}
    private static final String CONTROLE = "camera-controle", CELULAR = "celular", QUANTOS = "celular-pessoas", NUNCHUK = "celular-nunchuk";   // o primeiro nome é de quando havia a câmera, e fica para não perder a escolha

    /** O que vale num jogo aberto com celular */
    public static final class Escolha {
        /** De um a quatro, cada um com o seu celular */
        public final int pessoas;
        /** O controle ligado aperta os botões de quem está com o celular, em vez de ser outro jogador. Cada pessoa tem o seu, e quem sobra é outro jogador */
        public final boolean ajuda;
        public final boolean nunchuk;
        /** Um jogo de dança: o celular vai de lado na mão (app.forja.core.celular.Pegada) */
        public final boolean danca;
        public Escolha(int pessoas, boolean ajuda, boolean nunchuk, boolean danca) { this.pessoas = pessoas; this.ajuda = ajuda; this.nunchuk = nunchuk; this.danca = danca; }
    }

    private static Opcoes daSwitch;
    private static synchronized Opcoes opcoes(Context c, Console k) {
        if (k != Console.SWITCH) return Mais.de(k).opcoes(c);
        return daSwitch == null ? daSwitch = new Opcoes(new File(c.getFilesDir(), "mais/switch-camera.json")) : daSwitch;
    }
    private static JogosDeMovimento.Perfil perfil(Console k, String chave, String nome) {
        return k == Console.WIIU ? JogosDeMovimento.wiiu(nome) : k == Console.WII ? JogosDeMovimento.wii(chave, nome) : k == Console.SWITCH ? JogosDeMovimento.daSwitch(chave, nome) : null;
    }

    /** null quando este jogo abre sem celular. Só vale o que a pessoa ligou neste jogo: não há um valor para todos */
    public static Escolha escolha(Context c, Console k, String chave, String nome) {
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        if (chave == null || p == null && k != Console.WII) return null;
        Opcoes o = opcoes(c, k);
        if (!"1".equals(o.proprio(chave, CELULAR))) return null;
        int n = "234".indexOf(String.valueOf(o.proprio(chave, QUANTOS))) + 2;   // sem escolha, um
        return new Escolha(n, !"outro".equals(o.proprio(chave, CONTROLE)), k == Console.WII && comNunchuk(o, chave, nome, p), p != null && p.danca);
    }

    /** Quase todo jogo de Wii vinha com o Nunchuk; os de festa e de dança, sem ele */
    private static boolean comNunchuk(Opcoes o, String chave, String nome, JogosDeMovimento.Perfil p) {
        String v = o.proprio(chave, NUNCHUK);
        return v == null ? p == null ? !JogosDeMovimento.semNunchuk(chave, nome) : p.nunchuk : v.equals("1");
    }

    public static void cartao(Activity a, LinearLayout pagina, Console k, String chave, String nome, Runnable refaz) {
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        if (p == null && k != Console.WII) return;
        LinearLayout c = Tela.cartao(pagina, "Movimento");
        Escolha e = escolha(a, k, chave, nome);
        Tela.linha(c, "motion", "Jogar com o celular", "Ele vira o controle, com giroscópio e botões. Use o Forja Controle nele, no mesmo Wi-Fi. Vale ao abrir o jogo", null).toggle(a, e != null, (x, liga) -> {
            opcoes(a, k).escreve(chave, CELULAR, liga ? "1" : null);
            refaz.run();
        });
        if (e == null) return;
        if (e.danca && k != Console.WIIU) Tela.linha(c, "info", "Como segurar para dançar", "Na mão direita, com o braço solto e o celular deitado de lado, o topo para a frente. " + (k == Console.WII ? "Para escolher nos menus, aponte o topo para a tela do jogo, com a tela do celular para cima" : "Os menus são pelo direcional e pelos botões na tela dele"), null);
        escolhe(a, c, "users", "Celulares", new String[] {"Um", "Dois, um por jogador", "Três, um por jogador", "Quatro, um por jogador"}, e.pessoas - 1, w -> opcoes(a, k).escreve(chave, QUANTOS, w == 0 ? null : String.valueOf(w + 1)), refaz);
        if (k == Console.WII) escolhe(a, c, "controller", "Nunchuk", new String[] {"Sem ele", "Com ele, na tela do celular"}, e.nunchuk ? 1 : 0, w -> opcoes(a, k).escreve(chave, NUNCHUK, w == 1 ? "1" : "0"), refaz);
        escolhe(a, c, "buttons", "Controle ligado", new String[] {"Ajuda quem está com o celular", "É outro jogador"}, e.ajuda ? 0 : 1, w -> opcoes(a, k).escreve(chave, CONTROLE, w == 0 ? null : "outro"), refaz);
    }

    private interface Poe { void poe(int qual); }
    private static void escolhe(Activity a, LinearLayout c, String icone, String titulo, String[] nomes, int agora, Poe p, Runnable refaz) {
        Tela.linha(c, icone, titulo, nomes[agora], x -> new Sheet(a).setTitle(titulo).setSingleChoiceItems(nomes, agora, (q, w) -> { p.poe(w); q.dismiss(); refaz.run(); }).setNegativeButton("Cancelar", null).show());
    }
}
