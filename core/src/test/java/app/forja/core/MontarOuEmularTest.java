// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class MontarOuEmularTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static void e(MontarOuEmular m, boolean montar, boolean emular, MontarOuEmular.Porque p) { assertEquals(montar, m.montar); assertEquals(emular, m.emular); assertEquals(p, m.porque); }

    @Test public void comReceitaOsDois() { e(MontarOuEmular.de(true, true, true, false, false, false), true, true, MontarOuEmular.Porque.NADA); }
    @Test public void montadoAbreMontado() { e(MontarOuEmular.de(true, true, true, true, false, false), false, false, MontarOuEmular.Porque.NADA); e(MontarOuEmular.de(true, true, false, true, true, false), false, false, MontarOuEmular.Porque.NADA); }
    @Test public void semReceitaOuRecusadoSoEmular() {
        e(MontarOuEmular.de(false, true, true, false, false, false), false, true, MontarOuEmular.Porque.SEM_RECEITA);
        e(MontarOuEmular.de(true, false, true, false, false, false), false, true, MontarOuEmular.Porque.VERSAO);
        e(MontarOuEmular.de(true, true, true, false, true, false), false, true, MontarOuEmular.Porque.NAO_MONTOU);
    }
    @Test public void arquivosNovosTrazemOMontar() { e(MontarOuEmular.de(true, true, true, true, false, true), true, false, MontarOuEmular.Porque.NADA); }
    @Test public void semOOriginalSobraMontar() { e(MontarOuEmular.de(true, true, false, false, true, false), true, false, MontarOuEmular.Porque.NADA); e(MontarOuEmular.de(false, true, false, false, false, false), false, false, MontarOuEmular.Porque.SEM_RECEITA); }

    @Test public void soOQueEDoJogoERecusa() {
        for (String x : new String[] {"cancelled", "stalled", "out_of_space", "no_kit", "addon_missing", "file_missing", "", null}) assertFalse(String.valueOf(x), MontarOuEmular.recusa(x));
        for (String x : new String[] {"wrong_version", "invalid_dump", "tool_stopped", "file_damaged", "version_unplayable", "other"}) assertTrue(x, MontarOuEmular.recusa(x));
    }

    @Test public void oQueMudou() throws Exception {
        File a = tmp.newFolder("a"), b = tmp.newFolder("b"), jogo = new File(a, "jogo.nsp"), mod = new File(tmp.getRoot(), "Jogo/Mods/Um mod");
        Files.write(jogo.toPath(), new byte[10]);
        Set<String> antes = MontarOuEmular.linhas(List.of(jogo));
        assertFalse(MontarOuEmular.mudou(antes, MontarOuEmular.linhas(List.of(jogo))));
        assertTrue("sem nota, ninguém sabe", MontarOuEmular.mudou(null, antes));
        File la = new File(b, "jogo.nsp"); Files.write(la.toPath(), new byte[10]);
        assertFalse("o mesmo arquivo em outra pasta", MontarOuEmular.mudou(antes, MontarOuEmular.linhas(List.of(la))));
        Files.write(la.toPath(), new byte[11]);
        assertTrue("outro arquivo com o mesmo nome", MontarOuEmular.mudou(antes, MontarOuEmular.linhas(List.of(la))));
        File dlc = new File(b, "dlc.nsp"); Files.write(dlc.toPath(), new byte[3]);
        assertEquals(Set.of("dlc.nsp|3"), MontarOuEmular.novos(antes, MontarOuEmular.linhas(List.of(jogo, dlc))));
        assertTrue("apagar o original não pede outra montagem", MontarOuEmular.novos(antes, new TreeSet<>()).isEmpty());
        assertTrue(mod.mkdirs()); new File(mod.getParentFile(), ".nomedia").createNewFile();
        assertEquals(Set.of("Mods/Um mod|-1"), MontarOuEmular.daPasta(new File(tmp.getRoot(), "Jogo")));
        assertTrue(MontarOuEmular.daPasta(null).isEmpty());
    }
}
