// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What identifies a PS2 disc: its serial (SYSTEM.CNF's boot program) and the CRC the emulator names patch files by (the boot program's 32-bit words XORed) */
public final class DiscoPs2 {
    public final String serial;   // "SCUS-97481"
    public final String crc;      // "2F123FD8", null when it was not asked for
    public final boolean ps1;

    private DiscoPs2(String serial, String crc, boolean ps1) { this.serial = serial; this.crc = crc; this.ps1 = ps1; }

    private static final Pattern BOOT = Pattern.compile("(?im)^\\s*BOOT(2?)\\s*=\\s*cdrom0?:\\\\*([^;\\s]+)");
    private static final Pattern NOME = Pattern.compile("([A-Z]{4})[_-]?(\\d{3})[._]?(\\d{2})(?!\\d)");

    public static DiscoPs2 ler(File f, boolean comCrc) throws IOException {
        try (Setores s = Setores.abrir(f)) {
            byte[] cnf = arquivo(s, "SYSTEM.CNF", 64 * 1024);
            if (cnf == null) throw new IOException("sem SYSTEM.CNF: " + f.getName());
            Matcher m = BOOT.matcher(new String(cnf, StandardCharsets.ISO_8859_1));
            String boot = null; boolean ps2 = false;
            while (m.find()) if (boot == null || !m.group(1).isEmpty()) { boot = m.group(2); ps2 = !m.group(1).isEmpty(); }
            if (boot == null) throw new IOException("SYSTEM.CNF sem BOOT: " + f.getName());
            String elf = boot.substring(Math.max(boot.lastIndexOf('\\'), boot.lastIndexOf('/')) + 1);
            return new DiscoPs2(serial(elf), comCrc && ps2 ? crc(s, boot) : null, !ps2);
        }
    }

    /** "SLUS_209.73", "slus-20973" or "Jogo [SLUS-20973]" to SLUS-20973; null when the text has none */
    public static String serial(String nome) {
        Matcher m = NOME.matcher(nome.toUpperCase(Locale.ROOT));
        return m.find() ? m.group(1) + "-" + m.group(2) + m.group(3) : null;
    }

    private static String crc(Setores s, String boot) throws IOException {
        long[] e = achar(s, boot.replace('\\', '/').replaceAll("^/+", ""));
        if (e == null || e[1] <= 0 || e[1] > 64L << 20) return null;
        byte[] b = new byte[Setores.TAM];
        int x = 0;
        long palavras = e[1] / 4;
        for (long lba = e[0]; palavras > 0; lba++) {
            s.ler(lba, b, 0);
            for (int i = 0; i < Setores.TAM && palavras > 0; i += 4, palavras--) x ^= Setores.le32(b, i);
        }
        return String.format(Locale.ROOT, "%08X", x);
    }

    static byte[] arquivo(Setores s, String nome, int max) throws IOException {
        long[] e = achar(s, nome);
        if (e == null) return null;
        int n = (int) Math.min(e[1], max);
        byte[] out = new byte[(n + Setores.TAM - 1) / Setores.TAM * Setores.TAM];
        for (int i = 0; i * Setores.TAM < n; i++) s.ler(e[0] + i, out, i * Setores.TAM);
        return java.util.Arrays.copyOf(out, n);
    }

    /** {first sector, size} of a file by its path, through the ISO 9660 directories */
    static long[] achar(Setores s, String caminho) throws IOException {
        byte[] b = new byte[Setores.TAM];
        s.ler(16, b, 0);
        if (b[1] != 'C' || b[2] != 'D') return null;
        long[] dir = {Setores.le32(b, 156 + 2) & 0xffffffffL, Setores.le32(b, 156 + 10) & 0xffffffffL};
        String[] partes = caminho.split("/");
        for (int p = 0; p < partes.length; p++) {
            long[] hit = null;
            for (long k = 0; k * Setores.TAM < Math.min(dir[1], 4L << 20) && hit == null; k++) {
                s.ler(dir[0] + k, b, 0);
                for (int o = 0; o < Setores.TAM && b[o] != 0; o += b[o] & 0xff) {
                    int len = b[o] & 0xff, n = len > 33 ? b[o + 32] & 0xff : 0;
                    if (len < 34 || o + len > Setores.TAM || 33 + n > len) break;
                    String nome = new String(b, o + 33, n, StandardCharsets.ISO_8859_1);
                    int v = nome.indexOf(';');
                    if (v >= 0) nome = nome.substring(0, v);
                    if (nome.endsWith(".")) nome = nome.substring(0, nome.length() - 1);
                    boolean ehPasta = (b[o + 25] & 2) != 0;
                    if (nome.equalsIgnoreCase(partes[p].replaceAll(";.*", "")) && ehPasta == (p < partes.length - 1)) {
                        hit = new long[] {Setores.le32(b, o + 2) & 0xffffffffL, Setores.le32(b, o + 10) & 0xffffffffL};
                        break;
                    }
                }
            }
            if (hit == null) return null;
            dir = hit;
        }
        return dir;
    }
}
