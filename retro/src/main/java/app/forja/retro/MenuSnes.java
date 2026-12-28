// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import app.forja.tela.ListaOpcoes;
import app.forja.tela.Opcoes;
import app.forja.tela.Snes;
import app.forja.tela.Tela;
import dev.peanuts.app.Qualidade;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** O painel do jogo de Super Nintendo, com o jogo parado e à vista ao lado: cada ajuste de imagem aparece na hora */
final class MenuSnes {
    private final JogoSnes a;
    private final FrameLayout camada;
    private final LinearLayout corpo;
    private final ScrollView rola;
    private String aba = "";
    private boolean reabrir;

    MenuSnes(JogoSnes a) {
        this.a = a;
        camada = new FrameLayout(a);
        camada.setBackgroundColor(0x66050A18);
        camada.setOnClickListener(v -> fecha());
        int w = a.getResources().getDisplayMetrics().widthPixels, h = a.getResources().getDisplayMetrics().heightPixels;
        boolean pe = h > w;
        LinearLayout painel = new LinearLayout(a);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setClickable(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(PUi.col(a, R.color.pn_bg));
        float r = PUi.dp(a, 24);
        g.setCornerRadii(pe ? new float[] {r, r, r, r, 0, 0, 0, 0} : new float[] {r, r, 0, 0, 0, 0, r, r});
        painel.setBackground(g);
        painel.setClipToOutline(true);
        rola = new ScrollView(a);
        rola.setVerticalScrollBarEnabled(false);
        corpo = new LinearLayout(a);
        corpo.setOrientation(LinearLayout.VERTICAL);
        int m = PUi.dp(a, 18);
        corpo.setPadding(m, m, m, m * 2);
        rola.addView(corpo);
        painel.addView(rola, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams p = pe ? new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h * 58 / 100, Gravity.BOTTOM)
                : new FrameLayout.LayoutParams(Math.min(w * 52 / 100, PUi.dp(a, 460)), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        camada.addView(painel, p);
        camada.setOnKeyListener((v, k, e) -> false);
    }

    void mostra() {
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(camada, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
        if (aba.isEmpty()) inicio();
        else {
            corpo.addView(PUi.header(a, PUi.back(a, v -> volta()), aba, null, null));
            switch (aba) {
                case "Salvar o ponto": pontos(true); break;
                case "Carregar um ponto": pontos(false); break;
                case "Trapaças": trapacas(); break;
                default: ajustes(aba);
            }
        }
    }

    private void inicio() {
        TextView t = PUi.title(a, a.nome == null ? "Super Nintendo" : a.nome);
        t.setMaxLines(2);
        corpo.addView(t);
        PUi.add(corpo, PUi.action(a, R.drawable.ic_play, "Voltar ao jogo", PUi.Kind.PRIMARY, v -> fecha()), 14);
        LinearLayout c = Tela.cartao(corpo, null);
        Tela.linha(c, "save_down", "Salvar o ponto", "Guarda este exato momento em um dos lugares", v -> vai("Salvar o ponto"));
        Tela.linha(c, "save_up", "Carregar um ponto", "Volta a um momento guardado", v -> vai("Carregar um ponto"));
        Tela.linha(c, "fast_forward", "Avanço rápido", Snes.VELOCIDADE.nome(a.valor(Snes.VELOCIDADE)), null).toggle(a, a.estaAcelerando(), (x, on) -> a.acelera(on));
        int n = Snes.nivel(a, a.chave);
        c = Tela.cartao(corpo, "Ajustes deste jogo");
        Tela.linha(c, "gauge", "Qualidade", Qualidade.NOMES[n] + ". " + Snes.NOTAS[n], v -> qualidade());
        Tela.linha(c, "display", "Proporção da tela", Snes.PROPORCAO.nome(a.valor(Snes.PROPORCAO)), v -> proporcao());
        Tela.linha(c, "picture", "Imagem", "Filtro, tamanho, laterais, brilho e cor", v -> vai("Imagem"));
        Tela.linha(c, "cpu", "Desempenho", "Lentidões do console, Super FX e resposta", v -> vai("Desempenho"));
        Tela.linha(c, "audio", "Som", "Volume " + Snes.VOLUME.nome(a.valor(Snes.VOLUME)), v -> vai("Som"));
        Tela.linha(c, "controller", "Controle", "Botões na tela, controle e segunda entrada", v -> vai("Controle"));
        Tela.linha(c, "settings", "Geral", "Voltar de onde parou e quadros por segundo", v -> vai("Geral"));
        Tela.linha(c, "star", "Trapaças", "Códigos Game Genie e Pro Action Replay", v -> vai("Trapaças"));
        c = Tela.cartao(corpo, null);
        Tela.linha(c, "undo", "Reiniciar o console", "Como apertar o Reset. O que não foi salvo no jogo se perde", v ->
                PUi.confirmDanger(a, "Reiniciar o console?", "O jogo volta ao começo, com o save do cartucho.", "Reiniciar", () -> { a.salva("antes"); Motor.reinicia(); fecha(); }));
        Tela.linha(c, "close", "Sair do jogo", "O ponto fica guardado, e o jogo abre de novo aqui", v -> { ((ViewGroup) camada.getParent()).removeView(camada); a.sai(); });
    }

    private final ListaOpcoes.Fonte fonte = new ListaOpcoes.Fonte() {
        @Override public String le(Opcoes.Opcao q) { return a.valor(q); }
        @Override public void escreve(Opcoes.Opcao q, String v) { muda(q, v); }
    };

    private void muda(Opcoes.Opcao q, String v) {
        String antes = a.valor(q);
        Snes.muda(a, a.chave, q, v);
        if (q == Snes.PROPORCAO ? Snes.larga(antes) != Snes.larga(v) || Snes.larga(v) && !antes.equals(v) : q.reabre && !antes.equals(v)) reabrir = true;   // vale ao voltar: o jogo reabre sozinho
        a.aplica();
    }

    private void ajustes(String grupo) {
        if (grupo.equals("Qualidade")) PUi.add(corpo, PUi.small(a, "Mudar qualquer um destes leva o jogo para o nível Avançado."), 8);
        LinearLayout c = Tela.cartao(corpo, null);
        for (Opcoes.Opcao q : Snes.LISTA) if (q.grupo.equals(grupo)) {
            if (q == Snes.PROPORCAO) Tela.linha(c, "display", q.titulo, q.nome(a.valor(q)), v -> proporcao());
            else if (q == Snes.LINHAS && !a.valor(Snes.FILTRO).equals("4")) continue;
            else ListaOpcoes.linha(a, c, q, false, fonte, this::monta);
        }
        if (reabrir) PUi.add(corpo, PUi.small(a, "Ao voltar, o jogo reabre sozinho para esta mudança valer."), 10);
    }

    private void proporcao() {
        Opcoes.Opcao q = Snes.PROPORCAO;
        new Sheet(a).setTitle(q.titulo).setSingleChoiceItems(q.nomes, q.indice(a.valor(q)), (d, w) -> {
            String v = q.valores[w];
            d.dismiss();
            if (Snes.larga(v) != Snes.larga(a.valor(q))) {
                new Sheet(a).setTitle(Snes.larga(v) ? "Ligar a tela larga de verdade?" : "Desligar a tela larga de verdade?")
                        .setMessage("O jogo reabre com outro núcleo, que não entende o ponto de onde você parou. Ele começa pelo save do cartucho, então salve dentro do jogo antes.")
                        .setPositiveButton("Trocar", (x, y) -> { muda(q, v); monta(); }).setNegativeButton("Agora não", null).show();
                return;
            }
            muda(q, v);
            if (v.equals("livre")) ListaOpcoes.livre(a, Snes.opcoes(a).le(a.chave, "livre", "133"), x -> { Snes.opcoes(a).escreve(a.chave, "livre", x); a.aplica(); });
            monta();
        }).setNegativeButton("Cancelar", null).show();
    }

    private void qualidade() {
        String[] l = new String[Qualidade.NOMES.length];
        for (int i = 0; i < l.length; i++) l[i] = Qualidade.NOMES[i] + ": " + Snes.NOTAS[i];
        new Sheet(a).setTitle("Qualidade").setSingleChoiceItems(l, Snes.nivel(a, a.chave), (d, w) -> {
            d.dismiss();
            if (w == Qualidade.AVANCADO) { vai("Qualidade"); return; }
            Snes.nivel(a, a.chave, w);
            a.aplica();
            monta();
        }).setNegativeButton("Cancelar", null).show();
    }

    private static final String[] LUGARES = {"1", "2", "3", "4", "5", "6"};

    private void pontos(boolean salvar) {
        List<String> l = new ArrayList<>(Arrays.asList(LUGARES));
        if (!salvar) { l.add(0, Estados.AUTO); l.add("antes"); }
        for (String n : l) {
            long t = a.estados.quando(n);
            if (!salvar && t == 0) continue;
            LinearLayout r = PUi.row(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackground(PUi.ripple(a, PUi.round(PUi.col(a, R.color.pn_card), PUi.dp(a, 16), 0, 0)));
            int m = PUi.dp(a, 10);
            r.setPadding(m, m, m, m);
            ImageView f = new ImageView(a);
            f.setScaleType(ImageView.ScaleType.FIT_CENTER);
            f.setBackgroundColor(Color.BLACK);
            Bitmap b = t == 0 ? null : a.estados.foto(n);
            if (b != null) f.setImageBitmap(b);
            r.addView(f, new LinearLayout.LayoutParams(PUi.dp(a, 104), PUi.dp(a, 78)));
            LinearLayout x = new LinearLayout(a);
            x.setOrientation(LinearLayout.VERTICAL);
            x.setPadding(PUi.dp(a, 14), 0, 0, 0);
            x.addView(PUi.heading(a, n.equals(Estados.AUTO) ? "De onde parou" : n.equals("antes") ? "Antes de carregar" : "Lugar " + n));
            x.addView(PUi.small(a, t == 0 ? "Vazio" : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(t))));
            r.addView(x, PUi.weight());
            r.setClickable(true);
            r.setFocusable(true);
            r.setOnClickListener(v -> {
                if (!salvar) { if (a.carrega(n)) fecha(); return; }
                if (t == 0) salva(n);
                else new Sheet(a).setTitle("Trocar o que está no lugar " + n + "?").setMessage("O ponto que está lá é apagado.").setPositiveButton("Trocar", (d, w) -> salva(n)).setNegativeButton("Cancelar", null).show();
            });
            PUi.add(corpo, r, 10);
        }
        if (corpo.getChildCount() == 1) PUi.add(corpo, PUi.body(a, "Nenhum ponto guardado ainda."), 16);
    }
    private void salva(String n) { a.avisa(a.salva(n) ? "Ponto guardado no lugar " + n : "Não deu para guardar o ponto. Veja se há espaço no aparelho"); monta(); }

    // ---- Trapaças: "1|nome|CODIGO+CODIGO" por linha ----

    private List<String> lidas() { List<String> l = new ArrayList<>(Arrays.asList(Snes.opcoes(a).le(a.chave, "trapacas", "").split("\n"))); l.removeIf(String::isEmpty); return l; }
    private void guarda(List<String> l) { Snes.opcoes(a).escreve(a.chave, "trapacas", String.join("\n", l)); a.trapacas(); monta(); }

    private void trapacas() {
        List<String> l = lidas();
        if (l.isEmpty()) PUi.add(corpo, PUi.body(a, "Nenhum código ainda. Vale Game Genie (DD62-64D4) e Pro Action Replay (7E0DBE99)."), 14);
        else {
            LinearLayout c = Tela.cartao(corpo, null);
            for (int i = 0; i < l.size(); i++) {
                String[] p = l.get(i).split("\\|", 3);
                if (p.length < 3) continue;
                int k = i;
                Tela.linha(c, "star", p[1], p[2], v -> PUi.confirmDanger(a, "Apagar este código?", p[1] + "\n" + p[2], "Apagar", () -> { List<String> n = lidas(); n.remove(k); guarda(n); }))
                        .toggle(a, p[0].equals("1"), (v, on) -> { List<String> n = lidas(); n.set(k, (on ? "1|" : "0|") + p[1] + "|" + p[2]); guarda(n); });
            }
        }
        PUi.add(corpo, PUi.button(a, "Adicionar um código", PUi.Kind.TONAL, v -> {
            LinearLayout x = new LinearLayout(a);
            x.setOrientation(LinearLayout.VERTICAL);
            EditText n = campo("O que ele faz"), k = campo("Código. Mais de um, separe com +");
            x.addView(n, PUi.fill());
            PUi.add(x, k, 10);
            new Sheet(a).setTitle("Novo código").setView(x).setPositiveButton("Adicionar", (d, w) -> {
                String cod = k.getText().toString().trim().toUpperCase(java.util.Locale.ROOT).replace("|", "").replace("\n", "+");
                if (cod.isEmpty()) return;
                String no = n.getText().toString().replace("|", " ").replace("\n", " ").trim();
                List<String> t = lidas();
                t.add("1|" + (no.isEmpty() ? "Código" : no) + "|" + cod);
                guarda(t);
            }).setNegativeButton("Cancelar", null).show();
        }), 14);
    }
    private EditText campo(String dica) { EditText e = new EditText(a); e.setHint(dica); e.setSingleLine(true); e.setTextColor(PUi.col(a, R.color.pn_text)); e.setHintTextColor(PUi.col(a, R.color.pn_text_2)); return e; }
}
