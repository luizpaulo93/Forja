// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.util.List;

import app.forja.core.Pastas.Console;

/** Os ajustes de um dos consoles novos, do jeito que a página do jogo, a de Ajustes e o menu dentro do jogo os pedem. jogo null é o valor de todos os jogos */
public interface Mais {
    List<Opcoes.Opcao> lista();
    Opcoes opcoes(Context c);
    String[] notas();
    int nivel(Context c, String jogo);
    void nivel(Context c, String jogo, int n);
    String valor(Context c, String jogo, Opcoes.Opcao q);
    void muda(Context c, String jogo, Opcoes.Opcao q, String v);
    /** O nome do núcleo, com a licença, para a linha Sobre */
    String nucleo();

    static Mais de(Console c) { return c == Console.SNES ? Snes.MAIS : c == Console.N64 ? N64.MAIS : c == Console.WIIU ? WiiU.MAIS : c == Console.GAMECUBE ? Dolphin.GAMECUBE : c == Console.WII ? Dolphin.WII : c == Console.PSP ? Psp.MAIS : c == Console.VITA ? Vita.MAIS : null; }
}
