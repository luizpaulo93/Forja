// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.IOException;
import java.util.Arrays;

/** Abre um bloco comprimido em Zstandard (RFC 8878), sem dicionário: é como muitos CHD de PSP são feitos */
final class Zstd {
    private Zstd() {}

    static byte[] abre(byte[] in, int tamanho) throws IOException {
        try { return new Quadro(in, tamanho).tudo(); } catch (IndexOutOfBoundsException e) { throw new IOException("Zstandard danificado", e); }
    }

    // ---- As tabelas ----

    /** Uma tabela FSE: para cada estado, o símbolo, quantos bits ler e de onde somar */
    private static final class Fse { int log; byte[] simbolo, bits; short[] base; }

    private static Fse fse(int[] normal, int n, int log) throws IOException {
        int tam = 1 << log, alto = tam - 1;
        Fse t = new Fse();
        t.log = log; t.simbolo = new byte[tam]; t.bits = new byte[tam]; t.base = new short[tam];
        int[] proximo = new int[n];
        for (int s = 0; s < n; s++) if (normal[s] == -1) { t.simbolo[alto--] = (byte) s; proximo[s] = 1; } else proximo[s] = normal[s];
        int passo = (tam >> 1) + (tam >> 3) + 3, p = 0;
        for (int s = 0; s < n; s++) for (int i = 0; i < normal[s]; i++) { t.simbolo[p] = (byte) s; do p = p + passo & tam - 1; while (p > alto); }
        if (p != 0) throw new IOException("tabela FSE");
        for (int i = 0; i < tam; i++) {
            int s = t.simbolo[i] & 0xff, x = proximo[s]++, b = log - (31 - Integer.numberOfLeadingZeros(x));
            t.bits[i] = (byte) b; t.base[i] = (short) ((x << b) - tam);
        }
        return t;
    }
    private static Fse um(int simbolo) { Fse t = new Fse(); t.simbolo = new byte[] {(byte) simbolo}; t.bits = new byte[1]; t.base = new short[1]; return t; }

    private static final int[] LL_BASE = new int[36], ML_BASE = new int[53];
    private static final byte[] LL_BITS = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16},
            ML_BITS = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16};
    static {
        for (int i = 0, v = 0; i < 36; i++) { if (i == 25) v = 64; LL_BASE[i] = v; v += 1 << LL_BITS[i]; }
        for (int i = 0, v = 3; i < 53; i++) { if (i == 43) v = 131; ML_BASE[i] = v; v += 1 << ML_BITS[i]; }
    }
    private static final int[] LL = {4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1, -1, -1, -1, -1},
            ML = {1, 4, 3, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, -1},
            OF = {1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1};

    /** Bits lidos do fim para o começo, como o Zstandard os guarda */
    private static final class Volta {
        final byte[] b; final int de; long pos;   // pos: quantos bits faltam, a contar de `de`
        Volta(byte[] b, int de, int n) throws IOException {
            if (n <= 0 || b[de + n - 1] == 0) throw new IOException("bits do Zstandard");
            this.b = b; this.de = de;
            pos = n * 8L - 1 - (Integer.numberOfLeadingZeros(b[de + n - 1] & 0xff) - 24);
        }
        int le(int n) { pos -= n; return olha(pos, n); }
        /** n bits a partir do bit p; antes do começo há zeros */
        private int olha(long p, int n) {
            if (n == 0) return 0;
            long v = 0; int k = 0;
            for (long i = p >> 3; k < n + 7; i++, k += 8) if (i >= 0 && de + i < b.length) v |= (b[de + (int) i] & 0xffL) << k;
            return (int) (v >>> (p & 7) & (1L << n) - 1);
        }
        int espia(int n) { return olha(pos - n, n); }
    }

    // ---- O quadro ----

    private static final class Quadro {
        final byte[] in; int i; byte[] out; int o;
        byte[] lit = new byte[0];
        byte[] hSimbolo, hBits; int hLog;           // a tabela de Huffman, que um bloco pode herdar do anterior
        Fse ll, ml, of; final int[] rep = {1, 4, 8};

        Quadro(byte[] in, int tamanho) { this.in = in; out = new byte[tamanho]; }

        int u8() { return in[i++] & 0xff; }
        int le(int n) { int v = 0; for (int k = 0; k < n; k++) v |= u8() << 8 * k; return v; }

        byte[] tudo() throws IOException {
            while (i + 4 <= in.length && o < out.length) {
                int m = le(4);
                if ((m & 0xFFFFFFF0) == 0x184D2A50) { i += le(4); continue; }
                if (m != 0xFD2FB528) throw new IOException("não é Zstandard");
                quadro();
            }
            return o == out.length ? out : Arrays.copyOf(out, o);
        }

        void quadro() throws IOException {
            int d = u8(), fcs = d >> 6;
            boolean unico = (d >> 5 & 1) != 0, soma = (d >> 2 & 1) != 0;
            if (!unico) i++;
            int dic = d & 3;
            if (dic != 0 && le(dic == 3 ? 4 : dic) != 0) throw new IOException("Zstandard com dicionário");
            i += fcs == 0 ? unico ? 1 : 0 : 1 << fcs;
            ll = ml = of = null; hSimbolo = null; rep[0] = 1; rep[1] = 4; rep[2] = 8;
            for (boolean fim = false; !fim; ) {
                int c = le(3), tipo = c >> 1 & 3, n = c >>> 3;
                fim = (c & 1) != 0;
                if (tipo == 0) { System.arraycopy(in, i, out, o, n); i += n; o += n; }
                else if (tipo == 1) { Arrays.fill(out, o, o + n, in[i++]); o += n; }
                else if (tipo == 2) { int f = i + n; bloco(f); i = f; }
                else throw new IOException("bloco do Zstandard");
            }
            if (soma) i += 4;
        }

        void bloco(int fim) throws IOException {
            literais();
            int n = u8();
            if (n >= 128) n = n == 255 ? le(2) + 0x7F00 : (n - 128 << 8) + u8();
            if (n == 0) { System.arraycopy(lit, 0, out, o, lit.length); o += lit.length; return; }
            int modos = u8();
            ll = tabela(modos >> 6, ll, LL, 6, 9, 36);
            of = tabela(modos >> 4 & 3, of, OF, 5, 8, 32);
            ml = tabela(modos >> 2 & 3, ml, ML, 6, 9, 53);
            Volta v = new Volta(in, i, fim - i);
            int el = v.le(ll.log), eo = v.le(of.log), em = v.le(ml.log), l = 0;
            for (int k = 0; k < n; k++) {
                int so = of.simbolo[eo] & 0xff, sl = ll.simbolo[el] & 0xff, sm = ml.simbolo[em] & 0xff;
                if (so > 31) throw new IOException("distância do Zstandard");
                long x = (1L << so) + (so > 16 ? (long) v.le(so - 16) << 16 | v.le(16) : v.le(so));
                int m = ML_BASE[sm] + v.le(ML_BITS[sm]), q = LL_BASE[sl] + v.le(LL_BITS[sl]);
                int dist;
                if (x > 3) { dist = (int) (x - 3); rep[2] = rep[1]; rep[1] = rep[0]; rep[0] = dist; }
                else {
                    int r = (int) x - 1 + (q == 0 ? 1 : 0);
                    dist = r == 3 ? rep[0] - 1 : rep[r];
                    if (r > 0) { if (r > 1) rep[2] = rep[1]; rep[1] = rep[0]; rep[0] = dist; }
                }
                System.arraycopy(lit, l, out, o, q); l += q; o += q;
                if (dist <= 0 || dist > o) throw new IOException("distância do Zstandard");
                if (o + m > out.length) throw new IOException("Zstandard maior que o esperado");
                for (int z = 0; z < m; z++, o++) out[o] = out[o - dist];
                if (k < n - 1) {
                    el = (ll.base[el] & 0xffff) + v.le(ll.bits[el]);
                    em = (ml.base[em] & 0xffff) + v.le(ml.bits[em]);
                    eo = (of.base[eo] & 0xffff) + v.le(of.bits[eo]);
                }
            }
            System.arraycopy(lit, l, out, o, lit.length - l); o += lit.length - l;
        }

        Fse tabela(int modo, Fse antes, int[] padrao, int log, int maiorLog, int simbolos) throws IOException {
            if (modo == 0) return fse(padrao, padrao.length, log);
            if (modo == 1) return um(u8());
            if (modo == 3) { if (antes == null) throw new IOException("tabela do Zstandard"); return antes; }
            return leFse(maiorLog, simbolos);
        }

        /** A distribuição escrita no bloco. Deixa i logo depois dela */
        Fse leFse(int maiorLog, int maxSimbolos) throws IOException {
            long p = i * 8L;
            int log = bits(p, 4) + 5; p += 4;
            if (log > maiorLog) throw new IOException("tabela FSE");
            int[] normal = new int[maxSimbolos];
            int resta = (1 << log) + 1, limite = 1 << log, nb = log + 1, s = 0;
            while (resta > 1 && s < maxSimbolos) {
                int max = 2 * limite - 1 - resta, v = bits(p, nb), c;
                if ((v & limite - 1) < max) { c = v & limite - 1; p += nb - 1; }
                else { c = v & 2 * limite - 1; if (c >= limite) c -= max; p += nb; }
                c--;
                resta -= Math.abs(c);
                normal[s++] = c;
                if (c == 0) for (int r = 3; r == 3; ) { r = bits(p, 2); p += 2; s += r; }
                while (resta < limite) { nb--; limite >>= 1; }
            }
            if (resta != 1 || s > maxSimbolos) throw new IOException("tabela FSE");
            i = (int) (p + 7 >> 3);
            return fse(normal, s, log);
        }
        int bits(long p, int n) { int v = 0; for (int k = 0, j = (int) (p >> 3); k < n + 7; k += 8, j++) v |= (j < in.length ? in[j] & 0xff : 0) << k; return v >>> (int) (p & 7) & (1 << n) - 1; }

        void literais() throws IOException {
            int b = in[i] & 0xff, tipo = b & 3, forma = b >> 2 & 3;
            if (tipo < 2) {
                int n;
                if ((forma & 1) == 0) { n = b >> 3; i++; } else if (forma == 1) n = le(2) >> 4; else n = le(3) >> 4;
                lit = new byte[n];
                if (tipo == 0) { System.arraycopy(in, i, lit, 0, n); i += n; } else Arrays.fill(lit, in[i++]);
                return;
            }
            int n, c;
            if (forma < 2) { int x = le(3); n = x >> 4 & 0x3ff; c = x >> 14 & 0x3ff; }
            else if (forma == 2) { int x = le(4); n = x >> 4 & 0x3fff; c = x >>> 18; }
            else { long x = le(4) & 0xffffffffL | (long) u8() << 32; n = (int) (x >> 4 & 0x3ffff); c = (int) (x >> 22 & 0x3ffff); }
            int fim = i + c;
            if (tipo == 2) huffman(); else if (hSimbolo == null) throw new IOException("Huffman do Zstandard");
            lit = new byte[n];
            if (forma == 0) fluxo(i, fim - i, 0, n);
            else {
                int a = le(2), d = le(2), e = le(2), q = (n + 3) / 4;
                fluxo(i, a, 0, q); fluxo(i + a, d, q, q); fluxo(i + a + d, e, 2 * q, q); fluxo(i + a + d + e, fim - i - a - d - e, 3 * q, n - 3 * q);
            }
            i = fim;
        }
        void fluxo(int de, int tam, int para, int n) throws IOException {
            Volta v = new Volta(in, de, tam);
            for (int k = 0; k < n; k++) { int x = v.espia(hLog); lit[para + k] = hSimbolo[x]; v.pos -= hBits[x]; }
            if (v.pos != 0) throw new IOException("Huffman do Zstandard");
        }

        void huffman() throws IOException {
            int[] peso = new int[256];
            int h = u8(), n = 0;
            if (h >= 128) { n = h - 127; for (int k = 0; k < n; k += 2) { int x = u8(); peso[k] = x >> 4; peso[k + 1] = x & 15; } }
            else {
                int fim = i + h;
                Fse t = leFse(6, 256);
                Volta v = new Volta(in, i, fim - i);
                int a = v.le(t.log), b = v.le(t.log);
                while (true) {
                    peso[n++] = t.simbolo[a];
                    if (v.pos < t.bits[a]) { peso[n++] = t.simbolo[b]; break; }
                    a = (t.base[a] & 0xffff) + v.le(t.bits[a]);
                    peso[n++] = t.simbolo[b];
                    if (v.pos < t.bits[b]) { peso[n++] = t.simbolo[a]; break; }
                    b = (t.base[b] & 0xffff) + v.le(t.bits[b]);
                }
                i = fim;
            }
            int soma = 0;
            for (int k = 0; k < n; k++) if (peso[k] > 0) soma += 1 << peso[k] - 1;
            if (soma == 0) throw new IOException("Huffman do Zstandard");
            hLog = 32 - Integer.numberOfLeadingZeros(soma);
            int falta = (1 << hLog) - soma;
            if (hLog > 12 || (falta & falta - 1) != 0) throw new IOException("Huffman do Zstandard");
            peso[n++] = 32 - Integer.numberOfLeadingZeros(falta);
            hSimbolo = new byte[1 << hLog]; hBits = new byte[1 << hLog];
            int p = 0;
            for (int w = 1; w <= hLog; w++) for (int s = 0; s < n; s++) if (peso[s] == w) { int q = 1 << w - 1; Arrays.fill(hSimbolo, p, p + q, (byte) s); Arrays.fill(hBits, p, p + q, (byte) (hLog + 1 - w)); p += q; }
        }
    }
}
