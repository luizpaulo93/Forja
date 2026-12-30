// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.Locale;
import java.util.zip.DataFormatException;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;

/** A PS2 disc image as 2048-byte data sectors, whatever holds it: ISO, raw BIN/IMG/MDF (2352 or 2448 bytes a sector), CSO, ZSO, GZ. CHD is read by the PS2 core */
public abstract class Setores implements Closeable {
    public static final int TAM = 2048;

    /** One data sector into out at off */
    public abstract void ler(long lba, byte[] out, int off) throws IOException;

    public static Setores abrir(File f) throws IOException {
        String n = f.getName().toLowerCase(Locale.ROOT);
        byte[] h = new byte[24];
        try (FileInputStream in = new FileInputStream(f)) { if (in.readNBytes(h, 0, 24) < 24) throw new EOFException("arquivo vazio: " + f.getName()); }
        if (h[0] == 'C' && h[1] == 'I' && h[2] == 'S' && h[3] == 'O') return new Cso(f, h, false);
        if (h[0] == 'Z' && h[1] == 'I' && h[2] == 'S' && h[3] == 'O') return new Cso(f, h, true);
        if ((h[0] & 0xff) == 0x1f && (h[1] & 0xff) == 0x8b) return new Corrido(() -> new GZIPInputStream(new FileInputStream(f), 1 << 16));
        if (h[0] == 'M' && h[1] == 'C' && h[2] == 'o' && h[3] == 'm') throw new IOException("CHD: " + n);
        return new Cru(f);
    }

    /** O mesmo, com CHD de DVD: os de PSP */
    static Setores abrirDvd(File f) throws IOException {
        byte[] h = new byte[8];
        try (FileInputStream in = new FileInputStream(f)) { if (in.readNBytes(h, 0, 8) < 8) throw new EOFException("arquivo vazio: " + f.getName()); }
        return new String(h, java.nio.charset.StandardCharsets.ISO_8859_1).equals("MComprHD") ? new Chd(f) : abrir(f);
    }

    /** An uncompressed image. The layout is found by where the ISO 9660 descriptor's "CD001" is: some images carry 150 lead-in sectors (NRG, MDF) */
    static final class Cru extends Setores {
        private static final int[][] FORMAS = {{2048, 0}, {2352, 24}, {2352, 16}, {2448, 24}, {2448, 16}, {2336, 8}, {2352, 0}, {2448, 0}};
        private final RandomAccessFile f;
        private final int setor, dado;
        private final long inicio;

        Cru(File arq) throws IOException {
            f = new RandomAccessFile(arq, "r");
            byte[] m = new byte[6];
            for (long lead : new long[] {0, 150, 16}) for (int[] s : FORMAS) {
                long p = (lead + 16) * s[0] + s[1];
                if (p + 6 > f.length()) continue;
                f.seek(p); f.readFully(m);
                if (m[0] == 1 && m[1] == 'C' && m[2] == 'D' && m[3] == '0' && m[4] == '0' && m[5] == '1') { setor = s[0]; dado = s[1]; inicio = lead * s[0]; return; }
            }
            f.close();
            throw new IOException("nao parece um disco: " + arq.getName());
        }
        @Override public void ler(long lba, byte[] out, int off) throws IOException { f.seek(inicio + lba * setor + dado); f.readFully(out, off, TAM); }
        @Override public void close() throws IOException { f.close(); }
    }

    /** CSO v1 (deflate) and ZSO (LZ4 blocks): a table of block offsets, the top bit for a stored block */
    static final class Cso extends Setores {
        private final RandomAccessFile f;
        private final int bloco, desloca, cab;
        private final long total;
        private final boolean lz4;
        private long atual = -1;
        private byte[] dados;

        Cso(File arq, byte[] h, boolean lz4) throws IOException {
            this.lz4 = lz4;
            f = new RandomAccessFile(arq, "r");
            int hs = le32(h, 4);
            cab = 24;
            total = le32(h, 8) & 0xffffffffL | (long) le32(h, 12) << 32;
            bloco = le32(h, 16);
            desloca = h[21];
            if (h[20] > 1 || bloco < 512 || bloco > 1 << 20 || total <= 0 || desloca < 0 || desloca > 31 || hs != 0 && hs != 24) { f.close(); throw new IOException("CSO nao suportado: " + arq.getName()); }
        }
        private byte[] bloco(long n) throws IOException {
            if (n == atual) return dados;
            byte[] t = new byte[8];
            f.seek(cab + n * 4); f.readFully(t);
            long a = (le32(t, 0) & 0x7fffffffL) << desloca, b = (le32(t, 4) & 0x7fffffffL) << desloca;
            boolean cru = le32(t, 0) < 0;
            int len = (int) Math.min(b - a, (long) bloco * 2 + 64);
            if (len <= 0 || a + len > f.length() + 64) throw new IOException("CSO danificado");
            byte[] c = new byte[(int) Math.min(len, f.length() - a)];
            f.seek(a); f.readFully(c);
            byte[] o = new byte[bloco];
            if (cru) System.arraycopy(c, 0, o, 0, Math.min(c.length, bloco));
            else if (lz4) lz4(c, o);
            else {
                Inflater inf = new Inflater(true);
                try { inf.setInput(c); int k = 0, r; while (k < bloco && (r = inf.inflate(o, k, bloco - k)) > 0) k += r; }
                catch (DataFormatException e) { throw new IOException("CSO danificado", e); } finally { inf.end(); }
            }
            atual = n; dados = o;
            return o;
        }
        @Override public void ler(long lba, byte[] out, int off) throws IOException {
            long p = lba * TAM;
            if (p + TAM > total) throw new EOFException();
            for (int k = 0; k < TAM; ) {
                byte[] b = bloco((p + k) / bloco);
                int i = (int) ((p + k) % bloco), n = Math.min(TAM - k, bloco - i);
                System.arraycopy(b, i, out, off + k, n);
                k += n;
            }
        }
        @Override public void close() throws IOException { f.close(); }
    }

    interface Fonte { InputStream abre() throws IOException; }

    /** A gzip image, or one inside a package, has no index: forward reads go on, a backward one starts over */
    static class Corrido extends Setores {
        private final Fonte fonte;
        private InputStream in;
        private long pos;
        Corrido(Fonte f) throws IOException { fonte = f; abre(); }
        private void abre() throws IOException { if (in != null) in.close(); in = fonte.abre(); pos = 0; }
        @Override public void ler(long lba, byte[] out, int off) throws IOException {
            long p = lba * TAM;
            if (p < pos) abre();
            SyncPs2.pula(in, p - pos);
            if (in.readNBytes(out, off, TAM) < TAM) throw new EOFException();
            pos = p + TAM;
        }
        @Override public void close() throws IOException { in.close(); }
    }

    static int le32(byte[] b, int o) { return b[o] & 0xff | (b[o + 1] & 0xff) << 8 | (b[o + 2] & 0xff) << 16 | b[o + 3] << 24; }

    /** One LZ4 block; what is after the block's own end (the padding of an aligned ZSO) is not read once out is full */
    static void lz4(byte[] in, byte[] out) throws IOException {
        int i = 0, o = 0;
        try {
            while (i < in.length && o < out.length) {
                int t = in[i++] & 0xff, n = t >> 4;
                if (n == 15) { int x; do { x = in[i++] & 0xff; n += x; } while (x == 255); }
                System.arraycopy(in, i, out, o, n); i += n; o += n;
                if (o >= out.length || i >= in.length) return;
                int d = in[i] & 0xff | (in[i + 1] & 0xff) << 8; i += 2;
                int m = t & 15;
                if (m == 15) { int x; do { x = in[i++] & 0xff; m += x; } while (x == 255); }
                m += 4;
                if (d == 0 || d > o) throw new IOException("ZSO danificado");
                for (int k = 0; k < m; k++, o++) out[o] = out[o - d];
            }
        } catch (IndexOutOfBoundsException e) { throw new IOException("ZSO danificado", e); }
    }
}
