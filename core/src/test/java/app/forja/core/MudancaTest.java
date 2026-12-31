// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import app.forja.core.Pastas.Console;

/** Das pastas antigas de cada console para Forja/Jogos, só com arquivos de mentira */
public class MudancaTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private Pastas p;
    @Before public void pasta() { p = new Pastas(tmp.getRoot()); assertTrue(p.criarBase().isEmpty()); }
    private void poe(Console c, String n, String b) throws IOException { File f = new File(p.jogos(c), n); f.getParentFile().mkdirs(); Files.write(f.toPath(), b.getBytes(StandardCharsets.UTF_8)); for (File x = f; !x.getName().equals("Forja"); x = x.getParentFile()) x.setLastModified(System.currentTimeMillis() - 60_000); }
    private String tudo() throws IOException {
        List<String> l = new ArrayList<>();
        try (java.util.stream.Stream<Path> w = Files.walk(p.raiz.toPath())) { for (Path x : (Iterable<Path>) w::iterator) if (Files.isRegularFile(x) && !x.getFileName().toString().matches("LEIA-ME.txt|\\.nomedia")) l.add(p.raiz.toPath().relativize(x) + "=" + new String(Files.readAllBytes(x), StandardCharsets.UTF_8)); }
        Collections.sort(l); return String.join("\n", l);
    }

    @Test public void vaoJuntosOuFicamJuntos() throws IOException {
        poe(Console.PS2, "gow.iso", "a"); poe(Console.PS2, "Ape.cue", "FILE \"Ape (Track 1).bin\" BINARY\nFILE \"Ape (Track 2).bin\" BINARY\n"); poe(Console.PS2, "Ape (Track 1).bin", "1"); poe(Console.PS2, "Ape (Track 2).bin", "2");
        poe(Console.PS2, "FF.m3u", "FF d1.chd\r\nFF d2.chd\r\n"); poe(Console.PS2, "FF d1.chd", "d1"); poe(Console.PS2, "FF d2.chd", "d2"); poe(Console.PS2, "abs/x.m3u", p.jogos(Console.PS2) + "/abs/1.iso\n"); poe(Console.PS2, "abs/1.iso", "z");
        poe(Console.WII, "gow.iso", "outro"); poe(Console.GAMECUBE, "PS2", "esquisito"); poe(Console.SWITCH, "montado/x.nup", "n"); poe(Console.SWITCH, "zelda.xci", "x"); poe(Console.SNES, ".oculto", "o"); poe(Console.PS2, "ruim.chd", "r");
        File ja = new File(p.tudo(), "zelda.xci"); ja.getParentFile().mkdirs(); Files.write(ja.toPath(), "de antes".getBytes());
        Mudanca m = Mudanca.plano(p, (c, f) -> f.getName().equals("montado") ? "já está montado" : f.getName().equals("FF d2.chd") ? "não abre" : f.getName().equals("ruim.chd") ? "não reconheci" : null);
        String antes = tudo();
        Map<String, String> vai = new TreeMap<>(), fica = new TreeMap<>();
        for (Mudanca.Passo x : m.passos) vai.put(p.app().toPath().relativize(x.de.toPath()).toString(), p.raiz.toPath().relativize(x.para.toPath()).toString());
        for (Mudanca.Fica x : m.ficam) fica.put(x.arquivo.getName(), x.motivo);
        assertEquals("{GameCube/Jogos/PS2=Jogos/GameCube/PS2, PS2/Jogos/Ape (Track 1).bin=Jogos/Ape (Track 1).bin, PS2/Jogos/Ape (Track 2).bin=Jogos/Ape (Track 2).bin, PS2/Jogos/Ape.cue=Jogos/Ape.cue, PS2/Jogos/gow.iso=Jogos/gow.iso, Switch/Jogos/zelda.xci=Jogos/Switch/zelda.xci, Wii/Jogos/gow.iso=Jogos/Wii/gow.iso}", vai.toString());
        assertEquals("[FF d1.chd, FF d2.chd, FF.m3u, abs, montado, ruim.chd]", fica.keySet().toString()); assertEquals("não abre", fica.get("FF.m3u"));
        assertEquals("o plano só olha", antes, tudo());
        // fecha no meio, e a próxima vez termina
        File d = new File(tmp.getRoot(), "diario"); assertNull(Mudanca.le(d)); Mudanca.anota(d, m.passos);
        assertEquals(3, Mudanca.faz(Mudanca.le(d), (i, x) -> i < 3).size());
        List<Mudanca.Passo> l = Mudanca.le(d); assertEquals(7, l.size()); assertEquals(7, Mudanca.faz(l, (i, x) -> true).size()); assertEquals(7, Mudanca.faz(l, (i, x) -> true).size());
        assertEquals("de antes", new String(Files.readAllBytes(ja.toPath()))); assertEquals("outro", new String(Files.readAllBytes(new File(p.tudo(), "Wii/gow.iso").toPath())));
        assertEquals("nenhum arquivo a mais nem a menos", antes.split("\n").length, tudo().split("\n").length); assertTrue(new File(p.jogos(Console.PS2), "ruim.chd").isFile()); assertTrue(new File(p.jogos(Console.SNES), ".oculto").isFile());
        // o que o app tinha guardado com o caminho antigo
        String a = p.jogos(Console.PS2).getPath(), b = p.tudo().getPath();
        assertEquals(b + "/gow.iso", Mudanca.novo(a + "/gow.iso", l)); assertEquals(a + "/gow.iso.bak", Mudanca.novo(a + "/gow.iso.bak", l)); assertEquals("[\"" + (b + "/gow.iso").replace("/", "\\/") + "\"]", Mudanca.novo("[\"" + (a + "/gow.iso").replace("/", "\\/") + "\"]", l)); assertEquals(b + "/gow.iso|1|2", Mudanca.novo(a + "/gow.iso|1|2", l)); assertNull(Mudanca.novo(null, l));
        // um diário pela metade não vale
        Files.write(d.toPath(), "mudanca\t1\n/a\t/b\n".getBytes()); assertNull(Mudanca.le(d));
    }
}
