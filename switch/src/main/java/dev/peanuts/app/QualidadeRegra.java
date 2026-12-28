// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import java.util.Arrays;

/**
 * Quem decide no modo Automático da Qualidade, sem nada do Android, para o teste rodar no computador. Olha um minuto do jogo: quanto da taxa de quadros a placa
 * de vídeo ocupa e se a taxa está firme. Só desce quando a placa de vídeo é o limite, e só sobe com folga de sobra.
 */
final class QualidadeRegra {
    private QualidadeRegra() {}

    /** Um degrau do Automático é um nível do menu */
    static final int ECONOMIA = 1, FLUIDO = 2, BONITO = 3, MAXIMO = 4;

    static final int NADA = 0, DESCE = 1, SOBE = 2, PROCESSADOR = 3;
    static final int AMOSTRAS = 30, PULA = 15;   // de 2 em 2 segundos: um minuto, depois de meio minuto de aquecimento

    /** O que um minuto de jogo mostrou */
    static final class Leitura {
        final float fps, pior, carga;   // a mediana, o pior quarto e a parte do tempo em que a placa de vídeo trabalhou
        Leitura(float fps, float pior, float carga) { this.fps = fps; this.pior = pior; this.carga = carga; }
        /** Firme numa das taxas em que os jogos de Switch rodam: não há engasgo para resolver */
        boolean firme(int limite) {
            for (int g : new int[] {30, 40, 45, 60}) if (g <= limite + 1 && Math.abs(fps - g) < 1.2f && pior >= g * 0.94f) return true;
            return limite > 60 && fps >= limite * 0.96f && pior >= limite * 0.92f;
        }
    }

    static Leitura leitura(float[] fps, float[] gpuMs, int n) {
        float[] f = Arrays.copyOf(fps, n), c = new float[n];
        int k = 0;
        for (int i = 0; i < n; i++) if (gpuMs[i] > 0) c[k++] = gpuMs[i] * fps[i] / 1000f;
        Arrays.sort(f);
        Arrays.sort(c, 0, k);
        return new Leitura(f[n / 2], f[n / 4], k < n / 2 ? Float.NaN : c[k / 2]);
    }

    /** O passo depois de uma leitura. Sem o tempo da placa de vídeo não dá para saber quem segura o jogo: nada muda sozinho */
    static int passo(Leitura l, int limite) {
        if (Float.isNaN(l.carga)) return NADA;
        if (l.firme(limite)) return l.carga <= 0.45f ? SOBE : NADA;   // da tela portátil para a da base são 2,25 vezes mais pontos
        if (l.carga >= 0.88f) return DESCE;
        return l.fps < limite * 0.9f ? PROCESSADOR : NADA;
    }

    /** A taxa mais alta que o jogo segura sem oscilar, entre as que ele aceita; 0 quando nenhuma serve. 40 só fica liso numa tela de 120 Hz */
    static int taxaFirme(Leitura l, int[] aceitas, float hz) {
        int melhor = 0;
        for (int v : aceitas) {
            if (v != 30 && !(v == 40 && hz >= 119)) continue;
            if (l.pior >= v * 0.97f && l.fps >= v && l.fps < v * 1.9f && v > melhor) melhor = v;
        }
        return melhor;
    }

    /** O degrau de partida pela placa de vídeo, com os números que o driver dá: Adreno 8xx na base; as 7xx fortes, a Xclipse e as que não dá para medir, no portátil */
    static int partida(long fabricante, long placa) {
        if (fabricante != 0x5143) return FLUIDO;
        long alto = placa >>> 24;
        if (alto >= 0x44) return BONITO;
        if (alto == 0x43 || alto == 0x07 || placa == 0) return FLUIDO;
        return ECONOMIA;
    }
}
