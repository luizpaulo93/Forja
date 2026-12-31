// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import app.forja.core.Pastas.Console;

public class ReparteTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private File a, b;
    private final Map<File, Set<Console>> donos = new HashMap<>();

    @Before public void prepara() throws IOException { a = new File(tmp.newFolder("aparelho"), "Forja"); b = new File(tmp.newFolder("cartao"), "Forja"); assertTrue(a.mkdirs() && b.mkdirs()); }

    private File poe(File raiz, String c, String t) throws IOException { File f = new File(raiz, c); f.getParentFile().mkdirs(); Files.write(f.toPath(), t.getBytes()); f.setLastModified(1_700_000_000_000L); return f; }
    private void jogo(Console c, String p, String t) throws IOException { donos.put(poe(a, p, t), EnumSet.of(c)); }
    private static String le(File f) throws IOException { return new String(Files.readAllBytes(f.toPath())); }

    private void monta() throws IOException {
        jogo(Console.PS2, "Jogos/gow.iso", "gow");
        jogo(Console.PS2, "Jogos/Tekken/t.bin", "faixa"); poe(a, "Jogos/Tekken/t.cue", "FILE \"t.bin\" BINARY"); poe(a, "Jogos/Tekken/leia.txt", "x");
        jogo(Console.PS2, "Jogos/Mistos/burn.iso", "burn"); jogo(Console.SNES, "Jogos/Mistos/mario.sfc", "mario"); poe(a, "Jogos/Mistos/sem dono.zip", "?");
        jogo(Console.PS2, "Jogos/crash.bin", "crash"); poe(a, "Jogos/crash.cue", "FILE crash.bin BINARY");
        jogo(Console.SWITCH, "Jogos/wonder.xci", "wonder");
        poe(a, "Sistema/Dados do app/Switch/Jogos/Wonder/Wonder.nup", "montado");
    }

    @Test public void soOQueEDoConsoleVai() throws IOException {
        monta();
        Reparte r = Reparte.plano(a, b, EnumSet.of(Console.PS2), donos);
        assertEquals(7, r.itens.size()); assertTrue(r.ficam.isEmpty());
        assertTrue(r.nomes.toString(), r.nomes.contains("Tekken") && r.nomes.contains("gow.iso") && r.nomes.contains("burn.iso"));
        Juncao.prova(b); assertTrue(r.copia((f, t, x) -> true));
        assertEquals("gow", le(new File(b, "Jogos/gow.iso"))); assertEquals("x", le(new File(b, "Jogos/Tekken/leia.txt"))); assertTrue(new File(b, "Jogos/crash.cue").isFile());
        assertEquals(1_700_000_000_000L, new File(b, "Jogos/gow.iso").lastModified());
        for (String s : new String[] {"Jogos/wonder.xci", "Jogos/Mistos/mario.sfc", "Jogos/Mistos/sem dono.zip"}) assertFalse(s, new File(b, s).exists());
        assertTrue("nada sai do aparelho sozinho", new File(a, "Jogos/gow.iso").isFile());
        // o app passa a usar a do cartão, e a do aparelho não aparece de novo
        assertTrue(Reparte.copia(new File(a, "Jogos/gow.iso"), a, b, b)); assertFalse(Reparte.copia(new File(b, "Jogos/gow.iso"), a, b, b)); assertFalse(Reparte.copia(new File(a, "Jogos/wonder.xci"), a, b, b));
        Set<File> ja = new HashSet<>(); for (Reparte.Item i : r.itens) ja.add(i.para);
        assertTrue(Reparte.apaga(r.itens, ja, a, (f, t, x) -> true) > 0);
        assertFalse(new File(a, "Jogos/Tekken").exists()); assertTrue(new File(a, "Jogos/Mistos/mario.sfc").isFile()); assertTrue(new File(a, "Jogos").isDirectory());
    }

    @Test public void oMontadoDoSwitchVaiJunto() throws IOException {
        monta();
        Reparte r = Reparte.plano(a, b, EnumSet.of(Console.SWITCH), donos);
        assertEquals(2, r.itens.size()); assertTrue(r.copia((f, t, x) -> true));
        assertEquals("montado", le(new File(b, "Sistema/Dados do app/Switch/Jogos/Wonder/Wonder.nup")));
        assertEquals(new File(b, "Sistema/Dados do app/Switch/Jogos/Wonder/Wonder.nup"), Reparte.irmao(new File(a, "Sistema/Dados do app/Switch/Jogos/Wonder/Wonder.nup"), a, b));
    }

    @Test public void outroComOMesmoNomeNaoETrocado() throws IOException {
        monta(); poe(b, "Jogos/gow.iso", "outro jogo"); poe(b, "Jogos/crash.bin", "crash");
        Reparte r = Reparte.plano(a, b, EnumSet.of(Console.PS2), donos);
        assertEquals(1, r.ficam.size()); assertEquals(1, r.iguais.size());
        assertTrue(r.copia((f, t, x) -> true)); assertEquals("outro jogo", le(new File(b, "Jogos/gow.iso")));
        // o do outro lado tem o mesmo tamanho e não é igual: não sai
        poe(b, "Jogos/crash.bin", "CRASH");
        Reparte.apaga(r.iguais, Collections.emptySet(), a, (f, t, x) -> true);
        assertTrue(new File(a, "Jogos/crash.bin").isFile());
        poe(b, "Jogos/crash.bin", "crash");
        Reparte.apaga(r.iguais, Collections.emptySet(), a, (f, t, x) -> true);
        assertFalse(new File(a, "Jogos/crash.bin").exists());
    }

    @Test public void pararNoMeioNaoDeixaPedaco() throws IOException {
        monta();
        Reparte r = Reparte.plano(a, b, EnumSet.of(Console.PS2, Console.SNES, Console.SWITCH), donos);
        int[] n = {0};
        assertFalse(r.copia((f, t, x) -> ++n[0] < 8));
        for (File f : Files.walk(b.toPath()).filter(Files::isRegularFile).map(java.nio.file.Path::toFile).toArray(File[]::new)) assertFalse(f.getPath(), f.getName().endsWith(".parte"));
        Reparte s = Reparte.plano(a, b, EnumSet.of(Console.PS2, Console.SNES, Console.SWITCH), donos);
        assertTrue(s.itens.size() < r.itens.size()); assertTrue(s.copia((f, t, x) -> true)); assertTrue(Reparte.plano(a, b, EnumSet.of(Console.PS2, Console.SNES, Console.SWITCH), donos).itens.isEmpty());
    }
}
