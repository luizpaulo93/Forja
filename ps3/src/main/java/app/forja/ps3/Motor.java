// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps3;

import android.view.Surface;

/** src/main/cpp/android.cpp. Um programa por processo */
final class Motor {
    private Motor() {}
    static { System.loadLibrary("forjaps3"); }

    interface Ouvinte { void aviso(String s); void fim(int codigo, String erro); void vibra(int jogador, int fraco, int forte); }
    static volatile Ouvinte ouvinte;
    // chamados pelo motor, em linhas dele
    static void aviso(String s) { Ouvinte o = ouvinte; if (o != null) o.aviso(s); }
    static void fim(int codigo, String erro) { Ouvinte o = ouvinte; if (o != null) o.fim(codigo, erro); }
    static void vibra(int j, int fraco, int forte) { Ouvinte o = ouvinte; if (o != null) o.vibra(j, fraco, forte); }

    /** altura: 480, 720 ou 1080, o que o console diz ao programa que a TV aceita */
    static native void abre(String programa, String dados, int altura, int registro);
    static native void janela(Surface s);
    /** Botões na ordem do console; eixos de 0 a 255, 128 no meio */
    static native void controle(int jogador, int botoes, int lx, int ly, int rx, int ry);
    static native void controles(int n);
    static native void pausa(boolean p);
    static native void volume(float v);
    /** O mesmo aviso que o console manda quando a pessoa escolhe sair */
    static native void pedeSaida();
    /** 0 quadros mostrados, 1 ms por quadro, 2 e 3 o tamanho da imagem, 4 faltas de som */
    static native float[] medidas();
}
