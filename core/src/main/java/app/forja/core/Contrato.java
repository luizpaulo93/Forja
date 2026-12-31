// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

/** What the Forja's screens and the PS2 core's activity (app.forja.ps2.Ponte) say to each other: the intent's extras */
public final class Contrato {
    private Contrato() {}
    public static final String ATIVIDADE_PS2 = "com.armsx2.Main", PROCESSO_PS2 = ":ps2", LEITOR = ".ps2lib";
    /** Forja/PS2 */
    public static final String RAIZ = "forja.raiz";
    /** The disc: to play, or (with ROTA) the one a page is about */
    public static final String JOGO = "forja.jogo", PASTA = "forja.pasta", SERIAL = "forja.serial", NOME = "forja.nome", BIOS = "forja.bios", ROTA = "forja.rota",
            /** "nível:quando:resolução" do menu Qualidade */ QUALIDADE = "forja.qualidade",
            /** O núcleo guarda sozinho o ponto exato do jogo; e este jogo abre nele */ GUARDAR = "forja.guardar", RETOMAR = "forja.retomar",
            /** O arquivo da capa, para a tela de abertura; sem ele, ela mostra só o nome */ CAPA = "forja.capa",
            /** A pasta do driver de vídeo que o motor abre, "" para o do aparelho, e as variáveis dele, NOME=valor */ DRIVER = "forja.driver", DRIVER_ENV = "forja.driverEnv",
            /** Texture images were put in this game's folder: its replacements go on */ TEXTURAS = "forja.texturas";
    // ---- Super Nintendo, Nintendo 64, Wii U, GameCube, Wii, PSP e PS Vita: JOGO, PASTA, SERIAL (a chave do jogo) e NOME, como no PS2 ----
    public static final String ATIVIDADE_SNES = "app.forja.retro.JogoSnes", ATIVIDADE_N64 = "app.forja.retro.JogoN64", ATIVIDADE_WIIU = "app.forja.wiiu.JogoWiiU", LEITOR_WIIU = ".wiiulib", ATIVIDADE_DOLPHIN = "app.forja.dolphin.JogoDolphin",
            ATIVIDADE_PSP = "app.forja.retro.JogoPsp", ATIVIDADE_VITA = "app.forja.vita.AbreVita",
            /** PS Vita: as atualizações e os extras deste jogo achados na pasta de jogos */ EXTRAS = "forja.extras",
            /** GameCube e Wii: qual dos dois, a pasta do mod com riivolution/, o segundo disco, e o número do disco e da revisão deste */
            CONSOLE = "forja.console", MODS = "forja.mods", DISCO2 = "forja.disco2", DISCO = "forja.disco", REVISAO = "forja.revisao",
            /** Começar do início, sem o ponto de onde parou */ RECOMECA = "forja.recomeca",
            /** Fica no processo da biblioteca: espera PROCESSO acabar e abre ATIVIDADE com os mesmos extras */ REABRE = "app.forja.tela.Reabre", ATIVIDADE = "forja.atividade", PROCESSO = "forja.processo";
}
