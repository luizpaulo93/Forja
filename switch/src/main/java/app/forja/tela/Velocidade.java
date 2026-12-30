// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.IntConsumer;

import app.forja.core.Pastas.Console;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** A velocidade de um jogo de Super Nintendo, de Nintendo 64 ou de PSP, em porcento, de 50 a 400. É sempre de um jogo só: não há um valor para todos, e quem nunca escolheu joga a 100% */
public final class Velocidade {
    private Velocidade() {}

    public static final int MENOR = 50, NORMAL = 100, MAIOR = 400;
    public static final String TITULO = "Velocidade do jogo";
    private static final String CHAVE = "rapidez";

    static boolean tem(Console k) { return k == Console.SNES || k == Console.N64 || k == Console.PSP; }

    public static int de(Context c, Mais m, String jogo) {
        try { return certa(Integer.parseInt(m.opcoes(c).proprio(jogo, CHAVE))); } catch (NumberFormatException e) { return NORMAL; }   // null também cai aqui: nada escolhido
    }
    public static void poe(Context c, Mais m, String jogo, int v) {
        if (jogo == null) return;
        int antes = de(c, m, jogo);
        v = certa(v);
        if (v == antes) return;
        Opcoes p = m.opcoes(c);
        p.escreve(jogo, CHAVE, v == NORMAL ? null : String.valueOf(v));
        if (v < antes && antes > NORMAL) { p.escreve(jogo, "medido", null); p.escreve(jogo, "teto", null); }   // o Automático pode ter baixado a imagem para alcançar a velocidade de antes: ele mede de novo
    }
    static int certa(int v) { return Math.max(MENOR, Math.min(MAIOR, v)); }

    /** "115%  ·  1,15x", ou "Normal" */
    public static String nome(int v) { return v == NORMAL ? "Normal (100%)" : v + "%  ·  " + vezes(v); }
    static String vezes(int v) { return String.format(new Locale("pt", "BR"), v % 100 == 0 ? "%.0fx" : v % 10 == 0 ? "%.1fx" : "%.2fx", v / 100f); }

    /** A barra. muda é chamado a cada escolha firmada (o dedo saiu da barra, ou um botão foi tocado); feito, quando a janela fecha */
    public static void abre(Activity a, int agora, IntConsumer muda, Runnable feito) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView valor = PUi.text(a, "", 30, R.color.pn_text, 700);
        valor.setGravity(Gravity.CENTER);
        c.addView(valor, PUi.fill());
        SeekBar barra = new SeekBar(a);
        barra.setMin(MENOR); barra.setMax(MAIOR); barra.setKeyProgressIncrement(1);
        barra.setContentDescription(TITULO);
        int[] v = {certa(agora)};
        IntConsumer mostra = x -> { v[0] = certa(x); valor.setText(v[0] + "%  ·  " + vezes(v[0])); barra.setStateDescription(v[0] + "%"); };
        IntConsumer firma = x -> { mostra.accept(x); barra.setProgress(v[0]); muda.accept(v[0]); };
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dedo;
            @Override public void onProgressChanged(SeekBar b, int p, boolean pessoa) {
                if (!pessoa) return;
                if (dedo) mostra.accept(Math.round(p / 5f) * 5);   // o dedo anda de 5 em 5; o resto é dos botões
                else { mostra.accept(p); muda.accept(v[0]); }      // as setas do controle, de 1 em 1
            }
            @Override public void onStartTrackingTouch(SeekBar b) { dedo = true; }
            @Override public void onStopTrackingTouch(SeekBar b) { dedo = false; firma.accept(v[0]); }
        });
        PUi.add(c, barra, 12);
        LinearLayout pontas = PUi.row(a);
        TextView menor = PUi.small(a, vezes(MENOR)), maior = PUi.small(a, vezes(MAIOR));
        maior.setGravity(Gravity.END);
        pontas.addView(menor, PUi.weight()); pontas.addView(maior, PUi.weight());
        PUi.add(c, pontas, 2);
        PUi.add(c, PUi.pair(a, PUi.button(a, "Menos 1%", PUi.Kind.TONAL, x -> firma.accept(v[0] - 1)), PUi.button(a, "Mais 1%", PUi.Kind.TONAL, x -> firma.accept(v[0] + 1))), 10);
        LinearLayout atalhos = PUi.row(a);
        int[] l = {50, 100, 150, 200, 300, 400};
        for (int i = 0; i < l.length; i++) {
            int x = l[i];
            TextView t = PUi.button(a, vezes(x), PUi.Kind.QUIET, w -> firma.accept(x));
            t.setPadding(0, t.getPaddingTop(), 0, t.getPaddingBottom());
            t.setMinWidth(0); t.setMinimumWidth(0);
            t.setMaxLines(1);
            t.setContentDescription("Velocidade " + x + "%");
            atalhos.addView(t, PUi.weight());
        }
        PUi.add(c, atalhos, 6);
        PUi.add(c, PUi.small(a, "Vale só neste jogo. O som acompanha, sem mudar o tom. Acima de 100%, o jogo chega até onde o aparelho aguentar."), 12);
        barra.setProgress(v[0]); mostra.accept(v[0]);
        new Sheet(a).setTitle(TITULO).setView(c).setPositiveButton("Pronto", null).setOnDismissListener(d -> { if (feito != null) feito.run(); }).show();
    }
}
