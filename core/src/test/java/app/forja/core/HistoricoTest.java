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

    /** No 0.1.24, trocar a pasta de saves do cartão pela do aparelho punha um save velho na frente do mais novo */
    @Test public void oVelhoQuePassouNaFrenteDaLugarAoMaisNovo() throws IOException {
        Celular c = new Celular("Tab", "bbbb2222");
        c.joga(ZELDA, "do cartão", T0 + 100 * MIN); c.guarda(ZELDA, T0 + 101 * MIN); String novo = c.base.get(ZELDA);
        assertNull(c.h.cobriu(ZELDA, novo));
        c.joga(ZELDA, "velho", T0); c.guarda(ZELDA, T0 + 200 * MIN);   // o cartão saiu, e o jogo passou a ser o de antes
        assertEquals("velho", texto(c, c.h.vale(ZELDA)));
        Historico.Registro r = c.h.cobriu(ZELDA, c.base.get(ZELDA));
        assertEquals(novo, r.chave);
        c.h.volta(r, c.base.get(ZELDA), c.a, T0 + 201 * MIN); c.entra(ZELDA, T0 + 202 * MIN);
        assertEquals("do cartão", c.le(ZELDA)); assertNull("uma vez só", c.h.cobriu(ZELDA, c.base.get(ZELDA)));
        // jogar de verdade depois disso não é passar na frente
        c.joga(ZELDA, "adiante", T0 + 300 * MIN); c.guarda(ZELDA, T0 + 301 * MIN); assertNull(c.h.cobriu(ZELDA, c.base.get(ZELDA)));
    }

    /** Sem a marca de com que save o jogo estava, o mais novo do histórico vale, e o que estava parado fica guardado */
    @Test public void trocarDeLugarPoeOMaisNovo() throws IOException {
        Celular c = new Celular("Tab", "bbbb2222");
        c.joga(ZELDA, "do cartão", T0 + 100 * MIN); c.guarda(ZELDA, T0 + 101 * MIN); String la = c.base.get(ZELDA);
        c.base.clear(); c.joga(ZELDA, "velho", T0); c.entra(ZELDA, T0 + 200 * MIN);
        assertEquals("do cartão", c.le(ZELDA)); assertEquals(2, c.h.lista(ZELDA).size());
        assertTrue(c.h.continua(ZELDA, c.base.get(ZELDA), la));
    }

    /** A pasta Saves do cartão que voltou: só o que falta entra, o que a pessoa apagou aqui não volta, e a pasta fica como estava */
    @Test public void somaAPastaDoOutroLugar() throws IOException {
        Celular c = new Celular("Tab", "bbbb2222"), k = new Celular("Cartão", "cccc3333");
        c.joga(GOW, "fase 1", T0); c.guarda(GOW, T0); k.h.somaDe(c.h.raiz());
        k.joga(GOW, "fase 2", T0 + 50 * MIN); k.base.putAll(c.base); k.guarda(GOW, T0 + 51 * MIN); k.joga(ZELDA, "torre", T0); k.guarda(ZELDA, T0);
        int antes = saves(k);
        assertEquals(2, c.h.somaDe(k.h.raiz())); assertEquals(0, c.h.somaDe(k.h.raiz())); assertEquals(antes, saves(k));
        c.entra(GOW, T0 + 60 * MIN); assertEquals("fase 2", c.le(GOW));
        c.h.apaga(c.h.lista(ZELDA).get(0)); assertEquals(0, c.h.somaDe(k.h.raiz()));
        assertEquals(0, c.h.somaDe(new File(k.h.raiz(), "nada")));
    }

    @Test public void semMudancaNaoCresceEConteudoIgualNaoRepete() throws IOException {
        Celular c = new Celular("S26", "aaaa1111");
        c.joga(GOW, "x".repeat(5000), T0);
        for (int i = 0; i < 5; i++) c.guarda(GOW, T0 + i * MIN);
        assertEquals(1, c.h.lista(GOW).size());
        c.joga(ZELDA, "x".repeat(5000), T0); c.guarda(ZELDA, T0);
        assertEquals(2, saves(c));
        c.base.clear(); c.guarda(GOW, T0 + 9 * MIN);   // o app foi reinstalado
        assertEquals(1, c.h.lista(GOW).size());
    }
    private int saves(Celular c) throws IOException { try (java.util.stream.Stream<Path> w = Files.walk(c.h.raiz().toPath())) { return (int) w.filter(x -> x.toString().endsWith(Historico.FIM)).count(); } }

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
        assertEquals(2, saves(c));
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

    // ---- A pasta Saves copiada de um aparelho para o outro ----

    /** Copia uma pasta por cima da outra, como um cabo ou um gerenciador de arquivos: troca os de mesmo nome, e a data de tudo passa a ser a de agora */
    private void copia(File de, File para) throws IOException {
        File[] l = de.listFiles();
        para.mkdirs();
        if (l != null) for (File f : l) if (f.isDirectory()) copia(f, new File(para, f.getName())); else { File x = new File(para, f.getName()); Files.copy(f.toPath(), x.toPath(), StandardCopyOption.REPLACE_EXISTING); x.setLastModified(1_900_000_000_000L); }
    }
    private void chega(Celular de, Celular para) throws IOException { copia(de.h.raiz(), para.h.raiz()); para.h.arruma(); }

    @Test public void aPastaCopiadaBasta() throws IOException {
        Celular s26 = new Celular("Galaxy S26 FE", "aaaa1111"), tab = new Celular("Galaxy Tab S9", "bbbb2222");
        String[] jogos = {GOW, ZELDA, "snes/A1B2C3D4/cartucho", "n64/NSME/cartucho", "n64/NSME/estado ponto.autosave", "wiiu/000500001010EC00/save", "gamecube/GALE01/save", "wii/RMCE01/save"};
        for (String j : jogos) { s26.joga(j, "1 " + j, T0); s26.guarda(j, T0 + MIN); }
        chega(s26, tab);
        for (String j : jogos) { tab.entra(j, T0 + 2 * MIN); assertEquals("1 " + j, tab.le(j)); }
        // joga nos dois sem copiar no meio: copiar por cima não perde nenhum, e vale o último
        for (String j : jogos) { s26.joga(j, "2 " + j, T0 + 10 * MIN); s26.guarda(j, T0 + 11 * MIN); tab.joga(j, "3 " + j, T0 + 20 * MIN); tab.guarda(j, T0 + 21 * MIN); }
        chega(tab, s26); chega(s26, tab);
        for (String j : jogos) {
            s26.entra(j, T0 + 30 * MIN); tab.entra(j, T0 + 30 * MIN);
            assertEquals("3 " + j, s26.le(j)); assertEquals("3 " + j, tab.le(j));
            assertEquals(3, s26.h.lista(j).size()); assertEquals(3, tab.h.lista(j).size());
            assertEquals(0, tab.h.duvida(j, T0 + 30 * MIN).size());
        }
        // copiar outra vez não cria nada
        int n = saves(tab); chega(s26, tab); assertEquals(n, saves(tab));
        // três aparelhos: o do meio leva o que recebeu
        Celular outro = new Celular("Antigo", "cccc3333");
        chega(tab, outro); outro.entra(GOW, T0 + 31 * MIN); assertEquals("3 " + GOW, outro.le(GOW));
    }

    @Test public void umaPastaPorJogoComNomeDataEHora() throws IOException {
        Celular c = new Celular("Galaxy Tab S9", "bbbb2222");
        Historico.Aparelho a = new Historico.Aparelho("Galaxy Tab S9", "bbbb2222", true, -180);
        File f = tmp.newFile(); Files.write(f.toPath(), "x".getBytes()); f.setLastModified(T0);
        c.h.guarda(GOW, "God of War II: \"teste\"", null, Collections.singletonMap("m", f), null, a, 0, "", "jogo", T0);
        c.h.guarda("ps2/SCUS-97481/estado (2F123FD8).autosave", "God of War II", null, Collections.singletonMap("m", f), null, a, 0, "", "jogo", T0);
        String[] d = c.h.raiz().list();
        assertEquals(Arrays.toString(d), 1, d.length);
        assertEquals("God of War II teste (PS2) [SCUS-97481]", d[0]);
        String[] l = new File(c.h.raiz(), d[0]).list(); Arrays.sort(l);
        assertTrue(l[0], l[0].matches("2026-12-23 01h26m40, cartão, Galaxy Tab S9 \\([0-9a-f]{12} bbbb2222\\)\\.forjasave"));
        assertTrue(l[1], l[1].contains(", ponto, "));
        // o nome da pasta e o do arquivo podem mudar: o que vale é o que está dentro
        assertTrue(new File(c.h.raiz(), d[0]).renameTo(new File(c.h.raiz(), "qualquer nome")));
        new File(c.h.raiz(), "qualquer nome/" + l[0]).renameTo(new File(c.h.raiz(), "solto.forjasave (1)"));
        c.h.arruma();
        assertEquals(1, c.h.lista(GOW).size()); assertEquals(1, c.h.raiz().list().length);
    }

    @Test public void copiaPelaMetadeNaoVale() throws IOException {
        Celular s26 = new Celular("S26", "aaaa1111"), tab = new Celular("Tab", "bbbb2222");
        tab.joga(GOW, "do tablet", T0); tab.guarda(GOW, T0);
        s26.joga(GOW, "x".repeat(200_000) + new Random(1).nextLong(), T0 + 60 * MIN); s26.guarda(GOW, T0 + 61 * MIN);
        File f = Files.walk(s26.h.raiz().toPath()).filter(x -> x.toString().endsWith(Historico.FIM)).findFirst().get().toFile(), d = new File(tab.h.raiz(), "Jogo (PS2) [SCUS-97481]/" + f.getName());
        byte[] b = Files.readAllBytes(f.toPath());
        // cortado, e do tamanho certo com um pedaço que ainda não chegou
        Files.write(d.toPath(), Arrays.copyOf(b, b.length / 2)); tab.h.arruma(); tab.entra(GOW, T0 + 70 * MIN);
        assertEquals("do tablet", tab.le(GOW)); assertEquals(1, tab.h.semValor().size());
        byte[] z = b.clone(); int o = new String(b, StandardCharsets.ISO_8859_1).lastIndexOf("objetos/", b.length / 2 + 200); if (o < 0) o = b.length / 2; Arrays.fill(z, o + 90, Math.min(o + 130, b.length - 300), (byte) 0);
        Files.write(d.toPath(), z); d.setLastModified(T0 + 71 * MIN); tab.h.arruma(); tab.entra(GOW, T0 + 72 * MIN);
        assertEquals("do tablet", tab.le(GOW));
        assertEquals(0, tab.h.duvida(GOW, T0 + 72 * MIN).size());
        // chegou inteiro
        Files.write(d.toPath(), b); d.setLastModified(T0 + 73 * MIN); tab.h.arruma(); tab.entra(GOW, T0 + 74 * MIN);
        assertEquals(s26.le(GOW), tab.le(GOW));
    }

    @Test public void aCopiaQueEstragouOSaveDaquiNaoCortaAHistoria() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        c.joga(GOW, "1", T0); c.guarda(GOW, T0); chega(c, t);
        File f = Files.walk(c.h.raiz().toPath()).filter(x -> x.toString().endsWith(Historico.FIM)).findFirst().get().toFile();
        Files.write(f.toPath(), new byte[9]); c.h.arruma();
        // o relógio andou para trás: a ligação com o save estragado é que diz que este veio depois
        c.joga(GOW, "2", T0 - 90 * MIN); c.guarda(GOW, T0 - 89 * MIN);
        chega(c, t); assertEquals("2", texto(t, t.h.vale(GOW)));
    }

    private void guardaCom(Celular c, String item, String texto, long hora, Boolean certo) throws IOException {
        c.joga(item, texto, hora);
        Historico.Registro r = c.h.guarda(item, "Jogo", null, Collections.singletonMap("main/progresso.sav", new File(c.save(item), "main/progresso.sav")), c.base.get(item), new Historico.Aparelho(c.a.nome, c.a.id, certo, 0), 0, "", "jogo", hora);
        c.base.put(item, r.chave);
    }
    @Test public void relogioErradoPergunta() throws IOException {
        for (int caso = 0; caso < 4; caso++) {
            Celular s26 = new Celular("S26", "aaaa111" + caso), tab = new Celular("Tab", "bbbb222" + caso);
            guardaCom(s26, GOW, "comum", T0, true); chega(s26, tab); tab.entra(GOW, T0);
            // 0: relógio sem hora automática; 1: perto demais; 2: no futuro; 3: dá para saber
            guardaCom(s26, GOW, "s26", T0 + 60 * MIN, caso != 0);
            long ht = caso == 1 ? T0 + 61 * MIN : caso == 2 ? T0 + 900 * MIN : T0 + 30 * MIN;
            guardaCom(tab, GOW, "tab", ht, true);
            chega(tab, s26); chega(s26, tab);
            long agora = T0 + 70 * MIN;
            List<Historico.Registro> d = s26.h.duvida(GOW, agora);
            if (caso == 3) { assertEquals(0, d.size()); assertEquals("s26", texto(tab, tab.h.vale(GOW))); continue; }
            assertEquals("caso " + caso, 2, d.size()); assertEquals(2, tab.h.duvida(GOW, agora).size());
            // a pessoa escolhe o do tablet, no celular: vale nos dois, sem perguntar de novo, e os dois continuam na lista
            Historico.Registro r = d.get(0).aparelhoId.startsWith("bbbb") ? d.get(0) : d.get(1);
            s26.h.volta(r, s26.base.get(GOW), s26.a, agora);
            chega(s26, tab);
            assertEquals(0, s26.h.duvida(GOW, agora).size()); assertEquals(0, tab.h.duvida(GOW, agora).size());
            assertEquals("tab", texto(tab, tab.h.vale(GOW))); assertEquals("tab", texto(s26, s26.h.vale(GOW)));
            assertEquals(4, tab.h.lista(GOW).size());
        }
    }

    @Test public void apagadoNaoVoltaDaPastaCopiada() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        for (int i = 0; i < 3; i++) { c.joga(GOW, "" + i, T0 + i * MIN); c.guarda(GOW, T0 + i * MIN); }
        chega(c, t);
        c.h.apaga(c.h.lista(GOW).get(1));
        chega(t, c); assertEquals(2, c.h.lista(GOW).size()); assertEquals(2, saves(c));
        chega(c, t); assertEquals(2, t.h.lista(GOW).size()); assertEquals("2", texto(t, t.h.vale(GOW)));
    }

    @Test public void duasPastasDoMesmoJogoViramUma() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        File f = tmp.newFile(); Files.write(f.toPath(), "a".getBytes()); f.setLastModified(T0);
        c.h.guarda(GOW, "Zeta", null, Collections.singletonMap("m", f), null, c.a, 0, "", "jogo", T0);
        Files.write(f.toPath(), "b".getBytes()); f.setLastModified(T0 + 9 * MIN);
        t.h.guarda(GOW, "Alfa", null, Collections.singletonMap("m", f), null, t.a, 0, "", "jogo", T0 + 9 * MIN);
        chega(c, t); chega(t, c);
        for (Celular x : new Celular[] {c, t}) { assertArrayEquals(new String[] {"Alfa (PS2) [SCUS-97481]"}, x.h.raiz().list()); assertEquals(2, x.h.lista(GOW).size()); }
    }

    @Test public void aPastaSoComOCodigoGanhaONomeDoJogo() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), t = new Celular("Tab", "bbbb2222");
        File f = tmp.newFile(); Files.write(f.toPath(), "a".getBytes()); f.setLastModified(T0);
        c.h.guarda(GOW, "SCUS-97481", null, Collections.singletonMap("main/progresso.sav", f), null, c.a, 0, "", "jogo", T0);
        assertArrayEquals(new String[] {"SCUS-97481 (PS2) [SCUS-97481]"}, c.h.raiz().list());
        // sem saber o nome, fica como está
        assertEquals(0, c.h.nomeia(s -> null)); assertEquals(0, c.h.nomeia(s -> s));
        // o outro aparelho já tem a pasta com o nome, que vem depois em ordem de nome: é ela que fica, nos dois
        Files.write(f.toPath(), "b".getBytes()); f.setLastModified(T0 + 9 * MIN);
        t.h.guarda(GOW, "Zeta: o jogo", null, Collections.singletonMap("main/progresso.sav", f), null, t.a, 0, "", "jogo", T0 + 9 * MIN);
        chega(c, t);
        assertArrayEquals(new String[] {"Zeta o jogo (PS2) [SCUS-97481]"}, t.h.raiz().list()); assertEquals(2, t.h.lista(GOW).size());
        assertEquals(1, c.h.nomeia(s -> s.equals("SCUS-97481") ? "Zeta: o jogo" : null)); assertEquals(0, c.h.nomeia(s -> "Zeta: o jogo"));
        chega(t, c);
        assertArrayEquals(new String[] {"Zeta o jogo (PS2) [SCUS-97481]"}, c.h.raiz().list()); assertEquals(2, c.h.lista(GOW).size());
        assertEquals("b", texto(c, c.h.vale(GOW)));
    }

    /** Forja/Saves como o 0.1.8 a deixou */
    private void velho(File saves, File zip) throws IOException {
        try (ZipFile in = new ZipFile(zip)) { for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) { ZipEntry n = e.nextElement(); if (n.getName().equals(Historico.INDICE)) continue; File f = new File(saves, n.getName()); f.getParentFile().mkdirs(); Files.copy(in.getInputStream(n), f.toPath(), StandardCopyOption.REPLACE_EXISTING); } }
    }
    @Test public void aPastaDo018VemInteiraEFicaACopia() throws IOException {
        Celular c = new Celular("S26", "aaaa1111"), n = new Celular("S26", "aaaa1112");
        for (int i = 0; i < 4; i++) { c.joga(GOW, "" + i, T0 + i * MIN); c.guarda(GOW, T0 + i * MIN); c.joga(ZELDA, "z" + i, T0 + i * MIN); c.guarda(ZELDA, T0 + i * MIN); }
        c.h.apaga(c.h.lista(GOW).get(2));
        File z = c.zip(T0 + 9 * MIN), copia = new File(n.dir, "copia");
        velho(n.h.raiz(), z);
        n.base.putAll(c.base); n.joga(GOW, "3", T0 + 3 * MIN);
        assertEquals(7, n.h.converte(copia));
        assertEquals(3, n.h.lista(GOW).size()); assertEquals(4, n.h.lista(ZELDA).size());
        n.entra(GOW, T0 + 10 * MIN); assertEquals("nada mudou", 3, n.h.lista(GOW).size());
        assertEquals(new HashSet<>(Arrays.asList("registros", "objetos", "apagados.txt")), new HashSet<>(Arrays.asList(copia.list())));
        assertFalse(new File(n.h.raiz(), "registros").exists());
        assertEquals(0, n.h.converte(copia));
        // a pasta de um aparelho que ainda está no 0.1.8, copiada por cima: entra só o que falta, e a cópia soma
        c.joga(GOW, "4", T0 + 20 * MIN); c.guarda(GOW, T0 + 20 * MIN);
        velho(n.h.raiz(), c.zip(T0 + 21 * MIN));
        assertEquals(1, n.h.converte(copia)); assertEquals("4", texto(n, n.h.vale(GOW)));
        // fechou no meio: um registro já passou, o resto continua
        Celular m = new Celular("S26", "aaaa1113");
        velho(m.h.raiz(), z); m.h.converte(new File(m.dir, "x")); velho(m.h.raiz(), z);
        assertEquals(0, m.h.converte(new File(m.dir, "x"))); assertEquals(7, m.h.lista(GOW).size() + m.h.lista(ZELDA).size());
    }

    @Test public void oArquivoDoDriveQuePerdeuUmAparelho() throws IOException {
        Celular a = new Celular("A", "aaaa1111"), b = new Celular("B", "bbbb2222");
        a.joga(GOW, "a", T0); a.guarda(GOW, T0); b.joga(ZELDA, "b", T0); b.guarda(ZELDA, T0);
        File z = b.zip(T0);
        assertTrue("o de B entrou por cima do de A", a.h.falta(z, (r, u) -> true));
        a.h.junta(z); assertFalse(a.h.falta(a.zip(T0 + MIN), (r, u) -> true));
        // um save sozinho também se abre como arquivo de saves
        File f = Files.walk(b.h.raiz().toPath()).filter(x -> x.toString().endsWith(Historico.FIM)).findFirst().get().toFile();
        Celular c = new Celular("C", "cccc3333"); assertTrue(Historico.parece(f)); assertEquals(1, c.h.junta(f).size());
    }

    @Test public void todoConsoleTemSaveGuardado() throws IOException {
        for (Pastas.Console c : Pastas.Console.values()) Historico.item(c.name().toLowerCase(Locale.ROOT) + "/ABCD12345/save");
    }
}
