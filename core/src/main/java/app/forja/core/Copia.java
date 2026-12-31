// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Uma cópia que aguenta parar em qualquer ponto, até com o aparelho desligado de repente. Cada arquivo é gravado com outro nome (.jogo.iso.parte), mandado para o disco,
 * lido de volta e comparado; só então ganha o nome dele. Assim, o que tem o nome certo está inteiro. De um arquivo grande que ficou pela metade, a vez seguinte compara
 * o que já foi e continua do primeiro ponto em que não está igual. Os pequenos vão ao disco em lotes, porque um por vez levaria horas.
 */
final class Copia {
    private static final long PEQUENO = 1 << 20, LOTE = 32L << 20;
    private static final int ARQUIVOS = 200;
    static final long TRECHO = 64L << 20;
    interface Antes { void faz() throws IOException; }
    private static final class Um { final File de, t, para; final long hora; final Antes antes; Um(File de, File t, File para, long hora, Antes antes) { this.de = de; this.t = t; this.para = para; this.hora = hora; this.antes = antes; } }

    private final List<Um> lote = new ArrayList<>();
    private long noLote;
    private final byte[] b = new byte[1 << 20], q = new byte[1 << 20];

    static File parte(File para) { return new File(para.getParentFile(), "." + para.getName() + ".parte"); }
    /** Quanto deste arquivo já ficou gravado noutra vez */
    static long adiantado(File para, long tamanho) { long n = parte(para).length(); return n > PEQUENO && tamanho > PEQUENO ? Math.min(n, tamanho) : 0; }

    /** base e total contam cada byte duas vezes: copiar e conferir. antes: o que fazer com o que está no lugar, logo antes da troca de nome. false: a pessoa parou */
    boolean arquivo(File de, File para, long tamanho, Juncao.Andamento a, long base, long total, Antes antes) throws IOException {
        File d = para.getParentFile(), t = parte(para);
        if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar a pasta " + d.getName());
        long hora = de.lastModified(), n = 0;
        try {
            if (tamanho <= PEQUENO) {
                try (FileInputStream in = new FileInputStream(de); FileOutputStream o = new FileOutputStream(t)) { for (int k; (k = in.read(b)) > 0; ) { o.write(b, 0, k); n += k; } }
                if (t.length() != n || de.length() != n) throw mudou(de, t);
                lote.add(new Um(de, t, para, hora, antes)); noLote += n;
                if (lote.size() >= ARQUIVOS || noLote >= LOTE) fecha();
                return true;
            }
            fecha();   // os pequenos não esperam por um arquivo que pode levar minutos
            try (RandomAccessFile in = new RandomAccessFile(de, "r"); RandomAccessFile o = new RandomAccessFile(t, "rw")) {
                long ok = iguais(in, o, 0, Math.min(o.length(), tamanho), x -> a.anda(base + 2 * x, total, de));
                if (ok < 0) return false;
                o.setLength(ok); in.seek(ok); o.seek(ok);
                n = ok;
                for (int k; (k = in.read(b)) > 0; ) {
                    o.write(b, 0, k);
                    if (n / TRECHO != (n + k) / TRECHO) o.getFD().sync();   // e a falta de energia leva só o último trecho
                    n += k;
                    if (!a.anda(base + ok + n, total, de)) { o.getFD().sync(); return false; }
                }
                o.getFD().sync();
                if (o.length() != n || de.length() != n) throw mudou(de, t);
                long c = iguais(in, o, ok, n, x -> a.anda(base + n0(x, tamanho), total, de));
                if (c < 0) return false;
                if (c != n) { t.delete(); throw new IOException("I/O error"); }
            }
        } catch (Mudou e) { throw e; } catch (IOException e) {
            if (tamanho >= (4L << 30) - 1 && n >= (4L << 30) - (2 << 20)) { t.delete(); throw new IOException("o cartão não aceita arquivos de 4 GB ou mais, como " + de.getName() + ". Formate o cartão em exFAT, no próprio aparelho, e copie de novo", e); }
            throw new IOException(de.getName() + ": " + Juncao.porque(e), e);
        }
        poe(new Um(de, t, para, hora, antes));
        return true;
    }
    private static long n0(long x, long tamanho) { return tamanho + x; }
    private static final class Mudou extends IOException { Mudou(String m) { super(m); } }
    private static Mudou mudou(File de, File t) { t.delete(); return new Mudou(de.getName() + " mudou enquanto era copiado"); }

    private interface Segue { boolean anda(long ate); }
    /** Até onde os dois são iguais, de um ponto a outro; -1: a pessoa parou */
    private long iguais(RandomAccessFile x, RandomAccessFile y, long de, long ate, Segue s) throws IOException {
        x.seek(de); y.seek(de);
        for (long n = de; n < ate; ) {
            int k = (int) Math.min(b.length, ate - n);
            x.readFully(b, 0, k); y.readFully(q, 0, k);
            int i = Arrays.mismatch(b, 0, k, q, 0, k);
            if (i >= 0) return n + i;
            n += k;
            if (!s.anda(n)) return -1;
        }
        return ate;
    }

    private void poe(Um u) throws IOException {
        u.t.setLastModified(u.hora);
        if (u.antes != null) u.antes.faz();
        Files.move(u.t.toPath(), u.para.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    /** Os pequenos que esperam: para o disco, conferidos, e só então com o nome deles */
    void fecha() throws IOException {
        if (lote.isEmpty()) return;
        List<Um> l = new ArrayList<>(lote); lote.clear(); noLote = 0;
        boolean foi = false;
        try { foi = Runtime.getRuntime().exec(new String[] {"sync"}).waitFor() == 0; } catch (IOException | InterruptedException e) { /* um por um */ }
        for (Um u : l) {
            try {
                if (!foi) try (RandomAccessFile o = new RandomAccessFile(u.t, "rw")) { o.getFD().sync(); }
                byte[] x = Files.readAllBytes(u.de.toPath());
                if (!Arrays.equals(x, Files.readAllBytes(u.t.toPath()))) { u.t.delete(); throw new IOException("I/O error"); }
                poe(u);
            } catch (IOException e) { throw new IOException(u.de.getName() + ": " + Juncao.porque(e), e); }
        }
    }

    /** Quem desistiu não quer os pedaços: tira os .x.parte de uma pasta */
    static int limpa(File d, int fundo) {
        File[] l = fundo > 40 ? null : d.listFiles();
        int n = 0;
        if (l != null) for (File f : l) if (f.isDirectory()) n += limpa(f, fundo + 1); else if (f.getName().startsWith(".") && f.getName().endsWith(".parte") && f.delete()) n++;
        return n;
    }
}
