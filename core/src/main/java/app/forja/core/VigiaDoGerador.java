// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

/**
 * Quando o "30 reais, 60 na tela" para e quando volta, sem nada do Android. Criar quadros gasta a placa de vídeo: se com isso o jogo cai abaixo de 27 por dez
 * segundos, o gerador só piora. Ele para, e tenta de novo depois de um minuto firme, no máximo três vezes, com o dobro da espera a cada uma.
 */
public final class VigiaDoGerador {
    public static final float MINIMO = 27, FIRME = 29;
    static final long LENTO = 10_000, ESPERA = 60_000;
    static final int TENTATIVAS = 3;

    public boolean ligado = true;
    private long lentoDesde = -1, firmeDesde = -1, espera = ESPERA;
    private int tentou;

    /** fps: os quadros do próprio jogo, sem os criados */
    public boolean le(float fps, boolean frio, long agora) {
        if (ligado) {
            firmeDesde = -1;
            if (!frio) { para(); return false; }
            if (fps >= MINIMO) lentoDesde = -1;
            else if (lentoDesde < 0) lentoDesde = agora;
            else if (agora - lentoDesde >= LENTO) { para(); tentou++; espera *= 2; }
        } else {
            if (!frio || fps < FIRME) firmeDesde = -1;
            else if (firmeDesde < 0) firmeDesde = agora;
            else if (tentou <= TENTATIVAS && agora - firmeDesde >= espera / 2) { ligado = true; lentoDesde = -1; firmeDesde = -1; }
        }
        return ligado;
    }
    private void para() { ligado = false; lentoDesde = -1; firmeDesde = -1; }
}
