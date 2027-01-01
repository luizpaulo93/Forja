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
    public static final int TODOS = 0, SWITCH = 1, PS2 = 2, SNES = 3, N64 = 4, WIIU = 5, GAMECUBE = 6, WII = 7;
    private static Inicio atual;

    private final Activity a;
    private final LinearLayout continuar, avisos, ps2, mais;
    private final TextView conta;
    private String desenhado = "", noAlto = "";
    private Continuar.Jogo doSwitch;
    private final Runnable ouvinte = this::desenha;

    public static int console(Activity a) { int k = Forja.prefs(a).getInt("console", TODOS); return tem(k) ? k : TODOS; }

    /** The version line under the app's name */
    public static String versao(Activity a) {
        try { return "versão " + a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; }
    }

    /** Adds the bar and what goes over the Switch library. false: there is nothing under it to draw (no access to files yet, or the PS2 tab) */
    public static boolean monta(Activity a, LinearLayout content, Runnable denovo) {
        Tutorial.naPrimeiraVez(a);
        if (!Forja.inicio(a)) { if (Arruma.andando) Arruma.mostra(a, content, denovo); else if (Forja.permissao()) Cartao.fora(a, content); else acesso(a, content); return false; }
        int k = console(a);
        PUi.add(content, abas(a, k, denovo), 12);
        if (k == SWITCH) PUi.add(content, aceitos(a), 12);
        Inicio x = new Inicio(a, content, k);
        if (atual != null) Forja.deixa(atual.ouvinte);
        atual = x;
        Forja.ouve(x.ouvinte);
        x.desenha();
        Partida.voltou(a);
        SavesForja.passa(a, false);
        Cartao.recado(a);
        Passagem.retoma(a);
        if (k == TODOS) PUi.add(content, PUi.section(a, "Nintendo Switch"), 20);
        return k == TODOS || k == SWITCH;
    }

    /** Na aba do Switch, uma linha só: ao tocar, a lista dos jogos que o app monta, com a versão de cada um e a busca */
    private static View aceitos(Activity a) {
        LinearLayout c = PUi.listCard(a);
        Tela.linha(c, "list", "Jogos de Switch aceitos", "A lista completa, com a versão que cada um precisa ter", v -> JogosAceitos.abre(a, null));
        return c;
    }

    /** ABAS e NOMES andam juntos, na mesma ordem */
    private static final int[] ABAS = {TODOS, SWITCH, WIIU, PS2, WII, GAMECUBE, N64, SNES};
    private static final String[] NOMES = {"Todos", "Switch", "Wii U", "PS2", "Wii", "GameCube", "N64", "SNES"};

    /** Os consoles que o app tem: um núcleo que ainda não veio não ganha aba */
    static boolean tem(int k) { return k < SNES || Mais.de(de(k)) != null; }
    static Pastas.Console de(int k) { return k == SNES ? Pastas.Console.SNES : k == N64 ? Pastas.Console.N64 : k == WIIU ? Pastas.Console.WIIU : k == GAMECUBE ? Pastas.Console.GAMECUBE : k == WII ? Pastas.Console.WII : k == PS2 ? Pastas.Console.PS2 : Pastas.Console.SWITCH; }

    /** A barra dos consoles. Onde elas não cabem lado a lado, ela desliza */
    private static View abas(Activity a, int k, Runnable denovo) {
        List<Integer> l = new ArrayList<>(); List<String> n = new ArrayList<>();
        for (int i = 0; i < ABAS.length; i++) if (tem(ABAS[i])) { l.add(ABAS[i]); n.add(NOMES[i]); }
        PUi.Segmented s = new PUi.Segmented(a, n.toArray(new String[0]), Math.max(0, l.indexOf(k)), i -> { Forja.prefs(a).edit().putInt("console", l.get(i)).apply(); denovo.run(); });
        int cabe = Visual.conteudo(a), precisa = n.size() * 80;
        if (cabe >= precisa) return s;
        s.aperta();
        if (cabe >= n.size() * 56 * a.getResources().getConfiguration().fontScale) return s;
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.setOverScrollMode(View.OVER_SCROLL_NEVER);   // o efeito da ponta, enquanto dura, engole o toque seguinte
        h.setHorizontalFadingEdgeEnabled(true);
        h.setFadingEdgeLength(PUi.dp(a, 28));
        LinearLayout largo = new LinearLayout(a);   // o que desliza mede o filho sem limite e esquece a largura pedida; o de dentro a respeita
        largo.addView(s, new LinearLayout.LayoutParams(PUi.dp(a, precisa), LinearLayout.LayoutParams.WRAP_CONTENT));
        h.addView(largo);
        int i = l.indexOf(k);
        Tela.antesDoQuadro(h, () -> h.scrollTo(Math.max(0, PUi.dp(a, i * 80 + 40 - cabe / 2)), 0));
        return h;
    }

    /** MainActivity.onResume */
    public static void voltou(Activity a) { if (Cartao.mudou(a)) return; if (Forja.acesso()) Interna.olha(a); if (Forja.acesso() && Cartao.olhaOutra(a)) Forja.releJogos(a); if (Forja.permissao()) Vigia.comeca(a); if (Forja.acesso()) { Passagem.retoma(a); AbreMais.voltou(a); Partida.voltou(a); SavesForja.passa(a, false); Funcoes.olha(a); } }

    /** O alto de Ajustes: o que se usa no dia a dia, em poucas linhas. O resto fica em Avançado (SettingsPage) */
    public static void linhaSistema(Activity a, LinearLayout content) {
        LinearLayout c = PUi.listCard(a);
        boolean ps2 = Forja.bios(a) != null, sw = ForjaSwitch.temChaves(a) && ForjaSwitch.temFirmware(a);
        Tela.linha(c, "storage", "Aparelho ou cartão SD", Cartao.linha(a), v -> a.startActivity(new Intent(a, PaginaLugar.class)));
        Tela.linha(c, ps2 && sw ? "key" : "warning", "BIOS, chaves e firmware", "PS2: " + (ps2 ? "pronto" : "falta a BIOS") + " · Switch: " + (sw ? "pronto" : "falta arquivo"),
                v -> a.startActivity(new Intent(a, PaginaSistema.class)));
        Tela.linha(c, "saves", "Saves", "Passar para outro aparelho, sincronizar e voltar a um save antigo", v -> a.startActivity(new Intent(a, PaginaSaves.class)));
        Tela.linha(c, "controller", "Controles", PaginaControles.linha(a), v -> a.startActivity(new Intent(a, PaginaControles.class)));
        Tela.linha(c, "link", "Adicionar funções", Funcoes.linha(), v -> a.startActivity(new Intent(a, PaginaFuncoes.class)));
        int k = console(a);   // na aba de um console, os ajustes dele ficam a um toque
        if (k == PS2) Tela.linha(c, "quality", "Ajustes do PS2", "Imagem, som e controle dos jogos sem ajuste próprio", v -> a.startActivity(new Intent(a, AjustesPs2.class)));
        else if (k > SWITCH && Mais.de(de(k)) != null) Tela.linha(c, "quality", "Ajustes do " + JogosMais.nome(de(k)), "Imagem, som e controle dos jogos sem ajuste próprio", v -> a.startActivity(AjustesMais.intencao(a, de(k))));
        else Tela.linha(c, "quality", "Imagem e som de cada console", "Já vem no automático. Toque para mudar um deles", v -> consoles(a));
        PUi.add(content, c, 12);
    }
    /** Os ajustes de cada console, numa lista só */
    private static void consoles(Activity a) {
        List<String> n = new ArrayList<>(); List<Runnable> l = new ArrayList<>();
        n.add("Nintendo Switch"); l.add(() -> ForjaSwitch.ajustes(a));
        n.add("PlayStation 2"); l.add(() -> a.startActivity(new Intent(a, AjustesPs2.class)));
        for (Pastas.Console k : JogosMais.CONSOLES) if (Mais.de(k) != null) { n.add(JogosMais.nome(k)); l.add(() -> a.startActivity(AjustesMais.intencao(a, k))); }
        new dev.peanuts.ui.Sheet(a).setTitle("De qual console?").setItems(n.toArray(new String[0]), (d, w) -> l.get(w).run()).setNegativeButton("Fechar", null).show();
    }
    /** O que só aparece com Avançado aberto, além das seções do Switch */
    public static void linhasAvancadas(Activity a, LinearLayout content) {
        if (!Forja.acesso() || !LevaJogos.tem()) return;
        LinearLayout e = PUi.listCard(a);
        Tela.linha(e, "folder_games", "Levar os jogos para Forja/Jogos", "Juntar numa pasta só o que está nas pastas antigas de cada console. Você vê antes o que muda", v -> LevaJogos.toca(a));
        PUi.add(content, e, 12);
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
        LinearLayout t = PUi.row(a);
        conta = PUi.small(a, "");
        conta.setPadding(PUi.dp(a, 4), 0, 0, 0);   // na linha das capas e dos títulos
        t.addView(conta, PUi.weight());
        View b = PUi.action(a, R.drawable.ic_refresh, "Atualizar", PUi.Kind.TONAL, v -> Atualizar.toca(a)).pequena();
        t.addView(b, PUi.wrap());
        PUi.add(content, t, 14);
        ps2 = k != TODOS && k != PS2 ? null : new LinearLayout(a);
        if (ps2 != null) { ps2.setOrientation(LinearLayout.VERTICAL); PUi.add(content, ps2, 18); }
        mais = k != TODOS && k < SNES ? null : new LinearLayout(a);
        if (mais != null) { mais.setOrientation(LinearLayout.VERTICAL); PUi.add(content, mais, 18); }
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
        TextView s = PUi.body(a, "O Forja cria a pasta Forja na memória interna, com três pastas: Sistema, para a BIOS e as chaves, Jogos e Saves. Para isso, ligue o acesso a todos os arquivos.");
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
        java.util.Set<String> sw = ForjaSwitch.naBiblioteca;
        int n = k == PS2 ? JogosPs2.lista.size() : k >= SNES ? JogosMais.de(de(k)).size() : (sw == null ? 0 : sw.size()) + (k == TODOS ? JogosPs2.lista.size() + JogosMais.lista.size() : 0);
        boolean lendo = k == PS2 ? JogosPs2.varrendo : k >= SNES ? JogosMais.varrendo : sw == null || k == TODOS && (JogosPs2.varrendo || JogosMais.varrendo);
        conta.setText(lendo ? "Lendo a pasta de jogos…" : n == 0 ? "Nenhum jogo ainda" : n == 1 ? "1 jogo" : n + " jogos");
        String agora = k + "|" + Passagem.marca(a) + "|" + Onde.foraDoAlcance(a) + "|" + (Forja.sistema == null) + "|" + (Forja.bios(a) == null) + "|" + ForjaSwitch.temChaves(a) + "|" + ForjaSwitch.temFirmware(a) + "|" + Forja.erroFirmware + "|"
                + (n == 0 && lendo) + "|" + assina() + "|" + System.identityHashCode(SavesForja.duvidas) + "|" + System.identityHashCode(Separa.pendentes) + "|" + (k <= SWITCH ? faltaOJogo() : "") + "|" + a.getResources().getConfiguration().screenWidthDp;
        if (agora.equals(desenhado)) return;
        desenhado = agora;
        avisos.removeAllViews();
        View parada = Passagem.cartao(a);
        if (parada != null) avisos.addView(parada);
        List<String> falta = new ArrayList<>();
        if (Forja.sistema != null) {   // conferindo de novo, vale o que já se sabia: o aviso não some para voltar logo depois
            if ((k == PS2 || k == TODOS && !JogosPs2.lista.isEmpty()) && Forja.bios(a) == null) falta.add("BIOS do PS2");
            if (k <= SWITCH && !ForjaSwitch.temChaves(a)) falta.add("chaves do Switch");
            if (k <= SWITCH && !ForjaSwitch.temFirmware(a)) falta.add("firmware do Switch");
        }
        String erro = k <= SWITCH && Forja.sistema != null && ForjaSwitch.temChaves(a) && !ForjaSwitch.temFirmware(a) && Forja.sistema.firmware != null ? Forja.erroFirmware : null;
        if (erro != null && falta.size() == 1) {   // found and refused: not the same as missing
            LinearLayout c = PUi.listCard(a);
            Tela.linha(c, "warning", "O firmware do Switch não abriu", (Sistema.revisaoQueFalta(erro) >= 0 ? "As suas chaves são mais antigas do que ele." : "Ele foi encontrado, mas algo impediu a leitura.") + " Toque para ver o que fazer.",
                    v -> a.startActivity(new Intent(a, PaginaSistema.class)));
            PUi.add(avisos, c, parada == null ? 0 : 8);
        } else if (!falta.isEmpty()) {
            LinearLayout c = PUi.listCard(a);
            Tela.linha(c, "warning", falta.size() == 1 ? "Falta: " + falta.get(0) : "Faltam " + falta.size() + " arquivos seus",
                    (falta.size() == 1 ? "" : falta.get(0).substring(0, 1).toUpperCase(java.util.Locale.ROOT) + String.join(", ", falta).substring(1) + ". ") + "Coloque em Forja/Sistema e toque aqui para conferir.", v -> a.startActivity(new Intent(a, PaginaSistema.class)));
            Tela.linha(c, "question", "Como conseguir", "O passo a passo no tutorial", v -> Tutorial.abre(a, falta.get(0).startsWith("BIOS") ? "bios" : "chaves"));
            PUi.add(avisos, c, parada == null ? 0 : 8);
        }
        int la = Onde.foraDoAlcance(a);
        if (la > 0) {
            LinearLayout c = PUi.listCard(a);
            Tela.linha(c, "storage", "O cartão SD não está no aparelho", (la == 1 ? "1 jogo está nele e volta" : la + " jogos estão nele e voltam") + " para a lista quando o cartão voltar.", v -> a.startActivity(new Intent(a, PaginaLugar.class)));
            PUi.add(avisos, c, avisos.getChildCount() == 0 ? 0 : 8);
        }
        if (!Separa.pendentes.isEmpty()) { LinearLayout c = PUi.listCard(a); Separa.linhas(a, c, 3, null); PUi.add(avisos, c, avisos.getChildCount() == 0 ? 0 : 8); }
        if (k <= SWITCH && !ForjaSwitch.semJogo.isEmpty()) { LinearLayout c = PUi.listCard(a); semJogo(a, c); PUi.add(avisos, c, avisos.getChildCount() == 0 ? 0 : 8); }
        for (SavesForja.Duvida x : SavesForja.duvidas.values()) { LinearLayout c = PUi.listCard(a); PaginaSaves.linha(a, c, x, () -> { }); PUi.add(avisos, c, avisos.getChildCount() == 0 ? 0 : 8); }
        avisos.setVisibility(avisos.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        List<Integer> onde = new ArrayList<>();
        fileiras(ps2, h -> onde.add(h.getScrollX())); fileiras(mais, h -> onde.add(h.getScrollX()));
        if (ps2 != null) { if (k == PS2) grade(); else fileira(); }
        if (mais != null) { mais.removeAllViews(); if (k == TODOS) for (Pastas.Console x : JogosMais.CONSOLES) fileira(x); else grade(de(k)); mais.setVisibility(mais.getChildCount() == 0 ? View.GONE : View.VISIBLE); }
        List<HorizontalScrollView> hs = new ArrayList<>();
        fileiras(ps2, hs::add); fileiras(mais, hs::add);
        if (hs.size() == onde.size()) for (int i = 0; i < hs.size(); i++) { int x = onde.get(i); HorizontalScrollView h = hs.get(i); if (x > 0) Tela.antesDoQuadro(h, () -> h.scrollTo(x, 0)); }
    }

    private static String faltaOJogo() { StringBuilder s = new StringBuilder(); for (ForjaSwitch.SemJogo x : ForjaSwitch.semJogo) s.append(x.nome).append(x.temos).append(x.receita).append(';'); return s.toString(); }
    /** Jogos de Switch de que só há a atualização ou DLC na pasta: o nome, o que falta e, se for o caso, que ainda não há receita */
    private static void semJogo(Activity a, LinearLayout c) {
        List<ForjaSwitch.SemJogo> l = ForjaSwitch.semJogo;
        for (int i = 0; i < Math.min(3, l.size()); i++) { ForjaSwitch.SemJogo x = l.get(i); Tela.linha(c, "warning", x.nome + ": falta o jogo", "Na pasta só há " + x.temos + "." + (x.receita ? " Ponha também o arquivo do jogo." : " E o Forja ainda não tem a receita dele."), v -> explica(a, x)); }
        if (l.size() > 3) Tela.linha(c, "list", "Mais " + (l.size() - 3) + " sem o jogo", "Toque para ver todos", v -> Atualizar.toca(a));
    }
    private static void explica(Activity a, ForjaSwitch.SemJogo x) {
        new dev.peanuts.ui.Sheet(a).setTitle(x.nome).setMessage("Na pasta só há " + x.temos + " deste jogo:\n" + String.join("\n", x.arquivos.subList(0, Math.min(4, x.arquivos.size()))) + (x.arquivos.size() > 4 ? "\ne mais " + (x.arquivos.size() - 4) : "")
                + "\n\nFalta o jogo em si. No nome do arquivo, o número do jogo termina em 000, o da atualização em 800, e o de um DLC em outro número. Copie o jogo do seu console e ponha em Forja/Jogos: os dois se juntam sozinhos."
                + (x.receita ? "" : "\n\nO Forja ainda não tem a receita para montar este jogo. Mesmo com o arquivo certo, ele aparece na lista mas não abre até ela sair."))
                .setPositiveButton("OK", null).setNeutralButton("Jogos aceitos", (d, w) -> JogosAceitos.abre(a, null)).show();
    }

    private static void fileiras(LinearLayout l, java.util.function.Consumer<HorizontalScrollView> faz) { if (l != null) for (int i = 0; i < l.getChildCount(); i++) if (l.getChildAt(i) instanceof HorizontalScrollView) faz.accept((HorizontalScrollView) l.getChildAt(i)); }

    /** O que as listas mostram, na ordem em que mostram: lidas de novo sem nada de novo, a tela fica como está */
    private String assina() {
        StringBuilder s = new StringBuilder();
        if (ps2 != null) for (JogosPs2.Jogo j : recentes()) s.append(j.chave()).append(j.arquivo).append(j.nome).append(';');
        if (mais != null) for (JogosMais.Jogo j : recentesMais(null)) s.append(j.id()).append(j.nome).append(';');
        return s.toString();
    }
    private List<JogosMais.Jogo> recentesMais(Pastas.Console k) {
        List<JogosMais.Jogo> l = k == null ? new ArrayList<>(JogosMais.lista) : JogosMais.de(k);
        l.sort((x, y) -> Long.compare(JogosMais.jogado(a, y), JogosMais.jogado(a, x)));
        return l;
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
        if (k == TODOS || k == PS2) for (JogosPs2.Jogo j : JogosPs2.lista) if (JogosPs2.jogado(a, j) > 0 && (p == null || JogosPs2.jogado(a, j) > JogosPs2.jogado(a, p))) p = j;
        JogosPs2.Jogo ps = p;
        Continuar.Jogo j = k > SWITCH ? null : doSwitch;
        if (ps != null && (j == null || JogosPs2.jogado(a, ps) > j.quando))
            j = new Continuar.Jogo(true, ps.chave(), ps.nome, JogosPs2.jogado(a, ps), JogosPs2.tempo(a, ps), null, () -> Partida.joga(a, ps), () -> abre(ps)).ponto(Partida.ponto(a, ps) != null);
        JogosMais.Jogo u = null;
        if (k == TODOS || k >= SNES) for (JogosMais.Jogo x : JogosMais.lista) if ((k == TODOS || x.console == de(k)) && JogosMais.jogado(a, x) > 0 && (u == null || JogosMais.jogado(a, x) > JogosMais.jogado(a, u))) u = x;
        JogosMais.Jogo ma = u;
        boolean deMais = ma != null && (j == null || JogosMais.jogado(a, ma) > j.quando);
        if (deMais) j = new Continuar.Jogo(JogosMais.curto(ma.console), ma.id(), ma.nome, JogosMais.jogado(a, ma), JogosMais.tempo(a, ma), null, () -> AbreMais.joga(a, ma, false), () -> abre(ma)).ponto(AbreMais.temPonto(ma));
        String m = j == null ? "" : j.marca() + "|" + a.getResources().getConfiguration().screenWidthDp;
        if (m.equals(noAlto)) return;
        noAlto = m;
        continuar.removeAllViews();
        continuar.setVisibility(j == null ? View.GONE : View.VISIBLE);
        if (j != null) continuar.addView(Continuar.cartao(a, j, deMais ? quando -> JogosMais.capa(a, ma, quando) : j.console.equals("PS2") ? quando -> JogosPs2.capa(a, ps, quando) : null));
    }

    private void abre(JogosPs2.Jogo j) { a.startActivity(new Intent(a, PaginaPs2.class).putExtra("jogo", j.arquivo.getPath())); }

    private void abre(JogosMais.Jogo j) { a.startActivity(PaginaMais.intencao(a, j)); }

    /** Um dos consoles novos em Todos: uma fileira que desliza, só quando há jogos dele */
    private void fileira(Pastas.Console k) {
        List<JogosMais.Jogo> l = recentesMais(k);
        if (l.isEmpty() || Mais.de(k) == null) return;
        PUi.add(mais, PUi.section(a, JogosMais.nome(k) + (k == Pastas.Console.WIIU ? " (experimental)" : "")), mais.getChildCount() == 0 ? 0 : 18);
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout r = PUi.row(a);
        r.setGravity(Gravity.TOP);
        float alta = Visual.alta(JogosMais.nome(k));
        int cel = PUi.dp(a, Visual.capa(a, alta)), w = cel - PUi.dp(a, 8);
        for (JogosMais.Jogo j : l) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(cel, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.rightMargin = PUi.dp(a, PUi.GAP);
            r.addView(Tela.jogo(a, j, w, v -> abre(j)), p);
        }
        h.addView(r);
        PUi.add(mais, h, 10);
    }

    private void grade(Pastas.Console k) {
        List<JogosMais.Jogo> l = JogosMais.de(k);
        if (k == Pastas.Console.WIIU) PUi.add(mais, WiiU.aviso(a), 0);
        if (l.isEmpty()) {
            if (JogosMais.varrendo) return;
            String n = JogosMais.nome(k);
            LinearLayout c = PUi.card(a);
            PUi.add(c, PUi.heading(a, "Coloque seus jogos de " + n), 0);
            PUi.add(c, PUi.body(a, "Copie os jogos para Forja/Jogos e toque em Procurar. " + (k == Pastas.Console.WIIU ? "Valem WUA, WUX, WUD, WUHB, RPX e a pasta do jogo com code, content e meta." : k == Pastas.Console.WII ? "Valem RVZ, ISO, WBFS, GCZ, CISO, WIA e WAD. O app descobre o jogo e põe a capa." : k == Pastas.Console.GAMECUBE ? "Valem RVZ, ISO, GCM, GCZ, CISO, TGC e WIA. O app descobre o jogo e põe a capa." : "Vale qualquer formato, solto ou em ZIP, 7Z ou GZ: o app olha dentro do arquivo, descobre o jogo e põe a capa.")), 8);
            PUi.add(c, PUi.pair(a, PUi.button(a, "Procurar", PUi.Kind.PRIMARY, v -> Forja.confere(a, null)), PUi.button(a, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(a, Forja.PASTAS.tudo()))), 16);
            PUi.add(c, PUi.button(a, "Ver no tutorial como fazer", PUi.Kind.QUIET, v -> Tutorial.abre(a, k.name().toLowerCase(java.util.Locale.ROOT) + "_jogos")), 6);
            PUi.add(mais, c, 10);
            return;
        }
        float alta = Visual.alta(JogosMais.nome(k));
        int cel = Visual.capa(a, alta), cols = Visual.colunas(a, alta), w = PUi.dp(a, cel - 8);
        LinearLayout r = null;
        for (int i = 0; i < l.size(); i++) {
            if (i % cols == 0) { r = PUi.row(a); r.setGravity(Gravity.TOP); PUi.add(mais, r, i == 0 ? 8 : 12); }
            JogosMais.Jogo j = l.get(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(PUi.dp(a, cel), LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % cols > 0) p.leftMargin = PUi.dp(a, PUi.GAP);
            r.addView(Tela.jogo(a, j, w, v -> abre(j)), p);
        }
    }

    /** Todos: one row that slides */
    private void fileira() {
        ps2.removeAllViews();
        List<JogosPs2.Jogo> l = recentes();
        ps2.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
        if (l.isEmpty()) return;
        PUi.add(ps2, PUi.section(a, "PlayStation 2"), 0);
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.setOverScrollMode(View.OVER_SCROLL_NEVER);
        h.setClipToPadding(false);
        LinearLayout r = PUi.row(a);
        r.setGravity(Gravity.TOP);
        int cel = PUi.dp(a, Visual.capa(a, 1.4f)), w = cel - PUi.dp(a, 8);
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
        if (l.isEmpty()) {
            if (JogosPs2.varrendo) return;
            LinearLayout c = PUi.card(a);
            PUi.add(c, PUi.heading(a, "Coloque seus jogos de PS2"), 0);
            PUi.add(c, PUi.body(a, "Copie os discos para Forja/Jogos e toque em Procurar. Valem ISO, BIN, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, ELF e M3U."), 8);
            PUi.add(c, PUi.pair(a, PUi.button(a, "Procurar", PUi.Kind.PRIMARY, v -> Forja.confere(a, null)),
                    PUi.button(a, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(a, Forja.PASTAS.tudo()))), 16);
            PUi.add(c, PUi.button(a, "Ver no tutorial como fazer", PUi.Kind.QUIET, v -> Tutorial.abre(a, "ps2_jogos")), 6);
            PUi.add(ps2, c, 10);
            return;
        }
        int cel = Visual.capa(a, 1.4f), cols = Visual.colunas(a, 1.4f), w = PUi.dp(a, cel - 8);
        LinearLayout r = null;
        for (int i = 0; i < l.size(); i++) {
            if (i % cols == 0) { r = PUi.row(a); r.setGravity(Gravity.TOP); PUi.add(ps2, r, i == 0 ? 0 : 12); }
            JogosPs2.Jogo j = l.get(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(PUi.dp(a, cel), LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % cols > 0) p.leftMargin = PUi.dp(a, PUi.GAP);
            r.addView(Tela.jogo(a, j, w, v -> abre(j)), p);
        }
    }
}
