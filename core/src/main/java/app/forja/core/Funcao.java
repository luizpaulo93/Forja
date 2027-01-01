// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Uma função a mais, que a pessoa põe em Forja/Adicionar funções num ZIP. O ZIP traz código que roda dentro do app, e por isso só vale o que foi assinado com a mesma chave do
 * próprio Forja: nada dele é aberto, copiado ou rodado antes dessa conferência.
 *
 * <pre>
 * forja.txt      o que é, e o tamanho e o SHA-256 de cada arquivo, uma linha cada
 * forja.sig      a assinatura de forja.txt
 * o resto        só o que está na lista
 * </pre>
 * Java puro, para os testes o conferirem no computador.
 */
public final class Funcao {
    public static final String LISTA = "forja.txt", ASSINATURA = "forja.sig", CODIGO = "classes.dex";
    /** O que o app sabe conversar com uma função. Muda quando a conversa muda */
    public static final int CONTRATO = 1;
    private static final int LISTA_MAX = 1 << 20, ARQUIVOS_MAX = 4000;
    private static final long TAMANHO_MAX = 2L << 30;

    public enum Porque {
        QUEBRADO("O ZIP está incompleto ou não é um ZIP. Copie o arquivo de novo."),
        SEM_ASSINATURA("O ZIP não tem a assinatura do Forja, e por isso não foi usado."),
        OUTRA_CHAVE("O ZIP foi assinado por outra pessoa, ou alguém mexeu nele. O Forja só usa o que tem a assinatura dele."),
        MEXIDO("Um arquivo de dentro do ZIP não é o que foi assinado, e por isso ele não foi usado."),
        PROIBIDO("O ZIP traz chaves, firmware ou jogos dentro. Esses arquivos são seus e ficam em Sistema e em Jogos, nunca aqui."),
        SEM_LICENCA("O ZIP não traz a licença e o caminho para o código-fonte, que precisam ir junto."),
        NOVO_DEMAIS("Esta função é de uma versão mais nova do Forja. Atualize o app e volte aqui."),
        OUTRO_APARELHO("Esta função não foi feita para o processador deste aparelho."),
        SEM_ESPACO("Não há espaço livre para abrir a função. Libere espaço e volte aqui.");
        public final String texto;
        Porque(String t) { texto = t; }
    }
    public static final class Recusa extends IOException {
        public final Porque porque;
        Recusa(Porque p, String detalhe) { super(p + ": " + detalhe); porque = p; }
    }

    public final String nome, versao, classe, abi;
    public final File pasta;
    /** O resumo da lista: duas funções com o mesmo são a mesma */
    public final String marca;
    private final Map<String, String[]> arquivos;   // nome: tamanho e SHA-256

    private Funcao(Map<String, String> c, Map<String, String[]> arquivos, String marca, File pasta) {
        nome = c.getOrDefault("nome", ""); versao = c.getOrDefault("versao", ""); classe = c.getOrDefault("classe", ""); abi = c.getOrDefault("abi", "");
        this.arquivos = arquivos; this.marca = marca; this.pasta = pasta;
    }

    /** "emulador.zip", também com o "(1)" que o navegador põe quando baixa de novo */
    public static boolean meuNome(String n) { return n.toLowerCase(Locale.ROOT).matches("emulador[ _-]*(\\(\\d{1,2}\\)|\\d{1,2})?\\.zip"); }

    /** Traz a lista e a assinatura de uma função, seja qual for o nome do arquivo. Se a assinatura vale, quem diz é {@link #nossa} */
    public static boolean parece(File zip) {
        try (ZipFile z = abre(zip)) { return z.getEntry(LISTA) != null && z.getEntry(ASSINATURA) != null; } catch (IOException | RuntimeException e) { return false; }
    }
    /** De vários arquivos, o ZIP que é a função: o mais novo dos que trazem a lista, e sem nenhum, o mais novo com o nome de costume, para dizer o que ele tem de errado. null: nenhum */
    public static File escolhe(File[] l) {
        if (l == null) return null;
        File[] z = java.util.Arrays.stream(l).filter(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")).toArray(File[]::new);
        java.util.Arrays.sort(z, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (int i = 0; i < Math.min(z.length, 40); i++) if (parece(z[i])) return z[i];
        for (File f : z) if (meuNome(f.getName())) return f;
        return null;
    }

    /** Confere o ZIP inteiro e o abre em destino/marca. O que já estava aberto e confere é usado como está */
    public static Funcao instala(File zip, File destino, PublicKey chave, String... abis) throws IOException {
        try (ZipFile z = abre(zip)) {
            ZipEntry l = z.getEntry(LISTA), a = z.getEntry(ASSINATURA);
            if (l == null || a == null) throw new Recusa(Porque.SEM_ASSINATURA, "sem " + (l == null ? LISTA : ASSINATURA));
            byte[] lista = le(z, l, LISTA_MAX), assinatura = le(z, a, 4096);
            if (!assinada(lista, assinatura, chave)) throw new Recusa(Porque.OUTRA_CHAVE, "a assinatura não confere");
            String marca = hexa(resumo().digest(lista)).substring(0, 24);
            File fica = new File(destino, marca);
            Funcao f = deLista(lista, marca, fica);
            f.confereLista(abis);
            long tudo = 0; int n = 0;
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                if (x.isDirectory() || x.getName().equals(LISTA) || x.getName().equals(ASSINATURA)) continue;
                if (!f.arquivos.containsKey(x.getName())) throw new Recusa(Porque.MEXIDO, "fora da lista: " + x.getName());
                n++;
            }
            if (n != f.arquivos.size()) throw new Recusa(Porque.MEXIDO, "faltam arquivos da lista");
            for (String[] v : f.arquivos.values()) tudo += Long.parseLong(v[0]);
            if (f.inteira()) return f;
            apaga(fica);
            if (!destino.isDirectory() && !destino.mkdirs() && !destino.isDirectory() || destino.getUsableSpace() < tudo + (64 << 20)) throw new Recusa(Porque.SEM_ESPACO, tudo + " bytes");
            File novo = new File(destino, marca + ".novo");
            apaga(novo);
            boolean bom = false;
            try {
                for (Map.Entry<String, String[]> e : f.arquivos.entrySet()) {
                    File d = new File(novo, e.getKey()), p = d.getParentFile();
                    if (!p.isDirectory() && !p.mkdirs()) throw new IOException("não consegui criar " + p);
                    copia(z, z.getEntry(e.getKey()), d, Long.parseLong(e.getValue()[0]), e.getValue()[1]);
                    d.setReadOnly();   // o Android só carrega código que ninguém pode mudar depois
                }
                Files.write(new File(novo, LISTA).toPath(), lista); Files.write(new File(novo, ASSINATURA).toPath(), assinatura);
                if (!novo.renameTo(fica)) throw new IOException("não consegui guardar a função");
                bom = true;
            } finally { if (!bom) apaga(novo); }
            return f;
        } catch (ZipException e) { throw new Recusa(Porque.QUEBRADO, String.valueOf(e.getMessage())); }
        catch (IllegalArgumentException e) { throw new Recusa(Porque.QUEBRADO, String.valueOf(e.getMessage())); }   // nomes que não são texto
    }

    /** Só a assinatura, sem abrir o resto: um arquivo de outra coisa, com o mesmo nome, não é tocado */
    public static boolean nossa(File zip, PublicKey chave) {
        try (ZipFile z = abre(zip)) {
            ZipEntry l = z.getEntry(LISTA), a = z.getEntry(ASSINATURA);
            return l != null && a != null && assinada(le(z, l, LISTA_MAX), le(z, a, 4096), chave);
        } catch (IOException | RuntimeException e) { return false; }
    }

    /** A que já foi aberta aqui, conferida de novo da assinatura a cada arquivo. null quando não há, ou quando algo dela mudou */
    public static Funcao guardada(File pasta, PublicKey chave, String... abis) {
        try {
            File l = new File(pasta, LISTA), a = new File(pasta, ASSINATURA);
            if (!l.isFile() || !a.isFile() || l.length() > LISTA_MAX || a.length() > 4096) return null;
            byte[] lista = Files.readAllBytes(l.toPath());
            if (!assinada(lista, Files.readAllBytes(a.toPath()), chave)) return null;
            Funcao f = deLista(lista, pasta.getName(), pasta);
            f.confereLista(abis);
            return f.inteira() ? f : null;
        } catch (IOException | RuntimeException e) { return null; }
    }

    /** O texto da licença e do código-fonte, para a pessoa ler no app */
    public String licenca() {
        StringBuilder s = new StringBuilder();
        for (String n : new String[] {"CODIGO-FONTE.txt", "LICENCA.txt"}) try { s.append(new String(Files.readAllBytes(new File(pasta, n).toPath()), StandardCharsets.UTF_8).trim()).append("\n\n"); } catch (IOException e) { /* conferida ao abrir */ }
        return s.toString().trim();
    }

    public static void apaga(File f) throws IOException {
        if (Files.isSymbolicLink(f.toPath())) { Files.delete(f.toPath()); return; }
        File[] l = f.listFiles();
        if (l != null) for (File x : l) apaga(x);
        Files.deleteIfExists(f.toPath());
    }

    // ---- As partes ----

    private static ZipFile abre(File zip) throws IOException {
        try { return new ZipFile(zip, StandardCharsets.UTF_8); } catch (ZipException | IllegalArgumentException e) { throw new Recusa(Porque.QUEBRADO, String.valueOf(e.getMessage())); }
    }

    private static boolean assinada(byte[] lista, byte[] assinatura, PublicKey chave) {
        try {
            Signature s = Signature.getInstance(chave.getAlgorithm().equals("RSA") ? "SHA256withRSA" : "SHA256withECDSA");
            s.initVerify(chave); s.update(lista);
            return s.verify(assinatura);
        } catch (GeneralSecurityException | RuntimeException e) { return false; }
    }

    private static Funcao deLista(byte[] lista, String marca, File pasta) throws Recusa {
        Map<String, String> c = new LinkedHashMap<>(); Map<String, String[]> a = new LinkedHashMap<>();
        for (String s : new String(lista, StandardCharsets.UTF_8).split("\n")) {
            if (s.isEmpty() || s.startsWith("#")) continue;
            if (s.startsWith("arquivo ")) {
                String[] v = s.split(" ", 4);
                if (v.length != 4 || !v[1].matches("\\d{1,12}") || !v[2].matches("[0-9a-f]{64}") || !seguro(v[3]) || a.put(v[3], new String[] {v[1], v[2]}) != null) throw new Recusa(Porque.MEXIDO, "linha " + s);
            } else { int k = s.indexOf('='); if (k > 0) c.put(s.substring(0, k).trim(), s.substring(k + 1).trim()); }
        }
        int contrato;
        try { contrato = Integer.parseInt(c.getOrDefault("contrato", "")); } catch (NumberFormatException e) { throw new Recusa(Porque.QUEBRADO, "sem contrato"); }
        if (contrato > CONTRATO) throw new Recusa(Porque.NOVO_DEMAIS, "contrato " + contrato);
        return new Funcao(c, a, marca, pasta);
    }

    /** Um caminho de dentro da pasta da função, e nada mais */
    private static boolean seguro(String n) {
        if (n.isEmpty() || n.length() > 200 || n.startsWith("/") || n.indexOf('\\') >= 0 || n.indexOf(':') >= 0 || n.equals(LISTA) || n.equals(ASSINATURA)) return false;
        for (String p : n.split("/", -1)) if (p.isEmpty() || p.equals(".") || p.equals("..")) return false;
        for (int i = 0; i < n.length(); i++) if (n.charAt(i) < 32) return false;
        return true;
    }

    private void confereLista(String... abis) throws Recusa {
        long tudo = 0;
        for (Map.Entry<String, String[]> e : arquivos.entrySet()) {
            if (proibido(e.getKey())) throw new Recusa(Porque.PROIBIDO, e.getKey());
            tudo += Long.parseLong(e.getValue()[0]);
        }
        if (arquivos.size() > ARQUIVOS_MAX || tudo > TAMANHO_MAX) throw new Recusa(Porque.QUEBRADO, "grande demais");
        if (nome.isEmpty() || classe.isEmpty() || !arquivos.containsKey(CODIGO)) throw new Recusa(Porque.QUEBRADO, "sem nome, classe ou código");
        if (!arquivos.containsKey("LICENCA.txt") || !arquivos.containsKey("CODIGO-FONTE.txt")) throw new Recusa(Porque.SEM_LICENCA, nome);
        boolean serve = abi.isEmpty() || abis.length == 0;
        for (String x : abis) serve |= x.equals(abi);
        if (!serve) throw new Recusa(Porque.OUTRO_APARELHO, abi);
    }

    /** Os arquivos da pessoa: nunca vêm de fora, nem assinados */
    static boolean proibido(String n) {
        String s = n.toLowerCase(Locale.ROOT); s = s.substring(s.lastIndexOf('/') + 1);
        return s.matches(".*\\.(keys|key|nca|ncz|nsp|nsz|xci|xcz|nup|nro|tik|cert|iso|chd|cso|rpx|wua|wud|wux|wbfs|rvz|gcm)") || s.matches("(prod|title|dev|console)[._-]?keys?(\\..*)?") || s.matches("(scph|bios).*\\.(bin|rom\\d?)");
    }

    private boolean inteira() {
        try {
            if (!new File(pasta, LISTA).isFile()) return false;
            for (Map.Entry<String, String[]> e : arquivos.entrySet()) {
                File f = new File(pasta, e.getKey());
                if (!f.isFile() || f.length() != Long.parseLong(e.getValue()[0]) || f.canWrite() && !f.setReadOnly()) return false;
                MessageDigest d = resumo();
                try (InputStream i = Files.newInputStream(f.toPath())) { byte[] b = new byte[1 << 16]; for (int n; (n = i.read(b)) > 0; ) d.update(b, 0, n); }
                if (!hexa(d.digest()).equals(e.getValue()[1])) return false;
            }
            return true;
        } catch (IOException e) { return false; }
    }

    private static void copia(ZipFile z, ZipEntry e, File d, long tamanho, String sha) throws IOException {
        MessageDigest m = resumo(); long n = 0;
        try (InputStream i = z.getInputStream(e); OutputStream o = Files.newOutputStream(d.toPath())) {
            byte[] b = new byte[1 << 16];
            for (int k; (k = i.read(b)) > 0; ) { n += k; if (n > tamanho) throw new Recusa(Porque.MEXIDO, e.getName()); m.update(b, 0, k); o.write(b, 0, k); }
        }
        if (n != tamanho || !hexa(m.digest()).equals(sha)) throw new Recusa(Porque.MEXIDO, e.getName());
    }

    private static byte[] le(ZipFile z, ZipEntry e, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream i = z.getInputStream(e)) { byte[] b = new byte[8192]; for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > max) throw new Recusa(Porque.QUEBRADO, e.getName() + " grande demais"); } }
        return o.toByteArray();
    }
    private static MessageDigest resumo() { try { return MessageDigest.getInstance("SHA-256"); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    private static String hexa(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x & 255)); return s.toString(); }
}
