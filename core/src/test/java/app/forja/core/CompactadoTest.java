// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Aqui o zstd é trocado pelo deflate: o que se prova são as tabelas, a cifra e a conferência. O zstd de verdade roda no teste do app (scripts/teste_funcao.py) */
public class CompactadoTest {
    @Rule public final TemporaryFolder t = new TemporaryFolder();
    private static final Compactado.Zstd TROCADO = InflaterInputStream::new;
    private static final int CABECA = 0x4000;

    static byte[] sha(byte[] b) throws Exception { return MessageDigest.getInstance("SHA-256").digest(b); }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    static byte[] junta(byte[]... l) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] b : l) o.write(b, 0, b.length); return o.toByteArray(); }
    static byte[] aperta(byte[] b) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); try (DeflaterOutputStream d = new DeflaterOutputStream(o)) { d.write(b); } return o.toByteArray(); }

    static final class Nca { String nome; byte[] inteiro, ncz; }
    /** Um NCA de mentira com uma faixa sem cifra antes, duas cifradas (CTR e CTR-EX), uma que não muda, e o NCZ dele */
    static Nca nca(int semente, int tam, int bloco) throws Exception {
        Random r = new Random(semente);
        byte[] claro = new byte[tam];
        for (int i = 0; i < tam; i++) claro[i] = (byte) (i % 7 == 0 ? r.nextInt(8) : i >> 9);
        for (int i = tam / 2; i < tam / 2 + 9000; i++) claro[i] = (byte) r.nextInt();   // um pedaço que não comprime
        int[][] faixas = {{0x4400, 0x9000, 3}, {0xd400, 0x1230, 4}, {0xe630, tam - 0xe630 - 77, 3}, {tam - 77, 77, 1}};
        ByteBuffer s = ByteBuffer.allocate(0x10 + 0x40 * faixas.length).order(ByteOrder.LITTLE_ENDIAN);
        s.put("NCZSECTN".getBytes()).putLong(faixas.length);
        byte[] inteiro = claro.clone();
        for (int[] f : faixas) {
            byte[] k = new byte[16], c = new byte[16]; r.nextBytes(k); r.nextBytes(c);
            s.putLong(f[0]).putLong(f[1]).putLong(f[2]).putLong(0).put(k).put(c);
            if (f[2] != 3 && f[2] != 4) continue;
            // como o console: a conta anda de 16 em 16 bytes desde o começo do NCA
            Cipher x = Cipher.getInstance("AES/CTR/NoPadding");
            x.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k, "AES"), new IvParameterSpec(ByteBuffer.allocate(16).put(c, 0, 8).putLong(0).array()));
            byte[] tudo = x.doFinal(claro);
            System.arraycopy(tudo, f[0], inteiro, f[0], f[1]);
        }
        Nca n = new Nca(); n.inteiro = inteiro; n.nome = hex(sha(inteiro)).substring(0, 32);
        byte[] corpo = Arrays.copyOfRange(claro, CABECA, tam), cabeca = Arrays.copyOf(inteiro, CABECA);
        if (bloco == 0) { n.ncz = junta(cabeca, s.array(), aperta(corpo)); return n; }
        int q = (corpo.length + bloco - 1) / bloco;
        ByteBuffer b = ByteBuffer.allocate(0x18 + 4 * q).order(ByteOrder.LITTLE_ENDIAN);
        b.put("NCZBLOCK".getBytes()).put((byte) 2).put((byte) 1).put((byte) 0).put((byte) Integer.numberOfTrailingZeros(bloco)).putInt(q).putLong(corpo.length);
        byte[] dados = {};
        for (int i = 0; i < q; i++) { byte[] p = Arrays.copyOfRange(corpo, i * bloco, Math.min(corpo.length, (i + 1) * bloco)), z = aperta(p); if (z.length >= p.length) z = p; b.putInt(z.length); dados = junta(dados, z); }
        n.ncz = junta(cabeca, s.array(), b.array(), dados);
        return n;
    }
    static byte[] tabela(boolean hfs, String[] nomes, byte[][] dados) throws Exception {
        ByteArrayOutputStream n = new ByteArrayOutputStream();
        int[] em = new int[nomes.length];
        for (int i = 0; i < nomes.length; i++) { em[i] = n.size(); n.write(nomes[i].getBytes()); n.write(0); }
        int um = hfs ? 0x40 : 0x18;
        while ((0x10 + um * nomes.length + n.size()) % 0x20 != 0) n.write(0);
        ByteBuffer b = ByteBuffer.allocate(0x10 + um * nomes.length + n.size()).order(ByteOrder.LITTLE_ENDIAN);
        b.put((hfs ? "HFS0" : "PFS0").getBytes()).putInt(nomes.length).putInt(n.size()).putInt(0);
        long o = 0;
        for (int i = 0; i < nomes.length; i++) {
            b.putLong(o).putLong(dados[i].length).putInt(em[i]);
            if (hfs) { int k = Math.min(0x200, dados[i].length); if (nomes[i].equals("secure") || nomes[i].equals("normal")) k = (int) tamTabela(dados[i]); b.putInt(k).putLong(0).put(sha(Arrays.copyOf(dados[i], k))); } else b.putInt(0);
            o += dados[i].length;
        }
        b.put(n.toByteArray());
        return junta(b.array(), junta(dados));
    }
    static long tamTabela(byte[] h) { ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); return 0x10 + 0x40L * b.getInt(4) + b.getInt(8); }
    static byte[] cartucho(byte[] raiz) throws Exception {
        ByteBuffer b = ByteBuffer.allocate(0xf000).order(ByteOrder.LITTLE_ENDIAN);
        new Random(5).nextBytes(b.array());
        b.position(0x100); b.put("HEAD".getBytes()); b.putLong(0x130, 0xf000); int k = (int) tamTabela(raiz); b.putLong(0x138, k); b.position(0x140); b.put(sha(Arrays.copyOf(raiz, k)));
        return junta(b.array(), raiz);
    }
    private byte[] abre(byte[] z, String nome) throws IOException {
        File f = new File(t.getRoot(), nome), p = new File(t.getRoot(), "saida");
        Files.write(f.toPath(), z);
        Compactado c = Compactado.le(f);
        long[] ult = {0};
        c.escreve(p, TROCADO, n -> { assertTrue(n >= ult[0]); ult[0] = n; }, () -> false);
        assertEquals(c.tamanho(), p.length()); assertEquals(c.tamanho(), ult[0]);
        assertArrayEquals("o da pessoa não muda", z, Files.readAllBytes(f.toPath()));
        return Files.readAllBytes(p.toPath());
    }

    @Test public void nszVoltaASerONspDeAntes() throws Exception {
        Nca a = nca(1, 5_300_123, 0), b = nca(2, 400_000, 1 << 14), c = nca(3, 9_000_000, 1 << 20);
        byte[] meta = new byte[3000], tik = new byte[704]; new Random(9).nextBytes(meta);
        String[] n = {a.nome + ".nca", b.nome + ".nca", hex(sha(meta)).substring(0, 32) + ".cnmt.nca", "x.tik", c.nome + ".nca"}, z = {a.nome + ".ncz", b.nome + ".ncz", n[2], n[3], c.nome + ".ncz"};
        byte[] antes = tabela(false, n, new byte[][] {a.inteiro, b.inteiro, meta, tik, c.inteiro}), nsz = tabela(false, z, new byte[][] {a.ncz, b.ncz, meta, tik, c.ncz});
        assertTrue(nsz.length < antes.length);
        assertArrayEquals(antes, abre(nsz, "jogo.nsz"));
        assertArrayEquals("um .nsp sem nada compactado sai igual", antes, abre(antes, "jogo.nsp"));
    }
    @Test public void xczVoltaASerOXciDeAntes() throws Exception {
        Nca a = nca(4, 3_000_001, 1 << 17), b = nca(5, 700_000, 0);
        byte[] normal = tabela(true, new String[] {"n.cnmt.nca"}, new byte[][] {new byte[500]}), vazio = tabela(true, new String[] {}, new byte[][] {});
        String[] p = {"update", "normal", "secure"};
        byte[] antes = tabela(true, p, new byte[][] {vazio, normal, tabela(true, new String[] {a.nome + ".nca", b.nome + ".nca"}, new byte[][] {a.inteiro, b.inteiro})});
        byte[] z = tabela(true, p, new byte[][] {vazio, normal, tabela(true, new String[] {a.nome + ".ncz", b.nome + ".ncz"}, new byte[][] {a.ncz, b.ncz})});
        assertArrayEquals(cartucho(antes), abre(cartucho(z), "jogo.xcz"));
        byte[] frente = new byte[0x1000];   // a cópia com o bloco do cartucho antes
        assertArrayEquals(junta(frente, cartucho(antes)), abre(junta(frente, cartucho(z)), "jogo2.xcz"));
    }
    @Test public void oRuimNaoPassa() throws Exception {
        for (int bloco : new int[] {0, 1 << 15}) {
            Nca a = nca(6, 900_000, bloco);
            byte[] bom = tabela(false, new String[] {a.nome + ".ncz"}, new byte[][] {a.ncz});
            for (int corte : new int[] {0, 3, 40, 0x3000, 0x4020, 0x4100, 0x4130, bom.length / 2, bom.length - 1}) recusa(Arrays.copyOf(bom, corte));
            for (int i : new int[] {0x4000 + 0x40, bom.length / 2, bom.length - 500, 0x1000}) { byte[] x = bom.clone(); x[i] ^= 0x10; recusa(x); }   // um bit trocado no aparelho ou na cópia
        }
        Random r = new Random(3); Nca a = nca(7, 300_000, 1 << 14); byte[] bom = tabela(false, new String[] {a.nome + ".ncz"}, new byte[][] {a.ncz});
        for (int i = 0; i < 300; i++) { byte[] x = bom.clone(); for (int k = 0; k < 3; k++) { int o = r.nextInt(4) == 0 ? r.nextInt(0x60) : 0x4040 + r.nextInt(0x200); x[o] = (byte) r.nextInt(); } File f = new File(t.getRoot(), "r.nsz"); Files.write(f.toPath(), x); try { abre(x, "r.nsz"); } catch (IOException e) { frase(e); } }
    }
    private void recusa(byte[] x) throws Exception { try { abre(x, "ruim.nsz"); fail("aceitou"); } catch (IOException e) { frase(e); } }
    private static void frase(IOException e) { assertTrue(String.valueOf(e), e.getMessage() != null && e.getMessage().startsWith("ru") | e.getMessage().startsWith("r.nsz") && e.getMessage().endsWith(".")); }
    @Test public void paraNoMeio() throws Exception {
        Nca a = nca(8, 12_000_000, 0);
        File f = new File(t.getRoot(), "p.nsz"); Files.write(f.toPath(), tabela(false, new String[] {a.nome + ".ncz"}, new byte[][] {a.ncz}));
        int[] n = {0};
        try { Compactado.le(f).escreve(new File(t.getRoot(), "s"), TROCADO, x -> { }, () -> ++n[0] > 2); fail(); } catch (Compactado.Parou e) { }
        assertTrue(Compactado.eh(new File("a.NSZ")) && Compactado.eh(new File("b.xcz")) && !Compactado.eh(new File("b.xci")));
    }
}
