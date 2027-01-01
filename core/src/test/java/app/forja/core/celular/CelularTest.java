// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class CelularTest {
    private static final long MS = 1_000_000;
    private static final float G = 9.80665f;

    /** O tablet de mentira: guarda as chaves e lembra o que foi perguntado */
    private static final class Casa implements Celulares.Dono {
        final Map<String, byte[]> chaves = new HashMap<>(); final List<String> perguntas = new ArrayList<>(); String quem; int mudancas;
        @Override public byte[] chave(String q) { return chaves.get(q); }
        @Override public void guarda(String q, String n, byte[] c) { chaves.put(q, c); }
        @Override public void pergunta(String q, String n, String c) { quem = q; perguntas.add(n + " " + c); }
        @Override public void mudou() { mudancas++; }
    }
    private static Controle novo(int k, String nome) { return new Controle(new byte[] {1, 2, 3, 4, 5, 6, 7, (byte) k}, nome); }
    private static void entrega(Celulares c, Controle x, byte[] p, String de, long t) { byte[] r = c.chegou(p, p.length, de, t); if (r != null) x.chegou(r, r.length, "tablet", t); }
    private static Controle.Achado acha(Celulares c) { byte[] p = Controle.procura(), r = c.chegou(p, p.length, "a", 0); return Controle.achado(r, r.length, "tablet"); }

    @Test public void soEntraQuemAPessoaAceita() {
        Casa casa = new Casa();
        Celulares c = new Celulares(1, "Tab S9", "Wii Sports", Recado.WII, casa);
        Controle x = novo(1, "S26 FE");
        Controle.Achado a = acha(c);
        assertEquals("Tab S9", a.aparelho); assertEquals("Wii Sports", a.jogo);
        x.pede(a, null);
        entrega(c, x, x.pedido(), "a", 0); entrega(c, x, x.pedido(), "a", 500 * MS);
        assertEquals("uma pergunta só, com o mesmo número nas duas telas", Arrays.asList("S26 FE " + x.codigo()), casa.perguntas);
        assertEquals(Controle.Estado.PEDINDO, x.estado()); assertFalse(c.ligado(0)); assertNull(x.mexe(1, 0, 0));
        c.responde(casa.quem, true);
        entrega(c, x, x.pedido(), "a", 1000 * MS);
        assertEquals(Controle.Estado.LIGADO, x.estado()); assertEquals(1, x.jogador()); assertTrue(c.ligado(0)); assertArrayEquals(casa.chaves.get(casa.quem), x.chaveNova());
        entrega(c, x, x.mexe(Recado.A | Recado.B, 0.5f, -1), "a", 1010 * MS);
        assertEquals(Recado.A | Recado.B, c.botoes(0)); assertEquals(0.5, c.x(0), 0.01); assertEquals(-1, c.y(0), 0.01);

        // o segundo celular não cabe, e um pacote mexido ou de outro endereço não aperta nada
        Controle y = novo(2, "Outro"); y.pede(a, null); entrega(c, y, y.pedido(), "b", 1020 * MS);
        assertEquals(Controle.Estado.CHEIO, y.estado());
        byte[] p = x.mexe(Recado.CASA, 0, 0); c.chegou(p, p.length, "b", 1030 * MS); assertEquals(Recado.A | Recado.B, c.botoes(0));
        p[10] ^= 1; c.chegou(p, p.length, "a", 1030 * MS); assertEquals(Recado.A | Recado.B, c.botoes(0));

        // outro jogo, com a chave guardada: entra sem perguntar; com uma chave errada, pergunta
        Celulares d = new Celulares(1, "Tab S9", "Just Dance", Recado.WII, casa);
        x.pede(acha(d), x.chaveNova()); entrega(d, x, x.pedido(), "c", 0);
        assertEquals(Controle.Estado.LIGADO, x.estado()); assertEquals(1, casa.perguntas.size()); assertNull(x.chaveNova());
        Celulares e = new Celulares(1, "Tab S9", "Just Dance", Recado.WII, casa);
        x.pede(acha(e), new byte[16]); entrega(e, x, x.pedido(), "c", 0);
        assertEquals(Controle.Estado.PEDINDO, x.estado()); assertEquals(2, casa.perguntas.size());
        e.responde(casa.quem, false); entrega(e, x, x.pedido(), "c", 500 * MS);
        assertEquals(Controle.Estado.RECUSADO, x.estado());
    }

    @Test public void oDeitadoTemDoisDirecionaisESemMovimento() {
        Casa casa = new Casa();
        Celulares c = new Celulares(1, "Tab", "Jogo", Recado.PS2, casa);
        Controle x = novo(1, "um"); Controle.Achado a = acha(c);
        assertTrue("a lista já sabe que não há posição a registrar", a.deitado);
        x.pede(a, null); entrega(c, x, x.pedido(), "a", 0); c.responde(casa.quem, true); entrega(c, x, x.pedido(), "a", MS);
        for (int i = 0; i < 10; i++) x.mede(i * 5 * MS, new float[] {0, 9.8f, 0}, new float[] {1, 2, 3});
        byte[] p = x.mexe(Recado.A | Recado.CLIQUE2 | Recado.ZR, 0.5f, -0.25f, -1, 0.75f);
        assertTrue("sem medidas, o pacote é pequeno: " + p.length, p.length < 50);
        entrega(c, x, p, "a", 2 * MS);
        assertEquals(Recado.A | Recado.CLIQUE2 | Recado.ZR, c.botoes(0));
        assertEquals(0.5, c.x(0), 0.01); assertEquals(-0.25, c.y(0), 0.01); assertEquals(-1, c.x2(0), 0.01); assertEquals(0.75, c.y2(0), 0.01);
        // o jogo passou a ser um de movimento: as medidas voltam, e o segundo direcional some
        List<byte[]> l = new ArrayList<>();
        c.desenho(Recado.SWITCH); c.cuida(3 * MS, (q, r) -> l.add(r)); x.chegou(l.get(0), l.get(0).length, "tablet", 3 * MS);
        assertEquals(Recado.SWITCH, x.desenho());
        entrega(c, x, x.mexe(0, 0, 0, 1, 1), "a", 4 * MS); assertEquals(0, c.x2(0), 0); assertEquals(0, c.y2(0), 0);
        assertFalse(acha(c).deitado);
    }

    @Test public void quemSomeSoltaOsBotoesEVoltaSozinho() {
        Casa casa = new Casa();
        Celulares c = new Celulares(2, "Tab", "Jogo", Recado.WII_NUNCHUK, casa);
        Controle x = novo(1, "um"), y = novo(2, "dois");
        for (Controle k : new Controle[] {x, y}) { String de = k == x ? "a" : "b"; k.pede(acha(c), null); entrega(c, k, k.pedido(), de, 0); c.responde(casa.quem, true); entrega(c, k, k.pedido(), de, MS); }
        assertEquals(1, x.jogador()); assertEquals(2, y.jogador()); assertEquals(Recado.WII_NUNCHUK, y.desenho());
        entrega(c, x, x.mexe(Recado.B, 0, 0), "a", 10 * MS);
        List<byte[]> l = new ArrayList<>();
        c.cuida(500 * MS, (q, p) -> { if (q.equals("a")) l.add(p); });
        assertEquals(0, c.botoes(0)); assertTrue(c.ligado(0)); assertEquals(1, l.size());
        c.desenho(Recado.WII); c.cuida(600 * MS, (q, p) -> { if (q.equals("a")) l.add(p); });
        assertTrue("o Nunchuk saiu", x.chegou(l.get(1), l.get(1).length, "tablet", 600 * MS)); assertEquals(Recado.WII, x.desenho());
        for (long t = 1000; t < 4000; t += 500) { entrega(c, y, y.mexe(0, 0, 0), "b", t * MS); c.cuida(t * MS, (q, p) -> { }); }
        assertFalse(c.ligado(0)); assertTrue(c.ligado(1));
        assertTrue(x.perdido(4000 * MS)); entrega(c, x, x.pedido(), "a", 4000 * MS);
        assertEquals("volta para o lugar dele, sem perguntar", 1, x.jogador()); assertEquals(Controle.Estado.LIGADO, x.estado()); assertEquals(2, casa.perguntas.size());
        l.clear(); c.tchau((q, p) -> { if (q.equals("a")) l.add(p); }); x.chegou(l.get(0), l.get(0).length, "tablet", 4100 * MS);
        assertEquals(Controle.Estado.ACABOU, x.estado());
    }

    @Test public void lixoNaoDerruba() {
        Celulares c = new Celulares(1, "Tab", "Jogo", 0, new Casa());
        Random r = new Random(1);
        for (int i = 0; i < 20000; i++) {
            byte[] p = new byte[r.nextInt(80)]; r.nextBytes(p);
            if (p.length > 5 && i % 2 == 0) { p[0] = 'F'; p[1] = 'J'; p[2] = 'C'; p[3] = Recado.VERSAO; p[4] = (byte) (r.nextInt(11)); }
            c.chegou(p, p.length, "x", i); Controle.achado(p, p.length, "x");
        }
        assertFalse(c.ligado(0));
    }

    /** Uma raquetada de verdade: a rede entrega cada pacote com 2 a 30 ms de atraso e perde um em dez, e o jogo tem de receber a mesma força e o mesmo giro, pouco depois */
    @Test public void aRaquetadaChegaInteiraPeloWiFi() {
        Casa casa = new Casa();
        Celulares c = new Celulares(1, "Tab", "Jogo", 0, casa);
        Controle x = novo(1, "um"); x.pede(acha(c), null); entrega(c, x, x.pedido(), "a", 0); c.responde(casa.quem, true); entrega(c, x, x.pedido(), "a", 1);
        Random r = new Random(3);
        long outroRelogio = 987_654_321_000L;
        List<Object[]> voando = new ArrayList<>();
        float[] m = new float[6];
        double giro = 0, pico = 0, melhor = 9; int atraso = -1, passo = 2;
        double[] sai = new double[1500];
        for (int i = 0; i < 1500; i++) {   // de 2 em 2 ms, 3 s
            long t = i * passo * MS;
            if (i * passo % 5 < 2) {
                double[] v = golpe(t / 1e9);
                x.mede(t + outroRelogio, new float[] {(float) v[0], 0, G}, new float[] {0, 0, (float) v[1]});
                byte[] p = x.mexe(0, 0, 0);
                if (r.nextInt(10) > 0) voando.add(new Object[] {t + (r.nextInt(20) == 0 ? 30 : 2 + r.nextInt(6)) * MS, p});
            }
            for (int k = 0; k < voando.size(); k++) if ((long) voando.get(k)[0] <= t) { byte[] p = (byte[]) voando.remove(k--)[1]; c.chegou(p, p.length, "a", t); }
            if (i % 4 == 0) { c.sensores(0, t, m); giro += m[5] * 0.008; pico = Math.max(pico, m[0]); }
            sai[i] = m[0];
        }
        for (int d = 0; d < 60; d++) { double e = 0; for (int i = 100; i < 1500; i++) e += Math.pow(sai[i] - golpe((i - d) * passo / 1e3)[0], 2); e = Math.sqrt(e / 1400); if (e < melhor) { melhor = e; atraso = d * passo; } }
        double real = 0; for (int i = 0; i < 3000; i++) real += golpe(i / 1e3)[1] / 1e3;
        assertTrue("atraso " + atraso, atraso <= 50);
        assertTrue("erro " + melhor, melhor < 2);
        assertEquals("o giro somado", real, giro, 0.12);
        assertTrue("pico " + pico, pico > 36);
    }
    private static double[] golpe(double t) { double u = t % 1; return u < 0.3 || u > 0.6 ? new double[] {0, 0} : new double[] {40 * Math.sin((u - 0.3) / 0.3 * Math.PI), 9 * Math.sin((u - 0.3) / 0.3 * Math.PI)}; }

    private static void vira(NaMao n, long[] t, double[] w, double segundos) {
        // o que os sensores marcam girando a w rad/s, com a gravidade acompanhando
        for (int i = 0; i < segundos * 200; i++) {
            double r = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]), c = Math.cos(r * 0.005), s = -Math.sin(r * 0.005);
            if (r > 0) { double[] e = {w[0] / r, w[1] / r, w[2] / r}; double d = (e[0] * alto[0] + e[1] * alto[1] + e[2] * alto[2]) * (1 - c); double[] x = {e[1] * alto[2] - e[2] * alto[1], e[2] * alto[0] - e[0] * alto[2], e[0] * alto[1] - e[1] * alto[0]}; for (int k = 0; k < 3; k++) alto[k] = alto[k] * c + x[k] * s + e[k] * d; }
            t[0] += 5 * MS;
            n.chega(new long[] {t[0]}, new float[][] {{(float) alto[0] * G, (float) alto[1] * G, (float) alto[2] * G, (float) w[0], (float) w[1], (float) w[2]}}, 1, t[0]);
            if (i % 2 == 0) n.barra(t[0], new float[6]);
        }
    }
    private static double[] alto;

    @Test public void aMiraSegueOTopoDoCelular() {
        alto = new double[] {0, 0, 1};
        NaMao n = new NaMao(); long[] t = {0}; float[] p = new float[6];
        vira(n, t, new double[] {0, 0, 0}, 0.5); n.barra(t[0], p);
        assertEquals("no meio", 0.5, (p[0] + p[3]) / 2, 0.01); assertEquals(0.133, p[3] - p[0], 0.01); assertEquals(0.41, p[1], 0.01); assertEquals(p[1], p[4], 0.005);
        vira(n, t, new double[] {0, 0, -0.35}, 0.5); vira(n, t, new double[] {0, 0, 0}, 0.1); n.barra(t[0], p);   // 10 graus para a direita: a barra vai para a esquerda da vista
        assertEquals(0.5 - 1.33 * Math.tan(0.175), (p[0] + p[3]) / 2, 0.02);
        vira(n, t, new double[] {0, 0, 0.35}, 0.5); vira(n, t, new double[] {0.35, 0, 0}, 0.5); vira(n, t, new double[] {0, 0, 0}, 0.1); n.barra(t[0], p);   // para cima: a barra desce na vista
        assertEquals(0.41 - 1.773 * Math.tan(0.175), p[1], 0.025); assertEquals(0.5, (p[0] + p[3]) / 2, 0.02);
        vira(n, t, new double[] {-0.35, 0, 0}, 0.5); vira(n, t, new double[] {0, Math.PI, 0}, 0.5); vira(n, t, new double[] {0, 0, 0}, 0.2); n.barra(t[0], p);   // girado de lado, os pontos ficam um em cima do outro
        assertEquals(p[0], p[3], 0.02); assertTrue(Math.abs(p[4] - p[1]) > 0.14);
        vira(n, t, new double[] {0, -Math.PI, 0}, 0.5); vira(n, t, new double[] {0, 0, 1.5}, 1); n.barra(t[0], p);
        assertEquals("virado para longe, não há mira", 0, p[2], 0);
        n.centraliza(); n.barra(t[0], p); assertEquals(0.5, (p[0] + p[3]) / 2, 0.01);
        vira(n, t, new double[] {0, 0, 1.5}, 0.3); vira(n, t, new double[] {0, 0, 0}, 2.5); n.barra(t[0], p);
        assertTrue("parada fora da tela, o meio vai até ela", p[2] > 0 || p[5] > 0);
    }

    @Test public void semRedeOControleParaDeGirar() {
        alto = new double[] {0, 0, 1};
        NaMao n = new NaMao(); long[] t = {0}; float[] m = new float[6];
        vira(n, t, new double[] {0, 0, 3}, 0.3); n.sensores(t[0], m); assertEquals(3, m[5], 0.1);
        for (int i = 0; i < 60; i++) n.sensores(t[0] + i * 8 * MS, m);
        assertArrayEquals(new float[] {0, 0, G, 0, 0, 0}, m, 0.1f);
    }

    /** A mesma mão, com um Wii Remote e com um celular: o que o controle marcaria, nos eixos dele, e o mesmo visto do celular de lado (1, na mão direita; -1, na esquerda) */
    private static float[] controle(double t) {   // dança: o braço gira e acelera em todos os eixos
        double a = 1.1 * Math.sin(5 * t) + 0.6 * Math.sin(8.3 * t), b = 0.9 * Math.sin(6.1 * t + 1);
        return new float[] {(float) (G * Math.sin(b) + 9 * Math.sin(9 * t)), (float) (G * Math.cos(b) * Math.sin(a) + 11 * Math.cos(7 * t)), (float) (G * Math.cos(b) * Math.cos(a) + 8 * Math.sin(11 * t)), (float) (5 * Math.cos(5 * t)), (float) (4 * Math.sin(6 * t)), (float) (3 * Math.cos(4 * t))};
    }
    private static float[] noCelular(float[] w, int lado) { return new float[] {lado * w[2], w[1], -lado * w[0], lado * w[5], w[4], -lado * w[3]}; }
    private static float[] anda(Pegada p, double[] t, double segundos, java.util.function.DoubleFunction<float[]> f, float[] pontos) {
        float[] m = null;
        for (int i = 0; i < segundos * 250; i++) { m = f.apply(t[0]); if (pontos != null) Arrays.fill(pontos, 0.5f); p.arruma((long) ((t[0] += 0.004) * 1e9), m, pontos); }
        return m;
    }

    @Test public void naDancaOCelularDeLadoEUmWiiRemote() {
        float[] solto = {0, 0, G, 0, 0, 0};
        for (int lado : new int[] {1, -1}) {
            Pegada p = new Pegada(); double[] t = {0}; float[] pontos = new float[6];
            // o menu: apontando, tudo passa como é
            assertArrayEquals(solto, anda(p, t, 2, x -> solto.clone(), pontos), 0); assertEquals(0.5f, pontos[0], 0);
            // o braço solto, esperando a música
            assertArrayEquals(solto, anda(p, t, 2, x -> noCelular(solto, lado), pontos), 0.01f); assertEquals(lado, p.lado()); assertEquals("sem ponteiro", 0, pontos[2], 0);
            double pior = 0;
            for (int i = 0; i < 60 * 250; i++) {
                float[] w = controle(t[0]), m = noCelular(w, lado); p.arruma((long) ((t[0] += 0.004) * 1e9), m, pontos);
                for (int k = 0; k < 6; k++) pior = Math.max(pior, Math.abs(w[k] - m[k]));
            }
            assertTrue("um minuto de dança, longe " + pior, pior < 0.01);
            // uma pose de dois segundos com a palma para fora, e a dança continua igual
            anda(p, t, 2, x -> noCelular(new float[] {0, 0, -G, 0, 0, 0}, lado), pontos); assertEquals(lado, p.lado());
            // uma pose de três segundos com a tela para cima, como quem aponta, e a dança continua igual
            anda(p, t, 3, x -> solto.clone(), pontos); pior = 0;
            for (int i = 0; i < 1500; i++) { float[] w = controle(t[0]), m = noCelular(w, lado); p.arruma((long) ((t[0] += 0.004) * 1e9), m, pontos); if (i > 250) for (int k = 0; k < 6; k++) pior = Math.max(pior, Math.abs(w[k] - m[k])); }
            assertTrue("depois da pose, longe " + pior, pior < 0.01);
            // acabou a música: apontar traz o ponteiro de volta
            assertArrayEquals(solto, anda(p, t, 2.5, x -> solto.clone(), pontos), 0); assertEquals(0, p.lado()); assertEquals(0.5f, pontos[0], 0);
        }
        // quem dança segurando com a tela para cima, como um Wii Remote, já está certo
        Pegada p = new Pegada(); double[] t = {0}; anda(p, t, 2, x -> solto.clone(), null);
        for (int i = 0; i < 2500; i++) { float[] w = controle(t[0]), m = w.clone(); p.arruma((long) ((t[0] += 0.004) * 1e9), m, null); assertArrayEquals(w, m, 0.01f); }
    }

    /** O mesmo gesto por uma rede que para por até 70 ms: sem fila, o jogo recebe o giro inteiro e quase sem atraso */
    @Test public void semFilaOGiroChegaInteiroENaHora() {
        Random sorte = new Random(3); NaMao n = new NaMao();
        float[] m = new float[6]; double soma = 0, pior = 0; int i = 0; long antes = 0, presa = 0;
        double[] hora = new double[4000]; for (int k = 0; k < hora.length; k++) { double t = k * 5; if (t >= presa && sorte.nextInt(80) == 0) presa = (long) t + 20 + sorte.nextInt(50); hora[k] = Math.max(t < presa ? presa : t + 2, k == 0 ? 0 : hora[k - 1]); }
        for (long t = 0; t < 19_000; t += 4) {
            for (; i < hora.length && hora[i] <= t; i++) {
                int q = Math.min(6, i + 1); long[] h = new long[q]; float[][] v = new float[q][];
                for (int k = 0; k < q; k++) { int w = i - q + 1 + k; h[k] = w * 5 * MS; v[k] = new float[] {0, 0, G, 0, 0, (float) (2 * Math.cos(w * 0.005 * 4))}; }
                n.chega(h, v, q, (long) (hora[i] * MS));
            }
            n.direto(t * MS, m); soma += m[5] * (t - antes) / 1000.0; antes = t;
            if (t > 1000) pior = Math.max(pior, Math.abs(soma - 0.5 * Math.sin(t * 0.001 * 4)));
        }
        assertEquals(0, pior, 0.08);
        // a mão para, e a rede some: o controle fica parado, com o chão no lugar
        n.direto(antes * MS + 400 * MS, m); n.direto(antes * MS + 404 * MS, m);
        assertArrayEquals(new float[] {0, 0, G, 0, 0, 0}, m, 0.01f);
    }

    /** O caminho do Wii e do Wii U, com um navegador: 60 medidas por segundo e um Wi-Fi que para de vez em quando. O jogo não espera pelas paradas que já passaram */
    @Test public void oWiiNaoEsperaPelosTrancos() {
        Random sorte = new Random(7); NaMao n = new NaMao(); float[] m = new float[6], p = new float[6]; double soma = 0, erro = 0; int i = 0, vezes = 0; long antes = 0, presa = 0; double passo = 1000 / 60.0;
        double[] hora = new double[1800]; for (int k = 0; k < hora.length; k++) { double t = k * passo; if (t >= presa && sorte.nextInt(50) == 0) presa = (long) t + 15 + sorte.nextInt(35); hora[k] = Math.max(t < presa ? presa : t + 2, k == 0 ? 0 : hora[k - 1]); }
        for (long t = 0; t < 29_000; t += 4) {
            for (; i < hora.length && hora[i] <= t; i++) n.chega(new long[] {(long) (i * passo * MS)}, new float[][] {{0, 0, G, 0, 0, (float) (2 * Math.cos(i * passo * 0.004))}}, 1, (long) (hora[i] * MS));
            n.sensores(t * MS, m); n.barra(t * MS, p); soma += m[5] * (t - antes) / 1000.0; antes = t;
            if (t > 1000) { double e = soma - 0.5 * Math.sin(t * 0.004); erro += e * e; vezes++; }
        }
        // a 2 rad/s no meio do gesto, 25 ms de espera dariam 0,035 de erro médio
        erro = Math.sqrt(erro / vezes); assertTrue("erro " + erro, erro < 0.015);
    }

    /** Uma posição nova com o jogo sem ler: a medida de antes, mesmo mais forte, não entra na conta de depois */
    @Test public void aPosicaoNovaEsqueceAMedidaDeAntes() {
        NaMao n = new NaMao(); float[] m = new float[6];
        n.chega(new long[] {MS}, new float[][] {{8, 0, 5.75f, 0, 0, 0}}, 1, 2 * MS); n.registra(1);
        n.chega(new long[] {9 * MS}, new float[][] {{0, 8.493f, -4.903f, 0, 0, 0}}, 1, 10 * MS); n.sensores(11 * MS, m);
        assertArrayEquals(new float[] {0, 8.493f, -4.903f, 0, 0, 0}, m, 0.01f);
    }

    @Test public void oCelularMedeOAtraso() {
        Casa casa = new Casa(); Celulares c = new Celulares(1, "Tab", "Jogo", Recado.SWITCH, casa); Controle x = novo(1, "um");
        assertNull(x.eco(0)); x.pede(acha(c), null); entrega(c, x, x.pedido(), "a", 0); c.responde(casa.quem, true); entrega(c, x, x.pedido(), "a", MS);
        assertEquals(-1, x.atraso()); c.direto(0, 2 * MS, new float[6]);
        for (int k = 1; k <= 30; k++) { byte[] p = x.eco(k * 250 * MS), r = c.chegou(p, p.length, "a", k * 250 * MS + 5 * MS); x.chegou(r, r.length, "tablet", k * 250 * MS + (k % 10 == 0 ? 100 : 10) * MS); }
        assertEquals(5, x.atraso()); assertEquals(50, x.pior()); assertEquals(5, c.atraso(0));
        byte[] p = x.eco(0); assertNull("de outro endereço, nada", c.chegou(p, p.length, "b", 0));
    }

    // ---- A posição registrada ao entrar ----

    /** Um celular de mentira: a orientação dele no mundo (colunas: os eixos do celular vistos do mundo), e o que os sensores medem */
    private static final class Corpo {
        double[][] r = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        static double[][] vezes(double[][] a, double[][] b) { double[][] o = new double[3][3]; for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) o[i][j] += a[i][k] * b[k][j]; return o; }
        static double[][] em(int eixo, double graus) { double c = Math.cos(Math.toRadians(graus)), s = Math.sin(Math.toRadians(graus)); int a = (eixo + 1) % 3, b = (eixo + 2) % 3; double[][] o = new double[3][3]; o[eixo][eixo] = 1; o[a][a] = c; o[b][b] = c; o[a][b] = -s; o[b][a] = s; return o; }
        /** Gira em torno de um eixo do próprio celular */
        Corpo gira(int eixo, double graus) { r = vezes(r, em(eixo, graus)); return this; }
        /** E em torno do alto do mundo: a pessoa se vira */
        Corpo rumo(double graus) { r = vezes(em(2, graus), r); return this; }
        float[] forca() { return new float[] {(float) r[2][0] * G, (float) r[2][1] * G, (float) r[2][2] * G}; }
    }
    /** Um celular ligado por um caminho perfeito, com o jogo lendo a cada 5 ms */
    private static final class Mesa {
        final Casa casa = new Casa(); final Celulares c = new Celulares(1, "Tab", "Golfe", Recado.WII, casa); final Controle x = novo(1, "um"); final Corpo q = new Corpo();
        final float[] m = new float[6], p = new float[6]; long t = 1_000_000_000L;
        void passa(int ms, int eixo, double graus, boolean mundo) {
            int n = ms / 5; float w = (float) Math.toRadians(graus / (ms / 1000.0));
            for (int i = 0; i < n; i++) {
                float[] g = {0, 0, 0};
                if (mundo) { for (int e = 0; e < 3; e++) g[e] = (float) q.r[2][e] * w; q.rumo(graus / n); } else { g[eixo] = w; q.gira(eixo, graus / n); }
                for (int e = 0; e < 3; e++) g[e] += (i % 2 == 0 ? 0.05f : -0.05f);   // a mão treme
                t += 5 * MS; x.mede(t, q.forca(), g); byte[] b = x.mexe(0, 0, 0);
                if (b != null) { c.chegou(b, b.length, "a", t + MS); c.sensores(0, t + MS, m); c.barra(0, t + MS, p); }
            }
        }
        void para(int ms) { passa(ms, 0, 0, false); }
        void entra() {
            para(600); x.tocou(); x.registra(); x.pede(acha(c), casa.quem == null ? null : casa.chaves.get(casa.quem));
            entrega(c, x, x.pedido(), "a", t); if (!c.ligado(0)) { c.responde(casa.quem, true); entrega(c, x, x.pedido(), "a", t); }
            para(600);
        }
        /** O meio dos dois pontos: 0,5 e perto de 0,41 é o meio da tela, com a barra embaixo dela */
        void noMeio(String s) { assertTrue(s + ": sem ponteiro", p[2] > 0 && p[5] > 0); assertEquals(s, 0.5, (p[0] + p[3]) / 2, 0.03); assertEquals(s, 0.41, (p[1] + p[4]) / 2, 0.03); }
        void forca(String s, double a, double b, double d) { assertEquals(s, a, m[0] / G, 0.03); assertEquals(s, b, m[1] / G, 0.03); assertEquals(s, d, m[2] / G, 0.03); }
    }

    @Test public void aPosicaoRegistradaEAQueOJogoEspera() {
        // ping-pong: o celular um pouco inclinado e de lado na mão chega como um Wii Remote reto, com os botões para cima
        Mesa a = new Mesa(); a.q.rumo(40).gira(0, 18).gira(1, 80); a.entra();
        assertEquals(Posicao.FRENTE, a.x.posicao()); a.forca("ping-pong", 0, 0, 1); a.noMeio("ping-pong");
        // golfe: para baixo, a uns 25 graus do prumo, chega a prumo; e o ponteiro está no meio assim mesmo
        Mesa b = new Mesa(); b.q.gira(0, -65); b.entra();
        assertEquals(Posicao.BAIXO, b.x.posicao()); b.forca("golfe", 0, -1, 0); b.noMeio("golfe");
        // boliche: para cima
        Mesa d = new Mesa(); d.q.gira(0, 75).gira(1, 10); d.entra();
        assertEquals(Posicao.CIMA, d.x.posicao()); d.forca("boliche", 0, 1, 0); d.noMeio("boliche");
    }

    @Test public void oMovimentoSaiDaPosicaoRegistrada() {
        for (int caso = 0; caso < 2; caso++) {
            Mesa a = new Mesa(); if (caso == 0) a.q.gira(0, 15); else a.q.gira(0, -70); a.entra();
            // noventa graus para cima em torno do lado do celular: o controle sobe o mesmo tanto, e a força e o giro contam a mesma história
            a.passa(450, 0, 90, false); double w = a.m[3]; a.para(20);
            assertEquals("o giro", Math.toRadians(200), w, 0.15);
            if (caso == 0) a.forca("da frente para cima", 0, 1, 0); else a.forca("de baixo para a frente", 0, 0, 1);
            assertEquals("longe da posição, sem ponteiro", 0, a.p[2], 0);
            a.passa(450, 0, -90, false); a.para(700); a.noMeio("de volta");
        }
    }

    @Test public void oPonteiroSegueAPartirDaPosicao() {
        for (int caso = 0; caso < 2; caso++) {
            Mesa a = new Mesa(); if (caso == 1) a.q.gira(0, -90); a.entra();
            float x = a.p[0], y = a.p[1];
            a.passa(300, 2, -6, false); a.para(300); assertTrue("para a direita, a barra vai para o outro lado", Math.abs(a.p[0] - x) > 0.08 && Math.abs(a.p[1] - y) < 0.04);
            a.passa(300, 2, 6, false); a.para(200); a.passa(300, 0, 6, false); a.para(300); assertTrue("para cima", Math.abs(a.p[1] - y) > 0.1 && Math.abs(a.p[0] - x) < 0.04);
        }
    }

    @Test public void aPosicaoFicaAteSair() {
        Mesa a = new Mesa(); a.q.gira(0, -75); a.entra();
        // dois minutos de tacadas, com a pessoa se virando: nada muda sozinho
        Random s = new Random(4);
        for (int i = 0; i < 40; i++) { double g = 60 + s.nextInt(80); a.passa(300, 0, g, false); a.para(200); a.passa(200, 0, -g, false); a.passa(300, 0, s.nextInt(20) - 10, true); a.para(500); a.forca("tacada " + i, 0, -1, 0); }
        a.para(3000); a.noMeio("de volta à posição, o ponteiro também voltou");
        // a rede caiu e voltou: a mesma posição, mesmo que o celular esteja noutro lugar
        a.passa(300, 0, 75, false); a.x.pede(acha(a.c), a.casa.chaves.get(a.casa.quem)); entrega(a.c, a.x, a.x.pedido(), "a", a.t); a.para(300);
        assertEquals(Posicao.BAIXO, a.x.posicao()); assertEquals("quinze graus do prumo, mais setenta e cinco", 0.966, a.m[2] / G * 1.0 / 1.0, 0.1);
        // saiu e entrou noutra posição
        a.x.esquecePosicao(); a.x.larga(); a.entra(); assertEquals(Posicao.FRENTE, a.x.posicao()); a.forca("ping-pong agora", 0, 0, 1); a.noMeio("posição nova");
    }

    /** Dois na mesma partida, um no golfe do jeito dele e outro no ping-pong, cada um com o seu registro */
    @Test public void cadaCelularTemASuaPosicao() {
        Casa casa = new Casa(); Celulares c = new Celulares(2, "Tab", "Jogo", Recado.WII, casa); Controle[] x = {novo(1, "um"), novo(2, "dois")}; Corpo[] q = {new Corpo().gira(0, -70), new Corpo().gira(1, -85)}; float[] m = new float[6];
        for (int k = 0; k < 2; k++) {
            long t = 0; for (int i = 0; i < 100; i++) x[k].mede(t += 5 * MS, q[k].forca(), new float[] {0.05f, 0, 0});
            x[k].tocou(); x[k].registra(); x[k].pede(acha(c), null); String de = "ab".substring(k, k + 1); entrega(c, x[k], x[k].pedido(), de, t); c.responde(casa.quem, true); entrega(c, x[k], x[k].pedido(), de, t);
            for (int i = 0; i < 100; i++) { x[k].mede(t += 5 * MS, q[k].forca(), new float[] {0.05f, 0, 0}); byte[] b = x[k].mexe(Recado.A, 0, 0); c.chegou(b, b.length, de, t); }
            c.sensores(k, t, m); assertArrayEquals(k == 0 ? new float[] {0, -G, 0} : new float[] {0, 0, G}, new float[] {m[0], m[1], m[2]}, 0.2f); assertEquals(Recado.A, c.botoes(k));
            c.direto(k, t, m); assertArrayEquals("no Switch", k == 0 ? new float[] {0, -G, 0} : new float[] {0, 0, G}, new float[] {m[0], m[1], m[2]}, 0.2f);
        }
    }

    /** O Wii Sports Resort pede o controle na mesa, com os botões para baixo: ali ele chega como está */
    @Test public void naMesaOJogoVeOCelularComoEleEsta() {
        Controle x = novo(1, "um"); long t = 0; float[] g = {0.05f, 0, 0}, calmo = {0.004f, 0, 0};
        Corpo mao = new Corpo().gira(0, -65), mesa = new Corpo().gira(1, 180);
        for (int i = 0; i < 100; i++) x.mede(t += 5 * MS, mao.forca(), g);
        x.tocou(); x.registra();
        for (int i = 0; i < 400; i++) x.mede(t += 5 * MS, mesa.forca(), calmo);
        assertEquals(Posicao.BAIXO, x.posicao());
        float[] f = x.ultima(); assertEquals("botões para baixo", -G, f[2], 0.05f);
        for (int i = 0; i < 5; i++) x.mede(t += 5 * MS, mao.forca(), g);
        f = x.ultima(); assertEquals("de volta à mão", -G, f[1], 0.05f);
    }
}
