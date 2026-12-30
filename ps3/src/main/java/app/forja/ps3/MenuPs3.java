// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps3;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.forja.tela.AjustesMais;
import app.forja.tela.ListaOpcoes;
import app.forja.tela.Opcoes;
import app.forja.tela.Ps3;
import app.forja.tela.Tela;
import dev.peanuts.app.Qualidade;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** O painel do programa, com ele parado e à vista ao lado */
final class MenuPs3 {
    private final JogoPs3 a; private final FrameLayout camada; private final LinearLayout corpo; private final ScrollView rola;
    private String aba = ""; private boolean reabrir;

    MenuPs3(JogoPs3 a) {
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
    void volta() { if (aba.isEmpty()) fecha(); else { aba = ""; monta(); } }
    private void fecha() {
        if (camada.getParent() == null) return;
        ((ViewGroup) camada.getParent()).removeView(camada);
        if (reabrir) { a.reabre(); return; }
        a.fechouMenu();
    }
    private void vai(String x) { aba = x; monta(); rola.scrollTo(0, 0); }

    private void monta() {
        corpo.removeAllViews();
        if (!aba.isEmpty()) { corpo.addView(PUi.header(a, PUi.back(a, v -> volta()), aba, null, null)); ajustes(aba); return; }
        TextView t = PUi.title(a, a.nome == null ? "Programa" : a.nome);
        t.setMaxLines(2);
        corpo.addView(t);
        PUi.add(corpo, PUi.action(a, R.drawable.ic_play, "Voltar ao jogo", PUi.Kind.PRIMARY, v -> fecha()), 14);
        PUi.add(corpo, PUi.button(a, "Sair do jogo", PUi.Kind.TONAL, v -> { ((ViewGroup) camada.getParent()).removeView(camada); a.sai(); }), 8);
        PUi.add(corpo, PUi.small(a, "No PS3 o app ainda não guarda o ponto exato. Salve dentro do programa antes de sair, se ele tiver como."), 6);
        int n = Ps3.MAIS.nivel(a, a.chave);
        LinearLayout c = Tela.cartao(corpo, "Ajustes deste jogo");
        Tela.linha(c, "gauge", "Qualidade", Qualidade.NOMES[n] + ". " + Ps3.MAIS.notas()[n], v -> qualidade());
        for (String g : Opcoes.grupos(Ps3.LISTA)) if (!g.equals("Qualidade")) Tela.linha(c, AjustesMais.icone(g), g, AjustesMais.resumo(Ps3.MAIS, g), v -> vai(g));
    }

    private final ListaOpcoes.Fonte fonte = new ListaOpcoes.Fonte() {
        @Override public String le(Opcoes.Opcao q) { return a.valor(q); }
        @Override public void escreve(Opcoes.Opcao q, String v) { String antes = a.valor(q); Ps3.MAIS.muda(a, a.chave, q, v); if (q.reabre && !antes.equals(v)) reabrir = true; a.aplica(); }
    };
    private void ajustes(String grupo) {
        if (grupo.equals("Qualidade")) PUi.add(corpo, PUi.small(a, "Mudar isto leva o jogo para o nível Avançado."), 8);
        LinearLayout c = Tela.cartao(corpo, null);
        for (Opcoes.Opcao q : Ps3.LISTA) if (q.grupo.equals(grupo)) ListaOpcoes.linha(a, c, q, false, fonte, this::monta);
        if (reabrir) PUi.add(corpo, PUi.small(a, "Ao voltar, o programa reabre sozinho para esta mudança valer."), 10);
    }
    private void qualidade() {
        String[] l = new String[Qualidade.NOMES.length];
        for (int i = 0; i < l.length; i++) l[i] = Qualidade.NOMES[i] + ": " + Ps3.MAIS.notas()[i];
        new Sheet(a).setTitle("Qualidade").setSingleChoiceItems(l, Ps3.MAIS.nivel(a, a.chave), (d, w) -> {
            d.dismiss();
            if (w == Qualidade.AVANCADO) { vai("Qualidade"); return; }
            String antes = a.valor(Ps3.RESOLUCAO);
            Ps3.MAIS.nivel(a, a.chave, w);
            if (!antes.equals(a.valor(Ps3.RESOLUCAO))) reabrir = true;
            monta();
        }).setNegativeButton("Cancelar", null).show();
    }
}
