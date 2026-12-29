// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.util.List;

import dev.peanuts.app.Qualidade;

/** Os ajustes com o menu Qualidade: um nível decide os que têm nivel(), e mudar um deles à mão leva a Avançado, com os outros como estavam */
abstract class PorNivel implements Mais {
    private final List<Opcoes.Opcao> lista; private final String[] notas; private final String nucleo;
    PorNivel(List<Opcoes.Opcao> lista, String[] notas, String nucleo) { this.lista = lista; this.notas = notas; this.nucleo = nucleo; }

    /** O valor que o nível n dá a este ajuste */
    abstract String doNivel(Context c, String jogo, int n, Opcoes.Opcao q);

    @Override public List<Opcoes.Opcao> lista() { return lista; }
    @Override public String[] notas() { return notas; }
    @Override public String nucleo() { return nucleo; }

    @Override public int nivel(Context c, String jogo) {
        Opcoes p = opcoes(c);
        if (jogo != null && p.proprio(jogo, "nivel") == null) for (Opcoes.Opcao q : lista) if (q.nivel && p.proprio(jogo, q.chave) != null) return Qualidade.AVANCADO;
        try { int n = Integer.parseInt(p.le(jogo, "nivel", "0")); return n < 0 || n > Qualidade.AVANCADO ? Qualidade.AUTOMATICO : n; } catch (NumberFormatException e) { return Qualidade.AUTOMATICO; }
    }
    @Override public void nivel(Context c, String jogo, int n) {
        Opcoes p = opcoes(c);
        p.escreve(jogo, "nivel", String.valueOf(n));
        if (n == Qualidade.AUTOMATICO) { p.escreve(jogo, "medido", null); p.escreve(jogo, "teto", null); }
    }
    @Override public String valor(Context c, String jogo, Opcoes.Opcao q) {
        int n = q.nivel ? nivel(c, jogo) : Qualidade.AVANCADO;
        return n == Qualidade.AVANCADO ? opcoes(c).le(jogo, q) : doNivel(c, jogo, n, q);
    }
    @Override public void muda(Context c, String jogo, Opcoes.Opcao q, String v) {
        Opcoes p = opcoes(c);
        if (q.nivel && nivel(c, jogo) != Qualidade.AVANCADO) {
            for (Opcoes.Opcao x : lista) if (x.nivel) p.escreve(jogo, x.chave, valor(c, jogo, x));
            p.escreve(jogo, "nivel", String.valueOf(Qualidade.AVANCADO));
        }
        p.escreve(jogo, q.chave, v);
    }
}
