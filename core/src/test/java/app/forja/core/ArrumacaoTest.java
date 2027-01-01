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
import java.util.List;
import java.util.Set;

import app.forja.core.Mudanca.Passo;
import app.forja.core.Pastas.Console;

public class ArrumacaoTest {
    @Rule public TemporaryFolder t = new TemporaryFolder();
    private static final long H = 1_790_000_000_000L;
    private static final String D = "Sistema/Dados do app/";

    private static File poe(File d, String n, String s, long hora) throws IOException { File f = new File(d, n); f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); f.setLastModified(hora); return f; }
    private static String le(File d, String n) throws IOException { File f = new File(d, n); return f.isFile() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : null; }
    private static Set<String> vista(File r) { return new java.util.TreeSet<>(java.util.Arrays.asList(r.list())); }

    @Test public void quemJaUsavaFicaSoComAsTres() throws Exception {
        File r = new File(t.getRoot(), "Forja"); Pastas p = new Pastas(t.getRoot());
        poe(r, "PS2/Dados/memcards/A.ps2", "cartao", H); poe(r, "PS2/Jogos/gow.iso", "gow", H); poe(r, "PS2/Por jogo/God of War [SCUS-97399]/Mods/a.pnach", "a", H);
        poe(r, "Switch/Jogos/Zelda/Zelda.nup", "nup", H); poe(r, "Switch/Jogos/zelda.xci", "xci", H); poe(r, "Wii/Dados/Wii/title/x", "w", H); poe(r, "DLL/Lossless.dll", "MZ", H); poe(r, "Sistema/prod.keys", "k", H);
        poe(r, "Antes da troca/q/x", "x", H); poe(r, "savesforja-2026-12-28_14-47.zip", "z", H); poe(r, "LEIA-ME.txt", Pastas.LEIAME.replace("Sao quatro", "Sao tres"), H); for (Console c : Console.values()) new File(r, c.pasta + "/Por jogo").mkdirs();
        assertEquals("antes de arrumar, valem onde estão", new File(r, "PS2"), p.console(Console.PS2)); assertEquals(new File(r, "PS2/Dados"), p.dadosPs2());
        List<Passo> l = Arrumacao.plano(r);
        assertEquals(l.size(), Arrumacao.faz(r, l, "q").size()); assertTrue(p.criarBase().isEmpty());
        assertEquals(Set.of("Sistema", "Jogos", "Saves", "Adicionar funções"), vista(r));
        assertEquals(new File(r, D + "PS2"), p.console(Console.PS2));
        for (String[] x : new String[][] {{"PS2/Dados/memcards/A.ps2", "cartao"}, {"PS2/Jogos/gow.iso", "gow"}, {"PS2/Por jogo/God of War [SCUS-97399]/Mods/a.pnach", "a"}, {"Switch/Jogos/Zelda/Zelda.nup", "nup"}, {"Switch/Jogos/zelda.xci", "xci"}, {"Wii/Dados/Wii/title/x", "w"}, {"Antes da troca/q/x", "x"}}) assertEquals(x[1], le(r, D + x[0]));
        assertEquals("MZ", le(r, "Sistema/Lossless.dll")); assertEquals("k", le(r, "Sistema/prod.keys")); assertEquals("z", le(r, "Saves/savesforja-2026-12-28_14-47.zip")); assertEquals(Pastas.LEIAME, le(r, "Sistema/LEIA-ME.txt"));
        assertEquals(H, new File(r, D + "PS2/Dados/memcards/A.ps2").lastModified());
        assertTrue(Arrumacao.plano(r).isEmpty());
        // os dados do app não passam por BIOS, chave nem firmware
        poe(r, D + "Wii U/Dados/keys.txt", "header_key = " + "a".repeat(64), H); Sistema s = Sistema.examinar(p.sistema()); assertEquals(new File(r, "Sistema/prod.keys"), s.chaves);
    }

    @Test public void asDuasViramUma() throws Exception {
        File r = new File(t.getRoot(), "Forja");
        poe(r, "PS2/Dados/inis/a.ini", "velho", H); poe(r, D + "PS2/Dados/inis/a.ini", "mais novo", H + 9_000_000);
        poe(r, "PS2/Dados/inis/b.ini", "mais novo", H + 9_000_000); poe(r, D + "PS2/Dados/inis/b.ini", "velho", H);
        poe(r, "PS2/Dados/c", "igual", H + 5_000_000); poe(r, D + "PS2/Dados/c", "igual", H); poe(r, "PS2/Dados/so", "so aqui", H);
        poe(r, "GameCube/Por jogo/Nome [GALE01]/Mods/m", "m", H); poe(r, D + "GameCube/Por jogo/Outro [gale01]/Mods/n", "n", H);
        List<Passo> l = Arrumacao.plano(r);
        assertEquals(l.size(), Arrumacao.faz(r, l, "q").size()); assertEquals(Set.of("Sistema"), vista(r));
        assertEquals("mais novo", le(r, D + "PS2/Dados/inis/a.ini")); assertEquals("mais novo", le(r, D + "PS2/Dados/inis/b.ini")); assertEquals("so aqui", le(r, D + "PS2/Dados/so")); assertEquals("igual", le(r, D + "PS2/Dados/c"));
        assertEquals("velho", le(r, D + "Antes da troca/q/PS2/Dados/inis/a.ini")); assertEquals("velho", le(r, D + "Antes da troca/q/PS2/Dados/inis/b.ini"));
        assertEquals("m", le(r, D + "GameCube/Por jogo/Outro [gale01]/Mods/m")); assertFalse(new File(r, D + "GameCube/Por jogo/Nome [GALE01]").exists());
        // repetir do começo, com o que foi anotado, não muda nada
        assertEquals(l.size(), Arrumacao.faz(r, l, "q2").size()); assertFalse(new File(r, D + "Antes da troca/q2").exists());
    }

    @Test public void caminhosDentroDosArquivos() throws Exception {
        File s = new File("/storage/emulated/0/Forja"), n = t.newFolder("novo");
        for (String x : new String[] {"Switch/Jogos/zelda.xci", "Switch/Jogos/Zelda, o jogo/base", "PS2/Jogos/d1.iso"}) poe(n, x, "x", H);
        List<Passo> l = List.of(new Passo(new File(s, "Switch"), new File(n, "Switch")), new Passo(new File(s, "PS2"), new File(n, "PS2")));
        String N = n.getPath();
        assertEquals("base\t" + N + "/Switch/Jogos/zelda.xci\nupdate\t/storage/emulated/0/Forja/Switch/Jogos/falta.nsp\n", Arrumacao.troca("base\t/storage/emulated/0/Forja/Switch/Jogos/zelda.xci\nupdate\t/storage/emulated/0/Forja/Switch/Jogos/falta.nsp\n", l));
        assertEquals("{\"dump\":\"" + (N + "/Switch/Jogos/Zelda, o jogo").replace("/", "\\/") + "\",\"x\":\"\\/storage\\/emulated\\/0\\/Outra\"}", Arrumacao.troca("{\"dump\":\"\\/storage\\/emulated\\/0\\/Forja\\/Switch\\/Jogos\\/Zelda, o jogo\",\"x\":\"\\/storage\\/emulated\\/0\\/Outra\"}", l));
        assertEquals("nsp:" + N + "/Switch/Jogos/zelda.xci|" + N + "/PS2/Jogos/d1.iso", Arrumacao.troca("nsp:/storage/emulated/0/Forja/Switch/Jogos/zelda.xci|/storage/emulated/0/Forja/PS2/Jogos/d1.iso", l).replace("nsp:/storage/emulated/0/Forja/Switch", "nsp:" + N + "/Switch"));
        File d = t.newFolder("d"), m = poe(d, "a/disco.m3u", "/storage/emulated/0/Forja/PS2/Jogos/d1.iso\n", H), ini = poe(d, "a/x.ini", "p = /storage/emulated/0/Forja/PS2/Jogos/d1.iso\r\nq = 1\r\n", H);
        assertEquals(1, Arrumacao.textos(d, 3, Arrumacao.LISTAS, l)); assertEquals(N + "/PS2/Jogos/d1.iso\n", le(d, "a/disco.m3u")); assertEquals(H, m.lastModified());
        assertEquals(1, Arrumacao.textos(d, 3, Arrumacao.AJUSTES, l)); assertEquals("p = " + N + "/PS2/Jogos/d1.iso\r\nq = 1\r\n", le(d, "a/x.ini")); assertEquals(0, Arrumacao.textos(d, 3, Arrumacao.AJUSTES, l));
    }
}
