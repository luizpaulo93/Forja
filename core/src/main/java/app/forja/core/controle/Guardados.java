// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.controle;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * O que vale para um controle em todos os consoles: a ordem dos jogadores que a pessoa escolheu e os botões que ela corrigiu. Cada console roda no seu processo, então isto é
 * um arquivo pequeno, lido quando o jogo abre. A ordem da última partida fica em outro arquivo, porque quem o escreve é o jogo.
 */
public final class Guardados {
    /** Depois disto a ordem da última partida não vale mais: vale a de ligar */
    static final long RECENTE = 3 * 3600_000L;

    public final List<String> ordem = new ArrayList<>();
    /** Por controle: o botão que chega e o que ele passa a ser */
    public final Map<String, Map<Integer, Integer>> botoes = new LinkedHashMap<>();
    public final Map<String, String> nomes = new LinkedHashMap<>();
    private final File f;

    private Guardados(File f) { this.f = f; }
    public static File arquivo(File filesDir) { return new File(filesDir, "controles/controles.txt"); }
    private static File ultima(File filesDir) { return new File(filesDir, "controles/ultima.txt"); }

    /** Nunca falha: uma linha que não se entende é pulada */
    public static Guardados le(File filesDir) {
        Guardados g = new Guardados(arquivo(filesDir));
        for (String l : linhas(g.f)) {
            String[] p = l.split("\t", -1);
            try {
                if (p[0].equals("ordem") && p.length >= 2 && !g.ordem.contains(p[1])) g.ordem.add(p[1]);
                else if (p[0].equals("nome") && p.length >= 3) g.nomes.put(p[1], p[2]);
                else if (p[0].equals("botao") && p.length >= 4) g.botoes.computeIfAbsent(p[1], k -> new LinkedHashMap<>()).put(Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            } catch (NumberFormatException e) { /* a linha não vale */ }
        }
        return g;
    }
    public void grava() throws IOException {
        StringBuilder b = new StringBuilder();
        for (String k : ordem) b.append("ordem\t").append(k).append('\n');
        nomes.forEach((k, n) -> { if (ordem.contains(k) || botoes.containsKey(k)) b.append("nome\t").append(k).append('\t').append(n.replaceAll("[\t\r\n]", " ")).append('\n'); });
        botoes.forEach((k, m) -> m.forEach((de, para) -> b.append("botao\t").append(k).append('\t').append(de).append('\t').append(para).append('\n')));
        poe(f, b.toString());
    }

    /** Põe este controle como o jogador j entre os ligados, que vêm na ordem de agora */
    public void jogador(List<String> ligados, String chave, int j) {
        List<String> l = new ArrayList<>(ligados);
        l.remove(chave);
        l.add(Math.max(0, Math.min(j, l.size())), chave);
        for (String k : ordem) if (!l.contains(k)) l.add(k);   // os que estão desligados agora ficam no fim, na ordem que tinham
        ordem.clear(); ordem.addAll(l);
    }

    /** O botão de passa a ser para. Os dois trocam de lugar, para nenhum botão do jogo ficar sem quem o aperte */
    public void corrige(String chave, int de, int para) {
        Map<Integer, Integer> m = botoes.computeIfAbsent(chave, k -> new LinkedHashMap<>());
        int antes = m.getOrDefault(de, de), outro = para;
        for (Map.Entry<Integer, Integer> e : m.entrySet()) if (e.getValue() == para) outro = e.getKey();
        m.put(de, para);
        if (outro != de) m.put(outro, antes);
        m.entrySet().removeIf(e -> e.getKey().equals(e.getValue()));
        if (m.isEmpty()) botoes.remove(chave);
    }
    public Map<Integer, Integer> de(String chave) { return botoes.getOrDefault(chave, Collections.emptyMap()); }

    public static void guardaUltima(File filesDir, List<String> chaves, long agora) { try { poe(ultima(filesDir), agora + "\n" + String.join("\n", chaves) + "\n"); } catch (IOException e) { /* a próxima partida usa a ordem de ligar */ } }
    public static List<String> leUltima(File filesDir, long agora) {
        List<String> l = linhas(ultima(filesDir));
        try {
            long d = l.isEmpty() ? Long.MAX_VALUE : agora - Long.parseLong(l.get(0));
            return d >= 0 && d < RECENTE ? new ArrayList<>(l.subList(1, l.size())) : new ArrayList<>();
        } catch (NumberFormatException e) { return new ArrayList<>(); }
    }

    private static List<String> linhas(File f) { try { return f.isFile() ? Files.readAllLines(f.toPath(), StandardCharsets.UTF_8) : new ArrayList<>(); } catch (IOException | RuntimeException e) { return new ArrayList<>(); } }
    private static void poe(File f, String s) throws IOException {
        Files.createDirectories(f.getParentFile().toPath());
        File t = new File(f.getPath() + ".novo");
        Files.write(t.toPath(), s.getBytes(StandardCharsets.UTF_8));
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
