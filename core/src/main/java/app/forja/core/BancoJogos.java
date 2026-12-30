// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Os nomes e as capas que vêm no app (scripts/faz_banco.py): por soma de verificação, e, para uma versão traduzida ou modificada, pelo nome */
public final class BancoJogos {
    private BancoJogos() {}

    public static final class Ficha {
        public final String nome, codigo, capa;
        Ficha(String n, String c, String k) { nome = n; codigo = c; capa = k; }
    }

    /** Só as somas pedidas */
    public static Map<String, Ficha> ler(BufferedReader r, Set<String> crcs) throws IOException {
        Map<String, Ficha> m = new HashMap<>();
        for (String l; (l = r.readLine()) != null; ) {
            if (l.length() < 10 || !crcs.contains(l.substring(0, 8))) continue;
            String[] c = l.split("\t", -1);
            if (c.length == 4) m.put(c[0], new Ficha(c[1], c[2], c[3].equals("=") ? c[1] : c[3]));
        }
        return m;
    }

    /** O banco de PSP e de PS Vita, em que a chave é o código do jogo: só os códigos pedidos */
    public static Map<String, Ficha> porCodigo(BufferedReader r, Set<String> codigos) throws IOException {
        Map<String, Ficha> m = new HashMap<>();
        for (String l; (l = r.readLine()) != null; ) {
            if (l.length() < 11 || !codigos.contains(l.substring(0, 9))) continue;
            String[] c = l.split("\t", -1);
            if (c.length == 3) m.put(c[0], new Ficha(c[1], c[0], c[2].equals("=") ? c[1] : c[2]));
        }
        return m;
    }

    /** A lista de capas, pelo nome sem região, artigo e pontuação */
    public static Map<String, String> capas(BufferedReader r) throws IOException {
        Map<String, String> m = new HashMap<>();
        for (String l; (l = r.readLine()) != null; ) if (!l.isEmpty()) m.put(base(l), l);
        return m;
    }

    /** O mesmo que base() de scripts/faz_banco.py: "Legend of Zelda, The - X (USA)" e "The Legend of Zelda: X" dão igual */
    public static String base(String n) {
        n = n.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ").replace("&", " and ").replace('_', ' ');
        n = Normalizer.normalize(n, Normalizer.Form.NFKD).replaceAll("[^\\x00-\\x7F]", "").toLowerCase(Locale.ROOT).replaceAll("['.]", "");
        n = " " + n.replaceAll("[^a-z0-9]+", " ") + " ";
        return n.replaceAll(" (the|a|an|and)(?= )", "").replace(" ", "");
    }

    /** A capa para um nome: igual, ou a única que começa por ele ou com que ele começa. null sem uma certa */
    public static String capaDe(Map<String, String> capas, String nome) {
        String b = base(nome);
        if (b.length() < 3) return null;
        String c = capas.get(b);
        if (c != null) return c;
        if (b.length() < 8) return null;
        String melhor = null; int tam = 0;
        for (Map.Entry<String, String> e : capas.entrySet()) {
            String k = e.getKey();
            if (k.length() >= 8 && (b.startsWith(k) || k.startsWith(b)) && Math.min(k.length(), b.length()) > tam) { tam = Math.min(k.length(), b.length()); melhor = e.getValue(); }
        }
        return melhor;
    }

    /** "Legend of Zelda, The - Majora's Mask (USA) (Rev 1)" como se fala: "The Legend of Zelda: Majora's Mask" */
    public static String bonito(String n) {
        String s = n.replaceAll("\\s*\\([^)]*\\)|\\s*\\[[^\\]]*\\]", "").trim();
        s = s.replaceAll("^(.*?), (The|A|An|O|Os|Le|La|Les|Die|Der|Das)(?= - |$)", "$2 $1");
        return s.replace(" - ", ": ").trim();
    }

    /** "(USA, Brazil)" em português; "" quando o nome não diz */
    public static String regiao(String n) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(([^)]*)\\)").matcher(n);
        if (!m.find()) return "";
        StringBuilder o = new StringBuilder();
        for (String p : m.group(1).split(",\\s*")) {
            String t;
            switch (p) {
                case "USA": t = "EUA"; break; case "Brazil": t = "Brasil"; break; case "Europe": t = "Europa"; break; case "Japan": t = "Japão"; break;
                case "World": t = "Mundo"; break; case "Germany": t = "Alemanha"; break; case "France": t = "França"; break; case "Spain": t = "Espanha"; break;
                case "Italy": t = "Itália"; break; case "Korea": t = "Coreia"; break; case "Australia": t = "Austrália"; break; case "Asia": t = "Ásia"; break;
                case "Canada": t = "Canadá"; break; case "China": t = "China"; break; case "Sweden": t = "Suécia"; break; case "Netherlands": t = "Holanda"; break;
                default: return o.toString();
            }
            o.append(o.length() == 0 ? "" : ", ").append(t);
        }
        return o.toString();
    }
}
