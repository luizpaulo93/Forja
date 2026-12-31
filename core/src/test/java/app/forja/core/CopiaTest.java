// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Uma cópia que para em qualquer ponto continua dali, e nada pela metade fica com o nome certo */
public class CopiaTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static byte[] dado(int n, int s) { byte[] b = new byte[n]; new Random(s).nextBytes(b); return b; }
    private File poe(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), b); f.setLastModified(1_700_000_000_000L); return f; }
    private static int inteiros(File a, File b) throws IOException {   // quantos do destino têm o nome certo; todos têm de estar iguais
        int n = 0; File[] l = b.listFiles();
        if (l != null) for (File f : l) if (f.isDirectory()) n += inteiros(new File(a, f.getName()), f); else if (!f.getName().endsWith(".parte") && !f.getName().equals(".nomedia")) { assertArrayEquals(f.getPath(), Files.readAllBytes(new File(a, f.getName()).toPath()), Files.readAllBytes(f.toPath())); n++; }
        return n;
    }

    @Test public void continuaDoMeioDeUmArquivoGrande() throws IOException {
        File a = poe(new File(tmp.getRoot(), "a/jogo.iso"), dado(9 << 20, 1)), b = new File(tmp.getRoot(), "b/jogo.iso"), t = Copia.parte(b);
        assertFalse(new Copia().arquivo(a, b, a.length(), (f, x, y) -> f < 5 << 20, 0, 18 << 20, null));
        assertFalse(b.exists()); assertEquals(5 << 20, t.length()); assertEquals(5 << 20, Copia.adiantado(b, a.length()));
        // a energia faltou: o fim do pedaço não chegou inteiro ao disco
        try (RandomAccessFile r = new RandomAccessFile(t, "rw")) { r.seek((4 << 20) + 123); r.write(new byte[5000]); r.setLength(6 << 20); }
        long[] menor = {Long.MAX_VALUE}, copiou = {0};
        assertTrue(new Copia().arquivo(a, b, a.length(), (f, x, y) -> { menor[0] = Math.min(menor[0], f); if (f > 8 << 20) copiou[0]++; return true; }, 0, 18 << 20, null));
        assertArrayEquals(Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath())); assertFalse(t.exists()); assertEquals(1_700_000_000_000L, b.lastModified());
    }

    @Test public void pedacoDeOutroArquivoNaoEntra() throws IOException {
        File a = poe(new File(tmp.getRoot(), "a/x.iso"), dado(3 << 20, 2)), b = new File(tmp.getRoot(), "b/x.iso");
        poe(Copia.parte(b), dado(4 << 20, 3));
        assertTrue(new Copia().arquivo(a, b, a.length(), (f, x, y) -> true, 0, 6 << 20, null)); assertArrayEquals(dado(3 << 20, 2), Files.readAllBytes(b.toPath()));
    }

    @Test public void osPequenosSoGanhamNomeDepoisDoDisco() throws IOException {
        Copia c = new Copia(); File a = poe(new File(tmp.getRoot(), "a/s.bin"), dado(1000, 4)), b = new File(tmp.getRoot(), "b/s.bin");
        assertTrue(c.arquivo(a, b, 1000, (f, x, y) -> true, 0, 2000, null)); assertFalse(b.exists()); assertTrue(Copia.parte(b).isFile());
        c.fecha(); assertArrayEquals(dado(1000, 4), Files.readAllBytes(b.toPath())); assertFalse(Copia.parte(b).exists());
        poe(Copia.parte(new File(tmp.getRoot(), "b/y")), dado(10, 1)); assertEquals(1, Reparte.limpa(new File(tmp.getRoot(), "b"))); assertTrue(b.isFile());
    }

    /** Parando em cada ponto possível e continuando, a pasta inteira chega igual, e nunca há um arquivo incompleto com o nome certo */
    @Test public void aPastaInteiraParandoEmTodoPonto() throws IOException {
        File a = tmp.newFolder("aparelho", "Forja"), b = new File(tmp.newFolder("cartao"), "Forja");
        poe(new File(a, "Jogos/grande.iso"), dado(5 << 20, 5)); poe(new File(a, "Jogos/Pasta/outro.iso"), dado(2 << 20, 6)); poe(new File(a, "Sistema/prod.keys"), dado(3000, 7));
        for (int i = 0; i < 30; i++) poe(new File(a, "Sistema/Dados do app/PS2/Dados/n" + i), dado(100 + i, i));
        int voltas = 0, tem = 0;
        for (int ate = 1; ; voltas++) {
            assertTrue("não termina", voltas < 200);
            int[] n = {0}; int lim = ate;
            Juncao j = Juncao.plano(a, b, Collections.emptyList(), () -> true);
            boolean foi = j.copia(b, "q", true, (f, x, y) -> { assertTrue(f <= x); return n[0]++ < lim; });
            int k = inteiros(a, b); assertTrue("andou para trás", k >= tem); tem = k;
            if (foi) break;
            if (voltas % 3 == 0) ate++;
        }
        assertEquals(33, tem); assertTrue(voltas > 5);
        assertTrue(Juncao.plano(a, b, Collections.emptyList(), () -> true).itens.isEmpty());
    }

    @Test public void umSaveDeVariosArquivosQueParouNoMeioSeCompleta() throws IOException {
        File a = tmp.newFolder("aparelho", "Forja"), b = new File(tmp.newFolder("cartao"), "Forja");
        File x = poe(new File(a, "Sistema/Dados do app/Wii/Dados/s/1"), dado(10, 1)), y = poe(new File(a, "Sistema/Dados do app/Wii/Dados/s/2"), dado(10, 2));
        poe(new File(b, "Sistema/Dados do app/Wii/Dados/s/1"), dado(10, 1));
        assertEquals(1, Juncao.plano(a, b, List.of(List.of(x, y)), () -> true).itens.size());
        poe(new File(b, "Sistema/Dados do app/Wii/Dados/s/1"), dado(10, 9));   // outro save: quem decide é o histórico
        assertEquals(0, Juncao.plano(a, b, List.of(List.of(x, y)), () -> true).itens.size());
    }
}
