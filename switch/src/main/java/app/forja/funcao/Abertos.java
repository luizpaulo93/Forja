// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.funcao;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import app.forja.core.Compactado;

/**
 * As cópias abertas dos jogos em .nsz e .xcz, para a função, que só lê .nsp e .xci. Cada uma é feita uma vez e guardada no app, numa pasta com o resumo do nome, do tamanho e da data do arquivo da
 * pessoa: se ele mudar, a cópia é outra. O arquivo dela nunca é tocado, e a cópia que perdeu o dela sai sozinha.
 */
public final class Abertos {
    private Abertos() {}
    private static final String DE = "de.txt", PARTE = "parte";

    /** Uma cópia guardada */
    public static final class Copia { public final File pasta, arquivo, de; Copia(File p, File a, File de) { pasta = p; arquivo = a; this.de = de; } }
    public interface Andou { void andou(File f, long feito, long total); }

    private static File raiz(Context c) { return new File(c.getFilesDir(), "funcoes-dados/abertos"); }
    private static File pasta(Context c, File f) {
        try {
            StringBuilder s = new StringBuilder();
            byte[] b = java.security.MessageDigest.getInstance("SHA-256").digest((f.getName() + "|" + f.length() + "|" + f.lastModified()).getBytes(StandardCharsets.UTF_8));
            for (int i = 0; i < 12; i++) s.append(String.format(Locale.ROOT, "%02x", b[i]));
            return new File(raiz(c), s.toString());
        } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static File arquivo(File pasta) { File[] l = pasta.listFiles(f -> f.isFile() && f.getName().matches("(?i).*\\.(nsp|xci)")); return l == null || l.length == 0 ? null : l[0]; }

    /** O que a função lê no lugar de f: ele mesmo, ou a cópia já aberta. null: ainda é preciso abrir */
    public static File pronto(Context c, File f) {
        File p = pasta(c, f), a = arquivo(p);
        if (a != null) return a;
        return Compactado.eh(f) || comprimidoPorDentro(f) ? null : f;
    }
    /** Há .nsp e .xci com partes comprimidas, apesar do nome. O que não der para ler fica para a função dizer */
    private static boolean comprimidoPorDentro(File f) { try { return Compactado.le(f).compactado(); } catch (IOException e) { return false; } }

    /** Quanto espaço a cópia vai ocupar. O que o arquivo tem de errado sai na exceção, na frase que a pessoa vai ler */
    public static long tamanho(File f) throws IOException { return Compactado.le(f).tamanho(); }
    public static long livre(Context c) { return Math.max(0, c.getFilesDir().getUsableSpace() - (500L << 20)); }   // com o aparelho cheio até a borda nada anda bem

    /** Abre f e guarda a cópia. Parar no meio, ou o aparelho desligar, não deixa cópia pela metade com nome de inteira */
    static File abre(Context c, File f, Andou andou, BooleanSupplier parar) throws IOException {
        File p = pasta(c, f), parte = new File(p, PARTE);
        Compactado k = Compactado.le(f);
        if (k.tamanho() > livre(c)) throw new IOException("Falta espaço no aparelho para abrir " + f.getName() + ".");
        apaga(p);
        if (!p.mkdirs()) throw new IOException("Não consegui criar a pasta da cópia.");
        String nome = f.getName().replaceFirst("\\.[^.]*$", "");
        File fim = new File(p, nome + "." + k.tipo());
        long t = System.nanoTime();
        try {
            Files.write(new File(p, DE).toPath(), f.getPath().getBytes(StandardCharsets.UTF_8));
            k.escreve(parte, Zstd::new, n -> andou.andou(f, n, k.tamanho()), parar);
            if (!parte.renameTo(fim)) throw new IOException("Não consegui guardar a cópia.");
        } catch (IOException | RuntimeException e) {
            apaga(p);
            if (!(e instanceof Compactado.Parou) && livre(c) == 0) throw new IOException("Faltou espaço no aparelho para abrir " + f.getName() + ".", e);
            throw e;
        }
        Log.i("Forja", "aberto: " + f.getName() + ", " + (f.length() >> 20) + " MB em " + (fim.length() >> 20) + " MB, " + (System.nanoTime() - t) / 1_000_000 + " ms");
        return fim;
    }

    /** As cópias guardadas. Não chamar enquanto um jogo abre: o que está pela metade também sai */
    public static List<Copia> todas(Context c) {
        List<Copia> l = new ArrayList<>();
        File[] d = raiz(c).listFiles(File::isDirectory);
        if (d != null) for (File p : d) {
            File a = arquivo(p), de = new File(p, DE);
            try { if (a != null) l.add(new Copia(p, a, new File(new String(Files.readAllBytes(de.toPath()), StandardCharsets.UTF_8)))); } catch (IOException e) { l.add(new Copia(p, a, new File(a.getName()))); }
        }
        l.sort((x, y) -> x.arquivo.getName().compareToIgnoreCase(y.arquivo.getName()));
        return l;
    }
    /** Ao abrir o app, sem nenhum jogo aberto: sai o que ficou pela metade e a cópia de um arquivo que a pessoa apagou ou trocou. Com o cartão fora do aparelho nada sai */
    public static void arruma(Context c) {
        File[] d = raiz(c).listFiles(File::isDirectory);
        if (d == null) return;
        for (File p : d) if (arquivo(p) == null) apaga(p);
        for (Copia x : todas(c)) {
            File onde = x.de.getParentFile();
            String[] l = onde == null ? null : onde.list();
            if (l == null || l.length == 0) continue;   // a pasta não está ao alcance agora
            if (!x.de.isFile() || !pasta(c, x.de).equals(x.pasta)) { Log.i("Forja", "aberto: saiu " + x.arquivo.getName()); apaga(x.pasta); }
        }
    }
    public static void apaga(File p) { File[] l = p.listFiles(); if (l != null) for (File f : l) f.delete(); p.delete(); }
}
