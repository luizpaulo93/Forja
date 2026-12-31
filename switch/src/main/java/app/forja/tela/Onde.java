// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.storage.StorageVolume;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.forja.core.Arrumacao;
import app.forja.core.Juncao;
import app.forja.core.Lugar;
import app.forja.core.Mudanca;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import app.forja.core.Reparte;
import dev.peanuts.app.AppStorage;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * Onde ficam os jogos de cada console: na memória do aparelho ou no cartão SD, um por um ou todos de uma vez. O app lê os dois lugares ao mesmo tempo. A escolha diz para
 * onde os jogos vão agora, qual das cópias vale quando um jogo está nos dois, e onde os jogos de Switch são montados.
 */
final class Onde {
    private Onde() {}
    static final Console[] ORDEM = {Console.SWITCH, Console.PS2, Console.WIIU, Console.WII, Console.GAMECUBE, Console.N64, Console.SNES};

    private static String chave(Console k) { return "onde_" + k.name(); }

    /** A pasta Forja em que os jogos deste console devem ficar. Sem escolha, ou com o cartão fora, é a de agora */
    static File de(Context c, Console k) {
        File r = Lugar.raiz(), o = Lugar.outra();
        String s = Forja.prefs(c).getString(chave(k), null);
        if (s == null || o == null) return r;
        return s.equals("cartao") == Cartao.noCartao(r) ? r : o;
    }
    private static void escolhe(Context c, Set<Console> l, boolean cartao) { SharedPreferences.Editor e = Forja.prefs(c).edit(); for (Console k : l) e.putString(chave(k), cartao ? "cartao" : "aparelho"); e.commit(); }

    /** Sistema e Saves mudam de lugar: sem levar os jogos, cada console continua valendo onde está; levando, tudo vale no lugar novo */
    static void antesDaTroca(Context c, boolean comJogos) {
        SharedPreferences.Editor e = Forja.prefs(c).edit();
        for (Console k : ORDEM) if (comJogos) e.remove(chave(k)); else e.putString(chave(k), Cartao.noCartao(de(c, k)) ? "cartao" : "aparelho");
        e.commit();
    }

    // ---- O que há em cada lugar ----

    /** Os arquivos dos jogos que o app conhece e de que consoles são, também a cópia deles no outro lugar */
    static Map<File, Set<Console>> donos() {
        Map<File, Set<Console>> m = new HashMap<>();
        for (JogosPs2.Jogo j : JogosPs2.lista) poe(m, j.arquivo, Console.PS2);
        for (File f : JogosPs2.pedacos) poe(m, f, Console.PS2);
        Map<String, Console> por = new HashMap<>();
        for (JogosMais.Jogo j : JogosMais.lista) { poe(m, j.arquivo, j.console); por.put(j.chave, j.console); }
        for (JogosMais.Jogo j : JogosMais.repetidos) poe(m, j.arquivo, j.console);
        for (Map.Entry<String, File> e : JogosMais.DISCO2.entrySet()) poe(m, e.getValue(), por.getOrDefault(e.getKey(), Console.WII));
        for (File f : ForjaSwitch.arquivos) poe(m, f, Console.SWITCH);
        File r = Lugar.raiz(), o = Lugar.outra();
        if (o != null) for (Map.Entry<File, Set<Console>> e : new ArrayList<>(m.entrySet())) { File i = Reparte.irmao(e.getKey(), r, o); if (i != null && i.exists()) for (Console k : e.getValue()) poe(m, i, k); }
        return m;
    }
    private static void poe(Map<File, Set<Console>> m, File f, Console k) { if (f != null) m.computeIfAbsent(f, x -> EnumSet.noneOf(Console.class)).add(k); }

    /** Quantos jogos de um console estão no aparelho e no cartão */
    static int[] conta(Console k) {
        int[] n = new int[2];
        if (k == Console.PS2) for (JogosPs2.Jogo j : JogosPs2.lista) n[Cartao.noCartao(j.arquivo) ? 1 : 0]++;
        else if (k == Console.SWITCH) for (File f : ForjaSwitch.abre.values()) n[Cartao.noCartao(f) ? 1 : 0]++;
        else for (JogosMais.Jogo j : JogosMais.lista) if (j.console == k) n[Cartao.noCartao(j.arquivo) ? 1 : 0]++;
        return n;
    }
    /** Os jogos do cartão que saiu, com o Forja no aparelho: quantos havia na última vez em que ele esteve aqui. 0: nenhum, ou o cartão está no lugar */
    static int foraDoAlcance(Context c) {
        if (Cartao.noCartao(Lugar.raiz())) return 0;
        int era = Forja.prefs(c).getInt("jogos_no_cartao", 0);
        if (Lugar.outra() == null) return era > 0 && Cartao.cartao(c) == null ? era : 0;
        if (JogosPs2.varrendo || JogosMais.varrendo || !Separa.lidas()) return 0;
        int n = 0; for (Console k : ORDEM) n += conta(k)[1];
        if (n != era) Forja.prefs(c).edit().putInt("jogos_no_cartao", n).apply();
        return 0;
    }
    static String nome(Console k) { return k == Console.PS2 ? "PlayStation 2" : k == Console.SWITCH ? "Nintendo Switch" : JogosMais.nome(k); }
    private static String nomes(Set<Console> l) { List<String> n = new ArrayList<>(); for (Console k : ORDEM) if (l.contains(k)) n.add(nome(k)); int u = n.size() - 1; return u < 1 ? String.join("", n) : String.join(", ", n.subList(0, u)) + " e " + n.get(u); }
    static String linha(Console k) {
        int[] n = conta(k);
        return n[0] + n[1] == 0 ? "Nenhum jogo ainda" : n[1] == 0 ? jogos(n[0]) + " no aparelho" : n[0] == 0 ? jogos(n[1]) + " no cartão SD" : n[0] + " no aparelho e " + n[1] + " no cartão SD";
    }
    static String jogos(int n) { return n == 1 ? "1 jogo" : n + " jogos"; }

    /** A pasta Forja do aparelho ou a do cartão, exista ela ou não; null: não há cartão */
    static File lugar(Context c, boolean cartao) {
        File r = Lugar.raiz(), o = Lugar.outra();
        if (!cartao) return Lugar.doAparelho();
        if (Cartao.noCartao(r)) return Lugar.pronto() ? r : null;
        if (o != null && Cartao.noCartao(o)) return o;
        StorageVolume v = Cartao.cartao(c);
        return v == null ? null : Lugar.acha(v.getDirectory());
    }

    /** As mesmas três pastas no cartão, vazias, para a pessoa pôr jogos nele. Devolve por que não deu, ou null */
    static String cria(Context c, File f) {
        try {
            Juncao.prova(f);
            Pastas p = Pastas.em(f);
            for (File d : new File[] {p.sistema(), p.tudo(), p.saves()}) if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) return "não consegui criar a pasta " + d.getName();
            new File(p.tudo(), ".nomedia").createNewFile();
            Lugar.outra(f);
            return null;
        } catch (IOException e) { return e.getMessage(); }
    }

    // ---- Passar ----

    private static String naoAgora(Activity a) {
        return ForjaSwitch.montando() ? "Espere a montagem do jogo de Switch terminar e tente de novo." : Vigia.aberto(a) ? "Feche o jogo que está aberto e tente de novo. Se não houver nenhum na tela, procure nos apps recentes." : null;
    }
    private static void diz(Activity a, String t, String m, Runnable depois) {
        if (a.isFinishing() || a.isDestroyed()) return;
        Sheet s = new Sheet(a).setTitle(t).setMessage(m).setPositiveButton("OK", null);
        s.setOnDismissListener(d -> depois.run());
        s.show();
    }

    /** A pessoa escolheu o lugar destes consoles: mostra o que vai, copia, confere e só depois oferece apagar do lugar antigo */
    static void leva(Activity a, Set<Console> pedidos, boolean cartao, Runnable depois) { leva(a, pedidos, cartao, depois, false); }
    /** retoma: uma que parou no meio; segue sem perguntar de novo */
    static void leva(Activity a, Set<Console> pedidos, boolean cartao, Runnable depois, boolean retoma) {
        if (Passagem.agora != null) return;
        Set<Console> quais = Passagem.junto(a, pedidos, cartao);
        File para = lugar(a, cartao), r = Lugar.raiz();
        if (para == null) { diz(a, "O cartão SD não apareceu", "O Android não está mostrando nenhum cartão neste aparelho. Confira se ele está bem encaixado.", depois); return; }
        String nao = naoAgora(a);
        if (nao != null) { diz(a, "Ainda não", nao, depois); return; }
        String quem = quais.size() < ORDEM.length ? nomes(quais) : "todos os consoles", la = cartao ? "no cartão SD" : "no aparelho";
        File de = para.equals(r) ? Lugar.outra() : r;
        Partida.Espera e = new Partida.Espera(a, "Vendo os jogos");
        Context c = a.getApplicationContext();
        new Thread(() -> {   // e não no fundo do app: é lá que os jogos de PS2 são lidos, e aqui se espera por eles
            String erro = null; Reparte p = null;
            ForjaSwitch.leSemTela(c);
            if (!para.isDirectory()) erro = cria(c, para);
            if (erro == null) {
                if (!para.equals(r)) Lugar.outra(para);
                for (int i = 0; i < 600 && !Separa.lidas() && !e.parou; i++) try { Thread.sleep(100); } catch (InterruptedException x) { break; }
                if (de != null && de.isDirectory()) p = Reparte.plano(de, para, quais, donos());
            }
            Reparte q = p; String m = erro;
            Forja.TELA.post(() -> {
                e.fecha();
                if (retoma && (e.parou || m != null)) Passagem.falhou(c, e.parou ? null : m);
                if (a.isFinishing() || a.isDestroyed()) return;
                if (e.parou) { depois.run(); return; }
                if (m != null) { diz(a, "Não deu para usar o cartão", RecebeSaves.primeira(m) + ". Os jogos continuam onde estavam.", depois); return; }
                if (q == null || q.vazio()) {
                    escolhe(c, quais, cartao); if (retoma) Passagem.limpa(c); Forja.releJogos(a); Forja.mudou();
                    diz(a, "Pronto", (q != null && !q.ficam.isEmpty() ? "Há outro arquivo com o mesmo nome nos dois lugares, então nada mudou de lugar." : "Não há jogos de " + quem + " para passar.") + " Os próximos ficam " + la + ": ponha em " + Cartao.caminho(Pastas.em(para).tudo()) + ".", depois);
                    return;
                }
                if (retoma && q.faltaEspaco(para) == 0) copia(a, q, de, para, quais, cartao, quem, la, depois); else mostra(a, q, de, para, quais, cartao, quem, la, depois);
            });
        }, "forja-onde").start();
    }

    private static void mostra(Activity a, Reparte p, File de, File para, Set<Console> quais, boolean cartao, String quem, String la, Runnable depois) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        LinearLayout q = PUi.listCard(a);
        if (!p.itens.isEmpty()) Tela.linha(q, "folder_games", "Vão agora: " + Forja.tamanho(p.bytes), lista(p.nomes), null).value.setMaxLines(10);
        if (!p.iguais.isEmpty()) Tela.linha(q, "check", "Já estão lá: " + Forja.tamanho(p.bytesIguais), "O app passa a abrir os de lá", null);
        if (!p.ficam.isEmpty()) { Set<String> n = new java.util.TreeSet<>(); for (File f : p.ficam) n.add(f.getName()); Tela.linha(q, "warning", "Não mudam de lugar", "Já há outro com o mesmo nome " + la + ": " + lista(n), null).value.setMaxLines(6); }
        PUi.add(c, q, 0);
        PUi.add(c, PUi.small(a, "O app copia, confere cada arquivo e só então passa a usar o de lá. Saves e ajustes continuam nos jogos. No fim, ele pergunta se você quer apagar as cópias daqui."), 12);
        boolean[] foi = {false};
        Sheet s = new Sheet(a).setTitle(RecebeSaves.primeira(quem) + " " + la + "?").setView(c);
        long falta = p.faltaEspaco(para);
        if (falta > 0) { PUi.add(c, PUi.body(a, "Faltam " + Forja.tamanho(falta) + " livres " + la + "."), 12); s.setPositiveButton("OK", null); }
        else s.setPositiveButton(p.itens.isEmpty() ? "Usar os de lá" : "Passar", (d, w) -> { foi[0] = true; copia(a, p, de, para, quais, cartao, quem, la, depois); }).setNegativeButton("Agora não", null);
        s.setOnDismissListener(d -> { if (!foi[0]) depois.run(); });
        s.show();
    }
    private static String lista(Set<String> l) { List<String> x = new ArrayList<>(l); return String.join(", ", x.subList(0, Math.min(10, x.size()))) + (x.size() > 10 ? " e mais " + (x.size() - 10) : ""); }

    private static void copia(Activity a, Reparte p, File de, File para, Set<Console> quais, boolean cartao, String quem, String la, Runnable depois) {
        String nao = naoAgora(a);
        if (nao != null) { diz(a, "Ainda não", nao, depois); return; }
        Passagem.Corre e = Passagem.comeca(a, Passagem.CONSOLES, de, para, true, quais, cartao);
        Context c = a.getApplicationContext();
        Forja.FUNDO.execute(() -> {
            String erro = null; boolean foi = false;
            try {
                Juncao.prova(para);
                foi = p.copia((f, t, x) -> e.anda(x == null ? "Terminando" : x.getName(), f, t));
                if (foi) { Juncao.prova(para); adota(c, p.passos(), de, para, quais); escolhe(c, quais, cartao); }
            } catch (IOException | RuntimeException x) { Log.w(Forja.TAG, "passar jogos: ", x); erro = String.valueOf(x.getMessage()); }
            Log.i(Forja.TAG, "passar " + quais + " para " + para + ": " + p.itens.size() + " arquivos, " + (erro != null ? erro : foi ? "pronto" : "parou"));
            boolean ok = foi && erro == null; String m = erro;
            Passagem.acaba(e, ok, m);
            Forja.TELA.post(() -> {
                Forja.releJogos(a.isDestroyed() ? null : a, c);
                Forja.mudou();
                if (ok && !Cartao.naTela(a)) Passagem.avisa(c, "Pronto: " + quem + " " + la);
                if (a.isFinishing() || a.isDestroyed()) { if (ok) Passagem.pronta(c, "Pronto: " + quem + " " + la); return; }
                if (!ok) { diz(a, m == null ? "Parei no meio" : "Não deu para passar", (m == null ? "" : RecebeSaves.primeira(m) + ". ") + "Os jogos continuam onde estavam, e nada se perdeu. Para seguir do ponto em que parou, toque em Continuar, na tela inicial.", depois); return; }
                List<Reparte.Item> l = new ArrayList<>(p.itens); l.addAll(p.iguais);
                Set<File> ja = new HashSet<>(); for (Reparte.Item i : p.itens) ja.add(i.para);
                pergunta(a, l, ja, de, "Pronto: " + quem + " " + la, "O app já abre os jogos de lá.", depois);
            });
        });
    }

    /** O que o app guardou com o caminho antigo passa a falar do novo, só onde o arquivo está mesmo lá */
    private static void adota(Context c, List<Mudanca.Passo> l, File de, File para, Set<Console> quais) {
        List<Mudanca.Passo> x = new ArrayList<>(l);
        if (quais.contains(Console.SWITCH)) x.add(new Mudanca.Passo(Pastas.em(de).jogos(Console.SWITCH), Pastas.em(para).jogos(Console.SWITCH)));   // a pasta de um jogo montado, e não só os arquivos dela
        LevaJogos.guardados(c, x, true);
        Cartao.chaves(c, l);
        int n = Arrumacao.textos(c.getFilesDir(), 2, Arrumacao.AJUSTES, x) + Arrumacao.textos(new File(AppStorage.root(c), "packs"), 2, Arrumacao.AJUSTES, x);
        for (Pastas p : new Pastas[] {Pastas.em(para)}) { n += Arrumacao.textos(p.tudo(), 4, Arrumacao.LISTAS, x); for (Console k : quais) n += Arrumacao.textos(p.jogos(k), 5, Arrumacao.LISTAS, x); }
        Log.i(Forja.TAG, "caminhos trocados em " + n + " arquivos");
    }

    // ---- Ter o espaço de volta ----

    /** Os jogos que estão iguais nos dois lugares, no que não é o escolhido */
    static List<Reparte.Item> repetidos(Context c) {
        List<Reparte.Item> l = new ArrayList<>();
        File r = Lugar.raiz(), o = Lugar.outra();
        if (o == null) return l;
        Map<File, Set<Console>> d = donos();
        for (Console k : ORDEM) { File fica = de(c, k); l.addAll(Reparte.plano(fica.equals(r) ? o : r, fica, EnumSet.of(k), d).iguais); }
        return l;
    }
    static void libera(Activity a, List<Reparte.Item> l, Runnable depois) {
        File r = Lugar.raiz(), o = Lugar.outra();
        pergunta(a, l, Collections.emptySet(), l.isEmpty() || !l.get(0).de.toPath().startsWith(r.toPath()) ? o : r, "Liberar espaço?", "Estes jogos estão iguais nos dois lugares.", depois);
    }

    private static void pergunta(Activity a, List<Reparte.Item> l, Set<File> ja, File raiz, String titulo, String frase, Runnable depois) {
        String nao = naoAgora(a);
        long n = 0; Set<String> nomes = new java.util.TreeSet<>();
        boolean noCartao = !l.isEmpty() && Cartao.noCartao(l.get(0).de);
        for (Reparte.Item i : l) { n += i.tamanho; nomes.add(i.de.getName()); }
        if (nao != null || l.isEmpty()) { diz(a, titulo, frase, depois); return; }
        String onde = noCartao ? "do cartão SD" : "do aparelho";
        boolean[] foi = {false};
        Sheet s = new Sheet(a).setTitle(titulo).setMessage(frase + " As cópias " + onde + " ocupam " + Forja.tamanho(n) + ": " + lista(nomes) + ".\n\nQuer apagar as cópias " + onde + "? O app só apaga o que está igual no outro lugar.")
                .setPositiveButton("Apagar as cópias", (d, w) -> { foi[0] = true; apaga(a, l, ja, raiz, depois); }).setNegativeButton("Deixar nos dois", null);
        s.setOnDismissListener(d -> { if (!foi[0]) depois.run(); });
        s.show();
    }
    private static void apaga(Activity a, List<Reparte.Item> l, Set<File> ja, File raiz, Runnable depois) {
        Partida.Espera e = new Partida.Espera(a, "Conferindo e apagando");
        Context c = a.getApplicationContext();
        Forja.FUNDO.execute(() -> {
            long n = 0; String erro = null;
            try { n = Reparte.apaga(l, ja, raiz, (f, t, x) -> { e.anda(x == null ? "Terminando" : x.getName(), f, t); return !e.parou; }); }
            catch (IOException | RuntimeException x) { Log.w(Forja.TAG, "apagar cópias: ", x); erro = String.valueOf(x.getMessage()); }
            Log.i(Forja.TAG, "cópias apagadas: " + n + " bytes" + (erro == null ? "" : ", " + erro));
            long saiu = n; String m = erro;
            Forja.TELA.post(() -> {
                e.fecha();
                Forja.releJogos(a.isDestroyed() ? null : a, c);
                diz(a, m != null ? "Parei no meio" : saiu < 0 ? "Parei no meio" : "Pronto", m != null ? RecebeSaves.primeira(m) + ". Nenhum jogo se perdeu: só saem as cópias conferidas." : saiu < 0 ? "O que ainda não foi conferido continua nos dois lugares." : "Mais " + Forja.tamanho(saiu) + " livres.", depois);
            });
        });
    }
}
