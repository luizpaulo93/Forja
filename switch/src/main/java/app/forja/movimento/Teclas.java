// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento;

import static android.view.KeyEvent.*;

import app.forja.core.celular.Recado;

/** Os botões do celular nos jogos de Switch: o bit que vem da rede e a tecla que o motor conhece. O mesmo para o jogo montado e para o emulado */
public final class Teclas {
    private Teclas() {}
    public static final int[][] SWITCH = {{Recado.A, KEYCODE_BUTTON_A}, {Recado.B, KEYCODE_BUTTON_B}, {Recado.UM, KEYCODE_BUTTON_X}, {Recado.DOIS, KEYCODE_BUTTON_Y}, {Recado.C, KEYCODE_BUTTON_L1},
            {Recado.Z, KEYCODE_BUTTON_R1}, {Recado.MENOS, KEYCODE_BUTTON_SELECT}, {Recado.MAIS, KEYCODE_BUTTON_START},
            {Recado.ZL, KEYCODE_BUTTON_L2}, {Recado.ZR, KEYCODE_BUTTON_R2}, {Recado.CLIQUE, KEYCODE_BUTTON_THUMBL}, {Recado.CLIQUE2, KEYCODE_BUTTON_THUMBR},
            {Recado.CIMA, KEYCODE_DPAD_UP}, {Recado.BAIXO, KEYCODE_DPAD_DOWN}, {Recado.ESQUERDA, KEYCODE_DPAD_LEFT}, {Recado.DIREITA, KEYCODE_DPAD_RIGHT}};
}
