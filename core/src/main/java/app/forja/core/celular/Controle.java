// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import static app.forja.core.celular.Recado.*;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;

/** O lado do celular que é controle: acha os aparelhos com um jogo esperando, pede para entrar num deles e manda as medidas e os botões. Também sem rede própria */
public final class Controle {
    /** Um aparelho que respondeu */
    public static final class Achado {
        public final String endereco, aparelho, jogo;
        final byte[] sorteado;
        Achado(String e, String a, String j, byte[] s) { endereco = e; aparelho = a; jogo = j; sorteado = s; }
    }
    public enum Estado { PROCURANDO, PEDINDO, LIGADO, RECUSADO, CHEIO, OUTRA_VERSAO, ACABOU }

    private final byte[] id;
    private final String nome;
    private final SecureRandom sorte = new SecureRandom();
    private Estado estado = Estado.PROCURANDO;
    private Achado alvo;
    private byte[] vez, guardada, daVez, nova;
    private int numero, jogador, desenho;
    private long visto;

    private final long[] t = new long[MEDIDAS];
    private final float[][] m = new float[MEDIDAS][6];
    private int tem;

    /** id: 8 bytes sorteados uma vez neste celular. nome: como ele aparece na tela do jogo */
    public Controle(byte[] id, String nome) { this.id = id.clone(); this.nome = nome; }

    public static byte[] procura() { return pronto(novo(PROCURA)); }
    /** O aparelho que respondeu, ou null se o pacote é outra coisa */
    public static Achado achado(byte[] p, int n, String de) {
        try {
            if (tipo(p, n) != ACHEI) return null;
            ByteBuffer b = ByteBuffer.wrap(p, 0, n);
            ((java.nio.Buffer) b).position(5);   // no Android 13, o do ByteBuffer não existe
            byte[] s = bytes(b, 8);
            String a = texto(b), j = texto(b);
            return new Achado(de, a.isEmpty() ? "Forja" : a, j, s);
        } catch (BufferUnderflowException | IllegalArgumentException e) { return null; }
    }

    public synchronized Estado estado() { return estado; }
    public synchronized int jogador() { return jogador; }
    public synchronized int desenho() { return desenho; }
    public synchronized Achado alvo() { return alvo; }
    /** Os números para comparar com os da tela do jogo */
    public synchronized String codigo() { return alvo == null ? "" : Recado.codigo(id, alvo.sorteado, vez); }
    /** A chave que acabou de ser combinada, para guardar; null se já era conhecida */
    public synchronized byte[] chaveNova() { return nova; }

    /** chave: a que ficou guardada da outra vez, ou null */
    public synchronized void pede(Achado a, byte[] chave) {
        alvo = a; guardada = chave; vez = new byte[8]; sorte.nextBytes(vez);
        daVez = chave == null ? null : daVez(chave, a.sorteado, vez);
        estado = Estado.PEDINDO; numero = 0; tem = 0; nova = null;
    }
    public synchronized void larga() { estado = Estado.PROCURANDO; alvo = null; }

    /** O que mandar enquanto a resposta não vem, a cada meio segundo */
    public synchronized byte[] pedido() {
        ByteBuffer b = novo(PEDE).put(id).put(vez);
        poe(b, nome);
        return guardada == null ? pronto(b) : selado(b, daVez);
    }

    /** Um pacote que veio do alvo. Verdadeiro quando o estado mudou */
    public synchronized boolean chegou(byte[] p, int n, String de, long nanos) {
        if (alvo == null || !alvo.endereco.equals(de)) return false;
        try {
            Estado antes = estado; int d = desenho;
            ByteBuffer b = ByteBuffer.wrap(p, 0, n);
            int t = tipo(p, n);
            if (t == 0) return false;
            ((java.nio.Buffer) b).position(5);   // no Android 13, o do ByteBuffer não existe
            if (t == NAO && estado == Estado.PEDINDO) { int q = b.get(); estado = q == CHEIO ? Estado.CHEIO : q == RECUSADO ? Estado.RECUSADO : Estado.OUTRA_VERSAO; }
            else if (t == ACEITO && estado == Estado.PEDINDO) {
                int j = b.get(), qual = b.get();
                boolean combina = b.get() == 1;
                byte[] c = combina ? bytes(b, 16) : guardada;
                if (c == null) return false;
                byte[] v = daVez(c, alvo.sorteado, vez);
                if (!confere(v, p, n)) return false;
                if (combina) nova = c;
                guardada = c; daVez = v; jogador = j; desenho = qual; visto = nanos; estado = Estado.LIGADO;
            } else if (t == VIVO && estado == Estado.LIGADO && confere(daVez, p, n)) { jogador = b.get(); desenho = b.get(); visto = nanos; }
            else if (t == TCHAU && estado == Estado.LIGADO && confere(daVez, p, n)) estado = Estado.ACABOU;
            return antes != estado || d != desenho;
        } catch (BufferUnderflowException | IllegalArgumentException e) { return false; }
    }

    /** Uma medida dos sensores: força em m/s² e giro em rad/s, nos eixos do Android, e a hora dela em ns */
    public synchronized void mede(long quando, float[] a, float[] g) {
        if (tem == MEDIDAS) {
            float[] velha = m[0];
            for (int i = 1; i < MEDIDAS; i++) { t[i - 1] = t[i]; m[i - 1] = m[i]; }
            m[MEDIDAS - 1] = velha; tem--;
        }
        t[tem] = quando;
        for (int i = 0; i < 3; i++) { m[tem][i] = a[i]; m[tem][3 + i] = g[i]; }
        tem++;
    }

    /** O pacote com as últimas medidas e os botões de agora. null se não está ligado */
    public synchronized byte[] mexe(int botoes, float x, float y) {
        if (estado != Estado.LIGADO) return null;
        ByteBuffer b = novo(MEXE).putInt(++numero).putInt(botoes).put((byte) Math.round(limita(x) * 127)).put((byte) Math.round(limita(y) * 127)).put((byte) tem).putLong(tem == 0 ? 0 : t[0]);
        for (int i = 0; i < tem; i++) {
            b.putInt((int) ((t[i] - t[0]) / 1000));
            for (int e = 0; e < 6; e++) b.putShort((short) Math.max(-32767, Math.min(32767, Math.round(m[i][e] * (e < 3 ? POR_FORCA : POR_GIRO)))));
        }
        return selado(b, daVez);
    }
    private static float limita(float x) { return Math.max(-1, Math.min(1, x)); }

    /** O jogo parou de responder: volta a pedir, com a chave que já tem */
    public synchronized boolean perdido(long nanos) {
        if (estado != Estado.LIGADO || nanos - visto < 3_000_000_000L) return false;
        pede(alvo, guardada);
        return true;
    }
    public synchronized byte[] tchau() { return estado == Estado.LIGADO ? selado(novo(TCHAU).putLong(0), daVez) : null; }
}
