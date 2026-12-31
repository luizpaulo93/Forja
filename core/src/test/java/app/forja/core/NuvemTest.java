// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

/** Três aparelhos e um Drive de mentira, que responde como o de verdade (nomes, páginas, permissão vencida, conta ocupada, queda no meio) */
public class NuvemTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static final String GOW = "ps2/SCUS-97481/cartao", PONTO = "ps2/SCUS-97481/estado (2F123FD8).autosave", MARIO = "snes/0011AABB/cartucho", ZELDA = "switch/01007EF00011E000/principal";
    private static final long T0 = 1_798_000_000_000L, MIN = 60_000;

    private static final class Item { String nome; byte[] b; Item(String n, byte[] b) { nome = n; this.b = b; } }
    private final Map<String, Item> drive = new LinkedHashMap<>();
    private final List<String> pedidos = new ArrayList<>();
    private HttpServer servidor; private String base, vale = "passe-1"; private int id, ocupada, cortar = -1; private boolean cheio;

    @Before public void liga() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        servidor.createContext("/", this::atende);
        servidor.start();
    }
    @After public void desliga() { servidor.stop(0); }

    private synchronized void atende(HttpExchange x) throws IOException {
        String m = x.getRequestMethod(), p = x.getRequestURI().getPath(), q = String.valueOf(x.getRequestURI().getQuery());
        byte[] corpo = x.getRequestBody().readAllBytes();
        pedidos.add(m + " " + p);
        if (!("Bearer " + vale).equals(x.getRequestHeaders().getFirst("Authorization"))) { manda(x, 401, "{\"error\":{\"code\":401}}"); return; }
        if (ocupada > 0) { ocupada--; manda(x, 503, ""); return; }
        if (m.equals("GET") && p.equals("/drive/v3/files")) {
            assertTrue(q, q.contains("spaces=appDataFolder"));
            Matcher g = Pattern.compile("pageToken=(\\d+)").matcher(q);
            int de = g.find() ? Integer.parseInt(g.group(1)) : 0, i = 0;
            StringBuilder s = new StringBuilder("{\n  \"files\": [");
            for (Map.Entry<String, Item> e : drive.entrySet()) { if (i >= de && i < de + 2) s.append(i > de ? "," : "").append("\n {\"id\": \"" + e.getKey() + "\", \"name\": \"" + e.getValue().nome + "\", \"size\": \"" + e.getValue().b.length + "\"}"); i++; }
            manda(x, 200, s + "]" + (de + 2 < i ? ", \"nextPageToken\": \"" + (de + 2) + "\"" : "") + "}");
        } else if (m.equals("GET") && p.equals("/drive/v3/about")) manda(x, 200, "{\"user\":{\"emailAddress\":\"pessoa\\u0040exemplo.com\"}}");
        else if (m.equals("GET")) {
            Item i = drive.get(p.substring(p.lastIndexOf('/') + 1));
            if (i == null) { manda(x, 404, "{}"); return; }
            if (cortar-- == 0) { x.sendResponseHeaders(200, i.b.length); x.getResponseBody().write(i.b, 0, i.b.length / 2); x.getResponseBody().flush(); x.close(); return; }
            x.sendResponseHeaders(200, i.b.length); x.getResponseBody().write(i.b); x.close();
        } else if (m.equals("DELETE")) { manda(x, drive.remove(p.substring(p.lastIndexOf('/') + 1)) == null ? 404 : 204, ""); }
        else if (m.equals("PUT")) { drive.get(p.substring(p.lastIndexOf('/') + 1)).b = corpo; manda(x, 200, "{\"id\":\"x\"}"); }
        else {
            if (cheio) { manda(x, 403, "{\"error\":{\"errors\":[{\"reason\":\"storageQuotaExceeded\"}]}}"); return; }
            String t = new String(corpo, StandardCharsets.ISO_8859_1);
            Matcher g = Pattern.compile("\\{\"name\":\"([^\"]+)\",\"parents\":\\[\"appDataFolder\"\\]\\}").matcher(t);
            assertTrue(t.substring(0, Math.min(300, t.length())), g.find());
            String k = "id_" + ++id; byte[] b = new byte[0];
            if (q.contains("uploadType=multipart")) { int a = t.indexOf("octet-stream\r\n\r\n") + 16, f = t.lastIndexOf("\r\n--forja"); b = Arrays.copyOfRange(corpo, a, f); }
            drive.put(k, new Item(g.group(1), b));
            if (q.contains("uploadType=resumable")) x.getResponseHeaders().add("Location", base + "/upload/sessao/" + k);
            manda(x, 200, "{\"id\":\"" + k + "\"}");
        }
    }
    private static void manda(HttpExchange x, int c, String s) throws IOException { byte[] b = s.getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(c, b.length == 0 ? -1 : b.length); if (b.length > 0) x.getResponseBody().write(b); x.close(); }

    private final class Celular {
        final Historico h; final Historico.Aparelho a; final File dir; final Map<String, String> base_ = new HashMap<>(); String passe = "passe-1"; int novos;
        final Nuvem n = new Nuvem(base, novo -> { if (novo) { novos++; passe = vale; } return passe; });
        Celular(String nome, String id) throws IOException { dir = tmp.newFolder(id); h = new Historico(new File(dir, "Saves")); a = new Historico.Aparelho(nome, id, true, -180); n.espera = 1; }
        void salva(String item, byte[] b, long hora) throws IOException {
            File f = new File(dir, "save.bin"); Files.write(f.toPath(), b); f.setLastModified(hora);
            base_.put(item, h.guarda(item, "Jogo de " + item.split("/")[0], null, Collections.singletonMap("save.bin", f), base_.get(item), a, 0, "1", "jogo", hora).chave);
        }
        Nuvem.Feito sincroniza() throws IOException { h.rele(); return n.sincroniza(h, dir, (r, ultimo) -> ultimo || !r.item.contains("/estado "), null); }
        String le(String item) throws IOException {
            Historico.Registro r = h.entra(item, base_.get(item), base_.get(item) == null);
            if (r != null) base_.put(item, r.chave); else r = h.acha(item, base_.get(item));
            File d = new File(dir, "fora"); HistoricoTest.apagaTudo(d); d.mkdirs(); h.extrai(r, d);
            return new String(Files.readAllBytes(new File(d, "save.bin").toPath()), StandardCharsets.UTF_8);
        }
    }
    private static byte[] t(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private long quantos(String antes) { return drive.values().stream().filter(i -> i.nome.startsWith(antes)).count(); }

    @Test public void tresAparelhosFicamIguaisENinguemPerdeNada() throws IOException {
        Celular s26 = new Celular("Galaxy S26 FE", "aaaa1111"), tab = new Celular("Galaxy Tab S9", "bbbb2222"), outro = new Celular("Outro", "cccc3333");
        s26.salva(GOW, t("fase 1"), T0); s26.salva(MARIO, t("mundo 1"), T0 + 1); outro.salva(ZELDA, t("torre"), T0 + 2);
        assertEquals(2, s26.sincroniza().mandados);
        Nuvem.Feito f = outro.sincroniza(); assertEquals(2, f.novos.size()); assertEquals(1, f.mandados);
        assertEquals(3, tab.sincroniza().novos.size());
        assertEquals("fase 1", tab.le(GOW)); assertEquals("torre", tab.le(ZELDA));
        tab.salva(GOW, t("fase 2"), T0 + MIN); assertEquals(1, tab.sincroniza().mandados);
        s26.sincroniza(); assertEquals("fase 2", s26.le(GOW)); assertEquals("mundo 1", s26.le(MARIO)); assertEquals("torre", s26.le(ZELDA));
        assertEquals(2, s26.h.lista(GOW).size());
        // sem nada novo, só a lista é pedida
        pedidos.clear(); s26.sincroniza(); for (String p : pedidos) assertEquals("GET /drive/v3/files", p);
        assertEquals("pessoa@exemplo.com", s26.n.dono());
    }

    @Test public void apagarNumSaiDosOutrosEDoDrive() throws IOException {
        Celular a = new Celular("A", "aaaa1111"), b = new Celular("B", "bbbb2222");
        a.salva(GOW, t("um"), T0); a.salva(GOW, t("dois"), T0 + MIN); a.sincroniza(); b.sincroniza();
        b.h.apaga(b.h.lista(GOW).get(1)); b.sincroniza();
        assertEquals(1, quantos("s|")); assertEquals(1, quantos("d|"));
        assertEquals(1, a.sincroniza().apagados); assertEquals(1, a.h.lista(GOW).size()); assertEquals("dois", a.le(GOW));
        a.sincroniza(); b.sincroniza(); assertEquals(1, quantos("s|")); assertEquals(1, quantos("d|"));
    }

    @Test public void pontoExatoGrandeSoOUltimoFicaLa() throws IOException {
        Celular a = new Celular("A", "aaaa1111"), b = new Celular("B", "bbbb2222");
        byte[] g = new byte[6 << 20], g2 = new byte[5 << 20]; new Random(1).nextBytes(g); new Random(2).nextBytes(g2);
        a.salva(PONTO, g, T0); a.sincroniza(); b.sincroniza();
        assertEquals(1, b.h.lista(PONTO).size());
        a.salva(PONTO, g2, T0 + MIN); a.sincroniza(); assertEquals(1, quantos("s|"));
        b.sincroniza(); assertEquals(2, b.h.lista(PONTO).size()); assertEquals(1, quantos("s|"));
    }

    @Test public void permissaoVencidaContaOcupadaEQueda() throws IOException {
        Celular a = new Celular("A", "aaaa1111"), b = new Celular("B", "bbbb2222");
        vale = "passe-2"; ocupada = 0;
        a.salva(GOW, t("um"), T0); a.salva(MARIO, t("m"), T0 + 1); a.sincroniza(); assertEquals(1, a.novos);
        ocupada = 2; cortar = 1; b.passe = vale;
        try { b.sincroniza(); fail("caiu no meio"); } catch (IOException e) { /* o primeiro ficou, o segundo vem depois */ }
        assertEquals(1, b.h.itens().size());
        assertEquals(1, b.sincroniza().novos.size()); assertEquals("um", b.le(GOW));
        String[] sobra = b.dir.list((d, n) -> n.startsWith("nuvem")); assertEquals(0, sobra.length);
        cheio = true; b.salva(GOW, t("dois"), T0 + MIN);
        try { b.sincroniza(); fail("cheio"); } catch (Nuvem.Parada e) { assertTrue(e.getMessage().contains("sem espaço")); }
        assertEquals("dois", b.le(GOW));
    }

    @Test public void oQueNaoEDoAppFicaQuietoEORepetidoSai() throws IOException {
        Celular a = new Celular("A", "aaaa1111"), b = new Celular("B", "bbbb2222");
        a.salva(GOW, t("um"), T0); a.sincroniza();
        Item i = drive.values().iterator().next();
        drive.put("copia", new Item(i.nome, i.b)); drive.put("estranho", new Item("s|../../x|y", t("x"))); drive.put("falso", new Item("s|" + MARIO + "|" + i.nome.split("\\|")[2], t("não é um save")));
        assertNotNull(b.sincroniza().erro);
        assertEquals("um", b.le(GOW)); assertEquals(Collections.singletonList(GOW), b.h.itens());
        assertFalse(drive.containsKey("copia")); assertTrue(drive.containsKey("estranho")); assertTrue(drive.containsKey("falso"));
    }
}
