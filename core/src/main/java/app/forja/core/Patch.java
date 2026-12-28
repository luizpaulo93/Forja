// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.Adler32;
import java.util.zip.CRC32;

/**
 * Applies a translation or dubbing patch to a copy of a disc image: IPS, BPS, PPF 1/2/3 and xdelta (VCDIFF, with or without its LZMA compression). The
 * player's own image is only read. The result is written beside the target name and takes it when it is complete, so a stopped run leaves no half disc.
 */
public final class Patch {
    private Patch() {}

    /** done and total in bytes of the new image (total 0 when the patch does not say); false stops the run */
    public interface Progresso { boolean passo(long feito, long total); }

    public static final class Parou extends IOException { Parou() { super("cancelado"); } }

    public static boolean suporta(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        return n.endsWith(".xdelta") || n.endsWith(".xdelta3") || n.endsWith(".vcdiff") || n.endsWith(".xd3") || n.endsWith(".ips") || n.endsWith(".bps") || n.endsWith(".ppf");
    }

    public static void aplicar(File original, File patch, File saida, Progresso p) throws IOException {
        if (original.getCanonicalFile().equals(saida.getCanonicalFile())) throw new IOException("a saida nao pode ser o proprio jogo");
        byte[] h = new byte[8];
        try (InputStream in = new FileInputStream(patch)) { if (in.readNBytes(h, 0, 8) < 5) throw new IOException("patch vazio"); }
        String m = new String(h, StandardCharsets.ISO_8859_1);
        File tmp = new File(saida.getPath() + ".parte");
        Progresso q = p == null ? (a, b) -> true : p;
        boolean ok = false;
        try {
            if ((h[0] & 0xff) == 0xd6 && (h[1] & 0xff) == 0xc3 && (h[2] & 0xff) == 0xc4) xdelta(original, patch, tmp, q);
            else if (m.startsWith("PATCH")) ips(original, patch, tmp, q);
            else if (m.startsWith("BPS1")) bps(original, patch, tmp, q);
            else if (m.startsWith("PPF")) ppf(original, patch, tmp, q);
            else throw new IOException("formato de patch desconhecido");
            Files.move(tmp.toPath(), saida.toPath(), StandardCopyOption.REPLACE_EXISTING);
            ok = true;
        } finally { if (!ok) Files.deleteIfExists(tmp.toPath()); }
    }

    private static void passo(Progresso p, long a, long b) throws IOException { if (!p.passo(a, b)) throw new Parou(); }

    private static void copia(File de, File para, Progresso p) throws IOException {
        long total = de.length(), feito = 0;
        byte[] b = new byte[1 << 20];
        try (InputStream in = new FileInputStream(de); java.io.OutputStream out = new java.io.FileOutputStream(para)) {
            for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); passo(p, feito += n, total); }
        }
    }

    // ---- IPS ----

    private static void ips(File original, File patch, File saida, Progresso p) throws IOException {
        copia(original, saida, p);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(patch))); RandomAccessFile out = new RandomAccessFile(saida, "rw")) {
            SyncPs2.pula(in, 5);
            while (true) {
                int off = in.readUnsignedByte() << 16 | in.readUnsignedShort();
                if (off == 0x454f46) {   // "EOF", then maybe the size to cut to
                    byte[] c = in.readNBytes(3);
                    if (c.length == 3) out.setLength((c[0] & 0xff) << 16 | (c[1] & 0xff) << 8 | c[2] & 0xff);
                    return;
                }
                int n = in.readUnsignedShort();
                byte[] d;
                if (n == 0) { d = new byte[in.readUnsignedShort()]; Arrays.fill(d, in.readByte()); }
                else { d = new byte[n]; in.readFully(d); }
                out.seek(off); out.write(d);
            }
        }
    }

    // ---- PPF ----

    private static void ppf(File original, File patch, File saida, Progresso p) throws IOException {
        copia(original, saida, p);
        try (RandomAccessFile in = new RandomAccessFile(patch, "r"); RandomAccessFile out = new RandomAccessFile(saida, "rw")) {
            byte[] h = new byte[60];
            in.readFully(h, 0, 56);
            int v = h[5] + 1;   // the method: 0, 1, 2
            if (v < 1 || v > 3) throw new IOException("PPF de versao desconhecida");
            long ini = 56, fim = in.length();
            boolean desfaz = false;
            if (v == 2) { ini = 56 + 4 + 1024; fim = semDiz(in, fim, 4); }
            if (v == 3) {
                in.seek(56); in.readFully(h, 0, 4);
                desfaz = h[2] != 0;
                ini = 60 + (h[1] != 0 ? 1024 : 0);
                fim = semDiz(in, fim, 2);
            }
            in.seek(ini);
            byte[] a = new byte[8], d = new byte[255];
            while (in.getFilePointer() < fim) {
                int w = v == 3 ? 8 : 4;
                in.readFully(a, 0, w);
                long off = 0;
                for (int i = w - 1; i >= 0; i--) off = off << 8 | a[i] & 0xff;
                int n = in.readUnsignedByte();
                in.readFully(d, 0, n);
                if (off < 0 || off + n > out.length() + (1 << 20)) throw new IOException("este patch nao combina com o jogo");
                out.seek(off); out.write(d, 0, n);
                if (desfaz) in.seek(in.getFilePointer() + n);
            }
        }
    }

    /** Where the records end when a FILE_ID.DIZ follows them (its length in the last bytes) */
    private static long semDiz(RandomAccessFile in, long fim, int larg) throws IOException {
        byte[] m = new byte[4 + larg];
        if (fim < 100) return fim;
        in.seek(fim - m.length); in.readFully(m);
        if (m[0] != '.' || m[1] != 'D' || m[2] != 'I' || m[3] != 'Z') return fim;
        long n = 0;
        for (int i = larg - 1; i >= 0; i--) n = n << 8 | m[4 + i] & 0xff;
        return fim - m.length - n - 18 - (larg == 4 ? 16 : 16);   // "@BEGIN_FILE_ID.DIZ" before it, "@END_FILE_ID" and the mark after it
    }

    // ---- BPS ----

    private static void bps(File original, File patch, File saida, Progresso p) throws IOException {
        if (patch.length() > 512L << 20) throw new IOException("patch BPS grande demais");
        byte[] b = Files.readAllBytes(patch.toPath());
        int[] at = {4};
        long de = num(b, at), para = num(b, at), meta = num(b, at);
        at[0] += (int) meta;
        if (original.length() != de) throw new IOException("este patch e de outra versao do jogo (tamanho diferente)");
        int fim = b.length - 12;
        if (crc(original, p) != (Setores.le32(b, fim) & 0xffffffffL)) throw new IOException("este patch e de outra versao do jogo");
        try (RandomAccessFile in = new RandomAccessFile(original, "r"); RandomAccessFile out = new RandomAccessFile(saida, "rw")) {
            out.setLength(0);
            byte[] t = new byte[1 << 20];
            long pos = 0, src = 0, dst = 0;
            while (at[0] < fim) {
                long d = num(b, at), n = (d >> 2) + 1;
                int acao = (int) (d & 3);
                if (pos + n > para) throw new IOException("patch danificado");
                if (acao == 1) { out.seek(pos); out.write(b, at[0], (int) n); at[0] += (int) n; pos += n; }
                else {
                    long a = pos;
                    RandomAccessFile f = in;
                    if (acao >= 2) {
                        long r = num(b, at);
                        long s = (r & 1) != 0 ? -(r >> 1) : r >> 1;
                        if (acao == 2) { a = src += s; src += n; } else { a = dst += s; dst += n; f = out; }
                    }
                    long passo = f == out ? pos - a : t.length;   // a copy from what is being written may run over itself
                    if (passo <= 0 || a < 0) throw new IOException("patch danificado");
                    for (long k = 0; k < n; ) {
                        int c = (int) Math.min(Math.min(n - k, t.length), passo);
                        f.seek(a + k); f.readFully(t, 0, c); out.seek(pos + k); out.write(t, 0, c);
                        k += c;
                    }
                    pos += n;
                }
                passo(p, pos, para);
            }
            if (pos != para) throw new IOException("patch danificado");
        }
        if (crc(saida, p) != (Setores.le32(b, fim + 4) & 0xffffffffL)) throw new IOException("o resultado nao confere; o patch nao foi usado");
    }

    private static long num(byte[] b, int[] at) throws IOException {
        long v = 0, s = 1;
        while (true) {
            if (at[0] >= b.length) throw new EOFException("patch danificado");
            int x = b[at[0]++] & 0xff;
            v += (x & 0x7f) * s;
            if ((x & 0x80) != 0) return v;
            s <<= 7; v += s;
        }
    }

    private static long crc(File f, Progresso p) throws IOException {
        CRC32 c = new CRC32();
        byte[] t = new byte[1 << 20];
        try (InputStream in = new FileInputStream(f)) { for (int n; (n = in.read(t)) > 0; ) { c.update(t, 0, n); passo(p, 0, 0); } }
        return c.getValue();
    }

    // ---- xdelta: VCDIFF (RFC 3284) with xdelta3's window checksum and its LZMA sections ----

    private static final int[][] TABELA = tabela();   // code: type1, size1, mode1, type2, size2, mode2
    private static final int NADA = 0, ADD = 1, RUN = 2, COPY = 3;

    private static int[][] tabela() {
        int[][] t = new int[256][];
        int i = 0;
        t[i++] = new int[] {RUN, 0, 0, NADA, 0, 0};
        for (int s = 0; s <= 17; s++) t[i++] = new int[] {ADD, s, 0, NADA, 0, 0};
        for (int m = 0; m < 9; m++) for (int s = 0; s <= 18; s++) if (s == 0 || s >= 4) t[i++] = new int[] {COPY, s, m, NADA, 0, 0};
        for (int m = 0; m < 6; m++) for (int a = 1; a <= 4; a++) for (int c = 4; c <= 6; c++) t[i++] = new int[] {ADD, a, 0, COPY, c, m};
        for (int m = 6; m < 9; m++) for (int a = 1; a <= 4; a++) t[i++] = new int[] {ADD, a, 0, COPY, 4, m};
        for (int m = 0; m < 9; m++) t[i++] = new int[] {COPY, 4, m, ADD, 1, 0};
        return t;
    }

    /** One of a window's three sections read as varints and bytes */
    private static final class Secao {
        final byte[] b; int i;
        Secao(byte[] b) { this.b = b; }
        int u8() throws IOException { if (i >= b.length) throw new EOFException("patch danificado"); return b[i++] & 0xff; }
        long var() throws IOException { long v = 0; for (int k = 0; k < 10; k++) { int x = u8(); v = v << 7 | x & 0x7f; if ((x & 0x80) == 0) return v; } throw new IOException("patch danificado"); }
        void copia(byte[] out, int o, int n) throws IOException { if (n > b.length - i) throw new EOFException("patch danificado"); System.arraycopy(b, i, out, o, n); i += n; }
    }

    /** xdelta3 keeps one LZMA stream a section kind over all windows; each window appends its piece, flushed, so what it unpacks to can be read at once */
    private static final class Lzma {
        private final class Fila extends InputStream {
            private ByteArrayInputStream atual = new ByteArrayInputStream(new byte[0]);
            @Override public int read() { return atual.read(); }
            @Override public int read(byte[] b, int o, int n) { return atual.read(b, o, n); }
            @Override public int available() { return atual.available(); }
        }
        private final Fila fila = new Fila();
        private InputStream xz;
        byte[] abre(byte[] c) throws IOException {
            Secao s = new Secao(c);
            long n = s.var();
            if (n < 0 || n > 1 << 28) throw new IOException("patch danificado");
            fila.atual = new ByteArrayInputStream(c, s.i, c.length - s.i);
            if (xz == null) xz = new org.tukaani.xz.SingleXZInputStream(fila, 1 << 17);   // KiB: a window's dictionary is 64 MB at most, this stops a hostile one
            byte[] o = new byte[(int) n];
            for (int k = 0; k < o.length; ) { int r = xz.read(o, k, o.length - k); if (r <= 0) throw new EOFException("patch danificado"); k += r; }
            return o;
        }
    }

    private static long var(DataInputStream in) throws IOException {
        long v = 0;
        for (int k = 0; k < 10; k++) { int x = in.readUnsignedByte(); v = v << 7 | x & 0x7f; if ((x & 0x80) == 0) return v; }
        throw new IOException("patch danificado");
    }

    private static byte[] bytes(DataInputStream in, long n) throws IOException {
        if (n < 0 || n > 1 << 28) throw new IOException("patch danificado");
        byte[] b = in.readNBytes((int) n);
        if (b.length < n) throw new EOFException("patch danificado");
        return b;
    }

    private static void xdelta(File original, File patch, File saida, Progresso p) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(patch), 1 << 16));
             RandomAccessFile src = new RandomAccessFile(original, "r"); RandomAccessFile out = new RandomAccessFile(saida, "rw")) {
            out.setLength(0);
            SyncPs2.pula(in, 4);
            int hi = in.readUnsignedByte();
            boolean lzma = false;
            if ((hi & 1) != 0) { int id = in.readUnsignedByte(); if (id != 2) throw new IOException("compressao de xdelta nao suportada (" + id + ")"); lzma = true; }
            if ((hi & 2) != 0) throw new IOException("xdelta com tabela propria nao e suportado");
            if ((hi & 4) != 0) bytes(in, var(in));   // the application header: file names
            Lzma ld = lzma ? new Lzma() : null, li = lzma ? new Lzma() : null, la = lzma ? new Lzma() : null;
            long pos = 0, lido = 0, tamPatch = Math.max(1, patch.length());
            for (int wi; (wi = in.read()) >= 0; ) {
                byte[] seg = new byte[0];
                if ((wi & 3) != 0) {
                    long n = var(in), o = var(in);
                    if (n < 0 || n > 1 << 29) throw new IOException("patch danificado");
                    RandomAccessFile f = (wi & 1) != 0 ? src : out;
                    if (o < 0 || o + n > f.length()) throw new IOException("este patch e de outra versao do jogo");
                    seg = new byte[(int) n];
                    f.seek(o); f.readFully(seg);
                }
                long total = var(in), nAlvo;
                nAlvo = var(in);
                if (nAlvo < 0 || nAlvo > 1 << 28) throw new IOException("patch danificado");
                int di = in.readUnsignedByte();
                long nd = var(in), ni = var(in), na = var(in);
                long soma = -1;
                if ((wi & 4) != 0) soma = in.readInt() & 0xffffffffL;
                byte[] d = bytes(in, nd), i = bytes(in, ni), a = bytes(in, na);
                if ((di & 7) != 0 && !lzma) throw new IOException("patch danificado");
                if ((di & 1) != 0) d = ld.abre(d);
                if ((di & 2) != 0) i = li.abre(i);
                if ((di & 4) != 0) a = la.abre(a);
                byte[] alvo = janela(seg, new Secao(d), new Secao(i), new Secao(a), (int) nAlvo);
                if (soma >= 0) {
                    Adler32 ad = new Adler32();
                    ad.update(alvo, 0, alvo.length);
                    if (ad.getValue() != soma) throw new IOException("este patch e de outra versao do jogo");
                }
                out.seek(pos); out.write(alvo);
                pos += alvo.length;
                lido += total;
                passo(p, Math.min(lido, tamPatch), tamPatch);
            }
        }
    }

    private static byte[] janela(byte[] seg, Secao d, Secao ins, Secao ad, int n) throws IOException {
        byte[] t = new byte[n];
        int o = 0, prox = 0;
        long[] perto = new long[4], igual = new long[3 * 256];
        while (ins.i < ins.b.length) {
            int[] c = TABELA[ins.u8()];
            for (int k = 0; k < 6; k += 3) {
                int tipo = c[k];
                if (tipo == NADA) continue;
                long sz = c[k + 1] == 0 ? ins.var() : c[k + 1];
                if (sz < 0 || sz > n - o) throw new IOException("patch danificado");
                int s = (int) sz;
                if (tipo == ADD) d.copia(t, o, s);
                else if (tipo == RUN) Arrays.fill(t, o, o + s, (byte) d.u8());
                else {
                    int m = c[k + 2];
                    long aqui = (long) seg.length + o, e;
                    if (m == 0) e = ad.var();
                    else if (m == 1) e = aqui - ad.var();
                    else if (m < 6) e = perto[m - 2] + ad.var();
                    else e = igual[(m - 6) * 256 + ad.u8()];
                    if (e < 0 || e >= aqui) throw new IOException("patch danificado");
                    perto[prox] = e; prox = (prox + 1) % 4;
                    igual[(int) (e % (3 * 256))] = e;
                    int x = 0;
                    if (e < seg.length) { x = (int) Math.min(s, seg.length - e); System.arraycopy(seg, (int) e, t, o, x); }
                    for (int f = (int) (e + x - seg.length); x < s; x++) t[o + x] = t[f++];
                }
                o += s;
            }
        }
        if (o != n) throw new IOException("patch danificado");
        return t;
    }
}
