// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.forja.core.CartaoPs2;
import app.forja.core.Historico;
import app.forja.core.Historico.Registro;
import app.forja.core.Pastas;
import app.forja.core.SyncPs2;
import dev.peanuts.app.DefaultSaves;
import dev.peanuts.app.SavesSwitch;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.Toasts;

/**
 * Os saves de todos os jogos, de todos os consoles, entre aparelhos. Uma passada, ao abrir o app e ao voltar de um jogo: guarda no histórico (Forja/Saves) o que
 * mudou, junta os arquivos savesforja-*.zip que achar, põe em cada jogo daqui o save mais recente e atualiza o arquivo do lugar de sincronização. Nada é feito
 * com o jogo aberto, e nenhum save sai do histórico sem a pessoa mandar.
 */
final class SavesForja {
    private SavesForja() {}

    /** Uma troca de cartão de PS2 e a abertura de um jogo de PS2 nunca ao mesmo tempo */
    static final Object PS2 = new Object();
    private static final String VERSAO_PS2 = "ARMSX2 3.0.3";
    private static final Pattern SERIAL = Pattern.compile("[A-Z]{4}-\\d{5}");
    private static final Pattern ESTADO = Pattern.compile("([A-Z]{4}-\\d{5}) (\\([0-9A-Fa-f]{8}\\)\\.[0-9A-Za-z]{1,8})\\.p2s");

    static volatile String fazendo;   // o que a passada está fazendo, para a página
    static volatile String erro;      // o último problema, em palavras
    private static volatile boolean outra, rodando;
    private static long ultima;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("forja_saves", Context.MODE_PRIVATE); }
    static File pasta() { return new File(Forja.PASTAS.raiz, Pastas.SAVES); }
    private static Historico meu;
    /** Um só: ele guarda o que leu da pasta, e cada passada lê de novo */
    static synchronized Historico historico() { if (meu == null || !meu.raiz().equals(pasta())) meu = new Historico(pasta()); return meu; }

    static synchronized Historico.Aparelho aparelho(Context c) {
        String id = p(c).getString("aparelho", null);
        if (id == null) {
            byte[] b = new byte[4]; new SecureRandom().nextBytes(b);
            id = String.format(Locale.ROOT, "%02x%02x%02x%02x", b[0], b[1], b[2], b[3]);
            p(c).edit().putString("aparelho", id).commit();
        }
        String nome = android.provider.Settings.Global.getString(c.getContentResolver(), android.provider.Settings.Global.DEVICE_NAME);
        return new Historico.Aparelho(nome == null || nome.trim().isEmpty() ? Build.MANUFACTURER + " " + Build.MODEL : nome, id, relogioCerto(c), java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000);
    }

    /** Dois aparelhos só se comparam pela hora quando os dois a acertam sozinhos */
    private static boolean relogioCerto(Context c) {
        try { return Math.abs(android.os.SystemClock.currentNetworkTimeClock().millis() - System.currentTimeMillis()) < 60_000; } catch (RuntimeException e) { /* sem internet desde que ligou */ }
        return android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.AUTO_TIME, 1) == 1;
    }

    // ---- O que há neste aparelho ----

    /** Um save de um jogo daqui: de onde se lê e como se troca */
    static abstract class Local {
        final String item, jogo, quem; final boolean aqui;
        Local(String item, String jogo, String quem, boolean aqui) { this.item = item; this.jogo = jogo; this.quem = quem; this.aqui = aqui; }
        abstract Map<String, File> arquivos() throws IOException;
        abstract boolean aberto();
        abstract void entra(File de, File trabalho) throws IOException;
        long jogado() { return 0; }
        void jogado(long ms) { }
        String versao() { return ""; }
    }

    private static final class DePs2 extends Local {
        final Context c; final String serial, nome; final File alvo;   // alvo: o arquivo do núcleo
        DePs2(Context c, String item, String jogo, String serial, String nome, File alvo, boolean aqui) { super(item, jogo, null, aqui); this.c = c; this.serial = serial; this.nome = nome; this.alvo = alvo; }
        boolean cartao() { return item.endsWith("/cartao") || serial == null; }
        @Override Map<String, File> arquivos() { return !alvo.isFile() || cartao() && CartaoPs2.vazio(alvo) ? Collections.emptyMap() : Collections.singletonMap(nome, alvo); }
        @Override boolean aberto() { return Partida.abrindo || Forja.ps2Aberto(c) || Forja.prefs(c).getString("ps2_aberto", null) != null; }
        @Override void entra(File de, File trabalho) throws IOException {
            File f = new File(de, nome);
            if (!f.isFile()) { File[] l = de.listFiles(File::isFile); if (l == null || l.length != 1) throw new IOException("o save guardado não é um cartão"); f = l[0]; }
            synchronized (PS2) {
                if (aberto()) throw new IOException("o jogo está aberto");
                poe(f, alvo);
                File d = serial == null ? null : Forja.PASTAS.achar(Pastas.Console.PS2, serial);   // a cópia que fica na pasta do jogo
                if (d != null && !item.endsWith(SyncPs2.PONTO)) { File s = new File(d, Pastas.SAVES); poe(f, item.endsWith("/cartao") ? new File(s, SyncPs2.CARTAO) : new File(s, SyncPs2.ESTADOS + "/" + alvo.getName())); }
            }
        }
        private static void poe(File de, File para) throws IOException {
            File d = para.getParentFile();
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d);
            File t = new File(d, "." + para.getName() + ".parte");
            try {
                try (InputStream in = new FileInputStream(de); FileOutputStream o = new FileOutputStream(t)) { copia(in, o); o.getFD().sync(); }
                t.setLastModified(de.lastModified());
                Files.move(t.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally { t.delete(); }
        }
        @Override long jogado() { return serial == null ? 0 : JogosPs2.tempo(c, serial); }
        @Override String versao() { return VERSAO_PS2; }
    }

    private static final class DeSwitch extends Local {
        final Context c; final SavesSwitch.Save s; final File marca;
        DeSwitch(Context c, SavesSwitch.Save s, File marca) { super("switch/" + s.titulo + "/" + s.parte(), s.nome, s.quem, s.aqui); this.c = c; this.s = s; this.marca = marca; }
        @Override Map<String, File> arquivos() throws IOException { return SavesSwitch.arquivos(s, marca); }
        @Override boolean aberto() { return SavesSwitch.emUso(s); }
        @Override void entra(File de, File trabalho) throws IOException { SavesSwitch.entra(c, s, de, trabalho); }
        @Override long jogado() { return SavesSwitch.jogado(c, s.titulo); }
    }

    private static final Map<String, String> NOMES_PS2 = new java.util.concurrent.ConcurrentHashMap<>();
    /** O nome de um jogo de PS2 pelo código, sem depender da lista de jogos, que pode ainda não ter sido lida; o próprio código se ninguém o conhece */
    private static String nomePs2(Context c, String serial) {
        String s = NOMES_PS2.get(serial);
        if (s != null) return s;
        try (java.io.Reader r = new java.io.InputStreamReader(c.getAssets().open("GameIndex.yaml"), java.nio.charset.StandardCharsets.UTF_8)) {
            s = app.forja.core.TitulosPs2.ler(r, Collections.singleton(serial)).get(serial);
        } catch (IOException e) { Log.w(Forja.TAG, "GameIndex: " + e); return serial; }
        if (s == null || s.isEmpty()) s = serial;
        NOMES_PS2.put(serial, s);
        return s;
    }

    static List<Local> locais(Context c) throws IOException {
        List<Local> out = new ArrayList<>();
        File marca = new File(c.getFilesDir(), "pasta-vazia");
        if (!marca.isFile()) Files.write(marca.toPath(), new byte[0]);
        List<SavesSwitch.Save> sw = SavesSwitch.lista(c);
        Set<String> tem = new HashSet<>();
        for (SavesSwitch.Save s : sw) { DeSwitch d = new DeSwitch(c, s, marca); if (tem.add(d.item)) out.add(d); }
        for (String i : historico().itens()) if (i.startsWith("switch/") && !tem.contains(i)) {   // de um usuário que ainda não existe aqui
            String[] q = i.split("/");
            if (!q[2].matches("[0-9a-f]{32}")) continue;
            for (SavesSwitch.Save s : sw) if (s.titulo.equals(q[1]) && s.parte().equals("principal")) {
                Registro r = historico().vale(i);
                out.add(new DeSwitch(c, SavesSwitch.outro(s, q[2], r == null ? "" : r.quem), marca));
                break;
            }
        }
        File dados = Forja.PASTAS.dadosPs2(), cartoes = new File(dados, "memcards"), estados = new File(dados, "sstates");
        Map<String, String> nomes = new TreeMap<>();
        for (JogosPs2.Jogo j : JogosPs2.lista) if (j.serial != null && SERIAL.matcher(j.serial.toUpperCase(Locale.ROOT)).matches()) nomes.put(j.serial.toUpperCase(Locale.ROOT), j.nome);
        Set<String> daqui = new HashSet<>(nomes.keySet());
        File[] l = cartoes.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".ps2") && !n.startsWith("."));
        if (l != null) for (File f : l) {
            String n = f.getName().substring(0, f.getName().length() - 4);
            if (!f.isFile()) continue;
            if (SERIAL.matcher(n).matches()) { if (!nomes.containsKey(n)) nomes.put(n, nomePs2(c, n)); }   // o jogo saiu, ou a lista ainda não foi lida, e o cartão ficou: guarda também
            else if (n.matches("[A-Za-z0-9 ._()-]{1,60}") && !n.contains("..")) out.add(new DePs2(c, "ps2/Cartao comum/" + n, "Cartão de memória " + n, null, f.getName(), f, true));
        }
        for (Map.Entry<String, String> e : nomes.entrySet())
            out.add(new DePs2(c, "ps2/" + e.getKey() + "/cartao", e.getValue(), e.getKey(), SyncPs2.CARTAO, new File(cartoes, SyncPs2.cartao(e.getKey())), daqui.contains(e.getKey())));
        Set<String> est = new TreeSet<>();
        String[] le = estados.list();
        if (le != null) Collections.addAll(est, le);
        for (String i : historico().itens()) { String[] q = i.split("/"); if (i.startsWith("ps2/") && q[2].startsWith("estado ")) est.add(q[1] + " " + q[2].substring(7) + ".p2s"); }
        for (String n : est) {
            Matcher m = ESTADO.matcher(n);
            if (m.matches() && nomes.containsKey(m.group(1)))
                out.add(new DePs2(c, "ps2/" + m.group(1) + "/estado " + m.group(2), nomes.get(m.group(1)), m.group(1), n, new File(estados, n), daqui.contains(m.group(1))));
        }
        SavesMais.soma(c, out);
        return out;
    }

    static boolean estado(String item) { return item.contains("/estado "); }

    // ---- A passada ----

    /** Ao abrir o app e ao voltar para ele. forca: agora, mesmo que a última tenha acabado de rodar */
    static void passa(Context c, boolean forca) {
        if (!Forja.acesso()) return;
        Context app = c.getApplicationContext();
        long t = android.os.SystemClock.elapsedRealtime();
        synchronized (SavesForja.class) {
            if (rodando) { if (forca) outra = true; return; }
            if (!forca && ultima != 0 && t - ultima < 20_000) return;
            rodando = true;
        }
        FILA.execute(() -> {
            try {
                do { outra = false; uma(app); } while (outra);
            } finally {
                fazendo = null; ultima = android.os.SystemClock.elapsedRealtime(); rodando = false;
                Forja.mudou();
            }
        });
    }
    private static final java.util.concurrent.ExecutorService FILA = java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "forja-saves"));
    static void depois(Runnable r) { FILA.execute(r); }

    private static void diz(String s) { fazendo = s; Forja.mudou(); }

    /** Antes de trocar a pasta de lugar, nesta mesma fila: o que há em cada jogo entra no histórico. Com um save que não deu para guardar, a troca não começa */
    static void guardaTudo(Context c) throws IOException, InterruptedException {
        for (int i = 0; i < 300 && !(JogosPs2.varreu && JogosMais.varreu); i++) Thread.sleep(100);
        ForjaSwitch.leSemTela(c);
        erro = null;
        arruma(c);
        guarda(c);
        String e = erro;
        if (e != null) throw new IOException(e.endsWith(".") ? e.substring(0, e.length() - 1) : e);
    }

    private static void uma(Context c) {
        try {
            for (int i = 0; i < 100 && !(JogosPs2.varreu && JogosMais.varreu); i++) Thread.sleep(100);   // a lista de jogos de PS2 ainda está sendo lida
            ForjaSwitch.leSemTela(c);   // sem isto, abrindo na aba de outro console, os saves do Switch ficariam de fora
            erro = null;
            arruma(c);
            diz("Guardando os saves…");
            guarda(c);
            Set<Registro> novos = new LinkedHashSet<>();
            diz("Procurando arquivos de saves…");
            novos.addAll(procura(c));
            doOutroLugar();
            novos.addAll(remoto(c));
            conta(c);
            List<String> jogos = recebe(c);
            if (!jogos.isEmpty()) avisa(c, jogos.size() == 1 ? "Save mais recente de " + jogos.get(0) + " pronto para jogar" : "Saves mais recentes prontos: " + String.join(", ", jogos));
            else if (!novos.isEmpty()) Log.i(Forja.TAG, novos.size() + " save(s) novos no histórico");
            sincroniza(c);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (IOException | RuntimeException e) { falhou("Saves: " + e.getMessage(), e); }
    }

    /** O que chegou na pasta Saves desde a última vez, copiado de outro aparelho ou deixado por um Forja até o 0.1.8 */
    private static void arruma(Context c) throws IOException {
        Historico h = historico();
        diz("Lendo a pasta Saves…");
        File velhos = new File(Forja.PASTAS.app(), ANTIGOS);
        try { int n = h.converte(velhos); if (n > 0) Log.i(Forja.TAG, n + " save(s) na pasta de cada jogo; a cópia de antes está em " + velhos); }
        catch (IOException | RuntimeException e) { falhou("Os saves guardados ainda não foram para a pasta nova: " + e.getMessage() + ". Nenhum foi perdido; o app tenta de novo depois.", e); }
        h.nomeia(s -> SERIAL.matcher(s).matches() ? nomePs2(c, s) : null);
        h.arruma();
        int n = 0;
        for (String i : h.itens()) n += h.lista(i).size();
        if (n != p(c).getInt("total", 0)) p(c).edit().putInt("total", n).putBoolean("mudou", true).commit();
        for (File f : h.semValor()) Log.w(Forja.TAG, "save que não chegou inteiro: " + f);
    }
    static final String ANTIGOS = "Saves antigos";

    private static void falhou(String m, Exception e) { Log.w(Forja.TAG, m, e); erro = m; Forja.mudou(); }
    private static void avisa(Context c, String s) { Forja.TELA.post(() -> Toasts.makeText(c, s, Toast.LENGTH_LONG).show()); }

    private static String marca(Map<String, File> m) {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, File> e : new TreeMap<>(m).entrySet()) s.append(e.getKey()).append(':').append(e.getValue().length()).append(':').append(e.getValue().lastModified()).append('|');
        return Integer.toHexString(s.toString().hashCode()) + "." + s.length();
    }

    /** O que mudou nos jogos fechados entra no histórico. Um jogo que não dá para ler agora fica para a próxima, sem parar os outros */
    private static void guarda(Context c) throws IOException {
        Historico h = historico();
        for (Local l : locais(c)) {
            if (l.aberto()) continue;
            try {
                Map<String, File> m = l.arquivos();
                if (m.isEmpty()) continue;
                String base = p(c).getString("base " + l.item, null), antes = p(c).getString("marca " + l.item, null), agora = marca(m);
                // com o arquivo do save de agora perdido ou estragado numa cópia, ele é guardado outra vez
                if (base != null && agora.equals(antes) && !h.sumiu(l.item, base)) continue;
                if (l.aberto()) continue;
                Registro r = h.guarda(l.item, l.jogo, l.quem, m, base, aparelho(c), l.jogado(), l.versao(), "jogo", System.currentTimeMillis());
                SharedPreferences.Editor e = p(c).edit().putString("marca " + l.item, agora);
                if (r != null) { e.putString("base " + l.item, r.chave); if (!r.chave.equals(base)) e.putBoolean("mudou", true); }
                e.commit();
            } catch (IOException | RuntimeException e) { falhou("O save de " + l.jogo + " não foi guardado: " + e.getMessage(), e); }
        }
    }

    /** Em cada jogo daqui, o save mais recente. Devolve os jogos em que ele entrou */
    private static List<String> recebe(Context c) throws IOException {
        Historico h = historico();
        List<String> out = new ArrayList<>();
        Map<String, Duvida> ds = new TreeMap<>();
        for (Local l : locais(c)) {
            if (!l.aqui) continue;
            List<Registro> d = h.duvida(l.item, System.currentTimeMillis());
            if (!d.isEmpty()) {   // a hora não diz qual é o último: ninguém entra até a pessoa escolher
                Duvida x = ds.computeIfAbsent(l.item.substring(0, l.item.lastIndexOf('/') + 1), k -> new Duvida(k, l.jogo));
                for (Registro r : d) { Registro y = x.de.get(r.aparelhoId); if (y == null || estado(y.item) && !estado(r.item)) x.de.put(r.aparelhoId, r); }
                continue;
            }
            if (l.aberto()) continue;
            File trabalho = new File(l instanceof DeSwitch ? c.getExternalFilesDir(null) : c.getCacheDir(), "forja-save");
            try {
                Map<String, File> m = l.arquivos();
                String base = p(c).getString("base " + l.item, null);
                if (!m.isEmpty() && (base == null || !marca(m).equals(p(c).getString("marca " + l.item, null)))) continue;   // mudou depois de guardado: na próxima passada
                Registro r = h.entra(l.item, base, m.isEmpty());
                if (r == null) continue;
                if (estado(l.item) && !r.versao.equals(l.versao())) {   // um estado de outra versão do núcleo pode não abrir: fica na lista, e o jogo abre pelo save
                    if (!r.chave.equals(p(c).getString("outra " + l.item, null))) { p(c).edit().putString("outra " + l.item, r.chave).commit(); avisa(c, "O ponto exato de " + l.jogo + " veio de outra versão do Forja. O jogo continua pelo save dele"); }
                    continue;
                }
                diz("Colocando o save de " + l.jogo + "…");
                SavesSwitch.apaga(trabalho);
                File de = new File(trabalho, "de");
                if (!de.mkdirs()) throw new IOException("não consegui criar " + de);
                h.extrai(r, de);
                l.entra(de, trabalho);
                p(c).edit().putString("base " + l.item, r.chave).putString("marca " + l.item, marca(l.arquivos())).commit();
                if (r.jogado > l.jogado() && l instanceof DePs2 && ((DePs2) l).serial != null) JogosPs2.tempo(c, ((DePs2) l).serial, r.jogado);
                if (r.jogado > l.jogado()) l.jogado(r.jogado);
                if (!out.contains(l.jogo)) out.add(l.jogo);
                Log.i(Forja.TAG, l.item + ": entrou o save " + r.chave + " de " + r.aparelho);
            } catch (IOException | RuntimeException e) { falhou("O save de " + l.jogo + " não entrou: " + e.getMessage() + ". O que estava no jogo continua lá.", e); }
            finally { SavesSwitch.apaga(trabalho); }
        }
        duvidas = ds;
        return out;
    }

    /** Dois aparelhos com saves separados do mesmo jogo, e um relógio em que não dá para confiar */
    static final class Duvida { final String jogo, nome; final Map<String, Registro> de = new TreeMap<>(); Duvida(String jogo, String nome) { this.jogo = jogo; this.nome = nome; } }
    static volatile Map<String, Duvida> duvidas = Collections.emptyMap();

    /** A pessoa disse de qual aparelho continuar: vale para o save e para o ponto exato do jogo, e os outros continuam na lista. Devolve por que não, ou null */
    static String escolhe(Context c, Duvida d, Registro escolhido) throws IOException {
        for (Local l : locais(c)) if (l.item.startsWith(d.jogo) && l.aberto()) return "O jogo está aberto. Feche o jogo e tente de novo.";
        guarda(c);
        Historico h = historico();
        for (String i : h.itens()) if (i.startsWith(d.jogo)) {
            List<Registro> l = h.duvida(i, System.currentTimeMillis());
            for (Registro r : l) if (r.aparelhoId.equals(escolhido.aparelhoId)) { h.volta(r, noJogo(c, i), aparelho(c), System.currentTimeMillis()); break; }
        }
        mudou(c);
        erro = null;
        recebe(c);
        if (erro == null) Partida.voltouA(c, escolhido.item);
        return erro;
    }

    /** O registro com que o jogo daqui está, para a lista marcar */
    static String noJogo(Context c, String item) { return p(c).getString("base " + item, null); }
    static void mudou(Context c) { p(c).edit().putBoolean("mudou", true).commit(); passa(c, true); }

    /** Voltar a um save da lista: ele vira o mais recente e entra no jogo. Devolve por que não, ou null */
    static String volta(Context c, Registro r) throws IOException {
        for (Local l : locais(c)) if (l.item.equals(r.item) && l.aberto()) return "O jogo está aberto. Feche o jogo e tente de novo.";
        guarda(c);
        historico().volta(r, noJogo(c, r.item), aparelho(c), System.currentTimeMillis());
        mudou(c);
        erro = null;
        recebe(c);
        if (erro == null) Partida.voltouA(c, r.item);
        return erro;
    }

    // ---- Os saves de Switch de um cartão para a memória interna (Interna) ----

    /** O que aconteceu: por que não deu, os jogos cujo save só está no cartão ausente, e os que têm no cartão um save separado do que vale */
    static final class Volta { String erro; final List<String> faltam = new ArrayList<>(), separados = new ArrayList<>(); int vieram; }

    /** Os saves que uma pasta guarda de um jogo entram no histórico. A pasta é só lida */
    private static List<Registro> daPasta(Context c, String titulo, File base) throws IOException {
        List<Registro> out = new ArrayList<>();
        File marca = new File(c.getFilesDir(), "pasta-vazia");
        if (!marca.isFile()) Files.write(marca.toPath(), new byte[0]);
        for (SavesSwitch.Save s : SavesSwitch.daPasta(c, titulo, base)) {
            DeSwitch l = new DeSwitch(c, s, marca);
            Map<String, File> m = l.arquivos();
            if (m.isEmpty()) continue;
            Registro r = historico().guarda(l.item, l.jogo, l.quem, m, null, aparelho(c), l.jogado(), l.versao(), "jogo", System.currentTimeMillis());
            if (r != null) out.add(r);
        }
        return out;
    }
    /** Um jogo que não está na lista agora, ou cujo save a passada não pôs: o mais recente do histórico, num lugar que está vazio */
    private static void doHistorico(Context c, String titulo) throws IOException {
        Historico h = historico();
        File base = DefaultSaves.deAgora(c, titulo), marca = new File(c.getFilesDir(), "pasta-vazia"), trabalho = new File(c.getExternalFilesDir(null), "forja-save");
        if (DefaultSaves.tem(base)) return;
        List<SavesSwitch.Save> l = SavesSwitch.daPasta(c, titulo, base);
        for (String i : h.itens()) if (i.startsWith("switch/" + titulo + "/") && !i.endsWith(SavesMais.RESERVA) && h.duvida(i, System.currentTimeMillis()).isEmpty()) {
            Registro r = h.vale(i);
            String parte = i.substring(i.lastIndexOf('/') + 1);
            if (r == null) continue;
            DeSwitch d = new DeSwitch(c, parte.equals("principal") ? l.get(0) : SavesSwitch.outro(l.get(0), parte, r.quem), marca);
            try {
                SavesSwitch.apaga(trabalho);
                File de = new File(trabalho, "de");
                if (!de.mkdirs()) throw new IOException("não consegui criar " + de);
                h.extrai(r, de);
                d.entra(de, trabalho);
                p(c).edit().putString("base " + i, r.chave).putString("marca " + i, marca(d.arquivos())).commit();
            } finally { SavesSwitch.apaga(trabalho); }
        }
    }

    /**
     * Os saves de Switch passam a ficar na memória interna: em cada jogo entra o mais recente entre os que há lá, os que o app já tinha guardado e, com o cartão no lugar,
     * os do cartão. O cartão é só lido, e nenhum save sai do histórico. Roda na FILA, com nenhum jogo aberto
     */
    static Volta paraInterna(Context c, String root, Map<String, String> proprios) {
        Volta v = new Volta();
        boolean la = root != null && new File(root).isDirectory();
        Map<String, File> eram = new TreeMap<>();   // de cada jogo, onde o save estava
        try {
            for (int i = 0; i < 100 && !(JogosPs2.varreu && JogosMais.varreu); i++) Thread.sleep(100);
            ForjaSwitch.leSemTela(c);
            erro = null;
            if (root != null) for (String id : DefaultSaves.moram(c, root)) eram.put(id, new File(root, id));
            for (Map.Entry<String, String> e : proprios.entrySet()) eram.put(e.getKey(), new File(e.getValue()));
            for (Map.Entry<String, File> e : eram.entrySet()) if (DefaultSaves.emUso(e.getValue())) { v.erro = DefaultSaves.nome(c, e.getKey()) + " está aberto. Feche o jogo e tente de novo"; return v; }
            guarda(c);
            erro = null;
            for (Map.Entry<String, File> e : eram.entrySet()) if (DefaultSaves.tem(e.getValue())) daPasta(c, e.getKey(), e.getValue());   // um que não dá para guardar para tudo, antes de mudar qualquer coisa
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); v.erro = "parei no meio"; return v; }
        catch (IOException | RuntimeException e) { Log.w(Forja.TAG, "para a interna: ", e); v.erro = "um save do cartão não pôde ser lido: " + e.getMessage(); return v; }
        if (root != null) DefaultSaves.comOsDoAparelho(c, root, !la);
        for (Map.Entry<String, String> e : proprios.entrySet()) DefaultSaves.tiraProprio(c, e.getKey(), e.getValue(), !new File(e.getValue()).isDirectory());
        // o save de cada jogo agora é outro: sem isto, o que estava parado na memória interna entraria como se fosse o mais novo
        SharedPreferences.Editor x = p(c).edit();
        for (String k : p(c).getAll().keySet()) if (k.startsWith("base switch/") || k.startsWith("marca switch/")) x.remove(k);
        x.commit();
        try {
            guarda(c);
            recebe(c);
            for (Map.Entry<String, File> e : eram.entrySet()) {
                File agora = DefaultSaves.deAgora(c, e.getKey());
                if (!DefaultSaves.tem(agora)) doHistorico(c, e.getKey());
                if (!DefaultSaves.tem(agora) && DefaultSaves.tem(e.getValue())) DefaultSaves.copia(e.getValue(), agora);
                if (DefaultSaves.tem(agora)) v.vieram++; else if (!e.getValue().isDirectory()) v.faltam.add(DefaultSaves.nome(c, e.getKey()));
            }
        } catch (IOException | RuntimeException e) {
            Log.w(Forja.TAG, "para a interna: ", e);
            v.erro = String.valueOf(e.getMessage());
            if (la) DefaultSaves.comOsDaPasta(c, root, eram.keySet());   // com o cartão no lugar, tudo volta a ser como estava
            for (Map.Entry<String, String> y : proprios.entrySet()) if (new File(y.getValue()).isDirectory()) DefaultSaves.voltaProprio(c, y.getKey(), y.getValue());
        }
        p(c).edit().putBoolean("mudou", true).commit();
        Log.i(Forja.TAG, "saves de Switch na memória interna: " + v.vieram + " jogo(s), faltam " + v.faltam + ", erro " + v.erro);
        return v;
    }

    /** O cartão que tinha saves voltou: o que houver nele entra no histórico, e o mais recente de cada jogo vale, na memória interna */
    static Volta doCartaoQueVoltou(Context c, String root, Map<String, String> proprios) {
        Volta v = new Volta();
        Map<String, File> la = new TreeMap<>();
        if (root != null) for (String id : DefaultSaves.moram(c, root)) la.put(id, new File(root, id));
        for (Map.Entry<String, String> e : proprios.entrySet()) la.put(e.getKey(), new File(e.getValue()));
        try {
            ForjaSwitch.leSemTela(c);
            erro = null;
            guarda(c);
            Map<Registro, String> eram = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, File> e : la.entrySet()) if (DefaultSaves.tem(e.getValue())) for (Registro r : daPasta(c, e.getKey(), e.getValue())) eram.put(r, DefaultSaves.nome(c, e.getKey()));
            v.vieram = recebe(c).size();
            for (String id : la.keySet()) doHistorico(c, id);
            for (Map.Entry<Registro, String> e : eram.entrySet()) {
                String aqui = noJogo(c, e.getKey().item);
                if (aqui != null && !historico().continua(e.getKey().item, aqui, e.getKey().chave) && !v.separados.contains(e.getValue())) v.separados.add(e.getValue());
            }
            p(c).edit().putBoolean("mudou", true).commit();
        } catch (IOException | RuntimeException e) { Log.w(Forja.TAG, "o cartão voltou: ", e); v.erro = String.valueOf(e.getMessage()); }
        Log.i(Forja.TAG, "saves do cartão que voltou: " + la.keySet() + ", vieram " + v.vieram + ", separados " + v.separados + ", erro " + v.erro);
        return v;
    }

    /** Quem trocou no 0.1.24 com o cartão fora pode ter ficado com um save velho na frente: o mais novo volta (Historico.cobriu) */
    static List<String> conserta(Context c) {
        List<String> out = new ArrayList<>();
        try {
            ForjaSwitch.leSemTela(c);
            guarda(c);
            Historico h = historico();
            for (String i : h.itens()) if (i.startsWith("switch/") && !i.endsWith(SavesMais.RESERVA)) {
                String aqui = noJogo(c, i);
                Registro r = h.cobriu(i, aqui);
                if (r != null) { h.volta(r, aqui, aparelho(c), System.currentTimeMillis()); Log.i(Forja.TAG, i + ": volta o save mais novo, " + r.chave); out.add(r.nome); }
            }
            if (!out.isEmpty()) { recebe(c); p(c).edit().putBoolean("mudou", true).commit(); }
        } catch (IOException | RuntimeException e) { falhou("Saves: " + e.getMessage(), e); }
        return out;
    }

    private static File lida;
    /** A pasta Saves do outro lugar (o cartão que voltou, com o Forja na memória interna): o que só ela tem entra no histórico daqui. Uma vez, até ela mudar de lugar */
    private static void doOutroLugar() {
        File o = app.forja.core.Lugar.outra();
        if (o == null) { lida = null; return; }
        if (o.equals(lida)) return;
        int n = historico().somaDe(new File(o, Pastas.SAVES));
        lida = o;
        if (n > 0) Log.i(Forja.TAG, n + " save(s) vieram de " + o);
    }

    // ---- Os arquivos savesforja-*.zip deste aparelho ----

    private static List<File> lugares() {
        List<File> l = new ArrayList<>();
        l.add(Forja.PASTAS.raiz); l.add(Forja.PASTAS.sistema()); l.add(pasta());
        l.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
        l.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS));
        return l;
    }

    private static List<Registro> procura(Context c) {
        List<Registro> out = new ArrayList<>();
        for (File d : lugares()) for (File f : Historico.procura(d)) {
            String k = "visto " + f.getName(), m = f.length() + ":" + (f.isDirectory() ? new File(f, Historico.INDICE) : f).lastModified();
            if (m.equals(p(c).getString(k, null))) continue;
            try { out.addAll(junta(c, f)); }
            catch (IOException | RuntimeException e) { falhou(f.getName() + " não foi lido: " + e.getMessage() + ". Nenhum save mudou.", e); avisa(c, erro); }
            p(c).edit().putString(k, m).commit();
        }
        return out;
    }

    /** Soma um arquivo ao histórico */
    static List<Registro> junta(Context c, File f) throws IOException {
        List<Registro> l = historico().junta(f);
        if (!l.isEmpty()) p(c).edit().putBoolean("mudou", true).commit();
        return l;
    }

    /** Um arquivo que a pessoa escolheu ou compartilhou: lido, conferido e posto nos jogos. Devolve quantos saves novos vieram */
    static int traz(Context c, Uri u) throws IOException {
        File t = File.createTempFile("saves", ".zip", c.getCacheDir());
        try { baixa(c, u, t); int n = junta(c, t).size(); recebe(c); return n; } finally { t.delete(); }
    }

    /** Todos os saves num arquivo só. Os estados salvos do PS2 são grandes: no arquivo vai o mais novo de cada posição, e o histórico deles fica neste aparelho */
    static File escreve(Context c, File dir) throws IOException {
        File z = new File(dir, Historico.nomeDoArquivo(new Date()));
        historico().escreve(z, aparelho(c), System.currentTimeMillis(), SavesForja::vaiNoArquivo);
        return z;
    }
    private static boolean vaiNoArquivo(Registro r, boolean ultimo) { return ultimo || !estado(r.item); }

    /** O arquivo para levar, em Forja/Saves: um só, então o anterior sai depois de o novo ser conferido e só se tudo dele já está no histórico */
    static File cria(Context c) throws IOException {
        guarda(c);
        List<File> antes = Historico.procura(pasta());
        File z = escreve(c, pasta());
        p(c).edit().putString("visto " + z.getName(), z.length() + ":" + z.lastModified()).commit();
        for (File f : antes) if (f.isFile() && !f.equals(z)) { junta(c, f); Files.deleteIfExists(f.toPath()); }
        return z;
    }

    // ---- O lugar de sincronização: uma pasta, ou um arquivo só (o Google Drive não oferece pastas) ----

    static String lugar(Context c) { return p(c).getString("sync", null); }
    static boolean emPasta(Context c) { return p(c).getBoolean("sync_pasta", false); }
    static String nomeDoLugar(Context c) { return p(c).getString("sync_nome", ""); }
    static long ultimaVez(Context c) { return p(c).getLong("sync_quando", 0); }

    static void lugar(Context c, Uri u, boolean pasta, String nome) {
        String antes = lugar(c);
        ContentResolver r = c.getContentResolver();
        int f = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        if (antes != null && (u == null || !antes.equals(u.toString()))) try { r.releasePersistableUriPermission(Uri.parse(antes), f); } catch (RuntimeException e) { /* já não valia */ }
        SharedPreferences.Editor e = p(c).edit().remove("sync_quando").remove("sync_visto");
        if (u == null) { e.remove("sync").remove("sync_pasta").remove("sync_nome").commit(); return; }
        r.takePersistableUriPermission(u, f);
        e.putString("sync", u.toString()).putBoolean("sync_pasta", pasta).putString("sync_nome", nome).putBoolean("mudou", true).commit();
    }

    private static final class Doc { final Uri uri; final String nome; final long tamanho, hora; Doc(Uri u, String n, long t, long h) { uri = u; nome = n; tamanho = t; hora = h; } }

    private static List<Doc> docs(Context c) throws IOException {
        List<Doc> out = new ArrayList<>();
        Uri u = Uri.parse(lugar(c));
        String[] q = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED};
        Uri onde = emPasta(c) ? DocumentsContract.buildChildDocumentsUriUsingTree(u, DocumentsContract.getTreeDocumentId(u)) : u;
        try (Cursor k = c.getContentResolver().query(onde, q, null, null, null)) {
            if (k == null) throw new IOException("o lugar de sincronização não respondeu");
            while (k.moveToNext()) {
                String n = String.valueOf(k.getString(1));
                if (emPasta(c) && !n.toLowerCase(Locale.ROOT).matches("savesforja.*\\.zip")) continue;
                out.add(new Doc(emPasta(c) ? DocumentsContract.buildDocumentUriUsingTree(u, k.getString(0)) : u, n, k.isNull(2) ? -1 : k.getLong(2), k.isNull(3) ? 0 : k.getLong(3)));
            }
        } catch (RuntimeException e) { throw new IOException("o lugar de sincronização não abriu. Escolha de novo em Saves", e); }
        return out;
    }

    private static final Set<String> juntados = new HashSet<>();   // o que há no lugar e já está no histórico, por documento

    private static void conta(Context c) {
        if (ContaGoogle.conta(c) == null) return;
        diz("Vendo a conta Google…");
        try { if (ContaGoogle.sincroniza(c, historico(), SavesForja::vaiNoArquivo, SavesForja::diz)) p(c).edit().putBoolean("mudou", true).commit(); }
        catch (IOException | RuntimeException e) { falhou("Conta Google: " + ContaGoogle.falha(e) + ". Os saves daqui estão guardados; o app tenta de novo depois.", e); }
    }

    /** Lê o que o outro aparelho deixou no lugar de sincronização. Sem internet ou com o arquivo pela metade, nada muda e fica para a próxima */
    private static List<Registro> remoto(Context c) {
        List<Registro> out = new ArrayList<>();
        if (lugar(c) == null) return out;
        diz("Vendo o lugar de sincronização…");
        try {
            for (Doc d : docs(c)) {
                String k = d.uri + "|" + d.tamanho + "|" + d.hora;
                if (d.tamanho == 0 || d.hora > 0 && juntados.contains(k)) continue;
                File t = File.createTempFile("sync", ".zip", c.getCacheDir());
                try {
                    baixa(c, d.uri, t);
                    if (t.length() > 0) {
                        out.addAll(junta(c, t));
                        // dois aparelhos que mandam ao mesmo tempo: o que ficou de fora volta a ir
                        if (historico().falta(t, SavesForja::vaiNoArquivo)) p(c).edit().putBoolean("mudou", true).commit();
                    }
                    juntados.add(k);
                }
                catch (Historico.Outro e) { falhou(d.nome + ", no lugar de sincronização, não é um arquivo de saves do Forja e não foi tocado.", e); if (!emPasta(c)) return out; }
                finally { t.delete(); }
            }
            p(c).edit().putLong("sync_lido", System.currentTimeMillis()).commit();
        } catch (IOException | RuntimeException e) { falhou("Sincronização: " + (e.getMessage() == null ? "sem resposta" : e.getMessage()) + ". Os saves daqui estão guardados; o app tenta de novo depois.", e); }
        return out;
    }

    /** Escreve o arquivo novo no lugar, lê de volta e confere. Numa pasta, os anteriores saem só depois disso, e só os que já foram juntados */
    private static void sincroniza(Context c) {
        if (lugar(c) == null || !p(c).getBoolean("mudou", false) || erro != null && erro.startsWith("Sincronização") || historico().itens().isEmpty()) return;
        diz("Sincronizando…");
        File z = null, volta = null;
        try {
            List<Doc> antes = docs(c);
            for (Doc d : antes) if (d.tamanho != 0 && !juntados.contains(d.uri + "|" + d.tamanho + "|" + d.hora) && d.hora > 0) { outra = true; return; }   // chegou um agora: junta antes de escrever
            z = escreve(c, c.getCacheDir());
            Uri alvo;
            ContentResolver r = c.getContentResolver();
            if (emPasta(c)) {
                Uri u = Uri.parse(lugar(c));
                alvo = DocumentsContract.createDocument(r, DocumentsContract.buildDocumentUriUsingTree(u, DocumentsContract.getTreeDocumentId(u)), "application/zip", z.getName());
                if (alvo == null) throw new IOException("a pasta não aceitou o arquivo");
            } else alvo = Uri.parse(lugar(c));
            try (InputStream in = new FileInputStream(z); OutputStream o = r.openOutputStream(alvo, "wt")) { if (o == null) throw new IOException("o lugar não aceitou o arquivo"); copia(in, o); }
            volta = File.createTempFile("volta", ".zip", c.getCacheDir());
            baixa(c, alvo, volta);
            if (!SyncPs2.iguais(z, volta)) throw new IOException("o arquivo não ficou igual ao daqui");
            if (emPasta(c)) { for (Doc d : antes) if (!d.uri.equals(alvo) && !d.nome.equals(z.getName())) try { DocumentsContract.deleteDocument(r, d.uri); } catch (IOException | RuntimeException e) { Log.w(Forja.TAG, d.nome + ": " + e); } }
            else try { DocumentsContract.renameDocument(r, alvo, z.getName()); } catch (IOException | RuntimeException e) { /* o lugar não deixa trocar o nome: o conteúdo é o que vale */ }
            for (Doc d : docs(c)) juntados.add(d.uri + "|" + d.tamanho + "|" + d.hora);
            p(c).edit().putBoolean("mudou", false).putLong("sync_quando", System.currentTimeMillis()).commit();
        } catch (IOException | RuntimeException e) { falhou("Sincronização: " + (e.getMessage() == null ? "sem resposta" : e.getMessage()) + ". Os saves daqui estão guardados; o app tenta de novo depois.", e); }
        finally { if (z != null) z.delete(); if (volta != null) volta.delete(); }
    }

    private static void baixa(Context c, Uri u, File para) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(u); FileOutputStream o = new FileOutputStream(para)) { if (in == null) throw new IOException("o arquivo não abriu"); copia(in, o); }
        catch (RuntimeException e) { throw new IOException("o arquivo não abriu", e); }
    }
    static void copia(InputStream in, OutputStream o) throws IOException { byte[] b = new byte[1 << 16]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
}
