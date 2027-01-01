// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import javax.net.ssl.SSLContext;

/**
 * O controle numa página, para qualquer celular, Android ou iPhone, sem instalar nada. Um endereço só: cada navegador que o abre é um jogador. A página vem daqui, e por isso não
 * precisa de internet. Para o jogo, cada página é um Controle como o do app: o mesmo pedido para entrar, a mesma posição registrada e as mesmas medidas, só que o pacote não passa
 * pela rede.
 *
 * Duas portas. A comum leva os botões sem aviso nenhum. A segura tem o certificado deste aparelho (Certificado), e é a que recebe o movimento. A conversa vai num WebSocket; onde o
 * navegador não o abre com um certificado que a pessoa aceitou, vai em pedidos curtos, um atrás do outro (/x).
 */
public final class Navegador implements Closeable {
    public static final int PORTA = Recado.PORTA, SEGURA = PORTA + 1;
    private static final int CONEXOES = 40, MAIOR = 16384;

    private final Celulares jogo;
    private final Celulares.Dono dono;
    private final String senha, aparelho, nome;
    private final byte[] pagina;
    private final SSLContext tls;
    private final Runnable acorda;
    private final Map<String, Um> todos = new ConcurrentHashMap<>();
    private final Set<Socket> abertos = ConcurrentHashMap.newKeySet();
    private ServerSocket comum, segura;
    private volatile boolean fechado;
    private Runnable pressa = () -> {};
    private volatile int desenho;

    /** senha: vai no código QR, e quem a traz entra sem perguntar. acorda: chegou alguma coisa para o jogo */
    public Navegador(Celulares jogo, Celulares.Dono dono, String aparelho, String nome, int desenho, String senha, byte[] pagina, SSLContext tls, Runnable acorda) {
        this.jogo = jogo; this.dono = dono; this.aparelho = aparelho; this.nome = nome; this.desenho = desenho; this.senha = senha; this.pagina = pagina; this.tls = tls; this.acorda = acorda;
    }

    /** O que cada linha que ouve um celular faz primeiro: no Android, pedir passagem na frente, porque o motor do jogo ocupa todos os núcleos */
    public void pressa(Runnable r) { pressa = r; }
    public void liga() throws IOException { liga(PORTA, SEGURA); }
    /** Quando alguém não larga a porta de sempre: o endereço e o código QR da tela levam a que estiver valendo */
    public void ligaEmOutra() throws IOException { try { liga(PORTA + 10, SEGURA + 10); } catch (IOException e) { liga(0, 0); } }
    void liga(int a, int b) throws IOException {
        comum = abre(a);
        try { if (tls != null) segura = abre(b); } catch (IOException e) { comum.close(); throw e; }
        linha(() -> recebe(comum, false), "forja-pagina");
        if (segura != null) linha(() -> recebe(segura, true), "forja-pagina-segura");
        linha(this::cuida, "forja-paginas");
    }
    public int porta() { return comum.getLocalPort(); }
    int portaSegura() { return segura == null ? 0 : segura.getLocalPort(); }
    private static ServerSocket abre(int porta) throws IOException { ServerSocket s = new ServerSocket(); try { s.setReuseAddress(true); s.bind(new InetSocketAddress(porta)); return s; } catch (IOException e) { s.close(); throw e; } }
    private static void linha(Runnable r, String nome) { Thread t = new Thread(r, nome); t.setDaemon(true); t.start(); }

    /** Os botões do jogo mudaram */
    public void desenho(int d) {
        if (desenho == d) return;
        desenho = d;
        // quem chama é a linha da tela, e o Android fecha o app quando ela fala com a rede
        linha(() -> { for (Um u : todos.values()) u.conta(); }, "forja-pagina-desenho");
    }
    public static boolean meu(String quem) { return quem.startsWith("web:"); }
    /** Um pacote do jogo para uma das páginas */
    public void entrega(String quem, byte[] p) { Um u = todos.get(quem); if (u != null) u.veio(p); }

    /** Larga as portas já, antes de qualquer despedida: a próxima cena, ou o próximo jogo, precisa delas */
    public void largaPortas() { for (ServerSocket s : new ServerSocket[] {comum, segura}) if (s != null) try { s.close(); } catch (IOException e) { /* já fechada */ } }

    @Override public void close() {
        fechado = true;
        largaPortas();
        // a despedida não espera por um celular que parou de ouvir
        Thread t = new Thread(() -> { for (Um u : todos.values()) u.diz("{\"t\":\"fim\"}"); }, "forja-pagina-fim"); t.setDaemon(true); t.start();
        try { t.join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        for (Socket s : abertos) try { s.close(); } catch (IOException e) { /* já fechado */ }
        todos.clear();
    }

    // ---- Cada página ----

    private final class Um {
        final String de;
        volatile Controle c;
        String quem, rotulo = "Navegador";
        byte[] chave;
        Controle.Achado alvo;
        boolean dentro;
        volatile OutputStream ws;
        final ArrayDeque<String> fila = new ArrayDeque<>();   // para a página que pergunta em vez de ouvir
        volatile long visto = System.nanoTime();
        private Controle.Estado dito;
        private int desenhoDito = -1, jogadorDito;

        Um(String de) { this.de = de; }

        /** As mensagens em letras: o tipo e os campos, separados por TAB */
        void texto(String s) {
            visto = System.nanoTime();
            String[] f = s.split("\t", -1);
            switch (f[0]) {
                case "ola": {
                    if (f.length < 4 || !f[1].matches("[0-9a-f]{32}") || c != null) return;
                    byte[] id = resumo("quem" + f[1]);
                    byte[] n = f[3].getBytes(StandardCharsets.UTF_8); ByteBuffer b = ByteBuffer.allocate(61); Recado.poe(b, f[3]); ((java.nio.Buffer) b).flip();
                    if (n.length > 0) rotulo = Recado.texto(b);
                    quem = Celulares.hexa(Arrays.copyOf(id, 8)); c = new Controle(Arrays.copyOf(id, 8), rotulo.isEmpty() ? "Navegador" : rotulo);
                    chave = dono.chave(quem);
                    // o código QR já está na tela do jogo: quem o leu está diante dela
                    if (chave == null && senha != null && MessageDigest.isEqual(f[2].getBytes(StandardCharsets.UTF_8), senha.getBytes(StandardCharsets.UTF_8))) {
                        chave = Arrays.copyOf(resumo("chave" + f[1]), 16); dono.guarda(quem, rotulo, chave);
                    }
                    conta();
                    return;
                }
                case "entra": {
                    if (c == null) return;
                    float[] v = null;
                    if (f.length > 1 && !f[1].isEmpty()) try {
                        String[] q = f[1].split(",");
                        v = new float[] {Float.parseFloat(q[0]), Float.parseFloat(q[1]), Float.parseFloat(q[2])};
                    } catch (RuntimeException e) { v = null; }
                    byte[] r = jogo.chegou(Controle.procura(), 5, de, System.nanoTime());
                    Controle.Achado a = r == null ? null : Controle.achado(r, r.length, de);
                    if (a == null) return;
                    dentro = true;
                    if (Recado.deitado(desenho) || v == null) c.esquecePosicao(); else c.registra(v);
                    chave = dono.chave(quem);
                    c.pede(a, chave);
                    pede();
                    return;
                }
                case "sai": sai(); return;
                case "eco": if (f.length > 1 && f[1].matches("[0-9.]{1,20}")) { diz("{\"t\":\"eco\",\"h\":" + f[1] + "}"); } return;
                default:
            }
        }
        void pede() { byte[] r = jogo.chegou(c.pedido(), c.pedido().length, de, System.nanoTime()); if (r != null) veio(r); diga(); }
        void veio(byte[] p) {
            if (c == null) return;
            if (c.chegou(p, p.length, de, System.nanoTime())) diga();
        }
        void sai() {
            if (c == null) return;
            byte[] t = c.tchau(); c.larga(); c.esquecePosicao(); dentro = false; dito = null;
            if (t != null) jogo.chegou(t, t.length, de, System.nanoTime());
        }

        /** Os botões de agora, os direcionais e as medidas novas */
        void estado(byte[] p, int i, int n) {
            visto = System.nanoTime();
            if (c == null || c.estado() != Controle.Estado.LIGADO) return;
            try {
                ByteBuffer b = ByteBuffer.wrap(p, i, n);
                int bot = b.getInt();
                float x = b.get() / 127f, y = b.get() / 127f, x2 = b.get() / 127f, y2 = b.get() / 127f;
                int k = b.get();
                if (k < 0 || k > 32 || b.remaining() != k * 32) return;
                float[] a = new float[3], g = new float[3];
                for (int q = 0; q < k; q++) {
                    double t = b.getDouble();
                    for (int e = 0; e < 3; e++) a[e] = b.getFloat();
                    for (int e = 0; e < 3; e++) g[e] = b.getFloat();
                    if (!(t >= 0 && t < 1e12) || !finitos(a) || !finitos(g)) return;
                    c.mede((long) (t * 1e6), a, g);
                }
                byte[] m = c.mexe(bot, x, y, x2, y2);
                if (m != null) jogo.chegou(m, m.length, de, System.nanoTime());
                acorda.run();
            } catch (BufferUnderflowException e) { /* cortado no caminho */ }
        }

        /** O jogo que está esperando, para a página mostrar antes de a pessoa entrar */
        void conta() { diz("{\"t\":\"jogo\",\"aparelho\":" + aspas(aparelho) + ",\"jogo\":" + aspas(nome) + ",\"d\":" + desenho + ",\"segura\":" + portaSegura() + ",\"conhecido\":" + (chave != null) + "}"); }
        synchronized void diga() {
            Controle.Estado e = c.estado(); int d = c.desenho(), j = c.jogador();
            if (e == dito && d == desenhoDito && j == jogadorDito) return;
            dito = e; desenhoDito = d; jogadorDito = j;
            diz("{\"t\":\"estado\",\"e\":\"" + e + "\",\"j\":" + j + ",\"d\":" + d + ",\"codigo\":" + aspas(e == Controle.Estado.PEDINDO && chave == null ? c.codigo() : "") + "}");
        }
        void diz(String s) {
            OutputStream o = ws;
            if (o == null) { synchronized (fila) { if (fila.size() < 50) fila.add(s); } return; }
            try { manda(o, 1, s.getBytes(StandardCharsets.UTF_8)); } catch (IOException | RuntimeException e) { /* a leitura vê que caiu */ }
        }
    }
    private static boolean finitos(float[] v) { for (float x : v) if (Float.isNaN(x) || Math.abs(x) > 1000) return false; return true; }

    private void cuida() {
        while (!fechado) {
            try { Thread.sleep(250); } catch (InterruptedException e) { return; }
            long t = System.nanoTime();
            for (Um u : todos.values()) {
                if (u.ws == null && t - u.visto > 4_000_000_000L) { u.sai(); todos.remove(u.de); continue; }
                Controle c = u.c;
                if (c == null || !u.dentro) continue;
                if (c.estado() == Controle.Estado.PEDINDO) u.pede();
                else if (c.estado() == Controle.Estado.LIGADO && t - u.visto < 1_000_000_000L && c.perdido(t)) u.pede();
            }
        }
    }

    // ---- A rede ----

    private void recebe(ServerSocket s, boolean comTls) {
        while (!fechado && !s.isClosed()) try {
            Socket q = s.accept();
            InetAddress de = q.getInetAddress();
            // quem está fora da rede da casa não é controle
            if (abertos.size() >= CONEXOES || !(de.isSiteLocalAddress() || de.isLinkLocalAddress() || de.isLoopbackAddress())) { q.close(); continue; }
            abertos.add(q);
            linha(() -> atende(q, comTls), "forja-pagina-de");
        } catch (IOException e) { if (!fechado) try { Thread.sleep(200); } catch (InterruptedException x) { return; } }
    }

    private void atende(Socket cru, boolean comTls) {
        Socket s = cru;
        try {
            pressa.run();
            s.setTcpNoDelay(true); s.setSoTimeout(15_000);
            try { s.setTrafficClass(0xB8); } catch (IOException e) { /* só pede passagem na frente do resto do Wi-Fi */ }
            if (comTls) s = tls.getSocketFactory().createSocket(cru, cru.getInetAddress().getHostAddress(), cru.getPort(), true);
            if (s instanceof javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocket) s).setUseClientMode(false);
            InputStream i = new BufferedInputStream(s.getInputStream(), 8192); OutputStream o = s.getOutputStream();
            while (!fechado && pedido(i, o, s)) { }
        } catch (IOException | RuntimeException e) { /* a página fechou, ou não era uma */ }
        finally { abertos.remove(cru); try { s.close(); } catch (IOException e) { /* já fechado */ } try { cru.close(); } catch (IOException e) { /* já fechado */ } }
    }

    private static String linhaDe(InputStream i, int[] resta) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = i.read()) != '\n'; ) { if (c < 0) throw new EOFException(); if (--resta[0] < 0) throw new IOException("grande demais"); if (c != '\r') b.write(c); }
        return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private boolean pedido(InputStream i, OutputStream o, Socket s) throws IOException {
        int[] resta = {8192};
        String[] l = linhaDe(i, resta).split(" ");
        Map<String, String> h = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String x; !(x = linhaDe(i, resta)).isEmpty(); ) { int k = x.indexOf(':'); if (k > 0) h.put(x.substring(0, k).trim(), x.substring(k + 1).trim()); }
        if (l.length < 3) return responde(o, 400, "text/plain", new byte[0], false);
        String casa = h.getOrDefault("Host", ""), origem = h.get("Origin");
        // só pelo número do aparelho na rede, e só da nossa página: um site de fora, aberto no mesmo celular, não chega aqui com o nome dele
        boolean nossa = casa.matches("\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?|localhost(:\\d+)?") && (origem == null || origem.replaceFirst("^https?://", "").equals(casa));
        if (!nossa) return responde(o, 403, "text/plain; charset=utf-8", "Abra pelo endereço que aparece na tela do jogo".getBytes(StandardCharsets.UTF_8), false);
        int onde = l[1].indexOf('?');
        String caminho = onde < 0 ? l[1] : l[1].substring(0, onde), resto = onde < 0 ? "" : l[1].substring(onde + 1);
        if (l[0].equals("GET") && caminho.equals("/ws") && "websocket".equalsIgnoreCase(h.get("Upgrade")) && h.containsKey("Sec-WebSocket-Key")) { conversa(i, o, h.get("Sec-WebSocket-Key"), s); return false; }
        if (l[0].equals("POST") && caminho.equals("/x") && resto.matches("[0-9a-f]{32}")) return curto(i, o, h, resto);
        if (l[0].equals("GET") && caminho.equals("/")) return responde(o, 200, "text/html; charset=utf-8", pagina, true);
        return responde(o, 404, "text/plain", new byte[0], false);
    }
    private static boolean responde(OutputStream o, int qual, String tipo, byte[] b, boolean fica) throws IOException {
        byte[] c = ("HTTP/1.1 " + qual + (qual == 200 ? " OK" : " Nao") + "\r\nContent-Type: " + tipo + "\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nConnection: " + (fica ? "keep-alive" : "close") + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
        byte[] t = Arrays.copyOf(c, c.length + b.length); System.arraycopy(b, 0, t, c.length, b.length);
        o.write(t); o.flush();
        return fica;
    }

    /** Um pedido curto: as mensagens da página, cada uma com o tamanho na frente, e de volta as que a esperavam */
    private boolean curto(InputStream i, OutputStream o, Map<String, String> h, String sessao) throws IOException {
        int n;
        try { n = Integer.parseInt(h.getOrDefault("Content-Length", "")); } catch (NumberFormatException e) { return responde(o, 411, "text/plain", new byte[0], false); }
        if (n < 0 || n > MAIOR) return responde(o, 413, "text/plain", new byte[0], false);
        byte[] p = le(i, n);
        String de = "web:" + sessao;
        if (todos.size() >= CONEXOES && !todos.containsKey(de)) return responde(o, 503, "text/plain", new byte[0], false);
        Um u = todos.computeIfAbsent(de, Um::new);
        synchronized (u) {
            u.visto = System.nanoTime();
            for (int k = 0; k + 3 <= n; ) {
                int tam = (p[k + 1] & 255) << 8 | p[k + 2] & 255, tipo = p[k]; k += 3;
                if (k + tam > n) break;
                if (tipo == 1) u.texto(new String(p, k, tam, StandardCharsets.UTF_8)); else if (tipo == 2) u.estado(p, k, tam);
                k += tam;
            }
        }
        StringBuilder r = new StringBuilder("[");
        synchronized (u.fila) { for (String s; (s = u.fila.poll()) != null; ) r.append(r.length() > 1 ? "," : "").append(s); }
        return responde(o, 200, "application/json; charset=utf-8", r.append("]").toString().getBytes(StandardCharsets.UTF_8), true);
    }

    private void conversa(InputStream i, OutputStream o, String chave, Socket s) throws IOException {
        String aceita;
        try { aceita = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((chave + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII))); } catch (GeneralSecurityException e) { throw new IOException(e); }
        o.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + aceita + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); o.flush();
        s.setSoTimeout(5_000);   // a página diz que está viva várias vezes por segundo
        byte[] r = new byte[12]; new java.security.SecureRandom().nextBytes(r);
        Um u = new Um("web:" + Celulares.hexa(r));
        u.ws = o; todos.put(u.de, u);
        try {
            while (!fechado) {
                int a = byteDe(i), b = byteDe(i), tipo = a & 15;
                long n = b & 127;
                if (n == 126) n = byteDe(i) << 8 | byteDe(i); else if (n == 127) return;
                if ((a & 0x80) == 0 || (b & 0x80) == 0 || n > MAIOR) return;   // a página nunca parte as mensagens, e o navegador sempre as mascara
                byte[] m = le(i, 4), p = le(i, (int) n);
                for (int k = 0; k < p.length; k++) p[k] ^= m[k & 3];
                if (tipo == 8) return;
                if (tipo == 9) manda(o, 10, p);
                else if (tipo == 1) u.texto(new String(p, StandardCharsets.UTF_8));
                else if (tipo == 2) u.estado(p, 0, p.length);
            }
        } finally { todos.remove(u.de); u.sai(); }
    }
    private static int byteDe(InputStream i) throws IOException { int c = i.read(); if (c < 0) throw new EOFException(); return c; }
    private static byte[] le(InputStream i, int n) throws IOException {
        byte[] b = new byte[n];
        for (int k = 0; k < n; ) { int q = i.read(b, k, n - k); if (q < 0) throw new EOFException(); k += q; }
        return b;
    }
    private static void manda(OutputStream o, int tipo, byte[] p) throws IOException {
        int f = p.length < 126 ? 2 : 4; byte[] b = new byte[f + p.length];
        b[0] = (byte) (0x80 | tipo); if (f == 2) b[1] = (byte) p.length; else { b[1] = 126; b[2] = (byte) (p.length >> 8); b[3] = (byte) p.length; }
        System.arraycopy(p, 0, b, f, p.length);
        synchronized (o) { o.write(b); o.flush(); }
    }

    private static byte[] resumo(String s) { try { return MessageDigest.getInstance("SHA-256").digest(("forja " + s).getBytes(StandardCharsets.UTF_8)); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    static String aspas(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) { if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32 || c == '<' || c == 0x2028 || c == 0x2029) b.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c)); else b.append(c); }
        return b.append('"').toString();
    }
}
