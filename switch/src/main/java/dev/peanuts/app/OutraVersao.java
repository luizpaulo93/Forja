// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Montar um jogo de Switch numa versão que o kit não conhece: a receita dele com as tabelas de shaders desta versão, numa pasta à parte (DM_GAMES_DIR) */
final class OutraVersao {
    private OutraVersao() {}

    /** O que a separação escreve com os mesmos nomes do kit (shader_split.py). O resto que o kit diz de shaders é da versão dele e fica de fora */
    private static final String[] DAQUI = {"shader_map.tsv", "shader_facts.tsv", "shader_pairs.tsv", "pso_pairs.tsv"};
    private static final java.util.Set<String> FORA = java.util.Set.of("shader_seen.tsv", "shader_optional.tsv", "shader_files.tsv", "shader_map.tsv.conflicts.tsv", "pso_manifest.tsv", "vk_prewarm.bin", "vk_delta.tsv");

    static void tabelas(File kit, File split, File fim) throws IOException {
        Job.deleteTree(fim);
        Files.createDirectories(fim.toPath());
        copia(kit, fim, true);
        for (String n : DAQUI) {
            File de = new File(split, n), para = new File(fim, n);
            Files.deleteIfExists(para.toPath());
            if (de.isFile()) Files.copy(de.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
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
