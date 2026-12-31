// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

public class LugarTest {
    @Rule public TemporaryFolder t = new TemporaryFolder();

    private static File poe(File d, String n, String s, long hora) throws IOException { File f = new File(d, n); f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); f.setLastModified(hora); return f; }
    private static String le(File d, String n) throws IOException { File f = new File(d, n); return f.isFile() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : null; }
    private static final long H = 1_790_000_000_000L;

    @Test public void aEscolhaValeAteSemOCartao() throws Exception {
        File app = t.newFolder("app"), aparelho = t.newFolder("aparelho"), cartao = t.newFolder("cartao"), f = new File(cartao, "Forja");
        Lugar.abre(app, aparelho);
        assertEquals(new File(aparelho, "Forja"), Lugar.raiz()); assertTrue(Lugar.pronto()); assertFalse(Lugar.escolhido());
        assertTrue(f.mkdir()); Lugar.escolhe(app, f); Lugar.abre(app, aparelho);
        assertEquals(f, Pastas.daqui().raiz); assertTrue(Lugar.pronto());
        assertTrue(f.delete());
        assertEquals("sem o cartão a escolha continua", f, Lugar.raiz()); assertFalse(Lugar.pronto()); assertFalse(f.exists());
        Lugar.escolhe(app, new File(aparelho, "Forja")); Lugar.abre(app, aparelho);
        assertFalse(Lugar.escolhido()); assertTrue(Lugar.pronto());
    }

    @Test public void qualCartao() {
        Lugar.abre(t.getRoot(), new File("/storage/emulated/0"));
        assertEquals(new File("/storage/1A2B-3C4D"), Lugar.cartao(new File("/storage/1A2B-3C4D/Jogos/Forja")));
        assertNull(Lugar.cartao(new File("/storage/emulated/0/Forja"))); assertNull(Lugar.cartao(new File("/data/x")));
    }

    @Test public void apontarForaDentroOuNaPropria() throws Exception {
        File c = t.newFolder("c"), f = new File(c, "Coisas/Forja");
        for (String s : new String[] {"Sistema", "PS2/Jogos", "Switch/Por jogo/X [0100]", "DLL"}) assertTrue(new File(f, s).mkdirs());
        for (File d : new File[] {f, new File(f, "PS2/Jogos"), new File(f, "Sistema"), new File(c, "Coisas"), c}) assertEquals(d.getPath(), f, Lugar.acha(d));
        File v = t.newFolder("vazio");
        assertEquals(new File(v, "Forja"), Lugar.acha(v));
        File outro = new File(t.newFolder("n"), "Meu"); for (String s : new String[] {"Jogos", "Saves"}) assertTrue(new File(outro, s).mkdirs());
        assertEquals("com outro nome", outro, Lugar.acha(outro)); assertEquals(outro, Lugar.acha(outro.getParentFile()));
    }

    @Test public void juntaSemPerderNada() throws Exception {
        File a = new File(t.newFolder("a"), "Forja"), b = new File(t.newFolder("b"), "Forja");
        poe(a, "Jogos/um.iso", "um", H); poe(b, "Jogos/um.iso", "um", H + 99_000_000);   // a hora da cópia não importa
        poe(a, "Jogos/pasta/dois.iso", "dois!", H); poe(a, "Wii U/Jogos/tres.wua", "tres", H);
        poe(a, "Jogos/trocado.iso", "novo aqui", H + 9_000_000); poe(b, "Jogos/trocado.iso", "de la", H);
        poe(a, "PS2/Dados/inis/PCSX2.ini", "mais novo", H + 9_000_000); poe(b, "PS2/Dados/inis/PCSX2.ini", "velho", H);
        poe(a, "PS2/Dados/inis/b.ini", "velho", H); poe(b, "PS2/Dados/inis/b.ini", "mais novo", H + 9_000_000);
        poe(a, "Saves/X (PS2) [SLUS-1]/s1.forjasave", "s1", H); poe(b, "Saves/X (PS2) [SLUS-1]/s0.forjasave", "s0", H);
        poe(a, "GameCube/Por jogo/Nome [GALE01]/Mods/m.txt", "m", H); poe(b, "GameCube/Por jogo/Outro nome [gale01]/Mods/n.txt", "n", H);
        // o save dos dois lados fica com o histórico; o que só há aqui vai
        File ca = poe(a, "PS2/Dados/memcards/A.ps2", "cartao novo", H + 9_000_000), so = poe(a, "PS2/Dados/memcards/B.ps2", "so aqui", H); poe(b, "PS2/Dados/memcards/A.ps2", "cartao", H);
        poe(a, "Jogos/.x.parte", "lixo", H);
        Juncao j = Juncao.plano(a, b, List.of(List.of(ca), List.of(so)), () -> true);
        assertEquals(new java.util.TreeSet<>(List.of("pasta", "tres.wua")), j.jogos);
        assertEquals(0, j.faltaEspaco(b, true));
        assertTrue(j.copia(b, "2026-12-31 02h00", true, (f, n, x) -> true));
        assertEquals("dois!", le(b, "Jogos/pasta/dois.iso")); assertEquals("tres", le(b, "Sistema/Dados do app/Wii U/Jogos/tres.wua"));
        assertEquals("um jogo que já está lá não é trocado", "de la", le(b, "Jogos/trocado.iso"));
        assertEquals("mais novo", le(b, "PS2/Dados/inis/PCSX2.ini")); assertEquals("velho", le(b, "Sistema/Dados do app/Antes da troca/2026-12-31 02h00/PS2/Dados/inis/PCSX2.ini"));
        assertEquals("mais novo", le(b, "PS2/Dados/inis/b.ini"));
        assertEquals("s0", le(b, "Saves/X (PS2) [SLUS-1]/s0.forjasave")); assertEquals("s1", le(b, "Saves/X (PS2) [SLUS-1]/s1.forjasave"));
        assertEquals("m", le(b, "GameCube/Por jogo/Outro nome [gale01]/Mods/m.txt")); assertFalse(new File(b, "GameCube/Por jogo/Nome [GALE01]").exists());
        assertEquals("cartao", le(b, "PS2/Dados/memcards/A.ps2")); assertEquals("so aqui", le(b, "PS2/Dados/memcards/B.ps2"));
        assertNull(le(b, "Jogos/.x.parte")); assertEquals(H, new File(b, "Jogos/pasta/dois.iso").lastModified());
        assertEquals("a de onde veio fica inteira", "cartao novo", le(a, "PS2/Dados/memcards/A.ps2"));
        // de novo: só o save e o jogo diferente continuam de fora
        assertTrue(Juncao.plano(a, b, List.of(List.of(ca), List.of(so)), () -> true).itens.isEmpty());
    }

    @Test public void jogosJaJuntadosDeUmLadoSo() throws Exception {
        File a = new File(t.newFolder("a"), "Forja"), b = new File(t.newFolder("b"), "Forja");
        poe(a, "Jogos/x.iso", "xx", H); poe(b, "PS2/Jogos/x.iso", "xx", H + 5_000_000);   // aqui já foi para Jogos; na cópia ainda está na pasta antiga
        poe(a, "Jogos/PS2/y.iso", "yyy", H); poe(b, "PS2/Jogos/y.iso", "yyy", H);
        poe(a, "Jogos/Prova/meta/meta.xml", "m", H); poe(b, "Wii U/Jogos/Prova/meta/meta.xml", "m", H);
        poe(a, "Jogos/z.iso", "zz", H); poe(b, "PS2/Jogos/z.iso", "outro tamanho", H);
        Juncao j = Juncao.plano(a, b, Collections.emptyList(), () -> true);
        assertEquals(java.util.Set.of("z.iso"), j.jogos); assertEquals(1, j.itens.size()); assertEquals(3, j.iguais);
        assertEquals(java.util.Set.of(), new java.util.HashSet<>(Juncao.plano(b, a, Collections.emptyList(), () -> true).jogos).stream().filter(n -> !n.equals("z.iso")).collect(java.util.stream.Collectors.toSet()));
    }

    /** Um lado já tem as pastas dos consoles dentro de Sistema, o outro ainda não */
    @Test public void umLadoArrumadoEOutroNao() throws Exception {
        File a = new File(t.newFolder("a"), "Forja"), b = new File(t.newFolder("b"), "Forja"); String D = "Sistema/Dados do app/";
        poe(a, D + "PS2/Dados/inis/x.ini", "novo", H + 9_000_000); poe(b, "PS2/Dados/inis/x.ini", "velho", H); poe(a, D + "PS2/Dados/inis/y.ini", "y", H); poe(b, "PS2/Dados/inis/y.ini", "y", H);
        poe(a, D + "GameCube/Por jogo/Nome [GALE01]/Mods/m.txt", "m", H); poe(b, "GameCube/Por jogo/Outro [gale01]/Mods/n.txt", "n", H);
        poe(a, D + "Switch/Jogos/Z/z.nup", "zz", H); poe(a, D + "Wii/Dados/w", "w", H); poe(a, "Sistema/prod.keys", "k", H); poe(a, D + "Antes da troca/q/x", "x", H);
        Juncao j = Juncao.plano(a, b, Collections.emptyList(), () -> true);
        assertEquals(java.util.Set.of("Z"), j.jogos);
        assertTrue(j.copia(b, "q", true, (f, x, y) -> true));
        assertEquals("onde o outro lado as tem", "novo", le(b, "PS2/Dados/inis/x.ini")); assertEquals("velho", le(b, D + "Antes da troca/q/PS2/Dados/inis/x.ini")); assertFalse(new File(b, D + "PS2").exists());
        assertEquals("m", le(b, "GameCube/Por jogo/Outro [gale01]/Mods/m.txt")); assertEquals("zz", le(b, D + "Switch/Jogos/Z/z.nup")); assertEquals("k", le(b, "Sistema/prod.keys")); assertNull(le(b, D + "Antes da troca/q/x"));
        assertTrue(Juncao.plano(a, b, Collections.emptyList(), () -> true).itens.isEmpty());
        // e de volta: do antigo para o arrumado
        poe(b, "PS2/Dados/inis/so-la.ini", "s", H); poe(b, "DLL/Lossless.dll", "MZ", H);
        assertTrue(Juncao.plano(b, a, Collections.emptyList(), () -> true).copia(a, "q", true, (f, x, y) -> true));
        assertEquals("s", le(a, D + "PS2/Dados/inis/so-la.ini")); assertEquals("MZ", le(a, "Sistema/Lossless.dll")); assertFalse(new File(a, "PS2").exists());
        assertEquals("apontar uma de dentro ainda acha a Forja", a, Lugar.acha(new File(a, D + "PS2/Dados")));
    }

    @Test public void cartaoComDefeito() throws Exception {
        File d = t.newFolder("cartao"); Juncao.prova(new File(d, "Forja")); assertEquals(0, d.list().length);
        assertTrue(Juncao.porque(new IOException("write failed: EROFS (Read-only file system)")).contains("só para leitura")); assertTrue(Juncao.porque(new IOException("write failed: EIO (I/O error)")).contains("deu erro"));
        assertEquals("acabou o espaço", Juncao.porque(new IOException("ENOSPC"))); assertEquals("outra coisa", Juncao.porque(new IOException("outra coisa")));
        try { Juncao.prova(new File("/proc/forja")); fail(); } catch (IOException e) { assertTrue(e.getMessage(), e.getMessage().startsWith("não consegui gravar lá: ")); }
    }

    @Test public void pararNoMeioEContinuar() throws Exception {
        File a = new File(t.newFolder("a"), "Forja"), b = new File(t.newFolder("b"), "Forja");
        for (int i = 0; i < 9; i++) poe(a, "Jogos/" + i + ".iso", "jogo " + i, H);
        int[] n = new int[1];
        assertFalse(Juncao.plano(a, b, Collections.emptyList(), () -> true).copia(b, "x", true, (f, x, y) -> n[0]++ < 8));
        int foi = new File(b, "Jogos").list().length;
        assertTrue(foi > 0 && foi < 9);
        for (String s : new File(b, "Jogos").list()) assertTrue(s, s.matches("\\d\\.iso"));
        Juncao j = Juncao.plano(a, b, Collections.emptyList(), () -> true);
        assertEquals(9 - foi, j.itens.size()); assertTrue(j.copia(b, "x", true, (f, x, y) -> true));
        for (int i = 0; i < 9; i++) assertEquals("jogo " + i, le(b, "Jogos/" + i + ".iso"));
        // sem os jogos, vão só os dados
        poe(a, "Jogos/novo.iso", "n", H); poe(a, "PS2/Dados/x.ini", "x", H);
        assertTrue(Juncao.plano(a, b, Collections.emptyList(), () -> true).copia(b, "x", false, (f, x, y) -> true));
        assertNull(le(b, "Jogos/novo.iso")); assertEquals("x", le(b, "Sistema/Dados do app/PS2/Dados/x.ini"));
    }
}
