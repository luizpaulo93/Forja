// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.forja.core.Mistura;
import app.forja.core.Mudanca;
import app.forja.core.Pastas.Console;
import app.forja.core.SyncPs2;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** Quem já usava o app tem os jogos numa pasta por console. Aqui eles vão para Forja/Jogos, só quando a pessoa toca, depois de ver o que muda e o que fica */
final class LevaJogos {
    private LevaJogos() {}

    private static File diario(Context c) { return new File(c.getFilesDir(), "mudanca.tsv"); }

    /** Ainda há alguma coisa numa pasta antiga */
    static boolean tem() {
        for (Console k : Console.values()) { String[] l = Forja.PASTAS.jogos(k).list(); if (l != null) for (String n : l) if (!n.startsWith(".")) return true; }
        return false;
    }

    /** Uma vez, na primeira leitura depois de atualizar o app. Fora da linha da tela */
    static void oferece(Context c) {
        SharedPreferences p = Forja.prefs(c);
        if (p.getBoolean("leva_oferecido", false) || Cartao.falando) return;   // o recado da troca de lugar oferece de novo quando sai
        if (!tem()) return;
        Mudanca m = plano(c);
        if (m.passos.isEmpty()) return;
        Forja.TELA.post(() -> {
            Activity a = Vigia.tela();
            if (a == null || a.isFinishing() || a.isDestroyed() || p.getBoolean("leva_oferecido", false)) return;
            p.edit().putBoolean("leva_oferecido", true).apply();
            mostra(a, m);
        });
    }

    /** Pelos ajustes, quando ela quiser */
    static void toca(Activity a) {
        Partida.Espera e = new Partida.Espera(a, "Vendo as pastas antigas");
        Forja.FUNDO.execute(() -> {
            for (int i = 0; i < 600 && !Separa.lidas() && !e.parou; i++) try { Thread.sleep(100); } catch (InterruptedException x) { return; }
            Mudanca m = e.parou ? null : plano(a);
            Forja.TELA.post(() -> { e.fecha(); if (m != null && !a.isFinishing() && !a.isDestroyed()) mostra(a, m); });
        });
    }

    // ---- O que muda e o que fica ----

    private static final String TIPOS = "iso|chd|cso|zso|gz|img|mdf|nrg|dump|elf|rvz|wbfs|gcz|ciso|wia|gcm|tgc|wad|dol|sfc|smc|fig|swc|z64|n64|v64|wua|wud|wux|wuhb|rpx";

    static Mudanca plano(Context c) {
        // cada jogo da lista e onde ele está; muda só o que a pasta de todos reconheceria do mesmo jeito
        Map<File, Boolean> igual = new HashMap<>();
        for (JogosPs2.Jogo j : JogosPs2.lista) if (dentro(j.arquivo, Console.PS2)) igual.put(j.arquivo, JogosPs2.igual(c, j));
        List<JogosMais.Jogo> mais = new ArrayList<>(JogosMais.lista);
        mais.addAll(JogosMais.repetidos);
        for (JogosMais.Jogo j : mais) igual.put(j.arquivo, JogosMais.igual(c, j));
        Set<File> pedacos = new HashSet<>(JogosPs2.pedacos);
        pedacos.addAll(JogosMais.DISCO2.values());
        return Mudanca.plano(Forja.PASTAS, (k, f) -> k == Console.SWITCH ? ForjaSwitch.porQueFica(f) : fica(k, f, f, igual, pedacos, 0));
    }
    private static boolean dentro(File f, Console k) { return f.toPath().startsWith(Forja.PASTAS.jogos(k).toPath()); }

    private static String fica(Console k, File topo, File f, Map<File, Boolean> igual, Set<File> pedacos, int fundo) {
        Boolean b = igual.get(f);
        if (b != null) return b ? null : "só a pasta antiga diz de que console ele é";
        if (pedacos.contains(f)) return null;
        if (!f.isDirectory()) return f.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(" + TIPOS + ")") && !(topo.isDirectory() && f.getName().endsWith(".rpx")) ? "o app não reconheceu este jogo" : null;
        if (!Mistura.entra(k, f)) for (File x : igual.keySet()) if (x.toPath().startsWith(f.toPath())) return "o jogo está dentro da pasta de um mod";
        if (!Mistura.dona(f).isEmpty()) return null;
        File[] l = f.listFiles();
        if (l != null && fundo < 5) for (File x : l) { String m = x.getName().startsWith(".") ? null : fica(k, topo, x, igual, pedacos, fundo + 1); if (m != null) return m; }
        return null;
    }

    private static void mostra(Activity a, Mudanca m) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        if (m.passos.isEmpty()) PUi.add(c, PUi.body(a, m.ficam.isEmpty() ? "Não há nada nas pastas antigas." : "Não há nada para levar. O que está nas pastas antigas continua funcionando lá."), 0);
        else {
            PUi.add(c, PUi.body(a, "Agora os jogos de todos os consoles ficam juntos em Forja/Jogos, com as atualizações, DLC, traduções e mods. O app pode levar os seus para lá. Nada é copiado nem apagado, e saves, ajustes e capas continuam nos jogos. Se preferir deixar como está, eles continuam funcionando em Forja/Sistema/Dados do app, na pasta de cada console."), 0);
            PUi.add(c, PUi.section(a, "Vai para Forja/Jogos"), 18);
            LinearLayout q = PUi.listCard(a);
            for (Map.Entry<Console, List<String>> e : m.vao.entrySet()) Tela.linha(q, "folder_games", e.getKey().pasta + ": " + (e.getValue().size() == 1 ? "1 item" : e.getValue().size() + " itens"), lista(e.getValue(), 12), (View.OnClickListener) null).value.setMaxLines(20);
            PUi.add(c, q, 8);
        }
        if (!m.ficam.isEmpty()) {
            PUi.add(c, PUi.section(a, "Fica onde está, e continua funcionando"), 18);
            Map<String, List<String>> por = new LinkedHashMap<>();
            for (Mudanca.Fica f : m.ficam) por.computeIfAbsent(f.console.pasta + "\n" + f.motivo, k -> new ArrayList<>()).add(f.arquivo.getName());
            LinearLayout q = PUi.listCard(a);
            for (Map.Entry<String, List<String>> e : por.entrySet()) { String[] k = e.getKey().split("\n"); Tela.linha(q, "folder", k[0] + ": " + k[1], lista(e.getValue(), 6), (View.OnClickListener) null).value.setMaxLines(12); }
            PUi.add(c, q, 8);
        }
        Sheet s = new Sheet(a).setTitle(m.passos.isEmpty() ? "Pastas antigas" : "Juntar os jogos numa pasta só?").setView(c);
        if (m.passos.isEmpty()) s.setPositiveButton("OK", null); else s.setPositiveButton("Levar agora", (d, w) -> leva(a, m)).setNegativeButton("Agora não", null);
        s.show();
    }
    private static String lista(List<String> l, int max) { return String.join(", ", l.subList(0, Math.min(max, l.size()))) + (l.size() > max ? " e mais " + (l.size() - max) : ""); }

    // ---- Levar ----

    private static void leva(Activity a, Mudanca m) {
        if (Vigia.aberto(a) || ForjaSwitch.montando()) {
            new Sheet(a).setTitle("Há um jogo aberto").setMessage(ForjaSwitch.montando() ? "Espere a montagem do jogo de Switch terminar. Depois abra Ajustes e toque em Levar os jogos para Forja/Jogos." : "Feche o jogo que está aberto e tente de novo.").setPositiveButton("Tentar de novo", (d, w) -> leva(a, m)).setNegativeButton("Agora não", null).show();
            return;
        }
        Partida.Espera e = new Partida.Espera(a, "Levando os jogos");
        Context c = a.getApplicationContext();
        Forja.FUNDO.execute(() -> {
            String erro = null; int[] n = new int[1];
            try {
                Mudanca.anota(diario(c), m.passos);
                n[0] = termina(c, m.passos, (i, p) -> { e.anda("Levando os jogos", i, m.passos.size()); return !e.parou; });
            } catch (IOException | RuntimeException x) { erro = String.valueOf(x.getMessage()); Log.w(Forja.TAG, "mudança: ", x); }
            String t = erro; int feitos = n[0];
            Forja.TELA.post(() -> {
                e.fecha();
                Forja.releJogos(a.isDestroyed() ? null : a, c);
                if (a.isFinishing() || a.isDestroyed()) return;
                new Sheet(a).setTitle(t != null ? "Não deu para levar" : feitos == m.passos.size() ? "Pronto, está tudo em Forja/Jogos" : "Foram " + feitos + " de " + m.passos.size())
                        .setMessage(t != null ? t + ". Nada foi apagado." : feitos == m.passos.size() ? "Daqui em diante, solte jogos, atualizações, DLC, traduções e mods de qualquer console em Forja/Jogos." : "O resto continua na pasta antiga e funciona de lá. Nada foi apagado.").setPositiveButton("OK", null).show();
            });
        });
    }

    /** O app fechou no meio de uma mudança que a pessoa pediu: termina antes de ler os jogos */
    static void continua(Context c) {
        List<Mudanca.Passo> l = Mudanca.le(diario(c));
        if (l == null) return;
        Log.i(Forja.TAG, "mudança pela metade: continua, " + l.size() + " item(ns)");
        termina(c, l, (i, p) -> true);
    }

    private static int termina(Context c, List<Mudanca.Passo> l, java.util.function.BiPredicate<Integer, Mudanca.Passo> segue) {
        List<Mudanca.Passo> feitos = Mudanca.faz(l, segue);
        Log.i(Forja.TAG, "mudança: " + feitos.size() + " de " + l.size() + " em Forja/Jogos");
        guardados(c, feitos);
        diario(c).delete();
        for (Console k : Console.values()) if (k != Console.SWITCH) Forja.PASTAS.jogos(k).delete();   // só sai a que ficou vazia
        return feitos.size();
    }

    /** O que o app tinha guardado com o caminho antigo: a versão escolhida de um jogo, por exemplo */
    static void guardados(Context c, List<Mudanca.Passo> feitos) { guardados(c, feitos, false); }
    /** soSeHa: um caminho só muda quando no lugar novo há o arquivo ou a pasta; o que ficou no outro lugar continua valendo lá */
    static void guardados(Context c, List<Mudanca.Passo> feitos, boolean soSeHa) {
        String[] l = new File(c.getDataDir(), "shared_prefs").list((d, n) -> n.endsWith(".xml"));
        if (l == null || feitos.isEmpty()) return;
        for (String n : l) {
            SharedPreferences p = c.getSharedPreferences(n.substring(0, n.length() - 4), Context.MODE_PRIVATE);
            SharedPreferences.Editor e = null;
            for (Map.Entry<String, ?> x : p.getAll().entrySet()) {
                if (x.getValue() instanceof String) { String v = (String) x.getValue(), q = soSeHa ? app.forja.core.Arrumacao.troca(v, feitos) : Mudanca.novo(v, feitos); if (!q.equals(v)) { if (e == null) e = p.edit(); e.putString(x.getKey(), q); } }
                else if (x.getValue() instanceof Set) {
                    Set<String> v = new HashSet<>(), q = new HashSet<>();
                    for (Object o : (Set<?>) x.getValue()) { v.add((String) o); q.add(soSeHa ? app.forja.core.Arrumacao.troca((String) o, feitos) : Mudanca.novo((String) o, feitos)); }
                    if (!q.equals(v)) { if (e == null) e = p.edit(); e.putStringSet(x.getKey(), q); }
                }
            }
            if (e != null) { e.commit(); Log.i(Forja.TAG, "mudança: caminhos trocados em " + n); }
        }
    }
}
