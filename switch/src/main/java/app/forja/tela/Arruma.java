// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import app.forja.core.Arrumacao;
import app.forja.core.Lugar;
import app.forja.core.Mudanca;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import dev.peanuts.app.AppStorage;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;

/**
 * Antes de o app ler qualquer coisa: as pastas dos consoles, que até o 0.1.9 ficavam direto em Forja, vão para dentro de Sistema (Arrumacao), e o que o app guardou com o
 * caminho antigo passa a falar do novo. O que vai mudar é anotado antes; se o app fechar no meio, ele continua ao abrir. Enquanto isso a tela inicial espera.
 */
final class Arruma {
    private Arruma() {}
    private static final int VEZ = 1;

    private static boolean feita;
    static volatile boolean andando;
    private static Runnable depois;

    private static File diario(Context c) { return new File(c.getFilesDir(), "arruma.tsv"); }

    /** Na linha da tela, com a pasta ao alcance. false: está arrumando, e a tela se monta de novo quando acabar */
    static boolean pronta(Activity a) {
        if (feita) return true;
        if (andando) return false;
        Context c = a.getApplicationContext();
        File raiz = Lugar.raiz();
        List<Mudanca.Passo> l = Arrumacao.plano(raiz), antes = Mudanca.le(diario(c));
        boolean textos = !marca(raiz).equals(Forja.prefs(c).getString("arruma_textos", null));
        if (l.isEmpty() && antes == null && (!textos || !raiz.isDirectory())) { if (textos) anota(c, raiz); feita = true; return true; }
        // com um jogo aberto ou em montagem, os arquivos dele estão em uso: fica para a próxima vez, e o app usa as pastas onde estão
        if (Vigia.aberto(c) || ForjaSwitch.montando()) { feita = true; return true; }
        andando = true;
        Forja.FUNDO.execute(() -> {
            try { faz(c, raiz, l, antes); } catch (IOException | RuntimeException e) { Log.w(Forja.TAG, "arrumação: ", e); }
            Forja.TELA.post(() -> { andando = false; feita = true; Runnable r = depois; depois = null; if (r != null) r.run(); android.app.Activity t = Vigia.tela(); if (t != null && Cartao.naTela(t)) Inicio.voltou(t); });   // o que a volta para o app olha esperava as pastas ficarem prontas
        });
        return false;
    }
    private static String marca(File raiz) { return raiz.getPath() + "|" + VEZ; }
    private static void anota(Context c, File raiz) { Forja.prefs(c).edit().putString("arruma_textos", marca(raiz)).commit(); }

    private static void faz(Context c, File raiz, List<Mudanca.Passo> plano, List<Mudanca.Passo> antes) throws IOException {
        long t0 = System.currentTimeMillis();
        List<Mudanca.Passo> l = new ArrayList<>(plano);
        if (antes != null) for (Mudanca.Passo p : antes) { boolean ja = false; for (Mudanca.Passo q : l) ja |= q.de.equals(p.de); if (!ja && p.de.toPath().startsWith(raiz.toPath())) l.add(p); }
        boolean jogos = false;
        for (Console k : Console.values()) { File v = new File(new File(raiz, k.pasta), Pastas.JOGOS); String[] n = v.list(); if (n != null) for (String x : n) jogos |= !x.startsWith("."); }
        if (!l.isEmpty()) Mudanca.anota(diario(c), l);
        List<Mudanca.Passo> foram = Arrumacao.faz(raiz, l, new SimpleDateFormat("yyyy-MM-dd HH'h'mm", Locale.ROOT).format(new Date()));
        for (Mudanca.Passo p : l) if (!foram.contains(p)) Log.w(Forja.TAG, "arrumação: não saiu do lugar " + p.de);
        LevaJogos.guardados(c, foram);
        Cartao.chaves(c, foram);
        List<Mudanca.Passo> t = new ArrayList<>(foram);
        // quem trocou de lugar com o 0.1.9: os arquivos copiados ainda falavam da pasta de antes
        List<File> velhas = new ArrayList<>();
        velhas.add(Lugar.doAparelho());
        String v = Forja.prefs(c).getString("raiz_antes", null);
        if (v != null && !velhas.contains(new File(v))) velhas.add(new File(v));
        Pastas p = Forja.PASTAS;
        List<Mudanca.Passo> g = new ArrayList<>();
        for (File o : velhas) if (!o.equals(raiz)) {
            for (Console k : Console.values()) { Mudanca.Passo x = new Mudanca.Passo(new File(o, k.pasta), p.console(k)); t.add(x); g.add(x); }
            g.add(new Mudanca.Passo(new File(o, Pastas.SISTEMA), new File(raiz, Pastas.SISTEMA)));
            t.add(new Mudanca.Passo(new File(o, Pastas.DLL), p.sistema()));
            t.add(new Mudanca.Passo(o, raiz));
            File x = AppStorage.root(c, o), y = AppStorage.root(c);
            if (!x.equals(y)) for (String n : AppStorage.MOVES) t.add(new Mudanca.Passo(new File(x, n), new File(y, n)));
        }
        // um cartão que ainda estava com as pastas do 0.1.9: na troca, os ajustes só mudam para o que já existe lá, e as pastas novas só existem desde agora
        if (!foram.isEmpty()) LevaJogos.guardados(c, g, true);
        if (!t.isEmpty()) {
            int n = Arrumacao.textos(c.getFilesDir(), 2, Arrumacao.AJUSTES, t) + Arrumacao.textos(new File(AppStorage.root(c), "packs"), 2, Arrumacao.AJUSTES, t) + Arrumacao.textos(p.tudo(), 4, Arrumacao.LISTAS, t);
            for (Console k : Console.values()) n += Arrumacao.textos(p.jogos(k), 5, Arrumacao.LISTAS, t);
            for (Console k : new Console[] {Console.PS2, Console.WII, Console.WIIU}) n += Arrumacao.textos(new File(p.console(k), Pastas.DADOS), 3, Arrumacao.AJUSTES, t);
            Log.i(Forja.TAG, "arrumação: " + foram.size() + " de " + l.size() + " pastas, caminhos trocados em " + n + " arquivos, " + (System.currentTimeMillis() - t0) + " ms");
        }
        SharedPreferences.Editor e = Forja.prefs(c).edit().putString("arruma_textos", marca(raiz));
        // os jogos que estavam nas pastas antigas: a oferta de juntar todos em Forja/Jogos vale de novo
        if (jogos) e.remove("leva_oferecido");
        e.commit();
        diario(c).delete();
    }

    /** A tela inicial enquanto isso */
    static void mostra(Activity a, LinearLayout content, Runnable denovo) {
        depois = () -> { if (!a.isFinishing() && !a.isDestroyed()) denovo.run(); };
        LinearLayout c = PUi.card(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(new ProgressBar(a), new LinearLayout.LayoutParams(PUi.dp(a, 48), PUi.dp(a, 48)));
        TextView t = PUi.heading(a, "Arrumando a pasta Forja");
        t.setGravity(Gravity.CENTER);
        PUi.add(c, t, 12);
        TextView s = PUi.body(a, "O que é do app vai para dentro de Sistema, e ficam à vista só Sistema, Jogos e Saves. Os jogos, os saves e os mods continuam os mesmos.");
        s.setGravity(Gravity.CENTER);
        PUi.add(c, s, 8);
        PUi.add(content, c, 16);
    }
}
