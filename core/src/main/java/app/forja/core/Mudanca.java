// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.forja.core.Pastas.Console;

/**
 * Os jogos das pastas antigas (Forja/&lt;console&gt;/Jogos) vão para Forja/Jogos, quando a pessoa quer. Cada coisa só muda de nome de pasta, no mesmo lugar do aparelho:
 * nada é copiado, trocado nem apagado. O que ficaria diferente na pasta nova não sai do lugar. A lista do que vai mudar é gravada antes do primeiro passo, então o app
 * pode fechar no meio e continuar de onde parou.
 */
public final class Mudanca {
    public static final class Passo { public final File de, para; public Passo(File de, File para) { this.de = de; this.para = para; } }
    public static final class Fica { public final Console console; public final File arquivo; public final String motivo; Fica(Console c, File a, String m) { console = c; arquivo = a; motivo = m; } }

    /** Diz por que uma coisa da pasta antiga não pode mudar; null: pode */
    public interface Olhar { String fica(Console c, File f); }

    public final List<Passo> passos = new ArrayList<>();
    public final List<Fica> ficam = new ArrayList<>();
    /** De cada console, os nomes do que vai */
    public final Map<Console, List<String>> vao = new TreeMap<>();

    /** Só olha. Um CUE e as faixas dele, um M3U e os discos dele vão juntos ou ficam juntos */
    public static Mudanca plano(Pastas p, Olhar o) {
        Mudanca m = new Mudanca();
        Set<String> tomados = new HashSet<>();
        for (Console c : Console.values()) {
            File d = p.jogos(c);
            File[] l = d.listFiles();
            if (l == null) continue;
            Arrays.sort(l);
            for (List<File> grupo : grupos(l)) {
                String motivo = null;
                for (File f : grupo) {
                    if (motivo == null) motivo = !Arrumador.assentado(f) ? "ainda está sendo copiado" : aponta(f, p.raiz, 0) ? "uma lista de discos aponta para a pasta antiga" : o.fica(c, f);
                }
                if (motivo != null) { for (File f : grupo) m.ficam.add(new Fica(c, f, motivo)); continue; }
                File para = destino(p, c, grupo, tomados);
                for (File f : grupo) { File n = new File(para, f.getName()); tomados.add(n.getPath().toLowerCase(Locale.ROOT)); m.passos.add(new Passo(f, n)); m.vao.computeIfAbsent(c, k -> new ArrayList<>()).add(f.getName()); }
            }
        }
        return m;
    }

    /** Forja/Jogos, ou uma pasta com o nome do console dentro dela quando já há lá algo com o mesmo nome: o nome do arquivo não muda, porque há ajustes ligados a ele */
    private static File destino(Pastas p, Console c, List<File> grupo, Set<String> tomados) {
        for (int i = 0; ; i++) {
            File d = i == 0 ? p.tudo() : new File(p.tudo(), c.pasta + (i == 1 ? "" : " " + i));
            boolean livre = i == 0 || !d.exists() || d.isDirectory();
            for (File f : grupo) { File n = new File(d, f.getName()); livre &= !n.exists() && !tomados.contains(n.getPath().toLowerCase(Locale.ROOT)); }
            // o que já se chama como uma dessas pastas, por exemplo um jogo de nome "PS2", não se mistura com ela
            if (i == 0) for (File f : grupo) for (Console x : Console.values()) livre &= !f.getName().equalsIgnoreCase(x.pasta);
            if (livre) return d;
        }
    }

    private static final Pattern FAIXA = Pattern.compile("(?im)^\\s*FILE\\s+(?:\"([^\"]+)\"|(\\S+))");

    /** Junta o que depende um do outro */
    private static List<List<File>> grupos(File[] l) {
        Map<String, Integer> por = new HashMap<>();
        int[] pai = new int[l.length];
        for (int i = 0; i < l.length; i++) { pai[i] = i; por.put(l[i].getName().toLowerCase(Locale.ROOT), i); }
        for (int i = 0; i < l.length; i++) {
            String n = l[i].getName().toLowerCase(Locale.ROOT), e = SyncPs2.ext(n);
            List<String> com = new ArrayList<>();
            if (l[i].isFile() && l[i].length() <= 1 << 20 && (e.equals("cue") || e.equals("m3u"))) try {
                String t = new String(Files.readAllBytes(l[i].toPath()), StandardCharsets.UTF_8);
                if (e.equals("cue")) for (Matcher m = FAIXA.matcher(t); m.find(); ) com.add(new File(m.group(1) != null ? m.group(1) : m.group(2)).getName());
                else for (String s : t.split("\\R")) { String x = s.trim().replace('\\', '/'); if (!x.isEmpty() && !x.startsWith("#") && !x.startsWith("/")) com.add(x.replaceAll("^(\\./)+", "").split("/")[0]); }
            } catch (IOException x) { /* fica sozinho */ }
            if (e.matches("mdf|mds|ccd|img|sub|bin|cue|sbi")) { String a = n.substring(0, n.length() - e.length()); for (String q : "mdf mds ccd img sub bin cue sbi".split(" ")) com.add(a + q); }
            for (String x : com) { Integer j = por.get(x.toLowerCase(Locale.ROOT)); if (j != null) { int a = raiz(pai, i), b = raiz(pai, j); if (a != b) pai[Math.max(a, b)] = Math.min(a, b); } }
        }
        Map<Integer, List<File>> g = new TreeMap<>();
        for (int i = 0; i < l.length; i++) if (!l[i].getName().startsWith(".")) g.computeIfAbsent(raiz(pai, i), k -> new ArrayList<>()).add(l[i]);
        return new ArrayList<>(g.values());
    }
    private static int raiz(int[] p, int i) { while (p[i] != i) i = p[i]; return i; }

    /** Uma lista de discos com o caminho inteiro da pasta antiga pararia de achar os discos */
    private static boolean aponta(File f, File raiz, int fundo) {
        if (f.isDirectory()) { File[] l = f.listFiles(); if (l != null && fundo < 4) for (File x : l) if ((x.isDirectory() || SyncPs2.ext(x.getName()).equals("m3u")) && aponta(x, raiz, fundo + 1)) return true; return false; }
        if (!SyncPs2.ext(f.getName()).equals("m3u") || f.length() > 1 << 20) return false;
        try { for (String s : Files.readAllLines(f.toPath(), StandardCharsets.ISO_8859_1)) if (s.trim().startsWith("/")) return true; } catch (IOException e) { /* não é uma lista */ }
        return false;
    }

    // ---- Fazer ----

    private static final String MARCA = "mudanca\t1";

    /** Grava o que vai ser feito antes de fazer */
    public static void anota(File diario, List<Passo> l) throws IOException {
        StringBuilder s = new StringBuilder(MARCA).append('\n');
        for (Passo p : l) s.append(p.de.getPath()).append('\t').append(p.para.getPath()).append('\n');
        s.append("fim\n");
        File t = new File(diario.getPath() + ".parte");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(s.toString().getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
        Files.move(t.toPath(), diario.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** null: não há mudança pela metade */
    public static List<Passo> le(File diario) {
        if (!diario.isFile()) return null;
        try {
            List<String> l = Files.readAllLines(diario.toPath(), StandardCharsets.UTF_8);
            if (l.size() < 2 || !l.get(0).equals(MARCA) || !l.get(l.size() - 1).equals("fim")) return null;
            List<Passo> r = new ArrayList<>();
            for (String s : l.subList(1, l.size() - 1)) { String[] p = s.split("\t"); if (p.length == 2) r.add(new Passo(new File(p[0]), new File(p[1]))); }
            return r;
        } catch (IOException | RuntimeException e) { return null; }
    }

    /** Muda o que ainda não mudou. Nunca por cima de algo. Devolve os que estão no lugar novo, também os de uma vez anterior */
    public static List<Passo> faz(List<Passo> l, java.util.function.BiPredicate<Integer, Passo> segue) {
        List<Passo> feitos = new ArrayList<>();
        int i = 0;
        for (Passo p : l) {
            if (!segue.test(i++, p)) break;
            if (p.de.exists() && !p.para.exists()) { File d = p.para.getParentFile(); if (d.isDirectory() || d.mkdirs()) p.de.renameTo(p.para); }
            if (!p.de.exists() && p.para.exists()) feitos.add(p);
        }
        return feitos;
    }

    /** Um texto guardado que fala do lugar antigo, falando do novo. Só o caminho inteiro, ou o de algo dentro dele */
    public static String novo(String s, Collection<Passo> feitos) {
        if (s == null) return null;
        for (Passo p : feitos) {
            String a = p.de.getPath(), b = p.para.getPath();
            for (String[] x : new String[][] {{a, b}, {a.replace("/", "\\/"), b.replace("/", "\\/")}}) {   // o JSON do Android escreve a barra das duas maneiras
                if (!s.contains(x[0])) continue;
                StringBuilder o = new StringBuilder();
                int de = 0;
                for (int i; (i = s.indexOf(x[0], de)) >= 0; de = i + x[0].length()) {
                    char c = i + x[0].length() < s.length() ? s.charAt(i + x[0].length()) : 0;
                    o.append(s, de, i).append(c == 0 || "/\"|\n\t\\".indexOf(c) >= 0 ? x[1] : x[0]);
                }
                s = o.append(s.substring(de)).toString();
            }
        }
        return s;
    }
}
