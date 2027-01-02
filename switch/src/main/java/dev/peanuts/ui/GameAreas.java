package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The areas of a game's page (GamePage), as data: each area's label, icon
 * and line, and for every row upstream's GameSettings and MainActivity.gameTab build, the area, the group and the Peanuts icon it gets. Keyed by the
 * row's title as upstream builds it. A row this table does not know (upstream added one) goes to the area of the heading it was built under, in a
 * group "More", with its own emoji, so nothing is lost after an update. Plain Java, no Android: tests/test_game_page.py runs GameAreasJvmTest on it.
 */
public final class GameAreas {
    private GameAreas() {}

    public static final String GRAPHICS = "graphics", MODS = "mods", SAVES = "saves", OPTIONS = "options", CONTROLS = "controls", COMPANION = "companion",
            BUILD = "build", FILES = "files", HELP = "help", ADVANCED = "advanced", AMIIBO = "amiibo", ONLINE = "online";
    public static final String MORE = "Mais";

    /** One area: its key, its label on its tile and over its page, its Peanuts icon, and the line the bottom screen and a phone's page show under its name */
    public static final class Area {
        public final String key, label, icon, line;
        Area(String key, String label, String icon, String line) { this.key = key; this.label = label; this.icon = icon; this.line = line; }
    }

    /** The areas in the order of their tiles; Advanced last, as a quieter tile: in the last row's empty places, else across the width */
    public static final List<Area> ALL = Collections.unmodifiableList(Arrays.asList(
            new Area(GRAPHICS, "Gráficos", "picture", "Como o jogo é desenhado e a velocidade dele. O que não for definido aqui segue os Ajustes."),
            new Area(MODS, "Mods e trapaças", "mods", "Trapaças e mods que você adicionou deste aparelho. A trapaça vale na hora no jogo; o mod, a partir da próxima abertura."),
            new Area(SAVES, "Saves", "saves", "Os saves do jogo: faça uma cópia, traga uma de volta ou passe para outro usuário."),
            new Area(OPTIONS, "Opções do jogo", "game", "As opções próprias do jogo e o idioma. Quase todas valem a partir da próxima abertura."),
            new Area(CONTROLS, "Controles", "controller", "Vibração, botões e movimento deste jogo. O que não for definido aqui segue os Ajustes."),
            new Area(AMIIBO, "amiibo", "amiibo", "Os seus amiibo e todos os que este jogo usa: o que cada um faz aqui, os dados do jogo nele e Importar."),
            new Area(COMPANION, "Segunda tela", "companion", "A página da segunda tela feita para este jogo, e o que essa tela mostra enquanto ele roda."),
            new Area(BUILD, "Montar", "build", "Monta o jogo com os seus arquivos: a base, a atualização e a DLC, onde fica e quanto demora."),
            new Area(FILES, "Arquivos", "storage", "Os arquivos do jogo, o pacote, as pastas e o atalho."),
            new Area(HELP, "Ajuda", "info", "O seu tempo de jogo, o relatório mais recente e os detalhes do jogo."),
            new Area(ONLINE, "Jogo online", "peanuts_online", "Tudo sobre jogar este jogo pela internet: quem joga e por que pode estar desligado."),   // Peanuts Online, for a game Nextendo knows (dev.peanuts.online.OnlineArea); its tile sits beside Peanuts Local's
            new Area(ADVANCED, "Avançado", "settings", "Para testes e solução de problemas. Todas as opções começam em Automático.")));

    public static Area area(String key) {
        for (Area a : ALL) if (a.key.equals(key)) return a;
        return null;
    }

    /** The area before (-1) or after (+1) this one, round, among those the page has */
    public static String step(List<String> shown, String key, int delta) {
        if (shown.isEmpty()) return key;
        int i = shown.indexOf(key);
        if (i < 0) return shown.get(0);
        return shown.get(Math.floorMod(i + delta, shown.size()));
    }

    /** Where a row goes: its area, its group, its icon (null: keep its emoji) and its place in the group */
    public static final class Place {
        public final String area, group, icon;
        public final int order;
        Place(String area, String group, String icon, int order) { this.area = area; this.group = group; this.icon = icon; this.order = order; }
        @Override public String toString() { return area + "/" + group + "/" + icon; }
    }

    private static final Map<String, Place> ROWS = new HashMap<>();
    private static final List<String> GROUP_ORDER = new ArrayList<>();

    private static void group(String area, String group, String... titlesAndIcons) {
        GROUP_ORDER.add(area + "/" + group);
        for (int i = 0; i < titlesAndIcons.length; i += 2) ROWS.put(titlesAndIcons[i], new Place(area, group, titlesAndIcons[i + 1], i / 2));
    }

    static {
        group(GRAPHICS, "Driver", "Driver de vídeo", "driver");
        group(GRAPHICS, "Imagem", "Qualidade", "gauge", "Resolução", "resolution", "Janela", "window", "Cena 3D", "scene", "Modo do console", "docked", "Escala da resolução", "scale", "Ampliação", "upscale", "Clareza no movimento", "clarity", "Nitidez", "contrast",
                "Nitidez temporal", "contrast", "Nitidez do FSR", "contrast", "Tela", "display", "Formato da tela", "aspect", "Filtro CRT", "crt", "Modo leve", "leaf");
        group(GRAPHICS, "Velocidade", "Limite de quadros", "gauge", "Segurar 60 fps", "lock", "Velocidade normal do jogo", "fast-forward", "Resolução dinâmica", "dynamic", "Ritmo igual", "timing", "Geração de quadros", "frame-gen", "30 reais, 60 na tela", "frame-gen");
        group(OPTIONS, "Opções do jogo", "Edição Switch 2", "cartridge", "Vegetação completa", "leaf", "Sem camadas escondidas", "layers", "Trapaças", "mods",
                "Arquivos de trapaça", "folder", "Link Play", "link", "Idioma do jogo", "language", "amiibo", "amiibo");
        group(CONTROLS, "Controles", "Vibração", "rumble", "Mapa de botões", "buttons", "Controle na tela", "touch-controls", "Layout do controle", "layers", "Sensibilidade do movimento", "aim");
        group(COMPANION, "Segunda tela", "Segunda tela", "companion", "Mostrar o app da segunda tela", "tv-companion");
        group(SAVES, "Saves", "Fazer cópia dos saves", "save-up", "Restaurar saves", "history", "Importar save", "save-down", "Copiar para outro usuário", "users",
                "Apagar o save", "trash");
        group(BUILD, "Preparar", "Preparar de novo", "prism", "Preparando", "hourglass");
        group(FILES, "Pacote", "Exportar pacote…", "pack-out", "Importar pacote…", "pack-in");
        group(FILES, "Neste aparelho", "Pastas", "folder", "Pôr na tela inicial", "shortcut");
        group(HELP, "Ajuda", "Jogado", "clock", "Tentar de novo", "update", "Compartilhar relatório…", "share", "Compartilhar relatório", "share", "Compartilhar relatório da montagem", "log-build", "Contar como ele roda…", "check");
        group(ADVANCED, "Avançado", "Motor do Forja", "fast-forward", "Placa de vídeo no máximo", "gauge", "Acelerar antes da queda", "gauge", "Medição da GPU", "timing", "Desenhos agrupados", "copies", "Passes de desenho clássicos", "passes", "Pipelines em segundo plano", "pipeline",
                "Economia de RAM", "memory", "Usar os núcleos rápidos", "cores", "Pausar ao voltar", "pause", "Opções avançadas", "search", "Ambiente extra", "terminal");
    }

    /** The headings upstream builds its rows under (its sections and the Saves and Storage tabs' labels), to the area a row it adds later goes to */
    private static final Map<String, String> HEADINGS = new HashMap<>();
    static {
        for (String h : new String[] {"picture", "speed", "imagem", "velocidade"}) HEADINGS.put(h, GRAPHICS);
        for (String h : new String[] {"opções do jogo", "mods e trapaças", "mods"}) HEADINGS.put(h, OPTIONS);
        HEADINGS.put("controls", CONTROLS); HEADINGS.put("controles", CONTROLS);
        HEADINGS.put("companion", COMPANION); HEADINGS.put("segunda tela", COMPANION);
        HEADINGS.put("advanced", ADVANCED); HEADINGS.put("avançado", ADVANCED);
        HEADINGS.put("de quem é o save", SAVES);
        HEADINGS.put("saves", SAVES);
        for (String h : new String[] {"arquivos do jogo", "pack", "pacote"}) HEADINGS.put(h, FILES);
        HEADINGS.put("more", HELP); HEADINGS.put("mais", HELP);
    }

    /** A profile option's switch (GameSettings.optionIcon: an emoji by what its name touches) to its Peanuts icon */
    private static final Map<String, String> OPTION_EMOJI = new HashMap<>();
    static {
        OPTION_EMOJI.put("🔭", "resolution");
        OPTION_EMOJI.put("🧠", "memory");
        OPTION_EMOJI.put("⏩", "fast-forward");
        OPTION_EMOJI.put("🎚️", "settings");
    }

    /** The place of a row by its title; heading is the label it was built under (null: none), emoji its tile's emoji (a profile option's icon) */
    public static Place place(String title, String heading, String emoji) {
        Place p = title == null ? null : ROWS.get(title.trim());
        if (p != null) return p;
        String area = heading == null ? null : HEADINGS.get(heading.trim().toLowerCase(Locale.ROOT));
        if (area == null) area = OPTIONS;
        String icon = emoji == null ? null : OPTION_EMOJI.get(emoji.trim());
        if (area.equals(OPTIONS) && icon != null) return new Place(OPTIONS, "Opções do jogo", icon, 2);   // a profile's own switch: after Full vegetation and Hidden layers off, as upstream has it
        return new Place(area, MORE, null, 1000);
    }

    /** The groups of an area in the order its page shows them (More last) */
    public static List<String> groups(String area) {
        List<String> out = new ArrayList<>();
        for (String g : GROUP_ORDER) if (g.startsWith(area + "/")) out.add(g.substring(area.length() + 1));
        out.add(MORE);
        return out;
    }

    /**
     * A row whose icon follows its value (as in Settings: SettingsSections.BY_VALUE): its title, then pairs of the value's first word and the icon; a row
     * with a switch has "on" and "off". The table's icon stays when the value says something else
     */
    static final String[][] BY_VALUE = {
            {"Modo do console", "Na base", "docked", "Portátil", "console"}};

    /** The icon of a row as it is set now: by its value or its switch where the row's icon follows them, else the table's (null: keep the emoji) */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        if (p == null) return null;
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String v = on != null ? (on ? "on" : "off") : value == null ? "" : value.toString().trim();
            for (int i = 1; i + 1 < r.length; i += 2) if (v.regionMatches(true, 0, r[i], 0, r[i].length())) return r[i + 1];
        }
        return p.icon;
    }

    /** A value shortened for a tile's line: the words before a bracket or a colon (Fit (keep aspect) to Fit), at most 28 characters */
    public static String shortValue(CharSequence v) {
        if (v == null) return null;
        String s = v.toString().trim();
        int cut = s.length();
        for (String c : new String[] {" (", ": ", "; ", ". ", " " + (char) 0xB7 + " "}) { int i = s.indexOf(c); if (i > 0 && i < cut) cut = i; }   // and upstream's middle dot (spelled as a char: no dot in a string here)
        s = s.substring(0, cut).trim();
        if (s.length() > 28) s = s.substring(0, 27).trim() + "…";
        return s.isEmpty() ? null : s;
    }

    /** A tile's line from the values it names, in order, the empty ones left out, joined with commas */
    public static String line(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) if (v != null && !v.trim().isEmpty() && !out.contains(v.trim())) out.add(v.trim());
        return String.join(", ", out);
    }

    /** Every title the table knows, for the test */
    static java.util.Set<String> titles() { return ROWS.keySet(); }
}
