package dev.peanuts.local;

/**
 * Peanuts Local's texts (CONTRACT C8, DESIGN 6, the canvas boards P1 to P10, T3 and T4), in one place for the Play together sheet, its pages, the rooms list and
 * the in-game Players tab. Where the shown words differ from the reach sentence's, the shown ones are used. Plain Java: LocalTextJvmTest.
 */
public final class LocalText {
    private LocalText() {}

    public static final String PLAY_TOGETHER = "Jogar junto";
    /** The game page's tile (GamePage), after the game's areas, and what the bottom screen says about it */
    public static final String TILE = "Jogo local", TILE_LINE = "Jogar junto neste Wi-Fi",
            TILE_TEXT = "Jogue com outras pessoas no mesmo Wi-Fi. Abra com Jogar e use o modo local do próprio jogo, ou abra uma sala ou entre numa aqui. "
                    + "Cada aparelho roda a própria cópia, com o próprio save.";
    public static final String HOST = "Abrir uma sala", HOST_LINE = "Os outros do seu Wi-Fi entram com você";
    public static final String JOIN = "Entrar numa sala";
    public static final String START = "Abrir o jogo";
    public static final String IN_GAME = "No jogo, abra o modo local. Os outros entram pelo Forja no aparelho deles.";
    public static final String NO_ROOMS = "Nenhuma sala neste Wi-Fi ainda";
    public static final String HOTSPOT = "Algumas redes Wi-Fi separam os aparelhos, quase sempre as de visitantes e públicas. O roteador de um celular funciona: um jogador liga e "
            + "os outros conectam nele.";
    public static final String REACH = "Os dois aparelhos precisam estar no mesmo Wi-Fi. Algumas redes separam os aparelhos, quase sempre as de visitantes. O roteador de um celular funciona.";
    public static final String UNREACHABLE = "Não foi possível chegar à sala. " + REACH;
    public static final String FULL = "A sala está cheia (8 jogadores).";
    public static final String REMOVED = "Removido pelo anfitrião.";

    /** A room of the list that cannot be reached: "Couldn't reach Lena's room" (C3) */
    public static String unreachable(String hostName) { return "Não foi possível alcançar " + room(hostName); }

    /** "Lena's room" */
    public static String room(String hostName) { return hostName + ": sala"; }

    // ---- P1: the sheet ----

    /** Under the sheet's title: "Mario Kart 8 Deluxe, on this Wi-Fi" */
    public static String where(String game) { return game + ", neste Wi-Fi"; }

    public static final String READY_NOTE = "Cada aparelho precisa do jogo pronto e do próprio save.";
    public static final String LINK_PLAY = "O Link Play fica desligado num jogo aberto por aqui.";

    /** Under the sheet's rows: Play alone is enough (a ready start, LocalGame); not said while Link Play is set, which then keeps the start */
    public static final String PLAY_ALONE = "Ou só aperte Jogar e crie ou entre numa sala dentro do jogo.";
    public static final String CLOSE = "Fechar", BACK = "Voltar", TRY_AGAIN = "Tentar de novo";

    /** The Join row's line: this title's rooms on the network (RoomBrowser.nearby), null for none */
    public static String nearby(int rooms) { return rooms <= 0 ? null : rooms == 1 ? "1 sala por perto" : rooms + " salas por perto"; }

    // ---- P2 and T4: Host a room ----

    public static final String ROOM_CODE = "Código da sala";
    public static final String CODE_LINE = "Os outros escolhem a sua sala em Entrar numa sala, ou escrevem este código. Só no mesmo Wi-Fi.";
    public static final String CODE_LINE_WIDE = "Os outros escolhem a sua sala em Entrar numa sala, ou escrevem este código.";
    public static final String YOUR_NAME = "O seu nome", CHANGE = "Mudar", RENAME = "Renomear";
    public static final String GAME_VERSION = "Versão do jogo", MODS = "Mods", PLAYERS = "Jogadores", UP_TO = "Até 8";
    public static final String SAME_NEEDED = "Os outros precisam da mesma versão do jogo e dos mesmos mods.";
    public static final String READY_TO_HOST = "Pronto para abrir a sala";
    public static final String KEEP_ON = "Deixe as telas ligadas enquanto jogam. A sala termina para todos quando este jogo parar.";

    /** "Address " and the host's LAN address (small, under the code) */
    public static String address(String host) { return "Endereço " + host; }

    /** The mods and cheats on for a start: "None on", "2 on" */
    public static String modsOn(int n) { return n <= 0 ? "Nenhum ligado" : n + " ligado"; }

    /**
     * How a game names its local play, for the steps: {its short name, the mode, where the player's name shows}, e.g. {"Mario Kart", "Wireless Play",
     * "race"} (LdnGames.play); null: the general words
     */
    private static String mode(String[] play) { return play == null ? "o modo local dele" : play[1]; }

    /** "In Mario Kart, open Wireless Play"; "In the game, open its local play" */
    private static String open(String[] play) { return play == null ? "No jogo, abra o modo local" : "Em " + play[0] + ", abra " + play[1]; }

    /** P2: what the host does after Start game */
    public static String hostSteps(String[] play) {
        return "Depois que o jogo abrir, abra o modo local." + (play == null ? "" : " Em " + play[0] + ": " + play[1] + ".")
                + " A sala fica aberta enquanto o jogo roda. Se esta tela apagar, todos saem da sala.";
    }

    /** T4: the same beside the code on a wide screen */
    public static String hostNow(String[] play) {
        return "Depois que o jogo abrir, abra " + mode(play) + " e crie uma sala. Os jogadores veem no app assim que o jogo rodar.";
    }

    // ---- P3, P4 and T3: Join a room ----

    public static final String JOIN_SUB = "Salas neste Wi-Fi";
    public static final String OTHER_GAMES = "Outros jogos";
    public static final String LOOKING = "Procurando mais salas";
    public static final String CODE_FIELD = "Código da sala ou endereço";
    public static final String CODE_HINT = "O anfitrião vê o código no menu rápido do jogo, em Jogadores, e em Abrir uma sala.";
    public static final String JOIN_BUTTON = "Entrar", CODE_BUTTON = "Entrar com código ou endereço", CODE_SHORT = "Código";
    public static final String NOT_OPEN = "A sala ainda não está aberta";

    /** Under "No rooms on this Wi-Fi yet" */
    public static String empty(String game) { return "Quando alguém abrir uma sala de " + game + " neste Wi-Fi, ela aparece aqui."; }

    /** A room's players: "2 of 8 players"; "Room not open yet" while the host's game has not opened it */
    public static String players(int count, int max) { return max <= 0 ? NOT_OPEN : count + " de " + max + " jogadores"; }

    /** The list's state for another version: "Other version: 4.0.0. Yours: 4.0.1" when both are known and differ, else "Other version" */
    public static String otherVersion(String theirs, String ours) {
        return theirs != null && ours != null && !theirs.equals(ours) ? "Outra versão: " + theirs + ". A sua: " + ours : "Outra versão";
    }

    /** Why a room of the list cannot be joined, for its tap (P6): what stands in the way, and what to do */
    public static final class Why {
        public final String title, text;
        public final boolean again;   // a failed reach: Try again
        Why(String title, String text, boolean again) { this.title = title; this.text = text; this.again = again; }
    }

    /**
     * The explanation of a room's state. compat: RoomCompat's; host: the host's name; game: the room's game by name (null when not known); inLibrary and
     * built: that game here; theirs and ours: the display versions (null when not known); count and max: its players; newer: the room speaks a newer
     * protocol. Null when nothing stands in the way
     */
    public static Why why(RoomCompat compat, String host, String game, boolean inLibrary, boolean built, String theirs, String ours, int count, int max,
                          boolean newer) {
        String room = room(host), what = game != null ? game : "este jogo";
        switch (compat) {
            case OTHER_PROTOCOL:
                return newer ? new Why(room + " precisa de um app mais novo", "Atualize o app neste aparelho e entre.", false)
                        : new Why(room + " usa um app mais antigo", "O anfitrião precisa atualizar o app antes.", false);
            case OTHER_GAME:
                if (!inLibrary) return new Why(game != null ? game + " não está nos seus jogos" : room + " joga um jogo que você não tem",
                        "Todos na sala precisam do jogo. Adicione aos seus jogos, monte e entre.", false);
                if (!built) return notBuilt(room, what);
                return new Why(room + " joga " + what, "Abra o " + what + ": abra Jogar junto para entrar nesta sala.", false);
            case NOT_BUILT:
                return notBuilt(room, what);
            case OTHER_VERSION: {
                boolean both = theirs != null && ours != null && !theirs.equals(ours);
                return new Why(both ? room + " joga a versão " + theirs : room + " joga outra versão",
                        (both ? "A sua é " + ours + ". " : "") + "Todos na sala precisam da mesma versão do jogo. Importe a mesma atualização nos dois aparelhos "
                                + "e monte de novo.", false);
            }
            case OTHER_MODS:
                return new Why(room + " tem outros mods ligados", "Todos na sala precisam dos mesmos mods e trapaças. Ligue os mesmos do anfitrião, ou desligue "
                        + "nos dois aparelhos.", false);
            default:
                return max > 0 && count >= max ? new Why(room + " está cheia", count + " de " + max + " jogadores. Quando alguém sair, a sala aparece aberta de novo.",
                        false) : null;
        }
    }

    private static Why notBuilt(String room, String game) {
        return new Why("Montar " + game + " antes", room + " joga " + game + ". Monte na página do jogo e entre.", false);
    }

    /** A room the probe could not reach (P6's join failed): Try again */
    public static Why unreached(String host) { return new Why(host == null ? "Não foi possível chegar à sala" : unreachable(host), REACH, true); }

    // ---- P7 and T3: a room ----

    public static final String SAME_GAME = "Mesmo jogo", READY = "Pronto", SAME_VERSION = "Mesma versão", SAME_MODS = "Mesmos mods";
    public static final String REACHED = "Sala alcançada", JUST_NOW = "Agora mesmo";

    /** In place of "Room reached" for a room the host's game has not opened: nothing answers there yet, and the start does not wait for it */
    public static String notOpen(String[] play, String host) {
        return host + " ainda não criou a sala em " + (play == null ? "o modo local do jogo" : play[1]) + ". Você já pode abrir: ela aparece no seu "
                + "jogo assim que " + host + ".";
    }
    public static final String START_AND_JOIN = "Abrir o jogo e entrar";
    public static final String CHECKED_AT_JOIN = "O jogo confere a versão e os mods quando você entra.";
    public static final String HERE = "Abra o jogo aqui.";

    /** A room joined by its code, before the list knows it: "Room C1CH2" */
    public static String codeRoom(String code) { return "Sala " + code; }

    /** P7's second and third steps; host: the host's name (null: a room joined by its code); me: the player's name */
    public static String[] joinSteps(String[] play, String host, String me) {
        String where = play == null ? "game" : play[2];
        return new String[] {
            HERE,
            open(play) + " e procure salas.",
            "Escolher de novo a pasta de " + (host == null ? "o anfitrião" : host) + ": sessão. O seu nome no " + where + " is " + me + "."};
    }

    /** T3: the same in one sentence beside the list */
    public static String joinNow(String[] play, String host) {
        return "Depois que o jogo abrir, abra " + mode(play) + " e escolha " + (host == null ? "o anfitrião" : host) + ".";
    }

    // ---- The quick menu's Players tab before a room, in a run started without choosing (LocalGame) ----

    /** The start's toast while it reads the mods' files (the first start after a mod changed): local play compares them between the devices */
    public static final String CHECKING_MODS = "Conferindo os mods deste jogo para o modo local";

    /** The card on top: ready, nothing to choose first; the game's own local play makes the room or finds one */
    public static final String READY_TITLE = "Pronto para o modo local", READY_LINE = "Crie ou entre numa sala no modo local do jogo.";
    public static final String NO_WIFI_TITLE_SHORT = "No Wi-Fi";
    public static final String ROOMS_NEARBY = "Salas por perto";
    public static final String CODE_SUB = "Para uma sala que a lista não mostra";
    public static final String SAME_WIFI = "Todos precisam estar no mesmo Wi-Fi. Se uma sala não aparecer, o roteador de um celular funciona.";

    /** A room's mark in the list: it shows up in the game (Open), or why not */
    public static final String MARK_OPEN = "Abrir", MARK_FULL = "Cheia", MARK_NOT_OPEN = "Fechada";

    /** The mark of a room this device cannot join (RoomCompat other than OK) */
    public static String mark(RoomCompat k) {
        switch (k) {
            case OTHER_MODS: return "Outros mods";
            case OTHER_VERSION: return "Outra versão";
            case OTHER_PROTOCOL: return "Outra versão do app";
            case OTHER_GAME: return "Outro jogo";
            case NOT_BUILT: return "Primeiro monte";
            default: return null;
        }
    }

    /** A room typed as its code or address: the game's room list shows it from now on */
    public static String codeAdded(String code) { return codeRoom(code) + " adicionada. Aparece quando o jogo procurar salas."; }

    /** The host's room code in the tab: what it is for */
    public static final String CODE_FOR = "O código da sua sala. Os outros escrevem em Entrar numa sala.";

    // ---- P10: Play without Wi-Fi ----

    public static final String NO_WIFI_TITLE = "Jogar sem Wi-Fi";
    public static final String NO_WIFI_INTRO = "No trem ou na casa de alguém: um celular liga o roteador e os outros conectam nele. Não usa internet.";
    public static final String[][] NO_WIFI_STEPS = {
        {"Um jogador liga o roteador", "Configurações do Android, Conexões, Roteador Wi-Fi. Os dados móveis podem ficar desligados."},
        {"Os outros conectam nele", "Como em qualquer Wi-Fi, com nome e senha."},
        {"Qualquer um abre a sala", "O celular do roteador ou outro. Se a sala não aparecer, escreva o código dela."}};
    public static final String NO_WIFI_NOTE = "O roteador gasta mais bateria. Se o celular do anfitrião também for o roteador, ligue no carregador.";
}
