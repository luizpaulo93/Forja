// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Todos os saves de todos os jogos, com a história de cada um, na pasta Forja/Saves. Sem nada do Android: o teste roda no computador.
 *
 * <pre>
 * Forja/Saves/
 *   God of War II (PS2) [SCUS-97481]/
 *     2026-12-31 00h07m12, Cartão, Galaxy Tab S9 (0123456789ab bbbb2222).forjasave   um por save gerado: de que jogo é, quando, em que aparelho e os arquivos dele
 *   Apagados/&lt;item~chave&gt;.txt                                                      o que a pessoa mandou apagar, para não voltar de uma cópia antiga
 * </pre>
 * Cada save é um arquivo inteiro, com um nome que nenhum outro save tem: copiar esta pasta por cima da de outro aparelho é somar as duas, e um arquivo que chegou pela
 * metade não vale. O que decide é o que está gravado dentro, nunca o nome nem a data do arquivo. Nada aqui é trocado nem apagado pelo app: um save novo é um arquivo a
 * mais. Cada registro aponta para o anterior (pai), e é isso que decide primeiro qual save continua qual; só entre os que seguiram separados vale a hora.
 * O arquivo savesforja-*.zip junta vários saves com uma lista do que tem dentro, e cada parte é conferida antes de entrar. Um .forjasave é o mesmo, com um save só.
 */
public final class Historico {
    public static final String INDICE = "savesforja.txt", PREFIXO = "savesforja-";
    private static final String MARCA = "savesforja\t1", REGISTROS = "registros", OBJETOS = "objetos", APAGADOS = "apagados.txt", MORTOS = "Apagados";
    /** O fim do nome de um save sozinho */
    public static final String FIM = ".forjasave";
    /** Duas gravações em aparelhos diferentes com menos tempo que isto entre elas: a hora não diz qual foi a última */
    static final long PERTO = 3 * 60_000L;
    private static final Pattern ITEM = Pattern.compile("(ps2|switch|snes|n64|wiiu|gamecube|wii)/[A-Za-z0-9 ._-]{1,60}/[A-Za-z0-9 ._()-]{1,90}");
    private static final Pattern CHAVE = Pattern.compile("\\d{13}-[0-9a-f]{12}-[0-9a-z]{4,12}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static final long MAX_ARQUIVO = 2L << 30;
    private static final int MAX_TEXTO = 8 << 20;

    private final File raiz;
    /** item → chave → registro, como a pasta estava na última leitura; null: ainda não lida */
    private Map<String, Map<String, Registro>> tudo;
    private Map<String, String[]> mortos;   // item TAB chave → os que ele continuava

    public Historico(File raiz) { this.raiz = raiz; }
    public File raiz() { return raiz; }

    /** O aparelho em que o app está: o nome que a pessoa lê e um código que não muda */
    public static final class Aparelho {
        public final String nome, id; /** Se dá para confiar na hora dele: null quando não se sabe */ public final Boolean certo; /** Minutos a mais que UTC */ public final Integer fuso;
        public Aparelho(String nome, String id) { this(nome, id, null, null); }
        public Aparelho(String nome, String id, Boolean certo, Integer fuso) {
            this.certo = certo; this.fuso = fuso;
            this.nome = limpo(nome);
            this.id = id.toLowerCase(Locale.ROOT).replaceAll("[^0-9a-z]", "");
            if (this.id.length() < 4 || this.id.length() > 12) throw new IllegalArgumentException("código do aparelho: " + id);
        }
    }

    public static final class Arquivo {
        public final String caminho, sha; public final long tamanho, hora;
        Arquivo(String caminho, String sha, long tamanho, long hora) { this.caminho = caminho; this.sha = sha; this.tamanho = tamanho; this.hora = hora; }
    }

    /** Um save gerado. gravado e visto em UTC: a hora em que o jogo gravou e a hora em que o app guardou */
    public static final class Registro {
        public final String item, chave, conteudo, nome, /** O usuário do Switch, quando não é o primeiro */ quem, aparelho, aparelhoId, versao, origem, pai;
        /** Os outros que este também continua: a pessoa escolheu entre eles */ public final List<String> tambem;
        /** A hora de quem gravou é confiável; null: não se sabe */ public final Boolean certo; public final Integer fuso;
        private File onde;   // o arquivo dele nesta pasta
        public final long gravado, visto, jogado;
        public final List<Arquivo> arquivos;
        Registro(String item, String conteudo, String nome, String quem, Aparelho a, String versao, String origem, String pai, List<String> tambem, long gravado, long visto, long jogado, List<Arquivo> arquivos) {
            this.tambem = tambem; this.certo = a.certo; this.fuso = a.fuso;
            this.item = item; this.conteudo = conteudo; this.nome = limpo(nome); this.quem = limpo(quem); this.aparelho = a.nome; this.aparelhoId = a.id; this.versao = limpo(versao);
            this.origem = origem; this.pai = pai; this.gravado = gravado; this.visto = visto; this.jogado = jogado; this.arquivos = arquivos;
            this.chave = String.format(Locale.ROOT, "%013d-%s-%s", gravado, conteudo.substring(0, 12), a.id);
        }
        public String console() { return item.substring(0, item.indexOf('/')); }
        public String jogo() { return item.split("/")[1]; }
        public String parte() { return item.split("/")[2]; }
        public long tamanho() { long n = 0; for (Arquivo f : arquivos) n += f.tamanho; return n; }

        String texto() {
            StringBuilder s = new StringBuilder(MARCA).append('\n');
            linha(s, "item", item); linha(s, "conteudo", conteudo); linha(s, "nome", nome); linha(s, "quem", quem); linha(s, "aparelho", aparelho); linha(s, "aparelho-id", aparelhoId);
            linha(s, "versao", versao); linha(s, "origem", origem); linha(s, "pai", pai == null ? "" : pai);
            for (String t : tambem) linha(s, "tambem", t);
            if (certo != null) linha(s, "relogio", certo ? "certo" : "incerto");
            if (fuso != null) linha(s, "fuso", String.valueOf(fuso));
            linha(s, "gravado", String.valueOf(gravado)); linha(s, "visto", String.valueOf(visto)); linha(s, "jogado", String.valueOf(jogado));
            for (Arquivo f : arquivos) s.append("arquivo\t").append(f.sha).append('\t').append(f.tamanho).append('\t').append(f.hora).append('\t').append(f.caminho).append('\n');
            String soma = sha(s.toString().getBytes(StandardCharsets.UTF_8));
            return s.append("soma\t").append(soma).append('\n').toString();
        }

        static Registro de(String t) throws IOException {
            int i = t.lastIndexOf("soma\t");
            if (!t.startsWith(MARCA + "\n") || i < 0 || !t.substring(i + 5).trim().equals(sha(t.substring(0, i).getBytes(StandardCharsets.UTF_8)))) throw new IOException("registro estragado");
            Map<String, String> m = new HashMap<>();
            List<Arquivo> fs = new ArrayList<>();
            List<String> tambem = new ArrayList<>();
            Set<String> nomes = new HashSet<>();
            try {
                for (String l : t.substring(0, i).split("\n")) {
                    String[] p = l.split("\t", -1);
                    if (p[0].equals("arquivo")) {
                        if (p.length != 5 || !SHA.matcher(p[1]).matches()) throw new IOException("registro estragado");
                        Arquivo f = new Arquivo(caminho(p[4]), p[1], Long.parseLong(p[2]), Long.parseLong(p[3]));
                        if (f.tamanho < 0 || f.tamanho > MAX_ARQUIVO || !nomes.add(f.caminho)) throw new IOException("registro estragado");
                        fs.add(f);
                    } else if (p.length == 2 && p[0].equals("tambem")) { if (CHAVE.matcher(p[1]).matches()) tambem.add(p[1]); }
                    else if (p.length == 2) m.put(p[0], p[1]);
                }
                String item = item(m.get("item")), pai = m.get("pai");
                if (pai != null && (pai.isEmpty() || !CHAVE.matcher(pai).matches())) pai = null;
                if (fs.isEmpty() || !conteudo(fs).equals(m.get("conteudo"))) throw new IOException("registro estragado");
                return new Registro(item, m.get("conteudo"), m.get("nome"), m.get("quem"), new Aparelho(m.get("aparelho"), m.get("aparelho-id"), m.get("relogio") == null ? null : m.get("relogio").equals("certo"), m.get("fuso") == null ? null : Integer.valueOf(m.get("fuso"))), m.get("versao"), m.get("origem"), pai, tambem,
                        Long.parseLong(m.get("gravado")), Long.parseLong(m.get("visto")), Long.parseLong(m.get("jogado")), fs);
            } catch (RuntimeException e) { throw new IOException("registro estragado", e); }
        }
        private static void linha(StringBuilder s, String k, String v) { s.append(k).append('\t').append(v == null ? "" : v).append('\n'); }
    }

    private static String limpo(String s) { return s == null ? "" : s.replaceAll("[\\t\\r\\n\\x00]", " ").trim(); }

    /** "ps2/SLUS-12345/cartao", "switch/0100…/principal" */
    public static String item(String s) throws IOException {
        if (s == null || !ITEM.matcher(s).matches() || s.contains("..")) throw new IOException("jogo sem código válido: " + s);
        return s;
    }

    /** Um caminho relativo que fica dentro da pasta de destino */
    static String caminho(String s) throws IOException {
        if (s.isEmpty() || s.indexOf('\\') >= 0 || s.indexOf('\0') >= 0 || s.startsWith("/") || s.matches("^[A-Za-z]:.*")) throw new IOException("caminho fora da pasta do save: " + s);
        for (String p : s.split("/", -1)) if (p.isEmpty() || p.equals(".") || p.equals("..")) throw new IOException("caminho fora da pasta do save: " + s);
        return s;
    }

    /** O que identifica um conteúdo: os caminhos e o que há em cada arquivo, sem as horas */
    private static String conteudo(Collection<Arquivo> fs) {
        TreeMap<String, Arquivo> o = new TreeMap<>();
        for (Arquivo f : fs) o.put(f.caminho, f);
        StringBuilder s = new StringBuilder();
        for (Arquivo f : o.values()) s.append(f.caminho).append('\0').append(f.sha).append('\n');
        return sha(s.toString().getBytes(StandardCharsets.UTF_8));
    }

    static String sha(byte[] b) { return hex(novo().digest(b)); }
    private static MessageDigest novo() { try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
    private static String hex(byte[] b) { StringBuilder s = new StringBuilder(64); for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16)); return s.toString(); }

    // ---- Onde fica ----

    private static String console(String item) { String c = item.substring(0, item.indexOf('/')); try { return Pastas.Console.valueOf(c.toUpperCase(Locale.ROOT)).pasta; } catch (IllegalArgumentException e) { return c; } }
    private static String doJogo(String item) { return item.substring(0, item.lastIndexOf('/') + 1); }

    /** A pasta do jogo: a que já guarda um save dele, com o nome que tiver, ou uma nova com o nome do jogo, o console e o código */
    private File pasta(Registro r) {
        String jogo = doJogo(r.item);
        File melhor = null;
        for (Map.Entry<String, Map<String, Registro>> e : tudo().entrySet()) if (e.getKey().startsWith(jogo)) for (Registro x : e.getValue().values()) {
            File d = x.onde.getParentFile();
            if (!d.equals(raiz) && d.isDirectory() && (melhor == null || melhor(d, melhor))) melhor = d;
        }
        if (melhor != null) return melhor;
        String fim = " (" + console(r.item) + ") [" + r.jogo() + "]", n = nome(r.jogo().equals("Cartao comum") ? "Cartões para vários jogos" : r.nome.isEmpty() ? r.jogo() : r.nome, 70);
        File[] l = raiz.listFiles((d, x) -> x.endsWith(fim) && !x.startsWith("."));
        if (l != null && l.length > 0) { java.util.Arrays.sort(l); return l[0]; }
        return new File(raiz, n + fim);
    }

    /** Uma pasta que ficou só com o código, porque o save foi guardado antes de o app saber o nome do jogo: "SCUS-97481 (PS2) [SCUS-97481]" */
    private static final Pattern SO_CODIGO = Pattern.compile("(.+)( \\([^()]+\\) \\[\\1\\])");
    /** De duas pastas do mesmo jogo fica a que tem o nome dele, e depois a primeira em ordem de nome: a mesma escolha em todos os aparelhos */
    private static boolean melhor(File a, File b) {
        boolean x = SO_CODIGO.matcher(a.getName()).matches(), y = SO_CODIGO.matcher(b.getName()).matches();
        return x != y ? y : a.getPath().compareTo(b.getPath()) < 0;
    }

    /** Dá o nome do jogo às pastas que ficaram só com o código. O que já existe com esse nome não é tocado: arruma junta as duas */
    public synchronized int nomeia(java.util.function.Function<String, String> nomes) {
        int n = 0;
        File[] l = raiz.listFiles();
        if (l != null) for (File d : l) {
            Matcher m = SO_CODIGO.matcher(d.getName());
            if (!m.matches() || !d.isDirectory()) continue;
            String s = nomes.apply(m.group(1));
            if (s == null || s.isEmpty() || s.equals(m.group(1))) continue;
            File para = new File(raiz, nome(s, 70) + m.group(2));
            if (!para.exists() && d.renameTo(para)) n++;
        }
        if (n > 0) rele();
        return n;
    }

    /** Um nome que qualquer cartão aceita */
    private static String nome(String s, int max) {
        String n = s.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", " ").replaceAll("\\s+", " ").trim();
        while (n.getBytes(StandardCharsets.UTF_8).length > max) n = n.substring(0, n.offsetByCodePoints(n.length(), -1)).trim();
        while (n.startsWith(".")) n = n.substring(1).trim();
        return n.isEmpty() ? "Jogo" : n;
    }

    /** O dia e a hora no aparelho que gravou, o que é, o aparelho, e o que faz o nome ser só dele */
    static String nomeDoSave(Registro r) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH'h'mm'm'ss", Locale.ROOT);
        if (r.fuso != null) f.setTimeZone(new java.util.SimpleTimeZone(r.fuso * 60_000, "save"));
        String p = r.parte(), q = p.equals("cartao") ? "cartão" : p.startsWith("estado") ? "ponto" + (p.matches(".*\\.\\d+\\.?.*") ? " " + p.replaceAll(".*\\.(\\d+).*", "$1") : "") : r.quem.isEmpty() ? "save" : "save de " + nome(r.quem, 30);
        return f.format(new Date(r.gravado)) + ", " + q + ", " + nome(r.aparelho.isEmpty() ? "aparelho" : r.aparelho, 40).replace(",", " ") + " (" + r.conteudo.substring(0, 12) + " " + r.aparelhoId + ")" + FIM;
    }

    private static void dir(File d) throws IOException { if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d); }

    private static void grava(File f, byte[] b) throws IOException {
        dir(f.getParentFile());
        File t = new File(f.getParentFile(), "." + f.getName() + ".parte");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(b); o.getFD().sync(); }
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** O conteúdo de um arquivo, comprimido, numa pasta de passagem. Devolve o SHA-256 dele */
    private static String poe(File f, File em) throws IOException {
        File t = File.createTempFile("objeto", ".parte", em);
        MessageDigest h = novo();
        try (InputStream in = new FileInputStream(f); FileOutputStream o = new FileOutputStream(t); GZIPOutputStream z = new GZIPOutputStream(o, 1 << 16)) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) { h.update(b, 0, n); z.write(b, 0, n); }
        }
        String s = hex(h.digest());
        Files.move(t.toPath(), new File(em, s).toPath(), StandardCopyOption.REPLACE_EXISTING);
        return s;
    }

    /** De onde sai o conteúdo comprimido de cada arquivo */
    private interface Objetos { InputStream abre(String sha) throws IOException; }

    private File passagem() throws IOException { dir(raiz); File t = File.createTempFile(".passagem", "", raiz); Files.delete(t.toPath()); dir(t); return t; }
    private static void apagaPasta(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) apagaPasta(f); d.delete(); }

    /** Um save vira um arquivo da pasta do jogo: escrito ao lado, lido de volta e conferido antes de ganhar o nome */
    private void entraNaPasta(Registro r, Objetos o) throws IOException {
        File d = pasta(r);
        dir(d);
        String n = nomeDoSave(r);
        File alvo = new File(d, n), t = new File(d, "." + r.chave + ".parte");
        for (int i = 2; alvo.exists(); i++) alvo = new File(d, n.substring(0, n.length() - FIM.length()) + " " + i + FIM);
        try {
            arquivo(t, java.util.Collections.singletonList(r), r.gravado, new Aparelho(r.aparelho, r.aparelhoId), null, o);
            Files.move(t.toPath(), alvo.toPath());
        } finally { t.delete(); }
        r.onde = alvo;
        tudo().computeIfAbsent(r.item, k -> new HashMap<>()).put(r.chave, r);
    }

    /** Lê um objeto comprimido até o fim: IOException se não for o que diz ser */
    private static void confere(InputStream gz, String sha, long tamanho, OutputStream para) throws IOException {
        MessageDigest h = novo();
        long total = 0, max = tamanho >= 0 ? tamanho : MAX_ARQUIVO;
        byte[] b = new byte[1 << 16];
        InputStream in = new GZIPInputStream(gz, 1 << 16);
        for (int n; (n = in.read(b)) > 0; ) {
            if ((total += n) > max) throw new IOException("um save está maior do que devia");
            h.update(b, 0, n);
            if (para != null) para.write(b, 0, n);
        }
        if (tamanho >= 0 && total != tamanho || !hex(h.digest()).equals(sha)) throw new IOException("um save está estragado");
    }

    // ---- Ler ----

    private static String le(File f) throws IOException { if (f.length() > MAX_TEXTO) throw new IOException(f.getName() + " grande demais"); return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    /** Lidos uma vez: abrir de novo cada arquivo a cada olhada seria lento num cartão */
    private static final Map<String, Object[]> LIDOS = new ConcurrentHashMap<>();
    private static Registro um(File f) {
        long t = f.length(), h = f.lastModified();
        Object[] l = LIDOS.get(f.getPath());
        if (l != null && (Long) l[0] == t && (Long) l[1] == h) return (Registro) l[2];
        Registro r = null;
        try (Fonte x = new Fonte(f)) { Entrada e = new Entrada(x); if (e.registros.size() == 1) r = e.registros.get(0); } catch (IOException | RuntimeException e) { /* pela metade ou estragado: não vale, e fica no lugar */ }
        LIDOS.put(f.getPath(), new Object[] {t, h, r});
        return r;
    }

    private void anda(File d, int fundo, List<File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        java.util.Arrays.sort(l);
        for (File f : l) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (n.contains(FIM) && f.isFile()) out.add(f);
            else if (fundo > 0 && f.isDirectory() && !(d.equals(raiz) && (n.equals(REGISTROS) || n.equals(OBJETOS)))) anda(f, fundo - 1, out);
        }
    }

    /** Lê a pasta de novo: alguém pode ter copiado saves para ela. O que vale é o que está dentro de cada arquivo, em qualquer pasta */
    public synchronized void rele() {
        Map<String, Map<String, Registro>> m = new HashMap<>();
        Map<String, String[]> x = new HashMap<>();
        String[] a = new File(raiz, MORTOS).list();
        if (a != null) for (String n : a) {
            String[] p = n.split("~");
            if (n.startsWith(".") || p.length != 4 || !ITEM.matcher(p[0] + "/" + p[1] + "/" + p[2]).matches() || !CHAVE.matcher(p[3].replaceFirst("\\.txt$", "")).matches()) continue;
            String de = "";
            try { de = le(new File(raiz, MORTOS + "/" + n)).trim(); } catch (IOException e) { /* o nome basta */ }
            List<String> pais = new ArrayList<>();
            for (String q : de.split("\\s+")) if (CHAVE.matcher(q).matches()) pais.add(q);
            x.put(p[0] + "/" + p[1] + "/" + p[2] + "\t" + p[3].replaceFirst("\\.txt$", ""), pais.toArray(new String[0]));
        }
        List<File> fs = new ArrayList<>();
        anda(raiz, 4, fs);
        for (File f : fs) {
            Registro r = um(f);
            if (r == null || x.containsKey(r.item + "\t" + r.chave)) continue;
            Map<String, Registro> i = m.computeIfAbsent(r.item, k -> new HashMap<>());
            if (!i.containsKey(r.chave)) { r.onde = f; i.put(r.chave, r); }
        }
        tudo = m; mortos = x;
    }
    private Map<String, Map<String, Registro>> tudo() { if (tudo == null) rele(); return tudo; }
    private Map<String, String[]> mortos() { if (tudo == null) rele(); return mortos; }

    /** Os arquivos da pasta que não dão um save: chegaram pela metade ou estragados. Ficam no lugar, sem valer */
    public synchronized List<File> semValor() { List<File> fs = new ArrayList<>(), out = new ArrayList<>(); anda(raiz, 4, fs); for (File f : fs) if (um(f) == null) out.add(f); return out; }

    public synchronized List<String> itens() { return new ArrayList<>(new TreeSet<>(tudo().keySet())); }

    /** Os saves de um item, do mais novo para o mais velho */
    public synchronized List<Registro> lista(String item) {
        Map<String, Registro> m = tudo().get(item);
        List<Registro> out = m == null ? new ArrayList<>() : new ArrayList<>(m.values());
        out.sort((a, b) -> b.chave.compareTo(a.chave));
        return out;
    }

    public synchronized Registro acha(String item, String chave) { if (chave != null) for (Registro r : lista(item)) if (r.chave.equals(chave)) return r; return null; }

    /** O jogo está com este save, mas o arquivo dele não está mais na pasta, ou não abre, sem a pessoa ter apagado */
    public synchronized boolean sumiu(String item, String chave) { return acha(item, chave) == null && !morto(item, chave); }

    /** De cada save para os que ele continuou, passando também pelos que a pessoa apagou */
    private Map<String, List<String>> pais(String item, List<Registro> l) {
        Map<String, List<String>> m = new HashMap<>();
        for (Map.Entry<String, String[]> x : mortos().entrySet()) if (x.getKey().startsWith(item + "\t")) m.put(x.getKey().substring(item.length() + 1), java.util.Arrays.asList(x.getValue()));
        for (Registro r : l) { List<String> p = new ArrayList<>(r.tambem); if (r.pai != null) p.add(r.pai); m.put(r.chave, p); }
        return m;
    }

    /** O save e tudo o que veio antes dele */
    private static Set<String> historia(Map<String, List<String>> pais, String chave) {
        Set<String> visto = new HashSet<>();
        java.util.ArrayDeque<String> f = new java.util.ArrayDeque<>();
        f.add(chave);
        while (!f.isEmpty()) { String k = f.poll(); if (visto.add(k)) f.addAll(pais.getOrDefault(k, java.util.Collections.emptyList())); }
        return visto;
    }

    /** Os que ninguém continuou, do gravado por último ao mais velho. Mais de um: os aparelhos seguiram separados */
    private static List<Registro> pontas(List<Registro> l, Map<String, List<String>> pais) {
        Set<String> continuados = new HashSet<>();
        for (Registro r : l) if (!continuados.contains(r.chave)) for (String p : pais.getOrDefault(r.chave, java.util.Collections.emptyList())) if (!p.equals(r.chave)) continuados.addAll(historia(pais, p));
        List<Registro> out = new ArrayList<>();
        for (Registro r : l) if (!continuados.contains(r.chave)) out.add(r);
        if (out.isEmpty()) out.addAll(l);
        out.sort((a, b) -> Long.compare(b.gravado, a.gravado));
        return out;
    }

    /** O save que vale: entre os que ninguém continuou, o gravado por último */
    public synchronized Registro vale(String item) { List<Registro> l = lista(item), p = pontas(l, pais(item, l)); return p.isEmpty() ? null : p.get(0); }

    /** Um save cujo conteúdo não confere não serve para entrar num jogo. Conferido uma vez por arquivo */
    private static final Map<String, String> CONFERIDOS = new ConcurrentHashMap<>();
    private boolean inteiro(Registro r) {
        String k = r.onde.length() + ":" + r.onde.lastModified(), v = CONFERIDOS.get(r.onde.getPath());
        if (v != null && v.substring(1).equals(k)) return v.charAt(0) == '+';
        boolean bom;
        try (Fonte f = new Fonte(r.onde)) { for (Arquivo x : r.arquivos) try (InputStream in = f.objeto(x.sha)) { confere(in, x.sha, x.tamanho, null); } bom = true; } catch (IOException | RuntimeException e) { bom = false; }
        CONFERIDOS.put(r.onde.getPath(), (bom ? "+" : "-") + k);
        return bom;
    }

    /**
     * Quando dois aparelhos seguiram separados e a hora não basta para dizer qual save é o último: os que estão na disputa, um por aparelho, o de hora mais nova na frente.
     * Vazio quando dá para saber. agora: a hora deste aparelho. A pessoa escolhe, e nenhum sai da lista
     */
    public synchronized List<Registro> duvida(String item, long agora) {
        List<Registro> l = lista(item), p = pontas(l, pais(item, l)), out = new ArrayList<>();
        p.removeIf(r -> !inteiro(r));
        if (p.size() < 2) return out;
        Registro v = p.get(0);
        Set<String> aparelhos = new HashSet<>(), conteudos = new HashSet<>();
        boolean quer = false;
        for (Registro r : p) {
            if (!conteudos.add(r.conteudo) || !aparelhos.add(r.aparelhoId)) continue;   // no mesmo aparelho o relógio é um só
            if (r != v && (Boolean.FALSE.equals(v.certo) || Boolean.FALSE.equals(r.certo) || v.gravado - r.gravado < PERTO || v.gravado > agora + PERTO)) quer = true;
            out.add(r);
        }
        if (!quer) out.clear();
        return out;
    }

    /**
     * O que deve entrar no jogo deste aparelho; null quando ele já está com o que vale. aqui: o registro com que o jogo daqui está (guarda acabou de dizer);
     * vazio: o jogo não tem save agora. Um save que a pessoa apagou no jogo não volta sozinho: só um mais novo que ele
     */
    public synchronized Registro entra(String item, String aqui, boolean vazio) {
        List<Registro> l = lista(item);
        Map<String, List<String>> pais = pais(item, l);
        List<Registro> p = pontas(l, pais);
        // um arquivo estragado não tira a vez do que veio antes dele
        while (!p.isEmpty() && !inteiro(p.get(0))) { l.remove(p.get(0)); p = pontas(l, pais); }
        if (p.isEmpty()) return null;
        Registro v = p.get(0);
        if (v.chave.equals(aqui) && !vazio) return null;
        if (aqui == null) return v;
        if (historia(pais, aqui).contains(v.chave)) return null;
        Registro a = null;
        for (Registro r : l) if (r.chave.equals(aqui)) a = r;
        return !vazio && a != null && a.conteudo.equals(v.conteudo) ? null : v;
    }

    /** O save com que o jogo está (aqui) veio depois deste, na mesma linha */
    public synchronized boolean continua(String item, String aqui, String chave) { return aqui != null && historia(pais(item, lista(item)), aqui).contains(chave); }

    /**
     * Até o 0.1.24, trocar a pasta de saves de um cartão ausente pelo que havia no aparelho punha um save velho na frente do mais novo, como se o jogo tivesse gravado. O
     * sinal: o save de agora continua outro deste mesmo aparelho, mas os arquivos dele são mais velhos do que os dele. Devolve o que ficou para trás, ou null
     */
    public synchronized Registro cobriu(String item, String aqui) {
        Registro a = acha(item, aqui), p = a == null ? null : acha(item, a.pai);
        return p != null && "jogo".equals(a.origem) && a.aparelhoId.equals(p.aparelhoId) && hora(a) > 0 && hora(a) + PERTO < hora(p) && inteiro(p) ? p : null;
    }
    private static long hora(Registro r) { long h = 0; for (Arquivo f : r.arquivos) h = Math.max(h, f.hora); return h; }

    /** Soma os saves de outra pasta Saves aos daqui, sem mexer nela. Um arquivo que não abre fica de fora e não para os outros. Devolve quantos vieram */
    public synchronized int somaDe(File outra) {
        List<File> l = new ArrayList<>();
        int n = 0;
        anda(outra, 4, l);
        for (File f : l) { Registro r = um(f); if (r != null && acha(r.item, r.chave) == null) try { n += junta(f).size(); } catch (IOException e) { /* estragado, ou o cartão saiu no meio */ } }
        return n;
    }

    // ---- Guardar ----

    /**
     * Guarda o save de agora. arquivos: caminho dentro do save → arquivo. Devolve o registro com que o jogo está: um novo, ou o anterior quando nada mudou desde
     * ele. O save é só lido; se ele mudar no meio, nada é guardado
     */
    public synchronized Registro guarda(String item, String nome, String quem, Map<String, File> arquivos, String pai, Aparelho a, long jogado, String versao, String origem, long agora) throws IOException {
        item(item);
        if (arquivos.isEmpty()) return null;
        long soma = 0, hora = 0;
        for (File f : arquivos.values()) soma += f.length();
        dir(raiz);
        if (raiz.getUsableSpace() < soma + (32L << 20)) throw new IOException("falta espaço para guardar o save de " + nome);
        List<Arquivo> fs = new ArrayList<>();
        File t = passagem();
        try {
            for (Map.Entry<String, File> e : new TreeMap<>(arquivos).entrySet()) {
                File f = e.getValue();
                long n = f.length(), h = f.lastModified();
                String s = poe(f, t);
                if (f.length() != n || f.lastModified() != h) throw new IOException("o save de " + nome + " mudou enquanto era guardado");
                fs.add(new Arquivo(caminho(e.getKey()), s, n, h));
                hora = Math.max(hora, h);
            }
            String c = conteudo(fs);
            // um save guardado de novo por outro caminho (o app reinstalado): é o mesmo registro
            if (pai == null) for (Registro x : lista(item)) if (x.conteudo.equals(c)) return x;
            Registro antes = acha(item, pai);
            if (antes != null && antes.conteudo.equals(c)) return antes;
            boolean certa = pai != null && CHAVE.matcher(pai).matches();
            // a pessoa apagou este save da lista, mas o jogo ainda está com ele: não volta para a lista
            if (antes == null && certa && pai.substring(14, 26).equals(c.substring(0, 12)) && morto(item, pai)) return null;
            // o arquivo do anterior sumiu ou se estragou numa cópia: a ligação com ele continua valendo
            String anterior = antes != null ? antes.chave : certa ? pai : null;
            // o relógio do cartão pode mentir: nunca no futuro, e nunca antes do save que este continua
            long quando = "jogo".equals(origem) && hora > 1_577_836_800_000L ? Math.min(hora, agora) : agora, antesDe = antes != null ? antes.gravado : anterior != null ? Long.parseLong(anterior.substring(0, 13)) : 0;
            if (quando <= antesDe) quando = Math.max(agora, antesDe + 1);
            Registro r = new Registro(item, c, nome, quem, a, versao, origem, anterior, java.util.Collections.emptyList(), quando, agora, jogado, fs);
            entraNaPasta(r, s -> new FileInputStream(new File(t, s)));
            return r;
        } finally { apagaPasta(t); }
    }

    /** Escolher um save da lista: ele vira o mais novo e continua todos os outros, sem tirar nenhum do lugar */
    public synchronized Registro volta(Registro r, String aqui, Aparelho a, long agora) throws IOException {
        if (!inteiro(r)) throw new IOException("um save está estragado");
        List<Registro> l = lista(r.item), p = pontas(l, pais(r.item, l));
        long quando = agora;
        List<String> tambem = new ArrayList<>();
        for (Registro x : p) { quando = Math.max(quando, x.gravado + 1); if (x != p.get(0)) tambem.add(x.chave); }
        Registro n = new Registro(r.item, r.conteudo, r.nome, r.quem, a, r.versao, "restaurado", !p.isEmpty() ? p.get(0).chave : aqui, tambem, quando, agora, r.jogado, r.arquivos);
        try (Fonte f = new Fonte(r.onde)) { entraNaPasta(n, f::objeto); }
        return n;
    }

    /** Os arquivos de um save numa pasta vazia, conferidos, com as horas de quando foram gravados */
    public void extrai(Registro r, File destino) throws IOException {
        String base = destino.getCanonicalPath() + File.separator;
        try (Fonte x = new Fonte(r.onde)) {
            for (Arquivo f : r.arquivos) {
                File d = new File(destino, f.caminho);
                if (!d.getCanonicalPath().startsWith(base)) throw new IOException("caminho fora da pasta do save: " + f.caminho);
                dir(d.getParentFile());
                try (InputStream in = x.objeto(f.sha); FileOutputStream o = new FileOutputStream(d)) { confere(in, f.sha, f.tamanho, o); o.getFD().sync(); }
                if (f.hora > 0) d.setLastModified(f.hora);
            }
        }
    }

    /** Só quando a pessoa pede. Os que vieram depois dele continuam ligados ao que veio antes */
    public synchronized void apaga(Registro r) throws IOException {
        List<String> p = new ArrayList<>(r.tambem);
        if (r.pai != null) p.add(r.pai);
        mata(r.item, r.chave, p);
        arruma();
    }

    /** Para a nuvem, que leva um arquivo por save. O arquivo de um save, se ele está inteiro */
    synchronized File arquivo(Registro r) { return r.onde != null && r.onde.isFile() && inteiro(r) ? r.onde : null; }
    /** "item TAB chave" de cada save que a pessoa apagou, com os que ele continuava */
    synchronized Map<String, String[]> apagadosPorNome() { return new HashMap<>(mortos()); }
    /** Outro aparelho dela apagou este save */
    synchronized boolean apagado(String item, String chave, List<String> pais) throws IOException {
        if (!ITEM.matcher(item).matches() || !CHAVE.matcher(chave).matches() || morto(item, chave)) return false;
        List<String> p = new ArrayList<>();
        for (String x : pais) if (CHAVE.matcher(x).matches()) p.add(x);
        mata(item, chave, p);
        return true;
    }
    static boolean serve(String item, String chave) { return ITEM.matcher(item).matches() && CHAVE.matcher(chave).matches(); }

    private boolean morto(String item, String chave) { return mortos().containsKey(item + "\t" + chave); }
    private void mata(String item, String chave, List<String> pais) throws IOException {
        grava(new File(raiz, MORTOS + "/" + item.replace('/', '~') + "~" + chave + ".txt"), (String.join("\n", pais) + "\n").getBytes(StandardCharsets.UTF_8));
        mortos().put(item + "\t" + chave, pais.toArray(new String[0]));
    }
    /** "item TAB chave TAB pais", como vai no savesforja */
    private Set<String> apagados() { Set<String> s = new TreeSet<>(); for (Map.Entry<String, String[]> x : mortos().entrySet()) s.add(x.getKey() + "\t" + String.join(" ", x.getValue())); return s; }
    private static boolean apagado(String l) { String[] p = l.split("\t", -1); return p.length == 3 && ITEM.matcher(p[0]).matches() && CHAVE.matcher(p[1]).matches(); }

    /**
     * Põe a pasta em ordem depois de uma cópia: o que a pessoa apagou sai do disco, e um jogo com duas pastas (cada aparelho deu um nome) fica com uma, a mesma nos dois.
     * Passa um arquivo de cada vez, pelo nome, e nunca por cima de outro
     */
    public synchronized void arruma() {
        rele();
        List<File> fs = new ArrayList<>();
        anda(raiz, 4, fs);
        Map<String, File> pastas = new LinkedHashMap<>();
        for (File f : fs) {
            Registro r = um(f);
            if (r == null) continue;
            if (morto(r.item, r.chave)) { if (f.delete()) LIDOS.remove(f.getPath()); continue; }
            File d = f.getParentFile();
            if (d.getParentFile().equals(raiz)) pastas.merge(doJogo(r.item), d, (a, b) -> melhor(b, a) ? b : a);
        }
        for (File f : fs) {
            Registro r = um(f);
            File d = r == null ? null : pastas.get(doJogo(r.item));
            if (r == null || !f.isFile() || d != null && d.equals(f.getParentFile())) continue;
            if (d == null) { r.onde = f; d = pasta(r); if (!d.isDirectory() && !d.mkdirs()) continue; pastas.put(doJogo(r.item), d); if (d.equals(f.getParentFile())) continue; }
            File n = new File(d, f.getName()), de = f.getParentFile();
            if (n.exists()) { Registro o = um(n); if (o == null || !o.chave.equals(r.chave) || !(comOnde(o, n) && inteiro(o))) continue; f.delete(); }
            else f.renameTo(n);
            if (!de.equals(raiz)) { String[] resta = de.list(); if (resta != null && resta.length == 0) de.delete(); }
        }
        rele();
    }
    private static boolean comOnde(Registro r, File f) { r.onde = f; return true; }

    /**
     * A pasta como o app guardava até o 0.1.8 (registros e objetos separados), daqui ou copiada de um aparelho que ainda não atualizou: cada save vira um arquivo do jogo
     * dele, e o que havia vai inteiro para a pasta copia. Se o app fechar no meio, a próxima vez continua. Devolve quantos saves vieram
     */
    public synchronized int converte(File copia) throws IOException {
        File rs = new File(raiz, REGISTROS), os = new File(raiz, OBJETOS), ap = new File(raiz, APAGADOS);
        if (!rs.isDirectory() && !os.isDirectory() && !ap.isFile()) return 0;
        if (ap.isFile()) for (String x : le(ap).split("\n")) if (apagado(x)) { String[] p = x.split("\t", -1); if (!morto(p[0], p[1])) mata(p[0], p[1], p[2].isEmpty() ? java.util.Collections.emptyList() : java.util.Arrays.asList(p[2].split(" "))); }
        int n = 0;
        File[] ds = rs.listFiles(File::isDirectory);
        if (ds != null) for (File d : ds) {
            File[] l = d.listFiles((x, y) -> y.endsWith(".txt") && !y.startsWith("."));
            if (l != null) for (File f : l) {
                Registro r;
                try { r = Registro.de(le(f)); for (Arquivo x : r.arquivos) try (InputStream in = new FileInputStream(objeto(os, x.sha))) { confere(in, x.sha, x.tamanho, null); } }
                catch (IOException | RuntimeException e) { continue; }   // estragado: fica só na cópia
                if (morto(r.item, r.chave) || acha(r.item, r.chave) != null) continue;
                long soma = 0;
                for (Arquivo x : r.arquivos) soma += objeto(os, x.sha).length();
                if (raiz.getUsableSpace() < soma + (32L << 20)) throw new IOException("falta espaço para passar os saves para a pasta nova");
                entraNaPasta(r, s -> new FileInputStream(objeto(os, s)));
                n++;
            }
        }
        for (File f : new File[] {ap, rs, os}) if (f.exists()) soma(f, new File(copia, f.getName()));
        return n;
    }
    private static File objeto(File os, String sha) { return new File(os, sha.substring(0, 2) + "/" + sha); }
    /** Muda de lugar, no mesmo cartão, juntando com o que já houver lá sem trocar nada */
    private static void soma(File de, File para) throws IOException {
        dir(para.getParentFile());
        if (!para.exists()) { if (!de.renameTo(para)) throw new IOException("não consegui guardar a cópia dos saves antigos"); return; }
        if (de.isDirectory()) { File[] l = de.listFiles(); if (l != null) for (File f : l) soma(f, new File(para, f.getName())); de.delete(); return; }
        if (SyncPs2.iguais(de, para)) { de.delete(); return; }
        for (int i = 2; ; i++) { File n = new File(para.getParentFile(), i + " " + para.getName()); if (!n.exists()) { if (!de.renameTo(n)) throw new IOException("não consegui guardar a cópia dos saves antigos"); return; } }
    }

    public long espaco() { return soma(raiz); }
    private static long soma(File d) { File[] l = d.listFiles(); long n = 0; if (l != null) for (File f : l) n += f.isDirectory() ? soma(f) : f.length(); return n; }

    // ---- O arquivo savesforja-*.zip ----

    /** savesforja-2026-12-28_14-47.zip, na hora do aparelho */
    public static String nomeDoArquivo(Date d) { return PREFIXO + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT).format(d) + ".zip"; }

    /** Quais saves vão no arquivo */
    public interface Vai { boolean vai(Registro r, boolean ultimo); }

    /**
     * Escreve o arquivo inteiro e o lê de novo antes de lhe dar o nome. O que já está comprimido entra como está. Devolve quantos saves foram
     */
    public synchronized int escreve(File zip, Aparelho a, long agora, Vai vai) throws IOException {
        List<Registro> rs = new ArrayList<>();
        for (String i : itens()) { List<Registro> l = lista(i); Registro v = vale(i); for (Registro r : l) if ((vai == null || vai.vai(r, v != null && r.chave.equals(v.chave))) && inteiro(r)) rs.add(r); }
        if (rs.isEmpty()) throw new IOException("ainda não há nenhum save para guardar");
        Map<String, File> de = new HashMap<>();
        for (Registro r : rs) for (Arquivo f : r.arquivos) de.putIfAbsent(f.sha, r.onde);
        File d = zip.getAbsoluteFile().getParentFile(), t = new File(d, "." + zip.getName() + ".parte");
        dir(d);
        try {
            arquivo(t, rs, agora, a, apagados(), s -> {
                Fonte f = new Fonte(de.get(s));
                InputStream in = f.objeto(s);
                return new java.io.FilterInputStream(in) { @Override public void close() throws IOException { super.close(); f.close(); } };
            });
            Files.move(t.toPath(), zip.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { t.delete(); }
        return rs.size();
    }

    /** Um .zip com saves inteiros e a lista do que tem dentro, lido de novo e conferido */
    private static void arquivo(File t, List<Registro> rs, long agora, Aparelho a, Set<String> apagados, Objetos de) throws IOException {
        TreeSet<String> os = new TreeSet<>();
        for (Registro r : rs) for (Arquivo f : r.arquivos) os.add(f.sha);
        String ap = apagados == null ? null : String.join("\n", apagados) + "\n";
        StringBuilder s = new StringBuilder(MARCA).append('\n').append("criado\t").append(agora).append('\n').append("aparelho\t").append(a.nome).append('\n').append("aparelho-id\t").append(a.id).append('\n');
        for (Registro r : rs) s.append("r\t").append(r.item).append('\t').append(r.chave).append('\t').append(sha(r.texto().getBytes(StandardCharsets.UTF_8))).append('\n');
        for (String o : os) s.append("o\t").append(o).append('\n');
        if (ap != null) s.append("a\t").append(sha(ap.getBytes(StandardCharsets.UTF_8))).append('\n');
        String soma = sha(s.toString().getBytes(StandardCharsets.UTF_8));
        s.append("soma\t").append(soma).append('\n');
        try (FileOutputStream fo = new FileOutputStream(t); ZipOutputStream z = new ZipOutputStream(fo)) {
            poe(z, INDICE, s.toString().getBytes(StandardCharsets.UTF_8));
            if (ap != null) poe(z, APAGADOS, ap.getBytes(StandardCharsets.UTF_8));
            for (Registro r : rs) poe(z, REGISTROS + "/" + r.item.replace('/', '~') + "/" + r.chave + ".txt", r.texto().getBytes(StandardCharsets.UTF_8));
            z.setLevel(0);
            byte[] b = new byte[1 << 16];
            for (String o : os) { z.putNextEntry(new ZipEntry(OBJETOS + "/" + o.substring(0, 2) + "/" + o)); try (InputStream in = de.abre(o)) { for (int n; (n = in.read(b)) > 0; ) z.write(b, 0, n); } z.closeEntry(); }
            z.finish();
            fo.getFD().sync();
        }
        try (Fonte f = new Fonte(t)) { new Entrada(f).objetos(f, null, null); }
    }
    private static void poe(ZipOutputStream z, String n, byte[] b) throws IOException { z.putNextEntry(new ZipEntry(n)); z.write(b); z.closeEntry(); }

    /** Um arquivo de saves, em .zip ou já descompactado. As entradas podem estar dentro de uma pasta, como alguns gerenciadores de arquivos fazem */
    private static final class Fonte implements Closeable {
        private final ZipFile zip; private final File dir; private final String antes;
        Fonte(File f) throws IOException {
            if (f.isDirectory()) { zip = null; dir = f; antes = ""; if (!new File(f, INDICE).isFile()) throw new Outro(); return; }
            dir = null;
            try { zip = new ZipFile(f); } catch (IOException e) { throw new IOException("o arquivo está incompleto ou estragado", e); }
            String a = null;
            for (java.util.Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName();
                if (n.equals(INDICE)) { a = ""; break; }
                if (n.endsWith("/" + INDICE) && n.indexOf('/') == n.lastIndexOf('/')) a = n.substring(0, n.length() - INDICE.length());
            }
            if (a == null) { zip.close(); throw new Outro(); }
            antes = a;
        }
        InputStream abre(String n) throws IOException {
            if (dir != null) { File f = new File(dir, n); if (!f.isFile()) throw new IOException("falta uma parte do arquivo"); return new FileInputStream(f); }
            ZipEntry e = zip.getEntry(antes + n);
            if (e == null) throw new IOException("falta uma parte do arquivo");
            return zip.getInputStream(e);
        }
        InputStream objeto(String sha) throws IOException { return abre(OBJETOS + "/" + sha.substring(0, 2) + "/" + sha); }
        byte[] texto(String n) throws IOException {
            try (InputStream in = abre(n)) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[1 << 14];
                for (int k; (k = in.read(b)) > 0; ) { o.write(b, 0, k); if (o.size() > MAX_TEXTO) throw new IOException("o arquivo está estragado"); }
                return o.toByteArray();
            }
        }
        @Override public void close() throws IOException { if (zip != null) zip.close(); }
    }

    /** Não é um arquivo de saves do Forja */
    public static final class Outro extends IOException { Outro() { super("este arquivo não é um arquivo de saves do Forja"); } }

    /** A lista e os registros de um arquivo, conferidos; objetos() confere o resto */
    private static final class Entrada {
        final List<Registro> registros = new ArrayList<>(); final Set<String> apagados = new TreeSet<>(); final Map<String, Long> quer = new HashMap<>();
        Entrada(Fonte f) throws IOException {
            String t = new String(f.texto(INDICE), StandardCharsets.UTF_8);
            if (!t.startsWith("savesforja\t")) throw new Outro();
            if (!t.startsWith(MARCA + "\n")) throw new IOException("o arquivo foi feito por uma versão mais nova do Forja. Atualize o app neste aparelho");
            int i = t.lastIndexOf("soma\t");
            if (i < 0 || !t.substring(i + 5).trim().equals(sha(t.substring(0, i).getBytes(StandardCharsets.UTF_8)))) throw new IOException("o arquivo está estragado");
            Set<String> tem = new HashSet<>();
            for (String l : t.substring(0, i).split("\n")) {
                String[] p = l.split("\t", -1);
                if (p[0].equals("o") && p.length == 2 && SHA.matcher(p[1]).matches()) tem.add(p[1]);
                else if (p[0].equals("r") && p.length == 4) {
                    if (!CHAVE.matcher(p[2]).matches()) throw new IOException("o arquivo está estragado");
                    byte[] b = f.texto(REGISTROS + "/" + item(p[1]).replace('/', '~') + "/" + p[2] + ".txt");
                    if (!sha(b).equals(p[3])) throw new IOException("o arquivo está estragado");
                    Registro r = Registro.de(new String(b, StandardCharsets.UTF_8));
                    if (!r.item.equals(p[1]) || !r.chave.equals(p[2])) throw new IOException("o arquivo está estragado");
                    registros.add(r);
                    for (Arquivo x : r.arquivos) quer.put(x.sha, x.tamanho);
                } else if (p[0].equals("a") && p.length == 2) {
                    byte[] b = f.texto(APAGADOS);
                    if (!sha(b).equals(p[1])) throw new IOException("o arquivo está estragado");
                    for (String x : new String(b, StandardCharsets.UTF_8).split("\n")) if (apagado(x)) apagados.add(x);
                }
            }
            if (!tem.containsAll(quer.keySet())) throw new IOException("falta uma parte do arquivo");
        }
        /** Confere os objetos, todos ou só os de sao; com uma pasta, deixa lá uma cópia comprimida de cada um, com o nome do conteúdo */
        void objetos(Fonte f, Set<String> so, File em) throws IOException {
            try {
                for (Map.Entry<String, Long> q : quer.entrySet()) {
                    if (so != null && !so.contains(q.getKey())) continue;
                    if (em == null) { try (InputStream in = f.objeto(q.getKey())) { confere(in, q.getKey(), q.getValue(), null); } continue; }
                    File o = new File(em, q.getKey());
                    try (InputStream in = f.objeto(q.getKey())) { Files.copy(in, o.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    try (InputStream in = new FileInputStream(o)) { confere(in, q.getKey(), q.getValue(), null); }
                }
            } catch (RuntimeException e) { throw new IOException("o arquivo está estragado", e); }
        }
    }

    /** Soma os saves de um arquivo aos daqui. Tudo é conferido antes; um arquivo estragado ou de outra origem não muda nada. Devolve os registros novos */
    public synchronized List<Registro> junta(File arquivo) throws IOException {
        File t = null;
        try (Fonte f = new Fonte(arquivo)) {
            Entrada e = new Entrada(f);
            Set<String> mortos = new HashSet<>(mortos().keySet());
            for (String x : e.apagados) { String[] p = x.split("\t", -1); mortos.add(p[0] + "\t" + p[1]); }
            List<Registro> novos = new ArrayList<>();
            Set<String> usa = new HashSet<>();
            for (Registro r : e.registros) if (!mortos.contains(r.item + "\t" + r.chave) && acha(r.item, r.chave) == null) { novos.add(r); for (Arquivo x : r.arquivos) usa.add(x.sha); }
            if (!novos.isEmpty()) {
                File tt = t = passagem();
                e.objetos(f, usa, tt);
                for (Registro r : novos) entraNaPasta(r, s -> new FileInputStream(new File(tt, s)));
            }
            // o que a pessoa apagou no outro aparelho sai daqui também: foi ela que mandou
            boolean saiu = false;
            for (String x : e.apagados) { String[] p = x.split("\t", -1); if (!morto(p[0], p[1])) { mata(p[0], p[1], p[2].isEmpty() ? java.util.Collections.emptyList() : java.util.Arrays.asList(p[2].split(" "))); saiu = true; } }
            if (saiu) arruma();
            return novos;
        } finally { if (t != null) apagaPasta(t); }
    }

    /** Se há aqui algum save, ou algo apagado, que falta num arquivo: o de um terceiro aparelho pode ter sido escrito por cima do nosso */
    public synchronized boolean falta(File arquivo, Vai vai) throws IOException {
        Set<String> tem = new HashSet<>(), ap;
        try (Fonte f = new Fonte(arquivo)) { Entrada e = new Entrada(f); for (Registro r : e.registros) tem.add(r.item + "\t" + r.chave); ap = e.apagados; }
        Set<String> la = new HashSet<>();
        for (String x : ap) la.add(x.substring(0, x.lastIndexOf('\t')));
        for (String x : mortos().keySet()) if (!la.contains(x)) return true;
        for (String i : itens()) { Registro v = vale(i); for (Registro r : lista(i)) if (vai.vai(r, v != null && r.chave.equals(v.chave)) && !tem.contains(i + "\t" + r.chave) && inteiro(r)) return true; }
        return false;
    }

    /** Se um arquivo ou pasta parece ser de saves do Forja, pelo que tem dentro; o nome não importa */
    public static boolean parece(File f) {
        try (Fonte x = new Fonte(f)) { return new String(x.texto(INDICE), StandardCharsets.UTF_8).startsWith("savesforja\t"); } catch (IOException | RuntimeException e) { return false; }
    }

    private static final Pattern NOME = Pattern.compile("(?i)savesforja.*\\.zip");
    /** Os arquivos de saves de uma pasta, também descompactados e com "(1)" no nome, do mais velho para o mais novo */
    public static List<File> procura(File d) {
        List<File> out = new ArrayList<>();
        File[] l = d.listFiles();
        if (l != null) for (File f : l) {
            Matcher m = NOME.matcher(f.getName());
            if (f.isFile() && !f.getName().startsWith(".") && m.matches() && parece(f) || f.isDirectory() && f.getName().toLowerCase(Locale.ROOT).startsWith("savesforja") && new File(f, INDICE).isFile()) out.add(f);
        }
        out.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        return out;
    }
}
