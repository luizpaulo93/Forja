// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** O caminho de uma versão que o kit não conhece (Sonic Racing 1.41) não mexe no da versão que ele conhece (2.00) */
public class OutraVersaoTest {
    @Rule public TemporaryFolder t = new TemporaryFolder();
    private static final String[] ETAPAS = {"check", "import", "rewrite", "split", "shaders", "pack", "install"};

    @Test public void aVersaoDoKitMontaComoAntes() {
        for (String e : ETAPAS) for (int b = 0; b < 16; b++) {
            OutraVersao.Passo p = OutraVersao.passo(false, e, (b & 1) != 0, (b & 2) != 0, (b & 4) != 0, (b & 8) != 0, new File("/x/jogo"));
            assertFalse(e, p.livre); assertFalse(e, p.tabelas);
            assertEquals(e, Map.of("DM_GAMES_DIR", "", "DM_GAMES_FIRST", ""), p.ambiente);   // vazio: as ferramentas leem o kit, como no 0.1.21
        }
    }

    @Test public void aOutraVersaoUsaAsTabelasDela() {
        File f = new File("/x/jogo");
        assertTrue(OutraVersao.passo(true, "split", true, true, false, false, f).livre);
        assertEquals("", OutraVersao.passo(true, "split", true, true, false, false, f).ambiente.get("DM_UE_HOST_LIB"));
        assertFalse("depois que o livre parou, vale o decodificador do jogo", OutraVersao.passo(true, "split", false, true, false, false, f).livre);
        for (String e : new String[] {"shaders", "pack"}) {
            assertEquals("/x/jogo", OutraVersao.passo(true, e, true, true, true, false, f).ambiente.get("DM_GAMES_DIR"));
            assertEquals("1", OutraVersao.passo(true, e, true, true, false, true, f).ambiente.get("DM_GAMES_FIRST"));
            assertFalse(OutraVersao.passo(true, e, true, true, false, false, f).tabelas);
        }
        assertFalse(OutraVersao.passo(true, "rewrite", true, true, true, true, f).tabelas);
    }

    private static void poe(File d, String n, String s) throws IOException { Path p = d.toPath().resolve(n); Files.createDirectories(p.getParent()); Files.write(p, s.getBytes(StandardCharsets.UTF_8)); }
    private static Map<String, String> tudo(File d) throws IOException {
        Map<String, String> m = new TreeMap<>();
        try (java.util.stream.Stream<Path> s = Files.walk(d.toPath())) { for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) m.put(d.toPath().relativize(p).toString(), new String(Files.readAllBytes(p), StandardCharsets.UTF_8) + "@" + Files.getLastModifiedTime(p)); }
        return m;
    }

    @Test public void oKitFicaIntacto() throws Exception {
        File kit = t.newFolder("kit"), split = t.newFolder("split"), fim = new File(t.getRoot(), "jogo/01006E001823C000");
        for (String n : new String[] {"game.tsv", "runtime.toml", "shader_map.tsv", "shader_facts.tsv", "shader_pairs.tsv", "pso_pairs.tsv", "shader_files.tsv", "pso_manifest.tsv", "shader_map.tsv.conflicts.tsv", "sub/shader_files.tsv"}) poe(kit, n, "2.00 " + n);
        for (String n : new String[] {"shader_map.tsv", "shader_facts.tsv", "shader_pairs.tsv"}) poe(split, n, "1.41 " + n);
        Map<String, String> antes = tudo(kit);
        for (int i = 0; i < 2; i++) {   // de novo, por cima da de antes
            OutraVersao.tabelas(kit, split, fim);
            assertEquals("o kit do 2.00 não muda", antes, tudo(kit));
            Map<String, String> m = tudo(fim);
            assertEquals(java.util.Set.of("game.tsv", "runtime.toml", "shader_map.tsv", "shader_facts.tsv", "shader_pairs.tsv", "sub/shader_files.tsv"), m.keySet());
            assertTrue(m.get("shader_map.tsv").startsWith("1.41")); assertTrue(m.get("game.tsv").startsWith("2.00"));
        }
        assertTrue(OutraVersao.emTeste("01006e001823c000")); assertFalse(OutraVersao.emTeste("01004AD014BF0000")); assertFalse(OutraVersao.emTeste(null));
    }
}
