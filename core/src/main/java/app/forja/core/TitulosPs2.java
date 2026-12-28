// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The names of PCSX2's game database (assets/GameIndex.yaml) for the serials asked for. Reads the few keys it needs line by line: a YAML parser would load 2.7 MB of settings */
public final class TitulosPs2 {
    private TitulosPs2() {}

    public static Map<String, String> ler(Reader yaml, Set<String> seriais) throws IOException {
        Map<String, String> nome = new HashMap<>();
        String atual = null;
        boolean en = false;
        try (BufferedReader r = new BufferedReader(yaml, 1 << 16)) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isEmpty() || l.charAt(0) == '#') continue;
                if (l.charAt(0) != ' ') {
                    int c = l.indexOf(':');
                    String s = c < 0 ? "" : tira(l.substring(0, c).trim()).toUpperCase(Locale.ROOT);
                    atual = seriais.contains(s) ? s : null;
                    en = false;
                } else if (atual != null && l.startsWith("  name-en:")) { nome.put(atual, tira(l.substring(10).trim())); en = true; }
                else if (atual != null && !en && l.startsWith("  name:")) nome.put(atual, tira(l.substring(7).trim()));
            }
        }
        return nome;
    }

    /** A scalar without its quotes and a comment after it */
    static String tira(String v) {
        if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'')) {
            char q = v.charAt(0);
            StringBuilder b = new StringBuilder();
            for (int i = 1; i < v.length(); i++) {
                char c = v.charAt(i);
                if (q == '"' && c == '\\' && i + 1 < v.length()) b.append(v.charAt(++i));
                else if (q == '\'' && c == '\'' && i + 1 < v.length() && v.charAt(i + 1) == '\'') { b.append('\''); i++; }
                else if (c == q) return b.toString();
                else b.append(c);
            }
            return b.toString();
        }
        int h = v.indexOf(" #");
        return h >= 0 ? v.substring(0, h).trim() : v;
    }
}
