// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Uma pasta só para todos os consoles: a pessoa solta em Forja/Jogos os jogos e tudo deles, e aqui se descobre de que jogo é cada arquivo. O que se sabe com certeza vai
 * para a pasta daquele jogo, e o Arrumador o põe na parte certa. O que não se sabe com certeza fica onde está, com os jogos mais parecidos, para a pessoa escolher:
 * nada é posto num jogo por palpite. Nada é apagado, e o que o jogo recusa volta para o lugar.
 *
 * O que dá certeza: o código do jogo no nome ou dentro do arquivo; o CRC do jogo que um patch BPS ou um .pnach pede; estar numa pasta em que só há um jogo; e o nome
 * inteiro do jogo, quando o resto do nome só diz o que o arquivo é (tradução, PT-BR, v1.2). "God of War 3" não é "God of War". Dois jogos com o mesmo nome, de dois
 * consoles ou de duas regiões, só se separam quando o nome do arquivo ou da pasta diz qual é.
 */
public final class Separador {
    /** Um jogo da lista do console. titulo: o nome gravado dentro do jogo, ou "" */
    public static final class Jogo {
        public final Pastas.Console console; public final String chave, nome, titulo; public final File arquivo;
        public Jogo(Pastas.Console c, String chave, String nome, String titulo, File arquivo) { console = c; this.chave = chave; this.nome = nome; this.titulo = titulo == null ? "" : titulo; this.arquivo = arquivo; }
    }

    /** O que aconteceu com uma coisa solta. jogo e parte: entrou. erro: não entrou, e por quê. escolher: a pessoa diz de que jogo é, e talvez traz os mais parecidos */
    public static final class Solto {
        public final File arquivo; public final Jogo jogo; public final String parte, erro; public final boolean escolher; public final List<Jogo> talvez;
        /** Os consoles em que ele serve, quando falta escolher */ public Set<Pastas.Console> consoles = Collections.emptySet();
        Solto(File a, Jogo j, String p, String e, boolean x, List<Jogo> t) { arquivo = a; jogo = j; parte = p; erro = e; escolher = x; talvez = t; }
    }

    /** Uma pasta para olhar. copia: é da pessoa, e o que serve é copiado, sem tirar de lá */
    public static final class Raiz {
        final File pasta; final Set<Pastas.Console> consoles; final boolean copia, mista;
        public Raiz(File pasta, Collection<Pastas.Console> consoles, boolean copia) { this.pasta = pasta; this.consoles = java.util.EnumSet.copyOf(consoles); this.copia = copia; mista = consoles.size() > 2; }
    }

    /** O CRC de um jogo de PS2, como o emulador o conta; null quando não dá para saber */
    public interface Crc { String de(Jogo j); }

    private static final Set<String> JOGO_PS2 = tipos("iso chd cso zso gz bin cue img mdf mds nrg dump elf m3u sub"), JOGO_SWITCH = tipos("nsp nsz xci xcz nup"), JOGO_WIIU = tipos("wua wud wux wuhb rpx iso"),
            JOGO_CARTUCHO = tipos("sfc smc fig swc z64 n64 v64 rom bin 7z gz"), UM_SO = tipos("iso chd cso zso rvz gcz wbfs ciso wia gcm");
    private static Set<String> tipos(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    private final Pastas pastas; private final List<Jogo> jogos; private final Set<File> deJogo; private final Crc crc; private final Set<String> copiados;
    private Raiz raiz;
    private final Map<String, String> crcs = new HashMap<>();
    private final List<Solto> out = new ArrayList<>();

    private Separador(Pastas p, Collection<Jogo> jogos, Collection<File> outros, Crc crc, Set<String> copiados) {
        pastas = p; this.crc = crc; this.jogos = new ArrayList<>(jogos); deJogo = new HashSet<>(outros); this.copiados = copiados;
        for (Jogo j : jogos) deJogo.add(j.arquivo);
    }

    /**
     * Separa o que há de solto em cada pasta. jogos: os das listas de todos os consoles, um por arquivo; outros: arquivos que também são de jogos (o segundo disco, por
     * exemplo); copiados: o que já foi copiado das pastas da pessoa, que cresce aqui. Chamado sem jogo na tela; quem chama garante uma vez só ao mesmo tempo
     */
    public static List<Solto> separa(Pastas p, List<Raiz> raizes, Collection<Jogo> jogos, Collection<File> outros, Crc crc, Set<String> copiados) {
        Separador s = new Separador(p, jogos, outros, crc, copiados);
        for (Raiz r : raizes) {
            s.raiz = r;
            if (!r.copia) s.repetidos(r.pasta);
            s.anda(r.pasta, 0, null);
        }
        return s.out;
    }

    /** A pasta de jogos de um console só, como até o 0.1.8 */
    public static Raiz deUm(Pastas p, Pastas.Console c) {
        return new Raiz(p.jogos(c), c == Pastas.Console.GAMECUBE || c == Pastas.Console.WII ? java.util.EnumSet.of(Pastas.Console.GAMECUBE, Pastas.Console.WII) : c == Pastas.Console.SNES || c == Pastas.Console.N64 ? java.util.EnumSet.of(Pastas.Console.SNES, Pastas.Console.N64) : java.util.EnumSet.of(c), false);
    }

    /** A pessoa disse de que jogo é */
    public static Solto entrega(Pastas p, Jogo j, File f, boolean copia, Set<String> copiados) {
        Separador s = new Separador(p, Collections.singletonList(j), Collections.emptyList(), null, copiados);
        s.raiz = new Raiz(f.getParentFile(), java.util.EnumSet.of(j.console), copia);
        return s.leva(f, j);
    }

    // ---- A volta pela pasta ----

    private void anda(File d, int fundo, Jogo dono) {
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            String n = f.getName();
            if (n.startsWith(".") || deJogo.contains(f) || raiz.copia && copiados.contains(marca(f))) continue;
            String sis = raiz.mista ? Mistura.sistema(f) : null;
            if (sis != null) { out.add(new Solto(f, null, null, sis, false, Collections.emptyList())); continue; }
            if (Arrumador.calado(n)) continue;
            if (!f.isDirectory()) { if (!eJogo(n)) solto(f, dono); else if (raiz.mista) desconhecido(f, n); continue; }
            Set<Pastas.Console> dona = Mistura.dona(f);
            if (raiz.consoles.contains(Pastas.Console.SWITCH) && (dona.contains(Pastas.Console.SWITCH) || dona.isEmpty()) && codigo(f)) continue;   // a cópia de um jogo ou de uma atualização em pasta: a biblioteca a lê
            if (new File(f, "riivolution").isDirectory() || raiz.mista && !dona.isEmpty()) { solto(f, dono); continue; }   // um mod inteiro, mesmo com um programa dentro que a lista tomou por jogo
            Map<String, Jogo> nela = new LinkedHashMap<>();
            for (Jogo j : jogos) if (dentroDe(j.arquivo, f)) nela.put(j.console + j.chave, j);
            if (!nela.isEmpty() || temJogo(f, 0) || raiz.mista && deConsole(n)) { if (fundo < 4) anda(f, fundo + 1, nela.size() == 1 ? nela.values().iterator().next() : null); continue; }
            solto(f, dono);
        }
    }

    /** "PS2", "Traduções de GameCube": uma pasta em que a pessoa junta coisas de um console, e não uma coisa só */
    private static boolean deConsole(String n) {
        if (Mistura.ditos(n).isEmpty()) return false;
        for (String x : palavras(Mistura.semConsoles(n))) if (!NEUTRO.matcher(x).matches() && !x.matches("jogos|games|roms|isos|arquivos|coisas|sony|nintendo")) return false;
        return true;
    }

    /** Tem cara de jogo, e nenhum console o reconheceu */
    private void desconhecido(File f, String n) {
        String e = SyncPs2.ext(n);
        if (!e.matches("iso|chd|cso|zso|mdf|nrg|rvz|wbfs|gcz|ciso|wia|gcm|tgc|wad|sfc|smc|fig|swc|z64|n64|v64|7z")) return;   // cue, bin e outros são pedaços; os de Switch e de Wii U a lista deles diz
        if (!Arrumador.assentado(f)) out.add(new Solto(f, null, null, Arrumador.COPIANDO, false, Collections.emptyList()));
        else out.add(new Solto(f, null, null, e.equals("7z") ? "o app só abre .7z com um jogo de Super Nintendo ou de Nintendo 64. Descompacte, ou use ZIP"
                : Mistura.psp(f) ? "é um jogo de PSP, que esta versão do app não abre" : "não consegui saber de que console é. O arquivo pode estar incompleto", false, Collections.emptyList()));
    }

    /** Um arquivo que é de jogo pelo tipo, mesmo que o leitor ainda não o tenha aberto: não é daqui */
    private boolean eJogo(String n) {
        for (Pastas.Console c : raiz.consoles) if (eJogo(c, n)) return true;
        return false;
    }
    private static boolean eJogo(Pastas.Console c, String n) {
        String e = SyncPs2.ext(n);
        switch (c) {
            case PS2: return JOGO_PS2.contains(e);
            case SWITCH: return JOGO_SWITCH.contains(e);
            case WIIU: return JOGO_WIIU.contains(e);
            case SNES: case N64: return JOGO_CARTUCHO.contains(e);
            default: return DiscoNintendo.parece(n);
        }
    }
    private boolean temJogo(File d, int fundo) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) if (deJogo.contains(f) || (f.isDirectory() ? fundo < 4 && temJogo(f, fundo + 1) : eJogo(f.getName()) && !SyncPs2.ext(f.getName()).matches("bin|rom|elf|dol|rpx|img"))) return true;
        return false;
    }
    private static boolean codigo(File d) {
        if (d.getName().endsWith("-work") || new File(d, "base").isDirectory() || new File(d, "updates").isDirectory()) return true;
        File x = new File(d, "exefs");
        return new File(x, "main").isFile() && (new File(x, "sdk").isFile() || new File(x, "rtld").isFile());
    }
    private static boolean dentroDe(File f, File d) { return f != null && f.toPath().startsWith(d.toPath()); }

    private void solto(File f, Jogo dono) {
        if (raiz.copia && copiados.contains(marca(f))) return;
        // em que consoles ele serve, pelo que é; o nome dele, ou o da pasta em que está, pode dizer de qual fala
        Map<Pastas.Console, Arrumador.Item> serve = new LinkedHashMap<>();
        String erro = null; boolean dito = false;
        for (Pastas.Console c : raiz.consoles) {
            Arrumador.Item v = Arrumador.veja(c, f);
            if (v == null) continue;
            dito = true;
            if (v.parte != null) serve.put(c, v);
            else if (erro == null || erro.startsWith("este tipo de arquivo não serve") || erro.startsWith("não achei nada")) erro = v.erro;
        }
        if (!dito) return;
        if (!Arrumador.assentado(f)) { out.add(new Solto(f, null, null, Arrumador.COPIANDO, false, Collections.emptyList())); return; }
        if (raiz.mista) for (File x = f; x != null && !x.equals(raiz.pasta); x = x.getParentFile()) {
            Set<Pastas.Console> d = Mistura.ditos(x.isDirectory() ? x.getName() : semTipo(x.getName()));
            d.retainAll(serve.keySet());
            if (!d.isEmpty()) { serve.keySet().retainAll(d); break; }
        }
        Achado a = achado(f, dono != null && serve.containsKey(dono.console) ? dono : null, serve.keySet());
        if (a.certo != null && !serve.isEmpty()) { out.add(leva(f, a.certo)); return; }
        if (f.isDirectory() && Mistura.dona(f).isEmpty()) {   // uma pasta com coisas de vários jogos: cada uma por si, e só quando alguma se acha
            int de = out.size(); boolean achou = false;
            File[] l = f.listFiles();
            if (l != null) { Arrays.sort(l); for (File x : l) if (!Arrumador.calado(x.getName()) && (x.isDirectory() || x.getName().toLowerCase(Locale.ROOT).matches(".*\\.(zip|pnach|hts|htc)") || Patch.suporta(x.getName()))) solto(x, null); }
            for (int i = de; i < out.size(); i++) achou |= out.get(i).jogo != null;
            if (achou) return;
            while (out.size() > de) out.remove(out.size() - 1);
        }
        if (serve.isEmpty()) { out.add(new Solto(f, null, null, raiz.mista && (erro == null || erro.startsWith("este tipo de arquivo")) ? "este tipo de arquivo não serve para nenhum console do app" : raiz.mista && erro.startsWith("não achei nada que sirva") ? "não achei nada que sirva para um jogo aqui dentro" : erro, false, Collections.emptyList())); return; }
        Solto s = new Solto(f, null, null, a.fora != null ? "é do jogo " + a.fora + ", que não está na sua lista" : a.talvez.isEmpty() ? "não deu para saber de que jogo é" : "não deu para ter certeza de que jogo é", true, a.talvez);
        s.consoles = java.util.EnumSet.copyOf(serve.keySet());
        out.add(s);
    }

    static String marca(File f) { return f.getPath().replace('\n', ' ') + "|" + (f.isDirectory() ? 0 : f.length()) + "|" + f.lastModified(); }

    /** Leva para a pasta do jogo e deixa o Arrumador pôr na parte certa. O que ele recusar volta para onde estava */
    private Solto leva(File f, Jogo j) {
        File la = null;
        try {
            File d = pastas.criarJogo(j.console, j.nome, j.chave);
            la = Arrumador.livre(d, f.getName());
            if (raiz.copia) copia(f, la, d);
            else if (!f.renameTo(la)) throw new IOException("o Android não deixou mover o arquivo");
            Arrumador.Item i = Arrumador.um(j.console, d, la);
            if (i != null && i.erro == null) { if (raiz.copia) copiados.add(marca(f)); return new Solto(i.arquivo, j, i.parte, null, false, Collections.emptyList()); }
            volta(la, f);
            return new Solto(f, null, null, i == null ? "não achei nada que sirva para " + j.nome : i.erro, false, Collections.emptyList());
        } catch (IOException | RuntimeException e) {
            if (la != null) volta(la, f);
            return new Solto(f, null, null, e.getMessage() == null ? e.toString() : e.getMessage(), false, Collections.emptyList());
        }
    }
    private void volta(File de, File para) { if (raiz.copia) apaga(de); else if (de.exists() && !para.exists()) de.renameTo(para); }
    /** Só a cópia que acabou de ser feita aqui */
    private static void apaga(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) apaga(f); d.delete(); }

    private static void copia(File de, File para, File espaco) throws IOException {
        long t = tamanho(de);
        if (t + (200L << 20) > espaco.getUsableSpace()) throw new IOException("falta espaço no aparelho para copiar: ocupa " + Math.max(1, t >> 20) + " MB");
        File p = new File(para.getParentFile(), "." + para.getName() + ".parte");
        apaga(p);
        try { copia(de, p); if (!p.renameTo(para)) throw new IOException("o Android não deixou copiar para a pasta do jogo"); } finally { if (p.exists()) apaga(p); }
    }
    private static void copia(File de, File para) throws IOException {
        if (!de.isDirectory()) { java.nio.file.Files.copy(de.toPath(), para.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); para.setLastModified(de.lastModified()); return; }
        if (!para.mkdirs()) throw new IOException("não consegui criar " + para.getName());
        File[] l = de.listFiles();
        if (l == null) throw new IOException("não consegui ler " + de.getName());
        for (File f : l) copia(f, new File(para, f.getName()));
    }
    private static long tamanho(File f) { if (!f.isDirectory()) return f.length(); long n = 0; File[] l = f.listFiles(); if (l != null) for (File x : l) n += tamanho(x); return n; }

    /**
     * O mesmo jogo duas vezes na pasta, uma cópia com nome de tradução ou de dublagem: ela é uma versão do outro, e vai para a parte dela. Só discos de um arquivo; um
     * CUE diz o nome dos arquivos dele, e mudá-los de lugar o quebraria
     */
    private void repetidos(File raiz) {
        Map<String, List<Jogo>> iguais = new LinkedHashMap<>();
        for (Jogo j : jogos) if (j.arquivo != null && dentroDe(j.arquivo, raiz) && j.arquivo.isFile()) iguais.computeIfAbsent(j.console + j.chave, k -> new ArrayList<>()).add(j);
        for (List<Jogo> l : iguais.values()) {
            if (l.size() < 2) continue;
            List<Jogo> mudadas = new ArrayList<>();
            for (Jogo j : l) if (Arrumador.peloNome(j.arquivo.getName(), null) != null) mudadas.add(j);
            if (mudadas.isEmpty() || mudadas.size() == l.size()) continue;
            for (Jogo j : mudadas) {
                if (!UM_SO.contains(SyncPs2.ext(j.arquivo.getName())) || !Arrumador.assentado(j.arquivo)) continue;
                Solto s = leva(j.arquivo, j);
                if (s.erro == null) out.add(s);   // recusado, continua na lista como um jogo: nada a dizer
            }
        }
    }

    // ---- De que jogo é ----

    private static final class Achado { Jogo certo; String fora; List<Jogo> talvez = Collections.emptyList(); }

    /** Os nomes e os textos de dentro que dizem de que jogo uma coisa é */
    private static final class Pistas { final List<String> caminhos = new ArrayList<>(), nomes = new ArrayList<>(), textos = new ArrayList<>(); final Set<String> crcs = new LinkedHashSet<>(); }

    private Achado achado(File f, Jogo dono, Set<Pastas.Console> cs) {
        Achado a = new Achado();
        if (cs.isEmpty()) return a;
        Pistas p = pistas(f);
        Set<Jogo> fortes = new LinkedHashSet<>(); Set<String> fora = new LinkedHashSet<>();
        for (Pastas.Console c : cs) {
            for (String s : p.caminhos) codigos(c, s, fortes, fora);
            for (String s : p.textos) codigos(c, s, fortes, fora);
            for (String x : p.crcs) porCrc(c, x, fortes);
            if (c == Pastas.Console.N64) for (String s : p.caminhos) for (String parte : s.split("/")) porTitulo(parte, fortes);
        }
        fortes = porChave(fortes);
        if (fortes.size() == 1) { a.certo = fortes.iterator().next(); return a; }
        if (fortes.size() > 1) { a.talvez = new ArrayList<>(fortes); return a; }
        List<Jogo> js = new ArrayList<>();
        for (Jogo j : jogos) if (cs.contains(j.console)) js.add(j);
        if (!fora.isEmpty()) { a.fora = fora.iterator().next(); a.talvez = parecidos(js, p.nomes); return a; }
        if (dono != null) { a.certo = dono; return a; }
        Set<Jogo> certos = new LinkedHashSet<>();
        boolean vago = false, outra = false;
        for (String s : p.nomes) {
            Set<Jogo> x = porChave(peloNome(js, s));
            char r = regiaoDita(s);
            if (r != 0 && x.size() > 1) { Set<Jogo> y = new LinkedHashSet<>(x); y.removeIf(j -> regiao(j) != r); if (y.size() == 1) x = y; }
            for (Jogo j : x) outra |= r != 0 && regiao(j) != 0 && regiao(j) != r;   // feito para outra região do mesmo jogo
            vago |= x.size() > 1; certos.addAll(x);
        }
        certos = porChave(certos);
        if (certos.size() == 1 && !vago && !outra) a.certo = certos.iterator().next();
        else a.talvez = certos.isEmpty() ? parecidos(js, p.nomes) : new ArrayList<>(certos);
        return a;
    }

    /** Para a pessoa escolher entre dois iguais no nome */
    public static String regiaoEscrita(Jogo j) { char r = regiao(j); return r == 'U' ? "americano" : r == 'E' ? "europeu" : r == 'J' ? "japonês" : ""; }
    /** U, E, J, ou 0 quando não se sabe */
    private static char regiao(Jogo j) {
        String k = j.chave;
        if (j.console == Pastas.Console.PS2 && k.length() > 2) return k.charAt(2) == 'U' ? 'U' : k.charAt(2) == 'E' ? 'E' : k.charAt(2) == 'P' ? 'J' : 0;
        if (j.console == Pastas.Console.GAMECUBE || j.console == Pastas.Console.WII) { String r = DiscoNintendo.regiao(k); return r.equals("EUA") ? 'U' : r.equals("Europa") ? 'E' : r.equals("Japão") ? 'J' : 0; }
        return j.arquivo == null ? 0 : regiaoDita(j.arquivo.getName());
    }
    private static char regiaoDita(String s) {
        String t = " " + s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ") + " ";
        boolean u = t.matches(".* (usa|eua|us|ntsc ?u) .*"), e = t.matches(".* (europe|europa|eur|eu|pal) .*"), j = t.matches(".* (japan|japao|jpn|jp|ntsc ?j) .*");
        return u && !e && !j ? 'U' : e && !u && !j ? 'E' : j && !u && !e ? 'J' : 0;
    }

    /** A mesma chave em dois arquivos é um jogo só */
    private static Set<Jogo> porChave(Collection<Jogo> l) { Map<String, Jogo> m = new LinkedHashMap<>(); for (Jogo j : l) m.putIfAbsent(j.console + j.chave, j); return new LinkedHashSet<>(m.values()); }

    private static final Pattern DISCO = Pattern.compile("(?<![A-Z])([A-Z]{4})[-_ .]?(\\d{3})[._]?(\\d{2})(?!\\d)"), SWITCH = Pattern.compile("(?<![0-9A-F])(01[0-9A-F]{14})(?![0-9A-F])"),
            WIIU = Pattern.compile("(?<![0-9A-F])0005000[0CE]-?([0-9A-F]{8})(?![0-9A-F])"), OITO = Pattern.compile("(?<![0-9A-F])([0-9A-F]{8})(?![0-9A-F])"), SEIS = Pattern.compile("(?<![A-Z0-9])([A-Z0-9]{3,6})(?![A-Z0-9])");

    /** O código de um jogo num nome ou num texto. fora: um código que não é de nenhum jogo da lista */
    private void codigos(Pastas.Console c, String s, Set<Jogo> fortes, Set<String> fora) {
        String t = s.toUpperCase(Locale.ROOT);
        switch (c) {
            case SWITCH:
                for (Matcher m = SWITCH.matcher(t); m.find(); ) {   // o da atualização e o do DLC levam ao do jogo
                    long id = Long.parseUnsignedLong(m.group(1), 16);
                    acha(c, String.format(Locale.ROOT, "%016X", id & ~0x1FFFL), fortes, fora, m.group(1));
                }
                return;
            case WIIU: for (Matcher m = WIIU.matcher(t); m.find(); ) acha(c, "00050000" + m.group(1), fortes, fora, m.group()); return;
            case SNES: case N64: return;   // o código deles é o CRC, em porCrc
            case GAMECUBE: case WII: {
                // só em colchetes ou parênteses, como pasta inteira ou no id do Riivolution: seis letras soltas são uma palavra
                List<String> l = new ArrayList<>(Arrays.asList(s.split("/")));
                for (Matcher m = Pattern.compile("[\\[(]([A-Z0-9]{3,6})[\\])]").matcher(s); m.find(); ) l.add(m.group(1));
                for (Matcher m = Pattern.compile("<id\\s+game\\s*=\\s*[\"']([A-Za-z0-9]{3,6})[\"']").matcher(s); m.find(); ) l.add(m.group(1));
                for (String x : l) { if (!SEIS.matcher(x).matches()) continue; for (Jogo j : jogos) if (j.console == c && (x.length() == 6 || x.length() == 4 ? j.chave.equals(x) : x.length() == 3 && j.chave.length() == 6 && j.chave.startsWith(x))) fortes.add(j); }
                return;
            }
            default: for (Matcher m = DISCO.matcher(t); m.find(); ) acha(c, m.group(1) + m.group(2) + m.group(3), fortes, fora, m.group(1) + "-" + m.group(2) + m.group(3));   // PS2, e os códigos de PSP e de PS Vita
        }
    }
    private void acha(Pastas.Console c, String chave, Set<Jogo> fortes, Set<String> fora, String dito) {
        boolean tem = false;
        for (Jogo j : jogos) if (j.console == c && j.chave.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "").equals(chave)) { fortes.add(j); tem = true; }
        if (!tem && (c != Pastas.Console.PS2 || dito.matches("(S[CL]|U[CL]|NP|PCS|B[CL]|PBP|TCP).*"))) fora.add(dito);
    }

    private void porCrc(Pastas.Console c, String x, Set<Jogo> fortes) {
        for (Jogo j : jogos) {
            if (j.console != c) continue;
            if (c == Pastas.Console.SNES || c == Pastas.Console.N64) { if (j.chave.equalsIgnoreCase(x)) fortes.add(j); }
            else if (c == Pastas.Console.PS2 && crc != null) {
                if (!crcs.containsKey(j.arquivo.getPath())) crcs.put(j.arquivo.getPath(), crc.de(j));
                if (x.equalsIgnoreCase(crcs.get(j.arquivo.getPath()))) fortes.add(j);
            }
        }
    }

    /** Os pacotes de texturas de Nintendo 64 levam o nome gravado no cartucho: "ZELDA MAJORA'S MASK_HIRESTEXTURES.hts" */
    private void porTitulo(String parte, Set<Jogo> fortes) {
        String x = parte.replaceAll("(?i)_hirestextures.*|#.*|\\.(hts|htc|zip)$", "").trim();
        if (x.length() >= 5) for (Jogo j : jogos) if (j.console == Pastas.Console.N64 && x.equalsIgnoreCase(j.titulo.trim())) fortes.add(j);
    }

    // ---- Pelo nome ----

    private static final Pattern NEUTRO = Pattern.compile("pt|br|ptbr|port|portugues|portuguese|brasil|brasileir[oa]|brazil|brazilian|ingles|english|traduc(ao|oes)|traduzid[oa]|translat(ion|ed)|legendas?|legendad[oa]|subs?|subtitles?|dub|dublagem|dublad[oa]|dubbed|voz|vozes|audio|"
            + "patch|patche[ds]|update|atualizac(ao|oes)|upd|dlcs?|extras?|conteudo|addon|mods?|pack|pacote|hd|fullhd|uhd|sd|\\dk|hires|res|alta|resolucao|textur(as?|es?|epack)|widescreen|wide|ws|fps|\\d+fps|\\d+hz|\\d+p|quadros|usa|eua|us|eur|europe|europa|eu|pal|ntsc|ntscu|ntscj|jp|jpn|japan|japao|world|"
            + "v\\d*|ver|version|versao|rev|r\\d+|final|beta|alpha|full|complet[oa]|corrigid[oa]|fix|correcao|correcoes|dis[ck]o?|cd|dvd|iso|rom|game|jogo|ips|bps|xdelta|ppf|pnach|cheats?|codes?|codigos?|trapacas?|xd3|nx|ps2|ps1|psx|switch|snes|sfc|n64|wii|wiiu|gc|gcn|gamecube|psp|vita|"
            + "para|pra|for|e|com|em|no|na|by|por|parte|part|novo|nova|new|\\d{1,4}");
    private static final Map<String, String> ROMANOS = new HashMap<>();
    static { String[] r = {"ii", "iii", "iv", "vi", "vii", "viii", "ix", "xi", "xii", "xiii"}; int[] n = {2, 3, 4, 6, 7, 8, 9, 11, 12, 13}; for (int i = 0; i < r.length; i++) ROMANOS.put(r[i], String.valueOf(n[i])); }
    private static final Set<String> SOLTAS = tipos("the of and a an o os as do da dos das de del la le");

    /** As palavras de um nome, sem acento, sem o que está entre colchetes e sem número de versão; "II" é "2" */
    static List<String> palavras(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[\\[(][^\\])]*[\\])]", " ").replaceAll("['’`´]", "").replaceAll("\\bv?\\d+(\\.\\d+)+\\b", " ");
        List<String> l = new ArrayList<>();
        for (String x : t.split("[^\\p{L}\\p{Nd}]+")) if (!x.isEmpty() && !SOLTAS.contains(x)) l.add(ROMANOS.getOrDefault(x, x));
        return l;
    }

    /** Onde as palavras do jogo aparecem, juntas e em ordem; -1 quando não */
    private static int onde(List<String> onde, List<String> jogo) { return jogo.isEmpty() ? -1 : Collections.indexOfSubList(onde, jogo); }

    private static List<List<String>> nomes(Jogo j) {
        Set<List<String>> l = new LinkedHashSet<>();
        l.add(palavras(j.nome));
        if (j.arquivo != null) l.add(palavras(semTipo(j.arquivo.getName())));
        List<List<String>> r = new ArrayList<>(l);
        r.removeIf(x -> x.isEmpty() || x.size() == 1 && x.get(0).length() < 3);
        return r;
    }

    /** Os jogos cujo nome inteiro está neste, quando o resto só diz o que o arquivo é. De dois que servem, vale o de nome maior: "God of War 2" sobre "God of War" */
    private static List<Jogo> peloNome(List<Jogo> jogos, String s) {
        List<String> t = palavras(s);
        List<Jogo> r = new ArrayList<>();
        int maior = 0;
        for (Jogo j : jogos) for (List<String> n : nomes(j)) {
            int i = onde(t, n);
            if (i < 0 || n.size() < maior) continue;
            boolean certo = true;
            int fim = i + n.size();
            if (fim < t.size() && t.get(fim).matches("\\d{1,2}")) certo = false;   // o número logo depois do nome é de outro jogo da série
            for (int k = 0; k < t.size() && certo; k++) {
                if (k >= i && k < fim) continue;
                if (k > fim && t.get(k).matches("by|por")) break;   // daí em diante é quem fez
                certo = NEUTRO.matcher(t.get(k)).matches();
            }
            if (!certo) continue;
            if (n.size() > maior) { r.clear(); maior = n.size(); }
            if (!r.contains(j)) r.add(j);
        }
        return r;
    }

    /** Os que têm alguma palavra em comum, os mais parecidos primeiro: é só uma sugestão */
    private static List<Jogo> parecidos(List<Jogo> jogos, List<String> nomes) {
        Map<Jogo, Integer> pontos = new LinkedHashMap<>();
        for (Jogo j : porChave(jogos)) {
            int melhor = 0;
            for (String s : nomes) { Set<String> t = new HashSet<>(palavras(s)); for (List<String> n : nomes(j)) { int k = 0; for (String x : new HashSet<>(n)) if (t.contains(x) && !NEUTRO.matcher(x).matches()) k += x.length() < 3 ? 1 : 3; melhor = Math.max(melhor, k); } }
            if (melhor >= 3) pontos.put(j, melhor);
        }
        List<Jogo> l = new ArrayList<>(pontos.keySet());
        l.sort((a, b) -> pontos.get(b) - pontos.get(a));
        return new ArrayList<>(l.subList(0, Math.min(3, l.size())));
    }

    // ---- O que há dentro ----

    private static final int MUITOS = 5000, TEXTO = 1 << 20;
    private static String semTipo(String n) { int i = n.lastIndexOf('.'); return i > 0 && n.length() - i <= 8 && !n.substring(i + 1).contains(" ") ? n.substring(0, i) : n; }

    private Pistas pistas(File f) {
        Pistas p = new Pistas();
        String n = f.isDirectory() ? f.getName() : semTipo(f.getName());
        p.caminhos.add(f.getName()); p.nomes.add(n);
        try {
            if (f.isDirectory()) {
                List<File> l = SyncPs2.dentro(f, 8);
                int k = 0;
                for (File x : l) { String r = f.toPath().relativize(x.toPath()).toString().replace('\\', '/'); if (k++ >= MUITOS && !le(r)) continue; try (InputStream in = le(r) ? new FileInputStream(x) : null) { olha(p, r, in, x); } }
            } else if (SyncPs2.ext(f.getName()).equals("zip")) {
                try (ZipFile z = new ZipFile(f)) {
                    int k = 0;
                    for (ZipEntry e : Collections.list(z.entries())) { String r = e.getName().replace('\\', '/'); if (e.isDirectory() || k++ >= MUITOS && !le(r)) continue; try (InputStream in = le(r) ? z.getInputStream(e) : null) { olha(p, r, in, null); } }
                }
            } else try (InputStream in = le(f.getName()) ? new FileInputStream(f) : null) { olha(p, f.getName(), in, f); }
        } catch (IOException | RuntimeException e) { /* vale o que já se viu */ }
        return p;
    }

    private static boolean le(String n) { return n.toLowerCase(Locale.ROOT).matches("(.*/)?(rules\\.txt|meta\\.xml|[^/]+\\.pnach|[^/]+\\.bps|riivolution/[^/]+\\.xml|(.*/)?riivolution/[^/]+\\.xml)"); }

    /** in: aberto só para o que le() pede; f: o arquivo, quando não está num ZIP */
    private void olha(Pistas p, String r, InputStream in, File f) throws IOException {
        p.caminhos.add(r);
        String b = r.substring(r.lastIndexOf('/') + 1), e = SyncPs2.ext(b);
        boolean patch = Patch.suporta(b) || e.equals("pnach");
        if (patch && p.nomes.size() < 40 && !p.nomes.contains(semTipo(b)) && palavras(semTipo(b)).stream().anyMatch(x -> !NEUTRO.matcher(x).matches())) p.nomes.add(semTipo(b));
        if (e.equals("pnach")) for (Matcher m = OITO.matcher(b.toUpperCase(Locale.ROOT)); m.find(); ) p.crcs.add(m.group(1));
        if (in == null) return;
        if (e.equals("bps")) { String x = f != null ? fimDoBps(f) : fimDoBps(in); if (x != null) p.crcs.add(x); return; }
        String t = new String(ate(in, TEXTO), StandardCharsets.UTF_8);
        if (b.equalsIgnoreCase("rules.txt")) { Matcher m = Pattern.compile("(?im)^\\s*titleIds\\s*=\\s*(.*)$").matcher(t); if (m.find()) p.textos.add(m.group(1).replace(",", " ")); }
        else if (b.equalsIgnoreCase("meta.xml")) { Matcher m = Pattern.compile("<title_id[^>]*>([^<]*)<").matcher(t); if (m.find()) p.textos.add(m.group(1)); }
        else if (e.equals("pnach")) { Matcher m = Pattern.compile("(?im)^\\s*gametitle\\s*=\\s*(.*)$").matcher(t); if (m.find()) { p.textos.add(m.group(1)); p.nomes.add(m.group(1).trim()); } }
        else if (e.equals("xml")) p.textos.add(t);
    }

    private static byte[] ate(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int k; o.size() < max && (k = in.read(b, 0, Math.min(b.length, max - o.size()))) > 0; ) o.write(b, 0, k);
        return o.toByteArray();
    }

    /** Um patch BPS diz no fim o CRC do jogo para que foi feito */
    private static String fimDoBps(File f) throws IOException {
        if (f.length() < 19) return null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) { byte[] b = new byte[12]; r.seek(f.length() - 12); r.readFully(b); return hex(b, 0); }
    }
    private static String fimDoBps(InputStream in) throws IOException {
        byte[] fim = new byte[12], b = new byte[65536];
        long n = 0;
        for (int k; (k = in.read(b)) > 0; n += k) {
            if (k >= 12) System.arraycopy(b, k - 12, fim, 0, 12);
            else { System.arraycopy(fim, k, fim, 0, 12 - k); System.arraycopy(b, 0, fim, 12 - k, k); }
        }
        return n < 19 ? null : hex(fim, 0);
    }
    private static String hex(byte[] b, int o) { return String.format(Locale.ROOT, "%08X", Setores.le32(b, o)); }
}
