// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

/** Um jogo de PSP: o disco (ISO, CSO, ZSO ou CHD, também dentro de ZIP ou 7Z) ou o EBOOT.PBP. A ficha dele diz o código e o nome, e o ícone vem junto */
public final class DiscoPsp {
    /** "ULUS10041". Um programa caseiro não tem código: vale uma conta do nome */
    public final String chave, titulo; public final boolean caseiro; public final byte[] icone;
    private DiscoPsp(String chave, String titulo, boolean caseiro, byte[] icone) { this.chave = chave; this.titulo = titulo; this.caseiro = caseiro; this.icone = icone; }

    private static final Set<String> DISCOS = new HashSet<>(Arrays.asList("iso", "cso", "zso", "chd")), PACOTES = new HashSet<>(Arrays.asList("zip", "7z"));
    /** Se vale abrir este arquivo para olhar. PBOOT.PBP é a atualização de um jogo, e não um jogo */
    public static boolean parece(String nome) { String e = SyncPs2.ext(nome); return DISCOS.contains(e) || PACOTES.contains(e) || e.equals("pbp") && !nome.equalsIgnoreCase("PBOOT.PBP"); }
    /** O motor lê direto: não passa por uma cópia */
    public static boolean direto(String nome) { return SyncPs2.ext(nome).matches("iso|cso|chd|pbp"); }

    /** null: não é um jogo de PSP que o motor abra */
    public static DiscoPsp ler(File f) throws IOException {
        byte[] m = new byte[4];
        try (InputStream i = Files.newInputStream(f.toPath())) { if (i.readNBytes(m, 0, 4) < 4) return null; }
        if (m[0] == 0 && m[1] == 'P' && m[2] == 'B' && m[3] == 'P') return pbp(f);
        if (PACOTES.contains(SyncPs2.ext(f.getName()))) {
            try (Pacote p = Pacote.abrir(f)) { if (p == null) return null; try (Setores s = p.setores()) { return disco(s, p.nome); } }
        }
        Setores s;
        try { s = Setores.abrirDvd(f); } catch (EOFException e) { return null; } catch (IOException e) { if (("" + e.getMessage()).startsWith("nao parece um disco")) return null; throw e; }
        try (s) { return disco(s, f.getName()); }
    }

    private static DiscoPsp disco(Setores s, String nome) throws IOException {
        byte[] b = DiscoPs2.arquivo(s, "PSP_GAME/PARAM.SFO", 64 * 1024);
        if (b == null) return null;
        byte[] i = null;
        try { i = DiscoPs2.arquivo(s, "PSP_GAME/ICON0.PNG", 1 << 20); } catch (IOException e) { /* fica sem */ }
        return ficha(Sfo.ler(b), i, nome);
    }

    private static DiscoPsp pbp(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] h = new byte[40];
            r.readFully(h);
            long sfo = Setores.le32(h, 8) & 0xffffffffL, ic = Setores.le32(h, 12) & 0xffffffffL, d = Setores.le32(h, 16) & 0xffffffffL;
            if (ic <= sfo || ic - sfo > 1 << 20 || ic > r.length()) return null;
            byte[] b = new byte[(int) (ic - sfo)], i = null;
            r.seek(sfo); r.readFully(b);
            if (d > ic && d - ic < 1 << 20 && d <= r.length()) { i = new byte[(int) (d - ic)]; r.seek(ic); r.readFully(i); }
            File p = f.getParentFile();
            return ficha(Sfo.ler(b), i, f.getName().equalsIgnoreCase("EBOOT.PBP") && p != null ? p.getName() : f.getName());
        } catch (EOFException e) { return null; }
    }

    private static DiscoPsp ficha(Map<String, String> s, byte[] icone, String nome) {
        if (s == null) return null;
        String tipo = s.getOrDefault("CATEGORY", ""), id = s.getOrDefault("DISC_ID", "").replace("-", "").toUpperCase(Locale.ROOT), t = s.getOrDefault("TITLE", "");
        if (tipo.equals("ME") || tipo.equals("PG") || tipo.equals("MS") || tipo.equals("UV")) return null;      // jogo de PS1, atualização, save e filme
        boolean caseiro = !id.matches("[A-Z]{4}\\d{5}") || id.equals("UCJS10041");                              // o código que os programas caseiros copiam uns dos outros
        if (caseiro) { CRC32 c = new CRC32(); c.update((t.isEmpty() ? nome : t).getBytes(StandardCharsets.UTF_8)); id = String.format(Locale.ROOT, "%08X", c.getValue()); }
        if (icone != null && (icone.length < 8 || icone[1] != 'P' || icone[2] != 'N')) icone = null;
        return new DiscoPsp(id, t, caseiro, icone);
    }

    /** Pela terceira letra do código */
    public static String regiao(String id) {
        if (!id.matches("[A-Z]{4}\\d{5}")) return "";
        switch (id.charAt(2)) { case 'U': return "EUA"; case 'E': return "Europa"; case 'J': return "Japão"; case 'K': return "Coreia"; case 'A': case 'H': return "Ásia"; default: return ""; }
    }

    public interface Andou { boolean ate(long feito, long total); }

    /** O disco de dentro de um ZIP, um 7Z ou um ZSO, inteiro num ISO (ou no formato em que estava, se o motor o lê) */
    public static File solta(File f, File pasta, Andou a) throws IOException {
        if (PACOTES.contains(SyncPs2.ext(f.getName()))) try (Pacote p = Pacote.abrir(f)) {
            if (p == null) throw new IOException("não há um disco de PSP dentro de " + f.getName());
            if (p.tamanho > 0) espaco(pasta, p.tamanho);
            String e = SyncPs2.ext(p.nome);
            File x = new File(pasta, "jogo." + e);
            try (InputStream i = p.abre(); OutputStream o = Files.newOutputStream(x.toPath())) {
                byte[] b = new byte[1 << 18]; long n = 0;
                for (int k; (k = i.read(b)) > 0; ) { o.write(b, 0, k); if (!a.ate(n += k, p.tamanho)) throw new Patch.Parou(); }
            } catch (IOException | RuntimeException q) { x.delete(); throw q; }
            if (!e.equals("zso")) return x;
            try { return iso(x, pasta, a); } finally { x.delete(); }
        }
        return iso(f, pasta, a);
    }
    private static File iso(File f, File pasta, Andou a) throws IOException {
        File x = new File(pasta, "jogo.iso");
        try (Setores s = Setores.abrirDvd(f); OutputStream o = new java.io.BufferedOutputStream(Files.newOutputStream(x.toPath()), 1 << 18)) {
            byte[] b = new byte[Setores.TAM];
            s.ler(16, b, 0);
            long n = Setores.le32(b, 80) & 0xffffffffL;
            espaco(pasta, n * Setores.TAM);
            for (long i = 0; i < n; i++) { s.ler(i, b, 0); o.write(b); if ((i & 2047) == 0 && !a.ate(i, n)) throw new Patch.Parou(); }
        } catch (IOException | RuntimeException q) { x.delete(); throw q; }
        return x;
    }
    private static void espaco(File d, long n) throws IOException { if (n + (300L << 20) > d.getUsableSpace()) throw new IOException("falta espaço: o jogo aberto ocupa " + (n >> 20) + " MB"); }

    /** O maior disco de dentro de um ZIP ou de um 7Z, lido em sequência */
    private static final class Pacote implements java.io.Closeable {
        final String nome; final long tamanho; private final ZipFile z; private final ZipEntry ze; private final SevenZFile s; private final SevenZArchiveEntry se;
        private Pacote(ZipFile z, ZipEntry ze, SevenZFile s, SevenZArchiveEntry se) { this.z = z; this.ze = ze; this.s = s; this.se = se; nome = z != null ? ze.getName() : se.getName(); tamanho = z != null ? ze.getSize() : se.getSize(); }

        static Pacote abrir(File f) throws IOException {
            if (SyncPs2.ext(f.getName()).equals("zip")) {
                ZipFile z = new ZipFile(f);
                ZipEntry m = null;
                for (ZipEntry e : Collections.list(z.entries())) if (serve(e.getName()) && (m == null || e.getSize() > m.getSize())) m = e;
                if (m != null) return new Pacote(z, m, null, null);
                z.close();
                return null;
            }
            SevenZFile s = SevenZFile.builder().setFile(f).get();
            SevenZArchiveEntry m = null;
            for (SevenZArchiveEntry e : s.getEntries()) if (!e.isDirectory() && serve(e.getName()) && (m == null || e.getSize() > m.getSize())) m = e;
            if (m != null) return new Pacote(null, null, s, m);
            s.close();
            return null;
        }
        private static boolean serve(String n) { return DISCOS.contains(SyncPs2.ext(n)) && !n.substring(n.lastIndexOf('/') + 1).startsWith("."); }
        InputStream abre() throws IOException { return z != null ? z.getInputStream(ze) : s.getInputStream(se); }
        /** Só um ISO dá para ler sem tirar do pacote; os outros já são comprimidos, e raros ali dentro */
        Setores setores() throws IOException {
            if (!SyncPs2.ext(nome).equals("iso")) throw new IOException("tire o " + SyncPs2.ext(nome).toUpperCase(Locale.ROOT) + " de dentro do pacote");
            return new Setores.Corrido(this::abre);
        }
        @Override public void close() throws IOException { if (z != null) z.close(); else s.close(); }
    }
}
