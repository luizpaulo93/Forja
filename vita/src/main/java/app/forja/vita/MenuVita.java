// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.vita;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

import app.forja.tela.AjustesMais;
import app.forja.tela.ListaOpcoes;
import app.forja.tela.Opcoes;
import app.forja.tela.Tela;
import app.forja.tela.Vita;
import dev.peanuts.app.Qualidade;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** O painel do jogo de PS Vita, igual ao dos outros consoles do Forja, com o jogo parado ao lado. O que só vale ao abrir reabre o jogo na volta */
final class MenuVita {
    private final JogoVita a;
    private final FrameLayout camada;
    private final LinearLayout corpo;
    private final ScrollView rola;
    private String aba = "";
    private boolean reabrir;

    MenuVita(JogoVita a) {
        this.a = a;
        camada = new FrameLayout(a);
        camada.setBackgroundColor(0x66050A18);
        camada.setOnClickListener(v -> fecha());
        int w = a.getResources().getDisplayMetrics().widthPixels;
        LinearLayout painel = new LinearLayout(a);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setClickable(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(PUi.col(a, R.color.pn_bg));
        float r = PUi.dp(a, 24);
        g.setCornerRadii(new float[] {r, r, 0, 0, 0, 0, r, r});
        painel.setBackground(g);
        painel.setClipToOutline(true);
        rola = new ScrollView(a);
        rola.setVerticalScrollBarEnabled(false);
        corpo = new LinearLayout(a);
        corpo.setOrientation(LinearLayout.VERTICAL);
        int m = PUi.dp(a, 18);
        corpo.setPadding(m, m, m, m * 2);
        rola.addView(corpo);
        painel.addView(rola, new LinearLayout.LayoutParams(-1, -1));
        camada.addView(painel, new FrameLayout.LayoutParams(Math.min(w * 52 / 100, PUi.dp(a, 460)), -1, Gravity.END));
    }

    void mostra() {
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(camada, new ViewGroup.LayoutParams(-1, -1));
        monta();
        corpo.post(() -> { View f = corpo.focusSearch(View.FOCUS_DOWN); if (f != null) f.requestFocus(); });
    }
    void frente() { camada.bringToFront(); }
    void tira() { if (camada.getParent() != null) ((ViewGroup) camada.getParent()).removeView(camada); }
    void volta() { if (aba.isEmpty()) fecha(); else vai(""); }
    private void fecha() {
        if (camada.getParent() == null) return;
        tira();
        if (reabrir) a.reabre(); else a.fechouMenu();
    }
    private void vai(String x) { aba = x; monta(); rola.scrollTo(0, 0); }

    private void monta() {
        corpo.removeAllViews();
        if (!aba.isEmpty()) {
            corpo.addView(PUi.header(a, PUi.back(a, v -> volta()), aba, null, null));
            if (aba.equals("Qualidade")) PUi.add(corpo, PUi.small(a, "Mudar qualquer um destes leva o jogo para o nível Avançado."), 8);
            LinearLayout c = Tela.cartao(corpo, null);
            for (Opcoes.Opcao q : Vita.LISTA) if (q.grupo.equals(aba)) ListaOpcoes.linha(a, c, q, false, fonte, this::monta);
            if (aba.equals("Controle")) Tela.linha(c, "touch_controls", "Mudar os botões de lugar", "Arraste cada um para onde quiser. Vale só para este jogo", v -> { tira(); a.edita(true); a.fechouMenu(); });
            if (reabrir) PUi.add(corpo, PUi.small(a, "Ao voltar, o jogo reabre para esta mudança valer. O PS Vita não guarda o ponto exato: salve dentro do jogo antes."), 10);
            return;
        }
        TextView t = PUi.title(a, a.nome == null ? "Jogo" : a.nome);
        t.setMaxLines(2);
        corpo.addView(t);
        PUi.add(corpo, PUi.action(a, R.drawable.ic_play, reabrir ? "Reabrir o jogo" : "Voltar ao jogo", PUi.Kind.PRIMARY, v -> fecha()), 14);
        PUi.add(corpo, PUi.button(a, "Sair do jogo", PUi.Kind.TONAL, v -> PUi.confirmDanger(a, "Sair do jogo?", "O PS Vita não guarda o ponto exato. O que não foi salvo dentro do jogo se perde.", "Sair", a::sai)), 8);
        PUi.add(corpo, PUi.small(a, "Salve dentro do jogo antes de sair"), 6);
        LinearLayout c = Tela.cartao(corpo, "Ajustes deste jogo");
        int n = Vita.MAIS.nivel(a, a.chave);
        Tela.linha(c, "gauge", "Qualidade", Qualidade.NOMES[n] + ". " + Vita.NOTAS[n], v -> qualidade());
        for (String g : Opcoes.grupos(Vita.LISTA)) if (!g.equals("Qualidade"))
            Tela.linha(c, g.equals("Imagem") ? "display" : g.equals("Desempenho") ? "cpu" : g.equals("Som") ? "audio" : g.equals("Controle") ? "controller" : "settings", g, AjustesMais.resumo(Vita.MAIS, g), v -> vai(g));
        if (reabrir) PUi.add(corpo, PUi.small(a, "Ao voltar, o jogo reabre para a mudança valer. Salve dentro do jogo antes."), 10);
    }

    private final ListaOpcoes.Fonte fonte = new ListaOpcoes.Fonte() {
        @Override public String le(Opcoes.Opcao q) { return a.v(q); }
        @Override public void escreve(Opcoes.Opcao q, String v) {
            if (q.reabre && !a.v(q).equals(v)) reabrir = true;
            Vita.MAIS.muda(a, a.chave, q, v);
            a.aplica();
        }
    };

    private void qualidade() {
        String[] l = new String[Qualidade.NOMES.length];
        for (int i = 0; i < l.length; i++) l[i] = Qualidade.NOMES[i] + ": " + Vita.NOTAS[i];
        new Sheet(a).setTitle("Qualidade").setSingleChoiceItems(l, Vita.MAIS.nivel(a, a.chave), (d, w) -> {
            d.dismiss();
            if (w == Qualidade.AVANCADO) { vai("Qualidade"); return; }
            Map<Opcoes.Opcao, String> antes = new HashMap<>();
            for (Opcoes.Opcao q : Vita.LISTA) if (q.nivel) antes.put(q, a.v(q));
            Vita.MAIS.nivel(a, a.chave, w);
            for (Opcoes.Opcao q : antes.keySet()) if (q.reabre && !antes.get(q).equals(a.v(q))) reabrir = true;
            a.aplica();
            monta();
        }).setNegativeButton("Cancelar", null).show();
    }
}
