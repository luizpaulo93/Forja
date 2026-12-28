package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The ten sections of Settings (in place of one long page), as data: each section's label, icon,
 * line under its title and groups, and in each group the rows by their title as Settings builds them (upstream's MainActivity.buildSettings and
 * LibrarySettings.add), each with the Peanuts icon of its tile. SettingsPage puts the rows Settings built into these places. A row this table does not
 * know (upstream added one) goes to the section of the heading it was built under, in a group "More", so nothing is lost after an update.
 * Plain Java, no Android: tests/test_settings_sections.py runs SettingsSectionsJvmTest on it.
 */
public final class SettingsSections {
    private SettingsSections() {}

    /** A row: its title as Settings builds it, and its tile's icon (a pi_* drawable's name) */
    public static final class Row {
        public final String title, icon;
        Row(String title, String icon) { this.title = title; this.icon = icon; }
    }

    /** A group of rows under its label, in one card */
    public static final class Group {
        public final String label;
        public final List<Row> rows;
        Group(String label, Row... rows) { this.label = label; this.rows = Collections.unmodifiableList(java.util.Arrays.asList(rows)); }
    }

    /** A section: a page of its own, an entry of the sidebar, a tablet's tile or a phone's card of it */
    public static final class Section {
        public final String key, label, icon, line;
        public final List<Group> groups;
        Section(String key, String label, String icon, String line, Group... groups) {
            this.key = key; this.label = label; this.icon = icon; this.line = line;
            this.groups = Collections.unmodifiableList(java.util.Arrays.asList(groups));
        }
    }

    /** Where a row goes: its section and its group's label ("More" for a row the table does not know) */
    public static final class Place {
        public final Section section;
        public final String group;
        public final String icon;   // the tile's icon, null when the table does not know the row
        Place(Section s, String group, String icon) { section = s; this.group = group; this.icon = icon; }
        @Override public String toString() { return section.key + "/" + group; }
    }

    public static final String MORE = "Mais";
    private static final String DEFAULTS = "Para todos os jogos. Os ajustes próprios de um jogo valem mais.";

    private static Row r(String title, String icon) { return new Row(title, icon); }

    public static final List<Section> ALL = Collections.unmodifiableList(java.util.Arrays.asList(
            new Section("library", "Biblioteca", "library", "Onde o app acha os jogos, o espaço que ocupam e o tempo que você jogou.",
                    new Group("Pastas", r("Pasta de jogos", "folder-games"), r("Pasta de atualizações e DLC", "addons"), r("Pasta de montagem", "folder-build"), r("Pasta de saves", "folder-saves"), r("Imagens do launcher", "picture"), r("Pasta do launcher", "external"), r("Adicionar pasta", "add"),
                            r("Pastas", "folder"), r("Procurar de novo", "search")),
                    new Group("Montagens", r("Só carregando", "battery"), r("Durante a noite", "sleep")),
                    new Group("PC", r("Ignorar computadores", "link")),
                    new Group("Espaço", r("Ler NSP / XCI direto", "storage"), r("Liberar espaço", "trash"), r("Armazenamento", "storage")),
                    new Group("Tempo de jogo", r("Jogado", "clock"))),
            new Section("console", "Console", "console", "O que os jogos encontram num console de verdade: chaves, firmware, idioma e relógio.",
                    new Group("Chaves e firmware", r("Chaves", "key"), r("Firmware", "firmware")),
                    new Group("Idioma", r("Idioma do console", "language")),
                    new Group("Relógio", r("Hora do dia", "clock"))),
            new Section("graphics", "Gráficos", "driver", DEFAULTS,
                    new Group("Driver", r("Driver de vídeo", "driver")),
                    new Group("Imagem", r("Modo do console", "docked"), r("Resolução", "resolution"), r("Escala da resolução", "scale"), r("Ampliação", "upscale"),
                            r("Nitidez do FSR", "sharpness"), r("Filtro CRT", "crt"), r("Filtro CRT na tela de baixo", "crt"), r("Resolução dinâmica", "dynamic")),
                    new Group("Velocidade", r("Limite de quadros", "gauge"), r("Geração de quadros", "frame-gen"), r("Opções da geração de quadros", "frame-gen"), r("Usar os núcleos rápidos", "cores"), r("Aprender shaders jogando", "shader-learn"), r("Painel", "overlay"))),
            new Section("controls", "Controles", "controller", DEFAULTS,
                    new Group("Controles", r("Controles", "controller")),
                    new Group("Toque", r("Controle na tela", "touch-controls")),
                    new Group("No jogo", r("Controle: painel do jogo", "controller"), r("Botão do menu rápido", "menu"))),
            // Screens: a device without a second screen builds no row of Second screen (LibrarySettings), so the group is not there (ScreensCard names its rows)
            new Section("screens", "Telas", "companion", "O que cada tela mostra, onde fica o app da segunda tela e quando a tela fica ligada.",
                    new Group("Segunda tela", r("Tela de baixo", "companion"), r("Jogos sem app de segunda tela", "screens-cover"), r("Trocar as telas", "swap-off"),
                            r("Igualar o brilho da tela principal", "sun")),
                    new Group("Segunda tela", r("Segunda tela ao lado do jogo", "beside"), r("Segunda tela numa TV", "tv-companion")),
                    new Group("TV", r("TV e monitores", "tv")),
                    new Group("Tela", r("Giro da tela", "screen-landscape"), r("Organizar telas", "picture"), r("Manter a tela ligada durante a preparação", "awake"))),
            new Section("users", "Usuários", "user", "Quem joga, e os Miis e amiibo que os jogos podem usar.",
                    new Group("Usuários", r("Usuários", "user")),
                    new Group("Miis", r("Miis", "mii")),
                    new Group("amiibo", r("amiibo", "amiibo"), r("Fotos dos amiibo", "amiibo"))),
            new Section("app", "App", "settings", "A aparência do app, os avisos, o painel do jogo e as atualizações.",
                    new Group("Para os seus jogos", r("Kits de montagem", "kit"), r("Segunda tela", "companion")),
                    new Group("Aparência", r("Visual da tela inicial", "library"), r("Tema", "contrast")),
                    new Group("Sensação", r("Vibração ao toque", "haptics"), r("Movimento", "motion"), r("Sons", "sound")),
                    new Group("Pop-ups", r("Pop-ups", "info"), r("Lugar nos jogos", "aim"), r("Tempo dos avisos", "clock"), r("Tamanho dos avisos", "resize"),
                            r("Avisos ao mesmo tempo", "layers"), r("Som dos avisos", "sound")),
                    new Group("Painel do jogo", r("Aba Mods", "mods")),
                    new Group("Atualizações", r("Atualização do app", "download"), r("Procurar atualizações", "update"), r("Novidades", "log"), r("Atualizações beta", "update"), r("Kits de mod", "kit")),
                    new Group("Conta", r("peanuts-native.dev", "user"), r("Meus relatos", "list"), r("Report updates", "update")),
                    new Group("Extras", r("Experiência suave", "peanut"), r("Tela de abertura", "play"), r("Aviso de gráficos em preparação", "hourglass"),
                            r("Aviso do driver de vídeo", "driver"), r("Tocar junto com o som de outros apps", "audio"))),
            new Section("help", "Ajuda", "info", "Testes deste aparelho, o registro e respostas para dúvidas comuns.",
                    new Group("Testes", r("Teste do aparelho", "check"), r("Autoteste de gráficos", "self-test")),
                    new Group("Dúvidas e registros", r("Perguntas e respostas", "question"), r("Compartilhar relatório", "share"), r("Send log", "share"))),
            new Section("developer", "Desenvolvedor", "developer", "Para testes e para o adb. Deixe como está, a não ser que alguém peça para mudar.",
                    new Group("Em teste", r("Avançado", "settings"), r("Ajustes de teste", "flask"), r("Controle por ADB (depuração)", "usb"), r("Visão de desenvolvedor", "terminal"))),
            new Section("about", "Sobre", "peanut", "O app, os jogos dele e quem fez.")));

    /** What each section holds, in a few words: a tablet's tile of it (SettingsPage's hub) */
    private static final String[][] SUMMARY = {
            {"library", "Pastas de jogos, atualizações e DLC, montagens, espaço e tempo de jogo"}, {"console", "Chaves, firmware, idioma e relógio"},
            {"graphics", "Driver de vídeo, imagem e velocidade"}, {"controls", "Botões, botões na tela e controle"},
            {"screens", "As duas telas, o app da segunda tela, TV, giro e tela sempre ligada"}, {"users", "Usuários, Miis e amiibo"},
            {"app", "Visual, tema, vibração, movimento, sons, avisos, painel do jogo, atualizações, Experiência suave e som de outros apps"},
            {"help", "Teste do aparelho, autoteste, registro e respostas"}, {"developer", "Avançado, ajustes de teste, adb e visão de desenvolvedor"},
            {"about", "O app, os jogos, créditos e licenças"}};

    /** A section's few words of what it holds; its line when there are none. Screens' on a device without a second screen speaks of one screen */
    public static String summary(Section s, DeviceScreens.Kind kind) {
        if (s.key.equals("screens") && kind != DeviceScreens.Kind.TWO_SCREENS) return "O app da segunda tela ao lado do jogo, TV, giro e tela sempre ligada";
        for (String[] x : SUMMARY) if (x[0].equals(s.key)) return x[1];
        return s.line;
    }

    /** A section's icon on this device: Screens shows this kind of device (two screens, a phone, a tablet, a foldable, a handheld) */
    public static String icon(Section s, DeviceScreens.Kind kind) {
        return s.key.equals("screens") ? kind.icon : s.icon;
    }

    /** The rows whose values a phone's card of a section shows (SettingsPage's overview), each as its row's title then the word it is shown under */
    private static final String[][] GLANCE = {
            {"library", "Jogado", "Jogado"}, {"graphics", "Driver de vídeo", "Driver", "Limite de quadros", "Taxa de quadros"},
            {"screens", "Tela de baixo", "Tela de baixo"}, {"app", "Tema", "Tema", "Visual da tela inicial", "Início"}};

    /** A longer value is a sentence about its row (what it does, what to pick), not what it is set to */
    static final int GLANCE_LONGEST = 26;

    /**
     * What a phone's card of the section says it is set to: [word, value] for each of its GLANCE rows whose value (by the row's title, null for a row that
     * shows none) is short enough to read at a glance. Empty: the card says brief(s)
     */
    public static List<String[]> glance(Section s, java.util.function.Function<String, CharSequence> value) {
        List<String[]> out = new ArrayList<>();
        for (String[] g : GLANCE) {
            if (!g[0].equals(s.key)) continue;
            for (int i = 1; i + 1 < g.length; i += 2) {
                CharSequence v = shorten(g[i], value.apply(g[i]));
                if (v != null && v.length() > 0 && v.length() <= GLANCE_LONGEST) out.add(new String[] {g[i + 1], v.toString()});
            }
        }
        return out;
    }

    /**
     * A row's value as its card shows it: Played the time alone ("12 h 40 min", not "12 h 40 min across 10 games"), GPU driver its name without the Vulkan
     * version in brackets, cut to fit when the name is still long; the page itself keeps the full value. Other values as they are
     */
    static CharSequence shorten(String title, CharSequence v) {
        if (v == null) return null;
        String t = v.toString();
        if (title.equals("Jogado")) {
            int at = t.indexOf(" across ");
            return at > 0 ? t.substring(0, at) : t;
        }
        if (title.equals("Driver de vídeo")) {
            int at = t.indexOf(" (");
            if (at > 0 && t.endsWith(")")) t = t.substring(0, at);
            return t.length() > GLANCE_LONGEST ? t.substring(0, GLANCE_LONGEST - 1).trim() + "\u2026" : t;
        }
        return v;
    }

    /** What each section holds in the fewest words: a phone's card of it when it has no value to show */
    private static final String[][] BRIEF = {
            {"library", "Pastas, montagens e espaço"}, {"console", "Chaves, firmware e relógio"}, {"graphics", "Driver, imagem e velocidade"},
            {"controls", "Botões, toque e controle"}, {"screens", "Segunda tela, TV e giro"}, {"users", "Usuários, Miis e amiibo"},
            {"app", "Aparência, toque e atualizações"}, {"help", "Testes, registro e respostas"}, {"developer", "Avançado e testes"},
            {"about", "O app, créditos e licenças"}};

    public static String brief(Section s) {
        for (String[] x : BRIEF) if (x[0].equals(s.key)) return x[1];
        return s.line;
    }

    /**
     * The rows whose icon shows what they are set to now: the row's title, then pairs of how its value line starts (a whole word or more) and the icon
     * for it. A row with a switch has the pairs "on" and "off" instead. A value that starts otherwise (upstream changed its text) keeps the table's icon
     */
    static final String[][] BY_VALUE = {
            {"Tela de baixo", "Ligado", "companion", "Desligado", "screens-android"},
            {"Jogos sem app de segunda tela", "A capa do jogo", "screens-cover", "Números", "gauge", "Android's", "screens-android", "Precisa de", "screens-android"},
            {"Trocar as telas", "Ligado", "swap-on", "Desligado", "swap-off"},
            {"Segunda tela ao lado do jogo", "on", "beside", "off", "screen-landscape"},
            {"Segunda tela numa TV", "on", "tv-companion", "off", "tv"},
            {"Giro da tela", "Automático", "screen-rotate", "Deitada", "screen-landscape", "Inverter", "screen-landscape-reverse"},
            {"Manter a tela ligada durante a preparação", "on", "awake", "off", "sleep"},
            {"Modo do console", "Na base", "docked", "Portátil", "console"}};

    /** Whether the row's icon follows its value (BY_VALUE) */
    public static boolean followsValue(String title) {
        for (String[] r : BY_VALUE) if (r[0].equals(title)) return true;
        return false;
    }

    /**
     * The icon of a row's tile as it is set now: from its value line, or from its switch (on: null when it has none); otherwise the table's icon (the
     * place's), null for a row the table does not know
     */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String now = on != null ? (on ? "on" : "off") : value == null ? "" : value.toString();
            for (int i = 1; i + 1 < r.length; i += 2) if (startsWord(now, r[i])) return r[i + 1];
        }
        return p == null ? null : p.icon;
    }

    private static boolean startsWord(String s, String start) {
        return s.startsWith(start) && (s.length() == start.length() || !Character.isLetter(s.charAt(start.length())));
    }

    /** Upstream's headings of the one long page, and the section their rows belong to now (for a row the table does not know, and for Ctl's old names) */
    private static final String[][] HEADINGS = {
            {"Biblioteca", "library"}, {"Atualizações", "app"}, {"Tela", "screens"}, {"Controles", "controls"}, {"Desempenho e imagem", "graphics"},
            {"Padrões do jogo", "graphics"}, {"Sistema", "console"}, {"Ajuda", "help"}, {"Sobre", "about"}};

    public static Section section(String key) {
        for (Section s : ALL) if (s.key.equals(key)) return s;
        return null;
    }

    /** Where a row of this title goes; heading is the label it was built under on the long page (null: none, the first card) */
    public static Place place(String title, String heading) {
        for (Section s : ALL) for (Group g : s.groups) for (Row r : g.rows) if (r.title.equals(title)) return new Place(s, g.label, r.icon);
        return new Place(ofHeading(heading), MORE, null);
    }

    /** The section of one of upstream's headings; App for one this table does not know */
    static Section ofHeading(String heading) {
        if (heading != null) for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(heading.trim())) return section(h[1]);
        return section("app");
    }

    /** The place a name points at, for the control interface (`nav to=settings section=...`): a section's label or key, a group's label, or one of the
     *  long page's old headings (its section). Null when it is none of these */
    public static Place find(String name) {
        if (name == null) return null;
        String n = name.trim();
        for (Section s : ALL) if (s.label.equalsIgnoreCase(n) || s.key.equalsIgnoreCase(n)) return new Place(s, null, s.icon);
        for (Section s : ALL) for (Group g : s.groups) if (g.label.equalsIgnoreCase(n)) return new Place(s, g.label, s.icon);
        for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(n)) return new Place(section(h[1]), null, null);
        return null;
    }

    /** Every name find() takes, for the control interface's error line */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Section s : ALL) out.add(s.label);
        return out;
    }

    /** The group order of a section, with "More" last for rows the table does not know */
    public static List<String> groupOrder(Section s) {
        List<String> out = new ArrayList<>();
        for (Group g : s.groups) out.add(g.label);
        out.add(MORE);
        return out;
    }

    /** The position of a row in its group (the table's order; a row it does not know after the others, in the order it was built) */
    public static int order(Section s, String group, String title) {
        for (Group g : s.groups) if (g.label.equals(group)) for (int i = 0; i < g.rows.size(); i++) if (g.rows.get(i).title.equals(title)) return i;
        return Integer.MAX_VALUE;
    }
}
