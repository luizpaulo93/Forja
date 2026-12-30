// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.view.Surface;

/** src/main/cpp/jni.cpp. Um jogo por processo; as chamadas que devolvem algo esperam a linha do jogo terminar o quadro */
final class Motor {
    private Motor() {}
    static { System.loadLibrary("forjaretro"); }

    interface Vibra { void vibra(int jogador, int forca); }
    static volatile Vibra aoVibrar;
    /** Chamado pela linha do jogo: a força vai de 0 a 65535 */
    static void vibra(int jogador, int forca) { Vibra v = aoVibrar; if (v != null) v.vibra(jogador, forca); }

    /** "" quando abriu, ou o motivo */
    static native String abre(String nucleo, String jogo, String sistema, String saves, String[] opcoes);
    static native String janela(Surface s, float hz);
    static native void taxaDaTela(float hz);
    static native void pausa(boolean p);
    static native void fecha();
    static native void botoes(int jogador, int bits);
    /** Analógicos, de -32768 a 32767 */
    static native void eixos(int jogador, int x, int y, int cx, int cy);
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
    /** O mesmo sem passar pelo Java, para um console de memória grande: tira() devolve um número (0, nada), e guarda() escreve o estado depois da cabeça e o esquece */
    static native long tira();
    static native boolean guarda(long qual, String arquivo, byte[] cabeca);
    static native boolean voltaDe(String arquivo, int pula);
    static native int[] foto();
    /** 0 quadros/s, 1 ms por quadro, 2 faltas de som, 3 proporção, 4 a 7 o lugar do jogo na tela (x, y, largura, altura), 8 a taxa do console, 9 a da tela, 10 o jogo não ligou */
    static native float[] medidas();
}
