package dev.peanuts.smooth;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Developer view off (DevView, Settings › Developer): the in-game menu's plain words, and which of the start's notes only testers need. Each function hands
 * back the menu's own line when it does not know it, so an upstream change of a line shows the old words, never a broken sentence. Plain Java, no Android
 * (SmoothJvmTest).
 */
public final class PlayerWords {
    private PlayerWords() {}

    // ---- The start's notes ----

    /** A note of the game's start only a tester needs: a switch nothing reads (Readiness.unknownLine), DM_TEST_CRASH outside the test app */
    public static boolean forTesters(String note) {
        return note != null && (note.contains(" is not a switch of this build: nothing reads it") || note.contains("DM_TEST_CRASH not taken"));
    }

    // ---- The in-game menu's words (Developer view off) ----

    private static final Map<String, String> PANEL = new HashMap<>();
    static {
        PANEL.put("Vale na próxima abertura.", "Vale na próxima abertura.");   // SidePanel
        PANEL.put("Esta montagem não tem limite de quadros.", "Esta versão do app não tem limite de quadros.");                         // SidePanel.refresh
        PANEL.put("Não há nesta versão.", "Não há nesta versão do app.");                           // Lsfg.rows
        PANEL.put("Modo: desempenho (o único conjunto de shaders do LSFG do Eden)", "Modo: desempenho.");                              // Lsfg.rows
    }

    /** A line of the in-game menu in player words; the line itself when there is none for it */
    public static String panel(String s) {
        String p = s == null ? null : PANEL.get(s);
        return p != null ? p : s;
    }

    private static final Pattern HZ = Pattern.compile("^on, the display runs at (\\d+) Hz");

    /**
     * Frame generation's "Now:" line from the host's status (Native.frameGenStatus: "<state> <reason>", vka_framegen.c), in player words. null when the reason
     * is not one of the host's known ones (the caller keeps its own line)
     */
    public static String frameGen(String status) {
        if (status == null) return null;
        int sp = status.indexOf(' ');
        String code = sp > 0 ? status.substring(0, sp) : status, why = sp > 0 ? status.substring(sp + 1).trim() : "";
        if (why.equals("generating")) return "Agora: colocando quadros.";
        if (why.equals("on, waiting for a steady frame rate")) return "Agora: esperando uma taxa de quadros estável.";
        Matcher hz = HZ.matcher(why);
        if (hz.find()) return "Agora: em pausa. A " + hz.group(1) + " Hz a tela não tem espaço para quadros extras.";
        if (why.equals("off")) return "Agora: desligado.";
        // DM_FG_BACKEND=auto (an env.txt line) with neither generator able to run: "lsfg: <why>; zerofg: <why>". ZeroFG was the last one tried: its reason is the one to say
        int zf = why.startsWith("lsfg: ") ? why.indexOf("; zerofg: ") : -1;
        if (zf > 0) { String z = frameGen("-1 " + why.substring(zf + "; zerofg: ".length())); return z != null ? z : "Agora: não foi possível começar. Compartilhar relatório tem os detalhes."; }
        if (why.startsWith("DM_FG_BACKEND=") && why.endsWith("not in this build")) return "Agora: não há nesta versão do app.";   // the generator chosen is not in this build
        if (why.startsWith("no Lossless.dll")) return "Agora: precisa do seu Lossless.dll. Escolha em Ajustes › Gráficos › Geração de quadros.";
        if (why.startsWith("the GPU lacks")) return "Agora: a GPU deste aparelho não consegue rodar.";
        if (why.startsWith("the frame generation chain could not be made")) return "Agora: não foi possível começar. Compartilhar relatório tem os detalhes.";
        if (code.equals("-2") || why.startsWith("not in this build") || why.startsWith("not in this host")) return "Agora: não há nesta versão do app.";
        if (code.equals("-1") && why.contains("Lossless.dll")) return "Agora: não foi possível ler o seu Lossless.dll. Escolha de novo em Ajustes.";
        if (code.equals("0") && why.isEmpty()) return "Agora: ainda não está rodando.";
        return null;
    }
}
