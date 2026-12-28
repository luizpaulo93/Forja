// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.Sheet;

/**
 * O menu Qualidade de um jogo de PS2, com as mesmas palavras do de Switch. A escolha vai no pedido que abre o jogo, e app.forja.ps2.Ponte a escreve nos ajustes
 * do núcleo. No Automático quem mede é o próprio núcleo (o ajuste automático de desempenho), a partir de uma resolução que combina com a placa de vídeo.
 */
final class QualidadePs2 {
    private QualidadePs2() {}

    static final String[] NOTAS = {
            "O app mede o jogo e escolhe. Recomendado",
            "Resolução do próprio PS2. Gasta menos bateria e esquenta menos",
            "2 vezes a resolução do PS2. Leve e já bem mais nítida",
            "3 vezes a resolução do PS2",
            "5 vezes a resolução do PS2. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Imagem e Desempenho"};
    private static final int[] ESCALA = {0, 1, 2, 3, 5, 0};

    private static SharedPreferences p(Context c) { return Forja.prefs(c); }
    private static String chave(JogosPs2.Jogo j) { return "ps2_qualidade_" + j.chave(); }
    /** O núcleo avisa aqui quando a pessoa mudou um ajuste dentro do jogo */
    private static File aviso(Context c, JogosPs2.Jogo j) { return new File(c.getFilesDir(), "ps2-qualidade/" + j.serial); }

    static int padrao(Context c) { int v = p(c).getInt("ps2_qualidade", Qualidade.AUTOMATICO); return v < 0 || v > Qualidade.MAXIMO ? Qualidade.AUTOMATICO : v; }
    static void padrao(Context c, int v) { p(c).edit().putInt("ps2_qualidade", v).apply(); }

    static int nivel(Context c, JogosPs2.Jogo j) {
        if (j.serial != null && aviso(c, j).isFile()) return Qualidade.AVANCADO;
        String[] v = p(c).getString(chave(j), "").split(":");
        try { int n = Integer.parseInt(v[0]); return n < 0 || n > Qualidade.AVANCADO ? padrao(c) : n; } catch (NumberFormatException e) { return padrao(c); }
    }

    /** "nível:quando foi escolhido:resolução"; sem uma escolha para este jogo, quando é 0 */
    static String pedido(Context c, JogosPs2.Jogo j) {
        int n = nivel(c, j);
        String[] v = p(c).getString(chave(j), "").split(":");
        int x = n == Qualidade.AUTOMATICO ? Math.min(3, Qualidade.partida(c)) : ESCALA[n];
        return n + ":" + (v.length > 1 ? v[1] : "0") + ":" + x;
    }

    private static void escolhe(Context c, JogosPs2.Jogo j, int n) {
        p(c).edit().putString(chave(j), n + ":" + System.currentTimeMillis()).apply();
        try { Files.deleteIfExists(aviso(c, j).toPath()); } catch (IOException e) { /* fica para a próxima escolha */ }
    }

    private static String[] linhas(int ate) {
        String[] l = new String[ate];
        for (int i = 0; i < ate; i++) l[i] = Qualidade.NOMES[i] + ": " + NOTAS[i];
        return l;
    }

    static void menu(Activity a, JogosPs2.Jogo j, Runnable feito) {
        new Sheet(a).setTitle("Qualidade \u00b7 " + j.nome).setSingleChoiceItems(linhas(Qualidade.NOMES.length), nivel(a, j), (d, w) -> { escolhe(a, j, w); d.dismiss(); feito.run(); }).setNegativeButton("Cancelar", null).show();
    }
    static void menuPadrao(Activity a, Runnable feito) {
        new Sheet(a).setTitle("Qualidade").setSingleChoiceItems(linhas(Qualidade.AVANCADO), padrao(a), (d, w) -> { padrao(a, w); d.dismiss(); feito.run(); }).setNegativeButton("Cancelar", null).show();
    }
}
