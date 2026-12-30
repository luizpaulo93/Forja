// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Finds the player's own system files in Forja/Sistema, wherever they lie in it, and says which are usable: the PS2 BIOS by its ROM directory (as PCSX2
 * reads it), prod.keys by its lines, a firmware by its NCA files. Only looks: nothing is moved, changed or downloaded. The key values never leave this class.
 */
public final class Sistema {
    public static final class Bios {
        public final File arquivo; public final String versao, regiao, data;
        Bios(File a, String v, String r, String d) { arquivo = a; versao = v; regiao = r; data = d; }
        public String texto() { return "v" + versao + " " + regiao; }
    }

    public final List<Bios> bios = new ArrayList<>();
    /** Files that look like a BIOS by name or size and are not one the core starts */
    public final List<File> biosRuins = new ArrayList<>();
    public File chaves; public String chavesProblema;
    /** The newest master key revision in the keys, -1 without one: a firmware newer than it cannot be read */
    public int chavesAte = -1;
    public static final class Firmware {
        public final File arquivo; public final int ncas;
        Firmware(File a, int n) { arquivo = a; ncas = n; }
    }
    /** Every firmware found, a folder or a zip, the fullest first: one the keys do not open does not hide another */
    public final List<Firmware> firmwares = new ArrayList<>();
    /** The first of firmwares, null without one */
    public File firmware; public int firmwareArquivos;
    public File dll;
    /** O firmware do PS Vita, um ou mais arquivos .PUP: o principal e o das letras */
    public final List<File> pups = new ArrayList<>();
    /** A zip that holds a BIOS or keys: it has to be unpacked first */
    public final List<File> zips = new ArrayList<>();

    public boolean ps2Pronto() { return !bios.isEmpty(); }
    public boolean switchPronto() { return chaves != null && chavesProblema == null && firmware != null; }

    private static final int FUNDO = 5, NCAS_MIN = 100;

    public static Sistema examinar(File... pastas) {
        Sistema s = new Sistema();
        for (File p : pastas) if (p != null) s.anda(p, 0);
        s.bios.sort((a, b) -> b.versao.compareTo(a.versao));
        Collections.sort(s.biosRuins);
        s.firmwares.sort((a, b) -> b.ncas - a.ncas);
        if (!s.firmwares.isEmpty()) { s.firmware = s.firmwares.get(0).arquivo; s.firmwareArquivos = s.firmwares.get(0).ncas; }
        return s;
    }

    private void anda(File d, int fundo) {
        File[] l = d.listFiles();
        if (l == null) return;
        java.util.Arrays.sort(l);
        int ncas = 0;
        for (File f : l) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (n.endsWith(".nca")) { ncas++; continue; }   // also a folder: some dumps keep an NCA as name.nca/00
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < FUNDO) anda(f, fundo + 1); continue; }
            if (n.endsWith(".pup")) { if (!n.startsWith("ps3") && comeca(f, 'S', 'C') && f.length() > 1 << 20) pups.add(f); continue; }   // o do PS3 tem o mesmo começo
            if (n.endsWith(".zip")) zip(f);
            else if (n.equals("lossless.dll")) { if (dll == null && comeca(f, 'M', 'Z')) dll = f; }
            else if (n.endsWith(".keys") || n.equals("prod.txt") || n.equals("keys.txt")) chaves(f, n);
            else bios(f, n);
        }
        if (ncas >= NCAS_MIN) firmwares.add(new Firmware(d, ncas));
    }

    private void zip(File f) {
        int ncas = 0; boolean outro = false;
        try (ZipFile z = new ZipFile(f)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                String n = x.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".nca") || n.endsWith(".nca/00")) ncas++;
                else if (n.endsWith("prod.keys") || (n.endsWith(".bin") || n.endsWith(".rom0")) && x.getSize() >= 1 << 20 && x.getSize() <= 16 << 20) outro = true;
            }
        } catch (IOException | IllegalArgumentException e) { return; }
        if (ncas >= NCAS_MIN) firmwares.add(new Firmware(f, ncas));
        else if (outro) zips.add(f);
    }

    // ---- PS2 BIOS ----

    private void bios(File f, String n) {
        long t = f.length();
        if (t < 1 << 20 || t > 16 << 20) return;
        int p = n.lastIndexOf('.');
        String e = p < 0 ? "" : n.substring(p + 1);
        if (e.equals("rom1") || e.equals("rom2") || e.equals("erom") || e.equals("nvm") || e.equals("mec") || e.equals("nca") || e.equals("zip")) return;
        Bios b = null;
        try { b = lerBios(f); } catch (IOException x) { /* not readable: not a BIOS */ }
        if (b != null) bios.add(b);
        else if (e.equals("bin") || e.equals("rom") || e.equals("rom0")) biosRuins.add(f);
    }

    /** As PCSX2's LoadBiosVersion: the ROM directory starts at an entry named RESET, and the file ROMVER in it says version, region and date. null: not a PS2 BIOS */
    static Bios lerBios(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] b = new byte[(int) Math.min(r.length(), 512 * 1024 + 64 * 1024)];
            r.readFully(b);
            int i = 0;
            while (i + 16 <= Math.min(b.length, 512 * 1024) && !nome(b, i).equals("RESET")) i += 16;
            if (i + 16 > b.length || !nome(b, i).equals("RESET")) return null;
            long pos = 0;
            for (; i + 16 <= b.length && b[i] != 0; i += 16) {
                long tam = Setores.le32(b, i + 12) & 0xffffffffL;
                if (nome(b, i).equals("ROMVER")) {
                    if (pos + 14 > r.length()) return null;
                    byte[] v = new byte[14];
                    r.seek(pos);
                    r.readFully(v);
                    String t = new String(v, StandardCharsets.ISO_8859_1);
                    if (!t.matches("\\d{4}[A-Z][A-Z]\\d{8}")) return null;
                    return new Bios(f, Integer.parseInt(t.substring(0, 2)) + "." + t.substring(2, 4), regiao(t.charAt(4)),
                            t.substring(12, 14) + "/" + t.substring(10, 12) + "/" + t.substring(6, 10));
                }
                pos += (tam + 15) / 16 * 16;
            }
            return null;
        }
    }

    private static String nome(byte[] b, int i) {
        int n = 0;
        while (n < 10 && b[i + n] != 0) n++;
        return new String(b, i, n, StandardCharsets.ISO_8859_1);
    }

    private static String regiao(char c) {
        switch (c) {
            case 'A': return "EUA";
            case 'E': return "Europa";
            case 'J': return "Japão";
            case 'H': return "Ásia";
            case 'C': return "China";
            case 'T': return "T10K";
            case 'X': return "teste";
            case 'P': return "livre";
            default: return String.valueOf(c);
        }
    }

    // ---- Switch keys ----

    private void chaves(File f, String n) {
        if (n.contains("title") || n.contains("dev.keys")) return;
        boolean cabecalho = false, area = false; int ate = -1, linhas = 0;
        if (f.length() <= 1 << 20) try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.ISO_8859_1))) {
            for (String l; (l = r.readLine()) != null; ) {
                int i = l.indexOf('=');
                if (i < 0) i = l.indexOf(',');
                if (i < 0) continue;
                String k = l.substring(0, i).trim().toLowerCase(Locale.ROOT), v = l.substring(i + 1).trim();
                if (!v.matches("[0-9A-Fa-f]{32,}") || v.matches("0+")) continue;
                linhas++;
                if (k.equals("header_key") && v.length() == 64) cabecalho = true;
                if (k.startsWith("key_area_key_application_") && v.length() == 32) area = true;
                if (k.matches("key_area_key_application_[0-9a-f]{2}")) ate = Math.max(ate, Integer.parseInt(k.substring(25), 16));
                if (k.matches("master_key_[0-9a-f]{2}")) { ate = Math.max(ate, Integer.parseInt(k.substring(11), 16)); area = true; }
            }
        } catch (IOException e) { linhas = 0; }
        String problema = linhas == 0 ? "não tem nenhuma chave que dê para ler" : !cabecalho ? "falta a header_key" : !area ? "faltam as chaves de jogos (key_area_key_application)" : null;
        if (chaves != null && (chavesProblema == null && (problema != null || ate <= chavesAte))) return;   // the best file wins
        chaves = f; chavesProblema = problema; chavesAte = ate;
    }

    /** "do firmware 22" for a key revision: from the 17 on, each firmware's first number brought one. Older or unknown ones by their number */
    public static String daRevisao(int r) { return r >= 0x10 && r <= 0x16 ? "do firmware " + (r + 1) : "da revisão " + r; }

    private static final java.util.regex.Pattern FALTA = java.util.regex.Pattern.compile("(?:key_area_key_[a-z]+|titlekek)_([0-9a-fA-F]{2})\\b");

    /** The key revision that Peanuts' importer says is missing, -1 when its message is about something else */
    public static int revisaoQueFalta(String erro) {
        java.util.regex.Matcher m = erro == null ? null : FALTA.matcher(erro);
        return m != null && m.find() ? Integer.parseInt(m.group(1), 16) : -1;
    }

    /** Why a firmware was refused, in the player's words. ate: the newest revision of the keys, -1 when not known */
    public static String porQueNao(String erro, int ate) {
        if (erro == null || erro.isEmpty()) return "o leitor não disse o motivo.";
        int r = revisaoQueFalta(erro);
        if (r >= 0) return "ele precisa das chaves " + daRevisao(r) + ", e o seu prod.keys " + (ate >= 0 && ate < r ? "só vai até as " + daRevisao(ate) : "não tem essas") + ".\n"
                + "Atualize o prod.keys com o do seu console nessa versão, ou use um firmware da mesma versão das chaves.";
        if (erro.contains("no NCA files")) return "não há nenhum arquivo .nca que dê para ler.";
        if (erro.contains("not found among")) return "as chaves servem, mas faltam nele os arquivos das fontes. A cópia parece incompleta: copie de novo.";
        if (erro.contains("zip:") || erro.contains("truncated") || erro.contains("central directory") || erro.contains("past the end")) return "o .zip está cortado ou estragado. Copie de novo.";
        if (erro.contains("No space left")) return "falta espaço no aparelho.";
        if (erro.contains("wrong header key")) return "o prod.keys não serve para este firmware.";
        int i = erro.lastIndexOf(".nca: ");
        return "o leitor parou com: " + (i >= 0 ? erro.substring(i + 6) : erro.replaceAll("/storage/\\S+/", ""));
    }

    private static boolean comeca(File f, int a, int b) {
        try (FileInputStream in = new FileInputStream(f)) { return in.read() == a && in.read() == b; } catch (IOException e) { return false; }
    }
}
