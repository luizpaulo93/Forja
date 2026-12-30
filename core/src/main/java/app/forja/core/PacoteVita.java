// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** Um jogo, uma atualização ou um conteúdo extra de PS Vita: um VPK, um ZIP ou a pasta com sce_sys/param.sfo. A ficha diz o código, o nome e o que ele é */
public final class PacoteVita {
    public static final String JOGO = "gd", ATUALIZACAO = "gp", EXTRA = "ac";
    /** "PCSA00011". Um programa caseiro tem o código que o autor inventou */
    public final String chave, titulo, tipo, versao; public final boolean caseiro, protegido; public final long tamanho; public final byte[] icone;
    private PacoteVita(String chave, String titulo, String tipo, String versao, boolean protegido, long tamanho, byte[] icone) {
        this.chave = chave; this.titulo = titulo; this.tipo = tipo; this.versao = versao; this.protegido = protegido; this.tamanho = tamanho; this.icone = icone; caseiro = !doConsole(chave);
    }

    private static final String FICHA = "sce_sys/param.sfo", ICONE = "sce_sys/icon0.png", TRAVA = "sce_pfs/";

    /** Um jogo de loja ou de cartão, e não um programa caseiro */
    public static boolean doConsole(String chave) { return chave.matches("PCS[A-Z]\\d{5}"); }
    public static boolean parece(String nome) { String e = SyncPs2.ext(nome); return e.equals("vpk") || e.equals("zip") || e.equals("pkg"); }
    public static boolean pasta(File d) { return new File(d, FICHA).isFile(); }

    /** As pastas com sce_sys/param.sfo dentro desta */
    public static List<File> pastas(File d) { List<File> l = new ArrayList<>(); junta(d, 0, l); return l; }
    private static void junta(File d, int fundo, List<File> l) {
        if (pasta(d)) { l.add(d); return; }
        File[] x = d.listFiles(File::isDirectory);
        if (x != null && fundo < 5) { Arrays.sort(x); for (File f : x) if (!f.getName().startsWith(".")) junta(f, fundo + 1, l); }
    }

    /** null: não é de PS Vita */
    public static PacoteVita ler(File f) throws IOException {
        if (f.isDirectory()) {
            File s = new File(f, FICHA), i = new File(f, ICONE);
            if (!s.isFile() || s.length() > 1 << 20) return null;
            return ficha(Files.readAllBytes(s.toPath()), new File(f, "sce_pfs").isDirectory(), 0, i.isFile() && i.length() < 1 << 21 ? Files.readAllBytes(i.toPath()) : null, f.getName());
        }
        if (SyncPs2.ext(f.getName()).equals("pkg")) return pkg(f);
        try (ZipFile z = new ZipFile(f)) {
            ZipEntry melhor = null;
            Set<String> travas = new HashSet<>();
            long soma = 0;
            for (ZipEntry e : Collections.list(z.entries())) {
                String n = e.getName();
                soma += Math.max(0, e.getSize());
                int t = n.indexOf(TRAVA);
                if (t == 0 || t > 0 && n.charAt(t - 1) == '/') travas.add(n.substring(0, t));
                if (!n.endsWith(FICHA) || e.getSize() > 1 << 20) continue;
                if (melhor == null || peso(z, e) < peso(z, melhor)) melhor = e;   // um pacote com o jogo e a atualização é o jogo
            }
            if (melhor == null) return null;
            String base = melhor.getName().substring(0, melhor.getName().length() - FICHA.length());
            ZipEntry i = z.getEntry(base + ICONE);
            return ficha(le(z, melhor), travas.contains(base), soma, i == null || i.getSize() > 1 << 21 ? null : le(z, i), f.getName());
        } catch (ZipException e) { return null; }
    }
    private static byte[] le(ZipFile z, ZipEntry e) throws IOException { try (InputStream i = z.getInputStream(e)) { return i.readAllBytes(); } }
    private static int peso(ZipFile z, ZipEntry e) throws IOException {
        Map<String, String> s = Sfo.ler(le(z, e));
        String t = s == null ? "" : s.getOrDefault("CATEGORY", "");
        return t.startsWith(JOGO) ? 0 : t.startsWith(ATUALIZACAO) ? 1 : 2;
    }

    /** Um .pkg vem cifrado da loja: o app só diz de que jogo é, para explicar por que não abre */
    private static PacoteVita pkg(File f) throws IOException {
        byte[] b = new byte[0x60];
        try (InputStream i = Files.newInputStream(f.toPath())) { if (i.readNBytes(b, 0, b.length) < b.length) return null; }
        if (b[0] != 0x7F || b[1] != 'P' || b[2] != 'K' || b[3] != 'G') return null;
        String id = new String(b, 0x30, 0x24, StandardCharsets.US_ASCII);                       // "UP9000-PCSA00011_00-..."
        if (id.length() < 16 || !doConsole(id.substring(7, 16))) return null;
        return new PacoteVita(id.substring(7, 16), "", JOGO, "", true, f.length(), null);
    }

    private static PacoteVita ficha(byte[] sfo, boolean trava, long tamanho, byte[] icone, String arquivo) {
        Map<String, String> s = Sfo.ler(sfo);
        if (s == null) return null;
        String id = s.getOrDefault("TITLE_ID", "").trim().toUpperCase(Locale.ROOT), t = s.getOrDefault("TITLE", "").replaceAll("\\s+", " ").trim(), c = s.getOrDefault("CATEGORY", JOGO);
        if (id.isEmpty() || c.startsWith("sd")) return null;                                      // um save tem a mesma ficha
        if (!id.matches("[A-Z0-9]{9}")) { CRC32 x = new CRC32(); x.update((t.isEmpty() ? arquivo : t).getBytes(StandardCharsets.UTF_8)); id = String.format(Locale.ROOT, "%08X", x.getValue()); }
        if (icone != null && (icone.length < 8 || icone[1] != 'P' || icone[2] != 'N')) icone = null;
        return new PacoteVita(id, t, c.startsWith(ATUALIZACAO) ? ATUALIZACAO : c.startsWith(EXTRA) ? EXTRA : JOGO, s.getOrDefault("APP_VER", ""), trava && doConsole(id), tamanho, icone);
    }

    /** Pela quarta letra do código */
    public static String regiao(String id) {
        if (!doConsole(id)) return "";
        switch (id.charAt(3)) { case 'A': case 'E': return "EUA"; case 'B': case 'F': return "Europa"; case 'C': case 'G': return "Japão"; case 'D': case 'H': return "Ásia"; default: return ""; }
    }
}
