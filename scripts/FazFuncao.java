// SPDX-License-Identifier: GPL-3.0-or-later
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Faz o ZIP de uma função (app.forja.core.Funcao). Uso: java FazFuncao.java pasta saida.zip chaves.jks arquivo-da-senha campo=valor... A senha vem de um arquivo, nunca da linha de comando */
public class FazFuncao {
    public static void main(String[] v) throws Exception {
        Path raiz = new File(v[0]).toPath().toAbsolutePath();
        StringBuilder l = new StringBuilder("# Lista do que há neste ZIP, assinada em forja.sig\n");
        for (int i = 4; i < v.length; i++) l.append(v[i]).append('\n');
        List<Path> todos;
        try (Stream<Path> s = Files.walk(raiz)) { todos = s.filter(Files::isRegularFile).sorted().collect(Collectors.toList()); }
        for (Path p : todos) {
            byte[] b = Files.readAllBytes(p);
            l.append("arquivo ").append(b.length).append(' ');
            for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) l.append(String.format("%02x", x & 255));
            l.append(' ').append(nome(raiz, p)).append('\n');
        }
        char[] senha = new String(Files.readAllBytes(new File(v[3]).toPath()), StandardCharsets.UTF_8).trim().toCharArray();
        KeyStore k = KeyStore.getInstance(new File(v[2]), senha);
        String quem = k.aliases().nextElement();
        PrivateKey c = (PrivateKey) k.getKey(quem, senha);
        byte[] lista = l.toString().getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance(c.getAlgorithm().equals("RSA") ? "SHA256withRSA" : "SHA256withECDSA");
        s.initSign(c); s.update(lista);
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(v[1]))) {
            poe(z, "forja.txt", lista); poe(z, "forja.sig", s.sign());
            for (Path p : todos) poe(z, nome(raiz, p), Files.readAllBytes(p));
        }
    }
    private static String nome(Path raiz, Path p) { return raiz.relativize(p).toString().replace('\\', '/'); }
    private static void poe(ZipOutputStream z, String n, byte[] b) throws Exception { ZipEntry e = new ZipEntry(n); e.setTime(315619200000L); z.putNextEntry(e); z.write(b); z.closeEntry(); }
}
