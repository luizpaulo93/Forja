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

    /** As taxas que o Automático prende. 40 só fica lisa numa tela de 120 Hz, e 45 numa de 90 ou mais */
    private static boolean serve(int v, float hz) { return v == 30 || v == 40 && hz >= 119 || v == 45 && hz >= 89; }

    /** A taxa mais alta que o jogo segura sem oscilar, entre as que ele aceita; 0 quando nenhuma serve */
    static int taxaFirme(Leitura l, int[] aceitas, float hz) {
        int melhor = 0;
        for (int v : aceitas) if (serve(v, hz) && l.pior >= v * 0.97f && l.fps >= v * 0.99f && l.fps < v * 1.9f && v > melhor) melhor = v;
        return melhor;
    }

    /** O degrau de quadros acima ou abaixo de uma taxa, entre as que o jogo aceita, sem passar do limite que ele teria sozinho; 0 quando não há */
    static int vizinha(int taxa, boolean acima, int[] aceitas, int livre, float hz) {
        int melhor = 0;
        for (int v : new int[] {30, 40, 45, 60}) {
            if (v > livre || !(v == livre || serve(v, hz) && FrameRateCaps.contains(aceitas, v))) continue;
            if (acima ? v > taxa && (melhor == 0 || v < melhor) : v < taxa && v > melhor) melhor = v;
        }
        return melhor;
    }

    /**
     * A trava que se solta: com a taxa presa e firme por um minuto, tenta o degrau de cima. Se ele não segura, volta ao de antes e espera cada vez mais para tentar
     * de novo (5, 10, 20 e no máximo 40 minutos), para o jogo não ficar indo e voltando. Nunca desce abaixo da taxa em que a primeira medição prendeu o jogo: dali
     * para baixo quem resolve é a imagem. Uma leitura a cada 2 segundos
     */
    static final class Subida {
        static final int FIRME = 30, ASSENTA = 4, JANELA = 15;
        static final long ESPERA = 300_000, ESPERA_MAX = 2_400_000, PRAZO = 75_000, SEGURA = 600_000;
        private final float[] f = new float[JANELA];
        private int n, i, pula, firmes;
        private long desde, proxima, espera = ESPERA;
        int piso, taxa;   // a primeira trava, e a de agora; 0 = o Automático não prendeu este jogo
        int falhas;
        boolean provando;   // a taxa de agora ainda não provou que segura

        void comeca(int piso, int taxa) { this.piso = piso; this.taxa = taxa; provando = false; falhas = 0; espera = ESPERA; proxima = 0; limpa(0); }
        private void limpa(long agora) { n = 0; i = 0; firmes = 0; pula = ASSENTA; desde = agora; }

        private float quarto() { float[] c = Arrays.copyOf(f, n); Arrays.sort(c); return c[n / 4]; }
        private float media() { float[] c = Arrays.copyOf(f, n); Arrays.sort(c); return c[n / 2]; }

        /** A taxa para usar a partir de agora. pode: o aparelho está frio, fora da economia de energia, e o jogo aceita a troca aberto */
        int le(float fps, float carga, boolean pode, int acima, int abaixo, long agora) {
            if (taxa <= 0) return taxa;
            if (pula > 0) { pula--; return taxa; }
            f[i] = fps; i = (i + 1) % JANELA; if (n < JANELA) n++;
            firmes = fps >= taxa * 0.95f ? firmes + 1 : Math.max(0, firmes - 3);   // um engasgo de carregamento atrasa a tentativa, mas não a zera
            if (n < JANELA) return taxa;
            if (taxa > piso && abaixo > 0 && (quarto() < taxa * (provando ? 0.90f : 0.85f) || provando && agora - desde > PRAZO)) {
                falhas++;
                if (!provando && agora - desde >= SEGURA) espera = ESPERA; else if (falhas > 1) espera = Math.min(ESPERA_MAX, espera * 2);
                proxima = agora + espera;
                taxa = Math.max(piso, abaixo); provando = false;
                limpa(agora);
                return taxa;
            }
            if (provando && media() >= taxa * 0.95f) { provando = false; desde = agora; return taxa; }
            if (!provando && pode && acima > 0 && firmes >= FIRME && agora >= proxima && !(carga >= 0.97f)) {
                taxa = acima; provando = true;
                limpa(agora);
            }
            return taxa;
        }
    }

    /** O degrau em que um jogo novo começa, com a força do aparelho (app.forja.core.Forca) por cima: os mais simples no mais leve, os médios no máximo no portátil */
    static int comeco(int pelaPlaca, int forca) { return forca <= 1 ? ECONOMIA : forca == 2 ? Math.min(pelaPlaca, FLUIDO) : pelaPlaca; }

    /** O degrau de partida pela placa de vídeo, com os números que o driver dá: Adreno 8xx na base; as 7xx fortes, a Xclipse e as que não dá para medir, no portátil */
    static int partida(long fabricante, long placa) {
        if (fabricante != 0x5143) return FLUIDO;
        long alto = placa >>> 24;
        if (alto >= 0x44) return BONITO;
        if (alto == 0x43 || alto == 0x07 || placa == 0) return FLUIDO;
        return ECONOMIA;
    }
}
