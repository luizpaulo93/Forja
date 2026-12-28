package dev.peanuts.build;

import java.io.File;
import java.util.Locale;

/**
 * Compressed game files, .nsz and .xcz (issue #149): what the build says about them. The importer (engine/peanuts/import, nx_ncz.c) does the work: it unpacks a
 * solid file into a temporary file beside the .nup and checks every compressed NCA against its SHA-256 before it writes, reporting those as the steps
 * "unpack/&lt;file&gt;" and "check/&lt;file&gt;" ahead of the writer's own. Plain Java (JVM-tested: tests/test_compressed.py).
 */
public final class Compressed {
    private Compressed() {}

    /** An .nsz or .xcz file: imported like an .nsp or .xci, rebuilt and checked on the way */
    public static boolean is(File f) {
        if (f == null) return false;
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".nsz") || n.endsWith(".xcz");
    }

    /** The type in the game sheet's words: "NSZ", "XCZ", "XCI", or "" for an NSP */
    public static String kind(File f) {
        String n = f == null ? "" : f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".nsz") ? "NSZ" : n.endsWith(".xcz") ? "XCZ" : n.endsWith(".xci") ? "XCI" : "";
    }

    static boolean prep(String step) { return step != null && (step.startsWith("unpack/") || step.startsWith("check/")); }

    /**
     * The card's detail for an importer step: "Unpacking Game.nsz: 37 %", "Checking Game.xcz: 12 %", "Reading the game files" (probe), else "Importing the game
     * files: 25 %". The writer's own steps (base/romfs, update/&lt;v&gt;/exefs, addon/&lt;id&gt;/romfs, toc) take turns as it writes, so they share one sentence
     */
    public static String stepText(String step, long done, long total) {
        String pct = total > 0 ? String.format(Locale.ROOT, ": %d %%", Math.min(100, done * 100 / total)) : "";
        if (step != null && step.startsWith("unpack/")) return "Abrindo " + step.substring(7) + pct;
        if (step != null && step.startsWith("check/")) return "Conferindo " + step.substring(6) + pct;
        if ("probe".equals(step)) return "Lendo os arquivos do jogo" + pct;
        return "Importando os arquivos do jogo" + pct;
    }

    /**
     * Where the import is on the bar (0 to end - 1): unpacking and checking first, in proportion to their bytes against the .nup's (nupBytes, the probe's
     * size; 0 unknown: they then take a third), then the writer. The writer's own done/total count only its bytes, so the two parts never meet in the middle.
     */
    public static int percent(String step, long done, long total, long prepBytes, long nupBytes, int end) {
        int last = end - 1;
        int share = prepBytes <= 0 ? 0 : nupBytes <= 0 ? last / 3 : (int) Math.min(last - 1, Math.max(1, last * prepBytes / (prepBytes + nupBytes)));
        long frac = total > 0 ? Math.max(0, Math.min(total, done)) : 0, of = Math.max(1, total);
        if (prep(step)) return (int) (share * frac / of);
        if ("probe".equals(step)) return 0;   // before anything: the bar starts at its start
        if (total <= 0) return share;
        return share + (int) ((last - share) * frac / of);
    }

    /** What the importer's messages about a game file whose bytes do not match its own checksums say after the file and its part (nx_verify.c, nximport.c) */
    static final String DAMAGED = " está danificado: ";

    /**
     * An importer error about a compressed file, or about a game file that was cut off, is damaged or is no dump at all, in a player's words (what did not finish, that nothing
     * changed when unchanged, what to do), or null when it is not one. The importer's own message goes to the log as it is.
     */
    public static String failure(String message, String name, boolean unchanged) {
        if (message == null) return null;
        String m = message.toLowerCase(Locale.ROOT), file = fileIn(message);
        String game = name == null || name.isEmpty() ? "o jogo" : name, same = unchanged ? " Nada foi mudado." : "";
        // any game file shorter than the contents its own table lists (nx_nca.c): Retry cannot help, a new copy does (issues #488, #674)
        if (m.contains("lies outside its file"))
            return fileIn(message, "Um arquivo do jogo") + " está cortado, então " + game + " não foi importado." + same
                    + " O arquivo é menor do que o próprio conteúdo diz, então não foi copiado por completo. Copie de novo e monte outra vez.";
        // #1524: a file that does not begin as a dump does (nx_nca.c: no PFS0, XCI or NCA header, "<path>: not an NSP, XCI or NCA"): the same file
        // stops the same way at every Retry, and the card said only "Tap Retry". The importer names the file by its path; the card by its name
        if (m.contains(": not an nsp, xci or nca")) {
            return fileIn(message, "Um arquivo do jogo") + " não é uma cópia de jogo que o app consiga ler, então " + game + " não foi importado." + same
                    + " Ele não começa como um arquivo NSP, XCI ou NCA: pode ser outro tipo de arquivo com nome de jogo, ou uma cópia que não terminou."
                    + " Copie o arquivo da sua própria cópia de novo e monte outra vez.";
        }
        // #1662, #2559, #2682: an NCA with a rights id whose ticket the file does not have (nx_nca.c, nx_direct.c): the same file stops the same way at
        // every Retry, and only a dump with its ticket helps. A personalized one is the console's own, which no other device can use
        if (m.contains("personalized"))
            return fileIn(message, "Um arquivo do jogo") + " tem um ticket que só funciona no console para o qual foi feito, então " + game + " não foi importado." + same
                    + " Faça a cópia desse arquivo de novo no seu console, com ticket comum, e monte outra vez.";
        if (m.contains("no ticket for its rights id"))
            return fileIn(message, "Um arquivo do jogo") + " não tem ticket dentro, então " + game + " não foi importado." + same
                    + " O app precisa do ticket para ler os dados do jogo, e ele ficou de fora quando o arquivo foi feito. Faça a cópia de novo no seu console com o"
                    + " ticket e monte outra vez.";
        boolean compressed = m.contains(".ncz") || m.contains(".nsz") || m.contains(".xcz") || m.contains("compressed");
        // an uncompressed game file whose bytes do not match the checksums its own hash layers hold ("<file>: the update v<n> is damaged: <why>", issue #561):
        // the same file stops the same way at every Retry
        if (!compressed && m.contains(DAMAGED))
            return fileIn(message, "Um arquivo do jogo") + " está danificado, então " + game + " não foi importado." + same
                    + " O conteúdo não bate com a conferência que está dentro dele, então mudou ao ser copiado. Copie o arquivo de novo, ou faça outra cópia no"
                    + " seu console, e monte outra vez.";
        // #1697, #1745, #1750: a title's meta NCA that does not read as an NCA, which the importer tells apart by the file's other NCAs (nx_nca.c
        // meta_not_nca). The card said "Tap Retry", which never helps; one whose keys read none of the file's NCAs is Compressed.keys'
        if (m.contains("does not read as an nca") && m.contains("other ncas read with the same keys"))
            return fileIn(message, "Um arquivo do jogo") + " está danificado, então " + game + " não foi importado." + same + " Uma parte dele não é lida como dados de jogo, enquanto as"
                    + " outras são lidas com as suas chaves, então as chaves estão certas. Ele deve ter mudado ao ser copiado. Copie o arquivo de novo, ou faça outra cópia"
                    + " no seu console, e monte outra vez.";
        if (m.contains("does not read as an nca") && m.contains("header is not encrypted"))
            return fileIn(message, "Um arquivo do jogo") + " foi alterado por alguma ferramenta depois da cópia, então " + game + " não foi importado." + same + " As partes dele estão"
                    + " sem criptografia, e o app só lê os arquivos como o console copia. Faça a cópia do jogo de novo no seu console e monte outra vez.";
        if (!compressed) return null;
        if (m.contains("keys inside"))
            return file + " não bate com as suas chaves, então " + game + " não foi importado." + same + " Comprima o jogo de novo a partir da sua cópia, ou monte com o arquivo sem compressão.";
        if (m.contains("zstd window") || m.contains("ncz layout") || m.contains("block layout") || m.contains("blocks, more than"))
            return file + " foi comprimido com opções que o app não lê, então " + game + " não foi importado." + same + " Comprima de novo com as opções padrão do nsz, ou monte com o arquivo sem compressão.";
        if (m.contains("checksum") || m.contains("cut off") || m.contains("damaged") || m.contains("does not decompress") || m.contains("not a compressed nca"))
            return file + " está danificado ou incompleto, então " + game + " não foi importado." + same + " Copie ou comprima o arquivo de novo, ou monte com o arquivo sem compressão.";
        return null;
    }

    /**
     * An importer error about a game file the player's prod.keys cannot open ("&lt;file&gt;: &lt;nca&gt;: prod.keys has no key_area_key_application_0c", issue #1427) in a
     * player's words, or null when it is not one. The same keys stop the same way at every Retry: new keys mend it, then Retry
     */
    public static String keys(String message, String name, boolean unchanged) {
        if (message == null) return null;
        // #1697, #1745, #1750: no NCA of the file reads with the keys' header key (nx_nca.c meta_not_nca): the keys, or a file that is no dump.
        // A player whose keys build other games has the second; new keys mend the first, then Retry
        if (message.contains("(wrong header key, or not a dump?)")) {
            String game = name == null || name.isEmpty() ? "o jogo" : name;
            return fileIn(message, "Um arquivo do jogo") + " não abre com as suas chaves, então " + game + " não foi importado." + (unchanged ? " Nada foi mudado." : "")
                    + " Nenhuma parte dele é lida com as suas chaves. Se elas montam os seus outros jogos, o arquivo não é uma cópia que o app"
                    + " consiga ler, então faça a cópia do jogo de novo no seu console. Se nenhum jogo monta, copie as chaves do console de novo, escolha em Ajustes › Console ›"
                    + " Chaves e toque em Repetir.";
        }
        int k = message.indexOf("prod.keys has no ");
        if (k < 0) return null;
        String key = message.substring(k + 17).split("[\\s(]", 2)[0], game = name == null || name.isEmpty() ? "o jogo" : name;
        return fileIn(message, "Um arquivo do jogo") + " precisa de uma chave que o seu prod.keys não tem (" + key + "), então " + game + " não foi importado." + (unchanged ? " Nada foi mudado." : "")
                + " As suas chaves são de um firmware mais antigo do que este arquivo pede. Copie as chaves do seu console de novo depois de atualizar o console, escolha em Ajustes › Console › Chaves"
                + " e toque em Repetir.";
    }

    /**
     * The importer's "the update v262144 that was picked is not in the game's files" in a player's words, or null when it is another message (GitHub issue #2816).
     * No Retry mends it: the picked file holds another title's update (another region's), or was replaced since it was picked
     */
    public static String notItsUpdate(String message, String name, boolean unchanged) {
        if (message == null || !message.contains("that was picked is not in the game's files")) return null;
        String game = name == null || name.isEmpty() ? "o jogo" : name;
        return "A atualização escolhida para " + game + " não é uma atualização deste jogo, então " + game + " não foi importado." + (unchanged ? " Nada foi mudado." : "")
                + " O arquivo pode ter a atualização de outra região ou edição, que tem outro ID, ou foi trocado depois. Na página do jogo, toque em Atualização e escolha"
                + " a deste jogo, ou Sem atualização, e monte de novo.";
    }

    /** The file an importer message names first (its messages start "<file name>: " or "<file name> is"), else "The compressed game file" */
    static String fileIn(String message) { return fileIn(message, "O arquivo comprimido do jogo"); }

    /** The same, with another name for a file it cannot name. "<nca> in <path>: ..." (nximport.c) names the file by its path: its own name is taken */
    static String fileIn(String message, String otherwise) {
        int c = message.indexOf(": "), s = message.indexOf(" is ");
        int end = c < 0 ? s : s < 0 ? c : Math.min(c, s);
        String f = end > 0 ? message.substring(0, end).trim() : "";
        f = f.substring(Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\')) + 1);
        String l = f.toLowerCase(Locale.ROOT);
        return l.endsWith(".nsz") || l.endsWith(".xcz") || l.endsWith(".nsp") || l.endsWith(".xci") ? f : otherwise;
    }
}
