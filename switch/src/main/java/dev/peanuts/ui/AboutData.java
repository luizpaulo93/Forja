package dev.peanuts.ui;

/** What About › Licenças lists: the open source Forja is made from, who wrote it, each part's licence and where its notice opens */
final class AboutData {
    private AboutData() {}

    static final String REPO = "https://github.com/luizpaulo93/Forja";
    private static final String AVISOS = REPO + "/blob/main/NOTICE.md";

    /** The authors the licences ask to be named, in one paragraph */
    static final String QUEM = "O Forja é um programa livre, sob a GPL-3.0. O código-fonte dele está no GitHub, na página do Forja.\n\n"
            + "O motor de Switch vem do Peanuts Native, de igawa6 e colaboradores (davdxpx, intermission88, tapionallanaire, g0giberry, rossmessing, zeedif, Alliance-Sky e Sed-El), "
            + "que é uma versão do Banana Native, de moceure, baseado no nxnative, de seedds.\n\n"
            + "O motor de PS2 é o ARMSX2, que vem do PCSX2 e das equipes dos dois projetos.\n\n"
            + "O Super Nintendo é o bsnes, de Near, e o bsnes-hd, de DerKoun. O Nintendo 64 é o Joey64, sobre o Mupen64Plus e o GLideN64. "
            + "O Wii U é o Fractal, de DFD, sobre o Cemu e a versão Android dele, de SSimco. O GameCube e o Wii são o Dolphin, da equipe do Dolphin. O PSP é o PPSSPP, de Henrik Rydgård e colaboradores. O PS Vita é o Vita3K+, de nckstwrt, sobre o Vita3K e a equipe dele.";

    /** Built on: name, what it is, its license, its page */
    static final String[][] BUILT_ON = {
            {"Forja", "O código deste app", "GPL-3.0", REPO},
            {"Motor de Switch", "Peanuts Native, Banana Native e nxnative", "GPL-3.0 e MIT", "https://github.com/igawa6/peanuts-native"},
            {"Motor de PS2", "ARMSX2 e PCSX2", "GPL-3.0", "https://github.com/ARMSX2/ARMSX2"},
            {"Motor de Super Nintendo", "bsnes e bsnes-hd", "GPL-3.0", "https://github.com/bsnes-emu/bsnes"},
            {"Motor de Nintendo 64", "Joey64, Mupen64Plus-Next e GLideN64", "GPL-3.0", "https://github.com/JoeysRetroHandhelds/Joey64"},
            {"Motor de Wii U", "Fractal e Cemu", "MPL-2.0 e GPL-3.0", "https://github.com/dfdx047/Fractal"},
            {"Motor de GameCube e Wii", "Dolphin", "GPL-2.0-or-later", "https://github.com/dolphin-emu/dolphin"},
            {"Motor de PSP", "PPSSPP", "GPL-2.0-or-later", "https://github.com/hrydgard/ppsspp"},
            {"Motor de PS Vita", "Vita3K+ e Vita3K", "GPL-2.0-or-later", "https://github.com/nckstwrt/Vita3K-Plus"},
            {"Todos os avisos", "O texto de cada licença", "Ler", AVISOS},
    };

    /** In the app: name, what it does here, its license, its notice */
    static final String[][] THIRD_PARTY = {
            {"Geração de quadros", "Do Eden e do lsfg-vk", "GPL-3.0-or-later", AVISOS},
            {"BlazePose e TensorFlow Lite", "Acham a sua mão na câmera, nos jogos de movimento", "Apache-2.0", AVISOS},
            {"ZeroFG", "Geração de quadros sem o Lossless.dll", "Apache-2.0", AVISOS},
            {"RADV para Xclipse", "Driver de vídeo, de JimVulkan e do projeto Mesa", "MIT", AVISOS},
            {"Turnip para Adreno", "Driver de vídeo do PS Vita, do projeto Mesa", "MIT", "https://mesa3d.org"},
            {"SDL", "Tela, som e controles do PS Vita", "zlib", "https://www.libsdl.org"},
            {"pnk crates", "Lê e confere os kits de montagem", "GPL-3.0-only", "https://github.com/davdxpx/pnk-crates"},
            {"Kits de montagem", "De davdxpx e colaboradores", "GPL-3.0-only", "https://github.com/davdxpx/peanuts-kits"},
            {"FidelityFX FSR 1", "A ampliação FSR", "MIT", AVISOS},
            {"Pacotes gráficos do Cemu", "Resoluções e correções dos jogos de Wii U", "CC0", "https://github.com/cemu-project/cemu_graphic_packs"},
            {"No-Intro, Redump e libretro", "Os nomes e as capas dos jogos de SNES, N64, PSP e PS Vita", "CC BY-SA 4.0", AVISOS},
            {"GameTDB", "Os nomes e as capas dos jogos de GameCube e Wii", "Dados da comunidade", "https://www.gametdb.com"},
            {"libadrenotools", "Carrega outro driver de vídeo", "BSD-2", AVISOS},
            {"Zstandard", "Descompacta os shaders", "BSD", AVISOS},
            {"Noto Sans", "A letra usada quando falta a do console", "OFL-1.1", AVISOS},
            {"Ryujinx", "Tradução de shaders e os Miis padrão", "MIT", AVISOS},
            {"nx2android", "Algumas correções, adaptadas", "MIT", "https://github.com/shirai91/nx2android"},
            {"vee", "As cores e o rosto dos Miis", "MIT", "https://github.com/j0lol/vee"},
            {"bcdec", "Descompacta as texturas dos Miis", "MIT", "https://github.com/iOrange/bcdec"},
            {"AmiiboAPI", "O nome, o uso e a foto de cada amiibo", "MIT", "https://github.com/N3evin/AmiiboAPI"},
            {"ACNH 60 FPS + SpeedFix", "60 quadros no Animal Crossing, de tmouh. Uso não comercial", "CC BY-NC 4.0", "https://github.com/tmouh/acnh-60fps"},
    };
}
