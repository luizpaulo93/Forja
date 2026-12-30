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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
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
 *   registros/&lt;console~jogo~parte&gt;/&lt;quando&gt;-&lt;conteúdo&gt;-&lt;aparelho&gt;.txt   um por save gerado: de onde veio, quando, em que aparelho e que arquivos tem
 *   objetos/ab/&lt;sha-256&gt;                                             o conteúdo de cada arquivo, comprimido, uma vez só
 *   apagados.txt                                                        o que a pessoa mandou apagar, para não voltar de um arquivo antigo
 * </pre>
 * Nada aqui é trocado nem apagado pelo app: um save novo é um registro a mais, e juntar o arquivo de outro aparelho é somar os registros dele. Cada registro
 * aponta para o anterior no mesmo aparelho (pai), e é isso que decide primeiro qual save continua qual; só entre dois que seguiram separados vale a hora.
 * O arquivo savesforja-*.zip é esta mesma pasta com uma lista do que tem dentro, e cada parte é conferida antes de entrar.
 */
public final class Historico {
    public static final String INDICE = "savesforja.txt", PREFIXO = "savesforja-";
    private static final String MARCA = "savesforja\t1", REGISTROS = "registros", OBJETOS = "objetos", APAGADOS = "apagados.txt";
    private static final Pattern ITEM = Pattern.compile("(ps2|switch|snes|n64|wiiu|gamecube|wii|psp|vita)/[A-Za-z0-9 ._-]{1,60}/[A-Za-z0-9 ._()-]{1,90}");
    private static final Pattern CHAVE = Pattern.compile("\\d{13}-[0-9a-f]{12}-[0-9a-z]{4,12}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static final long MAX_ARQUIVO = 2L << 30;
    private static final int MAX_TEXTO = 8 << 20;

    private final File raiz;

    public Historico(File raiz) { this.raiz = raiz; }
    public File raiz() { return raiz; }

    /** O aparelho em que o app está: o nome que a pessoa lê e um código que não muda */
    public static final class Aparelho {
        public final String nome, id;
        public Aparelho(String nome, String id) {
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
        public final long gravado, visto, jogado;
        public final List<Arquivo> arquivos;
        Registro(String item, String conteudo, String nome, String quem, Aparelho a, String versao, String origem, String pai, long gravado, long visto, long jogado, List<Arquivo> arquivos) {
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
            Set<String> nomes = new HashSet<>();
            try {
                for (String l : t.substring(0, i).split("\n")) {
                    String[] p = l.split("\t", -1);
                    if (p[0].equals("arquivo")) {
                        if (p.length != 5 || !SHA.matcher(p[1]).matches()) throw new IOException("registro estragado");
                        Arquivo f = new Arquivo(caminho(p[4]), p[1], Long.parseLong(p[2]), Long.parseLong(p[3]));
                        if (f.tamanho < 0 || f.tamanho > MAX_ARQUIVO || !nomes.add(f.caminho)) throw new IOException("registro estragado");
                        fs.add(f);
                    } else if (p.length == 2) m.put(p[0], p[1]);
                }
                String item = item(m.get("item")), pai = m.get("pai");
                if (pai != null && (pai.isEmpty() || !CHAVE.matcher(pai).matches())) pai = null;
                if (fs.isEmpty() || !conteudo(fs).equals(m.get("conteudo"))) throw new IOException("registro estragado");
                return new Registro(item, m.get("conteudo"), m.get("nome"), m.get("quem"), new Aparelho(m.get("aparelho"), m.get("aparelho-id")), m.get("versao"), m.get("origem"), pai,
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

    private File registros() { return new File(raiz, REGISTROS); }
    private File pasta(String item) { return new File(registros(), item.replace('/', '~')); }
    private File objeto(String sha) { return new File(raiz, OBJETOS + "/" + sha.substring(0, 2) + "/" + sha); }

    private static void dir(File d) throws IOException { if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d); }

    private static void grava(File f, byte[] b) throws IOException {
        dir(f.getParentFile());
        File t = new File(f.getParentFile(), "." + f.getName() + ".parte");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(b); o.getFD().sync(); }
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** O conteúdo de um arquivo entra em objetos, conferido depois de escrito. Devolve o SHA-256 dele */
    private String poe(File f) throws IOException {
        dir(raiz);
        File t = File.createTempFile(".objeto", ".parte", raiz);
        try {
            MessageDigest h = novo();
            try (InputStream in = new FileInputStream(f); FileOutputStream o = new FileOutputStream(t); GZIPOutputStream z = new GZIPOutputStream(o, 1 << 16)) {
                byte[] b = new byte[1 << 16];
                for (int n; (n = in.read(b)) > 0; ) { h.update(b, 0, n); z.write(b, 0, n); }
                z.finish();
                o.getFD().sync();
            }
            String s = hex(h.digest());
            File alvo = objeto(s);
            if (alvo.isFile() && alvo.length() == t.length()) return s;
            try (InputStream in = new FileInputStream(t)) { confere(in, s, -1, null); }
            dir(alvo.getParentFile());
            Files.move(t.toPath(), alvo.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return s;
        } finally { t.delete(); }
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

    public synchronized List<String> itens() {
        List<String> out = new ArrayList<>();
        String[] l = registros().list();
        if (l != null) for (String n : new TreeSet<>(java.util.Arrays.asList(l))) { String i = n.replace('~', '/'); if (ITEM.matcher(i).matches()) out.add(i); }
        return out;
    }

    /** Os saves de um item, do mais novo para o mais velho; um registro estragado fica de fora e continua no lugar */
    public synchronized List<Registro> lista(String item) {
        List<Registro> out = new ArrayList<>();
        File[] l = pasta(item).listFiles((d, n) -> n.endsWith(".txt") && !n.startsWith("."));
        if (l != null) for (File f : l) try {
            Registro r = Registro.de(le(f));
            if (r.item.equals(item) && f.getName().equals(r.chave + ".txt")) out.add(r);
        } catch (IOException e) { /* fica de fora */ }
        out.sort((a, b) -> b.chave.compareTo(a.chave));
        return out;
    }

    public synchronized Registro acha(String item, String chave) { if (chave != null) for (Registro r : lista(item)) if (r.chave.equals(chave)) return r; return null; }

    /** De cada save para o que ele continuou, passando também pelos que a pessoa apagou */
    private Map<String, String> pais(String item, List<Registro> l) {
        Map<String, String> m = new HashMap<>();
        try { for (String x : apagados()) { String[] p = x.split("\t", -1); if (p[0].equals(item) && !p[2].isEmpty()) m.put(p[1], p[2]); } } catch (IOException e) { /* sem eles a hora decide */ }
        for (Registro r : l) if (r.pai != null) m.put(r.chave, r.pai);
        return m;
    }

    /** Se a é b ou está na história de b */
    private static boolean veioAntes(Map<String, String> pais, String a, String b) {
        Set<String> visto = new HashSet<>();
        for (String k = b; k != null && visto.add(k); k = pais.get(k)) if (k.equals(a)) return true;
        return false;
    }

    /** O save que vale: entre os que ninguém continuou, o gravado por último */
    public synchronized Registro vale(String item) { List<Registro> l = lista(item); return vale(l, pais(item, l)); }
    private static Registro vale(List<Registro> l, Map<String, String> pais) {
        Set<String> continuados = new HashSet<>();
        for (Registro r : l) for (String k = pais.get(r.chave); k != null && !k.equals(r.chave) && continuados.add(k); ) k = pais.get(k);
        Registro melhor = null;
        for (Registro r : l) if (!continuados.contains(r.chave) && (melhor == null || r.gravado > melhor.gravado)) melhor = r;
        return melhor != null ? melhor : l.isEmpty() ? null : l.get(0);
    }

    /**
     * O que deve entrar no jogo deste aparelho; null quando ele já está com o que vale. aqui: o registro com que o jogo daqui está (guarda acabou de dizer);
     * vazio: o jogo não tem save agora. Um save que a pessoa apagou no jogo não volta sozinho: só um mais novo que ele
     */
    public synchronized Registro entra(String item, String aqui, boolean vazio) {
        List<Registro> l = lista(item);
        Map<String, String> pais = pais(item, l);
        Registro v = vale(l, pais);
        if (v == null || v.chave.equals(aqui) && !vazio) return null;
        if (aqui == null) return v;
        if (veioAntes(pais, v.chave, aqui)) return null;
        Registro a = null;
        for (Registro r : l) if (r.chave.equals(aqui)) a = r;
        return !vazio && a != null && a.conteudo.equals(v.conteudo) ? null : v;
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
        for (Map.Entry<String, File> e : new TreeMap<>(arquivos).entrySet()) {
            File f = e.getValue();
            long t = f.length(), h = f.lastModified();
            String s = poe(f);
            if (f.length() != t || f.lastModified() != h) throw new IOException("o save de " + nome + " mudou enquanto era guardado");
            fs.add(new Arquivo(caminho(e.getKey()), s, t, h));
            hora = Math.max(hora, h);
        }
        String c = conteudo(fs);
        // um save guardado de novo por outro caminho (o app reinstalado): é o mesmo registro
        if (pai == null) for (Registro x : lista(item)) if (x.conteudo.equals(c)) return x;
        Registro antes = acha(item, pai);
        if (antes != null && antes.conteudo.equals(c)) return antes;
        // a pessoa apagou este save da lista, mas o jogo ainda está com ele: não volta para a lista
        if (antes == null && pai != null && CHAVE.matcher(pai).matches() && pai.substring(14, 26).equals(c.substring(0, 12)) && morto(item, pai)) return null;
        // o relógio do cartão pode mentir: nunca no futuro, e nunca antes do save que este continua
        long quando = "jogo".equals(origem) && hora > 1_577_836_800_000L ? Math.min(hora, agora) : agora;
        if (antes != null && quando <= antes.gravado) quando = Math.max(agora, antes.gravado + 1);
        Registro r = new Registro(item, c, nome, quem, a, versao, origem, antes == null ? null : antes.chave, quando, agora, jogado, fs);
        grava(new File(pasta(item), r.chave + ".txt"), r.texto().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    /** Escolher um save antigo: ele vira o mais novo, sem tirar nenhum do lugar */
    public synchronized Registro volta(Registro r, String aqui, Aparelho a, long agora) throws IOException {
        for (Arquivo f : r.arquivos) try (InputStream in = new FileInputStream(objeto(f.sha))) { confere(in, f.sha, f.tamanho, null); }
        Registro v = vale(r.item);
        long quando = Math.max(agora, v == null ? 0 : v.gravado + 1);
        Registro n = new Registro(r.item, r.conteudo, r.nome, r.quem, a, r.versao, "restaurado", v != null ? v.chave : aqui, quando, agora, r.jogado, r.arquivos);
        grava(new File(pasta(r.item), n.chave + ".txt"), n.texto().getBytes(StandardCharsets.UTF_8));
        return n;
    }

    /** Os arquivos de um save numa pasta vazia, conferidos, com as horas de quando foram gravados */
    public void extrai(Registro r, File destino) throws IOException {
        String base = destino.getCanonicalPath() + File.separator;
        for (Arquivo f : r.arquivos) {
            File d = new File(destino, f.caminho);
            if (!d.getCanonicalPath().startsWith(base)) throw new IOException("caminho fora da pasta do save: " + f.caminho);
            dir(d.getParentFile());
            try (InputStream in = new FileInputStream(objeto(f.sha)); FileOutputStream o = new FileOutputStream(d)) { confere(in, f.sha, f.tamanho, o); o.getFD().sync(); }
            if (f.hora > 0) d.setLastModified(f.hora);
        }
    }

    /** Só quando a pessoa pede. Os que vieram depois dele continuam ligados ao que veio antes, e o conteúdo sai do disco quando nenhum outro save o usa */
    public synchronized void apaga(Registro r) throws IOException {
        Set<String> a = apagados();
        a.add(r.item + "\t" + r.chave + "\t" + (r.pai == null ? "" : r.pai));
        gravaApagados(a);
        Files.deleteIfExists(new File(pasta(r.item), r.chave + ".txt").toPath());
        varre();
    }

    private boolean morto(String item, String chave) throws IOException { for (String x : apagados()) if (x.startsWith(item + "\t" + chave + "\t")) return true; return false; }
    private Set<String> apagados() throws IOException {
        Set<String> s = new TreeSet<>();
        File f = new File(raiz, APAGADOS);
        if (f.isFile()) for (String l : le(f).split("\n")) if (apagado(l)) s.add(l);
        return s;
    }
    private static boolean apagado(String l) { String[] p = l.split("\t", -1); return p.length == 3 && ITEM.matcher(p[0]).matches() && CHAVE.matcher(p[1]).matches(); }
    private void gravaApagados(Set<String> s) throws IOException { grava(new File(raiz, APAGADOS), (String.join("\n", s) + "\n").getBytes(StandardCharsets.UTF_8)); }

    /** Os objetos que nenhum registro usa. Com um registro que não dá para ler, nada sai */
    private void varre() throws IOException {
        Set<String> usa = new HashSet<>();
        for (String i : itens()) {
            File[] l = pasta(i).listFiles((d, n) -> n.endsWith(".txt") && !n.startsWith("."));
            if (l != null) for (File f : l) { try { for (Arquivo x : Registro.de(le(f)).arquivos) usa.add(x.sha); } catch (IOException e) { return; } }
        }
        File[] ds = new File(raiz, OBJETOS).listFiles(File::isDirectory);
        if (ds != null) for (File d : ds) { File[] fs = d.listFiles(); if (fs != null) for (File f : fs) if (!usa.contains(f.getName())) Files.deleteIfExists(f.toPath()); }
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
        for (String i : itens()) { List<Registro> l = lista(i); Registro v = vale(l, pais(i, l)); for (Registro r : l) if (vai == null || vai.vai(r, v != null && r.chave.equals(v.chave))) rs.add(r); }
        if (rs.isEmpty()) throw new IOException("ainda não há nenhum save para guardar");
        TreeSet<String> os = new TreeSet<>();
        for (Registro r : rs) for (Arquivo f : r.arquivos) os.add(f.sha);
        String ap = String.join("\n", apagados()) + "\n";
        StringBuilder s = new StringBuilder(MARCA).append('\n').append("criado\t").append(agora).append('\n').append("aparelho\t").append(a.nome).append('\n').append("aparelho-id\t").append(a.id).append('\n');
        for (Registro r : rs) s.append("r\t").append(r.item).append('\t').append(r.chave).append('\t').append(sha(r.texto().getBytes(StandardCharsets.UTF_8))).append('\n');
        for (String o : os) s.append("o\t").append(o).append('\n');
        s.append("a\t").append(sha(ap.getBytes(StandardCharsets.UTF_8))).append('\n');
        String soma = sha(s.toString().getBytes(StandardCharsets.UTF_8));
        s.append("soma\t").append(soma).append('\n');
        File d = zip.getAbsoluteFile().getParentFile();
        dir(d);
        File t = new File(d, "." + zip.getName() + ".parte");
        try {
            try (FileOutputStream fo = new FileOutputStream(t); ZipOutputStream z = new ZipOutputStream(fo)) {
                poe(z, INDICE, s.toString().getBytes(StandardCharsets.UTF_8));
                poe(z, APAGADOS, ap.getBytes(StandardCharsets.UTF_8));
                for (Registro r : rs) poe(z, REGISTROS + "/" + r.item.replace('/', '~') + "/" + r.chave + ".txt", r.texto().getBytes(StandardCharsets.UTF_8));
                z.setLevel(0);
                for (String o : os) { z.putNextEntry(new ZipEntry(OBJETOS + "/" + o.substring(0, 2) + "/" + o)); Files.copy(objeto(o).toPath(), z); z.closeEntry(); }
                z.finish();
                fo.getFD().sync();
            }
            try (Fonte f = new Fonte(t)) { new Entrada(f, null); }
            Files.move(t.toPath(), zip.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { t.delete(); }
        return rs.size();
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

    /** Um arquivo lido e conferido por inteiro; os objetos que faltam aqui já ficam ao lado, com nome provisório, antes de qualquer registro entrar */
    private static final class Entrada {
        final List<Registro> registros = new ArrayList<>(); final Set<String> apagados = new TreeSet<>(); final Map<String, File> objetos = new HashMap<>();
        Entrada(Fonte f, Historico para) throws IOException {
            String t = new String(f.texto(INDICE), StandardCharsets.UTF_8);
            if (!t.startsWith("savesforja\t")) throw new Outro();
            if (!t.startsWith(MARCA + "\n")) throw new IOException("o arquivo foi feito por uma versão mais nova do Forja. Atualize o app neste aparelho");
            int i = t.lastIndexOf("soma\t");
            if (i < 0 || !t.substring(i + 5).trim().equals(sha(t.substring(0, i).getBytes(StandardCharsets.UTF_8)))) throw new IOException("o arquivo está estragado");
            Set<String> tem = new HashSet<>();
            Map<String, Long> quer = new HashMap<>();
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
            try {
                for (Map.Entry<String, Long> q : quer.entrySet()) {
                    if (para != null && para.objeto(q.getKey()).isFile()) continue;
                    String n = OBJETOS + "/" + q.getKey().substring(0, 2) + "/" + q.getKey();
                    if (para == null) { try (InputStream in = f.abre(n)) { confere(in, q.getKey(), q.getValue(), null); } continue; }
                    dir(para.raiz);
                    File o = File.createTempFile(".entrada", ".parte", para.raiz);
                    objetos.put(q.getKey(), o);
                    try (InputStream in = f.abre(n)) { Files.copy(in, o.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    try (InputStream in = new FileInputStream(o)) { confere(in, q.getKey(), q.getValue(), null); }
                }
            } catch (IOException | RuntimeException e) { limpa(); throw e instanceof IOException ? (IOException) e : new IOException("o arquivo está estragado", e); }
        }
        void limpa() { for (File o : objetos.values()) o.delete(); }
    }

    /** Soma os saves de um arquivo aos daqui. Tudo é conferido antes; um arquivo estragado ou de outra origem não muda nada. Devolve os registros novos */
    public List<Registro> junta(File arquivo) throws IOException {
        Entrada e;
        try (Fonte f = new Fonte(arquivo)) { e = new Entrada(f, this); }
        synchronized (this) {
            try {
                Set<String> fora = apagados();
                int antes = fora.size();
                for (String x : e.apagados) fora.add(x);
                Set<String> mortos = new HashSet<>();
                for (String x : fora) { String[] p = x.split("\t", -1); mortos.add(p[0] + "\t" + p[1]); }
                List<Registro> novos = new ArrayList<>();
                for (Registro r : e.registros) if (!mortos.contains(r.item + "\t" + r.chave) && !new File(pasta(r.item), r.chave + ".txt").isFile()) novos.add(r);
                Set<String> usa = new HashSet<>();
                for (Registro r : novos) for (Arquivo f : r.arquivos) usa.add(f.sha);
                for (Map.Entry<String, File> o : e.objetos.entrySet()) if (usa.contains(o.getKey()) && !objeto(o.getKey()).isFile()) {
                    dir(objeto(o.getKey()).getParentFile());
                    Files.move(o.getValue().toPath(), objeto(o.getKey()).toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                for (Registro r : novos) grava(new File(pasta(r.item), r.chave + ".txt"), r.texto().getBytes(StandardCharsets.UTF_8));
                // o que a pessoa apagou no outro aparelho sai daqui também: foi ela que mandou
                if (fora.size() != antes) {
                    gravaApagados(fora);
                    for (String x : e.apagados) { String[] p = x.split("\t", -1); Files.deleteIfExists(new File(pasta(p[0]), p[1] + ".txt").toPath()); }
                }
                return novos;
            } finally { e.limpa(); }
        }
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
