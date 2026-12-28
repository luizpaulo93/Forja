// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

/**
 * Um jogo de cartucho (Super Nintendo ou Nintendo 64), solto ou dentro de um .zip, .7z ou .gz, com qualquer extensão que as pessoas usam. Quem diz o console é o
 * conteúdo: o N64 tem um começo fixo, em três ordens de bytes, e o SNES tem um cabeçalho com soma de verificação. A soma CRC32 é a do banco No-Intro: a do SNES sem
 * o cabeçalho de copiador, a do N64 com os bytes na ordem do console.
 */
public final class Cartucho {
    public enum Tipo { SNES, N64 }
    public static final int MAIOR = 128 << 20;   // o maior de N64 tem 64 MB; versões modificadas passam disso

    public final Tipo tipo; public final String crc, titulo, codigo; public final int tamanho; public final boolean pal;
    /** O nome do arquivo dentro do pacote, ou o do próprio arquivo */
    public final String nome;
    private Cartucho(Tipo t, String crc, String titulo, String codigo, int tam, boolean pal, String nome) {
        tipo = t; this.crc = crc; this.titulo = titulo; this.codigo = codigo; tamanho = tam; this.pal = pal; this.nome = nome;
    }

    private static final String SNES = "|sfc|smc|fig|swc|", N64 = "|z64|n64|v64|", PACOTES = "|zip|7z|gz|", DUVIDA = "|rom|bin|";

    public static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }
    /** Se vale abrir este arquivo para olhar */
    public static boolean parece(String nome) { String e = "|" + ext(nome) + "|"; return e.length() > 2 && (SNES + N64 + PACOTES + DUVIDA).contains(e); }
    private static boolean rom(String nome) { String e = "|" + ext(nome) + "|"; return e.length() > 2 && (SNES + N64 + DUVIDA).contains(e); }

    /** null: não é um jogo destes dois consoles */
    public static Cartucho ler(File f) throws IOException {
        String[] n = {f.getName()};
        byte[] b = bytes(f, n);
        return b == null ? null : ler(b, n[0]);
    }

    /** Os bytes do jogo como o núcleo espera: fora do pacote, sem cabeçalho de copiador e na ordem certa */
    public static byte[] limpo(File f) throws IOException {
        byte[] b = bytes(f, new String[] {f.getName()});
        if (b == null) throw new IOException("não há um jogo dentro de " + f.getName());
        b = ordena(b);
        return n64(b) ? b : semCopiador(b);
    }

    /** O arquivo já serve do jeito que está, sem passar por uma cópia */
    public static boolean solto(File f) throws IOException {
        if (PACOTES.contains("|" + ext(f.getName()) + "|") || (f.length() & 0x7fff) == 512) return false;
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[4]; return in.read(b) == 4 && (n64(b) || !n64(ordena(b))); }
    }

    static Cartucho ler(byte[] b, String nome) {
        if (b.length < 0x8000) return null;
        b = ordena(b);
        if (n64(b)) {
            String t = texto(b, 0x20, 20, b[0x3E] == 'J' ? "Shift_JIS" : "ISO-8859-1"), c = texto(b, 0x3B, 4, "ISO-8859-1");
            if (!c.matches("[A-Z0-9]{4}")) c = "";
            char r = c.isEmpty() ? 0 : c.charAt(3);
            return new Cartucho(Tipo.N64, crc(b), t, c, b.length, "DFIPSUXYHLW".indexOf(r) >= 0 && r != 0, nome);
        }
        b = semCopiador(b);
        int h = cabecalho(b);
        if (h < 0 && !SNES.contains("|" + ext(nome) + "|")) return null;
        String t = h < 0 ? "" : texto(b, h, 21, "Shift_JIS");
        int pais = h < 0 ? 0 : b[h + 0x19] & 0xff;
        return new Cartucho(Tipo.SNES, crc(b), t, "", b.length, pais >= 2 && pais <= 12 || pais == 17, nome);
    }

    // ---- N64 ----

    private static boolean n64(byte[] b) { return b.length >= 4 && (b[0] & 0xff) == 0x80 && b[1] == 0x37 && b[2] == 0x12 && b[3] == 0x40; }

    /** .v64 (pares trocados) e .n64 (de trás para a frente) viram .z64; o resto volta como veio */
    static byte[] ordena(byte[] b) {
        if (b.length < 4) return b;
        int v = (b[0] & 0xff) << 24 | (b[1] & 0xff) << 16 | (b[2] & 0xff) << 8 | b[3] & 0xff;
        boolean pares = v == 0x37804012, quatro = v == 0x40123780;
        if (!pares && !quatro) return b;
        byte[] o = b.clone();
        if (pares) for (int i = 0; i + 1 < o.length; i += 2) { o[i] = b[i + 1]; o[i + 1] = b[i]; }
        else for (int i = 0; i + 3 < o.length; i += 4) { o[i] = b[i + 3]; o[i + 1] = b[i + 2]; o[i + 2] = b[i + 1]; o[i + 3] = b[i]; }
        return o;
    }

    // ---- SNES ----

    static byte[] semCopiador(byte[] b) {
        if ((b.length & 0x7fff) != 512) return b;
        byte[] o = new byte[b.length - 512];
        System.arraycopy(b, 512, o, 0, o.length);
        return o;
    }

    /** Onde está o cabeçalho (o título, em 0xFFC0 do console), ou -1. Os três lugares possíveis dão notas, como o bsnes faz */
    static int cabecalho(byte[] b) {
        int melhor = -1, nota = 3;
        for (int h : new int[] {0x7FC0, 0xFFC0, 0x40FFC0}) {
            if (h + 0x40 > b.length) continue;
            int n = 0, modo = b[h + 0x15] & 0xff, soma = le16(b, h + 0x1E), inverso = le16(b, h + 0x1C), inicio = le16(b, h + 0x3C);
            if (soma + inverso == 0xffff && soma != 0) n += 4;
            if (inicio >= 0x8000) n += 2; else n -= 4;
            int m = modo & ~0x10;
            if (h == 0x7FC0 ? m == 0x20 || m == 0x22 || m == 0x23 : h == 0xFFC0 ? m == 0x21 || m == 0x2A : m == 0x25) n += 2;
            if ((b[h + 0x17] & 0xff) >= 7 && (b[h + 0x17] & 0xff) <= 13) n++;
            if ((b[h + 0x18] & 0xff) <= 8) n++;
            int ruins = 0;
            for (int i = 0; i < 21; i++) { int c = b[h + i] & 0xff; if (c < 0x20 || c == 0x7f || c == 0xff) ruins++; }
            n += ruins == 0 ? 1 : ruins > 4 ? -3 : 0;
            if (n > nota) { nota = n; melhor = h; }
        }
        return melhor;
    }

    private static int le16(byte[] b, int o) { return b[o] & 0xff | (b[o + 1] & 0xff) << 8; }

    private static String texto(byte[] b, int o, int n, String como) {
        Charset c;
        try { c = Charset.forName(como); } catch (IllegalArgumentException e) { c = java.nio.charset.StandardCharsets.ISO_8859_1; }
        return new String(b, o, n, c).replaceAll("[\\p{Cntrl}\\uFFFD]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String crc(byte[] b) { CRC32 c = new CRC32(); c.update(b); return String.format(Locale.ROOT, "%08X", c.getValue()); }

    // ---- Os pacotes ----

    private static byte[] bytes(File f, String[] nome) throws IOException {
        String e = ext(f.getName());
        if (e.equals("zip")) {
            try (ZipFile z = new ZipFile(f)) {
                ZipEntry melhor = null;
                for (Enumeration<? extends ZipEntry> l = z.entries(); l.hasMoreElements(); ) {
                    ZipEntry x = l.nextElement();
                    if (!x.isDirectory() && rom(x.getName()) && x.getSize() <= MAIOR && (melhor == null || x.getSize() > melhor.getSize())) melhor = x;
                }
                if (melhor == null) return null;
                nome[0] = base(melhor.getName());
                try (InputStream in = z.getInputStream(melhor)) { return tudo(in, melhor.getSize()); }
            } catch (IllegalArgumentException x) { throw new IOException("zip com nomes que o Android não lê", x); }
        }
        if (e.equals("7z")) {
            try (SevenZFile z = SevenZFile.builder().setFile(f).setMaxMemoryLimitKiB(256 << 10).get()) {
                SevenZArchiveEntry melhor = null;
                for (SevenZArchiveEntry x : z.getEntries()) if (!x.isDirectory() && x.hasStream() && rom(x.getName()) && x.getSize() <= MAIOR && (melhor == null || x.getSize() > melhor.getSize())) melhor = x;
                if (melhor == null) return null;
                nome[0] = base(melhor.getName());
                try (InputStream in = z.getInputStream(melhor)) { return tudo(in, melhor.getSize()); }
            }
        }
        if (f.length() > MAIOR) return null;
        if (e.equals("gz")) {
            nome[0] = f.getName().substring(0, f.getName().length() - 3);
            if (!rom(nome[0])) return null;
            try (InputStream in = new GZIPInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16))) { return tudo(in, -1); }
        }
        return Files.readAllBytes(f.toPath());
    }

    private static String base(String n) { return n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1); }

    private static byte[] tudo(InputStream in, long t) throws IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(t > 0 && t <= MAIOR ? (int) t : 1 << 20);
        byte[] b = new byte[1 << 16];
        for (int n; (n = in.read(b)) > 0; ) { if (o.size() + n > MAIOR) throw new IOException("grande demais para um cartucho"); o.write(b, 0, n); }
        return o.toByteArray();
    }

    /** Escreve por inteiro ou nada */
    public static void grava(File f, byte[] b) throws IOException {
        File p = f.getParentFile();
        if (!p.isDirectory() && !p.mkdirs() && !p.isDirectory()) throw new IOException("não consegui criar " + p);
        File t = new File(p, f.getName() + ".parte");
        try (OutputStream o = Files.newOutputStream(t.toPath())) { o.write(b); }
        if (!t.renameTo(f)) { t.delete(); throw new IOException("não consegui gravar " + f.getName()); }
    }
}
