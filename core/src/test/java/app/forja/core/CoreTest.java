// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class CoreTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private final Random rnd = new Random(7);

    private static void le(byte[] b, int o, int v) { for (int i = 0; i < 4; i++) b[o + i] = (byte) (v >> 8 * i); }
    private File grava(String n, byte[] b) throws IOException { File f = tmp.newFile(n); Files.write(f.toPath(), b); return f; }

    /** A small ISO 9660 image with SYSTEM.CNF and a boot program */
    private byte[] iso(String boot, byte[] elf) {
        byte[] d = new byte[(32 + elf.length / 2048 + 1) * 2048];
        int p = 16 * 2048;
        d[p] = 1; System.arraycopy("CD001".getBytes(), 0, d, p + 1, 5);
        le(d, p + 156 + 2, 20); le(d, p + 156 + 10, 2048);
        byte[] cnf = ("BOOT2 = cdrom0:\\" + boot + ";1\r\nVER = 1.00\r\n").getBytes();
        int o = 20 * 2048;
        o = entrada(d, o, "\0", 20, 2048, true); o = entrada(d, o, "\1", 20, 2048, true);
        o = entrada(d, o, "SYSTEM.CNF;1", 24, cnf.length, false); entrada(d, o, boot + ";1", 30, elf.length, false);
        System.arraycopy(cnf, 0, d, 24 * 2048, cnf.length); System.arraycopy(elf, 0, d, 30 * 2048, elf.length);
        return d;
    }
    private int entrada(byte[] d, int o, String n, int lba, int tam, boolean dir) {
        int len = 33 + n.length() + (n.length() % 2 == 0 ? 1 : 0);
        d[o] = (byte) len; le(d, o + 2, lba); le(d, o + 10, tam); d[o + 25] = (byte) (dir ? 2 : 0); d[o + 32] = (byte) n.length();
        System.arraycopy(n.getBytes(StandardCharsets.ISO_8859_1), 0, d, o + 33, n.length());
        return o + len;
    }
    private byte[] elf() { byte[] e = new byte[5003]; rnd.nextBytes(e); return e; }
    private String crc(byte[] e) { int x = 0; for (int i = 0; i + 4 <= e.length; i += 4) x ^= Setores.le32(e, i); return String.format("%08X", x); }

    @Test public void discoEmTodosOsFormatos() throws Exception {
        byte[] e = elf(), d = iso("SCUS_974.81", e);
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("a.iso", d);
        for (int[] s : new int[][] {{2352, 24}, {2352, 16}, {2448, 24}}) {
            byte[] b = new byte[d.length / 2048 * s[0]];
            for (int i = 0; i < d.length / 2048; i++) System.arraycopy(d, i * 2048, b, i * s[0] + s[1], 2048);
            m.put("a" + s[0] + "_" + s[1] + ".bin", b);
        }
        ByteArrayOutputStream g = new ByteArrayOutputStream(); try (GZIPOutputStream z = new GZIPOutputStream(g)) { z.write(d); } m.put("a.iso.gz", g.toByteArray());
        m.put("a.cso", cso(d)); m.put("a.zso", zso(d));
        for (Map.Entry<String, byte[]> x : m.entrySet()) {
            DiscoPs2 r = DiscoPs2.ler(grava(x.getKey(), x.getValue()), true);
            assertEquals(x.getKey(), "SCUS-97481", r.serial); assertEquals(x.getKey(), crc(e), r.crc); assertFalse(r.ps1);
        }
        try { DiscoPs2.ler(grava("lixo.iso", new byte[100000]), false); fail(); } catch (IOException ok) { }
        assertEquals("SLUS-20973", DiscoPs2.serial("God of War [SLUS-20973].chd")); assertNull(DiscoPs2.serial("Jogo qualquer.chd"));
    }
    private byte[] cso(byte[] d) throws IOException {
        int n = d.length / 2048; byte[] h = new byte[24 + 4 * (n + 1)]; System.arraycopy("CISO".getBytes(), 0, h, 0, 4); le(h, 4, 24); le(h, 8, d.length); le(h, 16, 2048); h[20] = 1;
        ByteArrayOutputStream o = new ByteArrayOutputStream(); int at = h.length;
        for (int i = 0; i < n; i++) {
            Deflater f = new Deflater(9, true); f.setInput(d, i * 2048, 2048); f.finish(); byte[] c = new byte[4096]; int k = f.deflate(c);
            boolean cru = k >= 2048; le(h, 24 + 4 * i, at | (cru ? 0x80000000 : 0)); if (cru) o.write(d, i * 2048, 2048); else o.write(c, 0, k); at += cru ? 2048 : k;
        }
        le(h, 24 + 4 * n, at); ByteArrayOutputStream r = new ByteArrayOutputStream(); r.write(h); o.writeTo(r); return r.toByteArray();
    }
    /** LZ4 blocks: a run is a one-byte match, the rest literals */
    private byte[] zso(byte[] d) throws IOException {
        int n = d.length / 2048; byte[] h = new byte[24 + 4 * (n + 1)]; System.arraycopy("ZISO".getBytes(), 0, h, 0, 4); le(h, 4, 24); le(h, 8, d.length); le(h, 16, 2048); h[20] = 1;
        ByteArrayOutputStream o = new ByteArrayOutputStream(); int at = h.length;
        for (int i = 0; i < n; i++) {
            ByteArrayOutputStream c = new ByteArrayOutputStream(); boolean igual = true;
            for (int k = 1; k < 2048; k++) igual &= d[i * 2048 + k] == d[i * 2048];
            if (igual) { c.write(0x1f); c.write(d[i * 2048]); c.write(1); c.write(0); int r = 2047 - 5 - 4 - 15; while (r >= 255) { c.write(255); r -= 255; } c.write(r); c.write(0x50); for (int k = 0; k < 5; k++) c.write(d[i * 2048]); }
            else { c.write(0xf0); int r = 2048 - 15; while (r >= 255) { c.write(255); r -= 255; } c.write(r); c.write(d, i * 2048, 2048); }
            le(h, 24 + 4 * i, at); c.writeTo(o); at += c.size();
        }
        le(h, 24 + 4 * n, at); ByteArrayOutputStream r = new ByteArrayOutputStream(); r.write(h); o.writeTo(r); return r.toByteArray();
    }

    @Test public void pastas() throws Exception {
        Pastas p = new Pastas(tmp.getRoot());
        assertTrue(p.criarBase().isEmpty()); assertTrue(p.criarBase().isEmpty());
        assertTrue(new File(p.raiz, "LEIA-ME.txt").isFile());
        File g = p.criarJogo(Pastas.Console.PS2, "Fate/unlimited: codes? [x]", "SLPM-55108");
        assertEquals("Fate unlimited codes x [SLPM-55108]", g.getName());
        for (String s : Pastas.Console.PS2.partes()) assertTrue(new File(g, s).isDirectory());
        File novo = new File(g.getParentFile(), "Fate [slpm-55108]"); assertTrue(g.renameTo(novo));
        assertEquals(novo, p.criarJogo(Pastas.Console.PS2, "Outro nome", "SLPM-55108"));
        assertNotNull(p.parte(Pastas.Console.PS2, "SLPM-55108", Pastas.SAVES));
        try { p.criarJogo(Pastas.Console.PS2, "x", "../fora"); fail(); } catch (IOException ok) { }
        assertTrue(new File(p.criarJogo(Pastas.Console.SWITCH, "", "0100000000010000"), "DLC").isDirectory());
    }

    @Test public void saves() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); p.criarBase();
        File g = p.criarJogo(Pastas.Console.PS2, "GoW", "SCUS-97481"), s = p.dadosPs2(), c = new File(s, "memcards/SCUS-97481.ps2");
        c.getParentFile().mkdirs(); Files.write(c.toPath(), new byte[] {1}); c.setLastModified(1_000_000_000_000L);
        File st = new File(s, "sstates/SCUS-97481 (2F123FD8).00.p2s"), outro = new File(s, "sstates/SLUS-20973 (2F123FD8).00.p2s");
        st.getParentFile().mkdirs(); Files.write(st.toPath(), new byte[] {5}); Files.write(outro.toPath(), new byte[] {6});
        assertEquals(2, SyncPs2.sair(g, s, "SCUS-97481").size());
        File meu = new File(g, "Saves/" + SyncPs2.CARTAO);
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(meu.toPath()));
        assertEquals(0, SyncPs2.entrar(g, s, "SCUS-97481").size());
        Files.write(meu.toPath(), new byte[] {2}); meu.setLastModified(1_000_000_100_000L);
        assertEquals(1, SyncPs2.entrar(g, s, "SCUS-97481").size());
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(c.toPath()));
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(new File(c.getPath() + SyncPs2.ANTES).toPath()));
        assertEquals(0, SyncPs2.sair(g, s, "SCUS-97481").size());
        Files.write(meu.toPath(), new byte[0]); meu.setLastModified(1_900_000_000_000L);   // an emptied file never replaces a save
        assertEquals(0, SyncPs2.entrar(g, s, "SCUS-97481").size());
    }

    @Test public void modsETexturas() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); p.criarBase();
        File g = p.criarJogo(Pastas.Console.PS2, "GoW", "SCUS-97481"), s = p.dadosPs2();
        File m = new File(g, "Mods/2F123FD8 60 fps.pnach"); Files.write(m.toPath(), "[60 FPS]\npatch=1,EE,0,word,0\n".getBytes());
        Files.write(new File(g, "Traducoes/wide.pnach").toPath(), "[Widescreen 16:9]\n".getBytes());
        File meuOutro = new File(s, "cheats/SCUS-97481_2F123FD8 meu.pnach"); meuOutro.getParentFile().mkdirs(); Files.write(meuOutro.toPath(), new byte[] {1});
        List<SyncPs2.Pnach> l = SyncPs2.pnach(g, s, "SCUS-97481", "2f123fd8");
        assertEquals("SCUS-97481_2F123FD8 forja mods 60 fps.pnach", l.get(0).destino.getName()); assertTrue(l.get(0).trapaca);
        assertEquals(new File(s, "patches"), l.get(1).destino.getParentFile());
        assertTrue(m.delete()); assertEquals(1, SyncPs2.pnach(g, s, "SCUS-97481", "2F123FD8").size());
        assertFalse(l.get(0).destino.exists()); assertTrue(meuOutro.exists());
        File t = new File(g, "Texturas/Pack HD/SCUS-97481/replacements/hud"); t.mkdirs(); Files.write(new File(t, "a.dds").toPath(), new byte[] {1});
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(new File(g, "Texturas/b.zip")))) { z.putNextEntry(new ZipEntry("x/replacements/../../../../fora.png")); z.write(1); z.putNextEntry(new ZipEntry("leia.txt")); z.write(1); }
        Files.write(new File(g, "Traducoes/menu.png").toPath(), new byte[] {3});
        assertEquals(3, SyncPs2.texturas(g, s, "SCUS-97481", null));
        File r = SyncPs2.texturas(s, "SCUS-97481");
        assertTrue(new File(r, "hud/a.dds").isFile()); assertTrue(new File(r, "fora.png").isFile()); assertTrue(new File(r, "menu.png").isFile());
        assertEquals(0, new File(g, "Texturas").list().length); assertEquals(0, SyncPs2.texturas(g, s, "SCUS-97481", null));
    }

    @Test public void titulos() throws Exception {
        String y = "# c\nALCH-1:\n  name: \"片神\"\n  name-en: \"Kata: \\\"A\\\"\"\n  gsHWFixes:\n    name: \"nao\"\nSLUS-20973:\n  name: 'It''s'\nX-1:\n  name: outro\n";
        assertEquals(Map.of("ALCH-1", "Kata: \"A\"", "SLUS-20973", "It's"), TitulosPs2.ler(new StringReader(y), Set.of("ALCH-1", "SLUS-20973")));
        File db = new File(System.getProperty("gameindex", "/nao"));
        if (db.isFile()) assertEquals("God of War II", TitulosPs2.ler(new FileReader(db), Set.of("SCUS-97481")).get("SCUS-97481"));
    }

    @Test public void sistema() throws Exception {
        File d = tmp.newFolder("sis"), fw = new File(d, "x/Firmware 19"), bios = new File(d, "scph.bin"), ruim = new File(d, "nada.bin");
        assertTrue(fw.mkdirs());
        for (int i = 0; i < 120; i++) Files.write(new File(fw, i + ".nca").toPath(), new byte[1]);
        byte[] b = new byte[4 << 20];
        int o = 0x2700; String[] n = {"RESET", "ROMDIR", "EXTINFO", "ROMVER"}; int[] t = {o, 0x50, 0x25, 14};
        for (int i = 0; i < 4; i++) {
            System.arraycopy(n[i].getBytes("US-ASCII"), 0, b, o + i * 16, n[i].length());
            for (int k = 0; k < 4; k++) b[o + i * 16 + 12 + k] = (byte) (t[i] >> 8 * k);
        }
        System.arraycopy("0230EC20080220".getBytes("US-ASCII"), 0, b, o + 0x50 + 0x30, 14);
        Files.write(bios.toPath(), b); Files.write(ruim.toPath(), new byte[4 << 20]);
        StringBuilder k = new StringBuilder("header_key = ").append("ab".repeat(32)).append("\nmaster_key_12 = ").append("cd".repeat(16)).append("\n");
        Files.write(new File(d, "prod.keys").toPath(), k.toString().getBytes("US-ASCII"));
        Files.write(new File(d, "title.keys").toPath(), "0100=11\n".getBytes("US-ASCII"));
        Files.write(new File(d, "Lossless.dll").toPath(), "MZ..".getBytes("US-ASCII"));
        Sistema s = Sistema.examinar(d);
        assertEquals("v2.30 Europa", s.bios.get(0).texto()); assertEquals("20/02/2008", s.bios.get(0).data); assertEquals(1, s.bios.size());
        assertEquals(List.of(ruim), s.biosRuins);
        assertEquals(fw, s.firmware); assertEquals(120, s.firmwareArquivos); assertEquals(0x12, s.chavesAte); assertNull(s.chavesProblema);
        assertNotNull(s.dll); assertTrue(s.ps2Pronto() && s.switchPronto());
        Files.write(new File(d, "prod.keys").toPath(), "oi\n".getBytes("US-ASCII"));
        s = Sistema.examinar(d); assertNotNull(s.chavesProblema); assertFalse(s.switchPronto());
        assertFalse(Sistema.examinar(new File(d, "nao-existe")).ps2Pronto());
    }

    @Test public void firmwareDeTodoJeito() throws Exception {
        File d = tmp.newFolder("sis2"), fw = new File(d, "Firmware.23.6.0");
        assertTrue(fw.mkdirs());
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(new File(d, "Firmware.23.6.0.zip")))) {
            for (int i = 0; i < 238; i++) {
                String n = String.format("%032x", i) + (i % 2 == 0 ? ".cnmt.nca" : ".nca");
                Files.write(new File(fw, n).toPath(), new byte[1]); Files.write(new File(d, n).toPath(), new byte[1]);
                z.putNextEntry(new ZipEntry(n)); z.write(0); z.closeEntry();
            }
        }
        Files.write(new File(d, "prod.keys").toPath(), ("header_key = " + "ab".repeat(32) + "\nkey_area_key_application_15 = " + "cd".repeat(16) + "\n").getBytes("US-ASCII"));
        Sistema s = Sistema.examinar(d);
        assertEquals(3, s.firmwares.size()); assertEquals(238, s.firmwareArquivos); assertEquals(0x15, s.chavesAte);
        String e = "/storage/emulated/0/Forja/Sistema/Firmware.23.6.0: cannot read FontStandard 0100000000000811 from the firmware: prod.keys has no key_area_key_application_16. Check that your keys match this firmware.";
        assertEquals(0x16, Sistema.revisaoQueFalta(e)); assertEquals(-1, Sistema.revisaoQueFalta("zip: x")); assertEquals(-1, Sistema.revisaoQueFalta(null));
        assertTrue(Sistema.porQueNao(e, 0x15).startsWith("ele precisa das chaves do firmware 23, e o seu prod.keys só vai até as do firmware 22."));
        assertTrue(Sistema.porQueNao("/a/b.zip: the shared font archives were not found among 120 NCAs (x)", 1).contains("incompleta"));
        assertTrue(Sistema.porQueNao("zip: no end-of-central-directory record found (not a zip, or truncated)", 1).contains("cortado"));
    }

    // ---- patches ----
    private byte[] base, novo;
    private void par(int n) {
        base = new byte[n]; rnd.nextBytes(base); Arrays.fill(base, 1000, 30000, (byte) 0);
        novo = Arrays.copyOf(base, n + 5000); System.arraycopy(base, 5000, novo, 60000, 40000); Arrays.fill(novo, n, n + 5000, (byte) 'z');
        for (int i = 0; i < 300; i++) novo[rnd.nextInt(n)] = (byte) i;
    }
    @Test public void xdelta() throws Exception {
        String x = System.getProperty("xdelta3"); Assume.assumeTrue(x != null && new File(x).canExecute());
        par(20_000_000);
        File a = grava("a.iso", base), b = grava("b.iso", novo);
        for (String[] op : new String[][] {{"-S", "none"}, {"-S", "lzma"}, {"-S", "none", "-W", "65536"}, {"-S", "lzma", "-9", "-W", "1048576"}, {"-S", "none", "-A", "-n"}}) {
            File d = new File(tmp.getRoot(), "p.xdelta"), r = new File(tmp.getRoot(), "r.iso");
            List<String> c = new ArrayList<>(List.of(x, "-f", "-e")); c.addAll(List.of(op)); c.addAll(List.of("-s", a.getPath(), b.getPath(), d.getPath()));
            assertEquals(0, new ProcessBuilder(c).inheritIO().start().waitFor());
            Patch.aplicar(a, d, r, null);
            assertEquals(String.join(" ", op), -1, Files.mismatch(b.toPath(), r.toPath()));
        }
        File d = new File(tmp.getRoot(), "q.xdelta"), errado, r = new File(tmp.getRoot(), "r2.iso");
        byte[] outro = new byte[base.length]; rnd.nextBytes(outro); errado = grava("c.iso", outro);
        assertEquals(0, new ProcessBuilder(x, "-f", "-e", "-s", a.getPath(), b.getPath(), d.getPath()).start().waitFor());
        try { Patch.aplicar(errado, d, r, null); fail(); } catch (IOException ok) { }
        assertFalse(r.exists()); assertFalse(new File(r.getPath() + ".parte").exists());
        try { Patch.aplicar(a, d, r, (f, t) -> false); fail(); } catch (Patch.Parou ok) { }
        try { Patch.aplicar(a, d, a, null); fail(); } catch (IOException ok) { }
        assertEquals(-1, Files.mismatch(a.toPath(), grava("d.iso", base).toPath()));
    }
    @Test public void ips() throws Exception {
        par(100_000); File a = grava("a", base), r = new File(tmp.getRoot(), "r");
        ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write("PATCH".getBytes()); o.write(new byte[] {0, 0, 5, 0, 2, 9, 8}); o.write(new byte[] {1, 0, 0, 0, 0, 0, 4, 7}); o.write("EOF".getBytes());
        Patch.aplicar(a, grava("p.ips", o.toByteArray()), r, null);
        byte[] e = base.clone(); e[5] = 9; e[6] = 8; Arrays.fill(e, 65536, 65540, (byte) 7); assertArrayEquals(e, Files.readAllBytes(r.toPath()));
    }
    @Test public void ppf3() throws Exception {
        par(100_000); File a = grava("a", base), r = new File(tmp.getRoot(), "r");
        ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write("PPF30".getBytes()); o.write(2); o.write(new byte[50]); o.write(new byte[] {0, 0, 1, 0});
        o.write(new byte[] {16, 0, 0, 0, 0, 0, 0, 0, 2, 1, 2, base[16], base[17]}); o.write(new byte[] {0, 1, 0, 0, 0, 0, 0, 0, 1, 5, base[256]});
        o.write("@BEGIN_FILE_ID.DIZoi@END_FILE_ID.DIZ".getBytes()); o.write(new byte[] {2, 0});
        Patch.aplicar(a, grava("p.ppf", o.toByteArray()), r, null);
        byte[] e = base.clone(); e[16] = 1; e[17] = 2; e[256] = 5; assertArrayEquals(e, Files.readAllBytes(r.toPath()));
    }
    @Test public void bps() throws Exception {
        par(100_000); File a = grava("a", base), r = new File(tmp.getRoot(), "r");
        ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write("BPS1".getBytes()); num(o, base.length); num(o, 50010); num(o, 0);
        num(o, (50000L - 1) << 2); num(o, (3L - 1) << 2 | 1); o.write(new byte[] {4, 5, 6}); num(o, (4L - 1) << 2 | 3); num(o, 50002L << 1); num(o, (3L - 1) << 2 | 2); num(o, 7 << 1);
        byte[] e = Arrays.copyOf(base, 50010); e[50000] = 4; e[50001] = 5; e[50002] = 6; for (int i = 3; i < 7; i++) e[50000 + i] = 6; System.arraycopy(base, 7, e, 50007, 3);
        byte[] f = new byte[12]; le(f, 0, crc32(base)); le(f, 4, crc32(e)); o.write(f, 0, 8); le(f, 8, crc32(o.toByteArray())); o.write(f, 8, 4);
        Patch.aplicar(a, grava("p.bps", o.toByteArray()), r, null); assertArrayEquals(e, Files.readAllBytes(r.toPath()));
    }
    private static int crc32(byte[] b) { CRC32 c = new CRC32(); c.update(b); return (int) c.getValue(); }
    private static void num(OutputStream o, long v) throws IOException { while (true) { long x = v & 0x7f; v >>= 7; if (v == 0) { o.write((int) (0x80 | x)); return; } o.write((int) x); v--; } }

    // ---- Super Nintendo e Nintendo 64 ----

    private byte[] snes() {
        byte[] b = new byte[0x80000]; rnd.nextBytes(b);
        int h = 0x7FC0;
        System.arraycopy(String.format("%-21s", "JOGO DE TESTE").getBytes(StandardCharsets.US_ASCII), 0, b, h, 21);
        b[h + 0x15] = 0x20; b[h + 0x17] = 9; b[h + 0x18] = 3; b[h + 0x19] = 1;
        b[h + 0x1C] = 0x34; b[h + 0x1D] = 0x12; b[h + 0x1E] = (byte) 0xCB; b[h + 0x1F] = (byte) 0xED; b[h + 0x3C] = 0; b[h + 0x3D] = (byte) 0x80;
        return b;
    }
    private byte[] n64() {
        byte[] b = new byte[0x100000]; rnd.nextBytes(b);
        b[0] = (byte) 0x80; b[1] = 0x37; b[2] = 0x12; b[3] = 0x40;
        System.arraycopy(String.format("%-20s", "JOGO 64").getBytes(StandardCharsets.US_ASCII), 0, b, 0x20, 20); System.arraycopy("NJGP".getBytes(StandardCharsets.US_ASCII), 0, b, 0x3B, 4);
        return b;
    }
    private static byte[] troca(byte[] b, int n) { byte[] o = new byte[b.length]; for (int i = 0; i < b.length; i++) o[i] = b[i - i % n + n - 1 - i % n]; return o; }
    private File pacote(String n, String dentro, byte[] b) throws IOException {
        File f = tmp.newFile(n);
        if (n.endsWith(".zip")) try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) { z.putNextEntry(new ZipEntry("leia-me.txt")); z.write(1); z.closeEntry(); z.putNextEntry(new ZipEntry("pasta/" + dentro)); z.write(b); z.closeEntry(); }
        else if (n.endsWith(".gz")) try (OutputStream z = new GZIPOutputStream(new FileOutputStream(f))) { z.write(b); }
        else try (org.apache.commons.compress.archivers.sevenz.SevenZOutputFile z = new org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(f)) {
            org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry e = new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry(); e.setName(dentro); z.putArchiveEntry(e); z.write(b); z.closeArchiveEntry();
        }
        return f;
    }

    @Test public void cartuchoEmTodosOsFormatos() throws Exception {
        byte[] s = snes(), n = n64(), copiador = new byte[s.length + 512]; System.arraycopy(s, 0, copiador, 512, s.length);
        String cs = String.format("%08X", crc32(s)), cn = String.format("%08X", crc32(n));
        for (File f : new File[] {grava("a.sfc", s), grava("a.smc", copiador), grava("a.bin", s), pacote("a.zip", "a.fig", copiador), pacote("a.7z", "a.sfc", s), pacote("b.smc.gz", "", copiador)}) {
            Cartucho c = Cartucho.ler(f); assertNotNull(f.getName(), c);
            assertEquals(f.getName(), Cartucho.Tipo.SNES, c.tipo); assertEquals(f.getName(), cs, c.crc); assertEquals("JOGO DE TESTE", c.titulo); assertFalse(c.pal); assertArrayEquals(s, Cartucho.limpo(f));
        }
        for (File f : new File[] {grava("n.z64", n), grava("n.v64", troca(n, 2)), grava("n.n64", troca(n, 4)), pacote("n.zip", "x.rom", troca(n, 4)), pacote("n.7z", "x.v64", troca(n, 2)), pacote("m.z64.gz", "", n)}) {
            Cartucho c = Cartucho.ler(f); assertNotNull(f.getName(), c);
            assertEquals(f.getName(), Cartucho.Tipo.N64, c.tipo); assertEquals(f.getName(), cn, c.crc); assertEquals("NJGP", c.codigo); assertTrue(c.pal); assertArrayEquals(n, Cartucho.limpo(f));
        }
        assertTrue(Cartucho.solto(new File(tmp.getRoot(), "a.sfc"))); assertFalse(Cartucho.solto(new File(tmp.getRoot(), "a.smc"))); assertFalse(Cartucho.solto(new File(tmp.getRoot(), "a.7z")));
        byte[] lixo = new byte[100000]; rnd.nextBytes(lixo); assertNull(Cartucho.ler(grava("lixo.bin", lixo))); assertNull(Cartucho.ler(pacote("so-texto.zip", "x.txt", lixo)));
        assertFalse(Cartucho.parece("Jogo.iso")); assertTrue(Cartucho.parece("JOGO.SMC"));
    }
    @Test public void nomesECapas() throws Exception {
        String t = "0011AABB\tJogo Legal, O (USA) (Rev 1)\t\t=\n0011AABC\tOutro (Japan)\tABC\tOutro (USA)\n";
        Map<String, BancoJogos.Ficha> m = BancoJogos.ler(new BufferedReader(new StringReader(t)), Collections.singleton("0011AABC"));
        assertEquals(1, m.size()); assertEquals("Outro (USA)", m.get("0011AABC").capa); assertEquals("ABC", m.get("0011AABC").codigo);
        Map<String, String> c = BancoJogos.capas(new BufferedReader(new StringReader("Super Jogo World (USA)\nLegend of Zelda, The - Link (USA)\n")));
        assertEquals("Super Jogo World (USA)", BancoJogos.capaDe(c, "Super Jogo World [T-BR 1.0]")); assertEquals("Legend of Zelda, The - Link (USA)", BancoJogos.capaDe(c, "The Legend of Zelda - Link (PT-BR)")); assertNull(BancoJogos.capaDe(c, "Nada a ver"));
    }
    @Test public void pastasDosConsolesNovos() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); assertTrue(p.criarBase().isEmpty());
        for (String x : new String[] {"Super Nintendo/Jogos", "Nintendo 64/Por jogo", "Wii U/Jogos", "Wii/Jogos", "GameCube/Por jogo"}) assertTrue(x, new File(p.raiz, x).isDirectory());
        File d = p.criarJogo(Pastas.Console.SNES, "Jogo: um", "0011AABB"); assertEquals(d, p.achar(Pastas.Console.SNES, "0011aabb")); assertTrue(new File(d, "Saves").isDirectory());
    }

    @Test public void pontoExato() throws Exception {
        File s = new File(System.getProperty("java.io.tmpdir"), "ponto" + System.nanoTime()), e = new File(s, "sstates"), m = new File(s, "memcards");
        e.mkdirs(); m.mkdirs();
        assertNull(SyncPs2.ponto(s, "SCUS-97481", 0, 0));
        long t = 1_700_000_000_000L;
        File p = new File(e, "SCUS-97481 (2F123FD8).autosave.p2s"), velho = new File(e, "SCUS-97481 (2F123FD8).autosave.02.p2s"), outro = new File(e, "SLUS-20973 (2F123FD8).autosave.p2s"), c = new File(m, "SCUS-97481.ps2");
        for (File f : new File[] {p, velho, outro, c}) Files.write(f.toPath(), new byte[] {1});
        p.setLastModified(t); velho.setLastModified(t + 500_000); outro.setLastModified(t + 900_000); c.setLastModified(t + 20_000);
        assertEquals(p, SyncPs2.ponto(s, "scus-97481", 0, 0));          // o cartão fecha um pouco depois do ponto
        c.setLastModified(t + 3_600_000);
        assertNull(SyncPs2.ponto(s, "SCUS-97481", 0, 0));               // um save do jogo, feito depois, é o mais recente
        assertEquals(p, SyncPs2.ponto(s, "SCUS-97481", 0, t));          // a pessoa escolheu este ponto na lista
        c.setLastModified(t - 5_000);
        assertNull(SyncPs2.ponto(s, "SCUS-97481", t + 1, 0));           // a pessoa voltou a um cartão antigo
    }

    // ---- Uma pasta só ----
    private static void poe(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), b); f.setLastModified(System.currentTimeMillis() - 60_000); }
    private static void poeZip(File f, String... nomes) throws IOException {
        f.getParentFile().mkdirs();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) { for (String n : nomes) { z.putNextEntry(new ZipEntry(n)); z.write(n.getBytes(StandardCharsets.UTF_8)); z.closeEntry(); } }
        f.setLastModified(System.currentTimeMillis() - 60_000);
    }
    private static Map<String, String> arruma(Pastas.Console c, File d) {
        Map<String, String> m = new java.util.TreeMap<>();
        for (Arrumador.Item i : Arrumador.arruma(c, d)) m.put(i.arquivo.getName(), i.erro == null ? i.parte : "ERRO " + i.erro);
        return m;
    }
    @Test public void tudoSoltoNaPastaDoJogo() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); byte[] b = {1, 2, 3};
        File d = p.criarJogo(Pastas.Console.PS2, "Corrida", "SLUS-21494");
        poe(new File(d, "Traducao PT-BR.xdelta"), b); poe(new File(d, "60fps.pnach"), b); poe(new File(d, "Corrida dublado.iso"), b); poe(new File(d, "leia-me.txt"), b); poe(new File(d, "capa.png"), b);
        poe(new File(d, "programa.exe"), b); poe(new File(d, "pacote.rar"), b); poe(new File(d, "Cartao.ps2"), b); poe(new File(d, "HD/SLUS-21494/replacements/a.png"), b); poe(new File(d, "Traducoes/Traducao PT-BR.xdelta"), new byte[] {9});
        poeZip(new File(d, "Traducao nova.zip"), "x/patch.xdelta", "x/leia-me.txt", "x/fundo.png"); poeZip(new File(d, "Mods/varios.zip"), "a.pnach", "b/c.pnach"); poeZip(new File(d, "nada.zip"), "a.exe"); poe(new File(d, "ruim.zip"), b);
        Map<String, String> m = arruma(Pastas.Console.PS2, d);
        assertEquals(m.toString(), "Traducoes", m.get("Traducao PT-BR (2).xdelta")); assertEquals("Mods", m.get("60fps.pnach")); assertEquals("Dublagem", m.get("Corrida dublado.iso")); assertEquals("Texturas", m.get("HD"));
        assertArrayEquals(new byte[] {9}, Files.readAllBytes(new File(d, "Traducoes/Traducao PT-BR.xdelta").toPath()));   // o que já estava lá não muda
        assertTrue(new File(d, "Traducoes/Traducao nova/x/patch.xdelta").isFile()); assertTrue(new File(d, "Traducao nova.zip").isFile()); assertFalse(new File(d, "Traducoes/Traducao nova/x/leia-me.txt").exists());
        assertTrue(new File(d, "Mods/varios/b/c.pnach").isFile()); assertTrue(new File(d, "Mods/varios.zip").isFile());
        for (String x : new String[] {"programa.exe", "pacote.rar", "Cartao.ps2", "nada.zip", "ruim.zip"}) { assertTrue(x + m, m.get(x).startsWith("ERRO")); assertTrue(new File(d, x).isFile()); }
        assertFalse(m.containsKey("leia-me.txt")); assertFalse(m.containsKey("capa.png")); assertTrue(new File(d, "capa.png").isFile());
        Map<String, String> de_novo = arruma(Pastas.Console.PS2, d);   // só o que foi recusado aparece outra vez
        assertEquals(new java.util.TreeSet<>(Arrays.asList("programa.exe", "pacote.rar", "Cartao.ps2", "nada.zip", "ruim.zip")), de_novo.keySet());
        assertEquals(3, SyncPs2.versoes(d).stream().filter(v -> v.nome.startsWith("Tradução")).count());
    }
    @Test public void zipNaoSaiDaPasta() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); File d = p.criarJogo(Pastas.Console.PS2, "Corrida", "SLUS-21494");
        poeZip(new File(d, "mau.zip"), "../../../fora.xdelta");
        assertTrue(arruma(Pastas.Console.PS2, d).get("mau.zip").contains("fora da pasta")); assertFalse(new File(tmp.getRoot(), "Forja/PS2/fora.xdelta").exists()); assertEquals(0, new File(d, "Traducoes").list().length);
    }
    @Test public void soltoNosOutrosConsoles() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); byte[] b = {1, 2, 3};
        File s = p.criarJogo(Pastas.Console.SWITCH, "Mundo", "010015100B514000");
        poe(new File(s, "Mundo [010015100B514800].nsp"), b); poeZip(new File(s, "Dublagem BR.zip"), "atmosphere/contents/010015100B514000/romfs/a.bin"); poe(new File(s, "Mod bom/romfs/x.bin"), b);
        poeZip(new File(s, "update.zip"), "u/jogo.nsp"); poe(new File(s, "solto.ips"), b); poe(new File(s, "vazio/a.exe"), b);
        Map<String, String> m = arruma(Pastas.Console.SWITCH, s);
        assertFalse(m.containsKey("Mundo [010015100B514800].nsp")); assertEquals("Dublagem", m.get("Dublagem BR.zip")); assertEquals("Mods", m.get("Mod bom")); assertEquals("Updates", m.get("update"));
        assertTrue(new File(s, "Updates/update/u/jogo.nsp").isFile()); assertTrue(m.get("solto.ips").startsWith("ERRO")); assertTrue(m.get("vazio").startsWith("ERRO"));
        File w = p.criarJogo(Pastas.Console.WIIU, "Mundo U", "0005000010101D00");
        poe(new File(w, "u/code/a.rpx"), b); poe(new File(w, "u/meta/meta.xml"), "<title_id>0005000E10101D00</title_id>".getBytes(StandardCharsets.UTF_8)); poe(new File(w, "d/meta/meta.xml"), "<title_id>0005000C10101D00</title_id>".getBytes(StandardCharsets.UTF_8));
        poe(new File(w, "Pacote/rules.txt"), b); poeZip(new File(w, "Legendas.zip"), "p/rules.txt");
        m = arruma(Pastas.Console.WIIU, w); assertEquals(m.toString(), "{Legendas.zip=Traducoes, Pacote=Mods, d=DLC, u=Updates}", m.toString());
        File n = p.criarJogo(Pastas.Console.N64, "Mundo 64", "0011AABB");
        poeZip(new File(n, "hd.zip"), "x/MUNDO_HIRESTEXTURES.hts"); poe(new File(n, "Mundo BR.bps"), b); poe(new File(n, "x.srm"), b); poeZip(new File(n, "trad.zip"), "t.ips");
        m = arruma(Pastas.Console.N64, n); assertEquals("Texturas", m.get("hd")); assertTrue(new File(n, "Texturas/MUNDO_HIRESTEXTURES.hts").isFile()); assertEquals("Traducoes", m.get("Mundo BR.bps")); assertTrue(m.get("x.srm").contains("Saves")); assertEquals("Traducoes", m.get("trad"));
        File q = p.criarJogo(Pastas.Console.SNES, "Mundo S", "0011AABC"); byte[] rom = snes(); poe(new File(q, "Mundo (Brazil).smc"), rom);
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(new File(q, "jogo.zip")))) { z.putNextEntry(new ZipEntry("a.sfc")); z.write(rom); z.closeEntry(); }
        m = arruma(Pastas.Console.SNES, q); assertEquals("{Mundo (Brazil).smc=Traducoes, jogo.zip=Traducoes}", m.toString()); assertTrue(arruma(Pastas.Console.SNES, q).isEmpty());
    }

    // ---- GameCube e Wii ----
    private static void be(byte[] b, int o, int v) { for (int i = 0; i < 4; i++) b[o + i] = (byte) (v >> 24 - 8 * i); }
    private static byte[] inicio(String id, String nome, boolean wii, int n, int disco) {
        byte[] b = new byte[Math.max(n, 0x440)]; System.arraycopy(id.getBytes(), 0, b, 0, 6); b[6] = (byte) disco; b[7] = 1;
        be(b, wii ? 0x18 : 0x1C, wii ? 0x5D1C9EA3 : 0xC2339F3D); System.arraycopy(nome.getBytes(StandardCharsets.ISO_8859_1), 0, b, 0x20, nome.length()); return b;
    }
    private static byte[] noLugar(byte[] cabeca, int onde, byte[] d) { byte[] b = new byte[onde + d.length]; System.arraycopy(cabeca, 0, b, 0, cabeca.length); System.arraycopy(d, 0, b, onde, d.length); return b; }
    @Test public void discosDeGameCubeEDeWii() throws Exception {
        byte[] g = inicio("GTSE01", "Jogo  de Teste", false, 0x8000, 1), w = inicio("RTSP01", "Prova", true, 0x8000, 0), c;
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("a.iso", g); m.put("a.gcm", g);
        c = new byte[0x48]; be(c, 0, 0x52565A01); m.put("a.rvz", noLugar(c, 0x58, g)); c = c.clone(); be(c, 0, 0x57494101); m.put("a.wia", noLugar(c, 0x58, g));
        c = new byte[16]; be(c, 0, 0x4349534F); c[8] = 1; m.put("a.ciso", noLugar(c, 0x8000, g));
        c = new byte[16]; be(c, 0, 0xAE0F38A2); be(c, 8, 0x8000); m.put("a.tgc", noLugar(c, 0x8000, g));
        java.util.zip.Deflater z = new java.util.zip.Deflater(); z.setInput(g, 0, 0x4000); z.finish(); byte[] t = new byte[0x8000]; int n = z.deflate(t);
        c = new byte[32 + 24]; be(c, 0, 0x01C00BB1); le(c, 24, 0x4000); le(c, 28, 2); m.put("a.gcz", noLugar(c, 32 + 24, Arrays.copyOf(t, n + 0x100)));
        for (Map.Entry<String, byte[]> x : m.entrySet()) {
            DiscoNintendo d = DiscoNintendo.ler(grava(x.getKey(), x.getValue()), Pastas.Console.WII); assertNotNull(x.getKey(), d);
            assertEquals(x.getKey(), Pastas.Console.GAMECUBE, d.console); assertEquals("GTSE01", d.chave); assertEquals("Jogo de Teste", d.titulo); assertEquals(1, d.disco); assertEquals(1, d.revisao); assertFalse(d.caseiro);
        }
        c = new byte[16]; be(c, 0, 0x57424653); c[8] = 9; DiscoNintendo d = DiscoNintendo.ler(grava("w.wbfs", noLugar(c, 512, w)), Pastas.Console.GAMECUBE);
        assertEquals(Pastas.Console.WII, d.console); assertEquals("RTSP01", d.chave); assertEquals("Europa", DiscoNintendo.regiao(d.chave));
        byte[] dol = new byte[0x200]; be(dol, 0, 0x100); be(dol, 0x48, 0x80003100); be(dol, 0xE0, 0x80003100);
        d = DiscoNintendo.ler(grava("prova.dol", dol), Pastas.Console.WII); assertTrue(d.caseiro); assertEquals(Pastas.Console.WII, d.console); assertEquals(8, d.chave.length());
        byte[] lixo = new byte[100000]; rnd.nextBytes(lixo); assertNull(DiscoNintendo.ler(grava("lixo2.iso", lixo), Pastas.Console.WII)); assertNull(DiscoNintendo.ler(grava("ps2.iso", iso("SCUS_974.81", elf())), Pastas.Console.WII)); assertNull(DiscoNintendo.ler(grava("ps2.cso", cso(iso("SCUS_974.81", elf()))), Pastas.Console.WII));
    }
    @Test public void soltoNoGameCubeENoWii() throws Exception {
        Pastas p = new Pastas(tmp.getRoot()); byte[] b = {1, 2, 3};
        File d = p.criarJogo(Pastas.Console.WII, "Prova", "RTSP01");
        poe(new File(d, "Mod novo/riivolution/novo.xml"), b); poe(new File(d, "Mod novo/novo/a.brres"), b); poeZip(new File(d, "Dublagem BR.zip"), "riivolution/br.xml", "br/som.brstm"); poeZip(new File(d, "Pacote HD.zip"), "RTSP01/tex1_64x64_aa_6.png");
        poe(new File(d, "Traducao.xdelta"), b); poe(new File(d, "programa.exe"), b);
        Map<String, String> m = arruma(Pastas.Console.WII, d);
        assertEquals(m.toString(), "Mods", m.get("Mod novo")); assertEquals(m.toString(), "Traducoes", m.get("Traducao.xdelta")); assertTrue(m.toString(), m.containsValue("Dublagem")); assertTrue(m.toString(), m.containsValue("Texturas")); assertTrue(m.toString(), m.get("programa.exe").startsWith("ERRO"));
        assertTrue(new File(d, "Mods/Mod novo/novo/a.brres").isFile());
    }

    // ---- PSP. Os discos de prova em src/test/resources/psp são feitos por nós: só têm uma ficha, um ícone sorteado e texto repetido ----

    @Test public void discoDePspEmTodosOsFormatos() throws Exception {
        byte[] iso;
        try (InputStream i = new GZIPInputStream(getClass().getResourceAsStream("/psp/prova.iso.gz"))) { iso = i.readAllBytes(); }
        List<File> l = new ArrayList<>(Arrays.asList(grava("p.iso", iso), grava("p.cso", cso(iso)), grava("p.zso", zso(iso))));
        for (String c : new String[] {"lzma", "zlib", "huff", "zstd"}) {
            File f = grava(c + ".chd", getClass().getResourceAsStream("/psp/prova-" + c + ".chd").readAllBytes());
            l.add(f);
            try (Setores s = Setores.abrirDvd(f)) { byte[] b = new byte[2048]; for (int i = 0; i < iso.length / 2048; i++) { s.ler(i, b, 0); assertArrayEquals(c + " " + i, Arrays.copyOfRange(iso, i * 2048, i * 2048 + 2048), b); } }
        }
        File z = tmp.newFile("p.zip"); try (ZipOutputStream o = new ZipOutputStream(new FileOutputStream(z))) { o.putNextEntry(new ZipEntry("dentro/p.iso")); o.write(iso); } l.add(z);
        for (File f : l) { DiscoPsp d = DiscoPsp.ler(f); assertEquals(f.getName(), "ULUS99999", d.chave); assertEquals("Jogo de Prova", d.titulo); assertFalse(d.caseiro); assertEquals('P', d.icone[1]); }
        for (String n : new String[] {"p.zip", "p.zso"}) { File s = DiscoPsp.solta(new File(tmp.getRoot(), n), tmp.newFolder(), (x, t) -> true); assertArrayEquals(n, iso, Files.readAllBytes(s.toPath())); }
        assertNull(DiscoPsp.ler(grava("ps2.iso", iso("SCUS_974.81", elf())))); assertNull(DiscoPsp.ler(grava("lixo2.iso", new byte[100000])));
        assertEquals("EUA", DiscoPsp.regiao("ULUS10041")); assertEquals("Japão", DiscoPsp.regiao("NPJH50001")); assertFalse(DiscoPsp.parece("PBOOT.PBP")); assertTrue(DiscoPsp.parece("EBOOT.PBP"));
    }

    private static byte[] sfo(String... kv) {
        ByteArrayOutputStream n = new ByteArrayOutputStream(), d = new ByteArrayOutputStream(); byte[] x = new byte[kv.length / 2 * 16];
        for (int i = 0; i < kv.length; i += 2) {
            byte[] v = (kv[i + 1] + "\0").getBytes(StandardCharsets.UTF_8), k = (kv[i] + "\0").getBytes(); int e = i * 8;
            x[e] = (byte) n.size(); x[e + 2] = 4; x[e + 3] = 2; le(x, e + 4, v.length); le(x, e + 8, v.length); le(x, e + 12, d.size());
            n.write(k, 0, k.length); d.write(v, 0, v.length);
        }
        byte[] b = new byte[20 + x.length + n.size() + d.size()];
        b[1] = 'P'; b[2] = 'S'; b[3] = 'F'; le(b, 8, 20 + x.length); le(b, 12, 20 + x.length + n.size()); le(b, 16, kv.length / 2);
        System.arraycopy(x, 0, b, 20, x.length); System.arraycopy(n.toByteArray(), 0, b, 20 + x.length, n.size()); System.arraycopy(d.toByteArray(), 0, b, 20 + x.length + n.size(), d.size());
        return b;
    }
    private static byte[] pbp(byte[] sfo) { byte[] b = new byte[40 + sfo.length + 64]; b[1] = 'P'; b[2] = 'B'; b[3] = 'P'; le(b, 8, 40); for (int i = 12; i < 40; i += 4) le(b, i, 40 + sfo.length); System.arraycopy(sfo, 0, b, 40, sfo.length); return b; }

    @Test public void pbpDePsp() throws Exception {
        DiscoPsp d = DiscoPsp.ler(grava("jogo.pbp", pbp(sfo("CATEGORY", "EG", "DISC_ID", "NPUH10001", "TITLE", "Jogo da loja"))));
        assertEquals("NPUH10001", d.chave); assertNull(d.icone);
        assertNull(DiscoPsp.ler(grava("ps1.pbp", pbp(sfo("CATEGORY", "ME", "DISC_ID", "SLUS00001", "TITLE", "PS1")))));
        File p = tmp.newFolder("Meu programa"), f = new File(p, "EBOOT.PBP");
        Files.write(f.toPath(), pbp(sfo("CATEGORY", "MG", "DISC_ID", "UCJS10041", "TITLE", "Caseiro")));
        assertTrue(DiscoPsp.ler(f).caseiro); assertTrue(DiscoPsp.ler(f).chave.matches("[0-9A-F]{8}"));
    }

    @Test public void soltoNaPastaDoPsp() throws Exception {
        File r = tmp.newFolder(), d = new Pastas(r).criarJogo(Pastas.Console.PSP, "Jogo", "ULUS10041");
        poe(new File(d, "PBOOT.PBP"), new byte[9]); poe(new File(d, "traducao pt-br.xdelta"), new byte[9]); poe(new File(d, "00001.png"), new byte[9]);
        poe(new File(d, "Pacote/PSP/GAME/ULUS10041/extra/a.edat"), new byte[9]); poe(new File(d, "Pacote/leia.dat"), new byte[9]);
        poeZip(new File(d, "Fase.zip"), "ULUS10041/fase2/b.edat", "ULUS10041/fase2/c.bin");
        poeZip(new File(d, "HD.zip"), "HD/textures.ini", "HD/x/1.png", "HD/leia.doc");
        for (Arrumador.Item i : Arrumador.arruma(Pastas.Console.PSP, d)) assertNull(i.arquivo + ": " + i.erro, i.erro);
        for (String x : new String[] {"DLC/PBOOT.PBP", "Traducoes/traducao pt-br.xdelta", "Texturas/00001.png", "DLC/extra/a.edat", "DLC/fase2/b.edat", "DLC/fase2/c.bin", "Texturas/HD/HD/textures.ini", "Texturas/HD/HD/x/1.png"}) assertTrue(x, new File(d, x).isFile());
        assertFalse(new File(d, "DLC/Fase").exists()); assertFalse(new File(d, "Texturas/HD/HD/leia.doc").exists());
        assertTrue(Arrumador.arruma(Pastas.Console.PSP, d).isEmpty());
    }

    // ---- PS Vita ----

    private static void zip(File f, Object... kv) throws Exception { f.getParentFile().mkdirs(); try (ZipOutputStream o = new ZipOutputStream(new FileOutputStream(f))) { for (int i = 0; i < kv.length; i += 2) { o.putNextEntry(new ZipEntry((String) kv[i])); o.write((byte[]) kv[i + 1]); } } }

    @Test public void pacoteDePsVita() throws Exception {
        byte[] jogo = sfo("CATEGORY", "gd", "TITLE", "Jogo de Prova", "TITLE_ID", "PCSA00011", "APP_VER", "01.00"), novo = sfo("CATEGORY", "gp", "TITLE", "Jogo de Prova", "TITLE_ID", "PCSA00011", "APP_VER", "01.02"), x = new byte[9];
        File f = tmp.newFile("a.vpk"), junto = tmp.newFile("junto.zip"), preso = tmp.newFile("preso.zip"), pkg = tmp.newFile("loja.pkg"), caseiro = tmp.newFile("c.vpk");
        zip(f, "sce_sys/param.sfo", jogo, "eboot.bin", x);
        PacoteVita p = PacoteVita.ler(f);
        assertEquals("PCSA00011", p.chave); assertEquals("Jogo de Prova", p.titulo); assertEquals("gd", p.tipo); assertFalse(p.protegido); assertFalse(p.caseiro);
        zip(junto, "patch/PCSA00011/sce_sys/param.sfo", novo, "app/PCSA00011/sce_sys/param.sfo", jogo, "app/PCSA00011/eboot.bin", x);
        assertEquals("gd", PacoteVita.ler(junto).tipo);
        zip(preso, "PCSA00011/sce_sys/param.sfo", jogo, "PCSA00011/sce_pfs/files.db", x);
        assertTrue(PacoteVita.ler(preso).protegido);
        zip(caseiro, "sce_sys/param.sfo", sfo("CATEGORY", "gd", "TITLE", "Meu", "TITLE_ID", "VITASHELL"), "sce_pfs/x", x);
        assertTrue(PacoteVita.ler(caseiro).caseiro); assertFalse(PacoteVita.ler(caseiro).protegido);
        byte[] b = new byte[200]; b[0] = 0x7f; b[1] = 'P'; b[2] = 'K'; b[3] = 'G'; System.arraycopy("UP9000-PCSA00011_00-GRAVITYRUSH00000".getBytes(), 0, b, 0x30, 36); Files.write(pkg.toPath(), b);
        assertTrue(PacoteVita.ler(pkg).protegido); assertEquals("PCSA00011", PacoteVita.ler(pkg).chave);
        File d = tmp.newFolder("solto"); poe(new File(d, "x/sce_sys/param.sfo"), jogo);
        assertEquals(1, PacoteVita.pastas(d).size()); assertEquals("PCSA00011", PacoteVita.ler(PacoteVita.pastas(d).get(0)).chave);
        File outro = tmp.newFile("outro.zip"); zip(outro, "leia.txt", x); assertNull(PacoteVita.ler(outro));
        assertEquals("EUA", PacoteVita.regiao("PCSA00011")); assertEquals("Europa", PacoteVita.regiao("PCSF00024")); assertEquals("", PacoteVita.regiao("VITASHELL"));
    }

    @Test public void soltoNaPastaDoPsVita() throws Exception {
        File r = tmp.newFolder(), d = new Pastas(r).criarJogo(Pastas.Console.VITA, "Jogo", "PCSA00011"); byte[] x = new byte[9];
        zip(new File(d, "v102.zip"), "PCSA00011/sce_sys/param.sfo", sfo("CATEGORY", "gp", "TITLE", "J", "TITLE_ID", "PCSA00011"), "PCSA00011/eboot.bin", x);
        zip(new File(d, "fase.vpk"), "sce_sys/param.sfo", sfo("CATEGORY", "ac", "TITLE", "F", "TITLE_ID", "PCSA00011"));
        zip(new File(d, "Traducao BR.zip"), "PCSA00011/data/texto.dat", x);
        poe(new File(d, "HD/00aa.png"), x); poe(new File(d, "rePatch/PCSA00011/data/a.bin"), x);
        for (Arrumador.Item i : Arrumador.arruma(Pastas.Console.VITA, d)) assertNull(i.arquivo + ": " + i.erro, i.erro);
        for (String n : new String[] {"Updates/v102.zip", "DLC/fase.vpk", "Traducoes/Traducao BR/PCSA00011/data/texto.dat", "Texturas/HD/00aa.png", "Mods/rePatch/PCSA00011/data/a.bin"}) assertTrue(n, new File(d, n).isFile());
        assertTrue(Arrumador.arruma(Pastas.Console.VITA, d).isEmpty());
        poe(new File(d, "loja.pkg"), x); assertTrue(Arrumador.arruma(Pastas.Console.VITA, d).get(0).erro.contains("proteção"));
    }
}
