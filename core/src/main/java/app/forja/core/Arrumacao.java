// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import app.forja.core.Mudanca.Passo;
import app.forja.core.Pastas.Console;

/**
 * Quem abre a pasta Forja vê só Sistema, Jogos e Saves. O que é do app (a pasta de cada console, que até o 0.1.9 ficava ao lado delas) vai para Sistema/Dados do app.
 * Cada pasta só troca de nome, no mesmo cartão: nada é copiado nem apagado. Se já houver outra no lugar, as duas viram uma, o arquivo mais novo vale, e o outro é
 * guardado à parte. Pode ser repetida do começo: o que já foi não vai de novo.
 */
public final class Arrumacao {
    private Arrumacao() {}
    private static final String SAVES_ANTIGOS = "Saves antigos";

    /** O que está direto em Forja e não é uma das três */
    public static List<Passo> plano(File raiz) {
        Pastas p = Pastas.em(raiz);
        List<Passo> l = new ArrayList<>();
        for (Console c : Console.values()) if (p.antiga(c).isDirectory()) l.add(new Passo(p.antiga(c), new File(p.app(), c.pasta)));
        for (String n : new String[] {Juncao.ANTES, SAVES_ANTIGOS}) if (new File(raiz, n).isDirectory()) l.add(new Passo(new File(raiz, n), new File(p.app(), n)));
        if (new File(raiz, Pastas.DLL).isDirectory()) l.add(new Passo(new File(raiz, Pastas.DLL), p.sistema()));
        File[] z = raiz.listFiles((d, n) -> n.matches("savesforja-[0-9_-]{1,30}\\.zip"));   // o que o próprio app criou ali
        if (z != null) for (File f : z) l.add(new Passo(f, new File(p.saves(), f.getName())));
        return l;
    }

    /** Devolve os que saíram inteiros do lugar antigo, também numa vez anterior */
    public static List<Passo> faz(File raiz, List<Passo> l, String quando) {
        File guarda = new File(Pastas.em(raiz).app(), Juncao.ANTES + "/" + quando);
        List<Passo> foram = new ArrayList<>();
        for (Passo p : l) {
            if (p.de.exists()) junta(p.de, p.para, guarda, raiz, 0);
            if (!p.de.exists()) foram.add(p);
        }
        return foram;
    }

    private static void junta(File de, File para, File guarda, File raiz, int fundo) {
        if (fundo > 60) return;
        if (!para.exists()) {
            File d = para.getParentFile();
            if ((d.isDirectory() || d.mkdirs()) && de.renameTo(para)) return;
            if (!de.isDirectory() || !para.mkdirs()) return;   // não deu: fica onde está, e o app continua a usar dali
        }
        if (de.isDirectory() && para.isDirectory()) {
            File[] l = de.listFiles();
            if (l == null) return;
            for (File f : l) {
                File p = new File(para, f.getName());
                // a pasta de um jogo é a mesma pelo código no fim do nome
                String k = de.getName().equals(Pastas.POR_JOGO) && !p.exists() ? Pastas.chaveDe(f.getName()) : null;
                if (k != null) { File[] m = para.listFiles(File::isDirectory); if (m != null) for (File x : m) if (k.equalsIgnoreCase(Pastas.chaveDe(x.getName()))) { p = x; break; } }
                junta(f, p, guarda, raiz, fundo + 1);
            }
            de.delete();   // só sai a que ficou vazia
            return;
        }
        if (de.isFile() && para.isFile()) {
            if (de.length() == para.length() && (de.length() == 0 || Juncao.igual(de, para, de.length()))) { de.delete(); return; }
            if (de.lastModified() > para.lastModified() + 2000) { if (guardado(para, guarda, raiz)) de.renameTo(para); return; }
        }
        guardado(de, guarda, raiz);
    }
    private static boolean guardado(File f, File guarda, File raiz) {
        String r = f.toPath().startsWith(raiz.toPath()) ? raiz.toPath().relativize(f.toPath()).toString() : f.getName(), a = Pastas.SISTEMA + "/" + Pastas.APP + "/";
        File g = new File(guarda, r.startsWith(a) ? r.substring(a.length()) : r);
        for (int i = 2; g.exists(); i++) g = new File(g.getParentFile(), f.getName() + " " + i);
        File d = g.getParentFile();
        return (d.isDirectory() || d.mkdirs()) && f.renameTo(g);
    }

    // ---- Os arquivos que guardam um caminho inteiro ----

    private static final int TETO = 2 << 20;
    /** Os ajustes de um motor; e, nas pastas de jogos, só as listas que dizem onde estão os arquivos de um jogo */
    public static final String AJUSTES = ".*\\.(tsv|txt|json|ini|xml|cfg)", LISTAS = "nsp-direct\\.tsv|job\\.json|.*\\.m3u";

    /**
     * Troca o caminho antigo pelo novo dentro dos textos pequenos de uma pasta: a lista de arquivos de um jogo de Switch montado, os ajustes de um motor. Um caminho
     * que no lugar novo não leva a nada fica como está. Devolve quantos mudaram
     */
    public static int textos(File d, int fundo, String quais, Collection<Passo> feitos) {
        File[] l = d.listFiles();
        if (l == null) return 0;
        int n = 0;
        for (File f : l) {
            String m = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) { if (fundo > 0 && !m.matches("romfs|exefs|content|code|shaders|graphicpacks|textures|cache|covers|shadercache|sstates|memcards|title|usr|sys|gamefiles")) n += textos(f, fundo - 1, quais, feitos); }
            else if (m.matches(quais) && f.length() > 0 && f.length() <= TETO) try { if (texto(f, feitos)) n++; } catch (IOException | RuntimeException e) { /* fica como está */ }
        }
        return n;
    }

    static boolean texto(File f, Collection<Passo> feitos) throws IOException {
        String s;
        try { s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Files.readAllBytes(f.toPath()))).toString(); } catch (CharacterCodingException e) { return false; }
        String o = troca(s, feitos);
        if (o.equals(s)) return false;
        long hora = f.lastModified();
        File t = new File(f.getPath() + ".parte");
        try (FileOutputStream x = new FileOutputStream(t)) { x.write(o.getBytes(StandardCharsets.UTF_8)); x.getFD().sync(); }
        t.setLastModified(hora);   // a hora diz qual é o mais novo quando as pastas de dois lugares se juntam
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    /** Um caminho por vez, do começo dele até onde acaba: só vale o novo que existe */
    public static String troca(String s, Collection<Passo> feitos) {
        StringBuilder o = new StringBuilder();
        int de = 0;
        for (int i = s.indexOf("/storage/"), j = 0; ; ) {
            // no JSON do Android a barra vem com outra antes
            int q = s.indexOf("\\/storage\\/", j);
            boolean json = q >= 0 && (i < 0 || q < i);
            int a = json ? q : i;
            if (a < 0) break;
            int b = a;
            while (b < s.length() && "\"|\n\r\t<>".indexOf(s.charAt(b)) < 0) b++;
            String v = s.substring(a, b), limpo = json ? v.replace("\\/", "/") : v, fim = "";
            // "….tsv:romfs": o que vem depois do arquivo não é caminho
            int r = limpo.indexOf(".tsv:");
            if (r > 0) { fim = limpo.substring(r + 4); limpo = limpo.substring(0, r + 4); }
            String n = Mudanca.novo(limpo, feitos);
            if (!n.equals(limpo) && !new File(limpo).equals(new File(n)) && new File(n).exists()) { o.append(s, de, a).append(json ? (n + fim).replace("/", "\\/") : n + fim); de = b; }
            j = Math.max(b, a + 1);
            i = s.indexOf("/storage/", j);
        }
        return o.append(s.substring(de)).toString();
    }
}
