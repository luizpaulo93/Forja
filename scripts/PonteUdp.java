// SPDX-License-Identifier: GPL-3.0-or-later
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/** Só para o teste: o adb só leva TCP para dentro do Android virtual, e o celular de mentira fala por UDP. Cada pacote vem com o tamanho na frente. Uso: PonteUdp porta-tcp porta-udp */
public final class PonteUdp {
    public static void main(String[] a) throws Exception {
        try (ServerSocket s = new ServerSocket(Integer.parseInt(a[0]), 4, InetAddress.getByName("127.0.0.1"))) {
            System.out.println("pronto"); System.out.flush();
            while (true) { Socket c = s.accept(); new Thread(() -> { try { leva(c, Integer.parseInt(a[1])); } catch (Exception e) { System.out.println("fim: " + e); } }).start(); }
        }
    }
    private static void leva(Socket c, int porta) throws Exception {
        c.setTcpNoDelay(true);
        DatagramSocket u = new DatagramSocket(); u.connect(InetAddress.getByName("127.0.0.1"), porta);
        Thread t = new Thread(() -> {
            try {
                DataOutputStream o = new DataOutputStream(c.getOutputStream()); byte[] b = new byte[2048];
                while (!u.isClosed()) {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    try { u.receive(p); } catch (java.net.PortUnreachableException e) { continue; }
                    byte[] q = new byte[2 + p.getLength()]; q[0] = (byte) (p.getLength() >> 8); q[1] = (byte) p.getLength(); System.arraycopy(b, 0, q, 2, p.getLength()); o.write(q); o.flush();
                }
            } catch (Exception e) { /* acabou */ }
        });
        t.start();
        DataInputStream i = new DataInputStream(c.getInputStream());
        try { while (true) { byte[] b = new byte[i.readUnsignedShort()]; i.readFully(b); try { u.send(new DatagramPacket(b, b.length)); } catch (java.net.PortUnreachableException e) { /* o jogo ainda não abriu a porta */ } } }
        finally { u.close(); c.close(); }
    }
}
