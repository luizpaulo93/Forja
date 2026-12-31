// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Os ajustes de um console novo, num arquivo que a biblioteca e o processo do jogo leem: um valor geral e, por cima, os de cada jogo. Cada opção se descreve
 * (nome, explicação, valores), e as duas telas, a da biblioteca e a do menu dentro do jogo, saem da mesma lista.
 */
public final class Opcoes {
    public static final class Opcao {
        public final String chave, grupo, icone, titulo, nota, padrao; public final String[] valores, nomes;
        /** Só vale na próxima vez que o jogo abrir */
        public boolean reabre;
        /** Parte do menu Qualidade: mudar à mão leva para Avançado */
        public boolean nivel;
        Opcao(String chave, String grupo, String icone, String titulo, String nota, String padrao, String... pares) {
            this.chave = chave; this.grupo = grupo; this.icone = icone; this.titulo = titulo; this.nota = nota; this.padrao = padrao;
            valores = new String[pares.length / 2]; nomes = new String[pares.length / 2];
            for (int i = 0; i < valores.length; i++) { valores[i] = pares[i * 2]; nomes[i] = pares[i * 2 + 1]; }
        }
        Opcao reabre() { reabre = true; return this; }
        Opcao nivel() { nivel = true; return this; }
        public boolean chaveLiga() { return valores.length == 2 && valores[0].equals("0") && valores[1].equals("1"); }
        public String nome(String v) { for (int i = 0; i < valores.length; i++) if (valores[i].equals(v)) return nomes[i]; return v; }
        public int indice(String v) { for (int i = 0; i < valores.length; i++) if (valores[i].equals(v)) return i; return 0; }
    }

    private final File arquivo;
    private JSONObject o;
    private long lido = -1;

    public Opcoes(File arquivo) { this.arquivo = arquivo; }

    private synchronized JSONObject tudo() {
        long t = arquivo.lastModified();
        if (o == null || t != lido) {
            lido = t;
            try { o = arquivo.isFile() ? new JSONObject(new String(Files.readAllBytes(arquivo.toPath()), StandardCharsets.UTF_8)) : new JSONObject(); }
            catch (IOException | JSONException e) { Log.w("Forja", arquivo.getName() + ": " + e); o = new JSONObject(); }
        }
        return o;
    }

    private JSONObject parte(String jogo) { return tudo().optJSONObject(jogo == null ? "geral" : "jogo " + jogo); }

    /** O valor escrito neste nível, sem procurar no geral */
    public synchronized String proprio(String jogo, String k) { JSONObject p = parte(jogo); return p == null || !p.has(k) ? null : p.optString(k); }

    public String le(String jogo, String k, String padrao) {
        String v = jogo == null ? null : proprio(jogo, k);
        if (v == null) v = proprio(null, k);
        return v == null ? padrao : v;
    }
    public String le(String jogo, Opcao q) {
        String v = le(jogo, q.chave, q.padrao);
        for (String x : q.valores) if (x.equals(v)) return v;
        return q.padrao;
    }

    /** null tira o valor */
    public synchronized void escreve(String jogo, String k, String v) {
        String p = jogo == null ? "geral" : "jogo " + jogo;
        try {
            JSONObject t = tudo(), x = t.optJSONObject(p);
            if (x == null) t.put(p, x = new JSONObject());
            if (v == null) x.remove(k); else x.put(k, v);
            File d = arquivo.getParentFile(), n = new File(d, arquivo.getName() + ".parte");
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("pasta " + d);
            Files.write(n.toPath(), t.toString().getBytes(StandardCharsets.UTF_8));
            if (!n.renameTo(arquivo)) throw new IOException("troca de " + arquivo);
            lido = arquivo.lastModified();
        } catch (IOException | JSONException e) { Log.w("Forja", arquivo.getName() + ": " + e); }
    }

    /** Os jogos com algum valor próprio */
    public synchronized List<String> jogos() {
        List<String> l = new ArrayList<>();
        for (java.util.Iterator<String> i = tudo().keys(); i.hasNext(); ) { String k = i.next(); if (k.startsWith("jogo ")) l.add(k.substring(5)); }
        return l;
    }

    /** Em todos os níveis, as chaves que começam com k e valem antigo passam a valer novo */
    public synchronized void troca(String k, String antigo, String novo) {
        List<String> l = jogos();
        l.add(null);
        for (String j : l) {
            JSONObject p = parte(j);
            List<String> mudam = new ArrayList<>();
            if (p != null) for (java.util.Iterator<String> i = p.keys(); i.hasNext(); ) { String x = i.next(); if (x.startsWith(k) && antigo.equals(p.optString(x))) mudam.add(x); }
            for (String x : mudam) escreve(j, x, novo);
        }
    }

    /** Os ajustes deste jogo voltam a ser os gerais */
    public synchronized void esquece(String jogo, List<Opcao> l) { for (Opcao q : l) escreve(jogo, q.chave, null); }

    public static List<String> grupos(List<Opcao> l) { List<String> g = new ArrayList<>(); for (Opcao q : l) if (!g.contains(q.grupo)) g.add(q.grupo); return g; }
}
