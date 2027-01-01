// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.util.Log;
import android.view.KeyEvent;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import app.forja.core.Pastas.Console;
import app.forja.core.controle.Controles;
import app.forja.core.celular.Recado;
import app.forja.core.movimento.Fonte;
import app.forja.movimento.CartaoMovimento.Botao;
import app.forja.movimento.Cena;
import app.forja.movimento.CenaMovimento;
import app.forja.tela.Camera;

/**
 * Jogar com o corpo nos jogos de Switch: cada pessoa na frente da câmera é um jogador com os dois Joy-Con, um em cada mão, ou com um só, se o jogo pedir assim. Um jogo
 * que não aceita Joy-Con recebe um Pro Controller com o movimento da mão escolhida. O motor é o mesmo, compilado com nativo/switch/joycon.patch, e só entra em uso aqui.
 */
final class MovimentoSwitch implements Cena.Console {
    /** Os aparelhos que o motor conhece como jogadores da câmera (NXHOST_CAMERA): mais o jogador, vezes 4; mais 2 com o controle na mão direita; mais 1 para o movimento da esquerda */
    private static final int CAMERA = 0x0f0ca00;
    private static MovimentoSwitch este;

    /** Antes de Native.load: diz se este processo usa o motor com Joy-Con */
    static boolean prepara(GameActivity a, String id, String nome) {
        Camera.Escolha e = Camera.escolha(a, Console.SWITCH, id, nome);
        if (e == null) return false;
        if (!e.celular && !Camera.pode(a)) { dev.peanuts.ui.Toasts.makeText(a, "O Forja está sem a permissão da câmera. Ligue de novo Jogar com a câmera, na página do jogo", android.widget.Toast.LENGTH_LONG).show(); return false; }
        if (este == null) este = new MovimentoSwitch(e);
        este.nome = nome == null ? "" : nome;
        return true;
    }
    static boolean ativo() { return este != null; }
    /** O jogador da câmera que este controle ajuda, nos menus e no jogo: o de mesmo número, na ordem que vale em todos os consoles. -1: ele é outro jogador */
    private static int quem(int device) { int j = este == null || !este.e.ajuda ? -1 : Controles.vaga(device); return j < (este == null ? 0 : este.e.pessoas) ? j : -1; }
    static boolean ajuda(int device) { return quem(device) >= 0; }
    /** O aparelho com que os botões de um controle de verdade chegam ao motor: o de quem ele ajuda, ou ele mesmo */
    static int de(int device) { int j = quem(device); return j < 0 ? device : este.aparelho(j); }

    private final Camera.Escolha e;
    private final float[] m = new float[6];
    private Cena cena;
    private String nome = "";
    private final boolean[] toque = new boolean[4];
    private long olhei;

    private MovimentoSwitch(Camera.Escolha e) { this.e = e; }
    private int aparelho(int j) { return CAMERA | j << 2 | (e.direita[j] ? 2 : 0); }

    /** O motor já roda: os jogadores da câmera entram antes dos controles, para serem os primeiros */
    static void comecou(GameActivity a, boolean naFrente, boolean parado) {
        if (este == null) return;
        MovimentoSwitch t = este;
        int[] vaga = new int[t.e.pessoas];
        for (int j = 0; j < vaga.length; j++) vaga[j] = Native.deviceAdded(t.aparelho(j), "Câmera " + (j + 1), true);
        Log.i("Forja", "movimento: Switch, " + t.e.pessoas + " na câmera, vagas " + Arrays.toString(vaga) + ", mãos " + Arrays.toString(t.e.direita) + ", controle " + (t.e.ajuda ? "ajuda" : "outro jogador"));
        if (t.cena != null) t.cena.para();
        t.cena = Cena.nova(a, t.e, t.nome, BOTOES, t);
        t.cena.menu(parado);
        if (naFrente) t.cena.volta();
    }
    /** Só para o teste em Android virtual, sem jogo nenhum: o motor com Joy-Con abre, conhece os dois jogadores e aceita o movimento e os botões (scripts/teste_consoles.py) */
    static void prova(GameActivity a) {
        este = new MovimentoSwitch(new Camera.Escolha(new boolean[] {true, false}, 0, false, true, false, app.forja.core.movimento.MaoEmControle.Resposta.FIRME));
        Native.motor();
        comecou(a, true, false);
        // mais dois, como com quatro celulares: o motor precisa dar um lugar a cada um
        int tres = CAMERA | 2 << 2 | 2, quatro = CAMERA | 3 << 2 | 2;
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova de quatro, vagas " + Native.deviceAdded(tres, "Celular 3", true) + " e " + Native.deviceAdded(quatro, "Celular 4", true)
                + ", movimento " + Native.padMotion(tres, 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(quatro, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_A, true)), 10500);
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova do motor, vagas " + Native.devicePlayer(este.aparelho(0)) + " e " + Native.devicePlayer(este.aparelho(1))
                + ", movimento " + Native.padMotion(este.aparelho(0), 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(este.aparelho(1) | 1, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(este.aparelho(1), KeyEvent.KEYCODE_BUTTON_A, true)
                + ", vê " + ((CenaMovimento) este.cena).getJogadores().gente(0) + " " + ((CenaMovimento) este.cena).getJogadores().gente(1)), 9000);
    }
    static void menu(boolean aberto) { if (este != null && este.cena != null) este.cena.menu(aberto); }
    static void volta() { if (este != null && este.cena != null) este.cena.volta(); }
    static void para() { if (este != null && este.cena != null) este.cena.para(); }

    @Override public void manda(Fonte j, long nanos) {
        for (int i = 0; i < j.quantos(); i++) {
            int d = aparelho(i), esquerda = e.direita[i] ? 0 : 1;
            j.sensores(i, nanos, m); Native.padMotion(d | esquerda, m[0], m[1], m[2], m[3], m[4], m[5]);
            j.outraMao(i, nanos, m); Native.padMotion(d | 1 - esquerda, m[0], m[1], m[2], m[3], m[4], m[5]);
        }
        if (nanos - olhei > 1_000_000_000L) { olhei = nanos; entraNaJanela(); }
    }

    /** O jogo abriu a janela de escolher jogadores: quem está na câmera entra sem precisar do L + R */
    private void entraNaJanela() {
        byte[] b = Native.ctrlState();
        dev.peanuts.controllers.JoinState s = b == null ? null : dev.peanuts.controllers.JoinState.parse(new String(b, StandardCharsets.UTF_8));
        if (s == null) return;
        for (int i = 0; i < Math.min(e.pessoas, s.max); i++) {
            int d = aparelho(i);
            boolean entrou = false;
            for (dev.peanuts.controllers.JoinState.Slot q : s.slots) entrou |= q.device == d;
            if (entrou) continue;
            for (boolean baixo : new boolean[] {true, false}) { Native.key(d, KeyEvent.KEYCODE_BUTTON_L1, baixo); Native.key(d, KeyEvent.KEYCODE_BUTTON_R1, baixo); }
            return;   // um de cada vez, na ordem
        }
    }

    @Override public int desenho() { return Recado.SWITCH; }
    @Override public void ligados(boolean[] l) { }
    private static final int[][] DO_CELULAR = {{Recado.A, KeyEvent.KEYCODE_BUTTON_A}, {Recado.B, KeyEvent.KEYCODE_BUTTON_B}, {Recado.UM, KeyEvent.KEYCODE_BUTTON_X}, {Recado.DOIS, KeyEvent.KEYCODE_BUTTON_Y}, {Recado.C, KeyEvent.KEYCODE_BUTTON_L1},
            {Recado.Z, KeyEvent.KEYCODE_BUTTON_R1}, {Recado.MENOS, KeyEvent.KEYCODE_BUTTON_SELECT}, {Recado.MAIS, KeyEvent.KEYCODE_BUTTON_START}};
    private static final int[] EIXOS = {android.view.MotionEvent.AXIS_X, android.view.MotionEvent.AXIS_Y};
    @Override public void celular(int jogador, int antes, int agora, float x, float y) {
        for (int[] b : DO_CELULAR) if (((antes ^ agora) & b[0]) != 0) botao(jogador, b[1], (agora & b[0]) != 0);
        boolean mexe = x != 0 || y != 0;
        if (mexe || toque[jogador]) Native.axes(aparelho(jogador), EIXOS, new float[] {x, -y});
        toque[jogador] = mexe;
    }

    @Override public void botao(int jogador, int codigo, boolean aperta) { Native.key(aparelho(jogador), codigo, aperta); }
    @Override public void gesto(int jogador, boolean b, boolean aperta) { botao(jogador, b ? KeyEvent.KEYCODE_BUTTON_B : KeyEvent.KEYCODE_BUTTON_A, aperta); }

    private static final List<Botao> BOTOES = Arrays.asList(new Botao("A", "A", KeyEvent.KEYCODE_BUTTON_A), new Botao("B", "B", KeyEvent.KEYCODE_BUTTON_B), new Botao("X", "X", KeyEvent.KEYCODE_BUTTON_X), new Botao("Y", "Y", KeyEvent.KEYCODE_BUTTON_Y),
            new Botao("L", "L", KeyEvent.KEYCODE_BUTTON_L1), new Botao("R", "R", KeyEvent.KEYCODE_BUTTON_R1), new Botao("−", "Menos", KeyEvent.KEYCODE_BUTTON_SELECT), new Botao("+", "Mais", KeyEvent.KEYCODE_BUTTON_START));
}
