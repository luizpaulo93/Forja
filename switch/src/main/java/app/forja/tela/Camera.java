// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.LinearLayout;

import java.io.File;

import app.forja.core.Pastas.Console;
import app.forja.core.movimento.JogosDeMovimento;
import dev.peanuts.ui.Sheet;

/** Jogar com a câmera no lugar do controle de movimento: a opção na página dos jogos que a aceitam, e o que a pessoa escolheu. Quem lê a câmera é app.forja.movimento */
public final class Camera {
    private Camera() {}
    static final int PEDIDO = 7;
    private static final String LIGADA = "camera", MAO = "camera-mao", MAO2 = "camera-mao-2", PESSOAS = "camera-pessoas", CONTROLE = "camera-controle", LIVRE = "camera-livre";

    /** O que vale num jogo aberto com a câmera */
    public static final class Escolha {
        /** Um ou dois jogadores na frente da câmera */
        public final int pessoas;
        public final boolean[] direita;
        /** O controle ligado aperta os botões do jogador da câmera, em vez de ser outro jogador. Com duas pessoas, cada uma tem o seu, e quem sobra é outro jogador */
        public final boolean ajuda;
        /** O braço livre faz o A e o B; ou a outra mão segura o Nunchuk */
        public final boolean gestos, nunchuk;
        public Escolha(int pessoas, boolean[] direita, boolean ajuda, boolean gestos, boolean nunchuk) { this.pessoas = pessoas; this.direita = direita; this.ajuda = ajuda; this.gestos = gestos; this.nunchuk = nunchuk; }
    }

    private static Opcoes daSwitch;
    private static synchronized Opcoes opcoes(Context c, Console k) {
        if (k != Console.SWITCH) return Mais.de(k).opcoes(c);
        return daSwitch == null ? daSwitch = new Opcoes(new File(c.getFilesDir(), "mais/switch-camera.json")) : daSwitch;
    }
    private static JogosDeMovimento.Perfil perfil(Console k, String chave, String nome) {
        return k == Console.WIIU ? JogosDeMovimento.wiiu(nome) : k == Console.WII ? JogosDeMovimento.wii(chave, nome) : k == Console.SWITCH ? JogosDeMovimento.daSwitch(chave, nome) : null;
    }
    public static boolean pode(Context c) { return c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED; }

    /** null quando este jogo abre sem a câmera. Só vale o que a pessoa ligou neste jogo: não há um valor para todos */
    public static Escolha escolha(Context c, Console k, String chave, String nome) {
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        if (p == null || chave == null) return null;
        Opcoes o = opcoes(c, k);
        if (!"1".equals(o.proprio(chave, LIGADA))) return null;
        int n = "2".equals(o.proprio(chave, PESSOAS)) ? 2 : 1;
        boolean[] d = new boolean[n];
        for (int i = 0; i < n; i++) d[i] = !"esquerda".equals(o.proprio(chave, i == 0 ? MAO : MAO2));
        boolean nunchuk = k == Console.WII && nunchuk(o, chave, p);
        return new Escolha(n, d, !"outro".equals(o.proprio(chave, CONTROLE)), p.gestos && !nunchuk, nunchuk);
    }
    private static boolean nunchuk(Opcoes o, String chave, JogosDeMovimento.Perfil p) { String v = o.proprio(chave, LIVRE); return v == null ? p.nunchuk : v.equals("nunchuk"); }

    public static void cartao(Activity a, LinearLayout pagina, Console k, String chave, String nome, Runnable refaz) {
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        if (p == null || !a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return;
        LinearLayout c = Tela.cartao(pagina, "Movimento");
        Escolha e = pode(a) ? escolha(a, k, chave, nome) : null;
        String oQue = k == Console.SWITCH ? "o Joy-Con" : "o Wii Remote";
        Tela.linha(c, "eye", "Jogar com a câmera", "A sua mão vira " + oQue + ". A imagem não é gravada nem enviada. Vale ao abrir o jogo", null).toggle(a, e != null, (x, liga) -> {
            if (liga && !pode(a)) { PedeCamera.abre(a, () -> { if (pode(a)) opcoes(a, k).escreve(chave, LIGADA, "1"); refaz.run(); }); return; }
            opcoes(a, k).escreve(chave, LIGADA, liga ? "1" : null);
            refaz.run();
        });
        if (e == null) return;
        escolhe(a, c, "users", "Pessoas na frente da câmera", new String[] {"Uma", "Duas"}, e.pessoas - 1, w -> opcoes(a, k).escreve(chave, PESSOAS, w == 1 ? "2" : null), refaz);
        for (int i = 0; i < e.pessoas; i++) {
            String q = i == 0 ? MAO : MAO2;
            escolhe(a, c, "controller", e.pessoas == 1 ? "Mão que segura o controle" : "Mão do jogador " + (i + 1), new String[] {"Direita", "Esquerda"}, e.direita[i] ? 0 : 1, w -> opcoes(a, k).escreve(chave, q, w == 0 ? null : "esquerda"), refaz);
        }
        if (k == Console.WII && p.gestos) escolhe(a, c, "motion", "Outra mão", new String[] {"Faz o A e o B", "Segura o Nunchuk"}, e.nunchuk ? 1 : 0, w -> opcoes(a, k).escreve(chave, LIVRE, w == 1 ? "nunchuk" : "botoes"), refaz);
        escolhe(a, c, "buttons", "Controle ligado", new String[] {"Ajuda quem está na câmera", "É outro jogador"}, e.ajuda ? 0 : 1, w -> opcoes(a, k).escreve(chave, CONTROLE, w == 0 ? null : "outro"), refaz);
    }

    private interface Poe { void poe(int qual); }
    private static void escolhe(Activity a, LinearLayout c, String icone, String titulo, String[] nomes, int agora, Poe p, Runnable refaz) {
        Tela.linha(c, icone, titulo, nomes[agora], x -> new Sheet(a).setTitle(titulo).setSingleChoiceItems(nomes, agora, (q, w) -> { p.poe(w); q.dismiss(); refaz.run(); }).setNegativeButton("Cancelar", null).show());
    }

    /** O Android não pergunta mais: a pessoa precisa ir às permissões do app */
    static void semPermissao(Activity a) {
        new Sheet(a).setTitle("A câmera está sem permissão").setMessage("O Android não vai perguntar de novo. Para ligar, abra as permissões do Forja e deixe usar a câmera durante o uso do app.")
                .setPositiveButton("Abrir as permissões", (d, w) -> a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.getPackageName(), null)))).setNegativeButton("Fechar", null).show();
    }
}
