// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Mistura;
import app.forja.core.Pastas.Console;
import dev.peanuts.PeanutsPrefs;

/**
 * Onde cada console procura jogos. Forja/Jogos serve a todos. As pastas de um console só, de até o 0.1.8, continuam valendo só para ele. As que a pessoa acrescentou nos
 * ajustes de um console valem para todos, e só o dono delas aceita um arquivo que não diz o que é.
 */
public final class PastasDeJogos {
    private PastasDeJogos() {}

    private static String nome(Console k) { return k == Console.PS2 ? "ps2_pastas" : "pastas_" + k.name(); }

    /** As que a pessoa acrescentou nos ajustes deste console */
    static List<File> extras(Context c, Console k) {
        List<File> l = new ArrayList<>();
        if (k == Console.SWITCH) { File minha = Forja.PASTAS.jogos(k); for (String s : PeanutsPrefs.gameDirs(c)) if (!new File(s).equals(minha) && !doForja(new File(s))) l.add(new File(s)); return l; }
        try { JSONArray a = new JSONArray(Forja.prefs(c).getString(nome(k), "[]")); for (int i = 0; i < a.length(); i++) if (!doForja(new File(a.getString(i)))) l.add(new File(a.getString(i))); } catch (JSONException e) { /* nenhuma */ }
        return l;
    }
    /** Uma pasta do cartão que a pessoa tinha acrescentado passa a ser do próprio Forja quando ele muda para lá */
    private static boolean doForja(File f) {
        if (f.equals(Forja.PASTAS.tudo())) return true;
        for (Console k : Console.values()) if (f.equals(Forja.PASTAS.jogos(k))) return true;
        return false;
    }
    private static void extras(Context c, Console k, List<File> l) {
        if (k == Console.SWITCH) { List<String> s = new ArrayList<>(); s.add(Forja.PASTAS.jogos(k).getPath()); for (File f : l) s.add(f.getPath()); PeanutsPrefs.gameDirs(c, s); return; }
        JSONArray a = new JSONArray();
        for (File f : l) a.put(f.getPath());
        Forja.prefs(c).edit().putString(nome(k), a.toString()).apply();
    }

    /** As da pessoa, de todos os consoles */
    static List<File> daPessoa(Context c) {
        List<File> l = new ArrayList<>();
        for (Console k : Console.values()) l = Mistura.juntas(l, extras(c, k));
        return l;
    }
    /** Acrescenta uma, para todos os consoles. false: já estava */
    static boolean poe(Context c, Console k, File f) {
        if (todas(c, k).contains(f)) return false;
        List<File> l = extras(c, k);
        l.add(f);
        extras(c, k, l);
        return true;
    }
    static void tira(Context c, File f) { for (Console k : Console.values()) { List<File> l = extras(c, k); if (l.remove(f)) extras(c, k, l); } }

    /** As deste console: a pasta antiga dele e as que a pessoa acrescentou nele */
    static List<File> proprias(Context c, Console k) { List<File> l = new ArrayList<>(); l.add(Forja.PASTAS.jogos(k)); return Mistura.juntas(l, extras(c, k)); }
    /** As que servem a todos: nelas só vale o que o conteúdo diz que é deste console */
    static List<File> mistas(Context c, Console k) {
        List<File> l = new ArrayList<>(), minhas = proprias(c, k);
        l.add(Forja.PASTAS.tudo());
        for (File f : daPessoa(c)) if (!minhas.contains(f)) l.add(f);
        return l;
    }
    /** Para os ajustes: a de todos na frente, a antiga deste console, e as da pessoa */
    static List<File> todas(Context c, Console k) { List<File> l = new ArrayList<>(); l.add(Forja.PASTAS.tudo()); l.add(Forja.PASTAS.jogos(k)); return Mistura.juntas(l, daPessoa(c)); }

    /** O que a biblioteca do Switch lê além das pastas dela. O que ela monta continua indo para Forja/Switch/Jogos */
    public static List<String> paraSwitch(Context c) { List<String> l = new ArrayList<>(); for (File f : mistas(c, Console.SWITCH)) l.add(f.getPath()); return l; }
}
