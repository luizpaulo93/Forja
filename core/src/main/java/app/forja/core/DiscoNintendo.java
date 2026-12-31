// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Um jogo de GameCube ou de Wii, reconhecido pelo que o arquivo é. Cada formato guarda o começo do disco num lugar, e nele estão o código, o console e o nome.
 * Lê poucos bytes, mesmo num disco de 8 GB.
 */
public final class DiscoNintendo {
    public final Pastas.Console console;
    /** Seis letras num disco, quatro num jogo baixado, e uma conta do nome num programa caseiro */
    public final String chave;
    public final String titulo;
    /** O segundo disco do mesmo jogo é 1 */
    public final int disco, revisao;
    public final boolean caseiro;

    private DiscoNintendo(Pastas.Console c, String chave, String titulo, int disco, int revisao, boolean caseiro) { console = c; this.chave = chave; this.titulo = titulo; this.disco = disco; this.revisao = revisao; this.caseiro = caseiro; }

    private static final Set<String> TIPOS = new HashSet<>(Arrays.asList("iso", "gcm", "tgc", "ciso", "cso", "gcz", "wbfs", "wia", "rvz", "wad", "dol", "elf"));
    public static boolean parece(String nome) { return TIPOS.contains(SyncPs2.ext(nome)); }

    /** null: não é um jogo destes. padrao é o console da pasta em que ele está, para um programa caseiro, que não diz qual é; null, quando a pasta é de todos */
    public static DiscoNintendo ler(File f, Pastas.Console padrao) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            if (r.length() < 0x100) return null;
            byte[] b = parte(r, 0, 0x100);
            int m = be(b, 0);
            if (m == 0x5749_4101 || m == 0x5256_5A01) return disco(parte(r, 0x48 + 0x10, 0x80));     // WIA e RVZ guardam o começo do disco no próprio cabeçalho
            if (m == 0x4349_534F) return b[8] == 1 ? disco(parte(r, 0x8000, 0x80)) : null;           // CISO. Um CSO de PS2 ou de PSP não tem o mapa de blocos ali
            if (m == 0x5742_4653) return b[8] < 9 || b[8] > 16 ? null : disco(parte(r, 1L << b[8], 0x80));   // WBFS
            if (m == 0x01C0_0BB1) return disco(gcz(r, b));
            if (m == 0xAE0F_38A2) return disco(parte(r, be(b, 8) & 0xFFFFFFFFL, 0x80));              // TGC
            if (be(b, 0) == 0x20 && (be(b, 4) >>> 16 == 0x4973 || be(b, 4) >>> 16 == 0x6962)) return wad(r, b);
            DiscoNintendo d = disco(b);
            if (d != null) return d;
            boolean elf = m == 0x7F45_4C46 && b[5] == 2 && b[18] == 0 && b[19] == 20;                // PowerPC de 32 bits, big endian
            boolean dol = be(b, 0) == 0x100 && memoria(be(b, 0xE0)) && memoria(be(b, 0x48));
            return elf || dol ? new DiscoNintendo(padrao != null ? padrao : Mistura.programa(r), soma(f.getName()), "", 0, 0, true) : null;
        } catch (EOFException e) { return null; }
    }

    private static boolean memoria(int a) { return (a & 0xFE00_0000) == 0x8000_0000; }

    private static DiscoNintendo disco(byte[] b) {
        if (b == null || b.length < 0x80) return null;
        boolean wii = be(b, 0x18) == 0x5D1C_9EA3, gc = be(b, 0x1C) == 0xC233_9F3D;
        if (!wii && !gc) return null;
        String id = new String(b, 0, 6, StandardCharsets.US_ASCII);
        if (!id.matches("[A-Z0-9]{6}")) return null;
        return new DiscoNintendo(wii ? Pastas.Console.WII : Pastas.Console.GAMECUBE, id, texto(b, 0x20, 0x60, id.charAt(3) == 'J'), b[6] & 0xff, b[7] & 0xff, false);
    }

    private static byte[] gcz(RandomAccessFile r, byte[] b) throws IOException {
        long blocos = le(b, 28) & 0xFFFFFFFFL, tamanho = le(b, 24) & 0xFFFFFFFFL;
        if (blocos == 0 || blocos > 1 << 24 || tamanho < 0x80 || tamanho > 1 << 26) return null;
        byte[] p = parte(r, 32, 8);
        long onde = (le(p, 0) & 0xFFFFFFFFL) | (long) le(p, 4) << 32;
        long dados = 32 + blocos * 12;
        if (onde < 0) return parte(r, dados + (onde & Long.MAX_VALUE), 0x80);      // guardado sem comprimir
        byte[] c = new byte[(int) Math.min(tamanho, r.length() - dados - onde)], d = new byte[0x80];
        r.seek(dados + onde);
        r.readFully(c);
        Inflater i = new Inflater();
        try { i.setInput(c); int n = 0; while (n < d.length) { int x = i.inflate(d, n, d.length - n); if (x == 0) return null; n += x; } return d; }
        catch (DataFormatException e) { return null; } finally { i.end(); }
    }

    /** Um jogo baixado pelo canal da loja. Os canais e as peças do sistema não são jogos da lista */
    private static DiscoNintendo wad(RandomAccessFile r, byte[] b) throws IOException {
        long tmd = 0x40 + passo(be(b, 8)) + passo(be(b, 0xC)) + passo(be(b, 0x10));
        byte[] t = parte(r, tmd + 0x18C, 0x54);
        if (be(t, 0) != 0x0001_0001) return null;
        String id = new String(t, 4, 4, StandardCharsets.US_ASCII);
        return id.matches("[A-Z0-9]{4}") ? new DiscoNintendo(Pastas.Console.WII, id, "", 0, (t[0x50] & 0xff) << 8 | t[0x51] & 0xff, false) : null;
    }
    private static long passo(int n) { return ((n & 0xFFFFFFFFL) + 63) & ~63L; }

    /** Estados Unidos, Europa, Japão ou Coreia, pela quarta letra do código */
    public static String regiao(String id) {
        if (id.length() < 4) return "";
        switch (id.charAt(3)) {
            case 'E': case 'N': return "EUA";
            case 'J': return "Japão";
            case 'K': case 'Q': case 'T': return "Coreia";
            case 'P': case 'D': case 'F': case 'I': case 'S': case 'H': case 'U': case 'X': case 'Y': case 'Z': case 'L': case 'M': return "Europa";
            default: return "";
        }
    }

    private static String texto(byte[] b, int de, int n, boolean japones) {
        int k = 0;
        while (k < n && b[de + k] != 0) k++;
        Charset c = StandardCharsets.ISO_8859_1;
        if (japones) try { c = Charset.forName("Shift_JIS"); } catch (IllegalArgumentException e) { /* fica o de sempre */ }
        return new String(b, de, k, c).replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
    }
    private static String soma(String nome) { CRC32 x = new CRC32(); x.update(nome.getBytes(StandardCharsets.UTF_8)); return String.format(Locale.ROOT, "%08X", x.getValue()); }
    private static byte[] parte(RandomAccessFile r, long de, int n) throws IOException { byte[] b = new byte[n]; r.seek(de); r.readFully(b); return b; }
    private static int be(byte[] b, int i) { return (b[i] & 0xff) << 24 | (b[i + 1] & 0xff) << 16 | (b[i + 2] & 0xff) << 8 | b[i + 3] & 0xff; }
    private static int le(byte[] b, int i) { return Integer.reverseBytes(be(b, i)); }
}
