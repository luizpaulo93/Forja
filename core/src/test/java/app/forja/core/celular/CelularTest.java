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

    /** O lado para onde a barra pende na vista, e o que a gravidade pede: o jogo só aceita a mira quando os dois batem */
    private static double diferenca(float[] m, float[] p) {
        double barra = Math.atan2((p[1] - p[4]) / NaMao.ALTO, (p[3] - p[0]) / NaMao.LARGO), d = barra - Math.atan2(m[0], m[2]);
        return Math.abs(Math.atan2(Math.sin(d), Math.cos(d)));
    }

    @Test public void aBarraGiradaFicaComoADeUmControleReto() {
        float[] torto = new float[6], reto = new float[6];
        for (double r : new double[] {-0.6, 0.3, 1.2}) {
            NaMao a = new NaMao(), b = new NaMao();
            long[] t = {0}, u = {0};
            alto = new double[] {Math.sin(r), 0, Math.cos(r)}; vira(a, t, new double[3], 0.5);
            alto = new double[] {0, 0, 1}; vira(b, u, new double[3], 0.5);
            a.barra(t[0], torto); b.barra(u[0], reto);
            Juntos.gira(torto, 0);
            assertArrayEquals("rolado " + r, reto, torto, 0.01f);
        }
    }

    /** O corpo na câmera e o celular no mesmo controle, 6 segundos de cada situação */
    @Test public void oCorpoDancaEOCelularAponta() {
        Casa casa = new Casa();
        Celulares c = new Celulares(1, "Tab S9", "Just Dance", Recado.WII, casa);
        app.forja.core.movimento.Jogadores corpo = new app.forja.core.movimento.Jogadores(new boolean[] {true}, false);
        Juntos j = new Juntos(corpo, c);
        Controle x = novo(1, "S26 FE"); x.pede(acha(c), null);
        entrega(c, x, x.pedido(), "a", 0); c.responde(casa.quem, true); entrega(c, x, x.pedido(), "a", MS);
        float[] m = new float[6], p = new float[6], so = new float[6], cel = new float[6], barra = new float[6];
        boolean[] v = {true};
        // 0: dançando, com o celular parado na mesa; 1: dançando, com ele mexendo devagar na outra mão; 2: o braço caído e parado, apontando com o celular; 3: fora da câmera
        for (int fase = 0; fase < 4; fase++) {
            double longe = 0, torto = 0, doCelular = 0; int k = 0, comMira = 0;
            for (int i = 0; i < 1500; i++) {
                double s = fase * 6 + i * 0.004; long t = (long) (s * 1e9) + 2 * MS;
                // de 30 graus torto na mão; na mesa, reto
                double giro = fase == 0 ? 0 : 0.35 * Math.sin(5 * s), r = fase == 0 ? 0 : 0.5;
                x.mede(t, new float[] {(float) (G * Math.sin(r)), 0, (float) (G * Math.cos(r))}, new float[] {(float) (giro * Math.sin(r)), 0, (float) (giro * Math.cos(r))});   // de um lado para o outro
                if (i % 2 == 0) entrega(c, x, x.mexe(0, 0, 0), "a", t);
                if (i % 8 == 0) {
                    double w = 2 * Math.PI * 1.2 * s; v[0] = fase != 3;
                    corpo.leitura(new app.forja.core.movimento.AchaCorpo.Corpo[] {fase < 2 ? app.forja.core.movimento.MovimentoTest.pessoa(-0.4 + 0.3 * Math.sin(w), -0.5 + 0.3 * Math.cos(w), -0.6 * Math.sin(w), -0.6, -0.5) : app.forja.core.movimento.MovimentoTest.pessoa(-0.3, 0.1, 0, 1, 0)}, v, t);
                }
                j.mede(0, t, m, p); corpo.sensores(0, t, so); c.sensores(0, t, cel); c.barra(0, t, barra);
                if (i < 750) continue;
                k++;
                double a = 0, b = 0; for (int q = 0; q < 6; q++) { a = Math.max(a, Math.abs(m[q] - so[q])); b = Math.max(b, Math.abs(m[q] - cel[q])); }
                longe = Math.max(longe, a); doCelular = Math.max(doCelular, b);
                if (p[2] > 0 && p[5] > 0) { comMira++; if (fase != 1) torto = Math.max(torto, diferenca(m, p)); }
            }
            if (fase < 2) assertTrue(fase + ": o movimento é todo do corpo, " + longe, longe < 0.01); else assertTrue(fase + ": o controle é o celular, " + doCelular, doCelular < 0.01);
            if (fase >= 2) { assertTrue(fase + ": a mira aparece, " + comMira + " de " + k, comMira > k * 0.95); assertTrue(fase + ": torto " + torto, torto < 0.15); }
        }
    }
}
