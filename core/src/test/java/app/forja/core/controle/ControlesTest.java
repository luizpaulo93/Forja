// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.controle;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

public class ControlesTest {
    private static Vagas.Pad p(int id, String k) { return new Vagas.Pad(id, k, "Controle " + k, 0x045E, 0x02FD); }
    private static String nomes(List<Vagas.Pad> l) { return l.stream().map(x -> x.chave).collect(Collectors.joining()); }

    @Test public void quatroIguaisSaoQuatroJogadores() {
        Vagas v = new Vagas(4);
        for (int i = 0; i < 4; i++) assertEquals(i, v.entra(p(10 + i, "abcd".substring(i, i + 1))));
        assertEquals(-1, v.entra(p(20, "e")));
        assertEquals(2, v.entra(p(12, "c")));
        assertEquals(4, v.ligados());
    }
    @Test public void quemCaiVoltaParaOMesmoJogador() {
        Vagas v = new Vagas(4);
        v.entra(p(1, "a")); v.entra(p(2, "b")); v.entra(p(3, "c"));
        v.sai(1); v.sai(2);
        assertNull(v.em(0));
        assertEquals(1, v.entra(p(7, "b")));   // o segundo volta antes do primeiro, com outro número
        assertEquals(0, v.entra(p(8, "a")));
        assertEquals(Arrays.asList("a", "b", "c"), v.chaves());
    }
    @Test public void umControleNovoFicaComAVagaDeQuemCaiu() {
        Vagas v = new Vagas(4);
        v.entra(p(1, "a")); v.entra(p(2, "b"));
        v.sai(1);
        assertEquals(0, v.entra(p(5, "z")));   // acabou a bateria do primeiro, e a pessoa pegou outro
        assertEquals(2, v.entra(p(6, "a")));
        v.soEstes(new int[] {5, 6});
        assertEquals(-1, v.de(2));
    }
    @Test public void oParDeJoyConEUmJogadorEDoisProSaoDois() {
        Vagas v = new Vagas(4);
        assertEquals(0, v.entra(new Vagas.Pad(1, "l", "Joy-Con (L)", 0x057E, 0x2006)));
        assertEquals(0, v.entra(new Vagas.Pad(2, "r", "Joy-Con (R)", 0x057E, 0x2007)));
        assertEquals(1, v.entra(new Vagas.Pad(3, "p1", "Pro", 0x057E, 0x2009)));
        assertEquals(2, v.entra(new Vagas.Pad(4, "p2", "Pro", 0x057E, 0x2009)));
        assertEquals(3, v.entra(new Vagas.Pad(5, "l2", "Joy-Con (L)", 0x057E, 0x2006)));
        assertEquals(1, v.entra(new Vagas.Pad(6, "p1", "Pro, sensores", 0x057E, 0x2009)));   // outra parte do mesmo
    }
    @Test public void aOrdemEAEscolhidaDepoisAUltimaDepoisADeLigar() {
        List<Vagas.Pad> l = Arrays.asList(p(9, "a"), p(4, "b"), p(6, "c"), p(5, "d"));
        assertEquals("bdca", nomes(Vagas.emOrdem(l, null, null)));
        assertEquals("cbda", nomes(Vagas.emOrdem(l, Collections.singletonList("c"), null)));
        assertEquals("cabd", nomes(Vagas.emOrdem(l, Collections.singletonList("c"), Arrays.asList("a", "b"))));
    }
    @Test public void oQueSeGuardaVolta() throws Exception {
        File d = Files.createTempDirectory("ctl").toFile();
        Guardados g = Guardados.le(d);
        g.jogador(Arrays.asList("a", "b", "c"), "c", 0);
        g.nomes.put("c", "Meu\tcontrole");
        g.corrige("c", 96, 97);
        g.grava();
        g = Guardados.le(d);
        assertEquals(Arrays.asList("c", "a", "b"), g.ordem);
        assertEquals("Meu controle", g.nomes.get("c"));
        assertEquals(97, (int) g.de("c").get(96)); assertEquals(96, (int) g.de("c").get(97));
        g.jogador(Arrays.asList("b", "x"), "x", 0);
        assertEquals(Arrays.asList("x", "b", "c", "a"), g.ordem);
        g.corrige("c", 96, 96);   // de volta ao que era
        assertTrue(g.de("c").isEmpty());
        Files.write(Guardados.arquivo(d).toPath(), "botao\tc\tx\ty\nlixo\n\nordem\tq\n".getBytes());
        assertEquals(Collections.singletonList("q"), Guardados.le(d).ordem);
    }
    @Test public void tresTrocasNuncaDeixamUmBotaoSemDono() {
        Guardados g = Guardados.le(new File("/nada"));
        g.corrige("a", 1, 2); g.corrige("a", 2, 3); g.corrige("a", 3, 1);
        int[] v = new int[4];
        for (int k = 1; k <= 3; k++) v[g.de("a").getOrDefault(k, k)]++;
        assertArrayEquals(new int[] {0, 1, 1, 1}, v);
        assertEquals(1, (int) g.de("a").getOrDefault(3, 3));
    }
    @Test public void aUltimaOrdemValePorTresHoras() throws Exception {
        File d = Files.createTempDirectory("ctl").toFile();
        Guardados.guardaUltima(d, Arrays.asList("a", "b"), 1000);
        assertEquals(Arrays.asList("a", "b"), Guardados.leUltima(d, 2000));
        assertTrue(Guardados.leUltima(d, 1000 + Guardados.RECENTE).isEmpty());
        assertTrue(Guardados.leUltima(d, 0).isEmpty());
    }
}
