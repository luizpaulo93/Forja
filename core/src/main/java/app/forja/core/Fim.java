// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import android.os.Process;
import android.util.Log;

/**
 * O fim do processo de um jogo. Cada jogo roda num processo só dele, e o próximo só abre quando esse acaba. Sair pelo caminho comum (System.exit) passa pelas saídas do motor
 * e do driver de vídeo, com linhas deles ainda vivas, e em alguns aparelhos elas esperam para sempre: o processo ficava para trás, preso, e o jogo seguinte não abria.
 */
public final class Fim {
    private Fim() {}
    /** Já, sem passar por saída nenhuma. Tudo o que importa precisa estar no disco */
    public static void ja() { Process.killProcess(Process.myPid()); }
    /** Aconteça o que acontecer no fechamento, e mesmo com a linha da tela parada, o processo acaba neste tempo */
    public static void noMaximo(long ms, String quem) {
        Thread t = new Thread(() -> {
            try { Thread.sleep(ms); } catch (InterruptedException e) { return; }
            Log.w("Forja", quem + ": o fechamento passou de " + ms + " ms e foi cortado");
            ja();
        }, "forja-fim");
        t.setDaemon(true);
        t.start();
    }
}
