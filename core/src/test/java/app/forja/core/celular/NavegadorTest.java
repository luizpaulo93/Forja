// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

public class NavegadorTest {
    private final Map<String, byte[]> chaves = new HashMap<>();
    private final List<String> perguntas = new CopyOnWriteArrayList<>();
    private boolean abreMais; private volatile boolean pediuLugar;
    private Celulares jogo; private Navegador n; private File arquivo;
    private static final String EU = "00112233445566778899aabbccddeeff", OUTRO = "ffeeddccbbaa99887766554433221100";

    private final Celulares.Dono dono = new Celulares.Dono() {
        @Override public byte[] chave(String q) { return chaves.get(q); }
        @Override public void guarda(String q, String nome, byte[] c) { chaves.put(q, c); }
        @Override public void pergunta(String q, String nome, String codigo) { perguntas.add(q + " " + nome + " " + codigo); }
        @Override public void mudou() {}
        @Override public boolean maisUm(boolean agora) { if (agora) pediuLugar = true; return abreMais; }
    };
    @Before public void liga() throws Exception {
        arquivo = File.createTempFile("forja", ".p12"); arquivo.delete();
        liga(Recado.WII);
    }
    private void liga(int desenho) throws Exception {
        jogo = new Celulares(2, "Tablet \"S9\"", "Jogo <de> teste", desenho, dono);
        n = new Navegador(jogo, dono, "Tablet \"S9\"", "Jogo <de> teste", desenho, "abc123", "<html>oi".getBytes(StandardCharsets.UTF_8), Certificado.contexto(arquivo), () -> {});
        n.liga(0, 0);
    }
    @After public void fecha() { n.close(); arquivo.delete(); }

    private static HttpClient cliente() throws Exception {
        SSLContext c = SSLContext.getInstance("TLS");
        c.init(null, new TrustManager[] {new X509TrustManager() {   // como a pessoa que aceitou o aviso
            @Override public void checkClientTrusted(X509Certificate[] l, String a) {}
            @Override public void checkServerTrusted(X509Certificate[] l, String a) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }}, null);
        return HttpClient.newBuilder().sslContext(c).build();
    }
    private final class Pagina implements WebSocket.Listener {
        final List<String> l = new CopyOnWriteArrayList<>(); final WebSocket w;
        Pagina() throws Exception { w = cliente().newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + n.porta() + "/ws"), this).get(5, TimeUnit.SECONDS); }
        @Override public CompletionStage<?> onText(WebSocket s, CharSequence d, boolean fim) { l.add(d.toString()); s.request(1); return null; }
        void diz(String s) throws Exception { w.sendText(s, true).get(5, TimeUnit.SECONDS); }
        String espera(String parte) throws Exception { for (int i = 0; i < 100; i++) { for (String s : l) if (s.contains(parte)) return s; Thread.sleep(30); } throw new AssertionError("não veio " + parte + ": " + l); }
        void estado(int b, float x, double t, float... m) throws Exception { w.sendBinary(pacote(b, x, t, m), true).get(5, TimeUnit.SECONDS); }
    }
    private static ByteBuffer pacote(int b, float x, double t, float... m) {
        ByteBuffer p = ByteBuffer.allocate(9 + (m.length == 0 ? 0 : 32)).putInt(b).put((byte) Math.round(x * 127)).put((byte) 0).put((byte) 127).put((byte) 0).put((byte) (m.length == 0 ? 0 : 1));
        if (m.length > 0) { p.putDouble(t); for (float v : m) p.putFloat(v); }
        ((java.nio.Buffer) p).flip(); return p;
    }

    @Test public void quemLeuOCodigoEntraSemPerguntaEJoga() throws Exception {
        Pagina p = new Pagina(); p.diz("ola\t" + EU + "\tabc123\tiPhone");
        String s = p.espera("\"jogo\""); assertTrue(s, s.contains("Tablet \\\"S9\\\"") && s.contains("\\u003cde>") && s.contains("\"conhecido\":true"));
        p.diz("entra\t0,0,9.8"); p.espera("LIGADO");
        assertTrue(perguntas.isEmpty()); assertEquals("iPhone", jogo.nome(0));
        long antes = System.nanoTime();
        for (int i = 0; i < 60; i++) { p.estado(Recado.A | Recado.CASA, .5f, 1000 + i * 16, 0, 0, 9.80665f, 0, 0, 1); Thread.sleep(10); }
        assertEquals(Recado.A | Recado.CASA, jogo.botoes(0)); assertEquals(.5f, jogo.x(0), .01f);
        float[] m = new float[6]; jogo.sensores(0, System.nanoTime(), m);
        assertEquals(9.8f, m[2], .1f); assertEquals(1f, m[5], .1f);
        assertTrue(System.nanoTime() - antes < 10_000_000_000L);
        p.diz("eco\t12.5"); assertTrue(p.espera("\"eco\"").contains("\"h\":12.5"));
        p.w.abort(); for (int i = 0; i < 100 && jogo.ligado(0); i++) Thread.sleep(20);
        assertFalse("fechou a página, soltou os botões", jogo.ligado(0));
    }
    @Test public void aPosicaoDoGolfeChegaParaBaixo() throws Exception {
        Pagina p = new Pagina(); p.diz("ola\t" + EU + "\tabc123\tiPhone"); p.diz("entra\t1.5,-8.9,3.84"); p.espera("LIGADO");
        for (int i = 0; i < 60; i++) { p.estado(0, 0, 1000 + i * 16, 1.5f, -8.9f, 3.84f, 0, 0, .1f); Thread.sleep(10); }
        float[] m = new float[6]; jogo.sensores(0, System.nanoTime(), m);
        assertEquals(0, m[0], .1f); assertEquals(-9.81f, m[1], .15f); assertEquals(0, m[2], .1f);
    }
    @Test public void semOCodigoAPessoaConfere() throws Exception {
        Pagina p = new Pagina(); p.diz("ola\t" + OUTRO + "\t\tAndroid"); p.diz("entra\t");
        String s = p.espera("PEDINDO"); Thread.sleep(600); assertEquals(1, perguntas.size());
        String[] q = perguntas.get(0).split(" "); assertTrue(s, s.contains("\"codigo\":\"" + q[2] + "\"")); assertFalse(jogo.ligado(0));
        jogo.responde(q[0], true); p.espera("LIGADO");
        // da segunda vez, o mesmo navegador é conhecido
        p.diz("sai"); Pagina r = new Pagina(); r.diz("ola\t" + OUTRO + "\t\tAndroid"); r.diz("entra\t"); r.espera("LIGADO"); assertEquals(1, perguntas.size());
    }
    /** Quem está na porta de sempre não a larga: a página abre em outra, e quando as portas são largadas a seguinte já pode usá-las */
    @Test(timeout = 20_000) public void comAPortaOcupadaAbreEmOutra() throws Exception {
        try (java.net.ServerSocket presa = new java.net.ServerSocket()) {
            try { presa.bind(new java.net.InetSocketAddress(Navegador.PORTA)); } catch (java.net.BindException e) { /* já estava ocupada: serve igual */ }
            Navegador m = new Navegador(jogo, dono, "T", "J", Recado.WII, "abc123", new byte[0], Certificado.contexto(arquivo), () -> {});
            try { m.liga(); throw new AssertionError("a porta não estava ocupada"); } catch (java.net.BindException e) { /* é o que se quer */ }
            m.ligaEmOutra(); int a = m.porta(), b = m.portaSegura(); assertTrue(a > 0 && a != Navegador.PORTA && b > 0);
            m.largaPortas();
            Navegador o = new Navegador(jogo, dono, "T", "J", Recado.WII, "abc123", new byte[0], Certificado.contexto(arquivo), () -> {});
            o.liga(a, b); assertEquals(a, o.porta()); o.close(); m.close();
        }
    }
    /** Ninguém entrega um recado com o cadeado do jogo na mão: uma página que pergunta nesse instante travaria os dois */
    @Test(timeout = 20_000) public void oRecadoSaiSemOCadeado() throws Exception {
        Pagina p = new Pagina(); p.diz("ola\t" + EU + "\tabc123\tC"); p.diz("entra\t"); p.espera("LIGADO");
        int[] vezes = {0};
        java.util.function.BiConsumer<String, byte[]> manda = (q, m) -> {
            vezes[0]++;
            Thread t = new Thread(() -> jogo.ligado(0)); t.setDaemon(true); t.start();
            try { t.join(3000); } catch (InterruptedException e) { throw new AssertionError(e); }
            assertFalse("o cadeado ficou preso", t.isAlive());
        };
        jogo.cuida(System.nanoTime(), manda); jogo.tchau(manda); assertEquals(2, vezes[0]);
    }
    @Test public void osLugaresAcabam() throws Exception {
        for (int i = 1; i <= 3; i++) { Pagina p = new Pagina(); p.diz("ola\t" + EU.replace('0', (char) ('0' + i)) + "\tabc123\tC" + i); p.diz("entra\t"); p.espera(i < 3 ? "LIGADO" : "CHEIO"); }
    }
    @Test public void oTerceiroAbreOutroLugarENinguemTrocaDeNumero() throws Exception {
        abreMais = true;
        for (int i = 1; i <= 2; i++) { Pagina p = new Pagina(); p.diz("ola\t" + EU.replace('0', (char) ('0' + i)) + "\tabc123\tC" + i); p.diz("entra\t"); p.espera("LIGADO"); }
        // o terceiro escreveu o endereço: confere uma vez, e fica conhecido para quando o lugar abrir
        Pagina p = new Pagina(); p.diz("ola\t" + OUTRO + "\t\tC3"); p.diz("entra\t"); p.espera("PEDINDO"); assertFalse(pediuLugar);
        jogo.responde(perguntas.get(0).split(" ")[0], true); p.espera("CHEIO"); assertTrue(pediuLugar); assertEquals(3, chaves.size());
        Celulares maior = new Celulares(3, "T", "J", Recado.WII, dono); maior.guardados(jogo.lugares()); jogo = maior;
        Navegador velho = n; velho.close(); n = new Navegador(jogo, dono, "T", "J", Recado.WII, "abc123", new byte[0], Certificado.contexto(arquivo), () -> {}); n.liga(0, 0);
        for (int i = 3; i >= 1; i--) { Pagina q = new Pagina(); q.diz("ola\t" + (i == 3 ? OUTRO : EU.replace('0', (char) ('0' + i))) + "\t\tC" + i); q.diz("entra\t"); String s = q.espera("LIGADO"); assertTrue(s, s.contains("\"j\":" + i)); }
    }
    @Test public void pelaPortaSeguraEComPedidosCurtos() throws Exception {
        String u = "https://127.0.0.1:" + n.portaSegura() + "/x?" + OUTRO;
        assertEquals("<html>oi", pega("https://127.0.0.1:" + n.portaSegura() + "/", null));
        StringBuilder tudo = new StringBuilder();
        byte[][] l = {("ola\t" + EU + "\tabc123\tiPhone").getBytes(StandardCharsets.UTF_8), "entra\t0,0,9.8".getBytes(StandardCharsets.UTF_8)};
        for (byte[] t : l) tudo.append(curto(u, 1, t));
        tudo.append(curto(u, 2, pacote(Recado.B, 1, 0).array()));
        assertTrue(tudo.toString(), tudo.toString().contains("LIGADO")); assertEquals(Recado.B, jogo.botoes(0));
        for (int i = 0; i < 300 && jogo.ligado(0); i++) Thread.sleep(20);
        assertFalse("a página parou de perguntar", jogo.ligado(0));
    }
    private static String curto(String u, int tipo, byte[] t) throws Exception {
        byte[] b = new byte[3 + t.length]; b[0] = (byte) tipo; b[1] = (byte) (t.length >> 8); b[2] = (byte) t.length; System.arraycopy(t, 0, b, 3, t.length);
        return pega(u, b);
    }
    private static String pega(String u, byte[] b) throws Exception {
        javax.net.ssl.HttpsURLConnection c = (javax.net.ssl.HttpsURLConnection) URI.create(u).toURL().openConnection();
        c.setSSLSocketFactory(cliente().sslContext().getSocketFactory()); c.setHostnameVerifier((h, s) -> true);
        if (b != null) { c.setDoOutput(true); c.getOutputStream().write(b); }
        return new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
    @Test public void umSiteDeForaNaoEntra() throws Exception {
        try (java.net.Socket s = new java.net.Socket("127.0.0.1", n.porta())) {
            s.getOutputStream().write(("GET / HTTP/1.1\r\nHost: exemplo.com\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            assertTrue(new String(s.getInputStream().readNBytes(12), StandardCharsets.US_ASCII).endsWith("403"));
        }
        try (java.net.Socket s = new java.net.Socket("127.0.0.1", n.porta())) {
            s.getOutputStream().write(("GET /ws HTTP/1.1\r\nHost: 127.0.0.1:1\r\nOrigin: https://exemplo.com\r\nUpgrade: websocket\r\nSec-WebSocket-Key: AAAA\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            assertTrue(new String(s.getInputStream().readNBytes(12), StandardCharsets.US_ASCII).endsWith("403"));
        }
    }
    @Test public void oGamePadDeitadoMandaOMovimento() throws Exception {
        n.close(); liga(Recado.GAMEPAD);
        Pagina p = new Pagina(); p.diz("ola\t" + EU + "\tabc123\tiPhone"); p.diz("entra\t0,0,9.8"); p.espera("LIGADO");
        // nos eixos do GamePad: quase deitado, com o topo um pouco para cima. Logo depois de entrar, isso vira o "mira reto"
        for (int i = 0; i < 130; i++) { p.estado(Recado.CLIQUE2, 0, 1000 + i * 16, 0, 5, 8.4f, .5f, 0, 0); Thread.sleep(10); }
        float[] m = new float[6]; jogo.sensores(0, System.nanoTime(), m);
        assertEquals(0, m[0], .1f); assertEquals(8.5f, m[1], .15f); assertEquals(-4.9f, m[2], .15f); assertEquals(.5f, m[3], .05f); assertEquals(0, m[4], .05f); assertEquals(Recado.CLIQUE2, jogo.botoes(0)); assertEquals(1, jogo.x2(0), .01f);
    }
    @Test public void oCertificadoFicaOMesmo() throws Exception {
        long t = arquivo.lastModified(), k = arquivo.length(); Certificado.contexto(arquivo); assertEquals(t, arquivo.lastModified()); assertEquals(k, arquivo.length());
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC"); g.initialize(256); java.security.KeyPair q = g.generateKeyPair();
        X509Certificate c = Certificado.novo(q, System.currentTimeMillis()); c.verify(q.getPublic()); c.checkValidity();
        assertEquals("forja.local", ((List<?>) c.getSubjectAlternativeNames().iterator().next()).get(1));
        assertArrayEquals(q.getPublic().getEncoded(), c.getPublicKey().getEncoded());
    }
}
