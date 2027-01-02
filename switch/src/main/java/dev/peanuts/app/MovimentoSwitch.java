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
 * que não aceita Joy-Con recebe um Pro Controller com esse movimento. O motor é o mesmo, compilado com nativo/switch/joycon.patch, e só entra em uso nos jogos de movimento.
 * Nos outros, o celular é um Pro Controller, só com botões e direcionais, que qualquer um dos dois motores conhece.
 */
final class MovimentoSwitch implements app.forja.movimento.Console {
    /** Os aparelhos que o motor conhece com movimento (NXHOST_CAMERA): mais o jogador, vezes 4; mais 2 com o controle na mão direita; mais 1 para o movimento da esquerda */
    private static final int COM_MOVIMENTO = 0x0f0ca00, COMPLETO = 0x0f0cb00;
    private static MovimentoSwitch este;
    private static boolean motor;

    /** Antes de Native.load: diz se este processo usa o motor com Joy-Con */
    static boolean prepara(GameActivity a, String id, String nome) {
        ComCelular.Escolha e = ComCelular.escolha(a, Console.SWITCH, id, nome);
        // num jogo de movimento o motor já vem pronto para ele, e o celular pode ser ligado no menu, com o jogo aberto
        motor = e != null && !e.completo || app.forja.core.movimento.JogosDeMovimento.daSwitch(id, nome) != null;
        if (e == null) return false;
        if (este == null) este = new MovimentoSwitch(e);
        este.nome = nome == null ? "" : nome;
        return true;
    }
    static boolean ativo() { return este != null; }
    /** O celular é os Joy-Con: o jogo precisa estar na base */
    static boolean mexe() { return este != null && !este.e.completo; }
    static boolean motor() { return motor; }
    /** A pessoa ligou, desligou ou mudou o celular no menu. Os controles de verdade já largaram os lugares, e voltam depois (GameActivity.celularMudou) */
    static void muda(GameActivity a, String id, String nome, boolean naFrente, boolean parado) {
        boolean mexia = mexe();
        if (este != null) {
            if (este.cena != null) este.cena.fecha();
            for (int j = 0; j < este.e.pessoas; j++) Native.deviceRemoved(este.aparelho(j));
            este = null;
        }
        ComCelular.Escolha e = ComCelular.escolha(a, Console.SWITCH, id, nome);
        if (e != null) {
            if (!e.completo && !motor) {
                e = e.semMovimento();
                dev.peanuts.ui.Toasts.makeText(a, "Para jogar com movimento, feche e abra este jogo. Até lá, o celular fica com todos os botões", android.widget.Toast.LENGTH_LONG).show();
            }
            este = new MovimentoSwitch(e);
            este.nome = nome == null ? "" : nome;
        }
        if (mexe() != mexia && ScreenMode.fixed(id) == null) ScreenMode.muda(-1, 1 - ScreenMode.mode(a, id));
        comecou(a, naFrente, parado);
    }
    /** O jogador com celular que este controle ajuda, nos menus e no jogo: o de mesmo número, na ordem que vale em todos os consoles. -1: ele é outro jogador */
    private static int quem(int device) { int j = este == null || !este.e.ajuda ? -1 : Controles.vaga(device); return j < (este == null ? 0 : este.e.pessoas) ? j : -1; }
    static boolean ajuda(int device) { return quem(device) >= 0; }
    /** O aparelho com que os botões de um controle de verdade chegam ao motor: o de quem ele ajuda, ou ele mesmo */
    static int de(int device) { int j = quem(device); return j < 0 ? device : este.aparelho(j); }

    private final ComCelular.Escolha e;
    private final float[] m = new float[6];
    private final Pegada[] pegadas = {new Pegada(), new Pegada(), new Pegada(), new Pegada()};
    private CenaCelular cena;
    private String nome = "";
    private final boolean[] toque = new boolean[4], toque2 = new boolean[4];
    private long olhei;

    private GameActivity tela;
    private MovimentoSwitch(ComCelular.Escolha e) { this.e = e; }
    @Override public void maisUm() { if (tela == null) return; ComCelular.maisUm(tela, Console.SWITCH, tela.titleId(), nome); tela.celularMudou(); }
    private int aparelho(int j) { return (e.completo ? COMPLETO : COM_MOVIMENTO) | j << 2 | 2; }

    /** O motor já roda: quem joga com o celular entra antes dos controles, para serem os primeiros */
    static void comecou(GameActivity a, boolean naFrente, boolean parado) {
        if (este == null) return;
        MovimentoSwitch t = este;
        t.tela = a;
        int[] vaga = new int[t.e.pessoas];
        for (int j = 0; j < vaga.length; j++) vaga[j] = Native.deviceAdded(t.aparelho(j), "Celular " + (j + 1), true);
        Log.i("Forja", "movimento: Switch, " + t.e.pessoas + " com celular, vagas " + Arrays.toString(vaga) + ", " + (t.e.completo ? "com todos os botões" : "com movimento") + ", controle " + (t.e.ajuda ? "ajuda" : "outro jogador"));
        if (t.cena != null) t.cena.para();
        t.cena = new CenaCelular(a, t.e, t.nome, t);
        t.cena.menu(parado);
        if (naFrente) t.cena.volta();
    }
    /** Só para o teste em Android virtual, sem jogo nenhum: o motor com Joy-Con abre, conhece os dois jogadores e aceita o movimento e os botões (scripts/teste_consoles.py) */
    static void prova(GameActivity a) {
        motor = true;
        if ("forja".equals(a.getIntent().getStringExtra("motor"))) MotorDoForja.prova();
        este = new MovimentoSwitch(new ComCelular.Escolha(Console.SWITCH, 2, false, false, false, false, false));
        Native.motor();
        comecou(a, true, false);
        // mais dois, como com quatro celulares: o motor precisa dar um lugar a cada um
        int um = este.aparelho(0), dois = este.aparelho(1), tres = este.aparelho(2), quatro = este.aparelho(3);
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova de quatro, vagas " + Native.deviceAdded(tres, "Celular 3", true) + " e " + Native.deviceAdded(quatro, "Celular 4", true)
                + ", movimento " + Native.padMotion(tres, 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(quatro, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_A, true)
                + ", direcional " + Native.axes(quatro, EIXOS, new float[] {1, 0}) + ", ZR " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_R2, true) + ", clique " + Native.key(quatro, KeyEvent.KEYCODE_BUTTON_THUMBL, true)), 10500);
        // e um com todos os botões, ao lado deles
        int cinco = COMPLETO | 2;
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova do completo, vaga " + Native.deviceAdded(cinco, "Celular 5", true) + ", seta " + Native.key(cinco, KeyEvent.KEYCODE_DPAD_UP, true)
                + ", direcional da direita " + Native.axes(cinco, EIXOS2, new float[] {0, -1}) + ", clique " + Native.key(cinco, KeyEvent.KEYCODE_BUTTON_THUMBR, true)), 12000);
        a.getWindow().getDecorView().postDelayed(() -> Log.i("Forja", "movimento: prova do motor, vagas " + Native.devicePlayer(um) + " e " + Native.devicePlayer(dois)
                + ", movimento " + Native.padMotion(um, 0, 0, 9.8f, 0, 0, 0) + " " + Native.padMotion(dois | 1, 0, 0, 9.8f, 0, 0, 0) + ", botão " + Native.key(dois, KeyEvent.KEYCODE_BUTTON_A, true)), 9000);
    }
    static void menu(boolean aberto) { if (este != null && este.cena != null) este.cena.menu(aberto); }
    static void volta() { if (este != null && este.cena != null) este.cena.volta(); }
    static void para() { if (este != null && este.cena != null) este.cena.para(); }

    @Override public void manda(Celulares j, long nanos) {
        if (!e.completo) for (int i = 0; i < j.quantos(); i++) {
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

    @Override public int desenho() { return e.completo ? Recado.COMPLETO : Recado.SWITCH; }
    /** Aqui o jogo soma o giro e a câmera dele segue a mão: cada medida vai ao motor assim que chega */
    @Override public boolean getNaHora() { return true; }
    @Override public void ligados(boolean[] l) { }
    private static final int[][] DO_CELULAR = {{Recado.A, KeyEvent.KEYCODE_BUTTON_A}, {Recado.B, KeyEvent.KEYCODE_BUTTON_B}, {Recado.UM, KeyEvent.KEYCODE_BUTTON_X}, {Recado.DOIS, KeyEvent.KEYCODE_BUTTON_Y}, {Recado.C, KeyEvent.KEYCODE_BUTTON_L1},
            {Recado.Z, KeyEvent.KEYCODE_BUTTON_R1}, {Recado.MENOS, KeyEvent.KEYCODE_BUTTON_SELECT}, {Recado.MAIS, KeyEvent.KEYCODE_BUTTON_START},
            {Recado.ZL, KeyEvent.KEYCODE_BUTTON_L2}, {Recado.ZR, KeyEvent.KEYCODE_BUTTON_R2}, {Recado.CLIQUE, KeyEvent.KEYCODE_BUTTON_THUMBL}, {Recado.CLIQUE2, KeyEvent.KEYCODE_BUTTON_THUMBR},
            {Recado.CIMA, KeyEvent.KEYCODE_DPAD_UP}, {Recado.BAIXO, KeyEvent.KEYCODE_DPAD_DOWN}, {Recado.ESQUERDA, KeyEvent.KEYCODE_DPAD_LEFT}, {Recado.DIREITA, KeyEvent.KEYCODE_DPAD_RIGHT}};
    private static final int[] EIXOS = {android.view.MotionEvent.AXIS_X, android.view.MotionEvent.AXIS_Y}, EIXOS2 = {android.view.MotionEvent.AXIS_Z, android.view.MotionEvent.AXIS_RZ};
    @Override public void celular(int jogador, int antes, int agora, float x, float y, float x2, float y2) {
        for (int[] b : DO_CELULAR) if (((antes ^ agora) & b[0]) != 0) Native.key(aparelho(jogador), b[1], (agora & b[0]) != 0);
        boolean mexe = x != 0 || y != 0;
        if (mexe || toque[jogador]) Native.axes(aparelho(jogador), EIXOS, new float[] {x, -y});
        toque[jogador] = mexe;
        mexe = x2 != 0 || y2 != 0;
        if (mexe || toque2[jogador]) Native.axes(aparelho(jogador), EIXOS2, new float[] {x2, -y2});
        toque2[jogador] = mexe;
    }
}
