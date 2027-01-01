// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.util.Log;
import android.view.KeyEvent;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import app.forja.core.Pastas.Console;
import app.forja.core.controle.Controles;
import app.forja.core.celular.Celulares;
import app.forja.core.celular.Pegada;
import app.forja.core.celular.Recado;
import app.forja.movimento.CenaCelular;
import app.forja.tela.ComCelular;

/**
 * Jogar com o celular nos jogos de Switch: cada um é um jogador com os dois Joy-Con, com o movimento no da direita, ou com um só, se o jogo pedir assim. Um jogo
 * que não aceita Joy-Con recebe um Pro Controller com esse movimento. O motor é o mesmo, compilado com nativo/switch/joycon.patch, e só entra em uso aqui.
 */
final class MovimentoSwitch implements app.forja.movimento.Console {
    /** Os aparelhos que o motor conhece com movimento (NXHOST_CAMERA): mais o jogador, vezes 4; mais 2 com o controle na mão direita; mais 1 para o movimento da esquerda */
    private static final int COM_MOVIMENTO = 0x0f0ca00;
    private static MovimentoSwitch este;

    /** Antes de Native.load: diz se este processo usa o motor com Joy-Con */
    static boolean prepara(GameActivity a, String id, String nome) {
        ComCelular.Escolha e = ComCelular.escolha(a, Console.SWITCH, id, nome);
        if (e == null) return false;
        if (este == null) este = new MovimentoSwitch(e);
        este.nome = nome == null ? "" : nome;
        return true;
    }
    static boolean ativo() { return este != null; }
    /** O jogador com celular que este controle ajuda, nos menus e no jogo: o de mesmo número, na ordem que vale em todos os consoles. -1: ele é outro jogador */
    private static int quem(int device) { int j = este == null || !este.e.ajuda ? -1 : Controles.vaga(device); return j < (este == null ? 0 : este.e.pessoas) ? j : -1; }
    static boolean ajuda(int device) { return quem(device) >= 0; }
    /** O aparelho com que os botões de um controle de verdade chegam ao motor: o de quem ele ajuda, ou ele mesmo */
    static int de(int device) { int j = quem(device); return j < 0 ? device : aparelho(j); }

    private final ComCelular.Escolha e;
    private final float[] m = new float[6];
    private final Pegada[] pegadas = {new Pegada(), new Pegada(), new Pegada(), new Pegada()};
    private CenaCelular cena;
    private String nome = "";
    private final boolean[] toque = new boolean[4];
    private long olhei;

    private MovimentoSwitch(ComCelular.Escolha e) { this.e = e; }
    private static int aparelho(int j) { return COM_MOVIMENTO | j << 2 | 2; }

    /** O motor já roda: quem joga com o celular entra antes dos controles, para serem os primeiros */
    static void comecou(GameActivity a, boolean naFrente, boolean parado) {
        if (este == null) return;
        MovimentoSwitch t = este;
        int[] vaga = new int[t.e.pessoas];
        for (int j = 0; j < vaga.length; j++) vaga[j] = Native.deviceAdded(aparelho(j), "Celular " + (j + 1), true);
        Log.i("Forja", "movimento: Switch, " + t.e.pessoas + " com celular, vagas " + Arrays.toString(vaga) + ", controle " + (t.e.ajuda ? "ajuda" : "outro jogador"));
        if (t.cena != null) t.cena.para();
        t.cena = new CenaCelular(a, t.e, t.nome, t);
        t.cena.menu(parado);
        if (naFrente) t.cena.volta();
    }
    /** Só para o teste em Android virtual, sem jogo nenhum: o motor com Joy-Con abre, conhece os dois jogadores e aceita o movimento e os botões (scripts/teste_consoles.py) */
    static void prova(GameActivity a) {
        este = new MovimentoSwitch(new ComCelular.Escolha(2, false, false, false));
        Native.motor();
        comecou(a, true, false);
        // mais dois, como com quatro celulares: o motor precisa dar um lugar a cada um
        int tres = aparelho(2), quatro = aparelho(3);
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova de quatro, vagas " + Native.deviceAdded(tres, "Celular 3", true) + " e " + Native.deviceAdded(quatro, "Celular 4", true)
                + ", movimento " + Native.padMotion(tres, 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(quatro, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_A, true)
                + ", direcional " + Native.axes(quatro, EIXOS, new float[] {1, 0}) + ", ZR " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_R2, true) + ", clique " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_THUMBL, true)), 10500);
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova do motor, vagas " + Native.devicePlayer(aparelho(0)) + " e " + Native.devicePlayer(aparelho(1))
                + ", movimento " + Native.padMotion(aparelho(0), 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(aparelho(1) | 1, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(aparelho(1), KeyEvent.KEYCODE_BUTTON_A, true)), 9000);
    }
    static void menu(boolean aberto) { if (este != null && este.cena != null) este.cena.menu(aberto); }
    static void volta() { if (este != null && este.cena != null) este.cena.volta(); }
    static void para() { if (este != null && este.cena != null) este.cena.para(); }

    @Override public void manda(Celulares j, long nanos) {
        for (int i = 0; i < j.quantos(); i++) {
            int d = aparelho(i);
            j.direto(i, nanos, m);
            if (e.danca && j.ligado(i)) pegadas[i].arruma(nanos, m, null);
            Native.padMotion(d, m[0], m[1], m[2], m[3], m[4], m[5]);
            j.outraMao(i, nanos, m); Native.padMotion(d | 1, m[0], m[1], m[2], m[3], m[4], m[5]);
        }
        if (nanos - olhei > 1_000_000_000L) { olhei = nanos; entraNaJanela(); }
    }

    /** O jogo abriu a janela de escolher jogadores: quem está com o celular entra sem precisar do L + R */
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
    /** Aqui o jogo soma o giro e a câmera dele segue a mão: cada medida vai ao motor assim que chega */
    @Override public boolean getNaHora() { return true; }
    @Override public void ligados(boolean[] l) { }
    private static final int[][] DO_CELULAR = {{Recado.A, KeyEvent.KEYCODE_BUTTON_A}, {Recado.B, KeyEvent.KEYCODE_BUTTON_B}, {Recado.UM, KeyEvent.KEYCODE_BUTTON_X}, {Recado.DOIS, KeyEvent.KEYCODE_BUTTON_Y}, {Recado.C, KeyEvent.KEYCODE_BUTTON_L1},
            {Recado.Z, KeyEvent.KEYCODE_BUTTON_R1}, {Recado.MENOS, KeyEvent.KEYCODE_BUTTON_SELECT}, {Recado.MAIS, KeyEvent.KEYCODE_BUTTON_START},
            {Recado.ZL, KeyEvent.KEYCODE_BUTTON_L2}, {Recado.ZR, KeyEvent.KEYCODE_BUTTON_R2}, {Recado.CLIQUE, KeyEvent.KEYCODE_BUTTON_THUMBL}};
    private static final int[] EIXOS = {android.view.MotionEvent.AXIS_X, android.view.MotionEvent.AXIS_Y};
    @Override public void celular(int jogador, int antes, int agora, float x, float y) {
        for (int[] b : DO_CELULAR) if (((antes ^ agora) & b[0]) != 0) Native.key(aparelho(jogador), b[1], (agora & b[0]) != 0);
        boolean mexe = x != 0 || y != 0;
        if (mexe || toque[jogador]) Native.axes(aparelho(jogador), EIXOS, new float[] {x, -y});
        toque[jogador] = mexe;
    }
}
