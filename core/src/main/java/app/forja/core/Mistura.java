// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.EnumSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

import app.forja.core.Pastas.Console;

/**
 * Uma pasta com jogos de todos os consoles juntos (Forja/Jogos, ou uma pasta que a pessoa acrescentou). Cada leitor só pode tomar por seu o que o conteúdo diz que é
 * dele, e não entra na pasta que é um jogo ou um mod inteiro de outro console.
 */
public final class Mistura {
    private Mistura() {}

    /** De que consoles é uma pasta que vale como uma coisa só; vazio: é uma pasta comum, e dentro dela pode haver de tudo */
    public static Set<Console> dona(File d) {
        String n = d.getName();
        if (new File(d, "code").isDirectory() && new File(d, "content").isDirectory() || new File(d, "meta/meta.xml").isFile() || new File(d, "title.tmd").isFile() || new File(d, "rules.txt").isFile()) return EnumSet.of(Console.WIIU);
        if (new File(d, "riivolution").isDirectory()) return EnumSet.of(Console.GAMECUBE, Console.WII);
        if (n.endsWith("-work") || n.toLowerCase(Locale.ROOT).endsWith(".nup") || new File(d, "exefs").isDirectory() || new File(d, "romfs").isDirectory() || new File(d, "atmosphere").isDirectory() || new File(d, "base/exefs").isDirectory()
                || n.equalsIgnoreCase("atmosphere")) return EnumSet.of(Console.SWITCH);
        return EnumSet.noneOf(Console.class);
    }

    /** O leitor de jogos de um console pode procurar dentro desta pasta. As de um mod não têm jogo de ninguém */
    public static boolean entra(Console c, File d) {
        Set<Console> s = dona(d);
        return s.isEmpty() || s.contains(c) && c != Console.GAMECUBE && c != Console.WII;
    }

    /** Um programa caseiro não diz de que console é. O de Wii liga o segundo conjunto de registradores do processador (mtspr HID4), que o do GameCube não tem */
    static Console programa(RandomAccessFile r) throws IOException {
        byte[] b = new byte[(int) Math.min(r.length(), 1 << 20)];
        r.seek(0);
        r.readFully(b);
        for (int i = 0; i + 3 < b.length; i += 4) {
            int v = (b[i] & 0xff) << 24 | (b[i + 1] & 0xff) << 16 | (b[i + 2] & 0xff) << 8 | b[i + 3] & 0xff;
            if ((v & 0xfc1fffff) == 0x7c13fba6) return Console.WII;
        }
        return Console.GAMECUBE;
    }

    private static byte[] comeco(File f, int n) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) { byte[] b = new byte[(int) Math.min(n, r.length())]; r.readFully(b); return b; } catch (IOException e) { return new byte[0]; }
    }

    /** Um ISO de Wii U começa pelo código do produto */
    public static boolean discoWiiU(File f) { byte[] b = comeco(f, 4); return b.length == 4 && b[0] == 'W' && b[1] == 'U' && b[2] == 'P' && b[3] == '-'; }

    /** Um programa de PS2, e não um de GameCube, de Wii ou de um celular */
    public static boolean programaPs2(File f) { byte[] b = comeco(f, 20); return b.length == 20 && b[0] == 0x7F && b[1] == 'E' && b[2] == 'L' && b[3] == 'F' && b[4] == 1 && b[5] == 1 && b[18] == 8 && b[19] == 0; }

    /** Um disco que é de outro console, com certeza: não vale perguntar ao leitor de PS2 */
    public static boolean discoDeOutro(File f) {
        if (discoWiiU(f) || psp(f)) return true;
        try { return DiscoNintendo.ler(f, Console.WII) != null; } catch (IOException | RuntimeException e) { return false; }
    }

    public static boolean psp(File f) {
        if (!SyncPs2.ext(f.getName()).matches("iso|cso")) return false;
        try (Setores s = Setores.abrir(f)) { return DiscoPs2.achar(s, "PSP_GAME/PARAM.SFO") != null; } catch (IOException | RuntimeException e) { return false; }
    }

    /** O que é da pasta Sistema e foi parar nos jogos: a frase que diz isso, ou null */
    public static String sistema(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT), fim = ". Ponha em Forja/Sistema";
        if (f.isDirectory()) { String[] l = f.list(); int k = 0; if (l != null) for (String x : l) if (x.endsWith(".nca")) k++; return k >= 20 ? "é o firmware do Switch" + fim : null; }
        if (n.endsWith(".keys") || n.equals("prod.txt")) return "são as chaves do Switch" + fim;
        if (n.equals("keys.txt")) return "são as chaves dos discos de Wii U" + fim;
        if (n.equals("lossless.dll")) return "é o arquivo da geração de quadros. Ponha em Forja/Sistema";
        if (n.matches(".*\\.(bin|rom0?)") && f.length() >= 1 << 20 && f.length() <= 16 << 20) try { if (Sistema.lerBios(f) != null) return "é a BIOS do PS2" + fim; } catch (IOException e) { /* não é */ }
        if (n.endsWith(".zip")) try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
            int k = 0;
            for (java.util.Enumeration<? extends java.util.zip.ZipEntry> e = z.entries(); e.hasMoreElements(); ) { String x = e.nextElement().getName().toLowerCase(Locale.ROOT); if (x.endsWith(".nca") || x.endsWith(".nca/00")) k++; else if (x.endsWith("prod.keys")) return "tem as chaves do Switch" + fim; }
            if (k >= 20) return "é o firmware do Switch" + fim;
        } catch (IOException | RuntimeException e) { /* outro o dirá */ }
        return null;
    }

    private static final Object[][] NOMES = {
            {Console.WIIU, "wiiu|wii[ ._-]?u"}, {Console.WII, "wii"}, {Console.GAMECUBE, "gamecube|game[ ._-]?cube|gcn?|ngc"}, {Console.SNES, "snes|sfc|super[ ._-]?nintendo|super[ ._-]?nes|super[ ._-]?famicom"},
            {Console.N64, "n64|nintendo[ ._-]?64"}, {Console.PS2, "ps2|playstation[ ._-]?2"}, {Console.SWITCH, "switch|nsw|nx"}};

    /** Os consoles de que um nome fala: "Resident Evil 4 (PS2) PT-BR" */
    static Set<Console> ditos(String s) {
        String t = s.toLowerCase(Locale.ROOT);
        Set<Console> r = EnumSet.noneOf(Console.class);
        for (Object[] x : NOMES) {
            String limpo = t.replaceAll("(?<![a-z0-9])(" + x[1] + ")(?![a-z0-9])", "\0");
            if (!limpo.equals(t)) { r.add((Console) x[0]); t = limpo; }   // "wii u" não fala também do Wii
        }
        return r;
    }

    static String semConsoles(String s) { String t = s.toLowerCase(Locale.ROOT); for (Object[] x : NOMES) t = t.replaceAll("(?<![a-z0-9])(" + x[1] + ")(?![a-z0-9])", " "); return t; }

    /** As pastas que servem a todos os consoles: Forja/Jogos e as que a pessoa acrescentou, sem as repetidas */
    public static List<File> juntas(List<File> a, List<File> b) { List<File> l = new ArrayList<>(a); for (File f : b) if (!l.contains(f)) l.add(f); return l; }
}
