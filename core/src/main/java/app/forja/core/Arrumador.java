// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Uma pasta só: o que a pessoa solta direto na pasta de um jogo (Por jogo/&lt;jogo&gt;) vai para a parte certa dela, pelo que o arquivo é e não pelo nome. Um ZIP é
 * aberto numa pasta com o nome dele e fica onde estava. Nada é apagado nem trocado: um nome que já existe ganha um número. O que não serve fica no lugar, com o motivo.
 */
public final class Arrumador {
    private Arrumador() {}

    /** O que aconteceu com um arquivo solto ou com um ZIP. erro nulo: foi para a parte */
    public static final class Item {
        public final File arquivo; public final String parte, erro;
        Item(File a, String p, String e) { arquivo = a; parte = p; erro = e; }
    }

    private static final Set<String> SWITCH = new HashSet<>(Arrays.asList("nsp", "nsz", "xci", "xcz", "nup")), IMAGENS = new HashSet<>(Arrays.asList("png", "dds", "ktx2", "jpg", "jpeg", "webp")),
            DISCOS = new HashSet<>(Arrays.asList("iso", "chd", "cso", "zso", "gz", "bin", "cue", "img", "mdf", "mds", "nrg")), HD64 = new HashSet<>(Arrays.asList("hts", "htc")),
            CALADOS = new HashSet<>(Arrays.asList("txt", "nfo", "url", "md", "pdf", "html", "htm", "diz", "ini", "log", "parte", "tmp", "lock", "sha1", "md5", "sfv")),
            SAVES = new HashSet<>(Arrays.asList("ps2", "mcd", "mcr", "psu", "max", "cbs", "p2s", "srm", "sav", "sra", "eep", "fla", "mpk", "st0"));
    private static final Pattern DUB = Pattern.compile("(?i)(^|[^a-z])dub(l|b|s|\\b|[^a-z])|dublad|dublagem|(^|[^a-z])vozes"), TRAD = Pattern.compile("(?i)tradu|legend(a|ad)|pt[ _.-]?br|(^|[^a-z])(ptbr|br)([^a-z]|$)|portugu|brasil|brazil|translat");
    private static final long GUARDA = 200L << 20;   // o que sempre sobra livre no aparelho

    /** O que um arquivo ajuda a dizer, sem dizer o que é: um leia-me, por exemplo. Fica quieto no lugar */
    public static boolean calado(String nome) { return nome.startsWith(".") || CALADOS.contains(SyncPs2.ext(nome)) || nome.toLowerCase(Locale.ROOT).matches("(capa\\.(png|jpe?g|webp)|thumbs\\.db|desktop\\.ini)"); }

    /** Terminou de ser copiado: não mudou nos últimos segundos, ou não muda enquanto se olha */
    public static boolean assentado(File f) {
        long[] a = medida(f, 0);
        if (System.currentTimeMillis() - a[1] > 15_000) return true;
        try { Thread.sleep(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return Arrays.equals(a, medida(f, 0));
    }
    private static long[] medida(File f, int fundo) {
        if (!f.isDirectory()) return new long[] {f.length(), f.lastModified()};
        long[] r = {0, f.lastModified()};
        File[] l = f.listFiles();
        if (l != null && fundo < 8) for (File x : l) { long[] m = medida(x, fundo + 1); r[0] += m[0] + 1; r[1] = Math.max(r[1], m[1]); }
        return r;
    }

    /** Arruma a pasta de um jogo. Chamado com o jogo fechado; quem chama garante uma vez só por pasta ao mesmo tempo */
    public static List<Item> arruma(Pastas.Console c, File pasta) {
        List<Item> out = new ArrayList<>();
        File[] l = pasta.listFiles();
        if (l == null) return out;
        Arrays.sort(l);
        Set<String> partes = new HashSet<>();
        for (String p : c.partes()) partes.add(p.toLowerCase(Locale.ROOT));
        for (File f : l) {
            String n = f.getName();
            if (calado(n) || f.isDirectory() && partes.contains(n.toLowerCase(Locale.ROOT))) continue;
            if (c == Pastas.Console.SWITCH && (n.endsWith("-work") || SWITCH.contains(SyncPs2.ext(n)))) continue;   // a biblioteca do Switch os acha aqui mesmo
            try {
                if (!assentado(f)) { out.add(new Item(f, null, "ainda está sendo copiado. Espere terminar e toque em Atualizar")); continue; }
                if (!f.isDirectory() && SyncPs2.ext(n).equals("zip")) { Item i = zip(c, pasta, f, null); if (i != null) out.add(i); continue; }
                String[] q = f.isDirectory() ? daPasta(c, f) : c == Pastas.Console.VITA && SyncPs2.ext(n).equals("vpk") ? vita(n, java.util.Collections.singletonList(f), Collections.emptySet()) : doArquivo(c, n, f.length());
                if (q[0] == null) { if (q[1] != null) out.add(new Item(f, null, q[1])); continue; }
                File alvo = livre(new File(pasta, q[0]), n);
                if (!alvo.getParentFile().isDirectory() && !alvo.getParentFile().mkdirs()) throw new IOException("não consegui criar a pasta " + q[0]);
                if (!f.renameTo(alvo)) throw new IOException("o Android não deixou mover o arquivo");
                if (c == Pastas.Console.N64 && alvo.isDirectory() && q[0].equals(Pastas.TEXTURAS)) sobeHd(alvo.getParentFile(), alvo);
                if (c == Pastas.Console.PSP && alvo.isDirectory() && q[0].equals(Pastas.DLC)) sobeDlc(alvo.getParentFile(), alvo);
                out.add(new Item(alvo, q[0], null));
            } catch (IOException | RuntimeException e) { out.add(new Item(f, null, motivo(e))); }
        }
        // os ZIP postos já na parte certa
        for (String p : c == Pastas.Console.WIIU ? new String[0]   // os mods de Wii U e de Switch em ZIP o próprio console abre
                : c == Pastas.Console.SWITCH ? new String[] {Pastas.UPDATES, Pastas.DLC} : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
            File[] z = new File(pasta, p).listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".zip") && !n.startsWith("."));
            if (z != null) for (File f : z) try {
                if (!assentado(f)) { out.add(new Item(f, null, "ainda está sendo copiado. Espere terminar e toque em Atualizar")); continue; }
                Item i = zip(c, pasta, f, p);
                if (i != null) out.add(i);
            } catch (IOException | RuntimeException e) { out.add(new Item(f, null, motivo(e))); }
        }
        return out;
    }

    private static String motivo(Exception e) {
        if (e instanceof ZipException) return "o ZIP está incompleto ou estragado. Copie de novo";
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }

    /** Mods, tradução ou dublagem, pelo nome; senao: o que o tipo costuma ser */
    static String peloNome(String n, String senao) { return DUB.matcher(n).find() ? Pastas.DUBLAGEM : TRAD.matcher(n).find() ? Pastas.TRADUCOES : senao; }

    /** {parte, motivo}: a parte nula com motivo é uma recusa; as duas nulas, fica quieto */
    private static String[] doArquivo(Pastas.Console c, String n, long tamanho) {
        String e = SyncPs2.ext(n);
        String[] nao = {null, "este tipo de arquivo não serve para " + (c == Pastas.Console.PS2 ? "o PS2" : "o " + c.pasta)};
        if (SAVES.contains(e)) return new String[] {null, "é um save. Ponha na pasta Saves do jogo"};
        if (e.equals("rar") || e.equals("7z") && c != Pastas.Console.SNES && c != Pastas.Console.N64) return new String[] {null, "o app não abre ." + e + ". Descompacte, ou use ZIP"};
        switch (c) {
            case PS2:
                if (e.equals("pnach")) return new String[] {peloNome(n, Pastas.MODS), null};
                if (Patch.suporta(n) || DISCOS.contains(e)) return new String[] {peloNome(n, Pastas.TRADUCOES), null};
                return IMAGENS.contains(e) ? new String[] {Pastas.TEXTURAS, null} : nao;
            case SNES: case N64:
                if (c == Pastas.Console.N64 && (HD64.contains(e) || IMAGENS.contains(e))) return new String[] {Pastas.TEXTURAS, null};
                return Patch.suporta(n) || Cartucho.parece(n) ? new String[] {peloNome(n, Pastas.TRADUCOES), null} : nao;
            case GAMECUBE: case WII:
                if (IMAGENS.contains(e)) return new String[] {Pastas.TEXTURAS, null};
                return Patch.suporta(n) || DiscoNintendo.parece(n) ? new String[] {peloNome(n, Pastas.TRADUCOES), null} : nao;
            case PSP:
                if (e.equals("pbp") || e.equals("edat")) return new String[] {Pastas.DLC, null};
                if (IMAGENS.contains(e)) return new String[] {Pastas.TEXTURAS, null};
                return Patch.suporta(n) || e.matches("iso|cso|zso|chd") ? new String[] {peloNome(n, Pastas.TRADUCOES), null} : nao;
            case VITA:
                if (e.equals("vpk")) return new String[] {Pastas.UPDATES, null};
                if (e.equals("pkg")) return new String[] {null, "um .pkg ainda tem a proteção da loja, e o app não a tira"};
                return IMAGENS.contains(e) ? new String[] {Pastas.TEXTURAS, null} : nao;
            case WIIU:
                return e.equals("wua") || e.equals("wux") || e.equals("wud") ? new String[] {Pastas.UPDATES, null} : nao;
            default:
                return e.equals("ips") || e.equals("pchtxt") ? new String[] {null, "um patch solto não diz de que versão é. Ponha a pasta inteira do mod, ou o ZIP dele"} : nao;
        }
    }

    private static String[] daPasta(Pastas.Console c, File d) {
        List<File> l = SyncPs2.dentro(d, 7);
        Set<String> nomes = new HashSet<>();
        for (File f : l) nomes.add(d.toPath().relativize(f.toPath()).toString().replace('\\', '/').toLowerCase(Locale.ROOT));
        String p = conteudo(c, d.getName(), nomes);
        if (p != null) return new String[] {p, null};
        if (c == Pastas.Console.VITA) return vita(d.getName(), PacoteVita.pastas(d), nomes);
        if (c == Pastas.Console.WIIU) for (File f : l) if (f.getName().equalsIgnoreCase("meta.xml")) {
            String x = "";
            try { x = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).toUpperCase(Locale.ROOT); } catch (IOException e) { /* fica sem saber */ }
            if (x.contains("0005000E")) return new String[] {Pastas.UPDATES, null};
            if (x.contains("0005000C")) return new String[] {Pastas.DLC, null};
            return new String[] {null, "é um jogo inteiro. Ponha em Forja/Wii U/Jogos"};
        }
        if (c == Pastas.Console.SWITCH) {
            for (String n : nomes) if (SWITCH.contains(SyncPs2.ext(n)) || n.endsWith("exefs/main") && !nomes.contains("exefs/main")) return new String[] {null, null};   // a biblioteca lê
            return new String[] {null, "a pasta não tem romfs, exefs, atualização nem DLC"};
        }
        return new String[] {null, l.isEmpty() ? null : "não achei nada que sirva para este jogo dentro da pasta"};
    }

    /** PS Vita: a ficha diz o que é; sem ficha, só com imagens são texturas, e o resto entra por cima dos arquivos do jogo */
    private static String[] vita(String nome, List<File> pacotes, Set<String> nomes) {
        for (File x : pacotes) try {
            PacoteVita p = PacoteVita.ler(x);
            if (p != null) return p.tipo.equals(PacoteVita.JOGO) ? new String[] {null, "é um jogo inteiro. Ponha em Forja/PS Vita/Jogos"} : new String[] {p.tipo.equals(PacoteVita.EXTRA) ? Pastas.DLC : Pastas.UPDATES, null};
        } catch (IOException e) { /* o próximo */ }
        if (nomes.isEmpty()) return new String[] {null, null};
        boolean so = true;
        for (String n : nomes) so &= IMAGENS.contains(SyncPs2.ext(n)) || calado(n.substring(n.lastIndexOf('/') + 1));
        return new String[] {so ? Pastas.TEXTURAS : peloNome(nome, Pastas.MODS), null};
    }

    /** A parte de um conjunto de arquivos (uma pasta, ou o que há num ZIP), pelo que ele tem; null quando não dá para dizer */
    static String conteudo(Pastas.Console c, String nome, Set<String> nomes) {
        boolean patch = false, disco = false, pnach = false, imagem = false, hd = false, regra = false, mod = false, rom = false, riiv = false, extra = false;
        for (String n : nomes) {
            String e = SyncPs2.ext(n), b = n.substring(n.lastIndexOf('/') + 1);
            patch |= Patch.suporta(n); disco |= DISCOS.contains(e); pnach |= e.equals("pnach"); imagem |= IMAGENS.contains(e); hd |= HD64.contains(e); regra |= b.equals("rules.txt");
            rom |= Cartucho.parece(n) && !e.equals("bin") && !e.equals("zip") && !e.equals("gz");
            extra |= e.equals("edat") || e.equals("pbp");
            riiv |= ("/" + n).matches(".*/riivolution/[^/]+\\.xml");
            mod |= ("/" + n).matches(".*/(romfs|exefs|atmosphere|contents|cheats)/.*") || e.equals("pchtxt");
        }
        switch (c) {
            case PS2: return patch || disco ? peloNome(nome, Pastas.TRADUCOES) : pnach ? peloNome(nome, Pastas.MODS) : imagem ? Pastas.TEXTURAS : null;
            case SNES: return patch || rom ? peloNome(nome, Pastas.TRADUCOES) : null;
            case N64: return patch || rom ? peloNome(nome, Pastas.TRADUCOES) : hd || imagem ? Pastas.TEXTURAS : null;
            case GAMECUBE: case WII: return riiv ? peloNome(nome, Pastas.MODS) : patch ? peloNome(nome, Pastas.TRADUCOES) : imagem ? Pastas.TEXTURAS : null;
            case PSP: return extra ? Pastas.DLC : patch || disco ? peloNome(nome, Pastas.TRADUCOES) : imagem ? Pastas.TEXTURAS : null;
            case WIIU: return regra ? peloNome(nome, Pastas.MODS) : null;
            default: return mod ? peloNome(nome, Pastas.MODS) : null;
        }
    }

    // ---- ZIP ----

    /** O que se aproveita de um ZIP em cada console; o resto dele fica lá dentro */
    private static boolean serve(Pastas.Console c, String n) {
        String e = SyncPs2.ext(n);
        if (n.substring(n.lastIndexOf('/') + 1).startsWith(".") || n.contains("__MACOSX")) return false;
        switch (c) {
            case PS2: return Patch.suporta(n) || DISCOS.contains(e) || IMAGENS.contains(e) || e.equals("pnach");
            case SNES: return Patch.suporta(n);
            case N64: return Patch.suporta(n) || HD64.contains(e) || IMAGENS.contains(e);
            case SWITCH: return SWITCH.contains(e);
            case GAMECUBE: case WII: case PSP: case VITA: return true;   // um mod com riivolution usa arquivos de qualquer tipo
            default: return false;
        }
    }

    /** parte: a em que o ZIP já está; null, solto na pasta do jogo. null de volta: já tinha sido aberto, ou não há o que dizer */
    private static Item zip(Pastas.Console c, File pasta, File z, String parte) throws IOException {
        String nome = z.getName().substring(0, z.getName().length() - 4), marca = z.length() + "|" + z.lastModified();
        Map<String, String> feitos = feitos(pasta);
        String onde = feitos.get(z.getName() + "|" + marca);
        if (onde != null && new File(pasta, onde).exists()) return null;
        PacoteVita v = c == Pastas.Console.VITA ? PacoteVita.ler(z) : null;
        if (v != null) {   // o motor instala o pacote fechado
            if (parte != null) return null;
            return v.tipo.equals(PacoteVita.JOGO) ? new Item(z, null, "é um jogo inteiro. Ponha em Forja/PS Vita/Jogos") : muda(pasta, z, v.tipo.equals(PacoteVita.EXTRA) ? Pastas.DLC : Pastas.UPDATES);
        }
        try (ZipFile f = new ZipFile(z)) {
            List<ZipEntry> l = new ArrayList<>();
            Set<String> nomes = new HashSet<>();
            long soma = 0;
            for (ZipEntry e : Collections.list(f.entries())) {
                String n = e.getName().replace('\\', '/');
                if (e.isDirectory() || n.endsWith("/")) continue;
                nomes.add(n.toLowerCase(Locale.ROOT));
                if (serve(c, n)) { l.add(e); soma += Math.max(0, e.getSize()); }
            }
            if (c == Pastas.Console.GAMECUBE || c == Pastas.Console.WII) {   // só um mod entra inteiro; de um patch ou de um pacote de texturas entra o que serve
                boolean riiv = false;
                for (String n : nomes) riiv |= ("/" + n).matches(".*/riivolution/[^/]+\\.xml");
                if (!riiv) l.removeIf(e -> !Patch.suporta(e.getName()) && !IMAGENS.contains(SyncPs2.ext(e.getName())));
            }
            if (c == Pastas.Console.PSP && !Pastas.DLC.equals(conteudo(c, nome, nomes))) l.removeIf(e -> !Patch.suporta(e.getName()) && !IMAGENS.contains(SyncPs2.ext(e.getName())) && !DISCOS.contains(SyncPs2.ext(e.getName())) && !e.getName().toLowerCase(Locale.ROOT).endsWith("textures.ini"));
            boolean switchSolto = c == Pastas.Console.SWITCH && !l.isEmpty();
            String tem = switchSolto ? Pastas.UPDATES : c == Pastas.Console.VITA ? vita(nome, java.util.Collections.emptyList(), nomes)[0] : conteudo(c, nome, nomes);
            if (tem == null) {
                if (parte != null && (c == Pastas.Console.SNES || c == Pastas.Console.N64)) return null;   // o ZIP de um jogo de SNES ou N64, que o app abre direto
                if (parte == null && (c == Pastas.Console.SNES || c == Pastas.Console.N64) && Cartucho.ler(z) != null) return muda(pasta, z, peloNome(nome, Pastas.TRADUCOES));
                return new Item(z, null, c == Pastas.Console.WIIU ? "o ZIP não tem um pacote com rules.txt. Uma atualização ou DLC entra em pasta, com code, content e meta" : "não achei nada que sirva para este jogo dentro do ZIP");
            }
            if (l.isEmpty()) return parte == null ? muda(pasta, z, tem) : null;   // mods de Switch, pacotes de Wii U e jogos de cartucho: o ZIP inteiro é que entra
            // imagens de PS2 são texturas, seja qual for a parte do ZIP; o resto segue a parte escolhida pela pessoa
            String p = parte != null && !tem.equals(Pastas.TEXTURAS) ? parte : tem;
            File base = new File(pasta, p), alvo = livre(base, nome), area = new File(base, "." + nome + ".parte");
            if (soma + GUARDA > pasta.getUsableSpace()) throw new IOException("falta espaço: o ZIP aberto ocupa " + (soma >> 20) + " MB");
            apaga(area);
            if (!area.mkdirs()) throw new IOException("não consegui criar a pasta " + p);
            try {
                String raiz = area.getCanonicalPath() + File.separator;
                byte[] b = new byte[1 << 16];
                for (ZipEntry e : l) {
                    String n = e.getName().replace('\\', '/');
                    for (String x : n.split("/")) if (x.equals("..")) throw new IOException("o ZIP tenta gravar fora da pasta dele");
                    File d = new File(area, n);
                    if (!d.getCanonicalPath().startsWith(raiz)) throw new IOException("o ZIP tenta gravar fora da pasta dele");
                    File m = d.getParentFile();
                    if (!m.isDirectory() && !m.mkdirs()) throw new IOException("não consegui criar " + m.getName());
                    long feito = 0;
                    try (InputStream in = f.getInputStream(e); OutputStream o = Files.newOutputStream(d.toPath())) {
                        for (int k; (k = in.read(b)) > 0; ) {
                            o.write(b, 0, k);
                            if ((feito += k) % (64L << 20) < k && pasta.getUsableSpace() < GUARDA) throw new IOException("acabou o espaço livre ao abrir o ZIP");   // o tamanho dito no ZIP pode não ser o de verdade
                        }
                    }
                }
                if (!area.renameTo(alvo)) throw new IOException("o Android não deixou abrir o ZIP aqui");
            } catch (IOException | RuntimeException e) { apaga(area); throw e; }
            feito(pasta, z.getName() + "|" + marca, c == Pastas.Console.PSP && p.equals(Pastas.DLC) ? "." : p + "/" + alvo.getName());   // a pasta do ZIP de DLC se desfaz logo abaixo
            if (c == Pastas.Console.N64 && p.equals(Pastas.TEXTURAS)) sobeHd(base, alvo);
            if (c == Pastas.Console.PSP && p.equals(Pastas.DLC)) sobeDlc(base, alvo);
            return new Item(alvo, p, null);
        }
    }

    /** O núcleo de N64 só vê um pacote .hts ou .htc na própria pasta Texturas, e não dentro de outra */
    private static void sobeHd(File base, File d) { for (File f : SyncPs2.dentro(d, 7)) if (HD64.contains(SyncPs2.ext(f)) && !f.getParentFile().equals(base)) f.renameTo(livre(base, f.getName())); }

    /** O PSP lê o conteúdo extra direto na pasta DLC. De PSP/GAME/ULUS10041/x fica x; sem o código no caminho, sai a pasta que embrulha tudo. Um nome que já existe fica onde estava */
    private static void sobeDlc(File base, File d) {
        File de = d;
        for (File[] l; (l = de.listFiles()) != null && l.length == 1 && l[0].isDirectory(); ) de = l[0];
        for (File f : SyncPs2.dentro(d, 9)) {
            File topo = de;
            for (File p = f.getParentFile(); p != null && !p.equals(base); p = p.getParentFile()) if (p.getName().matches("(?i)[A-Z]{4}\\d{5}")) topo = p;
            File x = base.toPath().resolve(topo.toPath().relativize(f.toPath())).toFile(), p = x.getParentFile();
            if (!x.exists() && (p.isDirectory() || p.mkdirs())) f.renameTo(x);
        }
        vazia(d);
    }
    private static boolean vazia(File d) {
        File[] l = d.listFiles();
        boolean v = true;
        if (l != null) for (File f : l) v &= f.isDirectory() && vazia(f);
        return v && d.delete();
    }

    private static Item muda(File pasta, File f, String parte) throws IOException {
        File alvo = livre(new File(pasta, parte), f.getName());
        if (!alvo.getParentFile().isDirectory() && !alvo.getParentFile().mkdirs() || !f.renameTo(alvo)) throw new IOException("o Android não deixou mover o arquivo");
        return new Item(alvo, parte, null);
    }

    // os ZIP já abertos, e onde: numa lista escondida na pasta do jogo. As texturas de PS2 saem da pasta ao entrar no jogo, então a pasta vazia some e o ZIP não é aberto de novo por isso
    private static final String LISTA = ".zips abertos";
    private static Map<String, String> feitos(File pasta) {
        Map<String, String> m = new HashMap<>();
        try { for (String s : Files.readAllLines(new File(pasta, LISTA).toPath(), StandardCharsets.UTF_8)) { int i = s.indexOf('\t'); if (i > 0) m.put(s.substring(0, i), s.substring(i + 1).startsWith(Pastas.TEXTURAS + "/") ? "." : s.substring(i + 1)); } }
        catch (IOException | RuntimeException e) { /* nenhum */ }
        return m;
    }
    private static void feito(File pasta, String z, String onde) throws IOException {
        Files.write(new File(pasta, LISTA).toPath(), (z + "\t" + onde + "\n").getBytes(StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }

    private static File livre(File d, String n) {
        File f = new File(d, n);
        int i = n.lastIndexOf('.');
        String a = i > 0 ? n.substring(0, i) : n, e = i > 0 ? n.substring(i) : "";
        for (int k = 2; f.exists(); k++) f = new File(d, a + " (" + k + ")" + e);
        return f;
    }

    private static void apaga(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) apaga(f);
        d.delete();
    }

    /** O nome de um arquivo de uma parte, com a pasta em que está dentro dela: "patch" sozinho não diz de que tradução é */
    public static String nome(File parte, File f, String nome) {
        String r = parte.toPath().relativize(f.toPath()).getName(0).toString();
        return r.equals(f.getName()) ? nome : r + ", " + nome;
    }

    /** Os arquivos de uma parte da pasta do jogo, também dentro das pastas dela */
    public static List<File> dentro(File d, int fundo) { return SyncPs2.dentro(d, fundo); }
}
