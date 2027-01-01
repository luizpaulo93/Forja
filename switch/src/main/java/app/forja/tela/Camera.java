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
import app.forja.core.movimento.MaoEmControle.Resposta;
import dev.peanuts.ui.Sheet;

/** Jogar com a câmera, com um celular ou, no Wii, com os dois juntos, no lugar do controle de movimento: a opção na página dos jogos que a aceitam, e o que a pessoa escolheu. Quem lê a câmera é app.forja.movimento */
public final class Camera {
    private Camera() {}
    static final int PEDIDO = 7;
    private static final String LIGADA = "camera", MAO = "camera-mao", MAO2 = "camera-mao-2", PESSOAS = "camera-pessoas", CONTROLE = "camera-controle", LIVRE = "camera-livre", CELULAR = "celular", QUANTOS = "celular-pessoas", NUNCHUK = "celular-nunchuk", RESPOSTA = "camera-resposta";

    /** O que vale num jogo aberto com a câmera */
    public static final class Escolha {
        /** Quantos jogam: até dois na frente da câmera, até quatro com celular, e, com os dois juntos, o maior dos números */
        public final int pessoas, naCamera, celulares;
        public final boolean[] direita;
        /** O controle ligado aperta os botões do jogador da câmera, em vez de ser outro jogador. Com duas pessoas, cada uma tem o seu, e quem sobra é outro jogador */
        public final boolean ajuda;
        /** O braço livre faz o A e o B; ou a outra mão segura o Nunchuk */
        public final boolean gestos, nunchuk;
        /** Só com celular, sem a câmera */
        public final boolean celular;
        /** Entre a câmera demorar menos e tremer menos */
        public final app.forja.core.movimento.MaoEmControle.Resposta resposta;
        /** direita: a mão do controle de cada pessoa na câmera, e quem só tem o celular conta como direita */
        public Escolha(boolean[] direita, int celulares, boolean ajuda, boolean gestos, boolean nunchuk, app.forja.core.movimento.MaoEmControle.Resposta resposta) {
            this.resposta = resposta;
            naCamera = direita.length; this.celulares = celulares; pessoas = Math.max(naCamera, celulares); celular = naCamera == 0;
            this.direita = new boolean[pessoas];
            for (int i = 0; i < pessoas; i++) this.direita[i] = i >= naCamera || direita[i];
            this.ajuda = ajuda; this.gestos = gestos; this.nunchuk = nunchuk;
        }
        /** O corpo faz o movimento, e o celular, o ponteiro e os botões */
        public boolean juntos() { return naCamera > 0 && celulares > 0; }
        public Escolha semCamera() { return new Escolha(new boolean[0], celulares, ajuda, false, nunchuk, resposta); }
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
        if (chave == null || p == null && k != Console.WII) return null;
        Opcoes o = opcoes(c, k);
        boolean ajuda = !"outro".equals(o.proprio(chave, CONTROLE)), camera = p != null && "1".equals(o.proprio(chave, LIGADA));
        int celulares = "1".equals(o.proprio(chave, CELULAR)) ? "234".indexOf(String.valueOf(o.proprio(chave, QUANTOS))) + 2 : 0;   // sem escolha, um
        if (celulares > 0 && !(camera && k == Console.WII)) return new Escolha(new boolean[0], celulares, ajuda, false, k == Console.WII && celularComNunchuk(o, chave, nome, p), Resposta.FIRME);
        if (!camera) return null;
        int n = "2".equals(o.proprio(chave, PESSOAS)) ? 2 : 1;
        boolean[] d = new boolean[n];
        for (int i = 0; i < n; i++) d[i] = !"esquerda".equals(o.proprio(chave, i == 0 ? MAO : MAO2));
        boolean nunchuk = k == Console.WII && nunchuk(o, chave, p);
        return new Escolha(d, celulares, ajuda, p.gestos && !nunchuk, nunchuk, k == Console.WII ? resposta(o, chave) : Resposta.FIRME);
    }
    /** No Wii, a pessoa escolhe. O Wii U e o Switch seguem como estavam */
    private static Resposta resposta(Opcoes o, String chave) { String v = o.proprio(chave, RESPOSTA); return "firme".equals(v) ? Resposta.FIRME : "rapida".equals(v) ? Resposta.RAPIDA : Resposta.EQUILIBRADA; }
    private static boolean nunchuk(Opcoes o, String chave, JogosDeMovimento.Perfil p) { String v = o.proprio(chave, LIVRE); return v == null ? p.nunchuk : v.equals("nunchuk"); }

    /** Quase todo jogo de Wii vinha com o Nunchuk; os de festa e de dança, sem ele */
    private static boolean celularComNunchuk(Opcoes o, String chave, String nome, JogosDeMovimento.Perfil p) {
        String v = o.proprio(chave, NUNCHUK);
        return v == null ? p == null ? !JogosDeMovimento.semNunchuk(chave, nome) : p.nunchuk : v.equals("1");
    }

    public static void cartao(Activity a, LinearLayout pagina, Console k, String chave, String nome, Runnable refaz) {
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        if (p == null && k != Console.WII) return;
        LinearLayout c = Tela.cartao(pagina, "Movimento");
        Escolha q0 = escolha(a, k, chave, nome);
        boolean celular = q0 != null && q0.celulares > 0, wii = k == Console.WII;
        Tela.linha(c, "motion", "Jogar com o celular", "Ele vira o controle, com giroscópio e botões. Use o Forja Controle nele, no mesmo Wi-Fi. Vale ao abrir o jogo", null).toggle(a, celular, (x, liga) -> {
            opcoes(a, k).escreve(chave, CELULAR, liga ? "1" : null);
            if (liga && !wii) opcoes(a, k).escreve(chave, LIGADA, null);   // fora do Wii, um ou outro
            refaz.run();
        });
        if (celular) {
            escolhe(a, c, "users", "Celulares", new String[] {"Um", "Dois, um por jogador", "Três, um por jogador", "Quatro, um por jogador"}, q0.celulares - 1, w -> opcoes(a, k).escreve(chave, QUANTOS, w == 0 ? null : String.valueOf(w + 1)), refaz);
            if (wii && q0.celular) escolhe(a, c, "controller", "Nunchuk", new String[] {"Sem ele", "Com ele, na tela do celular"}, q0.nunchuk ? 1 : 0, w -> opcoes(a, k).escreve(chave, NUNCHUK, w == 1 ? "1" : "0"), refaz);
            if (q0.celular) escolhe(a, c, "buttons", "Controle ligado", new String[] {"Ajuda quem está com o celular", "É outro jogador"}, q0.ajuda ? 0 : 1, w -> opcoes(a, k).escreve(chave, CONTROLE, w == 0 ? null : "outro"), refaz);
        }
        if (p == null || !a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return;
        Escolha e = q0 != null && q0.naCamera > 0 && pode(a) ? q0 : null;
        String oQue = k == Console.SWITCH ? "o Joy-Con" : "o Wii Remote";
        Tela.linha(c, "eye", "Jogar com a câmera", "A sua mão vira " + oQue + ". " + (wii ? "Com o celular ligado junto, ele cuida do ponteiro e dos botões, e o corpo, do movimento. " : "") + "A imagem não é gravada nem enviada. Vale ao abrir o jogo", null).toggle(a, e != null, (x, liga) -> {
            if (liga && !pode(a)) { PedeCamera.abre(a, () -> { if (pode(a)) { opcoes(a, k).escreve(chave, LIGADA, "1"); if (!wii) opcoes(a, k).escreve(chave, CELULAR, null); } refaz.run(); }); return; }
            opcoes(a, k).escreve(chave, LIGADA, liga ? "1" : null);
            if (liga && !wii) opcoes(a, k).escreve(chave, CELULAR, null);
            refaz.run();
        });
        if (e == null) return;
        escolhe(a, c, "users", "Pessoas na frente da câmera", new String[] {"Uma", "Duas"}, e.naCamera - 1, w -> opcoes(a, k).escreve(chave, PESSOAS, w == 1 ? "2" : null), refaz);
        for (int i = 0; i < e.naCamera; i++) {
            String q = i == 0 ? MAO : MAO2;
            escolhe(a, c, "controller", e.naCamera == 1 ? "Mão que segura o controle" : "Mão do jogador " + (i + 1), new String[] {"Direita", "Esquerda"}, e.direita[i] ? 0 : 1, w -> opcoes(a, k).escreve(chave, q, w == 0 ? null : "esquerda"), refaz);
        }
        if (k == Console.WII && p.gestos) escolhe(a, c, "motion", "Outra mão", new String[] {"Faz o A e o B", "Segura o Nunchuk"}, e.nunchuk ? 1 : 0, w -> opcoes(a, k).escreve(chave, LIVRE, w == 1 ? "nunchuk" : "botoes"), refaz);
        if (wii) escolhe(a, c, "motion", "Resposta da câmera", new String[] {"Firme: treme menos e demora mais", "Equilibrada", "Rápida: demora menos e treme mais"}, e.resposta.ordinal(), w -> opcoes(a, k).escreve(chave, RESPOSTA, w == 0 ? "firme" : w == 2 ? "rapida" : null), refaz);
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
