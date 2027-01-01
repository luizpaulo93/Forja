// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FuncaoTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static KeyPair forja, outra, curva;
    private Map<String, byte[]> a;
    private File destino;
    @BeforeClass public static void chaves() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048); forja = g.generateKeyPair(); outra = g.generateKeyPair();
        g = KeyPairGenerator.getInstance("EC"); g.initialize(256); curva = g.generateKeyPair();
    }
    @Before public void base() throws Exception {
        destino = new File(tmp.getRoot(), "funcoes"); a = new LinkedHashMap<>();
        a.put("classes.dex", "codigo".getBytes()); a.put("lib/arm64-v8a/libprova.so", new byte[90000]); a.put("LICENCA.txt", "GPL".getBytes()); a.put("CODIGO-FONTE.txt", "aqui".getBytes());
    }
    private String lista(String extra) throws Exception {
        StringBuilder s = new StringBuilder("nome=Prova\nversao=1\nclasse=x.Y\nabi=arm64-v8a\ncontrato=1\n" + extra);
        for (Map.Entry<String, byte[]> e : a.entrySet()) { s.append("arquivo ").append(e.getValue().length).append(' '); for (byte b : MessageDigest.getInstance("SHA-256").digest(e.getValue())) s.append(String.format("%02x", b & 255)); s.append(' ').append(e.getKey()).append('\n'); }
        return s.toString();
    }
    private File zip(String lista, KeyPair k) throws Exception {
        File f = tmp.newFile(); byte[] l = lista.getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
            z.putNextEntry(new ZipEntry("forja.txt")); z.write(l);
            if (k != null) { Signature s = Signature.getInstance(k == curva ? "SHA256withECDSA" : "SHA256withRSA"); s.initSign(k.getPrivate()); s.update(l); z.putNextEntry(new ZipEntry("forja.sig")); z.write(s.sign()); }
            for (Map.Entry<String, byte[]> e : a.entrySet()) { z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); }
        }
        return f;
    }
    private void recusa(Funcao.Porque p, File z) throws Exception {
        try { Funcao.instala(z, destino, forja.getPublic(), "arm64-v8a"); fail("aceitou, e devia ser " + p); } catch (Funcao.Recusa e) { assertEquals(e.getMessage(), p, e.porque); }
        String[] l = destino.list(); assertTrue("sobrou algo do ZIP recusado", l == null || l.length == 0);
    }
    @Test public void aBoa() throws Exception {
        File z = zip(lista(""), forja); Funcao f = Funcao.instala(z, destino, forja.getPublic(), "arm64-v8a", "armeabi-v7a");
        assertEquals("Prova", f.nome); assertEquals("x.Y", f.classe); assertEquals(90000, new File(f.pasta, "lib/arm64-v8a/libprova.so").length()); assertEquals("aqui\n\nGPL", f.licenca());
        assertEquals(f.marca, Funcao.instala(z, destino, forja.getPublic(), "arm64-v8a").marca); assertEquals(1, destino.list().length);
        assertNotNull(Funcao.guardada(f.pasta, forja.getPublic(), "arm64-v8a")); assertNull(Funcao.guardada(f.pasta, outra.getPublic(), "arm64-v8a"));
        File c = new File(f.pasta, "classes.dex"); Files.delete(c.toPath()); Files.write(c.toPath(), "codigX".getBytes());
        assertNull("mexida depois de aberta", Funcao.guardada(f.pasta, forja.getPublic(), "arm64-v8a"));
        Funcao.instala(z, destino, forja.getPublic(), "arm64-v8a"); assertEquals("codigo", new String(Files.readAllBytes(c.toPath()))); Funcao.apaga(f.pasta); assertFalse(f.pasta.exists());
    }
    @Test public void curvaEliptica() throws Exception { assertEquals("Prova", Funcao.instala(zip(lista(""), curva), destino, curva.getPublic()).nome); }
    @Test public void deOutraPessoa() throws Exception { recusa(Funcao.Porque.OUTRA_CHAVE, zip(lista(""), outra)); recusa(Funcao.Porque.SEM_ASSINATURA, zip(lista(""), null)); }
    @Test public void mexido() throws Exception {
        String l = lista(""); a.put("classes.dex", "codigX".getBytes()); recusa(Funcao.Porque.MEXIDO, zip(l, forja));
        base(); l = lista(""); a.put("extra.so", new byte[3]); recusa(Funcao.Porque.MEXIDO, zip(l, forja));
        base(); l = lista(""); a.remove("lib/arm64-v8a/libprova.so"); recusa(Funcao.Porque.MEXIDO, zip(l, forja));
        base(); l = lista(""); a.put("classes.dex", new byte[500000]); recusa(Funcao.Porque.MEXIDO, zip(l, forja));
    }
    @Test public void foraDaPasta() throws Exception { for (String n : new String[] {"../fora.so", "/etc/x", "a/../../b", "a//b", "c\\d", "forja.sig"}) { base(); a.put(n, new byte[1]); String l = lista(""); a.remove(n); recusa(Funcao.Porque.MEXIDO, zip(l, forja)); } }
    @Test public void arquivosDaPessoa() throws Exception {
        for (String n : new String[] {"prod.keys", "x/title.keys", "fw/0100.nca", "jogo.NSP", "a.xci", "prod.keys.txt", "scph39001.bin"}) { base(); a.put(n, new byte[9]); recusa(Funcao.Porque.PROIBIDO, zip(lista(""), forja)); }
        assertFalse(Funcao.proibido("lib/arm64-v8a/libkeystore.so")); assertFalse(Funcao.proibido("assets/keyboard.png"));
    }
    @Test public void oResto() throws Exception {
        recusa(Funcao.Porque.NOVO_DEMAIS, zip(lista("").replace("contrato=1", "contrato=2"), forja)); recusa(Funcao.Porque.OUTRO_APARELHO, zip(lista("").replace("abi=arm64-v8a", "abi=x86"), forja));
        a.remove("LICENCA.txt"); recusa(Funcao.Porque.SEM_LICENCA, zip(lista(""), forja));
        base(); byte[] z = Files.readAllBytes(zip(lista(""), forja).toPath()); File f = tmp.newFile(); Files.write(f.toPath(), java.util.Arrays.copyOf(z, z.length / 2)); recusa(Funcao.Porque.QUEBRADO, f);
        Files.write(f.toPath(), "oi".getBytes()); recusa(Funcao.Porque.QUEBRADO, f); Files.write(f.toPath(), new byte[0]); recusa(Funcao.Porque.QUEBRADO, f);
    }
    @Test public void nossa() throws Exception {
        assertTrue(Funcao.nossa(zip(lista(""), forja), forja.getPublic())); assertFalse(Funcao.nossa(zip(lista(""), outra), forja.getPublic())); assertFalse(Funcao.nossa(zip(lista(""), null), forja.getPublic()));
        File f = tmp.newFile(); Files.write(f.toPath(), "outra coisa".getBytes()); assertFalse(Funcao.nossa(f, forja.getPublic()));
    }
    @Test public void qualquerNome() throws Exception {
        File d = tmp.newFolder(), boa = new File(d, "Meu Switch.zip"), outroZip = new File(d, "fotos.zip"), codigo = new File(d, "emulador-codigo.zip"), ruim = new File(d, "emulador.zip"), texto = new File(d, "a.txt");
        assertNull(Funcao.escolhe(null)); assertNull(Funcao.escolhe(d.listFiles()));
        for (File f : new File[] {outroZip, codigo}) try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(f.toPath()))) { z.putNextEntry(new ZipEntry("x.txt")); z.closeEntry(); }
        Files.write(texto.toPath(), "oi".getBytes()); assertNull("nenhum é a função", Funcao.escolhe(d.listFiles()));
        Files.write(ruim.toPath(), "cortado".getBytes()); ruim.setLastModified(5_000_000); assertEquals("o nome de costume, para dizer o motivo", ruim, Funcao.escolhe(d.listFiles()));
        Files.copy(zip(lista(""), forja).toPath(), boa.toPath()); boa.setLastModified(1_000_000); assertEquals("vale o que traz a lista, e não o nome nem a data", boa, Funcao.escolhe(d.listFiles()));
        File nova = new File(d, "emulador-2.ZIP"); Files.copy(boa.toPath(), nova.toPath()); nova.setLastModified(2_000_000); assertEquals("de duas, a mais nova", nova, Funcao.escolhe(d.listFiles()));
    }
    @Test public void nomes() {
        for (String n : new String[] {"emulador.zip", "Emulador.ZIP", "emulador (1).zip", "emulador-2.zip"}) assertTrue(n, Funcao.meuNome(n));
        for (String n : new String[] {"emulador.zip.part", "meu emulador.zip", "emulador.rar", "emulador-codigo.zip"}) assertFalse(n, Funcao.meuNome(n));
    }
}
