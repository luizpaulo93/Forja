// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;

public class MovimentoTest {
    private static final int QUADRO = 33_333_333;

    /** Uma pessoa em pé de frente para a câmera, com o braço direito esticado para ela e o polegar para cima; mx, my é onde a mão está, em metros */
    private static AchaCorpo.Corpo pessoa(double mx, double my, double dirX, double dirY, double dirZ) {
        AchaCorpo.Corpo c = new AchaCorpo.Corpo();
        c.largura = 640; c.altura = 480;
        Arrays.fill(c.certeza, 1);
        double[][] p = new double[33][3];
        p[11] = new double[] {0.18, -0.5, 0}; p[12] = new double[] {-0.18, -0.5, 0}; p[23] = new double[] {0.1, 0, 0}; p[24] = new double[] {-0.1, 0, 0};
        p[16] = new double[] {mx, my, -0.4};
        p[14] = new double[] {mx - dirX * 0.25, my - dirY * 0.25, -0.4 - dirZ * 0.25};
        for (int i = 0; i < 2; i++) p[18 + i * 2] = new double[] {mx + dirX * 0.08, my + dirY * 0.08 + (i == 0 ? 0.03 : -0.03), -0.4 + dirZ * 0.08};
        for (int i = 0; i < 33; i++) {
            c.mx[i] = (float) p[i][0]; c.my[i] = (float) p[i][1]; c.mz[i] = (float) p[i][2];
            c.x[i] = (float) (320 + p[i][0] * 300); c.y[i] = (float) (300 + p[i][1] * 300);
        }
        return c;
    }

    @Test public void paradoMarcaSoAGravidade() {
        MaoEmControle m = new MaoEmControle(true);
        AchaCorpo.Corpo c = pessoa(-0.3, -0.3, 0, 0, -1);   // apontando para a câmera
        assertTrue(MaoEmControle.ve(c, true));
        for (int i = 0; i < 60; i++) m.ponto(c, (long) i * QUADRO);
        float[] g = new float[3];
        for (int i = 0; i < 50; i++) m.le(60L * QUADRO + i * 10_000_000L, g);
        assertArrayEquals(new float[] {0, -1, 0}, g, 0.02f);
    }

    @Test public void apontadoParaOChaoAGravidadeVaiParaAFrente() {
        MaoEmControle m = new MaoEmControle(true);
        AchaCorpo.Corpo c = pessoa(-0.3, 0, 0, 1, 0);
        for (int i = 0; i < 60; i++) m.ponto(c, (long) i * QUADRO);
        float[] g = new float[3];
        for (int i = 0; i < 50; i++) m.le(60L * QUADRO + i * 10_000_000L, g);
        assertEquals(1, g[2], 0.05);
        assertEquals(1, Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]), 0.05);
    }

    /** A mão balança de um lado para o outro: o controle sente a aceleração, no lado certo, com pouco atraso */
    @Test public void balancarAMaoVira() {
        MaoEmControle m = new MaoEmControle(true);
        java.util.Random r = new java.util.Random(4);
        double w = 2 * Math.PI * 1.5, amp = 0.25;
        int n = 300, passo = 100;   // 3 s, de 10 em 10 ms, depois do primeiro
        double[] sai = new double[n], real = new double[n + 40];
        float[] g = new float[3];
        int q = 0;
        for (int i = 0; i < n + passo; i++) {
            long t = i * 10_000_000L;
            while ((long) q * QUADRO <= t) { double s = q * (QUADRO / 1e9); m.ponto(pessoa(-0.2 + amp * Math.sin(w * s) + r.nextGaussian() * 0.004, -0.3, 0, 0, -1), (long) q * QUADRO); q++; }
            m.le(t, g);
            if (i >= passo) sai[i - passo] = g[0];
        }
        // apontando para a câmera, a esquerda do controle é a direita da imagem; o que o acelerômetro marca é a força, com o sinal trocado
        for (int i = 0; i < real.length; i++) { double s = (i + passo - 40) * 0.01; real[i] = amp * w * w * Math.sin(w * s) / 9.80665; }
        double melhor = -1; int atraso = -1;
        for (int d = 0; d <= 30; d++) {
            double ab = 0, aa = 0, bb = 0;
            for (int i = 0; i < n; i++) { double a = sai[i], b = real[i + 40 - d]; ab += a * b; aa += a * a; bb += b * b; }
            double k = ab / Math.sqrt(aa * bb);
            if (k > melhor) { melhor = k; atraso = d; }
        }
        assertTrue("semelhança " + melhor, melhor > 0.9);
        assertTrue("atraso " + atraso * 10 + " ms", atraso <= 11);
    }

    @Test public void aMaoSomeEOMovimentoPara() {
        MaoEmControle m = new MaoEmControle(true);
        for (int i = 0; i < 20; i++) m.ponto(pessoa(-0.3 + 0.02 * i * i % 0.5, -0.3, 0, 0, -1), (long) i * QUADRO);
        for (int i = 0; i < 40; i++) m.sumiu();
        float[] g = new float[3];
        for (int i = 0; i < 50; i++) m.le(i * 10_000_000L, g);
        assertEquals(1, Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]), 0.05);
    }

    @Test public void semNinguemNaoLeOsPontos() {
        int[] vezes = new int[2];
        AchaCorpo a = new AchaCorpo(new AchaCorpo.Modelos() {
            @Override public void procura(ByteBuffer e, float[] caixas, float[] notas) { vezes[0]++; Arrays.fill(notas, -9); }
            @Override public float pontos(ByteBuffer e, float[] p, float[] m) { vezes[1]++; return 0; }
        });
        AchaCorpo.Imagem im = new AchaCorpo.Imagem();
        im.largura = im.linhaY = im.linhaUV = 64; im.altura = 48; im.passoUV = 2; im.giro = 90;
        im.y = new byte[64 * 48]; im.u = new byte[64 * 24]; im.v = new byte[64 * 24];
        assertFalse(a.acha(im, new AchaCorpo.Corpo()));
        assertArrayEquals(new int[] {1, 0}, vezes);
        assertEquals(48, im.larguraEmPe());
    }

    @Test public void soOsJogosDaLista() {
        for (String s : new String[] {"Just Dance 2015", "JUST DANCE® 2014", "Just Dance:\nDisney Party 2", "Just Dance Kids 2014", "JUSTDANCE Wii U"}) assertTrue(s, JogosDeMovimento.wiiu(s));
        for (String s : new String[] {"Mario Kart 8", "Dance Central", "Just Drive", "", null}) assertFalse(String.valueOf(s), JogosDeMovimento.wiiu(s));
    }
}
