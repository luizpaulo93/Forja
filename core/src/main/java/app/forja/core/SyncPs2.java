// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Ties a PS2 game's own folder (Pastas) to the folders the PS2 core reads, which it lays out by kind and not by game: memory cards, save states, patch files
 * and texture packs. Called around a game's run, never while it runs. The newer file wins, and what it replaces is kept once beside it (.antes).
 */
public final class SyncPs2 {
    private SyncPs2() {}

    public static final String CARTAO = "Cartao de memoria.ps2", ESTADOS = "Estados", ANTES = ".antes", PONTO = ".autosave", MARCA = " forja ";
    private static final long FOLGA_MS = 2000;   // shared storage keeps times to two seconds on some cards
    private static final Set<String> IMAGENS = new HashSet<>(Arrays.asList("png", "dds", "ktx2", "jpg", "jpeg", "webp"));
    private static final Set<String> DISCOS = new HashSet<>(Arrays.asList("iso", "chd", "cso", "zso", "gz", "bin", "img", "mdf", "nrg"));

    /** The card a game with its own memory card plays on */
    public static String cartao(String serial) { return serial.toUpperCase(Locale.ROOT) + ".ps2"; }

    /** Before the game starts: what is newer in its folder goes to the core. Returns what was brought */
    public static List<String> entrar(File jogo, File sistema, String serial) throws IOException { return saves(jogo, sistema, serial, true); }

    /** After the game ended: what the core wrote goes to the game's folder */
    public static List<String> sair(File jogo, File sistema, String serial) throws IOException { return saves(jogo, sistema, serial, false); }

    private static List<String> saves(File jogo, File sistema, String serial, boolean entra) throws IOException {
        List<String> feito = new ArrayList<>();
        File meu = new File(jogo, Pastas.SAVES), cartao = new File(meu, CARTAO), dele = new File(new File(sistema, "memcards"), cartao(serial));
        if (entra ? passa(cartao, dele) : passa(dele, cartao)) feito.add(CARTAO);
        File estados = new File(meu, ESTADOS), sst = new File(sistema, "sstates");
        File[] l = (entra ? estados : sst).listFiles(File::isFile);
        if (l != null) for (File f : l) {
            String n = f.getName();
            if (!n.toUpperCase(Locale.ROOT).startsWith(serial.toUpperCase(Locale.ROOT) + " ") || n.endsWith(ANTES) || n.endsWith(".tmp") || n.contains(PONTO)) continue;   // o ponto exato é grande e muda a cada partida: quem o guarda é o Historico
            if (passa(f, new File(entra ? sst : estados, n))) feito.add(n);
        }
        return feito;
    }

    /** Copies when the target is missing or older with other content; the target it replaces is kept as .antes */
    static boolean passa(File de, File para) throws IOException {
        if (!de.isFile() || de.length() == 0) return false;
        if (para.isFile()) {
            if (de.lastModified() - para.lastModified() <= FOLGA_MS) return false;
            if (iguais(de, para)) { para.setLastModified(de.lastModified()); return false; }
            Files.copy(para.toPath(), new File(para.getPath() + ANTES).toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        copia(de, para);
        return true;
    }

    /**
     * O ponto exato em que o jogo parou, guardado pelo núcleo ao sair; null quando não há, ou quando o cartão de memória é mais novo que ele: aí o save do próprio
     * jogo é o mais recente. nao: pontos até esta hora não valem (a pessoa voltou a um save antigo); sim: o ponto desta hora vale mesmo com um cartão mais novo
     */
    public static File ponto(File sistema, String serial, long nao, long sim) {
        if (serial == null) return null;
        String s = serial.toUpperCase(Locale.ROOT);
        File[] l = new File(sistema, "sstates").listFiles((d, n) -> n.toUpperCase(Locale.ROOT).startsWith(s + " (") && n.endsWith(")" + PONTO + ".p2s"));
        File p = null;
        if (l != null) for (File f : l) if (f.length() > 0 && (p == null || f.lastModified() > p.lastModified())) p = f;
        if (p == null || p.lastModified() <= nao) return null;
        if (sim != 0 && Math.abs(p.lastModified() - sim) <= FOLGA_MS) return p;
        File c = new File(new File(sistema, "memcards"), cartao(serial));
        return c.lastModified() - p.lastModified() > 60_000 ? null : p;   // o núcleo ainda mexe no cartão enquanto fecha
    }

    /** Same content. Files.mismatch and InputStream.skipNBytes are the JDK's: Android does not have them, or only from 14 on */
    public static boolean iguais(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;
        try (InputStream x = new FileInputStream(a); InputStream y = new FileInputStream(b)) {
            byte[] p = new byte[1 << 16], q = new byte[1 << 16];
            for (;;) {
                int n = x.readNBytes(p, 0, p.length);
                if (n != y.readNBytes(q, 0, q.length) || !Arrays.equals(p, q)) return false;
                if (n < p.length) return true;
            }
        }
    }

    static void pula(InputStream in, long n) throws IOException {
        while (n > 0) {
            long k = in.skip(n);
            if (k <= 0) { if (in.read() < 0) throw new EOFException(); k = 1; }
            n -= k;
        }
    }

    private static void copia(File de, File para) throws IOException {
        File d = para.getParentFile();
        if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("nao consegui criar " + d);
        File t = new File(para.getPath() + ".tmp");
        Files.copy(de.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(t.toPath(), FileTime.fromMillis(de.lastModified()));
        Files.move(t.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    // ---- .pnach files ----

    private static final Pattern SEM_TRAPACA = Pattern.compile("(?i)\\[(widescreen|no-?interlacing)|gsaspectratio=|gsinterlacemode=");

    /** A patch file put where the core reads it. trapaca: it went to cheats/, which the core loads only with cheats on */
    public static final class Pnach {
        public final File origem, destino; public final boolean trapaca;
        Pnach(File o, File d, boolean t) { origem = o; destino = d; trapaca = t; }
    }

    /**
     * Every .pnach in the game's Mods, Traducoes and Dublagem, copied under the name the core looks for (SERIAL_CRC*.pnach, matched case by case). A copy made
     * here before whose source is gone is taken away again; the player's other patch files are never touched
     */
    public static List<Pnach> pnach(File jogo, File sistema, String serial, String crc) throws IOException {
        List<Pnach> out = new ArrayList<>();
        if (serial == null || crc == null || !crc.matches("[0-9A-Fa-f]{8}")) return out;
        String ini = serial.toUpperCase(Locale.ROOT) + "_" + crc.toUpperCase(Locale.ROOT) + MARCA;
        Set<File> ficam = new HashSet<>();
        for (String p : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) for (File f : dentro(new File(jogo, p), 3)) {
            if (!ext(f).equals("pnach") || f.length() > 8 << 20) continue;
            String texto = new String(Files.readAllBytes(f.toPath()), StandardCharsets.ISO_8859_1);
            boolean trapaca = !SEM_TRAPACA.matcher(texto).find();
            String nome = f.getName().substring(0, f.getName().length() - 6).replaceAll("(?i)^([A-Z]{4}-\\d{5}_)?[0-9A-F]{8}[ _-]*", "").replaceAll("[^\\p{L}\\p{N} ._()-]", " ").trim();
            File d = new File(new File(sistema, trapaca ? "cheats" : "patches"), ini + p.toLowerCase(Locale.ROOT) + (nome.isEmpty() ? "" : " " + nome) + ".pnach");
            for (int i = 2; ficam.contains(d); i++) d = new File(d.getParentFile(), ini + p.toLowerCase(Locale.ROOT) + " " + nome + " " + i + ".pnach");
            if (!d.isFile() || !iguais(f, d)) copia(f, d);
            ficam.add(d);
            out.add(new Pnach(f, d, trapaca));
        }
        for (String p : new String[] {"cheats", "patches"}) {
            File[] l = new File(sistema, p).listFiles((d, n) -> n.startsWith(ini) && n.endsWith(".pnach"));
            if (l != null) for (File f : l) if (!ficam.contains(f)) Files.deleteIfExists(f.toPath());
        }
        return out;
    }

    // ---- Textures ----

    public interface Aviso { void arquivo(int feitos, String nome); }

    public static File texturas(File sistema, String serial) { return new File(new File(new File(sistema, "textures"), serial.toUpperCase(Locale.ROOT)), "replacements"); }

    /**
     * Texture packs into the core's folder for this game. From Texturas they are moved (packs are gigabytes, and two copies would not fit); a zip is unpacked and
     * then removed. From Traducoes and Dublagem the images are copied, over the pack's. Returns how many images were put
     */
    public static int texturas(File jogo, File sistema, String serial, Aviso aviso) throws IOException {
        File alvo = texturas(sistema, serial);
        int[] n = {0};
        File base = new File(jogo, Pastas.TEXTURAS);
        for (File f : dentro(base, 12)) {
            if (ext(f).equals("zip")) { if (zip(f, alvo, serial, aviso, n) > 0) Files.deleteIfExists(f.toPath()); }
            else if (IMAGENS.contains(ext(f))) {
                File d = alvo(alvo, base.toPath().relativize(f.toPath()).toString(), serial);
                Files.createDirectories(d.getParentFile().toPath());
                Files.move(f.toPath(), d.toPath(), StandardCopyOption.REPLACE_EXISTING);
                n[0]++;
                if (aviso != null) aviso.arquivo(n[0], f.getName());
            }
        }
        vazias(base, true);
        for (String p : new String[] {Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
            File b = new File(jogo, p);
            for (File f : dentro(b, 12)) {
                if (!IMAGENS.contains(ext(f))) continue;
                File d = alvo(alvo, b.toPath().relativize(f.toPath()).toString(), serial);
                if (d.isFile() && d.length() == f.length() && d.lastModified() == f.lastModified()) continue;
                copia(f, d);
                n[0]++;
                if (aviso != null) aviso.arquivo(n[0], f.getName());
            }
        }
        return n[0];
    }

    /** What a pack wraps its files in (a folder, SERIAL/, replacements/) is left out; the rest of the path stays, the core finds an image by its name in any subfolder */
    static File alvo(File alvo, String rel, String serial) {
        String[] p = rel.replace('\\', '/').split("/");
        int ini = 0;
        for (int i = 0; i < p.length - 1; i++) if (p[i].equalsIgnoreCase("replacements") || p[i].equalsIgnoreCase(serial)) ini = i + 1;
        File d = alvo;
        for (int i = ini; i < p.length; i++) if (!p[i].isEmpty() && !p[i].equals(".") && !p[i].equals("..")) d = new File(d, p[i]);
        return d;
    }

    private static int zip(File z, File alvo, String serial, Aviso aviso, int[] n) throws IOException {
        int antes = n[0];
        try (ZipFile f = new ZipFile(z)) {
            for (Enumeration<? extends ZipEntry> e = f.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                if (x.isDirectory() || !IMAGENS.contains(ext(x.getName()))) continue;
                File d = alvo(alvo, x.getName(), serial);
                Files.createDirectories(d.getParentFile().toPath());
                try (InputStream in = f.getInputStream(x)) { Files.copy(in, d.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                n[0]++;
                if (aviso != null) aviso.arquivo(n[0], d.getName());
            }
        }
        return n[0] - antes;
    }

    // ---- Versions of the disc: translated and dubbed ones ----

    public static final class Versao {
        public final String nome; public final File arquivo; public final boolean patch;   // patch: to be applied to the game first
        Versao(String nome, File arquivo, boolean patch) { this.nome = nome; this.arquivo = arquivo; this.patch = patch; }
    }

    /** What the player put in Traducoes and Dublagem that is a disc, or a patch that makes one */
    public static List<Versao> versoes(File jogo) {
        List<Versao> out = new ArrayList<>();
        for (String p : new String[] {Pastas.TRADUCOES, Pastas.DUBLAGEM}) for (File f : dentro(new File(jogo, p), 3)) {
            String n = f.getName(), e = ext(f);
            boolean patch = Patch.suporta(n);
            if (!patch && !DISCOS.contains(e) || n.endsWith(".parte")) continue;
            if (patch && pronto(f).isFile()) continue;   // its disc is in the list already
            if (e.equals("bin") && f.length() < 32 << 20) continue;   // a data track or a small file, not a game
            out.add(new Versao((p.equals(Pastas.DUBLAGEM) ? "Dublagem: " : "Tradução: ") + Arrumador.nome(new File(jogo, p), f, n.substring(0, n.length() - e.length() - 1)), f, patch));
        }
        return out;
    }

    /** The disc a patch makes: beside it, under its name */
    public static File pronto(File patch) { String n = patch.getName(); return new File(patch.getParentFile(), n.substring(0, n.lastIndexOf('.')) + ".iso"); }

    // ----

    static String ext(File f) { return ext(f.getName()); }
    static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }

    static List<File> dentro(File d, int fundo) {
        List<File> out = new ArrayList<>();
        File[] l = d.listFiles();
        if (l == null) return out;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo > 0) out.addAll(dentro(f, fundo - 1)); }
            else out.add(f);
        }
        return out;
    }

    private static void vazias(File d, boolean raiz) {
        File[] l = d.listFiles(File::isDirectory);
        if (l != null) for (File f : l) vazias(f, false);
        String[] resto = d.list();
        if (!raiz && resto != null && resto.length == 0) d.delete();
    }
}
