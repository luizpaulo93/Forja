// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Montar um jogo de Switch numa versão que o kit não conhece: a receita dele com as tabelas de shaders desta versão, numa pasta à parte. Quem escolhe o caminho é a versão do
 * jogo: uma versão que o kit conhece nunca passa por aqui, e a montagem dela é a de sempre (OutraVersaoTest)
 */
public final class OutraVersao {
    private OutraVersao() {}

    /** O que a separação escreve com os mesmos nomes do kit (shader_split.py). O resto que o kit diz de shaders é da versão dele e fica de fora */
    private static final String[] DAQUI = {"shader_map.tsv", "shader_facts.tsv", "shader_pairs.tsv", "pso_pairs.tsv"};
    private static final Set<String> FORA = Set.of("shader_seen.tsv", "shader_optional.tsv", "shader_files.tsv", "shader_map.tsv.conflicts.tsv", "pso_manifest.tsv", "vk_prewarm.bin", "vk_delta.tsv");

    /** Jogos cujo kit não muda o código do jogo numa versão certa, a não ser a velocidade: aqui outra versão tem chance de funcionar, no ritmo do console */
    private static final Map<String, String> EM_TESTE = Map.of("01006E001823C000", "Sonic Racing CrossWorlds");
    public static boolean emTeste(String titulo) { return titulo != null && EM_TESTE.containsKey(titulo.toUpperCase(java.util.Locale.ROOT)); }

    /** O que muda numa etapa da montagem. Nada, quando a versão é do kit */
    public static final class Passo {
        /** A separação vale pelo decodificador livre, sem comparar com as tabelas do kit, que são de outra versão */
        public final boolean livre;
        /** As etapas seguintes leem a pasta à parte, com as tabelas que a separação desta versão fez */
        public final boolean tabelas;
        /** O que as ferramentas recebem a mais. Vazio e vazio é o mesmo que nada (games/game.py) */
        public final Map<String, String> ambiente = new LinkedHashMap<>();
        private Passo(boolean livre, boolean tabelas, File pasta) {
            this.livre = livre; this.tabelas = tabelas;
            ambiente.put("DM_GAMES_DIR", tabelas ? pasta.getPath() : "");
            ambiente.put("DM_GAMES_FIRST", tabelas ? "1" : "");
            if (livre) ambiente.put("DM_UE_HOST_LIB", "");
        }
    }

    /**
     * outra: os arquivos são de uma versão que o kit não conhece, e a pessoa pediu para tentar; podeLivre: o aparelho tem o decodificador livre e ele ainda não parou nesta montagem;
     * doKit, daSeparacao, pronta: se existem as tabelas do kit, as que a separação fez agora, e a pasta à parte de uma etapa anterior
     */
    public static Passo passo(boolean outra, String etapa, boolean podeLivre, boolean doKit, boolean daSeparacao, boolean pronta, File pasta) {
        return new Passo(outra && etapa.equals("split") && podeLivre && doKit, outra && (etapa.equals("shaders") || etapa.equals("pack")) && (daSeparacao || pronta), pasta);
    }

    /** A pasta à parte: uma cópia do kit com as tabelas desta versão no lugar das dele. Do kit, só lê */
    public static void tabelas(File kit, File split, File fim) throws IOException {
        apaga(fim);
        Files.createDirectories(fim.toPath());
        copia(kit, fim, true);
        for (String n : DAQUI) {
            File de = new File(split, n), para = new File(fim, n);
            Files.deleteIfExists(para.toPath());
            if (de.isFile()) Files.copy(de.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void apaga(File f) throws IOException {
        if (!Files.isSymbolicLink(f.toPath())) { File[] l = f.listFiles(); if (l != null) for (File x : l) apaga(x); }
        Files.deleteIfExists(f.toPath());
    }

    private static void copia(File de, File para, boolean raiz) throws IOException {
        File[] l = de.listFiles();
        if (l == null) throw new IOException("não foi possível ler " + de);
        for (File f : l) {
            if (raiz && FORA.contains(f.getName())) continue;
            File p = new File(para, f.getName());
            if (f.isDirectory()) { Files.createDirectories(p.toPath()); copia(f, p, false); }
            else Files.copy(f.toPath(), p.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
