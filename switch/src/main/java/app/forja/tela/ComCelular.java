// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.widget.LinearLayout;

import java.io.File;

import app.forja.core.Pastas.Console;
import app.forja.core.movimento.JogosDeMovimento;
import dev.peanuts.ui.Sheet;

/**
 * Jogar com um celular como controle, em todos os consoles: a opção na página do jogo e no menu dele aberto, e o que a pessoa escolheu. No Wii, e nos jogos de movimento do Wii U
 * e do Switch, ele é o controle que se mexe; nos outros, o do próprio console, com os botões na tela dele. Quem fala com o celular é app.forja.movimento
 */
public final class ComCelular {
    private ComCelular() {}
    private static final String CONTROLE = "camera-controle", CELULAR = "celular", QUANTOS = "celular-pessoas", NUNCHUK = "celular-nunchuk", TIPO = "celular-tipo", IP = "celular-ip";   // o primeiro nome é de quando havia a câmera, e fica para não perder a escolha
    public static final String TITULO = "Celular como controle";

    /** O que vale num jogo aberto com celular */
    public static final class Escolha {
        /** De um a quatro, cada um com o seu celular */
        public final int pessoas;
        /** O controle ligado aperta os botões de quem está com o celular, em vez de ser outro jogador. Cada pessoa tem o seu, e quem sobra é outro jogador */
        public final boolean ajuda;
        public final boolean nunchuk;
        /** Um jogo de dança: o celular vai de lado na mão (app.forja.core.celular.Pegada) */
        public final boolean danca;
        /** Só botões e direcionais, com o celular deitado: o controle do console, sem movimento */
        public final boolean completo;
        /** O controle por IP está ligado neste console: o jogo mostra o endereço, e qualquer navegador entra (app.forja.core.celular.Navegador) */
        public final boolean ip;
        public final Console console;
        public Escolha(Console console, int pessoas, boolean ajuda, boolean nunchuk, boolean danca, boolean completo, boolean ip) { this.console = console; this.pessoas = pessoas; this.ajuda = ajuda; this.nunchuk = nunchuk; this.danca = danca; this.completo = completo; this.ip = ip; }
        public Escolha semMovimento() { return new Escolha(console, pessoas, ajuda, false, false, true, ip); }
    }

    private static Opcoes daSwitch, doPs2;
    private static synchronized Opcoes opcoes(Context c, Console k) {
        if (k == Console.PS2) return doPs2 == null ? doPs2 = new Opcoes(new File(c.getFilesDir(), "mais/ps2-celular.json")) : doPs2;
        if (k != Console.SWITCH) return Mais.de(k).opcoes(c);
        return daSwitch == null ? daSwitch = new Opcoes(new File(c.getFilesDir(), "mais/switch-camera.json")) : daSwitch;
    }
    private static JogosDeMovimento.Perfil perfil(Console k, String chave, String nome) {
        return k == Console.WIIU ? JogosDeMovimento.wiiu(nome) : k == Console.WII ? JogosDeMovimento.wii(chave, nome) : k == Console.SWITCH ? JogosDeMovimento.daSwitch(chave, nome) : null;
    }
    /** Os consoles em que o mesmo jogo pode ser jogado dos dois jeitos */
    private static boolean doisJeitos(Console k) { return k == Console.WIIU || k == Console.SWITCH; }
    // ---- O controle por IP, uma chave para cada console ----

    /** Mais um celular leu o código: o jogo ganha outro lugar, até quatro */
    public static void maisUm(Context c, Console k, String chave, String nome) {
        Escolha e = escolha(c, k, chave, nome);
        if (e != null && e.ip && e.pessoas < 4) opcoes(c, k).escreve(chave, QUANTOS, String.valueOf(e.pessoas + 1));
    }

    /** Só os consoles com jogos que usam o movimento do controle */
    public static final Console[] COM_IP = {Console.SWITCH, Console.WII, Console.WIIU};
    public static boolean temIp(Console k) { return java.util.Arrays.asList(COM_IP).contains(k); }
    public static boolean porIp(Context c, Console k) { return temIp(k) && "1".equals(opcoes(c, k).proprio(null, IP)); }
    /** Ligado, todo jogo deste console abre esperando o celular, e mostra o endereço */
    public static void porIp(Context c, Console k, boolean liga) { opcoes(c, k).escreve(null, IP, liga ? "1" : null); }

    private static boolean completo(Context c, Console k, String chave, JogosDeMovimento.Perfil p) {
        if (k == Console.WII) return false;
        if (!doisJeitos(k)) return true;
        String v = opcoes(c, k).proprio(chave, TIPO);
        return v == null ? p == null : v.equals("botoes");
    }

    /** null quando este jogo abre sem celular. Vale o que a pessoa escolheu neste jogo; sem escolha, o celular só entra onde o controle por IP está ligado no console */
    public static Escolha escolha(Context c, Console k, String chave, String nome) {
        if (chave == null || chave.isEmpty()) return null;
        Opcoes o = opcoes(c, k);
        String liga = o.proprio(chave, CELULAR);
        boolean ip = porIp(c, k);
        if (liga == null ? !ip : !liga.equals("1")) return null;
        JogosDeMovimento.Perfil p = perfil(k, chave, nome);
        boolean completo = completo(c, k, chave, p);
        int n = "234".indexOf(String.valueOf(o.proprio(chave, QUANTOS))) + 2;   // sem escolha, um
        return new Escolha(k, n, !"outro".equals(o.proprio(chave, CONTROLE)), k == Console.WII && comNunchuk(o, chave, nome, p), !completo && p != null && p.danca, completo, ip);
    }

    /** Quase todo jogo de Wii vinha com o Nunchuk; os de festa e de dança, sem ele */
    private static boolean comNunchuk(Opcoes o, String chave, String nome, JogosDeMovimento.Perfil p) {
        String v = o.proprio(chave, NUNCHUK);
        return v == null ? p == null ? !JogosDeMovimento.semNunchuk(chave, nome) : p.nunchuk : v.equals("1");
    }

    /** Na página do jogo */
    public static void cartao(Activity a, LinearLayout pagina, Console k, String chave, String nome, Runnable refaz) { linhas(a, Tela.cartao(pagina, "Celular"), k, chave, nome, refaz); }

    private static void linhas(Activity a, LinearLayout c, Console k, String chave, String nome, Runnable refaz) {
        Escolha e = escolha(a, k, chave, nome);
        boolean completo = completo(a, k, chave, perfil(k, chave, nome));
        Tela.linha(c, "motion", TITULO, completo ? "Ele fica deitado, com os botões deste console. Use o Forja Controle, no mesmo Wi-Fi" : "Ele vira o controle, com giroscópio e botões. Use o Forja Controle, no mesmo Wi-Fi", null).toggle(c.getContext(), e != null, (x, liga) -> {
            opcoes(a, k).escreve(chave, CELULAR, liga ? "1" : porIp(a, k) ? "0" : null);
            refaz.run();
        });
        if (e == null) return;
        if (temIp(k)) Tela.linha(c, "link", "Controle por IP", e.ip ? "Ligado em todos os jogos deste console. O endereço e o código QR aparecem na tela do jogo" : "Para iPhone ou Android, sem instalar nada. Vale para todos os jogos deste console", null).toggle(c.getContext(), e.ip, (x, liga) -> { porIp(a, k, liga); if (!liga) opcoes(a, k).escreve(chave, CELULAR, "1"); refaz.run(); });
        if (e.danca && k != Console.WIIU) Tela.linha(c, "info", "Como segurar para dançar", "Na mão direita, braço solto, celular de lado, com o topo para a frente. " + (k == Console.WII ? "Nos menus, aponte o topo para a tela do jogo" : "Nos menus, use o direcional na tela dele"), null);
        escolhe(a, c, "users", "Celulares", new String[] {"Um", "Dois, um por jogador", "Três, um por jogador", "Quatro, um por jogador"}, e.pessoas - 1, w -> opcoes(a, k).escreve(chave, QUANTOS, w == 0 ? null : String.valueOf(w + 1)), refaz);
        if (doisJeitos(k)) escolhe(a, c, "motion", "Jeito de jogar", new String[] {"Com movimento, celular na mão", "Com todos os botões, celular deitado"}, e.completo ? 1 : 0, w -> opcoes(a, k).escreve(chave, TIPO, w == 1 ? "botoes" : "mexe"), refaz);
        if (k == Console.WII) escolhe(a, c, "controller", "Nunchuk", new String[] {"Sem ele", "Com ele, na tela do celular"}, e.nunchuk ? 1 : 0, w -> opcoes(a, k).escreve(chave, NUNCHUK, w == 1 ? "1" : "0"), refaz);
        escolhe(a, c, "buttons", "Controle ligado", new String[] {"Ajuda quem está com o celular", "É outro jogador"}, e.ajuda ? 0 : 1, w -> opcoes(a, k).escreve(chave, CONTROLE, w == 0 ? null : "outro"), refaz);
    }

    // ---- No menu do jogo aberto ----

    /** O que a linha do menu diz */
    public static String resumo(Context c, Console k, String chave, String nome) {
        Escolha e = escolha(c, k, chave, nome);
        return e == null ? "Desligado. Toque para ligar" : e.pessoas == 1 ? "Ligado, um celular" : "Ligado, até " + e.pessoas + " celulares";
    }
    /** Desligado, um toque já liga. Ligado, abre as escolhas, e fechar a folha as leva ao jogo. mudou: a tela do jogo lê a escolha de novo */
    public static void noMenu(Activity a, Console k, String chave, String nome, Runnable mudou) {
        if (chave == null || chave.isEmpty()) return;
        if (escolha(a, k, chave, nome) == null) { opcoes(a, k).escreve(chave, CELULAR, "1"); mudou.run(); return; }
        // os jogos destes consoles usam o tema do motor deles, sem as cores do Forja
        Context tema = k == Console.SNES || k == Console.N64 || k == Console.SWITCH ? a : Abertura.escuro(a);
        LinearLayout c = new LinearLayout(tema);
        c.setOrientation(LinearLayout.VERTICAL);
        boolean[] mexeu = {false};
        Runnable[] monta = {null};
        monta[0] = () -> { c.removeAllViews(); linhas(a, c, k, chave, nome, () -> { mexeu[0] = true; monta[0].run(); }); };
        monta[0].run();
        android.app.AlertDialog.Builder f = new Sheet(tema).setTitle(TITULO).setView(c).setPositiveButton("Pronto", null).setOnDismissListener(d -> { if (mexeu[0]) mudou.run(); });
        botoes(f, tema);
    }

    /** O motor do Wii, do GameCube e do Wii U troca os botões das janelas pelos do tema dele, que são escuros como o fundo */
    private static void botoes(android.app.AlertDialog.Builder f, Context tema) {
        android.app.AlertDialog d = f.show();
        if (d == null || tema instanceof Activity) return;
        for (int b : new int[] {-1, -2, -3}) { android.widget.Button x = d.getButton(b); if (x != null) x.setTextColor(0xFF6DB3FF); }
    }

    private interface Poe { void poe(int qual); }
    private static void escolhe(Activity a, LinearLayout c, String icone, String titulo, String[] nomes, int agora, Poe p, Runnable refaz) {
        Tela.linha(c, icone, titulo, nomes[agora], x -> botoes(new Sheet(c.getContext()).setTitle(titulo).setSingleChoiceItems(nomes, agora, (q, w) -> { p.poe(w); q.dismiss(); refaz.run(); }).setNegativeButton("Cancelar", null), c.getContext()));
    }
}
