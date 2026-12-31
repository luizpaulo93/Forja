// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.peanuts.app.R;
import dev.peanuts.build.KitStage;
import dev.peanuts.build.PnkFeedClient;

/**
 * Os jogos de Switch que o Forja monta e a versão que cada um aceita. A lista vem no app (raw/aceitos, feita por scripts/lista_de_aceitos.py a partir dos kits publicados)
 * e ganha o que os kits mais novos trouxeram desde então, se o aparelho já os viu.
 */
public final class Aceitos {
    private Aceitos() {}

    public static final class Jogo {
        public final String id, nome, versoes;
        final GameSearch.Game busca;
        Jogo(String id, String nome, List<String[]> v, List<String> aka) { this.id = id; this.nome = nome; versoes = texto(v); busca = new GameSearch.Game(id, nome, aka, null); }
    }

    private static List<Jogo> lista;
    private static String de;

    /** Os que vêm no app: leve, serve para dizer quantos são */
    public static int quantos(Context c) { synchronized (Aceitos.class) { if (lista != null) return lista.size(); } return doApp(c).size(); }

    /** Todos, pelo nome. Lê o que ficou guardado da última busca de kits: fora da tela principal */
    public static List<Jogo> todos(Context c) {
        PnkFeedClient.FeedSnapshot s = PnkFeedClient.readCachedSnapshot(c);
        String marca = s.signatureVerified ? s.feedSerial + "|" + s.entries.size() : "";
        synchronized (Aceitos.class) { if (lista != null && marca.equals(de)) return lista; }
        Map<String, List<String[]>> v = doApp(c);
        Map<String, String> nomes = new HashMap<>(NOMES);
        for (PnkFeedClient.FeedEntry e : s.entries) {
            PnkFeedClient.KitVersion k = e.newest();
            if (k == null || k.stages.isEmpty()) continue;
            List<String[]> tem = v.get(e.titleId.toUpperCase(java.util.Locale.ROOT));
            boolean novo = tem == null;
            if (novo) { v.put(e.titleId.toUpperCase(java.util.Locale.ROOT), tem = new ArrayList<>()); nomes.put(e.titleId.toUpperCase(java.util.Locale.ROOT), e.name); }
            for (Map.Entry<String, KitStage> x : k.stages.entrySet()) {   // da mais velha para a mais nova
                String[] n = versao(x.getKey(), x.getValue());
                if (n == null) { if (novo && k.stages.size() == 1) tem.add(new String[] {"", "", ""}); continue; }
                boolean ha = false;
                for (String[] t : tem) ha |= n[1].isEmpty() ? n[0].equals(t[0]) : n[1].equals(t[1]);
                if (!ha) tem.add(0, n);
            }
        }
        List<Jogo> l = new ArrayList<>();
        for (Map.Entry<String, List<String[]>> x : v.entrySet()) { GameCatalog.Entry g = GameCatalog.of(c, x.getKey()); l.add(new Jogo(x.getKey(), nomes.get(x.getKey()), x.getValue(), g == null ? null : g.aka)); }
        l.sort((a, b) -> a.nome.compareToIgnoreCase(b.nome));
        synchronized (Aceitos.class) { lista = Collections.unmodifiableList(l); de = marca; return lista; }
    }

    /** O que combina com as palavras: {achados, parecidos}. Sem palavras, todos */
    public static List<List<Jogo>> busca(List<Jogo> todos, String q) {
        List<Jogo> a = new ArrayList<>(), p = new ArrayList<>();
        if (q == null || q.trim().isEmpty()) a.addAll(todos);
        else {
            Map<GameSearch.Game, Jogo> m = new HashMap<>();
            List<GameSearch.Game> g = new ArrayList<>();
            for (Jogo j : todos) { m.put(j.busca, j); g.add(j.busca); }
            GameSearch.Found f = GameSearch.find(g, q);
            for (GameSearch.Hit h : f.hits) a.add(m.get(h.game));
            for (GameSearch.Game x : f.close) p.add(m.get(x));
        }
        List<List<Jogo>> r = new ArrayList<>();
        r.add(a); r.add(p);
        return r;
    }

    private static final Map<String, String> NOMES = new HashMap<>();

    /** ID → versões, cada uma {número, nome, estado}, da mais nova para a mais velha */
    private static Map<String, List<String[]>> doApp(Context c) {
        Map<String, List<String[]>> m = new LinkedHashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getResources().openRawResource(R.raw.aceitos), StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] p = s.split("\t");
                if (p.length < 3) continue;
                List<String[]> v = new ArrayList<>();
                for (int i = 2; i < p.length; i++) v.add(p[i].split(":", 3));
                m.put(p[0], v);
                synchronized (NOMES) { NOMES.put(p[0], p[1]); }
            }
        } catch (IOException e) { Log.w("Forja", "aceitos: " + e); }
        return m;
    }

    /** O nome da versão como o kit o escreve; null quando ele não a diz */
    static String[] versao(String s, KitStage e) {
        String v = s.replaceAll("^\\(|\\)$", ""), estado = e.name().toLowerCase(java.util.Locale.ROOT);
        return v.equals("?") || v.isEmpty() ? null : v.matches("v\\d+") ? new String[] {v.substring(1), "", estado} : new String[] {"", v, estado};
    }

    /** "Versão 1.2.1, 1.2.0 ou 1.0.0 (sem atualização)" */
    static String texto(List<String[]> l) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            String[] v = l.get(i);
            s.append(i == 0 ? "" : i == l.size() - 1 ? " ou " : ", ");
            boolean base = v[0].equals("0");
            s.append(v[1].isEmpty() ? base ? "sem atualização" : v[0].isEmpty() ? "versão não informada" : "atualização v" + v[0] : v[1] + (base ? " (sem atualização)" : ""));
            if (v[2].equals("broken")) s.append(" (ainda não roda)");
        }
        return s.length() == 0 ? "Versão não informada" : Character.isDigit(s.charAt(0)) ? "Versão " + s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
