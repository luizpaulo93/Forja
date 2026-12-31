// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import app.forja.core.Pastas.Console;

/**
 * Os jogos de um console, ou de vários, vão da pasta Forja de um lugar para a do outro: da memória do aparelho para o cartão SD, ou de volta. A pasta Jogos é uma só
 * para todos os consoles, então quem diz de que console é cada arquivo é o app, pelo que leu dentro dele (donos). Cada arquivo é copiado, lido de volta e comparado
 * com o original. Nada é apagado aqui sem a pessoa pedir: apaga() só tira do lugar antigo o que está igual no novo.
 */
public final class Reparte {
    public static final class Item {
        public final File de, para; public final long tamanho;
        Item(File de, File para, long tamanho) { this.de = de; this.para = para; this.tamanho = tamanho; }
    }

    /** O que falta copiar, e o que já está do outro lado com o mesmo tamanho */
    public final List<Item> itens = new ArrayList<>(), iguais = new ArrayList<>();
    /** Do outro lado já há um arquivo com este nome, e ele é diferente: nenhum dos dois muda */
    public final List<File> ficam = new ArrayList<>();
    /** O que a pessoa vê em Jogos: um arquivo ou uma pasta, pelo nome */
    public final Set<String> nomes = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    public long bytes, bytesIguais;

    /** donos: cada arquivo ou pasta de jogo que o app conhece, e de que consoles ele é. Só olha */
    public static Reparte plano(File de, File para, Set<Console> quais, Map<File, Set<Console>> donos) {
        Reparte r = new Reparte();
        Map<String, Set<Console>> por = new HashMap<>();
        for (Map.Entry<File, Set<Console>> e : donos.entrySet()) por.computeIfAbsent(e.getKey().getPath(), k -> EnumSet.noneOf(Console.class)).addAll(e.getValue());
        Pastas a = Pastas.em(de), b = Pastas.em(para);
        r.mista(a.tudo(), b.tudo(), quais, por, 0);
        for (Console c : quais) {
            File[] l = a.jogos(c).listFiles();
            if (l != null) for (File f : l) if (!f.getName().startsWith(".")) r.inteiro(f, new File(b.jogos(c), f.getName()), f.getName());
        }
        return r;
    }

    private void mista(File d, File para, Set<Console> quais, Map<String, Set<Console>> por, int fundo) {
        File[] l = d.listFiles();
        if (l == null || fundo > 8) return;
        Arrays.sort(l);
        for (List<File> grupo : Mudanca.grupos(l)) {
            Set<Console> s = EnumSet.noneOf(Console.class);
            for (File f : grupo) s.addAll(dentro(f, por, 0));
            if (s.isEmpty()) continue;   // o app não sabe de que é: fica
            if (quais.containsAll(s)) { for (File f : grupo) inteiro(f, new File(para, f.getName()), f.getName()); continue; }
            for (File f : grupo) if (f.isDirectory() && !por.containsKey(f.getPath())) mista(f, new File(para, f.getName()), quais, por, fundo + 1);
        }
    }
    /** De que consoles são os jogos deste arquivo ou desta pasta */
    private static Set<Console> dentro(File f, Map<String, Set<Console>> por, int fundo) {
        Set<Console> s = EnumSet.noneOf(Console.class), meu = por.get(f.getPath());
        if (meu != null) s.addAll(meu);
        else if (f.isDirectory() && fundo < 8) { String p = f.getPath() + "/"; for (Map.Entry<String, Set<Console>> e : por.entrySet()) if (e.getKey().startsWith(p)) s.addAll(e.getValue()); }
        return s;
    }

    private void inteiro(File f, File para, String nome) {
        if (f.isDirectory()) {
            File[] l = f.listFiles();
            if (l != null) for (File x : l) inteiro(x, new File(para, x.getName()), nome);
            return;
        }
        if (f.getName().endsWith(".parte") || f.getName().equals(".nomedia")) return;
        long t = f.length();
        if (!para.exists()) { itens.add(new Item(f, para, t)); bytes += t; nomes.add(nome); }
        else if (para.isFile() && para.length() == t) { iguais.add(new Item(f, para, t)); bytesIguais += t; }
        else ficam.add(f);
    }

    public boolean vazio() { return itens.isEmpty() && iguais.isEmpty(); }

    /** Quanto falta de espaço do outro lado, em bytes; 0: cabe */
    public long faltaEspaco(File para) {
        File d = para;
        while (d != null && !d.isDirectory()) d = d.getParentFile();
        return Math.max(0, bytes + (64L << 20) - (d == null ? 0 : d.getUsableSpace()));
    }

    /** Devolve false quando a pessoa parou; o que já foi fica, e a próxima vez continua dali */
    public boolean copia(Juncao.Andamento a) throws IOException {
        long feito = 0, total = bytes * 2;   // copiar e reler
        byte[] b = new byte[1 << 20];
        for (Item i : itens) {
            File d = i.para.getParentFile(), t = new File(d, "." + i.para.getName() + ".parte");
            if (!a.anda(feito, total, i.de)) return false;
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar a pasta " + d.getName());
            long hora = i.de.lastModified(), n = 0;
            boolean pronto = false;
            try {
                try (FileInputStream in = new FileInputStream(i.de); FileOutputStream o = new FileOutputStream(t)) {
                    for (int k; (k = in.read(b)) > 0; ) { o.write(b, 0, k); n += k; if (!a.anda(feito + n, total, i.de)) return false; }
                    o.getFD().sync();
                } catch (IOException e) {
                    if (i.tamanho >= (4L << 30) - 1 && n >= (4L << 30) - (2 << 20)) throw new IOException("o cartão não aceita arquivos de 4 GB ou mais, como " + i.de.getName() + ". Formate o cartão em exFAT, no próprio aparelho, e copie de novo", e);
                    throw new IOException(i.de.getName() + ": " + Juncao.porque(e), e);
                }
                if (t.length() != n || i.de.length() != n) throw new IOException(i.de.getName() + " mudou enquanto era copiado");
                Boolean igual = igual(i.de, t, feito + n, total, a);
                if (igual == null) return false;
                if (!igual) throw new IOException(i.de.getName() + ": " + Juncao.porque(new IOException("I/O error")));
                t.setLastModified(hora);
                Files.move(t.toPath(), i.para.toPath(), StandardCopyOption.REPLACE_EXISTING);
                pronto = true;
            } finally { if (!pronto) t.delete(); }
            feito += i.tamanho * 2;
        }
        return a.anda(total, total, null);
    }

    /** null: a pessoa parou */
    private static Boolean igual(File x, File y, long de, long total, Juncao.Andamento a) throws IOException {
        byte[] p = new byte[1 << 20], q = new byte[1 << 20];
        long n = 0;
        if (x.length() != y.length()) return false;
        try (FileInputStream i = new FileInputStream(x); FileInputStream j = new FileInputStream(y)) {
            for (int k; (k = i.readNBytes(p, 0, p.length)) > 0; ) {
                if (j.readNBytes(q, 0, k) != k || !Arrays.equals(p, 0, k, q, 0, k)) return false;
                n += k;
                if (!a.anda(de + n, total, x)) return null;
            }
        } catch (IOException e) { throw new IOException(x.getName() + ": " + Juncao.porque(e), e); }
        return true;
    }

    /** Os caminhos que mudaram, para o que o app guardou com eles */
    public List<Mudanca.Passo> passos() {
        List<Mudanca.Passo> l = new ArrayList<>();
        for (List<Item> x : Arrays.asList(itens, iguais)) for (Item i : x) if (i.para.isFile() && i.para.length() == i.tamanho) l.add(new Mudanca.Passo(i.de, i.para));
        return l;
    }

    /**
     * Tira do lugar antigo o que está igual no novo, a pedido da pessoa. O que foi copiado agora já foi comparado; o que já estava lá é comparado aqui, byte a byte.
     * Devolve quantos bytes saíram, ou -1 quando ela parou
     */
    public static long apaga(Collection<Item> l, Set<File> jaComparados, File raiz, Juncao.Andamento a) throws IOException {
        long total = 0, feito = 0, saiu = 0;
        for (Item i : l) total += i.tamanho;
        for (Item i : l) {
            if (!a.anda(feito, total, i.de)) return -1;
            if (i.de.isFile() && i.para.isFile() && !i.de.equals(i.para) && i.para.length() == i.de.length()) {
                Boolean igual = jaComparados.contains(i.para) ? Boolean.TRUE : igual(i.de, i.para, feito, total, a);
                if (igual == null) return -1;
                if (igual && i.de.delete()) { saiu += i.tamanho; limpa(i.de.getParentFile(), raiz); }
            }
            feito += i.tamanho;
        }
        a.anda(total, total, null);
        return saiu;
    }
    /** As pastas que ficaram vazias, até as que são do Forja */
    private static void limpa(File d, File raiz) {
        while (d != null && !d.equals(raiz) && d.toPath().startsWith(raiz.toPath()) && !d.getName().equals(Pastas.JOGOS)) { String[] l = d.list(); if (l == null || l.length > 0 || !d.delete()) return; d = d.getParentFile(); }
    }

    // ---- O mesmo jogo nos dois lugares ----

    /** O caminho de um arquivo dentro da pasta de jogos em que ele está, em qualquer dos dois lugares; null: não está numa pasta de jogos do Forja */
    public static File irmao(File f, File raiz, File outra) {
        for (File[] x : new File[][] {{raiz, outra}, {outra, raiz}}) {
            if (x[0] == null || x[1] == null || !f.toPath().startsWith(x[0].toPath())) continue;
            Pastas a = Pastas.em(x[0]), b = Pastas.em(x[1]);
            if (f.toPath().startsWith(a.tudo().toPath())) return b.tudo().toPath().resolve(a.tudo().toPath().relativize(f.toPath())).toFile();
            for (Console c : Console.values()) if (f.toPath().startsWith(a.jogos(c).toPath())) return b.jogos(c).toPath().resolve(a.jogos(c).toPath().relativize(f.toPath())).toFile();
        }
        return null;
    }
    /** Este arquivo é a cópia que não conta: o mesmo existe no lugar preferido */
    public static boolean copia(File f, File raiz, File outra, File preferida) {
        if (outra == null || f.toPath().startsWith(preferida.toPath())) return false;
        File i = irmao(f, raiz, outra);
        return i != null && i.toPath().startsWith(preferida.toPath()) && (f.isDirectory() ? i.isDirectory() : i.isFile() && i.length() == f.length());
    }
}
