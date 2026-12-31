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

    /** O controle girado pela mão, a uma velocidade conhecida: o giro sai nela, no eixo certo, e a gravidade fica do lado certo */
    @Test public void girarAMaoVira() {
        double w = 2;   // rad/s: a ponta do controle sobe
        MaoEmControle m = new MaoEmControle(true);
        float[] s = new float[6];
        for (int i = 0; i < 20; i++) { double a = w * i * QUADRO / 1e9; m.ponto(pessoa(-0.3, -0.3, 0, -Math.sin(a), -Math.cos(a)), (long) i * QUADRO); for (int k = 0; k < 4; k++) m.sensores(i * (long) QUADRO + k * 8_000_000L, s); }
        assertEquals("para cima é o eixo x, positivo", w, s[3], 0.3);
        assertEquals(0, s[4], 0.1); assertEquals(0, s[5], 0.1);
        m = new MaoEmControle(true);
        for (int i = 0; i < 30; i++) { double a = w * i * QUADRO / 1e9; m.ponto(pessoa(-0.3, -0.3, Math.sin(a), 0, -Math.cos(a)), (long) i * QUADRO); for (int k = 0; k < 4; k++) m.sensores(i * (long) QUADRO + k * 8_000_000L, s); }
        // a pessoa olha para a câmera: a direita da imagem é a esquerda dela, e virar para a esquerda é positivo em volta de z
        assertEquals("para a esquerda é o eixo z, positivo", w, s[5], 0.3);
        assertEquals(0, s[3], 0.1);
    }

    /** A mão com a palma para baixo, ou girando: o giro em volta da linha sai à parte, a gravidade fica reta, e juntar os dois dá o que o sensor marcaria */
    @Test public void oGiroDaMaoSaiAParte() {
        for (double r : new double[] {Math.PI / 2, -Math.PI / 2, 0.5, -2.5}) {
            MaoEmControle m = new MaoEmControle(true);
            for (int i = 0; i < 60; i++) m.ponto(rolada(r), (long) i * QUADRO);
            float[] a = new float[6], s = new float[7];
            for (int i = 0; i < 50; i++) { long t = 60L * QUADRO + i * 10_000_000L; m.sensoresSemRolar(t, s); m.sensores(t, a); }
            assertEquals(r, s[6], 0.02);
            assertEquals(0, s[0], 0.2); assertEquals(9.8, s[2], 0.2); assertEquals(0, s[4], 0.05);
            assertEquals("girado para a direita, a direita do controle fica para baixo", -9.8 * Math.sin(r), a[0], 0.2);
            assertEquals(9.8 * Math.cos(r), a[2], 0.2);
        }
        double w = 3;   // girando sem parar: o giro todo sai pela parte tirada, também na volta de PI para -PI
        MaoEmControle m = new MaoEmControle(true);
        float[] s = new float[7]; double antes = 0, soma = 0, pior = 0; int q = 0;
        for (int i = 0; i < 300; i++) {
            long t = i * 8_000_000L;
            while ((long) q * QUADRO <= t) { m.ponto(rolada(w * q * QUADRO / 1e9), (long) q * QUADRO); q++; }
            m.sensoresSemRolar(t, s);
            if (i > 40) { double d = s[6] - antes; soma += d < -Math.PI ? d + 2 * Math.PI : d; pior = Math.max(pior, Math.abs(s[4])); }
            antes = s[6];
        }
        assertEquals(w * 259 * 0.008, soma, 0.3);
        assertTrue("sobra de giro " + pior, pior < 1.5);
    }
    /** Apontando para a câmera, com o controle girado r em volta da própria linha */
    private static AchaCorpo.Corpo rolada(double r) {
        AchaCorpo.Corpo c = pessoa(-0.3, -0.3, 0, 0, -1);
        for (int p : new int[] {18, 20}) {
            float x = c.mx[p] - c.mx[16], y = c.my[p] - c.my[16];   // a pessoa olha para a câmera: a direita dela é a esquerda da imagem, e y cresce para baixo
            c.mx[p] = c.mx[16] + (float) (x * Math.cos(r) + y * Math.sin(r)); c.my[p] = c.my[16] + (float) (y * Math.cos(r) - x * Math.sin(r));
        }
        return c;
    }

    @Test public void paradoNoAndroidMarcaAGravidadeParaCima() {
        MaoEmControle m = new MaoEmControle(true);
        for (int i = 0; i < 60; i++) m.ponto(pessoa(-0.3, -0.3, 0, 0, -1), (long) i * QUADRO);
        float[] s = new float[6];
        for (int i = 0; i < 50; i++) m.sensores(60L * QUADRO + i * 10_000_000L, s);
        assertArrayEquals(new float[] {0, 0, 9.81f, 0, 0, 0}, s, 0.2f);
        for (int i = 60; i < 120; i++) m.ponto(pessoa(-0.3, 0, 0, 1, 0), (long) i * QUADRO);   // apontado para o chão, a frente é que fica embaixo
        for (int i = 0; i < 50; i++) m.sensores(120L * QUADRO + i * 10_000_000L, s);
        assertEquals(-9.81, s[1], 0.5);
    }

    /** Dois modelos de mentira: as pessoas são os x dados, em pixels, com o recorte de 300 de lado */
    private static final class Gente implements AchaCorpo.Modelos {
        float[] onde = {}; AchaCorpo a; int procuras;
        final float[] anc = AchaCorpo.ancoras();
        @Override public void procura(ByteBuffer e, float[] caixas, float[] notas) {
            procuras++;
            Arrays.fill(notas, -9);
            float m = procuras % 2 == 1 ? 640 : 384;
            for (int q = 0; q < onde.length; q++) for (int r = 0; r < 2; r++) {   // o modelo acha cada pessoa mais de uma vez
                int k = 1000 + q * 10 + r;
                float x = (onde[q] + r * 4 - 320 + m / 2) / m, y = (300 - 240 + m / 2) / m;
                notas[k] = 3 - q - r * 0.1f;
                caixas[k * 12 + 4] = (x - anc[k * 2]) * 224; caixas[k * 12 + 5] = (y - anc[k * 2 + 1]) * 224;
                caixas[k * 12 + 6] = caixas[k * 12 + 4]; caixas[k * 12 + 7] = caixas[k * 12 + 5] - 120 / m * 224;
            }
        }
        float cx, lado;   // o recorte que o teste quer ler, posto por fora
        int vez;
        @Override public float pontos(ByteBuffer e, float[] p, float[] m) {
            // a imagem de teste é uma rampa da esquerda para a direita: a cor do meio do recorte diz onde ele está
            float v = e.asFloatBuffer().get((128 * 256 + 128) * 3) * 255 / 219 * 640 * 219 / 255;
            float perto = -1;
            for (float x : onde) if (Math.abs(x - v) < 60 && (perto < 0 || Math.abs(x - v) < Math.abs(perto - v))) perto = x;
            if (perto < 0) return 0;
            for (int i = 0; i < 39; i++) { p[i * 5] = 128 + (perto - v) * 256 / 300; p[i * 5 + 1] = 128 + (i == 34 ? -102.4f : i == 11 || i == 12 ? -60 : 0); p[i * 5 + 3] = p[i * 5 + 4] = 9; }
            return 0.99f;
        }
    }
    private static AchaCorpo.Imagem rampa() {
        AchaCorpo.Imagem im = new AchaCorpo.Imagem();
        im.largura = im.linhaY = im.linhaUV = 640; im.altura = 480; im.passoUV = 2;
        im.y = new byte[640 * 480]; im.u = new byte[640 * 240]; im.v = new byte[640 * 240];
        for (int y = 0; y < 480; y++) for (int x = 0; x < 640; x++) im.y[y * 640 + x] = (byte) (x * 255 / 640);
        Arrays.fill(im.u, (byte) 128); Arrays.fill(im.v, (byte) 128);
        return im;
    }

    @Test public void cadaPessoaFicaComOSeuNumero() {
        Gente g = new Gente();
        AchaCorpo a = new AchaCorpo(g, 2);
        AchaCorpo.Corpo[] c = {new AchaCorpo.Corpo(), new AchaCorpo.Corpo()};
        boolean[] v = new boolean[2];
        AchaCorpo.Imagem im = rampa();
        g.onde = new float[] {180, 460};
        assertEquals(2, a.acha(im, c, v, true));
        assertEquals("o 1 é o da esquerda no espelho", 460, c[0].x[0], 8); assertEquals(180, c[1].x[0], 8);
        assertEquals("uma procura achou os dois", 1, g.procuras);
        g.onde = new float[] {180}; a.acha(im, c, v, false);
        assertArrayEquals(new boolean[] {false, true}, v);
        for (int i = 0; i < 4; i++) a.acha(im, c, v, true);
        assertArrayEquals("o 2 não vira o 1 nem é achado de novo", new boolean[] {false, true}, v);
        g.onde = new float[] {200, 440}; a.acha(im, c, v, true); a.acha(im, c, v, true);
        assertArrayEquals(new boolean[] {true, true}, v);
        assertEquals(440, c[0].x[0], 8);
        g.onde = new float[] {}; a.acha(im, c, v, true);
        assertEquals(0, a.seguindo());
        g.onde = new float[] {200}; a.acha(im, c, v, true); a.acha(im, c, v, true);
        assertArrayEquals("quem volta sozinho volta para o número dele", new boolean[] {false, true}, v);
        a.troca(); a.acha(im, c, v, false);
        assertArrayEquals(new boolean[] {true, false}, v);
    }

    @Test public void umaPessoaSoNaoPegaASegunda() {
        Gente g = new Gente();
        AchaCorpo a = new AchaCorpo(g);
        g.onde = new float[] {180, 460};
        AchaCorpo.Corpo c = new AchaCorpo.Corpo();
        assertTrue(a.acha(rampa(), c)); assertEquals(1, a.seguindo());
    }

    @Test public void oBracoLivreApertaOsBotoesEAMaoAponta() {
        Jogadores j = new Jogadores(new boolean[] {true}, true);
        AchaCorpo.Corpo[] c = {pessoa(-0.3, -0.3, 0, 0, -1)};
        boolean[] v = {true};
        long[] t = {0};
        java.util.function.BiConsumer<Double, Double> livre = (x, y) -> {   // o pulso esquerdo, em metros, na imagem de pessoa()
            c[0].x[15] = (float) (320 + x * 300); c[0].y[15] = (float) (300 + y * 300); c[0].x[13] = (float) (320 + (0.18 + x) / 2 * 300); c[0].y[13] = (float) (300 + (-0.5 + y) / 2 * 300);
            c[0].y[0] = 300 - 0.7f * 300; c[0].x[0] = 320;
            for (int i = 0; i < 3; i++) j.leitura(c, v, t[0] += QUADRO);
        };
        livre.accept(0.2, 0.0); assertFalse(j.a(0) || j.b(0));
        livre.accept(0.2, -1.0); assertTrue("para cima, A", j.a(0)); assertFalse(j.b(0));
        livre.accept(0.7, -0.5); assertTrue("para o lado, B", j.b(0)); assertFalse(j.a(0));
        livre.accept(0.2, 0.0); assertFalse(j.a(0) || j.b(0));
        float[] p = new float[2];
        assertTrue(j.aponta(0, t[0], p)); float x = p[0], y = p[1];
        c[0] = pessoa(-0.5, -0.5, 0, 0, -1);
        for (int i = 0; i < 30; i++) j.leitura(c, v, t[0] += QUADRO);
        for (int i = 1; i <= 60; i++) j.aponta(0, t[0] + i * 8_000_000L, p);
        assertTrue(j.aponta(0, t[0] + 500_000_000L, p)); assertTrue("a mão que vai para a direita da pessoa leva a mira para a direita", p[0] > x + 0.3); assertTrue("e a que sobe, para cima", p[1] > y + 0.2);
        v[0] = false; j.leitura(c, v, t[0] += QUADRO);
        assertFalse(j.gente(0) || j.aponta(0, t[0], p));
        Jogadores danca = new Jogadores(new boolean[] {true}, false);
        c[0].y[15] = 0; c[0].y[13] = 10; v[0] = true;
        for (int i = 0; i < 5; i++) danca.leitura(c, v, i * (long) QUADRO);
        assertFalse("dançando, os braços não apertam nada", danca.a(0));
    }

    /** Os pontos tremem em toda imagem. Com a mão parada o jogo tem de receber só a gravidade, e com o braço subindo de uma vez, a posição nova logo */
    @Test public void aMaoParadaNaoTremeEOBracoSobeDeUmaVez() {
        java.util.Random r = new java.util.Random(4);
        MaoEmControle m = new MaoEmControle(true);
        float[] s = new float[6];
        double forca = 0, treme = 0, chegou = -1;
        int k = 0, q = 0;
        for (int i = 0; i < 2000; i++) {
            double t = i * 0.004;
            for (; q * (QUADRO / 1e9) + 0.075 <= t; q++) {   // apontado para baixo até os 6 s, e meio segundo depois para cima
                double u = Math.max(0, Math.min(1, (q * (QUADRO / 1e9) - 6) / 0.5)), a = Math.toRadians(-60 + 120 * u * u * (3 - 2 * u));
                AchaCorpo.Corpo c = pessoa(-0.3, -0.3 - 0.25 * Math.sin(a), 0, -Math.sin(a), -Math.cos(a));
                for (int p = 13; p <= 20; p++) { c.x[p] += r.nextGaussian() * 1.2; c.y[p] += r.nextGaussian() * 1.2; c.mx[p] += r.nextGaussian() * 0.005; c.my[p] += r.nextGaussian() * 0.005; c.mz[p] += r.nextGaussian() * 0.014; }
                m.ponto(c, (long) q * QUADRO);
            }
            m.sensores(i * 4_000_000L, s);
            double g = Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]) / 9.80665, sobe = Math.toDegrees(Math.asin(s[1] / 9.80665 / g));
            if (t > 3 && t < 6) { forca += (g - 1) * (g - 1); treme += Math.pow(sobe + 60, 2); k++; }
            if (chegou < 0 && sobe > 45) chegou = t - 6;
        }
        assertTrue("força parada " + Math.sqrt(forca / k), Math.sqrt(forca / k) < 0.04);
        assertTrue("inclinação parada " + Math.sqrt(treme / k), Math.sqrt(treme / k) < 6);
        assertTrue("o braço chegou em " + chegou, chegou > 0 && chegou < 0.6);
    }

    /** A mão vai e volta, e cada imagem chega 75 ms depois de feita: a mira anda também entre uma imagem e outra, quase sem atraso além do da câmera, e não treme com a mão parada */
    @Test public void aMiraAndaEntreAsImagensEAcompanhaAMao() {
        double w = 2 * Math.PI * 0.8, amp = 0.2;
        java.util.Random r = new java.util.Random(2);
        Jogadores j = new Jogadores(new boolean[] {true}, false);
        boolean[] v = {true};
        float[] p = new float[2];
        int passo = 4, n = 1500, q = 0;
        double[] sai = new double[n], real = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i * passo / 1e3;
            while (q * (QUADRO / 1e9) + 0.075 <= t) { double s = q * (QUADRO / 1e9); j.leitura(new AchaCorpo.Corpo[] {pessoa(-0.25 + amp * Math.sin(w * s) + r.nextGaussian() * 0.004, -0.35, 0, 0, -1)}, v, (long) q * QUADRO); q++; }
            j.aponta(0, i * passo * 1_000_000L, p); sai[i] = p[0];
            real[i] = -(amp * Math.sin(w * t) + 0.005) / 0.3;   // o meio da tela fica 0,15 de tronco para fora do ombro, e 0,6 de tronco vai do meio à borda
        }
        double melhor = 9; int atraso = -1, parados = 0;
        for (int d = 0; d < 60; d++) { double e = 0; for (int i = 500; i < n; i++) e += Math.pow(sai[i] - real[i - d], 2); if (e / n < melhor) { melhor = e / n; atraso = d * passo; } }
        for (int i = 501; i < n; i++) if (sai[i] == sai[i - 1]) parados++;
        assertTrue("atraso " + atraso + " ms", atraso <= 110);
        assertTrue("erro " + Math.sqrt(melhor), Math.sqrt(melhor) < 0.1);
        assertTrue("instantes sem andar " + parados, parados < 10);

        j = new Jogadores(new boolean[] {true}, false);
        double menor = 9, maior = -9;
        for (int i = 0; i < 180; i++) {
            j.leitura(new AchaCorpo.Corpo[] {pessoa(-0.25 + r.nextGaussian() * 0.004, -0.35, 0, 0, -1)}, v, (long) i * QUADRO);
            for (int k = 0; k < 4; k++) { j.aponta(0, i * (long) QUADRO + 75_000_000L + k * 8_000_000L, p); if (i > 60) { menor = Math.min(menor, p[0]); maior = Math.max(maior, p[0]); } }
        }
        assertTrue("parada, a mira passeia " + (maior - menor), maior - menor < 0.06);
    }

    @Test public void soOsJogosDaLista() {
        for (String s : new String[] {"Just Dance 2015", "JUST DANCE® 2014", "Just Dance:\nDisney Party 2", "Just Dance Kids 2014", "JUSTDANCE Wii U"}) { assertNotNull(s, JogosDeMovimento.wiiu(s)); assertFalse(JogosDeMovimento.wiiu(s).gestos); }
        assertTrue(JogosDeMovimento.wiiu("Wii Party U").gestos);
        for (String s : new String[] {"Mario Kart 8", "Dance Central", "Just Drive", "", null}) assertNull(String.valueOf(s), JogosDeMovimento.wiiu(s));
        assertTrue(JogosDeMovimento.wii("RSPE01", "Wii Sports").gestos);
        assertTrue(JogosDeMovimento.wii("RDXP18", null).gestos);
        assertTrue(JogosDeMovimento.wii("SOUP01", "The Legend of Zelda: Skyward Sword").nunchuk);
        assertFalse(JogosDeMovimento.wii("SJDE41", "Just Dance 3").gestos);
        for (String[] s : new String[][] {{"RZTE01", null}, {"RZTP01", "Wii Sports Resort"}, {null, "Prova Wii Sports Resort"}, {"SUPE01", null}, {"SC8E01", "x"}, {"SJDE41", "Just Dance 3"}}) assertTrue(s[0] + s[1], JogosDeMovimento.semNunchuk(s[0], s[1]));
        for (String[] s : new String[][] {{"RSPE01", "Wii Sports"}, {"SOUP01", "The Legend of Zelda: Skyward Sword"}, {"RMGE01", "Super Mario Galaxy"}, {null, null}, {"", ""}}) assertFalse(s[0] + s[1], JogosDeMovimento.semNunchuk(s[0], s[1]));
        for (String[] s : new String[][] {{"RMCP01", "Mario Kart Wii"}, {"RSBE01", "Super Smash Bros. Brawl"}, {"SMNE01", "New Super Mario Bros. Wii"}, {null, null}, {"", ""}}) assertNull(String.valueOf(s[1]), JogosDeMovimento.wii(s[0], s[1]));
        assertNotNull(JogosDeMovimento.daSwitch("0100965017338000", null)); assertNotNull(JogosDeMovimento.daSwitch("0000000000000000", "Nintendo Switch Sports"));
        assertNull(JogosDeMovimento.daSwitch("0100C49025D3E000", "EA SPORTS FC 27")); assertNull(JogosDeMovimento.daSwitch("010000000000F000", "Super Mario Bros. Wonder"));
    }
}
