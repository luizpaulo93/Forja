// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.forja.core.DiscoPs2;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import app.forja.core.Separador;
import app.forja.core.Separador.Jogo;
import app.forja.core.Separador.Solto;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/**
 * O que a pessoa solta em Forja/Jogos vai sozinho para o jogo certo, depois de cada leitura das pastas. O que não dá para saber espera por ela, na tela inicial. Nas
 * pastas antigas e nas que ela acrescentou, só quando toca em Atualizar; nas dela, o que serve é copiado, e nada sai de lá.
 */
final class Separa {
    private Separa() {}

    /** Falta a pessoa dizer de que jogo são */
    static volatile List<Solto> pendentes = Collections.emptyList();
    private static final Set<String> daPessoa = Collections.synchronizedSet(new HashSet<>());   // os pendentes que estão numa pasta dela
    private static Context app;
    private static String ultima;
    private static final Runnable PASSO = () -> Forja.FUNDO.execute(Separa::sozinho);

    /** Uma lista acabou de ser lida. Quando as de todos os consoles estiverem prontas, separa */
    static void depois(Context c) { app = c.getApplicationContext(); Forja.TELA.removeCallbacks(PASSO); Forja.TELA.postDelayed(PASSO, 1200); }

    static boolean lidas() { return JogosPs2.varreu && JogosMais.varreu && ForjaSwitch.paraSeparar != null && !JogosPs2.varrendo && !JogosMais.varrendo; }

    private static void sozinho() {
        Context c = app;
        if (c == null || !Forja.acesso() || Vigia.jogando(c)) return;
        try {
            if (JogosPs2.varreu && JogosMais.varreu) ForjaSwitch.leSemTela(c);   // o app abriu na aba de outro console
            if (!lidas()) return;
            LevaJogos.oferece(c);
            String m = Vigia.marca(c, Vigia.TUDO) + "|" + jogos().size();
            if (m.equals(ultima)) return;
            List<Solto> l = passa(c, false, new ArrayList<>());
            boolean copiando = false; int n = 0; Solto um = null;
            for (Solto s : l) { copiando |= s.erro != null && s.erro.startsWith("ainda está sendo copiado"); if (s.jogo != null) { n++; um = s; } }
            ultima = copiando ? null : Vigia.marca(c, Vigia.TUDO) + "|" + jogos().size();
            if (n > 0) {
                String t = n == 1 ? Atualizar.nomeDaParte(um.parte) + " de " + um.jogo.nome + ": entrou" : n + " arquivos foram para os jogos deles";
                Forja.TELA.post(() -> Toasts.makeText(c, t, Toast.LENGTH_LONG).show());
                rele(c, l);
            }
        } catch (RuntimeException e) { Log.w(Forja.TAG, "separar: ", e); }
        Forja.mudou();
    }

    /** Algo mudou de lugar: um disco traduzido saiu da lista, uma atualização entrou */
    private static void rele(Context c, List<Solto> l) {
        boolean ps2 = false, mais = false, sw = false;
        for (Solto s : l) if (s.jogo != null) { ps2 |= s.jogo.console == Console.PS2; sw |= s.jogo.console == Console.SWITCH; mais |= s.jogo.console != Console.PS2 && s.jogo.console != Console.SWITCH; }
        if (ps2) JogosPs2.varre(c, true);
        if (mais) JogosMais.varre(c, true);
        Activity a = Vigia.tela();
        if (sw && a != null) Forja.TELA.post(() -> ForjaSwitch.releQuieto(a));
    }

    // ---- O que se sabe dos jogos ----

    static List<Jogo> jogos() {
        List<Jogo> l = new ArrayList<>();
        for (JogosPs2.Jogo j : JogosPs2.lista) if (j.serial != null) l.add(new Jogo(Console.PS2, j.serial, j.nome, "", j.arquivo));
        Map<String, String> nomes = new HashMap<>();
        for (JogosMais.Jogo j : JogosMais.lista) { l.add(new Jogo(j.console, j.chave, j.nome, j.titulo, j.arquivo)); nomes.put(j.id(), j.nome); }
        for (JogosMais.Jogo j : JogosMais.repetidos) l.add(new Jogo(j.console, j.chave, nomes.getOrDefault(j.id(), j.chave), j.titulo, j.arquivo));
        List<Jogo> s = ForjaSwitch.paraSeparar;
        if (s != null) l.addAll(s);
        return l;
    }
    private static Collection<File> outros() {
        Set<File> s = new HashSet<>(JogosPs2.pedacos);
        s.addAll(JogosMais.DISCO2.values());
        s.addAll(ForjaSwitch.doApp);
        for (JogosPs2.Jogo j : JogosPs2.lista) if (j.serial == null) s.add(j.arquivo);   // um programa caseiro, sem código
        return s;
    }

    private static final Map<String, String> CRCS = new HashMap<>();
    private static String crc(Jogo j) {
        String k = j.arquivo.getPath() + "|" + j.arquivo.length();
        if (!CRCS.containsKey(k)) { String x = null; try { x = DiscoPs2.ler(j.arquivo, true).crc; } catch (IOException | RuntimeException e) { /* um CHD: só pelo código ou pelo nome */ } CRCS.put(k, x); }
        return CRCS.get(k);
    }

    // ---- Separar ----

    private static File guarda(Context c, String n) { return new File(c.getFilesDir(), n); }
    private static Set<String> le(File f) { try { return new HashSet<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)); } catch (IOException | RuntimeException e) { return new HashSet<>(); } }
    private static void grava(File f, Set<String> s) { try { Files.write(f.toPath(), s, StandardCharsets.UTF_8); } catch (IOException e) { Log.w(Forja.TAG, "separar: " + e); } }

    /** tudo: também as pastas antigas de cada console e as da pessoa. Um de cada vez */
    static synchronized List<Solto> passa(Context c, boolean tudo, List<File> copiadasDe) {
        Pastas p = Forja.PASTAS;
        List<Console> todos = Arrays.asList(Console.values());
        List<Separador.Raiz> r = new ArrayList<>();
        List<File> nossas = new ArrayList<>();
        for (Pastas x : PastasDeJogos.lugares()) { nossas.add(x.tudo()); r.add(new Separador.Raiz(x.tudo(), todos, false)); }
        String raiz = p.raiz.getPath() + "/";
        List<File> dela = new ArrayList<>();
        if (tudo) {
            for (Console k : todos) r.add(Separador.deUm(p, k));
            for (File f : PastasDeJogos.daPessoa(c)) if (!f.getPath().startsWith(raiz)) { r.add(new Separador.Raiz(f, todos, true)); dela.add(f); }
        }
        Set<String> copiados = le(guarda(c, "separa-copiados.txt")), quietos = le(guarda(c, "separa-quietos.txt"));
        int n = copiados.size();
        List<Solto> l = Separador.separa(p, r, jogos(), outros(), Separa::crc, copiados), faltam = new ArrayList<>();
        if (copiados.size() != n) grava(guarda(c, "separa-copiados.txt"), copiados);
        daPessoa.clear();
        for (Solto s : l) {
            Log.i(Forja.TAG, "separar " + s.arquivo.getName() + ": " + (s.jogo != null ? s.jogo.console + " " + s.jogo.chave + ", " + s.parte : s.erro));
            if (!s.escolher || quietos.contains(Atualizar.marca(s.arquivo).replace('\n', ' '))) continue;
            faltam.add(s);
            for (File d : dela) if (s.arquivo.toPath().startsWith(d.toPath())) daPessoa.add(s.arquivo.getPath());
        }
        if (tudo) pendentes = faltam;
        else { for (Solto s : pendentes) { boolean nossa = false; for (File x : nossas) nossa |= s.arquivo.toPath().startsWith(x.toPath()); if (s.arquivo.exists() && !nossa) faltam.add(s); } pendentes = faltam; }   // os das outras pastas, achados pelo botão
        return l;
    }

    // ---- A pessoa escolhe ----

    static void linhas(Activity a, LinearLayout c, int max, Runnable depois) {
        List<Solto> l = pendentes;
        for (int i = 0; i < l.size() && i < max; i++) {
            Solto s = l.get(i);
            Tela.linha(c, "question", s.arquivo.getName(), maiuscula(s.erro) + ". Toque para escolher o jogo", v -> pergunta(a, s, depois));
        }
        if (l.size() > max) Tela.linha(c, "question", "Mais " + (l.size() - max), "Toque para ver todos", v -> todos(a));
    }
    static String maiuscula(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static void todos(Activity a) {
        List<Solto> l = pendentes;
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).arquivo.getName();
        new Sheet(a).setTitle("De que jogo é?").setItems(n, (d, w) -> pergunta(a, l.get(w), null)).setNegativeButton("Fechar", null).show();
    }

    /** Os parecidos na frente, e depois todos os jogos dos consoles em que o arquivo serve */
    static void pergunta(Activity a, Solto s, Runnable depois) {
        Map<String, Jogo> m = new LinkedHashMap<>();
        for (Jogo j : s.talvez) m.putIfAbsent(j.console + j.chave, j);
        int parecidos = m.size();
        List<Jogo> resto = new ArrayList<>();
        for (Jogo j : jogos()) if (s.consoles.isEmpty() || s.consoles.contains(j.console)) resto.add(j);
        resto.sort((x, y) -> x.nome.compareToIgnoreCase(y.nome));
        for (Jogo j : resto) m.putIfAbsent(j.console + j.chave, j);
        List<Jogo> l = new ArrayList<>(m.values());
        if (l.isEmpty()) { new Sheet(a).setTitle("De que jogo é " + s.arquivo.getName() + "?").setMessage("Nenhum jogo da sua lista usa este tipo de arquivo. Ponha o jogo em Forja/Jogos, e o app tenta de novo.").setPositiveButton("OK", null).show(); return; }
        String[] n = new String[l.size()];
        Map<String, Integer> iguais = new HashMap<>();
        for (Jogo j : l) iguais.merge(j.console + j.nome, 1, Integer::sum);
        for (int i = 0; i < n.length; i++) {   // o mesmo jogo em duas regiões: a região e o código dizem qual é qual
            Jogo j = l.get(i);
            String r = iguais.get(j.console + j.nome) > 1 ? " · " + (Separador.regiaoEscrita(j).isEmpty() ? "" : Separador.regiaoEscrita(j) + ", ") + j.chave : "";
            n[i] = j.nome + " · " + (j.console == Console.PS2 || j.console == Console.SWITCH ? j.console.pasta : JogosMais.curto(j.console)) + r + (i < parecidos ? " · parecido" : "");
        }
        new Sheet(a).setTitle("De que jogo é " + s.arquivo.getName() + "?").setItems(n, (d, w) -> entrega(a, s, l.get(w), depois)).setNegativeButton("Agora não", null)
                .setNeutralButton("Não perguntar mais", (d, w) -> { Set<String> q = le(guarda(a, "separa-quietos.txt")); q.add(Atualizar.marca(s.arquivo).replace('\n', ' ')); grava(guarda(a, "separa-quietos.txt"), q); tira(s); if (depois != null) depois.run(); }).show();
    }
    private static void tira(Solto s) { List<Solto> l = new ArrayList<>(pendentes); l.remove(s); pendentes = l; Forja.mudou(); }

    private static void entrega(Activity a, Solto s, Jogo j, Runnable depois) {
        Partida.Espera e = new Partida.Espera(a, "Pondo no jogo");
        Forja.FUNDO.execute(() -> {
            Solto r;
            synchronized (Separa.class) {
                Set<String> copiados = le(guarda(a, "separa-copiados.txt"));
                boolean copia = daPessoa.contains(s.arquivo.getPath());
                r = Separador.entrega(Forja.PASTAS, j, s.arquivo, copia, copiados);
                if (copia && r.erro == null) grava(guarda(a, "separa-copiados.txt"), copiados);
            }
            Log.i(Forja.TAG, "escolhido " + s.arquivo.getName() + ": " + j.console + " " + j.chave + ", " + (r.erro == null ? r.parte : r.erro));
            Forja.TELA.post(() -> {
                e.fecha();
                if (r.erro == null) { tira(s); rele(a.getApplicationContext(), Collections.singletonList(r)); }
                if (a.isFinishing() || a.isDestroyed()) return;
                if (r.erro != null) new Sheet(a).setTitle("Não entrou em " + j.nome).setMessage(maiuscula(r.erro) + ".").setPositiveButton("OK", null).show();
                else Toasts.makeText(a, Atualizar.nomeDaParte(r.parte) + " de " + j.nome + ": entrou", Toast.LENGTH_LONG).show();
                if (depois != null) depois.run();
            });
        });
    }
}
