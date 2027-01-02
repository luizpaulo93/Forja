// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Um jogo de Switch compactado (.nsz ou .xcz) de volta a .nsp ou .xci, byte a byte como era, para quem só lê esses dois. O arquivo da pessoa só é lido. Cada parte do jogo (NCA) foi
 * guardada sem a cifra e comprimida com zstd, e traz na frente o que é preciso para a refazer (nsz, docs/formats.md, MIT). O nome de cada parte é o começo do SHA-256 dela: é
 * com ele que se confere o resultado.
 */
public final class Compactado {
    private static final int CABECA = 0x4000, PEDACO = 4 << 20, NOMES = 16 << 20;

    /** Quem descomprime: devolve o conteúdo de um fluxo zstd */
    public interface Zstd { InputStream abre(InputStream comprimido) throws IOException; }
    /** Quantos bytes do arquivo novo já estão escritos */
    public interface Andou { void andou(long feito); }
    /** A pessoa saiu no meio */
    public static final class Parou extends IOException { Parou() { super("parou"); } }

    private final File de;
    private final List<Parte> partes = new ArrayList<>();
    private long total;
    private boolean xci;

    private Compactado(File de) { this.de = de; }

    /** Pelo nome: é o que a biblioteca também usa */
    public static boolean eh(File f) { String n = f.getName().toLowerCase(Locale.ROOT); return n.endsWith(".nsz") || n.endsWith(".xcz"); }

    /** Lê só as tabelas. O que não der para ler sai com uma frase para a pessoa */
    public static Compactado le(File f) throws IOException {
        Compactado c = new Compactado(f);
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] m = bytes(r, 0, 4);
            if (igual(m, 0, "PFS0")) { Tabela t = c.tabela(r, 0, r.length()); c.poe(t); }
            else c.cartucho(r);
        } catch (EOFException | IndexOutOfBoundsException e) { throw c.estragado(e.toString()); }
        for (Parte p : c.partes) c.total += p.tam;
        return c;
    }
    /** Tem mesmo alguma parte comprimida. Há .nsp com partes assim, e .nsz sem nenhuma */
    public boolean compactado() { for (Parte p : partes) if (p.ncz != null) return true; return false; }
    public long tamanho() { return total; }
    public String tipo() { return xci ? "xci" : "nsp"; }

    private IOException estragado(String detalhe) { return new IOException(de.getName() + " está danificado ou incompleto. Copie o arquivo de novo.", new IOException(detalhe)); }

    // ---- As tabelas ----

    /** Um pedaço do arquivo novo: bytes prontos, uma cópia do original ou um NCA refeito */
    private static final class Parte { byte[] pronto; long de, tam; Ncz ncz; String nome; }
    private static final class Item { int onde; String nome; long de, tam, novo; Ncz ncz; Tabela dentro; }
    /** PFS0 (nsp) ou HFS0 (xci): uma lista de nomes, lugares e tamanhos, e os arquivos em seguida */
    private static final class Tabela { boolean hfs; byte[] cab; final List<Item> itens = new ArrayList<>(); long novo; boolean mudou; }
    private static final class Faixa { long de, ate; int cifra; byte[] chave, conta; }
    private static final class Ncz { final List<Faixa> faixas = new ArrayList<>(); long nca, dados, fim, bloco; int[] blocos; }

    private Tabela tabela(RandomAccessFile r, long em, long fim) throws IOException {
        byte[] h = bytes(r, em, 0x10);
        Tabela t = new Tabela();
        t.hfs = igual(h, 0, "HFS0");
        if (!t.hfs && !igual(h, 0, "PFS0")) throw estragado("sem tabela em " + em);
        long n = u32(h, 4), nomes = u32(h, 8), um = t.hfs ? 0x40 : 0x18, cab = 0x10 + n * um + nomes;
        if (n > 0x10000 || nomes > NOMES || em + cab > fim) throw estragado("tabela com " + n + " nomes");
        t.cab = bytes(r, em, (int) cab);
        int la = (int) (0x10 + n * um);
        for (int i = 0; i < n; i++) {
            Item x = new Item();
            x.onde = (int) (0x10 + i * um);
            long o = u64(t.cab, x.onde); x.tam = u64(t.cab, x.onde + 8);
            long nome = u32(t.cab, x.onde + 16);
            if (o < 0 || x.tam < 0 || nome >= nomes || o > fim || x.tam > fim - em - cab - o) throw estragado("fora do arquivo: " + i);
            x.de = em + cab + o; x.novo = x.tam;
            int a = la + (int) nome, b = a;
            while (b < t.cab.length && t.cab[b] != 0) b++;
            x.nome = new String(t.cab, a, b - a, StandardCharsets.UTF_8);
            if (x.nome.toLowerCase(Locale.ROOT).endsWith(".ncz")) {
                x.ncz = ncz(r, x.de, x.tam, x.nome); x.novo = x.ncz.nca; t.mudou = true;
                t.cab[b - 1] = (byte) (t.cab[b - 1] == 'Z' ? 'A' : 'a');   // o mesmo nome, agora .nca
                x.nome = x.nome.substring(0, x.nome.length() - 1) + "a";
            }
            t.itens.add(x);
        }
        arruma(t);
        return t;
    }
    /** Os lugares e os tamanhos novos, um arquivo atrás do outro */
    private static void arruma(Tabela t) {
        ByteBuffer b = ByteBuffer.wrap(t.cab).order(ByteOrder.LITTLE_ENDIAN);
        long o = 0;
        for (Item x : t.itens) { b.putLong(x.onde, o); b.putLong(x.onde + 8, x.novo); o += x.novo; }
        t.novo = t.cab.length + o;
    }
    private void poe(Tabela t) {
        pronto(t.cab);
        for (Item x : t.itens) {
            if (x.dentro != null) { poe(x.dentro); continue; }
            Parte p = new Parte(); p.de = x.de; p.tam = x.novo; p.ncz = x.ncz; p.nome = x.nome;
            if (p.tam > 0) partes.add(p);
        }
    }
    private void pronto(byte[] b) { Parte p = new Parte(); p.pronto = b; p.tam = b.length; partes.add(p); }

    /** Um cartucho: um cabeçalho, uma tabela com as partes dele (secure, normal...) e, em cada uma, outra tabela com os NCA */
    private void cartucho(RandomAccessFile r) throws IOException {
        xci = true;
        long em = -1;
        for (long x : new long[] {0, 0x1000}) if (em < 0 && r.length() >= x + 0x200 && igual(bytes(r, x + 0x100, 4), 0, "HEAD")) em = x;   // algumas cópias trazem um bloco do cartucho antes
        if (em < 0) throw new IOException(de.getName() + " não é uma cópia de jogo que o app consiga ler.");
        byte[] h = bytes(r, em, 0x200);
        long hfs = u64(h, 0x130), fim = r.length();
        if (hfs < 0x200 || hfs > 64 << 20 || em + hfs > fim) throw estragado("tabela em " + hfs);
        Tabela raiz = tabela(r, em + hfs, fim);
        ByteBuffer c = ByteBuffer.wrap(raiz.cab).order(ByteOrder.LITTLE_ENDIAN);
        for (Item x : raiz.itens) {
            if (x.tam < 0x10 || !igual(bytes(r, x.de, 4), 0, "HFS0")) continue;
            Tabela t = tabela(r, x.de, x.de + x.tam);
            if (!t.mudou) continue;
            x.dentro = t; x.novo = t.novo;
            int n = (int) u32(raiz.cab, x.onde + 0x14);
            if (raiz.hfs && n > 0 && n <= t.cab.length) { c.position(x.onde + 0x20); c.put(sha(t.cab, n)); }
        }
        arruma(raiz);
        byte[] antes = bytes(r, 0, (int) (em + hfs));
        if (u64(h, 0x138) == raiz.cab.length) System.arraycopy(sha(raiz.cab, raiz.cab.length), 0, antes, (int) em + 0x140, 32);
        pronto(antes); poe(raiz);
    }

    private Ncz ncz(RandomAccessFile r, long em, long tam, String nome) throws IOException {
        if (tam < CABECA + 0x10) throw estragado(nome + " curto");
        byte[] h = bytes(r, em + CABECA, 0x10);
        long n = u64(h, 8);
        if (!igual(h, 0, "NCZSECTN")) throw estragado(nome + " sem NCZSECTN");
        if (n <= 0 || n > 0x10000 || CABECA + 0x10 + 0x40 * n > tam) throw estragado(nome + " com " + n + " faixas");
        byte[] t = bytes(r, em + CABECA + 0x10, (int) (0x40 * n));
        Ncz z = new Ncz();
        long ate = CABECA;
        for (int i = 0; i < n; i++) {
            int a = i * 0x40;
            Faixa f = new Faixa();
            f.de = u64(t, a); long k = u64(t, a + 8), q = u64(t, a + 16);
            if (k == 0) continue;
            if (f.de < 0 || k < 0 || f.de + k < 0 || q < 1 || q > 6) throw estragado(nome + " com uma faixa ruim");
            f.ate = f.de + k; f.cifra = (int) q;
            f.chave = java.util.Arrays.copyOfRange(t, a + 0x20, a + 0x30); f.conta = java.util.Arrays.copyOfRange(t, a + 0x30, a + 0x38);
            if (z.faixas.isEmpty() && f.de > CABECA) { Faixa v = new Faixa(); v.de = CABECA; v.ate = f.de; v.cifra = 1; z.faixas.add(v); ate = f.de; }   // antes da primeira, sem cifra
            if (!z.faixas.isEmpty() && f.de != ate) throw estragado(nome + " com um buraco em " + ate);
            z.faixas.add(f); ate = f.ate;
        }
        if (ate <= CABECA) throw estragado(nome + " vazio");
        z.nca = ate;
        long p = CABECA + 0x10 + 0x40 * n;
        byte[] b = p + 0x18 <= tam ? bytes(r, em + p, 0x18) : new byte[0x18];
        if (igual(b, 0, "NCZBLOCK")) {
            int exp = b[11] & 0xff; long quantos = u32(b, 12), corpo = u64(b, 16);
            if (b[8] != 2 || b[9] != 1 || exp < 9 || exp > 28) throw new IOException(de.getName() + " foi compactado de um jeito que o app não lê. Compacte de novo com as opções padrão do nsz, ou use o arquivo sem compactar.");
            z.bloco = 1L << exp;
            if (corpo != z.nca - CABECA || quantos != (corpo + z.bloco - 1) / z.bloco || p + 0x18 + 4 * quantos > tam) throw estragado(nome + " com a tabela de blocos ruim");
            byte[] l = bytes(r, em + p + 0x18, (int) (4 * quantos));
            z.blocos = new int[(int) quantos];
            for (int i = 0; i < quantos; i++) { long k = u32(l, 4 * i); if (k == 0 || k > z.bloco) throw estragado(nome + ", bloco " + i); z.blocos[i] = (int) k; }
            p += 0x18 + 4 * quantos;
        }
        z.dados = em + p; z.fim = em + tam;
        return z;
    }

    // ---- O arquivo novo ----

    /** Escreve o arquivo aberto. Quem chama escreve num nome provisório e só depois o troca: um arquivo pela metade nunca fica com o nome certo */
    public void escreve(File para, Zstd zstd, Andou andou, BooleanSupplier parar) throws IOException {
        try (FileInputStream in = new FileInputStream(de); FileOutputStream out = new FileOutputStream(para); Tubo t = new Tubo(out.getChannel(), andou, parar)) {
            for (Parte p : partes) {
                if (p.pronto != null) { t.tudo(new ByteArrayInputStream(p.pronto), p.tam, null, null); continue; }
                FileChannel c = in.getChannel();
                if (p.ncz == null) { c.position(p.de); t.tudo(in, p.tam, null, null); continue; }
                MessageDigest d = sha();
                c.position(p.de); t.tudo(in, CABECA, null, d);
                Cifra f = new Cifra(p.ncz);
                c.position(p.ncz.dados);
                InputStream cru = new Ate(in, p.ncz.fim - p.ncz.dados);
                if (p.ncz.blocos == null) try (InputStream x = zstd.abre(cru)) { t.tudo(x, p.ncz.nca - CABECA, f, d); }
                else try (InputStream x = new Blocos(cru, p.ncz, zstd)) { t.tudo(x, p.ncz.nca - CABECA, f, d); }
                t.seca();
                String s = Hexa.de(d.digest());
                if (p.nome.matches("(?i)[0-9a-f]{32}\\..*") && !s.regionMatches(true, 0, p.nome, 0, 32)) throw estragado(p.nome + " deu " + s);
            }
            t.seca();
            out.getChannel().force(false);
        } catch (Leitura | EOFException e) { throw estragado(e.toString()); }
    }
    private static final class Leitura extends IOException { Leitura(Exception e) { super(String.valueOf(e), e); } }

    private static final class Hexa { static String de(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x)); return s.toString(); } }

    /** Só até aqui, e sem fechar o que está por baixo */
    private static final class Ate extends InputStream {
        private final InputStream in; private long falta;
        Ate(InputStream in, long falta) { this.in = in; this.falta = falta; }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 1 ? -1 : b[0] & 0xff; }
        @Override public int read(byte[] b, int o, int n) throws IOException { if (falta <= 0) return -1; int k = in.read(b, o, (int) Math.min(n, falta)); if (k > 0) falta -= k; return k; }
    }
    /** A forma em blocos: cada um sozinho, ou cru quando comprimir não valeu a pena */
    private static final class Blocos extends InputStream {
        private final InputStream in; private final Ncz z; private final Zstd zstd;
        private int i; private long falta; private InputStream agora; private byte[] b = new byte[0];
        Blocos(InputStream in, Ncz z, Zstd zstd) { this.in = in; this.z = z; this.zstd = zstd; }
        @Override public int read() throws IOException { byte[] x = new byte[1]; return read(x, 0, 1) < 1 ? -1 : x[0] & 0xff; }
        @Override public int read(byte[] para, int o, int n) throws IOException {
            if (falta == 0) {
                if (agora != null) { agora.close(); agora = null; }
                if (i == z.blocos.length) return -1;
                int k = z.blocos[i]; falta = Math.min(z.bloco, z.nca - CABECA - i * z.bloco); i++;
                if (b.length < k) b = new byte[k];
                enche(in, b, k);
                agora = new ByteArrayInputStream(b, 0, k);
                if (k < falta) agora = zstd.abre(agora);
            }
            int k = agora.read(para, o, (int) Math.min(n, falta));
            if (k <= 0) throw new EOFException("bloco " + (i - 1));
            falta -= k;
            return k;
        }
        @Override public void close() throws IOException { if (agora != null) agora.close(); }
    }

    /** Devolve a cifra a um NCA, na ordem em que ele é escrito */
    private static final class Cifra {
        private final List<Faixa> l; private int i = -1; private long em = CABECA; private Cipher c;
        Cifra(Ncz z) { l = z.faixas; }
        void faz(byte[] b, int n) throws GeneralSecurityException {
            for (int o = 0; o < n; ) {
                while (i < 0 || l.get(i).ate <= em) {
                    Faixa f = l.get(++i);
                    c = null;
                    if (f.ate <= em || f.cifra != 3 && f.cifra != 4) continue;
                    byte[] iv = ByteBuffer.allocate(16).put(f.conta).putLong(em >> 4).array();
                    c = Cipher.getInstance("AES/CTR/NoPadding");
                    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(f.chave, "AES"), new IvParameterSpec(iv));
                    int pula = (int) (em & 15);
                    if (pula > 0) c.update(new byte[pula], 0, pula, new byte[16], 0);
                }
                int k = (int) Math.min(n - o, l.get(i).ate - em);
                if (c != null && c.update(b, o, k, b, o) != k) throw new GeneralSecurityException("a cifra guardou bytes");
                o += k; em += k;
            }
        }
    }

    /** Descomprime numa linha, cifra noutra, e confere e escreve em mais duas: o disco e a conta não esperam um pelo outro */
    private static final class Tubo implements Closeable {
        private static final int QUANTOS = 6;
        private final ArrayBlockingQueue<byte[]> livres = new ArrayBlockingQueue<>(QUANTOS);
        private final ExecutorService cifra = linha("forja-cifra"), conta = linha("forja-confere"), disco = linha("forja-escreve");
        private final FileChannel out; private final Andou andou; private final BooleanSupplier parar;
        private volatile Throwable erro; private volatile long feito;
        Tubo(FileChannel out, Andou andou, BooleanSupplier parar) { this.out = out; this.andou = andou; this.parar = parar; for (int i = 0; i < QUANTOS; i++) livres.add(new byte[PEDACO]); }
        private static ExecutorService linha(String nome) { return Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, nome); t.setDaemon(true); return t; }); }

        private byte[] livre() throws IOException {
            try { byte[] b = livres.take(); if (erro != null) { livres.add(b); throw erro(); } return b; } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new Parou(); }
        }
        private IOException erro() { Throwable e = erro; return e instanceof IOException ? (IOException) e : new IOException("Não consegui escrever o arquivo aberto.", e); }
        void tudo(InputStream in, long quanto, Cifra f, MessageDigest d) throws IOException {
            while (quanto > 0) {
                if (parar.getAsBoolean()) throw new Parou();
                byte[] b = livre();
                int n = (int) Math.min(b.length, quanto);
                try { enche(in, b, n); } catch (IOException | RuntimeException e) { livres.add(b); throw new Leitura(e); }
                quanto -= n;
                AtomicInteger falta = new AtomicInteger(2);
                Runnable solta = () -> { if (falta.decrementAndGet() == 0) livres.add(b); };
                cifra.execute(() -> {
                    tenta(() -> { if (f != null) f.faz(b, n); });
                    conta.execute(() -> { tenta(() -> { if (d != null) d.update(b, 0, n); }); solta.run(); });
                    disco.execute(() -> { tenta(() -> { ByteBuffer x = ByteBuffer.wrap(b, 0, n); while (x.hasRemaining()) out.write(x); feito += n; }); solta.run(); });
                });
                andou.andou(feito);
            }
        }
        private interface Passo { void faz() throws Exception; }
        private void tenta(Passo p) { if (erro == null) try { p.faz(); } catch (Throwable e) { erro = e; } }
        /** Espera tudo o que foi mandado chegar ao fim */
        void seca() throws IOException {
            List<byte[]> l = new ArrayList<>();
            try { for (int i = 0; i < QUANTOS; i++) l.add(livres.take()); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new Parou(); } finally { livres.addAll(l); }
            if (erro != null) throw erro();
            andou.andou(feito);
        }
        @Override public void close() { erro = erro == null ? new Parou() : erro; for (ExecutorService x : new ExecutorService[] {cifra, conta, disco}) { x.shutdown(); try { x.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } } }
    }

    // ---- Miudezas ----

    private static void enche(InputStream in, byte[] b, int n) throws IOException { for (int o = 0; o < n; ) { int k = in.read(b, o, n - o); if (k <= 0) throw new EOFException("faltam " + (n - o) + " bytes"); o += k; } }
    private static byte[] bytes(RandomAccessFile r, long em, int n) throws IOException { byte[] b = new byte[n]; r.seek(em); r.readFully(b); return b; }
    private static boolean igual(byte[] b, int o, String s) { for (int i = 0; i < s.length(); i++) if (b[o + i] != s.charAt(i)) return false; return true; }
    private static long u32(byte[] b, int o) { return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt(o) & 0xffffffffL; }
    private static long u64(byte[] b, int o) { return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getLong(o); }
    private static MessageDigest sha() { try { return MessageDigest.getInstance("SHA-256"); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    private static byte[] sha(byte[] b, int n) { MessageDigest d = sha(); d.update(b, 0, n); return d.digest(); }
}
