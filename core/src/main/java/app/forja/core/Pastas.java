// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The folder tree the app keeps on the phone's shared storage, made on the first start and extended by one folder per game as each game is found.
 * Plain Java (no android.*), so the JVM tests drive it on a temporary folder.
 *
 * <pre>
 * Forja/
 *   Jogos/                        the games of every console and everything of theirs, together: the app tells which file is of which game (Mistura, Separador)
 *   Saves/                        every save of every game, a folder each (Historico)
 *   Adicionar funções/            um ZIP que liga uma função a mais, com a assinatura do app (Funcao)
 *   Sistema/                      one place for the player's own PS2 BIOS, prod.keys, firmware and Lossless.dll: the app finds and checks them (Sistema)
 *     LEIA-ME.txt
 *     Dados do app/               what is the app's own, a folder for each console:
 *       PS2/Dados                 the core's own folder (cards, states, textures)
 *       PS2/Por jogo/&lt;name [SLUS-12345]&gt;/{Saves,Mods,Texturas,Traducoes,Dublagem}
 *       Super Nintendo, Nintendo 64, Wii U, GameCube, Wii: o mesmo Por jogo
 *       Switch/Jogos              where the built games are. The other consoles' own Jogos, made until 0.1.8, still work and are not made anymore
 *       Switch/Por jogo/&lt;name [0100...]&gt;/{Updates,DLC,Saves,Mods,Traducoes,Dublagem}
 * </pre>
 * Até o 0.1.9 a pasta de cada console ficava direto em Forja: Arrumacao a leva para dentro de Sistema, e enquanto não leva o app a usa onde ela está.
 * The key in brackets is what ties a folder to its game: the player may rename the rest. Nothing here ever deletes or renames a folder.
 */
public final class Pastas {
    public static final String RAIZ = "Forja", POR_JOGO = "Por jogo", JOGOS = "Jogos", SISTEMA = "Sistema", /** Dentro de Sistema: o que é do próprio app */ APP = "Dados do app", DADOS = "Dados", DLL = "DLL", SAVES = "Saves", FUNCOES = "Adicionar funções", MODS = "Mods", TEXTURAS = "Texturas", TRADUCOES = "Traducoes", DUBLAGEM = "Dublagem",
            UPDATES = "Updates", DLC = "DLC";

    public enum Console {
        PS2("PS2", new String[] {SAVES, MODS, TEXTURAS, TRADUCOES, DUBLAGEM}),
        SWITCH("Switch", new String[] {UPDATES, DLC, SAVES, MODS, TRADUCOES, DUBLAGEM}),
        SNES("Super Nintendo", new String[] {SAVES, MODS, TRADUCOES, DUBLAGEM}),
        N64("Nintendo 64", new String[] {SAVES, MODS, TEXTURAS, TRADUCOES, DUBLAGEM}),
        WIIU("Wii U", new String[] {UPDATES, DLC, SAVES, MODS, TRADUCOES, DUBLAGEM}),
        GAMECUBE("GameCube", new String[] {SAVES, MODS, TEXTURAS, TRADUCOES, DUBLAGEM}),
        /** Wii/Dados e a memoria dos dois, do Wii e do GameCube */
        WII("Wii", new String[] {SAVES, MODS, TEXTURAS, TRADUCOES, DUBLAGEM});

        public final String pasta;
        private final String[] partes;
        Console(String pasta, String[] partes) { this.pasta = pasta; this.partes = partes; }
        public String[] partes() { return partes.clone(); }
    }

    private static final Pattern CHAVE = Pattern.compile("\\[([A-Za-z0-9 ._-]{3,40})\\]\\s*$");
    private static final int NOME_MAX = 80;

    public final File raiz;

    public Pastas(File armazenamento) { this.raiz = new File(armazenamento, RAIZ); }
    private Pastas(File raiz, boolean inteira) { this.raiz = raiz; }
    /** A do app: no aparelho, ou onde a pessoa escolheu */
    public static Pastas daqui() { return new Pastas(Lugar.raiz(), true); }

    /** Uma pasta Forja que não é a de agora: o outro lado de uma troca de lugar */
    public static Pastas em(File raiz) { return new Pastas(raiz, true); }

    /** O que é do próprio app, fora da vista de quem abre a pasta Forja */
    public File app() { return new File(sistema(), APP); }
    /** A pasta de um console. Onde ela ainda está direto em Forja, de até o 0.1.9, é essa que vale */
    public File console(Console c) { File n = new File(app(), c.pasta), v = antiga(c); return !n.isDirectory() && v.isDirectory() ? v : n; }
    public File antiga(Console c) { return new File(raiz, c.pasta); }
    public File porJogo(Console c) { return new File(console(c), POR_JOGO); }
    public File jogos(Console c) { return new File(console(c), JOGOS); }
    /** Uma pasta para os jogos de todos os consoles e tudo deles: atualizações, DLC, patches, traduções, dublagens, mods e texturas. O app descobre de que é cada arquivo */
    public File tudo() { return new File(raiz, JOGOS); }
    public File saves() { return new File(raiz, SAVES); }
    /** Um ZIP posto aqui liga uma função a mais (Funcao) */
    public File funcoes() { return new File(raiz, FUNCOES); }
    /** BIOS, keys and firmware of both consoles, dropped here once */
    public File sistema() { return new File(raiz, SISTEMA); }
    public File dadosPs2() { return new File(console(Console.PS2), DADOS); }

    /** The fixed part of the tree. Returns what could not be made (empty: everything is there) */
    public List<File> criarBase() {
        List<File> faltou = new ArrayList<>();
        List<File> novos = new ArrayList<>();
        for (Console c : new Console[] {Console.SNES, Console.N64, Console.WIIU, Console.GAMECUBE, Console.WII}) novos.add(porJogo(c));
        for (File d : novos) if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) faltou.add(d);
        // as pastas Jogos de cada console são de até o 0.1.8: quem as tem continua com elas. A do Switch é também onde os jogos montados ficam
        for (File d : new File[] {raiz, sistema(), tudo(), saves(), funcoes(), app(), dadosPs2(), porJogo(Console.PS2), jogos(Console.SWITCH),
                porJogo(Console.SWITCH)}) if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) faltou.add(d);
        if (faltou.isEmpty()) {
            File leia = new File(sistema(), "LEIA-ME.txt");
            // o texto é do app: o de uma versão anterior dele dá lugar ao de agora, também o que ficava direto em Forja
            for (File f : new File[] {leia, new File(raiz, "LEIA-ME.txt")})
                try { if (f.isFile() && f.length() < 1 << 16) { String t = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); if ((f != leia || !t.equals(LEIAME)) && t.startsWith("FORJA: onde colocar cada coisa") && t.endsWith(LEIAME.substring(LEIAME.indexOf("O app nao traz jogos")))) Files.delete(f.toPath()); } } catch (IOException e) { /* fica o antigo */ }
            escrever(leia, LEIAME);
            escrever(new File(saves(), ".nomedia"), "");
            escrever(new File(app(), ".nomedia"), "");
            escrever(new File(tudo(), ".nomedia"), "");
            // the emulator's own files (textures, covers, screenshots of its interface) stay out of the phone's gallery
            escrever(new File(dadosPs2(), ".nomedia"), "");
            for (Console c : Console.values()) escrever(new File(porJogo(c), ".nomedia"), "");
        }
        return faltou;
    }

    private static void escrever(File f, String texto) {
        if (f.isFile()) return;
        try { Files.write(f.toPath(), texto.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* the tree works without it */ }
    }

    /** The folder of a game, whatever it was renamed to: the one whose name ends in [chave]; null when it was not made yet */
    public File achar(Console c, String chave) {
        if (chave == null || chave.isEmpty()) return null;
        File[] l = porJogo(c).listFiles(File::isDirectory);
        if (l != null) for (File d : l) if (chave.equalsIgnoreCase(chaveDe(d.getName()))) return d;
        return null;
    }

    /** The game's folder with its parts, made when missing. A folder that is there keeps its name and its files */
    public File criarJogo(Console c, String nome, String chave) throws IOException {
        if (chave == null || !chave.matches("[A-Za-z0-9 ._-]{3,40}")) throw new IOException("jogo sem codigo valido: " + chave);
        File d = achar(c, chave);
        if (d == null) d = new File(porJogo(c), nomePasta(nome, chave));
        for (String p : c.partes) {
            File s = new File(d, p);
            if (!s.isDirectory() && !s.mkdirs() && !s.isDirectory()) throw new IOException("nao consegui criar " + s);
        }
        return d;
    }

    public File parte(Console c, String chave, String parte) {
        File d = achar(c, chave);
        return d == null ? null : new File(d, parte);
    }

    /** The key a folder's name ends in, or null */
    public static String chaveDe(String nomePasta) {
        Matcher m = CHAVE.matcher(nomePasta);
        return m.find() ? m.group(1) : null;
    }

    /** "God of War II [SCUS-97481]": what shared storage and Windows (over USB) both accept */
    static String nomePasta(String nome, String chave) {
        String n = nome == null ? "" : nome.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\[\\]]", " ").replaceAll("\\s+", " ").trim();
        while (n.startsWith(".")) n = n.substring(1).trim();
        if (n.length() > NOME_MAX) n = n.substring(0, Character.isHighSurrogate(n.charAt(NOME_MAX - 1)) ? NOME_MAX - 1 : NOME_MAX).trim();
        return (n.isEmpty() ? "Jogo" : n) + " [" + chave.toUpperCase(Locale.ROOT) + "]";
    }

    static final String LEIAME = "FORJA: onde colocar cada coisa\n\n"
            + "Sao quatro pastas:\n\n"
            + "Sistema ... a BIOS do seu PS2 (.bin), o prod.keys e o firmware do seu Switch (pasta ou .zip).\n"
            + "            Pode soltar tudo junto: o app acha cada um, confere e mostra o que falta.\n"
            + "            Wii U em WUD ou WUX: a chave do disco, tirada do seu console, vai num keys.txt aqui.\n"
            + "            O seu Lossless.dll, se quiser usar geracao de quadros LSFG, tambem\n"
            + "Jogos ..... os jogos de todos os consoles e tudo deles, junto: atualizacao, DLC, patch, traducao,\n"
            + "            legenda, dublagem, mod e textura. O app descobre o console e o jogo de cada arquivo.\n"
            + "            Quando nao da para ter certeza, ele pergunta na tela inicial\n"
            + "Saves ..... os saves de todos os jogos, uma pasta para cada um, com data e hora no nome de cada save.\n"
            + "            Copie esta pasta para dentro da pasta Forja de outro aparelho e abra o app la\n"
            + "Adicionar funções ... so para o emulador.zip, que liga o emulador de reserva do Switch. Nao precisa dela\n"
            + "            para jogar\n\n"
            + "Formatos em Jogos:\n"
            + "PS2 ............ ISO, BIN/CUE, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, ELF e M3U\n"
            + "Switch ......... NSP, NSZ, XCI, XCZ, NUP ou pasta do jogo\n"
            + "Super Nintendo . SFC, SMC, FIG, SWC, soltos ou em ZIP, 7Z e GZ\n"
            + "Nintendo 64 .... Z64, N64, V64, soltos ou em ZIP, 7Z e GZ\n"
            + "Wii U .......... WUA, WUX, WUD, WUHB, RPX ou pasta com code, content e meta\n"
            + "GameCube ....... ISO, GCM, RVZ, GCZ, CISO, TGC e WIA\n"
            + "Wii ............ RVZ, ISO, WBFS, GCZ, CISO, WIA e WAD\n\n"
            + "Em Sistema, \"Dados do app\" e do proprio app: a memoria de cada console, os jogos de Switch montados e, ja\n"
            + "separado, o que e de cada jogo. Nao precisa mexer nela, e nao a apague.\n\n"
            + "O app nao traz jogos, BIOS, chaves nem firmware. Use so o que voce tirou dos seus aparelhos.\n";
}
