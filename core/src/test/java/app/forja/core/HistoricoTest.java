// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class HistoricoTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static final String GOW = "ps2/SCUS-97481/cartao", ZELDA = "switch/01007EF00011E000/principal";
    private static final long T0 = 1_798_000_000_000L, MIN = 60_000;

    /** Um celular: a história dele e os saves dos jogos que estão nele */
    private final class Celular {
        final Historico h; final Historico.Aparelho a; final File jogos, dir; final Map<String, String> base = new HashMap<>();
        Celular(String nome, String id) throws IOException { dir = tmp.newFolder(id); h = new Historico(new File(dir, "Saves")); a = new Historico.Aparelho(nome, id); jogos = new File(dir, "jogos"); }
        File save(String item) { return new File(jogos, item); }
        void joga(String item, String texto, long hora) throws IOException {
            File f = new File(save(item), "main/progresso.sav");
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), texto.getBytes(StandardCharsets.UTF_8)); f.setLastModified(hora);
        }
        String le(String item) throws IOException { File f = new File(save(item), "main/progresso.sav"); return f.isFile() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : null; }
        void guarda(String item, long agora) throws IOException {
            Map<String, File> m = new HashMap<>();
            File f = new File(save(item), "main/progresso.sav");
            if (f.isFile()) m.put("main/progresso.sav", f);
            Historico.Registro r = h.guarda(item, "Jogo", null, m, base.get(item), a, 5 * MIN, "0.1.5", "jogo", agora);
            if (r != null) base.put(item, r.chave);
        }
        void entra(String item, long agora) throws IOException {
            guarda(item, agora);
            Historico.Registro r = h.entra(item, base.get(item), le(item) == null);
            if (r == null) return;
            apagaTudo(save(item));
            h.extrai(r, save(item));
            base.put(item, r.chave);
        }
        File zip(long agora) throws IOException { File z = new File(dir, Historico.nomeDoArquivo(new Date(agora))); h.escreve(z, a, agora, null); return z; }
    }
    static void apagaTudo(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) apagaTudo(f); d.delete(); }

    @Test public void deUmCelularParaOOutroEDeVolta() throws IOException {
        Celular s26 = new Celular("Galaxy S26 FE", "aaaa1111"), tab = new Celular("Galaxy Tab S9", "bbbb2222");
        s26.joga(GOW, "fase 1", T0); s26.joga(ZELDA, "torre 1", T0); s26.guarda(GOW, T0 + MIN); s26.guarda(ZELDA, T0 + MIN);
        tab.h.junta(s26.zip(T0 + MIN));
        tab.entra(GOW, T0 + 2 * MIN);
        assertEquals("fase 1", tab.le(GOW));
        assertNull("o Zelda não está no tablet, mas o save fica guardado", tab.le(ZELDA));
        assertEquals(1, tab.h.lista(ZELDA).size());
        // joga no tablet, com o relógio dele atrasado um dia: a história manda, não a hora
        tab.joga(GOW, "fase 2", T0 - 1440 * MIN); tab.guarda(GOW, T0 - 1439 * MIN);
        s26.h.junta(tab.zip(T0 + 5 * MIN)); s26.entra(GOW, T0 + 6 * MIN);
        assertEquals("fase 2", s26.le(GOW));
        assertEquals(2, s26.h.lista(GOW).size());
        // e o arquivo antigo do celular não desfaz nada
        assertEquals(0, s26.h.junta(s26.zip(T0 + 7 * MIN)).size());
        s26.entra(GOW, T0 + 8 * MIN);
        assertEquals("fase 2", s26.le(GOW));
    }

    @Test public void doisSavesSeparadosOMaisRecenteValeENenhumSePerde() throws IOException {
        Celular s26 = new Celular("S26", "aaaa1111"), tab = new Celular("Tab", "bbbb2222");
        s26.joga(GOW, "comum", T0); s26.guarda(GOW, T0); tab.h.junta(s26.zip(T0)); tab.entra(GOW, T0);
        s26.joga(GOW, "do celular", T0 + 10 * MIN); s26.guarda(GOW, T0 + 11 * MIN);
        tab.joga(GOW, "do tablet", T0 + 20 * MIN); tab.guarda(GOW, T0 + 21 * MIN);
        s26.h.junta(tab.zip(T0 + 21 * MIN)); tab.h.junta(s26.zip(T0 + 22 * MIN));
        s26.entra(GOW, T0 + 23 * MIN); tab.entra(GOW, T0 + 23 * MIN);
        assertEquals("do tablet", s26.le(GOW)); assertEquals("do tablet", tab.le(GOW));
        assertEquals(3, s26.h.lista(GOW).size()); assertEquals(3, tab.h.lista(GOW).size());
        // voltar ao do celular: ele vira o mais novo nos dois, e nada sai da lista
        Historico.Registro r = null;
        for (Historico.Registro x : s26.h.lista(GOW)) if (x.gravado == T0 + 10 * MIN) r = x;
        s26.h.volta(r, s26.base.get(GOW), s26.a, T0 + 30 * MIN);
        s26.entra(GOW, T0 + 31 * MIN);
        assertEquals("do celular", s26.le(GOW));
        tab.h.junta(s26.zip(T0 + 31 * MIN)); tab.entra(GOW, T0 + 32 * MIN);
        assertEquals("do celular", tab.le(GOW));
        assertEquals(4, tab.h.lista(GOW).size());
    }

    @Test public void semMudancaNaoCresceEConteudoIgualNaoRepete() throws IOException {
        Celular c = new Celular("S26", "aaaa1111");
        c.joga(GOW, "x".repeat(5000), T0);
        for (int i = 0; i < 5; i++) c.guarda(GOW, T0 + i * MIN);
        assertEquals(1, c.h.lista(GOW).size());
        c.joga(ZELDA, "x".repeat(5000), T0); c.guarda(ZELDA, T0);
        assertEquals(1, objetos(c));
        c.base.clear(); c.guarda(GOW, T0 + 9 * MIN);   // o app foi reinstalado
        assertEquals(1, c.h.lista(GOW).size());
    }
    private int objetos(Celular c) { int n = 0; File[] l = new File(c.h.raiz(), "objetos").listFiles(); if (l != null) for (File d : l) n += d.list().length; return n; }

    @Test public void reinstaladoVoltaOSaveMasApagadoNoJogoNaoVolta() throws IOException {
        Celular c = new Celular("S26", "aaaa1111");
        c.joga(GOW, "fase 1", T0); c.guarda(GOW, T0);
        apagaTudo(c.save(GOW)); c.entra(GOW, T0 + MIN);
        assertNull(c.le(GOW));
        c.base.clear(); c.entra(GOW, T0 + 2 * MIN);
        assertEquals("fase 1", c.le(GOW));
    }

    @Test public void apagarDaListaNaoVoltaDeUmArquivoAntigo() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        c.joga(GOW, "1", T0); c.guarda(GOW, T0); c.joga(GOW, "2", T0 + MIN); c.guarda(GOW, T0 + MIN); c.joga(GOW, "3", T0 + 2 * MIN); c.guarda(GOW, T0 + 2 * MIN);
        File z = c.zip(T0 + 3 * MIN);
        t.h.junta(z); t.entra(GOW, T0 + 3 * MIN);
        c.h.apaga(c.h.lista(GOW).get(1));
        assertEquals(2, objetos(c));
        assertEquals(0, c.h.junta(z).size());
        assertEquals(2, c.h.lista(GOW).size());
        assertEquals("3", texto(c, c.h.vale(GOW)));
        t.h.junta(c.zip(T0 + 4 * MIN));
        assertEquals(2, t.h.lista(GOW).size());
        // apagado o que está no jogo: o save do jogo não é tocado nem volta para a lista
        c.h.apaga(c.h.lista(GOW).get(0)); c.entra(GOW, T0 + 5 * MIN);
        assertEquals("3", c.le(GOW)); assertEquals(1, c.h.lista(GOW).size());
    }
    private String texto(Celular c, Historico.Registro r) throws IOException { File d = tmp.newFolder(); c.h.extrai(r, d); return new String(Files.readAllBytes(new File(d, "main/progresso.sav").toPath())); }

    @Test public void arquivoEstragadoOuDeOutraOrigemNaoMudaNada() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        c.joga(GOW, "fase 1", T0); c.guarda(GOW, T0);
        File z = c.zip(T0);
        byte[] b = Files.readAllBytes(z.toPath());
        File m = new File(tmp.getRoot(), "savesforja-meio.zip"); Files.write(m.toPath(), Arrays.copyOf(b, b.length * 2 / 3));
        recusa(t, m, "incompleto");
        File o = new File(tmp.getRoot(), "savesforja-outro.zip");
        try (ZipOutputStream x = new ZipOutputStream(new FileOutputStream(o))) { x.putNextEntry(new ZipEntry("../fora.txt")); x.write(1); x.closeEntry(); }
        recusa(t, o, "não é um arquivo de saves");
        // cada parte trocada: o índice, um registro, um objeto; e um objeto a menos
        for (String alvo : new String[] {"savesforja.txt", "registros/", "objetos/", "-objetos/"}) {
            File q = new File(tmp.getRoot(), "q.zip");
            boolean tira = alvo.startsWith("-"); String nome = tira ? alvo.substring(1) : alvo;
            try (ZipFile in = new ZipFile(z); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(q))) {
                for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) {
                    ZipEntry n = e.nextElement(); byte[] d = in.getInputStream(n).readAllBytes();
                    if (n.getName().startsWith(nome)) { if (tira) continue; d[d.length / 2] ^= 1; }
                    out.putNextEntry(new ZipEntry(n.getName())); out.write(d); out.closeEntry();
                }
            }
            recusa(t, q, "");
        }
        String[] resto = t.h.raiz().list();
        assertTrue(resto == null || Arrays.stream(resto).noneMatch(x -> x.endsWith(".parte")));
        assertEquals(1, t.h.junta(z).size());
    }
    private void recusa(Celular t, File z, String motivo) {
        try { t.h.junta(z); fail(z.getName()); } catch (IOException e) { assertTrue(e.getMessage(), e.getMessage().contains(motivo)); }
        assertEquals(0, t.h.itens().size());
    }

    @Test public void achaPeloConteudoTambemDescompactadoEComNumeroNoNome() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        c.joga(GOW, "fase 1", T0); c.guarda(GOW, T0);
        File z = c.zip(T0), d = tmp.newFolder("Download");
        Files.copy(z.toPath(), new File(d, "savesforja-2026-12-28_14-47 (1).zip").toPath());
        Files.write(new File(d, "savesforja-falso.zip").toPath(), new byte[] {1, 2, 3});
        File p = new File(d, "savesforja-2026-12-28_14-47");
        try (ZipFile in = new ZipFile(z)) { for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) { ZipEntry n = e.nextElement(); File f = new File(p, n.getName()); f.getParentFile().mkdirs(); Files.copy(in.getInputStream(n), f.toPath()); } }
        assertEquals(2, Historico.procura(d).size());
        assertEquals(1, t.h.junta(p).size());
        assertTrue(z.getName().matches("savesforja-\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d\\.zip"));
    }

    @Test public void caminhosForaDaPastaSaoRecusados() {
        for (String s : new String[] {"../a", "/a", "a/../b", "a\\b", "C:x", "", "a//b"}) try { Historico.caminho(s); fail(s); } catch (IOException e) { /* certo */ }
        for (String s : new String[] {"ps2/../cartao", "xbox/A/b", "ps2/SCUS-97481", "ps2/a/b/c"}) try { Historico.item(s); fail(s); } catch (IOException e) { /* certo */ }
    }

    @Test public void todoConsoleTemSaveGuardado() throws IOException {
        for (Pastas.Console c : Pastas.Console.values()) Historico.item(c.name().toLowerCase(java.util.Locale.ROOT) + "/ABCD12345/save");
    }

    @Test public void soOEstadoMaisNovoNoArquivo() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        String e = "ps2/SCUS-97481/estado-01";
        for (int i = 0; i < 3; i++) { c.joga(e, "e" + i, T0 + i * MIN); c.guarda(e, T0 + i * MIN); c.joga(GOW, "c" + i, T0 + i * MIN); c.guarda(GOW, T0 + i * MIN); }
        File z = new File(c.dir, "savesforja-x.zip");
        assertEquals(4, c.h.escreve(z, c.a, T0, (r, ultimo) -> ultimo || !r.parte().startsWith("estado")));
        t.h.junta(z); t.entra(e, T0 + 9 * MIN);
        assertEquals("e2", t.le(e)); assertEquals(3, t.h.lista(GOW).size());
    }

    /** Um cartão de 8 MB formatado, com n saves na raiz, com ou sem a correção de erros */
    private File cartao(int n, boolean ecc) throws IOException {
        int passo = ecc ? 528 : 512;
        byte[] b = new byte[16384 * passo];
        System.arraycopy("Sony PS2 Memory Card Format 1.2.0.0".getBytes(), 0, b, 0, 35);
        b[0x29] = 2; b[0x2A] = 2; b[0x31] = 0x20; b[0x34] = 0x29;
        int o = 0x29 * 2 * passo;
        b[o] = 0x27; b[o + 1] = (byte) 0x84; b[o + 4] = (byte) (2 + n); b[o + 0x40] = '.';
        File f = tmp.newFile(); Files.write(f.toPath(), b); return f;
    }
    @Test public void cartaoEmBrancoNaoEhSave() throws IOException {
        for (boolean ecc : new boolean[] {true, false}) { assertTrue(CartaoPs2.vazio(cartao(0, ecc))); assertFalse(CartaoPs2.vazio(cartao(1, ecc))); }
        File f = tmp.newFile(); assertTrue(CartaoPs2.vazio(f));
        byte[] b = new byte[8650752]; Arrays.fill(b, (byte) 0xFF); Files.write(f.toPath(), b); assertTrue(CartaoPs2.vazio(f));
        b[5000] = 7; Files.write(f.toPath(), b); assertFalse(CartaoPs2.vazio(f));
    }
}
