// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * O que passa entre o celular que é controle e o aparelho onde o jogo roda, em pacotes UDP pequenos na rede da casa. Todo pacote começa com FJC, a versão e o tipo.
 *
 *   PROCURA  celular para todos: quem está com um jogo esperando um celular?
 *   ACHEI    resposta: o nome do aparelho, o do jogo, um número sorteado e, no fim, o desenho dos botões
 *   PEDE     celular para um: quem é, o nome, um número sorteado, e a prova de que já foi aceito antes, se foi
 *   ESPERA   a pessoa ainda não respondeu na tela do jogo
 *   ACEITO   qual jogador ele é e, só na primeira vez, a chave que vale daí em diante
 *   NAO      recusado, ou os lugares já têm dono
 *   MEXE     200 medidas por segundo e os botões, com a assinatura da chave. Num desenho deitado não vão medidas, e no fim vai o segundo direcional
 *   VIVO     do jogo para o celular, duas vezes por segundo, com a assinatura
 *   TCHAU    um dos dois saiu
 *   ECO      o celular pergunta quatro vezes por segundo, e o jogo devolve na hora: é a medida do atraso que aparece na tela do celular. Quem é de antes dele não responde
 */
public final class Recado {
    private Recado() {}
    public static final int PORTA = 47813, MAXIMO = 512, VERSAO = 1;
    public static final int PROCURA = 1, ACHEI = 2, PEDE = 3, ESPERA = 4, ACEITO = 5, NAO = 6, MEXE = 7, VIVO = 8, TCHAU = 9, ECO = 10;
    public static final int RECUSADO = 1, CHEIO = 2, OUTRA_VERSAO = 3;
    /** Quantas medidas vão em cada pacote: as novas e as anteriores de novo, para um pacote perdido não fazer falta */
    public static final int MEDIDAS = 6;
    static final int SELO = 8;
    static final float POR_FORCA = 400, POR_GIRO = 900;   // 81 m/s² e 36 rad/s cabem em 16 bits

    /** Os botões, um bit cada. Cada console dá a eles o nome dele */
    public static final int A = 1, B = 2, UM = 4, DOIS = 8, MENOS = 16, MAIS = 32, CASA = 64, CIMA = 128, BAIXO = 256, ESQUERDA = 512, DIREITA = 1024, C = 2048, Z = 4096, CENTRALIZA = 8192, ZL = 16384, ZR = 32768, CLIQUE = 65536, CLIQUE2 = 1 << 21;

    /**
     * Junto dos botões, em todo pacote: a posição que a pessoa registrou ao entrar (Posicao, 0 sem ela), e qual registro é, de 0 a 3, para o jogo ver um novo. As medidas já vêm
     * giradas por ela. Um Forja de antes disso não olha estes bits
     */
    static final int POSICAO = 17, REGISTRO = 19, DOS_BOTOES = (1 << POSICAO) - 1 | CLIQUE2;

    /** Os desenhos de botões que o jogo pede ao celular */
    public static final int WII = 0, WII_NUNCHUK = 1, WIIU = 2, SWITCH = 3, SNES = 4, N64 = 5, GAMECUBE = 6, PS2 = 7, COMPLETO = 8, GAMEPAD = 9;
    /**
     * Os que se seguram deitados, com as duas mãos: só botões e direcionais, sem movimento. Os nomes dos botões de cada um:
     * SNES e COMPLETO (GamePad do Wii U, Pro Controller): X é UM, Y é DOIS, L e R são C e Z. N64: os C são UM (cima), DOIS (baixo), CLIQUE (esquerda) e CLIQUE2 (direita), L e R são C e Z, e o Z é ZL.
     * GAMECUBE: X é UM, Y é DOIS, L e R são ZL e ZR, e o Z é Z. PS2: ✕ A, ○ B, △ UM, □ DOIS, L1 C, R1 Z, L2 ZL, R2 ZR, L3 CLIQUE, R3 CLIQUE2
     */
    public static boolean deitado(int desenho) { return desenho >= SNES && desenho <= GAMEPAD; }
    /** O celular manda as medidas dos sensores. O GAMEPAD é o único deitado que se mexe: os botões são os do COMPLETO, e as medidas vão nos eixos dele, x para a direita e y para o alto da tela */
    public static boolean mexe(int desenho) { return !deitado(desenho) || desenho == GAMEPAD; }

    static ByteBuffer novo(int tipo) { return ByteBuffer.allocate(MAXIMO).put((byte) 'F').put((byte) 'J').put((byte) 'C').put((byte) VERSAO).put((byte) tipo); }
    static void poe(ByteBuffer b, String s) {
        byte[] t = s.getBytes(StandardCharsets.UTF_8);
        int n = Math.min(t.length, 60);
        while (n < t.length && n > 0 && (t[n] & 0xC0) == 0x80) n--;   // sem partir uma letra ao meio
        b.put((byte) n).put(t, 0, n);
    }
    /** Um nome que veio de fora vai para a tela: só letras que se veem, e poucas */
    static String texto(ByteBuffer b) {
        byte[] t = new byte[Math.min(b.get() & 255, 60)];
        b.get(t);
        return new String(t, StandardCharsets.UTF_8).replaceAll("[\\p{C}\\p{Zl}\\p{Zp}]", "").trim();
    }
    static byte[] bytes(ByteBuffer b, int n) { byte[] r = new byte[n]; b.get(r); return r; }
    static byte[] pronto(ByteBuffer b) { return Arrays.copyOf(b.array(), b.position()); }
    static byte[] selado(ByteBuffer b, byte[] chave) { b.put(selo(chave, b.array(), b.position())); return pronto(b); }

    /** O tipo, ou 0 se o pacote não é nosso. De outra versão, o negativo dele */
    static int tipo(byte[] p, int n) { return n < 5 || p[0] != 'F' || p[1] != 'J' || p[2] != 'C' ? 0 : p[3] == VERSAO ? p[4] : -p[4]; }

    static byte[] selo(byte[] chave, byte[] p, int n) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(chave, "HmacSHA256"));
            m.update(p, 0, n);
            return Arrays.copyOf(m.doFinal(), SELO);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    static boolean confere(byte[] chave, byte[] p, int n) { return n > 5 + SELO && MessageDigest.isEqual(selo(chave, p, n - SELO), Arrays.copyOfRange(p, n - SELO, n)); }
    /** A chave só desta vez: um pacote guardado de outro dia não vale */
    static byte[] daVez(byte[] chave, byte[] a, byte[] b) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(chave, "HmacSHA256"));
            m.update(a); m.update(b);
            return m.doFinal();
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    /** Os quatro números que aparecem nas duas telas, para a pessoa ver que é o celular dela */
    static String codigo(byte[] quem, byte[] a, byte[] b) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(quem); d.update(a);
            byte[] r = d.digest(b);
            return String.format(java.util.Locale.ROOT, "%04d", ((r[0] & 255) << 16 | (r[1] & 255) << 8 | r[2] & 255) % 10000);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}
