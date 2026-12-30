// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** A ficha de um jogo de PSP ou de PS Vita (PARAM.SFO): nomes e valores. Os números viram texto */
public final class Sfo {
    private Sfo() {}

    /** null: não é uma ficha */
    public static Map<String, String> ler(byte[] b) {
        if (b == null || b.length < 20 || b[0] != 0 || b[1] != 'P' || b[2] != 'S' || b[3] != 'F') return null;
        Map<String, String> m = new HashMap<>();
        int nomes = Setores.le32(b, 8), dados = Setores.le32(b, 12), n = Setores.le32(b, 16);
        try {
            for (int i = 0; i < n && i < 256; i++) {
                int e = 20 + i * 16, k = nomes + (b[e] & 0xff | (b[e + 1] & 0xff) << 8), fmt = b[e + 3] & 0xff, len = Setores.le32(b, e + 4), d = dados + Setores.le32(b, e + 12), f = k;
                while (b[f] != 0) f++;
                String nome = new String(b, k, f - k, StandardCharsets.US_ASCII);
                if (fmt == 4) { m.put(nome, String.valueOf(Setores.le32(b, d))); continue; }
                int t = 0;
                while (t < len && b[d + t] != 0) t++;
                m.put(nome, new String(b, d, t, StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}™®©]", " ").replaceAll("\\s+", " ").trim());
            }
        } catch (IndexOutOfBoundsException e) { return m.isEmpty() ? null : m; }   // cortada: vale o que deu para ler
        return m;
    }
}
