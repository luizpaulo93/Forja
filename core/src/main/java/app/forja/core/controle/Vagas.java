// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.controle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Quem é o jogador 1, 2, 3 e 4, em todos os consoles. Os controles entram na ordem em que foram ligados, ou na que a pessoa escolheu. Um que cai volta para o mesmo jogador;
 * se outro controle já tomou a vaga dele, ele fica com a primeira livre. Dois do mesmo modelo são dois jogadores, porque o Android dá a cada um a sua chave.
 */
public final class Vagas {
    /** O que se sabe de um controle. chave: a mesma quando ele volta; id: muda a cada vez que ele liga, e cresce na ordem em que ligam */
    public static final class Pad {
        public final int id, marca, modelo;
        public final String chave, nome;
        public Pad(int id, String chave, String nome, int marca, int modelo) { this.id = id; this.chave = chave == null || chave.isEmpty() ? "id" + id : chave; this.nome = nome == null ? "" : nome; this.marca = marca; this.modelo = modelo; }
        /** Metade de um par de Joy-Con: as duas aparecem no Android como dois controles, e são de um jogador só */
        int metade() { return marca == 0x057E && (modelo == 0x2006 || modelo == 0x2007) ? modelo : 0; }
    }

    private static final class Vaga { String dono; final List<Pad> pads = new ArrayList<>(); }

    private final Vaga[] vagas;

    public Vagas(int quantas) { vagas = new Vaga[quantas]; for (int i = 0; i < quantas; i++) vagas[i] = new Vaga(); }

    /** Os ligados agora, em ordem: primeiro a que a pessoa escolheu, depois a da última vez, se foi há pouco, e por fim a ordem em que ligaram */
    public static List<Pad> emOrdem(List<Pad> l, List<String> escolhida, List<String> ultima) {
        List<Pad> r = new ArrayList<>(l);
        r.sort((a, b) -> {
            int c = Integer.compare(onde(escolhida, a.chave), onde(escolhida, b.chave));
            if (c == 0) c = Integer.compare(onde(ultima, a.chave), onde(ultima, b.chave));
            return c != 0 ? c : Integer.compare(a.id, b.id);
        });
        return r;
    }
    private static int onde(List<String> l, String k) { int i = l == null ? -1 : l.indexOf(k); return i < 0 ? Integer.MAX_VALUE : i; }

    /** A vaga deste controle, de 0 em diante; -1 com todas tomadas */
    public synchronized int entra(Pad p) {
        int i = de(p.id);
        if (i >= 0) return i;
        for (i = 0; i < vagas.length; i++) if (!vagas[i].pads.isEmpty() && p.chave.equals(vagas[i].dono)) { vagas[i].pads.add(p); return i; }   // outra parte do mesmo controle
        if (p.metade() != 0) for (i = 0; i < vagas.length; i++) {
            List<Pad> l = vagas[i].pads;
            if (l.size() == 1 && l.get(0).metade() != 0 && l.get(0).metade() != p.metade()) { l.add(p); return i; }
        }
        int livre = -1;
        for (i = 0; i < vagas.length; i++) {
            if (!vagas[i].pads.isEmpty()) continue;
            if (p.chave.equals(vagas[i].dono)) { livre = i; break; }
            if (livre < 0) livre = i;
        }
        if (livre < 0) return -1;
        for (Vaga v : vagas) if (p.chave.equals(v.dono)) v.dono = null;
        vagas[livre].dono = p.chave;
        vagas[livre].pads.add(p);
        return livre;
    }

    /** Um que desligou. A vaga continua guardada para ele, até outro controle novo precisar dela */
    public synchronized void sai(int id) { for (Vaga v : vagas) v.pads.removeIf(p -> p.id == id); }
    /** Tira os que não estão mais ligados, se o aviso não chegou */
    public synchronized void soEstes(int[] ids) { for (Vaga v : vagas) v.pads.removeIf(p -> Arrays.stream(ids).noneMatch(i -> i == p.id)); }

    public synchronized int de(int id) { for (int i = 0; i < vagas.length; i++) for (Pad p : vagas[i].pads) if (p.id == id) return i; return -1; }
    /** O controle ligado nesta vaga, ou nulo */
    public synchronized Pad em(int vaga) { return vaga < 0 || vaga >= vagas.length || vagas[vaga].pads.isEmpty() ? null : vagas[vaga].pads.get(0); }
    /** Quantos jogadores têm controle ligado agora */
    public synchronized int ligados() { int n = 0; for (Vaga v : vagas) if (!v.pads.isEmpty()) n++; return n; }
    /** As chaves na ordem das vagas, com as dos que caíram */
    public synchronized List<String> chaves() { List<String> l = new ArrayList<>(); for (Vaga v : vagas) if (v.dono != null) l.add(v.dono); return Collections.unmodifiableList(l); }
}
