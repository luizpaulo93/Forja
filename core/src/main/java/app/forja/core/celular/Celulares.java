// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import static app.forja.core.celular.Recado.*;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;

/** O lado do jogo: de um a quatro celulares, cada um o controle de um jogador. Aqui não há rede: quem tem o soquete entrega os pacotes que chegam e manda as respostas */
public final class Celulares {
    /** O que fica guardado de um celular aceito, e quem pergunta à pessoa */
    public interface Dono {
        /** A chave combinada com este celular, ou null se ele nunca foi aceito */
        byte[] chave(String quem);
        void guarda(String quem, String nome, byte[] chave);
        /** Um celular novo quer entrar. A resposta vem depois, por {@link #responde} */
        void pergunta(String quem, String nome, String codigo);
        /** Chegou mais um celular aceito e não há lugar para ele. Verdadeiro: o dono abre outro, e ele tenta de novo daqui a pouco */
        default boolean maisUm(boolean agora) { return false; }
        /** Um lugar ganhou ou perdeu o celular */
        void mudou();
    }

    private static final class Um {
        final NaMao mao = new NaMao();
        String quem, nome = "", de;
        byte[] pediu, chave, daVez, respostaNova;
        int ultimo, botoes, registro;
        float x, y, x2, y2;
        boolean ligado;
        long visto;
        volatile boolean semFila;
        volatile int atraso = -1, pior = -1;
    }
    private final Um[] um;
    private final Dono dono;
    private final String aparelho, jogo;
    private final byte[] sorteado = new byte[8];
    private final SecureRandom sorte = new SecureRandom();
    private volatile int desenho;
    /** Quem espera a resposta da pessoa, um de cada vez, e quem ela recusou nesta abertura */
    private String perguntado, recusado;
    private int resposta;   // 0, ainda não; 1, sim
    private long perguntadoEm;

    public Celulares(int pessoas, String aparelho, String jogo, int desenho, Dono dono) {
        um = new Um[pessoas];
        for (int i = 0; i < pessoas; i++) um[i] = new Um();
        this.aparelho = aparelho; this.jogo = jogo; this.desenho = desenho; this.dono = dono;
        sorte.nextBytes(sorteado);
    }

    public void desenho(int d) { desenho = d; }
    public int quantos() { return um.length; }
    public synchronized boolean ligado(int j) { return um[j].ligado; }
    public synchronized String nome(int j) { return um[j].nome; }
    public synchronized int botoes(int j) { return um[j].ligado ? um[j].botoes : 0; }
    /** O direcional de toque, de -1 a 1, para a direita e para cima */
    public synchronized float x(int j) { return um[j].ligado ? um[j].x : 0; }
    public synchronized float y(int j) { return um[j].ligado ? um[j].y : 0; }
    /** O segundo direcional, só nos desenhos deitados */
    public synchronized float x2(int j) { return um[j].ligado ? um[j].x2 : 0; }
    public synchronized float y2(int j) { return um[j].ligado ? um[j].y2 : 0; }
    public float folgaMs(int j) { return um[j].mao.folgaMs(); }

    /** Como os sensores do celular medem: aceleração em m/s², com a gravidade junto, e giro em rad/s; x para a direita, y para o topo, z para fora da tela */
    public void sensores(int j, long nanos, float[] m) { um[j].mao.sensores(nanos, m); }
    /** O mesmo, com a última medida que chegou e sem a fila que alisa os trancos do Wi-Fi (NaMao.direto). Para cada celular, um ou o outro */
    public void direto(int j, long nanos, float[] m) { um[j].semFila = true; um[j].mao.direto(nanos, m); }
    /** O atraso que o celular mediu, em ms: o de costume e o pior dos últimos segundos; -1 enquanto não mediu */
    public int atraso(int j) { return um[j].atraso; }
    public int pior(int j) { return um[j].pior; }
    /** O acelerômetro em g, nos eixos do KPAD do Wii U: parado e deitado na mesa, 0, -1, 0 */
    public void le(int j, long nanos, float[] g) {
        float[] m = new float[6];
        um[j].mao.sensores(nanos, m);
        g[0] = m[0] / NaMao.G; g[1] = -m[2] / NaMao.G; g[2] = -m[1] / NaMao.G;
    }
    /** O celular é um só: a outra mão fica parada */
    public void outraMao(int j, long nanos, float[] m) { m[0] = m[1] = 0; m[2] = NaMao.G; m[3] = m[4] = m[5] = 0; }
    /** Para onde o celular aponta agora passa a ser o meio da tela, só para os lados */
    public void alinha(int j) { um[j].mao.alinha(); }
    public void barra(int j, long nanos, float[] p) { um[j].mao.barra(nanos, p); }

    /** Um pacote que chegou de um endereço. Devolve a resposta para ele, ou null */
    public byte[] chegou(byte[] p, int n, String de, long nanos) {
        try {
            int t = tipo(p, n);
            if (t == 0) return null;
            if (t < 0) return t == -PROCURA || t == -PEDE ? pronto(novo(NAO).put((byte) OUTRA_VERSAO)) : null;
            ByteBuffer b = ByteBuffer.wrap(p, 0, n);
            ((java.nio.Buffer) b).position(5);   // no Android 13, o do ByteBuffer não existe
            switch (t) {
                case PROCURA: { ByteBuffer r = novo(ACHEI).put(sorteado); poe(r, aparelho); poe(r, jogo); return pronto(r.put((byte) desenho)); }
                case PEDE: return pede(p, n, b, de, nanos);
                case MEXE: return mexe(p, n, b, de, nanos);
                case ECO: {
                    Um u = de(p, n, de);
                    if (u == null) return null;
                    long hora = b.getLong(); u.atraso = b.getShort(); u.pior = b.getShort();
                    return selado(novo(ECO).putLong(hora).putShort((short) (u.semFila ? 0 : Math.round(u.mao.folgaMs() * 10))), u.daVez);
                }
                case TCHAU: { Um u = de(p, n, de); if (u != null) solta(u); return null; }
                default: return null;
            }
        } catch (BufferUnderflowException | IllegalArgumentException e) { return null; }
    }

    private byte[] pede(byte[] p, int n, ByteBuffer b, String de, long nanos) {
        byte[] id = bytes(b, 8), vez = bytes(b, 8);
        String quem = hexa(id), nome = texto(b);
        if (nome.isEmpty()) nome = "Celular";
        byte[] guardada = dono.chave(quem);
        boolean provou = guardada != null && b.remaining() == SELO && confere(daVez(guardada, sorteado, vez), p, n);
        boolean avisa = false;
        byte[] r;
        String codigo = null;
        synchronized (this) {
            Um u = null;
            for (Um q : um) if (quem.equals(q.quem) && q.ligado && Arrays.equals(q.pediu, vez)) u = q;   // a resposta se perdeu no caminho: a mesma de novo
            if (u != null) return u.respostaNova;
            if (!provou) {
                if (quem.equals(recusado)) return pronto(novo(NAO).put((byte) RECUSADO));
                if (perguntado != null && !perguntado.equals(quem) && nanos - perguntadoEm < 60_000_000_000L) return pronto(novo(ESPERA));
                if (livre(quem) == null && !(Navegador.meu(de) && dono.maisUm(false))) return pronto(novo(NAO).put((byte) CHEIO));
                if (!quem.equals(perguntado)) { perguntado = quem; resposta = 0; codigo = codigo(id, sorteado, vez); }
                perguntadoEm = nanos;
            }
            if (provou || resposta == 1 && quem.equals(perguntado)) {
                u = livre(quem);
                byte[] chave = guardada;
                if (!provou) { chave = new byte[16]; sorte.nextBytes(chave); perguntado = null; }
                if (u == null) {
                    // a página se lembra por aqui: aceita agora, ela entra sem outra pergunta quando o lugar abrir
                    if (!provou && Navegador.meu(de)) dono.guarda(quem, nome, chave);
                    dono.maisUm(true);
                    return pronto(novo(NAO).put((byte) CHEIO));
                }
                u.quem = quem; u.nome = nome; u.de = de; u.pediu = vez; u.chave = chave; u.daVez = daVez(chave, sorteado, vez); u.ultimo = 0; u.botoes = 0; u.registro = 0; u.x = u.y = u.x2 = u.y2 = 0; u.ligado = true; u.visto = nanos;
                u.mao.recomeca();
                ByteBuffer x = novo(ACEITO).put((byte) numero(u)).put((byte) desenho).put((byte) (provou ? 0 : 1));
                if (!provou) x.put(chave);
                r = u.respostaNova = selado(x, u.daVez);
                if (!provou) dono.guarda(quem, nome, chave);
                avisa = true;
            } else r = pronto(novo(ESPERA));
        }
        if (codigo != null) dono.pergunta(quem, nome, codigo);
        if (avisa) dono.mudou();
        return r;
    }

    /** A pessoa respondeu na tela do jogo */
    public synchronized void responde(String quem, boolean sim) {
        if (!quem.equals(perguntado)) return;
        if (sim) resposta = 1; else { recusado = quem; perguntado = null; }
    }
    /** De quem é cada lugar, e os lugares guardados para quem já jogava quando o jogo abre outros: ninguém troca de número */
    public synchronized String[] lugares() { String[] l = new String[um.length]; for (int i = 0; i < l.length; i++) l[i] = um[i].quem; return l; }
    public synchronized void guardados(String[] l) { for (int i = 0; i < Math.min(l.length, um.length); i++) um[i].quem = l[i]; }

    /** Quem foi recusado sem querer pode tentar de novo */
    public synchronized void perdoa() { recusado = null; }

    /** O lugar que era deste celular, ou o primeiro vazio */
    private Um livre(String quem) {
        for (Um u : um) if (quem.equals(u.quem)) return u;
        for (Um u : um) if (!u.ligado && u.quem == null) return u;
        for (Um u : um) if (!u.ligado) return u;
        return null;
    }
    private int numero(Um u) { return Arrays.asList(um).indexOf(u) + 1; }
    private synchronized Um de(byte[] p, int n, String de) {
        for (Um u : um) if (u.ligado && de.equals(u.de) && confere(u.daVez, p, n)) return u;
        return null;
    }

    private byte[] mexe(byte[] p, int n, ByteBuffer b, String de, long nanos) {
        Um u = de(p, n, de);
        if (u == null) return null;
        int numero = b.getInt(), bot = b.getInt(), registro = bot >>> POSICAO & 15;
        bot &= DOS_BOTOES;
        float x = b.get() / 127f, y = b.get() / 127f;
        int k = b.get();
        if (k < 0 || k > MEDIDAS) return null;
        long base = b.getLong();
        long[] t = new long[k];
        float[][] m = new float[k][6];
        for (int i = 0; i < k; i++) {
            t[i] = base + (b.getInt() & 0xffffffffL) * 1000;
            for (int e = 0; e < 6; e++) m[i][e] = b.getShort() / (e < 3 ? POR_FORCA : POR_GIRO);
        }
        float x2 = 0, y2 = 0;
        if (b.remaining() == SELO + 2) { x2 = b.get() / 127f; y2 = b.get() / 127f; }
        synchronized (this) {
            if (!u.ligado) return null;
            u.visto = nanos;
            if (numero > u.ultimo && registro != u.registro) { u.registro = registro; u.mao.registra(registro & 3); }
            if (numero > u.ultimo) {   // os botões, só do pacote mais novo; as medidas se arrumam pela hora
                if ((bot & CENTRALIZA) != 0 && (u.botoes & CENTRALIZA) == 0) u.mao.centraliza();
                u.ultimo = numero; u.botoes = bot; u.x = Math.max(-1, x); u.y = Math.max(-1, y); u.x2 = Math.max(-1, x2); u.y2 = Math.max(-1, y2);
            }
        }
        u.mao.chega(t, m, k, nanos);
        return null;
    }

    /** Duas vezes por segundo: o que mandar a cada celular ligado. Quem sumiu por três segundos perde o lugar até voltar, e solta os botões */
    public void cuida(long nanos, java.util.function.BiConsumer<String, byte[]> manda) {
        boolean mudou = false;
        // com o cadeado na mão só se junta o que há para dizer: quem entrega para uma página espera por ela, e ela pode estar esperando este cadeado
        java.util.Map<String, byte[]> cartas = new java.util.LinkedHashMap<>();
        synchronized (this) {
            for (Um u : um) {
                if (!u.ligado) continue;
                if (nanos - u.visto > 3_000_000_000L) { u.ligado = false; mudou = true; continue; }
                if (nanos - u.visto > 400_000_000L) { u.botoes = 0; u.x = u.y = u.x2 = u.y2 = 0; }
                cartas.put(u.de, selado(novo(VIVO).put((byte) numero(u)).put((byte) desenho).putLong(nanos), u.daVez));
            }
        }
        cartas.forEach(manda);
        if (mudou) dono.mudou();
    }
    /** O jogo fechou */
    public void tchau(java.util.function.BiConsumer<String, byte[]> manda) {
        java.util.Map<String, byte[]> cartas = new java.util.LinkedHashMap<>();
        synchronized (this) { for (Um u : um) if (u.ligado) { cartas.put(u.de, selado(novo(TCHAU).putLong(0), u.daVez)); u.ligado = false; } }
        cartas.forEach(manda);
    }
    private void solta(Um u) { synchronized (this) { u.ligado = false; } dono.mudou(); }

    static String hexa(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format(java.util.Locale.ROOT, "%02x", x)); return s.toString(); }
}
