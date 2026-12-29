// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.widget.LinearLayout;

import java.util.List;

import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** As linhas de um grupo de opções (Opcoes.Opcao), iguais na biblioteca e no menu dentro do jogo: uma chave para sim e não, uma lista para o resto */
public final class ListaOpcoes {
    private ListaOpcoes() {}

    public interface Fonte {
        String le(Opcoes.Opcao q);
        void escreve(Opcoes.Opcao q, String v);
    }

    public static void monta(Activity a, LinearLayout pai, List<Opcoes.Opcao> todas, String grupo, boolean noJogo, Fonte f, Runnable refaz) {
        LinearLayout c = Tela.cartao(pai, grupo);
        for (Opcoes.Opcao q : todas) if (q.grupo.equals(grupo)) linha(a, c, q, noJogo, f, refaz);
    }

    public static void linha(Activity a, LinearLayout c, Opcoes.Opcao q, boolean noJogo, Fonte f, Runnable refaz) {
        String v = f.le(q), nota = q.nota + (noJogo && q.reabre ? (q.nota.isEmpty() ? "" : ". ") + "Muda ao abrir o jogo de novo" : "");
        if (q.chaveLiga()) {
            Tela.linha(c, q.icone, q.titulo, nota, null).toggle(a, v.equals("1"), (x, on) -> { f.escreve(q, on ? "1" : "0"); refaz.run(); });
            return;
        }
        Tela.linha(c, q.icone, q.titulo, q.nome(v) + (nota.isEmpty() ? "" : "\n" + nota), x ->
                new Sheet(a).setTitle(q.titulo).setSingleChoiceItems(q.nomes, q.indice(f.le(q)), (d, w) -> { f.escreve(q, q.valores[w]); d.dismiss(); refaz.run(); }).setNegativeButton("Cancelar", null).show());
    }

    /** O tamanho livre da imagem: um passo de cada vez, com o jogo mudando junto */
    public static void livre(Activity a, String agora, java.util.function.Consumer<String> muda) {
        int v; try { v = Integer.parseInt(agora); } catch (NumberFormatException e) { v = 133; }
        String[] n = new String[91];
        for (int i = 0; i < n.length; i++) n[i] = String.format(java.util.Locale.getDefault(), "%.2f", (80 + i * 2) / 100f);
        new Sheet(a).setTitle("Proporção do meu jeito").setView(Sheet.slider(a, "Largura dividida pela altura", n, Math.max(0, Math.min(90, (v - 80) / 2)), "Estreita", "Larga", i -> muda.accept(String.valueOf(80 + i * 2)))).setPositiveButton("Pronto", null).show();
    }
}
