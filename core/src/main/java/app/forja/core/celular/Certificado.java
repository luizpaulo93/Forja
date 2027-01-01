// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * A página segura do controle no navegador: o iPhone e o Android só entregam os sensores de movimento a uma. Como o endereço é o do tablet, dentro de casa, nenhuma autoridade
 * o assina: o certificado é feito aqui, e o navegador avisa na primeira vez. A chave nasce neste aparelho e nunca sai dele.
 */
public final class Certificado {
    private Certificado() {}
    private static final char[] SENHA = "forja".toCharArray();   // o arquivo mora na pasta fechada do app: a senha só existe porque o formato pede uma
    private static final long DIA = 86_400_000L;

    /** O de sempre, para o navegador não avisar outra vez à toa; outro só quando este está para vencer */
    public static SSLContext contexto(File guardado) throws GeneralSecurityException, IOException {
        KeyStore k = KeyStore.getInstance("PKCS12");
        boolean vale = false;
        if (guardado.isFile()) try (InputStream i = new FileInputStream(guardado)) {
            k.load(i, SENHA);
            vale = k.isKeyEntry("forja") && ((X509Certificate) k.getCertificate("forja")).getNotAfter().getTime() - System.currentTimeMillis() > 20 * DIA;
        } catch (IOException | GeneralSecurityException | RuntimeException e) { /* estragado: outro */ }
        if (!vale) {
            k = KeyStore.getInstance("PKCS12"); k.load(null, SENHA);
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair p = g.generateKeyPair();
            k.setKeyEntry("forja", p.getPrivate(), SENHA, new Certificate[] {novo(p, System.currentTimeMillis())});
            try (OutputStream o = new FileOutputStream(guardado)) { k.store(o, SENHA); }
        }
        KeyManagerFactory m = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); m.init(k, SENHA);
        SSLContext c = SSLContext.getInstance("TLS"); c.init(m.getKeyManagers(), null, null);
        return c;
    }

    // ---- X.509, em DER ----

    static X509Certificate novo(KeyPair p, long agora) throws GeneralSecurityException {
        byte[] ecdsa = seq(oid(0x2A, 0x86, 0x48, 0xCE, 0x3D, 0x04, 0x03, 0x02));
        byte[] nome = seq(um(0x31, seq(oid(0x55, 0x04, 0x03), um(0x0C, "Forja, neste aparelho".getBytes(StandardCharsets.UTF_8)))));
        byte[] serie = new byte[16]; new SecureRandom().nextBytes(serie); serie[0] = (byte) (serie[0] & 0x7F | 0x40);
        byte[] para = seq(seq(oid(0x55, 0x1D, 0x13), um(0x01, new byte[] {-1}), um(0x04, seq())),   // não assina outros
            seq(oid(0x55, 0x1D, 0x25), um(0x04, seq(oid(0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x03, 0x01)))),   // só para servir páginas
            seq(oid(0x55, 0x1D, 0x11), um(0x04, seq(um(0x82, "forja.local".getBytes(StandardCharsets.US_ASCII))))));
        byte[] corpo = seq(um(0xA0, um(0x02, new byte[] {2})), um(0x02, new BigInteger(1, serie).toByteArray()), ecdsa, nome, seq(hora(agora - DIA), hora(agora + 396 * DIA)), nome, p.getPublic().getEncoded(), um(0xA3, para));
        byte[] bits = com(assina(p.getPrivate(), corpo));
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(seq(corpo, ecdsa, um(0x03, bits))));
    }
    private static byte[] assina(PrivateKey k, byte[] d) throws GeneralSecurityException { Signature s = Signature.getInstance("SHA256withECDSA"); s.initSign(k); s.update(d); return s.sign(); }
    private static byte[] com(byte[] b) { byte[] r = new byte[b.length + 1]; System.arraycopy(b, 0, r, 1, b.length); return r; }
    private static byte[] hora(long t) { SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.ROOT); f.setTimeZone(TimeZone.getTimeZone("UTC")); return um(0x17, f.format(new Date(t)).getBytes(StandardCharsets.US_ASCII)); }
    private static byte[] oid(int... v) { byte[] b = new byte[v.length]; for (int i = 0; i < v.length; i++) b[i] = (byte) v[i]; return um(0x06, b); }
    private static byte[] seq(byte[]... l) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] b : l) o.write(b, 0, b.length); return um(0x30, o.toByteArray()); }
    private static byte[] um(int tipo, byte[]... l) {
        int n = 0; for (byte[] b : l) n += b.length;
        ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write(tipo);
        if (n < 128) o.write(n); else if (n < 256) { o.write(0x81); o.write(n); } else { o.write(0x82); o.write(n >> 8); o.write(n); }
        for (byte[] b : l) o.write(b, 0, b.length);
        return o.toByteArray();
    }
}
