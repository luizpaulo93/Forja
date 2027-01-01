// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

/**
 * O que a página de um jogo de Switch oferece. Com receita para a versão: Montar e Emular. Montado: abre montado. Sem receita para a versão, ou com a montagem recusando estes
 * arquivos: só Emular. Outra versão ou mais arquivos do jogo trazem o Montar de volta. Não muda nada do que já está montado (MontarOuEmularTest)
 */
public final class MontarOuEmular {
    public enum Porque { NADA, SEM_RECEITA, VERSAO, NAO_MONTOU }
    public final boolean montar, emular;
    /** Por que só Emular */
    public final Porque porque;
    private MontarOuEmular(boolean montar, boolean emular, Porque porque) { this.montar = montar; this.emular = emular; this.porque = porque; }

    /**
     * original: há o arquivo do console (.nsp ou .xci), que é o que o emulador abre. Sem ele, sobra montar
     * recusou: a última montagem parou por causa destes mesmos arquivos (recusa e mudou)
     * novidade: um jogo montado ganhou arquivos que não estavam na montagem dele
     */
    public static MontarOuEmular de(boolean receita, boolean versaoServe, boolean original, boolean montado, boolean recusou, boolean novidade) {
        if (montado) return new MontarOuEmular(novidade, false, Porque.NADA);
        if (!receita) return new MontarOuEmular(false, original, Porque.SEM_RECEITA);
        if (!original) return new MontarOuEmular(true, false, Porque.NADA);
        if (!versaoServe) return new MontarOuEmular(false, true, Porque.VERSAO);
        if (recusou) return new MontarOuEmular(false, true, Porque.NAO_MONTOU);
        return new MontarOuEmular(true, true, Porque.NADA);
    }

    /** Motivos de parada que não são do jogo: repetir com os mesmos arquivos pode dar certo (dev.peanuts.build.BuildListener) */
    private static final Set<String> DE_FORA = Set.of("cancelled", "stalled", "out_of_space", "no_kit", "addon_missing", "file_missing");
    public static boolean recusa(String codigo) { return codigo != null && !codigo.isEmpty() && !DE_FORA.contains(codigo.toLowerCase(java.util.Locale.ROOT)); }

    // ---- Os arquivos de um jogo, como estavam na última montagem ----

    /** Uma linha por arquivo, pelo nome e pelo tamanho: trocar de pasta, ou passar para o cartão, não é arquivo novo */
    public static String linha(File f) { return f.getName() + "|" + (f.isDirectory() ? -1 : f.length()); }
    public static Set<String> linhas(Collection<File> arquivos) {
        Set<String> s = new TreeSet<>();
        for (File f : arquivos) if (f != null && f.exists()) s.add(linha(f));
        return s;
    }
    /** O que a pessoa põe na pasta do jogo: mods, traduções e dublagens */
    public static Set<String> daPasta(File jogo) {
        Set<String> s = new TreeSet<>();
        if (jogo != null) for (String p : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
            File[] l = new File(jogo, p).listFiles();
            if (l != null) for (File f : l) if (!f.getName().startsWith(".")) s.add(p + "/" + linha(f));
        }
        return s;
    }

    /** Recusados antes, e agora outros: a montagem pode aceitar. Sem nota da vez anterior, ninguém sabe o que foi recusado, e Montar fica */
    public static boolean mudou(Set<String> antes, Set<String> agora) { return antes == null || !antes.equals(agora); }
    /** O que chegou depois da montagem. Tirar arquivos, como o original de um jogo já montado, não pede outra */
    public static Set<String> novos(Set<String> antes, Set<String> agora) {
        Set<String> s = new TreeSet<>();
        if (antes != null) for (String x : agora) if (!antes.contains(x)) s.add(x);
        return s;
    }
}
