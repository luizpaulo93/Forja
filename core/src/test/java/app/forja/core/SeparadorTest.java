// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import app.forja.core.Pastas.Console;

/** Uma pasta só para tudo: de que jogo é cada coisa solta em Jogos. Só arquivos de mentira */
public class SeparadorTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private Pastas p;
    private final List<Separador.Jogo> jogos = new ArrayList<>();
    private final Map<String, String> crcs = new HashMap<>();
    @Before public void pasta() { p = new Pastas(tmp.getRoot()); assertTrue(p.criarBase().isEmpty()); }

    private File poe(Console c, String n, String b) throws IOException { return poe(new File(p.jogos(c), n), b.getBytes(StandardCharsets.UTF_8)); }
    private static File poe(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), b); velho(f); return f; }
    private static void velho(File f) { for (File x = f; x != null && !x.getName().equals("Forja"); x = x.getParentFile()) x.setLastModified(System.currentTimeMillis() - 60_000); }
    private File zip(Console c, String n, String... nomeEConteudo) throws IOException {
        File f = new File(p.jogos(c), n); f.getParentFile().mkdirs();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) { for (int i = 0; i < nomeEConteudo.length; i += 2) { z.putNextEntry(new ZipEntry(nomeEConteudo[i])); z.write(nomeEConteudo[i + 1].getBytes(StandardCharsets.UTF_8)); z.closeEntry(); } }
        velho(f); return f;
    }
    private void jogo(Console c, String chave, String nome, String arquivo) throws IOException { jogos.add(new Separador.Jogo(c, chave, nome, "", poe(c, arquivo, "jogo"))); }
    /** nome: "chave/parte", "?chave,chave" (falta escolher, com os parecidos) ou "ERRO motivo" */
    private Map<String, String> separa(Console c) { return separa(Separador.deUm(p, c)); }
    private final Set<String> copiados = new HashSet<>();
    private Map<String, String> separa(Separador.Raiz... r) {
        Map<String, String> m = new TreeMap<>();
        for (Separador.Solto s : Separador.separa(p, Arrays.asList(r), jogos, Collections.emptyList(), j -> crcs.get(j.chave), copiados)) {
            StringBuilder b = new StringBuilder();
            if (s.escolher) { b.append("?"); for (Separador.Jogo j : s.talvez) b.append(b.length() > 1 ? "," : "").append(j.chave); if (s.erro.contains("não está na sua lista")) b.append("!"); }
            m.put(s.arquivo.getName(), s.jogo != null ? s.jogo.chave + "/" + s.parte : s.escolher ? b.toString() : "ERRO " + s.erro);
        }
        return m;
    }
    private boolean aqui(Console c, String n) { return new File(p.jogos(c), n).exists(); }

    @Test public void ps2PeloNome() throws IOException {
        jogo(Console.PS2, "SCUS-97399", "God of War", "God of War (USA).iso"); jogo(Console.PS2, "SCUS-97481", "God of War II", "gow2.iso");
        jogo(Console.PS2, "SLUS-21494", "Need for Speed: Carbon", "Need for Speed - Carbon (USA) [Black Box Company].iso"); jogo(Console.PS2, "SLUS-20963", "Need for Speed: Underground 2", "nfsu2.chd");
        for (String n : new String[] {"God of War PT-BR.xdelta", "God of War 2 Tradução PT-BR v1.2.xdelta", "God.of.War.II.Dublado.PTBR.by.Fulano.xdelta", "God of War III legendas.xdelta", "God of War 3.ips", "Need for Speed Carbon - tradução.ppf",
                "NFS Carbon legendado.xdelta", "Need for Speed tradução.xdelta", "God of War mod do martelo.pnach", "patch.xdelta", "GOD OF WAR [Tribo] (final).bps.xdelta", "gow2 ptbr.xdelta", "Jogo desconhecido.xdelta"}) poe(Console.PS2, n, "x");
        Map<String, String> m = separa(Console.PS2);
        assertEquals(m.toString(), "SCUS-97399/Traducoes", m.get("God of War PT-BR.xdelta"));
        assertEquals(m.toString(), "SCUS-97481/Traducoes", m.get("God of War 2 Tradução PT-BR v1.2.xdelta")); assertEquals("SCUS-97481/Dublagem", m.get("God.of.War.II.Dublado.PTBR.by.Fulano.xdelta")); assertEquals("SCUS-97481/Traducoes", m.get("gow2 ptbr.xdelta"));
        assertEquals("SLUS-21494/Traducoes", m.get("Need for Speed Carbon - tradução.ppf"));
        // o que não é certo fica onde está, com os parecidos primeiro
        assertTrue(m.toString(), m.get("God of War III legendas.xdelta").startsWith("?SCUS-97399")); assertTrue(m.get("God of War 3.ips").startsWith("?")); assertEquals("?SLUS-21494", m.get("NFS Carbon legendado.xdelta"));
        assertTrue(m.get("Need for Speed tradução.xdelta").startsWith("?SLUS-2")); assertTrue(m.get("God of War mod do martelo.pnach").startsWith("?SCUS-97")); assertEquals("?", m.get("patch.xdelta")); assertEquals("?", m.get("Jogo desconhecido.xdelta"));
        for (String n : new String[] {"God of War III legendas.xdelta", "God of War 3.ips", "NFS Carbon legendado.xdelta", "Need for Speed tradução.xdelta", "patch.xdelta", "God of War (USA).iso", "gow2.iso"}) assertTrue(n, aqui(Console.PS2, n));
        assertTrue(new File(p.achar(Console.PS2, "SCUS-97399"), "Traducoes/God of War PT-BR.xdelta").isFile());
        // a pessoa escolhe
        Separador.Solto s = Separador.entrega(p, jogos.get(1), new File(p.jogos(Console.PS2), "patch.xdelta"), false, copiados);
        assertNull(s.erro); assertEquals("Traducoes", s.parte); assertFalse(aqui(Console.PS2, "patch.xdelta")); assertTrue(new File(p.achar(Console.PS2, "SCUS-97481"), "Traducoes/patch.xdelta").isFile());
    }

    @Test public void ps2PeloCodigo() throws IOException {
        jogo(Console.PS2, "SCUS-97399", "God of War", "a.iso"); jogo(Console.PS2, "SCUS-97481", "God of War II", "b.iso"); crcs.put("SCUS-97399", "D6385328"); crcs.put("SCUS-97481", "2F123FD8");
        poe(Console.PS2, "2F123FD8.pnach", "patch=1\n"); poe(Console.PS2, "SCUS-97399_AAAAAAAA.pnach", "x"); poe(Console.PS2, "60fps.pnach", "gametitle=God of War II [SCUS-97481]\n"); poe(Console.PS2, "wide.pnach", "gametitle=Okami (SLUS-21115)\n");
        poe(Console.PS2, "SCUS-97481/replacements/a.png", "x"); zip(Console.PS2, "Pacote HD.zip", "textures/SCUS-97399/replacements/a.dds", "x"); zip(Console.PS2, "Tradução.zip", "God of War II PTBR.xdelta", "x", "leia-me.txt", "x");
        poe(Console.PS2, "programa.exe", "x"); poe(Console.PS2, "leia-me.txt", "x"); poe(Console.PS2, "God of War.rar", "x"); poe(Console.PS2, "Mcd001.ps2", "x"); poe(Console.PS2, "Fotos/a.png", "x");
        Map<String, String> m = separa(Console.PS2);
        assertEquals(m.toString(), "SCUS-97481/Mods", m.get("2F123FD8.pnach")); assertEquals("SCUS-97399/Mods", m.get("SCUS-97399_AAAAAAAA.pnach")); assertEquals("SCUS-97481/Mods", m.get("60fps.pnach")); assertEquals(m.toString(), "?!", m.get("wide.pnach"));
        assertEquals("SCUS-97481/Texturas", m.get("SCUS-97481")); assertEquals("SCUS-97399/Texturas", m.get("Pacote HD")); assertEquals("SCUS-97481/Traducoes", m.get("Tradução"));
        assertTrue(m.get("programa.exe").startsWith("ERRO")); assertTrue(m.get("God of War.rar").contains("Descompacte")); assertTrue(m.get("Mcd001.ps2").contains("save")); assertFalse(m.containsKey("leia-me.txt")); assertEquals("?", m.get("Fotos"));
        for (String n : new String[] {"programa.exe", "leia-me.txt", "God of War.rar", "Mcd001.ps2", "Fotos/a.png", "a.iso", "b.iso"}) assertTrue(n, aqui(Console.PS2, n));
        assertTrue(new File(p.achar(Console.PS2, "SCUS-97399"), "Pacote HD.zip").isFile());   // o ZIP aberto fica guardado
        Map<String, String> de_novo = separa(Console.PS2);   // nada do que entrou volta a ser dito, e o recusado é
        assertEquals(new TreeSet<>(Arrays.asList("programa.exe", "God of War.rar", "Mcd001.ps2", "Fotos", "wide.pnach")), de_novo.keySet());
    }

    @Test public void pastaComUmJogo() throws IOException {
        jogo(Console.PS2, "SLUS-21115", "Okami", "Okami/disco.iso"); jogo(Console.PS2, "SCUS-97399", "God of War", "Coleção/gow1.iso"); jogo(Console.PS2, "SCUS-97481", "God of War II", "Coleção/gow2.iso");
        poe(Console.PS2, "Okami/qualquer coisa.xdelta", "x"); poe(Console.PS2, "Coleção/coisa.xdelta", "x"); poe(Console.PS2, "Traduções/okami.xdelta", "x"); poe(Console.PS2, "Traduções/God of War PTBR.xdelta", "x"); poe(Console.PS2, "Traduções/outro.xdelta", "x");
        Map<String, String> m = separa(Console.PS2);
        assertEquals(m.toString(), "{God of War PTBR.xdelta=SCUS-97399/Traducoes, coisa.xdelta=?, okami.xdelta=SLUS-21115/Traducoes, outro.xdelta=?, qualquer coisa.xdelta=SLUS-21115/Traducoes}", m.toString());
        assertTrue(aqui(Console.PS2, "Coleção/coisa.xdelta")); assertFalse(aqui(Console.PS2, "Okami/qualquer coisa.xdelta"));
    }

    @Test public void discoTraduzido() throws IOException {
        jogo(Console.PS2, "SCUS-97481", "God of War II", "God of War II.iso"); jogo(Console.PS2, "SCUS-97481", "God of War II", "God of War II (Dublado PT-BR).iso"); jogo(Console.PS2, "SLUS-21115", "Okami", "Okami PT-BR.iso");
        assertEquals("{God of War II (Dublado PT-BR).iso=SCUS-97481/Dublagem}", separa(Console.PS2).toString());   // o Okami traduzido é o único que há: é o jogo
        assertTrue(aqui(Console.PS2, "God of War II.iso")); assertTrue(aqui(Console.PS2, "Okami PT-BR.iso"));
    }

    @Test public void cartuchos() throws IOException {
        jogo(Console.SNES, "0011AABB", "Super Mario World", "smw.sfc"); jogo(Console.SNES, "0011AACC", "Chrono Trigger", "Chrono Trigger (USA).sfc");
        byte[] bps = new byte[32]; bps[0] = 'B'; System.arraycopy(new byte[] {(byte) 0xCC, (byte) 0xAA, 0x11, 0x00}, 0, bps, 20, 4);
        poe(new File(p.jogos(Console.SNES), "traducao.bps"), bps); poe(Console.SNES, "Super Mario World PTBR.ips", "x"); zip(Console.SNES, "chrono.zip", "Chrono Trigger (BR).ips", "x");
        assertEquals("{Super Mario World PTBR.ips=0011AABB/Traducoes, chrono=0011AACC/Traducoes, traducao.bps=0011AACC/Traducoes}", separa(Console.SNES).toString());
        jogos.clear(); jogos.add(new Separador.Jogo(Console.N64, "00112233", "The Legend of Zelda: Majora's Mask", "ZELDA MAJORA'S MASK", poe(Console.N64, "zmm.z64", "x"))); jogos.add(new Separador.Jogo(Console.N64, "00112244", "The Legend of Zelda: Ocarina of Time", "THE LEGEND OF ZELDA", poe(Console.N64, "oot.z64", "x")));
        poe(Console.N64, "ZELDA MAJORA'S MASK_HIRESTEXTURES.hts", "x"); poe(Console.N64, "Zelda HD/THE LEGEND OF ZELDA#1234#0#0_all.png", "x");
        assertEquals("{ZELDA MAJORA'S MASK_HIRESTEXTURES.hts=00112233/Texturas, Zelda HD=00112244/Texturas}", separa(Console.N64).toString());
    }

    @Test public void nintendo() throws IOException {
        jogo(Console.WII, "RMCE01", "Mario Kart Wii", "mkw.rvz"); jogo(Console.GAMECUBE, "GZLE01", "The Legend of Zelda: The Wind Waker", "ww.rvz");
        poe(Console.WII, "CTGP/riivolution/ctgp.xml", "<wiidisc version=\"1\"><id game=\"RMC\"/></wiidisc>"); poe(Console.WII, "CTGP/ctgp/main.dol", "x"); poe(Console.WII, "GZLE01/a.png", "x"); poe(Console.WII, "Wind Waker HD/b.png", "x"); poe(Console.WII, "Mario Kart Wii PT-BR.xdelta", "x");
        Map<String, String> m = separa(Console.WII);
        assertEquals("{CTGP=RMCE01/Mods, GZLE01=GZLE01/Texturas, Mario Kart Wii PT-BR.xdelta=RMCE01/Traducoes, Wind Waker HD=?GZLE01}", m.toString());
        assertTrue(new File(p.achar(Console.WII, "RMCE01"), "Mods/CTGP/ctgp/main.dol").isFile()); assertTrue(new File(p.achar(Console.GAMECUBE, "GZLE01"), "Texturas/GZLE01/a.png").isFile());
    }

    @Test public void wiiuESwitch() throws IOException {
        jogos.add(new Separador.Jogo(Console.WIIU, "000500001010EC00", "Mario Kart 8", "", new File(p.jogos(Console.WIIU), "mk8"))); poe(Console.WIIU, "mk8/code/a.rpx", "x"); poe(Console.WIIU, "mk8/meta/meta.xml", "<title_id type=\"x\">000500001010EC00</title_id>");
        poe(Console.WIIU, "mk8 v64/code/a.rpx", "x"); poe(Console.WIIU, "mk8 v64/meta/meta.xml", "<title_id type=\"x\">0005000E1010EC00</title_id>"); poe(Console.WIIU, "extra/content/x", "x"); poe(Console.WIIU, "extra/meta/meta.xml", "<title_id>0005000C1010EC00</title_id>");
        poe(Console.WIIU, "outro/meta/meta.xml", "<title_id>0005000E10101D00</title_id>"); zip(Console.WIIU, "Legenda.zip", "p/rules.txt", "[Definition]\ntitleIds = 000500001010eb00,000500001010ec00,000500001010ed00\n"); zip(Console.WIIU, "nada.zip", "x.bin", "x");
        Map<String, String> m = separa(Console.WIIU);
        assertEquals(m.toString(), "000500001010EC00/Updates", m.get("mk8 v64")); assertEquals("000500001010EC00/DLC", m.get("extra")); assertEquals("?!", m.get("outro")); assertEquals("000500001010EC00/Traducoes", m.get("Legenda.zip")); assertTrue(m.get("nada.zip").startsWith("ERRO"));
        assertTrue(aqui(Console.WIIU, "mk8/code/a.rpx")); assertTrue(aqui(Console.WIIU, "outro"));
        jogos.clear(); jogo(Console.SWITCH, "010015100B514000", "Super Mario Bros. Wonder", "Super Mario Bros Wonder.nsp"); jogo(Console.SWITCH, "01007EF00011E000", "The Legend of Zelda: Breath of the Wild", "botw.xci");
        poe(Console.SWITCH, "Mod 60/010015100B514000/romfs/a", "x"); zip(Console.SWITCH, "botw.zip", "atmosphere/contents/01007EF00011E000/romfs/a", "x"); zip(Console.SWITCH, "Super Mario Bros Wonder - Dublagem.zip", "d/romfs/a", "x"); zip(Console.SWITCH, "upd.zip", "Jogo [010015100B514800][v65536].nsp", "x");
        poe(Console.SWITCH, "update.nsp", "x"); poe(Console.SWITCH, "copia/base/exefs/main", "x"); zip(Console.SWITCH, "cores.zip", "cores/romfs/a", "x"); poe(Console.SWITCH, "patch.ips", "x");
        m = separa(Console.SWITCH);
        assertEquals("{Mod 60=010015100B514000/Mods, Super Mario Bros Wonder - Dublagem.zip=010015100B514000/Dublagem, botw.zip=01007EF00011E000/Mods, cores.zip=?, patch.ips=ERRO um patch solto não diz de que versão é. Ponha a pasta inteira do mod, ou o ZIP dele, upd=010015100B514000/Updates}", m.toString());
        assertTrue(aqui(Console.SWITCH, "update.nsp")); assertTrue(aqui(Console.SWITCH, "copia/base/exefs/main"));
    }

    // ---- Forja/Jogos: todos os consoles juntos ----

    private File junto(String n, String b) throws IOException { return poe(new File(p.tudo(), n), b.getBytes(StandardCharsets.UTF_8)); }
    private void jogoJunto(Console c, String chave, String nome, String arquivo) throws IOException { jogos.add(new Separador.Jogo(c, chave, nome, "", junto(arquivo, "jogo"))); }
    private Separador.Raiz tudo() { return new Separador.Raiz(p.tudo(), Arrays.asList(Console.values()), false); }
    private boolean junto(String n) { return new File(p.tudo(), n).exists(); }

    @Test public void todosOsConsolesNaMesmaPasta() throws IOException {
        jogoJunto(Console.PS2, "SLUS-21134", "Resident Evil 4", "re4 ps2.iso"); jogoJunto(Console.GAMECUBE, "G4BE08", "Resident Evil 4", "re4.rvz"); jogoJunto(Console.WII, "RB4E08", "Resident Evil 4: Wii Edition", "re4wii.wbfs");
        jogoJunto(Console.SNES, "0011AABB", "Super Mario World", "smw.sfc"); jogoJunto(Console.N64, "00112244", "Super Mario 64", "sm64.z64"); jogos.add(new Separador.Jogo(Console.N64, "00112233", "The Legend of Zelda: Majora's Mask", "ZELDA MAJORA'S MASK", junto("zmm.z64", "x")));
        jogoJunto(Console.SWITCH, "010015100B514000", "Super Mario Bros. Wonder", "wonder.nsp"); jogos.add(new Separador.Jogo(Console.WIIU, "000500001010EC00", "Mario Kart 8", "", new File(p.tudo(), "mk8")));
        junto("mk8/code/a.rpx", "x"); junto("mk8/content/x.bin", "x"); junto("mk8/meta/meta.xml", "<title_id>000500001010EC00</title_id>");
        jogoJunto(Console.PS2, "SCUS-97481", "God of War II", "PS2/gow2.iso"); crcs.put("SCUS-97481", "2F123FD8");
        // um de cada console, pelo que têm dentro ou pelo nome
        junto("2F123FD8.pnach", "patch=1\n"); junto("Super Mario 64 PT-BR.ips", "x"); junto("ZELDA MAJORA'S MASK_HIRESTEXTURES.hts", "x"); junto("Mod 60/010015100B514000/romfs/a", "x");
        junto("mk8 v64/code/a.rpx", "x"); junto("mk8 v64/content/a", "x"); junto("mk8 v64/meta/meta.xml", "<title_id>0005000E1010EC00</title_id>"); junto("Pacote/rules.txt", "titleIds = 000500001010EC00\n"); junto("Traducao RE4/riivolution/a.xml", "<wiidisc><id game=\"RB4\"/></wiidisc>"); junto("Traducao RE4/jogo/main.dol", "x");
        // o mesmo nome em dois consoles: só separa quando o nome diz de qual
        junto("Resident Evil 4 (PS2) PT-BR.xdelta", "x"); junto("GameCube/Resident Evil 4 PT-BR.xdelta", "x"); junto("Resident Evil 4 dublado.xdelta", "x"); junto("Resident Evil 4 Wii Edition PTBR.xdelta", "x");
        junto("God of War II PT-BR.xdelta", "x"); junto("sem nome.ips", "x"); junto("programa.exe", "x"); junto("Chrono Trigger PTBR.ips", "x");
        // o que é da pasta Sistema, e o que tem cara de jogo e ninguém reconheceu
        junto("prod.keys", "x"); junto("outro.chd", "x"); junto("leia.txt", "x");
        Map<String, String> m = separa(tudo());
        assertEquals("SCUS-97481/Mods", m.get("2F123FD8.pnach")); assertEquals(m.toString(), "00112244/Traducoes", m.get("Super Mario 64 PT-BR.ips")); assertEquals("00112233/Texturas", m.get("ZELDA MAJORA'S MASK_HIRESTEXTURES.hts")); assertEquals("010015100B514000/Mods", m.get("Mod 60"));
        assertEquals("000500001010EC00/Updates", m.get("mk8 v64")); assertEquals("000500001010EC00/Mods", m.get("Pacote")); assertEquals("RB4E08/Traducoes", m.get("Traducao RE4"));
        assertEquals("SLUS-21134/Traducoes", m.get("Resident Evil 4 (PS2) PT-BR.xdelta")); assertEquals("G4BE08/Traducoes", m.get("Resident Evil 4 PT-BR.xdelta")); assertEquals("RB4E08/Traducoes", m.get("Resident Evil 4 Wii Edition PTBR.xdelta"));
        assertTrue(m.toString(), m.get("Resident Evil 4 dublado.xdelta").matches("\\?(SLUS-21134,G4BE08|G4BE08,SLUS-21134).*")); assertEquals("SCUS-97481/Traducoes", m.get("God of War II PT-BR.xdelta"));
        assertEquals("?", m.get("sem nome.ips")); assertEquals("?", m.get("Chrono Trigger PTBR.ips")); assertTrue(m.get("programa.exe"), m.get("programa.exe").contains("nenhum console"));
        assertTrue(m.get("prod.keys").contains("Forja/Sistema")); assertTrue(m.get("outro.chd").contains("de que console")); assertFalse(m.containsKey("leia.txt"));
        for (String n : new String[] {"re4.rvz", "PS2/gow2.iso", "mk8/code/a.rpx", "sem nome.ips", "prod.keys", "outro.chd", "wonder.nsp"}) assertTrue(n, junto(n));
        assertEquals(new TreeSet<>(Arrays.asList("Resident Evil 4 dublado.xdelta", "sem nome.ips", "Chrono Trigger PTBR.ips", "programa.exe", "prod.keys", "outro.chd")), separa(tudo()).keySet());
    }

    @Test public void duasRegioesDoMesmoJogo() throws IOException {
        jogoJunto(Console.PS2, "SLUS-21115", "Okami", "Okami (USA).iso"); jogoJunto(Console.PS2, "SLES-54439", "Okami", "Okami (Europe).iso"); jogoJunto(Console.WII, "RMCE01", "Mario Kart Wii", "mkw.rvz");
        junto("Okami (USA) PT-BR.xdelta", "x"); junto("Okami PAL PT-BR.xdelta", "x"); junto("Okami PT-BR.xdelta", "x"); junto("SLES-54439.pnach", "x"); junto("Mario Kart Wii (Europe) PTBR.xdelta", "x"); junto("Mario Kart Wii PTBR.xdelta", "x");
        Map<String, String> m = separa(tudo());
        assertEquals("SLUS-21115/Traducoes", m.get("Okami (USA) PT-BR.xdelta")); assertEquals("SLES-54439/Traducoes", m.get("Okami PAL PT-BR.xdelta")); assertEquals("SLES-54439/Mods", m.get("SLES-54439.pnach")); assertEquals(m.toString(), "RMCE01/Traducoes", m.get("Mario Kart Wii PTBR.xdelta"));
        assertTrue(m.get("Okami PT-BR.xdelta").startsWith("?SL")); assertEquals("o jogo daqui é o americano", "?RMCE01", m.get("Mario Kart Wii (Europe) PTBR.xdelta"));
    }

    @Test public void pastaDaPessoaSoCopia() throws IOException {
        File cartao = new File(tmp.getRoot(), "cartao"); jogos.add(new Separador.Jogo(Console.PS2, "SLUS-21115", "Okami", "", poe(new File(cartao, "Okami.iso"), new byte[9])));
        File a = poe(new File(cartao, "Okami PT-BR.xdelta"), new byte[] {1, 2}), b = poe(new File(cartao, "Texturas SLUS-21115/a.png"), new byte[] {3}), c = poe(new File(cartao, "nada.exe"), new byte[] {3});
        Separador.Raiz r = new Separador.Raiz(cartao, Arrays.asList(Console.values()), true);
        assertEquals("{Okami PT-BR.xdelta=SLUS-21115/Traducoes, Texturas SLUS-21115=SLUS-21115/Texturas, nada.exe=ERRO este tipo de arquivo não serve para nenhum console do app}", separa(r).toString());
        assertTrue(a.isFile() && b.isFile() && c.isFile()); File d = p.achar(Console.PS2, "SLUS-21115"); assertTrue(new File(d, "Traducoes/Okami PT-BR.xdelta").isFile()); assertTrue(new File(d, "Texturas/Texturas SLUS-21115/a.png").isFile());
        assertEquals("{nada.exe=ERRO este tipo de arquivo não serve para nenhum console do app}", separa(r).toString()); assertEquals(1, new File(d, "Traducoes").list().length);
    }

    private static void be(byte[] b, int o, int v) { for (int i = 0; i < 4; i++) b[o + i] = (byte) (v >>> 24 - 8 * i); }
    @Test public void oConteudoDizDeQueConsoleE() throws IOException {
        byte[] gc = new byte[0x440], dol = new byte[0x400], elf = new byte[64]; System.arraycopy("GALE01".getBytes(), 0, gc, 0, 6); be(gc, 0x1C, 0xC2339F3D);
        be(dol, 0, 0x100); be(dol, 0x48, 0x80004000); be(dol, 0xE0, 0x80004000); byte[] wii = dol.clone(); be(wii, 0x200, 0x7c13fba6 | 5 << 21);
        elf[0] = 0x7F; elf[1] = 'E'; elf[2] = 'L'; elf[3] = 'F'; elf[4] = 1; elf[5] = 1; elf[18] = 8;
        File d = p.tudo();
        assertEquals(Console.GAMECUBE, DiscoNintendo.ler(poe(new File(d, "a.iso"), gc), null).console); assertEquals(Console.GAMECUBE, DiscoNintendo.ler(poe(new File(d, "a.dol"), dol), null).console); assertEquals(Console.WII, DiscoNintendo.ler(poe(new File(d, "b.dol"), wii), null).console);
        assertTrue(Mistura.discoDeOutro(new File(d, "a.iso"))); assertTrue(Mistura.programaPs2(poe(new File(d, "a.elf"), elf))); assertFalse(Mistura.programaPs2(new File(d, "a.dol"))); assertTrue(Mistura.discoWiiU(poe(new File(d, "u.iso"), "WUP-P-ARDE".getBytes())));
        poe(new File(d, "jogo/code/a.rpx"), dol); poe(new File(d, "jogo/content/x"), dol); poe(new File(d, "mod/riivolution/a.xml"), dol); poe(new File(d, "nx/exefs/main"), dol); poe(new File(d, "comum/a.iso"), gc);
        for (Console c : Console.values()) { assertEquals(c == Console.WIIU, Mistura.entra(c, new File(d, "jogo"))); assertFalse(Mistura.entra(c, new File(d, "mod"))); assertEquals(c == Console.SWITCH, Mistura.entra(c, new File(d, "nx"))); assertTrue(Mistura.entra(c, new File(d, "comum"))); }
        assertEquals("[WIIU]", Mistura.ditos("Jogo Wii U PT").toString()); assertEquals("[PS2]", Mistura.ditos("RE4 [PS2]").toString()); assertEquals("[]", Mistura.ditos("Switchblade psvita").toString());
    }

    @Test public void aindaCopiando() throws IOException {
        jogo(Console.PS2, "SCUS-97399", "God of War", "gow.iso");
        File f = new File(p.jogos(Console.PS2), "God of War ptbr.xdelta"); Files.write(f.toPath(), new byte[9]);
        Thread t = new Thread(() -> { try { for (int i = 0; i < 40; i++) { Files.write(f.toPath(), new byte[9], java.nio.file.StandardOpenOption.APPEND); Thread.sleep(80); } } catch (IOException | InterruptedException e) { /* acabou */ } });
        t.start(); Map<String, String> m = separa(Console.PS2); assertTrue(m.toString(), m.get(f.getName()).contains("copiado")); assertTrue(f.isFile());
        try { t.join(); } catch (InterruptedException e) { /* segue */ }
    }
}
