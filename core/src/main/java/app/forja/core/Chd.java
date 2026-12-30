// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import org.tukaani.xz.LZMAInputStream;

/** Um disco em CHD versão 5, dos feitos pelo chdman com createdvd (LZMA, Deflate, Huffman ou Zstandard). Os de CD, que são os de PS1 e de alguns PS2, ficam com o núcleo do PS2 */
final class Chd extends Setores {
    private static final int LZMA = 0x6c7a6d61, ZLIB = 0x7a6c6962, HUFF = 0x68756666, ZSTD = 0x7a737464;
    private final RandomAccessFile f;
    private final int[] codec = new int[4];
    private final long total; private final int pedaco;
    private byte[] tipo; private long[] onde; private int[] tam;
    private long atual = -1; private byte[] dados;

    Chd(File arq) throws IOException {
        f = new RandomAccessFile(arq, "r");
        try {
            byte[] h = parte(0, 124);
            if (be(h, 12, 4) != 5) throw new IOException("CHD de uma versão antiga: " + arq.getName());
            for (int i = 0; i < 4; i++) codec[i] = (int) be(h, 16 + i * 4, 4);
            total = be(h, 32, 8); pedaco = (int) be(h, 56, 4);
            if (be(h, 60, 4) != TAM || pedaco < TAM || pedaco > 1 << 24 || total <= 0) throw new IOException("CHD de CD: " + arq.getName());
            for (int i = 104; i < 124; i++) if (h[i] != 0) throw new IOException("CHD que depende de outro: " + arq.getName());
            mapa(be(h, 40, 8), (int) ((total + pedaco - 1) / pedaco));
        } catch (IOException | RuntimeException e) { f.close(); throw e instanceof IOException ? (IOException) e : new IOException("CHD danificado", e); }
    }

    private byte[] parte(long de, int n) throws IOException { byte[] b = new byte[n]; f.seek(de); f.readFully(b); return b; }
    private static long be(byte[] b, int o, int n) { long v = 0; for (int i = 0; i < n; i++) v = v << 8 | b[o + i] & 0xff; return v; }

    private void mapa(long de, int n) throws IOException {
        if (n > 1 << 24) throw new IOException("CHD danificado");
        tipo = new byte[n]; onde = new long[n]; tam = new int[n];
        if (codec[0] == 0) {
            byte[] m = parte(de, n * 4);
            for (int i = 0; i < n; i++) { long x = be(m, i * 4, 4); tipo[i] = 4; onde[i] = x * pedaco; tam[i] = x == 0 ? 0 : pedaco; }   // zero: um pedaço nunca escrito
            return;
        }
        byte[] h = parte(de, 16);
        Bits b = new Bits(parte(de + 16, (int) be(h, 0, 4)));
        long p = be(h, 4, 6), ultimo = 0;
        int bt = h[12], bs = h[13], bp = h[14];
        Huff a = new Huff(16, 8);
        a.arvore(b);
        for (int i = 0, repete = 0, antes = 0; i < n; i++) {
            if (repete > 0) { tipo[i] = (byte) antes; repete--; continue; }
            int v = a.le(b);
            if (v == 7) { tipo[i] = (byte) antes; repete = 2 + a.le(b); }
            else if (v == 8) { tipo[i] = (byte) antes; repete = 18 + (a.le(b) << 4); repete += a.le(b); }
            else tipo[i] = (byte) (antes = v);
        }
        for (int i = 0; i < n; i++) {
            int t = tipo[i];
            if (t < 4) { onde[i] = p; p += tam[i] = b.le(bt); b.le(16); }
            else if (t == 4) { onde[i] = p; p += tam[i] = pedaco; b.le(16); }
            else if (t == 5) onde[i] = ultimo = b.le(bs);
            else if (t == 9 || t == 10) { if (t == 10) ultimo++; onde[i] = ultimo; tipo[i] = 5; }
            else if (t == 6) b.le(bp);
        }
    }

    private byte[] pedaco(long n) throws IOException {
        if (n == atual) return dados;
        int i = (int) n;
        for (int k = 0; tipo[i] == 5; k++) { if (k > 64 || onde[i] >= tipo.length) throw new IOException("CHD danificado"); i = (int) onde[i]; }
        byte[] o;
        if (tipo[i] == 4) o = tam[i] == 0 ? new byte[pedaco] : parte(onde[i], pedaco);
        else if (tipo[i] < 4) {
            byte[] c = parte(onde[i], tam[i]);
            switch (codec[tipo[i]]) {
                case ZLIB: {
                    o = new byte[pedaco];
                    Inflater x = new Inflater(true);
                    try { x.setInput(c); int k = 0, r; while (k < pedaco && (r = x.inflate(o, k, pedaco - k)) > 0) k += r; if (k < pedaco) throw new IOException("CHD danificado"); }
                    catch (DataFormatException e) { throw new IOException("CHD danificado", e); } finally { x.end(); }
                    break;
                }
                case LZMA: { o = new byte[pedaco]; try (DataInputStream x = new DataInputStream(new LZMAInputStream(new ByteArrayInputStream(c), pedaco, (byte) 93, Math.max(4096, pedaco)))) { x.readFully(o); } break; }
                case HUFF: { Bits b = new Bits(c); Huff h = new Huff(256, 16); h.arvoreHuffman(b); o = new byte[pedaco]; for (int k = 0; k < pedaco; k++) o[k] = (byte) h.le(b); break; }
                case ZSTD: o = Zstd.abre(c, pedaco); break;
                default: throw new IOException("CHD com uma compressão que não conheço");
            }
            if (o.length != pedaco) throw new IOException("CHD danificado");
        } else throw new IOException("CHD que depende de outro");
        atual = n; dados = o;
        return o;
    }

    @Override public void ler(long lba, byte[] out, int off) throws IOException {
        long p = lba * TAM;
        if (p < 0 || p + TAM > total) throw new EOFException();
        for (int k = 0; k < TAM; ) { byte[] b = pedaco((p + k) / pedaco); int i = (int) ((p + k) % pedaco), n = Math.min(TAM - k, pedaco - i); System.arraycopy(b, i, out, off + k, n); k += n; }
    }
    @Override public void close() throws IOException { f.close(); }

    // ---- Huffman ----

    private static final class Bits {
        final byte[] b; long p;
        Bits(byte[] b) { this.b = b; }
        int olha(int n) { long v = 0; int i = (int) (p >> 3); for (int k = 0; k < 5; k++) v = v << 8 | (i + k < b.length ? b[i + k] & 0xff : 0); return n == 0 ? 0 : (int) (v >>> 40 - (int) (p & 7) - n & (1L << n) - 1); }
        int le(int n) { int v = olha(n); p += n; return v; }
    }
    private static final class Huff {
        final int n, max; final int[] bits; int[] tabela;
        Huff(int n, int max) { this.n = n; this.max = max; bits = new int[n]; }

        void arvore(Bits b) throws IOException {
            int nb = max >= 16 ? 5 : max >= 8 ? 4 : 3;
            for (int i = 0; i < n; ) {
                int x = b.le(nb);
                if (x != 1) { bits[i++] = x; continue; }
                x = b.le(nb);
                if (x == 1) { bits[i++] = 1; continue; }
                for (int r = b.le(nb) + 3; r > 0 && i < n; r--) bits[i++] = x;
            }
            monta();
        }
        void arvoreHuffman(Bits b) throws IOException {
            Huff p = new Huff(24, 6);
            p.bits[0] = b.le(3);
            int comeca = b.le(3) + 1, x = 0;
            for (int i = 1; i < 24; i++) if (i >= comeca && x != 7) { x = b.le(3); p.bits[i] = x == 7 ? 0 : x; }
            p.monta();
            int cheio = 32 - Integer.numberOfLeadingZeros(n - 9), ultimo = 0;
            for (int i = 0; i < n; ) {
                int v = p.le(b);
                if (v != 0) { bits[i++] = ultimo = v - 1; continue; }
                int r = b.le(3) + 2;
                if (r == 9) r += b.le(cheio);
                for (; r > 0 && i < n; r--) bits[i++] = ultimo;
            }
            monta();
        }
        private void monta() throws IOException {
            int[] h = new int[33];
            for (int x : bits) if (x > max) throw new IOException("CHD danificado"); else h[x]++;
            int de = 0;
            for (int k = 32; k > 0; k--) { int prox = de + h[k] >> 1; h[k] = de; de = prox; }
            tabela = new int[1 << max];
            for (int i = 0; i < n; i++) if (bits[i] > 0) { int c = h[bits[i]]++, s = max - bits[i]; for (int k = c << s; k < c + 1 << s && k < tabela.length; k++) tabela[k] = i << 5 | bits[i]; }
        }
        int le(Bits b) { int x = tabela[b.olha(max)]; b.p += x & 31; return x >> 5; }
    }
}
