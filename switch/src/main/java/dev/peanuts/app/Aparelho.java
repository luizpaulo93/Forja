// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.app.ActivityManager;
import android.content.Context;

import app.forja.core.Forca;

/** A força deste aparelho (app.forja.core.Forca), para cada console começar numa imagem que ele aguenta */
public final class Aparelho {
    private Aparelho() {}

    private static final String PLACA = "forja_placa", TESTE = "forja_placa_teste";   // a de teste só quem testa em aparelho virtual escreve (scripts/teste_consoles.py)
    private static long memoria;

    /** O nome da placa de vídeo. Só o processo da biblioteca o pergunta ao sistema, e o do jogo lê o que ficou guardado; vazio antes da primeira vez */
    public static String placa(Context c) {
        String n = Prefs.of(c).getString(TESTE, null);
        if (n == null) n = GpuGl.name();
        return n != null ? n : Prefs.of(c).getString(PLACA, "");
    }
    static void guarda(Context c, String placa) { if (placa != null && !placa.equals(Prefs.of(c).getString(PLACA, ""))) Prefs.of(c).edit().putString(PLACA, placa).commit(); }

    public static int forca(Context c) {
        if (memoria == 0) {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
            if (am != null) am.getMemoryInfo(m);
            memoria = m.totalMem;
        }
        return Forca.de(placa(c), memoria);
    }
    public static boolean fraco(Context c) { return forca(c) <= Forca.FRACO; }
}
