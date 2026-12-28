// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.view.Surface;

/** src/main/cpp/jni.cpp. Um jogo por processo; as chamadas que devolvem algo esperam a linha do jogo terminar o quadro */
final class Motor {
    private Motor() {}
    static { System.loadLibrary("forjaretro"); }

    /** "" quando abriu, ou o motivo */
    static native String abre(String nucleo, String jogo, String sistema, String saves, String[] opcoes);
    static native String janela(Surface s, float hz);
    static native void taxaDaTela(float hz);
    static native void pausa(boolean p);
    static native void fecha();
    static native void botoes(int jogador, int bits);
    static native void mouse(int dx, int dy, int botoes);
    static native void porta(int p, int tipo);
    static native void opcao(String k, String v);
    static native void velocidade(float v);
    static native void volume(float v);
    static native void reinicia();
    static native void imagem(float proporcao, int inteira, int filtro, int lados, float corte, float brilho, float cor, float linhas, int alto);
    static native void trapacas(String[] l);
    static native byte[] estado();
    static native boolean volta(byte[] e);
    static native int[] foto();
    /** 0 quadros/s, 1 ms por quadro, 2 faltas de som, 3 proporção, 4 a 7 o lugar do jogo na tela (x, y, largura, altura), 8 a taxa do console, 9 a da tela */
    static native float[] medidas();
}
