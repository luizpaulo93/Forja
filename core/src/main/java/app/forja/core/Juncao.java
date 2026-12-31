// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import app.forja.core.Pastas.Console;

/**
 * Junta uma pasta Forja a outra, quando o app muda de lugar entre o aparelho e o cartão. Só acrescenta: a pasta de onde vem fica como está; o que falta no destino é
 * copiado; quando os dois têm o mesmo arquivo, diferente, fica o mais novo, e o outro é guardado numa pasta à parte do destino. Os saves de cada jogo não entram nessa
 * conta um arquivo por vez: quem decide entre eles é o histórico (Historico), com os dois lados dentro dele.
 */
public final class Juncao {
    /** Onde fica o que saiu do lugar para dar vez a um mais novo */
    public static final String ANTES = "Antes da troca";

    public static final class Item {
        public final File de, para; public final long tamanho; /** Há outro no lugar, mais velho */ public final boolean troca; /** É um jogo, e não os dados e saves deles */ public final boolean jogo;
        Item(File de, File para, long tamanho, boolean troca, boolean jogo) { this.de = de; this.para = para; this.tamanho = tamanho; this.troca = troca; this.jogo = jogo; }
    }

    public final List<Item> itens = new ArrayList<>();
    /** O que está direto numa pasta de jogos e falta no destino: um arquivo ou uma pasta, pelo nome */
    public final Set<String> jogos = new java.util.TreeSet<>();
    public long bytes, bytesJogos;
    /** Já estavam iguais, e os que no destino são mais novos */
    public int iguais, ficam;
    private final Set<String> salvos = new HashSet<>();
    private final BooleanSupplier segue;

    private Juncao(BooleanSupplier segue) { this.segue = segue; }

    /** saves: de cada save que o histórico cuida, os arquivos dele do lado de. Só olha, não muda nada */
    public static Juncao plano(File de, File para, Collection<? extends Collection<File>> saves, BooleanSupplier segue) {
        Juncao j = new Juncao(segue);
        Trilha t = new Trilha(de, para);
        for (Collection<File> s : saves) {
            boolean tem = false;
            List<File> meus = new ArrayList<>();
            for (File f : s) if (f.toPath().startsWith(de.toPath())) { meus.add(f); j.salvos.add(f.getPath()); tem |= t.leva(f).exists(); }
            if (!tem) for (File f : meus) j.poe(new Item(f, t.leva(f), f.length(), false, false));
        }
        File[] l = de.listFiles();
        if (l != null) for (File f : l) {
            String n = f.getName();
            if (n.equals(ANTES)) continue;
            if (n.equals(Pastas.SISTEMA) && f.isDirectory()) { File[] s = f.listFiles(); if (s != null) for (File x : s) if (x.getName().equals(Pastas.APP) && x.isDirectory()) j.doApp(x, t); else j.anda(x, t, false, false, 1); }
            else if (console(n) && f.isDirectory()) j.doConsole(f, t);
            else j.anda(f, t, n.equals(Pastas.JOGOS), n.equals(Pastas.SAVES), 0);
        }
        return j;
    }
    /** Uma pasta que não é a Forja, inteira, com a mesma regra */
    public void mais(File de, File para, Collection<? extends Collection<File>> saves) {
        Juncao j = plano(de, para, saves, segue);
        for (Item i : j.itens) poe(new Item(i.de, i.para, i.tamanho, i.troca, false));
        iguais += j.iguais; ficam += j.ficam;
    }

    private void poe(Item i) { itens.add(i); bytes += i.tamanho; if (i.jogo) bytesJogos += i.tamanho; }

    private void doApp(File d, Trilha t) {
        File[] l = d.listFiles();
        if (l != null) for (File x : l) if (x.getName().equals(ANTES)) continue; else if (console(x.getName()) && x.isDirectory()) doConsole(x, t); else anda(x, t, false, false, 2);
    }
    private void doConsole(File d, Trilha t) { File[] l = d.listFiles(); if (l != null) for (File x : l) anda(x, t, x.getName().equals(Pastas.JOGOS), false, 1); }

    private void anda(File f, Trilha t, boolean jogo, boolean historico, int fundo) {
        if (!segue.getAsBoolean() || fundo > 40) return;
        String n = f.getName();
        if (n.endsWith(".parte") || n.equals(".thumbnails")) return;
        if (salvos.contains(f.getPath())) return;
        File p = t.leva(f);
        if (f.isDirectory()) {
            if (p.isFile()) { ficam++; return; }
            File[] l = f.listFiles();
            if (l == null) return;
            for (File x : l) anda(x, t, jogo, historico, fundo + 1);
            return;
        }
        long tam = f.length();
        if (!p.exists() && jogo && t.noutraPasta(f, tam)) { iguais++; return; }
        if (!p.exists()) { poe(new Item(f, p, tam, false, jogo)); if (jogo && !t.topo(f).startsWith(".")) jogos.add(t.topo(f)); return; }
        if (p.isDirectory()) { ficam++; return; }
        // no histórico o nome diz tudo: jogo, data e hora, e o conteúdo
        if (historico) { iguais++; return; }
        boolean maisNovo = f.lastModified() > p.lastModified() + 2000;   // o FAT guarda a hora de dois em dois segundos
        // com o mesmo tamanho, só vale a pena ler os dois quando o de cá pode ser mais novo
        if (p.length() == tam && (jogo || !maisNovo || tam > 64L << 20 || igual(f, p, tam))) { iguais++; return; }
        // um jogo que já está lá não é trocado sozinho
        if (!jogo && maisNovo) poe(new Item(f, p, tam, true, false)); else ficam++;
    }
    private static boolean console(String n) { for (Console c : Console.values()) if (c.pasta.equals(n)) return true; return false; }

    static boolean igual(File a, File b, long tam) {
        try (InputStream x = new FileInputStream(a); InputStream y = new FileInputStream(b)) {
            byte[] p = new byte[1 << 16], q = new byte[1 << 16];
            for (int n; (n = x.readNBytes(p, 0, p.length)) > 0; ) if (y.readNBytes(q, 0, n) != n || !java.util.Arrays.equals(p, 0, n, q, 0, n)) return false;
            return true;
        } catch (IOException e) { return false; }
    }

    /** "Sistema/Dados do app/PS2/Dados/x" e "PS2/Dados/x" são o mesmo arquivo */
    private static String semApp(String r) { String a = Pastas.SISTEMA + "/" + Pastas.APP + "/"; return r.startsWith(a) ? r.substring(a.length()) : r; }

    /** O caminho de um arquivo do outro lado. A pasta de um jogo é a mesma pelo código no fim do nome, ainda que a pessoa tenha mudado o resto */
    private static final class Trilha {
        final File de, para; final Pastas dePastas, paraPastas; final Map<String, String> nomes = new HashMap<>();
        Trilha(File de, File para) {
            this.de = de; this.para = para; dePastas = Pastas.em(de); paraPastas = Pastas.em(para);
            for (Console c : Console.values()) {
                String r = c.pasta + "/" + Pastas.POR_JOGO;
                Map<String, String> la = new HashMap<>();
                String[] l = paraPastas.porJogo(c).list(), m = dePastas.porJogo(c).list();
                if (l != null) for (String n : l) { String k = Pastas.chaveDe(n); if (k != null) la.putIfAbsent(k.toUpperCase(Locale.ROOT), n); }
                if (m != null) for (String n : m) { String k = Pastas.chaveDe(n), x = k == null || new File(paraPastas.porJogo(c), n).isDirectory() ? null : la.get(k.toUpperCase(Locale.ROOT)); if (x != null) nomes.put(r + "/" + n, x); }
            }
        }
        File leva(File f) {
            String r = semApp(de.toPath().relativize(f.toPath()).toString());
            String[] p = r.split("/", 4);
            if (p.length >= 3) { String x = nomes.get(p[0] + "/" + p[1] + "/" + p[2]); if (x != null) r = p[0] + "/" + p[1] + "/" + x + (p.length > 3 ? "/" + p[3] : ""); }
            // cada lado pode ter as pastas dos consoles dentro de Sistema ou ainda direto em Forja, de até o 0.1.9
            for (Console c : Console.values()) if (r.equals(c.pasta)) return paraPastas.console(c); else if (r.startsWith(c.pasta + "/")) return new File(paraPastas.console(c), r.substring(c.pasta.length() + 1));
            if (r.startsWith(Pastas.DLL + "/")) return new File(paraPastas.sistema(), r.substring(Pastas.DLL.length() + 1));
            return new File(para, de.toPath().relativize(f.toPath()).toString());
        }
        /**
         * Um jogo que do outro lado está noutra das pastas de jogos: numa antiga, de um console só, ou em Forja/Jogos. Acontece com quem copiou a pasta Forja antes de
         * juntar os jogos. O que conta é o caminho dentro da pasta de jogos e o tamanho
         */
        boolean noutraPasta(File f, long tam) {
            if (la == null) {
                la = new HashSet<>();
                soma(new File(para, Pastas.JOGOS), 0);
                for (Console c : Console.values()) { soma(new File(paraPastas.antiga(c), Pastas.JOGOS), 0); soma(new File(paraPastas.app(), c.pasta + "/" + Pastas.JOGOS), 0); }
            }
            return la.contains(dentro(de, f) + "|" + tam);
        }
        private Set<String> la;
        private void soma(File d, int fundo) {
            File[] l = d.listFiles();
            if (l != null && fundo < 40) for (File x : l) if (x.isDirectory()) soma(x, fundo + 1); else la.add(dentro(para, x) + "|" + x.length());
        }
        /** "Jogos/PS2/x.iso", "Jogos/x.iso" e "PS2/Jogos/x.iso" são o mesmo x.iso: Mudanca usa a primeira quando já havia outro com o nome */
        private static String dentro(File raiz, File f) {
            String r = raiz.toPath().relativize(f.toPath()).toString();
            r = r.startsWith(Pastas.JOGOS + "/") ? r.substring(Pastas.JOGOS.length() + 1) : r.substring(r.indexOf("/" + Pastas.JOGOS + "/") + Pastas.JOGOS.length() + 2);
            int i = r.indexOf('/');
            if (i > 0) for (Console c : Console.values()) if (r.substring(0, i).equals(c.pasta) || r.substring(0, i).matches(java.util.regex.Pattern.quote(c.pasta) + " \\d+")) return r.substring(i + 1).toLowerCase(Locale.ROOT);
            return r.toLowerCase(Locale.ROOT);
        }
        /** O arquivo ou a pasta que a pessoa vê em Jogos */
        String topo(File f) { String[] p = semApp(de.toPath().relativize(f.toPath()).toString()).split("/"); int i = p[0].equals(Pastas.JOGOS) ? 1 : 2; return p[Math.min(i, p.length - 1)]; }
    }

    // ---- Copiar ----

    public interface Andamento { /** false: pare */ boolean anda(long feito, long total, File agora); }

    /** O que falta para caber, em bytes; 0: cabe */
    public long faltaEspaco(File para, boolean comJogos) {
        File d = para;
        while (d != null && !d.isDirectory()) d = d.getParentFile();
        long quer = (comJogos ? bytes : bytes - bytesJogos) + (64L << 20), ha = d == null ? 0 : d.getUsableSpace();
        return Math.max(0, quer - ha);
    }

    /** O motivo de uma gravação que falhou, em palavras de quem usa */
    static String porque(IOException e) {
        String m = String.valueOf(e.getMessage());
        return m.contains("ENOSPC") || m.contains("No space left") ? "acabou o espaço"
                : m.contains("EROFS") || m.contains("Read-only") ? "o Android deixou o cartão só para leitura, o que costuma ser defeito nele. Copie o que há de importante e formate o cartão no próprio aparelho; se voltar, troque de cartão"
                : m.contains("EIO") || m.contains("I/O error") ? "o cartão deu erro de leitura ou gravação. Tire e encaixe de novo; se voltar, copie o que há de importante e formate o cartão no próprio aparelho"
                : m.contains("ENOENT") || m.contains("ENODEV") || m.contains("ENOTCONN") || m.contains("ENXIO") ? "o cartão saiu do alcance no meio da cópia" : m;
    }

    /** Grava um pedaço, relê e apaga: um cartão com defeito ou só para leitura para aqui, antes de o app contar com ele */
    public static void prova(File para) throws IOException {
        File d = para;
        while (d != null && !d.isDirectory()) d = d.getParentFile();
        if (d == null) throw new IOException("o lugar escolhido saiu do alcance");
        File t = new File(d, ".forja-prova.parte");
        byte[] b = new byte[1 << 20];
        new java.util.Random(System.nanoTime()).nextBytes(b);
        try {
            try (FileOutputStream o = new FileOutputStream(t)) { o.write(b); o.getFD().sync(); }
            if (!java.util.Arrays.equals(b, Files.readAllBytes(t.toPath()))) throw new IOException("I/O error");
        } catch (IOException e) { throw new IOException("não consegui gravar lá: " + porque(e), e); }
        finally { t.delete(); }
        if (t.exists()) throw new IOException("não consegui gravar lá: " + porque(new IOException("EROFS")));
    }

    /** Devolve false quando a pessoa parou. O que já foi copiado fica, e a próxima vez continua dali */
    public boolean copia(File raizPara, String quando, boolean comJogos, Andamento a) throws IOException {
        long feito = 0, total = comJogos ? bytes : bytes - bytesJogos;
        byte[] b = new byte[1 << 20];
        for (Item i : itens) {
            if (i.jogo && !comJogos) continue;
            if (!a.anda(feito, total, i.de)) return false;
            File d = i.para.getParentFile(), t = new File(d, "." + i.para.getName() + ".parte");
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar a pasta " + d.getName());
            long hora = i.de.lastModified(), n = 0;
            boolean pronto = false;
            try {
                try (FileInputStream in = new FileInputStream(i.de); FileOutputStream o = new FileOutputStream(t)) {
                    for (int k; (k = in.read(b)) > 0; ) {
                        o.write(b, 0, k); n += k;
                        if (!a.anda(feito + n, total, i.de)) return false;
                    }
                    if (n > 1 << 20) o.getFD().sync();   // milhares de arquivos pequenos, um por vez, levariam horas; quem chama fecha com um sync do sistema
                } catch (IOException e) {
                    if (i.tamanho >= (4L << 30) - 1 && n >= (4L << 30) - (2 << 20)) throw new IOException("o cartão não aceita arquivos de 4 GB ou mais, como " + i.de.getName() + ". Formate o cartão em exFAT, no próprio aparelho, e copie de novo", e);
                    throw new IOException(i.de.getName() + ": " + porque(e), e);
                }
                if (t.length() != n || i.de.length() != n) throw new IOException(i.de.getName() + " mudou enquanto era copiado");
                t.setLastModified(hora);
                if (i.para.exists()) {
                    File g = new File(new File(Pastas.em(raizPara).app(), ANTES + "/" + quando), i.para.toPath().startsWith(raizPara.toPath()) ? semApp(raizPara.toPath().relativize(i.para.toPath()).toString()) : i.para.getName());
                    File gd = g.getParentFile();
                    if (!gd.isDirectory() && !gd.mkdirs() && !gd.isDirectory() || g.exists() || !muda(i.para, g)) throw new IOException("não consegui guardar o " + i.para.getName() + " que já estava lá");
                }
                Files.move(t.toPath(), i.para.toPath(), StandardCopyOption.REPLACE_EXISTING);
                pronto = true;
            } finally { if (!pronto) t.delete(); }
            feito += i.tamanho;
        }
        return a.anda(total, total, null);
    }
    /** No mesmo cartão é só trocar o nome; a pasta própria do app pode estar noutro ponto de montagem */
    private static boolean muda(File de, File para) {
        if (de.renameTo(para)) return true;
        try { Files.copy(de.toPath(), para.toPath()); para.setLastModified(de.lastModified()); return de.delete(); } catch (IOException e) { return false; }
    }
}
