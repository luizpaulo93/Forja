// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Onde fica a pasta Forja: na memória do aparelho ou, se a pessoa escolheu, no cartão SD. A escolha é um arquivo dentro do app, lido por cada processo quando nasce.
 * Com o cartão fora do aparelho a escolha continua valendo: o app espera por ele, e nada é criado noutro lugar.
 */
public final class Lugar {
    private Lugar() {}
    public static final String ARQUIVO = "lugar.txt";

    private static File armazenamento = new File("/storage/emulated/0"), escolhida;
    private static volatile File outra;

    /**
     * A outra pasta Forja, no lugar que não é o de agora: a do cartão SD quando o Forja está no aparelho, ou a do aparelho quando ele está no cartão. Só os jogos dela
     * contam; Sistema, Saves e os dados do app são os de raiz(). null: não há, ou o cartão está fora
     */
    public static File outra() { File f = outra; return f != null && !f.equals(raiz()) && f.isDirectory() ? f : null; }
    public static void outra(File f) { outra = f; }

    /** No começo de cada processo, antes de qualquer outra peça do app */
    public static void abre(File dentroDoApp, File aparelho) {
        armazenamento = aparelho;
        escolhida = le(new File(dentroDoApp, ARQUIVO));
    }
    private static File le(File f) {
        if (!f.isFile()) return null;
        try { String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(); return s.startsWith("/") ? new File(s) : null; } catch (IOException e) { return null; }
    }
    /** Vale do próximo começo do app em diante. null: volta para a memória do aparelho */
    public static void escolhe(File dentroDoApp, File raiz) throws IOException {
        File f = new File(dentroDoApp, ARQUIVO), t = new File(dentroDoApp, ARQUIVO + ".parte");
        if (raiz == null || raiz.equals(doAparelho())) { Files.deleteIfExists(f.toPath()); return; }
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(raiz.getPath().getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    public static File doAparelho() { return new File(armazenamento, Pastas.RAIZ); }
    public static File raiz() { return escolhida == null ? doAparelho() : escolhida; }
    public static boolean escolhido() { return escolhida != null; }
    /** O cartão está no lugar, com a pasta. A do aparelho o app sempre pode criar */
    public static boolean pronto() { return escolhida == null || escolhida.isDirectory(); }

    /** O cartão em que um caminho está, /storage/1A2B-3C4D; null: memória do aparelho */
    public static File cartao(File f) {
        String[] p = f.getPath().split("/");
        if (f.toPath().startsWith(armazenamento.toPath()) || p.length < 3 || !p[1].equals("storage") || p[2].equals("emulated") || p[2].equals("self")) return null;
        return new File("/storage/" + p[2]);
    }

    // ---- A pasta que a pessoa apontou ----

    /** Tem cara de pasta Forja: as três de agora, ou as de cada console, de até o 0.1.8 */
    public static boolean parece(File d) {
        int n = 0;
        if (d.getName().equals(Pastas.APP)) return false;   // a de dentro de Sistema tem as mesmas pastas de console
        for (String s : new String[] {Pastas.SISTEMA, Pastas.JOGOS, Pastas.SAVES, Pastas.DLL}) if (new File(d, s).isDirectory()) n++;
        for (Pastas.Console c : Pastas.Console.values()) if (new File(d, c.pasta + "/" + Pastas.POR_JOGO).isDirectory() || new File(d, c.pasta + "/" + Pastas.JOGOS).isDirectory()) n++;
        return n >= 2;
    }

    /** Apontar a pasta Forja, a que está em volta dela ou uma de dentro dá no mesmo. Sem nenhuma, a que vai ser criada ali */
    public static File acha(File d) {
        for (File x = d; x != null && x.getParentFile() != null; x = x.getParentFile()) {
            if (x.getName().equals(Pastas.APP) && x.getParentFile().getName().equals(Pastas.SISTEMA) && x.getParentFile().getParentFile() != null) return x.getParentFile().getParentFile();
            if (parece(x)) return x;
        }
        File f = new File(d, Pastas.RAIZ);
        if (f.isDirectory() || d.getName().equalsIgnoreCase(Pastas.RAIZ)) return f.isDirectory() ? f : d;
        File[] l = d.listFiles(File::isDirectory);
        File um = null;
        if (l != null) for (File x : l) if (!x.getName().startsWith(".")) { File y = parece(x) ? x : parece(new File(x, Pastas.RAIZ)) ? new File(x, Pastas.RAIZ) : null; if (y != null) { if (um != null) return f; um = y; } }
        return um != null ? um : f;
    }
}
