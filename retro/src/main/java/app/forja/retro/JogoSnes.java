// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.util.Log;
import android.view.KeyEvent;

import java.io.File;
import java.util.List;

import app.forja.core.celular.Recado;
import app.forja.tela.Mais;
import app.forja.tela.Opcoes;
import app.forja.tela.Snes;

/** O Super Nintendo: bsnes, ou bsnes-hd quando a tela larga de verdade está escolhida */
public final class JogoSnes extends JogoRetro {
    @Override Mais m() { return Snes.MAIS; }
    @Override String processo() { return "snes"; }
    @Override Toque.Desenho desenho() { return Toque.SNES; }
    @Override String[] nucleo() { return Snes.larga(v("proporcao", "tv")) ? new String[] {"bsneshd", Snes.NUCLEOS[1]} : new String[] {"bsnes", Snes.NUCLEOS[0]}; }
    @Override List<String> opcoes(File jogo, File pasta) { return Snes.nucleo(this, chave); }
    @Override boolean aoVivo(String o) { return !o.startsWith("bsnes_mode7_w") && !o.equals("bsnes_ppu_fast"); }   // trocar de modo de tela com o jogo aberto não é seguro
    @Override void abriu() { posta = -1; controles(); }
    @Override int jogadores() { return 5; }
    /** Automático: um controle na segunda entrada, e o adaptador do Super Nintendo quando há mais de dois jogadores */
    @Override void controles() {
        String v = valor(Snes.PORTA2);
        int p = v.equals("auto") ? quantosJogam() > 2 ? 257 : 1 : num("porta2");
        if (p != posta) Motor.porta(1, posta = p);
    }
    private int posta = -1;
    @Override boolean mouse() { return valor(Snes.PORTA2).equals("2"); }
    @Override boolean trocaNucleo(Opcoes.Opcao q, String antes, String depois) { return q == Snes.PROPORCAO && Snes.larga(antes) != Snes.larga(depois); }
    @Override String ajudaTrapacas() { return "Vale Game Genie (DD62-64D4) e Pro Action Replay (7E0DBE99)."; }

    /** Automático: o cenário 3D desce um passo quando o jogo ocupa quase todo o tempo do quadro, e sobe um quando sobra muito */
    @Override void mede(float ms, float quadro, float fps) {
        if (segundos < 5) return;
        lentos = ms > quadro * .72f ? lentos + 1 : 0;
        folgados = ms < quadro * .22f ? folgados + 1 : 0;
        Opcoes p = Snes.opcoes(this);
        String[] v = Snes.MODO7.valores;
        int i = Snes.MODO7.indice(valor(Snes.MODO7)), n = i;
        if (lentos >= 3 && i > 0) n = i - 1;
        else if (folgados >= 40 && i < 5 && p.proprio(chave, "teto") == null) n = i + 1;
        if (n == i) return;
        if (n < i) p.escreve(chave, "teto", v[n]);          // já foi demais uma vez: não sobe de novo sozinho
        p.escreve(chave, "medido", v[n]);
        lentos = folgados = 0;
        Motor.opcao("bsnes_mode7_scale", v[n] + "x");
        Log.i("Forja", "snes automático: cenário 3D " + v[i] + "x para " + v[n] + "x (" + ms + " ms)");
    }

    private static final int[][] CELULAR = {{Recado.A, Toque.A}, {Recado.B, Toque.B}, {Recado.UM, Toque.X}, {Recado.DOIS, Toque.Y}, {Recado.C, Toque.L}, {Recado.Z, Toque.R}, {Recado.MENOS, Toque.SELECT}, {Recado.MAIS, Toque.START},
            {Recado.CIMA, Toque.CIMA}, {Recado.BAIXO, Toque.BAIXO}, {Recado.ESQUERDA, Toque.ESQ}, {Recado.DIREITA, Toque.DIR}};
    @Override int[][] botoesDoCelular() { return CELULAR; }
    @Override int desenhoDoCelular() { return Recado.SNES; }

    @Override int botao(int tecla) {
        boolean letra = valor(Snes.TROCA).equals("letra");
        switch (tecla) {
            case KeyEvent.KEYCODE_BUTTON_A: return letra ? Toque.A : Toque.B;
            case KeyEvent.KEYCODE_BUTTON_B: return letra ? Toque.B : Toque.A;
            case KeyEvent.KEYCODE_BUTTON_X: return letra ? Toque.X : Toque.Y;
            case KeyEvent.KEYCODE_BUTTON_Y: return letra ? Toque.Y : Toque.X;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_Q: return Toque.L;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_W: return Toque.R;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return Toque.SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Toque.START;
            case KeyEvent.KEYCODE_DPAD_UP: return Toque.CIMA;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Toque.BAIXO;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Toque.ESQ;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Toque.DIR;
            case KeyEvent.KEYCODE_Z: return Toque.B;
            case KeyEvent.KEYCODE_X: return Toque.A;
            case KeyEvent.KEYCODE_A: return Toque.Y;
            case KeyEvent.KEYCODE_S: return Toque.X;
            default: return -1;
        }
    }

}
