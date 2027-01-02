// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A força de um aparelho, pelo nome da placa de vídeo e pela memória: é por ela que cada console começa numa imagem que o aparelho aguenta. Só decide o começo. O que a
 * pessoa escolhe, e o que o Automático já mediu num jogo, valem mais. Uma placa que não está aqui conta como forte, que é como o app sempre começou.
 */
public final class Forca {
    private Forca() {}

    public static final int MINIMO = 0, FRACO = 1, MEDIO = 2, FORTE = 3;
    private static final Pattern ADRENO = Pattern.compile("adreno\\D*(\\d{3})"), MALI = Pattern.compile("mali-([gt])(\\d{2,3})"), XCLIPSE = Pattern.compile("xclipse\\D*(\\d{3})");

    /** placa: como o Android a chama ("Adreno (TM) 710", "Mali-G57 MC2"); memoria: a total em bytes, 0 quando não se sabe */
    public static int de(String placa, long memoria) {
        int f = daPlaca(placa);
        return memoria > 0 && memoria < 5L << 30 ? MINIMO : f;   // até 4 GB, que o sistema mostra como menos de 4
    }

    public static int daPlaca(String placa) {
        String s = placa == null ? "" : placa.toLowerCase(Locale.ROOT);
        Matcher m = ADRENO.matcher(s);
        if (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n < 630 || n == 702 || n == 704) return MINIMO;
            if (n < 700) return n == 650 || n == 660 || n == 680 || n == 690 ? MEDIO : FRACO;
            if (n < 725) return FRACO;                // 710, 720 e 722: o POCO X6 está aqui
            return n == 725 || n == 810 ? MEDIO : FORTE;
        }
        m = MALI.matcher(s);
        if (m.find()) {
            int n = Integer.parseInt(m.group(2));
            if (m.group(1).equals("t") || n < 60 || n == 310) return MINIMO;                  // T, G31, G51, G52 e G57
            if (n == 68 || n == 72 || n == 76 || n == 510) return FRACO;
            return n < 700 ? MEDIO : FORTE;                                                    // G71, G77, G78, G610 e G615; de G710 em diante, forte
        }
        m = XCLIPSE.matcher(s);
        if (m.find()) { int n = Integer.parseInt(m.group(1)); return n < 920 ? FRACO : n == 920 ? MEDIO : FORTE; }
        return s.contains("powervr") ? MINIMO : FORTE;
    }

    /** O Turnip conhece as Adreno da série 6 em diante */
    public static boolean turnipServe(String placa) {
        Matcher m = ADRENO.matcher(placa == null ? "" : placa.toLowerCase(Locale.ROOT));
        return m.find() && Integer.parseInt(m.group(1)) >= 600;
    }
}
