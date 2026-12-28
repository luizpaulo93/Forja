// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import app.forja.core.Pastas;
import app.forja.core.Sistema;
import dev.peanuts.app.R;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;

/**
 * What Forja adds to Peanuts' Home (MainActivity.buildHome): the bar All, Switch, PS2 on top, a line that says what is missing from Forja/Sistema, and the
 * PS2 library. The Switch library under it is Peanuts' own
 */
public final class Inicio {
    public static final int TODOS = 0, SWITCH = 1, PS2 = 2;
    private static Inicio atual;

    private final Activity a;
    private final LinearLayout continuar, avisos, ps2;
    private String desenhado = "", noAlto = "";
    private Continuar.Jogo doSwitch;
    private final Runnable ouvinte = this::desenha;

    public static int console(Activity a) { return Forja.prefs(a).getInt("console", TODOS); }

    /** The version line under the app's name */
    public static String versao(Activity a) {
        try { return "versão " + a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; }
    }

    /** Adds the bar and what goes over the Switch library. false: there is nothing under it to draw (no access to files yet, or the PS2 tab) */
    public static boolean monta(Activity a, LinearLayout content, Runnable denovo) {
        Tutorial.naPrimeiraVez(a);
        if (!Forja.inicio(a)) { acesso(a, content); return false; }
        int k = console(a);
        PUi.add(content, new PUi.Segmented(a, new String[] {"Todos", "Switch", "PS2"}, k, i -> { Forja.prefs(a).edit().putInt("console", i).apply(); denovo.run(); }), 12);
        Inicio x = new Inicio(a, content, k);
        if (atual != null) Forja.deixa(atual.ouvinte);
        atual = x;
        Forja.ouve(x.ouvinte);
        x.desenha();
        Partida.voltou(a);
        SavesForja.passa(a, false);
        if (k == TODOS) PUi.add(content, PUi.section(a, "Nintendo Switch"), 20);
        return k != PS2;
    }

    /** MainActivity.onResume */
    public static void voltou(Activity a) { if (Forja.acesso()) { Partida.voltou(a); SavesForja.passa(a, false); } }

    /** The bar's Settings button on the PS2 tab */
    public static boolean ajustes(Activity a) {
        if (console(a) != PS2) return false;
        a.startActivity(new Intent(a, AjustesPs2.class));
        return true;
    }

    /** The first card of the Switch's Settings: what Forja/Sistema holds, for both consoles */
    public static void linhaSistema(Activity a, LinearLayout content) {
        LinearLayout c = PUi.listCard(a);
        boolean ps2 = Forja.bios(a) != null, sw = ForjaSwitch.temChaves(a) && ForjaSwitch.temFirmware(a);
        Tela.linha(c, ps2 && sw ? "key" : "warning", "BIOS, chaves e firmware", "PS2: " + (ps2 ? "pronto" : "falta a BIOS") + " · Switch: " + (sw ? "pronto" : "falta arquivo"),
                v -> a.startActivity(new Intent(a, PaginaSistema.class)));
        PUi.add(content, c, 12);
        LinearLayout d = PUi.listCard(a);
        Tela.linha(d, "controller", "Ajustes do PS2", "Imagem, som, controles, cartões de memória e pastas", v -> a.startActivity(new Intent(a, AjustesPs2.class)));
        PUi.add(content, d, 8);
        LinearLayout e = PUi.listCard(a);
        Tela.linha(e, "saves", "Saves", "Passar para outro aparelho, sincronizar e voltar a um save antigo", v -> a.startActivity(new Intent(a, PaginaSaves.class)));
        PUi.add(content, e, 8);
    }

    private Inicio(Activity a, LinearLayout content, int k) {
        this.a = a;
        continuar = new LinearLayout(a);
        continuar.setOrientation(LinearLayout.VERTICAL);
        continuar.setVisibility(View.GONE);
        PUi.add(content, continuar, 14);
        avisos = new LinearLayout(a);
        avisos.setOrientation(LinearLayout.VERTICAL);
        PUi.add(content, avisos, 12);
        ps2 = k == SWITCH ? null : new LinearLayout(a);
        if (ps2 != null) { ps2.setOrientation(LinearLayout.VERTICAL); PUi.add(content, ps2, 18); }
    }

    private static void acesso(Activity a, LinearLayout content) {
        LinearLayout c = PUi.card(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView i = new ImageView(a);
        i.setImageDrawable(Tela.icone(a, "folder"));
        c.addView(i, new LinearLayout.LayoutParams(PUi.dp(a, 56), PUi.dp(a, 56)));
        TextView t = PUi.heading(a, "Falta uma permissão para começar");
        t.setGravity(Gravity.CENTER);
        PUi.add(c, t, 12);
        TextView s = PUi.body(a, "O Forja cria a pasta Forja na memória interna, com um lugar para a BIOS, as chaves, os jogos e uma pasta para cada jogo. Para isso, ligue o acesso a todos os arquivos.");
        s.setGravity(Gravity.CENTER);
        PUi.add(c, s, 8);
        PUi.add(c, PUi.button(a, "Abrir a permissão", PUi.Kind.PRIMARY, v -> Forja.pedeAcesso(a)), 18);
        PUi.add(c, PUi.button(a, "Ver o tutorial", PUi.Kind.QUIET, v -> Tutorial.abre(a, null)), 6);
        PUi.add(content, c, 16);
    }

    private void desenha() {
        if (a.isFinishing() || a.isDestroyed()) return;
        int k = console(a);
        continua();
        String agora = k + "|" + Forja.conferindo + "|" + (Forja.sistema == null) + "|" + (Forja.bios(a) == null) + "|" + ForjaSwitch.temChaves(a) + "|" + ForjaSwitch.temFirmware(a) + "|" + Forja.erroFirmware + "|"
                + JogosPs2.varrendo + "|" + System.identityHashCode(JogosPs2.lista) + "|" + a.getResources().getConfiguration().screenWidthDp;
        if (agora.equals(desenhado)) return;
        desenhado = agora;
        avisos.removeAllViews();
        List<String> falta = new ArrayList<>();
        if (Forja.sistema != null && !Forja.conferindo) {
            if (k != SWITCH && Forja.bios(a) == null && (k == PS2 || !JogosPs2.lista.isEmpty())) falta.add("BIOS do PS2");
            if (k != PS2 && !ForjaSwitch.temChaves(a)) falta.add("chaves do Switch");
            if (k != PS2 && !ForjaSwitch.temFirmware(a)) falta.add("firmware do Switch");
        }
        String erro = k != PS2 && Forja.sistema != null && !Forja.conferindo && ForjaSwitch.temChaves(a) && !ForjaSwitch.temFirmware(a) && Forja.sistema.firmware != null ? Forja.erroFirmware : null;
        if (erro != null && falta.size() == 1) {   // found and refused: not the same as missing
            LinearLayout c = PUi.listCard(a);
            Tela.linha(c, "warning", "O firmware do Switch não abriu", (Sistema.revisaoQueFalta(erro) >= 0 ? "As suas chaves são mais antigas do que ele." : "Ele foi encontrado, mas algo impediu a leitura.") + " Toque para ver o que fazer.",
                    v -> a.startActivity(new Intent(a, PaginaSistema.class)));
            avisos.addView(c);
        } else if (!falta.isEmpty()) {
            LinearLayout c = PUi.listCard(a);
            Tela.linha(c, "warning", falta.size() == 1 ? "Falta: " + falta.get(0) : "Faltam " + falta.size() + " arquivos seus",
                    (falta.size() == 1 ? "" : String.join(", ", falta) + ". ") + "Coloque em Forja/Sistema e toque aqui para conferir.", v -> a.startActivity(new Intent(a, PaginaSistema.class)));
            Tela.linha(c, "question", "Como conseguir", "O passo a passo no tutorial", v -> Tutorial.abre(a, falta.get(0).startsWith("BIOS") ? "bios" : "chaves"));
            avisos.addView(c);
        }
        avisos.setVisibility(falta.isEmpty() ? View.GONE : View.VISIBLE);
        if (ps2 != null) { if (k == PS2) grade(); else fileira(); }
    }

    /** A biblioteca do Switch diz qual foi o último jogo dela (Library.render) */
    public static void ultimoSwitch(Activity a, Continuar.Jogo j) {
        Inicio x = atual;
        if (x == null || x.a != a) return;
        x.doSwitch = j == null ? null : j.ponto(dev.peanuts.GameReturn.aberto(a, j.chave));
        x.continua();
    }

    /** O cartão Continuar: o último jogo aberto, do console da aba; some quando nenhum foi aberto */
    private void continua() {
        int k = console(a);
        JogosPs2.Jogo p = null;
        if (k != SWITCH) for (JogosPs2.Jogo j : JogosPs2.lista) if (JogosPs2.jogado(a, j) > 0 && (p == null || JogosPs2.jogado(a, j) > JogosPs2.jogado(a, p))) p = j;
        JogosPs2.Jogo ps = p;
        Continuar.Jogo j = k == PS2 ? null : doSwitch;
        if (ps != null && (j == null || JogosPs2.jogado(a, ps) > j.quando))
            j = new Continuar.Jogo(true, ps.chave(), ps.nome, JogosPs2.jogado(a, ps), JogosPs2.tempo(a, ps), null, () -> Partida.joga(a, ps), () -> abre(ps)).ponto(Partida.ponto(a, ps) != null);
        String m = j == null ? "" : j.marca() + "|" + a.getResources().getConfiguration().screenWidthDp;
        if (m.equals(noAlto)) return;
        noAlto = m;
        continuar.removeAllViews();
        continuar.setVisibility(j == null ? View.GONE : View.VISIBLE);
        if (j != null) continuar.addView(Continuar.cartao(a, j, j.ps2 ? quando -> JogosPs2.capa(a, ps, quando) : null));
    }

    private void abre(JogosPs2.Jogo j) { a.startActivity(new Intent(a, PaginaPs2.class).putExtra("jogo", j.arquivo.getPath())); }

    /** Todos: one row that slides */
    private void fileira() {
        ps2.removeAllViews();
        List<JogosPs2.Jogo> l = recentes();
        ps2.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
        if (l.isEmpty()) return;
        PUi.add(ps2, PUi.section(a, "PlayStation 2"), 0);
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipToPadding(false);
        LinearLayout r = PUi.row(a);
        r.setGravity(Gravity.TOP);
        int cel = PUi.dp(a, ForjaSwitch.capaDp(a)), w = cel - PUi.dp(a, 8);   // o tamanho das capas de Switch logo abaixo
        for (JogosPs2.Jogo j : l) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(cel, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.rightMargin = PUi.dp(a, PUi.GAP);
            r.addView(Tela.jogo(a, j, w, v -> abre(j)), p);
        }
        h.addView(r);
        PUi.add(ps2, h, 10);
    }

    private List<JogosPs2.Jogo> recentes() {
        List<JogosPs2.Jogo> l = new ArrayList<>(JogosPs2.lista);
        l.sort((x, y) -> Long.compare(JogosPs2.jogado(a, y), JogosPs2.jogado(a, x)));   // stable: never played ones stay by name
        return l;
    }

    private void grade() {
        ps2.removeAllViews();
        ps2.setVisibility(View.VISIBLE);
        List<JogosPs2.Jogo> l = JogosPs2.lista;
        LinearLayout topo = PUi.row(a);
        topo.addView(PUi.small(a, JogosPs2.varrendo ? "Lendo a pasta de jogos…" : l.isEmpty() ? "Nenhum jogo ainda" : l.size() == 1 ? "1 jogo" : l.size() + " jogos"), PUi.weight());
        topo.addView(PUi.iconButton(a, R.drawable.ic_search, "Procurar jogos novos na pasta", PUi.Kind.QUIET, v -> Forja.confere(a, null)));
        PUi.add(ps2, topo, 0);
        if (l.isEmpty()) {
            if (JogosPs2.varrendo) return;
            LinearLayout c = PUi.card(a);
            PUi.add(c, PUi.heading(a, "Coloque seus jogos de PS2"), 0);
            PUi.add(c, PUi.body(a, "Copie os discos para Forja/PS2/Jogos e toque em Procurar. Valem ISO, BIN, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, ELF e M3U."), 8);
            PUi.add(c, PUi.pair(a, PUi.button(a, "Procurar", PUi.Kind.PRIMARY, v -> Forja.confere(a, null)),
                    PUi.button(a, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(a, Forja.PASTAS.jogos(Pastas.Console.PS2)))), 16);
            PUi.add(c, PUi.button(a, "Ver no tutorial como fazer", PUi.Kind.QUIET, v -> Tutorial.abre(a, "ps2_jogos")), 6);
            PUi.add(ps2, c, 10);
            return;
        }
        int cel = ForjaSwitch.capaDp(a), cols = Math.max(1, (Math.min(a.getResources().getConfiguration().screenWidthDp, 900) - 40 + PUi.GAP) / (cel + PUi.GAP)), w = PUi.dp(a, cel - 8);
        LinearLayout r = null;
        for (int i = 0; i < l.size(); i++) {
            if (i % cols == 0) { r = PUi.row(a); r.setGravity(Gravity.TOP); PUi.add(ps2, r, i == 0 ? 8 : 12); }
            JogosPs2.Jogo j = l.get(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(PUi.dp(a, cel), LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % cols > 0) p.leftMargin = PUi.dp(a, PUi.GAP);
            r.addView(Tela.jogo(a, j, w, v -> abre(j)), p);
        }
    }
}
