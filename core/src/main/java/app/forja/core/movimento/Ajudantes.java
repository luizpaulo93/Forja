// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Os controles de verdade que apertam os botões de quem está na câmera: o primeiro é do jogador 1, o segundo do jogador 2. Assim cada um passa pelos menus com o
 * controle dele. Quem sobra é outro jogador. Um controle que sai deixa o lugar, sem mexer no dos outros.
 */
public final class Ajudantes {
    private final int[] quem;
    private final boolean[] tem;
    public Ajudantes(int jogadores) { quem = new int[jogadores]; tem = new boolean[jogadores]; }

    /** O jogador da câmera deste controle, ou -1 */
    public synchronized int de(int id) { for (int j = 0; j < quem.length; j++) if (tem[j] && quem[j] == id) return j; return -1; }
    /** O mesmo, dando a ele o primeiro lugar vago. -1: não há */
    public synchronized int entra(int id) {
        int j = de(id);
        for (int i = 0; j < 0 && i < quem.length; i++) if (!tem[i]) { tem[i] = true; quem[i] = id; j = i; }
        return j;
    }
    public synchronized void sai(int id) { int j = de(id); if (j >= 0) tem[j] = false; }
}
