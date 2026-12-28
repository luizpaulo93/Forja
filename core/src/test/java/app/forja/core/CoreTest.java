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
}
